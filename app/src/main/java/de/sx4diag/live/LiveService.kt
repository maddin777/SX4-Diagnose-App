package de.sx4diag.live

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import de.sx4diag.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Verbindung zwischen ViewModel und Dienst: das ViewModel meldet den Stand, der Dienst meldet "Beenden".
 * Nur im Main-Thread benutzen.
 */
object LiveControl {
    private val _status = MutableStateFlow(LiveServiceRules.Status(live = false))
    val status: StateFlow<LiveServiceRules.Status> = _status.asStateFlow()

    /** Vom ViewModel gesetzt: Live-Abfrage (und damit Aufnahme) beenden. */
    var onStop: (() -> Unit)? = null

    /** Vom ViewModel gesetzt: Android hat den Vordergrund verweigert (Text der Ausnahme). */
    var onStartFailed: ((String) -> Unit)? = null

    fun update(s: LiveServiceRules.Status) {
        _status.value = s
    }
}

/**
 * Vordergrunddienst, solange die Live-Abfrage läuft: hält den Prozess im Vordergrund (kein Drosseln, kein
 * Einfrieren bei ausgeschaltetem Bildschirm) und die CPU wach (Partial-Wake-Lock). Die Abfrage selbst bleibt im
 * ViewModel und im Bus-Thread – der Dienst verhindert nur, dass Android sie anhält.
 */
class LiveService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var updater: kotlinx.coroutines.Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            LiveControl.onStop?.invoke()
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(LiveControl.status.value), type)
        } catch (e: Exception) {
            // z. B. ForegroundServiceStartNotAllowedException (API 31+) oder SecurityException (API 34+, fehlende
            // Voraussetzung für connectedDevice): melden, die Abfrage läuft dann nur mit Bildschirm an. Achtung: Android
            // kann einen mit startForegroundService gestarteten Dienst, der nie in den Vordergrund kam, trotzdem als
            // Fehler werten und die App beenden – das lässt sich hier nicht verhindern. Praktisch tritt der Fall nicht
            // auf: gestartet wird nur aus der Bedienung im Vordergrund, und CHANGE_NETWORK_STATE erfüllt die
            // Voraussetzung immer.
            LiveControl.onStartFailed?.invoke(e.message ?: e.toString())
            stopSelf()
            return START_NOT_STICKY
        }
        acquireWakeLock()
        if (updater?.isActive != true) {
            // Benachrichtigung jede Sekunde mit Zeilenzahl und Dauer auffrischen
            updater = scope.launch {
                val nm = getSystemService(NotificationManager::class.java)
                while (isActive) {
                    nm.notify(NOTIFICATION_ID, notification(LiveControl.status.value))
                    delay(1000)
                }
            }
        }
        // Wird der Prozess abgeschossen, ist auch die Abfrage weg: nicht neu starten
        return START_NOT_STICKY
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sx4diag:live").apply {
            setReferenceCounted(false)
            // Obergrenze, falls das Beenden einmal ausbleibt; eine Fahrt dauert weniger
            acquire(WAKE_LOCK_MAX_MS)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Abfrage und Aufnahme", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Zeigt, dass Werte gelesen oder aufgenommen werden – auch bei ausgeschaltetem Bildschirm"
                setShowBadge(false)
            },
        )
    }

    private fun notification(s: LiveServiceRules.Status): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, LiveService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(LiveServiceRules.title(s))
            .setContentText(LiveServiceRules.text(s, System.currentTimeMillis()))
            .setContentIntent(open)
            .addAction(0, "Beenden", stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        // Benachrichtigung sicher entfernen, auch wenn die Auffrisch-Schleife eben noch notify() gerufen hat
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "live"
        const val NOTIFICATION_ID = 1
        const val ACTION_STOP = "de.sx4diag.STOP_LIVE"
        const val WAKE_LOCK_MAX_MS = 6L * 60 * 60 * 1000

        /** Zeitpunkt und Nummer des letzten Starts (Main-Thread): ein Stopp kurz danach wird aufgeschoben, siehe [stop]. */
        private var lastStartMs = 0L
        private var startCount = 0

        fun start(context: Context) {
            lastStartMs = android.os.SystemClock.elapsedRealtime()
            startCount++
            ContextCompat.startForegroundService(context, Intent(context, LiveService::class.java))
        }

        /**
         * Stoppt den Dienst – frühestens [LiveServiceController.MIN_RUN_MS] nach dem Start, auch wenn der Aufruf
         * nicht über den Controller kommt (z. B. onCleared bei "Zurück" unter Android 8–11, Prozess läuft weiter):
         * Android beendet eine App, deren Dienst gestoppt wird, bevor er startForeground aufrufen konnte.
         */
        fun stop(context: Context) {
            val app = context.applicationContext
            val wait = LiveServiceController.MIN_RUN_MS - (android.os.SystemClock.elapsedRealtime() - lastStartMs)
            if (wait <= 0) {
                app.stopService(Intent(app, LiveService::class.java))
            } else {
                val count = startCount
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    // inzwischen neu gestartet? dann nicht den neuen Dienst stoppen (live-Zustand taugt hier nicht:
                    // nach onCleared steht er noch auf "läuft")
                    if (count == startCount) app.stopService(Intent(app, LiveService::class.java))
                }, wait)
            }
        }
    }
}

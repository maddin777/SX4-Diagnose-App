package de.sx4diag.live

/**
 * Startet und stoppt den Vordergrunddienst passend zum Zustand – ohne Android, damit testbar.
 *
 * - Läuft live, wird der Dienst gestartet (einmal; schlägt der Start fehl, erst beim nächsten Live wieder versucht).
 * - Endet live (Anhalten, Trennen, Fehler, "Beenden", Dashboard schließen), wird er gestoppt. Liegt der Start weniger
 *   als [MIN_RUN_MS] zurück, wird der Stopp so lange aufgeschoben: Android beendet eine App, deren mit
 *   startForegroundService gestarteter Dienst gestoppt wird, bevor er startForeground aufrufen konnte.
 * - Hat sich der Dienst selbst beendet ("Beenden" in der Benachrichtigung), meldet [onServiceStopped] das.
 */
class LiveServiceController(
    /** Dienst starten; `false`, wenn Android den Start verweigert. */
    private val start: () -> Boolean,
    private val stop: () -> Unit,
    private val nowMs: () -> Long,
    /** Block nach [delayMs] im selben Thread ausführen. */
    private val schedule: (delayMs: Long, block: () -> Unit) -> Unit,
) {
    var running = false
        private set
    private var startedAtMs = 0L
    private var stopPending = false
    private var startFailed = false
    private var latest = LiveServiceRules.Status(live = false)

    /** Jeder Start und jedes Selbst-Ende macht aufgeschobene Stopps ungültig (sonst stoppte ein alter Plan den neuen Dienst). */
    private var generation = 0

    fun onStatus(s: LiveServiceRules.Status) {
        latest = s
        val want = LiveServiceRules.shouldRun(s)
        if (!want) startFailed = false
        when {
            want && !running && !startFailed -> {
                generation++
                stopPending = false
                running = start()
                if (running) startedAtMs = nowMs() else startFailed = true
            }
            !want && running && !stopPending -> {
                val wait = MIN_RUN_MS - (nowMs() - startedAtMs)
                if (wait <= 0) {
                    doStop()
                } else {
                    stopPending = true
                    val gen = generation
                    schedule(wait) {
                        if (gen != generation) return@schedule
                        stopPending = false
                        // inzwischen wieder live (z. B. Dashboard sofort wieder offen): Dienst weiterlaufen lassen
                        if (running && !LiveServiceRules.shouldRun(latest)) doStop()
                    }
                }
            }
        }
    }

    /** Der Dienst hat sich selbst beendet ("Beenden" in der Benachrichtigung). */
    fun onServiceStopped() {
        running = false
        stopPending = false
        generation++
    }

    /**
     * Der Dienst kam nicht in den Vordergrund (Android verweigert): wie ein verweigerter Start behandeln – bis zum
     * Ende dieser Abfrage nicht erneut versuchen (sonst in jeder Runde ein neuer Versuch und eine neue Fehlermeldung).
     */
    fun onStartFailed() {
        onServiceStopped()
        startFailed = true
    }

    private fun doStop() {
        running = false
        stop()
    }

    companion object {
        /** So lange nach dem Start wird ein Stopp aufgeschoben (startForeground braucht wenige ms, Puffer großzügig). */
        const val MIN_RUN_MS = 1500L
    }
}

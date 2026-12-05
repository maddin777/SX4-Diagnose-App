package de.sx4diag

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.sx4diag.bt.BluetoothAccess
import de.sx4diag.bt.PairedDevice
import de.sx4diag.core.RealClock
import de.sx4diag.core.SingleThreadBus
import de.sx4diag.core.TraceFileStore
import de.sx4diag.core.TraceLog
import de.sx4diag.elm.AdapterCheck
import de.sx4diag.elm.ClearDtcConfirmation
import de.sx4diag.elm.ElmTransport
import de.sx4diag.live.LiveControl
import de.sx4diag.live.LiveService
import de.sx4diag.live.LiveServiceController
import de.sx4diag.live.LiveServiceRules
import de.sx4diag.rec.RecordingSchedule
import de.sx4diag.rec.RecordingEnd
import de.sx4diag.rec.ScannedRecording
import de.sx4diag.wartung.MaintenanceRepository
import de.sx4diag.rec.Fuel
import de.sx4diag.rec.FuelRate
import de.sx4diag.rec.Recordings
import de.sx4diag.sim.AdapterProfile
import de.sx4diag.sim.SimulatedElm327
import de.sx4diag.sim.SimulatedSx4
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.io.IOException

data class UiState(
    val demoMode: Boolean = false,
    /** Demo mit schlechtem Nachbau statt sauberem ELM327 (zeigt den Selbsttest mit Eigenheiten). */
    val demoClone: Boolean = false,
    val btAvailable: Boolean = true,
    val btEnabled: Boolean = true,
    val btPermission: Boolean = true,
    val devices: List<PairedDevice> = emptyList(),
    val selectedAddress: String? = null,
    val connection: ConnState = ConnState.DISCONNECTED,
    val busy: String? = null,
    val error: String? = null,
    val adapter: AdapterInfo? = null,
    val vehicle: VehicleInfo? = null,
    val faults: FaultInfo? = null,
    /** Ergebnis des letzten Löschversuchs für die Anzeige. */
    val clearMessage: String? = null,
    val live: Boolean = false,
    val liveValues: List<LiveValue> = emptyList(),
    val liveRateHz: Double = 0.0,
    val adapterReport: AdapterCheck.Report? = null,
    val rawTrace: Boolean = true,
    /** Laufende CSV-Aufnahme; `null` = keine. */
    val recording: RecordingStatus? = null,
    /** Berechneter Verbrauch des letzten Durchlaufs (wenn die Luftmasse gelesen wird). */
    val fuel: FuelRate? = null,
    /** Fahrtwerte, solange das Dashboard offen ist. */
    val trip: TripStatus? = null,
    /** Zählt hoch, wenn "Beenden" in der Benachrichtigung das Dashboard schließen soll. */
    val dashboardCloseRequests: Int = 0,
)

/** Gespeicherte Aufzeichnung mit Größe (die Größe mit im Wert, damit die Liste nach dem Ende neu zeichnet). */
data class RecordingFile(val file: File, val bytes: Long)

/** Fahrtwerte des Dashboards für die Anzeige. */
data class TripStatus(
    val durationMs: Long,
    val distanceKm: Double,
    val liters: Double,
    val averageL100: Double?,
    val ranges: Map<String, Pair<Double, Double>>,
)

/** Stand einer laufenden Aufnahme für die Anzeige. */
data class RecordingStatus(val startedAtMs: Long, val rows: Int)

/**
 * Steuert die Diagnose. Jeder Zugriff auf den Adapter läuft über [SingleThreadBus] ("elm-bus"):
 * ein Thread, ein Mutex – Live-Werte, Einzelaktionen und Selbsttest überlappen sich nie.
 * [session] wird nur im Bus-Thread angefasst.
 */
class DiagViewModel(app: Application) : AndroidViewModel(app) {

    val trace = TraceLog()

    /** Protokolldateien unter Android/data/de.sx4diag/files/logs (per USB vom PC erreichbar). */
    val traceFiles = TraceFileStore(app.getExternalFilesDir("logs") ?: File(app.filesDir, "logs"))

    /** CSV-Aufzeichnungen unter Android/data/de.sx4diag/files/recordings (getrennt von den Protokollen). */
    val recordFiles = Recordings.store(app.getExternalFilesDir("recordings") ?: File(app.filesDir, "recordings"))

    private val _recordings = MutableStateFlow<List<RecordingFile>>(emptyList())
    val recordings: StateFlow<List<RecordingFile>> = _recordings.asStateFlow()

    /** Nur im Bus-Thread anfassen: so gerät kein Durchlauf nach dem Ende noch in die Datei. */
    /** Laufende Aufnahme mit Fehlerscan bei Start und Ende. Nur im Bus-Thread. */
    private var recording: ScannedRecording? = null

    /** Wartungsbuch der App (gemeinsam mit dem Wartungs-Tab): Fehlerscan-Befund je Aufnahme. */
    private val maintenance = MaintenanceRepository.ofApp(app.filesDir)

    /** Trennen läuft: die Aufnahme endet ohne Endscan (Vertrag 7: bei Trennen nur Hinweis). */
    @Volatile
    private var disconnecting = false

    /** App wird geschlossen (onCleared): Aufnahme ohne Endscan, Grund "App geschlossen". */
    @Volatile
    private var closing = false

    /** PIDs der laufenden Live-Abfrage (für die Spalten einer Aufnahme). */
    @Volatile
    private var liveSelection: Set<Int> = emptySet()

    /** Startet/stoppt den Vordergrunddienst passend zu live (nur Main-Thread). */
    private val serviceController = LiveServiceController(
        start = ::startLiveService,
        stop = { LiveService.stop(getApplication()) },
        // monotone Uhr: eine verstellte Wanduhr darf den Stopp-Aufschub nicht verlängern
        nowMs = android.os.SystemClock::elapsedRealtime,
        schedule = { d, block -> viewModelScope.launch { delay(d); block() } },
    )

    /** "Beenden" in der Benachrichtigung: das Dashboard startet die Abfrage nicht von selbst wieder. */
    private var stoppedByNotification = false

    /** Laufnummer der Live-Abfrage (nur Main-Thread), siehe [startLive]. */
    private var liveRun = 0

    /** Fahrtwerte des offenen Dashboards; nur im Main-Thread (Live-Schleife) angefasst. */
    private var trip: de.sx4diag.dash.Trip? = null

    /** Spalten der laufenden Aufnahme: werden weiter gelesen, auch wenn das Dashboard die Seite wechselt. */
    @Volatile
    private var recordingPids: Set<Int> = emptySet()

    /** Welche PIDs eine Runde liest (mit Aufnahme: Auswahl schnell, Rest reihum). Nur im Bus-Thread. */
    private val schedule = RecordingSchedule()

    private val _sessionFiles = MutableStateFlow<List<File>>(emptyList())
    val sessionFiles: StateFlow<List<File>> = _sessionFiles.asStateFlow()

    private val bluetooth = BluetoothAccess(app)
    private val prefs = app.getSharedPreferences("sx4diag", Context.MODE_PRIVATE)
    private val bus = SingleThreadBus("elm-bus")

    /** Nur im Bus-Thread benutzen. */
    private var session: DiagSession? = null
    private var liveJob: Job? = null

    private val _state = MutableStateFlow(UiState(selectedAddress = prefs.getString(PREF_DEVICE, null)))
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _traceLines = MutableStateFlow<List<String>>(emptyList())
    val traceLines: StateFlow<List<String>> = _traceLines.asStateFlow()

    init {
        trace.sink = traceFiles::append
        // Vordergrunddienst genau so lange wie die Live-Abfrage: sonst drosselt und friert Android die App bei
        // ausgeschaltetem Bildschirm ein (echte Fahrt 04.12.2026, Aufnahme brach ab)
        LiveControl.onStop = {
            // "Beenden" in der Benachrichtigung: Abfrage aus, Dashboard zu, und kein automatischer Neustart durch
            // das Dashboard, bis der Nutzer selbst wieder startet
            stoppedByNotification = true
            serviceController.onServiceStopped()
            stopLive()
            _state.update { it.copy(dashboardCloseRequests = it.dashboardCloseRequests + 1) }
        }
        LiveControl.onStartFailed = { msg ->
            serviceController.onStartFailed()
            trace.log("Hintergrund-Dienst nicht gestartet: $msg")
            _state.update { it.copy(error = "Abfrage läuft nur bei eingeschaltetem Bildschirm (Hintergrund-Dienst verweigert)") }
        }
        viewModelScope.launch {
            _state.collect { s ->
                val st = LiveServiceRules.Status(
                    live = s.live, recordingRows = s.recording?.rows, recordingStartedAtMs = s.recording?.startedAtMs,
                    rateHz = s.liveRateHz, demo = s.demoMode,
                )
                LiveControl.update(st)
                serviceController.onStatus(st)
            }
        }
        refreshSessions()
        refreshRecordings()
        refreshBluetooth()
        viewModelScope.launch {
            var seen = -1L
            while (isActive) {
                val v = trace.version.value
                if (v != seen) {
                    seen = v
                    _traceLines.value = trace.snapshot().takeLast(600)
                }
                delay(300)
            }
        }
    }

    // ---------------------------------------------------------------- Einstellungen

    /** Bluetooth-Zustand und gekoppelte Geräte neu einlesen (nach Erteilen der Berechtigung, beim Fortsetzen). */
    fun refreshBluetooth() {
        val permission = bluetooth.hasPermission()
        val devices = if (permission && bluetooth.enabled) {
            try {
                bluetooth.pairedDevices()
            } catch (_: SecurityException) {
                emptyList()
            }
        } else emptyList()
        _state.update { s ->
            val selected = s.selectedAddress?.takeIf { a -> devices.isEmpty() || devices.any { it.address == a } }
                ?: devices.firstOrNull { it.looksLikeObd }?.address
            s.copy(
                btAvailable = bluetooth.available, btEnabled = bluetooth.enabled, btPermission = permission,
                devices = devices, selectedAddress = selected,
            )
        }
    }

    fun selectDevice(address: String) {
        if (_state.value.connection != ConnState.DISCONNECTED) return
        prefs.edit().putString(PREF_DEVICE, address).apply()
        _state.update { it.copy(selectedAddress = address) }
    }

    fun setDemoMode(on: Boolean) {
        if (_state.value.connection == ConnState.DISCONNECTED) _state.update { it.copy(demoMode = on) }
    }

    fun setDemoClone(on: Boolean) {
        if (_state.value.connection == ConnState.DISCONNECTED) _state.update { it.copy(demoClone = on) }
    }

    fun setRawTrace(on: Boolean) {
        trace.rawTrace = on
        _state.update { it.copy(rawTrace = on) }
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    fun dismissClearMessage() = _state.update { it.copy(clearMessage = null) }

    fun clearTrace() = trace.clear()

    fun refreshSessions() {
        viewModelScope.launch(Dispatchers.IO) {
            traceFiles.flush()
            _sessionFiles.value = traceFiles.sessions()
        }
    }

    /** Datei der laufenden Sitzung, sonst die zuletzt gespeicherte; vorher alles auf die Platte schreiben. */
    suspend fun currentSessionFile(): File? = withContext(Dispatchers.IO) {
        traceFiles.flush()
        traceFiles.currentFile ?: traceFiles.sessions().firstOrNull()
    }

    suspend fun flushTrace() = withContext(Dispatchers.IO) { traceFiles.flush() }

    // ---------------------------------------------------------------- Verbindung

    /** Bluetooth-Adapter oder simulierter Adapter mit simuliertem SX4. Nur im Bus-Thread. */
    private fun openTransport(s: UiState): ElmTransport =
        if (s.demoMode) {
            // Standard: verhält sich wie der Mini-Adapter am echten SX4; wahlweise ein schlechter Nachbau
            val profile = if (s.demoClone) AdapterProfile.CHEAP_CLONE else AdapterProfile.OBD_II_MINI
            SimulatedElm327(profile.copy(responseDelayMs = DEMO_RESPONSE_MS), SimulatedSx4(), RealClock)
        } else {
            val address = s.selectedAddress ?: throw IOException("Kein Adapter ausgewählt")
            bluetooth.connect(address, trace)
        }

    fun connect() {
        val s = _state.value
        if (s.connection != ConnState.DISCONNECTED) return
        if (!s.demoMode && !s.btPermission) {
            _state.update { it.copy(error = "Bluetooth-Berechtigung fehlt – bitte erlauben") }
            return
        }
        _state.update {
            it.copy(
                connection = ConnState.CONNECTING, error = null, adapter = null, vehicle = null, faults = null,
                clearMessage = null, liveValues = emptyList(), adapterReport = null, busy = "Verbinde …",
            )
        }
        // Neue Datei "SX4-Diagnose_<Datum>_<Uhrzeit>_<bt|demo>.txt", Zeit darin ab 0
        trace.restartClock()
        traceFiles.startSession(if (s.demoMode) "demo" else "bt")
        refreshSessions()
        viewModelScope.launch {
            try {
                val (adapter, vehicle) = bus.run {
                    val t = openTransport(s)
                    trace.log("Adapter: ${t.description}")
                    val sess = DiagSession(t, RealClock, trace)
                    session = sess
                    sess.open()
                    val vehicle = sess.readVehicle()
                    // Eigenheiten erst nach den ersten OBD-Antworten erfassen (Leerzeichen trotz ATS0 usw.)
                    sess.adapterInfo() to vehicle
                }
                _state.update {
                    it.copy(connection = ConnState.CONNECTED, adapter = adapter, vehicle = vehicle, busy = null,
                        error = vehicle.error)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            disconnecting = true
            try {
                liveJob?.cancelAndJoin()
                // Aufnahme ohne Endscan beenden, falls die Schleife sie nicht schon beendet hat
                withContext(NonCancellable) { bus.run { endRecording(scanEnd = false, note = "Verbindung getrennt") } }
            } finally {
                disconnecting = false
            }
            bus.run { closeSession() }
            trace.log("Getrennt")
            endTraceSession()
            _state.update { it.copy(connection = ConnState.DISCONNECTED, busy = null, live = false) }
        }
    }

    private fun closeSession() {
        session?.close()
        session = null
    }

    private fun endTraceSession() {
        traceFiles.endSession()
        refreshSessions()
    }

    private suspend fun fail(e: Exception) {
        if (BusRules.failAction(e, _state.value.connection) == BusRules.FailAction.IGNORE) return
        trace.log("FEHLER: ${e.message ?: e.toString()}")
        // Aufnahme vor dem Ende der Protokolldatei beenden: sonst fehlt dort die Zeile zum Wartungsbuch-Eintrag
        val end = RecordingEnd.afterLoop(closing, disconnecting, e)
        withContext(NonCancellable) {
            bus.run {
                endRecording(end.scanEnd, end.note)
                closeSession()
            }
        }
        endTraceSession()
        _state.update {
            it.copy(connection = ConnState.DISCONNECTED, error = BusRules.userMessage(e), busy = null, live = false)
        }
        liveJob?.cancel()
    }

    /** Einzelaktion im Bus-Thread; nur wenn verbunden, keine andere Aktion und keine Live-Abfrage läuft. */
    private fun op(label: String, block: (DiagSession) -> Unit) {
        val s = _state.value
        if (!BusRules.canStartAction(s.connection, s.busy, s.live)) return
        _state.update { it.copy(busy = label, error = null) }
        viewModelScope.launch {
            try {
                bus.run {
                    val sess = session ?: throw IOException("Nicht verbunden")
                    block(sess)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            } finally {
                _state.update { it.copy(busy = null) }
            }
        }
    }

    fun readVehicle() = op("Lese Fahrzeugdaten …") { sess ->
        val v = sess.readVehicle()
        // Neuere Bereitschaft auch in den Fehler-Stand übernehmen, sonst zeigt der Reiter Fahrzeug die ältere
        _state.update {
            it.copy(vehicle = v, error = v.error, faults = it.faults?.copy(readiness = v.readiness ?: it.faults.readiness))
        }
    }

    /** Liest nur – Fehlerspeicher, Freeze Frame, Bereitschaft. */
    fun readFaults() = op("Lese Fehlerspeicher …") { sess ->
        val f = sess.readFaults()
        _state.update { it.copy(faults = f) }
    }

    /**
     * Mode 04. [confirmation] entsteht nur im Rückfrage-Dialog, nachdem die Warnung zum
     * AU-Bereitschaftsstatus angezeigt und bestätigt wurde.
     */
    fun clearFaults(confirmation: ClearDtcConfirmation) = op("Lösche Fehlerspeicher …") { sess ->
        val (error, faults) = sess.clearFaults(confirmation)
        _state.update {
            it.copy(
                faults = faults,
                vehicle = it.vehicle?.copy(readiness = faults.readiness ?: it.vehicle.readiness),
                clearMessage = error?.let { e -> "Löschen fehlgeschlagen: $e" }
                    ?: "Fehlerspeicher gelöscht. Der AU-Bereitschaftsstatus ist zurückgesetzt.",
            )
        }
    }

    fun runAdapterCheck() = op("Adapter-Selbsttest …") { sess ->
        val report = sess.adapterCheck()
        _state.update { it.copy(adapterReport = report, adapter = sess.adapterInfo()) }
    }

    // ---------------------------------------------------------------- Live-Werte

    /** Liest die gewählten (sonst alle unterstützten) PIDs reihum, bis [stopLive]. Vom Nutzer ausgelöst. */
    fun startLive(pids: Set<Int>? = null) {
        stoppedByNotification = false
        startLiveLoop(pids)
    }

    private fun startLiveLoop(pids: Set<Int>?) {
        val s = _state.value
        val selection = pids ?: s.vehicle?.livePids.orEmpty()
        if (!BusRules.canStartLive(s.connection, s.busy, s.live, selection)) return
        liveSelection = selection
        // Rate der vorigen Abfrage nicht weiter anzeigen
        _state.update { it.copy(live = true, error = null, fuel = null, liveRateHz = 0.0) }
        // Laufnummer: nur die jeweils neueste Abfrage darf beim Ende "live" zurücksetzen und die Aufnahme beenden.
        // Sonst setzte eine auslaufende alte Schleife (Dashboard schnell zu und wieder auf) live = false für die neue.
        val run = ++liveRun
        val previous = liveJob
        liveJob = viewModelScope.launch {
            var lastRound = 0L
            var loopError: Exception? = null
            try {
                // im try: wird diese Schleife beim Warten abgebrochen, räumt ihr finally trotzdem auf
                previous?.cancelAndJoin()
                while (isActive && _state.value.live && run == liveRun) {
                    val t0 = System.nanoTime()
                    // Rate über die ganze Runde von Start zu Start (Bus-Zeit + Pause), so wie die CSV-Zeilen kommen
                    val sec = if (lastRound > 0) (t0 - lastRound) / 1e9 else 0.0
                    lastRound = t0
                    // Auswahl kann sich während der Abfrage ändern (Dashboard-Seite); Aufnahme-Spalten bleiben
                    val selection = liveSelection
                    val (round, rows) = bus.run {
                        val sess = session ?: throw IOException("Nicht verbunden")
                        val v = sess.readLive(schedule.next(selection, recordingPids))
                        recording?.add(v, System.currentTimeMillis())
                        v to recording?.rows
                    }
                    // Angezeigt wird nur die Auswahl: die reihum gelesenen Aufnahme-Werte würden in der Liste flackern.
                    // Verbrauch und Fahrt rechnen mit der ganzen Runde (0D/10/34 liest der schnelle Satz jede Runde).
                    val values = RecordingSchedule.shown(round, selection) { it.pid }
                    val tripStatus = trip?.let { t ->
                        t.add(round, System.currentTimeMillis())
                        TripStatus(t.durationMs, t.distanceKm, t.liters, t.averageL100, t.ranges())
                    }
                    _state.update {
                        it.copy(
                            liveValues = values, liveRateHz = if (sec > 0) 1.0 / sec else it.liveRateHz, fuel = Fuel.fromRound(round),
                            trip = tripStatus,
                            recording = it.recording?.let { r -> if (rows != null) r.copy(rows = rows) else r },
                        )
                    }
                    delay(LIVE_PAUSE_MS)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loopError = e
                fail(e)
            } finally {
                // Ohne Live keine Aufnahme: Anhalten, Trennen und Fehler beenden auch die Datei.
                // Endscan nur, wenn die Abfrage regulär endete (Anhalten/Beenden beenden die Aufnahme meist schon in stopLive).
                // live = false VOR dem Bus-Block: ein danach laufender startRecording-Block öffnet dann keine Datei mehr.
                // Eine überholte Schleife (neuere Laufnummer) fasst den Zustand der neuen Abfrage nicht an.
                if (run == liveRun) {
                    _state.update { it.copy(live = false) }
                    // App wird geschlossen: der Scope wird VOR onCleared abgebrochen (Lifecycle), das Flag closing käme
                    // zu spät, wenn die Schleife gerade in delay stand – deshalb auch den abgebrochenen Scope werten
                    val appClosing = closing || !viewModelScope.coroutineContext.isActive
                    val end = RecordingEnd.afterLoop(appClosing, disconnecting, loopError)
                    withContext(NonCancellable) {
                        bus.run { endRecording(end.scanEnd, end.note) }
                        _state.update { it.copy(recording = null) }
                        refreshRecordings()
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- CSV-Aufnahme

    /** Beginnt eine Aufnahme der laufenden Live-Abfrage (Spalten = gewählte Werte). */
    fun startRecording() {
        val s = _state.value
        if (!s.live || s.recording != null) return
        val label = if (s.demoMode) "demo" else "bt"
        // alle Werte des Fahrzeugs, nicht nur die sichtbare Seite (Fahrt 05.12.2026: 06/07/15 fehlten)
        val pids = RecordingSchedule.recordingPids(s.vehicle?.livePids.orEmpty(), liveSelection)
        val now = System.currentTimeMillis()
        _state.update { it.copy(recording = RecordingStatus(now, 0)) }
        viewModelScope.launch {
            // Live kann inzwischen beendet sein: dann keine Datei mehr öffnen
            bus.run {
                if (recording == null && _state.value.live) {
                    // erst Fehlerscan (nur lesen), dann die Datei: die erste Zeile kommt nach dem Scan
                    recording = ScannedRecording.start(session, recordFiles, pids, label, System::currentTimeMillis)
                    recordingPids = pids
                }
            }
            refreshRecordings()
        }
    }

    fun stopRecording() {
        viewModelScope.launch {
            bus.run { endRecording(scanEnd = true) }
            // Erst wenn die Datei zu ist: sonst wären Teilen/Löschen der noch offenen Datei kurz freigegeben
            _state.update { it.copy(recording = null) }
            refreshRecordings()
        }
    }

    /**
     * Beendet die Aufnahme; nur im Bus-Thread. [scanEnd]: Endscan lesen (Stopp, Anhalten, "Beenden"), sonst steht
     * [note] als Grund im Eintrag. Außer im Demo-Modus kommt ein Befund mit beiden Scans ins Wartungsbuch.
     */
    private fun endRecording(scanEnd: Boolean = true, note: String? = null) {
        recordingPids = emptySet()
        val rec = recording ?: return
        recording = null
        val entry = rec.stop(
            session = session, scanEnd = scanEnd, note = note, nowMs = System::currentTimeMillis,
            km = { maintenance.ensureLoaded().book.currentKm }, newId = { UUID.randomUUID().toString() },
        )
        when {
            entry != null -> maintenance.update { it.upsert(entry) }
                .onSuccess { trace.log("Wartungsbuch: ${entry.title}") }
                .onFailure { trace.log("Wartungsbuch-Eintrag nicht gespeichert: ${it.message}") }
            rec.rows > 0 -> trace.log("Fehlerscan nicht ins Wartungsbuch (Demo-Modus)")
        }
    }

    /** Löscht eine Aufzeichnung; nicht während einer Aufnahme (die neueste Datei wäre die laufende). */
    fun deleteRecording(file: File) {
        if (_state.value.recording != null) return
        viewModelScope.launch(Dispatchers.IO) {
            recordFiles.flush()
            if (file.parentFile == recordFiles.dir) file.delete()
            _recordings.value = recordFiles.sessions().map { RecordingFile(it, it.length()) }
        }
    }

    private fun refreshRecordings() {
        viewModelScope.launch(Dispatchers.IO) {
            recordFiles.flush()
            _recordings.value = recordFiles.sessions().map { RecordingFile(it, it.length()) }
        }
    }

    /**
     * Ändert die abgefragten PIDs einer laufenden Live-Abfrage ab dem nächsten Durchlauf (Dashboard-Seite gewechselt).
     * Läuft keine Abfrage, startet sie damit.
     */
    fun changeLiveSelection(pids: Set<Int>) {
        if (pids.isEmpty()) return
        when {
            _state.value.live -> liveSelection = pids
            // nach "Beenden" in der Benachrichtigung nicht von selbst wieder anlaufen
            !stoppedByNotification -> startLiveLoop(pids)
        }
    }

    /** Dashboard geöffnet: Fahrtwerte ab jetzt. Beim Drehen des Handys läuft die Fahrt weiter. */
    fun startTrip() {
        // Dashboard bewusst geöffnet: Abfrage darf (wieder) laufen
        stoppedByNotification = false
        if (trip != null) return
        trip = de.sx4diag.dash.Trip(System.currentTimeMillis())
        _state.update { it.copy(trip = null) }
    }

    /** Dashboard geschlossen: Fahrtwerte verwerfen, Abfrage (und Aufnahme) beenden. */
    fun closeDashboard() {
        trip = null
        _state.update { it.copy(trip = null) }
        stopLive()
    }

    fun stopLive() {
        _state.update { it.copy(live = false) }
        // Aufnahme gleich hier beenden: wird sofort neu gestartet, überspringt das finally der alten Schleife sie
        viewModelScope.launch {
            withContext(NonCancellable) {
                bus.run { endRecording(scanEnd = true) }
                // Wurde inzwischen neu gestartet (Dashboard sofort wieder offen, neue Aufnahme), deren Anzeige behalten
                if (!_state.value.live) _state.update { it.copy(recording = null) }
                refreshRecordings()
            }
        }
    }

    /** Dienst starten; geht das nicht (Android verweigert), läuft die Abfrage weiter, aber nur mit Bildschirm an. */
    private fun startLiveService(): Boolean = try {
        LiveService.start(getApplication())
        true
    } catch (e: Exception) {
        trace.log("Hintergrund-Dienst nicht gestartet: ${e.message ?: e}")
        _state.update { it.copy(error = "Abfrage läuft nur bei eingeschaltetem Bildschirm (Hintergrund-Dienst verweigert)") }
        false
    }

    override fun onCleared() {
        closing = true
        LiveControl.onStop = null
        LiveControl.onStartFailed = null
        LiveService.stop(getApplication())
        val job = liveJob
        job?.cancel()
        // Socket schließen, auch wenn der ViewModel-Scope schon beendet ist
        try {
            session?.close()
        } catch (_: Exception) {
        }
        // Aufräumen ohne den Main-Thread zu blockieren: bus.run gibt seine Sperre erst frei, wenn der Aufrufer (die
        // Live-Schleife, Main) weiterläuft – ein runBlocking auf Main wartete darauf vergeblich (Prüfer Vertrag 7).
        // Erst die Schleife auslaufen lassen (ihr finally beendet die Aufnahme mit "App geschlossen"), dann die Speicher.
        CoroutineScope(Dispatchers.Default).launch {
            withContext(NonCancellable) {
                withTimeoutOrNull(5000) { job?.join() }
                withTimeoutOrNull(5000) { bus.run { endRecording(scanEnd = false, note = "App geschlossen") } }
                traceFiles.endSession()
                traceFiles.shutdown()
                recordFiles.shutdown()
                bus.close()
            }
        }
        super.onCleared()
    }

    private companion object {
        const val PREF_DEVICE = "device"
        const val LIVE_PAUSE_MS = 50L

        /** Demo soll sich anfühlen wie der echte Adapter am SX4 (Mitschnitt: 70-140 ms je Anfrage). */
        const val DEMO_RESPONSE_MS = 90L
    }
}

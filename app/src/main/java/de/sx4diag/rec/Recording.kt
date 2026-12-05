package de.sx4diag.rec

import de.sx4diag.LiveValue
import de.sx4diag.core.TraceFileStore
import java.io.File
import java.time.ZoneId

/** Ablage der CSV-Aufzeichnungen: "SX4-Aufzeichnung_<Datum>_<Uhrzeit>_<bt|demo>.csv", die letzten [KEEP] bleiben. */
object Recordings {
    const val PREFIX = "SX4-Aufzeichnung_"
    const val SUFFIX = ".csv"
    const val KEEP = 30

    /** Eine Stunde mit allen Werten sind etwa 0,5 MB; 50 MB reichen für jede Fahrt. */
    const val MAX_BYTES = 50L * 1024 * 1024

    fun store(dir: File, nowMs: () -> Long = System::currentTimeMillis): TraceFileStore = TraceFileStore(
        dir, keep = KEEP, maxBytes = MAX_BYTES, nowMs = nowMs, prefix = PREFIX, suffix = SUFFIX,
        header = null, limitNote = "Aufnahme hier abgeschnitten",
    )
}

/**
 * Eine laufende Aufnahme: neue Datei in [store], Zeilen über [LiveRecorder]. Wird im Bus-Thread gestartet,
 * gefüttert und beendet – so kann kein Durchlauf nach dem Ende noch in die Datei geraten.
 * Ohne eine einzige Datenzeile wird die Datei beim Beenden gelöscht.
 */
class CsvRecording(
    private val store: TraceFileStore,
    pids: Set<Int>,
    /** "bt" oder "demo", landet im Dateinamen. */
    label: String,
    val startedAtMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    private val recorder: LiveRecorder

    init {
        store.startSession(label)
        recorder = LiveRecorder(pids, startedAtMs, store::append, zone)
    }

    val rows: Int get() = recorder.rows

    /** Dateiname der laufenden Aufnahme (wartet kurz, bis der Schreib-Thread die Datei angelegt hat). */
    fun fileName(): String? {
        store.flush(1000)
        return store.currentFile?.name
    }

    fun add(values: List<LiveValue>, atMs: Long) = recorder.add(values, atMs)

    fun stop() {
        store.endSession(discard = recorder.rows == 0)
    }
}

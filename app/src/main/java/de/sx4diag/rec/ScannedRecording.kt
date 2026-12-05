package de.sx4diag.rec

import de.sx4diag.DiagSession
import de.sx4diag.FaultInfo
import de.sx4diag.LiveValue
import de.sx4diag.core.TraceFileStore
import de.sx4diag.wartung.Entry
import java.time.ZoneId

/**
 * Eine CSV-Aufnahme mit Fehlerscan am Anfang und Ende (Vertrag 7) – ohne Android, damit gegen den Simulator testbar.
 * Nur im Bus-Thread benutzen. Der Scan liest nur (Mode 03, 07, 0A, Freeze Frame, PID 01), nie Mode 04.
 *
 * - Start: erst der Scan, dann die Datei – die erste Zeile kommt nach dem Scan, die CSV hat vorn keine Lücke.
 * - Ende: Scan nur, wenn die Verbindung noch steht und der Aufrufer ihn will (Stopp, Anhalten, "Beenden");
 *   bei Trennen, Fehler oder App-Ende stattdessen der Grund. Ergebnis ist der Wartungsbuch-Eintrag
 *   (einer je Aufnahme mit beiden Scans) – `null` im Demo-Modus und bei einer Aufnahme ohne Zeile (Datei verworfen).
 */
class ScannedRecording private constructor(
    private val csv: CsvRecording,
    val startScan: FaultScan,
    private val demoMode: Boolean,
) {
    val rows: Int get() = csv.rows
    val startedAtMs: Long get() = csv.startedAtMs

    fun add(values: List<LiveValue>, atMs: Long) = csv.add(values, atMs)

    /**
     * @param session aktuelle Sitzung, `null` = nicht (mehr) verbunden
     * @param scanEnd Endscan versuchen (sonst gilt [note] als Grund)
     */
    fun stop(
        session: DiagSession?,
        scanEnd: Boolean,
        note: String?,
        nowMs: () -> Long,
        km: () -> Int?,
        newId: () -> String,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Entry? {
        val rows = csv.rows
        val file = if (rows > 0) csv.fileName() else null
        var endNote = note
        val end = when {
            rows == 0 -> null // Datei wird verworfen, kein Eintrag – den Endscan auch nicht lesen
            !scanEnd -> null
            session == null -> null.also { endNote = "nicht verbunden" }
            else -> try {
                FaultScan(nowMs(), session.scanFaults("Ende"))
            } catch (e: Exception) {
                endNote = "Endscan fehlgeschlagen (${e.message ?: e})"
                null
            }
        }
        csv.stop()
        if (rows == 0 || !FaultScanReport.writesEntry(demoMode)) return null
        return FaultScanReport.entry(newId(), file ?: "unbekannt", startScan, end, endNote, km(), zone)
    }

    companion object {
        /** Startscan, dann die Datei öffnen. [label] "demo" = Demo-Modus (kein Wartungsbuch-Eintrag). */
        fun start(session: DiagSession?, store: TraceFileStore, pids: Set<Int>, label: String, nowMs: () -> Long): ScannedRecording {
            val scan = FaultScan(nowMs(), scan(session))
            return ScannedRecording(CsvRecording(store, pids, label, nowMs()), scan, demoMode = label == "demo")
        }

        private fun scan(session: DiagSession?): FaultInfo = try {
            session?.scanFaults("Start") ?: failed("nicht verbunden")
        } catch (e: Exception) {
            // Adapter weg o. ä.: Aufnahme trotzdem öffnen; die Live-Abfrage meldet den Fehler selbst
            failed(e.message ?: e.toString())
        }

        private fun failed(why: String) = FaultInfo(null, null, null, null, null, listOf("Fehlerscan: $why"))
    }
}

/** Wie eine Aufnahme endet: mit Endscan oder ohne, dann mit Grund im Wartungsbuch-Eintrag. */
data class RecordingEnd(val scanEnd: Boolean, val note: String?) {
    companion object {
        /** Aufnahme stoppen, Anhalten, "Beenden", Dashboard schließen: Endscan, solange verbunden. */
        val STOP = RecordingEnd(scanEnd = true, note = null)

        /**
         * Ende der Live-Abfrage (finally der Schleife bzw. Fehler). Kein Endscan, wenn die App geschlossen wird, gerade
         * getrennt wird oder die Abfrage mit Fehler endete – der Adapter ist dann weg oder soll nicht mehr warten.
         */
        fun afterLoop(closing: Boolean, disconnecting: Boolean, error: Throwable?): RecordingEnd = when {
            closing -> RecordingEnd(false, "App geschlossen")
            disconnecting -> RecordingEnd(false, "Verbindung getrennt")
            error != null -> RecordingEnd(false, "Abfrage mit Fehler beendet (${error.message ?: error})")
            else -> STOP
        }
    }
}

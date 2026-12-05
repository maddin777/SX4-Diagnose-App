package de.sx4diag.rec

import de.sx4diag.FaultInfo
import de.sx4diag.obd.DtcKind
import de.sx4diag.obd.DtcReadout
import de.sx4diag.wartung.Entry
import de.sx4diag.wartung.EntryKind
import de.sx4diag.wartung.PartDate
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Ein Fehlerscan (nur lesen: Mode 03, 07, 0A, Freeze Frame, PID 01) mit Zeitpunkt (Wanduhr, ms). */
data class FaultScan(val atMs: Long, val faults: FaultInfo)

/**
 * Texte zum Fehlerscan am Anfang und Ende einer Aufnahme – ohne Android, damit testbar.
 * Trace-Log: eine Zeile je Scan (plus je Teilfehler eine). Wartungsbuch: ein Befund je Aufnahme mit beiden Scans;
 * fehlt der Endscan (Trennen, Adapter weg, Fehler), steht dort der Grund.
 */
object FaultScanReport {

    private val TIME = DateTimeFormatter.ofPattern("HH:mm:ss")

    /** Ins Wartungsbuch nur bei echtem Auto: der Demo-Modus liest den simulierten SX4 (Trace-Log ja, Eintrag nein). */
    fun writesEntry(demoMode: Boolean): Boolean = !demoMode

    /** Zeilen fürs Trace-Log; [phase] = "Start" oder "Ende". */
    fun logLines(phase: String, f: FaultInfo): List<String> =
        listOf("Fehlerscan $phase: " + listOf(mil(f), dtcs(f.stored, DtcKind.STORED), dtcs(f.pending, DtcKind.PENDING), dtcs(f.permanent, DtcKind.PERMANENT), readiness(f))
            .joinToString(", ")) +
            f.errors.map { "Fehlerscan $phase nicht lesbar: $it" }

    /** Alle Codes eines Scans (gespeichert, anstehend, permanent), ohne Doppelte. */
    fun codes(f: FaultInfo): List<String> =
        listOfNotNull(f.stored, f.pending, f.permanent).flatMap { r -> r.dtcs.map { it.code } }.distinct()

    /**
     * Der Wartungsbuch-Eintrag zu einer Aufnahme (Art Befund). [end] = null: Endscan nicht möglich, Grund in [endNote].
     * @param file Dateiname der Aufnahme, damit Eintrag und CSV zusammenfinden
     */
    fun entry(
        id: String,
        file: String,
        start: FaultScan,
        end: FaultScan?,
        endNote: String?,
        km: Int?,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Entry {
        val all = (codes(start.faults) + (end?.let { codes(it.faults) } ?: emptyList())).distinct()
        val title = "Fehlerscan Aufnahme: " + (if (all.isEmpty()) "keine Fehler" else all.joinToString(", ")) +
            if (end == null) " (Ende nicht gelesen)" else ""
        val text = buildString {
            appendLine("Fehlerscan zur Aufnahme $file (nur gelesen, nichts gelöscht).")
            appendLine()
            appendScan("Start", start, zone)
            appendLine()
            if (end != null) appendScan("Ende", end, zone)
            else appendLine("Ende: nicht gelesen – ${endNote ?: "Verbindung vorher beendet"}.")
        }.trimEnd()
        val date = Instant.ofEpochMilli(start.atMs).atZone(zone).toLocalDate()
        return Entry(id = id, date = PartDate.of(date), km = km, kind = EntryKind.BEFUND, title = title, text = text)
    }

    private fun StringBuilder.appendScan(phase: String, s: FaultScan, zone: ZoneId) {
        val f = s.faults
        appendLine("$phase ${TIME.format(Instant.ofEpochMilli(s.atMs).atZone(zone))}:")
        appendLine("  ${mil(f)}")
        for (r in listOf(f.stored to DtcKind.STORED, f.pending to DtcKind.PENDING, f.permanent to DtcKind.PERMANENT)) {
            appendLine("  " + dtcs(r.first, r.second, detail = true))
        }
        appendLine("  " + readiness(f))
        // Freeze Frame nur mit auslösendem Fehler; ohne Fehler sind die Werte bedeutungslos
        f.freezeFrame?.takeIf { it.dtc != null }?.let { ff ->
            val values = ff.values.flatMap { v -> v.readings.map { "${it.label} ${it.formatted()}" } }
            appendLine("  Freeze Frame zu ${ff.dtc!!.code}: " + values.joinToString(", ").ifEmpty { "keine Werte" })
        }
        f.errors.forEach { appendLine("  nicht lesbar: $it") }
    }

    private fun mil(f: FaultInfo): String = f.readiness?.let {
        "Motorkontrollleuchte ${if (it.milOn) "AN" else "aus"}, ${it.dtcCount} Fehler laut Steuergerät"
    } ?: "Motorkontrollleuchte unbekannt"

    private fun dtcs(r: DtcReadout?, kind: DtcKind, detail: Boolean = false): String {
        val head = "${kind.title} (%02X)".format(kind.mode)
        return when {
            r == null -> "$head: nicht lesbar"
            !r.answered -> "$head: keine Antwort (nicht unterstützt)"
            r.dtcs.isEmpty() -> "$head: keine"
            else -> "$head: " + r.dtcs.joinToString(", ") { d ->
                val ecu = if (d.ecus.isEmpty()) null else "von " + d.ecus.joinToString("/")
                d.code + when {
                    detail -> " (" + listOfNotNull(ecu, d.category).joinToString(", ") + ")"
                    ecu != null -> " $ecu"
                    else -> ""
                }
            }
        }
    }

    private fun readiness(f: FaultInfo): String {
        val rd = f.readiness ?: return "Bereitschaft: nicht lesbar"
        return if (rd.allComplete) "Bereitschaft: alle ${rd.supported.size} abgeschlossen"
        else "Bereitschaft: nicht abgeschlossen ${rd.incomplete.joinToString(", ") { it.name }}"
    }
}

package de.sx4diag

import de.sx4diag.obd.Dtc
import de.sx4diag.obd.DtcKind
import de.sx4diag.obd.DtcReadout
import de.sx4diag.obd.FreezeFrame
import de.sx4diag.obd.Monitor
import de.sx4diag.obd.Pids
import de.sx4diag.obd.Readiness
import de.sx4diag.rec.FaultScan
import de.sx4diag.rec.FaultScanReport
import de.sx4diag.wartung.EntryKind
import de.sx4diag.wartung.PartDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

/** Vertrag 7: Texte zum Fehlerscan bei Start und Ende einer Aufnahme (Trace-Log und Wartungsbuch). */
class FaultScanReportTest {

    private val utc = ZoneOffset.UTC
    private val t0 = 1_796_400_000_000L // 2026-12-04 16:00:00 UTC

    private val monitors = listOf(
        Monitor("Zündaussetzer", true, true),
        Monitor("Katalysator", true, true),
        Monitor("Lambdasonde", true, true),
        Monitor("AGR", false, false),
    )
    private val clean = FaultInfo(
        stored = DtcReadout(DtcKind.STORED, emptyList()),
        pending = DtcReadout(DtcKind.PENDING, emptyList()),
        permanent = DtcReadout(DtcKind.PERMANENT, emptyList(), answered = false),
        freezeFrame = FreezeFrame(null, emptyList()),
        readiness = Readiness(milOn = false, dtcCount = 0, sparkIgnition = true, monitors = monitors),
        errors = emptyList(),
    )

    private val faulty = clean.copy(
        stored = DtcReadout(DtcKind.STORED, listOf(Dtc("P0301", listOf("7E8")))),
        pending = DtcReadout(DtcKind.PENDING, listOf(Dtc("P0420", listOf("7E8", "7E9")))),
        freezeFrame = FreezeFrame(Dtc("P0301", listOf("7E8")), listOfNotNull(Pids.decode(0x0C, intArrayOf(0x0B, 0xB8)))),
        readiness = Readiness(true, 1, true, monitors.map { if (it.name == "Katalysator") it.copy(complete = false) else it }),
    )

    @Test
    fun keineFehlerLogUndEintrag() {
        assertEquals(
            listOf(
                "Fehlerscan Start: Motorkontrollleuchte aus, 0 Fehler laut Steuergerät, gespeichert (03): keine, " +
                    "anstehend (noch nicht bestätigt) (07): keine, permanent (0A): keine Antwort (nicht unterstützt), " +
                    "Bereitschaft: alle 3 abgeschlossen",
            ),
            FaultScanReport.logLines("Start", clean),
        )
        val e = FaultScanReport.entry("id1", "SX4-Aufzeichnung_x.csv", FaultScan(t0, clean), FaultScan(t0 + 600_000, clean), null, 98_500, utc)
        assertEquals(EntryKind.BEFUND, e.kind)
        assertEquals("Fehlerscan Aufnahme: keine Fehler", e.title)
        assertEquals(PartDate(2026, 12, 4), e.date)
        assertEquals(98_500, e.km)
        assertEquals("id1", e.id)
        assertTrue(e.text, e.text.startsWith("Fehlerscan zur Aufnahme SX4-Aufzeichnung_x.csv (nur gelesen, nichts gelöscht)."))
        assertTrue(e.text, e.text.contains("Start 16:00:00:\n  Motorkontrollleuchte aus"))
        assertTrue(e.text, e.text.contains("Ende 16:10:00:\n  Motorkontrollleuchte aus"))
        assertFalse("ohne Fehler kein Freeze Frame", e.text.contains("Freeze Frame"))
    }

    @Test
    fun fehlerJeSteuergeraetMitFreezeFrame() {
        val log = FaultScanReport.logLines("Ende", faulty).single()
        assertTrue(log, log.contains("Motorkontrollleuchte AN, 1 Fehler laut Steuergerät"))
        assertTrue(log, log.contains("gespeichert (03): P0301 von 7E8"))
        assertTrue(log, log.contains("anstehend (noch nicht bestätigt) (07): P0420 von 7E8/7E9"))
        assertTrue(log, log.contains("Bereitschaft: nicht abgeschlossen Katalysator"))

        val e = FaultScanReport.entry("id2", "f.csv", FaultScan(t0, clean), FaultScan(t0 + 60_000, faulty), null, null, utc)
        // Codes aus beiden Scans im Titel
        assertEquals("Fehlerscan Aufnahme: P0301, P0420", e.title)
        assertNull(e.km)
        assertTrue(e.text, e.text.contains("gespeichert (03): P0301 (von 7E8, Zündsystem oder Zündaussetzer)"))
        assertTrue(e.text, e.text.contains("Freeze Frame zu P0301: Drehzahl 750 1/min"))
    }

    @Test
    fun teilfehler() {
        val partial = clean.copy(freezeFrame = null, permanent = null, errors = listOf("Freeze Frame: Zeitüberschreitung", "permanent: Zeitüberschreitung"))
        val log = FaultScanReport.logLines("Start", partial)
        assertEquals(3, log.size)
        assertTrue(log[0], log[0].contains("permanent (0A): nicht lesbar"))
        assertEquals("Fehlerscan Start nicht lesbar: Freeze Frame: Zeitüberschreitung", log[1])
        val e = FaultScanReport.entry("id3", "f.csv", FaultScan(t0, partial), FaultScan(t0, clean), null, null, utc)
        assertTrue(e.text, e.text.contains("  nicht lesbar: permanent: Zeitüberschreitung"))
    }

    @Test
    fun nichtsGelesenIstNichtKeineFehler() {
        // Zündung aus beim Stoppen: 03/07/0A ohne Antwort, 0101 nicht lesbar – der Endscan zählt als nicht gelesen
        val ignitionOff = clean.copy(
            stored = DtcReadout(DtcKind.STORED, emptyList(), answered = false),
            pending = DtcReadout(DtcKind.PENDING, emptyList(), answered = false),
            readiness = null,
            errors = listOf("Bereitschaft: NO DATA"),
        )
        val e = FaultScanReport.entry("n1", "f.csv", FaultScan(t0, clean), FaultScan(t0, ignitionOff), null, null, utc)
        assertEquals("Fehlerscan Aufnahme: keine Fehler (Ende nicht gelesen)", e.title)
        assertTrue(e.text, e.text.contains("Hinweis: Fehlerspeicher nicht gelesen"))
        // Startscan ganz gescheitert (Adapter weg), Ende auch nicht: nie "keine Fehler"
        val failed = FaultInfo(null, null, null, null, null, listOf("Fehlerscan: Zeitüberschreitung"))
        val e2 = FaultScanReport.entry("n2", "f.csv", FaultScan(t0, failed), null, "Verbindung getrennt", null, utc)
        assertEquals("Fehlerscan Aufnahme: keine Fehler gelesen (Start nicht gelesen, Ende nicht gelesen)", e2.title)
        // Fehler aus dem gelesenen Ende bleiben im Titel, der fehlende Start wird genannt
        val e3 = FaultScanReport.entry("n3", "f.csv", FaultScan(t0, failed), FaultScan(t0, faulty), null, null, utc)
        assertEquals("Fehlerscan Aufnahme: P0301, P0420 (Start nicht gelesen)", e3.title)
    }

    @Test
    fun endscanFehltMitHinweis() {
        val e = FaultScanReport.entry("id4", "f.csv", FaultScan(t0, faulty), null, "Verbindung getrennt", null, utc)
        assertEquals("Fehlerscan Aufnahme: P0301, P0420 (Ende nicht gelesen)", e.title)
        assertTrue(e.text, e.text.endsWith("Ende: nicht gelesen – Verbindung getrennt."))
        assertTrue(e.text, e.text.contains("Start 16:00:00:"))
        val e2 = FaultScanReport.entry("id5", "f.csv", FaultScan(t0, clean), null, null, null, utc)
        assertEquals("Fehlerscan Aufnahme: keine Fehler (Ende nicht gelesen)", e2.title)
    }
}

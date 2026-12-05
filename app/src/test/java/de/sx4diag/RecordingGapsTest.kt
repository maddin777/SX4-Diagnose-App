package de.sx4diag

import de.sx4diag.rec.CsvFormat
import de.sx4diag.rec.RecordingGaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingGapsTest {

    private fun resource(name: String) = javaClass.getResource(name)!!.readText(Charsets.UTF_8)

    /**
     * Echte Fahrt 04.12.2026, Bildschirm während der Aufnahme ausgeschaltet, App ohne Vordergrunddienst:
     * bis 667 s alle ~1,5 s eine Zeile, danach 3–7 s (Android drosselt), Ende bei 772,6 s mitten in der Fahrt.
     */
    @Test
    fun echteFahrtMitBildschirmAus() {
        val r = RecordingGaps.analyze(resource("/real/SX4-Aufzeichnung_2026-12-04_13-56-38-680_bt.csv"))
        assertEquals(490, r.rows)
        assertEquals(772.636, r.endS, 1e-9)
        assertEquals(1.47, r.medianIntervalS, 0.05)
        // erste Lücke: 667,421 -> 670,810 s; davor keine einzige
        assertEquals(667.421, r.gaps.first().fromS, 1e-9)
        assertEquals(670.810, r.gaps.first().toS, 1e-9)
        assertTrue(r.gaps.all { it.fromS >= 667.0 })
        // danach fast nur noch Lücken: 17 Abstände über 3 s (von Hand mit Python nachgezählt), der längste 6,94 s
        assertEquals(17, r.gaps.size)
        assertEquals(6.94, r.maxIntervalS, 0.01)
    }

    /**
     * Pixel 7 Pro, Demo-Modus, Vertrag 6 mit Vordergrunddienst: Aufnahme mit allen 26 Werten gestartet 23:09:37,
     * Bildschirm per Power-Taste aus um 23:09:48 (Gerät "Dozing"), Datei gezogen um 23:15:22 bei ausgeschaltetem
     * Bildschirm. Ohne Dienst kamen bei der echten Fahrt nach ~10 s Bildschirm aus nur noch Zeilen alle 3–7 s.
     */
    @Test
    fun pixelMitDienstUndBildschirmAus() {
        val r = RecordingGaps.analyze(resource("/real/SX4-Aufzeichnung_2026-12-04_23-09-37-795_demo.csv"))
        assertEquals(133, r.rows)
        assertTrue("über 5 min, davon ~5:34 Bildschirm aus: ${r.endS}", r.endS > 330.0)
        assertTrue("keine Lücke über 3 s: ${r.gaps}", r.gaps.isEmpty())
        // gleichmäßig wie mit Bildschirm an: 26 Werte im Demo ≈ 2,6 s je Runde, längster Abstand 2,731 s
        assertEquals(2.59, r.medianIntervalS, 0.05)
        assertEquals(2.731, r.maxIntervalS, 0.0005)
    }

    @Test
    fun gleichmaessigOhneLuecke() {
        val csv = CsvFormat.BOM + "Zeit [s];Uhrzeit;X\r\n" +
            (0..100).joinToString("\r\n") { i -> CsvFormat.number(i * 1.5, 3) + ";00:00:00,000;1" } + "\r\n"
        val r = RecordingGaps.analyze(csv)
        assertEquals(101, r.rows)
        assertEquals(150.0, r.endS, 1e-9)
        assertEquals(1.5, r.medianIntervalS, 1e-9)
        assertEquals(1.5, r.maxIntervalS, 1e-9)
        assertTrue(r.gaps.isEmpty())
    }

    @Test
    fun schwelleUndHinweiszeilen() {
        val csv = "Zeit [s];Uhrzeit\n1,000;a\n4,000;b\n# Größenlimit erreicht\n7,001;c\n"
        val r = RecordingGaps.analyze(csv)
        assertEquals(3, r.rows)
        // genau 3,0 s ist noch keine Lücke, 3,001 s schon
        assertEquals(1, r.gaps.size)
        assertEquals(4.0, r.gaps.single().fromS, 1e-9)
        assertEquals(3.001, r.maxIntervalS, 1e-9)
        assertEquals(0, RecordingGaps.analyze("Zeit [s];Uhrzeit\n").rows)
    }
}

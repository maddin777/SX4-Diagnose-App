package de.sx4diag

import de.sx4diag.rec.CsvFormat
import de.sx4diag.rec.LiveRecorder
import de.sx4diag.rec.RecordingGaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Vertrag 7, Einheit 5: Aufnahme am Pixel 7 Pro (Android 17, Demo-Modus, 05.12.2026) über das Dashboard, Seite
 * "Motor", nach etwa 25 s auf "Verbrauch" gewischt, dann gestoppt. Trotz Dashboard-Seite hat die Datei alle Werte.
 */
class PixelAllValuesRecordingTest {

    private val csv = javaClass.getResource("/real/SX4-Aufzeichnung_2026-12-05_17-54-17-383_demo.csv")!!.readText(Charsets.UTF_8)
    private val header = csv.lineSequence().first().removePrefix(CsvFormat.BOM).split(';')
    private val rows = csv.lines().drop(1).filter { it.isNotBlank() }.map { it.split(';') }

    private fun filled(col: String) = header.indexOf(col).also { assertTrue(col, it >= 0) }.let { i -> rows.count { it[i].isNotEmpty() } }

    @Test
    fun alleSpaltenMitWerten() {
        assertEquals(32, header.size)
        assertEquals(70, rows.size)
        // Werte, die eine Dashboard-Seite "Motor" nicht abfragt, sind trotzdem da (wie 06/07/15, die der Fahrt 05.12. fehlten)
        for (c in listOf("Drosselklappe (relativ) [%]", "Luftmasse [g/s]", "Geschwindigkeit [km/h]")) assertTrue(c, c in header)
        val alwaysEmpty = header.indices.filter { c -> rows.all { it[c].isEmpty() } }.map { header[it] }
        // nur, was auch bei jeder Abfrage leer bliebe: Sonde 2 ohne Regelung, l/100 km im Stand
        assertEquals(listOf("Lambdasonde Bank 1 Sonde 2 Kurzzeit-Korrektur [%]", LiveRecorder.FUEL_L100), alwaysEmpty)
    }

    @Test
    fun schnellerSatzJedeZeileRestReihum() {
        // Kontext und Verbrauch in jeder Zeile (schneller Satz) – auch nach dem Seitenwechsel
        for (c in listOf("Drehzahl [1/min]", "Geschwindigkeit [km/h]", "Luftmasse [g/s]", LiveRecorder.FUEL_LPH)) {
            assertEquals(c, rows.size, filled(c))
        }
        // übrige Werte etwa jede 5. Zeile (18 übrige / 4 je Runde)
        val rest = filled("Drosselklappe (relativ) [%]")
        assertTrue("$rest", rest in 12..20)
    }

    /** Protokoll derselben Sitzung am Pixel: beide Scans, kein Eintrag im Demo-Modus, nie Mode 04. */
    @Test
    fun protokollMitBeidenScansOhneMode04() {
        val trace = javaClass.getResource("/real/SX4-Diagnose_2026-12-05_17-53-28-057_demo.txt")!!.readText(Charsets.UTF_8).lines()
        val start = trace.indexOfFirst { it.contains("Fehlerscan Start: ") }
        val end = trace.indexOfFirst { it.contains("Fehlerscan Ende: ") }
        assertTrue("Startscan", start >= 0)
        assertTrue("Endscan nach dem Start", end > start)
        assertTrue(trace[start], trace[start].contains("gespeichert (03): P0420") && trace[start].contains("anstehend (noch nicht bestätigt) (07): P0301"))
        assertTrue(trace.any { it.contains("Fehlerscan nicht ins Wartungsbuch (Demo-Modus)") })
        assertTrue("kein Eintrag geschrieben", trace.none { it.contains("Wartungsbuch: Fehlerscan") })
        val sent = trace.mapNotNull { Regex("""\sTX (\S+)""").find(it)?.groupValues?.get(1) }
        assertTrue(sent.size > 100)
        assertTrue("nie Mode 04", sent.none { it.startsWith("04") })
        // Scan liest 03, 07, 0A, Freeze Frame und 0101
        for (c in listOf("03", "07", "0A", "0101")) assertTrue(c, c in sent)
        assertTrue(sent.any { it.startsWith("02") })
    }

    @Test
    fun keineLueckeErsteZeileNachDemStartscan() {
        val r = RecordingGaps.analyze(csv)
        assertEquals(70, r.rows)
        assertTrue("${r.maxIntervalS}", r.maxIntervalS < 1.5)
        assertTrue(r.gaps.isEmpty())
        // Zeit zählt ab Ende des Startscans: die erste Zeile kommt nach einer Runde
        assertTrue(rows.first()[0], rows.first()[0].replace(",", ".").toDouble() < 1.5)
    }
}

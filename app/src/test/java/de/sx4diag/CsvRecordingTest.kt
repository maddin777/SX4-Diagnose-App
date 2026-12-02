package de.sx4diag

import de.sx4diag.obd.Pids
import de.sx4diag.rec.CsvFormat
import de.sx4diag.rec.LiveRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class CsvRecordingTest {

    private fun ints(hex: String) = hex.split(" ").map { it.toInt(16) }.toIntArray()
    private fun lv(pid: Int, hex: String) = LiveValue(pid, Pids.decode(pid, ints(hex)), null)

    private val pids = setOf(0x34, 0x0C, 0x03, 0x10, 0x15, 0x0D)

    private fun record(vararg rounds: Pair<Long, List<LiveValue>>): List<String> {
        val lines = mutableListOf<String>()
        val rec = LiveRecorder(pids, startedAtMs = 1_000, write = { lines += it }, zone = ZoneOffset.UTC)
        rounds.forEach { (at, values) -> rec.add(values, at) }
        assertEquals(rounds.size, rec.rows)
        return lines
    }

    @Test
    fun kopfzeileUndEineZeileJeDurchlauf() {
        val round = listOf(
            lv(0x03, "02 00"), lv(0x0C, "0B B8"), lv(0x0D, "00"), lv(0x10, "01 04"), lv(0x15, "8C FF"), lv(0x34, "80 00 80 00"),
        )
        val lines = record(2_234L to round, 4_000L to round)
        assertEquals(3, lines.size)
        assertTrue("BOM vorn", lines[0].startsWith(CsvFormat.BOM))
        // Spalten in Leserichtung (PID aufsteigend), PID 15 und 34 mit je zwei festen Spalten, Verbrauch am Ende
        assertEquals(
            "Zeit [s];Uhrzeit;Regelkreisstatus;Drehzahl [1/min];Geschwindigkeit [km/h];Luftmasse [g/s];" +
                "Lambdasonde Bank 1 Sonde 2 Spannung [V];Lambdasonde Bank 1 Sonde 2 Kurzzeit-Korrektur [%];" +
                "Lambda Bank 1 Sonde 1;Sondenstrom Bank 1 Sonde 1 [mA];Verbrauch berechnet [l/h];Verbrauch berechnet [l/100 km]",
            lines[0].removePrefix(CsvFormat.BOM),
        )
        // 1,234 s nach Start; Uhrzeit (UTC) 00:00:02,234; 0BB8 = 3000 / 4 = 750; 8C FF: 0,700 V, Sonde ohne Regelung -> leer;
        // Lambda 1,000; Verbrauch 2,6 g/s -> 0,87 l/h, im Stand kein l/100 km
        assertEquals(
            "1,234;00:00:02,234;geregelt – warm, Lambdaregelung aktiv;750;0;2,60;0,700;;1,000;0,00;0,87;",
            lines[1],
        )
        assertTrue(lines[2], lines[2].startsWith("3,000;00:00:04,000;"))
    }

    @Test
    fun fehlenderWertGibtLeereZelle() {
        // Drehzahl mit Lesefehler, Breitbandsonde fehlt ganz: leere Zellen, Verbrauch dann mit Lambda 1,0
        val lines = record(
            2_000L to listOf(lv(0x03, "01 00"), LiveValue(0x0C, null, "NO DATA"), lv(0x0D, "64"), lv(0x10, "05 DC"), lv(0x15, "5A 83")),
        )
        // 05DC = 15,00 g/s -> 5,03 l/h, bei 100 km/h 5,0 l/100 km; 5A 83: 0,450 V, Kurzzeit +2,3 %
        assertEquals("1,000;00:00:02,000;ungeregelt – Kaltstart/Warmlauf;;100;15,00;0,450;2,3;;;5,03;5,0", lines[1])
        assertEquals(lines[0].split(";").size, lines[1].split(";").size)
    }

    @Test
    fun ohneLuftmasseKeineVerbrauchsspalten() {
        val lines = mutableListOf<String>()
        val rec = LiveRecorder(setOf(0x05, 0x42), 0, { lines += it }, ZoneOffset.UTC)
        rec.add(listOf(lv(0x05, "80"), lv(0x42, "37 14")), 500)
        assertEquals("Zeit [s];Uhrzeit;Kühlmitteltemperatur [°C];Steuergerätespannung [V]", lines[0].removePrefix(CsvFormat.BOM))
        assertEquals("0,500;00:00:00,500;88;14,10", lines[1])
    }

    @Test
    fun escaping() {
        assertEquals("\"a;b\"", CsvFormat.escape("a;b"))
        assertEquals("\"x\"\"y\"", CsvFormat.escape("x\"y"))
        assertEquals("\"z\nw\"", CsvFormat.escape("z\nw"))
        assertEquals("geregelt, aber Sondenfehler – Fehlerspeicher lesen", CsvFormat.escape("geregelt, aber Sondenfehler – Fehlerspeicher lesen"))
        assertEquals("1;\"a;b\";", CsvFormat.line(listOf("1", "a;b", "")))
    }

    @Test
    fun jedeAusgabeHatEineFesteSpalte() {
        // Was decode liefert, muss in den Spalten des PIDs stehen (Bezeichnung und Einheit), sonst ginge es in der CSV verloren
        for (def in Pids.all.values) {
            for (fill in listOf(0x00, 0x80, 0xFF)) {
                val v = Pids.decode(def.pid, IntArray(def.bytes) { fill }) ?: continue
                for (r in v.readings) {
                    assertTrue("%02X %s".format(def.pid, r.label), def.columns.any { it.label == r.label && it.unit == r.unit })
                }
            }
        }
    }
}

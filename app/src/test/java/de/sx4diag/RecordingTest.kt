package de.sx4diag

import de.sx4diag.core.TraceLog
import de.sx4diag.rec.CsvFormat
import de.sx4diag.rec.CsvRecording
import de.sx4diag.rec.Recordings
import de.sx4diag.sim.AdapterProfile
import de.sx4diag.sim.SimulatedElm327
import de.sx4diag.sim.SimulatedSx4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.ZoneOffset

/** Aufnahme als Datei, so wie sie die App im Demo-Modus macht: simulierter Mini-Adapter + simulierter SX4. */
class RecordingTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private var now = 1_764_680_000_000L // 02.12.2025 12:53:20 UTC

    private fun demoSession(): Pair<DiagSession, VehicleInfo> {
        val clock = FakeClock()
        val s = DiagSession(SimulatedElm327(AdapterProfile.OBD_II_MINI, SimulatedSx4(), clock), clock, TraceLog(clock))
        s.open()
        return s to s.readVehicle()
    }

    @Test
    fun demoAufnahmeErgibtLesbareCsv() {
        val (s, v) = demoSession()
        val store = Recordings.store(tmp.root) { now }
        val rec = CsvRecording(store, v.livePids, "demo", now, ZoneOffset.UTC)
        repeat(3) {
            now += 2500
            rec.add(s.readLive(v.livePids), now)
        }
        assertEquals(3, rec.rows)
        rec.stop()
        assertTrue(store.flush())

        val f = store.sessions().single()
        assertTrue(f.name, f.name.startsWith("SX4-Aufzeichnung_") && f.name.endsWith("_demo.csv"))
        val text = f.readText(Charsets.UTF_8)
        assertTrue("BOM", text.startsWith(CsvFormat.BOM))
        val lines = text.removePrefix(CsvFormat.BOM).lines().filter { it.isNotEmpty() }
        assertEquals("Kopf + 3 Durchläufe", 4, lines.size)
        val head = lines[0].split(";")
        lines.forEach { assertEquals(it, head.size, it.split(";").size) }
        // alle 26 PIDs des SX4, die die App umrechnet (15 und 34 mit je zwei Spalten), dazu Zeit, Uhrzeit, Verbrauch
        assertEquals(26, v.livePids.size)
        assertEquals(2 + 26 + 2 + 2, head.size)
        val row = lines[1].split(";")
        fun cell(col: String) = row[head.indexOf(col).also { assertTrue(col, it >= 0) }]
        assertEquals("2,500", cell("Zeit [s]"))
        assertEquals("12:53:22,500", cell("Uhrzeit"))
        assertEquals("geregelt – warm, Lambdaregelung aktiv", cell("Regelkreisstatus"))
        assertEquals("88", cell("Kühlmitteltemperatur [°C]"))
        assertEquals("23,5", cell("Motorlast (absolut) [%]"))
        // Leer bleibt nur, was der Wagen nicht liefert: Kurzzeit-Korrektur der Sonde hinter dem Kat, l/100 km im Stand
        val empty = head.filterIndexed { i, _ -> row[i].isEmpty() }
        assertEquals(listOf("Lambdasonde Bank 1 Sonde 2 Kurzzeit-Korrektur [%]", "Verbrauch berechnet [l/100 km]"), empty)
        store.shutdown()
    }

    @Test
    fun leereAufnahmeHinterlaesstKeineDatei() {
        val (_, v) = demoSession()
        val store = Recordings.store(tmp.root) { now }
        CsvRecording(store, v.livePids, "bt", now).stop()
        assertTrue(store.flush())
        assertTrue(store.sessions().isEmpty())
        store.shutdown()
    }

    @Test
    fun nurDieLetzten30Bleiben() {
        val (s, v) = demoSession()
        val store = Recordings.store(tmp.root) { now }
        val values = s.readLive(setOf(0x05))
        repeat(31) {
            now += 60_000
            CsvRecording(store, setOf(0x05), "bt", now).apply { add(values, now + 1000); stop() }
        }
        assertTrue(store.flush())
        val files = store.sessions()
        assertEquals(Recordings.KEEP, files.size)
        assertTrue(files.all { it.name.startsWith("SX4-Aufzeichnung_") && it.name.endsWith("_bt.csv") })
        assertTrue(v.livePids.isNotEmpty())
        store.shutdown()
    }
}

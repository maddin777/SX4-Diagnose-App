package de.sx4diag

import de.sx4diag.core.TraceLog
import de.sx4diag.dash.DashPages
import de.sx4diag.rec.CsvFormat
import de.sx4diag.rec.LiveRecorder
import de.sx4diag.rec.RecordingSchedule
import de.sx4diag.sim.AdapterProfile
import de.sx4diag.sim.SimulatedElm327
import de.sx4diag.sim.SimulatedSx4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

/** Vertrag 7: Aufnahme mit allen Werten – Seite und Kontext schnell, der Rest reihum. */
class RecordingScheduleTest {

    /** Eine Aufnahme mit 28 PIDs (der echte SX4 hat 26 anzeigbare), hier nur als Menge. */
    private val all = (0x06..0x1F).toSet() + RecordingSchedule.FAST
    private val page = setOf(0x0B, 0x0E, 0x11) // irgendeine Seite

    @Test
    fun ohneAufnahmeGenauDieAuswahl() {
        val s = RecordingSchedule()
        repeat(5) { assertEquals(page, s.next(page, emptySet())) }
    }

    @Test
    fun aufnahmeSpaltenSindAlleWerteUnabhaengigVonDerAuswahl() {
        val vehicle = setOf(0x04, 0x05, 0x06, 0x07, 0x0C, 0x0D, 0x10, 0x15, 0x34)
        assertEquals(vehicle, RecordingSchedule.recordingPids(vehicle, setOf(0x0C)))
        assertEquals(vehicle, RecordingSchedule.recordingPids(vehicle, vehicle))
        // ohne Fahrzeugdaten bleibt nur die Auswahl
        assertEquals(setOf(0x0C), RecordingSchedule.recordingPids(emptySet(), setOf(0x0C)))
    }

    @Test
    fun schnellerSatzJedeRundeRestReihum() {
        val s = RecordingSchedule(perRound = 4)
        val fast = page + RecordingSchedule.FAST
        val rest = all - fast
        val rounds = (0 until 40).map { s.next(page, all) }
        for (r in rounds) {
            assertTrue("Seite und Kontext jede Runde", r.containsAll(fast))
            assertEquals("genau 4 übrige je Runde", 4, (r - fast).size)
            assertTrue(all.containsAll(r))
        }
        // jeder übrige PID spätestens alle ceil(rest / 4) Runden
        val maxGap = (rest.size + 3) / 4
        for (pid in rest) {
            val at = rounds.indices.filter { pid in rounds[it] }
            assertTrue("$pid gelesen", at.isNotEmpty())
            assertTrue("$pid am Anfang", at.first() < maxGap)
            at.zipWithNext().forEach { (a, b) -> assertTrue("$pid Abstand ${b - a} > $maxGap", b - a <= maxGap) }
        }
    }

    @Test
    fun seitenwechselMachtReiheWeiter() {
        val s = RecordingSchedule(perRound = 4)
        val seen = mutableSetOf<Int>()
        // jede Runde eine andere Seite: trotzdem kommt jeder PID in wenigen Runden dran
        val pages = listOf(page, setOf(0x0C), setOf(0x0B, 0x0F), page)
        repeat(12) { seen += s.next(pages[it % pages.size], all) }
        assertEquals(all, seen)
    }

    @Test
    fun anzeigeNurDieAuswahl() {
        val s = RecordingSchedule()
        val selection = setOf(0x0B, 0x0C)
        val round = s.next(selection, all).toList()
        assertTrue("Runde liest mehr als die Auswahl", round.size > selection.size)
        assertEquals(selection.toList(), RecordingSchedule.shown(round.sorted(), selection) { it })
    }

    @Test
    fun allesGewaehltKeinRest() {
        val s = RecordingSchedule()
        assertEquals(all, s.next(all, all))
        // weniger übrige als je Runde: alle jede Runde, keiner doppelt (Menge)
        val few = setOf(0x0C, 0x0D, 0x05, 0x10, 0x34, 0x06, 0x07)
        assertEquals(few, s.next(setOf(0x0C), few))
    }

    /** Ablauf wie in der App gegen den simulierten SX4: Dashboard-Seite sichtbar, Aufnahme mit allen Werten. */
    @Test
    fun simulatorAufnahmeHatAlleSpaltenMitWerten() {
        val clock = FakeClock()
        val session = DiagSession(SimulatedElm327(AdapterProfile.OBD_II_MINI, SimulatedSx4(), clock), clock, TraceLog(clock))
        session.open()
        val vehicle = session.readVehicle()
        val selection = DashPages.queryPids(DashPages.all.first(), vehicle.livePids) // Seite "Motor"
        val recording = RecordingSchedule.recordingPids(vehicle.livePids, selection)
        assertEquals(vehicle.livePids, recording)

        val lines = mutableListOf<String>()
        val rec = LiveRecorder(recording, startedAtMs = 0, write = { lines += it }, zone = ZoneOffset.UTC)
        val s = RecordingSchedule()
        repeat(12) { i -> rec.add(session.readLive(s.next(selection, recording)), (i + 1) * 1_000L) }

        val header = lines[0].removePrefix(CsvFormat.BOM).split(';')
        val rows = lines.drop(1).map { it.split(';') }
        assertEquals(12, rows.size)
        // jede Spalte (alle PIDs + Verbrauch) hat mindestens einen Wert. Ausnahmen, die auch mit jeder Runde leer wären:
        // Kurzzeit-Korrektur der Spannungssonde 2 (ohne Regelung leer) und l/100 km (der simulierte SX4 steht)
        val alwaysEmpty = header.indices.filter { c -> rows.all { it[c].isEmpty() } }.map { header[it] }
        assertEquals(
            listOf("Lambdasonde Bank 1 Sonde 2 Kurzzeit-Korrektur [%]", LiveRecorder.FUEL_L100),
            alwaysEmpty,
        )
        assertTrue("alle PIDs gelesen", rows.size >= 12 && header.size > 30)
        assertTrue(header.contains(LiveRecorder.FUEL_LPH))
        // die Seite und der Verbrauch sind in jeder Zeile gefüllt
        val pageCols = header.indices.filter { header[it] == "Drehzahl [1/min]" || header[it] == LiveRecorder.FUEL_LPH }
        assertEquals(2, pageCols.size)
        rows.forEach { r -> pageCols.forEach { c -> assertTrue(header[c], r[c].isNotEmpty()) } }
    }
}

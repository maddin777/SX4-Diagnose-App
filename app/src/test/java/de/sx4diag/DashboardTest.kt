package de.sx4diag

import de.sx4diag.core.TraceLog
import de.sx4diag.dash.DashPages
import de.sx4diag.dash.Level
import de.sx4diag.dash.TileSource
import de.sx4diag.obd.Readiness
import de.sx4diag.sim.AdapterProfile
import de.sx4diag.sim.SimulatedElm327
import de.sx4diag.sim.SimulatedSx4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardTest {

    private fun demo(): Pair<DiagSession, VehicleInfo> {
        val clock = FakeClock()
        val s = DiagSession(SimulatedElm327(AdapterProfile.OBD_II_MINI, SimulatedSx4(), clock), clock, TraceLog(clock))
        s.open()
        return s to s.readVehicle()
    }

    @Test
    fun sechsSeitenFuerDenSx4() {
        val (_, v) = demo()
        val pages = DashPages.forVehicle(v.supportedPids, v.readiness != null)
        assertEquals(
            listOf("Motor", "Verbrauch", "Gemisch und Abgas", "Last und Zündung", "Elektrik und Umgebung", "AU-Bereitschaft"),
            pages.map { it.title },
        )
        // Der SX4 meldet alles, was die Seiten brauchen: keine Kachel fällt weg
        assertEquals(DashPages.all, pages)
        pages.forEach { assertTrue(it.title, it.tiles.size in 3..6) }
    }

    @Test
    fun jedeSeiteFragtNurIhreWerteAb() {
        val (s, v) = demo()
        val pages = DashPages.forVehicle(v.supportedPids, true)
        val motor = DashPages.queryPids(pages[0], v.supportedPids)
        // Kühlmittel, Regelkreis, Drehzahl, Ansaugluft, Laufzeit + Geschwindigkeit (Deutung), Luftmasse und Lambda (Fahrtschnitt)
        assertEquals(setOf(0x03, 0x05, 0x0C, 0x0D, 0x0F, 0x10, 0x1F, 0x34), motor)
        // Verbrauch: Luftmasse, Lambda, Geschwindigkeit + Kühlmittel, Drehzahl für die Deutung
        assertEquals(setOf(0x05, 0x0C, 0x0D, 0x10, 0x34), DashPages.queryPids(pages[1], v.supportedPids))
        for (p in pages) {
            val pids = DashPages.queryPids(p, v.supportedPids)
            assertTrue("${p.title}: ${pids.size} PIDs", pids.size <= 11)
            assertTrue(p.title, pids.containsAll(DashPages.FUEL_PIDS))
            assertTrue(p.title, pids.size < v.livePids.size)
            // Alle Kacheln bekommen aus genau dieser Abfrage ihren Wert
            val values = s.readLive(pids)
            assertEquals(pids, values.map { it.pid }.toSet())
            for (t in p.tiles) {
                val tv = DashPages.valueOf(t, values, v.readiness)
                val standstill = t.source is TileSource.FuelPer100 || t.source is TileSource.TripAverage
                if (!standstill) assertNotEquals("${p.title}/${t.title}", "–", tv.value)
                assertNotNull("${p.title}/${t.title} ohne Deutung", tv.verdict)
                assertTrue("${p.title}/${t.title}", tv.verdict!!.text.isNotBlank())
            }
        }
    }

    @Test
    fun kachelwerteImDemo() {
        val (s, v) = demo()
        val pages = DashPages.forVehicle(v.supportedPids, true)
        val values = s.readLive(DashPages.queryPids(pages[0], v.supportedPids))
        val kuehl = DashPages.valueOf(pages[0].tiles[0], values, v.readiness)
        assertEquals("88", kuehl.value)
        assertEquals("°C", kuehl.unit)
        assertEquals(Level.GOOD, kuehl.verdict!!.level)
        // Regelkreis: kurzer Zustand auf der Kachel, Deutung darunter
        val rk = DashPages.valueOf(pages[0].tiles[1], values, v.readiness)
        assertEquals("geregelt", rk.value)
        assertTrue(rk.verdict!!.text.contains("warm"))
        // Verbrauch im Stand: l/h ja, l/100 km mit Erklärung
        val vals2 = s.readLive(DashPages.queryPids(pages[1], v.supportedPids))
        assertEquals("–", DashPages.valueOf(pages[1].tiles[0], vals2, null).value)
        assertTrue(DashPages.valueOf(pages[1].tiles[0], vals2, null).verdict!!.text.contains("km/h"))
        assertTrue(DashPages.valueOf(pages[1].tiles[1], vals2, null).value.matches(Regex("0,8\\d")))
        assertEquals("6,4", DashPages.valueOf(pages[1].tiles[2], vals2, null, tripAverageL100 = 6.43).value)
        // auch der Fahrtschnitt bekommt eine Deutung, sobald er einen Wert hat
        assertEquals(Level.NEUTRAL, DashPages.valueOf(pages[1].tiles[2], vals2, null, tripAverageL100 = 6.43).verdict!!.level)
        assertEquals(Level.GOOD, DashPages.valueOf(pages[1].tiles[2], vals2, null, tripAverageL100 = 5.2).verdict!!.level)
        // Lesefehler: Strich und Grund
        val err = DashPages.valueOf(pages[0].tiles[0], listOf(LiveValue(0x05, null, "NO DATA")), null)
        assertEquals("–", err.value)
        assertTrue(err.verdict!!.text.contains("NO DATA"))
    }

    @Test
    fun wagenOhneWerteVerliertKacheln() {
        val (_, v) = demo()
        // ohne Breitbandsonde (34) und ohne Luftmasse (10)
        val supported = v.supportedPids - 0x34 - 0x10
        val pages = DashPages.forVehicle(supported, hasReadiness = false)
        val gemisch = pages.single { it.title == "Gemisch und Abgas" }
        assertEquals(4, gemisch.tiles.size)
        assertFalse(gemisch.tiles.any { (it.source as? TileSource.Pid)?.pid == 0x34 })
        val verbrauch = pages.single { it.title == "Verbrauch" }
        assertEquals(listOf("Geschwindigkeit"), verbrauch.tiles.map { it.title })
        assertFalse(pages.single { it.title == "AU-Bereitschaft" }.tiles.any { it.source == TileSource.ReadinessMonitors })
        // Wagen ohne die AU-Zähler und ohne Bereitschaft: Seite verschwindet
        val ohneAu = DashPages.forVehicle(supported - 0x21 - 0x30 - 0x31, hasReadiness = false)
        assertFalse(ohneAu.any { it.title == "AU-Bereitschaft" })
        assertFalse(DashPages.queryPids(gemisch, supported).contains(0x34))
    }

    @Test
    fun pruefprogramme() {
        // Echter SX4 am 02.12.2026: 41 01 00 07 61 21 -> Kat und Lambdasonde offen, MIL aus
        val echt = DashPages.readinessValue(Readiness.decode(0x00, 0x07, 0x61, 0x21))
        assertEquals("4/6", echt.value)
        assertEquals(Level.HINT, echt.verdict!!.level)
        assertTrue(echt.verdict!!.text, echt.verdict!!.text.startsWith("offen: Katalysator, Lambdasonde"))
        // Demo: alles fertig, aber MIL an (erfundener P0420)
        val (_, v) = demo()
        assertEquals(Level.WARN, DashPages.readinessValue(v.readiness).verdict!!.level)
        assertEquals("–", DashPages.readinessValue(null).value)
    }
}

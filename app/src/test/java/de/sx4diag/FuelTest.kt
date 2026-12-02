package de.sx4diag

import de.sx4diag.obd.Pids
import de.sx4diag.rec.Fuel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verbrauch aus Luftmasse, Super E5 (14,4 kg Luft je kg, 0,745 kg/l). Beispiele von Hand gerechnet. */
class FuelTest {

    private fun lv(pid: Int, hex: String) =
        LiveValue(pid, Pids.decode(pid, hex.split(" ").map { it.toInt(16) }.toIntArray()), null)

    @Test
    fun leerlaufImStand() {
        // 2,6 g/s Luft / 14,4 = 0,18056 g/s Benzin; × 3600 = 650,0 g/h; / 745 g/l = 0,8725 l/h
        assertEquals(0.8725, Fuel.litersPerHour(2.6, 1.0), 1e-4)
        assertEquals(0.8725, Fuel.litersPerHour(2.6, null), 1e-4) // ohne Lambda wie 1,0
        assertNull("im Stand kein l/100 km", Fuel.litersPer100Km(0.8547, 0.0))
        assertNull(Fuel.litersPer100Km(0.8547, 3.0))
        assertNull(Fuel.litersPer100Km(0.8547, null))
    }

    @Test
    fun fahrtMit100() {
        // 15 g/s / 14,4 = 1,04167 g/s; × 3600 = 3750 g/h; / 745 = 5,0336 l/h; bei 100 km/h = 5,03 l/100 km
        val lph = Fuel.litersPerHour(15.0, 1.0)
        assertEquals(5.0336, lph, 1e-4)
        assertEquals(5.0336, Fuel.litersPer100Km(lph, 100.0)!!, 1e-4)
        // 50 km/h, gleicher Durchsatz: doppelt so viel je 100 km
        assertEquals(10.0671, Fuel.litersPer100Km(lph, 50.0)!!, 1e-4)
    }

    @Test
    fun anreicherungUndSchub() {
        // Volllast, Lambda 0,9: 60 / (14,4 × 0,9) = 4,62963 g/s; × 3600 / 745 = 22,371 l/h
        assertEquals(22.371, Fuel.litersPerHour(60.0, 0.9), 1e-3)
        // Schubabschaltung: Sonde misst Luft, Lambda am Anschlag -> keine Einspritzung
        assertEquals(0.0, Fuel.litersPerHour(8.0, 1.99), 0.0)
        assertEquals(0.0, Fuel.litersPerHour(8.0, Fuel.OVERRUN_LAMBDA), 0.0)
        assertTrue(Fuel.litersPerHour(8.0, 1.79) > 0)
    }

    @Test
    fun ausEinemDurchlauf() {
        // Luftmasse 01 04 = 2,60 g/s, Lambda 80 00 = 1,000, 0 km/h
        val stand = Fuel.fromRound(listOf(lv(0x10, "01 04"), lv(0x34, "80 00 80 00"), lv(0x0D, "00")))!!
        assertEquals(0.8725, stand.litersPerHour, 1e-4)
        assertNull(stand.litersPer100Km)
        assertEquals(1.0, stand.lambda!!, 1e-9)
        assertFalse(stand.overrun)
        // Schub bei 80 km/h: Lambda FF 00 = 1,992 -> 0 l/h, 0 l/100 km
        val schub = Fuel.fromRound(listOf(lv(0x10, "03 20"), lv(0x34, "FF 00 80 00"), lv(0x0D, "50")))!!
        assertTrue(schub.overrun)
        assertEquals(0.0, schub.litersPerHour, 0.0)
        assertEquals(0.0, schub.litersPer100Km!!, 0.0)
        // ohne Luftmasse keine Rechnung, auch nicht bei Lesefehler
        assertNull(Fuel.fromRound(listOf(lv(0x0D, "50"))))
        assertNull(Fuel.fromRound(listOf(LiveValue(0x10, null, "NO DATA"))))
        // ohne Breitbandsonde mit Lambda 1,0
        assertNull(Fuel.fromRound(listOf(lv(0x10, "01 04")))!!.lambda)
    }
}

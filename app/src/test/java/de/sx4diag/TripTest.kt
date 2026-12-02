package de.sx4diag

import de.sx4diag.dash.Trip
import de.sx4diag.obd.Pids
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Fahrtwerte gegen Handrechnung (Super E5: 15 g/s bei Lambda 1 = 5,0336 l/h, siehe FuelTest). */
class TripTest {

    /** 15 g/s / 14,4 × 3600 / 745 = 5,0336 l/h (ungerundet, für enge Toleranzen) */
    private val lph15 = 15.0 / 14.4 * 3600 / 745

    private fun lv(pid: Int, hex: String) =
        LiveValue(pid, Pids.decode(pid, hex.split(" ").map { it.toInt(16) }.toIntArray()), null)

    /** 64h = 100 km/h, 05DC = 15,00 g/s, Lambda 1,000 */
    private fun cruise(speedHex: String = "64", mafHex: String = "05 DC", lambdaHex: String = "80 00 80 00") =
        listOf(lv(0x0D, speedHex), lv(0x10, mafHex), lv(0x34, lambdaHex))

    @Test
    fun konstant100() {
        val t = Trip(0)
        // 37 Durchläufe im Sekundentakt = 36 s bei 100 km/h: 100 × 36 / 3600 = 1,0 km
        for (s in 0..36) t.add(cruise(), s * 1000L)
        assertEquals(36_000L, t.durationMs)
        assertEquals(1.0, t.distanceKm, 1e-9)
        // 5,0336 l/h × 36 s / 3600 = 0,050336 l -> 5,0336 l/100 km
        assertEquals(0.050336, t.liters, 1e-6)
        assertEquals(5.0336, t.averageL100!!, 1e-4)
    }

    @Test
    fun trapezUndSchub() {
        val t = Trip(0)
        t.add(cruise(), 0)
        // eine Sekunde später Schub: Lambda FF 00 -> 0 l/h; Mittel (5,0336 + 0) / 2 über 1 s
        t.add(cruise(lambdaHex = "FF 00 80 00"), 1000)
        assertEquals(lph15 / 2 / 3600, t.liters, 1e-12)
        // Geschwindigkeit von 100 auf 50 (32h): (100 + 50) / 2 × 1 s
        t.add(cruise(speedHex = "32", lambdaHex = "FF 00 80 00"), 2000)
        assertEquals(100.0 / 3600 + 75.0 / 3600, t.distanceKm, 1e-9)
    }

    @Test
    fun lueckenZaehlenNicht() {
        val t = Trip(0)
        t.add(cruise(), 0)
        t.add(cruise(), 1000)
        // 19 s Pause (Anhalten/Verbindung weg) – nicht überbrückt
        t.add(cruise(), 20_000)
        assertEquals(100.0 / 3600, t.distanceKm, 1e-9)
        assertEquals(20_000L, t.durationMs)
        // genau 10 s werden noch überbrückt
        t.add(cruise(), 30_000)
        assertEquals(100.0 * 11 / 3600, t.distanceKm, 1e-9)
    }

    @Test
    fun ohneLuftmasseKeinVerbrauchsanteil() {
        val t = Trip(0)
        // 18 s mit Luftmasse, dann 18 s ohne (Seite ohne Verbrauchswerte): Strecke zählt ganz, Durchschnitt nur über
        // den Teil mit Luftmasse
        for (s in 0..18) t.add(cruise(), s * 1000L)
        for (s in 19..36) t.add(listOf(lv(0x0D, "64")), s * 1000L)
        assertEquals(1.0, t.distanceKm, 1e-9)
        assertEquals(lph15 * 18 / 3600, t.liters, 1e-12)
        assertEquals(5.0336, t.averageL100!!, 1e-4) // 0,5 km mit Luftmasse
    }

    @Test
    fun imStandKeinDurchschnitt() {
        val t = Trip(0)
        for (s in 0..60) t.add(cruise(speedHex = "00", mafHex = "01 04"), s * 1000L)
        assertEquals(0.0, t.distanceKm, 0.0)
        assertNull(t.averageL100)
        // 2,6 g/s = 0,8725 l/h über 60 s
        assertEquals(0.8725 * 60 / 3600, t.liters, 1e-6)
        // knapp unter 0,5 km: noch kein Durchschnitt
        val u = Trip(0)
        for (s in 0..17) u.add(cruise(), s * 1000L) // 17 s × 100 km/h = 0,472 km
        assertNull(u.averageL100)
    }

    @Test
    fun minimumUndMaximum() {
        val t = Trip(0)
        t.add(listOf(lv(0x05, "45"), lv(0x0C, "14 1C"), lv(0x03, "01 00")), 0) // 29 °C, 1287 1/min (echter SX4 kalt)
        t.add(listOf(lv(0x05, "80"), lv(0x0C, "0C 30")), 1000) // 88 °C, 780 1/min
        t.add(listOf(lv(0x05, "6E")), 2000) // 70 °C
        assertEquals(29.0 to 88.0, t.range("Kühlmitteltemperatur"))
        assertEquals(780.0 to 1287.0, t.range("Drehzahl"))
        assertNull("Zustand ohne Min/Max", t.range("Regelkreisstatus"))
    }
}

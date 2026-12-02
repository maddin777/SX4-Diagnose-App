package de.sx4diag

import de.sx4diag.core.TraceLog
import de.sx4diag.dash.Context
import de.sx4diag.dash.Interpretation
import de.sx4diag.dash.Level
import de.sx4diag.dash.Limits
import de.sx4diag.rec.FuelRate
import de.sx4diag.sim.AdapterProfile
import de.sx4diag.sim.SimulatedElm327
import de.sx4diag.sim.SimulatedSx4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Jede Grenze von beiden Seiten: knapp darunter und genau darauf bzw. knapp darüber. */
class InterpretationTest {

    private val warmIdle = Context(rpm = 780.0, speedKmh = 0.0, coolantC = 90.0)
    private val coldIdle = Context(rpm = 1200.0, speedKmh = 0.0, coolantC = 20.0)
    private val driving = Context(rpm = 2500.0, speedKmh = 80.0, coolantC = 90.0)
    private val off = Context(rpm = 0.0, speedKmh = 0.0, coolantC = 30.0)

    private fun level(expected: Level, actual: de.sx4diag.dash.Verdict, what: String) =
        assertEquals("$what: ${actual.text}", expected, actual.level)

    @Test
    fun allSx4WertesHabenEineDeutung() {
        // Alles, was der (simulierte, wie der echte gemeldete) SX4 liefert, bekommt Stufe und Satz
        val clock = FakeClock()
        val s = DiagSession(SimulatedElm327(AdapterProfile.OBD_II_MINI, SimulatedSx4(), clock), clock, TraceLog(clock))
        s.open()
        val v = s.readVehicle()
        val round = s.readLive(v.livePids)
        val ctx = Context.of(round)
        assertEquals(26, round.size)
        for (lv in round) {
            for (r in lv.value!!.readings) {
                val d = Interpretation.of(lv.pid, r, ctx)
                assertNotNull("%02X %s".format(lv.pid, r.label), d)
                assertTrue("%02X %s ohne Satz".format(lv.pid, r.label), d!!.text.isNotBlank())
            }
        }
        // PIDs, die der SX4 nicht hat, bekommen keine (Bank 2, Saugrohrdruck)
        assertEquals(null, Interpretation.of(0x08, de.sx4diag.obd.Reading("x", 0.0, "%"), ctx))
    }

    @Test
    fun regelkreis() {
        level(Level.GOOD, Interpretation.fuelSystem(0x02), "geregelt")
        assertTrue(Interpretation.fuelSystem(0x02).text.contains("warm"))
        level(Level.NEUTRAL, Interpretation.fuelSystem(0x01), "Kaltstart")
        assertTrue(Interpretation.fuelSystem(0x01).text.contains("Kaltstart"))
        level(Level.NEUTRAL, Interpretation.fuelSystem(0x04), "Schub")
        level(Level.WARN, Interpretation.fuelSystem(0x08), "Fehler")
        level(Level.WARN, Interpretation.fuelSystem(0x10), "Sondenfehler")
        level(Level.NEUTRAL, Interpretation.fuelSystem(0x00), "aus")
    }

    @Test
    fun kuehlmittel() {
        assertTrue(Interpretation.coolant(59.0).text.startsWith("kalt"))
        assertTrue(Interpretation.coolant(Limits.COOLANT_COLD).text.startsWith("wird warm"))
        level(Level.NEUTRAL, Interpretation.coolant(79.0), "79")
        level(Level.GOOD, Interpretation.coolant(Limits.COOLANT_WARM), "80")
        level(Level.GOOD, Interpretation.coolant(104.0), "104")
        level(Level.HINT, Interpretation.coolant(Limits.COOLANT_HOT), "105")
        level(Level.HINT, Interpretation.coolant(111.0), "111")
        level(Level.WARN, Interpretation.coolant(Limits.COOLANT_ALARM), "112")
    }

    @Test
    fun gemischkorrektur() {
        // Langzeit: ±5 gut, bis ±10 Hinweis, darüber Warnung mit Richtung
        level(Level.GOOD, Interpretation.longTrim(5.0, warmIdle), "+5")
        level(Level.GOOD, Interpretation.longTrim(-5.0, warmIdle), "-5")
        level(Level.HINT, Interpretation.longTrim(5.5, warmIdle), "+5,5")
        assertTrue(Interpretation.longTrim(5.5, warmIdle).text.contains("mager"))
        level(Level.HINT, Interpretation.longTrim(-10.0, warmIdle), "-10")
        assertTrue(Interpretation.longTrim(-10.0, warmIdle).text.contains("fett"))
        level(Level.WARN, Interpretation.longTrim(10.2, warmIdle), "+10,2")
        assertTrue(Interpretation.longTrim(10.2, warmIdle).text.contains("Falschluft"))
        level(Level.WARN, Interpretation.longTrim(-10.2, warmIdle), "-10,2")
        assertTrue(Interpretation.longTrim(-10.2, warmIdle).text.contains("Einspritzdüse"))
        assertTrue(Interpretation.longTrim(12.0, coldIdle).text.endsWith("(Motor noch kalt)"))
        // Kurzzeit: kalt nicht bewertet; warm ±10 gut, bis ±25 Hinweis
        level(Level.NEUTRAL, Interpretation.shortTrim(30.0, coldIdle), "kalt")
        level(Level.GOOD, Interpretation.shortTrim(-10.0, warmIdle), "-10")
        level(Level.HINT, Interpretation.shortTrim(10.9, warmIdle), "10,9")
        level(Level.HINT, Interpretation.shortTrim(25.0, warmIdle), "25")
        level(Level.WARN, Interpretation.shortTrim(-25.8, warmIdle), "-25,8")
    }

    @Test
    fun lambdaUndKat() {
        level(Level.NEUTRAL, Interpretation.lambda(0.89), "fett")
        assertTrue(Interpretation.lambda(0.89).text.startsWith("fett"))
        assertTrue(Interpretation.lambda(Limits.LAMBDA_RICH).text.startsWith("etwas fett"))
        level(Level.GOOD, Interpretation.lambda(Limits.LAMBDA_LOW), "0,97")
        level(Level.GOOD, Interpretation.lambda(1.0), "1,00")
        level(Level.GOOD, Interpretation.lambda(Limits.LAMBDA_HIGH), "1,03")
        assertTrue(Interpretation.lambda(1.04).text.startsWith("mager"))
        assertTrue(Interpretation.lambda(1.79).text.startsWith("mager"))
        assertTrue(Interpretation.lambda(Limits.LAMBDA_OVERRUN).text.startsWith("Schub"))
        // Sonde hinter dem Kat
        level(Level.GOOD, Interpretation.rearO2(0.7, warmIdle), "0,7 warm")
        level(Level.GOOD, Interpretation.rearO2(Limits.REAR_O2_GOOD_LOW, warmIdle), "0,5")
        level(Level.GOOD, Interpretation.rearO2(Limits.REAR_O2_GOOD_HIGH, warmIdle), "0,9")
        level(Level.NEUTRAL, Interpretation.rearO2(0.49, warmIdle), "0,49")
        level(Level.NEUTRAL, Interpretation.rearO2(0.91, warmIdle), "0,91")
        level(Level.NEUTRAL, Interpretation.rearO2(0.7, coldIdle), "kalt")
        assertTrue(Interpretation.rearO2(0.19, warmIdle).text.contains("Schub"))
        assertTrue(Interpretation.rearO2(Limits.REAR_O2_LEAN, warmIdle).text.contains("springt"))
    }

    @Test
    fun spannung() {
        // Motor läuft
        level(Level.WARN, Interpretation.voltage(13.19, warmIdle), "13,19")
        level(Level.HINT, Interpretation.voltage(Limits.CHARGE_LOW_WARN, warmIdle), "13,2")
        level(Level.HINT, Interpretation.voltage(13.49, warmIdle), "13,49")
        level(Level.GOOD, Interpretation.voltage(Limits.CHARGE_OK_LOW, warmIdle), "13,5")
        level(Level.GOOD, Interpretation.voltage(14.1, warmIdle), "14,1 (Demo)")
        level(Level.GOOD, Interpretation.voltage(14.6, warmIdle), "14,6 (echter SX4)")
        level(Level.GOOD, Interpretation.voltage(Limits.CHARGE_OK_HIGH, warmIdle), "14,8")
        level(Level.HINT, Interpretation.voltage(14.81, warmIdle), "14,81")
        level(Level.HINT, Interpretation.voltage(Limits.CHARGE_HIGH_WARN, warmIdle), "15,0")
        level(Level.WARN, Interpretation.voltage(15.01, warmIdle), "15,01")
        // Motor aus: Batterie
        level(Level.GOOD, Interpretation.voltage(Limits.BATTERY_FULL, off), "12,4")
        level(Level.HINT, Interpretation.voltage(12.39, off), "12,39")
        level(Level.HINT, Interpretation.voltage(Limits.BATTERY_WEAK, off), "12,0")
        level(Level.WARN, Interpretation.voltage(11.99, off), "11,99")
    }

    @Test
    fun zuendungLuftDrehzahl() {
        level(Level.HINT, Interpretation.timing(-0.5, driving), "nach OT")
        level(Level.NEUTRAL, Interpretation.timing(Limits.TIMING_LATE, driving), "0°")
        level(Level.NEUTRAL, Interpretation.intake(Limits.INTAKE_HOT), "60 °C")
        level(Level.HINT, Interpretation.intake(61.0), "61 °C")
        level(Level.HINT, Interpretation.maf(1.4, warmIdle), "1,4 g/s Leerlauf")
        level(Level.GOOD, Interpretation.maf(Limits.MAF_IDLE_LOW, warmIdle), "1,5 g/s")
        level(Level.NEUTRAL, Interpretation.maf(1.0, coldIdle), "kalt")
        level(Level.NEUTRAL, Interpretation.maf(20.0, driving), "Fahrt")
        assertEquals("Motor aus", Interpretation.rpm(Limits.ENGINE_RUNNING_RPM, off).text)
        assertTrue(Interpretation.rpm(1287.0, Context(1287.0, 0.0, 29.0)).text.contains("Kaltstart")) // echter SX4, kalt
        assertEquals("Leerlauf", Interpretation.rpm(780.0, warmIdle).text)
        level(Level.NEUTRAL, Interpretation.rpm(Limits.RPM_HIGH, driving), "6000")
        level(Level.HINT, Interpretation.rpm(6001.0, driving), "6001")
    }

    @Test
    fun streckenUndHoehe() {
        level(Level.GOOD, Interpretation.milDistance(0.0), "0 km MIL")
        level(Level.WARN, Interpretation.milDistance(1.0), "1 km MIL")
        level(Level.NEUTRAL, Interpretation.clearedDistance(0.0), "0 km gelöscht")
        level(Level.HINT, Interpretation.clearedDistance(99.0), "99 km")
        level(Level.NEUTRAL, Interpretation.clearedDistance(Limits.CLEARED_RECENTLY_KM), "100 km")
        // Standardatmosphäre: 101,325 kPa = 0 m, 89,88 kPa ≈ 1000 m
        assertEquals(0.0, Interpretation.altitudeM(101.325), 0.5)
        assertEquals(1000.0, Interpretation.altitudeM(89.876), 2.0)
        assertTrue(Interpretation.baro(99.0).text, Interpretation.baro(99.0).text.contains("200 m über dem Meer")) // ≈ 196 m
        assertEquals("seit Motorstart: 2 min 30 s", Interpretation.runTime(150.0).text)
    }

    @Test
    fun restlicheGrenzenBeidseitig() {
        // Lambda: knapp unter 0,97 nur "etwas fett", ab 0,97 gut
        assertTrue(Interpretation.lambda(0.969).text.startsWith("etwas fett"))
        level(Level.NEUTRAL, Interpretation.lambda(0.969), "0,969")
        // Motor läuft erst über 400 1/min – steuert Drehzahl, Spannung, Luftmasse, Sonde hinter Kat
        assertEquals("Motor aus", Interpretation.rpm(400.0, Context(400.0, 0.0, 30.0)).text)
        assertTrue(Interpretation.rpm(401.0, Context(401.0, 0.0, 30.0)).text.contains("Kaltstart"))
        assertTrue(Interpretation.voltage(14.0, Context(400.0, 0.0, 90.0)).text.startsWith("Motor aus"))
        assertEquals("Lichtmaschine lädt", Interpretation.voltage(14.0, Context(401.0, 0.0, 90.0)).text)
        assertEquals("Motor aus", Interpretation.maf(2.6, Context(400.0, 0.0, 90.0)).text)
        assertEquals("Motor aus", Interpretation.rearO2(0.7, Context(400.0, 0.0, 90.0)).text)
        // Leerlauf: unter 1500 1/min und unter 1 km/h
        assertTrue(Context(1499.0, 0.0, 90.0).idle)
        assertFalse(Context(Limits.IDLE_MAX_RPM, 0.0, 90.0).idle)
        assertTrue(Context(800.0, 0.99, 90.0).idle)
        assertFalse(Context(800.0, Limits.IDLE_MAX_SPEED, 90.0).idle)
        // warm ab 80 °C: Kurzzeit-Korrektur wird erst dann bewertet
        level(Level.NEUTRAL, Interpretation.shortTrim(15.0, Context(800.0, 0.0, 79.9)), "79,9 °C")
        level(Level.HINT, Interpretation.shortTrim(15.0, Context(800.0, 0.0, Limits.COOLANT_WARM)), "80 °C")
        level(Level.NEUTRAL, Interpretation.maf(1.0, Context(800.0, 0.0, 79.9)), "Luftmasse kalt")
        level(Level.HINT, Interpretation.maf(1.0, Context(800.0, 0.0, Limits.COOLANT_WARM)), "Luftmasse warm")
        // Last: unter 20 wenig, 20–70 Teillast, darüber hoch
        assertTrue(Interpretation.load(19.9).text.startsWith("wenig Last"))
        assertEquals("Teillast", Interpretation.load(Limits.LOAD_LOW).text)
        assertEquals("Teillast", Interpretation.load(Limits.LOAD_HIGH).text)
        assertTrue(Interpretation.load(70.1).text.startsWith("hohe Last"))
        // Fahrtschnitt: gleiche Grenzen wie der Momentanverbrauch
        level(Level.GOOD, Interpretation.tripAverage(5.9), "Ø 5,9")
        level(Level.NEUTRAL, Interpretation.tripAverage(Limits.L100_ECONOMIC), "Ø 6,0")
        level(Level.NEUTRAL, Interpretation.tripAverage(Limits.L100_HIGH), "Ø 9,0")
        level(Level.HINT, Interpretation.tripAverage(9.1), "Ø 9,1")
    }

    @Test
    fun verbrauch() {
        fun f(lph: Double, l100: Double?, overrun: Boolean = false) = FuelRate(lph, l100, 1.0, overrun)
        level(Level.GOOD, Interpretation.fuel(f(0.0, 0.0, overrun = true), driving), "Schub")
        level(Level.NEUTRAL, Interpretation.fuel(f(0.87, null), warmIdle), "Leerlauf 0,87")
        level(Level.NEUTRAL, Interpretation.fuel(f(Limits.IDLE_LPH_HIGH, null), warmIdle), "Leerlauf 1,5")
        level(Level.HINT, Interpretation.fuel(f(1.6, null), coldIdle), "Leerlauf 1,6")
        level(Level.GOOD, Interpretation.fuel(f(4.0, 5.9), driving), "5,9")
        level(Level.NEUTRAL, Interpretation.fuel(f(4.0, Limits.L100_ECONOMIC), driving), "6,0")
        level(Level.NEUTRAL, Interpretation.fuel(f(6.0, Limits.L100_HIGH), driving), "9,0")
        level(Level.HINT, Interpretation.fuel(f(8.0, 9.1), driving), "9,1")
    }
}

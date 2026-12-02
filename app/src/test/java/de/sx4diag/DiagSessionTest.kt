package de.sx4diag

import de.sx4diag.core.TraceLog
import de.sx4diag.elm.AdapterCheck
import de.sx4diag.elm.ClearDtcConfirmation
import de.sx4diag.elm.ElmQuirk
import de.sx4diag.sim.AdapterProfile
import de.sx4diag.sim.SimulatedElm327
import de.sx4diag.sim.SimulatedSx4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Der Ablauf des Demo-Modus: simulierter Adapter + simulierter SX4, so wie ihn die App fährt. */
class DiagSessionTest {

    private class Rig(val session: DiagSession, val sim: SimulatedElm327, val sx4: SimulatedSx4)

    private fun rig(profile: AdapterProfile = AdapterProfile.CLEAN, sx4: SimulatedSx4 = SimulatedSx4()): Rig {
        val clock = FakeClock()
        val sim = SimulatedElm327(profile, sx4, clock)
        return Rig(DiagSession(sim, clock, TraceLog(clock)), sim, sx4)
    }

    @Test
    fun demoConnectReadsVehicle() {
        for (profile in listOf(AdapterProfile.CLEAN, AdapterProfile.OBD_II_MINI, AdapterProfile.CHEAP_CLONE)) {
            val r = rig(profile)
            val a = r.session.open()
            assertEquals(profile.version, a.version)
            val v = r.session.readVehicle()
            assertTrue(v.error, v.reachable)
            assertEquals(6, v.protocol)
            assertEquals("ISO 15765-4 CAN (11 Bit, 500 kBit/s)", v.protocolName)
            // wie der echte SX4: keine Fahrgestellnummer über OBD
            assertNull(v.vin)
            assertTrue(v.vinError!!, v.vinError.contains("nicht geliefert"))
            // Nur PIDs, die der (simulierte echte) SX4 meldet und die die App umrechnen kann
            assertTrue(v.livePids.containsAll(listOf(0x04, 0x05, 0x0C, 0x10, 0x15, 0x34, 0x42)))
            assertFalse(v.livePids.any { it in listOf(0x0B, 0x14, 0x46) })
            val rd = v.readiness!!
            assertTrue(rd.milOn)
            assertEquals(1, rd.dtcCount)
            assertTrue(rd.sparkIgnition)
            assertEquals(
                setOf("Zündaussetzer", "Kraftstoffsystem", "Bauteile", "Katalysator", "Lambdasonde", "Lambdasondenheizung"),
                rd.supported.map { it.name }.toSet(),
            )
            assertTrue(rd.allComplete)
        }
        assertTrue(ElmQuirk.ECHO_DESPITE_E0 in rig(AdapterProfile.CHEAP_CLONE).session.open().quirks)
        // Manche Eigenheiten zeigen sich erst in OBD-Antworten: deshalb Adapterdaten nach readVehicle erfassen
        val clone = rig(AdapterProfile.CHEAP_CLONE)
        assertFalse(ElmQuirk.SPACES_DESPITE_S0 in clone.session.open().quirks)
        clone.session.readVehicle()
        assertTrue(ElmQuirk.SPACES_DESPITE_S0 in clone.session.adapterInfo().quirks)
    }

    @Test
    fun ignitionOffKeepsAdapterButReportsVehicle() {
        val sx4 = SimulatedSx4().apply { ignitionOn = false }
        val r = rig(sx4 = sx4)
        r.session.open()
        val v = r.session.readVehicle()
        assertFalse(v.reachable)
        assertTrue(v.error!!, v.error.contains("Zündung"))
        sx4.ignitionOn = true
        assertTrue(r.session.readVehicle().reachable)
    }

    @Test
    fun demoFaultsStoredPendingAndFreezeFrame() {
        val r = rig()
        r.session.open()
        r.session.readVehicle()
        val f = r.session.readFaults()
        assertTrue(f.errors.toString(), f.errors.isEmpty())
        assertEquals(listOf("P0420"), f.stored!!.dtcs.map { it.code })
        assertEquals(listOf("P0301"), f.pending!!.dtcs.map { it.code })
        assertEquals("P0420", f.freezeFrame!!.dtc!!.code)
        assertTrue(f.freezeFrame.values.any { it.pid == 0x0C })
        // Lesen löscht nichts
        assertFalse("04" in r.sim.received)
    }

    @Test
    fun clearFaultsResetsReadinessAndOnlyWithConfirmation() {
        val r = rig()
        r.session.open()
        r.session.readVehicle()
        val (error, f) = r.session.clearFaults(ClearDtcConfirmation.confirmedByUser(auWarningAcknowledged = true))
        assertNull(error)
        assertTrue(f.stored!!.dtcs.isEmpty())
        assertNull(f.freezeFrame!!.dtc)
        val rd = f.readiness!!
        assertFalse(rd.milOn)
        assertFalse(rd.allComplete)
        assertEquals(setOf("Katalysator", "Lambdasonde", "Lambdasondenheizung"), rd.incomplete.map { it.name }.toSet())
        assertEquals(1, r.sim.received.count { it == "04" })
        // Nach dem Löschen zeigen 30/31, dass die Zähler wieder bei 0 stehen
        val live = r.session.readLive(setOf(0x30, 0x31)).associate { it.pid to it.value!!.readings[0].value }
        assertEquals(0.0, live.getValue(0x30), 1e-9)
        assertEquals(0.0, live.getValue(0x31), 1e-9)
    }

    @Test
    fun liveValuesPlausibleForM16aAtIdle() {
        val r = rig()
        r.session.open()
        val v = r.session.readVehicle()
        val live = r.session.readLive(v.livePids)
        live.forEach { assertNull("PID %02X".format(it.pid) + ": " + it.error, it.error) }
        val by = live.associate { it.pid to it.value!!.readings }
        assertTrue(by.getValue(0x0C)[0].value in 700.0..900.0) // Leerlauf
        assertEquals(88.0, by.getValue(0x05)[0].value, 1e-9) // warm
        assertTrue(by.getValue(0x10)[0].value in 2.0..4.0) // Luftmasse im Leerlauf
        assertTrue(by.getValue(0x34)[0].value in 0.95..1.05) // Lambda
        assertEquals(1, by.getValue(0x15).size) // Sonde hinter dem Kat ohne Trim
    }

    @Test
    fun silentAdapterDuringActionThrowsAdapterLost() {
        val r = rig()
        r.session.open()
        r.session.readVehicle()
        r.sim.silent += "03"
        assertThrows(AdapterLostException::class.java) { r.session.readFaults() }
    }

    @Test
    fun brokenAdapterFailsOpen() {
        val r = rig(AdapterProfile.CHEAP_CLONE.copy(rejected = setOf("ATH1")))
        val e = assertThrows(IOException::class.java) { r.session.open() }
        assertTrue(e.message!!, e.message!!.contains("ATH1"))
    }

    @Test
    fun adapterCheckInDemo() {
        val r = rig(AdapterProfile.CHEAP_CLONE)
        r.session.open()
        val rep = r.session.adapterCheck()
        assertEquals(AdapterCheck.Verdict.USABLE, rep.verdict)
        // danach weiter normal nutzbar
        assertTrue(r.session.readVehicle().reachable)
    }
}

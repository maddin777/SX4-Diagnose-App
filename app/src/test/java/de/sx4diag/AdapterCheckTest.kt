package de.sx4diag

import de.sx4diag.core.TraceLog
import de.sx4diag.elm.AdapterCheck
import de.sx4diag.elm.Elm327
import de.sx4diag.elm.ElmQuirk
import de.sx4diag.elm.ObdResult
import de.sx4diag.sim.AdapterProfile
import de.sx4diag.sim.SimulatedElm327
import de.sx4diag.sim.SimulatedSx4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdapterCheckTest {

    private class Rig(val check: AdapterCheck, val elm: Elm327, val sim: SimulatedElm327)

    private fun rig(profile: AdapterProfile, sx4: SimulatedSx4 = SimulatedSx4()): Rig {
        val clock = FakeClock()
        val sim = SimulatedElm327(profile, sx4, clock)
        val elm = Elm327(sim, clock, TraceLog(clock))
        return Rig(AdapterCheck(elm), elm, sim)
    }

    @Test
    fun cleanAdapter() {
        val r = rig(AdapterProfile.CLEAN)
        val rep = r.check.run()
        assertEquals(AdapterCheck.Verdict.GOOD, rep.verdict)
        assertEquals("ELM327 v1.4b", rep.version)
        assertEquals("OBDII to RS232 Interpreter", rep.deviceDescription)
        assertEquals("14.1V", rep.voltage)
        assertEquals(6, rep.protocol)
        assertTrue(rep.vehicleReachable)
        assertTrue(rep.rejected.isEmpty())
        assertTrue(rep.quirks.isEmpty())
        assertEquals(AdapterCheck.PROBES, rep.answers.keys.toList())
        assertFalse(rep.answers.values.any { it == "?" })
        assertTrue(rep.fakeOk.isEmpty())
    }

    @Test
    fun miniAdapterFakesOkForValueCommands() {
        val rep = rig(AdapterProfile.OBD_II_MINI).check.run()
        assertEquals(AdapterCheck.Verdict.USABLE, rep.verdict)
        assertEquals("ELM327 v1.5", rep.version)
        assertEquals("OBDII to RS232 Interpreter", rep.deviceDescription)
        assertEquals(listOf("ATPPS"), rep.rejected)
        assertEquals(listOf("ATIGN", "ATCS"), rep.fakeOk)
        assertTrue(rep.quirks.toString(), rep.quirks == setOf(de.sx4diag.elm.ElmQuirk.REJECTED_AT))
        assertTrue(rep.notes.toString(), rep.notes.any { "Nur „OK“" in it && "ATIGN, ATCS" in it })
        assertTrue(rep.notes.toString(), rep.notes.any { "1.5" in it && "Nachbau" in it })
        // ATAT1/ATCAF1 dürfen "OK" sagen, das ist kein Vortäuschen
        assertFalse("ATAT1" in rep.fakeOk || "ATCAF1" in rep.fakeOk)
    }

    @Test
    fun cheapCloneIsUsableAndQuirksAreNamed() {
        val r = rig(AdapterProfile.CHEAP_CLONE)
        val rep = r.check.run()
        assertEquals(AdapterCheck.Verdict.USABLE, rep.verdict)
        assertEquals("ELM327 v2.1", rep.version)
        assertEquals(null, rep.deviceDescription)
        assertEquals(setOf("ATL0", "AT@1", "ATCS", "ATPPS", "ATIGN"), rep.rejected.toSet())
        assertEquals("?", rep.answers["AT@1"])
        assertEquals(6, rep.protocol)
        assertTrue(rep.quirks.containsAll(listOf(ElmQuirk.ECHO_DESPITE_E0, ElmQuirk.SPACES_DESPITE_S0, ElmQuirk.REJECTED_AT)))
        assertTrue(rep.notes.toString(), rep.notes.any { "AT@1" in it && "Nachbau" in it })
        assertTrue(rep.notes.toString(), rep.notes.any { "Echo trotz ATE0" in it })
    }

    @Test
    fun versionOnePointFiveIsNamedAsClone() {
        val rep = rig(AdapterProfile.CLEAN.copy(version = "ELM327 v1.5")).check.run()
        assertTrue(rep.notes.toString(), rep.notes.any { "1.5" in it && "Nachbau" in it })
        assertTrue(rig(AdapterProfile.CLEAN).check.run().notes.none { "1.5" in it })
    }

    @Test
    fun adapterWithoutHeadersIsUnsuitable() {
        val r = rig(AdapterProfile.CHEAP_CLONE.copy(rejected = setOf("ATH1")))
        val rep = r.check.run()
        assertEquals(AdapterCheck.Verdict.UNSUITABLE, rep.verdict)
        assertTrue(rep.notes.toString(), rep.notes.any { "ATH1" in it })
    }

    @Test
    fun ignitionOffIsNoteNotAdapterFault() {
        val sx4 = SimulatedSx4().apply { ignitionOn = false }
        val rep = rig(AdapterProfile.CLEAN, sx4).check.run()
        assertEquals(AdapterCheck.Verdict.GOOD, rep.verdict)
        assertFalse(rep.vehicleReachable)
        assertTrue(rep.notes.toString(), rep.notes.any { "Zündung" in it })
    }

    @Test
    fun onlySafeCommandsAndAdapterUsableAfterwards() {
        for (profile in listOf(AdapterProfile.CLEAN, AdapterProfile.CHEAP_CLONE)) {
            val r = rig(profile)
            r.check.run()
            val forbidden = listOf("ATMA", "ATWS", "ATD", "ATBRD", "ATPP", "04", "14")
            val bad = r.sim.received.filter { c -> forbidden.any { c.startsWith(it) && !c.startsWith("ATDP") && c != "ATPPS" } }
            assertTrue("unsichere Befehle: $bad", bad.isEmpty())
            // Danach läuft die normale Diagnose ohne erneute Init weiter
            assertTrue(r.elm.obd("0105") is ObdResult.Ok)
            // Init-Folge lief am Ende erneut (zweimal ATZ)
            assertEquals(2, r.sim.received.count { it == "ATZ" })
        }
    }
}

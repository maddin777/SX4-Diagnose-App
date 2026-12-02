package de.sx4diag

import de.sx4diag.core.TraceLog
import de.sx4diag.elm.ClearDtcConfirmation
import de.sx4diag.elm.Elm327
import de.sx4diag.elm.ElmError
import de.sx4diag.elm.ElmFrames
import de.sx4diag.elm.ElmQuirk
import de.sx4diag.elm.ElmResponse
import de.sx4diag.elm.EcuMessage
import de.sx4diag.elm.ObdResult
import de.sx4diag.sim.AdapterProfile
import de.sx4diag.sim.SimulatedElm327
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class Elm327Test {

    private val vin = "TSMEYA21S00123456"
    private val vinHex = vin.toByteArray().hex()

    private class Rig(val elm: Elm327, val sim: SimulatedElm327, val clock: FakeClock, val log: TraceLog)

    private fun rig(profile: AdapterProfile = AdapterProfile.CLEAN, vehicle: TestVehicle = sx4ish()): Rig {
        val clock = FakeClock()
        val log = TraceLog(clock)
        val sim = SimulatedElm327(profile, vehicle, clock)
        return Rig(Elm327(sim, clock, log), sim, clock, log)
    }

    private fun sx4ish() = TestVehicle(6)
        .on("0100", "7E8" to "41 00 BE 3F A8 13")
        .on("0105", "7E8" to "41 05 7B")
        .on("0902", "7E8" to "49 02 01 $vinHex")

    private fun ok(r: ObdResult): ObdResult.Ok {
        assertTrue("erwartet Antwort, war $r", r is ObdResult.Ok)
        return r as ObdResult.Ok
    }

    private fun err(r: ObdResult): ElmError {
        assertTrue("erwartet Fehler, war $r", r is ObdResult.Error)
        return (r as ObdResult.Error).kind
    }

    // ---------------------------------------------------------------- Init, Prompt, SEARCHING

    @Test
    fun initSendsSequenceAndReadsVersion() {
        val r = rig()
        val init = r.elm.init()
        assertTrue(init.message, init.ok)
        assertEquals(listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH1", "ATSP0"), r.sim.received)
        assertEquals("ELM327 v1.4b", r.elm.version)
        // Echo nach ATZ ist normal (Echo ist nach dem Reset an) und keine Eigenheit
        assertTrue(r.elm.quirks.toString(), r.elm.quirks.isEmpty())
    }

    @Test
    fun commandReturnsAtPromptWithLines() {
        val r = rig()
        r.elm.init()
        val resp = r.elm.command("ATI")
        assertEquals(ElmResponse.Ok(listOf("ELM327 v1.4b")), resp)
        assertEquals(ElmResponse.Ok(listOf("12.4V")), r.elm.command("AT RV"))
    }

    @Test
    fun firstRequestSearchesProtocolThenReadsDpn() {
        val r = rig()
        r.elm.init()
        val t0 = r.clock.t
        val res = ok(r.elm.obd("0100"))
        assertEquals(listOf(EcuMessage("7E8", bytes("41 00 BE 3F A8 13"))), res.messages)
        assertTrue("Suche dauert", r.clock.t - t0 >= AdapterProfile.CLEAN.searchDelayMs)
        assertEquals(6, r.elm.protocolNumber)
        assertEquals(listOf("0100", "ATDPN"), r.sim.received.drop(6))
        // SEARCHING... landet nicht in den Daten
        assertTrue(r.log.snapshot().any { it.contains("RX SEARCHING...") })
    }

    // ---------------------------------------------------------------- Fehlermeldungen

    @Test
    fun noDataForUnsupportedPid() {
        val r = rig()
        r.elm.init()
        ok(r.elm.obd("0100"))
        assertEquals(ElmError.NO_DATA, err(r.elm.obd("0150")))
    }

    @Test
    fun unableToConnectWithIgnitionOff() {
        val v = sx4ish().apply { ignitionOn = false }
        val r = rig(vehicle = v)
        r.elm.init()
        assertEquals(ElmError.UNABLE_TO_CONNECT, err(r.elm.obd("0100")))
        // Zündung an: nächster Versuch sucht erneut und klappt
        v.ignitionOn = true
        ok(r.elm.obd("0100"))
    }

    @Test
    fun canErrorFromAdapterAndFromWrongProtocol() {
        val r = rig()
        r.elm.init()
        r.sim.injectError = "CAN ERROR"
        assertEquals(ElmError.CAN_ERROR, err(r.elm.obd("0100")))
        // Fest eingestelltes falsches CAN-Protokoll (250 kBit/s) -> CAN ERROR
        assertTrue(r.elm.command("ATSP8") is ElmResponse.Ok)
        assertEquals(ElmError.CAN_ERROR, err(r.elm.obd("0100")))
    }

    @Test
    fun busInitErrorOnKLineAndBusInitOkIsStripped() {
        val v = TestVehicle(5).on("0100", "10" to "41 00 BE 3F A8 13").apply { ignitionOn = false }
        val r = rig(vehicle = v)
        r.elm.init()
        assertEquals(ElmError.BUS_INIT_ERROR, err(r.elm.obd("0100")))
        v.ignitionOn = true
        val res = ok(r.elm.obd("0100"))
        // K-Line: 3 Kopfbytes 48 6B 10, Prüfsumme am Ende wird entfernt
        assertEquals(listOf(EcuMessage("10", bytes("41 00 BE 3F A8 13"))), res.messages)
        assertEquals(5, r.elm.protocolNumber)
    }

    @Test
    fun questionMarkForUnknownCommand() {
        val r = rig()
        r.elm.init()
        val resp = r.elm.command("ATXYZ")
        assertEquals(ElmError.UNKNOWN_COMMAND, (resp as ElmResponse.Error).kind)
        assertEquals(setOf("ATXYZ"), r.elm.rejectedCommands)
        assertThrows(IllegalArgumentException::class.java) { r.elm.obd("01ZZ") }
    }

    @Test
    fun errorTextsAreRecognisedWithAndWithoutSpaces() {
        assertEquals(ElmError.NO_DATA, Elm327.classify("NODATA"))
        assertEquals(ElmError.NO_DATA, Elm327.classify("NO DATA"))
        assertEquals(ElmError.UNABLE_TO_CONNECT, Elm327.classify("UNABLE TO CONNECT"))
        assertEquals(ElmError.BUS_INIT_ERROR, Elm327.classify("BUS INIT: ...ERROR"))
        assertEquals(ElmError.BUS_INIT_ERROR, Elm327.classify("BUSINIT:...ERROR"))
        assertEquals(ElmError.CAN_ERROR, Elm327.classify("CAN ERROR"))
        assertEquals(ElmError.STOPPED, Elm327.classify("STOPPED"))
        assertEquals(ElmError.UNKNOWN_COMMAND, Elm327.classify("?"))
        assertNull(Elm327.classify("7E8 06 41 00 BE 3F A8 13"))
    }

    // ---------------------------------------------------------------- Zeitüberschreitung

    @Test(timeout = 5000)
    fun silentAdapterTimesOutAndNextCommandWorks() {
        val r = rig()
        r.elm.init()
        ok(r.elm.obd("0100"))
        r.sim.silent += "0105"
        val t0 = r.clock.t
        assertEquals(ElmError.TIMEOUT, err(r.elm.obd("0105")))
        assertEquals(Elm327.OBD_TIMEOUT_MS.toLong(), r.clock.t - t0)
        val res = ok(r.elm.obd("0100"))
        assertEquals("41 00 BE 3F A8 13", res.messages.single().hex)
    }

    @Test(timeout = 5000)
    fun lateTailOfOldAnswerIsNotTakenAsNewAnswer() {
        // tail: Rest der Antwort kommt so viele ms nach der ersten Zeile.
        // gap: so lange macht die App nach der Zeitüberschreitung etwas anderes.
        // 5200/1000: Rest liegt schon im Puffer, wenn der nächste Befehl rausgeht (muss verworfen werden).
        // 9000/0: Adapter arbeitet noch, der nächste Befehl bricht ab (STOPPED) und wird wiederholt.
        for ((tail, gap) in listOf(5_200L to 0L, 5_200L to 1_000L, 9_000L to 0L, 9_000L to 1_000L)) {
            // Zwei Steuergeräte: erste Zeile kommt sofort, die zweite erst nach [tail] ms
            val v = sx4ish().on("0100", "7E8" to "41 00 BE 3F A8 13", "7E9" to "41 00 98 18 00 01")
            val r = rig(vehicle = v)
            r.elm.init()
            ok(r.elm.obd("0105"))
            r.sim.tailDelays["0100"] = tail
            assertEquals(ElmError.TIMEOUT, err(r.elm.obd("0100")))
            r.clock.t += gap
            val res = ok(r.elm.obd("0105"))
            assertEquals("Rest nach $tail ms, Pause $gap ms", listOf(EcuMessage("7E8", bytes("41 05 7B"))), res.messages)
            // und danach läuft alles normal weiter
            assertEquals("41 05 7B", ok(r.elm.obd("0105")).messages.single().hex)
        }
    }

    // ---------------------------------------------------------------- Mehrfachrahmen, mehrere Steuergeräte

    @Test
    fun isoTpMultiFrameWithHeaders() {
        val r = rig()
        r.elm.init()
        val res = ok(r.elm.obd("0902"))
        val msg = res.messages.single()
        assertEquals("7E8", msg.ecu)
        assertEquals("49 02 01 $vinHex", msg.hex)
        // Auf dem Bus: Erstrahmen 10 14 (20 Bytes) und zwei Folgerahmen
        val rx = r.log.snapshot().filter { "RX 7E8" in it }.map { it.substringAfter("RX ") }
        assertEquals(rx.toString(), 3, rx.size)
        assertTrue(rx[0].startsWith("7E81014"))
        assertTrue(rx[1].startsWith("7E821"))
        assertTrue(rx[2].startsWith("7E822"))
    }

    @Test
    fun longMessageWrapsSequenceNumber() {
        val payload = ByteArray(150) { it.toByte() }
        val v = sx4ish().on("0906", "7E8" to "49 06 " + payload.hex())
        val r = rig(vehicle = v)
        r.elm.init()
        val msg = ok(r.elm.obd("0906")).messages.single()
        assertEquals("49 06 " + payload.hex(), msg.hex)
    }

    @Test
    fun severalEcusAnswerAndMultiFramesInterleave() {
        val vin2 = "TSMEYA21S00999999".toByteArray().hex()
        val v = sx4ish()
            .on("0100", "7E8" to "41 00 BE 3F A8 13", "7E9" to "41 00 98 18 00 01")
            .on("0902", "7E8" to "49 02 01 $vinHex", "7E9" to "49 02 01 $vin2")
        val r = rig(vehicle = v)
        r.elm.init()
        assertEquals(
            listOf(EcuMessage("7E8", bytes("41 00 BE 3F A8 13")), EcuMessage("7E9", bytes("41 00 98 18 00 01"))),
            ok(r.elm.obd("0100")).messages,
        )
        val res = ok(r.elm.obd("0902"))
        assertTrue(res.problems.toString(), res.problems.isEmpty())
        assertEquals(setOf("49 02 01 $vinHex", "49 02 01 $vin2"), res.messages.map { it.hex }.toSet())
        assertEquals(setOf("7E8", "7E9"), res.messages.map { it.ecu }.toSet())
    }

    @Test
    fun paddingBytesAreCutByPciLength() {
        val r = rig(profile = AdapterProfile.CLEAN.copy(showsPadding = true))
        r.elm.init()
        assertEquals("41 05 7B", ok(r.elm.obd("0105")).messages.single().hex)
        assertEquals("49 02 01 $vinHex", ok(r.elm.obd("0902")).messages.single().hex)
    }

    // ---------------------------------------------------------------- billige Nachbauten

    @Test
    fun cheapCloneStillWorks() {
        val r = rig(profile = AdapterProfile.CHEAP_CLONE)
        val init = r.elm.init()
        assertTrue(init.message, init.ok)
        assertEquals("ELM327 v2.1", r.elm.version)
        assertEquals(setOf("ATL0"), r.elm.rejectedCommands)

        assertEquals("41 00 BE 3F A8 13", ok(r.elm.obd("0100")).messages.single().hex)
        assertEquals("41 05 7B", ok(r.elm.obd("0105")).messages.single().hex)
        assertEquals("49 02 01 $vinHex", ok(r.elm.obd("0902")).messages.single().hex)
        assertEquals(ElmError.NO_DATA, err(r.elm.obd("0150")))
        assertEquals(6, r.elm.protocolNumber)

        val q = r.elm.quirks
        assertTrue(q.toString(), ElmQuirk.ECHO_DESPITE_E0 in q)
        assertTrue(q.toString(), ElmQuirk.SPACES_DESPITE_S0 in q)
        assertTrue(q.toString(), ElmQuirk.BLANK_LINES in q)
        assertTrue(q.toString(), ElmQuirk.GARBAGE in q)
        assertTrue(q.toString(), ElmQuirk.REJECTED_AT in q)
    }

    @Test
    fun adapterWithoutHeadersIsRejectedClearly() {
        val r = rig(profile = AdapterProfile.CHEAP_CLONE.copy(rejected = setOf("ATH1")))
        val init = r.elm.init()
        assertFalse(init.ok)
        assertTrue(init.message, init.message.contains("ATH1"))
    }

    @Test
    fun silentAdapterFailsInit() {
        val r = rig()
        r.sim.silent += "ATZ"
        val init = r.elm.init()
        assertFalse(init.ok)
        assertTrue(init.message, init.message.contains("antwortet nicht"))
    }

    // ---------------------------------------------------------------- Rahmen-Zerlegung

    @Test
    fun frameParserEdgeCases() {
        // Folgerahmen in falscher Reihenfolge -> Nachricht verworfen, Problem gemeldet
        val bad = ElmFrames.parse(listOf("7E8101449020154534D", "7E82245594132315330"), 6)
        assertTrue(bad.messages.isEmpty())
        assertTrue(bad.problems.toString(), bad.problems.any { "Folgerahmen 2 statt 1" in it })

        // Unvollständig (Erstrahmen ohne alle Folgerahmen)
        val cut = ElmFrames.parse(listOf("7E8101449020154534D"), 6)
        assertTrue(cut.messages.isEmpty())
        assertTrue(cut.problems.toString(), cut.problems.any { "unvollständig" in it })

        // 7F 01 78 = Antwort folgt -> keine Nachricht, danach die echte Antwort
        val pending = ElmFrames.parse(listOf("7E8037F0178", "7E803410578"), 6)
        assertEquals(listOf(EcuMessage("7E8", bytes("41 05 78"))), pending.messages)

        // 29-Bit-Kopfzeile, Protokoll noch unbekannt (Erkennung an 18DA)
        val ext = ElmFrames.parse(listOf("18DAF110064100BE3FA813"), null)
        assertEquals(listOf(EcuMessage("18DAF110", bytes("41 00 BE 3F A8 13"))), ext.messages)

        // 11 Bit ohne bekanntes Protokoll (ungerade Zeichenzahl), mit Leerzeichen
        val plain = ElmFrames.parse(listOf("7E8 03 41 05 7B"), null)
        assertEquals(listOf(EcuMessage("7E8", bytes("41 05 7B"))), plain.messages)

        // Rahmen mit Empfangsfehler-Markierung
        val dataErr = ElmFrames.parse(listOf("7E8 03 41 05 7B <DATA ERROR"), 6)
        assertTrue(dataErr.messages.isEmpty())
        assertEquals(1, dataErr.problems.size)
    }

    // ---------------------------------------------------------------- Mode 04 nur mit Bestätigung

    @Test
    fun clearDtcsOnlyWithUserConfirmation() {
        val v = sx4ish().on("04", "7E8" to "44")
        val r = rig(vehicle = v)
        r.elm.init()
        assertThrows(IllegalArgumentException::class.java) { r.elm.obd("04") }
        assertThrows(IllegalArgumentException::class.java) { r.elm.command("04") }
        assertThrows(IllegalArgumentException::class.java) { r.elm.command("14FFFFFF") }
        assertThrows(IllegalArgumentException::class.java) { ClearDtcConfirmation.confirmedByUser(false) }
        assertFalse(r.sim.received.any { it.startsWith("04") || it.startsWith("14") })

        val confirmation = ClearDtcConfirmation.confirmedByUser(auWarningAcknowledged = true)
        assertEquals("44", ok(r.elm.clearDtcs(confirmation)).messages.single().hex)
        assertEquals(1, r.sim.received.count { it == "04" })
        // Eine Bestätigung gilt genau einmal
        assertThrows(IllegalStateException::class.java) { r.elm.clearDtcs(confirmation) }
        // Leerer Befehl = "letzten Befehl wiederholen" beim ELM327 -> wäre ein zweites 04 ohne Rückfrage
        assertThrows(IllegalArgumentException::class.java) { r.elm.command("") }
        assertThrows(IllegalArgumentException::class.java) { r.elm.command("  ") }
        assertThrows(IllegalArgumentException::class.java) { r.elm.obd("") }
        assertEquals(1, r.sim.received.count { it == "04" })
    }

    @Test
    fun controlCharactersCannotSmuggleA04() {
        val r = rig()
        r.elm.init()
        for (cmd in listOf("ATI\r04", "ATI\n04", "AT\tI", "01\r00")) {
            assertThrows(cmd, IllegalArgumentException::class.java) { r.elm.command(cmd) }
        }
        assertThrows(IllegalArgumentException::class.java) { r.elm.obd("01\r04") }
        assertEquals(6, r.sim.received.size) // nichts davon ging raus, nur die Init-Folge
    }

    @Test
    fun clearIsNotRepeatedWhenAdapterSaysStopped() {
        // Adapter steckt noch in einer alten Antwort: das 04 wird mit STOPPED abgebrochen.
        // Dann darf die App nicht von sich aus ein zweites 04 schicken.
        val v = sx4ish().on("04", "7E8" to "44")
        val r = rig(vehicle = v)
        r.elm.init()
        ok(r.elm.obd("0105"))
        r.sim.tailDelays["0100"] = 9_000
        assertEquals(ElmError.TIMEOUT, err(r.elm.obd("0100")))
        val res = r.elm.clearDtcs(ClearDtcConfirmation.confirmedByUser(auWarningAcknowledged = true))
        assertEquals(ElmError.STOPPED, err(res))
        assertEquals(1, r.log.snapshot().count { it.endsWith("TX 04") })
        // danach läuft der Adapter normal weiter
        r.clock.t += 10_000
        assertEquals("41 05 7B", ok(r.elm.obd("0105")).messages.single().hex)
    }

    @Test
    fun simulatorRepeatsLastCommandOnBareCr() {
        // Gegenprobe, dass der Simulator die Gefahr überhaupt abbildet
        val r = rig()
        r.elm.init()
        ok(r.elm.obd("0100")) // Suche + ATDPN
        ok(r.elm.obd("0105"))
        r.sim.write("\r".toByteArray())
        assertEquals(2, r.sim.received.count { it == "0105" })
    }
}

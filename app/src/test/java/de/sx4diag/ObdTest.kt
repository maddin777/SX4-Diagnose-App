package de.sx4diag

import de.sx4diag.core.TraceLog
import de.sx4diag.elm.ClearDtcConfirmation
import de.sx4diag.elm.Elm327
import de.sx4diag.obd.Dtc
import de.sx4diag.obd.DtcKind
import de.sx4diag.obd.ObdAnswer
import de.sx4diag.obd.ObdClient
import de.sx4diag.obd.Pids
import de.sx4diag.obd.Readiness
import de.sx4diag.sim.AdapterProfile
import de.sx4diag.sim.SimVehicle
import de.sx4diag.sim.SimulatedElm327
import de.sx4diag.sim.SimulatedSx4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdTest {

    private class Rig(val obd: ObdClient, val sim: SimulatedElm327, val elm: Elm327)

    private fun rig(vehicle: SimVehicle, profile: AdapterProfile = AdapterProfile.CLEAN): Rig {
        val clock = FakeClock()
        val sim = SimulatedElm327(profile, vehicle, clock)
        val elm = Elm327(sim, clock, TraceLog(clock))
        assertTrue(elm.init().ok)
        return Rig(ObdClient(elm), sim, elm)
    }

    private fun <T> ok(a: ObdAnswer<T>): T {
        assertTrue("erwartet Wert, war $a", a is ObdAnswer.Ok)
        return (a as ObdAnswer.Ok).value
    }

    private fun ints(hex: String) = bytes(hex).map { it.toInt() and 0xFF }.toIntArray()

    private fun value(pid: Int, hex: String, index: Int = 0) = Pids.decode(pid, ints(hex))!!.readings[index].value

    // ---------------------------------------------------------------- unterstützte PIDs

    @Test
    fun bitmaskDecodesMsbFirst() {
        // Beispiel aus J1979: 41 00 BE 1F A8 13
        assertEquals(
            setOf(0x01, 0x03, 0x04, 0x05, 0x06, 0x07, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11, 0x13, 0x15, 0x1C, 0x1F, 0x20),
            Pids.supportedFromMask(0x00, ints("BE 1F A8 13")),
        )
        assertEquals(setOf(0x21, 0x40), Pids.supportedFromMask(0x20, ints("80 00 00 01")))
        val s = setOf(0x41, 0x42, 0x46, 0x5F)
        assertEquals(s, Pids.supportedFromMask(0x40, Pids.maskFor(0x40, s)))
    }

    @Test
    fun supportedPidsFollowChainAndMergeEcus() {
        val v = TestVehicle()
            .on("0100", "7E8" to "41 00 BE 1F A8 13", "7E9" to "41 00 80 00 00 00")
            .on("0120", "7E8" to "41 20 00 00 20 01") // 33, 40 -> weiter
            .on("0140", "7E8" to "41 40 44 00 00 00", "7E9" to "41 40 04 00 00 00") // 42, 46; kein 60
            .on("0160", "7E8" to "41 60 FF FF FF FF")
        val r = rig(v)
        val pids = ok(r.obd.supportedPids())
        assertTrue(0x01 in pids && 0x0C in pids && 0x33 in pids && 0x42 in pids && 0x46 in pids)
        // Die Ketten-Bits selbst sind keine Messwerte, 0160 wird nicht angefragt
        assertFalse(0x20 in pids || 0x40 in pids)
        assertFalse(0x61 in pids)
        assertFalse("0160" in r.sim.received)
        assertEquals(listOf("0100", "0120", "0140"), r.sim.received.filter { it.length == 4 && it.startsWith("01") })
    }

    @Test
    fun supportedPidsReadAllFourMasksUpTo0160() {
        val v = TestVehicle()
            .on("0100", "7E8" to "41 00 BE 1F A8 13") // ... 20
            .on("0120", "7E8" to "41 20 00 00 20 01") // 33, 40
            .on("0140", "7E8" to "41 40 44 00 00 01") // 42, 46, 60
            .on("0160", "7E8" to "41 60 80 00 00 02") // 61, 7F; kein 80
            .on("0180", "7E8" to "41 80 FF FF FF FF")
        val r = rig(v)
        val pids = ok(r.obd.supportedPids())
        assertTrue(pids.toString(), pids.containsAll(listOf(0x42, 0x46, 0x61, 0x7F)))
        assertFalse(0x60 in pids || 0x81 in pids)
        assertEquals(listOf("0100", "0120", "0140", "0160"), r.sim.received.filter { it.length == 4 && it.startsWith("01") })
    }

    // ---------------------------------------------------------------- Umrechnung Mode 01

    @Test
    fun mode01Formulas() {
        val d = 1e-6
        assertEquals(100.0, value(0x04, "FF"), d)
        assertEquals(88.0, value(0x05, "80"), d)
        assertEquals(-40.0, value(0x05, "00"), d)
        for (pid in 0x06..0x09) {
            assertEquals(0.0, value(pid, "80"), d)
            assertEquals(-100.0, value(pid, "00"), d)
            assertEquals(99.21875, value(pid, "FF"), d)
        }
        assertEquals(33.0, value(0x0B, "21"), d)
        assertEquals(780.0, value(0x0C, "0C 30"), d)
        assertEquals(16383.75, value(0x0C, "FF FF"), d)
        assertEquals(87.0, value(0x0D, "57"), d)
        assertEquals(8.0, value(0x0E, "90"), d)
        assertEquals(-64.0, value(0x0E, "00"), d)
        assertEquals(25.0, value(0x0F, "41"), d)
        assertEquals(2.6, value(0x10, "01 04"), d)
        assertEquals(655.35, value(0x10, "FF FF"), d)
        assertEquals(14.117647, value(0x11, "24"), 1e-5)
        assertEquals(1200.0, value(0x1F, "04 B0"), d)
        assertEquals(58.823529, value(0x2F, "96"), 1e-5)
        assertEquals(99.0, value(0x33, "63"), d)
        assertEquals(14.1, value(0x42, "37 14"), d)
        assertEquals(-12.0, value(0x46, "1C"), d)
        // Zusätzlich für den echten SX4 (Car-Scanner-Liste): 21, 30, 31, 34
        assertEquals(42.0, value(0x21, "00 2A"), d)
        assertEquals(12.0, value(0x30, "0C"), d)
        assertEquals(310.0, value(0x31, "01 36"), d)
        assertEquals(1.0, value(0x34, "80 00 80 00", 0), d)
        assertEquals(0.0, value(0x34, "80 00 80 00", 1), d)
        assertEquals(0.8, value(0x34, "66 66 7F 00", 0), 1e-4)
        assertEquals(-1.0, value(0x34, "66 66 7F 00", 1), d)
        assertNull("34 braucht 4 Bytes", Pids.decode(0x34, ints("80 00")))
    }

    @Test
    fun weiterePidsVomSx4() {
        val d = 1e-9
        // 03 Regelkreisstatus: Byte A, ein Bit je Zustand (SAE J1979); Byte B = System 2, beim SX4 00
        fun status(hex: String) = Pids.decode(0x03, ints(hex))!!.readings.single()
        assertEquals("geregelt – warm, Lambdaregelung aktiv", status("02 00").formatted())
        assertEquals(2.0, status("02 00").value, d)
        assertEquals("ungeregelt – Kaltstart/Warmlauf", status("01 00").formatted())
        assertEquals("ungeregelt – Schub (Einspritzung aus) oder Volllast", status("04 00").formatted())
        assertEquals("ungeregelt – Fehler, Fehlerspeicher lesen", status("08 00").formatted())
        assertEquals("geregelt, aber Sondenfehler – Fehlerspeicher lesen", status("10 00").formatted())
        assertEquals("kein Status (Motor aus?)", status("00 00").formatted())
        assertEquals("unbekannt (03)", status("03 00").formatted())
        assertEquals("nur Byte A zählt", "geregelt – warm, Lambdaregelung aktiv", Pids.decode(0x03, ints("02"))!!.readings[0].formatted())
        // Prozentwerte aus einem Byte: A * 100 / 255
        assertEquals(20 * 100.0 / 255, value(0x2E, "14"), d) // 7,8 %
        assertEquals(100.0, value(0x45, "FF"), d)
        assertEquals(36 * 100.0 / 255, value(0x47, "24"), d) // 14,1 %
        assertEquals(38 * 100.0 / 255, value(0x49, "26"), d)
        assertEquals(19 * 100.0 / 255, value(0x4A, "13"), d)
        assertEquals(0.0, value(0x4C, "00"), d)
        // 43 absolute Last: (256 A + B) * 100 / 255, kann über 100 % gehen
        assertEquals(60 * 100.0 / 255, value(0x43, "00 3C"), d) // 23,5 %
        assertEquals(300 * 100.0 / 255, value(0x43, "01 2C"), d) // 117,6 %
        assertEquals("23,5 %", Pids.decode(0x43, ints("00 3C"))!!.readings[0].formatted())
        assertEquals("Gaspedal D", Pids.decode(0x49, ints("26"))!!.name)
    }

    @Test
    fun oxygenSensorsWithAndWithoutTrim() {
        for (pid in 0x14..0x1B) {
            val v = Pids.decode(pid, ints("5A 83"))!!
            assertEquals(2, v.readings.size)
            assertEquals(0.45, v.readings[0].value, 1e-9)
            assertEquals(2.34375, v.readings[1].value, 1e-9)
            // FF: Sonde regelt nicht mit -> nur die Spannung
            assertEquals(1, Pids.decode(pid, ints("8C FF"))!!.readings.size)
        }
        assertEquals("Lambdasonde Bank 1 Sonde 1", Pids.decode(0x14, ints("5A 83"))!!.name)
        assertEquals("Lambdasonde Bank 2 Sonde 4", Pids.decode(0x1B, ints("5A 83"))!!.name)
        assertNull("zu kurz", Pids.decode(0x0C, ints("0C")))
        assertNull("unbekannt", Pids.decode(0x5C, ints("50")))
    }

    @Test
    fun onlySupportedPidsAreRead() {
        val sx4 = SimulatedSx4()
        val r = rig(sx4)
        val supported = ok(r.obd.supportedPids())
        val live = r.obd.readLive(supported)
        val read = live.map { it.first }.toSet()
        assertEquals(Pids.all.keys.filter { it in sx4.supportedPids }.toSet(), read)
        // Der SX4 hat keine Bank 2, keinen Saugrohrdruck, keine Sprungsonde vorn (14) und keine
        // Umgebungstemperatur: werden nicht angefragt
        assertTrue(0x34 in read && 0x15 in read && 0x10 in read)
        for (pid in listOf(0x08, 0x09, 0x0B, 0x14, 0x18, 0x46)) {
            assertFalse("%02X".format(pid), pid in read)
            assertFalse("01%02X".format(pid) in r.sim.received)
        }
        live.forEach { (pid, a) -> assertTrue("PID " + "%02X".format(pid) + ": $a", a is ObdAnswer.Ok) }
        val values = live.associate { (pid, a) -> pid to (a as ObdAnswer.Ok).value.readings[0].value }
        assertEquals(88.0, values.getValue(0x05), 1e-9)
        assertTrue(values.getValue(0x0C) in 700.0..900.0)
        assertEquals(14.1, values.getValue(0x42), 1e-9)
    }

    // ---------------------------------------------------------------- Fehlercodes

    @Test
    fun dtcBytesToCode() {
        assertEquals("P0133", Dtc.decode(0x01, 0x33).code)
        assertEquals("P0420", Dtc.decode(0x04, 0x20).code)
        assertEquals("C0123", Dtc.decode(0x41, 0x23).code)
        assertEquals("B0123", Dtc.decode(0x81, 0x23).code)
        assertEquals("U1016", Dtc.decode(0xD0, 0x16).code)
        assertEquals("P1A2F", Dtc.decode(0x1A, 0x2F).code)
        assertEquals("P2135", Dtc.decode(0x21, 0x35).code)
    }

    @Test
    fun dtcCategoryFromCodeStructure() {
        assertTrue(Dtc("P0301").category.contains("Zünd"))
        assertTrue(Dtc("P0420").category.contains("Katalysator"))
        assertTrue(Dtc("P0171").category.contains("Kraftstoff"))
        assertTrue(Dtc("P1500").category.contains("herstellerspezifisch"))
        assertFalse(Dtc("P0500").category.contains("herstellerspezifisch"))
        assertEquals("Netzwerk / Kommunikation", Dtc("U0100").category)
        assertTrue(Dtc("P0700").category.contains("Getriebe"))
    }

    @Test
    fun storedPendingPermanentOnCanWithCountByte() {
        val v = TestVehicle()
            .on("03", "7E8" to "43 02 04 20 03 01")
            .on("07", "7E8" to "47 00")
            .on("0A", "7E8" to "4A 01 04 20")
        val r = rig(v)
        assertEquals(listOf("P0420", "P0301"), ok(r.obd.readDtcs(DtcKind.STORED)).dtcs.map { it.code })
        val pending = ok(r.obd.readDtcs(DtcKind.PENDING))
        assertTrue(pending.answered)
        assertTrue(pending.dtcs.isEmpty())
        val perm = ok(r.obd.readDtcs(DtcKind.PERMANENT))
        assertEquals(listOf("P0420"), perm.dtcs.map { it.code })
        assertEquals(listOf("7E8"), perm.dtcs.single().ecus)
    }

    @Test
    fun dtcsFromTwoEcusAreMerged() {
        val v = TestVehicle()
            .on("0100", "7E8" to "41 00 80 00 00 00")
            .on("03", "7E8" to "43 01 04 20", "7E9" to "43 02 04 20 07 00")
        val r = rig(v)
        val dtcs = ok(r.obd.readDtcs(DtcKind.STORED)).dtcs
        assertEquals(listOf("P0420", "P0700"), dtcs.map { it.code })
        assertEquals(listOf("7E8", "7E9"), dtcs[0].ecus)
    }

    @Test
    fun dtcsOnKLineWithoutCountAndWithPadding() {
        // ISO 9141: je Zeile 3 Codes, mit 0000 aufgefüllt, kein Anzahl-Byte
        val v = KLineVehicle(
            "0100" to listOf("41 00 80 00 00 00"),
            "03" to listOf("43 04 20 03 01 01 71", "43 03 02 00 00 00 00"),
        )
        val r = rig(v)
        ok(r.obd.supportedPids())
        assertEquals(3, r.elm.protocolNumber)
        assertEquals(listOf("P0420", "P0301", "P0171", "P0302"), ok(r.obd.readDtcs(DtcKind.STORED)).dtcs.map { it.code })
    }

    @Test
    fun noDataMeansServiceNotAnswered() {
        val r = rig(TestVehicle().on("0100", "7E8" to "41 00 80 00 00 00"))
        ok(r.obd.supportedPids())
        val perm = ok(r.obd.readDtcs(DtcKind.PERMANENT))
        assertFalse(perm.answered)
        assertTrue(perm.dtcs.isEmpty())
    }

    // ---------------------------------------------------------------- Bereitschaft

    @Test
    fun readinessForPetrolEngine() {
        // MIL an, 1 Fehler; B=07: Aussetzer/Kraftstoff/Bauteile unterstützt und fertig
        // C=65: Kat, Tankentlüftung, Lambdasonde, Sondenheizung; D=04: Tankentlüftung NICHT fertig
        val rd = Readiness.decode(0x81, 0x07, 0x65, 0x04)
        assertTrue(rd.milOn)
        assertEquals(1, rd.dtcCount)
        assertTrue(rd.sparkIgnition)
        val m = rd.monitors.associateBy { it.name }
        assertTrue(m.getValue("Katalysator").supported && m.getValue("Katalysator").complete)
        assertTrue(m.getValue("Tankentlüftung").supported)
        assertFalse(m.getValue("Tankentlüftung").complete)
        assertFalse(m.getValue("Abgasrückführung / VVT").supported)
        assertTrue(m.getValue("Zündaussetzer").supported && m.getValue("Zündaussetzer").complete)
        assertFalse(rd.allComplete)
        assertEquals(listOf("Tankentlüftung"), rd.incomplete.map { it.name })

        // Alles fertig, MIL aus
        val fine = Readiness.decode(0x00, 0x07, 0x65, 0x00)
        assertFalse(fine.milOn)
        assertTrue(fine.allComplete)
        // Kontinuierlicher Monitor unvollständig (Bit 4 = Aussetzer)
        assertFalse(Readiness.decode(0x00, 0x17, 0x00, 0x00).monitors.first { it.name == "Zündaussetzer" }.complete)
        // Diesel (Bit 3 in B gesetzt) wird erkannt
        assertFalse(Readiness.decode(0x00, 0x0F, 0x00, 0x00).sparkIgnition)
    }

    // ---------------------------------------------------------------- Freeze Frame, VIN, Mode 04

    @Test
    fun freezeFrameOfStoredDtc() {
        val r = rig(SimulatedSx4())
        val ff = ok(r.obd.freezeFrame())
        assertEquals("P0420", ff.dtc!!.code)
        val v = ff.values.associate { it.pid to it.readings[0].value }
        assertEquals(2450.0, v.getValue(0x0C), 1e-9)
        assertEquals(87.0, v.getValue(0x0D), 1e-9)
        assertEquals(91.0, v.getValue(0x05), 1e-9)
        // Anfragen haben das Format 02 PP 00 (Rahmen 0)
        assertTrue("020C00" in r.sim.received)
        assertTrue("020200" in r.sim.received)
    }

    @Test
    fun vinOverCanMultiFrame() {
        // Der SX4 selbst liefert keine VIN (Mitschnitt 02.12.2026); die Dekodierung bleibt für andere Steuergeräte belegt
        val vin = "TSMEYA21S00123456".toByteArray().hex()
        val r = rig(TestVehicle().on("0100", "7E8" to "41 00 80 00 00 00").on("0902", "7E8" to "49 02 01 $vin"))
        assertEquals("TSMEYA21S00123456", ok(r.obd.vin()))
    }

    @Test
    fun vinNotDeliveredIsNoData() {
        val r = rig(SimulatedSx4())
        val a = r.obd.vin()
        assertTrue(a is ObdAnswer.Fail)
        assertEquals(de.sx4diag.elm.ElmError.NO_DATA, (a as ObdAnswer.Fail).error)
    }

    @Test
    fun vinOverKLineWithCounterAndLeadingZeros() {
        val vin = "TSMEYA21S00123456".map { "%02X".format(it.code) }
        val lines = listOf(
            "49 02 01 00 00 00 ${vin[0]}",
            "49 02 02 ${vin.subList(1, 5).joinToString(" ")}",
            "49 02 03 ${vin.subList(5, 9).joinToString(" ")}",
            "49 02 04 ${vin.subList(9, 13).joinToString(" ")}",
            "49 02 05 ${vin.subList(13, 17).joinToString(" ")}",
        )
        val r = rig(KLineVehicle("0100" to listOf("41 00 80 00 00 00"), "0902" to lines))
        assertEquals("TSMEYA21S00123456", ok(r.obd.vin()))
    }

    @Test
    fun clearDtcsResetsReadinessOnlyWithConfirmation() {
        val sx4 = SimulatedSx4()
        val r = rig(sx4)
        assertTrue(ok(r.obd.readiness()).milOn)
        assertTrue(ok(r.obd.readiness()).monitors.first { it.name == "Katalysator" }.complete)
        assertThrows(IllegalArgumentException::class.java) { r.elm.obd("04") }
        assertFalse("04" in r.sim.received)

        assertEquals(Unit, ok(r.obd.clearDtcs(ClearDtcConfirmation.confirmedByUser(auWarningAcknowledged = true))))
        assertTrue(ok(r.obd.readDtcs(DtcKind.STORED)).dtcs.isEmpty())
        val after = ok(r.obd.readiness())
        assertFalse(after.milOn)
        // Genau davor warnt die App: alle Monitore stehen wieder auf "nicht abgeschlossen"
        assertTrue(after.supported.isNotEmpty())
        assertTrue(after.supported.filter { it.name != "Zündaussetzer" && it.name != "Kraftstoffsystem" && it.name != "Bauteile" }.none { it.complete })
        assertNull(ok(r.obd.freezeFrame()).dtc)
    }
}

/** K-Line-Fahrzeug (ISO 9141-2): jede Antwortzeile ist eine eigene Nachricht von Adresse 10. */
private class KLineVehicle(vararg answers: Pair<String, List<String>>) : SimVehicle {
    override val protocol = 3
    override val ignitionOn = true
    override val batteryVolts = 12.4
    private val map = answers.toMap()
    override fun respond(request: ByteArray) =
        map[request.joinToString("") { "%02X".format(it) }]?.map { de.sx4diag.sim.SimReply("10", bytes(it)) } ?: emptyList()
}

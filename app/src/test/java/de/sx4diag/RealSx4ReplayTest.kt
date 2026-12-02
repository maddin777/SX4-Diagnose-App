package de.sx4diag

import de.sx4diag.core.TraceLog
import de.sx4diag.elm.AdapterCheck
import de.sx4diag.obd.Readiness
import de.sx4diag.rec.CsvFormat
import de.sx4diag.rec.LiveRecorder
import de.sx4diag.sim.AdapterProfile
import de.sx4diag.sim.SimulatedElm327
import de.sx4diag.sim.SimulatedSx4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

/**
 * Erster echter Lauf am SX4 (02.12.2026, Pixel 7 Pro, blauer "OBD II Mini"-Adapter, nur lesend):
 * Verbinden, zweimal "Fahrzeug lesen", Adapter-Selbsttest, "Fahrzeug lesen", "Fehler lesen",
 * 7 Durchläufe Live-Werte (kalter Motor im Leerlauf).
 *
 * Die App muss Befehl für Befehl dasselbe senden wie am Auto ([ReplayElmTransport]). Die erwarteten
 * Werte sind von Hand aus den Rohbytes nach SAE J1979 gerechnet (Rechnung jeweils im Kommentar).
 */
class RealSx4ReplayTest {

    private val clock = FakeClock()
    private val replay = ReplayElmTransport.fromResource("/real/SX4-Diagnose_2026-12-02_12-08-54-710_bt.txt", clock)
    private val session = DiagSession(replay, clock, TraceLog(clock))

    /** Live-PIDs, die die App beim Mitschnitt (02.12.2026) gelesen hat. */
    private val loggedLivePids =
        listOf(0x04, 0x05, 0x06, 0x07, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11, 0x15, 0x1F, 0x21, 0x30, 0x31, 0x33, 0x34, 0x42)

    /** Gemeldete PIDs aus 41 00 BE 1F A8 13 / 41 20 80 05 B0 01 / 41 40 6A D0 00 00 (ohne Ketten-Bits 20, 40). */
    private val sx4Pids = setOf(
        0x01, 0x03, 0x04, 0x05, 0x06, 0x07, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11, 0x13, 0x15, 0x1C, 0x1F,
        0x21, 0x2E, 0x30, 0x31, 0x33, 0x34,
        0x42, 0x43, 0x45, 0x47, 0x49, 0x4A, 0x4C,
    )

    private fun incomplete(rd: Readiness) = rd.incomplete.map { it.name }.toSet()

    @Test
    fun wholeSessionReplaysAndDecodes() {
        // ---- Verbinden: ATZ ATE0 ATL0 ATS0 ATH1 ATSP0
        val adapter = session.open()
        assertEquals("ELM327 v1.5", adapter.version)
        // Prüfbar sind hier nur Echo und Leerzeichen (stehen in den RX-Zeilen). Zeilenvorschübe, Leerzeilen und
        // unlesbare Zeichen entfernt die App vor dem Protokollieren – dafür gibt der Mitschnitt nichts her.
        assertTrue("Adapter hält sich an E0/S0: ${adapter.quirks}", adapter.quirks.isEmpty())

        // ---- Fahrzeug lesen (mit Protokollsuche)
        val v1 = session.readVehicle()
        assertTrue(v1.error, v1.reachable)
        assertEquals(6, v1.protocol) // ATDPN -> A6
        assertEquals(sx4Pids, v1.supportedPids)
        assertEquals(29, v1.supportedPids.size)
        // Mode 09 PID 02 -> NO DATA: der SX4 liefert keine Fahrgestellnummer über OBD
        assertNull(v1.vin)
        assertTrue(v1.vinError != null)
        // 41 01 00 07 61 61: MIL aus, 0 Fehler, Benziner; C=61 Kat/Sonde/Heizung vorhanden, D=61 alle drei offen
        val rd1 = v1.readiness!!
        assertFalse(rd1.milOn)
        assertEquals(0, rd1.dtcCount)
        assertTrue(rd1.sparkIgnition)
        assertEquals(
            setOf("Zündaussetzer", "Kraftstoffsystem", "Bauteile", "Katalysator", "Lambdasonde", "Lambdasondenheizung"),
            rd1.supported.map { it.name }.toSet(),
        )
        assertEquals(setOf("Katalysator", "Lambdasonde", "Lambdasondenheizung"), incomplete(rd1))
        // Der Mitschnitt stammt von der App vor Vertrag 4: damals wurden diese 18 PIDs live gelesen.
        // Seit Vertrag 4 rechnet die App auch 03, 2E, 43, 45, 47, 49, 4A, 4C um (vom SX4 gemeldet, im Mitschnitt nie abgefragt).
        assertEquals(
            (loggedLivePids + listOf(0x03, 0x2E, 0x43, 0x45, 0x47, 0x49, 0x4A, 0x4C)).sorted(),
            v1.livePids.toList(),
        )

        // ---- Fahrzeug lesen (Protokoll schon bekannt: kein ATDPN)
        val v2 = session.readVehicle()
        assertEquals(sx4Pids, v2.supportedPids)

        // ---- Adapter-Selbsttest
        val rep = session.adapterCheck()
        assertEquals("ELM327 v1.5", rep.version)
        assertEquals("OBDII to RS232 Interpreter", rep.deviceDescription)
        assertEquals("14.2V", rep.voltage)
        assertEquals(6, rep.protocol)
        assertTrue(rep.vehicleReachable)
        assertEquals(listOf("ATPPS"), rep.rejected)
        assertEquals(AdapterCheck.Verdict.USABLE, rep.verdict)
        assertEquals("OK", rep.answers["ATIGN"]) // Nachbau: "OK" statt ON/OFF
        assertEquals("OK", rep.answers["ATCS"])
        assertEquals(listOf("ATIGN", "ATCS"), rep.fakeOk)
        assertTrue(rep.notes.toString(), rep.notes.any { "1.5" in it && "Nachbau" in it })

        // ---- Fahrzeug lesen (nach der Init im Selbsttest erneut mit Suche)
        assertEquals(sx4Pids, session.readVehicle().supportedPids)

        // ---- Fehler lesen
        val f = session.readFaults()
        assertTrue(f.errors.toString(), f.errors.isEmpty())
        assertTrue(f.stored!!.answered) // 43 00
        assertTrue(f.stored.dtcs.isEmpty())
        assertTrue(f.pending!!.answered) // 47 00
        assertTrue(f.pending.dtcs.isEmpty())
        assertFalse("0A -> NO DATA", f.permanent!!.answered)
        // 42 02 00 00 00: kein Freeze Frame gespeichert
        assertNull(f.freezeFrame!!.dtc)
        // 41 01 00 07 61 21: inzwischen ist die Sondenheizung fertig (Bit 6 in D jetzt 0)
        assertEquals(setOf("Katalysator", "Lambdasonde"), incomplete(f.readiness!!))

        // ---- 7 Durchläufe Live-Werte
        val cycles = (1..7).map { session.readLive(loggedLivePids.toSet()) }
        cycles.forEach { c -> c.forEach { assertNull("PID %02X".format(it.pid) + ": " + it.error, it.error) } }
        val first = cycles.first().associate { it.pid to it.value!!.readings }
        val d = 1e-6
        assertEquals(55 * 100.0 / 255, first.getValue(0x04)[0].value, d) // 37h = 55 -> 21,6 %
        assertEquals(29.0, first.getValue(0x05)[0].value, d) // 45h = 69 - 40
        assertEquals(-3.90625, first.getValue(0x06)[0].value, d) // 7Bh = 123 -> (123-128)*100/128
        assertEquals(0.0, first.getValue(0x07)[0].value, d) // 80h
        assertEquals(1287.0, first.getValue(0x0C)[0].value, d) // 141Ch = 5148 / 4 (kalter Leerlauf)
        assertEquals(0.0, first.getValue(0x0D)[0].value, d)
        assertEquals(29.0, first.getValue(0x0E)[0].value, d) // BAh = 186 / 2 - 64
        assertEquals(10.0, first.getValue(0x0F)[0].value, d) // 32h = 50 - 40
        assertEquals(3.99, first.getValue(0x10)[0].value, d) // 018Fh = 399 / 100
        assertEquals(36 * 100.0 / 255, first.getValue(0x11)[0].value, d) // 24h -> 14,1 %
        assertEquals(1, first.getValue(0x15).size) // 5E FF: Sonde hinter dem Kat ohne Trim
        assertEquals(0.47, first.getValue(0x15)[0].value, d) // 5Eh = 94 / 200
        assertEquals(150.0, first.getValue(0x1F)[0].value, d) // 0096h
        assertEquals(0.0, first.getValue(0x21)[0].value, d) // keine km mit MIL
        assertEquals(0.0, first.getValue(0x30)[0].value, d) // 0 Warmläufe seit Löschen
        assertEquals(0.0, first.getValue(0x31)[0].value, d) // 0 km seit Löschen
        assertEquals(101.0, first.getValue(0x33)[0].value, d) // 65h
        assertEquals(32864 * 2.0 / 65536, first.getValue(0x34)[0].value, d) // 8060h -> Lambda 1,0029
        assertEquals(32767 / 256.0 - 128, first.getValue(0x34)[1].value, d) // 7FFFh -> -0,004 mA
        assertEquals(14.6, first.getValue(0x42)[0].value, d) // 3908h = 14600 mV

        val last = cycles.last().associate { it.pid to it.value!!.readings }
        assertEquals(31.0, last.getValue(0x05)[0].value, d) // 47h: Motor wird warm
        assertEquals(1262.5, last.getValue(0x0C)[0].value, d) // 13BAh = 5050 / 4
        assertEquals(32872 * 2.0 / 65536, last.getValue(0x34)[0].value, d) // 8068h
        assertEquals(0.0, last.getValue(0x34)[1].value, d) // 8000h

        // ---- Dieselben 7 Durchläufe als CSV (Vertrag 4)
        val lines = mutableListOf<String>()
        val rec = LiveRecorder(loggedLivePids.toSet(), 0, { lines += it }, ZoneOffset.UTC)
        cycles.forEachIndexed { i, c -> rec.add(c, 2000L * (i + 1)) }
        assertEquals(8, lines.size)
        val head = lines[0].removePrefix(CsvFormat.BOM).split(";")
        val row = lines[1].split(";")
        assertEquals(head.size, row.size)
        fun cell(col: String) = row[head.indexOf(col).also { assertTrue(col, it >= 0) }]
        assertEquals("1287", cell("Drehzahl [1/min]"))
        assertEquals("29", cell("Kühlmitteltemperatur [°C]"))
        assertEquals("3,99", cell("Luftmasse [g/s]"))
        assertEquals("1,003", cell("Lambda Bank 1 Sonde 1"))
        assertEquals("", cell("Lambdasonde Bank 1 Sonde 2 Kurzzeit-Korrektur [%]")) // 5E FF
        // 3,99 g/s / (14,4 × 1,0029) = 0,2763 g/s; × 3600 / 745 = 1,34 l/h (kalter Leerlauf)
        assertEquals("1,34", cell("Verbrauch berechnet [l/h]"))
        assertEquals("", cell("Verbrauch berechnet [l/100 km]")) // Stand

        // Der ganze Mitschnitt wurde abgespielt, kein Befehl fehlt oder ist zu viel
        assertTrue("abgespielt bis ${replay.position}", replay.finished)
    }

    /** Das Simulatorprofil für den Demo-Modus antwortet im Selbsttest wie der echte Adapter. */
    @Test
    fun miniProfileAnswersLikeRealAdapter() {
        val real = DiagSession(replay, clock, TraceLog(clock)).run {
            open(); readVehicle(); readVehicle(); adapterCheck()
        }
        val simClock = FakeClock()
        val sim = DiagSession(SimulatedElm327(AdapterProfile.OBD_II_MINI, SimulatedSx4(), simClock), simClock, TraceLog(simClock))
        sim.open()
        val demo = sim.adapterCheck()
        // Spannung hängt vom Auto ab (echt 14,2 V, Simulation 14,1 V), alles andere vom Adapter
        assertEquals(real.answers - "ATRV", demo.answers - "ATRV")
        assertEquals(real.version, demo.version)
        assertEquals(real.deviceDescription, demo.deviceDescription)
        assertEquals(real.rejected, demo.rejected)
        assertEquals(real.fakeOk, demo.fakeOk)
        assertEquals(real.quirks, demo.quirks)
        assertEquals(real.verdict, demo.verdict)
        assertEquals(real.protocol, demo.protocol)
    }

    /** Auch der simulierte SX4 liefert wie der echte keine Fahrgestellnummer und keine permanenten Fehler. */
    @Test
    fun simulatedSx4LikeRealCarForVinAndPermanent() {
        val simClock = FakeClock()
        val sim = DiagSession(SimulatedElm327(AdapterProfile.OBD_II_MINI, SimulatedSx4(), simClock), simClock, TraceLog(simClock))
        sim.open()
        val v = sim.readVehicle()
        assertNull(v.vin)
        assertEquals("vom Fahrzeug nicht geliefert (Mode 09 nicht unterstützt)", v.vinError)
        assertEquals(sx4Pids, v.supportedPids)
        assertFalse(sim.readFaults().permanent!!.answered)
        // und beim echten Lauf dieselbe Meldung
        session.open()
        assertEquals(v.vinError, session.readVehicle().vinError)
    }
}

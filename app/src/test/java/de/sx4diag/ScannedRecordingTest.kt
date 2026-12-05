package de.sx4diag

import de.sx4diag.core.TraceLog
import de.sx4diag.elm.ElmTransport
import de.sx4diag.rec.Recordings
import de.sx4diag.rec.RecordingEnd
import de.sx4diag.rec.RecordingSchedule
import de.sx4diag.rec.ScannedRecording
import de.sx4diag.sim.AdapterProfile
import de.sx4diag.sim.SimulatedElm327
import de.sx4diag.sim.SimulatedSx4
import de.sx4diag.wartung.EntryKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.ZoneOffset

/**
 * Vertrag 7: Aufnahme mit Fehlerscan bei Start und Ende gegen den simulierten SX4 (gespeichert P0420, anstehend
 * P0301). Alle an den Adapter gesendeten Befehle werden mitgeschnitten: der Scan liest nur, nie Mode 04.
 */
class ScannedRecordingTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** Schneidet jeden gesendeten Befehl mit ("03", "0101", "ATZ" …); [dead] = Adapter antwortet nicht mehr. */
    private class Recorder(val inner: ElmTransport, val clock: FakeClock) : ElmTransport by inner {
        val sent = mutableListOf<String>()
        var dead = false

        // Wie ein echter Socket: die Wartezeit vergeht, dann Zeitüberschreitung
        override fun readByte(timeoutMs: Int): Int =
            if (dead) -1.also { clock.t += maxOf(timeoutMs, 1) } else inner.readByte(timeoutMs)
        private val buf = StringBuilder()
        override fun write(data: ByteArray) {
            for (b in data) {
                val c = (b.toInt() and 0xFF).toChar()
                if (c == '\r') {
                    sent += buf.toString().replace(" ", "").uppercase()
                    buf.clear()
                } else buf.append(c)
            }
            inner.write(data)
        }
    }

    private var now = 1_796_400_000_000L
    private val clock = FakeClock()
    private val sx4 = SimulatedSx4()
    private val rec = Recorder(SimulatedElm327(AdapterProfile.OBD_II_MINI, sx4, clock), clock)
    private val log = TraceLog(clock)
    private val session = DiagSession(rec, clock, log).apply { open() }
    private val vehicle = session.readVehicle()
    private val store by lazy { Recordings.store(tmp.root) { now } }

    private fun obd(cmds: List<String>) = cmds.filter { !it.startsWith("AT") && it.isNotEmpty() }

    private fun assertScan(cmds: List<String>) {
        val o = obd(cmds)
        for (mode in listOf("03", "07", "0A")) assertTrue("$mode in $o", o.any { it == mode || it.startsWith(mode) && it.length <= 3 })
        assertTrue("Freeze Frame (02xx) in $o", o.any { it.startsWith("02") })
        assertTrue("Bereitschaft (0101) in $o", o.any { it.startsWith("0101") })
    }

    private fun startRecording(label: String = "bt"): Pair<ScannedRecording, List<String>> {
        val from = rec.sent.size
        val r = ScannedRecording.start(session, store, vehicle.livePids, label) { now }
        return r to rec.sent.subList(from, rec.sent.size).toList()
    }

    private fun rounds(r: ScannedRecording, n: Int) {
        val s = RecordingSchedule()
        repeat(n) {
            now += 1_000
            r.add(session.readLive(s.next(setOf(0x0C, 0x0D), vehicle.livePids)), now)
        }
    }

    @Test
    fun startUndEndeLesenFehlerNieMode04() {
        val (r, atStart) = startRecording()
        assertScan(atStart)
        // der Startscan liegt vor der ersten Zeile: die Datei hat noch keine
        assertEquals(0, r.rows)
        assertTrue("Startscan im Trace", log.snapshot().any { it.contains("Fehlerscan Start: ") && it.contains("P0420") })
        rounds(r, 5)

        val from = rec.sent.size
        val e = r.stop(session, scanEnd = true, note = null, nowMs = { now }, km = { 98_765 }, newId = { "e1" }, zone = ZoneOffset.UTC)
        assertScan(rec.sent.subList(from, rec.sent.size))
        assertTrue("Endscan im Trace", log.snapshot().any { it.contains("Fehlerscan Ende: ") })

        assertFalse("nie Mode 04: ${rec.sent}", obd(rec.sent).any { it.startsWith("04") })
        assertNotNull(e)
        assertEquals(EntryKind.BEFUND, e!!.kind)
        assertEquals("Fehlerscan Aufnahme: P0420, P0301", e.title)
        assertEquals(98_765, e.km)
        assertTrue(e.text, e.text.contains("Start 16:00:00:"))
        assertTrue(e.text, e.text.contains("Ende 16:00:05:"))
        assertTrue(e.text, e.text.contains("SX4-Aufzeichnung_") && e.text.contains("_bt.csv"))
        assertEquals(1, store.sessions().size)
    }

    @Test
    fun ohneVerbindungKeinEndscanNurHinweis() {
        val (r, _) = startRecording()
        rounds(r, 2)
        val from = rec.sent.size
        val e = r.stop(session, scanEnd = false, note = "Verbindung getrennt", nowMs = { now }, km = { null }, newId = { "e2" })!!
        assertEquals("beim Trennen nichts mehr gesendet", from, rec.sent.size)
        assertEquals("Fehlerscan Aufnahme: P0420, P0301 (Ende nicht gelesen)", e.title)
        assertTrue(e.text, e.text.endsWith("Ende: nicht gelesen – Verbindung getrennt."))

        val (r2, _) = startRecording()
        rounds(r2, 1)
        val e2 = r2.stop(null, scanEnd = true, note = null, nowMs = { now }, km = { null }, newId = { "e3" })!!
        assertTrue(e2.text, e2.text.endsWith("Ende: nicht gelesen – nicht verbunden."))
    }

    @Test
    fun adapterWegBeimEndscan() {
        val (r, _) = startRecording()
        rounds(r, 1)
        rec.dead = true // Adapter weg (Stecker gezogen, Zündung aus)
        val e = r.stop(session, scanEnd = true, note = null, nowMs = { now }, km = { null }, newId = { "e4" })!!
        assertTrue(e.title, e.title.endsWith("(Ende nicht gelesen)"))
        assertTrue(e.text, e.text.contains("Ende: nicht gelesen – Endscan fehlgeschlagen"))
    }

    /** Welcher Weg mit Endscan endet: nur das reguläre Ende; Schließen geht vor Trennen geht vor Fehler. */
    @Test
    fun endeMitOderOhneEndscan() {
        assertEquals(RecordingEnd(true, null), RecordingEnd.afterLoop(closing = false, disconnecting = false, error = null))
        assertEquals(RecordingEnd(false, "Verbindung getrennt"), RecordingEnd.afterLoop(false, true, null))
        assertEquals(RecordingEnd(false, "Abfrage mit Fehler beendet (Zeitüberschreitung)"),
            RecordingEnd.afterLoop(false, false, java.io.IOException("Zeitüberschreitung")))
        // App wird geschlossen: der Socket ist schon zu, der Lesefehler ist Folge, nicht Grund
        assertEquals(RecordingEnd(false, "App geschlossen"), RecordingEnd.afterLoop(true, false, java.io.IOException("Socket closed")))
        assertEquals(RecordingEnd(false, "Verbindung getrennt"), RecordingEnd.afterLoop(false, true, java.io.IOException("x")))
    }

    @Test
    fun demoUndLeereAufnahmeOhneEintrag() {
        val (d, _) = startRecording("demo")
        rounds(d, 2)
        assertNull("Demo: kein Wartungsbuch-Eintrag", d.stop(session, true, null, { now }, { null }, { "d" }))
        // Aufnahme ohne Zeile: Datei verworfen, kein Endscan, kein Eintrag
        val (empty, _) = startRecording()
        val from = rec.sent.size
        assertNull(empty.stop(session, true, null, { now }, { null }, { "x" }))
        assertEquals(from, rec.sent.size)
    }
}

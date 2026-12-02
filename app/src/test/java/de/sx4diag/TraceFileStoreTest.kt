package de.sx4diag

import de.sx4diag.core.TraceFileStore
import de.sx4diag.core.TraceLog
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.io.Writer
import java.util.concurrent.CountDownLatch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TraceFileStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val stores = mutableListOf<TraceFileStore>()

    /** Uhr, die bei jedem Aufruf eine Sekunde weiterzählt: jede Sitzung bekommt einen eigenen Namen. */
    private fun store(keep: Int = 20, maxBytes: Long = 20L * 1024 * 1024): TraceFileStore {
        var t = 1_764_000_000_000L
        return TraceFileStore(tmp.root, keep, maxBytes, nowMs = { t += 1000; t }).also { stores += it }
    }

    @After
    fun tearDown() = stores.forEach { it.shutdown() }

    private fun TraceFileStore.sessionWith(label: String, vararg lines: String) {
        startSession(label)
        lines.forEach(::append)
        endSession()
    }

    @Test
    fun oneFilePerSession() {
        val s = store()
        s.sessionWith("01", "erste A", "erste B")
        s.sessionWith("demo", "zweite A")
        assertTrue(s.flush())

        val files = s.sessions()
        assertEquals(2, files.size)
        val newest = files[0].readLines()
        val oldest = files[1].readLines()
        assertTrue(newest[0].startsWith("# SX4 Diagnose Protokoll"))
        assertTrue(files[0].name.endsWith("_demo.txt"))
        assertEquals(listOf("zweite A"), newest.drop(1))
        assertEquals(listOf("erste A", "erste B"), oldest.drop(1))
    }

    @Test
    fun allLinesReachTheFile() {
        val s = store()
        s.startSession("01")
        val lines = (1..20_000).map { "%9.3f  RX %02X".format(it / 1000.0, it and 0xFF) }
        lines.forEach(s::append)
        assertTrue(s.flush())
        // Datei ist schon vor endSession() vollständig lesbar (wichtig fürs Teilen während der Verbindung)
        assertEquals(lines, s.currentFile!!.readLines().drop(1))
        s.endSession()
        assertTrue(s.flush())
        assertEquals(null, s.currentFile)
    }

    @Test
    fun linesOutsideSessionAreNotWritten() {
        val s = store()
        s.append("vor der Sitzung")
        s.sessionWith("01", "drin")
        s.append("nach der Sitzung")
        assertTrue(s.flush())
        assertEquals(listOf("drin"), s.sessions().single().readLines().drop(1))
    }

    @Test
    fun keepsOnlyNewestFiles() {
        val s = store(keep = 20)
        repeat(25) { i -> s.sessionWith("s$i", "Zeile $i") }
        assertTrue(s.flush())

        val files = s.sessions()
        assertEquals(20, files.size)
        // neueste zuerst: Sitzung 24 vorne, Sitzungen 0-4 gelöscht
        assertEquals("Zeile 24", files.first().readLines()[1])
        assertEquals("Zeile 5", files.last().readLines()[1])
    }

    @Test
    fun sizeLimitStopsWritingWithNotice() {
        val s = store(maxBytes = 2000)
        s.startSession("01")
        repeat(500) { s.append("x".repeat(49)) }
        s.endSession()
        assertTrue(s.flush())

        val f = s.sessions().single()
        val lines = f.readLines()
        assertTrue("Datei zu groß: ${f.length()}", f.length() <= 2000 + 200)
        assertTrue(lines.last().contains("Größenlimit"))
        assertTrue(lines.size < 50)
    }

    /** Simuliert einen hängenden Speicher: jedes Schreiben wartet, bis [gate] geöffnet wird. */
    private class GateWriter(private val inner: Writer, private val gate: CountDownLatch) : Writer() {
        override fun write(cbuf: CharArray, off: Int, len: Int) {
            gate.await()
            inner.write(cbuf, off, len)
        }

        override fun flush() = inner.flush()
        override fun close() = inner.close()
    }

    // Timeout: würde log() auf den Speicher warten, hinge der Test sonst für immer statt rot zu werden
    @Test(timeout = 10_000)
    fun traceLogDoesNotWaitForSlowStorage() {
        val gate = CountDownLatch(1)
        var t = 1_764_000_000_000L
        val s = TraceFileStore(
            tmp.root,
            nowMs = { t += 1000; t },
            openWriter = { GateWriter(OutputStreamWriter(FileOutputStream(it, true), Charsets.UTF_8), gate) },
        ).also { stores += it }
        val log = TraceLog(FakeClock())
        log.sink = s::append

        s.startSession("01")
        val start = System.nanoTime()
        repeat(5000) { log.log("TX %02X".format(it and 0xFF)) }
        val ms = (System.nanoTime() - start) / 1_000_000
        // Speicher hängt noch komplett, trotzdem kehrt log() sofort zurück
        assertTrue("log() hat $ms ms gebraucht", ms < 1000)
        assertEquals(1, gate.count)

        gate.countDown()
        assertTrue(s.flush())
        val written = s.currentFile!!.readLines().drop(1)
        assertEquals(log.snapshot(), written)
    }

    @Test(timeout = 10_000)
    fun hangingStorageDropsLinesInsteadOfGrowingWithoutLimit() {
        val gate = CountDownLatch(1)
        var t = 1_764_000_000_000L
        val s = TraceFileStore(
            tmp.root,
            nowMs = { t += 1000; t },
            maxPendingLines = 100,
            openWriter = { GateWriter(OutputStreamWriter(FileOutputStream(it, true), Charsets.UTF_8), gate) },
        ).also { stores += it }

        s.startSession("01")
        repeat(1000) { s.append("Zeile $it") }
        gate.countDown()
        // Nach dem Freigeben laufen neue Zeilen wieder normal durch
        assertTrue(s.flush())
        s.append("danach")
        s.endSession()
        assertTrue(s.flush())

        val lines = s.sessions().single().readLines().drop(1)
        assertEquals("Zeile 0", lines.first())
        assertTrue("zu viele Zeilen gepuffert: ${lines.size}", lines.size <= 100 + 2)
        assertEquals("# 900 Zeilen verworfen (Speicher zu langsam)", lines[lines.size - 2])
        assertEquals("danach", lines.last())
    }

    @Test
    fun displayNameShowsDateAndLabel() {
        assertEquals("26.11.2026 14:03:05 · demo", TraceFileStore.displayName("log_2026-11-26_14-03-05-123_demo.txt"))
        assertEquals("26.11.2026 14:03:05", TraceFileStore.displayName("log_2026-11-26_14-03-05-123.txt"))
        assertEquals("fremd.txt", TraceFileStore.displayName("fremd.txt"))
        // Rundweg: erzeugter Name lässt sich wieder anzeigen
        assertTrue(TraceFileStore.displayName(TraceFileStore.fileName(1_764_000_000_000L, "demo")).endsWith(" · demo"))
    }

    @Test
    fun foreignFilesAreIgnoredAndKept() {
        val other = tmp.newFile("notizen.txt")
        val s = store(keep = 1)
        s.sessionWith("a", "1")
        s.sessionWith("b", "2")
        assertTrue(s.flush())
        assertEquals(1, s.sessions().size)
        assertTrue(other.exists())
    }

    @Test
    fun newFilesCarrySx4InTheName() {
        val s = store()
        s.sessionWith("bt", "TX ATZ")
        assertTrue(s.flush())
        val name = s.sessions().single().name
        assertTrue(name, name.startsWith("SX4-Diagnose_"))
        assertTrue(name, Regex("""SX4-Diagnose_\d{4}-\d{2}-\d{2}_\d{2}-\d{2}-\d{2}-\d{3}_bt\.txt""").matches(name))
        assertEquals("02.12.2026 12:08:54 · bt", TraceFileStore.displayName("SX4-Diagnose_2026-12-02_12-08-54-710_bt.txt"))
    }

    @Test
    fun oldLogFilesStayVisibleSortedByTime() {
        // Datei aus Vertrag 1 (vor der Umbenennung) liegt noch im Ordner
        val old = File(tmp.root, "log_2025-11-24_10-00-00-000_bt.txt").apply { writeText("# alt\n") }
        val s = store() // Uhr ab 2025-11-24 ~16:00, also neuer als die alte Datei
        s.sessionWith("demo", "neu")
        assertTrue(s.flush())
        val files = s.sessions()
        assertEquals(2, files.size)
        assertTrue(files[0].name.startsWith("SX4-Diagnose_"))
        assertEquals(old, files[1])
        assertEquals("24.11.2025 10:00:00 · bt", TraceFileStore.displayName(old.name))
        // Aufräumen zählt alte Dateien mit
        val s1 = store(keep = 1)
        s1.sessionWith("x", "1")
        assertTrue(s1.flush())
        assertFalse(old.exists())
    }

    @Test
    fun timestampsRestartAtConnection() {
        val clock = FakeClock()
        val log = TraceLog(clock)
        clock.t = 3_269_902 // App läuft schon fast eine Stunde
        log.log("vorher")
        log.restartClock()
        clock.t += 497
        log.log("Bluetooth: verbunden über SPP")
        val lines = log.snapshot()
        assertTrue(lines[0], lines[0].trim().startsWith("3269.902"))
        assertEquals("    0.497  Bluetooth: verbunden über SPP", lines[1])
    }
}

package de.sx4diag

import de.sx4diag.rec.FaultScanReport
import de.sx4diag.wartung.Entry
import de.sx4diag.wartung.EntryKind
import de.sx4diag.wartung.MaintenanceBook
import de.sx4diag.wartung.MaintenanceRepository
import de.sx4diag.wartung.MaintenanceStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

/** Vertrag 7: Wartungs-Tab und Diagnose (Fehlerscan-Eintrag) schreiben in ein Buch, ohne sich zu überschreiben. */
class MaintenanceRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun entry(id: String, kind: EntryKind = EntryKind.BEFUND) = Entry(id, null, null, kind, "T $id", "")

    @Test
    fun zweiSchreiberVerlierenNichts() {
        val file = tmp.root.resolve("wartung/wartungsbuch.json")
        val repo = MaintenanceRepository.shared(file)
        assertSame("eine Instanz je Datei und Prozess", repo, MaintenanceRepository.shared(file))
        repo.ensureLoaded()
        val go = CountDownLatch(1)
        // "Wartungs-Tab" und "Diagnose" schreiben gleichzeitig je 50 Einträge
        val writers = listOf("w", "d").map { who ->
            thread {
                go.await()
                repeat(50) { i -> repo.update { it.upsert(entry("$who$i", if (who == "w") EntryKind.WARTUNG else EntryKind.BEFUND)) } }
            }
        }
        go.countDown()
        writers.forEach { it.join() }
        assertEquals(100, repo.state.value.book.entries.size)
        // auch in der Datei: ein frischer Leser sieht alle
        val fromFile = MaintenanceStore(file).load().getOrThrow()
        assertEquals(100, fromFile.entries.size)
        assertEquals(50, fromFile.entries.count { it.kind == EntryKind.BEFUND })
    }

    @Test
    fun aenderungGehtAufDenNeuestenStand() {
        val repo = MaintenanceRepository(MaintenanceStore(tmp.root.resolve("b.json")))
        repo.update { it.copy(currentKm = 98_000) }
        // die Diagnose fügt den Befund an – der km-Stand des Wartungs-Tabs bleibt
        repo.update { it.upsert(entry("scan")) }
        val b = MaintenanceStore(tmp.root.resolve("b.json")).load().getOrThrow()
        assertEquals(98_000, b.currentKm)
        assertEquals(listOf("scan"), b.entries.map { it.id })
    }

    @Test
    fun unlesbareDateiSperrtBisErsetzt() {
        val f = tmp.root.resolve("kaputt.json").apply { writeText("{kein json") }
        val repo = MaintenanceRepository(MaintenanceStore(f))
        val s = repo.ensureLoaded()
        assertTrue(s.loadFailed)
        assertTrue(repo.update { it.upsert(entry("x")) }.isFailure)
        assertEquals("Datei nicht überschrieben", "{kein json", f.readText())
        repo.replace(MaintenanceBook(entries = listOf(entry("drive"))))
        assertTrue(repo.state.value.writable)
        assertTrue(repo.update { it.upsert(entry("y")) }.isSuccess)
        assertEquals(2, MaintenanceStore(f).load().getOrThrow().entries.size)
    }

    /** Drive-Sicherung richtet sich nach der Revision: Laden zählt nicht (ein leeres Buch überschriebe sonst Drive). */
    @Test
    fun revisionNurBeiAenderung() {
        val repo = MaintenanceRepository(MaintenanceStore(tmp.root.resolve("r.json")))
        assertEquals(0L, repo.ensureLoaded().revision)
        repo.update { it.upsert(entry("a")) }
        assertEquals(1L, repo.state.value.revision)
        repo.replace(MaintenanceBook())
        assertEquals(2L, repo.state.value.revision)
        val again = MaintenanceRepository(MaintenanceStore(tmp.root.resolve("r.json")))
        assertEquals("frisch geladen: 0", 0L, again.ensureLoaded().revision)
    }

    @Test
    fun demoModusSchreibtKeinenEintrag() {
        assertFalse(FaultScanReport.writesEntry(demoMode = true))
        assertTrue(FaultScanReport.writesEntry(demoMode = false))
    }
}

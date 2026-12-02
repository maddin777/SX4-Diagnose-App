package de.sx4diag

import de.sx4diag.wartung.Condition
import de.sx4diag.wartung.Coolant
import de.sx4diag.wartung.Entry
import de.sx4diag.wartung.EntryKind
import de.sx4diag.wartung.GearOil
import de.sx4diag.wartung.IntervalOverride
import de.sx4diag.wartung.MaintenanceBook
import de.sx4diag.wartung.MaintenanceJson
import de.sx4diag.wartung.MaintenanceStore
import de.sx4diag.wartung.PartDate
import de.sx4diag.wartung.SparkPlugs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MaintenanceStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val full = Entry(
        id = "a1",
        date = PartDate(2026, 9),
        km = 121000,
        kind = EntryKind.WARTUNG,
        title = "Inspektion 120 000",
        text = "Öl 5W-30 ACEA\nLuftfilter, Bremsflüssigkeit\n\"Zitat\"; Semikolon",
        cost = 389.5,
        workshop = "Suzuki Autohaus",
        done = setOf("oel", "luftfilter_wechseln", "bremsfluessigkeit"),
    )
    private val sparse = Entry(id = "a2", date = null, km = null, kind = EntryKind.BEFUND, title = "", text = "nur Text")
    private val dayOnly = Entry(id = "a3", date = PartDate(2015, 9, 27), km = null, kind = EntryKind.UMBAU, title = "t", text = "x", cost = 9.65)
    private val yearOnly = Entry(id = "a4", date = PartDate(2016), km = 32000, kind = EntryKind.REPARATUR, title = "t", text = "Herbst 2016")

    @Test
    fun hinUndZurueckVerlustfrei() {
        val book = MaintenanceBook(
            entries = listOf(full, sparse, dayOnly, yearOnly),
            intervals = mapOf("oel" to IntervalOverride(10000, 12), "hu" to IntervalOverride(null, 12)),
            currentKm = 123500,
            mailTo = "jemand@example.org",
            conditions = setOf(Condition.A, Condition.D),
            sparkPlugs = SparkPlugs.NICKEL,
            coolant = Coolant.STANDARD_GRUEN,
            gearOil = GearOil.ANDERES,
            drumBrakes = false,
            firstRegistration = PartDate(2013, 12, 20),
        )
        assertEquals(book, MaintenanceJson.read(MaintenanceJson.write(book)))
    }

    @Test
    fun vorgabenBeiLeeremBuch() {
        val back = MaintenanceJson.read(MaintenanceJson.write(MaintenanceBook()))
        assertEquals(MaintenanceBook(), back)
        assertNull(back.currentKm)
        assertEquals(PartDate(2013, 12, 19), back.firstRegistration)
        assertEquals(SparkPlugs.IRIDIUM, back.sparkPlugs)
        assertEquals(Coolant.SUPER_BLAU, back.coolant)
        assertTrue(back.conditions.isEmpty())
        // fehlende SX4-Felder (minimale Datei) bekommen ihre Vorgabe
        assertEquals(MaintenanceBook(), MaintenanceJson.read("""{"format":"sx4diag-wartungsbuch"}"""))
    }

    @Test
    fun unbekannteFelderUndWerteWerdenIgnoriert() {
        val json = """
            {"format":"sx4diag-wartungsbuch","version":7,"neuesFeld":{"x":1},
             "bedingungen":["A","G","QUATSCH"],"zuendkerzen":"PLATIN",
             "eintraege":[{"id":"z","km":1000,"art":"GIBTSNICHT","text":"t","zukunft":[1,2]}]}
        """.trimIndent()
        val book = MaintenanceJson.read(json)
        assertEquals(setOf(Condition.A), book.conditions)
        assertEquals(SparkPlugs.IRIDIUM, book.sparkPlugs)
        val e = book.entries.single()
        assertEquals(1000, e.km)
        assertNull(e.date)
        assertEquals(EntryKind.WARTUNG, e.kind)
        assertEquals(emptySet<String>(), e.done)
        assertNull(e.cost)
    }

    @Test
    fun strengesLesenFuerDrive() {
        val ok = MaintenanceJson.write(MaintenanceBook(entries = listOf(full)))
        assertEquals(listOf(full), MaintenanceJson.readStrict(ok).entries)
        // leeres Buch, fremdes JSON, kaputtes JSON, das T4-Wartungsbuch: nie als Ersatz für die App-Daten
        assertThrows(IllegalArgumentException::class.java) { MaintenanceJson.readStrict(MaintenanceJson.write(MaintenanceBook())) }
        assertThrows(IllegalArgumentException::class.java) { MaintenanceJson.readStrict("""{"eintraege":[]}""") }
        assertThrows(IllegalArgumentException::class.java) { MaintenanceJson.readStrict("{kaputt") }
        val t4 = assertThrows(IllegalArgumentException::class.java) {
            MaintenanceJson.readStrict("""{"format":"t4diag-wartungsbuch","eintraege":[{"id":"h1","text":"x"}]}""")
        }
        assertTrue(t4.message!!, t4.message!!.contains("T4"))
    }

    @Test
    fun teildatumLesenUndAnzeigen() {
        assertEquals(PartDate(2026, 9), PartDate.parseIso("2026-09"))
        assertEquals(PartDate(2015, 9, 27), PartDate.parseIso("2015-09-27"))
        assertEquals(PartDate(2016), PartDate.parseIso("2016"))
        assertNull(PartDate.parseIso("2026-13"))
        assertNull(PartDate.parseIso(""))
        assertEquals("09.2026", PartDate(2026, 9).display())
        assertEquals("27.09.2015", PartDate(2015, 9, 27).display())
        assertEquals("2016", PartDate(2016).display())
        assertEquals(PartDate(2015, 9, 27), PartDate.parseDisplay("27.09.2015"))
        assertEquals(PartDate(2026, 9), PartDate.parseDisplay("9.2026"))
        assertEquals(PartDate(2016), PartDate.parseDisplay("2016"))
        assertNull(PartDate.parseDisplay("31.02.2020"))
        assertNull(PartDate.parseDisplay("Herbst"))
    }

    @Test
    fun einfuegenChronologisch() {
        val a = Entry("1", PartDate(2015, 8), 24000, EntryKind.WARTUNG, "", "")
        val b = Entry("2", PartDate(2015, 9, 1), null, EntryKind.BEFUND, "", "")
        val c = Entry("3", PartDate(2020, 3), 75500, EntryKind.WARTUNG, "", "")
        var book = MaintenanceBook(entries = listOf(a, b, c))
        book = book.upsert(Entry("4", PartDate(2019, 6), 66000, EntryKind.WARTUNG, "", ""))
        assertEquals(listOf("1", "2", "4", "3"), book.entries.map { it.id })
        book = book.upsert(Entry("5", PartDate(2026, 11), 121000, EntryKind.WARTUNG, "", ""))
        assertEquals("5", book.entries.last().id)
        // Bearbeiten ersetzt an passender Stelle, Anzahl bleibt
        book = book.upsert(c.copy(km = 15000, date = PartDate(2015, 1)))
        assertEquals(listOf("3", "1", "2", "4", "5"), book.entries.map { it.id })
        assertEquals(listOf("1", "2", "4", "5"), book.remove("3").entries.map { it.id })
    }

    @Test
    fun kmStandNieUnterHistorie() {
        val book = MaintenanceBook(entries = listOf(full, sparse))
        assertEquals(121000, book.effectiveKm)
        assertEquals(122000, book.copy(currentKm = 122000).effectiveKm)
        assertEquals(121000, book.copy(currentKm = 1000).effectiveKm)
        assertNull(MaintenanceBook().effectiveKm)
    }

    // ---------------------------------------------------------------- Datei

    @Test
    fun ersterStartLeeresBuch() {
        val store = MaintenanceStore(File(tmp.root, "wartung/wartungsbuch.json"))
        assertEquals(MaintenanceBook(), store.load().getOrThrow())
    }

    @Test
    fun speichernUndLaden() {
        val store = MaintenanceStore(File(tmp.root, "wartung/wartungsbuch.json"))
        val book = MaintenanceBook(entries = listOf(full), currentKm = 122000, conditions = setOf(Condition.H))
        store.save(book)
        assertEquals(book, store.load().getOrThrow())
        // Überschreiben einer bestehenden Datei, keine Hilfsdatei bleibt liegen
        val newer = book.upsert(yearOnly)
        store.save(newer)
        assertEquals(newer, MaintenanceStore(store.file).load().getOrThrow())
        assertFalse(File(store.file.parentFile, "wartungsbuch.json.tmp").exists())
    }

    @Test
    fun kaputteDateiWirdGemeldetUndNichtAngefasst() {
        val f = File(tmp.root, "wartungsbuch.json").apply { writeText("{abgeschnitten", Charsets.UTF_8) }
        val r = MaintenanceStore(f).load()
        assertTrue(r.isFailure)
        assertEquals("{abgeschnitten", f.readText())
    }
}

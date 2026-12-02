package de.sx4diag

import de.sx4diag.wartung.Action
import de.sx4diag.wartung.Condition
import de.sx4diag.wartung.Coolant
import de.sx4diag.wartung.DueStatus
import de.sx4diag.wartung.Entry
import de.sx4diag.wartung.EntryKind
import de.sx4diag.wartung.GearOil
import de.sx4diag.wartung.Interval
import de.sx4diag.wartung.IntervalOverride
import de.sx4diag.wartung.MaintenanceBook
import de.sx4diag.wartung.MaintenanceItems
import de.sx4diag.wartung.MaintenancePlan
import de.sx4diag.wartung.PartDate
import de.sx4diag.wartung.Source
import de.sx4diag.wartung.SparkPlugs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Wartungsplan nach dem Bordbuch S. 8-3 bis 8-6. Die Rasterzeilen (Spalten 15-90 tausend km) sind
 * wörtlich aus dem Heft abgeschrieben (Fotos vom 02.12.2026); "-" = nichts, "Ü" = prüfen, "A" = auswechseln.
 */
class MaintenancePlanTest {

    private val ez = PartDate(2013, 12, 19)

    private fun entry(id: String, km: Int?, date: PartDate?, vararg done: String) =
        Entry(id, date, km, EntryKind.WARTUNG, id, "", done = done.toSet())

    private fun active(id: String, book: MaintenanceBook) = MaintenancePlan.resolve(MaintenanceItems.byId(id, book)!!, book)!!

    /**
     * Spielt die sechs Spalten des Hefts mit der echten Rechnung nach: Ausgang Neuwagen (alles bei 0 km erledigt),
     * an jeder Spalte wird erledigt, was fällig ist (Wechsel vor Prüfung). Nur km zählen – das Datum bleibt beim
     * Neuwagen, die Monatsintervalle passen im Heft genau zu den km-Spalten (eigener Test unten).
     */
    private fun row(book: MaintenanceBook, pruefen: String?, wechseln: String?): String {
        val all = MaintenanceItems.ids.toTypedArray()
        var b = book.copy(entries = listOf(entry("neu", 0, ez, *all)))
        val today = ez.firstDay()
        fun overdue(id: String?, km: Int): Boolean = id != null &&
            MaintenancePlan.due(active(id, b), b.entries, km, today, ez).status == DueStatus.UEBERFAELLIG
        return (1..6).joinToString("") { k ->
            val km = k * 15000
            when {
                overdue(wechseln, km) -> { b = b.upsert(entry("w$k", km, ez, wechseln!!)); "A" }
                overdue(pruefen, km) -> { b = b.upsert(entry("p$k", km, ez, pruefen!!)); "Ü" }
                else -> "-"
            }
        }
    }

    @Test
    fun rasterWieImBordbuch() {
        val normal = MaintenanceBook()
        val gruenNickel = MaintenanceBook(coolant = Coolant.STANDARD_GRUEN, sparkPlugs = SparkPlugs.NICKEL)
        // (Buch, Prüfen-ID, Wechseln-ID, Zeile im Heft)
        val rows = listOf(
            Triple(normal, "riemen_pruefen" to "riemen_wechseln", "--Ü--A"), // 1-1
            Triple(normal, "ventilspiel" to null, "-Ü-Ü-Ü"), // 1-3
            Triple(normal, null to "oel", "AAAAAA"), // 1-4
            Triple(gruenNickel, null to "kuehlmittel", "--A--A"), // 1-5 Standard (grün)
            Triple(normal, "abgasanlage" to null, "-Ü-Ü-Ü"), // 1-6
            Triple(gruenNickel, null to "zuendkerzen", "--A--A"), // 2-1 Nickel
            Triple(normal, "luftfilter_pruefen" to "luftfilter_wechseln", "ÜÜAÜÜA"), // 3-1
            Triple(normal, "kraftstoffleitungen" to null, "-Ü-Ü-Ü"), // 3-2
            Triple(normal, "kraftstofftank" to null, "--Ü--Ü"), // 3-4
            Triple(normal, "kurbelgehaeuse" to null, "-----Ü"), // 4-1
            Triple(normal, "verdunstung" to null, "-----Ü"), // 4-2
            Triple(normal, "bremsen_scheiben" to null, "ÜÜÜÜÜÜ"), // 5-1
            Triple(normal, "bremsen_trommeln" to null, "-Ü-Ü-Ü"), // 5-1 Trommeln
            Triple(normal, "bremsleitungen" to null, "-Ü-Ü-Ü"), // 5-2
            Triple(normal, null to "bremsfluessigkeit", "-A-A-A"), // 5-3
            Triple(normal, "kupplung" to null, "-Ü-Ü-Ü"), // 6-1
            Triple(normal, "reifen" to null, "ÜÜÜÜÜÜ"), // 6-2
            Triple(normal, "manschetten" to null, "--Ü--Ü"), // 6-3
            Triple(normal, "aufhaengung" to null, "-Ü-Ü-Ü"), // 6-4
            Triple(normal, "lenkung" to null, "-Ü-Ü-Ü"), // 6-5
            // 6-6 Original: Heft "Ü*1 - Ü - - Ü" (Ü*1 = einmalige Erstprüfung beim Neuwagen, siehe unten)
            Triple(normal, "getriebeoel_pruefen" to "getriebeoel_wechseln", "Ü-Ü--Ü"),
            // 6-6 nicht original: Heft "Ü - A - - A" (das Ü ist die einmalige Prüfung nach 15 000 km)
            Triple(MaintenanceBook(gearOil = GearOil.ANDERES), null to "getriebeoel_wechseln", "Ü-A--A"),
            Triple(normal, "verriegelungen" to null, "-Ü-Ü-Ü"), // 6-10
            Triple(normal, "klimafilter_pruefen" to "klimafilter_wechseln", "-ÜA-ÜA"), // 6-11
        )
        // Spalte 15 000 km dieser Zeilen ist eine einmalige Neuwagen-Prüfung (MaintenanceItems.newCarChecks)
        val oneTimeFirstColumn = setOf("getriebeoel_pruefen", "getriebeoel_wechseln")
        for ((book, ids, heft) in rows) {
            val id = ids.first ?: ids.second!!
            val expected = if (id in oneTimeFirstColumn) {
                assertEquals("$id: einmalige Prüfung im Heft", 'Ü', heft[0])
                assertTrue(id, MaintenanceItems.newCarChecksFor(book).any { it.name == "Schaltgetriebeöl" && it.after == Interval(15000, 12) })
                "-" + heft.substring(1)
            } else heft
            assertEquals(id, expected, row(book, ids.first, ids.second))
        }
        // 5-4 Handbremse: Heft "Ü - - - - -" – nur die einmalige Neuwagen-Prüfung
        val hb = MaintenanceItems.newCarChecksFor(MaintenanceBook()).single { it.name == "Handbremse" }
        assertEquals(Action.PRUEFEN, hb.action)
        assertEquals(Interval(15000, 12), hb.after)
        assertEquals("8-4", hb.page)
    }

    @Test
    fun neuwagenPruefungenAlsErledigterHinweis() {
        val t = MaintenanceItems.newCarText(MaintenanceBook())
        assertEquals(
            "Einmalig beim Neuwagen nach 15.000 km oder 1 Jahr (Bordbuch S. 8-4): Handbremse prüfen, Schaltgetriebeöl prüfen" +
                " – liegt lange zurück, gilt als erledigt.",
            t,
        )
        // Auch in Mail und Drive-Datei
        val today = LocalDate.of(2026, 12, 2)
        assertTrue(de.sx4diag.wartung.MaintenanceExport.mailText(MaintenanceBook(), today).contains(t))
        assertTrue(de.sx4diag.wartung.MaintenanceExport.driveMarkdown(MaintenanceBook(), today).contains(t))
        // Sie erscheinen nicht als fällige Punkte
        assertFalse(MaintenancePlan.activeItems(MaintenanceBook()).any { it.item.name == "Handbremse" })
    }

    @Test
    fun nurJahresangabeRechnetAbDemErstenJanuar() {
        val book = MaintenanceBook(entries = listOf(entry("b", null, PartDate(2016), "bremsfluessigkeit")))
        val d = MaintenancePlan.due(active("bremsfluessigkeit", book), book.entries, null, LocalDate.of(2017, 6, 1), ez)
        assertEquals(LocalDate.of(2018, 1, 1), d.dueDate) // 01.01.2016 + 24 Monate
        assertNull(d.dueKm) // Eintrag ohne km
        assertEquals(DueStatus.OK, d.status)
        assertEquals(DueStatus.UEBERFAELLIG,
            MaintenancePlan.due(active("bremsfluessigkeit", book), book.entries, null, LocalDate.of(2018, 1, 2), ez).status)
    }

    @Test
    fun bedingungOhneAenderungWirdNichtGenannt() {
        // Klimafilter steht im Heft unter C/D, das Intervall bleibt aber 45 000 / 36
        val a = active("klimafilter_wechseln", MaintenanceBook(conditions = setOf(Condition.C)))
        assertEquals(Interval(45000, 36), a.interval)
        assertTrue(a.extremeBy.isEmpty())
        assertFalse(de.sx4diag.wartung.intervalDescription(a).contains("Bedingung"))
    }

    @Test
    fun monateLaufenMitDenKmSpalten() {
        // Im Raster gehören zu 15 000 km immer 12 Monate. Ausnahmen stehen im Heft als eigener Text.
        val exceptions = setOf("kuehlmittel") // blau: 75 000 km / 48 Monate, erstmals 150 000 / 96
        for (book in listOf(
            MaintenanceBook(),
            MaintenanceBook(coolant = Coolant.STANDARD_GRUEN, sparkPlugs = SparkPlugs.NICKEL, gearOil = GearOil.ANDERES),
        )) {
            for (a in MaintenancePlan.activeItems(book)) {
                val i = a.interval
                if (i.km == null || i.months == null || a.item.id in exceptions) continue
                assertEquals(a.item.title, i.km / 15000 * 12, i.months)
            }
        }
        val blau = active("kuehlmittel", MaintenanceBook())
        assertEquals(Interval(75000, 48), blau.interval)
        assertEquals(Interval(150000, 96), blau.first)
    }

    @Test
    fun allePunkteDesHeftsVorhanden() {
        val ids = MaintenancePlan.activeItems(MaintenanceBook()).map { it.item.id }
        assertEquals(
            listOf(
                "riemen_pruefen", "riemen_wechseln", "ventilspiel", "oel", "kuehlmittel", "abgasanlage", "zuendkerzen",
                "luftfilter_pruefen", "luftfilter_wechseln", "kraftstoffleitungen", "kraftstofftank", "kurbelgehaeuse",
                "verdunstung", "bremsen_scheiben", "bremsen_trommeln", "bremsleitungen", "bremsfluessigkeit", "kupplung",
                "reifen", "manschetten", "aufhaengung", "lenkung", "getriebeoel_pruefen", "getriebeoel_wechseln",
                "verriegelungen", "klimafilter_pruefen", "klimafilter_wechseln", "hu",
            ),
            ids,
        )
        // Jede ID gibt es für ein Buch genau einmal; jeder Punkt aus dem Heft nennt seine Seite
        assertEquals(ids.size, ids.toSet().size)
        MaintenancePlan.activeItems(MaintenanceBook()).filter { it.item.source == Source.BORDBUCH }
            .forEach { assertTrue(it.item.id, it.item.page in setOf("8-3", "8-4", "8-6")) }
        // Iridium als Vorgabe: 105 000 km / 84 Monate
        assertEquals(Interval(105000, 84), active("zuendkerzen", MaintenanceBook()).interval)
    }

    @Test
    fun kmOderMonateWasZuerstKommt() {
        val book = MaintenanceBook(entries = listOf(entry("o", 100000, PartDate(2025, 6), "oel")))
        val a = active("oel", book)
        fun status(km: Int, today: LocalDate) = MaintenancePlan.due(a, book.entries, km, today, ez)
        // Zeit erreicht (06.2025 + 12 = 01.06.2026), km noch lange nicht
        val byTime = status(104000, LocalDate.of(2026, 7, 1))
        assertEquals(115000, byTime.dueKm)
        assertEquals(LocalDate.of(2026, 6, 1), byTime.dueDate)
        assertEquals(DueStatus.UEBERFAELLIG, byTime.status)
        assertEquals("bei 115.000 km oder 06.2026", byTime.dueText())
        // 1 000 km vor Fälligkeit -> bald
        assertEquals(DueStatus.BALD, status(114000, LocalDate.of(2026, 1, 1)).status)
        // km überschritten, Zeit nicht
        assertEquals(DueStatus.UEBERFAELLIG, status(115500, LocalDate.of(2026, 1, 1)).status)
        // weit weg
        assertEquals(DueStatus.OK, status(101000, LocalDate.of(2025, 8, 1)).status)
    }

    @Test
    fun kuehlmittelErstesMalUndDanach() {
        val none = MaintenanceBook()
        val d0 = MaintenancePlan.due(active("kuehlmittel", none), none.entries, 120000, LocalDate.of(2026, 12, 2), ez)
        assertNull(d0.last)
        assertEquals(DueStatus.UNBEKANNT, d0.status) // nie eingetragen
        assertEquals(150000, d0.dueKm) // ab Erstzulassung: 150 000 km
        assertEquals(LocalDate.of(2021, 12, 19), d0.dueDate) // 19.12.2013 + 96 Monate
        val book = MaintenanceBook(entries = listOf(entry("k", 160000, PartDate(2022, 5), "kuehlmittel")))
        val d1 = MaintenancePlan.due(active("kuehlmittel", book), book.entries, 200000, LocalDate.of(2025, 1, 1), ez)
        assertEquals(235000, d1.dueKm) // danach 75 000
        assertEquals(LocalDate.of(2026, 5, 1), d1.dueDate) // 05.2022 + 48
        assertEquals(DueStatus.OK, d1.status)
    }

    @Test
    fun wechselZaehltAlsPruefung() {
        val book = MaintenanceBook(entries = listOf(
            entry("p", 30000, PartDate(2016, 1), "luftfilter_pruefen"),
            entry("w", 45000, PartDate(2017, 1), "luftfilter_wechseln"),
        ))
        val d = MaintenancePlan.due(active("luftfilter_pruefen", book), book.entries, 50000, LocalDate.of(2017, 6, 1), ez)
        assertEquals("w", d.last?.id)
        assertEquals(60000, d.dueKm)
        // umgekehrt nicht: eine Prüfung ist kein Wechsel
        val w = MaintenancePlan.due(active("luftfilter_wechseln", book), book.entries, 50000, LocalDate.of(2017, 6, 1), ez)
        assertEquals(90000, w.dueKm)
    }

    @Test
    fun extremeFahrbedingungenNurMitPassendemCode() {
        // A Kurzstrecke: Öl 7 500 km / 6 Monate
        val a = active("oel", MaintenanceBook(conditions = setOf(Condition.A)))
        assertEquals(Interval(7500, 6), a.interval)
        assertEquals(setOf(Condition.A), a.extremeBy)
        // B schlechte Straßen betrifft das Öl nicht
        assertEquals(Interval(15000, 12), active("oel", MaintenanceBook(conditions = setOf(Condition.B))).interval)
        // Radlager gibt es nur bei B, C, D oder H
        assertFalse(MaintenancePlan.activeItems(MaintenanceBook()).any { it.item.id == "radlager" })
        assertFalse(MaintenancePlan.activeItems(MaintenanceBook(conditions = setOf(Condition.A))).any { it.item.id == "radlager" })
        assertEquals(Interval(15000, 12), active("radlager", MaintenanceBook(conditions = setOf(Condition.H))).interval)
        // C Staub: Luftfilter alle 2 500 km prüfen (ohne Monate), alle 30 000 km / 24 Monate wechseln
        val staub = MaintenanceBook(conditions = setOf(Condition.C))
        assertEquals(Interval(2500, null), active("luftfilter_pruefen", staub).interval)
        assertEquals(Interval(30000, 24), active("luftfilter_wechseln", staub).interval)
        // Zündkerzen bei Kurzstrecke: Iridium 30 000 / 24, Nickel 10 000 / 8
        assertEquals(Interval(30000, 24), active("zuendkerzen", MaintenanceBook(conditions = setOf(Condition.E))).interval)
        assertEquals(Interval(10000, 8),
            active("zuendkerzen", MaintenanceBook(conditions = setOf(Condition.F), sparkPlugs = SparkPlugs.NICKEL)).interval)
        // Getriebeöl nicht original bei Anhänger: erstmals 15 000 / 12, dann 30 000 / 24
        val anh = active("getriebeoel_wechseln", MaintenanceBook(conditions = setOf(Condition.H), gearOil = GearOil.ANDERES))
        assertEquals(Interval(15000, 12), anh.first)
        assertEquals(Interval(30000, 24), anh.interval)
        // Original-Getriebeöl bei schlechten Straßen: prüfen 15 000 / 12, wechseln 75 000 / 60
        val b = MaintenanceBook(conditions = setOf(Condition.B))
        assertEquals(Interval(15000, 12), active("getriebeoel_pruefen", b).interval)
        assertEquals(Interval(75000, 60), active("getriebeoel_wechseln", b).interval)
        // Antriebsriemen bei Kälte/Salz: prüfen 15 000 / 12, wechseln 45 000 / 36
        val d = MaintenanceBook(conditions = setOf(Condition.D))
        assertEquals(Interval(15000, 12), active("riemen_pruefen", d).interval)
        assertEquals(Interval(45000, 36), active("riemen_wechseln", d).interval)
        // Manschetten bei E
        assertEquals(Interval(15000, 12), active("manschetten", MaintenanceBook(conditions = setOf(Condition.E))).interval)
    }

    @Test
    fun hauptuntersuchungErstmalsNach36Monaten() {
        val none = MaintenanceBook()
        val d0 = MaintenancePlan.due(active("hu", none), none.entries, 120000, LocalDate.of(2026, 12, 2), ez)
        assertEquals(LocalDate.of(2016, 12, 19), d0.dueDate)
        assertNull(d0.dueKm)
        assertEquals(Source.GESETZ, d0.active.source)
        val book = MaintenanceBook(entries = listOf(entry("tuev", 118000, PartDate(2025, 3), "hu")))
        val d1 = MaintenancePlan.due(active("hu", book), book.entries, 120000, LocalDate.of(2026, 12, 2), ez)
        assertEquals(LocalDate.of(2027, 3, 1), d1.dueDate)
        assertEquals(DueStatus.OK, d1.status)
        assertEquals(DueStatus.BALD, MaintenancePlan.due(active("hu", book), book.entries, 120000, LocalDate.of(2027, 2, 1), ez).status)
    }

    @Test
    fun ausfuehrungUndEigeneIntervalle() {
        assertFalse(MaintenancePlan.activeItems(MaintenanceBook(drumBrakes = false)).any { it.item.id == "bremsen_trommeln" })
        assertEquals(Action.WECHSELN, active("kuehlmittel", MaintenanceBook(coolant = Coolant.STANDARD_GRUEN)).item.action)
        assertEquals(Interval(45000, 36), active("kuehlmittel", MaintenanceBook(coolant = Coolant.STANDARD_GRUEN)).interval)
        assertFalse(MaintenancePlan.activeItems(MaintenanceBook(gearOil = GearOil.ANDERES)).any { it.item.id == "getriebeoel_pruefen" })
        // Eigene Angabe überschreibt und ist als solche gekennzeichnet
        val own = MaintenanceBook(intervals = mapOf("oel" to IntervalOverride(10000, 12)))
        val o = active("oel", own)
        assertEquals(Interval(10000, 12), o.interval)
        assertTrue(o.custom)
        assertEquals(Source.EIGENE, o.source)
        // gleicher Wert wie im Heft ist keine eigene Angabe
        assertFalse(active("oel", MaintenanceBook(intervals = mapOf("oel" to IntervalOverride(15000, 12)))).custom)
    }

    @Test
    fun ohneEintraegeAllesUnbekanntUndSortiert() {
        val plan = MaintenancePlan.compute(MaintenanceBook(currentKm = 120000), LocalDate.of(2026, 12, 2))
        assertTrue(plan.all { it.status == DueStatus.UNBEKANNT })
        val book = MaintenanceBook(currentKm = 120000, entries = listOf(entry("o", 110000, PartDate(2025, 1), "oel")))
        val p2 = MaintenancePlan.compute(book, LocalDate.of(2026, 12, 2))
        assertEquals("oel", p2.first().item.id) // überfällig (Zeit) vor "noch nie eingetragen"
        assertEquals(DueStatus.UEBERFAELLIG, p2.first().status)
    }
}

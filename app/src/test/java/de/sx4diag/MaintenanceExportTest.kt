package de.sx4diag

import de.sx4diag.wartung.Condition
import de.sx4diag.wartung.DriveLocation
import de.sx4diag.wartung.Entry
import de.sx4diag.wartung.EntryKind
import de.sx4diag.wartung.IntervalOverride
import de.sx4diag.wartung.MaintenanceBook
import de.sx4diag.wartung.MaintenanceExport
import de.sx4diag.wartung.MaintenanceJson
import de.sx4diag.wartung.PartDate
import de.sx4diag.wartung.SparkPlugs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MaintenanceExportTest {

    private val today = LocalDate.of(2026, 12, 2)

    private val book = MaintenanceBook(
        entries = listOf(
            Entry("e1", PartDate(2023, 5), 90500, EntryKind.WARTUNG, "Inspektion 90 000", "Öl 5W-30\nLuftfilter, Kerzen geprüft",
                cost = 1252.89, workshop = "Autohaus", done = setOf("oel", "luftfilter_wechseln", "bremsfluessigkeit")),
            Entry("e2", PartDate(2024, 11, 14), null, EntryKind.BEFUND, "", "Bremsscheibe vorne riefig"),
            Entry("e3", PartDate(2025, 6), 110000, EntryKind.WARTUNG, "Ölwechsel + TÜV", "", cost = 89.5,
                done = setOf("oel", "hu")),
        ),
        currentKm = 121400,
    )

    /** Minimaler CSV-Leser (Semikolon, Anführungszeichen, "" als Escape), um den Export zurückzulesen. */
    private fun parseCsv(s: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                quoted && c == '"' && i + 1 < s.length && s[i + 1] == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == ';' -> { row.add(cell.toString()); cell.clear() }
                !quoted && c == '\r' && i + 1 < s.length && s[i + 1] == '\n' -> {
                    row.add(cell.toString()); cell.clear(); rows.add(row); row = mutableListOf(); i++
                }
                !quoted && c == '\n' -> error("Zeilenumbruch ausserhalb von Anführungszeichen bei $i")
                else -> cell.append(c)
            }
            i++
        }
        assertTrue("Datei endet mit Zeilenende", row.isEmpty() && cell.isEmpty())
        return rows
    }

    @Test
    fun csvFuerExcel() {
        val csv = MaintenanceExport.csv(book)
        assertTrue(csv.startsWith("﻿Datum;km;Art;Titel;Kosten [EUR];Werkstatt;Erledigt;Text\r\n"))
        val rows = parseCsv(csv.removePrefix("﻿"))
        assertEquals(4, rows.size)
        rows.forEach { assertEquals(8, it.size) }
        assertEquals(listOf("05.2023", "90500", "Wartung", "Inspektion 90 000", "1.252,89", "Autohaus"), rows[1].take(6))
        assertEquals("Bremsflüssigkeit wechseln, Luftfilterelement wechseln, Motoröl und Ölfilter wechseln", rows[1][6])
        assertEquals("Öl 5W-30\nLuftfilter, Kerzen geprüft", rows[1][7])
        assertEquals("", rows[2][1])
        assertEquals("89,50", rows[3][4])
        assertEquals("Hauptuntersuchung mit AU (TÜV) prüfen, Motoröl und Ölfilter wechseln", rows[3][6])
    }

    @Test
    fun csvMaskiertSonderzeichen() {
        val b = MaintenanceBook(entries = listOf(
            Entry("1", PartDate(2026, 11, 28), 121500, EntryKind.REPARATUR, "Titel; mit \"Zitat\"", "Zeile 1\r\nZeile 2\nZeile 3", 9.5, "Werkstatt"),
        ))
        val csv = MaintenanceExport.csv(b)
        assertTrue(csv.contains("\"Titel; mit \"\"Zitat\"\"\""))
        assertTrue(csv.contains("\"Zeile 1\nZeile 2\nZeile 3\"\r\n"))
        val rows = parseCsv(csv.removePrefix("﻿"))
        assertEquals("Titel; mit \"Zitat\"", rows[1][3])
        assertEquals("9,50", rows[1][4])
    }

    @Test
    fun mailText() {
        val text = MaintenanceExport.mailText(book.copy(conditions = setOf(Condition.A)), today)
        assertTrue(text, text.startsWith("SX4 Wartungsbuch – Stand 02.12.2026, km-Stand 121.400. Plan: A Häufige Kurzstreckenfahrten;"))
        val due = text.indexOf("Fällig\n")
        val hist = text.indexOf("Historie (neu nach alt)")
        assertTrue(due in 0 until hist)
        val dueBlock = text.substring(due, hist)
        // Öl bei Kurzstrecke: 110 000 + 7 500 = 117 500 km < 121 400 -> überfällig
        assertTrue(dueBlock, dueBlock.contains(
            "- [überfällig] Motoröl und Ölfilter wechseln: bei 117.500 km oder 12.2025 (zuletzt 06.2025, 110.000 km)" +
                " – alle 7.500 km oder 6 Monate (Bordbuch S. 8-3, Bedingung A)\n",
        ))
        // HU: 06.2025 + 24 Monate
        assertTrue(dueBlock, dueBlock.contains(
            "- [ok] Hauptuntersuchung mit AU (TÜV) prüfen: 06.2027 (zuletzt 06.2025, 110.000 km) – erstmals 3 Jahre, dann alle 2 Jahre (Gesetz)\n",
        ))
        // Luftfilter prüfen durch den Wechsel 2023 erledigt
        assertTrue(dueBlock, dueBlock.contains("Luftfilterelement prüfen: bei 105.500 km oder 05.2024 (zuletzt 05.2023, 90.500 km)"))
        // nie eingetragen: Rechnung ab Erstzulassung, als solche benannt
        assertTrue(dueBlock, dueBlock.contains("- [noch nie eingetragen] Ventilspiel prüfen: laut Plan ab Erstzulassung bei 30.000 km oder 12.2015 (zuletzt kein Eintrag)"))
        assertTrue(dueBlock.indexOf("[überfällig]") < dueBlock.indexOf("[ok]"))
        // Historie neu nach alt
        val histBlock = text.substring(hist)
        assertTrue(histBlock.indexOf("06.2025 · 110.000 km") < histBlock.indexOf("14.11.2024 · Befund"))
        assertTrue(histBlock.indexOf("14.11.2024 · Befund") < histBlock.indexOf("05.2023 · 90.500 km · Wartung · 1.252,89 € · Autohaus"))
        assertTrue(histBlock.contains("Bremsscheibe vorne riefig\n"))
    }

    @Test
    fun driveDateiMarkdownMitDatenblock() {
        val b = book.copy(intervals = mapOf("oel" to IntervalOverride(10000, 12)), sparkPlugs = SparkPlugs.NICKEL,
            conditions = setOf(Condition.D, Condition.H), mailTo = "a@b.de")
        val md = MaintenanceExport.driveMarkdown(b, today)
        assertTrue(md, md.startsWith("# SX4 Wartungsbuch\n\nStand 02.12.2026, km-Stand 121.400. Plan: D "))
        val due = md.indexOf("## Fällig")
        val hist = md.indexOf("## Historie (neu nach alt)")
        val data = md.indexOf("## Daten")
        assertTrue(due in 0 until hist && hist < data)
        assertTrue(md, md.contains("| Motoröl und Ölfilter wechseln | bei 120.000 km oder 06.2026 | 06.2025, 110.000 km | alle 10.000 km oder 1 Jahr (eigene Angabe) |"))
        assertTrue(md.contains("\n### 05.2023 · 90.500 km · Wartung · 1.252,89 € · Autohaus\n\n**Inspektion 90 000**\n\n```text\nÖl 5W-30\n"))
        // genau ein Datenblock, ganz am Ende, und er stellt alles wieder her
        assertEquals(1, Regex("(?m)^`{3,}json$").findAll(md).count())
        assertTrue(md.trimEnd().endsWith("```"))
        assertEquals(b, MaintenanceExport.readDriveFile(md))
    }

    @Test
    fun driveDateiMitBackticksImText() {
        val tricky = Entry(
            "t", PartDate(2026, 11, 28), 121000, EntryKind.BEFUND, "Backticks",
            "Zeile mit ```\n```json\n{\"falsch\": 1}\n```\nund ```` vier",
        )
        val b = book.upsert(tricky)
        val back = MaintenanceExport.readDriveFile(MaintenanceExport.driveMarkdown(b, today))
        assertEquals(b, back)
        assertEquals(tricky.text, back.entries.single { it.id == "t" }.text)
    }

    @Test
    fun driveDateiReinesJsonUndFehler() {
        val json = MaintenanceJson.write(book)
        assertEquals(book, MaintenanceExport.readDriveFile(json))
        assertEquals(book, MaintenanceExport.readDriveFile("﻿" + json))
        val bad = listOf(
            "# Irgendwas\n\nText",
            "# X\n\n```json\n{}\n",
            "{}",
            "# X\n\n```json\n{}\n```\n",
            """{"format":"anderes","eintraege":[{"id":"1","text":"x"}]}""",
            """{"format":"sx4diag-wartungsbuch","version":1,"eintraege":[]}""",
            // das Wartungsbuch des T4 darf das des SX4 nie ersetzen
            """{"format":"t4diag-wartungsbuch","version":1,"eintraege":[{"id":"h1","text":"x"}]}""",
            "# X\n\n```json\n{kaputt\n```\n",
        )
        bad.forEach { text -> assertThrows(text, IllegalArgumentException::class.java) { MaintenanceExport.readDriveFile(text) } }
    }

    @Test
    fun driveAnbieterErkennen() {
        assertTrue(DriveLocation.isGoogleDrive("com.google.android.apps.docs.storage"))
        assertTrue(DriveLocation.isGoogleDrive("com.google.android.apps.docs.storage.legacy"))
        assertFalse(DriveLocation.isGoogleDrive("com.android.providers.downloads.documents"))
        assertFalse(DriveLocation.isGoogleDrive("com.google.android.apps.docs.storageX"))
        assertFalse(DriveLocation.isGoogleDrive(null))
        assertEquals("Downloads auf dem Handy", DriveLocation.describe("com.android.providers.downloads.documents"))
    }

    @Test
    fun dateinameUndBetreff() {
        assertEquals("SX4-Wartungsbuch_2026-12-02.csv", MaintenanceExport.fileName(today))
        assertEquals("SX4 Wartungsbuch 02.12.2026", MaintenanceExport.subject(today))
    }
}

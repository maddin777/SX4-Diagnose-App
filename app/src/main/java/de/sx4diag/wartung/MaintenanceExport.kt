package de.sx4diag.wartung

import java.time.LocalDate

/**
 * Export des Wartungsbuchs (aus der T4-App übernommen): CSV für deutsches Excel, Klartext für den
 * Mail-Text und die Drive-Datei (lesbares Markdown + JSON-Datenblock).
 */
object MaintenanceExport {
    const val SEP = ";"

    /** Byte-Order-Mark: ohne ihn zeigt Excel Umlaute und € falsch an. */
    const val BOM = "\uFEFF"

    /** Zeilenende zwischen Datensätzen; Zeilenumbrüche im Text bleiben "\n" innerhalb von Anführungszeichen. */
    const val ROW_END = "\r\n"

    val HEADER = listOf("Datum", "km", "Art", "Titel", "Kosten [EUR]", "Werkstatt", "Erledigt", "Text")

    /** CSV, eine Zeile je Eintrag, chronologisch (ältester zuerst, wie im Wartungsbuch). */
    fun csv(book: MaintenanceBook): String = buildString {
        append(BOM)
        append(HEADER.joinToString(SEP) { escape(it) }).append(ROW_END)
        book.entries.forEach { e ->
            append(
                listOf(
                    e.date?.display() ?: "",
                    e.km?.toString() ?: "",
                    e.kind.label,
                    e.title,
                    e.cost?.let { formatMoney(it) } ?: "",
                    e.workshop,
                    doneNames(e, book),
                    e.text,
                ).joinToString(SEP) { escape(it) },
            ).append(ROW_END)
        }
    }

    private fun header(book: MaintenanceBook, today: LocalDate): String = buildString {
        append("Stand ").append(PartDate.of(today).display())
        book.effectiveKm?.let { append(", km-Stand ").append(formatKm(it)) }
        append(". Plan: ")
        append(book.conditions.sortedBy { it.ordinal }.joinToString(", ") { "${it.code} ${it.label}" }.ifEmpty { "Normalplan" })
        append("; ${book.sparkPlugs.label}, ${book.coolant.label}, ${book.gearOil.label}")
    }

    /** Klartext für die Mail: Fälligkeiten, dann Historie neu nach alt. */
    fun mailText(book: MaintenanceBook, today: LocalDate): String = buildString {
        append("SX4 Wartungsbuch – ").append(header(book, today)).append("\n\n")
        append("Fällig\n")
        append("======\n")
        MaintenancePlan.compute(book, today).forEach { d ->
            append("- [").append(d.status.label).append("] ").append(d.item.title).append(": ")
            append(if (d.last == null) "laut Plan ab Erstzulassung " else "").append(d.dueText())
            append(" (zuletzt ").append(lastText(d)).append(")")
            append(" – ").append(intervalDescription(d.active)).append('\n')
        }
        MaintenanceItems.newCarText(book).takeIf { it.isNotEmpty() }?.let { append(it).append('\n') }
        append("\nHistorie (neu nach alt)\n")
        append("=======================\n")
        book.entries.asReversed().forEach { e ->
            append('\n').append(entryLine(e)).append('\n')
            if (e.title.isNotBlank()) append(e.title).append('\n')
            if (e.text.isNotBlank()) append(e.text).append('\n')
            if (e.done.isNotEmpty()) append("Erledigt: ").append(doneNames(e, book)).append('\n')
        }
    }

    private fun entryLine(e: Entry) = listOfNotNull(
        e.date?.display(),
        e.km?.let { "${formatKm(it)} km" },
        e.kind.label,
        e.cost?.let { "${formatMoney(it)} €" },
        e.workshop.ifBlank { null },
    ).joinToString(" · ")

    /**
     * Inhalt der Drive-Datei: lesbares Markdown (Fälligkeiten, Historie) und am Ende genau ein
     * JSON-Block mit dem ganzen Wartungsbuch, aus dem "Aus Datei laden" wieder liest.
     */
    fun driveMarkdown(book: MaintenanceBook, today: LocalDate): String = buildString {
        append("# SX4 Wartungsbuch\n\n")
        append(header(book, today))
        append(".\n\nGeschrieben von der App SX4 Diagnose bei jeder Änderung – hier nicht von Hand bearbeiten.\n\n")

        append("## Fällig\n\n")
        append("| Status | Wartung | fällig | zuletzt | Intervall |\n")
        append("|---|---|---|---|---|\n")
        MaintenancePlan.compute(book, today).forEach { d ->
            val due = (if (d.last == null) "laut Plan ab Erstzulassung " else "") + d.dueText()
            append("| ")
                .append(listOf(d.status.label, d.item.title, due, lastText(d), intervalDescription(d.active)).joinToString(" | ") { cell(it) })
                .append(" |\n")
        }
        MaintenanceItems.newCarText(book).takeIf { it.isNotEmpty() }?.let { append('\n').append(it).append('\n') }

        append("\n## Historie (neu nach alt)\n")
        book.entries.asReversed().forEach { e ->
            append("\n### ").append(entryLine(e)).append("\n\n")
            if (e.title.isNotBlank()) append("**").append(e.title.trim()).append("**\n\n")
            if (e.text.isNotBlank()) {
                val fence = fenceFor(e.text)
                append(fence).append("text\n").append(e.text).append('\n').append(fence).append('\n')
            }
            if (e.done.isNotEmpty()) append("\nErledigt: ").append(doneNames(e, book)).append('\n')
        }

        val json = MaintenanceJson.write(book)
        val fence = fenceFor(json)
        append("\n## Daten\n\n")
        append("Aus diesem Block liest die App beim „Aus Datei laden“.\n\n")
        append(fence).append("json\n").append(json).append('\n').append(fence).append('\n')
    }

    /**
     * Liest die Drive-Datei: Markdown mit JSON-Block oder reines JSON.
     * Ohne Datenblock: Fehler, damit nie ein leeres Wartungsbuch die Daten der App ersetzt.
     */
    fun readDriveFile(text: String): MaintenanceBook {
        val t = text.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        if (t.startsWith("{")) return MaintenanceJson.readStrict(t)
        val lines = t.lines()
        val open = lines.indexOfLast { DATA_FENCE.matches(it.trimEnd()) }
        require(open >= 0) { "Keine Daten in der Datei gefunden" }
        val fence = lines[open].trimEnd().removeSuffix("json")
        val close = (open + 1 until lines.size).firstOrNull { lines[it].trimEnd() == fence }
        require(close != null) { "Datenblock nicht abgeschlossen" }
        return MaintenanceJson.readStrict(lines.subList(open + 1, close).joinToString("\n"))
    }

    private val DATA_FENCE = Regex("`{3,}json")

    /** Zaun aus Backticks, länger als jede Backtick-Folge im Inhalt (mind. 3). */
    private fun fenceFor(content: String): String {
        val longest = Regex("`+").findAll(content).maxOfOrNull { it.value.length } ?: 0
        return "`".repeat(maxOf(3, longest + 1))
    }

    private fun cell(s: String) = s.replace("|", "\\|").replace('\n', ' ')

    fun fileName(today: LocalDate) = "SX4-Wartungsbuch_%04d-%02d-%02d.csv".format(today.year, today.monthValue, today.dayOfMonth)

    fun subject(today: LocalDate) = "SX4 Wartungsbuch " + PartDate.of(today).display()

    /** Namen der erledigten Punkte; Punkte, die für diesen Wagen gerade nicht gelten, mit dem Namen aus dem ganzen Katalog. */
    private fun doneNames(e: Entry, book: MaintenanceBook): String {
        val titles = MaintenanceItems.all.associate { it.id to it.title } +
            MaintenanceItems.forBook(book).associate { it.id to it.title }
        return e.done.map { titles[it] ?: it }.sorted().joinToString(", ")
    }

    fun escape(s: String): String {
        val t = s.replace("\r\n", "\n").replace('\r', '\n')
        return if (t.contains(SEP) || t.contains('"') || t.contains('\n')) "\"" + t.replace("\"", "\"\"") + "\"" else t
    }
}

package de.sx4diag.wartung

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Ein Wartungspunkt, wie er für diesen Wagen gerade gilt (Fahrbedingungen und eigene Angaben eingerechnet). */
data class ActiveItem(
    val item: MaintenanceItem,
    val interval: Interval,
    /** Erstes Mal ab Erstzulassung; null = wie [interval]. */
    val first: Interval?,
    /** Bedingungen, wegen derer das kürzere Intervall gilt; leer = Normalplan. */
    val extremeBy: Set<Condition>,
    /** Vom Nutzer geändertes Intervall. */
    val custom: Boolean,
) {
    val source: Source get() = if (custom) Source.EIGENE else item.source
}

/** Dringlichkeit, in dieser Reihenfolge sortiert. */
enum class DueStatus(val label: String) {
    UEBERFAELLIG("überfällig"),
    UNBEKANNT("noch nie eingetragen"),
    BALD("bald fällig"),
    OK("ok"),
}

/** Fälligkeit eines Wartungspunkts. */
data class DueItem(
    val active: ActiveItem,
    /** Letzter Eintrag, der den Punkt erledigt hat; null = keiner, Rechnung ab Erstzulassung (km 0). */
    val last: Entry?,
    val dueKm: Int?,
    val dueDate: LocalDate?,
    /** Rest bis zur Fälligkeit; negativ = überschritten. */
    val kmLeft: Int?,
    val daysLeft: Long?,
    val status: DueStatus,
) {
    val item: MaintenanceItem get() = active.item

    /** "bei 75.000 km oder 12.2026" */
    fun dueText(): String = listOfNotNull(
        dueKm?.let { "bei ${formatKm(it)} km" },
        dueDate?.let { "%02d.%04d".format(it.monthValue, it.year) },
    ).joinToString(" oder ").ifEmpty { "jetzt" }
}

fun formatKm(km: Int): String = "%,d".format(java.util.Locale.GERMANY, km)

/** "1.252,89" */
fun formatMoney(v: Double): String = "%,.2f".format(java.util.Locale.GERMANY, v)

/** "15.000 km oder 1 Jahr" */
fun intervalWords(i: Interval): String = listOfNotNull(
    i.km?.let { "${formatKm(it)} km" },
    i.months?.let { monthsText(it) },
).joinToString(" oder ").ifEmpty { "kein Intervall" }

fun monthsText(m: Int): String = when {
    m == 12 -> "1 Jahr"
    m % 12 == 0 -> "${m / 12} Jahre"
    else -> "$m Monate"
}

/** "alle 15.000 km oder 1 Jahr (Bordbuch S. 8-3)", ggf. mit Erstintervall und Fahrbedingung – für Reiter, Mail und Drive. */
fun intervalDescription(a: ActiveItem): String = buildString {
    a.first?.let { append("erstmals ${intervalWords(it)}, dann ") }
    append("alle ${intervalWords(a.interval)}")
    append(" (")
    append(a.source.label)
    a.item.page?.takeIf { !a.custom }?.let { append(" S. $it") }
    // Eigene Angabe ersetzt auch das Bedingungs-Intervall – dann keinen Bedingungshinweis
    if (a.extremeBy.isNotEmpty() && !a.custom) append(", Bedingung ${a.extremeBy.sortedBy { it.ordinal }.joinToString("") { it.code.toString() }}")
    append(")")
}

/** Zuletzt erledigt, für Anzeige und Export. */
fun lastText(d: DueItem): String = d.last?.let { l ->
    listOfNotNull(l.date?.display(), l.km?.let { "${formatKm(it)} km" }).joinToString(", ").ifEmpty { "ohne Angabe" }
} ?: "kein Eintrag"

object MaintenancePlan {
    /** Ab hier "bald fällig". */
    const val SOON_KM = 1500
    const val SOON_DAYS = 60L

    /**
     * Gilt der Punkt für diesen Wagen, mit welchem Intervall? null = gibt es nicht
     * (z. B. Radlager ohne passende Fahrbedingung).
     */
    fun resolve(item: MaintenanceItem, book: MaintenanceBook): ActiveItem? {
        if (!item.appliesTo(book)) return null
        // Bedingung nur, wenn sie das Intervall wirklich ändert (Klimafilter: im Heft unter C/D, aber gleiches Intervall)
        val changes = item.extreme != null && (item.extreme != item.normal || item.extremeFirst != item.first)
        val extremeBy = if (changes) item.extremeCodes.intersect(book.conditions) else emptySet()
        val useExtreme = extremeBy.isNotEmpty()
        val base = (if (useExtreme) item.extreme else item.normal) ?: return null
        val first = if (useExtreme) item.extremeFirst else item.first
        val override = book.intervals[item.id]
        return if (override != null && Interval(override.km, override.months) != base) {
            ActiveItem(item, Interval(override.km, override.months), first = null, extremeBy = extremeBy, custom = true)
        } else {
            ActiveItem(item, base, first, extremeBy, custom = false)
        }
    }

    fun activeItems(book: MaintenanceBook): List<ActiveItem> = MaintenanceItems.all.mapNotNull { resolve(it, book) }

    /** Alle geltenden Wartungspunkte mit Fälligkeit, dringendste zuerst. */
    fun compute(book: MaintenanceBook, today: LocalDate): List<DueItem> =
        activeItems(book)
            .map { due(it, book.entries, book.effectiveKm, today, book.firstRegistration) }
            .sortedWith(compareBy<DueItem> { it.status.ordinal }.thenBy { urgency(it) })

    fun due(a: ActiveItem, entries: List<Entry>, currentKm: Int?, today: LocalDate, firstRegistration: PartDate): DueItem {
        val ids = setOf(a.item.id) + a.item.doneAlsoBy
        // Ein Eintrag ganz ohne km und Datum taugt nicht als Bezug, wenn es einen mit Angaben gibt
        val last = entries.lastOrNull { e -> e.done.any { it in ids } && (e.km != null || e.date != null) }
            ?: entries.lastOrNull { e -> e.done.any { it in ids } }

        // Ohne Eintrag: ab Erstzulassung (km 0) mit dem Erstintervall rechnen – nur zur Orientierung
        val step = if (last == null) a.first ?: a.interval else a.interval
        val baseKm = if (last == null) 0 else last.km
        val baseDate = if (last == null) firstRegistration.firstDay() else last.date?.firstDay()
        val dueKm = if (step.km != null && baseKm != null) baseKm + step.km else null
        val dueDate = if (step.months != null && baseDate != null) baseDate.plusMonths(step.months.toLong()) else null
        val kmLeft = if (dueKm != null && currentKm != null) dueKm - currentKm else null
        val daysLeft = dueDate?.let { ChronoUnit.DAYS.between(today, it) }

        val reached = (kmLeft != null && kmLeft <= 0) || (daysLeft != null && daysLeft <= 0)
        val status = when {
            last == null -> DueStatus.UNBEKANNT
            reached -> DueStatus.UEBERFAELLIG
            kmLeft == null && daysLeft == null -> DueStatus.UNBEKANNT
            (kmLeft != null && kmLeft <= SOON_KM) || (daysLeft != null && daysLeft <= SOON_DAYS) -> DueStatus.BALD
            else -> DueStatus.OK
        }
        return DueItem(a, last, dueKm, dueDate, kmLeft, daysLeft, status)
    }

    /** Anteil des Intervalls, der noch übrig ist (kleiner = dringender), für die Reihenfolge innerhalb eines Status. */
    private fun urgency(d: DueItem): Double = listOfNotNull(
        d.kmLeft?.let { left -> d.active.interval.km?.let { left.toDouble() / it } },
        d.daysLeft?.let { left -> d.active.interval.months?.let { left / (it * 30.44) } },
    ).minOrNull() ?: Double.NEGATIVE_INFINITY
}

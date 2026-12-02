package de.sx4diag.wartung

import java.time.LocalDate

/** Art eines Eintrags im Wartungsbuch. */
enum class EntryKind(val label: String) {
    WARTUNG("Wartung"),
    REPARATUR("Reparatur"),
    BEFUND("Befund"),
    UMBAU("Umbau");

    companion object {
        fun parse(s: String?): EntryKind = entries.firstOrNull { it.name == s } ?: WARTUNG
    }
}

/**
 * Datum, das auch nur aus Jahr oder Jahr + Monat bestehen darf ("Sep 2026", "Herbst 2016").
 * Gespeichert als JJJJ, JJJJ-MM oder JJJJ-MM-TT.
 */
data class PartDate(val year: Int, val month: Int? = null, val day: Int? = null) : Comparable<PartDate> {
    init {
        require(year in 1900..2200) { "Jahr $year" }
        require(month == null || month in 1..12) { "Monat $month" }
        require(day == null || (month != null && day in 1..31)) { "Tag $day" }
    }

    fun iso(): String = buildString {
        append("%04d".format(year))
        month?.let { append("-%02d".format(it)) }
        day?.let { append("-%02d".format(it)) }
    }

    /** Deutsche Anzeige: 27.09.2015, 09.2026 oder 2016. */
    fun display(): String = when {
        day != null -> "%02d.%02d.%04d".format(day, month, year)
        month != null -> "%02d.%04d".format(month, year)
        else -> "%04d".format(year)
    }

    /** Frühester Tag, den das Datum meint (Rechnung von Fälligkeiten: lieber zu früh als zu spät). */
    fun firstDay(): LocalDate = LocalDate.of(year, month ?: 1, day ?: 1)

    /**
     * Liegt dieses Datum sicher nach [other]? Verglichen wird nur so genau, wie beide angegeben sind:
     * "2016" (Herbst) gegen "09.2016" ist offen, also nein.
     */
    fun definitelyAfter(other: PartDate): Boolean {
        if (year != other.year) return year > other.year
        if (month == null || other.month == null || month == other.month) {
            if (month == null || other.month == null) return false
            if (day == null || other.day == null) return false
            return day > other.day
        }
        return month > other.month
    }

    override fun compareTo(other: PartDate): Int =
        compareValuesBy(this, other, { it.year }, { it.month ?: 0 }, { it.day ?: 0 })

    companion object {
        private val ISO = Regex("""(\d{4})(?:-(\d{2})(?:-(\d{2}))?)?""")
        private val DE = Regex("""(?:(\d{1,2})\.)?(?:(\d{1,2})\.)?(\d{4})""")

        /** Liest JJJJ[-MM[-TT]]; null bei leer oder ungültig. */
        fun parseIso(s: String?): PartDate? {
            val m = ISO.matchEntire(s?.trim() ?: return null) ?: return null
            return runCatching {
                PartDate(m.groupValues[1].toInt(), m.groupValues[2].toIntOrNull(), m.groupValues[3].toIntOrNull())
            }.getOrNull()
        }

        /** Liest die Eingabe in der App: TT.MM.JJJJ, MM.JJJJ oder JJJJ; null bei leer oder ungültig. */
        fun parseDisplay(s: String?): PartDate? {
            val t = s?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val m = DE.matchEntire(t) ?: return null
            val a = m.groupValues[1].toIntOrNull()
            val b = m.groupValues[2].toIntOrNull()
            val year = m.groupValues[3].toInt()
            return runCatching {
                when {
                    a != null && b != null -> PartDate(year, b, a).also { LocalDate.of(year, b, a) }
                    a != null -> PartDate(year, a)
                    else -> PartDate(year)
                }
            }.getOrNull()
        }

        fun of(d: LocalDate) = PartDate(d.year, d.monthValue, d.dayOfMonth)
    }
}

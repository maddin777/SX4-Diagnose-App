package de.sx4diag.wartung

/**
 * Ein Eintrag: Wartung, Reparatur, Befund oder Umbau.
 * [text] ist der Originaltext (mehrzeilig, wörtlich), [done] die Wartungspunkte (IDs), die damit erledigt sind.
 */
data class Entry(
    val id: String,
    val date: PartDate?,
    val km: Int?,
    val kind: EntryKind,
    val title: String,
    val text: String,
    val cost: Double? = null,
    val workshop: String = "",
    val done: Set<String> = emptySet(),
)

/** Eigene Angabe des Nutzers für ein Intervall; null-Felder = kein km- bzw. kein Zeitintervall. */
data class IntervalOverride(val km: Int?, val months: Int?)

/**
 * Extreme Fahrbedingungen laut Bordbuch S. 8-5 (Code G ist im Heft leer).
 * Trifft eine zu, gelten für die Punkte mit diesem Code kürzere Intervalle (S. 8-5/8-6).
 */
enum class Condition(val code: Char, val label: String) {
    A('A', "Häufige Kurzstreckenfahrten"),
    B('B', "Schlechte und/oder stark verschmutzte Straßen"),
    C('C', "Staubreiche Bedingungen"),
    D('D', "Extrem kalte Witterung und/oder salzbestreute Straßen"),
    E('E', "Häufige Kurzstrecken bei extrem kalter Witterung"),
    F('F', "Verbleiter Kraftstoff"),
    H('H', "Fahren mit Anhänger"),
    ;

    companion object {
        fun parse(s: String?): Condition? = entries.firstOrNull { it.name == s }
    }
}

/** Was im Wagen verbaut bzw. eingefüllt ist – bestimmt, welche Zeile des Hefts gilt. */
enum class SparkPlugs(val label: String) { IRIDIUM("Iridiumkerzen"), NICKEL("Nickelkerzen") }

enum class Coolant(val label: String) { SUPER_BLAU("SUZUKI LLC Super (blau)"), STANDARD_GRUEN("SUZUKI LLC Standard (grün) oder anderes") }

enum class GearOil(val label: String) { ORIGINAL("Original SUZUKI Getriebeöl 75W-80"), ANDERES("anderes Getriebeöl") }

/** Das ganze Wartungsbuch, so wie es gespeichert wird (lokal und in Drive). */
data class MaintenanceBook(
    /** Chronologisch, ältester zuerst. */
    val entries: List<Entry> = emptyList(),
    /** Nur geänderte Intervalle, Schlüssel = Wartungspunkt-ID. */
    val intervals: Map<String, IntervalOverride> = emptyMap(),
    /** Vom Nutzer eingegebener km-Stand (der SX4 meldet keinen über OBD); null = höchster km der Historie. */
    val currentKm: Int? = null,
    val mailTo: String = DEFAULT_MAIL_TO,
    /** Zutreffende extreme Fahrbedingungen; leer = Normalplan. */
    val conditions: Set<Condition> = emptySet(),
    val sparkPlugs: SparkPlugs = SparkPlugs.IRIDIUM,
    val coolant: Coolant = Coolant.SUPER_BLAU,
    val gearOil: GearOil = GearOil.ORIGINAL,
    /** Hinten Trommelbremsen ("falls vorhanden" im Heft). */
    val drumBrakes: Boolean = true,
    /** Erstzulassung: Bezug für Erstintervalle (km 0). */
    val firstRegistration: PartDate = PartDate(2013, 12, 19),
) {
    /** Höchster km-Stand aus der Historie. */
    val maxKm: Int? get() = entries.mapNotNull { it.km }.maxOrNull()

    /** km-Stand für die Fälligkeiten: eingegeben, sonst höchster der Historie, aber nie darunter. */
    val effectiveKm: Int? get() = listOfNotNull(currentKm, maxKm).maxOrNull()

    /** Fügt einen Eintrag chronologisch passend ein bzw. ersetzt ihn (gleiche ID). */
    fun upsert(e: Entry): MaintenanceBook {
        val rest = entries.filterNot { it.id == e.id }
        val idx = rest.indexOfFirst { isLater(it, e) }.let { if (it < 0) rest.size else it }
        return copy(entries = rest.subList(0, idx) + e + rest.subList(idx, rest.size))
    }

    fun remove(id: String) = copy(entries = entries.filterNot { it.id == id })

    companion object {
        /** Wie in der T4-App vorbelegt, in der App änderbar. */
        const val DEFAULT_MAIL_TO = "name@example.com"

        /** Liegt [a] zeitlich nach [b]? Erst nach km, sonst nach Datum; sonst nein (bleibt dahinter). */
        fun isLater(a: Entry, b: Entry): Boolean = when {
            a.km != null && b.km != null && a.km != b.km -> a.km > b.km
            a.date != null && b.date != null -> a.date.definitelyAfter(b.date)
            else -> false
        }
    }
}

package de.sx4diag.dash

import de.sx4diag.LiveValue
import de.sx4diag.obd.Pids
import de.sx4diag.obd.Readiness
import de.sx4diag.rec.Fuel
import de.sx4diag.rec.FuelRate
import java.util.Locale

/** Woher eine Kachel ihren Wert nimmt. */
sealed class TileSource {
    /** Ein Wert eines PIDs ([label] = [de.sx4diag.obd.Reading.label]). */
    data class Pid(val pid: Int, val label: String) : TileSource()

    /** Berechneter Momentanverbrauch l/h bzw. l/100 km (braucht Luftmasse, Lambda, Geschwindigkeit). */
    object FuelPerHour : TileSource()
    object FuelPer100 : TileSource()

    /** Durchschnittsverbrauch der Fahrt seit Start des Dashboards (Einheit 3). */
    object TripAverage : TileSource()

    /** Prüfprogramme der AU-Bereitschaft (PID 01, beim Verbinden gelesen – nicht live). */
    object ReadinessMonitors : TileSource()
}

/** Eine Kachel: kurzer Titel, Quelle. */
data class Tile(val title: String, val source: TileSource)

data class DashPage(val title: String, val tiles: List<Tile>)

/** Was eine Kachel gerade zeigt. */
data class TileValue(val value: String, val unit: String, val verdict: Verdict?)

/**
 * Die Dashboard-Seiten. Jede Seite fragt nur ihre eigenen PIDs ab (plus Drehzahl, Geschwindigkeit, Kühlmittel für
 * die Deutung und Luftmasse/Lambda für den Verbrauch) – so wird eine Seite etwa zwei- bis dreimal je Sekunde neu.
 */
object DashPages {
    private fun pid(title: String, pid: Int, label: String = Pids.all.getValue(pid).name) = Tile(title, TileSource.Pid(pid, label))

    val all: List<DashPage> = listOf(
        DashPage("Motor", listOf(
            pid("Kühlmittel", 0x05),
            pid("Regelkreis", 0x03),
            pid("Drehzahl", 0x0C),
            pid("Ansaugluft", 0x0F),
            pid("Laufzeit", 0x1F),
        )),
        DashPage("Verbrauch", listOf(
            Tile("Verbrauch jetzt", TileSource.FuelPer100),
            Tile("Verbrauch jetzt", TileSource.FuelPerHour),
            Tile("Schnitt dieser Fahrt", TileSource.TripAverage),
            pid("Geschwindigkeit", 0x0D),
            pid("Luftmasse", 0x10),
        )),
        DashPage("Gemisch und Abgas", listOf(
            pid("Langzeit-Korrektur", 0x07),
            pid("Kurzzeit-Korrektur", 0x06),
            pid("Lambda vor Kat", 0x34, Pids.LAMBDA_LABEL),
            pid("Sonde hinter Kat", 0x15, "Lambdasonde Bank 1 Sonde 2 Spannung"),
            pid("Regelkreis", 0x03),
        )),
        DashPage("Last und Zündung", listOf(
            pid("Last", 0x04),
            pid("Gaspedal", 0x49),
            pid("Drosselklappe ist", 0x11),
            pid("Drosselklappe soll", 0x4C),
            pid("Zündzeitpunkt", 0x0E),
            pid("Last absolut", 0x43),
        )),
        DashPage("Elektrik und Umgebung", listOf(
            pid("Bordspannung", 0x42),
            pid("Luftdruck", 0x33),
            pid("Ansaugluft", 0x0F),
            pid("Tankentlüftung", 0x2E),
        )),
        DashPage("AU-Bereitschaft", listOf(
            Tile("Prüfprogramme", TileSource.ReadinessMonitors),
            pid("km mit Motorkontrollleuchte", 0x21),
            pid("Warmläufe seit Löschen", 0x30),
            pid("km seit Löschen", 0x31),
        )),
    )

    /** Für die Deutung ([Context]) immer mitlesen. */
    val CONTEXT_PIDS = setOf(0x05, 0x0C, 0x0D)

    /** Für den Verbrauch. */
    val FUEL_PIDS = setOf(0x10, 0x34, 0x0D)

    private fun needsFuel(t: Tile) = t.source is TileSource.FuelPerHour || t.source is TileSource.FuelPer100 ||
        t.source is TileSource.TripAverage

    /**
     * Seiten für diesen Wagen: Kacheln mit PIDs, die er nicht meldet (oder die App nicht umrechnet), fallen weg,
     * Verbrauchskacheln ohne Luftmasse ebenso; leere Seiten verschwinden.
     */
    fun forVehicle(supported: Set<Int>, hasReadiness: Boolean): List<DashPage> {
        val usable = supported.filter { it in Pids.all }.toSet()
        return all.map { p ->
            p.copy(tiles = p.tiles.filter { t ->
                when (val s = t.source) {
                    is TileSource.Pid -> s.pid in usable
                    TileSource.ReadinessMonitors -> hasReadiness
                    else -> 0x10 in usable
                }
            })
        }.filter { it.tiles.isNotEmpty() }
    }

    /** Welche PIDs diese Seite abfragt (nur gemeldete). */
    fun queryPids(page: DashPage, supported: Set<Int>): Set<Int> {
        val pids = page.tiles.mapNotNull { (it.source as? TileSource.Pid)?.pid }.toMutableSet()
        pids += CONTEXT_PIDS
        if (page.tiles.any(::needsFuel)) pids += FUEL_PIDS
        return pids.filter { it in supported && it in Pids.all }.toSortedSet()
    }

    private fun n(v: Double, decimals: Int) = String.format(Locale.GERMANY, "%.${decimals}f", v)

    /** Wert, Einheit und Deutung einer Kachel aus dem letzten Durchlauf; "–" wenn (noch) nichts da ist. */
    fun valueOf(
        tile: Tile,
        values: List<LiveValue>,
        readiness: Readiness?,
        tripAverageL100: Double? = null,
    ): TileValue {
        val ctx = Context.of(values)
        val fuel: FuelRate? by lazy { Fuel.fromRound(values) }
        return when (val s = tile.source) {
            is TileSource.Pid -> {
                val lv = values.firstOrNull { it.pid == s.pid }
                val r = lv?.value?.readings?.firstOrNull { it.label == s.label }
                when {
                    r == null -> TileValue("–", "", lv?.error?.let { Verdict(Level.NEUTRAL, "nicht gelesen: $it") })
                    r.text != null -> TileValue(r.text.substringBefore(" –"), "", Interpretation.of(s.pid, r, ctx))
                    else -> TileValue(n(r.value, r.decimals), r.unit, Interpretation.of(s.pid, r, ctx))
                }
            }
            TileSource.FuelPerHour -> fuel?.let { TileValue(n(it.litersPerHour, 2), "l/h", Interpretation.fuel(it, ctx)) }
                ?: TileValue("–", "l/h", null)
            TileSource.FuelPer100 -> fuel?.let { f ->
                f.litersPer100Km?.let { TileValue(n(it, 1), "l/100 km", Interpretation.fuel(f, ctx)) }
                    ?: TileValue("–", "l/100 km", Verdict(Level.NEUTRAL, "erst ab ${Fuel.MIN_SPEED_KMH.toInt()} km/h"))
            } ?: TileValue("–", "l/100 km", null)
            TileSource.TripAverage -> tripAverageL100?.let { TileValue(n(it, 1), "l/100 km", null) }
                ?: TileValue("–", "l/100 km", Verdict(Level.NEUTRAL, "noch zu wenig Strecke"))
            TileSource.ReadinessMonitors -> readinessValue(readiness)
        }
    }

    fun readinessValue(r: Readiness?): TileValue {
        if (r == null) return TileValue("–", "", Verdict(Level.NEUTRAL, "beim Verbinden nicht gelesen"))
        val open = r.incomplete
        val total = r.supported.size
        return when {
            r.milOn -> TileValue("${total - open.size}/$total", "fertig", Verdict(Level.WARN, "Motorkontrollleuchte an – AU nicht bestanden"))
            open.isEmpty() -> TileValue("$total/$total", "fertig", Verdict(Level.GOOD, "alle Prüfprogramme fertig – bereit für die AU"))
            else -> TileValue(
                "${total - open.size}/$total", "fertig",
                Verdict(Level.HINT, "offen: ${open.joinToString(", ") { it.name }} – nach einigen Fahrten meist fertig"),
            )
        }
    }
}

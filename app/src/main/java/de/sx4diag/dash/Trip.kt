package de.sx4diag.dash

import de.sx4diag.LiveValue
import de.sx4diag.rec.Fuel

/**
 * Fahrtwerte ab Start des Dashboards: Fahrzeit, Strecke (Geschwindigkeit über die Zeit), Liter (l/h über die Zeit),
 * Durchschnittsverbrauch und Minimum/Maximum je Wert. Integriert wird nach der Trapezregel zwischen zwei
 * Durchläufen; liegen mehr als [MAX_GAP_MS] dazwischen (Abfrage angehalten, Verbindung weg), zählt die Lücke nicht.
 */
class Trip(val startedAtMs: Long) {

    private class Sample(val atMs: Long, val speed: Double?, val lph: Double?)

    private var last: Sample? = null

    var lastAtMs: Long = startedAtMs
        private set

    /** Gesamte Strecke (km). */
    var distanceKm = 0.0
        private set

    /** Verbrauchte Liter (nur Abschnitte, in denen Luftmasse und Geschwindigkeit gelesen wurden). */
    var liters = 0.0
        private set

    /** Strecke, zu der [liters] gehört – Bezug für den Durchschnitt. */
    private var fuelDistanceKm = 0.0

    private val minMax = LinkedHashMap<String, Pair<Double, Double>>()

    val durationMs: Long get() = lastAtMs - startedAtMs

    /** l/100 km der Fahrt; erst ab [MIN_DISTANCE_KM], sonst `null`. */
    val averageL100: Double?
        get() = if (fuelDistanceKm >= MIN_DISTANCE_KM) liters / fuelDistanceKm * 100.0 else null

    /** Kleinster und größter Wert je Bezeichnung ([de.sx4diag.obd.Reading.label]). */
    fun range(label: String): Pair<Double, Double>? = minMax[label]

    /** Alle Bereiche als Kopie (für die Anzeige). */
    fun ranges(): Map<String, Pair<Double, Double>> = LinkedHashMap(minMax)

    fun add(values: List<LiveValue>, atMs: Long) {
        val speed = values.firstOrNull { it.pid == 0x0D }?.value?.readings?.firstOrNull()?.value
        val lph = Fuel.fromRound(values)?.litersPerHour
        val now = Sample(atMs, speed, lph)
        last?.let { prev ->
            val dtMs = atMs - prev.atMs
            if (dtMs in 1..MAX_GAP_MS) {
                val hours = dtMs / 3_600_000.0
                if (prev.speed != null && now.speed != null) {
                    val km = (prev.speed + now.speed) / 2 * hours
                    distanceKm += km
                    if (prev.lph != null && now.lph != null) {
                        liters += (prev.lph + now.lph) / 2 * hours
                        fuelDistanceKm += km
                    }
                }
            }
        }
        last = now
        lastAtMs = maxOf(lastAtMs, atMs)
        for (lv in values) {
            for (r in lv.value?.readings.orEmpty()) {
                if (r.text != null) continue // Zustände haben kein Minimum/Maximum
                val (lo, hi) = minMax[r.label] ?: (r.value to r.value)
                minMax[r.label] = minOf(lo, r.value) to maxOf(hi, r.value)
            }
        }
    }

    companion object {
        /** Längere Pausen zwischen zwei Durchläufen werden nicht überbrückt. */
        const val MAX_GAP_MS = 10_000L

        /** Unter einem halben Kilometer ist ein Durchschnitt nichtssagend. */
        const val MIN_DISTANCE_KM = 0.5
    }
}

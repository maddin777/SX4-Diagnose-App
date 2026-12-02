package de.sx4diag.rec

import de.sx4diag.LiveValue
import de.sx4diag.obd.Pids

/** Berechneter Momentanverbrauch eines Durchlaufs. */
data class FuelRate(
    val litersPerHour: Double,
    /** Nur bei Fahrt (ab [Fuel.MIN_SPEED_KMH]); im Stand ist l/100 km sinnlos. */
    val litersPer100Km: Double?,
    /** Lambda aus der Breitbandsonde; `null` = nicht gemessen, mit 1,0 gerechnet. */
    val lambda: Double?,
    /** Schubabschaltung erkannt (Lambda am Anschlag): keine Einspritzung, 0 l/h. */
    val overrun: Boolean,
)

/**
 * Verbrauch aus der Luftmasse (PID 10): Kraftstoff = Luft / (stöchiometrisches Verhältnis × Lambda).
 * Kraftstoff Super E5 (Entscheidung des Nutzers, 02.12.2026). Eine Schätzung: Luftmassenmesser,
 * Kraftstoffdichte und Lambda haben je einige Prozent Toleranz, zusammen grob ±10 %.
 */
object Fuel {
    /**
     * kg Luft je kg Super E5 bei Lambda 1: Benzin 14,7, Ethanol 9,0; bis 5 Vol.-% Ethanol sind etwa 5,3 Massen-%
     * -> 0,947 × 14,7 + 0,053 × 9,0 = 14,4.
     */
    const val AFR_STOICH = 14.4

    /** Dichte Super E5 in kg/l (DIN EN 228: 0,720–0,775, typisch 0,745). */
    const val DENSITY_KG_PER_L = 0.745

    /** Ab hier l/100 km. */
    const val MIN_SPEED_KMH = 5.0

    /**
     * Ab diesem Lambda gilt: keine Einspritzung (Schubabschaltung). Die Breitbandsonde misst dann reine Luft und
     * steht am Anschlag (PID 34 reicht bis knapp 2,0); ein Saugmotor wie der M16A fährt nie so mager.
     */
    const val OVERRUN_LAMBDA = 1.8

    fun litersPerHour(mafGramsPerSecond: Double, lambda: Double?): Double {
        if (lambda != null && lambda >= OVERRUN_LAMBDA) return 0.0
        val fuelGramsPerSecond = mafGramsPerSecond / (AFR_STOICH * (lambda ?: 1.0))
        return fuelGramsPerSecond * 3600.0 / (DENSITY_KG_PER_L * 1000.0)
    }

    fun litersPer100Km(litersPerHour: Double, speedKmh: Double?): Double? =
        if (speedKmh == null || speedKmh < MIN_SPEED_KMH) null else litersPerHour / speedKmh * 100.0

    /** Aus einem Live-Durchlauf; `null`, wenn die Luftmasse fehlt. */
    fun fromRound(values: List<LiveValue>): FuelRate? {
        fun reading(pid: Int, label: String? = null) = values.firstOrNull { it.pid == pid }?.value?.readings
            ?.firstOrNull { label == null || it.label == label }?.value
        val maf = reading(0x10) ?: return null
        val lambda = reading(0x34, Pids.LAMBDA_LABEL)
        val lph = litersPerHour(maf, lambda)
        return FuelRate(lph, litersPer100Km(lph, reading(0x0D)), lambda, lambda != null && lambda >= OVERRUN_LAMBDA)
    }
}

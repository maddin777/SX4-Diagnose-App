package de.sx4diag.dash

import de.sx4diag.LiveValue
import de.sx4diag.obd.Pids
import de.sx4diag.obd.Reading
import de.sx4diag.rec.FuelRate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** Stufe einer Deutung; bestimmt die Farbe der Kachel. */
enum class Level { GOOD, NEUTRAL, HINT, WARN }

/** Deutung eines Werts im Klartext. */
data class Verdict(val level: Level, val text: String)

/** Was zur Deutung eines Werts aus demselben Durchlauf nötig ist (Motor läuft? warm? Stand?). */
data class Context(val rpm: Double? = null, val speedKmh: Double? = null, val coolantC: Double? = null) {
    val engineRunning: Boolean get() = (rpm ?: 0.0) > Limits.ENGINE_RUNNING_RPM
    val warm: Boolean get() = (coolantC ?: 0.0) >= Limits.COOLANT_WARM
    val idle: Boolean get() = engineRunning && (speedKmh ?: 0.0) < Limits.IDLE_MAX_SPEED && (rpm ?: 0.0) < Limits.IDLE_MAX_RPM

    companion object {
        fun of(values: List<LiveValue>): Context {
            fun v(pid: Int) = values.firstOrNull { it.pid == pid }?.value?.readings?.firstOrNull()?.value
            return Context(rpm = v(0x0C), speedKmh = v(0x0D), coolantC = v(0x05))
        }
    }
}

/**
 * Grenzwerte der Deutungen. QUELLE: allgemeines OBD- und Werkstattwissen für Benzin-Saugmotoren mit
 * Lambdaregelung (keine Suzuki-Angaben) – für den SX4 (M16A) UNVERIFIZIERT. Die App zeigt das so an.
 */
object Limits {
    const val ENGINE_RUNNING_RPM = 400.0

    // Leerlauf = Motor läuft, Stand (unter 1 km/h) und unter 1500 1/min (erhöhter Kaltstart-Leerlauf eingeschlossen)
    const val IDLE_MAX_RPM = 1500.0
    const val IDLE_MAX_SPEED = 1.0

    // Berechnete Last (%): unter 20 kaum Last, über 70 hohe Last
    const val LOAD_LOW = 20.0
    const val LOAD_HIGH = 70.0

    // Kühlmittel (°C): Thermostat öffnet bei Motoren dieser Art um 80–90 °C, Lüfter um 95–105 °C
    const val COOLANT_COLD = 60.0
    const val COOLANT_WARM = 80.0
    const val COOLANT_HOT = 105.0
    const val COOLANT_ALARM = 112.0

    // Gemischkorrektur (%): langfristig ±5 % üblich, ab ±10 % auffällig; ±25 % lösen meist einen Fehler aus
    const val LTFT_OK = 5.0
    const val LTFT_WARN = 10.0
    const val STFT_OK = 10.0
    const val STFT_WARN = 25.0

    // Lambda: geregelt pendelt es eng um 1,00; ab 1,8 misst die Breitbandsonde reine Luft (Schub)
    const val LAMBDA_LOW = 0.97
    const val LAMBDA_HIGH = 1.03
    const val LAMBDA_RICH = 0.90
    const val LAMBDA_OVERRUN = 1.8

    // Sonde hinter dem Kat (V): ruhig und eher hoch = Kat speichert Sauerstoff
    const val REAR_O2_GOOD_LOW = 0.5
    const val REAR_O2_GOOD_HIGH = 0.9
    const val REAR_O2_LEAN = 0.2

    // Spannung am Steuergerät (V), etwas unter der Batteriespannung: Motor läuft = Lichtmaschine lädt
    const val CHARGE_LOW_WARN = 13.2
    const val CHARGE_OK_LOW = 13.5
    const val CHARGE_OK_HIGH = 14.8
    const val CHARGE_HIGH_WARN = 15.0
    const val BATTERY_FULL = 12.4
    const val BATTERY_WEAK = 12.0

    // Ansaugluft (°C): heiß kostet Leistung
    const val INTAKE_HOT = 60.0

    // Zündzeitpunkt: nach OT (negativ) = spät
    const val TIMING_LATE = 0.0

    // Luftmasse im warmen Leerlauf (g/s) bei 1,6 l Hubraum etwa 2–4
    const val MAF_IDLE_LOW = 1.5

    // Drehzahl (1/min): Leerlauf warm etwa 650–900
    const val RPM_HIGH = 6000.0

    // Verbrauch
    const val IDLE_LPH_HIGH = 1.5
    const val L100_ECONOMIC = 6.0
    const val L100_HIGH = 9.0

    // Strecke seit Fehlerlöschen (km), unter der die AU-Bereitschaft oft noch nicht fertig ist
    const val CLEARED_RECENTLY_KM = 100.0
}

/**
 * Deutung jedes Werts, den der SX4 meldet und die App umrechnet (26 PIDs) und des berechneten Verbrauchs.
 * `null` nur für PIDs, die der SX4 nicht meldet (z. B. Bank 2, Saugrohrdruck).
 */
object Interpretation {

    const val SOURCE_NOTE = "Deutung nach allgemeinem OBD-Wissen, für den SX4 nicht geprüft."

    private fun n(v: Double, decimals: Int = 0) = String.format(Locale.GERMANY, "%.${decimals}f", v)

    fun of(pid: Int, r: Reading, ctx: Context): Verdict? = when (pid) {
        0x03 -> fuelSystem(r.value.toInt())
        0x04 -> load(r.value)
        0x05 -> coolant(r.value)
        0x06 -> shortTrim(r.value, ctx)
        0x07 -> longTrim(r.value, ctx)
        0x0C -> rpm(r.value, ctx)
        0x0D -> Verdict(Level.NEUTRAL, "laut Steuergerät; der Tacho zeigt meist etwas mehr")
        0x0E -> timing(r.value, ctx)
        0x0F -> intake(r.value)
        0x10 -> maf(r.value, ctx)
        0x11 -> Verdict(Level.NEUTRAL, "Stellung der Drosselklappe; im Leerlauf etwa 10–20 %")
        0x15 -> if (r.unit == "V") rearO2(r.value, ctx) else Verdict(Level.NEUTRAL, "Kurzzeit-Korrektur dieser Sonde")
        0x1F -> runTime(r.value)
        0x21 -> milDistance(r.value)
        0x2E -> Verdict(Level.NEUTRAL, "Spülung des Aktivkohlefilters (Tankdämpfe); 0 % im Kaltstart normal")
        0x30 -> Verdict(Level.NEUTRAL, "seit dem letzten Fehlerlöschen; die AU-Prüfprogramme brauchen meist mehrere")
        0x31 -> clearedDistance(r.value)
        0x33 -> baro(r.value)
        0x34 -> if (r.label == Pids.LAMBDA_LABEL) lambda(r.value) else
            Verdict(Level.NEUTRAL, "Pumpstrom der Breitbandsonde; 0 mA = Lambda 1, positiv = mager, negativ = fett")
        0x42 -> voltage(r.value, ctx)
        0x43 -> Verdict(Level.NEUTRAL, "Zylinderfüllung bezogen auf den Hubraum; über 100 % nur bei Volllast")
        0x45 -> Verdict(Level.NEUTRAL, "Drosselklappe bezogen auf ihren Lernbereich (0 % = Leerlaufstellung)")
        0x47 -> Verdict(Level.NEUTRAL, "zweiter Sensor der Drosselklappe, zur Gegenkontrolle")
        0x49 -> Verdict(Level.NEUTRAL, "Gaspedal, Sensor 1")
        0x4A -> Verdict(Level.NEUTRAL, "Gaspedal, Sensor 2 zur Gegenkontrolle (läuft mit anderer Kennlinie)")
        0x4C -> Verdict(Level.NEUTRAL, "was das Steuergerät an der Drosselklappe stellen will")
        else -> null
    }

    fun fuelSystem(code: Int): Verdict = when (code) {
        0x02 -> Verdict(Level.GOOD, "warm, Lambdaregelung aktiv – so soll es sein")
        0x01 -> Verdict(Level.NEUTRAL, "Kaltstart/Warmlauf – ungeregelt, in den ersten Minuten normal")
        0x04 -> Verdict(Level.NEUTRAL, "Schub (Einspritzung aus) oder Volllast – ungeregelt, normal")
        0x08 -> Verdict(Level.WARN, "ungeregelt wegen Fehler – Fehlerspeicher lesen")
        0x10 -> Verdict(Level.WARN, "geregelt, aber eine Lambdasonde meldet Fehler – Fehlerspeicher lesen")
        0x00 -> Verdict(Level.NEUTRAL, "kein Status – Motor aus?")
        else -> Verdict(Level.NEUTRAL, "unbekannter Status")
    }

    fun load(v: Double): Verdict = when {
        v < Limits.LOAD_LOW -> Verdict(Level.NEUTRAL, "wenig Last – Leerlauf, Rollen oder Schub")
        v <= Limits.LOAD_HIGH -> Verdict(Level.NEUTRAL, "Teillast")
        else -> Verdict(Level.NEUTRAL, "hohe Last – kräftig Gas")
    }

    fun coolant(v: Double): Verdict = when {
        v < Limits.COOLANT_COLD -> Verdict(Level.NEUTRAL, "kalt – Motor schonen, nicht hoch drehen")
        v < Limits.COOLANT_WARM -> Verdict(Level.NEUTRAL, "wird warm")
        v < Limits.COOLANT_HOT -> Verdict(Level.GOOD, "Betriebstemperatur")
        v < Limits.COOLANT_ALARM -> Verdict(Level.HINT, "heiß – im Stau normal, der Lüfter sollte laufen")
        else -> Verdict(Level.WARN, "zu heiß – anhalten, Kühlmittel und Lüfter prüfen")
    }

    fun shortTrim(v: Double, ctx: Context): Verdict = when {
        !ctx.warm -> Verdict(Level.NEUTRAL, "Regelung schwankt ständig; aussagekräftig erst warm")
        abs(v) <= Limits.STFT_OK -> Verdict(Level.GOOD, "regelt normal – schwankt ständig um 0")
        abs(v) <= Limits.STFT_WARN -> Verdict(Level.HINT, "regelt gerade stark nach")
        else -> Verdict(Level.WARN, "regelt am Anschlag – Gemisch stimmt nicht")
    }

    fun longTrim(v: Double, ctx: Context): Verdict = when {
        abs(v) <= Limits.LTFT_OK -> Verdict(Level.GOOD, "unauffällig – Motor braucht kaum Korrektur")
        abs(v) <= Limits.LTFT_WARN -> Verdict(Level.HINT, if (v > 0) "leicht mager, wird ausgeglichen" else "leicht fett, wird ausgeglichen")
        v > 0 -> Verdict(Level.WARN, "magert ab – Falschluft, Luftmassenmesser oder Kraftstoffdruck?")
        else -> Verdict(Level.WARN, "fettet an – Einspritzdüse undicht oder Lambdasonde?")
    }.let { if (!ctx.warm && it.level != Level.GOOD) it.copy(text = it.text + " (Motor noch kalt)") else it }

    fun rpm(v: Double, ctx: Context): Verdict = when {
        // gleiche Grenze wie Context.engineRunning (läuft erst darüber)
        v <= Limits.ENGINE_RUNNING_RPM -> Verdict(Level.NEUTRAL, "Motor aus")
        v > Limits.RPM_HIGH -> Verdict(Level.HINT, "sehr hohe Drehzahl")
        ctx.idle && !ctx.warm -> Verdict(Level.NEUTRAL, "erhöhter Leerlauf beim Kaltstart – normal")
        ctx.idle -> Verdict(Level.NEUTRAL, "Leerlauf")
        else -> Verdict(Level.NEUTRAL, "Fahrbetrieb")
    }

    fun timing(v: Double, ctx: Context): Verdict = when {
        v < Limits.TIMING_LATE -> Verdict(Level.HINT, "Zündung nach OT – spät: Warmlauf oder Klopfregelung")
        ctx.idle -> Verdict(Level.NEUTRAL, "Leerlauf; unter Last geht der Wert zurück, wenn der Motor klopft")
        else -> Verdict(Level.NEUTRAL, "früh = mehr Leistung; sinkt bei Last oder schlechtem Sprit")
    }

    fun intake(v: Double): Verdict =
        if (v > Limits.INTAKE_HOT) Verdict(Level.HINT, "sehr warme Ansaugluft – nach Stau oder Hitze, kostet Leistung")
        else Verdict(Level.NEUTRAL, "kühle Luft = mehr Leistung")

    fun maf(v: Double, ctx: Context): Verdict = when {
        !ctx.engineRunning -> Verdict(Level.NEUTRAL, "Motor aus")
        ctx.idle && ctx.warm && v < Limits.MAF_IDLE_LOW -> Verdict(Level.HINT, "wenig Luft im Leerlauf – Luftmassenmesser verschmutzt oder Falschluft?")
        ctx.idle && ctx.warm -> Verdict(Level.GOOD, "Leerlauf normal")
        else -> Verdict(Level.NEUTRAL, "Luftdurchsatz; daraus rechnet die App den Verbrauch")
    }

    fun rearO2(v: Double, ctx: Context): Verdict = when {
        !ctx.engineRunning -> Verdict(Level.NEUTRAL, "Motor aus")
        v < Limits.REAR_O2_LEAN -> Verdict(Level.NEUTRAL, "mager hinter dem Kat – Schub?")
        v in Limits.REAR_O2_GOOD_LOW..Limits.REAR_O2_GOOD_HIGH && ctx.warm ->
            Verdict(Level.GOOD, "ruhig und eher hoch: Kat arbeitet")
        else -> Verdict(Level.NEUTRAL, "Sonde hinter dem Kat; springt sie ständig wie vorn, ist der Kat schwach")
    }

    fun runTime(sec: Double): Verdict = Verdict(Level.NEUTRAL, "seit Motorstart: ${(sec / 60).toInt()} min ${(sec % 60).toInt()} s")

    fun milDistance(km: Double): Verdict =
        if (km <= 0) Verdict(Level.GOOD, "keine – Motorkontrollleuchte war nicht an")
        else Verdict(Level.WARN, "mit Motorkontrollleuchte gefahren – Fehler lesen")

    fun clearedDistance(km: Double): Verdict = when {
        km <= 0 -> Verdict(Level.NEUTRAL, "0 km: frisch gelöscht – oder das Steuergerät zählt hier nicht")
        km < Limits.CLEARED_RECENTLY_KM -> Verdict(Level.HINT, "erst kurz seit dem Fehlerlöschen – AU-Bereitschaft evtl. noch nicht fertig")
        else -> Verdict(Level.NEUTRAL, "seit dem letzten Fehlerlöschen")
    }

    /** Höhe aus dem Luftdruck (internationale Standardatmosphäre); das Wetter verschiebt sie um ±200 m. */
    fun altitudeM(kPa: Double): Double = 44330.0 * (1 - (kPa / 101.325).pow(1 / 5.255))

    fun baro(kPa: Double): Verdict {
        val h = (altitudeM(kPa) / 10).roundToInt() * 10
        return Verdict(Level.NEUTRAL, "entspricht etwa $h m über dem Meer (wetterabhängig ±200 m)")
    }

    fun lambda(v: Double): Verdict = when {
        v >= Limits.LAMBDA_OVERRUN -> Verdict(Level.NEUTRAL, "Schub – Einspritzung aus, Sonde misst Luft")
        v < Limits.LAMBDA_RICH -> Verdict(Level.NEUTRAL, "fett – Volllast oder Kaltstart")
        v < Limits.LAMBDA_LOW -> Verdict(Level.NEUTRAL, "etwas fett")
        v <= Limits.LAMBDA_HIGH -> Verdict(Level.GOOD, "Lambda 1 – Kat arbeitet am besten")
        else -> Verdict(Level.NEUTRAL, "mager – beim Gaswegnehmen normal")
    }

    fun voltage(v: Double, ctx: Context): Verdict = if (ctx.engineRunning) {
        when {
            v < Limits.CHARGE_LOW_WARN -> Verdict(Level.WARN, "lädt nicht – Lichtmaschine oder Keilriemen?")
            v < Limits.CHARGE_OK_LOW -> Verdict(Level.HINT, "lädt schwach – viele Verbraucher an?")
            v <= Limits.CHARGE_OK_HIGH -> Verdict(Level.GOOD, "Lichtmaschine lädt")
            v <= Limits.CHARGE_HIGH_WARN -> Verdict(Level.HINT, "lädt kräftig – bei kalter Batterie normal")
            else -> Verdict(Level.WARN, "Überspannung – Laderegler prüfen")
        }
    } else {
        when {
            v >= Limits.BATTERY_FULL -> Verdict(Level.GOOD, "Motor aus: Batterie gut geladen")
            v >= Limits.BATTERY_WEAK -> Verdict(Level.HINT, "Motor aus: Batterie halb voll")
            else -> Verdict(Level.WARN, "Motor aus: Batterie schwach")
        }
    }

    /** Durchschnitt der Fahrt (l/100 km), gleiche Grenzen wie der Momentanverbrauch. */
    fun tripAverage(l100: Double): Verdict = when {
        l100 < Limits.L100_ECONOMIC -> Verdict(Level.GOOD, "sparsame Fahrt")
        l100 <= Limits.L100_HIGH -> Verdict(Level.NEUTRAL, "normaler Schnitt")
        else -> Verdict(Level.HINT, "hoher Schnitt – Kurzstrecke, Stadt oder Kälte")
    }

    fun fuel(f: FuelRate, ctx: Context): Verdict {
        val l100 = f.litersPer100Km
        return when {
            f.overrun -> Verdict(Level.GOOD, "Schub – verbraucht gerade nichts")
            l100 == null && ctx.idle && f.litersPerHour > Limits.IDLE_LPH_HIGH ->
                Verdict(Level.HINT, "viel für Leerlauf – kalter Motor oder Verbraucher an?")
            l100 == null -> Verdict(Level.NEUTRAL, "im Stand nur l/h")
            l100 < Limits.L100_ECONOMIC -> Verdict(Level.GOOD, "sparsam")
            l100 <= Limits.L100_HIGH -> Verdict(Level.NEUTRAL, "normal")
            else -> Verdict(Level.HINT, "hoch – Beschleunigen, Kurzstrecke oder Kälte")
        }
    }
}

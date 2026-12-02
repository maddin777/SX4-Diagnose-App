package de.sx4diag.wartung

enum class Action(val label: String) { PRUEFEN("prüfen"), WECHSELN("wechseln") }

/** Woher ein Intervall stammt. */
enum class Source(val label: String) { BORDBUCH("Bordbuch"), GESETZ("Gesetz"), EIGENE("eigene Angabe") }

enum class Group(val label: String) {
    MOTOR("Motor"), ZUENDUNG("Zündung"), KRAFTSTOFF("Kraftstoffanlage"), ABGAS("Abgasregelung"),
    BREMSEN("Bremsen"), CHASSIS("Chassis und Karosserie"), GESETZ("Gesetzlich"),
}

/** km- und/oder Monatsintervall; es gilt, was zuerst erreicht ist. */
data class Interval(val km: Int?, val months: Int?)

/**
 * Ein Wartungspunkt aus dem Bordbuch.
 *
 * Mehrere Definitionen dürfen dieselbe [id] haben (z. B. Zündkerzen Iridium/Nickel); [appliesTo]
 * wählt, welche für diesen Wagen gilt. Ein Eintrag im Wartungsbuch erledigt den Punkt, wenn er die
 * [id] oder eine aus [doneAlsoBy] enthält (ein Wechsel zählt auch als Prüfung).
 */
class MaintenanceItem(
    val id: String,
    val name: String,
    val action: Action,
    val group: Group,
    /** Seite im Bordbuch, z. B. "8-3"; null bei gesetzlichen Punkten. */
    val page: String?,
    /** Normalplan; null = Punkt gibt es nur bei extremen Fahrbedingungen. */
    val normal: Interval?,
    /** Erstes Mal ab Erstzulassung (km 0), sonst wie [normal]. */
    val first: Interval? = null,
    /** Kürzeres Intervall, wenn eine der [extremeCodes] zutrifft (Bordbuch S. 8-5/8-6). */
    val extreme: Interval? = null,
    val extremeFirst: Interval? = null,
    val extremeCodes: Set<Condition> = emptySet(),
    val doneAlsoBy: Set<String> = emptySet(),
    val note: String = "",
    val source: Source = Source.BORDBUCH,
    val appliesTo: (MaintenanceBook) -> Boolean = { true },
) {
    val title: String get() = "$name ${action.label}"
}

/**
 * Einmalige Prüfung beim Neuwagen (im Heft nur in der Spalte 15 000 km / 12 Monate). Wird nicht gerechnet:
 * der SX4 des Nutzers hat rund 117 000 km, sie gilt als erledigt (Entscheidung des Nutzers, 02.12.2026).
 */
class OneTimeCheck(
    val name: String,
    val action: Action,
    val group: Group,
    val page: String,
    val after: Interval,
    val appliesTo: (MaintenanceBook) -> Boolean = { true },
) {
    val title: String get() = "$name ${action.label}"
}

/**
 * Wartungsplan Suzuki SX4 (EY), Klasse 1 = Benzinmotor, nach dem Bordbuch des Nutzers S. 8-3 bis 8-6
 * (Takt 15 000 km / 12 Monate). Diesel- (Klasse 2), Automatik- und reine 4WD-Zeilen fehlen bewusst.
 * Die Raster-Zeilen des Hefts (Spalten 15-90 tausend km) stehen im Kommentar und werden in
 * MaintenancePlanTest gegen die Rechnung geprüft.
 */
object MaintenanceItems {
    private val ABCEFH = setOf(Condition.A, Condition.B, Condition.C, Condition.E, Condition.F, Condition.H)

    val all: List<MaintenanceItem> = listOf(
        // ---- Motor, S. 8-3
        // 1-1 Antriebsriemen: - - Ü - - A
        MaintenanceItem("riemen_pruefen", "Antriebsriemen Zusatzaggregate", Action.PRUEFEN, Group.MOTOR, "8-3",
            Interval(45000, 36), extreme = Interval(15000, 12), extremeCodes = setOf(Condition.B, Condition.C, Condition.D),
            doneAlsoBy = setOf("riemen_wechseln"), note = "Spannung prüfen, ggf. einstellen"),
        MaintenanceItem("riemen_wechseln", "Antriebsriemen Zusatzaggregate", Action.WECHSELN, Group.MOTOR, "8-3",
            Interval(90000, 72), extreme = Interval(45000, 36), extremeCodes = setOf(Condition.B, Condition.C, Condition.D)),
        // 1-3 Ventilspiel: - Ü - Ü - Ü
        MaintenanceItem("ventilspiel", "Ventilspiel", Action.PRUEFEN, Group.MOTOR, "8-3", Interval(30000, 24)),
        // 1-4 Motoröl und Ölfilter: A A A A A A
        MaintenanceItem("oel", "Motoröl und Ölfilter", Action.WECHSELN, Group.MOTOR, "8-3",
            Interval(15000, 12), extreme = Interval(7500, 6),
            extremeCodes = setOf(Condition.A, Condition.C, Condition.D, Condition.E, Condition.F, Condition.H)),
        // 1-5 Kühlmittel Super (blau): erstmals 150 000 km / 96 Monate, danach alle 75 000 km / 48 Monate
        MaintenanceItem("kuehlmittel", "Motorkühlmittel (LLC Super, blau)", Action.WECHSELN, Group.MOTOR, "8-3",
            Interval(75000, 48), first = Interval(150000, 96),
            note = "Stand bei der täglichen Prüfung kontrollieren; anderes Kühlmittel nachgefüllt -> Plan wie grün",
            appliesTo = { it.coolant == Coolant.SUPER_BLAU }),
        // 1-5 Kühlmittel Standard (grün): - - A - - A
        MaintenanceItem("kuehlmittel", "Motorkühlmittel (LLC Standard, grün)", Action.WECHSELN, Group.MOTOR, "8-3",
            Interval(45000, 36), appliesTo = { it.coolant == Coolant.STANDARD_GRUEN }),
        // 1-6 Abgasanlage (ausgenommen Katalysator): - Ü - Ü - Ü
        MaintenanceItem("abgasanlage", "Abgasanlage (ohne Katalysator)", Action.PRUEFEN, Group.MOTOR, "8-3", Interval(30000, 24)),

        // ---- Zündung, S. 8-3 / 8-5
        MaintenanceItem("zuendkerzen", "Zündkerzen (Iridium)", Action.WECHSELN, Group.ZUENDUNG, "8-3",
            Interval(105000, 84), extreme = Interval(30000, 24), extremeCodes = ABCEFH,
            appliesTo = { it.sparkPlugs == SparkPlugs.IRIDIUM }),
        // Nickelkerze: - - A - - A
        MaintenanceItem("zuendkerzen", "Zündkerzen (Nickel)", Action.WECHSELN, Group.ZUENDUNG, "8-3",
            Interval(45000, 36), extreme = Interval(10000, 8), extremeCodes = ABCEFH,
            note = "alle 50 000 km, falls gesetzlich vorgeschrieben",
            appliesTo = { it.sparkPlugs == SparkPlugs.NICKEL }),

        // ---- Kraftstoffanlage, S. 8-3 / 8-6
        // 3-1 Luftfilter (asphaltierte Straße): Ü Ü A Ü Ü A
        MaintenanceItem("luftfilter_pruefen", "Luftfilterelement", Action.PRUEFEN, Group.KRAFTSTOFF, "8-3",
            Interval(15000, 12), extreme = Interval(2500, null), extremeCodes = setOf(Condition.C),
            doneAlsoBy = setOf("luftfilter_wechseln")),
        MaintenanceItem("luftfilter_wechseln", "Luftfilterelement", Action.WECHSELN, Group.KRAFTSTOFF, "8-3",
            Interval(45000, 36), extreme = Interval(30000, 24), extremeCodes = setOf(Condition.C)),
        // 3-2 Kraftstoffleitungen: - Ü - Ü - Ü
        MaintenanceItem("kraftstoffleitungen", "Kraftstoffleitungen", Action.PRUEFEN, Group.KRAFTSTOFF, "8-3", Interval(30000, 24)),
        // 3-4 Kraftstofftank: - - Ü - - Ü
        MaintenanceItem("kraftstofftank", "Kraftstofftank", Action.PRUEFEN, Group.KRAFTSTOFF, "8-3", Interval(45000, 36)),

        // ---- Abgasregelung, S. 8-4
        // 4-1 / 4-2: - - - - - Ü
        MaintenanceItem("kurbelgehaeuse", "Kurbelgehäuse-Entlüftungsventil", Action.PRUEFEN, Group.ABGAS, "8-4", Interval(90000, 72)),
        MaintenanceItem("verdunstung", "Kraftstoffverdunstungsanlage", Action.PRUEFEN, Group.ABGAS, "8-4", Interval(90000, 72)),

        // ---- Bremsen, S. 8-4
        // 5-1 Bremsscheiben und -klötze: Ü Ü Ü Ü Ü Ü
        MaintenanceItem("bremsen_scheiben", "Bremsscheiben und -klötze", Action.PRUEFEN, Group.BREMSEN, "8-4", Interval(15000, 12)),
        // 5-1 Bremstrommeln und -backen (falls vorhanden): - Ü - Ü - Ü
        MaintenanceItem("bremsen_trommeln", "Bremstrommeln und -backen", Action.PRUEFEN, Group.BREMSEN, "8-4", Interval(30000, 24),
            appliesTo = { it.drumBrakes }),
        // 5-2 Bremsleitungen und -schläuche: - Ü - Ü - Ü
        MaintenanceItem("bremsleitungen", "Bremsleitungen und -schläuche", Action.PRUEFEN, Group.BREMSEN, "8-4", Interval(30000, 24)),
        // 5-3 Bremsflüssigkeit: - A - A - A
        MaintenanceItem("bremsfluessigkeit", "Bremsflüssigkeit", Action.WECHSELN, Group.BREMSEN, "8-4", Interval(30000, 24)),

        // ---- Chassis und Karosserie, S. 8-4 / 8-6
        // 6-1 Kupplung: - Ü - Ü - Ü
        MaintenanceItem("kupplung", "Kupplung (Pedal und Flüssigkeitsstand)", Action.PRUEFEN, Group.CHASSIS, "8-4", Interval(30000, 24)),
        // 6-2 Reifen/Räder: Ü Ü Ü Ü Ü Ü
        MaintenanceItem("reifen", "Reifen/Räder", Action.PRUEFEN, Group.CHASSIS, "8-4", Interval(15000, 12)),
        // 6-3 Antriebsachsmanschetten/Gelenkwellen (4WD): - - Ü - - Ü
        MaintenanceItem("manschetten", "Antriebsachsmanschetten", Action.PRUEFEN, Group.CHASSIS, "8-4",
            Interval(45000, 36), extreme = Interval(15000, 12),
            extremeCodes = setOf(Condition.B, Condition.D, Condition.E, Condition.H),
            note = "im Heft \"Antriebsachsmanschetten/Gelenkwellen (4WD)\" – Manschetten hat auch der Frontantrieb"),
        // 6-4 Aufhängung, 6-5 Lenkung: - Ü - Ü - Ü
        MaintenanceItem("aufhaengung", "Aufhängung", Action.PRUEFEN, Group.CHASSIS, "8-4", Interval(30000, 24)),
        MaintenanceItem("lenkung", "Lenkung", Action.PRUEFEN, Group.CHASSIS, "8-4", Interval(30000, 24)),
        // 6-6 Schaltgetriebeöl Original 75W-80: Ü*1 - Ü - - Ü (Ü*1: erste Prüfung schon nach 15 000 km),
        // alle 150 000 km / 120 Monate auswechseln
        MaintenanceItem("getriebeoel_pruefen", "Schaltgetriebeöl", Action.PRUEFEN, Group.CHASSIS, "8-4",
            Interval(45000, 36), extreme = Interval(15000, 12),
            extremeCodes = setOf(Condition.B, Condition.E, Condition.H), doneAlsoBy = setOf("getriebeoel_wechseln"),
            note = "beim Neuwagen zusätzlich einmal nach 15 000 km – beim SX4 längst vorbei, gilt als erledigt",
            appliesTo = { it.gearOil == GearOil.ORIGINAL }),
        MaintenanceItem("getriebeoel_wechseln", "Schaltgetriebeöl (Original 75W-80)", Action.WECHSELN, Group.CHASSIS, "8-4",
            Interval(150000, 120), extreme = Interval(75000, 60),
            extremeCodes = setOf(Condition.B, Condition.E, Condition.H),
            appliesTo = { it.gearOil == GearOil.ORIGINAL }),
        // 6-6 kein Original-Öl: Ü nur erste 15 000 km, dann - - A - - A
        MaintenanceItem("getriebeoel_wechseln", "Schaltgetriebeöl (nicht original)", Action.WECHSELN, Group.CHASSIS, "8-4",
            Interval(45000, 36), extreme = Interval(30000, 24), extremeFirst = Interval(15000, 12),
            extremeCodes = setOf(Condition.B, Condition.E, Condition.H),
            note = "beim Neuwagen nach 15 000 km prüfen – beim SX4 längst vorbei, gilt als erledigt",
            appliesTo = { it.gearOil == GearOil.ANDERES }),
        // Radlager: nur bei extremen Bedingungen, S. 8-6
        MaintenanceItem("radlager", "Radlager", Action.PRUEFEN, Group.CHASSIS, "8-6",
            null, extreme = Interval(15000, 12),
            extremeCodes = setOf(Condition.B, Condition.C, Condition.D, Condition.H)),
        // 6-10 Verriegelungen, Scharniere, Schlösser: - Ü - Ü - Ü
        MaintenanceItem("verriegelungen", "Verriegelungen, Scharniere und Schlösser", Action.PRUEFEN, Group.CHASSIS, "8-4",
            Interval(30000, 24), note = "Zeile auf dem Foto versetzt abgelesen"),
        // 6-11 Filtereinsatz Klimaanlage: - Ü A - Ü A
        MaintenanceItem("klimafilter_pruefen", "Filtereinsatz Klimaanlage", Action.PRUEFEN, Group.CHASSIS, "8-4",
            Interval(30000, 24), doneAlsoBy = setOf("klimafilter_wechseln"),
            note = "häufiger reinigen, wenn der Luftstrom schwächer wird"),
        MaintenanceItem("klimafilter_wechseln", "Filtereinsatz Klimaanlage", Action.WECHSELN, Group.CHASSIS, "8-4",
            Interval(45000, 36), extreme = Interval(45000, 36), extremeCodes = setOf(Condition.C, Condition.D)),

        // ---- Gesetzlich
        MaintenanceItem("hu", "Hauptuntersuchung mit AU (TÜV)", Action.PRUEFEN, Group.GESETZ, null,
            Interval(null, 24), first = Interval(null, 36), source = Source.GESETZ),
    )

    /**
     * Einmalige Neuwagen-Prüfungen nach 15 000 km / 12 Monaten (Bordbuch S. 8-4): 5-4 Handbremse "Ü - - - - -",
     * 6-6 Schaltgetriebeöl "Ü*1" (original) bzw. "Ü" vor dem ersten Wechsel (nicht original).
     */
    val newCarChecks: List<OneTimeCheck> = listOf(
        OneTimeCheck("Handbremse", Action.PRUEFEN, Group.BREMSEN, "8-4", Interval(15000, 12)),
        OneTimeCheck("Schaltgetriebeöl", Action.PRUEFEN, Group.CHASSIS, "8-4", Interval(15000, 12)),
    )

    fun newCarChecksFor(book: MaintenanceBook): List<OneTimeCheck> = newCarChecks.filter { it.appliesTo(book) }

    /** "Einmalig beim Neuwagen nach 15.000 km oder 1 Jahr (Bordbuch S. 8-4): Handbremse prüfen, … – gilt als erledigt." */
    fun newCarText(book: MaintenanceBook): String {
        val checks = newCarChecksFor(book)
        if (checks.isEmpty()) return ""
        val after = checks.first().after
        return "Einmalig beim Neuwagen nach ${intervalWords(after)} (Bordbuch S. ${checks.map { it.page }.distinct().joinToString()}): " +
            checks.joinToString(", ") { it.title } + " – liegt lange zurück, gilt als erledigt."
    }

    /** Für diesen Wagen geltende Definitionen (eine je ID). */
    fun forBook(book: MaintenanceBook): List<MaintenanceItem> = all.filter { it.appliesTo(book) }

    fun byId(id: String, book: MaintenanceBook): MaintenanceItem? = forBook(book).firstOrNull { it.id == id }

    /** Alle IDs (für Auswahllisten), in Plan-Reihenfolge, ohne Doppelte. */
    val ids: List<String> get() = all.map { it.id }.distinct()
}

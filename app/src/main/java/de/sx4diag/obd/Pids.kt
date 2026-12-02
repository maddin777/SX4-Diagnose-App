package de.sx4diag.obd

/**
 * Ein umgerechneter Wert, z. B. "Kühlmitteltemperatur 88 °C". Zustandswerte (z. B. Regelkreis) tragen
 * zusätzlich [text] mit der Deutung; [value] ist dann der Rohcode.
 */
data class Reading(val label: String, val value: Double, val unit: String, val decimals: Int = 0, val text: String? = null) {
    fun formatted(): String = text ?: (
        String.format(java.util.Locale.GERMANY, "%.${decimals}f", value) + if (unit.isEmpty()) "" else " $unit"
        )
}

/** Eine Spalte eines PIDs (für die CSV-Kopfzeile); entspricht dem [Reading.label] und der [Reading.unit]. */
data class PidColumn(val label: String, val unit: String)

/**
 * Mode-01-PID nach SAE J1979: Name, Anzahl Datenbytes, alle möglichen Spalten (fest, auch wenn ein Wert mal
 * fehlt, z. B. Kurzzeit-Korrektur einer Sonde ohne Regelung), Umrechnung.
 */
class PidDef(val pid: Int, val name: String, val bytes: Int, val columns: List<PidColumn>, val decode: (IntArray) -> List<Reading>)

/** Ausgelesener PID-Wert (aus Mode 01 oder Mode 02). */
data class PidValue(val pid: Int, val name: String, val readings: List<Reading>)

/**
 * Umrechnung der Live-Werte (Mode 01) nach SAE J1979 / ISO 15031-5.
 * Angezeigt wird später nur, was das Fahrzeug in den Bitmasken 0100/0120/... als unterstützt meldet.
 */
object Pids {

    private fun one(pid: Int, name: String, unit: String, bytes: Int, decimals: Int = 0, f: (IntArray) -> Double) =
        PidDef(pid, name, bytes, listOf(PidColumn(name, unit))) { d -> listOf(Reading(name, f(d), unit, decimals)) }

    private fun trim(a: Int) = (a - 128) * 100.0 / 128.0

    private fun o2(pid: Int): PidDef {
        val i = pid - 0x14
        val name = "Lambdasonde Bank ${i / 4 + 1} Sonde ${i % 4 + 1}"
        return PidDef(pid, name, 2, listOf(PidColumn("$name Spannung", "V"), PidColumn("$name Kurzzeit-Korrektur", "%"))) { d ->
            val volts = Reading("$name Spannung", d[0] / 200.0, "V", 3)
            // B = FF: Sonde wird nicht für die Gemischregelung genutzt (z. B. Sonde hinter dem Katalysator)
            if (d[1] == 0xFF) listOf(volts) else listOf(volts, Reading("$name Kurzzeit-Korrektur", trim(d[1]), "%", 1))
        }
    }

    const val LAMBDA_LABEL = "Lambda Bank 1 Sonde 1"

    /** Prozent aus einem Byte (A * 100 / 255). */
    private fun percent(pid: Int, name: String) = one(pid, name, "%", 1, 1) { it[0] * 100.0 / 255.0 }

    /**
     * PID 03 Kraftstoffsystem 1, Byte A (SAE J1979): genau ein Bit gesetzt. Byte B (System 2) hat der SX4 nicht.
     */
    fun fuelSystemText(a: Int): String = when (a) {
        0x00 -> "kein Status (Motor aus?)"
        0x01 -> "ungeregelt – Kaltstart/Warmlauf"
        0x02 -> "geregelt – warm, Lambdaregelung aktiv"
        0x04 -> "ungeregelt – Schub (Einspritzung aus) oder Volllast"
        0x08 -> "ungeregelt – Fehler, Fehlerspeicher lesen"
        0x10 -> "geregelt, aber Sondenfehler – Fehlerspeicher lesen"
        else -> "unbekannt (%02X)".format(a)
    }

    val all: Map<Int, PidDef> = listOf(
        // J1979: 2 Bytes (System 1 und 2); gelesen wird nur Byte A, deshalb reicht auch eine verkürzte Antwort
        PidDef(0x03, "Regelkreisstatus", 1, listOf(PidColumn("Regelkreisstatus", ""))) { d ->
            listOf(Reading("Regelkreisstatus", d[0].toDouble(), "", 0, fuelSystemText(d[0])))
        },
        one(0x04, "Motorlast (berechnet)", "%", 1, 1) { it[0] * 100.0 / 255.0 },
        one(0x05, "Kühlmitteltemperatur", "°C", 1) { it[0] - 40.0 },
        one(0x06, "Kurzzeit-Gemischkorrektur Bank 1", "%", 1, 1) { trim(it[0]) },
        one(0x07, "Langzeit-Gemischkorrektur Bank 1", "%", 1, 1) { trim(it[0]) },
        one(0x08, "Kurzzeit-Gemischkorrektur Bank 2", "%", 1, 1) { trim(it[0]) },
        one(0x09, "Langzeit-Gemischkorrektur Bank 2", "%", 1, 1) { trim(it[0]) },
        one(0x0B, "Saugrohrdruck", "kPa", 1) { it[0].toDouble() },
        one(0x0C, "Drehzahl", "1/min", 2) { (it[0] * 256 + it[1]) / 4.0 },
        one(0x0D, "Geschwindigkeit", "km/h", 1) { it[0].toDouble() },
        one(0x0E, "Zündzeitpunkt", "° v. OT", 1, 1) { it[0] / 2.0 - 64.0 },
        one(0x0F, "Ansauglufttemperatur", "°C", 1) { it[0] - 40.0 },
        one(0x10, "Luftmasse", "g/s", 2, 2) { (it[0] * 256 + it[1]) / 100.0 },
        one(0x11, "Drosselklappe", "%", 1, 1) { it[0] * 100.0 / 255.0 },
        o2(0x14), o2(0x15), o2(0x16), o2(0x17), o2(0x18), o2(0x19), o2(0x1A), o2(0x1B),
        one(0x1F, "Laufzeit seit Motorstart", "s", 2) { (it[0] * 256 + it[1]).toDouble() },
        one(0x21, "Strecke mit Motorkontrollleuchte", "km", 2) { (it[0] * 256 + it[1]).toDouble() },
        one(0x2F, "Tankfüllstand", "%", 1, 1) { it[0] * 100.0 / 255.0 },
        // 30/31: zeigen nach einem Fehlerlöschen, wie weit die Prüfprogramme (AU-Bereitschaft) wieder sind
        one(0x30, "Warmlaufzyklen seit Fehlerlöschen", "", 1) { it[0].toDouble() },
        one(0x31, "Strecke seit Fehlerlöschen", "km", 2) { (it[0] * 256 + it[1]).toDouble() },
        one(0x33, "Luftdruck (Umgebung)", "kPa", 1) { it[0].toDouble() },
        // Breitband-Lambdasonde (beim SX4 M16A die Sonde vor dem Katalysator): Lambda und Pumpstrom
        PidDef(
            0x34, "Lambdasonde Bank 1 Sonde 1 (Breitband)", 4,
            listOf(PidColumn(LAMBDA_LABEL, ""), PidColumn("Sondenstrom Bank 1 Sonde 1", "mA")),
        ) { d ->
            listOf(
                Reading(LAMBDA_LABEL, (d[0] * 256 + d[1]) * 2.0 / 65536.0, "", 3),
                Reading("Sondenstrom Bank 1 Sonde 1", (d[2] * 256 + d[3]) / 256.0 - 128.0, "mA", 2),
            )
        },
        percent(0x2E, "Tankentlüftung (Soll)"),
        one(0x42, "Steuergerätespannung", "V", 2, 2) { (it[0] * 256 + it[1]) / 1000.0 },
        one(0x43, "Motorlast (absolut)", "%", 2, 1) { (it[0] * 256 + it[1]) * 100.0 / 255.0 },
        percent(0x45, "Drosselklappe (relativ)"),
        percent(0x47, "Drosselklappe B (absolut)"),
        percent(0x49, "Gaspedal D"),
        percent(0x4A, "Gaspedal E"),
        percent(0x4C, "Drosselklappe (Soll)"),
        one(0x46, "Umgebungstemperatur", "°C", 1) { it[0] - 40.0 },
    ).associateBy { it.pid }

    /** Umrechnen; `null` bei unbekanntem PID oder zu wenig Datenbytes. */
    fun decode(pid: Int, data: IntArray): PidValue? {
        val def = all[pid] ?: return null
        if (data.size < def.bytes) return null
        return PidValue(pid, def.name, def.decode(data))
    }

    /**
     * Bitmaske einer 0x00/0x20/0x40/...-Antwort: Byte A Bit 7 = PID base+1 ... Byte D Bit 0 = PID base+0x20.
     */
    fun supportedFromMask(base: Int, mask: IntArray): Set<Int> {
        val out = mutableSetOf<Int>()
        for (i in 0 until 32) {
            if ((mask[i / 8] shr (7 - i % 8)) and 1 == 1) out += base + i + 1
        }
        return out
    }

    /** Gegenstück zu [supportedFromMask] (für den Simulator). */
    fun maskFor(base: Int, supported: Set<Int>): IntArray {
        val m = IntArray(4)
        for (i in 0 until 32) {
            if (base + i + 1 in supported) m[i / 8] = m[i / 8] or (1 shl (7 - i % 8))
        }
        return m
    }
}

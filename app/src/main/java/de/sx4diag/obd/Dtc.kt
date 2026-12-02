package de.sx4diag.obd

/**
 * Fehlercode nach SAE J2012 / ISO 15031-6, z. B. "P0301".
 * [ecus]: Steuergeräte, die ihn gemeldet haben ("7E8").
 */
data class Dtc(val code: String, val ecus: List<String> = emptyList()) {

    /** SAE-genormt (P0/P2/…) oder herstellerspezifisch (P1/P3…, hier Suzuki). */
    val generic: Boolean
        get() = when (code[0]) {
            'P' -> code[1] == '0' || code[1] == '2' || (code[1] == '3' && code[2] >= '4')
            else -> code[1] == '0' || code[1] == '3'
        }

    /** Einordnung allein aus der Codestruktur (keine Klartextliste). */
    val category: String
        get() {
            val area = when (code[0]) {
                'P' -> powertrain()
                'C' -> "Fahrwerk"
                'B' -> "Karosserie"
                else -> "Netzwerk / Kommunikation"
            }
            return area + if (generic) "" else " (herstellerspezifisch)"
        }

    private fun powertrain(): String {
        if (code[1] == '3') return "Antrieb"
        return when (code[2]) {
            '0' -> "Kraftstoff- und Luftmessung, Sekundärluft"
            '1' -> "Kraftstoff- und Luftmessung"
            '2' -> "Kraftstoff- und Luftmessung (Einspritzung)"
            '3' -> "Zündsystem oder Zündaussetzer"
            '4' -> "Zusätzliche Abgasüberwachung (Katalysator, AGR, Tankentlüftung)"
            '5' -> "Geschwindigkeit, Leerlaufregelung, Zusatzeingänge"
            '6' -> "Steuergerät und Ausgänge"
            '7', '8', '9' -> "Getriebe"
            else -> "Antrieb"
        }
    }

    companion object {
        /** Zwei Bytes -> "P0301". Oberste 2 Bits = Buchstabe, nächste 2 = erste Ziffer, dann drei Hex-Ziffern. */
        fun decode(a: Int, b: Int, ecu: String? = null): Dtc {
            val letter = "PCBU"[(a shr 6) and 3]
            val code = letter.toString() + ((a shr 4) and 3) + "%X".format(a and 0x0F) + "%02X".format(b)
            return Dtc(code, listOfNotNull(ecu))
        }
    }
}

enum class DtcKind(val mode: Int, val title: String) {
    STORED(0x03, "gespeichert"),
    PENDING(0x07, "anstehend (noch nicht bestätigt)"),
    PERMANENT(0x0A, "permanent"),
}

/** Fehlerspeicher einer Art. [answered] = false: kein Steuergerät hat geantwortet (Dienst nicht unterstützt). */
data class DtcReadout(val kind: DtcKind, val dtcs: List<Dtc>, val answered: Boolean = true)

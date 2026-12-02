package de.sx4diag.elm

/** Fehlermeldungen des ELM327 (Datenblatt, Abschnitt "Messages and Error Codes") plus eigene Zeitüberschreitung. */
enum class ElmError(val text: String) {
    NO_DATA("Keine Antwort vom Fahrzeug (NO DATA)"),
    UNABLE_TO_CONNECT("Keine Verbindung zum Fahrzeug (UNABLE TO CONNECT) – Zündung an?"),
    CAN_ERROR("CAN-Fehler (CAN ERROR) – falsches Protokoll oder Leitungsproblem"),
    BUS_INIT_ERROR("Bus-Initialisierung fehlgeschlagen (BUS INIT: ERROR)"),
    BUS_ERROR("Busfehler (BUS ERROR)"),
    BUS_BUSY("Bus belegt (BUS BUSY)"),
    FB_ERROR("Rückkopplungsfehler (FB ERROR)"),
    DATA_ERROR("Fehlerhafte Daten (DATA ERROR)"),
    BUFFER_FULL("Puffer des Adapters voll (BUFFER FULL)"),
    STOPPED("Vorgang abgebrochen (STOPPED)"),
    UNKNOWN_COMMAND("Befehl unbekannt (?)"),
    ACT_ALERT("Adapter geht in Ruhe (ACT ALERT)"),
    LV_RESET("Unterspannung, Adapter neu gestartet (LV RESET)"),
    TIMEOUT("Zeitüberschreitung – Adapter antwortet nicht"),
}

/** Abweichungen vom Datenblatt, wie sie billige Nachbauten zeigen. Werden beobachtet, nicht vorausgesetzt. */
enum class ElmQuirk(val text: String) {
    ECHO_DESPITE_E0("Echo trotz ATE0"),
    SPACES_DESPITE_S0("Leerzeichen trotz ATS0"),
    LINEFEEDS_DESPITE_L0("Zeilenvorschub trotz ATL0"),
    BLANK_LINES("zusätzliche Leerzeilen"),
    GARBAGE("unlesbare Zeichen in der Antwort"),
    REJECTED_AT("AT-Befehle abgelehnt (?)"),
}

sealed class ElmResponse {
    abstract val lines: List<String>

    /** Antwortzeilen ohne Echo, ohne "SEARCHING..." und ohne Leerzeilen. */
    data class Ok(override val lines: List<String>) : ElmResponse()

    data class Error(val kind: ElmError, override val lines: List<String>) : ElmResponse()
}

/** Zusammengesetzte Antwort eines Steuergeräts: [ecu] = Kopfzeile ("7E8", "18DAF110") bzw. Adresse ("10"). */
class EcuMessage(val ecu: String, val data: ByteArray) {
    val hex: String get() = data.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
    override fun toString() = "$ecu: $hex"
    override fun equals(other: Any?) = other is EcuMessage && other.ecu == ecu && other.data.contentEquals(data)
    override fun hashCode() = ecu.hashCode() * 31 + data.contentHashCode()
}

sealed class ObdResult {
    /** [problems]: verworfene oder unvollständige Rahmen (stehen auch im Log). */
    data class Ok(val messages: List<EcuMessage>, val problems: List<String> = emptyList()) : ObdResult()

    data class Error(val kind: ElmError, val lines: List<String>) : ObdResult()
}

enum class ProtocolFamily { CAN_11, CAN_29, LEGACY }

object ObdProtocols {
    fun name(n: Int?): String = when (n) {
        1 -> "SAE J1850 PWM"
        2 -> "SAE J1850 VPW"
        3 -> "ISO 9141-2"
        4 -> "ISO 14230-4 KWP (5-Baud-Init)"
        5 -> "ISO 14230-4 KWP (schnelle Init)"
        6 -> "ISO 15765-4 CAN (11 Bit, 500 kBit/s)"
        7 -> "ISO 15765-4 CAN (29 Bit, 500 kBit/s)"
        8 -> "ISO 15765-4 CAN (11 Bit, 250 kBit/s)"
        9 -> "ISO 15765-4 CAN (29 Bit, 250 kBit/s)"
        null -> "noch nicht ermittelt"
        else -> "Protokoll $n"
    }

    /** Kurzform für die Titelleiste. */
    fun shortName(n: Int?): String = when (n) {
        1 -> "J1850 PWM"
        2 -> "J1850 VPW"
        3 -> "ISO 9141"
        4, 5 -> "KWP2000"
        6 -> "CAN 11 Bit/500k"
        7 -> "CAN 29 Bit/500k"
        8 -> "CAN 11 Bit/250k"
        9 -> "CAN 29 Bit/250k"
        else -> name(n)
    }

    fun family(n: Int?): ProtocolFamily? = when (n) {
        6, 8 -> ProtocolFamily.CAN_11
        7, 9 -> ProtocolFamily.CAN_29
        1, 2, 3, 4, 5 -> ProtocolFamily.LEGACY
        else -> null
    }

    /** Antwort auf ATDPN: "A6" (automatisch gefunden) oder "6". */
    fun parseDpn(line: String): Int? {
        val s = line.trim().uppercase().removePrefix("A")
        if (s.length != 1) return null
        return s.toIntOrNull(16)?.takeIf { it in 1..12 }
    }
}

/**
 * Bestätigung des Nutzers zum Fehlerlöschen (Mode 04). Ohne sie sendet [Elm327] nie "04".
 * Einmal verwendbar; anzulegen nur aus dem Rückfrage-Dialog der App, nachdem die Warnung zum
 * AU-Bereitschaftsstatus angezeigt und bestätigt wurde.
 */
class ClearDtcConfirmation private constructor() {
    private var used = false

    internal fun consume() {
        check(!used) { "Bestätigung zum Fehlerlöschen wurde schon verwendet" }
        used = true
    }

    companion object {
        fun confirmedByUser(auWarningAcknowledged: Boolean): ClearDtcConfirmation {
            require(auWarningAcknowledged) { "Fehler löschen nur nach bestätigter Warnung zum AU-Bereitschaftsstatus" }
            return ClearDtcConfirmation()
        }
    }
}

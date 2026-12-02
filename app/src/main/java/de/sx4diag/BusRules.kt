package de.sx4diag

import de.sx4diag.elm.ElmError
import java.io.IOException

enum class ConnState { DISCONNECTED, CONNECTING, CONNECTED }

/** Der Adapter antwortet nicht mehr sinnvoll (Zeitüberschreitung, Neustart) – Verbindung neu aufbauen. */
class AdapterLostException(message: String) : IOException(message)

/**
 * Regeln für Bus-Zugriffe und Fehlerbehandlung im [DiagViewModel], ohne Android testbar.
 */
object BusRules {

    enum class FailAction {
        /** Fahrzeug oder Steuergerät lehnt nur diese Anfrage ab; Adapter-Verbindung bleibt. */
        KEEP_CONNECTION,

        /** Trennen, FEHLER-Zeile ins Protokoll, Meldung anzeigen. */
        DISCONNECT,

        /** Schon getrennt: Folgefehler der alten Sitzung, nichts mehr tun. */
        IGNORE,
    }

    /**
     * Fehlermeldungen des ELM327: Nur wenn der Adapter selbst nicht mehr mitspielt, wird getrennt.
     * NO DATA, '?', UNABLE TO CONNECT (Zündung aus) usw. betreffen das Fahrzeug bzw. die Anfrage.
     */
    fun elmErrorAction(error: ElmError?, connection: ConnState): FailAction = when {
        connection == ConnState.DISCONNECTED -> FailAction.IGNORE
        error in ADAPTER_GONE -> FailAction.DISCONNECT
        else -> FailAction.KEEP_CONNECTION
    }

    /** Ausnahmen (Bluetooth weg, Adapter stumm): immer trennen, außer es ist schon getrennt. */
    fun failAction(e: Exception, connection: ConnState): FailAction =
        if (connection == ConnState.DISCONNECTED) FailAction.IGNORE else FailAction.DISCONNECT

    /** Fehler beim Adapter selbst – Einstellungen (ATH1 …) sind weg oder er reagiert nicht mehr. */
    val ADAPTER_GONE = setOf(ElmError.TIMEOUT, ElmError.LV_RESET, ElmError.ACT_ALERT, ElmError.BUFFER_FULL)

    /** Einzelaktion (Fahrzeug lesen, Fehler lesen, Selbsttest …) nur bei stehender Verbindung, ohne Live-Abfrage und ohne laufende Aktion. */
    fun canStartAction(connection: ConnState, busy: String?, live: Boolean): Boolean =
        connection == ConnState.CONNECTED && busy == null && !live

    /** Live-Abfrage: verbunden, keine Einzelaktion, Fahrzeug erreicht, mindestens ein lesbarer PID. */
    fun canStartLive(connection: ConnState, busy: String?, live: Boolean, livePids: Set<Int>): Boolean =
        canStartAction(connection, busy, live) && livePids.isNotEmpty()

    fun userMessage(e: Exception): String = when (e) {
        is AdapterLostException -> "${e.message} – Verbindung getrennt. Adapter steckt? Neu verbinden."
        else -> e.message ?: e.toString()
    }
}

package de.sx4diag

import de.sx4diag.core.Clock
import de.sx4diag.core.TraceLog
import de.sx4diag.elm.AdapterCheck
import de.sx4diag.elm.ClearDtcConfirmation
import de.sx4diag.elm.Elm327
import de.sx4diag.elm.ElmError
import de.sx4diag.elm.ElmQuirk
import de.sx4diag.elm.ElmTransport
import de.sx4diag.elm.ObdProtocols
import de.sx4diag.obd.DtcKind
import de.sx4diag.obd.DtcReadout
import de.sx4diag.obd.FreezeFrame
import de.sx4diag.obd.ObdAnswer
import de.sx4diag.obd.ObdClient
import de.sx4diag.obd.PidValue
import de.sx4diag.obd.Pids
import de.sx4diag.obd.Readiness
import java.io.Closeable
import java.io.IOException

data class AdapterInfo(
    val description: String,
    val version: String?,
    val quirks: Set<ElmQuirk>,
    val rejected: Set<String>,
)

data class VehicleInfo(
    /** Fahrzeug hat auf 0100 geantwortet. */
    val reachable: Boolean,
    val error: String? = null,
    val protocol: Int? = null,
    val vin: String? = null,
    val vinError: String? = null,
    /** Vom Wagen gemeldete Mode-01-PIDs. */
    val supportedPids: Set<Int> = emptySet(),
    val readiness: Readiness? = null,
    val readinessError: String? = null,
) {
    val protocolName: String get() = ObdProtocols.name(protocol)

    /** PIDs, die der Wagen meldet und die App umrechnen kann – nur diese erscheinen bei den Werten. */
    val livePids: Set<Int> get() = Pids.all.keys.filter { it in supportedPids }.toSortedSet()
}

data class FaultInfo(
    val stored: DtcReadout?,
    val pending: DtcReadout?,
    val permanent: DtcReadout?,
    val freezeFrame: FreezeFrame?,
    val readiness: Readiness?,
    /** Teilfehler (z. B. Freeze Frame nicht lesbar), der Rest ist trotzdem gültig. */
    val errors: List<String>,
)

/** Ein Live-Wert: umgerechnet oder mit Grund, warum nicht. */
data class LiveValue(val pid: Int, val value: PidValue?, val error: String?)

/**
 * Eine Diagnosesitzung über einen Adapter (Bluetooth oder Simulation). Bündelt die Abläufe, die
 * die App braucht; ohne Android und ohne Threads, damit sie gegen den Simulator testbar ist.
 * Alle Methoden blockieren und gehören in den Bus-Thread.
 *
 * Fehler, die zeigen, dass der Adapter nicht mehr mitspielt (Zeitüberschreitung, Neustart),
 * werden als [AdapterLostException] geworfen; alles andere steht im Ergebnis.
 */
class DiagSession(val transport: ElmTransport, clock: Clock, private val log: TraceLog) : Closeable {

    val elm = Elm327(transport, clock, log)
    val obd = ObdClient(elm)

    /** Init-Folge; wirft IOException, wenn der Adapter nicht taugt oder stumm ist. */
    fun open(): AdapterInfo {
        val r = elm.init()
        if (!r.ok) throw IOException(r.message)
        return adapterInfo()
    }

    fun adapterInfo() = AdapterInfo(transport.description, elm.version, elm.quirks.toSet(), elm.rejectedCommands.toSet())

    /** Unterstützte PIDs, Protokoll, Fahrgestellnummer, Bereitschaft. Fahrzeug nicht erreichbar ist kein Abbruch. */
    fun readVehicle(): VehicleInfo {
        val supported = when (val s = check(obd.supportedPids())) {
            is ObdAnswer.Fail -> return VehicleInfo(reachable = false, error = s.message + hint(s))
            is ObdAnswer.Ok -> s.value
        }
        val vin = check(obd.vin())
        val readiness = if (0x01 in supported) check(obd.readiness()) else ObdAnswer.Fail("PID 01 nicht unterstützt")
        val info = VehicleInfo(
            reachable = true,
            protocol = elm.protocolNumber,
            vin = vin.valueOrNull(),
            vinError = (vin as? ObdAnswer.Fail)?.let {
                // Der SX4 beantwortet 0902 gar nicht (Mitschnitt 02.12.2026) – kein Fehler, sondern nicht vorhanden
                if (it.error == ElmError.NO_DATA) "vom Fahrzeug nicht geliefert (Mode 09 nicht unterstützt)" else it.message
            },
            supportedPids = supported,
            readiness = readiness.valueOrNull(),
            readinessError = (readiness as? ObdAnswer.Fail)?.message,
        )
        log.log("Fahrzeug: ${info.protocolName}, VIN ${info.vin ?: "-"}, ${supported.size} PIDs")
        return info
    }

    /** Gespeicherte, anstehende und permanente Fehler, Freeze Frame und Bereitschaft. Liest nur. */
    fun readFaults(): FaultInfo {
        val errors = mutableListOf<String>()
        fun readout(kind: DtcKind): DtcReadout? = when (val a = check(obd.readDtcs(kind))) {
            is ObdAnswer.Ok -> a.value
            is ObdAnswer.Fail -> {
                errors += "${kind.title}: ${a.message}"
                null
            }
        }
        val stored = readout(DtcKind.STORED)
        val pending = readout(DtcKind.PENDING)
        val permanent = readout(DtcKind.PERMANENT)
        val ff = when (val a = check(obd.freezeFrame())) {
            is ObdAnswer.Ok -> a.value
            is ObdAnswer.Fail -> {
                errors += "Freeze Frame: ${a.message}"
                null
            }
        }
        val rd = when (val a = check(obd.readiness())) {
            is ObdAnswer.Ok -> a.value
            is ObdAnswer.Fail -> {
                errors += "Bereitschaft: ${a.message}"
                null
            }
        }
        return FaultInfo(stored, pending, permanent, ff, rd, errors)
    }

    /** [readFaults] mit Zusammenfassung im Trace-Log (Fehlerscan bei Start/Ende einer Aufnahme). Liest nur. */
    fun scanFaults(phase: String): FaultInfo =
        readFaults().also { f -> de.sx4diag.rec.FaultScanReport.logLines(phase, f).forEach(log::log) }

    /**
     * Mode 04 mit Bestätigung des Nutzers (Rückfrage-Dialog mit AU-Warnung), danach neu lesen.
     * @return Fehlermeldung oder `null` bei Erfolg, dazu der neue Stand.
     */
    fun clearFaults(confirmation: ClearDtcConfirmation): Pair<String?, FaultInfo> {
        val r = check(obd.clearDtcs(confirmation))
        val error = (r as? ObdAnswer.Fail)?.message
        log.log(if (error == null) "Fehlerspeicher gelöscht" else "Löschen fehlgeschlagen: $error")
        return error to readFaults()
    }

    fun readLive(pids: Set<Int>): List<LiveValue> = obd.readLive(pids).map { (pid, a) ->
        when (val c = check(a)) {
            is ObdAnswer.Ok -> LiveValue(pid, c.value, null)
            is ObdAnswer.Fail -> LiveValue(pid, null, c.message)
        }
    }

    /** Adapter-Selbsttest; am Ende ist der Adapter wieder initialisiert. */
    fun adapterCheck(): AdapterCheck.Report = AdapterCheck(elm).run()

    override fun close() {
        try {
            transport.close()
        } catch (_: Exception) {
        }
    }

    private fun <T> check(a: ObdAnswer<T>): ObdAnswer<T> {
        if (a is ObdAnswer.Fail && a.error in BusRules.ADAPTER_GONE) throw AdapterLostException(a.message)
        return a
    }

    private fun hint(f: ObdAnswer.Fail): String = when (f.error) {
        de.sx4diag.elm.ElmError.UNABLE_TO_CONNECT, de.sx4diag.elm.ElmError.NO_DATA,
        de.sx4diag.elm.ElmError.BUS_INIT_ERROR, de.sx4diag.elm.ElmError.CAN_ERROR ->
            " – Zündung einschalten und \"Fahrzeug lesen\" tippen."
        else -> ""
    }
}

package de.sx4diag.obd

import de.sx4diag.elm.ClearDtcConfirmation
import de.sx4diag.elm.EcuMessage
import de.sx4diag.elm.Elm327
import de.sx4diag.elm.ElmError
import de.sx4diag.elm.ObdProtocols
import de.sx4diag.elm.ObdResult
import de.sx4diag.elm.ProtocolFamily

/** Ergebnis eines OBD-Dienstes: Wert oder verständliche Fehlermeldung. */
sealed class ObdAnswer<out T> {
    data class Ok<T>(val value: T) : ObdAnswer<T>()
    data class Fail(val message: String, val error: ElmError? = null) : ObdAnswer<Nothing>()

    fun valueOrNull(): T? = (this as? Ok<T>)?.value
}

/** Freeze Frame (Mode 02, Rahmen 0): Werte zum Zeitpunkt, als [dtc] gespeichert wurde. */
data class FreezeFrame(val dtc: Dtc?, val values: List<PidValue>)

/**
 * OBD-II-Dienste nach SAE J1979 über den ELM327. Antwortet mehr als ein Steuergerät, werden
 * Bitmasken und Fehler zusammengeführt; Einzelwerte kommen bevorzugt vom Motorsteuergerät (7E8).
 */
class ObdClient(private val elm: Elm327) {

    // ---------------------------------------------------------------- unterstützte PIDs

    /** Unterstützte Mode-01-PIDs aus 0100, 0120, 0140, 0160 … (Kette über das jeweils letzte Bit). */
    fun supportedPids(): ObdAnswer<Set<Int>> = supported(mode = 0x01, frame = false)

    /** Im Freeze Frame (Mode 02) gespeicherte PIDs. */
    fun supportedFreezeFramePids(): ObdAnswer<Set<Int>> = supported(mode = 0x02, frame = true)

    private fun supported(mode: Int, frame: Boolean): ObdAnswer<Set<Int>> {
        val result = mutableSetOf<Int>()
        var base = 0x00
        while (true) {
            val req = "%02X%02X".format(mode, base) + if (frame) "00" else ""
            val skip = if (frame) 3 else 2
            val msgs = when (val q = query(req, mode)) {
                is ObdAnswer.Fail -> if (base == 0) return q else break
                is ObdAnswer.Ok -> q.value
            }
            for (m in msgs) {
                val d = m.ints()
                if (d.size >= skip + 4 && d[1] == base) {
                    result += Pids.supportedFromMask(base, d.copyOfRange(skip, skip + 4))
                }
            }
            if (base + 0x20 !in result || base >= 0xE0) break
            base += 0x20
        }
        // Die "weitere PIDs"-Bits sind keine Messwerte
        return ObdAnswer.Ok(result.filter { it % 0x20 != 0 }.toSet())
    }

    // ---------------------------------------------------------------- Live-Werte

    fun readPid(pid: Int): ObdAnswer<PidValue> {
        val msgs = when (val q = query("01%02X".format(pid), 0x01)) {
            is ObdAnswer.Fail -> return q
            is ObdAnswer.Ok -> q.value
        }
        val m = preferEngine(msgs.filter { it.ints().getOrNull(1) == pid })
            ?: return ObdAnswer.Fail("Keine Antwort auf PID %02X".format(pid))
        val v = Pids.decode(pid, m.ints().copyOfRange(2, m.data.size))
            ?: return ObdAnswer.Fail("PID %02X: unbekannt oder zu kurz (${m.hex})".format(pid))
        return ObdAnswer.Ok(v)
    }

    /**
     * Liest die Live-Werte, die das Fahrzeug unterstützt UND die die App umrechnen kann.
     * Nicht unterstützte PIDs werden gar nicht erst angefragt.
     */
    fun readLive(supported: Set<Int>): List<Pair<Int, ObdAnswer<PidValue>>> =
        Pids.all.keys.filter { it in supported }.sorted().map { it to readPid(it) }

    // ---------------------------------------------------------------- Fehler, Bereitschaft

    fun readDtcs(kind: DtcKind): ObdAnswer<DtcReadout> {
        val msgs = when (val q = query("%02X".format(kind.mode), kind.mode)) {
            is ObdAnswer.Fail -> return if (q.error == ElmError.NO_DATA) ObdAnswer.Ok(DtcReadout(kind, emptyList(), answered = false)) else q
            is ObdAnswer.Ok -> q.value
        }
        val can = when (ObdProtocols.family(elm.protocolNumber)) {
            ProtocolFamily.CAN_11, ProtocolFamily.CAN_29 -> true
            ProtocolFamily.LEGACY -> false
            null -> null
        }
        val found = LinkedHashMap<String, MutableList<String>>()
        for (m in msgs) {
            val d = m.ints()
            // CAN: 43 <Anzahl> <Paare>; K-Line/J1850: 43 <3 Paare, mit 0000 aufgefüllt> je Zeile
            val withCount = can ?: (d.size >= 2 && (d.size - 2) % 2 == 0 && d[1] == (d.size - 2) / 2)
            val start = if (withCount) 2 else 1
            var i = start
            while (i + 1 < d.size) {
                if (d[i] != 0 || d[i + 1] != 0) {
                    val dtc = Dtc.decode(d[i], d[i + 1])
                    found.getOrPut(dtc.code) { mutableListOf() }.let { if (m.ecu !in it) it += m.ecu }
                }
                i += 2
            }
        }
        return ObdAnswer.Ok(DtcReadout(kind, found.map { (code, ecus) -> Dtc(code, ecus) }))
    }

    fun readiness(): ObdAnswer<Readiness> {
        val msgs = when (val q = query("0101", 0x01)) {
            is ObdAnswer.Fail -> return q
            is ObdAnswer.Ok -> q.value
        }
        val m = preferEngine(msgs.filter { it.ints().getOrNull(1) == 0x01 && it.data.size >= 6 })
            ?: return ObdAnswer.Fail("PID 01: keine verwertbare Antwort")
        val d = m.ints()
        return ObdAnswer.Ok(Readiness.decode(d[2], d[3], d[4], d[5]))
    }

    // ---------------------------------------------------------------- Freeze Frame

    /** Mode 02, Rahmen 0: auslösender Fehler (PID 02) und alle gespeicherten, umrechenbaren Werte. */
    fun freezeFrame(): ObdAnswer<FreezeFrame> {
        val pids = when (val s = supportedFreezeFramePids()) {
            is ObdAnswer.Fail -> return s
            is ObdAnswer.Ok -> s.value
        }
        var dtc: Dtc? = null
        if (0x02 in pids) {
            val m = (query("020200", 0x02) as? ObdAnswer.Ok)?.value
                ?.let { ms -> preferEngine(ms.filter { it.ints().getOrNull(1) == 0x02 && it.data.size >= 5 }) }
            if (m != null) {
                val d = m.ints()
                if (d[3] != 0 || d[4] != 0) dtc = Dtc.decode(d[3], d[4], m.ecu)
            }
        }
        if (dtc == null) return ObdAnswer.Ok(FreezeFrame(null, emptyList()))
        val values = mutableListOf<PidValue>()
        for (pid in Pids.all.keys.filter { it in pids }.sorted()) {
            val msgs = (query("02%02X00".format(pid), 0x02) as? ObdAnswer.Ok)?.value ?: continue
            val m = preferEngine(msgs.filter { it.ints().getOrNull(1) == pid }) ?: continue
            Pids.decode(pid, m.ints().copyOfRange(3, m.data.size))?.let { values += it }
        }
        return ObdAnswer.Ok(FreezeFrame(dtc, values))
    }

    // ---------------------------------------------------------------- Fahrgestellnummer

    /** Mode 09 PID 02. CAN: eine Mehrfachrahmen-Nachricht; K-Line: 5 Nachrichten mit Zähler. */
    fun vin(): ObdAnswer<String> {
        val msgs = when (val q = query("0902", 0x09)) {
            is ObdAnswer.Fail -> return q
            is ObdAnswer.Ok -> q.value.filter { it.ints().getOrNull(1) == 0x02 }
        }
        val byEcu = msgs.groupBy { it.ecu }
        val ecu = if ("7E8" in byEcu) "7E8" else byEcu.keys.firstOrNull() ?: return ObdAnswer.Fail("Keine Fahrgestellnummer")
        val parts = byEcu.getValue(ecu).sortedBy { it.ints().getOrNull(2) ?: 0 }
        val raw = parts.flatMap { it.ints().drop(3) }
        // Füllbytes (00) am Anfang entfernen, nur druckbare Zeichen
        val text = raw.dropWhile { it == 0 }.filter { it in 0x20..0x7E }.map { it.toChar() }.joinToString("").trim()
        if (text.length != 17) return ObdAnswer.Fail("Fahrgestellnummer unvollständig: \"$text\"")
        return ObdAnswer.Ok(text)
    }

    // ---------------------------------------------------------------- Fehler löschen

    /**
     * Mode 04: löscht Fehlerspeicher, Freeze Frame UND den AU-Bereitschaftsstatus.
     * Nur mit [ClearDtcConfirmation] aus dem Rückfrage-Dialog.
     */
    fun clearDtcs(confirmation: ClearDtcConfirmation): ObdAnswer<Unit> =
        when (val r = elm.clearDtcs(confirmation)) {
            is ObdResult.Error -> ObdAnswer.Fail(
                if (r.kind == ElmError.STOPPED) "Unklar, ob gelöscht wurde (Adapter meldete STOPPED) – bitte Fehler neu lesen"
                else r.kind.text,
                r.kind,
            )
            is ObdResult.Ok -> {
                val pos = r.messages.any { it.ints().firstOrNull() == 0x44 }
                val neg = r.messages.firstOrNull { it.ints().firstOrNull() == 0x7F }
                when {
                    pos -> ObdAnswer.Ok(Unit)
                    neg != null -> ObdAnswer.Fail("Steuergerät lehnt das Löschen ab (${neg.hex}) – Zündung an, Motor aus?")
                    else -> ObdAnswer.Fail("Keine Bestätigung vom Steuergerät")
                }
            }
        }

    // ---------------------------------------------------------------- intern

    private fun query(req: String, mode: Int): ObdAnswer<List<EcuMessage>> {
        return when (val r = elm.obd(req)) {
            is ObdResult.Error -> ObdAnswer.Fail(r.kind.text, r.kind)
            is ObdResult.Ok -> {
                val pos = r.messages.filter { it.ints().firstOrNull() == mode + 0x40 }
                if (pos.isNotEmpty()) return ObdAnswer.Ok(pos)
                val neg = r.messages.firstOrNull { it.ints().firstOrNull() == 0x7F }
                if (neg != null) ObdAnswer.Fail("Steuergerät ${neg.ecu} lehnt $req ab (${neg.hex})")
                else ObdAnswer.Fail("Keine passende Antwort auf $req", ElmError.NO_DATA)
            }
        }
    }

    private fun preferEngine(msgs: List<EcuMessage>): EcuMessage? =
        msgs.firstOrNull { it.ecu == "7E8" || it.ecu == "18DAF110" || it.ecu == "10" } ?: msgs.firstOrNull()

    private fun EcuMessage.ints(): IntArray = IntArray(data.size) { data[it].toInt() and 0xFF }
}

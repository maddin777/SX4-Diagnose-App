package de.sx4diag.sim

import de.sx4diag.core.Clock
import de.sx4diag.elm.ElmFrames
import de.sx4diag.elm.ElmTransport
import de.sx4diag.elm.ObdProtocols
import de.sx4diag.elm.ProtocolFamily

/** Antwort eines simulierten Steuergeräts: [ecu] = CAN-Kopfzeile ("7E8") bzw. Adresse bei K-Line ("10"). */
class SimReply(val ecu: String, val payload: ByteArray)

/** Simuliertes Fahrzeug hinter dem Adapter. */
interface SimVehicle {
    /** Protokollnummer wie bei ATDPN (6 = CAN 11 Bit 500 kBit/s). */
    val protocol: Int
    val ignitionOn: Boolean
    val batteryVolts: Double

    /** Antworten auf eine OBD-Anfrage (Nutzdaten ab Dienstbyte); leer = kein Steuergerät antwortet (NO DATA). */
    fun respond(request: ByteArray): List<SimReply>
}

/** Verhalten des simulierten Adapters: echter ELM327 oder billiger Nachbau. */
data class AdapterProfile(
    val name: String,
    /** Echte Chips von ELM Electronics: v1.0 … v1.4b, v2.x; "v1.5" gab es nie (nur bei Nachbauten). */
    val version: String = "ELM327 v1.4b",
    val deviceDescription: String = "OBDII to RS232 Interpreter",
    /** AT-Befehle (ohne Leerzeichen, groß), die mit '?' abgelehnt werden. */
    val rejected: Set<String> = emptySet(),
    /** AT-Befehle, die einen Wert liefern sollten, vom Adapter aber nur mit "OK" quittiert werden. */
    val fakeOk: Set<String> = emptySet(),
    val echoIgnoresE0: Boolean = false,
    val spacesIgnoreS0: Boolean = false,
    val linefeedsIgnoreL0: Boolean = false,
    val extraBlankLines: Boolean = false,
    val garbageAfterReset: Boolean = false,
    /** CAN-Rahmen mit Füllbytes auf 8 Bytes anzeigen. */
    val showsPadding: Boolean = false,
    val resetDelayMs: Long = 800,
    val searchDelayMs: Long = 1500,
    /** Antwortzeit je OBD-Anfrage (echter Adapter über Bluetooth: etwa 30-100 ms); Tests: 0. */
    val responseDelayMs: Long = 0,
) {
    companion object {
        val CLEAN = AdapterProfile(name = "ELM327 (sauber)")

        /**
         * Der blaue "OBD II Mini" des Nutzers, nach dem Mitschnitt vom 02.12.2026: meldet v1.5, kennt AT@1,
         * hält sich an E0/L0/S0, lehnt ATPPS ab, quittiert ATIGN und ATCS nur mit "OK".
         */
        val OBD_II_MINI = AdapterProfile(
            name = "OBD II Mini (wie am SX4)",
            version = "ELM327 v1.5",
            rejected = setOf("ATPPS"),
            fakeOk = setOf("ATIGN", "ATCS"),
            resetDelayMs = 15,
            searchDelayMs = 70,
        )

        /** Typischer blauer "OBD II Mini"-Nachbau: meldet v2.1, kennt viele Befehle nicht, hält sich nicht an E0/S0. */
        val CHEAP_CLONE = AdapterProfile(
            name = "Nachbau (schlecht)",
            version = "ELM327 v2.1",
            rejected = setOf("AT@1", "ATL0", "ATCS", "ATPPS", "ATIGN"),
            echoIgnoresE0 = true,
            spacesIgnoreS0 = true,
            extraBlankLines = true,
            garbageAfterReset = true,
            showsPadding = true,
        )
    }
}

/**
 * Simulierter ELM327 als [ElmTransport]: nimmt Befehle bis CR an und liefert Antworten wie der
 * echte Chip (Echo, Leerzeichen, Kopfzeilen, ISO-TP-Mehrfachrahmen, Fehlermeldungen, '>').
 * Die Zeit kommt aus [clock]; mit einer virtuellen Uhr laufen Tests ohne echtes Warten.
 * Dient den Tests und dem Demo-Modus der App.
 */
class SimulatedElm327(
    val profile: AdapterProfile = AdapterProfile.CLEAN,
    var vehicle: SimVehicle,
    private val clock: Clock,
) : ElmTransport {

    override val description: String get() = "Simulierter Adapter: ${profile.name}"

    /** Alle empfangenen Befehle (normalisiert), für Tests. */
    val received = mutableListOf<String>()

    /** Befehle, auf die der Adapter gar nicht antwortet (kein '>'). */
    val silent = mutableSetOf<String>()

    /** Befehle, deren Antwort nach der ersten Zeile hängt und erst nach so vielen ms weiterläuft. */
    val tailDelays = mutableMapOf<String, Long>()

    /** Nächste OBD-Anfrage wird mit diesem Text beantwortet (z. B. "CAN ERROR"). */
    var injectError: String? = null

    private class Out(val at: Long, val b: Int)

    private val out = ArrayDeque<Out>()
    private val inBuf = StringBuilder()

    private var echo = true
    private var linefeeds = true
    private var spaces = true
    private var headers = false
    private var protocolSet = 0
    private var activeProtocol = 0

    override fun write(data: ByteArray) = synchronized(this) {
        val now = clock.nowMs()
        if (out.any { it.at > now }) {
            // Adapter arbeitet noch: jedes Zeichen bricht ab, der neue Befehl geht verloren
            out.removeAll { it.at > now }
            emit(now, "STOPPED\r\r>")
            inBuf.clear()
            return
        }
        for (byte in data) {
            when (val c = (byte.toInt() and 0xFF).toChar()) {
                '\r' -> {
                    val cmd = inBuf.toString()
                    inBuf.clear()
                    process(cmd)
                }
                '\n' -> Unit
                else -> inBuf.append(c)
            }
        }
    }

    override fun readByte(timeoutMs: Int): Int {
        val head = synchronized(this) { out.firstOrNull() }
        val now = clock.nowMs()
        if (head == null || head.at > now + timeoutMs) {
            clock.sleepMs(timeoutMs.toLong())
            return -1
        }
        if (head.at > now) clock.sleepUntil(head.at)
        return synchronized(this) { out.removeFirst().b }
    }

    override fun clearInput() = synchronized(this) {
        val now = clock.nowMs()
        out.removeAll { it.at <= now }
        Unit
    }

    override fun close() = Unit

    // ---------------------------------------------------------------- Verarbeitung

    private var lastCmd: String? = null

    private fun process(rawCmd: String) {
        val cmd = rawCmd.uppercase().filter { it != ' ' }
        if (cmd.isEmpty()) {
            // Wie der echte Chip: nur CR wiederholt den letzten Befehl
            lastCmd?.let { process(it) }
            return
        }
        lastCmd = rawCmd
        received += cmd
        if (cmd in silent) return
        val now = clock.nowMs()
        val eol = if (linefeeds || profile.linefeedsIgnoreL0) "\r\n" else "\r"
        val sep = if (profile.extraBlankLines) eol + eol else eol

        if (echo || profile.echoIgnoresE0) emit(now, rawCmd + eol)
        val (lines, baseDelay) = if (cmd.startsWith("AT")) at(cmd) else obd(cmd)
        val delay = baseDelay + if (cmd.startsWith("AT")) 0 else profile.responseDelayMs
        if (cmd == "ATZ" && profile.garbageAfterReset) {
            out.add(Out(now + delay, 0x00))
            out.add(Out(now + delay, 0xFC))
        }

        val tail = tailDelays[cmd]
        if (tail != null && lines.isNotEmpty()) {
            emit(now + delay, lines.first() + eol)
            emit(now + delay + tail, lines.drop(1).joinToString("") { it + sep } + eol + ">")
        } else {
            emit(now + delay, lines.joinToString(sep) + eol + eol + ">")
        }
    }

    private fun emit(at: Long, text: String) {
        text.forEach { out.add(Out(at, it.code)) }
    }

    /** @return Antwortzeilen und Verzögerung in ms */
    private fun at(cmd: String): Pair<List<String>, Long> {
        if (cmd in profile.rejected) return listOf("?") to 0
        if (cmd in profile.fakeOk) return listOf("OK") to 0
        val ok = listOf("OK") to 0L
        return when {
            cmd == "ATZ" || cmd == "ATWS" || cmd == "ATD" -> {
                echo = true; linefeeds = true; spaces = true; headers = false
                protocolSet = 0; activeProtocol = 0
                if (cmd == "ATD") ok else listOf("", profile.version) to profile.resetDelayMs
            }
            cmd == "ATE0" -> { echo = false; ok }
            cmd == "ATE1" -> { echo = true; ok }
            cmd == "ATL0" -> { linefeeds = false; ok }
            cmd == "ATL1" -> { linefeeds = true; ok }
            cmd == "ATS0" -> { spaces = false; ok }
            cmd == "ATS1" -> { spaces = true; ok }
            cmd == "ATH0" -> { headers = false; ok }
            cmd == "ATH1" -> { headers = true; ok }
            cmd.startsWith("ATSP") || cmd.startsWith("ATTP") -> {
                val p = cmd.substring(4).removePrefix("A").toIntOrNull(16)
                if (p == null || p > 9) listOf("?") to 0 else {
                    protocolSet = p; activeProtocol = 0; ok
                }
            }
            cmd == "ATDPN" -> listOf(dpn()) to 0
            cmd == "ATDP" -> listOf(dp()) to 0
            cmd == "ATI" -> listOf(profile.version) to 0
            cmd == "AT@1" -> listOf(profile.deviceDescription) to 0
            cmd == "ATRV" -> listOf(String.format(java.util.Locale.ROOT, "%.1fV", vehicle.batteryVolts)) to 0
            cmd == "ATIGN" -> listOf(if (vehicle.ignitionOn) "ON" else "OFF") to 0
            cmd == "ATCS" -> listOf("T:00 R:00") to 0
            cmd == "ATPPS" -> listOf("00:FF F  01:FF F  02:FF F  03:32 F") to 0
            cmd.startsWith("ATAT") || cmd.startsWith("ATST") || cmd.startsWith("ATCAF") -> ok
            else -> listOf("?") to 0
        }
    }

    private fun dpn(): String = when {
        protocolSet == 0 -> "A" + activeProtocol.toString(16).uppercase()
        else -> protocolSet.toString(16).uppercase()
    }

    private fun dp(): String {
        val p = if (protocolSet == 0) activeProtocol else protocolSet
        val name = if (p == 0) "AUTO" else ObdProtocols.name(p)
        return if (protocolSet == 0 && p != 0) "AUTO, $name" else name
    }

    private fun obd(cmd: String): Pair<List<String>, Long> {
        if (cmd.length % 2 != 0 || !cmd.all { it in "0123456789ABCDEF" }) return listOf("?") to 0
        val lines = mutableListOf<String>()
        var delay = 0L
        val v = vehicle
        val family = ObdProtocols.family(v.protocol)
        val kwp = v.protocol == 4 || v.protocol == 5

        injectError?.let {
            injectError = null
            return listOf(it) to 0
        }
        if (activeProtocol == 0) {
            if (protocolSet == 0) {
                lines += "SEARCHING..."
                delay = profile.searchDelayMs
            }
            val wanted = if (protocolSet == 0) v.protocol else protocolSet
            when {
                !v.ignitionOn -> {
                    lines += if (kwp) "BUS INIT: ...ERROR" else "UNABLE TO CONNECT"
                    return lines to delay
                }
                wanted != v.protocol -> {
                    lines += if (ObdProtocols.family(wanted) == ProtocolFamily.LEGACY) "BUS INIT: ...ERROR" else "CAN ERROR"
                    return lines to delay
                }
            }
            activeProtocol = v.protocol
            if (kwp) lines += "BUS INIT: ...OK"
        }
        if (!v.ignitionOn) return listOf(if (family == ProtocolFamily.LEGACY) "BUS ERROR" else "NO DATA") to 0

        val replies = v.respond(ElmFrames.hexToBytes(cmd))
        if (replies.isEmpty()) {
            lines += "NO DATA"
            return lines to delay
        }
        lines += if (family == ProtocolFamily.LEGACY) replies.map { legacyLine(it) } else canLines(replies)
        return lines to delay
    }

    private fun hex(bytes: List<Int>): String {
        val s = bytes.joinToString(" ") { "%02X".format(it) }
        return if (spaces || profile.spacesIgnoreS0) s else s.replace(" ", "")
    }

    private fun withHeader(header: String, data: String): String {
        if (!headers) return data
        return if (spaces || profile.spacesIgnoreS0) "$header $data" else header + data
    }

    /** ISO-TP-Rahmen; antworten mehrere Steuergeräte, wechseln sich ihre Rahmen ab. */
    private fun canLines(replies: List<SimReply>): List<String> {
        val perEcu = replies.map { r -> r.ecu to isoTpFrames(r.payload.map { it.toInt() and 0xFF }) }
        val lines = mutableListOf<String>()
        val max = perEcu.maxOf { it.second.size }
        for (i in 0 until max) {
            for ((ecu, frames) in perEcu) {
                val f = frames.getOrNull(i) ?: continue
                lines += if (headers) {
                    withHeader(ecu, hex(f))
                } else {
                    // Ohne Kopfzeilen: Einzelrahmen ohne PCI, Mehrfachrahmen im Format "014" / "0: .." / "1: .."
                    when {
                        frames.size == 1 -> hex(f.drop(1).take(f[0] and 0x0F))
                        i == 0 -> "%03X".format(((f[0] and 0x0F) shl 8) or f[1]) + "\r0: " + hex(f.drop(2))
                        else -> "${i % 16}: " + hex(f.drop(1))
                    }
                }
            }
        }
        return lines
    }

    private fun isoTpFrames(p: List<Int>): List<List<Int>> {
        val frames = mutableListOf<List<Int>>()
        if (p.size <= 7) {
            frames += listOf(p.size) + p
        } else {
            frames += listOf(0x10 or (p.size shr 8), p.size and 0xFF) + p.take(6)
            var seq = 1
            var pos = 6
            while (pos < p.size) {
                frames += listOf(0x20 or seq) + p.subList(pos, minOf(pos + 7, p.size))
                pos += 7
                seq = (seq + 1) and 0x0F
            }
        }
        return if (profile.showsPadding) frames.map { it + List(8 - it.size) { 0x00 } } else frames
    }

    private fun legacyLine(r: SimReply): String {
        val bytes = listOf(0x48, 0x6B, r.ecu.toInt(16)) + r.payload.map { it.toInt() and 0xFF }
        val withSum = bytes + (bytes.sum() and 0xFF)
        return if (headers) hex(withSum) else hex(withSum.drop(3).dropLast(1))
    }
}

package de.sx4diag.elm

import de.sx4diag.core.Clock
import de.sx4diag.core.TraceLog

/**
 * ELM327-Schicht: Befehl senden, Antwort bis zum Eingabezeichen '>' lesen, Antwort bereinigen
 * und einordnen. Robust gegen Eigenheiten billiger Nachbauten (Echo trotz ATE0, Leerzeichen
 * trotz ATS0, Leerzeilen, unlesbare Zeichen, abgelehnte AT-Befehle).
 *
 * Nicht threadsicher: alle Aufrufe kommen aus dem einen Bus-Thread der App.
 */
class Elm327(
    private val transport: ElmTransport,
    private val clock: Clock,
    private val log: TraceLog,
) {
    data class InitResult(val ok: Boolean, val message: String)

    /** Kennung aus ATZ/ATI, z. B. "ELM327 v1.5" (Nachbauten melden oft "v2.1"). */
    var version: String? = null
        private set

    /** Protokollnummer aus ATDPN (6 = CAN 11 Bit 500 kBit/s), `null` solange unbekannt. */
    var protocolNumber: Int? = null
        private set

    private val _quirks = linkedSetOf<ElmQuirk>()
    val quirks: Set<ElmQuirk> get() = _quirks

    private val _rejected = linkedSetOf<String>()

    /** AT-Befehle, die der Adapter mit '?' abgelehnt hat. */
    val rejectedCommands: Set<String> get() = _rejected

    private var echoOff = false
    private var spacesOff = false
    private var linefeedsOff = false
    private var searchPending = true
    private var protocolQueried = false
    private var resyncNeeded = false

    /**
     * Init-Folge ATZ, ATE0, ATL0, ATS0, ATH1, ATSP0. ATE0/ATL0/ATS0 dürfen fehlen (Antwort wird
     * trotzdem verstanden), ATH1 und ATSP0 nicht: ohne Kopfzeilen lassen sich Mehrfachrahmen und
     * mehrere Steuergeräte nicht auseinanderhalten.
     */
    fun init(): InitResult {
        transport.clearInput()
        echoOff = false
        spacesOff = false
        linefeedsOff = false
        searchPending = true
        protocolQueried = false
        protocolNumber = null
        resyncNeeded = false
        _quirks.clear()
        _rejected.clear()

        val z = command("ATZ", RESET_TIMEOUT_MS)
        if (z is ElmResponse.Error) {
            return fail(if (z.kind == ElmError.TIMEOUT) "Adapter antwortet nicht auf ATZ" else "ATZ: ${z.kind.text}")
        }
        version = z.lines.firstOrNull { it.contains("ELM", ignoreCase = true) } ?: z.lines.lastOrNull()

        for (cmd in listOf("ATE0", "ATL0", "ATS0", "ATH1", "ATSP0")) {
            val r = command(cmd)
            val ok = r is ElmResponse.Ok && r.lines.any { norm(it) == "OK" }
            if (ok) {
                when (cmd) {
                    "ATE0" -> echoOff = true
                    "ATL0" -> linefeedsOff = true
                    "ATS0" -> spacesOff = true
                }
                continue
            }
            val why = if (r is ElmResponse.Error) r.kind.text else "Antwort ${r.lines}"
            if (cmd == "ATH1" || cmd == "ATSP0") {
                return fail("Adapter kann $cmd nicht ($why) – für OBD-II-Diagnose nicht geeignet")
            }
            log.log("$cmd nicht angenommen ($why) – weiter ohne")
        }
        val msg = "Adapter bereit: ${version ?: "Kennung unbekannt"}"
        log.log(msg)
        return InitResult(true, msg)
    }

    private fun fail(msg: String): InitResult {
        log.log("FEHLER: $msg")
        return InitResult(false, msg)
    }

    /** AT-Befehl oder beliebiger Befehl ohne Auswertung als OBD-Antwort. Mode 04 ist hier gesperrt. */
    fun command(cmd: String, timeoutMs: Int = AT_TIMEOUT_MS): ElmResponse {
        val c = norm(cmd)
        refuseClear(c)
        return exchange(c, timeoutMs, retryStopped = true)
    }

    /**
     * OBD-Anfrage in Hex ("0100", "0902"), Antwort je Steuergerät zusammengesetzt.
     * Fehler löschen (Mode 04) geht hier nicht, nur über [clearDtcs].
     */
    fun obd(request: String, timeoutMs: Int? = null): ObdResult {
        val req = norm(request)
        require(req.length >= 2 && req.length % 2 == 0 && req.all { it in HEX_CHARS }) { "keine OBD-Anfrage: $request" }
        refuseClear(req)
        return obdUnchecked(req, timeoutMs)
    }

    /** Mode 04: Fehlerspeicher und Bereitschaftsstatus löschen. Nur mit Bestätigung aus dem Rückfrage-Dialog. */
    fun clearDtcs(confirmation: ClearDtcConfirmation): ObdResult {
        confirmation.consume()
        log.log("Fehler löschen (Mode 04) nach Bestätigung durch den Nutzer")
        // Kein automatisches Wiederholen bei STOPPED: eine Bestätigung = genau ein gesendetes 04.
        // Ob gelöscht wurde, zeigt dann erneutes Lesen.
        return obdUnchecked("04", OBD_TIMEOUT_MS, retryStopped = false)
    }

    /** Fragt das aktive Protokoll ab (ATDPN). */
    fun readProtocol(): Int? {
        protocolQueried = true
        val r = command("ATDPN")
        val p = (r as? ElmResponse.Ok)?.lines?.firstNotNullOfOrNull { ObdProtocols.parseDpn(it) }
        if (p != null) {
            protocolNumber = p
            log.log("Protokoll: ${ObdProtocols.name(p)}")
        }
        return p
    }

    private fun refuseClear(c: String) {
        // Ein leerer Befehl (nur CR) lässt den ELM327 den letzten Befehl wiederholen – nach einem
        // bestätigten Mode 04 wäre das ein zweites Löschen ohne Rückfrage
        require(c.isNotEmpty()) { "leerer Befehl wiederholt beim ELM327 den letzten Befehl – nicht erlaubt" }
        // Steuerzeichen (CR/LF) würden aus einem Befehl zwei machen ("ATI\r04") und die Sperre unten umgehen
        require(c.all { it.code in 0x21..0x7E }) { "Steuerzeichen im Befehl nicht erlaubt" }
        // "04" = Mode 04 (OBD), "14" = UDS ClearDiagnosticInformation – beides nur mit Bestätigung
        require(!(c.startsWith("04") || c.startsWith("14"))) {
            "Fehler löschen nur über clearDtcs() mit Bestätigung des Nutzers"
        }
    }

    private fun obdUnchecked(req: String, timeoutMs: Int?, retryStopped: Boolean = true): ObdResult {
        val t = timeoutMs ?: if (searchPending) SEARCH_TIMEOUT_MS else OBD_TIMEOUT_MS
        val r = exchange(req, t, retryStopped)
        if (r is ElmResponse.Error) {
            log.log("$req: ${r.kind.text}")
            return ObdResult.Error(r.kind, r.lines)
        }
        searchPending = false
        if (spacesOff && r.lines.any { it.contains(' ') }) noteQuirk(ElmQuirk.SPACES_DESPITE_S0)
        if (protocolNumber == null && !protocolQueried) readProtocol()
        val parsed = ElmFrames.parse(r.lines, protocolNumber)
        parsed.problems.forEach { log.log("$req: $it") }
        return ObdResult.Ok(parsed.messages, parsed.problems)
    }

    private fun exchange(cmd: String, timeoutMs: Int, retryStopped: Boolean): ElmResponse {
        if (resyncNeeded) resync()
        log.log("TX $cmd")
        transport.write((cmd + "\r").toByteArray(Charsets.US_ASCII))
        val raw = readUntilPrompt(timeoutMs)
        val resp = interpret(cmd, raw)
        if (resp is ElmResponse.Error && resp.kind == ElmError.STOPPED) {
            resyncNeeded = true
            if (retryStopped) {
                log.log("Adapter meldet STOPPED – $cmd wird wiederholt")
                return exchange(cmd, timeoutMs, retryStopped = false)
            }
        }
        return resp
    }

    private class Raw(val text: String, val prompt: Boolean)

    private fun readUntilPrompt(timeoutMs: Int): Raw {
        val sb = StringBuilder()
        val deadline = clock.nowMs() + timeoutMs
        while (sb.length < MAX_RESPONSE_CHARS) {
            val remaining = deadline - clock.nowMs()
            if (remaining <= 0) break
            val b = transport.readByte(remaining.toInt())
            if (b < 0) continue
            if (b == '>'.code) return Raw(sb.toString(), true)
            sb.append(b.toChar())
        }
        return Raw(sb.toString(), false)
    }

    /**
     * Nach einer Zeitüberschreitung kann der Rest der alten Antwort noch unterwegs sein. Er darf
     * nicht als Antwort auf den nächsten Befehl gelesen werden: alles verwerfen, bis Ruhe ist.
     */
    private fun resync() {
        resyncNeeded = false
        transport.clearInput()
        val sb = StringBuilder()
        val end = clock.nowMs() + RESYNC_MAX_MS
        while (clock.nowMs() < end) {
            val b = transport.readByte(RESYNC_QUIET_MS)
            if (b < 0) break
            sb.append(if (b in 0x20..0x7E) b.toChar() else '.')
        }
        if (sb.isNotEmpty()) log.log("verworfen (Rest einer alten Antwort): ${sb.toString().replace('\r', '|')}")
    }

    private fun interpret(cmd: String, raw: Raw): ElmResponse {
        var text = raw.text
        if (text.any { (it.code < 0x20 && it != '\r' && it != '\n') || it.code > 0x7E }) {
            noteQuirk(ElmQuirk.GARBAGE)
            text = text.filter { it == '\r' || it == '\n' || it.code in 0x20..0x7E }
        }
        if (linefeedsOff && text.contains('\n')) noteQuirk(ElmQuirk.LINEFEEDS_DESPITE_L0)
        val segments = text.replace("\n", "").split('\r').map { it.trim() }
        segments.filter { it.isNotEmpty() }.forEach { l -> log.raw { "RX $l" } }

        // Leerzeilen zwischen zwei Inhaltszeilen (bei ATZ normal, sonst Eigenheit mancher Nachbauten)
        val first = segments.indexOfFirst { it.isNotEmpty() }
        val last = segments.indexOfLast { it.isNotEmpty() }
        if (!cmd.startsWith("AT") && first >= 0 && (first..last).any { segments[it].isEmpty() }) {
            noteQuirk(ElmQuirk.BLANK_LINES)
        }

        var lines = segments.filter { it.isNotEmpty() }
        if (lines.isNotEmpty() && norm(lines[0]) == cmd) {
            lines = lines.drop(1)
            if (echoOff) noteQuirk(ElmQuirk.ECHO_DESPITE_E0)
        }
        // "SEARCHING..." steht allein oder vor den Daten in derselben Zeile; "BUS INIT: ...OK" ebenso
        lines = lines.mapNotNull { l ->
            val n = norm(l)
            when {
                n.startsWith("SEARCHING") -> l.substringAfter("...", "").trim().ifEmpty { null }
                n.startsWith("BUSINIT") && !n.contains("ERROR") -> l.substringAfter("OK", "").trim().ifEmpty { null }
                else -> l
            }
        }

        if (!raw.prompt) {
            resyncNeeded = true
            log.log("FEHLER: $cmd – Zeitüberschreitung (kein '>')")
            return ElmResponse.Error(ElmError.TIMEOUT, lines)
        }
        val err = lines.firstNotNullOfOrNull { classify(it) }
        if (err != null) {
            if (err == ElmError.UNKNOWN_COMMAND && cmd.startsWith("AT")) {
                _rejected += cmd
                noteQuirk(ElmQuirk.REJECTED_AT)
            }
            if (err == ElmError.STOPPED) resyncNeeded = true
            return ElmResponse.Error(err, lines)
        }
        return ElmResponse.Ok(lines)
    }

    private fun noteQuirk(q: ElmQuirk) {
        if (_quirks.add(q)) log.log("Adapter-Eigenheit: ${q.text}")
    }

    companion object {
        const val RESET_TIMEOUT_MS = 5000
        const val AT_TIMEOUT_MS = 2000
        const val OBD_TIMEOUT_MS = 5000

        /** Erste Anfrage nach ATSP0: der Adapter sucht das Protokoll (bei K-Line bis zu ~10 s). */
        const val SEARCH_TIMEOUT_MS = 20000
        const val RESYNC_QUIET_MS = 300
        const val RESYNC_MAX_MS = 3000
        private const val MAX_RESPONSE_CHARS = 16_384
        private const val HEX_CHARS = "0123456789ABCDEF"

        /** Großbuchstaben, ohne Leerzeichen – so vergleicht auch der ELM327 Befehle. */
        fun norm(s: String): String = s.uppercase().filter { it != ' ' }

        private val ERRORS = mapOf(
            "NODATA" to ElmError.NO_DATA,
            "UNABLETOCONNECT" to ElmError.UNABLE_TO_CONNECT,
            "CANERROR" to ElmError.CAN_ERROR,
            "BUSERROR" to ElmError.BUS_ERROR,
            "BUSBUSY" to ElmError.BUS_BUSY,
            "FBERROR" to ElmError.FB_ERROR,
            "DATAERROR" to ElmError.DATA_ERROR,
            "BUFFERFULL" to ElmError.BUFFER_FULL,
            "STOPPED" to ElmError.STOPPED,
            "?" to ElmError.UNKNOWN_COMMAND,
            "ACTALERT" to ElmError.ACT_ALERT,
            "LVRESET" to ElmError.LV_RESET,
        )

        /** Fehlermeldung erkennen – unabhängig davon, ob der Adapter ATS0 beachtet. */
        fun classify(line: String): ElmError? {
            val n = norm(line)
            if (n.startsWith("BUSINIT") && n.contains("ERROR")) return ElmError.BUS_INIT_ERROR
            return ERRORS[n.removeSuffix(".")]
        }
    }
}

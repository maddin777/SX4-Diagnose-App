package de.sx4diag.elm

import java.io.ByteArrayOutputStream

/**
 * Zerlegt die Antwortzeilen des ELM327 (mit Kopfzeilen, ATH1) in Nachrichten je Steuergerät.
 *
 * CAN (ISO 15765-4): Zeile = Kopfzeile (3 Hex-Zeichen bei 11 Bit, 8 bei 29 Bit) + PCI-Byte + Daten.
 * Mehrfachrahmen (ISO-TP) werden je Kopfzeile zusammengesetzt – Antworten mehrerer Steuergeräte
 * dürfen sich dabei abwechseln. Die Länge kommt immer aus dem PCI-Byte, nie aus der Zeilenlänge,
 * weil Adapter Füllbytes mal zeigen und mal nicht.
 *
 * Ältere Protokolle (J1850, ISO 9141, KWP): Zeile = 3 Kopfbytes + Daten + Prüfsumme; jede Zeile ist
 * eine Nachricht, Steuergerät = drittes Kopfbyte.
 */
object ElmFrames {

    data class Parsed(val messages: List<EcuMessage>, val problems: List<String>)

    private val HEX = Regex("[0-9A-F]+")

    private class Frame(val header: String, val bytes: ByteArray, val family: ProtocolFamily, val line: String)

    fun parse(lines: List<String>, protocol: Int?): Parsed {
        val problems = mutableListOf<String>()
        val frames = mutableListOf<Frame>()
        for (line in lines) {
            val hex = line.replace(" ", "").uppercase()
            if (hex.contains('<')) {
                problems += "fehlerhafter Rahmen verworfen: $line"
                continue
            }
            if (!HEX.matches(hex)) {
                problems += "unbekannte Zeile verworfen: $line"
                continue
            }
            val family = ObdProtocols.family(protocol) ?: guessFamily(hex)
            val headerLen = when (family) {
                ProtocolFamily.CAN_11 -> 3
                ProtocolFamily.CAN_29 -> 8
                ProtocolFamily.LEGACY -> 6
            }
            if (hex.length <= headerLen || (hex.length - headerLen) % 2 != 0) {
                problems += "Rahmen mit falscher Länge verworfen: $line"
                continue
            }
            frames += Frame(hex.substring(0, headerLen), hexToBytes(hex.substring(headerLen)), family, line)
        }

        val messages = mutableListOf<EcuMessage>()
        val assemblies = LinkedHashMap<String, Assembly>()
        for (f in frames) {
            if (f.family == ProtocolFamily.LEGACY) {
                // Letztes Byte ist die Prüfsumme bzw. CRC
                if (f.bytes.size < 2) {
                    problems += "Rahmen ohne Daten verworfen: ${f.line}"
                    continue
                }
                emit(messages, f.header.substring(4, 6), f.bytes.copyOfRange(0, f.bytes.size - 1))
            } else {
                assemblies.getOrPut(f.header) { Assembly(f.header) }.add(f, messages, problems)
            }
        }
        for (a in assemblies.values) a.finish(problems)
        return Parsed(messages, problems)
    }

    /** Ohne bekanntes Protokoll (vor ATDPN): 11-Bit-CAN hat eine ungerade Zeichenzahl, 29 Bit beginnt mit 18DA/18DB. */
    private fun guessFamily(hex: String): ProtocolFamily = when {
        hex.length % 2 == 1 -> ProtocolFamily.CAN_11
        hex.startsWith("18DA") || hex.startsWith("18DB") -> ProtocolFamily.CAN_29
        else -> ProtocolFamily.LEGACY
    }

    private fun emit(messages: MutableList<EcuMessage>, ecu: String, data: ByteArray) {
        // 7F xx 78 = "Antwort folgt" (response pending) – keine eigentliche Antwort
        if (data.size >= 3 && (data[0].toInt() and 0xFF) == 0x7F && (data[2].toInt() and 0xFF) == 0x78) return
        messages += EcuMessage(ecu, data)
    }

    /** ISO-TP-Zusammenbau für ein Steuergerät (eine Kopfzeile). */
    private class Assembly(val header: String) {
        private var expected = 0
        private var nextSeq = 0
        private var active = false
        private val buf = ByteArrayOutputStream()

        fun add(f: Frame, messages: MutableList<EcuMessage>, problems: MutableList<String>) {
            val b = f.bytes
            val pci = (b[0].toInt() and 0xFF) shr 4
            when (pci) {
                0 -> {
                    val len = b[0].toInt() and 0x0F
                    abortIfActive(problems)
                    if (len == 0 || len > b.size - 1) {
                        problems += "Einzelrahmen mit falscher Länge verworfen: ${f.line}"
                        return
                    }
                    emit(messages, header, b.copyOfRange(1, 1 + len))
                }
                1 -> {
                    abortIfActive(problems)
                    if (b.size < 3) {
                        problems += "Erstrahmen zu kurz verworfen: ${f.line}"
                        return
                    }
                    expected = ((b[0].toInt() and 0x0F) shl 8) or (b[1].toInt() and 0xFF)
                    buf.reset()
                    buf.write(b, 2, minOf(b.size - 2, expected))
                    nextSeq = 1
                    active = true
                }
                2 -> {
                    if (!active) {
                        problems += "Folgerahmen ohne Erstrahmen verworfen: ${f.line}"
                        return
                    }
                    val seq = b[0].toInt() and 0x0F
                    if (seq != nextSeq) {
                        problems += "$header: Folgerahmen $seq statt $nextSeq – Nachricht verworfen"
                        active = false
                        return
                    }
                    val take = minOf(b.size - 1, expected - buf.size())
                    buf.write(b, 1, take)
                    nextSeq = (nextSeq + 1) and 0x0F
                    if (buf.size() >= expected) {
                        active = false
                        emit(messages, header, buf.toByteArray())
                    }
                }
                else -> Unit // Flusskontrolle (3x) zeigt der Adapter normalerweise nicht; ignorieren
            }
        }

        private fun abortIfActive(problems: MutableList<String>) {
            if (active) {
                problems += "$header: Mehrfachrahmen unvollständig (${buf.size()} von $expected Bytes) – verworfen"
                active = false
            }
        }

        fun finish(problems: MutableList<String>) = abortIfActive(problems)
    }

    fun hexToBytes(hex: String): ByteArray = ByteArray(hex.length / 2) { i ->
        hex.substring(2 * i, 2 * i + 2).toInt(16).toByte()
    }
}

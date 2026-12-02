package de.sx4diag

import de.sx4diag.elm.ElmTransport

/**
 * Spielt eine am echten Auto aufgezeichnete Sitzung ab (Protokolldatei der App, Zeilen "TX …"/"RX …").
 *
 * Jeder Befehl, den die App sendet, muss genau dem nächsten aufgezeichneten "TX" entsprechen, sonst
 * schlägt der Test fehl. Geantwortet wird mit den aufgezeichneten "RX"-Zeilen und dem Eingabezeichen '>'.
 * Die RX-Zeilen stehen im Protokoll schon bereinigt (ohne Leerzeilen und unlesbare Zeichen) – Eigenheiten,
 * die die App beim Lesen entfernt, lassen sich daraus nicht zurückgewinnen.
 */
class ReplayElmTransport(private val exchanges: List<Exchange>, private val clock: FakeClock) : ElmTransport {

    class Exchange(val tx: String, val rx: List<String>)

    override val description = "Mitschnitt vom echten SX4"

    private var pos = 0
    private val out = ArrayDeque<Int>()
    private val inBuf = StringBuilder()

    val position: Int get() = pos
    val finished: Boolean get() = pos == exchanges.size

    override fun write(data: ByteArray) {
        for (b in data) {
            when (val c = (b.toInt() and 0xFF).toChar()) {
                '\r' -> {
                    handle(inBuf.toString())
                    inBuf.clear()
                }
                else -> inBuf.append(c)
            }
        }
    }

    private fun handle(cmd: String) {
        val e = exchanges.getOrNull(pos)
            ?: throw AssertionError("App sendet \"$cmd\", der Mitschnitt ist aber zu Ende (nach $pos Befehlen)")
        if (e.tx != cmd) {
            throw AssertionError("App sendet \"$cmd\", am Auto kam an Stelle $pos \"${e.tx}\"")
        }
        pos++
        val text = e.rx.joinToString("") { "$it\r" } + "\r>"
        text.forEach { out.addLast(it.code) }
    }

    override fun readByte(timeoutMs: Int): Int {
        out.removeFirstOrNull()?.let { return it }
        clock.t += timeoutMs
        return -1
    }

    override fun clearInput() = out.clear()

    override fun close() = Unit

    companion object {
        private val LINE = Regex("""^\s*[\d.]+\s+(TX|RX) (.*)$""")

        fun parse(text: String): List<Exchange> {
            val result = mutableListOf<Exchange>()
            var tx: String? = null
            val rx = mutableListOf<String>()
            for (line in text.lines()) {
                val m = LINE.matchEntire(line) ?: continue
                val (dir, payload) = m.destructured
                if (dir == "TX") {
                    tx?.let { result += Exchange(it, rx.toList()) }
                    tx = payload
                    rx.clear()
                } else {
                    rx += payload
                }
            }
            tx?.let { result += Exchange(it, rx.toList()) }
            return result
        }

        fun fromResource(name: String, clock: FakeClock): ReplayElmTransport {
            val stream = ReplayElmTransport::class.java.getResourceAsStream(name)
                ?: throw AssertionError("Mitschnitt $name fehlt")
            return ReplayElmTransport(parse(stream.bufferedReader(Charsets.UTF_8).readText()), clock)
        }
    }
}

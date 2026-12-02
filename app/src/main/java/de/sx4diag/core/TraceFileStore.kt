package de.sx4diag.core

import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Speichert das Protokoll jeder Verbindung (Sitzung) als eigene Textdatei.
 * Mit anderem [prefix]/[suffix] und ohne [header] dient er auch für CSV-Aufzeichnungen.
 *
 * Alle Dateizugriffe laufen in einem eigenen Schreib-Thread. [startSession], [append] und
 * [endSession] stellen nur in eine Warteschlange und kehren sofort zurück. Das ist wichtig,
 * weil das Protokoll aus dem Bus-Thread geschrieben wird: Live-Werte werden im Takt von
 * Bruchteilen einer Sekunde abgefragt, ein hängender Speicher darf das nie bremsen.
 *
 * Es bleiben nur die neuesten [keep] Dateien erhalten. Eine Datei wächst höchstens auf
 * etwa [maxBytes]; danach steht ein Hinweis in der Datei und weitere Zeilen gibt es nur
 * noch im Speicher der App.
 */
class TraceFileStore(
    val dir: File,
    private val keep: Int = 20,
    private val maxBytes: Long = 20L * 1024 * 1024,
    private val nowMs: () -> Long = System::currentTimeMillis,
    /** Höchstens so viele Zeilen warten auf den Speicher; darüber werden Zeilen verworfen statt den Speicher zu füllen. */
    private val maxPendingLines: Int = 100_000,
    private val openWriter: (File) -> Writer = { OutputStreamWriter(FileOutputStream(it, true), Charsets.UTF_8) },
    /** Dateinamen "<prefix>2026-11-26_14-03-05-123_<label><suffix>"; z. B. "rec_" + ".csv" für Aufzeichnungen. */
    private val prefix: String = PREFIX,
    private val suffix: String = SUFFIX,
    /** Ältere Namensanfänge, deren Dateien weiter gelistet, geteilt und mit aufgeräumt werden. */
    private val legacyPrefixes: List<String> = if (prefix == PREFIX) LEGACY_PREFIXES else emptyList(),
    /** Erste Zeile jeder Datei; `null` = keine (z. B. CSV, dessen Kopfzeile der Aufrufer schreibt). */
    private val header: ((atMs: Long, label: String) -> String)? = ::defaultHeader,
    /** Ende der Hinweiszeile beim Größenlimit. */
    private val limitNote: String = "weitere Einträge nur im Log-Reiter der App",
) {
    private sealed class Cmd {
        class Start(val atMs: Long, val label: String) : Cmd()
        class Line(val text: String) : Cmd()
        object End : Cmd()
        object Discard : Cmd()
        object Dropped : Cmd()
        class Flush(val done: CountDownLatch) : Cmd()
        object Shutdown : Cmd()
    }

    private val queue = LinkedBlockingQueue<Cmd>()
    private val pendingLines = AtomicInteger()
    private val dropped = AtomicInteger()

    /** Datei der laufenden Sitzung, `null` außerhalb einer Sitzung. */
    @Volatile
    var currentFile: File? = null
        private set

    // Zustand des Schreib-Threads (nur dort benutzt)
    private var writer: Writer? = null
    private var written = 0L
    private var limitReached = false

    // Zuletzt, damit alle Felder oben schon belegt sind, wenn der Thread startet
    init {
        Thread(::run, "trace-file").apply {
            isDaemon = true
            start()
        }
    }

    /** Beginnt eine neue Datei. Eine noch offene Sitzung wird vorher geschlossen. */
    fun startSession(label: String) {
        queue.put(Cmd.Start(nowMs(), label))
    }

    /**
     * Hängt eine Zeile an. Hängt der Speicher und warten schon [maxPendingLines] Zeilen, wird die
     * Zeile verworfen (später als Hinweis in der Datei vermerkt), damit der Arbeitsspeicher nicht volläuft.
     * Steuerbefehle (Start/Ende/Flush) zählen nicht mit und gehen nie verloren.
     */
    fun append(line: String) {
        if (pendingLines.incrementAndGet() > maxPendingLines) {
            pendingLines.decrementAndGet()
            // Erste verworfene Zeile einer Lücke: Markierung an genau diese Stelle der Warteschlange
            if (dropped.getAndIncrement() == 0) queue.put(Cmd.Dropped)
            return
        }
        queue.put(Cmd.Line(line))
    }

    /** Schließt die laufende Datei; mit [discard] wird sie anschließend gelöscht (z. B. leere Aufnahme). */
    fun endSession(discard: Boolean = false) {
        queue.put(if (discard) Cmd.Discard else Cmd.End)
    }

    /** Wartet, bis alles bisher Übergebene in der Datei steht. Nicht aus dem Bus-Thread aufrufen. */
    fun flush(timeoutMs: Long = 5000): Boolean {
        val done = CountDownLatch(1)
        queue.put(Cmd.Flush(done))
        return done.await(timeoutMs, TimeUnit.MILLISECONDS)
    }

    /** Gespeicherte Sitzungen, neueste zuerst. */
    fun sessions(): List<File> {
        val prefixes = listOf(prefix) + legacyPrefixes
        fun timeKey(f: File) = f.name.removePrefix(prefixes.first { f.name.startsWith(it) })
        return (dir.listFiles { f -> f.isFile && prefixes.any { f.name.startsWith(it) } && f.name.endsWith(suffix) } ?: emptyArray())
            // nach dem Zeitstempel, nicht nach dem ganzen Namen: alte "log_"- und neue "SX4-Diagnose_"-Dateien gemischt
            .sortedByDescending { timeKey(it) }
    }

    /** Beendet den Schreib-Thread (nach dem Schreiben aller wartenden Zeilen). */
    fun shutdown() {
        queue.put(Cmd.Shutdown)
    }

    // ---------- Schreib-Thread ----------

    private fun run() {
        while (true) {
            val cmd = queue.poll(500, TimeUnit.MILLISECONDS)
            if (cmd == null) {
                safely { writer?.flush() }
                continue
            }
            when (cmd) {
                is Cmd.Start -> {
                    closeWriter()
                    open(cmd.atMs, cmd.label)
                }
                is Cmd.Line -> {
                    pendingLines.decrementAndGet()
                    write(cmd.text)
                }
                Cmd.Dropped -> {
                    val lost = dropped.getAndSet(0)
                    if (lost > 0) write("# $lost Zeilen verworfen (Speicher zu langsam)")
                }
                Cmd.End -> closeWriter()
                Cmd.Discard -> {
                    val f = currentFile
                    closeWriter()
                    safely { f?.delete() }
                }
                is Cmd.Flush -> {
                    safely { writer?.flush() }
                    cmd.done.countDown()
                }
                Cmd.Shutdown -> {
                    closeWriter()
                    return
                }
            }
            // Bei leerer Warteschlange sofort auf die Platte, damit beim Abschießen der App wenig fehlt
            if (queue.isEmpty()) safely { writer?.flush() }
        }
    }

    private fun open(atMs: Long, label: String) {
        safely {
            dir.mkdirs()
            var t = atMs
            var f = File(dir, fileName(t, label, prefix, suffix))
            while (f.exists()) f = File(dir, fileName(++t, label, prefix, suffix))
            writer = openWriter(f)
            currentFile = f
            written = 0
            limitReached = false
            header?.let { write(it(atMs, label)) }
            prune()
        }
    }

    private fun write(text: String) {
        val w = writer ?: return
        if (limitReached) return
        val bytes = text.toByteArray(Charsets.UTF_8).size + 1L
        if (written + bytes > maxBytes) {
            limitReached = true
            safely {
                w.write("# Größenlimit von ${maxBytes / 1024} KB erreicht, $limitNote\n")
                w.flush()
            }
            return
        }
        safely {
            w.write(text)
            w.write("\n")
            written += bytes
        }
    }

    private fun closeWriter() {
        safely { writer?.close() }
        writer = null
        currentFile = null
    }

    private fun prune() {
        val current = currentFile
        sessions().filter { it != current }.drop(keep - 1).forEach { it.delete() }
    }

    /** Ein Speicherfehler darf die Diagnose nie abbrechen. */
    private inline fun safely(block: () -> Unit) {
        try {
            block()
        } catch (_: Exception) {
        }
    }

    companion object {
        /** Jede Protokolldatei trägt das Auto im Namen (Wunsch des Nutzers, 02.12.2026). */
        const val PREFIX = "SX4-Diagnose_"
        const val SUFFIX = ".txt"

        /** Bis Vertrag 1 hießen die Dateien "log_…". */
        val LEGACY_PREFIXES = listOf("log_")

        // Feste Breite bis auf Millisekunden: Sortieren nach Name = Sortieren nach Zeit
        private val NAME_FORMAT = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd_HH-mm-ss-SSS", Locale.ROOT) }
        private val HEADER_FORMAT = ThreadLocal.withInitial { SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.GERMANY) }

        private val NAME_REGEX = Regex("""[A-Za-z0-9-]+_(\d{4})-(\d{2})-(\d{2})_(\d{2})-(\d{2})-(\d{2})-\d{3}(?:_(.+))?\.[a-z]+""")

        fun defaultHeader(atMs: Long, label: String): String =
            "# SX4 Diagnose Protokoll · Beginn ${HEADER_FORMAT.get()!!.format(Date(atMs))} · $label"

        /** "SX4-Diagnose_2026-11-26_14-03-05-123_demo.txt" (auch alt "log_…", "rec_….csv") → "26.11.2026 14:03:05 · demo". */
        fun displayName(fileName: String): String {
            val m = NAME_REGEX.matchEntire(fileName) ?: return fileName
            val (y, mo, d, h, mi, s) = m.destructured
            val label = m.groupValues[7]
            return "$d.$mo.$y $h:$mi:$s" + if (label.isEmpty()) "" else " · $label"
        }

        fun fileName(atMs: Long, label: String, prefix: String = PREFIX, suffix: String = SUFFIX): String {
            val clean = label.filter { it.isLetterOrDigit() || it == '-' }.take(20)
            return prefix + NAME_FORMAT.get()!!.format(Date(atMs)) + (if (clean.isEmpty()) "" else "_$clean") + suffix
        }
    }
}

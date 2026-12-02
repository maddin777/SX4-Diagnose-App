package de.sx4diag.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * Protokoll aller Vorgänge am ELM327-Adapter mit Zeitstempel (gesendete Befehle, empfangene Zeilen).
 * Bei Problemen am Fahrzeug kann es aus der App geteilt werden.
 */
class TraceLog(private val clock: Clock = RealClock, private val capacity: Int = 5000) {
    private val lines = ArrayDeque<String>()
    private var t0 = clock.nowMs()
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version

    /** Rohdaten ausführlich protokollieren (jede empfangene Zeile, für Fehlersuche am Fahrzeug). */
    @Volatile
    var rawTrace: Boolean = true

    /**
     * Zusätzlicher Ausgang für jede Zeile, z. B. [TraceFileStore.append].
     * Wird im Thread des Aufrufers (oft der Bus-Thread) aufgerufen und darf deshalb nie blockieren.
     */
    @Volatile
    var sink: ((String) -> Unit)? = null

    @Synchronized
    fun log(msg: String) {
        val t = (clock.nowMs() - t0) / 1000.0
        val line = String.format(Locale.ROOT, "%9.3f  %s", t, msg)
        lines.addLast(line)
        while (lines.size > capacity) lines.removeFirst()
        _version.value = _version.value + 1
        sink?.invoke(line)
    }

    fun raw(msg: () -> String) {
        if (rawTrace) log(msg())
    }

    @Synchronized
    fun snapshot(): List<String> = lines.toList()

    /**
     * Zeitstempel ab jetzt wieder bei 0 beginnen (bei jedem Verbindungsaufbau), damit die Protokolldatei
     * nicht mit "3269.902" – Sekunden seit App-Start – anfängt. Die Zeilen im Speicher bleiben.
     */
    @Synchronized
    fun restartClock() {
        t0 = clock.nowMs()
    }

    @Synchronized
    fun clear() {
        lines.clear()
        t0 = clock.nowMs()
        _version.value = _version.value + 1
    }
}

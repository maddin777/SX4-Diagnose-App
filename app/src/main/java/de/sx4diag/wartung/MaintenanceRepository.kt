package de.sx4diag.wartung

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Das Wartungsbuch eines Prozesses: ein Stand für Wartungs-Tab und Diagnose (Fehlerscan-Einträge der Aufnahme).
 * Jede Änderung wird unter einer Sperre auf den neuesten Stand angewandt und sofort lokal gespeichert – so
 * überschreibt keiner den Eintrag des anderen mit einem älteren Stand im Speicher. Ohne Android testbar.
 * Alle Methoden außer [state] blockieren (Datei) und gehören in einen IO-Thread.
 */
class MaintenanceRepository(private val store: MaintenanceStore) {

    data class Snapshot(
        val book: MaintenanceBook = MaintenanceBook(),
        val loaded: Boolean = false,
        /** Lokale Datei unlesbar: Änderungen gesperrt, bis [replace] einen Stand setzt (sonst wären die Daten weg). */
        val loadFailed: Boolean = false,
        val loadError: String? = null,
        /** Zählt jede Änderung (update/replace), nicht das Laden – danach richtet sich die Drive-Sicherung. */
        val revision: Long = 0,
    ) {
        val writable: Boolean get() = loaded && !loadFailed
    }

    private val lock = Any()
    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    /** Lädt beim ersten Aufruf; danach nichts. */
    fun ensureLoaded(): Snapshot = synchronized(lock) {
        if (!_state.value.loaded) {
            _state.value = store.load().fold(
                onSuccess = { Snapshot(book = it, loaded = true) },
                onFailure = { Snapshot(loaded = true, loadFailed = true, loadError = it.message ?: it.toString()) },
            )
        }
        _state.value
    }

    /**
     * Wendet [f] auf den neuesten Stand an und speichert. Gesperrt (Ladefehler): nichts geändert, Fehler.
     * Schlägt nur das Speichern fehl, gilt der neue Stand trotzdem im Speicher (wie bisher), Ergebnis ist der Fehler.
     */
    fun update(f: (MaintenanceBook) -> MaintenanceBook): Result<MaintenanceBook> = synchronized(lock) {
        val s = ensureLoaded()
        if (!s.writable) return Result.failure(IllegalStateException("Wartungsbuch gesperrt: ${s.loadError}"))
        val next = f(s.book)
        _state.value = s.copy(book = next, revision = s.revision + 1)
        runCatching { store.save(next) }.map { next }
    }

    /** Ersetzt das ganze Buch (aus Drive geladen) und hebt eine Sperre nach Ladefehler auf. */
    fun replace(book: MaintenanceBook): Result<MaintenanceBook> = synchronized(lock) {
        _state.value = Snapshot(book = book, loaded = true, revision = _state.value.revision + 1)
        runCatching { store.save(book) }.map { book }
    }

    companion object {
        private val shared = mutableMapOf<String, MaintenanceRepository>()

        /** Eine Instanz je Datei und Prozess. */
        fun shared(file: File): MaintenanceRepository = synchronized(shared) {
            shared.getOrPut(file.absolutePath) { MaintenanceRepository(MaintenanceStore(file)) }
        }

        /** Das Wartungsbuch der App: filesDir/wartung/wartungsbuch.json. */
        fun ofApp(filesDir: File): MaintenanceRepository = shared(File(File(filesDir, "wartung"), "wartungsbuch.json"))
    }
}

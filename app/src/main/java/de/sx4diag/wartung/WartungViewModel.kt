package de.sx4diag.wartung

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID

data class WartungState(
    val book: MaintenanceBook = MaintenanceBook(),
    val loaded: Boolean = false,
    /** Lokale Datei war nicht lesbar: Änderungen gesperrt (sonst überschriebe ein leeres Buch alles). */
    val loadFailed: Boolean = false,
    /** Meldung für den Nutzer (z. B. Speicherfehler), null = keine. */
    val message: String? = null,
)

/**
 * Wartungsbuch der App. Die lokale Datei (filesDir/wartung/wartungsbuch.json) ist die Hauptkopie;
 * jede Änderung wird sofort gespeichert. Hat nichts mit dem Adapter oder dem Bus-Thread zu tun.
 */
class WartungViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(WartungState())
    val state: StateFlow<WartungState> = _state.asStateFlow()

    private val store = MaintenanceStore(File(File(app.filesDir, "wartung"), "wartungsbuch.json"))

    /** Schreibvorgänge nacheinander; jeder schreibt den Stand, der beim Schreiben aktuell ist (nie einen älteren). */
    private val writeLock = Mutex()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            store.load().onSuccess { b ->
                _state.update { it.copy(book = b, loaded = true) }
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        loaded = true,
                        loadFailed = true,
                        message = "Wartungsbuch konnte nicht geladen werden (${e.message}). Änderungen sind gesperrt, " +
                            "damit nichts überschrieben wird.",
                    )
                }
            }
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun newId(): String = UUID.randomUUID().toString()

    fun upsert(e: Entry) = change { it.upsert(e) }

    fun delete(id: String) = change { it.remove(id) }

    fun setCurrentKm(km: Int?) = change { it.copy(currentKm = km) }

    fun setMailTo(to: String) {
        if (to.trim() != _state.value.book.mailTo) change { it.copy(mailTo = to.trim()) }
    }

    /** null = Vorgabe aus dem Bordbuch wiederherstellen. */
    fun setInterval(itemId: String, override: IntervalOverride?) = change {
        it.copy(intervals = if (override == null) it.intervals - itemId else it.intervals + (itemId to override))
    }

    fun toggleCondition(c: Condition) = change {
        it.copy(conditions = if (c in it.conditions) it.conditions - c else it.conditions + c)
    }

    fun setSparkPlugs(v: SparkPlugs) = change { it.copy(sparkPlugs = v) }

    fun setCoolant(v: Coolant) = change { it.copy(coolant = v) }

    fun setGearOil(v: GearOil) = change { it.copy(gearOil = v) }

    fun setDrumBrakes(v: Boolean) = change { it.copy(drumBrakes = v) }

    private val writable get() = _state.value.loaded && !_state.value.loadFailed

    private fun change(f: (MaintenanceBook) -> MaintenanceBook) {
        if (!writable) return
        _state.update { s -> s.copy(book = f(s.book)) }
        persist()
    }

    private fun persist() {
        viewModelScope.launch(Dispatchers.IO) {
            writeLock.withLock {
                runCatching { store.save(_state.value.book) }.onFailure { e ->
                    _state.update { it.copy(message = "Speichern fehlgeschlagen: ${e.message}") }
                }
            }
        }
    }
}

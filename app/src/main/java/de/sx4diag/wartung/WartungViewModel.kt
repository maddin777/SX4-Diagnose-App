package de.sx4diag.wartung

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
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
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.UUID

/** Verknüpfte Datei in Google Drive (über den Android-Dateiauswahldialog, Storage Access Framework). */
data class DriveLink(
    val uri: String,
    val name: String,
    /** Zeitpunkt des letzten erfolgreichen Schreibens bzw. Ladens (ms), null = noch nie. */
    val savedAtMs: Long? = null,
    /** Letzter Fehler beim Schreiben/Lesen, null = keiner. */
    val error: String? = null,
)

/**
 * Gerade gewählte vorhandene Datei: soll sie geladen oder mit den App-Daten überschrieben werden?
 * Überschreiben nur, wenn sie leer ist oder ein lesbares SX4-Wartungsbuch – ein Lesefehler (kein Netz,
 * Datei noch nicht geladen) darf nie die einzige Sicherung zerstören.
 */
data class DriveChoice(
    val uri: String,
    val name: String,
    val fileBook: MaintenanceBook?,
    val problem: String? = null,
    val canOverwrite: Boolean = fileBook != null,
)

data class WartungState(
    val book: MaintenanceBook = MaintenanceBook(),
    val loaded: Boolean = false,
    /** Lokale Datei war nicht lesbar: Änderungen gesperrt, bis aus Drive geladen wird (sonst überschriebe ein leeres Buch alles). */
    val loadFailed: Boolean = false,
    /** Meldung für den Nutzer (z. B. Speicherfehler), null = keine. */
    val message: String? = null,
    val drive: DriveLink? = null,
    val driveChoice: DriveChoice? = null,
    val driveBusy: Boolean = false,
)

/**
 * Wartungsbuch der App (Muster T4-App). Die lokale Datei (filesDir/wartung/wartungsbuch.json) ist die
 * Hauptkopie; jede Änderung wird sofort gespeichert. Ist eine Datei in Google Drive verknüpft, wird sie
 * nach jeder Änderung überschrieben: lesbares Markdown mit den Daten als JSON-Block am Ende
 * ([MaintenanceExport.driveMarkdown]). Hat nichts mit dem Adapter oder dem Bus-Thread zu tun.
 */
class WartungViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(WartungState())
    val state: StateFlow<WartungState> = _state.asStateFlow()

    /** Ein Stand für die ganze App: auch die Diagnose schreibt hinein (Fehlerscan der Aufnahme). */
    private val repo = MaintenanceRepository.ofApp(app.filesDir)
    private val prefs = app.getSharedPreferences("wartung", Context.MODE_PRIVATE)
    private val resolver get() = getApplication<Application>().contentResolver

    /** Schreibvorgänge nacheinander; jeder schreibt den Stand, der beim Schreiben aktuell ist (nie einen älteren). */
    private val writeLock = Mutex()

    // Vor init: der Collect in init läuft sofort (Main.immediate) und darf nicht von einem späteren Initialisierer
    // überschrieben werden
    /** Zuletzt nach Drive gegebene Änderung des gemeinsamen Stands in diesem Prozess (nur im Main-Thread). */
    private var syncedRevision = 0L

    /** Änderungen nacheinander in Aufrufreihenfolge (nicht parallel auf IO, sonst überholt eine spätere die frühere). */
    private val writes = Dispatchers.IO.limitedParallelism(1)

    init {
        _state.update { it.copy(drive = loadDriveLink()) }
        // Buch, geladen, gesperrt kommen aus dem gemeinsamen Stand – auch Einträge, die die Diagnose schreibt
        viewModelScope.launch {
            repo.state.collect { r ->
                _state.update { it.copy(book = r.book, loaded = r.loaded, loadFailed = r.loadFailed) }
                // Jede Änderung nach Drive – auch Fehlerscan-Befunde, die die Diagnose schreibt (ist dieser Reiter erst
                // später offen, gleich beim Öffnen). Das bloße Laden schreibt nie: ein leeres Buch nach Datenverlust
                // überschriebe sonst die Sicherung.
                if (r.revision > syncedRevision) {
                    syncedRevision = r.revision
                    persist()
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val r = repo.ensureLoaded()
            // Offene Änderung aus einem früheren Lauf (z. B. Befund einer Aufnahme, App danach beendet): jetzt nach Drive
            if (r.writable && repo.drivePending()) persist()
            if (r.loadFailed) {
                _state.update {
                    it.copy(
                        message = "Wartungsbuch konnte nicht geladen werden (${r.loadError}). Änderungen sind gesperrt, " +
                            "damit nichts überschrieben wird. „Aus Drive laden“ stellt den Stand wieder her.",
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

    /**
     * Ändert den gemeinsamen Stand (wendet [f] auf den neuesten an, speichert lokal); Drive folgt über die Beobachtung
     * oben. Die Anzeige ändert sich sofort (wie vor Vertrag 7), damit z. B. das Empfängerfeld beim Tippen nichts verliert.
     */
    private fun change(f: (MaintenanceBook) -> MaintenanceBook) {
        if (!writable) return
        _state.update { it.copy(book = f(it.book)) }
        viewModelScope.launch(writes) {
            repo.update(f).onFailure { e -> _state.update { it.copy(message = "Speichern fehlgeschlagen: ${e.message}") } }
        }
    }

    /** Ersetzt das ganze Buch (aus Drive geladen); hebt eine Sperre nach Ladefehler auf. */
    private fun replaceBook(b: MaintenanceBook) {
        viewModelScope.launch(writes) {
            repo.replace(b).onFailure { e -> _state.update { it.copy(message = "Speichern fehlgeschlagen: ${e.message}") } }
        }
    }

    /**
     * Schreibt (falls verknüpft) nach Drive; lokal speichert schon [MaintenanceRepository]. Der Stand wird erst im
     * Lock gelesen: kommen zwei Aufträge in vertauschter Reihenfolge an, schreiben beide den neuesten Stand.
     * Aufgerufen bei jeder Änderung des gemeinsamen Stands (auch durch die Diagnose) und von Hand.
     */
    private fun persist() {
        if (!repo.state.value.writable) return
        viewModelScope.launch(Dispatchers.IO) {
            writeLock.withLock {
                val snap = repo.state.value
                val link = _state.value.drive ?: return@withLock
                if (writeDrive(link, MaintenanceExport.driveMarkdown(snap.book, LocalDate.now()))) repo.driveSynced(snap.revision)
            }
        }
    }

    // ---------------- Google Drive ----------------

    /** Neue Datei wurde im Auswahldialog angelegt: verknüpfen und sofort den Stand der App hineinschreiben. */
    fun linkNewDriveFile(uri: Uri) {
        // Nach Ladefehler nicht umverknüpfen: die neue Datei bliebe leer und die alte (gute) wäre nicht mehr verknüpft
        if (!writable) return
        if (!takePermission(uri)) return
        _state.value.drive?.takeIf { it.uri != uri.toString() }?.let { releasePermission(Uri.parse(it.uri)) }
        val link = DriveLink(uri.toString(), displayName(uri))
        saveDriveLink(link)
        _state.update { it.copy(drive = link) }
        persist()
    }

    /** Vorhandene Datei gewählt: Inhalt lesen und den Nutzer fragen, welche Seite gilt. */
    fun pickExistingDriveFile(uri: Uri) {
        if (!takePermission(uri)) return
        _state.update { it.copy(driveBusy = true) }
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) { displayName(uri) }
            val read = withContext(Dispatchers.IO) { runCatching { readUri(uri) } }
            val choice = read.fold(
                onSuccess = { text ->
                    if (text.isBlank()) {
                        DriveChoice(uri.toString(), name, fileBook = null, canOverwrite = true)
                    } else {
                        runCatching { MaintenanceExport.readDriveFile(text) }.fold(
                            onSuccess = { DriveChoice(uri.toString(), name, it) },
                            onFailure = { e -> DriveChoice(uri.toString(), name, null, problem = "kein SX4-Wartungsbuch (${e.message})", canOverwrite = false) },
                        )
                    }
                },
                onFailure = { e -> DriveChoice(uri.toString(), name, null, problem = "nicht lesbar (${e.message ?: e.javaClass.simpleName})", canOverwrite = false) },
            )
            _state.update { it.copy(driveBusy = false, driveChoice = choice) }
        }
    }

    /** Antwort auf [DriveChoice]: true = Datei laden (App-Daten ersetzen), false = Datei mit App-Daten überschreiben. */
    fun resolveDriveChoice(loadFromFile: Boolean) {
        val c = _state.value.driveChoice ?: return
        if (loadFromFile && c.fileBook == null) return
        if (!loadFromFile && (!c.canOverwrite || !writable)) return
        _state.value.drive?.takeIf { it.uri != c.uri }?.let { releasePermission(Uri.parse(it.uri)) }
        val link = DriveLink(c.uri, c.name, savedAtMs = if (loadFromFile) System.currentTimeMillis() else null)
        saveDriveLink(link)
        _state.update { it.copy(drive = link, driveChoice = null) }
        if (loadFromFile) replaceBook(c.fileBook!!) else persist()
    }

    fun cancelDriveChoice() {
        val c = _state.value.driveChoice ?: return
        // Berechtigung nur freigeben, wenn es nicht die schon verknüpfte Datei ist
        if (_state.value.drive?.uri != c.uri) releasePermission(Uri.parse(c.uri))
        _state.update { it.copy(driveChoice = null) }
    }

    /** Stand aus der verknüpften Drive-Datei laden und die App-Daten damit ersetzen (Rückfrage in der Oberfläche). */
    fun loadFromDrive() {
        val link = _state.value.drive ?: return
        _state.update { it.copy(driveBusy = true) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { MaintenanceExport.readDriveFile(readUri(Uri.parse(link.uri))) } }
            result.onSuccess { b ->
                val ok = link.copy(savedAtMs = System.currentTimeMillis(), error = null)
                saveDriveLink(ok)
                _state.update { it.copy(drive = ok, driveBusy = false) }
                replaceBook(b)
            }.onFailure { e ->
                val bad = link.copy(error = "Laden fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}")
                saveDriveLink(bad)
                _state.update { it.copy(drive = bad, driveBusy = false) }
            }
        }
    }

    /** Erneut in Drive schreiben (z. B. nach einem Fehler ohne Netz). */
    fun saveToDriveNow() = persist()

    fun unlinkDrive() {
        _state.value.drive?.let { releasePermission(Uri.parse(it.uri)) }
        prefs.edit().remove(KEY_URI).remove(KEY_NAME).remove(KEY_SAVED).remove(KEY_ERROR).apply()
        _state.update { it.copy(drive = null) }
    }

    /** @return true, wenn die Datei geschrieben wurde. */
    private fun writeDrive(link: DriveLink, text: String): Boolean {
        val uri = Uri.parse(link.uri)
        val result = runCatching {
            // "wt" kürzt die Datei; bei "w" bleiben manche Anbieter auf der alten Länge und hinten stünde Müll
            val out = resolver.openOutputStream(uri, "wt") ?: error("Datei lässt sich nicht öffnen")
            out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
        // Nur aktualisieren, wenn die Datei inzwischen nicht getrennt oder gewechselt wurde
        val current = _state.value.drive?.takeIf { it.uri == link.uri } ?: return false
        val next = result.fold(
            onSuccess = { current.copy(savedAtMs = System.currentTimeMillis(), error = null) },
            onFailure = { e -> current.copy(error = "Speichern in Drive fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}") },
        )
        saveDriveLink(next)
        _state.update { it.copy(drive = next) }
        return result.isSuccess
    }

    private fun readUri(uri: Uri): String =
        (resolver.openInputStream(uri) ?: error("Datei lässt sich nicht öffnen")).bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun takePermission(uri: Uri): Boolean = runCatching {
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }.onFailure { e ->
        _state.update { it.copy(message = "Keine dauerhafte Schreibberechtigung für diese Datei (${e.message})") }
    }.isSuccess

    private fun releasePermission(uri: Uri) {
        runCatching {
            resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

    private fun displayName(uri: Uri): String = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "Datei"

    private fun loadDriveLink(): DriveLink? {
        val uri = prefs.getString(KEY_URI, null) ?: return null
        return DriveLink(
            uri = uri,
            name = prefs.getString(KEY_NAME, null) ?: "Datei",
            savedAtMs = prefs.getLong(KEY_SAVED, 0L).takeIf { it > 0 },
            error = prefs.getString(KEY_ERROR, null),
        )
    }

    private fun saveDriveLink(l: DriveLink) {
        prefs.edit()
            .putString(KEY_URI, l.uri)
            .putString(KEY_NAME, l.name)
            .putLong(KEY_SAVED, l.savedAtMs ?: 0L)
            .apply { if (l.error == null) remove(KEY_ERROR) else putString(KEY_ERROR, l.error) }
            .apply()
    }

    // ---------------- Export ----------------

    /** Schreibt die CSV für den Mail-Anhang in cacheDir/export und gibt die Datei zurück. */
    suspend fun exportCsv(today: LocalDate): File = withContext(Dispatchers.IO) {
        val exportDir = File(getApplication<Application>().cacheDir, "export").apply { mkdirs() }
        exportDir.listFiles()?.forEach { it.delete() }
        File(exportDir, MaintenanceExport.fileName(today)).apply { writeText(MaintenanceExport.csv(_state.value.book)) }
    }

    companion object {
        /** Vorschlag im Speichern-Dialog von Drive. */
        const val DRIVE_FILE_NAME = "SX4-Wartungsbuch.md"
        private const val KEY_URI = "driveUri"
        private const val KEY_NAME = "driveName"
        private const val KEY_SAVED = "driveSavedAt"
        private const val KEY_ERROR = "driveError"
    }
}

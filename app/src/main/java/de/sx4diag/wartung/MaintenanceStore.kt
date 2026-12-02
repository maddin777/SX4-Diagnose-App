package de.sx4diag.wartung

import java.io.File

/**
 * Lokale Hauptkopie des Wartungsbuchs (filesDir/wartung/wartungsbuch.json). Ohne Android testbar.
 *
 * - Fehlt die Datei (erster Start), gibt es ein leeres Buch – der SX4 hat keine Vorbelegung.
 * - Ist sie unlesbar, liefert [load] einen Fehler; die App darf dann nicht speichern (sonst wären die
 *   Daten weg). [save] schreibt erst in eine Hilfsdatei und benennt sie dann um.
 */
class MaintenanceStore(val file: File) {

    fun load(): Result<MaintenanceBook> {
        if (!file.exists()) return Result.success(MaintenanceBook())
        return runCatching { MaintenanceJson.read(file.readText(Charsets.UTF_8)) }
    }

    fun save(book: MaintenanceBook) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(MaintenanceJson.write(book), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            // Windows/manche Dateisysteme benennen nicht über eine bestehende Datei um
            file.delete()
            check(tmp.renameTo(file)) { "Wartungsbuch konnte nicht gespeichert werden" }
        }
    }
}

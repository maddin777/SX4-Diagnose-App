package de.sx4diag.wartung

/** Woran die App erkennt, ob eine im Auswahldialog gewählte Datei wirklich in Google Drive liegt. */
object DriveLocation {
    /** Dokumentanbieter der Google-Drive-App (auch ".legacy"). */
    private const val DRIVE_AUTHORITY = "com.google.android.apps.docs.storage"

    fun isGoogleDrive(authority: String?): Boolean =
        authority == DRIVE_AUTHORITY || authority?.startsWith("$DRIVE_AUTHORITY.") == true

    /** Klartext für den Speicherort, falls nicht Drive. */
    fun describe(authority: String?): String = when {
        isGoogleDrive(authority) -> "Google Drive"
        authority == "com.android.providers.downloads.documents" -> "Downloads auf dem Handy"
        authority == "com.android.externalstorage.documents" -> "Speicher des Handys"
        authority == null -> "unbekannt"
        else -> authority
    }
}

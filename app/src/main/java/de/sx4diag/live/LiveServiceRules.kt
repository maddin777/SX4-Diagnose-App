package de.sx4diag.live

import java.util.Locale

/**
 * Wann der Vordergrunddienst läuft und was seine Benachrichtigung zeigt – ohne Android, damit testbar.
 *
 * Hintergrund: Ohne Vordergrunddienst drosselt Android eine App bei ausgeschaltetem Bildschirm und friert sie
 * nach etwa 90 s ein (echte Fahrt 04.12.2026: Abstände 3–7 s statt 1,5 s, dann Abbruch). Der Dienst läuft genau so
 * lange wie die Live-Abfrage (Reiter Werte, Aufnahme oder Dashboard).
 */
object LiveServiceRules {

    /** Was die Benachrichtigung braucht. */
    data class Status(
        val live: Boolean,
        /** Zeilen der laufenden Aufnahme; `null` = keine Aufnahme. */
        val recordingRows: Int? = null,
        val recordingStartedAtMs: Long? = null,
        val rateHz: Double = 0.0,
        val demo: Boolean = false,
    )

    fun shouldRun(s: Status): Boolean = s.live

    fun title(s: Status): String =
        (if (s.recordingRows != null) "SX4 Diagnose: Aufnahme läuft" else "SX4 Diagnose: Abfrage läuft") +
            if (s.demo) " (Demo)" else ""

    /** "123 Zeilen · 4:05 min · 1,4 /s" bzw. "1,4 /s – läuft auch bei ausgeschaltetem Bildschirm" */
    fun text(s: Status, nowMs: Long): String {
        val rate = String.format(Locale.GERMANY, "%.1f /s", s.rateHz)
        val rows = s.recordingRows ?: return "$rate – läuft auch bei ausgeschaltetem Bildschirm"
        val sec = ((nowMs - (s.recordingStartedAtMs ?: nowMs)) / 1000).coerceAtLeast(0)
        return String.format(Locale.GERMANY, "%d Zeilen · %d:%02d min · %s", rows, sec / 60, sec % 60, rate)
    }
}

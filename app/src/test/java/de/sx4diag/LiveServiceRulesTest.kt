package de.sx4diag

import de.sx4diag.live.LiveServiceRules
import de.sx4diag.live.LiveServiceRules.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveServiceRulesTest {

    @Test
    fun dienstLaeuftGenauSolangeLive() {
        assertFalse(LiveServiceRules.shouldRun(Status(live = false)))
        assertTrue(LiveServiceRules.shouldRun(Status(live = true)))
        // auch ohne Aufnahme: Dashboard-Fahrtwerte und Werte-Reiter sollen bei Bildschirm aus weiterlaufen
        assertTrue(LiveServiceRules.shouldRun(Status(live = true, recordingRows = null)))
        // eine Aufnahme ohne Live gibt es nicht (Live-Ende beendet die Aufnahme) – der Dienst richtet sich nur nach live
        assertFalse(LiveServiceRules.shouldRun(Status(live = false, recordingRows = 12)))
    }

    @Test
    fun benachrichtigung() {
        val live = Status(live = true, rateHz = 1.43)
        assertEquals("SX4 Diagnose: Abfrage läuft", LiveServiceRules.title(live))
        assertEquals("1,4 /s – läuft auch bei ausgeschaltetem Bildschirm", LiveServiceRules.text(live, 0))
        val rec = Status(live = true, recordingRows = 123, recordingStartedAtMs = 1_000, rateHz = 1.43, demo = true)
        assertEquals("SX4 Diagnose: Aufnahme läuft (Demo)", LiveServiceRules.title(rec))
        // 245 s nach Start
        assertEquals("123 Zeilen · 4:05 min · 1,4 /s", LiveServiceRules.text(rec, 246_000))
        // Uhr vor dem Start (Zeitumstellung o. ä.): nie negativ
        assertEquals("0 Zeilen · 0:00 min · 0,0 /s", LiveServiceRules.text(Status(true, 0, 5_000), 1_000))
    }
}

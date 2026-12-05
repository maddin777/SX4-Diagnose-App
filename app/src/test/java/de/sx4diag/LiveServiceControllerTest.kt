package de.sx4diag

import de.sx4diag.live.LiveServiceController
import de.sx4diag.live.LiveServiceRules.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Steuerung des Vordergrunddiensts: jedes Ende der Live-Abfrage (Anhalten, Trennen, Fehler, "Beenden",
 * Dashboard schließen) kommt im ViewModel als live = false an – hier wird geprüft, dass der Dienst dann stoppt.
 */
class LiveServiceControllerTest {

    private var now = 10_000L
    private var starts = 0
    private var stops = 0
    private var startOk = true
    private val pending = mutableListOf<Pair<Long, () -> Unit>>()

    private val c = LiveServiceController(
        start = { starts++; startOk },
        stop = { stops++ },
        nowMs = { now },
        schedule = { d, b -> pending += (now + d) to b },
    )

    private fun advance(ms: Long) {
        now += ms
        val due = pending.filter { it.first <= now }
        pending.removeAll(due)
        due.forEach { it.second() }
    }

    private val live = Status(live = true)
    private val off = Status(live = false)

    @Test
    fun startUndStoppMitLive() {
        c.onStatus(off)
        assertEquals(0, starts)
        c.onStatus(live)
        c.onStatus(live.copy(recordingRows = 3)) // weitere Updates: kein zweiter Start
        assertEquals(1, starts)
        assertTrue(c.running)
        advance(5_000)
        // Trennen / Fehler / Anhalten: live = false -> Dienst stoppt sofort (Start liegt > 1,5 s zurück)
        c.onStatus(off)
        assertEquals(1, stops)
        assertFalse(c.running)
        c.onStatus(off)
        assertEquals(1, stops)
    }

    @Test
    fun stoppKurzNachStartWirdAufgeschoben() {
        c.onStatus(live)
        advance(200)
        c.onStatus(off) // z. B. sofortiger Verbindungsfehler
        assertEquals("noch nicht gestoppt", 0, stops)
        assertTrue(c.running)
        advance(1_299)
        assertEquals(0, stops)
        advance(1)
        assertEquals("nach 1,5 s ab Start gestoppt", 1, stops)
        assertFalse(c.running)
    }

    @Test
    fun schnellWiederLiveBleibtLaufen() {
        c.onStatus(live)
        advance(300)
        c.onStatus(off) // Dashboard zu ...
        advance(100)
        c.onStatus(live) // ... und sofort wieder auf
        advance(2_000)
        assertEquals(0, stops)
        assertEquals(1, starts)
        assertTrue(c.running)
    }

    @Test
    fun beendenInDerBenachrichtigung() {
        c.onStatus(live)
        advance(10_000)
        // Dienst beendet sich selbst, danach kommt live = false aus dem ViewModel
        c.onServiceStopped()
        c.onStatus(off)
        assertEquals("kein zweites stop()", 0, stops)
        assertFalse(c.running)
        // neue Abfrage startet den Dienst wieder
        c.onStatus(live)
        assertEquals(2, starts)
    }

    @Test
    fun dienstKommtNichtInDenVordergrund() {
        // start() selbst klappt, aber der Dienst meldet danach, dass Android den Vordergrund verweigert
        c.onStatus(live)
        c.onStartFailed()
        c.onStatus(live.copy(rateHz = 1.0)) // jede Runde ein neuer Zustand
        c.onStatus(live.copy(rateHz = 1.1))
        assertEquals("kein neuer Versuch in jeder Runde", 1, starts)
        assertFalse(c.running)
        c.onStatus(off)
        c.onStatus(live)
        assertEquals("neue Abfrage versucht es wieder", 2, starts)
    }

    @Test
    fun alterAufgeschobenerStoppTrifftNeuenDienstNicht() {
        c.onStatus(live)
        advance(200)
        c.onStatus(off) // Stopp aufgeschoben (bis 1,5 s nach Start)
        c.onServiceStopped() // "Beenden" kam dazwischen
        advance(100)
        c.onStatus(live) // neuer Dienst
        advance(1_250) // hier wäre der alte Plan fällig
        assertEquals(0, stops)
        assertTrue(c.running)
        c.onStatus(off)
        advance(1_500)
        assertEquals("neuer Plan stoppt nach 1,5 s ab dem neuen Start", 1, stops)
    }

    @Test
    fun verweigerterStartWirdNichtStaendigWiederholt() {
        startOk = false
        c.onStatus(live)
        c.onStatus(live.copy(rateHz = 1.0))
        c.onStatus(live.copy(rateHz = 1.1))
        assertEquals(1, starts)
        assertFalse(c.running)
        // nächste Abfrage versucht es erneut
        startOk = true
        c.onStatus(off)
        c.onStatus(live)
        assertEquals(2, starts)
        assertTrue(c.running)
    }
}

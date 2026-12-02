package de.sx4diag

import de.sx4diag.BusRules.FailAction
import de.sx4diag.core.SingleThreadBus
import de.sx4diag.elm.ElmError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class BusRulesTest {

    @Test
    fun adapterProblemsDisconnectVehicleProblemsDoNot() {
        for (e in listOf(ElmError.TIMEOUT, ElmError.LV_RESET, ElmError.ACT_ALERT, ElmError.BUFFER_FULL)) {
            assertEquals(e.name, FailAction.DISCONNECT, BusRules.elmErrorAction(e, ConnState.CONNECTED))
        }
        // Zündung aus, PID nicht unterstützt, Befehl unbekannt: Adapter-Verbindung bleibt stehen
        for (e in listOf(
            ElmError.NO_DATA, ElmError.UNABLE_TO_CONNECT, ElmError.CAN_ERROR, ElmError.BUS_INIT_ERROR,
            ElmError.UNKNOWN_COMMAND, ElmError.STOPPED, null,
        )) {
            assertEquals(e.toString(), FailAction.KEEP_CONNECTION, BusRules.elmErrorAction(e, ConnState.CONNECTED))
        }
        assertEquals(FailAction.IGNORE, BusRules.elmErrorAction(ElmError.TIMEOUT, ConnState.DISCONNECTED))
    }

    @Test
    fun exceptionsDisconnectOnlyOnce() {
        val e = IOException("Bluetooth-Verbindung zum Adapter verloren")
        assertEquals(FailAction.DISCONNECT, BusRules.failAction(e, ConnState.CONNECTED))
        assertEquals(FailAction.DISCONNECT, BusRules.failAction(e, ConnState.CONNECTING))
        // Folgefehler, nachdem schon getrennt wurde: keine zweite FEHLER-Zeile, Meldung bleibt
        assertEquals(FailAction.IGNORE, BusRules.failAction(e, ConnState.DISCONNECTED))
    }

    @Test
    fun actionsOnlyWhenBusIsFree() {
        assertTrue(BusRules.canStartAction(ConnState.CONNECTED, null, live = false))
        assertFalse(BusRules.canStartAction(ConnState.CONNECTED, "Lese Fehlerspeicher …", live = false))
        assertFalse(BusRules.canStartAction(ConnState.CONNECTED, null, live = true))
        assertFalse(BusRules.canStartAction(ConnState.CONNECTING, null, live = false))
        assertFalse(BusRules.canStartAction(ConnState.DISCONNECTED, null, live = false))
        assertTrue(BusRules.canStartLive(ConnState.CONNECTED, null, false, setOf(0x0C)))
        assertFalse("ohne lesbare PIDs keine Live-Abfrage", BusRules.canStartLive(ConnState.CONNECTED, null, false, emptySet()))
        assertFalse(BusRules.canStartLive(ConnState.CONNECTED, null, true, setOf(0x0C)))
    }

    @Test
    fun adapterLostMessageSaysWhatToDo() {
        val msg = BusRules.userMessage(AdapterLostException("Zeitüberschreitung – Adapter antwortet nicht"))
        assertTrue(msg, msg.contains("Neu verbinden"))
        assertEquals("Kein Adapter ausgewählt", BusRules.userMessage(IOException("Kein Adapter ausgewählt")))
    }

    @Test(timeout = 20_000)
    fun allBusAccessRunsOnOneThreadWithoutOverlap() = runBlocking {
        val bus = SingleThreadBus("elm-bus-test")
        val threads = Collections.synchronizedSet(mutableSetOf<Thread>())
        val inside = AtomicInteger()
        val maxInside = AtomicInteger()
        // Viele gleichzeitige Aufrufer (wie Live-Schleife, Knöpfe und Selbsttest)
        (1..40).map { i ->
            async(Dispatchers.Default) {
                bus.run {
                    threads += Thread.currentThread()
                    val now = inside.incrementAndGet()
                    maxInside.accumulateAndGet(now) { a, b -> maxOf(a, b) }
                    Thread.sleep(2)
                    assertTrue(bus.onBusThread)
                    inside.decrementAndGet()
                    i
                }
            }
        }.awaitAll()
        bus.close()
        assertEquals(1, threads.size)
        assertTrue(threads.single().name, threads.single().name.startsWith("elm-bus-test"))
        assertEquals(1, maxInside.get())
        assertFalse(bus.onBusThread)
    }
}

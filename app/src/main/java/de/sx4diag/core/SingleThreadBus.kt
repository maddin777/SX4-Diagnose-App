package de.sx4diag.core

import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.util.concurrent.Executors

/**
 * Ein einziger Thread für alle Zugriffe auf den Adapter. Der ELM327 verarbeitet immer nur einen
 * Befehl; überlappen sich zwei (z. B. Live-Werte und "Fehler lesen"), bricht der zweite den ersten
 * mit STOPPED ab oder die Antworten vermischen sich. Der Mutex hält zusätzlich mehrteilige Aktionen
 * (Fehler + Freeze Frame + Bereitschaft) am Stück zusammen.
 */
class SingleThreadBus(val threadName: String = "elm-bus") : Closeable {

    @Volatile
    private var thread: Thread? = null

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, threadName).apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
            thread = this
        }
    }
    private val dispatcher = executor.asCoroutineDispatcher()
    private val mutex = Mutex()

    val isBusy: Boolean get() = mutex.isLocked

    /** Läuft der Aufrufer im Bus-Thread? (Identität, nicht Name: Coroutinen-Debugmodus hängt Namen an.) */
    val onBusThread: Boolean get() = thread != null && Thread.currentThread() === thread

    suspend fun <T> run(block: () -> T): T = mutex.withLock { withContext(dispatcher) { block() } }

    override fun close() = dispatcher.close()
}

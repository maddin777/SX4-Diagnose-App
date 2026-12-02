package de.sx4diag.core

/** Zeitquelle, austauschbar für schnelle Tests (virtuelle Zeit statt echtem Warten). */
interface Clock {
    fun nowMs(): Long
    fun sleepMs(ms: Long)
    fun sleepUntil(targetMs: Long) {
        val d = targetMs - nowMs()
        if (d > 0) sleepMs(d)
    }
}

object RealClock : Clock {
    override fun nowMs(): Long = System.nanoTime() / 1_000_000L
    override fun sleepMs(ms: Long) {
        if (ms > 0) Thread.sleep(ms)
    }
}

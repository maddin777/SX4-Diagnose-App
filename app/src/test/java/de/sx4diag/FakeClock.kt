package de.sx4diag

import de.sx4diag.core.Clock

/** Virtuelle Zeit, damit Zeitüberschreitungen und ATZ-Wartezeiten im Test nicht wirklich dauern. */
class FakeClock : Clock {
    var t = 0L
    override fun nowMs() = t
    override fun sleepMs(ms: Long) {
        if (ms > 0) t += ms
    }
}

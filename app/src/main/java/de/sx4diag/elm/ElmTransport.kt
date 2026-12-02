package de.sx4diag.elm

import java.io.Closeable

/**
 * Byte-Zugriff auf den ELM327-Adapter. Umgesetzt vom Bluetooth-Transport (SPP) und vom simulierten Adapter.
 *
 * Der ELM327 arbeitet zeilenweise in ASCII: Befehl + CR senden, Antwortzeilen lesen, bis das
 * Eingabezeichen '>' kommt. Das übernimmt [Elm327]; der Transport liefert nur Bytes.
 */
interface ElmTransport : Closeable {
    val description: String

    fun write(data: ByteArray)

    /** @return Byte 0..255 oder -1 bei Zeitüberschreitung */
    fun readByte(timeoutMs: Int): Int

    /** Verwirft alles, was bisher empfangen und noch nicht gelesen wurde. */
    fun clearInput()
}

package de.sx4diag.bt

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import de.sx4diag.core.TraceLog
import de.sx4diag.elm.ElmTransport
import java.io.IOException
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Gekoppeltes Bluetooth-Gerät für die Auswahl in der App. */
data class PairedDevice(val name: String, val address: String) {
    /** Name deutet auf einen OBD-Adapter hin (für die Vorauswahl). */
    val looksLikeObd: Boolean
        get() = listOf("OBD", "ELM", "VLINK", "V-LINK", "KONNWEI", "VGATE").any { name.uppercase().contains(it) }
}

/**
 * Zugriff auf Bluetooth Classic: Berechtigung, gekoppelte Geräte, Verbindung.
 * Ab Android 12 braucht die App die Laufzeit-Berechtigung BLUETOOTH_CONNECT.
 */
class BluetoothAccess(private val context: Context) {

    private val adapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    val available: Boolean get() = adapter != null

    val enabled: Boolean get() = adapter?.isEnabled == true

    fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Gekoppelte Geräte; OBD-Adapter zuerst. Wirft SecurityException ohne Berechtigung. */
    @SuppressLint("MissingPermission")
    fun pairedDevices(): List<PairedDevice> {
        val a = adapter ?: return emptyList()
        if (!hasPermission()) throw SecurityException("Bluetooth-Berechtigung fehlt")
        return a.bondedDevices.orEmpty()
            .map { PairedDevice(it.name ?: it.address, it.address) }
            .sortedWith(compareByDescending<PairedDevice> { it.looksLikeObd }.thenBy { it.name })
    }

    /** Verbindet mit dem Adapter. Blockiert einige Sekunden – nur im Bus-Thread aufrufen. */
    @SuppressLint("MissingPermission")
    fun connect(address: String, log: TraceLog): BluetoothElmTransport {
        val a = adapter ?: throw IOException("Dieses Gerät hat kein Bluetooth")
        if (!a.isEnabled) throw IOException("Bluetooth ist ausgeschaltet")
        if (!hasPermission()) throw IOException("Bluetooth-Berechtigung fehlt – bitte in der App erlauben")
        val device = a.getRemoteDevice(address)
        // Eine laufende Gerätesuche bremst den Verbindungsaufbau; ab Android 12 braucht das Abbrechen
        // BLUETOOTH_SCAN, das die App nicht anfordert – dann eben nicht
        try {
            a.cancelDiscovery()
        } catch (_: SecurityException) {
        }
        val socket = openSocket(device, log)
        return BluetoothElmTransport(socket, "${device.name ?: address} ($address)")
    }

    /**
     * Drei Wege, wie billige Nachbauten sich verbinden lassen:
     * 1. sicheres RFCOMM über die SPP-UUID (Standard),
     * 2. unsicheres RFCOMM (manche Adapter lehnen die Verschlüsselung ab),
     * 3. RFCOMM direkt auf Kanal 1 (Adapter mit fehlerhaftem SDP-Eintrag).
     */
    @SuppressLint("MissingPermission")
    private fun openSocket(device: BluetoothDevice, log: TraceLog): BluetoothSocket {
        val attempts: List<Pair<String, () -> BluetoothSocket>> = listOf(
            "SPP" to { device.createRfcommSocketToServiceRecord(SPP_UUID) },
            "SPP unsicher" to { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
            "RFCOMM Kanal 1" to {
                device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(device, 1) as BluetoothSocket
            },
        )
        var last: Exception? = null
        for ((name, create) in attempts) {
            var s: BluetoothSocket? = null
            try {
                log.log("Bluetooth: verbinde über $name …")
                s = create()
                s.connect()
                log.log("Bluetooth: verbunden über $name")
                return s
            } catch (e: Exception) {
                log.log("Bluetooth: $name fehlgeschlagen (${e.message ?: e.javaClass.simpleName})")
                try {
                    s?.close()
                } catch (_: IOException) {
                }
                last = e
            }
        }
        throw IOException("Adapter nicht erreichbar – eingeschaltet (Zündung an) und gekoppelt? (${last?.message})")
    }

    companion object {
        /** Serial Port Profile. */
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        val PERMISSIONS: Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_CONNECT) else emptyArray()
    }
}

/**
 * [ElmTransport] über einen Bluetooth-Socket. Ein eigener Lese-Thread legt empfangene Bytes in eine
 * Warteschlange; [readByte] wartet darauf mit Zeitlimit. Reißt die Verbindung ab, wirft [readByte]
 * bzw. [write] eine IOException.
 */
class BluetoothElmTransport(private val socket: BluetoothSocket, override val description: String) : ElmTransport {

    private val queue = LinkedBlockingQueue<Int>()

    @Volatile
    private var closed = false

    @Volatile
    private var lost: String? = null

    private val reader = Thread({
        val buf = ByteArray(256)
        try {
            val input = socket.inputStream
            while (!closed) {
                val n = input.read(buf)
                if (n < 0) break
                for (i in 0 until n) queue.put(buf[i].toInt() and 0xFF)
            }
        } catch (e: IOException) {
            if (!closed) lost = e.message ?: "Lesefehler"
        }
        if (!closed && lost == null) lost = "Gegenstelle hat die Verbindung beendet"
        queue.put(LOST)
    }, "bt-reader").apply {
        isDaemon = true
        start()
    }

    override fun write(data: ByteArray) {
        lost?.let { throw IOException("Bluetooth-Verbindung zum Adapter verloren ($it)") }
        socket.outputStream.write(data)
        socket.outputStream.flush()
    }

    override fun readByte(timeoutMs: Int): Int {
        val b = queue.poll(timeoutMs.toLong(), TimeUnit.MILLISECONDS) ?: return -1
        if (b == LOST) {
            queue.put(LOST) // auch spätere Aufrufe sollen es merken
            throw IOException("Bluetooth-Verbindung zum Adapter verloren (${lost ?: "unbekannt"})")
        }
        return b
    }

    override fun clearInput() {
        val keepLost = queue.contains(LOST)
        queue.clear()
        if (keepLost) queue.put(LOST)
    }

    override fun close() {
        closed = true
        try {
            socket.close()
        } catch (_: IOException) {
        }
        reader.interrupt()
    }

    private companion object {
        const val LOST = -2
    }
}

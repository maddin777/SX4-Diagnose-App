package de.sx4diag.sim

import de.sx4diag.obd.Pids

/**
 * Simulierter Suzuki SX4 (EY, M16A 1.6 VVT, Euro 5) für Demo-Modus und Tests: ein Motorsteuergerät
 * an 7E8 über CAN 11 Bit 500 kBit/s, warmer Leerlauf, ein gespeicherter Fehler (P0420, Motorkontroll-
 * leuchte an, mit Freeze Frame) und ein anstehender Fehler (P0301). Werte sind plausibel, nicht gemessen.
 */
class SimulatedSx4 : SimVehicle {
    override val protocol = 6
    override var ignitionOn = true
    override val batteryVolts = 14.1

    val vin = "TSMEYA21S00123456"

    /** Mode-01-PIDs, die der simulierte Wagen meldet (bewusst nicht alle, die die App kennt). */
    val supportedPids: Set<Int> = setOf(
        0x01, 0x03, 0x04, 0x05, 0x06, 0x07, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11, 0x13,
        0x14, 0x15, 0x1C, 0x1F, 0x20, 0x21, 0x2E, 0x2F, 0x30, 0x31, 0x33, 0x40, 0x42, 0x43, 0x44, 0x45, 0x47, 0x49, 0x4C,
    )

    private val freezeFramePids = setOf(0x02, 0x04, 0x05, 0x06, 0x07, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F, 0x11)

    var storedDtcs = mutableListOf("0420")
    var pendingDtcs = mutableListOf("0301")
    private var freezeFrameDtc: String? = "0420"
    private var monitorsReset = false
    private var tick = 0

    override fun respond(request: ByteArray): List<SimReply> {
        val r = request.map { it.toInt() and 0xFF }
        val payload: List<Int>? = when (r.firstOrNull()) {
            0x01 -> if (r.size == 2) mode01(r[1]) else null
            0x02 -> if (r.size == 3 && r[2] == 0) mode02(r[1]) else null
            0x03 -> dtcs(0x43, storedDtcs)
            0x04 -> clear()
            0x07 -> dtcs(0x47, pendingDtcs)
            0x0A -> dtcs(0x4A, storedDtcs)
            0x09 -> if (r.size == 2) mode09(r[1]) else null
            else -> listOf(0x7F, r.firstOrNull() ?: 0, 0x11) // Dienst nicht unterstützt
        }
        return if (payload == null) emptyList() else listOf(SimReply("7E8", payload.map { it.toByte() }.toByteArray()))
    }

    private fun mask(base: Int, supported: Set<Int>) = Pids.maskFor(base, supported).toList()

    private fun mode01(pid: Int): List<Int>? {
        if (pid % 0x20 == 0) {
            if (pid != 0 && pid !in supportedPids) return null
            return listOf(0x41, pid) + mask(pid, supportedPids)
        }
        if (pid !in supportedPids) return null
        tick++
        return listOf(0x41, pid) + live(pid)
    }

    private fun live(pid: Int): List<Int> = when (pid) {
        0x01 -> readiness()
        0x03 -> listOf(0x02, 0x00) // geschlossener Regelkreis
        0x04 -> listOf(56) // 22 %
        0x05 -> listOf(88 + 40)
        0x06 -> listOf(128 + 2 + (tick % 3)) // um +2 %
        0x07 -> listOf(125) // -2,3 %
        0x0B -> listOf(33)
        0x0C -> (780 + (tick % 7) * 5).let { val v = it * 4; listOf(v shr 8, v and 0xFF) }
        0x0D -> listOf(0)
        0x0E -> listOf(64 * 2 + 16) // 8° v. OT
        0x0F -> listOf(25 + 40)
        0x10 -> listOf(1, 4) // 2,60 g/s
        0x11 -> listOf(36) // 14 %
        0x13 -> listOf(0x03) // Bank 1 Sonde 1 und 2
        0x14 -> listOf(if (tick % 2 == 0) 30 else 150, 128 + 3) // Sprungsonde pendelt
        0x15 -> listOf(140, 0xFF) // Sonde hinter Kat, keine Regelung
        0x1C -> listOf(0x06) // EOBD (Europa)
        0x1F -> (300 + tick).let { listOf(it shr 8, it and 0xFF) }
        0x21 -> listOf(0, 42) // km mit Motorkontrollleuchte
        0x2E -> listOf(20)
        0x2F -> listOf(150) // 59 %
        0x30 -> listOf(12)
        0x31 -> listOf(0x01, 0x2C)
        0x33 -> listOf(99)
        0x42 -> (14100).let { listOf(it shr 8, it and 0xFF) }
        0x43 -> listOf(0, 60)
        0x44 -> listOf(0x80, 0x00)
        0x45 -> listOf(10)
        0x47 -> listOf(36)
        0x49 -> listOf(38)
        0x4C -> listOf(30)
        else -> listOf(0)
    }

    /** PID 01: Benziner; Aussetzer/Kraftstoff/Bauteile, Katalysator, Tankentlüftung, Lambdasonde, Sondenheizung. */
    private fun readiness(): List<Int> {
        val a = (if (storedDtcs.isNotEmpty()) 0x80 else 0) or storedDtcs.size
        val c = 0x65 // Bits 0, 2, 5, 6
        val d = if (monitorsReset) c else 0x04 // Tankentlüftung noch nicht abgeschlossen
        return listOf(a, 0x07, c, d)
    }

    private fun mode02(pid: Int): List<Int>? {
        if (freezeFrameDtc == null && pid != 0) return null
        if (pid == 0) return listOf(0x42, 0x00, 0x00) + mask(0, if (freezeFrameDtc == null) emptySet() else freezeFramePids)
        if (pid !in freezeFramePids) return null
        val data = when (pid) {
            0x02 -> freezeFrameDtc!!.let { listOf(it.substring(0, 2).toInt(16), it.substring(2).toInt(16)) }
            0x04 -> listOf(120) // 47 %
            0x05 -> listOf(91 + 40)
            0x06 -> listOf(128 + 6)
            0x07 -> listOf(128 + 4)
            0x0B -> listOf(62)
            0x0C -> (2450 * 4).let { listOf(it shr 8, it and 0xFF) }
            0x0D -> listOf(87)
            0x0E -> listOf(64 * 2 + 50)
            0x0F -> listOf(31 + 40)
            0x11 -> listOf(60)
            else -> return null
        }
        return listOf(0x42, pid, 0x00) + data
    }

    private fun dtcs(sid: Int, codes: List<String>): List<Int> =
        listOf(sid, codes.size) + codes.flatMap { listOf(it.substring(0, 2).toInt(16), it.substring(2).toInt(16)) }

    private fun clear(): List<Int> {
        storedDtcs.clear()
        pendingDtcs.clear()
        freezeFrameDtc = null
        monitorsReset = true
        return listOf(0x44)
    }

    private fun mode09(pid: Int): List<Int>? = when (pid) {
        0x00 -> listOf(0x49, 0x00) + mask(0, setOf(0x02))
        0x02 -> listOf(0x49, 0x02, 0x01) + vin.map { it.code }
        else -> null
    }
}

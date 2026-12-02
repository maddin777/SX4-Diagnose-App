package de.sx4diag.sim

import de.sx4diag.obd.Pids

/**
 * Simulierter Suzuki SX4 (EY, M16A 1.6 VVT, Euro 5) für Demo-Modus und Tests: ein Motorsteuergerät
 * an 7E8 über CAN 11 Bit 500 kBit/s, warmer Leerlauf.
 *
 * PID-Liste und Bereitschafts-Monitore wie beim echten Wagen des Nutzers (Car-Scanner-Export vom
 * 02.12.2026): Luftmasse statt Saugrohrdruck, Breitbandsonde vorn an PID 34, Sprungsonde hinten an
 * PID 15, keine Tankentlüftung/AGR in der Bereitschaft. Wie beim echten Lauf (02.12.2026) beantwortet
 * er weder 0902 (Fahrgestellnummer) noch 0A (permanente Fehler) – beides NO DATA.
 * Die Fehler sind erfunden (der echte Wagen hatte keine): P0420 gespeichert mit Motorkontrollleuchte
 * und Freeze Frame, P0301 anstehend.
 */
class SimulatedSx4 : SimVehicle {
    override val protocol = 6
    override var ignitionOn = true
    override val batteryVolts = 14.1

    /** Mode-01-PIDs wie beim echten Wagen (inkl. Ketten-Bits 20, 40). */
    val supportedPids: Set<Int> = setOf(
        0x01, 0x03, 0x04, 0x05, 0x06, 0x07, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11, 0x13, 0x15, 0x1C, 0x1F, 0x20,
        0x21, 0x2E, 0x30, 0x31, 0x33, 0x34, 0x40,
        0x42, 0x43, 0x45, 0x47, 0x49, 0x4A, 0x4C,
    )

    private val freezeFramePids = setOf(0x02, 0x04, 0x05, 0x06, 0x07, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11)

    var storedDtcs = mutableListOf("0420")
    var pendingDtcs = mutableListOf("0301")
    private var freezeFrameDtc: String? = "0420"
    private var cleared = false
    private var tick = 0

    override fun respond(request: ByteArray): List<SimReply> {
        val r = request.map { it.toInt() and 0xFF }
        val payload: List<Int>? = when (r.firstOrNull()) {
            0x01 -> if (r.size == 2) mode01(r[1]) else null
            0x02 -> if (r.size == 3 && r[2] == 0) mode02(r[1]) else null
            0x03 -> dtcs(0x43, storedDtcs)
            0x04 -> clear()
            0x07 -> dtcs(0x47, pendingDtcs)
            0x0A -> null // echter SX4: NO DATA
            0x09 -> if (r.size == 2) mode09(r[1]) else null
            else -> listOf(0x7F, r.firstOrNull() ?: 0, 0x11) // Dienst nicht unterstützt
        }
        return if (payload == null) emptyList() else listOf(SimReply("7E8", payload.map { it.toByte() }.toByteArray()))
    }

    private fun mask(base: Int, supported: Set<Int>) = Pids.maskFor(base, supported).toList()

    private fun word(v: Int) = listOf((v shr 8) and 0xFF, v and 0xFF)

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
        0x04 -> listOf(54 + tick % 5) // um 22 %
        0x05 -> listOf(88 + 40)
        0x06 -> listOf(128 + 1 + (tick % 4)) // um +2 %
        0x07 -> listOf(125) // -2,3 %
        0x0C -> word((760 + (tick * 7) % 50) * 4) // Leerlauf 760-810
        0x0D -> listOf(0)
        0x0E -> listOf(64 * 2 + 14 + tick % 4) // 7-9° v. OT
        0x0F -> listOf(25 + 40)
        0x10 -> word(250 + tick % 20) // 2,5-2,7 g/s
        0x11 -> listOf(36) // 14 %
        0x13 -> listOf(0x03) // Bank 1 Sonde 1 und 2
        0x15 -> listOf(140, 0xFF) // Sonde hinter dem Kat: 0,70 V, keine Regelung
        0x1C -> listOf(0x06) // EOBD
        0x1F -> word(300 + tick)
        0x21 -> word(if (cleared) 0 else 42)
        0x2E -> listOf(20)
        0x30 -> listOf(if (cleared) 0 else 12)
        0x31 -> word(if (cleared) 0 else 310)
        0x33 -> listOf(99)
        0x34 -> word(32768 - 300 + (tick * 97) % 600) + word(32768 + (tick * 13) % 40 - 20) // Lambda um 1,00
        0x42 -> word(14100)
        0x43 -> word(60)
        0x45 -> listOf(10)
        0x47 -> listOf(36)
        0x49 -> listOf(38)
        0x4A -> listOf(19)
        0x4C -> listOf(30)
        else -> listOf(0)
    }

    /**
     * PID 01, Benziner: Aussetzer/Kraftstoff/Bauteile, dazu Katalysator, Lambdasonde, Sondenheizung (C = 61).
     * Vor dem Löschen sind alle Prüfprogramme abgeschlossen, danach stehen sie auf "nicht abgeschlossen".
     */
    private fun readiness(): List<Int> {
        val a = (if (storedDtcs.isNotEmpty()) 0x80 else 0) or storedDtcs.size
        val c = 0x61
        val d = if (cleared) c else 0x00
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
            0x0C -> word(2450 * 4)
            0x0D -> listOf(87)
            0x0E -> listOf(64 * 2 + 50)
            0x0F -> listOf(31 + 40)
            0x10 -> word(1820) // 18,2 g/s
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
        cleared = true
        return listOf(0x44)
    }

    /** Wie der echte Wagen (Mitschnitt 02.12.2026): 0902 bleibt ohne Antwort -> NO DATA, keine Fahrgestellnummer. */
    @Suppress("UNUSED_PARAMETER")
    private fun mode09(pid: Int): List<Int>? = null
}

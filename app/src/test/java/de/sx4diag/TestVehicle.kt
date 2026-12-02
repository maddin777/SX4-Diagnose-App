package de.sx4diag

import de.sx4diag.elm.ElmFrames
import de.sx4diag.sim.SimReply
import de.sx4diag.sim.SimVehicle

/** Fahrzeug für Tests: feste Antworten je Anfrage ("0100" -> Kopfzeile + Nutzdaten). */
class TestVehicle(override val protocol: Int = 6) : SimVehicle {
    override var ignitionOn = true
    override val batteryVolts = 12.4
    private val answers = mutableMapOf<String, List<SimReply>>()

    fun on(request: String, vararg replies: Pair<String, String>): TestVehicle {
        answers[request] = replies.map { (ecu, data) -> SimReply(ecu, bytes(data)) }
        return this
    }

    override fun respond(request: ByteArray): List<SimReply> =
        answers[request.joinToString("") { "%02X".format(it) }] ?: emptyList()
}

fun bytes(hex: String): ByteArray = ElmFrames.hexToBytes(hex.replace(" ", ""))

fun ByteArray.hex(): String = joinToString(" ") { "%02X".format(it) }

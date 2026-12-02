package de.sx4diag.elm

/**
 * Adapter-Selbsttest: Was für ein Adapter steckt da wirklich? Fragt Kennung (ATI, AT@1), Spannung
 * und Protokoll (ATDPN) ab, prüft, welche AT-Befehle mit '?' abgelehnt werden, und sammelt die
 * beobachteten Eigenheiten (Echo trotz ATE0 usw.).
 *
 * Es werden nur Befehle ohne Nebenwirkung gesendet – nie ATMA (Mitlesen), ATWS/ATD, ATBRD oder
 * ATPP..SV (Dauerhafte Einstellungen). Am Ende wird die normale Init-Folge erneut ausgeführt.
 */
class AdapterCheck(private val elm: Elm327) {

    enum class Verdict(val text: String) {
        GOOD("Adapter verhält sich wie ein ELM327"),
        USABLE("Nachbau mit Eigenheiten – für OBD-II-Diagnose brauchbar"),
        UNSUITABLE("Adapter für OBD-II-Diagnose ungeeignet"),
    }

    data class Report(
        val verdict: Verdict,
        val version: String?,
        val deviceDescription: String?,
        val voltage: String?,
        val protocol: Int?,
        /** Auszug: was die geprüften Befehle zurückgeliefert haben, "?" = abgelehnt. */
        val answers: Map<String, String>,
        val rejected: List<String>,
        /** Befehle, die einen Wert liefern sollten, aber nur "OK" zurückgaben (Befehl vorgetäuscht). */
        val fakeOk: List<String>,
        val quirks: Set<ElmQuirk>,
        val vehicleReachable: Boolean,
        val notes: List<String>,
    )

    fun run(): Report {
        val notes = mutableListOf<String>()
        val init = elm.init()
        if (!init.ok) {
            notes += init.message
            return Report(
                Verdict.UNSUITABLE, elm.version, null, null, null, emptyMap(),
                elm.rejectedCommands.toList(), emptyList(), elm.quirks, vehicleReachable = false, notes = notes,
            )
        }

        val answers = LinkedHashMap<String, String>()
        for (cmd in PROBES) {
            answers[cmd] = when (val r = elm.command(cmd)) {
                is ElmResponse.Ok -> r.lines.joinToString(" / ")
                is ElmResponse.Error -> if (r.kind == ElmError.UNKNOWN_COMMAND) "?" else r.kind.text
            }
        }
        // Wert-Befehle, auf die nur "OK" kommt: der Adapter tut so, als könne er sie
        val fakeOk = VALUE_PROBES.filter { Elm327.norm(answers[it].orEmpty()) == "OK" }
        val description = answers["AT@1"]?.takeIf { it != "?" && "AT@1" !in fakeOk }
        val voltage = answers["ATRV"]?.takeIf { it != "?" && it.isNotBlank() && "ATRV" !in fakeOk }

        // Fahrzeug ansprechen (Zündung an nötig): zeigt das Protokoll und Eigenheiten in Datenzeilen
        val vehicle = elm.obd("0100")
        val reachable = vehicle is ObdResult.Ok && vehicle.messages.isNotEmpty()
        if (reachable) {
            if (elm.protocolNumber == null) elm.readProtocol()
        } else {
            val why = (vehicle as? ObdResult.Error)?.kind?.text ?: "keine verwertbare Antwort"
            notes += "Fahrzeug nicht erreicht ($why) – für den Adaptertest nicht schlimm, für die Diagnose Zündung einschalten."
        }

        val rejected = elm.rejectedCommands.toList()
        val quirks = elm.quirks.toSet()
        if (elm.version?.contains("v1.5", ignoreCase = true) == true) {
            notes += "Kennung v1.5: ELM Electronics hat nie eine Version 1.5 gebaut – sicher ein Nachbau."
        }
        if ("AT@1" in rejected) notes += "AT@1 abgelehnt: ein echter ELM327 kennt AT@1 – typisch für Nachbauten."
        if (rejected.isNotEmpty()) notes += "Abgelehnte Befehle: ${rejected.joinToString(", ")}"
        if (fakeOk.isNotEmpty()) {
            notes += "Nur „OK“ statt eines Werts: ${fakeOk.joinToString(", ")} – der Adapter nimmt Befehle an, " +
                "die er nicht ausführt (typisch für Nachbauten). Für die OBD-Diagnose unerheblich."
        }
        quirks.filter { it != ElmQuirk.REJECTED_AT }.forEach { notes += "Eigenheit: ${it.text}" }
        val protocol = elm.protocolNumber

        val verdict = if (rejected.isEmpty() && quirks.isEmpty() && fakeOk.isEmpty()) Verdict.GOOD else Verdict.USABLE

        // Zustand wiederherstellen, als wäre nichts gewesen
        val again = elm.init()
        if (!again.ok) notes += "Erneute Init nach dem Test fehlgeschlagen: ${again.message}"

        return Report(
            verdict = if (again.ok) verdict else Verdict.UNSUITABLE,
            version = elm.version,
            deviceDescription = description,
            voltage = voltage,
            protocol = protocol,
            answers = answers,
            rejected = rejected,
            fakeOk = fakeOk,
            quirks = quirks,
            vehicleReachable = reachable,
            notes = notes,
        )
    }

    companion object {
        /** Nur lesende Befehle bzw. Befehle, die den Standardwert setzen. */
        val PROBES = listOf("ATI", "AT@1", "ATDP", "ATDPN", "ATRV", "ATIGN", "ATCS", "ATPPS", "ATAT1", "ATCAF1")

        /** Davon diejenigen, die einen Wert liefern müssen (bei ATAT1/ATCAF1 ist "OK" richtig). */
        val VALUE_PROBES = listOf("ATI", "AT@1", "ATDP", "ATDPN", "ATRV", "ATIGN", "ATCS", "ATPPS")
    }
}

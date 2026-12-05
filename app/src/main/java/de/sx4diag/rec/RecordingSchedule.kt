package de.sx4diag.rec

/**
 * Welche PIDs eine Live-Runde liest – ohne Android, damit testbar. Nur im Bus-Thread benutzen (hält den Reihum-Stand).
 *
 * - Ohne Aufnahme: genau die Auswahl (Werte-Tab bzw. Dashboard-Seite), wie bisher.
 * - Mit Aufnahme: die Auswahl plus [FAST] (Kontext und Verbrauch, der dieselbe Runde braucht) in jeder Runde
 *   ("schneller Satz"); die übrigen Aufnahme-PIDs reihum, [perRound] je Runde. So hat die CSV alle Werte, die
 *   sichtbare Seite bleibt aber schnell. Jeder übrige PID kommt spätestens alle ceil(übrige / perRound) Runden.
 *
 * Rechnung am Auto (eine Anfrage 70–130 ms, Pause 50 ms je Runde): Runde ≈ (schnell + perRound) × Anfragezeit + 50 ms.
 * 10 schnelle, 16 übrige: Runde 1,0–1,9 s, jeder übrige Wert alle 4–7,5 s.
 */
class RecordingSchedule(val perRound: Int = 4) {

    init {
        require(perRound > 0)
    }

    /** Zuletzt gelesener übriger PID; die nächste Runde macht mit dem nächstgrößeren weiter. */
    private var lastRest = -1

    /**
     * @param selection angezeigte PIDs (Werte-Auswahl oder Dashboard-Seite)
     * @param recording Spalten der laufenden Aufnahme, leer = keine Aufnahme
     */
    fun next(selection: Set<Int>, recording: Set<Int>): Set<Int> {
        if (recording.isEmpty()) return selection
        val fast = selection + (FAST intersect recording)
        val rest = (recording - fast).sorted()
        if (rest.isEmpty()) return fast
        // nach PID statt nach Position weiterzählen: wechselt die Seite (andere übrige PIDs), läuft die Reihe trotzdem weiter
        val from = rest.indexOfFirst { it > lastRest }.let { if (it < 0) 0 else it }
        val picked = (0 until minOf(perRound, rest.size)).map { rest[(from + it) % rest.size] }
        lastRest = picked.last()
        return fast + picked
    }

    companion object {
        /** Kühlmittel, Drehzahl, Geschwindigkeit (Kontext jeder Zeile) und Luftmasse, Lambda (Verbrauch). */
        val FAST: Set<Int> = setOf(0x05, 0x0C, 0x0D, 0x10, 0x34)

        /**
         * Spalten einer neuen Aufnahme: alle anzeigbaren PIDs des Fahrzeugs, unabhängig von Seite oder Auswahl
         * (der Fahrt vom 05.12.2026 fehlten sonst 06/07/15). Nur wenn das Fahrzeug keine meldet, die Auswahl.
         */
        fun recordingPids(vehicleLivePids: Set<Int>, selection: Set<Int>): Set<Int> =
            vehicleLivePids.ifEmpty { selection }

        /**
         * Was Werte-Liste und Dashboard aus einer Runde zeigen: nur die Auswahl. Die reihum gelesenen Aufnahme-Werte
         * kämen sonst jede 5. Runde dazu und verschwänden wieder (Flackern).
         */
        fun <T : Any> shown(round: List<T>, selection: Set<Int>, pid: (T) -> Int): List<T> = round.filter { pid(it) in selection }
    }
}

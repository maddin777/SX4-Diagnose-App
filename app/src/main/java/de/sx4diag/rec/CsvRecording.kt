package de.sx4diag.rec

import de.sx4diag.LiveValue
import de.sx4diag.obd.Pids
import de.sx4diag.obd.Reading
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * CSV-Format der Aufzeichnung, ausgelegt auf deutsches Excel (aus der T4-App): Semikolon als Trenner,
 * Dezimalkomma, UTF-8 mit BOM.
 */
object CsvFormat {
    const val SEP = ";"

    /** Byte-Order-Mark: ohne ihn zeigt Excel "°C" und Umlaute falsch an. */
    const val BOM = "﻿"

    private val TIME_OF_DAY = DateTimeFormatter.ofPattern("HH:mm:ss,SSS", Locale.GERMANY)

    /** Spaltenname aus Bezeichnung und Einheit, z. B. "Drehzahl [1/min]". */
    fun column(label: String, unit: String): String = if (unit.isBlank()) label else "$label [$unit]"

    fun number(v: Double, decimals: Int): String = String.format(Locale.GERMANY, "%.${decimals}f", v)

    /** Zelle wie in der App, aber ohne Einheit (die steht im Kopf); Zustände als Text. */
    fun cell(r: Reading): String = r.text ?: number(r.value, r.decimals)

    fun timeOfDay(atMs: Long, zone: ZoneId): String = TIME_OF_DAY.format(Instant.ofEpochMilli(atMs).atZone(zone))

    fun line(cells: List<String>): String = cells.joinToString(SEP) { escape(it) }

    /** Felder mit Trenner, Anführungszeichen oder Zeilenumbruch in Anführungszeichen setzen. */
    fun escape(s: String): String =
        if (s.contains(SEP) || s.contains('"') || s.contains('\n') || s.contains('\r')) "\"" + s.replace("\"", "\"\"") + "\"" else s
}

/**
 * Schreibt die Live-Durchläufe als CSV: eine Kopfzeile, dann eine Zeile je Durchlauf. Die Spalten stehen ab dem
 * Start fest (alle Spalten der gewählten PIDs in Leserichtung, dazu der berechnete Verbrauch, wenn die Luftmasse
 * dabei ist); fehlt ein Wert in einem Durchlauf, bleibt die Zelle leer. Die Zeit steht für das Ende des Durchlaufs –
 * die Werte eines Durchlaufs sind nacheinander gelesen (je etwa 100 ms).
 */
class LiveRecorder(
    pids: Set<Int>,
    /** Wanduhr (ms) beim Start; "Zeit [s]" zählt ab hier. */
    val startedAtMs: Long,
    private val write: (String) -> Unit,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    /** Gleiche Reihenfolge wie das Lesen ([de.sx4diag.obd.ObdClient.readLive]). */
    private val defs = Pids.all.keys.filter { it in pids }.sorted().map { Pids.all.getValue(it) }
    private val withFuel = 0x10 in pids

    val columns: List<String> =
        listOf("Zeit [s]", "Uhrzeit") +
            defs.flatMap { d -> d.columns.map { CsvFormat.column(it.label, it.unit) } } +
            if (withFuel) listOf(FUEL_LPH, FUEL_L100) else emptyList()

    var rows = 0
        private set

    init {
        write(CsvFormat.BOM + CsvFormat.line(columns))
    }

    fun add(values: List<LiveValue>, atMs: Long) {
        val byPid = values.associateBy { it.pid }
        val cells = mutableListOf(CsvFormat.number((atMs - startedAtMs) / 1000.0, 3), CsvFormat.timeOfDay(atMs, zone))
        for (d in defs) {
            val readings = byPid[d.pid]?.value?.readings.orEmpty()
            d.columns.forEach { c -> cells += readings.firstOrNull { it.label == c.label }?.let(CsvFormat::cell) ?: "" }
        }
        if (withFuel) {
            val f = Fuel.fromRound(values)
            cells += f?.let { CsvFormat.number(it.litersPerHour, 2) } ?: ""
            cells += f?.litersPer100Km?.let { CsvFormat.number(it, 1) } ?: ""
        }
        write(CsvFormat.line(cells))
        rows++
    }

    companion object {
        const val FUEL_LPH = "Verbrauch berechnet [l/h]"
        const val FUEL_L100 = "Verbrauch berechnet [l/100 km]"
    }
}

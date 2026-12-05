package de.sx4diag.rec

/** Eine Lücke zwischen zwei Zeilen einer Aufnahme (Sekunden ab Aufnahmebeginn). */
data class Gap(val fromS: Double, val toS: Double) {
    val lengthS: Double get() = toS - fromS
}

/** Zeitliche Güte einer Aufnahme: Zeilen, Dauer, üblicher Abstand, Lücken. */
data class GapReport(
    val rows: Int,
    /** Zeit der letzten Zeile ("Zeit [s]"). */
    val endS: Double,
    /** Median der Abstände zwischen zwei Zeilen. */
    val medianIntervalS: Double,
    /** Größter Abstand zwischen zwei Zeilen (0 bei weniger als zwei Zeilen). */
    val maxIntervalS: Double,
    /** Abstände über der Schwelle. */
    val gaps: List<Gap>,
)

/**
 * Wertet die Spalte "Zeit [s]" einer CSV-Aufnahme aus. Zweck: belegen, ob eine Aufnahme durchläuft oder ob Android
 * die App gedrosselt hat (Bildschirm aus ohne Vordergrunddienst: Abstände 3–7 s statt ~1,5 s, dann Abbruch –
 * echte Fahrt 04.12.2026).
 */
object RecordingGaps {
    /** Ab hier zählt ein Abstand als Lücke: zwei normale Runden mit allen Werten dauern höchstens ~2,6 s. */
    const val DEFAULT_THRESHOLD_S = 3.0

    fun analyze(csv: String, thresholdS: Double = DEFAULT_THRESHOLD_S): GapReport {
        val times = csv.removePrefix(CsvFormat.BOM).lineSequence()
            .map { it.trimEnd('\r') }
            .drop(1) // Kopfzeile
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { line -> line.substringBefore(CsvFormat.SEP).replace(',', '.').toDoubleOrNull() }
            .toList()
        if (times.isEmpty()) return GapReport(0, 0.0, 0.0, 0.0, emptyList())
        val intervals = times.zipWithNext { a, b -> b - a }
        val median = intervals.sorted().let { if (it.isEmpty()) 0.0 else it[it.size / 2] }
        val gaps = times.zipWithNext().filter { (a, b) -> b - a > thresholdS }.map { (a, b) -> Gap(a, b) }
        return GapReport(times.size, times.last(), median, intervals.maxOrNull() ?: 0.0, gaps)
    }
}

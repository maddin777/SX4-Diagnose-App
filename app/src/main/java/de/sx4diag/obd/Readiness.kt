package de.sx4diag.obd

/** Ein Prüfprogramm (Monitor) der Abgasüberwachung. */
data class Monitor(val name: String, val supported: Boolean, val complete: Boolean)

/**
 * Mode 01 PID 01: Motorkontrollleuchte, Anzahl Fehler und Bereitschaftsstatus (wichtig für die AU).
 * Achtung Bitlogik: In Byte B (Bits 4-6) und Byte D steht 1 für "noch NICHT abgeschlossen".
 */
data class Readiness(
    val milOn: Boolean,
    val dtcCount: Int,
    val sparkIgnition: Boolean,
    val monitors: List<Monitor>,
) {
    val supported: List<Monitor> get() = monitors.filter { it.supported }
    val allComplete: Boolean get() = supported.all { it.complete }
    val incomplete: List<Monitor> get() = supported.filter { !it.complete }

    companion object {
        private val CONTINUOUS = listOf("Zündaussetzer", "Kraftstoffsystem", "Bauteile")

        private val SPARK = listOf(
            "Katalysator", "Beheizter Katalysator", "Tankentlüftung", "Sekundärluftsystem",
            "Klimaanlage (Kältemittel)", "Lambdasonde", "Lambdasondenheizung", "Abgasrückführung / VVT",
        )

        private val COMPRESSION = listOf(
            "NMHC-Katalysator", "NOx-Nachbehandlung", null, "Ladedruck",
            null, "Abgassensor", "Partikelfilter", "Abgasrückführung / VVT",
        )

        fun decode(a: Int, b: Int, c: Int, d: Int): Readiness {
            val spark = (b shr 3) and 1 == 0
            val monitors = mutableListOf<Monitor>()
            for (i in 0..2) {
                monitors += Monitor(CONTINUOUS[i], supported = (b shr i) and 1 == 1, complete = (b shr (i + 4)) and 1 == 0)
            }
            val names = if (spark) SPARK else COMPRESSION
            for (i in 0..7) {
                val name = names[i] ?: continue
                monitors += Monitor(name, supported = (c shr i) and 1 == 1, complete = (d shr i) and 1 == 0)
            }
            return Readiness(milOn = (a shr 7) and 1 == 1, dtcCount = a and 0x7F, sparkIgnition = spark, monitors = monitors)
        }
    }
}

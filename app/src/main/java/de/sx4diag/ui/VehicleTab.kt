package de.sx4diag.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import de.sx4diag.BusRules
import de.sx4diag.ConnState
import de.sx4diag.DiagViewModel
import de.sx4diag.UiState
import de.sx4diag.obd.Readiness

@Composable
fun VehicleTab(state: UiState, vm: DiagViewModel) {
    TabColumn {
        if (state.connection != ConnState.CONNECTED) {
            Text("Erst im Reiter Verbindung verbinden (oder Demo-Modus einschalten).")
            return@TabColumn
        }
        val v = state.vehicle
        SectionCard("Fahrzeug") {
            if (v == null || !v.reachable) {
                Text(v?.error ?: "Noch nicht gelesen.")
            } else {
                if (v.vin != null) {
                    InfoRow("Fahrgestellnummer", v.vin)
                } else {
                    // Kurz in der Zeile, Begründung darunter (langer Text quetschte sonst die Bezeichnung)
                    // "nicht geliefert" nur, wenn der Wagen schweigt (NO DATA); bei Adapter-/Busfehlern "nicht lesbar"
                    val notDelivered = v.vinError?.startsWith("vom Fahrzeug nicht geliefert") == true
                    InfoRow("Fahrgestellnummer", if (notDelivered) "nicht geliefert" else "nicht lesbar")
                    v.vinError?.let { Hint(it) }
                }
                InfoRow("Protokoll", v.protocolName)
                InfoRow("Gemeldete Messwerte", "${v.supportedPids.size} PIDs, davon ${v.livePids.size} anzeigbar")
            }
            OutlinedButton(
                onClick = vm::readVehicle,
                enabled = BusRules.canStartAction(state.connection, state.busy, state.live),
            ) { Text("Fahrzeug lesen") }
        }
        val rd = state.faults?.readiness ?: v?.readiness
        if (rd != null) ReadinessCard(rd) else v?.readinessError?.let { SectionCard("Bereitschaft (AU)") { Text(it) } }
    }
}

@Composable
fun ReadinessCard(rd: Readiness) {
    // Für die AU zählen beide: alle Prüfprogramme fertig UND Motorkontrollleuchte aus
    val ok = rd.allComplete && !rd.milOn
    SectionCard(
        "Bereitschaft (AU)",
        container = if (ok) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
    ) {
        InfoRow(
            "Motorkontrollleuchte", if (rd.milOn) "AN" else "aus",
            valueColor = if (rd.milOn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        InfoRow("Bestätigte Fehler", rd.dtcCount.toString())
        InfoRow("Motorart", if (rd.sparkIgnition) "Benziner" else "Diesel")
        Text(
            if (rd.allComplete) "Alle unterstützten Prüfprogramme abgeschlossen."
            else "Noch nicht abgeschlossen: ${rd.incomplete.joinToString(", ") { it.name }}",
            style = MaterialTheme.typography.titleSmall,
        )
        if (rd.milOn) {
            Text(
                "Motorkontrollleuchte an: Damit besteht der Wagen die AU nicht, auch wenn alles abgeschlossen ist.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        rd.supported.forEach { m -> InfoRow(m.name, if (m.complete) "✓ fertig" else "✗ offen") }
        val unsupported = rd.monitors.filter { !it.supported }
        if (unsupported.isNotEmpty()) Hint("Nicht vorhanden: ${unsupported.joinToString(", ") { it.name }}")
        Hint("Offene Prüfprogramme werden durch normales Fahren (Warmlauf, Überland, Leerlauf) abgeschlossen. Mit offenen Programmen kann die AU scheitern.")
    }
}

package de.sx4diag.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.sx4diag.BusRules
import de.sx4diag.ConnState
import de.sx4diag.DiagViewModel
import de.sx4diag.UiState
import de.sx4diag.obd.Pids

@Composable
fun LiveTab(state: UiState, vm: DiagViewModel) {
    // Abgewählte PIDs (als Liste, damit rememberSaveable sie speichern kann); leer = alle
    var deselected by rememberSaveable { mutableStateOf(listOf<Int>()) }
    var showSelection by rememberSaveable { mutableStateOf(false) }

    TabColumn {
        if (state.connection != ConnState.CONNECTED) {
            Text("Erst im Reiter Verbindung verbinden (oder Demo-Modus einschalten).")
            return@TabColumn
        }
        val available = state.vehicle?.livePids.orEmpty()
        if (available.isEmpty()) {
            Text("Das Fahrzeug meldet keine Messwerte, die die App umrechnen kann (Fahrzeug erreicht? Reiter Fahrzeug).")
            return@TabColumn
        }
        val selection = available - deselected.toSet()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state.live) {
                OutlinedButton(onClick = vm::stopLive) { Text("Anhalten") }
            } else {
                Button(
                    onClick = { vm.startLive(selection) },
                    enabled = BusRules.canStartLive(state.connection, state.busy, state.live, selection),
                ) { Text("Live starten") }
            }
            TextButton(onClick = { showSelection = !showSelection }) {
                Text("Auswahl (${selection.size}/${available.size}) " + if (showSelection) "▲" else "▼", maxLines = 1)
            }
        }
        // Eigene Zeile: neben den Knöpfen drückte die Rate bei großer Schrift "Auswahl" aus dem Bild
        if (state.live) Text(String.format(java.util.Locale.GERMANY, "%.1f Durchläufe/s", state.liveRateHz))
        Hint("Angezeigt wird nur, was der Wagen als unterstützt meldet. Weniger Werte = schnellere Anzeige.")

        if (showSelection) {
            SectionCard("Messwerte auswählen") {
                if (state.live) Hint("Änderungen gelten beim nächsten Start.")
                available.forEach { pid ->
                    val on = pid !in deselected
                    Row(
                        Modifier.fillMaxWidth().toggleable(value = on, onValueChange = {
                            deselected = if (it) deselected - pid else deselected + pid
                        }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = null)
                        Text(Pids.all[pid]?.name ?: "PID %02X".format(pid))
                    }
                }
            }
        }

        if (state.liveValues.isNotEmpty()) {
            SectionCard("Werte") {
                state.liveValues.forEach { lv ->
                    val v = lv.value
                    if (v == null) {
                        InfoRow(Pids.all[lv.pid]?.name ?: "PID %02X".format(lv.pid), "– (${lv.error})")
                    } else {
                        v.readings.forEach { InfoRow(it.label, it.formatted()) }
                    }
                }
            }
        } else if (!state.live) {
            Hint("Noch keine Werte. „Live starten“ liest die gewählten Werte reihum.")
        }
        if (!state.demoMode) {
            Text(
                "Während der Fahrt nicht aufs Handy schauen – Beifahrer oder Halterung.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

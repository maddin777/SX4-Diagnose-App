package de.sx4diag.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.sx4diag.BusRules
import de.sx4diag.ConnState
import de.sx4diag.DiagViewModel
import de.sx4diag.UiState
import de.sx4diag.core.TraceFileStore
import de.sx4diag.obd.Pids
import de.sx4diag.rec.CsvFormat
import de.sx4diag.rec.Fuel
import java.io.File

@Composable
fun LiveTab(state: UiState, vm: DiagViewModel, onDashboard: () -> Unit = {}) {
    // Abgewählte PIDs (als Liste, damit rememberSaveable sie speichern kann); leer = alle
    var deselected by rememberSaveable { mutableStateOf(listOf<Int>()) }
    var showSelection by rememberSaveable { mutableStateOf(false) }

    val recordings by vm.recordings.collectAsState()

    TabColumn {
        if (state.connection == ConnState.CONNECTED && !state.vehicle?.livePids.isNullOrEmpty()) {
            Button(onClick = onDashboard) { Text("Dashboard (Vollbild)") }
            Hint("Große Kacheln mit Deutung jedes Werts, Seiten zum Wischen, Fahrtwerte. Liest je Seite nur deren Werte.")
        }
        LiveContent(state, vm, deselected, { deselected = it }, showSelection, { showSelection = it })
        RecordingsCard(recordings, recordingRunning = state.recording != null, vm)
    }
}

@Composable
private fun LiveContent(
    state: UiState,
    vm: DiagViewModel,
    deselected: List<Int>,
    setDeselected: (List<Int>) -> Unit,
    showSelection: Boolean,
    setShowSelection: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.connection != ConnState.CONNECTED) {
            Text("Erst im Reiter Verbindung verbinden (oder Demo-Modus einschalten).")
            return@Column
        }
        val available = state.vehicle?.livePids.orEmpty()
        if (available.isEmpty()) {
            Text("Das Fahrzeug meldet keine Messwerte, die die App umrechnen kann (Fahrzeug erreicht? Reiter Fahrzeug).")
            return@Column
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
            TextButton(onClick = { setShowSelection(!showSelection) }) {
                Text("Auswahl (${selection.size}/${available.size}) " + if (showSelection) "▲" else "▼", maxLines = 1)
            }
        }
        // Eigene Zeile: neben den Knöpfen drückte die Rate bei großer Schrift "Auswahl" aus dem Bild
        if (state.live) Text(String.format(java.util.Locale.GERMANY, "%.1f Durchläufe/s", state.liveRateHz))
        Hint("Angezeigt wird nur, was der Wagen als unterstützt meldet. Weniger Werte = schnellere Anzeige.")
        if (state.live) RecordingControls(state, vm)

        if (showSelection) {
            SectionCard("Messwerte auswählen") {
                if (state.live) Hint("Änderungen gelten beim nächsten Start.")
                available.forEach { pid ->
                    val on = pid !in deselected
                    Row(
                        Modifier.fillMaxWidth().toggleable(value = on, onValueChange = {
                            setDeselected(if (it) deselected - pid else deselected + pid)
                        }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = null)
                        Text(Pids.all[pid]?.name ?: "PID %02X".format(pid))
                    }
                }
            }
        }

        state.fuel?.let { f ->
            SectionCard("Verbrauch (berechnet)") {
                InfoRow("Momentan", CsvFormat.number(f.litersPerHour, 2) + " l/h")
                InfoRow(
                    "Auf 100 km",
                    f.litersPer100Km?.let { CsvFormat.number(it, 1) + " l/100 km" } ?: "– (erst ab ${Fuel.MIN_SPEED_KMH.toInt()} km/h)",
                )
                if (f.overrun) Hint("Schubabschaltung: kein Gas, die Einspritzung ist aus.")
                Hint(
                    "Aus Luftmasse und Lambda" + (if (f.lambda == null) " (nicht gemessen, mit 1,0)" else "") +
                        ", Super E5 – Schätzung, etwa ±10 %.",
                )
            }
        }

        if (state.liveValues.isNotEmpty()) {
            SectionCard("Werte") {
                state.liveValues.forEach { lv ->
                    val v = lv.value
                    if (v == null) {
                        InfoRow(Pids.all[lv.pid]?.name ?: "PID %02X".format(lv.pid), "– (${lv.error})")
                    } else {
                        v.readings.forEach { r ->
                            if (r.text != null) {
                                // Zustand als Satz: Bezeichnung darüber, sonst bricht sie mitten im Wort um
                                Column {
                                    Text(r.label, style = MaterialTheme.typography.bodyMedium)
                                    Text(r.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            } else {
                                InfoRow(r.label, r.formatted())
                            }
                        }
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

/** Aufnahme starten/beenden, mit Dauer und Zeilen. */
@Composable
private fun RecordingControls(state: UiState, vm: DiagViewModel) {
    val r = state.recording
    if (r == null) {
        OutlinedButton(onClick = vm::startRecording) { Text("● Aufnahme starten") }
        Hint(
            "Nimmt alle Werte des Wagens als CSV auf (eine Zeile je Durchlauf, für Excel): die gewählten in jeder " +
                "Zeile, die übrigen reihum. Liest bei Start und Ende die Fehler (nur lesen) und trägt sie ins Wartungsbuch ein (nicht im Demo-Modus).",
        )
    } else {
        Button(
            onClick = vm::stopRecording,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) { Text("■ Aufnahme beenden") }
        val sec = ((System.currentTimeMillis() - r.startedAtMs) / 1000).coerceAtLeast(0)
        Text(
            "Aufnahme läuft: %d:%02d min · %d Zeilen".format(sec / 60, sec % 60, r.rows),
            color = MaterialTheme.colorScheme.error,
        )
        Hint("Der Bildschirm bleibt an, solange aufgenommen wird. „Anhalten“ beendet auch die Aufnahme.")
    }
}

/** Gespeicherte Aufzeichnungen, neueste zuerst, mit Teilen und Löschen. */
@Composable
private fun RecordingsCard(files: List<de.sx4diag.RecordingFile>, recordingRunning: Boolean, vm: DiagViewModel) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf<File?>(null) }
    SectionCard("Aufzeichnungen") {
        if (files.isEmpty()) {
            Hint("Noch keine Aufzeichnung. Während „Live“ läuft: „Aufnahme starten“.")
        }
        files.forEachIndexed { i, rf ->
            val f = rf.file
            val running = recordingRunning && i == 0
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(TraceFileStore.displayName(f.name), style = MaterialTheme.typography.bodyMedium)
                    val size = String.format(java.util.Locale.GERMANY, "%.1f KB", rf.bytes / 1024.0)
                    Text(if (running) "$size · läuft" else size, style = MaterialTheme.typography.bodySmall)
                    Text(f.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column {
                    TextButton(enabled = !running, onClick = {
                        shareFile(context, "SX4 Aufzeichnung ${TraceFileStore.displayName(f.name)}", f, "text/csv")
                    }) { Text("Teilen") }
                    TextButton(enabled = !recordingRunning, onClick = { confirm = f }) { Text("Löschen") }
                }
            }
        }
        if (files.isNotEmpty()) Hint("Die letzten 30 Aufzeichnungen bleiben, ältere löscht die App selbst.")
    }
    confirm?.let { f ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Aufzeichnung löschen?") },
            text = { Text("„${TraceFileStore.displayName(f.name)}“ wird gelöscht.") },
            confirmButton = { TextButton(onClick = { vm.deleteRecording(f); confirm = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Abbrechen") } },
        )
    }
}

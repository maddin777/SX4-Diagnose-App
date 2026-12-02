package de.sx4diag.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.sx4diag.BusRules
import de.sx4diag.ConnState
import de.sx4diag.DiagViewModel
import de.sx4diag.UiState
import de.sx4diag.bt.BluetoothAccess
import de.sx4diag.elm.AdapterCheck
import de.sx4diag.elm.ObdProtocols

@Composable
fun ConnectionTab(state: UiState, vm: DiagViewModel) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.refreshBluetooth()
    }
    val disconnected = state.connection == ConnState.DISCONNECTED

    TabColumn {
        SectionCard("Adapter") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Demo-Modus (simulierter SX4)", Modifier.weight(1f))
                Switch(checked = state.demoMode, onCheckedChange = vm::setDemoMode, enabled = disconnected)
            }
            if (state.demoMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Schlechten Nachbau statt OBD II Mini", Modifier.weight(1f))
                    Switch(checked = state.demoClone, onCheckedChange = vm::setDemoClone, enabled = disconnected)
                }
                Hint(
                    "Kein Auto nötig. Adapter, PIDs, Bereitschafts-Prüfprogramme und fehlende Fahrgestellnummer wie beim " +
                        "echten SX4 (Mitschnitt 02.12.2026); Werte und Fehler (P0420, P0301) sind erfunden.",
                )
            } else {
                BluetoothSection(state, vm, disconnected,
                    onRequestPermission = { permissionLauncher.launch(BluetoothAccess.PERMISSIONS) },
                    onOpenSettings = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (state.connection) {
                    ConnState.DISCONNECTED -> Button(
                        onClick = vm::connect,
                        enabled = state.demoMode || (state.btPermission && state.btEnabled && state.selectedAddress != null),
                    ) { Text("Verbinden") }
                    ConnState.CONNECTING -> Button(onClick = {}, enabled = false) { Text("Verbinde …") }
                    ConnState.CONNECTED -> OutlinedButton(onClick = vm::disconnect) { Text("Trennen") }
                }
            }
        }

        state.adapter?.let { a ->
            SectionCard("Verbundener Adapter") {
                InfoRow("Gerät", a.description)
                InfoRow("Kennung", a.version ?: "unbekannt")
                InfoRow("Protokoll", ObdProtocols.name(state.vehicle?.protocol))
                if (a.quirks.isNotEmpty()) InfoRow("Eigenheiten", a.quirks.joinToString(", ") { it.text })
                if (a.rejected.isNotEmpty()) InfoRow("Abgelehnt", a.rejected.joinToString(", "))
                OutlinedButton(
                    onClick = vm::runAdapterCheck,
                    enabled = BusRules.canStartAction(state.connection, state.busy, state.live),
                ) { Text("Adapter-Selbsttest") }
                Hint("Fragt ATI, AT@1, ATDPN, Spannung und weitere Befehle ab – nur lesend, nichts wird am Auto geändert.")
            }
        }

        state.adapterReport?.let { AdapterReportCard(it) }
    }
}

@Composable
private fun BluetoothSection(
    state: UiState,
    vm: DiagViewModel,
    disconnected: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    when {
        !state.btAvailable -> Text("Dieses Gerät hat kein Bluetooth – nur der Demo-Modus geht.")
        !state.btPermission -> {
            Text("Die App braucht die Berechtigung „Geräte in der Nähe“, um den Bluetooth-Adapter anzusprechen.")
            Button(onClick = onRequestPermission) { Text("Bluetooth erlauben") }
        }
        !state.btEnabled -> {
            Text("Bluetooth ist ausgeschaltet.")
            OutlinedButton(onClick = onOpenSettings) { Text("Bluetooth-Einstellungen") }
            OutlinedButton(onClick = vm::refreshBluetooth) { Text("Neu prüfen") }
        }
        else -> {
            if (state.devices.isEmpty()) {
                Text("Keine gekoppelten Geräte.")
            } else {
                Text("Gekoppelte Geräte", style = MaterialTheme.typography.labelLarge)
                Column {
                    state.devices.forEach { d ->
                        Row(
                            Modifier.fillMaxWidth().selectable(
                                selected = d.address == state.selectedAddress,
                                enabled = disconnected,
                                onClick = { vm.selectDevice(d.address) },
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = d.address == state.selectedAddress, onClick = null, enabled = disconnected)
                            Column {
                                Text(d.name)
                                Hint(d.address)
                            }
                        }
                    }
                }
            }
            Hint("Adapter vorher in den Android-Einstellungen koppeln (PIN meist 1234 oder 0000). Zündung an, damit er Strom hat.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenSettings) { Text("Koppeln …") }
                OutlinedButton(onClick = vm::refreshBluetooth, enabled = disconnected) { Text("Liste neu laden") }
            }
        }
    }
}

@Composable
private fun AdapterReportCard(r: AdapterCheck.Report) {
    val color = when (r.verdict) {
        AdapterCheck.Verdict.GOOD -> MaterialTheme.colorScheme.primaryContainer
        // nicht tertiary: das ist im Standardschema rosa und wirkt wie ein Fehler
        AdapterCheck.Verdict.USABLE -> MaterialTheme.colorScheme.secondaryContainer
        AdapterCheck.Verdict.UNSUITABLE -> MaterialTheme.colorScheme.errorContainer
    }
    SectionCard("Ergebnis Selbsttest", container = color) {
        Text(r.verdict.text, style = MaterialTheme.typography.titleSmall)
        InfoRow("Kennung (ATI)", r.version ?: "–")
        InfoRow("Beschreibung (AT@1)", r.deviceDescription ?: "abgelehnt")
        InfoRow("Spannung (ATRV)", r.voltage ?: "–")
        InfoRow("Protokoll (ATDPN)", ObdProtocols.name(r.protocol))
        InfoRow("Fahrzeug erreicht", if (r.vehicleReachable) "ja" else "nein")
        r.answers.forEach { (cmd, answer) -> InfoRow(cmd, answer) }
        r.notes.forEach { Hint("• $it") }
    }
}

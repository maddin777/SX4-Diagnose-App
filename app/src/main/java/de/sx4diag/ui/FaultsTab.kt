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
import de.sx4diag.elm.ClearDtcConfirmation
import de.sx4diag.obd.Dtc
import de.sx4diag.obd.DtcReadout

@Composable
fun FaultsTab(state: UiState, vm: DiagViewModel) {
    var askClear by rememberSaveable { mutableStateOf(false) }
    val canAct = BusRules.canStartAction(state.connection, state.busy, state.live)

    TabColumn {
        if (state.connection != ConnState.CONNECTED) {
            Text("Erst im Reiter Verbindung verbinden (oder Demo-Modus einschalten).")
            return@TabColumn
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = vm::readFaults, enabled = canAct) { Text("Fehler lesen") }
            OutlinedButton(
                onClick = { askClear = true },
                // Erst lesen, dann löschen: der Nutzer soll sehen, was verloren geht
                enabled = canAct && state.faults != null,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Löschen …", maxLines = 1) }
        }
        if (state.live) Hint("Live-Werte laufen – zum Lesen erst im Reiter Werte anhalten.")
        state.clearMessage?.let { msg ->
            SectionCard("Löschen", container = MaterialTheme.colorScheme.secondaryContainer) {
                Text(msg)
                TextButton(onClick = vm::dismissClearMessage) { Text("OK") }
            }
        }

        val f = state.faults
        if (f == null) {
            Hint("Noch nicht gelesen. Lesen ändert nichts am Auto.")
            return@TabColumn
        }
        DtcSection("Gespeicherte Fehler", f.stored)
        DtcSection("Anstehende Fehler (noch nicht bestätigt)", f.pending)
        DtcSection("Permanente Fehler", f.permanent)
        f.freezeFrame?.let { ff ->
            SectionCard("Freeze Frame") {
                if (ff.dtc == null) {
                    Text("Kein Freeze Frame gespeichert.")
                } else {
                    InfoRow("Ausgelöst durch", ff.dtc.code)
                    ff.values.forEach { v -> v.readings.forEach { InfoRow(it.label, it.formatted()) } }
                    Hint("Betriebszustand in dem Moment, als der Fehler gespeichert wurde.")
                }
            }
        }
        f.readiness?.let { ReadinessCard(it) }
        if (f.errors.isNotEmpty()) SectionCard("Nicht lesbar") { f.errors.forEach { Hint(it) } }
    }

    if (askClear) {
        ClearDialog(
            demo = state.demoMode,
            onConfirm = { acknowledged ->
                askClear = false
                vm.clearFaults(ClearDtcConfirmation.confirmedByUser(auWarningAcknowledged = acknowledged))
            },
            onDismiss = { askClear = false },
        )
    }
}

@Composable
private fun DtcSection(title: String, r: DtcReadout?) {
    SectionCard(title) {
        when {
            r == null -> Hint("nicht lesbar")
            !r.answered -> Hint("Vom Fahrzeug nicht unterstützt (keine Antwort).")
            r.dtcs.isEmpty() -> Text("Keine")
            else -> r.dtcs.forEach { DtcRow(it) }
        }
    }
}

@Composable
private fun DtcRow(d: Dtc) {
    Column(Modifier.fillMaxWidth()) {
        Text(d.code, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
        Text(d.category, style = MaterialTheme.typography.bodyMedium)
        if (d.ecus.isNotEmpty()) Hint("Steuergerät ${d.ecus.joinToString(", ")}")
    }
}

/**
 * Rückfrage vor Mode 04. Löschen geht erst, wenn der Nutzer die AU-Warnung ausdrücklich abgehakt hat;
 * nur dann entsteht die [ClearDtcConfirmation].
 */
@Composable
private fun ClearDialog(demo: Boolean, onConfirm: (Boolean) -> Unit, onDismiss: () -> Unit) {
    var understood by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fehlerspeicher löschen?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gelöscht werden gespeicherte und anstehende Fehler, der Freeze Frame – und der AU-Bereitschaftsstatus.")
                Text(
                    "Danach stehen alle Prüfprogramme (Katalysator, Lambdasonde …) wieder auf „nicht abgeschlossen“. " +
                        "Bis sie nach mehreren Fahrten fertig sind, kann die AU/HU scheitern. Die Ursache eines Fehlers ist damit nicht behoben.",
                    color = MaterialTheme.colorScheme.error,
                )
                if (!demo) Text("Motor aus, Zündung an.")
                Row(
                    Modifier.fillMaxWidth().toggleable(value = understood, onValueChange = { understood = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = understood, onCheckedChange = null)
                    Text("Verstanden: Der AU-Bereitschaftsstatus wird zurückgesetzt.")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(understood) },
                enabled = understood,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text("Löschen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

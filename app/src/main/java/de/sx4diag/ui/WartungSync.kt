package de.sx4diag.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import de.sx4diag.wartung.DriveLocation
import de.sx4diag.wartung.MaintenanceExport
import de.sx4diag.wartung.WartungViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

/** Karte "Google Drive": Datei anlegen/wählen, Status, aus Drive laden, trennen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WartungDriveCard(vm: WartungViewModel) {
    val state by vm.state.collectAsState()
    val drive = state.drive
    var confirmLoad by remember { mutableStateOf(false) }
    var confirmUnlink by remember { mutableStateOf(false) }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        uri?.let(vm::linkNewDriveFile)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::pickExistingDriveFile)
    }

    SectionCard("Google Drive") {
        if (drive == null) {
            Text(
                "Noch keine Datei verknüpft. Die Daten liegen nur auf dem Handy und gehen beim Deinstallieren verloren. " +
                    "Im Auswahldialog links „Drive“ wählen.",
                style = MaterialTheme.typography.bodyMedium,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { create.launch(WartungViewModel.DRIVE_FILE_NAME) }) { Text("Neue Datei anlegen") }
                OutlinedButton(onClick = { open.launch(arrayOf("*/*")) }) {
                    Text("Vorhandene wählen")
                }
            }
        } else {
            Text("Datei: ${drive.name}", style = MaterialTheme.typography.bodyMedium)
            val authority = Uri.parse(drive.uri).authority
            if (!DriveLocation.isGoogleDrive(authority)) {
                Text(
                    "Diese Datei liegt nicht in Google Drive, sondern hier: ${DriveLocation.describe(authority)}. " +
                        "Neu wählen und im Auswahldialog links „Drive“ antippen.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                // alte Verknüpfung bleibt, bis eine neue Datei angelegt ist (Abbrechen lässt alles, wie es war)
                Button(onClick = { create.launch(WartungViewModel.DRIVE_FILE_NAME) }) { Text("Neu in Drive anlegen") }
            }
            when {
                drive.error != null -> Text(drive.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                drive.savedAtMs != null -> Text(
                    (if (DriveLocation.isGoogleDrive(authority)) "Zuletzt in Drive gespeichert: " else "Zuletzt in diese Datei gespeichert: ") +
                        formatTime(drive.savedAtMs),
                    style = MaterialTheme.typography.bodyMedium,
                )
                else -> Text("Noch nicht gespeichert", style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                "Jede Änderung wird sofort auch in diese Datei geschrieben – Fehlerscan-Befunde aus Aufnahmen spätestens beim " +
                    "nächsten Öffnen dieses Reiters, auch nach einem Neustart der App. Ohne Netz übernimmt die Drive-App das später.",
                style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = vm::saveToDriveNow, enabled = !state.driveBusy) { Text("Jetzt speichern") }
                OutlinedButton(onClick = { confirmLoad = true }, enabled = !state.driveBusy) { Text("Aus Drive laden") }
                TextButton(onClick = { confirmUnlink = true }) { Text("Trennen") }
            }
        }
    }

    if (confirmLoad) {
        AlertDialog(
            onDismissRequest = { confirmLoad = false },
            title = { Text("Aus Drive laden?") },
            text = { Text("Die Daten in der App (${state.book.entries.size} Einträge) werden durch den Inhalt von „${drive?.name}“ ersetzt.") },
            confirmButton = { TextButton(onClick = { confirmLoad = false; vm.loadFromDrive() }) { Text("Laden") } },
            dismissButton = { TextButton(onClick = { confirmLoad = false }) { Text("Abbrechen") } },
        )
    }
    if (confirmUnlink) {
        AlertDialog(
            onDismissRequest = { confirmUnlink = false },
            title = { Text("Verknüpfung trennen?") },
            text = { Text("Die Datei in Drive bleibt erhalten, wird aber nicht mehr aktualisiert.") },
            confirmButton = { TextButton(onClick = { confirmUnlink = false; vm.unlinkDrive() }) { Text("Trennen") } },
            dismissButton = { TextButton(onClick = { confirmUnlink = false }) { Text("Abbrechen") } },
        )
    }
    state.driveChoice?.let { c ->
        AlertDialog(
            onDismissRequest = vm::cancelDriveChoice,
            title = { Text("„${c.name}“ verknüpfen") },
            text = {
                val appCount = state.book.entries.size
                if (c.fileBook != null) {
                    val newest = c.fileBook.entries.lastOrNull()
                    Text(
                        "In der Datei: ${c.fileBook.entries.size} Einträge" +
                            (newest?.let { e -> " (neuester: " + listOfNotNull(e.date?.display(), e.title.ifBlank { null }).joinToString(" ") + ")" } ?: "") +
                            ".\nIn der App: $appCount Einträge.\n\n" +
                            "Nach einer Neuinstallation oder auf einem neuen Handy: „Aus Datei laden“. " +
                            "„Datei überschreiben“ ersetzt den Inhalt der Datei durch den Stand der App.",
                    )
                } else if (c.canOverwrite) {
                    Text("Die Datei ist leer. Die App schreibt ihren Stand ($appCount Einträge) hinein.")
                } else {
                    Text(
                        "Die Datei ist ${c.problem}. Sie wird nicht verändert.\n\n" +
                            "Ohne Netz oder wenn Drive die Datei noch nicht heruntergeladen hat: später noch einmal wählen.",
                    )
                }
            },
            confirmButton = {
                when {
                    c.fileBook != null -> Button(onClick = { vm.resolveDriveChoice(loadFromFile = true) }) { Text("Aus Datei laden (${c.fileBook.entries.size})") }
                    c.canOverwrite -> TextButton(onClick = { vm.resolveDriveChoice(loadFromFile = false) }) { Text("Verknüpfen") }
                    else -> TextButton(onClick = vm::cancelDriveChoice) { Text("OK") }
                }
            },
            dismissButton = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (c.fileBook != null || c.canOverwrite) TextButton(onClick = vm::cancelDriveChoice) { Text("Abbrechen") }
                    if (c.fileBook != null) {
                        TextButton(onClick = { vm.resolveDriveChoice(loadFromFile = false) }) {
                            Text("Datei überschreiben (${state.book.entries.size})", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
        )
    }
}

/** Karte "Export per Mail": Empfänger (änderbar, gespeichert), Text + CSV-Anhang. */
@Composable
fun WartungMailCard(vm: WartungViewModel) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var to by rememberSaveable(state.book.mailTo) { mutableStateOf(state.book.mailTo) }
    // Empfänger auch ohne Senden speichern: kurz nach dem Tippen und beim Verlassen des Reiters
    LaunchedEffect(to) {
        delay(800)
        vm.setMailTo(to)
    }
    val latestTo by rememberUpdatedState(to)
    DisposableEffect(Unit) { onDispose { vm.setMailTo(latestTo) } }

    SectionCard("Export per Mail") {
        OutlinedTextField(
            value = to,
            onValueChange = { to = it },
            label = { Text("Empfänger") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Fälligkeiten und Historie als Text, dazu das ganze Wartungsbuch als CSV für Excel.", style = MaterialTheme.typography.bodySmall)
        Button(onClick = {
            vm.setMailTo(to)
            scope.launch {
                val today = LocalDate.now()
                val file = vm.exportCsv(today)
                sendMail(context, to.trim(), MaintenanceExport.subject(today), MaintenanceExport.mailText(state.book, today), file)
            }
        }) { Text("Per Mail senden") }
    }
}

private fun sendMail(context: Context, to: String, subject: String, body: String, attachment: File) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".logs", attachment)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        if (to.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(attachment.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    // Nur Mail-Apps anbieten: ACTION_SEND mit mailto-Selektor
    val mailOnly = Intent(send).apply { selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")) }
    try {
        context.startActivity(mailOnly)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent.createChooser(send, subject).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
}

private fun formatTime(ms: Long): String = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).format(Date(ms))

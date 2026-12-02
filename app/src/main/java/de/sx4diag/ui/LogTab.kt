package de.sx4diag.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.sx4diag.DiagViewModel
import de.sx4diag.UiState
import de.sx4diag.core.TraceFileStore
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun LogTab(state: UiState, vm: DiagViewModel) {
    val lines by vm.traceLines.collectAsState()
    val sessions by vm.sessionFiles.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showSessions by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                // Ganze Datei der laufenden (sonst letzten) Sitzung; ohne Datei der Speicherinhalt als Text
                scope.launch {
                    val f = vm.currentSessionFile()
                    if (f != null && f.exists()) {
                        shareFile(context, "SX4 Diagnose Protokoll ${TraceFileStore.displayName(f.name)}", f)
                    } else {
                        shareText(context, "SX4 Diagnose Protokoll", vm.trace.snapshot().takeLast(4000).joinToString("\n"))
                    }
                }
            }) { Text("Teilen") }
            OutlinedButton(onClick = vm::clearTrace) { Text("Leeren") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Jede Adapterzeile protokollieren", Modifier.weight(1f))
            Switch(checked = state.rawTrace, onCheckedChange = vm::setRawTrace)
        }
        TextButton(onClick = {
            showSessions = !showSessions
            if (showSessions) vm.refreshSessions()
        }) {
            Text("Gespeicherte Sitzungen (${sessions.size}) " + if (showSessions) "▲" else "▼", maxLines = 1)
        }
        if (showSessions) {
            SessionList(sessions, running = vm.traceFiles.currentFile) { f ->
                scope.launch {
                    vm.flushTrace()
                    shareFile(context, "SX4 Diagnose Protokoll ${TraceFileStore.displayName(f.name)}", f)
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Text("Neueste Einträge oben · TX = an den Adapter, RX = vom Adapter", style = MaterialTheme.typography.bodySmall)
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(lines.asReversed()) { line ->
                Text(line, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 13.sp)
            }
        }
    }
}

/** Gespeicherte Protokolldateien, neueste zuerst, je mit Größe und Teilen-Knopf. */
@Composable
private fun SessionList(files: List<File>, running: File?, onShare: (File) -> Unit) {
    if (files.isEmpty()) {
        Text("Noch keine Sitzung gespeichert. Jede Verbindung legt eine Datei an.", style = MaterialTheme.typography.bodySmall)
        return
    }
    Column(Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
        files.forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(TraceFileStore.displayName(f.name), style = MaterialTheme.typography.bodyMedium)
                    val size = String.format(java.util.Locale.GERMANY, "%.1f KB", f.length() / 1024.0)
                    Text(if (f == running) "$size · läuft" else size, style = MaterialTheme.typography.bodySmall)
                    // Dateiname, wie er beim Teilen ankommt (z. B. SX4-Diagnose_2026-12-02_12-08-54-710_bt.txt)
                    Text(f.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { onShare(f) }) { Text("Teilen") }
            }
        }
    }
}

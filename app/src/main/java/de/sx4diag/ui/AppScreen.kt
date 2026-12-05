package de.sx4diag.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import de.sx4diag.ConnState
import de.sx4diag.DiagViewModel
import java.io.File

private val tabs = listOf("Verbindung", "Fahrzeug", "Fehler", "Werte", "Log", "Wartung")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(vm: DiagViewModel) {
    val state by vm.state.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var dashboard by rememberSaveable { mutableStateOf(false) }
    // Ab Android 13 einmal nach Benachrichtigungen fragen, sobald die Abfrage läuft (Hinweis "Aufnahme läuft" bei
    // ausgeschaltetem Bildschirm); ohne Erlaubnis läuft der Dienst trotzdem, nur ohne sichtbare Meldung
    val context = androidx.compose.ui.platform.LocalContext.current
    var notifAsked by rememberSaveable { mutableStateOf(false) }
    val notifLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    androidx.compose.runtime.LaunchedEffect(state.live) {
        if (state.live && !notifAsked && android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notifAsked = true
            notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // Während einer Aufnahme und im Dashboard bleibt der Bildschirm an (sonst schläft das Handy, die Aufnahme reißt ab)
    val view = androidx.compose.ui.platform.LocalView.current
    val screenOn = state.recording != null || dashboard
    androidx.compose.runtime.DisposableEffect(screenOn) {
        view.keepScreenOn = screenOn
        onDispose { view.keepScreenOn = false }
    }
    // "Beenden" in der Benachrichtigung schließt auch das Dashboard (sonst bliebe es mit eingefrorenen Werten offen)
    var seenCloseRequests by rememberSaveable { mutableIntStateOf(state.dashboardCloseRequests) }
    androidx.compose.runtime.LaunchedEffect(state.dashboardCloseRequests) {
        if (state.dashboardCloseRequests != seenCloseRequests) {
            seenCloseRequests = state.dashboardCloseRequests
            if (dashboard) {
                vm.closeDashboard()
                dashboard = false
            }
        }
    }
    if (dashboard) {
        DashboardScreen(state, vm, onClose = { dashboard = false })
        return
    }

    val status = when (state.connection) {
        ConnState.DISCONNECTED -> "Nicht verbunden"
        ConnState.CONNECTING -> "Verbinde …"
        ConnState.CONNECTED -> listOfNotNull(
            state.adapter?.version,
            state.vehicle?.takeIf { it.reachable }?.let { de.sx4diag.elm.ObdProtocols.shortName(it.protocol) }
                ?: "Fahrzeug nicht erreicht",
        ).joinToString(" · ")
    } + if (state.demoMode) " · DEMO" else ""

    Scaffold(
        topBar = {
            TopAppBar(title = {
                Column {
                    Text("SX4 Diagnose")
                    // Eine Zeile: die Titelleiste hat feste Höhe, bei großer Systemschrift wurde Zeile 2 abgeschnitten
                    Text(
                        status, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            })
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                tabs.forEachIndexed { i, title ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title, maxLines = 1, softWrap = false) })
                }
            }
            if (state.busy != null || state.connection == ConnState.CONNECTING) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                state.busy?.let { Text(it, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall) }
            }
            state.error?.let { ErrorBanner(it, onDismiss = vm::dismissError) }
            when (tab) {
                0 -> ConnectionTab(state, vm)
                1 -> VehicleTab(state, vm)
                2 -> FaultsTab(state, vm)
                3 -> LiveTab(state, vm, onDashboard = { dashboard = true })
                4 -> LogTab(state, vm)
                // Wartungsbuch hat eigenes ViewModel, unabhängig von Adapter und Bus-Thread
                5 -> {
                    val w = androidx.lifecycle.viewmodel.compose.viewModel<de.sx4diag.wartung.WartungViewModel>()
                    WartungTab(w) {
                        WartungDriveCard(w)
                        WartungMailCard(w)
                    }
                }
            }
        }
    }
}

@Composable
fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth().padding(12.dp, 8.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
            TextButton(onClick = onDismiss) { Text("OK") }
        }
    }
}

/** Scrollbare Spalte mit Standardabständen für die Reiter. */
@Composable
fun TabColumn(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        content()
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun SectionCard(title: String, container: Color? = null, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = if (container != null) CardDefaults.cardColors(containerColor = container) else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/** Zeile "Bezeichnung ...... Wert". */
@Composable
fun InfoRow(label: String, value: String, valueColor: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        // Bezeichnung nimmt den Rest; der Wert nur so breit wie nötig (höchstens 170 dp), damit kurze Werte
        // die Bezeichnung nicht mitten im Wort umbrechen ("Kraftstoffsyst-em" bei großer Schrift)
        Text(label, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyMedium)
        Text(
            value, Modifier.widthIn(max = 170.dp),
            style = MaterialTheme.typography.bodyMedium, color = valueColor,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

@Composable
fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

fun shareText(context: Context, subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, subject))
}

/** Teilt eine Protokolldatei als Anhang (FileProvider, nur Leserecht für die Ziel-App). */
fun shareFile(context: Context, subject: String, file: File, mimeType: String = "text/plain") {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".logs", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(file.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, subject).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

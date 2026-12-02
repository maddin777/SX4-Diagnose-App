package de.sx4diag.ui

import android.app.Activity
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import de.sx4diag.ConnState
import de.sx4diag.DiagViewModel
import de.sx4diag.UiState
import de.sx4diag.dash.DashPage
import de.sx4diag.dash.DashPages
import de.sx4diag.dash.Interpretation
import de.sx4diag.dash.Level
import de.sx4diag.dash.Tile
import de.sx4diag.dash.TileSource
import java.util.Locale

/** Farbe einer Deutungsstufe (Hintergrund der Kachel, Schrift darauf). */
@Composable
private fun levelColors(level: Level?): Pair<Color, Color> = when (level) {
    Level.GOOD -> Color(0xFF2E7D32) to Color.White
    Level.HINT -> Color(0xFFF9A825) to Color.Black
    Level.WARN -> Color(0xFFC62828) to Color.White
    else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
}

/**
 * Vollbild-Dashboard für die Fahrt: Seiten wischen, je Seite nur deren Werte abfragen, jede Kachel mit Deutung.
 * Schließen beendet Abfrage und Aufnahme.
 */
@Composable
fun DashboardScreen(state: UiState, vm: DiagViewModel, onClose: () -> Unit) {
    val vehicle = state.vehicle
    val readiness = state.faults?.readiness ?: vehicle?.readiness
    val supported = vehicle?.supportedPids.orEmpty()
    val pages = DashPages.forVehicle(supported, readiness != null)

    val close = {
        vm.closeDashboard()
        onClose()
    }
    BackHandler(onBack = close)
    FullScreen()

    if (state.connection != ConnState.CONNECTED || pages.isEmpty()) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.padding(24.dp)) {
                Text("Dashboard", style = MaterialTheme.typography.headlineSmall)
                Text(if (state.connection != ConnState.CONNECTED) "Nicht verbunden." else "Der Wagen meldet keine Werte für das Dashboard.")
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = close) { Text("Schließen") }
            }
        }
        return
    }

    LaunchedEffect(Unit) { vm.startTrip() }
    val pager = rememberPagerState { pages.size }
    // Nur die Werte der sichtbaren Seite abfragen
    // Auch neu, wenn die Abfrage nicht lief (Bus war beim Öffnen belegt) und der Bus frei geworden ist
    LaunchedEffect(pager.currentPage, supported, state.live, state.busy) {
        vm.changeLiveSelection(DashPages.queryPids(pages[pager.currentPage.coerceIn(pages.indices)], supported))
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Column(Modifier.fillMaxSize()) {
        Header(state, vm, pages, pager.currentPage, close)
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            PageGrid(pages[i], state, readiness)
        }
        Text(
            "${Interpretation.SOURCE_NOTE} Während der Fahrt nicht bedienen.",
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } }
}

/** Statusleiste und Navigationsleiste ausblenden, solange das Dashboard offen ist. */
@Composable
private fun FullScreen() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

@Composable
private fun Header(state: UiState, vm: DiagViewModel, pages: List<DashPage>, current: Int, onClose: () -> Unit) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val title = pages[current.coerceIn(pages.indices)].title
    if (landscape) {
        // Quer ist die Höhe knapp: alles in eine Zeile
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            PageDots(pages.size, current)
            RecordAndStatus(state, vm, Modifier.weight(1f), compact = true)
            TextButton(onClick = onClose) { Text("✕ Schließen") }
        }
        return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        // Titel mit voller Breite (neben Punkten und Knopf brach "AU-Bereitschaft" mitten im Wort um)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title, Modifier.weight(1f),
                // zwei Zeilen: "Elektrik und Umgebung" passt hochkant nicht in eine
                style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = onClose) { Text("✕ Schließen") }
        }
        PageDots(pages.size, current)
        RecordAndStatus(state, vm, Modifier.fillMaxWidth())
    }
}

/** Aufnahme-Knopf, Aktualisierungsrate und Fahrtwerte. */
@Composable
private fun RecordAndStatus(state: UiState, vm: DiagViewModel, modifier: Modifier, compact: Boolean = false) {
    run {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val rec = state.recording
            if (state.live) {
                if (rec == null) {
                    OutlinedButton(onClick = vm::startRecording) { Text("● Aufnahme") }
                } else {
                    Button(
                        onClick = vm::stopRecording,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) { Text("■ ${rec.rows} Zeilen") }
                }
            }
            Column(Modifier.weight(1f)) {
                // Quer neben langem Seitentitel knapp: kurze Form, je Zeile höchstens eine Zeile
                Text(
                    String.format(Locale.GERMANY, if (compact) "%.1f /s" else "%.1f Aktualisierungen/s", state.liveRateHz),
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                state.trip?.let { t ->
                    val min = t.durationMs / 60_000
                    val sec = t.durationMs / 1000 % 60
                    val avg = t.averageL100?.let { String.format(Locale.GERMANY, " · Ø %.1f l/100 km", it) } ?: ""
                    Text(
                        String.format(Locale.GERMANY, "Fahrt %d:%02d min · %.1f km", min, sec, t.distanceKm) + avg,
                        style = MaterialTheme.typography.bodySmall, maxLines = if (compact) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PageDots(count: Int, current: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 8.dp)) {
        repeat(count) { i ->
            Box(
                Modifier.size(8.dp).background(
                    if (i == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    CircleShape,
                ),
            )
        }
    }
}

@Composable
private fun PageGrid(page: DashPage, state: UiState, readiness: de.sx4diag.obd.Readiness?) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val columns = if (landscape) 3 else 2
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        page.tiles.chunked(columns).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t -> TileCard(t, state, readiness, Modifier.weight(1f).fillMaxHeight()) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun TileCard(tile: Tile, state: UiState, readiness: de.sx4diag.obd.Readiness?, modifier: Modifier) {
    val tv = DashPages.valueOf(tile, state.liveValues, readiness, state.trip?.averageL100)
    val (bg, fg) = levelColors(tv.verdict?.level)
    Card(modifier, colors = CardDefaults.cardColors(containerColor = bg, contentColor = fg)) {
        Column(Modifier.padding(10.dp).heightIn(min = 140.dp)) {
            Text(tile.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    tv.value, fontSize = if (tv.value.length > 9) 22.sp else 36.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (tv.unit.isNotEmpty()) {
                    Spacer(Modifier.width(4.dp))
                    Text(tv.unit, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            tv.verdict?.let {
                Text(it.text, style = MaterialTheme.typography.bodySmall)
            }
            rangeText(tile, state)?.let { Text(it, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
}

/** "min 29 · max 88" aus den Fahrtwerten (nur bei Zahlenwerten eines PIDs). */
private fun rangeText(tile: Tile, state: UiState): String? {
    val s = tile.source as? TileSource.Pid ?: return null
    val (lo, hi) = state.trip?.ranges?.get(s.label) ?: return null
    if (lo == hi) return null
    val decimals = state.liveValues.firstOrNull { it.pid == s.pid }?.value?.readings
        ?.firstOrNull { it.label == s.label }?.decimals ?: 0
    fun n(v: Double) = String.format(Locale.GERMANY, "%.${decimals}f", v)
    return "min ${n(lo)} · max ${n(hi)}"
}

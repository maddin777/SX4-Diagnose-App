package de.sx4diag.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.sx4diag.wartung.ActiveItem
import de.sx4diag.wartung.Condition
import de.sx4diag.wartung.Coolant
import de.sx4diag.wartung.DueItem
import de.sx4diag.wartung.DueStatus
import de.sx4diag.wartung.Entry
import de.sx4diag.wartung.EntryKind
import de.sx4diag.wartung.GearOil
import de.sx4diag.wartung.Interval
import de.sx4diag.wartung.IntervalOverride
import de.sx4diag.wartung.MaintenanceBook
import de.sx4diag.wartung.MaintenancePlan
import de.sx4diag.wartung.PartDate
import de.sx4diag.wartung.SparkPlugs
import de.sx4diag.wartung.WartungViewModel
import de.sx4diag.wartung.formatKm
import de.sx4diag.wartung.formatMoney
import java.time.LocalDate

private const val COLLAPSED_ROWS = 8

/** Farbe und Schriftfarbe je Status (feste Farben, gut lesbar hell und dunkel). */
private fun statusColors(s: DueStatus): Pair<Color, Color> = when (s) {
    DueStatus.UEBERFAELLIG -> Color(0xFFC62828) to Color.White
    DueStatus.UNBEKANNT -> Color(0xFF6D4C41) to Color.White
    DueStatus.BALD -> Color(0xFFF9A825) to Color.Black
    DueStatus.OK -> Color(0xFF2E7D32) to Color.White
}

@Composable
fun WartungTab(vm: WartungViewModel, extra: @Composable () -> Unit = {}) {
    val state by vm.state.collectAsState()
    val book = state.book
    val today = LocalDate.now()
    val plan = remember(book, today) { MaintenancePlan.compute(book, today) }

    var editing by remember { mutableStateOf<Entry?>(null) }
    var intervalItem by remember { mutableStateOf<String?>(null) }
    var showSetup by rememberSaveable { mutableStateOf(false) }
    var showAll by rememberSaveable { mutableStateOf(false) }

    TabColumn {
        state.message?.let { msg ->
            SectionCard("Hinweis") {
                Text(msg, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = vm::dismissMessage) { Text("OK") }
            }
        }
        if (!state.loaded) {
            Text("Wartungsbuch wird geladen …")
            return@TabColumn
        }

        KmCard(book.effectiveKm, book.maxKm, onSet = vm::setCurrentKm)

        SectionCard("Fällig") {
            val counts = plan.groupingBy { it.status }.eachCount()
            Text(
                DueStatus.entries.mapNotNull { s -> counts[s]?.let { "$it ${s.label}" } }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
            // Erst die dringendsten: 28 Punkte am Stück verdrängen sonst Ausstattung und Historie weit nach unten
            val shown = if (showAll) plan else plan.take(COLLAPSED_ROWS)
            shown.forEachIndexed { i, d ->
                if (i > 0) HorizontalDivider()
                DueRow(d, onClick = { intervalItem = d.item.id })
            }
            if (plan.size > COLLAPSED_ROWS) {
                TextButton(onClick = { showAll = !showAll }) {
                    Text(if (showAll) "Weniger anzeigen ▲" else "Alle ${plan.size} anzeigen ▼")
                }
            }
            Hint(
                "Intervalle nach dem Bordbuch (S. 8-3 bis 8-6), es gilt was zuerst kommt. Ein Wechsel zählt auch als " +
                    "Prüfung. Antippen zum Ändern.",
            )
        }

        SectionCard("Fahrbedingungen und Ausstattung") {
            val active = book.conditions.sortedBy { it.ordinal }.joinToString(", ") { it.code.toString() }.ifEmpty { "Normalplan" }
            Text("Plan: $active · ${book.sparkPlugs.label} · ${book.coolant.label.substringBefore(" oder")}")
            TextButton(onClick = { showSetup = !showSetup }) { Text(if (showSetup) "Schließen ▲" else "Ändern ▼") }
            if (showSetup) SetupEditor(book, vm)
        }

        extra()

        SectionCard("Historie") {
            Button(onClick = {
                editing = Entry(vm.newId(), PartDate.of(today), book.effectiveKm, EntryKind.WARTUNG, "", "")
            }) { Text("Neuer Eintrag") }
            if (book.entries.isEmpty()) {
                Hint("Noch keine Einträge. Trage frühere Wartungen aus dem Serviceheft oder von Rechnungen ein – dann rechnet die App ab dort.")
            }
            book.entries.asReversed().forEach { e ->
                HorizontalDivider()
                EntryRow(e, book, onClick = { editing = e })
            }
        }
    }

    editing?.let { e ->
        EntryDialog(
            initial = e,
            isNew = book.entries.none { it.id == e.id },
            items = MaintenancePlan.activeItems(book),
            onSave = { vm.upsert(it); editing = null },
            onDelete = { vm.delete(e.id); editing = null },
            onDismiss = { editing = null },
        )
    }
    intervalItem?.let { id ->
        val active = MaintenancePlan.activeItems(book).firstOrNull { it.item.id == id } ?: return@let
        IntervalDialog(
            active = active,
            overridden = id in book.intervals,
            onSave = { vm.setInterval(id, it); intervalItem = null },
            onDismiss = { intervalItem = null },
        )
    }
}

@Composable
private fun KmCard(effective: Int?, maxKm: Int?, onSet: (Int?) -> Unit) {
    var text by rememberSaveable(effective) { mutableStateOf(effective?.toString() ?: "") }
    SectionCard("Kilometerstand") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() }.take(7) },
                label = { Text("km-Stand") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { onSet(text.toIntOrNull()) }, enabled = text.toIntOrNull() != effective) { Text("Übernehmen") }
        }
        Hint(
            "Vom Tacho ablesen – der SX4 meldet den Kilometerstand nicht über OBD." +
                (maxKm?.let { " Höchster Stand in der Historie: ${formatKm(it)} km." } ?: ""),
        )
    }
}

@Composable
private fun StatusChip(s: DueStatus) {
    val (bg, fg) = statusColors(s)
    Box(Modifier.background(bg, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(s.label, color = fg, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DueRow(d: DueItem, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // Name in eigener Zeile: bei großer Systemschrift verdrängte das Etikett ihn sonst
        Text(d.item.title, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            StatusChip(d.status)
            Text(
                (if (d.last == null) "laut Plan ab Erstzulassung " else "fällig ") + d.dueText(),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        val last = d.last?.let { l ->
            "zuletzt " + (listOfNotNull(l.date?.display(), l.km?.let { "${formatKm(it)} km" }).joinToString(", ").ifEmpty { "ohne Angabe" })
        } ?: "kein Eintrag"
        Text("$last · ${activeIntervalText(d.active)}", style = MaterialTheme.typography.bodySmall)
    }
}

private fun intervalWords(i: Interval): String = listOfNotNull(
    i.km?.let { "${formatKm(it)} km" },
    i.months?.let { monthsText(it) },
).joinToString(" oder ").ifEmpty { "kein Intervall" }

/** "alle 15.000 km oder 1 Jahr (Bordbuch S. 8-3)", ggf. mit Erstintervall und Fahrbedingung. */
private fun activeIntervalText(a: ActiveItem): String = buildString {
    a.first?.let { append("erstmals ${intervalWords(it)}, dann ") }
    append("alle ${intervalWords(a.interval)}")
    append(" (")
    append(a.source.label)
    a.item.page?.takeIf { !a.custom }?.let { append(" S. $it") }
    if (a.extremeBy.isNotEmpty()) append(", Bedingung ${a.extremeBy.sortedBy { it.ordinal }.joinToString("") { it.code.toString() }}")
    append(")")
}

private fun monthsText(m: Int): String = when {
    m == 12 -> "1 Jahr"
    m % 12 == 0 -> "${m / 12} Jahre"
    else -> "$m Monate"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupEditor(book: MaintenanceBook, vm: WartungViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Extreme Fahrbedingungen (Bordbuch S. 8-5)", style = MaterialTheme.typography.labelLarge)
        Hint("Trifft eine zu, gelten für die betroffenen Punkte kürzere Intervalle. Keine angehakt = Normalplan.")
        Condition.entries.forEach { c ->
            Row(
                Modifier.fillMaxWidth().toggleable(value = c in book.conditions, onValueChange = { vm.toggleCondition(c) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = c in book.conditions, onCheckedChange = null)
                Text("${c.code} – ${c.label}", style = MaterialTheme.typography.bodyMedium)
            }
        }
        HorizontalDivider()
        Text("Zündkerzen", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SparkPlugs.entries.forEach { v ->
                FilterChip(selected = book.sparkPlugs == v, onClick = { vm.setSparkPlugs(v) }, label = { Text(v.label) })
            }
        }
        Text("Kühlmittel", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Coolant.entries.forEach { v ->
                FilterChip(selected = book.coolant == v, onClick = { vm.setCoolant(v) }, label = { Text(v.label) })
            }
        }
        Text("Schaltgetriebeöl", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GearOil.entries.forEach { v ->
                FilterChip(selected = book.gearOil == v, onClick = { vm.setGearOil(v) }, label = { Text(v.label) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Hinten Trommelbremsen", Modifier.weight(1f))
            Switch(checked = book.drumBrakes, onCheckedChange = vm::setDrumBrakes)
        }
        Hint("Erstzulassung ${book.firstRegistration.display()} – Bezug für Erstintervalle (z. B. erste HU nach 3 Jahren).")
    }
}

@Composable
private fun EntryRow(e: Entry, book: MaintenanceBook, onClick: () -> Unit) {
    var expanded by rememberSaveable(e.id) { mutableStateOf(false) }
    val titles = remember(book) { MaintenancePlan.activeItems(book).associate { it.item.id to it.item.title } }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            listOfNotNull(
                e.date?.display(),
                e.km?.let { "${formatKm(it)} km" },
                e.kind.label,
                e.cost?.let { "${formatMoney(it)} €" },
                e.workshop.ifBlank { null },
            ).joinToString(" · "),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        if (e.title.isNotBlank()) Text(e.title, fontWeight = FontWeight.SemiBold)
        if (e.text.isNotBlank()) {
            Text(
                e.text,
                style = MaterialTheme.typography.bodySmall,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { expanded = !expanded },
            )
        }
        if (e.done.isNotEmpty()) {
            Text(
                "Erledigt: " + e.done.map { titles[it] ?: it }.sorted().joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        TextButton(onClick = onClick, modifier = Modifier.padding(0.dp)) { Text("Bearbeiten") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryDialog(
    initial: Entry,
    isNew: Boolean,
    items: List<ActiveItem>,
    onSave: (Entry) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var date by rememberSaveable { mutableStateOf(initial.date?.display() ?: "") }
    var km by rememberSaveable { mutableStateOf(initial.km?.toString() ?: "") }
    var kind by rememberSaveable { mutableStateOf(initial.kind) }
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var text by rememberSaveable { mutableStateOf(initial.text) }
    var cost by rememberSaveable { mutableStateOf(initial.cost?.let { formatMoney(it) } ?: "") }
    var workshop by rememberSaveable { mutableStateOf(initial.workshop) }
    var done by remember { mutableStateOf(initial.done) }
    var confirmDelete by remember { mutableStateOf(false) }

    val dateOk = date.isBlank() || PartDate.parseDisplay(date) != null
    val kmOk = km.isBlank() || km.toIntOrNull() != null
    // "1.252,89" und "1252,89" deutsch, "9.65" mit Punkt als Dezimaltrenner
    val costValue = cost.trim().let { c -> if (c.contains(',')) c.replace(".", "").replace(',', '.') else c }.toDoubleOrNull()
    val costOk = cost.isBlank() || costValue != null
    val canSave = dateOk && kmOk && costOk && (title.isNotBlank() || text.isNotBlank() || done.isNotEmpty())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Neuer Eintrag" else "Eintrag bearbeiten") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    date, { date = it }, label = { Text("Datum (TT.MM.JJJJ, MM.JJJJ oder JJJJ)") },
                    isError = !dateOk, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    km, { v -> km = v.filter { it.isDigit() }.take(7) }, label = { Text("km-Stand") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EntryKind.entries.forEach { k -> FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) }) }
                }
                OutlinedTextField(title, { title = it }, label = { Text("Titel") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(text, { text = it }, label = { Text("Was wurde gemacht / festgestellt") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    cost, { cost = it }, label = { Text("Kosten gesamt (€)") }, isError = !costOk, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(workshop, { workshop = it }, label = { Text("Werkstatt") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Damit erledigt:", style = MaterialTheme.typography.labelLarge)
                Hint("Ein Wechsel zählt auch als Prüfung – dann reicht der Haken bei „wechseln“.")
                items.groupBy { it.item.group }.forEach { (group, list) ->
                    Text(group.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    list.forEach { a ->
                        val id = a.item.id
                        Row(
                            Modifier.fillMaxWidth().toggleable(value = id in done, onValueChange = { c -> done = if (c) done + id else done - id }),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = id in done, onCheckedChange = null)
                            Text(a.item.title, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (!isNew) {
                    OutlinedButton(onClick = { confirmDelete = true }) { Text("Eintrag löschen", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = {
                onSave(
                    initial.copy(
                        date = PartDate.parseDisplay(date),
                        km = km.toIntOrNull(),
                        kind = kind,
                        title = title.trim(),
                        text = text.trimEnd(),
                        cost = if (cost.isBlank()) null else costValue,
                        workshop = workshop.trim(),
                        done = done,
                    ),
                )
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eintrag löschen?") },
            text = { Text("„${initial.title.ifBlank { initial.text.lineSequence().firstOrNull().orEmpty() }}“ wird aus dem Wartungsbuch entfernt.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun IntervalDialog(active: ActiveItem, overridden: Boolean, onSave: (IntervalOverride?) -> Unit, onDismiss: () -> Unit) {
    val item = active.item
    var km by rememberSaveable { mutableStateOf(active.interval.km?.toString() ?: "") }
    var months by rememberSaveable { mutableStateOf(active.interval.months?.toString() ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.note.isNotBlank()) Text(item.note, style = MaterialTheme.typography.bodySmall)
                Hint("Gerade gilt: ${activeIntervalText(active)}")
                item.normal?.let { Hint("Bordbuch normal: alle ${intervalWords(it)}") }
                item.extreme?.let { e ->
                    Hint("Bei Bedingung ${item.extremeCodes.sortedBy { it.ordinal }.joinToString("") { it.code.toString() }}: alle ${intervalWords(e)}")
                }
                OutlinedTextField(
                    km, { v -> km = v.filter { it.isDigit() }.take(6) }, label = { Text("alle … km (leer = kein km-Intervall)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    months, { v -> months = v.filter { it.isDigit() }.take(3) }, label = { Text("alle … Monate (leer = kein Zeitintervall)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                if (overridden) {
                    TextButton(onClick = { onSave(null) }) { Text("Vorgabe aus dem Bordbuch wiederherstellen") }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = km.toIntOrNull()?.let { it > 0 } == true || months.toIntOrNull()?.let { it > 0 } == true,
                onClick = { onSave(IntervalOverride(km.toIntOrNull()?.takeIf { it > 0 }, months.toIntOrNull()?.takeIf { it > 0 })) },
            ) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

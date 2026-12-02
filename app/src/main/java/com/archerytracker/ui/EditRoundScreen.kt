package com.archerytracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.archerytracker.data.ArcheryDao
import com.archerytracker.data.SessionWithArrows
import com.archerytracker.domain.RoundDefinition
import com.archerytracker.domain.Venue
import com.archerytracker.domain.WaRounds
import com.archerytracker.domain.whyArrowsDontFit
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Corrects a saved round: which round it was, the session type, the date and the notes. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EditRoundScreen(dao: ArcheryDao, sessionId: Long, onBack: () -> Unit, onEditScores: () -> Unit) {
    var loaded by remember { mutableStateOf<SessionWithArrows?>(null) }
    LaunchedEffect(sessionId) { loaded = dao.session(sessionId) }
    val data = loaded ?: return
    val session = data.session
    val zone = remember { ZoneId.systemDefault() }

    var round by remember { mutableStateOf(session.round) }
    var type by remember { mutableStateOf(session.sessionType) }
    var venue by remember { mutableStateOf(session.venueOrUsual) }
    var date by remember { mutableStateOf(Instant.ofEpochMilli(session.startedAt).atZone(zone).toLocalDate()) }
    var notes by remember { mutableStateOf(session.notes) }
    var pickDate by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Arrows scored in the app have to fit the new round; imported rounds only have totals.
    val problem = if (session.isImported) null else round.whyArrowsDontFit(data.arrows)
    val valid = problem == null && type.isNotBlank()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit round") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RoundPicker(current = session.round, selected = round, onSelect = { round = it })
            Text(
                "${round.description} · ${round.totalArrows} arrows · max ${round.maxScore}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

            Text("Indoor or outdoor", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Venue.entries.forEach { v -> FilterChip(selected = venue == v, onClick = { venue = v }, label = { Text(v.label) }) }
            }

            Text("Session type", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf("Training", "Competition") + listOfNotNull(session.sessionType.takeIf { it !in listOf("Training", "Competition") }))
                    .forEach { t -> FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) }) }
            }
            OutlinedTextField(
                value = type,
                onValueChange = { type = it },
                label = { Text("Or type an event, e.g. BUCS or NEUAL") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Date: ${date.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK))}")
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes") },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                enabled = valid,
                onClick = {
                    scope.launch {
                        dao.updateSession(session.withEdits(round, type.trim(), date, notes.trim(), zone, venue))
                        onBack()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save changes") }

            if (!session.isImported) {
                HorizontalDivider()
                TextButton(onClick = onEditScores, modifier = Modifier.fillMaxWidth()) { Text("Change arrow scores") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

/** The session with the edited details. A new date keeps the original time of day. */
fun com.archerytracker.data.SessionEntity.withEdits(
    round: RoundDefinition,
    sessionType: String,
    date: LocalDate,
    notes: String,
    zone: ZoneId,
    venue: Venue = venueOrUsual,
): com.archerytracker.data.SessionEntity {
    val started = Instant.ofEpochMilli(startedAt).atZone(zone)
    val shift = java.time.Duration.between(started, started.with(date)).toMillis()
    return copy(
        roundName = round.name,
        segments = round.encodeSegments(),
        sessionType = sessionType,
        venue = venue.name,
        notes = notes,
        startedAt = startedAt + shift,
        completedAt = completedAt?.plus(shift),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoundPicker(current: RoundDefinition, selected: RoundDefinition, onSelect: (RoundDefinition) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val options = (listOf(current) + WaRounds.all).distinctBy { it.name to it.encodeSegments() }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = selected.name + (if (selected.segments.size == 1) " · ends of ${selected.segments.single().arrowsPerEnd}" else ""),
            onValueChange = {},
            readOnly = true,
            label = { Text("Round") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { r ->
                val ends = if (r.segments.size == 1) " · ends of ${r.segments.single().arrowsPerEnd}" else ""
                DropdownMenuItem(
                    text = { Text((if (r == current) "${r.name} (as saved)" else r.name) + ends) },
                    onClick = { onSelect(r); open = false },
                )
            }
        }
    }
}

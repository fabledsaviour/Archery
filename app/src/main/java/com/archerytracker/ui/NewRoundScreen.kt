package com.archerytracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.archerytracker.data.ArcheryDao
import com.archerytracker.data.SessionEntity
import com.archerytracker.domain.RoundDefinition
import com.archerytracker.domain.RoundSegment
import com.archerytracker.domain.TargetFace
import com.archerytracker.domain.Venue
import com.archerytracker.domain.WaRounds
import com.archerytracker.domain.usualVenue
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun NewRoundScreen(dao: ArcheryDao, onBack: () -> Unit, onStarted: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    var sessionType by rememberSaveable { mutableStateOf("Training") }
    // Null until chosen: each round then uses where it is usually shot.
    var venue by rememberSaveable { mutableStateOf<Venue?>(null) }
    fun start(round: RoundDefinition) = scope.launch {
        val id = dao.insertSession(
            SessionEntity(
                roundName = round.name,
                segments = round.encodeSegments(),
                startedAt = System.currentTimeMillis(),
                sessionType = sessionType,
                venue = (venue ?: round.usualVenue()).name,
            ),
        )
        onStarted(id)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New round") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("This is a", style = MaterialTheme.typography.bodyMedium)
                    listOf("Training", "Competition").forEach { type ->
                        FilterChip(selected = sessionType == type, onClick = { sessionType = type }, label = { Text(type) })
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Shot", style = MaterialTheme.typography.bodyMedium)
                    Venue.entries.forEach { v ->
                        FilterChip(
                            selected = venue == v,
                            onClick = { venue = if (venue == v) null else v },
                            label = { Text(v.label) },
                        )
                    }
                }
            }
            if (venue == null) {
                item {
                    Text(
                        "Leave both off and each round uses where it's usually shot, shown on its card.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item { Text("Standard rounds", style = MaterialTheme.typography.titleSmall) }
            items(WaRounds.all) { round ->
                Card(Modifier.fillMaxWidth().clickable { start(round) }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(round.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${round.description}\n${round.totalArrows} arrows · max ${round.maxScore} · ${(venue ?: round.usualVenue()).label}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            item {
                Text("Custom round", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp))
            }
            item { CustomRoundForm(onStart = { start(it) }) }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CustomRoundForm(onStart: (RoundDefinition) -> Unit) {
    var name by remember { mutableStateOf("Practice") }
    var distance by remember { mutableStateOf("18") }
    var ends by remember { mutableStateOf("10") }
    var perEnd by remember { mutableStateOf("6") }
    var face by remember { mutableStateOf(TargetFace.FULL_40) }
    var yards by remember { mutableStateOf(false) }

    val d = distance.toIntOrNull()
    val e = ends.toIntOrNull()
    val p = perEnd.toIntOrNull()
    val valid = name.isNotBlank() && d != null && d in 1..150 && e != null && e in 1..100 && p != null && p in 1..12

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(if (yards) "Distance (yd)" else "Distance (m)", distance, { distance = it }, Modifier.weight(1f))
                NumberField("Ends", ends, { ends = it }, Modifier.weight(1f))
                NumberField("Arrows/end", perEnd, { perEnd = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !yards, onClick = { yards = false }, label = { Text("Metres") })
                FilterChip(selected = yards, onClick = { yards = true }, label = { Text("Yards") })
            }
            Text("Target face", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TargetFace.entries.forEach { f ->
                    FilterChip(selected = face == f, onClick = { face = f }, label = { Text(f.label) })
                }
            }
            Button(
                enabled = valid,
                onClick = { onStart(RoundDefinition(name.trim(), listOf(RoundSegment(d!!, face, e!!, p!!, inYards = yards)))) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Start custom round") }
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(3)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

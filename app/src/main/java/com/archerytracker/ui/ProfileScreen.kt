package com.archerytracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.archerytracker.data.ArcheryDao
import com.archerytracker.data.MarkEntity
import com.archerytracker.data.ProfileEntity
import com.archerytracker.domain.BowType
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(dao: ArcheryDao, bottomBar: @Composable () -> Unit = {}) {
    // The form keeps its own copy and saves every change, in order, as it is typed.
    var profile by remember { mutableStateOf<ProfileEntity?>(null) }
    val saves = remember { Channel<ProfileEntity>(Channel.CONFLATED) }
    LaunchedEffect(Unit) {
        profile = dao.profile() ?: ProfileEntity()
        for (p in saves) dao.saveProfile(p)
    }
    fun edit(change: ProfileEntity.() -> ProfileEntity) {
        val p = profile ?: return
        val updated = p.change()
        profile = updated
        saves.trySend(updated)
    }
    val marks by remember { dao.observeMarks() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    Scaffold(topBar = { TopAppBar(title = { Text("Profile") }) }, bottomBar = bottomBar) { padding ->
        val p = profile ?: return@Scaffold
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Changes save as you type.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Section("Archer") {
                    Field("Name", p.name, words = true) { v -> edit { copy(name = v) } }
                    Field("Club", p.club, words = true) { v -> edit { copy(club = v) } }
                }
            }
            item {
                Section("Bow") {
                    BowTypePicker(p.bow) { t -> edit { copy(bowType = t.name) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Draw length (in)", p.drawLength, Modifier.weight(1f), decimal = true) { v -> edit { copy(drawLength = v) } }
                        Field("Brace height (in)", p.braceHeight, Modifier.weight(1f), decimal = true) { v -> edit { copy(braceHeight = v) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Limb weight (lb)", p.markedWeight, Modifier.weight(1f), decimal = true) { v -> edit { copy(markedWeight = v) } }
                        Field("On the fingers (lb)", p.weightOnFingers, Modifier.weight(1f), decimal = true) { v -> edit { copy(weightOnFingers = v) } }
                    }
                    Field("Tiller", p.tiller) { v -> edit { copy(tiller = v) } }
                }
            }
            item {
                Section("Arrows") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Spine", p.arrowSpine, Modifier.weight(1f)) { v -> edit { copy(arrowSpine = v) } }
                        Field("Length (in)", p.arrowLength, Modifier.weight(1f), decimal = true) { v -> edit { copy(arrowLength = v) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Point weight (gr)", p.pointWeight, Modifier.weight(1f), decimal = true) { v -> edit { copy(pointWeight = v) } }
                        Field("Fletchings", p.fletchings, Modifier.weight(1f)) { v -> edit { copy(fletchings = v) } }
                    }
                    OutlinedTextField(
                        value = p.arrowNotes,
                        onValueChange = { v -> edit { copy(arrowNotes = v) } },
                        label = { Text("Arrow details") },
                        placeholder = { Text("Make, model, nocks, anything else") },
                        minLines = 3,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item {
                Section("Marks") {
                    Text(
                        "Your crawl or sight mark for each distance. It shows on the scoring screen when you shoot that distance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    marks.forEach { m ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.distanceLabel, Modifier.weight(0.35f), style = MaterialTheme.typography.titleSmall)
                            Text(m.mark, Modifier.weight(0.65f), style = MaterialTheme.typography.bodyLarge)
                            IconButton(onClick = { scope.launch { dao.deleteMark(m.id) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete the ${m.distanceLabel} mark")
                            }
                        }
                        HorizontalDivider()
                    }
                    AddMarkForm { scope.launch { dao.insertMark(it) } }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    decimal: Boolean = false,
    words: Boolean = false,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Text,
            capitalization = if (words) KeyboardCapitalization.Words else KeyboardCapitalization.None,
        ),
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BowTypePicker(selected: BowType?, onSelect: (BowType) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = selected?.label ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text("Bow type") },
            placeholder = { Text("Choose") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            BowType.entries.forEach { t ->
                DropdownMenuItem(text = { Text(t.label) }, onClick = { onSelect(t); open = false })
            }
        }
    }
}

@Composable
private fun AddMarkForm(onAdd: (MarkEntity) -> Unit) {
    var distance by remember { mutableStateOf("") }
    var yards by remember { mutableStateOf(true) }
    var mark by remember { mutableStateOf("") }
    val d = distance.toIntOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = distance,
                onValueChange = { v -> distance = v.filter { it.isDigit() }.take(3) },
                label = { Text("Distance") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            FilterChip(selected = yards, onClick = { yards = true }, label = { Text("yd") })
            FilterChip(selected = !yards, onClick = { yards = false }, label = { Text("m") })
        }
        OutlinedTextField(
            value = mark,
            onValueChange = { mark = it },
            label = { Text("Mark") },
            placeholder = { Text("e.g. 3rd stitch, or 4.5") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            enabled = d != null && d in 1..150 && mark.isNotBlank(),
            onClick = {
                onAdd(MarkEntity(distance = d!!, inYards = yards, mark = mark.trim()))
                distance = ""
                mark = ""
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Add mark") }
    }
}

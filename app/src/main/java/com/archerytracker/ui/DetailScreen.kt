package com.archerytracker.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.archerytracker.data.ArcheryDao
import com.archerytracker.domain.Grouping
import com.archerytracker.domain.ScoreSummary
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    dao: ArcheryDao,
    sessionId: Long,
    onBack: () -> Unit,
    onEditScores: () -> Unit,
    onDeleted: () -> Unit,
) {
    val data by remember(sessionId) { dao.observeSession(sessionId) }.collectAsState(initial = null)
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val d = data ?: return

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(d.session.roundName) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = onEditScores) { Icon(Icons.Default.Edit, contentDescription = "Edit scores") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Delete round") }
                },
            )
        },
    ) { padding ->
        val round = d.session.round
        val arrows = d.arrows
        val summary = ScoreSummary.of(arrows)
        var segmentFilter by rememberSaveable { mutableIntStateOf(-1) }

        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                DateFormat.getDateTimeInstance(DateFormat.FULL, DateFormat.SHORT).format(Date(d.session.startedAt)),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(round.description, style = MaterialTheme.typography.bodySmall)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Score", "${summary.total}", "of ${round.maxScore}", Modifier.weight(1f))
                StatTile("Average", String.format(Locale.getDefault(), "%.2f", summary.averagePerArrow), "per arrow", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Hits", "${summary.hits}", "of ${summary.arrows}", Modifier.weight(1f))
                StatTile("10s", "${summary.tens}", "incl. X", Modifier.weight(1f))
                StatTile("Xs", "${summary.xs}", "", Modifier.weight(1f))
            }

            HorizontalDivider()
            Text("Grouping", style = MaterialTheme.typography.titleMedium)
            if (round.segments.size > 1) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    round.segments.forEachIndexed { i, seg ->
                        FilterChip(
                            selected = segmentFilter == i || (segmentFilter == -1 && i == 0),
                            onClick = { segmentFilter = i },
                            label = { Text("${seg.distanceMeters}m") },
                        )
                    }
                }
            }
            val segIndex = if (segmentFilter < 0) 0 else segmentFilter
            val segment = round.segments[segIndex]
            val segArrows = arrows.filter { round.segmentIndexForEnd(it.endIndex) == segIndex }
            val grouping = Grouping.of(segArrows)
            TargetFaceView(
                face = segment.face,
                arrows = segArrows.mapNotNull { a -> if (a.x != null && a.y != null) PlottedArrow(a.x, a.y, emphasised = false) else null },
                grouping = grouping,
            )
            Text(
                when {
                    grouping != null ->
                        "Group centre (purple cross) sits ${grouping.directionLabel()}. " +
                            "Arrows are on average ${"%.1f".format(grouping.spread * segment.face.diameterCm / 2)}cm " +
                            "from the group centre (dashed circle), from ${grouping.arrowCount} placed arrows."
                    segArrows.any { it.hasPosition } -> "Place at least two arrows on the target to see your group."
                    else -> "These arrows were entered on the keypad, so there's no grouping to show. Use Target mode to record where they land."
                },
                style = MaterialTheme.typography.bodySmall,
            )

            HorizontalDivider()
            Text("Scorecard", style = MaterialTheme.typography.titleMedium)
            val byEnd = d.arrowEntities.groupBy { it.endIndex }
            val ends = (0 until round.totalEnds).map { i ->
                EndRow(i, byEnd[i].orEmpty().sortedBy { it.arrowIndex }, round.arrowsInEnd(i))
            }
            Scorecard(ends)
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this round?") },
            text = { Text("The round and all its arrows will be removed. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        dao.deleteSession(sessionId)
                        onDeleted()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun StatTile(label: String, value: String, caption: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.Start) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(caption.ifEmpty { " " }, style = MaterialTheme.typography.bodySmall)
        }
    }
}

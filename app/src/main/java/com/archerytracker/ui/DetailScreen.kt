package com.archerytracker.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import com.archerytracker.data.toRecord
import com.archerytracker.data.toRecords
import com.archerytracker.domain.AverageArrow
import com.archerytracker.domain.EndTips
import com.archerytracker.domain.Grouping
import com.archerytracker.domain.RoundAnalysis
import kotlin.math.abs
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
    onEditRound: () -> Unit,
    onDeleted: () -> Unit,
) {
    val data by remember(sessionId) { dao.observeSession(sessionId) }.collectAsState(initial = null)
    val all by remember { dao.observeSessions() }.collectAsState(initial = emptyList())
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
                    IconButton(onClick = onEditRound) { Icon(Icons.Default.Edit, contentDescription = "Edit round") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, contentDescription = "Delete round") }
                },
            )
        },
    ) { padding ->
        val round = d.session.round
        val arrows = d.arrows
        val summary = d.summary
        // Your usual average arrow from the rounds before this one.
        val usual = remember(all, d) {
            val earlier = all.filter { it.session.id != sessionId && it.session.startedAt < d.session.startedAt }.toRecords()
            val record = d.toRecord()
            AverageArrow.baseline(earlier, record.roundName, record.venue)
        }
        var segmentFilter by rememberSaveable { mutableIntStateOf(-1) }

        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val dateFormat = if (d.session.isImported) DateFormat.getDateInstance(DateFormat.FULL)
            else DateFormat.getDateTimeInstance(DateFormat.FULL, DateFormat.SHORT)
            Text(
                "${dateFormat.format(Date(d.session.startedAt))} · ${d.session.sessionType} · ${d.session.venueOrUsual.label}",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!d.session.isImported) Text(round.description, style = MaterialTheme.typography.bodySmall)
            if (d.session.notes.isNotBlank()) Text("Notes: ${d.session.notes}", style = MaterialTheme.typography.bodyMedium)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Score", "${summary.total}", "of ${round.maxScore}", Modifier.weight(1f))
                StatTile(
                    "Average",
                    String.format(Locale.getDefault(), "%.2f", summary.averagePerArrow),
                    usual?.let { "per arrow, usual ${String.format(Locale.getDefault(), "%.2f", it.value)}" } ?: "per arrow",
                    Modifier.weight(1f),
                )
                StatTile("Golds", "${summary.golds}", "9s and 10s", Modifier.weight(1f))
            }
            if (d.session.isImported) {
                Text(
                    "Imported from your spreadsheet, so only the totals are known. Rounds you score in the app also show each arrow and your grouping.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val endTotals = d.session.importedEndTotals
                if (endTotals.isNotEmpty()) {
                    HorizontalDivider()
                    Text("End totals", style = MaterialTheme.typography.titleMedium)
                    EndTotalsCard(endTotals)
                }
                Spacer(Modifier.height(24.dp))
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Hits", "${summary.hits}", "of ${summary.arrows}", Modifier.weight(1f))
                StatTile("10s", "${summary.tens}", "incl. X", Modifier.weight(1f))
                StatTile("Xs", "${summary.xs}", "", Modifier.weight(1f))
            }

            RoundSummary(arrows, round)
            usual?.let { EndTipsSection(arrows, it) }

            HorizontalDivider()
            Text("Arrows by score", style = MaterialTheme.typography.titleMedium)
            ScoreDistribution(arrows)

            HorizontalDivider()
            Text("Where your arrows landed", style = MaterialTheme.typography.titleMedium)
            if (round.segments.size > 1) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    round.segments.forEachIndexed { i, seg ->
                        FilterChip(
                            selected = segmentFilter == i || (segmentFilter == -1 && i == 0),
                            onClick = { segmentFilter = i },
                            label = { Text(seg.distanceLabel) },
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

            val byEnd = d.arrowEntities.groupBy { it.endIndex }
            val endAverages = (0 until round.totalEnds).map { byEnd[it].orEmpty() }
                .takeWhile { it.isNotEmpty() }
                .map { end -> end.sumOf { com.archerytracker.domain.ArrowValue.valueOf(it.value).points }.toDouble() / end.size }
            if (endAverages.size >= 2) {
                HorizontalDivider()
                Text("Average arrow per end", style = MaterialTheme.typography.titleMedium)
                EndAverageChart(endAverages, chartColors().training)
            }

            HorizontalDivider()
            Text("Scorecard", style = MaterialTheme.typography.titleMedium)
            val ends = (0 until round.totalEnds).map { i ->
                EndRow(i, byEnd[i].orEmpty().sortedBy { it.arrowIndex }, round.arrowsInEnd(i))
            }
            Scorecard(ends)
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        DeleteRoundDialog(
            roundName = d.session.roundName,
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    dao.deleteSession(sessionId)
                    onDeleted()
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** The ends that came in below your usual average arrow, each with a tip. */
@Composable
private fun EndTipsSection(arrows: List<com.archerytracker.domain.Arrow>, usual: AverageArrow) {
    val tips = remember(arrows, usual) { EndTips.forRound(arrows, usual.value) }
    HorizontalDivider()
    Text("Ends below your usual", style = MaterialTheme.typography.titleMedium)
    Text(
        "Your usual is ${"%.2f".format(usual.value)} an arrow, from your last ${usual.rounds} " +
            "${if (usual.rounds == 1) "round" else "rounds"} of this kind. " +
            "An end is flagged when it averages a point or more an arrow below that.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (tips.isEmpty()) {
        Text("No end fell below your usual. Well shot.", style = MaterialTheme.typography.bodyMedium)
    } else {
        tips.forEach { EndTipCard(it) }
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

/** End totals of an imported round, with a running total. */
@Composable
private fun EndTotalsCard(endTotals: List<Int>) {
    var running = 0
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text("End", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text("Score", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            Text("Total", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        endTotals.forEachIndexed { i, t ->
            running += t
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text("${i + 1}", Modifier.weight(1f))
                Text("$t", Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                Text("$running", Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** How the round went: first half against second half, grouping, and best and weakest ends. */
@Composable
private fun RoundSummary(arrows: List<com.archerytracker.domain.Arrow>, round: com.archerytracker.domain.RoundDefinition) {
    val halves = remember(arrows) { RoundAnalysis.halves(arrows) } ?: return
    val ends = remember(arrows) { RoundAnalysis.endResults(arrows) }
    val oneFace = round.segments.size == 1
    val cmPerUnit = round.segments.first().face.diameterCm / 2f
    val change = halves.change

    HorizontalDivider()
    Text("How the round went", style = MaterialTheme.typography.titleMedium)
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile(
            "Ends ${halves.firstEnds.first}–${halves.firstEnds.last}",
            "%.2f".format(halves.firstAverage),
            "per arrow",
            Modifier.weight(1f).fillMaxHeight(),
        )
        StatTile(
            "Ends ${halves.secondEnds.first}–${halves.secondEnds.last}",
            "%.2f".format(halves.secondAverage),
            "${if (change >= 0) "+" else "−"}${"%.2f".format(abs(change))} per arrow",
            Modifier.weight(1f).fillMaxHeight(),
        )
    }
    val arrowsPerHalf = arrows.count { it.endIndex + 1 in halves.secondEnds }
    Text(RoundAnalysis.halfSentence(halves, arrowsPerHalf), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)

    val notes = buildList {
        val first = halves.firstGroup
        val second = halves.secondGroup
        if (oneFace && first != null && second != null) {
            val cm = (second.spread - first.spread) * cmPerUnit
            add(
                when {
                    cm > 0.5f -> "Your group opened up by ${"%.1f".format(cm)}cm in the second half."
                    cm < -0.5f -> "Your group tightened by ${"%.1f".format(-cm)}cm in the second half."
                    else -> "Your group stayed about the same size all round."
                },
            )
            val a = first.directionLabel()
            val b = second.directionLabel()
            add(if (a == b) "It sat $a in both halves." else "It sat $a in the first half and $b in the second.")
        }
        if (ends.size >= 2) {
            val best = ends.maxBy { it.total }
            val worst = ends.minBy { it.total }
            add("Best end: end ${best.end} with ${best.total}. Weakest: end ${worst.end} with ${worst.total}.")
        }
    }
    notes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
}

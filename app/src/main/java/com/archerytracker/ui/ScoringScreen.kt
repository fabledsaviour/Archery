package com.archerytracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.archerytracker.data.ArcheryDao
import com.archerytracker.data.ArrowEntity
import com.archerytracker.data.SessionEntity
import com.archerytracker.data.toRecord
import com.archerytracker.data.toRecords
import com.archerytracker.domain.ArrowValue
import com.archerytracker.domain.AverageArrow
import com.archerytracker.domain.EndTip
import com.archerytracker.domain.EndTips
import com.archerytracker.domain.RoundDefinition
import com.archerytracker.domain.Scoring
import com.archerytracker.domain.TargetFace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs

data class EndRow(val index: Int, val arrows: List<ArrowEntity>, val expected: Int) {
    val values: List<ArrowValue> get() = arrows.map { ArrowValue.valueOf(it.value) }.sortedBy { it.ordinal }
    val total: Int get() = arrows.sumOf { ArrowValue.valueOf(it.value).points }
    val isFull: Boolean get() = arrows.size >= expected
}

data class ScoringUiState(
    val session: SessionEntity,
    val round: RoundDefinition,
    val ends: List<EndRow>,
    val currentEnd: Int,
    /** Your usual average arrow for this round from earlier rounds, or null on your first one. */
    val usual: AverageArrow? = null,
) {
    val current: EndRow get() = ends[currentEnd]
    val face: TargetFace get() = round.segmentForEnd(currentEnd).face
    val runningTotal: Int get() = ends.sumOf { it.total }
    val arrowsShot: Int get() = ends.sumOf { it.arrows.size }
    val isLastEnd: Boolean get() = currentEnd == ends.lastIndex
    val allFull: Boolean get() = ends.all { it.isFull }

    val averagePerArrow: Double get() = if (arrowsShot == 0) 0.0 else runningTotal.toDouble() / arrowsShot

    /**
     * The end that has just been shot: the current end once it is full, or the one before when
     * you've moved on and not shot yet. Its tip stays up until the first arrow of the next end.
     */
    val justShotEnd: Int?
        get() = when {
            current.isFull -> currentEnd
            current.arrows.isEmpty() && currentEnd > 0 && ends[currentEnd - 1].isFull -> currentEnd - 1
            else -> null
        }

    /** A tip for the end just shot, when it came in below your usual. */
    val endTip: EndTip?
        get() {
            val end = justShotEnd ?: return null
            val usual = usual ?: return null
            return EndTips.forEnd(ends.flatMap { e -> e.arrows.map { it.toArrow() } }, end, usual.value)
        }

    /** Arrows from earlier ends at the same distance, shown faded on the face. */
    val earlierArrowsAtDistance: List<ArrowEntity>
        get() {
            val segment = round.segmentIndexForEnd(currentEnd)
            return ends.filter { it.index != currentEnd && round.segmentIndexForEnd(it.index) == segment }
                .flatMap { it.arrows }
        }
}

class ScoringViewModel(private val dao: ArcheryDao, private val sessionId: Long) : ViewModel() {
    private val selectedEnd = MutableStateFlow<Int?>(null)

    /** Your usual average arrow from the rounds finished before this one. */
    private val usual = dao.observeSessions().map { all ->
        val me = all.firstOrNull { it.session.id == sessionId } ?: return@map null
        val earlier = all.filter { it.session.id != sessionId && it.session.startedAt < me.session.startedAt }.toRecords()
        val record = me.toRecord()
        AverageArrow.baseline(earlier, record.roundName, record.venue)
    }

    val state: StateFlow<ScoringUiState?> = combine(dao.observeSession(sessionId), selectedEnd, usual) { data, selected, usual ->
        data ?: return@combine null
        val round = data.session.round
        val byEnd = data.arrowEntities.groupBy { it.endIndex }
        val ends = (0 until round.totalEnds).map { i ->
            EndRow(i, byEnd[i].orEmpty().sortedBy { it.arrowIndex }, round.arrowsInEnd(i))
        }
        val firstOpen = ends.indexOfFirst { !it.isFull }.let { if (it < 0) ends.lastIndex else it }
        val current = selected?.coerceIn(0, ends.lastIndex) ?: firstOpen
        if (selected == null) selectedEnd.value = current
        ScoringUiState(data.session, round, ends, current, usual)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun addArrow(value: ArrowValue, x: Float? = null, y: Float? = null) {
        val s = state.value ?: return
        val end = s.current
        if (end.isFull) return
        viewModelScope.launch {
            dao.insertArrow(
                ArrowEntity(
                    sessionId = sessionId,
                    endIndex = end.index,
                    arrowIndex = (end.arrows.maxOfOrNull { it.arrowIndex } ?: -1) + 1,
                    value = value.name,
                    x = x,
                    y = y,
                ),
            )
        }
    }

    fun placeArrow(face: TargetFace, x: Float, y: Float) = addArrow(Scoring.valueAt(face, x, y), x, y)

    fun removeArrow(arrow: ArrowEntity) {
        viewModelScope.launch { dao.deleteArrow(arrow) }
    }

    /** Removes the last arrow entered in this end, or steps back to the previous end if it is empty. */
    fun undo() {
        val s = state.value ?: return
        val last = s.current.arrows.maxByOrNull { it.arrowIndex }
        if (last != null) removeArrow(last) else if (s.currentEnd > 0) selectedEnd.value = s.currentEnd - 1
    }

    fun selectEnd(index: Int) {
        selectedEnd.value = index
    }

    fun nextEnd() {
        val s = state.value ?: return
        if (!s.isLastEnd) selectedEnd.value = s.currentEnd + 1
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            dao.deleteSession(sessionId)
            onDone()
        }
    }

    fun finish(onDone: () -> Unit) {
        viewModelScope.launch {
            dao.setCompletedAt(sessionId, System.currentTimeMillis())
            onDone()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoringScreen(
    dao: ArcheryDao,
    sessionId: Long,
    onBack: () -> Unit,
    onFinished: () -> Unit,
    onDeleted: () -> Unit = onBack,
) {
    val vm: ScoringViewModel = viewModel(key = "score-$sessionId") { ScoringViewModel(dao, sessionId) }
    val state by vm.state.collectAsStateWithLifecycle()
    var useTarget by rememberSaveable { mutableStateOf(true) }
    var showEarlier by rememberSaveable { mutableStateOf(true) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val marks by remember { dao.observeMarks() }.collectAsState(initial = emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state?.round?.name ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { confirmDelete = true }, enabled = state != null) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete round")
                    }
                    TextButton(onClick = { confirmFinish = true }, enabled = state != null) { Text("Finish") }
                },
            )
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val segment = s.round.segmentForEnd(s.currentEnd)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("End ${s.currentEnd + 1} of ${s.ends.size}", style = MaterialTheme.typography.titleLarge)
                    Text("${segment.distanceLabel} · ${segment.face.label}", style = MaterialTheme.typography.bodyMedium)
                    marks.firstOrNull { it.distance == segment.distance && it.inYards == segment.inYards }?.let {
                        Text("Mark: ${it.mark}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${s.runningTotal}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("${s.arrowsShot}/${s.round.totalArrows} arrows", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (s.arrowsShot > 0 || s.usual != null) AverageArrowLine(s)

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(useTarget, { useTarget = true }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Target") }
                SegmentedButton(!useTarget, { useTarget = false }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Keypad") }
            }

            if (useTarget) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Show earlier ends, faded",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = showEarlier, onCheckedChange = { showEarlier = it })
                }
                val earlier = if (showEarlier) s.earlierArrowsAtDistance else emptyList()
                val plotted = earlier.mapNotNull { a ->
                    if (a.x != null && a.y != null) {
                        PlottedArrow(a.x, a.y, emphasised = false, alpha = fadeForEndsAgo(abs(s.currentEnd - a.endIndex)))
                    } else {
                        null
                    }
                } + s.current.arrows.mapIndexedNotNull { i, a ->
                    if (a.x != null && a.y != null) PlottedArrow(a.x, a.y, emphasised = true, label = "${i + 1}") else null
                }
                TargetFaceView(
                    face = s.face,
                    arrows = plotted,
                    onPlace = if (s.current.isFull) null else { x, y -> vm.placeArrow(s.face, x, y) },
                )
                Text(
                    if (s.current.isFull) "End complete. Tap an arrow below to remove it, or go to the next end."
                    else "Press where the arrow landed. Slide to adjust, lift to place.",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Keypad(s.face, enabled = !s.current.isFull, onValue = { vm.addArrow(it) })
            }

            CurrentEnd(s.current, onRemove = vm::removeArrow)
            s.endTip?.let { EndTipCard(it) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = vm::undo, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Undo")
                }
                if (s.isLastEnd || s.allFull) {
                    Button(onClick = { confirmFinish = true }, modifier = Modifier.weight(1f), enabled = s.current.isFull) {
                        Text("Finish round")
                    }
                } else {
                    Button(onClick = vm::nextEnd, modifier = Modifier.weight(1f), enabled = s.current.isFull) {
                        Text("Next end")
                    }
                }
            }

            HorizontalDivider()
            Text("Scorecard", style = MaterialTheme.typography.titleMedium)
            Scorecard(s.ends, currentEnd = s.currentEnd, onSelect = vm::selectEnd)
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        DeleteRoundDialog(
            roundName = state?.round?.name ?: "This round",
            onConfirm = { confirmDelete = false; vm.delete(onDeleted) },
            onDismiss = { confirmDelete = false },
        )
    }

    if (confirmFinish) {
        val s = state
        val missing = s?.let { it.round.totalArrows - it.arrowsShot } ?: 0
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text("Finish round?") },
            text = {
                Text(
                    if (missing > 0) "$missing arrows haven't been scored yet. You can still edit the round later."
                    else "Your round will be saved to history.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmFinish = false; vm.finish(onFinished) }) { Text("Finish") }
            },
            dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("Keep scoring") } },
        )
    }
}

/** This round's average arrow so far against your usual one. */
@Composable
private fun AverageArrowLine(s: ScoringUiState) {
    val usual = s.usual
    val text = buildString {
        if (s.arrowsShot > 0) append("Average arrow ${"%.2f".format(s.averagePerArrow)}")
        if (usual != null) {
            if (isNotEmpty()) append(" · ")
            append("your usual ${"%.2f".format(usual.value)}")
            if (s.arrowsShot > 0) {
                val diff = s.averagePerArrow - usual.value
                append(if (diff >= 0) " (+${"%.2f".format(diff)})" else " (−${"%.2f".format(-diff)})")
            }
        }
    }
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A tip after an end that came in below your usual average. */
@Composable
fun EndTipCard(tip: EndTip, modifier: Modifier = Modifier) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "End ${tip.end}: ${tip.total}, about ${"%.0f".format(tip.shortfall)} below your usual ${"%.0f".format(tip.usual)}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(tip.tip, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
        }
    }
}

@Composable
private fun Keypad(face: TargetFace, enabled: Boolean, onValue: (ArrowValue) -> Unit) {
    val values = face.possibleValues
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { v ->
                    val (bg, fg) = v.chipColors()
                    Box(
                        Modifier.weight(1f).height(56.dp)
                            .background(if (enabled) bg else bg.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                            .clickable(enabled = enabled) { onValue(v) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(v.label, color = fg, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CurrentEnd(end: EndRow, onRemove: (ArrowEntity) -> Unit) {
    val sorted = end.arrows.sortedBy { ArrowValue.valueOf(it.value).ordinal }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0 until end.expected) {
                val arrow = sorted.getOrNull(i)
                ScoreChip(
                    value = arrow?.let { ArrowValue.valueOf(it.value) },
                    modifier = Modifier.weight(1f, fill = false).size(40.dp),
                    onClick = arrow?.let { { onRemove(it) } },
                )
            }
        }
        Text("${end.total}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ScoreChip(value: ArrowValue?, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val shape = CircleShape
    val base = modifier.aspectRatio(1f)
    if (value == null) {
        Box(base.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape))
        return
    }
    val (bg, fg) = value.chipColors()
    Box(
        base.background(bg, shape).border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(value.label, color = fg, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Scorecard(ends: List<EndRow>, currentEnd: Int? = null, onSelect: ((Int) -> Unit)? = null) {
    var running = 0
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text("End", Modifier.width(40.dp), style = MaterialTheme.typography.labelMedium)
            Text("Arrows", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text("End", Modifier.width(44.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium)
            Text("Total", Modifier.width(52.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium)
        }
        ends.forEach { end ->
            running += end.total
            val highlighted = end.index == currentEnd
            Row(
                Modifier.fillMaxWidth()
                    .background(
                        if (highlighted) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                        RoundedCornerShape(8.dp),
                    )
                    .then(if (onSelect != null) Modifier.clickable { onSelect(end.index) } else Modifier)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${end.index + 1}", Modifier.width(40.dp).padding(start = 4.dp))
                Text(
                    if (end.arrows.isEmpty()) "–" else end.values.joinToString("  ") { it.label },
                    Modifier.weight(1f),
                    fontWeight = FontWeight.Medium,
                )
                Text(if (end.arrows.isEmpty()) "" else "${end.total}", Modifier.width(44.dp), textAlign = TextAlign.End)
                Text(
                    if (end.arrows.isEmpty()) "" else "$running",
                    Modifier.width(52.dp).padding(end = 4.dp),
                    textAlign = TextAlign.End,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * How visible an arrow from an earlier end is while scoring: the end before is faint and
 * older ends fade further, so the arrows being placed now stand out.
 */
fun fadeForEndsAgo(endsAgo: Int): Float = (0.4f - 0.08f * (endsAgo - 1)).coerceIn(0.12f, 0.4f)

package com.archerytracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.archerytracker.data.ArcheryDao
import com.archerytracker.domain.RoundStats
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(dao: ArcheryDao, onBack: () -> Unit) {
    val sessions by remember { dao.observeSessions() }.collectAsState(initial = null)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Stats") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        val list = sessions ?: return@Scaffold
        val stats = remember(list) {
            RoundStats.byRound(
                list.filter { it.session.isComplete }.map {
                    RoundStats.Entry(it.session.roundName, it.session.startedAt, it.arrows.sumOf { a -> a.value.points }, it.session.round.maxScore)
                },
            )
        }
        if (stats.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Finish a round to see your stats here.", textAlign = TextAlign.Center)
            }
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(stats) { s ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.roundName, style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile("Best", "${s.best}", "of ${s.maxScore}", Modifier.weight(1f))
                            StatTile("Average", String.format(Locale.getDefault(), "%.0f", s.average), "", Modifier.weight(1f))
                            StatTile("Rounds", "${s.count}", "", Modifier.weight(1f))
                        }
                        if (s.scores.size >= 2) {
                            Text("Score over time", style = MaterialTheme.typography.labelMedium)
                            TrendChart(s.scores)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendChart(scores: List<Int>) {
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val min = scores.min()
        val max = scores.max()
        val span = (max - min).coerceAtLeast(1)
        val stepX = size.width / (scores.size - 1)
        fun point(i: Int) = Offset(i * stepX, size.height - (scores[i] - min).toFloat() / span * size.height * 0.9f - size.height * 0.05f)
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        val path = Path().apply {
            moveTo(point(0).x, point(0).y)
            for (i in 1 until scores.size) lineTo(point(i).x, point(i).y)
        }
        drawPath(path, line, style = Stroke(2.dp.toPx()))
        scores.indices.forEach { drawCircle(line, 3.dp.toPx(), point(it)) }
    }
}

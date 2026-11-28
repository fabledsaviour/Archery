package com.archerytracker.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.archerytracker.data.ArcheryDao
import com.archerytracker.data.SessionWithArrows
import com.archerytracker.domain.ScoreSummary
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    dao: ArcheryDao,
    onNewRound: () -> Unit,
    onOpenSession: (id: Long, complete: Boolean) -> Unit,
    onStats: () -> Unit,
) {
    val sessions by remember { dao.observeSessions() }.collectAsState(initial = null)
    var toDelete by remember { mutableStateOf<SessionWithArrows?>(null) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Archery Tracker") },
                actions = {
                    IconButton(onClick = onStats) { Icon(Icons.Default.ShowChart, contentDescription = "Stats") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewRound,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("New round") },
            )
        },
    ) { padding ->
        val list = sessions
        when {
            list == null -> Unit
            list.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No rounds yet.\nTap New round to start scoring.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        "Tap a round to open it. Press and hold to delete it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(list, key = { it.session.id }) { item ->
                    SessionCard(
                        item,
                        onClick = { onOpenSession(item.session.id, item.session.isComplete) },
                        onLongClick = { toDelete = item },
                    )
                }
            }
        }
    }

    toDelete?.let { item ->
        DeleteRoundDialog(
            roundName = item.session.roundName,
            onConfirm = {
                toDelete = null
                scope.launch { dao.deleteSession(item.session.id) }
            },
            onDismiss = { toDelete = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionCard(item: SessionWithArrows, onClick: () -> Unit, onLongClick: () -> Unit) {
    val round = item.session.round
    val arrows = item.arrows
    val summary = ScoreSummary.of(arrows)
    val date = remember(item.session.startedAt) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.session.startedAt))
    }
    Card(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = if (item.session.isComplete) CardDefaults.cardColors() else
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(round.name, style = MaterialTheme.typography.titleMedium)
                Text(date, style = MaterialTheme.typography.bodyMedium)
                if (!item.session.isComplete) {
                    AssistChip(onClick = onClick, label = { Text("In progress · ${arrows.size}/${round.totalArrows} arrows") })
                } else {
                    Text("${summary.tens} 10s · ${summary.xs} Xs", style = MaterialTheme.typography.bodySmall)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${summary.total}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("of ${round.maxScore}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

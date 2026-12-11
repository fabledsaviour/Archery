package com.archerytracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.archerytracker.data.ArcheryDao
import com.archerytracker.data.toRecords
import com.archerytracker.domain.Dashboard
import com.archerytracker.domain.EndAnalysis
import com.archerytracker.domain.RoundDashboard
import com.archerytracker.domain.TrendPoint
import com.archerytracker.domain.AverageArrow
import com.archerytracker.domain.Venue
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** Series colours, checked for colour-blind separation and contrast in each theme. */
internal data class ChartColors(val training: Color, val competition: Color)

@Composable
internal fun chartColors() = if (isSystemInDarkTheme()) {
    ChartColors(training = Color(0xFF5B8FE0), competition = Color(0xFFE0703F))
} else {
    ChartColors(training = Color(0xFF2A6FDB), competition = Color(0xFFD2481F))
}

private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)
private val monthFormat = DateTimeFormatter.ofPattern("MMM yyyy", Locale.UK)

private fun Double.one() = String.format(Locale.UK, "%.1f", this)
private fun Double.whole() = String.format(Locale.UK, "%.0f", this)
private fun Int.grouped() = String.format(Locale.UK, "%,d", this)

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(dao: ArcheryDao, bottomBar: @Composable () -> Unit = {}) {
    val sessions by remember { dao.observeSessions() }.collectAsState(initial = null)
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var venueFilter by rememberSaveable { mutableStateOf<Venue?>(null) }

    Scaffold(topBar = { TopAppBar(title = { Text("Dashboard") }) }, bottomBar = bottomBar) { padding ->
        val list = sessions ?: return@Scaffold
        val records = remember(list) { list.toRecords() }
        val overview = remember(records) { Dashboard.overview(records) }
        if (overview == null) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Finish or import a round to see your dashboard here.", textAlign = TextAlign.Center)
            }
            return@Scaffold
        }
        val roundName = chosen?.takeIf { it in overview.roundNames } ?: overview.roundNames.first()
        val venues = remember(records, roundName) { Dashboard.venues(records, roundName) }
        // Only filter by a venue this round has been shot at.
        val venue = venueFilter?.takeIf { it in venues }
        val dash = remember(records, roundName, venue) { Dashboard.forRound(records, roundName, venue) } ?: return@Scaffold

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
                    "${overview.rounds.grouped()} rounds and ${overview.arrows.grouped()} arrows since ${overview.firstDate.format(monthFormat)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (overview.roundNames.size > 1) {
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        overview.roundNames.forEach { name ->
                            FilterChip(selected = name == roundName, onClick = { chosen = name }, label = { Text(name) })
                        }
                    }
                }
            }
            if (venues.size > 1) {
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = venue == null,
                            onClick = { venueFilter = null },
                            label = { Text("Both (${venues.values.sum()})") },
                        )
                        Venue.entries.filter { it in venues }.forEach { v ->
                            FilterChip(selected = venue == v, onClick = { venueFilter = v }, label = { Text("${v.label} (${venues.getValue(v)})") })
                        }
                    }
                }
            } else {
                item {
                    Text(
                        "All ${venues.keys.single().label.lowercase()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item { HeadlineTiles(dash) }
            AverageArrow.of(records, roundName, venue)?.let { avg -> item { AverageArrowTiles(avg) } }
            if (dash.trend.size >= 2) item { TrendCard(dash) }
            dash.ends?.let { ends -> item { EndsCard(ends) } }
            item { YearsCard(dash) }
            if (dash.types.size > 1) item { TypesCard(dash) }
        }
    }
}

@Composable
private fun HeadlineTiles(d: RoundDashboard) {
    val change = d.recentAverage - d.average
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Personal best", "${d.best.score}", d.best.date.format(dayFormat), Modifier.weight(1f).fillMaxHeight())
            StatTile(
                "Last ${d.recentCount}",
                d.recentAverage.whole(),
                if (abs(change) < 0.5) "same as overall" else "${if (change > 0) "+" else "−"}${abs(change).whole()} vs overall",
                Modifier.weight(1f).fillMaxHeight(),
            )
            StatTile("Average", d.average.whole(), "${d.rounds} rounds", Modifier.weight(1f).fillMaxHeight())
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Training best", d.trainingBest?.toString() ?: "–", "", Modifier.weight(1f).fillMaxHeight())
            StatTile("Competition best", d.competitionBest?.toString() ?: "–", "", Modifier.weight(1f).fillMaxHeight())
            StatTile("Golds", d.goldsPerRound?.one() ?: "–", "per round", Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun AverageArrowTiles(a: AverageArrow) {
    val two = { v: Double -> String.format(Locale.UK, "%.2f", v) }
    val change = a.change
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile(
            "Average arrow",
            two(a.value),
            "last ${a.rounds} ${if (a.rounds == 1) "round" else "rounds"}",
            Modifier.weight(1f).fillMaxHeight(),
        )
        StatTile(
            "Last round",
            two(a.latest),
            when {
                change == null -> "per arrow"
                abs(change) < 0.005 -> "average unchanged"
                else -> "moved it ${if (change > 0) "+" else "−"}${two(abs(change))}"
            },
            Modifier.weight(1f).fillMaxHeight(),
        )
        StatTile("All time", two(a.allTime), "per arrow", Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun ChartCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun TrendCard(d: RoundDashboard) {
    val colors = chartColors()
    var selected by remember(d) { mutableStateOf(d.trend.lastIndex) }
    val p = d.trend[selected]
    ChartCard("Score over time") {
        Text(
            "${p.date.format(dayFormat)} · ${p.sessionType} · ${p.venue.label}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "${p.score}  ·  ${Dashboard.ROLLING}-round average ${p.rollingAverage.whole()}",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        ScoreChart(d.trend, selected, colors, onSelect = { selected = it })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LegendDot(colors.training, "Training")
            if (d.trend.any { it.isCompetition }) LegendDot(colors.competition, "Competition")
            LegendLine(MaterialTheme.colorScheme.onSurface, "${Dashboard.ROLLING}-round average")
        }
        Text(
            "Tap the chart to see a round.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(10.dp)) { drawCircle(color) }
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LegendLine(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(16.dp).height(10.dp)) {
            drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx())
        }
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

/** A tidy axis range and step covering [lo]..[hi] with about four gridlines. */
private fun niceAxis(lo: Double, hi: Double): Triple<Double, Double, Double> {
    val span = (hi - lo).coerceAtLeast(1.0)
    val raw = span / 4
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0, 20.0, 25.0, 50.0, 100.0, 200.0).first { it >= raw }
    return Triple(floor(lo / step) * step, ceil(hi / step) * step, step)
}

/** Draws horizontal gridlines with their labels down the left edge, and returns the y position of a value. */
private fun DrawScope.yAxis(
    min: Double, max: Double, step: Double, left: Float, plotBottom: Float,
    grid: Color, text: TextMeasurer, style: TextStyle,
): (Double) -> Float {
    val y = { v: Double -> (plotBottom - (v - min) / (max - min) * plotBottom).toFloat() }
    var v = min
    while (v <= max + 1e-9) {
        val yy = y(v)
        drawLine(grid, Offset(left, yy), Offset(size.width, yy), 1.dp.toPx())
        val label = if (step < 1) v.one() else v.whole()
        val layout = text.measure(label, style)
        drawText(layout, topLeft = Offset(left - layout.size.width - 6.dp.toPx(), yy - layout.size.height / 2f))
        v += step
    }
    return y
}

@Composable
private fun ScoreChart(points: List<TrendPoint>, selected: Int, colors: ChartColors, onSelect: (Int) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surfaceContainerHighest
    val text = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = muted)

    val firstDay = points.first().date.toEpochDay()
    val daySpan = (points.last().date.toEpochDay() - firstDay).coerceAtLeast(1)
    val (min, max, step) = remember(points) {
        niceAxis(points.minOf { minOf(it.score.toDouble(), it.rollingAverage) }, points.maxOf { maxOf(it.score.toDouble(), it.rollingAverage) })
    }
    val best = points.maxOf { it.score }
    val description = "Score over time: ${points.size} rounds from ${points.first().score} to ${points.last().score}, best $best."

    Canvas(
        Modifier.fillMaxWidth().height(200.dp)
            .semantics { contentDescription = description }
            .pointerInput(points) {
                detectTapGestures { tap ->
                    val left = 36.dp.toPx()
                    val x = { i: Int -> left + (points[i].date.toEpochDay() - firstDay).toFloat() / daySpan * (size.width - left - 6.dp.toPx()) }
                    onSelect(points.indices.minBy { abs(x(it) - tap.x) })
                }
            },
    ) {
        val left = 36.dp.toPx()
        val right = size.width - 6.dp.toPx()
        val plotBottom = size.height - 20.dp.toPx()
        val xOf = { i: Int -> left + (points[i].date.toEpochDay() - firstDay).toFloat() / daySpan * (right - left) }
        val yOf = yAxis(min, max, step, left, plotBottom, grid, text, labelStyle)

        // Year marks along the bottom.
        val firstYear = points.first().date.year
        val lastYear = points.last().date.year
        val yearStarts = (firstYear + 1..lastYear).map { LocalDate.of(it, 1, 1) }
        val marks = if (yearStarts.isEmpty()) listOf(points.first().date to points.first().date.format(monthFormat))
        else yearStarts.map { it to it.year.toString() }
        marks.forEach { (date, label) ->
            val xx = left + (date.toEpochDay() - firstDay).toFloat() / daySpan * (right - left)
            drawLine(grid, Offset(xx, plotBottom), Offset(xx, plotBottom + 4.dp.toPx()), 1.dp.toPx())
            val layout = text.measure(label, labelStyle)
            val tx = (xx - layout.size.width / 2f).coerceIn(left, size.width - layout.size.width)
            drawText(layout, topLeft = Offset(tx, plotBottom + 6.dp.toPx()))
        }

        // Crosshair on the selected round.
        val sx = xOf(selected)
        drawLine(muted.copy(alpha = 0.5f), Offset(sx, 0f), Offset(sx, plotBottom), 1.dp.toPx())

        // Training dots under competition dots, each with a ring of the card colour so overlaps stay readable.
        val order = points.indices.sortedBy { points[it].isCompetition }
        order.forEach { i ->
            val c = Offset(xOf(i), yOf(points[i].score.toDouble()))
            drawCircle(surface, 5.dp.toPx(), c)
            drawCircle(if (points[i].isCompetition) colors.competition else colors.training, 4.dp.toPx(), c)
        }

        // Rolling average on top.
        val path = Path()
        points.indices.forEach { i ->
            val o = Offset(xOf(i), yOf(points[i].rollingAverage))
            if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
        }
        drawPath(path, surface, style = Stroke(4.dp.toPx()))
        drawPath(path, ink, style = Stroke(2.dp.toPx()))

        val sc = Offset(sx, yOf(points[selected].score.toDouble()))
        drawCircle(ink, 7.dp.toPx(), sc, style = Stroke(2.dp.toPx()))
    }
}

@Composable
private fun EndsCard(e: EndAnalysis) {
    val colors = chartColors()
    var selected by remember(e) { mutableStateOf<Int?>(null) }
    val diff = e.secondHalfAverage - e.firstHalfAverage
    val n = e.endAverages.size
    ChartCard("Through the round") {
        Text(
            "Average score of each end, from ${e.rounds} rounds with every end recorded.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val s = selected
        Text(
            if (s != null) "End ${s + 1}: ${e.endAverages[s].one()} of ${e.endMax}"
            else "Ends 1–${n / 2}: ${e.firstHalfAverage.one()} · ends ${n / 2 + 1}–$n: ${e.secondHalfAverage.one()}",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        EndChart(e.endAverages, s, colors.training, onSelect = { selected = it })
        val verdict = when {
            abs(diff) < 0.3 -> "You hold your score steady through the round."
            diff < 0 -> "You drop ${abs(diff).one()} points an end in the second half."
            else -> "You gain ${diff.one()} points an end in the second half."
        }
        Text("$verdict Best end ever: ${e.bestEnd} of ${e.endMax}.", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun EndChart(averages: List<Double>, selected: Int?, color: Color, onSelect: (Int) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surfaceContainerHighest
    val text = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = muted)
    val (min, max, step) = remember(averages) { niceAxis(averages.min(), averages.max()) }
    val description = "Average score by end, from ${averages.first().one()} on end 1 to ${averages.last().one()} on end ${averages.size}."

    Canvas(
        Modifier.fillMaxWidth().height(160.dp)
            .semantics { contentDescription = description }
            .pointerInput(averages) {
                detectTapGestures { tap ->
                    val left = 36.dp.toPx()
                    val stepX = (size.width - left - 8.dp.toPx()) / (averages.size - 1).coerceAtLeast(1)
                    onSelect(((tap.x - left) / stepX).let { Math.round(it) }.coerceIn(0, averages.lastIndex))
                }
            },
    ) {
        val left = 36.dp.toPx()
        val right = size.width - 8.dp.toPx()
        val plotBottom = size.height - 20.dp.toPx()
        val stepX = (right - left) / (averages.size - 1).coerceAtLeast(1)
        val yOf = yAxis(min, max, step, left, plotBottom, grid, text, labelStyle)
        val pts = averages.mapIndexed { i, v -> Offset(left + i * stepX, yOf(v)) }

        // Label the first and last ends and every fifth one between.
        averages.indices.filter { it == 0 || it == averages.lastIndex || (it + 1) % 5 == 0 }.forEach { i ->
            val layout = text.measure("${i + 1}", labelStyle)
            drawText(layout, topLeft = Offset(pts[i].x - layout.size.width / 2f, plotBottom + 6.dp.toPx()))
        }
        selected?.let { drawLine(muted.copy(alpha = 0.5f), Offset(pts[it].x, 0f), Offset(pts[it].x, plotBottom), 1.dp.toPx()) }

        val path = Path().apply { pts.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
        drawPath(path, color, style = Stroke(2.dp.toPx()))
        pts.forEach {
            drawCircle(surface, 5.dp.toPx(), it)
            drawCircle(color, 4.dp.toPx(), it)
        }
        selected?.let { drawCircle(ink, 7.dp.toPx(), pts[it], style = Stroke(2.dp.toPx())) }
    }
}

@Composable
private fun TableRow(cells: List<String>, header: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        cells.forEachIndexed { i, c ->
            Text(
                c,
                Modifier.weight(if (i == 0) 1.6f else 1f),
                style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
                color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
            )
        }
    }
}

@Composable
private fun YearsCard(d: RoundDashboard) {
    ChartCard("By year") {
        TableRow(listOf("Year", "Rounds", "Average", "Best"), header = true)
        HorizontalDivider()
        d.years.forEach { y -> TableRow(listOf("${y.year}", "${y.rounds}", y.average.whole(), "${y.best}")) }
    }
}

@Composable
private fun TypesCard(d: RoundDashboard) {
    ChartCard("Training and competition") {
        TableRow(listOf("Type", "Rounds", "Average", "Best"), header = true)
        HorizontalDivider()
        d.types.forEach { t -> TableRow(listOf(t.sessionType, "${t.rounds}", t.average.whole(), "${t.best}")) }
    }
}

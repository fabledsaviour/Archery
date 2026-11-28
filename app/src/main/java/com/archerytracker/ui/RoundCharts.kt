package com.archerytracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.archerytracker.domain.Arrow
import com.archerytracker.domain.ArrowValue
import kotlin.math.cos
import kotlin.math.sin

/**
 * A ring chart of how many arrows scored each value, in the colours of the target face,
 * with hits and misses in the middle and the counts written out underneath.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ScoreDistribution(arrows: List<Arrow>) {
    val counts = remember(arrows) {
        ArrowValue.entries.map { v -> v to arrows.count { it.value == v } }.filter { it.second > 0 }
    }
    if (counts.isEmpty()) return
    val total = arrows.size
    val hits = arrows.count { it.value.isHit }
    val gap = MaterialTheme.colorScheme.surface
    val outline = MaterialTheme.colorScheme.outline
    val text = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge
    val description = counts.joinToString(", ") { (v, n) -> "${v.label}: $n" }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(240.dp).semantics { contentDescription = "Arrows by score. $description" }) {
                val outer = size.minDimension / 2
                val thickness = outer * 0.42f
                val mid = outer - thickness / 2
                val arcSize = Size(mid * 2, mid * 2)
                val topLeft = Offset(center.x - mid, center.y - mid)
                var start = -90f
                counts.forEach { (value, n) ->
                    val sweep = 360f * n / total
                    val (fill, ink) = FaceColors.chip(value)
                    drawArc(fill, start, sweep, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(thickness))
                    // White rings need an edge to show against the page.
                    if (fill == FaceColors.White) {
                        val inner = Size((mid - thickness / 2) * 2, (mid - thickness / 2) * 2)
                        val outerSize = Size(outer * 2, outer * 2)
                        drawArc(outline, start, sweep, false, Offset(center.x - outer, center.y - outer), outerSize, style = Stroke(1.dp.toPx()))
                        drawArc(outline, start, sweep, false, Offset(center.x - inner.width / 2, center.y - inner.height / 2), inner, style = Stroke(1.dp.toPx()))
                    }
                    // A thin gap of page colour between segments.
                    val a = Math.toRadians(start.toDouble())
                    drawLine(
                        gap,
                        Offset(center.x + (outer - thickness - 1) * cos(a).toFloat(), center.y + (outer - thickness - 1) * sin(a).toFloat()),
                        Offset(center.x + (outer + 1) * cos(a).toFloat(), center.y + (outer + 1) * sin(a).toFloat()),
                        2.dp.toPx(),
                    )
                    // Label segments big enough to hold one.
                    if (sweep >= 14f) {
                        val m = Math.toRadians((start + sweep / 2).toDouble())
                        val layout = text.measure(value.label, labelStyle.copy(color = ink))
                        drawText(
                            layout,
                            topLeft = Offset(
                                center.x + mid * cos(m).toFloat() - layout.size.width / 2f,
                                center.y + mid * sin(m).toFloat() - layout.size.height / 2f,
                            ),
                        )
                    }
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Hits", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$hits", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Misses", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${total - hits}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            counts.forEach { (value, n) -> CountKey(value, n) }
        }
    }
}

@Composable
private fun CountKey(value: ArrowValue, count: Int) {
    val (fill, _) = FaceColors.chip(value)
    val outline = MaterialTheme.colorScheme.outline
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(12.dp)) {
            drawCircle(fill)
            drawCircle(outline, style = Stroke(1.dp.toPx()))
        }
        Spacer(Modifier.width(4.dp))
        Text("${value.label} × $count", style = MaterialTheme.typography.bodySmall)
    }
}

/** Average score per arrow for each end, with a tap to read an end. */
@Composable
fun EndAverageChart(endAverages: List<Double>, color: Color) {
    if (endAverages.size < 2) return
    var selected by remember(endAverages) { mutableStateOf<Int?>(null) }
    val s = selected
    Text(
        if (s != null) "End ${s + 1}: ${"%.2f".format(endAverages[s])} per arrow"
        else "Best end ${endAverages.indexOf(endAverages.max()) + 1}: ${"%.2f".format(endAverages.max())} per arrow",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
    )
    EndChart(endAverages, s, color, onSelect = { selected = it })
    Text(
        "Tap the chart to see an end.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

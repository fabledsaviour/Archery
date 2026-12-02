package com.archerytracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archerytracker.domain.ArrowValue
import com.archerytracker.domain.Grouping
import com.archerytracker.domain.Scoring
import com.archerytracker.domain.TargetFace

/** An arrow to draw on the face. [emphasised] arrows are drawn larger; [alpha] fades arrows from earlier ends. */
data class PlottedArrow(
    val x: Float,
    val y: Float,
    val emphasised: Boolean = true,
    val label: String? = null,
    val alpha: Float = 1f,
)

/** Fraction of the canvas half-width taken by the face; the rest is space for misses. */
private const val FACE_FRACTION = 0.9f

/**
 * Draws a WA target face with plotted arrows. When [onPlace] is set, pressing on the face
 * shows a marker with the score under the finger; dragging moves it and lifting places it.
 * A magnified circle above the finger shows exactly where the arrow will go, with its score.
 */
@Composable
fun TargetFaceView(
    face: TargetFace,
    arrows: List<PlottedArrow>,
    modifier: Modifier = Modifier,
    grouping: Grouping? = null,
    onPlace: ((x: Float, y: Float) -> Unit)? = null,
) {
    var preview by remember { mutableStateOf<Offset?>(null) }
    val textMeasurer = rememberTextMeasurer()
    val currentOnPlace by rememberUpdatedState(onPlace)

    val input = if (onPlace == null) Modifier else Modifier.pointerInput(face) {
        val radius = size.width / 2f * FACE_FRACTION
        val center = Offset(size.width / 2f, size.height / 2f)
        fun toFace(p: Offset) = Offset((p.x - center.x) / radius, (p.y - center.y) / radius)
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            preview = toFace(down.position)
            var last = down.position
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (change.positionChange() != Offset.Zero) {
                    last = change.position
                    preview = toFace(last)
                    change.consume()
                }
            }
            val placed = toFace(last)
            preview = null
            currentOnPlace?.invoke(placed.x, placed.y)
        }
    }

    Canvas(modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "Target face" }.then(input)) {
        val radius = size.width / 2f * FACE_FRACTION
        drawFace(face, radius)

        for (arrow in arrows) {
            val p = Offset(center.x + arrow.x * radius, center.y + arrow.y * radius)
            val r = if (arrow.emphasised) 6.dp.toPx() else 4.dp.toPx()
            val alpha = arrow.alpha
            drawCircle(Color(0xFF1B1B1B).copy(alpha = alpha), r + 1.5.dp.toPx(), p)
            drawCircle(Color(0xFF76FF03).copy(alpha = alpha), r, p)
            arrow.label?.let {
                val layout = textMeasurer.measure(it, TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Bold))
                drawText(layout, Color.Black, p - Offset(layout.size.width / 2f, layout.size.height / 2f))
            }
        }

        grouping?.let { g ->
            val c = Offset(center.x + g.centerX * radius, center.y + g.centerY * radius)
            drawCircle(
                Color(0xFF6A1B9A),
                radius = (g.spread * radius).coerceAtLeast(4.dp.toPx()),
                center = c,
                style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
            )
            val arm = 8.dp.toPx()
            drawLine(Color(0xFF6A1B9A), c - Offset(arm, 0f), c + Offset(arm, 0f), 3.dp.toPx())
            drawLine(Color(0xFF6A1B9A), c - Offset(0f, arm), c + Offset(0f, arm), 3.dp.toPx())
        }

        preview?.let { pos ->
            val p = Offset(center.x + pos.x * radius, center.y + pos.y * radius)
            val value = Scoring.valueAt(face, pos.x, pos.y)
            drawLine(Color.Black.copy(alpha = 0.5f), Offset(p.x, 0f), Offset(p.x, size.height), 1.dp.toPx())
            drawLine(Color.Black.copy(alpha = 0.5f), Offset(0f, p.y), Offset(size.width, p.y), 1.dp.toPx())
            drawCircle(Color.White, 8.dp.toPx(), p)
            drawCircle(Color(0xFFD50000), 6.dp.toPx(), p)
            drawLoupe(face, radius, arrows, p, value, textMeasurer)
        }
    }
}

/** How much the loupe magnifies the face. */
private const val LOUPE_ZOOM = 3f

/**
 * A magnified circle of the face around [p], drawn above the finger (or below it near the top
 * edge) so the exact spot can be seen while the finger covers it. The score shows under it.
 */
private fun DrawScope.drawLoupe(
    face: TargetFace,
    radius: Float,
    arrows: List<PlottedArrow>,
    p: Offset,
    value: ArrowValue,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
) {
    val loupeR = 56.dp.toPx()
    val lift = loupeR + 40.dp.toPx()
    val above = p.y - lift - loupeR >= 0f
    val lc = Offset(
        p.x.coerceIn(loupeR, size.width - loupeR),
        if (above) p.y - lift else p.y + lift,
    )
    val clip = Path().apply { addOval(Rect(lc, loupeR)) }
    drawCircle(Color.Black.copy(alpha = 0.25f), loupeR + 3.dp.toPx(), lc + Offset(0f, 2.dp.toPx()))
    clipPath(clip) {
        drawCircle(Color(0xFFF2F2F2), loupeR, lc)
        // Map the spot under the finger to the loupe centre, LOUPE_ZOOM times larger.
        withTransform({
            translate(lc.x - p.x, lc.y - p.y)
            scale(LOUPE_ZOOM, LOUPE_ZOOM, pivot = p)
        }) { drawFace(face, radius) }
        for (arrow in arrows) {
            val q = Offset(center.x + arrow.x * radius, center.y + arrow.y * radius)
            val m = lc + (q - p) * LOUPE_ZOOM
            drawCircle(Color(0xFF1B1B1B).copy(alpha = arrow.alpha), 7.5.dp.toPx(), m)
            drawCircle(Color(0xFF76FF03).copy(alpha = arrow.alpha), 6.dp.toPx(), m)
        }
        val arm = 10.dp.toPx()
        drawLine(Color(0xFFD50000), lc - Offset(arm, 0f), lc + Offset(arm, 0f), 2.dp.toPx())
        drawLine(Color(0xFFD50000), lc - Offset(0f, arm), lc + Offset(0f, arm), 2.dp.toPx())
        drawCircle(Color(0xFFD50000), 3.dp.toPx(), lc, style = Stroke(1.5.dp.toPx()))
    }
    drawCircle(Color.White, loupeR, lc, style = Stroke(3.dp.toPx()))
    drawCircle(Color(0xFF444444), loupeR + 1.5.dp.toPx(), lc, style = Stroke(1.dp.toPx()))

    val labelCenter = Offset(lc.x + loupeR * 0.75f, lc.y - loupeR * 0.75f)
    val (bg, fg) = FaceColors.chip(value)
    val coloured = textMeasurer.measure(value.label, TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = fg))
    val pill = coloured.size.height * 0.75f
    drawCircle(Color(0xFF1B1B1B), pill + 1.5.dp.toPx(), labelCenter)
    drawCircle(bg, pill, labelCenter)
    drawText(coloured, topLeft = labelCenter - Offset(coloured.size.width / 2f, coloured.size.height / 2f))
}

private fun DrawScope.drawFace(face: TargetFace, radius: Float) {
    for (ring in face.lowestRing..10) {
        val r = Scoring.ringRadius(face, ring) * radius
        drawCircle(FaceColors.ring(ring), r)
        drawCircle(FaceColors.line(ring), r, style = Stroke(1.dp.toPx()))
    }
    drawCircle(FaceColors.line(10), Scoring.xRingRadius(face) * radius, style = Stroke(1.dp.toPx()))
    val cross = 3.dp.toPx()
    drawLine(FaceColors.Black, center - Offset(cross, 0f), center + Offset(cross, 0f), 1.dp.toPx())
    drawLine(FaceColors.Black, center - Offset(0f, cross), center + Offset(0f, cross), 1.dp.toPx())
}

/** The face of the given value's colour, used for chips. */
fun ArrowValue.chipColors() = FaceColors.chip(this)

package com.archerytracker.domain

import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * One shot arrow. [x] and [y] are where it landed, measured from the centre of the face
 * in units of the face radius (so the outer edge of the scoring area is at distance 1,
 * x grows to the right and y grows downwards). They are null when the arrow was entered
 * on the keypad.
 */
data class Arrow(
    val endIndex: Int,
    val value: ArrowValue,
    val x: Float? = null,
    val y: Float? = null,
) {
    val hasPosition: Boolean get() = x != null && y != null
}

object Scoring {
    /**
     * The score for an arrow at ([x], [y]) on [face]. An arrow exactly on a line scores
     * the higher ring, as in the WA rules.
     */
    fun valueAt(face: TargetFace, x: Float, y: Float): ArrowValue {
        val r = sqrt(x * x + y * y)
        val ringWidth = 1f / face.ringCount
        if (r <= ringWidth / 2f) return ArrowValue.X
        val ringsOut = maxOf(1, ceil(r / ringWidth - 1e-6f).toInt())
        val ring = 11 - ringsOut
        return if (ring < face.lowestRing) ArrowValue.M else ArrowValue.ofRing(ring)
    }

    /** Radius of the outer edge of [ring] on [face], in face-radius units. */
    fun ringRadius(face: TargetFace, ring: Int): Float = (11 - ring).toFloat() / face.ringCount

    /** Radius of the X ring on [face], in face-radius units. */
    fun xRingRadius(face: TargetFace): Float = 0.5f / face.ringCount
}

data class ScoreSummary(
    val total: Int,
    val arrows: Int,
    val hits: Int,
    val tens: Int,
    val xs: Int,
    /** Arrows in the gold (9, 10 or X). */
    val golds: Int = 0,
) {
    val averagePerArrow: Double get() = if (arrows == 0) 0.0 else total.toDouble() / arrows

    companion object {
        fun of(arrows: List<Arrow>) = ScoreSummary(
            total = arrows.sumOf { it.value.points },
            arrows = arrows.size,
            hits = arrows.count { it.value.isHit },
            tens = arrows.count { it.value.isTenOrX },
            xs = arrows.count { it.value == ArrowValue.X },
            golds = arrows.count { it.value.points >= 9 },
        )
    }
}

/**
 * Where a set of arrows grouped. [centerX]/[centerY] is the middle of the group and
 * [spread] is the average distance of the arrows from that middle, all in face-radius
 * units. Only arrows that were placed on the face count.
 */
data class Grouping(
    val centerX: Float,
    val centerY: Float,
    val spread: Float,
    val arrowCount: Int,
) {
    companion object {
        fun of(arrows: List<Arrow>): Grouping? {
            val placed = arrows.filter { it.hasPosition }
            if (placed.size < 2) return null
            val cx = placed.map { it.x!! }.average().toFloat()
            val cy = placed.map { it.y!! }.average().toFloat()
            val spread = placed.map {
                val dx = it.x!! - cx
                val dy = it.y!! - cy
                sqrt(dx * dx + dy * dy)
            }.average().toFloat()
            return Grouping(cx, cy, spread, placed.size)
        }
    }

    /** A plain description of which way the group sits, e.g. "high and left". */
    fun directionLabel(threshold: Float = 0.05f): String {
        val vertical = when {
            centerY < -threshold -> "high"
            centerY > threshold -> "low"
            else -> null
        }
        val horizontal = when {
            centerX < -threshold -> "left"
            centerX > threshold -> "right"
            else -> null
        }
        return when {
            vertical != null && horizontal != null -> "$vertical and $horizontal"
            vertical != null -> vertical
            horizontal != null -> horizontal
            else -> "centred"
        }
    }
}

package com.archerytracker.domain

import kotlin.math.abs

/** Whether scoring dropped, picked up or held steady from the first half of a round to the second. */
enum class HalfTrend { FATIGUE, SECOND_WIND, STEADY }

/** The first half of the ends shot compared with the second half. */
data class HalfComparison(
    /** 1-based end numbers. */
    val firstEnds: IntRange,
    val secondEnds: IntRange,
    val firstAverage: Double,
    val secondAverage: Double,
    val firstGroup: Grouping?,
    val secondGroup: Grouping?,
) {
    /** Change in the average arrow, second half minus first. */
    val change: Double get() = secondAverage - firstAverage

    val trend: HalfTrend
        get() = when {
            change <= -THRESHOLD -> HalfTrend.FATIGUE
            change >= THRESHOLD -> HalfTrend.SECOND_WIND
            else -> HalfTrend.STEADY
        }

    /** Change in group spread in face-radius units (positive means the group opened up), when both halves have one. */
    val spreadChange: Float?
        get() = if (firstGroup != null && secondGroup != null) secondGroup.spread - firstGroup.spread else null

    companion object {
        /** A quarter of a point per arrow: about 15 points over a 60-arrow round. */
        const val THRESHOLD = 0.25
    }
}

data class EndResult(val end: Int, val total: Int, val arrows: Int) {
    val average: Double get() = total.toDouble() / arrows
}

object RoundAnalysis {
    /** Splits the ends shot into two halves (an odd end goes to the first half). Null with fewer than two ends. */
    fun halves(arrows: List<Arrow>): HalfComparison? {
        val byEnd = arrows.groupBy { it.endIndex }.toSortedMap()
        if (byEnd.size < 2) return null
        val ends = byEnd.keys.toList()
        val split = (ends.size + 1) / 2
        val first = ends.take(split).flatMap { byEnd.getValue(it) }
        val second = ends.drop(split).flatMap { byEnd.getValue(it) }
        return HalfComparison(
            firstEnds = (ends.first() + 1)..(ends[split - 1] + 1),
            secondEnds = (ends[split] + 1)..(ends.last() + 1),
            firstAverage = first.map { it.value.points }.average(),
            secondAverage = second.map { it.value.points }.average(),
            firstGroup = Grouping.of(first),
            secondGroup = Grouping.of(second),
        )
    }

    /** Each end's total, in order. */
    fun endResults(arrows: List<Arrow>): List<EndResult> =
        arrows.groupBy { it.endIndex }.toSortedMap().map { (e, list) -> EndResult(e + 1, list.sumOf { it.value.points }, list.size) }

    /** A sentence on how the second half went compared with the first. */
    fun halfSentence(h: HalfComparison, arrowsPerHalf: Int): String {
        val points = abs(h.change * arrowsPerHalf)
        val perArrow = "%.2f".format(abs(h.change))
        return when (h.trend) {
            HalfTrend.FATIGUE ->
                "Fatigue may have set in: your second half was $perArrow an arrow lower, about ${"%.0f".format(points)} points."
            HalfTrend.SECOND_WIND ->
                "You found a second wind: your second half was $perArrow an arrow higher, about ${"%.0f".format(points)} points."
            HalfTrend.STEADY -> "You held steady: both halves were within $perArrow an arrow of each other."
        }
    }
}

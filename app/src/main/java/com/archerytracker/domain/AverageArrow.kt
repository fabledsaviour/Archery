package com.archerytracker.domain

import kotlin.math.abs

/**
 * Your usual score per arrow for one round, taken from your most recent rounds of it.
 * It moves with every round you finish, so it follows your form rather than your whole history.
 */
data class AverageArrow(
    /** Points per arrow over the last [rounds] rounds. */
    val value: Double,
    val rounds: Int,
    val arrows: Int,
    /** The same figure before the latest round was added, or null when there was only one round. */
    val previous: Double?,
    /** Points per arrow over every round of this kind. */
    val allTime: Double,
    /** Points per arrow in the latest round. */
    val latest: Double,
) {
    /** How much the latest round moved the average. */
    val change: Double? get() = previous?.let { value - it }

    companion object {
        /** How many recent rounds the average is taken over. */
        const val WINDOW = 10

        /**
         * The average arrow from [records] (oldest first) of [roundName], or null when there are none.
         * Each round counts by the arrows shot in it, so a part-shot round weighs less.
         */
        fun of(records: List<RoundRecord>, roundName: String, venue: Venue? = null): AverageArrow? {
            val list = records.filter { it.roundName == roundName && (venue == null || it.venue == venue) && it.arrows > 0 }
                .sortedBy { it.date }
            if (list.isEmpty()) return null
            val recent = list.takeLast(WINDOW)
            val before = list.dropLast(1).takeLast(WINDOW)
            return AverageArrow(
                value = perArrow(recent),
                rounds = recent.size,
                arrows = recent.sumOf { it.arrows },
                previous = before.takeIf { it.isNotEmpty() }?.let(::perArrow),
                allTime = perArrow(list),
                latest = perArrow(listOf(list.last())),
            )
        }

        /**
         * The usual average arrow to measure a new round against: the rounds of the same kind at
         * the same venue, or of the same kind anywhere when there are too few at that venue.
         */
        fun baseline(records: List<RoundRecord>, roundName: String, venue: Venue): AverageArrow? {
            val atVenue = records.count { it.roundName == roundName && it.venue == venue && it.arrows > 0 }
            return of(records, roundName, if (atVenue >= MIN_AT_VENUE) venue else null)
        }

        private const val MIN_AT_VENUE = 3

        private fun perArrow(rs: List<RoundRecord>) = rs.sumOf { it.score }.toDouble() / rs.sumOf { it.arrows }
    }
}

/** What went wrong in an end that came in below your usual average, and something to try next. */
data class EndTip(
    /** 1-based. */
    val end: Int,
    val total: Int,
    /** What the end would score at your usual average arrow. */
    val usual: Double,
    val reason: EndTip.Reason,
    val tip: String,
) {
    val shortfall: Double get() = usual - total

    enum class Reason { MISS, STRAY_ARROW, LOW, HIGH, LEFT, RIGHT, WIDE_GROUP, TAILING_OFF, FIRST_END, GENERAL }
}

object EndTips {
    /** An end is flagged when its arrows average at least this many points below your usual. */
    const val THRESHOLD = 1.0

    /** How far (in face-radius units) a group has to sit off the middle to count as off to one side. */
    private const val OFFSET = 0.15f

    /** How much bigger than the rest of the round an end's group has to be to count as wide. */
    private const val WIDE = 1.6f

    /** True when [arrows] of one end average at least [THRESHOLD] below [usual] points per arrow. */
    fun isBelowUsual(arrows: List<Arrow>, usual: Double): Boolean =
        arrows.isNotEmpty() && arrows.sumOf { it.value.points }.toDouble() / arrows.size <= usual - THRESHOLD + 1e-9

    /**
     * A tip for end [endIndex] of a round, or null when it wasn't below your [usual] average arrow.
     * [arrows] are every arrow of the round so far, so the end can be compared with the ones before it.
     */
    fun forEnd(arrows: List<Arrow>, endIndex: Int, usual: Double): EndTip? {
        val end = arrows.filter { it.endIndex == endIndex }
        if (!isBelowUsual(end, usual)) return null
        val total = end.sumOf { it.value.points }
        val (reason, tip) = diagnose(end, arrows.filter { it.endIndex < endIndex }, endIndex, usual)
        return EndTip(endIndex + 1, total, usual * end.size, reason, tip)
    }

    /** A tip for every end of a round that came in below [usual]. */
    fun forRound(arrows: List<Arrow>, usual: Double): List<EndTip> =
        arrows.map { it.endIndex }.distinct().sorted().mapNotNull { forEnd(arrows, it, usual) }

    private fun diagnose(end: List<Arrow>, earlier: List<Arrow>, endIndex: Int, usual: Double): Pair<EndTip.Reason, String> {
        val points = end.map { it.value.points }

        if (end.any { !it.value.isHit }) {
            return EndTip.Reason.MISS to
                "A miss cost you most of this end. Before the next arrow, reset your feet and go through your whole routine. " +
                "A rushed shot after a bad one is the usual way to lose a second."
        }

        // One bad arrow among good ones: the end was fine apart from a single stray.
        if (end.size >= 3) {
            val sorted = points.sorted()
            val rest = sorted.drop(1).average()
            if (rest >= usual - 0.5 && rest - sorted.first() >= 3) {
                return EndTip.Reason.STRAY_ARROW to
                    "One stray arrow pulled this end down; the others were up to your usual. Let it go and don't change your aim for it. " +
                    "Shoot the next end one arrow at a time."
            }
        }

        val group = Grouping.of(end)
        if (group != null && group.arrowCount == end.size) {
            val dx = group.centerX
            val dy = group.centerY
            if (maxOf(abs(dx), abs(dy)) >= OFFSET) {
                return if (abs(dy) >= abs(dx)) {
                    if (dy > 0) {
                        EndTip.Reason.LOW to
                            "Your arrows grouped low. If they're all low together, check your mark or anchor. " +
                            "If it's a dropped bow arm, hold your follow-through until the arrow lands."
                    } else {
                        EndTip.Reason.HIGH to
                            "Your arrows grouped high. Check your anchor is in the same place each time, " +
                            "and keep your head still rather than lifting to watch the arrow."
                    }
                } else {
                    if (dx < 0) {
                        EndTip.Reason.LEFT to
                            "Your arrows grouped left. Check the bow is upright and not canted, and keep your bow hand relaxed. " +
                            "If it carries on, it may be your string alignment or aiming off."
                    } else {
                        EndTip.Reason.RIGHT to
                            "Your arrows grouped right. Check the bow is upright and not canted, and keep your bow hand relaxed. " +
                            "If it carries on, it may be your string alignment or aiming off."
                    }
                }
            }
            val before = Grouping.of(earlier)
            if (before != null && before.arrowCount >= 3 && group.spread > before.spread * WIDE) {
                return EndTip.Reason.WIDE_GROUP to
                    "Your group opened up compared with earlier ends. Slow down: settle into the same anchor and come to full draw " +
                    "before you release each arrow."
            }
        }

        // Scores slipping over the last few ends, later in the round.
        if (endIndex >= 3) {
            val last = earlier.filter { it.endIndex >= endIndex - 2 }
            val firstPart = earlier.filter { it.endIndex < endIndex - 2 }
            if (last.isNotEmpty() && firstPart.isNotEmpty() &&
                last.map { it.value.points }.average() < firstPart.map { it.value.points }.average() - 0.5
            ) {
                return EndTip.Reason.TAILING_OFF to
                    "Your scores have been slipping for a few ends. Take a short break between ends, " +
                    "have a drink and a stretch, and keep your breathing steady before each shot."
            }
        }

        if (endIndex == 0) {
            return EndTip.Reason.FIRST_END to
                "First ends are often low while you settle in. Use the next end to find your rhythm before you change your aim."
        }

        return EndTip.Reason.GENERAL to
            "Take a breath and slow down. Pick one thing to focus on for the next end, such as a smooth release " +
            "or holding your follow-through."
    }
}

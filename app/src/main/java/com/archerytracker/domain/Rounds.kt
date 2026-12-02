package com.archerytracker.domain

/** The value of one arrow, as written on a WA scoresheet. */
enum class ArrowValue(val label: String, val points: Int) {
    X("X", 10),
    TEN("10", 10),
    NINE("9", 9),
    EIGHT("8", 8),
    SEVEN("7", 7),
    SIX("6", 6),
    FIVE("5", 5),
    FOUR("4", 4),
    THREE("3", 3),
    TWO("2", 2),
    ONE("1", 1),
    M("M", 0);

    val isHit: Boolean get() = this != M

    /** True for 10 or X (the "10s" column on a WA scoresheet). */
    val isTenOrX: Boolean get() = this == X || this == TEN

    companion object {
        fun ofRing(ring: Int): ArrowValue = when (ring) {
            10 -> TEN
            9 -> NINE
            8 -> EIGHT
            7 -> SEVEN
            6 -> SIX
            5 -> FIVE
            4 -> FOUR
            3 -> THREE
            2 -> TWO
            1 -> ONE
            else -> M
        }
    }
}

/**
 * A WA target face. [lowestRing] is the lowest scoring ring printed on the face:
 * 1 for a full ten-zone face, 5 for the 80cm six-ring compound face and 6 for a
 * single spot of the 40cm triple spot.
 */
enum class TargetFace(val label: String, val diameterCm: Int, val lowestRing: Int) {
    FULL_122("122cm", 122, 1),
    FULL_80("80cm", 80, 1),
    SIX_RING_80("80cm 6-ring", 80, 5),
    FULL_60("60cm", 60, 1),
    FULL_40("40cm", 40, 1),
    TRIPLE_40("40cm triple spot", 40, 6);

    /** Number of scoring rings drawn on this face. */
    val ringCount: Int get() = 11 - lowestRing

    /** Values that can be scored on this face, best first. */
    val possibleValues: List<ArrowValue>
        get() = listOf(ArrowValue.X) +
            (10 downTo lowestRing).map { ArrowValue.ofRing(it) } +
            ArrowValue.M
}

/**
 * One distance of a round, e.g. 36 arrows at 70m on a 122cm face in ends of 6.
 * [distance] is in yards when [inYards] is true, otherwise metres.
 */
data class RoundSegment(
    val distance: Int,
    val face: TargetFace,
    val ends: Int,
    val arrowsPerEnd: Int,
    val inYards: Boolean = false,
) {
    val arrows: Int get() = ends * arrowsPerEnd

    /** e.g. "70m" or "20yd". */
    val distanceLabel: String get() = if (inYards) "${distance}yd" else "${distance}m"
}

data class RoundDefinition(
    val name: String,
    val segments: List<RoundSegment>,
) {
    init {
        require(segments.isNotEmpty()) { "A round needs at least one distance" }
    }

    val totalEnds: Int get() = segments.sumOf { it.ends }
    val totalArrows: Int get() = segments.sumOf { it.arrows }
    val maxScore: Int get() = totalArrows * 10

    /** The segment that [endIndex] (0-based, counted across the whole round) belongs to. */
    fun segmentForEnd(endIndex: Int): RoundSegment {
        var remaining = endIndex
        for (segment in segments) {
            if (remaining < segment.ends) return segment
            remaining -= segment.ends
        }
        return segments.last()
    }

    /** The index of the segment that [endIndex] belongs to. */
    fun segmentIndexForEnd(endIndex: Int): Int = segments.indexOf(segmentForEnd(endIndex))

    /** The first end (0-based, across the whole round) of segment [segmentIndex]. */
    fun firstEndOfSegment(segmentIndex: Int): Int =
        segments.take(segmentIndex).sumOf { it.ends }

    fun arrowsInEnd(endIndex: Int): Int = segmentForEnd(endIndex).arrowsPerEnd

    /** A one-line description such as "70m · 122cm · 12×6". */
    val description: String
        get() = segments.joinToString(" + ") {
            "${it.distanceLabel} · ${it.face.label} · ${it.ends}×${it.arrowsPerEnd}"
        }

    /**
     * Encodes the segments for storage, e.g. "70|FULL_122|12|6;50|FULL_80|12|3".
     * Yard distances get a "y" suffix, e.g. "20y|FULL_60|10|6".
     */
    fun encodeSegments(): String = segments.joinToString(";") {
        "${it.distance}${if (it.inYards) "y" else ""}|${it.face.name}|${it.ends}|${it.arrowsPerEnd}"
    }

    companion object {
        fun decodeSegments(encoded: String): List<RoundSegment> =
            encoded.split(";").filter { it.isNotBlank() }.map { part ->
                val (distance, face, ends, perEnd) = part.split("|")
                val yards = distance.endsWith("y")
                RoundSegment(distance.removeSuffix("y").toInt(), TargetFace.valueOf(face), ends.toInt(), perEnd.toInt(), yards)
            }
    }
}

/**
 * Standard rounds offered when starting a new round: World Archery plus the Portsmouth, in ends
 * of 3 or 6. Rounds are grouped by name in stats, so different end sizes of one round count together.
 */
object WaRounds {
    private fun single(name: String, distance: Int, face: TargetFace, ends: Int, perEnd: Int) =
        RoundDefinition(name, listOf(RoundSegment(distance, face, ends, perEnd)))

    val all: List<RoundDefinition> = listOf(
        RoundDefinition("Portsmouth", listOf(RoundSegment(20, TargetFace.FULL_60, 20, 3, inYards = true))),
        // The same 60 arrows shot as 10 ends of 6. It shares the name, so both count as one round in stats.
        RoundDefinition("Portsmouth", listOf(RoundSegment(20, TargetFace.FULL_60, 10, 6, inYards = true))),
        single("WA 18m (indoor)", 18, TargetFace.FULL_40, 20, 3),
        single("WA 18m triple spot", 18, TargetFace.TRIPLE_40, 20, 3),
        single("WA 25m (indoor)", 25, TargetFace.FULL_60, 20, 3),
        single("WA 70m (720)", 70, TargetFace.FULL_122, 12, 6),
        single("WA 60m (720)", 60, TargetFace.FULL_122, 12, 6),
        single("WA 50m Barebow (720)", 50, TargetFace.FULL_122, 12, 6),
        single("WA 50m Compound (720)", 50, TargetFace.SIX_RING_80, 12, 6),
        RoundDefinition(
            "WA 1440 Men",
            listOf(
                RoundSegment(90, TargetFace.FULL_122, 6, 6),
                RoundSegment(70, TargetFace.FULL_122, 6, 6),
                RoundSegment(50, TargetFace.FULL_80, 12, 3),
                RoundSegment(30, TargetFace.FULL_80, 12, 3),
            ),
        ),
        RoundDefinition(
            "WA 1440 Women",
            listOf(
                RoundSegment(70, TargetFace.FULL_122, 6, 6),
                RoundSegment(60, TargetFace.FULL_122, 6, 6),
                RoundSegment(50, TargetFace.FULL_80, 12, 3),
                RoundSegment(30, TargetFace.FULL_80, 12, 3),
            ),
        ),
    )
}

/**
 * Why arrows already shot can't be moved onto this round, or null if they fit: every arrow's end
 * must exist in the round and no end may hold more arrows than the round allows.
 */
fun RoundDefinition.whyArrowsDontFit(arrows: List<Arrow>): String? {
    if (arrows.isEmpty()) return null
    val lastEnd = arrows.maxOf { it.endIndex }
    if (lastEnd >= totalEnds) return "This round has $totalEnds ends, but arrows were shot in ${lastEnd + 1}."
    arrows.groupBy { it.endIndex }.toSortedMap().forEach { (end, list) ->
        if (list.size > arrowsInEnd(end)) {
            return "End ${end + 1} has ${list.size} arrows, but this round has ${arrowsInEnd(end)} an end."
        }
    }
    return null
}

/** The preset name matching [name], ignoring case and spaces at the ends, or [name] as it is. */
fun canonicalRoundName(name: String): String =
    WaRounds.all.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }?.name ?: name.trim()

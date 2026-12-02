package com.archerytracker.domain

import java.time.LocalDate

/** One finished round, whether scored in the app or imported from a spreadsheet. */
data class RoundRecord(
    val date: LocalDate,
    val roundName: String,
    val sessionType: String,
    val score: Int,
    val maxScore: Int,
    val arrows: Int,
    /** Null when the round's golds weren't recorded. */
    val golds: Int?,
    /** Totals of each end in order; empty when not known. */
    val endTotals: List<Int>,
    val venue: Venue = Venue.OUTDOOR,
) {
    /** Anything other than training counts as a competition (BUCS, league matches and so on). */
    val isCompetition: Boolean get() = !sessionType.equals("Training", ignoreCase = true)
}

data class TrendPoint(
    val date: LocalDate,
    val score: Int,
    val sessionType: String,
    val isCompetition: Boolean,
    /** Average of this round and up to [Dashboard.ROLLING] - 1 rounds before it. */
    val rollingAverage: Double,
    val venue: Venue = Venue.OUTDOOR,
)

data class YearRow(val year: Int, val rounds: Int, val average: Double, val best: Int, val arrows: Int)

data class TypeRow(val sessionType: String, val rounds: Int, val average: Double, val best: Int)

/** How scores change through a round, from rounds that have every end recorded. */
data class EndAnalysis(
    val rounds: Int,
    /** Average score of end 1, end 2, and so on. */
    val endAverages: List<Double>,
    val bestEnd: Int,
    val endMax: Int,
    val firstHalfAverage: Double,
    val secondHalfAverage: Double,
)

/** Every round shot, across all round types. */
data class Overview(
    val rounds: Int,
    val arrows: Int,
    val firstDate: LocalDate,
    /** Round types, most shot first. */
    val roundNames: List<String>,
)

data class RoundDashboard(
    val roundName: String,
    val maxScore: Int,
    val rounds: Int,
    val arrows: Int,
    val best: RoundRecord,
    val average: Double,
    /** Average of the last [Dashboard.RECENT] rounds. */
    val recentAverage: Double,
    val recentCount: Int,
    val trainingBest: Int?,
    val competitionBest: Int?,
    /** Average golds per round, over the rounds that recorded golds. */
    val goldsPerRound: Double?,
    /** Oldest first. */
    val trend: List<TrendPoint>,
    /** Newest year first. */
    val years: List<YearRow>,
    /** Most shot first. */
    val types: List<TypeRow>,
    val ends: EndAnalysis?,
)

object Dashboard {
    const val ROLLING = 10
    const val RECENT = 5

    fun overview(records: List<RoundRecord>): Overview? {
        if (records.isEmpty()) return null
        val names = records.groupingBy { it.roundName }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
        return Overview(records.size, records.sumOf { it.arrows }, records.minOf { it.date }, names)
    }

    /** How many rounds of [roundName] were shot at each venue. */
    fun venues(records: List<RoundRecord>, roundName: String): Map<Venue, Int> =
        records.filter { it.roundName == roundName }.groupingBy { it.venue }.eachCount()

    fun forRound(records: List<RoundRecord>, roundName: String, venue: Venue? = null): RoundDashboard? {
        // Sort by date, keeping the original order for rounds on the same day.
        val list = records.filter { it.roundName == roundName && (venue == null || it.venue == venue) }.sortedBy { it.date }
        if (list.isEmpty()) return null
        val scores = list.map { it.score }
        val recent = scores.takeLast(RECENT)
        val withGolds = list.mapNotNull { it.golds }

        val trend = list.mapIndexed { i, r ->
            val window = scores.subList(maxOf(0, i - ROLLING + 1), i + 1)
            TrendPoint(r.date, r.score, r.sessionType, r.isCompetition, window.average(), r.venue)
        }
        val years = list.groupBy { it.date.year }.map { (year, rs) ->
            YearRow(year, rs.size, rs.map { it.score }.average(), rs.maxOf { it.score }, rs.sumOf { it.arrows })
        }.sortedByDescending { it.year }
        val types = list.groupBy { it.sessionType }.map { (type, rs) ->
            TypeRow(type, rs.size, rs.map { it.score }.average(), rs.maxOf { it.score })
        }.sortedWith(compareByDescending<TypeRow> { it.rounds }.thenBy { it.sessionType })

        return RoundDashboard(
            roundName = roundName,
            maxScore = list.last().maxScore,
            rounds = list.size,
            arrows = list.sumOf { it.arrows },
            // The earliest round with the best score: the day the personal best was set.
            best = list.first { it.score == scores.max() },
            average = scores.average(),
            recentAverage = recent.average(),
            recentCount = recent.size,
            trainingBest = list.filter { !it.isCompetition }.maxOfOrNull { it.score },
            competitionBest = list.filter { it.isCompetition }.maxOfOrNull { it.score },
            goldsPerRound = withGolds.takeIf { it.isNotEmpty() }?.average(),
            trend = trend,
            years = years,
            types = types,
            ends = endAnalysis(list),
        )
    }

    private fun endAnalysis(list: List<RoundRecord>): EndAnalysis? {
        // Use the most common number of ends, so every round lines up end for end.
        val endCount = list.map { it.endTotals.size }.filter { it >= 2 }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: return null
        val rounds = list.filter { it.endTotals.size == endCount }
        val averages = (0 until endCount).map { e -> rounds.map { it.endTotals[e] }.average() }
        val half = endCount / 2
        return EndAnalysis(
            rounds = rounds.size,
            endAverages = averages,
            bestEnd = rounds.maxOf { it.endTotals.max() },
            endMax = rounds.last().maxScore / endCount,
            firstHalfAverage = averages.take(half).average(),
            secondHalfAverage = averages.takeLast(endCount - half).average(),
        )
    }
}

package com.archerytracker.domain

/** Personal best, average and trend for each round type that has been shot. */
data class RoundStats(
    val roundName: String,
    val maxScore: Int,
    /** Scores in the order they were shot, oldest first. */
    val scores: List<Int>,
) {
    val count: Int get() = scores.size
    val best: Int get() = scores.max()
    val average: Double get() = scores.average()

    data class Entry(val roundName: String, val shotAt: Long, val score: Int, val maxScore: Int)

    companion object {
        /** Groups finished rounds by name, most-shot round first. */
        fun byRound(entries: List<Entry>): List<RoundStats> =
            entries.groupBy { it.roundName }
                .map { (name, list) ->
                    val sorted = list.sortedBy { it.shotAt }
                    RoundStats(name, sorted.last().maxScore, sorted.map { it.score })
                }
                .sortedWith(compareByDescending<RoundStats> { it.count }.thenBy { it.roundName })
    }
}

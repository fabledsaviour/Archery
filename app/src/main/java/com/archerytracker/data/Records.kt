package com.archerytracker.data

import com.archerytracker.domain.RoundRecord
import com.archerytracker.domain.canonicalRoundName
import java.time.Instant
import java.time.ZoneId

/** Finished rounds as dashboard records, oldest first. Rounds still in progress are left out. */
fun List<SessionWithArrows>.toRecords(zone: ZoneId = ZoneId.systemDefault()): List<RoundRecord> =
    filter { it.session.isComplete }
        .sortedBy { it.session.startedAt }
        .map { it.toRecord(zone) }

fun SessionWithArrows.toRecord(zone: ZoneId = ZoneId.systemDefault()): RoundRecord {
    val round = session.round
    val summary = summary
    val endTotals = if (session.isImported) {
        session.importedEndTotals
    } else {
        // End totals for a round scored in the app, when every end is full.
        val byEnd = arrows.groupBy { it.endIndex }
        val full = (0 until round.totalEnds).all { byEnd[it]?.size == round.arrowsInEnd(it) }
        if (full) (0 until round.totalEnds).map { e -> byEnd.getValue(e).sumOf { it.value.points } } else emptyList()
    }
    return RoundRecord(
        date = Instant.ofEpochMilli(session.startedAt).atZone(zone).toLocalDate(),
        roundName = canonicalRoundName(session.roundName),
        sessionType = session.sessionType,
        score = summary.total,
        maxScore = round.maxScore,
        arrows = summary.arrows,
        golds = if (session.isImported) session.importedGolds else summary.golds,
        endTotals = endTotals,
        venue = session.venueOrUsual,
    )
}

package com.archerytracker.data

import com.archerytracker.domain.ImportedRound
import java.time.ZoneId

data class ImportOutcome(val added: Int, val alreadyThere: Int)

/** Saves imported rounds as finished sessions, skipping any already imported. */
suspend fun ArcheryDao.importRounds(rounds: List<ImportedRound>, zone: ZoneId = ZoneId.systemDefault()): ImportOutcome {
    fun key(day: Long, name: String, score: Int) = "$day|${name.lowercase()}|$score"
    val existing = allSessions()
        .filter { it.isImported }
        .map { key(java.time.Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate().toEpochDay(), it.roundName, it.importedTotal!!) }
        .toMutableSet()
    val toAdd = mutableListOf<SessionEntity>()
    var skipped = 0
    for (r in rounds) {
        val round = r.roundDefinition()
        val k = key(r.date.toEpochDay(), round.name, r.score)
        if (!existing.add(k)) {
            skipped++
            continue
        }
        // Noon on the day, so rounds sort by date and the day never shifts with time zones.
        val time = r.date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        toAdd += SessionEntity(
            roundName = round.name,
            segments = round.encodeSegments(),
            startedAt = time,
            completedAt = time,
            notes = r.notes,
            sessionType = r.sessionType,
            venue = r.venue?.name ?: "",
            importedTotal = r.score,
            importedArrows = r.arrows,
            importedGolds = r.golds,
            importedEnds = r.endTotals.takeIf { it.isNotEmpty() }?.joinToString(","),
        )
    }
    if (toAdd.isNotEmpty()) insertSessions(toAdd)
    return ImportOutcome(added = toAdd.size, alreadyThere = skipped)
}

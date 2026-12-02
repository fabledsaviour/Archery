package com.archerytracker.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/** One round read from a spreadsheet row. Only the total is known, not each arrow. */
data class ImportedRound(
    val date: LocalDate,
    val sessionType: String,
    val roundName: String,
    val arrows: Int,
    val score: Int,
    val golds: Int?,
    val notes: String,
    /** End totals in order, when the sheet has them; empty otherwise. */
    val endTotals: List<Int>,
    /** Null when the sheet doesn't say. */
    val venue: Venue? = null,
) {
    /** The matching preset, or a single-distance round with ends of 3 when the name isn't known. */
    fun roundDefinition(): RoundDefinition {
        WaRounds.all.firstOrNull { it.name.equals(roundName.trim(), ignoreCase = true) }?.let { return it }
        val ends = if (endTotals.isNotEmpty()) endTotals.size else maxOf(1, (arrows + 2) / 3)
        val perEnd = maxOf(1, arrows / ends)
        return RoundDefinition(roundName.trim(), listOf(RoundSegment(0, TargetFace.FULL_60, ends, perEnd)))
    }
}

data class CsvImportResult(val rounds: List<ImportedRound>, val problems: List<String>)

/**
 * Reads a CSV export of a score sheet with one round per row. Columns are found by their
 * header names, so extra columns and column order don't matter. Required: Date, Round Type
 * (or Round) and Score. Optional: Session Type, Arrows Shot, Golds, Notes, Venue (Indoor or Outdoor), End1…EndN.
 */
object CsvImport {
    private val dateFormats: List<DateTimeFormatter> = listOf(
        "d/M/yyyy", "d/M/yy", "yyyy-M-d", "d.M.yyyy",
    ).map { DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.UK) }

    fun parse(text: String): CsvImportResult {
        val rows = parseCsv(text).filter { row -> row.any { it.isNotBlank() } }
        if (rows.isEmpty()) return CsvImportResult(emptyList(), listOf("The file is empty."))

        val header = rows.first().map { it.trim().lowercase(Locale.UK) }
        fun col(vararg names: String) = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } }

        val dateCol = col("date")
        val roundCol = col("round type", "round")
        val scoreCol = col("score", "total")
        val missing = listOfNotNull(
            "Date".takeIf { dateCol == null },
            "Round Type".takeIf { roundCol == null },
            "Score".takeIf { scoreCol == null },
        )
        if (missing.isNotEmpty()) {
            return CsvImportResult(emptyList(), listOf("Couldn't find these columns: ${missing.joinToString()}."))
        }
        val typeCol = col("session type", "type")
        val arrowsCol = col("arrows shot", "arrows")
        val goldsCol = col("golds", "gold")
        val notesCol = col("notes", "note")
        val venueCol = col("venue", "indoor/outdoor", "indoor or outdoor", "location")
        val endCols = generateSequence(1) { it + 1 }
            .map { n -> header.indexOf("end$n").takeIf { it >= 0 } ?: header.indexOf("end $n").takeIf { it >= 0 } }
            .takeWhile { it != null }
            .filterNotNull()
            .toList()

        val rounds = mutableListOf<ImportedRound>()
        val problems = mutableListOf<String>()
        rows.drop(1).forEachIndexed { i, row ->
            val line = i + 2
            fun cell(c: Int?) = c?.let { row.getOrNull(it) }?.trim().orEmpty()
            val dateText = cell(dateCol)
            val scoreText = cell(scoreCol)
            val roundName = cell(roundCol)
            // Blank rows, or rows with only defaults filled in (no date or score), are skipped quietly.
            if (dateText.isEmpty() && scoreText.isEmpty()) return@forEachIndexed
            val date = parseDate(dateText)
            val score = parseInt(scoreText)
            when {
                date == null -> problems += "Row $line: couldn't read the date \"$dateText\"."
                score == null -> problems += "Row $line: couldn't read the score \"$scoreText\"."
                roundName.isEmpty() -> problems += "Row $line: no round type."
                else -> {
                    val ends = endCols.map { parseInt(cell(it)) }
                    // Keep end totals only when every end was filled in.
                    val endTotals = if (ends.isNotEmpty() && ends.all { it != null }) ends.map { it!! } else emptyList()
                    val preset = WaRounds.all.firstOrNull { it.name.equals(roundName, ignoreCase = true) }
                    rounds += ImportedRound(
                        date = date,
                        sessionType = cell(typeCol).ifEmpty { "Training" },
                        roundName = preset?.name ?: roundName,
                        arrows = parseInt(cell(arrowsCol)) ?: preset?.totalArrows ?: (endTotals.size * 3).takeIf { it > 0 } ?: 60,
                        score = score,
                        golds = parseInt(cell(goldsCol)),
                        notes = cell(notesCol),
                        endTotals = endTotals,
                        venue = Venue.parse(cell(venueCol)),
                    )
                }
            }
        }
        if (rounds.isEmpty() && problems.isEmpty()) problems += "No rounds found below the header row."
        return CsvImportResult(rounds, problems)
    }

    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val dayMonthName = Regex("""^(\d{1,2})[- ]([A-Za-z]{3,9})\.?[- ](\d{2}|\d{4})$""")

    fun parseDate(text: String): LocalDate? {
        // Dates like "22-Sep-2025" or "22 Sept 2025": month names are read by their first three
        // letters, because Java's own month names vary ("Sep" vs "Sept").
        dayMonthName.matchEntire(text.trim())?.let { m ->
            val month = months.indexOf(m.groupValues[2].take(3).lowercase(Locale.UK)) + 1
            val year = m.groupValues[3].toInt().let { if (it < 100) 2000 + it else it }
            if (month > 0) return runCatching { LocalDate.of(year, month, m.groupValues[1].toInt()) }.getOrNull()
        }
        val t = text.trim().substringBefore(' ').takeIf { it.contains('/') || it.contains('.') } ?: text.trim()
        for (f in dateFormats) {
            runCatching { return LocalDate.parse(t, f) }
        }
        return null
    }

    private fun parseInt(text: String): Int? =
        text.trim().replace(",", "").toDoubleOrNull()?.let { Math.round(it).toInt() }

    /** Splits CSV text into rows of cells, handling quoted cells with commas, quotes and line breaks. */
    fun parseCsv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        val s = text.removePrefix("﻿")
        while (i < s.length) {
            val c = s[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < s.length && s[i + 1] == '"') { cell.append('"'); i++ } else inQuotes = false
                } else cell.append(c)
            } else when (c) {
                '"' -> inQuotes = true
                ',' -> { row += cell.toString(); cell.clear() }
                '\r' -> Unit
                '\n' -> { row += cell.toString(); cell.clear(); rows += row; row = mutableListOf() }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row += cell.toString(); rows += row }
        return rows
    }
}

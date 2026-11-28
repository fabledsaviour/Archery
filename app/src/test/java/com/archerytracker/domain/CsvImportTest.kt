package com.archerytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvImportTest {
    private val header = "Timestamp,Date,Session Type,Round Type,Arrows Shot,Score,Max Score,Golds,Notes,Year,Score %," +
        (1..20).joinToString(",") { "End$it" } + ",Running Score"

    private fun row(date: String, type: String, round: String, score: String, golds: String, notes: String = "", ends: List<Int>? = null) =
        ",$date,$type,$round,60,$score,600,$golds,$notes,2025,55.0%," +
            (ends?.joinToString(",") ?: List(20) { "" }.joinToString(",")) + ",0"

    @Test
    fun readsSpreadsheetExport() {
        val ends = listOf(16, 13, 10, 15, 18, 15, 11, 14, 10, 17, 18, 13, 17, 19, 11, 20, 12, 21, 22, 14)
        val csv = listOf(
            header,
            row("4-Nov-2024", "Training", "Portsmouth", "212", "1"),
            row("22-Feb-2025", "BUCS", "Portsmouth", "306", "0", "\"Windy, cold\"", ends),
            "",
        ).joinToString("\r\n")
        val result = CsvImport.parse(csv)
        assertEquals(emptyList<String>(), result.problems)
        assertEquals(2, result.rounds.size)

        val first = result.rounds[0]
        assertEquals(LocalDate.of(2024, 11, 4), first.date)
        assertEquals("Training", first.sessionType)
        assertEquals("Portsmouth", first.roundName)
        assertEquals(212, first.score)
        assertEquals(60, first.arrows)
        assertEquals(1, first.golds)
        assertTrue(first.endTotals.isEmpty())

        val bucs = result.rounds[1]
        assertEquals("BUCS", bucs.sessionType)
        assertEquals("Windy, cold", bucs.notes)
        assertEquals(ends, bucs.endTotals)
        assertEquals(306, bucs.endTotals.sum())
        assertEquals(WaRounds.all.first { it.name == "Portsmouth" }, bucs.roundDefinition())
    }

    @Test
    fun reportsBadRowsAndKeepsGoodOnes() {
        val csv = listOf(header, row("not a date", "Training", "Portsmouth", "300", "2"), row("1/11/2025", "NEUAL", "portsmouth", "376", "3"))
            .joinToString("\n")
        val result = CsvImport.parse(csv)
        assertEquals(1, result.rounds.size)
        assertEquals(LocalDate.of(2025, 11, 1), result.rounds[0].date)
        assertEquals("Portsmouth", result.rounds[0].roundName)
        assertEquals(1, result.problems.size)
        assertTrue(result.problems[0], result.problems[0].startsWith("Row 2"))
    }

    @Test
    fun rowsWithOnlyDefaultsAreSkippedQuietly() {
        val csv = "Date,Round Type,Arrows Shot,Score\n4-Sep-2026,Portsmouth,60,374\n,Portsmouth,60,\n,,,\n"
        val result = CsvImport.parse(csv)
        assertEquals(1, result.rounds.size)
        assertTrue(result.problems.isEmpty())
    }

    @Test
    fun missingColumnsAreExplained() {
        val result = CsvImport.parse("Name,Value\nA,1\n")
        assertTrue(result.rounds.isEmpty())
        assertTrue(result.problems.single().contains("Date"))
    }

    @Test
    fun unknownRoundBecomesCustomRound() {
        val csv = "Date,Round Type,Arrows Shot,Score\n5-Jan-2026,Bray I,30,250\n"
        val round = CsvImport.parse(csv).rounds.single()
        val def = round.roundDefinition()
        assertEquals("Bray I", def.name)
        assertEquals(30, def.totalArrows)
        assertEquals(300, def.maxScore)
    }

    @Test
    fun datesInSeveralFormats() {
        assertEquals(LocalDate.of(2025, 2, 22), CsvImport.parseDate("22-Feb-2025"))
        assertEquals(LocalDate.of(2025, 2, 22), CsvImport.parseDate("22/02/2025"))
        assertEquals(LocalDate.of(2025, 2, 22), CsvImport.parseDate("22/02/2025 14:03:11"))
        assertEquals(LocalDate.of(2025, 2, 22), CsvImport.parseDate("2025-02-22"))
        assertEquals(LocalDate.of(2025, 9, 22), CsvImport.parseDate("22-Sep-2025"))
        assertEquals(LocalDate.of(2025, 9, 22), CsvImport.parseDate("22 Sept 2025"))
        assertEquals(LocalDate.of(2026, 9, 4), CsvImport.parseDate("4-sep-26"))
        assertEquals(null, CsvImport.parseDate("31-Feb-2025"))
    }
}

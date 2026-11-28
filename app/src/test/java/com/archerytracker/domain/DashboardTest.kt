package com.archerytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DashboardTest {
    private fun rec(day: Int, score: Int, type: String = "Training", ends: List<Int> = emptyList(), golds: Int? = null, name: String = "Portsmouth") =
        RoundRecord(LocalDate.of(2025, 1, 1).plusDays(day.toLong()), name, type, score, 600, 60, golds, ends)

    @Test
    fun overviewCountsEveryRoundAndOrdersRoundTypesByUse() {
        val o = Dashboard.overview(listOf(rec(3, 400), rec(1, 380, name = "WA 18m (indoor)"), rec(5, 410)))!!
        assertEquals(3, o.rounds)
        assertEquals(180, o.arrows)
        assertEquals(LocalDate.of(2025, 1, 2), o.firstDate)
        assertEquals(listOf("Portsmouth", "WA 18m (indoor)"), o.roundNames)
        assertNull(Dashboard.overview(emptyList()))
    }

    @Test
    fun headlineNumbers() {
        val d = Dashboard.forRound(
            listOf(
                rec(0, 400, golds = 2),
                rec(1, 450, "BUCS"),
                rec(2, 450, golds = 4),
                rec(3, 420),
                rec(4, 430),
                rec(5, 440),
                rec(6, 410, name = "Other"),
            ),
            "Portsmouth",
        )!!
        assertEquals(6, d.rounds)
        assertEquals(450, d.best.score)
        // The first time the best score was shot.
        assertEquals(LocalDate.of(2025, 1, 2), d.best.date)
        assertEquals(431.6667, d.average, 1e-3)
        assertEquals(5, d.recentCount)
        assertEquals(438.0, d.recentAverage, 1e-9)
        assertEquals(450, d.trainingBest)
        assertEquals(450, d.competitionBest)
        assertEquals(3.0, d.goldsPerRound!!, 1e-9)
    }

    @Test
    fun rollingAverageUsesUpToTenRounds() {
        val d = Dashboard.forRound((0 until 12).map { rec(it, 400 + it * 10) }, "Portsmouth")!!
        assertEquals(400.0, d.trend[0].rollingAverage, 1e-9)
        assertEquals(405.0, d.trend[1].rollingAverage, 1e-9)
        // Rounds 3..12 (scores 420..510).
        assertEquals(465.0, d.trend[11].rollingAverage, 1e-9)
    }

    @Test
    fun yearsAndTypes() {
        val records = listOf(rec(0, 400), rec(400, 420), rec(401, 440, "NEUAL"), rec(402, 430))
        val d = Dashboard.forRound(records, "Portsmouth")!!
        assertEquals(listOf(2026, 2025), d.years.map { it.year })
        assertEquals(3, d.years[0].rounds)
        assertEquals(430.0, d.years[0].average, 1e-9)
        assertEquals(440, d.years[0].best)
        assertEquals(listOf("Training", "NEUAL"), d.types.map { it.sessionType })
        assertEquals(true, d.trend.single { it.sessionType == "NEUAL" }.isCompetition)
    }

    @Test
    fun endAnalysisUsesRoundsWithEveryEnd() {
        val d = Dashboard.forRound(
            listOf(
                rec(0, 100, ends = listOf(20, 22, 18, 16)),
                rec(1, 100, ends = listOf(24, 22, 20, 18)),
                rec(2, 100, ends = listOf(29, 1)), // a different number of ends is left out
                rec(3, 100),
            ),
            "Portsmouth",
        )!!
        val e = d.ends!!
        assertEquals(2, e.rounds)
        assertEquals(listOf(22.0, 22.0, 19.0, 17.0), e.endAverages)
        assertEquals(24, e.bestEnd)
        assertEquals(150, e.endMax)
        assertEquals(22.0, e.firstHalfAverage, 1e-9)
        assertEquals(18.0, e.secondHalfAverage, 1e-9)
        assertNull(Dashboard.forRound(listOf(rec(0, 400)), "Portsmouth")!!.ends)
    }
}

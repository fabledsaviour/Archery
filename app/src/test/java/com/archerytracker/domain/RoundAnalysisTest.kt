package com.archerytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoundAnalysisTest {
    private fun end(index: Int, vararg values: ArrowValue) = values.map { Arrow(index, it) }

    @Test
    fun fatigueWhenSecondHalfDrops() {
        val arrows = end(0, ArrowValue.TEN, ArrowValue.NINE, ArrowValue.NINE) +
            end(1, ArrowValue.NINE, ArrowValue.NINE, ArrowValue.NINE) +
            end(2, ArrowValue.EIGHT, ArrowValue.SEVEN, ArrowValue.EIGHT) +
            end(3, ArrowValue.SEVEN, ArrowValue.EIGHT, ArrowValue.SIX)
        val h = RoundAnalysis.halves(arrows)!!
        assertEquals(1..2, h.firstEnds)
        assertEquals(3..4, h.secondEnds)
        assertEquals(55.0 / 6, h.firstAverage, 1e-9)
        assertEquals(44.0 / 6, h.secondAverage, 1e-9)
        assertEquals(HalfTrend.FATIGUE, h.trend)
        assertTrue(RoundAnalysis.halfSentence(h, 6).startsWith("Fatigue may have set in: your second half was 1.83 an arrow lower, about 11 points"))
    }

    @Test
    fun secondWindAndSteady() {
        val up = end(0, ArrowValue.SEVEN) + end(1, ArrowValue.NINE)
        assertEquals(HalfTrend.SECOND_WIND, RoundAnalysis.halves(up)!!.trend)
        val flat = end(0, ArrowValue.NINE, ArrowValue.EIGHT) + end(1, ArrowValue.EIGHT, ArrowValue.NINE)
        assertEquals(HalfTrend.STEADY, RoundAnalysis.halves(flat)!!.trend)
        assertNull(RoundAnalysis.halves(end(0, ArrowValue.NINE)))
    }

    @Test
    fun oddEndCountPutsExtraEndInFirstHalfAndTracksGroups() {
        val arrows = (0 until 5).flatMap { e ->
            val spread = if (e < 3) 0.05f else 0.2f
            listOf(Arrow(e, ArrowValue.NINE, spread, 0f), Arrow(e, ArrowValue.NINE, -spread, 0f))
        }
        val h = RoundAnalysis.halves(arrows)!!
        assertEquals(1..3, h.firstEnds)
        assertEquals(4..5, h.secondEnds)
        assertEquals(0.15f, h.spreadChange!!, 1e-5f)
    }

    @Test
    fun endResults() {
        val r = RoundAnalysis.endResults(end(1, ArrowValue.X, ArrowValue.M) + end(0, ArrowValue.FIVE))
        assertEquals(listOf(1, 2), r.map { it.end })
        assertEquals(listOf(5, 10), r.map { it.total })
    }
}

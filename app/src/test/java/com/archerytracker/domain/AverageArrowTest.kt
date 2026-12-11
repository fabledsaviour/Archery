package com.archerytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class AverageArrowTest {
    private fun round(day: Int, score: Int, arrows: Int = 60, venue: Venue = Venue.INDOOR, name: String = "Portsmouth") =
        RoundRecord(LocalDate.of(2026, 1, 1).plusDays(day.toLong()), name, "Training", score, 600, arrows, null, emptyList(), venue)

    @Test
    fun averageMovesWithEachRound() {
        val records = (0 until 12).map { round(it, 400 + it * 10) }
        val a = AverageArrow.of(records, "Portsmouth")!!
        // Last 10 rounds: 420..510, so 4650 points over 600 arrows.
        assertEquals(10, a.rounds)
        assertEquals(4650.0 / 600, a.value, 1e-9)
        // Before the latest: 410..500.
        assertEquals(4550.0 / 600, a.previous!!, 1e-9)
        assertEquals(100.0 / 600, a.change!!, 1e-9)
        assertEquals(510.0 / 60, a.latest, 1e-9)
        assertEquals((400..510 step 10).sum().toDouble() / 720, a.allTime, 1e-9)
    }

    @Test
    fun partRoundsWeighByArrows() {
        val a = AverageArrow.of(listOf(round(0, 480), round(1, 60, arrows = 12)), "Portsmouth")!!
        assertEquals(540.0 / 72, a.value, 1e-9)
    }

    @Test
    fun baselineFallsBackToAllVenues() {
        val records = listOf(round(0, 480), round(1, 300, venue = Venue.OUTDOOR), round(2, 500), round(3, 520))
        assertEquals(1500.0 / 180, AverageArrow.baseline(records, "Portsmouth", Venue.INDOOR)!!.value, 1e-9)
        assertEquals(1800.0 / 240, AverageArrow.baseline(records, "Portsmouth", Venue.OUTDOOR)!!.value, 1e-9)
        assertNull(AverageArrow.of(records, "WA 18m"))
    }

    private fun end(i: Int, vararg v: ArrowValue) = v.map { Arrow(i, it) }
    private fun at(i: Int, v: ArrowValue, x: Float, y: Float) = Arrow(i, v, x, y)

    @Test
    fun onlyEndsWellBelowUsualGetATip() {
        // Usual 8 an arrow: 21 is exactly a point an arrow below, 22 isn't.
        assertNull(EndTips.forEnd(end(0, ArrowValue.EIGHT, ArrowValue.SEVEN, ArrowValue.SEVEN), 0, 8.0))
        val tip = EndTips.forEnd(end(0, ArrowValue.SEVEN, ArrowValue.SEVEN, ArrowValue.SEVEN), 0, 8.0)!!
        assertEquals(1, tip.end)
        assertEquals(21, tip.total)
        assertEquals(3.0, tip.shortfall, 1e-9)
        assertEquals(EndTip.Reason.FIRST_END, tip.reason)
    }

    @Test
    fun missAndStrayArrow() {
        val earlier = end(0, ArrowValue.EIGHT, ArrowValue.EIGHT, ArrowValue.EIGHT)
        val miss = earlier + end(1, ArrowValue.NINE, ArrowValue.EIGHT, ArrowValue.M)
        assertEquals(EndTip.Reason.MISS, EndTips.forEnd(miss, 1, 8.0)!!.reason)
        val stray = earlier + end(1, ArrowValue.NINE, ArrowValue.EIGHT, ArrowValue.THREE)
        assertEquals(EndTip.Reason.STRAY_ARROW, EndTips.forEnd(stray, 1, 8.0)!!.reason)
    }

    @Test
    fun groupDirectionFromPlacedArrows() {
        val low = listOf(at(2, ArrowValue.SEVEN, 0.02f, 0.35f), at(2, ArrowValue.SEVEN, -0.05f, 0.33f), at(2, ArrowValue.SIX, 0f, 0.42f))
        assertEquals(EndTip.Reason.LOW, EndTips.forEnd(low, 2, 8.0)!!.reason)
        val left = listOf(at(2, ArrowValue.SEVEN, -0.35f, 0.02f), at(2, ArrowValue.SEVEN, -0.33f, -0.05f), at(2, ArrowValue.SIX, -0.42f, 0f))
        assertEquals(EndTip.Reason.LEFT, EndTips.forEnd(left, 2, 8.0)!!.reason)
    }

    @Test
    fun tailingOffLateInTheRound() {
        val arrows = end(0, ArrowValue.NINE, ArrowValue.NINE, ArrowValue.NINE) +
            end(1, ArrowValue.NINE, ArrowValue.NINE, ArrowValue.EIGHT) +
            end(2, ArrowValue.EIGHT, ArrowValue.SEVEN, ArrowValue.SEVEN) +
            end(3, ArrowValue.SEVEN, ArrowValue.SEVEN, ArrowValue.SEVEN) +
            end(4, ArrowValue.SEVEN, ArrowValue.SIX, ArrowValue.SEVEN)
        val tip = EndTips.forEnd(arrows, 4, 8.5)
        assertNotNull(tip)
        assertEquals(EndTip.Reason.TAILING_OFF, tip!!.reason)
        assertEquals(listOf(3, 4, 5), EndTips.forRound(arrows, 8.5).map { it.end })
    }
}

package com.archerytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoringTest {
    @Test
    fun fullFaceRings() {
        val face = TargetFace.FULL_122
        assertEquals(ArrowValue.X, Scoring.valueAt(face, 0f, 0f))
        assertEquals(ArrowValue.X, Scoring.valueAt(face, 0.04f, 0f))
        assertEquals(ArrowValue.TEN, Scoring.valueAt(face, 0.07f, 0f))
        assertEquals(ArrowValue.NINE, Scoring.valueAt(face, 0.15f, 0f))
        assertEquals(ArrowValue.FIVE, Scoring.valueAt(face, 0f, -0.55f))
        assertEquals(ArrowValue.ONE, Scoring.valueAt(face, 0.99f, 0f))
        assertEquals(ArrowValue.M, Scoring.valueAt(face, 1.05f, 0f))
    }

    @Test
    fun lineCutterScoresHigherRing() {
        val face = TargetFace.FULL_122
        assertEquals(ArrowValue.TEN, Scoring.valueAt(face, 0.1f, 0f))
        assertEquals(ArrowValue.NINE, Scoring.valueAt(face, 0.2f, 0f))
        assertEquals(ArrowValue.ONE, Scoring.valueAt(face, 1.0f, 0f))
    }

    @Test
    fun diagonalUsesDistanceFromCentre() {
        // 0.3, 0.4 is 0.5 from the centre: on the 6/5 line, so a 6.
        assertEquals(ArrowValue.SIX, Scoring.valueAt(TargetFace.FULL_80, 0.3f, 0.4f))
    }

    @Test
    fun reducedFaces() {
        val triple = TargetFace.TRIPLE_40
        assertEquals(5, triple.ringCount)
        assertEquals(ArrowValue.X, Scoring.valueAt(triple, 0.05f, 0f))
        assertEquals(ArrowValue.TEN, Scoring.valueAt(triple, 0.15f, 0f))
        assertEquals(ArrowValue.EIGHT, Scoring.valueAt(triple, 0.5f, 0f))
        assertEquals(ArrowValue.SIX, Scoring.valueAt(triple, 0.95f, 0f))
        assertEquals(ArrowValue.M, Scoring.valueAt(triple, 1.1f, 0f))

        val six = TargetFace.SIX_RING_80
        assertEquals(ArrowValue.FIVE, Scoring.valueAt(six, 0.9f, 0f))
        assertEquals(ArrowValue.M, Scoring.valueAt(six, 1.01f, 0f))
    }

    @Test
    fun possibleValuesMatchFace() {
        assertEquals(12, TargetFace.FULL_122.possibleValues.size)
        assertEquals(listOf("X", "10", "9", "8", "7", "6", "M"), TargetFace.TRIPLE_40.possibleValues.map { it.label })
    }

    @Test
    fun summaryCountsTensAndXs() {
        val arrows = listOf(ArrowValue.X, ArrowValue.TEN, ArrowValue.NINE, ArrowValue.M).map { Arrow(0, it) }
        val s = ScoreSummary.of(arrows)
        assertEquals(29, s.total)
        assertEquals(3, s.hits)
        assertEquals(2, s.tens)
        assertEquals(1, s.xs)
        assertEquals(7.25, s.averagePerArrow, 1e-9)
    }

    @Test
    fun groupingCentreAndSpread() {
        val arrows = listOf(
            Arrow(0, ArrowValue.NINE, 0.1f, -0.2f),
            Arrow(0, ArrowValue.NINE, 0.3f, -0.2f),
            Arrow(0, ArrowValue.TEN, null, null),
        )
        val g = Grouping.of(arrows)!!
        assertEquals(0.2f, g.centerX, 1e-5f)
        assertEquals(-0.2f, g.centerY, 1e-5f)
        assertEquals(0.1f, g.spread, 1e-5f)
        assertEquals(2, g.arrowCount)
        assertEquals("high and right", g.directionLabel())
        assertNull(Grouping.of(arrows.take(1)))
    }

    @Test
    fun roundSegmentsEncodeAndLocateEnds() {
        val round = WaRounds.all.first { it.name == "WA 1440 Men" }
        assertEquals(144, round.totalArrows)
        assertEquals(1440, round.maxScore)
        assertEquals(36, round.totalEnds)
        assertEquals(90, round.segmentForEnd(0).distance)
        assertEquals(70, round.segmentForEnd(6).distance)
        assertEquals(50, round.segmentForEnd(12).distance)
        assertEquals(3, round.arrowsInEnd(12))
        assertEquals(30, round.segmentForEnd(35).distance)
        assertEquals(24, round.firstEndOfSegment(3))
        assertEquals(round.segments, RoundDefinition.decodeSegments(round.encodeSegments()))
    }

    @Test
    fun portsmouthIsTwentyYards() {
        val round = WaRounds.all.first { it.name == "Portsmouth" }
        val seg = round.segments.single()
        assertEquals(20, seg.distance)
        assertTrue(seg.inYards)
        assertEquals(TargetFace.FULL_60, seg.face)
        assertEquals(60, round.totalArrows)
        assertEquals(600, round.maxScore)
        assertEquals("20yd · 60cm · 20×3", round.description)
        assertEquals("20y|FULL_60|20|3", round.encodeSegments())
        assertEquals(round.segments, RoundDefinition.decodeSegments(round.encodeSegments()))
    }

    @Test
    fun presetsAreSensible() {
        WaRounds.all.forEach { assertTrue(it.name, it.totalArrows in 60..144) }
        assertEquals(720, WaRounds.all.first { it.name == "WA 70m (720)" }.maxScore)
        assertEquals(600, WaRounds.all.first { it.name == "WA 18m (indoor)" }.maxScore)
    }

    @Test
    fun statsByRound() {
        val stats = RoundStats.byRound(
            listOf(
                RoundStats.Entry("A", 3, 600, 720),
                RoundStats.Entry("A", 1, 550, 720),
                RoundStats.Entry("B", 2, 500, 600),
            ),
        )
        assertEquals("A", stats[0].roundName)
        assertEquals(listOf(550, 600), stats[0].scores)
        assertEquals(600, stats[0].best)
        assertEquals(575.0, stats[0].average, 1e-9)
    }
}

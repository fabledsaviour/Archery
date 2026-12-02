package com.archerytracker.domain

import com.archerytracker.data.SessionEntity
import com.archerytracker.ui.fadeForEndsAgo
import com.archerytracker.ui.withEdits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class EditRoundTest {
    private val portsmouth = WaRounds.all.first { it.name == "Portsmouth" }

    @Test
    fun arrowsMustFitTheNewRound() {
        val threes = (0 until 20).flatMap { e -> List(3) { Arrow(e, ArrowValue.NINE) } }
        assertNull(portsmouth.whyArrowsDontFit(threes))
        assertNull(portsmouth.whyArrowsDontFit(emptyList()))
        assertEquals(
            "This round has 20 ends, but arrows were shot in 21.",
            portsmouth.whyArrowsDontFit(threes + Arrow(20, ArrowValue.NINE)),
        )
        val sixes = List(6) { Arrow(0, ArrowValue.NINE) }
        assertEquals("End 1 has 6 arrows, but this round has 3 an end.", portsmouth.whyArrowsDontFit(sixes))
    }

    @Test
    fun editsChangeRoundAndMoveDateKeepingTimeOfDay() {
        val zone = ZoneId.of("Europe/London")
        val start = LocalDate.of(2026, 11, 20).atTime(18, 30).atZone(zone).toInstant().toEpochMilli()
        val custom = RoundDefinition("Practice", listOf(RoundSegment(20, TargetFace.FULL_60, 20, 3, inYards = true)))
        val s = SessionEntity(roundName = custom.name, segments = custom.encodeSegments(), startedAt = start, completedAt = start + 3_600_000)
        val e = s.withEdits(portsmouth, "NEUAL", LocalDate.of(2026, 11, 22), "League", zone)
        assertEquals("Portsmouth", e.roundName)
        assertEquals(portsmouth.segments, e.round.segments)
        assertEquals("NEUAL", e.sessionType)
        assertEquals("League", e.notes)
        assertEquals(start + 2 * 86_400_000L, e.startedAt)
        assertEquals(e.startedAt + 3_600_000, e.completedAt)
    }

    @Test
    fun earlierEndsFadeWithAge() {
        assertEquals(0.4f, fadeForEndsAgo(1), 1e-6f)
        assertTrue(fadeForEndsAgo(2) < fadeForEndsAgo(1))
        assertEquals(0.12f, fadeForEndsAgo(19), 1e-6f)
    }
}

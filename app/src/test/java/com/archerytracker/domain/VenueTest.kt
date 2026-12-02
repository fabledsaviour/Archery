package com.archerytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class VenueTest {
    @Test
    fun usualVenueFollowsDistanceAndFace() {
        val byName = WaRounds.all.associateBy({ it.name + it.encodeSegments() }, { it.usualVenue() })
        WaRounds.all.filter { it.name == "Portsmouth" }.forEach { assertEquals(Venue.INDOOR, it.usualVenue()) }
        assertEquals(Venue.INDOOR, WaRounds.all.first { it.name == "WA 18m (indoor)" }.usualVenue())
        assertEquals(Venue.INDOOR, WaRounds.all.first { it.name == "WA 25m (indoor)" }.usualVenue())
        assertEquals(Venue.OUTDOOR, WaRounds.all.first { it.name == "WA 70m (720)" }.usualVenue())
        assertEquals(Venue.OUTDOOR, WaRounds.all.first { it.name == "WA 1440 Men" }.usualVenue())
        assertEquals(WaRounds.all.size, byName.size)
    }

    @Test
    fun parsesSpreadsheetText() {
        assertEquals(Venue.INDOOR, Venue.parse("Indoor"))
        assertEquals(Venue.OUTDOOR, Venue.parse(" outdoors"))
        assertNull(Venue.parse(""))
        val csv = "Date,Round Type,Score,Venue\n1/11/2025,Portsmouth,400,Outdoor\n2/11/2025,Portsmouth,410,\n"
        assertEquals(listOf(Venue.OUTDOOR, null), CsvImport.parse(csv).rounds.map { it.venue })
    }

    @Test
    fun dashboardFiltersByVenue() {
        fun rec(day: Long, score: Int, venue: Venue) =
            RoundRecord(LocalDate.of(2025, 1, 1).plusDays(day), "Portsmouth", "Training", score, 600, 60, null, emptyList(), venue)
        val records = listOf(rec(0, 400, Venue.INDOOR), rec(1, 380, Venue.OUTDOOR), rec(2, 420, Venue.INDOOR))
        assertEquals(mapOf(Venue.INDOOR to 2, Venue.OUTDOOR to 1), Dashboard.venues(records, "Portsmouth"))
        assertEquals(3, Dashboard.forRound(records, "Portsmouth")!!.rounds)
        assertEquals(420, Dashboard.forRound(records, "Portsmouth", Venue.INDOOR)!!.best.score)
        assertEquals(380, Dashboard.forRound(records, "Portsmouth", Venue.OUTDOOR)!!.best.score)
    }
}

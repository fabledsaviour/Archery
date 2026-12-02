package com.archerytracker.domain

/** Bow styles offered on the profile. */
enum class BowType(val label: String) {
    BAREBOW("Barebow"),
    LONGBOW("Longbow"),
    RECURVE("Recurve"),
    COMPOUND("Compound"),
    TRADITIONAL("Traditional"),
    ;

    companion object {
        fun fromName(name: String?): BowType? = entries.firstOrNull { it.name == name }
    }
}

/** e.g. "20yd" or "50m". */
fun distanceLabel(distance: Int, inYards: Boolean): String = if (inYards) "${distance}yd" else "${distance}m"

/** Where a round was shot. */
enum class Venue(val label: String) {
    INDOOR("Indoor"),
    OUTDOOR("Outdoor"),
    ;

    companion object {
        fun fromName(name: String?): Venue? = entries.firstOrNull { it.name == name }

        /** Reads "Indoor", "outdoors", "In" and so on, as typed in a spreadsheet. */
        fun parse(text: String): Venue? = when {
            text.trim().startsWith("in", ignoreCase = true) -> INDOOR
            text.trim().startsWith("out", ignoreCase = true) -> OUTDOOR
            else -> null
        }
    }
}

/**
 * Where a round is usually shot, used when none was chosen: short distances on 40cm or 60cm
 * faces (Portsmouth, WA 18m and 25m) are indoor, everything else outdoor.
 */
fun RoundDefinition.usualVenue(): Venue =
    if (segments.all { it.distance <= 25 && it.face.diameterCm <= 60 }) Venue.INDOOR else Venue.OUTDOOR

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

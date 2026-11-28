package com.archerytracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.archerytracker.domain.BowType
import com.archerytracker.domain.distanceLabel

/**
 * The archer's details and equipment. There is one row for now (id 1); the id leaves room
 * for more archers later. Measurements are free text so any units or notes fit, e.g. "28.5" or "+3mm".
 */
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Long = 1,
    val name: String = "",
    val club: String = "",
    /** A [BowType] name, or empty when not chosen. */
    val bowType: String = "",
    val drawLength: String = "",
    val markedWeight: String = "",
    val weightOnFingers: String = "",
    val braceHeight: String = "",
    val tiller: String = "",
    val arrowSpine: String = "",
    val arrowLength: String = "",
    val pointWeight: String = "",
    val fletchings: String = "",
    val arrowNotes: String = "",
) {
    val bow: BowType? get() = BowType.fromName(bowType)
}

/** A crawl or sight mark for one distance, e.g. 20yd: "3rd stitch". */
@Entity(tableName = "marks")
data class MarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val distance: Int,
    val inYards: Boolean,
    val mark: String,
) {
    val distanceLabel: String get() = distanceLabel(distance, inYards)
}

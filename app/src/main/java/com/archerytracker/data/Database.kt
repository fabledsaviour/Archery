package com.archerytracker.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.archerytracker.domain.Arrow
import com.archerytracker.domain.ArrowValue
import com.archerytracker.domain.RoundDefinition
import com.archerytracker.domain.ScoreSummary
import com.archerytracker.domain.Venue
import com.archerytracker.domain.usualVenue
import kotlinx.coroutines.flow.Flow

/** One round shot on one day. */
@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val roundName: String,
    /** The round's distances, encoded with [RoundDefinition.encodeSegments]. */
    val segments: String,
    val startedAt: Long,
    val completedAt: Long? = null,
    val notes: String = "",
    /** "Training", "Competition", or an event name such as "BUCS". */
    @ColumnInfo(defaultValue = "Training") val sessionType: String = "Training",
    /** Set for rounds imported from a spreadsheet, which have a total but no arrows. */
    val importedTotal: Int? = null,
    val importedArrows: Int? = null,
    val importedGolds: Int? = null,
    /** Comma-separated end totals of an imported round, if the sheet had them. */
    val importedEnds: String? = null,
    /** A [Venue] name, or empty for the round's usual venue. */
    @ColumnInfo(defaultValue = "") val venue: String = "",
) {
    val round: RoundDefinition
        get() = RoundDefinition(roundName, RoundDefinition.decodeSegments(segments))
    val isComplete: Boolean get() = completedAt != null
    val venueOrUsual: Venue get() = Venue.fromName(venue) ?: round.usualVenue()
    val isImported: Boolean get() = importedTotal != null
    val importedEndTotals: List<Int>
        get() = importedEnds?.split(",")?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()
}

@Entity(
    tableName = "arrows",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class ArrowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val endIndex: Int,
    /** Order the arrow was entered within its end. */
    val arrowIndex: Int,
    val value: String,
    val x: Float? = null,
    val y: Float? = null,
) {
    fun toArrow() = Arrow(endIndex, ArrowValue.valueOf(value), x, y)
}

data class SessionWithArrows(
    @Embedded val session: SessionEntity,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val arrowEntities: List<ArrowEntity>,
) {
    val arrows: List<Arrow>
        get() = arrowEntities.sortedWith(compareBy({ it.endIndex }, { it.arrowIndex })).map { it.toArrow() }

    /** Score, arrow count and golds, from the arrows or from the imported totals. */
    val summary: ScoreSummary
        get() = if (session.isImported) {
            ScoreSummary(
                total = session.importedTotal!!,
                arrows = session.importedArrows ?: session.round.totalArrows,
                hits = session.importedArrows ?: session.round.totalArrows,
                tens = 0,
                xs = 0,
                golds = session.importedGolds ?: 0,
            )
        } else {
            ScoreSummary.of(arrows)
        }
}

@Dao
interface ArcheryDao {
    @Transaction
    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    fun observeSessions(): Flow<List<SessionWithArrows>>

    @Transaction
    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observeSession(id: Long): Flow<SessionWithArrows?>

    @Transaction
    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun session(id: Long): SessionWithArrows?

    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Insert
    suspend fun insertArrow(arrow: ArrowEntity): Long

    @Delete
    suspend fun deleteArrow(arrow: ArrowEntity)

    @Query("UPDATE sessions SET completedAt = :completedAt WHERE id = :id")
    suspend fun setCompletedAt(id: Long, completedAt: Long?)

    @Query("UPDATE sessions SET notes = :notes WHERE id = :id")
    suspend fun setNotes(id: Long, notes: String)

    @Query("SELECT * FROM sessions")
    suspend fun allSessions(): List<SessionEntity>

    @Insert
    suspend fun insertSessions(sessions: List<SessionEntity>)

    // Profile and marks
    @Query("SELECT * FROM profile WHERE id = 1")
    suspend fun profile(): ProfileEntity?

    @Query("SELECT * FROM profile WHERE id = 1")
    fun observeProfile(): Flow<ProfileEntity?>

    @Upsert
    suspend fun saveProfile(profile: ProfileEntity)

    /** Yards first, then metres, each nearest first. */
    @Query("SELECT * FROM marks ORDER BY inYards DESC, distance ASC")
    fun observeMarks(): Flow<List<MarkEntity>>

    @Insert
    suspend fun insertMark(mark: MarkEntity): Long

    @Query("DELETE FROM marks WHERE id = :id")
    suspend fun deleteMark(id: Long)
}

@Database(
    entities = [SessionEntity::class, ArrowEntity::class, ProfileEntity::class, MarkEntity::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
abstract class ArcheryDatabase : RoomDatabase() {
    abstract fun dao(): ArcheryDao

    companion object {
        fun create(context: Context): ArcheryDatabase =
            Room.databaseBuilder(context, ArcheryDatabase::class.java, "archery.db").build()
    }
}

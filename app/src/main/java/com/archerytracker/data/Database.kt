package com.archerytracker.data

import android.content.Context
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
import com.archerytracker.domain.Arrow
import com.archerytracker.domain.ArrowValue
import com.archerytracker.domain.RoundDefinition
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
) {
    val round: RoundDefinition
        get() = RoundDefinition(roundName, RoundDefinition.decodeSegments(segments))
    val isComplete: Boolean get() = completedAt != null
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
}

@Dao
interface ArcheryDao {
    @Transaction
    @Query("SELECT * FROM sessions ORDER BY startedAt DESC")
    fun observeSessions(): Flow<List<SessionWithArrows>>

    @Transaction
    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observeSession(id: Long): Flow<SessionWithArrows?>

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
}

@Database(entities = [SessionEntity::class, ArrowEntity::class], version = 1, exportSchema = true)
abstract class ArcheryDatabase : RoomDatabase() {
    abstract fun dao(): ArcheryDao

    companion object {
        fun create(context: Context): ArcheryDatabase =
            Room.databaseBuilder(context, ArcheryDatabase::class.java, "archery.db").build()
    }
}

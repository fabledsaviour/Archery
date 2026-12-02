package com.archerytracker.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.archerytracker.domain.BowType
import com.archerytracker.domain.CsvImport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImportAndMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun memoryDb() = Room.inMemoryDatabaseBuilder(context, ArcheryDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor { it.run() }
        .setTransactionExecutor { it.run() }
        .build()

    @Test
    fun importAddsRoundsOnceAndSummariesUseTotals() = runBlocking {
        val db = memoryDb()
        val dao = db.dao()
        val csv = "Date,Session Type,Round Type,Arrows Shot,Score,Golds,Notes\n" +
            "4-Nov-2024,Training,Portsmouth,60,212,1,\n" +
            "1-Nov-2025,NEUAL,Portsmouth,60,376,3,League\n"
        val rounds = CsvImport.parse(csv).rounds

        assertEquals(ImportOutcome(added = 2, alreadyThere = 0), dao.importRounds(rounds))
        assertEquals(ImportOutcome(added = 0, alreadyThere = 2), dao.importRounds(rounds))

        val sessions = dao.observeSessions().first()
        assertEquals(2, sessions.size)
        val league = sessions.first() // newest first
        assertEquals("NEUAL", league.session.sessionType)
        assertEquals("League", league.session.notes)
        assertTrue(league.session.isComplete)
        assertEquals(376, league.summary.total)
        assertEquals(3, league.summary.golds)
        assertEquals(60, league.summary.arrows)
        db.close()
    }

    @Test
    fun profileAndMarksAreSaved() = runBlocking {
        val db = memoryDb()
        val dao = db.dao()
        assertNull(dao.profile())
        dao.saveProfile(ProfileEntity(name = "Craig", bowType = BowType.BAREBOW.name))
        dao.saveProfile(dao.profile()!!.copy(drawLength = "28"))
        val p = dao.profile()!!
        assertEquals("Craig", p.name)
        assertEquals(BowType.BAREBOW, p.bow)
        assertEquals("28", p.drawLength)

        dao.insertMark(MarkEntity(distance = 50, inYards = false, mark = "Point on"))
        val id = dao.insertMark(MarkEntity(distance = 20, inYards = true, mark = "3rd stitch"))
        dao.insertMark(MarkEntity(distance = 30, inYards = false, mark = "6th stitch"))
        assertEquals(listOf("20yd", "30m", "50m"), dao.observeMarks().first().map { it.distanceLabel })
        dao.deleteMark(id)
        assertEquals(2, dao.observeMarks().first().size)
        db.close()
    }

    /** Rounds saved by version 0.1 of the app must survive the update that adds import. */
    @Test
    fun migratesVersionOneDatabaseKeepingRounds() {
        val name = "migration-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v1 ->
            v1.execSQL("CREATE TABLE IF NOT EXISTS `sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `roundName` TEXT NOT NULL, `segments` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, `completedAt` INTEGER, `notes` TEXT NOT NULL)")
            v1.execSQL("CREATE TABLE IF NOT EXISTS `arrows` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `endIndex` INTEGER NOT NULL, `arrowIndex` INTEGER NOT NULL, `value` TEXT NOT NULL, `x` REAL, `y` REAL, FOREIGN KEY(`sessionId`) REFERENCES `sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            v1.execSQL("CREATE INDEX IF NOT EXISTS `index_arrows_sessionId` ON `arrows` (`sessionId`)")
            v1.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            v1.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '4140162368c0c4165828a46ab197d00b')")
            v1.execSQL("INSERT INTO sessions (roundName, segments, startedAt, completedAt, notes) VALUES ('Portsmouth', '20y|FULL_60|20|3', 1000, 2000, '')")
            v1.execSQL("INSERT INTO arrows (sessionId, endIndex, arrowIndex, value, x, y) VALUES (1, 0, 0, 'NINE', 0.1, 0.1), (1, 0, 1, 'X', 0.0, 0.0)")
            v1.version = 1
        }

        val db = Room.databaseBuilder(context, ArcheryDatabase::class.java, name)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        val sessions = runBlocking { db.dao().observeSessions().first() }
        assertEquals(1, sessions.size)
        val s = sessions.single()
        assertEquals("Portsmouth", s.session.roundName)
        assertEquals("Training", s.session.sessionType)
        assertEquals("", s.session.venue)
        assertEquals(com.archerytracker.domain.Venue.INDOOR, s.session.venueOrUsual)
        assertNull(s.session.importedTotal)
        assertEquals(19, s.summary.total)
        assertEquals(2, s.summary.golds)
        db.close()
        context.deleteDatabase(name)
    }
}

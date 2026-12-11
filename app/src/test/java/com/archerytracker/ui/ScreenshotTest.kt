package com.archerytracker.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.archerytracker.data.ArcheryDatabase
import com.archerytracker.data.ArrowEntity
import com.archerytracker.data.SessionEntity
import com.archerytracker.data.importRounds
import com.archerytracker.domain.Scoring
import com.archerytracker.domain.WaRounds
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

/**
 * Renders the main screens with sample data. Run with
 * `./gradlew testDebugUnitTest -Droborazzi.test.record=true` to write PNGs to app/screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var db: ArcheryDatabase
    private var sessionId = 0L

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ArcheryDatabase::class.java)
            .allowMainThreadQueries()
            // Run Room's queries on the calling (main) thread. Otherwise a Flow emission from
            // Room's background thread can drive a Compose test frame there, and Android
            // rejects layout calls off the main thread (CalledFromWrongThreadException).
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        val dao = db.dao()
        val round = WaRounds.all.first { it.name == "WA 70m (720)" }
        val rng = Random(7)
        runBlocking {
            // An older finished round for history and stats.
            listOf(598, 612, 604, 631).forEachIndexed { n, _ ->
                val id = dao.insertSession(
                    SessionEntity(
                        roundName = round.name,
                        segments = round.encodeSegments(),
                        startedAt = 1_760_000_000_000L + n * 86_400_000L * 7,
                        completedAt = 1_760_000_000_000L + n * 86_400_000L * 7 + 7_200_000L,
                    ),
                )
                repeat(round.totalArrows) { i -> dao.insertArrow(sampleArrow(id, i / 6, i % 6, rng, spread = 0.22f - n * 0.02f)) }
            }
            dao.insertMark(com.archerytracker.data.MarkEntity(distance = 20, inYards = true, mark = "3rd stitch"))
            dao.insertMark(com.archerytracker.data.MarkEntity(distance = 70, inYards = false, mark = "Point on, 1 stitch"))
            // A round in progress: 4 ends shot, 2 arrows into the 5th.
            sessionId = dao.insertSession(
                SessionEntity(roundName = round.name, segments = round.encodeSegments(), startedAt = 1_764_300_000_000L),
            )
            repeat(26) { i -> dao.insertArrow(sampleArrow(sessionId, i / 6, i % 6, rng, spread = 0.18f)) }
        }
    }

    private fun sampleArrow(sessionId: Long, end: Int, index: Int, rng: Random, spread: Float): ArrowEntity {
        val x = 0.08f + (rng.nextFloat() - 0.5f) * 2 * spread
        val y = -0.06f + (rng.nextFloat() - 0.5f) * 2 * spread
        return ArrowEntity(
            sessionId = sessionId,
            endIndex = end,
            arrowIndex = index,
            value = Scoring.valueAt(com.archerytracker.domain.TargetFace.FULL_122, x, y).name,
            x = x,
            y = y,
        )
    }

    @After
    fun tearDown() = db.close()

    /** Waits until [readyText] is on screen (the database has loaded), then saves a screenshot. */
    private fun capture(name: String, readyText: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText(readyText, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    @Test
    fun home() {
        compose.setContent { ArcheryTheme { HomeScreen(db.dao(), {}, { _, _ -> }) } }
        capture("1-home", "Oct 30")
    }

    @Test
    fun longPressDeletesRound() {
        compose.setContent { ArcheryTheme { HomeScreen(db.dao(), {}, { _, _ -> }) } }
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("Oct 30", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        val rounds = compose.onAllNodes(androidx.compose.ui.test.hasText("WA 70m (720)"))
        val before = rounds.fetchSemanticsNodes().size
        rounds[1].performTouchInput { longClick() }
        compose.onNode(androidx.compose.ui.test.hasText("Delete this round?")).assertExists()
        capture("6-delete-round", "Delete this round?")
        compose.onNode(androidx.compose.ui.test.hasText("Delete") and androidx.compose.ui.test.hasClickAction()).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("WA 70m (720)")).fetchSemanticsNodes().size == before - 1
        }
    }

    @Test
    fun newRound() {
        compose.setContent { ArcheryTheme { NewRoundScreen(db.dao(), {}, {}) } }
        capture("2-new-round", "Portsmouth")
    }

    @Test
    fun scoringTarget() {
        compose.setContent { ArcheryTheme { ScoringScreen(db.dao(), sessionId, {}, {}) } }
        capture("3-scoring-target", "End 5 of 12")
    }

    @Test
    fun scoringTipAfterLowEnd() {
        // Finish end 5 with four arrows low in the red, well under the usual from earlier rounds.
        runBlocking {
            listOf(-0.05f, 0.04f, 0.1f, -0.02f).forEachIndexed { n, x ->
                val y = 0.52f + n * 0.03f
                db.dao().insertArrow(
                    ArrowEntity(
                        sessionId = sessionId, endIndex = 4, arrowIndex = 2 + n,
                        value = Scoring.valueAt(com.archerytracker.domain.TargetFace.FULL_122, x, y).name, x = x, y = y,
                    ),
                )
            }
        }
        compose.setContent { ArcheryTheme { ScoringScreen(db.dao(), sessionId, {}, {}) } }
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("below your usual", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(androidx.compose.ui.test.hasText("below your usual", substring = true))
        capture("12-end-tip", "below your usual")
    }

    @Test
    fun loupeWhilePlacing() {
        compose.setContent { ArcheryTheme { ScoringScreen(db.dao(), sessionId, {}, {}) } }
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("End 5 of 12")).fetchSemanticsNodes().isNotEmpty()
        }
        // Press just off the gold and hold, without lifting, so the magnifier shows.
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Target face")).performTouchInput {
            down(center + androidx.compose.ui.geometry.Offset(width * 0.09f, height * 0.04f))
            moveBy(androidx.compose.ui.geometry.Offset(2f, 2f))
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screenshots/3b-placing-arrow.png")
    }

    @Test
    fun detail() {
        compose.setContent { ArcheryTheme { DetailScreen(db.dao(), 4, {}, {}, {}) } }
        capture("4-round-summary", "Arrows by score")
        compose.onNode(androidx.compose.ui.test.hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasText("Tap the chart to see an end."))
        capture("4b-round-summary-lower", "Average arrow per end")
        compose.onNode(androidx.compose.ui.test.hasText("WA 70m (720)")).assertExists()
    }

    @Test
    fun importedRound() {
        val csv = "Date,Session Type,Round Type,Arrows Shot,Score,Golds,Notes," + (1..20).joinToString(",") { "End$it" } + "\n" +
            "1-Nov-2025,NEUAL,Portsmouth,60,376,3,League match," +
            "17,17,24,20,16,20,17,19,22,25,24,19,8,24,21,17,16,18,15,17\n"
        val id = runBlocking {
            db.dao().importRounds(com.archerytracker.domain.CsvImport.parse(csv).rounds)
            db.dao().allSessions().first { it.isImported }.id
        }
        compose.setContent { ArcheryTheme { DetailScreen(db.dao(), id, {}, {}, {}) } }
        capture("7-imported-round", "End totals")
    }

    private fun seedSeason() {
        // A season of imported Portsmouth rounds with end totals, slowly improving, plus league matches.
        val rng = Random(3)
        val header = "Date,Session Type,Round Type,Arrows Shot,Score,Golds,Venue," + (1..20).joinToString(",") { "End$it" }
        val rows = (0 until 40).map { n ->
            val date = java.time.LocalDate.of(2025, 1, 6).plusWeeks(n.toLong())
            val type = if (n % 9 == 4) "NEUAL" else "Training"
            val base = 15 + n / 8
            val ends = (0 until 20).map { e -> (base + rng.nextInt(-3, 5) - e / 10).coerceIn(0, 30) }
            "${date.dayOfMonth}/${date.monthValue}/${date.year},$type,Portsmouth,60,${ends.sum()},${rng.nextInt(0, 8)},${if (n % 5 == 2) "Outdoor" else "Indoor"}," + ends.joinToString(",")
        }
        val csv = (listOf(header) + rows).joinToString("\n")
        runBlocking { db.dao().importRounds(com.archerytracker.domain.CsvImport.parse(csv).rounds) }
    }

    @Test
    fun dashboard() {
        seedSeason()
        compose.setContent { ArcheryTheme { MainTabs(db.dao(), {}, { _, _ -> }, startTab = 1) } }
        capture("5-dashboard", "Score over time")
    }

    @Test
    fun dashboardLower() {
        seedSeason()
        compose.setContent { ArcheryTheme { MainTabs(db.dao(), {}, { _, _ -> }, startTab = 1) } }
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("Score over time")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(androidx.compose.ui.test.hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasText("By year"))
        capture("8-dashboard-ends", "By year")
    }

    @Test
    fun profile() {
        runBlocking {
            db.dao().saveProfile(
                com.archerytracker.data.ProfileEntity(
                    name = "Sam Archer", club = "Riverside Bowmen", bowType = "BAREBOW",
                    drawLength = "28.5", braceHeight = "8.75", markedWeight = "32", weightOnFingers = "35.5",
                    tiller = "+3mm", arrowSpine = "600", arrowLength = "29.5", pointWeight = "120",
                    fletchings = "3 x 1.75in vanes", arrowNotes = "Easton Carbon One",
                ),
            )
        }
        compose.setContent { ArcheryTheme { MainTabs(db.dao(), {}, { _, _ -> }, startTab = 2) } }
        capture("9-profile", "Riverside Bowmen")
        compose.onNode(androidx.compose.ui.test.hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasText("Add mark"))
        capture("10-profile-marks", "3rd stitch")
    }

    @Test
    fun editRound() {
        compose.setContent { ArcheryTheme { EditRoundScreen(db.dao(), 4, {}, {}) } }
        capture("11-edit-round", "Save changes")
    }

    @Test
    fun editRoundRefusesRoundTheArrowsDontFit() {
        val portsmouth = WaRounds.all.first { it.name == "Portsmouth" }
        compose.setContent { ArcheryTheme { EditRoundScreen(db.dao(), 4, {}, {}) } }
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("Save changes")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(androidx.compose.ui.test.hasText("WA 70m (720) · ends of 6")).performClick()
        compose.onNode(androidx.compose.ui.test.hasText("${portsmouth.name} · ends of 3")).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("arrows", substring = true) and androidx.compose.ui.test.hasText("End 1 has", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(androidx.compose.ui.test.hasText("Save changes")).assertIsNotEnabled()
    }
}

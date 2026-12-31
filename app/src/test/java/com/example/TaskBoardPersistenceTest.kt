package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupJsonCodec
import com.example.data.backup.UpscFullBackup
import com.example.data.db.DatabaseMigrations
import com.example.data.db.TaskBoardDao
import com.example.data.db.TaskCardEntity
import com.example.data.db.TaskColumnEntity
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.taskboard.TASK_CARD_PALETTE
import com.example.data.taskboard.cardsForColumn
import com.example.data.taskboard.isStickyCardColor
import com.example.data.taskboard.isDoneColumn
import com.example.data.taskboard.decodeSubtasks
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * The 3D task board's persistence: v22 → v23 schema, the four default steps, per-card colours
 * and the long-press move actually surviving into Room (and into a JSON backup).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TaskBoardPersistenceTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var dao: TaskBoardDao
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.taskBoardDao()
        testPrefsFile = File(context.cacheDir, "board_${UUID.randomUUID()}.preferences_pb")
        prefs = UserPreferencesRepository.createForTesting(testPrefsFile)
        repository = AppRepository(context, db, prefs)
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    // ------------------------------------------------------------------- schema

    @Test
    fun theMigrationSqlMatchesWhatRoomGeneratesForTheEntities() {
        fun schemaOf(name: String): String {
            val cursor = db.openHelper.readableDatabase.query(
                "SELECT sql FROM sqlite_master WHERE name = ?", arrayOf(name)
            )
            return cursor.use {
                assertTrue("Room must create $name", it.moveToFirst())
                it.getString(0)
            }
        }
        // Room stores `CREATE TABLE x` while the migration runs `CREATE TABLE IF NOT EXISTS x`;
        // the guard is what makes the migration re-runnable, not part of the shape being pinned.
        fun normalize(sql: String): String =
            sql.trim()
                .replace(Regex("\\s+"), " ")
                .replace("`", "")
                .lowercase()
                .replace("if not exists ", "")

        assertEquals(
            normalize(schemaOf("task_columns")),
            normalize(com.example.data.db.TaskBoardSchemaSql.CREATE_TASK_COLUMNS)
        )
        assertEquals(
            normalize(schemaOf("index_task_columns_sortOrder")),
            normalize(com.example.data.db.TaskBoardSchemaSql.CREATE_TASK_COLUMNS_INDEX)
        )
        assertEquals(
            normalize(schemaOf("task_cards")),
            normalize(com.example.data.db.TaskBoardSchemaSql.CREATE_TASK_CARDS)
        )
        assertEquals(
            normalize(schemaOf("index_task_cards_columnId")),
            normalize(com.example.data.db.TaskBoardSchemaSql.CREATE_TASK_CARDS_COLUMN_INDEX)
        )
        assertEquals(
            normalize(schemaOf("index_task_cards_subjectId")),
            normalize(com.example.data.db.TaskBoardSchemaSql.CREATE_TASK_CARDS_SUBJECT_INDEX)
        )
        assertEquals(
            normalize(schemaOf("index_task_cards_dueDateIso")),
            normalize(com.example.data.db.TaskBoardSchemaSql.CREATE_TASK_CARDS_DUE_INDEX)
        )
    }

    @Test
    fun migratingFromV22CreatesTheBoardAndSeedsTheFourDefaultSteps() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(22) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, o: Int, n: Int) = Unit
                })
                .build()
        )
        val legacy: SupportSQLiteDatabase = helper.writableDatabase
        try {
            DatabaseMigrations.MIGRATION_22_23.migrate(legacy)
            legacy.query("SELECT name, sortOrder, isSystem FROM task_columns ORDER BY sortOrder").use {
                val names = mutableListOf<String>()
                while (it.moveToNext()) {
                    names.add(it.getString(0))
                    assertEquals(1, it.getInt(2))
                }
                assertEquals(listOf("TO-DO", "PROGRESS", "DONE", "BLOCKER"), names)
            }
            // The board tables are queryable right away, with the columns the code expects.
            legacy.query("SELECT id, columnId, title, colorHex, subtasksJson FROM task_cards").use {
                assertEquals(0, it.count)
            }
        } finally {
            helper.close()
        }
    }

    // ------------------------------------------------------------------ seeding

    @Test
    fun aFreshBoardIsSeededOnceWithTheDefaultSteps() = runBlocking {
        assertEquals(4, repository.ensureTaskBoardSeeded())
        assertEquals(
            listOf("TO-DO", "PROGRESS", "DONE", "BLOCKER"),
            dao.getAllColumnsSync().map { it.name }
        )
        // Idempotent: opening the board again must never duplicate the steps.
        assertEquals(0, repository.ensureTaskBoardSeeded())
        assertEquals(4, dao.getColumnCount())
        assertTrue(repository.taskColumnsFlow.first().size == 4)
    }

    @Test
    fun customStepsAreAppendedAndCanHaveTheirOwnColor() = runBlocking {
        repository.ensureTaskBoardSeeded()
        val review = repository.addTaskColumn("REVIEW", "#4C8DFF")
        val research = repository.addTaskColumn("   ")   // blank → sensible default name
        val columns = dao.getAllColumnsSync()
        assertEquals(6, columns.size)
        assertEquals("REVIEW", review.name)
        assertEquals("#4C8DFF", review.accentColorHex)
        assertEquals(5, columns.last().sortOrder)
        assertEquals("નવું સ્ટેપ", research.name)
        assertTrue(research.accentColorHex.isNotBlank())
    }

    // ------------------------------------------------ photo pass: tape + card re-style

    @Test
    fun openingAnOldBoardReTapesTheEmeraldStepOnly() = runBlocking {
        repository.ensureTaskBoardSeeded()
        val done = dao.getAllColumnsSync().first { it.name == "DONE" }
        assertEquals("#2FA0D8", done.accentColorHex)
        assertEquals(0, repository.reTapeLegacyTaskSteps())

        // an install from before the photo pass still wears emerald tape — reopening fixes just that
        dao.upsertColumn(done.copy(accentColorHex = "#2E9E6B"))
        assertEquals(1, repository.reTapeLegacyTaskSteps())
        assertEquals("#2FA0D8", dao.getColumnByIdSync(done.id)!!.accentColorHex)

        // a custom step the user painted emerald is theirs to keep
        val review = repository.addTaskColumn("REVIEW", "#2E9E6B")
        assertEquals(0, repository.reTapeLegacyTaskSteps())
        assertEquals("#2E9E6B", dao.getColumnByIdSync(review.id)!!.accentColorHex)
    }

    @Test
    fun reStyleRewritesOldSwatchesAndLeavesChosenColorsAlone() = runBlocking {
        repository.ensureTaskBoardSeeded()
        val todo = dao.getAllColumnsSync().first { it.name == "TO-DO" }
        val chosen = repository.addTaskCard(todo.id, "History revision", colorHex = "#F2B01E")
        repository.addTaskCard(todo.id, "Geography maps", colorHex = "#9255F5")
        repository.addTaskCard(todo.id, "Polity Laxmikanth", colorHex = "#22D3EE")

        assertEquals(2, repository.restyleLegacyTaskCards())
        val after = cardsForColumn(dao.getAllCardsSync(), todo.id)
        assertEquals("#F2B01E", after.first { it.id == chosen.id }.colorHex)
        after.forEach { assertTrue("colour ${it.colorHex} must be a note colour", isStickyCardColor(it.colorHex)) }
        assertEquals(3, after.map { it.colorHex.uppercase() }.distinct().size)
        assertEquals(listOf(0, 1, 2), after.map { it.sortOrder }.sorted()) // re-styling never re-orders
        // pressing it again does nothing — the plan is empty and no rows are rewritten
        assertEquals(0, repository.restyleLegacyTaskCards())
        assertTrue(TASK_CARD_PALETTE.isNotEmpty())
    }

    // -------------------------------------------------------------------- cards

    @Test
    fun addedCardsGetDifferentColorsInsideOneStep() = runBlocking {
        repository.ensureTaskBoardSeeded()
        val todo = dao.getAllColumnsSync().first { it.name == "TO-DO" }
        repository.addTaskCard(todo.id, "Modern History — revision")
        repository.addTaskCard(todo.id, "Geography — maps")
        repository.addTaskCard(todo.id, "Polity — Laxmiks")
        val cards = cardsForColumn(dao.getAllCardsSync(), todo.id)
        assertEquals(3, cards.size)
        assertEquals(3, cards.map { it.colorHex.uppercase() }.distinct().size)
        assertEquals(listOf(0, 1, 2), cards.map { it.sortOrder })
        cards.forEach { assertTrue(it.title.isNotBlank()) }
    }

    @Test
    fun longPressMovePersistsColumnPositionAndStampsDone() = runBlocking {
        repository.ensureTaskBoardSeeded()
        val columns = dao.getAllColumnsSync()
        val todo = columns.first { it.name == "TO-DO" }
        val progress = columns.first { it.name == "PROGRESS" }
        val done = columns.first { isDoneColumn(it) }

        val a = repository.addTaskCard(todo.id, "CSAT — reasoning set 4")
        val b = repository.addTaskCard(todo.id, "CSAT — comprehension")
        val c = repository.addTaskCard(progress.id, "Essay — outline")

        // Drag A into DONE: it files under the done step and gets a completedAt stamp.
        repository.moveTaskCard(a.id, done.id, 0)
        var moved = dao.getCardByIdSync(a.id)!!
        assertEquals(done.id, moved.columnId)
        assertEquals(0, moved.sortOrder)
        assertNotNull("landing in DONE stamps completedAt", moved.completedAt)
        // The column A left behind closes its gap.
        assertEquals(listOf(b.id), cardsForColumn(dao.getAllCardsSync(), todo.id).map { it.id })

        // Drag B to the TOP of PROGRESS → PROGRESS becomes [B, C], densely ordered.
        repository.moveTaskCard(b.id, progress.id, 0)
        val progressCards = cardsForColumn(dao.getAllCardsSync(), progress.id)
        assertEquals(listOf(b.id, c.id), progressCards.map { it.id })
        assertEquals(listOf(0, 1), progressCards.map { it.sortOrder })

        // Drag A back out of DONE → completedAt clears.
        repository.moveTaskCard(a.id, todo.id, Int.MAX_VALUE)
        moved = dao.getCardByIdSync(a.id)!!
        assertEquals(todo.id, moved.columnId)
        assertNull(moved.completedAt)
        assertEquals(listOf(b.id, c.id), cardsForColumn(dao.getAllCardsSync(), progress.id).map { it.id })
    }

    @Test
    fun movingToAMissingStepChangesNothing() = runBlocking {
        repository.ensureTaskBoardSeeded()
        val todo = dao.getAllColumnsSync().first()
        val card = repository.addTaskCard(todo.id, "Daily current affairs")
        val before = dao.getAllCardsSync()
        repository.moveTaskCard(card.id, targetColumnId = 999_999L, targetIndex = 0)
        assertEquals(before, dao.getAllCardsSync())
    }

    @Test
    fun deletingAStepReFilesItsCardsIntoTheFirstRemainingStep() = runBlocking {
        repository.ensureTaskBoardSeeded()
        val columns = dao.getAllColumnsSync()
        val blocker = columns.first { it.name == "BLOCKER" }
        repository.addTaskCard(blocker.id, "Vision paper — no source")
        repository.addTaskCard(blocker.id, "Interview prep")
        val todo = columns.first { it.name == "TO-DO" }

        repository.deleteTaskColumn(blocker.id)
        val after = dao.getAllColumnsSync()
        assertEquals(3, after.size)
        assertEquals(listOf("TO-DO", "PROGRESS", "DONE"), after.map { it.name })
        assertEquals(listOf(0, 1, 2), after.map { it.sortOrder })
        // Both blocker cards survived and now live in TO-DO.
        val todoCards = cardsForColumn(dao.getAllCardsSync(), todo.id)
        assertEquals(2, todoCards.size)
        assertEquals(
            listOf("Vision paper — no source", "Interview prep"),
            todoCards.map { it.title }
        )
    }

    @Test
    fun theLastStepCannotBeDeleted() = runBlocking {
        val only = repository.addTaskColumn("SOLO")
        repository.deleteTaskColumn(only.id)
        assertEquals(1, dao.getColumnCount())
    }

    @Test
    fun cardEditsRoundTripThroughRoom() = runBlocking {
        repository.ensureTaskBoardSeeded()
        val todo = dao.getAllColumnsSync().first()
        val created = repository.addTaskCard(
            columnId = todo.id,
            title = "  Ethics — case studies  ",
            notes = "Sundarkand + 4 case sets",
            tag = "ETHICS",
            colorHex = "#9255F5",
            dueDateIso = "2026-02-10",
            dueTimeMinutes = 12 * 60 + 30,
            priority = "HIGH"
        )
        val stored = dao.getCardByIdSync(created.id)!!
        assertEquals("Ethics — case studies", stored.title)
        assertEquals("ETHICS", stored.tag)
        assertEquals("2026-02-10", stored.dueDateIso)
        assertEquals(750, stored.dueTimeMinutes)
        assertEquals("HIGH", stored.priority)

        val subtasks = com.example.data.taskboard.TaskSubtask("x", "Read NCERT 12", true)
        repository.updateTaskCard(
            stored.copy(
                progressPercent = 140,
                subtasksJson = com.example.data.taskboard.encodeSubtasks(listOf(subtasks))
            )
        )
        val edited = dao.getCardByIdSync(created.id)!!
        assertEquals(100, edited.progressPercent)
        assertEquals(listOf(subtasks), decodeSubtasks(edited.subtasksJson))

        repository.setTaskCardColor(created.id, "#CF9517")
        assertEquals("#CF9517", dao.getCardByIdSync(created.id)!!.colorHex)

        repository.toggleTaskCardPinned(created.id)
        assertTrue(dao.getCardByIdSync(created.id)!!.isPinned)

        repository.deleteTaskCard(created.id)
        assertNull(dao.getCardByIdSync(created.id))
        // Undo re-inserts the same row (same id → same slot).
        repository.restoreTaskCard(edited.copy(colorHex = "#CF9517", isPinned = true))
        assertNotNull(dao.getCardByIdSync(created.id))
    }

    @Test
    fun restoringDefaultStepsKeepsUserStepsAndCards() = runBlocking {
        repository.ensureTaskBoardSeeded()
        val columns = dao.getAllColumnsSync()
        repository.deleteTaskColumn(columns.first { it.name == "DONE" }.id)
        val custom = repository.addTaskColumn("REVISION", "#2DD4A7")
        val before = dao.getAllCardsSync().size
        repository.addTaskCard(custom.id, "Mains answer — GS2")

        val added = repository.resetTaskBoardDefaults()
        assertEquals(1, added) // DONE came back, everything else stayed
        val names = dao.getAllColumnsSync().map { it.name }
        assertEquals(listOf("TO-DO", "PROGRESS", "BLOCKER", "REVISION", "DONE"), names)
        assertEquals(before + 1, dao.getAllCardsSync().size)
        assertEquals(0, repository.resetTaskBoardDefaults()) // nothing missing anymore
    }

    // ------------------------------------------------------------------- backup

    @Test
    fun boardRowsRideAlongInTheJsonBackup() {
        val columns = listOf(
            TaskColumnEntity(id = 1, name = "TO-DO", accentColorHex = "#E63276", sortOrder = 0, isSystem = true),
            TaskColumnEntity(id = 2, name = "REVIEW", accentColorHex = "#4C8DFF", sortOrder = 1, isSystem = false)
        )
        val cards = listOf(
            TaskCardEntity(id = 11, columnId = 1, title = "History revision", colorHex = "#CF9517"),
            TaskCardEntity(id = 12, columnId = 2, title = "Essay feedback", colorHex = "#2E9E6B")
        )
        val json = BackupJsonCodec.encode(UpscFullBackup(taskColumns = columns, taskCards = cards))
        val decoded = BackupJsonCodec.decode(json)
        assertEquals(columns, decoded.taskColumns)
        assertEquals(cards, decoded.taskCards)
        // An old backup without the board keys still decodes, and the board simply re-seeds.
        val legacy = BackupJsonCodec.decode("""{"backupVersion":1,"exams":[]}""")
        assertTrue(legacy.taskColumns.isEmpty())
        assertTrue(legacy.taskCards.isEmpty())
    }

    @Test
    fun exportBackupJsonCarriesTheSeededBoard() = runBlocking {
        repository.ensureTaskBoardSeeded()
        val todo = dao.getAllColumnsSync().first()
        repository.addTaskCard(todo.id, "PYQ 2019 — Polity")
        val json = repository.exportBackupJson()
        val decoded = BackupJsonCodec.decode(json)
        assertEquals(4, decoded.taskColumns.size)
        assertEquals(1, decoded.taskCards.size)
        assertEquals("PYQ 2019 — Polity", decoded.taskCards.first().title)
    }
}

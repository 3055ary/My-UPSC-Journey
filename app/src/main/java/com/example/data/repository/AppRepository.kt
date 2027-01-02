package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.backup.BackupJsonCodec
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.example.data.backup.FolderBackupManager
import com.example.data.backup.FolderPermissionLostException
import com.example.data.backup.UpscFullBackup
import com.example.data.db.CapsuleEntity
import com.example.data.db.MainsSyllabusCopySql
import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.isMainsSyllabusId
import com.example.data.db.CurrentAffairsEntity
import com.example.data.db.DashboardTileConfigEntity
import com.example.data.db.ExamEntity
import com.example.data.db.FlashcardDeckEntity
import com.example.data.db.FlashcardEntity
import com.example.data.db.FlashcardReviewHistoryEntity
import com.example.data.db.ImportJobEntity
import com.example.data.db.LatestQuestionAttemptRow
import com.example.data.db.LibraryFileEntity
import com.example.data.db.LibraryFolderEntity
import com.example.data.db.MainsAnswerEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.MicrothemeStatsRow
import com.example.data.db.OmrSheetEntity
import com.example.data.db.PracticeSessionEntity
import com.example.data.db.PyqImportReportEntity
import com.example.data.db.PyqLinkEntity
import com.example.data.db.MediaSlot
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.PyqRichMediaCodec
import com.example.data.db.PyqRichMediaConfig
import com.example.data.db.QuestionAnnotationEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.StudyTaskEntity
import com.example.data.db.StudyTimeLogEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.TopicEntity
import com.example.data.db.TargetExamEntity
import com.example.data.db.TaskCardEntity
import com.example.data.db.TaskColumnEntity
import com.example.data.db.UpscDatabase
import com.example.data.db.UserQuestionResponseEntity
import com.example.data.db.isCsatSourceLabel
import com.example.data.db.mergeSourceLabelIntoPaper
import com.example.data.taskboard.DEFAULT_TASK_COLUMNS
import com.example.data.taskboard.TASK_COLUMN_PALETTE
import com.example.data.taskboard.cardsForColumn
import com.example.data.taskboard.isDoneColumn
import com.example.data.taskboard.moveCardToColumn
import com.example.data.taskboard.nextColumnSortOrder
import com.example.data.taskboard.nextTaskCardColor
import com.example.data.taskboard.reTapedStepColorHex
import com.example.data.taskboard.stickyRestylePlan
import com.example.data.library.PdfThumbnailAndFileManager
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.pyqimport.OfflinePyqParsers
import com.example.data.pyqimport.QuestionHashes
import com.example.data.pyqimport.QuestionTypeBackfill
import com.example.data.pyqimport.QuestionSourceExtractor
import com.example.data.seed.BundledSeedHashes
import com.example.data.seed.BundledTextRepair
import com.example.data.seed.BundledTextRepairs
import com.example.data.seed.BundledQuestionDeletions
import com.example.data.seed.BundledQuestionRelinks
import com.example.data.seed.CivilsDailyMicrothemeBank
import com.example.data.seed.DysoPyqBank
import com.example.data.seed.Gpsc2025PyqBank
import com.example.data.seed.Gpsc2026PyqBank
import com.example.data.seed.MicrothemeSeedData
import com.example.data.seed.SubjectCatalogSeed
import com.example.data.seed.SyllabusTopicSeed
import com.example.data.seed.ReasoningToCsatClassifier
import com.example.data.seed.Sti2026PyqBank
import com.example.data.seed.StiPyqBank
import com.example.data.seed.UpscCsatPyqBank
import com.example.data.seed.UpscSubjectsPyqBank
import com.example.data.seed.RetiredUpscSubjectBank
import com.example.data.util.resilient
import com.example.ui.components.DateTimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class DuplicatePdfPolicy { KEEP_BOTH, REPLACE, SKIP }

private const val TAG = "AppRepository"

private const val CLONE_SNAPSHOT_ENTRY = "snapshot.json"
private const val CLONE_README_ENTRY = "README.txt"
private const val CLONE_FILES_PREFIX = "files/"
/** Any device-rooted app-private files dir, up to and including `/files/`. */
private val CLONE_FOREIGN_FILES_ROOT = Regex("""/data/(?:data|user/\d+)/[^"\\]*?/files/""")

private val CLONE_README = """
My UPSC Journey — પૂર્ણ Clone Pack
====================================
આ ફાઇલમાં તમારા મિત્રની એપ બનાવવા જેવો આખો ડેટા છે.

સ્થાપના (બે પગલાં):
1. APK install કરો — Settings & Data Backup > "APK ડાઉનલોડ", અથવા
   https://github.com/3055ary/My-UPSC-Journey/releases/latest
2. એપ ખોલો → Settings & Data Backup → "Clone ZIP રિસ્ટોર કરો" → આ ફાઇલ પસંદ કરો.

શું restore થાય: બધા PYQ + PDF/ફાઇલો + નોટબુક + annotations + ફ્લેશકાર્ડ્સ +
પ્લાનર + મેઇન્સ જવાબો + ડેશબોર્ડ + લાઇબ્રેરી — એટલે કે આખી એપનો clone.
નોંધ: UI સેટિંગ્સ (થીમ/ફોન્ટ/ટાર્ગેટ/રિમાઇન્ડર) ફરી સેટ કરવાના રહેશે; તમારી Gemini API key backup સમયે સેવ હોય તો restore સાથે પાછી આવશે.
""".trimIndent()

// Keep each Room result cursor small. PYQ rows contain complete Gujarati text, options and
// explanations, so an unbounded SELECT * can exceed Android's CursorWindow budget.
private const val PYQ_QUERY_PAGE_SIZE = 50

/** [com.example.data.db.PyqQuestionEntity.stage] value for Mains rows (not MCQs). */
private const val STAGE_MAINS = "MAINS"

data class LibraryPdfImportResult(
    val savedFile: LibraryFileEntity?,
    val wasDuplicate: Boolean,
    val existingFile: LibraryFileEntity? = null
)

/**
 * What [AppRepository.applySyllabusTopicSeedIfNeeded] did on this install — the numbers are only
 * used for the startup log and the tests.
 */
data class SyllabusTopicSeedReport(
    val subjectsAdded: Int = 0,
    val topicsAdded: Int = 0,
    val microthemesAdded: Int = 0,
    val microthemesFiled: Int = 0
)

data class ReasoningToCsatMoveReport(
    val scannedCount: Int = 0,
    val movedCount: Int = 0,
    val skippedIncompatibleCount: Int = 0,
    val linksRemovedCount: Int = 0,
    val linksAddedCount: Int = 0,
    val targetCountsByMicrotheme: Map<String, Int> = emptyMap()
)

class AppRepository(
    private val context: Context,
    private val db: UpscDatabase,
    val preferencesRepository: UserPreferencesRepository
) {
    companion object {
        const val REASONING_TO_CSAT_MOVE_VERSION = 1
        const val MAINS_SYLLABUS_COPY_VERSION = 1
        /** Bumped when the CivilsDaily import dedup key changes (hash + examYear). */
        const val CIVILSDAILY_BANK_VERSION = 2

        /**
         * Version of the "empty syllabus" cleanup ([applySyllabusResetIfNeeded]).
         * 1 deleted the Prelims rows; 2 also deletes the Mains copies (ids >=
         * MAINS_SYLLABUS_ID_BASE), which version 1 missed because the Prelims-only reads hid them.
         */
        const val SYLLABUS_RESET_VERSION = 2
        /** One-time CSAT #50 restore (see restoreDeletedCsatStatementAndArgumentIfNeeded). */
        const val CSAT_RESTORE_PREFS = "csat_restore_flags"
        const val CSAT_RESTORE_KEY = "statement_and_argument_1550_v1"
        const val CSAT_RESTORE_MICRO_ID = 1550L
        /** One-time CSAT classifier link repair (see restoreCsatQuestionLinksIfNeeded). */
        const val CSAT_RELINK_KEY = "csat_classifier_relink_v4"

        /**
         * Version of the one-time "CSAT themes only" plan
         * ([applyCsatOnlyMicrothemePlanIfNeeded]): the 52 CSAT themes in both stages, the app's
         * CSAT questions filed under them, and every other microtheme deleted.
         */
        const val CSAT_ONLY_PLAN_VERSION = 1

        /**
         * Version of the user's topic → microtheme catalogue seed
         * ([applySyllabusTopicSeedIfNeeded], data in [com.example.data.seed.SyllabusTopicSeed]).
         */
        const val SYLLABUS_TOPIC_SEED_VERSION = 1
    }

    private val syllabusDao = db.syllabusDao()
    private val pyqDao = db.pyqDao()
    private val flashcardDao = db.flashcardDao()
    private val questionAnnotationDao = db.questionAnnotationDao()
    private val notebookDao = db.notebookDao()
    private val notebookPageDao = db.notebookPageDao()
    private val plannerDao = db.plannerDao()
    private val practiceDao = db.practiceSessionDao()
    private val mainsAndCaDao = db.mainsAndCurrentAffairsDao()
    private val libraryDao = db.libraryDao()
    private val analyticsDao = db.analyticsAndDashboardDao()
    private val omrDao = db.omrDao()
    private val importJobDao = db.importJobDao()
    private val taskBoardDao = db.taskBoardDao()

    val preferencesFlow: Flow<UserPreferences> = preferencesRepository.preferencesFlow.resilient(tag = "preferencesFlow")

    /** Years the user added on the Syllabus screen; shown in every year filter. */
    suspend fun addCustomExamYear(year: Int) = preferencesRepository.addCustomExamYear(year)

    suspend fun removeCustomExamYear(year: Int) = preferencesRepository.removeCustomExamYear(year)

    // Flows
    val examsFlow: Flow<List<ExamEntity>> = syllabusDao.observeExams().resilient(tag = "examsFlow")
    val subjectsFlow: Flow<List<SubjectEntity>> = syllabusDao.observeSubjects().resilient(tag = "subjectsFlow")
    /** Topics (વિષય → ટોપિક → માઇક્રોથીમ) of the Prelims stage. */
    val topicsFlow: Flow<List<TopicEntity>> = syllabusDao.observeTopics().resilient(tag = "topicsFlow")
    /** Mains copies of the topics (ids >= MAINS_SYLLABUS_ID_BASE). */
    val mainsTopicsFlow: Flow<List<TopicEntity>> = syllabusDao.observeMainsTopics().resilient(tag = "mainsTopicsFlow")
    /** Prelims topics followed by Mains copies — name lookups for either stage. */
    val allTopicsFlow: Flow<List<TopicEntity>> = combine(topicsFlow, mainsTopicsFlow) { a, b -> a + b }
    val microthemesFlow: Flow<List<MicrothemeEntity>> = syllabusDao.observeAllMicrothemes().resilient(tag = "microthemesFlow")
    /** Mains copies of subjects/microthemes (ids >= MAINS_SYLLABUS_ID_BASE). */
    /** Prelims rows followed by Mains copies: name lookups for questions in either stage. */
    val allSubjectsFlow: Flow<List<SubjectEntity>> = combine(subjectsFlow, syllabusDao.observeMainsSubjects()) { a, b -> a + b }
    val allMicrothemesFlow: Flow<List<MicrothemeEntity>> = combine(microthemesFlow, syllabusDao.observeMainsMicrothemes()) { a, b -> a + b }
    val mainsSubjectsFlow: Flow<List<SubjectEntity>> = syllabusDao.observeMainsSubjects().resilient(tag = "mainsSubjectsFlow")
    val mainsMicrothemesFlow: Flow<List<MicrothemeEntity>> = syllabusDao.observeMainsMicrothemes().resilient(tag = "mainsMicrothemesFlow")

    /**
     * The full question bank is needed by several UI states at the same time (home +
     * syllabus, PYQ/practice and the modules hub all combine it). Each collector used to
     * run its own `getAllQuestionsSync()`, so a cold start read and materialised the whole
     * bank two or three times in parallel — the main reason the first screens took seconds
     * to fill in (and tripled the memory the bank occupies).
     *
     * Concurrent reads are now coalesced into a single query whose result list (the same
     * instances) is handed to every waiting collector. A read that starts *after* a write
     * still runs fresh — only overlapping reads are shared, so no invalidation is lost.
     */
    private val questionsReadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val questionsReadLock = Any()
    private var questionsReadInFlight: Deferred<List<PyqQuestionEntity>>? = null

    private suspend fun readAllQuestionsCoalesced(): List<PyqQuestionEntity> {
        val read = synchronized(questionsReadLock) {
            val inFlight = questionsReadInFlight
            if (inFlight != null) {
                inFlight
            } else {
                val fresh = questionsReadScope.async { getAllQuestionsSync() }
                questionsReadInFlight = fresh
                fresh.invokeOnCompletion {
                    synchronized(questionsReadLock) {
                        if (questionsReadInFlight === fresh) questionsReadInFlight = null
                    }
                }
                fresh
            }
        }
        return read.await()
    }

    val pyqQuestionsFlow: Flow<List<PyqQuestionEntity>> = db.invalidationTracker
        .createFlow("pyq_questions")
        .mapLatest { readAllQuestionsCoalesced() }
        .flowOn(Dispatchers.IO)
        .resilient(tag = "pyqQuestionsFlow")
    val questionMicrothemeLinksFlow: Flow<List<QuestionMicrothemeCrossRef>> = pyqDao.observeAllQuestionMicrothemeLinks().resilient(tag = "questionMicrothemeLinksFlow")
    val pyqLinksFlow: Flow<List<PyqLinkEntity>> = pyqDao.observeAllPyqLinks().resilient(tag = "pyqLinksFlow")
    val pyqImportReportsFlow: Flow<List<PyqImportReportEntity>> = pyqDao.observeImportReports().resilient(tag = "pyqImportReportsFlow")
    val microthemeStatsFlow: Flow<List<MicrothemeStatsRow>> = pyqDao.observeMicrothemeStats().resilient(tag = "microthemeStatsFlow")
    val latestAttemptStatusFlow: Flow<List<LatestQuestionAttemptRow>> = pyqDao.observeLatestAttemptStatus().resilient(tag = "latestAttemptStatusFlow")

    val decksFlow: Flow<List<FlashcardDeckEntity>> = flashcardDao.observeDecks().resilient(tag = "decksFlow")
    val cardsFlow: Flow<List<FlashcardEntity>> = flashcardDao.observeAllCards().resilient(tag = "cardsFlow")
    val reviewHistoryFlow: Flow<List<FlashcardReviewHistoryEntity>> = flashcardDao.observeReviewHistory().resilient(tag = "reviewHistoryFlow")

    val tasksFlow: Flow<List<StudyTaskEntity>> = plannerDao.observeAllTasks().resilient(tag = "tasksFlow")
    val targetExamsFlow: Flow<List<TargetExamEntity>> = plannerDao.observeTargetExams().resilient(tag = "targetExamsFlow")

    val practiceSessionsFlow: Flow<List<PracticeSessionEntity>> = practiceDao.observeSessions().resilient(tag = "practiceSessionsFlow")
    val allResponsesFlow: Flow<List<UserQuestionResponseEntity>> = practiceDao.observeAllResponses().resilient(tag = "allResponsesFlow")

    val mainsAnswersFlow: Flow<List<MainsAnswerEntity>> = mainsAndCaDao.observeMainsAnswers().resilient(tag = "mainsAnswersFlow")
    val currentAffairsFlow: Flow<List<CurrentAffairsEntity>> = mainsAndCaDao.observeCurrentAffairs().resilient(tag = "currentAffairsFlow")

    val libraryFoldersFlow: Flow<List<LibraryFolderEntity>> = libraryDao.observeFolders().resilient(tag = "libraryFoldersFlow")
    val libraryFilesFlow: Flow<List<LibraryFileEntity>> = libraryDao.observeAllFiles().resilient(tag = "libraryFilesFlow")

    val studyTimeLogsFlow: Flow<List<StudyTimeLogEntity>> = analyticsDao.observeStudyTimeLogs().resilient(tag = "studyTimeLogsFlow")
    val capsulesFlow: Flow<List<CapsuleEntity>> = analyticsDao.observeCapsules().resilient(tag = "capsulesFlow")
    val dashboardTilesFlow: Flow<List<DashboardTileConfigEntity>> = analyticsDao.observeDashboardTiles().resilient(tag = "dashboardTilesFlow")
    val omrSheetsFlow: Flow<List<OmrSheetEntity>> = omrDao.observeOmrSheets().resilient(tag = "omrSheetsFlow")
    val importJobsFlow: Flow<List<ImportJobEntity>> = importJobDao.observeImportJobs().resilient(tag = "importJobsFlow")

    // 3D ટાસ્ક બોર્ડ (task board) — steps + 3D cards.
    val taskColumnsFlow: Flow<List<TaskColumnEntity>> = taskBoardDao.observeColumns().resilient(tag = "taskColumnsFlow")
    val taskCardsFlow: Flow<List<TaskCardEntity>> = taskBoardDao.observeCards().resilient(tag = "taskCardsFlow")

    private val seedMutex = Mutex()

    /**
     * The advertisement/source labels stamped on the five bundled papers. They used to be
     * stored in sourcePdfName (the editor's "સોર્સ / PDF" box); they belong in the paper
     * name instead — "STI Prelims • STI ADV 28/2024-25" — leaving the source box for the
     * user's own import file names. See [moveBundledSourceLabelsToPaper].
     */
    private val bundledSourceLabels = listOf(
        "GPSC 05-2026",
        "GPSC 240/2024-25",
        "STI ADV 28/2024-25",
        "STI ADV 27/2025-26",
        "DY.SO. ADV-08"
    )

    private suspend fun moveBundledSourceLabelsToPaper() {
        bundledSourceLabels.forEach { pyqDao.moveSourceLabelToPaper(it) }
    }

    /**
     * Moves bundled CSAT source labels ("UPSC CSAT 2024 | ... | Q. N") out of સોર્સ / PDF
     * (`sourcePdfName` and bundled `sourceBook`) and into the `પેપર` (`paper`) box for every
     * question under the CSAT subject or linked to any CSAT microtheme. Idempotent: once
     * cleared, subsequent startups match nothing, and user-entered custom PDF names are untouched.
     */
    suspend fun moveCsatSourceLabelsToPaper(): Int = db.withTransaction {
        moveCsatSourceLabelsToPaperInTx()
    }

    private suspend fun moveCsatSourceLabelsToPaperInTx(): Int {
        val withSource = pyqDao.getQuestionsWithSourceSync()
        if (withSource.isEmpty()) return 0
        val candidates = withSource.filter { q ->
            isCsatSourceLabel(q.sourcePdfName) || isCsatSourceLabel(q.sourceBook)
        }
        if (candidates.isEmpty()) return 0

        val csatSubjectIds = syllabusDao.getAllSubjectsSync()
            .filter { isCsatSubject(it) }
            .mapTo(hashSetOf()) { it.id }
        val csatMicroIds = syllabusDao.getAllMicrothemesSync()
            .filter { it.subjectId in csatSubjectIds }
            .mapTo(hashSetOf()) { it.id }
        val csatLinkedQIds = if (csatMicroIds.isEmpty()) {
            emptySet()
        } else {
            pyqDao.getAllQuestionMicrothemeLinksSync()
                .asSequence()
                .filter { it.microthemeId in csatMicroIds }
                .mapTo(hashSetOf()) { it.questionId }
        }

        var moved = 0
        candidates.forEach { q ->
            val inCsatScope = (q.subjectId != null && q.subjectId in csatSubjectIds) ||
                (q.id in csatLinkedQIds) ||
                q.sourcePdfName.contains("UPSC CSAT 11 YEARS", ignoreCase = true) ||
                q.sourceBook.contains("UPSC CSAT 11 YEARS", ignoreCase = true)
            if (!inCsatScope) return@forEach

            val src = q.sourcePdfName.trim()
            val book = q.sourceBook.trim()
            val labelToMove = when {
                isCsatSourceLabel(src) -> src
                isCsatSourceLabel(book) -> book
                else -> return@forEach
            }
            val updatedPaper = mergeSourceLabelIntoPaper(q.paper, labelToMove)
            val updatedSource = if (isCsatSourceLabel(src)) "" else q.sourcePdfName
            val updatedBook = if (isCsatSourceLabel(book)) "" else q.sourceBook
            if (updatedPaper != q.paper || updatedSource != q.sourcePdfName || updatedBook != q.sourceBook) {
                pyqDao.updateQuestion(
                    q.copy(
                        paper = updatedPaper,
                        sourcePdfName = updatedSource,
                        sourceBook = updatedBook
                    )
                )
                moved++
            }
        }
        return moved
    }

    /**
     * Rewrites every stored Prelims PYQ that does not yet carry one of the 13
     * "UPSC Prelims MCQ Types (2020–2025)" taxonomy codes with the type its text reads as
     * (assertion-reason, column match, 2/3/4/5+ statement, single-statement one-liner…).
     * Rows already typed in the current system are never touched, and the auto-detection
     * fallback guarantees a type for every Prelims question — none is left untyped.
     * Mains rows are not MCQs and keep their stored value. Runs once per
     * [QuestionTypeBackfill.VERSION]; a later bump re-runs it. Returns the rows changed.
     */
    suspend fun backfillQuestionTypesIfNeeded(): Int {
        if (preferencesRepository.preferencesFlow.first().questionTypeBackfillVersion >= QuestionTypeBackfill.VERSION) {
            return 0
        }
        var changed = 0
        db.withTransaction {
            pyqDao.getAllQuestionsSync().forEach { q ->
                if (q.stage == STAGE_MAINS) return@forEach
                val code = QuestionTypeBackfill.inferCode(
                    q.questionType, q.questionText, q.optionA, q.optionB, q.optionC, q.optionD
                ) ?: return@forEach
                pyqDao.updateQuestion(q.copy(questionType = code))
                changed++
            }
        }
        preferencesRepository.updateQuestionTypeBackfillVersion(QuestionTypeBackfill.VERSION)
        return changed
    }

    suspend fun ensureInitialSeedData() {
        seedMutex.withLock {
            // The 3D task board always needs its four default steps before anyone opens it.
            runCatching { ensureTaskBoardSeeded() }
            val prefs = preferencesRepository.preferencesFlow.first()
            // Once the one-time syllabus cleanup (applySyllabusResetIfNeeded) has run on this
            // install, the app's subjects and microthemes are gone for good: every catalog
            // seed/backfill below is skipped, so a restored backup that carries an older
            // tombstone list cannot resurrect the built-in 15 subjects / ~287 microthemes.
            val syllabusRetired = prefs.syllabusResetVersion >= SYLLABUS_RESET_VERSION
            var seededFreshFullCatalog = false
            if (!prefs.initialCatalogSeeded && !syllabusRetired) {
                db.withTransaction {
                    val alreadyHasCatalog = syllabusDao.getAllSubjectsSync().isNotEmpty() ||
                        syllabusDao.getAllMicrothemesSync().isNotEmpty()
                    if (!alreadyHasCatalog) {
                        if (syllabusDao.getAllExamsSync().isEmpty()) {
                            syllabusDao.insertExamsIgnore(MicrothemeSeedData.defaultExams)
                        }
                        syllabusDao.insertSubjectsIgnore(MicrothemeSeedData.subjects)
                        syllabusDao.insertMicrothemesIgnore(MicrothemeSeedData.microthemes)
                        if (libraryDao.getFolderCount() == 0) {
                            libraryDao.insertFoldersIgnore(MicrothemeSeedData.defaultLibraryFolders)
                        }
                        if (analyticsDao.getDashboardTileCount() == 0) {
                            analyticsDao.insertDashboardTilesIgnore(MicrothemeSeedData.defaultDashboardTiles)
                        }
                        seededFreshFullCatalog = true
                    }
                }
                preferencesRepository.updateInitialCatalogSeeded(true)
                if (seededFreshFullCatalog) {
                    preferencesRepository.updateCsatCatalogVersion(MicrothemeSeedData.CSAT_CATALOG_VERSION)
                }
            }
            // Correct the old, inaccurate prelims bank claim without overwriting a user's
            // custom tile title, visibility, order, or other built-in customizations.
            db.withTransaction {
                val allTiles = analyticsDao.getAllDashboardTilesSync()
                val legacyPyqTile = allTiles.firstOrNull {
                    it.tileKey == "pyq_bank" && !it.isCustom &&
                        it.subtitle == "2013–24 પ્રશ્નો • PDF ઇમ્પોર્ટ"
                }
                if (legacyPyqTile != null) {
                    val currentSubtitle = MicrothemeSeedData.defaultDashboardTiles
                        .first { it.tileKey == "pyq_bank" }.subtitle
                    analyticsDao.upsertDashboardTile(legacyPyqTile.copy(subtitle = currentSubtitle))
                }
                // Upgrade untouched built-in microthemes tile across catalog growth
                // (12 -> 14 -> 15 subjects including CSAT), never overwriting user edits.
                val legacyMicroTile = allTiles.firstOrNull {
                    it.tileKey == "microthemes" && !it.isCustom &&
                        (it.subtitle == "12 વિષયો • 2008–26" ||
                            (it.subtitle == "14 વિષયો • 2008–26" && it.title == "માઇક્રોથીમ્સ (225)") ||
                            (it.subtitle == "15 વિષયો • GS + CSAT" && it.title == "માઇક્રોથીમ્સ (277)"))
                }
                if (legacyMicroTile != null) {
                    val defaultMicroTile = MicrothemeSeedData.defaultDashboardTiles
                        .first { it.tileKey == "microthemes" }
                    analyticsDao.upsertDashboardTile(
                        legacyMicroTile.copy(title = defaultMicroTile.title, subtitle = defaultMicroTile.subtitle)
                    )
                }
            }
            val hasUnlocalizedLegacyRows = syllabusDao.getAllSubjectsSync().any { !it.isCustom && it.englishAlias.isBlank() } ||
                syllabusDao.getAllMicrothemesSync().any { !it.isCustom && it.englishAlias.isBlank() }
            if (hasUnlocalizedLegacyRows) {
                syncBuiltInGujaratiLabels()
            }
            // Idempotent backfill: place the bundled core subjects (incl. Reasoning id 13 and
            // Current Affairs id 14) on installs seeded before they existed, re-homing a
            // bundled entry when its seed id is already taken by a different subject.
            if (!syllabusRetired) ensureBundledSubjects()
            // One-time idempotent backfill for CSAT (Paper-II) subject + its 52 built-in
            // Gujarati microthemes. Reuses any existing CSAT subject (including a custom one),
            // never overwrites user data, and respects later edits/deletions.
            if (!seededFreshFullCatalog && !syllabusRetired) {
                ensureCsatCatalogIfNeeded()
            }
            // The bundled PYQ bank (upsc_pyq_seed.json) was removed from the APK: never
            // seed it again, and purge any bundled rows this device already received —
            // exactly once. User imports and manual adds carry other hashes (or a
            // force-save suffix) and are never matched by the purge.
            if (prefs.pyqSeedVersion < BundledSeedHashes.PURGE_VERSION) {
                purgeBundledSeedQuestions()
                preferencesRepository.updatePyqSeedVersion(BundledSeedHashes.PURGE_VERSION)
            }
            // Bundled papers carried their label in sourcePdfName; it belongs in the paper
            // name now ("STI Prelims • STI ADV 28/2024-25"). Idempotent and cheap: after
            // the first pass no row matches, so later startups change nothing — and
            // installs that already took the banks get fixed without any bank re-run.
            // Same for CSAT questions carrying "UPSC CSAT 202..." in સોર્સ / PDF: move the
            // label into the question's પેપર box and clear સોર્સ / PDF (and bundled sourceBook).
            // Both passes stay idempotent and run on every start, but they now ask a
            // single-column COUNT whether any row still needs the fix before doing the work:
            // previously every launch paid five unindexed UPDATE scans plus a full read of
            // every question carrying a સોર્સ / PDF value (i.e. most of an imported bank).
            db.withTransaction {
                if (bundledSourceLabels.isNotEmpty() &&
                    pyqDao.countQuestionsWithSourceLabels(bundledSourceLabels) > 0
                ) {
                    moveBundledSourceLabelsToPaper()
                }
                if (pyqDao.countQuestionsWithCsatSourceLabel() > 0) {
                    moveCsatSourceLabelsToPaperInTx()
                }
            }
            // Existing install upgrade path: if PYQs are already stored on this device,
            // move all compatible `તર્ક` questions into `CSAT` microthemes immediately on
            // startup. Fresh installs have 0 PYQs during ensureInitialSeedData() and run
            // ensureReasoningQuestionsMovedToCsat() in UpscApplication right after the
            // bundled PYQ banks load.
            // Cheap flag first: the old order read the entire question bank on every single
            // launch just to short-circuit on a boolean that already said "done".
            if (prefs.reasoningToCsatMoveVersion < REASONING_TO_CSAT_MOVE_VERSION &&
                getAllQuestionsSync().isNotEmpty()
            ) {
                if (!syllabusRetired) ensureCsatCatalogIfNeeded()
                db.withTransaction {
                    moveReasoningQuestionsToCsatInTx()
                }
                preferencesRepository.updateReasoningToCsatMoveVersion(REASONING_TO_CSAT_MOVE_VERSION)
            }
            // One-time copy of every Prelims subject/microtheme into Mains (ids + MAINS_SYLLABUS_ID_BASE).
            // Runs last so Prelims rows seeded above are copied too. Once only: a Mains row the
            // user deletes must not come back on the next launch.
            if (!syllabusRetired &&
                preferencesRepository.preferencesFlow.first().mainsSyllabusCopyVersion <
                MAINS_SYLLABUS_COPY_VERSION
            ) {
                db.withTransaction {
                    db.openHelper.writableDatabase.execSQL(MainsSyllabusCopySql.SUBJECTS)
                    db.openHelper.writableDatabase.execSQL(MainsSyllabusCopySql.MICROTHEMES)
                }
                preferencesRepository.updateMainsSyllabusCopyVersion(MAINS_SYLLABUS_COPY_VERSION)
            }
        }
    }

    /**
     * One-time removal of the bundled PYQ bank rows (see BundledSeedHashes): deletes
     * only questions whose contentHash matches a bundled row. Cascade foreign keys
     * clear the microtheme links, annotations and practice responses with them, and
     * user-added questions are never matched. Chunked because SQLite caps the number
     * of bound parameters in a single statement.
     */
    suspend fun purgeBundledSeedQuestions() {
        val hashes = BundledSeedHashes.ALL
        if (hashes.isEmpty()) return
        db.withTransaction {
            hashes.chunked(500).forEach { chunk ->
                pyqDao.deleteQuestionsByContentHashes(chunk)
            }
        }
    }

    /**
     * Adds the DY.SO. 2025 paper ([DysoPyqBank]) to the PYQ bank, creating the exam,
     * subjects and microthemes it needs. Runs once per install, so questions the user
     * later edits or deletes are not restored. A question the user already imported
     * from the same text file is re-filed in place instead of being duplicated.
     */
    suspend fun ensureDysoPyqBank() {
        seedMutex.withLock {
            if (preferencesRepository.preferencesFlow.first().dysoBankVersion >= DysoPyqBank.VERSION) return
            val bank = DysoPyqBank.parse(
                context.assets.open(DysoPyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
            )
            db.withTransaction { insertDysoBank(bank) }
            preferencesRepository.updateDysoBankVersion(DysoPyqBank.VERSION)
        }
    }

    private suspend fun insertDysoBank(bank: DysoPyqBank) = insertPyqBank(
        exam = bank.exam,
        examYear = bank.examYear,
        source = bank.source,
        examColorHex = "#F59E0B",
        newSubjectPaperTag = "GS-I • Prelims",
        newSubjectColorHex = "#B45309",
        subjects = bank.subjects.map { BankSubject(it.englishAlias, it.name) },
        microthemes = bank.microthemes.map { BankMicrotheme(it.subject, it.name, it.englishAlias) },
        questions = bank.questions.map {
            BankQuestion(
                question = it.question,
                optionA = it.optionA,
                optionB = it.optionB,
                optionC = it.optionC,
                optionD = it.optionD,
                answer = it.answer,
                explanation = it.explanation,
                needsReview = it.needsReview,
                page = it.page,
                subject = it.subject,
                microtheme = it.microtheme
            )
        }
    )

    /**
     * Adds the STI (State Tax Inspector, Class-3) 2024 paper, ADV 28/2024-25
     * ([StiPyqBank]) to the PYQ bank, creating the exam and any subject or microtheme
     * the catalog does not have yet. Runs once per install, so questions the user
     * later edits or deletes are not restored. A question the user already imported
     * from the same text file is re-filed in place instead of being duplicated.
     */
    suspend fun ensureStiPyqBank() {
        seedMutex.withLock {
            if (preferencesRepository.preferencesFlow.first().stiBankVersion >= StiPyqBank.VERSION) return
            val bank = StiPyqBank.parse(
                context.assets.open(StiPyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
            )
            db.withTransaction {
                repairSti2024Q129Misprint()
                insertStiBank(bank)
            }
            preferencesRepository.updateStiBankVersion(StiPyqBank.VERSION)
        }
    }

    /**
     * Corrects a misprint that shipped in v1.0.140: Q129's option (A) was transcribed from
     * the printed page as "વિયાવાકી જંગલ", but the page actually reads "મિયાવાકી જંગલ".
     * (Smritivan in Bhuj really does hold the world's largest Miyawaki forest, which is
     * exactly why the official key accepts both A and B for this question.)
     *
     * A question's identity here is derived from its text together with options A and B, so
     * correcting option A changes that identity: the ordinary bank insert would no longer
     * recognise the stored row and would add a second copy instead of fixing it. This
     * repairs the stored row in place first, recomputing its content hash, and leaves every
     * other field — including anything the user has edited — untouched.
     */
    /** Converts a bundled asset-relative image path to an `asset://` URI that Coil can load. */
    private fun String.toAssetPath(): String =
        if (startsWith("asset://") || startsWith("content://") || startsWith("file://")) this
        else "asset://pyq/microthemes/" + this.trimStart('/')

    private suspend fun repairSti2024Q129Misprint() {
        val stem = "‘સ્મૃતિવન’ વિશે શું સાચું છે?"
        val misprint = "તે વિશ્વ સૌથી મોટી વિયાવાકી જંગલ ધરાવે છે."
        val printed = "તે વિશ્વ સૌથી મોટી મિયાવાકી જંગલ ધરાવે છે."
        getAllQuestionsSync()
            .filter { it.questionText == stem && it.optionA == misprint }
            .forEach { stored ->
                try {
                    pyqDao.updateQuestion(
                        stored.copy(
                            optionA = printed,
                            contentHash = computeQuestionHash(stored.questionText, printed, stored.optionB)
                        )
                    )
                } catch (_: Exception) {
                    // New contentHash collides with an existing row.
                    // Apply the option fix without the hash change.
                    pyqDao.updateQuestion(
                        stored.copy(optionA = printed)
                    )
                }
            }
    }

    private suspend fun insertStiBank(bank: StiPyqBank) = insertPyqBank(
        exam = bank.exam,
        examYear = bank.examYear,
        source = bank.source,
        examColorHex = "#10B981",
        newSubjectPaperTag = "STI • Prelims",
        newSubjectColorHex = "#047857",
        subjects = bank.subjects.map { BankSubject(it.englishAlias, it.name) },
        microthemes = bank.microthemes.map { BankMicrotheme(it.subject, it.name, it.englishAlias) },
        questions = bank.questions.map {
            BankQuestion(
                question = it.question,
                optionA = it.optionA,
                optionB = it.optionB,
                optionC = it.optionC,
                optionD = it.optionD,
                answer = it.answer,
                explanation = it.explanation,
                needsReview = it.needsReview,
                page = it.page,
                subject = it.subject,
                microtheme = it.microtheme
            )
        }
    )

    /**
     * Adds the STI (State Tax Inspector, Class-3) 2026 paper, ADV 27/2025-26
     * ([Sti2026PyqBank]) to the PYQ bank. Runs once per install, so questions the user
     * later edits or deletes are not restored. Shares the STI exam row and the whole
     * subject/microtheme catalog with the 2024 paper instead of duplicating them.
     */
    suspend fun ensureSti2026PyqBank() {
        seedMutex.withLock {
            if (preferencesRepository.preferencesFlow.first().sti2026BankVersion >= Sti2026PyqBank.VERSION) return
            val bank = Sti2026PyqBank.parse(
                context.assets.open(Sti2026PyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
            )
            db.withTransaction { insertSti2026Bank(bank) }
            preferencesRepository.updateSti2026BankVersion(Sti2026PyqBank.VERSION)
        }
    }

    private suspend fun insertSti2026Bank(bank: Sti2026PyqBank) = insertPyqBank(
        exam = bank.exam,
        examYear = bank.examYear,
        source = bank.source,
        examColorHex = "#10B981",
        newSubjectPaperTag = "STI • Prelims",
        newSubjectColorHex = "#047857",
        subjects = bank.subjects.map { BankSubject(it.englishAlias, it.name) },
        microthemes = bank.microthemes.map { BankMicrotheme(it.subject, it.name, it.englishAlias) },
        questions = bank.questions.map {
            BankQuestion(
                question = it.question,
                optionA = it.optionA,
                optionB = it.optionB,
                optionC = it.optionC,
                optionD = it.optionD,
                answer = it.answer,
                explanation = it.explanation,
                needsReview = it.needsReview,
                page = it.page,
                subject = it.subject,
                microtheme = it.microtheme
            )
        }
    )

    /**
     * Adds the GPSC 2026 paper ([Gpsc2026PyqBank]) to the PYQ bank. Runs once per install,
     * so questions the user later edits or deletes are not restored. The 2025 GPSC paper is
     * a separate bank: both share the "GPSC" exam row but stay apart through examYear and
     * their own source name, so the two years are never mixed up.
     */
    suspend fun ensureGpsc2026PyqBank() {
        seedMutex.withLock {
            if (preferencesRepository.preferencesFlow.first().gpsc2026BankVersion >= Gpsc2026PyqBank.VERSION) return
            val bank = Gpsc2026PyqBank.parse(
                context.assets.open(Gpsc2026PyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
            )
            db.withTransaction { insertGpsc2026Bank(bank) }
            preferencesRepository.updateGpsc2026BankVersion(Gpsc2026PyqBank.VERSION)
        }
    }

    private suspend fun insertGpsc2026Bank(bank: Gpsc2026PyqBank) = insertPyqBank(
        exam = bank.exam,
        examYear = bank.examYear,
        source = bank.source,
        examColorHex = "#F59E0B",
        newSubjectPaperTag = "GPSC \u2022 Prelims",
        newSubjectColorHex = "#B45309",
        subjects = bank.subjects.map { BankSubject(it.englishAlias, it.name) },
        microthemes = bank.microthemes.map { BankMicrotheme(it.subject, it.name, it.englishAlias) },
        questions = bank.questions.map {
            BankQuestion(
                question = it.question,
                optionA = it.optionA,
                optionB = it.optionB,
                optionC = it.optionC,
                optionD = it.optionD,
                answer = it.answer,
                explanation = it.explanation,
                needsReview = it.needsReview,
                page = it.page,
                subject = it.subject,
                microtheme = it.microtheme
            )
        }
    )

    /**
     * Adds the GPSC 2025 paper ([Gpsc2025PyqBank], Advt 240/2024-25, Series M) to the PYQ
     * bank. Runs once per install, so questions the user later edits or deletes are not
     * restored. It shares the "GPSC" exam row with the 2026 paper but stays completely
     * apart from it through examYear and its own source name ("GPSC 240/2024-25" against
     * "GPSC 05-2026"), so neither year's question can ever be filed under the other.
     */
    suspend fun ensureGpsc2025PyqBank() {
        seedMutex.withLock {
            if (preferencesRepository.preferencesFlow.first().gpsc2025BankVersion >= Gpsc2025PyqBank.VERSION) return
            val bank = Gpsc2025PyqBank.parse(
                context.assets.open(Gpsc2025PyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
            )
            db.withTransaction { insertGpsc2025Bank(bank) }
            preferencesRepository.updateGpsc2025BankVersion(Gpsc2025PyqBank.VERSION)
        }
    }

    /**
     * Adds the UPSC Prelims subject-wise PYQ bank (2008-2026), 1,994 questions
     * across 12 subjects and 225 microthemes ([UpscSubjectsPyqBank]) to the PYQ
     * bank. Runs once per install/version so user edits and deletions are not
     * overwritten. Questions already stored are re-filed in place by (contentHash,
     * examYear) pair, so only new questions are added on a version bump.
     */
    suspend fun ensureUpscSubjectsPyqBank() {
        seedMutex.withLock {
            if (preferencesRepository.preferencesFlow.first().upscSubjectsBankVersion >= UpscSubjectsPyqBank.VERSION) return
            val bank = UpscSubjectsPyqBank.parse(
                context.assets.open(UpscSubjectsPyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
            )
            db.withTransaction { insertUpscSubjectsBank(bank) }
            preferencesRepository.updateUpscSubjectsBankVersion(UpscSubjectsPyqBank.VERSION)
        }
    }

    /**
     * Imports all 874 verbatim Hindi UPSC Prelims CSAT (2014–2024) solved questions
     * ([UpscCsatPyqBank]) under the active CSAT subject (`15L` or any user-re-homed CSAT
     * subject) and links them to the 52 CSAT microthemes (`1501..1552`) by Gujarati name or
     * English alias. Runs once per install/version so user edits, bookmarks, verification
     * states, or deletions are never overwritten or resurrected.
     */
    suspend fun ensureUpscCsatPyqBank(force: Boolean = false) {
        seedMutex.withLock {
            if (!force &&
                preferencesRepository.preferencesFlow.first().upscCsatBankVersion >= UpscCsatPyqBank.VERSION
            ) {
                return
            }
            val csatSubjectId = ensureCsatCatalogIfNeeded()
            val bank = UpscCsatPyqBank.parse(
                context.assets.open(UpscCsatPyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
            )
            if (bank.questions.isEmpty()) {
                preferencesRepository.updateUpscCsatBankVersion(UpscCsatPyqBank.VERSION)
                return
            }
            db.withTransaction {
                val exams = syllabusDao.getAllExamsSync()
                val upscExamId = exams.find {
                    it.name.equals(bank.exam, true) || it.shortCode.equals(bank.exam, true)
                }?.id ?: syllabusDao.upsertExam(
                    ExamEntity(
                        name = bank.exam.ifBlank { "UPSC" },
                        shortCode = bank.exam.ifBlank { "UPSC" },
                        colorHex = "#0EA5E9",
                        sortOrder = exams.size + 1,
                        isDefault = true
                    )
                )

                val allSubjects = syllabusDao.getAllSubjectsSync()
                val csatSubject = allSubjects.find { it.id == csatSubjectId }
                    ?: allSubjects.find { isCsatSubject(it) }
                val resolvedCsatSubjectId = csatSubject?.id ?: csatSubjectId

                val csatMicrothemes = syllabusDao.getAllMicrothemesSync()
                    .filter { it.subjectId == resolvedCsatSubjectId }
                val byNameLower = csatMicrothemes.associateBy { it.name.trim().lowercase() }
                val byAliasLower = mutableMapOf<String, Long>()
                csatMicrothemes.forEach { m ->
                    m.englishAlias.split(",").forEach { al ->
                        val k = al.trim().lowercase()
                        if (k.isNotBlank()) byAliasLower.putIfAbsent(k, m.id)
                    }
                }
                val seedIdByNameLower = MicrothemeSeedData.csatMicrothemes.associate {
                    it.name.trim().lowercase() to it.id
                }
                // Bank refs carry the bare Gujarati name (no "(English)" suffix), so index the
                // parenthetical-stripped base names of both DB rows and seed entries as well.
                fun bareCsatName(name: String): String =
                    name.trim().replace(Regex("\\s*\\([^()]*\\)$"), "").trim().lowercase()
                val byBaseNameLower = mutableMapOf<String, Long>()
                csatMicrothemes.forEach { m ->
                    val base = bareCsatName(m.name)
                    if (base.isNotBlank()) byBaseNameLower.putIfAbsent(base, m.id)
                }
                val seedIdByBaseNameLower = MicrothemeSeedData.csatMicrothemes
                    .associate { bareCsatName(it.name) to it.id }
                    .toMutableMap()
                // Bank JSON refs still use pre-v3 bare names (e.g. જુઓ for 1525 ઘડિયાળ).
                MicrothemeSeedData.csatLegacyBareNames.forEach { (legacySeedId, legacyNames) ->
                    legacyNames.forEach { legacy ->
                        seedIdByBaseNameLower.putIfAbsent(legacy.trim().lowercase(), legacySeedId)
                    }
                }

                fun resolveCsatMicrothemeId(ref: UpscCsatPyqBank.MicrothemeRef): Long? {
                    val n = ref.name.trim().lowercase()
                    val a = ref.englishAlias.trim().lowercase()
                    return byNameLower[n]?.id
                        ?: byBaseNameLower[n]
                        ?: (if (a.isNotBlank()) byAliasLower[a] else null)
                        ?: seedIdByNameLower[n]?.takeIf { sid -> csatMicrothemes.any { it.id == sid } }
                        ?: seedIdByBaseNameLower[n]?.takeIf { sid -> csatMicrothemes.any { it.id == sid } }
                }

                val hashes = bank.questions.map { computeQuestionHash(it.questionText, it.optionA, it.optionB) }
                val existingPairs = HashMap<Pair<String, Int>, Long>()
                hashes.distinct().chunked(100).forEach { chunk ->
                    pyqDao.getQuestionIdHashYears(chunk).forEach { row ->
                        existingPairs[row.contentHash to row.examYear] = row.id
                    }
                }

                val baseTimestamp = System.currentTimeMillis()
                val entitiesToInsert = ArrayList<PyqQuestionEntity>(bank.questions.size)
                val entityMeta = ArrayList<Pair<UpscCsatPyqBank.Question, String>>(bank.questions.size)

                bank.questions.forEachIndexed { idx, q ->
                    val hash = hashes[idx]
                    // A forced pass (applyCsatOnlyMicrothemePlanIfNeeded) only re-files the rows
                    // that are already stored: it never inserts a question, so a question the
                    // user deleted is never resurrected.
                    if (force) return@forEachIndexed
                    // Skip questions whose (hash, year) pair already exists in DB.
                    if ((hash to q.year) in existingPairs) return@forEachIndexed
                    val basePaper = q.paper.ifBlank { bank.paper.ifBlank { "Prelims CSAT" } }
                    val rawSource = q.sourcePdfName.trim().ifBlank { q.sourceBook.trim() }
                    val resolvedPaper = if (rawSource.isNotBlank()) {
                        mergeSourceLabelIntoPaper(basePaper, rawSource)
                    } else {
                        basePaper.trim()
                    }
                    val resolvedSource = ""
                    entitiesToInsert.add(
                        PyqQuestionEntity(
                            questionText = q.questionText,
                            optionA = q.optionA,
                            optionB = q.optionB,
                            optionC = q.optionC,
                            optionD = q.optionD,
                            correctOption = q.correctOption,
                            explanation = q.explanation,
                            examYear = q.year,
                            subjectId = resolvedCsatSubjectId,
                            sourcePdfName = resolvedSource,
                            sourcePageNumber = q.page,
                            verificationStatus = q.verificationStatus.ifBlank { "NOT_VERIFIED" },
                            isBookmarked = false,
                            needsReview = q.needsReview,
                            personalNotes = "",
                            contentHash = hash,
                            createdAt = baseTimestamp + idx,
                            examName = bank.exam.ifBlank { "UPSC" },
                            paper = resolvedPaper,
                            topicName = q.topicName,
                            questionType = OfflinePyqParsers.detectQuestionType(
                                stem = q.questionText,
                                statements = OfflinePyqParsers.extractStatementsFromStem(q.questionText),
                                options = mapOf(
                                    "A" to q.optionA, "B" to q.optionB,
                                    "C" to q.optionC, "D" to q.optionD
                                ),
                                detectedLanguage = ""
                            ).code,
                            originalLanguage = q.originalLanguage.ifBlank { "HI" },
                            originalText = q.questionText,
                            // Store the source only when the question writes one (NCERT/BOOK/
                            // other); the seed's import label is never used as a source.
                            sourceBook = QuestionSourceExtractor.extractSource(q.questionText, q.explanation),
                            examCategory = bank.exam.ifBlank { "UPSC" },
                            imagePathsJson = "[]",
                            richMediaJson = q.richMediaJson.ifBlank { "{}" },
                            examId = upscExamId
                        )
                    )
                    entityMeta.add(q to hash)
                }

                val linksToInsert = ArrayList<QuestionMicrothemeCrossRef>(bank.questions.size * 2)
                val linkSeen = HashSet<Pair<Long, Long>>()
                val newlyInsertedIds = HashSet<Long>(entitiesToInsert.size)

                if (entitiesToInsert.isNotEmpty()) {
                    entitiesToInsert.indices.chunked(100).forEach { indices ->
                        val batchEntities = indices.map { entitiesToInsert[it] }
                        val insertedIds = pyqDao.insertQuestionsIgnore(batchEntities)
                        indices.forEachIndexed { pos, origIdx ->
                            val insertedId = insertedIds[pos]
                            val (q, hash) = entityMeta[origIdx]
                            val qId = if (insertedId > 0L) {
                                existingPairs[hash to q.year] = insertedId
                                newlyInsertedIds.add(insertedId)
                                insertedId
                            } else {
                                existingPairs[hash to q.year]
                            } ?: return@forEachIndexed
                            val refs = if (q.microthemes.isNotEmpty()) {
                                q.microthemes
                            } else {
                                listOf(UpscCsatPyqBank.MicrothemeRef(q.topicName))
                            }
                            refs.forEach { ref ->
                                val mId = resolveCsatMicrothemeId(ref) ?: return@forEach
                                if (linkSeen.add(qId to mId)) {
                                    linksToInsert.add(QuestionMicrothemeCrossRef(questionId = qId, microthemeId = mId))
                                }
                            }
                        }
                    }
                }

                // Also attach any missing microtheme links for pre-existing rows (non-destructive)
                if (existingPairs.isNotEmpty() && existingPairs.size > newlyInsertedIds.size) {
                    val existingLinks = pyqDao.getAllQuestionMicrothemeLinksSync()
                        .map { it.questionId to it.microthemeId }
                    existingLinks.forEach { linkSeen.add(it) }
                    bank.questions.forEachIndexed { idx, q ->
                        val hash = hashes[idx]
                        val qId = existingPairs[hash to q.year] ?: return@forEachIndexed
                        if (qId in newlyInsertedIds) return@forEachIndexed
                        // Repair: older versions stored the CSAT import label in sourceBook.
                        // A source is valid only when written in the question text, so clear
                        // the label (user-edited sources that don't match the label are kept).
                        val oldRow = pyqDao.getQuestionById(qId)
                        if (oldRow != null) {
                            val extractedSource =
                                QuestionSourceExtractor.extractSource(q.questionText, q.explanation)
                            var repaired = oldRow
                            if (repaired.sourceBook.isNotBlank() &&
                                repaired.sourceBook.startsWith("UPSC CSAT") &&
                                repaired.sourceBook != extractedSource
                            ) {
                                repaired = repaired.copy(sourceBook = extractedSource)
                            }
                            // The one-time syllabus cleanup cleared the subject and the written
                            // topic of the questions it kept; this bank knows both, so put them
                            // back. A subject the user filed by hand is never overwritten.
                            if (repaired.subjectId == null) {
                                repaired = repaired.copy(subjectId = resolvedCsatSubjectId)
                            }
                            if (repaired.topicName.isBlank() && q.topicName.isNotBlank()) {
                                repaired = repaired.copy(topicName = q.topicName)
                            }
                            if (repaired != oldRow) pyqDao.updateQuestion(repaired)
                        }
                        val refs = if (q.microthemes.isNotEmpty()) {
                            q.microthemes
                        } else {
                            listOf(UpscCsatPyqBank.MicrothemeRef(q.topicName))
                        }
                        refs.forEach { ref ->
                            val mId = resolveCsatMicrothemeId(ref) ?: return@forEach
                            if (linkSeen.add(qId to mId)) {
                                linksToInsert.add(QuestionMicrothemeCrossRef(questionId = qId, microthemeId = mId))
                            }
                        }
                    }
                }

                linksToInsert.chunked(200).forEach { chunk ->
                    pyqDao.insertQuestionMicrothemeLinks(chunk)
                }
                moveCsatSourceLabelsToPaperInTx()
            }
            preferencesRepository.updateUpscCsatBankVersion(UpscCsatPyqBank.VERSION)
        }
    }


    /**
     * Imports the bundled CivilsDaily "Microthemes PYQs Analysis" books
     * ([CivilsDailyMicrothemeBank]): every Prelims MCQ and Mains question of the 11 PDFs,
     * filed under the microtheme the PDF names, inside that microtheme's topic
     * (વિષય → ટોપિક → માઇક્રોથીમ → પ્રશ્નો). Runs once per book (preferences-gated) so user
     * edits and deletions are never overwritten; a question already in the bank (same
     * content hash) is re-filed with a microtheme link instead of being duplicated.
     *
     * Must run after the syllabus cleanup and the topic catalogue seed (it files into the
     * seeded subjects/topics/microthemes), hence its place near the end of startup.
     */
    suspend fun ensureCivilsDailyMicrothemeBank() {
        seedMutex.withLock {
            // One-time correction for installs that imported the bundled JSON
            // as shipped: the CSR-rules Prelims question is from the 2024
            // paper (Q50, year printed in its stem) but was filed under 2025.
            // Idempotent: matches nothing once the year is corrected.
            pyqDao.retagExamYearByTextPrefix(
                "भारत में निगमित सामाजिक उत्तरदायित्व (CSR) नियमों के संदर्भ में",
                2025, 2024
            )
            // One-time text repairs for installs that imported the bundled
            // Science & Technology / Essay JSONs as originally shipped: their
            // question text was re-extracted word-for-word from the source
            // PDFs (the first extraction misaligned the en/hi/gu columns).
            // Matched by old content hash and applied in place, so ids,
            // microtheme links and user progress are preserved. Idempotent.
            repairBundledQuestionTexts()
            val prefs = preferencesRepository.preferencesFlow.first()
            // Version bump: when the (hash, examYear) dedup key changes, existing
            // installs must re-import so questions asked in different years are
            // stored as separate rows. Clear the book keys to force re-import.
            val needsReimport = prefs.civilsDailyBankVersion != CIVILSDAILY_BANK_VERSION
            if (needsReimport) {
                preferencesRepository.updateCivilsDailyImportedBookKeys(emptyList())
                preferencesRepository.setCivilsDailyBankVersion(CIVILSDAILY_BANK_VERSION)
            }
            val imported = if (needsReimport) mutableSetOf<String>()
            else prefs.civilsDailyImportedBookKeys().toMutableSet()
            val pending = CivilsDailyMicrothemeBank.BOOKS.filter { it.key !in imported }
            if (pending.isEmpty()) return
            for (spec in pending) {
                val bank = CivilsDailyMicrothemeBank.parse(
                    context.assets.open(spec.assetPath).bufferedReader().use { it.readText() }
                )
                importCivilsDailyBook(bank)
                imported += spec.key
                preferencesRepository.updateCivilsDailyImportedBookKeys(imported)
            }
        }
    }

    /** Applies [BundledTextRepairs] by old content hash; no-op once applied. */
    private suspend fun repairBundledQuestionTexts() {
        // One-time cleanup from the full PDF re-audit: essay questions that
        // never existed in the source PDF are deleted, and questions re-filed
        // to a corrected microtheme lose their stale link (the book re-import
        // below queues the correct one). Matched by content hash, so copies
        // the user edited are untouched. Idempotent.
        val deletionHashes = BundledQuestionDeletions.HASHES
        if (deletionHashes.isNotEmpty()) {
            deletionHashes.chunked(100).forEach { chunk ->
                pyqDao.deleteQuestionsByContentHashes(chunk)
            }
        }
        val relinks = BundledQuestionRelinks.ALL
        if (relinks.isNotEmpty()) {
            val microsByName = syllabusDao.getAllMicrothemesAnyStageSync()
                .groupBy { it.name.trim().lowercase() }
            val relinkIds = relinks.map { it.contentHash }.distinct().chunked(100)
                .flatMap { chunk -> pyqDao.getQuestionIdsByContentHashes(chunk) }
                .associate { it.contentHash to it.id }
            relinks.forEach { relink ->
                val qId = relinkIds[relink.contentHash] ?: return@forEach
                microsByName[relink.oldMicrothemeGu.trim().lowercase()].orEmpty().forEach { micro ->
                    pyqDao.deleteQuestionMicrothemeLink(qId, micro.id)
                }
            }
        }
        val repairs = BundledTextRepairs.ALL
        if (repairs.isEmpty()) return
        val byOldHash: Map<String, BundledTextRepair> = repairs.associateBy { it.oldHash }
        // Chunked: SQLite caps bound parameters (999 on this device), and the repair list is longer.
        val matches = repairs.map { it.oldHash }.distinct().chunked(100)
            .flatMap { chunk -> pyqDao.getQuestionIdsByContentHashes(chunk) }
            .mapNotNull { row -> byOldHash[row.contentHash]?.let { row.id to it } }
        if (matches.isEmpty()) return
        db.withTransaction {
            matches.forEach { (id, repair) ->
                val old = pyqDao.getQuestionById(id) ?: return@forEach
                try {
                    pyqDao.updateQuestion(
                        old.copy(
                            questionText = repair.questionText,
                            originalText = repair.originalText,
                            optionA = repair.optionA,
                            optionB = repair.optionB,
                            optionC = repair.optionC,
                            optionD = repair.optionD,
                            correctOption = repair.correctOption,
                            explanation = repair.explanation,
                            statementsJson = repair.statementsJson,
                            contentHash = repair.newHash
                        )
                    )
                } catch (_: Exception) {
                    // New contentHash collides with an existing row's hash.
                    // Skip the hash change but still apply the text repair so the
                    // question content is corrected; the hash stays as-is to
                    // avoid violating the UNIQUE constraint on pyq_questions.
                    pyqDao.updateQuestion(
                        old.copy(
                            questionText = repair.questionText,
                            originalText = repair.originalText,
                            optionA = repair.optionA,
                            optionB = repair.optionB,
                            optionC = repair.optionC,
                            optionD = repair.optionD,
                            correctOption = repair.correctOption,
                            explanation = repair.explanation,
                            statementsJson = repair.statementsJson
                        )
                    )
                }
            }
        }
    }

    private suspend fun importCivilsDailyBook(bank: CivilsDailyMicrothemeBank) {
        if (bank.questions.isEmpty()) return
        db.withTransaction {
            val subjectRef = bank.subjects.firstOrNull()
            val subjectsAny = syllabusDao.getAllSubjectsAnyStageSync()
            fun subjectMatchesAlias(subject: SubjectEntity, alias: String): Boolean {
                val wanted = alias.trim().lowercase()
                if (wanted.isBlank()) return false
                if (subject.englishAlias.split(",").any { it.trim().lowercase() == wanted }) return true
                if (subject.englishAlias.trim().lowercase() == wanted) return true
                return subject.gujaratiName.trim().lowercase() == wanted ||
                    subject.name.trim().lowercase() == wanted
            }
            val prelimsSubject = subjectsAny.filterNot { isMainsSyllabusId(it.id) }.firstOrNull { s ->
                (subjectRef != null && subjectMatchesAlias(s, subjectRef.englishAlias)) ||
                    (subjectRef != null && subjectRef.name.isNotBlank() &&
                        (s.gujaratiName.trim().equals(subjectRef.name.trim(), true) ||
                            s.name.trim().equals(subjectRef.name.trim(), true)))
            } ?: return@withTransaction
            val mainsSubject = subjectsAny.firstOrNull { it.id == prelimsSubject.id + MAINS_SYLLABUS_ID_BASE }

            // Exams (find or create, same convention as the CSAT bank).
            val examIds = HashMap<String, Long>()
            syllabusDao.getAllExamsSync().forEach { examIds[it.name.lowercase()] = it.id; examIds[it.shortCode.lowercase()] = it.id }
            suspend fun examIdFor(name: String): Long {
                val label = name.trim().ifBlank { "UPSC" }
                val key = label.lowercase()
                examIds[key]?.let { return it }
                val exams = syllabusDao.getAllExamsSync()
                val id = syllabusDao.upsertExam(
                    ExamEntity(
                        name = label,
                        shortCode = label,
                        colorHex = if (label.contains("GPSC", true)) "#F59E0B" else "#0EA5E9",
                        sortOrder = exams.size + 1
                    )
                )
                examIds[key] = id
                return id
            }

            fun normTopic(s: String): String = s.trim().replace(Regex("\\s+"), " ").lowercase()
            fun loose(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }

            val topicsAny = syllabusDao.getAllTopicsAnyStageSync().toMutableList()
            fun topicOf(subjectId: Long, topicName: String): TopicEntity? {
                val wanted = normTopic(topicName)
                if (wanted.isBlank()) return null
                return topicsAny.firstOrNull { it.subjectId == subjectId && normTopic(it.name) == wanted }
            }

            val microsAny = syllabusDao.getAllMicrothemesAnyStageSync().toMutableList()
            val usedMicroIds = microsAny.map { it.id }.toMutableSet()
            var nextMicroId = maxOf(
                30001L,
                (microsAny.filterNot { isMainsSyllabusId(it.id) }.maxOfOrNull { it.id } ?: 30000L) + 1L
            )
            fun allocatePrelimsMicroId(): Long {
                var id = nextMicroId
                while (id in usedMicroIds || (id + MAINS_SYLLABUS_ID_BASE) in usedMicroIds) id++
                usedMicroIds.add(id)
                nextMicroId = id + 1
                return id
            }
            fun allocateTwinMicroId(prelimsId: Long): Long {
                var id = prelimsId + MAINS_SYLLABUS_ID_BASE
                while (id in usedMicroIds) id++
                usedMicroIds.add(id)
                return id
            }
            fun nextSrNo(subjectId: Long): Int =
                (microsAny.filter { it.subjectId == subjectId }.maxOfOrNull { it.srNo } ?: 0) + 1

            val microRefByName = bank.microthemes.associateBy { it.name.trim().lowercase() }
            val microCache = HashMap<String, MicrothemeEntity>()

            suspend fun resolveMicrotheme(
                stageSubjectId: Long,
                guName: String,
                enAlias: String,
                topicName: String
            ): MicrothemeEntity? {
                val cacheKey = stageSubjectId.toString() + "|" + guName.trim().lowercase()
                microCache[cacheKey]?.let { return it }
                val siblings = microsAny.filter { it.subjectId == stageSubjectId }
                val wantedGu = guName.trim()
                val wantedLoose = listOf(loose(guName), loose(enAlias)).filter { it.length >= 3 }
                var found = siblings.firstOrNull { it.name.trim().equals(wantedGu, true) }
                if (found == null && enAlias.isNotBlank()) {
                    found = siblings.firstOrNull { s ->
                        s.englishAlias.split(",").any { it.trim().equals(enAlias.trim(), true) }
                    }
                }
                if (found == null) {
                    found = siblings.firstOrNull { s ->
                        val names = listOf(loose(s.name)) + s.englishAlias.split(",").map { loose(it) }
                        names.any { it.isNotBlank() && it in wantedLoose }
                    }
                }
                if (found == null) {
                    val hits = siblings.filter { s ->
                        val names = listOf(loose(s.name)) + s.englishAlias.split(",").map { loose(it) }
                        names.any { n ->
                            n.length >= 6 && wantedLoose.any { w -> w.length >= 6 && (n.contains(w) || w.contains(n)) }
                        }
                    }
                    if (hits.size == 1) found = hits.first()
                }
                if (found != null) {
                    // File it under its topic when the catalogue left it directly under the subject.
                    if (found.topicId == null) {
                        val topic = topicOf(stageSubjectId, topicName)
                        if (topic != null) {
                            val filed = found.copy(topicId = topic.id)
                            syllabusDao.updateMicrotheme(filed)
                            val idx = microsAny.indexOf(found)
                            if (idx >= 0) microsAny[idx] = filed
                            found = filed
                        }
                    }
                    microCache[cacheKey] = found
                    return found
                }
                // Not in the catalogue: create the Prelims row and its Mains twin under the topic.
                val prelimsTopic = topicOf(prelimsSubject.id, topicName)
                val mainsTopic = mainsSubject?.let { topicOf(it.id, topicName) }
                val prelimsId = allocatePrelimsMicroId()
                val row = MicrothemeEntity(
                    id = prelimsId,
                    subjectId = prelimsSubject.id,
                    srNo = nextSrNo(prelimsSubject.id),
                    name = wantedGu,
                    historicalQuestionCount = 0,
                    isCustom = true,
                    englishAlias = enAlias.trim(),
                    topicId = prelimsTopic?.id
                )
                val rows = mutableListOf(row)
                if (mainsSubject != null) {
                    rows.add(
                        row.copy(
                            id = allocateTwinMicroId(prelimsId),
                            subjectId = mainsSubject.id,
                            srNo = nextSrNo(mainsSubject.id),
                            topicId = mainsTopic?.id
                        )
                    )
                }
                syllabusDao.insertMicrothemesIgnore(rows)
                microsAny.addAll(rows)
                val wanted = if (isMainsSyllabusId(stageSubjectId)) rows.last() else row
                microCache[cacheKey] = wanted
                microCache[prelimsSubject.id.toString() + "|" + guName.trim().lowercase()] = row
                if (mainsSubject != null) {
                    microCache[mainsSubject.id.toString() + "|" + guName.trim().lowercase()] = rows.last()
                }
                return wanted
            }

            val baseTimestamp = System.currentTimeMillis()
            val entitiesToInsert = ArrayList<PyqQuestionEntity>(bank.questions.size)
            val entityMeta = ArrayList<Pair<String, Long>>() // hash -> microthemeId
            val hashes = ArrayList<String>(bank.questions.size)

            bank.questions.forEachIndexed { idx, q ->
                val isMains = q.stage.equals("MAINS", true)
                val stageSubject = if (isMains) mainsSubject else prelimsSubject
                val topicName = microRefByName[q.microtheme.trim().lowercase()]?.topic ?: ""
                val micro = if (stageSubject != null && q.microtheme.isNotBlank()) {
                    resolveMicrotheme(stageSubject.id, q.microtheme, q.microthemeEn, topicName)
                } else null
                val stageTopic = micro?.topicId?.let { tid ->
                    topicsAny.firstOrNull { it.id == tid }
                }

                val questionText: String
                val originalText: String
                val originalLanguage: String
                if (isMains) {
                    questionText = listOf(q.gu, q.hi).filter { it.isNotBlank() }
                        .joinToString("\n\n").ifBlank { q.en }
                    originalText = q.en
                    originalLanguage = "MIXED"
                } else {
                    // Full Hindi text (stem + numbered statements inline), NOT the stem alone:
                    // thousands of PYQs share the generic stem "निम्नलिखित कथनों पर विचार
                    // कीजिए…" with generic options, so stem-only text would collide in the
                    // content hash. The full text keeps each question's hash distinct. The
                    // split statements still go to statementsJson for statement-based display.
                    questionText = q.hi.ifBlank { q.stemHi }
                    originalText = q.hi
                    originalLanguage = "HI"
                }
                val hash = computeQuestionHash(questionText, q.optionA, q.optionB)
                hashes.add(hash)
                val microId = micro?.id

                val questionType = when {
                    // Mains rows are not Prelims MCQs — keep the non-type marker.
                    isMains -> "MAINS"
                    // The 13-type "UPSC Prelims MCQ Types" taxonomy, auto-detected from
                    // the question's structure (map/diagram questions fall into the
                    // single-statement type, like every other one-liner).
                    else -> OfflinePyqParsers.detectQuestionType(
                        stem = questionText,
                        statements = q.statements,
                        options = mapOf(
                            "A" to q.optionA, "B" to q.optionB,
                            "C" to q.optionC, "D" to q.optionD
                        ),
                        detectedLanguage = ""
                    ).code
                }
                val assetQuestionImages = q.questionImages.map { it.toAssetPath() }
                val assetExplanationImages = q.explanationImages.map { it.toAssetPath() }
                val richMediaJson = PyqRichMediaCodec.encode(
                    PyqRichMediaConfig(
                        questionMedia = MediaSlot(imagePath = assetQuestionImages.joinToString("|")),
                        explanationMedia = MediaSlot(imagePath = assetExplanationImages.joinToString("|"))
                    )
                )
                val notesText = buildString {
                    if (q.notes.startsWith("Marks:")) {
                        val marks = q.notes.removePrefix("Marks:").trim()
                        if (marks.isNotBlank()) append(marks).append(" અંક")
                    }
                    if (q.notes.startsWith("Tag:")) {
                        val tagText = q.notes.removePrefix("Tag:").trim()
                        if (tagText.isNotBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(tagText)
                        }
                    }
                    if (q.page > 0) {
                        if (isNotEmpty()) append(" • ")
                        append("PDF પૃષ્ઠ ").append(q.page)
                    }
                }
                entitiesToInsert.add(
                    PyqQuestionEntity(
                        questionText = questionText,
                        optionA = q.optionA,
                        optionB = q.optionB,
                        optionC = q.optionC,
                        optionD = q.optionD,
                        correctOption = q.answer,
                        explanation = q.explanation,
                        examYear = q.examYear,
                        subjectId = stageSubject?.id,
                        sourcePdfName = q.sourcePdf,
                        sourcePageNumber = q.page,
                        verificationStatus = "VERIFIED",
                        needsReview = false,
                        contentHash = hash,
                        createdAt = baseTimestamp + idx,
                        examName = q.exam.ifBlank { "UPSC" },
                        paper = q.paper.ifBlank { if (isMains) "Mains" else "Prelims" },
                        topicName = stageTopic?.name ?: topicName,
                        questionType = questionType,
                        originalLanguage = originalLanguage,
                        originalText = originalText,
                        examCategory = q.exam.ifBlank { "UPSC" },
                        statementsJson = if (q.statements.isEmpty()) "[]" else Json.encodeToString(q.statements),
                        additionalNotes = notesText,
                        examId = examIdFor(q.exam.ifBlank { "UPSC" }),
                        imagePathsJson = Json.encodeToString(assetQuestionImages + assetExplanationImages),
                        richMediaJson = richMediaJson,
                        stage = if (isMains) "MAINS" else "PRELIMS"
                    )
                )
                entityMeta.add(hash to (microId ?: -1L))
            }

            // Rows already in the bank (same hash + year): used for repair, not for skipping.
            // With the UNIQUE constraint on contentHash removed, the same question asked in
            // different years is stored as separate rows. On a re-run (version bump), a question
            // whose (hash, year) pair already exists is skipped; a question with the same hash
            // but a different year is inserted as a new row.
            val existingPairs = HashMap<Pair<String, Int>, Long>()
            hashes.distinct().chunked(100).forEach { chunk ->
                pyqDao.getQuestionIdHashYears(chunk).forEach { row ->
                    existingPairs[row.contentHash to row.examYear] = row.id
                }
            }
            val linksToInsert = ArrayList<QuestionMicrothemeCrossRef>()
            val linkSeen = HashSet<Pair<Long, Long>>()

            // Filter entities: skip questions whose (hash, year) already exists.
            val entitiesToInsertFiltered = ArrayList<PyqQuestionEntity>()
            val filteredMeta = ArrayList<Pair<String, Long>>()
            entitiesToInsert.forEachIndexed { idx, e ->
                val (hash, microId) = entityMeta[idx]
                if ((hash to e.examYear) !in existingPairs) {
                    entitiesToInsertFiltered.add(e)
                    filteredMeta.add(hash to microId)
                }
            }

            if (entitiesToInsertFiltered.isNotEmpty()) {
                entitiesToInsertFiltered.indices.chunked(100).forEach { indices ->
                    val batchEntities = indices.map { entitiesToInsertFiltered[it] }
                    val insertedIds = pyqDao.insertQuestionsIgnore(batchEntities)
                    indices.forEachIndexed { pos, origIdx ->
                        val (hash, microId) = filteredMeta[origIdx]
                        val insertedId = insertedIds.getOrNull(pos) ?: 0L
                        if (insertedId > 0L && microId > 0L) {
                            if (linkSeen.add(insertedId to microId)) {
                                linksToInsert.add(QuestionMicrothemeCrossRef(questionId = insertedId, microthemeId = microId))
                            }
                        }
                    }
                }
            }

            // Light, non-destructive repair of pre-existing rows we re-file.
            val plannedByHash = entitiesToInsert.associateBy { it.contentHash }
            existingPairs.forEach { (pair, qId) ->
                val (hash, _) = pair
                val entity = plannedByHash[hash] ?: return@forEach
                val old = pyqDao.getQuestionById(qId) ?: return@forEach
                var repaired = old
                if (repaired.subjectId == null && entity.subjectId != null) {
                    repaired = repaired.copy(subjectId = entity.subjectId)
                }
                if (repaired.topicName.isBlank() && entity.topicName.isNotBlank()) {
                    repaired = repaired.copy(topicName = entity.topicName)
                }
                if (repaired != old) pyqDao.updateQuestion(repaired)
            }

            linksToInsert.chunked(200).forEach { chunk ->
                pyqDao.insertQuestionMicrothemeLinks(chunk)
            }
        }
    }

    private suspend fun insertGpsc2025Bank(bank: Gpsc2025PyqBank) = insertPyqBank(
        exam = bank.exam,
        examYear = bank.examYear,
        source = bank.source,
        examColorHex = "#F59E0B",
        newSubjectPaperTag = "GPSC \u2022 Prelims",
        newSubjectColorHex = "#B45309",
        subjects = bank.subjects.map { BankSubject(it.englishAlias, it.name) },
        microthemes = bank.microthemes.map { BankMicrotheme(it.subject, it.name, it.englishAlias) },
        questions = bank.questions.map {
            BankQuestion(
                question = it.question,
                optionA = it.optionA,
                optionB = it.optionB,
                optionC = it.optionC,
                optionD = it.optionD,
                answer = it.answer,
                explanation = it.explanation,
                needsReview = it.needsReview,
                page = it.page,
                subject = it.subject,
                microtheme = it.microtheme
            )
        }
    )

    private data class BankSubject(val englishAlias: String, val name: String)
    private data class BankMicrotheme(val subject: String, val name: String, val englishAlias: String)

    private data class BankQuestion(
        val question: String,
        val optionA: String,
        val optionB: String,
        val optionC: String,
        val optionD: String,
        val answer: String,
        val explanation: String,
        val needsReview: Boolean,
        val page: Int,
        val subject: String,
        val microtheme: String
    )

    /**
     * Inserts the UPSC subject-wise 2008-2026 bank. Unlike [insertPyqBank], each
     * question carries its own year, so the (contentHash, examYear) dedup key is
     * per-question. Questions whose (hash, year) pair already exists are skipped
     * (version-bump re-run protection); same question in a different year is a
     * separate row.
     */
    private suspend fun insertUpscSubjectsBank(bank: UpscSubjectsPyqBank) {
        if (bank.source.isNotBlank()) pyqDao.moveSourceLabelToPaper(bank.source)
        val exams = syllabusDao.getAllExamsSync()
        val examId = exams.find { it.name.equals(bank.exam, true) || it.shortCode.equals(bank.exam, true) }?.id
            ?: syllabusDao.upsertExam(
                ExamEntity(name = bank.exam, shortCode = bank.exam, colorHex = "#1E40AF", sortOrder = exams.size + 1)
            )

        val allSubjects = syllabusDao.getAllSubjectsSync().toMutableList()
        val subjectIds = bank.subjects.associate { wanted ->
            val found = allSubjects.find {
                it.englishAlias.isNotBlank() && it.englishAlias.equals(wanted.englishAlias, true)
            } ?: allSubjects.find { it.name == wanted.name || it.gujaratiName == wanted.name }
            val subject = found ?: SubjectEntity(
                id = (allSubjects.maxOfOrNull { it.id } ?: 0L).coerceAtLeast(MicrothemeSeedData.CSAT_SUBJECT_ID) + 1,
                name = wanted.name,
                gujaratiName = wanted.name,
                paperTag = "GS \u2022 Prelims",
                colorHex = "#1E40AF",
                sortOrder = (allSubjects.maxOfOrNull { it.sortOrder } ?: 0) + 1,
                isCustom = true,
                englishAlias = wanted.englishAlias
            ).also {
                syllabusDao.upsertSubject(it)
                allSubjects.add(it)
            }
            wanted.englishAlias to subject.id
        }

        val allMicrothemes = syllabusDao.getAllMicrothemesSync().toMutableList()
        var nextMicrothemeId = (allMicrothemes.maxOfOrNull { it.id } ?: 0L) + 1
        val microthemeIds = bank.microthemes.associate { wanted ->
            val subjectId = subjectIds.getValue(wanted.subject)
            val siblings = allMicrothemes.filter { it.subjectId == subjectId }
            val found = siblings.find {
                it.name == wanted.name || it.englishAlias.equals(wanted.englishAlias, true)
            }
            val microtheme = found ?: MicrothemeEntity(
                id = nextMicrothemeId++,
                subjectId = subjectId,
                srNo = (siblings.maxOfOrNull { it.srNo } ?: 0) + 1,
                name = wanted.name,
                historicalQuestionCount = 0,
                isCustom = true,
                englishAlias = wanted.englishAlias
            ).also {
                syllabusDao.upsertMicrotheme(it)
                allMicrothemes.add(it)
            }
            (wanted.subject to wanted.name) to microtheme.id
        }

        // Look up which (contentHash, examYear) pairs already exist so a forced re-run
        // (version bump) does not re-insert questions this bank already stored. Within a
        // single run, duplicate hashes with different exam years are still inserted —
        // the same question asked in two different years is a separate row.
        val existingPairs = hashSetOf<Pair<String, Int>>()
        val hashList = bank.questions.map { computeQuestionHash(it.question, it.optionA, it.optionB) }
        hashList.distinct().chunked(100).forEach { chunk ->
            pyqDao.getQuestionIdHashYears(chunk).forEach { row ->
                existingPairs.add(row.contentHash to row.examYear)
            }
        }

        bank.questions.forEachIndexed { idx, q ->
            val subjectId = subjectIds.getValue(q.subject)
            val hash = hashList[idx]
            if (hash to q.year in existingPairs) return@forEachIndexed
            val questionId = pyqDao.insertQuestionIgnore(
                PyqQuestionEntity(
                    questionText = q.question,
                    optionA = q.optionA,
                    optionB = q.optionB,
                    optionC = q.optionC,
                    optionD = q.optionD,
                    correctOption = q.answer,
                    explanation = q.explanation,
                    examYear = q.year,
                    subjectId = subjectId,
                    topicName = q.microtheme,
                    sourcePdfName = "",
                    sourcePageNumber = q.page,
                    verificationStatus = if (q.needsReview) "NEEDS_REVIEW" else "VERIFIED",
                    needsReview = q.needsReview,
                    contentHash = computeQuestionHash(q.question, q.optionA, q.optionB),
                    examName = bank.exam,
                    examCategory = bank.exam,
                    examId = examId,
                    paper = if (bank.source.isBlank()) "${bank.exam} Prelims" else "${bank.exam} Prelims \u2022 ${bank.source}",
                    originalText = q.question,
                    originalLanguage = "HI",
                    questionType = OfflinePyqParsers.detectQuestionType(
                        stem = q.question,
                        statements = OfflinePyqParsers.extractStatementsFromStem(q.question),
                        options = mapOf(
                            "A" to q.optionA, "B" to q.optionB,
                            "C" to q.optionC, "D" to q.optionD
                        ),
                        detectedLanguage = ""
                    ).code,
                    sourceBook = QuestionSourceExtractor.extractSource(q.question, q.explanation)
                )
            )
            if (questionId > 0L) {
                pyqDao.insertQuestionMicrothemeLink(
                    QuestionMicrothemeCrossRef(questionId, microthemeIds.getValue(q.subject to q.microtheme))
                )
            }
        }
    }

    /**
     * Shared insert for a bundled, user-supplied PYQ paper (DY.SO. 2025, STI 2024, STI 2026, GPSC 2026, GPSC 2025).
     * Creates the exam if missing, resolves every subject/microtheme by alias or name —
     * adding the ones the catalog does not have yet — and inserts the questions, linking
     * each to its microtheme. Questions already present (same text and first two options)
     * are re-filed in place instead of being duplicated. The paper's source label is part
     * of the paper name ("STI Prelims • STI ADV 28/2024-25"); bundled rows keep
     * sourcePdfName empty.
     */
    private suspend fun insertPyqBank(
        exam: String,
        examYear: Int,
        source: String,
        examColorHex: String,
        newSubjectPaperTag: String,
        newSubjectColorHex: String,
        subjects: List<BankSubject>,
        microthemes: List<BankMicrotheme>,
        questions: List<BankQuestion>
    ) {
        // Rows stored by older builds carry this paper's label in sourcePdfName; move it
        // into paper first, so the re-file pass below sees (and keeps) the current shape.
        if (source.isNotBlank()) pyqDao.moveSourceLabelToPaper(source)
        val exams = syllabusDao.getAllExamsSync()
        val examId = exams.find { it.name.equals(exam, true) || it.shortCode.equals(exam, true) }?.id
            ?: syllabusDao.upsertExam(
                ExamEntity(name = exam, shortCode = exam, colorHex = examColorHex, sortOrder = exams.size + 1)
            )

        val allSubjects = syllabusDao.getAllSubjectsSync().toMutableList()
        val subjectIds = subjects.associate { wanted ->
            val found = allSubjects.find {
                it.englishAlias.isNotBlank() && it.englishAlias.equals(wanted.englishAlias, true)
            } ?: allSubjects.find { it.name == wanted.name || it.gujaratiName == wanted.name }
            val subject = found ?: SubjectEntity(
                id = (allSubjects.maxOfOrNull { it.id } ?: 0L).coerceAtLeast(MicrothemeSeedData.CSAT_SUBJECT_ID) + 1,
                name = wanted.name,
                gujaratiName = wanted.name,
                paperTag = newSubjectPaperTag,
                colorHex = newSubjectColorHex,
                sortOrder = (allSubjects.maxOfOrNull { it.sortOrder } ?: 0) + 1,
                isCustom = true,
                englishAlias = wanted.englishAlias
            ).also {
                syllabusDao.upsertSubject(it)
                allSubjects.add(it)
            }
            wanted.englishAlias to subject.id
        }

        val allMicrothemes = syllabusDao.getAllMicrothemesSync().toMutableList()
        var nextMicrothemeId = (allMicrothemes.maxOfOrNull { it.id } ?: 0L) + 1
        val microthemeIds = microthemes.associate { wanted ->
            val subjectId = subjectIds.getValue(wanted.subject)
            val siblings = allMicrothemes.filter { it.subjectId == subjectId }
            val found = siblings.find {
                it.name == wanted.name || it.englishAlias.equals(wanted.englishAlias, true)
            }
            val microtheme = found ?: MicrothemeEntity(
                id = nextMicrothemeId++,
                subjectId = subjectId,
                srNo = (siblings.maxOfOrNull { it.srNo } ?: 0) + 1,
                name = wanted.name,
                historicalQuestionCount = 0,
                isCustom = true,
                englishAlias = wanted.englishAlias
            ).also {
                syllabusDao.upsertMicrotheme(it)
                allMicrothemes.add(it)
            }
            (wanted.subject to wanted.name) to microtheme.id
        }

        // Look up which (contentHash, examYear) pairs already exist so a forced re-run
        // (version bump) does not re-insert questions this bank already stored. Within a
        // single run, duplicate hashes with different exam years are still inserted —
        // the same question asked in two different years is a separate row.
        val existingPairs = hashSetOf<Pair<String, Int>>()
        val hashList = questions.map { computeQuestionHash(it.question, it.optionA, it.optionB) }
        hashList.distinct().chunked(100).forEach { chunk ->
            pyqDao.getQuestionIdHashYears(chunk).forEach { row ->
                existingPairs.add(row.contentHash to row.examYear)
            }
        }

        questions.forEachIndexed { idx, q ->
            val subjectId = subjectIds.getValue(q.subject)
            val hash = hashList[idx]
            if (hash to examYear in existingPairs) return@forEachIndexed
            val questionId = pyqDao.insertQuestionIgnore(
                PyqQuestionEntity(
                    questionText = q.question,
                    optionA = q.optionA,
                    optionB = q.optionB,
                    optionC = q.optionC,
                    optionD = q.optionD,
                    correctOption = q.answer,
                    explanation = q.explanation,
                    examYear = examYear,
                    subjectId = subjectId,
                    topicName = q.microtheme,
                    sourcePdfName = "",
                    sourcePageNumber = q.page,
                    verificationStatus = if (q.needsReview) "NEEDS_REVIEW" else "VERIFIED",
                    needsReview = q.needsReview,
                    contentHash = computeQuestionHash(q.question, q.optionA, q.optionB),
                    examName = exam,
                    examCategory = exam,
                    examId = examId,
                    paper = if (source.isBlank()) "$exam Prelims" else "$exam Prelims • $source",
                    originalText = q.question,
                    originalLanguage = "GU",
                    // Auto-classify into the 13-type PDF taxonomy at insert time —
                    // this bank seeds after the one-time type backfill, so rows must
                    // carry their type the moment they are stored.
                    questionType = OfflinePyqParsers.detectQuestionType(
                        stem = q.question,
                        statements = OfflinePyqParsers.extractStatementsFromStem(q.question),
                        options = mapOf(
                            "A" to q.optionA, "B" to q.optionB,
                            "C" to q.optionC, "D" to q.optionD
                        ),
                        detectedLanguage = ""
                    ).code,
                    // Store the source only when the question writes one
                    // (NCERT/BOOK/other); otherwise the field stays blank.
                    sourceBook = QuestionSourceExtractor.extractSource(q.question, q.explanation)
                )
            )
            if (questionId > 0L) {
                pyqDao.insertQuestionMicrothemeLink(
                    QuestionMicrothemeCrossRef(questionId, microthemeIds.getValue(q.subject to q.microtheme))
                )
            }
        }
    }

    /**
     * Returns seed-subject-id → actual-subject-id for every bundled subject and inserts any
     * entry that is missing. A bundled subject whose seed id is occupied by a different
     * subject (a custom subject, or a pre-release build that parked Current Affairs at id 13)
     * is re-homed to a free id instead of silently filing seed questions under the wrong row.
     * Subjects the user deliberately deleted carry a tombstone
     * ([UserPreferences.deletedBundledSubjectIdsCsv]) and are never re-inserted.
     */
    /**
     * One-time "empty syllabus" cleanup, the user's own request (2026-12-27):
     *
     *  * every subject and microtheme in the app is deleted — Prelims and Mains alike
     *    (microthemes and their question
     *    links cascade with the subject; decks, cards, tasks, mains answers, current affairs,
     *    library rows, time logs, OMR sheets and practice sessions keep their content but lose
     *    the reference — they simply show no subject);
     *  * the retired bundled subject-wise UPSC bank's questions (2008–2026) are deleted, matched
     *    by the content hash the importer stored ([RetiredUpscSubjectBank]) — never by exam name,
     *    so the UPSC CSAT (2014–2024) bank and every other paper stay untouched;
     *  * every remaining question keeps its text, options, answer, explanation, paper and સોર્સ,
     *    and loses its subject and its microtheme (both the link and the written topic name).
     *
     * The bundled subjects are tombstoned by [deleteSubject], so the startup backfills
     * ([ensureBundledSubjects], [ensureCsatCatalogIfNeeded], the Mains copy) cannot bring the
     * catalog back on the next launch. Runs once per install; a fresh install seeds first and
     * is cleaned the same way, so the app ships no subjects/microthemes at all. Idempotent:
     * everything is keyed off [UserPreferences.syllabusResetVersion].
     *
     * @return true when the cleanup actually ran (i.e. it changed this install).
     */
    suspend fun applySyllabusResetIfNeeded(): Boolean = seedMutex.withLock {
        if (preferencesRepository.preferencesFlow.first().syllabusResetVersion >= SYLLABUS_RESET_VERSION) {
            return@withLock false
        }
        // 1) The removed subject-wise UPSC bank: delete exactly the questions it inserted.
        runCatching {
            val raw = context.assets.open(RetiredUpscSubjectBank.ASSET_PATH)
                .bufferedReader().use { it.readText() }
            RetiredUpscSubjectBank.parse(raw).chunked(100).sumOf { chunk ->
                pyqDao.deleteQuestionsByContentHashes(chunk)
            }
        }
        // 2) Every subject (each delete cascades its microthemes and their question links,
        //    nulls the referencing rows it knows about, and tombstones a bundled seed id).
        //    Both stages: subject 1…15 are Prelims rows and 1_000_001… are their Mains copies,
        //    and the Prelims-only read used to leave the Mains copies behind.
        syllabusDao.getAllSubjectsAnyStageSync().forEach { subject ->
            runCatching { deleteSubject(subject) }
        }
        // 3) Sweep anything still pointing at an id that no longer exists, clear the written
        //    topic names, and make sure no stray link survives.
        pyqDao.deleteAllQuestionMicrothemeLinks()
        pyqDao.clearAllQuestionSubjectsAndTopics()
        pyqDao.clearAllDeckSubjectRefs()
        pyqDao.clearAllCardSubjectRefs()
        pyqDao.clearAllTaskSubjectRefs()
        pyqDao.clearAllMainsSubjectRefs()
        pyqDao.clearAllCapsuleSubjectRefs()
        pyqDao.clearAllCurrentAffairsSubjectRefs()
        pyqDao.clearAllLibraryFolderSubjectRefs()
        pyqDao.clearAllLibraryFileSubjectRefs()
        pyqDao.clearAllTimeLogSubjectRefs()
        pyqDao.clearAllOmrSubjectRefs()
        pyqDao.clearAllPracticeSessionSubjectRefs()
        // 4) The dashboard tile must not keep claiming a catalog that is no longer there.
        runCatching {
            analyticsDao.getAllDashboardTilesSync()
                .firstOrNull { it.tileKey == "microthemes" && !it.isCustom }
                ?.let { tile ->
                    analyticsDao.upsertDashboardTile(
                        tile.copy(
                            title = "માઇક્રોથીમ્સ",
                            subtitle = "કોઈ વિષય/માઇક્રોથીમ નથી — ઉમેરવા માટે ટૅપ કરો"
                        )
                    )
                }
        }
        preferencesRepository.updateSyllabusResetVersion(SYLLABUS_RESET_VERSION)
        true
    }

    /**
     * Inserts the subject catalog the user asked for — their 21 subjects, each in **both**
     * stages ([SubjectCatalogSeed]: Prelims rows + Mains copies of the same row). Runs once
     * per install, right after [applySyllabusResetIfNeeded] emptied the old catalog, and is
     * idempotent (existing ids are never overwritten), so a subject the user later renames,
     * recolors, reorders or deletes stays exactly as they left it.
     *
     * @return how many subject rows were inserted (Prelims + Mains).
     */
    suspend fun ensureSubjectCatalogSeeded(): Int {
        seedMutex.withLock {
            if (preferencesRepository.preferencesFlow.first().subjectCatalogVersion >= SubjectCatalogSeed.VERSION) {
                return 0
            }
            val existingIds = syllabusDao.getAllSubjectsAnyStageSync().map { it.id }.toSet()
            val missing = SubjectCatalogSeed.allSubjects.filterNot { it.id in existingIds }
            if (missing.isNotEmpty()) {
                syllabusDao.insertSubjectsIgnore(missing)
            }
            // The dashboard tile must describe what is actually there: 21 subjects, and the
            // microthemes still to be added (the cleanup had emptied the tile completely).
            runCatching {
                analyticsDao.getAllDashboardTilesSync()
                    .firstOrNull { it.tileKey == "microthemes" && !it.isCustom }
                    ?.let { tile ->
                        analyticsDao.upsertDashboardTile(
                            tile.copy(
                                title = "માઇક્રોથીમ્સ",
                                subtitle = "${SubjectCatalogSeed.prelimsSubjects.size} વિષયો • માઇક્રોથીમ ઉમેરો"
                            )
                        )
                    }
            }
            preferencesRepository.updateSubjectCatalogVersion(SubjectCatalogSeed.VERSION)
            return missing.size
        }
    }

    private suspend fun ensureBundledSubjects(): Map<Long, Long> {
        // CSAT (id 15) is managed by ensureCsatCatalogIfNeeded() so it can reuse a user-created
        // custom CSAT subject without creating duplicates and respect subsequent deletions.
        val deletedIds = preferencesRepository.preferencesFlow.first().deletedBundledSubjectIdSet()
        val seeds = MicrothemeSeedData.subjects.filter {
            it.id != MicrothemeSeedData.CSAT_SUBJECT_ID && it.id !in deletedIds
        }
        val existing = syllabusDao.getAllSubjectsSync()
        fun sameEntry(a: SubjectEntity, b: SubjectEntity): Boolean =
            (a.englishAlias.isNotBlank() && a.englishAlias.equals(b.englishAlias, true)) ||
                (a.name.isNotBlank() && a.name == b.name)

        val actual = mutableMapOf<Long, Long>()
        // 1) Bundled rows already sitting at their own seed id (never claim a row that is
        //    really another bundled subject parked at this id by an older build).
        seeds.forEach { s ->
            val at = existing.find { it.id == s.id } ?: return@forEach
            if (at.isCustom) return@forEach
            val claimedByOther = seeds.any { o -> o.id != s.id && sameEntry(at, o) }
            if (!claimedByOther) actual[s.id] = s.id
        }
        // 2) Reuse wherever an equivalent non-custom entry already lives (pre-release builds
        //    stored Current Affairs at id 13 instead of 14).
        seeds.forEach { s ->
            if (s.id in actual) return@forEach
            existing.find { it.id !in actual.values && !it.isCustom && sameEntry(it, s) }
                ?.let { actual[s.id] = it.id }
        }
        // 3) Everything else: keep the seed id when free, otherwise take the next free id.
        var nextId = maxOf(existing.maxOfOrNull { it.id } ?: 0L, seeds.maxOf { it.id }) + 1
        seeds.forEach { s ->
            if (s.id in actual) return@forEach
            actual[s.id] = if (existing.none { it.id == s.id } && s.id !in actual.values) {
                s.id
            } else {
                while (existing.any { it.id == nextId } || nextId in actual.values) nextId++
                nextId++
            }
        }
        val inserts = seeds.mapNotNull { s ->
            val home = actual.getValue(s.id)
            when {
                home != s.id -> s.copy(id = home)
                existing.none { it.id == s.id } -> s
                else -> null
            }
        }
        if (inserts.isNotEmpty()) syllabusDao.insertSubjectsIgnore(inserts)
        return actual
    }

    internal fun isCsatSubject(subject: SubjectEntity): Boolean {
        val candidates = buildList {
            add(subject.name)
            add(subject.gujaratiName)
            subject.englishAlias.split(",").forEach { add(it) }
        }
        return candidates.any { raw ->
            val norm = raw.trim().lowercase()
            norm == "csat" ||
                norm == "સીસેટ" ||
                norm == "સિસેટ" ||
                norm == "upsc csat" ||
                norm == "upsc csat paper-ii" ||
                norm == "upsc csat paper ii" ||
                norm == "csat paper-ii" ||
                norm == "csat paper ii" ||
                norm == "csat (paper-ii)" ||
                norm == "csat paper-2" ||
                norm == "csat paper 2" ||
                norm == "civil services aptitude test" ||
                norm.contains("csat") ||
                norm.contains("c-sat") ||
                norm.contains("સીસેટ") ||
                norm.contains("સિસેટ") ||
                norm.contains("civil services aptitude")
        }
    }

    /**
     * One-time, non-destructive backfill for the CSAT subject and its 52 built-in Gujarati
     * microthemes. Safe for existing installs:
     * - Reuses an existing CSAT subject (built-in or user-created custom) without duplicating it
     *   or overwriting its user-customized fields.
     * - Allocates a free subject/microtheme ID if seed IDs 15 or 1501..1552 are already occupied
     *   by unrelated custom rows.
     * - Inserts only missing CSAT microthemes (matched within CSAT by Gujarati name or English
     *   alias) so user-added microthemes and other subjects are never disturbed.
     * - Gated by [MicrothemeSeedData.CSAT_CATALOG_VERSION] so subsequent edits, reorders, moves,
     *   or deletions made by the user are never undone on later startups.
     */
    internal suspend fun ensureCsatCatalogIfNeeded(): Long {
        val prefsNow = preferencesRepository.preferencesFlow.first()
        if (MicrothemeSeedData.CSAT_SUBJECT_ID in prefsNow.deletedBundledSubjectIdSet()) {
            // The user deleted the bundled CSAT subject (id 15) — that row is never resurrected.
            // When they have a CSAT subject of their own instead (e.g. "ગણિત & રીજનીંગ (C-SAT)"),
            // its 52 themes still belong there, so seeding continues into that row; with no CSAT
            // subject at all, the deletion stands for good.
            val otherCsatSubject = syllabusDao.getAllSubjectsSync().any {
                it.id != MicrothemeSeedData.CSAT_SUBJECT_ID && isCsatSubject(it)
            }
            if (!otherCsatSubject) {
                if (prefsNow.csatCatalogVersion < MicrothemeSeedData.CSAT_CATALOG_VERSION) {
                    preferencesRepository.updateCsatCatalogVersion(MicrothemeSeedData.CSAT_CATALOG_VERSION)
                }
                return MicrothemeSeedData.CSAT_SUBJECT_ID
            }
        }
        val currentVersion = prefsNow.csatCatalogVersion
        if (currentVersion >= MicrothemeSeedData.CSAT_CATALOG_VERSION) {
            val subjects = syllabusDao.getAllSubjectsSync()
            val existingCsat = subjects.firstOrNull {
                it.id == MicrothemeSeedData.CSAT_SUBJECT_ID && !it.isCustom && isCsatSubject(it)
            } ?: subjects.firstOrNull { isCsatSubject(it) }
            return existingCsat?.id ?: MicrothemeSeedData.CSAT_SUBJECT_ID
        }

        val csatSubjectId = db.withTransaction {
            val existingSubjects = syllabusDao.getAllSubjectsSync()
            val existingMicrothemes = syllabusDao.getAllMicrothemesSync()
            val csatSeedSubject = MicrothemeSeedData.subjects.first { it.id == MicrothemeSeedData.CSAT_SUBJECT_ID }

            val existingCsatSubject = existingSubjects.firstOrNull {
                it.id == MicrothemeSeedData.CSAT_SUBJECT_ID && !it.isCustom && isCsatSubject(it)
            } ?: existingSubjects
                .filter { isCsatSubject(it) }
                .sortedWith(compareBy<SubjectEntity>({ if (it.isCustom) 1 else 0 }, { it.sortOrder }, { it.id }))
                .firstOrNull()

            val targetSubjectId = if (existingCsatSubject != null) {
                if (!existingCsatSubject.isCustom && existingCsatSubject.englishAlias.isBlank()) {
                    upsertSubjectRow(existingCsatSubject.copy(englishAlias = csatSeedSubject.englishAlias))
                }
                existingCsatSubject.id
            } else {
                val nextFreeSubjectId = if (existingSubjects.none { it.id == MicrothemeSeedData.CSAT_SUBJECT_ID }) {
                    MicrothemeSeedData.CSAT_SUBJECT_ID
                } else {
                    var candidate = maxOf(
                        existingSubjects.maxOfOrNull { it.id } ?: 0L,
                        MicrothemeSeedData.CSAT_SUBJECT_ID
                    ) + 1L
                    while (existingSubjects.any { it.id == candidate }) candidate++
                    candidate
                }
                val nextSortOrder = if (existingSubjects.isEmpty()) {
                    csatSeedSubject.sortOrder
                } else {
                    (existingSubjects.maxOfOrNull { it.sortOrder } ?: 0) + 1
                }
                val newSubject = csatSeedSubject.copy(
                    id = nextFreeSubjectId,
                    sortOrder = nextSortOrder
                )
                syllabusDao.insertSubjectsIgnore(listOf(newSubject))
                newSubject.id
            }

            val existingInCsat = existingMicrothemes.filter { it.subjectId == targetSubjectId }
            val usedMicrothemeIds = existingMicrothemes.map { it.id }.toMutableSet()
            var nextFallbackMicrothemeId = maxOf(existingMicrothemes.maxOfOrNull { it.id } ?: 0L, 2000L) + 1L
            var nextSrNo = (existingInCsat.maxOfOrNull { it.srNo } ?: 0) + 1
            val toInsert = mutableListOf<MicrothemeEntity>()

            // CSAT display names carry their English title in a trailing parenthesis
            // ("ટકાવારી (Percentage)"). Match on the bare Gujarati base name too so rows
            // seeded by catalog v1 (pure Gujarati names) are recognized instead of being
            // duplicated; an untouched built-in row still carrying its old pure-Gujarati
            // name is renamed in place (same id, links/progress kept), while user-edited
            // or custom rows are never overwritten.
            fun bareCsatName(name: String): String =
                name.trim().replace(Regex("\\s*\\([^()]*\\)$"), "").trim().lowercase()

            MicrothemeSeedData.csatMicrothemes.forEach { seed ->
                val seedNameNorm = seed.name.trim().lowercase()
                val seedBaseNorm = bareCsatName(seed.name)
                val legacyBases = MicrothemeSeedData.csatLegacyBareNames[seed.id].orEmpty()
                    .map { it.trim().lowercase() }.toSet()
                val seedAliases = seed.englishAlias.split(",")
                    .map { it.trim().lowercase() }
                    .filter { it.isNotBlank() }
                val matched = existingInCsat.firstOrNull { existing ->
                    val exName = existing.name.trim().lowercase()
                    val exAliases = existing.englishAlias.split(",")
                        .map { it.trim().lowercase() }
                        .filter { it.isNotBlank() }
                    exName == seedNameNorm ||
                        bareCsatName(existing.name) == seedBaseNorm ||
                        bareCsatName(existing.name) in legacyBases ||
                        (!existing.isCustom && existing.id == seed.id) ||
                        (seedNameNorm in exAliases) ||
                        (exName.isNotBlank() && exName in seedAliases)
                }
                if (matched != null) {
                    if (!matched.isCustom &&
                        matched.name != seed.name &&
                        (matched.name.trim().lowercase() == seedBaseNorm ||
                            bareCsatName(matched.name) in legacyBases)
                    ) {
                        syllabusDao.updateMicrotheme(
                            matched.copy(name = seed.name, englishAlias = seed.englishAlias)
                        )
                    }
                } else {
                    val desiredId = if (seed.id !in usedMicrothemeIds) {
                        seed.id
                    } else {
                        while (nextFallbackMicrothemeId in usedMicrothemeIds) nextFallbackMicrothemeId++
                        nextFallbackMicrothemeId++
                    }
                    usedMicrothemeIds.add(desiredId)
                    toInsert.add(
                        seed.copy(
                            id = desiredId,
                            subjectId = targetSubjectId,
                            srNo = nextSrNo,
                            isCustom = false
                        )
                    )
                    nextSrNo++
                }
            }
            if (toInsert.isNotEmpty()) {
                syllabusDao.insertMicrothemesIgnore(toInsert)
            }
            targetSubjectId
        }
        preferencesRepository.updateCsatCatalogVersion(MicrothemeSeedData.CSAT_CATALOG_VERSION)
        return csatSubjectId
    }

    /**
     * One-time, targeted restore (2026-12-29, the user's request): CSAT Prelims microtheme
     * #50 "વિધાન અને તર્ક (Statement and Argument)" (seed id [CSAT_RESTORE_MICRO_ID]) and the
     * one bank question that names it were deleted. This brings back exactly that theme and
     * exactly those bank questions. Nothing else is re-inserted, so the user's other
     * deletions stay deleted. Runs once per install (SharedPreferences flag).
     *
     * @return true when something was restored in this run.
     */
    suspend fun restoreDeletedCsatStatementAndArgumentIfNeeded(): Boolean = seedMutex.withLock {
        val flags = context.getSharedPreferences(CSAT_RESTORE_PREFS, Context.MODE_PRIVATE)
        if (flags.getBoolean(CSAT_RESTORE_KEY, false)) return@withLock false
        val seedMicro = MicrothemeSeedData.csatMicrothemes
            .firstOrNull { it.id == CSAT_RESTORE_MICRO_ID } ?: return@withLock false
        val seedBase = seedMicro.name.trim().replace(Regex("\\s*\\([^()]*\\)$"), "").trim().lowercase()
        fun baseOf(name: String): String =
            name.trim().replace(Regex("\\s*\\([^()]*\\)$"), "").trim().lowercase()

        val restored = db.withTransaction {
            val subjects = syllabusDao.getAllSubjectsSync()
            val csatSubject = subjects.firstOrNull {
                it.id == MicrothemeSeedData.CSAT_SUBJECT_ID && isCsatSubject(it)
            } ?: subjects.firstOrNull { isCsatSubject(it) }
            // No CSAT subject at all: leave the flag unset and try again on a later launch.
            if (csatSubject == null) return@withTransaction false

            val allMicros = syllabusDao.getAllMicrothemesSync()
            val csatMicros = allMicros.filter { it.subjectId == csatSubject.id }
            val alreadyThere = csatMicros.any { baseOf(it.name) == seedBase }

            var restoredTheme: MicrothemeEntity? = null
            if (!alreadyThere) {
                val usedIds = allMicros.mapTo(HashSet()) { it.id }
                val newId = if (seedMicro.id !in usedIds) seedMicro.id else {
                    var c = maxOf(allMicros.maxOfOrNull { it.id } ?: 0L, 2000L) + 1L
                    while (c in usedIds) c++
                    c
                }
                val usedSrNos = csatMicros.mapTo(HashSet()) { it.srNo }
                val srNo = if (seedMicro.srNo !in usedSrNos) seedMicro.srNo
                else (csatMicros.maxOfOrNull { it.srNo } ?: 0) + 1
                val row = seedMicro.copy(id = newId, subjectId = csatSubject.id, srNo = srNo, isCustom = false)
                syllabusDao.insertMicrothemesIgnore(listOf(row))
                restoredTheme = row
            }
            val themeId = restoredTheme?.id ?: csatMicros.first { baseOf(it.name) == seedBase }.id

            // The bank questions that name this theme (the same rule the importer uses).
            val bank = UpscCsatPyqBank.parse(
                context.assets.open(UpscCsatPyqBank.ASSET_PATH).bufferedReader().use { it.readText() }
            )
            val matching = bank.questions.filter { q ->
                val refs = if (q.microthemes.isNotEmpty()) q.microthemes.map { it.name }
                else listOf(q.topicName)
                refs.any { baseOf(it) == seedBase }
            }
            val exams = syllabusDao.getAllExamsSync()
            val upscExamId = exams.find { it.name.equals(bank.exam, true) || it.shortCode.equals(bank.exam, true) }?.id
            var restoredQuestions = 0
            matching.forEach { q ->
                val hash = computeQuestionHash(q.questionText, q.optionA, q.optionB)
                val existingId = pyqDao.getQuestionIdsByContentHashes(listOf(hash)).firstOrNull()?.id
                val qId = existingId ?: run {
                    val basePaper = q.paper.ifBlank { bank.paper.ifBlank { "Prelims CSAT" } }
                    val rawSource = q.sourcePdfName.trim().ifBlank { q.sourceBook.trim() }
                    val entity = PyqQuestionEntity(
                        questionText = q.questionText,
                        optionA = q.optionA,
                        optionB = q.optionB,
                        optionC = q.optionC,
                        optionD = q.optionD,
                        correctOption = q.correctOption,
                        explanation = q.explanation,
                        examYear = q.year,
                        subjectId = csatSubject.id,
                        sourcePdfName = "",
                        sourcePageNumber = q.page,
                        verificationStatus = q.verificationStatus.ifBlank { "NOT_VERIFIED" },
                        isBookmarked = false,
                        needsReview = q.needsReview,
                        personalNotes = "",
                        contentHash = hash,
                        createdAt = System.currentTimeMillis(),
                        examName = bank.exam.ifBlank { "UPSC" },
                        paper = if (rawSource.isNotBlank()) mergeSourceLabelIntoPaper(basePaper, rawSource) else basePaper.trim(),
                        topicName = q.topicName,
                        questionType = OfflinePyqParsers.detectQuestionType(
                            stem = q.questionText,
                            statements = OfflinePyqParsers.extractStatementsFromStem(q.questionText),
                            options = mapOf("A" to q.optionA, "B" to q.optionB, "C" to q.optionC, "D" to q.optionD),
                            detectedLanguage = ""
                        ).code,
                        originalLanguage = q.originalLanguage.ifBlank { "HI" },
                        originalText = q.questionText,
                        sourceBook = QuestionSourceExtractor.extractSource(q.questionText, q.explanation),
                        examCategory = bank.exam.ifBlank { "UPSC" },
                        imagePathsJson = "[]",
                        richMediaJson = q.richMediaJson.ifBlank { "{}" },
                        examId = upscExamId
                    )
                    val inserted = pyqDao.insertQuestionIgnore(entity)
                    if (inserted > 0L) {
                        restoredQuestions++
                        inserted
                    } else null
                } ?: return@forEach
                // Link to every theme the bank names that exists in the CSAT subject.
                val refNames = if (q.microthemes.isNotEmpty()) q.microthemes.map { it.name } else listOf(q.topicName)
                val linkIds = refNames.mapNotNull { n ->
                    val b = baseOf(n)
                    if (b == seedBase) themeId else csatMicros.firstOrNull { baseOf(it.name) == b }?.id
                }.distinct()
                linkIds.forEach { mId ->
                    pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(questionId = qId, microthemeId = mId))
                }
            }
            restoredTheme != null || restoredQuestions > 0
        }
        flags.edit().putBoolean(CSAT_RESTORE_KEY, true).apply()
        restored
    }

    /**
     * One-time CSAT link repair (2026-12-30, the user's report): microtheme #52
     * "નિવેદનો અને ક્રિયાઓ (Statements and Actions)" exists in Prelims, but the
     * questions filed under it lost their links when its Mains copy was deleted
     * from the catalog manager. This pass restores missing links insert-only
     * (existing links, questions and user edits are never touched):
     *  1. links are unioned across same-named Prelims copies of a theme held
     *     under different CSAT subjects (seed subject vs the user's own);
     *  2. a question whose stored topicName names a theme in its own CSAT
     *     subject is linked to that theme;
     *  3. every remaining CSAT-subject question is re-filed under the theme
     *     [ReasoningToCsatClassifier] names for it (the original filing rule).
     * Runs once per install (SharedPreferences flag, v2: v1 resolved only the
     * seed CSAT subject and missed questions filed under a custom CSAT subject).
     *
     * @return true when at least one link was restored.
     */
    suspend fun restoreCsatQuestionLinksIfNeeded(): Boolean = seedMutex.withLock {
        val flags = context.getSharedPreferences(CSAT_RESTORE_PREFS, Context.MODE_PRIVATE)
        if (flags.getBoolean(CSAT_RELINK_KEY, false)) return@withLock false
        var passRan = false
        var added = 0
        db.withTransaction {
            val subjects = syllabusDao.getAllSubjectsAnyStageSync()
            val allMicros = syllabusDao.getAllMicrothemesAnyStageSync()

            fun bareOf(name: String): String =
                name.trim().replace(Regex("\\s*\\([^()]*\\)$"), "").trim().lowercase()

            // A CSAT subject is recognised by name/alias OR structurally: it carries
            // CSAT's 52 themes. The structural check catches user-named subjects like
            // "ગણિત & રીઝનીંગ (C-SAT)" that the exact-token name check misses — those
            // subjects' questions stayed unlinked under relink v2.
            val seedBareNames = MicrothemeSeedData.csatMicrothemes.map { bareOf(it.name) }.toSet()
            val csatSubjects = subjects.filter { subject ->
                isCsatSubject(subject) ||
                    allMicros.filter { it.subjectId == subject.id }
                        .count { bareOf(it.name) in seedBareNames } >= 10
            }
            // No CSAT subject at all: leave the flag unset and try again on a later launch.
            if (csatSubjects.isEmpty()) return@withTransaction
            passRan = true

            val csatSubjectIds = csatSubjects.mapTo(hashSetOf()) { it.id }
            val csatMicros = allMicros.filter { it.subjectId in csatSubjectIds }
            if (csatMicros.isEmpty()) return@withTransaction

            val linksByQuestion = pyqDao.getAllQuestionMicrothemeLinksSync()
                .groupBy({ it.questionId }, { it.microthemeId })
                .mapValues { it.value.toMutableList() }
                .toMutableMap()
            val existingPairs = linksByQuestion.entries
                .flatMap { (qId, microIds) -> microIds.map { qId to it } }
                .toHashSet()
            suspend fun addLink(questionId: Long, microthemeId: Long) {
                val pair = questionId to microthemeId
                if (existingPairs.add(pair)) {
                    pyqDao.insertQuestionMicrothemeLink(
                        QuestionMicrothemeCrossRef(questionId = questionId, microthemeId = microthemeId)
                    )
                    linksByQuestion.getOrPut(questionId) { mutableListOf() }.add(microthemeId)
                    added++
                }
            }

            // 1) Union links across same-named Prelims copies in different CSAT subjects.
            csatMicros.groupBy { bareOf(it.name) to isMainsSyllabusId(it.subjectId) }.values
                .filter { copies -> copies.map { it.subjectId }.distinct().size > 1 }
                .forEach { copies ->
                    val copyIds = copies.mapTo(hashSetOf()) { it.id }
                    val qIds = linksByQuestion.entries
                        .filter { (_, microIds) -> microIds.any { it in copyIds } }
                        .map { it.key }
                        .toSet()
                    qIds.forEach { qId -> copies.forEach { copy -> addLink(qId, copy.id) } }
                }

            val microNameById = allMicros.associate { it.id to it.name }
            val seedIdByBase = MicrothemeSeedData.csatMicrothemes
                .associate { bareOf(it.name) to it.id }
            val allQuestions = pyqDao.getAllQuestionsSync()

            csatSubjects.forEach { subject ->
                val micros = csatMicros.filter { it.subjectId == subject.id }
                if (micros.isEmpty()) return@forEach
                val byBase = micros.groupBy { bareOf(it.name) }
                val byAlias = micros.groupBy { it.englishAlias.trim().lowercase() }
                fun resolveTheme(canonicalName: String): MicrothemeEntity? {
                    val key = bareOf(canonicalName)
                    val bySeedId = seedIdByBase[key]?.let { sid -> micros.firstOrNull { it.id == sid } }
                    return bySeedId ?: byBase[key]?.firstOrNull() ?: byAlias[key]?.firstOrNull()
                }
                allQuestions
                    .filter { it.subjectId == subject.id }
                    .forEach { q ->
                        // 2) The stored topicName still names the filing theme.
                        val topicBase = bareOf(q.topicName)
                        if (topicBase.isNotBlank()) {
                            byBase[topicBase]?.firstOrNull()?.let { addLink(q.id, it.id) }
                        }
                        // 3) The classifier's original filing rule.
                        val linkedNames = linksByQuestion[q.id].orEmpty().mapNotNull { microNameById[it] }
                        val match = ReasoningToCsatClassifier.classify(
                            questionText = q.questionText,
                            options = listOf(q.optionA, q.optionB, q.optionC, q.optionD),
                            explanation = q.explanation,
                            topicName = q.topicName,
                            linkedMicrothemeNames = linkedNames
                        ) ?: return@forEach
                        val targets = listOf(match.primaryName) + match.secondaryNames
                        targets.distinct().forEach { canonical ->
                            resolveTheme(canonical)?.let { micro -> addLink(q.id, micro.id) }
                        }
                    }
            }
        }
        if (passRan) {
            flags.edit().putBoolean(CSAT_RELINK_KEY, true).apply()
        }
        added > 0
    }

    /**
     * The user's plan for the CSAT catalog (2026-12-27):
     *
     * > "ફક્ત CSAT ની એપમાં રહેલા પ્રશ્નોને જે તે થીમ ની સુસંગત હોય તે પ્રમાણે ઉમેરી દો બાકી બધી
     * > માઈક્રોથીમ ને ડિલીટ કરી નાખો."
     *
     * Runs once ([CSAT_ONLY_PLAN_VERSION]) and, in order:
     * 1. makes sure the CSAT subject carries its 52 built-in Gujarati themes
     *    ([ensureCsatCatalogIfNeeded]; matched by name/alias so a theme the user already has is
     *    reused, never duplicated);
     * 2. adds the same 52 themes to the Mains copy of that subject;
     * 3. files the app's UPSC CSAT (2014–2024) questions under the theme each one names
     *    ([ensureUpscCsatPyqBank] in `force` mode), restoring the subject and the written topic
     *    the one-time syllabus cleanup had cleared — no question is inserted or resurrected;
     * 4. deletes every other microtheme, in both stages.
     *
     * Questions are never deleted by this pass: a question that pointed at a removed theme keeps
     * its text and simply has no theme until the user files it again.
     *
     * @return true when the plan actually ran on this install.
     */
    suspend fun applyCsatOnlyMicrothemePlanIfNeeded(): Boolean {
        if (preferencesRepository.preferencesFlow.first().csatOnlyPlanVersion >= CSAT_ONLY_PLAN_VERSION) {
            return false
        }
        val seededSubjectId = ensureCsatCatalogIfNeeded()
        val keptIds = seedMutex.withLock { ensureCsatThemesInBothStages(seededSubjectId) }
        if (keptIds == null) {
            // No CSAT subject at all (the user deleted every one of them): nothing to file under
            // CSAT and nothing that "belongs to CSAT", so the catalog stays exactly as it is.
            preferencesRepository.updateCsatOnlyPlanVersion(CSAT_ONLY_PLAN_VERSION)
            return false
        }
        // Before the deletion, so the questions are filed under the 52 themes while they exist.
        ensureUpscCsatPyqBank(force = true)
        seedMutex.withLock { deleteAllOtherMicrothemes(keptIds) }
        preferencesRepository.updateCsatOnlyPlanVersion(CSAT_ONLY_PLAN_VERSION)
        return true
    }

    /**
     * The 52 built-in CSAT themes in the CSAT subject and in its Mains copy, inserting only the
     * rows that are missing. Returns every row id that belongs to the plan (both stages), or null
     * when the install has no CSAT subject at all.
     */
    private suspend fun ensureCsatThemesInBothStages(seededSubjectId: Long): Set<Long>? {
        val allSubjects = syllabusDao.getAllSubjectsAnyStageSync()
        val csatSubject = allSubjects.firstOrNull { it.id == seededSubjectId && isCsatSubject(it) }
            ?: allSubjects
                .filter { isCsatSubject(it) && it.id < MAINS_SYLLABUS_ID_BASE }
                .minByOrNull { it.id }
            ?: return null
        val mainsSubjectId = csatSubject.id + MAINS_SYLLABUS_ID_BASE
        val mainsSubjectExists = allSubjects.any { it.id == mainsSubjectId }
        val kept = HashSet<Long>()
        db.withTransaction {
            val all = syllabusDao.getAllMicrothemesAnyStageSync()
            val prelims = all.filter { it.subjectId == csatSubject.id }
            val mains = if (mainsSubjectExists) all.filter { it.subjectId == mainsSubjectId } else emptyList()
            val usedIds = all.map { it.id }.toMutableSet()

            val matchedPrelims = LinkedHashMap<Long, MicrothemeEntity>()
            MicrothemeSeedData.csatMicrothemes.forEach { seed ->
                val row = prelims.firstOrNull { matchesCsatSeed(it, seed) } ?: return@forEach
                matchedPrelims[seed.id] = row
                kept.add(row.id)
            }
            if (matchedPrelims.isEmpty() || !mainsSubjectExists) return@withTransaction

            val toInsert = ArrayList<MicrothemeEntity>(matchedPrelims.size)
            matchedPrelims.forEach { (_, prelim) ->
                val twin = mains.firstOrNull { it.id == prelim.id + MAINS_SYLLABUS_ID_BASE }
                    ?: mains.firstOrNull { it.name.trim().equals(prelim.name.trim(), ignoreCase = true) }
                if (twin != null) {
                    kept.add(twin.id)
                } else {
                    var candidate = prelim.id + MAINS_SYLLABUS_ID_BASE
                    while (candidate in usedIds) candidate++
                    usedIds.add(candidate)
                    kept.add(candidate)
                    toInsert.add(
                        prelim.copy(id = candidate, subjectId = mainsSubjectId, isCustom = false)
                    )
                }
            }
            if (toInsert.isNotEmpty()) syllabusDao.insertMicrothemesIgnore(toInsert)
        }
        return kept
    }

    /** True when [microtheme] is the built-in CSAT theme [seed] (Gujarati name or English alias). */
    private fun matchesCsatSeed(microtheme: MicrothemeEntity, seed: MicrothemeEntity): Boolean {
        val name = microtheme.name.trim().lowercase()
        val seedName = seed.name.trim().lowercase()
        if (name == seedName || bareNameOf(name) == bareNameOf(seedName)) return true
        val aliases = microtheme.englishAlias.split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
        val seedAliases = seed.englishAlias.split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
        return aliases.any { it in seedAliases }
    }

    /** A name without its trailing "(English title)" parenthesis, lower case. */
    private fun bareNameOf(name: String): String =
        name.trim().replace(Regex("\\s*\\([^()]*\\)$"), "").trim().lowercase()

    /**
     * Deletes every microtheme that is not part of [keptIds], in both stages, and returns how
     * many rows went. Question links are dropped with the row; the questions themselves stay.
     */
    private suspend fun deleteAllOtherMicrothemes(keptIds: Set<Long>): Int {
        val doomed = syllabusDao.getAllMicrothemesAnyStageSync().filterNot { it.id in keptIds }
        doomed.forEach { micro -> runCatching { deleteMicrotheme(micro) } }
        return doomed.size
    }

    /**
     * Seeds the topic → microtheme catalogue the user sent on 2026-12-27
     * ([SyllabusTopicSeed]):
     *
     * > "આ બધી માઇક્રોથીમ્સ ને જે ટોપિક સાથે સુસંગત હોય તેમાં ઉમેરો."
     *
     * For every subject of the list: the topics it names, and inside each topic the microthemes
     * exactly as the user wrote them — in **Prelims and Mains** both, with the app's usual twin
     * convention (a Mains row carries its Prelims row's `id + MAINS_SYLLABUS_ID_BASE`).
     *
     * Nothing is overwritten or deleted: a subject/topic/microtheme with the same name is reused
     * (a same-named microtheme that sat directly under its subject is filed under the topic
     * instead), questions are untouched, and the CSAT catalogue stays exactly as it is. The list's
     * own new heading "સ્વતંત્રતા પછીનું ભારત" is created in both stages because the user's list
     * asks for it; a subject the user deleted is never resurrected.
     *
     * Runs once ([SYLLABUS_TOPIC_SEED_VERSION]), so the renames, moves and deletions the user makes
     * afterwards are never undone.
     */
    suspend fun applySyllabusTopicSeedIfNeeded(): SyllabusTopicSeedReport = seedMutex.withLock {
        if (preferencesRepository.preferencesFlow.first().syllabusTopicSeedVersion >= SYLLABUS_TOPIC_SEED_VERSION) {
            return@withLock SyllabusTopicSeedReport()
        }
        var report = SyllabusTopicSeedReport()
        db.withTransaction {
            val allSubjects = syllabusDao.getAllSubjectsAnyStageSync().toMutableList()
            val allTopics = syllabusDao.getAllTopicsAnyStageSync().toMutableList()
            val allMicros = syllabusDao.getAllMicrothemesAnyStageSync().toMutableList()
            val usedSubjectIds = allSubjects.map { it.id }.toMutableSet()
            val usedTopicIds = allTopics.map { it.id }.toMutableSet()
            val usedMicroIds = allMicros.map { it.id }.toMutableSet()
            // Ids already promised to a Mains twin that has not been inserted yet.
            val reservedTopicTwins = mutableSetOf<Long>()
            val reservedMicroTwins = mutableSetOf<Long>()

            var nextTopicId = maxOf(
                6001L,
                (allTopics.filterNot { isMainsSyllabusId(it.id) }.maxOfOrNull { it.id } ?: 6000L) + 1L
            )
            var nextMicroId = maxOf(
                30001L,
                (allMicros.filterNot { isMainsSyllabusId(it.id) }.maxOfOrNull { it.id } ?: 30000L) + 1L
            )

            /** Takes the next free Prelims id and promises `id + base` to its Mains twin. */
            fun allocatePrelimsId(
                start: Long,
                used: MutableSet<Long>,
                reservedTwins: MutableSet<Long>
            ): Long {
                var id = start
                while (id in used || (id + MAINS_SYLLABUS_ID_BASE) in used) id++
                used.add(id)
                reservedTwins.add(id + MAINS_SYLLABUS_ID_BASE)
                return id
            }

            /** The Mains twin id of [prelimsId]: `id + base` when free, else the next free one. */
            fun twinId(
                prelimsId: Long,
                used: MutableSet<Long>,
                reservedTwins: MutableSet<Long>
            ): Long {
                val preferred = prelimsId + MAINS_SYLLABUS_ID_BASE
                if (preferred !in used) {
                    used.add(preferred)
                    reservedTwins.remove(preferred)
                    return preferred
                }
                var id = preferred
                while (id in used || id in reservedTwins) id++
                used.add(id)
                reservedTwins.remove(id)
                return id
            }

            fun subjectMatches(entity: SubjectEntity, seed: SyllabusTopicSeed.SubjectSeed): Boolean {
                val wanted = seed.subjectName.trim().lowercase()
                if (wanted.isBlank()) return false
                if (entity.name.trim().lowercase() == wanted) return true
                if (entity.gujaratiName.trim().lowercase() == wanted) return true
                return entity.englishAlias.split(",").any { it.trim().lowercase() == wanted }
            }

            SyllabusTopicSeed.subjects.forEach { seed ->
                val existingSubject = allSubjects.firstOrNull {
                    !isMainsSyllabusId(it.id) && subjectMatches(it, seed)
                }
                val prelimsSubject = existingSubject ?: run {
                    if (!seed.isNewSubject) return@forEach
                    val sortOrder = (allSubjects.filterNot { isMainsSyllabusId(it.id) }
                        .maxOfOrNull { it.sortOrder } ?: 0) + 1
                    val newId = allocatePrelimsId(
                        maxOf(
                            100L,
                            (allSubjects.filterNot { isMainsSyllabusId(it.id) }
                                .maxOfOrNull { it.id } ?: 100L) + 1L
                        ),
                        usedSubjectIds,
                        mutableSetOf()
                    )
                    val row = SubjectEntity(
                        id = newId,
                        name = seed.subjectName,
                        gujaratiName = seed.subjectName,
                        paperTag = seed.paperTag,
                        colorHex = seed.colorHex.ifBlank { "#64748B" },
                        sortOrder = sortOrder,
                        isCustom = false,
                        expectedMicrothemesCount = 0,
                        expectedHistoricalQsCount = 0,
                        englishAlias = seed.englishAlias
                    )
                    val twin = row.copy(id = newId + MAINS_SYLLABUS_ID_BASE)
                    val rows = listOf(row, twin)
                    syllabusDao.insertSubjectsIgnore(rows)
                    usedSubjectIds.add(twin.id)
                    allSubjects.addAll(rows)
                    report = report.copy(subjectsAdded = report.subjectsAdded + rows.size)
                    row
                }

                val mainsSubject = allSubjects
                    .firstOrNull { it.id == prelimsSubject.id + MAINS_SYLLABUS_ID_BASE }

                fun topicIn(subjectId: Long, name: String): TopicEntity? = allTopics.firstOrNull {
                    it.subjectId == subjectId && it.name.trim().equals(name.trim(), ignoreCase = true)
                }

                fun nextTopicSortOrder(subjectId: Long): Int =
                    (allTopics.filter { it.subjectId == subjectId }.maxOfOrNull { it.sortOrder } ?: 0) + 1

                fun nextMicroSrNo(subjectId: Long): Int =
                    (allMicros.filter { it.subjectId == subjectId }.maxOfOrNull { it.srNo } ?: 0) + 1

                suspend fun ensureTopic(subjectId: Long, name: String, twinOf: TopicEntity?): TopicEntity {
                    topicIn(subjectId, name)?.let { return it }
                    val id = if (twinOf != null) {
                        twinId(twinOf.id, usedTopicIds, reservedTopicTwins)
                    } else {
                        val allocated = allocatePrelimsId(nextTopicId, usedTopicIds, reservedTopicTwins)
                        nextTopicId = allocated + 1
                        allocated
                    }
                    val row = TopicEntity(
                        id = id,
                        subjectId = subjectId,
                        name = name,
                        sortOrder = nextTopicSortOrder(subjectId),
                        isCustom = false
                    )
                    syllabusDao.upsertTopic(row)
                    allTopics.add(row)
                    report = report.copy(topicsAdded = report.topicsAdded + 1)
                    return row
                }

                suspend fun ensureMicrotheme(
                    subjectId: Long,
                    topic: TopicEntity,
                    microSeed: SyllabusTopicSeed.MicrothemeSeed,
                    twinOf: MicrothemeEntity?
                ): MicrothemeEntity {
                    val existing = allMicros.firstOrNull {
                        it.subjectId == subjectId &&
                            it.name.trim().equals(microSeed.name.trim(), ignoreCase = true)
                    }
                    if (existing != null) {
                        if (existing.topicId != topic.id) {
                            val filed = existing.copy(topicId = topic.id)
                            syllabusDao.updateMicrotheme(filed)
                            allMicros[allMicros.indexOf(existing)] = filed
                            report = report.copy(microthemesFiled = report.microthemesFiled + 1)
                            return filed
                        }
                        return existing
                    }
                    val id = if (twinOf != null) {
                        twinId(twinOf.id, usedMicroIds, reservedMicroTwins)
                    } else {
                        val allocated = allocatePrelimsId(nextMicroId, usedMicroIds, reservedMicroTwins)
                        nextMicroId = allocated + 1
                        allocated
                    }
                    val row = MicrothemeEntity(
                        id = id,
                        subjectId = subjectId,
                        srNo = nextMicroSrNo(subjectId),
                        name = microSeed.name,
                        historicalQuestionCount = twinOf?.historicalQuestionCount ?: 0,
                        notes = twinOf?.notes ?: "",
                        isCustom = false,
                        englishAlias = microSeed.englishAlias,
                        topicId = topic.id
                    )
                    syllabusDao.insertMicrothemesIgnore(listOf(row))
                    allMicros.add(row)
                    report = report.copy(microthemesAdded = report.microthemesAdded + 1)
                    return row
                }

                seed.topics.forEach { topicSeed ->
                    val prelimsTopic = ensureTopic(prelimsSubject.id, topicSeed.name, null)
                    val mainsTopic = mainsSubject?.let { ensureTopic(it.id, topicSeed.name, prelimsTopic) }
                    topicSeed.microthemes.forEach { microSeed ->
                        val prelimsMicro = ensureMicrotheme(
                            subjectId = prelimsSubject.id,
                            topic = prelimsTopic,
                            microSeed = microSeed,
                            twinOf = null
                        )
                        if (mainsSubject != null && mainsTopic != null) {
                            ensureMicrotheme(
                                subjectId = mainsSubject.id,
                                topic = mainsTopic,
                                microSeed = microSeed,
                                twinOf = prelimsMicro
                            )
                        }
                    }
                }
            }
        }
        preferencesRepository.updateSyllabusTopicSeedVersion(SYLLABUS_TOPIC_SEED_VERSION)
        return@withLock report
    }

    internal fun isReasoningSubject(subject: SubjectEntity): Boolean {
        if (isCsatSubject(subject)) return false
        if (!subject.isCustom && subject.id == MicrothemeSeedData.REASONING_SUBJECT_ID) {
            return true
        }
        return ReasoningToCsatClassifier.isReasoningSubjectLabel(
            name = subject.name,
            gujaratiName = subject.gujaratiName,
            englishAlias = subject.englishAlias
        )
    }

    /**
     * Version-gated startup migration that moves all compatible questions from microthemes
     * of the Reasoning (`તર્ક`) subject into compatible microthemes of the `CSAT` subject.
     */
    suspend fun ensureReasoningQuestionsMovedToCsat(): ReasoningToCsatMoveReport = seedMutex.withLock {
        val currentVersion = preferencesRepository.preferencesFlow.first().reasoningToCsatMoveVersion
        if (currentVersion >= REASONING_TO_CSAT_MOVE_VERSION) {
            return@withLock ReasoningToCsatMoveReport()
        }
        ensureCsatCatalogIfNeeded()
        val report = db.withTransaction { moveReasoningQuestionsToCsatInTx() }
        preferencesRepository.updateReasoningToCsatMoveVersion(REASONING_TO_CSAT_MOVE_VERSION)
        report
    }

    /**
     * Idempotent migration that moves every compatible question under `તર્ક` microthemes
     * (or directly under the `તર્ક` subject) into its matching `CSAT` microtheme(s).
     * Preserves question IDs, contentHash, exam/year/paper/source, bookmarks, notes,
     * practice responses, answers, and verification status. Leaves genuinely incompatible
     * GS/GK questions in `તર્ક`, leaves `તર્ક` subject & microthemes intact, and never alters
     * existing CSAT or unrelated-subject questions.
     */
    suspend fun moveReasoningQuestionsToCsat(): ReasoningToCsatMoveReport = seedMutex.withLock {
        ensureCsatCatalogIfNeeded()
        val report = db.withTransaction { moveReasoningQuestionsToCsatInTx() }
        preferencesRepository.updateReasoningToCsatMoveVersion(REASONING_TO_CSAT_MOVE_VERSION)
        report
    }

    private suspend fun moveReasoningQuestionsToCsatInTx(): ReasoningToCsatMoveReport {
        val allSubjects = syllabusDao.getAllSubjectsSync()
        val allMicrothemes = syllabusDao.getAllMicrothemesSync()
        val csatSubjects = allSubjects.filter { isCsatSubject(it) }
        if (csatSubjects.isEmpty()) return ReasoningToCsatMoveReport()

        val targetCsatSubject = csatSubjects.firstOrNull {
            it.id == MicrothemeSeedData.CSAT_SUBJECT_ID && !it.isCustom && isCsatSubject(it)
        } ?: csatSubjects
            .sortedWith(compareBy<SubjectEntity>({ if (it.isCustom) 1 else 0 }, { it.sortOrder }, { it.id }))
            .first()

        val csatSubjectIds = csatSubjects.mapTo(hashSetOf()) { it.id }
        val csatMicrothemes = allMicrothemes.filter { it.subjectId in csatSubjectIds }
        if (csatMicrothemes.isEmpty()) return ReasoningToCsatMoveReport()

        val csatMicroIdsSet = csatMicrothemes.mapTo(hashSetOf()) { it.id }
        // The classifier vocabulary is the bare Gujarati names; seed display names append
        // the English title in parentheses, so key these maps by the bare base name.
        fun bareCsatCanonicalName(name: String): String =
            name.trim().replace(Regex("\\s*\\([^()]*\\)$"), "").trim().lowercase()
        val seedIdToCanonical = MicrothemeSeedData.csatMicrothemes.associate {
            it.id to bareCsatCanonicalName(it.name)
        }
        val seedAliasesByCanonical = MicrothemeSeedData.csatMicrothemes.associate { seed ->
            bareCsatCanonicalName(seed.name) to seed.englishAlias.split(",")
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
        }
        val canonicalCsatNamesLower = ReasoningToCsatClassifier.CSAT_MICROTHEME_NAMES
            .mapTo(hashSetOf()) { it.lowercase() }

        val csatMicroByExactName = HashMap<String, MicrothemeEntity>()
        val csatMicroByAlternateKey = HashMap<String, MicrothemeEntity>()

        // Pass 1: exact canonical Gujarati name inside CSAT subject
        csatMicrothemes.forEach { m ->
            val normName = m.name.trim().lowercase()
            if (normName in canonicalCsatNamesLower && normName !in csatMicroByExactName) {
                csatMicroByExactName[normName] = m
            }
        }
        // Pass 2: match user-renamed built-in CSAT microtheme by its seed ID
        csatMicrothemes.forEach { m ->
            val canonFromId = seedIdToCanonical[m.id] ?: return@forEach
            if (canonFromId !in csatMicroByExactName && canonFromId !in csatMicroByAlternateKey) {
                csatMicroByAlternateKey[canonFromId] = m
            }
        }
        // Pass 3: match by English alias (e.g. user renamed Gujarati label to English)
        csatMicrothemes.forEach { m ->
            val exAliases = m.englishAlias.split(",")
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
            if (exAliases.isEmpty()) return@forEach
            seedAliasesByCanonical.forEach { (canon, seedAliases) ->
                if (canon !in csatMicroByExactName && canon !in csatMicroByAlternateKey &&
                    exAliases.any { it in seedAliases }
                ) {
                    csatMicroByAlternateKey[canon] = m
                }
            }
        }
        // Pass 4: match user-suffixed/prefixed custom rename (e.g. "સંખ્યા પ્રણાલી (મારી નોંધ)")
        csatMicrothemes.forEach { m ->
            val normName = m.name.trim().lowercase()
            if (normName.isBlank()) return@forEach
            canonicalCsatNamesLower.forEach { canon ->
                if (canon !in csatMicroByExactName && canon !in csatMicroByAlternateKey &&
                    normName.startsWith(canon)
                ) {
                    csatMicroByAlternateKey[canon] = m
                }
            }
        }

        fun resolveCsatMicrotheme(canonicalName: String): MicrothemeEntity? {
            val key = canonicalName.trim().lowercase()
            return csatMicroByExactName[key] ?: csatMicroByAlternateKey[key]
        }

        val reasoningSubjectIds = allSubjects
            .filter { isReasoningSubject(it) }
            .mapTo(hashSetOf()) { it.id }
        reasoningSubjectIds.removeAll(csatSubjectIds)

        val reasoningMicroIds = hashSetOf<Long>()
        allMicrothemes.forEach { m ->
            if (m.subjectId in csatSubjectIds) return@forEach
            if (m.subjectId in reasoningSubjectIds ||
                ReasoningToCsatClassifier.isUnambiguousReasoningMicrothemeLabel(m.name, m.englishAlias)
            ) {
                reasoningMicroIds.add(m.id)
            }
        }
        val reasoningMicroById = allMicrothemes
            .filter { it.id in reasoningMicroIds }
            .associateBy { it.id }

        val allQuestions = pyqDao.getAllQuestionsSync()
        if (allQuestions.isEmpty()) return ReasoningToCsatMoveReport()

        val allLinks = pyqDao.getAllQuestionMicrothemeLinksSync()
        val linksByQuestionId = allLinks.groupBy { it.questionId }
        val existingLinkPairs = allLinks.mapTo(hashSetOf()) { it.questionId to it.microthemeId }
        val targetCountsByMicrotheme = LinkedHashMap<String, Int>()

        var scannedCount = 0
        var movedCount = 0
        var skippedIncompatibleCount = 0
        var linksRemovedCount = 0
        var linksAddedCount = 0

        for (q in allQuestions) {
            val qLinks = linksByQuestionId[q.id].orEmpty()
            val hasCsatLink = qLinks.any { it.microthemeId in csatMicroIdsSet }
            if ((q.subjectId != null && q.subjectId in csatSubjectIds) || hasCsatLink) {
                continue
            }

            val oldReasoningLinkIds = qLinks
                .map { it.microthemeId }
                .filter { it in reasoningMicroIds }
            val inReasoningSubject = q.subjectId != null && q.subjectId in reasoningSubjectIds
            val subjectLessReasoningTopic = q.subjectId == null && (
                ReasoningToCsatClassifier.isUnambiguousReasoningMicrothemeLabel(q.topicName) ||
                    ReasoningToCsatClassifier.isReasoningSubjectLabel(q.topicName)
                )
            if (!inReasoningSubject && oldReasoningLinkIds.isEmpty() && !subjectLessReasoningTopic) {
                continue
            }

            scannedCount++
            val linkedReasoningNames = oldReasoningLinkIds.mapNotNull { reasoningMicroById[it]?.name }
            val match = ReasoningToCsatClassifier.classify(
                questionText = q.questionText,
                options = listOf(q.optionA, q.optionB, q.optionC, q.optionD),
                explanation = q.explanation,
                topicName = q.topicName,
                linkedMicrothemeNames = linkedReasoningNames
            )
            if (match == null) {
                skippedIncompatibleCount++
                continue
            }

            val primaryMicro = resolveCsatMicrotheme(match.primaryName)
                ?: match.secondaryNames.firstNotNullOfOrNull { resolveCsatMicrotheme(it) }
            if (primaryMicro == null) {
                skippedIncompatibleCount++
                continue
            }
            val secondaryMicros = match.secondaryNames
                .mapNotNull { resolveCsatMicrotheme(it) }
                .filter { it.id != primaryMicro.id }

            var questionChanged = false
            val newSubjectId = targetCsatSubject.id
            val newTopicName = primaryMicro.name
            if (q.subjectId != newSubjectId || q.topicName != newTopicName) {
                pyqDao.updateQuestion(
                    q.copy(
                        subjectId = newSubjectId,
                        topicName = newTopicName
                    )
                )
                questionChanged = true
            }

            val addedForQuestion = LinkedHashSet<Long>()
            val targetMicros = buildList {
                add(primaryMicro)
                secondaryMicros.forEach { sm ->
                    if (none { it.id == sm.id }) add(sm)
                }
            }
            for (targetMicro in targetMicros) {
                val pair = q.id to targetMicro.id
                if (pair !in existingLinkPairs) {
                    pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(q.id, targetMicro.id))
                    existingLinkPairs.add(pair)
                    addedForQuestion.add(targetMicro.id)
                    linksAddedCount++
                    questionChanged = true
                }
            }
            for (oldMicroId in oldReasoningLinkIds) {
                if (oldMicroId !in addedForQuestion) {
                    pyqDao.deleteQuestionMicrothemeLink(q.id, oldMicroId)
                    existingLinkPairs.remove(q.id to oldMicroId)
                    linksRemovedCount++
                    questionChanged = true
                }
            }

            if (questionChanged) {
                movedCount++
                targetCountsByMicrotheme[primaryMicro.name] =
                    (targetCountsByMicrotheme[primaryMicro.name] ?: 0) + 1
            }
        }

        return ReasoningToCsatMoveReport(
            scannedCount = scannedCount,
            movedCount = movedCount,
            skippedIncompatibleCount = skippedIncompatibleCount,
            linksRemovedCount = linksRemovedCount,
            linksAddedCount = linksAddedCount,
            targetCountsByMicrotheme = targetCountsByMicrotheme
        )
    }

    private suspend fun syncBuiltInGujaratiLabels() {
        db.withTransaction {
            MicrothemeSeedData.subjects.forEach { s ->
                syllabusDao.syncBuiltInSubjectLocalization(
                    id = s.id,
                    name = s.name,
                    gujaratiName = s.gujaratiName,
                    englishAlias = s.englishAlias
                )
            }
            MicrothemeSeedData.microthemes.forEach { m ->
                syllabusDao.syncBuiltInMicrothemeLocalization(
                    id = m.id,
                    name = m.name,
                    englishAlias = m.englishAlias
                )
            }
        }
    }

    suspend fun rolloverMissedRevisions() {
        val today = DateTimeUtils.todayIso()
        val tasks = plannerDao.getAllTasksSync()
        tasks.filter { it.isRevision && !it.isCompleted && it.dateIso < today }.forEach { missed ->
            plannerDao.upsertTask(missed.copy(dateIso = today))
        }
    }

    // --- Exams, Subjects, Topics & Microthemes (App-Wide Reactive Mutations) ---
    suspend fun saveOrRenameExam(exam: ExamEntity): Long {
        val cleanName = exam.name.trim()
        if (cleanName.isBlank()) return 0L
        val cleanShort = exam.shortCode.trim().ifBlank { cleanName.take(12).uppercase() }
        return db.withTransaction {
            val allExams = syllabusDao.getAllExamsSync()
            val oldExam = if (exam.id > 0L) allExams.find { it.id == exam.id } else null
            val nextOrder = if (exam.sortOrder > 0) exam.sortOrder else (allExams.maxOfOrNull { it.sortOrder } ?: 0) + 1
            val toSave = exam.copy(
                name = cleanName,
                shortCode = cleanShort,
                description = exam.description.trim(),
                examDateIso = exam.examDateIso.trim(),
                sortOrder = nextOrder
            )
            val savedId = syllabusDao.upsertExam(toSave)
            val finalId = if (exam.id > 0L) exam.id else savedId
            if (oldExam != null && !oldExam.name.equals(cleanName, ignoreCase = false)) {
                pyqDao.propagateExamRenameOrMove(
                    oldExamId = oldExam.id,
                    oldName = oldExam.name,
                    newExamId = finalId,
                    newExamName = cleanName,
                    newExamCategory = cleanShort
                )
                plannerDao.getAllTargetExamsSync()
                    .filter { it.name.equals(oldExam.name, ignoreCase = true) }
                    .forEach { t -> plannerDao.upsertTargetExam(t.copy(name = cleanName)) }
            }
            finalId
        }
    }

    suspend fun moveExamOrder(exam: ExamEntity, delta: Int) {
        val list = syllabusDao.getAllExamsSync().sortedWith(compareBy({ it.sortOrder }, { it.id })).toMutableList()
        val idx = list.indexOfFirst { it.id == exam.id }
        val target = idx + delta
        if (idx in list.indices && target in list.indices) {
            val tmp = list[target]
            list[target] = list[idx]
            list[idx] = tmp
            db.withTransaction {
                list.forEachIndexed { order, item ->
                    syllabusDao.upsertExam(item.copy(sortOrder = order + 1))
                }
            }
        }
    }

    /**
     * Deletes an exam for ONE stage only. Only that stage's subjects and questions are moved
     * (or detached) from the exam; the other stage keeps its links. The exam row itself is
     * removed only when neither stage still uses it, because it is one shared catalogue entry.
     */
    suspend fun deleteExam(exam: ExamEntity, moveContentToExamId: Long? = null, mainsStage: Boolean) {
        db.withTransaction {
            val target = moveContentToExamId?.takeIf { it != exam.id }?.let { syllabusDao.getExamById(it) }
            if (target != null) {
                syllabusDao.reassignSubjectExamForStage(exam.id, target.id, mainsStage)
                pyqDao.propagateExamMoveForStage(
                    oldExamId = exam.id,
                    oldName = exam.name,
                    newExamId = target.id,
                    newExamName = target.name,
                    newExamCategory = target.shortCode.ifBlank { target.name },
                    mains = mainsStage
                )
            } else {
                syllabusDao.reassignSubjectExamForStage(exam.id, null, mainsStage)
                pyqDao.clearExamIdOnQuestionsForStage(exam.id, mainsStage)
            }
            val stillUsed = syllabusDao.countSubjectsWithExam(exam.id) > 0 ||
                pyqDao.countQuestionsWithExam(exam.id) > 0
            if (!stillUsed) syllabusDao.deleteExam(exam)
        }
    }

    // --- Topics: વિષય → ટોપિક → માઇક્રોથીમ → પ્રશ્નો -------------------------------------
    /**
     * Creates or renames a topic under a subject. The topic belongs **only to the stage
     * of the subject it is filed under** (a Mains subject's id is above
     * [MAINS_SYLLABUS_ID_BASE]): no twin copy is created in the other stage, so the two
     * stages' topic trees stay fully independent. Nothing is created unless the user asks
     * for it: blanks are ignored and no default topic is ever inserted.
     */
    /**
     * A microtheme named by the user's PDFs before it exists in their catalogue. [name] is the name
     * the app will show (the PDF's Gujarati word when it has one), [englishAlias] is what the PDF
     * header calls it, and [subjectName] is the catalogue subject the PDF files it under.
     */
    data class PdfMicrothemeRequest(
        val subjectName: String,
        val name: String,
        val hindiName: String = "",
        val englishAlias: String = ""
    )

    /**
     * Makes sure every microtheme a PDF names exists in the user's catalogue, without touching the
     * ones that already do: a name already used in that subject (as name or English alias) is reused,
     * a genuinely new one is created under that subject with its Mains twin
     * (`id + MAINS_SYLLABUS_ID_BASE`, exactly like the seed does).
     *
     * The PDF's own header is the authority here — the user asked for "દરેક પ્રશ્ન તેની માઇક્રોથીમમાં",
     * and inventing a mapping onto an unrelated catalogue entry would file questions wrongly.
     * Returns only Prelims rows; callers pair them with their Mains twin by adding the base.
     */
    suspend fun ensurePdfMicrothemes(requests: List<PdfMicrothemeRequest>): List<MicrothemeEntity> =
        db.withTransaction {
            if (requests.isEmpty()) return@withTransaction emptyList()
            val subjects = syllabusDao.getAllSubjectsAnyStageSync()
            val allMicros = syllabusDao.getAllMicrothemesAnyStageSync().toMutableList()
            val usedIds = allMicros.map { it.id }.toMutableSet()
            var nextId = ((allMicros.filterNot { isMainsSyllabusId(it.id) }.maxOfOrNull { it.id } ?: 0L) + 1L)
            val result = LinkedHashMap<Long, MicrothemeEntity>()

            fun resolveSubject(name: String): SubjectEntity? {
                val target = name.trim()
                if (target.isBlank()) return null
                val prelims = subjects.filterNot { isMainsSyllabusId(it.id) }
                return prelims.firstOrNull { it.name.trim().equals(target, true) }
                    ?: prelims.firstOrNull { it.englishAlias.trim().equals(target, true) }
                    ?: prelims.firstOrNull { it.name.contains(target, true) || target.contains(it.name, true) }
            }

            for (request in requests) {
                val subject = resolveSubject(request.subjectName) ?: continue
                val wantedAlias = request.englishAlias.trim()
                val wantedName = request.name.trim()
                val existing = allMicros.firstOrNull {
                    it.subjectId == subject.id && (
                        it.name.trim().equals(wantedName, true) ||
                            (wantedAlias.isNotBlank() && it.englishAlias.trim().equals(wantedAlias, true))
                        )
                }
                if (existing != null) {
                    result[existing.id] = existing
                    continue
                }
                while (usedIds.contains(nextId) || nextId >= MAINS_SYLLABUS_ID_BASE) nextId++
                val id = nextId++
                val srNo = (allMicros.filter { it.subjectId == subject.id }.maxOfOrNull { it.srNo } ?: 0) + 1
                val row = MicrothemeEntity(
                    id = id,
                    subjectId = subject.id,
                    srNo = srNo,
                    name = wantedName,
                    historicalQuestionCount = 0,
                    isCustom = true,
                    englishAlias = wantedAlias
                )
                syllabusDao.upsertMicrotheme(row)
                allMicros.add(row)
                usedIds.add(id)
                result[id] = row

                val mainsSubject = subjects.firstOrNull { it.id == subject.id + MAINS_SYLLABUS_ID_BASE }
                val mainsId = id + MAINS_SYLLABUS_ID_BASE
                if (mainsSubject != null && !usedIds.contains(mainsId)) {
                    val twin = row.copy(id = mainsId, subjectId = mainsSubject.id, isCustom = true)
                    syllabusDao.upsertMicrotheme(twin)
                    allMicros.add(twin)
                    usedIds.add(mainsId)
                }
            }
            result.values.toList()
        }

    /** Both stages' topic rows — used by the Microthemes-PDF importer to name the topic of a question. */
    suspend fun getAllTopicsAnyStage(): List<TopicEntity> = syllabusDao.getAllTopicsAnyStageSync()

    suspend fun addOrUpdateTopic(topic: TopicEntity): Long {
        val cleanName = topic.name.trim()
        if (cleanName.isBlank() || topic.subjectId <= 0L) return 0L
        return db.withTransaction {
            val all = syllabusDao.getAllTopicsAnyStageSync()
            val siblings = all.filter { it.subjectId == topic.subjectId && it.id != topic.id }
            val resolvedId = if (topic.id > 0L) {
                topic.id
            } else if (isMainsSyllabusId(topic.subjectId)) {
                (all.filter { isMainsSyllabusId(it.id) }.maxOfOrNull { it.id }
                    ?: (MAINS_SYLLABUS_ID_BASE + 2000L)) + 1L
            } else {
                (all.filter { !isMainsSyllabusId(it.id) }.maxOfOrNull { it.id } ?: 2000L) + 1L
            }
            val order = if (topic.sortOrder > 0) topic.sortOrder else (siblings.maxOfOrNull { it.sortOrder } ?: 0) + 1
            val resolved = topic.copy(
                id = resolvedId,
                name = cleanName,
                englishAlias = topic.englishAlias.trim(),
                sortOrder = order,
                isCustom = true
            )
            syllabusDao.upsertTopic(resolved)
            resolvedId
        }
    }

    /**
     * Creates a fresh topic under [subjectId] and files the given currently
     * topic-less microthemes of that subject under it — the "ટોપિક વગરની
     * માઇક્રોથીમ" bucket's edit action, so the bucket can become a real topic
     * in one step. Stage-safe by construction: topic and microthemes all live
     * in [subjectId]'s own stage. Returns the new topic id (0 on a blank name).
     */
    suspend fun createTopicAndFileMicrothemes(
        subjectId: Long,
        name: String,
        englishAlias: String = "",
        microthemeIds: List<Long>
    ): Long {
        val topicId = addOrUpdateTopic(
            TopicEntity(
                id = 0L,
                subjectId = subjectId,
                name = name,
                sortOrder = 0,
                isCustom = true,
                englishAlias = englishAlias
            )
        )
        if (topicId <= 0L) return 0L
        microthemeIds.distinct().forEach { microId ->
            val micro = syllabusDao.getMicrothemeById(microId) ?: return@forEach
            if (micro.subjectId == subjectId && micro.topicId == null) {
                moveMicrothemeToTopic(micro, topicId)
            }
        }
        return topicId
    }

    /**
     * Moves a topic to another subject — the topic-level counterpart of
     * [moveMicrothemeToSubject]. Stage-locked: the target subject must belong to
     * the same stage as the topic's current subject (Prelims topics only into
     * Prelims subjects, Mains topics only into Mains subjects). With
     * [moveMicrothemes] the microthemes filed under the topic move with it (and,
     * with [alsoMoveLinkedPyqs], their linked content is re-subjected too);
     * without it they stay behind in the old subject at subject level.
     */
    suspend fun moveTopicToSubject(
        topic: TopicEntity,
        targetSubjectId: Long,
        moveMicrothemes: Boolean,
        alsoMoveLinkedPyqs: Boolean
    ) {
        if (targetSubjectId == topic.subjectId || targetSubjectId <= 0L) return
        if (isMainsSyllabusId(targetSubjectId) != isMainsSyllabusId(topic.subjectId)) return
        if (syllabusDao.getAllSubjectsAnyStageSync().none { it.id == targetSubjectId }) return
        val micros = syllabusDao.getMicrothemesForTopicSync(topic.id)
        db.withTransaction {
            if (!moveMicrothemes) syllabusDao.detachMicrothemesFromTopic(topic.id)
            syllabusDao.upsertTopic(topic.copy(subjectId = targetSubjectId))
        }
        if (moveMicrothemes) {
            micros.forEach { micro ->
                moveMicrothemeToSubject(micro, targetSubjectId, alsoMoveLinkedPyqs, topic.id)
            }
        }
    }

    /**
     * Deletes a topic. Its microthemes are **kept** — they simply move up to the subject level
     * (`topicId = NULL`), because a topic is only a grouping and the user's questions must never
     * disappear with it.
     */
    suspend fun deleteTopic(topic: TopicEntity) {
        db.withTransaction {
            syllabusDao.detachMicrothemesFromTopic(topic.id)
            syllabusDao.deleteTopic(topic)
        }
    }

    /** Files one microtheme under a topic (null = directly under its subject). */
    suspend fun moveMicrothemeToTopic(microtheme: MicrothemeEntity, topicId: Long?) {
        if (microtheme.topicId == topicId) return
        val target = topicId?.takeIf { it > 0L }
        if (target != null) {
            // Stage lock: a microtheme can only be filed under a topic of its own
            // subject (same stage), never under the other stage's topic copy.
            val topic = syllabusDao.getTopicById(target) ?: return
            if (topic.subjectId != microtheme.subjectId) return
        }
        syllabusDao.upsertMicrotheme(microtheme.copy(topicId = target))
    }

    /**
     * Creates or renames a subject. A NEW subject is created **only in the stage the
     * user asked for**: [mainsTarget] = true files it as a Mains subject
     * (ids >= [MAINS_SYLLABUS_ID_BASE]), otherwise as a Prelims one. No twin copy is
     * made on either side — the user's own requirement is that adding, editing or
     * deleting inside one stage (પ્રિલિમ્સ or મેઇન્સ) never changes the other stage's
     * subjects, topics, microthemes or questions. Renames stay on the row itself, so
     * they are equally stage-local.
     */
    suspend fun addOrUpdateSubject(subject: SubjectEntity, mainsTarget: Boolean = false): Long {
        val cleanName = subject.name.trim()
        if (cleanName.isBlank()) return 0L
        return db.withTransaction {
            val all = syllabusDao.getAllSubjectsAnyStageSync()
            val mainsMode = mainsTarget || isMainsSyllabusId(subject.id)
            val resolvedId = if (subject.id > 0L) {
                subject.id
            } else if (mainsMode) {
                (all.filter { isMainsSyllabusId(it.id) }.maxOfOrNull { it.id }
                    ?: (MAINS_SYLLABUS_ID_BASE + 2000L)) + 1L
            } else {
                (all.filter { !isMainsSyllabusId(it.id) }.maxOfOrNull { it.id } ?: 100L) + 1L
            }
            val nextOrder = if (subject.sortOrder > 0) subject.sortOrder else (all.maxOfOrNull { it.sortOrder } ?: 0) + 1
            val finalSubject = subject.copy(
                id = resolvedId,
                name = cleanName,
                gujaratiName = subject.gujaratiName.trim().ifBlank { cleanName },
                paperTag = subject.paperTag.trim().ifBlank { "General" },
                sortOrder = nextOrder,
                isCustom = true
            )
            upsertSubjectRow(finalSubject)
            resolvedId
        }
    }

    suspend fun moveSubjectOrder(subject: SubjectEntity, delta: Int) =
        reorderSubject(subject.id, delta = delta, visibleIds = emptyList())

    /**
     * Moves a subject one step up (delta = -1) or down (delta = +1) within the list the
     * user is actually looking at. [visibleIds] is the current, already-ordered on-screen
     * list; when an exam/year filter hides some subjects, the moved subject swaps with its
     * visible neighbour rather than with whatever happens to sit next to it globally — so
     * the button always does what the user can see. Subjects hidden by the filter keep
     * their own relative positions untouched. An empty [visibleIds] means "everything".
     */
    suspend fun reorderSubject(subjectId: Long, delta: Int, visibleIds: Collection<Long> = emptyList()) =
        reorderSubject(subjectId, delta = delta, absolutePosition = null, visibleIds = visibleIds)

    /** Drops a subject at 1-based [position] within the visible list (the "#N → jump" control). */
    suspend fun setSubjectPosition(subjectId: Long, position: Int, visibleIds: Collection<Long> = emptyList()) =
        reorderSubject(subjectId, delta = 0, absolutePosition = position, visibleIds = visibleIds)

    private suspend fun reorderSubject(
        subjectId: Long,
        delta: Int,
        absolutePosition: Int?,
        visibleIds: Collection<Long>
    ) {
        // Order within the stage the subject belongs to. Prelims (id < MAINS_SYLLABUS_ID_BASE)
        // and Mains copies are numbered separately; reading only Prelims rows made the arrows
        // and the "#N" jump silently do nothing on a Mains subject.
        val inMains = isMainsSyllabusId(subjectId)
        val all = syllabusDao.getAllSubjectsAnyStageSync()
            .filter { isMainsSyllabusId(it.id) == inMains }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
        if (all.none { it.id == subjectId }) return
        val newOrder = reorderedIds(all.map { it.id }, subjectId, delta, absolutePosition, visibleIds) ?: return
        val byId = all.associateBy { it.id }
        db.withTransaction {
            newOrder.forEachIndexed { index, id ->
                val subject = byId.getValue(id)
                if (subject.sortOrder != index + 1) upsertSubjectRow(subject.copy(sortOrder = index + 1))
            }
        }
    }

    /**
     * The one reordering rule shared by subjects and microthemes.
     *
     * [fullIds] is every row in stored order and [visibleIds] the subset the user can see
     * right now, in the order they see it. The move is applied to the visible sequence, and
     * the result is dropped back into the slots the visible rows already occupied — so rows
     * the current filter hides stay exactly where they were relative to each other. Returns
     * the new full order, or null when the move is impossible (unknown row, or a step off
     * either end of the list).
     */
    private fun reorderedIds(
        fullIds: List<Long>,
        movingId: Long,
        delta: Int,
        absolutePosition: Int?,
        visibleIds: Collection<Long>
    ): List<Long>? {
        if (movingId !in fullIds) return null
        val fullSet = fullIds.toSet()
        // Keep the caller's on-screen order; an empty list means "everything is visible".
        val visible = if (visibleIds.isEmpty()) fullIds else visibleIds.filter { it in fullSet }.distinct()
        val from = visible.indexOf(movingId)
        if (from < 0) return null
        val to = absolutePosition?.minus(1) ?: (from + delta)
        if (to !in visible.indices || to == from) return null
        val moved = visible.toMutableList().apply { add(to, removeAt(from)) }
        val visibleNow = visible.toSet()
        val newOrder = fullIds.toMutableList()
        var next = 0
        for (slot in newOrder.indices) {
            if (newOrder[slot] in visibleNow) {
                newOrder[slot] = moved[next]
                next++
            }
        }
        return newOrder
    }

    suspend fun moveSubjectToExam(subject: SubjectEntity, targetExamId: Long?, alsoMovePyqs: Boolean = true) {
        db.withTransaction {
            upsertSubjectRow(subject.copy(examId = targetExamId))
            if (alsoMovePyqs && targetExamId != null) {
                val targetExam = syllabusDao.getExamById(targetExamId)
                if (targetExam != null) {
                    pyqDao.updateQuestionsExamBySubject(
                        subjectId = subject.id,
                        examId = targetExam.id,
                        examName = targetExam.name,
                        examCategory = targetExam.shortCode.ifBlank { targetExam.name }
                    )
                }
            }
        }
    }

    suspend fun deleteSubject(subject: SubjectEntity, moveContentToSubjectId: Long? = null) {
        // Topics belong to the subject: they go with it. Their microthemes are not deleted —
        // detaching them (topicId = NULL) loses nothing, and microthemes are handled below.
        syllabusDao.getTopicsForSubjectSync(subject.id).forEach { topic ->
            syllabusDao.detachMicrothemesFromTopic(topic.id)
            syllabusDao.deleteTopic(topic)
        }
        db.withTransaction {
            // Stage lock: content can only move to a subject of the same stage.
            val targetId = moveContentToSubjectId?.takeIf {
                it != subject.id && isMainsSyllabusId(it) == isMainsSyllabusId(subject.id)
            }
            if (targetId != null) {
                syllabusDao.reassignMicrothemesSubject(subject.id, targetId)
                pyqDao.reassignQuestionsSubject(subject.id, targetId)
                pyqDao.reassignDecksSubject(subject.id, targetId)
                pyqDao.reassignCardsSubject(subject.id, targetId)
                pyqDao.reassignTasksSubject(subject.id, targetId)
                pyqDao.reassignMainsSubject(subject.id, targetId)
                pyqDao.reassignCurrentAffairsSubject(subject.id, targetId)
                pyqDao.reassignLibraryFoldersSubject(subject.id, targetId)
                pyqDao.reassignLibraryFilesSubject(subject.id, targetId)
                pyqDao.reassignOmrSubject(subject.id, targetId)
                pyqDao.reassignTimeLogsSubject(subject.id, targetId)
                pyqDao.reassignPracticeSessionsSubject(subject.id, targetId)
            } else {
                pyqDao.reassignDecksSubject(subject.id, null)
                pyqDao.reassignCardsSubject(subject.id, null)
                pyqDao.reassignTasksSubject(subject.id, null)
                pyqDao.reassignMainsSubject(subject.id, null)
                pyqDao.reassignCurrentAffairsSubject(subject.id, null)
                pyqDao.reassignLibraryFoldersSubject(subject.id, null)
                pyqDao.reassignLibraryFilesSubject(subject.id, null)
                pyqDao.reassignOmrSubject(subject.id, null)
                pyqDao.reassignTimeLogsSubject(subject.id, null)
                pyqDao.reassignPracticeSessionsSubject(subject.id, null)
            }
            syllabusDao.deleteSubject(subject)
        }
        // Deleting a bundled (seed) subject must be permanent: the startup seed
        // backfill (ensureBundledSubjects) re-inserts any missing bundled
        // subject, so a plain delete used to resurrect on the next launch or
        // app update. Record a tombstone the backfill respects.
        if (MicrothemeSeedData.subjects.any { it.id == subject.id }) {
            val current = preferencesRepository.preferencesFlow.first().deletedBundledSubjectIdSet()
            preferencesRepository.updateDeletedBundledSubjectIds(current + subject.id)
        }
    }

    /**
     * Edits must UPDATE the row in place — never INSERT..REPLACE: Room's REPLACE
     * deletes the old row first and the ON DELETE CASCADE on
     * question_microtheme_links silently wiped every linked question (the
     * "rename a microtheme and its questions disappear" bug). A subject change
     * made in the edit dialog also carries the linked content along, so the
     * questions' own info follows the microtheme across the whole app.
     */
    suspend fun updateMicrotheme(microtheme: MicrothemeEntity) {
        db.withTransaction {
            val existing = syllabusDao.getMicrothemeById(microtheme.id)
            // Stage lock: an edit can never move the row to the other stage's
            // subject (Prelims <-> Mains subjects are separate worlds).
            val safe = if (existing != null &&
                isMainsSyllabusId(existing.subjectId) != isMainsSyllabusId(microtheme.subjectId)
            ) {
                microtheme.copy(subjectId = existing.subjectId)
            } else {
                microtheme
            }
            upsertMicrothemeRow(safe.copy(isCustom = true))
            if (existing != null && existing.subjectId != safe.subjectId) {
                reassignLinkedContentToSubject(microtheme.id, safe.subjectId)
            }
        }
    }

    /** Keeps every subject+microtheme-keyed row in step with the microtheme's subject. */
    private suspend fun reassignLinkedContentToSubject(microthemeId: Long, subjectId: Long) {
        pyqDao.reassignSubjectForMicrothemeQuestions(microthemeId, subjectId)
        pyqDao.reassignSubjectForDecksOfMicrotheme(microthemeId, subjectId)
        pyqDao.reassignSubjectForCardsOfMicrotheme(microthemeId, subjectId)
        pyqDao.reassignSubjectForTasksOfMicrotheme(microthemeId, subjectId)
        pyqDao.reassignSubjectForCurrentAffairsOfMicrotheme(microthemeId, subjectId)
        pyqDao.reassignSubjectForLibraryFilesOfMicrotheme(microthemeId, subjectId)
        pyqDao.reassignSubjectForPracticeSessionsOfMicrotheme(microthemeId, subjectId)
    }

    // Safe edit-path upserts: UPDATE first, INSERT only when the row is new —
    // REPLACE on an existing row would cascade its children away (see
    // SyllabusDao.updateSubject / updateMicrotheme).
    private suspend fun upsertSubjectRow(subject: SubjectEntity): Long =
        if (syllabusDao.updateSubject(subject) > 0) subject.id else syllabusDao.upsertSubject(subject)

    private suspend fun upsertMicrothemeRow(microtheme: MicrothemeEntity): Long =
        if (syllabusDao.updateMicrotheme(microtheme) > 0) microtheme.id else syllabusDao.upsertMicrotheme(microtheme)

    /**
     * Moves a microtheme one step up (delta = -1) or down (delta = +1). Microthemes are
     * numbered per subject, so the move always stays inside the microtheme's own subject
     * and only that subject's [MicrothemeEntity.srNo] values are renumbered 1..N.
     * [visibleIds] behaves exactly as in [reorderSubject].
     */
    suspend fun reorderMicrotheme(microthemeId: Long, delta: Int, visibleIds: Collection<Long> = emptyList()) =
        reorderMicrotheme(microthemeId, delta = delta, absolutePosition = null, visibleIds = visibleIds)

    /** Drops a microtheme at 1-based [position] within its own subject's list. */
    suspend fun setMicrothemePosition(microthemeId: Long, position: Int, visibleIds: Collection<Long> = emptyList()) =
        reorderMicrotheme(microthemeId, delta = 0, absolutePosition = position, visibleIds = visibleIds)

    private suspend fun reorderMicrotheme(
        microthemeId: Long,
        delta: Int,
        absolutePosition: Int?,
        visibleIds: Collection<Long>
    ) {
        val all = syllabusDao.getAllMicrothemesAnyStageSync()
        val subjectId = all.firstOrNull { it.id == microthemeId }?.subjectId ?: return
        val siblings = all.filter { it.subjectId == subjectId }.sortedWith(compareBy({ it.srNo }, { it.id }))
        val newOrder = reorderedIds(siblings.map { it.id }, microthemeId, delta, absolutePosition, visibleIds) ?: return
        val byId = siblings.associateBy { it.id }
        db.withTransaction {
            newOrder.forEachIndexed { index, id ->
                val microtheme = byId.getValue(id)
                if (microtheme.srNo != index + 1) upsertMicrothemeRow(microtheme.copy(srNo = index + 1))
            }
        }
    }

    suspend fun addCustomMicrotheme(
        subjectId: Long,
        name: String,
        historicalCount: Int = 0,
        notes: String = "",
        /** File the new microtheme under this topic of the same subject (null = subject level). */
        topicId: Long? = null
    ): Long {
        // Prelims and Mains copies share the tables; each stage gets its own id range.
        // The new row belongs only to the stage of [subjectId] — no twin is created in
        // the other stage, so a stage's catalogue changes never leak across stages.
        val all = syllabusDao.getAllMicrothemesAnyStageSync()
        val existing = all.filter { it.subjectId == subjectId }
        val nextSr = (existing.maxOfOrNull { it.srNo } ?: 0) + 1
        val nextId = if (isMainsSyllabusId(subjectId)) {
            (all.filter { isMainsSyllabusId(it.id) }.maxOfOrNull { it.id } ?: (MAINS_SYLLABUS_ID_BASE + 2000L)) + 1L
        } else {
            (all.filter { !isMainsSyllabusId(it.id) }.maxOfOrNull { it.id } ?: 2000L) + 1L
        }
        // Stage/topic lock: the filing topic must belong to this very subject.
        val safeTopicId = topicId?.takeIf { tid ->
            tid > 0L && syllabusDao.getTopicsForSubjectSync(subjectId).any { it.id == tid }
        }
        val created = MicrothemeEntity(
            id = nextId,
            subjectId = subjectId,
            srNo = nextSr,
            name = name.trim(),
            historicalQuestionCount = historicalCount.coerceAtLeast(0),
            notes = notes.trim(),
            isCustom = true,
            topicId = safeTopicId
        )
        return syllabusDao.upsertMicrotheme(created)
    }

    suspend fun moveMicrothemeToSubject(
        microtheme: MicrothemeEntity,
        targetSubjectId: Long,
        alsoMoveLinkedPyqs: Boolean = true,
        /** Topic of the target subject to file under (null = subject level). */
        targetTopicId: Long? = null
    ) {
        if (microtheme.subjectId == targetSubjectId) return
        // Stage lock: a microtheme can only move between subjects of the same
        // stage — never from a Prelims subject into a Mains one (or back).
        if (isMainsSyllabusId(targetSubjectId) != isMainsSyllabusId(microtheme.subjectId)) return
        db.withTransaction {
            val targetSr = (syllabusDao.getAllMicrothemesAnyStageSync()
                .filter { it.subjectId == targetSubjectId }
                .maxOfOrNull { it.srNo } ?: 0) + 1
            // The user picks the filing topic inside the target subject (null =
            // subject level). Validate it really belongs to that subject — a topic
            // from any other subject/stage is dropped to subject level.
            val safeTopicId = targetTopicId?.takeIf { tid ->
                tid > 0L && syllabusDao.getTopicsForSubjectSync(targetSubjectId).any { it.id == tid }
            }
            upsertMicrothemeRow(
                microtheme.copy(subjectId = targetSubjectId, srNo = targetSr, topicId = safeTopicId)
            )
            if (alsoMoveLinkedPyqs) {
                reassignLinkedContentToSubject(microtheme.id, targetSubjectId)
            }
        }
    }

    suspend fun transferMicrothemeLinks(
        fromMicroId: Long,
        toMicroId: Long,
        removeFromSource: Boolean
    ) {
        if (fromMicroId == toMicroId) return
        // Stage lock: links can only move between microthemes of the same stage.
        val fromMicro = syllabusDao.getMicrothemeById(fromMicroId) ?: return
        val toMicro = syllabusDao.getMicrothemeById(toMicroId) ?: return
        if (isMainsSyllabusId(fromMicro.subjectId) != isMainsSyllabusId(toMicro.subjectId)) return
        db.withTransaction {
            val links = pyqDao.getLinksForMicrothemeSync(fromMicroId)
            links.forEach { link ->
                pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(link.questionId, toMicroId))
            }
            if (removeFromSource) {
                pyqDao.deleteAllLinksForMicrotheme(fromMicroId)
                pyqDao.reassignDecksMicrotheme(fromMicroId, toMicroId)
                pyqDao.reassignCardsMicrotheme(fromMicroId, toMicroId)
                pyqDao.reassignTasksMicrotheme(fromMicroId, toMicroId)
                pyqDao.reassignCurrentAffairsMicrotheme(fromMicroId, toMicroId)
                pyqDao.reassignLibraryFilesMicrotheme(fromMicroId, toMicroId)
                pyqDao.reassignPracticeSessionsMicrotheme(fromMicroId, toMicroId)
            }
        }
    }

    suspend fun deleteMicrotheme(microtheme: MicrothemeEntity, moveLinksToMicroId: Long? = null) {
        db.withTransaction {
            val requestedTargetId = moveLinksToMicroId?.takeIf { it != microtheme.id }
            // Stage lock: transferred links must stay inside the same stage.
            val targetId = requestedTargetId?.takeIf { candidate ->
                val target = syllabusDao.getMicrothemeById(candidate)
                target != null &&
                    isMainsSyllabusId(target.subjectId) == isMainsSyllabusId(microtheme.subjectId)
            }
            if (targetId != null) {
                val links = pyqDao.getLinksForMicrothemeSync(microtheme.id)
                links.forEach { link ->
                    pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(link.questionId, targetId))
                }
                pyqDao.reassignDecksMicrotheme(microtheme.id, targetId)
                pyqDao.reassignCardsMicrotheme(microtheme.id, targetId)
                pyqDao.reassignTasksMicrotheme(microtheme.id, targetId)
                pyqDao.reassignCurrentAffairsMicrotheme(microtheme.id, targetId)
                pyqDao.reassignLibraryFilesMicrotheme(microtheme.id, targetId)
                pyqDao.reassignPracticeSessionsMicrotheme(microtheme.id, targetId)
            } else {
                pyqDao.reassignDecksMicrotheme(microtheme.id, null)
                pyqDao.reassignCardsMicrotheme(microtheme.id, null)
                pyqDao.reassignTasksMicrotheme(microtheme.id, null)
                pyqDao.reassignCurrentAffairsMicrotheme(microtheme.id, null)
                pyqDao.reassignLibraryFilesMicrotheme(microtheme.id, null)
                pyqDao.reassignPracticeSessionsMicrotheme(microtheme.id, null)
            }
            syllabusDao.deleteMicrotheme(microtheme)
        }
    }

    // --- Flashcards & Leitner Spaced Repetition ---
    suspend fun getAllDecksSync(): List<FlashcardDeckEntity> = flashcardDao.getAllDecksSync()

    suspend fun createOrGetDeckByTitle(
        title: String,
        subjectId: Long? = null,
        microthemeId: Long? = null,
        categoryType: String = "IMPORTED"
    ): Long {
        val cleanTitle = title.trim().ifBlank { "Imported Flashcards" }
        val existing = flashcardDao.getAllDecksSync().find { it.title.equals(cleanTitle, ignoreCase = true) }
        if (existing != null) return existing.id
        return flashcardDao.upsertDeck(
            FlashcardDeckEntity(
                title = cleanTitle,
                description = "કસ્ટમ ફ્લેશકાર્ડ ડેક",
                subjectId = subjectId,
                microthemeId = microthemeId,
                categoryType = categoryType,
                isImportedDeck = true
            )
        )
    }

    val questionAnnotationsFlow: Flow<List<QuestionAnnotationEntity>> = questionAnnotationDao.observeAll().resilient(tag = "questionAnnotationsFlow")

    suspend fun upsertQuestionAnnotation(annotation: QuestionAnnotationEntity) =
        questionAnnotationDao.upsert(annotation)

    suspend fun clearQuestionAnnotation(questionId: Long) = questionAnnotationDao.delete(questionId)

    suspend fun upsertDeck(deck: FlashcardDeckEntity): Long = flashcardDao.upsertDeck(deck)

    suspend fun ensureCoreSubjectLeitnerDecks(): Int {
        val subjects = syllabusDao.getAllSubjectsSync()
        val existingDecks = flashcardDao.getAllDecksSync()
        var created = 0
        db.withTransaction {
            subjects.forEach { subj ->
                val alreadyExists = existingDecks.any { it.subjectId == subj.id && it.microthemeId == null }
                if (!alreadyExists) {
                    val label = subj.gujaratiName.ifBlank { subj.name }
                    flashcardDao.upsertDeck(
                        FlashcardDeckEntity(
                            title = label,
                            description = "${subj.paperTag} • Leitner 5-Box સ્પેસ્ડ રિપીટિશન",
                            subjectId = subj.id,
                            boxColorHex = subj.colorHex,
                            cardColorHex = subj.colorHex,
                            categoryType = "SUBJECT"
                        )
                    )
                    created++
                }
            }
        }
        return created
    }

    suspend fun createFlashcardForMicrotheme(
        subjectId: Long,
        microthemeId: Long?,
        frontText: String,
        backText: String,
        notes: String = "",
        cardType: String = "CONCEPT_BASED"
    ): Long {
        val subj = syllabusDao.getSubjectById(subjectId)
        val deckTitle = subj?.gujaratiName?.ifBlank { subj.name } ?: "UPSC Leitner Deck"
        val deckId = db.withTransaction {
            val existing = flashcardDao.getAllDecksSync().find { it.subjectId == subjectId && it.microthemeId == null }
                ?: flashcardDao.getAllDecksSync().find { it.title.equals(deckTitle, ignoreCase = true) }
            existing?.id ?: flashcardDao.upsertDeck(
                FlashcardDeckEntity(
                    title = deckTitle,
                    description = "${subj?.paperTag.orEmpty()} • Leitner 5-Box",
                    subjectId = subjectId,
                    boxColorHex = subj?.colorHex ?: "#7438D1",
                    cardColorHex = subj?.colorHex ?: "#9255F5",
                    categoryType = "SUBJECT"
                )
            )
        }
        return flashcardDao.upsertCard(
            FlashcardEntity(
                deckId = deckId,
                subjectId = subjectId,
                microthemeId = microthemeId,
                frontText = frontText.trim(),
                backText = backText.trim(),
                notes = notes.trim(),
                cardType = cardType,
                leitnerBox = 1,
                nextReviewEpochDay = DateTimeUtils.currentEpochDay()
            )
        )
    }

    suspend fun deleteDeck(deck: FlashcardDeckEntity) = flashcardDao.deleteDeck(deck)

    suspend fun upsertCard(card: FlashcardEntity): Long = flashcardDao.upsertCard(card)

    suspend fun insertBulkCards(cards: List<FlashcardEntity>) = flashcardDao.insertCards(cards)

    suspend fun deleteCard(card: FlashcardEntity) = flashcardDao.deleteCard(card)

    suspend fun reviewFlashcard(
        card: FlashcardEntity,
        outcome: String // KNOWN, NEED_PRACTICE, DIFFICULT
    ): Pair<FlashcardEntity, FlashcardReviewHistoryEntity> {
        val intervals = preferencesFlow.first().parsedRevisionIntervals()
        val oldBox = card.leitnerBox
        val newBox = when (outcome) {
            "KNOWN" -> (oldBox + 1).coerceAtMost(5)
            "NEED_PRACTICE" -> oldBox.coerceIn(1, 5)
            else -> 1 // DIFFICULT resets to Box 1
        }
        val intervalIndex = (newBox - 1).coerceIn(0, intervals.lastIndex)
        val intervalDays = when (outcome) {
            "DIFFICULT" -> 1
            "NEED_PRACTICE" -> intervals.firstOrNull() ?: 1
            else -> intervals[intervalIndex]
        }
        val nextEpoch = DateTimeUtils.currentEpochDay() + intervalDays
        val updated = card.copy(
            leitnerBox = newBox,
            status = outcome,
            intervalDays = intervalDays,
            nextReviewEpochDay = nextEpoch,
            lastReviewedAt = System.currentTimeMillis(),
            reviewCount = card.reviewCount + 1,
            correctCount = card.correctCount + if (outcome == "KNOWN") 1 else 0
        )
        flashcardDao.upsertCard(updated)
        val history = FlashcardReviewHistoryEntity(
            cardId = card.id,
            deckId = card.deckId,
            previousBox = oldBox,
            newBox = newBox,
            outcome = outcome
        )
        val histId = flashcardDao.insertReviewHistory(history)
        logStudyActivity(DateTimeUtils.todayIso(), card.subjectId, "FLASHCARD", 1)
        return updated to history.copy(id = histId)
    }

    suspend fun restoreCardState(card: FlashcardEntity) {
        flashcardDao.upsertCard(card)
    }

    suspend fun toggleCardForgotten(card: FlashcardEntity) {
        flashcardDao.upsertCard(card.copy(isForgotten = !card.isForgotten))
    }

    suspend fun linkCardToDeck(card: FlashcardEntity, extraDeckId: Long) {
        if (card.deckId == extraDeckId) return
        val existing = card.linkedDeckIdsCsv.split(",")
            .mapNotNull { it.trim().toLongOrNull() }
            .toMutableSet()
        existing.add(extraDeckId)
        flashcardDao.upsertCard(card.copy(linkedDeckIdsCsv = existing.sorted().joinToString(",")))
    }

    suspend fun unlinkCardFromDeck(card: FlashcardEntity, deckIdToRemove: Long) {
        val updated = card.linkedDeckIdsCsv.split(",")
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { it != deckIdToRemove }
            .joinToString(",")
        flashcardDao.upsertCard(card.copy(linkedDeckIdsCsv = updated))
    }

    suspend fun importValidatedFlashcards(
        cards: List<FlashcardEntity>,
        sourceSummary: String,
        extractionMode: String,
        totalDetected: Int,
        requiringReview: Int,
        failedPagesCsv: String
    ): PyqImportReportEntity {
        val existingCards = flashcardDao.getAllCardsSync()
        val existingKeys = existingCards.map {
            (it.frontText.trim().lowercase() + "|" + it.backText.trim().lowercase())
        }.toMutableSet()

        var duplicateCount = 0
        var importedCount = 0
        db.withTransaction {
            cards.forEach { card ->
                val key = card.frontText.trim().lowercase() + "|" + card.backText.trim().lowercase()
                if (key in existingKeys) {
                    duplicateCount++
                } else {
                    existingKeys.add(key)
                    flashcardDao.upsertCard(card)
                    importedCount++
                }
            }
        }
        val report = PyqImportReportEntity(
            sourcePdfName = sourceSummary,
            totalDetected = totalDetected,
            successfullyExtracted = cards.size,
            requiringReview = requiringReview,
            failedPagesCsv = failedPagesCsv,
            duplicateCount = duplicateCount,
            importedCount = importedCount,
            importTarget = "FLASHCARD",
            extractionMode = extractionMode
        )
        val reportId = pyqDao.insertImportReport(report)
        return report.copy(id = reportId)
    }

    // --- Import Jobs (Background Pause / Resume / Crash Recovery) ---
    suspend fun upsertImportJob(job: ImportJobEntity): Long = importJobDao.upsertJob(job.copy(updatedAt = System.currentTimeMillis()))

    suspend fun getLatestRecoverableImportJob(target: String): ImportJobEntity? = importJobDao.getLatestRecoverableJob(target)

    suspend fun deleteImportJob(job: ImportJobEntity) = importJobDao.deleteJob(job)

    // --- Study Planner & Revisions ---
    suspend fun hasTaskOverlap(
        dateIso: String,
        startMinutes: Int,
        durationMinutes: Int,
        excludeTaskId: Long = 0L
    ): Boolean {
        val endMinutes = startMinutes + durationMinutes
        return plannerDao.getAllTasksSync().any { existing ->
            existing.id != excludeTaskId &&
                existing.dateIso == dateIso &&
                !existing.isCompleted &&
                startMinutes < (existing.startTimeMinutes + existing.durationMinutes) &&
                endMinutes > existing.startTimeMinutes
        }
    }

    suspend fun upsertTask(task: StudyTaskEntity, createAutoRevisions: Boolean = false): Long {
        val isNew = task.id == 0L
        val id = plannerDao.upsertTask(task)
        if (isNew && createAutoRevisions && !task.isRevision) {
            scheduleAutomaticRevisions(
                titlePrefix = task.title,
                subjectId = task.subjectId,
                microthemeId = task.microthemeId,
                baseDateIso = task.dateIso,
                parentId = id
            )
        }
        return id
    }

    suspend fun scheduleAutomaticRevisions(
        titlePrefix: String,
        subjectId: Long?,
        microthemeId: Long?,
        baseDateIso: String,
        parentId: Long? = null
    ) {
        val intervals = preferencesFlow.first().parsedRevisionIntervals()
        val revisionTasks = intervals.mapIndexed { idx, dayOffset ->
            StudyTaskEntity(
                title = "પુનરાવર્તન (+$dayOffset દિવસ): $titlePrefix",
                description = "આપોઆપ રિવિઝન રિમાઇન્ડર (Stage ${idx + 1})",
                subjectId = subjectId,
                microthemeId = microthemeId,
                dateIso = DateTimeUtils.addDaysToIso(baseDateIso, dayOffset),
                startTimeMinutes = 9 * 60 + idx * 15,
                durationMinutes = 30,
                priority = "NORMAL",
                isCompleted = false,
                isRevision = true,
                revisionStageDay = dayOffset,
                parentTopicOrTaskId = parentId,
                allowOverlap = true
            )
        }
        plannerDao.insertTasks(revisionTasks)
    }

    suspend fun toggleTaskCompleted(task: StudyTaskEntity) {
        val nowComplete = !task.isCompleted
        plannerDao.upsertTask(task.copy(isCompleted = nowComplete))
        if (nowComplete) {
            logStudyActivity(
                dateIso = DateTimeUtils.todayIso(),
                subjectId = task.subjectId,
                activityType = if (task.isRevision) "REVISION" else "STUDY",
                durationMinutes = task.durationMinutes.coerceAtLeast(15)
            )
        }
    }

    suspend fun deleteTask(task: StudyTaskEntity) = plannerDao.deleteTask(task)

    suspend fun upsertTargetExam(exam: TargetExamEntity): Long = plannerDao.upsertTargetExam(exam)

    suspend fun deleteTargetExam(exam: TargetExamEntity) = plannerDao.deleteTargetExam(exam)

    // --- 3D Task Board (steps + cards) -------------------------------------------------

    /**
     * Ensures the board always has at least the four default steps (TO-DO, PROGRESS, DONE,
     * BLOCKER). Idempotent — runs on a v22 database that was upgraded by
     * [DatabaseMigrations.MIGRATION_22_23] as well as after restoring an older backup that
     * predates the board tables.
     */
    /**
     * Creates the four default steps on a board that has none, and re-tapes steps that still wear a
     * colour the sticky-note palette retired. The re-tape only matches untouched system steps, so it
     * is safe to run on every start: once the board is current nothing matches any more.
     */
    suspend fun ensureTaskBoardSeeded(): Int = db.withTransaction {
        val inserted = if (taskBoardDao.getColumnCount() > 0) 0 else {
            DEFAULT_TASK_COLUMNS.forEachIndexed { index, spec ->
                taskBoardDao.upsertColumn(
                    TaskColumnEntity(
                        name = spec.name,
                        accentColorHex = spec.accentColorHex,
                        sortOrder = index,
                        isSystem = true
                    )
                )
            }
            DEFAULT_TASK_COLUMNS.size
        }
        reTapeLegacyTaskSteps()
        inserted
    }

    /** Moves untouched default steps onto the reference photo's tape colours. Returns how many moved. */
    suspend fun reTapeLegacyTaskSteps(): Int {
        var changed = 0
        taskBoardDao.getAllColumnsSync().forEach { column ->
            val next = reTapedStepColorHex(column.accentColorHex, column.isSystem)
            if (next != column.accentColorHex) {
                taskBoardDao.upsertColumn(column.copy(accentColorHex = next))
                changed++
            }
        }
        return changed
    }

    /**
     * Re-colours the notes that still wear a swatch the sticky palette dropped (old violet/cyan
     * chips), nearest hue first, while keeping one colour per note inside a step. Cards the user
     * painted with a palette colour are never touched, so this is safe to offer as an explicit tap.
     */
    suspend fun restyleLegacyTaskCards(): Int = db.withTransaction {
        val plan = stickyRestylePlan(taskBoardDao.getAllCardsSync())
        if (plan.isEmpty()) return@withTransaction 0
        val now = System.currentTimeMillis()
        plan.forEach { (cardId, colorHex) ->
            taskBoardDao.getCardByIdSync(cardId)?.let { card ->
                taskBoardDao.upsertCard(card.copy(colorHex = colorHex, updatedAt = now))
            }
        }
        plan.size
    }

    suspend fun getAllTaskColumnsSync(): List<TaskColumnEntity> = taskBoardDao.getAllColumnsSync()

    suspend fun getAllTaskCardsSync(): List<TaskCardEntity> = taskBoardDao.getAllCardsSync()

    suspend fun addTaskColumn(name: String, accentColorHex: String? = null): TaskColumnEntity {
        val columns = taskBoardDao.getAllColumnsSync()
        val column = TaskColumnEntity(
            name = name.trim().ifBlank { "નવું સ્ટેપ" },
            accentColorHex = accentColorHex?.takeIf { it.isNotBlank() }
                ?: TASK_COLUMN_PALETTE[columns.size % TASK_COLUMN_PALETTE.size],
            sortOrder = nextColumnSortOrder(columns),
            isSystem = false
        )
        val id = taskBoardDao.upsertColumn(column)
        return column.copy(id = id)
    }

    suspend fun renameTaskColumn(columnId: Long, name: String, accentColorHex: String? = null) {
        val existing = taskBoardDao.getColumnByIdSync(columnId) ?: return
        taskBoardDao.upsertColumn(
            existing.copy(
                name = name.trim().ifBlank { existing.name },
                accentColorHex = accentColorHex?.takeIf { it.isNotBlank() } ?: existing.accentColorHex
            )
        )
    }

    suspend fun setTaskColumnArchived(columnId: Long, archived: Boolean) {
        val existing = taskBoardDao.getColumnByIdSync(columnId) ?: return
        taskBoardDao.upsertColumn(existing.copy(isArchived = archived))
    }

    /** Persists a new step order produced by [moveColumn]. */
    suspend fun saveTaskColumnOrder(columns: List<TaskColumnEntity>) {
        columns.forEach { taskBoardDao.upsertColumn(it) }
    }

    /**
     * Deletes a step. Its cards are NOT destroyed: they are re-filed into the left-most
     * remaining step (the board's first column) so a mis-tap never loses study work.
     */
    suspend fun deleteTaskColumn(columnId: Long) = db.withTransaction {
        val columns = taskBoardDao.getAllColumnsSync().sortedBy { it.sortOrder }
        if (columns.size <= 1) return@withTransaction // never leave the board without a step
        val victim = columns.firstOrNull { it.id == columnId } ?: return@withTransaction
        val survivor = columns.firstOrNull { it.id != columnId } ?: return@withTransaction
        val now = System.currentTimeMillis()
        val survivorCards = taskBoardDao.getCardsForColumnSync(survivor.id)
        val movedCards = taskBoardDao.getCardsForColumnSync(columnId)
            .sortedBy { it.sortOrder }
            .mapIndexed { index, card ->
                card.copy(
                    columnId = survivor.id,
                    sortOrder = survivorCards.size + index,
                    updatedAt = now
                )
            }
        taskBoardDao.insertCards(movedCards)
        taskBoardDao.deleteCardsForColumn(columnId)
        taskBoardDao.deleteColumn(victim)
        // Close the sortOrder gap so future inserts stay dense.
        columns.filter { it.id != columnId }.forEachIndexed { index, column ->
            if (column.sortOrder != index) taskBoardDao.upsertColumn(column.copy(sortOrder = index))
        }
    }

    /**
     * Adds a card to [columnId]. Colour is picked so neighbouring cards never wear the same
     * shade, which is what makes the reference board read as a stack of differently-coloured
     * 3D cards.
     */
    suspend fun addTaskCard(
        columnId: Long,
        title: String,
        notes: String = "",
        tag: String = "",
        subjectId: Long? = null,
        colorHex: String? = null,
        dueDateIso: String? = null,
        dueTimeMinutes: Int = -1,
        priority: String = "NORMAL"
    ): TaskCardEntity {
        val columns = taskBoardDao.getAllColumnsSync()
        val column = columns.firstOrNull { it.id == columnId }
            ?: columns.minByOrNull { it.sortOrder }
            ?: addTaskColumn(DEFAULT_TASK_COLUMNS.first().name, DEFAULT_TASK_COLUMNS.first().accentColorHex)
        val cards = taskBoardDao.getAllCardsSync()
        val inColumn = cardsForColumn(cards, column.id)
        val now = System.currentTimeMillis()
        val card = TaskCardEntity(
            columnId = column.id,
            title = title.trim().ifBlank { "નવું કામ" },
            notes = notes,
            tag = tag.trim(),
            colorHex = colorHex?.takeIf { it.isNotBlank() }
                ?: nextTaskCardColor(inColumn.map { it.colorHex }),
            subjectId = subjectId,
            dueDateIso = dueDateIso,
            dueTimeMinutes = dueTimeMinutes,
            priority = priority,
            sortOrder = inColumn.size,
            createdAt = now,
            updatedAt = now,
            completedAt = if (isDoneColumn(column)) now else null
        )
        val id = taskBoardDao.upsertCard(card)
        return card.copy(id = id)
    }

    suspend fun updateTaskCard(card: TaskCardEntity): Long {
        val stored = taskBoardDao.getCardByIdSync(card.id)
        val column = taskBoardDao.getColumnByIdSync(card.columnId)
        val now = System.currentTimeMillis()
        // Landing in a "done" step stamps completedAt once; leaving it clears the stamp.
        val completedAt = if (isDoneColumn(column)) (card.completedAt ?: now) else null
        // Editing the step from the card sheet is a move: the card joins the bottom of the new
        // step (and the step it leaves closes its gap) instead of keeping a stale position.
        val changedStep = stored != null && stored.columnId != card.columnId
        val targetOrder = if (changedStep) {
            cardsForColumn(taskBoardDao.getAllCardsSync(), card.columnId)
                .filterNot { it.id == card.id }
                .size
        } else {
            card.sortOrder
        }
        val id = taskBoardDao.upsertCard(
            card.copy(
                title = card.title.trim().ifBlank { "નવું કામ" },
                progressPercent = card.progressPercent.coerceIn(0, 100),
                sortOrder = targetOrder,
                completedAt = completedAt,
                updatedAt = now
            )
        )
        if (changedStep && stored != null) {
            val leftColumnId = stored.columnId
            cardsForColumn(taskBoardDao.getAllCardsSync(), leftColumnId)
                .filterNot { it.id == card.id }
                .forEachIndexed { index, remaining ->
                    if (remaining.sortOrder != index) {
                        taskBoardDao.upsertCard(remaining.copy(sortOrder = index))
                    }
                }
        }
        return id
    }

    suspend fun setTaskCardColor(cardId: Long, colorHex: String) {
        val existing = taskBoardDao.getCardByIdSync(cardId) ?: return
        taskBoardDao.upsertCard(existing.copy(colorHex = colorHex, updatedAt = System.currentTimeMillis()))
    }

    suspend fun toggleTaskCardPinned(cardId: Long) {
        val existing = taskBoardDao.getCardByIdSync(cardId) ?: return
        taskBoardDao.upsertCard(existing.copy(isPinned = !existing.isPinned, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteTaskCard(cardId: Long) = taskBoardDao.deleteCardById(cardId)

    /** Undo support: re-inserts a deleted card (its id survives, so ordering comes back too). */
    suspend fun restoreTaskCard(card: TaskCardEntity) = taskBoardDao.upsertCard(card)

    /**
     * Long-press drag/drop entry point: files [cardId] under [targetColumnId] at [targetIndex],
     * persists the whole board ordering the move touches, and stamps completedAt when the card
     * lands in a "done" step (cleared when it leaves one).
     */
    suspend fun moveTaskCard(
        cardId: Long,
        targetColumnId: Long,
        targetIndex: Int,
        adoptColumnColor: Boolean = false
    ): List<TaskCardEntity> = db.withTransaction {
        val columns = taskBoardDao.getAllColumnsSync()
        val cards = taskBoardDao.getAllCardsSync()
        if (columns.none { it.id == targetColumnId }) return@withTransaction cards
        val reordered = moveCardToColumn(
            allCards = cards,
            columns = columns,
            cardId = cardId,
            targetColumnId = targetColumnId,
            targetIndex = targetIndex,
            adoptColumnColor = adoptColumnColor
        )
        val targetColumn = columns.firstOrNull { it.id == targetColumnId }
        val persisted = reordered.map { card ->
            val original = cards.firstOrNull { it.id == card.id } ?: card
            if (card.id == cardId) {
                card.copy(
                    completedAt = if (isDoneColumn(targetColumn)) (original.completedAt ?: System.currentTimeMillis()) else null,
                    updatedAt = System.currentTimeMillis()
                )
            } else if (original.sortOrder != card.sortOrder || original.columnId != card.columnId) {
                card.copy(updatedAt = System.currentTimeMillis())
            } else {
                card
            }
        }
        taskBoardDao.insertCards(persisted)
        persisted
    }

    /** Restores the four default steps without touching the user's own steps or any card. */
    suspend fun resetTaskBoardDefaults() = db.withTransaction {
        val present = taskBoardDao.getAllColumnsSync().map { it.name.trim().uppercase() }.toSet()
        var added = 0
        DEFAULT_TASK_COLUMNS.forEachIndexed { index, spec ->
            if (spec.name.uppercase() !in present) {
                taskBoardDao.upsertColumn(
                    TaskColumnEntity(
                        name = spec.name,
                        accentColorHex = spec.accentColorHex,
                        sortOrder = 1000 + index,
                        isSystem = true
                    )
                )
                added++
            }
        }
        added
    }

    // --- PYQ Bank, PDF Import & Linking ---

    /**
     * Loads the complete bank through bounded Room queries. Besides avoiding CursorWindow
     * failures, this keeps import duplicate checks and JSON backup/export lossless when a
     * large bank exceeds one Android cursor window.
     */
    suspend fun getAllQuestionsSync(): List<PyqQuestionEntity> {
        val questions = ArrayList<PyqQuestionEntity>()
        var offset = 0
        while (true) {
            val page = pyqDao.getQuestionPageSync(PYQ_QUERY_PAGE_SIZE, offset)
            questions.addAll(page)
            if (page.size < PYQ_QUERY_PAGE_SIZE) return questions
            offset += page.size
        }
    }

    fun computeQuestionHash(questionText: String, optionA: String, optionB: String): String =
        QuestionHashes.compute(questionText, optionA, optionB)

    /**
     * Makes sure every microtheme id in [mainsMicroIds] has a real Mains row: a Prelims
     * row without its Mains copy (id + [MAINS_SYLLABUS_ID_BASE]) gets one, copied with
     * fresh progress and its Mains subject/topic ids — exactly like the one-time stage
     * copy. Idempotent, and it never touches rows that already exist.
     */
    private suspend fun ensureMainsMicrothemeTwins(mainsMicroIds: Collection<Long>) {
        if (mainsMicroIds.isEmpty()) return
        db.withTransaction {
            val all = syllabusDao.getAllMicrothemesAnyStageSync()
            val byId = all.associateBy { it.id }
            val existingIds = all.mapTo(HashSet()) { it.id }
            val subjects = syllabusDao.getAllSubjectsAnyStageSync().associateBy { it.id }
            val topics = syllabusDao.getAllTopicsAnyStageSync().associateBy { it.id }
            mainsMicroIds.forEach { mainsId ->
                if (mainsId in existingIds) return@forEach
                val prelimsId = mainsId - MAINS_SYLLABUS_ID_BASE
                val prelims = byId[prelimsId] ?: return@forEach
                val mainsSubjectId = prelims.subjectId.takeIf { !isMainsSyllabusId(it) }
                    ?.plus(MAINS_SYLLABUS_ID_BASE) ?: prelims.subjectId
                if (subjects[mainsSubjectId] == null) return@forEach
                val twin = prelims.copy(
                    id = mainsId,
                    subjectId = mainsSubjectId,
                    isBookmarked = false,
                    isMastered = false,
                    topicId = prelims.topicId
                        ?.takeIf { !isMainsSyllabusId(it) && topics.containsKey(it + MAINS_SYLLABUS_ID_BASE) }
                        ?.plus(MAINS_SYLLABUS_ID_BASE)
                )
                syllabusDao.upsertMicrotheme(twin)
                existingIds.add(mainsId)
            }
        }
    }

    suspend fun importValidatedPyqs(
        questionsWithMicrothemes: List<Pair<PyqQuestionEntity, List<Long>>>,
        sourcePdfName: String,
        totalDetected: Int,
        requiringReview: Int,
        failedPagesCsv: String,
        extractionMode: String = "AUTO"
    ): PyqImportReportEntity {
        val allExams = syllabusDao.getAllExamsSync()
        val existingQuestions = getAllQuestionsSync()
        val existingMap = existingQuestions.associateBy { it.contentHash }
        val existingHashes = existingMap.keys.toMutableSet()
        var duplicateCount = 0
        var importedCount = 0

        // Mains questions are filed under Mains microtheme rows (id + MAINS_SYLLABUS_ID_BASE).
        // The stages' catalogues are now fully independent, so a Mains import may name a
        // microtheme whose Prelims row exists but whose Mains copy was never created. Create
        // the missing twins here — never in the user's catalogue edits — so the link always
        // points at a real row and the other stage's data stays untouched otherwise.
        val missingMainsMicroIds = questionsWithMicrothemes
            .filter { it.first.stage.equals("MAINS", true) }
            .flatMap { it.second }
            .filter { isMainsSyllabusId(it) }
            .distinct()
        if (missingMainsMicroIds.isNotEmpty()) {
            ensureMainsMicrothemeTwins(missingMainsMicroIds)
        }

        db.withTransaction {
            for ((q, microIds) in questionsWithMicrothemes) {
                val hash = q.contentHash.ifBlank { computeQuestionHash(q.questionText, q.optionA, q.optionB) }
                val existingQ = existingMap[hash]
                if (existingQ != null) {
                    duplicateCount++
                    microIds.distinct().forEach { mId ->
                        pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(existingQ.id, mId))
                    }
                    continue
                }
                val resolvedExamId = q.examId ?: allExams.find {
                    it.name.equals(q.examName, true) || it.shortCode.equals(q.examCategory, true)
                }?.id
                val base = if (q.originalText.isBlank()) q.copy(originalText = q.questionText, contentHash = hash) else q.copy(contentHash = hash)
                val enriched = base.copy(examId = resolvedExamId)
                val insertedId = pyqDao.insertQuestionIgnore(enriched)
                if (insertedId > 0L) {
                    existingHashes.add(hash)
                    importedCount++
                    microIds.distinct().forEach { mId ->
                        pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(insertedId, mId))
                    }
                } else {
                    duplicateCount++
                }
            }
        }

        val report = PyqImportReportEntity(
            sourcePdfName = sourcePdfName,
            totalDetected = totalDetected,
            successfullyExtracted = questionsWithMicrothemes.size,
            requiringReview = requiringReview,
            failedPagesCsv = failedPagesCsv,
            duplicateCount = duplicateCount,
            importedCount = importedCount,
            importTarget = "PYQ",
            extractionMode = extractionMode
        )
        val reportId = pyqDao.insertImportReport(report)
        return report.copy(id = reportId)
    }

    suspend fun getAllPyqQuestionsSync(): List<PyqQuestionEntity> = getAllQuestionsSync()

    /** પ્રશ્નનું સ્વરૂપ (સ્થિર/મિક્સ) સાચવે — edit-ઇતિહાસ બનાવ્યા વગર. */
    suspend fun setQuestionNature(id: Long, nature: String) = pyqDao.updateQuestionNature(id, nature)

    /** ઘણા પ્રશ્નોનું સ્વરૂપ એક જ ટ્રાન્ઝેક્શનમાં સાચવે (ઓટો-ચકાસણી). */
    suspend fun setQuestionNatures(updates: Map<Long, String>) = pyqDao.updateQuestionNatures(updates)

    /**
     * Catalog rows for the optional "AI ઓટો વિષય અને પ્રશ્ન પ્રકાર" pass. Read from the database
     * rather than the UI state flow: a scan that runs while the Import Center is not on screen
     * would otherwise classify against an empty catalog and appear to do nothing.
     */
    suspend fun getAllSubjectsSync(): List<SubjectEntity> = syllabusDao.getAllSubjectsSync()

    suspend fun getAllMicrothemesSync(): List<MicrothemeEntity> = syllabusDao.getAllMicrothemesSync()

    suspend fun importOfflinePyqsBatch(
        items: List<Triple<PyqQuestionEntity, List<Long>, Boolean>>, // entity, microIds, forceSaveAsSeparate
        sourceSummary: String,
        totalDetected: Int,
        requiringReview: Int,
        skippedDuplicatesCount: Int,
        failedPagesCsv: String,
        extractionMode: String
    ): PyqImportReportEntity {
        val allExams = syllabusDao.getAllExamsSync()
        val existingQuestions = getAllQuestionsSync()
        val existingMap = existingQuestions.associateBy { it.contentHash }
        val existingHashes = existingMap.keys.toMutableSet()
        var duplicateCount = skippedDuplicatesCount
        var importedCount = 0

        db.withTransaction {
            for ((q, microIds, forceSeparate) in items) {
                var hash = q.contentHash.ifBlank { computeQuestionHash(q.questionText, q.optionA, q.optionB) }
                if (hash in existingHashes) {
                    if (forceSeparate) {
                        hash = "${hash.take(15)}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
                    } else {
                        duplicateCount++
                        existingMap[hash]?.let { existingQ ->
                            microIds.distinct().forEach { mId ->
                                pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(existingQ.id, mId))
                            }
                        }
                        continue
                    }
                }
                val resolvedExamId = q.examId ?: allExams.find {
                    it.name.equals(q.examName, true) || it.shortCode.equals(q.examCategory, true)
                }?.id
                val base = if (q.originalText.isBlank()) {
                    q.copy(originalText = q.questionText, contentHash = hash)
                } else {
                    q.copy(contentHash = hash)
                }
                val enriched = base.copy(examId = resolvedExamId)
                val insertedId = pyqDao.insertQuestionIgnore(enriched)
                if (insertedId > 0L) {
                    existingHashes.add(hash)
                    importedCount++
                    microIds.distinct().forEach { mId ->
                        pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(insertedId, mId))
                    }
                } else {
                    duplicateCount++
                }
            }
        }

        val report = PyqImportReportEntity(
            sourcePdfName = sourceSummary,
            totalDetected = totalDetected,
            successfullyExtracted = items.size,
            requiringReview = requiringReview,
            failedPagesCsv = failedPagesCsv,
            duplicateCount = duplicateCount,
            importedCount = importedCount,
            importTarget = "PYQ_OFFLINE",
            extractionMode = extractionMode
        )
        val reportId = pyqDao.insertImportReport(report)
        return report.copy(id = reportId)
    }

    suspend fun addManualPyq(
        question: PyqQuestionEntity,
        microthemeIds: List<Long>
    ): Long {
        return db.withTransaction {
            var hash = question.contentHash.ifBlank {
                computeQuestionHash(question.questionText, question.optionA, question.optionB)
            }
            val existingHashes = pyqDao.getAllContentHashes().toSet()
            if (hash in existingHashes) {
                hash = "${hash.take(15)}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
            }
            val allExams = syllabusDao.getAllExamsSync()
            val resolvedExam = question.examId?.let { id -> allExams.find { it.id == id } }
                ?: allExams.find { it.name.equals(question.examName, true) || it.shortCode.equals(question.examCategory, true) }
            val toInsert = question.copy(
                id = 0L,
                contentHash = hash,
                originalText = question.originalText.ifBlank { question.questionText },
                examId = resolvedExam?.id ?: question.examId,
                examName = resolvedExam?.name ?: question.examName.ifBlank { "UPSC" },
                examCategory = resolvedExam?.shortCode?.ifBlank { resolvedExam.name } ?: question.examCategory.ifBlank { "UPSC" },
                // A manually added Prelims question gets its type from the 13-type PDF
                // taxonomy automatically when it does not carry one yet — no question
                // ever lands in the bank without one of the 13 types.
                questionType = if (question.stage != STAGE_MAINS &&
                    question.questionType !in QuestionTypeBackfill.TYPE_CODES
                ) {
                    OfflinePyqParsers.detectQuestionType(
                        stem = question.questionText,
                        statements = OfflinePyqParsers.extractStatementsFromStem(question.questionText),
                        options = mapOf(
                            "A" to question.optionA, "B" to question.optionB,
                            "C" to question.optionC, "D" to question.optionD
                        ),
                        detectedLanguage = ""
                    ).code
                } else {
                    question.questionType
                }
            )
            val newId = pyqDao.insertQuestionIgnore(toInsert)
            if (newId > 0L) {
                microthemeIds.distinct().forEach { mId ->
                    pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(newId, mId))
                }
            }
            newId
        }
    }

    suspend fun movePyq(
        questionId: Long,
        targetExamId: Long?,
        targetSubjectId: Long?,
        moveMicrothemePair: Pair<Long?, Long>? = null
    ) {
        db.withTransaction {
            val q = pyqDao.getQuestionById(questionId) ?: return@withTransaction
            // Stage lock: a question can only move to a subject/microtheme of its
            // own stage — Prelims and Mains questions never cross over.
            val questionIsMains = q.stage.equals("MAINS", true) ||
                (q.stage.isBlank() && isMainsSyllabusId(q.subjectId ?: -1L))
            val safeSubjectId = targetSubjectId?.takeIf { isMainsSyllabusId(it) == questionIsMains }
            val targetExam = targetExamId?.let { syllabusDao.getExamById(it) }
            val updated = q.copy(
                examId = targetExam?.id ?: q.examId,
                examName = targetExam?.name ?: q.examName,
                examCategory = targetExam?.shortCode?.ifBlank { targetExam.name } ?: q.examCategory,
                subjectId = safeSubjectId ?: q.subjectId
            )
            pyqDao.updateQuestion(updated)
            if (moveMicrothemePair != null) {
                val (fromMicroId, toMicroId) = moveMicrothemePair
                val toMicro = syllabusDao.getMicrothemeById(toMicroId)
                if (toMicro != null && isMainsSyllabusId(toMicro.subjectId) == questionIsMains) {
                    pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(questionId, toMicroId))
                    if (fromMicroId != null && fromMicroId != toMicroId) {
                        pyqDao.deleteQuestionMicrothemeLink(questionId, fromMicroId)
                    }
                }
            }
        }
    }

    suspend fun deletePyq(question: PyqQuestionEntity) {
        pyqDao.deleteQuestion(question)
    }

    suspend fun deletePyqsByIds(ids: List<Long>) {
        if (ids.isNotEmpty()) {
            // Chunked: a select-all can pass thousands of ids, and SQLite caps bound
            // variables per statement (999 on older Android) -> "too many SQL variables".
            db.withTransaction {
                ids.distinct().chunked(500).forEach { chunk -> pyqDao.deleteQuestionsByIds(chunk) }
            }
        }
    }

    suspend fun deleteAllPyqs() {
        db.withTransaction {
            pyqDao.deleteAllQuestions()
            pyqDao.deleteAllImportReports()
        }
    }

    /** Bulk year management for the Everything tab (links cascade automatically). */
    /** Only the questions of the given stage; the other stage's questions in that year are untouched. */
    suspend fun deletePyqsByExamYear(year: Int, mainsStage: Boolean) {
        pyqDao.deleteQuestionsByExamYearForStage(year, mainsStage)
    }

    suspend fun movePyqsExamYear(fromYear: Int, toYear: Int, mainsStage: Boolean) =
        pyqDao.moveQuestionsExamYearForStage(fromYear, toYear, mainsStage)

    suspend fun updateQuestion(question: PyqQuestionEntity) {
        pyqDao.updateQuestion(question)
    }

    /**
     * Manual duplicate-view override for one question (0 auto / 1 forced in / 2 forced out).
     * A plain flag flip, so it goes through [PyqDao.updateQuestion] rather than the
     * edit-history-preserving path used for content edits.
     */
    suspend fun setPyqDuplicateOverride(questionId: Long, override: Int) {
        val existing = pyqDao.getQuestionById(questionId) ?: return
        if (existing.duplicateOverride == override) return
        pyqDao.updateQuestion(existing.copy(duplicateOverride = override))
    }

    /** Same override applied to every id that still exists. */
    suspend fun setPyqDuplicateOverrideForIds(ids: List<Long>, override: Int) {
        ids.distinct().forEach { setPyqDuplicateOverride(it, override) }
    }

    /**
     * Scans all stored PYQ questions and safely repairs:
     * 1. Merged side-by-side 2-option rows like "(A) X (b) Y" / "(C) Z (d) W" into 4 options (A/B/C/D)
     * 2. Coaching/publication watermarks, URLs/telegram promos, bare trailing page numbers (e.g. "61)")
     * 3. Repeated option-overflow watermark lines across >= 3 questions (plus optional custom phrases)
     * Preserves question IDs, contentHash (no UNIQUE crash), practice history, links, bookmarks, notes, and correctOption.
     */
    /**
     * Startup wrapper around [repairExistingPyqs]: the legacy-PYQ repair pass scans every
     * stored question with regexes, so running it on EVERY launch competed with the UI for
     * the database and forced full PYQ table re-reads right after startup. It now runs once
     * per installed app version (and still repairs anything a newer version needs).
     * Returns null when the pass was skipped for this version.
     */
    suspend fun repairExistingPyqsOncePerVersion(
        appVersionCode: Int,
        customNoisePhrases: List<String> = emptyList()
    ): com.example.data.pyqimport.PyqSanitizeReport? {
        if (appVersionCode <= 0) return null
        if (preferencesRepository.preferencesFlow.first().pyqAutoRepairVersion >= appVersionCode) return null
        val report = repairExistingPyqs(customNoisePhrases)
        preferencesRepository.updatePyqAutoRepairVersion(appVersionCode)
        return report
    }

    suspend fun repairExistingPyqs(
        customNoisePhrases: List<String> = emptyList()
    ): com.example.data.pyqimport.PyqSanitizeReport {
        val all = getAllQuestionsSync()
        if (all.isEmpty()) return com.example.data.pyqimport.PyqSanitizeReport()
        val repeatedLines = com.example.data.pyqimport.PyqOptionAndNoiseSanitizer.detectDbWatermarkLines(all)
        var repaired = 0
        var splitCount = 0
        var watermarkCount = 0
        val toUpdate = mutableListOf<PyqQuestionEntity>()
        for (q in all) {
            val (fixed, result) = com.example.data.pyqimport.PyqOptionAndNoiseSanitizer.repairEntity(
                entity = q,
                extraNoiseLines = repeatedLines,
                customNoisePhrases = customNoisePhrases
            )
            if (fixed != q && result.changed) {
                val entryParts = mutableListOf<String>()
                if (result.optionsSplit) entryParts.add("split-4-options")
                if (result.watermarkCleaned) entryParts.add("cleaned-watermark")
                if (result.duplicateQuestionNumberCleaned) entryParts.add("dedup-qnum")
                val entry = "${DateTimeUtils.todayIso()}: Auto-repair (${entryParts.joinToString(",")})"
                val existingHist = q.editHistoryJson.trim()
                val escaped = "\"${entry.replace("\\", "\\\\").replace("\"", "\\\"")}\""
                val appendedHist = if (existingHist.startsWith("[") && existingHist.endsWith("]")) {
                    val inner = existingHist.removePrefix("[").removeSuffix("]").trim()
                    if (inner.isBlank()) "[$escaped]" else "[$inner,$escaped]"
                } else {
                    "[$escaped]"
                }
                toUpdate.add(fixed.copy(editHistoryJson = appendedHist))
                repaired++
                if (result.optionsSplit) splitCount++
                if (result.watermarkCleaned) watermarkCount++
            }
        }
        if (toUpdate.isNotEmpty()) {
            db.withTransaction {
                for (q in toUpdate) {
                    pyqDao.updateQuestion(q)
                }
            }
        }
        return com.example.data.pyqimport.PyqSanitizeReport(
            scannedCount = all.size,
            repairedCount = repaired,
            optionsSplitCount = splitCount,
            watermarkCleanedCount = watermarkCount,
            repeatedNoiseLinesDetected = repeatedLines.toList().sorted()
        )
    }

    suspend fun updateQuestionPreservingHistory(updated: PyqQuestionEntity) {
        val old = pyqDao.getQuestionById(updated.id)
        if (old == null) {
            pyqDao.updateQuestion(updated)
            return
        }
        val original = old.originalText.ifBlank { old.questionText.ifBlank { "[Photo PYQ]" } }
        val preview = old.questionText.ifBlank { "[Photo PYQ]" }.take(60).replace("\"", "'")
        val historyEntry = "${DateTimeUtils.todayIso()}: Edited ($preview)"
        val existingHist = old.editHistoryJson.trim()
        val appendedHist = if (existingHist.startsWith("[") && existingHist.endsWith("]")) {
            val inner = existingHist.removePrefix("[").removeSuffix("]").trim()
            val escaped = "\"${historyEntry.replace("\\", "\\\\").replace("\"", "\\\"")}\""
            if (inner.isBlank()) "[$escaped]" else "[$inner,$escaped]"
        } else {
            "[\"${historyEntry.replace("\"", "\\\"")}\"]"
        }
        pyqDao.updateQuestion(
            updated.copy(
                originalText = original,
                editHistoryJson = appendedHist
            )
        )
    }

    suspend fun moveQuestionToMicrotheme(
        questionId: Long,
        fromMicrothemeId: Long?,
        toMicrothemeId: Long
    ) {
        db.withTransaction {
            // Stage lock: never link a question to the other stage's microtheme.
            val q = pyqDao.getQuestionById(questionId) ?: return@withTransaction
            val toMicro = syllabusDao.getMicrothemeById(toMicrothemeId) ?: return@withTransaction
            val questionIsMains = q.stage.equals("MAINS", true) ||
                (q.stage.isBlank() && isMainsSyllabusId(q.subjectId ?: -1L))
            if (isMainsSyllabusId(toMicro.subjectId) != questionIsMains) return@withTransaction
            // Preserves questionId, bookmarks, notes, PYQ-PYQ links, and practice history
            pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(questionId, toMicrothemeId))
            if (fromMicrothemeId != null && fromMicrothemeId != toMicrothemeId) {
                pyqDao.deleteQuestionMicrothemeLink(questionId, fromMicrothemeId)
            }
        }
    }

    suspend fun linkQuestionToMicrotheme(questionId: Long, microthemeId: Long) {
        // Stage lock: never link a question to the other stage's microtheme.
        val q = pyqDao.getQuestionById(questionId) ?: return
        val micro = syllabusDao.getMicrothemeById(microthemeId) ?: return
        val questionIsMains = q.stage.equals("MAINS", true) ||
            (q.stage.isBlank() && isMainsSyllabusId(q.subjectId ?: -1L))
        if (isMainsSyllabusId(micro.subjectId) != questionIsMains) return
        pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(questionId, microthemeId))
    }

    suspend fun unlinkQuestionFromMicrotheme(questionId: Long, microthemeId: Long) {
        pyqDao.deleteQuestionMicrothemeLink(questionId, microthemeId)
    }

    /**
     * One-time recovery for microtheme links destroyed by the pre-v1.0.145 edit/reorder bug
     * (REPLACE deleted the parent row first and CASCADE wiped question_microtheme_links).
     * Imports already store the matched microtheme name in question.topicName (bank imports,
     * verbatim/structured imports), so re-matching topicName against the microtheme's
     * name/alias restores the wiped links. Gated by a preferences flag so it runs once per
     * device; the link insert IGNOREs existing pairs, so it is idempotent either way.
     * Returns the number of links (re)created.
     */
    suspend fun rebuildMicrothemeLinksFromTopicNames(): Int {
        if (preferencesRepository.preferencesFlow.first().microthemeLinkRebuildDone) return 0
        var created = 0
        db.withTransaction {
            // Candidates below are Prelims rows only, so Mains questions are skipped:
            // the two stages' links are rebuilt strictly inside their own stage.
            val questions = getAllQuestionsSync().filter {
                it.topicName.isNotBlank() && !it.stage.equals("MAINS", true)
            }
            val microthemes = syllabusDao.getAllMicrothemesSync()
            val existingLinks = pyqDao.getAllQuestionMicrothemeLinksSync()
                .map { it.questionId to it.microthemeId }.toMutableSet()
            for (q in questions) {
                val cleanTopic = q.topicName.replace("\"", "").trim()
                if (cleanTopic.isEmpty()) continue
                // Same-subject matches only for questions that carry a subject (the import
                // dialog scopes microtheme chips to the chosen subject); subject-less
                // questions may match any microtheme because their import never scoped them.
                val candidates = if (q.subjectId != null) {
                    microthemes.filter { it.subjectId == q.subjectId }
                } else {
                    microthemes
                }
                candidates
                    .filter { m ->
                        m.name.replace("\"", "").trim().equals(cleanTopic, ignoreCase = true) ||
                            m.englishAlias.split(",")
                                .map { it.trim() }
                                .any { it.equals(cleanTopic, ignoreCase = true) }
                    }
                    .forEach { m ->
                        val key = q.id to m.id
                        if (key in existingLinks) return@forEach
                        pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(q.id, m.id))
                        existingLinks.add(key)
                        created++
                    }
            }
        }
        preferencesRepository.updateMicrothemeLinkRebuildDone(true)
        return created
    }

    /**
     * Second one-time recovery pass: practice sessions remember the microtheme they were
     * run inside (`practice_sessions.microthemeFilterId`), so every question answered in
     * such a session has a durable pairing even when its link row was wiped by the old
     * REPLACE-on-edit bug. Restores those links, then heals the v1.0.145 invariant for the
     * restored microthemes (each linked question carries that microtheme's subject —
     * pre-fix moves left questions under the old subject, invisible on subject screens)
     * and gives any subject-less linked question its microtheme's subject.
     * Returns the number of links (re)created.
     */
    suspend fun recoverLinksFromPracticeSessions(): Int {
        if (preferencesRepository.preferencesFlow.first().practiceLinkRecoveryDone) return 0
        var created = 0
        db.withTransaction {
            val questions = getAllQuestionsSync().associateBy { it.id }.toMutableMap()
            val subjects = syllabusDao.getAllSubjectsSync()
            val csatSubjectIds = subjects.filter { isCsatSubject(it) }.mapTo(hashSetOf()) { it.id }
            val reasoningSubjectIds = subjects.filter { isReasoningSubject(it) }.mapTo(hashSetOf()) { it.id }
            reasoningSubjectIds.removeAll(csatSubjectIds)
            val microthemes = syllabusDao.getAllMicrothemesSync().associateBy { it.id }
            val existingLinks = pyqDao.getAllQuestionMicrothemeLinksSync()
                .map { it.questionId to it.microthemeId }.toMutableSet()
            val touchedMicros = mutableSetOf<Long>()
            for (hint in pyqDao.getPracticeMicrothemeHints()) {
                if (hint.questionId !in questions || hint.microthemeId !in microthemes) continue
                val key = hint.questionId to hint.microthemeId
                if (key in existingLinks) continue
                val hintedMicro = microthemes.getValue(hint.microthemeId)
                val hintedQuestion = questions.getValue(hint.questionId)
                val alreadyInCsat = (hintedQuestion.subjectId != null && hintedQuestion.subjectId in csatSubjectIds) ||
                    existingLinks.any { link ->
                        val linkedSubjId = microthemes[link.second]?.subjectId
                        link.first == hint.questionId && linkedSubjId != null && linkedSubjId in csatSubjectIds
                    }
                if (hintedMicro.subjectId in reasoningSubjectIds && alreadyInCsat) continue
                pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(hint.questionId, hint.microthemeId))
                existingLinks.add(key)
                touchedMicros.add(hint.microthemeId)
                created++
            }
            // Global topicName fallback for questions pass 1 scoped away: a microtheme
            // moved to another subject after its links were wiped no longer matches the
            // question's own subject, so pass 1 (same-subject only) missed the pair.
            // Exact name/alias equality is the import's own assignment (chips are
            // microtheme names), and only questions with NO link at all are touched —
            // a question the user already re-linked keeps their newer choice.
            val linkedQuestionIds = existingLinks.mapTo(mutableSetOf()) { it.first }
            for (q in questions.values) {
                if (q.id in linkedQuestionIds) continue
                val cleanTopic = q.topicName.replace("\"", "").trim()
                if (cleanTopic.isEmpty()) continue
                microthemes.values
                    .filter { m ->
                        (q.id to m.id) !in existingLinks && (
                            m.name.replace("\"", "").trim().equals(cleanTopic, ignoreCase = true) ||
                                m.englishAlias.split(",")
                                    .map { it.trim() }
                                    .any { it.equals(cleanTopic, ignoreCase = true) }
                            )
                    }
                    .take(1) // one topicName = one assignment, even if two subjects share the name
                    .forEach { m ->
                        pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(q.id, m.id))
                        existingLinks.add(q.id to m.id)
                        linkedQuestionIds.add(q.id)
                        touchedMicros.add(m.id)
                        created++
                    }
            }
            for (mId in touchedMicros) {
                pyqDao.reassignSubjectForMicrothemeQuestions(mId, microthemes.getValue(mId).subjectId)
            }
            // Subject-less linked questions (global topicName matches from pass 1, or a
            // pre-fix import) are invisible on every subject-scoped screen — give them
            // their microtheme's subject.
            for ((questionId, microthemeId) in existingLinks) {
                val q = questions[questionId] ?: continue
                if (q.subjectId != null) continue
                val m = microthemes[microthemeId] ?: continue
                val healed = q.copy(subjectId = m.subjectId)
                pyqDao.updateQuestion(healed)
                questions[questionId] = healed
            }
        }
        preferencesRepository.updatePracticeLinkRecoveryDone(true)
        return created
    }

    /**
     * Bulk link for the microtheme detail's multi-select picker: one transaction,
     * existing pairs skipped, returns how many links were actually created.
     */
    suspend fun linkQuestionsToMicrotheme(questionIds: Collection<Long>, microthemeId: Long): Int {
        var created = 0
        db.withTransaction {
            // Stage lock: only questions of the microtheme's own stage are linked.
            val micro = syllabusDao.getMicrothemeById(microthemeId) ?: return@withTransaction
            val microIsMains = isMainsSyllabusId(micro.subjectId)
            val existing = pyqDao.getLinksForMicrothemeSync(microthemeId)
                .map { it.questionId }.toHashSet()
            questionIds.distinct().forEach { questionId ->
                if (questionId in existing) return@forEach
                val q = pyqDao.getQuestionById(questionId) ?: return@forEach
                val questionIsMains = q.stage.equals("MAINS", true) ||
                    (q.stage.isBlank() && isMainsSyllabusId(q.subjectId ?: -1L))
                if (questionIsMains != microIsMains) return@forEach
                pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(questionId, microthemeId))
                existing.add(questionId)
                created++
            }
        }
        return created
    }

    suspend fun createPyqLink(
        sourceQuestionId: Long,
        targetQuestionId: Long,
        relationshipType: String,
        note: String
    ): Boolean {
        if (sourceQuestionId == targetQuestionId) return false
        val existing = pyqDao.getAllPyqLinksSync().any {
            (it.sourceQuestionId == sourceQuestionId && it.targetQuestionId == targetQuestionId) ||
                (it.sourceQuestionId == targetQuestionId && it.targetQuestionId == sourceQuestionId)
        }
        if (existing) return false
        val id = pyqDao.insertPyqLink(
            PyqLinkEntity(
                sourceQuestionId = sourceQuestionId,
                targetQuestionId = targetQuestionId,
                relationshipType = relationshipType,
                note = note.trim()
            )
        )
        return id > 0L
    }

    suspend fun updatePyqLink(link: PyqLinkEntity) = pyqDao.updatePyqLink(link)

    suspend fun deletePyqLink(link: PyqLinkEntity) = pyqDao.deletePyqLink(link)

    // --- Practice Sessions & MCQ Tests ---
    suspend fun savePracticeSession(
        title: String,
        mode: String,
        subjectFilterId: Long?,
        microthemeFilterId: Long?,
        yearFilter: Int?,
        questions: List<PyqQuestionEntity>,
        selectedOptions: Map<Long, String>,
        markedForReview: Set<Long>,
        durationSeconds: Long,
        startedAt: Long,
        negativeMarkingEnabled: Boolean = true
    ): Long {
        var attempted = 0
        var correct = 0
        var incorrect = 0
        questions.forEach { q ->
            val sel = selectedOptions[q.id].orEmpty()
            if (sel.isNotEmpty()) {
                attempted++
                if (q.correctOption.isNotBlank()) {
                    if (sel.equals(q.correctOption, ignoreCase = true)) {
                        correct++
                    } else {
                        incorrect++
                    }
                }
            }
        }
        val marksObtained = if (negativeMarkingEnabled) {
            (correct * 2.0) - (incorrect * (2.0 / 3.0))
        } else {
            correct * 2.0
        }
        val maxMarks = questions.size * 2.0
        val accuracy = if (attempted > 0) (correct.toDouble() / attempted) * 100.0 else 0.0

        val sessionId = practiceDao.insertSession(
            PracticeSessionEntity(
                title = title,
                mode = mode,
                subjectFilterId = subjectFilterId,
                microthemeFilterId = microthemeFilterId,
                yearFilter = yearFilter,
                totalQuestions = questions.size,
                attemptedCount = attempted,
                correctCount = correct,
                incorrectCount = incorrect,
                marksObtained = marksObtained,
                maxMarks = maxMarks,
                accuracyPercent = accuracy,
                durationSeconds = durationSeconds,
                startedAt = startedAt
            )
        )

        val responses = questions.map { q ->
            val sel = selectedOptions[q.id].orEmpty()
            val isCorrect = sel.isNotEmpty() && q.correctOption.isNotBlank() && sel.equals(q.correctOption, ignoreCase = true)
            UserQuestionResponseEntity(
                sessionId = sessionId,
                questionId = q.id,
                selectedOption = sel,
                isCorrect = isCorrect,
                markedForReview = q.id in markedForReview
            )
        }
        practiceDao.insertResponses(responses)
        val mins = (durationSeconds / 60).toInt().coerceAtLeast(1)
        logStudyActivity(DateTimeUtils.todayIso(), subjectFilterId, "PYQ", mins)
        return sessionId
    }

    // --- OMR Sheets ---
    suspend fun upsertOmrSheet(sheet: OmrSheetEntity, logStudyTime: Boolean = false): Long {
        val id = omrDao.upsertOmrSheet(sheet)
        if (logStudyTime && sheet.elapsedSeconds > 0L) {
            val mins = (sheet.elapsedSeconds / 60L).toInt().coerceAtLeast(1)
            logStudyActivity(DateTimeUtils.todayIso(), sheet.subjectId, "PYQ", mins)
        }
        return id
    }

    suspend fun deleteOmrSheet(sheet: OmrSheetEntity) = omrDao.deleteOmrSheet(sheet)

    // --- Mains Answer Writing ---
    suspend fun upsertMainsAnswer(answer: MainsAnswerEntity): Long {
        val id = mainsAndCaDao.upsertMainsAnswer(answer.copy(updatedAt = System.currentTimeMillis()))
        if (!answer.isDraft && answer.timeSpentMinutes > 0) {
            logStudyActivity(DateTimeUtils.todayIso(), answer.subjectId, "MAINS", answer.timeSpentMinutes)
        }
        return id
    }

    suspend fun deleteMainsAnswer(answer: MainsAnswerEntity) = mainsAndCaDao.deleteMainsAnswer(answer)

    // --- Current Affairs ---
    suspend fun upsertCurrentAffair(item: CurrentAffairsEntity): Long = mainsAndCaDao.upsertCurrentAffair(item)

    suspend fun deleteCurrentAffair(item: CurrentAffairsEntity) = mainsAndCaDao.deleteCurrentAffair(item)

    // --- Study Library, PDF Cover Thumbnails & Folder Organization ---
    suspend fun upsertLibraryFolder(folder: LibraryFolderEntity): Long {
        val cleanName = folder.name.trim()
        if (cleanName.isBlank()) return 0L
        return db.withTransaction {
            val nextOrder = if (folder.sortOrder > 0) {
                folder.sortOrder
            } else {
                val siblings = libraryDao.getAllFoldersSync().filter { it.parentFolderId == folder.parentFolderId }
                (siblings.maxOfOrNull { it.sortOrder } ?: 0) + 1
            }
            libraryDao.upsertFolder(folder.copy(name = cleanName, sortOrder = nextOrder))
        }
    }

    suspend fun deleteLibraryFolder(folder: LibraryFolderEntity) = deleteLibraryFolderSafely(folder, null)

    suspend fun deleteLibraryFolderSafely(folder: LibraryFolderEntity, moveContentsToFolderId: Long? = null) {
        if (folder.isSystemDefault) return
        val filesToClean = mutableListOf<LibraryFileEntity>()
        db.withTransaction {
            val targetId = moveContentsToFolderId?.takeIf { it != folder.id }?.let { libraryDao.getFolderByIdSync(it)?.id }
            if (targetId != null && !isDescendantFolder(folder.id, targetId)) {
                libraryDao.reassignFilesToFolder(folder.id, targetId)
                libraryDao.reassignChildFoldersParent(folder.id, targetId)
            } else {
                val allFolders = libraryDao.getAllFoldersSync()
                val subtreeIds = collectSubtreeFolderIds(folder.id, allFolders)
                filesToClean += libraryDao.getAllFilesSync().filter { it.folderId in subtreeIds }
            }
            libraryDao.deleteFolder(folder)
        }
        filesToClean.forEach { f ->
            PdfThumbnailAndFileManager.deleteFileArtifactsIfOrphaned(
                localPath = f.localFilePath,
                thumbnailPath = f.thumbnailPath,
                remainingLocalRefCount = libraryDao.countFilesByLocalPath(f.localFilePath),
                remainingThumbRefCount = libraryDao.countFilesByThumbnailPath(f.thumbnailPath)
            )
        }
    }

    suspend fun moveLibraryFolder(folderId: Long, newParentFolderId: Long?): Boolean {
        if (folderId == newParentFolderId) return false
        return db.withTransaction {
            val folder = libraryDao.getFolderByIdSync(folderId) ?: return@withTransaction false
            if (newParentFolderId != null && isDescendantFolder(folderId, newParentFolderId)) {
                return@withTransaction false
            }
            val siblings = libraryDao.getAllFoldersSync().filter { it.parentFolderId == newParentFolderId && it.id != folderId }
            val nextOrder = (siblings.maxOfOrNull { it.sortOrder } ?: 0) + 1
            libraryDao.upsertFolder(folder.copy(parentFolderId = newParentFolderId, sortOrder = nextOrder))
            true
        }
    }

    suspend fun mergeLibraryFolders(sourceFolderId: Long, targetFolderId: Long): Boolean {
        if (sourceFolderId == targetFolderId) return false
        return db.withTransaction {
            val source = libraryDao.getFolderByIdSync(sourceFolderId) ?: return@withTransaction false
            val target = libraryDao.getFolderByIdSync(targetFolderId) ?: return@withTransaction false
            if (isDescendantFolder(source.id, target.id)) return@withTransaction false

            val sourceFiles = libraryDao.getFilesInFolderSync(source.id)
            val targetFiles = libraryDao.getFilesInFolderSync(target.id)
            val targetKeys = targetFiles.map {
                (it.contentHash.ifBlank { it.uriString } + "|" + it.title.trim())
            }.toMutableSet()

            sourceFiles.forEach { file ->
                val key = file.contentHash.ifBlank { file.uriString } + "|" + file.title.trim()
                if (key in targetKeys && file.contentHash.isNotBlank()) {
                    libraryDao.deleteFile(file)
                } else {
                    targetKeys.add(key)
                    libraryDao.upsertFile(file.copy(folderId = target.id, updatedAt = System.currentTimeMillis()))
                }
            }
            libraryDao.reassignChildFoldersParent(source.id, target.id)
            if (!source.isSystemDefault) {
                libraryDao.deleteFolder(source)
            }
            true
        }
    }

    suspend fun reorderLibraryFolder(folder: LibraryFolderEntity, delta: Int) {
        val siblings = libraryDao.getAllFoldersSync()
            .filter { it.parentFolderId == folder.parentFolderId }
            .sortedWith(compareBy({ it.isHidden }, { it.sortOrder }, { !it.isSystemDefault }, { it.id }))
            .toMutableList()
        val idx = siblings.indexOfFirst { it.id == folder.id }
        val target = idx + delta
        if (idx in siblings.indices && target in siblings.indices) {
            val swapped = siblings[target]
            siblings[target] = siblings[idx]
            siblings[idx] = swapped
            db.withTransaction {
                siblings.forEachIndexed { order, item ->
                    libraryDao.upsertFolder(item.copy(sortOrder = order + 1))
                }
            }
        }
    }

    suspend fun toggleLibraryFolderHidden(folder: LibraryFolderEntity) {
        db.withTransaction {
            val latest = libraryDao.getFolderByIdSync(folder.id) ?: folder
            libraryDao.upsertFolder(latest.copy(isHidden = !latest.isHidden))
        }
    }

    suspend fun getOrCreateSubjectLibraryFolder(subject: SubjectEntity): LibraryFolderEntity {
        return db.withTransaction {
            val all = libraryDao.getAllFoldersSync()
            val existing = all.find { it.subjectId == subject.id }
            if (existing != null) return@withTransaction existing
            val parent = all.find { it.categoryGroup == "SUBJECT_ROOT" }
                ?: run {
                    val rootOrder = (all.filter { it.parentFolderId == null }.maxOfOrNull { it.sortOrder } ?: 0) + 1
                    val rootFolder = LibraryFolderEntity(
                        name = "વિષયવાર અભ્યાસ (Subjects)",
                        parentFolderId = null,
                        isSystemDefault = false,
                        sortOrder = rootOrder,
                        categoryGroup = "SUBJECT_ROOT",
                        description = "તમામ UPSC વિષયોના PDFs અને નોંધ"
                    )
                    val rootId = libraryDao.upsertFolder(rootFolder)
                    rootFolder.copy(id = rootId)
                }
            val subOrder = (all.filter { it.parentFolderId == parent.id }.maxOfOrNull { it.sortOrder } ?: 0) + 1
            val subjectFolder = LibraryFolderEntity(
                name = subject.gujaratiName.ifBlank { subject.name },
                parentFolderId = parent.id,
                subjectId = subject.id,
                isSystemDefault = false,
                sortOrder = subOrder,
                categoryGroup = "SUBJECT",
                description = subject.paperTag
            )
            val createdId = libraryDao.upsertFolder(subjectFolder)
            subjectFolder.copy(id = createdId)
        }
    }

    suspend fun syncAllSubjectLibraryFolders(): Int {
        val subjects = syllabusDao.getAllSubjectsSync()
        val existingFolders = libraryDao.getAllFoldersSync()
        var created = 0
        subjects.forEach { subj ->
            if (existingFolders.none { it.subjectId == subj.id }) {
                getOrCreateSubjectLibraryFolder(subj)
                created++
            }
        }
        return created
    }

    private suspend fun isDescendantFolder(ancestorId: Long, candidateId: Long): Boolean {
        val all = libraryDao.getAllFoldersSync().associateBy { it.id }
        var cur: Long? = candidateId
        val visited = mutableSetOf<Long>()
        while (cur != null) {
            if (cur == ancestorId) return true
            if (!visited.add(cur)) break
            cur = all[cur]?.parentFolderId
        }
        return false
    }

    private fun collectSubtreeFolderIds(rootId: Long, allFolders: List<LibraryFolderEntity>): Set<Long> {
        val result = mutableSetOf(rootId)
        val byParent = allFolders.groupBy { it.parentFolderId }
        val queue = ArrayDeque<Long>()
        queue.add(rootId)
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            byParent[id].orEmpty().forEach { child ->
                if (result.add(child.id)) queue.add(child.id)
            }
        }
        return result
    }

    suspend fun importPdfIntoFolder(
        folderId: Long,
        uri: Uri,
        subjectId: Long? = null,
        microthemeId: Long? = null,
        duplicatePolicy: DuplicatePdfPolicy = DuplicatePdfPolicy.KEEP_BOTH
    ): LibraryPdfImportResult {
        val (origName, _) = PdfThumbnailAndFileManager.resolveOriginalFileNameAndSize(context, uri, "Document.pdf")
        val existingInFolder = libraryDao.getFilesInFolderSync(folderId)
        val sameNameExisting = existingInFolder.find {
            it.fileType.equals("PDF", true) && it.title.equals(origName, ignoreCase = false)
        }

        val meta = PdfThumbnailAndFileManager.importPdfFromUri(context, uri)
        val dupMatch = sameNameExisting ?: existingInFolder.find {
            it.fileType.equals("PDF", true) && it.contentHash.isNotBlank() && it.contentHash == meta.contentHash
        }

        if (dupMatch != null) {
            when (duplicatePolicy) {
                DuplicatePdfPolicy.SKIP -> {
                    PdfThumbnailAndFileManager.deleteFileArtifactsIfOrphaned(meta.localFilePath, meta.thumbnailPath, 0, 0)
                    return LibraryPdfImportResult(savedFile = null, wasDuplicate = true, existingFile = dupMatch)
                }
                DuplicatePdfPolicy.REPLACE -> {
                    val now = System.currentTimeMillis()
                    val updated = dupMatch.copy(
                        title = meta.originalFileName,
                        uriString = uri.toString(),
                        localFilePath = meta.localFilePath,
                        thumbnailPath = meta.thumbnailPath,
                        fileSizeBytes = meta.fileSizeBytes,
                        pageCount = meta.pageCount,
                        contentHash = meta.contentHash,
                        subjectId = subjectId ?: dupMatch.subjectId,
                        microthemeId = microthemeId ?: dupMatch.microthemeId,
                        updatedAt = now
                    )
                    libraryDao.upsertFile(updated)
                    if (dupMatch.localFilePath != meta.localFilePath) {
                        PdfThumbnailAndFileManager.deleteFileArtifactsIfOrphaned(
                            dupMatch.localFilePath,
                            dupMatch.thumbnailPath,
                            libraryDao.countFilesByLocalPath(dupMatch.localFilePath),
                            libraryDao.countFilesByThumbnailPath(dupMatch.thumbnailPath)
                        )
                    }
                    return LibraryPdfImportResult(savedFile = updated, wasDuplicate = true, existingFile = dupMatch)
                }
                DuplicatePdfPolicy.KEEP_BOTH -> {
                    // Save alongside existing without overwriting
                }
            }
        }

        val resolvedTitle = if (sameNameExisting != null && duplicatePolicy == DuplicatePdfPolicy.KEEP_BOTH) {
            meta.originalFileName // Keep exact name intact, or duplicate safely as separate DB entry
        } else {
            meta.originalFileName
        }

        val now = System.currentTimeMillis()
        val folder = libraryDao.getFolderByIdSync(folderId)
        val entity = LibraryFileEntity(
            folderId = folderId,
            title = resolvedTitle,
            fileType = "PDF",
            uriString = uri.toString(),
            subjectId = subjectId ?: folder?.subjectId,
            microthemeId = microthemeId,
            localFilePath = meta.localFilePath,
            thumbnailPath = meta.thumbnailPath,
            fileSizeBytes = meta.fileSizeBytes,
            pageCount = meta.pageCount,
            contentHash = meta.contentHash,
            createdAt = now,
            updatedAt = now
        )
        val id = libraryDao.upsertFile(entity)
        return LibraryPdfImportResult(savedFile = entity.copy(id = id), wasDuplicate = dupMatch != null, existingFile = dupMatch)
    }

    suspend fun importImageIntoFolder(
        folderId: Long,
        uri: Uri,
        subjectId: Long? = null,
        microthemeId: Long? = null
    ): Long {
        val meta = PdfThumbnailAndFileManager.importImageFromUri(context, uri)
        val folder = libraryDao.getFolderByIdSync(folderId)
        val now = System.currentTimeMillis()
        return libraryDao.upsertFile(
            LibraryFileEntity(
                folderId = folderId,
                title = meta.originalFileName,
                fileType = "IMAGE",
                uriString = uri.toString(),
                localFilePath = meta.localFilePath,
                thumbnailPath = meta.localFilePath,
                fileSizeBytes = meta.fileSizeBytes,
                contentHash = meta.contentHash,
                subjectId = subjectId ?: folder?.subjectId,
                microthemeId = microthemeId,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun backfillPdfThumbnailIfNeeded(file: LibraryFileEntity): LibraryFileEntity {
        val updated = PdfThumbnailAndFileManager.ensureThumbnailAndMetadata(context, file)
        if (updated != file) {
            return db.withTransaction {
                val latest = libraryDao.getFileByIdSync(file.id) ?: updated
                val merged = latest.copy(
                    thumbnailPath = updated.thumbnailPath.ifBlank { latest.thumbnailPath },
                    localFilePath = updated.localFilePath.ifBlank { latest.localFilePath },
                    fileSizeBytes = if (updated.fileSizeBytes > 0L) updated.fileSizeBytes else latest.fileSizeBytes,
                    pageCount = if (updated.pageCount > 0) updated.pageCount else latest.pageCount,
                    contentHash = updated.contentHash.ifBlank { latest.contentHash },
                    updatedAt = System.currentTimeMillis()
                )
                libraryDao.upsertFile(merged)
                merged
            }
        }
        return updated
    }

    suspend fun toggleLibraryFileFavorite(file: LibraryFileEntity) {
        db.withTransaction {
            val latest = libraryDao.getFileByIdSync(file.id) ?: file
            libraryDao.upsertFile(latest.copy(isFavorite = !latest.isFavorite, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun renameLibraryFile(file: LibraryFileEntity, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isBlank()) return
        db.withTransaction {
            val latest = libraryDao.getFileByIdSync(file.id) ?: file
            libraryDao.upsertFile(latest.copy(title = clean, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun moveLibraryFile(file: LibraryFileEntity, targetFolderId: Long) {
        db.withTransaction {
            val latest = libraryDao.getFileByIdSync(file.id) ?: file
            if (latest.folderId != targetFolderId) {
                libraryDao.upsertFile(latest.copy(folderId = targetFolderId, updatedAt = System.currentTimeMillis()))
            }
        }
    }

    suspend fun upsertLibraryFile(file: LibraryFileEntity): Long =
        libraryDao.upsertFile(file.copy(updatedAt = System.currentTimeMillis()))

    suspend fun deleteLibraryFile(file: LibraryFileEntity) {
        val target = libraryDao.getFileByIdSync(file.id) ?: file
        libraryDao.deleteFile(target)
        PdfThumbnailAndFileManager.deleteFileArtifactsIfOrphaned(
            localPath = target.localFilePath,
            thumbnailPath = target.thumbnailPath,
            remainingLocalRefCount = libraryDao.countFilesByLocalPath(target.localFilePath),
            remainingThumbRefCount = libraryDao.countFilesByThumbnailPath(target.thumbnailPath)
        )
    }

    // --- Study Time Logs & Dashboard Customization ---
    suspend fun logStudyActivity(dateIso: String, subjectId: Long?, activityType: String, durationMinutes: Int) {
        analyticsDao.insertStudyTimeLog(
            StudyTimeLogEntity(
                dateIso = dateIso,
                subjectId = subjectId,
                activityType = activityType,
                durationMinutes = durationMinutes.coerceAtLeast(1)
            )
        )
        preferencesRepository.recordStudyActivityDate(
            todayIso = DateTimeUtils.todayIso(),
            yesterdayIso = DateTimeUtils.yesterdayIso()
        )
    }

    suspend fun upsertCapsule(capsule: CapsuleEntity): Long = analyticsDao.upsertCapsule(
        capsule.copy(
            title = capsule.title.trim(),
            summary = capsule.summary.trim(),
            content = capsule.content.trim(),
            updatedAt = System.currentTimeMillis()
        )
    )

    suspend fun deleteCapsule(capsule: CapsuleEntity) = analyticsDao.deleteCapsule(capsule)

    suspend fun upsertDashboardTile(tile: DashboardTileConfigEntity): Long = analyticsDao.upsertDashboardTile(tile)

    suspend fun deleteDashboardTile(tile: DashboardTileConfigEntity) = analyticsDao.deleteDashboardTile(tile)

    suspend fun moveDashboardTile(tile: DashboardTileConfigEntity, delta: Int) {
        val tiles = analyticsDao.getAllDashboardTilesSync().sortedBy { it.sortOrder }.toMutableList()
        val idx = tiles.indexOfFirst { it.id == tile.id }
        val target = idx + delta
        if (idx in tiles.indices && target in tiles.indices) {
            val swapped = tiles[target]
            tiles[target] = tiles[idx]
            tiles[idx] = swapped
            tiles.forEachIndexed { order, item ->
                analyticsDao.upsertDashboardTile(item.copy(sortOrder = order + 1))
            }
        }
    }

    // --- Backup & Restore ---

    /**
     * Legacy-topic merge for pre-v16 backups: topics never survived the Room v16 migration,
     * so every preserved topic becomes the microtheme that shares its subject and name (or
     * English alias), else a new custom microtheme. Subtopic lines fold into the microtheme's
     * notes; linked content is updated to the microtheme in place.
     *
     * The legacy backup JSON is re-parsed for per-entity topicId values (the topicId column is
     * gone from the schema, so the decoded backup entities no longer carry it).
     */
    private suspend fun mergeLegacyTopicsIntoMicrothemes(backup: UpscFullBackup, rawJson: String) {
        val legacyTopicIds = legacyTopicIdsByEntity(rawJson)
        val legacyTopics = backup.topics
        val subtopicsByTopic = backup.subtopics.groupBy { it.topicId }
        if (legacyTopics.isEmpty()) return

        val allMicros = syllabusDao.getAllMicrothemesSync().toMutableList()
        var nextId = (allMicros.maxOfOrNull { it.id } ?: 3000L) + 1L
        val topicToMicro = mutableMapOf<Long, Pair<Long, String>>() // topicId -> (microthemeId, microthemeName)

        for (topic in legacyTopics) {
            if (topic.name.isBlank()) continue
            val norm = topic.name.trim().lowercase()
            val match = allMicros.firstOrNull { m ->
                m.subjectId == topic.subjectId && (
                    m.name.trim().lowercase() == norm ||
                        m.englishAlias.split(",").map { it.trim().lowercase() }.contains(norm)
                    )
            }
            if (match != null) {
                topicToMicro[topic.id] = match.id to match.name
                continue
            }
            val subNotes = subtopicsByTopic[topic.id].orEmpty()
            val notes = buildString {
                if (topic.notes.isNotBlank()) append(topic.notes.trim()).append('\n')
                subNotes.forEach { sub ->
                    if (sub.name.isNotBlank()) {
                        append("• ").append(sub.name.trim())
                        if (sub.notes.isNotBlank()) append(" — ").append(sub.notes.trim())
                        append('\n')
                    }
                }
            }.trim()
            val srNo = allMicros.filter { it.subjectId == topic.subjectId }.maxOfOrNull { it.srNo }?.plus(1) ?: 1
            val newMicro = MicrothemeEntity(
                id = nextId,
                subjectId = topic.subjectId,
                srNo = srNo,
                name = topic.name.trim(),
                historicalQuestionCount = 0,
                notes = notes,
                isCustom = true
            )
            syllabusDao.insertMicrothemesIgnore(listOf(newMicro))
            allMicros.add(newMicro)
            topicToMicro[topic.id] = newMicro.id to newMicro.name
            nextId += 1L
        }

        if (topicToMicro.isEmpty()) return

        // PYQs, tasks, flashcard decks/cards, current affairs and library files linked to a topic.
        for ((topicId, pair) in topicToMicro) {
            val (microId, microName) = pair
            backup.pyqQuestions.forEach { q ->
                if (legacyTopicIds["pyqQuestions"]?.get(q.id) == topicId) {
                    pyqDao.updateQuestion(q.copy(topicName = microName))
                    pyqDao.insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(q.id, microId))
                }
            }
            backup.studyTasks.forEach { t ->
                if (legacyTopicIds["studyTasks"]?.get(t.id) == topicId) {
                    plannerDao.upsertTask(t.copy(microthemeId = microId))
                }
            }
            backup.flashcardDecks.forEach { d ->
                if (legacyTopicIds["flashcardDecks"]?.get(d.id) == topicId) {
                    flashcardDao.upsertDeck(d.copy(microthemeId = microId))
                }
            }
            backup.flashcards.forEach { c ->
                if (legacyTopicIds["flashcards"]?.get(c.id) == topicId) {
                    flashcardDao.upsertCard(c.copy(microthemeId = microId))
                }
            }
            backup.currentAffairs.forEach { ca ->
                if (legacyTopicIds["currentAffairs"]?.get(ca.id) == topicId) {
                    mainsAndCaDao.upsertCurrentAffair(ca.copy(microthemeId = microId))
                }
            }
            backup.libraryFiles.forEach { f ->
                if (legacyTopicIds["libraryFiles"]?.get(f.id) == topicId) {
                    libraryDao.upsertFile(f.copy(microthemeId = microId))
                }
            }
        }
        // mains answers and library folders have no microtheme link column — their topicId
        // linkage is dropped (the topic note was already folded into the microtheme).
    }

    /**
     * Reads the legacy backup JSON and returns, per entity-type key, a map from the entity's
     * id to its legacy `topicId`. Entities whose JSON lacks a `topicId` are skipped.
     */
    private fun legacyTopicIdsByEntity(rawJson: String): Map<String, Map<Long, Long>> = runCatching {
        val root = Json.parseToJsonElement(rawJson).jsonObject
        mapOf(
            "pyqQuestions" to topicIdMap(root, "pyqQuestions"),
            "studyTasks" to topicIdMap(root, "studyTasks"),
            "flashcardDecks" to topicIdMap(root, "flashcardDecks"),
            "flashcards" to topicIdMap(root, "flashcards"),
            "currentAffairs" to topicIdMap(root, "currentAffairs"),
            "libraryFiles" to topicIdMap(root, "libraryFiles"),
            "libraryFolders" to topicIdMap(root, "libraryFolders")
        )
    }.getOrElse { emptyMap() }

    private fun topicIdMap(root: kotlinx.serialization.json.JsonObject, key: String): Map<Long, Long> {
        val arr = root[key]?.jsonArray ?: return emptyMap()
        return arr.mapNotNull { el ->
            val obj = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.content?.toLongOrNull() ?: return@mapNotNull null
            val tid = obj["topicId"]?.jsonPrimitive?.content?.toLongOrNull()?.takeIf { it > 0L } ?: return@mapNotNull null
            id to tid
        }.toMap()
    }

    suspend fun exportBackupJson(): String {
        val backup = UpscFullBackup(
            exams = syllabusDao.getAllExamsSync(),
            subjects = syllabusDao.getAllSubjectsAnyStageSync(),
            microthemes = syllabusDao.getAllMicrothemesAnyStageSync(),
            pyqQuestions = getAllQuestionsSync(),
            questionMicrothemeLinks = pyqDao.getAllQuestionMicrothemeLinksSync(),
            pyqLinks = pyqDao.getAllPyqLinksSync(),
            flashcardDecks = flashcardDao.getAllDecksSync(),
            flashcards = flashcardDao.getAllCardsSync(),
            flashcardReviewHistory = flashcardDao.getAllReviewHistorySync(),
            studyTasks = plannerDao.getAllTasksSync(),
            targetExams = plannerDao.getAllTargetExamsSync(),
            practiceSessions = practiceDao.getAllSessionsSync(),
            userResponses = practiceDao.getAllResponsesSync(),
            mainsAnswers = mainsAndCaDao.getAllMainsAnswersSync(),
            currentAffairs = mainsAndCaDao.getAllCurrentAffairsSync(),
            libraryFolders = libraryDao.getAllFoldersSync(),
            libraryFiles = libraryDao.getAllFilesSync(),
            studyTimeLogs = analyticsDao.getAllStudyTimeLogsSync(),
            capsules = analyticsDao.getAllCapsulesSync(),
            pyqImportReports = pyqDao.getAllImportReportsSync(),
            dashboardTiles = analyticsDao.getAllDashboardTilesSync(),
            omrSheets = omrDao.getAllOmrSheetsSync(),
            importJobs = importJobDao.getAllJobsSync(),
            questionAnnotations = questionAnnotationDao.getAllSync(),
            notebooks = notebookDao.getAllSync(),
            notebookPages = notebookPageDao.getAllSync(),
            taskColumns = taskBoardDao.getAllColumnsSync(),
            taskCards = taskBoardDao.getAllCardsSync(),
            geminiApiKey = com.example.data.firebase.GeminiDirectFallbackClient.getUserApiKey(context),
            deletedBundledSubjectIdsCsv = preferencesRepository.preferencesFlow.first().deletedBundledSubjectIdsCsv,
            customExamYearsCsv = preferencesRepository.preferencesFlow.first().customExamYearsCsv
        )
        return BackupJsonCodec.encode(backup)
    }

    suspend fun restoreFromBackupJson(rawJson: String): Result<Int> = runCatching {
        val backup = BackupJsonCodec.decode(rawJson)
        var restoredRecords = 0
        db.withTransaction {
            db.clearAllTables()
            syllabusDao.insertExamsIgnore(backup.exams.ifEmpty { MicrothemeSeedData.defaultExams })
            syllabusDao.insertSubjectsIgnore(backup.subjects.ifEmpty { MicrothemeSeedData.subjects })
            syllabusDao.insertMicrothemesIgnore(backup.microthemes.ifEmpty { MicrothemeSeedData.microthemes })
            // Backups from before the Mains stage carry no Mains copies: add them (idempotent).
            db.openHelper.writableDatabase.execSQL(MainsSyllabusCopySql.SUBJECTS)
            db.openHelper.writableDatabase.execSQL(MainsSyllabusCopySql.MICROTHEMES)
            backup.pyqQuestions.forEach { question ->
                pyqDao.insertQuestionIgnore(question)
                restoredRecords++
            }
            backup.questionMicrothemeLinks.forEach { pyqDao.insertQuestionMicrothemeLink(it) }
            backup.pyqLinks.forEach { pyqDao.insertPyqLink(it) }
            backup.flashcardDecks.forEach { flashcardDao.upsertDeck(it); restoredRecords++ }
            backup.flashcards.forEach { flashcardDao.upsertCard(it); restoredRecords++ }
            backup.flashcardReviewHistory.forEach { flashcardDao.insertReviewHistory(it) }
            backup.studyTasks.forEach { plannerDao.upsertTask(it); restoredRecords++ }
            backup.targetExams.forEach { plannerDao.upsertTargetExam(it); restoredRecords++ }
            backup.practiceSessions.forEach { practiceDao.insertSession(it); restoredRecords++ }
            practiceDao.insertResponses(backup.userResponses)
            backup.mainsAnswers.forEach { mainsAndCaDao.upsertMainsAnswer(it); restoredRecords++ }
            backup.currentAffairs.forEach { mainsAndCaDao.upsertCurrentAffair(it); restoredRecords++ }
            backup.libraryFolders.sortedBy { it.parentFolderId ?: 0L }.forEach { libraryDao.upsertFolder(it); restoredRecords++ }
            backup.libraryFiles.forEach { libraryDao.upsertFile(it); restoredRecords++ }
            backup.studyTimeLogs.forEach { analyticsDao.insertStudyTimeLog(it) }
            backup.capsules.forEach { analyticsDao.upsertCapsule(it) }
            backup.pyqImportReports.forEach { pyqDao.insertImportReport(it) }
            backup.omrSheets.forEach { omrDao.upsertOmrSheet(it); restoredRecords++ }
            backup.importJobs.forEach { importJobDao.upsertJob(it) }
            backup.notebooks.forEach { notebookDao.insertNotebook(it) }
            backup.notebookPages.forEach { notebookPageDao.insertPage(it) }
            questionAnnotationDao.upsertAll(backup.questionAnnotations)
            // 3D task board: restore the user's steps and cards, else fall back to defaults.
            val boardColumns = backup.taskColumns.ifEmpty {
                DEFAULT_TASK_COLUMNS.mapIndexed { index, spec ->
                    TaskColumnEntity(
                        id = (index + 1).toLong(),
                        name = spec.name,
                        accentColorHex = spec.accentColorHex,
                        sortOrder = index,
                        isSystem = true
                    )
                }
            }
            boardColumns.forEach { taskBoardDao.upsertColumn(it) }
            backup.taskCards.forEach { taskBoardDao.upsertCard(it); restoredRecords++ }
            val tiles = backup.dashboardTiles.ifEmpty { MicrothemeSeedData.defaultDashboardTiles }
            tiles.forEach { analyticsDao.upsertDashboardTile(it) }
            if (backup.topics.isNotEmpty() || backup.subtopics.isNotEmpty()) {
                mergeLegacyTopicsIntoMicrothemes(backup, rawJson)
            }
        }
        val restoredHasCsat = syllabusDao.getAllSubjectsSync().any { isCsatSubject(it) }
        val backupDeletedSubjectIds = backup.deletedBundledSubjectIdsCsv
            .split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()
        val csatVersionAfterRestore = if (backup.subjects.isEmpty() || restoredHasCsat ||
            MicrothemeSeedData.CSAT_SUBJECT_ID in backupDeletedSubjectIds
        ) {
            MicrothemeSeedData.CSAT_CATALOG_VERSION
        } else {
            0
        }
        preferencesRepository.updateInitialCatalogSeeded(true)
        preferencesRepository.updateCsatCatalogVersion(csatVersionAfterRestore)
        if (backup.pyqQuestions.isNotEmpty()) {
            if (csatVersionAfterRestore == 0) {
                ensureCsatCatalogIfNeeded()
            }
            db.withTransaction {
                moveReasoningQuestionsToCsatInTx()
            }
        }
        preferencesRepository.updateReasoningToCsatMoveVersion(REASONING_TO_CSAT_MOVE_VERSION)
        // Bring back the user's saved Gemini API key when this backup carries
        // one (Drive/clone restore after a reinstall). Older backups with an
        // empty key leave the currently saved key untouched.
        if (backup.geminiApiKey.isNotBlank()) {
            com.example.data.firebase.GeminiDirectFallbackClient.setUserApiKey(context, backup.geminiApiKey)
        }
        // Subjects deliberately deleted before this backup stay deleted after
        // restore — including across the startup seed backfill on later launches.
        if (backup.deletedBundledSubjectIdsCsv.isNotBlank()) {
            preferencesRepository.updateDeletedBundledSubjectIds(backupDeletedSubjectIds)
        }
        // Custom exam years from the backup merge with the ones already saved on
        // this device, so a restore never drops a year added here or there.
        // Older backups without the field leave the saved years untouched.
        if (backup.customExamYearsCsv.isNotBlank()) {
            val backupYears = backup.customExamYearsCsv.split(',').mapNotNull { it.trim().toIntOrNull() }
            val currentYears = preferencesRepository.preferencesFlow.first().customExamYearList()
            preferencesRepository.updateCustomExamYears(currentYears + backupYears)
        }
        restoredRecords
    }

    /**
     * Writes a complete clone pack: `snapshot.json` (every backed-up table),
     * `README.txt` (Gujarati setup steps) and every file under filesDir
     * (library PDFs, images, thumbnails, notebook page photos). Combined with
     * the GitHub APK this is everything a fresh install needs to become an
     * exact copy of this device's app.
     */
    suspend fun exportCloneZip(out: OutputStream) {
        val snapshot = exportBackupJson()
        val readme = CLONE_README
        val base = context.filesDir
        ZipOutputStream(BufferedOutputStream(out)).use { zip ->
            zip.putNextEntry(ZipEntry(CLONE_SNAPSHOT_ENTRY))
            zip.write(snapshot.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(CLONE_README_ENTRY))
            zip.write(readme.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            base.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(base).path
                if (rel.isBlank()) return@forEach
                zip.putNextEntry(ZipEntry("$CLONE_FILES_PREFIX$rel"))
                file.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Restores a clone pack: extracts every entry under the files/ prefix into filesDir,
     * rewrites foreign device paths inside snapshot.json to this device's
     * filesDir, then runs the full DB restore. Returns restored record count.
     */
    suspend fun restoreCloneZip(input: InputStream): Result<Int> = runCatching {
        val base = context.filesDir
        var snapshot: String? = null
        ZipInputStream(BufferedInputStream(input)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name
                when {
                    !entry.isDirectory && name == CLONE_SNAPSHOT_ENTRY ->
                        snapshot = zip.readBytes().toString(Charsets.UTF_8)
                    !entry.isDirectory && name.startsWith(CLONE_FILES_PREFIX) -> {
                        val rel = name.removePrefix(CLONE_FILES_PREFIX)
                        if (rel.isNotBlank() && !rel.contains("..")) {
                            val dest = File(base, rel)
                            dest.parentFile?.mkdirs()
                            dest.outputStream().use { out -> zip.copyTo(out) }
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val raw = snapshot ?: error("Clone ZIPમાં snapshot.json મળ્યું નહીં")
        val remapped = remapCloneSnapshotPaths(raw, base)
        restoreFromBackupJson(remapped).getOrThrow()
    }

    /**
     * Rewrites any app-private absolute path (`/data/data/.../files/...` or
     * `/data/user/<id>/.../files/...`) from the exporting device to this
     * device's filesDir. Covers paths embedded anywhere in the snapshot —
     * library rows, notebook page images, question image/rich-media JSON.
     * Idempotent on the same device (old root == new root).
     */
    internal fun remapCloneSnapshotPaths(raw: String, filesDir: File): String =
        raw.replace(CLONE_FOREIGN_FILES_ROOT) { filesDir.absolutePath + "/" }

    suspend fun resetDailyProgressOnly() {
        val today = DateTimeUtils.todayIso()
        analyticsDao.deleteLogsForDate(today)
        plannerDao.getAllTasksSync().filter { it.dateIso == today && it.isCompleted }.forEach {
            plannerDao.upsertTask(it.copy(isCompleted = false))
        }
    }

    suspend fun resetStudyPlansOnly() {
        plannerDao.deleteAllTasks()
    }

    // ------------------------------------------------------------------
    // Manual Google Drive backup/restore (Home buttons; no auto backup).
    // Backup uploads the full clone ZIP to the user's Drive file
    // MyUPSC_Backup.zip; restore downloads it back and merges it into the
    // current install (the right behaviour right after a reinstall, when
    // only the seeded banks exist locally).
    // ------------------------------------------------------------------

    private val folderBackupManager = FolderBackupManager(context)

    /** Writes a fresh full clone ZIP into the user-chosen Drive folder now. */
    suspend fun driveBackupNow(folderUri: String): Result<Long> = runCatching {
        withContext(Dispatchers.IO) {
            val tmp = File(context.cacheDir, "drive_backup_tmp.zip")
            try {
                tmp.outputStream().use { out -> exportCloneZip(out) }
                val bytes = tmp.length()
                try {
                    folderBackupManager.writeBackup(folderUri, tmp)
                } catch (error: FolderPermissionLostException) {
                    preferencesRepository.updateDriveFolderUri("")
                    throw error
                }
                preferencesRepository.updateDriveBackupRecord(
                    atMillis = System.currentTimeMillis(),
                    bytes = bytes,
                    folderUri = folderUri
                )
                bytes
            } finally {
                tmp.delete()
            }
        }
    }

    /**
     * Reads the backup ZIP from the chosen Drive folder (if present) and
     * merges it into this install. Returns the restored record count
     * (0 = no backup file in that folder yet).
     */
    suspend fun driveRestoreNow(folderUri: String): Result<Int> = runCatching {
        withContext(Dispatchers.IO) {
            val stream = try {
                folderBackupManager.openBackup(folderUri)
            } catch (error: FolderPermissionLostException) {
                preferencesRepository.updateDriveFolderUri("")
                throw error
            }
            if (stream == null) {
                preferencesRepository.updateDriveFolderUri(folderUri)
                0
            } else {
                val restored = stream.use { input ->
                    restoreCloneZip(input).getOrThrow()
                }
                preferencesRepository.updateDriveRestoreRecord(System.currentTimeMillis())
                preferencesRepository.updateDriveFolderUri(folderUri)
                restored
            }
        }
    }

    /**
     * Writes a fresh full clone ZIP over the single backup file granted by the
     * system picker ([fileUri]). This is the Google Drive path: the picker
     * creates/handles the Drive file, and only the stream copy happens here.
     */
    suspend fun driveBackupToFileNow(fileUri: String): Result<Long> = runCatching {
        withContext(Dispatchers.IO) {
            val tmp = File(context.cacheDir, "drive_backup_tmp.zip")
            try {
                tmp.outputStream().use { out -> exportCloneZip(out) }
                val bytes = tmp.length()
                // The picker's grant is temporary; after a restart only the *persisted* grant
                // counts. Re-take it before writing so the same file is overwritten instead of
                // the write failing and the remembered location being thrown away.
                if (!folderBackupManager.hasPersistedGrant(fileUri)) {
                    folderBackupManager.takePersistedGrant(fileUri)
                }
                try {
                    folderBackupManager.writeBackupToFile(fileUri, tmp)
                } catch (error: FolderPermissionLostException) {
                    // Only a real permission/document loss clears the location; the next press
                    // then re-authorises the same file (never creates a second one).
                    preferencesRepository.updateDriveBackupFileUri("")
                    throw error
                }
                preferencesRepository.updateDriveBackupRecord(
                    atMillis = System.currentTimeMillis(),
                    bytes = bytes
                )
                preferencesRepository.updateDriveBackupFileUri(fileUri)
                bytes
            } finally {
                tmp.delete()
            }
        }
    }

    /**
     * Reads the single granted backup file ([fileUri]) and merges it into this
     * install. The Google Drive counterpart of [driveRestoreNow].
     */
    suspend fun driveRestoreFromFileNow(fileUri: String): Result<Int> = runCatching {
        withContext(Dispatchers.IO) {
            if (!folderBackupManager.hasPersistedGrant(fileUri)) {
                folderBackupManager.takePersistedGrant(fileUri)
            }
            val stream = try {
                folderBackupManager.openBackupFromFile(fileUri)
            } catch (error: FolderPermissionLostException) {
                preferencesRepository.updateDriveBackupFileUri("")
                throw error
            }
            val restored = stream.use { input ->
                restoreCloneZip(input).getOrThrow()
            }
            preferencesRepository.updateDriveRestoreRecord(System.currentTimeMillis())
            preferencesRepository.updateDriveBackupFileUri(fileUri)
            restored
        }
    }

    suspend fun factoryResetAllData() {
        db.withTransaction {
            db.clearAllTables()
        }
        preferencesRepository.resetSettingsOnly()
        ensureInitialSeedData()
        ensureUpscCsatPyqBank()
        // A factory reset starts from the app's own seed data, so the syllabus cleanup runs
        // again (no built-in subjects/microthemes), and then the user's own 21-subject catalog
        // is put back in both stages.
        applySyllabusResetIfNeeded()
        ensureSubjectCatalogSeeded()
    }
}

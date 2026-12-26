package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `omr_sheets` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `subjectId` INTEGER,
                    `startQuestionNumber` INTEGER NOT NULL,
                    `questionCount` INTEGER NOT NULL,
                    `includeOptionE` INTEGER NOT NULL,
                    `treatEAsUnattempted` INTEGER NOT NULL,
                    `timerEnabled` INTEGER NOT NULL,
                    `durationMinutes` INTEGER NOT NULL,
                    `elapsedSeconds` INTEGER NOT NULL,
                    `marksPerCorrect` REAL NOT NULL,
                    `negativeMarksPerWrong` REAL NOT NULL,
                    `lockSelectionMode` INTEGER NOT NULL,
                    `responsesJson` TEXT NOT NULL,
                    `answerKeyJson` TEXT NOT NULL,
                    `flaggedQuestionsJson` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `correctCount` INTEGER NOT NULL,
                    `incorrectCount` INTEGER NOT NULL,
                    `unattemptedCount` INTEGER NOT NULL,
                    `marksObtained` REAL NOT NULL,
                    `maxMarks` REAL NOT NULL,
                    `accuracyPercent` REAL NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `completedAt` INTEGER
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_omr_sheets_createdAt` ON `omr_sheets` (`createdAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_omr_sheets_status` ON `omr_sheets` (`status`)")
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // PyqQuestionEntity v3 columns
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `examName` TEXT NOT NULL DEFAULT 'UPSC'")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `paper` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `topicName` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `questionType` TEXT NOT NULL DEFAULT 'MCQ'")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `originalLanguage` TEXT NOT NULL DEFAULT 'AUTO'")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `originalText` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `translatedText` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `aiSuggestedOption` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `officialKeyReference` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `sourceBook` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `sourceChapter` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `imagePathsJson` TEXT NOT NULL DEFAULT '[]'")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `editHistoryJson` TEXT NOT NULL DEFAULT '[]'")

            // FlashcardDeckEntity v3 columns
            db.execSQL("ALTER TABLE `flashcard_decks` ADD COLUMN `examYear` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `flashcard_decks` ADD COLUMN `categoryType` TEXT NOT NULL DEFAULT 'CUSTOM'")
            db.execSQL("ALTER TABLE `flashcard_decks` ADD COLUMN `isImportedDeck` INTEGER NOT NULL DEFAULT 0")

            // FlashcardEntity v3 columns
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `cardType` TEXT NOT NULL DEFAULT 'QA'")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `examYear` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `originalText` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `shortRevisionText` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `aiExplanation` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `sourceLanguage` TEXT NOT NULL DEFAULT 'AUTO'")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `outputLanguage` TEXT NOT NULL DEFAULT 'ORIGINAL'")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `sourceFileName` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `sourcePageNumber` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `extractionMode` TEXT NOT NULL DEFAULT 'MANUAL'")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `isVerifiedBySource` INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `extraImageUrisJson` TEXT NOT NULL DEFAULT '[]'")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `linkedDeckIdsCsv` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `isForgotten` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `flashcards` ADD COLUMN `createdAt` INTEGER NOT NULL DEFAULT 0")

            // PyqImportReportEntity v3 columns
            db.execSQL("ALTER TABLE `pyq_import_reports` ADD COLUMN `importTarget` TEXT NOT NULL DEFAULT 'PYQ'")
            db.execSQL("ALTER TABLE `pyq_import_reports` ADD COLUMN `extractionMode` TEXT NOT NULL DEFAULT 'AUTO'")

            // ImportJobEntity for crash-recoverable pause/resume background imports
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `import_jobs` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `importTarget` TEXT NOT NULL,
                    `extractionMode` TEXT NOT NULL,
                    `inputLanguage` TEXT NOT NULL,
                    `outputLanguage` TEXT NOT NULL,
                    `sourceSummary` TEXT NOT NULL,
                    `sourceDescriptorsJson` TEXT NOT NULL,
                    `pageRangeStart` INTEGER NOT NULL,
                    `pageRangeEnd` INTEGER NOT NULL,
                    `totalPages` INTEGER NOT NULL,
                    `completedPages` INTEGER NOT NULL,
                    `status` TEXT NOT NULL,
                    `stagedPreviewJson` TEXT NOT NULL,
                    `errorMessage` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `translated_documents` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `sourceFileName` TEXT NOT NULL,
                    `sourceFileType` TEXT NOT NULL,
                    `originalFilePath` TEXT NOT NULL,
                    `translatedPdfPath` TEXT NOT NULL,
                    `translatedTextPath` TEXT NOT NULL,
                    `bilingualTextPath` TEXT NOT NULL,
                    `inputLanguage` TEXT NOT NULL,
                    `outputLanguage` TEXT NOT NULL,
                    `extractionMode` TEXT NOT NULL,
                    `layoutMode` TEXT NOT NULL,
                    `bothPageMode` INTEGER NOT NULL,
                    `subjectCategory` TEXT NOT NULL,
                    `folderName` TEXT NOT NULL,
                    `pageRangeLabel` TEXT NOT NULL,
                    `totalPages` INTEGER NOT NULL,
                    `translatedPageCount` INTEGER NOT NULL,
                    `qualitySummary` TEXT NOT NULL,
                    `hasOriginal` INTEGER NOT NULL,
                    `hasTranslated` INTEGER NOT NULL,
                    `isBookmarked` INTEGER NOT NULL,
                    `aiConsentAccepted` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_translated_documents_subjectCategory` ON `translated_documents` (`subjectCategory`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_translated_documents_folderName` ON `translated_documents` (`folderName`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_translated_documents_updatedAt` ON `translated_documents` (`updatedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_translated_documents_isBookmarked` ON `translated_documents` (`isBookmarked`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `translated_pages` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `documentId` INTEGER NOT NULL,
                    `pageNumber` INTEGER NOT NULL,
                    `originalImagePath` TEXT NOT NULL,
                    `originalText` TEXT NOT NULL,
                    `translatedText` TEXT NOT NULL,
                    `detectedLanguage` TEXT NOT NULL,
                    `extractionMethodUsed` TEXT NOT NULL,
                    `layoutAdjusted` INTEGER NOT NULL,
                    `hasVisualElements` INTEGER NOT NULL,
                    `visualLabelsJson` TEXT NOT NULL,
                    `blocksJson` TEXT NOT NULL,
                    `unclearSegmentsJson` TEXT NOT NULL,
                    `qualityStatus` TEXT NOT NULL,
                    `verificationNotes` TEXT NOT NULL,
                    `personalNote` TEXT NOT NULL,
                    `isEdited` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    FOREIGN KEY(`documentId`) REFERENCES `translated_documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_translated_pages_documentId` ON `translated_pages` (`documentId`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_translated_pages_documentId_pageNumber` ON `translated_pages` (`documentId`, `pageNumber`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `upsc_terminology_dictionary` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `subjectCategory` TEXT NOT NULL,
                    `englishTerm` TEXT NOT NULL,
                    `gujaratiTerm` TEXT NOT NULL,
                    `includeEnglishInParentheses` INTEGER NOT NULL,
                    `isDefault` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_upsc_terminology_dictionary_subjectCategory` ON `upsc_terminology_dictionary` (`subjectCategory`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_upsc_terminology_dictionary_englishTerm_subjectCategory` ON `upsc_terminology_dictionary` (`englishTerm`, `subjectCategory`)")
        }
    }

    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DROP TABLE IF EXISTS `translated_pages`")
            db.execSQL("DROP TABLE IF EXISTS `translated_documents`")
            db.execSQL("DROP TABLE IF EXISTS `upsc_terminology_dictionary`")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `examCategory` TEXT NOT NULL DEFAULT 'UPSC'")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `statementsJson` TEXT NOT NULL DEFAULT '[]'")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `extraOptionsJson` TEXT NOT NULL DEFAULT '[]'")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `additionalNotes` TEXT NOT NULL DEFAULT ''")
        }
    }

    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `exams` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `shortCode` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `examDateIso` TEXT NOT NULL,
                    `colorHex` TEXT NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `isDefault` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            val now = System.currentTimeMillis()
            db.execSQL(
                "INSERT OR IGNORE INTO `exams` (`id`, `name`, `shortCode`, `description`, `examDateIso`, `colorHex`, `sortOrder`, `isDefault`, `createdAt`) VALUES (1, 'UPSC', 'UPSC', 'Union Public Service Commission', '', '#9255F5', 1, 1, $now)"
            )
            db.execSQL(
                "INSERT OR IGNORE INTO `exams` (`id`, `name`, `shortCode`, `description`, `examDateIso`, `colorHex`, `sortOrder`, `isDefault`, `createdAt`) VALUES (2, 'GPSC', 'GPSC', 'Gujarat Public Service Commission', '', '#38BDF8', 2, 1, $now)"
            )
            db.execSQL("ALTER TABLE `subjects` ADD COLUMN `examId` INTEGER")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_subjects_examId` ON `subjects` (`examId`)")
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `examId` INTEGER")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_pyq_questions_examId` ON `pyq_questions` (`examId`)")
            db.execSQL("UPDATE `pyq_questions` SET `examId` = 1 WHERE UPPER(`examCategory`) = 'UPSC' OR UPPER(`examName`) LIKE '%UPSC%'")
            db.execSQL("UPDATE `pyq_questions` SET `examId` = 2 WHERE UPPER(`examCategory`) = 'GPSC' OR UPPER(`examName`) LIKE '%GPSC%'")
        }
    }

    val MIGRATION_6_7: Migration = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `richMediaJson` TEXT NOT NULL DEFAULT '{}'")
        }
    }

    val MIGRATION_7_8: Migration = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `subjects` ADD COLUMN `englishAlias` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `microthemes` ADD COLUMN `englishAlias` TEXT NOT NULL DEFAULT ''")

            for (subj in com.example.data.seed.MicrothemeSeedData.subjects) {
                db.execSQL(
                    "UPDATE `subjects` SET `name` = ?, `gujaratiName` = ?, `englishAlias` = ? WHERE `id` = ? AND `isCustom` = 0",
                    arrayOf<Any>(subj.name, subj.gujaratiName, subj.englishAlias, subj.id)
                )
            }
            for (micro in com.example.data.seed.MicrothemeSeedData.microthemes) {
                db.execSQL(
                    "UPDATE `microthemes` SET `name` = ?, `englishAlias` = ? WHERE `id` = ? AND `isCustom` = 0",
                    arrayOf<Any>(micro.name, micro.englishAlias, micro.id)
                )
            }
        }
    }

    val MIGRATION_8_9: Migration = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `library_folders` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `library_folders` ADD COLUMN `isHidden` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `library_folders` ADD COLUMN `categoryGroup` TEXT NOT NULL DEFAULT 'STUDY'")
            db.execSQL("ALTER TABLE `library_folders` ADD COLUMN `topicId` INTEGER")
            db.execSQL("ALTER TABLE `library_folders` ADD COLUMN `description` TEXT NOT NULL DEFAULT ''")
            db.execSQL("UPDATE `library_folders` SET `sortOrder` = `id` WHERE `sortOrder` = 0")

            db.execSQL("ALTER TABLE `library_files` ADD COLUMN `localFilePath` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `library_files` ADD COLUMN `thumbnailPath` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `library_files` ADD COLUMN `fileSizeBytes` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `library_files` ADD COLUMN `pageCount` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `library_files` ADD COLUMN `isFavorite` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `library_files` ADD COLUMN `contentHash` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `library_files` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_9_10: Migration = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `capsules` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `summary` TEXT NOT NULL,
                    `content` TEXT NOT NULL,
                    `subjectId` INTEGER,
                    `isPremium` INTEGER NOT NULL,
                    `isRead` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_capsules_subjectId` ON `capsules` (`subjectId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_capsules_isRead` ON `capsules` (`isRead`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_capsules_updatedAt` ON `capsules` (`updatedAt`)")
        }
    }

    val MIGRATION_10_11: Migration = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Notebook Digitization tables (additive only; no existing table touched).
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS `notebooks` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `subject` TEXT NOT NULL,
                    `topic` TEXT NOT NULL,
                    `language` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )"""
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notebooks_updatedAt` ON `notebooks` (`updatedAt`)")
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS `notebook_pages` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `notebookId` INTEGER NOT NULL,
                    `pageNumber` INTEGER NOT NULL,
                    `originalImagePath` TEXT NOT NULL,
                    `extractedText` TEXT NOT NULL,
                    `correctedText` TEXT NOT NULL,
                    `searchableText` TEXT NOT NULL,
                    `wordBoxesJson` TEXT NOT NULL,
                    `engineConfidence` INTEGER NOT NULL,
                    `lowConfidence` INTEGER NOT NULL,
                    `processingStatus` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    FOREIGN KEY(`notebookId`) REFERENCES `notebooks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )"""
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_notebook_pages_notebookId` ON `notebook_pages` (`notebookId`)")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_notebook_pages_notebookId_pageNumber` ON `notebook_pages` (`notebookId`, `pageNumber`)"
            )
            // Content-table FTS4 index over notebook_pages.searchableText.
            // unicode61 is required so Gujarati/Hindi letters tokenize as words
            // (the default simple tokenizer treats non-ASCII as separators).
            db.execSQL(
                "CREATE VIRTUAL TABLE IF NOT EXISTS `notebook_search` USING fts4(`searchableText`, content=`notebook_pages`, tokenize=unicode61)"
            )
            // Keep the FTS index in sync with the content table (ai AFTER INSERT,
            // bd/bu BEFORE DELETE/UPDATE, au AFTER UPDATE — see below).
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `notebook_search_ai` AFTER INSERT ON `notebook_pages` " +
                    "BEGIN INSERT INTO `notebook_search`(rowid, `searchableText`) VALUES (new.`id`, new.`searchableText`); END"
            )
            // Plain DML (no FTS4 'delete' command): BEFORE DELETE/UPDATE still
            // sees the old content rows an external-content index reads, and
            // the special 'delete' insert is rejected by some SQLite builds.
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `notebook_search_bd` BEFORE DELETE ON `notebook_pages` " +
                    "BEGIN DELETE FROM `notebook_search` WHERE rowid = old.`id`; END"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `notebook_search_bu` BEFORE UPDATE ON `notebook_pages` " +
                    "BEGIN DELETE FROM `notebook_search` WHERE rowid = old.`id`; END"
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS `notebook_search_au` AFTER UPDATE ON `notebook_pages` " +
                    "BEGIN INSERT INTO `notebook_search`(rowid, `searchableText`) VALUES(new.`id`, new.`searchableText`); END"
            )
        }
    }

    val MIGRATION_11_12: Migration = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Practice annotations (additive only; no existing table touched).
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS `question_annotations` (
                    `questionId` INTEGER NOT NULL,
                    `highlightsJson` TEXT NOT NULL,
                    `strokesJson` TEXT NOT NULL,
                    `photosJson` TEXT NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`questionId`),
                    FOREIGN KEY(`questionId`) REFERENCES `pyq_questions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )"""
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_question_annotations_questionId` ON `question_annotations` (`questionId`)"
            )
        }
    }

    val MIGRATION_12_13: Migration = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Every pre-existing question becomes UNVERIFIED; status may change
            // only through the user's explicit VERIFIED action.
            db.execSQL("UPDATE `pyq_questions` SET `verificationStatus` = 'NOT_VERIFIED', `needsReview` = 1")
        }
    }

    val MIGRATION_13_14: Migration = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // How to approach/solve the question (editor picker, optional).
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `solutionMethod` TEXT NOT NULL DEFAULT ''")
        }
    }

    val MIGRATION_14_15: Migration = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Manual duplicate overrides for the "🔁 ફક્ત ડુપ્લિકેટ" view.
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `duplicateOverride` INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_15_16: Migration = object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Prelims / Mains stage. Existing rows are all Prelims data.
            db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `stage` TEXT NOT NULL DEFAULT 'PRELIMS'")
        }
    }

    val MIGRATION_16_17: Migration = object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Mains gets its own copy of every Prelims subject and microtheme (id + base).
            db.execSQL(MainsSyllabusCopySql.SUBJECTS)
            db.execSQL(MainsSyllabusCopySql.MICROTHEMES)
            // Questions already filed under MAINS move onto the Mains copies, with their links.
            db.execSQL(
                "UPDATE question_microtheme_links SET microthemeId = microthemeId + ${MainsSyllabusCopySql.BASE} " +
                    "WHERE microthemeId < ${MainsSyllabusCopySql.BASE} AND questionId IN " +
                    "(SELECT id FROM pyq_questions WHERE stage = 'MAINS')"
            )
            db.execSQL(
                "UPDATE pyq_questions SET subjectId = subjectId + ${MainsSyllabusCopySql.BASE} " +
                    "WHERE stage = 'MAINS' AND subjectId IS NOT NULL AND subjectId < ${MainsSyllabusCopySql.BASE}"
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
        MIGRATION_9_10,
        MIGRATION_10_11,
        MIGRATION_11_12,
        MIGRATION_12_13,
        MIGRATION_13_14,
        MIGRATION_14_15,
        MIGRATION_15_16,
        MIGRATION_16_17
    )
}

@Database(
    entities = [
        ExamEntity::class,
        SubjectEntity::class,
        TopicEntity::class,
        SubtopicEntity::class,
        MicrothemeEntity::class,
        PyqQuestionEntity::class,
        QuestionMicrothemeCrossRef::class,
        PyqLinkEntity::class,
        FlashcardDeckEntity::class,
        FlashcardEntity::class,
        FlashcardReviewHistoryEntity::class,
        StudyTaskEntity::class,
        TargetExamEntity::class,
        PracticeSessionEntity::class,
        UserQuestionResponseEntity::class,
        MainsAnswerEntity::class,
        CapsuleEntity::class,
        CurrentAffairsEntity::class,
        LibraryFolderEntity::class,
        LibraryFileEntity::class,
        StudyTimeLogEntity::class,
        PyqImportReportEntity::class,
        ImportJobEntity::class,
        DashboardTileConfigEntity::class,
        OmrSheetEntity::class,
        NotebookEntity::class,
        NotebookPageEntity::class,
        NotebookSearchEntity::class,
        QuestionAnnotationEntity::class
    ],
    version = 17,
    exportSchema = false
)
abstract class UpscDatabase : RoomDatabase() {
    abstract fun syllabusDao(): SyllabusDao
    abstract fun pyqDao(): PyqDao
    abstract fun flashcardDao(): FlashcardDao
    abstract fun plannerDao(): PlannerDao
    abstract fun practiceSessionDao(): PracticeSessionDao
    abstract fun mainsAndCurrentAffairsDao(): MainsAndCurrentAffairsDao
    abstract fun libraryDao(): LibraryDao
    abstract fun analyticsAndDashboardDao(): AnalyticsAndDashboardDao
    abstract fun omrDao(): OmrDao
    abstract fun importJobDao(): ImportJobDao
    abstract fun notebookDao(): NotebookDao
    abstract fun notebookPageDao(): NotebookPageDao
    abstract fun questionAnnotationDao(): QuestionAnnotationDao

    companion object {
        @Volatile
        private var INSTANCE: UpscDatabase? = null

        fun getInstance(context: Context): UpscDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    UpscDatabase::class.java,
                    "my_upsc_journey.db"
                )
                    .addMigrations(*DatabaseMigrations.ALL)
                    // WAL keeps reads (the whole UI is Room-Flow driven) responsive while the
                    // startup seed / background import writes are still in flight.
                    .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

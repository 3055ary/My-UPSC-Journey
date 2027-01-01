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


    /**
     * v17 — two things at once:
     *
     * 1) The topic system (TopicEntity / SubtopicEntity) goes away. Every topic's linked
     *    content (PYQs, study tasks, flashcards, current affairs, library files, flashcard
     *    decks) is merged into the corresponding microtheme: the microtheme that shares the
     *    topic's subject and name (or English alias) if one exists, otherwise a new custom
     *    microtheme with the topic's name and notes (subtopic lines folded in). Subtopics and
     *    the topic table itself are dropped once the merge completes. Note: mains answers and
     *    library folders have no microtheme link column in the schema, so their topicId is only
     *    cleared — their content is kept as-is.
     *
     * 2) Mains gets its own copy of every Prelims subject and microtheme (id + base).
     *    Questions already filed under MAINS move onto the Mains copies, with their links.
     */
    val MIGRATION_16_17: Migration = object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            data class TopicRow(val id: Long, val subjectId: Long, val name: String, val notes: String)
            data class SubtopicRow(val topicId: Long, val name: String, val notes: String)
            data class MicroRow(val id: Long, val subjectId: Long, val srNo: Int, val name: String, val notes: String, val englishAlias: String)

            fun readTopics(db: SupportSQLiteDatabase): List<TopicRow> {
                val rows = mutableListOf<TopicRow>()
                db.query("SELECT id, subjectId, name, notes FROM topics ORDER BY id ASC", arrayOf<Any?>()).use { c ->
                    while (c.moveToNext()) {
                        rows.add(TopicRow(c.getLong(0), c.getLong(1), c.getString(2) ?: "", c.getString(3) ?: ""))
                    }
                }
                return rows
            }

            fun readSubtopics(db: SupportSQLiteDatabase): Map<Long, List<SubtopicRow>> {
                val rows = mutableListOf<SubtopicRow>()
                db.query("SELECT topicId, name, notes FROM subtopics ORDER BY id ASC", arrayOf<Any?>()).use { c ->
                    while (c.moveToNext()) {
                        rows.add(SubtopicRow(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: ""))
                    }
                }
                return rows.groupBy({ it.topicId }, { it })
            }

            fun readMicros(db: SupportSQLiteDatabase): List<MicroRow> {
                val rows = mutableListOf<MicroRow>()
                db.query("SELECT id, subjectId, srNo, name, notes, englishAlias FROM microthemes ORDER BY id ASC", arrayOf<Any?>()).use { c ->
                    while (c.moveToNext()) {
                        rows.add(MicroRow(c.getLong(0), c.getLong(1), c.getInt(2), c.getString(3) ?: "", c.getString(4) ?: "", c.getString(5) ?: ""))
                    }
                }
                return rows
            }

            fun matchesName(micro: MicroRow, topicName: String): Boolean {
                val norm = topicName.trim().lowercase()
                if (norm.isBlank()) return false
                if (micro.name.trim().lowercase() == norm) return true
                return micro.englishAlias.split(",").map { it.trim().lowercase() }.contains(norm)
            }

            // Canonical Reasoning microthemes (ids stable with the fresh-install seed).
            // Insert-once so the fold below matches topic names onto these ids instead of
            // minting duplicate custom microthemes — fresh installs take them from the seed.
            com.example.data.seed.MicrothemeSeedData.reasoningMicrothemes.forEach { seed ->
                db.execSQL(
                    "INSERT OR IGNORE INTO microthemes (id, subjectId, srNo, name, historicalQuestionCount, notes, isBookmarked, isMastered, isCustom, englishAlias) " +
                        "VALUES (?, 13, ?, ?, 0, '', 0, 0, 0, ?)",
                    arrayOf<Any?>(seed.id, seed.srNo, seed.name, seed.englishAlias)
                )
            }

            val micros = readMicros(db).toMutableList()
            val topics = readTopics(db)
            val subtopicsByTopic = readSubtopics(db)
            if (topics.isNotEmpty()) {
                val topicMap = mutableMapOf<Long, Pair<Long, String>>() // topicId -> (microthemeId, microthemeName)
                var nextId = (micros.maxOfOrNull { it.id } ?: 3000L) + 1L
                for (topic in topics) {
                    if (topic.name.isBlank()) continue
                    val match = micros.firstOrNull { m -> m.subjectId == topic.subjectId && matchesName(m, topic.name) }
                    if (match != null) {
                        topicMap[topic.id] = match.id to match.name
                        continue
                    }
                    val subNotes = subtopicsByTopic[topic.id].orEmpty()
                    val notes = buildString {
                        val topicNote = topic.notes.trim()
                        if (topicNote.isNotBlank()) append(topicNote).append('\n')
                        subNotes.forEach { sub ->
                            if (sub.name.isNotBlank()) {
                                append("• ").append(sub.name.trim())
                                if (sub.notes.isNotBlank()) append(" — ").append(sub.notes.trim())
                                append('\n')
                            }
                        }
                    }.trim()
                    val srNo = micros.filter { it.subjectId == topic.subjectId }.maxOfOrNull { it.srNo }?.plus(1) ?: 1
                    db.execSQL(
                        "INSERT INTO microthemes (id, subjectId, srNo, name, historicalQuestionCount, notes, isBookmarked, isMastered, isCustom, englishAlias) " +
                            "VALUES (?, ?, ?, ?, 0, ?, 0, 0, 1, '')",
                        arrayOf<Any?>(nextId, topic.subjectId, srNo, topic.name.trim(), notes)
                    )
                    micros.add(MicroRow(nextId, topic.subjectId, srNo, topic.name.trim(), notes, ""))
                    topicMap[topic.id] = nextId to topic.name.trim()
                    nextId += 1L
                }

                for ((topicId, pair) in topicMap) {
                    val (microId, microName) = pair
                    // PYQs linked to this topic: link them to the microtheme, then
                    // rewrite the free-text topicName trace to the microtheme name.
                    db.execSQL(
                        "INSERT OR IGNORE INTO question_microtheme_links (questionId, microthemeId) " +
                            "SELECT id, ? FROM pyq_questions WHERE topicId = ?",
                        arrayOf<Any?>(microId, topicId)
                    )
                    db.execSQL(
                        "UPDATE pyq_questions SET topicName = ?, topicId = NULL WHERE topicId = ?",
                        arrayOf<Any?>(microName, topicId)
                    )
                    db.execSQL("UPDATE study_tasks SET microthemeId = ?, topicId = NULL WHERE topicId = ?",
                        arrayOf<Any?>(microId, topicId))
                    db.execSQL("UPDATE flashcard_decks SET microthemeId = ?, topicId = NULL WHERE topicId = ?",
                        arrayOf<Any?>(microId, topicId))
                    db.execSQL("UPDATE flashcards SET microthemeId = ?, topicId = NULL WHERE topicId = ?",
                        arrayOf<Any?>(microId, topicId))
                    db.execSQL("UPDATE current_affairs SET microthemeId = ?, topicId = NULL WHERE topicId = ?",
                        arrayOf<Any?>(microId, topicId))
                    db.execSQL("UPDATE library_files SET microthemeId = ?, topicId = NULL WHERE topicId = ?",
                        arrayOf<Any?>(microId, topicId))
                    // No microtheme link column exists — content kept, linkage dropped.
                    db.execSQL("UPDATE mains_answers SET topicId = NULL WHERE topicId = ?",
                        arrayOf<Any?>(topicId))
                    db.execSQL("UPDATE library_folders SET topicId = NULL WHERE topicId = ?",
                        arrayOf<Any?>(topicId))
                }
            }
            db.execSQL("DROP TABLE IF EXISTS subtopics")
            db.execSQL("DROP TABLE IF EXISTS topics")

            // The entities no longer have topicId, so the columns themselves must
            // go too — clearing the values (above) is not enough: Room validates
            // the migrated schema against the entities on open and rejects extra
            // columns, which crashed every v15/v16 -> v17 upgrade on startup.
            for (table in TOPIC_ID_TABLES) {
                dropColumnIfPresent(db, table, "topicId")
            }

            // ---- (2) Mains copies of every Prelims subject/microtheme ----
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

    /**
     * Tables that carried the dropped `topicId` column before v17. The v16→v17
     * migration originally only cleared the values (`topicId = NULL`) and dropped
     * the topics/subtopics tables — but Room validates the migrated schema
     * against the entities on open, and the entities no longer have `topicId`,
     * so the leftover columns made every upgrade from v15/v16 crash on startup
     * ("Migration didn't properly handle …") while fresh installs (created
     * directly at the new schema) worked fine. The column itself must go.
     * `topicId` was a plain nullable column on all eight tables (no foreign
     * key, no index, never part of a key), which keeps the removal simple.
     */
    private val TOPIC_ID_TABLES = listOf(
        "pyq_questions",
        "study_tasks",
        "flashcard_decks",
        "flashcards",
        "current_affairs",
        "library_files",
        "mains_answers",
        "library_folders"
    )

    private fun tableColumnNames(db: SupportSQLiteDatabase, table: String): List<String> {
        val names = mutableListOf<String>()
        db.query("PRAGMA table_info(`$table`)", arrayOf<Any?>()).use { cursor ->
            val nameColumn = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                cursor.getString(nameColumn)?.let { names.add(it) }
            }
        }
        return names
    }

    /** True when any index on [table] includes [column] (DROP COLUMN would fail). */
    private fun indexUsesColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
        db.query("PRAGMA index_list(`$table`)", arrayOf<Any?>()).use { indexes ->
            val nameColumn = indexes.getColumnIndex("name")
            while (indexes.moveToNext()) {
                val indexName = indexes.getString(nameColumn) ?: continue
                db.query("PRAGMA index_info(`$indexName`)", arrayOf<Any?>()).use { info ->
                    val columnName = info.getColumnIndex("name")
                    while (info.moveToNext()) {
                        if (info.getString(columnName) == column) return true
                    }
                }
            }
        }
        return false
    }

    private fun sqlMentionsWord(sql: String?, word: String): Boolean =
        sql != null && Regex("\\b${Regex.escape(word)}\\b").containsMatchIn(sql)

    /**
     * Drops [column] from [table] when present. Fast path is ALTER … DROP COLUMN
     * (SQLite 3.35+, Android 12+). On older SQLite — or when an index/trigger
     * references the column — the table is recreated from its own DDL with the
     * column segment removed, so surviving columns keep their exact types,
     * defaults and NOT NULL flags (Room's schema check compares all of those).
     */
    fun dropColumnIfPresent(db: SupportSQLiteDatabase, table: String, column: String) {
        val columns = tableColumnNames(db, table)
        if (columns.isEmpty() || column !in columns) return

        var referenced = indexUsesColumn(db, table, column)
        if (!referenced) {
            db.query(
                "SELECT sql FROM sqlite_master WHERE tbl_name = ? AND type IN ('trigger', 'view')",
                arrayOf<Any?>(table)
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    if (sqlMentionsWord(cursor.getString(0), column)) {
                        referenced = true
                        break
                    }
                }
            }
        }
        if (!referenced) {
            try {
                db.execSQL("ALTER TABLE `$table` DROP COLUMN `$column`")
                return
            } catch (error: Exception) {
                // Older SQLite without DROP COLUMN — fall through to recreation.
            }
        }
        recreateTableWithoutColumn(db, table, column, columns)
    }

    private fun recreateTableWithoutColumn(
        db: SupportSQLiteDatabase,
        table: String,
        column: String,
        existingColumns: List<String>
    ) {
        var originalDdl: String? = null
        db.query(
            "SELECT sql FROM sqlite_master WHERE type = 'table' AND name = ?",
            arrayOf<Any?>(table)
        ).use { cursor ->
            if (cursor.moveToFirst()) originalDdl = cursor.getString(0)
        }
        val ddl = originalDdl ?: return

        val indexDdls = mutableListOf<String>()
        db.query(
            "SELECT sql FROM sqlite_master WHERE type = 'index' AND tbl_name = ? AND sql IS NOT NULL",
            arrayOf<Any?>(table)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val sql = cursor.getString(0)
                if (sql != null && !sqlMentionsWord(sql, column)) indexDdls.add(sql)
            }
        }

        val backupTable = "${table}_old_v18"
        val newTable = "${table}_new_v18"
        val keptColumns = existingColumns.filter { it != column }
        val columnList = keptColumns.joinToString(", ") { "`$it`" }

        // legacy_alter_table keeps child foreign-key definitions pointing at the
        // original table name while it is swapped out, so dropping the backup
        // copy cannot cascade-delete rows linked to the recreated table.
        db.execSQL("PRAGMA legacy_alter_table=ON")
        try {
            db.execSQL("DROP TABLE IF EXISTS `$backupTable`")
            db.execSQL("DROP TABLE IF EXISTS `$newTable`")
            db.execSQL("ALTER TABLE `$table` RENAME TO `$backupTable`")
            db.execSQL(transformCreateTableDdl(ddl, table, newTable, column))
            db.execSQL("INSERT INTO `$newTable` ($columnList) SELECT $columnList FROM `$backupTable`")
            db.execSQL("DROP TABLE `$backupTable`")
            db.execSQL("ALTER TABLE `$newTable` RENAME TO `$table`")
            indexDdls.forEach { db.execSQL(it) }
        } finally {
            db.execSQL("PRAGMA legacy_alter_table=OFF")
        }
    }

    /**
     * Rewrites a CREATE TABLE statement for [newTableName] with the [column]
     * definition (and any FK/UNIQUE/CHECK clause mentioning it) removed.
     * Pure string work so this path is unit-testable off-device.
     */
    fun transformCreateTableDdl(ddl: String, table: String, newTableName: String, column: String): String {
        val openParen = ddl.indexOf('(')
        val closeParen = ddl.lastIndexOf(')')
        require(openParen >= 0 && closeParen > openParen) { "Unparsable CREATE TABLE: $ddl" }
        val head = ddl.substring(0, openParen)
            .replace("`$table`", "`$newTableName`")
            .replace(Regex("\\b${Regex.escape(table)}\\b"), newTableName)
        val body = ddl.substring(openParen + 1, closeParen)
        val columnDef = Regex("^\\s*[\"`\\[]?${Regex.escape(column)}[\"`\\]]?(\\s|$)")
        val clauseStart = Regex(
            "^\\s*(FOREIGN\\s+KEY|CONSTRAINT|UNIQUE|CHECK|PRIMARY\\s+KEY)\\b",
            RegexOption.IGNORE_CASE
        )
        val kept = splitTopLevelSql(body).filter { segment ->
            val trimmed = segment.trim()
            if (columnDef.containsMatchIn(trimmed)) {
                false
            } else if (clauseStart.containsMatchIn(trimmed) && sqlMentionsWord(trimmed, column)) {
                false
            } else {
                true
            }
        }
        val suffix = ddl.substring(closeParen + 1)
        return head + "(" + kept.joinToString(", ") { it.trim() } + ")" + suffix
    }

    /** Splits a CREATE TABLE body on top-level commas (paren/quote aware). */
    private fun splitTopLevelSql(body: String): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var inSingle = false
        var inDouble = false
        var inBacktick = false
        var start = 0
        var i = 0
        while (i < body.length) {
            val ch = body[i]
            if (inSingle) {
                if (ch == '\'') {
                    if (i + 1 < body.length && body[i + 1] == '\'') i++ else inSingle = false
                }
            } else if (inDouble) {
                if (ch == '"') inDouble = false
            } else if (inBacktick) {
                if (ch == '`') inBacktick = false
            } else {
                when (ch) {
                    '\'' -> inSingle = true
                    '"' -> inDouble = true
                    '`' -> inBacktick = true
                    '(' -> depth++
                    ')' -> depth--
                    ',' -> if (depth == 0) {
                        parts.add(body.substring(start, i))
                        start = i + 1
                    }
                }
            }
            i++
        }
        parts.add(body.substring(start))
        return parts
    }

    /**
     * v18 — schema-only cleanup: drop any leftover `topicId` columns (see
     * [TOPIC_ID_TABLES]). Idempotent: a no-op on databases that reached v17
     * cleanly, and the rescue path for any database still carrying the columns
     * at v17. No entity changes between v17 and v18.
     */
    val MIGRATION_17_18: Migration = object : Migration(17, 18) {
        override fun migrate(db: SupportSQLiteDatabase) {
            for (table in TOPIC_ID_TABLES) {
                dropColumnIfPresent(db, table, "topicId")
            }
        }
    }

    /**
     * v19 — the topic level: વિષય → ટોપિક → માઇક્રોથીમ → પ્રશ્નો.
     *
     * Creates the `topics` table and links a microtheme to its topic (`microthemes.topicId`,
     * nullable). Existing microthemes keep `topicId = NULL`, i.e. they stay directly under their
     * subject until the user files them under a topic — nothing is invented here. Idempotent:
     * the column/index are only added when missing, so a half-run migration can be re-run.
     */
    val MIGRATION_18_19: Migration = object : Migration(18, 19) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(TopicSchemaSql.CREATE_TOPICS)
            db.execSQL(TopicSchemaSql.CREATE_TOPICS_INDEX)
            if (!tableColumnNames(db, "microthemes").contains("topicId")) {
                db.execSQL(TopicSchemaSql.ADD_MICROTHEME_TOPIC)
            }
            db.execSQL(TopicSchemaSql.CREATE_MICROTHEME_TOPIC_INDEX)
        }
    }

    /**
     * v19 → v20: the question's nature (સ્થિર / મિક્સ). Existing rows start blank = અનિશ્ચિત,
     * so nothing is guessed for questions the user has not classified or checked yet.
     */
    val MIGRATION_19_20: Migration = object : Migration(19, 20) {
        override fun migrate(db: SupportSQLiteDatabase) {
            if (!tableColumnNames(db, "pyq_questions").contains("questionNature")) {
                db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `questionNature` TEXT NOT NULL DEFAULT ''")
            }
        }
    }

    /**
     * v20 → v21: OMR practice can attach a question-paper PDF. Existing sheets
     * start with no PDF (`pdfFilePath = ''`), zero pages and no ink, i.e. they
     * behave exactly as before. Idempotent like the previous migrations.
     */
    val MIGRATION_20_21: Migration = object : Migration(20, 21) {
        override fun migrate(db: SupportSQLiteDatabase) {
            val cols = tableColumnNames(db, "omr_sheets")
            if ("pdfFilePath" !in cols) {
                db.execSQL("ALTER TABLE `omr_sheets` ADD COLUMN `pdfFilePath` TEXT NOT NULL DEFAULT ''")
            }
            if ("pdfName" !in cols) {
                db.execSQL("ALTER TABLE `omr_sheets` ADD COLUMN `pdfName` TEXT NOT NULL DEFAULT ''")
            }
            if ("pdfPageCount" !in cols) {
                db.execSQL("ALTER TABLE `omr_sheets` ADD COLUMN `pdfPageCount` INTEGER NOT NULL DEFAULT 0")
            }
            if ("pdfLastPage" !in cols) {
                db.execSQL("ALTER TABLE `omr_sheets` ADD COLUMN `pdfLastPage` INTEGER NOT NULL DEFAULT 0")
            }
            if ("pdfAnnotationsJson" !in cols) {
                db.execSQL("ALTER TABLE `omr_sheets` ADD COLUMN `pdfAnnotationsJson` TEXT NOT NULL DEFAULT '[]'")
            }
        }
    }

    /** v21 → v22: [ટ્રીક] કી-વર્ડ નોંધ માટે pyq_questions માં નવો કૉલમ. */
    val MIGRATION_21_22: Migration = object : Migration(21, 22) {
        override fun migrate(db: SupportSQLiteDatabase) {
            if (!tableColumnNames(db, "pyq_questions").contains("trickTagsJson")) {
                db.execSQL("ALTER TABLE `pyq_questions` ADD COLUMN `trickTagsJson` TEXT NOT NULL DEFAULT '[]'")
            }
        }
    }

    /**
     * v22 → v23: 3D ટાસ્ક બોર્ડ (task board) tables. The live 3D mind map is gone; its hub slot
     * now holds a kanban board whose steps (task_columns) and 3D cards (task_cards) are persisted.
     * The SQL below is byte-for-byte what Room generates for [TaskColumnEntity] / [TaskCardEntity]
     * — `TaskBoardMigrationTest` pins that down, because a mismatch makes Room refuse the
     * migrated database and the app would fail to open.
     */
    val MIGRATION_22_23: Migration = object : Migration(22, 23) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(TaskBoardSchemaSql.CREATE_TASK_COLUMNS)
            db.execSQL(TaskBoardSchemaSql.CREATE_TASK_COLUMNS_INDEX)
            db.execSQL(TaskBoardSchemaSql.CREATE_TASK_CARDS)
            db.execSQL(TaskBoardSchemaSql.CREATE_TASK_CARDS_COLUMN_INDEX)
            db.execSQL(TaskBoardSchemaSql.CREATE_TASK_CARDS_SUBJECT_INDEX)
            db.execSQL(TaskBoardSchemaSql.CREATE_TASK_CARDS_DUE_INDEX)
            // Seed the four default steps for existing installs. Fresh installs and restores
            // that predate the board are covered by AppRepository.ensureTaskBoardSeeded(), which
            // uses the same DEFAULT_TASK_COLUMNS list, so this is idempotent either way.
            db.execSQL(TaskBoardSchemaSql.INSERT_DEFAULT_COLUMNS)
        }
    }

    val MIGRATION_23_24: Migration = object : Migration(23, 24) {
        override fun migrate(db: SupportSQLiteDatabase) {
            if (!tableColumnNames(db, "dashboard_tiles").contains("linkUrl")) {
                db.execSQL("ALTER TABLE `dashboard_tiles` ADD COLUMN `linkUrl` TEXT NOT NULL DEFAULT ''")
            }
        }
    }

    /**
     * v24 → v25: universal PDF exam extras on `omr_sheets` (question→page map,
     * reader zoom, attempt start time). Existing sheets get the no-map /
     * zoom-1 / not-marked defaults; idempotent like the previous migrations.
     */
    val MIGRATION_24_25: Migration = object : Migration(24, 25) {
        override fun migrate(db: SupportSQLiteDatabase) {
            val cols = tableColumnNames(db, "omr_sheets")
            if ("pdfQuestionPageMapJson" !in cols) {
                db.execSQL("ALTER TABLE `omr_sheets` ADD COLUMN `pdfQuestionPageMapJson` TEXT NOT NULL DEFAULT '{}'")
            }
            if ("pdfZoomLevel" !in cols) {
                db.execSQL("ALTER TABLE `omr_sheets` ADD COLUMN `pdfZoomLevel` REAL NOT NULL DEFAULT 1.0")
            }
            if ("pdfExamStartedAt" !in cols) {
                db.execSQL("ALTER TABLE `omr_sheets` ADD COLUMN `pdfExamStartedAt` INTEGER NOT NULL DEFAULT 0")
            }
        }
    }

    /**
     * v25 → v26: drop the UNIQUE constraint on `pyq_questions.contentHash`.
     *
     * The unique index was preventing the same question (same text + options A/B)
     * from being stored more than once. Bundled banks legitimately contain the same
     * question across different exam years or subject books — the user wants every
     * instance stored. The index is recreated as non-unique so lookups by hash
     * remain fast while duplicates are allowed.
     */
    val MIGRATION_25_26: Migration = object : Migration(25, 26) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Drop the unique index. SQLite doesn't support ALTER INDEX DROP, so we
            // drop and recreate via sqlite_master.
            db.execSQL("DROP INDEX IF EXISTS `index_pyq_questions_contentHash`")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_pyq_questions_contentHash` ON `pyq_questions` (`contentHash`)")
        }
    }

    /**
     * v26 → v27: skipped/dropped questions on `omr_sheets` for the PDF exam
     * palette. Existing sheets start with none dropped; idempotent as usual.
     */
    val MIGRATION_26_27: Migration = object : Migration(26, 27) {
        override fun migrate(db: SupportSQLiteDatabase) {
            if (!tableColumnNames(db, "omr_sheets").contains("droppedQuestionsJson")) {
                db.execSQL("ALTER TABLE `omr_sheets` ADD COLUMN `droppedQuestionsJson` TEXT NOT NULL DEFAULT '[]'")
            }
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
        MIGRATION_16_17,
        MIGRATION_17_18,
        MIGRATION_18_19,
        MIGRATION_19_20,
        MIGRATION_20_21,
        MIGRATION_21_22,
        MIGRATION_22_23,
        MIGRATION_23_24,
        MIGRATION_24_25,
        MIGRATION_25_26,
        MIGRATION_26_27
    )
}

/**
 * The exact SQL of the v18 → v19 topic level ([DatabaseMigrations.MIGRATION_18_19]).
 *
 * It is kept as constants so `TopicHierarchyTest` can compare it, character for character, with
 * the schema Room itself creates for [TopicEntity] and the `microthemes.topicId` index. A
 * mismatch would make Room reject the migrated database and the app would fail to open, which is
 * exactly the failure this pins down.
 */
object TopicSchemaSql {
    const val CREATE_TOPICS: String =
        "CREATE TABLE IF NOT EXISTS `topics` (`id` INTEGER NOT NULL, `subjectId` INTEGER NOT NULL, " +
            "`name` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `isCustom` INTEGER NOT NULL, " +
            "`englishAlias` TEXT NOT NULL, PRIMARY KEY(`id`))"

    const val CREATE_TOPICS_INDEX: String =
        "CREATE INDEX IF NOT EXISTS `index_topics_subjectId` ON `topics` (`subjectId`)"

    const val ADD_MICROTHEME_TOPIC: String =
        "ALTER TABLE `microthemes` ADD COLUMN `topicId` INTEGER"

    const val CREATE_MICROTHEME_TOPIC_INDEX: String =
        "CREATE INDEX IF NOT EXISTS `index_microthemes_topicId` ON `microthemes` (`topicId`)"
}

/**
 * The exact SQL of the v22 → v23 task-board tables ([DatabaseMigrations.MIGRATION_22_23]), kept
 * as constants so `TaskBoardMigrationTest` can compare them with the schema Room itself creates
 * for [TaskColumnEntity] and [TaskCardEntity].
 */
object TaskBoardSchemaSql {
    const val CREATE_TASK_COLUMNS: String =
        "CREATE TABLE IF NOT EXISTS `task_columns` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`name` TEXT NOT NULL, `accentColorHex` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, " +
            "`isSystem` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"

    const val CREATE_TASK_COLUMNS_INDEX: String =
        "CREATE INDEX IF NOT EXISTS `index_task_columns_sortOrder` ON `task_columns` (`sortOrder`)"

    const val CREATE_TASK_CARDS: String =
        "CREATE TABLE IF NOT EXISTS `task_cards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`columnId` INTEGER NOT NULL, `title` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
            "`tag` TEXT NOT NULL, `colorHex` TEXT NOT NULL, `subjectId` INTEGER, `dueDateIso` TEXT, " +
            "`dueTimeMinutes` INTEGER NOT NULL, `priority` TEXT NOT NULL, `progressPercent` INTEGER NOT NULL, " +
            "`subtasksJson` TEXT NOT NULL, `isPinned` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, " +
            "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `completedAt` INTEGER)"

    const val CREATE_TASK_CARDS_COLUMN_INDEX: String =
        "CREATE INDEX IF NOT EXISTS `index_task_cards_columnId` ON `task_cards` (`columnId`)"

    const val CREATE_TASK_CARDS_SUBJECT_INDEX: String =
        "CREATE INDEX IF NOT EXISTS `index_task_cards_subjectId` ON `task_cards` (`subjectId`)"

    const val CREATE_TASK_CARDS_DUE_INDEX: String =
        "CREATE INDEX IF NOT EXISTS `index_task_cards_dueDateIso` ON `task_cards` (`dueDateIso`)"

    /** Existing installs get the four default steps the moment the board tables appear. */
    const val INSERT_DEFAULT_COLUMNS: String =
        "INSERT INTO `task_columns` (`name`, `accentColorHex`, `sortOrder`, `isSystem`, `isArchived`, `createdAt`) VALUES " +
            "('TO-DO', '#E63276', 0, 1, 0, 0), " +
            "('PROGRESS', '#CF9517', 1, 1, 0, 0), " +
            "('DONE', '#2FA0D8', 2, 1, 0, 0), " +
            "('BLOCKER', '#62969F', 3, 1, 0, 0)"
}

@Database(
    entities = [
        ExamEntity::class,
        SubjectEntity::class,
        TopicEntity::class,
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
        QuestionAnnotationEntity::class,
        TaskColumnEntity::class,
        TaskCardEntity::class
    ],
    version = 27,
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
    abstract fun taskBoardDao(): TaskBoardDao

    companion object {
        @Volatile
        private var INSTANCE: UpscDatabase? = null

        fun getInstance(context: Context): UpscDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: try {
                    buildDatabase(context.applicationContext)
                } catch (error: Exception) {
                    // The database failed to open: corruption, a failed migration, or a
                    // schema mismatch. `by lazy` does NOT cache exceptions, so if we let
                    // this throw, the next access (from MainActivity.setContent on the
                    // main thread, after guarded() already swallowed the first failure)
                    // would throw again — uncaught — and crash the app before it renders.
                    //
                    // The app can fully re-seed itself from bundled assets, so a fresh
                    // database is always recoverable. Delete the corrupt file and retry.
                    android.util.Log.e(
                        "UpscDatabase",
                        "Database open failed — deleting and retrying with a fresh database",
                        error
                    )
                    runCatching {
                        val dbFile = context.getDatabasePath("my_upsc_journey.db")
                        dbFile.delete()
                        dbFile.parentFile?.listFiles()?.forEach { f ->
                            if (f.name.startsWith("my_upsc_journey.db")) f.delete()
                        }
                    }
                    buildDatabase(context.applicationContext)
                }.also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): UpscDatabase =
            Room.databaseBuilder(
                context,
                UpscDatabase::class.java,
                "my_upsc_journey.db"
            )
                .addMigrations(*DatabaseMigrations.ALL)
                // Last-resort safety net: if a migration is missing or fails, wipe and
                // recreate rather than crash. The app re-seeds everything from bundled
                // assets on the next launch.
                .fallbackToDestructiveMigration()
                // WAL keeps reads (the whole UI is Room-Flow driven) responsive while the
                // startup seed / background import writes are still in flight.
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                .build()
    }
}

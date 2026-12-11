package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {
    /**
     * Explicit versioned migration strategy.
     * Never use fallbackToDestructiveMigration() so existing user study data is always preserved.
     * Future schema bumps append MIGRATION_1_2, MIGRATION_2_3, etc. here.
     */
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

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}

@Database(
    entities = [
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
        CurrentAffairsEntity::class,
        LibraryFolderEntity::class,
        LibraryFileEntity::class,
        StudyTimeLogEntity::class,
        PyqImportReportEntity::class,
        DashboardTileConfigEntity::class,
        OmrSheetEntity::class
    ],
    version = 2,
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
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PracticeSessionEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.SubjectEntity
import com.example.data.db.UpscDatabase
import com.example.data.db.UserQuestionResponseEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.pyqimport.OfflineSubjectMapper
import com.example.data.repository.AppRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * Second-pass link recovery (practice-session scope) + the import topicName mirror.
 *
 * A practice session run inside a microtheme remembers that scope
 * (`practice_sessions.microthemeFilterId`) even after the question↔microtheme link rows
 * were wiped by the pre-v1.0.145 REPLACE-on-edit bug — so every question answered in
 * such a session can be re-linked, and its subject healed to the microtheme's subject
 * (pre-fix moves left questions under the old subject, invisible on subject screens).
 * The batch picker helper must skip pairs that already exist.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MicrothemeLinkRecoveryTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    private val subjectA = 101L
    private val subjectB = 102L
    private val microId = 2001L
    private val movedMicroId = 2010L     // lives in subject B now; its question sits in A
    private val qPracticed = 3001L       // answered in the microtheme-scoped session
    private val qSubjectless = 3002L     // answered there too, but has no subject yet
    private val qOtherSession = 3003L    // answered only in an unscoped session
    private val qPreLinked = 3004L       // link already present, subject null → healed
    private val qMovedMicro = 3005L      // topicName of a microtheme moved to subject B

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "link_recovery_${UUID.randomUUID()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(testPrefsFile))
        runBlocking {
            db.syllabusDao().upsertSubject(
                SubjectEntity(
                    id = subjectA, name = "History", gujaratiName = "ઇતિહાસ",
                    paperTag = "General", colorHex = "#FF0000", sortOrder = 1
                )
            )
            db.syllabusDao().upsertSubject(
                SubjectEntity(
                    id = subjectB, name = "Art", gujaratiName = "કલા",
                    paperTag = "General", colorHex = "#00FF00", sortOrder = 2
                )
            )
            db.syllabusDao().upsertMicrotheme(
                MicrothemeEntity(
                    id = microId, subjectId = subjectA, srNo = 1,
                    name = "ઐતિહાસિક સ્રોતો", historicalQuestionCount = 0
                )
            )
            db.syllabusDao().upsertMicrotheme(
                MicrothemeEntity(
                    id = movedMicroId, subjectId = subjectB, srNo = 1,
                    name = "ખસેડેલી થીમ", historicalQuestionCount = 0
                )
            )
            db.pyqDao().insertQuestionsIgnore(
                listOf(
                    PyqQuestionEntity(
                        id = qPracticed, questionText = "પ્રશ્ન એક",
                        optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                        subjectId = subjectA, contentHash = "recover-hash-1"
                    ),
                    PyqQuestionEntity(
                        id = qSubjectless, questionText = "પ્રશ્ન બે",
                        optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                        subjectId = null, contentHash = "recover-hash-2"
                    ),
                    PyqQuestionEntity(
                        id = qOtherSession, questionText = "પ્રશ્ન ત્રણ",
                        optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                        subjectId = subjectA, contentHash = "recover-hash-3"
                    ),
                    PyqQuestionEntity(
                        id = qPreLinked, questionText = "પ્રશ્ન ચાર",
                        optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                        subjectId = null, contentHash = "recover-hash-4"
                    ),
                    // Microtheme moved to subject B after this question's link was wiped:
                    // pass 1 (same-subject) misses it; the global fallback must not.
                    PyqQuestionEntity(
                        id = qMovedMicro, questionText = "પ્રશ્ન પાંચ",
                        optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                        subjectId = subjectA, topicName = "ખસેડેલી થીમ",
                        contentHash = "recover-hash-5"
                    )
                )
            )
            // Microtheme-scoped session: answered qPracticed + qSubjectless.
            val scopedSession = db.practiceSessionDao().insertSession(
                PracticeSessionEntity(
                    id = 0, title = "માઇક્રોથીમ પ્રેક્ટિસ", mode = "PYQ_PRACTICE",
                    microthemeFilterId = microId,
                    totalQuestions = 2, attemptedCount = 2, correctCount = 1, incorrectCount = 1,
                    marksObtained = 1.0, maxMarks = 2.0, accuracyPercent = 50.0,
                    durationSeconds = 60, startedAt = 1L
                )
            )
            // Unscoped session (no microtheme): must NOT create links.
            val unscopedSession = db.practiceSessionDao().insertSession(
                PracticeSessionEntity(
                    id = 0, title = "વિષય પ્રેક્ટિસ", mode = "PYQ_PRACTICE",
                    microthemeFilterId = null,
                    totalQuestions = 1, attemptedCount = 1, correctCount = 1, incorrectCount = 0,
                    marksObtained = 1.0, maxMarks = 1.0, accuracyPercent = 100.0,
                    durationSeconds = 30, startedAt = 2L
                )
            )
            db.practiceSessionDao().insertResponses(
                listOf(
                    UserQuestionResponseEntity(sessionId = scopedSession, questionId = qPracticed),
                    UserQuestionResponseEntity(sessionId = scopedSession, questionId = qSubjectless),
                    UserQuestionResponseEntity(sessionId = unscopedSession, questionId = qOtherSession)
                )
            )
            // Pre-existing link whose question has no subject → healed by the pass.
            db.pyqDao().insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(qPreLinked, microId))
        }
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    private fun linkedQuestionIds(): Set<Long> = linkedQuestionIdsFor(microId)

    private fun linkedQuestionIdsFor(microthemeId: Long): Set<Long> = runBlocking {
        db.pyqDao().getLinksForMicrothemeSync(microthemeId).map { it.questionId }.toSet()
    }

    private fun questionSubject(questionId: Long): Long? = runBlocking {
        db.pyqDao().getAllQuestionsSync().first { it.id == questionId }.subjectId
    }

    @Test
    fun practiceScopeRestoresWipedLinksAndHealsSubjects() = runBlocking {
        val restored = repository.recoverLinksFromPracticeSessions()

        // Two questions from the microtheme-scoped session + the moved-microtheme pair;
        // never the unscoped-session one.
        assertEquals(3, restored)
        assertEquals(setOf(qPracticed, qSubjectless, qPreLinked), linkedQuestionIds())
        assertFalse(linkedQuestionIds().contains(qOtherSession))
        // Subject-less linked questions get the microtheme's subject.
        assertEquals(subjectA, questionSubject(qSubjectless))
        assertEquals(subjectA, questionSubject(qPreLinked))
        // Practiced question that already had its subject keeps it.
        assertEquals(subjectA, questionSubject(qPracticed))
        // The moved microtheme's question is re-linked globally AND follows the
        // microtheme's new subject (the pre-fix move left it behind in the old one).
        assertEquals(setOf(qMovedMicro), linkedQuestionIdsFor(movedMicroId))
        assertEquals(subjectB, questionSubject(qMovedMicro))
    }

    @Test
    fun practiceRecoveryRunsOncePerDevice() = runBlocking {
        val first = repository.recoverLinksFromPracticeSessions()
        val second = repository.recoverLinksFromPracticeSessions()

        assertEquals(3, first)
        assertEquals(0, second)
    }

    @Test
    fun batchLinkSkipsExistingPairsAndCountsOnlyNewOnes() = runBlocking {
        val created = repository.linkQuestionsToMicrotheme(
            listOf(qPracticed, qPreLinked, qOtherSession), microId
        )

        // qPreLinked already present → only the two new pairs count.
        assertEquals(2, created)
        assertEquals(setOf(qPracticed, qPreLinked, qOtherSession), linkedQuestionIds())
        // Running it again creates nothing.
        assertEquals(
            0,
            repository.linkQuestionsToMicrotheme(listOf(qPracticed, qPreLinked, qOtherSession), microId)
        )
    }

    @Test
    fun resolveImportTopicNameMirrorsSingleAssignmentOnly() {
        val microthemes = listOf(
            MicrothemeEntity(
                id = 2001L, subjectId = subjectA, srNo = 1,
                name = "ઐતિહાસિક સ્રોતો", historicalQuestionCount = 0
            ),
            MicrothemeEntity(
                id = 2002L, subjectId = subjectA, srNo = 2,
                name = "બીજું નામ", historicalQuestionCount = 0
            )
        )

        // Explicit printed topic always wins.
        assertEquals(
            "પ્રિન્ટેડ ટોપિક",
            OfflineSubjectMapper.resolveImportTopicName("  પ્રિન્ટેડ ટોપિક ", listOf(2001L), microthemes)
        )
        // Blank explicit + exactly one assignment → that microtheme's name.
        assertEquals(
            "ઐતિહાસિક સ્રોતો",
            OfflineSubjectMapper.resolveImportTopicName("", listOf(2001L), microthemes)
        )
        // Multiple assignments stay blank (links are the source of truth).
        assertEquals(
            "",
            OfflineSubjectMapper.resolveImportTopicName("", listOf(2001L, 2002L), microthemes)
        )
        // No assignment → blank.
        assertEquals("", OfflineSubjectMapper.resolveImportTopicName("", emptyList(), microthemes))
        // Unknown id → blank, never a wrong name.
        assertEquals("", OfflineSubjectMapper.resolveImportTopicName("", listOf(9999L), microthemes))
    }
}

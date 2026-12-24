package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.QuestionMicrothemeCrossRef
import com.example.data.db.SubjectEntity
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * One-time recovery of microtheme links wiped by the pre-v1.0.145 REPLACE-on-edit bug.
 * Imports store the matched microtheme name in question.topicName, so the rebuild
 * re-matches topicName against the microtheme's name/alias — same-subject only for
 * questions that carry a subject — and never links an unrelated question. It runs
 * once per device (preferences flag) and is idempotent (link insert IGNOREs).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MicrothemeLinkRepairTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    private val subjectA = 101L
    private val subjectB = 102L
    private val microInA = 2001L       // name match
    private val microAliasInA = 2002L  // englishAlias match
    private val microInB = 2010L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "link_repair_${UUID.randomUUID()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(testPrefsFile))
        runBlocking {
            db.syllabusDao().upsertSubject(
                SubjectEntity(
                    id = subjectA, name = "Subject A", gujaratiName = "વિષય અ",
                    paperTag = "General", colorHex = "#FF0000", sortOrder = 1
                )
            )
            db.syllabusDao().upsertSubject(
                SubjectEntity(
                    id = subjectB, name = "Subject B", gujaratiName = "વિષય બ",
                    paperTag = "General", colorHex = "#00FF00", sortOrder = 2
                )
            )
            db.syllabusDao().upsertMicrotheme(
                MicrothemeEntity(
                    id = microInA, subjectId = subjectA, srNo = 1,
                    name = "જૂનું નામ", historicalQuestionCount = 0
                )
            )
            db.syllabusDao().upsertMicrotheme(
                MicrothemeEntity(
                    id = microAliasInA, subjectId = subjectA, srNo = 2,
                    name = "બીજું નામ", englishAlias = "Second Name", historicalQuestionCount = 0
                )
            )
            db.syllabusDao().upsertMicrotheme(
                MicrothemeEntity(
                    id = microInB, subjectId = subjectB, srNo = 1,
                    name = "બીજા વિષયની થીમ", historicalQuestionCount = 0
                )
            )
            db.pyqDao().insertQuestionsIgnore(
                listOf(
                    // Exact name match inside the right subject → must be linked.
                    PyqQuestionEntity(
                        id = 3001L, questionText = "પ્રશ્ન એક",
                        optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                        subjectId = subjectA, topicName = "જૂનું નામ",
                        sourcePdfName = "history.pdf", contentHash = "repair-hash-1"
                    ),
                    // englishAlias match, different case → must be linked.
                    PyqQuestionEntity(
                        id = 3002L, questionText = "પ્રશ્ન બે",
                        optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                        subjectId = subjectA, topicName = "second name", contentHash = "repair-hash-2"
                    ),
                    // Same topicName but the microtheme lives in another subject → NO link.
                    PyqQuestionEntity(
                        id = 3003L, questionText = "પ્રશ્ન ત્રણ",
                        optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                        subjectId = subjectB, topicName = "જૂનું નામ", contentHash = "repair-hash-3"
                    ),
                    // topicName matches nothing → NO link.
                    PyqQuestionEntity(
                        id = 3004L, questionText = "પ્રશ્ન ચાર",
                        optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                        subjectId = subjectA, topicName = "અસ્તિત્વમાં ન હોય", contentHash = "repair-hash-4"
                    ),
                    // Subject-less question → global exact match allowed.
                    PyqQuestionEntity(
                        id = 3005L, questionText = "પ્રશ્ન પાંચ",
                        optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                        subjectId = null, topicName = "બીજા વિષયની થીમ", contentHash = "repair-hash-5"
                    ),
                    // Blank topicName → skipped.
                    PyqQuestionEntity(
                        id = 3006L, questionText = "પ્રશ્ન છ",
                        optionA = "A", optionB = "B", optionC = "C", optionD = "D",
                        subjectId = subjectA, topicName = "", contentHash = "repair-hash-6"
                    )
                )
            )
        }
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    private fun linkedQuestionIds(microthemeId: Long): Set<Long> = runBlocking {
        db.pyqDao().getLinksForMicrothemeSync(microthemeId).map { it.questionId }.toSet()
    }

    @Test
    fun rebuildLinksQuestionsByTopicName() = runBlocking {
        val created = repository.rebuildMicrothemeLinksFromTopicNames()

        assertEquals(3, created)
        assertEquals(setOf(3001L), linkedQuestionIds(microInA))
        assertEquals(setOf(3002L), linkedQuestionIds(microAliasInA))
        assertEquals(setOf(3005L), linkedQuestionIds(microInB))
        // Subject-scoped: 3003 must NOT leak into subject A's microtheme.
        assertFalse(linkedQuestionIds(microInA).contains(3003L))
        assertFalse(linkedQuestionIds(microAliasInA).contains(3004L))
    }

    @Test
    fun rebuildRunsOnceAndIsIdempotent() = runBlocking {
        val first = repository.rebuildMicrothemeLinksFromTopicNames()
        val second = repository.rebuildMicrothemeLinksFromTopicNames()

        assertEquals(3, first)
        assertEquals(0, second)
    }

    @Test
    fun rebuildDoesNotDuplicateExistingLinks() = runBlocking {
        db.pyqDao().insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(3001L, microInA))

        val created = repository.rebuildMicrothemeLinksFromTopicNames()

        // Only the two missing links are new; 3001→2001 already existed.
        assertEquals(2, created)
        assertEquals(1, linkedQuestionIds(microInA).size)
        assertTrue(linkedQuestionIds(microInA).contains(3001L))
    }

    @Test
    fun statsCountPdfLinkedQuestionsSeparately() = runBlocking {
        // Both questions linked to the same microtheme; only one came from a PDF.
        db.pyqDao().insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(3001L, microInA))
        db.pyqDao().insertQuestionMicrothemeLink(QuestionMicrothemeCrossRef(3002L, microInA))

        val row = db.pyqDao().observeMicrothemeStats().first()
            .first { it.microthemeId == microInA }

        assertEquals(2, row.linkedCount)
        assertEquals(1, row.pdfLinkedCount)
    }
}

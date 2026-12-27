package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
import com.example.data.seed.SubjectCatalogSeed
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

/**
 * The user's own subject list (2026-12-27), in **Prelims and Mains both**:
 *
 * ૧. પ્રાચીન & મધ્યકાલીન ઇતિહાસ ૨. આધુનિક ઇતિહાસ ૩. વિશ્વ ઇતિહાસ ૪. કલા અને સંસ્કૃતિ ૫. સમાજ
 * ૬. ભૂગોળ ૭. રાજ્યવ્યવસ્થા ૮. શાસન વ્યવસ્થા ૯. સામાજિક ન્યાય ૧૦. આંતરરાષ્ટ્રીય સંબંધો
 * ૧૧. આર્થિક વિકાસ ૧૨. કૃષિ ૧૩. વિજ્ઞાન અને ટેકનોલોજી ૧૪. પર્યાવરણ ૧૫. આપત્તિ વ્યવસ્થાપન
 * ૧૬. આંતરિક સુરક્ષા ૧૭. નીતિશાસ્ત્ર ૧૮. કેસ સ્ટડીઝ ૧૯. નિબંધ ૨૦. વિવિધ ૨૧. ગણિત & રીજનીંગ (C-SAT)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SubjectCatalogSeedTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    /** Exactly the names the user wrote, in the order they wrote them. */
    private val expectedNames = listOf(
        "પ્રાચીન & મધ્યકાલીન ઇતિહાસ",
        "આધુનિક ઇતિહાસ",
        "વિશ્વ ઇતિહાસ",
        "કલા અને સંસ્કૃતિ",
        "સમાજ",
        "ભૂગોળ",
        "રાજ્યવ્યવસ્થા",
        "શાસન વ્યવસ્થા",
        "સામાજિક ન્યાય",
        "આંતરરાષ્ટ્રીય સંબંધો",
        "આર્થિક વિકાસ",
        "કૃષિ",
        "વિજ્ઞાન અને ટેકનોલોજી",
        "પર્યાવરણ",
        "આપત્તિ વ્યવસ્થાપન",
        "આંતરિક સુરક્ષા",
        "નીતિશાસ્ત્ર",
        "કેસ સ્ટડીઝ",
        "નિબંધ",
        "વિવિધ",
        "ગણિત & રીજનીંગ (C-SAT)"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "subject_catalog_${UUID.randomUUID()}.preferences_pb")
        prefs = UserPreferencesRepository.createForTesting(testPrefsFile)
        repository = AppRepository(context, db, prefs)
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    @Test
    fun addsTheTwentyOneSubjectsInPrelimsAndMains() = runBlocking {
        val inserted = repository.ensureSubjectCatalogSeeded()

        val prelims = repository.subjectsFlow.first()
        val mains = repository.mainsSubjectsFlow.first()

        assertEquals("21 subjects × 2 stages", 42, inserted)
        assertEquals(expectedNames, prelims.map { it.gujaratiName })
        assertEquals("Mains has the same 21 subjects", expectedNames, mains.map { it.gujaratiName })

        // Prelims keeps ids below the Mains base; each Mains copy is its Prelims twin + base.
        assertEquals(
            prelims.map { it.id + MAINS_SYLLABUS_ID_BASE },
            mains.map { it.id }
        )
        assertTrue(prelims.all { it.id < MAINS_SYLLABUS_ID_BASE })
        assertTrue(mains.all { it.id >= MAINS_SYLLABUS_ID_BASE })

        // Searchable by the English name the user gave in parentheses.
        fun alias(name: String) = prelims.first { it.gujaratiName == name }.englishAlias
        assertTrue(alias("પ્રાચીન & મધ્યકાલીન ઇતિહાસ").contains("P. & M. History"))
        assertTrue(alias("આધુનિક ઇતિહાસ").contains("Modern History"))
        assertTrue(alias("વિશ્વ ઇતિહાસ").contains("World History"))
        assertTrue(alias("કલા અને સંસ્કૃતિ").contains("Art and Culture"))
        assertTrue(alias("સમાજ").contains("Society"))
        assertTrue(alias("ભૂગોળ").contains("Geography"))
        assertTrue(alias("રાજ્યવ્યવસ્થા").contains("Polity"))
        assertTrue(alias("શાસન વ્યવસ્થા").contains("Governance"))
        assertTrue(alias("સામાજિક ન્યાય").contains("Social Justice"))
        assertTrue(alias("આંતરરાષ્ટ્રીય સંબંધો").contains("International Relations"))
        assertTrue(alias("આર્થિક વિકાસ").contains("Economic Development"))
        assertTrue(alias("કૃષિ").contains("Agriculture"))
        assertTrue(alias("વિજ્ઞાન અને ટેકનોલોજી").contains("Science and Technology"))
        assertTrue(alias("પર્યાવરણ").contains("Environment"))
        assertTrue(alias("આપત્તિ વ્યવસ્થાપન").contains("Disaster Management"))
        assertTrue(alias("આંતરિક સુરક્ષા").contains("Internal Security"))
        assertTrue(alias("નીતિશાસ્ત્ર").contains("Ethics"))
        assertTrue(alias("કેસ સ્ટડીઝ").contains("Case Studies"))
        assertTrue(alias("નિબંધ").contains("Essay"))
        assertTrue(alias("વિવિધ").contains("Miscellaneous"))
        assertTrue(alias("ગણિત & રીજનીંગ (C-SAT)").contains("C-SAT"))
        assertTrue(alias("ગણિત & રીજનીંગ (C-SAT)").contains("Reasoning"))

        // No microthemes come with them — the user adds those per subject.
        assertTrue(repository.microthemesFlow.first().isEmpty())
        assertTrue(repository.mainsMicrothemesFlow.first().isEmpty())
    }

    @Test
    fun runningItAgainNeverDuplicatesOrUndoesUserEdits() = runBlocking {
        repository.ensureSubjectCatalogSeeded()

        // The user renames one, deletes one, adds none.
        val renameTarget = repository.subjectsFlow.first().first { it.gujaratiName == "નિબંધ" }
        repository.addOrUpdateSubject(renameTarget.copy(gujaratiName = "નિબંધ (મારું)"))
        val deleteTarget = repository.subjectsFlow.first().first { it.gujaratiName == "વિવિધ" }
        repository.deleteSubject(deleteTarget)

        assertEquals(0, repository.ensureSubjectCatalogSeeded())

        val names = repository.subjectsFlow.first().map { it.gujaratiName }
        assertTrue("the rename stays", names.contains("નિબંધ (મારું)"))
        assertTrue("the delete stays", !names.contains("વિવિધ"))
        assertEquals(20, names.size)
    }

    @Test
    fun theCatalogSurvivesTheEmptySyllabusCleanupAndIsAddedRightAfterIt() = runBlocking {
        // A launch in the real order: bundled seed → cleanup → the user's catalog.
        repository.ensureInitialSeedData()
        assertTrue("the bundled catalog is seeded first", repository.subjectsFlow.first().isNotEmpty())

        assertTrue(repository.applySyllabusResetIfNeeded())

        // v2 of the cleanup also removes the Mains copies the Prelims-only read used to miss.
        assertTrue(repository.subjectsFlow.first().isEmpty())
        assertTrue(repository.mainsSubjectsFlow.first().isEmpty())
        assertTrue(repository.mainsMicrothemesFlow.first().isEmpty())

        repository.ensureSubjectCatalogSeeded()

        assertEquals(expectedNames, repository.subjectsFlow.first().map { it.gujaratiName })
        assertEquals(expectedNames, repository.mainsSubjectsFlow.first().map { it.gujaratiName })
        assertTrue(
            "the old bundled subjects stay gone",
            repository.subjectsFlow.first().none { it.id < SubjectCatalogSeed.PRELIMS_FIRST_ID }
        )
    }
}

package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.UpscDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AppRepository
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
 * The user can arrange subjects and microthemes with the ↑ / ↓ / "#N" controls on the
 * syllabus screens. Those taps are written to subjects.sortOrder and
 * microthemes.srNo, and these tests pin down that the arranged order (a) is the order
 * the app then shows, (b) is counted within the list actually on screen when a filter
 * hides rows, and (c) survives the seed pass that runs on every startup.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CatalogOrderingTest {

    private lateinit var context: Context
    private lateinit var db: UpscDatabase
    private lateinit var repository: AppRepository
    private lateinit var testPrefsFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, UpscDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        testPrefsFile = File(context.cacheDir, "catalog_order_${UUID.randomUUID()}.preferences_pb")
        repository = AppRepository(context, db, UserPreferencesRepository.createForTesting(testPrefsFile))
        runBlocking { repository.ensureInitialSeedData() }
    }

    @After
    fun tearDown() {
        db.close()
        testPrefsFile.delete()
    }

    private suspend fun subjectIdsInOrder(): List<Long> =
        repository.subjectsFlow.first()
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .map { it.id }

    private suspend fun microthemeIdsInSubjectOrder(subjectId: Long): List<Long> =
        repository.microthemesFlow.first()
            .filter { it.subjectId == subjectId }
            .sortedWith(compareBy({ it.srNo }, { it.id }))
            .map { it.id }

    private suspend fun microthemeSrNosInSubjectOrder(subjectId: Long): List<Int> =
        repository.microthemesFlow.first()
            .filter { it.subjectId == subjectId }
            .sortedWith(compareBy({ it.srNo }, { it.id }))
            .map { it.srNo }

    @Test
    fun subjectOrderCanBeMovedAndSurvivesReseeding() = runBlocking {
        val initial = subjectIdsInOrder()
        assertTrue(initial.size >= 5)
        val a = initial[0]
        val b = initial[1]
        val c = initial[2]

        // ↑ on the second subject swaps it past the first.
        repository.reorderSubject(b, delta = -1)
        assertEquals(listOf(b, a, c) + initial.drop(3), subjectIdsInOrder())

        // The pre-existing CatalogManager entry point keeps working on top of it.
        val bRow = repository.subjectsFlow.first().first { it.id == b }
        repository.moveSubjectOrder(bRow, delta = 1)
        assertEquals(initial, subjectIdsInOrder())

        // "#1" jumps a subject straight to the top ...
        repository.setSubjectPosition(c, position = 1)
        val arranged = listOf(c, a, b) + initial.drop(3)
        assertEquals(arranged, subjectIdsInOrder())

        // ... and the startup seed pass must not put it back.
        repository.ensureInitialSeedData()
        assertEquals(arranged, subjectIdsInOrder())
    }

    @Test
    fun subjectReorderUsesVisibleNeighbourWhenFilterActive() = runBlocking {
        val initial = subjectIdsInOrder()
        val a = initial[0]
        val b = initial[1]
        val c = initial[2]
        val d = initial[3]
        val e = initial[4]

        // Only a, c and e are on screen (exam/year filter). ↑ on c must swap it with a —
        // the visible neighbour above it — while hidden b and d keep their own slots.
        repository.reorderSubject(c, delta = -1, visibleIds = listOf(a, c, e))
        val expected = initial.toMutableList().apply {
            this[0] = c
            this[2] = a
            this[4] = e
        }
        assertEquals(expected, subjectIdsInOrder())
        assertEquals(1, subjectIdsInOrder().indexOf(b))
        assertEquals(3, subjectIdsInOrder().indexOf(d))

        // c is now the first visible row and e the last: both steps are no-ops.
        repository.reorderSubject(c, delta = -1, visibleIds = listOf(c, a, e))
        repository.reorderSubject(e, delta = 1, visibleIds = listOf(c, a, e))
        assertEquals(expected, subjectIdsInOrder())
    }

    @Test
    fun microthemeOrderCanBeMovedJumpedAndSurvivesReseeding() = runBlocking {
        val subjectId = subjectIdsInOrder().first()
        val initial = microthemeIdsInSubjectOrder(subjectId)
        assertTrue(initial.size >= 5)
        val a = initial[0]
        val b = initial[1]
        val c = initial[2]
        val d = initial[3]

        val allMicrothemes = repository.microthemesFlow.first()
        val otherSubjectId = subjectIdsInOrder().first { candidate ->
            candidate != subjectId && allMicrothemes.any { it.subjectId == candidate }
        }
        val otherBefore = microthemeIdsInSubjectOrder(otherSubjectId)

        // ↓ on the first microtheme swaps it with the second; numbering stays 1..N.
        repository.reorderMicrotheme(a, delta = 1)
        assertEquals(listOf(b, a, c, d) + initial.drop(4), microthemeIdsInSubjectOrder(subjectId))
        assertEquals((1..initial.size).toList(), microthemeSrNosInSubjectOrder(subjectId))

        // Only this subject was touched.
        assertEquals(otherBefore, microthemeIdsInSubjectOrder(otherSubjectId))

        // "#3" drops it two places down, shifting the rows in between up.
        repository.setMicrothemePosition(a, position = 3)
        val arranged = listOf(b, c, a, d) + initial.drop(4)
        assertEquals(arranged, microthemeIdsInSubjectOrder(subjectId))

        // Boundaries and jumps to the current place change nothing.
        repository.reorderMicrotheme(b, delta = -1)
        repository.reorderMicrotheme(initial.last(), delta = 1)
        repository.setMicrothemePosition(a, position = 3)
        assertEquals(arranged, microthemeIdsInSubjectOrder(subjectId))

        // The startup seed pass must not restore the bundled numbering.
        repository.ensureInitialSeedData()
        assertEquals(arranged, microthemeIdsInSubjectOrder(subjectId))
        assertEquals((1..initial.size).toList(), microthemeSrNosInSubjectOrder(subjectId))
    }

    @Test
    fun microthemeReorderUsesVisibleNeighbourAndPreservesEdits() = runBlocking {
        val subjectId = subjectIdsInOrder().first()
        val initial = microthemeIdsInSubjectOrder(subjectId)
        val a = initial[0]
        val b = initial[1]
        val c = initial[2]
        val d = initial[3]
        val e = initial[4]

        // An edit the user made to a hidden row survives reordering around it.
        val bRow = repository.microthemesFlow.first().first { it.id == b }
        repository.updateMicrotheme(bRow.copy(name = "મારું નામ"))

        repository.reorderMicrotheme(c, delta = -1, visibleIds = listOf(a, c, e))
        val expected = initial.toMutableList().apply {
            this[0] = c
            this[2] = a
            this[4] = e
        }
        assertEquals(expected, microthemeIdsInSubjectOrder(subjectId))
        assertEquals(
            "મારું નામ",
            repository.microthemesFlow.first().first { it.id == b }.name
        )

        // A jump outside the visible list (#99 of 3) is ignored rather than clamped.
        repository.setMicrothemePosition(e, position = 99, visibleIds = listOf(c, a, e))
        assertEquals(expected, microthemeIdsInSubjectOrder(subjectId))
    }

    /** Mains subjects (ids >= MAINS base) were silently ignored by the subject arrows and "#N". */
    @Test
    fun mainsSubjectOrderCanBeMovedAndJumped() = runBlocking {
        fun mainsIds() = runBlocking {
            repository.mainsSubjectsFlow.first()
                .sortedWith(compareBy({ it.sortOrder }, { it.id }))
                .map { it.id }
        }
        val initial = mainsIds()
        assertTrue(initial.size >= 3)
        val a = initial[0]
        val b = initial[1]
        val c = initial[2]

        repository.reorderSubject(b, delta = -1)
        assertEquals(listOf(b, a, c) + initial.drop(3), mainsIds())

        repository.setSubjectPosition(c, position = 1)
        assertEquals(listOf(c, b, a) + initial.drop(3), mainsIds())
    }
}

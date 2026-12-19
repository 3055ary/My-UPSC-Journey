package com.example

import com.example.data.mains.MainsPyqRecord
import com.example.data.mains.mergeMainsPyqCloudWithSeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression: "મેન્સ ના પ્રશ્નો ડિલીટ થતા નથી".
 *
 * The seed bank used to be merged back on every snapshot, so an admin-deleted
 * official PYQ instantly reappeared. The merge must now respect tombstones and
 * never duplicate ids.
 */
class MainsPyqMergeTest {

    private fun seed() = listOf(
        MainsPyqRecord(id = "seed_1", year = 2023, topic = "Polity", questionText = "Q1"),
        MainsPyqRecord(id = "seed_2", year = 2022, topic = "Economy", questionText = "Q2"),
        MainsPyqRecord(id = "seed_3", year = 2021, topic = "Ethics", questionText = "Q3")
    )

    @Test
    fun seedQuestionsAppearWhenCloudIsEmptyAndNothingDeleted() {
        val merged = mergeMainsPyqCloudWithSeed(cloud = emptyList(), seed = seed())
        assertEquals(listOf("seed_1", "seed_2", "seed_3"), merged.map { it.id })
    }

    @Test
    fun cloudQuestionIsNotDuplicatedBySeed() {
        val cloud = listOf(MainsPyqRecord(id = "seed_2", year = 2020, topic = "Cloud copy"))
        val merged = mergeMainsPyqCloudWithSeed(cloud = cloud, seed = seed())
        assertEquals(1, merged.count { it.id == "seed_2" })
        // cloud version wins (its data, not the seed's)
        assertEquals("Cloud copy", merged.first { it.id == "seed_2" }.topic)
        assertTrue(merged.map { it.id }.containsAll(listOf("seed_1", "seed_3")))
    }

    @Test
    fun tombstonedSeedQuestionDoesNotResurrect() {
        val merged = mergeMainsPyqCloudWithSeed(
            cloud = emptyList(),
            seed = seed(),
            deletedIds = setOf("seed_1", "seed_3")
        )
        assertEquals(listOf("seed_2"), merged.map { it.id })
        assertFalse(merged.any { it.id == "seed_1" })
    }

    @Test
    fun tombstoneStillAppliesWhenCloudHasOtherQuestions() {
        val cloud = listOf(MainsPyqRecord(id = "admin_1", year = 2024, topic = "Admin added"))
        val merged = mergeMainsPyqCloudWithSeed(
            cloud = cloud,
            seed = seed(),
            deletedIds = setOf("seed_1")
        )
        assertFalse(merged.any { it.id == "seed_1" })
        assertTrue(merged.any { it.id == "admin_1" })
        assertEquals(listOf("admin_1", "seed_2", "seed_3"), merged.map { it.id })
    }

    @Test
    fun mergedResultIsSortedByYearDescending() {
        val cloud = listOf(MainsPyqRecord(id = "c_2019", year = 2019))
        val merged = mergeMainsPyqCloudWithSeed(cloud = cloud, seed = seed())
        val years = merged.map { it.year }
        assertEquals(years.sortedDescending(), years)
    }

    @Test
    fun deletingEverySeedIdYieldsOnlyCloudQuestions() {
        val cloud = listOf(MainsPyqRecord(id = "only_cloud", year = 2025))
        val merged = mergeMainsPyqCloudWithSeed(
            cloud = cloud,
            seed = seed(),
            deletedIds = setOf("seed_1", "seed_2", "seed_3")
        )
        assertEquals(listOf("only_cloud"), merged.map { it.id })
    }
}

package com.example

import com.example.data.db.PyqQuestionEntity
import com.example.data.mains.MainsPyqRecord
import com.example.data.mains.filterMainsPyqCloud
import com.example.data.mains.mainsBankRecords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MainsStageBankTest {

    private fun row(id: Long, stage: String, year: Int = 2024, paper: String = "GS2") = PyqQuestionEntity(
        id = id,
        questionText = "Discuss topic $id",
        optionA = "",
        optionB = "",
        optionC = "",
        optionD = "",
        contentHash = "",
        examYear = year,
        paper = paper,
        stage = stage
    )

    @Test
    fun mainsBankKeepsOnlyMainsStageNewestFirst() {
        val bank = listOf(
            row(1, "PRELIMS", 2023),
            row(2, "MAINS", 2022, paper = "GS1"),
            row(3, "MAINS", 2024, paper = "essay"),
            row(4, "MAINS", 2023, paper = "GS9")
        )
        val records = bank.mainsBankRecords()
        assertEquals(listOf("pyq_3", "pyq_4", "pyq_2"), records.map { it.id })
        assertEquals(listOf("ESSAY", "GS2", "GS1"), records.map { it.paperType })
    }

    @Test
    fun cloudMainsDropsDeletedAndRemovedCuratedIds() {
        val cloud = listOf(
            MainsPyqRecord(id = "upsc_2024_gs1_1", year = 2024),
            MainsPyqRecord(id = "admin-deleted", year = 2024),
            MainsPyqRecord(id = "cloud-kept", year = 2023)
        )
        val kept = filterMainsPyqCloud(cloud, deletedIds = setOf("admin-deleted"))
        assertEquals(listOf("cloud-kept"), kept.map { it.id })
        assertTrue(kept.none { it.id.startsWith("upsc_") })
    }
}

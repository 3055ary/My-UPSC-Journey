package com.example

import com.example.data.db.PyqQuestionEntity
import com.example.ui.screens.groupPyqsByExamYear
import org.junit.Assert.assertEquals
import org.junit.Test

/** Year grouping used by the "બધું" (Everything) tab of CatalogManagerScreen. */
class CatalogYearGroupingTest {

    private fun q(id: Long, year: Int) = PyqQuestionEntity(
        id = id,
        questionText = "Q$id",
        optionA = "",
        optionB = "",
        optionC = "",
        optionD = "",
        contentHash = "hash_$id",
        examYear = year
    )

    @Test
    fun groupsCountsByYearNewestFirst() {
        val pyqs = listOf(
            q(1, 2023), q(2, 2021), q(3, 2023), q(4, 2024), q(5, 2021)
        )
        val groups = groupPyqsByExamYear(pyqs)
        assertEquals(listOf(2024 to 1, 2023 to 2, 2021 to 2), groups)
    }

    @Test
    fun ignoresUnsetYears() {
        val pyqs = listOf(q(1, 0), q(2, 2022), q(3, -5))
        assertEquals(listOf(2022 to 1), groupPyqsByExamYear(pyqs))
    }

    @Test
    fun emptyInputGivesEmptyGroups() {
        assertEquals(emptyList<Pair<Int, Int>>(), groupPyqsByExamYear(emptyList()))
    }
}

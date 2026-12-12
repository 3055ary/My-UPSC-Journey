package com.example

import com.example.data.db.MicrothemeEntity
import com.example.ui.screens.MicrothemePyqStat
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun microthemesSortedMostToLeastPyqs() {
    val sampleStats = listOf(
      MicrothemePyqStat(MicrothemeEntity(1, 1, 1, "Parliament", 45), "Polity", "#6366F1", 45, 10, 8),
      MicrothemePyqStat(MicrothemeEntity(2, 1, 2, "Fundamental Rights", 52), "Polity", "#6366F1", 52, 12, 10),
      MicrothemePyqStat(MicrothemeEntity(3, 2, 1, "Monetary Policy", 38), "Economics", "#10B981", 38, 5, 4),
      MicrothemePyqStat(MicrothemeEntity(4, 3, 1, "Climatology", 60), "Geography", "#F59E0B", 60, 15, 12)
    )

    val sorted = sampleStats.sortedByDescending { it.pyqCount }
    assertEquals("Climatology", sorted[0].microtheme.name)
    assertEquals(60, sorted[0].pyqCount)
    assertEquals("Fundamental Rights", sorted[1].microtheme.name)
    assertEquals(52, sorted[1].pyqCount)
    assertEquals("Parliament", sorted[2].microtheme.name)
    assertEquals(45, sorted[2].pyqCount)
    assertEquals("Monetary Policy", sorted[3].microtheme.name)
    assertEquals(38, sorted[3].pyqCount)
  }

  @Test
  fun top10And20FiltersWorkCorrectly() {
    val items = (1..35).map { i ->
      MicrothemePyqStat(MicrothemeEntity(i.toLong(), 1, i, "Theme $i", i * 2), "Subject", "#6366F1", i * 2, 0, 0)
    }.sortedByDescending { it.pyqCount }

    val top10 = items.take(10)
    val top20 = items.take(20)
    val top30 = items.take(30)

    assertEquals(10, top10.size)
    assertEquals(20, top20.size)
    assertEquals(30, top30.size)
    assertEquals(70, top10.first().pyqCount) // Theme 35 with 70 PYQs is rank 1
  }
}

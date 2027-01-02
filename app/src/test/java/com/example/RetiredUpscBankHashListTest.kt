package com.example

import com.example.data.seed.RetiredUpscSubjectBank
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The retired subject-wise UPSC bank is gone, but its 1,994 stored content hashes are kept so the
 * one-time purge can delete exactly those rows. This guards the list's shape.
 */
class RetiredUpscBankHashListTest {
    @Test
    fun hashListHasOneDistinctWellFormedHashPerRetiredQuestion() {
        val raw = File("src/main/assets/${RetiredUpscSubjectBank.ASSET_PATH}").readText()
        val hashes = RetiredUpscSubjectBank.parse(raw)
        assertEquals(RetiredUpscSubjectBank.QUESTION_COUNT, hashes.size)
        assertEquals(hashes.size, raw.lines().count { it.isNotBlank() })
        assert(hashes.all { it.matches(Regex("[0-9a-f]{24}")) })
    }
}

package com.example

import com.example.data.backup.DriveBackupPolicy
import com.example.data.backup.DriveFileRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveBackupPolicyTest {

    private fun ref(id: String, name: String = DriveBackupPolicy.FILE_NAME, modified: Long) =
        DriveFileRef(id = id, name = name, sizeBytes = 1024L, modifiedAtMillis = modified)

    @Test
    fun latestBackupFilePicksNewestMatchingName() {
        val latest = DriveBackupPolicy.latestBackupFile(
            listOf(
                ref("old", modified = 100L),
                ref("other.txt", name = "other.txt", modified = 9_999L),
                ref("new", modified = 200L)
            )
        )
        assertEquals("new", latest?.id)
    }

    @Test
    fun latestBackupFileNullWhenNone() {
        assertNull(DriveBackupPolicy.latestBackupFile(emptyList()))
        assertNull(
            DriveBackupPolicy.latestBackupFile(
                listOf(ref("x", name = "something.zip", modified = 1L))
            )
        )
    }

    @Test
    fun parseRfc3339WithAndWithoutMillis() {
        val withMillis = DriveBackupPolicy.parseRfc3339("2026-12-25T19:29:51.123Z")
        val withoutMillis = DriveBackupPolicy.parseRfc3339("2026-12-25T19:29:51Z")
        assertTrue(withMillis > 0L)
        assertEquals(123L, withMillis - withoutMillis)
    }

    @Test
    fun parseRfc3339BlankOrJunkReturnsZero() {
        assertEquals(0L, DriveBackupPolicy.parseRfc3339(null))
        assertEquals(0L, DriveBackupPolicy.parseRfc3339(""))
        assertEquals(0L, DriveBackupPolicy.parseRfc3339("not-a-date"))
    }
}

package com.example

import com.example.data.update.GitHubUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApkDownloadResumeParsingTest {

    @Test
    fun contentRangeParsesResumedPartialResponse() {
        val r = GitHubUpdateChecker.parseContentRange("bytes 1048576-2097151/5000000")
        assertEquals(Triple(1048576L, 2097151L, 5000000L), r)
    }

    @Test
    fun contentRangeWithUnknownTotalAndMalformedValues() {
        assertEquals(-1L, GitHubUpdateChecker.parseContentRange("bytes 10-19/*")?.third)
        assertNull(GitHubUpdateChecker.parseContentRange(null))
        assertNull(GitHubUpdateChecker.parseContentRange("items 1-2/3"))
    }

    @Test
    fun partialMetaRoundTripsEtagAndTotal() {
        val meta = GitHubUpdateChecker.parsePartialMeta("etag=\"abc123\"\ntotal=5000000\n")
        assertEquals("\"abc123\"", meta?.etag)
        assertEquals(5000000L, meta?.total)
    }

    @Test
    fun partialMetaWithoutTotalIsRejected() {
        assertNull(GitHubUpdateChecker.parsePartialMeta("etag=\"x\"\n"))
        assertNull(GitHubUpdateChecker.parsePartialMeta("total=0\n"))
    }

    @Test
    fun partialMetaWithoutEtagStillResumesByTotal() {
        val meta = GitHubUpdateChecker.parsePartialMeta("etag=\ntotal=42\n")
        assertNull(meta?.etag)
        assertEquals(42L, meta?.total)
    }
}

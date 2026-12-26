package com.example

import com.example.data.pyqimport.VerbatimPageCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * A cancelled AI scan used to restart at page 1 when the same PDF was added again — every page
 * was paid for twice. The cache remembers the finished pages of one exact PDF, and these tests
 * pin what "the same PDF", "finished page" and "resume point" mean.
 */
class VerbatimPageCacheTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun cache(now: Long = 1_700_000_000_000L) =
        VerbatimPageCache(File(tmp.root, "verbatim_page_cache")) { now }

    @Test
    fun samePdfGetsTheSameKeyAndDifferentFilesDoNot() {
        val a = VerbatimPageCache.key("GPSC_2026.pdf", 1_000L, 40)
        assertEquals(a, VerbatimPageCache.key("GPSC_2026.pdf", 1_000L, 40))
        // Renamed copy, edited file, different length → a fresh scan.
        assertNotEquals(a, VerbatimPageCache.key("GPSC_2026_copy.pdf", 1_000L, 40))
        assertNotEquals(a, VerbatimPageCache.key("GPSC_2026.pdf", 2_000L, 40))
        assertNotEquals(a, VerbatimPageCache.key("GPSC_2026.pdf", 1_000L, 41))
        // An unknown size falls back to a stable no-size key instead of throwing.
        assertEquals(
            VerbatimPageCache.key("x.pdf", 0L, 3),
            VerbatimPageCache.key("x.pdf", 0L, 3)
        )
    }

    @Test
    fun finishedPagesSurviveAndAreCountedForTheRequestedRange() {
        val first = cache()
        val session = first.open("paper.pdf", 5_000L, 40)
        session.putText(1, "{\"questions\":[]}")
        session.putText(2, "{\"questions\":[]}")
        session.markDone(1)
        session.markDone(2)

        // A brand-new cache instance (i.e. the app was restarted) reads the same progress.
        val again = cache()
        assertEquals(2, again.progress("paper.pdf", 5_000L, 40, 1, 40).donePages)
        assertEquals(2, again.progress("paper.pdf", 5_000L, 40).donePages)
        // Only pages inside the requested page window count.
        assertEquals(1, again.progress("paper.pdf", 5_000L, 40, 2, 40).donePages)
        assertEquals(0, again.progress("paper.pdf", 5_000L, 40, 3, 40).donePages)
        // The raw AI answers come back so the scan can rebuild identical questions.
        val resumed = again.open("paper.pdf", 5_000L, 40)
        assertEquals("{\"questions\":[]}", resumed.textJson(1))
        assertTrue(resumed.isDone(2))
        assertFalse(resumed.isDone(3))
    }

    @Test
    fun resumePointIsThePageAfterTheLastFinishedOne() {
        val cache = cache()
        val session = cache.open("paper.pdf", 5_000L, 40)
        (1..7).forEach {
            session.putText(it, "{}")
            session.markDone(it)
        }
        val progress = cache.progress("paper.pdf", 5_000L, 40)
        assertTrue(progress.hasProgress)
        assertEquals(7, progress.donePages)
        assertEquals(40, progress.totalPages)
        assertEquals(8, progress.nextPage)
    }

    @Test
    fun aFullyScannedPdfIsNotOfferedAsAStopPoint() {
        val cache = cache()
        val session = cache.open("paper.pdf", 5_000L, 3)
        (1..3).forEach {
            session.putText(it, "{}")
            session.markDone(it)
        }
        val progress = cache.progress("paper.pdf", 5_000L, 3)
        assertEquals(3, progress.donePages)
        assertFalse(progress.hasProgress)
        // Nothing saved yet → no resume card either.
        assertFalse(cache.progress("other.pdf", 1L, 10).hasProgress)
    }

    @Test
    fun textAndVisionAnswersOfTheSamePageAreKeptApart() {
        val cache = cache()
        val session = cache.open("paper.pdf", 5_000L, 40)
        session.putText(9, "TEXT")
        assertEquals("TEXT", session.textJson(9))
        assertNull(session.visionJson(9))
        session.putVision(9, "VISION")
        assertEquals("TEXT", session.textJson(9))
        assertEquals("VISION", session.visionJson(9))
    }

    @Test
    fun restartFromScratchClearsOnlyThatPdf() {
        val cache = cache()
        cache.open("a.pdf", 10L, 5).apply { putText(1, "{}"); markDone(1) }
        cache.open("b.pdf", 10L, 5).apply { putText(1, "{}"); markDone(1) }

        cache.clear("a.pdf", 10L, 5)

        assertFalse(cache.progress("a.pdf", 10L, 5).hasProgress)
        assertEquals(0, cache.progress("a.pdf", 10L, 5).donePages)
        assertEquals(1, cache.progress("b.pdf", 10L, 5).donePages)
    }

    @Test
    fun aCorruptCacheFileIsJustACacheMiss() {
        val dir = File(tmp.root, "verbatim_page_cache").apply { mkdirs() }
        val cache = VerbatimPageCache(dir)
        val key = VerbatimPageCache.key("paper.pdf", 5_000L, 40)
        File(dir, "$key.json").writeText("{not json at all")
        assertEquals(0, cache.progress("paper.pdf", 5_000L, 40).donePages)
        val session = cache.open("paper.pdf", 5_000L, 40)
        assertNull(session.textJson(3))
        session.putText(3, "{}")
        session.markDone(3)
        assertEquals(1, cache.progress("paper.pdf", 5_000L, 40).donePages)
    }

    @Test
    fun aCacheFileFromADifferentDocumentIsIgnored() {
        val dir = File(tmp.root, "verbatim_page_cache").apply { mkdirs() }
        val cache = VerbatimPageCache(dir)
        val key = VerbatimPageCache.key("paper.pdf", 5_000L, 40)
        File(dir, "$key.json").writeText(
            """{"version":1,"sourceName":"someone-elses.pdf","sizeBytes":1,"pageCount":2,"updatedAt":0,"pages":{"t1":"{}"},"done":[1]}"""
        )
        assertEquals(0, cache.progress("paper.pdf", 5_000L, 40).donePages)
    }

    @Test
    fun pruningDropsOldAndExtraFilesButKeepsRecentProgress() {
        val dir = File(tmp.root, "verbatim_page_cache").apply { mkdirs() }
        val day = 24L * 60 * 60 * 1000
        val now = 1_800_000_000_000L
        val cache = VerbatimPageCache(dir) { now }

        val oldKey = VerbatimPageCache.key("old.pdf", 1L, 5)
        File(dir, "$oldKey.json").writeText("{}")
        File(dir, "$oldKey.json").setLastModified(now - 40 * day)

        repeat(30) { index ->
            val file = File(dir, "extra$index.json")
            file.writeText("{}")
            file.setLastModified(now - index * 1000L)
        }

        cache.prune()

        assertFalse(File(dir, "$oldKey.json").exists())
        val remaining = dir.listFiles { f -> f.name.endsWith(".json") }?.toList().orEmpty()
        assertTrue(remaining.size <= 24)
        // Newest file (index 0 of the extras) survived.
        assertTrue(remaining.any { it.name == "extra0.json" })
    }
}

package com.example

import com.example.data.seed.MicrothemeSeedData
import com.example.data.seed.PyqSeedLoader
import com.example.data.seed.PyqSeedRecord
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Acceptance tests for the "Reasoning by Bakul Patel (2025)" seed import:
 *  1. NEW GPSC subject "Reasoning" (id 13) exists in the catalog seed.
 *  2. The PDF's "❖" section headings exist as Topic entries, and every seeded
 *     question references exactly one of them.
 *  3. Per-question inline exam tags are extracted into metadata fields
 *     (examTag / examName / examCategory / examYear).
 *  4. Question/option text is file-faithful (no fabricated answers, no decoder
 *     gaps in rows marked VERIFIED, all four options present).
 */
class ReasoningSeedTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun seedFile(): File {
        val candidates = listOf(
            File("src/main/assets/upsc_pyq_seed.json"),
            File("app/src/main/assets/upsc_pyq_seed.json")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("upsc_pyq_seed.json not found; looked in ${candidates.map { it.absolutePath }}")
    }

    private fun records(): List<PyqSeedRecord> =
        json.decodeFromString(seedFile().readText())

    @Test
    fun reasoningSubjectExistsAsGpscCatalogEntry() {
        val subject = MicrothemeSeedData.subjects.firstOrNull { it.id == 13L }
        assertNotNull("Reasoning subject (id 13) must be part of the catalog seed", subject)
        assertEquals("GPSC • Prelims", subject!!.paperTag)
        assertTrue(
            "English alias must include 'Reasoning'",
            subject.englishAlias.contains("Reasoning")
        )
        assertFalse("built-in subject must not be custom", subject.isCustom)
    }

    @Test
    fun seedJsonMeetsImportAcceptanceCriteria() {
        val recs = records()
        assertTrue("expected >= 1000 seeded questions, got ${recs.size}", recs.size >= 1000)

        for (r in recs) {
            // (1) all rows belong to the Reasoning subject
            assertEquals(13L, r.subjectId)
            // (4) faithful, complete MCQ rows
            assertTrue("stub questionText", r.questionText.length >= 8)
            assertTrue(r.optionA.isNotBlank())
            assertTrue(r.optionB.isNotBlank())
            assertTrue(r.optionC.isNotBlank())
            assertTrue(r.optionD.isNotBlank())
            assertEquals("Reasoning by Bakul Patel (2025).pdf", r.sourcePdfName)
            assertTrue(r.sourcePageNumber in 1..239)
            assertTrue(
                r.verificationStatus == "VERIFIED" || r.verificationStatus == "NEEDS_REVIEW"
            )
            assertTrue(r.examCategory in setOf("GPSC", "UPSC", "OTHER"))
            // answers are never fabricated - the source book has no key
            assertEquals("", r.correctOption)
            if (r.verificationStatus == "VERIFIED") {
                val blob = r.questionText + r.optionA + r.optionB + r.optionC + r.optionD
                assertFalse("VERIFIED rows must not contain decoder gaps", blob.contains('\u25a1'))
            }
            // (3) inline exam tags become metadata
            if (r.examTag.isNotBlank()) {
                assertTrue("bad examYear ${r.examYear} for ${r.examTag}", r.examYear in 1990..2030)
                assertTrue(r.examName.isNotBlank())
            }
        }

        val tagged = recs.count { it.examTag.isNotBlank() }
        assertTrue("expected >= 400 questions with extracted exam tags, got $tagged", tagged >= 400)

        val gpscOrUpsc = recs.count { it.examCategory in setOf("GPSC", "UPSC") }
        assertTrue("expected >= 850 GPSC/UPSC rows, got $gpscOrUpsc", gpscOrUpsc >= 850)

        // uniqueness so the hash-dedup import lands exactly once per row
        val keys = recs.map { it.questionText + ' ' + it.optionA + ' ' + it.optionB }
        assertEquals("duplicate seed rows detected", keys.size, keys.toSet().size)
    }

    @Test
    fun seedTopicsMatchReasoningTopicEntriesExactly() {
        val recs = records()
        val usedTopics = recs.mapNotNull { r -> r.topicName.takeIf { it.isNotBlank() } }.toSet()
        assertTrue("questions must reference their section topics", usedTopics.isNotEmpty())

        val seeded = MicrothemeSeedData.reasoningTopics.map { it.name }.toSet()
        assertEquals(7, MicrothemeSeedData.reasoningTopics.size)
        assertTrue(
            MicrothemeSeedData.reasoningTopics.all { it.subjectId == 13L && !it.isCustom }
        )
        for (topic in usedTopics) {
            assertTrue("topic '$topic' missing from MicrothemeSeedData.reasoningTopics", topic in seeded)
        }
    }

    @Test
    fun seedVersionBumpedForReasoningEnrichment() {
        assertEquals(5, PyqSeedLoader.CURRENT_SEED_VERSION)
    }
}

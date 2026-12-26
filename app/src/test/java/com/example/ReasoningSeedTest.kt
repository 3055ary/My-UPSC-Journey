package com.example

import com.example.data.pyqimport.QuestionHashes
import com.example.data.seed.BundledSeedHashes
import com.example.data.seed.MicrothemeSeedData
import com.example.data.seed.PyqSeedRecord
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Acceptance tests for the removed bundled PYQ bank (now test-only at
 * app/src/test/resources/upsc_pyq_seed.json — it no longer ships in the APK):
 *  1. The GPSC "Reasoning" subject (id 13) and the UPSC "Current Affairs" subject
 *     (id 14) exist in the catalog seed.
 *  2. The Reasoning PDF's "❖" section headings exist as microtheme entries, and every
 *     Reasoning question references exactly one of them.
 *  3. Per-question inline exam tags are extracted into metadata fields
 *     (examTag / examName / examCategory / examYear).
 *  4. Question/option text is file-faithful (no fabricated answers, no decoder
 *     gaps in rows marked VERIFIED, all four options present), and every row is
 *     unique under the import hash so the dedupe lands exactly once per row.
 *  5. The UPSC 2013–24 set stays linked to catalog microthemes only.
 */
class ReasoningSeedTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val reasoningPdf = "Reasoning by Bakul Patel (2025).pdf"

    private fun seedFile(): File {
        val candidates = listOf(
            File("src/test/resources/upsc_pyq_seed.json"),
            File("app/src/test/resources/upsc_pyq_seed.json")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("upsc_pyq_seed.json not found; looked in ${candidates.map { it.absolutePath }}")
    }

    private fun records(): List<PyqSeedRecord> =
        json.decodeFromString(seedFile().readText())

    private fun normalizedKey(r: PyqSeedRecord): String =
        (r.questionText + "|" + r.optionA + "|" + r.optionB)
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()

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
    fun currentAffairsSubjectExistsAsCatalogEntry() {
        val subject = MicrothemeSeedData.subjects.firstOrNull { it.id == 14L }
        assertNotNull("Current Affairs subject (id 14) must be part of the catalog seed", subject)
        assertEquals("કરંટ અફેર્સ", subject!!.name)
        assertEquals("Current Affairs", subject.englishAlias)
        assertFalse("built-in subject must not be custom", subject.isCustom)
    }

    @Test
    fun seedJsonMeetsImportAcceptanceCriteria() {
        val recs = records()
        assertEquals("merged bank row count", 2091, recs.size)

        // (4) faithful, complete MCQ rows across the whole file
        for (r in recs) {
            assertTrue("stub questionText: ${r.questionText}", r.questionText.length >= 8)
            assertTrue(r.optionA.isNotBlank())
            assertTrue(r.optionB.isNotBlank())
            assertTrue(r.optionC.isNotBlank())
            assertTrue(r.optionD.isNotBlank())
            assertTrue(
                "bad verificationStatus ${r.verificationStatus}",
                r.verificationStatus == "VERIFIED" || r.verificationStatus == "NEEDS_REVIEW"
            )
        }

        val reasoning = recs.filter { it.sourcePdfName == reasoningPdf }
        val mixed = recs.filter { it.sourcePdfName != reasoningPdf }
        assertEquals(1085, reasoning.size)
        assertEquals(1006, mixed.size)

        // Reasoning set: GPSC reasoning book, answers are never fabricated
        for (r in reasoning) {
            assertEquals("Reasoning rows stay on subject 13", 13L, r.subjectId)
            assertTrue("page out of range: ${r.sourcePageNumber}", r.sourcePageNumber in 1..239)
            assertEquals("the source book has no answer key", "", r.correctOption)
            assertTrue(
                "bad examCategory ${r.examCategory}",
                r.examCategory in setOf("GPSC", "UPSC", "OTHER")
            )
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
        assertEquals(842, reasoning.count { it.verificationStatus == "VERIFIED" })
        val tagged = reasoning.count { it.examTag.isNotBlank() }
        assertTrue("expected >= 400 questions with extracted exam tags, got $tagged", tagged >= 400)
        val gpscOrUpsc = reasoning.count { it.examCategory in setOf("GPSC", "UPSC") }
        assertTrue("expected >= 850 GPSC/UPSC rows, got $gpscOrUpsc", gpscOrUpsc >= 850)

        // UPSC Prelims 2013–24 set: subject remap + microtheme-linked, review-flagged rows
        for (r in mixed) {
            assertTrue(
                "mixed rows on unexpected subject ${r.subjectId}",
                r.subjectId in setOf(1L, 2L, 3L, 6L, 10L, 14L)
            )
            assertEquals("UPSC set is imported as NEEDS_REVIEW", "NEEDS_REVIEW", r.verificationStatus)
            assertTrue("bad examYear ${r.examYear}", r.examYear in 2013..2024)
            assertTrue("microtheme link required: ${r.questionText}", r.microthemeIds.isNotEmpty())
        }
        assertEquals(197, mixed.count { it.subjectId == 14L })

        // uniqueness so the hash-dedup import lands exactly once per row
        val keys = recs.map { normalizedKey(it) }
        assertEquals("duplicate seed rows detected", keys.size, keys.toSet().size)
    }

    @Test
    fun seedTopicsMatchReasoningTopicEntriesExactly() {
        val recs = records()
        val usedTopics = recs.mapNotNull { r -> r.topicName.takeIf { it.isNotBlank() } }.toSet()
        assertTrue("questions must reference their section topics", usedTopics.isNotEmpty())

        val seeded = MicrothemeSeedData.reasoningMicrothemes.map { it.name }.toSet()
        assertEquals(7, MicrothemeSeedData.reasoningMicrothemes.size)
        assertTrue(
            MicrothemeSeedData.reasoningMicrothemes.all { it.subjectId == 13L && !it.isCustom }
        )
        for (topic in usedTopics) {
            assertTrue("topic '$topic' missing from MicrothemeSeedData.reasoningMicrothemes", topic in seeded)
        }
    }

    @Test
    fun seedMicrothemeLinksStayWithinCatalog() {
        val catalogIds = MicrothemeSeedData.microthemes.map { it.id }.toSet()
        assertEquals(284, catalogIds.size)
        for (r in records()) {
            for (mid in r.microthemeIds) {
                assertTrue("unknown microtheme $mid in seed", mid in catalogIds)
            }
        }
    }

    @Test
    fun bundledSeedHashRegistryMatchesAssetExactly() {
        // The APK no longer ships the bank; BundledSeedHashes must still cover every
        // row so AppRepository.purgeBundledSeedQuestions() removes all of them from
        // devices that already received it — and nothing else.
        val recs = records()
        assertEquals(2091, BundledSeedHashes.ALL.size)
        for (r in recs) {
            val hash = QuestionHashes.compute(r.questionText, r.optionA, r.optionB)
            assertTrue(
                "registry missing bundled hash $hash for '${r.questionText.take(40)}'",
                hash in BundledSeedHashes.ALL
            )
        }
    }
}

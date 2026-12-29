package com.example

import com.example.data.db.PyqQuestionEntity
import com.example.data.tricks.TrickKeywordLogic
import com.example.data.tricks.TrickKeywordMatcher
import com.example.data.tricks.TrickKeywordSeed
import com.example.data.tricks.TrickTag
import com.example.data.tricks.TrickTagCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrickKeywordsTest {

    private val keywords = TrickKeywordSeed.keywords

    private fun q(text: String, statements: String = "[]", tags: String = "[]") = PyqQuestionEntity(
        questionText = text,
        optionA = "a", optionB = "b", optionC = "c", optionD = "d",
        contentHash = text.hashCode().toString(),
        statementsJson = statements,
        trickTagsJson = tags
    )

    @Test
    fun seed_matches_pdf_keyword_count_and_marks() {
        assertEquals(26, keywords.size)
        assertEquals(keywords.size, keywords.map { it.id }.toSet().size)
        // PDF ના ✓ નિશાની ધરાવતા: () નામાની, સૌથી, હેતુ, સાથે
        val ticked = keywords.filter { it.expectTrue }.map { it.label }
        assertEquals(listOf("( ) નામાની / ( ) નામથી", "સૌથી", "હેતુ", "સાથે"), ticked)
    }

    @Test
    fun gujarati_word_detected_on_word_boundary_only() {
        assertTrue("k04" in TrickKeywordMatcher.detect("આ માત્ર એક વિધાન છે", keywords))
        // "માત્રા" માં "માત્ર" શબ્દનો ભાગ છે — ન મળવું જોઈએ
        assertFalse("k04" in TrickKeywordMatcher.detect("માત્રા વધે", keywords))
    }

    @Test
    fun alias_form_is_detected_and_longer_form_is_not_split() {
        // "કોઈપણ" એ "કોઈ / કોઈપણ" નો જ કી-વર્ડ — અલગ "કોઈ" તરીકે ન મળવો જોઈએ, પણ એક તરીકે મળે
        assertTrue("k03" in TrickKeywordMatcher.detect("કોઈપણ રાજ્ય", keywords))
        assertTrue("k03" in TrickKeywordMatcher.detect("कोई भी राज्य", keywords))
    }

    @Test
    fun symbol_keyword_detected() {
        assertTrue("k02" in TrickKeywordMatcher.detect("( ) નામાની વિગત", keywords))
    }

    @Test
    fun english_and_hindi_words_detected_case_insensitively() {
        assertTrue("k04" in TrickKeywordMatcher.detect("Only the first is correct", keywords))
        assertTrue("k08" in TrickKeywordMatcher.detect("सभी राज्य सहमत हैं", keywords))
    }

    @Test
    fun auto_detected_keyword_counts_without_any_saved_tag() {
        val question = q("માત્ર 1 સાચું છે", statements = "[\"માત્ર 1 સાચું છે\"]")
        val hits = TrickKeywordLogic.effectiveHits(question, keywords)
        assertTrue(hits.any { it.keywordId == "k04" && it.outcome.isEmpty() })
    }

    @Test
    fun user_removed_auto_keyword_is_excluded() {
        val tags = TrickTagCodec.encode(listOf(TrickTag("k04", off = true)))
        val question = q("માત્ર 1 સાચું છે", tags = tags)
        val hits = TrickKeywordLogic.effectiveHits(question, keywords)
        assertFalse(hits.any { it.keywordId == "k04" })
    }

    @Test
    fun stats_split_hit_miss_pending_and_accuracy() {
        val a = q("માત્ર A", tags = TrickTagCodec.encode(listOf(TrickTag("k04", "T"))))
        val b = q("માત્ર B", tags = TrickTagCodec.encode(listOf(TrickTag("k04", "F"))))
        val c = q("માત્ર C", tags = TrickTagCodec.encode(listOf(TrickTag("k04", ""))))
        val stat = TrickKeywordLogic.buildStats(listOf(a, b, c), keywords).first { it.keyword.id == "k04" }
        assertEquals(3, stat.questionCount)
        assertEquals(1, stat.hitCount)
        assertEquals(1, stat.missCount)
        assertEquals(1, stat.pendingCount)
        assertEquals(50, stat.accuracyPct)
    }

    @Test
    fun accuracy_is_null_when_nothing_recorded() {
        val stat = TrickKeywordLogic.buildStats(listOf(q("માત્ર")), keywords).first { it.keyword.id == "k04" }
        assertNull(stat.accuracyPct)
    }

    @Test
    fun editing_question_text_updates_stats_automatically() {
        val before = TrickKeywordLogic.buildStats(listOf(q("સામાન્ય વિધાન")), keywords)
        assertEquals(0, before.first { it.keyword.id == "k04" }.questionCount)
        val after = TrickKeywordLogic.buildStats(listOf(q("હવે માત્ર આ")), keywords)
        assertEquals(1, after.first { it.keyword.id == "k04" }.questionCount)
    }

    @Test
    fun summary_counts_questions_with_recorded_outcome() {
        val allHit = q("માત્ર", tags = TrickTagCodec.encode(listOf(TrickTag("k04", "T"), TrickTag("k14", "T"))))
        val miss = q("માત્ર", tags = TrickTagCodec.encode(listOf(TrickTag("k04", "F"))))
        val s = TrickKeywordLogic.summary(listOf(allHit, miss, q("કંઈ નહીં")), keywords)
        assertEquals(2, s.taggedQuestions)
        assertEquals(1, s.hitQuestions)
        assertEquals(1, s.missQuestions)
    }

    @Test
    fun single_pass_analyze_matches_stats_and_summary() {
        val qs = listOf(
            q("केवल एक आंकड़े सही हैं"),
            q("any figures are binding", tags = "[{\"k\":\"k03\",\"r\":\"T\"}]"),
            q("कोई भी नियम लागू नहीं")
        )
        val a = TrickKeywordLogic.analyze(qs, keywords)
        assertEquals(TrickKeywordLogic.buildStats(qs, keywords).map { it.questionCount }, a.stats.map { it.questionCount })
        assertEquals(TrickKeywordLogic.summary(qs, keywords), a.summary)
    }

    @Test
    fun whitespace_normalisation_still_matches_across_newlines() {
        val hits = TrickKeywordMatcher.detect("आंकड़ों\n   नहीं", keywords)
        assertTrue(hits.contains("k01"))
    }
}

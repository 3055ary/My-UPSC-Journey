package com.example.data.translator

import com.example.data.db.TerminologyEntryEntity

data class TranslationVerificationResult(
    val status: TranslationQualityStatus,
    val checklist: List<String>,
    val notesSummary: String
)

/**
 * Second-pass deterministic verification engine comparing original source text/blocks
 * against translated output, numeric/date fidelity, unclear text markers, and UPSC glossary rules.
 */
object TranslatorVerificationEngine {

    private val ASCII_OR_GUJ_NUMBER_REGEX = Regex("[0-9૦-૯]+(?:[./-][0-9૦-૯]+)*%?")

    fun normalizeDigitsToAscii(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '૦'..'૯' -> sb.append(('0'.code + (ch.code - '૦'.code)).toChar())
                in '०'..'९' -> sb.append(('0'.code + (ch.code - '०'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun verifyPage(
        originalText: String,
        translatedText: String,
        blocks: List<TranslatedPageBlock>,
        unclearSegments: List<String>,
        dictionary: List<TerminologyEntryEntity>,
        subjectCategory: String,
        layoutAdjusted: Boolean = false
    ): TranslationVerificationResult {
        val checks = mutableListOf<String>()
        var hasUnclear = false
        var needsReview = false

        val cleanOrig = originalText.trim()
        val cleanTrans = translatedText.trim()

        // 1. Empty / missing translation check
        if (cleanOrig.isNotBlank() && cleanTrans.isBlank()) {
            needsReview = true
            checks.add("✗ અનુવાદ ખાલી છે (મૂળ લખાણ મોજૂદ છે)")
        } else if (cleanOrig.isBlank() && cleanTrans.isBlank()) {
            hasUnclear = true
            checks.add("⚠ મૂળ પેજ પર સ્પષ્ટ લખાણ મળ્યું નથી")
        } else {
            checks.add("✓ મુખ્ય અનુવાદ લખાણ પૂર્ણ છે")
        }

        // 2. Unclear marker check
        val unclearMarkersFound = unclearSegments.isNotEmpty() ||
            cleanOrig.contains("[અસ્પષ્ટ]") ||
            cleanTrans.contains("[અસ્પષ્ટ]") ||
            blocks.any { it.isUnclear }
        if (unclearMarkersFound) {
            hasUnclear = true
            checks.add("⚠ અસ્પષ્ટ મૂળ લખાણ ચિહ્નિત છે ([અસ્પષ્ટ]) — કૃપા કરીને ચકાસો")
        } else {
            checks.add("✓ કોઈ અસ્પષ્ટ વિભાગ ચિહ્નિત નથી")
        }

        // 3. Numbers, years, percentages preservation check
        val origNums = ASCII_OR_GUJ_NUMBER_REGEX
            .findAll(normalizeDigitsToAscii(cleanOrig))
            .map { it.value }
            .filter { it.length >= 2 || it.endsWith("%") }
            .toSet()
        val normTrans = normalizeDigitsToAscii(cleanTrans)
        val missingNums = origNums.filter { num -> !normTrans.contains(num) }
        if (missingNums.isNotEmpty()) {
            needsReview = true
            checks.add("⚠ તારીખ/આંકડા ખૂટે છે: ${missingNums.take(4).joinToString(", ")}")
        } else if (origNums.isNotEmpty()) {
            checks.add("✓ બધા ${origNums.size} તારીખ/આંકડા/ટકાવારી જળવાયા છે")
        }

        // 4. Headings & block completeness check
        val missingBlocks = blocks.count { it.originalText.isNotBlank() && it.translatedText.isBlank() && it.rowsTranslated.isEmpty() }
        if (missingBlocks > 0) {
            needsReview = true
            checks.add("⚠ $missingBlocks બ્લોક/ફકરા અનુવાદિત થયા નથી")
        } else if (blocks.isNotEmpty()) {
            checks.add("✓ બધા ${blocks.size} સ્ટ્રક્ચર બ્લોક અને હેડિંગ્સ જળવાયા છે")
        }

        // 5. UPSC Dictionary consistency check
        val relevantDict = dictionary.filter {
            it.subjectCategory.equals(subjectCategory, ignoreCase = true) ||
                subjectCategory.equals("General", ignoreCase = true)
        }
        val missingTerms = relevantDict.filter { entry ->
            cleanOrig.contains(entry.englishTerm, ignoreCase = true) &&
                !cleanTrans.contains(entry.gujaratiTerm, ignoreCase = true) &&
                !cleanTrans.contains(entry.englishTerm, ignoreCase = true)
        }
        if (missingTerms.isNotEmpty()) {
            needsReview = true
            checks.add("⚠ શબ્દકોશ સુસંગતતા તપાસો: ${missingTerms.take(3).joinToString { it.englishTerm }}")
        } else if (relevantDict.isNotEmpty()) {
            checks.add("✓ UPSC/GPSC પરિભાષા શબ્દકોશ સાથે સુસંગત")
        }

        // 6. Layout adjustment disclosure
        if (layoutAdjusted) {
            checks.add("ℹ લાંબા ગુજરાતી લખાણને કારણે ઓવરફ્લો પેજ/રિફ્લો લેઆઉટ લાગુ પડ્યો છે")
        }

        val finalStatus = when {
            hasUnclear -> TranslationQualityStatus.UNCLEAR_SOURCE_TEXT
            needsReview -> TranslationQualityStatus.NEEDS_REVIEW
            layoutAdjusted -> TranslationQualityStatus.LAYOUT_WARNING
            else -> TranslationQualityStatus.VERIFIED_BY_CHECKS
        }

        return TranslationVerificationResult(
            status = finalStatus,
            checklist = checks,
            notesSummary = checks.joinToString("\n")
        )
    }

    /**
     * Applies dictionary parenthesis preference cleanly on an arbitrary translated string when requested.
     */
    fun applyDictionaryFormatting(
        originalText: String,
        translatedText: String,
        dictionary: List<TerminologyEntryEntity>
    ): String {
        var result = translatedText
        dictionary.forEach { entry ->
            if (entry.includeEnglishInParentheses &&
                originalText.contains(entry.englishTerm, ignoreCase = true) &&
                result.contains(entry.gujaratiTerm) &&
                !result.contains(entry.englishTerm, ignoreCase = true)
            ) {
                result = result.replaceFirst(
                    entry.gujaratiTerm,
                    "${entry.gujaratiTerm} (${entry.englishTerm})"
                )
            }
        }
        return result
    }
}

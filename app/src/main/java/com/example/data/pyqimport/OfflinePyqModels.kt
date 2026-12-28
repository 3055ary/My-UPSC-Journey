package com.example.data.pyqimport

import kotlinx.serialization.Serializable

enum class OfflineImportTab(val labelEn: String, val labelGu: String) {
    AI_VERBATIM_PDF("AI Exact PDF → PYQ", "AI સચોટ PDF → PYQ"),
    PDF_UPLOAD("PDF Upload", "PDF અપલોડ (Offline)"),
    BULK_TEXT("Normal Bulk Text", "નોર્મલ બલ્ક ટેક્સ્ટ"),
    STRUCTURED_TEXT("Structured Bulk", "સ્ટ્રક્ચર્ડ બલ્ક"),
    PREVIEW_EDIT("Preview & Save", "પ્રીવ્યુ & સેવ")
}

enum class OfflineExamCategory(val code: String, val label: String) {
    UPSC("UPSC", "UPSC"),
    GPSC("GPSC", "GPSC"),
    OTHER("OTHER", "Other")
}

/**
 * The 13 MCQ question types of the UPSC Prelims (GS Paper-1) taxonomy defined in the
 * reference PDF "UPSC_Prelims_MCQ_Types_2020_2025" (વર્ષ 2020–2025 માટે પ્રશ્ન પ્રકારોનું
 * બહુભાષી સંદર્ભ ચાર્ટ). Every Prelims question of every exam in the app — UPSC, GPSC,
 * DY.SO., STI… — is auto-classified into exactly one of these, in the same order as the
 * PDF, with the same Gujarati + English wording. The PDF's UPSC-only table is applied to
 * the app's whole Prelims bank; no question is left without one of these types.
 *
 * Order mirrors the PDF rows 1–13:
 *  1. 3-Statement Assertion-Reasoning          2. 5 or More Statements
 *  3. 3-Column — How many pairs correct?       4. 3-Column elimination
 *  5. 2-Column — How many pairs correct?       6. 4-Statement elimination
 *  7. 3-Statement elimination                  8. 3-Statement "How many are correct?"
 *  9. 3-Statement pair options                 10. 2-Statement Assertion-Reasoning
 *  11. Standard 2-Statement                    12. Direct / Single-Statement one-liner
 *  13. 2-Column elimination
 */
enum class OfflineQuestionType(val code: String, val label: String, val labelGu: String) {
    THREE_STATEMENT_ASSERT_REASON(
        "THREE_STATEMENT_ASSERT_REASON",
        "3-Statement Assertion-Reasoning (Statement-I, II, III)",
        "3 વિધાન દાવો-કારણ (વિધાન 1, 2, 3)"
    ),
    FIVE_OR_MORE_STATEMENTS(
        "FIVE_OR_MORE_STATEMENTS",
        "5 or More Statements (Elimination-based options)",
        "5 અથવા તેનાથી વધારે વિધાન"
    ),
    THREE_COLUMN_HOW_MANY_CORRECT(
        "THREE_COLUMN_HOW_MANY_CORRECT",
        "3-Column Matching — 'How many pairs are correct?'",
        "3 જોડકા (કોલમ) — કેટલા સાચા છે?"
    ),
    THREE_COLUMN_ELIMINATION(
        "THREE_COLUMN_ELIMINATION",
        "3-Column Matching (Elimination-based options)",
        "3 જોડકા (કોલમ) — એલીમીનેશન"
    ),
    TWO_COLUMN_HOW_MANY_CORRECT(
        "TWO_COLUMN_HOW_MANY_CORRECT",
        "2-Column Matching — 'How many pairs are correct?'",
        "2 કોલમ જોડકા — કેટલા સાચા છે?"
    ),
    FOUR_STATEMENT_ELIMINATION(
        "FOUR_STATEMENT_ELIMINATION",
        "4-Statement (Elimination-based options)",
        "4 વિધાન એલીમીનેશન"
    ),
    THREE_STATEMENT_ELIMINATION(
        "THREE_STATEMENT_ELIMINATION",
        "3-Statement (Elimination-based options)",
        "3 વિધાન એલીમીનેશન"
    ),
    THREE_STATEMENT_HOW_MANY_CORRECT(
        "THREE_STATEMENT_HOW_MANY_CORRECT",
        "3-Statement 'How many are correct?' (Only one/two/all/none)",
        "કેટલા વિધાન સાચા — એક/બે/બધા/કોઈ નહીં"
    ),
    THREE_STATEMENT_PAIR_OPTIONS(
        "THREE_STATEMENT_PAIR_OPTIONS",
        "3-Statement Pair Options (1&2, 2&3, 1&3, All)",
        "3 વિધાન જોડકા વિકલ્પ (1&2, 2&3, 1&3, બધા)"
    ),
    TWO_STATEMENT_ASSERT_REASON(
        "TWO_STATEMENT_ASSERT_REASON",
        "2-Statement Assertion-Reasoning (Statement-I & II)",
        "2 વિધાન દાવો-કારણ (વિધાન 1, 2)"
    ),
    TWO_STATEMENT_STANDARD(
        "TWO_STATEMENT_STANDARD",
        "Standard 2-Statement (1 only, 2 only, Both, Neither)",
        "સ્ટેન્ડર્ડ 2 વિધાન (ફક્ત 1, ફક્ત 2, બંને, એકપણ નહીં)"
    ),
    DIRECT_SINGLE_STATEMENT(
        "DIRECT_SINGLE_STATEMENT",
        "Direct / Single-Statement One-Liner (A, B, C, D)",
        "સીધો એકલું વિધાન (A, B, C, D)"
    ),
    TWO_COLUMN_ELIMINATION(
        "TWO_COLUMN_ELIMINATION",
        "2-Column Matching (Traditional elimination options)",
        "2 કોલમ જોડકા એલીમીનેશન"
    )
}

enum class DraftStatus(val labelGu: String, val labelEn: String) {
    SUCCESSFULLY_PARSED("સફળ (Parsed)", "Successfully Parsed"),
    MISSING_ANSWER("જવાબ બાકી", "Missing Answer"),
    MISSING_OPTIONS("વિકલ્પો અધૂરા", "Missing Options"),
    INCOMPLETE_QUESTION("અધૂરો પ્રશ્ન", "Incomplete Question"),
    DUPLICATE_QUESTION("ડુપ્લિકેટ પ્રશ્ન", "Duplicate Question"),
    NEEDS_REVIEW("ચકાસણી જરૂરી", "Needs Review")
}

enum class DuplicateResolution(val labelGu: String) {
    NOT_DUPLICATE("ડુપ્લિકેટ નથી (ઉમેરો)"),
    SKIP("અવગણો (Skip)"),
    REVIEW("ચકાસો (Review)"),
    SAVE_SEPARATE("અલગ સેવ (Separate)")
}

@Serializable
data class ExtraOptionItem(
    val label: String,
    val text: String
)

@Serializable
data class OfflinePyqDraft(
    val tempId: String,
    val examCategory: String = OfflineExamCategory.UPSC.code,
    val examName: String = "UPSC",
    val examYear: Int = 0,
    val paper: String = "Prelims GS",
    val sourceLabel: String = "",
    /**
     * True when [sourceLabel] is only the name of the imported PDF/photo (stamped by the AI
     * verbatim extractor). Such a label is useful for the import report and preview, but it must
     * never become the saved question's સોર્સ — the user reported "પ્રશ્નો બન્યા બાદ તેના સોર્સ માં
     * તેનું નામ આવે છે". A source the user actually types (preview edit / ડિફોલ્ટ માહિતી) clears it.
     */
    val sourceFromFile: Boolean = false,
    val pageNumber: Int = 0,
    val questionNumber: String = "",
    val subjectId: Long? = null,
    val subjectName: String = "",
    val topicName: String = "",
    val suggestedMicrothemeIds: List<Long> = emptyList(),
    val questionType: String = OfflineQuestionType.DIRECT_SINGLE_STATEMENT.code,
    val solutionMethod: String = "",
    val questionText: String,
    val statements: List<String> = emptyList(),
    val optionA: String = "",
    val optionB: String = "",
    val optionC: String = "",
    val optionD: String = "",
    val extraOptions: List<ExtraOptionItem> = emptyList(),
    val correctOption: String = "",
    val explanation: String = "",
    val additionalNotes: String = "",
    val detectedLanguage: String = "AUTO", // GU, HI, EN, MIXED
    val importMode: String = "BULK_TEXT", // PDF_TEXT, BULK_TEXT, STRUCTURED_TEXT
    val status: DraftStatus = DraftStatus.SUCCESSFULLY_PARSED,
    val statusReasons: List<String> = emptyList(),
    val isDuplicate: Boolean = false,
    val duplicateMatchQuestionId: Long? = null,
    val duplicateMatchPreview: String = "",
    val duplicateResolution: DuplicateResolution = DuplicateResolution.SKIP,
    val attachedImagePaths: List<String> = emptyList(),
    val selected: Boolean = true,
    val reviewedByUser: Boolean = false
) {
    val allOptionPairs: List<Pair<String, String>>
        get() = buildList {
            if (optionA.isNotBlank()) add("A" to optionA)
            if (optionB.isNotBlank()) add("B" to optionB)
            if (optionC.isNotBlank()) add("C" to optionC)
            if (optionD.isNotBlank()) add("D" to optionD)
            extraOptions.filter { it.text.isNotBlank() }.forEach {
                add(it.label.uppercase() to it.text)
            }
        }

    /**
     * True when the user chose to keep this duplicate-flagged question anyway
     * (confirmed NOT a duplicate, or explicitly saved separate): the import
     * must insert it as a new row even when its content hash already exists.
     */
    val forceSaveAsSeparate: Boolean
        get() = isDuplicate && duplicateResolution in setOf(
            DuplicateResolution.SAVE_SEPARATE,
            DuplicateResolution.NOT_DUPLICATE
        )
}

/**
 * Default metadata prefilled on the PYQ Import Center: every question created
 * from the current PDF/photo extraction receives the NON-BLANK values below.
 * A blank/zero/null field is never auto-filled — the extractor's own value
 * (or the empty default) stays exactly as produced, and per-question edits in
 * the preview dialog win over these defaults.
 *
 * Adding a future import field takes three touches and nothing else:
 *  1. add its property here with the "empty" default,
 *  2. apply it in [applyTo] (only when it differs from the default),
 *  3. add its control to the "ડિફોલ્ટ માહિતી" form in PyqImportScreen.
 * Nothing else reads these values, so nothing can drift out of sync.
 */
data class ImportFieldDefaults(
    val year: Int = 0,
    val paper: String = "",
    val subjectId: Long? = null,
    val microthemeIds: List<Long> = emptyList(),
    val source: String = "",
    val questionType: String = "",
    val solutionMethod: String = ""
) {
    /** True when the user filled nothing — then extraction output must stay untouched. */
    val isBlank: Boolean
        get() = year == 0 && paper.isBlank() && subjectId == null &&
            microthemeIds.isEmpty() && source.isBlank() &&
            questionType.isBlank() && solutionMethod.isBlank()

    /** Non-default fields win; default (blank) fields keep the draft's own value. */
    fun applyTo(draft: OfflinePyqDraft): OfflinePyqDraft = if (isBlank) draft else draft.copy(
        examYear = if (year > 0) year else draft.examYear,
        paper = paper.ifBlank { draft.paper },
        subjectId = subjectId ?: draft.subjectId,
        sourceLabel = source.ifBlank { draft.sourceLabel },
        // A source typed here is a real source; the imported file's name never is.
        sourceFromFile = draft.sourceFromFile && source.isBlank(),
        questionType = questionType.ifBlank { draft.questionType },
        solutionMethod = solutionMethod.ifBlank { draft.solutionMethod },
        suggestedMicrothemeIds = (draft.suggestedMicrothemeIds + microthemeIds).distinct()
    )

    fun applyToAll(drafts: List<OfflinePyqDraft>): List<OfflinePyqDraft> =
        if (isBlank) drafts else drafts.map { applyTo(it) }
}

@Serializable
data class PdfSourceItem(
    val id: String,
    val uriString: String,
    val displayName: String,
    val pageCount: Int = 1,
    /** Used to recognise the same PDF when a cancelled scan is resumed. */
    val sizeBytes: Long = 0L
)

data class PdfExtractionOutcome(
    val sourceName: String,
    val totalPagesChecked: Int,
    val drafts: List<OfflinePyqDraft>,
    val scannedOrEmptyPages: List<Int> = emptyList(),
    val garbledEncodingPages: List<Int> = emptyList(),
    val statusMessage: String = ""
)

data class BatchImportProgress(
    val isRunning: Boolean = false,
    val processed: Int = 0,
    val total: Int = 0,
    val phaseLabel: String = ""
) {
    val fraction: Float
        get() = if (total <= 0) 0f else (processed.toFloat() / total).coerceIn(0f, 1f)
}

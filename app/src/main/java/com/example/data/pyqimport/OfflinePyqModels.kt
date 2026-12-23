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

enum class OfflineQuestionType(val code: String, val label: String) {
    STANDARD_MCQ("STANDARD_MCQ", "Standard MCQ"),
    STATEMENT_BASED("STATEMENT_BASED", "Statement-Based"),
    MULTIPLE_STATEMENTS("MULTIPLE_STATEMENTS", "Multiple Statements"),
    CORRECT_INCORRECT_STATEMENTS("CORRECT_INCORRECT_STATEMENTS", "Correct / Incorrect Statements"),
    MATCH_FOLLOWING("MATCH_FOLLOWING", "Match the Following"),
    CHRONOLOGY_SEQUENCE("CHRONOLOGY_SEQUENCE", "Chronology / Sequence"),
    ASSERTION_REASON("ASSERTION_REASON", "Assertion & Reason"),
    CODE_BASED("CODE_BASED", "Code-Based"),
    MULTIPLE_CORRECT_OPTIONS("MULTIPLE_CORRECT_OPTIONS", "Multiple Correct Options"),
    PASSAGE_BASED("PASSAGE_BASED", "Passage-Based"),
    MAP_DIAGRAM_BASED("MAP_DIAGRAM_BASED", "Map / Diagram-Based"),
    MULTILINGUAL_PYQ("MULTILINGUAL_PYQ", "Multilingual (GU / HI / EN)")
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
    val pageNumber: Int = 0,
    val questionNumber: String = "",
    val subjectId: Long? = null,
    val subjectName: String = "",
    val topicName: String = "",
    val suggestedMicrothemeIds: List<Long> = emptyList(),
    val questionType: String = OfflineQuestionType.STANDARD_MCQ.code,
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

@Serializable
data class PdfSourceItem(
    val id: String,
    val uriString: String,
    val displayName: String,
    val pageCount: Int = 1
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

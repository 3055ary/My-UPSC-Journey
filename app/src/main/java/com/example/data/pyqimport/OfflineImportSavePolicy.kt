package com.example.data.pyqimport

/**
 * The one place that decides which values of a preview draft become the saved question.
 *
 * Kept as a pure function so the rule is testable: the AI verbatim extractor stamps the imported
 * PDF/photo name into [OfflinePyqDraft.sourceLabel] only so the report and the preview know where
 * a question came from. The user reported that this file name then shows up as the question's
 * સોર્સ ("પ્રશ્નો બન્યા બાદ તેના સોર્સ માં તેનું નામ આવે છે તે ન આવે એવું બનાવો"), so a file name is
 * never stored as a source — only a source that was actually written (ડિફોલ્ટ માહિતી or the
 * preview editor, which clears [OfflinePyqDraft.sourceFromFile]) is.
 */
internal object OfflineImportSavePolicy {

    /** The સોર્સ column value for a saved question ("" = empty source). */
    fun sourceForSave(draft: OfflinePyqDraft): String =
        if (draft.sourceFromFile) "" else draft.sourceLabel.trim()

    /** The "Source: …" official-key reference — never built from an imported file name. */
    fun officialKeyReferenceForSave(draft: OfflinePyqDraft): String {
        if (draft.sourceFromFile) return ""
        val source = draft.sourceLabel.trim()
        if (source.isEmpty()) return ""
        return if (draft.correctOption.isNotBlank()) "Source: $source" else ""
    }
}

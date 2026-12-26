package com.example.data.pyqimport

import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity

/**
 * Optional ("AI ઓટો વિષય અને પ્રશ્ન પ્રકાર") pass for AI verbatim extraction. When the user has
 * switched it on, every extracted MCQ gets a subject (keyword-guessed when the source does not
 * print one), topic/microthemes from its text, and a question type from its structure.
 * Switched off, drafts are left exactly as extracted.
 */
internal object VerbatimAutoClassifier {

    fun apply(
        drafts: List<OfflinePyqDraft>,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>
    ): List<OfflinePyqDraft> = drafts.map { classify(it, subjects, microthemes) }

    fun classify(
        draft: OfflinePyqDraft,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>
    ): OfflinePyqDraft {
        val options = linkedMapOf(
            "A" to draft.optionA,
            "B" to draft.optionB,
            "C" to draft.optionC,
            "D" to draft.optionD
        )
        val context = "${draft.questionText} ${draft.statements.joinToString(" ")} " +
            "${draft.optionA} ${draft.optionB} ${draft.optionC} ${draft.optionD} ${draft.explanation}"
        val lang = OfflineSubjectMapper.detectScriptLanguage(context)

        val (subjectId, subjectName) = if (draft.subjectId != null) {
            draft.subjectId to draft.subjectName
        } else {
            OfflineSubjectMapper.mapSubject(
                explicitSubject = draft.subjectName,
                questionAndContext = context,
                subjects = subjects,
                allowKeywordGuess = true
            )
        }
        val (topic, microIds) = OfflineSubjectMapper.suggestTopicAndMicrothemes(
            explicitTopic = draft.topicName,
            questionText = draft.questionText,
            explanation = draft.explanation,
            subjectId = subjectId,
            microthemes = microthemes,
            autoSuggestFromBody = true
        )
        val type = OfflinePyqParsers.detectQuestionType(
            stem = draft.questionText,
            statements = draft.statements,
            options = options,
            detectedLanguage = lang
        )
        return draft.copy(
            subjectId = subjectId,
            subjectName = subjectName,
            topicName = topic.ifBlank { draft.topicName },
            suggestedMicrothemeIds = draft.suggestedMicrothemeIds.ifEmpty { microIds },
            questionType = type.code
        )
    }
}

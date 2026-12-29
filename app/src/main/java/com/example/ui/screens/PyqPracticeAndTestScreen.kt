package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.weight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.PyqQuestionEntity
import com.example.data.export.ExportedResultSummary
import com.example.ui.components.FilterPill
import com.example.ui.viewmodel.PyqModuleUiState
import java.io.File

/**
 * Unified "PYQ પ્રેક્ટિસ (Practice Mode + MCQ ટેસ્ટ & આન્સર શીટ)" entry point.
 *
 * Hosts BOTH existing screens behind one mode switch so that no feature,
 * option, toggle, export, history list, or answer-sheet view is removed or
 * hidden. [PyqPracticeScreen] (Practice Mode, paper/status filters, instant
 * check, palette, PDF/image export) and [McqTestScreen] (MCQ test setup,
 * negative-marking display, test history, result answer sheet) are rendered
 * unchanged.
 */
@Composable
fun PyqPracticeAndTestScreen(
    initialMode: String = "PRACTICE",
    initialSubjectId: Long = -1L,
    initialMicrothemeId: Long = -1L,
    initialMicrothemeIdsCsv: String = "",
    scopeLabel: String = "",
    initialYear: Int = -1,
    initialFilterMode: String = "ALL",
    initialPracticeTab: String = "MIX",
    initialPaper: String = "",
    initialExamId: Long = -1L,
    state: PyqModuleUiState,
    onBack: () -> Unit,
    onSubmitSession: (
        title: String,
        mode: String,
        subjectId: Long?,
        microthemeId: Long?,
        year: Int?,
        questions: List<PyqQuestionEntity>,
        selectedOptions: Map<Long, String>,
        markedForReview: Set<Long>,
        durationSeconds: Long,
        startedAt: Long,
        negativeMarkingEnabled: Boolean
    ) -> Unit,
    onExportResultPdf: (ExportedResultSummary, (File) -> Unit) -> Unit = { _, _ -> },
    onExportResultImage: (ExportedResultSummary, (File) -> Unit) -> Unit = { _, _ -> },
    onSaveFullPyq: (PyqQuestionEntity, List<Long>) -> Unit = { _, _ -> },
    annotations: Map<Long, com.example.data.db.QuestionAnnotationEntity> = emptyMap(),
    onSaveAnnotation: (com.example.data.db.QuestionAnnotationEntity) -> Unit = {},
    onDeleteAnnotation: (Long) -> Unit = {},
    onSelectStage: (String) -> Unit = {}
) {
    var mode by rememberSaveable { mutableStateOf(if (initialMode == "TEST") "TEST" else "PRACTICE") }

    Column(modifier = Modifier.fillMaxSize()) {
        // Single unified mode switch: Practice Mode | MCQ ટેસ્ટ & આન્સર શીટ
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterPill(
                    label = "PYQ પ્રેક્ટિસ",
                    selected = mode == "PRACTICE",
                    onClick = { mode = "PRACTICE" },
                    modifier = Modifier.testTag("unified_mode_practice")
                )
                Spacer(Modifier.width(8.dp))
                FilterPill(
                    label = "MCQ ટેસ્ટ & આન્સર શીટ",
                    selected = mode == "TEST",
                    onClick = { mode = "TEST" },
                    modifier = Modifier.testTag("unified_mode_test")
                )
            }
        }

        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (mode == "PRACTICE") {
                PyqPracticeScreen(
                    initialSubjectId = initialSubjectId,
                    initialMicrothemeId = initialMicrothemeId,
                    initialMicrothemeIdsCsv = initialMicrothemeIdsCsv,
                    scopeLabel = scopeLabel,
                    initialYear = initialYear,
                    initialFilterMode = initialFilterMode,
                    initialPracticeTab = initialPracticeTab,
                    initialPaper = initialPaper,
                    initialExamId = initialExamId,
                    state = state,
                    onBack = onBack,
                    onSubmitSession = onSubmitSession,
                    onExportResultPdf = onExportResultPdf,
                    onExportResultImage = onExportResultImage,
                    onSaveFullPyq = onSaveFullPyq,
                    annotations = annotations,
                    onSaveAnnotation = onSaveAnnotation,
                    onDeleteAnnotation = onDeleteAnnotation,
                    onSelectStage = onSelectStage
                )
            } else {
                McqTestScreen(
                    state = state,
                    onBack = onBack,
                    onSubmitTest = { title, sId, mId, qs, sel, marked, dur, start, neg ->
                        onSubmitSession(title, "MCQ_TEST", sId, mId, null, qs, sel, marked, dur, start, neg)
                    },
                    onSaveFullPyq = onSaveFullPyq,
                    annotations = annotations,
                    onSaveAnnotation = onSaveAnnotation,
                    onDeleteAnnotation = onDeleteAnnotation,
                    onSelectStage = onSelectStage
                )
            }
        }
    }
}

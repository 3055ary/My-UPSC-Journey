package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import com.example.ui.components.FilterPill

/**
 * Prelims / Mains selector. Held by screens whose question bank carries both stages —
 * the whole screen (subject pills, subject rows, microtheme lists) shows only the
 * selected stage's rows, so the same subject never appears twice.
 */
@Composable
internal fun StageFilterSelector(
    selectedStage: String,
    onSelectStage: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "pyq_stage"
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterPill(
            label = "પ્રિલિમ્સ",
            selected = selectedStage == PyqStage.PRELIMS,
            onClick = { onSelectStage(PyqStage.PRELIMS) },
            modifier = Modifier.testTag("${testTagPrefix}_prelims")
        )
        FilterPill(
            label = "મેઇન્સ",
            selected = selectedStage == PyqStage.MAINS,
            onClick = { onSelectStage(PyqStage.MAINS) },
            modifier = Modifier.testTag("${testTagPrefix}_mains")
        )
    }
}

package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.tricks.TrickKeyword
import com.example.data.tricks.TrickKeywordLogic
import com.example.ui.theme.LocalUpscColors

/** ✓ / ✗ નિશાની (PDF મુજબ): ✓ = કી-વર્ડ "સાચું" વિધાન સૂચવે, ✗ = "ખોટું". */
fun trickMark(expectTrue: Boolean): String = if (expectTrue) "✓" else "✗"

/**
 * પ્રશ્ન સંપાદનમાં [ટ્રીક] બોક્સ.
 * - [selected]: અસરકારક કી-વર્ડ (લખાણમાંથી ઓટો + યુઝરે પસંદ કરેલા). યુઝર ચાલુ/બંધ કરી શકે.
 * - [detected]: લખાણમાં આપોઆપ મળેલા કી-વર્ડ (માહિતી માટે "ઓટો" બેજ).
 * - [outcomes]: કી-વર્ડ → "T" (✓ સાચો પડ્યો) / "F" (× ખોટો પડ્યો) / ખાલી.
 */
@Composable
fun TrickKeywordSection(
    keywords: List<TrickKeyword>,
    selected: Set<String>,
    detected: Set<String>,
    outcomes: Map<String, String>,
    onToggle: (String) -> Unit,
    onOutcome: (String, String) -> Unit,
    onAdd: (label: String, expectTrue: Boolean, aliasesCsv: String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current
    var newLabel by remember { mutableStateOf("") }
    var newAliases by remember { mutableStateOf("") }
    var newExpectTrue by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(BorderStroke(1.dp, ext.gold.copy(alpha = 0.5f)), RoundedCornerShape(12.dp))
            .padding(10.dp)
            .testTag("pyq_trick_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "[ટ્રીક]",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ext.gold
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${selected.size} પસંદ • ${detected.size} ઓટો",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted
            )
        }
        Text(
            text = "શબ્દ/નિશાની લખાણમાં હોય તો આપોઆપ પસંદ થાય. તમે બદલી શકો. પસંદ કરેલા શબ્દ પછી ✓ પડ્યો (સાચો) કે × (ખોટો) નોંધો.",
            style = MaterialTheme.typography.bodySmall,
            color = ext.textMuted
        )

        keywords.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                pair.forEach { kw ->
                    TrickKeywordCell(
                        keyword = kw,
                        isSelected = kw.id in selected,
                        isAuto = kw.id in detected,
                        outcome = outcomes[kw.id].orEmpty(),
                        onToggle = { onToggle(kw.id) },
                        onOutcome = { onOutcome(kw.id, it) },
                        onRemove = { onRemove(kw.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        // નવો શબ્દ / નિશાની ઉમેરવાનું — ભવિષ્યમાં પણ નવા ઉમેરી શકાય.
        Text(
            text = "＋ નવો શબ્દ / નિશાની ઉમેરો",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = ext.lavenderAccent
        )
        OutlinedTextField(
            value = newLabel,
            onValueChange = { newLabel = it },
            label = { Text("શબ્દ / નિશાની") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = newAliases,
            onValueChange = { newAliases = it },
            label = { Text("સમાનાર્થી / હિન્દી / English (અલ્પવિરામથી)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterPill(
                label = "✓ સાચું વિધાન સૂચવે",
                selected = newExpectTrue,
                onClick = { newExpectTrue = true }
            )
            FilterPill(
                label = "✗ ખોટું વિધાન સૂચવે",
                selected = !newExpectTrue,
                onClick = { newExpectTrue = false }
            )
            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    if (newLabel.isNotBlank()) {
                        onAdd(newLabel, newExpectTrue, newAliases)
                        newLabel = ""
                        newAliases = ""
                    }
                },
                enabled = newLabel.isNotBlank()
            ) { Text("ઉમેરો") }
        }
    }
}

@Composable
private fun TrickKeywordCell(
    keyword: TrickKeyword,
    isSelected: Boolean,
    isAuto: Boolean,
    outcome: String,
    onToggle: () -> Unit,
    onOutcome: (String) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current
    Surface(
        modifier = modifier.clickable(onClick = onToggle).testTag("trick_kw_${keyword.id}"),
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) ext.gold.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isSelected) ext.gold else ext.textMuted.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${keyword.label} ${trickMark(keyword.expectTrue)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                if (isAuto) {
                    Text("ઓટો", style = MaterialTheme.typography.labelSmall, color = ext.emerald)
                }
                if (keyword.userAdded) {
                    Text(
                        text = " ✕",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.coral,
                        modifier = Modifier.clickable(onClick = onRemove).padding(start = 4.dp)
                    )
                }
            }
            if (isSelected) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutcomeButton(
                        label = "✓ પડ્યો",
                        active = outcome == "T",
                        color = ext.emerald,
                        testTag = "trick_out_T_${keyword.id}",
                        onClick = { onOutcome("T") }
                    )
                    OutcomeButton(
                        label = "× પડ્યો",
                        active = outcome == "F",
                        color = ext.coral,
                        testTag = "trick_out_F_${keyword.id}",
                        onClick = { onOutcome("F") }
                    )
                }
            }
        }
    }
}

@Composable
private fun OutcomeButton(
    label: String,
    active: Boolean,
    color: androidx.compose.ui.graphics.Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick).testTag(testTag),
        shape = RoundedCornerShape(8.dp),
        color = if (active) color.copy(alpha = 0.25f) else androidx.compose.ui.graphics.Color.Transparent,
        border = BorderStroke(1.dp, color.copy(alpha = if (active) 1f else 0.4f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/**
 * [ટ્રીક] સચોટતા કાર્ડ: દરેક કી-વર્ડ માટે કેટલા પ્રશ્નોમાં આવ્યો, ✓ પડ્યો / × પડ્યો અને સચોટતા %.
 * [stats] ઍપના પ્રશ્નો પરથી સીધું ગણાય છે — પ્રશ્ન બદલો એટલે આંકડા આપોઆપ બદલાય.
 */
@Composable
fun TrickKeywordAccuracyCard(
    stats: List<TrickKeywordLogic.KeywordStat>,
    summary: TrickKeywordLogic.Summary,
    testTag: String
) {
    val ext = LocalUpscColors.current
    DarkCard(modifier = Modifier.testTag(testTag)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "[ટ્રીક] કી-વર્ડ સચોટતા",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${summary.taggedQuestions} પ્રશ્નો",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.gold
                )
            }
            Text(
                text = "✓ સાચો પડ્યો: ${summary.hitQuestions} • × ખોટો પડ્યો: ${summary.missQuestions}",
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                TrickStatHeader("કી-વર્ડ", 2.2f)
                TrickStatHeader("પ્રકાર", 0.6f)
                TrickStatHeader("પ્રશ્ન", 0.7f)
                TrickStatHeader("✓", 0.6f)
                TrickStatHeader("×", 0.6f)
                TrickStatHeader("સચોટ %", 0.9f)
            }
            stats.forEach { s ->
                Row(modifier = Modifier.fillMaxWidth().testTag("trick_stat_${s.keyword.id}")) {
                    Text(
                        text = s.keyword.label,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(2.2f)
                    )
                    Text(trickMark(s.keyword.expectTrue), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.6f))
                    Text("${s.questionCount}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.7f))
                    Text("${s.hitCount}", style = MaterialTheme.typography.bodySmall, color = ext.emerald, modifier = Modifier.weight(0.6f))
                    Text("${s.missCount}", style = MaterialTheme.typography.bodySmall, color = ext.coral, modifier = Modifier.weight(0.6f))
                    Text(
                        text = s.accuracyPct?.let { "$it%" } ?: "—",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = ext.gold,
                        modifier = Modifier.weight(0.9f)
                    )
                }
            }
            Text(
                text = "નોંધ: ✓/× પ્રશ્ન-સંપાદનમાં નોંધો; બાકીના (નોંધ વિનાના) પ્રશ્નો સચોટ % માં ગણાતા નથી.",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textMuted
            )
        }
    }
}

@Composable
private fun RowScope.TrickStatHeader(text: String, weight: Float) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.weight(weight)
    )
}

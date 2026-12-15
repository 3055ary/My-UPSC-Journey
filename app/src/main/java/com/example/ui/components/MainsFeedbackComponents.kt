package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.mains.InlineAnnotation
import com.example.data.mains.MainsEvaluationRecord
import com.example.data.mains.MainsScoringMath
import com.example.data.mains.SectionFeedback
import com.example.ui.theme.LocalUpscColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainsFeedbackTriadCard(
    record: MainsEvaluationRecord,
    onCopiedKeywords: (String) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val clipboard = LocalClipboardManager.current

    val intro = remember(record.introJson) { MainsScoringMath.decodeSection(record.introJson) }
    val body = remember(record.bodyJson) { MainsScoringMath.decodeSection(record.bodyJson) }
    val conclusion = remember(record.conclusionJson) { MainsScoringMath.decodeSection(record.conclusionJson) }

    val isZeroed = record.scoreOutOf100 <= 5.0
    val fallbackStruct = remember(record.structureScore, isZeroed, intro, body, conclusion) {
        if (record.structureScore > 0 || isZeroed) record.structureScore
        else {
            val max = (intro.maxScore + body.maxScore + conclusion.maxScore).coerceAtLeast(1)
            (((intro.score + body.score + conclusion.score).toDouble() / max) * 100.0).toInt().coerceIn(0, 100)
        }
    }
    val effectiveContent = remember(record.contentScore, isZeroed, record.scoreOutOf100) {
        if (record.contentScore > 0 || isZeroed) record.contentScore
        else record.scoreOutOf100.toInt().coerceIn(0, 100)
    }
    val effectiveKeywords = remember(record.keywordsScore, isZeroed, record.scoreOutOf100) {
        if (record.keywordsScore > 0 || isZeroed) record.keywordsScore
        else record.scoreOutOf100.toInt().coerceIn(0, 100)
    }

    DarkCard(
        elevated = true,
        accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
        modifier = Modifier.testTag("mains_feedback_triad_card")
    ) {
        Text(
            "મુખ્ય AI વિશ્લેષણ: Structure • Content • Keywords",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))

        // Summary Triad Score Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PillarMiniTile("Structure", fallbackStruct, ext.cyan, Modifier.weight(1f))
            PillarMiniTile("Content", effectiveContent, ext.emerald, Modifier.weight(1f))
            PillarMiniTile("Keywords", effectiveKeywords, ext.gold, Modifier.weight(1f))
        }

        Spacer(Modifier.height(12.dp))

        // 1. Structure Feedback
        PillarDetailSection(
            icon = Icons.Default.AccountTree,
            title = "૧. રચના (Structure)",
            score = fallbackStruct,
            accent = ext.cyan,
            feedback = record.structureFeedback.ifBlank {
                "Intro ${intro.score}/${intro.maxScore} • Body ${body.score}/${body.maxScore} • Conclusion ${conclusion.score}/${conclusion.maxScore}"
            },
            modifier = Modifier.testTag("mains_feedback_structure_card")
        )

        Spacer(Modifier.height(10.dp))

        // 2. Content Feedback
        PillarDetailSection(
            icon = Icons.Default.Article,
            title = "૨. વિષયવસ્તુ (Content)",
            score = effectiveContent,
            accent = ext.emerald,
            feedback = record.contentFeedback.ifBlank {
                record.summaryVerdict.ifBlank { "પ્રશ્નની માંગ, તથ્યો અને બહુ-પરિમાણીય વિશ્લેષણ આધારિત મૂલ્યાંકન." }
            },
            modifier = Modifier.testTag("mains_feedback_content_card")
        )

        Spacer(Modifier.height(10.dp))

        // 3. Keywords Feedback & Chips
        Surface(
            color = ext.gold.copy(alpha = 0.08f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mains_feedback_keywords_card")
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Tag, contentDescription = null, tint = ext.gold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("૩. કીવર્ડ્સ (Keywords)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = ext.gold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$effectiveKeywords%", style = MaterialTheme.typography.labelLarge, color = ext.gold, fontWeight = FontWeight.Bold)
                        if (record.keywordsMissing.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    val txt = record.keywordsMissing.joinToString(", ")
                                    clipboard.setText(AnnotatedString(txt))
                                    onCopiedKeywords("ખૂટતા UPSC કીવર્ડ્સ કોપી થયા!")
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "કીવર્ડ્સ કોપી કરો", tint = ext.gold, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { (effectiveKeywords / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50)),
                    color = ext.gold
                )
                if (record.keywordsFeedback.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(record.keywordsFeedback, style = MaterialTheme.typography.bodySmall)
                }
                if (record.keywordsUsed.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("✓ વપરાયેલ મુખ્ય કીવર્ડ્સ (${record.keywordsUsed.size}):", style = MaterialTheme.typography.labelMedium, color = ext.emerald)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        record.keywordsUsed.forEach { kw ->
                            Surface(
                                color = ext.emerald.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, ext.emerald.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    "✓ $kw",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.emerald,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                if (record.keywordsMissing.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("+ ઉમેરવા જેવા UPSC કીવર્ડ્સ (${record.keywordsMissing.size}):", style = MaterialTheme.typography.labelMedium, color = ext.coral)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        record.keywordsMissing.forEach { kw ->
                            Surface(
                                color = ext.gold.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, ext.gold.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    "+ $kw",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.gold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PillarMiniTile(
    label: String,
    score: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text("$score%", style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun PillarDetailSection(
    icon: ImageVector,
    title: String,
    score: Int,
    accent: Color,
    feedback: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.08f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = accent)
                }
                Text("$score%", style = MaterialTheme.typography.labelLarge, color = accent, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (score / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50)),
                color = accent
            )
            if (feedback.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(feedback, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainsEvaluationFullFeedbackStack(
    record: MainsEvaluationRecord,
    parentRecord: MainsEvaluationRecord? = null,
    onCopiedMessage: (String) -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val clipboard = LocalClipboardManager.current

    val rubricItems = remember(record.rubricJson) { MainsScoringMath.decodeRubric(record.rubricJson) }
    val intro = remember(record.introJson) { MainsScoringMath.decodeSection(record.introJson) }
    val body = remember(record.bodyJson) { MainsScoringMath.decodeSection(record.bodyJson) }
    val conclusion = remember(record.conclusionJson) { MainsScoringMath.decodeSection(record.conclusionJson) }
    val annotations = remember(record.annotationsJson, record.answerText) {
        val raw = MainsScoringMath.decodeAnnotations(record.annotationsJson)
        MainsScoringMath.filterValidAnnotations(raw, record.answerText)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Score Overview & Disclaimer
        DarkCard(elevated = true, accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) {
            Surface(
                color = ext.gold.copy(alpha = 0.16f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "AI estimate, not an official UPSC score • ${record.modelUsed.ifBlank { "Gemini AI" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.gold,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(record.questionText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("રુબ્રિક સ્કોર", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        Text(
                            "${record.scoreOutOf100} / 100",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Surface(
                    color = ext.emerald.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("સ્કેલ્ડ ગુણ", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        Text(
                            "${record.scaledMarks} / ${record.maxMarks.toInt()}",
                            style = MaterialTheme.typography.titleLarge,
                            color = ext.emerald,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
            if (record.summaryVerdict.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(record.summaryVerdict, style = MaterialTheme.typography.bodyMedium)
            }
            if (parentRecord != null) {
                val delta = record.scoreOutOf100 - parentRecord.scoreOutOf100
                val sign = if (delta >= 0) "+" else ""
                Spacer(Modifier.height(8.dp))
                Text(
                    "અગાઉના પ્રયાસની સરખામણીમાં: $sign${"%.1f".format(delta)} / 100 (${parentRecord.scoreOutOf100} → ${record.scoreOutOf100})",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (delta >= 0) ext.emerald else ext.coral,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Core Triad: Structure • Content • Keywords
        MainsFeedbackTriadCard(record = record, onCopiedKeywords = onCopiedMessage)

        // Question Demand Coverage
        if (record.demandAnswered.isNotEmpty() || record.demandMissed.isNotEmpty()) {
            DarkCard {
                Text("પ્રશ્નની માંગની પૂર્તતા (Demand Coverage)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (record.demandAnswered.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("પૂર્ણ કરેલા મુદ્દા:", style = MaterialTheme.typography.labelMedium, color = ext.emerald)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        record.demandAnswered.forEach { d ->
                            Surface(color = ext.emerald.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                                Text("✓ $d", style = MaterialTheme.typography.labelSmall, color = ext.emerald, modifier = Modifier.padding(8.dp, 4.dp))
                            }
                        }
                    }
                }
                if (record.demandMissed.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("છૂટી ગયેલા મુદ્દા:", style = MaterialTheme.typography.labelMedium, color = ext.coral)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        record.demandMissed.forEach { d ->
                            Surface(color = ext.coral.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                                Text("✗ $d", style = MaterialTheme.typography.labelSmall, color = ext.coral, modifier = Modifier.padding(8.dp, 4.dp))
                            }
                        }
                    }
                }
            }
        }

        // Rubric Breakdown
        if (rubricItems.isNotEmpty()) {
            DarkCard {
                Text("વિગતવાર UPSC રુબ્રિક સ્કોર (100 માંથી)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                rubricItems.forEach { item ->
                    val ratio = (item.score / item.maxScore.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
                    Column(modifier = Modifier.padding(vertical = 5.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(item.criterion, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            Text("${item.score} / ${item.maxScore}", style = MaterialTheme.typography.labelLarge, color = ext.cyan, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                            color = ext.cyan
                        )
                        if (item.reason.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(item.reason, style = MaterialTheme.typography.bodySmall, color = ext.textMuted)
                        }
                    }
                }
            }
        }

        // Intro / Body / Conclusion Section Feedback
        MainsSectionFeedbackCard("૧. પ્રસ્તાવના (Introduction)", intro)
        MainsSectionFeedbackCard("૨. મુખ્ય ભાગ (Body)", body)
        MainsSectionFeedbackCard("૩. નિષ્કર્ષ (Conclusion)", conclusion)

        // Annotated Answer Text & Inline Annotations
        if (record.answerText.isNotBlank()) {
            DarkCard {
                Text("તમારો જવાબ & ઇનલાઇન ટિપ્પણીઓ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                val annotatedText = buildAnnotatedString {
                    append(record.answerText)
                    annotations.forEach { ann ->
                        val idx = record.answerText.indexOf(ann.quote, ignoreCase = true)
                        if (idx >= 0) {
                            val color = annotationColor(ann.type, ext)
                            addStyle(
                                SpanStyle(
                                    background = color.copy(alpha = 0.25f),
                                    fontWeight = FontWeight.SemiBold
                                ),
                                idx,
                                (idx + ann.quote.length).coerceAtMost(record.answerText.length)
                            )
                        }
                    }
                }
                Text(annotatedText, style = MaterialTheme.typography.bodyMedium)

                if (annotations.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    annotations.forEach { ann ->
                        val color = annotationColor(ann.type, ext)
                        Surface(
                            color = color.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("\"${ann.quote}\"", style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold)
                                Text(ann.comment, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        // Doubtful Claims
        if (record.doubtfulClaims.isNotEmpty()) {
            DarkCard(accentBorder = ext.gold.copy(alpha = 0.65f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = ext.gold)
                    Spacer(Modifier.width(8.dp))
                    Text("ચકાસવા લાયક દાવાઓ / તથ્યો (Doubtful Claims)", style = MaterialTheme.typography.titleSmall, color = ext.gold, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                record.doubtfulClaims.forEach { claim ->
                    Text("• $claim", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp))
                }
            }
        }

        // Strengths / Gaps / Top 3 Improvements
        if (record.strengths.isNotEmpty() || record.gaps.isNotEmpty() || record.topImprovements.isNotEmpty()) {
            DarkCard {
                if (record.strengths.isNotEmpty()) {
                    Text("સકારાત્મક બાબતો (Strengths)", style = MaterialTheme.typography.labelLarge, color = ext.emerald, fontWeight = FontWeight.Bold)
                    record.strengths.forEach { Text("✓ $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
                    Spacer(Modifier.height(8.dp))
                }
                if (record.gaps.isNotEmpty()) {
                    Text("ખામીઓ (Gaps)", style = MaterialTheme.typography.labelLarge, color = ext.coral, fontWeight = FontWeight.Bold)
                    record.gaps.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp)) }
                    Spacer(Modifier.height(8.dp))
                }
                if (record.topImprovements.isNotEmpty()) {
                    Text("ટોચના ૩ સુધારા (Top 3 Improvements)", style = MaterialTheme.typography.labelLarge, color = ext.cyan, fontWeight = FontWeight.Bold)
                    record.topImprovements.forEachIndexed { idx, imp ->
                        Text("${idx + 1}. $imp", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            }
        }

        // Model Answer
        if (record.modelAnswer.isNotBlank()) {
            val modelWords = MainsScoringMath.countWords(record.modelAnswer)
            DarkCard(accentBorder = ext.emerald.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("AI મોડેલ જવાબ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ext.emerald)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$modelWords શબ્દો", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(record.modelAnswer))
                                onCopiedMessage("AI મોડેલ જવાબ કોપી થયો!")
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "મોડેલ જવાબ કોપી કરો", tint = ext.emerald, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(record.modelAnswer, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
fun MainsSectionFeedbackCard(title: String, section: SectionFeedback) {
    val ext = LocalUpscColors.current
    DarkCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("${section.score} / ${section.maxScore}", style = MaterialTheme.typography.labelLarge, color = ext.cyan, fontWeight = FontWeight.Bold)
        }
        if (section.feedback.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(section.feedback, style = MaterialTheme.typography.bodySmall)
        }
        if (section.suggestedRewrite.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                color = ext.emerald.copy(alpha = 0.1f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("સુધારેલ લખાણ (Suggested Rewrite):", style = MaterialTheme.typography.labelSmall, color = ext.emerald, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(section.suggestedRewrite, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun annotationColor(type: String, ext: com.example.ui.theme.UpscExtendedColors): Color = when (type) {
    "STRENGTH" -> ext.emerald
    "WEAKNESS" -> ext.coral
    "FACT_CHECK" -> ext.gold
    else -> ext.cyan
}

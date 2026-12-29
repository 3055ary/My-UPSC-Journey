package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalUpscColors
import kotlinx.coroutines.delay

/**
 * Selectable + copyable PYQ text.
 *
 * Plain Compose [Text] cannot be selected or copied — a long press does nothing. Every PYQ
 * detail the user may want to reuse (પ્રશ્ન / વિકલ્પો / જવાબ / સમજૂતી / પેપર / માઇક્રોથીમ /
 * સોર્સ / પ્રશ્નનો પ્રકાર / સોલ્વ કરવાની રીત …) must therefore be rendered through these
 * helpers instead of a bare [Text]:
 *
 * - [SelectableText] wraps the text in a [SelectionContainer], so a long press selects any
 *   part of it and the system handles offer Copy / Select all.
 * - [CopyTextButton] is a one-tap 📋 button for places where long-press selection cannot
 *   work — e.g. [AnnotatableText] in Practice / MCQ, whose drag gestures belong to the
 *   pen/highlighter. It copies the full text to the clipboard and confirms with a Toast.
 * - [CopyableText] combines both: selectable text plus a copy button on the side.
 *
 * The copy helpers below are pure so the exact string that lands on the clipboard can be
 * unit-tested without a device.
 */

/** Clipboard text for one labelled field, e.g. "સોલ્વ કરવાની રીત: …". Blank-safe. */
fun pyqFieldCopyText(fieldLabel: String, value: String): String {
    val label = fieldLabel.trim()
    val body = value.trim()
    return when {
        label.isBlank() -> body
        body.isBlank() -> label
        else -> "$label: $body"
    }
}

/**
 * Clipboard text for a whole question (પ્રશ્ન + વિકલ્પો + જવાબ + સમજૂતી). Empty sections are
 * skipped, so a question without an explanation copies cleanly without dangling labels.
 */
fun buildPyqCopyText(
    questionText: String,
    optionsText: String = "",
    answerText: String = "",
    explanationText: String = ""
): String = buildList {
    questionText.trim().takeIf { it.isNotBlank() }?.let { add("પ્રશ્ન: $it") }
    optionsText.trim().takeIf { it.isNotBlank() }?.let { add("વિકલ્પો:\n$it") }
    answerText.trim().takeIf { it.isNotBlank() }?.let { add("જવાબ: $it") }
    explanationText.trim().takeIf { it.isNotBlank() }?.let { add("સમજૂતી: $it") }
}.joinToString("\n\n")

/**
 * [Text] the user can long-press to select and copy. Use for every PYQ field value.
 */
@Composable
fun SelectableText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    SelectionContainer(modifier = modifier) {
        Text(
            text = text,
            style = if (fontWeight != null) style.copy(fontWeight = fontWeight) else style,
            color = color,
            maxLines = maxLines,
            overflow = overflow
        )
    }
}

/**
 * One-tap copy button (📋 → ✓). Copies [text] to the clipboard and shows "કોપી થયું ✓".
 * Disabled for blank text. Use next to [AnnotatableText] / [TtsReadableText] where the
 * text itself cannot host a [SelectionContainer] without breaking its own gestures.
 */
@Composable
fun CopyTextButton(
    text: String,
    modifier: Modifier = Modifier,
    contentDescription: String = "કોપી કરો"
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val ext = LocalUpscColors.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }
    IconButton(
        onClick = {
            if (text.isBlank()) return@IconButton
            clipboard.setText(AnnotatedString(text))
            copied = true
            Toast.makeText(context, "કોપી થયું ✓", Toast.LENGTH_SHORT).show()
        },
        enabled = text.isNotBlank(),
        modifier = modifier.size(32.dp)
    ) {
        Icon(
            imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
            contentDescription = if (copied) "કોપી થયું" else contentDescription,
            tint = if (copied) ext.emerald else ext.cyan,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Selectable text with a 📋 copy button beside it.
 *
 * The button copies [copyText] (defaults to the displayed [text]) — pass a longer string
 * when the display is truncated with [maxLines] so the clipboard still gets the full value.
 */
@Composable
fun CopyableText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    copyText: String = text,
    copyTestTag: String? = null
) {
    Row(modifier = modifier, verticalAlignment = Alignment.Top) {
        SelectableText(
            text = text,
            modifier = Modifier.weight(1f),
            style = style,
            color = color,
            fontWeight = fontWeight,
            maxLines = maxLines,
            overflow = overflow
        )
        CopyTextButton(
            text = copyText,
            modifier = if (copyTestTag != null) Modifier.testTag(copyTestTag) else Modifier
        )
    }
}

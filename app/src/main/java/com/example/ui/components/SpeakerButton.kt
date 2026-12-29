package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.core.app.NotificationManagerCompat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import com.example.UpscApplication
import com.example.data.tts.GlobalTtsManager
import com.example.data.tts.TtsStatus

/**
 * Requests POST_NOTIFICATIONS (Android 13+) the first time reading starts so
 * the outside-app reading notification & media controls can appear. No-op when
 * already granted or the user disabled notifications.
 */
@Composable
fun rememberReadingNotificationGate(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context is Activity &&
            !NotificationManagerCompat.from(context).areNotificationsEnabled()
        ) {
            runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}

/** App-scoped global TTS manager (one engine for the whole app). */
@Composable
fun rememberGlobalTts(): GlobalTtsManager {
    val context = LocalContext.current
    return remember(context) {
        (context.applicationContext as UpscApplication).ttsManager
    }
}

/**
 * Speaker controls for reading content only (Module 6): play/pause toggle,
 * replay, speed 0.5–2.0x and language selection menu, voice-install prompt
 * when the selected locale's voice is missing.
 */
@Composable
fun SpeakerButton(
    contentKey: String,
    text: String,
    tts: GlobalTtsManager,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val status by tts.status.collectAsState()
    val speaking by tts.speaking.collectAsState()
    val paused by tts.paused.collectAsState()
    val sessionKey by tts.sessionKey.collectAsState()
    val speed by tts.speed.collectAsState()
    val language by tts.language.collectAsState()
    val voiceMissing by tts.voiceMissing.collectAsState()
    val context = LocalContext.current
    val requestNotif = rememberReadingNotificationGate()

    val active = sessionKey == contentKey
    val isPlaying = active && speaking && !paused
    var menuExpanded by remember { mutableStateOf(false) }

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = {
                requestNotif()
                tts.toggle(contentKey, text)
            },
            enabled = status == TtsStatus.READY || status == TtsStatus.ERROR
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.VolumeUp,
                contentDescription = if (isPlaying) "વાંચવાનું અટકાવો" else "વાંચવાનું ચાલુ કરો",
                tint = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (active) {
            IconButton(onClick = { tts.replay() }) {
                Icon(
                    imageVector = Icons.Filled.Replay,
                    contentDescription = "શરૂઆતથી ફરી વાંચો",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (voiceMissing) {
            IconButton(onClick = { runCatching { context.startActivity(tts.installVoiceIntent()) } }) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = "અવાજ ડેટા ઇન્સ્ટોલ કરો",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }

        androidx.compose.foundation.layout.Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Filled.Speed,
                    contentDescription = "વાંચવાની સેટિંગ",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                speeds.forEach { value ->
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${value}x")
                                if (kotlin.math.abs(speed - value) < 0.01f) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "પસંદ કરેલ",
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                            }
                        },
                        onClick = {
                            tts.setSpeed(value)
                            menuExpanded = false
                        }
                    )
                }
                HorizontalDivider()
                listOf(
                    GlobalTtsManager.LANG_GU to "ગુજરાતી (gu-IN)",
                    GlobalTtsManager.LANG_HI to "हिन्दी (hi-IN)",
                    GlobalTtsManager.LANG_EN to "English (en-IN)"
                ).forEach { (code, label) ->
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(label)
                                if (language == code) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "પસંદ કરેલ",
                                        modifier = Modifier.padding(start = 8.dp)
                                    )
                                }
                            }
                        },
                        onClick = {
                            tts.setLanguage(code)
                            menuExpanded = false
                        }
                    )
                }
                if (voiceMissing) {
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("⚠ અવાજ ડેટા ઇન્સ્ટોલ કરો", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuExpanded = false
                            runCatching { context.startActivity(tts.installVoiceIntent()) }
                        }
                    )
                }
            }
        }
        trailing()
    }
}

/**
 * Compact single-button speaker for list cards (play/pause toggle only) —
 * used where a full control row would not fit. Same global session rules.
 */
@Composable
fun CompactSpeakerButton(
    contentKey: String,
    text: String,
    tts: GlobalTtsManager,
    modifier: Modifier = Modifier,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val sessionKey by tts.sessionKey.collectAsState()
    val speaking by tts.speaking.collectAsState()
    val paused by tts.paused.collectAsState()
    val active = sessionKey == contentKey && speaking && !paused
    val requestNotif = rememberReadingNotificationGate()
    IconButton(
        onClick = {
            requestNotif()
            tts.toggle(contentKey, text)
        },
        modifier = modifier
    ) {
        Icon(
            imageVector = if (active) Icons.Filled.Pause else Icons.Filled.VolumeUp,
            contentDescription = if (active) "વાંચવાનું અટકાવો" else "વાંચવાનું ચાલુ કરો",
            tint = if (active) MaterialTheme.colorScheme.primary else tint
        )
    }
}

/**
 * Reading text rendered sentence-by-sentence with a live highlight of the
 * sentence currently being spoken (chunked content is handled by the manager).
 */
@Composable
fun TtsReadableText(
    contentKey: String,
    text: String,
    tts: GlobalTtsManager,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = Int.MAX_VALUE,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified,
    /**
     * What the speaker actually reads when it differs from [text] — e.g. a card shows a 4-line
     * preview while the speaker button reads the whole note. Defaults to [text].
     */
    speechText: String = text
) {
    // Layout keeps the stored line structure (statements / ask-line on their
    // own lines) instead of flattening every sentence into one paragraph.
    val layout = remember(text) { layoutSentences(text) }
    val sentences = layout.sentences
    val sessionKey by tts.sessionKey.collectAsState()
    val currentIndex by tts.currentSentenceIndex.collectAsState()
    val active = sessionKey == contentKey
    val highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)

    val annotated = remember(layout, active, currentIndex, highlightColor) {
        buildAnnotatedString {
            var cursor = 0
            layout.ranges.forEachIndexed { index, range ->
                if (range.first > cursor) {
                    append(layout.display.substring(cursor, range.first))
                }
                val start = length
                val segment = layout.display.substring(range)
                if (active && index == currentIndex) {
                    withStyle(SpanStyle(background = highlightColor)) { append(segment) }
                } else {
                    append(segment)
                }
                addStringAnnotation("sentence", index.toString(), start, length)
                cursor = range.last + 1
            }
            if (cursor < layout.display.length) {
                append(layout.display.substring(cursor))
            }
        }
    }
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    val requestNotif = rememberReadingNotificationGate()
    // Wrapped in SelectionContainer so the TTS text can ALSO be long-pressed to select
    // and copied — a long press starts text selection, a tap still triggers read-from-word.
    SelectionContainer {
        Text(
            annotated,
            style = if (fontWeight != null) style.copy(fontWeight = fontWeight) else style,
            color = color,
            maxLines = maxLines,
            overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
            onTextLayout = { layoutResult = it },
            // Tap any sentence: reading starts exactly there (pause keeps its place).
            modifier = modifier.pointerInput(sentences) {
                detectTapGestures { offset ->
                    val lr = layoutResult ?: return@detectTapGestures
                    if (sentences.isEmpty()) return@detectTapGestures
                    val charOffset = lr.getOffsetForPosition(offset)
                        .coerceIn(0, (annotated.length - 1).coerceAtLeast(0))
                    val hit = annotated.getStringAnnotations("sentence", charOffset, charOffset + 1)
                        .firstOrNull()
                        ?: annotated.getStringAnnotations("sentence", (charOffset - 1).coerceAtLeast(0), charOffset)
                            .firstOrNull()
                        ?: return@detectTapGestures
                    val index = hit.item.toIntOrNull() ?: return@detectTapGestures
                    requestNotif()
                    // Play the rendered layout so playback's sentence split matches
                    // the on-screen sentence indices exactly.
                    val range = layout.ranges.getOrNull(index)
                    val offsetInSentence = if (range != null && speechText == layout.display) {
                        (charOffset - range.first).coerceAtLeast(0)
                    } else {
                        0
                    }
                    // Start exactly at the word the finger landed on (sentence start when the
                    // screen shows a shorter preview than the text the speaker reads).
                    tts.readFromWord(contentKey, speechText, index, offsetInSentence)
                }
            }
        )
    }
}

package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CutCornerShape
import com.example.ui.theme.DarkThemeStyle
import com.example.ui.theme.LocalDarkThemeStyle
import com.example.ui.theme.LocalUpscColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** True when the FUTURISTIC holographic theme is active (3D neon bezels & specular glow). */
@Composable
fun isFuturisticActive(): Boolean = LocalDarkThemeStyle.current == DarkThemeStyle.FUTURISTIC

/** True when the Sci-fi HUD theme is active (angled panels, cyan HUD edges). */
@Composable
fun isSciFiActive(): Boolean = LocalDarkThemeStyle.current == DarkThemeStyle.SCI_FI

@Composable
fun DarkCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    accentBorder: Color? = null,
    onClick: (() -> Unit)? = null,
    /** When set, a 🔗 button (top-right) copies this link. */
    linkUrl: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalUpscColors.current
    val futuristic = isFuturisticActive()
    val sciFi = isSciFiActive()
    val bg = if (elevated) ext.cardElevated else ext.cardSurface
    val border = accentBorder ?: when {
        futuristic -> ext.cyan.copy(alpha = 0.50f)
        sciFi -> ext.cyan.copy(alpha = 0.45f)
        else -> ext.cardBorder
    }
    // Sci-fi panels are angled (cut corners) like HUD windows; other themes keep rounded cards.
    val shape = if (sciFi) CutCornerShape(topStart = 16.dp, bottomEnd = 16.dp) else RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = bg,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(if (futuristic) 1.2.dp else 1.dp, border),
        tonalElevation = if (elevated) 4.dp else 1.dp,
        shadowElevation = if (futuristic || sciFi) 6.dp else 0.dp
    ) {
        Box(modifier = Modifier.padding(16.dp)) {
            Column(content = content)
            if (linkUrl != null) {
                LinkCopyButton(
                    url = linkUrl,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }
        }
    }
}

@Composable
fun GradientHeroCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalUpscColors.current
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        ext.heroGradientStart,
                        ext.heroGradientEnd
                    )
                )
            )
            .border(
                1.2.dp,
                if (isFuturisticActive()) ext.cyan.copy(alpha = 0.55f) else ext.gold.copy(alpha = 0.42f),
                shape
            )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(
                        if (isFuturisticActive()) {
                            Brush.horizontalGradient(
                                colors = listOf(ext.cyan, ext.brightViolet, ext.pink)
                            )
                        } else {
                            Brush.horizontalGradient(
                                colors = listOf(
                                    ext.gold.copy(alpha = 0.25f),
                                    ext.gold,
                                    ext.gold.copy(alpha = 0.25f)
                                )
                            )
                        }
                    )
            )
            Column(
                modifier = Modifier.padding(18.dp),
                content = content
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PastelQuickTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    backgroundColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = shape,
        color = backgroundColor,
        border = BorderStroke(1.dp, iconTint.copy(alpha = 0.22f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(30.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ext.primaryPurple,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = ext.lavenderCardSubtitle,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun LavenderFeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    centeredLayout: Boolean = false
) {
    val ext = LocalUpscColors.current
    val shape = RoundedCornerShape(22.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = ext.lavenderCardBg,
        border = if (isFuturisticActive()) BorderStroke(1.dp, ext.cyan.copy(alpha = 0.40f)) else null
    ) {
        if (centeredLayout) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = ext.primaryPurple,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ext.lavenderCardHeading,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.lavenderCardSubtitle,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(ext.primaryPurple),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ext.lavenderCardHeading
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.lavenderCardSubtitle
                    )
                }
            }
        }
    }
}

@Composable
fun CircularProgressRing(
    progress: Float,
    centerLabel: String,
    subLabel: String = "",
    size: Dp = 76.dp,
    strokeWidth: Dp = 7.dp,
    ringColor: Color = MaterialTheme.colorScheme.primary,
    trackColorOverride: Color? = null,
    centerLabelColor: Color = MaterialTheme.colorScheme.onBackground,
    subLabelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 600),
        label = "ring"
    )
    val trackColor = trackColorOverride ?: LocalUpscColors.current.cardBorder.copy(alpha = 0.55f)
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = centerLabelColor
            )
            if (subLabel.isNotEmpty()) {
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = subLabelColor
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpscTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    CenterAlignedTopAppBar(
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = Color.Transparent,
            titleContentColor = MaterialTheme.colorScheme.onBackground,
            navigationIconContentColor = MaterialTheme.colorScheme.onBackground
        ),
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "પાછા જાઓ"
                    )
                }
            }
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        actions = { actions() }
    )
}

@Composable
fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val ext = LocalUpscColors.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (selected) accentColor else ext.cardElevated,
        border = BorderStroke(1.dp, if (selected) accentColor else ext.cardBorder)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val ext = LocalUpscColors.current
    DarkCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ext.lavenderAccent,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = ext.textMuted,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                FilterPill(label = actionLabel, selected = true, onClick = onAction)
            }
        }
    }
}

@Composable
fun StatBadgePill(
    icon: ImageVector,
    text: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = ext.cardSurface,
        border = BorderStroke(1.dp, ext.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

object DateTimeUtils {
    fun todayIso(): String {
        val cal = Calendar.getInstance()
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun yesterdayIso(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_MONTH, -1)
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun addDaysToIso(baseIso: String, days: Int): String {
        val parts = baseIso.split("-")
        val cal = Calendar.getInstance()
        // Guarded: a malformed/blank date used to throw NumberFormatException and crash the
        // screen that renders a revision schedule (imported or hand-typed dates included).
        val year = parts.getOrNull(0)?.trim()?.toIntOrNull()
        val month = parts.getOrNull(1)?.trim()?.toIntOrNull()
        val day = parts.getOrNull(2)?.trim()?.toIntOrNull()
        if (year != null && month != null && day != null) {
            cal.set(year, month - 1, day)
        }
        cal.add(Calendar.DAY_OF_MONTH, days)
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun currentEpochDay(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis / 86_400_000L
    }

    fun formatMinutes12Hour(minutesFromMidnight: Int): String {
        val clamped = minutesFromMidnight.coerceIn(0, 1439)
        val hour24 = clamped / 60
        val min = clamped % 60
        val amPm = if (hour24 < 12) "AM" else "PM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%d:%02d %s", hour12, min, amPm)
    }

    fun gujaratiGreeting(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when {
            hour < 12 -> "શુભ સવાર / Good morning"
            hour < 17 -> "શુભ બપોર / Good afternoon"
            else -> "શુભ સાંજ / Good evening"
        }
    }

    fun gujaratiDateBanner(dateIso: String = todayIso()): String {
        val parts = dateIso.split("-")
        if (parts.size != 3) return dateIso
        val year = parts[0].toIntOrNull() ?: 2026
        val month = parts[1].toIntOrNull() ?: 1
        val day = parts[2].toIntOrNull() ?: 1
        val cal = Calendar.getInstance().apply { set(year, month - 1, day) }
        val guMonths = listOf(
            "જાન્યુઆરી", "ફેબ્રુઆરી", "માર્ચ", "એપ્રિલ", "મે", "જૂન",
            "જુલાઈ", "ઓગસ્ટ", "સપ્ટેમ્બર", "ઓક્ટોબર", "નવેમ્બર", "ડિસેમ્બર"
        )
        val guDays = mapOf(
            Calendar.SUNDAY to "રવિવાર",
            Calendar.MONDAY to "સોમવાર",
            Calendar.TUESDAY to "મંગળવાર",
            Calendar.WEDNESDAY to "બુધવાર",
            Calendar.THURSDAY to "ગુરુવાર",
            Calendar.FRIDAY to "શુક્રવાર",
            Calendar.SATURDAY to "શનિવાર"
        )
        val mName = guMonths.getOrElse(month - 1) { "" }
        val dName = guDays[cal.get(Calendar.DAY_OF_WEEK)] ?: ""
        return "$day $mName, $year • $dName"
    }

    fun daysUntil(targetIso: String): Long? {
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val target = sdf.parse(targetIso)?.time ?: return null
            val today = sdf.parse(todayIso())?.time ?: return null
            (target - today) / 86_400_000L
        }.getOrNull()
    }

    fun parseColorHex(hex: String, fallback: Color = Color(0xFF0066F5)): Color {
        return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
    }
}

fun parseMarkdownAnnotatedString(
    markdown: String,
    headingColor: Color = Color.Unspecified
): AnnotatedString = buildAnnotatedString {
    val lines = markdown.replace("\r\n", "\n").lines()
    var inCodeBlock = false
    lines.forEachIndexed { idx, rawLine ->
        val trimmed = rawLine.trimEnd()
        // Fenced code blocks (```text ... ```) render as monospace "diagram boxes"
        // without the fence markers — this is how topper-grade diagrams display.
        if (trimmed.trimStart().startsWith("```")) {
            inCodeBlock = !inCodeBlock
            if (idx < lines.lastIndex) append("\n")
            return@forEachIndexed
        }
        if (inCodeBlock) {
            pushStyle(SpanStyle(fontFamily = FontFamily.Monospace))
            append(rawLine)
            pop()
            if (idx < lines.lastIndex) append("\n")
            return@forEachIndexed
        }
        val headingLevel = when {
            trimmed.startsWith("### ") -> 3
            trimmed.startsWith("## ") -> 2
            trimmed.startsWith("# ") -> 1
            else -> 0
        }
        val cleanLine = when (headingLevel) {
            1 -> trimmed.removePrefix("# ").trim()
            2 -> trimmed.removePrefix("## ").trim()
            3 -> trimmed.removePrefix("### ").trim()
            else -> {
                val bullet = trimmed.trimStart()
                if (bullet.startsWith("- ") || bullet.startsWith("* ")) {
                    "• " + bullet.drop(2).trimStart()
                } else {
                    trimmed
                }
            }
        }

        if (headingLevel > 0) {
            val style = SpanStyle(
                fontWeight = FontWeight.Bold,
                fontSize = if (headingLevel == 1) 15.sp else 14.sp,
                color = headingColor
            )
            pushStyle(style)
            append(cleanLine.replace("**", ""))
            pop()
        } else {
            var cursor = 0
            while (cursor < cleanLine.length) {
                val openIdx = cleanLine.indexOf("**", cursor)
                if (openIdx == -1) {
                    append(cleanLine.substring(cursor))
                    break
                }
                val closeIdx = cleanLine.indexOf("**", openIdx + 2)
                if (closeIdx == -1) {
                    append(cleanLine.substring(cursor))
                    break
                }
                if (openIdx > cursor) {
                    append(cleanLine.substring(cursor, openIdx))
                }
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(cleanLine.substring(openIdx + 2, closeIdx))
                pop()
                cursor = closeIdx + 2
            }
        }
        if (idx < lines.lastIndex) append("\n")
    }
}

@Composable
fun FormattedMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    color: Color = MaterialTheme.colorScheme.onSurface,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val headingColor = MaterialTheme.colorScheme.primary
    val annotated = remember(markdown, headingColor) {
        parseMarkdownAnnotatedString(markdown, headingColor = headingColor)
    }
    Text(
        text = annotated,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow
    )
}


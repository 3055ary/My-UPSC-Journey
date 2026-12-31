package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalUpscColors
import kotlinx.coroutines.delay

/**
 * Normalises a user-typed web link.
 *
 * - blank input → `""` (no link)
 * - a bare host such as `example.com/page` gets `https://` in front
 * - only `http` / `https` links are accepted; anything else (or a value with no host) → `null`
 */
fun normalizeWebLink(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    // In-app card links are accepted as-is (only well-formed ones).
    if (withScheme.startsWith("$CARD_LINK_SCHEME://", ignoreCase = true)) {
        return if (parseCardLink(withScheme) != null) withScheme else null
    }
    val uri = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return null
    if (uri.host.isNullOrBlank() || uri.host?.contains(' ') == true) return null
    return withScheme
}

/** Opens [url] in the user's browser. Returns false when no app can handle it. */
fun openWebLink(context: Context, url: String): Boolean {
    if (url.isBlank()) return false
    return runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}

/** Copies [url] to the clipboard and shows a short confirmation. */
fun copyWebLink(context: Context, url: String) {
    if (url.isBlank()) return
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager ?: return
    cm.setPrimaryClip(android.content.ClipData.newPlainText("link", url))
    Toast.makeText(context, "લિંક કોપી થઈ 🔗", Toast.LENGTH_SHORT).show()
}

/**
 * 🔗 link button used everywhere a web link is shown. Tapping it copies [url] to the
 * clipboard (icon turns into ✓ for a moment). Disabled when there is no link.
 */
@Composable
fun LinkCopyButton(
    url: String,
    modifier: Modifier = Modifier,
    contentDescription: String = "લિંક કોપી કરો"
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
            if (url.isBlank()) return@IconButton
            clipboard.setText(AnnotatedString(url))
            copied = true
            Toast.makeText(context, "લિંક કોપી થઈ 🔗", Toast.LENGTH_SHORT).show()
        },
        enabled = url.isNotBlank(),
        modifier = modifier.size(32.dp).testTag("link_copy_button")
    ) {
        Icon(
            imageVector = if (copied) Icons.Default.Check else Icons.Default.Link,
            contentDescription = if (copied) "લિંક કોપી થઈ" else contentDescription,
            tint = when {
                copied -> ext.emerald
                url.isBlank() -> ext.textMuted.copy(alpha = 0.4f)
                else -> ext.cyan
            },
            modifier = Modifier.size(18.dp)
        )
    }
}

package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.StartupStatus
import com.example.ui.theme.LocalUpscColors
import kotlinx.coroutines.delay

/**
 * First-launch gate: shows which initialization phase is running (seed +
 * paper banks) so the install/first-open process is VISIBLE instead of a
 * silent slow load. Flips itself open after [onTimeout] as a safety net.
 */
@Composable
fun AppStartupScreen(
    status: StartupStatus,
    onTimeout: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        delay(20_000)
        onTimeout()
    }
    val progress = if (status.total > 0) {
        (status.step.toFloat() / status.total.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Surface(
        modifier = modifier.testTag("app_startup_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "My UPSC Journey",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "એપ તૈયાર થઈ રહી છે… (ડેટા લોડ થાય છે)",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalUpscColors.current.textMuted,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            CircularProgressIndicator(
                modifier = Modifier.testTag("app_startup_spinner"),
                strokeWidth = 4.dp
            )
            Spacer(modifier = Modifier.height(20.dp))
            if (status.total > 0) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(6.dp)
                        .testTag("app_startup_bar"),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "${status.step}/${status.total} • ${status.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
            } else {
                Text(
                    text = status.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "એક વાર તૈયાર થઈ જશે પછી દર વખતે ઝડપથી ખૂલશે.",
                style = MaterialTheme.typography.bodySmall,
                color = LocalUpscColors.current.textMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

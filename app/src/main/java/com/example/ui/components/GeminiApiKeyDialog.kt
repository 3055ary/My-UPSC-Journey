package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.firebase.GeminiDirectFallbackClient
import com.example.ui.theme.LocalUpscColors

@Composable
fun GeminiApiKeyDialog(
    onDismiss: () -> Unit,
    onSaved: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalUpscColors.current
    var apiKey by remember { mutableStateOf(GeminiDirectFallbackClient.getUserApiKey(context)) }
    var showKey by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gemini API Key (વૈકલ્પિક)", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "જો Firebase App Check ટોકન અમાન્ય બતાવે, તો Google AI Studio (aistudio.google.com) માંથી મફત Gemini API Key અહીં સેવ કરો. આ કી ફક્ત તમારા ફોનમાં જ સુરક્ષિત રહે છે.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("AIza... API Key") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { showKey = !showKey }) {
                        Text(if (showKey) "છુપાવો" else "બતાવો")
                    }
                    if (GeminiDirectFallbackClient.hasUserApiKey(context)) {
                        TextButton(onClick = {
                            GeminiDirectFallbackClient.setUserApiKey(context, "")
                            onSaved(false)
                            onDismiss()
                        }) {
                            Text("કી દૂર કરો", color = ext.coral)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                GeminiDirectFallbackClient.setUserApiKey(context, apiKey)
                onSaved(apiKey.isNotBlank())
                onDismiss()
            }) {
                Text("સેવ કરો")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("રદ કરો")
            }
        }
    )
}

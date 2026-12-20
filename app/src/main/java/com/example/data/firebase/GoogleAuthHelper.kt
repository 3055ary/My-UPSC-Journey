package com.example.data.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.ui.components.DarkCard
import com.example.ui.theme.LocalUpscColors
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "GoogleAuthHelper"

/**
 * Finds the Activity from a Context or ContextWrapper.
 */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Reads the manually configured Firebase Google Web Client ID.
 */
private fun getDefaultWebClientId(context: Context): String? {
    return try {
        context.getString(R.string.default_web_client_id)
            .takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Unable to read Firebase Web Client ID.", e)
        null
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (currentFirebaseUserOrNull() != null) {
        onAuthSuccess()
        return
    }

    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }

    val clientId = getDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }

    scope.launch {
        try {
            val auth = firebaseAuthOrNull() ?: run {
                onUnauthenticated()
                return@launch
            }
            if (auth.currentUser != null) {
                onAuthSuccess()
                return@launch
            }

            // Option/request construction can also fail on unsupported devices, so keep the
            // entire sign-in path inside the guarded coroutine.
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val credential = credentialManager
                .getCredential(activity, request)
                .credential

            if (
                credential is CustomCredential &&
                credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val token = GoogleIdTokenCredential
                    .createFrom(credential.data)
                    .idToken

                auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()

                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.d(AUTH_TAG, "No automatic Google credential available.")
            onUnauthenticated()
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Automatic Google Sign-In not completed: ${e.localizedMessage}")
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Google Sign-In માટે Activity ઉપલબ્ધ નથી.")
        return
    }

    val clientId = getDefaultWebClientId(context) ?: run {
        onAuthError(
            "Google Sign-In રૂપરેખાંકન ખૂટે છે. Firebase Web Client ID તપાસો."
        )
        return
    }

    scope.launch {
        try {
            val auth = firebaseAuthOrNull() ?: run {
                onAuthError("Firebase उपलब्ध નથી. ઑફલાઇન ફીચર્સનો ઉપયોગ કરી શકો છો.")
                return@launch
            }
            val signInOption = GetSignInWithGoogleOption.Builder(
                serverClientId = clientId
            ).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val credential = credentialManager
                .getCredential(activity, request)
                .credential

            if (
                credential is CustomCredential &&
                credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val token = GoogleIdTokenCredential
                    .createFrom(credential.data)
                    .idToken

                auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()

                onAuthSuccess()
            } else {
                onAuthError("અણધાર્યો લૉગિન પ્રકાર પ્રાપ્ત થયો.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(
                AUTH_TAG,
                "Google Sign-In cancelled or dismissed.",
                e
            )
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            Log.w(AUTH_TAG, "No Google credential available on device.", e)
            onAuthError(
                "આ ડિવાઇસમાં Google એકાઉન્ટ ઉમેરેલું નથી. Android Settings > Accounts માં Google એકાઉન્ટ ઉમેરી ફરી પ્રયાસ કરો."
            )
        } catch (e: CancellationException) {
            onAuthCancelled()
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed.", e)
            onAuthError(
                e.localizedMessage ?: "Google Sign-In નિષ્ફળ ગયું."
            )
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(
                    ClearCredentialStateRequest()
                )
            } catch (e: Exception) {
                Log.w(
                    AUTH_TAG,
                    "Failed to clear credential state: ${e.message}"
                )
            } finally {
                firebaseAuthOrNull()?.signOut()
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun GoogleSignInButton(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Google વડે સાઇન ઇન કરો"
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val credentialManager = remember(context) {
        createCredentialManagerOrNull(context)
    }

    var isLoading by remember {
        mutableStateOf(false)
    }

    Button(
        onClick = {
            val manager = credentialManager
            if (manager == null) {
                onAuthError("Google Sign-In આ ડિવાઇસમાં ઉપલબ્ધ નથી. ઑફલાઇન ફીચર્સ વાપરી શકો છો.")
                return@Button
            }
            isLoading = true

            onGoogleSignInClicked(
                context = context,
                credentialManager = manager,
                onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess()
                },
                onAuthError = { message ->
                    isLoading = false
                    onAuthError(message)
                },
                scope = scope,
                onAuthCancelled = {
                    isLoading = false
                }
            )
        },
        enabled = !isLoading,
        modifier = modifier.testTag("google_sign_in_btn")
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp
            )

            Spacer(Modifier.width(8.dp))
            Text("સાઇન ઇન થઈ રહ્યું છે...")
        } else {
            Icon(
                imageVector = Icons.Default.AccountCircle,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )

            Spacer(Modifier.width(8.dp))
            Text(label)
        }
    }
}

@Composable
fun CloudAuthGateCard(
    title: String = "Mains AI અને ક્લાઉડ સિંક માટે સાઇન ઇન કરો",
    subtitle: String = "તમારા AI Mains મૂલ્યાંકન, મોક ટેસ્ટ, સ્માર્ટ નોટ્સ અને Mains PYQs સુરક્ષિત રીતે તમારા Google એકાઉન્ટમાં સાચવવા માટે સાઇન ઇન જરૂરી છે. ઓફલાઇન Prelims ફીચર્સ સામાન્ય રીતે ચાલતા રહેશે.",
    onAuthSuccess: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = LocalUpscColors.current

    var errorMsg by remember {
        mutableStateOf<String?>(null)
    }

    DarkCard(
        elevated = true,
        accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
        modifier = modifier
            .fillMaxWidth()
            .testTag("cloud_auth_gate_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted,
                textAlign = TextAlign.Center
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CloudDone,
                    contentDescription = null,
                    tint = ext.emerald,
                    modifier = Modifier.size(16.dp)
                )

                Text(
                    text = "ખાનગી ડેટા સુરક્ષા • ગમે ત્યારે ડેટા ડિલીટ કરવાની સુવિધા",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.emerald
                )
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.coral,
                    textAlign = TextAlign.Center
                )
            }

            GoogleSignInButton(
                onAuthSuccess = {
                    errorMsg = null
                    onAuthSuccess()
                },
                onAuthError = {
                    errorMsg = it
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
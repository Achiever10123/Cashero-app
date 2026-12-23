package org.cashero.ai.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.cashero.ai.R
import org.cashero.ai.ui.theme.CasheroTheme

private const val TAG = "AuthScreen"

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

suspend fun signOutOfFirebase(context: Context) = withContext(NonCancellable) {
    runCatching { Firebase.auth.signOut() }
        .onFailure { Log.w(TAG, "Firebase signOut warning", it) }
    runCatching {
        CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }.onFailure { Log.w(TAG, "clearCredentialState warning", it) }
}

private suspend fun exchangeGoogleIdToken(idToken: String) {
    val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
    Firebase.auth.signInWithCredential(firebaseCredential).await()
}

private suspend fun attemptSilentGoogleSignIn(context: Context) {
    val activity = context.findActivity() ?: return
    val serverClientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
        ?.takeIf { it.isNotBlank() } ?: return
    val option = GetGoogleIdOption.Builder()
        .setServerClientId(serverClientId)
        .setFilterByAuthorizedAccounts(true)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(option)
        .build()
    try {
        val result = CredentialManager.create(activity).getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            exchangeGoogleIdToken(googleCred.idToken)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: NoCredentialException) {
        // Expected on first launch; stay on sign-in screen quietly.
    } catch (e: GetCredentialCancellationException) {
        Log.d(TAG, "Silent Google sign-in cancelled", e)
    } catch (e: Exception) {
        Log.w(TAG, "Silent Google sign-in unavailable", e)
    }
}

private suspend fun performInteractiveGoogleSignIn(context: Context): String? {
    val activity = context.findActivity() ?: return "Could not open Google Sign-In."
    val serverClientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
    if (serverClientId.isNullOrBlank()) {
        return "Google Sign-In configuration is missing (default_web_client_id)."
    }
    val option = GetSignInWithGoogleOption.Builder(serverClientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(option)
        .build()
    return try {
        val result = CredentialManager.create(activity).getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            exchangeGoogleIdToken(googleCred.idToken)
            null
        } else {
            "Unexpected credential type returned by Google Sign-In."
        }
    } catch (e: GetCredentialCancellationException) {
        Log.d(TAG, "Google Sign-In cancelled by user", e)
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialException) {
        Log.e(TAG, "Google Sign-In failed", e)
        e.message ?: "Google Sign-In failed. Please try again."
    } catch (e: Exception) {
        Log.e(TAG, "Unexpected sign-in error", e)
        e.message ?: "Unable to sign in right now. Please try again."
    }
}

@Composable
fun AuthScreen(
    onContinueAsGuest: () -> Unit = {},
    allowSilentSignIn: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(allowSilentSignIn) {
        if (allowSilentSignIn) {
            attemptSilentGoogleSignIn(context)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = CasheroTheme.colors.bg,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = CasheroTheme.colors.accent.copy(alpha = 0.14f),
                    modifier = Modifier.size(84.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_cashero_logo_1797949210738),
                            contentDescription = "Cashero AI logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(20.dp)),
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    text = "Cashero AI",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = CasheroTheme.colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Track budgets, freelancer income, and goals across devices with real-time cloud sync and Gemini-powered insights.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CasheroTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = CasheroTheme.colors.card,
                    border = BorderStroke(1.dp, CasheroTheme.colors.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        AuthFeatureRow(
                            icon = Icons.Rounded.CloudSync,
                            title = "Real-Time Cloud Sync",
                            subtitle = "Private per-account backup for expenses, goals, invoices, and settings.",
                        )
                        AuthFeatureRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "Cashero Intelligence",
                            subtitle = "Chat with Gemini to analyze spending and propose budget actions.",
                        )
                        AuthFeatureRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Smart Budget Alerts",
                            subtitle = "Instant alerts when categories or monthly limits get close.",
                        )
                    }
                }

                Spacer(Modifier.height(28.dp))

                if (errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CasheroTheme.colors.red.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.red,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }

                Button(
                    onClick = {
                        if (isLoading) return@Button
                        isLoading = true
                        errorMessage = null
                        scope.launch {
                            val err = performInteractiveGoogleSignIn(context)
                            errorMessage = err
                            isLoading = false
                        }
                    },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CasheroTheme.colors.accent,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("google_sign_in_button"),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Signing in…", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("Continue with Google", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onContinueAsGuest,
                    enabled = !isLoading,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CasheroTheme.colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("continue_guest_button"),
                ) {
                    Text(
                        "Continue without signing in",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = CasheroTheme.colors.textPrimary,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Guest mode saves data privately on this device. Sign in with Google anytime for cloud sync and feedback.",
                    style = MaterialTheme.typography.labelSmall,
                    color = CasheroTheme.colors.textMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Row(verticalAlignment = Alignment.Top) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = CasheroTheme.colors.accent.copy(alpha = 0.12f),
            modifier = Modifier.size(36.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CasheroTheme.colors.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = CasheroTheme.colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textSecondary)
        }
    }
}

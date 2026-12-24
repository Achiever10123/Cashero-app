package org.cashero.ai.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.cashero.ai.R
import org.cashero.ai.data.AppUpdateManager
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

private data class SignInErrorInfo(
    val title: String,
    val message: String,
    val diagnosticDetails: String,
)

private fun buildSignInErrorInfo(
    context: Context,
    exception: Throwable,
): SignInErrorInfo {
    val raw = exception.message.orEmpty()
    val lower = raw.lowercase()
    val sha1 = AppUpdateManager.getInstalledSigningSha1(context) ?: "unknown"
    val details = "Type: ${exception::class.java.simpleName}\nMessage: $raw\nSHA-1: $sha1\nPackage: ${context.packageName}"

    return when {
        exception is FirebaseNetworkException || lower.contains("network") || lower.contains("timeout") -> {
            SignInErrorInfo(
                title = "Connection issue",
                message = "Could not reach Google or Firebase. Check your internet connection and try again.",
                diagnosticDetails = details,
            )
        }
        lower.contains("28444") || lower.contains("developer console") || lower.contains("developer_error") ||
            lower.contains("reauth failed") || lower.contains("12500") || lower.contains("sha-1") ||
            lower.contains("not authorized") -> {
            SignInErrorInfo(
                title = "App signing key not registered",
                message = "Google Sign-In rejected this build's signing key. Register this SHA-1 in Firebase Console (Project Settings > Android app), or install the build signed with the original keystore:\nSHA-1: $sha1",
                diagnosticDetails = details,
            )
        }
        exception is NoCredentialException -> {
            SignInErrorInfo(
                title = "No Google account available",
                message = "No Gmail account could be used by Google Play Services. Make sure a Google account is signed in under Android Settings > Accounts, then retry.",
                diagnosticDetails = details,
            )
        }
        exception is GetCredentialProviderConfigurationException || exception is GetCredentialUnsupportedException -> {
            SignInErrorInfo(
                title = "Google Play Services issue",
                message = "Credential Manager is unavailable or outdated on this device. Update Google Play Services and try again.",
                diagnosticDetails = details,
            )
        }
        exception is GoogleIdTokenParsingException -> {
            SignInErrorInfo(
                title = "Invalid Google token",
                message = "Could not read the Google sign-in token. Update Google Play Services and retry.",
                diagnosticDetails = details,
            )
        }
        exception is FirebaseAuthException -> {
            SignInErrorInfo(
                title = "Firebase sign-in failed (${exception.errorCode})",
                message = raw.ifBlank { "Firebase rejected the Google credential. Please try again." },
                diagnosticDetails = details,
            )
        }
        else -> {
            SignInErrorInfo(
                title = "Sign-in failed",
                message = raw.ifBlank { "Google Sign-In could not complete. Please try again or continue without signing in." },
                diagnosticDetails = details,
            )
        }
    }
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

private suspend fun requestCredentialAndSignIn(
    activity: Activity,
    credentialManager: CredentialManager,
    request: GetCredentialRequest,
) {
    val result = credentialManager.getCredential(activity, request)
    val credential = result.credential
    if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
        val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
        exchangeGoogleIdToken(googleCred.idToken)
    } else {
        throw IllegalStateException("Unexpected credential type returned by Google Sign-In.")
    }
}

private suspend fun performInteractiveGoogleSignIn(context: Context): SignInErrorInfo? {
    val activity = context.findActivity()
        ?: return SignInErrorInfo(
            title = "Window unavailable",
            message = "Could not open Google Sign-In from this screen. Please restart the app and try again.",
            diagnosticDetails = "Activity context was null",
        )
    val serverClientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
    if (serverClientId.isNullOrBlank()) {
        return SignInErrorInfo(
            title = "Sign-in misconfigured",
            message = "Google Sign-In configuration is missing (default_web_client_id).",
            diagnosticDetails = "Missing R.string.default_web_client_id",
        )
    }

    val credentialManager = CredentialManager.create(activity)
    // Primary interactive option: one option per GetCredentialRequest for API 36 responsiveness.
    val primaryRequest = GetCredentialRequest.Builder()
        .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId).build())
        .build()

    return try {
        requestCredentialAndSignIn(activity, credentialManager, primaryRequest)
        null
    } catch (e: GetCredentialCancellationException) {
        Log.w(TAG, "Google Sign-In cancelled by user", e)
        null
    } catch (e: CancellationException) {
        throw e
    } catch (primaryErr: GetCredentialException) {
        Log.w(TAG, "Primary Google Sign-In failed, trying Google ID fallback", primaryErr)
        val shouldFallback = primaryErr is NoCredentialException ||
            primaryErr is GetCredentialUnsupportedException ||
            primaryErr.message.orEmpty().contains("28444", ignoreCase = true) ||
            primaryErr.message.orEmpty().contains("cannot find a matching credential", ignoreCase = true)
        if (!shouldFallback) {
            return buildSignInErrorInfo(context, primaryErr)
        }
        // Fallback: single GetGoogleIdOption allowing any Google account on the device.
        try {
            val fallbackOption = GetGoogleIdOption.Builder()
                .setServerClientId(serverClientId)
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(false)
                .build()
            val fallbackRequest = GetCredentialRequest.Builder()
                .addCredentialOption(fallbackOption)
                .build()
            requestCredentialAndSignIn(activity, credentialManager, fallbackRequest)
            null
        } catch (cancelErr: GetCredentialCancellationException) {
            Log.w(TAG, "Fallback Google Sign-In cancelled by user", cancelErr)
            null
        } catch (cancelErr: CancellationException) {
            throw cancelErr
        } catch (fallbackErr: Exception) {
            Log.e(TAG, "Fallback Google Sign-In also failed", fallbackErr)
            buildSignInErrorInfo(context, primaryErr)
        }
    } catch (e: Exception) {
        Log.e(TAG, "Unexpected sign-in error", e)
        buildSignInErrorInfo(context, e)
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
    var errorInfo by remember { mutableStateOf<SignInErrorInfo?>(null) }
    var copiedFeedback by remember { mutableStateOf(false) }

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
                .verticalScroll(rememberScrollState())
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
                    text = "Track budgets, freelancer income, and goals across devices with real-time cloud sync and smart insights.",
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
                            subtitle = "Smart spending analysis, weekly check-ins, and proposed budget actions.",
                        )
                        AuthFeatureRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Smart Budget Alerts",
                            subtitle = "Instant alerts when categories or monthly limits get close.",
                        )
                    }
                }

                Spacer(Modifier.height(28.dp))

                errorInfo?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CasheroTheme.colors.red.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, CasheroTheme.colors.red.copy(alpha = 0.30f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = CasheroTheme.colors.red,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = err.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = CasheroTheme.colors.red,
                                )
                            }
                            Text(
                                text = err.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            TextButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Cashero Sign-In Error", err.diagnosticDetails))
                                    copiedFeedback = true
                                },
                                modifier = Modifier.testTag("copy_auth_error_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (copiedFeedback) "Details copied" else "Copy error details")
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }

                Button(
                    onClick = {
                        if (isLoading) return@Button
                        isLoading = true
                        errorInfo = null
                        copiedFeedback = false
                        scope.launch {
                            errorInfo = performInteractiveGoogleSignIn(context)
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
                        Text("Signing in...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text(
                            "Continue with Google",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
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

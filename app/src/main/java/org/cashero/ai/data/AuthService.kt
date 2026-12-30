package org.cashero.ai.data

import android.app.Activity
import android.content.Context
import android.util.Log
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
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.cashero.ai.R
import org.cashero.ai.domain.AuthValidator

data class AuthErrorInfo(
    val title: String,
    val message: String,
    val diagnosticDetails: String,
    val showSupportDetails: Boolean = false,
)

object AuthService {
    private const val TAG = "AuthService"

    suspend fun signOut(context: Context) = withContext(NonCancellable) {
        runCatching { Firebase.auth.signOut() }
            .onFailure { Log.w(TAG, "Firebase signOut warning", it) }
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }.onFailure { Log.w(TAG, "clearCredentialState warning", it) }
    }

    suspend fun deleteCurrentAccount(context: Context): AuthErrorInfo? {
        val user = Firebase.auth.currentUser
            ?: return AuthErrorInfo(
                title = "Not signed in",
                message = "Sign in again to delete your account.",
                diagnosticDetails = "currentUser was null",
            )
        return try {
            user.delete().await()
            runCatching {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthException) {
            if (e.errorCode == "ERROR_REQUIRES_RECENT_LOGIN") {
                AuthErrorInfo(
                    title = "Please sign in again",
                    message = "For your security, sign out and sign back in before deleting your account.",
                    diagnosticDetails = "ERROR_REQUIRES_RECENT_LOGIN",
                )
            } else {
                mapEmailAuthError(e, isSignUp = false)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Account deletion failed: ${e::class.java.simpleName}")
            mapEmailAuthError(e, isSignUp = false)
        }
    }

    suspend fun signInWithEmail(
        email: String,
        password: String,
    ): AuthErrorInfo? {
        val normalizedEmail = AuthValidator.normalizeEmail(email)
        val validationError = AuthValidator.validateSignIn(normalizedEmail, password)
        if (validationError != null) {
            return AuthErrorInfo(
                title = "Check your details",
                message = validationError,
                diagnosticDetails = "Client validation failed",
            )
        }
        return try {
            Firebase.auth.signInWithEmailAndPassword(normalizedEmail, password).await()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Email sign-in failed: ${e::class.java.simpleName}")
            mapEmailAuthError(e, isSignUp = false)
        }
    }

    suspend fun signUpWithEmail(
        displayName: String,
        email: String,
        password: String,
        confirmPassword: String,
    ): AuthErrorInfo? {
        val trimmedName = displayName.trim()
        val normalizedEmail = AuthValidator.normalizeEmail(email)
        val validationError = AuthValidator.validateSignUp(
            displayName = trimmedName,
            email = normalizedEmail,
            password = password,
            confirmPassword = confirmPassword,
        )
        if (validationError != null) {
            return AuthErrorInfo(
                title = "Check your details",
                message = validationError,
                diagnosticDetails = "Client validation failed",
            )
        }
        return try {
            val result = Firebase.auth
                .createUserWithEmailAndPassword(normalizedEmail, password)
                .await()
            val user = result.user
            if (user != null) {
                if (trimmedName.isNotEmpty()) {
                    try {
                        val profileUpdate = userProfileChangeRequest {
                            this.displayName = trimmedName
                        }
                        user.updateProfile(profileUpdate).await()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (profileErr: Exception) {
                        Log.w(TAG, "Profile displayName update warning", profileErr)
                    }
                }
                try {
                    user.sendEmailVerification().await()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (verifyErr: Exception) {
                    Log.w(TAG, "Email verification send warning", verifyErr)
                }
            }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Email sign-up failed: ${e::class.java.simpleName}")
            mapEmailAuthError(e, isSignUp = true)
        }
    }

    suspend fun sendPasswordReset(email: String): AuthErrorInfo? {
        val normalizedEmail = AuthValidator.normalizeEmail(email)
        val validationError = AuthValidator.validatePasswordReset(normalizedEmail)
        if (validationError != null) {
            return AuthErrorInfo(
                title = "Check your email",
                message = validationError,
                diagnosticDetails = "Client validation failed",
            )
        }
        return try {
            Firebase.auth.sendPasswordResetEmail(normalizedEmail).await()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            // Return success to prevent account enumeration.
            Log.d(TAG, "Password reset requested for unknown email")
            null
        } catch (e: Exception) {
            Log.w(TAG, "Password reset failed: ${e::class.java.simpleName}")
            mapEmailAuthError(e, isSignUp = false)
        }
    }

    fun isEmailPasswordUser(user: FirebaseUser?): Boolean {
        if (user == null) return false
        return user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
    }

    suspend fun reauthenticateEmailPassword(password: String): AuthErrorInfo? {
        val user = Firebase.auth.currentUser
            ?: return AuthErrorInfo(
                title = "Not signed in",
                message = "Sign in again to reset your PIN.",
                diagnosticDetails = "currentUser was null",
            )
        if (!isEmailPasswordUser(user)) {
            return AuthErrorInfo(
                title = "Not available",
                message = "Use Google verification to reset the PIN for this account.",
                diagnosticDetails = "Provider is not password",
            )
        }
        val email = user.email?.takeIf { it.isNotBlank() }
            ?: return AuthErrorInfo(
                title = "Account email missing",
                message = "Unable to verify your email address.",
                diagnosticDetails = "user.email was empty",
            )
        if (password.isBlank()) {
            return AuthErrorInfo(
                title = "Enter your password",
                message = "Enter your account password to confirm your identity.",
                diagnosticDetails = "Empty password",
            )
        }
        return try {
            val credential = EmailAuthProvider.getCredential(email, password)
            user.reauthenticate(credential).await()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (_: FirebaseAuthInvalidCredentialsException) {
            AuthErrorInfo(
                title = "Incorrect password",
                message = "That password did not match. If you reset it from the email link, enter the new password.",
                diagnosticDetails = "Reauthentication rejected",
            )
        } catch (e: Exception) {
            Log.w(TAG, "PIN reset reauthentication failed: ${e::class.java.simpleName}")
            mapEmailAuthError(e, isSignUp = false)
        }
    }

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String,
    ): AuthErrorInfo? {
        val user = Firebase.auth.currentUser
            ?: return AuthErrorInfo(
                title = "Not signed in",
                message = "Sign in again to change your password.",
                diagnosticDetails = "currentUser was null",
            )
        if (!isEmailPasswordUser(user)) {
            return AuthErrorInfo(
                title = "Not available",
                message = "Password changes are only available for email and password accounts.",
                diagnosticDetails = "Provider is not password",
            )
        }
        val email = user.email?.takeIf { it.isNotBlank() }
            ?: return AuthErrorInfo(
                title = "Account email missing",
                message = "Unable to verify your email address for password change.",
                diagnosticDetails = "user.email was empty",
            )
        val validationError = AuthValidator.validateChangePassword(
            currentPassword = currentPassword,
            newPassword = newPassword,
            confirmPassword = confirmPassword,
        )
        if (validationError != null) {
            return AuthErrorInfo(
                title = "Check your passwords",
                message = validationError,
                diagnosticDetails = "Client validation failed",
            )
        }
        return try {
            val credential = EmailAuthProvider.getCredential(email, currentPassword)
            user.reauthenticate(credential).await()
            user.updatePassword(newPassword).await()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            AuthErrorInfo(
                title = "Current password incorrect",
                message = "Your current password did not match. Please try again.",
                diagnosticDetails = "Reauthentication rejected",
            )
        } catch (e: Exception) {
            Log.w(TAG, "Password change failed: ${e::class.java.simpleName}")
            mapEmailAuthError(e, isSignUp = false)
        }
    }

    suspend fun attemptSilentGoogleSignIn(activity: Activity) {
        val serverClientId = runCatching { activity.getString(R.string.default_web_client_id) }
            .getOrNull()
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
            // Expected on first launch; stay quietly on sign-in screen.
        } catch (e: GetCredentialCancellationException) {
            Log.d(TAG, "Silent Google sign-in cancelled", e)
        } catch (e: Exception) {
            Log.w(TAG, "Silent Google sign-in unavailable", e)
        }
    }

    suspend fun performInteractiveGoogleSignIn(
        context: Context,
        activity: Activity?,
    ): AuthErrorInfo? {
        if (activity == null) {
            return AuthErrorInfo(
                title = "Window unavailable",
                message = "Could not open Google Sign-In from this screen. Please restart the app and try again.",
                diagnosticDetails = "Activity context was null",
                showSupportDetails = true,
            )
        }
        val serverClientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
        if (serverClientId.isNullOrBlank()) {
            return AuthErrorInfo(
                title = "Sign-in misconfigured",
                message = "Google Sign-In configuration is missing (default_web_client_id).",
                diagnosticDetails = "Missing R.string.default_web_client_id",
                showSupportDetails = true,
            )
        }

        val credentialManager = CredentialManager.create(activity)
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
                return buildGoogleErrorInfo(context, primaryErr)
            }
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
            } catch (_: GetCredentialCancellationException) {
                null
            } catch (cancelErr: CancellationException) {
                throw cancelErr
            } catch (fallbackErr: Exception) {
                Log.e(TAG, "Fallback Google Sign-In also failed", fallbackErr)
                buildGoogleErrorInfo(context, primaryErr)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected sign-in error", e)
            buildGoogleErrorInfo(context, e)
        }
    }

    private suspend fun exchangeGoogleIdToken(idToken: String) {
        val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
        Firebase.auth.signInWithCredential(firebaseCredential).await()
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

    private fun mapEmailAuthError(
        exception: Throwable,
        isSignUp: Boolean,
    ): AuthErrorInfo {
        val raw = exception.message.orEmpty()
        val lower = raw.lowercase()
        val code = (exception as? FirebaseAuthException)?.errorCode.orEmpty()
        val details = "Type: ${exception::class.java.simpleName}\nCode: ${code.ifBlank { "none" }}"

        if (exception is FirebaseNetworkException || lower.contains("network") || lower.contains("timeout")) {
            return AuthErrorInfo(
                title = "Connection issue",
                message = "Could not reach Firebase. Check your internet connection and try again.",
                diagnosticDetails = details,
            )
        }

        return when {
            code == "ERROR_OPERATION_NOT_ALLOWED" -> AuthErrorInfo(
                title = "Email sign-in not enabled",
                message = "Email/Password sign-in is not turned on yet for this Firebase project. Enable it in Firebase Console under Authentication > Sign-in method.",
                diagnosticDetails = details,
                showSupportDetails = true,
            )
            exception is FirebaseAuthUserCollisionException || code == "ERROR_EMAIL_ALREADY_IN_USE" -> AuthErrorInfo(
                title = "Account already exists",
                message = "An account with this email already exists. Switch to Sign in or reset your password.",
                diagnosticDetails = details,
            )
            exception is FirebaseAuthWeakPasswordException || code == "ERROR_WEAK_PASSWORD" -> AuthErrorInfo(
                title = "Choose a stronger password",
                message = "Use at least ${AuthValidator.MIN_PASSWORD_LENGTH} characters with a mix of letters and numbers.",
                diagnosticDetails = details,
            )
            code == "ERROR_INVALID_EMAIL" -> AuthErrorInfo(
                title = "Invalid email",
                message = "Enter a valid email address and try again.",
                diagnosticDetails = details,
            )
            code == "ERROR_TOO_MANY_REQUESTS" -> AuthErrorInfo(
                title = "Too many attempts",
                message = "Please wait a moment before trying again.",
                diagnosticDetails = details,
            )
            code == "ERROR_USER_DISABLED" -> AuthErrorInfo(
                title = "Account disabled",
                message = "This account has been disabled. Contact support for help.",
                diagnosticDetails = details,
            )
            exception is FirebaseAuthInvalidCredentialsException ||
                exception is FirebaseAuthInvalidUserException ||
                code == "ERROR_INVALID_CREDENTIAL" ||
                code == "ERROR_WRONG_PASSWORD" ||
                code == "ERROR_USER_NOT_FOUND" -> AuthErrorInfo(
                title = if (isSignUp) "Could not create account" else "Sign-in failed",
                message = if (isSignUp) {
                    "Please check your email and password and try again."
                } else {
                    "Incorrect email or password. Please check your details and try again."
                },
                diagnosticDetails = details,
            )
            else -> AuthErrorInfo(
                title = if (isSignUp) "Could not create account" else "Sign-in failed",
                message = "Authentication could not complete. Please try again in a moment.",
                diagnosticDetails = details,
                showSupportDetails = true,
            )
        }
    }

    private fun buildGoogleErrorInfo(
        context: Context,
        exception: Throwable,
    ): AuthErrorInfo {
        val raw = exception.message.orEmpty()
        val lower = raw.lowercase()
        val sha1 = AppUpdateManager.getInstalledSigningSha1(context) ?: "unknown"
        val details = "Type: ${exception::class.java.simpleName}\nMessage: $raw\nSHA-1: $sha1\nPackage: ${context.packageName}"

        return when {
            exception is FirebaseNetworkException || lower.contains("network") || lower.contains("timeout") -> AuthErrorInfo(
                title = "Connection issue",
                message = "Could not reach Google or Firebase. Check your internet connection and try again.",
                diagnosticDetails = details,
                showSupportDetails = true,
            )
            lower.contains("28444") || lower.contains("developer console") || lower.contains("developer_error") ||
                lower.contains("reauth failed") || lower.contains("12500") || lower.contains("sha-1") ||
                lower.contains("not authorized") -> AuthErrorInfo(
                title = "App signing key not registered",
                message = "Google Sign-In rejected this build's signing key. Register this SHA-1 in Firebase Console (Project Settings > Android app), or sign in with email instead.\nSHA-1: $sha1",
                diagnosticDetails = details,
                showSupportDetails = true,
            )
            exception is NoCredentialException -> AuthErrorInfo(
                title = "No Google account available",
                message = "No Google account could be used on this device. Add one in Android Settings > Accounts, or sign in with email.",
                diagnosticDetails = details,
                showSupportDetails = true,
            )
            exception is GetCredentialProviderConfigurationException || exception is GetCredentialUnsupportedException -> AuthErrorInfo(
                title = "Google Play Services issue",
                message = "Credential Manager is unavailable or outdated on this device. Update Google Play Services or use email sign-in.",
                diagnosticDetails = details,
                showSupportDetails = true,
            )
            exception is GoogleIdTokenParsingException -> AuthErrorInfo(
                title = "Invalid Google token",
                message = "Could not read the Google sign-in token. Update Google Play Services and retry.",
                diagnosticDetails = details,
                showSupportDetails = true,
            )
            exception is FirebaseAuthException -> AuthErrorInfo(
                title = "Firebase sign-in failed (${exception.errorCode})",
                message = raw.ifBlank { "Firebase rejected the Google credential. Please try again." },
                diagnosticDetails = details,
                showSupportDetails = true,
            )
            else -> AuthErrorInfo(
                title = "Sign-in failed",
                message = raw.ifBlank { "Google Sign-In could not complete. Please try again or use email sign-in." },
                diagnosticDetails = details,
                showSupportDetails = true,
            )
        }
    }
}

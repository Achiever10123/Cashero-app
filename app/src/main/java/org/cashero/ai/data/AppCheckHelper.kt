package org.cashero.ai.data

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.tasks.await
import org.cashero.ai.BuildConfig

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val APP_CHECK_META_PREFS = "cashero_appcheck_meta"
private const val KEY_DEBUG_TOKEN_FROM_INTENT = "debug_token_from_intent"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val PENDING_RECAPTCHA_PLACEHOLDER = "recaptcha-site-key-pending-publish"
private const val MAX_DEBUG_TOKEN_LENGTH = 256

@Volatile
var activeAppCheckModeLabel: String = "uninitialized"
    private set

@Volatile
var lastAppCheckTokenError: String? = null
    private set

@Volatile
private var installedProviderKey: String? = null

internal enum class AppCheckProviderMode {
    DEBUG,
    RECAPTCHA,
    NONE,
}

internal fun isUsableRecaptchaSiteKey(siteKey: String?): Boolean {
    val trimmed = siteKey?.trim().orEmpty()
    return trimmed.isNotEmpty() && !trimmed.equals(PENDING_RECAPTCHA_PLACEHOLDER, ignoreCase = true)
}

internal fun sanitizeDebugToken(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.length > MAX_DEBUG_TOKEN_LENGTH) return null
    return trimmed
}

internal fun resolveAppCheckProviderMode(
    isDebugBuild: Boolean,
    hasIntentDebugToken: Boolean,
    hasPersistedIntentDebugToken: Boolean,
    hasUsableRecaptchaKey: Boolean,
): AppCheckProviderMode {
    if (isDebugBuild && (hasIntentDebugToken || hasPersistedIntentDebugToken)) {
        return AppCheckProviderMode.DEBUG
    }
    if (hasUsableRecaptchaKey) return AppCheckProviderMode.RECAPTCHA
    return if (isDebugBuild) AppCheckProviderMode.DEBUG else AppCheckProviderMode.NONE
}

fun hasAppCheckDebugTokenExtra(intent: Intent?): Boolean =
    sanitizeDebugToken(intent?.getStringExtra(DEBUG_TOKEN_EXTRA)) != null

suspend fun forceRefreshAppCheckToken(): Result<String> = runCatching {
    val tokenResult = FirebaseAppCheck.getInstance().getAppCheckToken(true).await()
    val token = tokenResult.token
    if (token.isBlank()) {
        throw IllegalStateException("App Check returned an empty token.")
    }
    lastAppCheckTokenError = null
    token
}.onFailure { err ->
    val detail = listOfNotNull(
        err::class.java.simpleName.takeIf { it.isNotBlank() },
        err.message?.trim()?.takeIf { it.isNotBlank() },
    ).joinToString(": ").ifBlank { "Unknown App Check token error" }
    lastAppCheckTokenError = detail
    Log.w(TAG, "Forced App Check token refresh failed (mode=$activeAppCheckModeLabel): $detail", err)
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val intentDebugToken = sanitizeDebugToken(intent?.getStringExtra(DEBUG_TOKEN_EXTRA))
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val debugPrefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        val metaPrefs = context.getSharedPreferences(
            APP_CHECK_META_PREFS,
            Context.MODE_PRIVATE
        )

        if (BuildConfig.DEBUG && intentDebugToken != null) {
            // Synchronous commit() ensures the secret is written before DebugAppCheckProviderFactory reads it.
            debugPrefs.edit()
                .putString(DEBUG_SECRET_KEY, intentDebugToken)
                .commit()
            metaPrefs.edit()
                .putBoolean(KEY_DEBUG_TOKEN_FROM_INTENT, true)
                .commit()
            Log.d(TAG, "App Check debug secret configured from launch intent.")
        }

        val hasPersistedIntentDebugToken = BuildConfig.DEBUG &&
            metaPrefs.getBoolean(KEY_DEBUG_TOKEN_FROM_INTENT, false) &&
            !debugPrefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()

        val resId = context.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            context.packageName
        )
        val siteKey = if (resId != 0) context.getString(resId).trim() else ""
        val usableRecaptcha = isUsableRecaptchaSiteKey(siteKey)

        val mode = resolveAppCheckProviderMode(
            isDebugBuild = BuildConfig.DEBUG,
            hasIntentDebugToken = BuildConfig.DEBUG && intentDebugToken != null,
            hasPersistedIntentDebugToken = hasPersistedIntentDebugToken,
            hasUsableRecaptchaKey = usableRecaptcha,
        )

        val providerKey = when (mode) {
            AppCheckProviderMode.DEBUG -> "debug:${intentDebugToken.orEmpty()}:$hasPersistedIntentDebugToken"
            AppCheckProviderMode.RECAPTCHA -> "recaptcha:$siteKey"
            AppCheckProviderMode.NONE -> "none"
        }
        if (installedProviderKey == providerKey) {
            return
        }

        val appCheck = FirebaseAppCheck.getInstance()
        when (mode) {
            AppCheckProviderMode.DEBUG -> {
                if (intentDebugToken == null && !hasPersistedIntentDebugToken) {
                    activeAppCheckModeLabel = "debug-fallback"
                    Log.w(TAG, "No registered App Check debug token or reCAPTCHA key found; using DebugAppCheckProviderFactory fallback.")
                } else {
                    activeAppCheckModeLabel = "debug-intent"
                }
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                appCheck.setTokenAutoRefreshEnabled(true)
                installedProviderKey = providerKey
                lastAppCheckTokenError = null
                Log.d(TAG, "DebugAppCheckProviderFactory installed (mode=$activeAppCheckModeLabel).")
            }

            AppCheckProviderMode.RECAPTCHA -> {
                // Clear any stale debug metadata so reCAPTCHA is not shadowed by an unregistered token.
                if (metaPrefs.getBoolean(KEY_DEBUG_TOKEN_FROM_INTENT, false)) {
                    metaPrefs.edit().putBoolean(KEY_DEBUG_TOKEN_FROM_INTENT, false).commit()
                }
                activeAppCheckModeLabel = "recaptcha"
                appCheck.installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                appCheck.setTokenAutoRefreshEnabled(true)
                installedProviderKey = providerKey
                lastAppCheckTokenError = null
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            }

            AppCheckProviderMode.NONE -> {
                activeAppCheckModeLabel = "none"
                installedProviderKey = providerKey
                Log.e(TAG, "recaptcha_site_key string resource missing, blank, or placeholder.")
            }
        }
    } catch (e: Exception) {
        activeAppCheckModeLabel = "error"
        lastAppCheckTokenError = "${e::class.java.simpleName}: ${e.message.orEmpty()}"
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

package org.cashero.ai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCheckHelperTest {

    @Test
    fun resolveProviderUsesDebugWhenIntentOrPersistedIntentTokenExistsInDebugBuild() {
        assertEquals(
            AppCheckProviderMode.DEBUG,
            resolveAppCheckProviderMode(
                isDebugBuild = true,
                hasIntentDebugToken = true,
                hasPersistedIntentDebugToken = false,
                hasUsableRecaptchaKey = true,
            ),
        )
        assertEquals(
            AppCheckProviderMode.DEBUG,
            resolveAppCheckProviderMode(
                isDebugBuild = true,
                hasIntentDebugToken = false,
                hasPersistedIntentDebugToken = true,
                hasUsableRecaptchaKey = true,
            ),
        )
    }

    @Test
    fun resolveProviderUsesRecaptchaOnSideloadedDebugBuildWithoutEmulatorToken() {
        assertEquals(
            AppCheckProviderMode.RECAPTCHA,
            resolveAppCheckProviderMode(
                isDebugBuild = true,
                hasIntentDebugToken = false,
                hasPersistedIntentDebugToken = false,
                hasUsableRecaptchaKey = true,
            ),
        )
    }

    @Test
    fun resolveProviderFallsBackToDebugOnlyWhenDebugBuildHasNoRecaptchaKey() {
        assertEquals(
            AppCheckProviderMode.DEBUG,
            resolveAppCheckProviderMode(
                isDebugBuild = true,
                hasIntentDebugToken = false,
                hasPersistedIntentDebugToken = false,
                hasUsableRecaptchaKey = false,
            ),
        )
    }

    @Test
    fun resolveProviderIgnoresDebugTokensInReleaseBuild() {
        assertEquals(
            AppCheckProviderMode.RECAPTCHA,
            resolveAppCheckProviderMode(
                isDebugBuild = false,
                hasIntentDebugToken = true,
                hasPersistedIntentDebugToken = true,
                hasUsableRecaptchaKey = true,
            ),
        )
        assertEquals(
            AppCheckProviderMode.NONE,
            resolveAppCheckProviderMode(
                isDebugBuild = false,
                hasIntentDebugToken = true,
                hasPersistedIntentDebugToken = true,
                hasUsableRecaptchaKey = false,
            ),
        )
    }

    @Test
    fun recaptchaKeyAndDebugTokenValidationRejectPlaceholdersAndBadInputs() {
        assertFalse(isUsableRecaptchaSiteKey(null))
        assertFalse(isUsableRecaptchaSiteKey("   "))
        assertFalse(isUsableRecaptchaSiteKey("recaptcha-site-key-pending-publish"))
        assertTrue(isUsableRecaptchaSiteKey("6LfiQVQuAAAAAPQrfVbL-AZMOVpRPQCIUwmT_Vo-"))

        assertNull(sanitizeDebugToken(null))
        assertNull(sanitizeDebugToken("   "))
        assertNull(sanitizeDebugToken("a".repeat(257)))
        assertEquals("abc-123", sanitizeDebugToken("  abc-123  "))
    }

    @Test
    fun detectsThrottleErrorsAndFormatsFriendlyMessage() {
        assertTrue(isAppCheckThrottleMessage("FirebaseException: Too many attempts."))
        assertTrue(isAppCheckThrottleMessage("appCheck/throttled"))
        assertTrue(isAppCheckThrottleMessage("HTTP 429 rate limit"))
        assertFalse(isAppCheckThrottleMessage("Firebase App Check token is invalid"))

        assertEquals(0, computeRemainingThrottleMinutes(1000L, 1000L))
        assertEquals(1, computeRemainingThrottleMinutes(1000L, 1500L))
        assertEquals(15, computeRemainingThrottleMinutes(0L, 15 * 60_000L))

        val throttledMsg = formatAppCheckFailureMessage(
            mode = "recaptcha",
            detail = "Firebase App Check token is invalid.",
            refreshOutcome = "Token refresh failed: FirebaseException: Too many attempts.",
        )
        assertTrue(throttledMsg.contains("temporarily rate-limited"))
        assertTrue(throttledMsg.contains("15 minutes"))
        assertFalse(throttledMsg.contains(".."))

        val normalMsg = formatAppCheckFailureMessage(
            mode = "recaptcha",
            detail = "Firebase App Check token is invalid.",
            refreshOutcome = "A fresh token was issued, so the Firebase backend rejected it.",
        )
        assertEquals(
            "App Check rejected the AI request (mode: recaptcha): Firebase App Check token is invalid. A fresh token was issued, so the Firebase backend rejected it.",
            normalMsg,
        )
    }
}

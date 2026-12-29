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
        assertTrue(isUsableRecaptchaSiteKey("6Levjk4uAAAAAAkMPkYoLcs0EiXlt3CBbtUvY28y"))

        assertNull(sanitizeDebugToken(null))
        assertNull(sanitizeDebugToken("   "))
        assertNull(sanitizeDebugToken("a".repeat(257)))
        assertEquals("abc-123", sanitizeDebugToken("  abc-123  "))
    }
}

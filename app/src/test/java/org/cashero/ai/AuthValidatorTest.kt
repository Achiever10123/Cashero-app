package org.cashero.ai

import org.cashero.ai.domain.AuthValidator
import org.cashero.ai.domain.LegalDocuments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthValidatorTest {

    @Test
    fun emailValidation_acceptsValidEmails() {
        assertTrue(AuthValidator.isValidEmail("user@example.com"))
        assertTrue(AuthValidator.isValidEmail("  first.last+tag@sub.domain.org  "))
        assertTrue(AuthValidator.isValidEmail("a@b.co"))
    }

    @Test
    fun emailValidation_rejectsMalformedAndOversizedEmails() {
        assertFalse(AuthValidator.isValidEmail(""))
        assertFalse(AuthValidator.isValidEmail("   "))
        assertFalse(AuthValidator.isValidEmail("missing-at.com"))
        assertFalse(AuthValidator.isValidEmail("bad..dots@example.com"))
        assertFalse(AuthValidator.isValidEmail("space in@example.com"))
        assertFalse(AuthValidator.isValidEmail("user@localhost"))
        val oversized = "a".repeat(250) + "@example.com"
        assertFalse(AuthValidator.isValidEmail(oversized))
    }

    @Test
    fun signInValidation_checksEmailAndPassword() {
        assertNull(AuthValidator.validateSignIn("alex@cashero.org", "secret123"))
        assertNotNull(AuthValidator.validateSignIn("invalid", "secret123"))
        assertNotNull(AuthValidator.validateSignIn("alex@cashero.org", ""))
        assertNotNull(AuthValidator.validateSignIn("alex@cashero.org", "x".repeat(129)))
    }

    @Test
    fun signUpValidation_enforcesPolicyAndMatch() {
        assertNull(
            AuthValidator.validateSignUp(
                displayName = "",
                email = "alex@cashero.org",
                password = "strongPassword1",
                confirmPassword = "strongPassword1",
            )
        )
        assertNull(
            AuthValidator.validateSignUp(
                displayName = "Alex Rivera",
                email = "  alex@cashero.org ",
                password = "Password99",
                confirmPassword = "Password99",
            )
        )
        assertEquals(
            "Use at least 8 characters for your password.",
            AuthValidator.validateSignUp("Alex", "alex@cashero.org", "short", "short"),
        )
        assertEquals(
            "Passwords do not match.",
            AuthValidator.validateSignUp("Alex", "alex@cashero.org", "password123", "password124"),
        )
        assertEquals(
            "Password cannot contain spaces.",
            AuthValidator.validateSignUp("Alex", "alex@cashero.org", "pass word1", "pass word1"),
        )
        assertNotNull(
            AuthValidator.validateSignUp(
                displayName = "a".repeat(81),
                email = "alex@cashero.org",
                password = "password123",
                confirmPassword = "password123",
            )
        )
    }

    @Test
    fun passwordResetValidation_requiresValidEmail() {
        assertNull(AuthValidator.validatePasswordReset("alex@cashero.org"))
        assertNotNull(AuthValidator.validatePasswordReset("not-an-email"))
    }

    @Test
    fun legalDocuments_arePresentAndNoEmDashes() {
        assertTrue(LegalDocuments.CURRENT_TERMS_VERSION.isNotBlank())
        assertTrue(LegalDocuments.PRIVACY_SECTIONS.size >= 5)
        assertTrue(LegalDocuments.TERMS_SECTIONS.size >= 5)
        assertTrue(LegalDocuments.PRIVACY_POLICY_TEXT.contains("Account Sign-In"))
        assertTrue(LegalDocuments.TERMS_OF_SERVICE_TEXT.contains("Acceptance of Terms"))
        assertFalse(LegalDocuments.PRIVACY_POLICY_TEXT.contains('\u2014'))
        assertFalse(LegalDocuments.TERMS_OF_SERVICE_TEXT.contains('\u2014'))
        assertEquals(
            LegalDocuments.PRIVACY_SECTIONS.size,
            LegalDocuments.PRIVACY_SECTIONS.map { it.id }.distinct().size,
        )
        assertEquals(
            LegalDocuments.TERMS_SECTIONS.size,
            LegalDocuments.TERMS_SECTIONS.map { it.id }.distinct().size,
        )
    }
}

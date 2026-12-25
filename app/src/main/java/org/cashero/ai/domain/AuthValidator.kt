package org.cashero.ai.domain

/**
 * Pure JVM input validator for email authentication flows.
 * Kept framework-free so it is fast, deterministic, and directly unit-testable.
 */
object AuthValidator {
    const val MAX_EMAIL_LENGTH = 254
    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_PASSWORD_LENGTH = 128
    const val MAX_NAME_LENGTH = 80

    private val EMAIL_REGEX = Regex(
        "^[A-Za-z0-9.!#\$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$"
    )

    fun normalizeEmail(email: String): String = email.trim()

    fun isValidEmail(email: String): Boolean {
        val trimmed = normalizeEmail(email)
        if (trimmed.isEmpty() || trimmed.length > MAX_EMAIL_LENGTH) return false
        if (trimmed.any { it.isWhitespace() }) return false
        if (trimmed.contains("..")) return false
        return EMAIL_REGEX.matches(trimmed)
    }

    fun validateSignIn(email: String, password: String): String? {
        if (!isValidEmail(email)) {
            return "Enter a valid email address."
        }
        if (password.isEmpty()) {
            return "Enter your password."
        }
        if (password.length > MAX_PASSWORD_LENGTH) {
            return "Password is too long."
        }
        return null
    }

    fun validateSignUp(
        displayName: String,
        email: String,
        password: String,
        confirmPassword: String,
    ): String? {
        val trimmedName = displayName.trim()
        if (trimmedName.length > MAX_NAME_LENGTH) {
            return "Name must be $MAX_NAME_LENGTH characters or fewer."
        }
        if (!isValidEmail(email)) {
            return "Enter a valid email address."
        }
        if (password.length < MIN_PASSWORD_LENGTH) {
            return "Use at least $MIN_PASSWORD_LENGTH characters for your password."
        }
        if (password.length > MAX_PASSWORD_LENGTH) {
            return "Password must be $MAX_PASSWORD_LENGTH characters or fewer."
        }
        if (password.any { it.isWhitespace() }) {
            return "Password cannot contain spaces."
        }
        if (password != confirmPassword) {
            return "Passwords do not match."
        }
        return null
    }

    fun validatePasswordReset(email: String): String? {
        return if (!isValidEmail(email)) {
            "Enter a valid email address to reset your password."
        } else {
            null
        }
    }

    fun validateChangePassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String,
    ): String? {
        if (currentPassword.isEmpty()) {
            return "Enter your current password."
        }
        if (currentPassword.length > MAX_PASSWORD_LENGTH) {
            return "Current password is too long."
        }
        if (newPassword.length < MIN_PASSWORD_LENGTH) {
            return "New password must be at least $MIN_PASSWORD_LENGTH characters."
        }
        if (newPassword.length > MAX_PASSWORD_LENGTH) {
            return "New password must be $MAX_PASSWORD_LENGTH characters or fewer."
        }
        if (newPassword.any { it.isWhitespace() }) {
            return "New password cannot contain spaces."
        }
        if (newPassword == currentPassword) {
            return "New password must be different from your current password."
        }
        if (newPassword != confirmPassword) {
            return "New passwords do not match."
        }
        return null
    }
}

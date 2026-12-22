package org.cashero.ai.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.cashero.ai.domain.UserSettings

private val Context.casheroDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cashero_preferences"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val TEXT_SCALE = floatPreferencesKey("text_scale")
        val CURRENCY = stringPreferencesKey("currency")
        val PROFILE = stringPreferencesKey("profile")
        val HAS_MONTHLY_BUDGET = booleanPreferencesKey("has_monthly_budget")
        val MONTHLY_BUDGET_MINOR = longPreferencesKey("monthly_budget_minor")
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val RECOVERY_PHRASE_HASH = stringPreferencesKey("recovery_phrase_hash")
        val TAX_RESERVE_RATE = doublePreferencesKey("tax_reserve_rate")
        val TAX_PAID_MINOR = longPreferencesKey("tax_paid_minor")
        val INCLUDE_EXPECTED_TAX = booleanPreferencesKey("include_expected_tax")
        val EMERGENCY_TARGET_MINOR = longPreferencesKey("emergency_target_minor")
    }

    val settings: Flow<UserSettings> = context.casheroDataStore.data.map { prefs ->
        val hasBudget = prefs[Keys.HAS_MONTHLY_BUDGET] ?: false
        UserSettings(
            theme = prefs[Keys.THEME] ?: "light",
            highContrast = prefs[Keys.HIGH_CONTRAST] ?: false,
            textScale = prefs[Keys.TEXT_SCALE] ?: 1.0f,
            currency = prefs[Keys.CURRENCY] ?: "USD",
            profile = prefs[Keys.PROFILE] ?: "personal",
            monthlyBudgetMinor = if (hasBudget) prefs[Keys.MONTHLY_BUDGET_MINOR] else null,
            onboardingComplete = prefs[Keys.ONBOARDING_COMPLETE] ?: false,
            demoMode = prefs[Keys.DEMO_MODE] ?: false,
            pinEnabled = prefs[Keys.PIN_ENABLED] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            pinSalt = prefs[Keys.PIN_SALT] ?: "",
            recoveryPhraseHash = prefs[Keys.RECOVERY_PHRASE_HASH] ?: "",
            taxReserveRate = prefs[Keys.TAX_RESERVE_RATE] ?: 0.0,
            taxPaidMinor = prefs[Keys.TAX_PAID_MINOR] ?: 0L,
            includeExpectedTaxIncome = prefs[Keys.INCLUDE_EXPECTED_TAX] ?: false,
            emergencyFundMonthlyTargetMinor = prefs[Keys.EMERGENCY_TARGET_MINOR] ?: 0L,
        )
    }

    suspend fun updateTheme(theme: String) {
        context.casheroDataStore.edit { it[Keys.THEME] = theme }
    }

    suspend fun updateHighContrast(enabled: Boolean) {
        context.casheroDataStore.edit { it[Keys.HIGH_CONTRAST] = enabled }
    }

    suspend fun updateTextScale(scale: Float) {
        context.casheroDataStore.edit { it[Keys.TEXT_SCALE] = scale }
    }

    suspend fun updateCurrency(currency: String) {
        context.casheroDataStore.edit { it[Keys.CURRENCY] = currency }
    }

    suspend fun updateProfile(profile: String) {
        context.casheroDataStore.edit { it[Keys.PROFILE] = profile }
    }

    suspend fun updateMonthlyBudget(minor: Long?) {
        context.casheroDataStore.edit {
            if (minor == null) {
                it[Keys.HAS_MONTHLY_BUDGET] = false
                it.remove(Keys.MONTHLY_BUDGET_MINOR)
            } else {
                it[Keys.HAS_MONTHLY_BUDGET] = true
                it[Keys.MONTHLY_BUDGET_MINOR] = minor
            }
        }
    }

    suspend fun completeOnboarding(profile: String, currency: String, budgetMinor: Long?) {
        context.casheroDataStore.edit {
            it[Keys.PROFILE] = profile
            it[Keys.CURRENCY] = currency
            if (budgetMinor == null) {
                it[Keys.HAS_MONTHLY_BUDGET] = false
                it.remove(Keys.MONTHLY_BUDGET_MINOR)
            } else {
                it[Keys.HAS_MONTHLY_BUDGET] = true
                it[Keys.MONTHLY_BUDGET_MINOR] = budgetMinor
            }
            it[Keys.ONBOARDING_COMPLETE] = true
        }
    }

    suspend fun setDemoMode(enabled: Boolean) {
        context.casheroDataStore.edit { it[Keys.DEMO_MODE] = enabled }
    }

    suspend fun savePin(hash: String, salt: String, recoveryHash: String) {
        context.casheroDataStore.edit {
            it[Keys.PIN_ENABLED] = true
            it[Keys.PIN_HASH] = hash
            it[Keys.PIN_SALT] = salt
            it[Keys.RECOVERY_PHRASE_HASH] = recoveryHash
        }
    }

    suspend fun disablePin() {
        context.casheroDataStore.edit {
            it[Keys.PIN_ENABLED] = false
            it[Keys.PIN_HASH] = ""
            it[Keys.PIN_SALT] = ""
            it[Keys.RECOVERY_PHRASE_HASH] = ""
        }
    }

    suspend fun updateTaxSettings(rate: Double, paidMinor: Long, includeExpected: Boolean) {
        context.casheroDataStore.edit {
            it[Keys.TAX_RESERVE_RATE] = rate.coerceIn(0.0, 100.0)
            it[Keys.TAX_PAID_MINOR] = paidMinor.coerceAtLeast(0L)
            it[Keys.INCLUDE_EXPECTED_TAX] = includeExpected
        }
    }

    suspend fun updateEmergencyTarget(targetMinor: Long) {
        context.casheroDataStore.edit {
            it[Keys.EMERGENCY_TARGET_MINOR] = targetMinor.coerceAtLeast(0L)
        }
    }

    suspend fun restoreFinancialSettings(
        currency: String,
        profile: String,
        monthlyBudgetMinor: Long?,
        taxReserveRate: Double,
        taxPaidMinor: Long,
        includeExpectedTaxIncome: Boolean,
        emergencyFundMonthlyTargetMinor: Long,
    ) {
        context.casheroDataStore.edit {
            it[Keys.CURRENCY] = currency
            it[Keys.PROFILE] = profile
            if (monthlyBudgetMinor == null) {
                it[Keys.HAS_MONTHLY_BUDGET] = false
                it.remove(Keys.MONTHLY_BUDGET_MINOR)
            } else {
                it[Keys.HAS_MONTHLY_BUDGET] = true
                it[Keys.MONTHLY_BUDGET_MINOR] = monthlyBudgetMinor
            }
            it[Keys.TAX_RESERVE_RATE] = taxReserveRate
            it[Keys.TAX_PAID_MINOR] = taxPaidMinor
            it[Keys.INCLUDE_EXPECTED_TAX] = includeExpectedTaxIncome
            it[Keys.EMERGENCY_TARGET_MINOR] = emergencyFundMonthlyTargetMinor
        }
    }
}

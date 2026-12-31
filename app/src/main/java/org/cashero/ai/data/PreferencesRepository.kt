package org.cashero.ai.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.cashero.ai.domain.UserSettings

private val Context.casheroDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cashero_preferences"
)

class PreferencesRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val TEXT_SCALE = floatPreferencesKey("text_scale")
        val CURRENCY = stringPreferencesKey("currency")
        val PROFILE = stringPreferencesKey("profile")
        val HAS_MONTHLY_BUDGET = booleanPreferencesKey("has_monthly_budget")
        val MONTHLY_BUDGET_MINOR = longPreferencesKey("monthly_budget_minor")
        val CATEGORY_BUDGETS_JSON = stringPreferencesKey("category_budgets_json")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val BUDGET_ALERT_THRESHOLD = intPreferencesKey("budget_alert_threshold_pct")
        val NOTIFY_BUDGET_LIMITS = booleanPreferencesKey("notify_budget_limits")
        val NOTIFY_UNUSUAL = booleanPreferencesKey("notify_unusual_spending")
        val NOTIFY_RECURRING = booleanPreferencesKey("notify_recurring_due")
        val NOTIFY_GOALS = booleanPreferencesKey("notify_goals_payouts")
        val NOTIFY_WEEKLY = booleanPreferencesKey("notify_weekly_checkin")
        val NOTIFY_DAILY = booleanPreferencesKey("notify_daily_reminder")
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val DEMO_MODE = booleanPreferencesKey("demo_mode")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val AUTO_LOCK_TIMEOUT = intPreferencesKey("auto_lock_timeout_seconds")
        val HIDE_BALANCES = booleanPreferencesKey("hide_balances")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val RECOVERY_PHRASE_HASH = stringPreferencesKey("recovery_phrase_hash")
        val TAX_RESERVE_RATE = doublePreferencesKey("tax_reserve_rate")
        val TAX_PAID_MINOR = longPreferencesKey("tax_paid_minor")
        val INCLUDE_EXPECTED_TAX = booleanPreferencesKey("include_expected_tax")
        val EMERGENCY_TARGET_MINOR = longPreferencesKey("emergency_target_minor")
        val BUSINESS_NAME = stringPreferencesKey("business_name")
        val BUSINESS_EMAIL = stringPreferencesKey("business_email")
        val BUSINESS_ADDRESS = stringPreferencesKey("business_address")
        val PAYMENT_DETAILS = stringPreferencesKey("payment_details")
        val DEBT_STRATEGY = stringPreferencesKey("debt_strategy")
        val DEBT_EXTRA_MINOR = longPreferencesKey("debt_extra_payment_minor")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback_enabled")
        val GUEST_MODE = booleanPreferencesKey("guest_mode_enabled")
        val AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
        val DISMISSED_UPDATE_TAG = stringPreferencesKey("dismissed_update_tag")
        val TERMS_ACCEPTED = booleanPreferencesKey("terms_accepted")
        val TERMS_ACCEPTED_AT = longPreferencesKey("terms_accepted_at_millis")
        val TERMS_ACCEPTED_VERSION = stringPreferencesKey("terms_accepted_version")
        val HOME_GUIDE_DISMISSED = booleanPreferencesKey("home_guide_dismissed")
        val AI_TONE = stringPreferencesKey("ai_tone")
        val AI_PERSONAL_NOTE = stringPreferencesKey("ai_personal_note")
        val AI_SHARE_INCOME = booleanPreferencesKey("ai_share_income")
        val AI_SHARE_DEBTS = booleanPreferencesKey("ai_share_debts")
        val AI_SHARE_INVOICES = booleanPreferencesKey("ai_share_invoices")
    }

    val guestMode: Flow<Boolean> = context.casheroDataStore.data.map { prefs ->
        prefs[Keys.GUEST_MODE] ?: false
    }

    suspend fun setGuestMode(enabled: Boolean) {
        context.casheroDataStore.edit { it[Keys.GUEST_MODE] = enabled }
    }

    suspend fun updatePinHash(newHash: String) {
        context.casheroDataStore.edit { it[Keys.PIN_HASH] = newHash }
    }

    val settings: Flow<UserSettings> = context.casheroDataStore.data.map { prefs ->
        val hasBudget = prefs[Keys.HAS_MONTHLY_BUDGET] ?: false
        val categoryBudgets: Map<String, Long> = prefs[Keys.CATEGORY_BUDGETS_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<Map<String, Long>>(raw) }.getOrNull() }
            ?: emptyMap()
        UserSettings(
            theme = prefs[Keys.THEME] ?: "light",
            highContrast = prefs[Keys.HIGH_CONTRAST] ?: false,
            textScale = prefs[Keys.TEXT_SCALE] ?: 1.0f,
            currency = prefs[Keys.CURRENCY] ?: "USD",
            profile = prefs[Keys.PROFILE] ?: "personal",
            monthlyBudgetMinor = if (hasBudget) prefs[Keys.MONTHLY_BUDGET_MINOR] else null,
            categoryBudgets = categoryBudgets,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            budgetAlertThresholdPct = (prefs[Keys.BUDGET_ALERT_THRESHOLD] ?: 80).coerceIn(50, 100),
            notifyBudgetLimits = prefs[Keys.NOTIFY_BUDGET_LIMITS] ?: true,
            notifyUnusualSpending = prefs[Keys.NOTIFY_UNUSUAL] ?: true,
            notifyRecurringDue = prefs[Keys.NOTIFY_RECURRING] ?: true,
            notifyGoalsAndPayouts = prefs[Keys.NOTIFY_GOALS] ?: true,
            notifyWeeklyCheckin = prefs[Keys.NOTIFY_WEEKLY] ?: true,
            notifyDailyReminder = prefs[Keys.NOTIFY_DAILY] ?: true,
            onboardingComplete = prefs[Keys.ONBOARDING_COMPLETE] ?: false,
            demoMode = prefs[Keys.DEMO_MODE] ?: false,
            pinEnabled = prefs[Keys.PIN_ENABLED] ?: false,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            autoLockTimeoutSeconds = prefs[Keys.AUTO_LOCK_TIMEOUT] ?: 60,
            hideBalances = prefs[Keys.HIDE_BALANCES] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            pinSalt = prefs[Keys.PIN_SALT] ?: "",
            taxReserveRate = prefs[Keys.TAX_RESERVE_RATE] ?: 0.0,
            taxPaidMinor = prefs[Keys.TAX_PAID_MINOR] ?: 0L,
            includeExpectedTaxIncome = prefs[Keys.INCLUDE_EXPECTED_TAX] ?: false,
            emergencyFundMonthlyTargetMinor = prefs[Keys.EMERGENCY_TARGET_MINOR] ?: 0L,
            businessName = prefs[Keys.BUSINESS_NAME] ?: "",
            businessEmail = prefs[Keys.BUSINESS_EMAIL] ?: "",
            businessAddress = prefs[Keys.BUSINESS_ADDRESS] ?: "",
            paymentDetails = prefs[Keys.PAYMENT_DETAILS] ?: "",
            debtStrategy = prefs[Keys.DEBT_STRATEGY] ?: "snowball",
            debtExtraPaymentMinor = prefs[Keys.DEBT_EXTRA_MINOR] ?: 0L,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            autoUpdateEnabled = prefs[Keys.AUTO_UPDATE_ENABLED] ?: true,
            dismissedUpdateTag = prefs[Keys.DISMISSED_UPDATE_TAG] ?: "",
            termsAccepted = prefs[Keys.TERMS_ACCEPTED] ?: false,
            termsAcceptedAtMillis = prefs[Keys.TERMS_ACCEPTED_AT] ?: 0L,
            termsAcceptedVersion = prefs[Keys.TERMS_ACCEPTED_VERSION] ?: "",
            homeGuideDismissed = prefs[Keys.HOME_GUIDE_DISMISSED] ?: false,
            aiTone = prefs[Keys.AI_TONE] ?: "friendly",
            aiPersonalNote = prefs[Keys.AI_PERSONAL_NOTE] ?: "",
            aiShareIncome = prefs[Keys.AI_SHARE_INCOME] ?: true,
            aiShareDebts = prefs[Keys.AI_SHARE_DEBTS] ?: true,
            aiShareInvoices = prefs[Keys.AI_SHARE_INVOICES] ?: true,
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

    suspend fun acceptTerms(version: String) {
        context.casheroDataStore.edit {
            it[Keys.TERMS_ACCEPTED] = true
            it[Keys.TERMS_ACCEPTED_AT] = System.currentTimeMillis()
            it[Keys.TERMS_ACCEPTED_VERSION] = version
        }
    }

    suspend fun savePin(hash: String, salt: String, biometricEnabled: Boolean? = null) {
        context.casheroDataStore.edit {
            it[Keys.PIN_ENABLED] = true
            it[Keys.PIN_HASH] = hash
            it[Keys.PIN_SALT] = salt
            if (biometricEnabled != null) {
                it[Keys.BIOMETRIC_ENABLED] = biometricEnabled
            }
            it.remove(Keys.RECOVERY_PHRASE_HASH)
        }
    }

    suspend fun disablePin() {
        context.casheroDataStore.edit {
            it[Keys.PIN_ENABLED] = false
            it[Keys.PIN_HASH] = ""
            it[Keys.PIN_SALT] = ""
            it.remove(Keys.RECOVERY_PHRASE_HASH)
        }
    }

    suspend fun updateBiometricEnabled(enabled: Boolean) {
        context.casheroDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun updateAutoLockTimeout(seconds: Int) {
        context.casheroDataStore.edit { it[Keys.AUTO_LOCK_TIMEOUT] = seconds }
    }

    suspend fun updateHideBalances(hidden: Boolean) {
        context.casheroDataStore.edit { it[Keys.HIDE_BALANCES] = hidden }
    }

    suspend fun updateBusinessDetails(
        name: String,
        email: String,
        address: String,
        paymentDetails: String,
    ) {
        context.casheroDataStore.edit {
            it[Keys.BUSINESS_NAME] = name.trim().take(120)
            it[Keys.BUSINESS_EMAIL] = email.trim().take(200)
            it[Keys.BUSINESS_ADDRESS] = address.trim().take(250)
            it[Keys.PAYMENT_DETAILS] = paymentDetails.trim().take(300)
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

    suspend fun updateDebtStrategy(strategy: String) {
        context.casheroDataStore.edit {
            it[Keys.DEBT_STRATEGY] = if (strategy == "avalanche") "avalanche" else "snowball"
        }
    }

    suspend fun updateDebtExtraPayment(extraMinor: Long) {
        context.casheroDataStore.edit {
            it[Keys.DEBT_EXTRA_MINOR] = extraMinor.coerceAtLeast(0L)
        }
    }

    suspend fun setHomeGuideDismissed(dismissed: Boolean) {
        context.casheroDataStore.edit {
            it[Keys.HOME_GUIDE_DISMISSED] = dismissed
        }
    }

    suspend fun updateAiPreferences(
        tone: String,
        personalNote: String,
        shareIncome: Boolean,
        shareDebts: Boolean,
        shareInvoices: Boolean,
    ) {
        val safeTone = org.cashero.ai.domain.AiTone.fromId(tone).id
        val safeNote = org.cashero.ai.domain.AiPersonalization.sanitizeAiNote(personalNote)
        context.casheroDataStore.edit {
            it[Keys.AI_TONE] = safeTone
            it[Keys.AI_PERSONAL_NOTE] = safeNote
            it[Keys.AI_SHARE_INCOME] = shareIncome
            it[Keys.AI_SHARE_DEBTS] = shareDebts
            it[Keys.AI_SHARE_INVOICES] = shareInvoices
        }
    }

    suspend fun updateHapticFeedback(enabled: Boolean) {
        context.casheroDataStore.edit {
            it[Keys.HAPTIC_FEEDBACK] = enabled
        }
    }

    suspend fun updateAutoUpdateEnabled(enabled: Boolean) {
        context.casheroDataStore.edit {
            it[Keys.AUTO_UPDATE_ENABLED] = enabled
        }
    }

    suspend fun setDismissedUpdateTag(tag: String) {
        context.casheroDataStore.edit {
            it[Keys.DISMISSED_UPDATE_TAG] = tag.trim()
        }
    }

    suspend fun updateCategoryBudget(category: String, minor: Long?) {
        context.casheroDataStore.edit { prefs ->
            val current = prefs[Keys.CATEGORY_BUDGETS_JSON]
                ?.let { raw -> runCatching { json.decodeFromString<Map<String, Long>>(raw) }.getOrNull() }
                ?.toMutableMap() ?: mutableMapOf()
            if (minor == null || minor <= 0L) {
                current.remove(category)
            } else {
                current[category] = minor
            }
            prefs[Keys.CATEGORY_BUDGETS_JSON] = json.encodeToString(current)
        }
    }

    suspend fun updateNotificationSettings(
        enabled: Boolean? = null,
        thresholdPct: Int? = null,
        budgetLimits: Boolean? = null,
        unusualSpending: Boolean? = null,
        recurringDue: Boolean? = null,
        goalsAndPayouts: Boolean? = null,
        weeklyCheckin: Boolean? = null,
        dailyReminder: Boolean? = null,
    ) {
        context.casheroDataStore.edit { prefs ->
            enabled?.let { prefs[Keys.NOTIFICATIONS_ENABLED] = it }
            thresholdPct?.let { prefs[Keys.BUDGET_ALERT_THRESHOLD] = it.coerceIn(50, 100) }
            budgetLimits?.let { prefs[Keys.NOTIFY_BUDGET_LIMITS] = it }
            unusualSpending?.let { prefs[Keys.NOTIFY_UNUSUAL] = it }
            recurringDue?.let { prefs[Keys.NOTIFY_RECURRING] = it }
            goalsAndPayouts?.let { prefs[Keys.NOTIFY_GOALS] = it }
            weeklyCheckin?.let { prefs[Keys.NOTIFY_WEEKLY] = it }
            dailyReminder?.let { prefs[Keys.NOTIFY_DAILY] = it }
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
        categoryBudgets: Map<String, Long> = emptyMap(),
        businessName: String = "",
        businessEmail: String = "",
        businessAddress: String = "",
        paymentDetails: String = "",
        budgetAlertThresholdPct: Int? = null,
        debtStrategy: String? = null,
        debtExtraPaymentMinor: Long? = null,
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
            it[Keys.CATEGORY_BUDGETS_JSON] = json.encodeToString(categoryBudgets)
            if (businessName.isNotBlank()) it[Keys.BUSINESS_NAME] = businessName
            if (businessEmail.isNotBlank()) it[Keys.BUSINESS_EMAIL] = businessEmail
            if (businessAddress.isNotBlank()) it[Keys.BUSINESS_ADDRESS] = businessAddress
            if (paymentDetails.isNotBlank()) it[Keys.PAYMENT_DETAILS] = paymentDetails
            budgetAlertThresholdPct?.let { pct ->
                it[Keys.BUDGET_ALERT_THRESHOLD] = pct.coerceIn(50, 100)
            }
            debtStrategy?.let { strat ->
                it[Keys.DEBT_STRATEGY] = if (strat.equals("avalanche", ignoreCase = true)) "avalanche" else "snowball"
            }
            debtExtraPaymentMinor?.let { extra ->
                it[Keys.DEBT_EXTRA_MINOR] = extra.coerceAtLeast(0L)
            }
        }
    }
}

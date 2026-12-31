package org.cashero.ai.domain

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable
import org.cashero.ai.ui.theme.CatEducation
import org.cashero.ai.ui.theme.CatEntertainment
import org.cashero.ai.ui.theme.CatFood
import org.cashero.ai.ui.theme.CatHealth
import org.cashero.ai.ui.theme.CatHousing
import org.cashero.ai.ui.theme.CatOther
import org.cashero.ai.ui.theme.CatShopping
import org.cashero.ai.ui.theme.CatSoftware
import org.cashero.ai.ui.theme.CatTransport

@Serializable
enum class SupportedCurrency(
    val code: String,
    val symbol: String,
    val displayName: String,
    val flag: String,
    val fractionDigits: Int = 2,
    val region: String,
) {
    USD("USD", "$", "US Dollar", "🇺🇸", 2, "United States"),
    EUR("EUR", "€", "Euro", "🇪🇺", 2, "Eurozone"),
    GBP("GBP", "£", "British Pound", "🇬🇧", 2, "United Kingdom"),
    INR("INR", "₹", "Indian Rupee", "🇮🇳", 2, "India"),
    JPY("JPY", "¥", "Japanese Yen", "🇯🇵", 0, "Japan"),
    CAD("CAD", "C$", "Canadian Dollar", "🇨🇦", 2, "Canada"),
    AUD("AUD", "A$", "Australian Dollar", "🇦🇺", 2, "Australia"),
    CHF("CHF", "CHF", "Swiss Franc", "🇨🇭", 2, "Switzerland"),
    CNY("CNY", "¥", "Chinese Yuan", "🇨🇳", 2, "China"),
    AED("AED", "د.إ", "UAE Dirham", "🇦🇪", 2, "United Arab Emirates"),
    NGN("NGN", "₦", "Nigerian Naira", "🇳🇬", 2, "Nigeria");

    companion object {
        fun fromCode(code: String?): SupportedCurrency =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: USD
    }
}

enum class ExpenseCategory(
    val label: String,
    val color: Color,
    val icon: ImageVector,
    val isDiscretionary: Boolean = false,
    val isEssential: Boolean = false,
) {
    FOOD("Food & Dining", CatFood, Icons.Rounded.Restaurant, isEssential = true),
    TRANSPORT("Transport", CatTransport, Icons.Rounded.DirectionsCar, isEssential = true),
    SOFTWARE("Software & Tools", CatSoftware, Icons.Rounded.Laptop, isDiscretionary = true),
    ENTERTAINMENT("Entertainment", CatEntertainment, Icons.Rounded.SportsEsports, isDiscretionary = true),
    HEALTH("Health", CatHealth, Icons.Rounded.LocalHospital, isEssential = true),
    HOUSING("Housing", CatHousing, Icons.Rounded.Home, isEssential = true),
    SHOPPING("Shopping", CatShopping, Icons.Rounded.ShoppingBag, isDiscretionary = true),
    EDUCATION("Education", CatEducation, Icons.Rounded.Book),
    OTHER("Other", CatOther, Icons.Rounded.Inventory2);

    companion object {
        val allLabels: List<String> = entries.map { it.label }
        fun fromLabel(label: String?): ExpenseCategory =
            entries.firstOrNull { it.label.equals(label?.trim(), ignoreCase = true) } ?: OTHER
    }
}

@Serializable
enum class WalletType(
    val label: String,
) {
    CASH("Cash"),
    BANK("Bank"),
    CARD("Card"),
    SAVINGS("Savings"),
    MOBILE_MONEY("Mobile Money");

    companion object {
        val allLabels: List<String> = entries.map { it.label }
        fun fromLabel(label: String?): WalletType =
            entries.firstOrNull { it.label.equals(label?.trim(), ignoreCase = true) } ?: CASH
    }
}

@Serializable
data class Expense(
    val id: String,
    val amountMinor: Long,
    val currency: String = "USD",
    val category: String,
    val date: String, // YYYY-MM-DD
    val note: String = "",
    val tags: List<String> = emptyList(),
    val recurringId: String? = null,
    val incomeStreamId: String? = null,
    val projectId: String? = null,
    val excludedFromSpending: Boolean = false,
    val wallet: String = "Cash",
    val splitParticipants: String = "",
    val splitOwedMinor: Long = 0L,
    val splitSettled: Boolean = false,
    val demo: Boolean = false,
)

@Serializable
data class Payout(
    val id: String,
    val year: Int,
    val month: Int, // 0..11 (matching JS Date.getMonth() / Cashero schema)
    val amountMinor: Long,
    val currency: String = "USD",
    val note: String = "",
    val demo: Boolean = false,
)

@Serializable
data class SavingsGoal(
    val id: String,
    val name: String,
    val targetMinor: Long,
    val savedMinor: Long = 0,
    val deadline: String = "",
    val incomeStreamId: String? = null,
)

@Serializable
enum class DebtStrategy(
    val id: String,
    val label: String,
    val summary: String,
) {
    SNOWBALL("snowball", "Snowball", "Smallest balance first for fast wins"),
    AVALANCHE("avalanche", "Avalanche", "Highest APR first to cut interest");

    companion object {
        fun fromId(id: String?): DebtStrategy =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SNOWBALL
    }
}

@Serializable
enum class DebtCategory(val label: String) {
    CREDIT_CARD("Credit Card"),
    PERSONAL_LOAN("Personal Loan"),
    STUDENT_LOAN("Student Loan"),
    AUTO_LOAN("Auto Loan"),
    MEDICAL("Medical"),
    OTHER("Other");

    companion object {
        val allLabels: List<String> = entries.map { it.label }
    }
}

@Serializable
data class DebtAccount(
    val id: String,
    val name: String,
    val category: String = "Credit Card",
    val originalBalanceMinor: Long,
    val balanceMinor: Long,
    val aprPercent: Double = 0.0,
    val minimumPaymentMinor: Long,
    val dueDayOfMonth: Int = 1,
    val note: String = "",
)

@Serializable
data class RecurringRule(
    val id: String,
    val name: String,
    val amountMinor: Long,
    val currency: String = "USD",
    val category: String,
    val frequency: String = "monthly", // monthly, weekly, yearly
    val dayOfMonth: Int = 1,
    val lastLoggedMonthKey: String? = null,
)

@Serializable
data class Client(
    val id: String,
    val name: String,
    val email: String = "",
    val defaultCurrency: String = "USD",
)

@Serializable
data class IncomeStream(
    val id: String,
    val name: String,
    val type: String = "Contract", // Contract, Retainer, Product, Salary, Other
)

@Serializable
data class Project(
    val id: String,
    val name: String,
    val clientId: String? = null,
    val archived: Boolean = false,
)

@Serializable
data class InvoiceLineItem(
    val description: String,
    val amountMinor: Long,
)

@Serializable
data class Invoice(
    val id: String,
    val clientId: String,
    val projectId: String? = null,
    val incomeStreamId: String? = null,
    val issuedDate: String,
    val dueDate: String,
    val currency: String = "USD",
    val baseExchangeRate: Double = 1.0,
    val status: String = "sent", // draft, sent, cancelled
    val lineItems: List<InvoiceLineItem> = emptyList(),
    val discountMinor: Long = 0,
    val taxRate: Double = 0.0,
    val payments: List<IncomeRecord> = emptyList(),
)

@Serializable
data class IncomeRecord(
    val id: String,
    val description: String = "",
    val amountMinor: Long,
    val currency: String,
    val date: String,
    val exchangeRate: Double = 1.0,
    val baseAmountMinor: Long,
    val baseCurrency: String,
    val projectId: String? = null,
    val incomeStreamId: String? = null,
    val invoiceId: String? = null,
    val clientId: String? = null,
)

@Serializable
data class FundTransaction(
    val id: String,
    val type: String, // "contribution" or "withdrawal"
    val amountMinor: Long,
    val date: String,
    val note: String = "",
)

@Serializable
data class PendingAssistantAction(
    val type: String, // expense, income, budget, goal, goal-contribution
    val amountMinor: Long = 0,
    val description: String = "",
    val category: String = "Other",
    val date: String = "",
    val goalName: String = "",
    val sourceQuestion: String = "",
    val periodLabel: String = "",
    val reason: String = "",
)

@Serializable
enum class CreditClassification(
    val label: String,
    val countsAsIncome: Boolean,
) {
    SALARY("Salary", true),
    FREELANCE_INCOME("Freelance income", true),
    REFUND("Refund", false),
    PERSONAL_TRANSFER("Personal transfer", false),
    FRIEND_REPAYMENT("Returned by friend", false),
    IGNORE("Exclude / ignore", false),
}

data class StatementExpenseDraft(
    val id: String,
    val expense: Expense,
    val isDuplicate: Boolean,
    val isUncertainCategory: Boolean,
    val included: Boolean,
    val pairReason: String = "",
)

data class StatementCreditDraft(
    val id: String,
    val date: String,
    val amountMinor: Long,
    val description: String,
    val wallet: String,
    val classification: CreditClassification,
    val sourceName: String = "",
    val isDuplicate: Boolean = false,
    val senderKey: String = "",
    val pairReason: String = "",
)

@Serializable
data class SavedSenderRule(
    val senderKey: String,
    val classification: CreditClassification,
    val sourceName: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

data class LastImportBatch(
    val expenseIds: List<String>,
    val incomeRecordIds: List<String>,
    val createdStreamIds: List<String>,
    val savedAtMs: Long = System.currentTimeMillis(),
) {
    val totalCount: Int get() = expenseIds.size + incomeRecordIds.size
}

data class PendingLockedPdfPrompt(
    val jobId: String,
    val fileName: String,
    val stagedPath: String,
    val totalBytes: Long,
    val errorMessage: String = "",
    val isUnlocking: Boolean = false,
)

@Serializable
data class ImportHistoryBatch(
    val batchId: String,
    val fileName: String,
    val sourceLabel: String,
    val expenseIds: List<String> = emptyList(),
    val incomeRecordIds: List<String> = emptyList(),
    val createdStreamIds: List<String> = emptyList(),
    val savedAtMs: Long = System.currentTimeMillis(),
) {
    val totalCount: Int get() = expenseIds.size + incomeRecordIds.size
}

enum class BudgetPaceStatus(val label: String) {
    UNDER("Under pace"),
    ON_TRACK("On pace"),
    FAST("Spending fast"),
    OVER("Over budget"),
    COMPLETED("Month ended"),
    UPCOMING("Upcoming month"),
}

data class BudgetPaceSummary(
    val budgetMinor: Long,
    val spentMinor: Long,
    val remainingMinor: Long,
    val percentUsed: Int,
    val daysElapsed: Int,
    val daysInMonth: Int,
    val daysRemaining: Int,
    val expectedSpentByNowMinor: Long,
    val dailyRemainingMinor: Long,
    val status: BudgetPaceStatus,
)

@Serializable
data class AssistantMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val pendingAction: PendingAssistantAction? = null,
    val actionApplied: Boolean = false,
    val actionDismissed: Boolean = false,
    val followUpSuggestions: List<String> = emptyList(),
)

@Serializable
data class AppNotification(
    val id: String,
    val type: String, // "suspicious", "recurring", "goal", "info"
    val message: String,
    val timestamp: Long = System.currentTimeMillis(),
    val read: Boolean = false,
)

@Serializable
data class DailyQuote(
    val quote: String,
    val author: String,
    val date: String,
)

@Serializable
data class BusinessProfile(
    val name: String = "",
    val email: String = "",
    val address: String = "",
    val paymentDetails: String = "",
)

@Serializable
data class CasheroBackup(
    val version: Int = 2,
    val moneySchemaVersion: Int = 1,
    val currency: String = "USD",
    val profile: String = "personal",
    val monthlyBudgetMinor: Long? = null,
    val expenses: List<Expense> = emptyList(),
    val payouts: List<Payout> = emptyList(),
    val goals: List<SavingsGoal> = emptyList(),
    val recurring: List<RecurringRule> = emptyList(),
    val clients: List<Client> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val incomeStreams: List<IncomeStream> = emptyList(),
    val incomeRecords: List<IncomeRecord> = emptyList(),
    val projects: List<Project> = emptyList(),
    val fundTransactions: List<FundTransaction> = emptyList(),
    val taxReserveRate: Double = 0.0,
    val taxPaidMinor: Long = 0L,
    val includeExpectedTaxIncome: Boolean = false,
    val emergencyFundMonthlyTargetMinor: Long = 0L,
    val categoryBudgets: Map<String, Long> = emptyMap(),
    val budgetAlertThresholdPct: Int = 80,
    val debtStrategy: String = "snowball",
    val debtExtraMonthlyMinor: Long = 0L,
    val businessProfile: BusinessProfile = BusinessProfile(),
    val debts: List<DebtAccount> = emptyList(),
)

data class UserSettings(
    val theme: String = "light", // light, dark
    val highContrast: Boolean = false,
    val textScale: Float = 1.0f,
    val currency: String = "USD",
    val profile: String = "personal", // personal, freelancer
    val monthlyBudgetMinor: Long? = null,
    val categoryBudgets: Map<String, Long> = emptyMap(),
    val notificationsEnabled: Boolean = true,
    val budgetAlertThresholdPct: Int = 80,
    val notifyBudgetLimits: Boolean = true,
    val notifyUnusualSpending: Boolean = true,
    val notifyRecurringDue: Boolean = true,
    val notifyGoalsAndPayouts: Boolean = true,
    val notifyWeeklyCheckin: Boolean = true,
    val notifyDailyReminder: Boolean = true,
    val onboardingComplete: Boolean = false,
    val demoMode: Boolean = false,
    val pinEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val autoLockTimeoutSeconds: Int = 60, // 0 = immediate, -1 = never
    val hideBalances: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val taxReserveRate: Double = 0.0,
    val taxPaidMinor: Long = 0L,
    val includeExpectedTaxIncome: Boolean = false,
    val emergencyFundMonthlyTargetMinor: Long = 0L,
    val businessName: String = "",
    val businessEmail: String = "",
    val businessAddress: String = "",
    val paymentDetails: String = "",
    val debtStrategy: String = "snowball",
    val debtExtraPaymentMinor: Long = 0L,
    val hapticFeedbackEnabled: Boolean = true,
    val autoUpdateEnabled: Boolean = true,
    val dismissedUpdateTag: String = "",
    val termsAccepted: Boolean = false,
    val termsAcceptedAtMillis: Long = 0L,
    val termsAcceptedVersion: String = "",
    val homeGuideDismissed: Boolean = false,
    val aiTone: String = "friendly",
    val aiPersonalNote: String = "",
    val aiShareIncome: Boolean = true,
    val aiShareDebts: Boolean = true,
    val aiShareInvoices: Boolean = true,
)

data class WorkspaceData(
    val expenses: List<Expense> = emptyList(),
    val payouts: List<Payout> = emptyList(),
    val goals: List<SavingsGoal> = emptyList(),
    val debts: List<DebtAccount> = emptyList(),
    val recurring: List<RecurringRule> = emptyList(),
    val clients: List<Client> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val incomeStreams: List<IncomeStream> = emptyList(),
    val incomeRecords: List<IncomeRecord> = emptyList(),
    val projects: List<Project> = emptyList(),
    val fundTransactions: List<FundTransaction> = emptyList(),
    val assistantMessages: List<AssistantMessage> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
)

data class HistoryFilters(
    val query: String = "",
    val category: String = "",
    val wallet: String = "",
    val tags: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val minAmount: String = "",
    val maxAmount: String = "",
)

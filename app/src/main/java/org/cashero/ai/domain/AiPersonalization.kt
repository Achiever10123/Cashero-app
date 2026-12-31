package org.cashero.ai.domain

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

@Serializable
enum class AiTone(
    val id: String,
    val label: String,
    val description: String,
    val promptInstruction: String,
) {
    FRIENDLY(
        id = "friendly",
        label = "Friendly",
        description = "Warm, upbeat, light humor",
        promptInstruction = "Be upbeat, warm, and lightly witty (gentle jokes about coffee or delivery runs are fine). Never harsh or sarcastic.",
    ),
    DIRECT(
        id = "direct",
        label = "Direct",
        description = "Short, crisp, numbers first",
        promptInstruction = "Be crisp, brief, and numbers-first. Skip banter and filler. Use short bullet points when helpful.",
    ),
    COACH(
        id = "coach",
        label = "Coach",
        description = "Encouraging, step-by-step advice",
        promptInstruction = "Act like a supportive money coach. Highlight small wins, explain trade-offs clearly, and suggest one concrete next step.",
    ),
    STRICT(
        id = "strict",
        label = "Strict",
        description = "Blunt accountability, no fluff",
        promptInstruction = "Give candid, firm accountability on overspending without being cruel. Call out leaks directly and suggest immediate cuts.",
    );

    companion object {
        fun fromId(id: String?): AiTone =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: FRIENDLY
    }
}

data class PersonalizedPromptSuggestion(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val kind: String, // "bill", "trend", "invoice", "debt", "budget", "goal"
)

data class PersonalizedGreeting(
    val headline: String,
    val subtitle: String,
)

object AiPersonalization {
    const val MAX_PERSONAL_NOTE_LENGTH = 280
    const val MAX_FOLLOW_UPS = 3
    private const val MAX_FOLLOW_UP_LEN = 60
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val NAME_CLEAN_REGEX = Regex("[^\\p{L}'-]")
    private val ALPHA_ONLY_REGEX = Regex("[^\\p{L}]")
    private val CONTROL_CHARS_REGEX = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]")
    private val NON_NUMBER_CHARS_REGEX = Regex("[^0-9.,]")

    fun extractFirstName(displayName: String, email: String = ""): String {
        val cleaned = displayName.trim()
        if (cleaned.isNotBlank() &&
            !cleaned.startsWith("Guest", ignoreCase = true)
        ) {
            val token = cleaned.split(WHITESPACE_REGEX).firstOrNull().orEmpty()
                .replace(NAME_CLEAN_REGEX, "")
            if (token.isNotBlank()) return token.take(24)
        }
        val localPart = email.substringBefore("@").trim()
        if (localPart.isNotBlank() && !localPart.equals("guest", ignoreCase = true)) {
            val guess = localPart.split('.', '_', '-', '+').firstOrNull().orEmpty()
                .replace(ALPHA_ONLY_REGEX, "")
            if (guess.length >= 2) {
                return guess.take(20).replaceFirstChar { it.uppercase() }
            }
        }
        return ""
    }

    fun sanitizeAiNote(raw: String): String {
        return raw
            .replace("\u2014", ", ")
            .replace(CONTROL_CHARS_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .take(MAX_PERSONAL_NOTE_LENGTH)
    }

    fun sanitizeFollowUps(raw: List<String>?): List<String> {
        if (raw.isNullOrEmpty()) return emptyList()
        return raw
            .map { item ->
                item.replace("\u2014", ", ")
                    .replace(WHITESPACE_REGEX, " ")
                    .trim()
                    .trim('"')
                    .take(MAX_FOLLOW_UP_LEN)
            }
            .filter { it.length in 4..MAX_FOLLOW_UP_LEN }
            .distinctBy { it.lowercase() }
            .take(MAX_FOLLOW_UPS)
    }

    fun daysUntilDue(rule: RecurringRule, today: LocalDate): Long? {
        if (rule.frequency.equals("weekly", ignoreCase = true)) {
            return null
        }
        val monthKey = MoneyUtils.formatMonthKey(today.year, today.monthValue - 1)
        if (rule.lastLoggedMonthKey == monthKey) {
            return null
        }
        val clampedDay = rule.dayOfMonth.coerceIn(1, today.lengthOfMonth())
        val dueDate = today.withDayOfMonth(clampedDay)
        return ChronoUnit.DAYS.between(today, dueDate)
    }

    fun buildUpcomingBills(
        recurring: List<RecurringRule>,
        today: LocalDate,
        horizonDays: Long = 14L,
    ): List<Pair<RecurringRule, Long>> {
        return recurring
            .mapNotNull { rule ->
                val days = daysUntilDue(rule, today) ?: return@mapNotNull null
                if (days in 0..horizonDays) rule to days else null
            }
            .sortedBy { it.second }
    }

    private fun defaultFoodBudgetAmountLabel(currencyCode: String): String {
        val sampleMinor = when (currencyCode.uppercase()) {
            "NGN" -> 150_000_00L
            "INR" -> 12_000_00L
            "JPY" -> 40_000L
            "EUR", "GBP" -> 300_00L
            "CAD", "AUD" -> 400_00L
            "AED" -> 1_200_00L
            "CNY" -> 1_800_00L
            else -> 300_00L
        }
        return MoneyUtils.formatShort(sampleMinor, currencyCode)
    }

    fun buildGreeting(
        firstName: String,
        workspace: WorkspaceData,
        settings: UserSettings,
        activeMonthKey: String,
        today: LocalDate = LocalDate.now(),
    ): PersonalizedGreeting {
        val namePart = if (firstName.isNotBlank()) "Hey $firstName" else "Welcome back"
        val curr = settings.currency
        val upcomingSoon = buildUpcomingBills(workspace.recurring, today, horizonDays = 4L)
        if (upcomingSoon.isNotEmpty()) {
            val (bill, days) = upcomingSoon.first()
            val whenText = when (days) {
                0L -> "today"
                1L -> "tomorrow"
                else -> "in $days days"
            }
            return PersonalizedGreeting(
                headline = "$namePart, ${bill.name} is due $whenText",
                subtitle = "${MoneyUtils.formatMinor(bill.amountMinor, bill.currency)} coming up. Ask if your budget covers it.",
            )
        }

        val spentMinor = FinanceEngine.monthExpenses(workspace, activeMonthKey).sumOf { it.amountMinor }
        val pace = settings.monthlyBudgetMinor?.takeIf { it > 0L }?.let { budget ->
            FinanceEngine.computeBudgetPace(budget, spentMinor, activeMonthKey, today)
        }
        if (pace != null && pace.status == BudgetPaceStatus.OVER) {
            return PersonalizedGreeting(
                headline = "$namePart, you are over budget this month",
                subtitle = "Ask where to trim first or set a stricter category limit.",
            )
        }
        if (pace != null && pace.status == BudgetPaceStatus.FAST) {
            return PersonalizedGreeting(
                headline = "$namePart, spending is running fast",
                subtitle = "${MoneyUtils.formatMinor(pace.dailyRemainingMinor.coerceAtLeast(0L), curr)} left per day to stay on plan.",
            )
        }

        if (today.dayOfMonth in 25..31 || today.dayOfMonth in 1..2) {
            return PersonalizedGreeting(
                headline = "$namePart, payday window check-in",
                subtitle = "Review last month, plan bills, or top up a savings goal.",
            )
        }
        if (today.dayOfWeek == DayOfWeek.SUNDAY || today.dayOfWeek == DayOfWeek.SATURDAY) {
            return PersonalizedGreeting(
                headline = "$namePart, quick weekend check-in",
                subtitle = "See how your last 7 days look before Monday starts.",
            )
        }

        val goal = workspace.goals.firstOrNull { it.targetMinor > 0L && it.savedMinor < it.targetMinor }
        if (goal != null) {
            val pct = ((goal.savedMinor.toDouble() / goal.targetMinor.toDouble()) * 100.0).roundToInt().coerceIn(0, 99)
            return PersonalizedGreeting(
                headline = "$namePart, ${goal.name} is at $pct%",
                subtitle = "Ask how to reach it faster or log a quick expense.",
            )
        }

        val tone = AiTone.fromId(settings.aiTone)
        return PersonalizedGreeting(
            headline = "$namePart, ready to check your money?",
            subtitle = "Using ${tone.label.lowercase()} style in $curr. Tap Customize to change it.",
        )
    }

    fun buildSmartPromptSuggestions(
        workspace: WorkspaceData,
        settings: UserSettings,
        activeMonthKey: String,
        today: LocalDate = LocalDate.now(),
    ): List<PersonalizedPromptSuggestion> {
        val curr = settings.currency
        val out = mutableListOf<PersonalizedPromptSuggestion>()

        // 1. Upcoming bill due within 7 days
        val upcoming = buildUpcomingBills(workspace.recurring, today, horizonDays = 7L).firstOrNull()
        if (upcoming != null) {
            val (bill, days) = upcoming
            val whenLabel = when (days) {
                0L -> "today"
                1L -> "tomorrow"
                else -> "in $days days"
            }
            out += PersonalizedPromptSuggestion(
                title = "${bill.name} is due $whenLabel",
                subtitle = "Check your buffer for ${MoneyUtils.formatMinor(bill.amountMinor, bill.currency)}",
                prompt = "My ${bill.name} bill of ${MoneyUtils.formatMinor(bill.amountMinor, bill.currency)} is due $whenLabel. Can my current budget cover it?",
                kind = "bill",
            )
        }

        // 2. Biggest month-over-month category jump
        val prevMonthKey = MoneyUtils.offsetMonthKey(activeMonthKey, -1)
        val currByCat = FinanceEngine.monthExpenses(workspace, activeMonthKey)
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
        val prevByCat = FinanceEngine.monthExpenses(workspace, prevMonthKey)
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
        val biggestJump = currByCat.entries
            .mapNotNull { (cat, curAmt) ->
                val prevAmt = prevByCat[cat] ?: 0L
                if (prevAmt <= 0L || curAmt <= prevAmt) return@mapNotNull null
                val pct = (((curAmt - prevAmt).toDouble() / prevAmt.toDouble()) * 100.0).roundToInt()
                if (pct >= 20) Triple(cat, pct, curAmt - prevAmt) else null
            }
            .maxByOrNull { it.third }
        if (biggestJump != null) {
            val (cat, pct, _) = biggestJump
            out += PersonalizedPromptSuggestion(
                title = "$cat is up $pct%",
                subtitle = "Compare against last month",
                prompt = "Why did $cat jump $pct% compared to last month, and how can I pull it back?",
                kind = "trend",
            )
        }

        // 3. Unpaid freelancer invoice
        if (settings.aiShareInvoices) {
            val clientMap = workspace.clients.associateBy { it.id }
            val unpaid = workspace.invoices
                .filter { it.status != "cancelled" && it.status != "draft" && it.status != "paid" }
                .map { inv -> inv to FinanceEngine.getInvoiceBalances(inv, today.toString()) }
                .filter { (_, bal) -> bal.outstandingMinor > 0L }
                .sortedBy { (inv, _) -> inv.dueDate }
                .firstOrNull()
            if (unpaid != null) {
                val (inv, bal) = unpaid
                val clientName = clientMap[inv.clientId]?.name ?: "client"
                val dueNote = if (bal.status == "overdue") "overdue" else "due ${inv.dueDate}"
                out += PersonalizedPromptSuggestion(
                    title = "Follow up on $clientName invoice",
                    subtitle = "${MoneyUtils.formatMinor(bal.outstandingMinor, inv.currency)} ($dueNote)",
                    prompt = "My invoice for $clientName (${MoneyUtils.formatMinor(bal.outstandingMinor, inv.currency)}, $dueNote) is unpaid. Draft a short reminder and note how it affects my cash flow.",
                    kind = "invoice",
                )
            }
        }

        // 4. Debt payoff prompt if user has active debts
        if (settings.aiShareDebts) {
            val activeDebt = workspace.debts.filter { it.balanceMinor > 0L }.maxByOrNull { it.aprPercent }
            if (activeDebt != null && out.size < 3) {
                out += PersonalizedPromptSuggestion(
                    title = "Plan ${activeDebt.name} payoff",
                    subtitle = "Balance ${MoneyUtils.formatMinor(activeDebt.balanceMinor, curr)}",
                    prompt = "How can I pay down ${activeDebt.name} (${MoneyUtils.formatMinor(activeDebt.balanceMinor, curr)}) faster using my current budget?",
                    kind = "debt",
                )
            }
        }

        // 5. Currency-aware food limit fallback when no specific alert fills the slot
        if (out.isEmpty()) {
            val foodLimitText = defaultFoodBudgetAmountLabel(curr)
            val plainFoodNum = foodLimitText.replace(NON_NUMBER_CHARS_REGEX, "").ifBlank { "300" }
            out += PersonalizedPromptSuggestion(
                title = "Set a food limit ($foodLimitText)",
                subtitle = "Preview a budget change before saving",
                prompt = "Set food budget to $plainFoodNum",
                kind = "budget",
            )
        }

        return out.take(2)
    }

    fun buildContextBlock(
        userMessage: String,
        history: List<AssistantMessage>,
        workspace: WorkspaceData,
        settings: UserSettings,
        activeMonthKey: String,
        userDisplayName: String = "",
        userEmail: String = "",
        today: LocalDate = LocalDate.now(),
    ): String {
        val curr = settings.currency
        val tone = AiTone.fromId(settings.aiTone)
        val firstName = extractFirstName(userDisplayName, userEmail)
        val cleanNote = sanitizeAiNote(settings.aiPersonalNote)

        val monthExps = FinanceEngine.monthExpenses(workspace, activeMonthKey)
        val totalSpentMinor = monthExps.sumOf { it.amountMinor }
        val categoryTotals = monthExps.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amountMinor } }
        val budgetRemainingMinor = settings.monthlyBudgetMinor?.let { it - totalSpentMinor }

        val prevMonthKey = MoneyUtils.offsetMonthKey(activeMonthKey, -1)
        val prevExps = FinanceEngine.monthExpenses(workspace, prevMonthKey)
        val prevSpentMinor = prevExps.sumOf { it.amountMinor }
        val prevByCat = prevExps.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amountMinor } }

        val topCats = categoryTotals.entries
            .sortedByDescending { it.value }
            .take(5)
            .joinToString(", ") { (cat, amt) ->
                val prevAmt = prevByCat[cat] ?: 0L
                val delta = if (prevAmt > 0L) {
                    val pct = (((amt - prevAmt).toDouble() / prevAmt.toDouble()) * 100.0).roundToInt()
                    val sign = if (pct > 0) "+" else ""
                    " ($sign$pct% vs last mo)"
                } else ""
                "$cat: ${MoneyUtils.formatMinor(amt, curr)}$delta"
            }
            .ifBlank { "none yet" }

        val catLimits = settings.categoryBudgets.entries
            .joinToString(", ") { (cat, limit) ->
                val spent = categoryTotals[cat] ?: 0L
                "$cat ${MoneyUtils.formatMinor(spent, curr)}/${MoneyUtils.formatMinor(limit, curr)}"
            }
            .ifBlank { "none set" }

        val goalsText = workspace.goals.take(5)
            .joinToString(", ") {
                val dl = if (it.deadline.isNotBlank()) " due ${it.deadline}" else ""
                "${it.name} (${MoneyUtils.formatMinor(it.savedMinor, curr)}/${MoneyUtils.formatMinor(it.targetMinor, curr)}$dl)"
            }
            .ifBlank { "none" }

        val upcomingBills = buildUpcomingBills(workspace.recurring, today, horizonDays = 14L)
        val upcomingBillsText = upcomingBills.take(6)
            .joinToString(", ") { (rule, days) ->
                val dueStr = when (days) {
                    0L -> "today"
                    1L -> "tomorrow"
                    else -> "in ${days}d"
                }
                "${rule.name} ${MoneyUtils.formatMinor(rule.amountMinor, rule.currency)} ($dueStr)"
            }
            .ifBlank { "none due in next 14 days" }
        val monthlyRecurringTotal = workspace.recurring
            .filter { it.frequency.equals("monthly", ignoreCase = true) }
            .sumOf { it.amountMinor }

        val preferredWallet = workspace.expenses
            .take(40)
            .groupingBy { it.wallet.ifBlank { "Cash" } }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

        val recentTx = workspace.expenses.take(10)
            .joinToString("\n") {
                "- ${it.date} | ${it.category} | ${MoneyUtils.formatMinor(it.amountMinor, curr)} | ${it.wallet} | ${it.note.ifBlank { "Expense" }}"
            }
            .ifBlank { "none" }

        val recentHistory = history.takeLast(6)
            .joinToString("\n") { (if (it.isUser) "User: " else "Assistant: ") + it.text }
            .ifBlank { "none" }

        val lines = mutableListOf<String>()
        lines += "Today: $today (${today.dayOfWeek.name.lowercase()}) | Active month: $activeMonthKey | Profile: ${settings.profile} | Currency: $curr"
        if (firstName.isNotBlank()) {
            lines += "User first name: $firstName"
        }
        lines += "Response tone (${tone.label}): ${tone.promptInstruction}"
        if (cleanNote.isNotBlank()) {
            lines += "User personal money notes (respect these priorities): $cleanNote"
        }

        val privacyHidden = mutableListOf<String>()
        lines += "Monthly spent: ${MoneyUtils.formatMinor(totalSpentMinor, curr)} | Last month ($prevMonthKey) spent: ${MoneyUtils.formatMinor(prevSpentMinor, curr)}"

        if (settings.aiShareIncome) {
            val incomeMinor = FinanceEngine.monthIncomeMinor(workspace, activeMonthKey)
            val prevIncomeMinor = FinanceEngine.monthIncomeMinor(workspace, prevMonthKey)
            lines += "Monthly payout/income: ${MoneyUtils.formatMinor(incomeMinor, curr)} | Last month income: ${MoneyUtils.formatMinor(prevIncomeMinor, curr)}"
            if (settings.taxReserveRate > 0.0) {
                val taxSummary = FinanceEngine.calculateTaxReserve(workspace, settings)
                lines += "Tax reserve rate: ${settings.taxReserveRate}% | Estimated tax owed: ${MoneyUtils.formatMinor(taxSummary.remainingMinor, curr)}"
            }
        } else {
            privacyHidden += "income/payouts/tax"
        }

        lines += "Monthly budget limit: ${settings.monthlyBudgetMinor?.let { MoneyUtils.formatMinor(it, curr) } ?: "not set"}"
        lines += "Budget remaining: ${budgetRemainingMinor?.let { MoneyUtils.formatMinor(it, curr) } ?: "n/a"}"
        if (monthlyRecurringTotal > 0L) {
            lines += "Total monthly recurring bills: ${MoneyUtils.formatMinor(monthlyRecurringTotal, curr)}"
        }
        lines += "Upcoming bills (14 days): $upcomingBillsText"
        lines += "Top categories: $topCats"
        lines += "Category limits: $catLimits"
        lines += "Savings goals: $goalsText"

        if (settings.aiShareDebts) {
            val activeDebts = workspace.debts.filter { it.balanceMinor > 0L }
            if (activeDebts.isNotEmpty()) {
                val debtList = activeDebts.take(5).joinToString(", ") {
                    "${it.name}: ${MoneyUtils.formatMinor(it.balanceMinor, curr)} (${it.aprPercent}% APR, min ${MoneyUtils.formatMinor(it.minimumPaymentMinor, curr)})"
                }
                lines += "Active debts (strategy=${settings.debtStrategy}): $debtList"
            }
        } else {
            privacyHidden += "debts"
        }

        if (settings.aiShareInvoices) {
            val clientMap = workspace.clients.associateBy { it.id }
            val unpaid = workspace.invoices
                .filter { it.status != "cancelled" && it.status != "draft" && it.status != "paid" }
                .map { inv -> inv to FinanceEngine.getInvoiceBalances(inv, today.toString()) }
                .filter { (_, bal) -> bal.outstandingMinor > 0L }
            if (unpaid.isNotEmpty()) {
                val invSummary = unpaid.take(5).joinToString(", ") { (inv, bal) ->
                    val name = clientMap[inv.clientId]?.name ?: "Client"
                    val state = if (bal.status == "overdue") "overdue" else "due ${inv.dueDate}"
                    "$name ${MoneyUtils.formatMinor(bal.outstandingMinor, inv.currency)} ($state)"
                }
                lines += "Unpaid invoices: $invSummary"
            }
        } else {
            privacyHidden += "invoices"
        }

        if (preferredWallet != null) {
            lines += "Most used wallet: $preferredWallet"
        }
        if (privacyHidden.isNotEmpty()) {
            lines += "Privacy setting: The user chose NOT to share ${privacyHidden.joinToString(", ")}. Do not guess or assume those numbers."
        }

        lines += ""
        lines += "Recent expenses:"
        lines += recentTx
        lines += ""
        lines += "Recent conversation:"
        lines += recentHistory
        lines += ""
        lines += "User message: $userMessage"
        return lines.joinToString("\n")
    }
}

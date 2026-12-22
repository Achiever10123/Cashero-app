package org.cashero.ai.domain

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

data class QuickAddParsed(
    val amountMinor: Long?,
    val category: String,
    val note: String,
    val date: String,
    val tags: List<String>,
)

data class ContextualRecommendation(
    val title: String,
    val detail: String,
)

data class DuplicateGroup(
    val key: String,
    val expenses: List<Expense>,
)

object IntelligenceEngine {

    private val MONEY = "(\\d{1,9}(?:\\.\\d{1,2})?)"

    fun inferCategory(description: String): String {
        val normalized = description.lowercase()
        ExpenseCategory.entries.firstOrNull { normalized.contains(it.label.lowercase()) }?.let {
            return it.label
        }
        return when {
            Regex("\\b(lunch|dinner|breakfast|food|coffee|grocer|restaurant|meal|snack|pizza|burger)\\b").containsMatchIn(normalized) ->
                ExpenseCategory.FOOD.label
            Regex("\\b(bus|taxi|uber|lyft|bolt|fuel|gas|transport|train|flight|parking|metro)\\b").containsMatchIn(normalized) ->
                ExpenseCategory.TRANSPORT.label
            Regex("\\b(rent|housing|electricity|power|water bill|internet|mortgage|utility)\\b").containsMatchIn(normalized) ->
                ExpenseCategory.HOUSING.label
            Regex("\\b(software|saas|figma|adobe|github|cloud|hosting|domain|notion|chatgpt|subscription)\\b").containsMatchIn(normalized) ->
                ExpenseCategory.SOFTWARE.label
            Regex("\\b(movie|netflix|spotify|game|concert|cinema|entertainment|stream)\\b").containsMatchIn(normalized) ->
                ExpenseCategory.ENTERTAINMENT.label
            Regex("\\b(doctor|pharmacy|medicine|clinic|gym|health|hospital|dentist)\\b").containsMatchIn(normalized) ->
                ExpenseCategory.HEALTH.label
            Regex("\\b(book|course|udemy|tuition|education|school|workshop|training)\\b").containsMatchIn(normalized) ->
                ExpenseCategory.EDUCATION.label
            Regex("\\b(shirt|shoes|mall|amazon|shopping|clothes|bag|electronics|phone)\\b").containsMatchIn(normalized) ->
                ExpenseCategory.SHOPPING.label
            else -> ExpenseCategory.OTHER.label
        }
    }

    /**
     * Parses Quick Add natural language entries such as:
     * "spent $45 on lunch with client yesterday #work"
     */
    fun parseQuickAddNlp(input: String, currency: String, today: LocalDate = LocalDate.now()): QuickAddParsed {
        val raw = input.trim()
        val tagMatches = Regex("#([\\w-]+)").findAll(raw).map { it.groupValues[1] }.toList()
        val withoutTags = raw.replace(Regex("#[\\w-]+"), " ").trim()

        val amountRegex = Regex("(?:[$€£₹¥₦]|USD|EUR|GBP|NGN)?\\s*(\\d{1,3}(?:,\\d{3})*(?:\\.\\d{1,2})?|\\d+(?:\\.\\d{1,2})?)")
        val amountMatch = amountRegex.find(withoutTags)
        val amountMinor = amountMatch?.groupValues?.get(1)?.let { MoneyUtils.toMinorUnits(it, currency) }

        val date = when {
            Regex("\\byesterday\\b", RegexOption.IGNORE_CASE).containsMatchIn(withoutTags) ->
                today.minusDays(1).toString()
            else -> today.toString()
        }

        val cleanedNote = withoutTags
            .replace(amountMatch?.value ?: "", "")
            .replace(Regex("\\b(spent|paid|bought|for|on|at|yesterday|today|dollars?|euros?|pounds?|naira)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { "Quick expense" }
            .replaceFirstChar { it.uppercase() }

        return QuickAddParsed(
            amountMinor = amountMinor,
            category = inferCategory(cleanedNote),
            note = cleanedNote,
            date = date,
            tags = tagMatches.distinct().take(20),
        )
    }

    /**
     * Exact Cashero Intelligence action parser from modules/intelligence-actions.mjs
     */
    fun parseAssistantAction(
        input: String,
        currency: String,
        today: LocalDate = LocalDate.now()
    ): PendingAssistantAction? {
        val text = input.trim()

        val expenseRegex = Regex(
            "^(?:add|record|log)\\s+(?:an?\\s+)?expense\\s+(?:of\\s+)?(?:[$€£₹¥₦])?$MONEY\\s+(?:for|at|on)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        expenseRegex.find(text)?.let { match ->
            val amountMinor = MoneyUtils.toMinorUnits(match.groupValues[1], currency) ?: return null
            var desc = match.groupValues[2].trim()
            val date = if (Regex("\\byesterday\\b", RegexOption.IGNORE_CASE).containsMatchIn(desc)) {
                desc = desc.replace(Regex("\\s+yesterday\\b", RegexOption.IGNORE_CASE), "").trim()
                today.minusDays(1).toString()
            } else {
                desc = desc.replace(Regex("\\s+today\\b", RegexOption.IGNORE_CASE), "").trim()
                today.toString()
            }
            if (desc.isEmpty()) return null
            return PendingAssistantAction(
                type = "expense",
                amountMinor = amountMinor,
                description = desc,
                category = inferCategory(desc),
                date = date
            )
        }

        val budgetRegex = Regex(
            "^(?:set|change)\\s+(?:my\\s+)?(?:monthly\\s+)?budget\\s+(?:to\\s+)?(?:[$€£₹¥₦])?$MONEY$",
            RegexOption.IGNORE_CASE
        )
        budgetRegex.find(text)?.let { match ->
            val amountMinor = MoneyUtils.toMinorUnits(match.groupValues[1], currency) ?: return null
            return PendingAssistantAction(type = "budget", amountMinor = amountMinor)
        }

        val catBudgetRegex = Regex(
            "^(?:set|change|limit)\\s+(?:my\\s+)?([a-zA-Z &]+?)\\s+(?:budget|limit)\\s+(?:to\\s+)?(?:[$€£₹¥₦])?$MONEY$",
            RegexOption.IGNORE_CASE
        )
        catBudgetRegex.find(text)?.let { match ->
            val rawCat = match.groupValues[1].trim()
            val matchedCat = ExpenseCategory.entries.firstOrNull {
                it.label.contains(rawCat, ignoreCase = true) || rawCat.contains(it.label.substringBefore(" &"), ignoreCase = true)
            }
            if (matchedCat != null) {
                val amountMinor = MoneyUtils.toMinorUnits(match.groupValues[2], currency) ?: return null
                return PendingAssistantAction(
                    type = "category-budget",
                    amountMinor = amountMinor,
                    category = matchedCat.label,
                )
            }
        }

        val goalRegex = Regex(
            "^(?:create|add|set up)\\s+(?:a\\s+)?(?:savings\\s+)?goal\\s+(?:to save for\\s+|for\\s+)?(.+?)\\s+(?:with\\s+)?(?:target|of)\\s+(?:[$€£₹¥₦])?$MONEY$",
            RegexOption.IGNORE_CASE
        )
        goalRegex.find(text)?.let { match ->
            val targetMinor = MoneyUtils.toMinorUnits(match.groupValues[2], currency) ?: return null
            return PendingAssistantAction(
                type = "goal",
                amountMinor = targetMinor,
                goalName = match.groupValues[1].trim()
            )
        }

        val contribRegex = Regex(
            "^(?:add|contribute)\\s+(?:[$€£₹¥₦])?$MONEY\\s+to\\s+(?:the\\s+)?goal\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        contribRegex.find(text)?.let { match ->
            val amountMinor = MoneyUtils.toMinorUnits(match.groupValues[1], currency) ?: return null
            return PendingAssistantAction(
                type = "goal-contribution",
                amountMinor = amountMinor,
                goalName = match.groupValues[2].trim()
            )
        }

        val incomeRegex = Regex(
            "^(?:add|record|log)\\s+income\\s+(?:of\\s+)?(?:[$€£₹¥₦])?$MONEY\\s+(?:from|for)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        incomeRegex.find(text)?.let { match ->
            val amountMinor = MoneyUtils.toMinorUnits(match.groupValues[1], currency) ?: return null
            return PendingAssistantAction(
                type = "income",
                amountMinor = amountMinor,
                description = match.groupValues[2].trim(),
                date = today.toString()
            )
        }

        return null
    }

    fun describeAction(action: PendingAssistantAction, currency: String): String {
        val amt = MoneyUtils.formatMinor(action.amountMinor, currency)
        return when (action.type) {
            "expense" -> "Add $amt for “${action.description}” to ${action.category} on ${action.date}?"
            "income" -> "Record $amt income from “${action.description}” on ${action.date}?"
            "budget" -> "Set your monthly spending budget to $amt?"
            "category-budget" -> "Set your monthly ${action.category} limit to $amt?"
            "goal" -> "Create the savings goal “${action.goalName}” with a target of $amt?"
            "goal-contribution" -> "Add $amt to the “${action.goalName}” goal?"
            else -> "Apply this change?"
        }
    }

    fun buildLocalAnswer(
        question: String,
        workspace: WorkspaceData,
        settings: UserSettings,
        now: LocalDate = LocalDate.now()
    ): String {
        val q = question.lowercase()
        val currency = settings.currency
        val start30 = now.minusDays(29).toString()
        val todayStr = now.toString()
        val recent = workspace.expenses.filter {
            !it.excludedFromSpending && it.date >= start30 && it.date <= todayStr
        }
        val byCat = recent.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amountMinor } }
        val topCat = byCat.maxByOrNull { it.value }

        // Handle greetings warmly with live financial snapshot + actionable prompts
        if (Regex("^(hi|hello|hey|yo|good\\s*(morning|afternoon|evening)|sup|howdy)[!.,\\s]*$", RegexOption.IGNORE_CASE).matches(question.trim())) {
            val monthKey = MoneyUtils.currentMonthKey()
            val monthSpent = FinanceEngine.monthExpenses(workspace, monthKey).sumOf { it.amountMinor }
            val monthIncome = FinanceEngine.monthIncomeMinor(workspace, monthKey)
            val budget = settings.monthlyBudgetMinor
            val snapshot = when {
                budget != null && budget > 0L -> {
                    val left = budget - monthSpent
                    if (left >= 0L) "You have ${MoneyUtils.formatMinor(left, currency)} left in your monthly budget."
                    else "You are ${MoneyUtils.formatMinor(-left, currency)} over your monthly budget."
                }
                monthIncome > 0L -> "This month you've spent ${MoneyUtils.formatMinor(monthSpent, currency)} out of ${MoneyUtils.formatMinor(monthIncome, currency)} income."
                else -> "You've spent ${MoneyUtils.formatMinor(monthSpent, currency)} so far this month."
            }
            return "Hey there! I'm Cashero Intelligence. $snapshot\n\nTry asking or commanding:\n• \"Add expense 18 for coffee today\"\n• \"Set food budget to 300\"\n• \"How is my budget looking?\"\n• \"What's my financial health score?\""
        }

        if (Regex("\\b(budget|limit|remaining|left)\\b").containsMatchIn(q)) {
            val monthKey = MoneyUtils.currentMonthKey()
            val currExps = FinanceEngine.monthExpenses(workspace, monthKey)
            val totalSpent = currExps.sumOf { it.amountMinor }
            val lines = mutableListOf<String>()
            val monthly = settings.monthlyBudgetMinor
            if (monthly != null && monthly > 0L) {
                val pct = ((totalSpent.toDouble() / monthly.toDouble()) * 100.0).roundToInt()
                val diff = monthly - totalSpent
                val status = if (diff >= 0L) "${MoneyUtils.formatMinor(diff, currency)} remaining" else "${MoneyUtils.formatMinor(-diff, currency)} over limit"
                lines += "Monthly budget: ${MoneyUtils.formatMinor(totalSpent, currency)} / ${MoneyUtils.formatMinor(monthly, currency)} ($pct% — $status)."
            } else {
                lines += "No overall monthly budget set yet. Say \"Set monthly budget to 1500\" to create one."
            }
            settings.categoryBudgets.forEach { (cat, limit) ->
                if (limit > 0L) {
                    val spentCat = currExps.filter { it.category == cat }.sumOf { it.amountMinor }
                    val pct = ((spentCat.toDouble() / limit.toDouble()) * 100.0).roundToInt()
                    lines += "• $cat: ${MoneyUtils.formatMinor(spentCat, currency)} / ${MoneyUtils.formatMinor(limit, currency)} ($pct%)"
                }
            }
            return lines.joinToString("\n")
        }

        if (q.contains("category") && Regex("(most|highest|top|largest|where)").containsMatchIn(q)) {
            return if (topCat != null) {
                "${topCat.key} is your highest-spending category in the last 30 days at ${MoneyUtils.formatMinor(topCat.value, currency)}."
            } else {
                "There is not enough spending in the last 30 days to identify a leading category."
            }
        }

        val priceMatch = Regex("(?:for|at)\\s+(?:[$€£₹¥₦]\\s*)?(\\d{1,3}(?:,\\d{3})+\\.?\\d*|\\d+(?:\\.\\d{1,2})?)", RegexOption.IGNORE_CASE).find(question)
        if (Regex("\\b(afford|buy|purchase)\\b").containsMatchIn(q)) {
            val monthKey = MoneyUtils.currentMonthKey()
            val spent = FinanceEngine.monthExpenses(workspace, monthKey).sumOf { it.amountMinor }
            val income = FinanceEngine.monthIncomeMinor(workspace, monthKey)
            val margin = income - spent
            return if (priceMatch != null) {
                val priceMinor = MoneyUtils.toMinorUnits(priceMatch.groupValues[1], currency) ?: 0L
                val after = margin - priceMinor
                if (income <= 0L) {
                    "I need this month's income recorded before checking if ${MoneyUtils.formatMinor(priceMinor, currency)} fits your budget."
                } else if (after >= 0L) {
                    "After ${MoneyUtils.formatMinor(priceMinor, currency)}, you would still have ${MoneyUtils.formatMinor(after, currency)} left from this month's recorded income (${MoneyUtils.formatMinor(margin, currency)} remaining before purchase). Remember to protect taxes and savings goals."
                } else {
                    "Spending ${MoneyUtils.formatMinor(priceMinor, currency)} would exceed this month's remaining cash flow by ${MoneyUtils.formatMinor(-after, currency)}. Consider deferring it or drawing intentionally from savings."
                }
            } else {
                "Your recorded income minus spending this month leaves ${MoneyUtils.formatMinor(margin, currency)} before bills, taxes, and savings goals. Add a price to check a specific purchase."
            }
        }

        if (Regex("\\b(spent|spend|spending|food|transport|housing|health|software|shopping|entertainment|education)\\b").containsMatchIn(q)) {
            val matchedCat = ExpenseCategory.entries.firstOrNull { cat ->
                cat.label.lowercase().split(Regex("[^a-z0-9]+")).any { it.length > 2 && q.contains(it) }
            }
            return if (matchedCat != null) {
                val total = byCat[matchedCat.label] ?: 0L
                "${matchedCat.label} totals ${MoneyUtils.formatMinor(total, currency)} over the last 30 days."
            } else {
                val total = recent.sumOf { it.amountMinor }
                "Your recorded spending totals ${MoneyUtils.formatMinor(total, currency)} over the last 30 days across ${recent.size} transactions."
            }
        }

        if (Regex("\\b(health|score|doing|summary)\\b").containsMatchIn(q)) {
            val monthKey = MoneyUtils.currentMonthKey()
            val exps = FinanceEngine.monthExpenses(workspace, monthKey)
            val income = FinanceEngine.monthIncomeMinor(workspace, monthKey)
            val score = FinanceEngine.computeFinancialHealth(exps, income)
            return "Your financial health score this month is $score/100 (${FinanceEngine.healthLabel(score)}). Spent: ${MoneyUtils.formatMinor(exps.sumOf { it.amountMinor }, currency)} vs Income: ${MoneyUtils.formatMinor(income, currency)}."
        }

        val total30 = recent.sumOf { it.amountMinor }
        return if (topCat != null) {
            "Based on your local records over the last 30 days, you spent ${MoneyUtils.formatMinor(total30, currency)} across ${recent.size} entries, led by ${topCat.key} (${MoneyUtils.formatMinor(topCat.value, currency)}). Try asking about a category, affordability, or say \"Add expense 25 for lunch today\"."
        } else {
            "No expenses found in the last 30 days. Try saying \"Add expense 45 for groceries today\" or \"Set monthly budget to 1500\"."
        }
    }

    fun buildContextualRecommendations(
        workspace: WorkspaceData,
        settings: UserSettings,
    ): List<ContextualRecommendation> {
        val currentKey = MoneyUtils.currentMonthKey()
        val prevKey = MoneyUtils.offsetMonthKey(currentKey, -1)
        val currExps = FinanceEngine.monthExpenses(workspace, currentKey)
        val prevExps = FinanceEngine.monthExpenses(workspace, prevKey)
        val recs = mutableListOf<ContextualRecommendation>()

        val categories = workspace.expenses.map { it.category }.distinct()
        categories.forEach { cat ->
            val before = prevExps.filter { it.category == cat }.sumOf { it.amountMinor }
            val nowSpent = currExps.filter { it.category == cat }.sumOf { it.amountMinor }
            if (before > 0L && nowSpent > before * 1.2) {
                val pct = (((nowSpent - before).toDouble() / before.toDouble()) * 100.0).roundToInt()
                recs += ContextualRecommendation(
                    title = "$cat spending is up $pct%",
                    detail = "${MoneyUtils.formatMinor(before, settings.currency)} → ${MoneyUtils.formatMinor(nowSpent, settings.currency)}. Review recent purchases."
                )
            }
        }

        val budget = settings.monthlyBudgetMinor
        val threshold = settings.budgetAlertThresholdPct / 100.0
        if (budget != null && budget > 0L) {
            val spent = currExps.sumOf { it.amountMinor }
            if (spent >= budget * threshold) {
                val pct = ((spent.toDouble() / budget.toDouble()) * 100.0).roundToInt()
                recs += ContextualRecommendation(
                    title = if (spent >= budget) "Monthly budget exceeded" else "Approaching monthly spending budget",
                    detail = "$pct% of your ${settings.currency} budget (${MoneyUtils.formatMinor(budget, settings.currency)}) is used."
                )
            }
        }

        settings.categoryBudgets.forEach { (cat, limit) ->
            if (limit > 0L) {
                val spentCat = currExps.filter { it.category == cat }.sumOf { it.amountMinor }
                if (spentCat >= limit * threshold) {
                    val pct = ((spentCat.toDouble() / limit.toDouble()) * 100.0).roundToInt()
                    recs += ContextualRecommendation(
                        title = if (spentCat >= limit) "$cat limit exceeded" else "$cat nearing limit",
                        detail = "$pct% used (${MoneyUtils.formatMinor(spentCat, settings.currency)} of ${MoneyUtils.formatMinor(limit, settings.currency)})."
                    )
                }
            }
        }

        return recs.take(4)
    }

    fun buildLocalAnalysis(workspace: WorkspaceData, settings: UserSettings, monthKey: String): String {
        val currency = settings.currency
        val exps = FinanceEngine.monthExpenses(workspace, monthKey)
        val income = FinanceEngine.monthIncomeMinor(workspace, monthKey)
        val spent = exps.sumOf { it.amountMinor }
        val health = FinanceEngine.computeFinancialHealth(exps, income)
        val patterns = FinanceEngine.getSpendingPatterns(workspace, monthKey, currency)
        val byCat = exps.groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
            .entries.sortedByDescending { it.value }

        val sb = StringBuilder()
        sb.appendLine("Health Score: $health/100 (${FinanceEngine.healthLabel(health)})")
        sb.appendLine("Spent: ${MoneyUtils.formatMinor(spent, currency)} · Income: ${MoneyUtils.formatMinor(income, currency)}")
        if (income > 0L) {
            val savings = income - spent
            val rate = ((savings.toDouble() / income.toDouble()) * 100.0).roundToInt()
            sb.appendLine("Net Cash Flow: ${MoneyUtils.formatMinor(savings, currency)} ($rate% savings rate)")
        }
        if (byCat.isNotEmpty()) {
            val top = byCat.first()
            val share = if (spent > 0L) ((top.value.toDouble() / spent.toDouble()) * 100.0).roundToInt() else 0
            sb.appendLine("Top Category: ${top.key} at ${MoneyUtils.formatMinor(top.value, currency)} ($share% of spending)")
        }
        if (patterns.categoryChanges.isNotEmpty()) {
            val rise = patterns.categoryChanges.first()
            sb.appendLine("Alert: ${rise.category.label} is up ${rise.increasePercent}% vs the same point last month.")
        }
        if (patterns.advice.isNotBlank()) {
            sb.appendLine("Plan: ${patterns.advice}")
        }
        return sb.toString().trim()
    }

    fun buildWeeklyCheckin(workspace: WorkspaceData, settings: UserSettings, monthKey: String): String {
        val today = LocalDate.now()
        val weekAgo = today.minusDays(6).toString()
        val weekSpent = workspace.expenses
            .filter { !it.excludedFromSpending && it.date >= weekAgo && it.date <= today.toString() }
            .sumOf { it.amountMinor }
        val monthSpent = FinanceEngine.monthExpenses(workspace, monthKey).sumOf { it.amountMinor }
        val income = FinanceEngine.monthIncomeMinor(workspace, monthKey)
        val remaining = income - monthSpent
        return buildString {
            append("Last 7 days: ${MoneyUtils.formatMinor(weekSpent, settings.currency)} spent. ")
            if (income > 0L) {
                if (remaining >= 0L) {
                    append("You still have ${MoneyUtils.formatMinor(remaining, settings.currency)} remaining against this month's income.")
                } else {
                    append("You are ${MoneyUtils.formatMinor(-remaining, settings.currency)} over this month's recorded income.")
                }
            } else {
                append("Total for ${MoneyUtils.monthLabel(monthKey)}: ${MoneyUtils.formatMinor(monthSpent, settings.currency)}.")
            }
        }
    }

    /**
     * Combines structured filters + natural-language search ("food last month", "coffee over $5")
     */
    fun searchAndFilterExpenses(
        expenses: List<Expense>,
        filters: HistoryFilters,
        currency: String,
        today: LocalDate = LocalDate.now()
    ): List<Expense> {
        val minMinor = MoneyUtils.toMinorUnits(filters.minAmount, currency)
        val maxMinor = MoneyUtils.toMinorUnits(filters.maxAmount, currency)
        val filterTags = filters.tags.split(Regex("[,;|]"))
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

        var nlpQuery = filters.query.trim().lowercase()
        var nlpStart: String? = null
        var nlpEnd: String? = null
        var nlpMin: Long? = null
        var nlpMax: Long? = null

        if (nlpQuery.contains("last month")) {
            val prev = YearMonth.from(today).minusMonths(1)
            nlpStart = prev.atDay(1).toString()
            nlpEnd = prev.atEndOfMonth().toString()
            nlpQuery = nlpQuery.replace("last month", "").trim()
        } else if (nlpQuery.contains("this month")) {
            val curr = YearMonth.from(today)
            nlpStart = curr.atDay(1).toString()
            nlpEnd = curr.atEndOfMonth().toString()
            nlpQuery = nlpQuery.replace("this month", "").trim()
        } else if (nlpQuery.contains("today")) {
            nlpStart = today.toString()
            nlpEnd = today.toString()
            nlpQuery = nlpQuery.replace("today", "").trim()
        }

        Regex("(?:over|above|more than|>)\\s*(?:[$€£₹¥₦])?(\\d+(?:\\.\\d{1,2})?)").find(nlpQuery)?.let { m ->
            nlpMin = MoneyUtils.toMinorUnits(m.groupValues[1], currency)
            nlpQuery = nlpQuery.replace(m.value, "").trim()
        }
        Regex("(?:under|below|less than|<)\\s*(?:[$€£₹¥₦])?(\\d+(?:\\.\\d{1,2})?)").find(nlpQuery)?.let { m ->
            nlpMax = MoneyUtils.toMinorUnits(m.groupValues[1], currency)
            nlpQuery = nlpQuery.replace(m.value, "").trim()
        }

        val keywords = nlpQuery.split(Regex("\\s+")).filter { it.isNotBlank() }

        return expenses.filter { e ->
            if (filters.category.isNotBlank() && e.category != filters.category) return@filter false
            if (filters.wallet.isNotBlank() && !e.wallet.equals(filters.wallet, ignoreCase = true)) return@filter false
            if (filters.startDate.isNotBlank() && e.date < filters.startDate) return@filter false
            if (filters.endDate.isNotBlank() && e.date > filters.endDate) return@filter false
            if (minMinor != null && e.amountMinor < minMinor) return@filter false
            if (maxMinor != null && e.amountMinor > maxMinor) return@filter false
            if (nlpStart != null && e.date < nlpStart) return@filter false
            if (nlpEnd != null && e.date > nlpEnd) return@filter false
            if (nlpMin != null && e.amountMinor < nlpMin!!) return@filter false
            if (nlpMax != null && e.amountMinor > nlpMax!!) return@filter false
            if (filterTags.isNotEmpty()) {
                val eTags = e.tags.map { it.lowercase() }
                if (!filterTags.all { ft -> eTags.any { it.contains(ft) } }) return@filter false
            }
            if (keywords.isNotEmpty()) {
                val haystack = "${e.note} ${e.category} ${e.wallet} ${e.splitParticipants} ${e.tags.joinToString(" ")} ${e.date}".lowercase()
                if (!keywords.all { haystack.contains(it) }) return@filter false
            }
            true
        }.sortedByDescending { it.date }
    }

    fun detectDuplicates(expenses: List<Expense>): List<DuplicateGroup> =
        expenses.filter { !it.excludedFromSpending }
            .groupBy { "${it.date}|${it.amountMinor}|${it.category.lowercase()}|${it.note.trim().lowercase()}" }
            .filter { it.value.size > 1 }
            .map { (key, list) -> DuplicateGroup(key, list) }
}

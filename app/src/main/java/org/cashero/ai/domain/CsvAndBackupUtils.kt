package org.cashero.ai.domain

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import kotlin.math.abs

data class StatementCreditRow(
    val id: String,
    val date: String,
    val amountMinor: Long,
    val description: String,
    val wallet: String,
    val suggestedClassification: CreditClassification,
    val suggestedSourceName: String = "",
)

data class CsvImportResult(
    val expenses: List<Expense>,
    val errors: List<String>,
    val ignoredCount: Int,
    val credits: List<StatementCreditRow> = emptyList(),
    val uncertainExpenseIds: Set<String> = emptySet(),
)

data class BackupPreviewSummary(
    val version: Int,
    val currency: String,
    val profile: String,
    val expenseCount: Int,
    val payoutCount: Int,
    val incomeCount: Int,
    val goalCount: Int,
    val recurringCount: Int,
    val clientCount: Int,
    val invoiceCount: Int,
    val debtCount: Int,
    val monthlyBudgetMinor: Long?,
) {
    val totalRecords: Int
        get() = expenseCount + payoutCount + incomeCount + goalCount +
            recurringCount + clientCount + invoiceCount + debtCount
}

object CsvAndBackupUtils {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    const val MAX_BACKUP_BYTES = 10 * 1024 * 1024
    const val MAX_RECORDS_PER_COLLECTION = 10_000
    const val MAX_MONEY_MINOR = 999_999_999_999L

    internal fun protectSpreadsheetText(value: String): String {
        val cleaned = value.replace("\u0000", "")
        return if (Regex("^[\\s\\t\\r\\n]*[=+\\-@%]").containsMatchIn(cleaned)) "'$cleaned" else cleaned
    }

    private fun csvCell(value: String): String =
        "\"${protectSpreadsheetText(value).replace("\"", "\"\"")}\""

    fun transactionsToCsv(expenses: List<Expense>, defaultCurrency: String = "USD"): String {
        val headers = listOf("Date", "Category", "Note", "Amount", "Currency", "Recurring", "Tags")
        val sb = StringBuilder("\uFEFF")
        sb.appendLine(headers.joinToString(",") { csvCell(it) })
        expenses.sortedByDescending { it.date }.forEach { e ->
            val curr = e.currency.ifBlank { defaultCurrency }
            val amount = MoneyUtils.minorToPlainInput(e.amountMinor, curr)
            val cols = listOf(
                e.date,
                e.category,
                e.note,
                amount,
                curr,
                if (e.recurringId != null) "Yes" else "No",
                e.tags.joinToString("; ")
            )
            sb.appendLine(cols.joinToString(",") { csvCell(it) })
        }
        return sb.toString()
    }

    fun freelancerToCsv(workspace: WorkspaceData, currency: String): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("Type,Name,Date,Amount,Currency,Status")
        workspace.invoices.forEach { inv ->
            val clientName = workspace.clients.firstOrNull { it.id == inv.clientId }?.name ?: "Client"
            val bal = FinanceEngine.getInvoiceBalances(inv)
            sb.appendLine(
                listOf(
                    "Invoice",
                    clientName,
                    inv.issuedDate,
                    MoneyUtils.minorToPlainInput(bal.totalMinor, inv.currency),
                    inv.currency,
                    bal.status
                ).joinToString(",") { csvCell(it) }
            )
        }
        workspace.incomeRecords.forEach { inc ->
            sb.appendLine(
                listOf(
                    "Income",
                    inc.description.ifBlank { "Payment" },
                    inc.date,
                    MoneyUtils.minorToPlainInput(inc.amountMinor, inc.currency),
                    inc.currency,
                    "received"
                ).joinToString(",") { csvCell(it) }
            )
        }
        return sb.toString()
    }

    fun taxReserveToCsv(summary: TaxReserveSummary, rate: Double, currency: String): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("Metric,Amount,Currency")
        val rows = listOf(
            "Earned income" to MoneyUtils.minorToPlainInput(summary.earnedMinor, currency),
            "Expected unpaid invoices" to MoneyUtils.minorToPlainInput(summary.expectedMinor, currency),
            "Reserve rate (%)" to rate.toString(),
            "Recommended tax reserve" to MoneyUtils.minorToPlainInput(summary.reservedMinor, currency),
            "Tax already paid" to MoneyUtils.minorToPlainInput(summary.paidMinor, currency),
            "Remaining to set aside" to MoneyUtils.minorToPlainInput(summary.remainingMinor, currency),
        )
        rows.forEach { (k, v) -> sb.appendLine("${csvCell(k)},${csvCell(v)},${csvCell(currency)}") }
        return sb.toString()
    }

    fun parseTransactionCsv(text: String, accountCurrency: String): CsvImportResult {
        val cleanText = text.removePrefix("\uFEFF")
        if (cleanText.toByteArray(Charsets.UTF_8).size > 5 * 1024 * 1024) {
            return CsvImportResult(emptyList(), listOf("CSV file is too large (max 5 MB)."), 0)
        }
        val firstLine = cleanText.lineSequence().firstOrNull { it.isNotBlank() }
            ?: return CsvImportResult(emptyList(), listOf("CSV file is empty."), 0)
        val delimiter = listOf(',', ';', '\t').maxByOrNull { d -> firstLine.count { it == d } } ?: ','

        val rows = cleanText.lineSequence()
            .filter { it.isNotBlank() }
            .take(5_001)
            .map { parseCsvLine(it, delimiter) }
            .toList()
        if (rows.isEmpty()) return CsvImportResult(emptyList(), listOf("CSV needs a header row."), 0)

        val headers = rows.first().map { it.trim().lowercase().replace(Regex("[^a-z0-9]"), "") }
        val dateIdx = headers.indexOfFirst { it in listOf("date", "transactiondate", "posteddate", "valuedate") }
        val amountIdx = headers.indexOfFirst { it in listOf("amount", "transactionamount") }
        val debitIdx = headers.indexOfFirst { it in listOf("debit", "withdrawal", "withdrawals") }
        val creditIdx = headers.indexOfFirst { it in listOf("credit", "deposit", "deposits") }
        if (dateIdx < 0 || (amountIdx < 0 && debitIdx < 0 && creditIdx < 0)) {
            return CsvImportResult(emptyList(), listOf("CSV needs a Date column and an Amount/Debit column."), 0)
        }
        val catIdx = headers.indexOfFirst { it in listOf("category", "transactioncategory") }
        val noteIdx = headers.indexOfFirst { it in listOf("note", "description", "memo", "details", "merchant", "name", "narration") }
        val tagsIdx = headers.indexOfFirst { it in listOf("tags", "tag", "labels") }
        val typeIdx = headers.indexOfFirst { it in listOf("type", "transactiontype") }
        val walletIdx = headers.indexOfFirst { it in listOf("wallet", "account", "paymentmethod", "source") }

        val expenses = mutableListOf<Expense>()
        val credits = mutableListOf<StatementCreditRow>()
        val uncertainExpenseIds = mutableSetOf<String>()
        val errors = mutableListOf<String>()
        var ignored = 0

        for (i in 1 until rows.size) {
            val row = rows[i]
            val type = row.getOrNull(typeIdx)?.trim()?.lowercase().orEmpty()
            val rawDate = row.getOrNull(dateIdx)?.trim().orEmpty()
            val parsedDate = parseFlexibleDate(rawDate)
            val note = row.getOrNull(noteIdx)?.trim().orEmpty().take(500)
            val walletRaw = row.getOrNull(walletIdx)?.trim().orEmpty()
            val wallet = if (walletRaw.isNotBlank()) WalletType.fromLabel(walletRaw).label else "Bank"

            val hasCreditType = Regex("^(credit|deposit|refund|income|inflow)$").matches(type)
            val creditAmountStr = if (creditIdx >= 0) row.getOrNull(creditIdx)?.trim().orEmpty() else ""
            val debitAmountStr = if (debitIdx >= 0) row.getOrNull(debitIdx)?.trim().orEmpty() else ""

            val isCreditRow = when {
                hasCreditType -> true
                debitIdx >= 0 && creditIdx >= 0 && debitAmountStr.isBlank() && creditAmountStr.isNotBlank() -> true
                else -> false
            }

            if (isCreditRow) {
                val rawCreditAmount = when {
                    creditAmountStr.isNotBlank() -> creditAmountStr
                    amountIdx >= 0 -> row.getOrNull(amountIdx).orEmpty()
                    else -> ""
                }
                val parsedCredit = parseFlexibleAmount(rawCreditAmount, accountCurrency)
                if (parsedDate != null && parsedCredit != null && parsedCredit != 0L) {
                    val suggested = suggestCreditClassification(note, type)
                    val cleanSource = suggestCreditSourceName(note)
                    credits += StatementCreditRow(
                        id = FinanceEngine.newId(),
                        date = parsedDate,
                        amountMinor = abs(parsedCredit),
                        description = note.ifBlank { "Incoming transaction" },
                        wallet = wallet,
                        suggestedClassification = suggested,
                        suggestedSourceName = cleanSource,
                    )
                    ignored++
                } else {
                    errors += "Row ${i + 1}: invalid credit date or amount."
                }
                continue
            }

            val rawAmount = when {
                debitIdx >= 0 && debitAmountStr.isNotBlank() -> debitAmountStr
                amountIdx >= 0 -> row.getOrNull(amountIdx).orEmpty()
                else -> ""
            }
            val parsedAmount = parseFlexibleAmount(rawAmount, accountCurrency)
            if (parsedDate == null || parsedAmount == null || parsedAmount == 0L) {
                errors += "Row ${i + 1}: invalid date or amount."
                continue
            }
            val explicitCategory = row.getOrNull(catIdx)?.trim()?.takeIf { it.isNotEmpty() }
            val resolvedCategory = explicitCategory
                ?.let { ExpenseCategory.fromLabel(it).label }
                ?: ExpenseCategory.fromLabel(IntelligenceEngine.inferCategory(note)).label
            val isUncertain = explicitCategory == null && resolvedCategory == ExpenseCategory.OTHER.label
            val tags = row.getOrNull(tagsIdx)
                ?.split(Regex("[,;|]"))
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.take(20)
                ?: emptyList()

            val expId = FinanceEngine.newId()
            if (isUncertain) uncertainExpenseIds += expId
            expenses += Expense(
                id = expId,
                amountMinor = abs(parsedAmount),
                currency = accountCurrency,
                category = resolvedCategory,
                date = parsedDate,
                note = note,
                tags = tags,
                wallet = wallet,
            )
        }
        return CsvImportResult(
            expenses = expenses,
            errors = errors,
            ignoredCount = ignored,
            credits = credits,
            uncertainExpenseIds = uncertainExpenseIds,
        )
    }

    internal fun suggestCreditClassification(description: String, type: String): CreditClassification {
        val text = "$type $description".lowercase()
        return when {
            Regex("salary|payroll|wage|stipend").containsMatchIn(text) -> CreditClassification.SALARY
            Regex("invoice|client|freelance|gig|payout|upwork|fiverr|contract|stripe|payoneer|wise|remote|deel").containsMatchIn(text) -> CreditClassification.FREELANCE_INCOME
            Regex("refund|reversal|cashback|chargeback|returned").containsMatchIn(text) -> CreditClassification.REFUND
            Regex("transfer|self|own account|wallet top|savings move").containsMatchIn(text) -> CreditClassification.PERSONAL_TRANSFER
            Regex("split|repay|friend|owe|lunch back").containsMatchIn(text) -> CreditClassification.FRIEND_REPAYMENT
            else -> CreditClassification.IGNORE
        }
    }

    internal fun suggestCreditSourceName(description: String): String {
        val cleaned = description
            .replace(Regex("^(NIP|NIBSS|ACH|WIRE|TRF|TRANSFER|CREDIT|CR|DEP|DEPOSIT|DIRECT DEP(?:OSIT)?|POS|WEB|MOBILE|FIP)[\\s/:\\-]+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^(FROM|BY|REF)[:\\s\\-]+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        return cleaned.take(60)
    }

    internal fun parseCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    current.append('"')
                    i++
                } else inQuotes = !inQuotes
            } else if (ch == delimiter && !inQuotes) {
                result += current.toString()
                current.clear()
            } else {
                current.append(ch)
            }
            i++
        }
        result += current.toString()
        return result
    }

    internal fun parseFlexibleDate(value: String): String? {
        if (MoneyUtils.isValidIsoDate(value)) return value
        val m1 = Regex("^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})$").find(value)
        if (m1 != null) {
            return runCatching {
                LocalDate.of(
                    m1.groupValues[1].toInt(),
                    m1.groupValues[2].toInt(),
                    m1.groupValues[3].toInt()
                ).toString()
            }.getOrNull()
        }
        val m2 = Regex("^(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2}|\\d{4})$").find(value)
        if (m2 != null) {
            var a = m2.groupValues[1].toInt()
            var b = m2.groupValues[2].toInt()
            if (a > 12) { val t = a; a = b; b = t }
            var y = m2.groupValues[3].toInt()
            if (y < 100) y += if (y >= 70) 1900 else 2000
            return runCatching { LocalDate.of(y, a, b).toString() }.getOrNull()
        }
        return null
    }

    internal fun parseFlexibleAmount(value: String, currency: String): Long? {
        val cleaned = value.trim()
            .replace("(", "-")
            .replace(")", "")
            .replace(Regex("[^\\d.,+-]"), "")
        if (cleaned.isBlank()) return null
        val normalized = if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
            cleaned.replace(".", "").replace(",", ".")
        } else {
            cleaned.replace(",", "")
        }
        return MoneyUtils.toMinorUnits(normalized, currency)
    }

    fun exportBackupJson(workspace: WorkspaceData, settings: UserSettings): String {
        val backup = CasheroBackup(
            version = 2,
            moneySchemaVersion = 1,
            currency = settings.currency,
            profile = settings.profile,
            monthlyBudgetMinor = settings.monthlyBudgetMinor,
            expenses = workspace.expenses,
            payouts = workspace.payouts,
            goals = workspace.goals,
            recurring = workspace.recurring,
            clients = workspace.clients,
            invoices = workspace.invoices,
            incomeStreams = workspace.incomeStreams,
            incomeRecords = workspace.incomeRecords,
            projects = workspace.projects,
            fundTransactions = workspace.fundTransactions,
            taxReserveRate = settings.taxReserveRate,
            taxPaidMinor = settings.taxPaidMinor,
            includeExpectedTaxIncome = settings.includeExpectedTaxIncome,
            emergencyFundMonthlyTargetMinor = settings.emergencyFundMonthlyTargetMinor,
            categoryBudgets = settings.categoryBudgets,
            budgetAlertThresholdPct = settings.budgetAlertThresholdPct,
            debtStrategy = settings.debtStrategy,
            debtExtraMonthlyMinor = settings.debtExtraPaymentMinor,
            businessProfile = BusinessProfile(
                name = settings.businessName,
                email = settings.businessEmail,
                address = settings.businessAddress,
                paymentDetails = settings.paymentDetails,
            ),
            debts = workspace.debts,
        )
        val base = json.encodeToJsonElement(CasheroBackup.serializer(), backup).jsonObject
        val merged = buildJsonObject {
            base.forEach { (k, v) -> put(k, v) }
            put("theme", settings.theme)
            put("hapticEnabled", settings.hapticFeedbackEnabled)
            put("soundEnabled", false)
            put(
                "monthlyBudget",
                settings.monthlyBudgetMinor?.let { minor ->
                    JsonPrimitive(minor.toDouble() / pow10(SupportedCurrency.fromCode(settings.currency).fractionDigits))
                } ?: JsonNull,
            )
            put("aiConversation", buildJsonArray {})
        }
        return json.encodeToString(JsonObject.serializer(), merged)
    }

    /**
     * Parses both Android Cashero backups and Cashero Web App JSON backups.
     * Supports numeric or string IDs (e.g. `1797603430494`), `moneySchemaVersion` or `version`,
     * major-unit `amount` fallback when `amountMinor` is absent, nullable fields, and `businessProfile`.
     */
    fun parseBackupJson(raw: String): Result<CasheroBackup> = runCatching {
        require(raw.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
            "Backup file is too large (max 10 MB)."
        }
        val root = json.parseToJsonElement(raw) as? JsonObject
            ?: throw IllegalArgumentException("Backup JSON must be an object.")

        val currency = root.str("currency").trim().uppercase().take(8).ifBlank { "USD" }
        val profileRaw = root.str("profile").trim().lowercase()
        val profile = if (profileRaw == "freelancer") "freelancer" else "personal"
        val schemaVersion = root.intOrNull("moneySchemaVersion") ?: root.intOrNull("version") ?: 1
        val version = root.intOrNull("version") ?: schemaVersion

        val monthlyBudgetMinor = root.minorOrNull("monthlyBudgetMinor", "monthlyBudget", currency)
        if (monthlyBudgetMinor != null) {
            require(monthlyBudgetMinor in 0L..MAX_MONEY_MINOR) {
                "Backup contains an invalid monthly budget."
            }
        }

        val expensesArr = root.array("expenses")
        require(expensesArr.size <= MAX_RECORDS_PER_COLLECTION) { "Too many expenses in backup." }
        val expenses = expensesArr.mapIndexed { idx, el ->
            val obj = el as? JsonObject ?: throw IllegalArgumentException("Invalid expense entry at index $idx.")
            val expCurr = obj.str("currency").trim().uppercase().take(8).ifBlank { currency }
            val amountMinor = obj.requireNonNegMinor("amountMinor", "amount", expCurr, "expense")
            val rawDate = obj.str("date").trim()
            val safeDate = if (MoneyUtils.isValidIsoDate(rawDate)) rawDate else MoneyUtils.todayIso()
            Expense(
                id = obj.idStr("id") ?: "exp-$idx-${FinanceEngine.newId()}",
                amountMinor = amountMinor,
                currency = expCurr,
                category = obj.str("category").trim().take(80).ifBlank { ExpenseCategory.OTHER.label },
                date = safeDate,
                note = obj.str("note").take(500),
                tags = obj.strList("tags").take(20),
                recurringId = obj.nullableIdStr("recurringId"),
                incomeStreamId = obj.nullableIdStr("incomeStreamId"),
                projectId = obj.nullableIdStr("projectId"),
                excludedFromSpending = obj.boolOrNull("excludedFromSpending") ?: false,
                wallet = obj.str("wallet").trim().take(40).ifBlank { "Cash" },
                splitParticipants = obj.str("splitParticipants").take(200),
                splitOwedMinor = obj.minorOrZero("splitOwedMinor", "splitOwed", expCurr),
                splitSettled = obj.boolOrNull("splitSettled") ?: false,
                demo = obj.boolOrNull("demo") ?: false,
            )
        }

        val payoutsArr = root.array("payouts")
        require(payoutsArr.size <= MAX_RECORDS_PER_COLLECTION) { "Too many payouts in backup." }
        val payouts = payoutsArr.mapIndexed { idx, el ->
            val obj = el as? JsonObject ?: throw IllegalArgumentException("Invalid payout entry at index $idx.")
            val payCurr = obj.str("currency").trim().uppercase().take(8).ifBlank { currency }
            val amountMinor = obj.requireNonNegMinor("amountMinor", "amount", payCurr, "payout")
            val year = (obj.intOrNull("year") ?: LocalDate.now().year).coerceIn(1970, 2200)
            val month = (obj.intOrNull("month") ?: 0).coerceIn(0, 11)
            Payout(
                id = obj.idStr("id") ?: "pay-$idx-${FinanceEngine.newId()}",
                year = year,
                month = month,
                amountMinor = amountMinor,
                currency = payCurr,
                note = obj.str("note").take(500),
                demo = obj.boolOrNull("demo") ?: false,
            )
        }

        val goalsArr = root.array("goals")
        require(goalsArr.size <= MAX_RECORDS_PER_COLLECTION) { "Too many goals in backup." }
        val goals = goalsArr.mapIndexed { idx, el ->
            val obj = el as? JsonObject ?: throw IllegalArgumentException("Invalid goal entry at index $idx.")
            val targetMinor = obj.requireNonNegMinor("targetMinor", "target", currency, "goal target")
            val savedMinor = obj.requireNonNegMinor("savedMinor", "saved", currency, "goal saved")
            SavingsGoal(
                id = obj.idStr("id") ?: "goal-$idx-${FinanceEngine.newId()}",
                name = obj.str("name").trim().take(120).ifBlank { "Goal" },
                targetMinor = targetMinor,
                savedMinor = savedMinor,
                deadline = obj.str("deadline").trim().take(20),
                incomeStreamId = obj.nullableIdStr("incomeStreamId"),
            )
        }

        val debtsArr = root.array("debts")
        require(debtsArr.size <= MAX_RECORDS_PER_COLLECTION) { "Too many debts in backup." }
        val debts = debtsArr.mapIndexed { idx, el ->
            val obj = el as? JsonObject ?: throw IllegalArgumentException("Invalid debt entry at index $idx.")
            val balMinor = obj.minorOrZero("balanceMinor", "balance", currency)
            val origMinor = obj.minorOrNull("originalBalanceMinor", "originalBalance", currency) ?: balMinor
            require(origMinor in 0L..MAX_MONEY_MINOR && balMinor in 0L..MAX_MONEY_MINOR) {
                "Backup contains an invalid debt balance."
            }
            val minPayMinor = obj.minorOrZero("minimumPaymentMinor", "minimumPayment", currency)
            DebtAccount(
                id = obj.idStr("id") ?: "debt-$idx-${FinanceEngine.newId()}",
                name = obj.str("name").trim().take(120).ifBlank { "Debt" },
                category = obj.str("category").trim().take(60).ifBlank { "Credit Card" },
                originalBalanceMinor = origMinor,
                balanceMinor = balMinor,
                aprPercent = (obj.doubleOrNull("aprPercent") ?: obj.doubleOrNull("apr") ?: 0.0).coerceIn(0.0, 200.0),
                minimumPaymentMinor = minPayMinor.coerceIn(0L, MAX_MONEY_MINOR),
                dueDayOfMonth = (obj.intOrNull("dueDayOfMonth") ?: obj.intOrNull("dueDay") ?: 1).coerceIn(1, 31),
                note = obj.str("note").take(500),
            )
        }

        val recurringArr = root.array("recurring")
        require(recurringArr.size <= MAX_RECORDS_PER_COLLECTION) { "Too many recurring rules in backup." }
        val recurring = recurringArr.mapIndexed { idx, el ->
            val obj = el as? JsonObject ?: throw IllegalArgumentException("Invalid recurring entry at index $idx.")
            val recCurr = obj.str("currency").trim().uppercase().take(8).ifBlank { currency }
            val amountMinor = obj.requireNonNegMinor("amountMinor", "amount", recCurr, "recurring")
            RecurringRule(
                id = obj.idStr("id") ?: "rec-$idx-${FinanceEngine.newId()}",
                name = obj.str("name").trim().take(120).ifBlank { "Recurring" },
                amountMinor = amountMinor,
                currency = recCurr,
                category = obj.str("category").trim().take(80).ifBlank { ExpenseCategory.OTHER.label },
                frequency = obj.str("frequency").trim().lowercase().take(20).ifBlank { "monthly" },
                dayOfMonth = (obj.intOrNull("dayOfMonth") ?: obj.intOrNull("day") ?: 1).coerceIn(1, 31),
                lastLoggedMonthKey = obj.nullableStr("lastLoggedMonthKey")?.take(16),
            )
        }

        val clientsArr = root.array("clients")
        require(clientsArr.size <= MAX_RECORDS_PER_COLLECTION) { "Too many clients in backup." }
        val clients = clientsArr.mapIndexed { idx, el ->
            val obj = el as? JsonObject ?: throw IllegalArgumentException("Invalid client entry at index $idx.")
            Client(
                id = obj.idStr("id") ?: "cli-$idx-${FinanceEngine.newId()}",
                name = obj.str("name").trim().take(120).ifBlank { "Client" },
                email = obj.str("email").trim().take(200),
                defaultCurrency = obj.str("defaultCurrency").trim().uppercase().take(8).ifBlank { currency },
            )
        }

        val incomeStreamsArr = root.array("incomeStreams")
        require(incomeStreamsArr.size <= MAX_RECORDS_PER_COLLECTION) { "Too many income streams in backup." }
        val incomeStreams = incomeStreamsArr.mapIndexed { idx, el ->
            val obj = el as? JsonObject ?: throw IllegalArgumentException("Invalid income stream at index $idx.")
            IncomeStream(
                id = obj.idStr("id") ?: "str-$idx-${FinanceEngine.newId()}",
                name = obj.str("name").trim().take(120).ifBlank { "Stream" },
                type = obj.str("type").trim().take(40).ifBlank { "Contract" },
            )
        }

        val projectsArr = root.array("projects")
        require(projectsArr.size <= MAX_RECORDS_PER_COLLECTION) { "Too many projects in backup." }
        val projects = projectsArr.mapIndexed { idx, el ->
            val obj = el as? JsonObject ?: throw IllegalArgumentException("Invalid project at index $idx.")
            Project(
                id = obj.idStr("id") ?: "prj-$idx-${FinanceEngine.newId()}",
                name = obj.str("name").trim().take(120).ifBlank { "Project" },
                clientId = obj.nullableIdStr("clientId"),
                archived = obj.boolOrNull("archived") ?: false,
            )
        }

        val incomeRecordsArr = root.array("incomeRecords")
        require(incomeRecordsArr.size <= MAX_RECORDS_PER_COLLECTION) { "Too many income records in backup." }
        val incomeRecords = incomeRecordsArr.mapIndexed { idx, el ->
            val obj = el as? JsonObject ?: throw IllegalArgumentException("Invalid income entry at index $idx.")
            parseIncomeRecord(obj, currency, idx)
        }

        val invoicesArr = root.array("invoices")
        require(invoicesArr.size <= MAX_RECORDS_PER_COLLECTION) { "Too many invoices in backup." }
        val invoices = invoicesArr.mapIndexed { idx, el ->
            val obj = el as? JsonObject ?: throw IllegalArgumentException("Invalid invoice at index $idx.")
            val invCurr = obj.str("currency").trim().uppercase().take(8).ifBlank { currency }
            val lineItems = obj.array("lineItems").mapNotNull { itemEl ->
                val itemObj = itemEl as? JsonObject ?: return@mapNotNull null
                InvoiceLineItem(
                    description = itemObj.str("description").take(200),
                    amountMinor = itemObj.minorOrZero("amountMinor", "amount", invCurr).coerceIn(0L, MAX_MONEY_MINOR),
                )
            }
            val payments = obj.array("payments").mapIndexedNotNull { pIdx, pEl ->
                val pObj = pEl as? JsonObject ?: return@mapIndexedNotNull null
                parseIncomeRecord(pObj, invCurr, pIdx)
            }
            val issuedRaw = obj.str("issuedDate").trim()
            val dueRaw = obj.str("dueDate").trim()
            Invoice(
                id = obj.idStr("id") ?: "inv-$idx-${FinanceEngine.newId()}",
                clientId = obj.idStr("clientId") ?: "",
                projectId = obj.nullableIdStr("projectId"),
                incomeStreamId = obj.nullableIdStr("incomeStreamId"),
                issuedDate = if (MoneyUtils.isValidIsoDate(issuedRaw)) issuedRaw else MoneyUtils.todayIso(),
                dueDate = if (MoneyUtils.isValidIsoDate(dueRaw)) dueRaw else MoneyUtils.todayIso(),
                currency = invCurr,
                baseExchangeRate = (obj.doubleOrNull("baseExchangeRate") ?: 1.0).coerceIn(0.000001, 1_000_000.0),
                status = obj.str("status").trim().lowercase().take(20).ifBlank { "sent" },
                lineItems = lineItems,
                discountMinor = obj.minorOrZero("discountMinor", "discount", invCurr).coerceIn(0L, MAX_MONEY_MINOR),
                taxRate = (obj.doubleOrNull("taxRate") ?: 0.0).coerceIn(0.0, 100.0),
                payments = payments,
            )
        }

        val fundArr = root.array("fundTransactions")
        require(fundArr.size <= MAX_RECORDS_PER_COLLECTION) { "Too many fund entries in backup." }
        val fundTransactions = fundArr.mapIndexed { idx, el ->
            val obj = el as? JsonObject ?: throw IllegalArgumentException("Invalid fund entry at index $idx.")
            val amountMinor = obj.requireNonNegMinor("amountMinor", "amount", currency, "fund entry")
            val rawDate = obj.str("date").trim()
            FundTransaction(
                id = obj.idStr("id") ?: "fund-$idx-${FinanceEngine.newId()}",
                type = if (obj.str("type").trim().lowercase() == "withdrawal") "withdrawal" else "contribution",
                amountMinor = amountMinor,
                date = if (MoneyUtils.isValidIsoDate(rawDate)) rawDate else MoneyUtils.todayIso(),
                note = obj.str("note").take(300),
            )
        }

        val categoryBudgets = buildMap<String, Long> {
            val cbObj = root["categoryBudgets"] as? JsonObject
            cbObj?.forEach { (k, v) ->
                val cleanKey = k.trim().take(80)
                if (cleanKey.isNotEmpty() && v is JsonPrimitive && !v.isString && v !is JsonNull) {
                    val rawVal = v.longOrNull ?: v.doubleOrNull?.let { doubleToMinor(it, currency) }
                    if (rawVal != null && rawVal in 0L..MAX_MONEY_MINOR) {
                        put(cleanKey, rawVal)
                    }
                }
            }
        }

        val bpObj = root["businessProfile"] as? JsonObject
        val businessProfile = BusinessProfile(
            name = bpObj?.str("name")?.trim()?.take(120).orEmpty(),
            email = bpObj?.str("email")?.trim()?.take(200).orEmpty(),
            address = bpObj?.str("address")?.trim()?.take(250).orEmpty(),
            paymentDetails = bpObj?.str("paymentDetails")?.trim()?.take(300).orEmpty(),
        )

        val taxReserveRate = root.doubleOrNull("taxReserveRate") ?: 0.0
        require(taxReserveRate in 0.0..100.0) { "Backup contains an invalid tax reserve rate." }

        CasheroBackup(
            version = version,
            moneySchemaVersion = schemaVersion,
            currency = currency,
            profile = profile,
            monthlyBudgetMinor = monthlyBudgetMinor,
            expenses = expenses,
            payouts = payouts,
            goals = goals,
            recurring = recurring,
            clients = clients,
            invoices = invoices,
            incomeStreams = incomeStreams,
            incomeRecords = incomeRecords,
            projects = projects,
            fundTransactions = fundTransactions,
            taxReserveRate = taxReserveRate,
            taxPaidMinor = root.minorOrZero("taxPaidMinor", "taxPaid", currency).coerceIn(0L, MAX_MONEY_MINOR),
            includeExpectedTaxIncome = root.boolOrNull("includeExpectedTaxIncome") ?: false,
            emergencyFundMonthlyTargetMinor = root.minorOrZero("emergencyFundMonthlyTargetMinor", "emergencyFundMonthlyTarget", currency).coerceIn(0L, MAX_MONEY_MINOR),
            categoryBudgets = categoryBudgets,
            budgetAlertThresholdPct = (root.intOrNull("budgetAlertThresholdPct") ?: 80).coerceIn(50, 100),
            debtStrategy = if (root.str("debtStrategy").trim().equals("avalanche", ignoreCase = true)) "avalanche" else "snowball",
            debtExtraMonthlyMinor = root.minorOrZero("debtExtraMonthlyMinor", "debtExtraMonthly", currency).coerceIn(0L, MAX_MONEY_MINOR),
            businessProfile = businessProfile,
            debts = debts,
        )
    }

    private fun parseIncomeRecord(obj: JsonObject, defaultCurrency: String, idx: Int): IncomeRecord {
        val incCurr = obj.str("currency").trim().uppercase().take(8).ifBlank { defaultCurrency }
        val amountMinor = obj.requireNonNegMinor("amountMinor", "amount", incCurr, "income")
        val baseCurr = obj.str("baseCurrency").trim().uppercase().take(8).ifBlank { defaultCurrency }
        val baseMinor = obj.minorOrNull("baseAmountMinor", "baseAmount", baseCurr) ?: amountMinor
        require(baseMinor in 0L..MAX_MONEY_MINOR) { "Backup contains an invalid base income amount." }
        val rawDate = obj.str("date").trim()
        return IncomeRecord(
            id = obj.idStr("id") ?: "inc-$idx-${FinanceEngine.newId()}",
            description = obj.str("description").ifBlank { obj.str("note") }.take(300),
            amountMinor = amountMinor,
            currency = incCurr,
            date = if (MoneyUtils.isValidIsoDate(rawDate)) rawDate else MoneyUtils.todayIso(),
            exchangeRate = (obj.doubleOrNull("exchangeRate") ?: 1.0).coerceIn(0.000001, 1_000_000.0),
            baseAmountMinor = baseMinor,
            baseCurrency = baseCurr,
            projectId = obj.nullableIdStr("projectId"),
            incomeStreamId = obj.nullableIdStr("incomeStreamId"),
            invoiceId = obj.nullableIdStr("invoiceId"),
            clientId = obj.nullableIdStr("clientId"),
        )
    }

    private fun pow10(digits: Int): Double {
        var result = 1.0
        repeat(digits.coerceIn(0, 6)) { result *= 10.0 }
        return result
    }

    private fun doubleToMinor(major: Double, currency: String): Long? {
        if (!major.isFinite()) return null
        val frac = SupportedCurrency.fromCode(currency).fractionDigits
        return runCatching {
            BigDecimal.valueOf(major)
                .movePointRight(frac)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        }.getOrNull()
    }

    private fun JsonObject.array(key: String): JsonArray =
        (this[key] as? JsonArray) ?: JsonArray(emptyList())

    private fun JsonObject.str(key: String): String {
        val el = this[key] ?: return ""
        return if (el is JsonPrimitive && el !is JsonNull) el.contentOrNull.orEmpty() else ""
    }

    private fun JsonObject.nullableStr(key: String): String? {
        val el = this[key] ?: return null
        if (el is JsonNull || el !is JsonPrimitive) return null
        return el.contentOrNull?.takeIf { it.isNotBlank() }
    }

    private fun JsonObject.idStr(key: String): String? {
        val el = this[key] ?: return null
        if (el is JsonNull || el !is JsonPrimitive) return null
        return el.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
    }

    private fun JsonObject.nullableIdStr(key: String): String? = idStr(key)

    private fun JsonObject.intOrNull(key: String): Int? {
        val el = this[key] as? JsonPrimitive ?: return null
        if (el is JsonNull) return null
        return el.longOrNull?.toInt() ?: el.doubleOrNull?.toInt()
    }

    private fun JsonObject.longOrNull(key: String): Long? {
        val el = this[key] as? JsonPrimitive ?: return null
        if (el is JsonNull) return null
        return el.longOrNull ?: el.doubleOrNull?.toLong()
    }

    private fun JsonObject.doubleOrNull(key: String): Double? {
        val el = this[key] as? JsonPrimitive ?: return null
        if (el is JsonNull) return null
        return el.doubleOrNull?.takeIf { it.isFinite() }
    }

    private fun JsonObject.boolOrNull(key: String): Boolean? {
        val el = this[key] as? JsonPrimitive ?: return null
        if (el is JsonNull) return null
        return el.booleanOrNull
    }

    private fun JsonObject.strList(key: String): List<String> {
        val arr = this[key] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.contentOrNull?.trim()?.take(60) }
            .filter { it.isNotEmpty() }
    }

    private fun JsonObject.minorOrNull(minorKey: String, majorKey: String, currency: String): Long? {
        val minorEl = this[minorKey]
        if (minorEl is JsonPrimitive && minorEl !is JsonNull) {
            val v = minorEl.longOrNull ?: minorEl.doubleOrNull?.toLong()
            if (v != null) return v
        }
        val majorEl = this[majorKey]
        if (majorEl is JsonPrimitive && majorEl !is JsonNull) {
            val d = majorEl.doubleOrNull ?: majorEl.contentOrNull?.toDoubleOrNull()
            if (d != null) return doubleToMinor(d, currency)
        }
        return null
    }

    private fun JsonObject.minorOrZero(minorKey: String, majorKey: String, currency: String): Long =
        minorOrNull(minorKey, majorKey, currency) ?: 0L

    private fun JsonObject.requireNonNegMinor(
        minorKey: String,
        majorKey: String,
        currency: String,
        label: String,
    ): Long {
        val v = minorOrNull(minorKey, majorKey, currency) ?: 0L
        require(v in 0L..MAX_MONEY_MINOR) { "Backup contains an invalid $label amount." }
        return v
    }

    fun previewBackup(backup: CasheroBackup): BackupPreviewSummary = BackupPreviewSummary(
        version = backup.version,
        currency = backup.currency,
        profile = backup.profile,
        expenseCount = backup.expenses.size,
        payoutCount = backup.payouts.size,
        incomeCount = backup.incomeRecords.size,
        goalCount = backup.goals.size,
        recurringCount = backup.recurring.size,
        clientCount = backup.clients.size,
        invoiceCount = backup.invoices.size,
        debtCount = backup.debts.size,
        monthlyBudgetMinor = backup.monthlyBudgetMinor,
    )
}

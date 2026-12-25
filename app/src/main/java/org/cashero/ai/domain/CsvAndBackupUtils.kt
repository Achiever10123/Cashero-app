package org.cashero.ai.domain

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import kotlin.math.abs

data class CsvImportResult(
    val expenses: List<Expense>,
    val errors: List<String>,
    val ignoredCount: Int,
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
        val firstLine = cleanText.lineSequence().firstOrNull { it.isNotBlank() }
            ?: return CsvImportResult(emptyList(), listOf("CSV file is empty."), 0)
        val delimiter = listOf(',', ';', '\t').maxByOrNull { d -> firstLine.count { it == d } } ?: ','

        val rows = cleanText.lineSequence()
            .filter { it.isNotBlank() }
            .map { parseCsvLine(it, delimiter) }
            .toList()
        if (rows.isEmpty()) return CsvImportResult(emptyList(), listOf("CSV needs a header row."), 0)

        val headers = rows.first().map { it.trim().lowercase().replace(Regex("[^a-z0-9]"), "") }
        val dateIdx = headers.indexOfFirst { it in listOf("date", "transactiondate", "posteddate", "valuedate") }
        val amountIdx = headers.indexOfFirst { it in listOf("amount", "transactionamount") }
        val debitIdx = headers.indexOfFirst { it in listOf("debit", "withdrawal", "withdrawals") }
        val creditIdx = headers.indexOfFirst { it in listOf("credit", "deposit", "deposits") }
        if (dateIdx < 0 || (amountIdx < 0 && debitIdx < 0)) {
            return CsvImportResult(emptyList(), listOf("CSV needs a Date column and an Amount/Debit column."), 0)
        }
        val catIdx = headers.indexOfFirst { it in listOf("category", "transactioncategory") }
        val noteIdx = headers.indexOfFirst { it in listOf("note", "description", "memo", "details", "merchant", "name") }
        val tagsIdx = headers.indexOfFirst { it in listOf("tags", "tag", "labels") }
        val typeIdx = headers.indexOfFirst { it in listOf("type", "transactiontype") }

        val expenses = mutableListOf<Expense>()
        val errors = mutableListOf<String>()
        var ignored = 0

        for (i in 1 until rows.size) {
            val row = rows[i]
            val type = row.getOrNull(typeIdx)?.trim()?.lowercase().orEmpty()
            if (Regex("^(credit|deposit|refund|income)$").matches(type)) {
                ignored++
                continue
            }
            val rawDate = row.getOrNull(dateIdx)?.trim().orEmpty()
            val parsedDate = parseFlexibleDate(rawDate)
            val rawAmount = when {
                debitIdx >= 0 && !row.getOrNull(debitIdx).isNullOrBlank() -> row[debitIdx]
                debitIdx >= 0 && creditIdx >= 0 && !row.getOrNull(creditIdx).isNullOrBlank() -> {
                    ignored++
                    continue
                }
                amountIdx >= 0 -> row.getOrNull(amountIdx).orEmpty()
                else -> ""
            }
            val parsedAmount = parseFlexibleAmount(rawAmount, accountCurrency)
            if (parsedDate == null || parsedAmount == null || parsedAmount == 0L) {
                errors += "Row ${i + 1}: invalid date or amount."
                continue
            }
            val note = row.getOrNull(noteIdx)?.trim().orEmpty().take(500)
            val category = row.getOrNull(catIdx)?.trim()?.takeIf { it.isNotEmpty() }
                ?: IntelligenceEngine.inferCategory(note)
            val tags = row.getOrNull(tagsIdx)
                ?.split(Regex("[,;|]"))
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.take(20)
                ?: emptyList()

            expenses += Expense(
                id = FinanceEngine.newId(),
                amountMinor = abs(parsedAmount),
                currency = accountCurrency,
                category = ExpenseCategory.fromLabel(category).label,
                date = parsedDate,
                note = note,
                tags = tags,
            )
        }
        return CsvImportResult(expenses, errors, ignored)
    }

    private fun parseCsvLine(line: String, delimiter: Char): List<String> {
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

    private fun parseFlexibleDate(value: String): String? {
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

    private fun parseFlexibleAmount(value: String, currency: String): Long? {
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
            debts = workspace.debts,
        )
        return json.encodeToString(backup)
    }

    fun parseBackupJson(raw: String): Result<CasheroBackup> = runCatching {
        require(raw.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
            "Backup file is too large (max 10 MB)."
        }
        val decoded = json.decodeFromString<CasheroBackup>(raw)
        require(decoded.expenses.size <= MAX_RECORDS_PER_COLLECTION) { "Too many expenses in backup." }
        require(decoded.payouts.size <= MAX_RECORDS_PER_COLLECTION) { "Too many payouts in backup." }
        require(decoded.goals.size <= MAX_RECORDS_PER_COLLECTION) { "Too many goals in backup." }
        require(decoded.debts.size <= MAX_RECORDS_PER_COLLECTION) { "Too many debts in backup." }
        require(decoded.recurring.size <= MAX_RECORDS_PER_COLLECTION) { "Too many recurring rules in backup." }
        require(decoded.clients.size <= MAX_RECORDS_PER_COLLECTION) { "Too many clients in backup." }
        require(decoded.invoices.size <= MAX_RECORDS_PER_COLLECTION) { "Too many invoices in backup." }
        require(decoded.incomeStreams.size <= MAX_RECORDS_PER_COLLECTION) { "Too many income streams in backup." }
        require(decoded.incomeRecords.size <= MAX_RECORDS_PER_COLLECTION) { "Too many income records in backup." }
        require(decoded.projects.size <= MAX_RECORDS_PER_COLLECTION) { "Too many projects in backup." }
        require(decoded.fundTransactions.size <= MAX_RECORDS_PER_COLLECTION) { "Too many fund entries in backup." }
        require(decoded.expenses.all { it.amountMinor in 0L..MAX_MONEY_MINOR }) {
            "Backup contains an invalid expense amount."
        }
        require(decoded.payouts.all { it.amountMinor in 0L..MAX_MONEY_MINOR }) {
            "Backup contains an invalid payout amount."
        }
        require(decoded.incomeRecords.all { it.amountMinor in 0L..MAX_MONEY_MINOR }) {
            "Backup contains an invalid income amount."
        }
        require(decoded.taxReserveRate in 0.0..100.0) { "Backup contains an invalid tax reserve rate." }
        decoded.copy(
            currency = decoded.currency.trim().uppercase().take(8).ifBlank { "USD" },
            profile = if (decoded.profile == "freelancer") "freelancer" else "personal",
            taxPaidMinor = decoded.taxPaidMinor.coerceIn(0L, MAX_MONEY_MINOR),
            emergencyFundMonthlyTargetMinor = decoded.emergencyFundMonthlyTargetMinor.coerceIn(0L, MAX_MONEY_MINOR),
            monthlyBudgetMinor = decoded.monthlyBudgetMinor?.coerceIn(0L, MAX_MONEY_MINOR),
        )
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

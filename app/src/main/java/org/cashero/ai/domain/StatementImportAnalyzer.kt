package org.cashero.ai.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

data class AnalyzedStatementDrafts(
    val expenseDrafts: List<StatementExpenseDraft>,
    val creditDrafts: List<StatementCreditDraft>,
    val duplicateExpenseCount: Int,
    val duplicateCreditCount: Int,
    val pairedTransferCount: Int,
    val pairedRefundCount: Int,
)

/**
 * Pure-Kotlin analyzer that deduplicates expenses and deposits, applies remembered
 * sender rules, detects paired self-transfers and refunds, and computes monthly payout totals.
 */
object StatementImportAnalyzer {

    private const val TRANSFER_PAIR_MAX_DAYS = 2L
    private const val REFUND_PAIR_MAX_DAYS = 30L
    const val MAX_SAVED_SENDER_RULES = 300

    private val NOISE_PREFIX_REGEX = Regex(
        """^(?:nip|nibss|ach|wire|trf|transfer|credit|debit|cr|dr|dep|deposit|direct\s+dep(?:osit)?|pos|web|mobile|fip|payment|pymt|from|to|by|ref)[:\s/\-]+""",
        RegexOption.IGNORE_CASE,
    )
    private val LONG_REF_REGEX = Regex("""\b[A-Za-z0-9]*\d{6,}[A-Za-z0-9]*\b""")
    private val PUNCT_REGEX = Regex("""[^a-z0-9\s]""")
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")

    private val TRANSFER_KEYWORD_REGEX = Regex(
        """\b(transfer|trf|self|own\s+account|savings|wallet|nip|ach|wire|move|top\s*up|zelle|venmo|internal|interbank|sweep)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val REFUND_KEYWORD_REGEX = Regex(
        """\b(refund|reversal|reversed|cashback|chargeback|returned|reimburse|reimbursement)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val MONTH_FORMATTER = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)

    fun normalizeSenderKey(raw: String): String {
        var cleaned = raw.trim().lowercase()
        repeat(3) {
            cleaned = NOISE_PREFIX_REGEX.replace(cleaned, "").trim()
        }
        cleaned = LONG_REF_REGEX.replace(cleaned, " ")
        cleaned = PUNCT_REGEX.replace(cleaned, " ")
        cleaned = MULTI_SPACE_REGEX.replace(cleaned, " ").trim()
        return cleaned.take(60)
    }

    fun monthKeyOf(isoDate: String): String =
        if (isoDate.length >= 7 && isoDate[4] == '-') isoDate.substring(0, 7) else "unknown"

    fun formatMonthLabel(monthKey: String): String {
        if (monthKey.length != 7 || monthKey[4] != '-') return "Other"
        return runCatching {
            val date = LocalDate.parse("$monthKey-01")
            date.format(MONTH_FORMATTER)
        }.getOrDefault(monthKey)
    }

    fun computeMonthlyPayoutTotals(creditDrafts: List<StatementCreditDraft>): List<Pair<String, Long>> {
        val grouped = linkedMapOf<String, Long>()
        creditDrafts.forEach { draft ->
            if (!draft.classification.countsAsIncome) return@forEach
            val key = monthKeyOf(draft.date)
            grouped[key] = (grouped[key] ?: 0L) + draft.amountMinor
        }
        return grouped.entries
            .sortedByDescending { it.key }
            .map { it.key to it.value }
    }

    fun buildExpenseDuplicateKey(expense: Expense): String {
        val walletKey = expense.wallet.trim().lowercase().ifBlank { "cash" }
        return "${expense.date}|${expense.amountMinor}|${expense.category.lowercase()}|${expense.note.trim().lowercase()}|$walletKey"
    }

    private fun buildIncomeDuplicateCandidates(record: IncomeRecord): Set<String> {
        val keys = mutableSetOf<String>()
        val descNorm = normalizeSenderKey(record.description)
        if (descNorm.isNotBlank()) keys += "${record.date}|${record.amountMinor}|$descNorm"
        val rawDesc = record.description.trim().lowercase()
        if (rawDesc.isNotBlank()) keys += "${record.date}|${record.amountMinor}|raw:$rawDesc"
        return keys
    }

    fun analyze(
        result: CsvImportResult,
        existingExpenses: List<Expense>,
        existingIncomeRecords: List<IncomeRecord>,
        savedRules: Map<String, SavedSenderRule>,
    ): AnalyzedStatementDrafts {
        val existingExpKeys = existingExpenses.map(::buildExpenseDuplicateKey).toSet()
        val expenseDrafts = result.expenses.map { exp ->
            val key = buildExpenseDuplicateKey(exp)
            val isDup = key in existingExpKeys
            val isUncertain = exp.id in result.uncertainExpenseIds
            StatementExpenseDraft(
                id = exp.id,
                expense = exp,
                isDuplicate = isDup,
                isUncertainCategory = isUncertain,
                included = !isDup,
            )
        }.toMutableList()

        val existingIncomeKeys = HashSet<String>()
        existingIncomeRecords.forEach { existingIncomeKeys += buildIncomeDuplicateCandidates(it) }

        val creditDrafts = result.credits.map { credit ->
            val defaultSource = credit.suggestedSourceName
                .ifBlank { CsvAndBackupUtils.suggestCreditSourceName(credit.description) }
                .ifBlank { credit.description }
                .take(60)
            val senderKey = normalizeSenderKey(defaultSource)
                .ifBlank { normalizeSenderKey(credit.description) }

            val candidateNorm = "${credit.date}|${credit.amountMinor}|$senderKey"
            val candidateDescNorm = "${credit.date}|${credit.amountMinor}|${normalizeSenderKey(credit.description)}"
            val candidateRaw = "${credit.date}|${credit.amountMinor}|raw:${credit.description.trim().lowercase()}"
            val candidateSrcRaw = "${credit.date}|${credit.amountMinor}|raw:${defaultSource.trim().lowercase()}"
            val isDup = (senderKey.isNotBlank() && candidateNorm in existingIncomeKeys) ||
                candidateDescNorm in existingIncomeKeys ||
                candidateRaw in existingIncomeKeys ||
                candidateSrcRaw in existingIncomeKeys

            val rule = if (!isDup && senderKey.isNotBlank()) savedRules[senderKey] else null
            val resolvedClass = when {
                isDup -> CreditClassification.IGNORE
                rule != null -> rule.classification
                else -> credit.suggestedClassification
            }
            val resolvedSource = when {
                rule != null && rule.sourceName.isNotBlank() -> rule.sourceName.take(60)
                else -> defaultSource
            }

            StatementCreditDraft(
                id = credit.id,
                date = credit.date,
                amountMinor = credit.amountMinor,
                description = credit.description,
                wallet = credit.wallet,
                classification = resolvedClass,
                sourceName = resolvedSource,
                isDuplicate = isDup,
                senderKey = senderKey,
            )
        }.toMutableList()

        // Pair internal self-transfers (matching debit + credit within 0..2 days with transfer cue)
        val pairedExpenseIdx = HashSet<Int>()
        val pairedCreditIdx = HashSet<Int>()
        var pairedTransfers = 0

        for (cIdx in creditDrafts.indices) {
            val credit = creditDrafts[cIdx]
            if (credit.isDuplicate || cIdx in pairedCreditIdx) continue
            // Respect explicit remembered income rules for Salary / Freelance
            val hasExplicitIncomeRule = credit.senderKey.isNotBlank() &&
                savedRules[credit.senderKey]?.classification?.countsAsIncome == true
            if (hasExplicitIncomeRule) continue
            val creditDate = parseIso(credit.date) ?: continue
            val creditHasCue = TRANSFER_KEYWORD_REGEX.containsMatchIn(credit.description)

            for (eIdx in expenseDrafts.indices) {
                if (eIdx in pairedExpenseIdx) continue
                val expDraft = expenseDrafts[eIdx]
                if (expDraft.isDuplicate || expDraft.expense.amountMinor != credit.amountMinor) continue
                val expDate = parseIso(expDraft.expense.date) ?: continue
                val diffDays = abs(ChronoUnit.DAYS.between(expDate, creditDate))
                if (diffDays > TRANSFER_PAIR_MAX_DAYS) continue
                val expHasCue = TRANSFER_KEYWORD_REGEX.containsMatchIn(expDraft.expense.note)
                if (!creditHasCue && !expHasCue) continue

                pairedCreditIdx += cIdx
                pairedExpenseIdx += eIdx
                creditDrafts[cIdx] = credit.copy(
                    classification = CreditClassification.PERSONAL_TRANSFER,
                    pairReason = "Matches outgoing transfer (${expDraft.expense.date})",
                )
                expenseDrafts[eIdx] = expDraft.copy(
                    included = false,
                    pairReason = "Matches incoming transfer (${credit.date})",
                )
                pairedTransfers++
                break
            }
        }

        // Pair refunds against matching expense (current statement or existing history) within 0..30 days
        var pairedRefunds = 0
        val allCandidateExpenses = expenseDrafts.map { it.expense } + existingExpenses
        for (cIdx in creditDrafts.indices) {
            val credit = creditDrafts[cIdx]
            if (credit.isDuplicate || cIdx in pairedCreditIdx) continue
            val looksLikeRefund = credit.classification == CreditClassification.REFUND ||
                REFUND_KEYWORD_REGEX.containsMatchIn(credit.description)
            if (!looksLikeRefund) continue
            val creditDate = parseIso(credit.date) ?: continue

            val matchedExpense = allCandidateExpenses.firstOrNull { exp ->
                if (exp.amountMinor != credit.amountMinor) return@firstOrNull false
                val expDate = parseIso(exp.date) ?: return@firstOrNull false
                val daysAfter = ChronoUnit.DAYS.between(expDate, creditDate)
                daysAfter in 0L..REFUND_PAIR_MAX_DAYS
            }
            if (matchedExpense != null) {
                pairedCreditIdx += cIdx
                creditDrafts[cIdx] = credit.copy(
                    classification = CreditClassification.REFUND,
                    pairReason = "Matches expense on ${matchedExpense.date}",
                )
                pairedRefunds++
            }
        }

        // Sort deposits newest month first, then newest date first
        val sortedCredits = creditDrafts.sortedWith(
            compareByDescending<StatementCreditDraft> { monthKeyOf(it.date) }
                .thenByDescending { it.date }
        )

        return AnalyzedStatementDrafts(
            expenseDrafts = expenseDrafts,
            creditDrafts = sortedCredits,
            duplicateExpenseCount = expenseDrafts.count { it.isDuplicate },
            duplicateCreditCount = sortedCredits.count { it.isDuplicate },
            pairedTransferCount = pairedTransfers,
            pairedRefundCount = pairedRefunds,
        )
    }

    private fun parseIso(value: String): LocalDate? =
        runCatching { LocalDate.parse(value.take(10)) }.getOrNull()
}

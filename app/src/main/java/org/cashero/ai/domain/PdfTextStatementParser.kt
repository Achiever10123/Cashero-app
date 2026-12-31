package org.cashero.ai.domain

import java.time.LocalDate
import java.time.Month
import kotlin.math.abs

data class LocalPdfParseResult(
    val expenses: List<Expense>,
    val credits: List<StatementCreditRow>,
    val uncertainExpenseIds: Set<String>,
    val dateLineCount: Int,
    val parsedLineCount: Int,
    val isConfident: Boolean,
    val isLikelyNonTransactionPage: Boolean,
)

data class StatementReportedTotals(
    val totalDebitsMinor: Long? = null,
    val totalCreditsMinor: Long? = null,
)

/**
 * Fast, pure-Kotlin parser for selectable text extracted from digital bank statement PDFs.
 * Used as Tier 1 of the hybrid import pipeline before falling back to text-only AI (Tier 2)
 * or image-based AI (Tier 3).
 */
object PdfTextStatementParser {

    private const val MIN_USABLE_NON_WS_CHARS = 50
    private const val MIN_USABLE_ALNUM_CHARS = 20
    private const val MIN_PRINTABLE_RATIO = 0.78
    private const val MAX_REPLACEMENT_RATIO = 0.02
    private const val CONFIDENCE_RATIO = 0.80
    private const val MAX_CONTINUATION_LINES = 3
    private const val MAX_LINE_LEN = 1200

    private val MONTH_MAP = mapOf(
        "jan" to Month.JANUARY, "january" to Month.JANUARY,
        "feb" to Month.FEBRUARY, "february" to Month.FEBRUARY,
        "mar" to Month.MARCH, "march" to Month.MARCH,
        "apr" to Month.APRIL, "april" to Month.APRIL,
        "may" to Month.MAY,
        "jun" to Month.JUNE, "june" to Month.JUNE,
        "jul" to Month.JULY, "july" to Month.JULY,
        "aug" to Month.AUGUST, "august" to Month.AUGUST,
        "sep" to Month.SEPTEMBER, "sept" to Month.SEPTEMBER, "september" to Month.SEPTEMBER,
        "oct" to Month.OCTOBER, "october" to Month.OCTOBER,
        "nov" to Month.NOVEMBER, "november" to Month.NOVEMBER,
        "dec" to Month.DECEMBER, "december" to Month.DECEMBER,
    )

    private val LEADING_DATE_REGEX = Regex(
        """^\s*(?:\d{1,3}\s+)?(""" +
            """\d{4}[-/.]\d{1,2}[-/.]\d{1,2}""" +
            """|\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}""" +
            """|\d{1,2}[\s\-/]+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*[\s,\-/]*\d{2,4}""" +
            """|\d{1,2}(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)\d{2,4}""" +
            """|(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*[\s\-/]+\d{1,2},?[\s\-/]+\d{2,4}""" +
            """)(?=\s|$)""",
        RegexOption.IGNORE_CASE,
    )

    private val NAMED_DAY_FIRST_REGEX = Regex(
        """^(\d{1,2})[\s\-/]*([a-z]{3,9})[\s,\-/]*(\d{2,4})$""",
        RegexOption.IGNORE_CASE,
    )

    private val NAMED_MONTH_FIRST_REGEX = Regex(
        """^([a-z]{3,9})[\s\-/]+(\d{1,2}),?[\s\-/]+(\d{2,4})$""",
        RegexOption.IGNORE_CASE,
    )

    private val AMOUNT_TOKEN_REGEX = Regex(
        """(?<![A-Za-z0-9/.\-])(""" +
            """[+\-(]?""" +
            """(?:[₦$£€₹¥]|NGN|USD|GBP|EUR|CAD|AUD|INR|JPY|GHS|KES|ZAR)?\s*""" +
            """(?:\d{1,3}(?:,\d{3})+\.\d{2}|\d{1,3}(?:\.\d{3})+,\d{2}|\d+\.\d{2}|\d+,\d{2}|\d{1,3}(?:,\d{3})+)""" +
            """\)?\s*(?:DR|CR)?""" +
            """)(?![A-Za-z0-9])""",
        RegexOption.IGNORE_CASE,
    )

    private val CURRENCY_INT_TOKEN_REGEX = Regex(
        """(?<![A-Za-z0-9/.\-])([+\-(]?(?:[₦$£€₹¥]|NGN|USD|GBP|EUR|CAD|AUD|INR|JPY)\s*\d[\d,]*\)?\s*(?:DR|CR)?)(?![A-Za-z0-9])""",
        RegexOption.IGNORE_CASE,
    )

    private val METADATA_LINE_REGEX = Regex(
        """\b(statement\s+date|statement\s+period|period\s*:|date\s+printed|printed\s+on|generated\s+on|date\s+generated|as\s+of\b|due\s+date|issue\s+date|account\s+opened|from\s+\d|date\s+range|page\s+\d+\s+of\s+\d+)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val SKIP_BLOCK_REGEX = Regex(
        """\b(opening\s+balance|closing\s+balance|beginning\s+balance|ending\s+balance|brought\s+forward|carried\s+forward|balance\s+b/?f|balance\s+c/?f|total\s+debits?|total\s+credits?|total\s+withdrawals?|total\s+deposits?|total\s+inflow|total\s+outflow|total\s+money|summary\s+of\s+account|available\s+balance|ledger\s+balance|cleared\s+balance|account\s+number|account\s+name|sort\s+code|routing\s+number|iban|swift|bic|customer\s+copy|this\s+is\s+a\s+computer|disclaimer|terms\s+and\s+conditions|end\s+of\s+statement|page\s+\d+)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val TABLE_HEADER_REGEX = Regex(
        """\b(date|description|narration|particulars|details|debit|credit|withdrawal|deposit|money\s+out|money\s+in|balance|amount)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val DEBIT_HEADER_REGEX = Regex("""\b(debit|debits|withdrawal|withdrawals|money\s+out|paid\s+out|dr)\b""", RegexOption.IGNORE_CASE)
    private val CREDIT_HEADER_REGEX = Regex("""\b(credit|credits|deposit|deposits|money\s+in|paid\s+in|cr)\b""", RegexOption.IGNORE_CASE)
    private val BALANCE_HEADER_REGEX = Regex("""\b(balance|bal\.?)\b""", RegexOption.IGNORE_CASE)

    private val CREDIT_DESC_REGEX = Regex(
        """\b(credit|cr\b|deposit|dep\b|salary|payroll|wage|refund|reversal|cashback|chargeback|inflow|received\s+from|direct\s+dep|interest\s+paid|dividend|payout|settlement)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val DEBIT_DESC_REGEX = Regex(
        """\b(debit|dr\b|withdrawal|pos\b|atm\b|purchase|web\s+pay|fee|charge|commission|sms\s+alert|stamp\s+duty|vat\b|card\s+payment|transfer\s+to|trf\s+to|autopay|bill\s+pay|airtime|data\s+bundle)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val DEBIT_LABEL_REGEX = Regex(
        """\b(total\s+(?:debits?|withdrawals?|money\s+out|outflows?|paid\s+out)|debit\s+total)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val CREDIT_LABEL_REGEX = Regex(
        """\b(total\s+(?:credits?|deposits?|lodgements?|money\s+in|inflows?|paid\s+in)|credit\s+total)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_DR_CR_REGEX = Regex("""\b(?:DR|CR)\b\s*$""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    private data class ColumnHints(
        val debitBeforeCredit: Boolean = true,
        val hasDebitCreditCols: Boolean = false,
        val hasBalanceCol: Boolean = false,
    )

    private data class ParsedAmountToken(
        val start: Int,
        val end: Int,
        val raw: String,
        val minorAbs: Long,
        val explicitIsCredit: Boolean?,
    )

    private data class TxBlock(
        val dateIso: String,
        val lines: MutableList<String>,
    )

    /**
     * Returns true when extracted PDF page text looks like real selectable text
     * (not a scanned image, blank page, or garbled custom font encoding).
     */
    fun isUsableExtractedText(text: String): Boolean {
        if (text.isBlank()) return false
        var nonWs = 0
        var printable = 0
        var alnum = 0
        var replacement = 0
        for (ch in text) {
            if (ch == '\uFFFD') {
                nonWs++
                replacement++
                continue
            }
            if (ch.isWhitespace()) continue
            nonWs++
            val isPrintable = ch.code in 0x20..0x7E ||
                ch in "₦£€₹¥¢\u2014\u2013·•’‘“”…" ||
                ch.isLetterOrDigit()
            if (isPrintable) printable++
            if (ch.isLetterOrDigit()) alnum++
        }
        if (nonWs < MIN_USABLE_NON_WS_CHARS || alnum < MIN_USABLE_ALNUM_CHARS) return false
        if (replacement.toDouble() / nonWs.toDouble() > MAX_REPLACEMENT_RATIO) return false
        return printable.toDouble() / nonWs.toDouble() >= MIN_PRINTABLE_RATIO
    }

    /**
     * Parses a single page of extracted digital PDF text into debit/credit rows and reports
     * whether the local extraction is confident enough to skip AI for this page.
     */
    fun parseExtractedPageText(
        text: String,
        defaultCurrency: String,
    ): LocalPdfParseResult {
        val rawLines = text
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .map { it.trim().take(MAX_LINE_LEN) }
            .filter { it.isNotBlank() }
            .toList()

        val hints = detectColumnHints(rawLines)
        var previousBalanceMinor = findOpeningBalance(rawLines, defaultCurrency)

        val blocks = mutableListOf<TxBlock>()
        var dateLineCount = 0
        var skippedDateLines = 0
        var sawAmountOutsideBlocks = false

        var i = 0
        while (i < rawLines.size) {
            val line = rawLines[i]
            val lower = line.lowercase()

            if (isMetadataOrHeaderLine(line, lower)) {
                i++
                continue
            }
            if (SKIP_BLOCK_REGEX.containsMatchIn(lower)) {
                val bal = extractAmountTokens(line, defaultCurrency).lastOrNull()?.minorAbs
                if (bal != null && (lower.contains("opening balance") || lower.contains("brought forward") || lower.contains("balance b/f"))) {
                    previousBalanceMinor = bal
                }
                if (LEADING_DATE_REGEX.find(line) != null) skippedDateLines++
                i++
                continue
            }

            val leadingDate = matchLeadingDate(line)
            if (leadingDate != null) {
                dateLineCount++
                val block = TxBlock(
                    dateIso = leadingDate.first,
                    lines = mutableListOf(leadingDate.second),
                )
                var j = i + 1
                var cont = 0
                while (j < rawLines.size && cont < MAX_CONTINUATION_LINES) {
                    val nextLine = rawLines[j]
                    val nextLower = nextLine.lowercase()
                    if (matchLeadingDate(nextLine) != null) break
                    if (isMetadataOrHeaderLine(nextLine, nextLower)) break
                    if (SKIP_BLOCK_REGEX.containsMatchIn(nextLower)) break
                    block.lines += nextLine
                    j++
                    cont++
                }
                blocks += block
                i = j
            } else {
                if (extractAmountTokens(line, defaultCurrency).isNotEmpty()) {
                    sawAmountOutsideBlocks = true
                }
                i++
            }
        }

        val expenses = mutableListOf<Expense>()
        val credits = mutableListOf<StatementCreditRow>()
        val uncertainIds = mutableSetOf<String>()
        var parsedLineCount = 0

        for (block in blocks) {
            val joined = block.lines.joinToString(" ").replace(MULTI_SPACE_REGEX, " ").trim()
            if (joined.isBlank()) continue
            val lowerJoined = joined.lowercase()
            if (SKIP_BLOCK_REGEX.containsMatchIn(lowerJoined) &&
                !DEBIT_DESC_REGEX.containsMatchIn(lowerJoined) &&
                !CREDIT_DESC_REGEX.containsMatchIn(lowerJoined)
            ) {
                dateLineCount = (dateLineCount - 1).coerceAtLeast(0)
                continue
            }

            val tokens = extractAmountTokens(joined, defaultCurrency)
            if (tokens.isEmpty()) continue

            val resolution = resolveTransactionFromTokens(
                tokens = tokens,
                description = joined,
                hints = hints,
                previousBalanceMinor = previousBalanceMinor,
            ) ?: continue

            if (resolution.newBalanceMinor != null) {
                previousBalanceMinor = resolution.newBalanceMinor
            }
            if (resolution.amountMinor <= 0L) continue

            val cleanDesc = cleanDescription(joined, tokens)
            if (resolution.isCredit) {
                val suggested = CsvAndBackupUtils.suggestCreditClassification(cleanDesc, "credit")
                val source = CsvAndBackupUtils.suggestCreditSourceName(cleanDesc)
                credits += StatementCreditRow(
                    id = FinanceEngine.newId(),
                    date = block.dateIso,
                    amountMinor = resolution.amountMinor,
                    description = cleanDesc.ifBlank { "Incoming deposit" },
                    wallet = WalletType.BANK.label,
                    suggestedClassification = suggested,
                    suggestedSourceName = source,
                )
            } else {
                val category = ExpenseCategory.fromLabel(IntelligenceEngine.inferCategory(cleanDesc)).label
                val expId = FinanceEngine.newId()
                if (category == ExpenseCategory.OTHER.label) uncertainIds += expId
                expenses += Expense(
                    id = expId,
                    amountMinor = resolution.amountMinor,
                    currency = defaultCurrency,
                    category = category,
                    date = block.dateIso,
                    note = cleanDesc.ifBlank { "Bank transaction" },
                    wallet = WalletType.BANK.label,
                )
            }
            parsedLineCount++
        }

        val isLikelyNonTx = dateLineCount == 0 && !sawAmountOutsideBlocks && skippedDateLines == 0
        val isConfident = when {
            parsedLineCount >= 1 && dateLineCount > 0 -> {
                (parsedLineCount.toDouble() / dateLineCount.toDouble()) >= CONFIDENCE_RATIO
            }
            else -> false
        }

        return LocalPdfParseResult(
            expenses = expenses,
            credits = credits,
            uncertainExpenseIds = uncertainIds,
            dateLineCount = dateLineCount,
            parsedLineCount = parsedLineCount,
            isConfident = isConfident,
            isLikelyNonTransactionPage = isLikelyNonTx,
        )
    }

    /**
     * Scans extracted statement text (summary/first/last pages) for explicitly printed
     * Total Debits / Total Withdrawals / Total Money Out and Total Credits / Total Deposits / Total Money In.
     */
    fun extractStatementTotals(
        pagesText: List<String>,
        currency: String,
    ): StatementReportedTotals {
        var totalDebits: Long? = null
        var totalCredits: Long? = null
        for (page in pagesText) {
            for (rawLine in page.lineSequence()) {
                val line = rawLine.trim()
                if (line.isBlank()) continue
                val dMatch = DEBIT_LABEL_REGEX.find(line)
                val cMatch = CREDIT_LABEL_REGEX.find(line)
                if (dMatch == null && cMatch == null) continue

                if (dMatch != null && cMatch != null) {
                    val afterD = line.substring(dMatch.range.last + 1, if (cMatch.range.first > dMatch.range.last) cMatch.range.first else line.length)
                    val afterC = line.substring(cMatch.range.last + 1, if (dMatch.range.first > cMatch.range.last) dMatch.range.first else line.length)
                    if (totalDebits == null) {
                        totalDebits = extractAmountTokens(afterD, currency).firstOrNull()?.minorAbs
                    }
                    if (totalCredits == null) {
                        totalCredits = extractAmountTokens(afterC, currency).firstOrNull()?.minorAbs
                    }
                } else if (dMatch != null && totalDebits == null) {
                    totalDebits = extractAmountTokens(line.substring(dMatch.range.last + 1), currency).firstOrNull()?.minorAbs
                } else if (cMatch != null && totalCredits == null) {
                    totalCredits = extractAmountTokens(line.substring(cMatch.range.last + 1), currency).firstOrNull()?.minorAbs
                }
                if (totalDebits != null && totalCredits != null) break
            }
            if (totalDebits != null && totalCredits != null) break
        }
        return StatementReportedTotals(totalDebitsMinor = totalDebits, totalCreditsMinor = totalCredits)
    }

    /**
     * Splits raw page text on newline boundaries so Text-AI fallback chunks stay compact
     * and avoid hitting MAX_TOKENS on dense pages.
     */
    fun splitTextForAi(text: String, maxChars: Int = 5_500): List<String> {
        val safeMax = maxChars.coerceAtLeast(500)
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.length <= safeMax) return listOf(trimmed)

        val lines = trimmed.replace("\r\n", "\n").split('\n')
        val out = mutableListOf<String>()
        val current = StringBuilder()

        for (line in lines) {
            if (line.length > safeMax) {
                if (current.isNotEmpty()) {
                    out += current.toString().trim()
                    current.clear()
                }
                var pos = 0
                while (pos < line.length) {
                    val end = (pos + safeMax).coerceAtMost(line.length)
                    out += line.substring(pos, end).trim()
                    pos = end
                }
                continue
            }
            val projected = if (current.isEmpty()) line.length else current.length + 1 + line.length
            if (projected > safeMax && current.isNotEmpty()) {
                out += current.toString().trim()
                current.clear()
            }
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
        if (current.isNotEmpty()) {
            out += current.toString().trim()
        }
        return out.filter { it.isNotBlank() }
    }

    /**
     * Splits a chunk of text cleanly into two halves on a newline boundary (for MAX_TOKENS retry).
     */
    fun splitTextInHalf(text: String): Pair<String, String>? {
        val lines = text.trim().replace("\r\n", "\n").split('\n').filter { it.isNotBlank() }
        if (lines.size < 2) {
            if (text.length < 400) return null
            val mid = text.length / 2
            return text.substring(0, mid).trim() to text.substring(mid).trim()
        }
        val mid = lines.size / 2
        val first = lines.subList(0, mid).joinToString("\n").trim()
        val second = lines.subList(mid, lines.size).joinToString("\n").trim()
        if (first.isBlank() || second.isBlank()) return null
        return first to second
    }

    private fun detectColumnHints(lines: List<String>): ColumnHints {
        for (line in lines.take(40)) {
            val lower = line.lowercase()
            val headerHits = TABLE_HEADER_REGEX.findAll(lower).count()
            if (headerHits >= 2) {
                val debitMatch = DEBIT_HEADER_REGEX.find(lower)
                val creditMatch = CREDIT_HEADER_REGEX.find(lower)
                val balanceMatch = BALANCE_HEADER_REGEX.find(lower)
                val hasBoth = debitMatch != null && creditMatch != null
                val debitBeforeCredit = if (hasBoth) {
                    debitMatch.range.first <= creditMatch.range.first
                } else {
                    true
                }
                return ColumnHints(
                    debitBeforeCredit = debitBeforeCredit,
                    hasDebitCreditCols = hasBoth,
                    hasBalanceCol = balanceMatch != null,
                )
            }
        }
        return ColumnHints()
    }

    private fun findOpeningBalance(lines: List<String>, currency: String): Long? {
        for (line in lines) {
            val lower = line.lowercase()
            if (lower.contains("opening balance") || lower.contains("beginning balance") ||
                lower.contains("brought forward") || lower.contains("balance b/f")
            ) {
                val amt = extractAmountTokens(line, currency).lastOrNull()?.minorAbs
                if (amt != null) return amt
            }
        }
        return null
    }

    private fun isMetadataOrHeaderLine(line: String, lower: String): Boolean {
        if (METADATA_LINE_REGEX.containsMatchIn(lower)) return true
        if (TABLE_HEADER_REGEX.findAll(lower).count() >= 3 &&
            extractAmountTokens(line, "USD").isEmpty()
        ) {
            return true
        }
        return false
    }

    private fun matchLeadingDate(line: String): Pair<String, String>? {
        val firstMatch = LEADING_DATE_REGEX.find(line) ?: return null
        val firstIso = parsePdfDate(firstMatch.groupValues[1]) ?: return null
        var rest = line.substring(firstMatch.range.last + 1).trimStart()
        // Many bank statements print Transaction Date + Value Date side by side.
        val secondMatch = LEADING_DATE_REGEX.find(rest)
        if (secondMatch != null && parsePdfDate(secondMatch.groupValues[1]) != null) {
            rest = rest.substring(secondMatch.range.last + 1).trimStart()
        }
        return firstIso to rest
    }

    private fun parsePdfDate(raw: String): String? {
        val trimmed = raw.trim().replace(WHITESPACE_REGEX, " ")
        CsvAndBackupUtils.parseFlexibleDate(trimmed)?.let { return it }

        val dFirst = NAMED_DAY_FIRST_REGEX.find(trimmed)
        if (dFirst != null) {
            val day = dFirst.groupValues[1].toIntOrNull() ?: return null
            val month = MONTH_MAP[dFirst.groupValues[2].lowercase()] ?: return null
            val year = expandYear(dFirst.groupValues[3].toIntOrNull() ?: return null)
            return runCatching { LocalDate.of(year, month, day).toString() }.getOrNull()
        }

        val mFirst = NAMED_MONTH_FIRST_REGEX.find(trimmed)
        if (mFirst != null) {
            val month = MONTH_MAP[mFirst.groupValues[1].lowercase()] ?: return null
            val day = mFirst.groupValues[2].toIntOrNull() ?: return null
            val year = expandYear(mFirst.groupValues[3].toIntOrNull() ?: return null)
            return runCatching { LocalDate.of(year, month, day).toString() }.getOrNull()
        }

        return null
    }

    private fun expandYear(rawYear: Int): Int =
        if (rawYear < 100) rawYear + if (rawYear >= 70) 1900 else 2000 else rawYear

    private fun extractAmountTokens(line: String, currency: String): List<ParsedAmountToken> {
        val matches = mutableListOf<ParsedAmountToken>()
        val usedRanges = mutableListOf<IntRange>()

        fun addMatch(match: MatchResult) {
            val r = match.range
            if (usedRanges.any { r.first <= it.last && r.last >= it.first }) return
            val raw = match.groupValues[1].trim()
            val explicitCredit = detectExplicitSignOrMarker(raw)
            val minor = CsvAndBackupUtils.parseFlexibleAmount(raw, currency) ?: return
            usedRanges += r
            matches += ParsedAmountToken(
                start = r.first,
                end = r.last + 1,
                raw = raw,
                minorAbs = abs(minor),
                explicitIsCredit = explicitCredit,
            )
        }

        AMOUNT_TOKEN_REGEX.findAll(line).forEach(::addMatch)
        if (matches.isEmpty() || SupportedCurrency.fromCode(currency).fractionDigits == 0) {
            CURRENCY_INT_TOKEN_REGEX.findAll(line).forEach(::addMatch)
        }
        return matches.sortedBy { it.start }
    }

    private fun detectExplicitSignOrMarker(raw: String): Boolean? {
        val upper = raw.uppercase()
        return when {
            upper.endsWith("CR") -> true
            upper.endsWith("DR") -> false
            upper.startsWith("(") && upper.endsWith(")") -> false
            upper.startsWith("-") -> false
            upper.startsWith("+") -> true
            else -> null
        }
    }

    private data class ResolvedTx(
        val amountMinor: Long,
        val isCredit: Boolean,
        val newBalanceMinor: Long?,
    )

    private fun resolveTransactionFromTokens(
        tokens: List<ParsedAmountToken>,
        description: String,
        hints: ColumnHints,
        previousBalanceMinor: Long?,
    ): ResolvedTx? {
        if (tokens.isEmpty()) return null
        val lowerDesc = description.lowercase()

        if (tokens.size >= 3) {
            val balanceTok = tokens.last()
            val col1 = tokens[tokens.size - 3]
            val col2 = tokens[tokens.size - 2]
            val txTok: ParsedAmountToken
            val isCreditByCol: Boolean?
            when {
                col1.minorAbs == 0L && col2.minorAbs > 0L -> {
                    txTok = col2
                    isCreditByCol = hints.debitBeforeCredit
                }
                col2.minorAbs == 0L && col1.minorAbs > 0L -> {
                    txTok = col1
                    isCreditByCol = !hints.debitBeforeCredit
                }
                else -> {
                    txTok = if (col2.minorAbs > 0L) col2 else col1
                    isCreditByCol = null
                }
            }
            val isCredit = determineDirection(
                txTok = txTok,
                colHint = isCreditByCol,
                previousBalance = previousBalanceMinor,
                currentBalance = balanceTok.minorAbs,
                lowerDesc = lowerDesc,
            )
            return ResolvedTx(txTok.minorAbs, isCredit, balanceTok.minorAbs)
        }

        if (tokens.size == 2) {
            val first = tokens[0]
            val second = tokens[1]
            // Case: Debit | Credit columns with no balance column and one column is 0.00
            if (!hints.hasBalanceCol && hints.hasDebitCreditCols &&
                ((first.minorAbs == 0L) xor (second.minorAbs == 0L))
            ) {
                val txTok = if (first.minorAbs > 0L) first else second
                val colHint = if (first.minorAbs > 0L) !hints.debitBeforeCredit else hints.debitBeforeCredit
                val isCredit = determineDirection(txTok, colHint, null, null, lowerDesc)
                return ResolvedTx(txTok.minorAbs, isCredit, null)
            }
            // Standard bank layout: Amount | Running Balance
            val txTok = first
            val balTok = second
            val isCredit = determineDirection(
                txTok = txTok,
                colHint = null,
                previousBalance = previousBalanceMinor,
                currentBalance = balTok.minorAbs,
                lowerDesc = lowerDesc,
            )
            return ResolvedTx(txTok.minorAbs, isCredit, balTok.minorAbs)
        }

        // Single numeric token on the row
        val only = tokens.first()
        val isCredit = determineDirection(only, null, null, null, lowerDesc)
        return ResolvedTx(only.minorAbs, isCredit, null)
    }

    private fun determineDirection(
        txTok: ParsedAmountToken,
        colHint: Boolean?,
        previousBalance: Long?,
        currentBalance: Long?,
        lowerDesc: String,
    ): Boolean {
        txTok.explicitIsCredit?.let { return it }

        if (previousBalance != null && currentBalance != null) {
            val delta = currentBalance - previousBalance
            if (delta != 0L && abs(abs(delta) - txTok.minorAbs) <= 2L) {
                return delta > 0L
            }
        }

        if (colHint != null) return colHint

        val hasCreditKw = CREDIT_DESC_REGEX.containsMatchIn(lowerDesc)
        val hasDebitKw = DEBIT_DESC_REGEX.containsMatchIn(lowerDesc)
        if (hasCreditKw && !hasDebitKw) return true
        if (hasDebitKw && !hasCreditKw) return false

        // Default bank statement rows without explicit CR markers are outgoing expenses.
        return false
    }

    private fun cleanDescription(joined: String, tokens: List<ParsedAmountToken>): String {
        val sb = StringBuilder(joined)
        for (tok in tokens.sortedByDescending { it.start }) {
            val safeStart = tok.start.coerceIn(0, sb.length)
            val safeEnd = tok.end.coerceIn(safeStart, sb.length)
            sb.replace(safeStart, safeEnd, " ")
        }
        return sb.toString()
            .replace(TRAILING_DR_CR_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .trim('-', '|', ',', ';', ':')
            .take(300)
    }
}

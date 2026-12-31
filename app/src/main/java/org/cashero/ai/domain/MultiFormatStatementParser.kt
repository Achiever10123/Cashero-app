package org.cashero.ai.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.time.LocalDate
import java.util.zip.ZipException
import java.util.zip.ZipFile
import kotlin.math.abs

object MultiFormatStatementParser {
    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val OLE2_MAGIC = byteArrayOf(
        0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
        0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(),
    )

    private val PDF_MAGIC = byteArrayOf('%'.code.toByte(), 'P'.code.toByte(), 'D'.code.toByte(), 'F'.code.toByte())
    private val ZIP_MAGIC = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 0x03, 0x04)
    private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())
    private val JPEG_MAGIC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val CREDIT_TYPE_REGEX = Regex("^(credit|deposit|refund|income|inflow|cr)$")
    private val DEBIT_TYPE_REGEX = Regex("^(debit|withdrawal|expense|outflow|dr|payment|purchase)$")
    private val DELIM_SPLIT_REGEX = Regex("[,;|]")

    const val LEGACY_XLS_GUIDANCE =
        "Legacy binary .xls spreadsheets are not supported directly. Please re-export the file as .xlsx or .csv and import it again."

    fun detectFormat(
        fileName: String,
        mimeType: String,
        headerBytes: ByteArray = ByteArray(0),
    ): StatementFileFormat {
        val ext = fileName.substringAfterLast('.', "").trim().lowercase()
        val mime = mimeType.trim().lowercase()

        if (headerStartsWith(headerBytes, PDF_MAGIC) || mime == "application/pdf" || ext == "pdf") {
            return StatementFileFormat.PDF
        }
        if (headerStartsWith(headerBytes, PNG_MAGIC) ||
            headerStartsWith(headerBytes, JPEG_MAGIC) ||
            mime.startsWith("image/") ||
            ext in setOf("jpg", "jpeg", "png", "webp")
        ) {
            return StatementFileFormat.IMAGES
        }
        if (headerStartsWith(headerBytes, OLE2_MAGIC) ||
            mime == "application/vnd.ms-excel" && ext != "csv" && ext != "xlsx" ||
            ext == "xls"
        ) {
            return StatementFileFormat.LEGACY_XLS
        }
        if (ext == "xlsx" ||
            mime == "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ||
            (headerStartsWith(headerBytes, ZIP_MAGIC) && (ext == "xlsx" || mime.contains("spreadsheet")))
        ) {
            return StatementFileFormat.XLSX
        }
        if (ext == "ofx" || mime.contains("ofx")) return StatementFileFormat.OFX
        if (ext == "qfx" || mime.contains("qfx")) return StatementFileFormat.QFX

        val headerText = headerBytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trimStart()
        if (headerText.contains("OFXHEADER:", ignoreCase = true) ||
            headerText.contains("<OFX>", ignoreCase = true)
        ) {
            return if (ext == "qfx") StatementFileFormat.QFX else StatementFileFormat.OFX
        }
        if (ext == "json" || mime == "application/json" || headerText.startsWith("{") || headerText.startsWith("[")) {
            return StatementFileFormat.JSON
        }
        if (ext == "tsv" || mime == "text/tab-separated-values") return StatementFileFormat.TSV
        if (ext == "csv" || mime == "text/csv" || mime == "text/comma-separated-values") return StatementFileFormat.CSV
        if (ext == "txt" || mime == "text/plain") return StatementFileFormat.TXT
        return StatementFileFormat.UNKNOWN
    }

    fun looksLikeCasheroBackup(rawJson: String): Boolean {
        val sample = rawJson.removePrefix("\uFEFF").trimStart()
        if (!sample.startsWith("{")) return false
        val root = runCatching { jsonParser.parseToJsonElement(sample) as? JsonObject }.getOrNull()
            ?: return false
        val hasSchemaMarker = root.containsKey("moneySchemaVersion") ||
            root.containsKey("businessProfile") ||
            root.containsKey("categoryBudgets") ||
            root.containsKey("monthlyBudgetMinor") ||
            root.containsKey("monthlyBudget")
        val hasCollections = listOf(
            "expenses", "payouts", "goals", "debts", "recurring",
            "clients", "invoices", "incomeStreams", "incomeRecords", "fundTransactions",
        ).any { root[it] is JsonArray }
        val hasBackupMeta = root.containsKey("currency") && root.containsKey("profile") && hasCollections
        return (hasSchemaMarker && hasCollections) || hasBackupMeta
    }

    fun parseFile(
        file: File,
        format: StatementFileFormat,
        accountCurrency: String,
    ): CsvImportResult {
        if (!file.exists() || file.length() <= 0L) {
            return CsvImportResult(emptyList(), listOf("The selected file is empty or unreadable."), 0)
        }
        if (file.length() > StatementImportLimits.MAX_FILE_BYTES) {
            return CsvImportResult(
                emptyList(),
                listOf("File exceeds 75 MB. Export a shorter date range and try again."),
                0,
            )
        }
        return when (format) {
            StatementFileFormat.LEGACY_XLS -> CsvImportResult(
                emptyList(),
                listOf(LEGACY_XLS_GUIDANCE),
                0,
            )
            StatementFileFormat.CSV,
            StatementFileFormat.TSV,
            StatementFileFormat.TXT -> parseDelimitedStream(
                input = file.inputStream(),
                accountCurrency = accountCurrency,
                forcedDelimiter = if (format == StatementFileFormat.TSV) '\t' else null,
            )
            StatementFileFormat.JSON -> parseJsonTransactions(
                raw = file.readText(Charsets.UTF_8),
                accountCurrency = accountCurrency,
            )
            StatementFileFormat.OFX,
            StatementFileFormat.QFX -> parseOfxOrQfx(
                raw = file.readText(Charsets.UTF_8),
                accountCurrency = accountCurrency,
            )
            StatementFileFormat.XLSX -> parseXlsxFile(file, accountCurrency)
            else -> CsvImportResult(
                emptyList(),
                listOf("Unsupported file format: ${format.label}."),
                0,
            )
        }
    }

    fun parseDelimitedStream(
        input: InputStream,
        accountCurrency: String,
        forcedDelimiter: Char? = null,
    ): CsvImportResult {
        val rawLines = mutableListOf<String>()
        var delimiter: Char? = forcedDelimiter
        input.bufferedReader(Charsets.UTF_8).use { reader ->
            var firstLine = true
            while (rawLines.size <= StatementImportLimits.MAX_STRUCTURED_ROWS) {
                val rawLine = reader.readLine() ?: break
                val line = if (firstLine) {
                    firstLine = false
                    rawLine.removePrefix("\uFEFF")
                } else {
                    rawLine
                }
                if (line.isBlank()) continue
                if (delimiter == null && rawLines.size < 10) {
                    detectDelimiterOrNull(line)?.let { delimiter = it }
                }
                rawLines += line
            }
        }
        val finalDelimiter = delimiter ?: ','
        val rows = rawLines.map { CsvAndBackupUtils.parseCsvLine(it, finalDelimiter) }
        return parseTabularRows(rows, accountCurrency, sourceName = "statement")
    }

    fun parseDelimitedText(
        text: String,
        accountCurrency: String,
        forcedDelimiter: Char? = null,
    ): CsvImportResult = parseDelimitedStream(
        input = text.byteInputStream(Charsets.UTF_8),
        accountCurrency = accountCurrency,
        forcedDelimiter = forcedDelimiter,
    )

    private fun detectDelimiterOrNull(line: String): Char? {
        val candidates = listOf(',', '\t', ';', '|')
        val best = candidates.maxByOrNull { delim -> line.count { it == delim } } ?: return null
        return if (line.count { it == best } > 0) best else null
    }

    internal fun detectDelimiter(headerLine: String): Char = detectDelimiterOrNull(headerLine) ?: ','

    fun parseTabularRows(
        rows: List<List<String>>,
        accountCurrency: String,
        sourceName: String = "spreadsheet",
    ): CsvImportResult {
        if (rows.isEmpty()) {
            return CsvImportResult(emptyList(), listOf("The $sourceName is empty."), 0)
        }
        // Scan up to first 10 non-empty rows to find the actual header row (banks often prepend metadata lines)
        var headerRowIdx = -1
        var colMap: TabularColumns? = null
        val scanLimit = minOf(rows.size, 10)
        for (i in 0 until scanLimit) {
            val candidate = findTabularColumns(rows[i])
            if (candidate != null) {
                headerRowIdx = i
                colMap = candidate
                break
            }
        }
        if (headerRowIdx < 0 || colMap == null) {
            return CsvImportResult(
                emptyList(),
                listOf("Could not find Date and Amount/Debit columns in this $sourceName."),
                0,
            )
        }

        val expenses = mutableListOf<Expense>()
        val credits = mutableListOf<StatementCreditRow>()
        val uncertainIds = mutableSetOf<String>()
        val errors = mutableListOf<String>()
        var ignored = 0

        val dataRows = rows.drop(headerRowIdx + 1).take(StatementImportLimits.MAX_STRUCTURED_ROWS)
        dataRows.forEachIndexed { offset, row ->
            val rowNum = headerRowIdx + offset + 2
            val rawDate = row.getOrNull(colMap.dateIdx)?.trim().orEmpty()
            val parsedDate = parseDateWithExcelSerial(rawDate)
            val note = buildNote(row, colMap)
            val walletRaw = row.getOrNull(colMap.walletIdx)?.trim().orEmpty()
            val wallet = if (walletRaw.isNotBlank()) WalletType.fromLabel(walletRaw).label else "Bank"
            val rowCurr = row.getOrNull(colMap.currencyIdx)?.trim()?.uppercase()?.take(8)
                ?.takeIf { it.length == 3 } ?: accountCurrency
            val type = row.getOrNull(colMap.typeIdx)?.trim()?.lowercase().orEmpty()

            val creditStr = if (colMap.creditIdx >= 0) row.getOrNull(colMap.creditIdx)?.trim().orEmpty() else ""
            val debitStr = if (colMap.debitIdx >= 0) row.getOrNull(colMap.debitIdx)?.trim().orEmpty() else ""
            val amountStr = if (colMap.amountIdx >= 0) row.getOrNull(colMap.amountIdx)?.trim().orEmpty() else ""

            val hasCreditType = CREDIT_TYPE_REGEX.matches(type)
            val hasDebitType = DEBIT_TYPE_REGEX.matches(type)

            val parsedAmountSigned = if (amountStr.isNotBlank()) {
                CsvAndBackupUtils.parseFlexibleAmount(amountStr, rowCurr)
            } else null

            val isCreditRow = when {
                hasCreditType -> true
                hasDebitType -> false
                colMap.debitIdx >= 0 && colMap.creditIdx >= 0 && debitStr.isBlank() && creditStr.isNotBlank() -> true
                colMap.debitIdx < 0 && colMap.creditIdx < 0 && parsedAmountSigned != null && parsedAmountSigned > 0L &&
                    note.lowercase().let { it.contains("deposit") || it.contains("salary") || it.contains("payroll") || it.contains("refund") } -> true
                else -> false
            }

            if (rawDate.isBlank() && debitStr.isBlank() && creditStr.isBlank() && amountStr.isBlank()) {
                return@forEachIndexed
            }

            if (isCreditRow) {
                val rawCredit = when {
                    creditStr.isNotBlank() -> creditStr
                    amountStr.isNotBlank() -> amountStr
                    else -> ""
                }
                val parsedCredit = CsvAndBackupUtils.parseFlexibleAmount(rawCredit, rowCurr)
                if (parsedDate != null && parsedCredit != null && parsedCredit != 0L) {
                    credits += StatementCreditRow(
                        id = FinanceEngine.newId(),
                        date = parsedDate,
                        amountMinor = abs(parsedCredit),
                        description = note.ifBlank { "Incoming transaction" },
                        wallet = wallet,
                        suggestedClassification = CsvAndBackupUtils.suggestCreditClassification(note, type),
                        suggestedSourceName = CsvAndBackupUtils.suggestCreditSourceName(note),
                    )
                    ignored++
                } else {
                    errors += "Row $rowNum: invalid credit date or amount."
                }
                return@forEachIndexed
            }

            val rawDebit = when {
                colMap.debitIdx >= 0 && debitStr.isNotBlank() -> debitStr
                amountStr.isNotBlank() -> amountStr
                else -> ""
            }
            val parsedDebit = CsvAndBackupUtils.parseFlexibleAmount(rawDebit, rowCurr)
            if (parsedDate == null || parsedDebit == null || parsedDebit == 0L) {
                errors += "Row $rowNum: invalid date or amount."
                return@forEachIndexed
            }
            val explicitCategory = row.getOrNull(colMap.catIdx)?.trim()?.takeIf { it.isNotEmpty() }
            val resolvedCategory = explicitCategory
                ?.let { ExpenseCategory.fromLabel(it).label }
                ?: ExpenseCategory.fromLabel(IntelligenceEngine.inferCategory(note)).label
            val tags = row.getOrNull(colMap.tagsIdx)
                ?.split(DELIM_SPLIT_REGEX)
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.take(20)
                ?: emptyList()
            val expId = FinanceEngine.newId()
            if (explicitCategory == null && resolvedCategory == ExpenseCategory.OTHER.label) {
                uncertainIds += expId
            }
            expenses += Expense(
                id = expId,
                amountMinor = abs(parsedDebit),
                currency = rowCurr,
                category = resolvedCategory,
                date = parsedDate,
                note = sanitizeImportedText(note),
                tags = tags,
                wallet = wallet,
            )
        }

        return CsvImportResult(
            expenses = expenses,
            errors = errors,
            ignoredCount = ignored,
            credits = credits,
            uncertainExpenseIds = uncertainIds,
        )
    }

    fun parseJsonTransactions(raw: String, accountCurrency: String): CsvImportResult {
        val cleaned = raw.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) {
            return CsvImportResult(emptyList(), listOf("JSON file is empty."), 0)
        }
        val element = runCatching { jsonParser.parseToJsonElement(cleaned) }.getOrElse {
            return CsvImportResult(emptyList(), listOf("Invalid JSON syntax."), 0)
        }

        val (itemsArray, detectedCurrency) = extractTransactionArray(element, accountCurrency)
            ?: return CsvImportResult(
                emptyList(),
                listOf("No transaction list found in this JSON file."),
                0,
            )

        val expenses = mutableListOf<Expense>()
        val credits = mutableListOf<StatementCreditRow>()
        val uncertainIds = mutableSetOf<String>()
        val errors = mutableListOf<String>()
        var ignored = 0

        itemsArray.take(StatementImportLimits.MAX_STRUCTURED_ROWS).forEachIndexed { idx, el ->
            val obj = el as? JsonObject
            if (obj == null) {
                errors += "Entry ${idx + 1}: expected a transaction object."
                return@forEachIndexed
            }
            val rawDate = obj.firstStr("date", "postedDate", "posted_date", "transactionDate", "transaction_date", "valueDate", "value_date", "bookingDate", "booking_date", "dtPosted", "dt")
            val parsedDate = parseDateWithExcelSerial(rawDate.take(10))
                ?: CsvAndBackupUtils.parseFlexibleDate(rawDate)
            val note = obj.firstStr("description", "note", "merchant", "merchantName", "merchant_name", "name", "memo", "details", "narration", "payee", "title")
                .take(400)
            val rowCurr = obj.firstStr("currency", "curr", "isoCurrencyCode", "currencyCode")
                .trim().uppercase().take(8).takeIf { it.length == 3 } ?: detectedCurrency
            val walletRaw = obj.firstStr("wallet", "account", "accountName", "paymentMethod", "source")
            val wallet = if (walletRaw.isNotBlank()) WalletType.fromLabel(walletRaw).label else "Bank"
            val type = obj.firstStr("type", "transactionType", "transaction_type", "direction", "trnType", "drCr").trim().lowercase()

            val debitMinor = obj.firstMinor("debitMinor", "debit_minor", "debit", "withdrawal", currency = rowCurr)
            val creditMinor = obj.firstMinor("creditMinor", "credit_minor", "credit", "deposit", currency = rowCurr)
            val amountMinorRaw = obj.firstMinor("amountMinor", "amount_minor", "amount", "value", "trnAmt", currency = rowCurr)

            val explicitCredit = CREDIT_TYPE_REGEX.matches(type)
            val explicitDebit = DEBIT_TYPE_REGEX.matches(type)

            val isCredit = when {
                explicitCredit -> true
                explicitDebit -> false
                debitMinor == null && creditMinor != null && creditMinor != 0L -> true
                debitMinor != null && debitMinor != 0L -> false
                amountMinorRaw != null && amountMinorRaw > 0L &&
                    note.lowercase().let { it.contains("salary") || it.contains("payroll") || it.contains("refund") || it.contains("deposit") } -> true
                else -> false
            }

            if (isCredit) {
                val amt = creditMinor ?: amountMinorRaw
                if (parsedDate != null && amt != null && amt != 0L) {
                    credits += StatementCreditRow(
                        id = FinanceEngine.newId(),
                        date = parsedDate,
                        amountMinor = abs(amt),
                        description = sanitizeImportedText(note.ifBlank { "Incoming transaction" }),
                        wallet = wallet,
                        suggestedClassification = CsvAndBackupUtils.suggestCreditClassification(note, type),
                        suggestedSourceName = CsvAndBackupUtils.suggestCreditSourceName(note),
                    )
                    ignored++
                } else {
                    errors += "Entry ${idx + 1}: invalid credit date or amount."
                }
                return@forEachIndexed
            }

            val amt = debitMinor ?: amountMinorRaw
            if (parsedDate == null || amt == null || amt == 0L) {
                errors += "Entry ${idx + 1}: invalid date or amount."
                return@forEachIndexed
            }
            val explicitCategory = obj.firstStr("category", "categoryName", "transactionCategory")
                .trim().takeIf { it.isNotEmpty() }
            val category = explicitCategory
                ?.let { ExpenseCategory.fromLabel(it).label }
                ?: ExpenseCategory.fromLabel(IntelligenceEngine.inferCategory(note)).label
            val expId = FinanceEngine.newId()
            if (explicitCategory == null && category == ExpenseCategory.OTHER.label) {
                uncertainIds += expId
            }
            val tags = (obj["tags"] as? JsonArray)?.mapNotNull {
                (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() }?.take(40)
            }?.take(20) ?: emptyList()

            expenses += Expense(
                id = expId,
                amountMinor = abs(amt),
                currency = rowCurr,
                category = category,
                date = parsedDate,
                note = sanitizeImportedText(note),
                tags = tags,
                wallet = wallet,
            )
        }

        return CsvImportResult(
            expenses = expenses,
            errors = errors,
            ignoredCount = ignored,
            credits = credits,
            uncertainExpenseIds = uncertainIds,
        )
    }

    fun parseOfxOrQfx(raw: String, accountCurrency: String): CsvImportResult {
        val cleaned = raw.removePrefix("\uFEFF")
        val curdef = Regex("<CURDEF>\\s*([A-Za-z]{3})", RegexOption.IGNORE_CASE)
            .find(cleaned)?.groupValues?.getOrNull(1)?.uppercase()
        val resolvedCurrency = curdef ?: accountCurrency

        val blockRegex = Regex("<STMTTRN>(.*?)(?:</STMTTRN>|(?=<STMTTRN>|</BANKTRANLIST>|</CCSTMTTRNRS>|$))", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val blocks = blockRegex.findAll(cleaned).take(StatementImportLimits.MAX_STRUCTURED_ROWS).toList()
        if (blocks.isEmpty()) {
            return CsvImportResult(emptyList(), listOf("No transactions (<STMTTRN>) found in this OFX/QFX file."), 0)
        }

        val expenses = mutableListOf<Expense>()
        val credits = mutableListOf<StatementCreditRow>()
        val uncertainIds = mutableSetOf<String>()
        val errors = mutableListOf<String>()
        var ignored = 0

        blocks.forEachIndexed { idx, match ->
            val body = match.groupValues[1]
            val trnType = extractOfxTag(body, "TRNTYPE").uppercase()
            val dtPostedRaw = extractOfxTag(body, "DTPOSTED")
            val trnAmtRaw = extractOfxTag(body, "TRNAMT")
            val name = extractOfxTag(body, "NAME")
            val memo = extractOfxTag(body, "MEMO")
            val desc = listOf(name, memo).filter { it.isNotBlank() }.distinct().joinToString(" - ").take(400)

            val parsedDate = parseOfxDate(dtPostedRaw)
            val parsedAmount = CsvAndBackupUtils.parseFlexibleAmount(trnAmtRaw, resolvedCurrency)
            if (parsedDate == null || parsedAmount == null || parsedAmount == 0L) {
                errors += "Transaction ${idx + 1}: invalid OFX date or amount."
                return@forEachIndexed
            }

            val isCredit = when {
                trnType in setOf("CREDIT", "DEP", "DIRECTDEP", "INT", "DIV") -> true
                trnType in setOf("DEBIT", "POS", "ATM", "CHECK", "FEE", "SRVCHG", "PAYMENT", "DIRECTDEBIT") -> false
                parsedAmount > 0L -> true
                else -> false
            }

            if (isCredit) {
                credits += StatementCreditRow(
                    id = FinanceEngine.newId(),
                    date = parsedDate,
                    amountMinor = abs(parsedAmount),
                    description = sanitizeImportedText(desc.ifBlank { "Incoming deposit" }),
                    wallet = "Bank",
                    suggestedClassification = CsvAndBackupUtils.suggestCreditClassification(desc, trnType),
                    suggestedSourceName = CsvAndBackupUtils.suggestCreditSourceName(desc),
                )
                ignored++
            } else {
                val category = ExpenseCategory.fromLabel(IntelligenceEngine.inferCategory(desc)).label
                val expId = FinanceEngine.newId()
                if (category == ExpenseCategory.OTHER.label) uncertainIds += expId
                expenses += Expense(
                    id = expId,
                    amountMinor = abs(parsedAmount),
                    currency = resolvedCurrency,
                    category = category,
                    date = parsedDate,
                    note = sanitizeImportedText(desc),
                    wallet = "Bank",
                )
            }
        }

        return CsvImportResult(
            expenses = expenses,
            errors = errors,
            ignoredCount = ignored,
            credits = credits,
            uncertainExpenseIds = uncertainIds,
        )
    }

    fun parseXlsxFile(file: File, accountCurrency: String): CsvImportResult {
        var sharedStrings = emptyList<String>()
        val sheetEntryNames = mutableListOf<String>()
        var totalEntries = 0
        var totalUncompressed = 0L

        return runCatching {
            // Use ZipFile (reads Central Directory) instead of ZipInputStream because Excel/bank
            // generators often write local file headers with size=0 and data descriptors, causing
            // ZipInputStream to throw "invalid entry size (expected 0 but got N bytes)".
            ZipFile(file).use { zip ->
                var sharedStringsEntryName: String? = null
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    totalEntries++
                    if (totalEntries > StatementImportLimits.MAX_XLSX_ENTRIES) {
                        throw IllegalArgumentException("Spreadsheet contains too many internal entries and was rejected for safety.")
                    }
                    if (entry.isDirectory) continue
                    val normalized = entry.name.replace('\\', '/').trimStart('/').lowercase()
                    if (normalized.contains("..")) continue
                    when {
                        normalized == "xl/sharedstrings.xml" -> sharedStringsEntryName = entry.name
                        normalized.startsWith("xl/worksheets/") && normalized.endsWith(".xml") -> {
                            sheetEntryNames += entry.name
                        }
                    }
                }

                if (sheetEntryNames.isEmpty()) {
                    return CsvImportResult(emptyList(), listOf("No worksheet data found in this XLSX file."), 0)
                }

                if (sharedStringsEntryName != null) {
                    val entry = zip.getEntry(sharedStringsEntryName)
                    if (entry != null) {
                        val remaining = (StatementImportLimits.MAX_XLSX_UNCOMPRESSED_BYTES - totalUncompressed)
                            .coerceAtLeast(0L)
                        val bytes = zip.getInputStream(entry).use { readBoundedBytes(it, remaining) }
                        totalUncompressed += bytes.size
                        sharedStrings = parseXlsxSharedStrings(bytes.toString(Charsets.UTF_8))
                    }
                }

                val sortedSheets = sheetEntryNames.sortedWith(
                    compareBy<String>(
                        { name ->
                            Regex("""sheet(\d+)\.xml$""", RegexOption.IGNORE_CASE)
                                .find(name)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: Int.MAX_VALUE
                        },
                        { it.lowercase() },
                    )
                )

                var firstResult: CsvImportResult? = null
                for (sheetName in sortedSheets) {
                    val entry = zip.getEntry(sheetName) ?: continue
                    val remaining = (StatementImportLimits.MAX_XLSX_UNCOMPRESSED_BYTES - totalUncompressed)
                        .coerceAtLeast(0L)
                    if (remaining <= 0L) {
                        throw IllegalArgumentException("Spreadsheet exceeds safe uncompressed size limit.")
                    }
                    val bytes = zip.getInputStream(entry).use { readBoundedBytes(it, remaining) }
                    totalUncompressed += bytes.size
                    val rows = parseXlsxWorksheetRows(bytes.toString(Charsets.UTF_8), sharedStrings)
                    val parsed = parseTabularRows(rows, accountCurrency, sourceName = "XLSX spreadsheet")
                    if (parsed.expenses.isNotEmpty() || parsed.credits.isNotEmpty()) {
                        return parsed
                    }
                    if (firstResult == null) firstResult = parsed
                }
                firstResult ?: CsvImportResult(emptyList(), listOf("No worksheet data found in this XLSX file."), 0)
            }
        }.getOrElse { err ->
            val friendly = when {
                err is ZipException -> "Could not read this Excel (.xlsx) archive. Make sure it is not password-protected or corrupted, or re-save it as .csv."
                else -> err.message?.takeIf { it.isNotBlank() } ?: "Could not read XLSX spreadsheet."
            }
            CsvImportResult(
                emptyList(),
                listOf(friendly),
                0,
            )
        }
    }

    internal fun parseXlsxSharedStrings(xml: String): List<String> {
        val result = mutableListOf<String>()
        val siRegex = Regex("<(?:[a-zA-Z0-9_]+:)?si\\b[^>]*>(.*?)</(?:[a-zA-Z0-9_]+:)?si>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val tRegex = Regex("<(?:[a-zA-Z0-9_]+:)?t\\b[^>]*>(.*?)</(?:[a-zA-Z0-9_]+:)?t>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        for (siMatch in siRegex.findAll(xml)) {
            val inner = siMatch.groupValues[1]
            val text = tRegex.findAll(inner).joinToString("") { decodeXmlEntities(it.groupValues[1]) }
            result += text
        }
        return result
    }

    internal fun parseXlsxWorksheetRows(sheetXml: String, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val rowRegex = Regex("<(?:[a-zA-Z0-9_]+:)?row\\b[^>]*?(?:/>|>(.*?)</(?:[a-zA-Z0-9_]+:)?row>)", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val cellRegex = Regex("<(?:[a-zA-Z0-9_]+:)?c\\b([^>]*?)(?:/>|>(.*?)</(?:[a-zA-Z0-9_]+:)?c>)", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val refRegex = Regex("\\br=\"([A-Za-z]+)\\d+\"")
        val typeRegex = Regex("\\bt=\"([^\"]+)\"")
        val valRegex = Regex("<(?:[a-zA-Z0-9_]+:)?v\\b[^>]*>(.*?)</(?:[a-zA-Z0-9_]+:)?v>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val inlineTextRegex = Regex("<(?:[a-zA-Z0-9_]+:)?t\\b[^>]*>(.*?)</(?:[a-zA-Z0-9_]+:)?t>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        for (rowMatch in rowRegex.findAll(sheetXml)) {
            if (rows.size > StatementImportLimits.MAX_STRUCTURED_ROWS) break
            val rowBody = rowMatch.groupValues[1]
            val rowValues = mutableMapOf<Int, String>()
            var maxCol = -1
            var fallbackCol = 0

            for (cellMatch in cellRegex.findAll(rowBody)) {
                val attrs = cellMatch.groupValues[1]
                val body = cellMatch.groupValues[2]
                val colRef = refRegex.find(attrs)?.groupValues?.getOrNull(1)
                val colIdx = if (colRef != null) columnLettersToIndex(colRef) else fallbackCol
                fallbackCol = colIdx + 1
                if (colIdx > maxCol) maxCol = colIdx
                val cellType = typeRegex.find(attrs)?.groupValues?.getOrNull(1).orEmpty()

                val cellText = when (cellType) {
                    "s" -> {
                        val idx = valRegex.find(body)?.groupValues?.getOrNull(1)?.trim()?.toIntOrNull()
                        if (idx != null) sharedStrings.getOrNull(idx).orEmpty() else ""
                    }
                    "inlineStr" -> {
                        inlineTextRegex.findAll(body).joinToString("") { decodeXmlEntities(it.groupValues[1]) }
                    }
                    "str" -> {
                        valRegex.find(body)?.groupValues?.getOrNull(1)?.let { decodeXmlEntities(it) }.orEmpty()
                    }
                    else -> {
                        valRegex.find(body)?.groupValues?.getOrNull(1)?.let { decodeXmlEntities(it) }.orEmpty()
                    }
                }
                rowValues[colIdx] = cellText.trim()
            }

            if (maxCol >= 0) {
                val rowList = List(minOf(maxCol + 1, 64)) { idx -> rowValues[idx].orEmpty() }
                if (rowList.any { it.isNotBlank() }) rows += rowList
            }
        }
        return rows
    }

    private fun columnLettersToIndex(letters: String): Int {
        var idx = 0
        for (ch in letters.uppercase()) {
            if (ch in 'A'..'Z') {
                idx = idx * 26 + (ch - 'A' + 1)
            }
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun decodeXmlEntities(text: String): String = text
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&amp;", "&")

    private fun readBoundedBytes(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Spreadsheet exceeds safe uncompressed size limit.")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun extractOfxTag(block: String, tag: String): String {
        val regex = Regex("<$tag>([^<\\r\\n]+)", RegexOption.IGNORE_CASE)
        return regex.find(block)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    internal fun parseOfxDate(raw: String): String? {
        val digits = raw.takeWhile { it.isDigit() }
        if (digits.length < 8) return CsvAndBackupUtils.parseFlexibleDate(raw)
        val y = digits.substring(0, 4).toIntOrNull() ?: return null
        val m = digits.substring(4, 6).toIntOrNull() ?: return null
        val d = digits.substring(6, 8).toIntOrNull() ?: return null
        return runCatching { LocalDate.of(y, m, d).toString() }.getOrNull()
    }

    private fun parseDateWithExcelSerial(raw: String): String? {
        if (raw.isBlank()) return null
        CsvAndBackupUtils.parseFlexibleDate(raw)?.let { return it }
        val serial = raw.toDoubleOrNull()
        if (serial != null && serial in 20_000.0..80_000.0) {
            return runCatching {
                LocalDate.of(1899, 12, 30).plusDays(serial.toLong()).toString()
            }.getOrNull()
        }
        return null
    }

    private fun extractTransactionArray(
        root: JsonElement,
        fallbackCurrency: String,
    ): Pair<JsonArray, String>? {
        if (root is JsonArray) return root to fallbackCurrency
        if (root !is JsonObject) return null
        val currency = root.firstStr("currency", "currencyCode", "defaultCurrency")
            .trim().uppercase().take(8).takeIf { it.length == 3 } ?: fallbackCurrency
        val candidateKeys = listOf(
            "transactions", "records", "items", "entries", "data",
            "movements", "statement", "rows", "expenses",
        )
        for (key in candidateKeys) {
            val child = root[key]
            if (child is JsonArray) return child to currency
            if (child is JsonObject) {
                extractTransactionArray(child, currency)?.let { return it }
            }
        }
        return null
    }

    private fun sanitizeImportedText(value: String): String =
        value.replace("\u0000", "").replace('\r', ' ').replace('\n', ' ').trim().take(400)

    private fun headerStartsWith(bytes: ByteArray, prefix: ByteArray): Boolean {
        if (bytes.size < prefix.size) return false
        for (i in prefix.indices) {
            if (bytes[i] != prefix[i]) return false
        }
        return true
    }

    private data class TabularColumns(
        val dateIdx: Int,
        val amountIdx: Int,
        val debitIdx: Int,
        val creditIdx: Int,
        val catIdx: Int,
        val noteIdx: Int,
        val tagsIdx: Int,
        val typeIdx: Int,
        val walletIdx: Int,
        val currencyIdx: Int,
    )

    private fun findTabularColumns(rawHeaders: List<String>): TabularColumns? {
        val headers = rawHeaders.map { it.trim().lowercase().replace(Regex("[^a-z0-9]"), "") }
        val dateIdx = headers.indexOfFirst { it in listOf("date", "transactiondate", "transdate", "posteddate", "postingdate", "valuedate", "bookingdate", "txndate") }
        val amountIdx = headers.indexOfFirst { it in listOf("amount", "transactionamount", "txnamount", "value", "amountpaid") }
        val debitIdx = headers.indexOfFirst { it in listOf("debit", "debits", "withdrawal", "withdrawals", "debitamount", "moneyout", "paidout") }
        val creditIdx = headers.indexOfFirst { it in listOf("credit", "credits", "deposit", "deposits", "creditamount", "lodgement", "lodgements", "moneyin", "paidin") }
        if (dateIdx < 0 || (amountIdx < 0 && debitIdx < 0 && creditIdx < 0)) return null
        return TabularColumns(
            dateIdx = dateIdx,
            amountIdx = amountIdx,
            debitIdx = debitIdx,
            creditIdx = creditIdx,
            catIdx = headers.indexOfFirst { it in listOf("category", "transactioncategory") },
            noteIdx = headers.indexOfFirst { it in listOf("note", "description", "memo", "details", "merchant", "name", "narration", "particulars", "payee", "remarks") },
            tagsIdx = headers.indexOfFirst { it in listOf("tags", "tag", "labels") },
            typeIdx = headers.indexOfFirst { it in listOf("type", "transactiontype", "drcr", "direction") },
            walletIdx = headers.indexOfFirst { it in listOf("wallet", "account", "paymentmethod", "source", "accountname") },
            currencyIdx = headers.indexOfFirst { it in listOf("currency", "curr", "ccy", "currencycode") },
        )
    }

    private fun buildNote(row: List<String>, colMap: TabularColumns): String =
        row.getOrNull(colMap.noteIdx)?.trim().orEmpty().take(400)

    private fun JsonObject.firstStr(vararg keys: String): String {
        for (k in keys) {
            val el = this[k] ?: continue
            if (el is JsonPrimitive && el !is JsonNull) {
                val text = el.contentOrNull?.trim().orEmpty()
                if (text.isNotEmpty()) return text
            }
        }
        return ""
    }

    private fun JsonObject.firstMinor(vararg keys: String, currency: String): Long? {
        for (k in keys) {
            val el = this[k] ?: continue
            if (el is JsonNull || el !is JsonPrimitive) continue
            val isMinorKey = k.contains("minor", ignoreCase = true)
            if (isMinorKey) {
                val num = el.contentOrNull?.toLongOrNull() ?: el.doubleOrNull?.toLong()
                if (num != null) return num
            } else {
                val raw = el.contentOrNull ?: continue
                CsvAndBackupUtils.parseFlexibleAmount(raw, currency)?.let { return it }
            }
        }
        return null
    }
}

package org.cashero.ai.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.cashero.ai.domain.CreditClassification
import org.cashero.ai.domain.CsvAndBackupUtils
import org.cashero.ai.domain.CsvImportResult
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.ImportChunkResultPayload
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.PdfTextStatementParser
import org.cashero.ai.domain.QueuedCreditRow
import org.cashero.ai.domain.StatementCreditRow
import org.cashero.ai.domain.StatementImportLimits
import org.cashero.ai.domain.WalletType
import java.io.File
import kotlin.math.abs
import kotlin.math.min

data class PdfImportProgress(
    val status: String,
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val foundTransactions: Int = 0,
)

object PdfStatementParser {

    // Only send tiny 1-2 page PDFs directly; larger/denser statements are processed in small page batches
    // and automatically split further if any page triggers MAX_TOKENS.
    private const val DIRECT_PDF_MAX_BYTES = 5L * 1024L * 1024L
    private const val DIRECT_PDF_MAX_PAGES = 2
    private const val HARD_MAX_PAGES = StatementImportLimits.MAX_PDF_PAGES
    private const val HARD_MAX_BYTES = StatementImportLimits.MAX_FILE_BYTES
    private const val PAGES_PER_BATCH = StatementImportLimits.PDF_PAGES_PER_CHUNK
    private const val RENDER_MAX_WIDTH_PX = 1280
    private const val MAX_VERTICAL_SPLIT_DEPTH = 2
    private const val VERTICAL_SLICE_OVERLAP_FRACTION = 0.08f
    private val pdfRendererMutex = Mutex()

    suspend fun parsePdfUri(
        context: Context,
        uri: Uri,
        defaultCurrency: String,
        geminiAi: GeminiAiService,
        onProgress: (String) -> Unit,
        onProgressUpdate: (PdfImportProgress) -> Unit = {},
        onBatchComplete: (CsvImportResult) -> Unit = {},
    ): CsvImportResult = withContext(Dispatchers.IO) {
        val tempFile = File.createTempFile("cashero_stmt_", ".pdf", context.cacheDir)
        try {
            fun report(status: String, currentPage: Int = 0, totalPages: Int = 0, found: Int = 0) {
                onProgress(status)
                onProgressUpdate(PdfImportProgress(status, currentPage, totalPages, found))
            }
            report("Reading PDF bank statement...")
            val bytesCopied = copyUriToFile(context, uri, tempFile)
            if (bytesCopied <= 0L) {
                return@withContext CsvImportResult(
                    expenses = emptyList(),
                    errors = listOf("The selected PDF file is empty or unreadable."),
                    ignoredCount = 0,
                )
            }
            if (bytesCopied > HARD_MAX_BYTES) {
                return@withContext CsvImportResult(
                    expenses = emptyList(),
                    errors = listOf("This PDF exceeds 75 MB. Export a shorter date range from your bank and try again."),
                    ignoredCount = 0,
                )
            }

            val pageCount = countPdfPages(tempFile)
            if (pageCount <= 0) {
                return@withContext CsvImportResult(
                    expenses = emptyList(),
                    errors = listOf("Could not open PDF pages. Make sure the PDF is not password-protected."),
                    ignoredCount = 0,
                )
            }

            val pagesToProcess = min(pageCount, HARD_MAX_PAGES)
            val useDirectPdf = bytesCopied <= DIRECT_PDF_MAX_BYTES && pageCount <= DIRECT_PDF_MAX_PAGES
            val mergedDebits = mutableListOf<PdfStatementDebitItem>()
            val mergedCredits = mutableListOf<PdfStatementCreditItem>()
            val warnings = mutableListOf<String>()
            var resolvedCurrency = defaultCurrency

            var handledDirectly = false
            if (useDirectPdf) {
                report("Converting PDF statement to structured JSON with AI...", 0, pagesToProcess, 0)
                try {
                    val pdfBytes = tempFile.readBytes()
                    val result = callWithAppCheckRetry {
                        geminiAi.parseBankStatementPdf(pdfBytes, defaultCurrency)
                    }
                    if (result.currency.isNotBlank()) resolvedCurrency = result.currency
                    mergedDebits += result.debits
                    mergedCredits += result.credits
                    handledDirectly = true
                    report("Done reading PDF", pagesToProcess, pagesToProcess, mergedDebits.size + mergedCredits.size)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    if (!isMaxTokensError(e)) throw e
                    report("Statement is dense: splitting pages to extract every row...", 0, pagesToProcess, 0)
                }
            }

            if (!handledDirectly) {
                if (pageCount > HARD_MAX_PAGES) {
                    warnings += "Processed the first $HARD_MAX_PAGES of $pageCount pages. Import a shorter range for the rest."
                }
                val totalBatches = (pagesToProcess + PAGES_PER_BATCH - 1) / PAGES_PER_BATCH
                for (batchIdx in 0 until totalBatches) {
                    currentCoroutineContext().ensureActive()
                    val startPage = batchIdx * PAGES_PER_BATCH
                    val endPageExclusive = min(startPage + PAGES_PER_BATCH, pagesToProcess)
                    val batchLabel = if (endPageExclusive - startPage == 1) {
                        "page ${startPage + 1} of $pagesToProcess"
                    } else {
                        "pages ${startPage + 1}-${endPageExclusive} of $pagesToProcess"
                    }
                    val foundSoFar = mergedDebits.size + mergedCredits.size
                    report(
                        status = "Reading $batchLabel (${batchIdx + 1}/$totalBatches)...",
                        currentPage = startPage,
                        totalPages = pagesToProcess,
                        found = foundSoFar,
                    )

                    val bitmaps = renderPageRange(tempFile, startPage, endPageExclusive)
                    try {
                        if (bitmaps.isNotEmpty()) {
                            try {
                                val batchResults = parseBitmapsWithAutoSplit(
                                    bitmaps = bitmaps,
                                    batchLabel = batchLabel,
                                    defaultCurrency = resolvedCurrency,
                                    geminiAi = geminiAi,
                                    onProgress = { msg ->
                                        report(msg, startPage, pagesToProcess, mergedDebits.size + mergedCredits.size)
                                    },
                                    splitDepth = 0,
                                )
                                batchResults.forEach { res ->
                                    if (res.currency.isNotBlank()) resolvedCurrency = res.currency
                                    mergedDebits += res.debits
                                    mergedCredits += res.credits
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (batchErr: Exception) {
                                // Keep previously extracted rows instead of failing the entire import
                                if (mergedDebits.isNotEmpty() || mergedCredits.isNotEmpty()) {
                                    warnings += "Could not read $batchLabel: ${batchErr.message.orEmpty().ifBlank { "error" }}"
                                } else {
                                    throw batchErr
                                }
                            }
                            val updatedTotal = mergedDebits.size + mergedCredits.size
                            report(
                                status = "Finished $batchLabel · $updatedTotal found",
                                currentPage = endPageExclusive,
                                totalPages = pagesToProcess,
                                found = updatedTotal,
                            )
                            if (updatedTotal > 0) {
                                onBatchComplete(
                                    toCsvImportResult(
                                        debits = mergedDebits.toList(),
                                        credits = mergedCredits.toList(),
                                        currency = resolvedCurrency.ifBlank { defaultCurrency },
                                        initialErrors = warnings.toList(),
                                    )
                                )
                            }
                        }
                    } finally {
                        bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                    }
                }
            }

            toCsvImportResult(
                debits = mergedDebits,
                credits = mergedCredits,
                currency = resolvedCurrency.ifBlank { defaultCurrency },
                initialErrors = warnings,
            )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private suspend fun parseBitmapsWithAutoSplit(
        bitmaps: List<Bitmap>,
        batchLabel: String,
        defaultCurrency: String,
        geminiAi: GeminiAiService,
        onProgress: (String) -> Unit,
        splitDepth: Int,
    ): List<PdfStatementResult> {
        currentCoroutineContext().ensureActive()
        return try {
            val result = callWithAppCheckRetry {
                geminiAi.parseBankStatementPages(bitmaps, defaultCurrency, batchLabel)
            }
            listOf(result)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (!isMaxTokensError(e)) throw e

            if (bitmaps.size > 1) {
                val mid = bitmaps.size / 2
                onProgress("Dense batch ($batchLabel): splitting pages to fit cleanly...")
                val first = parseBitmapsWithAutoSplit(
                    bitmaps = bitmaps.subList(0, mid),
                    batchLabel = "$batchLabel (part 1)",
                    defaultCurrency = defaultCurrency,
                    geminiAi = geminiAi,
                    onProgress = onProgress,
                    splitDepth = splitDepth,
                )
                val second = parseBitmapsWithAutoSplit(
                    bitmaps = bitmaps.subList(mid, bitmaps.size),
                    batchLabel = "$batchLabel (part 2)",
                    defaultCurrency = defaultCurrency,
                    geminiAi = geminiAi,
                    onProgress = onProgress,
                    splitDepth = splitDepth,
                )
                return first + second
            }

            val single = bitmaps.first()
            if (splitDepth >= MAX_VERTICAL_SPLIT_DEPTH || single.height < 120) {
                throw IllegalStateException(
                    "A section of $batchLabel has too many rows to extract at once. Export a shorter date range and retry.",
                    e,
                )
            }

            onProgress("Dense page ($batchLabel): splitting into halves to extract every row...")
            val (topHalf, bottomHalf) = sliceBitmapVertically(single)
            try {
                val topResults = parseBitmapsWithAutoSplit(
                    bitmaps = listOf(topHalf),
                    batchLabel = "$batchLabel (top)",
                    defaultCurrency = defaultCurrency,
                    geminiAi = geminiAi,
                    onProgress = onProgress,
                    splitDepth = splitDepth + 1,
                )
                val bottomResults = parseBitmapsWithAutoSplit(
                    bitmaps = listOf(bottomHalf),
                    batchLabel = "$batchLabel (bottom)",
                    defaultCurrency = defaultCurrency,
                    geminiAi = geminiAi,
                    onProgress = onProgress,
                    splitDepth = splitDepth + 1,
                )
                topResults + bottomResults
            } finally {
                if (!topHalf.isRecycled) topHalf.recycle()
                if (!bottomHalf.isRecycled) bottomHalf.recycle()
            }
        }
    }

    private fun sliceBitmapVertically(src: Bitmap): Pair<Bitmap, Bitmap> {
        val h = src.height
        val w = src.width
        val overlap = (h * VERTICAL_SLICE_OVERLAP_FRACTION).toInt().coerceAtLeast(16)
        val mid = h / 2
        val topHeight = (mid + overlap).coerceAtMost(h)
        val bottomStart = (mid - overlap).coerceAtLeast(0)
        val bottomHeight = (h - bottomStart).coerceAtLeast(1)
        val top = Bitmap.createBitmap(src, 0, 0, w, topHeight)
        val bottom = Bitmap.createBitmap(src, 0, bottomStart, w, bottomHeight)
        return top to bottom
    }

    private suspend fun <T> callWithAppCheckRetry(block: suspend () -> T): T {
        return try {
            block()
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val causeMsg = e.cause?.message.orEmpty()
            if (msg.contains("app check", ignoreCase = true) ||
                causeMsg.contains("app check", ignoreCase = true)
            ) {
                val refreshed = forceRefreshAppCheckToken()
                if (refreshed.isSuccess) {
                    return try {
                        block()
                    } catch (retryErr: Exception) {
                        throw IllegalStateException(
                            "${retryErr.message.orEmpty().ifBlank { msg }}. A fresh token was issued, so the Firebase backend rejected it.",
                            retryErr,
                        )
                    }
                } else {
                    val refreshErr = refreshed.exceptionOrNull()
                    val refreshDetail = "Token refresh failed: ${refreshErr?.javaClass?.simpleName}: ${refreshErr?.message.orEmpty().ifBlank { "unknown" }}"
                    throw IllegalStateException(
                        formatAppCheckFailureMessage(
                            mode = activeAppCheckModeLabel,
                            detail = msg.ifBlank { "Firebase App Check token is invalid" },
                            refreshOutcome = refreshDetail,
                        ),
                        e,
                    )
                }
            }
            throw e
        }
    }

    private fun copyUriToFile(context: Context, uri: Uri, dest: File): Long {
        val input = context.contentResolver.openInputStream(uri) ?: return 0L
        return input.use { src ->
            dest.outputStream().use { out ->
                src.copyTo(out)
            }
        }
    }

    suspend fun countPdfPagesSafe(file: File): Int = withContext(Dispatchers.IO) {
        pdfRendererMutex.withLock { countPdfPages(file) }
    }

    suspend fun parsePdfChunkFromFile(
        file: File,
        jobId: String,
        chunkIndex: Int,
        startPage: Int,
        endPageExclusive: Int,
        batchLabel: String,
        defaultCurrency: String,
        geminiAi: GeminiAiService,
    ): ImportChunkResultPayload = withContext(Dispatchers.IO) {
        val bitmaps = pdfRendererMutex.withLock { renderPageRange(file, startPage, endPageExclusive) }
        try {
            if (bitmaps.isEmpty()) {
                return@withContext ImportChunkResultPayload(
                    jobId = jobId,
                    chunkIndex = chunkIndex,
                    errors = listOf("No readable pages in $batchLabel."),
                )
            }
            val results = parseBitmapsWithAutoSplit(
                bitmaps = bitmaps,
                batchLabel = batchLabel,
                defaultCurrency = defaultCurrency,
                geminiAi = geminiAi,
                onProgress = {},
                splitDepth = 0,
            )
            val resolvedCurrency = results.firstOrNull { it.currency.isNotBlank() }?.currency ?: defaultCurrency
            val debits = results.flatMap { it.debits }
            val credits = results.flatMap { it.credits }
            val csvRes = toCsvImportResult(debits, credits, resolvedCurrency, emptyList())
            ImportChunkResultPayload(
                jobId = jobId,
                chunkIndex = chunkIndex,
                expenses = csvRes.expenses,
                credits = csvRes.credits.map { QueuedCreditRow.from(it) },
                uncertainExpenseIds = csvRes.uncertainExpenseIds.toList(),
                errors = csvRes.errors,
            )
        } finally {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    /**
     * Parses a non-contiguous list of scanned/image-only PDF pages via rendered bitmaps + AI.
     */
    suspend fun parsePdfPagesListFromFile(
        file: File,
        jobId: String,
        chunkIndex: Int,
        pageIndices: List<Int>,
        batchLabel: String,
        defaultCurrency: String,
        geminiAi: GeminiAiService,
    ): ImportChunkResultPayload = withContext(Dispatchers.IO) {
        val bitmaps = pdfRendererMutex.withLock { renderPageIndices(file, pageIndices) }
        try {
            if (bitmaps.isEmpty()) {
                return@withContext ImportChunkResultPayload(
                    jobId = jobId,
                    chunkIndex = chunkIndex,
                    errors = listOf("No readable pages in $batchLabel."),
                )
            }
            val results = parseBitmapsWithAutoSplit(
                bitmaps = bitmaps,
                batchLabel = batchLabel,
                defaultCurrency = defaultCurrency,
                geminiAi = geminiAi,
                onProgress = {},
                splitDepth = 0,
            )
            val resolvedCurrency = results.firstOrNull { it.currency.isNotBlank() }?.currency ?: defaultCurrency
            val debits = results.flatMap { it.debits }
            val credits = results.flatMap { it.credits }
            val csvRes = toCsvImportResult(debits, credits, resolvedCurrency, emptyList())
            ImportChunkResultPayload(
                jobId = jobId,
                chunkIndex = chunkIndex,
                expenses = csvRes.expenses,
                credits = csvRes.credits.map { QueuedCreditRow.from(it) },
                uncertainExpenseIds = csvRes.uncertainExpenseIds.toList(),
                errors = csvRes.errors,
            )
        } finally {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    /**
     * Tier 2 hybrid fallback: parses extracted plain text with AI and recursively splits
     * on newline boundaries if MAX_TOKENS is triggered.
     */
    suspend fun parseTextChunkWithAutoSplit(
        text: String,
        jobId: String,
        chunkIndex: Int,
        batchLabel: String,
        defaultCurrency: String,
        geminiAi: GeminiAiService,
    ): ImportChunkResultPayload = withContext(Dispatchers.IO) {
        val results = parseTextRecursive(
            text = text,
            batchLabel = batchLabel,
            defaultCurrency = defaultCurrency,
            geminiAi = geminiAi,
            splitDepth = 0,
        )
        val resolvedCurrency = results.firstOrNull { it.currency.isNotBlank() }?.currency ?: defaultCurrency
        val debits = results.flatMap { it.debits }
        val credits = results.flatMap { it.credits }
        val csvRes = toCsvImportResult(debits, credits, resolvedCurrency, emptyList())
        ImportChunkResultPayload(
            jobId = jobId,
            chunkIndex = chunkIndex,
            expenses = csvRes.expenses,
            credits = csvRes.credits.map { QueuedCreditRow.from(it) },
            uncertainExpenseIds = csvRes.uncertainExpenseIds.toList(),
            errors = csvRes.errors,
        )
    }

    private suspend fun parseTextRecursive(
        text: String,
        batchLabel: String,
        defaultCurrency: String,
        geminiAi: GeminiAiService,
        splitDepth: Int,
    ): List<PdfStatementResult> {
        currentCoroutineContext().ensureActive()
        if (text.isBlank()) return emptyList()
        return try {
            val result = callWithAppCheckRetry {
                geminiAi.parseBankStatementText(text, defaultCurrency, batchLabel)
            }
            listOf(result)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (!isMaxTokensError(e) || splitDepth >= 3) throw e
            val pair = PdfTextStatementParser.splitTextInHalf(text) ?: throw e
            val first = parseTextRecursive(
                text = pair.first,
                batchLabel = "$batchLabel (part 1)",
                defaultCurrency = defaultCurrency,
                geminiAi = geminiAi,
                splitDepth = splitDepth + 1,
            )
            val second = parseTextRecursive(
                text = pair.second,
                batchLabel = "$batchLabel (part 2)",
                defaultCurrency = defaultCurrency,
                geminiAi = geminiAi,
                splitDepth = splitDepth + 1,
            )
            first + second
        }
    }

    suspend fun parseImageFilesChunk(
        files: List<File>,
        jobId: String,
        chunkIndex: Int,
        batchLabel: String,
        defaultCurrency: String,
        geminiAi: GeminiAiService,
    ): ImportChunkResultPayload = withContext(Dispatchers.IO) {
        val bitmaps = files.mapNotNull { decodeSampledBitmap(it, RENDER_MAX_WIDTH_PX) }
        try {
            if (bitmaps.isEmpty()) {
                return@withContext ImportChunkResultPayload(
                    jobId = jobId,
                    chunkIndex = chunkIndex,
                    errors = listOf("Could not decode image(s) in $batchLabel."),
                )
            }
            val results = parseBitmapsWithAutoSplit(
                bitmaps = bitmaps,
                batchLabel = batchLabel,
                defaultCurrency = defaultCurrency,
                geminiAi = geminiAi,
                onProgress = {},
                splitDepth = 0,
            )
            val resolvedCurrency = results.firstOrNull { it.currency.isNotBlank() }?.currency ?: defaultCurrency
            val debits = results.flatMap { it.debits }
            val credits = results.flatMap { it.credits }
            val csvRes = toCsvImportResult(debits, credits, resolvedCurrency, emptyList())
            ImportChunkResultPayload(
                jobId = jobId,
                chunkIndex = chunkIndex,
                expenses = csvRes.expenses,
                credits = csvRes.credits.map { QueuedCreditRow.from(it) },
                uncertainExpenseIds = csvRes.uncertainExpenseIds.toList(),
                errors = csvRes.errors,
            )
        } finally {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun decodeSampledBitmap(file: File, maxWidthPx: Int): Bitmap? {
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxWidthPx * 2 || bounds.outHeight / sampleSize > maxWidthPx * 3) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    private fun countPdfPages(file: File): Int {
        return runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            }
        }.getOrDefault(0)
    }

    private fun renderPageRange(file: File, startPage: Int, endPageExclusive: Int): List<Bitmap> =
        renderPageIndices(file, (startPage until endPageExclusive).toList())

    private fun renderPageIndices(file: File, pageIndices: List<Int>): List<Bitmap> {
        val out = mutableListOf<Bitmap>()
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val total = renderer.pageCount
                for (i in pageIndices) {
                    if (i < 0 || i >= total) continue
                    renderer.openPage(i).use { page ->
                        val scale = if (page.width > 0) {
                            (RENDER_MAX_WIDTH_PX.toFloat() / page.width.toFloat()).coerceIn(0.6f, 2.0f)
                        } else 1.5f
                        val bmpW = (page.width * scale).toInt().coerceAtLeast(1)
                        val bmpH = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        out += bitmap
                    }
                }
            }
        }
        return out
    }

    private fun toCsvImportResult(
        debits: List<PdfStatementDebitItem>,
        credits: List<PdfStatementCreditItem>,
        currency: String,
        initialErrors: List<String>,
    ): CsvImportResult {
        val errors = initialErrors.toMutableList()
        val expenses = mutableListOf<Expense>()
        val uncertainIds = mutableSetOf<String>()
        val seenDebitKeys = mutableSetOf<String>()

        debits.forEachIndexed { idx, item ->
            val date = item.date.trim().takeIf { MoneyUtils.isValidIsoDate(it) }
            val amount = abs(item.amountMinor)
            if (date == null || amount <= 0L) {
                errors += "Skipped unreadable debit item #${idx + 1}."
                return@forEachIndexed
            }
            val desc = item.description.trim().take(400)
            val dedupeKey = "$date|$amount|${desc.lowercase()}"
            if (!seenDebitKeys.add(dedupeKey)) return@forEachIndexed

            val category = ExpenseCategory.fromLabel(item.category).label
            val wallet = WalletType.fromLabel(item.wallet.ifBlank { "Bank" }).label
            val expId = FinanceEngine.newId()
            if (category == ExpenseCategory.OTHER.label) uncertainIds += expId
            expenses += Expense(
                id = expId,
                amountMinor = amount,
                currency = currency,
                category = category,
                date = date,
                note = desc,
                wallet = wallet,
            )
        }

        val creditRows = mutableListOf<StatementCreditRow>()
        val seenCreditKeys = mutableSetOf<String>()
        credits.forEachIndexed { idx, item ->
            val date = item.date.trim().takeIf { MoneyUtils.isValidIsoDate(it) }
            val amount = abs(item.amountMinor)
            if (date == null || amount <= 0L) {
                errors += "Skipped unreadable credit item #${idx + 1}."
                return@forEachIndexed
            }
            val desc = item.description.trim().take(400).ifBlank { "Incoming deposit" }
            val dedupeKey = "$date|$amount|${desc.lowercase()}"
            if (!seenCreditKeys.add(dedupeKey)) return@forEachIndexed

            val classification = when (item.classification.trim().lowercase()) {
                "salary" -> CreditClassification.SALARY
                "freelance_income", "freelance", "income" -> CreditClassification.FREELANCE_INCOME
                "refund" -> CreditClassification.REFUND
                "personal_transfer", "transfer" -> CreditClassification.PERSONAL_TRANSFER
                "friend_repayment", "repayment" -> CreditClassification.FRIEND_REPAYMENT
                "ignore" -> CreditClassification.IGNORE
                else -> CreditClassification.FREELANCE_INCOME
            }
            val suggestedName = item.sourceName.trim()
                .ifBlank { CsvAndBackupUtils.suggestCreditSourceName(desc) }
                .take(60)
            creditRows += StatementCreditRow(
                id = FinanceEngine.newId(),
                date = date,
                amountMinor = amount,
                description = desc,
                wallet = WalletType.fromLabel(item.wallet.ifBlank { "Bank" }).label,
                suggestedClassification = classification,
                suggestedSourceName = suggestedName,
            )
        }

        return CsvImportResult(
            expenses = expenses,
            errors = errors,
            ignoredCount = creditRows.size,
            credits = creditRows,
            uncertainExpenseIds = uncertainIds,
        )
    }
}

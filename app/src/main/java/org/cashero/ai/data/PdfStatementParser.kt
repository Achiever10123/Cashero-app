package org.cashero.ai.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.cashero.ai.domain.CreditClassification
import org.cashero.ai.domain.CsvAndBackupUtils
import org.cashero.ai.domain.CsvImportResult
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.StatementCreditRow
import org.cashero.ai.domain.WalletType
import java.io.File
import kotlin.math.abs
import kotlin.math.min

object PdfStatementParser {

    // PDFs within these thresholds go straight to Gemini AI as inline PDF bytes.
    // Larger PDFs are split into rendered page batches and converted to JSON via AI.
    private const val DIRECT_PDF_MAX_BYTES = 10L * 1024L * 1024L
    private const val DIRECT_PDF_MAX_PAGES = 10
    private const val HARD_MAX_PAGES = 40
    private const val HARD_MAX_BYTES = 45L * 1024L * 1024L
    private const val PAGES_PER_BATCH = 3
    private const val RENDER_MAX_WIDTH_PX = 1280

    suspend fun parsePdfUri(
        context: Context,
        uri: Uri,
        defaultCurrency: String,
        geminiAi: GeminiAiService,
        onProgress: (String) -> Unit,
    ): CsvImportResult = withContext(Dispatchers.IO) {
        val tempFile = File.createTempFile("cashero_stmt_", ".pdf", context.cacheDir)
        try {
            onProgress("Reading PDF bank statement...")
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
                    errors = listOf("This PDF exceeds 45 MB. Export a shorter date range from your bank and try again."),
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

            val useDirectPdf = bytesCopied <= DIRECT_PDF_MAX_BYTES && pageCount <= DIRECT_PDF_MAX_PAGES
            val mergedDebits = mutableListOf<PdfStatementDebitItem>()
            val mergedCredits = mutableListOf<PdfStatementCreditItem>()
            val warnings = mutableListOf<String>()
            var resolvedCurrency = defaultCurrency

            if (useDirectPdf) {
                onProgress("Converting PDF statement to structured JSON with AI...")
                val pdfBytes = tempFile.readBytes()
                val result = callWithAppCheckRetry {
                    geminiAi.parseBankStatementPdf(pdfBytes, defaultCurrency)
                }
                if (result.currency.isNotBlank()) resolvedCurrency = result.currency
                mergedDebits += result.debits
                mergedCredits += result.credits
            } else {
                val pagesToProcess = min(pageCount, HARD_MAX_PAGES)
                if (pageCount > HARD_MAX_PAGES) {
                    warnings += "Processed the first $HARD_MAX_PAGES of $pageCount pages. Import a shorter range for the rest."
                }
                val totalBatches = (pagesToProcess + PAGES_PER_BATCH - 1) / PAGES_PER_BATCH
                for (batchIdx in 0 until totalBatches) {
                    val startPage = batchIdx * PAGES_PER_BATCH
                    val endPageExclusive = min(startPage + PAGES_PER_BATCH, pagesToProcess)
                    val batchLabel = "pages ${startPage + 1}-${endPageExclusive} of $pagesToProcess"
                    onProgress("PDF is large — AI converting $batchLabel to JSON (${batchIdx + 1}/$totalBatches)...")

                    val bitmaps = renderPageRange(tempFile, startPage, endPageExclusive)
                    try {
                        if (bitmaps.isNotEmpty()) {
                            val batchResult = callWithAppCheckRetry {
                                geminiAi.parseBankStatementPages(bitmaps, defaultCurrency, batchLabel)
                            }
                            if (batchResult.currency.isNotBlank()) resolvedCurrency = batchResult.currency
                            mergedDebits += batchResult.debits
                            mergedCredits += batchResult.credits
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

    private fun countPdfPages(file: File): Int {
        return runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            }
        }.getOrDefault(0)
    }

    private fun renderPageRange(file: File, startPage: Int, endPageExclusive: Int): List<Bitmap> {
        val out = mutableListOf<Bitmap>()
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                for (i in startPage until endPageExclusive) {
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

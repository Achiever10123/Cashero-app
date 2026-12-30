package org.cashero.ai.data

import android.content.Context
import android.util.Log
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * Wraps pdfbox-android to extract selectable text page-by-page from digital PDFs.
 * Never throws on malformed or image-only PDFs so callers can gracefully fall back
 * to rendered image AI parsing.
 */
object PdfTextExtractor {
    private const val TAG = "PdfTextExtractor"
    private val initialized = AtomicBoolean(false)

    private fun ensureInit(context: Context) {
        if (initialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(context.applicationContext)
        }
    }

    suspend fun extractPagesText(
        context: Context,
        file: File,
        maxPages: Int,
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            PDDocument.load(file).use { doc ->
                if (doc.isEncrypted) {
                    throw IllegalStateException("PDF is password-protected.")
                }
                val count = min(doc.numberOfPages, maxPages.coerceAtLeast(1))
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                }
                val pages = ArrayList<String>(count)
                for (pageNum in 1..count) {
                    stripper.startPage = pageNum
                    stripper.endPage = pageNum
                    pages += stripper.getText(doc).orEmpty()
                }
                pages
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to extract PDF text locally: ${err.message}")
        }
    }

    suspend fun extractSelectedPagesText(
        context: Context,
        file: File,
        zeroBasedPageIndices: List<Int>,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            PDDocument.load(file).use { doc ->
                if (doc.isEncrypted) {
                    throw IllegalStateException("PDF is password-protected.")
                }
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                }
                val sb = StringBuilder()
                val total = doc.numberOfPages
                for (idx in zeroBasedPageIndices) {
                    if (idx < 0 || idx >= total) continue
                    stripper.startPage = idx + 1
                    stripper.endPage = idx + 1
                    val pageText = stripper.getText(doc).orEmpty().trim()
                    if (pageText.isNotEmpty()) {
                        if (sb.isNotEmpty()) sb.append("\n\n--- Page ${idx + 1} ---\n")
                        sb.append(pageText)
                    }
                }
                sb.toString()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to extract selected PDF pages: ${err.message}")
        }
    }

    suspend fun isPdfEncrypted(context: Context, file: File): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            PDDocument.load(file).use { doc -> doc.isEncrypted }
        }.getOrElse { err ->
            val msg = err.message.orEmpty()
            msg.contains("password", ignoreCase = true) ||
                msg.contains("encrypted", ignoreCase = true) ||
                msg.contains("decrypt", ignoreCase = true)
        }
    }

    /**
     * Unlocks a password-protected PDF into a private temporary file so hybrid text extraction
     * and Android PdfRenderer can read it without ever storing the user's password.
     */
    suspend fun unlockPdfToFile(
        context: Context,
        sourceFile: File,
        password: String,
        destFile: File,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInit(context)
            PDDocument.load(sourceFile, password).use { doc ->
                doc.isAllSecurityToBeRemoved = true
                doc.save(destFile)
            }
            Unit
        }.onFailure { err ->
            runCatching { destFile.delete() }
            Log.w(TAG, "PDF unlock failed: ${err.javaClass.simpleName}")
        }
    }
}

package org.cashero.ai.domain

import kotlinx.serialization.Serializable
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToLong

object StatementImportLimits {
    const val MAX_FILE_BYTES: Long = 75L * 1024L * 1024L
    const val MAX_PDF_PAGES: Int = 100
    const val MAX_IMAGES_PER_IMPORT: Int = 100
    const val MAX_STRUCTURED_ROWS: Int = 20_000
    const val MAX_XLSX_UNCOMPRESSED_BYTES: Long = 30L * 1024L * 1024L
    const val MAX_XLSX_ENTRIES: Int = 200
    const val PDF_PAGES_PER_CHUNK: Int = 2
    const val IMAGES_PER_CHUNK: Int = 2
    const val STRUCTURED_ROWS_PER_CHUNK: Int = 250
    const val DEFAULT_PARALLEL_CHUNKS: Int = 3
    const val LOW_MEMORY_PARALLEL_CHUNKS: Int = 2
    const val MAX_BACKUP_FILE_BYTES: Long = 10L * 1024L * 1024L
}

@Serializable
enum class StatementFileFormat(val label: String, val usesAi: Boolean) {
    PDF("PDF", true),
    IMAGES("Images", true),
    CSV("CSV", false),
    TSV("TSV", false),
    TXT("TXT", false),
    JSON("JSON", false),
    OFX("OFX", false),
    QFX("QFX", false),
    XLSX("XLSX", false),
    LEGACY_XLS("XLS", false),
    CASHERO_BACKUP("Backup JSON", false),
    UNKNOWN("Statement", false),
}

@Serializable
enum class StatementImportStatus {
    PREPARING,
    RUNNING,
    AWAITING_REVIEW,
    COMPLETED,
    CANCELLED,
    FAILED,
}

@Serializable
enum class ImportChunkStatus {
    PENDING,
    RUNNING,
    COMPLETED,
    FAILED,
}

@Serializable
enum class ImportChunkMode {
    AUTO,
    LOCAL_TEXT,
    TEXT_AI,
    IMAGE_AI,
}

@Serializable
data class ImportChunkState(
    val index: Int,
    val label: String,
    val startIdx: Int,
    val endIdxExclusive: Int,
    val status: ImportChunkStatus = ImportChunkStatus.PENDING,
    val durationMs: Long = 0L,
    val expenseCount: Int = 0,
    val creditCount: Int = 0,
    val errorMessage: String = "",
    val mode: ImportChunkMode = ImportChunkMode.AUTO,
    val pageIndices: List<Int> = emptyList(),
)

@Serializable
data class StatementImportJob(
    val jobId: String,
    val fileName: String,
    val format: StatementFileFormat,
    val currency: String,
    val totalBytes: Long = 0L,
    val stagedPaths: List<String> = emptyList(),
    val status: StatementImportStatus = StatementImportStatus.PREPARING,
    val statusMessage: String = "Preparing file...",
    val chunks: List<ImportChunkState> = emptyList(),
    val completedChunks: Int = 0,
    val failedChunks: Int = 0,
    val totalChunks: Int = 0,
    val totalPages: Int = 0,
    val processedPages: Int = 0,
    val foundExpenses: Int = 0,
    val foundCredits: Int = 0,
    val avgChunkDurationMs: Long = 0L,
    val etaSecondsRemaining: Long? = null,
    val parallelism: Int = StatementImportLimits.DEFAULT_PARALLEL_CHUNKS,
    val isHidden: Boolean = false,
    val stopAndReviewRequested: Boolean = false,
    val cancelRequested: Boolean = false,
    val warningMessage: String = "",
    val errorMessage: String = "",
    val parseSummary: String = "",
    val reportedTotalDebitsMinor: Long? = null,
    val reportedTotalCreditsMinor: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val foundTotal: Int get() = foundExpenses + foundCredits

    val progressFraction: Float
        get() = when {
            totalChunks > 0 -> ((completedChunks + failedChunks).toFloat() / totalChunks.toFloat()).coerceIn(0f, 1f)
            totalPages > 0 -> (processedPages.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f)
            status == StatementImportStatus.AWAITING_REVIEW || status == StatementImportStatus.COMPLETED -> 1f
            else -> 0f
        }

    val isActive: Boolean
        get() = status == StatementImportStatus.PREPARING || status == StatementImportStatus.RUNNING

    fun sameDisplayState(other: StatementImportJob?): Boolean {
        if (other == null) return false
        return jobId == other.jobId &&
            fileName == other.fileName &&
            format == other.format &&
            currency == other.currency &&
            status == other.status &&
            statusMessage == other.statusMessage &&
            completedChunks == other.completedChunks &&
            failedChunks == other.failedChunks &&
            totalChunks == other.totalChunks &&
            totalPages == other.totalPages &&
            processedPages == other.processedPages &&
            foundExpenses == other.foundExpenses &&
            foundCredits == other.foundCredits &&
            etaSecondsRemaining == other.etaSecondsRemaining &&
            parallelism == other.parallelism &&
            isHidden == other.isHidden &&
            stopAndReviewRequested == other.stopAndReviewRequested &&
            cancelRequested == other.cancelRequested &&
            warningMessage == other.warningMessage &&
            errorMessage == other.errorMessage &&
            parseSummary == other.parseSummary
    }
}

@Serializable
data class QueuedCreditRow(
    val id: String,
    val date: String,
    val amountMinor: Long,
    val description: String,
    val wallet: String,
    val suggestedClassificationName: String,
    val suggestedSourceName: String = "",
) {
    fun toStatementCreditRow(): StatementCreditRow {
        val classification = runCatching {
            CreditClassification.valueOf(suggestedClassificationName)
        }.getOrDefault(CreditClassification.IGNORE)
        return StatementCreditRow(
            id = id,
            date = date,
            amountMinor = amountMinor,
            description = description,
            wallet = wallet,
            suggestedClassification = classification,
            suggestedSourceName = suggestedSourceName,
        )
    }

    companion object {
        fun from(row: StatementCreditRow): QueuedCreditRow = QueuedCreditRow(
            id = row.id,
            date = row.date,
            amountMinor = row.amountMinor,
            description = row.description,
            wallet = row.wallet,
            suggestedClassificationName = row.suggestedClassification.name,
            suggestedSourceName = row.suggestedSourceName,
        )
    }
}

@Serializable
data class ImportChunkResultPayload(
    val jobId: String,
    val chunkIndex: Int,
    val expenses: List<Expense> = emptyList(),
    val credits: List<QueuedCreditRow> = emptyList(),
    val uncertainExpenseIds: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
)

@Serializable
data class StatementReviewQueueItem(
    val jobId: String,
    val fileName: String,
    val sourceLabel: String,
    val format: StatementFileFormat,
    val expenses: List<Expense> = emptyList(),
    val credits: List<QueuedCreditRow> = emptyList(),
    val uncertainExpenseIds: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
    val failedChunkCount: Int = 0,
    val warningMessage: String = "",
    val reportedTotalDebitsMinor: Long? = null,
    val reportedTotalCreditsMinor: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val totalTransactions: Int get() = expenses.size + credits.size

    fun toCsvImportResult(): CsvImportResult = CsvImportResult(
        expenses = expenses,
        errors = errors,
        ignoredCount = credits.size,
        credits = credits.map { it.toStatementCreditRow() },
        uncertainExpenseIds = uncertainExpenseIds.toSet(),
    )
}

object ImportEtaEstimator {
    private const val EMA_ALPHA = 0.45

    fun updateAverageDurationMs(previousAvgMs: Long, completedDurationMs: Long): Long {
        val sample = max(50L, completedDurationMs)
        if (previousAvgMs <= 0L) return sample
        return (EMA_ALPHA * sample + (1.0 - EMA_ALPHA) * previousAvgMs).roundToLong()
    }

    fun estimateRemainingSeconds(
        avgChunkDurationMs: Long,
        remainingChunks: Int,
        parallelism: Int,
    ): Long? {
        if (remainingChunks <= 0) return 0L
        if (avgChunkDurationMs <= 0L) return null
        val workers = parallelism.coerceIn(1, 3).toDouble()
        val waves = ceil(remainingChunks.toDouble() / workers)
        val estimatedMs = (avgChunkDurationMs * waves).roundToLong()
        return max(1L, ceil(estimatedMs / 1000.0).toLong())
    }

    fun formatEtaLabel(
        etaSeconds: Long?,
        completedChunks: Int,
        totalChunks: Int,
        isActive: Boolean,
    ): String {
        if (!isActive) return ""
        if (totalChunks > 0 && completedChunks >= totalChunks) return "Finalizing results..."
        if (etaSeconds == null || completedChunks == 0) return "Estimating time..."
        if (etaSeconds <= 5L) return "Almost done..."
        val minutes = etaSeconds / 60L
        val seconds = etaSeconds % 60L
        return when {
            minutes >= 60L -> {
                val hours = minutes / 60L
                val remMin = minutes % 60L
                if (remMin > 0L) "Est. ~${hours} hr ${remMin} min left" else "Est. ~${hours} hr left"
            }
            minutes > 0L -> {
                val roundedSec = ((seconds + 5L) / 10L) * 10L
                val adjMin = minutes + if (roundedSec == 60L) 1L else 0L
                val adjSec = if (roundedSec == 60L) 0L else roundedSec
                if (adjSec > 0L) "Est. ~${adjMin} min ${adjSec} sec left" else "Est. ~${adjMin} min left"
            }
            else -> "Est. ~${seconds} sec left"
        }
    }

    fun formatCompactEta(etaSeconds: Long?, completedChunks: Int): String {
        if (etaSeconds == null || completedChunks == 0) return "Estimating..."
        if (etaSeconds <= 5L) return "Almost done"
        val minutes = etaSeconds / 60L
        val seconds = etaSeconds % 60L
        return if (minutes > 0L) "~${minutes}m ${seconds}s" else "~${seconds}s"
    }
}

object StatementChunkPlanner {
    fun planPdfChunks(
        totalPages: Int,
        pagesPerChunk: Int = StatementImportLimits.PDF_PAGES_PER_CHUNK,
    ): List<ImportChunkState> {
        val cappedPages = totalPages.coerceIn(0, StatementImportLimits.MAX_PDF_PAGES)
        if (cappedPages == 0) return emptyList()
        val batchSize = pagesPerChunk.coerceIn(1, 4)
        val chunks = mutableListOf<ImportChunkState>()
        var start = 0
        var idx = 0
        while (start < cappedPages) {
            val end = (start + batchSize).coerceAtMost(cappedPages)
            val label = if (end - start == 1) {
                "Page ${start + 1}"
            } else {
                "Pages ${start + 1}-$end"
            }
            chunks += ImportChunkState(
                index = idx,
                label = label,
                startIdx = start,
                endIdxExclusive = end,
            )
            start = end
            idx++
        }
        return chunks
    }

    fun planImageChunks(
        imageCount: Int,
        imagesPerChunk: Int = StatementImportLimits.IMAGES_PER_CHUNK,
    ): List<ImportChunkState> {
        val capped = imageCount.coerceIn(0, StatementImportLimits.MAX_IMAGES_PER_IMPORT)
        if (capped == 0) return emptyList()
        val batchSize = imagesPerChunk.coerceIn(1, 3)
        val chunks = mutableListOf<ImportChunkState>()
        var start = 0
        var idx = 0
        while (start < capped) {
            val end = (start + batchSize).coerceAtMost(capped)
            val label = if (end - start == 1) {
                "Image ${start + 1}"
            } else {
                "Images ${start + 1}-$end"
            }
            chunks += ImportChunkState(
                index = idx,
                label = label,
                startIdx = start,
                endIdxExclusive = end,
            )
            start = end
            idx++
        }
        return chunks
    }

    fun planRowChunks(
        totalRows: Int,
        rowsPerChunk: Int = StatementImportLimits.STRUCTURED_ROWS_PER_CHUNK,
    ): List<ImportChunkState> {
        val capped = totalRows.coerceIn(0, StatementImportLimits.MAX_STRUCTURED_ROWS)
        if (capped == 0) return emptyList()
        val batchSize = rowsPerChunk.coerceIn(50, 1000)
        val chunks = mutableListOf<ImportChunkState>()
        var start = 0
        var idx = 0
        while (start < capped) {
            val end = (start + batchSize).coerceAtMost(capped)
            chunks += ImportChunkState(
                index = idx,
                label = "Rows ${start + 1}-$end",
                startIdx = start,
                endIdxExclusive = end,
            )
            start = end
            idx++
        }
        return chunks
    }
}

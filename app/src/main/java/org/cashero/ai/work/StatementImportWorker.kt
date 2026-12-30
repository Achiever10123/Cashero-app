package org.cashero.ai.work

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.cashero.ai.CasheroApplication
import org.cashero.ai.data.GeminiAiService
import org.cashero.ai.data.NotificationHelper
import org.cashero.ai.data.PdfStatementParser
import org.cashero.ai.data.StatementImportStore
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ImportChunkResultPayload
import org.cashero.ai.domain.ImportChunkState
import org.cashero.ai.domain.ImportChunkStatus
import org.cashero.ai.domain.ImportEtaEstimator
import org.cashero.ai.domain.MultiFormatStatementParser
import org.cashero.ai.domain.QueuedCreditRow
import org.cashero.ai.domain.StatementChunkPlanner
import org.cashero.ai.domain.StatementFileFormat
import org.cashero.ai.domain.StatementImportJob
import org.cashero.ai.domain.StatementImportLimits
import org.cashero.ai.domain.StatementImportStatus
import org.cashero.ai.domain.StatementReviewQueueItem
import java.io.File
import kotlin.math.min

/**
 * Persistent background worker that splits bank statements into chunks, processes
 * 2 to 3 chunks concurrently, checkpoints every chunk durably, updates rolling ETA,
 * survives app close, and queues finished transactions for review with a notification.
 */
class StatementImportWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val userId = inputData.getString(KEY_USER_ID).orEmpty()
        val jobId = inputData.getString(KEY_JOB_ID).orEmpty()
        if (jobId.isBlank()) return Result.failure()

        val app = applicationContext as? CasheroApplication ?: return Result.failure()
        val store = StatementImportStore(app.database.workspaceDao(), applicationContext)
        val job = store.getJob(userId, jobId) ?: return Result.failure()

        if (job.cancelRequested || job.status == StatementImportStatus.CANCELLED) {
            store.deleteJobArtifacts(userId, jobId, deleteReview = false)
            return Result.success()
        }

        val stagedFiles = job.stagedPaths.map { File(it) }.filter { it.exists() }
        if (stagedFiles.isEmpty()) {
            store.saveJob(
                userId,
                job.copy(
                    status = StatementImportStatus.FAILED,
                    statusMessage = "Import file is no longer available.",
                    errorMessage = "Please select the statement file again.",
                ),
            )
            return Result.failure()
        }

        return try {
            when (job.format) {
                StatementFileFormat.PDF -> processPdfJob(app, store, userId, job, stagedFiles.first())
                StatementFileFormat.IMAGES -> processImagesJob(app, store, userId, job, stagedFiles)
                StatementFileFormat.LEGACY_XLS -> failWithMessage(
                    store, userId, job, MultiFormatStatementParser.LEGACY_XLS_GUIDANCE
                )
                else -> processStructuredJob(store, userId, job, stagedFiles.first())
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "StatementImportWorker failed for job=$jobId", e)
            val msg = e.message.orEmpty().ifBlank { "Could not parse this statement." }
            store.saveJob(
                userId,
                (store.getJob(userId, jobId) ?: job).copy(
                    status = StatementImportStatus.FAILED,
                    statusMessage = msg,
                    errorMessage = msg,
                ),
            )
            Result.failure()
        }
    }

    private suspend fun processStructuredJob(
        store: StatementImportStore,
        userId: String,
        initialJob: StatementImportJob,
        file: File,
    ): Result {
        val startedAt = System.currentTimeMillis()
        val runningJob = initialJob.copy(
            status = StatementImportStatus.RUNNING,
            statusMessage = "Parsing ${initialJob.format.label} statement...",
            totalChunks = 1,
            chunks = listOf(
                ImportChunkState(
                    index = 0,
                    label = "${initialJob.format.label} file",
                    startIdx = 0,
                    endIdxExclusive = 1,
                    status = ImportChunkStatus.RUNNING,
                )
            ),
        )
        store.saveJob(userId, runningJob)

        val result = MultiFormatStatementParser.parseFile(file, initialJob.format, initialJob.currency)
        val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(50L)

        if (result.expenses.isEmpty() && result.credits.isEmpty()) {
            val err = result.errors.firstOrNull() ?: "No transactions found in this ${initialJob.format.label} file."
            return failWithMessage(store, userId, runningJob, err)
        }

        val payload = ImportChunkResultPayload(
            jobId = initialJob.jobId,
            chunkIndex = 0,
            expenses = result.expenses,
            credits = result.credits.map { QueuedCreditRow.from(it) },
            uncertainExpenseIds = result.uncertainExpenseIds.toList(),
            errors = result.errors,
        )
        store.saveChunkResult(userId, payload)

        val doneChunk = runningJob.chunks.first().copy(
            status = ImportChunkStatus.COMPLETED,
            durationMs = elapsed,
            expenseCount = payload.expenses.size,
            creditCount = payload.credits.size,
        )
        val finishedJob = runningJob.copy(
            chunks = listOf(doneChunk),
            completedChunks = 1,
            failedChunks = 0,
            foundExpenses = payload.expenses.size,
            foundCredits = payload.credits.size,
            avgChunkDurationMs = elapsed,
            etaSecondsRemaining = 0L,
            statusMessage = "Ready to review ${payload.expenses.size + payload.credits.size} transaction(s).",
        )
        finalizeToReviewQueue(store, userId, finishedJob, cleanStagedFiles = true)
        return Result.success()
    }

    private suspend fun processPdfJob(
        app: CasheroApplication,
        store: StatementImportStore,
        userId: String,
        initialJob: StatementImportJob,
        pdfFile: File,
    ): Result {
        val pageCount = PdfStatementParser.countPdfPagesSafe(pdfFile)
        if (pageCount <= 0) {
            return failWithMessage(
                store, userId, initialJob,
                "Could not open PDF pages. Make sure the PDF is not password-protected.",
            )
        }

        val pagesToProcess = min(pageCount, StatementImportLimits.MAX_PDF_PAGES)
        val warning = if (pageCount > StatementImportLimits.MAX_PDF_PAGES) {
            "Processed the first ${StatementImportLimits.MAX_PDF_PAGES} of $pageCount pages. Import a shorter range for the rest."
        } else initialJob.warningMessage

        val plannedChunks = if (initialJob.chunks.isNotEmpty()) {
            initialJob.chunks.map {
                if (it.status == ImportChunkStatus.RUNNING) it.copy(status = ImportChunkStatus.PENDING) else it
            }
        } else {
            StatementChunkPlanner.planPdfChunks(pagesToProcess)
        }

        val parallelism = chooseParallelism(app)
        val geminiAi = GeminiAiService()
        val setupJob = initialJob.copy(
            status = StatementImportStatus.RUNNING,
            totalPages = pagesToProcess,
            totalChunks = plannedChunks.size,
            chunks = plannedChunks,
            parallelism = parallelism,
            warningMessage = warning,
            statusMessage = "Splitting $pagesToProcess page(s) into ${plannedChunks.size} chunks...",
        )
        store.saveJob(userId, setupJob)

        return runParallelChunks(
            store = store,
            userId = userId,
            initialJob = setupJob,
            parallelism = parallelism,
        ) { chunk ->
            PdfStatementParser.parsePdfChunkFromFile(
                file = pdfFile,
                jobId = setupJob.jobId,
                chunkIndex = chunk.index,
                startPage = chunk.startIdx,
                endPageExclusive = chunk.endIdxExclusive,
                batchLabel = chunk.label,
                defaultCurrency = setupJob.currency,
                geminiAi = geminiAi,
            )
        }
    }

    private suspend fun processImagesJob(
        app: CasheroApplication,
        store: StatementImportStore,
        userId: String,
        initialJob: StatementImportJob,
        imageFiles: List<File>,
    ): Result {
        val cappedFiles = imageFiles.take(StatementImportLimits.MAX_IMAGES_PER_IMPORT)
        val plannedChunks = if (initialJob.chunks.isNotEmpty()) {
            initialJob.chunks.map {
                if (it.status == ImportChunkStatus.RUNNING) it.copy(status = ImportChunkStatus.PENDING) else it
            }
        } else {
            StatementChunkPlanner.planImageChunks(cappedFiles.size)
        }
        val parallelism = chooseParallelism(app)
        val geminiAi = GeminiAiService()
        val setupJob = initialJob.copy(
            status = StatementImportStatus.RUNNING,
            totalPages = cappedFiles.size,
            totalChunks = plannedChunks.size,
            chunks = plannedChunks,
            parallelism = parallelism,
            statusMessage = "Reading ${cappedFiles.size} statement image(s) in ${plannedChunks.size} chunk(s)...",
        )
        store.saveJob(userId, setupJob)

        return runParallelChunks(
            store = store,
            userId = userId,
            initialJob = setupJob,
            parallelism = parallelism,
        ) { chunk ->
            val slice = cappedFiles.subList(
                chunk.startIdx.coerceIn(0, cappedFiles.size),
                chunk.endIdxExclusive.coerceIn(0, cappedFiles.size),
            )
            PdfStatementParser.parseImageFilesChunk(
                files = slice,
                jobId = setupJob.jobId,
                chunkIndex = chunk.index,
                batchLabel = chunk.label,
                defaultCurrency = setupJob.currency,
                geminiAi = geminiAi,
            )
        }
    }

    private suspend fun runParallelChunks(
        store: StatementImportStore,
        userId: String,
        initialJob: StatementImportJob,
        parallelism: Int,
        executeChunk: suspend (ImportChunkState) -> ImportChunkResultPayload,
    ): Result {
        val stateMutex = Mutex()
        val semaphore = Semaphore(parallelism.coerceIn(2, 3))
        var currentJob = initialJob

        val pendingChunks = currentJob.chunks.filter { it.status != ImportChunkStatus.COMPLETED }
        coroutineScope {
            pendingChunks.map { chunk ->
                async {
                    semaphore.withPermit {
                        val latest = store.getJob(userId, initialJob.jobId)
                        if (latest == null || latest.cancelRequested || latest.stopAndReviewRequested || isStopped) {
                            return@withPermit
                        }

                        stateMutex.withLock {
                            val updatedChunks = currentJob.chunks.map {
                                if (it.index == chunk.index) it.copy(status = ImportChunkStatus.RUNNING) else it
                            }
                            currentJob = currentJob.copy(
                                chunks = updatedChunks,
                                statusMessage = "Parsing ${chunk.label} (${currentJob.completedChunks + currentJob.failedChunks + 1}/${currentJob.totalChunks})...",
                            )
                            store.saveJob(userId, currentJob)
                        }

                        val startMs = System.currentTimeMillis()
                        val outcome = runCatching { executeChunk(chunk) }
                        val durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(50L)

                        val checkAfter = store.getJob(userId, initialJob.jobId)
                        if (checkAfter == null || checkAfter.cancelRequested) {
                            return@withPermit
                        }

                        outcome.onSuccess { payload ->
                            store.saveChunkResult(userId, payload)
                            stateMutex.withLock {
                                val updatedChunks = currentJob.chunks.map {
                                    if (it.index == chunk.index) {
                                        it.copy(
                                            status = ImportChunkStatus.COMPLETED,
                                            durationMs = durationMs,
                                            expenseCount = payload.expenses.size,
                                            creditCount = payload.credits.size,
                                            errorMessage = "",
                                        )
                                    } else it
                                }
                                val completedCount = updatedChunks.count { it.status == ImportChunkStatus.COMPLETED }
                                val failedCount = updatedChunks.count { it.status == ImportChunkStatus.FAILED }
                                val remainingCount = (updatedChunks.size - completedCount - failedCount).coerceAtLeast(0)
                                val newAvg = ImportEtaEstimator.updateAverageDurationMs(currentJob.avgChunkDurationMs, durationMs)
                                val eta = ImportEtaEstimator.estimateRemainingSeconds(newAvg, remainingCount, parallelism)
                                val processedPages = updatedChunks
                                    .filter { it.status == ImportChunkStatus.COMPLETED || it.status == ImportChunkStatus.FAILED }
                                    .sumOf { (it.endIdxExclusive - it.startIdx).coerceAtLeast(0) }
                                val totalExp = updatedChunks.sumOf { it.expenseCount }
                                val totalCred = updatedChunks.sumOf { it.creditCount }

                                currentJob = currentJob.copy(
                                    chunks = updatedChunks,
                                    completedChunks = completedCount,
                                    failedChunks = failedCount,
                                    processedPages = processedPages,
                                    foundExpenses = totalExp,
                                    foundCredits = totalCred,
                                    avgChunkDurationMs = newAvg,
                                    etaSecondsRemaining = eta,
                                    isHidden = checkAfter.isHidden,
                                    stopAndReviewRequested = checkAfter.stopAndReviewRequested,
                                    statusMessage = "Finished ${chunk.label} (${totalExp + totalCred} found)",
                                )
                                store.saveJob(userId, currentJob)
                            }
                        }.onFailure { err ->
                            if (err is CancellationException) throw err
                            Log.w(TAG, "Chunk ${chunk.index} (${chunk.label}) failed: ${err.message}")
                            stateMutex.withLock {
                                val updatedChunks = currentJob.chunks.map {
                                    if (it.index == chunk.index) {
                                        it.copy(
                                            status = ImportChunkStatus.FAILED,
                                            durationMs = durationMs,
                                            errorMessage = err.message.orEmpty().ifBlank { "Chunk failed" }.take(200),
                                        )
                                    } else it
                                }
                                val completedCount = updatedChunks.count { it.status == ImportChunkStatus.COMPLETED }
                                val failedCount = updatedChunks.count { it.status == ImportChunkStatus.FAILED }
                                val remainingCount = (updatedChunks.size - completedCount - failedCount).coerceAtLeast(0)
                                val eta = ImportEtaEstimator.estimateRemainingSeconds(currentJob.avgChunkDurationMs, remainingCount, parallelism)
                                val processedPages = updatedChunks
                                    .filter { it.status == ImportChunkStatus.COMPLETED || it.status == ImportChunkStatus.FAILED }
                                    .sumOf { (it.endIdxExclusive - it.startIdx).coerceAtLeast(0) }

                                currentJob = currentJob.copy(
                                    chunks = updatedChunks,
                                    completedChunks = completedCount,
                                    failedChunks = failedCount,
                                    processedPages = processedPages,
                                    etaSecondsRemaining = eta,
                                    isHidden = checkAfter.isHidden,
                                    stopAndReviewRequested = checkAfter.stopAndReviewRequested,
                                    statusMessage = "Skipped ${chunk.label}; continuing...",
                                )
                                store.saveJob(userId, currentJob)
                            }
                        }
                    }
                }
            }.awaitAll()
        }

        val finalCheck = store.getJob(userId, initialJob.jobId) ?: currentJob
        if (finalCheck.cancelRequested) {
            store.deleteJobArtifacts(userId, initialJob.jobId, deleteReview = false)
            return Result.success()
        }

        val totalFound = currentJob.foundExpenses + currentJob.foundCredits
        if (totalFound == 0) {
            val firstErr = currentJob.chunks.firstOrNull { it.errorMessage.isNotBlank() }?.errorMessage
                ?: "No transactions could be read from this statement."
            return failWithMessage(store, userId, currentJob, firstErr)
        }

        val hasFailedChunks = currentJob.failedChunks > 0 && !finalCheck.stopAndReviewRequested
        finalizeToReviewQueue(
            store = store,
            userId = userId,
            job = currentJob.copy(
                isHidden = finalCheck.isHidden,
                stopAndReviewRequested = finalCheck.stopAndReviewRequested,
            ),
            cleanStagedFiles = !hasFailedChunks,
        )
        return Result.success()
    }

    private suspend fun finalizeToReviewQueue(
        store: StatementImportStore,
        userId: String,
        job: StatementImportJob,
        cleanStagedFiles: Boolean,
    ) {
        val chunkPayloads = store.getChunkResults(userId, job.jobId)
        val mergedExpenses = mutableListOf<Expense>()
        val seenExp = HashSet<String>()
        val mergedCredits = mutableListOf<QueuedCreditRow>()
        val seenCred = HashSet<String>()
        val uncertainIds = LinkedHashSet<String>()
        val errors = mutableListOf<String>()

        chunkPayloads.forEach { chunk ->
            chunk.expenses.forEach { exp ->
                val key = "${exp.date}|${exp.amountMinor}|${exp.note.trim().lowercase()}"
                if (seenExp.add(key)) mergedExpenses += exp
            }
            chunk.credits.forEach { cred ->
                val key = "${cred.date}|${cred.amountMinor}|${cred.description.trim().lowercase()}"
                if (seenCred.add(key)) mergedCredits += cred
            }
            uncertainIds += chunk.uncertainExpenseIds
            errors += chunk.errors
        }
        job.chunks.filter { it.status == ImportChunkStatus.FAILED && it.errorMessage.isNotBlank() }
            .forEach { errors += "${it.label}: ${it.errorMessage}" }

        val labelSuffix = if (job.stopAndReviewRequested) " (Partial)" else ""
        val reviewItem = StatementReviewQueueItem(
            jobId = job.jobId,
            fileName = job.fileName,
            sourceLabel = "${job.format.label}$labelSuffix",
            format = job.format,
            expenses = mergedExpenses,
            credits = mergedCredits,
            uncertainExpenseIds = uncertainIds.toList(),
            errors = errors,
            failedChunkCount = if (job.stopAndReviewRequested) 0 else job.failedChunks,
            warningMessage = job.warningMessage,
        )
        store.saveReviewItem(userId, reviewItem)

        val finishedJob = job.copy(
            status = StatementImportStatus.AWAITING_REVIEW,
            etaSecondsRemaining = 0L,
            foundExpenses = mergedExpenses.size,
            foundCredits = mergedCredits.size,
            statusMessage = "${reviewItem.totalTransactions} transaction(s) ready to review",
        )
        store.saveJob(userId, finishedJob)

        if (cleanStagedFiles) {
            store.cleanupStagedFilesOnly(job.jobId)
        }

        val count = reviewItem.totalTransactions
        val failedNote = if (reviewItem.failedChunkCount > 0) {
            " (${reviewItem.failedChunkCount} chunk(s) had errors)"
        } else ""
        NotificationHelper.postNotification(
            context = applicationContext,
            channelId = NotificationHelper.CHANNEL_IMPORTS,
            notificationId = job.jobId.hashCode(),
            title = "Bank statement ready to review",
            message = "$count transaction${if (count == 1) "" else "s"} from ${job.fileName}$failedNote. Tap to review and import.",
            highPriority = false,
            targetAction = NotificationHelper.ACTION_REVIEW_IMPORTS,
        )
    }

    private suspend fun failWithMessage(
        store: StatementImportStore,
        userId: String,
        job: StatementImportJob,
        message: String,
    ): Result {
        store.saveJob(
            userId,
            job.copy(
                status = StatementImportStatus.FAILED,
                statusMessage = message,
                errorMessage = message,
                etaSecondsRemaining = null,
            ),
        )
        store.cleanupStagedFilesOnly(job.jobId)
        return Result.failure()
    }

    private fun chooseParallelism(context: Context): Int {
        val am = context.getSystemService(ActivityManager::class.java)
        return if (am?.isLowRamDevice == true) {
            StatementImportLimits.LOW_MEMORY_PARALLEL_CHUNKS
        } else {
            StatementImportLimits.DEFAULT_PARALLEL_CHUNKS
        }
    }

    companion object {
        private const val TAG = "StatementImportWorker"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_JOB_ID = "job_id"

        fun uniqueWorkName(jobId: String): String = "cashero_statement_import_$jobId"

        fun enqueue(context: Context, userId: String, jobId: String) {
            val request = OneTimeWorkRequestBuilder<StatementImportWorker>()
                .setInputData(
                    workDataOf(
                        KEY_USER_ID to userId,
                        KEY_JOB_ID to jobId,
                    )
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                uniqueWorkName(jobId),
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun cancel(context: Context, jobId: String) {
            WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(jobId))
        }
    }
}

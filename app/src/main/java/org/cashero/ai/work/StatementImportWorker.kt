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
import org.cashero.ai.data.PdfTextExtractor
import org.cashero.ai.data.StatementImportLiveBus
import org.cashero.ai.data.StatementImportStore
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ImportChunkMode
import org.cashero.ai.domain.ImportChunkResultPayload
import org.cashero.ai.domain.ImportChunkState
import org.cashero.ai.domain.ImportChunkStatus
import org.cashero.ai.domain.ImportEtaEstimator
import org.cashero.ai.domain.MultiFormatStatementParser
import org.cashero.ai.domain.PdfTextStatementParser
import org.cashero.ai.domain.QueuedCreditRow
import org.cashero.ai.domain.StatementChunkPlanner
import org.cashero.ai.domain.StatementFileFormat
import org.cashero.ai.domain.StatementImportJob
import org.cashero.ai.domain.StatementImportLimits
import org.cashero.ai.domain.StatementImportStatus
import org.cashero.ai.domain.StatementReportedTotals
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
        val store = StatementImportStore(
            metadataDao = app.database.importMetadataDao(),
            importJobDao = app.database.importJobDao(),
            appContext = applicationContext,
        )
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
        val runningJob = store.saveWorkerProgressJob(
            userId,
            initialJob.copy(
                status = StatementImportStatus.RUNNING,
                statusMessage = "Reading transactions...",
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
            ),
        )
        if (runningJob.cancelRequested) {
            store.deleteJobArtifacts(userId, initialJob.jobId, deleteReview = false)
            return Result.success()
        }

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

        val parallelism = chooseParallelism(app)
        val geminiAi = GeminiAiService()

        // Resuming or retrying an existing hybrid job: reuse saved chunk plan and modes.
        if (initialJob.chunks.isNotEmpty()) {
            val resumedChunks = initialJob.chunks.map {
                if (it.status == ImportChunkStatus.RUNNING) it.copy(status = ImportChunkStatus.PENDING) else it
            }
            val resumeJob = initialJob.copy(
                status = StatementImportStatus.RUNNING,
                totalPages = pagesToProcess,
                totalChunks = resumedChunks.size,
                chunks = resumedChunks,
                parallelism = parallelism,
                warningMessage = warning,
                statusMessage = "Retrying remaining statement chunk(s)...",
            )
            store.saveJob(userId, resumeJob)
            return executeHybridPdfChunks(app, store, userId, resumeJob, pdfFile, parallelism, geminiAi)
        }

        // Phase 1: Fast on-device embedded text extraction + local rule parsing (0 AI calls).
        store.saveJob(
            userId,
            initialJob.copy(
                status = StatementImportStatus.RUNNING,
                totalPages = pagesToProcess,
                parallelism = parallelism,
                warningMessage = warning,
                statusMessage = "Reading $pagesToProcess PDF page(s) locally...",
            ),
        )

        val localStartMs = System.currentTimeMillis()
        val extractedPages = PdfTextExtractor.extractPagesText(app, pdfFile, pagesToProcess).getOrNull()
        val reportedTotals = if (!extractedPages.isNullOrEmpty()) {
            PdfTextStatementParser.extractStatementTotals(extractedPages, initialJob.currency)
        } else {
            StatementReportedTotals()
        }

        val localExpenses = mutableListOf<Expense>()
        val localCredits = mutableListOf<QueuedCreditRow>()
        val localUncertainIds = mutableListOf<String>()
        val localPageIndices = mutableListOf<Int>()
        val textAiPages = mutableListOf<Pair<Int, String>>()
        val imageAiPageIndices = mutableListOf<Int>()
        var skippedSummaryPages = 0

        if (extractedPages != null && extractedPages.isNotEmpty()) {
            for (p in 0 until min(pagesToProcess, extractedPages.size)) {
                val pageText = extractedPages[p]
                if (PdfTextStatementParser.isUsableExtractedText(pageText)) {
                    val localRes = PdfTextStatementParser.parseExtractedPageText(pageText, initialJob.currency)
                    when {
                        localRes.isConfident -> {
                            localPageIndices += p
                            localExpenses += localRes.expenses
                            localCredits += localRes.credits.map { QueuedCreditRow.from(it) }
                            localUncertainIds += localRes.uncertainExpenseIds
                        }
                        localRes.isLikelyNonTransactionPage -> skippedSummaryPages++
                        else -> textAiPages += (p to pageText)
                    }
                } else {
                    imageAiPageIndices += p
                }
            }
            for (p in extractedPages.size until pagesToProcess) {
                imageAiPageIndices += p
            }
        } else {
            for (p in 0 until pagesToProcess) {
                imageAiPageIndices += p
            }
        }

        val localDurationMs = (System.currentTimeMillis() - localStartMs).coerceAtLeast(50L)
        val chunks = mutableListOf<ImportChunkState>()
        var nextIdx = 0

        if (localExpenses.isNotEmpty() || localCredits.isNotEmpty()) {
            val localChunkIdx = nextIdx++
            store.saveChunkResult(
                userId,
                ImportChunkResultPayload(
                    jobId = initialJob.jobId,
                    chunkIndex = localChunkIdx,
                    expenses = localExpenses,
                    credits = localCredits,
                    uncertainExpenseIds = localUncertainIds,
                ),
            )
            chunks += ImportChunkState(
                index = localChunkIdx,
                label = "Fast text (${localPageIndices.size}p)",
                startIdx = 0,
                endIdxExclusive = localPageIndices.size,
                status = ImportChunkStatus.COMPLETED,
                durationMs = localDurationMs,
                expenseCount = localExpenses.size,
                creditCount = localCredits.size,
                mode = ImportChunkMode.LOCAL_TEXT,
                pageIndices = localPageIndices.toList(),
            )
        }

        // Phase 2: Group digital pages needing AI into compact text-only fallback chunks.
        var curTextPages = mutableListOf<Int>()
        var curTextChars = 0
        fun flushTextChunk() {
            if (curTextPages.isEmpty()) return
            val label = formatPagesLabel("Text AI", curTextPages)
            chunks += ImportChunkState(
                index = nextIdx++,
                label = label,
                startIdx = curTextPages.first(),
                endIdxExclusive = curTextPages.last() + 1,
                mode = ImportChunkMode.TEXT_AI,
                pageIndices = curTextPages.toList(),
            )
            curTextPages = mutableListOf()
            curTextChars = 0
        }
        for ((pageIdx, pageText) in textAiPages) {
            val len = pageText.length
            if (curTextPages.isNotEmpty() && (curTextPages.size >= 3 || curTextChars + len > TEXT_AI_CHUNK_MAX_CHARS)) {
                flushTextChunk()
            }
            curTextPages += pageIdx
            curTextChars += len
        }
        flushTextChunk()

        // Phase 3: Group scanned/image-only pages into bitmap AI fallback chunks.
        imageAiPageIndices.chunked(StatementImportLimits.PDF_PAGES_PER_CHUNK).forEach { slice ->
            chunks += ImportChunkState(
                index = nextIdx++,
                label = formatPagesLabel("Image AI", slice),
                startIdx = slice.first(),
                endIdxExclusive = slice.last() + 1,
                mode = ImportChunkMode.IMAGE_AI,
                pageIndices = slice,
            )
        }

        val summary = buildHybridSummary(
            localPages = localPageIndices.size,
            textAiPages = textAiPages.size,
            imageAiPages = imageAiPageIndices.size,
            skippedPages = skippedSummaryPages,
        )
        val completedCount = chunks.count { it.status == ImportChunkStatus.COMPLETED }
        val localTxCount = localExpenses.size + localCredits.size

        if (chunks.isEmpty()) {
            return failWithMessage(
                store, userId, initialJob.copy(parseSummary = summary),
                "No transactions could be read from this PDF statement.",
            )
        }

        val setupJob = initialJob.copy(
            status = StatementImportStatus.RUNNING,
            totalPages = pagesToProcess,
            processedPages = localPageIndices.size + skippedSummaryPages,
            totalChunks = chunks.size,
            completedChunks = completedCount,
            failedChunks = 0,
            foundExpenses = localExpenses.size,
            foundCredits = localCredits.size,
            avgChunkDurationMs = 0L, // Keep ETA calibrated exclusively to remaining AI chunks.
            chunks = chunks,
            parallelism = parallelism,
            warningMessage = warning,
            parseSummary = summary,
            reportedTotalDebitsMinor = reportedTotals.totalDebitsMinor ?: initialJob.reportedTotalDebitsMinor,
            reportedTotalCreditsMinor = reportedTotals.totalCreditsMinor ?: initialJob.reportedTotalCreditsMinor,
            statusMessage = when {
                completedCount == chunks.size -> "Done reading ($localTxCount found)"
                completedCount > 0 -> "Read ${localPageIndices.size}p locally ($localTxCount found). Analyzing ${chunks.size - completedCount} more section(s)..."
                else -> "Analyzing ${chunks.size} section(s)..."
            },
        )
        val persistedSetupJob = store.saveWorkerProgressJob(userId, setupJob)
        if (persistedSetupJob.cancelRequested) {
            store.deleteJobArtifacts(userId, initialJob.jobId, deleteReview = false)
            return Result.success()
        }

        // All digital pages parsed locally with zero AI calls needed!
        if (completedCount == chunks.size) {
            finalizeToReviewQueue(store, userId, persistedSetupJob, cleanStagedFiles = true)
            return Result.success()
        }

        return executeHybridPdfChunks(app, store, userId, persistedSetupJob, pdfFile, parallelism, geminiAi)
    }

    private suspend fun executeHybridPdfChunks(
        app: CasheroApplication,
        store: StatementImportStore,
        userId: String,
        job: StatementImportJob,
        pdfFile: File,
        parallelism: Int,
        geminiAi: GeminiAiService,
    ): Result = runParallelChunks(
        store = store,
        userId = userId,
        initialJob = job,
        parallelism = parallelism,
    ) { chunk ->
        val indices = chunk.pageIndices.ifEmpty { (chunk.startIdx until chunk.endIdxExclusive).toList() }
        when (chunk.mode) {
            ImportChunkMode.TEXT_AI -> {
                val text = PdfTextExtractor.extractSelectedPagesText(app, pdfFile, indices).getOrNull().orEmpty()
                if (text.isNotBlank()) {
                    PdfStatementParser.parseTextChunkWithAutoSplit(
                        text = text,
                        jobId = job.jobId,
                        chunkIndex = chunk.index,
                        batchLabel = chunk.label,
                        defaultCurrency = job.currency,
                        geminiAi = geminiAi,
                    )
                } else {
                    PdfStatementParser.parsePdfPagesListFromFile(
                        file = pdfFile,
                        jobId = job.jobId,
                        chunkIndex = chunk.index,
                        pageIndices = indices,
                        batchLabel = chunk.label,
                        defaultCurrency = job.currency,
                        geminiAi = geminiAi,
                    )
                }
            }
            ImportChunkMode.IMAGE_AI -> {
                PdfStatementParser.parsePdfPagesListFromFile(
                    file = pdfFile,
                    jobId = job.jobId,
                    chunkIndex = chunk.index,
                    pageIndices = indices,
                    batchLabel = chunk.label,
                    defaultCurrency = job.currency,
                    geminiAi = geminiAi,
                )
            }
            else -> {
                PdfStatementParser.parsePdfChunkFromFile(
                    file = pdfFile,
                    jobId = job.jobId,
                    chunkIndex = chunk.index,
                    startPage = chunk.startIdx,
                    endPageExclusive = chunk.endIdxExclusive,
                    batchLabel = chunk.label,
                    defaultCurrency = job.currency,
                    geminiAi = geminiAi,
                )
            }
        }
    }

    private fun formatPagesLabel(prefix: String, zeroBasedPages: List<Int>): String {
        if (zeroBasedPages.isEmpty()) return prefix
        val first = zeroBasedPages.first() + 1
        val last = zeroBasedPages.last() + 1
        val isContiguous = zeroBasedPages.size == (last - first + 1)
        return when {
            zeroBasedPages.size == 1 -> "$prefix p.$first"
            isContiguous -> "$prefix p.$first-$last"
            else -> "$prefix p.${zeroBasedPages.joinToString(",") { (it + 1).toString() }.take(24)}"
        }
    }

    private fun buildHybridSummary(
        localPages: Int,
        textAiPages: Int,
        imageAiPages: Int,
        skippedPages: Int,
    ): String {
        val parts = mutableListOf<String>()
        if (localPages > 0) parts += "Fast text: ${localPages}p"
        if (textAiPages > 0) parts += "Text AI: ${textAiPages}p"
        if (imageAiPages > 0) parts += "Image AI: ${imageAiPages}p"
        if (parts.isEmpty() && skippedPages > 0) parts += "No transaction pages"
        return parts.joinToString(" · ")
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
        val persistedSetupJob = store.saveWorkerProgressJob(userId, setupJob)
        if (persistedSetupJob.cancelRequested) {
            store.deleteJobArtifacts(userId, initialJob.jobId, deleteReview = false)
            return Result.success()
        }

        return runParallelChunks(
            store = store,
            userId = userId,
            initialJob = persistedSetupJob,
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
                                isHidden = latest.isHidden,
                                stopAndReviewRequested = latest.stopAndReviewRequested,
                                statusMessage = if (chunk.mode == ImportChunkMode.IMAGE_AI) {
                                    "Analyzing scanned ${chunk.label.lowercase()} (${currentJob.completedChunks + currentJob.failedChunks + 1}/${currentJob.totalChunks})..."
                                } else {
                                    "Reading ${chunk.label.lowercase()} (${currentJob.completedChunks + currentJob.failedChunks + 1}/${currentJob.totalChunks})..."
                                },
                            )
                            StatementImportLiveBus.publish(userId, currentJob)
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
                                    .sumOf {
                                        if (it.pageIndices.isNotEmpty()) it.pageIndices.size
                                        else (it.endIdxExclusive - it.startIdx).coerceAtLeast(0)
                                    }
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
                                currentJob = store.saveWorkerProgressJob(userId, currentJob)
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
                                    .sumOf {
                                        if (it.pageIndices.isNotEmpty()) it.pageIndices.size
                                        else (it.endIdxExclusive - it.startIdx).coerceAtLeast(0)
                                    }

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
                                currentJob = store.saveWorkerProgressJob(userId, currentJob)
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
        val modeNote = when {
            job.parseSummary.isNotBlank() -> " · ${job.parseSummary}"
            else -> ""
        }
        val reviewItem = StatementReviewQueueItem(
            jobId = job.jobId,
            fileName = job.fileName,
            sourceLabel = "${job.format.label}$labelSuffix$modeNote",
            format = job.format,
            expenses = mergedExpenses,
            credits = mergedCredits,
            uncertainExpenseIds = uncertainIds.toList(),
            errors = errors,
            failedChunkCount = if (job.stopAndReviewRequested) 0 else job.failedChunks,
            warningMessage = job.warningMessage,
            reportedTotalDebitsMinor = job.reportedTotalDebitsMinor,
            reportedTotalCreditsMinor = job.reportedTotalCreditsMinor,
        )
        val latestBeforeStage = store.getJob(userId, job.jobId) ?: job
        if (latestBeforeStage.cancelRequested) {
            store.deleteJobArtifacts(userId, job.jobId, deleteReview = false)
            return
        }
        store.saveReviewItem(userId, reviewItem)

        val finishedJob = job.copy(
            status = StatementImportStatus.AWAITING_REVIEW,
            etaSecondsRemaining = 0L,
            foundExpenses = mergedExpenses.size,
            foundCredits = mergedCredits.size,
            isHidden = latestBeforeStage.isHidden,
            stopAndReviewRequested = latestBeforeStage.stopAndReviewRequested,
            statusMessage = "${reviewItem.totalTransactions} transaction(s) ready to review",
        )
        store.saveWorkerProgressJob(userId, finishedJob)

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
        private const val TEXT_AI_CHUNK_MAX_CHARS = 5_000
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

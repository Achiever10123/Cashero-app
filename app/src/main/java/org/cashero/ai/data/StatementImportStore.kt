package org.cashero.ai.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.cashero.ai.domain.ImportChunkResultPayload
import org.cashero.ai.domain.ImportHistoryBatch
import org.cashero.ai.domain.SavedSenderRule
import org.cashero.ai.domain.StatementImportAnalyzer
import org.cashero.ai.domain.StatementImportJob
import org.cashero.ai.domain.StatementImportLimits
import org.cashero.ai.domain.StatementReviewQueueItem
import java.io.File
import java.io.FileOutputStream

/**
 * Durable local store for background statement import jobs, per-chunk checkpoints,
 * private staged files, and queued review results.
 *
 * Uses [RecordCollections.STATEMENT_IMPORT_JOBS] which is excluded from the main
 * workspace ledger query so large import states never slow down Dashboard or History.
 */
class StatementImportStore(
    private val dao: WorkspaceDao,
    private val appContext: Context,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun jobKey(jobId: String): String = "job|$jobId"
    private fun chunkKey(jobId: String, chunkIndex: Int): String = "chunk|$jobId|$chunkIndex"
    private fun reviewKey(jobId: String): String = "review|$jobId"

    private fun safeUser(userId: String): String = userId.trim().ifEmpty { GUEST_USER_ID }

    fun stagingDirForJob(jobId: String): File =
        File(appContext.filesDir, "pending_imports/$jobId").apply { mkdirs() }

    suspend fun copyUrisToPrivateStorage(
        jobId: String,
        uris: List<Uri>,
    ): Pair<List<File>, Long> = withContext(Dispatchers.IO) {
        val dir = stagingDirForJob(jobId)
        val copiedFiles = mutableListOf<File>()
        var totalBytes = 0L

        uris.forEachIndexed { idx, uri ->
            val displayName = resolveDisplayName(uri) ?: "statement_$idx"
            val ext = displayName.substringAfterLast('.', "").lowercase().replace(Regex("[^a-z0-9]"), "")
            val safeName = if (ext.isNotBlank()) "part_$idx.$ext" else "part_$idx.bin"
            val dest = File(dir, safeName)
            val input = appContext.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open selected file.")
            val written = input.use { src ->
                FileOutputStream(dest).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    var fileBytes = 0L
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        fileBytes += read
                        if (totalBytes + fileBytes > StatementImportLimits.MAX_FILE_BYTES) {
                            throw IllegalArgumentException("Selected files exceed the 75 MB limit.")
                        }
                        out.write(buffer, 0, read)
                    }
                    fileBytes
                }
            }
            if (written <= 0L) {
                runCatching { dest.delete() }
            } else {
                totalBytes += written
                copiedFiles += dest
            }
        }
        copiedFiles to totalBytes
    }

    fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    fun readHeaderBytes(file: File, maxBytes: Int = 512): ByteArray {
        return runCatching {
            file.inputStream().use { input ->
                val buf = ByteArray(maxBytes)
                val read = input.read(buf)
                if (read <= 0) ByteArray(0) else buf.copyOf(read)
            }
        }.getOrDefault(ByteArray(0))
    }

    fun observeJobs(userId: String): Flow<List<StatementImportJob>> =
        dao.observeCollection(safeUser(userId), RecordCollections.STATEMENT_IMPORT_JOBS, isDemo = false)
            .map { entities ->
                entities.filter { it.recordId.startsWith("job|") }
                    .mapNotNull { runCatching { json.decodeFromString<StatementImportJob>(it.payloadJson) }.getOrNull() }
                    .sortedByDescending { it.updatedAt }
            }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    fun observeActiveJob(userId: String): Flow<StatementImportJob?> =
        observeJobs(userId).map { jobs -> jobs.firstOrNull { it.isActive } }.distinctUntilChanged()

    fun observeReviewQueue(userId: String): Flow<List<StatementReviewQueueItem>> =
        dao.observeCollection(safeUser(userId), RecordCollections.STATEMENT_IMPORT_JOBS, isDemo = false)
            .map { entities ->
                entities.filter { it.recordId.startsWith("review|") }
                    .mapNotNull { runCatching { json.decodeFromString<StatementReviewQueueItem>(it.payloadJson) }.getOrNull() }
                    .sortedByDescending { it.createdAt }
            }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    suspend fun saveJob(userId: String, job: StatementImportJob) {
        val updated = job.copy(updatedAt = System.currentTimeMillis())
        dao.upsertRecord(
            WorkspaceRecordEntity(
                userId = safeUser(userId),
                collection = RecordCollections.STATEMENT_IMPORT_JOBS,
                recordId = jobKey(job.jobId),
                isDemo = false,
                payloadJson = json.encodeToString(updated),
                updatedAt = updated.updatedAt,
            )
        )
    }

    suspend fun getJob(userId: String, jobId: String): StatementImportJob? {
        val all = dao.getRecordsByCollection(safeUser(userId), RecordCollections.STATEMENT_IMPORT_JOBS, isDemo = false)
        val raw = all.firstOrNull { it.recordId == jobKey(jobId) }?.payloadJson ?: return null
        return runCatching { json.decodeFromString<StatementImportJob>(raw) }.getOrNull()
    }

    suspend fun saveChunkResult(userId: String, payload: ImportChunkResultPayload) {
        dao.upsertRecord(
            WorkspaceRecordEntity(
                userId = safeUser(userId),
                collection = RecordCollections.STATEMENT_IMPORT_JOBS,
                recordId = chunkKey(payload.jobId, payload.chunkIndex),
                isDemo = false,
                payloadJson = json.encodeToString(payload),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun getChunkResults(userId: String, jobId: String): List<ImportChunkResultPayload> {
        val prefix = "chunk|$jobId|"
        val all = dao.getRecordsByCollection(safeUser(userId), RecordCollections.STATEMENT_IMPORT_JOBS, isDemo = false)
        return all.filter { it.recordId.startsWith(prefix) }
            .mapNotNull { runCatching { json.decodeFromString<ImportChunkResultPayload>(it.payloadJson) }.getOrNull() }
            .sortedBy { it.chunkIndex }
    }

    suspend fun clearChunkResults(userId: String, jobId: String) {
        val prefix = "chunk|$jobId|"
        val user = safeUser(userId)
        val all = dao.getRecordsByCollection(user, RecordCollections.STATEMENT_IMPORT_JOBS, isDemo = false)
        all.filter { it.recordId.startsWith(prefix) }.forEach {
            dao.deleteRecord(user, RecordCollections.STATEMENT_IMPORT_JOBS, it.recordId, false)
        }
    }

    suspend fun saveReviewItem(userId: String, item: StatementReviewQueueItem) {
        dao.upsertRecord(
            WorkspaceRecordEntity(
                userId = safeUser(userId),
                collection = RecordCollections.STATEMENT_IMPORT_JOBS,
                recordId = reviewKey(item.jobId),
                isDemo = false,
                payloadJson = json.encodeToString(item),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun getReviewItem(userId: String, jobId: String): StatementReviewQueueItem? {
        val all = dao.getRecordsByCollection(safeUser(userId), RecordCollections.STATEMENT_IMPORT_JOBS, isDemo = false)
        val raw = all.firstOrNull { it.recordId == reviewKey(jobId) }?.payloadJson ?: return null
        return runCatching { json.decodeFromString<StatementReviewQueueItem>(raw) }.getOrNull()
    }

    suspend fun deleteReviewItem(userId: String, jobId: String) {
        dao.deleteRecord(safeUser(userId), RecordCollections.STATEMENT_IMPORT_JOBS, reviewKey(jobId), false)
        deleteJobArtifacts(userId, jobId, deleteReview = false)
    }

    suspend fun deleteJobArtifacts(
        userId: String,
        jobId: String,
        deleteReview: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        clearChunkResults(userId, jobId)
        if (deleteReview) {
            dao.deleteRecord(safeUser(userId), RecordCollections.STATEMENT_IMPORT_JOBS, reviewKey(jobId), false)
        }
        runCatching { File(appContext.filesDir, "pending_imports/$jobId").deleteRecursively() }
    }

    suspend fun cleanupStagedFilesOnly(jobId: String) = withContext(Dispatchers.IO) {
        runCatching { File(appContext.filesDir, "pending_imports/$jobId").deleteRecursively() }
    }

    private fun senderRulesKey(): String = "rules|credit_senders"

    suspend fun getSenderRules(userId: String): Map<String, SavedSenderRule> {
        val all = dao.getRecordsByCollection(safeUser(userId), RecordCollections.STATEMENT_IMPORT_JOBS, isDemo = false)
        val raw = all.firstOrNull { it.recordId == senderRulesKey() }?.payloadJson ?: return emptyMap()
        return runCatching {
            val list = json.decodeFromString<List<SavedSenderRule>>(raw)
            list.associateBy { it.senderKey }
        }.getOrDefault(emptyMap())
    }

    suspend fun saveSenderRules(userId: String, rules: Map<String, SavedSenderRule>) {
        val capped = rules.values
            .filter { it.senderKey.isNotBlank() }
            .sortedByDescending { it.updatedAt }
            .take(StatementImportAnalyzer.MAX_SAVED_SENDER_RULES)
        dao.upsertRecord(
            WorkspaceRecordEntity(
                userId = safeUser(userId),
                collection = RecordCollections.STATEMENT_IMPORT_JOBS,
                recordId = senderRulesKey(),
                isDemo = false,
                payloadJson = json.encodeToString(capped),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    fun observeSenderRules(userId: String): Flow<List<SavedSenderRule>> =
        dao.observeCollection(safeUser(userId), RecordCollections.STATEMENT_IMPORT_JOBS, isDemo = false)
            .map { entities ->
                val raw = entities.firstOrNull { it.recordId == senderRulesKey() }?.payloadJson
                    ?: return@map emptyList()
                runCatching { json.decodeFromString<List<SavedSenderRule>>(raw) }
                    .getOrDefault(emptyList())
                    .sortedByDescending { it.updatedAt }
            }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    private fun importHistoryKey(batchId: String): String = "history|$batchId"

    fun observeImportHistory(userId: String): Flow<List<ImportHistoryBatch>> =
        dao.observeCollection(safeUser(userId), RecordCollections.STATEMENT_IMPORT_JOBS, isDemo = false)
            .map { entities ->
                entities.filter { it.recordId.startsWith("history|") }
                    .mapNotNull { runCatching { json.decodeFromString<ImportHistoryBatch>(it.payloadJson) }.getOrNull() }
                    .sortedByDescending { it.savedAtMs }
            }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    suspend fun saveImportHistoryBatch(userId: String, batch: ImportHistoryBatch) {
        val user = safeUser(userId)
        dao.upsertRecord(
            WorkspaceRecordEntity(
                userId = user,
                collection = RecordCollections.STATEMENT_IMPORT_JOBS,
                recordId = importHistoryKey(batch.batchId),
                isDemo = false,
                payloadJson = json.encodeToString(batch),
                updatedAt = batch.savedAtMs,
            )
        )
        // Cap history to 50 most recent batches
        val all = dao.getRecordsByCollection(user, RecordCollections.STATEMENT_IMPORT_JOBS, isDemo = false)
            .filter { it.recordId.startsWith("history|") }
            .sortedByDescending { it.updatedAt }
        if (all.size > 50) {
            all.drop(50).forEach {
                dao.deleteRecord(user, RecordCollections.STATEMENT_IMPORT_JOBS, it.recordId, false)
            }
        }
    }

    suspend fun deleteImportHistoryBatch(userId: String, batchId: String) {
        dao.deleteRecord(safeUser(userId), RecordCollections.STATEMENT_IMPORT_JOBS, importHistoryKey(batchId), false)
    }
}

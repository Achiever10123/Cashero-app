package org.cashero.ai.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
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
 * Lightweight in-memory live progress bus for active statement imports.
 * Allows parallel worker chunks to publish transient status updates without
 * triggering SQLite writes on every chunk start.
 */
object StatementImportLiveBus {
    private val liveJobs = MutableStateFlow<Map<String, StatementImportJob>>(emptyMap())

    private fun key(userId: String, jobId: String): String = "${userId.trim().ifEmpty { GUEST_USER_ID }}|$jobId"

    fun publish(userId: String, job: StatementImportJob) {
        val k = key(userId, job.jobId)
        liveJobs.update { current ->
            val existing = current[k]
            if (existing != null && existing.sameDisplayState(job)) {
                current
            } else {
                current + (k to job)
            }
        }
    }

    fun clear(userId: String, jobId: String) {
        val k = key(userId, jobId)
        liveJobs.update { current ->
            if (k !in current) current else current - k
        }
    }

    fun clearForUser(userId: String) {
        val prefix = "${userId.trim().ifEmpty { GUEST_USER_ID }}|"
        liveJobs.update { current ->
            current.filterKeys { !it.startsWith(prefix) }
        }
    }

    fun observeForUser(userId: String): Flow<Map<String, StatementImportJob>> {
        val prefix = "${userId.trim().ifEmpty { GUEST_USER_ID }}|"
        return liveJobs
            .map { map ->
                map.entries
                    .filter { it.key.startsWith(prefix) }
                    .associate { it.value.jobId to it.value }
            }
            .distinctUntilChanged { oldMap, newMap ->
                if (oldMap.size != newMap.size) return@distinctUntilChanged false
                oldMap.all { (id, job) -> job.sameDisplayState(newMap[id]) }
            }
    }
}

/**
 * Durable local store for background statement import jobs, file-based chunk checkpoints,
 * private staged files, review queue items, import history, and saved sender rules.
 *
 * Completely decoupled from `workspace_records` via dedicated `import_jobs` and
 * `import_metadata` tables plus private JSON chunk files.
 */
class StatementImportStore(
    private val metadataDao: ImportMetadataDao,
    private val importJobDao: ImportJobDao,
    private val appContext: Context,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun reviewKey(jobId: String): String = "review|$jobId"
    private fun importHistoryKey(batchId: String): String = "history|$batchId"
    private fun senderRulesKey(): String = "rules|credit_senders"

    private fun safeUser(userId: String): String = userId.trim().ifEmpty { GUEST_USER_ID }

    private fun sanitizeSegment(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "default" }

    fun stagingDirForJob(jobId: String): File {
        val root = File(appContext.filesDir, "pending_imports")
        val target = File(root, sanitizeSegment(jobId))
        val canonicalRoot = root.canonicalFile
        val canonicalTarget = target.canonicalFile
        require(canonicalTarget.path.startsWith(canonicalRoot.path)) {
            "Invalid import job directory."
        }
        return canonicalTarget.apply { mkdirs() }
    }

    private fun chunksDirForJob(jobId: String): File =
        File(stagingDirForJob(jobId), "chunks").apply { mkdirs() }

    private fun chunkFileFor(jobId: String, chunkIndex: Int): File {
        val dir = chunksDirForJob(jobId)
        val safeIdx = chunkIndex.coerceAtLeast(0)
        return File(dir, "chunk_$safeIdx.json")
    }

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
        importJobDao.observeJobs(safeUser(userId))
            .map { entities ->
                entities
                    .mapNotNull { runCatching { json.decodeFromString<StatementImportJob>(it.payloadJson) }.getOrNull() }
                    .sortedByDescending { it.updatedAt }
            }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged { oldList, newList ->
                if (oldList.size != newList.size) return@distinctUntilChanged false
                oldList.indices.all { i -> oldList[i].sameDisplayState(newList[i]) }
            }

    fun observeActiveJob(userId: String): Flow<StatementImportJob?> =
        observeJobs(userId)
            .map { jobs -> jobs.firstOrNull { it.isActive } }
            .distinctUntilChanged { oldJob, newJob ->
                when {
                    oldJob == null && newJob == null -> true
                    oldJob == null || newJob == null -> false
                    else -> oldJob.sameDisplayState(newJob)
                }
            }

    fun observeReviewQueue(userId: String): Flow<List<StatementReviewQueueItem>> =
        metadataDao.observeByPrefix(safeUser(userId), "review|")
            .map { entities ->
                entities
                    .mapNotNull { runCatching { json.decodeFromString<StatementReviewQueueItem>(it.payloadJson) }.getOrNull() }
                    .sortedByDescending { it.createdAt }
            }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    suspend fun saveJob(userId: String, job: StatementImportJob) {
        val user = safeUser(userId)
        val updated = job.copy(updatedAt = System.currentTimeMillis())
        importJobDao.upsertJob(
            ImportJobEntity(
                userId = user,
                jobId = job.jobId,
                payloadJson = json.encodeToString(updated),
                updatedAt = updated.updatedAt,
            )
        )
        if (updated.isActive) {
            StatementImportLiveBus.publish(user, updated)
        } else {
            StatementImportLiveBus.clear(user, updated.jobId)
        }
    }

    /**
     * Saves worker progress while preserving user-controlled flags (`isHidden`,
     * `cancelRequested`, `stopAndReviewRequested`) read from the latest persisted row.
     */
    suspend fun saveWorkerProgressJob(userId: String, job: StatementImportJob): StatementImportJob {
        val existing = getJob(userId, job.jobId)
        val merged = if (existing != null) {
            job.copy(
                isHidden = existing.isHidden,
                cancelRequested = existing.cancelRequested,
                stopAndReviewRequested = existing.stopAndReviewRequested,
            )
        } else {
            job
        }
        saveJob(userId, merged)
        return merged
    }

    suspend fun getJob(userId: String, jobId: String): StatementImportJob? {
        val entity = importJobDao.getJob(safeUser(userId), jobId) ?: return null
        return runCatching { json.decodeFromString<StatementImportJob>(entity.payloadJson) }.getOrNull()
    }

    suspend fun saveChunkResult(userId: String, payload: ImportChunkResultPayload) = withContext(Dispatchers.IO) {
        val target = chunkFileFor(payload.jobId, payload.chunkIndex)
        val tmp = File(target.parentFile, "${target.name}.tmp")
        val encoded = json.encodeToString(payload)
        tmp.writeText(encoded, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(encoded, Charsets.UTF_8)
            runCatching { tmp.delete() }
        }
    }

    suspend fun getChunkResults(userId: String, jobId: String): List<ImportChunkResultPayload> =
        withContext(Dispatchers.IO) {
            val dir = File(stagingDirForJob(jobId), "chunks")
            if (dir.exists()) {
                dir.listFiles { f -> f.isFile && f.name.startsWith("chunk_") && f.name.endsWith(".json") }
                    .orEmpty()
                    .mapNotNull { file ->
                        runCatching {
                            json.decodeFromString<ImportChunkResultPayload>(file.readText(Charsets.UTF_8))
                        }.getOrNull()
                    }
                    .sortedBy { it.chunkIndex }
            } else emptyList()
        }

    suspend fun clearChunkResults(userId: String, jobId: String) = withContext(Dispatchers.IO) {
        runCatching { File(stagingDirForJob(jobId), "chunks").deleteRecursively() }
    }

    suspend fun saveReviewItem(userId: String, item: StatementReviewQueueItem) {
        metadataDao.upsert(
            ImportMetadataEntity(
                userId = safeUser(userId),
                recordId = reviewKey(item.jobId),
                payloadJson = json.encodeToString(item),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun getReviewItem(userId: String, jobId: String): StatementReviewQueueItem? {
        val raw = metadataDao.getById(safeUser(userId), reviewKey(jobId))?.payloadJson ?: return null
        return runCatching { json.decodeFromString<StatementReviewQueueItem>(raw) }.getOrNull()
    }

    suspend fun deleteReviewItem(userId: String, jobId: String) {
        metadataDao.deleteById(safeUser(userId), reviewKey(jobId))
        deleteJobArtifacts(userId, jobId, deleteReview = false)
    }

    suspend fun deleteJobArtifacts(
        userId: String,
        jobId: String,
        deleteReview: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val user = safeUser(userId)
        StatementImportLiveBus.clear(user, jobId)
        clearChunkResults(user, jobId)
        if (deleteReview) {
            metadataDao.deleteById(user, reviewKey(jobId))
        }
        runCatching { stagingDirForJob(jobId).deleteRecursively() }
    }

    suspend fun cleanupStagedFilesOnly(jobId: String) = withContext(Dispatchers.IO) {
        runCatching { stagingDirForJob(jobId).deleteRecursively() }
    }

    suspend fun getSenderRules(userId: String): Map<String, SavedSenderRule> {
        val raw = metadataDao.getById(safeUser(userId), senderRulesKey())?.payloadJson ?: return emptyMap()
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
        metadataDao.upsert(
            ImportMetadataEntity(
                userId = safeUser(userId),
                recordId = senderRulesKey(),
                payloadJson = json.encodeToString(capped),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    fun observeSenderRules(userId: String): Flow<List<SavedSenderRule>> =
        metadataDao.observeById(safeUser(userId), senderRulesKey())
            .map { entity ->
                val raw = entity?.payloadJson ?: return@map emptyList()
                runCatching { json.decodeFromString<List<SavedSenderRule>>(raw) }
                    .getOrDefault(emptyList())
                    .sortedByDescending { it.updatedAt }
            }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    fun observeImportHistory(userId: String): Flow<List<ImportHistoryBatch>> =
        metadataDao.observeByPrefix(safeUser(userId), "history|")
            .map { entities ->
                entities
                    .mapNotNull { runCatching { json.decodeFromString<ImportHistoryBatch>(it.payloadJson) }.getOrNull() }
                    .sortedByDescending { it.savedAtMs }
            }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    suspend fun saveImportHistoryBatch(userId: String, batch: ImportHistoryBatch) {
        val user = safeUser(userId)
        metadataDao.upsert(
            ImportMetadataEntity(
                userId = user,
                recordId = importHistoryKey(batch.batchId),
                payloadJson = json.encodeToString(batch),
                updatedAt = batch.savedAtMs,
            )
        )
        // Cap history to 50 most recent batches
        val all = metadataDao.getByPrefix(user, "history|")
        if (all.size > 50) {
            all.drop(50).forEach {
                metadataDao.deleteById(user, it.recordId)
            }
        }
    }

    suspend fun deleteImportHistoryBatch(userId: String, batchId: String) {
        metadataDao.deleteById(safeUser(userId), importHistoryKey(batchId))
    }

    suspend fun clearAllForUser(userId: String) = withContext(Dispatchers.IO) {
        val user = safeUser(userId)
        StatementImportLiveBus.clearForUser(user)
        importJobDao.clearAllForUser(user)
        metadataDao.clearForUser(user)
        runCatching { File(appContext.filesDir, "pending_imports").deleteRecursively() }
    }
}

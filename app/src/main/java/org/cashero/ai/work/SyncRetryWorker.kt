package org.cashero.ai.work

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import org.cashero.ai.CasheroApplication
import org.cashero.ai.data.CloudSyncRepository

/**
 * Flushes queued offline sync operations and any pending guest-to-account merge
 * automatically once network connectivity is restored.
 */
class SyncRetryWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val user = Firebase.auth.currentUser ?: return Result.success()
        val app = applicationContext as? CasheroApplication ?: return Result.success()
        val uid = user.uid
        val userRepo = app.repository.forUser(uid)
        val cloudSync = CloudSyncRepository(applicationContext)

        return try {
            val localWorkspace = userRepo.observeWorkspace(isDemo = false).first()
            val localSettings = app.preferences.settings.first()
            var anyFailed = false

            val pendingOps = userRepo.getPendingSyncOps()
            for (op in pendingOps) {
                val res = cloudSync.executePendingOp(op, localWorkspace, localSettings)
                if (res.isSuccess) {
                    userRepo.removePendingSyncOp(op.collection, op.docId)
                } else {
                    anyFailed = true
                    Log.w(TAG, "Deferred op ${op.key}: ${res.exceptionOrNull()?.message}")
                }
            }

            if (anyFailed && runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "SyncRetryWorker warning", e)
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val TAG = "SyncRetryWorker"
        private const val UNIQUE_WORK_NAME = "cashero_sync_retry"
        private const val MAX_RETRIES = 4

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<SyncRetryWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}

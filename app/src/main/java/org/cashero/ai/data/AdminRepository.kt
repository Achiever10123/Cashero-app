package org.cashero.ai.data

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.cashero.ai.BuildConfig
import org.cashero.ai.R

const val ADMIN_EMAIL = "behindthelens333@gmail.com"

data class FeedbackSubmission(
    val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val category: String = "feedback",
    val subject: String = "",
    val message: String = "",
    val screen: String = "help",
    val appVersion: String = BuildConfig.VERSION_NAME,
    val status: String = "open",
    val adminReply: String = "",
    val createdAtMillis: Long = 0L,
)

data class AnalyticsEventRecord(
    val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val eventName: String = "",
    val screen: String = "",
    val detail: String = "",
    val appVersion: String = BuildConfig.VERSION_NAME,
    val createdAtMillis: Long = 0L,
)

class AdminRepository(context: Context) {

    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.getString(R.string.firestore_database_id)
    )

    companion object {
        fun isAdminEmail(email: String?): Boolean =
            email?.trim()?.equals(ADMIN_EMAIL, ignoreCase = true) == true
    }

    suspend fun submitFeedback(
        category: String,
        subject: String,
        message: String,
        screen: String,
        userName: String?,
        userEmail: String?,
    ): Result<String> {
        val user = Firebase.auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google to send feedback directly to support."))
        val cleanMsg = message.trim().take(2000)
        if (cleanMsg.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter your message before sending."))
        }
        val safeCategory = if (category in setOf("bug", "feature", "support", "feedback")) category else "feedback"
        val docRef = db.collection("feedback").document()
        val payload = hashMapOf<String, Any?>(
            "userId" to user.uid,
            "userEmail" to (userEmail ?: user.email.orEmpty()).trim().take(254),
            "userName" to (userName ?: user.displayName.orEmpty()).trim().take(120),
            "category" to safeCategory,
            "subject" to subject.trim().take(120),
            "message" to cleanMsg,
            "screen" to screen.trim().take(60),
            "appVersion" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})".take(40),
            "status" to "open",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }

        return try {
            docRef.set(payload).await()
            logEvent("feedback_submitted", screen = screen, detail = safeCategory)
            Result.success(docRef.id.take(8).uppercase())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AdminRepository", "submitFeedback failed", e)
            Result.failure(e)
        }
    }

    suspend fun logEvent(
        eventName: String,
        screen: String = "",
        detail: String = "",
    ) {
        val user = Firebase.auth.currentUser ?: return
        val cleanEvent = eventName.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "_").take(60)
        if (cleanEvent.isEmpty()) return
        val payload = hashMapOf<String, Any?>(
            "userId" to user.uid,
            "userEmail" to user.email.orEmpty().trim().take(254),
            "eventName" to cleanEvent,
            "screen" to screen.trim().take(60),
            "detail" to detail.trim().take(160),
            "appVersion" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})".take(40),
            "createdAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }
        try {
            db.collection("analytics_events").add(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AdminRepository", "analytics event skipped: ${e.message}")
        }
    }

    fun observeAllFeedback(): Flow<List<FeedbackSubmission>> =
        db.collection("feedback")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(150)
            .snapshots(com.google.firebase.firestore.MetadataChanges.EXCLUDE)
            .map { snap -> snap.documents.mapNotNull { it.toFeedback() } }
            .catch { e ->
                if (e is CancellationException) throw e
                Log.e("AdminRepository", "observeAllFeedback failed", e)
                throw e
            }

    fun observeRecentAnalytics(): Flow<List<AnalyticsEventRecord>> =
        db.collection("analytics_events")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(300)
            .snapshots(com.google.firebase.firestore.MetadataChanges.EXCLUDE)
            .map { snap -> snap.documents.mapNotNull { it.toAnalyticsEvent() } }
            .catch { e ->
                if (e is CancellationException) throw e
                Log.e("AdminRepository", "observeRecentAnalytics failed", e)
                throw e
            }

    suspend fun updateFeedbackStatus(
        feedbackId: String,
        status: String,
        adminReply: String,
    ): Result<Unit> {
        val safeStatus = if (status in setOf("open", "reviewed", "resolved")) status else "reviewed"
        val update = mapOf(
            "status" to safeStatus,
            "adminReply" to adminReply.trim().take(1000),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        return try {
            db.collection("feedback").document(feedbackId).update(update).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AdminRepository", "updateFeedbackStatus failed", e)
            Result.failure(e)
        }
    }

    suspend fun deleteFeedback(feedbackId: String): Result<Unit> = try {
        db.collection("feedback").document(feedbackId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("AdminRepository", "deleteFeedback failed", e)
        Result.failure(e)
    }

    private fun DocumentSnapshot.toFeedback(): FeedbackSubmission? = runCatching {
        FeedbackSubmission(
            id = id,
            userId = getString("userId").orEmpty(),
            userEmail = getString("userEmail").orEmpty(),
            userName = getString("userName").orEmpty(),
            category = getString("category") ?: "feedback",
            subject = getString("subject").orEmpty(),
            message = getString("message").orEmpty(),
            screen = getString("screen").orEmpty(),
            appVersion = getString("appVersion").orEmpty(),
            status = getString("status") ?: "open",
            adminReply = getString("adminReply").orEmpty(),
            createdAtMillis = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: 0L,
        )
    }.getOrNull()

    private fun DocumentSnapshot.toAnalyticsEvent(): AnalyticsEventRecord? = runCatching {
        AnalyticsEventRecord(
            id = id,
            userId = getString("userId").orEmpty(),
            userEmail = getString("userEmail").orEmpty(),
            eventName = getString("eventName").orEmpty(),
            screen = getString("screen").orEmpty(),
            detail = getString("detail").orEmpty(),
            appVersion = getString("appVersion").orEmpty(),
            createdAtMillis = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: 0L,
        )
    }.getOrNull()
}

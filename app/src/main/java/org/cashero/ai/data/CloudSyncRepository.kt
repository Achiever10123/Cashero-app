package org.cashero.ai.data

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.cashero.ai.R
import org.cashero.ai.domain.AppNotification
import org.cashero.ai.domain.AssistantMessage
import org.cashero.ai.domain.Client
import org.cashero.ai.domain.DebtAccount
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.FundTransaction
import org.cashero.ai.domain.IncomeRecord
import org.cashero.ai.domain.IncomeStream
import org.cashero.ai.domain.Invoice
import org.cashero.ai.domain.InvoiceLineItem
import org.cashero.ai.domain.Payout
import org.cashero.ai.domain.PendingAssistantAction
import org.cashero.ai.domain.Project
import org.cashero.ai.domain.RecurringRule
import org.cashero.ai.domain.SavingsGoal
import org.cashero.ai.domain.UserSettings
import org.cashero.ai.domain.WorkspaceData

data class RemoteProfileSettings(
    val currency: String,
    val profile: String,
    val monthlyBudgetMinor: Long?,
    val categoryBudgets: Map<String, Long>,
    val taxReserveRate: Double,
    val taxPaidMinor: Long,
    val includeExpectedTaxIncome: Boolean,
    val emergencyFundMonthlyTargetMinor: Long,
    val businessName: String = "",
    val businessEmail: String = "",
    val businessAddress: String = "",
    val paymentDetails: String = "",
)

data class RemoteSyncSnapshot(
    val settings: RemoteProfileSettings? = null,
    val expenses: List<Expense> = emptyList(),
    val payouts: List<Payout> = emptyList(),
    val goals: List<SavingsGoal> = emptyList(),
    val debts: List<DebtAccount> = emptyList(),
    val recurring: List<RecurringRule> = emptyList(),
    val clients: List<Client> = emptyList(),
    val projects: List<Project> = emptyList(),
    val streams: List<IncomeStream> = emptyList(),
    val invoices: List<Invoice> = emptyList(),
    val income: List<IncomeRecord> = emptyList(),
    val funds: List<FundTransaction> = emptyList(),
    val assistantMessages: List<AssistantMessage> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
) {
    val isEmpty: Boolean
        get() = settings == null &&
            expenses.isEmpty() &&
            payouts.isEmpty() &&
            goals.isEmpty() &&
            debts.isEmpty() &&
            recurring.isEmpty() &&
            clients.isEmpty() &&
            projects.isEmpty() &&
            streams.isEmpty() &&
            invoices.isEmpty() &&
            income.isEmpty() &&
            funds.isEmpty() &&
            assistantMessages.isEmpty() &&
            notifications.isEmpty()

    fun toWorkspaceData(): WorkspaceData = WorkspaceData(
        expenses = expenses,
        payouts = payouts,
        goals = goals,
        debts = debts,
        recurring = recurring,
        clients = clients,
        invoices = invoices,
        incomeStreams = streams,
        incomeRecords = income,
        projects = projects,
        fundTransactions = funds,
        assistantMessages = assistantMessages.sortedBy { it.timestamp },
        notifications = notifications.sortedByDescending { it.timestamp },
    )
}

class CloudSyncRepository(context: Context) {

    private val syncJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.getString(R.string.firestore_database_id)
    )

    private fun requireUserId(): String =
        Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("Must be signed in with Google to sync data.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun col(uid: String, name: String) = userDoc(uid).collection(name)

    fun observeAll(userId: String): Flow<RemoteSyncSnapshot> {
        val settingsFlow = col(userId, "profile").document("settings").snapshots()
            .map { snap -> snap.toRemoteSettings() }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.GET, "users/$userId/profile/settings")
                throw e
            }

        val expensesFlow = col(userId, "expenses").snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toExpense() } }
        val payoutsFlow = col(userId, "payouts").snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toPayout() } }
        val goalsFlow = col(userId, "goals").snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toGoal() } }
        val debtsFlow = col(userId, "debts").snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toDebt() } }
        val recurringFlow = col(userId, "recurring").snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toRecurring() } }
        val clientsFlow = col(userId, "clients").snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toClient() } }
        val projectsFlow = col(userId, "projects").snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toProject() } }
        val streamsFlow = col(userId, "streams").snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toStream() } }
        val invoicesFlow = col(userId, "invoices").snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toInvoice() } }
        val incomeFlow = col(userId, "income").snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toIncomeRecord() } }
        val fundsFlow = col(userId, "funds").snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toFundTransaction() } }
        val messagesFlow = col(userId, RecordCollections.ASSISTANT_MESSAGES).snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toAssistantMessage() } }
        val notifsFlow = col(userId, RecordCollections.NOTIFICATIONS).snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toAppNotification() } }

        val part1 = combine(settingsFlow, expensesFlow, payoutsFlow, goalsFlow, recurringFlow) { s, e, p, g, r ->
            Part1(s, e, p, g, r)
        }
        val part2 = combine(clientsFlow, projectsFlow, streamsFlow, invoicesFlow, incomeFlow) { c, p, s, inv, inc ->
            Part2(c, p, s, inv, inc)
        }
        val part3 = combine(fundsFlow, debtsFlow, messagesFlow, notifsFlow) { f, d, m, n ->
            Part3(f, d, m, n)
        }
        return flow {
            emitAll(
                combine(part1, part2, part3) { p1, p2, p3 ->
                    RemoteSyncSnapshot(
                        settings = p1.settings,
                        expenses = p1.expenses,
                        payouts = p1.payouts,
                        goals = p1.goals,
                        debts = p3.debts,
                        recurring = p1.recurring,
                        clients = p2.clients,
                        projects = p2.projects,
                        streams = p2.streams,
                        invoices = p2.invoices,
                        income = p2.income,
                        funds = p3.funds,
                        assistantMessages = p3.messages,
                        notifications = p3.notifications,
                    )
                }.catch { e ->
                    if (e is CancellationException) throw e
                    handleFirestoreError(e, OperationType.LIST, "users/$userId")
                    throw e
                }
            )
        }
    }

    private data class Part1(
        val settings: RemoteProfileSettings?,
        val expenses: List<Expense>,
        val payouts: List<Payout>,
        val goals: List<SavingsGoal>,
        val recurring: List<RecurringRule>,
    )

    private data class Part2(
        val clients: List<Client>,
        val projects: List<Project>,
        val streams: List<IncomeStream>,
        val invoices: List<Invoice>,
        val income: List<IncomeRecord>,
    )

    private data class Part3(
        val funds: List<FundTransaction>,
        val debts: List<DebtAccount>,
        val messages: List<AssistantMessage>,
        val notifications: List<AppNotification>,
    )

    private suspend fun upsertDoc(
        collection: String,
        docId: String,
        fields: Map<String, Any?>,
        deleteKeys: List<String> = emptyList(),
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "users/$uid/$collection/$docId"
        return try {
            val docRef = col(uid, collection).document(docId)
            val existing = docRef.get().await()
            val cleaned = fields.filterValues { it != null }.toMutableMap()
            if (existing.exists()) {
                val updates = cleaned.toMutableMap()
                updates["updatedAt"] = FieldValue.serverTimestamp()
                deleteKeys.forEach { updates[it] = FieldValue.delete() }
                // Never mutate userId or createdAt on update
                updates.remove("userId")
                updates.remove("createdAt")
                docRef.update(updates).await()
            } else {
                cleaned["userId"] = uid
                cleaned["createdAt"] = FieldValue.serverTimestamp()
                cleaned["updatedAt"] = FieldValue.serverTimestamp()
                docRef.set(cleaned, SetOptions.merge()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            Result.failure(handleFirestoreError(e, OperationType.WRITE, path))
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.WRITE, path))
        }
    }

    private suspend fun deleteDoc(collection: String, docId: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "users/$uid/$collection/$docId"
        return try {
            col(uid, collection).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.DELETE, path))
        }
    }

    suspend fun pushSettings(settings: UserSettings): Result<Unit> =
        pushRemoteSettings(settings.toRemoteProfileSettings())

    suspend fun pushRemoteSettings(settings: RemoteProfileSettings): Result<Unit> {
        val deleteKeys = if (settings.monthlyBudgetMinor == null) listOf("monthlyBudgetMinor") else emptyList()
        return upsertDoc(
            collection = "profile",
            docId = "settings",
            fields = mapOf(
                "currency" to settings.currency,
                "profile" to settings.profile,
                "monthlyBudgetMinor" to settings.monthlyBudgetMinor,
                "categoryBudgets" to settings.categoryBudgets,
                "taxReserveRate" to settings.taxReserveRate,
                "taxPaidMinor" to settings.taxPaidMinor,
                "includeExpectedTaxIncome" to settings.includeExpectedTaxIncome,
                "emergencyFundMonthlyTargetMinor" to settings.emergencyFundMonthlyTargetMinor,
                "businessName" to settings.businessName.take(120),
                "businessEmail" to settings.businessEmail.take(200),
                "businessAddress" to settings.businessAddress.take(250),
                "paymentDetails" to settings.paymentDetails.take(300),
            ),
            deleteKeys = deleteKeys,
        )
    }

    suspend fun pushAvatar(base64Jpeg: String): Result<Unit> {
        if (!AvatarManager.isValidBase64Length(base64Jpeg.length)) {
            return Result.failure(IllegalArgumentException("Avatar image exceeds allowed upload size."))
        }
        return upsertDoc(
            collection = "profile",
            docId = "avatar",
            fields = mapOf(
                "avatarBase64" to base64Jpeg,
                "mimeType" to "image/jpeg",
            ),
        )
    }

    suspend fun fetchAvatarBase64(userId: String): Result<String?> {
        val path = "users/$userId/profile/avatar"
        return try {
            val snap = col(userId, "profile").document("avatar").get().await()
            if (!snap.exists()) return Result.success(null)
            val data = snap.getString("avatarBase64")?.trim()?.takeIf {
                AvatarManager.isValidBase64Length(it.length)
            }
            Result.success(data)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.GET, path))
        }
    }

    suspend fun deleteAvatar(): Result<Unit> = deleteDoc("profile", "avatar")

    suspend fun pushExpense(expense: Expense): Result<Unit> = upsertDoc(
        collection = "expenses",
        docId = expense.id,
        fields = mapOf(
            "amountMinor" to expense.amountMinor.coerceAtLeast(1L),
            "currency" to expense.currency,
            "category" to expense.category.take(80),
            "date" to expense.date,
            "note" to expense.note.take(500),
            "tags" to expense.tags.take(20),
            "recurringId" to expense.recurringId?.take(128),
            "incomeStreamId" to expense.incomeStreamId?.take(128),
            "projectId" to expense.projectId?.take(128),
            "excludedFromSpending" to expense.excludedFromSpending,
            "wallet" to expense.wallet.take(40),
            "splitParticipants" to expense.splitParticipants.take(200),
            "splitOwedMinor" to expense.splitOwedMinor.coerceAtLeast(0L),
            "splitSettled" to expense.splitSettled,
        )
    )

    suspend fun deleteExpense(id: String): Result<Unit> = deleteDoc("expenses", id)

    /**
     * Pushes newly confirmed statement import records using Firestore WriteBatches (<= 400 ops each),
     * avoiding per-document get()+set() network roundtrips.
     */
    suspend fun pushImportBatch(
        expenses: List<Expense>,
        incomeStreams: List<IncomeStream>,
        incomeRecords: List<IncomeRecord>,
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val writes = buildList {
            expenses.forEach { expense ->
                val fields = mapOf<String, Any?>(
                    "amountMinor" to expense.amountMinor.coerceAtLeast(1L),
                    "currency" to expense.currency,
                    "category" to expense.category.take(80),
                    "date" to expense.date,
                    "note" to expense.note.take(500),
                    "tags" to expense.tags.take(20),
                    "recurringId" to expense.recurringId?.take(128),
                    "incomeStreamId" to expense.incomeStreamId?.take(128),
                    "projectId" to expense.projectId?.take(128),
                    "excludedFromSpending" to expense.excludedFromSpending,
                    "wallet" to expense.wallet.take(40),
                    "splitParticipants" to expense.splitParticipants.take(200),
                    "splitOwedMinor" to expense.splitOwedMinor.coerceAtLeast(0L),
                    "splitSettled" to expense.splitSettled,
                ).filterValues { it != null }.toMutableMap().apply {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                add(col(uid, "expenses").document(expense.id) to fields)
            }
            incomeStreams.forEach { stream ->
                val fields = hashMapOf<String, Any>(
                    "name" to stream.name.take(120),
                    "type" to stream.type.take(60),
                    "userId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                add(col(uid, "streams").document(stream.id) to fields)
            }
            incomeRecords.forEach { record ->
                val fields = mapOf<String, Any?>(
                    "description" to record.description.take(300),
                    "amountMinor" to record.amountMinor.coerceAtLeast(1L),
                    "currency" to record.currency,
                    "date" to record.date,
                    "exchangeRate" to record.exchangeRate.takeIf { it > 0.0 },
                    "baseAmountMinor" to record.baseAmountMinor.coerceAtLeast(1L),
                    "baseCurrency" to record.baseCurrency,
                    "projectId" to record.projectId?.take(128),
                    "incomeStreamId" to record.incomeStreamId?.take(128),
                    "invoiceId" to record.invoiceId?.take(128),
                    "clientId" to record.clientId?.take(128),
                ).filterValues { it != null }.toMutableMap().apply {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                add(col(uid, "income").document(record.id) to fields)
            }
        }
        if (writes.isEmpty()) return Result.success(Unit)
        return try {
            for (chunk in writes.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { (ref, data) -> batch.set(ref, data, SetOptions.merge()) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.WRITE, "users/$uid/import_batch"))
        }
    }

    suspend fun pushPayout(payout: Payout): Result<Unit> = upsertDoc(
        collection = "payouts",
        docId = payout.id,
        fields = mapOf(
            "year" to payout.year,
            "month" to payout.month.coerceIn(0, 11),
            "amountMinor" to payout.amountMinor.coerceAtLeast(1L),
            "currency" to payout.currency,
            "note" to payout.note.take(500),
        )
    )

    suspend fun deletePayout(id: String): Result<Unit> = deleteDoc("payouts", id)

    suspend fun pushGoal(goal: SavingsGoal): Result<Unit> = upsertDoc(
        collection = "goals",
        docId = goal.id,
        fields = mapOf(
            "name" to goal.name.take(120),
            "targetMinor" to goal.targetMinor.coerceAtLeast(1L),
            "savedMinor" to goal.savedMinor.coerceAtLeast(0L),
            "deadline" to goal.deadline.take(30),
            "incomeStreamId" to goal.incomeStreamId?.take(128),
        )
    )

    suspend fun deleteGoal(id: String): Result<Unit> = deleteDoc("goals", id)

    suspend fun pushDebt(debt: DebtAccount): Result<Unit> = upsertDoc(
        collection = "debts",
        docId = debt.id,
        fields = mapOf(
            "name" to debt.name.take(120),
            "category" to debt.category.take(60),
            "originalBalanceMinor" to debt.originalBalanceMinor.coerceAtLeast(1L),
            "balanceMinor" to debt.balanceMinor.coerceAtLeast(0L),
            "aprPercent" to debt.aprPercent.coerceIn(0.0, 100.0),
            "minimumPaymentMinor" to debt.minimumPaymentMinor.coerceAtLeast(1L),
            "dueDayOfMonth" to debt.dueDayOfMonth.coerceIn(1, 31),
            "note" to debt.note.take(300),
        )
    )

    suspend fun deleteDebt(id: String): Result<Unit> = deleteDoc("debts", id)

    suspend fun pushRecurring(rule: RecurringRule): Result<Unit> = upsertDoc(
        collection = "recurring",
        docId = rule.id,
        fields = mapOf(
            "name" to rule.name.take(120),
            "amountMinor" to rule.amountMinor.coerceAtLeast(1L),
            "currency" to rule.currency,
            "category" to rule.category.take(80),
            "frequency" to if (rule.frequency in listOf("monthly", "weekly", "yearly")) rule.frequency else "monthly",
            "dayOfMonth" to rule.dayOfMonth.coerceIn(1, 31),
            "lastLoggedMonthKey" to rule.lastLoggedMonthKey?.take(10),
        )
    )

    suspend fun deleteRecurring(id: String): Result<Unit> = deleteDoc("recurring", id)

    suspend fun pushClient(client: Client): Result<Unit> = upsertDoc(
        collection = "clients",
        docId = client.id,
        fields = mapOf(
            "name" to client.name.take(160),
            "email" to client.email.take(254),
            "defaultCurrency" to client.defaultCurrency,
        )
    )

    suspend fun deleteClient(id: String): Result<Unit> = deleteDoc("clients", id)

    suspend fun pushProject(project: Project): Result<Unit> = upsertDoc(
        collection = "projects",
        docId = project.id,
        fields = mapOf(
            "name" to project.name.take(160),
            "clientId" to project.clientId?.take(128),
            "archived" to project.archived,
        )
    )

    suspend fun pushStream(stream: IncomeStream): Result<Unit> = upsertDoc(
        collection = "streams",
        docId = stream.id,
        fields = mapOf(
            "name" to stream.name.take(120),
            "type" to stream.type.take(60),
        )
    )

    suspend fun deleteStream(id: String): Result<Unit> = deleteDoc("streams", id)

    suspend fun pushInvoice(invoice: Invoice): Result<Unit> = upsertDoc(
        collection = "invoices",
        docId = invoice.id,
        fields = mapOf(
            "clientId" to invoice.clientId.take(128),
            "projectId" to invoice.projectId?.take(128),
            "incomeStreamId" to invoice.incomeStreamId?.take(128),
            "issuedDate" to invoice.issuedDate,
            "dueDate" to invoice.dueDate,
            "currency" to invoice.currency,
            "baseExchangeRate" to invoice.baseExchangeRate.takeIf { it > 0.0 },
            "status" to if (invoice.status in listOf("draft", "sent", "cancelled")) invoice.status else "sent",
            "lineItems" to invoice.lineItems.take(100).map {
                mapOf("description" to it.description, "amountMinor" to it.amountMinor)
            },
            "discountMinor" to invoice.discountMinor.coerceAtLeast(0L),
            "taxRate" to invoice.taxRate.coerceIn(0.0, 100.0),
            "payments" to invoice.payments.take(100).map { p ->
                mapOf(
                    "id" to p.id,
                    "description" to p.description,
                    "amountMinor" to p.amountMinor,
                    "currency" to p.currency,
                    "date" to p.date,
                    "exchangeRate" to p.exchangeRate,
                    "baseAmountMinor" to p.baseAmountMinor,
                    "baseCurrency" to p.baseCurrency,
                ).filterValues { it != null }
            },
        )
    )

    suspend fun deleteInvoice(id: String): Result<Unit> = deleteDoc("invoices", id)

    suspend fun pushIncomeRecord(record: IncomeRecord): Result<Unit> = upsertDoc(
        collection = "income",
        docId = record.id,
        fields = mapOf(
            "description" to record.description.take(300),
            "amountMinor" to record.amountMinor.coerceAtLeast(1L),
            "currency" to record.currency,
            "date" to record.date,
            "exchangeRate" to record.exchangeRate.takeIf { it > 0.0 },
            "baseAmountMinor" to record.baseAmountMinor.coerceAtLeast(1L),
            "baseCurrency" to record.baseCurrency,
            "projectId" to record.projectId?.take(128),
            "incomeStreamId" to record.incomeStreamId?.take(128),
            "invoiceId" to record.invoiceId?.take(128),
            "clientId" to record.clientId?.take(128),
        )
    )

    suspend fun deleteIncomeRecord(id: String): Result<Unit> = deleteDoc("income", id)

    suspend fun pushFundTransaction(tx: FundTransaction): Result<Unit> = upsertDoc(
        collection = "funds",
        docId = tx.id,
        fields = mapOf(
            "type" to if (tx.type == "withdrawal") "withdrawal" else "contribution",
            "amountMinor" to tx.amountMinor.coerceAtLeast(1L),
            "date" to tx.date,
            "note" to tx.note.take(300),
        )
    )

    suspend fun pushAssistantMessage(msg: AssistantMessage): Result<Unit> = upsertDoc(
        collection = RecordCollections.ASSISTANT_MESSAGES,
        docId = msg.id,
        fields = mapOf(
            "isUser" to msg.isUser,
            "text" to msg.text.take(8000),
            "timestamp" to msg.timestamp.coerceAtLeast(0L),
            "pendingActionJson" to msg.pendingAction?.let {
                runCatching { syncJson.encodeToString(it).take(4000) }.getOrNull()
            },
            "actionApplied" to msg.actionApplied,
            "actionDismissed" to msg.actionDismissed,
        )
    )

    suspend fun clearAssistantMessages(): Result<Unit> = clearCollection(RecordCollections.ASSISTANT_MESSAGES)

    suspend fun pushNotification(notification: AppNotification): Result<Unit> = upsertDoc(
        collection = RecordCollections.NOTIFICATIONS,
        docId = notification.id,
        fields = mapOf(
            "type" to notification.type.take(40).ifBlank { "info" },
            "message" to notification.message.take(1000).ifBlank { "Notification" },
            "timestamp" to notification.timestamp.coerceAtLeast(0L),
            "read" to notification.read,
        )
    )

    suspend fun clearNotifications(): Result<Unit> = clearCollection(RecordCollections.NOTIFICATIONS)

    private suspend fun clearCollection(collection: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "users/$uid/$collection"
        return try {
            val snap = col(uid, collection).get().await()
            val docs = snap.documents
            for (chunk in docs.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.DELETE, path))
        }
    }

    suspend fun deleteAllUserData(userId: String): Result<Unit> {
        val uid = userId.trim()
        if (uid.isEmpty()) return Result.failure(IllegalArgumentException("Missing user ID"))
        val collections = listOf(
            "profile",
            "expenses",
            "payouts",
            "goals",
            "debts",
            "recurring",
            "clients",
            "projects",
            "streams",
            "invoices",
            "income",
            "funds",
            RecordCollections.ASSISTANT_MESSAGES,
            RecordCollections.NOTIFICATIONS,
        )
        return try {
            for (collectionName in collections) {
                val snap = col(uid, collectionName).get().await()
                for (chunk in snap.documents.chunked(400)) {
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(handleFirestoreError(e, OperationType.DELETE, "users/$uid"))
        }
    }

    suspend fun executePendingOp(
        op: PendingSyncOp,
        localWorkspace: WorkspaceData,
        localSettings: UserSettings,
    ): Result<Unit> {
        return when (op.action) {
            PendingSyncOp.ACTION_CLEAR -> clearCollection(op.collection)
            PendingSyncOp.ACTION_DELETE -> deleteDoc(op.collection, op.docId)
            else -> when (op.collection) {
                "settings" -> pushSettings(localSettings)
                "expenses" -> localWorkspace.expenses.firstOrNull { it.id == op.docId }?.let { pushExpense(it) } ?: Result.success(Unit)
                "payouts" -> localWorkspace.payouts.firstOrNull { it.id == op.docId }?.let { pushPayout(it) } ?: Result.success(Unit)
                "goals" -> localWorkspace.goals.firstOrNull { it.id == op.docId }?.let { pushGoal(it) } ?: Result.success(Unit)
                "debts" -> localWorkspace.debts.firstOrNull { it.id == op.docId }?.let { pushDebt(it) } ?: Result.success(Unit)
                "recurring" -> localWorkspace.recurring.firstOrNull { it.id == op.docId }?.let { pushRecurring(it) } ?: Result.success(Unit)
                "clients" -> localWorkspace.clients.firstOrNull { it.id == op.docId }?.let { pushClient(it) } ?: Result.success(Unit)
                "projects" -> localWorkspace.projects.firstOrNull { it.id == op.docId }?.let { pushProject(it) } ?: Result.success(Unit)
                "streams" -> localWorkspace.incomeStreams.firstOrNull { it.id == op.docId }?.let { pushStream(it) } ?: Result.success(Unit)
                "invoices" -> localWorkspace.invoices.firstOrNull { it.id == op.docId }?.let { pushInvoice(it) } ?: Result.success(Unit)
                "income" -> localWorkspace.incomeRecords.firstOrNull { it.id == op.docId }?.let { pushIncomeRecord(it) } ?: Result.success(Unit)
                "funds" -> localWorkspace.fundTransactions.firstOrNull { it.id == op.docId }?.let { pushFundTransaction(it) } ?: Result.success(Unit)
                RecordCollections.ASSISTANT_MESSAGES -> localWorkspace.assistantMessages.firstOrNull { it.id == op.docId }?.let { pushAssistantMessage(it) } ?: Result.success(Unit)
                RecordCollections.NOTIFICATIONS -> localWorkspace.notifications.firstOrNull { it.id == op.docId }?.let { pushNotification(it) } ?: Result.success(Unit)
                else -> Result.success(Unit)
            }
        }
    }

    suspend fun uploadLocalWorkspace(workspace: WorkspaceData, settings: UserSettings): Result<Unit> =
        uploadWorkspaceDelta(workspace = workspace, settingsToUpload = settings.toRemoteProfileSettings())

    suspend fun uploadWorkspaceDelta(
        workspace: WorkspaceData,
        settingsToUpload: RemoteProfileSettings? = null,
    ): Result<Unit> {
        return try {
            settingsToUpload?.let { pushRemoteSettings(it).getOrThrow() }
            workspace.expenses.filterNot { it.demo }.forEach { pushExpense(it).getOrThrow() }
            workspace.payouts.filterNot { it.demo }.forEach { pushPayout(it).getOrThrow() }
            workspace.goals.forEach { pushGoal(it).getOrThrow() }
            workspace.debts.forEach { pushDebt(it).getOrThrow() }
            workspace.recurring.forEach { pushRecurring(it).getOrThrow() }
            workspace.clients.forEach { pushClient(it).getOrThrow() }
            workspace.projects.forEach { pushProject(it).getOrThrow() }
            workspace.incomeStreams.forEach { pushStream(it).getOrThrow() }
            workspace.invoices.forEach { pushInvoice(it).getOrThrow() }
            workspace.incomeRecords.forEach { pushIncomeRecord(it).getOrThrow() }
            workspace.fundTransactions.forEach { pushFundTransaction(it).getOrThrow() }
            workspace.assistantMessages.forEach { pushAssistantMessage(it).getOrThrow() }
            workspace.notifications.forEach { pushNotification(it).getOrThrow() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("CloudSync", "Failed uploading workspace delta", e)
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.toRemoteSettings(): RemoteProfileSettings? {
        if (!exists()) return null
        val rawBudgets = get("categoryBudgets") as? Map<*, *>
        val budgets = rawBudgets?.entries?.mapNotNull { (k, v) ->
            val key = k as? String ?: return@mapNotNull null
            val num = (v as? Number)?.toLong() ?: return@mapNotNull null
            key to num
        }?.toMap() ?: emptyMap()
        return RemoteProfileSettings(
            currency = getString("currency") ?: "USD",
            profile = getString("profile") ?: "personal",
            monthlyBudgetMinor = getLong("monthlyBudgetMinor"),
            categoryBudgets = budgets,
            taxReserveRate = (get("taxReserveRate") as? Number)?.toDouble() ?: 0.0,
            taxPaidMinor = getLong("taxPaidMinor") ?: 0L,
            includeExpectedTaxIncome = getBoolean("includeExpectedTaxIncome") ?: false,
            emergencyFundMonthlyTargetMinor = getLong("emergencyFundMonthlyTargetMinor") ?: 0L,
            businessName = getString("businessName") ?: "",
            businessEmail = getString("businessEmail") ?: "",
            businessAddress = getString("businessAddress") ?: "",
            paymentDetails = getString("paymentDetails") ?: "",
        )
    }

    private fun DocumentSnapshot.toExpense(): Expense? {
        val amount = getLong("amountMinor") ?: return null
        val category = getString("category") ?: return null
        val date = getString("date") ?: return null
        val rawTags = get("tags") as? List<*>
        return Expense(
            id = id,
            amountMinor = amount,
            currency = getString("currency") ?: "USD",
            category = category,
            date = date,
            note = getString("note") ?: "",
            tags = rawTags?.mapNotNull { it as? String } ?: emptyList(),
            recurringId = getString("recurringId"),
            incomeStreamId = getString("incomeStreamId"),
            projectId = getString("projectId"),
            excludedFromSpending = getBoolean("excludedFromSpending") ?: false,
            wallet = getString("wallet") ?: "Cash",
            splitParticipants = getString("splitParticipants") ?: "",
            splitOwedMinor = getLong("splitOwedMinor") ?: 0L,
            splitSettled = getBoolean("splitSettled") ?: false,
            demo = false,
        )
    }

    private fun DocumentSnapshot.toPayout(): Payout? {
        val year = getLong("year")?.toInt() ?: return null
        val month = getLong("month")?.toInt() ?: return null
        val amount = getLong("amountMinor") ?: return null
        return Payout(
            id = id,
            year = year,
            month = month,
            amountMinor = amount,
            currency = getString("currency") ?: "USD",
            note = getString("note") ?: "",
            demo = false,
        )
    }

    private fun DocumentSnapshot.toGoal(): SavingsGoal? {
        val name = getString("name") ?: return null
        val target = getLong("targetMinor") ?: return null
        return SavingsGoal(
            id = id,
            name = name,
            targetMinor = target,
            savedMinor = getLong("savedMinor") ?: 0L,
            deadline = getString("deadline") ?: "",
            incomeStreamId = getString("incomeStreamId"),
        )
    }

    private fun DocumentSnapshot.toDebt(): DebtAccount? {
        val name = getString("name") ?: return null
        val original = getLong("originalBalanceMinor") ?: return null
        val balance = getLong("balanceMinor") ?: original
        val minPay = getLong("minimumPaymentMinor") ?: return null
        return DebtAccount(
            id = id,
            name = name,
            category = getString("category") ?: "Credit Card",
            originalBalanceMinor = original,
            balanceMinor = balance,
            aprPercent = (get("aprPercent") as? Number)?.toDouble() ?: 0.0,
            minimumPaymentMinor = minPay,
            dueDayOfMonth = getLong("dueDayOfMonth")?.toInt() ?: 1,
            note = getString("note") ?: "",
        )
    }

    private fun DocumentSnapshot.toRecurring(): RecurringRule? {
        val name = getString("name") ?: return null
        val amount = getLong("amountMinor") ?: return null
        val category = getString("category") ?: return null
        return RecurringRule(
            id = id,
            name = name,
            amountMinor = amount,
            currency = getString("currency") ?: "USD",
            category = category,
            frequency = getString("frequency") ?: "monthly",
            dayOfMonth = getLong("dayOfMonth")?.toInt() ?: 1,
            lastLoggedMonthKey = getString("lastLoggedMonthKey"),
        )
    }

    private fun DocumentSnapshot.toClient(): Client? {
        val name = getString("name") ?: return null
        return Client(
            id = id,
            name = name,
            email = getString("email") ?: "",
            defaultCurrency = getString("defaultCurrency") ?: "USD",
        )
    }

    private fun DocumentSnapshot.toProject(): Project? {
        val name = getString("name") ?: return null
        return Project(
            id = id,
            name = name,
            clientId = getString("clientId"),
            archived = getBoolean("archived") ?: false,
        )
    }

    private fun DocumentSnapshot.toStream(): IncomeStream? {
        val name = getString("name") ?: return null
        return IncomeStream(
            id = id,
            name = name,
            type = getString("type") ?: "Contract",
        )
    }

    private fun DocumentSnapshot.toInvoice(): Invoice? {
        val clientId = getString("clientId") ?: return null
        val issuedDate = getString("issuedDate") ?: return null
        val dueDate = getString("dueDate") ?: return null
        val currency = getString("currency") ?: "USD"
        val rawItems = get("lineItems") as? List<*>
        val lineItems = rawItems?.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val desc = map["description"] as? String ?: return@mapNotNull null
            val amt = (map["amountMinor"] as? Number)?.toLong() ?: return@mapNotNull null
            InvoiceLineItem(desc, amt)
        } ?: emptyList()
        val rawPayments = get("payments") as? List<*>
        val payments = rawPayments?.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val pId = map["id"] as? String ?: return@mapNotNull null
            val amt = (map["amountMinor"] as? Number)?.toLong() ?: return@mapNotNull null
            val date = map["date"] as? String ?: return@mapNotNull null
            val pCurr = map["currency"] as? String ?: currency
            IncomeRecord(
                id = pId,
                description = map["description"] as? String ?: "Invoice payment",
                amountMinor = amt,
                currency = pCurr,
                date = date,
                exchangeRate = (map["exchangeRate"] as? Number)?.toDouble() ?: 1.0,
                baseAmountMinor = (map["baseAmountMinor"] as? Number)?.toLong() ?: amt,
                baseCurrency = map["baseCurrency"] as? String ?: pCurr,
                invoiceId = id,
                clientId = clientId,
            )
        } ?: emptyList()
        return Invoice(
            id = id,
            clientId = clientId,
            projectId = getString("projectId"),
            incomeStreamId = getString("incomeStreamId"),
            issuedDate = issuedDate,
            dueDate = dueDate,
            currency = currency,
            baseExchangeRate = (get("baseExchangeRate") as? Number)?.toDouble() ?: 1.0,
            status = getString("status") ?: "sent",
            lineItems = lineItems,
            discountMinor = getLong("discountMinor") ?: 0L,
            taxRate = (get("taxRate") as? Number)?.toDouble() ?: 0.0,
            payments = payments,
        )
    }

    private fun DocumentSnapshot.toIncomeRecord(): IncomeRecord? {
        val amount = getLong("amountMinor") ?: return null
        val currency = getString("currency") ?: return null
        val date = getString("date") ?: return null
        return IncomeRecord(
            id = id,
            description = getString("description") ?: "",
            amountMinor = amount,
            currency = currency,
            date = date,
            exchangeRate = (get("exchangeRate") as? Number)?.toDouble() ?: 1.0,
            baseAmountMinor = getLong("baseAmountMinor") ?: amount,
            baseCurrency = getString("baseCurrency") ?: currency,
            projectId = getString("projectId"),
            incomeStreamId = getString("incomeStreamId"),
            invoiceId = getString("invoiceId"),
            clientId = getString("clientId"),
        )
    }

    private fun DocumentSnapshot.toFundTransaction(): FundTransaction? {
        val type = getString("type") ?: return null
        val amount = getLong("amountMinor") ?: return null
        val date = getString("date") ?: return null
        return FundTransaction(
            id = id,
            type = type,
            amountMinor = amount,
            date = date,
            note = getString("note") ?: "",
        )
    }

    private fun DocumentSnapshot.toAssistantMessage(): AssistantMessage? {
        val isUser = getBoolean("isUser") ?: return null
        val text = getString("text") ?: return null
        val timestamp = getLong("timestamp") ?: 0L
        val pendingAction = getString("pendingActionJson")?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { syncJson.decodeFromString<PendingAssistantAction>(raw) }.getOrNull()
        }
        return AssistantMessage(
            id = id,
            isUser = isUser,
            text = text,
            timestamp = timestamp,
            pendingAction = pendingAction,
            actionApplied = getBoolean("actionApplied") ?: false,
            actionDismissed = getBoolean("actionDismissed") ?: false,
        )
    }

    private fun DocumentSnapshot.toAppNotification(): AppNotification? {
        val type = getString("type") ?: return null
        val message = getString("message") ?: return null
        val timestamp = getLong("timestamp") ?: 0L
        return AppNotification(
            id = id,
            type = type,
            message = message,
            timestamp = timestamp,
            read = getBoolean("read") ?: false,
        )
    }
}

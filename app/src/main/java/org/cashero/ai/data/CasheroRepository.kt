package org.cashero.ai.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.cashero.ai.domain.AppNotification
import org.cashero.ai.domain.AssistantMessage
import org.cashero.ai.domain.CasheroBackup
import org.cashero.ai.domain.Client
import org.cashero.ai.domain.DebtAccount
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.FundTransaction
import org.cashero.ai.domain.IncomeRecord
import org.cashero.ai.domain.IncomeStream
import org.cashero.ai.domain.Invoice
import org.cashero.ai.domain.Payout
import org.cashero.ai.domain.Project
import org.cashero.ai.domain.RecurringRule
import org.cashero.ai.domain.SavingsGoal
import org.cashero.ai.domain.WorkspaceData

class CasheroRepository(
    private val dao: WorkspaceDao,
    private val syncOpDao: PendingSyncOpDao,
    private val userId: String = GUEST_USER_ID,
) {
    private val safeUserId: String = userId.trim().ifEmpty { GUEST_USER_ID }

    fun forUser(targetUserId: String): CasheroRepository {
        val cleaned = targetUserId.trim().ifEmpty { GUEST_USER_ID }
        return if (cleaned == safeUserId) this else CasheroRepository(dao, syncOpDao, cleaned)
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun observeWorkspace(isDemo: Boolean): Flow<WorkspaceData> =
        dao.observeRecords(safeUserId, isDemo).map { entities ->
            val grouped = entities.groupBy { it.collection }
            WorkspaceData(
                expenses = decodeList<Expense>(grouped[RecordCollections.EXPENSES]).sortedByDescending { it.date },
                payouts = decodeList<Payout>(grouped[RecordCollections.PAYOUTS]).sortedWith(
                    compareByDescending<Payout> { it.year }.thenByDescending { it.month }
                ),
                goals = decodeList(grouped[RecordCollections.GOALS]),
                debts = decodeList(grouped[RecordCollections.DEBTS]),
                recurring = decodeList(grouped[RecordCollections.RECURRING]),
                clients = decodeList<Client>(grouped[RecordCollections.CLIENTS]).sortedBy { it.name },
                invoices = decodeList<Invoice>(grouped[RecordCollections.INVOICES]).sortedByDescending { it.issuedDate },
                incomeStreams = decodeList<IncomeStream>(grouped[RecordCollections.INCOME_STREAMS]).sortedBy { it.name },
                incomeRecords = decodeList<IncomeRecord>(grouped[RecordCollections.INCOME_RECORDS]).sortedByDescending { it.date },
                projects = decodeList<Project>(grouped[RecordCollections.PROJECTS]).sortedBy { it.name },
                fundTransactions = decodeList<FundTransaction>(grouped[RecordCollections.FUND_TRANSACTIONS]).sortedByDescending { it.date },
                assistantMessages = decodeList<AssistantMessage>(grouped[RecordCollections.ASSISTANT_MESSAGES]).sortedBy { it.timestamp },
                notifications = decodeList<AppNotification>(grouped[RecordCollections.NOTIFICATIONS]).sortedByDescending { it.timestamp },
            )
        }
            .flowOn(Dispatchers.Default)
            .distinctUntilChanged()

    private inline fun <reified T> decodeList(records: List<WorkspaceRecordEntity>?): List<T> =
        records.orEmpty().mapNotNull { entity ->
            runCatching { json.decodeFromString<T>(entity.payloadJson) }.getOrNull()
        }

    private fun entity(collection: String, id: String, isDemo: Boolean, payload: String): WorkspaceRecordEntity =
        WorkspaceRecordEntity(
            userId = safeUserId,
            collection = collection,
            recordId = id,
            isDemo = isDemo,
            payloadJson = payload,
        )

    private suspend inline fun <reified T> upsert(collection: String, id: String, value: T, isDemo: Boolean) {
        dao.upsertRecord(entity(collection, id, isDemo, json.encodeToString(value)))
    }

    suspend fun saveExpense(expense: Expense, isDemo: Boolean) =
        upsert(RecordCollections.EXPENSES, expense.id, expense, isDemo)

    suspend fun saveExpenses(expenses: List<Expense>, isDemo: Boolean) {
        dao.upsertAll(expenses.map {
            entity(RecordCollections.EXPENSES, it.id, isDemo, json.encodeToString(it))
        })
    }

    suspend fun commitStatementImportBatch(
        expenses: List<Expense>,
        incomeStreams: List<IncomeStream>,
        incomeRecords: List<IncomeRecord>,
        isDemo: Boolean,
    ) {
        val entities = buildList {
            expenses.forEach { add(entity(RecordCollections.EXPENSES, it.id, isDemo, json.encodeToString(it))) }
            incomeStreams.forEach { add(entity(RecordCollections.INCOME_STREAMS, it.id, isDemo, json.encodeToString(it))) }
            incomeRecords.forEach { add(entity(RecordCollections.INCOME_RECORDS, it.id, isDemo, json.encodeToString(it))) }
        }
        if (entities.isNotEmpty()) {
            dao.upsertAll(entities)
        }
    }

    suspend fun deleteExpense(id: String, isDemo: Boolean) =
        dao.deleteRecord(safeUserId, RecordCollections.EXPENSES, id, isDemo)

    suspend fun savePayout(payout: Payout, isDemo: Boolean) =
        upsert(RecordCollections.PAYOUTS, payout.id, payout, isDemo)

    suspend fun deletePayout(id: String, isDemo: Boolean) =
        dao.deleteRecord(safeUserId, RecordCollections.PAYOUTS, id, isDemo)

    suspend fun saveGoal(goal: SavingsGoal, isDemo: Boolean) =
        upsert(RecordCollections.GOALS, goal.id, goal, isDemo)

    suspend fun deleteGoal(id: String, isDemo: Boolean) =
        dao.deleteRecord(safeUserId, RecordCollections.GOALS, id, isDemo)

    suspend fun saveDebt(debt: DebtAccount, isDemo: Boolean) =
        upsert(RecordCollections.DEBTS, debt.id, debt, isDemo)

    suspend fun deleteDebt(id: String, isDemo: Boolean) =
        dao.deleteRecord(safeUserId, RecordCollections.DEBTS, id, isDemo)

    suspend fun saveRecurring(rule: RecurringRule, isDemo: Boolean) =
        upsert(RecordCollections.RECURRING, rule.id, rule, isDemo)

    suspend fun deleteRecurring(id: String, isDemo: Boolean) =
        dao.deleteRecord(safeUserId, RecordCollections.RECURRING, id, isDemo)

    suspend fun saveClient(client: Client, isDemo: Boolean) =
        upsert(RecordCollections.CLIENTS, client.id, client, isDemo)

    suspend fun deleteClient(id: String, isDemo: Boolean) =
        dao.deleteRecord(safeUserId, RecordCollections.CLIENTS, id, isDemo)

    suspend fun saveIncomeStream(stream: IncomeStream, isDemo: Boolean) =
        upsert(RecordCollections.INCOME_STREAMS, stream.id, stream, isDemo)

    suspend fun deleteIncomeStream(id: String, isDemo: Boolean) =
        dao.deleteRecord(safeUserId, RecordCollections.INCOME_STREAMS, id, isDemo)

    suspend fun saveProject(project: Project, isDemo: Boolean) =
        upsert(RecordCollections.PROJECTS, project.id, project, isDemo)

    suspend fun saveInvoice(invoice: Invoice, isDemo: Boolean) =
        upsert(RecordCollections.INVOICES, invoice.id, invoice, isDemo)

    suspend fun deleteInvoice(id: String, isDemo: Boolean) =
        dao.deleteRecord(safeUserId, RecordCollections.INVOICES, id, isDemo)

    suspend fun saveIncomeRecord(record: IncomeRecord, isDemo: Boolean) =
        upsert(RecordCollections.INCOME_RECORDS, record.id, record, isDemo)

    suspend fun deleteIncomeRecord(id: String, isDemo: Boolean) =
        dao.deleteRecord(safeUserId, RecordCollections.INCOME_RECORDS, id, isDemo)

    suspend fun saveFundTransaction(tx: FundTransaction, isDemo: Boolean) =
        upsert(RecordCollections.FUND_TRANSACTIONS, tx.id, tx, isDemo)

    suspend fun saveAssistantMessage(msg: AssistantMessage, isDemo: Boolean) =
        upsert(RecordCollections.ASSISTANT_MESSAGES, msg.id, msg, isDemo)

    suspend fun clearAssistantMessages(isDemo: Boolean) =
        dao.clearCollection(safeUserId, RecordCollections.ASSISTANT_MESSAGES, isDemo)

    suspend fun saveNotification(notification: AppNotification, isDemo: Boolean) =
        upsert(RecordCollections.NOTIFICATIONS, notification.id, notification, isDemo)

    suspend fun clearNotifications(isDemo: Boolean) =
        dao.clearCollection(safeUserId, RecordCollections.NOTIFICATIONS, isDemo)

    suspend fun replaceWorkspace(data: WorkspaceData, isDemo: Boolean) {
        val entities = buildList {
            data.expenses.forEach { add(entity(RecordCollections.EXPENSES, it.id, isDemo, json.encodeToString(it))) }
            data.payouts.forEach { add(entity(RecordCollections.PAYOUTS, it.id, isDemo, json.encodeToString(it))) }
            data.goals.forEach { add(entity(RecordCollections.GOALS, it.id, isDemo, json.encodeToString(it))) }
            data.debts.forEach { add(entity(RecordCollections.DEBTS, it.id, isDemo, json.encodeToString(it))) }
            data.recurring.forEach { add(entity(RecordCollections.RECURRING, it.id, isDemo, json.encodeToString(it))) }
            data.clients.forEach { add(entity(RecordCollections.CLIENTS, it.id, isDemo, json.encodeToString(it))) }
            data.invoices.forEach { add(entity(RecordCollections.INVOICES, it.id, isDemo, json.encodeToString(it))) }
            data.incomeStreams.forEach { add(entity(RecordCollections.INCOME_STREAMS, it.id, isDemo, json.encodeToString(it))) }
            data.incomeRecords.forEach { add(entity(RecordCollections.INCOME_RECORDS, it.id, isDemo, json.encodeToString(it))) }
            data.projects.forEach { add(entity(RecordCollections.PROJECTS, it.id, isDemo, json.encodeToString(it))) }
            data.fundTransactions.forEach { add(entity(RecordCollections.FUND_TRANSACTIONS, it.id, isDemo, json.encodeToString(it))) }
        }
        dao.replaceWorkspaceAtomic(safeUserId, isDemo, entities)
    }

    suspend fun restoreFromBackup(backup: CasheroBackup) {
        replaceWorkspace(
            WorkspaceData(
                expenses = backup.expenses,
                payouts = backup.payouts,
                goals = backup.goals,
                debts = backup.debts,
                recurring = backup.recurring,
                clients = backup.clients,
                invoices = backup.invoices,
                incomeStreams = backup.incomeStreams,
                incomeRecords = backup.incomeRecords,
                projects = backup.projects,
                fundTransactions = backup.fundTransactions,
            ),
            isDemo = false
        )
    }

    suspend fun replaceSyncedWorkspace(data: WorkspaceData, includeExtrasFromData: Boolean = false) {
        val localMessages = dao.getRecordsByCollection(safeUserId, RecordCollections.ASSISTANT_MESSAGES, isDemo = false)
        val localNotifs = dao.getRecordsByCollection(safeUserId, RecordCollections.NOTIFICATIONS, isDemo = false)
        val entities = buildList {
            data.expenses.forEach { add(entity(RecordCollections.EXPENSES, it.id, false, json.encodeToString(it))) }
            data.payouts.forEach { add(entity(RecordCollections.PAYOUTS, it.id, false, json.encodeToString(it))) }
            data.goals.forEach { add(entity(RecordCollections.GOALS, it.id, false, json.encodeToString(it))) }
            data.debts.forEach { add(entity(RecordCollections.DEBTS, it.id, false, json.encodeToString(it))) }
            data.recurring.forEach { add(entity(RecordCollections.RECURRING, it.id, false, json.encodeToString(it))) }
            data.clients.forEach { add(entity(RecordCollections.CLIENTS, it.id, false, json.encodeToString(it))) }
            data.invoices.forEach { add(entity(RecordCollections.INVOICES, it.id, false, json.encodeToString(it))) }
            data.incomeStreams.forEach { add(entity(RecordCollections.INCOME_STREAMS, it.id, false, json.encodeToString(it))) }
            data.incomeRecords.forEach { add(entity(RecordCollections.INCOME_RECORDS, it.id, false, json.encodeToString(it))) }
            data.projects.forEach { add(entity(RecordCollections.PROJECTS, it.id, false, json.encodeToString(it))) }
            data.fundTransactions.forEach { add(entity(RecordCollections.FUND_TRANSACTIONS, it.id, false, json.encodeToString(it))) }
            if (includeExtrasFromData) {
                // Keep local items and append any remote/guest extras with distinct IDs
                addAll(localMessages)
                val existingMsgIds = localMessages.mapTo(HashSet()) { it.recordId }
                data.assistantMessages
                    .filter { it.id !in existingMsgIds }
                    .forEach { add(entity(RecordCollections.ASSISTANT_MESSAGES, it.id, false, json.encodeToString(it))) }
                addAll(localNotifs)
                val existingNotifIds = localNotifs.mapTo(HashSet()) { it.recordId }
                data.notifications
                    .filter { it.id !in existingNotifIds }
                    .forEach { add(entity(RecordCollections.NOTIFICATIONS, it.id, false, json.encodeToString(it))) }
            } else {
                // Cloud-authoritative extras when present, preserving any local-only messages/notifs
                val dataMsgIds = data.assistantMessages.mapTo(HashSet()) { it.id }
                data.assistantMessages.forEach { add(entity(RecordCollections.ASSISTANT_MESSAGES, it.id, false, json.encodeToString(it))) }
                localMessages.filter { it.recordId !in dataMsgIds }.forEach { add(it) }
                val dataNotifIds = data.notifications.mapTo(HashSet()) { it.id }
                data.notifications.forEach { add(entity(RecordCollections.NOTIFICATIONS, it.id, false, json.encodeToString(it))) }
                localNotifs.filter { it.recordId !in dataNotifIds }.forEach { add(it) }
            }
        }
        dao.replaceWorkspaceAtomic(safeUserId, isDemo = false, records = entities)
    }

    suspend fun enqueuePendingSyncOp(op: PendingSyncOp) {
        if (op.action == PendingSyncOp.ACTION_CLEAR) {
            // Drop any earlier individual ops for the same collection
            val existing = getPendingSyncOps().filter { it.collection == op.collection && it.key != op.key }
            existing.forEach { syncOpDao.delete(safeUserId, it.key) }
        }
        syncOpDao.upsert(
            PendingSyncOpEntity(
                userId = safeUserId,
                opKey = op.key,
                payloadJson = json.encodeToString(op),
                updatedAt = op.updatedAt,
            )
        )
    }

    suspend fun enqueuePendingSyncOps(ops: List<PendingSyncOp>) {
        if (ops.isEmpty()) return
        syncOpDao.upsertAll(
            ops.map { op ->
                PendingSyncOpEntity(
                    userId = safeUserId,
                    opKey = op.key,
                    payloadJson = json.encodeToString(op),
                    updatedAt = op.updatedAt,
                )
            }
        )
    }

    suspend fun removePendingSyncOp(collection: String, docId: String) {
        syncOpDao.delete(safeUserId, "$collection|$docId")
    }

    suspend fun getPendingSyncOps(): List<PendingSyncOp> {
        val raw = syncOpDao.getAll(safeUserId)
        return raw.mapNotNull { entity ->
            runCatching { json.decodeFromString<PendingSyncOp>(entity.payloadJson) }.getOrNull()
        }.sortedBy { it.updatedAt }
    }

    suspend fun countPendingSyncOps(): Int = syncOpDao.count(safeUserId)

    suspend fun clearPendingSyncOps() {
        syncOpDao.clearForUser(safeUserId)
    }

    suspend fun clearWorkspace(isDemo: Boolean) = dao.clearWorkspace(safeUserId, isDemo)

    suspend fun clearAllForCurrentUser() {
        dao.clearAllForUser(safeUserId)
        syncOpDao.clearForUser(safeUserId)
    }

    suspend fun hasAnyRecords(isDemo: Boolean): Boolean =
        dao.getRecordsByCollection(safeUserId, RecordCollections.EXPENSES, isDemo).isNotEmpty() ||
            dao.getRecordsByCollection(safeUserId, RecordCollections.PAYOUTS, isDemo).isNotEmpty() ||
            dao.getRecordsByCollection(safeUserId, RecordCollections.GOALS, isDemo).isNotEmpty() ||
            dao.getRecordsByCollection(safeUserId, RecordCollections.DEBTS, isDemo).isNotEmpty() ||
            dao.getRecordsByCollection(safeUserId, RecordCollections.RECURRING, isDemo).isNotEmpty() ||
            dao.getRecordsByCollection(safeUserId, RecordCollections.CLIENTS, isDemo).isNotEmpty() ||
            dao.getRecordsByCollection(safeUserId, RecordCollections.INVOICES, isDemo).isNotEmpty() ||
            dao.getRecordsByCollection(safeUserId, RecordCollections.INCOME_STREAMS, isDemo).isNotEmpty() ||
            dao.getRecordsByCollection(safeUserId, RecordCollections.INCOME_RECORDS, isDemo).isNotEmpty() ||
            dao.getRecordsByCollection(safeUserId, RecordCollections.PROJECTS, isDemo).isNotEmpty() ||
            dao.getRecordsByCollection(safeUserId, RecordCollections.FUND_TRANSACTIONS, isDemo).isNotEmpty()
}

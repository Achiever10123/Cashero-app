package org.cashero.ai.data

import kotlinx.serialization.Serializable
import org.cashero.ai.domain.AppNotification
import org.cashero.ai.domain.AssistantMessage
import org.cashero.ai.domain.Payout
import org.cashero.ai.domain.UserSettings
import org.cashero.ai.domain.WorkspaceData

enum class MergePreferenceChoice {
    PREFER_ACCOUNT,
    PREFER_GUEST,
}

@Serializable
data class PendingSyncOp(
    val collection: String,
    val docId: String,
    val action: String, // "upsert", "delete", or "clear"
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val key: String get() = "$collection|$docId"

    companion object {
        const val ACTION_UPSERT = "upsert"
        const val ACTION_DELETE = "delete"
        const val ACTION_CLEAR = "clear"
    }
}

data class PendingGuestMergePreview(
    val guestFinancialCount: Int,
    val guestExtraCount: Int,
    val duplicateSkippedCount: Int,
    val hasCurrencyConflict: Boolean,
    val remoteCurrency: String,
    val guestCurrency: String,
    val hasBudgetConflict: Boolean,
    val remoteBudgetMinor: Long?,
    val guestBudgetMinor: Long?,
    val hasGuestAvatar: Boolean,
    val guestWorkspace: WorkspaceData,
    val remoteSnapshot: RemoteSyncSnapshot,
    val localSettings: UserSettings,
) {
    val hasSettingsConflict: Boolean
        get() = hasCurrencyConflict || hasBudgetConflict
}

data class MergedWorkspaceResult(
    val merged: WorkspaceData,
    val toUpload: WorkspaceData,
    val mergedFinancialCount: Int,
    val mergedExtraCount: Int,
    val skippedDuplicateCount: Int = 0,
) {
    val hasGuestChanges: Boolean
        get() = mergedFinancialCount > 0 || mergedExtraCount > 0
}

data class MergedSettingsResult(
    val merged: RemoteProfileSettings,
    val changedFromRemote: Boolean,
)

fun WorkspaceData.financialRecordCount(): Int =
    expenses.count { !it.demo } +
        payouts.count { !it.demo } +
        goals.size +
        debts.size +
        recurring.size +
        clients.size +
        invoices.size +
        incomeStreams.size +
        incomeRecords.size +
        projects.size +
        fundTransactions.size

fun WorkspaceData.hasAnyFinancialData(): Boolean = financialRecordCount() > 0

fun WorkspaceData.hasAnyUserData(): Boolean =
    hasAnyFinancialData() || assistantMessages.isNotEmpty() || notifications.isNotEmpty()

fun UserSettings.toRemoteProfileSettings(): RemoteProfileSettings =
    RemoteProfileSettings(
        currency = currency,
        profile = profile,
        monthlyBudgetMinor = monthlyBudgetMinor,
        categoryBudgets = categoryBudgets,
        taxReserveRate = taxReserveRate,
        taxPaidMinor = taxPaidMinor,
        includeExpectedTaxIncome = includeExpectedTaxIncome,
        emergencyFundMonthlyTargetMinor = emergencyFundMonthlyTargetMinor,
        businessName = businessName,
        businessEmail = businessEmail,
        businessAddress = businessAddress,
        paymentDetails = paymentDetails,
    )

fun buildGuestMergePreview(
    remoteSnapshot: RemoteSyncSnapshot,
    guestWorkspace: WorkspaceData,
    localSettings: UserSettings,
    hasGuestAvatar: Boolean,
    localAccountWorkspace: WorkspaceData = WorkspaceData(),
): PendingGuestMergePreview {
    val baseWorkspace = if (remoteSnapshot.isEmpty) localAccountWorkspace else remoteSnapshot.toWorkspaceData()
    val simulated = mergeWorkspaces(
        remote = baseWorkspace,
        guest = guestWorkspace,
        useContentDedup = true,
    )
    val remoteSettings = remoteSnapshot.settings
    val hasCurrencyConflict = remoteSettings != null &&
        !remoteSettings.currency.equals(localSettings.currency, ignoreCase = true)
    val hasBudgetConflict = remoteSettings?.monthlyBudgetMinor != null &&
        localSettings.monthlyBudgetMinor != null &&
        remoteSettings.monthlyBudgetMinor != localSettings.monthlyBudgetMinor

    return PendingGuestMergePreview(
        guestFinancialCount = simulated.mergedFinancialCount,
        guestExtraCount = simulated.mergedExtraCount,
        duplicateSkippedCount = simulated.skippedDuplicateCount,
        hasCurrencyConflict = hasCurrencyConflict,
        remoteCurrency = remoteSettings?.currency ?: localSettings.currency,
        guestCurrency = localSettings.currency,
        hasBudgetConflict = hasBudgetConflict,
        remoteBudgetMinor = remoteSettings?.monthlyBudgetMinor,
        guestBudgetMinor = localSettings.monthlyBudgetMinor,
        hasGuestAvatar = hasGuestAvatar,
        guestWorkspace = guestWorkspace,
        remoteSnapshot = remoteSnapshot,
        localSettings = localSettings,
    )
}

fun mergeWorkspaces(
    remote: WorkspaceData,
    guest: WorkspaceData,
    useContentDedup: Boolean = false,
): MergedWorkspaceResult {
    var skippedDupes = 0

    val (expenses, addedExpenses, dupExpenses) = mergeItems(
        remoteItems = remote.expenses.filterNot { it.demo },
        guestItems = guest.expenses.filterNot { it.demo },
        idSelector = { it.id },
        contentKeySelector = if (useContentDedup) {
            { "${it.date}|${it.amountMinor}|${it.currency.uppercase()}|${it.note.trim().lowercase()}" }
        } else null,
    )
    skippedDupes += dupExpenses

    val (payouts, addedPayouts, dupPayouts) = mergeItems(
        remoteItems = remote.payouts.filterNot { it.demo },
        guestItems = guest.payouts.filterNot { it.demo },
        idSelector = { it.id },
        contentKeySelector = if (useContentDedup) {
            { "${it.year}|${it.month}|${it.amountMinor}|${it.currency.uppercase()}|${it.note.trim().lowercase()}" }
        } else null,
    )
    skippedDupes += dupPayouts

    val (goals, addedGoals, dupGoals) = mergeItems(
        remote.goals,
        guest.goals,
        idSelector = { it.id },
        contentKeySelector = if (useContentDedup) {
            { "${it.name.trim().lowercase()}|${it.targetMinor}" }
        } else null,
    )
    skippedDupes += dupGoals

    val (debts, addedDebts, dupDebts) = mergeItems(
        remote.debts,
        guest.debts,
        idSelector = { it.id },
        contentKeySelector = if (useContentDedup) {
            { "${it.name.trim().lowercase()}|${it.originalBalanceMinor}" }
        } else null,
    )
    skippedDupes += dupDebts

    val (recurring, addedRecurring, dupRecurring) = mergeItems(
        remote.recurring,
        guest.recurring,
        idSelector = { it.id },
        contentKeySelector = if (useContentDedup) {
            { "${it.name.trim().lowercase()}|${it.amountMinor}|${it.frequency.lowercase()}|${it.dayOfMonth}" }
        } else null,
    )
    skippedDupes += dupRecurring

    val (clients, addedClients, dupClients) = mergeItems(
        remote.clients,
        guest.clients,
        idSelector = { it.id },
        contentKeySelector = if (useContentDedup) {
            { "${it.name.trim().lowercase()}|${it.email.trim().lowercase()}" }
        } else null,
    )
    skippedDupes += dupClients

    val (invoices, addedInvoices, dupInvoices) = mergeItems(
        remote.invoices,
        guest.invoices,
        idSelector = { it.id },
        contentKeySelector = null,
    )
    skippedDupes += dupInvoices

    val (incomeStreams, addedStreams, dupStreams) = mergeItems(
        remote.incomeStreams,
        guest.incomeStreams,
        idSelector = { it.id },
        contentKeySelector = if (useContentDedup) {
            { "${it.name.trim().lowercase()}|${it.type.trim().lowercase()}" }
        } else null,
    )
    skippedDupes += dupStreams

    val (incomeRecords, addedIncome, dupIncome) = mergeItems(
        remote.incomeRecords,
        guest.incomeRecords,
        idSelector = { it.id },
        contentKeySelector = if (useContentDedup) {
            { "${it.date}|${it.amountMinor}|${it.currency.uppercase()}|${it.description.trim().lowercase()}" }
        } else null,
    )
    skippedDupes += dupIncome

    val (projects, addedProjects, dupProjects) = mergeItems(
        remote.projects,
        guest.projects,
        idSelector = { it.id },
        contentKeySelector = if (useContentDedup) {
            { it.name.trim().lowercase() }
        } else null,
    )
    skippedDupes += dupProjects

    val (fundTransactions, addedFunds, dupFunds) = mergeItems(
        remote.fundTransactions,
        guest.fundTransactions,
        idSelector = { it.id },
        contentKeySelector = if (useContentDedup) {
            { "${it.date}|${it.type.lowercase()}|${it.amountMinor}|${it.note.trim().lowercase()}" }
        } else null,
    )
    skippedDupes += dupFunds

    val (assistantMessages, addedMessages, _) = mergeItems(
        remote.assistantMessages,
        guest.assistantMessages,
        idSelector = { it.id },
        contentKeySelector = if (useContentDedup) {
            { "${it.isUser}|${it.timestamp}|${it.text.trim().lowercase()}" }
        } else null,
    )
    val (notifications, addedNotifications, _) = mergeItems(
        remote.notifications,
        guest.notifications,
        idSelector = { it.id },
        contentKeySelector = if (useContentDedup) {
            { "${it.type}|${it.timestamp}|${it.message.trim().lowercase()}" }
        } else null,
    )

    val merged = WorkspaceData(
        expenses = expenses.sortedByDescending { it.date },
        payouts = payouts.sortedWith(compareByDescending<Payout> { it.year }.thenByDescending { it.month }),
        goals = goals,
        debts = debts,
        recurring = recurring,
        clients = clients.sortedBy { it.name },
        invoices = invoices.sortedByDescending { it.issuedDate },
        incomeStreams = incomeStreams.sortedBy { it.name },
        incomeRecords = incomeRecords.sortedByDescending { it.date },
        projects = projects.sortedBy { it.name },
        fundTransactions = fundTransactions.sortedByDescending { it.date },
        assistantMessages = assistantMessages.sortedBy { it.timestamp },
        notifications = notifications.sortedByDescending { it.timestamp },
    )

    val toUpload = WorkspaceData(
        expenses = addedExpenses,
        payouts = addedPayouts,
        goals = addedGoals,
        debts = addedDebts,
        recurring = addedRecurring,
        clients = addedClients,
        invoices = addedInvoices,
        incomeStreams = addedStreams,
        incomeRecords = addedIncome,
        projects = addedProjects,
        fundTransactions = addedFunds,
        assistantMessages = addedMessages,
        notifications = addedNotifications,
    )

    return MergedWorkspaceResult(
        merged = merged,
        toUpload = toUpload,
        mergedFinancialCount = toUpload.financialRecordCount(),
        mergedExtraCount = addedMessages.size + addedNotifications.size,
        skippedDuplicateCount = skippedDupes,
    )
}

fun mergeSettingsOnSignIn(
    remote: RemoteProfileSettings?,
    local: UserSettings,
    currencyChoice: MergePreferenceChoice = MergePreferenceChoice.PREFER_ACCOUNT,
    budgetChoice: MergePreferenceChoice = MergePreferenceChoice.PREFER_ACCOUNT,
): MergedSettingsResult {
    if (remote == null) {
        return MergedSettingsResult(
            merged = local.toRemoteProfileSettings(),
            changedFromRemote = true,
        )
    }
    val mergedCategoryBudgets = LinkedHashMap<String, Long>().apply {
        putAll(local.categoryBudgets)
        putAll(remote.categoryBudgets)
    }
    val chosenCurrency = if (currencyChoice == MergePreferenceChoice.PREFER_GUEST) {
        local.currency
    } else {
        remote.currency
    }
    val chosenBudget = when {
        budgetChoice == MergePreferenceChoice.PREFER_GUEST && local.monthlyBudgetMinor != null -> local.monthlyBudgetMinor
        else -> remote.monthlyBudgetMinor ?: local.monthlyBudgetMinor
    }
    val merged = remote.copy(
        currency = chosenCurrency,
        monthlyBudgetMinor = chosenBudget,
        categoryBudgets = mergedCategoryBudgets,
        taxReserveRate = if (remote.taxReserveRate > 0.0) remote.taxReserveRate else local.taxReserveRate,
        taxPaidMinor = if (remote.taxPaidMinor > 0L) remote.taxPaidMinor else local.taxPaidMinor,
        emergencyFundMonthlyTargetMinor = if (remote.emergencyFundMonthlyTargetMinor > 0L) {
            remote.emergencyFundMonthlyTargetMinor
        } else {
            local.emergencyFundMonthlyTargetMinor
        },
        businessName = remote.businessName.ifBlank { local.businessName },
        businessEmail = remote.businessEmail.ifBlank { local.businessEmail },
        businessAddress = remote.businessAddress.ifBlank { local.businessAddress },
        paymentDetails = remote.paymentDetails.ifBlank { local.paymentDetails },
    )
    return MergedSettingsResult(
        merged = merged,
        changedFromRemote = merged != remote,
    )
}

/**
 * Reconciles an incoming cloud snapshot with any queued offline mutations so offline edits
 * stay visible and offline deletes never flicker back into the UI before syncing.
 */
fun applyPendingOpsToRemote(
    remote: WorkspaceData,
    local: WorkspaceData,
    pendingOps: List<PendingSyncOp>,
): WorkspaceData {
    if (pendingOps.isEmpty()) return remote
    val cleared = pendingOps
        .filter { it.action == PendingSyncOp.ACTION_CLEAR }
        .mapTo(HashSet()) { it.collection }
    val deletes = pendingOps
        .filter { it.action == PendingSyncOp.ACTION_DELETE }
        .groupBy({ it.collection }, { it.docId })
        .mapValues { it.value.toSet() }
    val upserts = pendingOps
        .filter { it.action == PendingSyncOp.ACTION_UPSERT }
        .groupBy({ it.collection }, { it.docId })
        .mapValues { it.value.toSet() }

    return WorkspaceData(
        expenses = reconcileCollection(remote.expenses, local.expenses, "expenses", deletes, upserts, cleared) { it.id }
            .sortedByDescending { it.date },
        payouts = reconcileCollection(remote.payouts, local.payouts, "payouts", deletes, upserts, cleared) { it.id }
            .sortedWith(compareByDescending<Payout> { it.year }.thenByDescending { it.month }),
        goals = reconcileCollection(remote.goals, local.goals, "goals", deletes, upserts, cleared) { it.id },
        debts = reconcileCollection(remote.debts, local.debts, "debts", deletes, upserts, cleared) { it.id },
        recurring = reconcileCollection(remote.recurring, local.recurring, "recurring", deletes, upserts, cleared) { it.id },
        clients = reconcileCollection(remote.clients, local.clients, "clients", deletes, upserts, cleared) { it.id }
            .sortedBy { it.name },
        invoices = reconcileCollection(remote.invoices, local.invoices, "invoices", deletes, upserts, cleared) { it.id }
            .sortedByDescending { it.issuedDate },
        incomeStreams = reconcileCollection(remote.incomeStreams, local.incomeStreams, "streams", deletes, upserts, cleared) { it.id }
            .sortedBy { it.name },
        incomeRecords = reconcileCollection(remote.incomeRecords, local.incomeRecords, "income", deletes, upserts, cleared) { it.id }
            .sortedByDescending { it.date },
        projects = reconcileCollection(remote.projects, local.projects, "projects", deletes, upserts, cleared) { it.id }
            .sortedBy { it.name },
        fundTransactions = reconcileCollection(remote.fundTransactions, local.fundTransactions, "funds", deletes, upserts, cleared) { it.id }
            .sortedByDescending { it.date },
        assistantMessages = reconcileCollection(
            remote.assistantMessages,
            local.assistantMessages,
            RecordCollections.ASSISTANT_MESSAGES,
            deletes,
            upserts,
            cleared,
        ) { it.id }.sortedBy { it.timestamp },
        notifications = reconcileCollection(
            remote.notifications,
            local.notifications,
            RecordCollections.NOTIFICATIONS,
            deletes,
            upserts,
            cleared,
        ) { it.id }.sortedByDescending { it.timestamp },
    )
}

private fun <T> reconcileCollection(
    remoteItems: List<T>,
    localItems: List<T>,
    collectionKey: String,
    deletes: Map<String, Set<String>>,
    upserts: Map<String, Set<String>>,
    cleared: Set<String>,
    idSelector: (T) -> String,
): List<T> {
    if (collectionKey in cleared) {
        val localUpserts = upserts[collectionKey].orEmpty()
        return localItems.filter { idSelector(it) in localUpserts }
    }
    val deletedIds = deletes[collectionKey].orEmpty()
    val upsertIds = upserts[collectionKey].orEmpty()
    val localById = localItems.associateBy(idSelector)
    val result = LinkedHashMap<String, T>()
    for (item in remoteItems) {
        val id = idSelector(item)
        if (id !in deletedIds) {
            result[id] = item
        }
    }
    for (id in upsertIds) {
        val localItem = localById[id]
        if (localItem != null && id !in deletedIds) {
            result[id] = localItem
        }
    }
    return result.values.toList()
}

private data class MergeTriple<T>(
    val merged: List<T>,
    val added: List<T>,
    val skippedDuplicates: Int,
)

private fun <T> mergeItems(
    remoteItems: List<T>,
    guestItems: List<T>,
    idSelector: (T) -> String,
    contentKeySelector: ((T) -> String)?,
): MergeTriple<T> {
    val seenIds = HashSet<String>(remoteItems.size + guestItems.size)
    val seenContent = if (contentKeySelector != null) HashSet<String>(remoteItems.size + guestItems.size) else null
    val merged = ArrayList<T>(remoteItems.size + guestItems.size)
    val added = ArrayList<T>()
    var skippedDuplicates = 0

    for (item in remoteItems) {
        val id = idSelector(item)
        if (seenIds.add(id)) {
            merged.add(item)
            if (contentKeySelector != null) {
                seenContent?.add(contentKeySelector(item))
            }
        }
    }
    for (item in guestItems) {
        val id = idSelector(item)
        if (id in seenIds) {
            skippedDuplicates++
            continue
        }
        val contentKey = contentKeySelector?.invoke(item)
        if (contentKey != null && seenContent != null && contentKey in seenContent) {
            skippedDuplicates++
            continue
        }
        seenIds.add(id)
        if (contentKey != null) seenContent?.add(contentKey)
        merged.add(item)
        added.add(item)
    }
    return MergeTriple(merged, added, skippedDuplicates)
}

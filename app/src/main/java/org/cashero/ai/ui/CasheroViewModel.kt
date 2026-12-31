package org.cashero.ai.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.util.Log
import org.cashero.ai.data.AdminRepository
import org.cashero.ai.data.AnalyticsEventRecord
import org.cashero.ai.data.AppUpdateInfo
import org.cashero.ai.data.AppUpdateManager
import org.cashero.ai.data.AuthErrorInfo
import org.cashero.ai.data.AuthService
import org.cashero.ai.data.AvatarManager
import org.cashero.ai.data.CasheroRepository
import org.cashero.ai.data.CloudSyncRepository
import org.cashero.ai.data.FeedbackEffect
import org.cashero.ai.data.FeedbackEngine
import org.cashero.ai.data.FeedbackSubmission
import org.cashero.ai.data.GUEST_USER_ID
import org.cashero.ai.data.GeminiAiService
import org.cashero.ai.data.MergePreferenceChoice
import org.cashero.ai.data.NotificationHelper
import org.cashero.ai.data.PendingGuestMergePreview
import org.cashero.ai.data.PendingSyncOp
import org.cashero.ai.data.PreferencesRepository
import org.cashero.ai.data.QuoteService
import org.cashero.ai.data.ReceiptScanResult
import org.cashero.ai.data.RecordCollections
import org.cashero.ai.data.RemoteProfileSettings
import org.cashero.ai.data.UpdateCheckResult
import org.cashero.ai.data.UpdateDownloadState
import org.cashero.ai.data.activeAppCheckModeLabel
import org.cashero.ai.data.applyPendingOpsToRemote
import org.cashero.ai.data.buildGuestMergePreview
import org.cashero.ai.data.forceRefreshAppCheckToken
import org.cashero.ai.data.hasAnyFinancialData
import org.cashero.ai.data.hasAnyUserData
import org.cashero.ai.data.mergeSettingsOnSignIn
import org.cashero.ai.data.mergeWorkspaces
import org.cashero.ai.work.SyncRetryWorker
import org.cashero.ai.widget.CasheroSummaryWidget
import org.cashero.ai.domain.AppNotification
import org.cashero.ai.domain.AssistantMessage
import org.cashero.ai.domain.AuthValidator
import org.cashero.ai.domain.BackupPreviewSummary
import org.cashero.ai.domain.CasheroBackup
import org.cashero.ai.domain.Client
import org.cashero.ai.domain.CsvAndBackupUtils
import org.cashero.ai.domain.CsvImportResult
import org.cashero.ai.domain.DailyQuote
import org.cashero.ai.domain.DebtAccount
import org.cashero.ai.domain.DebtStrategy
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.FundTransaction
import org.cashero.ai.domain.HistoryFilters
import org.cashero.ai.domain.IncomeRecord
import org.cashero.ai.domain.IncomeStream
import org.cashero.ai.domain.IntelligenceEngine
import org.cashero.ai.domain.Invoice
import org.cashero.ai.domain.InvoiceLineItem
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.Payout
import org.cashero.ai.domain.PendingAssistantAction
import org.cashero.ai.domain.PinSecurity
import org.cashero.ai.domain.Project
import org.cashero.ai.domain.RecurringRule
import org.cashero.ai.domain.SavingsGoal
import org.cashero.ai.domain.UserSettings
import org.cashero.ai.domain.WorkspaceData
import java.time.LocalDate

data class PendingRestoreState(
    val backup: CasheroBackup,
    val summary: BackupPreviewSummary,
)

data class PendingCsvImportState(
    val totalParsed: Int,
    val toAdd: List<Expense>,
    val duplicateCount: Int,
    val ignoredCredits: Int,
    val errorCount: Int,
    val sampleErrors: List<String>,
    val expenseDrafts: List<org.cashero.ai.domain.StatementExpenseDraft> = emptyList(),
    val creditDrafts: List<org.cashero.ai.domain.StatementCreditDraft> = emptyList(),
    val sourceLabel: String = "CSV",
    val sourceJobId: String? = null,
    val failedChunkCount: Int = 0,
    val warningMessage: String = "",
    val duplicateCreditCount: Int = 0,
    val pairedTransferCount: Int = 0,
    val pairedRefundCount: Int = 0,
    val reportedTotalDebitsMinor: Long? = null,
    val reportedTotalCreditsMinor: Long? = null,
    val sourceFileName: String = "",
)

data class CasheroUiState(
    val isLoaded: Boolean = false,
    val settings: UserSettings = UserSettings(),
    val workspace: WorkspaceData = WorkspaceData(),
    val activeMonthKey: String = MoneyUtils.currentMonthKey(),
    val activeYear: Int = LocalDate.now().year,
    val historyFilters: HistoryFilters = HistoryFilters(),
    val isUnlocked: Boolean = true,
    val dailyQuote: DailyQuote = QuoteService.randomFallback(),
    val quoteLoading: Boolean = false,
    val quoteVisible: Boolean = true,
    val lastAnalysis: String? = null,
    val lastCheckin: String? = null,
    val lastAnalysisSummary: IntelligenceEngine.LocalAnalysisSummary? = null,
    val lastCheckinSummary: IntelligenceEngine.WeeklyCheckinSummary? = null,
    val userDisplayName: String = "",
    val userEmail: String = "",
    val isEmailPasswordUser: Boolean = false,
    val avatarBitmap: Bitmap? = null,
    val isGuest: Boolean = false,
    val isAdmin: Boolean = false,
    val syncStatus: String = "Connecting...",
    val isSyncing: Boolean = false,
    val aiLoading: Boolean = false,
    val aiError: String? = null,
    val lastFailedPrompt: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class CasheroViewModel(
    baseRepository: CasheroRepository,
    private val preferences: PreferencesRepository,
    private val appContext: Context,
    private val userId: String,
    private val userDisplayName: String?,
    private val userEmail: String?,
    private val userPhotoUrl: String? = null,
    private val isEmailPasswordUser: Boolean = false,
    private val isGuest: Boolean = false,
    private val startUnlocked: Boolean = false,
    private val cloudSync: CloudSyncRepository,
    private val geminiAi: GeminiAiService,
) : ViewModel() {

    private val repository: CasheroRepository = baseRepository.forUser(userId)
    private val guestRepository: CasheroRepository = baseRepository.forUser(GUEST_USER_ID)
    private val isAdmin: Boolean = !isGuest && AdminRepository.isAdminEmail(userEmail)
    private val adminRepository = AdminRepository(appContext)

    private val _activeMonthKey = MutableStateFlow(MoneyUtils.currentMonthKey())
    private val _activeYear = MutableStateFlow(LocalDate.now().year)
    private val _historyFilters = MutableStateFlow(HistoryFilters())
    private val _isUnlocked = MutableStateFlow(startUnlocked)
    private val _pinGateInitialized = MutableStateFlow(startUnlocked)
    private val _avatarBitmap = MutableStateFlow<Bitmap?>(null)
    private var avatarSyncJob: Job? = null
    private val _dailyQuote = MutableStateFlow(QuoteService.randomFallback())
    private val _quoteLoading = MutableStateFlow(false)
    private val _quoteVisible = MutableStateFlow(true)
    private val _lastAnalysis = MutableStateFlow<String?>(null)
    private val _lastCheckin = MutableStateFlow<String?>(null)
    private val _lastAnalysisSummary = MutableStateFlow<IntelligenceEngine.LocalAnalysisSummary?>(null)
    private val _lastCheckinSummary = MutableStateFlow<IntelligenceEngine.WeeklyCheckinSummary?>(null)
    private val _syncStatus = MutableStateFlow(if (isGuest) "Local guest mode" else "Connecting...")
    private val _isSyncing = MutableStateFlow(false)
    private val _aiLoading = MutableStateFlow(false)
    private val _aiError = MutableStateFlow<String?>(null)
    private val _lastFailedPrompt = MutableStateFlow<String?>(null)

    private val _adminFeedback = MutableStateFlow<List<FeedbackSubmission>>(emptyList())
    val adminFeedback: StateFlow<List<FeedbackSubmission>> = _adminFeedback
    private val _adminAnalytics = MutableStateFlow<List<AnalyticsEventRecord>>(emptyList())
    val adminAnalytics: StateFlow<List<AnalyticsEventRecord>> = _adminAnalytics
    private val _adminLoading = MutableStateFlow(false)
    val adminLoading: StateFlow<Boolean> = _adminLoading
    private val _adminError = MutableStateFlow<String?>(null)
    val adminError: StateFlow<String?> = _adminError

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate
    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates
    private val _updateStatusMessage = MutableStateFlow<String?>(null)
    val updateStatusMessage: StateFlow<String?> = _updateStatusMessage
    private val _updateDownloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState
    private val _isUpdateDialogHidden = MutableStateFlow(false)
    val isUpdateDialogHidden: StateFlow<Boolean> = _isUpdateDialogHidden

    private val _pendingRestore = MutableStateFlow<PendingRestoreState?>(null)
    val pendingRestore: StateFlow<PendingRestoreState?> = _pendingRestore
    private val _pendingCsvImport = MutableStateFlow<PendingCsvImportState?>(null)
    val pendingCsvImport: StateFlow<PendingCsvImportState?> = _pendingCsvImport
    private val _pendingGuestMergePreview = MutableStateFlow<PendingGuestMergePreview?>(null)
    val pendingGuestMergePreview: StateFlow<PendingGuestMergePreview?> = _pendingGuestMergePreview
    private val _pendingSyncCount = MutableStateFlow(0)
    val pendingSyncCount: StateFlow<Int> = _pendingSyncCount
    private val importStore: org.cashero.ai.data.StatementImportStore = run {
        val db = org.cashero.ai.data.CasheroDatabase.getInstance(appContext)
        org.cashero.ai.data.StatementImportStore(
            metadataDao = db.importMetadataDao(),
            importJobDao = db.importJobDao(),
            appContext = appContext,
        )
    }
    private val _activeImportJob = MutableStateFlow<org.cashero.ai.domain.StatementImportJob?>(null)
    val activeImportJob: StateFlow<org.cashero.ai.domain.StatementImportJob?> = _activeImportJob
    private val _statementReviewQueue = MutableStateFlow<List<org.cashero.ai.domain.StatementReviewQueueItem>>(emptyList())
    val statementReviewQueue: StateFlow<List<org.cashero.ai.domain.StatementReviewQueueItem>> = _statementReviewQueue
    private val _lastImportBatch = MutableStateFlow<org.cashero.ai.domain.LastImportBatch?>(null)
    val lastImportBatch: StateFlow<org.cashero.ai.domain.LastImportBatch?> = _lastImportBatch
    private val _pendingLockedPdf = MutableStateFlow<org.cashero.ai.domain.PendingLockedPdfPrompt?>(null)
    val pendingLockedPdf: StateFlow<org.cashero.ai.domain.PendingLockedPdfPrompt?> = _pendingLockedPdf
    private val _importHistory = MutableStateFlow<List<org.cashero.ai.domain.ImportHistoryBatch>>(emptyList())
    val importHistory: StateFlow<List<org.cashero.ai.domain.ImportHistoryBatch>> = _importHistory
    private val _savedSenderRules = MutableStateFlow<List<org.cashero.ai.domain.SavedSenderRule>>(emptyList())
    val savedSenderRules: StateFlow<List<org.cashero.ai.domain.SavedSenderRule>> = _savedSenderRules
    private var lastObservedJobId: String? = null
    private var lastObservedJobStatus: org.cashero.ai.domain.StatementImportStatus? = null
    private val isConfirmingImport = java.util.concurrent.atomic.AtomicBoolean(false)
    private val confirmedImportJobIds = java.util.Collections.synchronizedSet(HashSet<String>())
    private val recurringLogInFlight = mutableSetOf<String>()

    private var lastAlertedPeriodKey: String = ""
    private var lastWidgetSignature: String = ""
    private var syncJob: Job? = null
    private var adminJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var initialSyncHandled = false
    private var pendingGuestMerge: WorkspaceData? = null
    private var autoUpdateChecked = false

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val feedbackEngine: FeedbackEngine = FeedbackEngine(appContext)

    private val _undoDeleteEvents = MutableSharedFlow<Expense>(extraBufferCapacity = 4)
    val undoDeleteEvents = _undoDeleteEvents.asSharedFlow()

    // Declared before init so background collectors never observe an uninitialized null Flow reference.
    private val workspaceFlow = preferences.settings
        .map { it.demoMode }
        .distinctUntilChanged()
        .flatMapLatest { isDemo -> repository.observeWorkspace(isDemo) }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            AppUpdateManager.cleanupOldUpdateApks(appContext)
        }
        avatarSyncJob = viewModelScope.launch {
            val localAvatar = AvatarManager.loadAvatarBitmap(appContext, userId)
            if (localAvatar != null) {
                _avatarBitmap.value = localAvatar
            }
            if (!isGuest) {
                val remoteBase64 = cloudSync.fetchAvatarBase64(userId).getOrNull()
                if (!remoteBase64.isNullOrBlank()) {
                    val syncedBitmap = AvatarManager.saveAvatarFromBase64(appContext, userId, remoteBase64)
                    if (syncedBitmap != null) {
                        _avatarBitmap.value = syncedBitmap
                        return@launch
                    }
                }
            }
            if (localAvatar == null && !userPhotoUrl.isNullOrBlank()) {
                val googleAvatar = AvatarManager.fetchGoogleAvatarIfMissing(appContext, userId, userPhotoUrl)
                _avatarBitmap.value = googleAvatar
                if (googleAvatar != null && !isGuest) {
                    AvatarManager.encodeBitmapToBase64(googleAvatar)?.let { encoded ->
                        cloudSync.pushAvatar(encoded)
                    }
                }
            }
        }
        viewModelScope.launch {
            preferences.settings.distinctUntilChanged().collect { s ->
                feedbackEngine.hapticEnabled = s.hapticFeedbackEnabled
                if (!autoUpdateChecked) {
                    autoUpdateChecked = true
                    if (s.autoUpdateEnabled) {
                        checkForUpdates(manual = false, dismissedTag = s.dismissedUpdateTag)
                    }
                }
            }
        }
        viewModelScope.launch(Dispatchers.Default) {
            combine(
                workspaceFlow,
                preferences.settings.distinctUntilChanged(),
                _activeMonthKey,
            ) { workspace, settings, activeMonth ->
                Triple(workspace, settings, activeMonth)
            }
                .distinctUntilChanged()
                .debounce(400L)
                .collect { (workspace, settings, activeMonth) ->
                    if (!settings.onboardingComplete) return@collect
                    checkPeriodicDueAlerts(workspace, settings)
                    if (!settings.demoMode) {
                        val monthSpent = FinanceEngine.monthExpenses(workspace, activeMonth).sumOf { it.amountMinor }
                        val widgetSig = "$activeMonth|$monthSpent|${settings.monthlyBudgetMinor}|${settings.currency}|${settings.hideBalances}"
                        if (widgetSig != lastWidgetSignature) {
                            lastWidgetSignature = widgetSig
                            withContext(Dispatchers.IO) {
                                CasheroSummaryWidget.updateSummary(
                                    context = appContext,
                                    spentMinor = monthSpent,
                                    monthlyBudgetMinor = settings.monthlyBudgetMinor,
                                    currency = settings.currency,
                                    monthKey = activeMonth,
                                    hideBalances = settings.hideBalances,
                                )
                            }
                        }
                    }
                }
        }
        viewModelScope.launch {
            var lastProgressEmitAt = 0L
            var pendingEmitJob: kotlinx.coroutines.Job? = null
            combine(
                importStore.observeJobs(userId),
                org.cashero.ai.data.StatementImportLiveBus.observeForUser(userId),
            ) { persistedJobs, liveMap ->
                val activePersisted = persistedJobs.firstOrNull { it.isActive }
                val mergedActive = activePersisted?.let { dbJob ->
                    val liveJob = liveMap[dbJob.jobId]
                    if (liveJob != null &&
                        liveJob.completedChunks + liveJob.failedChunks >= dbJob.completedChunks + dbJob.failedChunks
                    ) {
                        liveJob.copy(
                            isHidden = dbJob.isHidden,
                            stopAndReviewRequested = dbJob.stopAndReviewRequested,
                            cancelRequested = dbJob.cancelRequested,
                        )
                    } else {
                        dbJob
                    }
                }
                mergedActive to persistedJobs.firstOrNull()
            }.collect { (active, latest) ->
                val prevActive = _activeImportJob.value
                val isCriticalChange = (prevActive == null) != (active == null) ||
                    prevActive?.jobId != active?.jobId ||
                    prevActive?.status != active?.status ||
                    prevActive?.isHidden != active?.isHidden ||
                    prevActive?.stopAndReviewRequested != active?.stopAndReviewRequested ||
                    prevActive?.cancelRequested != active?.cancelRequested
                val now = System.currentTimeMillis()
                if (active == null) {
                    pendingEmitJob?.cancel()
                    pendingEmitJob = null
                    if (prevActive != null) {
                        _activeImportJob.value = null
                    }
                } else if (isCriticalChange || active.progressFraction >= 1f || now - lastProgressEmitAt >= 250L) {
                    pendingEmitJob?.cancel()
                    pendingEmitJob = null
                    if (!active.sameDisplayState(prevActive)) {
                        lastProgressEmitAt = now
                        _activeImportJob.value = active
                    }
                } else if (!active.sameDisplayState(prevActive)) {
                    val waitMs = (250L - (now - lastProgressEmitAt)).coerceAtLeast(16L)
                    pendingEmitJob?.cancel()
                    pendingEmitJob = viewModelScope.launch {
                        kotlinx.coroutines.delay(waitMs)
                        if (!active.sameDisplayState(_activeImportJob.value)) {
                            lastProgressEmitAt = System.currentTimeMillis()
                            _activeImportJob.value = active
                        }
                    }
                }

                if (latest != null) {
                    val isNewTransition = latest.jobId == lastObservedJobId &&
                        lastObservedJobStatus != latest.status &&
                        (lastObservedJobStatus == org.cashero.ai.domain.StatementImportStatus.RUNNING ||
                            lastObservedJobStatus == org.cashero.ai.domain.StatementImportStatus.PREPARING)
                    if (isNewTransition) {
                        when (latest.status) {
                            org.cashero.ai.domain.StatementImportStatus.AWAITING_REVIEW -> {
                                if (!latest.isHidden &&
                                    _pendingCsvImport.value == null &&
                                    latest.jobId !in confirmedImportJobIds
                                ) {
                                    openQueuedStatementReview(latest.jobId)
                                } else {
                                    emitMessage("${latest.foundTotal} transaction(s) from ${latest.fileName} ready to review.")
                                }
                            }
                            org.cashero.ai.domain.StatementImportStatus.FAILED -> {
                                emitMessage(latest.errorMessage.ifBlank { "Statement import failed." })
                            }
                            else -> Unit
                        }
                    }
                    lastObservedJobId = latest.jobId
                    lastObservedJobStatus = latest.status
                }
            }
        }
        viewModelScope.launch {
            importStore.observeReviewQueue(userId).collect { items ->
                _statementReviewQueue.value = items
            }
        }
        viewModelScope.launch {
            importStore.observeImportHistory(userId).collect { batches ->
                _importHistory.value = batches
            }
        }
        viewModelScope.launch {
            importStore.observeSenderRules(userId).collect { rules ->
                _savedSenderRules.value = rules
            }
        }
        refreshDailyQuote()
        if (!isGuest) {
            registerNetworkMonitor()
            viewModelScope.launch {
                _pendingSyncCount.value = repository.getPendingSyncOps().size
            }
            startCloudSync()
            trackEvent("app_open", screen = "dashboard")
            if (isAdmin) {
                refreshAdminData()
            }
        }
    }

    private fun registerNetworkMonitor() {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                viewModelScope.launch {
                    if (repository.getPendingSyncOps().isNotEmpty()) {
                        flushPendingSyncQueue()
                    }
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    private fun startCloudSync() {
        if (isGuest) return
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            _syncStatus.value = "Syncing..."
            try {
                cloudSync.observeAll(userId).collect { snapshot ->
                    val remoteWorkspace = snapshot.toWorkspaceData()
                    val pendingOps = repository.getPendingSyncOps()
                    _pendingSyncCount.value = pendingOps.size
                    if (!initialSyncHandled) {
                        initialSyncHandled = true
                        val guestWorkspace = guestRepository.observeWorkspace(isDemo = false).first()
                        if (guestWorkspace.hasAnyFinancialData()) {
                            // Keep cloud account visible immediately while user chooses how to merge guest data
                            if (!snapshot.isEmpty) {
                                val localAcc = repository.observeWorkspace(isDemo = false).first()
                                val reconciled = applyPendingOpsToRemote(remoteWorkspace, localAcc, pendingOps)
                                repository.replaceSyncedWorkspace(reconciled, includeExtrasFromData = false)
                            }
                            val localAccForPreview = repository.observeWorkspace(isDemo = false).first()
                            val localSettings = preferences.settings.first()
                            val hasGuestAvatar = AvatarManager.hasAvatar(appContext, GUEST_USER_ID) &&
                                !AvatarManager.hasAvatar(appContext, userId)
                            _pendingGuestMergePreview.value = buildGuestMergePreview(
                                remoteSnapshot = snapshot,
                                guestWorkspace = guestWorkspace,
                                localSettings = localSettings,
                                hasGuestAvatar = hasGuestAvatar,
                                localAccountWorkspace = localAccForPreview,
                            )
                            _syncStatus.value = "Review guest merge"
                            return@collect
                        } else if (guestWorkspace.hasAnyUserData()) {
                            // Only messages/notifications in guest mode: carry over seamlessly
                            val baseWorkspace = if (snapshot.isEmpty) {
                                repository.observeWorkspace(isDemo = false).first()
                            } else {
                                remoteWorkspace
                            }
                            val mergeResult = mergeWorkspaces(remote = baseWorkspace, guest = guestWorkspace, useContentDedup = true)
                            repository.replaceSyncedWorkspace(mergeResult.merged, includeExtrasFromData = true)
                            val res = cloudSync.uploadWorkspaceDelta(mergeResult.toUpload, settingsToUpload = null)
                            if (res.isSuccess) {
                                guestRepository.clearWorkspace(isDemo = false)
                                _syncStatus.value = "Synced live"
                                emitMessage("Carried over your guest activity to your account.")
                            } else {
                                SyncRetryWorker.enqueue(appContext)
                                _syncStatus.value = "Sync pending: guest data kept safely on device"
                            }
                            return@collect
                        }
                        if (pendingOps.isNotEmpty()) {
                            flushPendingSyncQueue()
                        }
                        if (snapshot.isEmpty && repository.hasAnyRecords(isDemo = false)) {
                            val localWorkspace = repository.observeWorkspace(isDemo = false).first()
                            val localSettings = preferences.settings.first()
                            val res = cloudSync.uploadLocalWorkspace(localWorkspace, localSettings)
                            _syncStatus.value = if (res.isSuccess) "Synced live" else "Sync failed: ${res.exceptionOrNull()?.message.orEmpty()}"
                            return@collect
                        }
                    }
                    if (!snapshot.isEmpty || pendingGuestMerge != null || pendingOps.isNotEmpty()) {
                        val localNow = repository.observeWorkspace(isDemo = false).first()
                        val reconciled = applyPendingOpsToRemote(remoteWorkspace, localNow, pendingOps)
                        val pending = pendingGuestMerge
                        val mergedWorkspace = if (pending != null) {
                            mergeWorkspaces(remote = reconciled, guest = pending, useContentDedup = false).merged
                        } else {
                            reconciled
                        }
                        repository.replaceSyncedWorkspace(mergedWorkspace, includeExtrasFromData = false)
                        if (pending == null && _pendingGuestMergePreview.value == null && pendingOps.none { it.collection == "settings" }) {
                            snapshot.settings?.let { remote ->
                                applyRemoteSettingsIfDifferent(remote)
                            }
                        }
                    }
                    _syncStatus.value = when {
                        _pendingGuestMergePreview.value != null -> "Review guest merge"
                        pendingGuestMerge != null -> "Sync pending: guest data kept safely on device"
                        pendingOps.isNotEmpty() -> "${pendingOps.size} pending offline"
                        else -> "Synced live"
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _syncStatus.value = "Sync error: ${e.message ?: "Permission or network issue"}"
            }
        }
    }

    fun confirmGuestMerge(
        currencyChoice: MergePreferenceChoice = MergePreferenceChoice.PREFER_ACCOUNT,
        budgetChoice: MergePreferenceChoice = MergePreferenceChoice.PREFER_ACCOUNT,
    ) {
        val preview = _pendingGuestMergePreview.value ?: return
        _pendingGuestMergePreview.value = null
        viewModelScope.launch {
            _syncStatus.value = "Merging guest data..."
            val snapshot = preview.remoteSnapshot
            val localAccountWorkspace = repository.observeWorkspace(isDemo = false).first()
            val baseWorkspace = if (snapshot.isEmpty) localAccountWorkspace else snapshot.toWorkspaceData()
            val mergeResult = mergeWorkspaces(
                remote = baseWorkspace,
                guest = preview.guestWorkspace,
                useContentDedup = true,
            )
            val settingsMerge = mergeSettingsOnSignIn(
                remote = snapshot.settings,
                local = preview.localSettings,
                currencyChoice = currencyChoice,
                budgetChoice = budgetChoice,
            )

            repository.replaceSyncedWorkspace(mergeResult.merged, includeExtrasFromData = true)
            applyRemoteSettingsIfDifferent(settingsMerge.merged)

            // Carry over guest profile photo if this account doesn't have one yet
            var copiedAvatarBase64: String? = null
            if (preview.hasGuestAvatar) {
                val copied = AvatarManager.copyAvatarIfMissing(appContext, GUEST_USER_ID, userId)
                if (copied != null) {
                    _avatarBitmap.value = copied
                    copiedAvatarBase64 = AvatarManager.encodeBitmapToBase64(copied)
                }
            }

            val workspaceToUpload = if (snapshot.isEmpty) mergeResult.merged else mergeResult.toUpload
            pendingGuestMerge = workspaceToUpload.takeIf { it.hasAnyFinancialData() }
            val settingsToUpload = settingsMerge.merged.takeIf {
                snapshot.settings == null || settingsMerge.changedFromRemote
            }
            val res = if (workspaceToUpload.hasAnyUserData() || settingsToUpload != null) {
                cloudSync.uploadWorkspaceDelta(
                    workspace = workspaceToUpload,
                    settingsToUpload = settingsToUpload,
                )
            } else {
                Result.success(Unit)
            }
            if (copiedAvatarBase64 != null) {
                cloudSync.pushAvatar(copiedAvatarBase64)
            }
            if (res.isSuccess) {
                pendingGuestMerge = null
                guestRepository.clearWorkspace(isDemo = false)
                if (preview.hasGuestAvatar) AvatarManager.deleteAvatar(appContext, GUEST_USER_ID)
                _syncStatus.value = "Synced live"
                val count = mergeResult.mergedFinancialCount
                val skipped = mergeResult.skippedDuplicateCount
                val label = if (count == 1) "item" else "items"
                val suffix = if (skipped > 0) " ($skipped duplicate${if (skipped == 1) "" else "s"} skipped)" else ""
                emitMessage("Merged $count guest $label into your account$suffix.")
            } else {
                SyncRetryWorker.enqueue(appContext)
                _syncStatus.value = "Sync pending: guest data kept safely on device"
                emitMessage("Merged locally. Will sync to your account when you're back online.")
            }
        }
    }

    fun deferGuestMerge() {
        _pendingGuestMergePreview.value = null
        _syncStatus.value = "Guest merge deferred"
        emitMessage("Guest data kept safely on device. Tap Sync Now when ready to merge.")
    }

    fun discardGuestData() {
        _pendingGuestMergePreview.value = null
        viewModelScope.launch {
            guestRepository.clearWorkspace(isDemo = false)
            AvatarManager.deleteAvatar(appContext, GUEST_USER_ID)
            _syncStatus.value = "Synced live"
            emitMessage("Local guest data discarded.")
        }
    }

    suspend fun flushPendingSyncQueue() {
        if (isGuest) return
        val pendingOps = repository.getPendingSyncOps()
        _pendingSyncCount.value = pendingOps.size
        if (pendingOps.isEmpty()) return
        val localWorkspace = repository.observeWorkspace(isDemo = false).first()
        val localSettings = preferences.settings.first()
        var failed = 0
        for (op in pendingOps) {
            val res = cloudSync.executePendingOp(op, localWorkspace, localSettings)
            if (res.isSuccess) {
                repository.removePendingSyncOp(op.collection, op.docId)
            } else {
                failed++
            }
        }
        val remaining = repository.getPendingSyncOps().size
        _pendingSyncCount.value = remaining
        if (failed > 0) {
            SyncRetryWorker.enqueue(appContext)
            _syncStatus.value = "$remaining pending offline"
        } else {
            _syncStatus.value = "Synced live"
        }
    }

    suspend fun deleteAccountAndData(password: String?): AuthErrorInfo? {
        if (isGuest) {
            return AuthErrorInfo("Guest mode", "You are not signed in to a cloud account.", "Guest user")
        }
        if (isEmailPasswordUser) {
            val reauthErr = AuthService.reauthenticateEmailPassword(password.orEmpty())
            if (reauthErr != null) return reauthErr
        }
        val wipeRes = cloudSync.deleteAllUserData(userId)
        if (wipeRes.isFailure) {
            return AuthErrorInfo(
                title = "Could not delete cloud data",
                message = wipeRes.exceptionOrNull()?.message ?: "Check your connection and try again.",
                diagnosticDetails = wipeRes.exceptionOrNull()?.javaClass?.simpleName ?: "FirestoreDeleteFailed",
            )
        }
        val authErr = AuthService.deleteCurrentAccount(appContext)
        if (authErr != null) return authErr

        repository.clearAllForCurrentUser()
        importStore.clearAllForUser(userId)
        AvatarManager.deleteAvatar(appContext, userId)
        preferences.setGuestMode(false)
        return null
    }

    private suspend fun applyRemoteSettingsIfDifferent(remote: RemoteProfileSettings) {
        val current = preferences.settings.first()
        if (current.currency != remote.currency ||
            current.profile != remote.profile ||
            current.monthlyBudgetMinor != remote.monthlyBudgetMinor ||
            current.categoryBudgets != remote.categoryBudgets ||
            current.taxReserveRate != remote.taxReserveRate ||
            current.taxPaidMinor != remote.taxPaidMinor ||
            current.includeExpectedTaxIncome != remote.includeExpectedTaxIncome ||
            current.emergencyFundMonthlyTargetMinor != remote.emergencyFundMonthlyTargetMinor ||
            current.businessName != remote.businessName ||
            current.businessEmail != remote.businessEmail ||
            current.businessAddress != remote.businessAddress ||
            current.paymentDetails != remote.paymentDetails
        ) {
            preferences.restoreFinancialSettings(
                currency = remote.currency,
                profile = remote.profile,
                monthlyBudgetMinor = remote.monthlyBudgetMinor,
                taxReserveRate = remote.taxReserveRate,
                taxPaidMinor = remote.taxPaidMinor,
                includeExpectedTaxIncome = remote.includeExpectedTaxIncome,
                emergencyFundMonthlyTargetMinor = remote.emergencyFundMonthlyTargetMinor,
                categoryBudgets = remote.categoryBudgets,
                businessName = remote.businessName,
                businessEmail = remote.businessEmail,
                businessAddress = remote.businessAddress,
                paymentDetails = remote.paymentDetails,
            )
        }
    }

    fun syncNow() {
        if (isGuest || _isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            _syncStatus.value = "Syncing..."
            val localAccountWorkspace = repository.observeWorkspace(isDemo = false).first()
            val guestWorkspace = guestRepository.observeWorkspace(isDemo = false).first()
            val hasPendingGuestData = guestWorkspace.hasAnyUserData()
            val workspaceToSync = if (hasPendingGuestData) {
                mergeWorkspaces(remote = localAccountWorkspace, guest = guestWorkspace).merged.also { merged ->
                    repository.replaceSyncedWorkspace(merged, includeExtrasFromData = true)
                }
            } else {
                localAccountWorkspace
            }
            val localSettings = preferences.settings.first()
            val res = cloudSync.uploadLocalWorkspace(workspaceToSync, localSettings)
            _isSyncing.value = false
            if (res.isSuccess) {
                repository.clearPendingSyncOps()
                _pendingSyncCount.value = 0
                if (hasPendingGuestData) {
                    pendingGuestMerge = null
                    guestRepository.clearWorkspace(isDemo = false)
                }
                _syncStatus.value = "Synced live"
                emitMessage(if (hasPendingGuestData) "Guest data merged and synced." else "Cloud sync complete.")
            } else {
                val msg = res.exceptionOrNull()?.message ?: "Unknown sync error"
                _syncStatus.value = if (hasPendingGuestData) {
                    "Sync pending: guest data kept safely on device"
                } else {
                    "Sync error: $msg"
                }
                emitMessage("Sync failed: $msg")
            }
        }
    }

    private fun mirrorToCloud(
        demo: Boolean,
        pendingOp: PendingSyncOp? = null,
        op: suspend () -> Result<Unit>,
    ) {
        if (demo || isGuest) return
        viewModelScope.launch {
            val res = op()
            if (res.isSuccess) {
                pendingOp?.let { repository.removePendingSyncOp(it.collection, it.docId) }
                val remaining = repository.countPendingSyncOps()
                _pendingSyncCount.value = remaining
                _syncStatus.value = if (remaining > 0) "$remaining pending offline" else "Synced live"
            } else {
                pendingOp?.let { repository.enqueuePendingSyncOp(it) }
                val remaining = repository.countPendingSyncOps()
                _pendingSyncCount.value = remaining
                SyncRetryWorker.enqueue(appContext)
                val msg = res.exceptionOrNull()?.message ?: "Cloud update failed"
                _syncStatus.value = if (remaining > 0) "$remaining pending offline" else "Sync error: $msg"
            }
        }
    }

    private suspend fun mirrorSettingsToCloud() {
        if (isDemo() || isGuest) return
        val latest = preferences.settings.first()
        val res = cloudSync.pushSettings(latest)
        if (res.isSuccess) {
            repository.removePendingSyncOp("settings", "settings")
            val remaining = repository.countPendingSyncOps()
            _pendingSyncCount.value = remaining
            _syncStatus.value = if (remaining > 0) "$remaining pending offline" else "Synced live"
        } else {
            repository.enqueuePendingSyncOp(PendingSyncOp("settings", "settings", PendingSyncOp.ACTION_UPSERT))
            val remaining = repository.countPendingSyncOps()
            _pendingSyncCount.value = remaining
            SyncRetryWorker.enqueue(appContext)
            _syncStatus.value = "$remaining pending offline"
        }
    }

    fun trackEvent(eventName: String, screen: String = "", detail: String = "") {
        if (isGuest) return
        viewModelScope.launch {
            adminRepository.logEvent(eventName, screen, detail)
        }
    }

    suspend fun submitFeedback(category: String, subject: String, message: String): Result<String> {
        return adminRepository.submitFeedback(
            category = category,
            subject = subject,
            message = message,
            screen = "help",
            userName = userDisplayName,
            userEmail = userEmail,
        )
    }

    fun refreshAdminData() {
        if (!isAdmin || isGuest) return
        adminJob?.cancel()
        adminJob = viewModelScope.launch {
            _adminLoading.value = true
            _adminError.value = null
            launch {
                try {
                    adminRepository.observeAllFeedback().collect { list ->
                        _adminFeedback.value = list
                        _adminLoading.value = false
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _adminError.value = e.message ?: "Unable to load feedback."
                    _adminLoading.value = false
                }
            }
            launch {
                try {
                    adminRepository.observeRecentAnalytics().collect { list ->
                        _adminAnalytics.value = list
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _adminError.value = e.message ?: "Unable to load analytics."
                }
            }
        }
    }

    fun updateFeedbackStatus(id: String, status: String, reply: String) {
        if (!isAdmin) return
        viewModelScope.launch {
            adminRepository.updateFeedbackStatus(id, status, reply)
                .onSuccess { emitMessage("Feedback updated.") }
                .onFailure { emitMessage(it.message ?: "Failed to update feedback.") }
        }
    }

    fun deleteFeedback(id: String) {
        if (!isAdmin) return
        viewModelScope.launch {
            adminRepository.deleteFeedback(id)
                .onSuccess { emitMessage("Feedback deleted.") }
                .onFailure { emitMessage(it.message ?: "Failed to delete feedback.") }
        }
    }

    private val aiAndSyncFlow = combine(
        _syncStatus,
        _isSyncing,
        _aiLoading,
        _aiError,
        _lastFailedPrompt,
    ) { syncStatus, isSyncing, aiLoading, aiError, failedPrompt ->
        AiAndSyncUi(syncStatus, isSyncing, aiLoading, aiError, failedPrompt)
    }

    private data class AiAndSyncUi(
        val syncStatus: String,
        val isSyncing: Boolean,
        val aiLoading: Boolean,
        val aiError: String?,
        val lastFailedPrompt: String?,
    )

    private val extraUiFlow = combine(
        _dailyQuote,
        _quoteLoading,
        _quoteVisible,
        _lastAnalysis,
        _lastCheckin,
    ) { quote, loading, visible, analysis, checkin ->
        ExtraUi(quote, loading, visible, analysis, checkin)
    }

    private data class ExtraUi(
        val dailyQuote: DailyQuote,
        val quoteLoading: Boolean,
        val quoteVisible: Boolean,
        val lastAnalysis: String?,
        val lastCheckin: String?,
    )

    val uiState: StateFlow<CasheroUiState> = combine(
        combine(
            preferences.settings,
            workspaceFlow,
            _activeMonthKey,
            _activeYear,
            _historyFilters,
        ) { settings, workspace, activeMonth, activeYear, filters ->
            CoreUi(settings, workspace, activeMonth, activeYear, filters)
        },
        combine(
            _isUnlocked,
            _avatarBitmap,
        ) { unlocked, avatar ->
            SecurityUi(unlocked, avatar)
        },
        extraUiFlow,
        aiAndSyncFlow,
    ) { core, security, extra, aiSync ->
        val settings = core.settings
        val workspace = core.workspace
        val activeMonth = core.activeMonth
        val activeYear = core.activeYear
        val filters = core.filters
        val unlocked = security.unlocked
        val avatar = security.avatar

        if (!_pinGateInitialized.value) {
            _pinGateInitialized.value = true
            _isUnlocked.value = !settings.pinEnabled
        }

        CasheroUiState(
            isLoaded = true,
            settings = settings,
            workspace = workspace,
            activeMonthKey = activeMonth,
            activeYear = activeYear,
            historyFilters = filters,
            isUnlocked = if (!settings.pinEnabled) true else unlocked,
            dailyQuote = extra.dailyQuote,
            quoteLoading = extra.quoteLoading,
            quoteVisible = extra.quoteVisible,
            lastAnalysis = extra.lastAnalysis,
            lastCheckin = extra.lastCheckin,
            lastAnalysisSummary = _lastAnalysisSummary.value,
            lastCheckinSummary = _lastCheckinSummary.value,
            userDisplayName = userDisplayName.orEmpty(),
            userEmail = userEmail.orEmpty(),
            isEmailPasswordUser = isEmailPasswordUser,
            avatarBitmap = avatar,
            isGuest = isGuest,
            isAdmin = isAdmin,
            syncStatus = aiSync.syncStatus,
            isSyncing = aiSync.isSyncing,
            aiLoading = aiSync.aiLoading,
            aiError = aiSync.aiError,
            lastFailedPrompt = aiSync.lastFailedPrompt,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CasheroUiState(isLoaded = false)
    )

    private data class CoreUi(
        val settings: UserSettings,
        val workspace: WorkspaceData,
        val activeMonth: String,
        val activeYear: Int,
        val filters: HistoryFilters,
    )

    private data class SecurityUi(
        val unlocked: Boolean,
        val avatar: Bitmap?,
    )

    private fun isDemo(): Boolean = uiState.value.settings.demoMode
    private fun currency(): String = uiState.value.settings.currency
    private fun emitMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    fun notifyUser(msg: String) {
        emitMessage(msg)
    }

    fun selectMonth(monthKey: String) {
        _activeMonthKey.value = monthKey
    }

    fun selectYear(year: Int) {
        _activeYear.value = year
    }

    fun updateHistoryFilters(filters: HistoryFilters) {
        _historyFilters.value = filters
    }

    fun dismissDailyQuote() {
        _quoteVisible.value = false
    }

    fun refreshDailyQuote() {
        viewModelScope.launch {
            _quoteLoading.value = true
            val currentText = _dailyQuote.value.quote
            val next = QuoteService.fetchRandomQuote(excludeQuote = currentText)
            _dailyQuote.value = next
            _quoteVisible.value = true
            _quoteLoading.value = false
        }
    }

    // ─── Onboarding & Demo ─────────────────────────────────────────
    fun completeOnboarding(profile: String, currency: String, budgetInput: String) {
        viewModelScope.launch {
            val budgetMinor = MoneyUtils.toMinorUnits(budgetInput, currency)?.takeIf { it > 0L }
            preferences.completeOnboarding(profile, currency, budgetMinor)
            mirrorSettingsToCloud()
            emitMessage("Welcome to Cashero AI!")
        }
    }

    fun enterDemoMode(currency: String = uiState.value.settings.currency, profile: String = "freelancer") {
        viewModelScope.launch {
            if (!repository.hasAnyRecords(isDemo = true)) {
                repository.replaceWorkspace(FinanceEngine.createDemoWorkspace(currency), isDemo = true)
            }
            preferences.completeOnboarding(profile, currency, null)
            preferences.setDemoMode(true)
            _activeMonthKey.value = MoneyUtils.currentMonthKey()
            emitMessage("Demo mode enabled: sample data loaded.")
        }
    }

    fun exitDemoMode() {
        viewModelScope.launch {
            preferences.setDemoMode(false)
            emitMessage("Returned to your real workspace.")
        }
    }

    fun resetDemoData() {
        viewModelScope.launch {
            repository.replaceWorkspace(FinanceEngine.createDemoWorkspace(currency()), isDemo = true)
            emitMessage("Demo data reset.")
        }
    }

    // ─── Theme & Preferences ───────────────────────────────────────
    fun toggleTheme() {
        viewModelScope.launch {
            val next = if (uiState.value.settings.theme == "dark") "light" else "dark"
            preferences.updateTheme(next)
            feedbackEngine.play(if (next == "dark") FeedbackEffect.TOGGLE_ON else FeedbackEffect.TOGGLE_OFF)
        }
    }

    fun setHighContrast(enabled: Boolean) {
        viewModelScope.launch { preferences.updateHighContrast(enabled) }
    }

    fun setTextScale(scale: Float) {
        viewModelScope.launch { preferences.updateTextScale(scale) }
    }

    fun setCurrency(code: String) {
        viewModelScope.launch {
            preferences.updateCurrency(code)
            mirrorSettingsToCloud()
            emitMessage("Currency set to $code.")
        }
    }

    fun setProfile(profile: String) {
        viewModelScope.launch {
            preferences.updateProfile(profile)
            mirrorSettingsToCloud()
            emitMessage("Profile switched to ${profile.replaceFirstChar { it.uppercase() }}.")
        }
    }

    fun setMonthlyBudget(input: String) {
        viewModelScope.launch {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) {
                preferences.updateMonthlyBudget(null)
                mirrorSettingsToCloud()
                emitMessage("Monthly budget cleared.")
                return@launch
            }
            val minor = MoneyUtils.toMinorUnits(trimmed, currency())
            if (minor == null || minor < 0L) {
                emitMessage("Enter a valid budget amount.")
                return@launch
            }
            preferences.updateMonthlyBudget(minor)
            mirrorSettingsToCloud()
            emitMessage("Monthly budget saved.")
        }
    }

    fun setCategoryBudget(category: String, input: String) {
        viewModelScope.launch {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) {
                preferences.updateCategoryBudget(category, null)
                mirrorSettingsToCloud()
                emitMessage("$category limit removed.")
                return@launch
            }
            val minor = MoneyUtils.toMinorUnits(trimmed, currency())
            if (minor == null || minor <= 0L) {
                emitMessage("Enter a valid positive limit for $category.")
                return@launch
            }
            preferences.updateCategoryBudget(category, minor)
            mirrorSettingsToCloud()
            emitMessage("$category limit set to ${MoneyUtils.formatMinor(minor, currency())}.")
        }
    }

    fun updateNotificationSettings(
        enabled: Boolean? = null,
        thresholdPct: Int? = null,
        budgetLimits: Boolean? = null,
        unusualSpending: Boolean? = null,
        recurringDue: Boolean? = null,
        goalsAndPayouts: Boolean? = null,
        weeklyCheckin: Boolean? = null,
        dailyReminder: Boolean? = null,
    ) {
        viewModelScope.launch {
            preferences.updateNotificationSettings(
                enabled = enabled,
                thresholdPct = thresholdPct,
                budgetLimits = budgetLimits,
                unusualSpending = unusualSpending,
                recurringDue = recurringDue,
                goalsAndPayouts = goalsAndPayouts,
                weeklyCheckin = weeklyCheckin,
                dailyReminder = dailyReminder,
            )
        }
    }

    fun sendTestNotification() {
        val posted = NotificationHelper.postNotification(
            context = appContext,
            channelId = NotificationHelper.CHANNEL_BUDGET,
            notificationId = 9901,
            title = "Cashero Budget Alert Test",
            message = "Alerts are active! You'll be notified when category or monthly spending passes ${uiState.value.settings.budgetAlertThresholdPct}%.",
            highPriority = true,
            targetAction = NotificationHelper.ACTION_BUDGET_ALERTS,
        )
        emitMessage(
            if (posted) "Test notification sent!"
            else "Enable notification permission in Android settings to receive banner alerts."
        )
    }

    fun toggleHideBalances() {
        viewModelScope.launch {
            val next = !uiState.value.settings.hideBalances
            preferences.updateHideBalances(next)
            feedbackEngine.play(if (next) FeedbackEffect.TOGGLE_ON else FeedbackEffect.TOGGLE_OFF)
        }
    }

    fun setHideBalances(hidden: Boolean) {
        viewModelScope.launch {
            preferences.updateHideBalances(hidden)
            feedbackEngine.play(if (hidden) FeedbackEffect.TOGGLE_ON else FeedbackEffect.TOGGLE_OFF)
        }
    }

    fun setHapticFeedback(enabled: Boolean) {
        feedbackEngine.hapticEnabled = enabled
        viewModelScope.launch {
            preferences.updateHapticFeedback(enabled)
            if (enabled) {
                feedbackEngine.playHapticOnly(FeedbackEffect.TOGGLE_ON)
            }
        }
    }

    fun previewHaptic() {
        feedbackEngine.playHapticOnly(FeedbackEffect.SUCCESS)
    }

    fun setHomeGuideDismissed(dismissed: Boolean) {
        viewModelScope.launch {
            preferences.setHomeGuideDismissed(dismissed)
        }
    }

    fun saveCustomAvatar(uri: Uri) {
        avatarSyncJob?.cancel()
        viewModelScope.launch {
            AvatarManager.saveCustomAvatarFromUri(appContext, userId, uri)
                .onSuccess { bitmap ->
                    _avatarBitmap.value = bitmap
                    feedbackEngine.play(FeedbackEffect.SUCCESS)
                    if (isGuest) {
                        emitMessage("Profile picture updated on this device.")
                    } else {
                        val encoded = AvatarManager.encodeBitmapToBase64(bitmap)
                        if (encoded == null) {
                            emitMessage("Profile picture saved on this device.")
                            return@onSuccess
                        }
                        cloudSync.pushAvatar(encoded)
                            .onSuccess {
                                emitMessage("Profile picture updated and synced to your account.")
                            }
                            .onFailure {
                                emitMessage("Saved on this device. Cloud sync failed; try again later.")
                            }
                    }
                }
                .onFailure { err ->
                    feedbackEngine.play(FeedbackEffect.ERROR)
                    emitMessage(err.message ?: "Could not save profile picture.")
                }
        }
    }

    fun removeCustomAvatar() {
        avatarSyncJob?.cancel()
        viewModelScope.launch {
            AvatarManager.deleteAvatar(appContext, userId)
            _avatarBitmap.value = null
            feedbackEngine.play(FeedbackEffect.DELETE)
            if (!isGuest) {
                cloudSync.deleteAvatar()
            }
            emitMessage("Profile picture removed.")
        }
    }

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String,
    ): AuthErrorInfo? {
        val error = AuthService.changePassword(
            currentPassword = currentPassword,
            newPassword = newPassword,
            confirmPassword = confirmPassword,
        )
        if (error == null) {
            feedbackEngine.play(FeedbackEffect.SUCCESS)
            emitMessage("Password updated securely.")
        } else {
            feedbackEngine.play(FeedbackEffect.ERROR)
        }
        return error
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.updateAutoUpdateEnabled(enabled)
            feedbackEngine.play(if (enabled) FeedbackEffect.TOGGLE_ON else FeedbackEffect.TOGGLE_OFF)
            if (enabled) {
                checkForUpdates(manual = false, dismissedTag = uiState.value.settings.dismissedUpdateTag)
            }
        }
    }

    fun checkForUpdates(manual: Boolean = true, dismissedTag: String = "") {
        if (_isCheckingUpdates.value) return
        viewModelScope.launch {
            _isCheckingUpdates.value = true
            if (manual) _updateStatusMessage.value = "Checking GitHub releases..."
            when (val res = AppUpdateManager.checkForUpdates()) {
                is UpdateCheckResult.Available -> {
                    val info = res.info
                    if (!manual && dismissedTag.isNotBlank() && dismissedTag == info.latestTag) {
                        _updateStatusMessage.value = "Update ${info.latestTag} available"
                    } else {
                        _availableUpdate.value = info
                        _isUpdateDialogHidden.value = false
                        _updateStatusMessage.value = "Update ${info.latestTag} available"
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _updateStatusMessage.value = "Up to date (v${res.currentVersion})"
                    if (manual) emitMessage("You are on the latest version (v${res.currentVersion}).")
                }
                is UpdateCheckResult.Error -> {
                    _updateStatusMessage.value = if (manual) res.message else null
                    if (manual) emitMessage(res.message)
                }
            }
            _isCheckingUpdates.value = false
        }
    }

    fun keepCurrentVersion(tag: String) {
        cancelUpdateDownload()
        _availableUpdate.value = null
        _isUpdateDialogHidden.value = false
        viewModelScope.launch {
            preferences.setDismissedUpdateTag(tag)
            emitMessage("Keeping current version.")
        }
    }

    fun hideUpdateDialog() {
        if (_updateDownloadState.value is UpdateDownloadState.Downloading) {
            _isUpdateDialogHidden.value = true
        }
    }

    fun showUpdateDialog() {
        _isUpdateDialogHidden.value = false
    }

    fun dismissUpdateDialog() {
        if (_updateDownloadState.value is UpdateDownloadState.Downloading) {
            _isUpdateDialogHidden.value = true
        } else {
            _availableUpdate.value = null
            _isUpdateDialogHidden.value = false
            _updateDownloadState.value = UpdateDownloadState.Idle
        }
    }

    fun startInAppUpdate(info: AppUpdateInfo) {
        if (_updateDownloadState.value is UpdateDownloadState.Downloading) return
        _isUpdateDialogHidden.value = false
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _updateDownloadState.value = UpdateDownloadState.Downloading(
                progress = 0f,
                downloadedBytes = 0L,
                totalBytes = info.apkSizeBytes,
                verifying = false,
            )
            val result = AppUpdateManager.downloadApk(
                context = appContext,
                info = info,
                onProgress = { downloaded, total, verifying ->
                    val pct = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                    _updateDownloadState.value = UpdateDownloadState.Downloading(
                        progress = pct,
                        downloadedBytes = downloaded,
                        totalBytes = total,
                        verifying = verifying,
                    )
                },
            )
            result.onSuccess { file ->
                val compat = withContext(Dispatchers.IO) {
                    AppUpdateManager.verifyUpdateCompatibility(appContext, file)
                }
                _isUpdateDialogHidden.value = false
                _updateDownloadState.value = UpdateDownloadState.ReadyToInstall(
                    apkPath = file.absolutePath,
                    compatibility = compat,
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _isUpdateDialogHidden.value = false
                _updateDownloadState.value = UpdateDownloadState.Error(
                    err.message ?: "Failed to download update."
                )
            }
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _isUpdateDialogHidden.value = false
        _updateDownloadState.value = UpdateDownloadState.Idle
    }

    fun deleteCachedUpdateApkAndDismiss() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        viewModelScope.launch(Dispatchers.IO) {
            AppUpdateManager.deleteCachedUpdateApks(appContext)
        }
        _availableUpdate.value = null
        _isUpdateDialogHidden.value = false
        _updateDownloadState.value = UpdateDownloadState.Idle
    }

    fun setAutoLockTimeout(seconds: Int) {
        viewModelScope.launch {
            preferences.updateAutoLockTimeout(seconds)
            val label = when (seconds) {
                0 -> "immediately"
                60 -> "after 1 min"
                300 -> "after 5 min"
                else -> "disabled"
            }
            emitMessage("Auto-lock set to $label.")
        }
    }

    fun lockApp() {
        if (uiState.value.settings.pinEnabled) {
            _isUnlocked.value = false
        }
    }

    fun onAppResumedAfter(elapsedMillis: Long) {
        val s = uiState.value.settings
        if (!s.pinEnabled) return
        val timeout = s.autoLockTimeoutSeconds
        if (timeout >= 0 && elapsedMillis >= timeout * 1000L) {
            _isUnlocked.value = false
        }
    }

    fun updateBusinessDetails(name: String, email: String, address: String, paymentDetails: String) {
        viewModelScope.launch {
            preferences.updateBusinessDetails(name, email, address, paymentDetails)
            mirrorSettingsToCloud()
            emitMessage("Invoice business details saved.")
        }
    }

    // ─── PIN & Biometric Security ──────────────────────────────────
    suspend fun unlockWithPin(pin: String): Boolean {
        val s = uiState.value.settings
        val ok = withContext(Dispatchers.Default) {
            PinSecurity.verifyPin(pin, s.pinHash, s.pinSalt)
        }
        if (ok) {
            _isUnlocked.value = true
            // Silently migrate legacy 120k-iteration PIN hashes to fast v2 format so future unlocks are instant.
            if (PinSecurity.needsUpgrade(s.pinHash)) {
                viewModelScope.launch(Dispatchers.Default) {
                    val fastHash = PinSecurity.hashPin(pin, s.pinSalt)
                    preferences.updatePinHash(fastHash)
                }
            }
        }
        return ok
    }

    fun unlockWithBiometric() {
        _isUnlocked.value = true
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.updateBiometricEnabled(enabled)
            emitMessage(if (enabled) "Biometric unlock enabled." else "Biometric unlock disabled.")
        }
    }

    suspend fun scanReceipt(bitmap: Bitmap): Result<ReceiptScanResult> {
        return try {
            Result.success(geminiAi.scanReceipt(bitmap, currency()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setupPin(pin: String) {
        if (!pin.matches(Regex("^\\d{4}$"))) {
            emitMessage("PIN must be exactly 4 digits.")
            return
        }
        viewModelScope.launch {
            val (hash, salt) = withContext(Dispatchers.Default) {
                val generatedSalt = PinSecurity.generateSaltHex()
                val hashedPin = PinSecurity.hashPin(pin, generatedSalt)
                hashedPin to generatedSalt
            }
            preferences.savePin(hash, salt)
            _isUnlocked.value = true
            emitMessage("PIN updated.")
        }
    }

    fun disablePin() {
        viewModelScope.launch {
            preferences.disablePin()
            _isUnlocked.value = true
            emitMessage("PIN protection disabled.")
        }
    }

    suspend fun sendPinRecoveryEmail(enteredEmail: String): Result<String> {
        val accountEmail = AuthValidator.normalizeEmail(userEmail.orEmpty())
        if (isGuest || accountEmail.isBlank()) {
            return Result.failure(
                IllegalStateException("Guest workspaces have no linked email address.")
            )
        }
        val normalized = AuthValidator.normalizeEmail(enteredEmail)
        val validationErr = AuthValidator.validatePasswordReset(normalized)
        if (validationErr != null) {
            return Result.failure(IllegalArgumentException(validationErr))
        }
        if (!normalized.equals(accountEmail, ignoreCase = true)) {
            return Result.failure(
                IllegalArgumentException("That email does not match the signed-in account.")
            )
        }
        if (isEmailPasswordUser) {
            val err = AuthService.sendPasswordReset(normalized)
            if (err != null) {
                return Result.failure(IllegalStateException(err.message))
            }
            return Result.success("Recovery email sent to $normalized.")
        }
        return Result.success("Account email verified for $normalized.")
    }

    suspend fun verifyPinRecoveryPassword(password: String): AuthErrorInfo? =
        AuthService.reauthenticateEmailPassword(password)

    suspend fun sendCurrentUserPasswordResetEmail(): AuthErrorInfo? {
        val email = userEmail?.takeIf { it.isNotBlank() }
            ?: return AuthErrorInfo(
                title = "No email found",
                message = "No email address is linked to this account.",
                diagnosticDetails = "userEmail was blank",
            )
        val err = AuthService.sendPasswordReset(email)
        if (err == null) {
            emitMessage("Password reset email sent to $email.")
        }
        return err
    }

    fun completePinResetAfterVerification() {
        viewModelScope.launch {
            preferences.disablePin()
            _isUnlocked.value = false
            emitMessage("Identity verified. Create a new 4-digit PIN.")
        }
    }

    // ─── Expenses ──────────────────────────────────────────────────
    fun addExpense(
        amountInput: String,
        category: String,
        date: String,
        note: String,
        tagsRaw: String,
        recurringFrequency: String = "",
        incomeStreamId: String? = null,
        projectId: String? = null,
        wallet: String = "Cash",
        splitParticipants: String = "",
        splitOwedMinor: Long = 0L,
    ) {
        val curr = currency()
        val amountMinor = MoneyUtils.toMinorUnits(amountInput, curr)
        if (amountMinor == null || amountMinor <= 0L) {
            emitMessage("Enter a valid positive amount.")
            return
        }
        val safeDate = if (MoneyUtils.isValidIsoDate(date)) date else MoneyUtils.todayIso()
        val tags = tagsRaw.split(Regex("[,;|]"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(20)

        viewModelScope.launch {
            val demo = isDemo()
            var recurringId: String? = null
            if (recurringFrequency.isNotBlank()) {
                val rule = RecurringRule(
                    id = FinanceEngine.newId(),
                    name = note.ifBlank { category },
                    amountMinor = amountMinor,
                    currency = curr,
                    category = ExpenseCategory.fromLabel(category).label,
                    frequency = recurringFrequency,
                    dayOfMonth = runCatching { LocalDate.parse(safeDate).dayOfMonth }.getOrDefault(1),
                    lastLoggedMonthKey = MoneyUtils.expenseMonthKey(safeDate),
                )
                repository.saveRecurring(rule, demo)
                mirrorToCloud(demo) { cloudSync.pushRecurring(rule) }
                recurringId = rule.id
            }

            val expense = Expense(
                id = FinanceEngine.newId(),
                amountMinor = amountMinor,
                currency = curr,
                category = ExpenseCategory.fromLabel(category).label,
                date = safeDate,
                note = note.trim(),
                tags = tags,
                recurringId = recurringId,
                incomeStreamId = incomeStreamId?.takeIf { it.isNotBlank() },
                projectId = projectId?.takeIf { it.isNotBlank() },
                wallet = wallet.ifBlank { "Cash" },
                splitParticipants = splitParticipants.trim().take(200),
                splitOwedMinor = splitOwedMinor.coerceAtLeast(0L),
                splitSettled = false,
                demo = demo,
            )
            repository.saveExpense(expense, demo)
            mirrorToCloud(demo) { cloudSync.pushExpense(expense) }

            val prevExpenses = uiState.value.workspace.expenses
            val unusual = FinanceEngine.getUnusualTransaction(prevExpenses, expense)
            if (unusual != null) {
                val msg = "Unusually large ${expense.category} expense: ${MoneyUtils.formatMinor(expense.amountMinor, curr)} is >3× your recent typical amount (${MoneyUtils.formatMinor(unusual.typicalAmountMinor, curr)})."
                val notif = AppNotification(id = FinanceEngine.newId(), type = "suspicious", message = msg)
                repository.saveNotification(notif, demo)
                mirrorToCloud(demo, PendingSyncOp(RecordCollections.NOTIFICATIONS, notif.id, PendingSyncOp.ACTION_UPSERT)) {
                    cloudSync.pushNotification(notif)
                }
                if (uiState.value.settings.notificationsEnabled && uiState.value.settings.notifyUnusualSpending) {
                    NotificationHelper.postNotification(
                        context = appContext,
                        channelId = NotificationHelper.CHANNEL_SPENDING,
                        notificationId = ("unusual_${expense.id}").hashCode(),
                        title = "Unusual ${expense.category} Expense",
                        message = msg,
                        targetAction = NotificationHelper.ACTION_HISTORY,
                    )
                }
            }

            evaluateBudgetAlertsAfterExpense(expense, prevExpenses, demo)
            feedbackEngine.play(FeedbackEffect.SUCCESS)
            trackEvent("expense_added", screen = "quick_add", detail = expense.category)
            emitMessage("Added ${MoneyUtils.formatMinor(amountMinor, curr)} to ${expense.category}.")
        }
    }

    private suspend fun evaluateBudgetAlertsAfterExpense(
        added: Expense,
        previousExpenses: List<Expense>,
        demo: Boolean,
    ) {
        val settings = uiState.value.settings
        if (!settings.notifyBudgetLimits) return
        val curr = settings.currency
        val threshold = settings.budgetAlertThresholdPct
        val monthKey = MoneyUtils.expenseMonthKey(added.date)
        val prevMonthExps = previousExpenses.filter { !it.excludedFromSpending && MoneyUtils.expenseMonthKey(it.date) == monthKey }

        // 1. Category budget limit check
        val catLimit = settings.categoryBudgets[added.category]
        if (catLimit != null && catLimit > 0L) {
            val prevCat = prevMonthExps.filter { it.category == added.category }.sumOf { it.amountMinor }
            val newCat = prevCat + added.amountMinor
            val prevPct = ((prevCat.toDouble() / catLimit.toDouble()) * 100.0).toInt()
            val newPct = ((newCat.toDouble() / catLimit.toDouble()) * 100.0).toInt()

            when {
                newPct >= 100 && prevPct < 100 -> {
                    val over = newCat - catLimit
                    val msg = "${added.category} budget exceeded! ${MoneyUtils.formatMinor(newCat, curr)} spent of ${MoneyUtils.formatMinor(catLimit, curr)} (${MoneyUtils.formatMinor(over, curr)} over)."
                    repository.saveNotification(AppNotification(FinanceEngine.newId(), "budget", msg), demo)
                    if (settings.notificationsEnabled) {
                        NotificationHelper.postNotification(
                            appContext, NotificationHelper.CHANNEL_BUDGET,
                            ("cat_over_${added.category}_$monthKey").hashCode(),
                            "${added.category} Limit Exceeded", msg, highPriority = true,
                            targetAction = NotificationHelper.ACTION_BUDGET_ALERTS,
                        )
                    }
                }
                newPct >= threshold && prevPct < threshold -> {
                    val msg = "${added.category} spending reached $newPct% of your ${MoneyUtils.formatMinor(catLimit, curr)} limit."
                    repository.saveNotification(AppNotification(FinanceEngine.newId(), "budget", msg), demo)
                    if (settings.notificationsEnabled) {
                        NotificationHelper.postNotification(
                            appContext, NotificationHelper.CHANNEL_BUDGET,
                            ("cat_warn_${added.category}_$monthKey").hashCode(),
                            "${added.category} Budget Warning", msg, highPriority = true,
                            targetAction = NotificationHelper.ACTION_BUDGET_ALERTS,
                        )
                    }
                }
            }
        }

        // 2. Overall monthly budget check
        val monthlyLimit = settings.monthlyBudgetMinor
        if (monthlyLimit != null && monthlyLimit > 0L) {
            val prevTotal = prevMonthExps.sumOf { it.amountMinor }
            val newTotal = prevTotal + added.amountMinor
            val prevPct = ((prevTotal.toDouble() / monthlyLimit.toDouble()) * 100.0).toInt()
            val newPct = ((newTotal.toDouble() / monthlyLimit.toDouble()) * 100.0).toInt()
            when {
                newPct >= 100 && prevPct < 100 -> {
                    val msg = "Monthly budget exceeded! ${MoneyUtils.formatMinor(newTotal, curr)} spent of ${MoneyUtils.formatMinor(monthlyLimit, curr)}."
                    repository.saveNotification(AppNotification(FinanceEngine.newId(), "budget", msg), demo)
                    if (settings.notificationsEnabled) {
                        NotificationHelper.postNotification(
                            appContext, NotificationHelper.CHANNEL_BUDGET,
                            ("month_over_$monthKey").hashCode(),
                            "Monthly Budget Exceeded", msg, highPriority = true,
                            targetAction = NotificationHelper.ACTION_BUDGET_ALERTS,
                        )
                    }
                }
                newPct >= threshold && prevPct < threshold -> {
                    val msg = "You've used $newPct% of your ${MoneyUtils.formatMinor(monthlyLimit, curr)} monthly budget."
                    repository.saveNotification(AppNotification(FinanceEngine.newId(), "budget", msg), demo)
                    if (settings.notificationsEnabled) {
                        NotificationHelper.postNotification(
                            appContext, NotificationHelper.CHANNEL_BUDGET,
                            ("month_warn_$monthKey").hashCode(),
                            "Approaching Monthly Budget", msg, highPriority = true,
                            targetAction = NotificationHelper.ACTION_BUDGET_ALERTS,
                        )
                    }
                }
            }
        }
    }

    private fun checkPeriodicDueAlerts(workspace: WorkspaceData, settings: UserSettings) {
        val today = LocalDate.now()
        val key = "${today}|${settings.demoMode}"
        if (lastAlertedPeriodKey == key) return
        lastAlertedPeriodKey = key

        val monthKey = MoneyUtils.currentMonthKey()
        if (settings.notifyRecurringDue && settings.notificationsEnabled) {
            val dueRules = workspace.recurring.filter { rule ->
                rule.lastLoggedMonthKey != monthKey && rule.dayOfMonth <= today.dayOfMonth + 2
            }
            if (dueRules.isNotEmpty()) {
                val names = dueRules.take(2).joinToString(", ") { it.name }
                val extra = if (dueRules.size > 2) " +${dueRules.size - 2} more" else ""
                NotificationHelper.postNotification(
                    appContext,
                    NotificationHelper.CHANNEL_RECURRING,
                    ("rec_due_$monthKey").hashCode(),
                    "Recurring Bills Due Soon",
                    "$names$extra scheduled around now. Tap to review and log.",
                    targetAction = NotificationHelper.ACTION_RECURRING,
                )
            }
            val overdueInvoices = workspace.invoices.filter { inv ->
                inv.status != "cancelled" && inv.dueDate < today.toString() &&
                    FinanceEngine.getInvoiceBalances(inv).outstandingMinor > 0L
            }
            if (overdueInvoices.isNotEmpty()) {
                NotificationHelper.postNotification(
                    appContext,
                    NotificationHelper.CHANNEL_RECURRING,
                    ("inv_overdue_${today.toString()}").hashCode(),
                    "${overdueInvoices.size} Overdue Invoice${if (overdueInvoices.size > 1) "s" else ""}",
                    "You have unpaid freelancer invoices past their due date.",
                    targetAction = NotificationHelper.ACTION_FREELANCER,
                )
            }
        }
    }

    fun updateExpense(updated: Expense) {
        viewModelScope.launch {
            val demo = isDemo()
            repository.saveExpense(updated, demo)
            mirrorToCloud(demo) { cloudSync.pushExpense(updated) }
            feedbackEngine.play(FeedbackEffect.SUCCESS)
            emitMessage("Transaction updated.")
        }
    }

    fun settleSplit(expense: Expense) {
        viewModelScope.launch {
            val demo = isDemo()
            val updated = expense.copy(splitSettled = true)
            repository.saveExpense(updated, demo)
            mirrorToCloud(demo) { cloudSync.pushExpense(updated) }
            feedbackEngine.play(FeedbackEffect.SUCCESS)
            emitMessage("Split marked as paid back.")
        }
    }

    fun deleteExpense(id: String) {
        viewModelScope.launch {
            val demo = isDemo()
            val removed = uiState.value.workspace.expenses.firstOrNull { it.id == id }
            repository.deleteExpense(id, demo)
            mirrorToCloud(demo) { cloudSync.deleteExpense(id) }
            feedbackEngine.play(FeedbackEffect.DELETE)
            if (removed != null) {
                _undoDeleteEvents.tryEmit(removed)
            } else {
                emitMessage("Transaction deleted.")
            }
        }
    }

    fun restoreExpense(expense: Expense) {
        viewModelScope.launch {
            val demo = isDemo()
            repository.saveExpense(expense, demo)
            mirrorToCloud(demo) { cloudSync.pushExpense(expense) }
            feedbackEngine.play(FeedbackEffect.SUCCESS)
            emitMessage("Transaction restored.")
        }
    }

    // ─── Payouts ───────────────────────────────────────────────────
    fun savePayout(year: Int, zeroBasedMonth: Int, amountInput: String, note: String) {
        val curr = currency()
        val amountMinor = MoneyUtils.toMinorUnits(amountInput, curr)
        if (amountMinor == null || amountMinor <= 0L) {
            emitMessage("Enter a valid payout amount.")
            return
        }
        viewModelScope.launch {
            val demo = isDemo()
            val cleanNote = note.trim()
            val payout = Payout(
                id = FinanceEngine.newId(),
                year = year,
                month = zeroBasedMonth.coerceIn(0, 11),
                amountMinor = amountMinor,
                currency = curr,
                note = cleanNote,
                demo = demo,
            )
            repository.savePayout(payout, demo)
            mirrorToCloud(demo) { cloudSync.pushPayout(payout) }
            if (cleanNote.isNotBlank()) {
                val existingStream = uiState.value.workspace.incomeStreams.firstOrNull {
                    it.name.equals(cleanNote, ignoreCase = true)
                }
                if (existingStream == null) {
                    val stream = IncomeStream(
                        id = FinanceEngine.newId(),
                        name = cleanNote.take(80),
                        type = "Contract",
                    )
                    repository.saveIncomeStream(stream, demo)
                    mirrorToCloud(demo) { cloudSync.pushStream(stream) }
                }
            }
            emitMessage("Added to ${MoneyUtils.monthShortName(zeroBasedMonth)} $year payout total.")
        }
    }

    fun deletePayout(id: String) {
        viewModelScope.launch {
            val demo = isDemo()
            repository.deletePayout(id, demo)
            mirrorToCloud(demo) { cloudSync.deletePayout(id) }
            emitMessage("Payout removed.")
        }
    }

    fun deleteIncomeRecord(id: String) {
        viewModelScope.launch {
            val demo = isDemo()
            repository.deleteIncomeRecord(id, demo)
            mirrorToCloud(demo) { cloudSync.deleteIncomeRecord(id) }
            emitMessage("Income stream entry removed.")
        }
    }

    // ─── Goals ─────────────────────────────────────────────────────
    fun addGoal(name: String, targetInput: String, savedInput: String, deadline: String, incomeStreamId: String?) {
        val curr = currency()
        val targetMinor = MoneyUtils.toMinorUnits(targetInput, curr)
        if (name.isBlank() || targetMinor == null || targetMinor <= 0L) {
            emitMessage("Enter a goal name and positive target.")
            return
        }
        val savedMinor = MoneyUtils.toMinorUnits(savedInput, curr)?.coerceAtLeast(0L) ?: 0L
        viewModelScope.launch {
            val demo = isDemo()
            val goal = SavingsGoal(
                id = FinanceEngine.newId(),
                name = name.trim(),
                targetMinor = targetMinor,
                savedMinor = savedMinor,
                deadline = deadline.trim(),
                incomeStreamId = incomeStreamId?.takeIf { it.isNotBlank() },
            )
            repository.saveGoal(goal, demo)
            mirrorToCloud(demo) { cloudSync.pushGoal(goal) }
            emitMessage("Savings goal “${name.trim()}” created.")
        }
    }

    fun contributeToGoal(goalId: String, amountInput: String) {
        val curr = currency()
        val addMinor = MoneyUtils.toMinorUnits(amountInput, curr)
        if (addMinor == null || addMinor <= 0L) {
            emitMessage("Enter a valid contribution amount.")
            return
        }
        val goal = uiState.value.workspace.goals.firstOrNull { it.id == goalId } ?: return
        viewModelScope.launch {
            val demo = isDemo()
            val updated = goal.copy(savedMinor = goal.savedMinor + addMinor)
            repository.saveGoal(updated, demo)
            mirrorToCloud(demo) { cloudSync.pushGoal(updated) }
            var hitMilestone = false
            if (updated.savedMinor >= updated.targetMinor && goal.savedMinor < goal.targetMinor) {
                hitMilestone = true
                val msg = "Goal reached! You hit your target for “${goal.name}”."
                repository.saveNotification(AppNotification(FinanceEngine.newId(), "goal", msg), demo)
                if (uiState.value.settings.notificationsEnabled && uiState.value.settings.notifyGoalsAndPayouts) {
                    NotificationHelper.postNotification(
                        appContext, NotificationHelper.CHANNEL_GOALS,
                        ("goal_100_${goal.id}").hashCode(),
                        "Savings Goal Reached!", msg
                    )
                }
            } else if (updated.targetMinor > 0L && updated.savedMinor >= updated.targetMinor / 2 && goal.savedMinor < goal.targetMinor / 2) {
                hitMilestone = true
                val msg = "Halfway there! You reached 50% of “${goal.name}”."
                repository.saveNotification(AppNotification(FinanceEngine.newId(), "goal", msg), demo)
                if (uiState.value.settings.notificationsEnabled && uiState.value.settings.notifyGoalsAndPayouts) {
                    NotificationHelper.postNotification(
                        appContext, NotificationHelper.CHANNEL_GOALS,
                        ("goal_50_${goal.id}").hashCode(),
                        "Goal Milestone: 50%", msg
                    )
                }
            }
            feedbackEngine.play(if (hitMilestone) FeedbackEffect.MILESTONE else FeedbackEffect.SUCCESS)
            emitMessage("Added ${MoneyUtils.formatMinor(addMinor, curr)} to ${goal.name}.")
        }
    }

    fun deleteGoal(id: String) {
        viewModelScope.launch {
            val demo = isDemo()
            repository.deleteGoal(id, demo)
            mirrorToCloud(demo) { cloudSync.deleteGoal(id) }
            feedbackEngine.play(FeedbackEffect.DELETE)
            emitMessage("Goal deleted.")
        }
    }

    // Debt Payoff Planner
    fun setDebtStrategy(strategy: DebtStrategy) {
        viewModelScope.launch {
            preferences.updateDebtStrategy(strategy.id)
            feedbackEngine.play(FeedbackEffect.TAP)
        }
    }

    fun setDebtExtraPayment(amountInput: String) {
        val curr = currency()
        val extraMinor = if (amountInput.isBlank()) {
            0L
        } else {
            MoneyUtils.toMinorUnits(amountInput, curr)?.coerceAtLeast(0L) ?: 0L
        }
        viewModelScope.launch {
            preferences.updateDebtExtraPayment(extraMinor)
            emitMessage(
                if (extraMinor == 0L) "Showing minimum payments only."
                else "Extra payment set to ${MoneyUtils.formatMinor(extraMinor, curr)}/month."
            )
        }
    }

    fun saveDebt(
        id: String?,
        name: String,
        category: String,
        originalBalanceInput: String,
        currentBalanceInput: String,
        aprInput: String,
        minPaymentInput: String,
        dueDayInput: String,
        note: String,
    ) {
        val curr = currency()
        val currentMinor = MoneyUtils.toMinorUnits(currentBalanceInput, curr)
        val minMinor = MoneyUtils.toMinorUnits(minPaymentInput, curr)
        if (name.isBlank() || currentMinor == null || currentMinor < 0L || minMinor == null || minMinor <= 0L) {
            emitMessage("Enter a valid name, balance, and minimum payment.")
            return
        }
        val origMinor = (MoneyUtils.toMinorUnits(originalBalanceInput, curr) ?: currentMinor)
            .coerceAtLeast(maxOf(currentMinor, 1L))
        val apr = aprInput.trim().replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
        val dueDay = dueDayInput.trim().toIntOrNull()?.coerceIn(1, 31) ?: 1

        viewModelScope.launch {
            val demo = isDemo()
            val debt = DebtAccount(
                id = id ?: FinanceEngine.newId(),
                name = name.trim(),
                category = category.trim().ifBlank { "Other" },
                originalBalanceMinor = origMinor,
                balanceMinor = currentMinor,
                aprPercent = apr,
                minimumPaymentMinor = minMinor,
                dueDayOfMonth = dueDay,
                note = note.trim(),
            )
            repository.saveDebt(debt, demo)
            mirrorToCloud(demo) { cloudSync.pushDebt(debt) }
            feedbackEngine.play(FeedbackEffect.SUCCESS)
            emitMessage(if (id == null) "Debt \"${debt.name}\" added." else "Debt \"${debt.name}\" updated.")
        }
    }

    fun logDebtPayment(debtId: String, amountInput: String, recordExpense: Boolean) {
        val curr = currency()
        val payMinor = MoneyUtils.toMinorUnits(amountInput, curr)
        if (payMinor == null || payMinor <= 0L) {
            emitMessage("Enter a valid payment amount.")
            return
        }
        val debt = uiState.value.workspace.debts.firstOrNull { it.id == debtId } ?: return
        val actualPaid = minOf(payMinor, debt.balanceMinor).coerceAtLeast(1L)
        viewModelScope.launch {
            val demo = isDemo()
            val newBalance = (debt.balanceMinor - actualPaid).coerceAtLeast(0L)
            val updated = debt.copy(balanceMinor = newBalance)
            repository.saveDebt(updated, demo)
            mirrorToCloud(demo) { cloudSync.pushDebt(updated) }

            if (recordExpense) {
                val expense = Expense(
                    id = FinanceEngine.newId(),
                    amountMinor = actualPaid,
                    currency = curr,
                    category = "Other",
                    date = LocalDate.now().toString(),
                    note = "Debt payment: ${debt.name}",
                    tags = listOf("debt"),
                    wallet = "Bank",
                    demo = demo,
                )
                repository.saveExpense(expense, demo)
                mirrorToCloud(demo) { cloudSync.pushExpense(expense) }
            }

            if (newBalance == 0L && debt.balanceMinor > 0L) {
                feedbackEngine.play(FeedbackEffect.MILESTONE)
                val msg = "Paid off! \"${debt.name}\" balance is now zero."
                repository.saveNotification(AppNotification(FinanceEngine.newId(), "goal", msg), demo)
                if (uiState.value.settings.notificationsEnabled && uiState.value.settings.notifyGoalsAndPayouts) {
                    NotificationHelper.postNotification(
                        appContext,
                        NotificationHelper.CHANNEL_GOALS,
                        ("debt_done_${debt.id}").hashCode(),
                        "Debt Paid Off",
                        msg,
                        targetAction = NotificationHelper.ACTION_DEBTS,
                    )
                }
            } else {
                feedbackEngine.play(FeedbackEffect.SUCCESS)
            }
            emitMessage("Recorded ${MoneyUtils.formatMinor(actualPaid, curr)} toward ${debt.name}.")
        }
    }

    fun deleteDebt(id: String) {
        viewModelScope.launch {
            val demo = isDemo()
            repository.deleteDebt(id, demo)
            mirrorToCloud(demo) { cloudSync.deleteDebt(id) }
            feedbackEngine.play(FeedbackEffect.DELETE)
            emitMessage("Debt deleted.")
        }
    }

    // ─── Recurring ─────────────────────────────────────────────────
    fun addRecurring(name: String, amountInput: String, category: String, frequency: String, dayOfMonth: Int) {
        val curr = currency()
        val amountMinor = MoneyUtils.toMinorUnits(amountInput, curr)
        if (name.isBlank() || amountMinor == null || amountMinor <= 0L) {
            emitMessage("Enter a name and positive amount.")
            return
        }
        viewModelScope.launch {
            val demo = isDemo()
            val rule = RecurringRule(
                id = FinanceEngine.newId(),
                name = name.trim(),
                amountMinor = amountMinor,
                currency = curr,
                category = ExpenseCategory.fromLabel(category).label,
                frequency = frequency,
                dayOfMonth = dayOfMonth.coerceIn(1, 31),
            )
            repository.saveRecurring(rule, demo)
            mirrorToCloud(demo) { cloudSync.pushRecurring(rule) }
            emitMessage("Recurring rule saved.")
        }
    }

    fun logRecurringNow(rule: RecurringRule, forceRepeat: Boolean = false) {
        val currentKey = MoneyUtils.currentMonthKey()
        if (!forceRepeat && rule.lastLoggedMonthKey == currentKey) {
            emitMessage("${rule.name} was already logged for ${MoneyUtils.monthLabel(currentKey)}.")
            return
        }
        if (!recurringLogInFlight.add(rule.id)) return
        viewModelScope.launch {
            try {
                val today = MoneyUtils.todayIso()
                val demo = isDemo()
                val expense = Expense(
                    id = FinanceEngine.newId(),
                    amountMinor = rule.amountMinor,
                    currency = rule.currency,
                    category = rule.category,
                    date = today,
                    note = rule.name,
                    tags = listOf("recurring"),
                    recurringId = rule.id,
                    demo = demo,
                )
                val updatedRule = rule.copy(lastLoggedMonthKey = currentKey)
                repository.saveExpense(expense, demo)
                repository.saveRecurring(updatedRule, demo)
                mirrorToCloud(demo) { cloudSync.pushExpense(expense) }
                mirrorToCloud(demo) { cloudSync.pushRecurring(updatedRule) }
                emitMessage("Logged ${rule.name}.")
            } finally {
                recurringLogInFlight.remove(rule.id)
            }
        }
    }

    fun deleteRecurring(id: String) {
        viewModelScope.launch {
            val demo = isDemo()
            repository.deleteRecurring(id, demo)
            mirrorToCloud(demo) { cloudSync.deleteRecurring(id) }
            emitMessage("Recurring rule deleted.")
        }
    }

    // ─── Intelligence Assistant (Gemini via Firebase AI Logic) ─────
    fun updateAiPreferences(
        tone: String,
        personalNote: String,
        shareIncome: Boolean,
        shareDebts: Boolean,
        shareInvoices: Boolean,
    ) {
        viewModelScope.launch {
            preferences.updateAiPreferences(
                tone = tone,
                personalNote = personalNote,
                shareIncome = shareIncome,
                shareDebts = shareDebts,
                shareInvoices = shareInvoices,
            )
            emitMessage("Ask AI preferences saved.")
        }
    }

    fun sendAssistantMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _aiLoading.value) return
        viewModelScope.launch {
            val demo = isDemo()
            val userMsg = AssistantMessage(id = FinanceEngine.newId(), isUser = true, text = trimmed)
            repository.saveAssistantMessage(userMsg, demo)
            mirrorToCloud(demo, PendingSyncOp(RecordCollections.ASSISTANT_MESSAGES, userMsg.id, PendingSyncOp.ACTION_UPSERT)) {
                cloudSync.pushAssistantMessage(userMsg)
            }
            _aiError.value = null
            _lastFailedPrompt.value = null
            _aiLoading.value = true
            trackEvent("ai_chat_sent", screen = "intelligence")
            var tokenRefreshOutcome: String? = null
            try {
                val snapshot = uiState.value
                val result = try {
                    geminiAi.chat(
                        userMessage = trimmed,
                        history = snapshot.workspace.assistantMessages,
                        workspace = snapshot.workspace,
                        settings = snapshot.settings,
                        activeMonthKey = snapshot.activeMonthKey,
                        userDisplayName = snapshot.userDisplayName,
                        userEmail = snapshot.userEmail,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val msg = e.message.orEmpty()
                    val causeMsg = e.cause?.message.orEmpty()
                    val isAppCheck = msg.contains("app check", ignoreCase = true) ||
                        causeMsg.contains("app check", ignoreCase = true)
                    if (isAppCheck) {
                        val refresh = forceRefreshAppCheckToken()
                        if (refresh.isSuccess) {
                            tokenRefreshOutcome = "A fresh token was issued, so the Firebase backend rejected it."
                            geminiAi.chat(
                                userMessage = trimmed,
                                history = snapshot.workspace.assistantMessages,
                                workspace = snapshot.workspace,
                                settings = snapshot.settings,
                                activeMonthKey = snapshot.activeMonthKey,
                                userDisplayName = snapshot.userDisplayName,
                                userEmail = snapshot.userEmail,
                            )
                        } else {
                            val refreshErr = refresh.exceptionOrNull()
                            tokenRefreshOutcome = "Token refresh failed: ${refreshErr?.javaClass?.simpleName}: ${refreshErr?.message.orEmpty().ifBlank { "unknown" }}"
                            throw e
                        }
                    } else {
                        throw e
                    }
                }
                val reply = AssistantMessage(
                    id = FinanceEngine.newId(),
                    isUser = false,
                    text = result.replyText,
                    timestamp = System.currentTimeMillis() + 1,
                    pendingAction = result.pendingAction,
                    followUpSuggestions = result.followUps,
                )
                repository.saveAssistantMessage(reply, demo)
                mirrorToCloud(demo, PendingSyncOp(RecordCollections.ASSISTANT_MESSAGES, reply.id, PendingSyncOp.ACTION_UPSERT)) {
                    cloudSync.pushAssistantMessage(reply)
                }
            } catch (e: TimeoutCancellationException) {
                _aiError.value = "Ask AI took too long to respond. Please tap retry."
                _lastFailedPrompt.value = trimmed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(
                    "CasheroViewModel",
                    "Ask AI failed (appCheckMode=$activeAppCheckModeLabel) [${e::class.java.simpleName}]: ${e.message} cause=${e.cause?.message}",
                    e,
                )
                val rawMsg = e.message.orEmpty().trim()
                val causeMsg = e.cause?.message.orEmpty().trim()
                val detail = when {
                    rawMsg.isNotBlank() && causeMsg.isNotBlank() && !rawMsg.contains(causeMsg, ignoreCase = true) ->
                        "$rawMsg ($causeMsg)"
                    rawMsg.isNotBlank() -> rawMsg
                    causeMsg.isNotBlank() -> causeMsg
                    else -> ""
                }
                _aiError.value = when {
                    detail.contains("app check", ignoreCase = true) ||
                        org.cashero.ai.data.isAppCheckThrottleMessage(detail) -> {
                        val extra = tokenRefreshOutcome
                            ?: org.cashero.ai.data.lastAppCheckTokenError?.let { "Token refresh failed: $it" }
                        org.cashero.ai.data.formatAppCheckFailureMessage(
                            mode = activeAppCheckModeLabel,
                            detail = detail,
                            refreshOutcome = extra,
                        )
                    }
                    rawMsg.contains("something unexpected", ignoreCase = true) && causeMsg.isNotBlank() ->
                        "Ask AI hit a snag: $causeMsg. Please tap Retry."
                    rawMsg.contains("something unexpected", ignoreCase = true) ->
                        "Ask AI could not process that response right now. Please tap Retry."
                    detail.isNotBlank() -> detail
                    else -> "Unable to reach Ask AI right now. Please try again."
                }
                _lastFailedPrompt.value = trimmed
            } finally {
                _aiLoading.value = false
            }
        }
    }

    fun retryLastAiMessage() {
        val prompt = _lastFailedPrompt.value ?: return
        _aiError.value = null
        _lastFailedPrompt.value = null
        sendAssistantMessage(prompt)
    }

    fun dismissAiError() {
        _aiError.value = null
        _lastFailedPrompt.value = null
    }

    fun applyAssistantAction(message: AssistantMessage) {
        val action = message.pendingAction ?: return
        viewModelScope.launch {
            val demo = isDemo()
            val curr = currency()
            when (action.type) {
                "expense" -> {
                    val expense = Expense(
                        id = FinanceEngine.newId(),
                        amountMinor = action.amountMinor,
                        currency = curr,
                        category = action.category,
                        date = action.date.ifBlank { MoneyUtils.todayIso() },
                        note = action.description,
                        demo = demo,
                    )
                    repository.saveExpense(expense, demo)
                    mirrorToCloud(demo) { cloudSync.pushExpense(expense) }
                    emitMessage("Expense added from Ask AI.")
                }
                "income" -> {
                    val rec = IncomeRecord(
                        id = FinanceEngine.newId(),
                        description = action.description,
                        amountMinor = action.amountMinor,
                        currency = curr,
                        date = action.date.ifBlank { MoneyUtils.todayIso() },
                        exchangeRate = 1.0,
                        baseAmountMinor = action.amountMinor,
                        baseCurrency = curr,
                    )
                    repository.saveIncomeRecord(rec, demo)
                    mirrorToCloud(demo) { cloudSync.pushIncomeRecord(rec) }
                    emitMessage("Income recorded.")
                }
                "budget" -> {
                    preferences.updateMonthlyBudget(action.amountMinor)
                    mirrorSettingsToCloud()
                    emitMessage("Monthly budget updated.")
                }
                "category-budget" -> {
                    preferences.updateCategoryBudget(action.category, action.amountMinor)
                    mirrorSettingsToCloud()
                    emitMessage("${action.category} limit updated.")
                }
                "goal" -> {
                    val goal = SavingsGoal(
                        id = FinanceEngine.newId(),
                        name = action.goalName.ifBlank { "Savings Goal" },
                        targetMinor = action.amountMinor,
                    )
                    repository.saveGoal(goal, demo)
                    mirrorToCloud(demo) { cloudSync.pushGoal(goal) }
                    emitMessage("Savings goal created.")
                }
                "goal-contribution" -> {
                    val goal = uiState.value.workspace.goals.firstOrNull {
                        it.name.equals(action.goalName, ignoreCase = true) ||
                            it.name.contains(action.goalName, ignoreCase = true)
                    }
                    if (goal != null) {
                        val updated = goal.copy(savedMinor = goal.savedMinor + action.amountMinor)
                        repository.saveGoal(updated, demo)
                        mirrorToCloud(demo) { cloudSync.pushGoal(updated) }
                        emitMessage("Added to ${goal.name}.")
                    } else {
                        emitMessage("No matching goal found for “${action.goalName}”.")
                    }
                }
            }
            val applied = message.copy(actionApplied = true)
            repository.saveAssistantMessage(applied, demo)
            mirrorToCloud(demo, PendingSyncOp(RecordCollections.ASSISTANT_MESSAGES, applied.id, PendingSyncOp.ACTION_UPSERT)) {
                cloudSync.pushAssistantMessage(applied)
            }
        }
    }

    fun dismissAssistantAction(message: AssistantMessage) {
        viewModelScope.launch {
            val demo = isDemo()
            val dismissed = message.copy(actionDismissed = true)
            repository.saveAssistantMessage(dismissed, demo)
            mirrorToCloud(demo, PendingSyncOp(RecordCollections.ASSISTANT_MESSAGES, dismissed.id, PendingSyncOp.ACTION_UPSERT)) {
                cloudSync.pushAssistantMessage(dismissed)
            }
        }
    }

    fun clearAssistantChat() {
        viewModelScope.launch {
            val demo = isDemo()
            repository.clearAssistantMessages(demo)
            mirrorToCloud(demo, PendingSyncOp(RecordCollections.ASSISTANT_MESSAGES, "__clear__", PendingSyncOp.ACTION_CLEAR)) {
                cloudSync.clearAssistantMessages()
            }
            _lastAnalysis.value = null
            _lastCheckin.value = null
            _lastAnalysisSummary.value = null
            _lastCheckinSummary.value = null
            emitMessage("Saved AI chat history cleared.")
        }
    }

    fun runLocalAnalysis() {
        val state = uiState.value
        val summary = IntelligenceEngine.buildStructuredAnalysis(state.workspace, state.settings, state.activeMonthKey)
        _lastAnalysisSummary.value = summary
        _lastAnalysis.value = summary.asPlainText()
        trackEvent("ai_analysis_run", screen = "intelligence")
    }

    fun runWeeklyCheckin() {
        val state = uiState.value
        val summary = IntelligenceEngine.buildStructuredCheckin(state.workspace, state.settings, state.activeMonthKey)
        _lastCheckinSummary.value = summary
        _lastCheckin.value = summary.asPlainText()
        trackEvent("ai_checkin_run", screen = "intelligence")
    }

    // ─── Freelancer Workspace ──────────────────────────────────────
    fun addClient(name: String, email: String, defaultCurrency: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val demo = isDemo()
            val client = Client(FinanceEngine.newId(), name.trim(), email.trim(), defaultCurrency)
            repository.saveClient(client, demo)
            mirrorToCloud(demo) { cloudSync.pushClient(client) }
            emitMessage("Client added.")
        }
    }

    fun deleteClient(id: String) {
        viewModelScope.launch {
            val demo = isDemo()
            repository.deleteClient(id, demo)
            mirrorToCloud(demo) { cloudSync.deleteClient(id) }
        }
    }

    fun addIncomeStream(name: String, type: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val demo = isDemo()
            val stream = IncomeStream(FinanceEngine.newId(), name.trim(), type)
            repository.saveIncomeStream(stream, demo)
            mirrorToCloud(demo) { cloudSync.pushStream(stream) }
            emitMessage("Income stream added.")
        }
    }

    fun deleteIncomeStream(id: String) {
        viewModelScope.launch {
            val demo = isDemo()
            repository.deleteIncomeStream(id, demo)
            mirrorToCloud(demo) { cloudSync.deleteStream(id) }
        }
    }

    fun addProject(name: String, clientId: String?) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val demo = isDemo()
            val project = Project(FinanceEngine.newId(), name.trim(), clientId?.takeIf { it.isNotBlank() })
            repository.saveProject(project, demo)
            mirrorToCloud(demo) { cloudSync.pushProject(project) }
            emitMessage("Project added.")
        }
    }

    fun toggleArchiveProject(project: Project) {
        viewModelScope.launch {
            val demo = isDemo()
            val updated = project.copy(archived = !project.archived)
            repository.saveProject(updated, demo)
            mirrorToCloud(demo) { cloudSync.pushProject(updated) }
        }
    }

    fun createInvoice(
        clientId: String,
        projectId: String?,
        incomeStreamId: String?,
        issuedDate: String,
        dueDate: String,
        invoiceCurrency: String,
        exchangeRateInput: String,
        status: String,
        lineDescription: String,
        lineAmountInput: String,
        discountInput: String,
        taxRateInput: String,
    ) {
        val amountMinor = MoneyUtils.toMinorUnits(lineAmountInput, invoiceCurrency)
        if (clientId.isBlank() || lineDescription.isBlank() || amountMinor == null || amountMinor <= 0L) {
            emitMessage("Select a client and enter a valid line item and amount.")
            return
        }
        val rate = exchangeRateInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0
        val discountMinor = MoneyUtils.toMinorUnits(discountInput, invoiceCurrency)?.coerceAtLeast(0L) ?: 0L
        val taxRate = taxRateInput.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
        viewModelScope.launch {
            val demo = isDemo()
            val invoice = Invoice(
                id = FinanceEngine.newId(),
                clientId = clientId,
                projectId = projectId?.takeIf { it.isNotBlank() },
                incomeStreamId = incomeStreamId?.takeIf { it.isNotBlank() },
                issuedDate = if (MoneyUtils.isValidIsoDate(issuedDate)) issuedDate else MoneyUtils.todayIso(),
                dueDate = if (MoneyUtils.isValidIsoDate(dueDate)) dueDate else LocalDate.now().plusDays(14).toString(),
                currency = invoiceCurrency,
                baseExchangeRate = if (invoiceCurrency == currency()) 1.0 else rate,
                status = status,
                lineItems = listOf(InvoiceLineItem(lineDescription.trim(), amountMinor)),
                discountMinor = discountMinor,
                taxRate = taxRate,
            )
            repository.saveInvoice(invoice, demo)
            mirrorToCloud(demo) { cloudSync.pushInvoice(invoice) }
            emitMessage("Invoice created.")
        }
    }

    fun recordInvoicePayment(invoice: Invoice, amountInput: String, date: String) {
        val balance = FinanceEngine.getInvoiceBalances(invoice)
        val payMinor = MoneyUtils.toMinorUnits(amountInput, invoice.currency)
        if (payMinor == null || payMinor <= 0L || payMinor > balance.outstandingMinor) {
            emitMessage("Enter a payment between 0 and ${MoneyUtils.formatMinor(balance.outstandingMinor, invoice.currency)}.")
            return
        }
        val baseCurr = currency()
        val rate = if (invoice.currency == baseCurr) 1.0 else invoice.baseExchangeRate
        val baseMinor = MoneyUtils.convertMinor(payMinor, invoice.currency, baseCurr, rate)
        val record = IncomeRecord(
            id = FinanceEngine.newId(),
            description = "Invoice payment",
            amountMinor = payMinor,
            currency = invoice.currency,
            date = if (MoneyUtils.isValidIsoDate(date)) date else MoneyUtils.todayIso(),
            exchangeRate = rate,
            baseAmountMinor = baseMinor,
            baseCurrency = baseCurr,
            projectId = invoice.projectId,
            incomeStreamId = invoice.incomeStreamId,
            invoiceId = invoice.id,
            clientId = invoice.clientId,
        )
        viewModelScope.launch {
            val demo = isDemo()
            val updatedInvoice = invoice.copy(payments = invoice.payments + record)
            repository.saveInvoice(updatedInvoice, demo)
            repository.saveIncomeRecord(record, demo)
            mirrorToCloud(demo) { cloudSync.pushInvoice(updatedInvoice) }
            mirrorToCloud(demo) { cloudSync.pushIncomeRecord(record) }
            emitMessage("Payment recorded.")
        }
    }

    fun deleteInvoice(id: String) {
        viewModelScope.launch {
            val demo = isDemo()
            repository.deleteInvoice(id, demo)
            mirrorToCloud(demo) { cloudSync.deleteInvoice(id) }
        }
    }

    fun recordOtherIncome(
        description: String,
        amountInput: String,
        incomeCurrency: String,
        exchangeRateInput: String,
        date: String,
        projectId: String?,
        streamId: String?,
    ) {
        val minor = MoneyUtils.toMinorUnits(amountInput, incomeCurrency)
        if (description.isBlank() || minor == null || minor <= 0L) {
            emitMessage("Enter a description and positive amount.")
            return
        }
        val baseCurr = currency()
        val rate = if (incomeCurrency == baseCurr) 1.0 else (exchangeRateInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0)
        val baseMinor = MoneyUtils.convertMinor(minor, incomeCurrency, baseCurr, rate)
        viewModelScope.launch {
            val demo = isDemo()
            val rec = IncomeRecord(
                id = FinanceEngine.newId(),
                description = description.trim(),
                amountMinor = minor,
                currency = incomeCurrency,
                date = if (MoneyUtils.isValidIsoDate(date)) date else MoneyUtils.todayIso(),
                exchangeRate = rate,
                baseAmountMinor = baseMinor,
                baseCurrency = baseCurr,
                projectId = projectId?.takeIf { it.isNotBlank() },
                incomeStreamId = streamId?.takeIf { it.isNotBlank() },
            )
            repository.saveIncomeRecord(rec, demo)
            mirrorToCloud(demo) { cloudSync.pushIncomeRecord(rec) }
            emitMessage("Income recorded.")
        }
    }

    fun updateTaxSettings(rateInput: String, paidInput: String, includeExpected: Boolean) {
        val rate = rateInput.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
        val paidMinor = MoneyUtils.toMinorUnits(paidInput, currency())?.coerceAtLeast(0L) ?: 0L
        viewModelScope.launch {
            preferences.updateTaxSettings(rate, paidMinor, includeExpected)
            mirrorSettingsToCloud()
            emitMessage("Tax reserve settings saved.")
        }
    }

    fun updateEmergencyTarget(targetInput: String) {
        val minor = MoneyUtils.toMinorUnits(targetInput, currency())?.coerceAtLeast(0L) ?: 0L
        viewModelScope.launch {
            preferences.updateEmergencyTarget(minor)
            mirrorSettingsToCloud()
            emitMessage("Emergency fund target saved.")
        }
    }

    fun recordFundTransaction(type: String, amountInput: String) {
        val curr = currency()
        val minor = MoneyUtils.toMinorUnits(amountInput, curr)
        if (minor == null || minor <= 0L) {
            emitMessage("Enter a valid positive amount.")
            return
        }
        viewModelScope.launch {
            val demo = isDemo()
            val tx = FundTransaction(
                id = FinanceEngine.newId(),
                type = type,
                amountMinor = minor,
                date = MoneyUtils.todayIso(),
                note = if (type == "contribution") "Emergency fund contribution" else "Emergency fund withdrawal",
            )
            repository.saveFundTransaction(tx, demo)
            mirrorToCloud(demo) { cloudSync.pushFundTransaction(tx) }
            emitMessage(if (type == "contribution") "Contribution recorded." else "Withdrawal recorded.")
        }
    }

    // ─── Notifications ─────────────────────────────────────────────
    fun clearNotifications() {
        viewModelScope.launch {
            val demo = isDemo()
            repository.clearNotifications(demo)
            mirrorToCloud(demo, PendingSyncOp(RecordCollections.NOTIFICATIONS, "__clear__", PendingSyncOp.ACTION_CLEAR)) {
                cloudSync.clearNotifications()
            }
        }
    }

    // ─── Multi-Format Background Bank Statement Import & Review Queue ─────────
    fun importStatementUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (isDemo()) {
            emitMessage("Exit demo mode before importing a bank statement.")
            return
        }
        if (_activeImportJob.value?.isActive == true) {
            emitMessage("Another statement import is already running in the background.")
            _activeImportJob.value?.let { showStatementImportModal(it.jobId) }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val jobId = FinanceEngine.newId()
            try {
                val (stagedFiles, totalBytes) = importStore.copyUrisToPrivateStorage(jobId, uris)
                if (stagedFiles.isEmpty() || totalBytes <= 0L) {
                    importStore.cleanupStagedFilesOnly(jobId)
                    emitMessage("The selected file is empty or unreadable.")
                    return@launch
                }

                val firstUri = uris.first()
                val firstFile = stagedFiles.first()
                val displayName = importStore.resolveDisplayName(firstUri) ?: "Statement"
                val mimeType = appContext.contentResolver.getType(firstUri).orEmpty()
                val headerBytes = importStore.readHeaderBytes(firstFile)
                val detected = if (stagedFiles.size > 1 &&
                    stagedFiles.all {
                        val name = it.name.lowercase()
                        name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png") || name.endsWith(".webp")
                    }
                ) {
                    org.cashero.ai.domain.StatementFileFormat.IMAGES
                } else {
                    org.cashero.ai.domain.MultiFormatStatementParser.detectFormat(displayName, mimeType, headerBytes)
                }

                if (detected == org.cashero.ai.domain.StatementFileFormat.LEGACY_XLS) {
                    importStore.cleanupStagedFilesOnly(jobId)
                    emitMessage(org.cashero.ai.domain.MultiFormatStatementParser.LEGACY_XLS_GUIDANCE)
                    return@launch
                }

                // Auto-detect Cashero backup JSON and route straight to the backup restore preview
                if (detected == org.cashero.ai.domain.StatementFileFormat.JSON &&
                    totalBytes <= org.cashero.ai.domain.StatementImportLimits.MAX_BACKUP_FILE_BYTES
                ) {
                    val rawJson = runCatching { firstFile.readText(Charsets.UTF_8) }.getOrNull()
                    if (rawJson != null && org.cashero.ai.domain.MultiFormatStatementParser.looksLikeCasheroBackup(rawJson)) {
                        importStore.cleanupStagedFilesOnly(jobId)
                        stageBackupRestore(rawJson)
                        return@launch
                    }
                }

                if (detected == org.cashero.ai.domain.StatementFileFormat.UNKNOWN) {
                    importStore.cleanupStagedFilesOnly(jobId)
                    emitMessage("Unsupported file type. Try PDF, JPG/PNG, CSV, TSV, TXT, JSON, OFX, QFX, or XLSX.")
                    return@launch
                }

                val labelName = if (stagedFiles.size > 1) {
                    "${stagedFiles.size} statement images"
                } else displayName

                if (detected == org.cashero.ai.domain.StatementFileFormat.PDF &&
                    org.cashero.ai.data.PdfTextExtractor.isPdfEncrypted(appContext, firstFile)
                ) {
                    _pendingLockedPdf.value = org.cashero.ai.domain.PendingLockedPdfPrompt(
                        jobId = jobId,
                        fileName = labelName,
                        stagedPath = firstFile.absolutePath,
                        totalBytes = totalBytes,
                    )
                    return@launch
                }

                val job = org.cashero.ai.domain.StatementImportJob(
                    jobId = jobId,
                    fileName = labelName,
                    format = detected,
                    currency = currency(),
                    totalBytes = totalBytes,
                    stagedPaths = stagedFiles.map { it.absolutePath },
                    status = org.cashero.ai.domain.StatementImportStatus.PREPARING,
                    statusMessage = "Queued ${detected.label} import...",
                )
                importStore.saveJob(userId, job)
                lastObservedJobId = jobId
                lastObservedJobStatus = org.cashero.ai.domain.StatementImportStatus.PREPARING
                org.cashero.ai.work.StatementImportWorker.enqueue(appContext, userId, jobId)
            } catch (e: IllegalArgumentException) {
                importStore.cleanupStagedFilesOnly(jobId)
                emitMessage(e.message ?: "Selected file exceeds allowed limits.")
            } catch (e: Exception) {
                importStore.cleanupStagedFilesOnly(jobId)
                Log.e("CasheroViewModel", "Failed to stage statement import", e)
                emitMessage("Could not start statement import: ${e.message.orEmpty().ifBlank { "error" }}")
            }
        }
    }

    fun unlockAndStartLockedPdf(password: String) {
        val prompt = _pendingLockedPdf.value ?: return
        if (prompt.isUnlocking || password.isEmpty()) return
        _pendingLockedPdf.value = prompt.copy(isUnlocking = true, errorMessage = "")
        viewModelScope.launch(Dispatchers.IO) {
            val lockedFile = java.io.File(prompt.stagedPath)
            if (!lockedFile.exists()) {
                _pendingLockedPdf.value = null
                importStore.cleanupStagedFilesOnly(prompt.jobId)
                emitMessage("Staged PDF is no longer available. Please select the file again.")
                return@launch
            }
            val unlockedFile = java.io.File(lockedFile.parentFile, "part_0_unlocked.pdf")
            val unlockRes = org.cashero.ai.data.PdfTextExtractor.unlockPdfToFile(
                context = appContext,
                sourceFile = lockedFile,
                password = password,
                destFile = unlockedFile,
            )
            if (unlockRes.isFailure || !unlockedFile.exists() || unlockedFile.length() <= 0L) {
                runCatching { unlockedFile.delete() }
                _pendingLockedPdf.value = prompt.copy(
                    isUnlocking = false,
                    errorMessage = "Wrong password. Try again.",
                )
                return@launch
            }
            // Delete the encrypted copy immediately and never persist the password.
            runCatching { lockedFile.delete() }
            _pendingLockedPdf.value = null
            val job = org.cashero.ai.domain.StatementImportJob(
                jobId = prompt.jobId,
                fileName = prompt.fileName,
                format = org.cashero.ai.domain.StatementFileFormat.PDF,
                currency = currency(),
                totalBytes = unlockedFile.length(),
                stagedPaths = listOf(unlockedFile.absolutePath),
                status = org.cashero.ai.domain.StatementImportStatus.PREPARING,
                statusMessage = "Queued PDF import...",
            )
            importStore.saveJob(userId, job)
            lastObservedJobId = prompt.jobId
            lastObservedJobStatus = org.cashero.ai.domain.StatementImportStatus.PREPARING
            org.cashero.ai.work.StatementImportWorker.enqueue(appContext, userId, prompt.jobId)
        }
    }

    fun cancelLockedPdfPrompt() {
        val prompt = _pendingLockedPdf.value ?: return
        _pendingLockedPdf.value = null
        viewModelScope.launch(Dispatchers.IO) {
            importStore.cleanupStagedFilesOnly(prompt.jobId)
        }
    }

    fun hideStatementImportModal() {
        val job = _activeImportJob.value ?: return
        val hiddenJob = job.copy(isHidden = true)
        _activeImportJob.value = hiddenJob
        org.cashero.ai.data.StatementImportLiveBus.publish(userId, hiddenJob)
        viewModelScope.launch(Dispatchers.IO) {
            val latest = importStore.getJob(userId, job.jobId) ?: job
            importStore.saveJob(userId, latest.copy(isHidden = true))
        }
    }

    fun showStatementImportModal(jobId: String? = null) {
        val targetId = jobId ?: _activeImportJob.value?.jobId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val latest = importStore.getJob(userId, targetId) ?: return@launch
            importStore.saveJob(userId, latest.copy(isHidden = false))
        }
    }

    fun stopStatementImportAndReview() {
        val job = _activeImportJob.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val latest = importStore.getJob(userId, job.jobId) ?: job
            importStore.saveJob(
                userId,
                latest.copy(
                    stopAndReviewRequested = true,
                    isHidden = false,
                    statusMessage = "Finishing active chunk and preparing review...",
                ),
            )
            emitMessage("Stopping after current chunk to review transactions found so far.")
        }
    }

    fun cancelStatementImport() {
        val job = _activeImportJob.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            org.cashero.ai.work.StatementImportWorker.cancel(appContext, job.jobId)
            val latest = importStore.getJob(userId, job.jobId) ?: job
            importStore.saveJob(
                userId,
                latest.copy(
                    cancelRequested = true,
                    status = org.cashero.ai.domain.StatementImportStatus.CANCELLED,
                    statusMessage = "Cancelled",
                ),
            )
            importStore.deleteJobArtifacts(userId, job.jobId, deleteReview = false)
            emitMessage("Statement import cancelled.")
        }
    }

    fun openQueuedStatementReview(jobId: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val item = if (!jobId.isNullOrBlank()) {
                if (jobId in confirmedImportJobIds) return@launch
                importStore.getReviewItem(userId, jobId)
            } else {
                _statementReviewQueue.value.firstOrNull { it.jobId !in confirmedImportJobIds }
            } ?: return@launch
            if (item.jobId in confirmedImportJobIds) return@launch
            val jobState = importStore.getJob(userId, item.jobId)
            if (jobState != null && jobState.isActive) return@launch
            stageImportResult(
                result = item.toCsvImportResult(),
                sourceLabel = item.sourceLabel,
                sourceJobId = item.jobId,
                failedChunkCount = item.failedChunkCount,
                warningMessage = item.warningMessage,
                reportedTotalDebitsMinor = item.reportedTotalDebitsMinor,
                reportedTotalCreditsMinor = item.reportedTotalCreditsMinor,
                sourceFileName = item.fileName,
            )
        }
    }

    fun dismissQueuedStatementReview(jobId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            importStore.deleteReviewItem(userId, jobId)
        }
    }

    fun retryFailedStatementImport(jobId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val job = importStore.getJob(userId, jobId) ?: return@launch
            val hasFiles = job.stagedPaths.any { java.io.File(it).exists() }
            if (!hasFiles) {
                emitMessage("Original staged file is no longer available. Please select it again.")
                return@launch
            }
            val resetChunks = job.chunks.map {
                if (it.status == org.cashero.ai.domain.ImportChunkStatus.FAILED) {
                    it.copy(status = org.cashero.ai.domain.ImportChunkStatus.PENDING, errorMessage = "")
                } else it
            }
            importStore.saveJob(
                userId,
                job.copy(
                    status = org.cashero.ai.domain.StatementImportStatus.PREPARING,
                    chunks = resetChunks,
                    failedChunks = 0,
                    stopAndReviewRequested = false,
                    cancelRequested = false,
                    isHidden = false,
                    statusMessage = "Retrying failed chunks...",
                ),
            )
            lastObservedJobId = jobId
            lastObservedJobStatus = org.cashero.ai.domain.StatementImportStatus.PREPARING
            _pendingCsvImport.value = null
            org.cashero.ai.work.StatementImportWorker.enqueue(appContext, userId, jobId)
        }
    }

    fun cancelPdfImport(keepPartial: Boolean) {
        if (keepPartial) stopStatementImportAndReview() else cancelStatementImport()
    }

    fun importPdfStatement(uri: Uri) {
        importStatementUris(listOf(uri))
    }

    fun stageCsvImport(csvContent: String) {
        if (isDemo()) {
            emitMessage("Exit demo mode before importing a bank statement.")
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            val result = CsvAndBackupUtils.parseTransactionCsv(csvContent, currency())
            if (result.expenses.isEmpty() && result.credits.isEmpty()) {
                emitMessage(result.errors.firstOrNull() ?: "No valid transactions found in CSV.")
                return@launch
            }
            stageImportResult(result, sourceLabel = "CSV")
        }
    }

    private suspend fun stageImportResult(
        result: CsvImportResult,
        sourceLabel: String,
        sourceJobId: String? = null,
        failedChunkCount: Int = 0,
        warningMessage: String = "",
        reportedTotalDebitsMinor: Long? = null,
        reportedTotalCreditsMinor: Long? = null,
        sourceFileName: String = "",
    ) {
        val savedRules = runCatching { importStore.getSenderRules(userId) }.getOrDefault(emptyMap())
        val analyzed = org.cashero.ai.domain.StatementImportAnalyzer.analyze(
            result = result,
            existingExpenses = uiState.value.workspace.expenses,
            existingIncomeRecords = uiState.value.workspace.incomeRecords,
            savedRules = savedRules,
        )
        val unique = analyzed.expenseDrafts.filter { it.included }.map { it.expense }
        _pendingCsvImport.value = PendingCsvImportState(
            totalParsed = result.expenses.size + result.credits.size,
            toAdd = unique,
            duplicateCount = analyzed.duplicateExpenseCount,
            ignoredCredits = analyzed.creditDrafts.count { !it.classification.countsAsIncome },
            errorCount = result.errors.size,
            sampleErrors = result.errors.take(6),
            expenseDrafts = analyzed.expenseDrafts,
            creditDrafts = analyzed.creditDrafts,
            sourceLabel = sourceLabel,
            sourceJobId = sourceJobId,
            failedChunkCount = failedChunkCount,
            warningMessage = warningMessage,
            duplicateCreditCount = analyzed.duplicateCreditCount,
            pairedTransferCount = analyzed.pairedTransferCount,
            pairedRefundCount = analyzed.pairedRefundCount,
            reportedTotalDebitsMinor = reportedTotalDebitsMinor,
            reportedTotalCreditsMinor = reportedTotalCreditsMinor,
            sourceFileName = sourceFileName,
        )
    }

    fun toggleCsvExpenseIncluded(expenseId: String) {
        val current = _pendingCsvImport.value ?: return
        val updated = current.expenseDrafts.map { item ->
            if (item.id == expenseId) item.copy(included = !item.included) else item
        }
        _pendingCsvImport.value = current.copy(
            expenseDrafts = updated,
            toAdd = updated.filter { it.included }.map { it.expense },
        )
    }

    fun setCsvExpensesIncludedByIds(expenseIds: Set<String>, included: Boolean) {
        if (expenseIds.isEmpty()) return
        val current = _pendingCsvImport.value ?: return
        val updated = current.expenseDrafts.map { item ->
            if (item.id in expenseIds) item.copy(included = included) else item
        }
        _pendingCsvImport.value = current.copy(
            expenseDrafts = updated,
            toAdd = updated.filter { it.included }.map { it.expense },
        )
    }

    fun updateCsvExpenseCategory(expenseId: String, categoryLabel: String) {
        val current = _pendingCsvImport.value ?: return
        val normalized = ExpenseCategory.fromLabel(categoryLabel).label
        val updated = current.expenseDrafts.map { item ->
            if (item.id == expenseId) {
                item.copy(
                    expense = item.expense.copy(category = normalized),
                    isUncertainCategory = false,
                )
            } else item
        }
        _pendingCsvImport.value = current.copy(
            expenseDrafts = updated,
            toAdd = updated.filter { it.included }.map { it.expense },
        )
    }

    fun updateCsvExpenseDetails(
        expenseId: String,
        note: String,
        amountMinor: Long,
        categoryLabel: String,
    ) {
        if (amountMinor <= 0L) return
        val current = _pendingCsvImport.value ?: return
        val normalizedCat = ExpenseCategory.fromLabel(categoryLabel).label
        val cleanNote = note.trim().take(300)
        val updated = current.expenseDrafts.map { item ->
            if (item.id == expenseId) {
                item.copy(
                    expense = item.expense.copy(
                        note = cleanNote,
                        amountMinor = amountMinor,
                        category = normalizedCat,
                    ),
                    isUncertainCategory = false,
                )
            } else item
        }
        _pendingCsvImport.value = current.copy(
            expenseDrafts = updated,
            toAdd = updated.filter { it.included }.map { it.expense },
        )
    }

    fun updateCsvCreditClassification(
        creditId: String,
        classification: org.cashero.ai.domain.CreditClassification,
    ) {
        val current = _pendingCsvImport.value ?: return
        val updated = current.creditDrafts.map { item ->
            if (item.id == creditId) item.copy(classification = classification) else item
        }
        _pendingCsvImport.value = current.copy(creditDrafts = updated)
    }

    fun updateCsvCreditSourceName(creditId: String, sourceName: String) {
        val current = _pendingCsvImport.value ?: return
        val updated = current.creditDrafts.map { item ->
            if (item.id == creditId) item.copy(sourceName = sourceName.take(80)) else item
        }
        _pendingCsvImport.value = current.copy(creditDrafts = updated)
    }

    fun setAllCsvCreditsClassification(
        classification: org.cashero.ai.domain.CreditClassification,
        skipDuplicatesAndTransfers: Boolean = true,
    ) {
        val current = _pendingCsvImport.value ?: return
        val updated = current.creditDrafts.map { item ->
            if (skipDuplicatesAndTransfers && classification.countsAsIncome &&
                (item.isDuplicate || item.pairReason.isNotBlank())
            ) {
                item
            } else {
                item.copy(classification = classification)
            }
        }
        _pendingCsvImport.value = current.copy(
            creditDrafts = updated,
            ignoredCredits = updated.count { !it.classification.countsAsIncome },
        )
    }

    fun applyCreditRuleToMatchingSender(
        senderKey: String,
        classification: org.cashero.ai.domain.CreditClassification,
        sourceName: String,
    ) {
        if (senderKey.isBlank()) return
        val current = _pendingCsvImport.value ?: return
        val cleanName = sourceName.take(80)
        val updated = current.creditDrafts.map { item ->
            if (!item.isDuplicate && item.senderKey == senderKey) {
                item.copy(
                    classification = classification,
                    sourceName = cleanName.ifBlank { item.sourceName },
                )
            } else item
        }
        _pendingCsvImport.value = current.copy(
            creditDrafts = updated,
            ignoredCredits = updated.count { !it.classification.countsAsIncome },
        )
    }

    fun dismissCsvImportPreview() {
        _pendingCsvImport.value = null
    }

    fun dismissUndoLastImport() {
        _lastImportBatch.value = null
    }

    fun undoLastImport() {
        val batch = _lastImportBatch.value ?: return
        _lastImportBatch.value = null
        viewModelScope.launch {
            batch.expenseIds.forEach { id ->
                repository.deleteExpense(id, isDemo = false)
                mirrorToCloud(demo = false) { cloudSync.deleteExpense(id) }
            }
            batch.incomeRecordIds.forEach { id ->
                repository.deleteIncomeRecord(id, isDemo = false)
                mirrorToCloud(demo = false) { cloudSync.deleteIncomeRecord(id) }
            }
            batch.createdStreamIds.forEach { id ->
                repository.deleteIncomeStream(id, isDemo = false)
                mirrorToCloud(demo = false) { cloudSync.deleteStream(id) }
            }
            emitMessage("Undid last import (${batch.totalCount} transaction(s) removed).")
        }
    }

    fun deleteImportHistoryBatch(batch: org.cashero.ai.domain.ImportHistoryBatch) {
        viewModelScope.launch {
            batch.expenseIds.forEach { id ->
                repository.deleteExpense(id, isDemo = false)
                mirrorToCloud(demo = false) { cloudSync.deleteExpense(id) }
            }
            batch.incomeRecordIds.forEach { id ->
                repository.deleteIncomeRecord(id, isDemo = false)
                mirrorToCloud(demo = false) { cloudSync.deleteIncomeRecord(id) }
            }
            batch.createdStreamIds.forEach { id ->
                repository.deleteIncomeStream(id, isDemo = false)
                mirrorToCloud(demo = false) { cloudSync.deleteStream(id) }
            }
            importStore.deleteImportHistoryBatch(userId, batch.batchId)
            emitMessage("Removed ${batch.fileName} (${batch.totalCount} transaction(s)).")
        }
    }

    fun updateSavedSenderRule(
        senderKey: String,
        classification: org.cashero.ai.domain.CreditClassification,
        sourceName: String,
    ) {
        if (senderKey.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val rules = importStore.getSenderRules(userId).toMutableMap()
            rules[senderKey] = org.cashero.ai.domain.SavedSenderRule(
                senderKey = senderKey,
                classification = classification,
                sourceName = sourceName.take(60),
                updatedAt = System.currentTimeMillis(),
            )
            importStore.saveSenderRules(userId, rules)
        }
    }

    fun deleteSavedSenderRule(senderKey: String) {
        if (senderKey.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val rules = importStore.getSenderRules(userId).toMutableMap()
            if (rules.remove(senderKey) != null) {
                importStore.saveSenderRules(userId, rules)
            }
        }
    }

    fun clearAllSavedSenderRules() {
        viewModelScope.launch(Dispatchers.IO) {
            importStore.saveSenderRules(userId, emptyMap())
            emitMessage("Cleared all saved sender rules.")
        }
    }

    fun confirmPendingCsvImport() {
        val pending = _pendingCsvImport.value ?: return
        val sourceJobId = pending.sourceJobId
        if (sourceJobId != null) {
            if (sourceJobId in confirmedImportJobIds) {
                _pendingCsvImport.value = null
                return
            }
            val active = _activeImportJob.value
            if (active != null && active.jobId == sourceJobId && active.isActive) {
                emitMessage("Please wait for this statement to finish processing before saving.")
                return
            }
        }
        if (!isConfirmingImport.compareAndSet(false, true)) return
        _pendingCsvImport.value = null

        viewModelScope.launch {
            try {
                if (sourceJobId != null) {
                    val persistedJob = importStore.getJob(userId, sourceJobId)
                    if (persistedJob != null && persistedJob.isActive) {
                        _pendingCsvImport.value = pending
                        emitMessage("This statement is still processing. Wait until it finishes before saving.")
                        return@launch
                    }
                }

                val selectedExpenses = if (pending.expenseDrafts.isNotEmpty()) {
                    pending.expenseDrafts.filter { it.included }.map { it.expense }
                } else {
                    pending.toAdd
                }
                val incomeCredits = pending.creditDrafts.filter { it.classification.countsAsIncome }
                val curr = currency()
                val savedExpenseIds = selectedExpenses.map { it.id }
                val newStreams = mutableListOf<IncomeStream>()
                val newIncomeRecords = mutableListOf<IncomeRecord>()
                val createdStreamIds = mutableListOf<String>()

                val streamCache = uiState.value.workspace.incomeStreams
                    .associateBy { it.name.trim().lowercase() }
                    .toMutableMap()
                incomeCredits.forEach { credit ->
                    val cleanSource = credit.sourceName.trim()
                        .ifBlank { credit.description.trim() }
                        .ifBlank { credit.classification.label }
                    val streamKey = cleanSource.lowercase()
                    val stream = streamCache[streamKey] ?: run {
                        val created = IncomeStream(
                            id = FinanceEngine.newId(),
                            name = cleanSource.take(80),
                            type = if (credit.classification == org.cashero.ai.domain.CreditClassification.SALARY) "Salary" else "Contract",
                        )
                        streamCache[streamKey] = created
                        newStreams += created
                        createdStreamIds += created.id
                        created
                    }
                    newIncomeRecords += IncomeRecord(
                        id = FinanceEngine.newId(),
                        description = cleanSource.take(300),
                        amountMinor = credit.amountMinor,
                        currency = curr,
                        date = credit.date,
                        exchangeRate = 1.0,
                        baseAmountMinor = credit.amountMinor,
                        baseCurrency = curr,
                        incomeStreamId = stream.id,
                    )
                }

                // Atomic commit: all expenses, new income streams, and deposits update together in one DB write.
                repository.commitStatementImportBatch(
                    expenses = selectedExpenses,
                    incomeStreams = newStreams,
                    incomeRecords = newIncomeRecords,
                    isDemo = false,
                )
                if (sourceJobId != null) {
                    confirmedImportJobIds.add(sourceJobId)
                }

                if (!isGuest && (selectedExpenses.isNotEmpty() || newStreams.isNotEmpty() || newIncomeRecords.isNotEmpty())) {
                    viewModelScope.launch {
                        val res = cloudSync.pushImportBatch(
                            expenses = selectedExpenses,
                            incomeStreams = newStreams,
                            incomeRecords = newIncomeRecords,
                        )
                        if (res.isSuccess) {
                            val remaining = repository.countPendingSyncOps()
                            _pendingSyncCount.value = remaining
                            _syncStatus.value = if (remaining > 0) "$remaining pending offline" else "Synced live"
                        } else {
                            val pendingOps = buildList {
                                selectedExpenses.forEach {
                                    add(PendingSyncOp("expenses", it.id, PendingSyncOp.ACTION_UPSERT))
                                }
                                newStreams.forEach {
                                    add(PendingSyncOp("streams", it.id, PendingSyncOp.ACTION_UPSERT))
                                }
                                newIncomeRecords.forEach {
                                    add(PendingSyncOp("income", it.id, PendingSyncOp.ACTION_UPSERT))
                                }
                            }
                            repository.enqueuePendingSyncOps(pendingOps)
                            val remaining = repository.countPendingSyncOps()
                            _pendingSyncCount.value = remaining
                            SyncRetryWorker.enqueue(appContext)
                            _syncStatus.value = if (remaining > 0) "$remaining pending offline" else "Sync error"
                        }
                    }
                }
                val savedIncomeIds = newIncomeRecords.map { it.id }

                // Persist sender rules locally for future imports (non-duplicate credits with a valid senderKey)
                val rulesToMerge = pending.creditDrafts
                    .filter { !it.isDuplicate && it.senderKey.isNotBlank() && it.pairReason.isBlank() }
                if (rulesToMerge.isNotEmpty()) {
                    runCatching {
                        val existingRules = importStore.getSenderRules(userId).toMutableMap()
                        val now = System.currentTimeMillis()
                        rulesToMerge.forEach { credit ->
                            existingRules[credit.senderKey] = org.cashero.ai.domain.SavedSenderRule(
                                senderKey = credit.senderKey,
                                classification = credit.classification,
                                sourceName = credit.sourceName.take(60),
                                updatedAt = now,
                            )
                        }
                        importStore.saveSenderRules(userId, existingRules)
                    }
                }

                if (savedExpenseIds.isNotEmpty() || savedIncomeIds.isNotEmpty()) {
                    val batchId = sourceJobId ?: FinanceEngine.newId()
                    val now = System.currentTimeMillis()
                    _lastImportBatch.value = org.cashero.ai.domain.LastImportBatch(
                        expenseIds = savedExpenseIds,
                        incomeRecordIds = savedIncomeIds,
                        createdStreamIds = createdStreamIds,
                        savedAtMs = now,
                    )
                    runCatching {
                        importStore.saveImportHistoryBatch(
                            userId,
                            org.cashero.ai.domain.ImportHistoryBatch(
                                batchId = batchId,
                                fileName = pending.sourceFileName.ifBlank { pending.sourceLabel },
                                sourceLabel = pending.sourceLabel,
                                expenseIds = savedExpenseIds,
                                incomeRecordIds = savedIncomeIds,
                                createdStreamIds = createdStreamIds,
                                savedAtMs = now,
                            ),
                        )
                    }
                }

                val skippedDuplicates = pending.expenseDrafts.count { it.isDuplicate && !it.included } +
                    pending.creditDrafts.count { it.isDuplicate && !it.classification.countsAsIncome }
                val excludedCredits = pending.creditDrafts.count { !it.isDuplicate && !it.classification.countsAsIncome }
                sourceJobId?.let { jobId ->
                    importStore.deleteReviewItem(userId, jobId)
                }
                emitMessage(
                    "Saved ${selectedExpenses.size} expense(s) and ${incomeCredits.size} deposit(s) " +
                        "($skippedDuplicates duplicate(s) skipped, $excludedCredits excluded)."
                )
            } catch (e: Exception) {
                _pendingCsvImport.value = pending
                emitMessage(e.message?.takeIf { it.isNotBlank() } ?: "Could not save imported transactions. Please retry.")
            } finally {
                isConfirmingImport.set(false)
            }
        }
    }

    fun importCsvText(csvContent: String) {
        stageCsvImport(csvContent)
    }

    fun stageBackupRestore(jsonContent: String) {
        if (isDemo()) {
            emitMessage("Exit demo mode before restoring a backup.")
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            val parsed = CsvAndBackupUtils.parseBackupJson(jsonContent)
            parsed.onSuccess { backup ->
                val summary = CsvAndBackupUtils.previewBackup(backup)
                _pendingRestore.value = PendingRestoreState(backup = backup, summary = summary)
            }.onFailure {
                emitMessage("Invalid backup JSON file.")
            }
        }
    }

    fun dismissRestorePreview() {
        _pendingRestore.value = null
    }

    fun confirmPendingRestore() {
        val pending = _pendingRestore.value ?: return
        _pendingRestore.value = null
        val backup = pending.backup
        viewModelScope.launch {
            repository.restoreFromBackup(backup)
            preferences.restoreFinancialSettings(
                currency = backup.currency,
                profile = backup.profile,
                monthlyBudgetMinor = backup.monthlyBudgetMinor,
                taxReserveRate = backup.taxReserveRate,
                taxPaidMinor = backup.taxPaidMinor,
                includeExpectedTaxIncome = backup.includeExpectedTaxIncome,
                emergencyFundMonthlyTargetMinor = backup.emergencyFundMonthlyTargetMinor,
                categoryBudgets = backup.categoryBudgets,
                businessName = backup.businessProfile.name,
                businessEmail = backup.businessProfile.email,
                businessAddress = backup.businessProfile.address,
                paymentDetails = backup.businessProfile.paymentDetails,
                budgetAlertThresholdPct = backup.budgetAlertThresholdPct,
                debtStrategy = backup.debtStrategy,
                debtExtraPaymentMinor = backup.debtExtraMonthlyMinor,
            )
            val restoredWorkspace = repository.observeWorkspace(isDemo = false).first()
            val restoredSettings = preferences.settings.first()
            mirrorToCloud(demo = false) {
                cloudSync.uploadLocalWorkspace(restoredWorkspace, restoredSettings)
            }
            emitMessage("Backup restored successfully.")
        }
    }

    fun restoreBackupJson(jsonContent: String) {
        stageBackupRestore(jsonContent)
    }

    fun buildBackupJson(): String =
        CsvAndBackupUtils.exportBackupJson(uiState.value.workspace, uiState.value.settings)

    fun buildTransactionsCsv(): String =
        CsvAndBackupUtils.transactionsToCsv(uiState.value.workspace.expenses, currency())

    fun buildFreelancerCsv(): String =
        CsvAndBackupUtils.freelancerToCsv(uiState.value.workspace, currency())

    fun buildTaxCsv(): String {
        val state = uiState.value
        val summary = FinanceEngine.calculateTaxReserve(state.workspace, state.settings)
        return CsvAndBackupUtils.taxReserveToCsv(summary, state.settings.taxReserveRate, state.settings.currency)
    }

    override fun onCleared() {
        super.onCleared()
        networkCallback?.let { cb ->
            runCatching {
                appContext.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb)
            }
            networkCallback = null
        }
    }

    class Factory(
        private val repository: CasheroRepository,
        private val preferences: PreferencesRepository,
        private val appContext: Context,
        private val userId: String,
        private val userDisplayName: String?,
        private val userEmail: String?,
        private val userPhotoUrl: String? = null,
        private val isEmailPasswordUser: Boolean = false,
        private val isGuest: Boolean = false,
        private val startUnlocked: Boolean = false,
        private val cloudSync: CloudSyncRepository,
        private val geminiAi: GeminiAiService,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CasheroViewModel(
                baseRepository = repository,
                preferences = preferences,
                appContext = appContext.applicationContext,
                userId = userId,
                userDisplayName = userDisplayName,
                userEmail = userEmail,
                userPhotoUrl = userPhotoUrl,
                isEmailPasswordUser = isEmailPasswordUser,
                isGuest = isGuest,
                startUnlocked = startUnlocked,
                cloudSync = cloudSync,
                geminiAi = geminiAi,
            ) as T
    }
}

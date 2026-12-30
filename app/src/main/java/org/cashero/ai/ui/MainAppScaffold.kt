package org.cashero.ai.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cashero.ai.data.AppUpdateManager
import org.cashero.ai.data.FeedbackEffect
import org.cashero.ai.data.NotificationHelper
import org.cashero.ai.data.UpdateCompatibility
import org.cashero.ai.data.UpdateDownloadState
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.PdfExportUtils
import org.cashero.ai.ui.components.CodexConfirmDialog
import org.cashero.ai.ui.components.GuestMergePreviewDialog
import org.cashero.ai.ui.components.LocalFeedback
import org.cashero.ai.ui.components.LocalPrivacyMode
import org.cashero.ai.ui.components.MarkdownText
import org.cashero.ai.ui.screens.AdminPanelScreen
import org.cashero.ai.ui.screens.BudgetAlertsScreen
import org.cashero.ai.ui.screens.DashboardScreen
import org.cashero.ai.ui.screens.DebtPlannerScreen
import org.cashero.ai.ui.screens.EditExpenseSheet
import org.cashero.ai.ui.screens.FreelancerScreen
import org.cashero.ai.ui.screens.GoalsScreen
import org.cashero.ai.ui.screens.HelpScreen
import org.cashero.ai.ui.screens.HistoryScreen
import org.cashero.ai.ui.screens.ImportSettingsScreen
import org.cashero.ai.ui.screens.InsightsScreen
import org.cashero.ai.ui.screens.IntelligenceScreen
import org.cashero.ai.ui.screens.MoreHubScreen
import org.cashero.ai.ui.screens.OnboardingScreen
import org.cashero.ai.ui.screens.PayoutsScreen
import org.cashero.ai.ui.screens.NotificationsScreen
import org.cashero.ai.ui.screens.PinLockScreen
import org.cashero.ai.ui.screens.ProfileSettingsScreen
import org.cashero.ai.data.AuthService
import org.cashero.ai.ui.screens.QuickAddSheet
import org.cashero.ai.ui.screens.RecurringScreen
import org.cashero.ai.ui.screens.SettingsScreen
import org.cashero.ai.ui.screens.StatementImportSheet
import org.cashero.ai.ui.screens.SubDestination
import org.cashero.ai.ui.screens.findActivity
import org.cashero.ai.ui.screens.signOutOfFirebase
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.widget.CasheroSummaryWidget
import java.io.File

private data class NavTab(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
)

private val NAV_TABS = listOf(
    NavTab("Home", Icons.Rounded.Home, "nav_home"),
    NavTab("History", Icons.Rounded.History, "nav_history"),
    NavTab("Insights", Icons.Rounded.Insights, "nav_insights"),
    NavTab("Ask AI", Icons.Rounded.AutoAwesome, "nav_intel"),
    NavTab("More", Icons.Rounded.GridView, "nav_more"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold(
    state: CasheroUiState,
    viewModel: CasheroViewModel,
    launchAction: String? = null,
    onLaunchActionHandled: () -> Unit = {},
    sharedImportUris: List<Uri> = emptyList(),
    onSharedImportUrisHandled: () -> Unit = {},
    onRequestSignIn: () -> Unit = {},
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val stateHolder = rememberSaveableStateHolder()
    var selectedTab by remember { mutableIntStateOf(0) }
    var activeSubDest by remember { mutableStateOf<SubDestination?>(null) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var startQuickAddWithScan by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<Expense?>(null) }
    var pendingExportAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val adminFeedback by viewModel.adminFeedback.collectAsStateWithLifecycle()
    val adminAnalytics by viewModel.adminAnalytics.collectAsStateWithLifecycle()
    val adminLoading by viewModel.adminLoading.collectAsStateWithLifecycle()
    val adminError by viewModel.adminError.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val isCheckingUpdates by viewModel.isCheckingUpdates.collectAsStateWithLifecycle()
    val updateStatusMessage by viewModel.updateStatusMessage.collectAsStateWithLifecycle()
    val updateDownloadState by viewModel.updateDownloadState.collectAsStateWithLifecycle()
    val pendingRestore by viewModel.pendingRestore.collectAsStateWithLifecycle()
    val pendingCsvImport by viewModel.pendingCsvImport.collectAsStateWithLifecycle()
    val activeImportJob by viewModel.activeImportJob.collectAsStateWithLifecycle()
    val statementReviewQueue by viewModel.statementReviewQueue.collectAsStateWithLifecycle()
    val lastImportBatch by viewModel.lastImportBatch.collectAsStateWithLifecycle()
    val pendingLockedPdf by viewModel.pendingLockedPdf.collectAsStateWithLifecycle()
    val importHistory by viewModel.importHistory.collectAsStateWithLifecycle()
    val savedSenderRules by viewModel.savedSenderRules.collectAsStateWithLifecycle()
    val pendingGuestMergePreview by viewModel.pendingGuestMergePreview.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    var launchStatementAfterOnboarding by remember { mutableStateOf(false) }

    LaunchedEffect(activeSubDest, state.isAdmin) {
        if (activeSubDest == SubDestination.ADMIN_PANEL && !state.isAdmin) {
            activeSubDest = null
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.undoDeleteEvents.collect { deleted ->
            val label = deleted.note.ifBlank { deleted.category }
            val result = snackbarHostState.showSnackbar(
                message = "Deleted $label",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restoreExpense(deleted)
            }
        }
    }

    LaunchedEffect(launchAction, state.isLoaded, state.isUnlocked, state.settings.onboardingComplete) {
        if (launchAction == null || !state.isLoaded || !state.isUnlocked || !state.settings.onboardingComplete) return@LaunchedEffect
        when (launchAction) {
            CasheroSummaryWidget.ACTION_INTEL,
            NotificationHelper.ACTION_INTEL -> {
                activeSubDest = null
                selectedTab = 3
            }
            CasheroSummaryWidget.ACTION_QUICK_ADD,
            NotificationHelper.ACTION_QUICK_ADD -> {
                startQuickAddWithScan = false
                showQuickAdd = true
            }
            CasheroSummaryWidget.ACTION_SCAN -> {
                startQuickAddWithScan = true
                showQuickAdd = true
            }
            CasheroSummaryWidget.ACTION_SETTINGS -> {
                activeSubDest = SubDestination.SETTINGS
            }
            NotificationHelper.ACTION_BUDGET_ALERTS -> {
                activeSubDest = SubDestination.BUDGET_ALERTS
            }
            NotificationHelper.ACTION_RECURRING -> {
                activeSubDest = SubDestination.RECURRING
            }
            NotificationHelper.ACTION_FREELANCER -> {
                activeSubDest = SubDestination.FREELANCER
            }
            NotificationHelper.ACTION_GOALS -> {
                activeSubDest = SubDestination.GOALS
            }
            NotificationHelper.ACTION_DEBTS -> {
                activeSubDest = SubDestination.DEBT_PLANNER
            }
            NotificationHelper.ACTION_HISTORY -> {
                activeSubDest = null
                selectedTab = 1
            }
            NotificationHelper.ACTION_REVIEW_IMPORTS -> {
                viewModel.openQueuedStatementReview()
            }
        }
        onLaunchActionHandled()
    }

    LaunchedEffect(sharedImportUris, state.isLoaded, state.isUnlocked, state.settings.onboardingComplete) {
        if (sharedImportUris.isEmpty() || !state.isLoaded || !state.isUnlocked || !state.settings.onboardingComplete) {
            return@LaunchedEffect
        }
        viewModel.importStatementUris(sharedImportUris)
        onSharedImportUrisHandled()
    }

    // Universal multi-format picker: PDF, images (JPG/PNG), CSV, TSV, TXT, JSON, OFX, QFX, XLSX/XLS, and Cashero Backup JSON
    val statementMimeTypes = remember {
        arrayOf(
            "application/pdf",
            "image/jpeg",
            "image/png",
            "image/webp",
            "text/csv",
            "text/comma-separated-values",
            "text/tab-separated-values",
            "text/plain",
            "application/json",
            "application/ofx",
            "application/x-ofx",
            "application/vnd.intu.qfx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-excel",
            "application/octet-stream",
        )
    }
    val importNotifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* non-blocking: background import still queues in-app if declined */ }
    val csvImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                !NotificationHelper.hasNotificationPermission(context)
            ) {
                importNotifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
            viewModel.importStatementUris(uris)
        }
    }

    LaunchedEffect(state.settings.onboardingComplete, launchStatementAfterOnboarding) {
        if (state.settings.onboardingComplete && launchStatementAfterOnboarding) {
            launchStatementAfterOnboarding = false
            csvImportLauncher.launch(statementMimeTypes)
        }
    }

    fun askIntelWithPrompt(prompt: String) {
        activeSubDest = null
        selectedTab = 3
        viewModel.trackEvent("tab_view", screen = "intelligence")
        viewModel.sendAssistantMessage(prompt)
    }

    val jsonRestoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { content ->
                viewModel.restoreBackupJson(content)
            }
        }
    }

    fun shareFile(fileName: String, content: String, mimeType: String) {
        runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeText(content)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share $fileName"))
        }
    }

    fun sharePdfFile(file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
        }.onFailure {
            viewModel.notifyUser("Could not open PDF share sheet.")
        }
    }

    fun guardExport(action: () -> Unit) {
        if (state.settings.hideBalances) {
            pendingExportAction = action
        } else {
            action()
        }
    }

    if (!state.isLoaded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CasheroTheme.colors.bg)
                .padding(horizontal = 16.dp, vertical = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                org.cashero.ai.ui.components.CodexArtBanner(useLogo = true, height = 148.dp)
                org.cashero.ai.ui.components.CodexGroupedCard {
                    org.cashero.ai.ui.components.CodexSkeletonBar(widthFraction = 0.52f, height = 16.dp)
                    Spacer(Modifier.height(10.dp))
                    org.cashero.ai.ui.components.CodexSkeletonBar(widthFraction = 0.88f, height = 14.dp)
                    Spacer(Modifier.height(8.dp))
                    org.cashero.ai.ui.components.CodexSkeletonBar(widthFraction = 0.72f, height = 14.dp)
                }
            }
        }
        return
    }

    if (!state.isUnlocked) {
        CompositionLocalProvider(LocalFeedback provides viewModel.feedbackEngine) {
            PinLockScreen(
                biometricEnabled = state.settings.biometricEnabled,
                userEmail = state.userEmail,
                isGuest = state.isGuest,
                isEmailPasswordUser = state.isEmailPasswordUser,
                onUnlock = { viewModel.unlockWithPin(it) },
                onBiometricSuccess = { viewModel.unlockWithBiometric() },
                onSendPinRecoveryEmail = { entered -> viewModel.sendPinRecoveryEmail(entered) },
                onVerifyRecoveryPassword = { pw -> viewModel.verifyPinRecoveryPassword(pw) },
                onVerifyRecoveryGoogle = {
                    AuthService.performInteractiveGoogleSignIn(
                        context = context,
                        activity = context.findActivity(),
                    )
                },
                onResetPinAfterVerification = { viewModel.completePinResetAfterVerification() },
                onRequestSignIn = onRequestSignIn,
            )
        }
        return
    }

    if (!state.settings.onboardingComplete) {
        OnboardingScreen(
            initialCurrency = state.settings.currency,
            initialProfile = state.settings.profile,
            onComplete = { p, c, b -> viewModel.completeOnboarding(p, c, b) },
            onExploreDemo = { c, p -> viewModel.enterDemoMode(c, p) },
            onStartWithStatement = { p, c, b ->
                launchStatementAfterOnboarding = true
                viewModel.completeOnboarding(p, c, b)
            },
        )
        return
    }

    BackHandler(enabled = activeSubDest != null || selectedTab != 0) {
        if (activeSubDest != null) {
            activeSubDest = null
        } else {
            selectedTab = 0
        }
    }

    val topTitle = activeSubDest?.takeUnless { it == SubDestination.ADMIN_PANEL && !state.isAdmin }?.title ?: when (selectedTab) {
        0 -> "Dashboard"
        1 -> "History"
        2 -> "Insights"
        3 -> "Ask AI"
        else -> "More"
    }

    CompositionLocalProvider(
        LocalPrivacyMode provides state.settings.hideBalances,
        LocalFeedback provides viewModel.feedbackEngine,
    ) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = CasheroTheme.colors.card,
                    contentColor = CasheroTheme.colors.accent,
                ) {
                    Spacer(Modifier.height(16.dp))
                    NAV_TABS.forEachIndexed { idx, tab ->
                        NavigationRailItem(
                            selected = selectedTab == idx && activeSubDest == null,
                            onClick = {
                                viewModel.feedbackEngine.play(FeedbackEffect.TAP)
                                selectedTab = idx
                                activeSubDest = null
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = CasheroTheme.colors.bg,
                    contentWindowInsets = WindowInsets.systemBars,
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .padding(bottom = if (!useRail && !imeOpen) 80.dp else 8.dp)
                                .imePadding()
                        )
                    },
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = CasheroTheme.colors.bg,
                                titleContentColor = CasheroTheme.colors.textPrimary,
                            ),
                            navigationIcon = {
                                if (activeSubDest != null) {
                                    IconButton(onClick = { activeSubDest = null }) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                    }
                                }
                            },
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = topTitle,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (state.settings.demoMode) {
                                        org.cashero.ai.ui.components.CodexTag(text = "Demo")
                                    }
                                }
                            },
                            actions = {
                                val isDashboard = activeSubDest == null && selectedTab == 0
                                if (isDashboard) {
                                    val count = state.workspace.notifications.size
                                    IconButton(
                                        onClick = { activeSubDest = SubDestination.NOTIFICATIONS },
                                        modifier = Modifier.testTag("header_notifications_btn"),
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = CasheroTheme.colors.cardHigh,
                                            modifier = Modifier.size(40.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                BadgedBox(badge = {
                                                    if (count > 0) Badge { Text(count.toString()) }
                                                }) {
                                                    Icon(
                                                        Icons.Rounded.Notifications,
                                                        contentDescription = "Notifications",
                                                        tint = CasheroTheme.colors.accent,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = { activeSubDest = SubDestination.PROFILE },
                                        modifier = Modifier.testTag("header_profile_btn"),
                                    ) {
                                        org.cashero.ai.ui.components.UserAvatarCircle(
                                            bitmap = state.avatarBitmap,
                                            displayName = state.userDisplayName,
                                            isGuest = state.isGuest,
                                            size = 40.dp,
                                            contentDescription = "Profile and settings",
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = { viewModel.toggleHideBalances() },
                                        modifier = Modifier.testTag("header_privacy_toggle"),
                                    ) {
                                        Icon(
                                            imageVector = if (state.settings.hideBalances) {
                                                Icons.Rounded.VisibilityOff
                                            } else {
                                                Icons.Rounded.Visibility
                                            },
                                            contentDescription = if (state.settings.hideBalances) "Show amounts" else "Hide amounts",
                                            tint = CasheroTheme.colors.textPrimary,
                                            modifier = Modifier.size(21.dp),
                                        )
                                    }
                                }
                            }
                        )
                    },
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .imePadding()
                            .padding(bottom = if (!useRail && !imeOpen && selectedTab == 3) 82.dp else 0.dp)
                    ) {
                        if (state.settings.demoMode) {
                            Surface(
                                color = CasheroTheme.colors.yellow.copy(alpha = 0.16f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.Science, contentDescription = null, tint = CasheroTheme.colors.yellow, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "Demo mode: sample data only",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = CasheroTheme.colors.textPrimary,
                                        )
                                    }
                                    TextButton(onClick = { viewModel.exitDemoMode() }) {
                                        Text("Exit")
                                    }
                                }
                            }
                        }

                        org.cashero.ai.ui.components.StatementImportFloatingPill(
                            job = activeImportJob,
                            onExpand = { viewModel.showStatementImportModal() },
                        )
                        org.cashero.ai.ui.components.StatementReviewReadyBanner(
                            item = if (pendingCsvImport == null) statementReviewQueue.firstOrNull() else null,
                            onReview = { jobId -> viewModel.openQueuedStatementReview(jobId) },
                            onDismiss = { jobId -> viewModel.dismissQueuedStatementReview(jobId) },
                        )
                        org.cashero.ai.ui.components.StatementUndoImportBanner(
                            batch = if (pendingCsvImport == null && statementReviewQueue.isEmpty()) lastImportBatch else null,
                            onUndo = { viewModel.undoLastImport() },
                            onDismiss = { viewModel.dismissUndoLastImport() },
                        )

                        Box(modifier = Modifier.weight(1f)) {
                            val visibleSub = activeSubDest?.takeUnless { it == SubDestination.ADMIN_PANEL && !state.isAdmin }
                            val navKey = if (visibleSub != null) 100 + visibleSub.ordinal else selectedTab
                            AnimatedContent(
                                targetState = Pair(visibleSub, selectedTab),
                                contentKey = { (s, t) -> if (s != null) "sub_${s.name}" else "tab_$t" },
                                transitionSpec = {
                                    val fromSub = initialState.first != null
                                    val toSub = targetState.first != null
                                    when {
                                        !fromSub && toSub -> {
                                            (slideInHorizontally(tween(170, easing = FastOutSlowInEasing)) { it / 6 } + fadeIn(tween(140)))
                                                .togetherWith(slideOutHorizontally(tween(140)) { -it / 10 } + fadeOut(tween(110)))
                                        }
                                        fromSub && !toSub -> {
                                            (slideInHorizontally(tween(160, easing = FastOutSlowInEasing)) { -it / 8 } + fadeIn(tween(130)))
                                                .togetherWith(slideOutHorizontally(tween(150)) { it / 6 } + fadeOut(tween(110)))
                                        }
                                        else -> {
                                            val dir = if (targetState.second >= initialState.second) 1 else -1
                                            (slideInHorizontally(tween(140, easing = FastOutSlowInEasing)) { dir * (it / 14) } + fadeIn(tween(120)))
                                                .togetherWith(slideOutHorizontally(tween(110)) { -dir * (it / 18) } + fadeOut(tween(90)))
                                        }
                                    }
                                },
                                label = "main_nav_transition_${navKey}",
                            ) { (sub, tab) ->
                            if (sub != null) {
                                when (sub) {
                                    SubDestination.BUDGET_ALERTS -> BudgetAlertsScreen(
                                        state = state,
                                        onSetMonthlyBudget = { viewModel.setMonthlyBudget(it) },
                                        onSetCategoryBudget = { cat, amt -> viewModel.setCategoryBudget(cat, amt) },
                                        onUpdateNotificationSettings = { e, t, b, u, r, g, w, d ->
                                            viewModel.updateNotificationSettings(e, t, b, u, r, g, w, d)
                                        },
                                        onSendTestNotification = { viewModel.sendTestNotification() },
                                        onAskIntelPrompt = { askIntelWithPrompt(it) },
                                    )
                                    SubDestination.DEBT_PLANNER -> DebtPlannerScreen(
                                        state = state,
                                        onSetStrategy = { viewModel.setDebtStrategy(it) },
                                        onSetExtraPayment = { viewModel.setDebtExtraPayment(it) },
                                        onSaveDebt = { id, n, c, orig, cur, apr, minP, due, note ->
                                            viewModel.saveDebt(id, n, c, orig, cur, apr, minP, due, note)
                                        },
                                        onLogPayment = { id, amt, logExp ->
                                            viewModel.logDebtPayment(id, amt, logExp)
                                        },
                                        onDeleteDebt = { viewModel.deleteDebt(it) },
                                        onAskIntelPrompt = { askIntelWithPrompt(it) },
                                    )
                                    SubDestination.FREELANCER -> FreelancerScreen(
                                        state = state,
                                        onAddClient = { n, e, c -> viewModel.addClient(n, e, c) },
                                        onDeleteClient = { viewModel.deleteClient(it) },
                                        onAddStream = { n, t -> viewModel.addIncomeStream(n, t) },
                                        onDeleteStream = { viewModel.deleteIncomeStream(it) },
                                        onAddProject = { n, cid -> viewModel.addProject(n, cid) },
                                        onToggleArchiveProject = { viewModel.toggleArchiveProject(it) },
                                        onCreateInvoice = { c, p, s, i, d, curr, rate, st, ld, la, disc, tax ->
                                            viewModel.createInvoice(c, p, s, i, d, curr, rate, st, ld, la, disc, tax)
                                        },
                                        onRecordPayment = { inv, amt, date -> viewModel.recordInvoicePayment(inv, amt, date) },
                                        onDeleteInvoice = { viewModel.deleteInvoice(it) },
                                        onRecordOtherIncome = { desc, amt, curr, rate, date, p, s ->
                                            viewModel.recordOtherIncome(desc, amt, curr, rate, date, p, s)
                                        },
                                        onUpdateTaxSettings = { r, p, inc -> viewModel.updateTaxSettings(r, p, inc) },
                                        onUpdateEmergencyTarget = { viewModel.updateEmergencyTarget(it) },
                                        onRecordFundTx = { t, a -> viewModel.recordFundTransaction(t, a) },
                                        onExportFreelancerCsv = { guardExport { shareFile("cashero-freelancer.csv", viewModel.buildFreelancerCsv(), "text/csv") } },
                                        onExportTaxCsv = { guardExport { shareFile("cashero-tax-reserve.csv", viewModel.buildTaxCsv(), "text/csv") } },
                                        onExportInvoicePdf = { invoice ->
                                            guardExport {
                                                runCatching {
                                                    val client = state.workspace.clients.firstOrNull { it.id == invoice.clientId }
                                                    val project = state.workspace.projects.firstOrNull { it.id == invoice.projectId }
                                                    PdfExportUtils.generateInvoicePdf(
                                                        context = context,
                                                        invoice = invoice,
                                                        client = client,
                                                        project = project,
                                                        settings = state.settings,
                                                    )
                                                }.onSuccess { file ->
                                                    sharePdfFile(file)
                                                }.onFailure {
                                                    viewModel.notifyUser("Failed to export invoice PDF.")
                                                }
                                            }
                                        },
                                        onOpenSettings = { activeSubDest = SubDestination.SETTINGS },
                                        onAskIntelPrompt = { askIntelWithPrompt(it) },
                                    )
                                    SubDestination.GOALS -> GoalsScreen(
                                        state = state,
                                        onAddGoal = { n, t, s, d, str -> viewModel.addGoal(n, t, s, d, str) },
                                        onContribute = { id, amt -> viewModel.contributeToGoal(id, amt) },
                                        onDeleteGoal = { viewModel.deleteGoal(it) },
                                        onAskIntelPrompt = { askIntelWithPrompt(it) },
                                    )
                                    SubDestination.RECURRING -> RecurringScreen(
                                        state = state,
                                        onAddRecurring = { n, a, c, f, d -> viewModel.addRecurring(n, a, c, f, d) },
                                        onLogNow = { rule, force -> viewModel.logRecurringNow(rule, force) },
                                        onDelete = { viewModel.deleteRecurring(it) }
                                    )
                                    SubDestination.PAYOUTS -> PayoutsScreen(
                                        state = state,
                                        onSavePayout = { y, m, a, n -> viewModel.savePayout(y, m, a, n) },
                                        onDeletePayout = { viewModel.deletePayout(it) },
                                        onDeleteIncomeRecord = { viewModel.deleteIncomeRecord(it) },
                                    )
                                    SubDestination.PROFILE -> ProfileSettingsScreen(
                                        state = state,
                                        onSetupPin = { viewModel.setupPin(it) },
                                        onSetBiometricEnabled = { viewModel.setBiometricEnabled(it) },
                                        onSetAutoLockTimeout = { viewModel.setAutoLockTimeout(it) },
                                        onSyncNow = { viewModel.syncNow() },
                                        onSignOut = {
                                            coroutineScope.launch {
                                                signOutOfFirebase(context)
                                            }
                                        },
                                        onRequestSignIn = onRequestSignIn,
                                        onSaveCustomAvatar = { viewModel.saveCustomAvatar(it) },
                                        onRemoveCustomAvatar = { viewModel.removeCustomAvatar() },
                                        onChangePassword = { currPw, newPw, confPw ->
                                            viewModel.changePassword(currPw, newPw, confPw)
                                        },
                                        onSendPasswordResetEmail = {
                                            viewModel.sendCurrentUserPasswordResetEmail()
                                        },
                                        pendingSyncCount = pendingSyncCount,
                                        onExportBackupJson = { guardExport { shareFile("cashero-backup.json", viewModel.buildBackupJson(), "application/json") } },
                                        onDeleteAccount = { password -> viewModel.deleteAccountAndData(password) },
                                    )
                                    SubDestination.SETTINGS -> SettingsScreen(
                                        state = state,
                                        onToggleTheme = { viewModel.toggleTheme() },
                                        onSetHighContrast = { viewModel.setHighContrast(it) },
                                        onSetTextScale = { viewModel.setTextScale(it) },
                                        onSetCurrency = { viewModel.setCurrency(it) },
                                        onSetProfile = { viewModel.setProfile(it) },
                                        onSetBudget = { viewModel.setMonthlyBudget(it) },
                                        onEnterDemo = { viewModel.enterDemoMode() },
                                        onExitDemo = { viewModel.exitDemoMode() },
                                        onResetDemo = { viewModel.resetDemoData() },
                                        onSetHideBalances = { viewModel.setHideBalances(it) },
                                        onSetHapticFeedback = { viewModel.setHapticFeedback(it) },
                                        onTestHaptic = { viewModel.previewHaptic() },
                                        onSaveBusinessDetails = { n, e, a, p -> viewModel.updateBusinessDetails(n, e, a, p) },
                                        onExportBackupJson = { guardExport { shareFile("cashero-backup.json", viewModel.buildBackupJson(), "application/json") } },
                                        onRestoreBackupJson = { jsonRestoreLauncher.launch(arrayOf("application/json", "*/*")) },
                                        onExportCsv = { guardExport { shareFile("cashero-transactions.csv", viewModel.buildTransactionsCsv(), "text/csv") } },
                                        isCheckingUpdates = isCheckingUpdates,
                                        updateStatusMessage = updateStatusMessage,
                                        onSetAutoUpdateEnabled = { viewModel.setAutoUpdateEnabled(it) },
                                        onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                                    )
                                    SubDestination.IMPORT_HISTORY -> ImportSettingsScreen(
                                        importHistory = importHistory,
                                        senderRules = savedSenderRules,
                                        onRemoveHistoryBatch = { viewModel.deleteImportHistoryBatch(it) },
                                        onUpdateSenderRule = { key, cls, name ->
                                            viewModel.updateSavedSenderRule(key, cls, name)
                                        },
                                        onDeleteSenderRule = { viewModel.deleteSavedSenderRule(it) },
                                        onClearAllSenderRules = { viewModel.clearAllSavedSenderRules() },
                                    )
                                    SubDestination.HELP -> HelpScreen(
                                        isGuest = state.isGuest,
                                        onRequestSignIn = onRequestSignIn,
                                        onSubmitFeedback = { cat, subj, msg ->
                                            viewModel.submitFeedback(cat, subj, msg)
                                        },
                                    )
                                    SubDestination.NOTIFICATIONS -> NotificationsScreen(
                                        state = state,
                                        onOpenAlertSettings = { activeSubDest = SubDestination.BUDGET_ALERTS },
                                        onOpenDestination = { dest -> activeSubDest = dest },
                                        onClearAll = { viewModel.clearNotifications() },
                                    )
                                    SubDestination.ADMIN_PANEL -> if (state.isAdmin) {
                                        AdminPanelScreen(
                                            isAuthorizedAdmin = true,
                                            feedbackItems = adminFeedback,
                                            analyticsEvents = adminAnalytics,
                                            isLoading = adminLoading,
                                            errorMessage = adminError,
                                            onUpdateFeedbackStatus = { id, status, reply ->
                                                viewModel.updateFeedbackStatus(id, status, reply)
                                            },
                                            onDeleteFeedback = { id ->
                                                viewModel.deleteFeedback(id)
                                            },
                                            onRefresh = { viewModel.refreshAdminData() },
                                        )
                                    }
                                }
                            } else {
                                stateHolder.SaveableStateProvider(key = "tab_$tab") {
                                    when (tab) {
                                        0 -> DashboardScreen(
                                            state = state,
                                            onSelectMonth = { viewModel.selectMonth(it) },
                                            onDismissQuote = { viewModel.dismissDailyQuote() },
                                            onRefreshQuote = { viewModel.refreshDailyQuote() },
                                            onOpenQuickAdd = {
                                                startQuickAddWithScan = false
                                                showQuickAdd = true
                                            },
                                            onViewHistory = {
                                                selectedTab = 1
                                                viewModel.trackEvent("tab_view", screen = "history")
                                            },
                                            onOpenIntel = {
                                                selectedTab = 3
                                                viewModel.trackEvent("tab_view", screen = "intelligence")
                                            },
                                            onAskIntelPrompt = { askIntelWithPrompt(it) },
                                            onImportCsv = { csvImportLauncher.launch(statementMimeTypes) },
                                            onEditExpense = { editingExpense = it },
                                            onSettleSplit = { viewModel.settleSplit(it) },
                                            onTogglePrivacy = { viewModel.toggleHideBalances() },
                                            onOpenBudgets = { activeSubDest = SubDestination.BUDGET_ALERTS },
                                            onOpenPayouts = { activeSubDest = SubDestination.PAYOUTS },
                                            onDismissHomeGuide = { viewModel.setHomeGuideDismissed(true) },
                                            onRequestSignIn = onRequestSignIn,
                                            onExportBackupJson = { guardExport { shareFile("cashero-backup.json", viewModel.buildBackupJson(), "application/json") } },
                                        )
                                        1 -> HistoryScreen(
                                            state = state,
                                            onUpdateFilters = { viewModel.updateHistoryFilters(it) },
                                            onDeleteExpense = { viewModel.deleteExpense(it) },
                                            onEditExpense = { editingExpense = it },
                                            onExportCsv = { guardExport { shareFile("cashero-transactions.csv", viewModel.buildTransactionsCsv(), "text/csv") } },
                                            onImportCsv = { csvImportLauncher.launch(statementMimeTypes) },
                                            onAddExpense = {
                                                startQuickAddWithScan = false
                                                showQuickAdd = true
                                            },
                                        )
                                        2 -> InsightsScreen(
                                            state = state,
                                            onSelectMonth = { viewModel.selectMonth(it) },
                                            onSelectYear = { viewModel.selectYear(it) },
                                            onAskIntelPrompt = { askIntelWithPrompt(it) },
                                            onExportMonthlyPdf = {
                                                guardExport {
                                                    runCatching {
                                                        PdfExportUtils.generateMonthlySummaryPdf(
                                                            context = context,
                                                            workspace = state.workspace,
                                                            settings = state.settings,
                                                            monthKey = state.activeMonthKey,
                                                        )
                                                    }.onSuccess { file ->
                                                        viewModel.trackEvent("pdf_exported", screen = "insights")
                                                        sharePdfFile(file)
                                                    }.onFailure {
                                                        viewModel.notifyUser("Failed to export monthly PDF report.")
                                                    }
                                                }
                                            },
                                        )
                                        3 -> IntelligenceScreen(
                                            state = state,
                                            onSendMessage = { viewModel.sendAssistantMessage(it) },
                                            onApplyAction = { viewModel.applyAssistantAction(it) },
                                            onDismissAction = { viewModel.dismissAssistantAction(it) },
                                            onRunAnalysis = { viewModel.runLocalAnalysis() },
                                            onRunCheckin = { viewModel.runWeeklyCheckin() },
                                            onClearChat = { viewModel.clearAssistantChat() },
                                            onRetryAi = { viewModel.retryLastAiMessage() },
                                            onDismissAiError = { viewModel.dismissAiError() },
                                            onCopied = { viewModel.notifyUser(it) },
                                        )
                                        4 -> MoreHubScreen(
                                            state = state,
                                            onOpen = { dest ->
                                                viewModel.feedbackEngine.play(FeedbackEffect.TAP)
                                                activeSubDest = dest
                                                viewModel.trackEvent("feature_open", screen = dest.name.lowercase())
                                                if (dest == SubDestination.ADMIN_PANEL) {
                                                    viewModel.refreshAdminData()
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                            }
                        }
                    }
                }

                // Solid elevated floating bottom navigation bar (no blur for 60/120fps scrolling)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !useRail && !imeOpen,
                    enter = slideInVertically(animationSpec = tween(140)) { it } + fadeIn(tween(120)),
                    exit = slideOutVertically(animationSpec = tween(120)) { it } + fadeOut(tween(100)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    SlidingPillBottomBar(
                        tabs = NAV_TABS,
                        selectedIndex = selectedTab,
                        isSubScreen = activeSubDest != null,
                        onSelect = { idx ->
                            viewModel.feedbackEngine.play(FeedbackEffect.TAP)
                            if (selectedTab != idx || activeSubDest != null) {
                                selectedTab = idx
                                activeSubDest = null
                                viewModel.trackEvent("tab_view", screen = NAV_TABS[idx].label.lowercase())
                            }
                        },
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (showQuickAdd) {
        QuickAddSheet(
            currencyCode = state.settings.currency,
            existingExpenses = state.workspace.expenses,
            incomeStreams = state.workspace.incomeStreams,
            projects = state.workspace.projects,
            startWithScan = startQuickAddWithScan,
            onScanReceipt = { bitmap -> viewModel.scanReceipt(bitmap) },
            onDismiss = {
                showQuickAdd = false
                startQuickAddWithScan = false
            },
            onAddExpense = { a, c, d, n, t, r, s, p, w, sp, owed ->
                viewModel.addExpense(a, c, d, n, t, r, s, p, w, sp, owed)
            }
        )
    }

    editingExpense?.let { exp ->
        EditExpenseSheet(
            expense = exp,
            currencyCode = state.settings.currency,
            onDismiss = { editingExpense = null },
            onSave = { updated ->
                viewModel.updateExpense(updated)
                editingExpense = null
            },
            onDelete = { toDelete ->
                viewModel.deleteExpense(toDelete.id)
                editingExpense = null
            },
        )
    }

    pendingExportAction?.let { proceed ->
        CodexConfirmDialog(
            title = "Export actual amounts?",
            message = "Privacy mode hides balances on screen and in the home widget, but exported JSON, CSV, and PDF files always contain your real unmasked amounts.",
            confirmLabel = "Export Anyway",
            onConfirm = {
                pendingExportAction = null
                proceed()
            },
            onDismiss = { pendingExportAction = null },
        )
    }

    pendingRestore?.let { preview ->
        val s = preview.summary
        AlertDialog(
            onDismissRequest = { viewModel.dismissRestorePreview() },
            shape = RoundedCornerShape(22.dp),
            containerColor = CasheroTheme.colors.card,
            title = { Text("Restore Backup?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This backup (${s.currency}, v${s.version}) contains ${s.totalRecords} records and will replace your current workspace data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CasheroTheme.colors.textSecondary,
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CasheroTheme.colors.cardAlt,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("Expenses: ${s.expenseCount}", style = MaterialTheme.typography.labelMedium)
                            Text("Payouts: ${s.payoutCount} | Income: ${s.incomeCount}", style = MaterialTheme.typography.labelMedium)
                            Text("Goals: ${s.goalCount} | Recurring: ${s.recurringCount}", style = MaterialTheme.typography.labelMedium)
                            Text("Debts: ${s.debtCount} | Clients: ${s.clientCount} | Invoices: ${s.invoiceCount}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    TextButton(
                        onClick = {
                            shareFile("cashero-backup-before-restore.json", viewModel.buildBackupJson(), "application/json")
                        }
                    ) {
                        Text("Save current backup first")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmPendingRestore() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("confirm_restore_btn"),
                ) {
                    Text("Restore Backup")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissRestorePreview() }) {
                    Text("Cancel")
                }
            },
        )
    }

    pendingGuestMergePreview?.let { preview ->
        GuestMergePreviewDialog(
            preview = preview,
            onMerge = { currencyChoice, budgetChoice ->
                viewModel.confirmGuestMerge(currencyChoice, budgetChoice)
            },
            onSkipForNow = { viewModel.deferGuestMerge() },
            onDiscardGuestData = { viewModel.discardGuestData() },
        )
    }

    activeImportJob?.takeIf { it.isActive && !it.isHidden }?.let { job ->
        var showImportDialog by remember(job.jobId) {
            mutableStateOf(System.currentTimeMillis() - job.createdAt >= 800L)
        }
        LaunchedEffect(job.jobId) {
            if (!showImportDialog) {
                val waitMs = (800L - (System.currentTimeMillis() - job.createdAt)).coerceAtLeast(0L)
                kotlinx.coroutines.delay(waitMs)
                showImportDialog = true
            }
        }
        if (showImportDialog) {
            org.cashero.ai.ui.components.StatementImportProgressDialog(
                job = job,
                onHide = { viewModel.hideStatementImportModal() },
                onStopAndReview = { viewModel.stopStatementImportAndReview() },
                onCancel = { viewModel.cancelStatementImport() },
            )
        }
    }

    pendingLockedPdf?.let { prompt ->
        org.cashero.ai.ui.components.LockedPdfPasswordDialog(
            prompt = prompt,
            onUnlock = { password -> viewModel.unlockAndStartLockedPdf(password) },
            onCancel = { viewModel.cancelLockedPdfPrompt() },
        )
    }

    pendingCsvImport?.let { preview ->
        val monthKey = state.activeMonthKey
        val currMonthSpent = org.cashero.ai.domain.FinanceEngine.monthExpenses(state.workspace, monthKey).sumOf { it.amountMinor }
        val currMonthIncome = org.cashero.ai.domain.FinanceEngine.monthIncomeMinor(state.workspace, monthKey)
        val existingStreamNames = remember(state.workspace.incomeStreams) {
            state.workspace.incomeStreams.map { it.name }.distinct()
        }
        StatementImportSheet(
            preview = preview,
            currencyCode = state.settings.currency,
            currentMonthSpentMinor = currMonthSpent,
            currentMonthIncomeMinor = currMonthIncome,
            monthlyBudgetMinor = state.settings.monthlyBudgetMinor,
            existingStreamNames = existingStreamNames,
            onToggleExpenseIncluded = { viewModel.toggleCsvExpenseIncluded(it) },
            onSetExpensesIncluded = { ids, included -> viewModel.setCsvExpensesIncludedByIds(ids, included) },
            onUpdateExpenseCategory = { id, cat -> viewModel.updateCsvExpenseCategory(id, cat) },
            onUpdateExpenseDetails = { id, note, amountMinor, cat ->
                viewModel.updateCsvExpenseDetails(id, note, amountMinor, cat)
            },
            onUpdateCreditClassification = { id, cls -> viewModel.updateCsvCreditClassification(id, cls) },
            onUpdateCreditSourceName = { id, name -> viewModel.updateCsvCreditSourceName(id, name) },
            onSetAllCreditsClassification = { cls -> viewModel.setAllCsvCreditsClassification(cls) },
            onApplyCreditToMatchingSender = { key, cls, name ->
                viewModel.applyCreditRuleToMatchingSender(key, cls, name)
            },
            onAskIntelClassify = { prompt ->
                viewModel.dismissCsvImportPreview()
                askIntelWithPrompt(prompt)
            },
            onRetryFailedChunks = preview.sourceJobId?.takeIf { preview.failedChunkCount > 0 }?.let { jobId ->
                { viewModel.retryFailedStatementImport(jobId) }
            },
            onConfirm = { viewModel.confirmPendingCsvImport() },
            onDismiss = { viewModel.dismissCsvImportPreview() },
        )
    }

    availableUpdate?.let { update ->
        var awaitingInstallPermission by remember(update.latestTag) { mutableStateOf(false) }

        fun launchApkInstaller(apkPath: String) {
            val file = File(apkPath)
            if (!file.exists()) {
                viewModel.notifyUser("Downloaded APK not found. Please retry.")
                viewModel.cancelUpdateDownload()
                return
            }
            if (!AppUpdateManager.canInstallPackages(context)) {
                awaitingInstallPermission = true
                runCatching {
                    context.startActivity(AppUpdateManager.buildInstallUnknownAppsIntent(context))
                }.onFailure {
                    viewModel.notifyUser("Enable 'Install unknown apps' for Cashero AI in Settings.")
                }
                return
            }
            awaitingInstallPermission = false
            runCatching {
                context.startActivity(AppUpdateManager.buildInstallApkIntent(context, file))
            }.onFailure {
                viewModel.notifyUser("Unable to launch Android installer.")
            }
        }

        // Automatically trigger the installer only when compatible and permitted.
        LaunchedEffect(updateDownloadState) {
            val ready = updateDownloadState as? UpdateDownloadState.ReadyToInstall ?: return@LaunchedEffect
            if (ready.compatibility !is UpdateCompatibility.Compatible) return@LaunchedEffect
            if (AppUpdateManager.canInstallPackages(context)) {
                launchApkInstaller(ready.apkPath)
            } else {
                awaitingInstallPermission = true
            }
        }

        val isDownloading = updateDownloadState is UpdateDownloadState.Downloading
        val readyCompat = (updateDownloadState as? UpdateDownloadState.ReadyToInstall)?.compatibility
        AlertDialog(
            onDismissRequest = { if (!isDownloading) viewModel.dismissUpdateDialog() },
            shape = RoundedCornerShape(22.dp),
            containerColor = CasheroTheme.colors.card,
            title = {
                Column {
                    Text(
                        text = when (updateDownloadState) {
                            is UpdateDownloadState.Downloading -> "Downloading Update"
                            is UpdateDownloadState.ReadyToInstall -> when (readyCompat) {
                                is UpdateCompatibility.SignatureMismatch -> "Package Signature Conflict"
                                is UpdateCompatibility.VersionDowngrade -> "Older Build Detected"
                                is UpdateCompatibility.InvalidPackage -> "Invalid Update Package"
                                else -> "Ready to Install"
                            }
                            is UpdateDownloadState.Error -> "Update Failed"
                            UpdateDownloadState.Idle -> "Update Available"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    val sizeLabel = AppUpdateManager.formatBytes(update.apkSizeBytes)
                    Text(
                        text = if (sizeLabel.isNotBlank()) "${update.latestTag} ($sizeLabel)" else update.latestTag,
                        style = MaterialTheme.typography.labelMedium,
                        color = CasheroTheme.colors.accent,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (val dl = updateDownloadState) {
                        is UpdateDownloadState.Idle -> {
                            Text(
                                text = update.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            if (update.releaseNotes.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = CasheroTheme.colors.cardAlt,
                                    border = BorderStroke(1.dp, CasheroTheme.colors.border),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .heightIn(max = 260.dp)
                                            .verticalScroll(rememberScrollState())
                                            .padding(12.dp),
                                    ) {
                                        MarkdownText(markdown = update.releaseNotes)
                                    }
                                }
                            }
                            Text(
                                text = "Downloads and installs the verified update directly in the app.",
                                style = MaterialTheme.typography.labelSmall,
                                color = CasheroTheme.colors.textMuted,
                            )
                        }
                        is UpdateDownloadState.Downloading -> {
                            if (dl.verifying) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text(
                                    text = "Verifying update integrity...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CasheroTheme.colors.textSecondary,
                                )
                            } else {
                                if (dl.totalBytes > 0L) {
                                    LinearProgressIndicator(
                                        progress = { dl.progress },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    val pct = (dl.progress * 100f).toInt().coerceIn(0, 100)
                                    Text(
                                        text = "$pct%  (${AppUpdateManager.formatBytes(dl.downloadedBytes)} / ${AppUpdateManager.formatBytes(dl.totalBytes)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CasheroTheme.colors.textSecondary,
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Text(
                                        text = "Downloaded ${AppUpdateManager.formatBytes(dl.downloadedBytes)}...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CasheroTheme.colors.textSecondary,
                                    )
                                }
                            }
                        }
                        is UpdateDownloadState.ReadyToInstall -> {
                            when (val compat = dl.compatibility) {
                                is UpdateCompatibility.SignatureMismatch -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = CasheroTheme.colors.yellow.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, CasheroTheme.colors.yellow.copy(alpha = 0.40f)),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = "Android blocks this update with \"App not installed as package conflicts with an existing package\" because it was signed with a different key than the version currently installed.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = CasheroTheme.colors.textPrimary,
                                            )
                                            Text(
                                                text = "How to fix:\n1. Back up or sync your data first (Settings > Export Backup or Cloud Sync).\n2. Tap Open App Info below and uninstall the current app.\n3. Re-download from GitHub Releases in your browser and install.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = CasheroTheme.colors.textSecondary,
                                            )
                                            if (!compat.installedSha1.isNullOrBlank() && !compat.downloadedSha1.isNullOrBlank()) {
                                                Text(
                                                    text = "Installed key: ${compat.installedSha1.take(17)}...\nUpdate key: ${compat.downloadedSha1.take(17)}...",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CasheroTheme.colors.textMuted,
                                                )
                                            }
                                        }
                                    }
                                }
                                is UpdateCompatibility.VersionDowngrade -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = CasheroTheme.colors.red.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "The downloaded APK (build ${compat.downloadedVersionCode}) is older than your installed version (build ${compat.installedVersionCode}). Android will not install an older build over a newer one.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CasheroTheme.colors.red,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }
                                is UpdateCompatibility.InvalidPackage -> {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = CasheroTheme.colors.red.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = compat.reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CasheroTheme.colors.red,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }
                                UpdateCompatibility.Compatible -> {
                                    Text(
                                        text = if (awaitingInstallPermission && !AppUpdateManager.canInstallPackages(context)) {
                                            "Allow 'Install unknown apps' for Cashero AI, then return and tap Install Now."
                                        } else {
                                            "Update downloaded and verified. Tap Install Now if the Android installer did not open automatically. The temporary APK file will be deleted automatically after updating."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CasheroTheme.colors.textSecondary,
                                    )
                                }
                            }
                        }
                        is UpdateDownloadState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = CasheroTheme.colors.red.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, CasheroTheme.colors.red.copy(alpha = 0.30f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = dl.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CasheroTheme.colors.red,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                when (val dl = updateDownloadState) {
                    is UpdateDownloadState.Idle -> {
                        Button(
                            onClick = {
                                if (update.apkDownloadUrl != null) {
                                    viewModel.startInAppUpdate(update)
                                } else {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.releasePageUrl)))
                                    }.onFailure {
                                        viewModel.notifyUser("Could not open release page.")
                                    }
                                    viewModel.dismissUpdateDialog()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("update_download_btn"),
                        ) {
                            Text(if (update.apkDownloadUrl != null) "Download & Install" else "Open Release")
                        }
                    }
                    is UpdateDownloadState.Downloading -> {
                        TextButton(
                            onClick = { viewModel.cancelUpdateDownload() },
                            modifier = Modifier.testTag("update_cancel_btn"),
                        ) {
                            Text("Cancel")
                        }
                    }
                    is UpdateDownloadState.ReadyToInstall -> {
                        when (dl.compatibility) {
                            is UpdateCompatibility.SignatureMismatch -> {
                                Button(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(AppUpdateManager.buildAppInfoIntent(context))
                                        }.onFailure {
                                            viewModel.notifyUser("Could not open App Info. Uninstall Cashero AI from Android Settings.")
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("update_open_app_info_btn"),
                                ) {
                                    Text("Open App Info")
                                }
                            }
                            is UpdateCompatibility.VersionDowngrade,
                            is UpdateCompatibility.InvalidPackage -> {
                                Button(
                                    onClick = { viewModel.deleteCachedUpdateApkAndDismiss() },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("update_delete_close_btn"),
                                ) {
                                    Text("Delete APK")
                                }
                            }
                            UpdateCompatibility.Compatible -> {
                                Button(
                                    onClick = { launchApkInstaller(dl.apkPath) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("update_install_now_btn"),
                                ) {
                                    Text(
                                        if (awaitingInstallPermission && !AppUpdateManager.canInstallPackages(context))
                                            "Allow & Install"
                                        else
                                            "Install Now"
                                    )
                                }
                            }
                        }
                    }
                    is UpdateDownloadState.Error -> {
                        Button(
                            onClick = { viewModel.startInAppUpdate(update) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("update_retry_btn"),
                        ) {
                            Text("Retry")
                        }
                    }
                }
            },
            dismissButton = {
                when (val dl = updateDownloadState) {
                    is UpdateDownloadState.Downloading -> Unit
                    is UpdateDownloadState.ReadyToInstall -> {
                        if (dl.compatibility !is UpdateCompatibility.Compatible) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.releasePageUrl)))
                                        }
                                    },
                                ) { Text("Browser") }
                                TextButton(onClick = { viewModel.deleteCachedUpdateApkAndDismiss() }) { Text("Close") }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = { viewModel.keepCurrentVersion(update.latestTag) },
                                    modifier = Modifier.testTag("update_keep_old_btn"),
                                ) {
                                    Text("Keep Old")
                                }
                                TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                                    Text("Later")
                                }
                            }
                        }
                    }
                    is UpdateDownloadState.Error -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.releasePageUrl)))
                                    }
                                },
                            ) { Text("Browser") }
                            TextButton(onClick = { viewModel.dismissUpdateDialog() }) { Text("Close") }
                        }
                    }
                    else -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { viewModel.keepCurrentVersion(update.latestTag) },
                                modifier = Modifier.testTag("update_keep_old_btn"),
                            ) {
                                Text("Keep Old")
                            }
                            TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                                Text("Later")
                            }
                        }
                    }
                }
            },
        )
    }
    }
}

@Composable
private fun SlidingPillBottomBar(
    tabs: List<NavTab>,
    selectedIndex: Int,
    isSubScreen: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CasheroTheme.colors

    // Exact Codex nav bar: 26dp white pill container, 1dp border, soft shadow, 20dp mint active pill
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp),
        shape = RoundedCornerShape(26.dp),
        color = colors.card,
        border = BorderStroke(
            width = if (colors.isHighContrast) 1.5.dp else 1.dp,
            color = colors.border,
        ),
        shadowElevation = if (colors.isDark) 6.dp else 4.dp,
        tonalElevation = 0.dp,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
        ) {
            val density = LocalDensity.current
            val tabWidth = maxWidth / tabs.size
            val tabWidthPx = with(density) { tabWidth.toPx() }
            val pillProgress by animateFloatAsState(
                targetValue = selectedIndex.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "nav_pill_progress"
            )

            if (!isSubScreen) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = pillProgress * tabWidthPx
                        }
                        .width(tabWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.cardHigh)
                )
            }

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEachIndexed { idx, tab ->
                    val selected = idx == selectedIndex && !isSubScreen
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.textSecondary,
                        animationSpec = tween(durationMillis = 80),
                        label = "nav_tab_color_$idx"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.06f else 1.0f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessHigh),
                        label = "nav_tab_scale_$idx"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(idx) }
                            )
                            .semantics { this.selected = selected }
                            .testTag(tab.testTag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = contentColor,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 0.sp,
                            ),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

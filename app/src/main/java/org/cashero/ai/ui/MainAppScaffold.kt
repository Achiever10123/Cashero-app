package org.cashero.ai.ui

import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import org.cashero.ai.data.FeedbackEffect
import org.cashero.ai.data.NotificationHelper
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.PdfExportUtils
import org.cashero.ai.ui.components.LocalFeedback
import org.cashero.ai.ui.components.LocalPrivacyMode
import org.cashero.ai.ui.screens.BudgetAlertsScreen
import org.cashero.ai.ui.screens.DashboardScreen
import org.cashero.ai.ui.screens.DebtPlannerScreen
import org.cashero.ai.ui.screens.EditExpenseSheet
import org.cashero.ai.ui.screens.FreelancerScreen
import org.cashero.ai.ui.screens.GoalsScreen
import org.cashero.ai.ui.screens.HelpScreen
import org.cashero.ai.ui.screens.HistoryScreen
import org.cashero.ai.ui.screens.InsightsScreen
import org.cashero.ai.ui.screens.IntelligenceScreen
import org.cashero.ai.ui.screens.MoreHubScreen
import org.cashero.ai.ui.screens.OnboardingScreen
import org.cashero.ai.ui.screens.PayoutsScreen
import org.cashero.ai.ui.screens.PinLockScreen
import org.cashero.ai.ui.screens.QuickAddSheet
import org.cashero.ai.ui.screens.RecoveryPhraseOverlay
import org.cashero.ai.ui.screens.RecurringScreen
import org.cashero.ai.ui.screens.SettingsScreen
import org.cashero.ai.ui.screens.SubDestination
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
    NavTab("Intel", Icons.Rounded.AutoAwesome, "nav_intel"),
    NavTab("More", Icons.Rounded.GridView, "nav_more"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold(
    state: CasheroUiState,
    viewModel: CasheroViewModel,
    launchAction: String? = null,
    onLaunchActionHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var activeSubDest by remember { mutableStateOf<SubDestination?>(null) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var startQuickAddWithScan by remember { mutableStateOf(false) }
    var showNotifs by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<Expense?>(null) }
    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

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
        }
        onLaunchActionHandled()
    }

    // Document pickers for CSV Import and JSON Backup Restore
    val csvImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { content ->
                viewModel.importCsvText(content)
            }
        }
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

    if (!state.isLoaded) {
        Box(Modifier.fillMaxSize().background(CasheroTheme.colors.bg))
        return
    }

    if (state.pendingRecoveryPhrase != null) {
        RecoveryPhraseOverlay(
            words = state.pendingRecoveryPhrase,
            onConfirmed = { viewModel.acknowledgeRecoveryPhrase() }
        )
        return
    }

    if (!state.isUnlocked) {
        CompositionLocalProvider(LocalFeedback provides viewModel.feedbackEngine) {
            PinLockScreen(
                biometricEnabled = state.settings.biometricEnabled,
                onUnlock = { viewModel.unlockWithPin(it) },
                onBiometricSuccess = { viewModel.unlockWithBiometric() },
                onRecoverWithPhrase = { viewModel.recoverWithPhrase(it) }
            )
        }
        return
    }

    if (!state.settings.onboardingComplete) {
        OnboardingScreen(
            initialCurrency = state.settings.currency,
            initialProfile = state.settings.profile,
            onComplete = { p, c, b -> viewModel.completeOnboarding(p, c, b) },
            onExploreDemo = { c, p -> viewModel.enterDemoMode(c, p) }
        )
        return
    }

    BackHandler(enabled = activeSubDest != null) {
        activeSubDest = null
    }

    val topTitle = activeSubDest?.title ?: when (selectedTab) {
        0 -> "Dashboard"
        1 -> "History"
        2 -> "Insights"
        3 -> "Cashero Intelligence"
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
                                Column {
                                    Text(topTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = if (state.settings.demoMode) "Demo Workspace" else "Cashero · ${state.settings.currency}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CasheroTheme.colors.textMuted
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { viewModel.toggleHideBalances() },
                                    modifier = Modifier.testTag("toggle_privacy_btn"),
                                ) {
                                    Icon(
                                        if (state.settings.hideBalances) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (state.settings.hideBalances) "Show balances" else "Hide balances",
                                        tint = if (state.settings.hideBalances) CasheroTheme.colors.accent else CasheroTheme.colors.textSecondary,
                                    )
                                }
                                IconButton(onClick = { viewModel.toggleTheme() }) {
                                    Icon(
                                        if (state.settings.theme == "dark") Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                        contentDescription = "Toggle theme",
                                        tint = CasheroTheme.colors.textSecondary
                                    )
                                }
                                IconButton(onClick = { showNotifs = true }) {
                                    val count = state.workspace.notifications.size
                                    BadgedBox(badge = {
                                        if (count > 0) Badge { Text(count.toString()) }
                                    }) {
                                        Icon(
                                            Icons.Rounded.Notifications,
                                            contentDescription = "Notifications",
                                            tint = CasheroTheme.colors.textSecondary
                                        )
                                    }
                                }
                            }
                        )
                    },
                    floatingActionButton = {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = activeSubDest == null && selectedTab in listOf(0, 1) && !imeOpen,
                            enter = fadeIn() + slideInVertically { it / 2 },
                            exit = fadeOut() + slideOutVertically { it / 2 }
                        ) {
                            ExtendedFloatingActionButton(
                                onClick = {
                                    startQuickAddWithScan = false
                                    showQuickAdd = true
                                },
                                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                text = { Text("Quick Add", fontWeight = FontWeight.Bold) },
                                containerColor = CasheroTheme.colors.accent,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                shape = CircleShape,
                                modifier = Modifier
                                    .padding(bottom = if (!useRail) 78.dp else 0.dp)
                                    .testTag("fab_quick_add")
                            )
                        }
                    }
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
                                            "Demo mode — sample data only",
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

                        Box(modifier = Modifier.weight(1f)) {
                            val sub = activeSubDest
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
                                        onExportFreelancerCsv = { shareFile("cashero-freelancer.csv", viewModel.buildFreelancerCsv(), "text/csv") },
                                        onExportTaxCsv = { shareFile("cashero-tax-reserve.csv", viewModel.buildTaxCsv(), "text/csv") },
                                        onExportInvoicePdf = { invoice ->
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
                                        },
                                    )
                                    SubDestination.GOALS -> GoalsScreen(
                                        state = state,
                                        onAddGoal = { n, t, s, d, str -> viewModel.addGoal(n, t, s, d, str) },
                                        onContribute = { id, amt -> viewModel.contributeToGoal(id, amt) },
                                        onDeleteGoal = { viewModel.deleteGoal(it) }
                                    )
                                    SubDestination.RECURRING -> RecurringScreen(
                                        state = state,
                                        onAddRecurring = { n, a, c, f, d -> viewModel.addRecurring(n, a, c, f, d) },
                                        onLogNow = { viewModel.logRecurringNow(it) },
                                        onDelete = { viewModel.deleteRecurring(it) }
                                    )
                                    SubDestination.PAYOUTS -> PayoutsScreen(
                                        state = state,
                                        onSavePayout = { y, m, a, n -> viewModel.savePayout(y, m, a, n) },
                                        onDeletePayout = { viewModel.deletePayout(it) }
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
                                        onSetupPin = { viewModel.setupPin(it) },
                                        onDisablePin = { viewModel.disablePin() },
                                        onSetBiometricEnabled = { viewModel.setBiometricEnabled(it) },
                                        onSetHideBalances = { viewModel.setHideBalances(it) },
                                        onSetSoundEffects = { viewModel.setSoundEffects(it) },
                                        onSetHapticFeedback = { viewModel.setHapticFeedback(it) },
                                        onTestSound = { viewModel.previewSound() },
                                        onTestHaptic = { viewModel.previewHaptic() },
                                        onTestChime = { viewModel.previewChime() },
                                        onSetAutoLockTimeout = { viewModel.setAutoLockTimeout(it) },
                                        onSaveBusinessDetails = { n, e, a, p -> viewModel.updateBusinessDetails(n, e, a, p) },
                                        onExportBackupJson = { shareFile("cashero-backup.json", viewModel.buildBackupJson(), "application/json") },
                                        onRestoreBackupJson = { jsonRestoreLauncher.launch(arrayOf("application/json", "*/*")) },
                                        onExportCsv = { shareFile("cashero-transactions.csv", viewModel.buildTransactionsCsv(), "text/csv") },
                                        onSyncNow = { viewModel.syncNow() },
                                        onSignOut = {
                                            coroutineScope.launch {
                                                signOutOfFirebase(context)
                                            }
                                        },
                                    )
                                    SubDestination.HELP -> HelpScreen()
                                }
                            } else {
                                when (selectedTab) {
                                    0 -> DashboardScreen(
                                        state = state,
                                        onSelectMonth = { viewModel.selectMonth(it) },
                                        onDismissQuote = { viewModel.dismissDailyQuote() },
                                        onRefreshQuote = { viewModel.refreshDailyQuote() },
                                        onOpenQuickAdd = {
                                            startQuickAddWithScan = false
                                            showQuickAdd = true
                                        },
                                        onViewHistory = { selectedTab = 1 },
                                        onOpenIntel = { selectedTab = 3 },
                                        onEditExpense = { editingExpense = it },
                                        onSettleSplit = { viewModel.settleSplit(it) },
                                    )
                                    1 -> HistoryScreen(
                                        state = state,
                                        onUpdateFilters = { viewModel.updateHistoryFilters(it) },
                                        onDeleteExpense = { viewModel.deleteExpense(it) },
                                        onEditExpense = { editingExpense = it },
                                        onExportCsv = { shareFile("cashero-transactions.csv", viewModel.buildTransactionsCsv(), "text/csv") },
                                        onImportCsv = { csvImportLauncher.launch(arrayOf("text/*", "application/csv", "*/*")) }
                                    )
                                    2 -> InsightsScreen(
                                        state = state,
                                        onSelectMonth = { viewModel.selectMonth(it) },
                                        onSelectYear = { viewModel.selectYear(it) },
                                        onExportMonthlyPdf = {
                                            runCatching {
                                                PdfExportUtils.generateMonthlySummaryPdf(
                                                    context = context,
                                                    workspace = state.workspace,
                                                    settings = state.settings,
                                                    monthKey = state.activeMonthKey,
                                                )
                                            }.onSuccess { file ->
                                                sharePdfFile(file)
                                            }.onFailure {
                                                viewModel.notifyUser("Failed to export monthly PDF report.")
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
                                        onOpen = { activeSubDest = it }
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating transparent bottom navigation bar with sliding pill indicator
                androidx.compose.animation.AnimatedVisibility(
                    visible = !useRail && !imeOpen,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    SlidingPillBottomBar(
                        tabs = NAV_TABS,
                        selectedIndex = selectedTab,
                        isSubScreen = activeSubDest != null,
                        onSelect = { idx ->
                            viewModel.feedbackEngine.play(FeedbackEffect.TAP)
                            selectedTab = idx
                            activeSubDest = null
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

    if (showNotifs) {
        ModalBottomSheet(onDismissRequest = { showNotifs = false }, containerColor = CasheroTheme.colors.card) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Notifications", style = MaterialTheme.typography.titleLarge)
                    Row {
                        TextButton(onClick = {
                            showNotifs = false
                            activeSubDest = SubDestination.BUDGET_ALERTS
                        }) { Text("Alerts Setup") }
                        if (state.workspace.notifications.isNotEmpty()) {
                            TextButton(onClick = { viewModel.clearNotifications() }) { Text("Clear all") }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (state.workspace.notifications.isEmpty()) {
                    Text(
                        "No notifications yet. Budget limits, unusual spending alerts, recurring bills, and goal milestones appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CasheroTheme.colors.textMuted,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    state.workspace.notifications.forEach { n ->
                        val tint = when (n.type) {
                            "budget" -> CasheroTheme.colors.red
                            "suspicious" -> CasheroTheme.colors.yellow
                            "goal" -> CasheroTheme.colors.green
                            else -> CasheroTheme.colors.accent
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tint.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, tint.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Text(
                                n.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.textPrimary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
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
    val glassBorderBrush = Brush.linearGradient(
        colors = if (colors.isDark) {
            listOf(
                Color.White.copy(alpha = 0.24f),
                colors.accent.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.08f),
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.85f),
                colors.accent.copy(alpha = 0.22f),
                Color.Black.copy(alpha = 0.08f),
            )
        }
    )
    val glassFillBrush = Brush.verticalGradient(
        colors = if (colors.isDark) {
            listOf(
                colors.card.copy(alpha = 0.62f),
                colors.bg.copy(alpha = 0.44f),
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.72f),
                colors.card.copy(alpha = 0.48f),
            )
        }
    )
    val backdropBlurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(radius = 22.dp)
    } else {
        Modifier
    }

    // Floating frosted glassmorphism container with blurred inner sheen layer & sharp icons
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp)
            .shadow(
                elevation = if (colors.isDark) 18.dp else 12.dp,
                shape = CircleShape,
                ambientColor = if (colors.isDark) Color.Black.copy(alpha = 0.55f) else colors.accent.copy(alpha = 0.14f),
                spotColor = if (colors.isDark) colors.accent.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.18f),
            ),
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, glassBorderBrush),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Box(modifier = Modifier.fillMaxSize().clip(CircleShape)) {
            // Frosted translucent glass backdrop layer (blurred separately so icons/text stay crisp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(backdropBlurModifier)
                    .background(glassFillBrush)
            )
            // Subtle top specular highlight band for authentic glass refraction
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (colors.isDark) 0.10f else 0.40f),
                                Color.Transparent,
                            )
                        )
                    )
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
            ) {
                val tabWidth = maxWidth / tabs.size
                val indicatorOffset by animateDpAsState(
                    targetValue = tabWidth * selectedIndex,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "nav_pill_offset"
                )

                // Sliding glass pill indicator
                if (!isSubScreen) {
                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .width(tabWidth)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    colors = if (colors.isDark) {
                                        listOf(
                                            colors.accent.copy(alpha = 0.34f),
                                            colors.accent.copy(alpha = 0.18f),
                                        )
                                    } else {
                                        listOf(
                                            colors.accent.copy(alpha = 0.24f),
                                            colors.accent.copy(alpha = 0.12f),
                                        )
                                    }
                                )
                            )
                    )
                }

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEachIndexed { idx, tab ->
                    val selected = idx == selectedIndex && !isSubScreen
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) colors.accent else colors.textSecondary,
                        label = "nav_tab_color_$idx"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(idx) }
                            )
                            .testTag(tab.testTag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = contentColor,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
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
}

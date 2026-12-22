package org.cashero.ai.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import org.cashero.ai.ui.screens.DashboardScreen
import org.cashero.ai.ui.screens.FreelancerScreen
import org.cashero.ai.ui.screens.GoalsScreen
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
import org.cashero.ai.ui.theme.CasheroTheme
import java.io.File

private data class NavTab(
    val label: String,
    val icon: ImageVector,
)

private val NAV_TABS = listOf(
    NavTab("Home", Icons.Rounded.Home),
    NavTab("History", Icons.Rounded.History),
    NavTab("Insights", Icons.Rounded.Insights),
    NavTab("Intel", Icons.Rounded.AutoAwesome),
    NavTab("More", Icons.Rounded.GridView),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold(
    state: CasheroUiState,
    viewModel: CasheroViewModel,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var activeSubDest by remember { mutableStateOf<SubDestination?>(null) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var showNotifs by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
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
        PinLockScreen(
            onUnlock = { viewModel.unlockWithPin(it) },
            onRecoverWithPhrase = { viewModel.recoverWithPhrase(it) }
        )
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
                            onClick = { selectedTab = idx; activeSubDest = null },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = CasheroTheme.colors.bg,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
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
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = CasheroTheme.colors.card,
                            tonalElevation = 0.dp,
                        ) {
                            NAV_TABS.forEachIndexed { idx, tab ->
                                NavigationBarItem(
                                    selected = selectedTab == idx && activeSubDest == null,
                                    onClick = { selectedTab = idx; activeSubDest = null },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label, maxLines = 1) },
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (activeSubDest == null && selectedTab in listOf(0, 1)) {
                        ExtendedFloatingActionButton(
                            onClick = { showQuickAdd = true },
                            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            text = { Text("Quick Add", fontWeight = FontWeight.Bold) },
                            containerColor = CasheroTheme.colors.accent,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = CircleShape,
                            modifier = Modifier.testTag("fab_quick_add")
                        )
                    }
                }
            ) { innerPadding ->
                Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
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
                                    onExportBackupJson = { shareFile("cashero-backup.json", viewModel.buildBackupJson(), "application/json") },
                                    onRestoreBackupJson = { jsonRestoreLauncher.launch(arrayOf("application/json", "*/*")) },
                                    onExportCsv = { shareFile("cashero-transactions.csv", viewModel.buildTransactionsCsv(), "text/csv") },
                                )
                            }
                        } else {
                            when (selectedTab) {
                                0 -> DashboardScreen(
                                    state = state,
                                    onSelectMonth = { viewModel.selectMonth(it) },
                                    onDismissQuote = { viewModel.dismissDailyQuote() },
                                    onOpenQuickAdd = { showQuickAdd = true },
                                    onViewHistory = { selectedTab = 1 }
                                )
                                1 -> HistoryScreen(
                                    state = state,
                                    onUpdateFilters = { viewModel.updateHistoryFilters(it) },
                                    onDeleteExpense = { viewModel.deleteExpense(it) },
                                    onExportCsv = { shareFile("cashero-transactions.csv", viewModel.buildTransactionsCsv(), "text/csv") },
                                    onImportCsv = { csvImportLauncher.launch(arrayOf("text/*", "application/csv", "*/*")) }
                                )
                                2 -> InsightsScreen(
                                    state = state,
                                    onSelectMonth = { viewModel.selectMonth(it) },
                                    onSelectYear = { viewModel.selectYear(it) }
                                )
                                3 -> IntelligenceScreen(
                                    state = state,
                                    onSendMessage = { viewModel.sendAssistantMessage(it) },
                                    onApplyAction = { viewModel.applyAssistantAction(it) },
                                    onDismissAction = { viewModel.dismissAssistantAction(it) },
                                    onRunAnalysis = { viewModel.runLocalAnalysis() },
                                    onRunCheckin = { viewModel.runWeeklyCheckin() },
                                    onClearChat = { viewModel.clearAssistantChat() },
                                )
                                4 -> MoreHubScreen(onOpen = { activeSubDest = it })
                            }
                        }
                    }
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
            onDismiss = { showQuickAdd = false },
            onAddExpense = { a, c, d, n, t, r, s, p ->
                viewModel.addExpense(a, c, d, n, t, r, s, p)
            }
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
                    if (state.workspace.notifications.isNotEmpty()) {
                        TextButton(onClick = { viewModel.clearNotifications() }) { Text("Clear all") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (state.workspace.notifications.isEmpty()) {
                    Text(
                        "No notifications yet. Unusual spending alerts and goal milestones appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CasheroTheme.colors.textMuted,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    state.workspace.notifications.forEach { n ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CasheroTheme.colors.cardAlt,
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

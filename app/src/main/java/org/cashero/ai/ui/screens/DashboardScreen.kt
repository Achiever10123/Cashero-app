package org.cashero.ai.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.cashero.ai.data.financialRecordCount
import org.cashero.ai.domain.BudgetPaceStatus
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.IntelligenceEngine
import org.cashero.ai.domain.LedgerEntry
import org.cashero.ai.domain.LedgerTypeFilter
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.UnifiedLedger
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexConfirmDialog
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHeroCard
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexMonthYearPickerDialog
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexProgressBar
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.CodexTag
import org.cashero.ai.ui.components.ExpenseRow
import org.cashero.ai.ui.components.IncomeLedgerRow
import org.cashero.ai.ui.components.LocalPrivacyMode
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    state: CasheroUiState,
    onSelectMonth: (String) -> Unit,
    onDismissQuote: () -> Unit,
    onRefreshQuote: () -> Unit,
    onOpenQuickAdd: () -> Unit,
    onViewHistory: () -> Unit,
    onOpenIntel: () -> Unit = {},
    onAskIntelPrompt: (String) -> Unit = { onOpenIntel() },
    onImportCsv: () -> Unit = onViewHistory,
    onEditExpense: (Expense) -> Unit = {},
    onSettleSplit: (Expense) -> Unit = {},
    onTogglePrivacy: () -> Unit = {},
    onOpenBudgets: () -> Unit = {},
    onOpenPayouts: () -> Unit = {},
    onDismissHomeGuide: () -> Unit = {},
    onRequestSignIn: () -> Unit = {},
    onExportBackupJson: () -> Unit = {},
) {
    val currency = state.settings.currency
    val hidden = LocalPrivacyMode.current
    val monthKey = state.activeMonthKey
    val monthExps = remember(state.workspace, monthKey) {
        FinanceEngine.monthExpenses(state.workspace, monthKey)
    }
    val incomeMinor = remember(state.workspace, monthKey) {
        FinanceEngine.monthIncomeMinor(state.workspace, monthKey)
    }
    val spentMinor = remember(monthExps) { monthExps.sumOf { it.amountMinor } }
    val netMinor = incomeMinor - spentMinor
    val recentEntries = remember(state.workspace, monthKey, currency) {
        UnifiedLedger.buildEntries(
            workspace = state.workspace,
            typeFilter = LedgerTypeFilter.ALL,
            currency = currency,
        ).filter { it.date.startsWith(monthKey) }.take(5)
    }
    val budgetTarget = state.settings.monthlyBudgetMinor?.takeIf { it > 0L } ?: 0L
    val budgetPace = remember(budgetTarget, spentMinor, monthKey) {
        if (budgetTarget > 0L) FinanceEngine.computeBudgetPace(budgetTarget, spentMinor, monthKey) else null
    }
    val budgetRatio = if (budgetTarget > 0L) (spentMinor.toFloat() / budgetTarget.toFloat()) else 0f
    val budgetPct = budgetPace?.percentUsed ?: 0
    val unsettledSplits = remember(state.workspace.expenses) {
        FinanceEngine.unsettledSplits(state.workspace.expenses)
    }
    val walletTotals = remember(monthExps) { FinanceEngine.walletTotals(monthExps) }
    val topRecommendation = remember(state.workspace, state.settings) {
        IntelligenceEngine.buildContextualRecommendations(state.workspace, state.settings).firstOrNull()
    }
    val hasAnyWorkspaceRecords = state.workspace.expenses.isNotEmpty() ||
        state.workspace.payouts.isNotEmpty() ||
        state.workspace.incomeRecords.isNotEmpty()

    var showMonthPicker by remember { mutableStateOf(false) }
    var pendingSettleSplit by remember { mutableStateOf<Expense?>(null) }
    var showQuoteCard by remember { mutableStateOf(false) }
    var guideSnoozedThisSession by remember { mutableStateOf(false) }
    var manualGuideOpen by remember { mutableStateOf(false) }
    var guestBannerDismissed by remember { mutableStateOf(false) }
    val guestLocalCount = remember(state.workspace) { state.workspace.financialRecordCount() }

    val shouldShowGuideModal = manualGuideOpen ||
        (!hasAnyWorkspaceRecords && !state.settings.homeGuideDismissed && !guideSnoozedThisSession)

    if (shouldShowGuideModal) {
        AlertDialog(
            onDismissRequest = {
                manualGuideOpen = false
                guideSnoozedThisSession = true
            },
            containerColor = CasheroTheme.colors.card,
            shape = RoundedCornerShape(24.dp),
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CodexTag(
                        text = if (state.isGuest) "Guest quick guide" else "Welcome guide",
                        tint = CasheroTheme.colors.accent,
                    )
                    Text(
                        text = "Get started with Cashero",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = CasheroTheme.colors.textPrimary,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "You have not added any income or expenses yet. Follow these three quick steps to see your live cash flow.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CasheroTheme.colors.textSecondary,
                    )
                    CodexGroupedCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        CodexLineRow(
                            icon = Icons.Rounded.UploadFile,
                            title = "1. Import a bank statement",
                            subtitle = "PDF, images, CSV, TSV, JSON, OFX, QFX, XLSX, or backup",
                            badgeTone = CodexBadgeTone.MINT,
                            showChevron = true,
                            showDividerBelow = true,
                            onClick = {
                                manualGuideOpen = false
                                guideSnoozedThisSession = true
                                onImportCsv()
                            },
                            modifier = Modifier.testTag("guide_import_csv_btn"),
                        )
                        CodexLineRow(
                            icon = Icons.Rounded.Add,
                            title = "2. Or log an expense manually",
                            subtitle = "Track what you spent today",
                            badgeTone = CodexBadgeTone.PEACH,
                            showChevron = true,
                            showDividerBelow = true,
                            onClick = {
                                manualGuideOpen = false
                                guideSnoozedThisSession = true
                                onOpenQuickAdd()
                            },
                            modifier = Modifier.testTag("guide_add_expense_btn"),
                        )
                        CodexLineRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "3. Set a budget cap",
                            subtitle = "See remaining budget and spending pace",
                            badgeTone = CodexBadgeTone.LAVENDER,
                            showChevron = true,
                            onClick = {
                                manualGuideOpen = false
                                guideSnoozedThisSession = true
                                onOpenBudgets()
                            },
                            modifier = Modifier.testTag("guide_set_budget_btn"),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        manualGuideOpen = false
                        guideSnoozedThisSession = true
                    },
                    modifier = Modifier.testTag("guide_got_it_btn"),
                ) {
                    Text("Got it", color = CasheroTheme.colors.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        manualGuideOpen = false
                        guideSnoozedThisSession = true
                        onDismissHomeGuide()
                    },
                    modifier = Modifier.testTag("guide_dont_show_btn"),
                ) {
                    Text("Don't show again", color = CasheroTheme.colors.textSecondary)
                }
            },
        )
    }

    if (showMonthPicker) {
        CodexMonthYearPickerDialog(
            selectedMonthKey = monthKey,
            onSelectMonthKey = onSelectMonth,
            onDismiss = { showMonthPicker = false },
        )
    }

    pendingSettleSplit?.let { splitExp ->
        CodexConfirmDialog(
            title = "Mark split settled?",
            message = "This marks the full ${MoneyUtils.formatMinor(splitExp.splitOwedMinor, currency)} owed by ${splitExp.splitParticipants.ifBlank { "all participants" }} as settled together. Leave open if only one person paid.",
            confirmLabel = "Mark all settled",
            onConfirm = {
                onSettleSplit(splitExp)
                pendingSettleSplit = null
            },
            onDismiss = { pendingSettleSplit = null },
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        // Period row matching Codex: [Cal] Dec 2026 [v] + currency pill
        item(key = "period_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = CasheroTheme.colors.card,
                    border = BorderStroke(1.dp, CasheroTheme.colors.border),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .clickable { showMonthPicker = true }
                        .testTag("home_month_picker"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            tint = CasheroTheme.colors.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = MoneyUtils.monthLabel(monthKey),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = CasheroTheme.colors.textPrimary,
                        )
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = CasheroTheme.colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                CodexTag(text = currency)
            }
        }

        if (state.isGuest && guestLocalCount > 0 && !guestBannerDismissed) {
            item(key = "guest_backup_prompt") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "$guestLocalCount local item${if (guestLocalCount == 1) "" else "s"} not backed up",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            Text(
                                text = "Sign in to sync across devices (your guest data merges safely) or export a backup.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.textSecondary,
                            )
                        }
                        IconButton(onClick = { guestBannerDismissed = true }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Dismiss backup reminder",
                                tint = CasheroTheme.colors.textMuted,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CodexPrimaryButton(
                            text = "Sign in to sync",
                            onClick = onRequestSignIn,
                            modifier = Modifier.weight(1f).testTag("home_guest_signin_btn"),
                        )
                        CodexSoftButton(
                            text = "Export JSON",
                            onClick = onExportBackupJson,
                            modifier = Modifier.weight(0.9f).testTag("home_guest_export_btn"),
                        )
                    }
                }
            }
        }

        if (!hasAnyWorkspaceRecords) {
            item(key = "empty_home") {
                Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    CodexArtBanner(icon = Icons.Rounded.AccountBalanceWallet, height = 154.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Start with your statement or one entry",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = CasheroTheme.colors.textPrimary,
                    )
                    Text(
                        text = "Import a bank statement (PDF, images, CSV, TSV, JSON, OFX, QFX, XLSX) or a Cashero backup JSON, or log an expense manually.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CasheroTheme.colors.textSecondary,
                    )
                }
                CodexPrimaryButton(
                    text = "Import bank statement",
                    icon = Icons.Rounded.UploadFile,
                    onClick = onImportCsv,
                    modifier = Modifier.testTag("home_empty_import_csv"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    CodexSoftButton(
                        text = "Quick Add",
                        icon = Icons.Rounded.Add,
                        onClick = onOpenQuickAdd,
                        modifier = Modifier.weight(1f).testTag("home_empty_quick_add"),
                    )
                    CodexSoftButton(
                        text = "Monthly income",
                        onClick = onOpenPayouts,
                        modifier = Modifier.weight(1f),
                    )
                }
                CodexSoftButton(
                    text = "View quick start guide",
                    icon = Icons.Rounded.AutoAwesome,
                    onClick = { manualGuideOpen = true },
                    modifier = Modifier.testTag("home_open_guide_btn"),
                )
            }
        }
        return@LazyColumn
        }

        // Hero prioritizes Remaining budget when a budget is set; Net cash flow stays clearly separated below.
        item(key = "hero_balance") {
            val pace = budgetPace
            if (pace != null) {
                val remaining = pace.remainingMinor
                val heroEyebrow = if (remaining >= 0L) "Remaining budget" else "Over monthly budget"
                val heroSubtitle = buildString {
                    append("${pace.percentUsed}% used")
                    if (pace.daysRemaining > 0) append(" · ${pace.daysRemaining}d left")
                    append(" · Net ${MoneyUtils.formatOrMask(netMinor, currency, hidden)}")
                }
                CodexHeroCard(
                    eyebrow = heroEyebrow,
                    primaryValue = MoneyUtils.formatOrMask(kotlin.math.abs(remaining), currency, hidden),
                    subtitle = heroSubtitle,
                    hidden = hidden,
                    onTogglePrivacy = onTogglePrivacy,
                    leftLabel = "Income",
                    leftValue = MoneyUtils.formatOrMask(incomeMinor, currency, hidden),
                    rightLabel = "Expenses",
                    rightValue = MoneyUtils.formatOrMask(spentMinor, currency, hidden),
                )
            } else {
                CodexHeroCard(
                    eyebrow = "Net cash flow",
                    primaryValue = MoneyUtils.formatOrMask(netMinor, currency, hidden),
                    subtitle = "Set a monthly budget to track remaining spend",
                    hidden = hidden,
                    onTogglePrivacy = onTogglePrivacy,
                    leftLabel = "Income",
                    leftValue = MoneyUtils.formatOrMask(incomeMinor, currency, hidden),
                    rightLabel = "Expenses",
                    rightValue = MoneyUtils.formatOrMask(spentMinor, currency, hidden),
                )
            }
        }

        // 2-col button row: + Quick Add | Monthly income
        item(key = "primary_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                CodexPrimaryButton(
                    text = "Quick Add",
                    icon = Icons.Rounded.Add,
                    onClick = onOpenQuickAdd,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_quick_add_btn"),
                )
                CodexSoftButton(
                    text = "Monthly income",
                    onClick = onOpenPayouts,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_income_btn"),
                )
            }
        }

        // Monthly budget card matching Codex .bar card
        item(key = "monthly_budget") {
            CodexGroupedCard(
                modifier = Modifier.clickable { onOpenBudgets() },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Monthly budget",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = CasheroTheme.colors.textPrimary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (budgetTarget > 0L) "Limits" else "Set limit",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = CasheroTheme.colors.accent,
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = CasheroTheme.colors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (budgetPace != null) {
                    val pace = budgetPace
                    val remaining = pace.remainingMinor
                    val paceTint = when (pace.status) {
                        BudgetPaceStatus.OVER, BudgetPaceStatus.FAST -> CasheroTheme.colors.red
                        BudgetPaceStatus.UNDER, BudgetPaceStatus.ON_TRACK, BudgetPaceStatus.COMPLETED -> CasheroTheme.colors.accent
                        BudgetPaceStatus.UPCOMING -> CasheroTheme.colors.textSecondary
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = "${MoneyUtils.formatOrMask(spentMinor, currency, hidden)} of ${MoneyUtils.formatOrMask(budgetTarget, currency, hidden)}",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = CasheroTheme.colors.textPrimary,
                        )
                        CodexTag(text = pace.status.label, tint = paceTint)
                    }
                    Spacer(Modifier.height(9.dp))
                    CodexProgressBar(
                        progress = budgetRatio,
                        isOverBudget = spentMinor > budgetTarget,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (remaining >= 0L) {
                                "${MoneyUtils.formatOrMask(remaining, currency, hidden)} left · $budgetPct% used"
                            } else {
                                "${MoneyUtils.formatOrMask(-remaining, currency, hidden)} over limit"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (remaining < 0L) CasheroTheme.colors.red else CasheroTheme.colors.textSecondary,
                        )
                        if (pace.daysRemaining > 0) {
                            Text(
                                text = "${pace.daysRemaining}d left",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = CasheroTheme.colors.textSecondary,
                            )
                        }
                    }
                } else {
                    Text(
                        text = "No monthly spending limit set yet. Tap Limits to add one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CasheroTheme.colors.textSecondary,
                    )
                }
            }
        }

        // Recent activity hairline-grouped card
        item(key = "recent_activity") {
            CodexGroupedCard(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Recent activity",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = CasheroTheme.colors.textPrimary,
                    )
                    Text(
                        text = "View all",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = CasheroTheme.colors.accent,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onViewHistory() }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                if (recentEntries.isEmpty()) {
                    Text(
                        text = "No activity recorded for ${MoneyUtils.monthLabel(monthKey)} yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CasheroTheme.colors.textSecondary,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    recentEntries.forEachIndexed { idx, entry ->
                        val hasNext = idx < recentEntries.lastIndex
                        when (entry) {
                            is LedgerEntry.ExpenseItem -> ExpenseRow(
                                expense = entry.expense,
                                currency = currency,
                                badgeIndex = idx,
                                showDividerBelow = hasNext,
                                onClick = { onEditExpense(entry.expense) },
                            )
                            is LedgerEntry.IncomeItem -> IncomeLedgerRow(
                                entry = entry,
                                currency = currency,
                                showDividerBelow = hasNext,
                            )
                        }
                    }
                }
            }
        }

        // Unsettled split bills (Who owes you)
        if (unsettledSplits.isNotEmpty()) {
            item(key = "splits_card") {
                val owedTotal = unsettledSplits.sumOf { it.splitOwedMinor }
                CodexGroupedCard(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Who owes you",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CasheroTheme.colors.textPrimary,
                        )
                        Text(
                            text = MoneyUtils.formatOrMask(owedTotal, currency, hidden),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                            ),
                            fontWeight = FontWeight.Bold,
                            color = CasheroTheme.colors.accent,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    unsettledSplits.take(3).forEachIndexed { idx, exp ->
                        CodexLineRow(
                            icon = Icons.Rounded.Group,
                            title = exp.splitParticipants.ifBlank { exp.note.ifBlank { "Shared bill" } },
                            subtitle = "${exp.date} · ${MoneyUtils.formatOrMask(exp.splitOwedMinor, currency, hidden)}",
                            badgeTone = CodexBadgeTone.PEACH,
                            showDividerBelow = idx < minOf(unsettledSplits.size, 3) - 1,
                            trailingContent = {
                                TextButton(onClick = { pendingSettleSplit = exp }) {
                                    Text("Mark paid", color = CasheroTheme.colors.accent, fontWeight = FontWeight.SemiBold)
                                }
                            },
                        )
                    }
                }
            }
        }

        // Aligned wallet breakdown card
        if (walletTotals.isNotEmpty()) {
            item(key = "wallet_breakdown_card") {
                CodexGroupedCard(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = "Spending by wallet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = CasheroTheme.colors.textPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    walletTotals.forEachIndexed { idx, (walletName, total) ->
                        val sharePct = if (spentMinor > 0L) ((total.toDouble() / spentMinor.toDouble()) * 100.0).roundToInt() else 0
                        CodexLineRow(
                            icon = Icons.Rounded.AccountBalanceWallet,
                            title = walletName,
                            subtitle = "$sharePct% of spending",
                            trailingText = MoneyUtils.formatOrMask(total, currency, hidden),
                            badgeTone = CodexBadgeTone.forIndex(idx),
                            showDividerBelow = idx < walletTotals.lastIndex,
                        )
                    }
                }
            }
        }

        // Secondary links card: Contextual Ask Intel, top recommendation, collapsible Daily quote
        item(key = "secondary_links") {
            CodexGroupedCard(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                CodexLineRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Explain my spending",
                    subtitle = "Ask AI to review ${MoneyUtils.monthLabel(monthKey)}",
                    badgeTone = CodexBadgeTone.LAVENDER,
                    showChevron = true,
                    showDividerBelow = topRecommendation != null || state.quoteVisible,
                    onClick = {
                        onAskIntelPrompt(
                            "Explain my spending for ${MoneyUtils.monthLabel(monthKey)}, what drives it most, and what I should adjust next."
                        )
                    },
                    modifier = Modifier.testTag("home_ask_intel_explain"),
                )
                if (topRecommendation != null) {
                    CodexLineRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = topRecommendation.title,
                        subtitle = topRecommendation.detail,
                        badgeTone = CodexBadgeTone.MINT,
                        showChevron = true,
                        showDividerBelow = state.quoteVisible,
                        onClick = onOpenIntel,
                    )
                }
                if (state.quoteVisible) {
                    CodexLineRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = if (showQuoteCard) "Hide daily note" else "Daily money note",
                        subtitle = state.dailyQuote.author,
                        badgeTone = CodexBadgeTone.PEACH,
                        showChevron = false,
                        onClick = { showQuoteCard = !showQuoteCard },
                    )
                    AnimatedVisibility(visible = showQuoteCard) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HorizontalDivider(color = CasheroTheme.colors.border)
                            Text(
                                text = "\"${state.dailyQuote.quote}\"",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
                                fontStyle = FontStyle.Italic,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = onRefreshQuote, enabled = !state.quoteLoading) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Next note")
                                }
                                TextButton(onClick = onDismissQuote) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Hide")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

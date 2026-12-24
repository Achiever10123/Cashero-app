package org.cashero.ai.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.IntelligenceEngine
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.EmptyStateView
import org.cashero.ai.ui.components.ExpenseRow
import org.cashero.ai.ui.components.LocalPrivacyMode
import org.cashero.ai.ui.components.MonthPillRow
import org.cashero.ai.ui.components.SectionLabel
import org.cashero.ai.ui.components.StatTile
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import java.time.LocalDate
import java.time.YearMonth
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
    onEditExpense: (Expense) -> Unit = {},
    onSettleSplit: (Expense) -> Unit = {},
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
    val savedMinor = incomeMinor - spentMinor
    val healthScore = remember(monthExps, incomeMinor) {
        FinanceEngine.computeFinancialHealth(monthExps, incomeMinor)
    }
    val patterns = remember(state.workspace, monthKey, currency) {
        FinanceEngine.getSpendingPatterns(state.workspace, monthKey, currency)
    }
    val budgetTarget = state.settings.monthlyBudgetMinor?.takeIf { it > 0L } ?: incomeMinor
    val budgetRatio = if (budgetTarget > 0L) (spentMinor.toFloat() / budgetTarget.toFloat()).coerceIn(0f, 1.5f) else 0f
    val budgetPct = if (budgetTarget > 0L) ((spentMinor.toDouble() / budgetTarget.toDouble()) * 100.0).roundToInt() else 0

    val categoryTotals = remember(monthExps) {
        monthExps.groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
            .entries.sortedByDescending { it.value }
    }

    val (year, zeroMonth) = remember(monthKey) { MoneyUtils.parseMonthKey(monthKey) }
    val daysInMonth = remember(year, zeroMonth) { YearMonth.of(year, zeroMonth + 1).lengthOfMonth() }
    val currentMonthKey = remember { MoneyUtils.currentMonthKey() }
    val elapsedDays = remember(monthKey, currentMonthKey, daysInMonth) {
        if (monthKey == currentMonthKey) LocalDate.now().dayOfMonth.coerceAtLeast(1) else daysInMonth
    }
    val projectedMinor = ((spentMinor.toDouble() / elapsedDays.toDouble()) * daysInMonth.toDouble()).toLong()
    val monthOptions = remember { MoneyUtils.recentMonthKeys(6).reversed() }
    val streakDays = remember(state.workspace.expenses) {
        FinanceEngine.computeLoggingStreakDays(state.workspace.expenses)
    }
    val topRecommendation = remember(state.workspace, state.settings) {
        IntelligenceEngine.buildContextualRecommendations(state.workspace, state.settings).firstOrNull()
    }
    val unsettledSplits = remember(state.workspace.expenses) {
        FinanceEngine.unsettledSplits(state.workspace.expenses)
    }
    val walletTotals = remember(monthExps) {
        FinanceEngine.walletTotals(monthExps)
    }
    var insightsExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Month switcher pills
        item(key = "month_pills") {
            MonthPillRow(
                months = monthOptions,
                selectedMonthKey = monthKey,
                onSelect = onSelectMonth
            )
        }

        // Daily Quote Toast card
        if (state.quoteVisible) {
            item(key = "daily_quote") {
                CasheroCard(
                    containerColor = CasheroTheme.colors.accent.copy(alpha = 0.08f),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = CasheroTheme.colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "“${state.dailyQuote.quote}”",
                                style = MaterialTheme.typography.bodySmall,
                                fontStyle = FontStyle.Italic,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            Text(
                                text = "- ${state.dailyQuote.author}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CasheroTheme.colors.textMuted,
                            )
                        }
                        IconButton(onClick = onRefreshQuote, enabled = !state.quoteLoading) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Refresh quote",
                                tint = CasheroTheme.colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onDismissQuote) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Dismiss quote",
                                tint = CasheroTheme.colors.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Hero Net Balance + Financial Health Card
        item(key = "hero_balance") {
            val colors = CasheroTheme.colors
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = colors.card,
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f),
                                    colors.teal.copy(alpha = if (colors.isDark) 0.12f else 0.06f),
                                    colors.card,
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "NET CASH FLOW · ${MoneyUtils.monthLabel(monthKey).uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                            )
                            Surface(
                                shape = CircleShape,
                                color = when {
                                    healthScore >= 60 -> colors.green.copy(alpha = 0.18f)
                                    healthScore >= 40 -> colors.yellow.copy(alpha = 0.18f)
                                    else -> colors.red.copy(alpha = 0.18f)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = if (healthScore >= 60) colors.green else if (healthScore >= 40) colors.yellow else colors.red,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "$healthScore · ${FinanceEngine.healthLabel(healthScore)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (healthScore >= 60) colors.green else if (healthScore >= 40) colors.yellow else colors.red,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = MoneyUtils.formatOrMask(savedMinor, currency, hidden),
                            style = MaterialTheme.typography.displayLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (savedMinor >= 0L) colors.textPrimary else colors.red,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (incomeMinor > 0L) {
                                    val rate = ((savedMinor.toDouble() / incomeMinor.toDouble()) * 100.0).roundToInt()
                                    "$rate% savings rate · ${monthExps.size} entries"
                                } else {
                                    "Record income to see savings rate"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            if (streakDays > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.yellow.copy(alpha = 0.16f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.LocalFireDepartment,
                                            contentDescription = "Logging streak",
                                            tint = colors.yellow,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            "${streakDays}d streak",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.yellow,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Compact AI Insight Card on Home
        if (topRecommendation != null) {
            item(key = "top_recommendation") {
                val colors = CasheroTheme.colors
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.accent.copy(alpha = if (colors.isDark) 0.12f else 0.08f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.accent.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenIntel() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.accent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = topRecommendation.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = topRecommendation.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                            )
                        }
                        Text(
                            text = "Ask AI",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.accent,
                        )
                    }
                }
            }
        }

        // Who Owes You (unsettled split bills)
        if (unsettledSplits.isNotEmpty()) {
            item(key = "unsettled_splits") {
                val owedTotal = unsettledSplits.sumOf { it.splitOwedMinor }
                CasheroCard(
                    containerColor = CasheroTheme.colors.yellow.copy(alpha = 0.08f),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    SectionLabel(
                        text = "Who Owes You",
                        trailing = {
                            Text(
                                MoneyUtils.formatOrMask(owedTotal, currency, hidden),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = CasheroTheme.colors.yellow,
                            )
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    unsettledSplits.take(3).forEach { exp ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Group, contentDescription = null, tint = CasheroTheme.colors.yellow, modifier = Modifier.size(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    exp.splitParticipants.ifBlank { exp.note.ifBlank { "Split expense" } },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CasheroTheme.colors.textPrimary,
                                )
                                Text(
                                    "${exp.date} · ${MoneyUtils.formatOrMask(exp.splitOwedMinor, currency, hidden)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CasheroTheme.colors.textMuted,
                                )
                            }
                            TextButton(onClick = { onSettleSplit(exp) }) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Paid")
                            }
                        }
                    }
                }
            }
        }

        // 2x2 Stat Grid
        item(key = "stat_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        label = "Total Spent",
                        value = MoneyUtils.shortOrMask(spentMinor, currency, hidden),
                        subtitle = "${monthExps.size} entries",
                        accentColor = CasheroTheme.colors.red,
                        icon = Icons.Rounded.TrendingDown,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Income",
                        value = MoneyUtils.shortOrMask(incomeMinor, currency, hidden),
                        subtitle = if (incomeMinor > 0L) MoneyUtils.monthLabel(monthKey) else "Not recorded",
                        accentColor = CasheroTheme.colors.green,
                        icon = Icons.Rounded.TrendingUp,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        label = "Projected",
                        value = MoneyUtils.shortOrMask(projectedMinor, currency, hidden),
                        subtitle = "Est. end of month",
                        accentColor = CasheroTheme.colors.teal,
                        icon = Icons.Rounded.AccountBalanceWallet,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Daily Avg",
                        value = MoneyUtils.shortOrMask(spentMinor / elapsedDays, currency, hidden),
                        subtitle = "Day $elapsedDays of $daysInMonth",
                        accentColor = CasheroTheme.colors.yellow,
                        icon = Icons.Rounded.Savings,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Compact Wallets Summary
        if (walletTotals.isNotEmpty()) {
            item(key = "wallet_totals") {
                CasheroCard(contentPadding = PaddingValues(14.dp)) {
                    SectionLabel("Spending by Wallet")
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        walletTotals.take(4).forEach { (wName, wTotal) ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CasheroTheme.colors.cardAlt,
                                modifier = Modifier.weight(1f),
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                                    Text(
                                        wName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CasheroTheme.colors.textMuted,
                                        maxLines = 1,
                                    )
                                    Text(
                                        MoneyUtils.shortOrMask(wTotal, currency, hidden),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = CasheroTheme.colors.textPrimary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Spending Insights & Anomaly Banner
        item(key = "insights_banner") {
            CasheroCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { insightsExpanded = !insightsExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (patterns.unusualTransactions.isNotEmpty() || patterns.categoryChanges.isNotEmpty()) {
                                CasheroTheme.colors.yellow
                            } else CasheroTheme.colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (insightsExpanded) "Hide spending insights" else "Show spending insights",
                            style = MaterialTheme.typography.titleSmall,
                            color = CasheroTheme.colors.textPrimary,
                        )
                    }
                    Icon(
                        if (insightsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = CasheroTheme.colors.textMuted,
                    )
                }
                AnimatedVisibility(visible = insightsExpanded) {
                    Column(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        patterns.unusualTransactions.forEach { unusual ->
                            Text(
                                "• Large ${unusual.expense.category}: ${MoneyUtils.formatMinor(unusual.expense.amountMinor, currency)} vs ${MoneyUtils.formatMinor(unusual.typicalAmountMinor, currency)} typical.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.red,
                            )
                        }
                        patterns.categoryChanges.forEach { ch ->
                            Text(
                                "↑ ${ch.category.label} is up ${ch.increasePercent}% vs last month (${MoneyUtils.formatMinor(ch.previousMinor, currency)} → ${MoneyUtils.formatMinor(ch.currentMinor, currency)}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.yellow,
                            )
                        }
                        Text(
                            "↻ ${patterns.recurringCount} likely recurring · ${patterns.oneTimeCount} one-time transaction(s) this period.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.textSecondary,
                        )
                        if (patterns.advice.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CasheroTheme.colors.cardAlt,
                            ) {
                                Text(
                                    patterns.advice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CasheroTheme.colors.textPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Budget Usage Card
        item(key = "budget_usage") {
            CasheroCard {
                SectionLabel(
                    text = if (state.settings.monthlyBudgetMinor != null) "Budget Usage" else "Income Usage",
                    trailing = {
                        Text(
                            "$budgetPct%",
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                budgetPct >= 100 -> CasheroTheme.colors.red
                                budgetPct >= 80 -> CasheroTheme.colors.yellow
                                else -> CasheroTheme.colors.accent
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { budgetRatio.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape),
                    color = when {
                        budgetPct >= 100 -> CasheroTheme.colors.red
                        budgetPct >= 80 -> CasheroTheme.colors.yellow
                        else -> CasheroTheme.colors.accent
                    },
                    trackColor = CasheroTheme.colors.cardAlt,
                    strokeCap = StrokeCap.Round,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "${MoneyUtils.formatOrMask(spentMinor, currency, hidden)} spent",
                        style = MaterialTheme.typography.bodySmall,
                        color = CasheroTheme.colors.textSecondary,
                    )
                    Text(
                        if (budgetTarget > 0L) "of ${MoneyUtils.formatOrMask(budgetTarget, currency, hidden)}" else "No limit set",
                        style = MaterialTheme.typography.bodySmall,
                        color = CasheroTheme.colors.textMuted,
                    )
                }

                if (categoryTotals.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    SectionLabel("By Category")
                    Spacer(Modifier.height(10.dp))
                    categoryTotals.forEach { (catName, totalMinor) ->
                        val cat = ExpenseCategory.fromLabel(catName)
                        val catLimit = state.settings.categoryBudgets[cat.label]?.takeIf { it > 0L }
                        val share = if (catLimit != null) {
                            totalMinor.toFloat() / catLimit.toFloat()
                        } else if (spentMinor > 0L) {
                            totalMinor.toFloat() / spentMinor.toFloat()
                        } else 0f
                        val catPct = if (catLimit != null) ((totalMinor.toDouble() / catLimit.toDouble()) * 100.0).roundToInt() else null
                        val barColor = when {
                            catPct == null -> cat.color
                            catPct >= 100 -> CasheroTheme.colors.red
                            catPct >= state.settings.budgetAlertThresholdPct -> CasheroTheme.colors.yellow
                            else -> cat.color
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                cat.icon,
                                contentDescription = cat.label,
                                tint = cat.color,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(cat.label, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textPrimary)
                                    Text(
                                        if (catLimit != null) {
                                            "${MoneyUtils.formatOrMask(totalMinor, currency, hidden)} / ${MoneyUtils.shortOrMask(catLimit, currency, hidden)}"
                                        } else {
                                            MoneyUtils.formatOrMask(totalMinor, currency, hidden)
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = if (catPct != null && catPct >= 100) CasheroTheme.colors.red else CasheroTheme.colors.textSecondary,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { share.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = barColor,
                                    trackColor = CasheroTheme.colors.cardAlt,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions Card
        item(key = "recent_transactions") {
            CasheroCard {
                SectionLabel(
                    text = "Recent Transactions",
                    trailing = {
                        TextButton(onClick = onViewHistory) {
                            Text("See all")
                        }
                    }
                )
                if (monthExps.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "No expenses for ${MoneyUtils.monthLabel(monthKey)}",
                        subtitle = "Log your first transaction with Quick Add to see insights.",
                        actionLabel = "Add Expense",
                        onAction = onOpenQuickAdd,
                    )
                } else {
                    monthExps.take(6).forEachIndexed { idx, expense ->
                        ExpenseRow(
                            expense = expense,
                            currency = currency,
                            onClick = { onEditExpense(expense) },
                        )
                        if (idx < minOf(monthExps.size, 6) - 1) {
                            HorizontalDivider(color = CasheroTheme.colors.border)
                        }
                    }
                }
            }
        }
    }
}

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexBarChart
import org.cashero.ai.ui.components.CodexBarItem
import org.cashero.ai.ui.components.CodexDonutChart
import org.cashero.ai.ui.components.CodexDonutSlice
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHeroCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexMonthYearPickerDialog
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.LocalPrivacyMode
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.CodexDonutPalette
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(
    state: CasheroUiState,
    onSelectMonth: (String) -> Unit,
    onSelectYear: (Int) -> Unit,
    onExportMonthlyPdf: () -> Unit = {},
    onAskIntelPrompt: (String) -> Unit = {},
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showMonthPicker by remember { mutableStateOf(false) }
    val tabs = listOf("Charts", "Compare", "Summary", "Yearly")

    if (showMonthPicker) {
        CodexMonthYearPickerDialog(
            selectedMonthKey = state.activeMonthKey,
            onSelectMonthKey = onSelectMonth,
            onDismiss = { showMonthPicker = false },
        )
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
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
                    .clickable { showMonthPicker = true },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = CasheroTheme.colors.accent, modifier = Modifier.size(18.dp))
                    Text(MoneyUtils.monthLabel(state.activeMonthKey), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = CasheroTheme.colors.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
            CodexPillChip(
                text = "PDF report",
                icon = Icons.Rounded.PictureAsPdf,
                onClick = onExportMonthlyPdf,
            )
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            CodexSegmentedControl(
                options = tabs,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                testTagPrefix = "insights_tab",
            )
        }

        when (selectedTab) {
            0 -> ChartsTab(state, onExportMonthlyPdf, onAskIntelPrompt)
            1 -> CompareTab(state, onAskIntelPrompt)
            2 -> SummaryTab(state)
            3 -> YearlyTab(state, onSelectYear)
        }
    }
}

@Composable
private fun ChartsTab(
    state: CasheroUiState,
    onExportMonthlyPdf: () -> Unit,
    onAskIntelPrompt: (String) -> Unit,
) {
    val currency = state.settings.currency
    val hidden = LocalPrivacyMode.current
    val monthKey = state.activeMonthKey
    val monthExps = remember(state.workspace, monthKey) { FinanceEngine.monthExpenses(state.workspace, monthKey) }
    val spentMinor = remember(monthExps) { monthExps.sumOf { it.amountMinor } }
    val byCategory = remember(monthExps) {
        monthExps.groupBy { it.category }
            .map { (name, list) -> ExpenseCategory.fromLabel(name) to list.sumOf { it.amountMinor } }
            .sortedByDescending { it.second }
    }
    val walletTotals = remember(monthExps) { FinanceEngine.walletTotals(monthExps) }
    val last6Months = remember(state.workspace, currency, hidden) {
        MoneyUtils.recentMonthKeys(6).map { mk ->
            val (_, zm) = MoneyUtils.parseMonthKey(mk)
            val totalMinor = FinanceEngine.monthExpenses(state.workspace, mk).sumOf { it.amountMinor }
            CodexBarItem(
                label = MoneyUtils.monthShortName(zm),
                value = totalMinor.toFloat(),
                valueLabel = MoneyUtils.shortOrMask(totalMinor, currency, hidden),
            )
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        item(key = "donut_card") {
            CodexGroupedCard {
                if (byCategory.isEmpty()) {
                    Text(
                        "No spending recorded in ${MoneyUtils.monthLabel(monthKey)} yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CasheroTheme.colors.textSecondary,
                    )
                } else {
                    val top = byCategory.first()
                    val topPct = if (spentMinor > 0L) ((top.second.toDouble() / spentMinor.toDouble()) * 100.0).roundToInt() else 0
                    val slices = byCategory.mapIndexed { idx, (_, value) ->
                        CodexDonutSlice(
                            value = value.toFloat(),
                            color = CodexDonutPalette[idx % CodexDonutPalette.size],
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        CodexDonutChart(
                            slices = slices,
                            centerValue = MoneyUtils.shortOrMask(spentMinor, currency, hidden),
                            centerLabel = "Total",
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "Largest category",
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.textSecondary,
                            )
                            Text(
                                top.first.label.substringBefore(" &"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            Text(
                                "$topPct% of monthly spend",
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.accent,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        if (byCategory.isNotEmpty()) {
            item(key = "category_rows") {
                CodexGroupedCard(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    byCategory.forEachIndexed { idx, (cat, total) ->
                        val pct = if (spentMinor > 0L) ((total.toDouble() / spentMinor.toDouble()) * 100.0).roundToInt() else 0
                        CodexLineRow(
                            icon = cat.icon,
                            title = cat.label,
                            subtitle = "$pct% of spending",
                            trailingText = MoneyUtils.formatOrMask(total, currency, hidden),
                            badgeTone = CodexBadgeTone.forIndex(idx),
                            showDividerBelow = idx < byCategory.lastIndex,
                        )
                    }
                }
            }
        }

        item(key = "six_month_bars") {
            CodexGroupedCard {
                Text(
                    "Spending trend (6 months)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CasheroTheme.colors.textPrimary,
                )
                Spacer(Modifier.height(12.dp))
                CodexBarChart(items = last6Months, highlightLast = true)
            }
        }

        if (walletTotals.isNotEmpty()) {
            item(key = "wallet_breakdown") {
                CodexGroupedCard(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(
                        "Spending by wallet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = CasheroTheme.colors.textPrimary,
                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                    )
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

        item(key = "insights_ask_intel") {
            CodexSoftButton(
                text = "Why did my spending increase?",
                icon = Icons.Rounded.AutoAwesome,
                onClick = {
                    onAskIntelPrompt(
                        "Why did my spending change in ${MoneyUtils.monthLabel(monthKey)}? Highlight the biggest drivers and one practical adjustment."
                    )
                },
            )
        }

        item(key = "export_card") {
            CodexSoftButton(
                text = "Export monthly PDF report",
                icon = Icons.Rounded.PictureAsPdf,
                onClick = onExportMonthlyPdf,
            )
        }
    }
}

@Composable
private fun CompareTab(
    state: CasheroUiState,
    onAskIntelPrompt: (String) -> Unit,
) {
    val currency = state.settings.currency
    val hidden = LocalPrivacyMode.current
    val monthKey = state.activeMonthKey
    val prevKey = MoneyUtils.offsetMonthKey(monthKey, -1)
    val currentMonthKey = remember { MoneyUtils.currentMonthKey() }
    val (y, zm) = remember(monthKey) { MoneyUtils.parseMonthKey(monthKey) }
    val (py, pzm) = remember(prevKey) { MoneyUtils.parseMonthKey(prevKey) }
    val maxDayCurr = remember(y, zm) { YearMonth.of(y, zm + 1).lengthOfMonth() }
    val maxDayPrev = remember(py, pzm) { YearMonth.of(py, pzm + 1).lengthOfMonth() }
    val cutoffDay = remember(monthKey, currentMonthKey, maxDayCurr) {
        if (monthKey == currentMonthKey) LocalDate.now().dayOfMonth.coerceAtLeast(1) else maxDayCurr
    }
    val prevCutoff = minOf(cutoffDay, maxDayPrev)

    // Equal date-range comparison matching Codex page 43
    val currExps = remember(state.workspace, monthKey, cutoffDay) {
        FinanceEngine.monthExpenses(state.workspace, monthKey).filter { exp ->
            val d = exp.date.takeLast(2).toIntOrNull() ?: 1
            d <= cutoffDay
        }
    }
    val prevExps = remember(state.workspace, prevKey, prevCutoff) {
        FinanceEngine.monthExpenses(state.workspace, prevKey).filter { exp ->
            val d = exp.date.takeLast(2).toIntOrNull() ?: 1
            d <= prevCutoff
        }
    }
    val currTotal = remember(currExps) { currExps.sumOf { it.amountMinor } }
    val prevTotal = remember(prevExps) { prevExps.sumOf { it.amountMinor } }
    val delta = currTotal - prevTotal
    val currShort = MoneyUtils.monthShortName(zm)
    val prevShort = MoneyUtils.monthShortName(pzm)
    val rangeLabel = "1-$cutoffDay $currShort vs 1-$prevCutoff $prevShort"
    val changeLabel = when {
        prevTotal == 0L && currTotal == 0L -> "No change"
        prevTotal == 0L -> "New spend"
        else -> {
            val pct = ((delta.toDouble() / prevTotal.toDouble()) * 100.0).roundToInt()
            if (pct >= 0) "+$pct%" else "$pct%"
        }
    }

    val categoryDeltas = remember(currExps, prevExps) {
        ExpenseCategory.entries.mapNotNull { cat ->
            val c = currExps.filter { it.category == cat.label }.sumOf { it.amountMinor }
            val p = prevExps.filter { it.category == cat.label }.sumOf { it.amountMinor }
            if (c > 0L || p > 0L) Triple(cat, c, p) else null
        }.sortedByDescending { abs(it.second - it.third) }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        item(key = "compare_hero") {
            CodexHeroCard(
                eyebrow = "Spending change",
                primaryValue = changeLabel,
                subtitle = rangeLabel,
                leftLabel = "$prevShort (1-$prevCutoff)",
                leftValue = MoneyUtils.formatOrMask(prevTotal, currency, hidden),
                rightLabel = "$currShort (1-$cutoffDay)",
                rightValue = MoneyUtils.formatOrMask(currTotal, currency, hidden),
            )
        }

        item(key = "compare_chart") {
            CodexGroupedCard {
                CodexBarChart(
                    items = listOf(
                        CodexBarItem(
                            label = "1-$prevCutoff $prevShort",
                            value = prevTotal.toFloat(),
                            valueLabel = MoneyUtils.formatOrMask(prevTotal, currency, hidden),
                        ),
                        CodexBarItem(
                            label = "1-$cutoffDay $currShort",
                            value = currTotal.toFloat(),
                            valueLabel = MoneyUtils.formatOrMask(currTotal, currency, hidden),
                        ),
                    ),
                    height = 156.dp,
                    highlightLast = true,
                )
            }
        }

        item(key = "compare_ask_intel") {
            CodexSoftButton(
                text = "Explain this comparison",
                icon = Icons.Rounded.AutoAwesome,
                onClick = {
                    onAskIntelPrompt(
                        "Compare my spending for $rangeLabel ($changeLabel) and explain which categories drove the shift."
                    )
                },
            )
        }

        item(key = "compare_hint") {
            CodexHintBox(
                text = "Comparing the same day range avoids misleading dips when the current month is still in progress.",
            )
        }

        if (categoryDeltas.isNotEmpty()) {
            item(key = "compare_categories") {
                CodexGroupedCard(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    categoryDeltas.forEachIndexed { idx, (cat, curr, prev) ->
                        val diff = curr - prev
                        val pctText = when {
                            prev == 0L -> "New"
                            else -> {
                                val pct = ((diff.toDouble() / prev.toDouble()) * 100.0).roundToInt()
                                if (pct >= 0) "+$pct%" else "$pct%"
                            }
                        }
                        CodexLineRow(
                            icon = cat.icon,
                            title = cat.label,
                            subtitle = "${MoneyUtils.shortOrMask(prev, currency, hidden)} to ${MoneyUtils.shortOrMask(curr, currency, hidden)}",
                            trailingText = pctText,
                            trailingColor = if (diff > 0L) CasheroTheme.colors.red else CasheroTheme.colors.green,
                            badgeTone = CodexBadgeTone.forIndex(idx),
                            showDividerBelow = idx < categoryDeltas.lastIndex,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryTab(state: CasheroUiState) {
    val currency = state.settings.currency
    val hidden = LocalPrivacyMode.current
    val monthKey = state.activeMonthKey
    val monthExps = remember(state.workspace, monthKey) { FinanceEngine.monthExpenses(state.workspace, monthKey) }
    val income = remember(state.workspace, monthKey) { FinanceEngine.monthIncomeMinor(state.workspace, monthKey) }
    val spent = remember(monthExps) { monthExps.sumOf { it.amountMinor } }
    val net = income - spent
    val savingsRateText = if (income > 0L) "${((net.toDouble() / income.toDouble()) * 100.0).roundToInt()}%" else "Needs income"
    val health = remember(monthExps, income) { FinanceEngine.computeFinancialHealthResult(monthExps, income) }
    var expandHealth by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        item(key = "summary_hero") {
            CodexHeroCard(
                eyebrow = "Net cash flow",
                primaryValue = MoneyUtils.formatOrMask(net, currency, hidden),
                subtitle = MoneyUtils.monthLabel(monthKey),
                leftLabel = "Income",
                leftValue = MoneyUtils.formatOrMask(income, currency, hidden),
                rightLabel = "Expenses",
                rightValue = MoneyUtils.formatOrMask(spent, currency, hidden),
            )
        }

        item(key = "summary_rows") {
            CodexGroupedCard(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                CodexLineRow(
                    icon = Icons.Rounded.TrendingUp,
                    title = "Income",
                    trailingText = MoneyUtils.formatOrMask(income, currency, hidden),
                    trailingColor = CasheroTheme.colors.green,
                    badgeTone = CodexBadgeTone.MINT,
                    showDividerBelow = true,
                )
                CodexLineRow(
                    icon = Icons.Rounded.TrendingDown,
                    title = "Expenses",
                    trailingText = MoneyUtils.formatOrMask(spent, currency, hidden),
                    badgeTone = CodexBadgeTone.PEACH,
                    showDividerBelow = true,
                )
                CodexLineRow(
                    icon = Icons.Rounded.CalendarMonth,
                    title = "Savings rate",
                    trailingText = savingsRateText,
                    badgeTone = CodexBadgeTone.LAVENDER,
                    showDividerBelow = true,
                )
                CodexLineRow(
                    icon = Icons.Rounded.Favorite,
                    title = "Financial health",
                    subtitle = health.label,
                    trailingText = health.score?.let { "$it/100" } ?: "Add income",
                    badgeTone = CodexBadgeTone.MINT,
                    showChevron = true,
                    onClick = { expandHealth = !expandHealth },
                )
                AnimatedVisibility(visible = expandHealth) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HorizontalDivider(color = CasheroTheme.colors.border)
                        if (health.score == null) {
                            CodexHintBox(
                                text = "Add at least one income entry for this month to calculate a health score.",
                                isWarning = true,
                            )
                        } else {
                            CodexHintBox(
                                text = "Health reflects your savings ratio and spending spread across ${monthExps.size} transaction(s).",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YearlyTab(state: CasheroUiState, onSelectYear: (Int) -> Unit) {
    val currency = state.settings.currency
    val hidden = LocalPrivacyMode.current
    val year = state.activeYear
    val years = remember {
        val current = LocalDate.now().year
        listOf(current, current - 1, current - 2)
    }
    val monthlyRows = remember(state.workspace, year) {
        (0 until 12).map { m ->
            val mk = MoneyUtils.formatMonthKey(year, m)
            val inc = FinanceEngine.monthIncomeMinor(state.workspace, mk)
            val exp = FinanceEngine.monthExpenses(state.workspace, mk).sumOf { it.amountMinor }
            Triple(m, inc, exp)
        }
    }
    val yearIncome = monthlyRows.sumOf { it.second }
    val yearSpent = monthlyRows.sumOf { it.third }
    val yearNet = yearIncome - yearSpent

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        item(key = "year_pills") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                years.forEach { y ->
                    CodexPillChip(
                        text = y.toString(),
                        selected = y == year,
                        onClick = { onSelectYear(y) },
                    )
                }
            }
        }

        item(key = "year_hero") {
            CodexHeroCard(
                eyebrow = "$year net cash flow",
                primaryValue = MoneyUtils.formatOrMask(yearNet, currency, hidden),
                leftLabel = "Income",
                leftValue = MoneyUtils.shortOrMask(yearIncome, currency, hidden),
                rightLabel = "Expenses",
                rightValue = MoneyUtils.shortOrMask(yearSpent, currency, hidden),
            )
        }

        item(key = "year_chart") {
            CodexGroupedCard {
                Text(
                    "Monthly spending ($year)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CasheroTheme.colors.textPrimary,
                )
                Spacer(Modifier.height(12.dp))
                CodexBarChart(
                    items = monthlyRows.map { (m, _, exp) ->
                        CodexBarItem(MoneyUtils.monthShortName(m).take(1), exp.toFloat())
                    },
                    height = 128.dp,
                    highlightLast = false,
                )
            }
        }

        item(key = "year_rows") {
            CodexGroupedCard(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                monthlyRows.forEachIndexed { idx, (m, inc, exp) ->
                    CodexLineRow(
                        title = MoneyUtils.monthShortName(m),
                        subtitle = "+${MoneyUtils.shortOrMask(inc, currency, hidden)} · -${MoneyUtils.shortOrMask(exp, currency, hidden)}",
                        trailingText = MoneyUtils.shortOrMask(inc - exp, currency, hidden),
                        trailingColor = if (inc >= exp) CasheroTheme.colors.green else CasheroTheme.colors.red,
                        showDividerBelow = idx < 11,
                    )
                }
            }
        }
    }
}

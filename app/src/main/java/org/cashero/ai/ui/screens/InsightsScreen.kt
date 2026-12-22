package org.cashero.ai.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.EmptyStateView
import org.cashero.ai.ui.components.MonthPillRow
import org.cashero.ai.ui.components.SectionLabel
import org.cashero.ai.ui.components.StatTile
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(
    state: CasheroUiState,
    onSelectMonth: (String) -> Unit,
    onSelectYear: (Int) -> Unit,
    onExportMonthlyPdf: () -> Unit = {},
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Charts", "Compare", "Summary", "Yearly")

    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                MoneyUtils.monthLabel(state.activeMonthKey),
                style = MaterialTheme.typography.titleSmall,
                color = CasheroTheme.colors.textSecondary,
            )
            Button(
                onClick = onExportMonthlyPdf,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("PDF Report")
            }
        }
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = CasheroTheme.colors.bg,
            contentColor = CasheroTheme.colors.accent,
            edgePadding = 16.dp,
            divider = { HorizontalDivider(color = CasheroTheme.colors.border) }
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            title,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
        }

        when (selectedTab) {
            0 -> ChartsTab(state, onSelectMonth)
            1 -> CompareTab(state, onSelectMonth)
            2 -> SummaryTab(state, onSelectMonth)
            3 -> YearlyTab(state, onSelectYear)
        }
    }
}

@Composable
private fun ChartsTab(state: CasheroUiState, onSelectMonth: (String) -> Unit) {
    val currency = state.settings.currency
    val monthKey = state.activeMonthKey
    val monthExps = remember(state.workspace, monthKey) { FinanceEngine.monthExpenses(state.workspace, monthKey) }
    val spentMinor = remember(monthExps) { monthExps.sumOf { it.amountMinor } }
    val byCategory = remember(monthExps) {
        monthExps.groupBy { it.category }
            .map { (name, list) -> ExpenseCategory.fromLabel(name) to list.sumOf { it.amountMinor } }
            .sortedByDescending { it.second }
    }
    val monthOptions = remember { MoneyUtils.recentMonthKeys(6).reversed() }
    val last6Months = remember(state.workspace) {
        MoneyUtils.recentMonthKeys(6).map { mk ->
            Triple(
                mk,
                FinanceEngine.monthIncomeMinor(state.workspace, mk),
                FinanceEngine.monthExpenses(state.workspace, mk).sumOf { it.amountMinor }
            )
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { MonthPillRow(monthOptions, monthKey, onSelectMonth) }

        // Donut Chart
        item {
            CasheroCard {
                SectionLabel("Spending by Category")
                Spacer(Modifier.height(14.dp))
                if (byCategory.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Rounded.PieChart,
                        title = "No spending data yet",
                        subtitle = "Log expenses in ${MoneyUtils.monthLabel(monthKey)} to see the breakdown."
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(150.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.size(144.dp)) {
                                val strokeWidth = 26.dp.toPx()
                                var startAngle = -90f
                                byCategory.forEach { (cat, value) ->
                                    val sweep = if (spentMinor > 0L) (value.toFloat() / spentMinor.toFloat()) * 360f else 0f
                                    drawArc(
                                        color = cat.color,
                                        startAngle = startAngle,
                                        sweepAngle = max(2f, sweep - 2f),
                                        useCenter = false,
                                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
                                        topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                                        size = Size(size.width - strokeWidth, size.height - strokeWidth)
                                    )
                                    startAngle += sweep
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("TOTAL", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
                                Text(
                                    MoneyUtils.formatShort(spentMinor, currency),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = CasheroTheme.colors.textPrimary,
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            byCategory.take(6).forEach { (cat, total) ->
                                val pct = if (spentMinor > 0L) ((total.toDouble() / spentMinor.toDouble()) * 100.0).roundToInt() else 0
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier.size(10.dp).clip(CircleShape).background(cat.color)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            cat.label.substringBefore(" &"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CasheroTheme.colors.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        "$pct%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = CasheroTheme.colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6-Month Income vs Expenses Bar Chart
        item {
            val green = CasheroTheme.colors.green
            val red = CasheroTheme.colors.red
            val gridColor = CasheroTheme.colors.border
            CasheroCard {
                SectionLabel("Income vs Expenses (6 Months)")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LegendDot("Income", green)
                    LegendDot("Expenses", red)
                }
                Spacer(Modifier.height(14.dp))
                val maxVal = max(1L, last6Months.maxOf { max(it.second, it.third) }).toFloat()
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                ) {
                    val chartH = size.height - 8.dp.toPx()
                    drawLine(gridColor, Offset(0f, chartH), Offset(size.width, chartH), strokeWidth = 1.dp.toPx())
                    val groupW = size.width / last6Months.size.toFloat()
                    val barW = groupW * 0.28f
                    last6Months.forEachIndexed { i, (_, income, expense) ->
                        val cx = groupW * i + groupW / 2f
                        val incH = (income.toFloat() / maxVal) * (chartH - 10.dp.toPx())
                        val expH = (expense.toFloat() / maxVal) * (chartH - 10.dp.toPx())
                        drawRoundRect(
                            color = green,
                            topLeft = Offset(cx - barW - 2.dp.toPx(), chartH - incH),
                            size = Size(barW, max(incH, 3.dp.toPx())),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                        drawRoundRect(
                            color = red,
                            topLeft = Offset(cx + 2.dp.toPx(), chartH - expH),
                            size = Size(barW, max(expH, 3.dp.toPx())),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    last6Months.forEach { (mk, _, _) ->
                        val (_, zm) = MoneyUtils.parseMonthKey(mk)
                        Text(
                            text = MoneyUtils.monthShortName(zm),
                            style = MaterialTheme.typography.labelSmall,
                            color = CasheroTheme.colors.textMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Daily Spending Heatmap (Last 12 weeks)
        item {
            val today = LocalDate.now()
            val dailyTotals = remember(state.workspace.expenses) {
                state.workspace.expenses.filter { !it.excludedFromSpending }
                    .groupBy { it.date }
                    .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
            }
            val startDay = today.minusWeeks(11).minusDays(today.dayOfWeek.value.toLong() - 1L)
            val maxDaily = remember(dailyTotals) { max(1L, dailyTotals.values.maxOrNull() ?: 1L).toFloat() }
            val accent = CasheroTheme.colors.accent
            val baseCell = CasheroTheme.colors.cardAlt

            CasheroCard {
                SectionLabel("Daily Spending Heatmap (12 Weeks)")
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (week in 0 until 12) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (dow in 0 until 7) {
                                val day = startDay.plusWeeks(week.toLong()).plusDays(dow.toLong())
                                val amt = dailyTotals[day.toString()] ?: 0L
                                val ratio = amt.toFloat() / maxDaily
                                val cellColor = when {
                                    day.isAfter(today) -> Color.Transparent
                                    amt == 0L -> baseCell
                                    ratio < 0.25f -> accent.copy(alpha = 0.25f)
                                    ratio < 0.50f -> accent.copy(alpha = 0.50f)
                                    ratio < 0.75f -> accent.copy(alpha = 0.75f)
                                    else -> accent
                                }
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(cellColor)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Less", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
                    listOf(baseCell, accent.copy(0.25f), accent.copy(0.5f), accent.copy(0.75f), accent).forEach { c ->
                        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(c))
                    }
                    Text("More", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
                }
            }
        }

        item { Spacer(Modifier.height(104.dp)) }
    }
}

@Composable
private fun CompareTab(state: CasheroUiState, onSelectMonth: (String) -> Unit) {
    val currency = state.settings.currency
    val monthKey = state.activeMonthKey
    val prevKey = MoneyUtils.offsetMonthKey(monthKey, -1)
    val currExps = remember(state.workspace, monthKey) { FinanceEngine.monthExpenses(state.workspace, monthKey) }
    val prevExps = remember(state.workspace, prevKey) { FinanceEngine.monthExpenses(state.workspace, prevKey) }
    val monthOptions = remember { MoneyUtils.recentMonthKeys(6).reversed() }

    val savingsTrend = remember(state.workspace) {
        MoneyUtils.recentMonthKeys(6).map { mk ->
            val inc = FinanceEngine.monthIncomeMinor(state.workspace, mk)
            val exp = FinanceEngine.monthExpenses(state.workspace, mk).sumOf { it.amountMinor }
            val rate = if (inc > 0L) (((inc - exp).toDouble() / inc.toDouble()) * 100.0).coerceIn(-100.0, 100.0) else 0.0
            mk to rate.toFloat()
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { MonthPillRow(monthOptions, monthKey, onSelectMonth) }

        item {
            CasheroCard {
                SectionLabel("${MoneyUtils.monthLabel(monthKey)} vs ${MoneyUtils.monthLabel(prevKey)}")
                Spacer(Modifier.height(12.dp))
                ExpenseCategory.entries.forEachIndexed { idx, cat ->
                    val curr = currExps.filter { it.category == cat.label }.sumOf { it.amountMinor }
                    val prev = prevExps.filter { it.category == cat.label }.sumOf { it.amountMinor }
                    if (curr > 0L || prev > 0L) {
                        val deltaText = when {
                            prev == 0L && curr > 0L -> "NEW"
                            prev > 0L -> {
                                val pct = (((curr - prev).toDouble() / prev.toDouble()) * 100.0).roundToInt()
                                if (pct >= 0) "+$pct%" else "$pct%"
                            }
                            else -> "—"
                        }
                        val deltaColor = if (curr > prev) CasheroTheme.colors.red else CasheroTheme.colors.green
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(cat.icon, contentDescription = null, tint = cat.color, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cat.label, style = MaterialTheme.typography.bodyMedium, color = CasheroTheme.colors.textPrimary)
                                Text(
                                    "${MoneyUtils.formatMinor(prev, currency)} → ${MoneyUtils.formatMinor(curr, currency)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = CasheroTheme.colors.textMuted,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = deltaColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    deltaText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = deltaColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (idx < ExpenseCategory.entries.lastIndex) HorizontalDivider(color = CasheroTheme.colors.border)
                    }
                }
            }
        }

        // Savings Rate Trend Line
        item {
            val lineColor = CasheroTheme.colors.accent
            val gridColor = CasheroTheme.colors.border
            CasheroCard {
                SectionLabel("Savings Rate Trend (6 Months)")
                Spacer(Modifier.height(14.dp))
                Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
                    val midY = size.height / 2f
                    drawLine(gridColor, Offset(0f, midY), Offset(size.width, midY), strokeWidth = 1.dp.toPx())
                    if (savingsTrend.size >= 2) {
                        val path = Path()
                        val stepX = size.width / (savingsTrend.size - 1).toFloat()
                        savingsTrend.forEachIndexed { idx, (_, rate) ->
                            val x = idx * stepX
                            val y = (midY - (rate / 100f) * (size.height * 0.42f)).coerceIn(8f, size.height - 8f)
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            drawCircle(lineColor, radius = 4.dp.toPx(), center = Offset(x, y))
                        }
                        drawPath(path, color = lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    savingsTrend.forEach { (mk, rate) ->
                        val (_, zm) = MoneyUtils.parseMonthKey(mk)
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${rate.roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textPrimary)
                            Text(MoneyUtils.monthShortName(zm), style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(104.dp)) }
    }
}

@Composable
private fun SummaryTab(state: CasheroUiState, onSelectMonth: (String) -> Unit) {
    val currency = state.settings.currency
    val monthKey = state.activeMonthKey
    val monthExps = remember(state.workspace, monthKey) { FinanceEngine.monthExpenses(state.workspace, monthKey) }
    val income = remember(state.workspace, monthKey) { FinanceEngine.monthIncomeMinor(state.workspace, monthKey) }
    val spent = remember(monthExps) { monthExps.sumOf { it.amountMinor } }
    val saved = income - spent
    val avgTx = if (monthExps.isNotEmpty()) spent / monthExps.size else 0L
    val largest = monthExps.maxByOrNull { it.amountMinor }
    val score = FinanceEngine.computeFinancialHealth(monthExps, income)
    val monthOptions = remember { MoneyUtils.recentMonthKeys(6).reversed() }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { MonthPillRow(monthOptions, monthKey, onSelectMonth) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Income", MoneyUtils.formatMinor(income, currency), accentColor = CasheroTheme.colors.green, modifier = Modifier.weight(1f))
                StatTile("Spent", MoneyUtils.formatMinor(spent, currency), accentColor = CasheroTheme.colors.red, modifier = Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Net Saved", MoneyUtils.formatMinor(saved, currency), accentColor = CasheroTheme.colors.accent, modifier = Modifier.weight(1f))
                StatTile("Health Score", "$score / 100", subtitle = FinanceEngine.healthLabel(score), modifier = Modifier.weight(1f))
            }
        }
        item {
            CasheroCard {
                SectionLabel("Key Metrics")
                Spacer(Modifier.height(10.dp))
                SummaryMetricLine("Transactions recorded", "${monthExps.size}")
                SummaryMetricLine("Average transaction", MoneyUtils.formatMinor(avgTx, currency))
                if (largest != null) {
                    SummaryMetricLine(
                        "Largest expense",
                        "${largest.note.ifBlank { largest.category }} (${MoneyUtils.formatMinor(largest.amountMinor, currency)})"
                    )
                }
                if (income > 0L) {
                    val rate = ((saved.toDouble() / income.toDouble()) * 100.0).roundToInt()
                    SummaryMetricLine("Savings rate", "$rate%")
                }
            }
        }
        item { Spacer(Modifier.height(104.dp)) }
    }
}

@Composable
private fun YearlyTab(state: CasheroUiState, onSelectYear: (Int) -> Unit) {
    val currency = state.settings.currency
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
    val yearSaved = yearIncome - yearSpent
    val yearExpenses = remember(state.workspace, year) {
        state.workspace.expenses.filter { !it.excludedFromSpending && it.date.startsWith("$year-") }
    }
    val byCat = remember(yearExpenses) {
        yearExpenses.groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
            .entries.sortedByDescending { it.value }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                years.forEach { y ->
                    val selected = y == year
                    Surface(
                        shape = CircleShape,
                        color = if (selected) CasheroTheme.colors.accent else CasheroTheme.colors.cardAlt,
                        modifier = Modifier.clip(CircleShape).clickable { onSelectYear(y) }
                    ) {
                        Text(
                            y.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else CasheroTheme.colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Year Income", MoneyUtils.formatShort(yearIncome, currency), modifier = Modifier.weight(1f))
                StatTile("Year Spent", MoneyUtils.formatShort(yearSpent, currency), modifier = Modifier.weight(1f))
                StatTile("Net", MoneyUtils.formatShort(yearSaved, currency), modifier = Modifier.weight(1f))
            }
        }
        item {
            CasheroCard {
                SectionLabel("Monthly Breakdown · $year")
                Spacer(Modifier.height(10.dp))
                monthlyRows.forEachIndexed { idx, (m, inc, exp) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(MoneyUtils.monthShortName(m), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(42.dp))
                        Text(
                            "+${MoneyUtils.formatShort(inc, currency)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = CasheroTheme.colors.green,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.End
                        )
                        Text(
                            "-${MoneyUtils.formatShort(exp, currency)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = CasheroTheme.colors.red,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.End
                        )
                        Text(
                            MoneyUtils.formatShort(inc - exp, currency),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.SemiBold,
                            color = if (inc >= exp) CasheroTheme.colors.textPrimary else CasheroTheme.colors.red,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.End
                        )
                    }
                    if (idx < 11) HorizontalDivider(color = CasheroTheme.colors.border)
                }
            }
        }
        if (byCat.isNotEmpty()) {
            item {
                CasheroCard {
                    SectionLabel("Full Year Categories")
                    Spacer(Modifier.height(10.dp))
                    byCat.forEach { (catName, total) ->
                        val cat = ExpenseCategory.fromLabel(catName)
                        val ratio = if (yearSpent > 0L) total.toFloat() / yearSpent.toFloat() else 0f
                        Column(modifier = Modifier.padding(vertical = 5.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(cat.label, style = MaterialTheme.typography.bodySmall)
                                Text(MoneyUtils.formatMinor(total, currency), style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily))
                            }
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { ratio.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                color = cat.color,
                                trackColor = CasheroTheme.colors.cardAlt
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(104.dp)) }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textSecondary)
    }
}

@Composable
private fun SummaryMetricLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = CasheroTheme.colors.textSecondary)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            fontWeight = FontWeight.SemiBold,
            color = CasheroTheme.colors.textPrimary,
            textAlign = TextAlign.End
        )
    }
}

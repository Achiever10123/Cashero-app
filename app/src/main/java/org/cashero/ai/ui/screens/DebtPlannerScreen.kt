package org.cashero.ai.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.DebtAccount
import org.cashero.ai.domain.DebtPayoffItem
import org.cashero.ai.domain.DebtPlannerEngine
import org.cashero.ai.domain.DebtStrategy
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.EmptyStateView
import org.cashero.ai.ui.components.LocalPrivacyMode
import org.cashero.ai.ui.components.SectionLabel
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebtPlannerScreen(
    state: CasheroUiState,
    onSetStrategy: (DebtStrategy) -> Unit,
    onSetExtraPayment: (String) -> Unit,
    onSaveDebt: (
        id: String?,
        name: String,
        category: String,
        originalBalanceInput: String,
        currentBalanceInput: String,
        aprInput: String,
        minPaymentInput: String,
        dueDayInput: String,
        note: String,
    ) -> Unit,
    onLogPayment: (debtId: String, amountInput: String, recordExpense: Boolean) -> Unit,
    onDeleteDebt: (String) -> Unit,
) {
    val colors = CasheroTheme.colors
    val hidden = LocalPrivacyMode.current
    val currency = state.settings.currency
    val curr = SupportedCurrency.fromCode(currency)
    val activeStrategy = DebtStrategy.fromId(state.settings.debtStrategy)
    val extraMinor = state.settings.debtExtraPaymentMinor
    val debts = state.workspace.debts

    var showForm by remember { mutableStateOf(false) }
    var editingDebt by remember { mutableStateOf<DebtAccount?>(null) }
    var payingDebt by remember { mutableStateOf<DebtAccount?>(null) }
    var extraInput by remember(extraMinor, currency) {
        mutableStateOf(if (extraMinor > 0L) MoneyUtils.minorToPlainInput(extraMinor, currency) else "")
    }

    val comparison = remember(debts, activeStrategy, extraMinor) {
        DebtPlannerEngine.compareStrategies(debts, activeStrategy, extraMinor)
    }
    val activePlan = comparison.activePlan
    val paidOffDebts = remember(debts) { debts.filter { it.balanceMinor <= 0L } }
    val debtById = remember(debts) { debts.associateBy { it.id } }

    val presetFactor = 10.0.pow(curr.fractionDigits)
    val extraPresets = remember(currency) {
        when (currency) {
            "JPY" -> listOf(0, 5000, 10000, 25000, 50000)
            "INR", "NGN" -> listOf(0, 1000, 2500, 5000, 10000)
            else -> listOf(0, 50, 100, 250, 500)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Debt Payoff Planner",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Compare Snowball vs Avalanche timelines",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                    )
                }
                Button(
                    onClick = {
                        editingDebt = null
                        showForm = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("btn_add_debt"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Debt")
                }
            }
        }

        if (debts.isEmpty()) {
            item {
                CasheroCard {
                    EmptyStateView(
                        icon = Icons.AutoMirrored.Rounded.TrendingDown,
                        title = "No debts tracked yet",
                        subtitle = "Add credit cards, student loans, or payment plans to generate a side-by-side Snowball and Avalanche payoff timeline with milestones.",
                        actionLabel = "Add First Debt",
                        onAction = {
                            editingDebt = null
                            showForm = true
                        },
                    )
                }
            }
        } else {
            // Hero payoff summary card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.28f)),
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f),
                                        colors.card,
                                    )
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "TOTAL REMAINING DEBT",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Surface(
                                shape = CircleShape,
                                color = colors.accent.copy(alpha = 0.18f),
                            ) {
                                Text(
                                    "${activePlan.progressPercent}% Cleared",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Text(
                            MoneyUtils.formatOrMask(activePlan.totalCurrentMinor, currency, hidden),
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (activePlan.totalCurrentMinor <= 0L) {
                                "All tracked debts are paid off."
                            } else if (activePlan.hitHorizonCap) {
                                "Minimum payments do not cover monthly interest. Raise monthly payment."
                            } else {
                                "Debt-free target: ${DebtPlannerEngine.formatYearMonth(activePlan.debtFreeDate)} (${activePlan.monthsToPayoff} months)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (activePlan.hitHorizonCap) colors.red else colors.textSecondary,
                        )

                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { (activePlan.progressPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(9.dp).clip(CircleShape),
                            color = colors.accent,
                            trackColor = colors.bg.copy(alpha = 0.45f),
                            strokeCap = StrokeCap.Round,
                        )

                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            DebtHeroMetric(
                                label = "Monthly Plan",
                                value = MoneyUtils.shortOrMask(activePlan.totalMonthlyBudgetMinor, currency, hidden),
                                modifier = Modifier.weight(1f),
                            )
                            DebtHeroMetric(
                                label = "Total Interest",
                                value = MoneyUtils.shortOrMask(activePlan.totalInterestMinor, currency, hidden),
                                valueColor = colors.yellow,
                                modifier = Modifier.weight(1f),
                            )
                            DebtHeroMetric(
                                label = "Paid So Far",
                                value = MoneyUtils.shortOrMask(activePlan.totalPaidSoFarMinor, currency, hidden),
                                valueColor = colors.green,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Strategy Toggle & Comparison Banner
            item {
                CasheroCard {
                    SectionLabel("PAYOFF STRATEGY")
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.cardAlt)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        DebtStrategy.entries.forEach { strategy ->
                            val selected = strategy == activeStrategy
                            val bgColor by animateColorAsState(
                                targetValue = if (selected) colors.accent else Color.Transparent,
                                label = "strategy_bg_${strategy.id}",
                            )
                            val fgColor by animateColorAsState(
                                targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else colors.textSecondary,
                                label = "strategy_fg_${strategy.id}",
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bgColor)
                                    .clickable { onSetStrategy(strategy) }
                                    .padding(vertical = 12.dp)
                                    .testTag("strategy_${strategy.id}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    strategy.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = fgColor,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        activeStrategy.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )

                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.accent.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.2f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            val interestDiff = MoneyUtils.formatOrMask(comparison.avalancheInterestSavedMinor, currency, hidden)
                            val message = when {
                                activePlan.totalCurrentMinor <= 0L -> "You have zero remaining debt across all accounts."
                                comparison.avalancheInterestSavedMinor > 0L -> {
                                    "Avalanche saves $interestDiff in interest" +
                                        if (comparison.snowballMonthsDelta > 0) " and finishes ${comparison.snowballMonthsDelta} mo sooner." else " compared to Snowball."
                                }
                                else -> "Both methods cost the same interest on your current debts. Snowball gives the fastest first payoff."
                            }
                            Text(
                                message,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                            )
                        }
                    }
                }
            }

            // Extra Monthly Payment Accelerator
            item {
                CasheroCard {
                    SectionLabel("MONTHLY EXTRA ACCELERATOR")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Roll extra cash each month onto your priority debt to compress your timeline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        extraPresets.forEach { presetMajor ->
                            val presetMinor = (presetMajor * presetFactor).roundToLong()
                            val selected = extraMinor == presetMinor
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val formatted = if (presetMajor == 0) "" else presetMajor.toString()
                                    extraInput = formatted
                                    onSetExtraPayment(formatted)
                                },
                                label = { Text(if (presetMajor == 0) "Min only" else "+${curr.symbol}$presetMajor") },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = extraInput,
                            onValueChange = { extraInput = it },
                            label = { Text("Custom extra (${curr.code}/mo)") },
                            prefix = { Text("${curr.symbol} ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("debt_extra_input"),
                        )
                        Button(
                            onClick = { onSetExtraPayment(extraInput) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("debt_extra_apply_btn"),
                        ) {
                            Text("Apply")
                        }
                    }
                    if (comparison.extraPaymentInterestSavedMinor > 0L || comparison.extraPaymentMonthsSaved > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Saves ${MoneyUtils.formatOrMask(comparison.extraPaymentInterestSavedMinor, currency, hidden)} in interest and ${comparison.extraPaymentMonthsSaved} month(s) vs minimum payments only.",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.green,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // Visual Repayment Timeline Chart
            if (activePlan.totalCurrentMinor > 0L) {
                item {
                    DebtTimelineChartCard(
                        comparison = comparison,
                        currencyCode = currency,
                    )
                }
            }

            // Progress Milestones Timeline
            if (activePlan.milestones.isNotEmpty()) {
                item {
                    DebtMilestonesCard(
                        milestones = activePlan.milestones,
                        progressPercent = activePlan.progressPercent,
                    )
                }
            }

            // Ordered Payoff Schedule with Gantt Bars
            if (activePlan.orderedPayoffs.isNotEmpty()) {
                item {
                    SectionLabel("PAYOFF ORDER (${activeStrategy.label.uppercase()})")
                }
                items(activePlan.orderedPayoffs, key = { it.debtId }) { payoff ->
                    val debt = debtById[payoff.debtId] ?: return@items
                    DebtAccountCard(
                        debt = debt,
                        payoff = payoff,
                        totalMonths = activePlan.monthsToPayoff,
                        currencyCode = currency,
                        hidden = hidden,
                        onLogPayment = { payingDebt = debt },
                        onEdit = {
                            editingDebt = debt
                            showForm = true
                        },
                        onDelete = { onDeleteDebt(debt.id) },
                    )
                }
            }

            // Already paid off accounts
            if (paidOffDebts.isNotEmpty()) {
                item {
                    SectionLabel("PAID OFF (${paidOffDebts.size})")
                }
                items(paidOffDebts, key = { "paid_${it.id}" }) { debt ->
                    CasheroCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Paid off",
                                tint = colors.green,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(debt.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${debt.category} · Original ${MoneyUtils.formatOrMask(debt.originalBalanceMinor, currency, hidden)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted,
                                )
                            }
                            IconButton(onClick = { onDeleteDebt(debt.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete debt", tint = colors.textMuted)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showForm) {
        DebtFormDialog(
            existing = editingDebt,
            currencyCode = currency,
            onDismiss = {
                showForm = false
                editingDebt = null
            },
            onSave = onSaveDebt,
        )
    }

    payingDebt?.let { target ->
        DebtPaymentDialog(
            debt = target,
            currencyCode = currency,
            onDismiss = { payingDebt = null },
            onLogPayment = onLogPayment,
        )
    }
}

@Composable
private fun DebtHeroMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = CasheroTheme.colors.textPrimary,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CasheroTheme.colors.bg.copy(alpha = 0.55f),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = CasheroTheme.colors.textMuted,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DebtAccountCard(
    debt: DebtAccount,
    payoff: DebtPayoffItem,
    totalMonths: Int,
    currencyCode: String,
    hidden: Boolean,
    onLogPayment: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = CasheroTheme.colors
    val startRef = max(debt.originalBalanceMinor, debt.balanceMinor).coerceAtLeast(1L)
    val paidFraction = ((startRef - debt.balanceMinor).toFloat() / startRef.toFloat()).coerceIn(0f, 1f)
    val paidPct = (paidFraction * 100f).roundToInt()
    val priorityColor = if (payoff.orderIndex == 1) colors.accent else colors.teal

    CasheroCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(priorityColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "#${payoff.orderIndex}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = priorityColor,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    debt.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                )
                Text(
                    "${debt.category} · ${String.format(java.util.Locale.US, "%.1f", debt.aprPercent)}% APR · Due day ${debt.dueDayOfMonth}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit ${debt.name}", tint = colors.textSecondary, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${debt.name}", tint = colors.textMuted, modifier = Modifier.size(19.dp))
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column {
                Text(
                    MoneyUtils.formatOrMask(debt.balanceMinor, currencyCode, hidden),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                )
                Text(
                    "$paidPct% paid · Min ${MoneyUtils.shortOrMask(debt.minimumPaymentMinor, currencyCode, hidden)}/mo",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "Est. payoff: ${DebtPlannerEngine.formatYearMonth(payoff.payoffYearMonth)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = priorityColor,
                )
                Text(
                    "Interest: ${MoneyUtils.shortOrMask(payoff.interestPaidMinor, currencyCode, hidden)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        DebtPayoffGanttBar(
            item = payoff,
            totalMonths = totalMonths,
            barColor = priorityColor,
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                if (payoff.orderIndex == 1) "Focus priority now" else "Rollover target #${payoff.orderIndex}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
            )
            Text(
                "Month ${payoff.payoffMonthIndex} of ${max(totalMonths, payoff.payoffMonthIndex)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = colors.textMuted,
            )
        }

        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onLogPayment,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().testTag("btn_pay_debt_${debt.id}"),
        ) {
            Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Log Payment")
        }
    }
}

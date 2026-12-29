package org.cashero.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.DebtAccount
import org.cashero.ai.domain.DebtPayoffItem
import org.cashero.ai.domain.DebtPlannerEngine
import org.cashero.ai.domain.DebtStrategy
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexConfirmDialog
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHeroCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexProgressBar
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.CodexTag
import org.cashero.ai.ui.components.LocalPrivacyMode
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
    onAskIntelPrompt: (String) -> Unit = {},
) {
    val c = CasheroTheme.colors
    val hidden = LocalPrivacyMode.current
    val currency = state.settings.currency
    val curr = SupportedCurrency.fromCode(currency)
    val activeStrategy = DebtStrategy.fromId(state.settings.debtStrategy)
    val extraMinor = state.settings.debtExtraPaymentMinor
    val debts = state.workspace.debts

    var showForm by remember { mutableStateOf(false) }
    var editingDebt by remember { mutableStateOf<DebtAccount?>(null) }
    var payingDebt by remember { mutableStateOf<DebtAccount?>(null) }
    var deleteTarget by remember { mutableStateOf<DebtAccount?>(null) }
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (debts.isEmpty()) {
            item(key = "debt_empty") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CodexArtBanner(icon = Icons.AutoMirrored.Rounded.TrendingDown)
                    Text(
                        text = "No debts tracked yet",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Add credit cards, loans, or payment plans to compare highest rate and smallest balance payoff plans.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    CodexPrimaryButton(
                        text = "Add first debt",
                        icon = Icons.Rounded.Add,
                        onClick = {
                            editingDebt = null
                            showForm = true
                        },
                        modifier = Modifier.testTag("btn_add_debt"),
                    )
                }
            }
        } else {
            item(key = "debt_hero") {
                val activeCount = activePlan.orderedPayoffs.size
                CodexHeroCard(
                    eyebrow = "Remaining across $activeCount account(s)",
                    primaryValue = MoneyUtils.formatOrMask(activePlan.totalCurrentMinor, currency, hidden),
                    subtitle = when {
                        activePlan.totalCurrentMinor <= 0L -> "All tracked debts are paid off"
                        activePlan.hitHorizonCap -> "Minimum payments do not cover monthly interest"
                        else -> "Est. debt-free ${DebtPlannerEngine.formatYearMonth(activePlan.debtFreeDate)} (${activePlan.monthsToPayoff} mo)"
                    },
                    leftLabel = "Monthly plan",
                    leftValue = MoneyUtils.shortOrMask(activePlan.totalMonthlyBudgetMinor, currency, hidden),
                    rightLabel = "Est. interest",
                    rightValue = MoneyUtils.shortOrMask(activePlan.totalInterestMinor, currency, hidden),
                    extraContent = {
                        CodexProgressBar(
                            progress = (activePlan.progressPercent / 100f).coerceIn(0f, 1f),
                            isOverBudget = activePlan.hitHorizonCap,
                        )
                    },
                )
            }

            item(key = "debt_add_action") {
                CodexSoftButton(
                    text = "Add debt account",
                    icon = Icons.Rounded.Add,
                    onClick = {
                        editingDebt = null
                        showForm = true
                    },
                    modifier = Modifier.testTag("btn_add_debt"),
                )
            }

            item(key = "debt_strategy") {
                val strategies = DebtStrategy.entries
                val selectedIdx = strategies.indexOf(activeStrategy).coerceAtLeast(0)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CodexSegmentedControl(
                        options = strategies.map { it.label },
                        selectedIndex = selectedIdx,
                        onSelect = { idx -> onSetStrategy(strategies[idx]) },
                        testTagPrefix = "strategy",
                    )
                    val interestDiff = MoneyUtils.formatOrMask(comparison.avalancheInterestSavedMinor, currency, hidden)
                    val comparisonText = when {
                        activePlan.totalCurrentMinor <= 0L -> "You have zero remaining balance across all tracked accounts."
                        comparison.avalancheInterestSavedMinor > 0L -> {
                            "Highest rate saves $interestDiff in interest" +
                                if (comparison.snowballMonthsDelta > 0) " and finishes ${comparison.snowballMonthsDelta} mo sooner." else " overall."
                        }
                        else -> "Both strategies cost the same interest on your current debts. Smallest balance clears the first account sooner."
                    }
                    CodexHintBox(text = comparisonText)
                }
            }

            item(key = "debt_extra_card") {
                CodexGroupedCard {
                    Text(
                        text = "Extra monthly payment",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Roll extra cash onto your priority account each month.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        extraPresets.forEach { presetMajor ->
                            val presetMinor = (presetMajor * presetFactor).roundToLong()
                            CodexPillChip(
                                text = if (presetMajor == 0) "Min only" else "+${curr.symbol}$presetMajor",
                                selected = extraMinor == presetMinor,
                                onClick = {
                                    val formatted = if (presetMajor == 0) "" else presetMajor.toString()
                                    extraInput = formatted
                                    onSetExtraPayment(formatted)
                                },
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
                            label = { Text("Custom (${curr.code}/mo)") },
                            prefix = { Text("${curr.symbol} ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("debt_extra_input"),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    CodexSoftButton(
                        text = "Apply extra payment",
                        onClick = { onSetExtraPayment(extraInput) },
                        modifier = Modifier.testTag("debt_extra_apply_btn"),
                    )
                    if (comparison.extraPaymentInterestSavedMinor > 0L || comparison.extraPaymentMonthsSaved > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Saves ${MoneyUtils.formatOrMask(comparison.extraPaymentInterestSavedMinor, currency, hidden)} and ${comparison.extraPaymentMonthsSaved} month(s) vs minimums.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.green,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (activePlan.totalCurrentMinor > 0L) {
                item(key = "debt_chart") {
                    DebtTimelineChartCard(
                        comparison = comparison,
                        currencyCode = currency,
                    )
                }
                item(key = "debt_ask_intel") {
                    CodexSoftButton(
                        text = "Explain these repayment options",
                        icon = Icons.Rounded.AutoAwesome,
                        onClick = {
                            onAskIntelPrompt(
                                "Compare my Snowball and Avalanche debt repayment plans, estimated duration, and interest cost, and explain which fits my cash flow better."
                            )
                        },
                        modifier = Modifier.testTag("debt_ask_intel_btn"),
                    )
                }
            }

            if (activePlan.milestones.isNotEmpty()) {
                item(key = "debt_milestones") {
                    DebtMilestonesCard(
                        milestones = activePlan.milestones,
                        progressPercent = activePlan.progressPercent,
                    )
                }
            }

            if (activePlan.orderedPayoffs.isNotEmpty()) {
                item(key = "debt_order_label") {
                    Text(
                        text = "Payoff order (${activeStrategy.label})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                item(key = "debt_order_list") {
                    CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        activePlan.orderedPayoffs.forEachIndexed { idx, payoff ->
                            val debt = debtById[payoff.debtId] ?: return@forEachIndexed
                            DebtOrderedRow(
                                debt = debt,
                                payoff = payoff,
                                totalMonths = activePlan.monthsToPayoff,
                                currencyCode = currency,
                                hidden = hidden,
                                showDividerBelow = idx < activePlan.orderedPayoffs.lastIndex,
                                onPay = { payingDebt = debt },
                                onEdit = {
                                    editingDebt = debt
                                    showForm = true
                                },
                                onDelete = { deleteTarget = debt },
                            )
                        }
                    }
                }
            }

            if (paidOffDebts.isNotEmpty()) {
                item(key = "debt_paid_label") {
                    Text(
                        text = "Paid off (${paidOffDebts.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                item(key = "debt_paid_list") {
                    CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                        paidOffDebts.forEachIndexed { idx, debt ->
                            CodexLineRow(
                                icon = Icons.Rounded.CheckCircle,
                                title = debt.name,
                                subtitle = "${debt.category}, original ${MoneyUtils.formatOrMask(debt.originalBalanceMinor, currency, hidden)}",
                                badgeTone = CodexBadgeTone.MINT,
                                showDividerBelow = idx < paidOffDebts.lastIndex,
                                trailingContent = {
                                    IconButton(onClick = { deleteTarget = debt }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete debt", tint = c.textSecondary)
                                    }
                                },
                            )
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

    deleteTarget?.let { debt ->
        CodexConfirmDialog(
            title = "Delete debt account?",
            message = "Remove \"${debt.name}\" (${MoneyUtils.formatMinor(debt.balanceMinor, currency)}) from your payoff plan?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteDebt(debt.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun DebtOrderedRow(
    debt: DebtAccount,
    payoff: DebtPayoffItem,
    totalMonths: Int,
    currencyCode: String,
    hidden: Boolean,
    showDividerBelow: Boolean,
    onPay: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = CasheroTheme.colors
    val startRef = max(debt.originalBalanceMinor, debt.balanceMinor).coerceAtLeast(1L)
    val paidFraction = ((startRef - debt.balanceMinor).toFloat() / startRef.toFloat()).coerceIn(0f, 1f)
    val paidPct = (paidFraction * 100f).roundToInt()

    Column(modifier = Modifier.padding(vertical = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "${payoff.orderIndex}. ${debt.name}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                    if (payoff.orderIndex == 1) {
                        CodexTag(text = "Next", tint = c.accent)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${String.format(java.util.Locale.US, "%.1f", debt.aprPercent)}% APR, due day ${debt.dueDayOfMonth}, payoff ${DebtPlannerEngine.formatYearMonth(payoff.payoffYearMonth)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            Text(
                MoneyUtils.formatOrMask(debt.balanceMinor, currencyCode, hidden),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontFeatureSettings = "tnum",
                ),
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
            )
        }
        Spacer(Modifier.height(8.dp))
        CodexProgressBar(progress = paidFraction)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "$paidPct% paid, min ${MoneyUtils.shortOrMask(debt.minimumPaymentMinor, currencyCode, hidden)}/mo",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
            )
            Text(
                "Mo ${payoff.payoffMonthIndex}/${max(totalMonths, payoff.payoffMonthIndex)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = c.textSecondary,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CodexSoftButton(
                text = "Pay",
                icon = Icons.Rounded.Payments,
                onClick = onPay,
                modifier = Modifier
                    .weight(1f)
                    .testTag("btn_pay_debt_${debt.id}"),
            )
            IconButton(onClick = onEdit) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit ${debt.name}", tint = c.textSecondary, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${debt.name}", tint = c.textSecondary, modifier = Modifier.size(20.dp))
            }
        }
        if (showDividerBelow) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = c.border, thickness = 1.dp)
        }
    }
}

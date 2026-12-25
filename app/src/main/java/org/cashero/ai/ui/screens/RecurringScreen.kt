package org.cashero.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.RecurringRule
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexConfirmDialog
import org.cashero.ai.ui.components.CodexDestructiveTextButton
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHeroCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.CodexTag
import org.cashero.ai.ui.theme.CasheroTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecurringScreen(
    state: CasheroUiState,
    onAddRecurring: (name: String, amount: String, category: String, frequency: String, dayOfMonth: Int) -> Unit,
    onLogNow: (rule: RecurringRule, forceRepeat: Boolean) -> Unit,
    onDelete: (String) -> Unit,
) {
    val c = CasheroTheme.colors
    val currency = state.settings.currency
    val currentMonthKey = remember { MoneyUtils.currentMonthKey() }
    var showAdd by remember { mutableStateOf(false) }
    var selectedRule by remember { mutableStateOf<RecurringRule?>(null) }
    var deleteTarget by remember { mutableStateOf<RecurringRule?>(null) }

    val monthlyEquivalent = remember(state.workspace.recurring) {
        state.workspace.recurring.sumOf {
            when (it.frequency) {
                "weekly" -> (it.amountMinor * 52L) / 12L
                "yearly" -> it.amountMinor / 12L
                else -> it.amountMinor
            }
        }
    }
    val loggedCount = remember(state.workspace.recurring, currentMonthKey) {
        state.workspace.recurring.count { it.lastLoggedMonthKey == currentMonthKey }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.workspace.recurring.isEmpty()) {
            item(key = "recurring_empty") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CodexArtBanner(icon = Icons.Rounded.Autorenew)
                    Text(
                        text = "No recurring bills yet",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Keep rent, utilities, and subscriptions in one place and record each payment with one tap.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    CodexPrimaryButton(
                        text = "Add bill",
                        icon = Icons.Rounded.Add,
                        onClick = { showAdd = true },
                        modifier = Modifier.testTag("btn_add_recurring"),
                    )
                }
            }
        } else {
            item(key = "recurring_hero") {
                CodexHeroCard(
                    eyebrow = "Estimated monthly total",
                    primaryValue = MoneyUtils.formatMinor(monthlyEquivalent, currency),
                    subtitle = "${state.workspace.recurring.size} active bill(s)",
                    leftLabel = "Logged",
                    leftValue = "$loggedCount this month",
                    rightLabel = "Remaining",
                    rightValue = "${(state.workspace.recurring.size - loggedCount).coerceAtLeast(0)} to record",
                )
            }

            item(key = "recurring_add") {
                CodexSoftButton(
                    text = "Add bill",
                    icon = Icons.Rounded.Add,
                    onClick = { showAdd = true },
                    modifier = Modifier.testTag("btn_add_recurring"),
                )
            }

            item(key = "recurring_list") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    state.workspace.recurring.forEachIndexed { idx, rule ->
                        val loggedThisMonth = rule.lastLoggedMonthKey == currentMonthKey
                        val cat = ExpenseCategory.fromLabel(rule.category)
                        CodexLineRow(
                            icon = cat.icon,
                            title = rule.name,
                            subtitle = "${rule.frequency.replaceFirstChar { it.uppercase() }}, day ${rule.dayOfMonth}",
                            trailingText = MoneyUtils.formatMinor(rule.amountMinor, currency),
                            trailingColor = c.textPrimary,
                            badgeTone = CodexBadgeTone.forIndex(idx),
                            showChevron = true,
                            showDividerBelow = idx < state.workspace.recurring.lastIndex,
                            onClick = { selectedRule = rule },
                            trailingContent = {
                                CodexTag(
                                    text = if (loggedThisMonth) "Logged" else "Due",
                                    tint = if (loggedThisMonth) c.green else c.accent,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    selectedRule?.let { rule ->
        val loggedThisMonth = rule.lastLoggedMonthKey == currentMonthKey
        AlertDialog(
            onDismissRequest = { selectedRule = null },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text(rule.name, fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${MoneyUtils.formatMinor(rule.amountMinor, currency)}, ${rule.frequency}, due day ${rule.dayOfMonth}. Category: ${rule.category}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                    )
                    if (loggedThisMonth) {
                        CodexHintBox(
                            text = "This bill was already logged in ${MoneyUtils.monthLabel(currentMonthKey)}. Recording it again adds a second expense.",
                            isWarning = true,
                            icon = Icons.Rounded.WarningAmber,
                        )
                    } else {
                        CodexHintBox(
                            text = "Recording adds a real expense to your history for ${MoneyUtils.monthLabel(currentMonthKey)}.",
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    CodexPrimaryButton(
                        text = if (loggedThisMonth) "Record again" else "Record bill",
                        onClick = {
                            onLogNow(rule, loggedThisMonth)
                            selectedRule = null
                        },
                    )
                    CodexDestructiveTextButton(
                        text = "Delete recurring bill",
                        onClick = {
                            deleteTarget = rule
                            selectedRule = null
                        },
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { selectedRule = null }) { Text("Close", color = c.textSecondary) }
            },
        )
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(ExpenseCategory.SOFTWARE.label) }
        var frequency by remember { mutableStateOf("monthly") }
        var day by remember { mutableStateOf("1") }
        val amountValid = (MoneyUtils.toMinorUnits(amount, currency) ?: 0L) > 0L
        val canSave = name.isNotBlank() && amountValid

        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("New recurring bill", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Bill name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("monthly", "weekly", "yearly").forEach { freq ->
                            CodexPillChip(
                                text = freq.replaceFirstChar { it.uppercase() },
                                selected = frequency == freq,
                                onClick = { frequency = freq },
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExpenseCategory.entries.take(5).forEach { cat ->
                            CodexPillChip(
                                text = cat.label.substringBefore(" &"),
                                selected = category == cat.label,
                                onClick = { category = cat.label },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = day,
                        onValueChange = { day = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Day of month (1-31)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canSave,
                    onClick = {
                        onAddRecurring(name.trim(), amount, category, frequency, (day.toIntOrNull() ?: 1).coerceIn(1, 31))
                        showAdd = false
                    },
                ) {
                    Text(
                        "Save bill",
                        color = if (canSave) c.accent else c.textMuted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text("Cancel", color = c.textSecondary) }
            },
        )
    }

    deleteTarget?.let { rule ->
        CodexConfirmDialog(
            title = "Delete recurring bill?",
            message = "Remove \"${rule.name}\" from recurring bills? Past logged expenses stay in your history.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDelete(rule.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.RecurringRule
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.CategoryIconBadge
import org.cashero.ai.ui.components.EmptyStateView
import org.cashero.ai.ui.components.StatTile
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecurringScreen(
    state: CasheroUiState,
    onAddRecurring: (name: String, amount: String, category: String, frequency: String, dayOfMonth: Int) -> Unit,
    onLogNow: (RecurringRule) -> Unit,
    onDelete: (String) -> Unit,
) {
    val currency = state.settings.currency
    var showAdd by remember { mutableStateOf(false) }

    val monthlyEquivalent = remember(state.workspace.recurring) {
        state.workspace.recurring.sumOf {
            when (it.frequency) {
                "weekly" -> (it.amountMinor * 52L) / 12L
                "yearly" -> it.amountMinor / 12L
                else -> it.amountMinor
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recurring Expenses", style = MaterialTheme.typography.titleLarge)
                Button(onClick = { showAdd = true }, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        item {
            StatTile(
                label = "Total Recurring / Month",
                value = MoneyUtils.formatMinor(monthlyEquivalent, currency),
                subtitle = "${state.workspace.recurring.size} active subscription(s)",
                accentColor = CasheroTheme.colors.teal,
                icon = Icons.Rounded.Autorenew
            )
        }

        if (state.workspace.recurring.isEmpty()) {
            item {
                CasheroCard {
                    EmptyStateView(
                        icon = Icons.Rounded.Autorenew,
                        title = "No recurring expenses",
                        subtitle = "Track rent, software subscriptions, and fixed bills so nothing sneaks up on you.",
                        actionLabel = "Add Recurring",
                        onAction = { showAdd = true }
                    )
                }
            }
        } else {
            items(state.workspace.recurring, key = { it.id }) { rule ->
                CasheroCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryIconBadge(rule.category, sizeDp = 42)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "${rule.category} · ${rule.frequency.replaceFirstChar { it.uppercase() }} · Day ${rule.dayOfMonth}",
                                style = MaterialTheme.typography.bodySmall,
                                color = CasheroTheme.colors.textMuted
                            )
                        }
                        Text(
                            MoneyUtils.formatMinor(rule.amountMinor, currency),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = CasheroTheme.colors.teal
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onLogNow(rule) }, shape = RoundedCornerShape(10.dp)) {
                            Text("Log Now")
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { onDelete(rule.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete recurring", tint = CasheroTheme.colors.textMuted)
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(ExpenseCategory.SOFTWARE.label) }
        var frequency by remember { mutableStateOf("monthly") }
        var day by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("New Recurring Expense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(amount, { amount = it }, label = { Text("Amount ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("monthly", "weekly", "yearly").forEach { freq ->
                            FilterChip(selected = frequency == freq, onClick = { frequency = freq }, label = { Text(freq.replaceFirstChar { it.uppercase() }) })
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExpenseCategory.entries.take(5).forEach { cat ->
                            FilterChip(selected = category == cat.label, onClick = { category = cat.label }, label = { Text(cat.label.substringBefore(" &")) })
                        }
                    }
                    OutlinedTextField(day, { day = it }, label = { Text("Day of month (1-31)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddRecurring(name, amount, category, frequency, day.toIntOrNull() ?: 1)
                    showAdd = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

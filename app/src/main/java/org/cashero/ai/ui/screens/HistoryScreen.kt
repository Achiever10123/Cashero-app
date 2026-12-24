package org.cashero.ai.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.HistoryFilters
import org.cashero.ai.domain.IntelligenceEngine
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.WalletType
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.EmptyStateView
import org.cashero.ai.ui.components.ExpenseRow
import org.cashero.ai.ui.components.LocalPrivacyMode
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    state: CasheroUiState,
    onUpdateFilters: (HistoryFilters) -> Unit,
    onEditExpense: (Expense) -> Unit = {},
    onDeleteExpense: (String) -> Unit,
    onExportCsv: () -> Unit,
    onImportCsv: () -> Unit,
) {
    val currency = state.settings.currency
    val hidden = LocalPrivacyMode.current
    val filters = state.historyFilters
    var showAdvanced by remember { mutableStateOf(false) }

    val filtered = remember(state.workspace.expenses, filters, currency) {
        IntelligenceEngine.searchAndFilterExpenses(state.workspace.expenses, filters, currency)
    }
    val duplicates = remember(state.workspace.expenses) {
        IntelligenceEngine.detectDuplicates(state.workspace.expenses)
    }
    val totalMinor = remember(filtered) { filtered.sumOf { it.amountMinor } }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // Search & Action Header
        item(key = "history_search_header") {
            CasheroCard(
                modifier = Modifier.padding(bottom = 12.dp),
                contentPadding = PaddingValues(14.dp),
            ) {
                OutlinedTextField(
                    value = filters.query,
                    onValueChange = { onUpdateFilters(filters.copy(query = it)) },
                    label = { Text("Search transactions") },
                    placeholder = { Text("Try \"food last month\" or \"coffee over 5\"") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (filters.query.isNotEmpty()) {
                            IconButton(onClick = { onUpdateFilters(filters.copy(query = "")) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("history_search_input"),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showAdvanced = !showAdvanced }) {
                        Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (showAdvanced) "Hide filters" else "Filters")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onImportCsv,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Import", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onExportCsv,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(
                        modifier = Modifier.padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = filters.category.isEmpty(),
                                onClick = { onUpdateFilters(filters.copy(category = "")) },
                                label = { Text("All") }
                            )
                            ExpenseCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = filters.category == cat.label,
                                    onClick = { onUpdateFilters(filters.copy(category = if (filters.category == cat.label) "" else cat.label)) },
                                    label = { Text(cat.label.substringBefore(" &")) }
                                )
                            }
                        }
                        Text("WALLET", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = filters.wallet.isEmpty(),
                                onClick = { onUpdateFilters(filters.copy(wallet = "")) },
                                label = { Text("All wallets") }
                            )
                            WalletType.entries.forEach { w ->
                                FilterChip(
                                    selected = filters.wallet.equals(w.label, ignoreCase = true),
                                    onClick = { onUpdateFilters(filters.copy(wallet = if (filters.wallet == w.label) "" else w.label)) },
                                    label = { Text(w.label) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = filters.startDate,
                                onValueChange = { onUpdateFilters(filters.copy(startDate = it)) },
                                label = { Text("From date") },
                                placeholder = { Text("YYYY-MM-DD") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = filters.endDate,
                                onValueChange = { onUpdateFilters(filters.copy(endDate = it)) },
                                label = { Text("To date") },
                                placeholder = { Text("YYYY-MM-DD") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = filters.minAmount,
                                onValueChange = { onUpdateFilters(filters.copy(minAmount = it)) },
                                label = { Text("Min amount") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = filters.maxAmount,
                                onValueChange = { onUpdateFilters(filters.copy(maxAmount = it)) },
                                label = { Text("Max amount") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = filters.tags,
                            onValueChange = { onUpdateFilters(filters.copy(tags = it)) },
                            label = { Text("Tags (comma-separated)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(onClick = { onUpdateFilters(HistoryFilters()) }) {
                            Text("Clear all filters")
                        }
                    }
                }
            }
        }

        // Duplicate Warning Banner
        if (duplicates.isNotEmpty()) {
            item(key = "duplicate_warning") {
                CasheroCard(
                    modifier = Modifier.padding(bottom = 12.dp),
                    containerColor = CasheroTheme.colors.yellow.copy(alpha = 0.12f),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = CasheroTheme.colors.yellow,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "${duplicates.size} potential duplicate group(s) detected (same day, amount, category & note). Review items below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.textPrimary,
                        )
                    }
                }
            }
        }

        // Totals Summary Row
        item(key = "history_totals") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${filtered.size} transaction${if (filtered.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = CasheroTheme.colors.textMuted,
                )
                Text(
                    "Total: ${MoneyUtils.formatOrMask(totalMinor, currency, hidden)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = CasheroTheme.colors.red,
                )
            }
        }

        // Transactions List (virtualized per row for buttery 60/120fps scrolling)
        if (filtered.isEmpty()) {
            item(key = "empty_history") {
                CasheroCard {
                    EmptyStateView(
                        icon = Icons.Rounded.History,
                        title = "No matching transactions",
                        subtitle = "Adjust your search or add a new expense with Quick Add.",
                    )
                }
            }
        } else {
            itemsIndexed(
                items = filtered,
                key = { _, expense -> expense.id },
            ) { idx, expense ->
                val isFirst = idx == 0
                val isLast = idx == filtered.lastIndex
                val rowShape = when {
                    isFirst && isLast -> RoundedCornerShape(18.dp)
                    isFirst -> RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                    isLast -> RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp)
                    else -> RoundedCornerShape(0.dp)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = rowShape,
                    color = CasheroTheme.colors.card,
                    border = BorderStroke(
                        width = if (CasheroTheme.colors.isHighContrast) 1.5.dp else 1.dp,
                        color = CasheroTheme.colors.border,
                    ),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)) {
                        ExpenseRow(
                            expense = expense,
                            currency = currency,
                            onClick = { onEditExpense(expense) },
                            onDelete = { onDeleteExpense(expense.id) },
                        )
                        if (!isLast) {
                            HorizontalDivider(color = CasheroTheme.colors.border.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }
}

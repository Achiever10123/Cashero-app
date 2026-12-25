package org.cashero.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.Payout
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexConfirmDialog
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHeroCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.theme.CasheroTheme
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayoutsScreen(
    state: CasheroUiState,
    onSavePayout: (year: Int, zeroMonth: Int, amount: String, note: String) -> Unit,
    onDeletePayout: (String) -> Unit,
) {
    val c = CasheroTheme.colors
    val currency = state.settings.currency
    val now = remember { LocalDate.now() }
    var selectedMonth by remember { mutableIntStateOf(now.monthValue - 1) }
    var yearInput by remember { mutableStateOf(now.year.toString()) }
    var amountInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var monthMenuOpen by remember { mutableStateOf(false) }
    var pendingOverwrite by remember { mutableStateOf<Payout?>(null) }
    var deleteTarget by remember { mutableStateOf<Payout?>(null) }

    val selectedYear = yearInput.toIntOrNull() ?: now.year
    val existingForPeriod = remember(state.workspace.payouts, selectedYear, selectedMonth) {
        state.workspace.payouts.firstOrNull { it.year == selectedYear && it.month == selectedMonth }
    }
    val parsedAmountMinor = MoneyUtils.toMinorUnits(amountInput, currency)
    val canSubmit = parsedAmountMinor != null && parsedAmountMinor > 0L

    val totalYearIncome = remember(state.workspace.payouts, now.year) {
        state.workspace.payouts.filter { it.year == now.year }.sumOf { it.amountMinor }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "payout_hero") {
            CodexHeroCard(
                eyebrow = "Logged income in ${now.year}",
                primaryValue = MoneyUtils.formatMinor(totalYearIncome, currency),
                subtitle = "${state.workspace.payouts.size} payout record(s) total",
            )
        }

        item(key = "payout_form") {
            CodexGroupedCard {
                Text(
                    text = if (existingForPeriod != null) "Update monthly payout" else "Record monthly payout",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExposedDropdownMenuBox(
                        expanded = monthMenuOpen,
                        onExpandedChange = { monthMenuOpen = !monthMenuOpen },
                        modifier = Modifier.weight(1f),
                    ) {
                        OutlinedTextField(
                            value = MoneyUtils.monthShortName(selectedMonth),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Month") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(monthMenuOpen) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(
                            expanded = monthMenuOpen,
                            onDismissRequest = { monthMenuOpen = false },
                        ) {
                            (0 until 12).forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(MoneyUtils.monthShortName(m)) },
                                    onClick = { selectedMonth = m; monthMenuOpen = false },
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = yearInput,
                        onValueChange = { yearInput = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("Year") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (existingForPeriod != null) {
                    Spacer(Modifier.height(10.dp))
                    CodexHintBox(
                        text = "${MoneyUtils.monthShortName(selectedMonth)} $selectedYear already has ${MoneyUtils.formatMinor(existingForPeriod.amountMinor, currency)}. Saving here replaces that month's payout. For extra client payments, add an income entry in Freelancer.",
                        isWarning = true,
                        icon = Icons.Rounded.WarningAmber,
                    )
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("Amount ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Note (optional)") },
                    placeholder = { Text("Salary, client payout") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                CodexPrimaryButton(
                    text = if (existingForPeriod != null) "Update payout" else "Save payout",
                    enabled = canSubmit,
                    onClick = {
                        if (existingForPeriod != null) {
                            pendingOverwrite = existingForPeriod
                        } else {
                            onSavePayout(selectedYear, selectedMonth, amountInput, noteInput)
                            amountInput = ""
                            noteInput = ""
                        }
                    },
                )
            }
        }

        item(key = "payout_history_label") {
            Text(
                text = "Payout history",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        if (state.workspace.payouts.isEmpty()) {
            item(key = "payout_empty") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CodexArtBanner(icon = Icons.Rounded.AccountBalance, height = 132.dp)
                    Text(
                        text = "No payouts logged yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                    Text(
                        text = "Record your monthly income to unlock savings rate and daily targets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }
        } else {
            item(key = "payout_history_list") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    state.workspace.payouts.forEachIndexed { idx, payout ->
                        CodexLineRow(
                            icon = Icons.Rounded.ArrowDownward,
                            title = "${MoneyUtils.monthShortName(payout.month)} ${payout.year}",
                            subtitle = payout.note.ifBlank { "Monthly payout" },
                            trailingText = "+${MoneyUtils.formatMinor(payout.amountMinor, currency)}",
                            trailingColor = c.green,
                            badgeTone = CodexBadgeTone.forIndex(idx),
                            showDividerBelow = idx < state.workspace.payouts.lastIndex,
                            trailingContent = {
                                IconButton(onClick = { deleteTarget = payout }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete payout",
                                        tint = c.textSecondary,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    pendingOverwrite?.let { old ->
        CodexConfirmDialog(
            title = "Replace existing payout?",
            message = "Replace ${MoneyUtils.monthShortName(old.month)} ${old.year} (${MoneyUtils.formatMinor(old.amountMinor, currency)}) with ${parsedAmountMinor?.let { MoneyUtils.formatMinor(it, currency) }.orEmpty()}?",
            confirmLabel = "Update payout",
            onConfirm = {
                onSavePayout(selectedYear, selectedMonth, amountInput, noteInput)
                amountInput = ""
                noteInput = ""
                pendingOverwrite = null
            },
            onDismiss = { pendingOverwrite = null },
        )
    }

    deleteTarget?.let { payout ->
        CodexConfirmDialog(
            title = "Delete payout?",
            message = "Remove the ${MoneyUtils.monthShortName(payout.month)} ${payout.year} payout (${MoneyUtils.formatMinor(payout.amountMinor, currency)})?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeletePayout(payout.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

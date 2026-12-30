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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.MoneyUtils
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
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import java.time.LocalDate

private data class MonthlyStreamEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val amountMinor: Long,
    val year: Int,
    val zeroMonth: Int,
    val sortDate: String,
    val isIncomeRecord: Boolean,
)

private data class MonthlyPayoutGroup(
    val year: Int,
    val zeroMonth: Int,
    val totalMinor: Long,
    val entries: List<MonthlyStreamEntry>,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PayoutsScreen(
    state: CasheroUiState,
    onSavePayout: (year: Int, zeroMonth: Int, amount: String, note: String) -> Unit,
    onDeletePayout: (String) -> Unit,
    onDeleteIncomeRecord: (String) -> Unit = {},
) {
    val c = CasheroTheme.colors
    val currency = state.settings.currency
    val now = remember { LocalDate.now() }
    var selectedMonth by remember { mutableIntStateOf(now.monthValue - 1) }
    var yearInput by remember { mutableStateOf(now.year.toString()) }
    var amountInput by remember { mutableStateOf("") }
    var sourceInput by remember { mutableStateOf("") }
    var monthMenuOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<MonthlyStreamEntry?>(null) }

    val streamNameById = remember(state.workspace.incomeStreams) {
        state.workspace.incomeStreams.associate { it.id to it.name }
    }
    val existingStreamNames = remember(state.workspace.incomeStreams) {
        state.workspace.incomeStreams.map { it.name }.distinct().take(8)
    }

    val allGroups = remember(state.workspace.payouts, state.workspace.incomeRecords, streamNameById) {
        val entries = mutableListOf<MonthlyStreamEntry>()
        state.workspace.payouts.forEach { payout ->
            val monthStr = (payout.month + 1).coerceIn(1, 12).toString().padStart(2, '0')
            entries += MonthlyStreamEntry(
                id = payout.id,
                title = payout.note.ifBlank { "Payout stream" },
                subtitle = "Direct payout · ${MoneyUtils.monthShortName(payout.month)} ${payout.year}",
                amountMinor = payout.amountMinor,
                year = payout.year,
                zeroMonth = payout.month,
                sortDate = "${payout.year}-$monthStr-01",
                isIncomeRecord = false,
            )
        }
        state.workspace.incomeRecords.forEach { inc ->
            val mk = MoneyUtils.expenseMonthKey(inc.date)
            val (y, m) = MoneyUtils.parseMonthKey(mk)
            val streamLabel = inc.incomeStreamId?.let { streamNameById[it] }
                ?.takeIf { it.isNotBlank() }
                ?: inc.description.ifBlank { "Income stream" }
            entries += MonthlyStreamEntry(
                id = inc.id,
                title = streamLabel,
                subtitle = "Income stream · ${inc.date}",
                amountMinor = inc.baseAmountMinor,
                year = y,
                zeroMonth = m,
                sortDate = inc.date,
                isIncomeRecord = true,
            )
        }
        entries
            .groupBy { it.year to it.zeroMonth }
            .map { (period, items) ->
                MonthlyPayoutGroup(
                    year = period.first,
                    zeroMonth = period.second,
                    totalMinor = items.sumOf { it.amountMinor },
                    entries = items.sortedByDescending { it.sortDate },
                )
            }
            .sortedWith(compareByDescending<MonthlyPayoutGroup> { it.year }.thenByDescending { it.zeroMonth })
    }

    val selectedYear = yearInput.toIntOrNull() ?: now.year
    val currentPeriodTotalMinor = remember(allGroups, selectedYear, selectedMonth) {
        allGroups.firstOrNull { it.year == selectedYear && it.zeroMonth == selectedMonth }?.totalMinor ?: 0L
    }
    val parsedAmountMinor = MoneyUtils.toMinorUnits(amountInput, currency)
    val canSubmit = parsedAmountMinor != null && parsedAmountMinor > 0L

    val totalYearIncome = remember(allGroups, now.year) {
        allGroups.filter { it.year == now.year }.sumOf { it.totalMinor }
    }
    val totalYearStreamCount = remember(allGroups, now.year) {
        allGroups.filter { it.year == now.year }.sumOf { it.entries.size }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "payout_hero") {
            CodexHeroCard(
                eyebrow = "Total monthly payouts in ${now.year}",
                primaryValue = MoneyUtils.formatMinor(totalYearIncome, currency),
                subtitle = "$totalYearStreamCount income stream(s) across ${allGroups.count { it.year == now.year }} month(s)",
            )
        }

        item(key = "payout_form") {
            CodexGroupedCard {
                Text(
                    text = "Add payout stream",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Add multiple income streams in the same month; they automatically add up to that month's total payout.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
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

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = sourceInput,
                    onValueChange = { sourceInput = it },
                    label = { Text("Stream / source name") },
                    placeholder = { Text("Upwork, Client Acme, Salary...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payout_source_input"),
                )
                if (existingStreamNames.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        existingStreamNames.forEach { name ->
                            CodexPillChip(
                                text = name,
                                selected = sourceInput.equals(name, ignoreCase = true),
                                onClick = { sourceInput = name },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("Amount ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payout_amount_input"),
                )

                if (currentPeriodTotalMinor > 0L || (parsedAmountMinor != null && parsedAmountMinor > 0L)) {
                    Spacer(Modifier.height(10.dp))
                    val projected = currentPeriodTotalMinor + (parsedAmountMinor ?: 0L)
                    val monthLabel = "${MoneyUtils.monthShortName(selectedMonth)} $selectedYear"
                    CodexHintBox(
                        text = if (parsedAmountMinor != null && parsedAmountMinor > 0L) {
                            "$monthLabel total: ${MoneyUtils.formatMinor(currentPeriodTotalMinor, currency)} -> ${MoneyUtils.formatMinor(projected, currency)} after adding."
                        } else {
                            "$monthLabel currently totals ${MoneyUtils.formatMinor(currentPeriodTotalMinor, currency)}. Any new stream adds to it."
                        },
                    )
                }

                Spacer(Modifier.height(14.dp))
                CodexPrimaryButton(
                    text = "Add to monthly payout",
                    enabled = canSubmit,
                    onClick = {
                        onSavePayout(selectedYear, selectedMonth, amountInput, sourceInput)
                        amountInput = ""
                        sourceInput = ""
                    },
                    modifier = Modifier.testTag("payout_add_button"),
                )
            }
        }

        item(key = "payout_history_label") {
            Text(
                text = "Monthly payout breakdown",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        if (allGroups.isEmpty()) {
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
                        text = "Import a bank statement (PDF, images, CSV, TSV, JSON, OFX, QFX, or XLSX) or add income streams above to calculate each month's payout total.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }
        } else {
            items(allGroups, key = { "grp_${it.year}_${it.zeroMonth}" }) { group ->
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "${MoneyUtils.monthShortName(group.zeroMonth)} ${group.year}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = c.textPrimary,
                            )
                            Text(
                                text = "${group.entries.size} stream(s) combined",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary,
                            )
                        }
                        Text(
                            text = "+${MoneyUtils.formatMinor(group.totalMinor, currency)}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                            ),
                            fontWeight = FontWeight.Bold,
                            color = c.green,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = c.border)
                    group.entries.forEachIndexed { idx, entry ->
                        CodexLineRow(
                            icon = Icons.Rounded.ArrowDownward,
                            title = entry.title,
                            subtitle = entry.subtitle,
                            trailingText = "+${MoneyUtils.formatMinor(entry.amountMinor, currency)}",
                            trailingColor = c.green,
                            badgeTone = CodexBadgeTone.forIndex(idx),
                            showDividerBelow = idx < group.entries.lastIndex,
                            trailingContent = {
                                IconButton(onClick = { deleteTarget = entry }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete income stream",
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

    deleteTarget?.let { entry ->
        CodexConfirmDialog(
            title = "Delete income stream?",
            message = "Remove \"${entry.title}\" (${MoneyUtils.formatMinor(entry.amountMinor, currency)}) from ${MoneyUtils.monthShortName(entry.zeroMonth)} ${entry.year}?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                if (entry.isIncomeRecord) {
                    onDeleteIncomeRecord(entry.id)
                } else {
                    onDeletePayout(entry.id)
                }
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

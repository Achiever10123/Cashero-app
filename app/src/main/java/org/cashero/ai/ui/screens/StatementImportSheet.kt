package org.cashero.ai.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.CreditClassification
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.StatementCreditDraft
import org.cashero.ai.domain.StatementExpenseDraft
import org.cashero.ai.ui.PendingCsvImportState
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.CodexTag
import org.cashero.ai.ui.components.StretchyCheckmark
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StatementImportSheet(
    preview: PendingCsvImportState,
    currencyCode: String,
    currentMonthSpentMinor: Long,
    currentMonthIncomeMinor: Long,
    monthlyBudgetMinor: Long?,
    existingStreamNames: List<String> = emptyList(),
    onToggleExpenseIncluded: (String) -> Unit,
    onUpdateExpenseCategory: (String, String) -> Unit,
    onUpdateCreditClassification: (String, CreditClassification) -> Unit,
    onUpdateCreditSourceName: (String, String) -> Unit = { _, _ -> },
    onAskIntelClassify: (String) -> Unit,
    onRetryFailedChunks: (() -> Unit)? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = CasheroTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tabIndex by remember { mutableIntStateOf(0) }

    val readyDrafts = remember(preview.expenseDrafts) {
        preview.expenseDrafts.filter { !it.isDuplicate }
    }
    val duplicateDrafts = remember(preview.expenseDrafts) {
        preview.expenseDrafts.filter { it.isDuplicate }
    }
    val uncertainCount = remember(preview.expenseDrafts) {
        preview.expenseDrafts.count { it.isUncertainCategory && it.included }
    }

    val selectedExpenses = remember(preview.expenseDrafts) {
        preview.expenseDrafts.filter { it.included }
    }
    val addedExpenseMinor = remember(selectedExpenses) {
        selectedExpenses.sumOf { it.expense.amountMinor }
    }
    val addedIncomeMinor = remember(preview.creditDrafts) {
        preview.creditDrafts.filter { it.classification.countsAsIncome }.sumOf { it.amountMinor }
    }
    val incomeCreditCount = remember(preview.creditDrafts) {
        preview.creditDrafts.count { it.classification.countsAsIncome }
    }
    val projectedSpent = currentMonthSpentMinor + addedExpenseMinor
    val projectedIncome = currentMonthIncomeMinor + addedIncomeMinor
    val projectedRemainingBudget = monthlyBudgetMinor?.takeIf { it > 0L }?.let { it - projectedSpent }

    val tabOptions = listOf(
        "To add (${readyDrafts.size})",
        "Dupes (${duplicateDrafts.size})",
        "Credits (${preview.creditDrafts.size})",
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.bg,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Review statement import",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary,
                        )
                        CodexTag(text = preview.sourceLabel)
                    }
                    Text(
                        text = "${preview.totalParsed} rows found. Review expenses and name credit streams before saving.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close import review", tint = c.textSecondary)
                }
            }

            // Impact preview card
            CodexGroupedCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                Text(
                    text = "Preview impact",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ImpactMetric(
                        label = "New spending",
                        value = "+${MoneyUtils.formatMinor(addedExpenseMinor, currencyCode)}",
                        valueColor = c.red,
                        modifier = Modifier.weight(1f),
                    )
                    ImpactMetric(
                        label = "Added to monthly payout",
                        value = "+${MoneyUtils.formatMinor(addedIncomeMinor, currencyCode)}",
                        valueColor = c.green,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (projectedRemainingBudget != null) {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = c.border)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Projected remaining budget",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                        Text(
                            text = MoneyUtils.formatMinor(projectedRemainingBudget, currencyCode),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                            ),
                            fontWeight = FontWeight.Bold,
                            color = if (projectedRemainingBudget < 0L) c.red else c.accent,
                        )
                    }
                } else if (projectedIncome > 0L) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Projected monthly net: ${MoneyUtils.formatMinor(projectedIncome - projectedSpent, currencyCode)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }

            if (uncertainCount > 0 || preview.creditDrafts.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (uncertainCount > 0) {
                        CodexTag(text = "$uncertainCount uncategorized", tint = c.red)
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = c.cardHigh,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                val sampleItems = preview.expenseDrafts
                                    .filter { it.isUncertainCategory }
                                    .take(5)
                                    .joinToString("; ") { "${it.expense.note.ifBlank { "item" }} (${MoneyUtils.formatMinor(it.expense.amountMinor, currencyCode)})" }
                                val sampleCredits = preview.creditDrafts
                                    .take(5)
                                    .joinToString("; ") { "${it.description} (${MoneyUtils.formatMinor(it.amountMinor, currencyCode)})" }
                                val prompt = buildString {
                                    append("Help me classify these bank statement transactions. ")
                                    if (sampleItems.isNotBlank()) append("Uncertain expenses: $sampleItems. ")
                                    if (sampleCredits.isNotBlank()) append("Incoming credits: $sampleCredits. ")
                                    append("Suggest whether each credit is salary, freelance income, refund, personal transfer, or repayment.")
                                }
                                onAskIntelClassify(prompt)
                            }
                            .testTag("statement_ask_intel_btn"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Ask AI to classify",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = c.accent,
                            )
                        }
                    }
                }
            }

            if (preview.warningMessage.isNotBlank()) {
                CodexHintBox(
                    text = preview.warningMessage,
                    isWarning = true,
                    icon = Icons.Rounded.WarningAmber,
                )
            }

            if (preview.failedChunkCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CodexHintBox(
                        text = "${preview.failedChunkCount} chunk(s) could not be read. Extracted rows are safe.",
                        isWarning = true,
                        icon = Icons.Rounded.WarningAmber,
                        modifier = Modifier.weight(1f),
                    )
                    if (onRetryFailedChunks != null) {
                        CodexSoftButton(
                            text = "Retry",
                            onClick = onRetryFailedChunks,
                            modifier = Modifier.testTag("statement_retry_failed_chunks_btn"),
                        )
                    }
                }
            }

            if (preview.errorCount > 0 && preview.failedChunkCount == 0) {
                CodexHintBox(
                    text = "${preview.errorCount} row(s) could not be read: ${preview.sampleErrors.firstOrNull().orEmpty()}",
                    isWarning = true,
                    icon = Icons.Rounded.WarningAmber,
                )
            }

            CodexSegmentedControl(
                options = tabOptions,
                selectedIndex = tabIndex,
                onSelect = { tabIndex = it },
                testTagPrefix = "statement_import_tab",
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (tabIndex) {
                    0 -> {
                        if (readyDrafts.isEmpty()) {
                            item(key = "ready_empty") {
                                CodexHintBox(text = "No new expense rows to add.")
                            }
                        } else {
                            items(readyDrafts, key = { it.id }) { item ->
                                StatementExpenseRow(
                                    draft = item,
                                    currencyCode = currencyCode,
                                    onToggleIncluded = { onToggleExpenseIncluded(item.id) },
                                    onChangeCategory = { cat -> onUpdateExpenseCategory(item.id, cat) },
                                )
                            }
                        }
                    }
                    1 -> {
                        if (duplicateDrafts.isEmpty()) {
                            item(key = "dup_empty") {
                                CodexHintBox(text = "No possible duplicate expenses found.")
                            }
                        } else {
                            items(duplicateDrafts, key = { it.id }) { item ->
                                StatementExpenseRow(
                                    draft = item,
                                    currencyCode = currencyCode,
                                    onToggleIncluded = { onToggleExpenseIncluded(item.id) },
                                    onChangeCategory = { cat -> onUpdateExpenseCategory(item.id, cat) },
                                )
                            }
                        }
                    }
                    else -> {
                        if (preview.creditDrafts.isEmpty()) {
                            item(key = "credit_empty") {
                                CodexHintBox(text = "No incoming credit rows were found in this file.")
                            }
                        } else {
                            item(key = "credit_note") {
                                CodexHintBox(
                                    text = "Name each income stream below. Salary and Freelance credits are saved separately and add up to that month's total payout.",
                                )
                            }
                            items(preview.creditDrafts, key = { it.id }) { credit ->
                                StatementCreditItemRow(
                                    draft = credit,
                                    currencyCode = currencyCode,
                                    existingStreamNames = existingStreamNames,
                                    onChangeSourceName = { name -> onUpdateCreditSourceName(credit.id, name) },
                                    onChangeClassification = { cls -> onUpdateCreditClassification(credit.id, cls) },
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CodexSoftButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(0.8f),
                )
                val totalToSave = selectedExpenses.size + incomeCreditCount
                CodexPrimaryButton(
                    text = if (totalToSave > 0) "Import $totalToSave item(s)" else "Nothing selected",
                    icon = Icons.Rounded.CheckCircle,
                    enabled = totalToSave > 0,
                    onClick = onConfirm,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("confirm_csv_import_btn"),
                )
            }
        }
    }
}

@Composable
private fun ImpactMetric(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = CasheroTheme.colors.textSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontFeatureSettings = "tnum",
            ),
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StatementExpenseRow(
    draft: StatementExpenseDraft,
    currencyCode: String,
    onToggleIncluded: () -> Unit,
    onChangeCategory: (String) -> Unit,
) {
    val c = CasheroTheme.colors
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (draft.included) c.card else c.cardAlt,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                draft.isUncertainCategory && draft.included -> c.red.copy(alpha = 0.45f)
                else -> c.border
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StretchyCheckmark(
                checked = draft.included,
                onCheckedChange = { onToggleIncluded() },
                description = "Include ${draft.expense.note.ifBlank { draft.expense.category }}",
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = draft.expense.note.ifBlank { draft.expense.category },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${draft.expense.date} · ${draft.expense.wallet}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                    maxLines = 1,
                )
                Box {
                    Text(
                        text = if (draft.isUncertainCategory) "${draft.expense.category} (tap to review)" else draft.expense.category,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (draft.isUncertainCategory) c.red else c.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { menuOpen = true }
                            .padding(vertical = 4.dp),
                    )
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        ExpenseCategory.entries.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.label) },
                                onClick = {
                                    onChangeCategory(cat.label)
                                    menuOpen = false
                                },
                            )
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = MoneyUtils.formatMinor(draft.expense.amountMinor, currencyCode),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                    ),
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                )
                if (draft.isDuplicate) {
                    Text(
                        text = "Possible dupe",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.red,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatementCreditItemRow(
    draft: StatementCreditDraft,
    currencyCode: String,
    existingStreamNames: List<String>,
    onChangeSourceName: (String) -> Unit,
    onChangeClassification: (CreditClassification) -> Unit,
) {
    val c = CasheroTheme.colors
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = c.card,
        border = BorderStroke(1.dp, if (draft.classification.countsAsIncome) c.green.copy(alpha = 0.4f) else c.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = draft.description,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${draft.date} · ${draft.wallet}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                    )
                }
                Text(
                    text = "+${MoneyUtils.formatMinor(draft.amountMinor, currencyCode)}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                    ),
                    fontWeight = FontWeight.Bold,
                    color = if (draft.classification.countsAsIncome) c.green else c.textSecondary,
                )
            }

            if (draft.classification.countsAsIncome) {
                OutlinedTextField(
                    value = draft.sourceName,
                    onValueChange = onChangeSourceName,
                    label = { Text("Source / stream name") },
                    placeholder = { Text("e.g. Upwork, Acme client, Salary") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("credit_source_name_${draft.id}"),
                )
                if (existingStreamNames.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        existingStreamNames.take(5).forEach { streamName ->
                            CodexPillChip(
                                text = streamName,
                                selected = draft.sourceName.equals(streamName, ignoreCase = true),
                                onClick = { onChangeSourceName(streamName) },
                            )
                        }
                    }
                }
            }

            Box {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (draft.classification.countsAsIncome) c.cardHigh else c.cardAlt,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { menuOpen = true },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val badgeSuffix = if (draft.classification.countsAsIncome) " · adds to payout" else " · excluded"
                        Text(
                            text = "${draft.classification.label}$badgeSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (draft.classification.countsAsIncome) c.accent else c.textSecondary,
                        )
                    }
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    CreditClassification.entries.forEach { option ->
                        val suffix = if (option.countsAsIncome) " (adds to monthly payout)" else " (excluded)"
                        DropdownMenuItem(
                            text = { Text("${option.label}$suffix") },
                            onClick = {
                                onChangeClassification(option)
                                menuOpen = false
                            },
                        )
                    }
                }
            }
        }
    }
}

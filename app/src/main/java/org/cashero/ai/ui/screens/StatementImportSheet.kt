package org.cashero.ai.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.cashero.ai.domain.CreditClassification
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.StatementCreditDraft
import org.cashero.ai.domain.StatementExpenseDraft
import org.cashero.ai.domain.StatementImportAnalyzer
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

private enum class ReviewTab {
    MONEY_OUT,
    MONEY_IN,
    DUPLICATES,
}

private fun friendlySourceLabel(raw: String): String {
    val base = raw.substringBefore(" · ").substringBefore("·").trim()
    val isPartial = raw.contains("(Partial)", ignoreCase = true)
    val cleanBase = base.replace("(Partial)", "", ignoreCase = true).trim()
    val human = when (cleanBase.uppercase()) {
        "PDF" -> "PDF"
        "XLSX" -> "Excel"
        "CSV" -> "CSV"
        "TSV" -> "TSV"
        "TXT" -> "Text"
        "JSON" -> "JSON"
        "OFX" -> "OFX"
        "QFX" -> "QFX"
        "IMAGES" -> "Image"
        else -> cleanBase.ifBlank { "Statement" }
    }
    return if (isPartial) "$human (Partial)" else human
}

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
    onSetExpensesIncluded: (Set<String>, Boolean) -> Unit = { _, _ -> },
    onUpdateExpenseCategory: (String, String) -> Unit,
    onUpdateExpenseDetails: (String, String, Long, String) -> Unit = { _, _, _, _ -> },
    onUpdateCreditClassification: (String, CreditClassification) -> Unit,
    onUpdateCreditSourceName: (String, String) -> Unit = { _, _ -> },
    onSetAllCreditsClassification: (CreditClassification) -> Unit = {},
    onApplyCreditToMatchingSender: (String, CreditClassification, String) -> Unit = { _, _, _ -> },
    onAskIntelClassify: (String) -> Unit,
    onRetryFailedChunks: (() -> Unit)? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = CasheroTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val readyDrafts = remember(preview.expenseDrafts) {
        preview.expenseDrafts.filter { !it.isDuplicate }
    }
    val duplicateDrafts = remember(preview.expenseDrafts) {
        preview.expenseDrafts.filter { it.isDuplicate }
    }
    val uncertainCount = remember(readyDrafts) {
        readyDrafts.count { it.isUncertainCategory && it.included }
    }

    val availableTabs = remember(readyDrafts.size, preview.creditDrafts.size, duplicateDrafts.size) {
        buildList {
            if (readyDrafts.isNotEmpty() || (preview.creditDrafts.isEmpty() && duplicateDrafts.isEmpty())) {
                add(ReviewTab.MONEY_OUT to "Money out (${readyDrafts.size})")
            }
            if (preview.creditDrafts.isNotEmpty()) {
                add(ReviewTab.MONEY_IN to "Money in (${preview.creditDrafts.size})")
            }
            if (duplicateDrafts.isNotEmpty()) {
                add(ReviewTab.DUPLICATES to "Duplicates (${duplicateDrafts.size})")
            }
        }
    }
    var selectedTabIndex by remember(availableTabs.size) { mutableIntStateOf(0) }
    val activeTab = availableTabs.getOrNull(selectedTabIndex)?.first ?: ReviewTab.MONEY_OUT
    var filterNeedsCategory by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var editingExpenseDraft by remember { mutableStateOf<StatementExpenseDraft?>(null) }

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
    val rawDebitsMinor = remember(preview.expenseDrafts) {
        preview.expenseDrafts.sumOf { it.expense.amountMinor }
    }
    val rawCreditsMinor = remember(preview.creditDrafts) {
        preview.creditDrafts.sumOf { it.amountMinor }
    }
    val hasReportedTotals = preview.reportedTotalDebitsMinor != null || preview.reportedTotalCreditsMinor != null
    val totalsMatched = remember(preview.reportedTotalDebitsMinor, preview.reportedTotalCreditsMinor, rawDebitsMinor, rawCreditsMinor) {
        val debitOk = preview.reportedTotalDebitsMinor?.let { abs(it - rawDebitsMinor) <= 100L } ?: true
        val creditOk = preview.reportedTotalCreditsMinor?.let { abs(it - rawCreditsMinor) <= 100L } ?: true
        debitOk && creditOk
    }
    val normalizedQuery = remember(searchQuery) { searchQuery.trim().lowercase() }
    val monthlyPayouts = remember(preview.creditDrafts) {
        StatementImportAnalyzer.computeMonthlyPayoutTotals(preview.creditDrafts)
    }
    val filteredCredits = remember(preview.creditDrafts, normalizedQuery) {
        if (normalizedQuery.isEmpty()) preview.creditDrafts
        else preview.creditDrafts.filter { credit ->
            credit.sourceName.lowercase().contains(normalizedQuery) ||
                credit.description.lowercase().contains(normalizedQuery) ||
                credit.date.contains(normalizedQuery)
        }
    }
    val creditsByMonth = remember(filteredCredits) {
        filteredCredits.groupBy { StatementImportAnalyzer.monthKeyOf(it.date) }
            .entries.sortedByDescending { it.key }
    }
    val senderCounts = remember(preview.creditDrafts) {
        preview.creditDrafts
            .filter { !it.isDuplicate && it.senderKey.isNotBlank() }
            .groupingBy { it.senderKey }
            .eachCount()
    }
    val eligibleCredits = remember(preview.creditDrafts) {
        preview.creditDrafts.filter { !it.isDuplicate && it.pairReason.isBlank() }
    }
    val allEligibleCreditsIncome = remember(eligibleCredits) {
        eligibleCredits.isNotEmpty() && eligibleCredits.all { it.classification.countsAsIncome }
    }

    val projectedSpent = currentMonthSpentMinor + addedExpenseMinor
    val projectedIncome = currentMonthIncomeMinor + addedIncomeMinor
    val projectedRemainingBudget = monthlyBudgetMinor?.takeIf { it > 0L }?.let { it - projectedSpent }

    val displayedReadyDrafts = remember(readyDrafts, filterNeedsCategory, normalizedQuery) {
        readyDrafts.filter { draft ->
            val catOk = !filterNeedsCategory || draft.isUncertainCategory
            val qOk = normalizedQuery.isEmpty() ||
                draft.expense.note.lowercase().contains(normalizedQuery) ||
                draft.expense.category.lowercase().contains(normalizedQuery) ||
                draft.expense.date.contains(normalizedQuery)
            catOk && qOk
        }
    }
    val displayedDuplicateDrafts = remember(duplicateDrafts, normalizedQuery) {
        if (normalizedQuery.isEmpty()) duplicateDrafts
        else duplicateDrafts.filter { draft ->
            draft.expense.note.lowercase().contains(normalizedQuery) ||
                draft.expense.category.lowercase().contains(normalizedQuery) ||
                draft.expense.date.contains(normalizedQuery)
        }
    }
    val activeTabItemCount = when (activeTab) {
        ReviewTab.MONEY_OUT -> readyDrafts.size
        ReviewTab.MONEY_IN -> preview.creditDrafts.size
        ReviewTab.DUPLICATES -> duplicateDrafts.size
    }
    val allReadySelected = remember(readyDrafts) {
        readyDrafts.isNotEmpty() && readyDrafts.all { it.included }
    }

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
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Review statement",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary,
                        )
                        CodexTag(text = friendlySourceLabel(preview.sourceLabel))
                    }
                    Text(
                        text = "Nothing is saved until you tap Save.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close import review",
                        tint = c.textSecondary,
                    )
                }
            }

            // Friendly summary card
            CodexGroupedCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SummaryMetric(
                        label = "Money out",
                        value = if (addedExpenseMinor > 0L) "-${MoneyUtils.formatMinor(addedExpenseMinor, currencyCode)}" else MoneyUtils.formatMinor(0L, currencyCode),
                        subLabel = "${selectedExpenses.size} expense${if (selectedExpenses.size == 1) "" else "s"}",
                        valueColor = c.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    SummaryMetric(
                        label = "Money in",
                        value = if (addedIncomeMinor > 0L) "+${MoneyUtils.formatMinor(addedIncomeMinor, currencyCode)}" else MoneyUtils.formatMinor(0L, currencyCode),
                        subLabel = "$incomeCreditCount deposit${if (incomeCreditCount == 1) "" else "s"}",
                        valueColor = if (addedIncomeMinor > 0L) c.green else c.textSecondary,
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
                            text = "Budget left after saving",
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
                } else if (projectedIncome > 0L && (addedExpenseMinor > 0L || addedIncomeMinor > 0L)) {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = c.border)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Monthly balance after saving",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                        val net = projectedIncome - projectedSpent
                        Text(
                            text = MoneyUtils.formatMinor(net, currencyCode),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                            ),
                            fontWeight = FontWeight.Bold,
                            color = if (net >= 0L) c.green else c.textPrimary,
                        )
                    }
                }
                if (hasReportedTotals) {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = c.border)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.testTag("statement_reconciliation_badge"),
                    ) {
                        Icon(
                            imageVector = if (totalsMatched) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (totalsMatched) c.green else c.yellow,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (totalsMatched) {
                                "Totals matched statement"
                            } else {
                                "Extracted totals differ from statement summary"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (totalsMatched) c.green else c.yellow,
                        )
                    }
                }
            }

            // Quiet note for auto-skipped transfers, refunds, or duplicate deposits
            val smartParts = buildList {
                if (preview.pairedTransferCount > 0) add("${preview.pairedTransferCount} self-transfer pair(s) skipped")
                if (preview.pairedRefundCount > 0) add("${preview.pairedRefundCount} refund(s) matched")
                if (preview.duplicateCreditCount > 0) add("${preview.duplicateCreditCount} duplicate deposit(s) skipped")
            }
            if (smartParts.isNotEmpty()) {
                Text(
                    text = "Smart check: ${smartParts.joinToString(" · ")}.",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                )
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
                        text = "${preview.failedChunkCount} section(s) could not be read. Everything else is ready below.",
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
                    text = "Skipped ${preview.errorCount} unreadable line(s). Everything else is ready to review.",
                )
            }

            if (availableTabs.size > 1) {
                CodexSegmentedControl(
                    options = availableTabs.map { it.second },
                    selectedIndex = selectedTabIndex.coerceIn(0, availableTabs.lastIndex),
                    onSelect = {
                        selectedTabIndex = it
                        if (availableTabs.getOrNull(it)?.first != ReviewTab.MONEY_OUT) {
                            filterNeedsCategory = false
                        }
                    },
                    testTagPrefix = "statement_import_tab",
                )
            }

            if (activeTabItemCount >= 6 || searchQuery.isNotBlank()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search description, category, or date") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = c.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("statement_search_clear_btn"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = c.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("statement_search_input"),
                )
            }

            when (activeTab) {
                ReviewTab.MONEY_OUT -> if (readyDrafts.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (uncertainCount > 0 || filterNeedsCategory) {
                            val label = if (filterNeedsCategory) "Showing needs category" else "Needs category ($uncertainCount)"
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (filterNeedsCategory) c.yellow.copy(alpha = 0.16f) else c.cardAlt,
                                border = BorderStroke(
                                    1.dp,
                                    if (filterNeedsCategory) c.yellow.copy(alpha = 0.55f) else c.border,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { filterNeedsCategory = !filterNeedsCategory }
                                    .testTag("statement_filter_needs_category"),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (filterNeedsCategory) c.yellow else c.textSecondary,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (uncertainCount > 0) {
                            AskAiMiniButton(
                                onClick = {
                                    val sampleItems = readyDrafts
                                        .filter { it.isUncertainCategory }
                                        .take(5)
                                        .joinToString("; ") { "${it.expense.note.ifBlank { "item" }} (${MoneyUtils.formatMinor(it.expense.amountMinor, currencyCode)})" }
                                    onAskIntelClassify("Suggest simple spending categories for these transactions: $sampleItems")
                                },
                            )
                        }
                        TextButton(
                            onClick = {
                                val targetIds = readyDrafts.map { it.id }.toSet()
                                onSetExpensesIncluded(targetIds, !allReadySelected)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("statement_select_all_btn"),
                        ) {
                            Text(
                                text = if (allReadySelected) "Clear" else "Select all",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = c.accent,
                            )
                        }
                    }
                }

                ReviewTab.MONEY_IN -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TextButton(
                                onClick = {
                                    onSetAllCreditsClassification(
                                        if (allEligibleCreditsIncome) CreditClassification.IGNORE
                                        else CreditClassification.FREELANCE_INCOME
                                    )
                                },
                                enabled = eligibleCredits.isNotEmpty(),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("statement_toggle_all_credits_btn"),
                            ) {
                                Text(
                                    text = if (allEligibleCreditsIncome) "Skip all deposits" else "Count all as income",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (eligibleCredits.isNotEmpty()) c.accent else c.textMuted,
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            AskAiMiniButton(
                                onClick = {
                                    val sampleCredits = preview.creditDrafts
                                        .take(5)
                                        .joinToString("; ") { "${it.description} (${MoneyUtils.formatMinor(it.amountMinor, currencyCode)})" }
                                    onAskIntelClassify(
                                        "Help me sort these incoming deposits into salary, freelance income, refund, personal transfer, or repayment: $sampleCredits"
                                    )
                                },
                            )
                        }

                        if (monthlyPayouts.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                monthlyPayouts.forEach { (monthKey, totalMinor) ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = c.cardHigh,
                                        border = BorderStroke(1.dp, c.green.copy(alpha = 0.35f)),
                                    ) {
                                        Text(
                                            text = "${StatementImportAnalyzer.formatMonthLabel(monthKey)}: +${MoneyUtils.formatMinor(totalMinor, currencyCode)}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            fontWeight = FontWeight.SemiBold,
                                            color = c.green,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ReviewTab.DUPLICATES -> {
                    Text(
                        text = "Already skipped to avoid double-counting. Check any item you still want to keep.",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 160.dp, max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (activeTab) {
                    ReviewTab.MONEY_OUT -> {
                        if (displayedReadyDrafts.isEmpty()) {
                            item(key = "ready_empty") {
                                CodexHintBox(
                                    text = when {
                                        normalizedQuery.isNotEmpty() -> "No matching expenses found."
                                        filterNeedsCategory -> "Every transaction has a category now."
                                        else -> "No new expenses to save from this statement."
                                    },
                                )
                            }
                        } else {
                            items(displayedReadyDrafts, key = { it.id }) { item ->
                                StatementExpenseRow(
                                    draft = item,
                                    currencyCode = currencyCode,
                                    onToggleIncluded = { onToggleExpenseIncluded(item.id) },
                                    onChangeCategory = { cat -> onUpdateExpenseCategory(item.id, cat) },
                                    onEditDetails = { editingExpenseDraft = item },
                                )
                            }
                        }
                    }

                    ReviewTab.MONEY_IN -> {
                        if (creditsByMonth.isEmpty() && normalizedQuery.isNotEmpty()) {
                            item(key = "credits_search_empty") {
                                CodexHintBox(text = "No matching deposits found.")
                            }
                        }
                        creditsByMonth.forEach { (monthKey, itemsInMonth) ->
                            val monthIncome = itemsInMonth
                                .filter { it.classification.countsAsIncome }
                                .sumOf { it.amountMinor }
                            item(key = "month_hdr_$monthKey") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp, bottom = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = StatementImportAnalyzer.formatMonthLabel(monthKey),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = c.textSecondary,
                                    )
                                    if (monthIncome > 0L) {
                                        Text(
                                            text = "Payout: +${MoneyUtils.formatMinor(monthIncome, currencyCode)}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            fontWeight = FontWeight.SemiBold,
                                            color = c.green,
                                        )
                                    }
                                }
                            }
                            items(itemsInMonth, key = { it.id }) { credit ->
                                val matchCount = senderCounts[credit.senderKey] ?: 0
                                StatementCreditItemRow(
                                    draft = credit,
                                    currencyCode = currencyCode,
                                    existingStreamNames = existingStreamNames,
                                    matchingSenderCount = matchCount,
                                    onChangeSourceName = { name -> onUpdateCreditSourceName(credit.id, name) },
                                    onChangeClassification = { cls -> onUpdateCreditClassification(credit.id, cls) },
                                    onApplyToAllMatching = {
                                        onApplyCreditToMatchingSender(
                                            credit.senderKey,
                                            credit.classification,
                                            credit.sourceName,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    ReviewTab.DUPLICATES -> {
                        if (displayedDuplicateDrafts.isEmpty() && normalizedQuery.isNotEmpty()) {
                            item(key = "dupes_search_empty") {
                                CodexHintBox(text = "No matching duplicates found.")
                            }
                        } else {
                            items(displayedDuplicateDrafts, key = { it.id }) { item ->
                                StatementExpenseRow(
                                    draft = item,
                                    currencyCode = currencyCode,
                                    onToggleIncluded = { onToggleExpenseIncluded(item.id) },
                                    onChangeCategory = { cat -> onUpdateExpenseCategory(item.id, cat) },
                                    onEditDetails = { editingExpenseDraft = item },
                                )
                            }
                        }
                    }
                }
            }

            val totalToSave = selectedExpenses.size + incomeCreditCount
            val saveLabel = when {
                totalToSave <= 0 -> "Nothing selected"
                selectedExpenses.isNotEmpty() && incomeCreditCount == 0 ->
                    "Save ${selectedExpenses.size} expense${if (selectedExpenses.size == 1) "" else "s"}"
                selectedExpenses.isEmpty() && incomeCreditCount > 0 ->
                    "Save $incomeCreditCount deposit${if (incomeCreditCount == 1) "" else "s"}"
                else -> "Save $totalToSave transactions"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CodexSoftButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(0.75f),
                )
                CodexPrimaryButton(
                    text = saveLabel,
                    icon = Icons.Rounded.CheckCircle,
                    enabled = totalToSave > 0,
                    onClick = onConfirm,
                    modifier = Modifier
                        .weight(1.45f)
                        .testTag("confirm_csv_import_btn"),
                )
            }
        }
    }

    editingExpenseDraft?.let { draft ->
        EditExpenseDraftDialog(
            draft = draft,
            currencyCode = currencyCode,
            onSave = { note, amountMinor, category ->
                onUpdateExpenseDetails(draft.id, note, amountMinor, category)
                editingExpenseDraft = null
            },
            onDismiss = { editingExpenseDraft = null },
        )
    }
}

@Composable
private fun AskAiMiniButton(onClick: () -> Unit) {
    val c = CasheroTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = c.cardHigh,
        border = BorderStroke(1.dp, c.border),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("statement_ask_intel_btn"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "Ask AI",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = c.accent,
            )
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    subLabel: String,
    valueColor: Color,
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
        Text(
            text = subLabel,
            style = MaterialTheme.typography.labelSmall,
            color = CasheroTheme.colors.textMuted,
        )
    }
}

@Composable
private fun StatementExpenseRow(
    draft: StatementExpenseDraft,
    currencyCode: String,
    onToggleIncluded: () -> Unit,
    onChangeCategory: (String) -> Unit,
    onEditDetails: () -> Unit,
) {
    val c = CasheroTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    val showNeedsCategory = draft.isUncertainCategory && draft.included

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (draft.included) c.card else c.cardAlt,
        border = BorderStroke(
            width = 1.dp,
            color = if (showNeedsCategory) c.yellow.copy(alpha = 0.42f) else c.border,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                    color = if (draft.included) c.textPrimary else c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${draft.expense.date} · ${draft.expense.wallet}",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textMuted,
                    maxLines = 1,
                )
                if (draft.pairReason.isNotBlank()) {
                    Text(
                        text = draft.pairReason,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.yellow,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { menuOpen = true }
                            .padding(vertical = 3.dp),
                    ) {
                        Text(
                            text = if (showNeedsCategory) "Needs category" else draft.expense.category,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showNeedsCategory) c.yellow else c.accent,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Change category",
                            tint = if (showNeedsCategory) c.yellow else c.accent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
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
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = MoneyUtils.formatMinor(draft.expense.amountMinor, currencyCode),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                    ),
                    fontWeight = FontWeight.Bold,
                    color = if (draft.included) c.textPrimary else c.textMuted,
                )
                if (draft.isDuplicate) {
                    Text(
                        text = "Already saved?",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.yellow,
                    )
                }
            }
            IconButton(
                onClick = onEditDetails,
                modifier = Modifier.testTag("edit_expense_draft_${draft.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit transaction",
                    tint = c.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun EditExpenseDraftDialog(
    draft: StatementExpenseDraft,
    currencyCode: String,
    onSave: (String, Long, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = CasheroTheme.colors
    var note by remember(draft.id) { mutableStateOf(draft.expense.note) }
    var amountText by remember(draft.id) {
        mutableStateOf(MoneyUtils.minorToPlainInput(draft.expense.amountMinor, currencyCode))
    }
    var category by remember(draft.id) { mutableStateOf(draft.expense.category) }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var amountError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "Edit transaction",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    label = { Text("Description") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_draft_note_input"),
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        amountError = false
                    },
                    label = { Text("Amount ($currencyCode)") },
                    singleLine = true,
                    isError = amountError,
                    supportingText = if (amountError) {
                        { Text("Enter a valid amount greater than 0.") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_draft_amount_input"),
                )
                Box {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.cardAlt,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { categoryMenuOpen = true }
                            .testTag("edit_draft_category_btn"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = category,
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.textPrimary,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = "Choose category",
                                tint = c.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = categoryMenuOpen,
                        onDismissRequest = { categoryMenuOpen = false },
                    ) {
                        ExpenseCategory.entries.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.label) },
                                onClick = {
                                    category = cat.label
                                    categoryMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancel", color = c.textSecondary)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = MoneyUtils.toMinorUnits(amountText, currencyCode)
                    if (parsed == null || parsed <= 0L) {
                        amountError = true
                    } else {
                        onSave(note, parsed, category)
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("edit_draft_save_btn"),
            ) {
                Text("Save", color = c.accent, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatementCreditItemRow(
    draft: StatementCreditDraft,
    currencyCode: String,
    existingStreamNames: List<String>,
    matchingSenderCount: Int,
    onChangeSourceName: (String) -> Unit,
    onChangeClassification: (CreditClassification) -> Unit,
    onApplyToAllMatching: () -> Unit,
) {
    val c = CasheroTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    var editingName by remember(draft.id) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (draft.isDuplicate) c.cardAlt else c.card,
        border = BorderStroke(
            1.dp,
            if (draft.classification.countsAsIncome) c.green.copy(alpha = 0.35f) else c.border,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = draft.sourceName.ifBlank { draft.description },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (draft.isDuplicate) c.textSecondary else c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${draft.date} · ${draft.wallet}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textMuted,
                    )
                    if (draft.isDuplicate) {
                        Text(
                            text = "Already saved?",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.yellow,
                        )
                    } else if (draft.pairReason.isNotBlank()) {
                        Text(
                            text = draft.pairReason,
                            style = MaterialTheme.typography.labelSmall,
                            color = c.yellow,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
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
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val badgeSuffix = if (draft.classification.countsAsIncome) " · Income" else " · Skipped"
                            Text(
                                text = "${draft.classification.label}$badgeSuffix",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (draft.classification.countsAsIncome) c.accent else c.textSecondary,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = "Change deposit type",
                                tint = if (draft.classification.countsAsIncome) c.accent else c.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        CreditClassification.entries.forEach { option ->
                            val suffix = if (option.countsAsIncome) " (count as income)" else " (skip)"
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

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!draft.isDuplicate && matchingSenderCount >= 2) {
                        TextButton(
                            onClick = onApplyToAllMatching,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = "Apply to $matchingSenderCount",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = c.accent,
                            )
                        }
                    }
                    if (draft.classification.countsAsIncome) {
                        TextButton(
                            onClick = { editingName = !editingName },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = if (editingName) Icons.Rounded.ExpandLess else Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = c.textSecondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (editingName) "Done" else "Rename",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = c.textSecondary,
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = draft.classification.countsAsIncome && editingName,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft.sourceName,
                        onValueChange = onChangeSourceName,
                        label = { Text("Source name") },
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
            }
        }
    }
}

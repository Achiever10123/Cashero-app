package org.cashero.ai.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.HistoryFilters
import org.cashero.ai.domain.IntelligenceEngine
import org.cashero.ai.domain.LedgerEntry
import org.cashero.ai.domain.LedgerTypeFilter
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.UnifiedLedger
import org.cashero.ai.domain.WalletType
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.ExpenseRow
import org.cashero.ai.ui.components.IncomeLedgerRow
import org.cashero.ai.ui.components.LocalPrivacyMode
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    state: CasheroUiState,
    onUpdateFilters: (HistoryFilters) -> Unit,
    onEditExpense: (Expense) -> Unit = {},
    onDeleteExpense: (String) -> Unit,
    onExportCsv: () -> Unit,
    onImportCsv: () -> Unit,
    onAddExpense: () -> Unit = {},
) {
    val currency = state.settings.currency
    val hidden = LocalPrivacyMode.current
    val filters = state.historyFilters
    var showFilterSheet by remember { mutableStateOf(false) }
    var showDuplicatesSheet by remember { mutableStateOf(false) }
    var typeFilterIndex by remember { mutableIntStateOf(0) }
    val typeFilter = LedgerTypeFilter.entries[typeFilterIndex]

    val entries = remember(state.workspace, filters, currency, typeFilter) {
        UnifiedLedger.buildEntries(
            workspace = state.workspace,
            currency = currency,
            typeFilter = typeFilter,
            filters = filters,
        )
    }
    val duplicates = remember(state.workspace.expenses) {
        IntelligenceEngine.detectDuplicates(state.workspace.expenses)
    }
    val totalOutMinor = remember(entries) {
        entries.filterIsInstance<LedgerEntry.ExpenseItem>().sumOf { it.amountMinor }
    }
    val totalInMinor = remember(entries) {
        entries.filterIsInstance<LedgerEntry.IncomeItem>().sumOf { it.amountMinor }
    }
    val netMinor = totalInMinor - totalOutMinor
    val hasActiveFilter = filters.category.isNotBlank() ||
        filters.wallet.isNotBlank() ||
        filters.startDate.isNotBlank() ||
        filters.endDate.isNotBlank() ||
        filters.minAmount.isNotBlank() ||
        filters.maxAmount.isNotBlank() ||
        filters.tags.isNotBlank()

    if (showFilterSheet) {
        HistoryFilterSheet(
            filters = filters,
            onUpdateFilters = onUpdateFilters,
            onDismiss = { showFilterSheet = false },
        )
    }

    if (showDuplicatesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDuplicatesSheet = false },
            containerColor = CasheroTheme.colors.bg,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Possible duplicates", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                CodexHintBox(
                    text = "Only entries matching date, amount, category, note, and wallet are grouped together. Review before removing.",
                    isWarning = true,
                )
                if (duplicates.isEmpty()) {
                    CodexGroupedCard {
                        Text(
                            "No duplicate groups found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CasheroTheme.colors.textSecondary,
                        )
                    }
                } else {
                    duplicates.forEachIndexed { gIdx, group ->
                        CodexGroupedCard(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Text(
                                "Group ${gIdx + 1} · ${group.expenses.size} matching entries",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = CasheroTheme.colors.textPrimary,
                            )
                            Spacer(Modifier.height(4.dp))
                            group.expenses.forEachIndexed { idx, exp ->
                                ExpenseRow(
                                    expense = exp,
                                    currency = currency,
                                    badgeIndex = idx,
                                    showDividerBelow = idx < group.expenses.lastIndex,
                                    onClick = {
                                        showDuplicatesSheet = false
                                        onEditExpense(exp)
                                    },
                                    onDelete = { onDeleteExpense(exp.id) },
                                )
                            }
                        }
                    }
                }
                CodexSoftButton(text = "Close", onClick = { showDuplicatesSheet = false })
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        // Search bar
        item(key = "search_bar") {
            OutlinedTextField(
                value = filters.query,
                onValueChange = { onUpdateFilters(filters.copy(query = it)) },
                label = { Text("Search transactions") },
                placeholder = { Text("Merchant, note, or category") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (filters.query.isNotEmpty()) {
                        IconButton(onClick = { onUpdateFilters(filters.copy(query = "")) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_input"),
            )
        }

        // [Filters | Import CSV] row
        item(key = "filter_import_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                CodexPillChip(
                    text = if (filters.category.isNotBlank()) filters.category.substringBefore(" &") else "Filters",
                    selected = hasActiveFilter,
                    icon = Icons.Rounded.FilterList,
                    onClick = { showFilterSheet = true },
                    modifier = Modifier.weight(1f),
                )
                CodexPillChip(
                    text = "Import statement",
                    icon = Icons.Rounded.UploadFile,
                    onClick = onImportCsv,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Active filter quick clear chip
        if (hasActiveFilter) {
            item(key = "clear_filter_chip") {
                val summary = listOfNotNull(
                    filters.category.takeIf { it.isNotBlank() },
                    filters.wallet.takeIf { it.isNotBlank() },
                    filters.startDate.takeIf { it.isNotBlank() }?.let { "From $it" },
                ).joinToString(" · ").ifBlank { "Custom filters" }
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = CasheroTheme.colors.cardHigh,
                    modifier = Modifier
                        .clip(RoundedCornerShape(13.dp))
                        .clickable { onUpdateFilters(HistoryFilters(query = filters.query)) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Clear $summary",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = CasheroTheme.colors.accent,
                        )
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = CasheroTheme.colors.accent, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // All | Expenses | Income mint-pill segment
        item(key = "type_segment") {
            CodexSegmentedControl(
                options = LedgerTypeFilter.entries.map { it.label },
                selectedIndex = typeFilterIndex,
                onSelect = { typeFilterIndex = it },
                testTagPrefix = "history_type",
            )
        }

        // Compact ledger count + net figure
        item(key = "ledger_summary") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${entries.size} ${if (entries.size == 1) "entry" else "entries"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = CasheroTheme.colors.textSecondary,
                )
                val summaryText = when (typeFilter) {
                    LedgerTypeFilter.EXPENSES -> "-${MoneyUtils.formatOrMask(totalOutMinor, currency, hidden)}"
                    LedgerTypeFilter.INCOME -> "+${MoneyUtils.formatOrMask(totalInMinor, currency, hidden)}"
                    LedgerTypeFilter.ALL -> {
                        val sign = if (netMinor >= 0L) "+" else "-"
                        "Net $sign${MoneyUtils.formatOrMask(kotlin.math.abs(netMinor), currency, hidden)}"
                    }
                }
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                    ),
                    fontWeight = FontWeight.Bold,
                    color = when (typeFilter) {
                        LedgerTypeFilter.EXPENSES -> CasheroTheme.colors.textPrimary
                        LedgerTypeFilter.INCOME -> CasheroTheme.colors.green
                        LedgerTypeFilter.ALL -> if (netMinor >= 0L) CasheroTheme.colors.green else CasheroTheme.colors.red
                    },
                )
            }
        }

        // Single grouped hairline card matching Codex #rows
        item(key = "ledger_card") {
            if (entries.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CodexArtBanner(icon = Icons.Rounded.History, height = 132.dp)
                    CodexGroupedCard {
                        Text(
                            text = "No results found",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CasheroTheme.colors.textPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Clear your filters or try a shorter search term.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.textSecondary,
                        )
                    }
                }
            } else {
                CodexGroupedCard(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    entries.forEachIndexed { idx, entry ->
                        val hasNext = idx < entries.lastIndex
                        when (entry) {
                            is LedgerEntry.ExpenseItem -> ExpenseRow(
                                expense = entry.expense,
                                currency = currency,
                                badgeIndex = idx,
                                showDividerBelow = hasNext,
                                onClick = { onEditExpense(entry.expense) },
                            )
                            is LedgerEntry.IncomeItem -> IncomeLedgerRow(
                                entry = entry,
                                currency = currency,
                                showDividerBelow = hasNext,
                            )
                        }
                    }
                }
            }
        }

        // Utility grouped card matching Codex: Possible duplicates + Export expenses CSV
        item(key = "history_utilities") {
            CodexGroupedCard(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                CodexLineRow(
                    icon = Icons.Rounded.WarningAmber,
                    title = "Possible duplicates",
                    subtitle = if (duplicates.isEmpty()) "No matching groups found" else "${duplicates.size} group(s) to compare before deleting",
                    badgeTone = if (duplicates.isNotEmpty()) CodexBadgeTone.PEACH else CodexBadgeTone.MINT,
                    showChevron = true,
                    showDividerBelow = true,
                    onClick = { showDuplicatesSheet = true },
                )
                CodexLineRow(
                    icon = Icons.Rounded.Download,
                    title = "Export expenses",
                    subtitle = "Expenses-only CSV file",
                    badgeTone = CodexBadgeTone.LAVENDER,
                    showChevron = true,
                    onClick = onExportCsv,
                )
            }
        }

        // Bottom Add expense CTA matching Codex
        item(key = "add_expense_cta") {
            CodexPrimaryButton(
                text = "Add expense",
                icon = Icons.Rounded.Add,
                onClick = onAddExpense,
                modifier = Modifier.testTag("history_add_expense_btn"),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HistoryFilterSheet(
    filters: HistoryFilters,
    onUpdateFilters: (HistoryFilters) -> Unit,
    onDismiss: () -> Unit,
) {
    var showMore by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CasheroTheme.colors.bg,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Filter history", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

            CodexGroupedCard(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Text(
                    "Category",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CasheroTheme.colors.textPrimary,
                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                )
                val presets = listOf("", "Food & Dining", "Transport", "Bills & Utilities", "Shopping")
                presets.forEachIndexed { idx, catLabel ->
                    val label = catLabel.ifBlank { "All categories" }
                    val selected = filters.category == catLabel
                    CodexLineRow(
                        icon = Icons.Rounded.Search,
                        title = label,
                        subtitle = if (selected) "Selected" else "Tap to apply",
                        badgeTone = if (selected) CodexBadgeTone.MINT else CodexBadgeTone.forIndex(idx),
                        showDividerBelow = idx < presets.lastIndex,
                        onClick = {
                            onUpdateFilters(filters.copy(category = catLabel))
                            onDismiss()
                        },
                    )
                }
            }

            CodexGroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { showMore = !showMore },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Advanced criteria",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = CasheroTheme.colors.textPrimary,
                    )
                    Icon(
                        if (showMore) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = CasheroTheme.colors.textSecondary,
                    )
                }
                AnimatedVisibility(visible = showMore) {
                    Column(
                        modifier = Modifier.padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = filters.wallet.isEmpty(),
                                onClick = { onUpdateFilters(filters.copy(wallet = "")) },
                                label = { Text("All wallets") },
                            )
                            WalletType.entries.forEach { w ->
                                FilterChip(
                                    selected = filters.wallet.equals(w.label, ignoreCase = true),
                                    onClick = {
                                        onUpdateFilters(filters.copy(wallet = if (filters.wallet == w.label) "" else w.label))
                                    },
                                    label = { Text(w.label) },
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExpenseCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = filters.category == cat.label,
                                    onClick = {
                                        onUpdateFilters(filters.copy(category = if (filters.category == cat.label) "" else cat.label))
                                    },
                                    label = { Text(cat.label.substringBefore(" &")) },
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = filters.startDate,
                                onValueChange = { onUpdateFilters(filters.copy(startDate = it)) },
                                label = { Text("From date") },
                                placeholder = { Text("YYYY-MM-DD") },
                                shape = RoundedCornerShape(13.dp),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = filters.endDate,
                                onValueChange = { onUpdateFilters(filters.copy(endDate = it)) },
                                label = { Text("To date") },
                                placeholder = { Text("YYYY-MM-DD") },
                                shape = RoundedCornerShape(13.dp),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = filters.minAmount,
                                onValueChange = { onUpdateFilters(filters.copy(minAmount = it)) },
                                label = { Text("Min") },
                                shape = RoundedCornerShape(13.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = filters.maxAmount,
                                onValueChange = { onUpdateFilters(filters.copy(maxAmount = it)) },
                                label = { Text("Max") },
                                shape = RoundedCornerShape(13.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedTextField(
                            value = filters.tags,
                            onValueChange = { onUpdateFilters(filters.copy(tags = it)) },
                            label = { Text("Tags") },
                            shape = RoundedCornerShape(13.dp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            CodexSoftButton(
                text = "Clear all filters",
                onClick = {
                    onUpdateFilters(HistoryFilters())
                    onDismiss()
                },
            )
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Done", color = CasheroTheme.colors.accent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

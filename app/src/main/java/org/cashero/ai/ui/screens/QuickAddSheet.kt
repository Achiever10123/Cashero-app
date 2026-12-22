package org.cashero.ai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.IncomeStream
import org.cashero.ai.domain.IntelligenceEngine
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.Project
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.ui.theme.CasheroTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAddSheet(
    currencyCode: String,
    existingExpenses: List<Expense>,
    incomeStreams: List<IncomeStream>,
    projects: List<Project>,
    onDismiss: () -> Unit,
    onAddExpense: (
        amountInput: String,
        category: String,
        date: String,
        note: String,
        tagsRaw: String,
        recurringFrequency: String,
        incomeStreamId: String?,
        projectId: String?,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currency = SupportedCurrency.fromCode(currencyCode)
    var tabIndex by remember { mutableIntStateOf(0) }

    var nlpText by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ExpenseCategory.FOOD.label) }
    var date by remember { mutableStateOf(MoneyUtils.todayIso()) }
    var note by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var recurring by remember { mutableStateOf("") }
    var selectedStreamId by remember { mutableStateOf<String?>(null) }
    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    var projectMenuOpen by remember { mutableStateOf(false) }

    val learnedSuggestion = remember(note, existingExpenses) {
        FinanceEngine.getLearnedCategorySuggestion(existingExpenses, note)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CasheroTheme.colors.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = CasheroTheme.colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Quick Add Expense",
                        style = MaterialTheme.typography.titleLarge,
                        color = CasheroTheme.colors.textPrimary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = CasheroTheme.colors.textMuted)
                }
            }

            Spacer(Modifier.height(8.dp))
            TabRow(
                selectedTabIndex = tabIndex,
                containerColor = CasheroTheme.colors.cardAlt,
                contentColor = CasheroTheme.colors.accent,
            ) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text("Smart Parse") }
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text("Manual Form") }
                )
            }

            Spacer(Modifier.height(16.dp))

            if (tabIndex == 0) {
                OutlinedTextField(
                    value = nlpText,
                    onValueChange = { nlpText = it },
                    label = { Text("Describe your expense") },
                    placeholder = { Text("spent ${currency.symbol}45 on lunch yesterday #work") },
                    modifier = Modifier.fillMaxWidth().testTag("quick_add_nlp_input"),
                    singleLine = true,
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        val parsed = IntelligenceEngine.parseQuickAddNlp(nlpText, currency.code)
                        if (parsed.amountMinor != null) {
                            amount = MoneyUtils.minorToPlainInput(parsed.amountMinor, currency.code)
                        }
                        category = parsed.category
                        note = parsed.note
                        date = parsed.date
                        tags = parsed.tags.joinToString(", ")
                    },
                    enabled = nlpText.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("quick_add_parse_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Parse Entry")
                }
                Spacer(Modifier.height(12.dp))
            }

            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it },
                label = { Text("Amount (${currency.code})") },
                prefix = { Text("${currency.symbol} ") },
                placeholder = { Text("0.00") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("quick_add_amount_input"),
            )

            Spacer(Modifier.height(12.dp))
            Text(
                "CATEGORY",
                style = MaterialTheme.typography.labelSmall,
                color = CasheroTheme.colors.textMuted,
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ExpenseCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat.label,
                        onClick = { category = cat.label },
                        label = { Text(cat.label.substringBefore(" &"), maxLines = 1) },
                        leadingIcon = {
                            Icon(cat.icon, contentDescription = null, tint = cat.color, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (optional)") },
                placeholder = { Text("What was this for?") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("quick_add_note_input"),
            )

            if (learnedSuggestion != null && learnedSuggestion.category != category) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CasheroTheme.colors.accent.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, CasheroTheme.colors.accent.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Based on ${learnedSuggestion.count} similar: ${learnedSuggestion.category}",
                            style = MaterialTheme.typography.bodySmall,
                            color = CasheroTheme.colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { category = learnedSuggestion.category }) {
                            Text("Use")
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags") },
                    placeholder = { Text("work, tax") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            if (tabIndex == 1) {
                Spacer(Modifier.height(10.dp))
                Text("RECURRING", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to "One-time", "monthly" to "Monthly", "weekly" to "Weekly", "yearly" to "Yearly").forEach { (value, label) ->
                        FilterChip(
                            selected = recurring == value,
                            onClick = { recurring = value },
                            label = { Text(label) }
                        )
                    }
                }

                if (projects.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    val activeProjects = projects.filter { !it.archived }
                    val selectedProjName = activeProjects.firstOrNull { it.id == selectedProjectId }?.name ?: "No project"
                    ExposedDropdownMenuBox(
                        expanded = projectMenuOpen,
                        onExpandedChange = { projectMenuOpen = !projectMenuOpen }
                    ) {
                        OutlinedTextField(
                            value = selectedProjName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Link to project (optional)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = projectMenuOpen) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = projectMenuOpen,
                            onDismissRequest = { projectMenuOpen = false }
                        ) {
                            DropdownMenuItem(text = { Text("No project") }, onClick = { selectedProjectId = null; projectMenuOpen = false })
                            activeProjects.forEach { proj ->
                                DropdownMenuItem(text = { Text(proj.name) }, onClick = { selectedProjectId = proj.id; projectMenuOpen = false })
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    onAddExpense(amount, category, date, note, tags, recurring, selectedStreamId, selectedProjectId)
                    onDismiss()
                },
                enabled = amount.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("quick_add_submit_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Add Expense", fontWeight = FontWeight.Bold)
            }
        }
    }
}

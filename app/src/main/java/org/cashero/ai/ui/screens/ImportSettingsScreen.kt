package org.cashero.ai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import org.cashero.ai.domain.ImportHistoryBatch
import org.cashero.ai.domain.SavedSenderRule
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexTag
import org.cashero.ai.ui.theme.CasheroTheme
import java.text.DateFormat
import java.util.Date

@Composable
fun ImportSettingsScreen(
    importHistory: List<ImportHistoryBatch>,
    senderRules: List<SavedSenderRule>,
    onRemoveHistoryBatch: (ImportHistoryBatch) -> Unit,
    onUpdateSenderRule: (String, CreditClassification, String) -> Unit,
    onDeleteSenderRule: (String) -> Unit,
    onClearAllSenderRules: () -> Unit,
) {
    val c = CasheroTheme.colors
    var selectedTab by remember { mutableIntStateOf(0) }
    var batchToRemove by remember { mutableStateOf<ImportHistoryBatch?>(null) }
    var confirmClearRules by remember { mutableStateOf(false) }

    val tabs = remember(importHistory.size, senderRules.size) {
        listOf(
            "Import history (${importHistory.size})",
            "Sender rules (${senderRules.size})",
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "import_settings_tabs") {
            CodexSegmentedControl(
                options = tabs,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                testTagPrefix = "import_settings_tab",
            )
        }

        if (selectedTab == 0) {
            item(key = "history_intro") {
                Text(
                    text = "Each saved statement batch is kept here so you can undo an entire import later without touching other entries.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            if (importHistory.isEmpty()) {
                item(key = "history_empty") {
                    CodexHintBox(
                        text = "No saved statement imports yet. When you save a bank statement, it will appear here.",
                        icon = Icons.Rounded.Description,
                    )
                }
            } else {
                items(importHistory, key = { it.batchId }) { batch ->
                    ImportHistoryBatchRow(
                        batch = batch,
                        onRequestRemove = { batchToRemove = batch },
                    )
                }
            }
        } else {
            item(key = "rules_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Remembered deposit types applied automatically on future imports.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    if (senderRules.isNotEmpty()) {
                        TextButton(
                            onClick = { confirmClearRules = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sender_rules_clear_all_btn"),
                        ) {
                            Text(
                                text = "Clear all",
                                color = c.red,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            if (senderRules.isEmpty()) {
                item(key = "rules_empty") {
                    CodexHintBox(
                        text = "No saved sender rules yet. Classify a deposit during statement review and Cashero will remember it.",
                        icon = Icons.Rounded.FilterList,
                    )
                }
            } else {
                items(senderRules, key = { it.senderKey }) { rule ->
                    SavedSenderRuleRow(
                        rule = rule,
                        onChangeClassification = { cls ->
                            onUpdateSenderRule(rule.senderKey, cls, rule.sourceName)
                        },
                        onDelete = { onDeleteSenderRule(rule.senderKey) },
                    )
                }
            }
        }
    }

    batchToRemove?.let { batch ->
        AlertDialog(
            onDismissRequest = { batchToRemove = null },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Remove this import?", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Text(
                    text = "This removes ${batch.expenseIds.size} expense(s) and ${batch.incomeRecordIds.size} deposit(s) from ${batch.fileName}. Other transactions stay untouched.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { batchToRemove = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancel", color = c.textSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveHistoryBatch(batch)
                        batchToRemove = null
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_remove_import_batch_btn"),
                ) {
                    Text("Remove", color = c.red, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    if (confirmClearRules) {
        AlertDialog(
            onDismissRequest = { confirmClearRules = false },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Clear all sender rules?", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Text(
                    text = "Future statement imports will classify deposits from scratch. Existing saved transactions are not affected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmClearRules = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Cancel", color = c.textSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAllSenderRules()
                        confirmClearRules = false
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_clear_sender_rules_btn"),
                ) {
                    Text("Clear all", color = c.red, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun ImportHistoryBatchRow(
    batch: ImportHistoryBatch,
    onRequestRemove: () -> Unit,
) {
    val c = CasheroTheme.colors
    val formattedDate = remember(batch.savedAtMs) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(batch.savedAtMs))
    }
    val summary = remember(batch.expenseIds.size, batch.incomeRecordIds.size) {
        val exp = batch.expenseIds.size
        val inc = batch.incomeRecordIds.size
        "$exp expense${if (exp == 1) "" else "s"} · $inc deposit${if (inc == 1) "" else "s"}"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.card,
        border = BorderStroke(1.dp, c.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("import_history_row_${batch.batchId}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = batch.fileName.ifBlank { "Statement" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val cleanTag = batch.sourceLabel.substringBefore(" · ").substringBefore("·").trim()
                    if (cleanTag.isNotBlank()) {
                        CodexTag(text = cleanTag)
                    }
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary,
                )
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textMuted,
                )
            }
            TextButton(
                onClick = onRequestRemove,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("remove_import_batch_${batch.batchId}"),
            ) {
                Text(
                    text = "Remove",
                    color = c.red,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun SavedSenderRuleRow(
    rule: SavedSenderRule,
    onChangeClassification: (CreditClassification) -> Unit,
    onDelete: () -> Unit,
) {
    val c = CasheroTheme.colors
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.card,
        border = BorderStroke(1.dp, c.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sender_rule_row_${rule.senderKey}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = rule.sourceName.ifBlank { rule.senderKey },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (rule.sourceName.isNotBlank() && !rule.sourceName.equals(rule.senderKey, ignoreCase = true)) {
                        Text(
                            text = rule.senderKey,
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_sender_rule_${rule.senderKey}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete rule for ${rule.sourceName.ifBlank { rule.senderKey }}",
                        tint = c.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Box {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (rule.classification.countsAsIncome) c.cardHigh else c.cardAlt,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { menuOpen = true }
                        .testTag("sender_rule_type_${rule.senderKey}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val suffix = if (rule.classification.countsAsIncome) " · Income" else " · Skipped"
                        Text(
                            text = "${rule.classification.label}$suffix",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (rule.classification.countsAsIncome) c.accent else c.textSecondary,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Change deposit type",
                            tint = if (rule.classification.countsAsIncome) c.accent else c.textSecondary,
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
        }
    }
}

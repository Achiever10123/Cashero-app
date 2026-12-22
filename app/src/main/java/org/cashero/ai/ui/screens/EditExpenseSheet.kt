package org.cashero.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.domain.WalletType
import org.cashero.ai.ui.theme.CasheroTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditExpenseSheet(
    expense: Expense,
    currencyCode: String,
    onDismiss: () -> Unit,
    onSave: (Expense) -> Unit,
    onDelete: (Expense) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val curr = SupportedCurrency.fromCode(currencyCode)
    var amount by remember(expense.id) { mutableStateOf(MoneyUtils.minorToPlainInput(expense.amountMinor, currencyCode)) }
    var category by remember(expense.id) { mutableStateOf(expense.category) }
    var wallet by remember(expense.id) { mutableStateOf(expense.wallet.ifBlank { "Cash" }) }
    var date by remember(expense.id) { mutableStateOf(expense.date) }
    var note by remember(expense.id) { mutableStateOf(expense.note) }
    var tags by remember(expense.id) { mutableStateOf(expense.tags.joinToString(", ")) }
    var splitParticipants by remember(expense.id) { mutableStateOf(expense.splitParticipants) }
    var splitOwedInput by remember(expense.id) {
        mutableStateOf(if (expense.splitOwedMinor > 0L) MoneyUtils.minorToPlainInput(expense.splitOwedMinor, currencyCode) else "")
    }
    var splitSettled by remember(expense.id) { mutableStateOf(expense.splitSettled) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CasheroTheme.colors.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = CasheroTheme.colors.accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Edit Transaction", style = MaterialTheme.typography.titleLarge, color = CasheroTheme.colors.textPrimary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = CasheroTheme.colors.textMuted)
                }
            }

            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it },
                label = { Text("Amount (${curr.code})") },
                prefix = { Text("${curr.symbol} ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("edit_expense_amount"),
            )

            Text("CATEGORY", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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

            Text("WALLET", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                WalletType.entries.forEach { w ->
                    FilterChip(
                        selected = wallet.equals(w.label, ignoreCase = true),
                        onClick = { wallet = w.label },
                        label = { Text(w.label) },
                        leadingIcon = {
                            Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                    )
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("edit_expense_note"),
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Text("SPLIT / OWED TRACKING (OPTIONAL)", style = MaterialTheme.typography.labelSmall, color = CasheroTheme.colors.textMuted)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = splitParticipants,
                    onValueChange = { splitParticipants = it },
                    label = { Text("Who owes you?") },
                    placeholder = { Text("e.g. Alex, Sam") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = splitOwedInput,
                    onValueChange = { splitOwedInput = it },
                    label = { Text("Owed (${curr.code})") },
                    prefix = { Text("${curr.symbol} ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            val parsedOwed = MoneyUtils.toMinorUnits(splitOwedInput, currencyCode) ?: 0L
            if (parsedOwed > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (splitSettled) CasheroTheme.colors.green else CasheroTheme.colors.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Marked as settled / paid back", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(checked = splitSettled, onCheckedChange = { splitSettled = it })
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        onDelete(expense)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).height(50.dp).testTag("edit_expense_delete_btn"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = CasheroTheme.colors.red, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete", color = CasheroTheme.colors.red)
                }
                Button(
                    onClick = {
                        val updatedMinor = MoneyUtils.toMinorUnits(amount, currencyCode) ?: expense.amountMinor
                        if (updatedMinor <= 0L) return@Button
                        val cleanDate = if (MoneyUtils.isValidIsoDate(date)) date else expense.date
                        val cleanTags = tags.split(Regex("[,;|]"))
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                            .take(20)
                        onSave(
                            expense.copy(
                                amountMinor = updatedMinor,
                                category = ExpenseCategory.fromLabel(category).label,
                                wallet = WalletType.fromLabel(wallet).label,
                                date = cleanDate,
                                note = note.trim(),
                                tags = cleanTags,
                                splitParticipants = splitParticipants.trim().take(200),
                                splitOwedMinor = parsedOwed.coerceAtLeast(0L),
                                splitSettled = if (parsedOwed > 0L) splitSettled else false,
                            )
                        )
                        onDismiss()
                    },
                    enabled = amount.isNotBlank(),
                    modifier = Modifier.weight(1.4f).height(50.dp).testTag("edit_expense_save_btn"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Save Changes", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

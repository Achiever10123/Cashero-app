package org.cashero.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.sp
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.domain.WalletType
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexDatePickerDialog
import org.cashero.ai.ui.components.CodexDestructiveTextButton
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.StretchyCheckmark
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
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
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var wallet by remember(expense.id) { mutableStateOf(expense.wallet.ifBlank { "Cash" }) }
    var walletMenuOpen by remember { mutableStateOf(false) }
    var date by remember(expense.id) { mutableStateOf(expense.date) }
    var note by remember(expense.id) { mutableStateOf(expense.note) }
    var tags by remember(expense.id) { mutableStateOf(expense.tags.joinToString(", ")) }
    var splitParticipants by remember(expense.id) { mutableStateOf(expense.splitParticipants) }
    var splitOwedInput by remember(expense.id) {
        mutableStateOf(if (expense.splitOwedMinor > 0L) MoneyUtils.minorToPlainInput(expense.splitOwedMinor, currencyCode) else "")
    }
    var splitSettled by remember(expense.id) { mutableStateOf(expense.splitSettled) }
    var showDatePicker by remember { mutableStateOf(false) }
    var confirmDeleteScreen by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        CodexDatePickerDialog(
            initialIsoDate = date,
            onDateSelected = { date = it },
            onDismiss = { showDatePicker = false },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CasheroTheme.colors.bg,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (confirmDeleteScreen) "Confirm deletion" else "Edit transaction",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = CasheroTheme.colors.textPrimary,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = CasheroTheme.colors.textSecondary)
                }
            }

            // Dedicated Codex delete confirmation view identifying the exact record
            if (confirmDeleteScreen) {
                CodexArtBanner(icon = Icons.Rounded.DeleteOutline, height = 148.dp)
                CodexGroupedCard(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    CodexLineRow(
                        icon = Icons.Rounded.DeleteOutline,
                        title = expense.note.ifBlank { expense.category },
                        subtitle = "${expense.category} · ${expense.wallet.ifBlank { "Cash" }} · ${expense.date}",
                        trailingText = "-${MoneyUtils.formatMinor(expense.amountMinor, currencyCode)}",
                        trailingColor = CasheroTheme.colors.red,
                        badgeTone = CodexBadgeTone.RED,
                    )
                }
                CodexHintBox(
                    text = "Removing this record updates your monthly totals immediately. You can also tap Undo in the snackbar right after.",
                    isWarning = true,
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CodexPrimaryButton(
                        text = "Remove transaction",
                        isDestructive = true,
                        onClick = {
                            onDelete(expense)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("confirm_delete_expense_btn"),
                    )
                    CodexSoftButton(
                        text = "Keep transaction",
                        onClick = { confirmDeleteScreen = false },
                    )
                }
                return@Column
            }

            CodexGroupedCard {
                Text(
                    text = "Amount (${curr.code})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = CasheroTheme.colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = amount,
                    onValueChange = {
                        amount = it
                        errorMsg = null
                    },
                    prefix = {
                        Text(
                            "${curr.symbol} ",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CasheroTheme.colors.textPrimary,
                        )
                    },
                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 27.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    shape = RoundedCornerShape(13.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_expense_amount"),
                )

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Description") },
                    shape = RoundedCornerShape(13.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_expense_note"),
                )

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    ExposedDropdownMenuBox(
                        expanded = categoryMenuOpen,
                        onExpandedChange = { categoryMenuOpen = !categoryMenuOpen },
                        modifier = Modifier.weight(1f),
                    ) {
                        OutlinedTextField(
                            value = category.substringBefore(" &"),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Category") },
                            shape = RoundedCornerShape(13.dp),
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(categoryMenuOpen) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(categoryMenuOpen, { categoryMenuOpen = false }) {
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
                    ExposedDropdownMenuBox(
                        expanded = walletMenuOpen,
                        onExpandedChange = { walletMenuOpen = !walletMenuOpen },
                        modifier = Modifier.weight(1f),
                    ) {
                        OutlinedTextField(
                            value = wallet,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Wallet") },
                            shape = RoundedCornerShape(13.dp),
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(walletMenuOpen) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(walletMenuOpen, { walletMenuOpen = false }) {
                            WalletType.entries.forEach { w ->
                                DropdownMenuItem(
                                    text = { Text(w.label) },
                                    onClick = {
                                        wallet = w.label
                                        walletMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(13.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(date)
                    }
                    OutlinedTextField(
                        value = tags,
                        onValueChange = { tags = it },
                        label = { Text("Tags") },
                        shape = RoundedCornerShape(13.dp),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            val parsedOwed = MoneyUtils.toMinorUnits(splitOwedInput, currencyCode) ?: 0L
            CodexGroupedCard {
                Text(
                    "Split tracking (optional)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CasheroTheme.colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    OutlinedTextField(
                        value = splitParticipants,
                        onValueChange = { splitParticipants = it },
                        label = { Text("Who owes you") },
                        shape = RoundedCornerShape(13.dp),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = splitOwedInput,
                        onValueChange = { splitOwedInput = it },
                        label = { Text("Owed (${curr.code})") },
                        prefix = { Text("${curr.symbol} ") },
                        shape = RoundedCornerShape(13.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (parsedOwed > 0L) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("All shares paid back", style = MaterialTheme.typography.bodyMedium)
                        StretchyCheckmark(
                            checked = splitSettled,
                            onCheckedChange = { splitSettled = it },
                            description = "All shares paid back",
                        )
                    }
                }
            }

            errorMsg?.let { CodexHintBox(text = it, isWarning = true) }

            CodexPrimaryButton(
                text = "Save changes",
                onClick = {
                    val updatedMinor = MoneyUtils.toMinorUnits(amount, currencyCode)
                    if (updatedMinor == null || updatedMinor <= 0L) {
                        errorMsg = "Enter an amount above zero."
                        return@CodexPrimaryButton
                    }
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
                        ),
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("edit_expense_save_btn"),
            )

            CodexDestructiveTextButton(
                text = "Delete transaction",
                onClick = { confirmDeleteScreen = true },
                modifier = Modifier.testTag("edit_expense_delete_btn"),
            )
        }
    }
}

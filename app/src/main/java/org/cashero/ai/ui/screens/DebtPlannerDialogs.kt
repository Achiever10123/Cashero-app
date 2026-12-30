package org.cashero.ai.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import org.cashero.ai.domain.DebtAccount
import org.cashero.ai.domain.DebtCategory
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.StretchyCheckmark
import org.cashero.ai.ui.theme.CasheroTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebtFormDialog(
    existing: DebtAccount?,
    currencyCode: String,
    onDismiss: () -> Unit,
    onSave: (
        id: String?,
        name: String,
        category: String,
        originalBalanceInput: String,
        currentBalanceInput: String,
        aprInput: String,
        minPaymentInput: String,
        dueDayInput: String,
        note: String,
    ) -> Unit,
) {
    val c = CasheroTheme.colors
    val curr = SupportedCurrency.fromCode(currencyCode)
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var category by remember(existing?.id) { mutableStateOf(existing?.category ?: DebtCategory.CREDIT_CARD.label) }
    var currentBalance by remember(existing?.id) {
        mutableStateOf(existing?.let { MoneyUtils.minorToPlainInput(it.balanceMinor, currencyCode) }.orEmpty())
    }
    var originalBalance by remember(existing?.id) {
        mutableStateOf(existing?.let { MoneyUtils.minorToPlainInput(it.originalBalanceMinor, currencyCode) }.orEmpty())
    }
    var apr by remember(existing?.id) {
        mutableStateOf(existing?.let { if (it.aprPercent == 0.0) "0" else it.aprPercent.toString() }.orEmpty())
    }
    var minPayment by remember(existing?.id) {
        mutableStateOf(existing?.let { MoneyUtils.minorToPlainInput(it.minimumPaymentMinor, currencyCode) }.orEmpty())
    }
    var dueDay by remember(existing?.id) {
        mutableStateOf(existing?.dueDayOfMonth?.toString() ?: "15")
    }
    var note by remember(existing?.id) { mutableStateOf(existing?.note.orEmpty()) }

    val canSave = name.isNotBlank() &&
        (MoneyUtils.toMinorUnits(currentBalance, currencyCode) ?: -1L) >= 0L &&
        currentBalance.isNotBlank() &&
        (MoneyUtils.toMinorUnits(minPayment, currencyCode) ?: 0L) > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                if (existing == null) "Add debt account" else "Edit debt account",
                fontWeight = FontWeight.Bold,
                color = c.textPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account name") },
                    placeholder = { Text("e.g. Sapphire Card") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("debt_name_input"),
                )

                Text(
                    "Category",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.textSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DebtCategory.allLabels.forEach { cat ->
                        CodexPillChip(
                            text = cat,
                            selected = category == cat,
                            onClick = { category = cat },
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currentBalance,
                        onValueChange = { currentBalance = it },
                        label = { Text("Balance (${curr.symbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("debt_balance_input"),
                    )
                    OutlinedTextField(
                        value = apr,
                        onValueChange = { apr = it },
                        label = { Text("APR %") },
                        placeholder = { Text("19.9") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f).testTag("debt_apr_input"),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minPayment,
                        onValueChange = { minPayment = it },
                        label = { Text("Min/mo (${curr.symbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("debt_min_payment_input"),
                    )
                    OutlinedTextField(
                        value = dueDay,
                        onValueChange = { dueDay = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Due day") },
                        placeholder = { Text("1-31") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f),
                    )
                }

                OutlinedTextField(
                    value = originalBalance,
                    onValueChange = { originalBalance = it },
                    label = { Text("Starting balance (optional)") },
                    placeholder = { Text("Defaults to current balance") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        existing?.id,
                        name,
                        category,
                        originalBalance.ifBlank { currentBalance },
                        currentBalance,
                        apr.ifBlank { "0" },
                        minPayment,
                        dueDay.ifBlank { "1" },
                        note,
                    )
                    onDismiss()
                },
                enabled = canSave,
                modifier = Modifier.testTag("debt_save_btn"),
            ) {
                Text(
                    if (existing == null) "Add debt" else "Save",
                    color = if (canSave) c.accent else c.textMuted,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) }
        },
    )
}

@Composable
fun DebtPaymentDialog(
    debt: DebtAccount,
    currencyCode: String,
    onDismiss: () -> Unit,
    onLogPayment: (debtId: String, amountInput: String, recordExpense: Boolean) -> Unit,
) {
    val c = CasheroTheme.colors
    val curr = SupportedCurrency.fromCode(currencyCode)
    var amount by remember(debt.id) {
        mutableStateOf(MoneyUtils.minorToPlainInput(minOf(debt.minimumPaymentMinor, debt.balanceMinor), currencyCode))
    }
    var alsoLogExpense by remember { mutableStateOf(false) }
    val valid = (MoneyUtils.toMinorUnits(amount, currencyCode) ?: 0L) > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Pay ${debt.name}", fontWeight = FontWeight.Bold, color = c.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CodexHintBox(
                    text = "Remaining balance: ${MoneyUtils.formatMinor(debt.balanceMinor, currencyCode)}",
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Payment amount (${curr.code})") },
                    prefix = { Text("${curr.symbol} ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("debt_payment_amount_input"),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { alsoLogExpense = !alsoLogExpense },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StretchyCheckmark(
                        checked = alsoLogExpense,
                        onCheckedChange = { alsoLogExpense = it },
                        description = "Also log as expense",
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Also log as expense",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = c.textPrimary,
                        )
                        Text(
                            "Adds a matching entry to your expense history.",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onLogPayment(debt.id, amount, alsoLogExpense)
                    onDismiss()
                },
                enabled = valid,
                modifier = Modifier.testTag("debt_confirm_payment_btn"),
            ) {
                Text(
                    "Record payment",
                    color = if (valid) c.accent else c.textMuted,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) }
        },
    )
}

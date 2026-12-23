package org.cashero.ai.ui.screens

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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.DebtAccount
import org.cashero.ai.domain.DebtCategory
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.SupportedCurrency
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
        title = {
            Text(
                if (existing == null) "Add Debt Account" else "Edit Debt Account",
                fontWeight = FontWeight.Bold,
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
                    style = MaterialTheme.typography.labelMedium,
                    color = CasheroTheme.colors.textMuted,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DebtCategory.allLabels.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) },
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
            Button(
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
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("debt_save_btn"),
            ) {
                Text(if (existing == null) "Add Debt" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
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
    val curr = SupportedCurrency.fromCode(currencyCode)
    var amount by remember(debt.id) {
        mutableStateOf(MoneyUtils.minorToPlainInput(minOf(debt.minimumPaymentMinor, debt.balanceMinor), currencyCode))
    }
    var alsoLogExpense by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay ${debt.name}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Remaining balance: ${MoneyUtils.formatMinor(debt.balanceMinor, currencyCode)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CasheroTheme.colors.textSecondary,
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = alsoLogExpense,
                        onClick = { alsoLogExpense = !alsoLogExpense },
                        label = { Text("Also log as expense") },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onLogPayment(debt.id, amount, alsoLogExpense)
                    onDismiss()
                },
                enabled = (MoneyUtils.toMinorUnits(amount, currencyCode) ?: 0L) > 0L,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("debt_confirm_payment_btn"),
            ) {
                Text("Record Payment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

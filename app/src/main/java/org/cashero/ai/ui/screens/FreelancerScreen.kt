package org.cashero.ai.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.Client
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.IncomeStream
import org.cashero.ai.domain.Invoice
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.Project
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CodexArtBanner
import org.cashero.ai.ui.components.CodexBadgeTone
import org.cashero.ai.ui.components.CodexConfirmDialog
import org.cashero.ai.ui.components.CodexDatePickerDialog
import org.cashero.ai.ui.components.CodexDestructiveTextButton
import org.cashero.ai.ui.components.CodexGroupedCard
import org.cashero.ai.ui.components.CodexHeroCard
import org.cashero.ai.ui.components.CodexHintBox
import org.cashero.ai.ui.components.CodexLineRow
import org.cashero.ai.ui.components.CodexPillChip
import org.cashero.ai.ui.components.CodexPrimaryButton
import org.cashero.ai.ui.components.CodexSegmentedControl
import org.cashero.ai.ui.components.CodexSoftButton
import org.cashero.ai.ui.components.CodexTag
import org.cashero.ai.ui.components.StretchyCheckmark
import org.cashero.ai.ui.theme.CasheroTheme
import org.cashero.ai.ui.theme.JetBrainsMonoFontFamily
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun FreelancerScreen(
    state: CasheroUiState,
    onAddClient: (name: String, email: String, defaultCurrency: String) -> Unit,
    onDeleteClient: (String) -> Unit,
    onAddStream: (name: String, type: String) -> Unit,
    onDeleteStream: (String) -> Unit,
    onAddProject: (name: String, clientId: String?) -> Unit,
    onToggleArchiveProject: (Project) -> Unit,
    onCreateInvoice: (
        clientId: String,
        projectId: String?,
        incomeStreamId: String?,
        issuedDate: String,
        dueDate: String,
        invoiceCurrency: String,
        exchangeRateInput: String,
        status: String,
        lineDescription: String,
        lineAmountInput: String,
        discountInput: String,
        taxRateInput: String,
    ) -> Unit,
    onRecordPayment: (Invoice, amount: String, date: String) -> Unit,
    onDeleteInvoice: (String) -> Unit,
    onRecordOtherIncome: (desc: String, amount: String, curr: String, rate: String, date: String, projectId: String?, streamId: String?) -> Unit,
    onUpdateTaxSettings: (rate: String, paid: String, includeExpected: Boolean) -> Unit,
    onUpdateEmergencyTarget: (String) -> Unit,
    onRecordFundTx: (type: String, amount: String) -> Unit,
    onExportFreelancerCsv: () -> Unit,
    onExportTaxCsv: () -> Unit,
    onExportInvoicePdf: (Invoice) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onAskIntelPrompt: (String) -> Unit = {},
) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Invoices", "Clients", "Reserves")

    Column {
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            CodexSegmentedControl(
                options = tabs,
                selectedIndex = tab,
                onSelect = { tab = it },
                testTagPrefix = "freelancer_tab",
            )
        }
        when (tab) {
            0 -> InvoicesTab(state, onCreateInvoice, onRecordPayment, onDeleteInvoice, onRecordOtherIncome, onExportFreelancerCsv, onExportInvoicePdf, onOpenSettings, onAskIntelPrompt)
            1 -> ClientsProjectsTab(state, onAddClient, onDeleteClient, onAddStream, onDeleteStream, onAddProject, onToggleArchiveProject)
            2 -> ReservesTab(state, onUpdateTaxSettings, onUpdateEmergencyTarget, onRecordFundTx, onExportTaxCsv)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InvoicesTab(
    state: CasheroUiState,
    onCreateInvoice: (String, String?, String?, String, String, String, String, String, String, String, String, String) -> Unit,
    onRecordPayment: (Invoice, String, String) -> Unit,
    onDeleteInvoice: (String) -> Unit,
    onRecordOtherIncome: (String, String, String, String, String, String?, String?) -> Unit,
    onExportFreelancerCsv: () -> Unit,
    onExportInvoicePdf: (Invoice) -> Unit,
    onOpenSettings: () -> Unit,
    onAskIntelPrompt: (String) -> Unit,
) {
    val c = CasheroTheme.colors
    val baseCurr = state.settings.currency
    var showCreateInvoice by remember { mutableStateOf(false) }
    var detailInvoice by remember { mutableStateOf<Invoice?>(null) }
    var paymentTarget by remember { mutableStateOf<Invoice?>(null) }
    var deleteInvoiceTarget by remember { mutableStateOf<Invoice?>(null) }
    var showOtherIncome by remember { mutableStateOf(false) }

    val outstandingTotal = remember(state.workspace.invoices, baseCurr) {
        state.workspace.invoices.sumOf { inv ->
            val bal = FinanceEngine.getInvoiceBalances(inv)
            if (bal.status == "cancelled" || bal.status == "draft") 0L
            else MoneyUtils.convertMinor(bal.outstandingMinor, inv.currency, baseCurr, inv.baseExchangeRate)
        }
    }
    val overdueCount = remember(state.workspace.invoices) {
        state.workspace.invoices.count { FinanceEngine.getInvoiceBalances(it).status == "overdue" }
    }
    val earnedTotal = remember(state.workspace.incomeRecords) {
        state.workspace.incomeRecords.sumOf { it.baseAmountMinor }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "inv_hero") {
            CodexHeroCard(
                eyebrow = "Outstanding unpaid",
                primaryValue = MoneyUtils.formatMinor(outstandingTotal, baseCurr),
                subtitle = if (overdueCount > 0) "$overdueCount overdue invoice(s)" else "All sent invoices current",
                leftLabel = "Collected",
                leftValue = MoneyUtils.formatShort(earnedTotal, baseCurr),
                rightLabel = "Invoices",
                rightValue = "${state.workspace.invoices.size} total",
            )
        }

        item(key = "inv_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CodexPrimaryButton(
                        text = "New invoice",
                        icon = Icons.Rounded.Add,
                        onClick = { showCreateInvoice = true },
                        modifier = Modifier.weight(1f),
                    )
                    CodexSoftButton(
                        text = "Other income",
                        onClick = { showOtherIncome = true },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CodexPillChip(
                        text = "Invoice identity",
                        icon = Icons.Rounded.Business,
                        onClick = onOpenSettings,
                    )
                    CodexPillChip(
                        text = "Export CSV",
                        icon = Icons.Rounded.Download,
                        onClick = onExportFreelancerCsv,
                    )
                }
                CodexSoftButton(
                    text = "Help me plan around irregular income",
                    icon = Icons.Rounded.AutoAwesome,
                    onClick = {
                        onAskIntelPrompt(
                            "Help me plan my monthly budget and tax reserve around irregular freelance income, keeping received payments separate from unpaid invoices."
                        )
                    },
                )
            }
        }

        if (state.workspace.invoices.isEmpty()) {
            item(key = "inv_empty") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CodexArtBanner(icon = Icons.Rounded.Receipt, height = 136.dp)
                    Text(
                        text = "No invoices yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                    Text(
                        text = if (state.workspace.clients.isEmpty()) {
                            "Add a client first in Clients, then create itemized invoices."
                        } else {
                            "Create an invoice to track drafts, partial payments, and overdue balances."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            item(key = "inv_list") {
                CodexGroupedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    state.workspace.invoices.forEachIndexed { idx, inv ->
                        val clientName = state.workspace.clients.firstOrNull { it.id == inv.clientId }?.name ?: "Client"
                        val bal = FinanceEngine.getInvoiceBalances(inv)
                        val statusColor = when (bal.status) {
                            "paid" -> c.green
                            "overdue" -> c.red
                            "partially paid" -> c.yellow
                            "draft" -> c.textSecondary
                            else -> c.accent
                        }
                        CodexLineRow(
                            icon = Icons.Rounded.Receipt,
                            title = clientName,
                            subtitle = "Due ${inv.dueDate}, ${inv.lineItems.firstOrNull()?.description ?: "Services"}",
                            trailingText = MoneyUtils.formatMinor(
                                if (bal.outstandingMinor > 0L) bal.outstandingMinor else bal.totalMinor,
                                inv.currency,
                            ),
                            trailingColor = if (bal.status == "overdue") c.red else c.textPrimary,
                            badgeTone = if (bal.status == "overdue") CodexBadgeTone.RED else CodexBadgeTone.forIndex(idx),
                            showChevron = true,
                            showDividerBelow = idx < state.workspace.invoices.lastIndex,
                            onClick = { detailInvoice = inv },
                            trailingContent = {
                                CodexTag(
                                    text = bal.status.replaceFirstChar { it.uppercase() },
                                    tint = statusColor,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    detailInvoice?.let { inv ->
        val clientName = state.workspace.clients.firstOrNull { it.id == inv.clientId }?.name ?: "Client"
        val bal = FinanceEngine.getInvoiceBalances(inv)
        val paidMinor = (bal.totalMinor - bal.outstandingMinor).coerceAtLeast(0L)
        AlertDialog(
            onDismissRequest = { detailInvoice = null },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text(clientName, fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CodexGroupedCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                        CodexLineRow(
                            title = "Total",
                            trailingText = MoneyUtils.formatMinor(bal.totalMinor, inv.currency),
                            showDividerBelow = true,
                        )
                        CodexLineRow(
                            title = "Received",
                            trailingText = MoneyUtils.formatMinor(paidMinor, inv.currency),
                            trailingColor = c.green,
                            showDividerBelow = true,
                        )
                        CodexLineRow(
                            title = "Still owed",
                            trailingText = MoneyUtils.formatMinor(bal.outstandingMinor, inv.currency),
                            trailingColor = if (bal.outstandingMinor > 0L) c.red else c.green,
                        )
                    }
                    if (bal.outstandingMinor > 0L && bal.status != "cancelled") {
                        CodexPrimaryButton(
                            text = "Record payment",
                            onClick = {
                                paymentTarget = inv
                                detailInvoice = null
                            },
                        )
                    }
                    CodexSoftButton(
                        text = "Export PDF",
                        icon = Icons.Rounded.PictureAsPdf,
                        onClick = {
                            onExportInvoicePdf(inv)
                            detailInvoice = null
                        },
                    )
                    CodexDestructiveTextButton(
                        text = "Delete invoice",
                        onClick = {
                            deleteInvoiceTarget = inv
                            detailInvoice = null
                        },
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { detailInvoice = null }) { Text("Close", color = c.textSecondary) }
            },
        )
    }

    if (showCreateInvoice) {
        var clientId by remember { mutableStateOf(state.workspace.clients.firstOrNull()?.id ?: "") }
        var desc by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var due by remember { mutableStateOf(LocalDate.now().plusDays(14).toString()) }
        var tax by remember { mutableStateOf("0") }
        var discount by remember { mutableStateOf("0") }
        var invCurr by remember { mutableStateOf(baseCurr) }
        var rate by remember { mutableStateOf("1") }
        var statusIdx by remember { mutableIntStateOf(1) }
        var clientMenu by remember { mutableStateOf(false) }
        var showDuePicker by remember { mutableStateOf(false) }

        val amountValid = (MoneyUtils.toMinorUnits(amount, invCurr) ?: 0L) > 0L
        val rateValid = invCurr == baseCurr || (rate.toDoubleOrNull() ?: 0.0) > 0.0
        val canSave = clientId.isNotBlank() && desc.isNotBlank() && amountValid && rateValid

        AlertDialog(
            onDismissRequest = { showCreateInvoice = false },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Create invoice", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CodexSegmentedControl(
                        options = listOf("Draft", "Sent"),
                        selectedIndex = statusIdx,
                        onSelect = { statusIdx = it },
                    )
                    Text(
                        if (statusIdx == 0) "Draft invoices stay out of unpaid totals until sent."
                        else "Sent invoices count toward unpaid balances immediately.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                    ExposedDropdownMenuBox(clientMenu, { clientMenu = !clientMenu }) {
                        OutlinedTextField(
                            value = state.workspace.clients.firstOrNull { it.id == clientId }?.name ?: "Select client",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Client") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(clientMenu) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(clientMenu, { clientMenu = false }) {
                            state.workspace.clients.forEach { cl ->
                                DropdownMenuItem(text = { Text(cl.name) }, onClick = { clientId = cl.id; clientMenu = false })
                            }
                        }
                    }
                    OutlinedTextField(desc, { desc = it }, label = { Text("Line item") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(amount, { amount = it }, label = { Text("Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(invCurr, { invCurr = it.uppercase().take(3) }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(0.7f))
                    }
                    if (invCurr != baseCurr) {
                        OutlinedTextField(rate, { rate = it }, label = { Text("Rate to $baseCurr") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(discount, { discount = it }, label = { Text("Discount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(tax, { tax = it }, label = { Text("Tax %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    CodexSoftButton(
                        text = "Due date: $due",
                        icon = Icons.Rounded.CalendarMonth,
                        onClick = { showDuePicker = true },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canSave,
                    onClick = {
                        val chosenStatus = if (statusIdx == 0) "draft" else "sent"
                        onCreateInvoice(clientId, null, null, MoneyUtils.todayIso(), due, invCurr, rate, chosenStatus, desc.trim(), amount, discount, tax)
                        showCreateInvoice = false
                    },
                ) {
                    Text(
                        if (statusIdx == 0) "Save draft" else "Create sent",
                        color = if (canSave) c.accent else c.textMuted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = { TextButton(onClick = { showCreateInvoice = false }) { Text("Cancel", color = c.textSecondary) } },
        )

        if (showDuePicker) {
            CodexDatePickerDialog(
                initialIsoDate = due,
                onDateSelected = {
                    due = it
                    showDuePicker = false
                },
                onDismiss = { showDuePicker = false },
            )
        }
    }

    paymentTarget?.let { inv ->
        val bal = FinanceEngine.getInvoiceBalances(inv)
        var payAmt by remember(inv.id) { mutableStateOf(MoneyUtils.minorToPlainInput(bal.outstandingMinor, inv.currency)) }
        var payDate by remember(inv.id) { mutableStateOf(MoneyUtils.todayIso()) }
        var showPayDatePicker by remember { mutableStateOf(false) }

        val enteredMinor = MoneyUtils.toMinorUnits(payAmt, inv.currency) ?: 0L
        val isOverpay = enteredMinor > bal.outstandingMinor
        val remainingAfter = (bal.outstandingMinor - enteredMinor).coerceAtLeast(0L)
        val canRecord = enteredMinor > 0L && !isOverpay

        AlertDialog(
            onDismissRequest = { paymentTarget = null },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Record payment (${inv.currency})", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CodexHintBox(
                        text = if (isOverpay) {
                            "Amount exceeds the remaining balance (${MoneyUtils.formatMinor(bal.outstandingMinor, inv.currency)})."
                        } else {
                            "Still owed: ${MoneyUtils.formatMinor(bal.outstandingMinor, inv.currency)}. After payment: ${MoneyUtils.formatMinor(remainingAfter, inv.currency)}."
                        },
                        isWarning = isOverpay,
                    )
                    OutlinedTextField(
                        value = payAmt,
                        onValueChange = { payAmt = it },
                        label = { Text("Amount") },
                        isError = isOverpay,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CodexSoftButton(
                        text = "Payment date: $payDate",
                        icon = Icons.Rounded.CalendarMonth,
                        onClick = { showPayDatePicker = true },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canRecord,
                    onClick = {
                        onRecordPayment(inv, payAmt, payDate)
                        paymentTarget = null
                    },
                ) {
                    Text(
                        "Save payment",
                        color = if (canRecord) c.accent else c.textMuted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = { TextButton(onClick = { paymentTarget = null }) { Text("Cancel", color = c.textSecondary) } },
        )

        if (showPayDatePicker) {
            CodexDatePickerDialog(
                initialIsoDate = payDate,
                onDateSelected = {
                    payDate = it
                    showPayDatePicker = false
                },
                onDismiss = { showPayDatePicker = false },
            )
        }
    }

    deleteInvoiceTarget?.let { inv ->
        val clientName = state.workspace.clients.firstOrNull { it.id == inv.clientId }?.name ?: "client"
        CodexConfirmDialog(
            title = "Delete invoice?",
            message = "Delete the invoice for $clientName (${MoneyUtils.formatMinor(FinanceEngine.getInvoiceBalances(inv).totalMinor, inv.currency)})?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteInvoice(inv.id)
                deleteInvoiceTarget = null
            },
            onDismiss = { deleteInvoiceTarget = null },
        )
    }

    if (showOtherIncome) {
        var desc by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var incCurr by remember { mutableStateOf(baseCurr) }
        var rate by remember { mutableStateOf("1") }
        var date by remember { mutableStateOf(MoneyUtils.todayIso()) }
        var showDatePicker by remember { mutableStateOf(false) }
        val amountValid = (MoneyUtils.toMinorUnits(amount, incCurr) ?: 0L) > 0L
        val rateValid = incCurr == baseCurr || (rate.toDoubleOrNull() ?: 0.0) > 0.0
        val canSave = desc.isNotBlank() && amountValid && rateValid

        AlertDialog(
            onDismissRequest = { showOtherIncome = false },
            containerColor = c.card,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Other income", fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(amount, { amount = it }, label = { Text("Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(incCurr, { incCurr = it.uppercase().take(3) }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(0.7f))
                    }
                    if (incCurr != baseCurr) {
                        OutlinedTextField(rate, { rate = it }, label = { Text("Rate to $baseCurr") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    CodexSoftButton(
                        text = "Date: $date",
                        icon = Icons.Rounded.CalendarMonth,
                        onClick = { showDatePicker = true },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canSave,
                    onClick = {
                        onRecordOtherIncome(desc.trim(), amount, incCurr, rate, date, null, null)
                        showOtherIncome = false
                    },
                ) {
                    Text("Record", color = if (canSave) c.accent else c.textMuted, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { showOtherIncome = false }) { Text("Cancel", color = c.textSecondary) } },
        )
        if (showDatePicker) {
            CodexDatePickerDialog(
                initialIsoDate = date,
                onDateSelected = {
                    date = it
                    showDatePicker = false
                },
                onDismiss = { showDatePicker = false },
            )
        }
    }
}

@Composable
private fun ClientsProjectsTab(
    state: CasheroUiState,
    onAddClient: (String, String, String) -> Unit,
    onDeleteClient: (String) -> Unit,
    onAddStream: (String, String) -> Unit,
    onDeleteStream: (String) -> Unit,
    onAddProject: (String, String?) -> Unit,
    onToggleArchiveProject: (Project) -> Unit,
) {
    val c = CasheroTheme.colors
    val currency = state.settings.currency
    var showAddClient by remember { mutableStateOf(false) }
    var clientName by remember { mutableStateOf("") }
    var clientEmail by remember { mutableStateOf("") }
    var streamName by remember { mutableStateOf("") }
    var projName by remember { mutableStateOf("") }
    var deleteClientTarget by remember { mutableStateOf<Client?>(null) }
    var deleteStreamTarget by remember { mutableStateOf<IncomeStream?>(null) }

    val profitability = remember(state.workspace, currency) {
        FinanceEngine.calculateProjectProfitability(state.workspace, currency)
    }
    val totalProfit = remember(profitability) { profitability.sumOf { it.profitMinor } }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (profitability.isNotEmpty()) {
            item(key = "projects_profit_hero") {
                CodexHeroCard(
                    eyebrow = "Combined project profit",
                    primaryValue = MoneyUtils.formatMinor(totalProfit, currency),
                    subtitle = "${profitability.size} tracked project(s)",
                )
            }
        }

        item(key = "clients_card") {
            CodexGroupedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Clients (${state.workspace.clients.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    CodexPillChip(
                        text = if (showAddClient) "Hide" else "Add client",
                        icon = if (showAddClient) null else Icons.Rounded.Add,
                        selected = showAddClient,
                        onClick = { showAddClient = !showAddClient },
                    )
                }
                AnimatedVisibility(visible = showAddClient) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                        OutlinedTextField(clientName, { clientName = it }, label = { Text("Client name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(clientEmail, { clientEmail = it }, label = { Text("Email (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        CodexPrimaryButton(
                            text = "Save client",
                            enabled = clientName.isNotBlank(),
                            onClick = {
                                onAddClient(clientName.trim(), clientEmail.trim(), currency)
                                clientName = ""
                                clientEmail = ""
                                showAddClient = false
                            },
                        )
                    }
                }
                if (state.workspace.clients.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    state.workspace.clients.forEachIndexed { idx, cl ->
                        CodexLineRow(
                            icon = Icons.Rounded.Person,
                            title = cl.name,
                            subtitle = cl.email.ifBlank { "No email" },
                            badgeTone = CodexBadgeTone.forIndex(idx),
                            showDividerBelow = idx < state.workspace.clients.lastIndex,
                            trailingContent = {
                                IconButton(onClick = { deleteClientTarget = cl }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete client", tint = c.textSecondary)
                                }
                            },
                        )
                    }
                }
            }
        }

        item(key = "streams_card") {
            CodexGroupedCard {
                Text("Income streams", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(streamName, { streamName = it }, label = { Text("Retainer, contract...") }, singleLine = true, modifier = Modifier.weight(1f))
                    TextButton(
                        enabled = streamName.isNotBlank(),
                        onClick = { onAddStream(streamName.trim(), "Contract"); streamName = "" },
                    ) { Text("Add", color = if (streamName.isNotBlank()) c.accent else c.textMuted, fontWeight = FontWeight.Bold) }
                }
                state.workspace.incomeStreams.forEachIndexed { idx, st ->
                    CodexLineRow(
                        icon = Icons.Rounded.Work,
                        title = st.name,
                        subtitle = st.type,
                        badgeTone = CodexBadgeTone.forIndex(idx + 1),
                        showDividerBelow = idx < state.workspace.incomeStreams.lastIndex,
                        trailingContent = {
                            IconButton(onClick = { deleteStreamTarget = st }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete stream", tint = c.textSecondary)
                            }
                        },
                    )
                }
            }
        }

        item(key = "projects_card") {
            CodexGroupedCard {
                Text("Projects & profit", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(projName, { projName = it }, label = { Text("Project name") }, singleLine = true, modifier = Modifier.weight(1f))
                    TextButton(
                        enabled = projName.isNotBlank(),
                        onClick = { onAddProject(projName.trim(), state.workspace.clients.firstOrNull()?.id); projName = "" },
                    ) { Text("Add", color = if (projName.isNotBlank()) c.accent else c.textMuted, fontWeight = FontWeight.Bold) }
                }
                profitability.forEachIndexed { idx, row ->
                    val marginText = row.marginPercent?.let { ", ${it.roundToInt()}%" }.orEmpty()
                    CodexLineRow(
                        title = row.project.name + if (row.project.archived) " (Archived)" else "",
                        subtitle = "Rev ${MoneyUtils.formatShort(row.revenueMinor, currency)}, cost ${MoneyUtils.formatShort(row.costsMinor, currency)}$marginText",
                        trailingText = MoneyUtils.formatMinor(row.profitMinor, currency),
                        trailingColor = if (row.profitMinor >= 0L) c.green else c.red,
                        showDividerBelow = idx < profitability.lastIndex,
                        trailingContent = {
                            IconButton(onClick = { onToggleArchiveProject(row.project) }) {
                                Icon(Icons.Rounded.Archive, contentDescription = "Toggle archive project", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                            }
                        },
                    )
                }
            }
        }
    }

    deleteClientTarget?.let { client ->
        CodexConfirmDialog(
            title = "Delete client?",
            message = "Remove \"${client.name}\" from your clients list?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteClient(client.id)
                deleteClientTarget = null
            },
            onDismiss = { deleteClientTarget = null },
        )
    }

    deleteStreamTarget?.let { stream ->
        CodexConfirmDialog(
            title = "Delete income stream?",
            message = "Remove \"${stream.name}\" from your income streams?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteStream(stream.id)
                deleteStreamTarget = null
            },
            onDismiss = { deleteStreamTarget = null },
        )
    }
}

@Composable
private fun ReservesTab(
    state: CasheroUiState,
    onUpdateTaxSettings: (rate: String, paid: String, includeExpected: Boolean) -> Unit,
    onUpdateEmergencyTarget: (String) -> Unit,
    onRecordFundTx: (type: String, amount: String) -> Unit,
    onExportTaxCsv: () -> Unit,
) {
    val c = CasheroTheme.colors
    val currency = state.settings.currency
    val tax = remember(state.workspace, state.settings) { FinanceEngine.calculateTaxReserve(state.workspace, state.settings) }
    val fund = remember(state.workspace, state.settings) { FinanceEngine.calculateEmergencyFund(state.workspace, state.settings) }

    var rate by remember(state.settings.taxReserveRate) { mutableStateOf(state.settings.taxReserveRate.toString()) }
    var paid by remember(state.settings.taxPaidMinor, currency) { mutableStateOf(MoneyUtils.minorToPlainInput(state.settings.taxPaidMinor, currency)) }
    var includeExpected by remember(state.settings.includeExpectedTaxIncome) { mutableStateOf(state.settings.includeExpectedTaxIncome) }
    var target by remember(state.settings.emergencyFundMonthlyTargetMinor, currency) { mutableStateOf(MoneyUtils.minorToPlainInput(state.settings.emergencyFundMonthlyTargetMinor, currency)) }
    var fundAmt by remember { mutableStateOf("") }
    var fundDirection by remember { mutableIntStateOf(0) }

    val fundAmtMinor = MoneyUtils.toMinorUnits(fundAmt, currency) ?: 0L
    val isWithdraw = fundDirection == 1
    val withdrawOverBalance = isWithdraw && fundAmtMinor > fund.balanceMinor
    val canSubmitFund = fundAmtMinor > 0L && !withdrawOverBalance

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "tax_hero") {
            CodexHeroCard(
                eyebrow = "Tax reserve target",
                primaryValue = MoneyUtils.formatMinor(tax.reservedMinor, currency),
                subtitle = "Estimated at ${state.settings.taxReserveRate}%",
                leftLabel = "Remaining",
                leftValue = MoneyUtils.formatShort(tax.remainingMinor, currency),
                rightLabel = "Paid so far",
                rightValue = MoneyUtils.formatShort(state.settings.taxPaidMinor, currency),
            )
        }

        item(key = "tax_form") {
            CodexGroupedCard {
                Text("Tax settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(rate, { rate = it }, label = { Text("Reserve rate (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(paid, { paid = it }, label = { Text("Tax already paid ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                CodexLineRow(
                    title = "Include unpaid invoices",
                    trailingContent = {
                        StretchyCheckmark(
                            checked = includeExpected,
                            onCheckedChange = { includeExpected = it },
                            description = "Include unpaid invoices",
                        )
                    },
                )
                Spacer(Modifier.height(8.dp))
                CodexPrimaryButton(
                    text = "Save tax settings",
                    onClick = { onUpdateTaxSettings(rate, paid, includeExpected) },
                )
                Spacer(Modifier.height(8.dp))
                CodexSoftButton(
                    text = "Export tax CSV",
                    icon = Icons.Rounded.Download,
                    onClick = onExportTaxCsv,
                )
            }
        }

        item(key = "fund_hero") {
            CodexHeroCard(
                eyebrow = "Emergency fund balance",
                primaryValue = MoneyUtils.formatMinor(fund.balanceMinor, currency),
                subtitle = "3-6 mo guide: ${MoneyUtils.formatShort(fund.recommendedMinMinor, currency)} to ${MoneyUtils.formatShort(fund.recommendedMaxMinor, currency)}",
            )
        }

        item(key = "fund_form") {
            CodexGroupedCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(target, { target = it }, label = { Text("Monthly target") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onUpdateEmergencyTarget(target) }) {
                        Text("Save", color = c.accent, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(12.dp))
                CodexSegmentedControl(
                    options = listOf("Contribute", "Withdraw"),
                    selectedIndex = fundDirection,
                    onSelect = { fundDirection = it },
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = fundAmt,
                    onValueChange = { fundAmt = it },
                    label = { Text(if (isWithdraw) "Withdrawal ($currency)" else "Contribution ($currency)") },
                    isError = withdrawOverBalance,
                    supportingText = if (withdrawOverBalance) {
                        { Text("Exceeds balance (${MoneyUtils.formatMinor(fund.balanceMinor, currency)}).") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                CodexPrimaryButton(
                    text = if (isWithdraw) "Record withdrawal" else "Record contribution",
                    enabled = canSubmitFund,
                    onClick = {
                        onRecordFundTx(if (isWithdraw) "withdrawal" else "contribution", fundAmt)
                        fundAmt = ""
                    },
                )
                Spacer(Modifier.height(10.dp))
                CodexHintBox(
                    text = "Record-only tracking on this phone. Suggested range uses recent Food, Transport, Housing, and Health expenses only.",
                )
            }
        }
    }
}

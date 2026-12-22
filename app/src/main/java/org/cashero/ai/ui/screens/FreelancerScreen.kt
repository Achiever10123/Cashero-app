package org.cashero.ai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.unit.dp
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.Invoice
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.Project
import org.cashero.ai.domain.SupportedCurrency
import org.cashero.ai.ui.CasheroUiState
import org.cashero.ai.ui.components.CasheroCard
import org.cashero.ai.ui.components.EmptyStateView
import org.cashero.ai.ui.components.SectionLabel
import org.cashero.ai.ui.components.StatTile
import org.cashero.ai.ui.components.StatusPill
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
) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Invoices", "Clients & Projects", "Reserves")

    Column {
        ScrollableTabRow(
            selectedTabIndex = tab,
            containerColor = CasheroTheme.colors.bg,
            contentColor = CasheroTheme.colors.accent,
            edgePadding = 16.dp,
            divider = { HorizontalDivider(color = CasheroTheme.colors.border) }
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(selected = tab == idx, onClick = { tab = idx }, text = { Text(label) })
            }
        }
        when (tab) {
            0 -> InvoicesTab(state, onCreateInvoice, onRecordPayment, onDeleteInvoice, onRecordOtherIncome, onExportFreelancerCsv, onExportInvoicePdf)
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
) {
    val baseCurr = state.settings.currency
    var showCreateInvoice by remember { mutableStateOf(false) }
    var paymentTarget by remember { mutableStateOf<Invoice?>(null) }
    var showOtherIncome by remember { mutableStateOf(false) }

    val outstandingTotal = remember(state.workspace.invoices, baseCurr) {
        state.workspace.invoices.sumOf { inv ->
            val bal = FinanceEngine.getInvoiceBalances(inv)
            if (bal.status == "cancelled" || bal.status == "draft") 0L
            else MoneyUtils.convertMinor(bal.outstandingMinor, inv.currency, baseCurr, inv.baseExchangeRate)
        }
    }
    val earnedTotal = remember(state.workspace.incomeRecords) {
        state.workspace.incomeRecords.sumOf { it.baseAmountMinor }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Outstanding", MoneyUtils.formatShort(outstandingTotal, baseCurr), accentColor = CasheroTheme.colors.yellow, modifier = Modifier.weight(1f))
                StatTile("Collected", MoneyUtils.formatShort(earnedTotal, baseCurr), accentColor = CasheroTheme.colors.green, modifier = Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showCreateInvoice = true }, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Invoice")
                }
                OutlinedButton(onClick = { showOtherIncome = true }, shape = RoundedCornerShape(10.dp)) {
                    Text("+ Income")
                }
                IconButton(onClick = onExportFreelancerCsv) {
                    Icon(Icons.Rounded.Download, contentDescription = "Export freelancer CSV", tint = CasheroTheme.colors.accent)
                }
            }
        }

        if (state.workspace.invoices.isEmpty()) {
            item {
                CasheroCard {
                    EmptyStateView(
                        icon = Icons.Rounded.Receipt,
                        title = "No invoices yet",
                        subtitle = if (state.workspace.clients.isEmpty()) "Add a client first in Clients & Projects, then create itemized invoices." else "Create an invoice to track sent, partial, paid, and overdue balances.",
                    )
                }
            }
        } else {
            items(state.workspace.invoices, key = { it.id }) { inv ->
                val clientName = state.workspace.clients.firstOrNull { it.id == inv.clientId }?.name ?: "Client"
                val bal = FinanceEngine.getInvoiceBalances(inv)
                val statusColor = when (bal.status) {
                    "paid" -> CasheroTheme.colors.green
                    "overdue" -> CasheroTheme.colors.red
                    "partially paid" -> CasheroTheme.colors.yellow
                    else -> CasheroTheme.colors.teal
                }
                CasheroCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(clientName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Due ${inv.dueDate} · ${inv.lineItems.firstOrNull()?.description ?: "Services"}", style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textMuted)
                        }
                        StatusPill(bal.status.uppercase(), statusColor)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total: ${MoneyUtils.formatMinor(bal.totalMinor, inv.currency)}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily))
                        Text("Due: ${MoneyUtils.formatMinor(bal.outstandingMinor, inv.currency)}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily), fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (bal.outstandingMinor > 0L && bal.status != "cancelled") {
                            OutlinedButton(onClick = { paymentTarget = inv }, shape = RoundedCornerShape(8.dp)) {
                                Text("Record Payment")
                            }
                        }
                        OutlinedButton(onClick = { onExportInvoicePdf(inv) }, shape = RoundedCornerShape(8.dp)) {
                            Text("PDF")
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { onDeleteInvoice(inv.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete invoice", tint = CasheroTheme.colors.textMuted)
                        }
                    }
                }
            }
        }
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
        var clientMenu by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showCreateInvoice = false },
            title = { Text("Create Invoice") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(clientMenu, { clientMenu = !clientMenu }) {
                        OutlinedTextField(
                            value = state.workspace.clients.firstOrNull { it.id == clientId }?.name ?: "Select client",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Client") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(clientMenu) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(clientMenu, { clientMenu = false }) {
                            state.workspace.clients.forEach { c ->
                                DropdownMenuItem(text = { Text(c.name) }, onClick = { clientId = c.id; clientMenu = false })
                            }
                        }
                    }
                    OutlinedTextField(desc, { desc = it }, label = { Text("Line item") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(amount, { amount = it }, label = { Text("Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(invCurr, { invCurr = it.uppercase() }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(0.7f))
                    }
                    if (invCurr != baseCurr) {
                        OutlinedTextField(rate, { rate = it }, label = { Text("Rate to $baseCurr") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(discount, { discount = it }, label = { Text("Discount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(tax, { tax = it }, label = { Text("Tax %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(due, { due = it }, label = { Text("Due date (YYYY-MM-DD)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateInvoice(clientId, null, null, MoneyUtils.todayIso(), due, invCurr, rate, "sent", desc, amount, discount, tax)
                    showCreateInvoice = false
                }) { Text("Save Invoice") }
            },
            dismissButton = { TextButton(onClick = { showCreateInvoice = false }) { Text("Cancel") } }
        )
    }

    paymentTarget?.let { inv ->
        val bal = FinanceEngine.getInvoiceBalances(inv)
        var payAmt by remember { mutableStateOf(MoneyUtils.minorToPlainInput(bal.outstandingMinor, inv.currency)) }
        var payDate by remember { mutableStateOf(MoneyUtils.todayIso()) }
        AlertDialog(
            onDismissRequest = { paymentTarget = null },
            title = { Text("Record Payment (${inv.currency})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(payAmt, { payAmt = it }, label = { Text("Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(payDate, { payDate = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRecordPayment(inv, payAmt, payDate)
                    paymentTarget = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { paymentTarget = null }) { Text("Cancel") } }
        )
    }

    if (showOtherIncome) {
        var desc by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var incCurr by remember { mutableStateOf(baseCurr) }
        var rate by remember { mutableStateOf("1") }
        var date by remember { mutableStateOf(MoneyUtils.todayIso()) }
        AlertDialog(
            onDismissRequest = { showOtherIncome = false },
            title = { Text("Record Income") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(amount, { amount = it }, label = { Text("Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(incCurr, { incCurr = it.uppercase() }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(0.7f))
                    }
                    if (incCurr != baseCurr) {
                        OutlinedTextField(rate, { rate = it }, label = { Text("Rate to $baseCurr") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    }
                    OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRecordOtherIncome(desc, amount, incCurr, rate, date, null, null)
                    showOtherIncome = false
                }) { Text("Record") }
            },
            dismissButton = { TextButton(onClick = { showOtherIncome = false }) { Text("Cancel") } }
        )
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
    val currency = state.settings.currency
    var clientName by remember { mutableStateOf("") }
    var clientEmail by remember { mutableStateOf("") }
    var streamName by remember { mutableStateOf("") }
    var projName by remember { mutableStateOf("") }
    val profitability = remember(state.workspace, currency) {
        FinanceEngine.calculateProjectProfitability(state.workspace, currency)
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            CasheroCard {
                SectionLabel("Clients")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(clientName, { clientName = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(clientEmail, { clientEmail = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { onAddClient(clientName, clientEmail, currency); clientName = ""; clientEmail = "" }, shape = RoundedCornerShape(10.dp)) {
                    Text("Add Client")
                }
                state.workspace.clients.forEach { c ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.titleSmall)
                            if (c.email.isNotBlank()) Text(c.email, style = MaterialTheme.typography.bodySmall, color = CasheroTheme.colors.textMuted)
                        }
                        IconButton(onClick = { onDeleteClient(c.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete client", tint = CasheroTheme.colors.textMuted)
                        }
                    }
                }
            }
        }

        item {
            CasheroCard {
                SectionLabel("Income Streams")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(streamName, { streamName = it }, label = { Text("Retainer, Contract…") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = { onAddStream(streamName, "Contract"); streamName = "" }, shape = RoundedCornerShape(10.dp)) {
                        Text("Add")
                    }
                }
                state.workspace.incomeStreams.forEach { s ->
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${s.name} · ${s.type}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onDeleteStream(s.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete stream", tint = CasheroTheme.colors.textMuted)
                        }
                    }
                }
            }
        }

        item {
            CasheroCard {
                SectionLabel("Projects & Profitability")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(projName, { projName = it }, label = { Text("Project name") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = { onAddProject(projName, state.workspace.clients.firstOrNull()?.id); projName = "" }, shape = RoundedCornerShape(10.dp)) {
                        Text("Add")
                    }
                }
                Spacer(Modifier.height(8.dp))
                profitability.forEach { row ->
                    HorizontalDivider(color = CasheroTheme.colors.border, modifier = Modifier.padding(vertical = 6.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                row.project.name + if (row.project.archived) " (Archived)" else "",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Rev ${MoneyUtils.formatShort(row.revenueMinor, currency)} · Cost ${MoneyUtils.formatShort(row.costsMinor, currency)} · Unpaid ${MoneyUtils.formatShort(row.unpaidMinor, currency)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = CasheroTheme.colors.textMuted
                            )
                            val marginText = row.marginPercent?.let { " (${it.roundToInt()}% margin)" }.orEmpty()
                            Text(
                                "Profit: ${MoneyUtils.formatMinor(row.profitMinor, currency)}$marginText",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = if (row.profitMinor >= 0L) CasheroTheme.colors.green else CasheroTheme.colors.red
                            )
                        }
                        IconButton(onClick = { onToggleArchiveProject(row.project) }) {
                            Icon(Icons.Rounded.Archive, contentDescription = "Toggle archive project", tint = CasheroTheme.colors.textMuted)
                        }
                    }
                }
            }
        }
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
    val currency = state.settings.currency
    val tax = remember(state.workspace, state.settings) { FinanceEngine.calculateTaxReserve(state.workspace, state.settings) }
    val fund = remember(state.workspace, state.settings) { FinanceEngine.calculateEmergencyFund(state.workspace, state.settings) }

    var rate by remember(state.settings.taxReserveRate) { mutableStateOf(state.settings.taxReserveRate.toString()) }
    var paid by remember(state.settings.taxPaidMinor, currency) { mutableStateOf(MoneyUtils.minorToPlainInput(state.settings.taxPaidMinor, currency)) }
    var includeExpected by remember(state.settings.includeExpectedTaxIncome) { mutableStateOf(state.settings.includeExpectedTaxIncome) }
    var target by remember(state.settings.emergencyFundMonthlyTargetMinor, currency) { mutableStateOf(MoneyUtils.minorToPlainInput(state.settings.emergencyFundMonthlyTargetMinor, currency)) }
    var fundAmt by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            CasheroCard {
                SectionLabel("Tax Reserve", trailing = {
                    TextButton(onClick = onExportTaxCsv) { Text("Export CSV") }
                })
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Reserved", MoneyUtils.formatShort(tax.reservedMinor, currency), modifier = Modifier.weight(1f))
                    StatTile("Remaining", MoneyUtils.formatShort(tax.remainingMinor, currency), accentColor = CasheroTheme.colors.yellow, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(rate, { rate = it }, label = { Text("Reserve rate (%)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(paid, { paid = it }, label = { Text("Tax already paid ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Include unpaid invoices", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = includeExpected, onCheckedChange = { includeExpected = it })
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { onUpdateTaxSettings(rate, paid, includeExpected) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
                    Text("Save Tax Settings")
                }
            }
        }

        item {
            CasheroCard {
                SectionLabel("Emergency Fund")
                Spacer(Modifier.height(10.dp))
                StatTile("Current Balance", MoneyUtils.formatMinor(fund.balanceMinor, currency), subtitle = "3–6 mo guide: ${MoneyUtils.formatShort(fund.recommendedMinMinor, currency)} – ${MoneyUtils.formatShort(fund.recommendedMaxMinor, currency)}", accentColor = CasheroTheme.colors.green)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(target, { target = it }, label = { Text("Monthly target") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = { onUpdateEmergencyTarget(target) }, shape = RoundedCornerShape(10.dp)) { Text("Save") }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(fundAmt, { fundAmt = it }, label = { Text("Transfer amount ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onRecordFundTx("contribution", fundAmt); fundAmt = "" }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) { Text("Contribute") }
                    OutlinedButton(onClick = { onRecordFundTx("withdrawal", fundAmt); fundAmt = "" }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) { Text("Withdraw") }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Suggested range uses recent Food, Transport, Housing, and Health expenses only.",
                    style = MaterialTheme.typography.labelSmall,
                    color = CasheroTheme.colors.textMuted
                )
            }
        }
    }
}

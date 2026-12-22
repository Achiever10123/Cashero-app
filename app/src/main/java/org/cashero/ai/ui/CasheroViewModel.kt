package org.cashero.ai.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.cashero.ai.data.CasheroRepository
import org.cashero.ai.data.PreferencesRepository
import org.cashero.ai.domain.AppNotification
import org.cashero.ai.domain.AssistantMessage
import org.cashero.ai.domain.Client
import org.cashero.ai.domain.CsvAndBackupUtils
import org.cashero.ai.domain.DailyQuote
import org.cashero.ai.domain.Expense
import org.cashero.ai.domain.ExpenseCategory
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.FundTransaction
import org.cashero.ai.domain.HistoryFilters
import org.cashero.ai.domain.IncomeRecord
import org.cashero.ai.domain.IncomeStream
import org.cashero.ai.domain.IntelligenceEngine
import org.cashero.ai.domain.Invoice
import org.cashero.ai.domain.InvoiceLineItem
import org.cashero.ai.domain.MoneyUtils
import org.cashero.ai.domain.Payout
import org.cashero.ai.domain.PendingAssistantAction
import org.cashero.ai.domain.PinSecurity
import org.cashero.ai.domain.Project
import org.cashero.ai.domain.RecurringRule
import org.cashero.ai.domain.SavingsGoal
import org.cashero.ai.domain.UserSettings
import org.cashero.ai.domain.WorkspaceData
import java.time.LocalDate

data class CasheroUiState(
    val isLoaded: Boolean = false,
    val settings: UserSettings = UserSettings(),
    val workspace: WorkspaceData = WorkspaceData(),
    val activeMonthKey: String = MoneyUtils.currentMonthKey(),
    val activeYear: Int = LocalDate.now().year,
    val historyFilters: HistoryFilters = HistoryFilters(),
    val isUnlocked: Boolean = true,
    val pendingRecoveryPhrase: List<String>? = null,
    val dailyQuote: DailyQuote = FinanceEngine.dailyQuoteFallback(),
    val quoteVisible: Boolean = true,
    val lastAnalysis: String? = null,
    val lastCheckin: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CasheroViewModel(
    private val repository: CasheroRepository,
    private val preferences: PreferencesRepository,
) : ViewModel() {

    private val _activeMonthKey = MutableStateFlow(MoneyUtils.currentMonthKey())
    private val _activeYear = MutableStateFlow(LocalDate.now().year)
    private val _historyFilters = MutableStateFlow(HistoryFilters())
    private val _isUnlocked = MutableStateFlow(false)
    private val _pinGateInitialized = MutableStateFlow(false)
    private val _pendingRecoveryPhrase = MutableStateFlow<List<String>?>(null)
    private val _quoteVisible = MutableStateFlow(true)
    private val _lastAnalysis = MutableStateFlow<String?>(null)
    private val _lastCheckin = MutableStateFlow<String?>(null)

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private val workspaceFlow = preferences.settings
        .map { it.demoMode }
        .flatMapLatest { isDemo -> repository.observeWorkspace(isDemo) }

    val uiState: StateFlow<CasheroUiState> = combine(
        preferences.settings,
        workspaceFlow,
        _activeMonthKey,
        _activeYear,
        _historyFilters,
        _isUnlocked,
        _pendingRecoveryPhrase,
        _quoteVisible,
        _lastAnalysis,
        _lastCheckin,
    ) { values ->
        val settings = values[0] as UserSettings
        val workspace = values[1] as WorkspaceData
        val activeMonth = values[2] as String
        val activeYear = values[3] as Int
        val filters = values[4] as HistoryFilters
        val unlocked = values[5] as Boolean
        @Suppress("UNCHECKED_CAST")
        val recovery = values[6] as List<String>?
        val quoteVis = values[7] as Boolean
        val analysis = values[8] as String?
        val checkin = values[9] as String?

        if (!_pinGateInitialized.value) {
            _pinGateInitialized.value = true
            _isUnlocked.value = !settings.pinEnabled
        }

        CasheroUiState(
            isLoaded = true,
            settings = settings,
            workspace = workspace,
            activeMonthKey = activeMonth,
            activeYear = activeYear,
            historyFilters = filters,
            isUnlocked = if (!settings.pinEnabled) true else unlocked,
            pendingRecoveryPhrase = recovery,
            dailyQuote = FinanceEngine.dailyQuoteFallback(),
            quoteVisible = quoteVis,
            lastAnalysis = analysis,
            lastCheckin = checkin,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CasheroUiState(isLoaded = false)
    )

    private fun isDemo(): Boolean = uiState.value.settings.demoMode
    private fun currency(): String = uiState.value.settings.currency
    private fun emitMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    fun selectMonth(monthKey: String) {
        _activeMonthKey.value = monthKey
    }

    fun selectYear(year: Int) {
        _activeYear.value = year
    }

    fun updateHistoryFilters(filters: HistoryFilters) {
        _historyFilters.value = filters
    }

    fun dismissDailyQuote() {
        _quoteVisible.value = false
    }

    // ─── Onboarding & Demo ─────────────────────────────────────────
    fun completeOnboarding(profile: String, currency: String, budgetInput: String) {
        viewModelScope.launch {
            val budgetMinor = MoneyUtils.toMinorUnits(budgetInput, currency)?.takeIf { it > 0L }
            preferences.completeOnboarding(profile, currency, budgetMinor)
            emitMessage("Welcome to Cashero AI!")
        }
    }

    fun enterDemoMode(currency: String = uiState.value.settings.currency, profile: String = "freelancer") {
        viewModelScope.launch {
            if (!repository.hasAnyRecords(isDemo = true)) {
                repository.replaceWorkspace(FinanceEngine.createDemoWorkspace(currency), isDemo = true)
            }
            preferences.completeOnboarding(profile, currency, null)
            preferences.setDemoMode(true)
            _activeMonthKey.value = MoneyUtils.currentMonthKey()
            emitMessage("Demo mode enabled — sample data loaded.")
        }
    }

    fun exitDemoMode() {
        viewModelScope.launch {
            preferences.setDemoMode(false)
            emitMessage("Returned to your real workspace.")
        }
    }

    fun resetDemoData() {
        viewModelScope.launch {
            repository.replaceWorkspace(FinanceEngine.createDemoWorkspace(currency()), isDemo = true)
            emitMessage("Demo data reset.")
        }
    }

    // ─── Theme & Preferences ───────────────────────────────────────
    fun toggleTheme() {
        viewModelScope.launch {
            val next = if (uiState.value.settings.theme == "dark") "light" else "dark"
            preferences.updateTheme(next)
        }
    }

    fun setHighContrast(enabled: Boolean) {
        viewModelScope.launch { preferences.updateHighContrast(enabled) }
    }

    fun setTextScale(scale: Float) {
        viewModelScope.launch { preferences.updateTextScale(scale) }
    }

    fun setCurrency(code: String) {
        viewModelScope.launch {
            preferences.updateCurrency(code)
            emitMessage("Currency set to $code.")
        }
    }

    fun setProfile(profile: String) {
        viewModelScope.launch {
            preferences.updateProfile(profile)
            emitMessage("Profile switched to ${profile.replaceFirstChar { it.uppercase() }}.")
        }
    }

    fun setMonthlyBudget(input: String) {
        viewModelScope.launch {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) {
                preferences.updateMonthlyBudget(null)
                emitMessage("Monthly budget cleared.")
                return@launch
            }
            val minor = MoneyUtils.toMinorUnits(trimmed, currency())
            if (minor == null || minor < 0L) {
                emitMessage("Enter a valid budget amount.")
                return@launch
            }
            preferences.updateMonthlyBudget(minor)
            emitMessage("Monthly budget saved.")
        }
    }

    // ─── PIN Security ──────────────────────────────────────────────
    fun unlockWithPin(pin: String): Boolean {
        val s = uiState.value.settings
        val ok = PinSecurity.verifyPin(pin, s.pinHash, s.pinSalt)
        if (ok) {
            _isUnlocked.value = true
        }
        return ok
    }

    fun setupPin(pin: String) {
        if (!pin.matches(Regex("^\\d{4}$"))) {
            emitMessage("PIN must be exactly 4 digits.")
            return
        }
        viewModelScope.launch {
            val salt = PinSecurity.generateSaltHex()
            val hash = PinSecurity.hashPin(pin, salt)
            val phrase = PinSecurity.generateRecoveryPhrase()
            val phraseHash = PinSecurity.hashRecoveryPhrase(phrase.joinToString(" "))
            preferences.savePin(hash, salt, phraseHash)
            _isUnlocked.value = true
            _pendingRecoveryPhrase.value = phrase
        }
    }

    fun acknowledgeRecoveryPhrase() {
        _pendingRecoveryPhrase.value = null
        emitMessage("PIN protection enabled.")
    }

    fun disablePin() {
        viewModelScope.launch {
            preferences.disablePin()
            _isUnlocked.value = true
            emitMessage("PIN protection disabled.")
        }
    }

    fun recoverWithPhrase(input: String): Boolean {
        val s = uiState.value.settings
        return if (PinSecurity.verifyRecoveryPhrase(input, s.recoveryPhraseHash)) {
            viewModelScope.launch {
                preferences.disablePin()
                _isUnlocked.value = true
                emitMessage("Recovery phrase verified. PIN removed.")
            }
            true
        } else false
    }

    // ─── Expenses ──────────────────────────────────────────────────
    fun addExpense(
        amountInput: String,
        category: String,
        date: String,
        note: String,
        tagsRaw: String,
        recurringFrequency: String = "",
        incomeStreamId: String? = null,
        projectId: String? = null,
    ) {
        val curr = currency()
        val amountMinor = MoneyUtils.toMinorUnits(amountInput, curr)
        if (amountMinor == null || amountMinor <= 0L) {
            emitMessage("Enter a valid positive amount.")
            return
        }
        val safeDate = if (MoneyUtils.isValidIsoDate(date)) date else MoneyUtils.todayIso()
        val tags = tagsRaw.split(Regex("[,;|]"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(20)

        viewModelScope.launch {
            val demo = isDemo()
            var recurringId: String? = null
            if (recurringFrequency.isNotBlank()) {
                val rule = RecurringRule(
                    id = FinanceEngine.newId(),
                    name = note.ifBlank { category },
                    amountMinor = amountMinor,
                    currency = curr,
                    category = ExpenseCategory.fromLabel(category).label,
                    frequency = recurringFrequency,
                    dayOfMonth = runCatching { LocalDate.parse(safeDate).dayOfMonth }.getOrDefault(1),
                    lastLoggedMonthKey = MoneyUtils.expenseMonthKey(safeDate),
                )
                repository.saveRecurring(rule, demo)
                recurringId = rule.id
            }

            val expense = Expense(
                id = FinanceEngine.newId(),
                amountMinor = amountMinor,
                currency = curr,
                category = ExpenseCategory.fromLabel(category).label,
                date = safeDate,
                note = note.trim(),
                tags = tags,
                recurringId = recurringId,
                incomeStreamId = incomeStreamId?.takeIf { it.isNotBlank() },
                projectId = projectId?.takeIf { it.isNotBlank() },
                demo = demo,
            )
            repository.saveExpense(expense, demo)

            val unusual = FinanceEngine.getUnusualTransaction(uiState.value.workspace.expenses, expense)
            if (unusual != null) {
                repository.saveNotification(
                    AppNotification(
                        id = FinanceEngine.newId(),
                        type = "suspicious",
                        message = "Unusually large ${expense.category} expense: ${MoneyUtils.formatMinor(expense.amountMinor, curr)} is >3× your recent typical amount (${MoneyUtils.formatMinor(unusual.typicalAmountMinor, curr)})."
                    ),
                    demo
                )
            }
            emitMessage("Added ${MoneyUtils.formatMinor(amountMinor, curr)} to ${expense.category}.")
        }
    }

    fun deleteExpense(id: String) {
        viewModelScope.launch {
            repository.deleteExpense(id, isDemo())
            emitMessage("Transaction deleted.")
        }
    }

    // ─── Payouts ───────────────────────────────────────────────────
    fun savePayout(year: Int, zeroBasedMonth: Int, amountInput: String, note: String) {
        val curr = currency()
        val amountMinor = MoneyUtils.toMinorUnits(amountInput, curr)
        if (amountMinor == null || amountMinor <= 0L) {
            emitMessage("Enter a valid payout amount.")
            return
        }
        viewModelScope.launch {
            val demo = isDemo()
            val existing = uiState.value.workspace.payouts.firstOrNull {
                it.year == year && it.month == zeroBasedMonth
            }
            val payout = Payout(
                id = existing?.id ?: FinanceEngine.newId(),
                year = year,
                month = zeroBasedMonth.coerceIn(0, 11),
                amountMinor = amountMinor,
                currency = curr,
                note = note.trim(),
                demo = demo,
            )
            repository.savePayout(payout, demo)
            emitMessage("Payout saved for ${MoneyUtils.monthShortName(zeroBasedMonth)} $year.")
        }
    }

    fun deletePayout(id: String) {
        viewModelScope.launch {
            repository.deletePayout(id, isDemo())
            emitMessage("Payout removed.")
        }
    }

    // ─── Goals ─────────────────────────────────────────────────────
    fun addGoal(name: String, targetInput: String, savedInput: String, deadline: String, incomeStreamId: String?) {
        val curr = currency()
        val targetMinor = MoneyUtils.toMinorUnits(targetInput, curr)
        if (name.isBlank() || targetMinor == null || targetMinor <= 0L) {
            emitMessage("Enter a goal name and positive target.")
            return
        }
        val savedMinor = MoneyUtils.toMinorUnits(savedInput, curr)?.coerceAtLeast(0L) ?: 0L
        viewModelScope.launch {
            repository.saveGoal(
                SavingsGoal(
                    id = FinanceEngine.newId(),
                    name = name.trim(),
                    targetMinor = targetMinor,
                    savedMinor = savedMinor,
                    deadline = deadline.trim(),
                    incomeStreamId = incomeStreamId?.takeIf { it.isNotBlank() },
                ),
                isDemo()
            )
            emitMessage("Savings goal “${name.trim()}” created.")
        }
    }

    fun contributeToGoal(goalId: String, amountInput: String) {
        val curr = currency()
        val addMinor = MoneyUtils.toMinorUnits(amountInput, curr)
        if (addMinor == null || addMinor <= 0L) {
            emitMessage("Enter a valid contribution amount.")
            return
        }
        val goal = uiState.value.workspace.goals.firstOrNull { it.id == goalId } ?: return
        viewModelScope.launch {
            val updated = goal.copy(savedMinor = goal.savedMinor + addMinor)
            repository.saveGoal(updated, isDemo())
            if (updated.savedMinor >= updated.targetMinor && goal.savedMinor < goal.targetMinor) {
                repository.saveNotification(
                    AppNotification(
                        id = FinanceEngine.newId(),
                        type = "goal",
                        message = "Goal reached! You hit your target for “${goal.name}”."
                    ),
                    isDemo()
                )
            }
            emitMessage("Added ${MoneyUtils.formatMinor(addMinor, curr)} to ${goal.name}.")
        }
    }

    fun deleteGoal(id: String) {
        viewModelScope.launch {
            repository.deleteGoal(id, isDemo())
            emitMessage("Goal deleted.")
        }
    }

    // ─── Recurring ─────────────────────────────────────────────────
    fun addRecurring(name: String, amountInput: String, category: String, frequency: String, dayOfMonth: Int) {
        val curr = currency()
        val amountMinor = MoneyUtils.toMinorUnits(amountInput, curr)
        if (name.isBlank() || amountMinor == null || amountMinor <= 0L) {
            emitMessage("Enter a name and positive amount.")
            return
        }
        viewModelScope.launch {
            repository.saveRecurring(
                RecurringRule(
                    id = FinanceEngine.newId(),
                    name = name.trim(),
                    amountMinor = amountMinor,
                    currency = curr,
                    category = ExpenseCategory.fromLabel(category).label,
                    frequency = frequency,
                    dayOfMonth = dayOfMonth.coerceIn(1, 31),
                ),
                isDemo()
            )
            emitMessage("Recurring rule saved.")
        }
    }

    fun logRecurringNow(rule: RecurringRule) {
        viewModelScope.launch {
            val today = MoneyUtils.todayIso()
            val demo = isDemo()
            repository.saveExpense(
                Expense(
                    id = FinanceEngine.newId(),
                    amountMinor = rule.amountMinor,
                    currency = rule.currency,
                    category = rule.category,
                    date = today,
                    note = rule.name,
                    tags = listOf("recurring"),
                    recurringId = rule.id,
                    demo = demo,
                ),
                demo
            )
            repository.saveRecurring(rule.copy(lastLoggedMonthKey = MoneyUtils.currentMonthKey()), demo)
            emitMessage("Logged ${rule.name}.")
        }
    }

    fun deleteRecurring(id: String) {
        viewModelScope.launch {
            repository.deleteRecurring(id, isDemo())
            emitMessage("Recurring rule deleted.")
        }
    }

    // ─── Intelligence Assistant ────────────────────────────────────
    fun sendAssistantMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val demo = isDemo()
            val curr = currency()
            repository.saveAssistantMessage(
                AssistantMessage(id = FinanceEngine.newId(), isUser = true, text = trimmed),
                demo
            )
            val action = IntelligenceEngine.parseAssistantAction(trimmed, curr)
            val reply = if (action != null) {
                AssistantMessage(
                    id = FinanceEngine.newId(),
                    isUser = false,
                    text = IntelligenceEngine.describeAction(action, curr),
                    timestamp = System.currentTimeMillis() + 1,
                    pendingAction = action,
                )
            } else {
                val answer = IntelligenceEngine.buildLocalAnswer(trimmed, uiState.value.workspace, uiState.value.settings)
                AssistantMessage(
                    id = FinanceEngine.newId(),
                    isUser = false,
                    text = answer,
                    timestamp = System.currentTimeMillis() + 1,
                )
            }
            repository.saveAssistantMessage(reply, demo)
        }
    }

    fun applyAssistantAction(message: AssistantMessage) {
        val action = message.pendingAction ?: return
        viewModelScope.launch {
            val demo = isDemo()
            val curr = currency()
            when (action.type) {
                "expense" -> {
                    repository.saveExpense(
                        Expense(
                            id = FinanceEngine.newId(),
                            amountMinor = action.amountMinor,
                            currency = curr,
                            category = action.category,
                            date = action.date.ifBlank { MoneyUtils.todayIso() },
                            note = action.description,
                            demo = demo,
                        ),
                        demo
                    )
                    emitMessage("Expense added from Cashero Intelligence.")
                }
                "income" -> {
                    repository.saveIncomeRecord(
                        IncomeRecord(
                            id = FinanceEngine.newId(),
                            description = action.description,
                            amountMinor = action.amountMinor,
                            currency = curr,
                            date = action.date.ifBlank { MoneyUtils.todayIso() },
                            exchangeRate = 1.0,
                            baseAmountMinor = action.amountMinor,
                            baseCurrency = curr,
                        ),
                        demo
                    )
                    emitMessage("Income recorded.")
                }
                "budget" -> {
                    preferences.updateMonthlyBudget(action.amountMinor)
                    emitMessage("Monthly budget updated.")
                }
                "goal" -> {
                    repository.saveGoal(
                        SavingsGoal(
                            id = FinanceEngine.newId(),
                            name = action.goalName,
                            targetMinor = action.amountMinor,
                        ),
                        demo
                    )
                    emitMessage("Savings goal created.")
                }
                "goal-contribution" -> {
                    val goal = uiState.value.workspace.goals.firstOrNull {
                        it.name.equals(action.goalName, ignoreCase = true) ||
                            it.name.contains(action.goalName, ignoreCase = true)
                    }
                    if (goal != null) {
                        repository.saveGoal(goal.copy(savedMinor = goal.savedMinor + action.amountMinor), demo)
                        emitMessage("Added to ${goal.name}.")
                    } else {
                        emitMessage("No matching goal found for “${action.goalName}”.")
                    }
                }
            }
            repository.saveAssistantMessage(message.copy(actionApplied = true), demo)
        }
    }

    fun dismissAssistantAction(message: AssistantMessage) {
        viewModelScope.launch {
            repository.saveAssistantMessage(message.copy(actionDismissed = true), isDemo())
        }
    }

    fun clearAssistantChat() {
        viewModelScope.launch {
            repository.clearAssistantMessages(isDemo())
            _lastAnalysis.value = null
            _lastCheckin.value = null
            emitMessage("Saved intelligence history cleared.")
        }
    }

    fun runLocalAnalysis() {
        val state = uiState.value
        _lastAnalysis.value = IntelligenceEngine.buildLocalAnalysis(state.workspace, state.settings, state.activeMonthKey)
    }

    fun runWeeklyCheckin() {
        val state = uiState.value
        _lastCheckin.value = IntelligenceEngine.buildWeeklyCheckin(state.workspace, state.settings, state.activeMonthKey)
    }

    // ─── Freelancer Workspace ──────────────────────────────────────
    fun addClient(name: String, email: String, defaultCurrency: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.saveClient(
                Client(FinanceEngine.newId(), name.trim(), email.trim(), defaultCurrency),
                isDemo()
            )
            emitMessage("Client added.")
        }
    }

    fun deleteClient(id: String) {
        viewModelScope.launch { repository.deleteClient(id, isDemo()) }
    }

    fun addIncomeStream(name: String, type: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.saveIncomeStream(IncomeStream(FinanceEngine.newId(), name.trim(), type), isDemo())
            emitMessage("Income stream added.")
        }
    }

    fun deleteIncomeStream(id: String) {
        viewModelScope.launch { repository.deleteIncomeStream(id, isDemo()) }
    }

    fun addProject(name: String, clientId: String?) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.saveProject(
                Project(FinanceEngine.newId(), name.trim(), clientId?.takeIf { it.isNotBlank() }),
                isDemo()
            )
            emitMessage("Project added.")
        }
    }

    fun toggleArchiveProject(project: Project) {
        viewModelScope.launch {
            repository.saveProject(project.copy(archived = !project.archived), isDemo())
        }
    }

    fun createInvoice(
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
    ) {
        val amountMinor = MoneyUtils.toMinorUnits(lineAmountInput, invoiceCurrency)
        if (clientId.isBlank() || lineDescription.isBlank() || amountMinor == null || amountMinor <= 0L) {
            emitMessage("Select a client and enter a valid line item and amount.")
            return
        }
        val rate = exchangeRateInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0
        val discountMinor = MoneyUtils.toMinorUnits(discountInput, invoiceCurrency)?.coerceAtLeast(0L) ?: 0L
        val taxRate = taxRateInput.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
        viewModelScope.launch {
            repository.saveInvoice(
                Invoice(
                    id = FinanceEngine.newId(),
                    clientId = clientId,
                    projectId = projectId?.takeIf { it.isNotBlank() },
                    incomeStreamId = incomeStreamId?.takeIf { it.isNotBlank() },
                    issuedDate = if (MoneyUtils.isValidIsoDate(issuedDate)) issuedDate else MoneyUtils.todayIso(),
                    dueDate = if (MoneyUtils.isValidIsoDate(dueDate)) dueDate else LocalDate.now().plusDays(14).toString(),
                    currency = invoiceCurrency,
                    baseExchangeRate = if (invoiceCurrency == currency()) 1.0 else rate,
                    status = status,
                    lineItems = listOf(InvoiceLineItem(lineDescription.trim(), amountMinor)),
                    discountMinor = discountMinor,
                    taxRate = taxRate,
                ),
                isDemo()
            )
            emitMessage("Invoice created.")
        }
    }

    fun recordInvoicePayment(invoice: Invoice, amountInput: String, date: String) {
        val balance = FinanceEngine.getInvoiceBalances(invoice)
        val payMinor = MoneyUtils.toMinorUnits(amountInput, invoice.currency)
        if (payMinor == null || payMinor <= 0L || payMinor > balance.outstandingMinor) {
            emitMessage("Enter a payment between 0 and ${MoneyUtils.formatMinor(balance.outstandingMinor, invoice.currency)}.")
            return
        }
        val baseCurr = currency()
        val rate = if (invoice.currency == baseCurr) 1.0 else invoice.baseExchangeRate
        val baseMinor = MoneyUtils.convertMinor(payMinor, invoice.currency, baseCurr, rate)
        val record = IncomeRecord(
            id = FinanceEngine.newId(),
            description = "Invoice payment",
            amountMinor = payMinor,
            currency = invoice.currency,
            date = if (MoneyUtils.isValidIsoDate(date)) date else MoneyUtils.todayIso(),
            exchangeRate = rate,
            baseAmountMinor = baseMinor,
            baseCurrency = baseCurr,
            projectId = invoice.projectId,
            incomeStreamId = invoice.incomeStreamId,
            invoiceId = invoice.id,
            clientId = invoice.clientId,
        )
        viewModelScope.launch {
            val demo = isDemo()
            repository.saveInvoice(invoice.copy(payments = invoice.payments + record), demo)
            repository.saveIncomeRecord(record, demo)
            emitMessage("Payment recorded.")
        }
    }

    fun deleteInvoice(id: String) {
        viewModelScope.launch { repository.deleteInvoice(id, isDemo()) }
    }

    fun recordOtherIncome(
        description: String,
        amountInput: String,
        incomeCurrency: String,
        exchangeRateInput: String,
        date: String,
        projectId: String?,
        streamId: String?,
    ) {
        val minor = MoneyUtils.toMinorUnits(amountInput, incomeCurrency)
        if (description.isBlank() || minor == null || minor <= 0L) {
            emitMessage("Enter a description and positive amount.")
            return
        }
        val baseCurr = currency()
        val rate = if (incomeCurrency == baseCurr) 1.0 else (exchangeRateInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0)
        val baseMinor = MoneyUtils.convertMinor(minor, incomeCurrency, baseCurr, rate)
        viewModelScope.launch {
            repository.saveIncomeRecord(
                IncomeRecord(
                    id = FinanceEngine.newId(),
                    description = description.trim(),
                    amountMinor = minor,
                    currency = incomeCurrency,
                    date = if (MoneyUtils.isValidIsoDate(date)) date else MoneyUtils.todayIso(),
                    exchangeRate = rate,
                    baseAmountMinor = baseMinor,
                    baseCurrency = baseCurr,
                    projectId = projectId?.takeIf { it.isNotBlank() },
                    incomeStreamId = streamId?.takeIf { it.isNotBlank() },
                ),
                isDemo()
            )
            emitMessage("Income recorded.")
        }
    }

    fun updateTaxSettings(rateInput: String, paidInput: String, includeExpected: Boolean) {
        val rate = rateInput.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
        val paidMinor = MoneyUtils.toMinorUnits(paidInput, currency())?.coerceAtLeast(0L) ?: 0L
        viewModelScope.launch {
            preferences.updateTaxSettings(rate, paidMinor, includeExpected)
            emitMessage("Tax reserve settings saved.")
        }
    }

    fun updateEmergencyTarget(targetInput: String) {
        val minor = MoneyUtils.toMinorUnits(targetInput, currency())?.coerceAtLeast(0L) ?: 0L
        viewModelScope.launch {
            preferences.updateEmergencyTarget(minor)
            emitMessage("Emergency fund target saved.")
        }
    }

    fun recordFundTransaction(type: String, amountInput: String) {
        val curr = currency()
        val minor = MoneyUtils.toMinorUnits(amountInput, curr)
        if (minor == null || minor <= 0L) {
            emitMessage("Enter a valid positive amount.")
            return
        }
        viewModelScope.launch {
            repository.saveFundTransaction(
                FundTransaction(
                    id = FinanceEngine.newId(),
                    type = type,
                    amountMinor = minor,
                    date = MoneyUtils.todayIso(),
                    note = if (type == "contribution") "Emergency fund contribution" else "Emergency fund withdrawal",
                ),
                isDemo()
            )
            emitMessage(if (type == "contribution") "Contribution recorded." else "Withdrawal recorded.")
        }
    }

    // ─── Notifications ─────────────────────────────────────────────
    fun clearNotifications() {
        viewModelScope.launch { repository.clearNotifications(isDemo()) }
    }

    // ─── CSV Import / JSON Backup Restore ──────────────────────────
    fun importCsvText(csvContent: String) {
        if (isDemo()) {
            emitMessage("Exit demo mode before importing CSV files.")
            return
        }
        val result = CsvAndBackupUtils.parseTransactionCsv(csvContent, currency())
        if (result.expenses.isEmpty()) {
            emitMessage(result.errors.firstOrNull() ?: "No valid expenses found in CSV.")
            return
        }
        val existingKeys = uiState.value.workspace.expenses.map {
            "${it.date}|${it.amountMinor}|${it.category.lowercase()}|${it.note.trim().lowercase()}"
        }.toSet()
        val unique = result.expenses.filter {
            "${it.date}|${it.amountMinor}|${it.category.lowercase()}|${it.note.trim().lowercase()}" !in existingKeys
        }
        viewModelScope.launch {
            if (unique.isNotEmpty()) repository.saveExpenses(unique, isDemo = false)
            val skipped = result.expenses.size - unique.size
            emitMessage("Imported ${unique.size} expenses (${skipped} duplicates skipped, ${result.ignoredCount} credits ignored).")
        }
    }

    fun restoreBackupJson(jsonContent: String) {
        if (isDemo()) {
            emitMessage("Exit demo mode before restoring a backup.")
            return
        }
        val parsed = CsvAndBackupUtils.parseBackupJson(jsonContent)
        parsed.onSuccess { backup ->
            viewModelScope.launch {
                repository.restoreFromBackup(backup)
                preferences.restoreFinancialSettings(
                    currency = backup.currency,
                    profile = backup.profile,
                    monthlyBudgetMinor = backup.monthlyBudgetMinor,
                    taxReserveRate = backup.taxReserveRate,
                    taxPaidMinor = backup.taxPaidMinor,
                    includeExpectedTaxIncome = backup.includeExpectedTaxIncome,
                    emergencyFundMonthlyTargetMinor = backup.emergencyFundMonthlyTargetMinor,
                )
                emitMessage("Backup restored successfully.")
            }
        }.onFailure {
            emitMessage("Invalid backup JSON file.")
        }
    }

    fun buildBackupJson(): String =
        CsvAndBackupUtils.exportBackupJson(uiState.value.workspace, uiState.value.settings)

    fun buildTransactionsCsv(): String =
        CsvAndBackupUtils.transactionsToCsv(uiState.value.workspace.expenses, currency())

    fun buildFreelancerCsv(): String =
        CsvAndBackupUtils.freelancerToCsv(uiState.value.workspace, currency())

    fun buildTaxCsv(): String {
        val state = uiState.value
        val summary = FinanceEngine.calculateTaxReserve(state.workspace, state.settings)
        return CsvAndBackupUtils.taxReserveToCsv(summary, state.settings.taxReserveRate, state.settings.currency)
    }

    class Factory(
        private val repository: CasheroRepository,
        private val preferences: PreferencesRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CasheroViewModel(repository, preferences) as T
    }
}

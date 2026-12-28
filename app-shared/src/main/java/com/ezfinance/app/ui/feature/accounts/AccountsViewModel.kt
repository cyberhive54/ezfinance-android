package com.ezfinance.app.ui.feature.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.AccountInput
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.BudgetInput
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.data.repository.WalletDeleteMode
import com.ezfinance.app.data.repository.extractBudgetWalletId
import com.ezfinance.app.data.repository.isTransfer
import com.ezfinance.app.data.repository.validateAccountInput
import com.ezfinance.app.data.repository.walletTypeGroup
import com.ezfinance.app.data.repository.withBudgetWalletMarker
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

data class WalletMetrics(
    val monthlyIncome: Double = 0.0,
    val monthlyExpense: Double = 0.0,
    val linkedTransactionCount: Int = 0,
    val recentTransactions: List<TransactionRow> = emptyList(),
    val monthlyBudget: BudgetItem? = null,
)

data class AccountsUiState(
    val accounts: List<Account> = emptyList(),
    val totalByCurrency: Map<String, Double> = emptyMap(),
    val walletMetrics: Map<String, WalletMetrics> = emptyMap(),
    val defaultCurrency: String = "USD",
    val searchQuery: String = "",
    val typeFilter: String = "all",
    val showArchived: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    // Sheet 1: Wallet detail
    val selectedWalletId: String? = null,
    // Sheet 2: Create / Edit wallet (two-step chooser -> dynamic details)
    val showTypeChooser: Boolean = false,
    val showCreate: Boolean = false,
    val editingWalletId: String? = null,
    val editingInitialBalance: Double = 0.0,
    val editingLinkedCount: Int = 0,
    val name: String = "",
    val type: String = "bank",
    val provider: String = "",
    val currency: String = "USD",
    val opening: String = "",
    val last4: String = "",
    val includeInBalance: Boolean = true,
    val isEditingDefaultCash: Boolean = false,
    val formError: String? = null,
    val isSaving: Boolean = false,
    // Overlapping Sheet 3: Set monthly budget for wallet
    val showSetBudget: Boolean = false,
    val budgetWalletId: String? = null,
    val budgetAmount: String = "",
    val existingBudgetId: String? = null,
    val budgetError: String? = null,
    val isSavingBudget: Boolean = false,
    // Delete confirmation modal
    val deleteTargetId: String? = null,
    val isDeleting: Boolean = false,
) {
    val activeWallets: List<Account>
        get() = accounts.filter { it.isActive }

    val archivedWallets: List<Account>
        get() = accounts.filter { !it.isActive }

    val selectedWallet: Account?
        get() = selectedWalletId?.let { id -> accounts.firstOrNull { it.id == id } }

    val deleteTargetWallet: Account?
        get() = deleteTargetId?.let { id -> accounts.firstOrNull { it.id == id } }

    val budgetWallet: Account?
        get() = budgetWalletId?.let { id -> accounts.firstOrNull { it.id == id } }

    val isEditMode: Boolean
        get() = editingWalletId != null

    val isCurrencyLocked: Boolean
        get() = isEditMode && editingLinkedCount > 0
}

private fun formatEditableNumber(value: Double): String {
    if (!value.isFinite()) return ""
    val stripped = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
    return if (stripped == "-0") "0" else stripped
}

class AccountsViewModel(
    private val repository: AccountsRepository,
    private val transactionsRepository: TransactionsRepository = TransactionsRepository(),
    private val budgetRepository: BudgetRepository = BudgetRepository(),
    initialDefaultCurrency: String = "USD",
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AccountsUiState(
            defaultCurrency = initialDefaultCurrency.uppercase().ifBlank { "USD" },
            currency = initialDefaultCurrency.uppercase().ifBlank { "USD" },
        ),
    )
    val uiState: StateFlow<AccountsUiState> = _uiState.asStateFlow()

    fun setDefaultCurrency(currency: String) {
        val code = currency.trim().uppercase().ifBlank { "USD" }
        _uiState.update { state ->
            if (state.defaultCurrency == code) state else state.copy(defaultCurrency = code)
        }
    }

    fun load() {
        _uiState.update { it.copy(isLoading = it.accounts.isEmpty(), error = null) }
        viewModelScope.launch {
            runCatching { repository.ensureDefaultCash(_uiState.value.defaultCurrency) }
            val accountsDef = async { repository.load() }
            val txDef = async { repository.loadPersonalTransactions() }
            val budgetsDef = async { budgetRepository.load() }

            val accountsResult = accountsDef.await()
            val transactions = txDef.await().getOrDefault(emptyList())
            val budgets = budgetsDef.await().getOrNull()?.active.orEmpty()

            val currentMonthPrefix = YearMonth.now().toString()
            val metricsByWallet = accountsResult.getOrNull()?.accounts.orEmpty().associate { wallet ->
                val linked = transactions
                    .filter { it.accountId == wallet.id && it.deletedAt == null }
                    .sortedWith(compareByDescending<TransactionRow> { it.date }.thenByDescending { it.createdAt })
                val monthNonTransfer = linked.filter {
                    it.date.startsWith(currentMonthPrefix) && !isTransfer(it) && it.currency == wallet.currency
                }
                val monthlyIncome = monthNonTransfer.filter { it.direction == "in" }.sumOf { it.amount }
                val monthlyExpense = monthNonTransfer.filter { it.direction == "out" }.sumOf { it.amount }
                val walletBudget = budgets.firstOrNull {
                    extractBudgetWalletId(it.budget.notes) == wallet.id &&
                        it.budget.period == "monthly" &&
                        it.budget.isActive &&
                        it.budget.deletedAt == null
                }
                wallet.id to WalletMetrics(
                    monthlyIncome = monthlyIncome,
                    monthlyExpense = monthlyExpense,
                    linkedTransactionCount = linked.size,
                    recentTransactions = linked.take(5),
                    monthlyBudget = walletBudget,
                )
            }

            _uiState.update { state ->
                accountsResult.fold(
                    onSuccess = { snapshot ->
                        state.copy(
                            accounts = snapshot.accounts,
                            totalByCurrency = snapshot.totalByCurrency,
                            walletMetrics = metricsByWallet,
                            isLoading = false,
                            error = null,
                        )
                    },
                    onFailure = { err ->
                        state.copy(
                            isLoading = false,
                            error = err.message ?: "Could not load wallets",
                        )
                    },
                )
            }
        }
    }

    fun onSearchChange(query: String) = _uiState.update { it.copy(searchQuery = query) }

    fun onTypeFilterChange(type: String) = _uiState.update { it.copy(typeFilter = type) }

    fun toggleShowArchived() = _uiState.update { it.copy(showArchived = !it.showArchived) }

    fun openDetail(walletId: String) = _uiState.update { it.copy(selectedWalletId = walletId) }

    fun closeDetail() = _uiState.update { it.copy(selectedWalletId = null) }

    /** Add wallet entry point: step 1 opens the compact 4-type chooser sheet. */
    fun openCreate() = _uiState.update { state ->
        state.copy(
            showTypeChooser = true,
            showCreate = false,
            editingWalletId = null,
            editingInitialBalance = 0.0,
            editingLinkedCount = 0,
            name = "",
            type = "bank",
            provider = "",
            currency = state.defaultCurrency.ifBlank { "USD" },
            opening = "",
            last4 = "",
            includeInBalance = true,
            isEditingDefaultCash = false,
            formError = null,
        )
    }

    /** Step 2: pick one of the 4 wallet types and open its dynamic details form. */
    fun pickCreateType(type: String) = _uiState.update { state ->
        val group = walletTypeGroup(type)
        state.copy(
            showTypeChooser = false,
            showCreate = true,
            editingWalletId = null,
            editingInitialBalance = 0.0,
            editingLinkedCount = 0,
            name = "",
            type = group,
            provider = "",
            currency = state.defaultCurrency.ifBlank { "USD" },
            opening = "",
            last4 = "",
            includeInBalance = true,
            isEditingDefaultCash = false,
            formError = null,
        )
    }

    /** Back from step 2 to the type chooser. */
    fun backToTypeChooser() = _uiState.update { state ->
        state.copy(
            showCreate = false,
            showTypeChooser = true,
            editingWalletId = null,
            editingInitialBalance = 0.0,
            editingLinkedCount = 0,
            name = "",
            provider = "",
            opening = "",
            last4 = "",
            includeInBalance = true,
            isEditingDefaultCash = false,
            formError = null,
        )
    }

    fun openEdit(wallet: Account) = _uiState.update { state ->
        val linkedCount = state.walletMetrics[wallet.id]?.linkedTransactionCount ?: 0
        val group = walletTypeGroup(wallet.type)
        state.copy(
            showTypeChooser = false,
            showCreate = true,
            editingWalletId = wallet.id,
            editingInitialBalance = wallet.balance,
            editingLinkedCount = linkedCount,
            name = wallet.name,
            type = group,
            provider = if (group == "wallet") wallet.institution.orEmpty() else "",
            currency = wallet.currency.uppercase(),
            opening = formatEditableNumber(wallet.balance),
            last4 = wallet.last4.orEmpty(),
            includeInBalance = wallet.includeInBalance,
            isEditingDefaultCash = wallet.isDefaultCash,
            formError = null,
        )
    }

    fun closeCreate() = _uiState.update {
        it.copy(
            showTypeChooser = false,
            showCreate = false,
            editingWalletId = null,
            editingLinkedCount = 0,
            isEditingDefaultCash = false,
            formError = null,
        )
    }

    fun onNameChange(value: String) = _uiState.update { it.copy(name = value, formError = null) }

    fun onTypeChange(value: String) = _uiState.update { state ->
        if (state.isEditingDefaultCash) state
        else state.copy(type = walletTypeGroup(value), formError = null)
    }

    fun onProviderChange(value: String) = _uiState.update {
        it.copy(provider = value, formError = null)
    }

    fun onIncludeInBalanceChange(value: Boolean) = _uiState.update {
        it.copy(includeInBalance = value)
    }

    fun onCurrencyChange(value: String) = _uiState.update { state ->
        if (state.isCurrencyLocked) state
        else state.copy(currency = value.uppercase(), formError = null)
    }

    fun onOpeningChange(value: String) = _uiState.update { it.copy(opening = value, formError = null) }

    fun onLast4Change(value: String) = _uiState.update {
        val clean = value.filter { ch -> ch.isDigit() }.take(4)
        it.copy(last4 = clean, formError = null)
    }

    fun saveWallet() {
        val state = _uiState.value
        val parsedAmount = if (state.opening.isBlank()) {
            if (state.isEditMode) state.editingInitialBalance else 0.0
        } else {
            state.opening.trim().toDoubleOrNull()
        }
        val needsLast4 = state.type == "bank" || state.type == "credit" ||
            com.ezfinance.app.data.repository.requiresLast4ForWalletType(state.type)
        val cleanLast4 = if (needsLast4) state.last4.trim() else ""
        val message = validateAccountInput(
            name = state.name,
            type = state.type,
            currency = state.currency,
            last4 = cleanLast4.takeIf { it.isNotEmpty() },
            requireLast4IfBankOrCard = true,
        )
            ?: when {
                parsedAmount == null -> if (state.isEditMode) "Adjusted balance must be a number" else "Opening balance must be a number"
                !parsedAmount.isFinite() -> "Enter a valid amount"
                else -> null
            }
        if (message != null) {
            _uiState.update { it.copy(formError = message) }
            return
        }
        val amount = parsedAmount ?: 0.0
        val editId = state.editingWalletId

        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val providerInstitution = if (state.type == "wallet") {
                state.provider.trim().takeIf { it.isNotEmpty() }
            } else {
                null
            }
            if (editId == null) {
                repository.create(
                    AccountInput(
                        name = state.name,
                        type = state.type,
                        currency = state.currency,
                        openingBalance = amount,
                        institution = providerInstitution,
                        last4 = cleanLast4.takeIf { it.isNotEmpty() },
                        requireLast4 = true,
                        includeInBalance = state.includeInBalance,
                    ),
                ).fold(
                    onSuccess = {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                showCreate = false,
                                showTypeChooser = false,
                                editingWalletId = null,
                            )
                        }
                        load()
                    },
                    onFailure = { err ->
                        _uiState.update { current ->
                            current.copy(isSaving = false, formError = err.message ?: "Could not add wallet")
                        }
                    },
                )
            } else {
                val existing = state.accounts.firstOrNull { it.id == editId }
                if (existing == null) {
                    _uiState.update { it.copy(isSaving = false, formError = "Wallet not found") }
                    return@launch
                }
                val finalCurrency = if (state.isCurrencyLocked) existing.currency else state.currency
                val finalInstitution = if (state.type == "wallet") providerInstitution else existing.institution
                val updateResult = repository.update(
                    id = editId,
                    input = AccountInput(
                        name = state.name,
                        type = state.type,
                        currency = finalCurrency,
                        openingBalance = existing.openingBalance,
                        institution = finalInstitution,
                        notes = existing.notes,
                        last4 = if (needsLast4) cleanLast4 else null,
                        requireLast4 = true,
                        includeInBalance = state.includeInBalance,
                    ),
                )
                if (updateResult.isFailure) {
                    _uiState.update { current ->
                        current.copy(
                            isSaving = false,
                            formError = updateResult.exceptionOrNull()?.message ?: "Could not update wallet",
                        )
                    }
                    return@launch
                }
                // Balance adjustment creates an explicit transaction entry counting toward Income or Expense.
                val delta = amount - state.editingInitialBalance
                if (kotlin.math.abs(delta) >= 0.005) {
                    val adjResult = transactionsRepository.createBalanceAdjustment(
                        accountId = editId,
                        currentBalance = state.editingInitialBalance,
                        targetBalance = amount,
                        date = LocalDate.now().toString(),
                    )
                    if (adjResult.isFailure) {
                        _uiState.update { current ->
                            current.copy(
                                isSaving = false,
                                formError = adjResult.exceptionOrNull()?.message ?: "Could not log balance adjustment",
                            )
                        }
                        return@launch
                    }
                }
                _uiState.update { it.copy(isSaving = false, showCreate = false, showTypeChooser = false, editingWalletId = null) }
                load()
            }
        }
    }

    // ── Set Budget overlapping sheet ────────────────────────────────────────────────────────

    fun openSetBudget(wallet: Account) {
        val existing = _uiState.value.walletMetrics[wallet.id]?.monthlyBudget
        _uiState.update {
            it.copy(
                showSetBudget = true,
                budgetWalletId = wallet.id,
                existingBudgetId = existing?.budget?.id,
                budgetAmount = existing?.budget?.amount?.let(::formatEditableNumber).orEmpty(),
                budgetError = null,
                isSavingBudget = false,
            )
        }
    }

    fun closeSetBudget() = _uiState.update {
        it.copy(showSetBudget = false, budgetWalletId = null, existingBudgetId = null, budgetError = null)
    }

    fun onBudgetAmountChange(value: String) = _uiState.update {
        it.copy(budgetAmount = value, budgetError = null)
    }

    fun saveWalletBudget() {
        val state = _uiState.value
        val wallet = state.budgetWallet ?: return
        val amount = state.budgetAmount.trim().toDoubleOrNull()
        if (amount == null || !amount.isFinite() || amount <= 0.0) {
            _uiState.update { it.copy(budgetError = "Monthly budget must be greater than zero") }
            return
        }
        _uiState.update { it.copy(isSavingBudget = true, budgetError = null) }
        viewModelScope.launch {
            val existing = state.walletMetrics[wallet.id]?.monthlyBudget?.budget
            val input = BudgetInput(
                name = existing?.name ?: "${wallet.name} budget",
                amount = amount,
                currency = wallet.currency,
                period = "monthly",
                startDate = null,
                endDate = null,
                categoryId = null,
                parentId = null,
                rollover = existing?.rollover ?: false,
                recurring = existing?.recurring ?: true,
                notes = withBudgetWalletMarker(wallet.id, existing?.notes),
            )
            val result = if (state.existingBudgetId == null) {
                budgetRepository.create(input)
            } else {
                budgetRepository.update(state.existingBudgetId, input)
            }
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSavingBudget = false,
                            showSetBudget = false,
                            budgetWalletId = null,
                            existingBudgetId = null,
                        )
                    }
                    load()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isSavingBudget = false, budgetError = err.message ?: "Could not save budget")
                    }
                },
            )
        }
    }

    // ── Delete / Archive / Restore ──────────────────────────────────────────────────────────

    fun requestDelete(walletId: String) = _uiState.update {
        it.copy(deleteTargetId = walletId, isDeleting = false)
    }

    fun cancelDelete() = _uiState.update { it.copy(deleteTargetId = null, isDeleting = false) }

    fun confirmDelete(mode: WalletDeleteMode) {
        val targetId = _uiState.value.deleteTargetId ?: return
        _uiState.update { it.copy(isDeleting = true) }
        viewModelScope.launch {
            repository.deleteWallet(targetId, mode).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isDeleting = false,
                            deleteTargetId = null,
                            selectedWalletId = null,
                        )
                    }
                    load()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isDeleting = false,
                            deleteTargetId = null,
                            error = err.message ?: "Could not update wallet",
                        )
                    }
                },
            )
        }
    }

    fun restoreWallet(walletId: String) {
        viewModelScope.launch {
            repository.setActive(walletId, true).fold(
                onSuccess = { load() },
                onFailure = { err ->
                    _uiState.update { it.copy(error = err.message ?: "Could not restore wallet") }
                },
            )
        }
    }
}

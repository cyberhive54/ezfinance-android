package com.ezfinance.app.ui.feature.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.BudgetInput
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.repository.BudgetSnapshot
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.RolloverPreview
import com.ezfinance.app.data.repository.TaxonomyRepository
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.data.repository.budgetScopeMarkers
import com.ezfinance.app.data.repository.extractBudgetGroupId
import com.ezfinance.app.data.repository.extractBudgetGroupName
import com.ezfinance.app.data.repository.extractBudgetWalletId
import com.ezfinance.app.data.repository.isDirectGroup
import com.ezfinance.app.data.repository.matchingBudgetEntries
import com.ezfinance.app.data.repository.nextPeriodRange
import com.ezfinance.app.data.repository.rolloverPreview
import com.ezfinance.app.data.repository.stripBudgetScopeMarkers
import com.ezfinance.app.data.repository.validateBudgetInput
import com.ezfinance.app.data.repository.withBudgetScopeMarkers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

enum class BudgetTab(val key: String) { ACTIVE("active"), HISTORY("history") }

enum class BudgetScope(val key: String, val label: String) {
    OVERALL("overall", "Overall"),
    PERSONAL("personal", "Personal"),
    CATEGORY("category", "Category"),
    WALLET("wallet", "Wallet"),
    GROUP("group", "Group"),
}

sealed interface BudgetDrawer {
    data object None : BudgetDrawer
    data object Create : BudgetDrawer
    data class Edit(val id: String) : BudgetDrawer
    data class View(val id: String) : BudgetDrawer
    data class Rollover(val id: String) : BudgetDrawer
}

data class BudgetKpis(
    val budgeted: Map<String, Double>,
    val spent: Map<String, Double>,
    val remaining: Map<String, Double>,
    val overCount: Int,
)

data class BudgetUiState(
    val snapshot: BudgetSnapshot? = null,
    val categories: List<CategoryRow> = emptyList(),
    val wallets: List<Account> = emptyList(),
    val groups: List<GroupSummary> = emptyList(),
    val recentEntriesByBudget: Map<String, List<TransactionRow>> = emptyMap(),
    val defaultCurrency: String = "USD",
    val isLoading: Boolean = false,
    val error: String? = null,
    val tab: String = BudgetTab.ACTIVE.key,
    val scopeFilter: String = "all",
    val drawer: BudgetDrawer = BudgetDrawer.None,
    val name: String = "",
    val amount: String = "",
    val currency: String = "USD",
    val scopeType: String = BudgetScope.OVERALL.key,
    val period: String = "monthly",
    val startDate: String = "",
    val endDate: String = "",
    val categoryId: String = "",
    val parentId: String = "",
    val walletId: String = "",
    val groupId: String = "",
    val groupName: String = "",
    val notes: String = "",
    val rolloverEnabled: Boolean = false,
    val recurring: Boolean = false,
    val showAdvanced: Boolean = false,
    val formError: String? = null,
    val isSaving: Boolean = false,
    val rolloverAmount: String = "",
    val rolloverPreview: RolloverPreview? = null,
    val today: String = LocalDate.now().toString(),
    val wizard: BudgetWizardState? = null,
    val feedbackMessage: String? = null,
)

/** Pure projection: amounts stay separated by currency, never summed across currencies. */
fun budgetKpisFor(items: List<BudgetItem>): BudgetKpis {
    val budgeted = LinkedHashMap<String, Double>()
    val spent = LinkedHashMap<String, Double>()
    var over = 0
    for (item in items) {
        val currency = item.budget.currency
        budgeted[currency] = (budgeted[currency] ?: 0.0) + item.budget.amount
        spent[currency] = (spent[currency] ?: 0.0) + item.spent
        if (item.spent > item.budget.amount) over++
    }
    return BudgetKpis(
        budgeted = budgeted,
        spent = spent,
        remaining = budgeted.mapValues { (currency, amount) -> amount - (spent[currency] ?: 0.0) },
        overCount = over,
    )
}

fun budgetKpis(snapshot: BudgetSnapshot): BudgetKpis = budgetKpisFor(snapshot.active)

fun itemsForTab(snapshot: BudgetSnapshot?, tab: String): List<BudgetItem> = when (tab) {
    BudgetTab.HISTORY.key -> snapshot?.history ?: emptyList()
    else -> snapshot?.active ?: emptyList()
}

fun budgetScopeOf(item: BudgetItem): BudgetScope {
    val markers = budgetScopeMarkers(item.budget.notes)
    return when {
        markers.groupId != null -> BudgetScope.GROUP
        markers.walletId != null -> BudgetScope.WALLET
        markers.personal -> BudgetScope.PERSONAL
        item.budget.categoryId != null -> BudgetScope.CATEGORY
        else -> BudgetScope.OVERALL
    }
}

fun budgetInputFrom(state: BudgetUiState): BudgetInput? {
    val amount = state.amount.toDoubleOrNull() ?: return null
    val isCustom = state.period == "custom"
    val effectiveCategoryId = if (state.scopeType == BudgetScope.CATEGORY.key) {
        state.categoryId.trim().takeIf { it.isNotBlank() }
    } else null
    val effectiveWalletId = if (state.scopeType == BudgetScope.WALLET.key) {
        state.walletId.trim().takeIf { it.isNotBlank() }
    } else null
    val effectiveGroupId = if (state.scopeType == BudgetScope.GROUP.key) {
        state.groupId.trim().takeIf { it.isNotBlank() }
    } else null
    val effectiveGroupName = if (state.scopeType == BudgetScope.GROUP.key) {
        state.groupName.trim().takeIf { it.isNotBlank() }
    } else null
    return BudgetInput(
        name = state.name.trim(),
        amount = amount,
        currency = state.currency.trim().uppercase(),
        period = state.period,
        startDate = if (isCustom) state.startDate.trim().takeIf { it.isNotBlank() } else null,
        endDate = if (isCustom) state.endDate.trim().takeIf { it.isNotBlank() } else null,
        categoryId = effectiveCategoryId,
        parentId = state.parentId.trim().takeIf { it.isNotBlank() },
        rollover = !isCustom && state.rolloverEnabled,
        recurring = !isCustom && state.recurring,
        notes = withBudgetScopeMarkers(
            notes = state.notes,
            walletId = effectiveWalletId,
            personal = state.scopeType == BudgetScope.PERSONAL.key,
            groupId = effectiveGroupId,
            groupName = effectiveGroupName,
        ),
    )
}

fun validateBudgetForm(state: BudgetUiState): String? {
    if (state.amount.toDoubleOrNull() == null) return "Amount must be a number"
    if (state.scopeType == BudgetScope.CATEGORY.key && state.categoryId.isBlank()) {
        return "Choose a category for this category budget"
    }
    if (state.scopeType == BudgetScope.WALLET.key && state.walletId.isBlank()) {
        return "Choose a wallet for this wallet budget"
    }
    if (state.scopeType == BudgetScope.GROUP.key && state.groupId.isBlank()) {
        return "Choose a group for this group budget"
    }
    val input = budgetInputFrom(state) ?: return "Amount must be a number"
    return validateBudgetInput(input)
}

/** Preview is pure and instant: no write, no coroutine, no stale result on every keystroke. */
fun rolloverPreviewFrom(state: BudgetUiState, id: String): RolloverPreview? {
    val item = state.snapshot?.active?.firstOrNull { it.budget.id == id } ?: return null
    val rollover = state.rolloverAmount.toDoubleOrNull() ?: return null
    return rolloverPreview(item.budget, item.spent, rollover, nextPeriodRange(item.budget, state.today))
}

private fun formatBudgetAmount(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString().let { if (it == "-0") "0" else it }

class BudgetViewModel(
    private val repository: BudgetRepository,
    private val taxonomyRepository: TaxonomyRepository = TaxonomyRepository(),
    private val accountsRepository: AccountsRepository = AccountsRepository(),
    private val transactionsRepository: TransactionsRepository = TransactionsRepository(),
    private val groupsRepository: GroupsRepository = GroupsRepository(),
    initialDefaultCurrency: String = "USD",
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        BudgetUiState(
            defaultCurrency = initialDefaultCurrency.uppercase().ifBlank { "USD" },
            currency = initialDefaultCurrency.uppercase().ifBlank { "USD" },
        ),
    )
    val uiState: StateFlow<BudgetUiState> = _uiState.asStateFlow()

    fun setDefaultCurrency(currency: String) {
        val code = currency.trim().uppercase().ifBlank { "USD" }
        _uiState.update { if (it.defaultCurrency == code) it else it.copy(defaultCurrency = code) }
    }

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val snapshotJob = async { repository.load() }
            val catsJob = async { taxonomyRepository.loadCategories("expense").getOrDefault(emptyList()) }
            val walletsJob = async { accountsRepository.load().getOrNull()?.accounts.orEmpty() }
            val txJob = async { transactionsRepository.loadAllPersonalEntries().getOrDefault(emptyList()) }
            val groupsJob = async { groupsRepository.load().getOrDefault(emptyList()) }

            val snapshotResult = snapshotJob.await()
            val cats = catsJob.await()
            val wallets = walletsJob.await()
            val txs = txJob.await()
            val groups = groupsJob.await()
                .filter { !it.archived && !it.isDirectGroup() }
                .sortedBy { it.name.lowercase() }

            snapshotResult.fold(
                onSuccess = { snapshot ->
                    val today = _uiState.value.today
                    val recentMap = (snapshot.active + snapshot.history).associate { item ->
                        val matching = matchingBudgetEntries(item.budget, txs, today)
                            .sortedByDescending { it.date }
                            .take(6)
                        item.budget.id to matching
                    }
                    _uiState.update {
                        it.copy(
                            snapshot = snapshot,
                            categories = cats,
                            wallets = wallets,
                            groups = groups,
                            recentEntriesByBudget = recentMap,
                            isLoading = false,
                            error = null,
                        )
                    }
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = failure.message ?: "Could not load budgets")
                    }
                },
            )
        }
    }

    fun selectTab(tab: String) = _uiState.update { it.copy(tab = tab) }
    fun selectScopeFilter(filter: String) = _uiState.update { it.copy(scopeFilter = filter) }

    fun openCreate() = _uiState.update {
        it.copy(
            drawer = BudgetDrawer.Create,
            wizard = newBudgetWizardState(),
            formError = null,
        )
    }

    fun openEdit(item: BudgetItem) = _uiState.update { state ->
        val markers = budgetScopeMarkers(item.budget.notes)
        val walletId = markers.walletId.orEmpty()
        val groupId = markers.groupId.orEmpty()
        val groupName = markers.groupName
            ?: state.groups.firstOrNull { it.id == groupId }?.name
            ?: ""
        val scope = when {
            groupId.isNotBlank() -> BudgetScope.GROUP.key
            walletId.isNotBlank() -> BudgetScope.WALLET.key
            markers.personal -> BudgetScope.PERSONAL.key
            !item.budget.categoryId.isNullOrBlank() -> BudgetScope.CATEGORY.key
            else -> BudgetScope.OVERALL.key
        }
        val lockedCurrency = when (scope) {
            BudgetScope.WALLET.key -> state.wallets.firstOrNull { it.id == walletId }?.currency ?: item.budget.currency
            BudgetScope.GROUP.key -> state.groups.firstOrNull { it.id == groupId }?.currency ?: item.budget.currency
            else -> item.budget.currency
        }
        val today = LocalDate.now()
        state.copy(
            drawer = BudgetDrawer.Edit(item.budget.id),
            name = item.budget.name,
            amount = formatBudgetAmount(item.budget.amount),
            currency = lockedCurrency,
            scopeType = scope,
            period = item.budget.period.ifBlank { "monthly" },
            startDate = item.budget.startDate.orEmpty().ifBlank { today.toString() },
            endDate = item.budget.endDate.orEmpty().ifBlank { today.plusDays(30).toString() },
            categoryId = item.budget.categoryId.orEmpty(),
            parentId = item.budget.parentId.orEmpty(),
            walletId = walletId,
            groupId = groupId,
            groupName = groupName,
            notes = stripBudgetScopeMarkers(item.budget.notes),
            rolloverEnabled = item.budget.rollover,
            recurring = item.budget.recurring,
            showAdvanced = false,
            wizard = null,
            formError = null,
        )
    }

    fun openView(id: String) = _uiState.update { it.copy(drawer = BudgetDrawer.View(id), wizard = null) }

    fun openRollover(id: String) = _uiState.update {
        it.copy(drawer = BudgetDrawer.Rollover(id), rolloverAmount = "0", rolloverPreview = null, wizard = null)
    }

    fun closeDrawer() = _uiState.update {
        it.copy(drawer = BudgetDrawer.None, formError = null, rolloverPreview = null, wizard = null)
    }

    fun clearFeedback() = _uiState.update { it.copy(feedbackMessage = null) }

    fun wizardSelectScope(scope: BudgetWizardScope) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        val today = LocalDate.now().toString()
        val next = if (wizard.scope == scope) {
            wizard.copy(step = 2, direction = -1, error = null)
        } else {
            wizardInitScope(wizard, scope, today, state.defaultCurrency)
        }
        state.copy(wizard = next)
    }

    fun wizardSetCategoryQuery(query: String) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = wizard.copy(categoryQuery = query, error = null))
    }

    fun wizardToggleCategory(category: CategoryRow) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        val today = LocalDate.now().toString()
        state.copy(wizard = updateWizardCategoryToggle(wizard, category, today, state.defaultCurrency))
    }

    fun wizardSelectWallet(wallet: Account) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = applyWizardWalletSelection(wizard, wallet))
    }

    fun wizardSelectGroup(group: GroupSummary) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = applyWizardGroupSelection(wizard, group))
    }

    fun wizardUpdateSingleName(value: String) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(
            wizard = wizardUpdateSingleDraft(wizard) { draft ->
                draft.copy(name = value.take(80))
            },
        )
    }

    fun wizardUpdateSingleDraftCurrency(value: String) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        val scope = wizard.scope
        if (scope == BudgetWizardScope.WALLET || scope == BudgetWizardScope.GROUP) return@update state
        state.copy(
            wizard = wizardUpdateSingleDraft(wizard) { draft ->
                draft.copy(currency = value.uppercase())
            },
        )
    }

    fun wizardOnName(value: String) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = wizardUpdateActiveDraft(wizard) { it.copy(name = value.take(80)) })
    }

    fun wizardOnAmount(value: String) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = wizardUpdateActiveDraft(wizard) { it.copy(amount = value) })
    }

    fun wizardOnNotes(value: String) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = wizardUpdateActiveDraft(wizard) { it.copy(notes = value.take(500)) })
    }

    fun wizardOnRecurring(value: Boolean) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(
            wizard = wizardUpdateActiveDraft(wizard) { draft ->
                if (draft.period == "custom") draft else draft.copy(recurring = value)
            },
        )
    }

    fun wizardOnCurrency(value: String) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        val scope = wizard.scope
        if (scope == BudgetWizardScope.WALLET || scope == BudgetWizardScope.GROUP) return@update state
        state.copy(wizard = wizardUpdateActiveDraft(wizard) { it.copy(currency = value.uppercase()) })
    }

    fun wizardSetPeriod(period: String) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        val today = LocalDate.now().toString()
        state.copy(wizard = updateWizardPeriod(wizard, period, today))
    }

    fun wizardOnStartDate(value: String) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = wizardUpdateActiveDraft(wizard) { it.copy(startDate = value) })
    }

    fun wizardOnEndDate(value: String) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = wizardUpdateActiveDraft(wizard) { it.copy(endDate = value) })
    }

    fun wizardSetActive(uid: String) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = wizardSetActiveState(wizard, uid))
    }

    fun wizardSetRollover(enabled: Boolean) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = wizard.copy(advanced = wizard.advanced.copy(rolloverEnabled = enabled), error = null))
    }

    fun wizardSetParentId(id: String) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = wizard.copy(advanced = wizard.advanced.copy(parentId = id), error = null))
    }

    fun wizardBack() = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = wizardBackState(wizard))
    }

    fun wizardNext() = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = wizardNextState(wizard))
    }

    fun wizardJumpTo(step: Int) = _uiState.update { state ->
        val wizard = state.wizard ?: return@update state
        state.copy(wizard = wizardJumpState(wizard, step))
    }

    fun wizardCreate() {
        val state = _uiState.value
        val wizard = state.wizard ?: return
        if (wizard.isSubmitting) return
        val failed = wizard.budgets.firstOrNull { wizardValidateDraft(it, wizard.scope) != null }
        if (failed != null) {
            val message = wizardValidateDraft(failed, wizard.scope)
            _uiState.update { current ->
                current.copy(
                    wizard = wizard.copy(activeBudgetUid = failed.uid, step = 3, direction = -1, error = message),
                )
            }
            return
        }
        val categoryNames = state.categories.associate { it.id to it.name }
        val inputs = wizardBudgetInputs(wizard, categoryNames)
        if (inputs.isEmpty()) {
            _uiState.update { it.copy(wizard = wizard.copy(error = "Budget details are missing.")) }
            return
        }
        _uiState.update { it.copy(wizard = wizard.copy(isSubmitting = true, error = null)) }
        viewModelScope.launch {
            var created = 0
            var failure: Throwable? = null
            for (input in inputs) {
                val result = repository.create(input)
                if (result.isSuccess) {
                    created += 1
                } else {
                    failure = result.exceptionOrNull()
                    break
                }
            }
            if (failure != null) {
                val message = failure.message ?: "Could not save budget"
                _uiState.update { current ->
                    current.copy(
                        wizard = current.wizard?.copy(
                            isSubmitting = false,
                            error = if (created > 0) "Created $created of ${inputs.size}. $message" else message,
                        ),
                    )
                }
                load()
                return@launch
            }
            _uiState.update { current ->
                current.copy(
                    drawer = BudgetDrawer.None,
                    wizard = null,
                    isSaving = false,
                    scopeFilter = "all",
                    tab = BudgetTab.ACTIVE.key,
                    feedbackMessage = if (inputs.size > 1) "${inputs.size} budgets created." else "Budget created.",
                )
            }
            load()
        }
    }

    fun onName(value: String) = _uiState.update { it.copy(name = value, formError = null) }
    fun onAmount(value: String) = _uiState.update { it.copy(amount = value, formError = null) }
    fun onCurrency(value: String) = _uiState.update { state ->
        if ((state.scopeType == BudgetScope.WALLET.key && state.walletId.isNotBlank()) ||
            (state.scopeType == BudgetScope.GROUP.key && state.groupId.isNotBlank())
        ) state
        else state.copy(currency = value.uppercase(), formError = null)
    }

    fun onGroupId(value: String, groupName: String = "", currency: String = "") = _uiState.update { state ->
        state.copy(
            groupId = value,
            groupName = groupName,
            currency = currency.ifBlank { state.currency }.uppercase(),
            formError = null,
        )
    }

    fun onScopeType(scope: String) = _uiState.update { state ->
        val nextWalletId = if (scope == BudgetScope.WALLET.key) {
            state.walletId.ifBlank { state.wallets.firstOrNull { it.isActive }?.id.orEmpty() }
        } else ""
        val nextCategoryId = if (scope == BudgetScope.CATEGORY.key) state.categoryId else ""
        val nextGroupId = if (scope == BudgetScope.GROUP.key) state.groupId else ""
        val nextGroupName = if (scope == BudgetScope.GROUP.key) state.groupName else ""
        val nextCurrency = when {
            scope == BudgetScope.WALLET.key && nextWalletId.isNotBlank() ->
                state.wallets.firstOrNull { it.id == nextWalletId }?.currency ?: state.currency
            scope == BudgetScope.GROUP.key && nextGroupId.isNotBlank() ->
                state.groups.firstOrNull { it.id == nextGroupId }?.currency ?: state.currency
            else -> state.currency
        }
        state.copy(
            scopeType = scope,
            walletId = nextWalletId,
            groupId = nextGroupId,
            groupName = nextGroupName,
            categoryId = nextCategoryId,
            currency = nextCurrency,
            formError = null,
        )
    }

    fun onCategoryId(value: String) = _uiState.update { it.copy(categoryId = value, formError = null) }

    fun onWalletId(value: String) = _uiState.update { state ->
        val walletCurrency = state.wallets.firstOrNull { it.id == value }?.currency ?: state.currency
        state.copy(walletId = value, currency = walletCurrency, formError = null)
    }

    fun onPeriod(value: String) = _uiState.update { state ->
        val today = LocalDate.now()
        if (value == "custom") {
            state.copy(
                period = value,
                startDate = state.startDate.ifBlank { today.toString() },
                endDate = state.endDate.ifBlank { today.plusDays(30).toString() },
                recurring = false,
                rolloverEnabled = false,
                formError = null,
            )
        } else {
            state.copy(period = value, formError = null)
        }
    }

    fun onStartDate(value: String) = _uiState.update { it.copy(startDate = value, formError = null) }
    fun onEndDate(value: String) = _uiState.update { it.copy(endDate = value, formError = null) }
    fun onParentId(value: String) = _uiState.update { it.copy(parentId = value, formError = null) }
    fun onNotes(value: String) = _uiState.update { it.copy(notes = value, formError = null) }
    fun onRolloverEnabled(value: Boolean) = _uiState.update { it.copy(rolloverEnabled = value) }
    fun onRecurring(value: Boolean) = _uiState.update { it.copy(recurring = value) }
    fun toggleAdvanced() = _uiState.update { it.copy(showAdvanced = !it.showAdvanced) }

    fun onRolloverAmount(value: String) = _uiState.update { state ->
        val id = (state.drawer as? BudgetDrawer.Rollover)?.id
        state.copy(
            rolloverAmount = value,
            rolloverPreview = id?.let { rolloverPreviewFrom(state.copy(rolloverAmount = value), it) },
        )
    }

    fun save() {
        val state = _uiState.value
        val message = validateBudgetForm(state)
        if (message != null) {
            _uiState.update { it.copy(formError = message) }
            return
        }
        val input = budgetInputFrom(state) ?: return
        val editing = (state.drawer as? BudgetDrawer.Edit)?.id
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val result = if (editing == null) repository.create(input) else repository.update(editing, input)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, drawer = BudgetDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isSaving = false, formError = failure.message ?: "Could not save budget")
                    }
                },
            )
        }
    }

    fun remove(id: String) {
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.softDelete(id).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, drawer = BudgetDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isSaving = false, formError = failure.message ?: "Could not remove budget")
                    }
                },
            )
        }
    }

    fun applyRollover(id: String) {
        val rollover = _uiState.value.rolloverAmount.toDoubleOrNull()
        if (rollover == null) {
            _uiState.update { it.copy(formError = "Rollover must be a number") }
            return
        }
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.rollover(id, rollover).fold(
                onSuccess = {
                    _uiState.update { current ->
                        current.copy(isSaving = false, drawer = BudgetDrawer.None, rolloverPreview = null)
                    }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isSaving = false, formError = failure.message ?: "Could not roll over budget")
                    }
                },
            )
        }
    }
}

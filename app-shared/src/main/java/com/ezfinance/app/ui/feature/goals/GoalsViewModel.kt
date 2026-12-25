package com.ezfinance.app.ui.feature.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.GoalInput
import com.ezfinance.app.data.model.GoalRow
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.DerivedGoalStatus
import com.ezfinance.app.data.repository.GoalItem
import com.ezfinance.app.data.repository.GoalsRepository
import com.ezfinance.app.data.repository.GoalsSnapshot
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.data.repository.isSavingsPot
import com.ezfinance.app.data.repository.stripSavingsPotMarker
import com.ezfinance.app.data.repository.validateGoalInput
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class GoalSection { ACTIVE, COMPLETED, ARCHIVED }

enum class GoalAction { ARCHIVE, UNARCHIVE, DELETE }

enum class GoalsTab(val key: String, val label: String) {
    GOALS("goals", "Goals"),
    SAVINGS("savings", "Savings Pots"),
}

sealed interface GoalDrawer {
    data object None : GoalDrawer
    data object Create : GoalDrawer
    data class Edit(val id: String) : GoalDrawer
    data class Detail(val id: String) : GoalDrawer
    data class Contribute(val id: String) : GoalDrawer
    data class Action(val id: String, val action: GoalAction) : GoalDrawer
}

data class GoalKpis(
    val target: Map<String, Double>,
    val saved: Map<String, Double>,
    val remaining: Map<String, Double>,
    val activeCount: Int,
)

data class GoalsUiState(
    val snapshot: GoalsSnapshot? = null,
    val wallets: List<Account> = emptyList(),
    val defaultCurrency: String = "USD",
    val activeTab: String = GoalsTab.GOALS.key,
    val isLoading: Boolean = false,
    val error: String? = null,
    val sort: String = "deadline",
    val drawer: GoalDrawer = GoalDrawer.None,
    val isSavingsPot: Boolean = false,
    val name: String = "",
    val target: String = "",
    val currency: String = "USD",
    val startDate: String = "",
    val endDate: String = "",
    val priorityId: String = "",
    val notes: String = "",
    val color: String = "#0A84FF",
    val icon: String = "target",
    val contributionAmount: String = "",
    val contributionMode: String = "add",
    val contributionWalletId: String = "",
    val linkedEntryId: String = "",
    val linkedDate: String = LocalDate.now().toString(),
    val formError: String? = null,
    val isSaving: Boolean = false,
    val today: String = LocalDate.now().toString(),
)

val GOAL_SORT_OPTIONS = listOf(
    "deadline" to "Deadline (soonest)",
    "priority" to "Priority",
    "progress-asc" to "Progress: low to high",
    "progress-desc" to "Progress: high to low",
    "amount-desc" to "Amount: high to low",
    "amount-asc" to "Amount: low to high",
    "remaining-desc" to "Remaining: high to low",
    "remaining-asc" to "Remaining: low to high",
    "created" to "Recently created",
)

/** Nine web-parity sorts; missing deadlines and ranks sort last. */
fun sortGoals(goals: List<GoalRow>, sort: String, priorities: List<PriorityRow>): List<GoalRow> {
    val rank = priorities.associate { it.id to it.rank }
    val progress = { goal: GoalRow -> if (goal.targetAmount > 0) goal.currentAmount / goal.targetAmount else 0.0 }
    val remaining = { goal: GoalRow -> goal.targetAmount - goal.currentAmount }
    return when (sort) {
        "priority" -> goals.sortedWith(compareBy { rank[it.priorityId] ?: 999 })
        "progress-asc" -> goals.sortedWith(compareBy(progress))
        "progress-desc" -> goals.sortedWith(compareByDescending(progress))
        "amount-desc" -> goals.sortedByDescending { it.targetAmount }
        "amount-asc" -> goals.sortedBy { it.targetAmount }
        "remaining-desc" -> goals.sortedByDescending(remaining)
        "remaining-asc" -> goals.sortedBy(remaining)
        "created" -> goals.sortedByDescending { it.createdAt }
        else -> goals.sortedBy { it.endDate ?: "9999" }
    }
}

fun daysStatus(goal: GoalRow, today: String): String {
    if (goal.status == "archived" || goal.deletedAt != null) return "Archived"
    val start = goal.startDate
    val end = goal.endDate
    return when {
        start != null && start > today -> {
            val days = ChronoUnit.DAYS.between(LocalDate.parse(today), LocalDate.parse(start))
            "Starts in $days ${plural(days)}"
        }
        goal.targetAmount > 0.0 && goal.currentAmount >= goal.targetAmount -> "Goal completed"
        end == null -> if (isSavingsPot(goal)) "Open savings pot" else "No deadline set"
        end == today -> "Due today"
        else -> {
            val days = ChronoUnit.DAYS.between(LocalDate.parse(today), LocalDate.parse(end))
            if (days > 0) "$days ${plural(days)} remaining"
            else "${-days} ${plural(-days)} overdue"
        }
    }
}

private fun plural(days: Long): String = if (days == 1L) "day" else "days"

fun goalSections(items: List<GoalItem>): Map<GoalSection, List<GoalItem>> = buildMap {
    put(GoalSection.ACTIVE, items.filter { it.status != DerivedGoalStatus.COMPLETED && it.status != DerivedGoalStatus.ARCHIVED })
    put(GoalSection.COMPLETED, items.filter { it.status == DerivedGoalStatus.COMPLETED })
    put(GoalSection.ARCHIVED, items.filter { it.status == DerivedGoalStatus.ARCHIVED })
}

fun goalKpis(items: List<GoalItem>): GoalKpis {
    val target = LinkedHashMap<String, Double>()
    val saved = LinkedHashMap<String, Double>()
    var active = 0
    for (item in items) {
        if (item.status == DerivedGoalStatus.ARCHIVED) continue
        val currency = item.goal.currency
        if (item.goal.targetAmount > 0.0) {
            target[currency] = (target[currency] ?: 0.0) + item.goal.targetAmount
        }
        saved[currency] = (saved[currency] ?: 0.0) + item.goal.currentAmount
        if (item.status != DerivedGoalStatus.COMPLETED) active++
    }
    return GoalKpis(
        target = target,
        saved = saved,
        remaining = target.mapValues { (currency, amount) -> (amount - (saved[currency] ?: 0.0)).coerceAtLeast(0.0) },
        activeCount = active,
    )
}

fun goalInputFrom(state: GoalsUiState): GoalInput? {
    val target = if (state.isSavingsPot && state.target.isBlank()) 0.0 else state.target.toDoubleOrNull() ?: return null
    return GoalInput(
        name = state.name.trim(),
        targetAmount = target,
        currency = state.currency.trim().uppercase(),
        startDate = state.startDate.trim().takeIf { it.isNotBlank() },
        endDate = state.endDate.trim().takeIf { it.isNotBlank() },
        priorityId = state.priorityId.trim().takeIf { it.isNotBlank() },
        notes = state.notes.trim().takeIf { it.isNotBlank() },
        color = state.color.trim().takeIf { it.isNotBlank() },
        icon = state.icon.trim().takeIf { it.isNotBlank() },
        isSavingsPot = state.isSavingsPot,
    )
}

fun validateGoalForm(state: GoalsUiState): String? {
    if (!state.isSavingsPot && state.target.toDoubleOrNull() == null) return "Target must be a number"
    if (state.isSavingsPot && state.target.isNotBlank() && state.target.toDoubleOrNull() == null) {
        return "Target must be a number"
    }
    val input = goalInputFrom(state) ?: return "Target must be a number"
    return validateGoalInput(input)
}

fun validateContributionForm(amount: String, mode: String): String? = when {
    amount.toDoubleOrNull() == null -> "Amount must be a number"
    amount.toDoubleOrNull()!! <= 0.0 -> "Amount must be greater than zero"
    mode != "add" && mode != "deduct" -> "Choose a contribution mode"
    else -> null
}

private fun formatGoalNumber(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString().let { if (it == "-0") "0" else it }

class GoalsViewModel(
    private val repository: GoalsRepository,
    private val accountsRepository: AccountsRepository = AccountsRepository(),
    private val transactionsRepository: TransactionsRepository = TransactionsRepository(),
    initialDefaultCurrency: String = "USD",
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        GoalsUiState(
            defaultCurrency = initialDefaultCurrency.uppercase().ifBlank { "USD" },
            currency = initialDefaultCurrency.uppercase().ifBlank { "USD" },
        ),
    )
    val uiState: StateFlow<GoalsUiState> = _uiState.asStateFlow()

    fun setDefaultCurrency(currency: String) {
        val code = currency.trim().uppercase().ifBlank { "USD" }
        _uiState.update { if (it.defaultCurrency == code) it else it.copy(defaultCurrency = code) }
    }

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val snapJob = async { repository.load() }
            val walletsJob = async { accountsRepository.load().getOrNull()?.accounts.orEmpty() }
            val snapResult = snapJob.await()
            val wallets = walletsJob.await()
            snapResult.fold(
                onSuccess = { snapshot ->
                    _uiState.update {
                        it.copy(snapshot = snapshot, wallets = wallets, isLoading = false, error = null)
                    }
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = failure.message ?: "Could not load goals")
                    }
                },
            )
        }
    }

    fun selectTab(tab: String) = _uiState.update { it.copy(activeTab = tab) }
    fun selectSort(sort: String) = _uiState.update { it.copy(sort = sort) }

    fun openCreate() = _uiState.update { state ->
        val isPot = state.activeTab == GoalsTab.SAVINGS.key
        state.copy(
            drawer = GoalDrawer.Create,
            isSavingsPot = isPot,
            name = "",
            target = "",
            currency = state.defaultCurrency,
            startDate = "",
            endDate = "",
            priorityId = "",
            notes = "",
            color = if (isPot) "#34C759" else "#0A84FF",
            icon = if (isPot) "wallet" else "target",
            formError = null,
        )
    }

    fun openEdit(item: GoalItem) = _uiState.update {
        val isPot = isSavingsPot(item.goal)
        it.copy(
            drawer = GoalDrawer.Edit(item.goal.id),
            isSavingsPot = isPot,
            name = item.goal.name,
            target = if (isPot && item.goal.targetAmount <= 0.0) "" else formatGoalNumber(item.goal.targetAmount),
            currency = item.goal.currency,
            startDate = item.goal.startDate.orEmpty(),
            endDate = item.goal.endDate.orEmpty(),
            priorityId = item.goal.priorityId.orEmpty(),
            notes = stripSavingsPotMarker(item.goal.notes),
            color = item.appearance.color.orEmpty().ifBlank { if (isPot) "#34C759" else "#0A84FF" },
            icon = item.appearance.icon.orEmpty().ifBlank { if (isPot) "wallet" else "target" },
            formError = null,
        )
    }

    fun openDetail(id: String) = _uiState.update { it.copy(drawer = GoalDrawer.Detail(id)) }

    fun openContribute(id: String) = _uiState.update {
        it.copy(
            drawer = GoalDrawer.Contribute(id),
            contributionAmount = "",
            contributionMode = "add",
            contributionWalletId = "",
            linkedDate = LocalDate.now().toString(),
            formError = null,
        )
    }

    fun openAction(id: String, action: GoalAction) = _uiState.update {
        it.copy(drawer = GoalDrawer.Action(id, action), formError = null)
    }

    fun closeDrawer() = _uiState.update { it.copy(drawer = GoalDrawer.None, formError = null) }

    fun onIsSavingsPot(value: Boolean) = _uiState.update {
        it.copy(
            isSavingsPot = value,
            icon = if (value && it.icon == "target") "wallet" else if (!value && it.icon == "wallet") "target" else it.icon,
            formError = null,
        )
    }

    fun onName(value: String) = _uiState.update { it.copy(name = value, formError = null) }
    fun onTarget(value: String) = _uiState.update { it.copy(target = value, formError = null) }
    fun onCurrency(value: String) = _uiState.update { it.copy(currency = value.uppercase(), formError = null) }
    fun onStartDate(value: String) = _uiState.update { it.copy(startDate = value, formError = null) }
    fun onEndDate(value: String) = _uiState.update { it.copy(endDate = value, formError = null) }
    fun onPriorityId(value: String) = _uiState.update { it.copy(priorityId = value, formError = null) }
    fun onNotes(value: String) = _uiState.update { it.copy(notes = value, formError = null) }
    fun onColor(value: String) = _uiState.update { it.copy(color = value, formError = null) }
    fun onIcon(value: String) = _uiState.update { it.copy(icon = value, formError = null) }
    fun onContributionAmount(value: String) = _uiState.update { it.copy(contributionAmount = value, formError = null) }
    fun onContributionMode(value: String) = _uiState.update { it.copy(contributionMode = value, formError = null) }
    fun onContributionWalletId(value: String) = _uiState.update { it.copy(contributionWalletId = value, formError = null) }
    fun onLinkedEntryId(value: String) = _uiState.update { it.copy(linkedEntryId = value) }
    fun onLinkedDate(value: String) = _uiState.update { it.copy(linkedDate = value) }

    fun save() {
        val state = _uiState.value
        val message = validateGoalForm(state)
        if (message != null) {
            _uiState.update { it.copy(formError = message) }
            return
        }
        val input = goalInputFrom(state) ?: return
        val editing = (state.drawer as? GoalDrawer.Edit)?.id
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val result = if (editing == null) repository.create(input) else repository.update(editing, input)
            result.fold(
                onSuccess = {
                    _uiState.update { current ->
                        current.copy(
                            isSaving = false,
                            drawer = GoalDrawer.None,
                            activeTab = if (input.isSavingsPot) GoalsTab.SAVINGS.key else GoalsTab.GOALS.key,
                        )
                    }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isSaving = false, formError = failure.message ?: "Could not save goal")
                    }
                },
            )
        }
    }

    fun contribute(id: String) {
        val state = _uiState.value
        val message = validateContributionForm(state.contributionAmount, state.contributionMode)
        if (message != null) {
            _uiState.update { it.copy(formError = message) }
            return
        }
        val amount = state.contributionAmount.toDoubleOrNull() ?: return
        val goalName = state.snapshot?.goals?.firstOrNull { it.goal.id == id }?.goal?.name ?: "Savings"
        val txDate = state.linkedDate.takeIf { it.isNotBlank() } ?: LocalDate.now().toString()

        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val createdTxId = if (state.contributionWalletId.isNotBlank()) {
                val txRes = transactionsRepository.createSavingsTransfer(
                    accountId = state.contributionWalletId,
                    goalId = id,
                    goalName = goalName,
                    amount = amount,
                    isDepositToGoal = state.contributionMode == "add",
                    date = txDate,
                )
                txRes.getOrElse { failure ->
                    _uiState.update { current ->
                        current.copy(isSaving = false, formError = failure.message ?: "Could not record wallet transfer")
                    }
                    return@launch
                }.id
            } else {
                state.linkedEntryId.takeIf { it.isNotBlank() }
            }

            repository.contribute(
                id = id,
                amount = amount,
                mode = state.contributionMode,
                transactionId = createdTxId,
                date = txDate,
            ).fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = GoalDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isSaving = false, formError = failure.message ?: "Could not save contribution")
                    }
                },
            )
        }
    }

    fun setPaused(id: String, paused: Boolean) {
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            repository.setPaused(id, paused).fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = GoalDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isSaving = false, formError = failure.message ?: "Could not update goal")
                    }
                },
            )
        }
    }

    fun confirmAction() {
        val drawer = _uiState.value.drawer as? GoalDrawer.Action ?: return
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val result = when (drawer.action) {
                GoalAction.ARCHIVE -> repository.setStatus(drawer.id, "archived").map { Unit }
                GoalAction.UNARCHIVE -> repository.setStatus(drawer.id, "active").map { Unit }
                GoalAction.DELETE -> repository.softDelete(drawer.id)
            }
            result.fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = GoalDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isSaving = false, formError = failure.message ?: "Could not update goal")
                    }
                },
            )
        }
    }
}

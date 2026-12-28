package com.ezfinance.app.ui.feature.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.repository.BillsRepository
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.repository.BudgetSnapshot
import com.ezfinance.app.data.repository.GoalsRepository
import com.ezfinance.app.data.repository.GoalsSnapshot
import com.ezfinance.app.data.repository.RepoCache
import com.ezfinance.app.data.repository.SubscriptionsRepository
import com.ezfinance.app.data.repository.SubscriptionsSnapshot
import com.ezfinance.app.data.repository.extractBillMeta
import com.ezfinance.app.data.repository.isSavingsPot
import com.ezfinance.app.ui.feature.budget.budgetKpis
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class PlanHubUiState(
    val isLoading: Boolean = true,
    val summary: PlanHubSummary? = null,
    val error: String? = null,
)

/** Pure aggregation for the Plan hub cards; keeps currency totals separated. */
fun buildPlanHubSummary(
    budgetSnapshot: BudgetSnapshot?,
    goalsSnapshot: GoalsSnapshot?,
    bills: List<BillRow>,
    subscriptions: SubscriptionsSnapshot?,
    defaultCurrency: String,
    today: String = LocalDate.now().toString(),
): PlanHubSummary {
    val budgetRemaining = budgetSnapshot?.let { budgetKpis(it).remaining } ?: emptyMap()
    val goals = goalsSnapshot?.goals.orEmpty()
    val targetGoals = goals.filter { !isSavingsPot(it.goal) }
    val pots = goals.filter { isSavingsPot(it.goal) }
    fun savedMap(items: List<com.ezfinance.app.data.repository.GoalItem>): Map<String, Double> {
        val saved = LinkedHashMap<String, Double>()
        for (item in items) {
            if (item.status == com.ezfinance.app.data.repository.DerivedGoalStatus.ARCHIVED) continue
            val currency = item.goal.currency.ifBlank { defaultCurrency }
            saved[currency] = (saved[currency] ?: 0.0) + item.goal.currentAmount
        }
        return saved
    }

    val unpaid = bills.filter { extractBillMeta(it.notes).status != "paid" }
    val overdue = unpaid.count {
        val due = extractBillMeta(it.notes).dueDate
        !due.isNullOrBlank() && due < today
    }
    val unpaidMap = LinkedHashMap<String, Double>()
    if (unpaid.isNotEmpty()) {
        val currency = defaultCurrency.ifBlank { "USD" }
        unpaidMap[currency] = unpaid.sumOf { it.billAmount ?: 0.0 }
    }

    return PlanHubSummary(
        activeBudgetCount = budgetSnapshot?.active?.size ?: 0,
        budgetRemaining = budgetRemaining,
        goalCount = targetGoals.size,
        goalSaved = savedMap(targetGoals),
        savingsCount = pots.size,
        savingsSaved = savedMap(pots),
        billCount = bills.size,
        overdueBillCount = overdue,
        unpaidBillTotal = unpaidMap,
        activeSubscriptionCount = subscriptions?.activeCount ?: 0,
        subscriptionMonthly = subscriptions?.monthlyTotalByCurrency ?: emptyMap(),
    )
}

class PlanHubViewModel(
    private val budgetRepository: BudgetRepository = BudgetRepository(),
    private val goalsRepository: GoalsRepository = GoalsRepository(),
    private val billsRepository: BillsRepository = BillsRepository(),
    private val subscriptionsRepository: SubscriptionsRepository = SubscriptionsRepository(),
    initialDefaultCurrency: String = "INR",
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlanHubUiState())
    val uiState: StateFlow<PlanHubUiState> = _uiState.asStateFlow()
    private var defaultCurrency: String = initialDefaultCurrency.uppercase().ifBlank { "USD" }

    init {
        load()
        viewModelScope.launch {
            RepoCache.invalidationVersion.drop(1).collectLatest { load() }
        }
    }

    fun setDefaultCurrency(currency: String) {
        val code = currency.trim().uppercase().ifBlank { "USD" }
        if (code != defaultCurrency) {
            defaultCurrency = code
            load()
        }
    }

    fun load() {
        val initial = _uiState.value.summary == null
        _uiState.update {
            if (initial) it.copy(isLoading = true, error = null)
            else it.copy(error = null)
        }
        viewModelScope.launch {
            val budgetJob = async { budgetRepository.load() }
            val goalsJob = async { goalsRepository.load() }
            val billsJob = async { billsRepository.load() }
            val subsJob = async { subscriptionsRepository.load() }
            val budgetRes = budgetJob.await()
            val goalsRes = goalsJob.await()
            val billsRes = billsJob.await()
            val subsRes = subsJob.await()
            val failure = listOfNotNull(
                budgetRes.exceptionOrNull(),
                goalsRes.exceptionOrNull(),
                billsRes.exceptionOrNull(),
                subsRes.exceptionOrNull(),
            ).firstOrNull()
            if (failure != null) {
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        error = failure.message ?: "Your Plan data could not be loaded.",
                    )
                }
                return@launch
            }
            val summary = buildPlanHubSummary(
                budgetSnapshot = budgetRes.getOrNull(),
                goalsSnapshot = goalsRes.getOrNull(),
                bills = billsRes.getOrDefault(emptyList()),
                subscriptions = subsRes.getOrNull(),
                defaultCurrency = defaultCurrency,
            )
            _uiState.update { it.copy(isLoading = false, summary = summary, error = null) }
        }
    }
}

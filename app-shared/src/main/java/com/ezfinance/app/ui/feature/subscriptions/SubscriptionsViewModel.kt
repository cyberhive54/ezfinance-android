package com.ezfinance.app.ui.feature.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.repository.EnrichedSubscription
import com.ezfinance.app.data.repository.SubscriptionInput
import com.ezfinance.app.data.repository.SubscriptionsRepository
import com.ezfinance.app.data.repository.SubscriptionsSnapshot
import com.ezfinance.app.data.repository.validateSubscriptionInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class SubscriptionFilterStatus { ALL, ACTIVE, PAUSED, CANCELLED }

data class SubscriptionFormState(
    val editingId: String? = null,
    val name: String = "",
    val amount: String = "",
    val currency: String = "USD",
    val billingCycle: String = "monthly",
    val nextRenewalDate: String = LocalDate.now().plusMonths(1).toString(),
    val walletId: String? = null,
    val categoryId: String? = null,
    val reminderDaysBefore: Int = 3,
    val notes: String = "",
    val color: String = "#0A84FF",
    val icon: String = "repeat",
    val error: String? = null,
) {
    val isEdit: Boolean get() = editingId != null
}

data class LogPayModalState(
    val subscription: EnrichedSubscription,
    val walletId: String = subscription.row.walletId.orEmpty(),
    val amount: String = subscription.row.amount.toString(),
    val paidDateIso: String = LocalDate.now().toString(),
    val error: String? = null,
)

data class SubscriptionsUiState(
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val snapshot: SubscriptionsSnapshot = SubscriptionsSnapshot(),
    val filterStatus: SubscriptionFilterStatus = SubscriptionFilterStatus.ACTIVE,
    val searchQuery: String = "",
    val defaultCurrency: String = "USD",
    val detailId: String? = null,
    val form: SubscriptionFormState? = null,
    val logPayModal: LogPayModalState? = null,
    val deleteTarget: EnrichedSubscription? = null,
    val feedbackMessage: String? = null,
    val error: String? = null,
) {
    val visibleItems: List<EnrichedSubscription>
        get() {
            val needle = searchQuery.trim().lowercase()
            return snapshot.items.filter { item ->
                val statusOk = when (filterStatus) {
                    SubscriptionFilterStatus.ALL -> true
                    SubscriptionFilterStatus.ACTIVE -> item.row.status == "active"
                    SubscriptionFilterStatus.PAUSED -> item.row.status == "paused"
                    SubscriptionFilterStatus.CANCELLED -> item.row.status == "cancelled"
                }
                val searchOk = needle.isEmpty() ||
                    item.row.name.lowercase().contains(needle) ||
                    (item.walletName?.lowercase()?.contains(needle) == true) ||
                    (item.categoryName?.lowercase()?.contains(needle) == true)
                statusOk && searchOk
            }
        }

    val detailItem: EnrichedSubscription?
        get() = detailId?.let { id -> snapshot.items.firstOrNull { it.row.id == id } }

    val wallets: List<AccountRow> get() = snapshot.wallets
    val categories: List<CategoryRow> get() = snapshot.categories
}

class SubscriptionsViewModel(
    private val repository: SubscriptionsRepository = SubscriptionsRepository(),
    initialDefaultCurrency: String = "USD",
) : ViewModel() {

    private val _uiState = MutableStateFlow(SubscriptionsUiState(defaultCurrency = initialDefaultCurrency))
    val uiState: StateFlow<SubscriptionsUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { snap ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            snapshot = snap,
                            error = null,
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = e.message ?: "Subscriptions could not be loaded.",
                        )
                    }
                },
            )
        }
    }

    fun setFilterStatus(status: SubscriptionFilterStatus) =
        _uiState.update { it.copy(filterStatus = status) }

    fun setSearchQuery(query: String) =
        _uiState.update { it.copy(searchQuery = query) }

    fun clearFeedback() = _uiState.update { it.copy(feedbackMessage = null) }

    fun openDetail(id: String?) = _uiState.update { it.copy(detailId = id, error = null) }

    fun openAddForm() {
        val snap = _uiState.value.snapshot
        val defaultWallet = snap.wallets.firstOrNull()?.id
        val defaultCurr = snap.wallets.firstOrNull { it.id == defaultWallet }?.currency ?: _uiState.value.defaultCurrency
        _uiState.update {
            it.copy(
                form = SubscriptionFormState(
                    currency = defaultCurr,
                    walletId = defaultWallet,
                ),
            )
        }
    }

    fun openEditForm(item: EnrichedSubscription) {
        val row = item.row
        _uiState.update {
            it.copy(
                form = SubscriptionFormState(
                    editingId = row.id,
                    name = row.name,
                    amount = row.amount.toString(),
                    currency = row.currency,
                    billingCycle = row.billingCycle,
                    nextRenewalDate = row.nextRenewalDate,
                    walletId = row.walletId,
                    categoryId = row.categoryId,
                    reminderDaysBefore = row.reminderDaysBefore,
                    notes = row.notes.orEmpty(),
                    color = row.color ?: "#0A84FF",
                    icon = row.icon ?: "repeat",
                ),
            )
        }
    }

    fun closeForm() = _uiState.update { it.copy(form = null) }

    fun updateForm(transform: (SubscriptionFormState) -> SubscriptionFormState) {
        _uiState.update { st -> st.copy(form = st.form?.let { transform(it).copy(error = null) }) }
    }

    fun submitForm() {
        val form = _uiState.value.form ?: return
        val amount = form.amount.trim().toDoubleOrNull() ?: 0.0
        val input = SubscriptionInput(
            name = form.name,
            amount = amount,
            currency = form.currency,
            billingCycle = form.billingCycle,
            nextRenewalDate = form.nextRenewalDate,
            walletId = form.walletId,
            categoryId = form.categoryId,
            reminderDaysBefore = form.reminderDaysBefore,
            notes = form.notes,
            color = form.color,
            icon = form.icon,
        )
        validateSubscriptionInput(input)?.let { msg ->
            _uiState.update { it.copy(form = form.copy(error = msg)) }
            return
        }
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val result = if (form.editingId != null) {
                repository.update(form.editingId, input)
            } else {
                repository.create(input)
            }
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            form = null,
                            feedbackMessage = if (form.isEdit) "Subscription updated." else "Subscription added.",
                        )
                    }
                    refresh()
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            form = form.copy(error = e.message ?: "Could not save subscription."),
                        )
                    }
                },
            )
        }
    }

    fun setStatus(id: String, status: String) {
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            repository.setStatus(id, status).fold(
                onSuccess = {
                    val label = when (status) {
                        "paused" -> "Subscription paused."
                        "cancelled" -> "Subscription cancelled."
                        else -> "Subscription resumed."
                    }
                    _uiState.update { it.copy(isBusy = false, feedbackMessage = label) }
                    refresh()
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message) }
                },
            )
        }
    }

    fun openLogPay(item: EnrichedSubscription) {
        val defaultWallet = item.row.walletId ?: _uiState.value.wallets.firstOrNull()?.id.orEmpty()
        _uiState.update {
            it.copy(
                logPayModal = LogPayModalState(
                    subscription = item,
                    walletId = defaultWallet,
                    amount = item.row.amount.toString(),
                ),
            )
        }
    }

    fun updateLogPayModal(transform: (LogPayModalState) -> LogPayModalState) {
        _uiState.update { st -> st.copy(logPayModal = st.logPayModal?.let { transform(it).copy(error = null) }) }
    }

    fun dismissLogPay() = _uiState.update { it.copy(logPayModal = null) }

    fun confirmLogPay() {
        val modal = _uiState.value.logPayModal ?: return
        val amount = modal.amount.trim().toDoubleOrNull() ?: 0.0
        if (modal.walletId.isBlank()) {
            _uiState.update { it.copy(logPayModal = modal.copy(error = "Choose a wallet to pay from.")) }
            return
        }
        if (amount <= 0.0) {
            _uiState.update { it.copy(logPayModal = modal.copy(error = "Amount must be greater than zero.")) }
            return
        }
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            repository.logPayment(
                id = modal.subscription.row.id,
                walletId = modal.walletId,
                amountOverride = amount,
                paidDateIso = modal.paidDateIso,
            ).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            logPayModal = null,
                            feedbackMessage = "Payment logged & next renewal updated.",
                        )
                    }
                    refresh()
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            logPayModal = modal.copy(error = e.message ?: "Could not log payment."),
                        )
                    }
                },
            )
        }
    }

    fun requestDelete(item: EnrichedSubscription?) =
        _uiState.update { it.copy(deleteTarget = item) }

    fun confirmDelete() {
        val target = _uiState.value.deleteTarget ?: return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            repository.delete(target.row.id).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            deleteTarget = null,
                            detailId = if (it.detailId == target.row.id) null else it.detailId,
                            feedbackMessage = "Subscription removed.",
                        )
                    }
                    refresh()
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(isBusy = false, deleteTarget = null, error = e.message)
                    }
                },
            )
        }
    }
}

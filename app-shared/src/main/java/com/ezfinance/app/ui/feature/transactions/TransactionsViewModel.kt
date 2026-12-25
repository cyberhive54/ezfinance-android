package com.ezfinance.app.ui.feature.transactions

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.repository.TransactionInput
import com.ezfinance.app.data.repository.TransactionItem
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.data.repository.TransferConversionPreview
import com.ezfinance.app.data.repository.TransferInput
import com.ezfinance.app.data.repository.TransferSummaryItem
import com.ezfinance.app.data.repository.buildTransferSummaries
import com.ezfinance.app.data.repository.filterTransactions
import com.ezfinance.app.data.repository.validateTransactionInput
import com.ezfinance.app.data.repository.validateTransferInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class TxHubTab {
    TRANSACTIONS,
    TRANSFERS,
}

enum class TxFormTab {
    EXPENSE,
    INCOME,
    TRANSFER,
}

data class TransactionsUiState(
    val allItems: List<TransactionItem> = emptyList(),
    val visibleItems: List<TransactionItem> = emptyList(),
    val transferSummaries: List<TransferSummaryItem> = emptyList(),
    val accounts: List<AccountRow> = emptyList(),
    val categories: List<CategoryRow> = emptyList(),
    val hubTab: TxHubTab = TxHubTab.TRANSACTIONS,
    val query: String = "",
    val direction: String = "all",
    val accountFilter: String = "",
    val categoryFilter: String = "",
    val fromDate: String = "",
    val toDate: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val showFilters: Boolean = false,
    val showAdd: Boolean = false,
    val formTab: TxFormTab = TxFormTab.EXPENSE,
    val description: String = "",
    val amount: String = "",
    val newDirection: String = "out",
    val date: String = "",
    val accountId: String = "",
    val toAccountId: String = "",
    val toAmount: String = "",
    val toAmountManuallyEdited: Boolean = false,
    val fxPreview: TransferConversionPreview? = null,
    val categoryId: String = "",
    val notes: String = "",
    val receiptLocalPath: String? = null,
    val receiptMimeType: String = "image/jpeg",
    val receiptBytes: Long = 0L,
    val receiptCleared: Boolean = false,
    val formError: String? = null,
    val isSaving: Boolean = false,
    /** Non-null when the add drawer is editing this transaction instead of creating. */
    val editingId: String? = null,
    val editingPeerId: String? = null,
    val editingIsTransfer: Boolean = false,
    val detailItem: TransactionItem? = null,
    val detailTransfer: TransferSummaryItem? = null,
) {
    val activeFilterCount: Int
        get() = listOf(accountFilter, categoryFilter, fromDate, toDate).count { it.isNotBlank() }

    val hasAnyFilter: Boolean
        get() = query.isNotBlank() || direction != "all" || activeFilterCount > 0
}

/** Pure view projection: the same filtering runs in tests without Compose. */
fun visibleFor(state: TransactionsUiState): List<TransactionItem> = filterTransactions(
    state.allItems,
    state.query,
    state.direction,
    state.accountFilter,
    state.categoryFilter,
    state.fromDate,
    state.toDate,
)

fun transferSummariesFor(state: TransactionsUiState): List<TransferSummaryItem> {
    val matchingTransfers = filterTransactions(
        items = state.allItems,
        query = state.query,
        direction = "transfer",
        accountId = state.accountFilter,
        categoryId = null,
        fromDate = state.fromDate,
        toDate = state.toDate,
    )
    return buildTransferSummaries(matchingTransfers)
}

private fun formatEditableAmount(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else value.toBigDecimal().stripTrailingZeros().toPlainString()

class TransactionsViewModel(private val repository: TransactionsRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionsUiState())
    val uiState: StateFlow<TransactionsUiState> = _uiState.asStateFlow()

    private fun refreshFilters() = _uiState.update { state ->
        state.copy(
            visibleItems = visibleFor(state),
            transferSummaries = transferSummariesFor(state),
        )
    }

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { snapshot ->
                    _uiState.update { state ->
                        val refreshedDetailItem = state.detailItem?.let { d ->
                            snapshot.items.firstOrNull { it.id == d.id }
                        }
                        val next = state.copy(
                            allItems = snapshot.items,
                            accounts = snapshot.accounts,
                            categories = snapshot.categories,
                            isLoading = false,
                            error = null,
                            detailItem = refreshedDetailItem,
                        )
                        val refreshedTransfers = transferSummariesFor(next)
                        val refreshedDetailTransfer = state.detailTransfer?.let { dt ->
                            refreshedTransfers.firstOrNull { it.primary.id == dt.primary.id }
                        }
                        next.copy(
                            visibleItems = visibleFor(next),
                            transferSummaries = refreshedTransfers,
                            detailTransfer = refreshedDetailTransfer,
                        )
                    }
                },
                onFailure = {
                    _uiState.update { state -> state.copy(isLoading = false, error = it.message ?: "Could not load transactions") }
                },
            )
        }
    }

    fun onHubTab(tab: TxHubTab) = _uiState.update { it.copy(hubTab = tab) }.let { refreshFilters() }
    fun onQueryChange(value: String) = _uiState.update { it.copy(query = value) }.let { refreshFilters() }
    fun onDirectionFilter(value: String) = _uiState.update { it.copy(direction = value) }.let { refreshFilters() }
    fun onAccountFilter(value: String) = _uiState.update { it.copy(accountFilter = value) }.let { refreshFilters() }
    fun onCategoryFilter(value: String) = _uiState.update { it.copy(categoryFilter = value) }.let { refreshFilters() }
    fun onFromDate(value: String) = _uiState.update { it.copy(fromDate = value) }.let { refreshFilters() }
    fun onToDate(value: String) = _uiState.update { it.copy(toDate = value) }.let { refreshFilters() }
    fun toggleFilters() = _uiState.update { it.copy(showFilters = !it.showFilters) }
    fun setFiltersVisible(visible: Boolean) = _uiState.update { it.copy(showFilters = visible) }

    fun clearFilters() = _uiState.update {
        it.copy(
            query = "",
            direction = "all",
            accountFilter = "",
            categoryFilter = "",
            fromDate = "",
            toDate = "",
        )
    }.let { refreshFilters() }

    private fun activeAccounts(state: TransactionsUiState): List<AccountRow> =
        state.accounts.filter { it.isActive }.ifEmpty { state.accounts }

    fun openAdd(defaultTab: TxFormTab? = null, prefillFromAccountId: String? = null) {
        val state = _uiState.value
        val active = activeAccounts(state)
        val fromId = prefillFromAccountId?.takeIf { id -> state.accounts.any { it.id == id } }
            ?: active.firstOrNull()?.id.orEmpty()
        val toId = active.firstOrNull { it.id != fromId }?.id.orEmpty()
        val targetTab = defaultTab ?: if (state.hubTab == TxHubTab.TRANSFERS) TxFormTab.TRANSFER else TxFormTab.EXPENSE
        val today = LocalDate.now().toString()
        _uiState.update {
            it.copy(
                showAdd = true,
                editingId = null,
                editingPeerId = null,
                editingIsTransfer = false,
                formTab = targetTab,
                description = if (targetTab == TxFormTab.TRANSFER) "Wallet transfer" else "",
                amount = "",
                newDirection = if (targetTab == TxFormTab.INCOME) "in" else "out",
                date = today,
                accountId = fromId,
                toAccountId = toId,
                toAmount = "",
                toAmountManuallyEdited = false,
                fxPreview = null,
                categoryId = "",
                notes = "",
                receiptLocalPath = null,
                receiptMimeType = "image/jpeg",
                receiptBytes = 0L,
                receiptCleared = false,
                formError = null,
            )
        }
        if (targetTab == TxFormTab.TRANSFER) refreshTransferConversion()
    }

    /** Voice/duplicate prefill: opens the unified sheet with parsed fields (all editable). */
    fun openPrefilled(
        description: String,
        amount: Double?,
        direction: String,
        date: String,
        accountIdHint: String? = null,
        categoryHint: String? = null,
        categoryIdHint: String? = null,
        notesHint: String? = null,
    ) {
        val state = _uiState.value
        val active = activeAccounts(state)
        val accountId = accountIdHint?.takeIf { id -> state.accounts.any { it.id == id } }
            ?: active.firstOrNull()?.id.orEmpty()
        val resolvedCategoryId = categoryIdHint?.takeIf { id -> state.categories.any { it.id == id } }
            ?: categoryHint?.let { hint ->
                state.categories.firstOrNull { it.name.equals(hint, ignoreCase = true) }?.id
            }.orEmpty()
        val tab = if (direction == "in") TxFormTab.INCOME else TxFormTab.EXPENSE
        _uiState.update {
            it.copy(
                showAdd = true,
                editingId = null,
                editingPeerId = null,
                editingIsTransfer = false,
                formTab = tab,
                description = description,
                amount = amount?.let(::formatEditableAmount).orEmpty(),
                newDirection = if (tab == TxFormTab.INCOME) "in" else "out",
                date = date.ifBlank { LocalDate.now().toString() },
                accountId = accountId,
                toAccountId = active.firstOrNull { a -> a.id != accountId }?.id.orEmpty(),
                toAmount = "",
                toAmountManuallyEdited = false,
                fxPreview = null,
                categoryId = resolvedCategoryId,
                notes = notesHint.orEmpty(),
                receiptLocalPath = null,
                receiptMimeType = "image/jpeg",
                receiptBytes = 0L,
                receiptCleared = false,
                formError = null,
            )
        }
    }

    fun openEdit(item: TransactionItem) {
        val state = _uiState.value
        val active = activeAccounts(state)
        val peer = item.transferPairId?.let { pid -> state.allItems.firstOrNull { it.id == pid } }
            ?: state.allItems.firstOrNull { it.transferPairId == item.id }
        val isPairedWalletTransfer = item.transferPairId != null || (item.isTransfer && !item.isSavingsTransfer && !item.isLoanTransfer && peer != null)
        val existingReceiptPath = item.receipt?.localFilePath?.takeIf { it.isNotBlank() }
            ?: item.receipt?.url?.takeIf { it.isNotBlank() }

        if (isPairedWalletTransfer) {
            val outLeg = when {
                item.direction == "out" -> item
                peer?.direction == "out" -> peer
                else -> item
            }
            val inLeg = when {
                peer == null -> null
                outLeg.id == item.id -> peer
                else -> item
            }
            val fromId = outLeg.accountId.orEmpty()
            val toId = inLeg?.accountId ?: outLeg.transferPeerAccountId ?: active.firstOrNull { it.id != fromId }?.id.orEmpty()
            val receivedAmt = inLeg?.amount ?: outLeg.transferPeerAmount ?: outLeg.amount
            val sameAmt = outLeg.currency == (inLeg?.currency ?: outLeg.currency) && receivedAmt == outLeg.amount
            _uiState.update {
                it.copy(
                    showAdd = true,
                    detailItem = null,
                    detailTransfer = null,
                    editingId = outLeg.id,
                    editingPeerId = inLeg?.id,
                    editingIsTransfer = true,
                    formTab = TxFormTab.TRANSFER,
                    description = outLeg.description,
                    amount = formatEditableAmount(outLeg.amount),
                    newDirection = "out",
                    date = outLeg.date,
                    accountId = fromId,
                    toAccountId = toId,
                    toAmount = formatEditableAmount(receivedAmt),
                    toAmountManuallyEdited = !sameAmt,
                    fxPreview = null,
                    categoryId = "",
                    notes = outLeg.notes.orEmpty(),
                    receiptLocalPath = existingReceiptPath,
                    receiptMimeType = item.receipt?.mimeType ?: "image/jpeg",
                    receiptBytes = item.receipt?.bytes ?: 0L,
                    receiptCleared = false,
                    formError = null,
                )
            }
            refreshTransferConversion(preserveManualToAmount = true)
            return
        }

        val tab = if (item.direction == "in") TxFormTab.INCOME else TxFormTab.EXPENSE
        _uiState.update {
            it.copy(
                showAdd = true,
                detailItem = null,
                detailTransfer = null,
                editingId = item.id,
                editingPeerId = null,
                editingIsTransfer = false,
                formTab = tab,
                description = item.description,
                amount = formatEditableAmount(item.amount),
                newDirection = item.direction,
                date = item.date,
                accountId = item.accountId.orEmpty(),
                toAccountId = active.firstOrNull { a -> a.id != item.accountId }?.id.orEmpty(),
                toAmount = "",
                toAmountManuallyEdited = false,
                fxPreview = null,
                categoryId = item.categoryId.orEmpty(),
                notes = item.notes.orEmpty(),
                receiptLocalPath = existingReceiptPath,
                receiptMimeType = item.receipt?.mimeType ?: "image/jpeg",
                receiptBytes = item.receipt?.bytes ?: 0L,
                receiptCleared = false,
                formError = null,
            )
        }
    }

    fun openDetail(item: TransactionItem) {
        val state = _uiState.value
        val matchingTransfer = if (item.isTransfer || item.isBalanceAdjustment) {
            state.transferSummaries.firstOrNull { it.primary.id == item.id || it.peer?.id == item.id }
        } else null
        _uiState.update { it.copy(detailItem = item, detailTransfer = matchingTransfer) }
    }

    fun openTransferDetail(summary: TransferSummaryItem) {
        _uiState.update { it.copy(detailItem = summary.primary, detailTransfer = summary) }
    }

    fun closeDetail() = _uiState.update { it.copy(detailItem = null, detailTransfer = null) }

    fun closeAdd() = _uiState.update {
        it.copy(
            showAdd = false,
            editingId = null,
            editingPeerId = null,
            editingIsTransfer = false,
            formError = null,
        )
    }

    fun softDelete(id: String) {
        viewModelScope.launch {
            repository.softDelete(id)
            _uiState.update { it.copy(detailItem = null, detailTransfer = null) }
            load()
        }
    }

    fun onFormTabChange(tab: TxFormTab) {
        val current = _uiState.value
        if (current.editingId != null && current.editingIsTransfer && tab != TxFormTab.TRANSFER) return
        val nextDirection = if (tab == TxFormTab.INCOME) "in" else "out"
        val defaultDesc = when {
            tab == TxFormTab.TRANSFER && current.description.isBlank() -> "Wallet transfer"
            tab != TxFormTab.TRANSFER && current.description == "Wallet transfer" -> ""
            else -> current.description
        }
        val active = activeAccounts(current)
        val nextToAccount = current.toAccountId.takeIf { it.isNotBlank() && it != current.accountId }
            ?: active.firstOrNull { it.id != current.accountId }?.id.orEmpty()
        _uiState.update {
            it.copy(
                formTab = tab,
                newDirection = nextDirection,
                description = defaultDesc,
                toAccountId = nextToAccount,
                formError = null,
            )
        }
        if (tab == TxFormTab.TRANSFER) refreshTransferConversion()
    }

    fun onDescriptionChange(value: String) = _uiState.update { it.copy(description = value, formError = null) }

    fun onAmountChange(value: String) {
        _uiState.update { it.copy(amount = value, formError = null) }
        if (_uiState.value.formTab == TxFormTab.TRANSFER) {
            refreshTransferConversion()
        }
    }

    fun onNewDirectionChange(value: String) {
        val tab = if (value == "in") TxFormTab.INCOME else TxFormTab.EXPENSE
        _uiState.update { it.copy(newDirection = value, formTab = tab, formError = null) }
    }

    fun onDateChange(value: String) {
        _uiState.update { it.copy(date = value, formError = null) }
        if (_uiState.value.formTab == TxFormTab.TRANSFER) {
            refreshTransferConversion()
        }
    }

    fun onAccountChange(value: String) {
        val state = _uiState.value
        val active = activeAccounts(state)
        val adjustedTo = if (state.formTab == TxFormTab.TRANSFER && state.toAccountId == value) {
            active.firstOrNull { it.id != value }?.id.orEmpty()
        } else state.toAccountId
        _uiState.update {
            it.copy(
                accountId = value,
                toAccountId = adjustedTo,
                toAmountManuallyEdited = false,
                formError = null,
            )
        }
        if (_uiState.value.formTab == TxFormTab.TRANSFER) {
            refreshTransferConversion()
        }
    }

    fun onToAccountChange(value: String) {
        _uiState.update {
            it.copy(
                toAccountId = value,
                toAmountManuallyEdited = false,
                formError = null,
            )
        }
        refreshTransferConversion()
    }

    fun swapTransferWallets() {
        val state = _uiState.value
        if (state.accountId.isBlank() || state.toAccountId.isBlank()) return
        _uiState.update {
            it.copy(
                accountId = state.toAccountId,
                toAccountId = state.accountId,
                toAmountManuallyEdited = false,
                formError = null,
            )
        }
        refreshTransferConversion()
    }

    fun onToAmountChange(value: String) {
        _uiState.update {
            it.copy(
                toAmount = value,
                toAmountManuallyEdited = value.isNotBlank(),
                formError = null,
            )
        }
    }

    fun resetToAutoConversion() {
        _uiState.update { it.copy(toAmountManuallyEdited = false, formError = null) }
        refreshTransferConversion()
    }

    fun onCategoryChange(value: String) = _uiState.update { it.copy(categoryId = value) }
    fun onNotesChange(value: String) = _uiState.update { it.copy(notes = value) }

    fun attachReceiptUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            repository.saveReceiptFromUri(context, uri).fold(
                onSuccess = { saved ->
                    _uiState.update {
                        it.copy(
                            receiptLocalPath = saved.localPath,
                            receiptMimeType = saved.mimeType,
                            receiptBytes = saved.bytes,
                            receiptCleared = false,
                            formError = null,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(formError = err.message ?: "Could not attach receipt") }
                },
            )
        }
    }

    fun clearReceipt() = _uiState.update {
        it.copy(
            receiptLocalPath = null,
            receiptBytes = 0L,
            receiptCleared = true,
        )
    }

    private fun refreshTransferConversion(preserveManualToAmount: Boolean = false) {
        val state = _uiState.value
        if (state.accountId.isBlank() || state.toAccountId.isBlank() || state.accountId == state.toAccountId) {
            _uiState.update { it.copy(fxPreview = null) }
            return
        }
        val parsedAmount = state.amount.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0
        val effectiveDate = state.date.ifBlank { LocalDate.now().toString() }
        viewModelScope.launch {
            repository.previewTransferConversion(state.accountId, state.toAccountId, parsedAmount, effectiveDate)
                .onSuccess { preview ->
                    _uiState.update { current ->
                        val shouldUpdateToAmount = !preserveManualToAmount &&
                            !current.toAmountManuallyEdited &&
                            (current.amount.toDoubleOrNull() ?: 0.0) > 0.0
                        current.copy(
                            fxPreview = preview,
                            toAmount = if (shouldUpdateToAmount) {
                                formatEditableAmount(preview.convertedAmount)
                            } else if (current.amount.isBlank() && !current.toAmountManuallyEdited) {
                                ""
                            } else {
                                current.toAmount
                            },
                        )
                    }
                }
                .onFailure {
                    _uiState.update { current -> current.copy(fxPreview = null) }
                }
        }
    }

    fun create() {
        val state = _uiState.value
        val parsedAmount = state.amount.toDoubleOrNull()
        val effectiveDate = state.date.ifBlank { LocalDate.now().toString() }

        if (state.formTab == TxFormTab.TRANSFER) {
            val fromCurr = state.accounts.firstOrNull { it.id == state.accountId }?.currency
            val toCurr = state.accounts.firstOrNull { it.id == state.toAccountId }?.currency
            val isCrossCurrency = fromCurr != null && toCurr != null && fromCurr != toCurr
            val parsedToAmount = if (isCrossCurrency || state.toAmountManuallyEdited) {
                state.toAmount.toDoubleOrNull()
            } else null
            val effectiveDesc = state.description.trim().ifBlank { "Wallet transfer" }
            val validationError = when {
                parsedAmount == null -> "Amount must be a number"
                isCrossCurrency && state.toAmount.isNotBlank() && parsedToAmount == null -> "Received amount must be a number"
                else -> validateTransferInput(
                    amount = parsedAmount,
                    fromAccountId = state.accountId,
                    toAccountId = state.toAccountId,
                    date = effectiveDate,
                    description = effectiveDesc,
                    toAmount = parsedToAmount,
                )
            }
            if (validationError != null) {
                _uiState.update { it.copy(formError = validationError) }
                return
            }
            _uiState.update { it.copy(isSaving = true, formError = null) }
            viewModelScope.launch {
                val input = TransferInput(
                    amount = parsedAmount ?: 0.0,
                    fromAccountId = state.accountId,
                    toAccountId = state.toAccountId,
                    date = effectiveDate,
                    description = effectiveDesc,
                    notes = state.notes.takeIf { it.isNotBlank() },
                    toAmount = parsedToAmount,
                )
                val targetEntityId: String?
                val result = if (state.editingId != null) {
                    targetEntityId = state.editingId
                    repository.updateTransfer(state.editingId, state.editingPeerId, input)
                } else {
                    val created = repository.createTransfer(input)
                    targetEntityId = created.getOrNull()?.firstOrNull()
                    created.map { Unit }
                }
                result.fold(
                    onSuccess = {
                        if (targetEntityId != null) {
                            syncReceiptForEntity(targetEntityId, state)
                        }
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                showAdd = false,
                                editingId = null,
                                editingPeerId = null,
                                editingIsTransfer = false,
                            )
                        }
                        load()
                    },
                    onFailure = { err ->
                        _uiState.update { it.copy(isSaving = false, formError = err.message ?: "Could not save transfer") }
                    },
                )
            }
            return
        }

        val direction = if (state.formTab == TxFormTab.INCOME) "in" else "out"
        val message = when {
            parsedAmount == null -> "Amount must be a number"
            else -> validateTransactionInput(state.description, parsedAmount, state.accountId, effectiveDate, direction)
        }
        if (message != null) {
            _uiState.update { it.copy(formError = message) }
            return
        }

        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val input = TransactionInput(
                description = state.description,
                amount = parsedAmount ?: 0.0,
                direction = direction,
                date = effectiveDate,
                accountId = state.accountId,
                categoryId = state.categoryId.takeIf { it.isNotBlank() },
                notes = state.notes.takeIf { it.isNotBlank() },
            )
            var savedEntityId: String? = state.editingId
            val result = if (state.editingId != null) {
                repository.update(state.editingId, input)
            } else {
                val created = repository.create(input)
                savedEntityId = created.getOrNull()?.id
                created.map { Unit }
            }
            result.fold(
                onSuccess = {
                    if (savedEntityId != null) {
                        syncReceiptForEntity(savedEntityId, state)
                    }
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            showAdd = false,
                            editingId = null,
                            editingPeerId = null,
                            editingIsTransfer = false,
                        )
                    }
                    load()
                },
                onFailure = { err ->
                    _uiState.update { current -> current.copy(isSaving = false, formError = err.message ?: "Could not save transaction") }
                },
            )
        }
    }

    private suspend fun syncReceiptForEntity(entityId: String, state: TransactionsUiState) {
        val localPath = state.receiptLocalPath
        if (state.receiptCleared && localPath == null) {
            repository.removeReceiptFromTransaction(entityId)
            return
        }
        if (!localPath.isNullOrBlank() && (localPath.startsWith("/") || localPath.startsWith("file://"))) {
            // Only insert/replace if it's a new local file path or changed from existing receipt
            val existingPath = state.allItems.firstOrNull { it.id == entityId }?.receipt?.localFilePath
            if (localPath != existingPath) {
                repository.attachReceiptToTransaction(
                    transactionId = entityId,
                    localPath = localPath,
                    mimeType = state.receiptMimeType,
                    bytes = state.receiptBytes,
                )
            }
        }
    }
}

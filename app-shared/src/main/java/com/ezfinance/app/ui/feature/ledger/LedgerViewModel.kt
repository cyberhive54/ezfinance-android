package com.ezfinance.app.ui.feature.ledger

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.LedgerCorrectionProposalRow
import com.ezfinance.app.data.model.SharedCommentRow
import com.ezfinance.app.data.repository.LedgerFilter
import com.ezfinance.app.data.repository.LedgerInput
import com.ezfinance.app.data.repository.LedgerItem
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.data.repository.LedgerSnapshot
import com.ezfinance.app.data.repository.filterLedgerEntries
import com.ezfinance.app.data.repository.validateLedgerInput
import com.ezfinance.app.domain.CompoundingPeriod
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.InterestConfig
import com.ezfinance.app.domain.InterestMode
import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.resolveDateRange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

sealed interface LedgerDrawer {
    data object None : LedgerDrawer
    data class Entry(val id: String? = null, val isSettleMode: Boolean = false) : LedgerDrawer
    data class BulkDelete(val ids: Set<String>) : LedgerDrawer
    data class Detail(val item: LedgerItem) : LedgerDrawer
    data class Proposal(val item: LedgerItem) : LedgerDrawer
}

data class LedgerUiState(
    val snapshot: LedgerSnapshot? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val searchIn: String = "all",
    val type: String = "all",
    val filterContactId: String? = null,
    val preset: DatePreset = DatePreset.THIS_MONTH,
    val customFrom: String = "",
    val customTo: String = "",
    val sort: String = "recent",
    val page: Int = 0,
    val pageSize: Int = 20,
    val selected: Set<String> = emptySet(),
    val drawer: LedgerDrawer = LedgerDrawer.None,
    val direction: String = "out",
    val amount: String = "",
    val currency: String = "",
    val contactId: String = "",
    val date: String = "",
    val dueDate: String = "",
    val description: String = "",
    val notes: String = "",
    val privateNotes: String = "",
    val linkWallet: Boolean = true,
    val selectedAccountId: String = "",
    val interestMode: InterestMode = InterestMode.NONE,
    val annualRatePercent: String = "",
    val compoundingPeriod: CompoundingPeriod = CompoundingPeriod.MONTHLY,
    val receiptLocalPath: String? = null,
    val receiptMime: String = "image/jpeg",
    val receiptBytes: Long = 0L,
    val reason: String = "",
    val includePairedWalletDelete: Boolean = true,
    val proposalAmount: String = "",
    val proposalDescription: String = "",
    val proposalReason: String = "",
    val detailComments: List<SharedCommentRow> = emptyList(),
    val newCommentText: String = "",
    val formError: String? = null,
    val statusBanner: String? = null,
    val walletReconcilePrompt: String? = null,
    val isSaving: Boolean = false,
    val today: String = LocalDate.now().toString(),
)

/** Quick-add preselects You Gave (in) or You Got (out) before the drawer opens. */
fun quickAdd(state: LedgerUiState, direction: String): LedgerUiState = state.copy(
    drawer = LedgerDrawer.Entry(null),
    direction = direction,
    amount = "",
    date = "",
    dueDate = "",
    description = "",
    notes = "",
    privateNotes = "",
    interestMode = InterestMode.NONE,
    annualRatePercent = "",
    receiptLocalPath = null,
    formError = null,
)

fun visibleItems(snapshot: LedgerSnapshot?, state: LedgerUiState, today: String): List<LedgerItem> {
    if (snapshot == null) return emptyList()
    val range = resolveDateRange(state.preset, today, state.customFrom, state.customTo)
    val rows = filterLedgerEntries(
        snapshot.items.map { it.row },
        snapshot.contacts,
        LedgerFilter(state.query, state.searchIn, state.type, state.filterContactId, range, state.sort),
        viewerUserId = snapshot.currentUserId.takeIf { it.isNotBlank() },
    )
    val byId = snapshot.items.associateBy { it.row.id }
    return rows.mapNotNull { byId[it.id] }
}

fun pageOf(items: List<LedgerItem>, page: Int, pageSize: Int): List<LedgerItem> =
    items.drop((page.coerceAtLeast(0)) * pageSize.coerceAtLeast(1)).take(pageSize.coerceAtLeast(1))

fun toggleSelection(selected: Set<String>, id: String): Set<String> =
    if (id in selected) selected - id else selected + id

fun kpiText(values: Map<String, Double>): String = money(values)

fun formInput(state: LedgerUiState): LedgerInput {
    val cfg = if (state.interestMode != InterestMode.NONE) {
        InterestConfig(
            mode = state.interestMode,
            annualRatePercent = state.annualRatePercent.ifBlank { "0" },
            compounding = state.compoundingPeriod,
            startDate = state.date,
        )
    } else {
        null
    }
    return LedgerInput(
        amount = CurrencySpec.parseDecimalOrNull(state.amount)?.toDouble() ?: (state.amount.toDoubleOrNull() ?: 0.0),
        direction = state.direction,
        contactId = state.contactId.takeIf { it.isNotBlank() },
        date = state.date,
        description = state.description,
        notes = state.notes.takeIf { it.isNotBlank() },
        currency = state.currency.takeIf { it.isNotBlank() },
        accountId = if (state.linkWallet) state.selectedAccountId.takeIf { it.isNotBlank() } else null,
        linkWallet = state.linkWallet,
        dueDate = state.dueDate.takeIf { it.isNotBlank() },
        interestConfig = cfg,
        privateNotes = state.privateNotes.takeIf { it.isNotBlank() },
        receiptLocalPath = state.receiptLocalPath,
        receiptMime = state.receiptMime,
        receiptBytes = state.receiptBytes,
        isSettlement = (state.drawer as? LedgerDrawer.Entry)?.isSettleMode == true,
    )
}

fun validateForm(state: LedgerUiState): String? {
    if (CurrencySpec.parseDecimalOrNull(state.amount) == null && state.amount.toDoubleOrNull() == null) {
        return "Amount must be a number"
    }
    return validateLedgerInput(formInput(state))
}

class LedgerViewModel(private val repository: LedgerRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(LedgerUiState())
    val uiState: StateFlow<LedgerUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { snapshot ->
                    _uiState.update { cur ->
                        val defaultAcc = cur.selectedAccountId.ifBlank { snapshot.accounts.firstOrNull()?.id.orEmpty() }
                        cur.copy(
                            snapshot = snapshot,
                            isLoading = false,
                            error = null,
                            selectedAccountId = defaultAcc,
                        )
                    }
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = failure.message ?: "Could not load the ledger")
                    }
                },
            )
        }
    }

    fun onQuery(value: String) = _uiState.update { it.copy(query = value, page = 0) }
    fun onSearchIn(value: String) = _uiState.update { it.copy(searchIn = value, page = 0) }
    fun onType(value: String) = _uiState.update { it.copy(type = value, page = 0) }
    fun onContact(value: String?) = _uiState.update { it.copy(filterContactId = value, page = 0) }
    fun onPreset(value: DatePreset) = _uiState.update { it.copy(preset = value, page = 0) }
    fun onCustomFrom(value: String) = _uiState.update { it.copy(customFrom = value, preset = DatePreset.CUSTOM, page = 0) }
    fun onCustomTo(value: String) = _uiState.update { it.copy(customTo = value, preset = DatePreset.CUSTOM, page = 0) }
    fun onSort(value: String) = _uiState.update { it.copy(sort = value, page = 0) }
    fun nextPage() = _uiState.update { it.copy(page = it.page + 1) }
    fun previousPage() = _uiState.update { it.copy(page = (it.page - 1).coerceAtLeast(0)) }
    fun toggle(id: String) = _uiState.update { it.copy(selected = toggleSelection(it.selected, id)) }
    fun clearBanner() = _uiState.update { it.copy(statusBanner = null, walletReconcilePrompt = null) }

    fun quickAdd(direction: String) = _uiState.update {
        quickAdd(it, direction).copy(
            date = LocalDate.now().toString(),
            selectedAccountId = it.selectedAccountId.ifBlank { it.snapshot?.accounts?.firstOrNull()?.id.orEmpty() },
        )
    }

    fun openQuickSettle(contactId: String, currency: String, suggestedAmount: Double, youOweThem: Boolean) {
        val dir = if (youOweThem) "in" else "out"
        _uiState.update {
            it.copy(
                drawer = LedgerDrawer.Entry(null, isSettleMode = true),
                direction = dir,
                amount = CurrencySpec.quantize(kotlin.math.abs(suggestedAmount), currency).toPlainString(),
                currency = currency,
                contactId = contactId,
                date = LocalDate.now().toString(),
                dueDate = "",
                description = "Settlement",
                notes = "",
                privateNotes = "",
                interestMode = InterestMode.NONE,
                annualRatePercent = "",
                receiptLocalPath = null,
                formError = null,
            )
        }
    }

    fun openEntry(item: LedgerItem?) = _uiState.update {
        val defaultAcc = item?.privateMeta?.accountId ?: item?.row?.accountId
            ?: it.snapshot?.accounts?.firstOrNull()?.id.orEmpty()
        it.copy(
            drawer = LedgerDrawer.Entry(item?.row?.id),
            direction = item?.viewerDirection ?: item?.row?.direction ?: "out",
            amount = item?.row?.amount?.let { amt -> CurrencySpec.quantize(amt, item.row.currency).toPlainString() }.orEmpty(),
            currency = item?.row?.currency.orEmpty(),
            contactId = item?.row?.contactId.orEmpty(),
            date = item?.row?.date?.ifBlank { LocalDate.now().toString() } ?: LocalDate.now().toString(),
            dueDate = item?.row?.dueDate.orEmpty(),
            description = item?.row?.description.orEmpty(),
            notes = item?.row?.notes.orEmpty(),
            privateNotes = item?.privateMeta?.privateNotes.orEmpty(),
            linkWallet = if (item == null) true else defaultAcc.isNotBlank(),
            selectedAccountId = defaultAcc,
            interestMode = InterestMode.NONE,
            annualRatePercent = "",
            receiptLocalPath = null,
            formError = null,
        )
    }

    fun openDetail(item: LedgerItem) {
        _uiState.update { it.copy(drawer = LedgerDrawer.Detail(item), detailComments = emptyList(), newCommentText = "") }
        viewModelScope.launch {
            val comments = repository.listComments(item.row.id)
            _uiState.update { it.copy(detailComments = comments) }
        }
    }

    fun openProposal(item: LedgerItem) {
        _uiState.update {
            it.copy(
                drawer = LedgerDrawer.Proposal(item),
                proposalAmount = CurrencySpec.quantize(item.row.amount, item.row.currency).toPlainString(),
                proposalDescription = item.row.description,
                proposalReason = "",
                formError = null,
            )
        }
    }

    /** Voice/scan prefill: opens the existing entry drawer with parsed fields (all editable). */
    fun openPrefilled(amount: String, direction: String, contactId: String, description: String, date: String) {
        _uiState.update {
            it.copy(
                drawer = LedgerDrawer.Entry(null),
                direction = direction,
                amount = amount,
                contactId = contactId,
                date = date,
                description = description,
                notes = "",
                formError = null,
            )
        }
    }

    fun openBulkDelete() = _uiState.update {
        it.copy(drawer = LedgerDrawer.BulkDelete(it.selected), reason = "", includePairedWalletDelete = true, formError = null)
    }
    fun closeDrawer() = _uiState.update { it.copy(drawer = LedgerDrawer.None, formError = null) }

    fun onAmount(value: String) = _uiState.update { it.copy(amount = value, formError = null) }
    fun onCurrency(value: String) = _uiState.update { it.copy(currency = value.uppercase(), formError = null) }
    fun onDirection(value: String) = _uiState.update { it.copy(direction = value, formError = null) }
    fun onFormContact(value: String) = _uiState.update { it.copy(contactId = value, formError = null) }
    fun onDate(value: String) = _uiState.update { it.copy(date = value, formError = null) }
    fun onDueDate(value: String) = _uiState.update { it.copy(dueDate = value) }
    fun onDescription(value: String) = _uiState.update { it.copy(description = value, formError = null) }
    fun onNotes(value: String) = _uiState.update { it.copy(notes = value) }
    fun onPrivateNotes(value: String) = _uiState.update { it.copy(privateNotes = value) }
    fun onLinkWallet(enabled: Boolean) = _uiState.update { it.copy(linkWallet = enabled) }
    fun onAccountSelected(accountId: String) = _uiState.update { it.copy(selectedAccountId = accountId) }
    fun onInterestMode(mode: InterestMode) = _uiState.update { it.copy(interestMode = mode) }
    fun onAnnualRate(rate: String) = _uiState.update { it.copy(annualRatePercent = rate) }
    fun onCompounding(period: CompoundingPeriod) = _uiState.update { it.copy(compoundingPeriod = period) }
    fun onReason(value: String) = _uiState.update { it.copy(reason = value) }
    fun onIncludePairedWalletDelete(value: Boolean) = _uiState.update { it.copy(includePairedWalletDelete = value) }
    fun onProposalAmount(value: String) = _uiState.update { it.copy(proposalAmount = value) }
    fun onProposalDescription(value: String) = _uiState.update { it.copy(proposalDescription = value) }
    fun onProposalReason(value: String) = _uiState.update { it.copy(proposalReason = value) }
    fun onNewComment(value: String) = _uiState.update { it.copy(newCommentText = value) }

    fun attachReceiptUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            repository.saveReceiptFromUri(context, uri).fold(
                onSuccess = { (path, mime, bytes) ->
                    _uiState.update {
                        it.copy(receiptLocalPath = path, receiptMime = mime, receiptBytes = bytes, formError = null)
                    }
                },
                onFailure = { failure ->
                    _uiState.update { it.copy(formError = failure.message ?: "Could not attach receipt") }
                },
            )
        }
    }

    fun clearReceipt() = _uiState.update { it.copy(receiptLocalPath = null, receiptBytes = 0L) }

    fun save(context: Context? = null) {
        val state = _uiState.value
        val message = validateForm(state)
        if (message != null) {
            _uiState.update { it.copy(formError = message) }
            return
        }
        val input = formInput(state)
        val editing = (state.drawer as? LedgerDrawer.Entry)?.id
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val result = if (editing == null) repository.create(input, context) else repository.update(editing, input)
            result.fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = LedgerDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(isSaving = false, formError = failure.message ?: "Could not save entry") }
                },
            )
        }
    }

    fun submitProposal(item: LedgerItem) {
        val state = _uiState.value
        val amt = state.proposalAmount.toDoubleOrNull()
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.submitProposal(
                entry = item.row,
                proposedAmount = amt,
                proposedDescription = state.proposalDescription,
                reason = state.proposalReason,
            ).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            drawer = LedgerDrawer.None,
                            statusBanner = "Correction proposal sent to record creator",
                        )
                    }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { it.copy(isSaving = false, formError = failure.message ?: "Could not submit proposal") }
                },
            )
        }
    }

    fun respondProposal(proposal: LedgerCorrectionProposalRow, accept: Boolean) {
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            repository.respondProposal(proposal.id, accept).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            statusBanner = if (accept) "Proposal accepted" else "Proposal rejected",
                            walletReconcilePrompt = if (accept) proposal.ledgerEntryId else null,
                        )
                    }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { it.copy(isSaving = false, formError = failure.message ?: "Could not respond") }
                },
            )
        }
    }

    fun flagDispute(entryId: String, reason: String) {
        viewModelScope.launch {
            repository.flagDispute(entryId, reason).onSuccess {
                _uiState.update { it.copy(statusBanner = "Entry flagged as disputed", drawer = LedgerDrawer.None) }
                load()
            }
        }
    }

    fun resolveDispute(entryId: String) {
        viewModelScope.launch {
            repository.resolveDispute(entryId).onSuccess {
                _uiState.update { it.copy(statusBanner = "Dispute marked resolved", drawer = LedgerDrawer.None) }
                load()
            }
        }
    }

    fun postComment(entryId: String) {
        val text = _uiState.value.newCommentText.trim()
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.addComment(entryId, text).onSuccess { created ->
                _uiState.update { it.copy(newCommentText = "", detailComments = it.detailComments + created) }
            }
        }
    }

    fun deleteSelected() {
        val ids = (_uiState.value.drawer as? LedgerDrawer.BulkDelete)?.ids.orEmpty()
        if (ids.isEmpty()) return
        val reason = _uiState.value.reason.ifBlank { "Deleted from ledger" }
        val includeWallet = _uiState.value.includePairedWalletDelete
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.softDelete(ids.toList(), reason, includeWallet).fold(
                onSuccess = {
                    _uiState.update { current ->
                        current.copy(isSaving = false, drawer = LedgerDrawer.None, selected = emptySet())
                    }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(isSaving = false, formError = failure.message ?: "Could not delete entries") }
                },
            )
        }
    }
}

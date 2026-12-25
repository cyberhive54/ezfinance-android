package com.ezfinance.app.ui.feature.bills

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.BillInput
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.BILL_NO_IMAGE_URI
import com.ezfinance.app.data.repository.BillsRepository
import com.ezfinance.app.data.repository.ContactSummary
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.DEFAULT_BILL_FOLDERS
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.data.repository.extractBillMeta
import com.ezfinance.app.data.repository.validateBill
import com.ezfinance.app.data.repository.withBillMeta
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.net.URL
import java.time.LocalDate

enum class BillsTab(val key: String, val label: String) {
    VAULT("vault", "Bills Vault"),
    RECEIPTS("receipts", "Transaction Receipts"),
}

sealed interface BillDrawer {
    data object None : BillDrawer
    data object Create : BillDrawer
    data class Edit(val id: String) : BillDrawer
    data class View(val id: String) : BillDrawer
    data class ViewAttachment(val id: String) : BillDrawer
    data class Delete(val id: String) : BillDrawer
    data class MarkPaidPrompt(val id: String) : BillDrawer
}

data class BillsUiState(
    val bills: List<BillRow> = emptyList(),
    val transactionAttachments: List<AttachmentRow> = emptyList(),
    val transactions: List<TransactionRow> = emptyList(),
    val wallets: List<Account> = emptyList(),
    val contacts: List<ContactSummary> = emptyList(),
    val contactNames: Map<String, String> = emptyMap(),
    val activeTab: String = BillsTab.VAULT.key,
    val searchQuery: String = "",
    val statusFilter: String = "all", // "all" | "unpaid" | "paid" | "overdue"
    val folderFilter: String = "All",
    val isLoading: Boolean = false,
    val error: String? = null,
    val drawer: BillDrawer = BillDrawer.None,
    val imageUrl: String = "",
    val billNumber: String = "",
    val billDate: String = LocalDate.now().toString(),
    val dueDate: String = "",
    val folder: String = "General",
    val status: String = "unpaid",
    val amount: String = "",
    val contactId: String = "",
    val transactionId: String = "",
    val ledgerEntryId: String = "",
    val notes: String = "",
    val reason: String = "",
    val payWalletId: String = "",
    val logExpenseOnPaid: Boolean = true,
    val isUploadingImage: Boolean = false,
    val formError: String? = null,
    val isSaving: Boolean = false,
    val today: String = LocalDate.now().toString(),
) {
    val allFolders: List<String>
        get() = (DEFAULT_BILL_FOLDERS + bills.map { extractBillMeta(it.notes).folder })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
}

/** Only signed Cloudinary HTTPS URLs may reach the remote viewer. */
fun safeViewerUrl(url: String): Boolean {
    if (!url.startsWith("https://", ignoreCase = true)) return false
    return runCatching {
        val host = URL(url).host
        host == "res.cloudinary.com" || host.endsWith(".cloudinary.com")
    }.getOrDefault(false)
}

fun safeBillViewerUrl(url: String): Boolean =
    url.startsWith("file://", ignoreCase = true) || safeViewerUrl(url)

fun validateBillForm(state: BillsUiState): String? {
    val amt = if (state.amount.isBlank()) null else state.amount.toDoubleOrNull()
        ?: return "Amount must be a number"
    val resolvedUrl = state.imageUrl.ifBlank { BILL_NO_IMAGE_URI }
    return validateBill(
        BillInput(
            imageUrl = resolvedUrl,
            billNumber = state.billNumber.takeIf { it.isNotBlank() },
            billDate = state.billDate.takeIf { it.isNotBlank() },
            billAmount = amt,
            contactId = state.contactId.takeIf { it.isNotBlank() },
            ledgerEntryId = state.ledgerEntryId.takeIf { it.isNotBlank() },
            notes = withBillMeta(
                folder = state.folder,
                status = state.status,
                dueDate = state.dueDate,
                transactionId = state.transactionId,
                notes = state.notes,
            ),
        ),
    )
}

fun billRow(number: String?, date: String?, amount: String?, contact: String?): Pair<String, String> =
    "${number ?: "—"} · ${date ?: "—"}" to "${amount ?: "—"} · ${contact ?: "—"}"

private fun formatBillAmount(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString().let { if (it == "-0") "0" else it }

class BillsViewModel(
    private val repository: BillsRepository,
    private val contactsRepository: ContactsRepository,
    private val transactionsRepository: TransactionsRepository = TransactionsRepository(),
    private val accountsRepository: AccountsRepository = AccountsRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(BillsUiState())
    val uiState: StateFlow<BillsUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val billsJob = async { repository.load() }
            val attachmentsJob = async { repository.loadTransactionAttachments().getOrDefault(emptyList()) }
            val contactsJob = async { contactsRepository.load().getOrNull()?.contacts.orEmpty() }
            val txJob = async { transactionsRepository.loadAllPersonalEntries().getOrDefault(emptyList()) }
            val walletsJob = async { accountsRepository.load().getOrNull()?.accounts.orEmpty() }

            val billsRes = billsJob.await()
            val attachments = attachmentsJob.await()
            val contacts = contactsJob.await()
            val txs = txJob.await()
            val wallets = walletsJob.await()

            billsRes.fold(
                onSuccess = { bills ->
                    _uiState.update {
                        it.copy(
                            bills = bills,
                            transactionAttachments = attachments,
                            transactions = txs,
                            wallets = wallets,
                            contacts = contacts,
                            contactNames = contacts.associate { c -> c.contact.id to c.contact.name },
                            isLoading = false,
                            error = null,
                        )
                    }
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = failure.message ?: "Could not load bills")
                    }
                },
            )
        }
    }

    fun selectTab(tab: String) = _uiState.update { it.copy(activeTab = tab) }
    fun onSearchQuery(query: String) = _uiState.update { it.copy(searchQuery = query) }
    fun selectStatusFilter(status: String) = _uiState.update { it.copy(statusFilter = status) }
    fun selectFolderFilter(folder: String) = _uiState.update { it.copy(folderFilter = folder) }

    fun openCreate() = _uiState.update {
        it.copy(
            drawer = BillDrawer.Create,
            imageUrl = "",
            billNumber = "",
            billDate = LocalDate.now().toString(),
            dueDate = "",
            folder = if (it.folderFilter != "All") it.folderFilter else "General",
            status = "unpaid",
            amount = "",
            contactId = "",
            transactionId = "",
            ledgerEntryId = "",
            notes = "",
            formError = null,
        )
    }

    fun openEdit(bill: BillRow) = _uiState.update {
        val meta = extractBillMeta(bill.notes)
        it.copy(
            drawer = BillDrawer.Edit(bill.id),
            imageUrl = if (bill.imageUrl == BILL_NO_IMAGE_URI) "" else bill.imageUrl,
            billNumber = bill.billNumber.orEmpty(),
            billDate = bill.billDate.orEmpty(),
            dueDate = meta.dueDate.orEmpty(),
            folder = meta.folder,
            status = meta.status,
            amount = bill.billAmount?.let(::formatBillAmount).orEmpty(),
            contactId = bill.contactId.orEmpty(),
            transactionId = meta.transactionId.orEmpty(),
            ledgerEntryId = bill.ledgerEntryId.orEmpty(),
            notes = meta.cleanNotes,
            formError = null,
        )
    }

    /** Scan prefill: opens the create drawer with parsed fields; uploads the image when provided. */
    fun openPrefilled(
        amount: String,
        date: String,
        notes: String,
        imageBytes: ByteArray? = null,
        mime: String = "image/jpeg",
    ) {
        openCreate()
        _uiState.update {
            it.copy(
                amount = amount,
                billDate = date.ifBlank { LocalDate.now().toString() },
                notes = notes,
                folder = "Receipts",
            )
        }
        if (imageBytes != null) uploadImage(imageBytes, mime)
    }

    fun openView(id: String) = _uiState.update { it.copy(drawer = BillDrawer.View(id)) }
    fun openViewAttachment(id: String) = _uiState.update { it.copy(drawer = BillDrawer.ViewAttachment(id)) }
    fun openDelete(id: String) = _uiState.update { it.copy(drawer = BillDrawer.Delete(id), reason = "") }

    fun requestMarkPaid(bill: BillRow) {
        val meta = extractBillMeta(bill.notes)
        if (meta.status == "paid") return
        val hasLinkedTx = !meta.transactionId.isNullOrBlank() || !bill.ledgerEntryId.isNullOrBlank()
        if (hasLinkedTx || (bill.billAmount ?: 0.0) <= 0.0) {
            markPaidDirectly(bill)
        } else {
            val defaultWallet = _uiState.value.wallets.firstOrNull { it.isActive }?.id.orEmpty()
            _uiState.update {
                it.copy(
                    drawer = BillDrawer.MarkPaidPrompt(bill.id),
                    payWalletId = defaultWallet,
                    logExpenseOnPaid = defaultWallet.isNotBlank(),
                    formError = null,
                )
            }
        }
    }

    fun closeDrawer() = _uiState.update { it.copy(drawer = BillDrawer.None, formError = null) }

    fun onBillNumber(value: String) = _uiState.update { it.copy(billNumber = value) }
    fun onBillDate(value: String) = _uiState.update { it.copy(billDate = value, formError = null) }
    fun onDueDate(value: String) = _uiState.update { it.copy(dueDate = value, formError = null) }
    fun onFolder(value: String) = _uiState.update { it.copy(folder = value) }
    fun onStatus(value: String) = _uiState.update { it.copy(status = value) }
    fun onAmount(value: String) = _uiState.update { it.copy(amount = value, formError = null) }
    fun onContactId(value: String) = _uiState.update { it.copy(contactId = value) }
    fun onTransactionId(value: String) = _uiState.update { it.copy(transactionId = value) }
    fun onLedgerEntryId(value: String) = _uiState.update { it.copy(ledgerEntryId = value) }
    fun onNotes(value: String) = _uiState.update { it.copy(notes = value) }
    fun onReason(value: String) = _uiState.update { it.copy(reason = value) }
    fun onPayWalletId(value: String) = _uiState.update { it.copy(payWalletId = value, formError = null) }
    fun onLogExpenseOnPaid(value: Boolean) = _uiState.update { it.copy(logExpenseOnPaid = value, formError = null) }

    fun pickAndSaveImage(context: Context, bytes: ByteArray, mime: String) {
        _uiState.update { it.copy(isUploadingImage = true, formError = null) }
        viewModelScope.launch {
            repository.saveLocalAndMaybeUpload(context, bytes, mime).fold(
                onSuccess = { upload ->
                    _uiState.update { it.copy(imageUrl = upload.url, isUploadingImage = false, formError = null) }
                },
                onFailure = { failure ->
                    _uiState.update {
                        it.copy(isUploadingImage = false, formError = failure.message ?: "Could not attach image")
                    }
                },
            )
        }
    }

    fun uploadImage(bytes: ByteArray, mime: String) {
        viewModelScope.launch {
            repository.uploadImage(bytes, mime).fold(
                onSuccess = { upload -> _uiState.update { it.copy(imageUrl = upload.url, formError = null) } },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(formError = failure.message ?: "Could not upload image") }
                },
            )
        }
    }

    fun save() {
        val state = _uiState.value
        val message = validateBillForm(state)
        if (message != null) {
            _uiState.update { it.copy(formError = message) }
            return
        }
        val input = BillInput(
            imageUrl = state.imageUrl.ifBlank { BILL_NO_IMAGE_URI },
            billNumber = state.billNumber.takeIf { it.isNotBlank() },
            billDate = state.billDate.takeIf { it.isNotBlank() },
            billAmount = state.amount.takeIf { it.isNotBlank() }?.toDoubleOrNull(),
            contactId = state.contactId.takeIf { it.isNotBlank() },
            ledgerEntryId = state.ledgerEntryId.takeIf { it.isNotBlank() },
            notes = withBillMeta(
                folder = state.folder,
                status = state.status,
                dueDate = state.dueDate,
                transactionId = state.transactionId,
                notes = state.notes,
            ),
        )
        val editingId = (state.drawer as? BillDrawer.Edit)?.id
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val result = if (editingId == null) repository.create(input) else repository.update(editingId, input)
            result.fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = BillDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isSaving = false, formError = failure.message ?: "Could not save bill")
                    }
                },
            )
        }
    }

    fun create() = save()

    private fun markPaidDirectly(bill: BillRow, linkedTxId: String? = null) {
        val meta = extractBillMeta(bill.notes)
        val nextNotes = withBillMeta(
            folder = meta.folder,
            status = "paid",
            dueDate = meta.dueDate,
            transactionId = linkedTxId ?: meta.transactionId,
            notes = meta.cleanNotes,
        )
        val input = BillInput(
            imageUrl = bill.imageUrl,
            ledgerEntryId = bill.ledgerEntryId,
            contactId = bill.contactId,
            billNumber = bill.billNumber,
            billDate = bill.billDate,
            billAmount = bill.billAmount,
            notes = nextNotes,
        )
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.update(bill.id, input).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, drawer = BillDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { it.copy(isSaving = false, formError = failure.message ?: "Could not update bill") }
                },
            )
        }
    }

    fun confirmMarkPaid(bill: BillRow) {
        val state = _uiState.value
        val shouldLog = state.logExpenseOnPaid && state.payWalletId.isNotBlank() && (bill.billAmount ?: 0.0) > 0.0
        if (!shouldLog) {
            markPaidDirectly(bill)
            return
        }
        val meta = extractBillMeta(bill.notes)
        val desc = bill.billNumber?.takeIf { it.isNotBlank() }?.let { "Bill $it" }
            ?: "${meta.folder} bill"
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val txRes = transactionsRepository.createWalletPayment(
                accountId = state.payWalletId,
                amount = bill.billAmount!!,
                description = desc,
                date = LocalDate.now().toString(),
                notes = meta.cleanNotes.takeIf { it.isNotBlank() },
            )
            txRes.fold(
                onSuccess = { createdTx ->
                    markPaidDirectly(bill, linkedTxId = createdTx.id)
                },
                onFailure = { failure ->
                    _uiState.update {
                        it.copy(isSaving = false, formError = failure.message ?: "Could not log wallet expense")
                    }
                },
            )
        }
    }

    fun delete(id: String, reason: String) {
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.softDelete(id, reason.ifBlank { "Deleted from bills" }).fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = BillDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isSaving = false, formError = failure.message ?: "Could not delete bill")
                    }
                },
            )
        }
    }
}

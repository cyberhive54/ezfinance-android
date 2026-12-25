package com.ezfinance.app.ui.feature.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.capture.CaptureSaveTarget
import com.ezfinance.app.data.capture.CaptureTypeScore
import com.ezfinance.app.data.capture.CaptureTypeScorer
import com.ezfinance.app.data.capture.classifySender
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.AccountInput
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.CaptureApprovalRequest
import com.ezfinance.app.data.repository.CaptureRepository
import com.ezfinance.app.data.repository.CapturedItem
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.data.repository.requiresLast4ForWalletType
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ContactRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

data class ReviewUiState(
    val loading: Boolean = true,
    val items: List<CapturedItem> = emptyList(),
    val index: Int = 0,
    val sortNewestFirst: Boolean = true,
    val savedIds: Set<String> = emptySet(),
    val ignoredIds: Set<String> = emptySet(),
    val skippedIds: Set<String> = emptySet(),
    val completedLabels: Map<String, String> = emptyMap(),
    val finished: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val accounts: List<Account> = emptyList(),
    val categories: List<CategoryRow> = emptyList(),
    val contacts: List<ContactRow> = emptyList(),
    val groups: List<GroupSummary> = emptyList(),
    val rankedTargets: List<CaptureTypeScore> = emptyList(),
    val target: CaptureSaveTarget = CaptureSaveTarget.EXPENSE,
    val editExpanded: Boolean = false,
    val description: String = "",
    val amountText: String = "",
    val date: String = "",
    val categoryName: String = "Uncategorised",
    val accountId: String? = null,
    val toAccountId: String? = null,
    val contactId: String? = null,
    val groupId: String? = null,
    val splitFriendIds: Set<String> = emptySet(),
    val showWalletCreate: Boolean = false,
    val walletName: String = "",
    val walletType: String = "savings",
    val walletLast4: String = "",
    val walletOpening: String = "0",
) {
    val currentItem: CapturedItem? get() = items.getOrNull(index)
    val currentCompletedLabel: String? get() = currentItem?.let { completedLabels[it.row.id] }
    val isCurrentCompleted: Boolean get() = currentCompletedLabel != null
    val progressDone: Int get() = savedIds.size + ignoredIds.size
    val totalForProgress: Int get() = (savedIds.size + ignoredIds.size + skippedIds.size + items.count {
        val id = it.row.id
        id !in savedIds && id !in ignoredIds && id !in skippedIds
    }).coerceAtLeast(items.size)
}

/** Remaining field names that must be filled before the current item can be saved. */
fun reviewMissingFields(state: ReviewUiState): Set<String> = buildSet {
    val amount = state.amountText.toDoubleOrNull()
    if (amount == null || amount <= 0.0) add("amount")
    if (state.description.isBlank()) add("description")
    when (state.target) {
        CaptureSaveTarget.EXPENSE, CaptureSaveTarget.INCOME -> {
            if (state.accountId.isNullOrBlank()) add("accountId")
        }
        CaptureSaveTarget.TRANSFER -> {
            if (state.accountId.isNullOrBlank()) add("accountId")
            if (state.toAccountId.isNullOrBlank() || state.toAccountId == state.accountId) add("toAccountId")
        }
        CaptureSaveTarget.LENT, CaptureSaveTarget.BORROWED -> {
            if (state.contactId.isNullOrBlank()) add("contactId")
        }
        CaptureSaveTarget.GROUP_EXPENSE -> {
            if (state.groupId.isNullOrBlank()) add("groupId")
        }
        CaptureSaveTarget.SPLIT -> {
            if (state.splitFriendIds.isEmpty()) add("friends")
        }
        CaptureSaveTarget.SUBSCRIPTION -> {
            if (state.accountId.isNullOrBlank()) add("accountId")
        }
    }
}

class CaptureReviewViewModel(
    private val capture: CaptureRepository = CaptureRepository(),
    private val accountsRepository: AccountsRepository = AccountsRepository(),
    private val contactsRepository: ContactsRepository = ContactsRepository(),
    private val groupsRepository: GroupsRepository = GroupsRepository(),
    private val transactionsRepository: TransactionsRepository = TransactionsRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    private var started = false

    fun start(defaultCurrency: String = "INR", startItemId: String? = null) {
        if (started) return
        started = true
        viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                runCatching { accountsRepository.ensureDefaultCash(defaultCurrency) }
                val accounts = runCatching { accountsRepository.load().getOrThrow().accounts }.getOrDefault(emptyList())
                val categories = runCatching { transactionsRepository.load().getOrThrow().categories }.getOrDefault(emptyList())
                    .filter { it.isActive }
                val contacts = runCatching {
                    contactsRepository.load().getOrThrow().contacts.map { it.contact }
                }.getOrDefault(emptyList())
                val groups = runCatching { groupsRepository.load().getOrThrow() }.getOrDefault(emptyList())
                    .filter { !it.archived }
                val detected = capture.load("detected").getOrElse { emptyList() }
                Triple(accounts, categories, contacts) to (groups to detected)
            }
            val (accounts, categories, contacts) = snapshot.first
            val (groups, detected) = snapshot.second
            val ordered = sortReviewItems(detected, newestFirst = true)
            val startIndex = startItemId?.let { id -> ordered.indexOfFirst { it.row.id == id } }?.takeIf { it >= 0 } ?: 0
            val finished = ordered.isEmpty()
            _uiState.update {
                it.copy(
                    loading = false,
                    accounts = accounts,
                    categories = categories,
                    contacts = contacts,
                    groups = groups,
                    items = ordered,
                    index = startIndex,
                    sortNewestFirst = true,
                    finished = finished,
                    error = null,
                )
            }
            if (!finished) prefillCurrent()
        }
    }

    private fun sortReviewItems(items: List<CapturedItem>, newestFirst: Boolean): List<CapturedItem> {
        fun epoch(item: CapturedItem): Long =
            runCatching { Instant.parse(item.row.capturedAt).toEpochMilli() }.getOrDefault(0L)
        val comparator = compareBy<CapturedItem> { epoch(it) }
            .thenBy { it.row.id }
        return if (newestFirst) items.sortedWith(comparator.reversed()) else items.sortedWith(comparator)
    }

    private fun prefillCurrent(keepTarget: Boolean = false) {
        val state = _uiState.value
        val item = state.currentItem ?: return
        val f = item.fields
        val accountId = f.suggestedAccountId?.takeIf { id -> state.accounts.any { it.id == id } }
            ?: f.accountLast4?.let { last4 ->
                state.accounts.firstOrNull {
                    it.isActive && it.last4 == last4 && it.currency.equals(f.currency, ignoreCase = true)
                }?.id
            }
            ?: state.accounts.filter { it.isActive }.takeIf { it.size == 1 }?.firstOrNull()?.id
        val matchedGroupId = f.matchedTargetId?.takeIf { f.matchedTargetType == "group" }
        val matchedGroup = matchedGroupId?.let { gid -> state.groups.firstOrNull { it.id == gid } }
        val contactId = f.suggestedContactId?.takeIf { id -> state.contacts.any { it.id == id } }
        val ranked = CaptureTypeScorer.rank(
            item = item,
            selectedAccountId = accountId,
            selectedToAccountId = null,
            selectedContactId = contactId,
            selectedGroupId = matchedGroupId,
        )
        val defaultTarget = when (f.suggestedKind) {
            "split" -> CaptureSaveTarget.SPLIT
            "group" -> CaptureSaveTarget.GROUP_EXPENSE
            "transfer" -> CaptureSaveTarget.TRANSFER
            else -> ranked.first().target
        }
        val chosenTarget = if (keepTarget && state.target in REVIEW_TARGETS) state.target else defaultTarget
        val friends = friendsForGroup(matchedGroup, state.contacts)
        val toAccountId = if (chosenTarget == CaptureSaveTarget.TRANSFER) {
            state.accounts.firstOrNull { it.isActive && it.id != accountId && !it.type.equals("cash", ignoreCase = true) }?.id
                ?: state.accounts.firstOrNull { it.isActive && it.id != accountId }?.id
        } else {
            null
        }
        val senderLabel = runCatching { classifySender(item.row.sender, item.row.source, item.row.rawBody.orEmpty()).label }.getOrNull()
        _uiState.update {
            it.copy(
                rankedTargets = ranked,
                target = chosenTarget,
                editExpanded = false,
                description = f.merchant?.takeIf { m -> m.isNotBlank() } ?: "Payment",
                amountText = f.amount?.toString().orEmpty(),
                date = f.dateStr ?: item.row.capturedAt.take(10),
                categoryName = f.categoryHint?.takeIf { c -> c.isNotBlank() } ?: "Uncategorised",
                accountId = accountId,
                toAccountId = toAccountId,
                contactId = contactId ?: if (chosenTarget == CaptureSaveTarget.LENT || chosenTarget == CaptureSaveTarget.BORROWED) {
                    state.contacts.firstOrNull()?.id
                } else {
                    null
                },
                groupId = matchedGroupId ?: if (chosenTarget == CaptureSaveTarget.GROUP_EXPENSE || chosenTarget == CaptureSaveTarget.SPLIT) {
                    state.groups.firstOrNull()?.id
                } else {
                    null
                },
                splitFriendIds = friends,
                showWalletCreate = accountId == null,
                walletName = accountId?.let { "" } ?: (f.suggestedNewWalletName ?: listOfNotNull(
                    senderLabel,
                    f.accountLast4?.let { "··$it" },
                ).joinToString(" ").takeIf { it.isNotBlank() } ?: ""),
                walletType = f.categoryHint?.takeIf { it.equals("credit", true) } ?: "savings",
                walletLast4 = f.accountLast4.orEmpty(),
                walletOpening = "0",
                error = null,
                message = null,
            )
        }
    }

    private fun friendsForGroup(group: GroupSummary?, contacts: List<ContactRow>): Set<String> {
        if (group == null) return emptySet()
        return group.members
            .filter { it.status != "removed" && it.userId.isNullOrBlank() }
            .mapNotNull { m ->
                contacts.firstOrNull { it.name.equals(m.displayName.trim(), ignoreCase = true) }?.id
            }
            .toSet()
    }

    fun selectTarget(target: CaptureSaveTarget) {
        if (target !in REVIEW_TARGETS) return
        _uiState.update { state ->
            val toAccountId = if (target == CaptureSaveTarget.TRANSFER && state.toAccountId == null) {
                state.accounts.firstOrNull { it.isActive && it.id != state.accountId && !it.type.equals("cash", ignoreCase = true) }?.id
                    ?: state.accounts.firstOrNull { it.isActive && it.id != state.accountId }?.id
            } else state.toAccountId
            val groupId = if ((target == CaptureSaveTarget.GROUP_EXPENSE || target == CaptureSaveTarget.SPLIT) && state.groupId == null) {
                state.groups.firstOrNull()?.id
            } else state.groupId
            val contactId = if ((target == CaptureSaveTarget.LENT || target == CaptureSaveTarget.BORROWED) && state.contactId == null) {
                state.contacts.firstOrNull()?.id
            } else state.contactId
            val friendIds = if (target == CaptureSaveTarget.SPLIT && state.splitFriendIds.isEmpty()) {
                val g = state.groups.firstOrNull { it.id == groupId }
                friendsForGroup(g, state.contacts)
            } else state.splitFriendIds
            state.copy(
                target = target,
                toAccountId = toAccountId,
                groupId = groupId,
                contactId = contactId,
                splitFriendIds = friendIds,
                error = null,
            )
        }
    }

    fun toggleEdit() = _uiState.update { it.copy(editExpanded = !it.editExpanded) }
    fun updateDescription(v: String) = _uiState.update { it.copy(description = v, error = null) }
    fun updateAmount(v: String) = _uiState.update { it.copy(amountText = v, error = null) }
    fun updateDate(v: String) = _uiState.update { it.copy(date = v, error = null) }
    fun updateCategory(v: String) = _uiState.update { it.copy(categoryName = v, error = null) }
    fun selectAccount(id: String) = _uiState.update { it.copy(accountId = id, showWalletCreate = false, error = null) }
    fun selectToAccount(id: String) = _uiState.update { it.copy(toAccountId = id, error = null) }
    fun selectContact(id: String) = _uiState.update { it.copy(contactId = id, error = null) }
    fun selectGroup(id: String) {
        _uiState.update { state ->
            val g = state.groups.firstOrNull { it.id == id }
            val friends = if (state.target == CaptureSaveTarget.SPLIT) friendsForGroup(g, state.contacts) else state.splitFriendIds
            state.copy(groupId = id, splitFriendIds = friends, error = null)
        }
    }
    fun toggleSplitFriend(contactId: String) = _uiState.update { state ->
        val next = if (contactId in state.splitFriendIds) state.splitFriendIds - contactId else state.splitFriendIds + contactId
        state.copy(splitFriendIds = next, error = null)
    }

    fun openWalletCreate() = _uiState.update { it.copy(showWalletCreate = true) }
    fun closeWalletCreate() = _uiState.update { it.copy(showWalletCreate = false) }
    fun updateWalletName(v: String) = _uiState.update { it.copy(walletName = v, error = null) }
    fun updateWalletType(v: String) = _uiState.update { it.copy(walletType = v, error = null) }
    fun updateWalletLast4(v: String) = _uiState.update { it.copy(walletLast4 = v.filter { ch -> ch.isDigit() }.take(4), error = null) }
    fun updateWalletOpening(v: String) = _uiState.update { it.copy(walletOpening = v, error = null) }

    fun createWalletAndSelect() {
        val state = _uiState.value
        val item = state.currentItem ?: return
        val name = state.walletName.trim()
        val last4 = state.walletLast4.ifBlank { item.fields.accountLast4.orEmpty() }
            .filter { it.isDigit() }.take(4)
        if (name.isBlank()) {
            _uiState.update { it.copy(error = "Enter a wallet name.") }
            return
        }
        if (requiresLast4ForWalletType(state.walletType) && last4.length != 4) {
            _uiState.update { it.copy(error = "Enter the 4-digit card or account ending.") }
            return
        }
        val opening = state.walletOpening.toDoubleOrNull() ?: 0.0
        val senderClass = classifySender(item.row.sender, item.row.source, item.row.rawBody.orEmpty())
        _uiState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            accountsRepository.create(
                AccountInput(
                    name = name,
                    type = state.walletType,
                    currency = item.fields.currency,
                    openingBalance = opening,
                    institution = senderClass.label,
                    last4 = last4.takeIf { it.length == 4 },
                    requireLast4 = true,
                ),
            ).fold(
                onSuccess = { created ->
                    capture.upsertAccountLink(senderClass.bankKey, last4.ifBlank { null } ?: item.fields.accountLast4, created.id)
                    val accounts = runCatching { accountsRepository.load().getOrThrow().accounts }.getOrDefault(state.accounts)
                    _uiState.update {
                        it.copy(
                            busy = false,
                            accounts = accounts,
                            accountId = created.id,
                            showWalletCreate = false,
                            message = "Created and linked ${created.name}.",
                        )
                    }
                    prefillCurrent(keepTarget = true)
                    _uiState.update {
                        it.copy(
                            accountId = created.id,
                            showWalletCreate = false,
                            message = "Created and linked ${created.name}.",
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update { it.copy(busy = false, error = e.message ?: "Could not create wallet") }
                },
            )
        }
    }

    fun saveCurrent() {
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (state.isCurrentCompleted || state.busy) return
        val missing = reviewMissingFields(state)
        if (missing.isNotEmpty()) {
            _uiState.update {
                it.copy(error = "Still needed: ${missing.joinToString(", ") { missingReviewLabel(it) }}.")
            }
            return
        }
        val amount = state.amountText.toDoubleOrNull() ?: 0.0
        val description = state.description.trim().ifBlank { item.fields.merchant?.takeIf { it.isNotBlank() } ?: "Payment" }
        val target = state.target
        val date = state.date.ifBlank { item.row.capturedAt.take(10) }
        val category = state.categoryName.trim().takeIf { it.isNotBlank() && !it.equals("Uncategorised", ignoreCase = true) }
        val direction = when (target) {
            CaptureSaveTarget.INCOME, CaptureSaveTarget.BORROWED -> "credit"
            else -> item.fields.direction.ifBlank { "debit" }
        }
        val patched = item.copy(fields = item.fields.copy(merchant = description))
        _uiState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val result: Result<String> = if (target == CaptureSaveTarget.SPLIT) {
                val friends = state.contacts.filter { it.id in state.splitFriendIds }
                capture.approveSplitWithFriends(
                    item = patched,
                    friendNames = friends.map { it.name },
                    friendContactIds = friends.map { it.id },
                    amount = amount,
                    date = date,
                    description = description,
                    category = category,
                    accountId = state.accountId,
                )
            } else {
                capture.approveLinked(
                    CaptureApprovalRequest(
                        item = patched,
                        target = target,
                        accountId = state.accountId,
                        toAccountId = state.toAccountId,
                        category = category ?: "Uncategorised",
                        direction = direction,
                        amount = amount,
                        date = date,
                        description = description,
                        contactId = state.contactId,
                        groupId = state.groupId,
                    ),
                )
            }
            result.fold(
                onSuccess = {
                    withContext(Dispatchers.IO) {
                        listOfNotNull(item.fields.thumbPath, item.fields.originalPath).forEach { path ->
                            runCatching { File(path).delete() }
                        }
                    }
                    markActionCompleted(item.row.id, saved = true, label = "Saved as ${target.label}")
                    _uiState.update { it.copy(busy = false, message = "Saved as ${target.label}.") }
                    advanceAfterAction()
                },
                onFailure = { e ->
                    _uiState.update { it.copy(busy = false, error = e.message ?: "Could not save this payment.") }
                },
            )
        }
    }

    fun ignoreCurrent() {
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (state.isCurrentCompleted || state.busy) return
        _uiState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            capture.dismissItem(item).fold(
                onSuccess = {
                    withContext(Dispatchers.IO) {
                        listOfNotNull(item.fields.thumbPath, item.fields.originalPath).forEach { path ->
                            runCatching { File(path).delete() }
                        }
                    }
                    markActionCompleted(item.row.id, saved = false, label = "Ignored")
                    _uiState.update { it.copy(busy = false, message = "Moved to Ignored.") }
                    advanceAfterAction()
                },
                onFailure = { e ->
                    _uiState.update { it.copy(busy = false, error = e.message ?: "Could not ignore this payment.") }
                },
            )
        }
    }

    fun skipCurrent() {
        val state = _uiState.value
        val item = state.currentItem ?: return
        if (state.isCurrentCompleted) return
        _uiState.update { it.copy(skippedIds = it.skippedIds + item.row.id, error = null) }
        advanceAfterAction()
    }

    private fun markActionCompleted(id: String, saved: Boolean, label: String) {
        _uiState.update { state ->
            state.copy(
                savedIds = if (saved) state.savedIds + id else state.savedIds,
                ignoredIds = if (saved) state.ignoredIds else state.ignoredIds + id,
                skippedIds = state.skippedIds - id,
                completedLabels = state.completedLabels + (id to label),
            )
        }
    }

    private fun advanceAfterAction() {
        val state = _uiState.value
        val currentIndex = state.index
        val nextIndex = (currentIndex + 1 until state.items.size).firstOrNull { i ->
            val id = state.items[i].row.id
            val st = _uiState.value
            id !in st.savedIds && id !in st.ignoredIds && id !in st.skippedIds
        }
        if (nextIndex != null) {
            _uiState.update { it.copy(index = nextIndex, finished = false) }
            prefillCurrent()
        } else {
            _uiState.update { it.copy(finished = true) }
        }
    }

    fun goBack() {
        val state = _uiState.value
        if (state.index <= 0) return
        _uiState.update { it.copy(index = it.index - 1, error = null, message = null) }
        prefillCurrent(keepTarget = true)
    }

    fun goForward() {
        val state = _uiState.value
        val next = (state.index + 1 until state.items.size).firstOrNull { i ->
            val id = state.items[i].row.id
            id !in state.savedIds && id !in state.ignoredIds && id !in state.skippedIds
        }
        if (next != null) {
            _uiState.update { it.copy(index = next, error = null, message = null) }
            prefillCurrent()
        } else {
            _uiState.update { it.copy(finished = true) }
        }
    }

    fun toggleSort() {
        val state = _uiState.value
        val currentId = state.currentItem?.row?.id
        val nextNewest = !state.sortNewestFirst
        val ordered = sortReviewItems(state.items, nextNewest)
        val newIndex = currentId?.let { id -> ordered.indexOfFirst { it.row.id == id } }?.takeIf { it >= 0 } ?: 0
        _uiState.update {
            it.copy(
                items = ordered,
                index = newIndex,
                sortNewestFirst = nextNewest,
            )
        }
    }

    fun reviewSkipped() {
        val state = _uiState.value
        val skipped = state.items.filter { it.row.id in state.skippedIds }
        if (skipped.isEmpty()) return
        _uiState.update {
            it.copy(
                items = skipped,
                index = 0,
                skippedIds = emptySet(),
                finished = false,
                error = null,
                message = null,
            )
        }
        prefillCurrent()
    }

    fun clearMessage() = _uiState.update { it.copy(message = null, error = null) }

    companion object {
        val REVIEW_TARGETS: List<CaptureSaveTarget> = listOf(
            CaptureSaveTarget.EXPENSE,
            CaptureSaveTarget.INCOME,
            CaptureSaveTarget.TRANSFER,
            CaptureSaveTarget.BORROWED,
            CaptureSaveTarget.LENT,
            CaptureSaveTarget.GROUP_EXPENSE,
            CaptureSaveTarget.SPLIT,
        )
    }
}

fun missingReviewLabel(key: String): String = when (key) {
    "amount" -> "Amount"
    "description" -> "Description"
    "accountId" -> "Wallet"
    "toAccountId" -> "To wallet"
    "contactId" -> "Person"
    "groupId" -> "Group"
    "friends" -> "Friends"
    else -> key.replaceFirstChar { it.uppercase() }
}

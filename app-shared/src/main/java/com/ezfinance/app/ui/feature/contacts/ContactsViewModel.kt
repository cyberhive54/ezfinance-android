package com.ezfinance.app.ui.feature.contacts

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.ContactInput
import com.ezfinance.app.data.model.ContactInvitationRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.ContactActivity
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.ContactsSnapshot
import com.ezfinance.app.data.repository.ContactSummary
import com.ezfinance.app.data.repository.ScoredContact
import com.ezfinance.app.data.repository.smartSearchContacts
import com.ezfinance.app.data.repository.sortContacts
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.LedgerPerspective
import com.ezfinance.app.ui.common.TrendPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

enum class ContactView(val key: String) {
    CARD("card"),
    LIST("list"),
    GRID("grid"),
}

sealed interface ContactDrawer {
    data object None : ContactDrawer
    data class Form(val id: String? = null) : ContactDrawer
    data class Detail(val id: String) : ContactDrawer
    data class Delete(val id: String) : ContactDrawer
    data class LinkInvite(val id: String) : ContactDrawer
    data object AcceptInvite : ContactDrawer
}

data class ContactsUiState(
    val snapshot: ContactsSnapshot? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val categoryFilter: String = "all",
    val sort: String = ContactSort.RELEVANCE.key,
    val view: String = ContactView.CARD.key,
    val drawer: ContactDrawer = ContactDrawer.None,
    val name: String = "",
    val type: String = "other",
    val phone: String = "",
    val email: String = "",
    val upiId: String = "",
    val address: String = "",
    val notes: String = "",
    val reason: String = "",
    val photoUrl: String = "",
    val inviteEmail: String = "",
    val inviteCodeInput: String = "",
    val acceptLocalContactId: String = "",
    val acceptShareHistory: Boolean = false,
    val generatedInvite: ContactInvitationRow? = null,
    val formError: String? = null,
    val statusBanner: String? = null,
    val isSaving: Boolean = false,
    val entries: List<TransactionRow> = emptyList(),
    val today: LocalDate = LocalDate.now(),
)

/** Search highlighting: the matched run is emitted first, then the remainder. */
fun highlightSegments(text: String, query: String): List<Pair<String, Boolean>> {
    val needle = query.trim()
    if (needle.isBlank()) return listOf(text to false)
    val index = text.lowercase().indexOf(needle.lowercase())
    if (index < 0) return listOf(text to false)
    val matched = text.substring(index, index + needle.length)
    val rest = text.substring(index + needle.length)
    return buildList {
        add(matched to true)
        if (rest.isNotEmpty()) add(rest to false)
    }
}

fun sortLabel(sort: String): String = "Sort: $sort"

private val SORT_LABELS = mapOf(
    "relevance" to "Relevance", "name-asc" to "Name A–Z", "name-desc" to "Name Z–A",
    "added-desc" to "Newest added", "added-asc" to "Oldest added",
    "balance-desc" to "Balance high–low", "balance-asc" to "Balance low–high",
    "recent-desc" to "Most recent", "recent-asc" to "Oldest activity",
)

fun sortDisplayLabel(sort: String): String = SORT_LABELS[sort] ?: "Sort"

fun viewLabel(view: String): String = when (view) {
    "card" -> "Cards"
    "list" -> "List"
    "grid" -> "Grid"
    else -> view
}

fun avatarInitial(name: String): String =
    name.trim().firstOrNull()?.uppercase() ?: "?"

/** Six months ending at the anchor; the snapshot is applied once per entry. */
fun contactTrend(entries: List<TransactionRow>, contactId: String, anchor: LocalDate): List<TrendPoint> {
    val months = (5 downTo 0).map { anchor.withDayOfMonth(1).minusMonths(it.toLong()) }
    return months.map { month ->
        val prefix = month.toString().take(7)
        val rows = entries.filter { it.contactId == contactId && it.date.startsWith(prefix) && it.deletedAt == null }
        var income = 0.0
        var expenses = 0.0
        rows.forEach { row ->
            val rate = if (row.currency == "USD") 1.0 else row.fxRateToUsd.takeIf { it > 0 } ?: return@forEach
            if (row.direction == "in") income += row.amount * rate else expenses += row.amount * rate
        }
        TrendPoint(
            label = month.month.getDisplayName(TextStyle.SHORT, Locale.US),
            income = kotlin.math.floor(income * 100.0 + 0.5) / 100.0,
            expenses = kotlin.math.floor(expenses * 100.0 + 0.5) / 100.0,
        )
    }
}

/** Per-currency 6-month trend (You Gave vs You Got) without silent cross-currency USD blending. */
fun contactTrendForCurrency(
    entries: List<TransactionRow>,
    contactId: String,
    currency: String,
    anchor: LocalDate,
    viewerUserId: String? = null,
): List<TrendPoint> {
    val targetCurrency = currency.uppercase()
    val months = (5 downTo 0).map { anchor.withDayOfMonth(1).minusMonths(it.toLong()) }
    return months.map { month ->
        val prefix = month.toString().take(7)
        val rows = entries.filter {
            it.contactId == contactId &&
                it.currency.equals(targetCurrency, ignoreCase = true) &&
                it.date.startsWith(prefix) &&
                it.deletedAt == null
        }
        var gaveMinor = 0L
        var gotMinor = 0L
        rows.forEach { row ->
            val minor = row.amountMinor ?: CurrencySpec.toMinorUnits(row.amount, targetCurrency)
            val dir = if (viewerUserId != null) LedgerPerspective.viewerDirection(row, viewerUserId) else row.direction
            if (dir == "in") gaveMinor += minor else gotMinor += minor
        }
        TrendPoint(
            label = month.month.getDisplayName(TextStyle.SHORT, Locale.US),
            income = CurrencySpec.fromMinorUnitsDouble(gaveMinor, targetCurrency),
            expenses = CurrencySpec.fromMinorUnitsDouble(gotMinor, targetCurrency),
        )
    }
}

class ContactsViewModel(private val repository: ContactsRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(ContactsUiState())
    val uiState: StateFlow<ContactsUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { snapshot -> _uiState.update { it.copy(snapshot = snapshot, isLoading = false, error = null) } },
                onFailure = { failure ->
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = failure.message ?: "Could not load contacts")
                    }
                },
            )
        }
    }

    fun onQuery(value: String) = _uiState.update { it.copy(query = value) }
    fun selectCategoryFilter(category: String) = _uiState.update { it.copy(categoryFilter = category) }
    fun selectSort(value: String) = _uiState.update { it.copy(sort = value) }
    fun selectView(value: String) = _uiState.update { it.copy(view = value) }
    fun clearBanner() = _uiState.update { it.copy(statusBanner = null) }

    fun visibleContacts(): List<ScoredContact> {
        val state = _uiState.value
        val summaries = state.snapshot?.contacts ?: return emptyList()
        val catFiltered = if (state.categoryFilter == "all") {
            summaries
        } else {
            summaries.filter { it.contact.type.equals(state.categoryFilter, ignoreCase = true) }
        }
        val scored = smartSearchContacts(catFiltered.map { it.contact }, state.query)
        val scores = scored.associate { it.contact.id to it.score }
        val balances = catFiltered.associate { it.contact.id to it.balance }
        val lastDates = catFiltered.associate { it.contact.id to it.activity.lastDate }
        val ordered = sortContacts(scored.map { it.contact }, state.sort, balances, lastDates)
        return ordered.map { ScoredContact(it, scores[it.id] ?: 0) }
    }

    fun summary(id: String): ContactSummary? =
        _uiState.value.snapshot?.contacts?.firstOrNull { it.contact.id == id }

    fun detail(id: String): ContactActivity? =
        _uiState.value.snapshot?.contacts?.firstOrNull { it.contact.id == id }?.activity

    fun openCreate() = _uiState.update {
        it.copy(
            drawer = ContactDrawer.Form(null),
            name = "", type = "other", phone = "", email = "", upiId = "", address = "", notes = "",
            photoUrl = "", formError = null,
        )
    }

    fun openEdit(id: String) {
        val contact = _uiState.value.snapshot?.contacts?.firstOrNull { it.contact.id == id }?.contact ?: return
        _uiState.update {
            it.copy(
                drawer = ContactDrawer.Form(id),
                name = contact.name,
                type = contact.type,
                phone = contact.phone.orEmpty(),
                email = contact.email.orEmpty(),
                upiId = contact.upiId.orEmpty(),
                address = contact.address.orEmpty(),
                notes = contact.notes.orEmpty(),
                photoUrl = contact.photoUrl.orEmpty(),
                formError = null,
            )
        }
    }

    fun openDetail(id: String) = _uiState.update { it.copy(drawer = ContactDrawer.Detail(id)) }
    fun openDelete(id: String) = _uiState.update { it.copy(drawer = ContactDrawer.Delete(id)) }

    fun openLinkInvite(id: String) {
        val summary = summary(id)
        _uiState.update {
            it.copy(
                drawer = ContactDrawer.LinkInvite(id),
                inviteEmail = summary?.contact?.email.orEmpty(),
                generatedInvite = summary?.linkDetails?.invitation,
                formError = null,
            )
        }
    }

    fun openAcceptInvite(defaultCode: String = "") = _uiState.update {
        val firstId = it.snapshot?.contacts?.firstOrNull()?.contact?.id.orEmpty()
        it.copy(
            drawer = ContactDrawer.AcceptInvite,
            inviteCodeInput = defaultCode,
            acceptLocalContactId = firstId,
            acceptShareHistory = false,
            formError = null,
        )
    }

    fun closeDrawer() = _uiState.update { it.copy(drawer = ContactDrawer.None, formError = null) }

    fun onName(value: String) = _uiState.update { it.copy(name = value, formError = null) }
    fun onType(value: String) = _uiState.update { it.copy(type = value) }
    fun onPhone(value: String) = _uiState.update { it.copy(phone = value) }
    fun onEmail(value: String) = _uiState.update { it.copy(email = value) }
    fun onUpiId(value: String) = _uiState.update { it.copy(upiId = value) }
    fun onAddress(value: String) = _uiState.update { it.copy(address = value) }
    fun onNotes(value: String) = _uiState.update { it.copy(notes = value) }
    fun onPhotoUrl(value: String) = _uiState.update { it.copy(photoUrl = value) }
    fun onReason(value: String) = _uiState.update { it.copy(reason = value) }
    fun onInviteEmail(value: String) = _uiState.update { it.copy(inviteEmail = value, formError = null) }
    fun onInviteCodeInput(value: String) = _uiState.update { it.copy(inviteCodeInput = value, formError = null) }
    fun onAcceptLocalContact(id: String) = _uiState.update { it.copy(acceptLocalContactId = id, formError = null) }
    fun onAcceptShareHistory(value: Boolean) = _uiState.update { it.copy(acceptShareHistory = value) }

    fun savePhotoFromUri(context: Context, uri: Uri) {
        val editingId = (_uiState.value.drawer as? ContactDrawer.Form)?.id
        viewModelScope.launch {
            repository.saveLocalPhoto(context, uri, editingId).fold(
                onSuccess = { path -> _uiState.update { it.copy(photoUrl = path, formError = null) } },
                onFailure = { failure ->
                    _uiState.update { it.copy(formError = failure.message ?: "Could not attach photo") }
                },
            )
        }
    }

    fun uploadPhoto(bytes: ByteArray, mime: String) {
        viewModelScope.launch {
            repository.uploadPhoto(bytes, mime).fold(
                onSuccess = { url -> _uiState.update { it.copy(photoUrl = url, formError = null) } },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(formError = failure.message ?: "Could not upload photo") }
                },
            )
        }
    }

    fun sendInvite(contactId: String) {
        val email = _uiState.value.inviteEmail.takeIf { it.isNotBlank() }
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.sendLinkInvite(contactId, email).fold(
                onSuccess = { inv ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            generatedInvite = inv,
                            statusBanner = "Invite code ${inv.inviteCode} ready to share",
                        )
                    }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { it.copy(isSaving = false, formError = failure.message ?: "Could not create invite") }
                },
            )
        }
    }

    fun acceptInvite() {
        val state = _uiState.value
        val code = state.inviteCodeInput.trim()
        if (code.isBlank()) {
            _uiState.update { it.copy(formError = "Enter an invite code or link ID") }
            return
        }
        if (state.acceptLocalContactId.isBlank()) {
            _uiState.update { it.copy(formError = "Choose a local contact to pair with") }
            return
        }
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val scope = if (state.acceptShareHistory) "selected_historical" else "future_only"
            repository.acceptInvite(code, state.acceptLocalContactId, scope).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            drawer = ContactDrawer.None,
                            statusBanner = "Friend linked (${if (state.acceptShareHistory) "history & future" else "future entries only"})",
                        )
                    }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { it.copy(isSaving = false, formError = failure.message ?: "Could not accept invite") }
                },
            )
        }
    }

    fun unlinkSettling(linkId: String, contactId: String) {
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.unlinkSettling(linkId, contactId).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            drawer = ContactDrawer.None,
                            statusBanner = "Contact unlinked; existing shared debts kept for settlement",
                        )
                    }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { it.copy(isSaving = false, formError = failure.message ?: "Could not unlink contact") }
                },
            )
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.name.isBlank()) {
            _uiState.update { it.copy(formError = "Name is required") }
            return
        }
        val input = ContactInput(
            name = state.name.trim(),
            type = state.type,
            phone = state.phone.takeIf { it.isNotBlank() },
            email = state.email.takeIf { it.isNotBlank() },
            address = state.address.takeIf { it.isNotBlank() },
            notes = state.notes.takeIf { it.isNotBlank() },
            photoUrl = state.photoUrl.takeIf { it.isNotBlank() },
            upiId = state.upiId.takeIf { it.isNotBlank() },
        )
        val editing = (state.drawer as? ContactDrawer.Form)?.id
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val result = if (editing == null) repository.create(input) else repository.update(editing, input)
            result.fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = ContactDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(isSaving = false, formError = failure.message ?: "Could not save contact") }
                },
            )
        }
    }

    fun delete(id: String, reason: String) {
        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            repository.softDelete(id, reason.ifBlank { "Removed from contacts" }).fold(
                onSuccess = {
                    _uiState.update { current -> current.copy(isSaving = false, drawer = ContactDrawer.None) }
                    load()
                },
                onFailure = { failure ->
                    _uiState.update { current -> current.copy(isSaving = false, formError = failure.message ?: "Could not delete contact") }
                },
            )
        }
    }
}

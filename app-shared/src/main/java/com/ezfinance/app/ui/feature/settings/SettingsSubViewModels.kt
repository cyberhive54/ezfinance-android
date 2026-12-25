package com.ezfinance.app.ui.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.CategoryUsageCount
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.model.ProfileRow
import com.ezfinance.app.data.repository.ExchangeRatesRepository
import com.ezfinance.app.data.repository.ProfileRepository
import com.ezfinance.app.data.repository.TaxonomyRepository
import com.ezfinance.app.data.repository.validateProfileName
import com.ezfinance.app.ui.theme.ThemeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// --- Profile (offline-first with optional cloud sync) -----------------------

data class ProfileUiState(
    val profile: ProfileRow? = null,
    val name: String = "",
    val email: String = "",
    val localAvatarPath: String = "",
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val message: String? = null,
    val error: String? = null,
)

class ProfileViewModel(
    private val repository: ProfileRepository,
    private val emailProvider: () -> String = { "" },
    /** False when this build has no attachments signer configured. */
    private val signerConfigured: Boolean = true,
    private val themeStore: ThemeStore? = null,
    private val appContext: Context? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            val localPrefs = themeStore?.preferences?.first()
            val localName = localPrefs?.displayName.orEmpty()
            val localAvatar = localPrefs?.localAvatarPath.orEmpty()
            val email = emailProvider()
            val remote = if (email.isNotBlank()) repository.load().getOrNull() else null
            val resolvedName = localName.ifBlank { remote?.fullName.orEmpty() }
            if (localName.isBlank() && resolvedName.isNotBlank()) {
                runCatching { themeStore?.setDisplayName(resolvedName) }
            }
            _uiState.update {
                it.copy(
                    profile = remote,
                    name = resolvedName,
                    email = email,
                    localAvatarPath = localAvatar,
                    isLoading = false,
                    error = null,
                )
            }
        }
    }

    fun onNameChange(value: String) = _uiState.update { it.copy(name = value, error = null, message = null) }

    fun reportPhotoError(message: String) = _uiState.update { it.copy(error = message, message = null) }

    fun save() {
        val candidate = _uiState.value.name.trim()
        val problem = validateProfileName(candidate)
        if (problem != null) {
            _uiState.update { it.copy(error = problem, message = null) }
            return
        }
        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        viewModelScope.launch {
            runCatching { themeStore?.setDisplayName(candidate) }
            val remoteUpdated = if (_uiState.value.email.isNotBlank()) {
                repository.saveName(candidate).getOrNull()
            } else null
            _uiState.update {
                it.copy(
                    profile = remoteUpdated ?: it.profile,
                    name = candidate,
                    isSaving = false,
                    message = "Profile saved.",
                )
            }
        }
    }

    /** Saves a JPEG avatar locally in private app storage (works 100% offline). */
    fun saveLocalPhoto(jpegBytes: ByteArray) {
        if (jpegBytes.isEmpty()) {
            _uiState.update { it.copy(error = "That image could not be read. Try choosing it again.", message = null) }
            return
        }
        val ctx = appContext
        if (ctx == null) {
            uploadPhoto(jpegBytes, "image/jpeg")
            return
        }
        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(ctx.filesDir, "avatars").apply { mkdirs() }
                    // Unique filename avoids bitmap cache collisions when replacing photos.
                    dir.listFiles()?.forEach { it.delete() }
                    val dest = File(dir, "profile_${System.currentTimeMillis()}.jpg")
                    dest.writeBytes(jpegBytes)
                    dest.absolutePath
                }
            }
            savedPath.fold(
                onSuccess = { path ->
                    runCatching { themeStore?.setLocalAvatarPath(path) }
                    if (signerConfigured && _uiState.value.email.isNotBlank()) {
                        runCatching { repository.uploadPhoto(jpegBytes, "image/jpeg") }
                    }
                    _uiState.update {
                        it.copy(
                            localAvatarPath = path,
                            isSaving = false,
                            message = "Profile photo updated.",
                            error = null,
                        )
                    }
                },
                onFailure = {
                    _uiState.update {
                        it.copy(isSaving = false, error = "Could not save photo on this device. Try again.")
                    }
                },
            )
        }
    }

    fun uploadPhoto(bytes: ByteArray, mime: String) {
        val preflight = when {
            !signerConfigured -> "Photo upload isn't set up in this build yet (no signer URL configured), so your photo was not changed."
            mime !in setOf("image/jpeg", "image/png", "image/webp") ->
                "Use a JPEG, PNG or WebP image."
            bytes.isEmpty() -> "That image could not be read. Try choosing it again."
            bytes.size > PROFILE_PHOTO_MAX_BYTES ->
                "That photo is larger than 3 MB. Choose a smaller image."
            else -> null
        }
        if (preflight != null) {
            _uiState.update { it.copy(error = preflight, message = null) }
            return
        }
        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        viewModelScope.launch {
            repository.uploadPhoto(bytes, mime).fold(
                onSuccess = { profile ->
                    _uiState.update { it.copy(profile = profile, isSaving = false, message = "Photo updated.") }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isSaving = false, error = friendlyPhotoError(error))
                    }
                },
            )
        }
    }

    fun removePhoto() {
        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        viewModelScope.launch {
            val currentPath = _uiState.value.localAvatarPath
            withContext(Dispatchers.IO) {
                if (currentPath.isNotBlank()) runCatching { File(currentPath).delete() }
                appContext?.let { ctx ->
                    runCatching { File(ctx.filesDir, "avatars").deleteRecursively() }
                }
            }
            runCatching { themeStore?.setLocalAvatarPath("") }
            val updatedRemote = if (_uiState.value.email.isNotBlank()) {
                repository.removePhoto().getOrNull()
            } else null
            _uiState.update {
                it.copy(
                    profile = updatedRemote ?: it.profile?.copy(avatarUrl = null),
                    localAvatarPath = "",
                    isSaving = false,
                    message = "Photo removed.",
                )
            }
        }
    }
}

const val PROFILE_PHOTO_MAX_BYTES = 3 * 1024 * 1024

/** Maps signer/upload failures to copy that names the actual problem. */
fun friendlyPhotoError(error: Throwable): String {
    val raw = error.message.orEmpty()
    return when {
        "signer" in raw.lowercase() || "allowlist" in raw.lowercase() ||
            "https" in raw.lowercase() || "not configured" in raw.lowercase() ->
            "Photo upload isn't set up in this build yet (signer not configured), so your photo was not changed."
        "only jpeg" in raw.lowercase() -> "Use a JPEG, PNG or WebP image."
        "image must be between" in raw.lowercase() -> "That photo is larger than 3 MB. Choose a smaller image."
        raw.isNotBlank() -> raw
        else -> "The photo could not be uploaded. Try again."
    }
}

// --- Categories & priorities (step 35 + upgrades) ---------------------------

data class TaxonomyUiState(
    val kind: String = "expense",
    val searchQuery: String = "",
    val expenseCategories: List<CategoryRow> = emptyList(),
    val incomeCategories: List<CategoryRow> = emptyList(),
    val usageCounts: Map<String, CategoryUsageCount> = emptyMap(),
    val priorities: List<PriorityRow> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val message: String? = null,
) {
    val visibleCategories: List<CategoryRow>
        get() {
            val base = if (kind == "income") incomeCategories else expenseCategories
            val needle = searchQuery.trim().lowercase()
            return if (needle.isEmpty()) base else base.filter { it.name.lowercase().contains(needle) }
        }

    fun allCategoriesOfKind(categoryKind: String): List<CategoryRow> =
        if (categoryKind == "income") incomeCategories else expenseCategories
}

class TaxonomyViewModel(
    private val repository: TaxonomyRepository = TaxonomyRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(TaxonomyUiState())
    val uiState: StateFlow<TaxonomyUiState> = _uiState.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            val expense = repository.loadCategories("expense")
            val income = repository.loadCategories("income")
            val priorities = repository.loadPriorities()
            val usage = repository.loadCategoryUsageCounts().getOrDefault(emptyMap())
            val failure = expense.exceptionOrNull() ?: income.exceptionOrNull() ?: priorities.exceptionOrNull()
            _uiState.update {
                it.copy(
                    expenseCategories = expense.getOrDefault(emptyList()),
                    incomeCategories = income.getOrDefault(emptyList()),
                    usageCounts = usage,
                    priorities = priorities.getOrDefault(emptyList()),
                    isLoading = false,
                    error = failure?.message,
                )
            }
        }
    }

    fun setKind(kind: String) = _uiState.update { it.copy(kind = kind) }
    fun setSearchQuery(query: String) = _uiState.update { it.copy(searchQuery = query) }
    fun clearMessage() = _uiState.update { it.copy(message = null) }

    fun addCategory(name: String, color: String? = null, icon: String? = null) = mutate {
        repository.addCategory(name, _uiState.value.kind, color, icon)
    }

    fun renameCategory(id: String, name: String) = mutate { repository.renameCategory(id, name) }

    fun updateCategoryDetails(id: String, name: String, color: String?, icon: String?) = mutate {
        repository.updateCategoryDetails(id, name, color, icon)
    }

    fun deleteCategory(id: String) = mutate { repository.deleteCategory(id) }

    fun deleteCategoryWithReassign(id: String, reassignToCategoryId: String?) = mutate(
        successMessage = if (reassignToCategoryId.isNullOrBlank()) {
            "Category deleted."
        } else {
            "Category deleted and entries reassigned."
        },
    ) {
        repository.deleteCategoryWithReassign(id, reassignToCategoryId)
    }

    fun addPriority(name: String, color: String? = null) = mutate {
        repository.addPriority(name, color)
    }

    fun renamePriority(id: String, name: String) = mutate { repository.renamePriority(id, name) }

    fun updatePriorityDetails(id: String, name: String, rank: Int, color: String?) = mutate {
        repository.updatePriorityDetails(id, name, rank, color)
    }

    fun movePriority(id: String, delta: Int) {
        val current = _uiState.value.priorities.sortedBy { it.rank }.toMutableList()
        val index = current.indexOfFirst { it.id == id }
        val targetIndex = index + delta
        if (index < 0 || targetIndex !in current.indices) return
        val moved = current.removeAt(index)
        current.add(targetIndex, moved)
        val reRanked = current.mapIndexed { idx, row -> row.copy(rank = idx + 1) }
        _uiState.update { it.copy(priorities = reRanked, error = null) }
        mutate { repository.reorderPriorities(reRanked.map { it.id }) }
    }

    fun deletePriority(id: String) = mutate { repository.deletePriority(id) }

    private fun <T> mutate(successMessage: String? = null, block: suspend () -> Result<T>) {
        viewModelScope.launch {
            block().fold(
                onSuccess = {
                    _uiState.update { it.copy(error = null, message = successMessage ?: it.message) }
                    reload()
                },
                onFailure = { error ->
                    _uiState.update { it.copy(error = error.message ?: "Could not save. Try again.") }
                },
            )
        }
    }
}

// --- Exchange rates (step 35) ------------------------------------------------

data class ExchangeUiState(
    val rates: List<ExchangeRateRow> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isSaving: Boolean = false,
    val message: String? = null,
    val error: String? = null,
)

class ExchangeViewModel(
    private val repository: ExchangeRatesRepository = ExchangeRatesRepository(),
    private val defaultCurrencyProvider: () -> String = { "USD" },
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExchangeUiState())
    val uiState: StateFlow<ExchangeUiState> = _uiState.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { rates -> _uiState.update { it.copy(rates = rates, isLoading = false, error = null) } },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isLoading = false, error = error.message ?: "Exchange rates could not be loaded.")
                    }
                },
            )
        }
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true, error = null, message = null) }
        viewModelScope.launch {
            repository.refreshDaily(defaultCurrencyProvider()).fold(
                onSuccess = { count ->
                    _uiState.update {
                        it.copy(
                            isRefreshing = false,
                            message = if (count == 0) "No new rates were available." else "Refreshed $count rates.",
                        )
                    }
                    reload()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isRefreshing = false, error = error.message ?: "Rates could not be refreshed.")
                    }
                },
            )
        }
    }

    fun saveManual(from: String, to: String, date: String, rate: Double) {
        _uiState.update { it.copy(isSaving = true, error = null, message = null) }
        viewModelScope.launch {
            repository.saveManual(from, to, date, rate).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, message = "Manual rate saved.") }
                    reload()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(isSaving = false, error = error.message ?: "The rate could not be saved.")
                    }
                },
            )
        }
    }
}

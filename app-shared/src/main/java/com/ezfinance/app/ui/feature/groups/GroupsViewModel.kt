package com.ezfinance.app.ui.feature.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupMemberInput
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GroupsUiState(
    val groups: List<GroupSummary> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val selectedId: String? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val showCreateSheet: Boolean = false,
    val showJoinSheet: Boolean = false,
    val joinCodeInput: String = "",
    val lastInviteBanner: String? = null,
    val error: String? = null,
) {
    val selected: GroupSummary? get() = groups.firstOrNull { it.id == selectedId }
}

class GroupsViewModel(
    private val repository: GroupsRepository,
    private val contactsRepository: ContactsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GroupsUiState())
    val uiState: StateFlow<GroupsUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            repository.load().fold(
                onSuccess = { groups ->
                    val contactNames = runCatching {
                        contactsRepository.load().getOrThrow().contacts.associate { it.contact.id to it.contact.name }
                    }.getOrDefault(emptyMap())
                    val groupMemberNames = groups.flatMap { it.members }.associate {
                        (it.userId ?: it.id) to it.displayName
                    }
                    val mergedNames = contactNames + groupMemberNames
                    _uiState.update { current ->
                        current.copy(
                            groups = groups,
                            memberNames = mergedNames,
                            isLoading = false,
                            error = null,
                            selectedId = groups.firstOrNull { it.id == current.selectedId }?.id,
                        )
                    }
                },
                onFailure = {
                    _uiState.update { current ->
                        current.copy(isLoading = false, error = it.message ?: "Could not load groups")
                    }
                },
            )
        }
    }

    fun select(id: String) = _uiState.update { it.copy(selectedId = if (it.selectedId == id) null else id) }
    fun openCreateSheet() = _uiState.update { it.copy(showCreateSheet = true, error = null) }
    fun closeCreateSheet() = _uiState.update { it.copy(showCreateSheet = false, error = null) }
    fun openJoinSheet() = _uiState.update { it.copy(showJoinSheet = true, joinCodeInput = "", error = null) }
    fun closeJoinSheet() = _uiState.update { it.copy(showJoinSheet = false, error = null) }
    fun onJoinCodeChanged(code: String) = _uiState.update { it.copy(joinCodeInput = code) }
    fun clearBanner() = _uiState.update { it.copy(lastInviteBanner = null) }

    fun createGroup(
        name: String,
        currency: String,
        icon: String?,
        color: String?,
        simplifyDebts: Boolean,
        inviteCode: String?,
        members: List<GroupMemberInput>,
    ) {
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            repository.createGroup(
                name = name,
                defaultCurrency = currency,
                icon = icon,
                color = color,
                simplifyDebts = simplifyDebts,
                inviteCode = inviteCode,
                members = members,
            ).fold(
                onSuccess = { created ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            showCreateSheet = false,
                            lastInviteBanner = "Created ${created.name} · Code ${created.inviteCode ?: ""}",
                        )
                    }
                    load()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSaving = false, error = err.message ?: "Could not create group") }
                },
            )
        }
    }

    fun joinOrClaimByCode(displayName: String = "You") {
        val rawCode = _uiState.value.joinCodeInput.trim()
        if (rawCode.isBlank()) {
            _uiState.update { it.copy(error = "Enter a group invite code") }
            return
        }
        val normalized = com.ezfinance.app.data.sync.NostrCrypto.normalizeInviteCode(rawCode)
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val result = runCatching {
                val engine = OfflineRuntime.engine
                val userId = OfflineRuntime.activeUserId()
                val groups = engine.listGroups(userId)
                val byCode = groups.firstOrNull {
                    it.inviteCode.equals(rawCode, ignoreCase = true) ||
                        (normalized.isNotBlank() && it.inviteCode?.let { c -> com.ezfinance.app.data.sync.NostrCrypto.normalizeInviteCode(c) } == normalized)
                }
                if (byCode != null) {
                    val placeholders = engine.listGroupMembers(listOf(byCode.id))
                        .filter { it.status == "placeholder" }
                    val target = placeholders.firstOrNull()
                    if (target != null) {
                        repository.claimPlaceholder(byCode.id, target.id, null, displayName).getOrThrow()
                    } else {
                        repository.addMember(byCode.id, GroupMemberInput(displayName = displayName, userId = userId)).getOrThrow()
                    }
                    "Joined ${byCode.name}"
                } else {
                    val tokenHash = com.ezfinance.app.data.repository.sha256Hex(rawCode)
                    val matchedInv = groups.flatMap { engine.listGroupInvitations(it.id) }
                        .firstOrNull { it.claimTokenHash == tokenHash && it.consumedAt == null }
                    if (matchedInv != null) {
                        repository.claimPlaceholder(matchedInv.groupId, matchedInv.groupMemberId, rawCode, displayName).getOrThrow()
                        "Claimed group slot successfully"
                    } else {
                        // Not on this phone yet — look up the 8-character invite code on online sync.
                        when (val remote = com.ezfinance.app.data.sync.NostrRelayPool.joinByInviteCode(rawCode)) {
                            is com.ezfinance.app.data.sync.NostrRelayPool.JoinResult.Joined -> {
                                com.ezfinance.app.data.sync.RemoteGroupSyncApplier.ensureLocalGroupForJoin(
                                    profile = remote.profile,
                                    name = remote.name,
                                    emoji = remote.emoji,
                                    currency = remote.currency,
                                )
                                "Joined ${remote.name}"
                            }
                            is com.ezfinance.app.data.sync.NostrRelayPool.JoinResult.Failed -> {
                                error(remote.reason)
                            }
                        }
                    }
                }
            }
            result.fold(
                onSuccess = { msg ->
                    _uiState.update { it.copy(isSaving = false, showJoinSheet = false, lastInviteBanner = msg) }
                    load()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSaving = false, error = err.message ?: "Could not join group") }
                },
            )
        }
    }

    fun deleteGroup(groupId: String) {
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            repository.deleteGroup(groupId).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, lastInviteBanner = "Group deleted") }
                    load()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSaving = false, error = err.message ?: "Could not delete group") }
                },
            )
        }
    }
}

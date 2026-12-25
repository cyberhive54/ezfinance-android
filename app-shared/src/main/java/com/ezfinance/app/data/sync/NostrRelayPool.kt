package com.ezfinance.app.data.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Offline-local-only group sync facade for EZfinance Open.
 *
 * The paid builds implement online group sync behind the premium contracts. In the
 * open-source build this object performs **no network I/O**: groups stay local, status is
 * always [GroupSyncStatus.OfflineOnly], and online join/invite/rotation calls fail with a
 * clear message. Local split groups and `.ezgroup` import/export continue to work offline.
 */
object NostrRelayPool {

    sealed class JoinResult {
        data class Joined(
            val profile: GroupSyncProfile,
            val name: String,
            val alreadyMember: Boolean = false,
            val emoji: String = "",
            val currency: String = "INR",
            val usedLegacyEnvelope: Boolean = false,
        ) : JoinResult()

        data class Failed(val reason: String) : JoinResult()
    }

    private val statuses = ConcurrentHashMap<String, MutableStateFlow<GroupSyncStatus>>()

    private val _connectedRelayCount = MutableStateFlow(0)
    val connectedRelayCount: StateFlow<Int> = _connectedRelayCount.asStateFlow()

    private val _lastSyncAtMs = MutableStateFlow(0L)
    val lastSyncAtMs: StateFlow<Long> = _lastSyncAtMs.asStateFlow()

    var onRemoteOpApplied: ((groupId: String, op: GroupOp) -> Unit)? = null

    fun statusForGroup(groupId: String): StateFlow<GroupSyncStatus> =
        statuses.getOrPut(groupId) { MutableStateFlow(GroupSyncStatus.OfflineOnly) }.asStateFlow()

    fun ensureConnected(urls: List<String> = emptyList()) = Unit

    fun disconnectAll() = Unit

    /** Creates a local profile/code so local groups keep working; never registers online. */
    fun enableLiveSync(
        groupId: String,
        name: String,
        emoji: String,
        type: String,
        currency: String,
        oldRecordsPolicy: String? = null,
    ): GroupSyncProfile {
        val existing = LocalSyncStore.profile(groupId)
        val identity = LocalSyncStore.identity()
        val code = existing?.inviteCode?.takeIf { it.length >= 6 } ?: NostrCrypto.generateInviteCode()
        val profile = (existing ?: GroupSyncProfile(groupId = groupId)).copy(
            syncMode = GroupSyncMode.LOCAL.key,
            inviteCode = code,
            adminPubKeyHex = existing?.adminPubKeyHex ?: identity.pubKeyHex,
            oldRecordsPolicy = oldRecordsPolicy ?: existing?.oldRecordsPolicy ?: "all",
        )
        LocalSyncStore.upsertProfile(profile)
        statusForGroup(groupId).let { (it as? MutableStateFlow)?.value = GroupSyncStatus.OfflineOnly }
        return profile
    }

    fun syncGroupPolicy(groupId: String, name: String, emoji: String, type: String, currency: String) = Unit

    fun resetInviteCode(groupId: String, name: String, emoji: String, type: String, currency: String): GroupSyncProfile? {
        val current = LocalSyncStore.profile(groupId) ?: return null
        val updated = current.copy(
            inviteCode = NostrCrypto.generateInviteCode(),
            inviteCreatedAtMs = System.currentTimeMillis(),
        )
        LocalSyncStore.upsertProfile(updated)
        return updated
    }

    fun publishOp(op: GroupOp, forceSend: Boolean = false) = Unit

    fun queueAndMaybePublish(groupId: String, opType: GroupOpType, payloadJson: String) = Unit

    fun setAutoSync(groupId: String, enabled: Boolean) {
        val profile = LocalSyncStore.profile(groupId) ?: return
        LocalSyncStore.upsertProfile(profile.copy(autoSync = enabled))
    }

    fun flushOutbox() = Unit

    fun subscribeGroup(profile: GroupSyncProfile) = Unit

    fun syncAllLiveGroups() = Unit

    suspend fun syncAllLiveGroupsSuspend() = Unit

    suspend fun deleteCloudCopy(groupId: String): Result<Unit> = Result.success(Unit)

    fun canRotateGroupKey(groupId: String): Boolean = false

    suspend fun rotateGroupKey(groupId: String, removedMemberId: String? = null): Result<GroupSyncProfile> =
        Result.failure(IllegalStateException("Online group sync is not available in EZfinance Open."))

    fun joinFromLinkPayload(
        payload: NostrCrypto.InviteLinkPayload,
        sourceServerUrl: String? = null,
    ): JoinResult = JoinResult.Failed("Online group sync is not available in EZfinance Open.")

    suspend fun joinByInviteCode(rawCode: String, serverUrlOverride: String? = null): JoinResult =
        JoinResult.Failed("Online group sync is not available in EZfinance Open.")

    fun buildShareLink(groupId: String, name: String, emoji: String, type: String): String? = null

    fun buildCompactQrLink(groupId: String): String? = null
}

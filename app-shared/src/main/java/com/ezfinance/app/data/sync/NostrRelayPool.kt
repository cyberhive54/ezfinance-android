package com.ezfinance.app.data.sync

import com.ezfinance.app.platform.PlatformRuntime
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
    private val offlineLastSync = MutableStateFlow(0L)
    private val offlineSummary = MutableStateFlow(OnlineSyncSummary())
    private val online get() = PlatformRuntime.backendOrNull()?.onlineGroups

    val lastSyncAtMs: StateFlow<Long>
        get() = online?.lastSyncAtMs ?: offlineLastSync.asStateFlow()

    val syncSummary: StateFlow<OnlineSyncSummary>
        get() = online?.syncSummary ?: offlineSummary.asStateFlow()

    var onRemoteOpApplied: ((groupId: String, op: GroupOp) -> Unit)?
        get() = online?.onRemoteOpApplied
        set(value) { online?.onRemoteOpApplied = value }

    fun statusForGroup(groupId: String): StateFlow<GroupSyncStatus> =
        online?.statusForGroup(groupId)
            ?: statuses.getOrPut(groupId) { MutableStateFlow(GroupSyncStatus.OfflineOnly) }.asStateFlow()

    /**
     * Upgrade/create an online group backed by **Cloudflare Workers + D1**.
     * Saves the encrypted profile immediately, then registers on the Worker in the background
     * to mint the unique 8-character invite code and flush any queued ops.
     */
    fun ensureConnected(urls: List<String> = emptyList()) {
        online?.ensureConnected(urls)
    }

    fun disconnectAll() {
        online?.disconnectAll()
    }

    /** Creates a local profile/code so local groups keep working; paid backend registers live groups. */
    fun enableLiveSync(
        groupId: String,
        name: String,
        emoji: String,
        type: String,
        currency: String,
        oldRecordsPolicy: String? = null,
    ): GroupSyncProfile {
        online?.let { return it.enableLiveSync(groupId, name, emoji, type, currency, oldRecordsPolicy) }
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

    fun syncGroupPolicy(groupId: String, name: String, emoji: String, type: String, currency: String) {
        online?.syncGroupPolicy(groupId, name, emoji, type, currency)
    }

    fun resetInviteCode(groupId: String, name: String, emoji: String, type: String, currency: String): GroupSyncProfile? {
        online?.let { return it.resetInviteCode(groupId, name, emoji, type, currency) }
        val current = LocalSyncStore.profile(groupId) ?: return null
        val updated = current.copy(
            inviteCode = NostrCrypto.generateInviteCode(),
            inviteCreatedAtMs = System.currentTimeMillis(),
        )
        LocalSyncStore.upsertProfile(updated)
        return updated
    }

    fun publishOp(op: GroupOp, forceSend: Boolean = false) {
        online?.publishOp(op, forceSend)
    }

    fun queueAndMaybePublish(groupId: String, opType: GroupOpType, payloadJson: String) {
        online?.queueAndMaybePublish(groupId, opType, payloadJson)
    }

    fun flushOutbox() {
        online?.flushOutbox()
    }

    fun subscribeGroup(profile: GroupSyncProfile) {
        online?.subscribeGroup(profile)
    }

    fun syncAllLiveGroups() {
        online?.syncAllLiveGroups()
    }

    suspend fun syncAllLiveGroupsSuspend() {
        online?.syncAllLiveGroupsSuspend()
    }

    suspend fun deleteCloudCopy(groupId: String): Result<Unit> =
        online?.deleteCloudCopy(groupId) ?: Result.success(Unit)

    fun canRotateGroupKey(groupId: String): Boolean =
        online?.canRotateGroupKey(groupId) ?: false

    suspend fun rotateGroupKey(groupId: String, removedMemberId: String? = null): Result<GroupSyncProfile> =
        online?.rotateGroupKey(groupId, removedMemberId)
            ?: Result.failure(IllegalStateException("Online group sync is not available in EZfinance Open."))

    fun joinFromLinkPayload(
        payload: NostrCrypto.InviteLinkPayload,
        sourceServerUrl: String? = null,
    ): JoinResult = online?.joinFromLinkPayload(payload, sourceServerUrl)
        ?: JoinResult.Failed("Online group sync is not available in EZfinance Open.")

    suspend fun joinByInviteCode(rawCode: String, serverUrlOverride: String? = null): JoinResult =
        online?.joinByInviteCode(rawCode, serverUrlOverride)
            ?: JoinResult.Failed("Online group sync is not available in EZfinance Open.")

    fun buildShareLink(groupId: String, name: String, emoji: String, type: String): String? =
        online?.buildShareLink(groupId, name, emoji, type)

    fun buildCompactQrLink(groupId: String): String? =
        online?.buildCompactQrLink(groupId)
}

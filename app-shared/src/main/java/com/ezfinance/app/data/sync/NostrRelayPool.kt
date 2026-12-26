package com.ezfinance.app.data.sync

import com.ezfinance.app.platform.PlatformRuntime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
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

    const val KIND_APP_DATA = 30078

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

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val statuses = ConcurrentHashMap<String, MutableStateFlow<GroupSyncStatus>>()
    private val offlineConnected = MutableStateFlow(0)
    private val offlineLastSync = MutableStateFlow(0L)
    private val online get() = PlatformRuntime.backendOrNull()?.onlineGroups

    val connectedRelayCount: StateFlow<Int>
        get() = online?.connectedRelayCount ?: offlineConnected.asStateFlow()

    val lastSyncAtMs: StateFlow<Long>
        get() = online?.lastSyncAtMs ?: offlineLastSync.asStateFlow()

    var onRemoteOpApplied: ((groupId: String, op: GroupOp) -> Unit)?
        get() = online?.onRemoteOpApplied
        set(value) { online?.onRemoteOpApplied = value }

    fun statusForGroup(groupId: String): StateFlow<GroupSyncStatus> =
        online?.statusForGroup(groupId)
            ?: statuses.getOrPut(groupId) { MutableStateFlow(GroupSyncStatus.OfflineOnly) }.asStateFlow()

    fun sealOpToEvent(profile: GroupSyncProfile, op: GroupOp): NostrCrypto.NostrEvent {
        val keyBytes = NostrCrypto.hexToBytes(profile.groupSecretHex)
        val innerJson = json.encodeToString(op)
        val sealedContent = NostrCrypto.seal(keyBytes, innerJson)
        val ephemeral = NostrCrypto.generateKeyPair()
        val tags = listOf(
            listOf("d", op.opId),
            listOf("t", profile.channelTag),
        )
        return NostrCrypto.signEvent(
            kind = KIND_APP_DATA,
            tags = tags,
            content = sealedContent,
            secretHex = ephemeral.secretHex,
        )
    }

    /** Opens a sealed event envelope and enforces strict member/claim signature verification. */
    fun openEventToOp(profile: GroupSyncProfile, event: NostrCrypto.NostrEvent): GroupOp? = runCatching {
        val keyBytes = NostrCrypto.hexToBytes(profile.groupSecretHex)
        val innerJson = NostrCrypto.open(keyBytes, event.content)
        val op = json.decodeFromString<GroupOp>(innerJson)
        if (op.groupId != profile.groupId) return null
        val allowed = profile.approvedMemberPubKeys.takeIf { it.isNotEmpty() }?.map { it.lowercase() }?.toSet()
        val isClaimOp = op.opType == GroupOpType.CLAIM_MEMBER.key
        if (isClaimOp) {
            if (!isAuthorizedClaimOp(profile, op)) return null
            val authorLc = op.authorPubKey.lowercase()
            if (allowed != null && authorLc !in allowed) {
                val updated = profile.copy(approvedMemberPubKeys = (profile.approvedMemberPubKeys + authorLc).distinct())
                LocalSyncStore.upsertProfile(updated)
            }
        } else {
            if (!GroupOpLogEngine.verifyOpSignature(op, allowed)) return null
        }
        op
    }.getOrNull()

    private fun isAuthorizedClaimOp(profile: GroupSyncProfile, op: GroupOp): Boolean {
        if (!GroupOpLogEngine.verifyOpSignature(op, null)) return false
        val admin = profile.adminPubKeyHex?.takeIf { it.isNotBlank() }
        if (admin != null && op.authorPubKey.equals(admin, ignoreCase = true)) return true
        if (profile.approvedMemberPubKeys.any { it.equals(op.authorPubKey, ignoreCase = true) }) return true
        val dto = runCatching {
            json.decodeFromString<RemoteGroupSyncApplier.RemoteMemberDto>(op.payloadJson)
        }.getOrNull() ?: return false
        val proof = dto.claimToken?.takeIf { it.isNotBlank() } ?: return false
        val expectedMac = LocalSyncStore.syncedInvitationMac(profile.groupId, dto.memberId) ?: return false
        val computedMac = runCatching {
            NostrCrypto.claimTokenMac(profile.groupSecretHex, dto.memberId, proof)
        }.getOrNull() ?: return false
        return NostrCrypto.constantTimeEquals(computedMac, expectedMac)
    }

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

    fun setAutoSync(groupId: String, enabled: Boolean) {
        online?.let { it.setAutoSync(groupId, enabled); return }
        val profile = LocalSyncStore.profile(groupId) ?: return
        LocalSyncStore.upsertProfile(profile.copy(autoSync = enabled))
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

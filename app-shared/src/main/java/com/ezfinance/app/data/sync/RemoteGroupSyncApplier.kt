package com.ezfinance.app.data.sync

import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SharedCommentRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.repository.RepoCache
import com.ezfinance.app.domain.CurrencySpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Replays verified incoming [GroupOp] entries into EZfinance's local SQLite mirror:
 * - Strictly serialized **per-group FIFO** replay ordered by `(hlcWallMs, hlcCounter, opId)`.
 * - Persisted `appliedOpIds` + per-entity HLC LWW guard so restored dual-device identities sync
 *   cleanly without stale echoes overwriting newer local edits.
 * - Early-void tombstones so `VOID_EXPENSE` arriving before `ADD_EXPENSE` is never dropped.
 * - Group deletion tombstones preventing later remote ops from resurrecting deleted groups.
 * - Backfills null `adminPubKeyHex` strictly from `CREATE_GROUP` author.
 */
object RemoteGroupSyncApplier {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val groupApplyMutexes = ConcurrentHashMap<String, Mutex>()

    private fun mutexFor(groupId: String): Mutex = groupApplyMutexes.getOrPut(groupId) { Mutex() }

    @Serializable
    data class RemoteShareDto(
        val memberId: String,
        val userId: String? = null,
        val displayName: String = "Member",
        val shareMinor: Long = 0L,
        val paidMinor: Long = 0L,
    )

    @Serializable
    data class RemoteExpenseDto(
        val expenseId: String,
        val title: String,
        val amountMinor: Long = 0L,
        val amount: Double = 0.0,
        val currency: String = "INR",
        val date: String = "",
        val splitRule: String = "equal",
        val notes: String? = null,
        val categoryId: String? = null,
        val primaryPayerKey: String = "",
        val shares: List<RemoteShareDto> = emptyList(),
    )

    @Serializable
    data class RemoteSettlementDto(
        val settlementId: String,
        val fromUserId: String = "",
        val toUserId: String = "",
        val fromMemberId: String? = null,
        val toMemberId: String? = null,
        val fromName: String = "Member",
        val toName: String = "Member",
        val amountMinor: Long = 0L,
        val amount: Double = 0.0,
        val currency: String = "INR",
        val method: String = "other",
        val date: String = "",
        val notes: String? = null,
    )

    @Serializable
    data class RemoteGroupMetaDto(
        val groupId: String,
        val name: String,
        val currency: String = "INR",
        val icon: String? = null,
        val color: String? = null,
        val simplifyDebts: Boolean = true,
        val archived: Boolean = false,
        val deleted: Boolean = false,
        val inviteCode: String? = null,
    )

    @Serializable
    data class RemoteMemberDto(
        val memberId: String,
        val userId: String? = null,
        val displayName: String,
        val status: String = "active",
        val role: String = "member",
        /** Optional raw 128-bit claim token carried only when claiming a placeholder slot. */
        val claimToken: String? = null,
    )

    @Serializable
    data class RemoteInviteCreatedDto(
        val memberId: String,
        val tokenMac: String,
        val expiresAt: String,
    )

    @Serializable
    data class RemoteVoidDto(
        val expenseId: String? = null,
        val settlementId: String? = null,
        val voided: Boolean = true,
    )

    @Serializable
    data class RemoteCommentDto(
        val commentId: String,
        val entityId: String,
        val body: String,
        val authorName: String = "Member",
        val kind: String = "comment",
    )

    data class UpdateEntityMeta(
        val entityId: String? = null,
        val expenseId: String? = null,
    )

    /** Extract the canonical activity entity ID matching what [applyOp] writes to group_activity. */
    fun extractUpdateMeta(op: GroupOp): UpdateEntityMeta {
        return when (GroupOpType.fromKey(op.opType)) {
            GroupOpType.ADD_EXPENSE,
            GroupOpType.EDIT_EXPENSE -> {
                val dto = runCatching { json.decodeFromString<RemoteExpenseDto>(op.payloadJson) }.getOrNull()
                val eid = dto?.expenseId?.takeIf(String::isNotBlank)
                UpdateEntityMeta(entityId = eid, expenseId = eid)
            }
            GroupOpType.VOID_EXPENSE -> {
                val dto = runCatching { json.decodeFromString<RemoteVoidDto>(op.payloadJson) }.getOrNull()
                val expId = dto?.expenseId?.takeIf(String::isNotBlank)
                val setId = dto?.settlementId?.takeIf(String::isNotBlank)
                UpdateEntityMeta(entityId = expId ?: setId, expenseId = expId)
            }
            GroupOpType.ADD_SETTLEMENT -> {
                val dto = runCatching { json.decodeFromString<RemoteSettlementDto>(op.payloadJson) }.getOrNull()
                UpdateEntityMeta(entityId = dto?.settlementId?.takeIf(String::isNotBlank))
            }
            GroupOpType.ADD_MEMBER,
            GroupOpType.CLAIM_MEMBER -> {
                val dto = runCatching { json.decodeFromString<RemoteMemberDto>(op.payloadJson) }.getOrNull()
                UpdateEntityMeta(entityId = dto?.memberId?.takeIf(String::isNotBlank))
            }
            GroupOpType.CREATE_GROUP,
            GroupOpType.GROUP_META -> {
                val dto = runCatching { json.decodeFromString<RemoteGroupMetaDto>(op.payloadJson) }.getOrNull()
                val gid = dto?.groupId?.takeIf(String::isNotBlank) ?: op.groupId.takeIf(String::isNotBlank)
                UpdateEntityMeta(entityId = gid)
            }
            GroupOpType.ADD_COMMENT -> {
                val dto = runCatching { json.decodeFromString<RemoteCommentDto>(op.payloadJson) }.getOrNull()
                UpdateEntityMeta(entityId = dto?.entityId?.takeIf(String::isNotBlank))
            }
            else -> UpdateEntityMeta()
        }
    }

    /** Connect incoming remote ops from [NostrRelayPool] to serialized per-group FIFO replay. */
    fun install() {
        NostrRelayPool.onRemoteOpApplied = { groupId, op ->
            scope.launch {
                runCatching { applyOp(groupId, op) }
            }
        }
    }

    /** Ensure a joined group exists locally immediately (refuses to resurrect deleted groups). */
    suspend fun ensureLocalGroupForJoin(
        profile: GroupSyncProfile,
        name: String,
        emoji: String = "🍕",
        currency: String = "INR",
        description: String? = null,
    ) {
        if (!OfflineRuntime.isInitialized) return
        if (LocalSyncStore.isGroupDeleted(profile.groupId)) return
        val engine = OfflineRuntime.engine
        val userId = OfflineRuntime.activeUserId()
        val now = Instant.now().toString()
        val existing = engine.listGroups(userId).firstOrNull { it.id == profile.groupId }
        if (existing?.deletedAt != null) {
            LocalSyncStore.markGroupDeleted(profile.groupId)
            return
        }
        if (existing == null) {
            val row = GroupRow(
                id = profile.groupId,
                name = name.ifBlank { "Shared Group" },
                userId = userId,
                description = description?.takeIf { it.isNotBlank() },
                defaultCurrency = currency.trim().uppercase().ifBlank { "INR" },
                inviteCode = profile.inviteCode.ifBlank { null },
                memberUserIds = listOf(userId),
                archived = false,
                icon = emoji.ifBlank { "🍕" },
                simplifyDebts = true,
                updatedAt = now,
            )
            val myMember = GroupMemberRow(
                id = UUID.randomUUID().toString(),
                groupId = profile.groupId,
                userId = userId,
                displayName = LocalSyncStore.identity().displayName.ifBlank { "You" },
                status = "active",
                role = "member",
                updatedAt = now,
            )
            engine.upsertGroup(row, myMember)
            engine.insertGroupActivity(userId, profile.groupId, "group_joined", "Joined ${row.name}", "group", profile.groupId)
            RepoCache.invalidateAll()
            OfflineRuntime.refreshStatsAsync()
        }
    }

    /** Replay a batch of ops strictly ordered by `(hlcWallMs, hlcCounter, opId)` under the group's FIFO mutex. */
    suspend fun applyOpsBatch(groupId: String, ops: List<GroupOp>) {
        if (ops.isEmpty()) return
        val ordered = GroupOpLogEngine.mergeOps(emptyList(), ops).filter { it.groupId == groupId }
        mutexFor(groupId).withLock {
            var changed = false
            for (op in ordered) {
                if (applyOpLocked(groupId, op, invalidateCache = false)) changed = true
            }
            if (changed) {
                RepoCache.invalidateAll()
                OfflineRuntime.refreshStatsAsync()
            }
        }
    }

    suspend fun applyOp(groupId: String, op: GroupOp) {
        mutexFor(groupId).withLock {
            applyOpLocked(groupId, op, invalidateCache = true)
        }
    }

    private suspend fun applyOpLocked(
        groupId: String,
        op: GroupOp,
        invalidateCache: Boolean,
    ): Boolean {
        if (!OfflineRuntime.isInitialized) return false
        // Skip ops already applied on this device (allows restored dual-device identities to sync!).
        if (LocalSyncStore.isOpApplied(groupId, op.opId)) return false
        val clock = HlcClock(op.hlcWallMs, op.hlcCounter, op.opId)
        val kind = GroupOpType.fromKey(op.opType) ?: return false

        // Always allow tombstoning a deleted group; reject non-meta ops on deleted groups.
        if (LocalSyncStore.isGroupDeleted(groupId) && kind != GroupOpType.GROUP_META && kind != GroupOpType.CREATE_GROUP) {
            LocalSyncStore.markOpApplied(groupId, op.opId)
            return false
        }

        val engine = OfflineRuntime.engine
        val localUserId = OfflineRuntime.activeUserId()
        val now = Instant.now().toString()
        var mutated = false

        when (kind) {
            GroupOpType.CREATE_GROUP,
            GroupOpType.GROUP_META -> {
                val meta = runCatching { json.decodeFromString<RemoteGroupMetaDto>(op.payloadJson) }.getOrNull() ?: return false
                // Backfill null adminPubKeyHex strictly from CREATE_GROUP author.
                if (kind == GroupOpType.CREATE_GROUP) {
                    val prof = LocalSyncStore.profile(groupId)
                    if (prof != null && prof.adminPubKeyHex.isNullOrBlank() && op.authorPubKey.length == 64) {
                        LocalSyncStore.upsertProfile(prof.copy(adminPubKeyHex = op.authorPubKey.lowercase()))
                    }
                }
                if (!LocalSyncStore.shouldApplyEntity(groupId, "meta:$groupId", clock)) {
                    LocalSyncStore.markOpApplied(groupId, op.opId)
                    return false
                }
                val existing = engine.listGroups(localUserId).firstOrNull { it.id == groupId }
                if (meta.deleted) {
                    LocalSyncStore.markGroupDeleted(groupId)
                    if (existing != null && existing.deletedAt == null) {
                        engine.upsertGroup(existing.copy(deletedAt = now, updatedAt = now), null)
                        mutated = true
                    }
                } else if (!LocalSyncStore.isGroupDeleted(groupId)) {
                    val row = GroupRow(
                        id = groupId,
                        name = meta.name.ifBlank { existing?.name ?: "Shared Group" },
                        userId = existing?.userId ?: localUserId,
                        description = existing?.description,
                        defaultCurrency = meta.currency.trim().uppercase().ifBlank { existing?.defaultCurrency ?: "INR" },
                        inviteCode = meta.inviteCode ?: existing?.inviteCode,
                        memberUserIds = existing?.memberUserIds ?: listOf(localUserId),
                        archived = meta.archived,
                        icon = meta.icon ?: existing?.icon,
                        color = meta.color ?: existing?.color,
                        simplifyDebts = meta.simplifyDebts,
                        updatedAt = now,
                    )
                    engine.upsertGroup(row, null)
                    mutated = true
                }
                LocalSyncStore.recordEntityHlc(groupId, "meta:$groupId", clock)
            }

            GroupOpType.INVITE_CREATED -> {
                val dto = runCatching { json.decodeFromString<RemoteInviteCreatedDto>(op.payloadJson) }.getOrNull() ?: return false
                if (dto.memberId.isNotBlank() && dto.tokenMac.length >= 32) {
                    LocalSyncStore.recordSyncedInvitationMac(groupId, dto.memberId, dto.tokenMac)
                    mutated = true
                }
            }

            GroupOpType.ADD_MEMBER,
            GroupOpType.CLAIM_MEMBER -> {
                val dto = runCatching { json.decodeFromString<RemoteMemberDto>(op.payloadJson) }.getOrNull() ?: return false
                val entityKey = "member:${dto.memberId}"
                if (!LocalSyncStore.shouldApplyEntity(groupId, entityKey, clock)) {
                    LocalSyncStore.markOpApplied(groupId, op.opId)
                    return false
                }
                engine.upsertGroupMember(
                    GroupMemberRow(
                        id = dto.memberId,
                        groupId = groupId,
                        userId = dto.userId,
                        displayName = dto.displayName.ifBlank { "Member" },
                        status = dto.status.ifBlank { "active" },
                        role = dto.role.ifBlank { "member" },
                        updatedAt = now,
                    ),
                )
                LocalSyncStore.recordEntityHlc(groupId, entityKey, clock)
                mutated = true
            }

            GroupOpType.ADD_EXPENSE,
            GroupOpType.EDIT_EXPENSE -> {
                val dto = runCatching { json.decodeFromString<RemoteExpenseDto>(op.payloadJson) }.getOrNull() ?: return false
                // Never recreate an expense that already received an earlier VOID_EXPENSE tombstone.
                if (LocalSyncStore.isExpenseTombstoned(groupId, dto.expenseId)) {
                    LocalSyncStore.markOpApplied(groupId, op.opId)
                    return false
                }
                val entityKey = "expense:${dto.expenseId}"
                if (!LocalSyncStore.shouldApplyEntity(groupId, entityKey, clock)) {
                    LocalSyncStore.markOpApplied(groupId, op.opId)
                    return false
                }
                val cleanCur = dto.currency.trim().uppercase().ifBlank { "INR" }
                val totalMinor = if (dto.amountMinor > 0L) dto.amountMinor else CurrencySpec.toMinorUnits(dto.amount, cleanCur)
                val cleanAmount = CurrencySpec.fromMinorUnitsDouble(totalMinor, cleanCur)
                val dateStr = dto.date.ifBlank { LocalDate.now().toString() }

                if (engine.listGroups(localUserId).none { it.id == groupId }) {
                    ensureLocalGroupForJoin(
                        LocalSyncStore.profile(groupId) ?: GroupSyncProfile(groupId = groupId),
                        "Shared Group",
                        "🍕",
                        cleanCur,
                    )
                }

                val existingMembers = engine.listGroupMembers(listOf(groupId)).associateBy { it.id }.toMutableMap()
                dto.shares.forEach { s ->
                    if (!existingMembers.containsKey(s.memberId)) {
                        val m = GroupMemberRow(
                            id = s.memberId,
                            groupId = groupId,
                            userId = s.userId,
                            displayName = s.displayName.ifBlank { "Member" },
                            status = if (!s.userId.isNullOrBlank()) "active" else "placeholder",
                            role = "member",
                            updatedAt = now,
                        )
                        engine.upsertGroupMember(m)
                        existingMembers[s.memberId] = m
                    }
                }

                val expenseRow = SplitExpenseRow(
                    id = dto.expenseId,
                    groupId = groupId,
                    payerUserId = dto.primaryPayerKey.ifBlank { dto.shares.maxByOrNull { it.paidMinor }?.let { it.userId ?: it.memberId } ?: op.authorPubKey },
                    title = dto.title.ifBlank { "Expense" },
                    amount = cleanAmount,
                    currency = cleanCur,
                    date = dateStr,
                    splitRule = dto.splitRule.ifBlank { "equal" },
                    notes = dto.notes?.takeIf { it.isNotBlank() },
                    categoryId = dto.categoryId?.takeIf { it.isNotBlank() },
                    amountMinor = totalMinor,
                    updatedAt = now,
                )
                val shareRows = dto.shares.map { s ->
                    SplitShareRow(
                        id = "${dto.expenseId}:${s.memberId}",
                        splitExpenseId = dto.expenseId,
                        groupId = groupId,
                        userId = s.userId,
                        contactId = null,
                        shareAmount = CurrencySpec.fromMinorUnitsDouble(s.shareMinor, cleanCur),
                        paidAmount = CurrencySpec.fromMinorUnitsDouble(s.paidMinor, cleanCur),
                        currency = cleanCur,
                        groupMemberId = s.memberId,
                        shareAmountMinor = s.shareMinor,
                        paidAmountMinor = s.paidMinor,
                    )
                }
                engine.saveSplitExpenseWithShares(
                    expenseRow,
                    shareRows,
                    isUpdate = kind == GroupOpType.EDIT_EXPENSE,
                )
                LocalSyncStore.recordEntityHlc(groupId, entityKey, clock)
                engine.insertGroupActivity(
                    userId = localUserId,
                    groupId = groupId,
                    kind = if (kind == GroupOpType.ADD_EXPENSE) "split_expense_created" else "split_expense_updated",
                    summary = "${op.authorName.ifBlank { "Someone" }} ${if (kind == GroupOpType.ADD_EXPENSE) "added" else "updated"} ${expenseRow.title}",
                    entityType = "split_expense",
                    entityId = dto.expenseId,
                )
                mutated = true
            }

            GroupOpType.VOID_EXPENSE -> {
                val dto = runCatching { json.decodeFromString<RemoteVoidDto>(op.payloadJson) }.getOrNull() ?: return false
                if (!dto.expenseId.isNullOrBlank()) {
                    val entityKey = "expense:${dto.expenseId}"
                    if (dto.voided) {
                        LocalSyncStore.addPendingVoidExpense(groupId, dto.expenseId)
                        engine.softDeleteSplitExpense(localUserId, dto.expenseId, now)
                        LocalSyncStore.recordEntityHlc(groupId, entityKey, clock)
                    } else if (LocalSyncStore.shouldApplyEntity(groupId, entityKey, clock)) {
                        engine.restoreSplitExpense(localUserId, dto.expenseId)
                        LocalSyncStore.recordEntityHlc(groupId, entityKey, clock)
                    }
                    mutated = true
                }
                if (!dto.settlementId.isNullOrBlank()) {
                    val entityKey = "settlement:${dto.settlementId}"
                    if (dto.voided) {
                        LocalSyncStore.addPendingVoidSettlement(groupId, dto.settlementId)
                        engine.softDeleteSettlement(dto.settlementId, now)
                        LocalSyncStore.recordEntityHlc(groupId, entityKey, clock)
                    } else if (LocalSyncStore.shouldApplyEntity(groupId, entityKey, clock)) {
                        engine.restoreSettlement(localUserId, dto.settlementId)
                        LocalSyncStore.recordEntityHlc(groupId, entityKey, clock)
                    }
                    mutated = true
                }
            }

            GroupOpType.ADD_SETTLEMENT -> {
                val dto = runCatching { json.decodeFromString<RemoteSettlementDto>(op.payloadJson) }.getOrNull() ?: return false
                if (LocalSyncStore.isSettlementTombstoned(groupId, dto.settlementId)) {
                    LocalSyncStore.markOpApplied(groupId, op.opId)
                    return false
                }
                val entityKey = "settlement:${dto.settlementId}"
                if (!LocalSyncStore.shouldApplyEntity(groupId, entityKey, clock)) {
                    LocalSyncStore.markOpApplied(groupId, op.opId)
                    return false
                }
                val cleanCur = dto.currency.trim().uppercase().ifBlank { "INR" }
                val minor = if (dto.amountMinor > 0L) dto.amountMinor else CurrencySpec.toMinorUnits(dto.amount, cleanCur)
                val cleanAmt = CurrencySpec.fromMinorUnitsDouble(minor, cleanCur)
                val row = SettlementRow(
                    id = dto.settlementId,
                    groupId = groupId,
                    fromUserId = dto.fromUserId,
                    toUserId = dto.toUserId,
                    amount = cleanAmt,
                    currency = cleanCur,
                    date = dto.date.ifBlank { LocalDate.now().toString() },
                    fromMemberId = dto.fromMemberId,
                    toMemberId = dto.toMemberId,
                    amountMinor = minor,
                    method = dto.method.ifBlank { "other" },
                    notes = dto.notes?.takeIf { it.isNotBlank() },
                    userId = localUserId,
                )
                engine.insertSettlement(row)
                LocalSyncStore.recordEntityHlc(groupId, entityKey, clock)
                engine.insertGroupActivity(
                    userId = localUserId,
                    groupId = groupId,
                    kind = "settlement_recorded",
                    summary = "${dto.fromName} paid ${dto.toName}",
                    entityType = "settlement",
                    entityId = dto.settlementId,
                )
                mutated = true
            }

            GroupOpType.ADD_COMMENT -> {
                val dto = runCatching { json.decodeFromString<RemoteCommentDto>(op.payloadJson) }.getOrNull() ?: return false
                engine.insertSharedComment(
                    SharedCommentRow(
                        id = dto.commentId,
                        entityType = "split_expense",
                        entityId = dto.entityId,
                        groupId = groupId,
                        authorUserId = op.authorPubKey,
                        authorName = dto.authorName.ifBlank { op.authorName.ifBlank { "Member" } },
                        kind = dto.kind,
                        body = dto.body,
                        createdAt = now,
                    ),
                )
                mutated = true
            }

            else -> Unit
        }

        LocalSyncStore.markOpApplied(groupId, op.opId)
        if (mutated && invalidateCache) {
            RepoCache.invalidateAll()
            OfflineRuntime.refreshStatsAsync()
        }
        return mutated
    }

    fun encode(dto: RemoteGroupMetaDto): String = json.encodeToString(dto)
    fun encode(dto: RemoteMemberDto): String = json.encodeToString(dto)
    fun encode(dto: RemoteInviteCreatedDto): String = json.encodeToString(dto)
    fun encode(dto: RemoteExpenseDto): String = json.encodeToString(dto)
    fun encode(dto: RemoteSettlementDto): String = json.encodeToString(dto)
    fun encode(dto: RemoteVoidDto): String = json.encodeToString(dto)
    fun encode(dto: RemoteCommentDto): String = json.encodeToString(dto)
}

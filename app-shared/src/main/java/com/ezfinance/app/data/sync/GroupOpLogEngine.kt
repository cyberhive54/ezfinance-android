package com.ezfinance.app.data.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.min

/**
 * Pure Kotlin deterministic CRDT / Hybrid Logical Clock (HLC) operation-log engine.
 *
 * Replays immutable [GroupOp] events sorted by `(hlcWallMs, hlcCounter, opId)` so any two
 * phones receiving the same operations in ANY order calculate identical members, expenses,
 * settlements, pairwise debts, and simplified payment plans.
 */
object GroupOpLogEngine {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // ---- Typed operation payloads ----
    @Serializable
    data class GroupMetaPayload(
        val name: String,
        val emoji: String = "🍕",
        val type: String = "Trip",
        val currency: String = "INR",
        val startDate: String? = null,
        val endDate: String? = null,
        val enabledChips: List<String> = emptyList(),
        val settleSchedule: String? = null,
        val autoArchiveAtEnd: Boolean? = null,
    )

    @Serializable
    data class MemberPayload(
        val memberId: String,
        val displayName: String,
        val pubKeyHex: String? = null,
        val isPlaceholder: Boolean = true,
    )

    @Serializable
    data class ClaimMemberPayload(
        val memberId: String,
        val claimantPubKeyHex: String,
        val displayName: String,
    )

    @Serializable
    data class RemoveMemberPayload(
        val memberId: String,
        val pubKeyHex: String? = null,
    )

    @Serializable
    data class PayerContributionPayload(
        val memberId: String,
        val amountMinor: Long,
    )

    @Serializable
    data class ExpensePayload(
        val expenseId: String,
        val title: String,
        val amountMinor: Long,
        val currency: String = "INR",
        val category: String = "General",
        val paidBy: List<PayerContributionPayload> = emptyList(),
        val splitWith: List<String> = emptyList(),
        val splitMode: String = "equal", // equal | exact | percent | shares
        val weights: Map<String, Double> = emptyMap(),
        val dateIso: String = "",
        val notes: String = "",
        val receiptPointer: ReceiptPointer? = null,
    )

    @Serializable
    data class VoidExpensePayload(val expenseId: String)

    @Serializable
    data class SettlementPayload(
        val settlementId: String,
        val fromMemberId: String,
        val toMemberId: String,
        val amountMinor: Long,
        val currency: String = "INR",
        val method: String = "CASH",
        val dateIso: String = "",
        val notes: String = "",
    )

    @Serializable
    data class CommentPayload(
        val commentId: String,
        val entityId: String,
        val body: String,
        val kind: String = "comment",
    )

    @Serializable
    data class RotateKeyPayload(
        val newEpoch: Int,
        val removedMemberId: String? = null,
        /** Legacy free-form note kept for backward compatibility. */
        val wrappedKeyNote: String = "",
        /** New epoch credentials wrapped per remaining member pubkey (hex). */
        val wrappedKeys: Map<String, WrappedKeyEnvelope> = emptyMap(),
        /** Invite code minted for the new epoch. */
        val newInviteCode: String? = null,
    )

    @Serializable
    data class SnapshotPayload(
        val meta: GroupMetaPayload,
        val members: List<MemberPayload> = emptyList(),
        val expenses: List<ExpensePayload> = emptyList(),
        val settlements: List<SettlementPayload> = emptyList(),
    )

    // ---- Materialized group state ----
    data class MaterializedMember(
        val id: String,
        val displayName: String,
        val pubKeyHex: String? = null,
        val isPlaceholder: Boolean = true,
        val removed: Boolean = false,
    )

    data class MaterializedExpense(
        val id: String,
        val title: String,
        val amountMinor: Long,
        val currency: String,
        val category: String,
        val paidBy: List<PayerContributionPayload>,
        val splitWith: List<String>,
        val splitMode: String,
        val weights: Map<String, Double>,
        val dateIso: String,
        val notes: String,
        val receiptPointer: ReceiptPointer?,
        val createdByPubKey: String,
        val updatedAtWallMs: Long,
        val deleted: Boolean = false,
    )

    data class MaterializedSettlement(
        val id: String,
        val fromMemberId: String,
        val toMemberId: String,
        val amountMinor: Long,
        val currency: String,
        val method: String,
        val dateIso: String,
        val notes: String,
        val createdAtWallMs: Long,
    )

    data class MaterializedComment(
        val id: String,
        val entityId: String,
        val authorPubKey: String,
        val authorName: String,
        val body: String,
        val kind: String,
        val createdAtWallMs: Long,
    )

    data class DebtTransfer(
        val fromMemberId: String,
        val toMemberId: String,
        val amountMinor: Long,
    )

    data class MaterializedGroupState(
        val groupId: String,
        val name: String = "Shared Group",
        val emoji: String = "🍕",
        val type: String = "Trip",
        val currency: String = "INR",
        val keyEpoch: Int = 1,
        val members: Map<String, MaterializedMember> = emptyMap(),
        val expenses: Map<String, MaterializedExpense> = emptyMap(),
        val settlements: List<MaterializedSettlement> = emptyList(),
        val comments: List<MaterializedComment> = emptyList(),
        val seenOpIds: Set<String> = emptySet(),
    ) {
        val activeMembers: List<MaterializedMember> get() = members.values.filterNot { it.removed }
        val activeExpenses: List<MaterializedExpense> get() = expenses.values.filterNot { it.deleted }.sortedByDescending { it.updatedAtWallMs }
    }

    /** Hybrid Logical Clock tick guaranteeing monotonic causal ordering even with skewed phone clocks. */
    fun nextHlc(existingOps: List<GroupOp>, nowWallMs: Long = System.currentTimeMillis()): Pair<Long, Int> {
        var maxWall = nowWallMs
        var maxCounter = 0
        for (op in existingOps) {
            if (op.hlcWallMs > maxWall) {
                maxWall = op.hlcWallMs
                maxCounter = op.hlcCounter + 1
            } else if (op.hlcWallMs == maxWall && op.hlcCounter >= maxCounter) {
                maxCounter = op.hlcCounter + 1
            }
        }
        return maxWall to maxCounter
    }

    /** Merge two op lists cleanly: deduplicate by `opId` and order deterministically. */
    fun mergeOps(existing: List<GroupOp>, incoming: List<GroupOp>): List<GroupOp> {
        val byId = LinkedHashMap<String, GroupOp>(existing.size + incoming.size)
        existing.forEach { byId[it.opId] = it }
        incoming.forEach { if (!byId.containsKey(it.opId)) byId[it.opId] = it }
        return byId.values.sortedWith(
            compareBy<GroupOp>({ it.hlcWallMs }, { it.hlcCounter }, { it.opId }),
        )
    }

    /** Verify member signature on an operation before applying from an untrusted relay or file. */
    fun verifyOpSignature(op: GroupOp, allowedPubKeys: Set<String>? = null): Boolean {
        if (op.authorPubKey.length != 64 || op.signature.length != 128) return false
        if (!allowedPubKeys.isNullOrEmpty() && op.authorPubKey.lowercase() !in allowedPubKeys.map { it.lowercase() }.toSet()) {
            return false
        }
        return NostrCrypto.verifyPayloadSignature(op.signableContent(), op.authorPubKey, op.signature)
    }

    /** Replay all ops into an identical materialized view on every device. */
    fun materialize(groupId: String, ops: List<GroupOp>): MaterializedGroupState {
        val ordered = mergeOps(emptyList(), ops).filter { it.groupId == groupId }
        var name = "Shared Group"
        var emoji = "🍕"
        var type = "Trip"
        var currency = "INR"
        var keyEpoch = 1
        val members = LinkedHashMap<String, MaterializedMember>()
        val expenses = LinkedHashMap<String, MaterializedExpense>()
        val settlements = LinkedHashMap<String, MaterializedSettlement>()
        val comments = LinkedHashMap<String, MaterializedComment>()
        val seen = LinkedHashSet<String>()

        for (op in ordered) {
            if (!seen.add(op.opId)) continue
            val kind = GroupOpType.fromKey(op.opType) ?: continue
            runCatching {
                when (kind) {
                    GroupOpType.CREATE_GROUP,
                    GroupOpType.GROUP_META -> {
                        val p = json.decodeFromString<GroupMetaPayload>(op.payloadJson)
                        name = p.name.ifBlank { name }
                        emoji = p.emoji.ifBlank { emoji }
                        type = p.type.ifBlank { type }
                        currency = p.currency.ifBlank { currency }
                    }
                    GroupOpType.ADD_MEMBER -> {
                        val p = json.decodeFromString<MemberPayload>(op.payloadJson)
                        members[p.memberId] = MaterializedMember(
                            id = p.memberId,
                            displayName = p.displayName,
                            pubKeyHex = p.pubKeyHex,
                            isPlaceholder = p.isPlaceholder,
                            removed = false,
                        )
                    }
                    GroupOpType.CLAIM_MEMBER -> {
                        val p = json.decodeFromString<ClaimMemberPayload>(op.payloadJson)
                        val prev = members[p.memberId]
                        members[p.memberId] = MaterializedMember(
                            id = p.memberId,
                            displayName = p.displayName.ifBlank { prev?.displayName ?: "Member" },
                            pubKeyHex = p.claimantPubKeyHex,
                            isPlaceholder = false,
                            removed = false,
                        )
                    }
                    GroupOpType.REMOVE_MEMBER -> {
                        val p = json.decodeFromString<RemoveMemberPayload>(op.payloadJson)
                        members[p.memberId]?.let { members[p.memberId] = it.copy(removed = true) }
                    }
                    GroupOpType.ADD_EXPENSE,
                    GroupOpType.EDIT_EXPENSE -> {
                        val p = runCatching { json.decodeFromString<ExpensePayload>(op.payloadJson) }.getOrElse {
                            val remote = json.decodeFromString<RemoteGroupSyncApplier.RemoteExpenseDto>(op.payloadJson)
                            val totalMinor = if (remote.amountMinor > 0L) {
                                remote.amountMinor
                            } else {
                                com.ezfinance.app.domain.CurrencySpec.toMinorUnits(remote.amount, remote.currency)
                            }
                            ExpensePayload(
                                expenseId = remote.expenseId,
                                title = remote.title,
                                amountMinor = totalMinor,
                                currency = remote.currency,
                                category = remote.categoryId ?: "General",
                                paidBy = remote.shares
                                    .filter { it.paidMinor > 0L }
                                    .map { PayerContributionPayload(it.userId ?: it.memberId, it.paidMinor) }
                                    .ifEmpty {
                                        if (remote.primaryPayerKey.isNotBlank()) {
                                            listOf(PayerContributionPayload(remote.primaryPayerKey, totalMinor))
                                        } else {
                                            emptyList()
                                        }
                                    },
                                splitWith = remote.shares.map { it.userId ?: it.memberId },
                                splitMode = remote.splitRule,
                                weights = remote.shares.associate { s ->
                                    val key = s.userId ?: s.memberId
                                    val factor = com.ezfinance.app.domain.CurrencySpec.minorFactor(remote.currency).toDouble()
                                    key to (s.shareMinor.toDouble() / factor)
                                },
                                dateIso = remote.date,
                                notes = remote.notes.orEmpty(),
                            )
                        }
                        val prev = expenses[p.expenseId]
                        if (prev == null || prev.deleted.not()) {
                            expenses[p.expenseId] = MaterializedExpense(
                                id = p.expenseId,
                                title = p.title,
                                amountMinor = p.amountMinor,
                                currency = p.currency,
                                category = p.category,
                                paidBy = p.paidBy,
                                splitWith = p.splitWith,
                                splitMode = p.splitMode,
                                weights = p.weights,
                                dateIso = p.dateIso,
                                notes = p.notes,
                                receiptPointer = p.receiptPointer ?: op.receiptPointer,
                                createdByPubKey = prev?.createdByPubKey ?: op.authorPubKey,
                                updatedAtWallMs = op.hlcWallMs,
                                deleted = false,
                            )
                        }
                    }
                    GroupOpType.VOID_EXPENSE -> {
                        val p = json.decodeFromString<VoidExpensePayload>(op.payloadJson)
                        val existing = expenses[p.expenseId]
                        expenses[p.expenseId] = existing?.copy(deleted = true, updatedAtWallMs = op.hlcWallMs)
                            ?: MaterializedExpense(
                                id = p.expenseId,
                                title = "",
                                amountMinor = 0L,
                                currency = currency,
                                category = "",
                                paidBy = emptyList(),
                                splitWith = emptyList(),
                                splitMode = "equal",
                                weights = emptyMap(),
                                dateIso = "",
                                notes = "",
                                receiptPointer = null,
                                createdByPubKey = op.authorPubKey,
                                updatedAtWallMs = op.hlcWallMs,
                                deleted = true,
                            )
                    }
                    GroupOpType.ADD_SETTLEMENT -> {
                        val p = json.decodeFromString<SettlementPayload>(op.payloadJson)
                        settlements[p.settlementId] = MaterializedSettlement(
                            id = p.settlementId,
                            fromMemberId = p.fromMemberId,
                            toMemberId = p.toMemberId,
                            amountMinor = p.amountMinor,
                            currency = p.currency,
                            method = p.method,
                            dateIso = p.dateIso,
                            notes = p.notes,
                            createdAtWallMs = op.hlcWallMs,
                        )
                    }
                    GroupOpType.ADD_COMMENT -> {
                        val p = json.decodeFromString<CommentPayload>(op.payloadJson)
                        comments[p.commentId] = MaterializedComment(
                            id = p.commentId,
                            entityId = p.entityId,
                            authorPubKey = op.authorPubKey,
                            authorName = op.authorName,
                            body = p.body,
                            kind = p.kind,
                            createdAtWallMs = op.hlcWallMs,
                        )
                    }
                    GroupOpType.ROTATE_KEY -> {
                        val p = json.decodeFromString<RotateKeyPayload>(op.payloadJson)
                        if (p.newEpoch > keyEpoch) keyEpoch = p.newEpoch
                        p.removedMemberId?.let { id ->
                            members[id]?.let { members[id] = it.copy(removed = true) }
                        }
                    }
                    GroupOpType.SNAPSHOT -> {
                        val p = json.decodeFromString<SnapshotPayload>(op.payloadJson)
                        name = p.meta.name.ifBlank { name }
                        emoji = p.meta.emoji.ifBlank { emoji }
                        type = p.meta.type.ifBlank { type }
                        currency = p.meta.currency.ifBlank { currency }
                        p.members.forEach { m ->
                            if (!members.containsKey(m.memberId)) {
                                members[m.memberId] = MaterializedMember(m.memberId, m.displayName, m.pubKeyHex, m.isPlaceholder)
                            }
                        }
                        p.expenses.forEach { e ->
                            if (!expenses.containsKey(e.expenseId)) {
                                expenses[e.expenseId] = MaterializedExpense(
                                    id = e.expenseId,
                                    title = e.title,
                                    amountMinor = e.amountMinor,
                                    currency = e.currency,
                                    category = e.category,
                                    paidBy = e.paidBy,
                                    splitWith = e.splitWith,
                                    splitMode = e.splitMode,
                                    weights = e.weights,
                                    dateIso = e.dateIso,
                                    notes = e.notes,
                                    receiptPointer = e.receiptPointer,
                                    createdByPubKey = op.authorPubKey,
                                    updatedAtWallMs = op.hlcWallMs,
                                )
                            }
                        }
                        p.settlements.forEach { s ->
                            if (!settlements.containsKey(s.settlementId)) {
                                settlements[s.settlementId] = MaterializedSettlement(
                                    id = s.settlementId,
                                    fromMemberId = s.fromMemberId,
                                    toMemberId = s.toMemberId,
                                    amountMinor = s.amountMinor,
                                    currency = s.currency,
                                    method = s.method,
                                    dateIso = s.dateIso,
                                    notes = s.notes,
                                    createdAtWallMs = op.hlcWallMs,
                                )
                            }
                        }
                    }
                    GroupOpType.INVITE_CREATED,
                    GroupOpType.BUDGET_UPDATE,
                    GroupOpType.SETTINGS_UPDATE,
                    GroupOpType.CATEGORY_UPDATE,
                    GroupOpType.RECURRING_UPDATE,
                    GroupOpType.RECURRING_CONFIRM,
                    GroupOpType.NUDGE -> Unit
                }
            }
        }
        return MaterializedGroupState(
            groupId = groupId,
            name = name,
            emoji = emoji,
            type = type,
            currency = currency,
            keyEpoch = keyEpoch,
            members = members,
            expenses = expenses,
            settlements = settlements.values.sortedByDescending { it.createdAtWallMs },
            comments = comments.values.sortedBy { it.createdAtWallMs },
            seenOpIds = seen,
        )
    }

    /**
     * Merge an incoming snapshot JSON object into an existing one while preserving unknown fields
     * from newer app versions (R6 rollout compatibility).
     */
    fun mergeSnapshotJsonPreservingUnknownFields(
        existingJson: String,
        incomingJson: String,
    ): String {
        val baseObj = runCatching {
            json.parseToJsonElement(existingJson) as? kotlinx.serialization.json.JsonObject
        }.getOrNull() ?: return incomingJson
        val nextObj = runCatching {
            json.parseToJsonElement(incomingJson) as? kotlinx.serialization.json.JsonObject
        }.getOrNull() ?: return existingJson
        return mergeJsonObjects(baseObj, nextObj).toString()
    }

    private fun mergeJsonObjects(
        base: kotlinx.serialization.json.JsonObject,
        incoming: kotlinx.serialization.json.JsonObject,
    ): kotlinx.serialization.json.JsonObject {
        val merged = LinkedHashMap<String, kotlinx.serialization.json.JsonElement>(base.size + incoming.size)
        base.forEach { (k, v) -> merged[k] = v }
        incoming.forEach { (k, v) ->
            val prev = merged[k]
            merged[k] = if (prev is kotlinx.serialization.json.JsonObject && v is kotlinx.serialization.json.JsonObject) {
                mergeJsonObjects(prev, v)
            } else {
                v
            }
        }
        return kotlinx.serialization.json.JsonObject(merged)
    }

    /** Compute integer minor-unit shares with largest-remainder distribution (never loses a single paisa/cent). */
    fun computeSharesMinor(expense: MaterializedExpense): Map<String, Long> {
        val list = expense.splitWith
        if (list.isEmpty()) return emptyMap()
        val total = expense.amountMinor
        if (expense.splitMode == "exact") {
            return list.associateWith { id ->
                com.ezfinance.app.domain.CurrencySpec.toMinorUnits(expense.weights[id] ?: 0.0, expense.currency)
            }
        }
        if (expense.splitMode == "equal" || expense.weights.isEmpty()) {
            val base = total / list.size
            val rem = (total - base * list.size).toInt()
            return list.mapIndexed { idx, id -> id to (base + if (idx < rem) 1L else 0L) }.toMap()
        }
        val wSum = list.sumOf { expense.weights[it]?.coerceAtLeast(0.0) ?: 0.0 }
        if (wSum <= 0.0) {
            return computeSharesMinor(expense.copy(splitMode = "equal", weights = emptyMap()))
        }
        data class SharePart(val id: String, val idx: Int, val exact: Double, val floor: Long)
        val parts = list.mapIndexed { idx, id ->
            val v = ((expense.weights[id]?.coerceAtLeast(0.0) ?: 0.0) / wSum) * total
            SharePart(id, idx, v, kotlin.math.floor(v).toLong())
        }
        var rem = (total - parts.sumOf { it.floor }).toInt()
        val out = parts.associate { it.id to it.floor }.toMutableMap()
        val sortedByRemainder = parts.sortedWith(compareByDescending<SharePart> { it.exact - it.floor }.thenBy { it.idx })
        var i = 0
        while (rem > 0 && sortedByRemainder.isNotEmpty()) {
            val target = sortedByRemainder[i % sortedByRemainder.size].id
            out[target] = (out[target] ?: 0L) + 1L
            rem--
            i++
        }
        return out
    }

    /** Positive net => group owes member; negative net => member owes group. */
    fun computeMemberNetsMinor(state: MaterializedGroupState): Map<String, Long> {
        val nets = LinkedHashMap<String, Long>()
        state.members.keys.forEach { nets[it] = 0L }
        for (exp in state.activeExpenses) {
            exp.paidBy.forEach { p -> nets[p.memberId] = (nets[p.memberId] ?: 0L) + p.amountMinor }
            computeSharesMinor(exp).forEach { (id, share) -> nets[id] = (nets[id] ?: 0L) - share }
        }
        for (pay in state.settlements) {
            nets[pay.fromMemberId] = (nets[pay.fromMemberId] ?: 0L) + pay.amountMinor
            nets[pay.toMemberId] = (nets[pay.toMemberId] ?: 0L) - pay.amountMinor
        }
        return nets
    }

    /** Greedy debt simplification matching EZfinance's prototype & BalanceEngine. */
    fun simplifyDebts(state: MaterializedGroupState): List<DebtTransfer> {
        val nets = computeMemberNetsMinor(state)
        val creditors = nets.entries.filter { it.value > 0L }.map { it.key to it.value }.sortedByDescending { it.second }.toMutableList()
        val debtors = nets.entries.filter { it.value < 0L }.map { it.key to -it.value }.sortedByDescending { it.second }.toMutableList()
        val transfers = ArrayList<DebtTransfer>()
        var i = 0
        var j = 0
        while (i < creditors.size && j < debtors.size) {
            val (credId, credAmt) = creditors[i]
            val (debtId, debtAmt) = debtors[j]
            val settle = min(credAmt, debtAmt)
            if (settle > 0L) transfers.add(DebtTransfer(debtId, credId, settle))
            creditors[i] = credId to (credAmt - settle)
            debtors[j] = debtId to (debtAmt - settle)
            if (creditors[i].second == 0L) i++
            if (debtors[j].second == 0L) j++
        }
        return transfers
    }

    fun encodePayload(payload: GroupMetaPayload): String = json.encodeToString(payload)
    fun encodePayload(payload: MemberPayload): String = json.encodeToString(payload)
    fun encodePayload(payload: ClaimMemberPayload): String = json.encodeToString(payload)
    fun encodePayload(payload: RemoveMemberPayload): String = json.encodeToString(payload)
    fun encodePayload(payload: ExpensePayload): String = json.encodeToString(payload)
    fun encodePayload(payload: VoidExpensePayload): String = json.encodeToString(payload)
    fun encodePayload(payload: SettlementPayload): String = json.encodeToString(payload)
    fun encodePayload(payload: CommentPayload): String = json.encodeToString(payload)
    fun encodePayload(payload: RotateKeyPayload): String = json.encodeToString(payload)
    fun encodePayload(payload: SnapshotPayload): String = json.encodeToString(payload)

    /** Create & sign a new local [GroupOp] with monotonic HLC timestamp. */
    fun createSignedOp(
        identity: LocalDeviceIdentity,
        groupId: String,
        keyEpoch: Int,
        opType: GroupOpType,
        payloadJson: String,
        existingOps: List<GroupOp>,
        opId: String = java.util.UUID.randomUUID().toString(),
        receiptPointer: ReceiptPointer? = null,
        syncState: OpSyncState = OpSyncState.LOCAL_ONLY,
    ): GroupOp {
        val (wall, counter) = nextHlc(existingOps)
        val unsigned = GroupOp(
            opId = opId,
            groupId = groupId,
            authorPubKey = identity.pubKeyHex,
            authorName = identity.displayName,
            hlcWallMs = wall,
            hlcCounter = counter,
            keyEpoch = keyEpoch,
            opType = opType.key,
            payloadJson = payloadJson,
            signature = "",
            syncState = syncState.key,
            receiptPointer = receiptPointer,
        )
        val sig = NostrCrypto.signPayload(unsigned.signableContent(), identity.secretHex)
        return unsigned.copy(signature = sig)
    }
}

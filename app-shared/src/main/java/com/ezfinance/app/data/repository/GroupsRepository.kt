package com.ezfinance.app.data.repository

import android.content.Context
import android.net.Uri
import com.ezfinance.app.data.local.AttachmentStorageService
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.AttachmentInsert
import com.ezfinance.app.data.model.GroupMemberInvitationRow
import com.ezfinance.app.data.model.GroupMemberLocalMapRow
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SharedCommentRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.domain.BalanceEngine
import com.ezfinance.app.domain.BalanceInput
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.PayerContribution
import com.ezfinance.app.domain.Settlement
import com.ezfinance.app.domain.SimplifiedDebt
import com.ezfinance.app.domain.SplitCalculationRequest
import com.ezfinance.app.domain.SplitCalculator
import com.ezfinance.app.domain.SplitExpense
import com.ezfinance.app.domain.SplitMode
import com.ezfinance.app.domain.SplitShare
import java.math.BigDecimal
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID

data class MemberNet(val memberId: String, val currency: String, val amount: Double)

data class GroupMemberInput(
    val displayName: String,
    val localContactId: String? = null,
    val userId: String? = null,
    val invitedEmail: String? = null,
)

data class GroupSummary(
    val id: String,
    val name: String,
    val currency: String,
    val myNetByCurrency: Map<String, Double>,
    val memberNets: List<MemberNet>,
    val suggestions: List<SimplifiedDebt>,
    val inviteCode: String?,
    val expenses: List<SplitExpenseRow> = emptyList(),
    val settlements: List<SettlementRow> = emptyList(),
    val shares: List<SplitShareRow> = emptyList(),
    val members: List<GroupMemberRow> = emptyList(),
    val invitations: List<GroupMemberInvitationRow> = emptyList(),
    val icon: String? = null,
    val color: String? = null,
    val simplifyDebts: Boolean = true,
    val archived: Boolean = false,
    val ownerUserId: String = "",
    val description: String? = null,
    val groupType: String = "Others",
    val startDate: String? = null,
    val endDate: String? = null,
    val enabledChips: List<String> = emptyList(),
    val settleSchedule: String = "manual",
    val settleDayOfMonth: Int = 1,
    val settleNextDueDate: String? = null,
    val autoArchiveAtEnd: Boolean = false,
    val walletOutOverrideId: String? = null,
    val walletInOverrideId: String? = null,
    val archivedAt: String? = null,
    val endPromptDismissed: Boolean = false,
)

const val DIRECT_GROUP_MARKER = "__ez_direct_1on1__"
internal const val existingSentinel = "__ez_keep_existing__"

fun GroupRow.isDirectGroup(): Boolean = description?.startsWith(DIRECT_GROUP_MARKER) == true

fun GroupSummary.isDirectGroup(): Boolean = description?.startsWith(DIRECT_GROUP_MARKER) == true

fun GroupSummary.directContactId(): String? =
    description?.takeIf { it.startsWith("$DIRECT_GROUP_MARKER:") }?.removePrefix("$DIRECT_GROUP_MARKER:")?.takeIf { it.isNotBlank() }

interface GroupsDataSource {
    suspend fun groups(): List<GroupRow>
    suspend fun expenses(groupIds: List<String>): List<SplitExpenseRow>
    suspend fun shares(groupIds: List<String>): List<SplitShareRow>
    suspend fun settlements(groupIds: List<String>): List<SettlementRow>
    suspend fun members(groupIds: List<String>): List<GroupMemberRow> = emptyList()
}

fun sha256Hex(raw: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/**
 * Compute direct pairwise debts without global simplification.
 * Nets opposite edges (A->B vs B->A) while preserving distinct bilateral relationships
 * so toggling "Simplify debts" off genuinely shows direct payments.
 */
fun computePairwiseDebts(
    expenses: List<SplitExpense>,
    shares: List<SplitShare>,
    settlements: List<Settlement>,
    currency: String,
): List<SimplifiedDebt> {
    val pairMap = LinkedHashMap<Pair<String, String>, Long>()
    fun addDirected(from: String, to: String, minor: Long) {
        if (from == to || minor <= 0L) return
        if (from < to) {
            val key = from to to
            pairMap[key] = (pairMap[key] ?: 0L) + minor
        } else {
            val key = to to from
            pairMap[key] = (pairMap[key] ?: 0L) - minor
        }
    }

    val sharesByExpense = shares.filter { it.currency == currency }.groupBy { it.splitExpenseId }
    expenses.filter { it.deletedAt == null && it.currency == currency }.forEach { exp ->
        val expShares = sharesByExpense[exp.id].orEmpty()
        val payers = expShares.mapNotNull { sh ->
            val key = sh.userId ?: sh.contactId ?: return@mapNotNull null
            val paidMinor = CurrencySpec.toMinorUnits(sh.paidAmount ?: 0.0, currency)
            if (paidMinor > 0L) key to paidMinor else null
        }
        val totalPaid = payers.sumOf { it.second }.coerceAtLeast(1L)
        if (payers.isNotEmpty()) {
            expShares.forEach { sh ->
                val debtor = sh.userId ?: sh.contactId ?: return@forEach
                val oweMinor = CurrencySpec.toMinorUnits(sh.shareAmount, currency)
                if (oweMinor <= 0L) return@forEach
                payers.forEach { (payerKey, paidMinor) ->
                    if (payerKey == debtor) return@forEach
                    val portion = kotlin.math.round(oweMinor.toDouble() * paidMinor.toDouble() / totalPaid.toDouble()).toLong()
                    addDirected(debtor, payerKey, portion)
                }
            }
        }
    }
    settlements.filter { it.currency == currency }.forEach { st ->
        val minor = CurrencySpec.toMinorUnits(st.amount, currency)
        // Settlement from -> to reduces debt from -> to (same as adding to -> from)
        addDirected(st.toUserId, st.fromUserId, minor)
    }

    return pairMap.entries.mapNotNull { (pair, netMinor) ->
        if (netMinor == 0L) return@mapNotNull null
        val (a, b) = pair
        if (netMinor > 0L) {
            SimplifiedDebt(fromUserId = a, toUserId = b, amount = CurrencySpec.fromMinorUnitsDouble(netMinor, currency), currency = currency)
        } else {
            SimplifiedDebt(fromUserId = b, toUserId = a, amount = CurrencySpec.fromMinorUnitsDouble(-netMinor, currency), currency = currency)
        }
    }.sortedByDescending { it.amount }
}

/** Pure projection; all net arithmetic delegates to the golden-vector balance engine. */
fun buildGroupSummaries(
    groups: List<GroupRow>,
    expenses: List<SplitExpenseRow>,
    shares: List<SplitShareRow>,
    settlements: List<SettlementRow>,
    userId: String,
    membersByGroup: Map<String, List<GroupMemberRow>> = emptyMap(),
    invitationsByGroup: Map<String, List<GroupMemberInvitationRow>> = emptyMap(),
): List<GroupSummary> = groups.filter { it.deletedAt == null }.map { group ->
    val gMembers = membersByGroup[group.id].orEmpty()
    val memberKeyByMemberId = gMembers.associate { it.id to (it.userId ?: it.id) }

    val groupExpenses = expenses.filter { it.groupId == group.id && it.deletedAt == null }.map {
        SplitExpense(it.id, it.payerUserId, it.amount, it.currency, it.splitRule, it.date, it.deletedAt)
    }
    val groupShares = shares.filter { it.groupId == group.id }.map { sh ->
        val resolvedUser = sh.userId ?: sh.groupMemberId?.let { memberKeyByMemberId[it] } ?: sh.groupMemberId
        SplitShare(sh.id, sh.splitExpenseId, resolvedUser, sh.contactId, sh.shareAmount, sh.paidAmount, sh.currency)
    }
    val groupSettlements = settlements.filter { it.groupId == group.id && it.deletedAt == null }.map { st ->
        val fromKey = st.fromMemberId?.let { memberKeyByMemberId[it] } ?: st.fromUserId
        val toKey = st.toMemberId?.let { memberKeyByMemberId[it] } ?: st.toUserId
        Settlement(st.id, fromKey, toKey, st.amount, st.currency)
    }
    val members = (
        gMembers.filter { it.status != "removed" }.map { it.userId ?: it.id } +
            group.memberUserIds +
            listOf(group.userId) +
            groupShares.mapNotNull { it.userId ?: it.contactId } +
            groupSettlements.flatMap { listOf(it.fromUserId, it.toUserId) }
        ).filter { it.isNotBlank() }.distinct()
    val currencies = (
        groupExpenses.map { it.currency } +
            groupShares.map { it.currency } +
            groupSettlements.map { it.currency } +
            listOf(group.defaultCurrency)
        ).distinct()

    val nets = mutableListOf<MemberNet>()
    for (currency in currencies) {
        for (member in members) {
            val amount = BalanceEngine.computeSplitNet(groupExpenses, groupShares, groupSettlements, member, currency)
            nets += MemberNet(member, currency, amount)
        }
    }
    val suggestions = currencies.flatMap { currency ->
        val nonZero = nets.filter { it.currency == currency }
            .filter { CurrencySpec.isNonZero(it.amount, it.currency) }
            .map { BalanceInput.Net(it.memberId, it.amount, currency) }
        if (group.simplifyDebts) {
            BalanceEngine.simplifyDebts(nonZero)
        } else {
            computePairwiseDebts(groupExpenses, groupShares, groupSettlements, currency)
        }
    }

    GroupSummary(
        id = group.id,
        name = group.name,
        currency = group.defaultCurrency,
        myNetByCurrency = nets.filter { it.memberId == userId && CurrencySpec.isNonZero(it.amount, it.currency) }
            .associate { it.currency to it.amount },
        memberNets = nets.filter { CurrencySpec.isNonZero(it.amount, it.currency) },
        suggestions = suggestions,
        inviteCode = group.inviteCode,
        expenses = expenses.filter { it.groupId == group.id && it.deletedAt == null }
            .sortedByDescending { it.date },
        settlements = settlements.filter { it.groupId == group.id && it.deletedAt == null }
            .sortedByDescending { it.date },
        shares = shares.filter { it.groupId == group.id },
        members = gMembers.filter { it.status != "removed" },
        invitations = invitationsByGroup[group.id].orEmpty(),
        icon = group.icon,
        color = group.color,
        simplifyDebts = group.simplifyDebts,
        archived = group.archived,
        ownerUserId = group.userId,
        description = group.description,
        groupType = group.groupType,
        startDate = group.startDate,
        endDate = group.endDate,
        enabledChips = group.enabledChips,
        settleSchedule = group.settleSchedule,
        settleDayOfMonth = group.settleDayOfMonth,
        settleNextDueDate = group.settleNextDueDate,
        autoArchiveAtEnd = group.autoArchiveAtEnd,
        walletOutOverrideId = group.walletOutOverrideId,
        walletInOverrideId = group.walletInOverrideId,
        archivedAt = group.archivedAt,
        endPromptDismissed = group.endPromptDismissed,
    )
}

class GroupsRepository(
    private val source: GroupsDataSource = if (OfflineRuntime.isInitialized) {
        OfflineRuntime.groupsDataSource()
    } else { com.ezfinance.app.data.local.OfflineRuntime.uninitializedDataSource() },
    private val nowProvider: () -> String = { Instant.now().toString() },
    private val userIdProvider: () -> String = {
        OfflineRuntime.resolveUserId("Sign in to view groups")
    },
) {
    suspend fun load(): Result<List<GroupSummary>> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "groups:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<List<GroupSummary>> = runCatching {
        val userId = userIdProvider()
        val engine = if (OfflineRuntime.isInitialized && source is com.ezfinance.app.data.local.LocalGroupsDataSource) {
            OfflineRuntime.engine
        } else {
            null
        }
        val groups = if (engine != null) engine.listGroups(userId) else source.groups()
        val ids = groups.map { it.id }
        val membersByGroup = (engine?.listGroupMembers(ids) ?: source.members(ids))
            .filterNot { it.status.equals("removed", ignoreCase = true) }
            .groupBy { it.groupId }
        val invByGroup = if (engine != null) {
            ids.associateWith { engine.listGroupInvitations(it) }
        } else {
            emptyMap()
        }
        buildGroupSummaries(
            groups = groups,
            expenses = source.expenses(ids),
            shares = source.shares(ids),
            settlements = source.settlements(ids),
            userId = userId,
            membersByGroup = membersByGroup,
            invitationsByGroup = invByGroup,
        )
    }

    suspend fun createGroup(
        name: String,
        defaultCurrency: String = "INR",
        icon: String? = null,
        color: String? = null,
        simplifyDebts: Boolean = true,
        inviteCode: String? = null,
        members: List<GroupMemberInput> = emptyList(),
        creatorName: String = "You",
        description: String? = null,
        groupType: String = "Others",
        startDate: String? = null,
        endDate: String? = null,
        enabledChips: List<String> = emptyList(),
    ): Result<GroupSummary> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        require(name.isNotBlank()) { "Group name is required" }
        RepoCache.invalidateAll()
        val engine = OfflineRuntime.engine
        val userId = userIdProvider()
        val now = nowProvider()
        val groupId = UUID.randomUUID().toString()
        val code = inviteCode?.trim()?.uppercase()?.takeIf { it.length >= 4 } ?: generateInviteCode(6)
        val resolvedType = com.ezfinance.app.data.model.SharedGroupType.fromKey(groupType)
        val groupRow = GroupRow(
            id = groupId,
            name = name.trim(),
            userId = userId,
            description = description?.takeIf { it.isNotBlank() },
            defaultCurrency = defaultCurrency.trim().uppercase().ifBlank { "INR" },
            inviteCode = code,
            memberUserIds = (listOf(userId) + members.mapNotNull { it.userId }).distinct(),
            archived = false,
            icon = icon?.takeIf { it.isNotBlank() } ?: resolvedType.emoji,
            color = color?.takeIf { it.isNotBlank() },
            simplifyDebts = simplifyDebts,
            updatedAt = now,
            groupType = resolvedType.key,
            startDate = startDate?.takeIf { it.isNotBlank() },
            endDate = endDate?.takeIf { it.isNotBlank() },
            enabledChips = enabledChips.distinct(),
        )
        val adminMember = GroupMemberRow(
            id = UUID.randomUUID().toString(),
            groupId = groupId,
            userId = userId,
            displayName = creatorName.ifBlank { "You" },
            status = "active",
            role = "admin",
            updatedAt = now,
        )
        engine.upsertGroup(groupRow, adminMember)
        for (m in members) {
            addMemberInternal(engine, userId, groupId, m, now)
        }
        engine.insertGroupActivity(userId, groupId, "group_created", "Created group ${groupRow.name}", "group", groupId)
        OfflineRuntime.refreshStatsAsync()
        loadUncached().getOrThrow().first { it.id == groupId }
    }

    /** Find or create a hidden 1-on-1 direct group backing Khatabook "I gave" / "I got" entries for a contact. */
    suspend fun getOrCreateDirectGroup(
        contactId: String,
        friendName: String,
        currency: String,
    ): Result<GroupSummary> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        val marker = "$DIRECT_GROUP_MARKER:$contactId"
        val existing = loadUncached().getOrThrow().firstOrNull {
            it.description == marker || (it.isDirectGroup() && it.name.equals(friendName.trim(), ignoreCase = true))
        }
        if (existing != null) return@runCatching existing
        val myName = com.ezfinance.app.data.sync.LocalSyncStore.identity().displayName.ifBlank { "You" }
        createGroup(
            name = friendName.trim().ifBlank { "Friend" },
            defaultCurrency = currency.trim().uppercase().ifBlank { "INR" },
            icon = "🤝",
            simplifyDebts = false,
            members = listOf(GroupMemberInput(displayName = friendName.trim().ifBlank { "Friend" }, localContactId = contactId)),
            creatorName = myName,
            description = marker,
        ).getOrThrow()
    }

    /**
     * Record a Khatabook-style "I gave" (they owe you) or "I got" (you owe them) entry inside a hidden
     * 1-on-1 direct group so it automatically sums into Ledger, People, Settle up, Updates, and Insights.
     */
    suspend fun recordDirectEntry(
        contactId: String,
        friendName: String,
        currency: String,
        amount: Double,
        iGave: Boolean,
        note: String,
        date: String,
        existingExpenseId: String? = null,
        existingGroupId: String? = null,
        receiptLocalPath: String? = null,
        receiptMime: String = "image/jpeg",
        receiptBytes: Long = 0L,
        removeReceipt: Boolean = false,
    ): Result<Pair<String, String>> = runCatching {
        require(amount > 0.0) { "Amount must be greater than zero" }
        val cleanCur = currency.trim().uppercase().ifBlank { "INR" }
        val directGroup = existingGroupId?.takeIf { it.isNotBlank() }?.let { gid ->
            loadUncached().getOrThrow().firstOrNull { it.id == gid }
        } ?: getOrCreateDirectGroup(contactId, friendName, cleanCur).getOrThrow()
        val userId = userIdProvider()
        val friendMember = directGroup.members.firstOrNull { (it.userId ?: it.id) != userId }
            ?: error("Direct group peer missing")
        val friendKey = friendMember.userId ?: friendMember.id
        val cleanAmt = CurrencySpec.quantize(amount, cleanCur)
        val title = note.trim().ifBlank {
            if (iGave) "You gave $friendName" else "You got from $friendName"
        }
        val payerKey = if (iGave) userId else friendKey
        val debtorKey = if (iGave) friendKey else userId
        if (removeReceipt && !existingExpenseId.isNullOrBlank() && OfflineRuntime.isInitialized) {
            OfflineRuntime.engine.deleteAttachmentsForEntity(userId, "split_expense", existingExpenseId)
        } else if (!receiptLocalPath.isNullOrBlank() && !existingExpenseId.isNullOrBlank() && OfflineRuntime.isInitialized) {
            // Replace previous receipt when editing with a new image
            OfflineRuntime.engine.deleteAttachmentsForEntity(userId, "split_expense", existingExpenseId)
        }
        val savedId = saveExpense(
            groupId = directGroup.id,
            title = title,
            amount = cleanAmt,
            currency = cleanCur,
            date = date,
            mode = SplitMode.EXACT,
            includedMemberKeys = listOf(debtorKey),
            payers = listOf(PayerContribution(payerKey, cleanAmt)),
            exactAmounts = mapOf(debtorKey to cleanAmt),
            notes = note.trim().takeIf { it.isNotBlank() },
            categoryId = "Direct",
            receiptLocalPath = receiptLocalPath,
            receiptMime = receiptMime,
            receiptBytes = receiptBytes,
            existingExpenseId = existingExpenseId,
        ).getOrThrow()
        directGroup.id to savedId
    }

    suspend fun listExpenseAttachments(expenseId: String): List<com.ezfinance.app.data.model.AttachmentRow> {
        if (!OfflineRuntime.isInitialized || expenseId.isBlank()) return emptyList()
        val userId = OfflineRuntime.activeUserId()
        return runCatching {
            OfflineRuntime.engine.listAttachments(userId)
                .filter { it.entityType == "split_expense" && it.entityId == expenseId }
        }.getOrDefault(emptyList())
    }

    suspend fun updateGroup(
        groupId: String,
        name: String,
        icon: String?,
        color: String?,
        simplifyDebts: Boolean,
        archived: Boolean = false,
        defaultCurrency: String? = null,
        groupType: String? = null,
        startDate: String? = existingSentinel,
        endDate: String? = existingSentinel,
        enabledChips: List<String>? = null,
        settleSchedule: String? = null,
        settleDayOfMonth: Int? = null,
        settleNextDueDate: String? = existingSentinel,
        autoArchiveAtEnd: Boolean? = null,
        walletOutOverrideId: String? = existingSentinel,
        walletInOverrideId: String? = existingSentinel,
        endPromptDismissed: Boolean? = null,
        activityMessage: String? = null,
    ): Result<Unit> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        require(name.isNotBlank()) { "Group name is required" }
        RepoCache.invalidateAll()
        val engine = OfflineRuntime.engine
        val userId = userIdProvider()
        val existing = engine.listGroups(userId).firstOrNull { it.id == groupId } ?: error("Group not found")
        val targetCurrency = defaultCurrency?.trim()?.uppercase()?.takeIf { it.isNotBlank() } ?: existing.defaultCurrency
        if (!targetCurrency.equals(existing.defaultCurrency, ignoreCase = true)) {
            val summary = loadUncached().getOrThrow().firstOrNull { it.id == groupId } ?: error("Group not found")
            val hasOpenBalance = summary.memberNets.any { CurrencySpec.isNonZero(it.amount, it.currency) }
            require(!hasOpenBalance) { "Settle all balances to change default currency" }
        }
        val nextType = groupType?.let { com.ezfinance.app.data.model.SharedGroupType.fromKey(it).key } ?: existing.groupType
        val nextIcon = icon?.takeIf { it.isNotBlank() } ?: com.ezfinance.app.data.model.SharedGroupType.fromKey(nextType).emoji
        val nextStart = if (startDate === existingSentinel) existing.startDate else startDate?.takeIf { it.isNotBlank() }
        val nextEnd = if (endDate === existingSentinel) existing.endDate else endDate?.takeIf { it.isNotBlank() }
        val nextDue = if (settleNextDueDate === existingSentinel) existing.settleNextDueDate else settleNextDueDate?.takeIf { it.isNotBlank() }
        val nextWalletOut = if (walletOutOverrideId === existingSentinel) existing.walletOutOverrideId else walletOutOverrideId?.takeIf { it.isNotBlank() }
        val nextWalletIn = if (walletInOverrideId === existingSentinel) existing.walletInOverrideId else walletInOverrideId?.takeIf { it.isNotBlank() }
        val now = nowProvider()
        val updated = existing.copy(
            name = name.trim(),
            defaultCurrency = targetCurrency,
            icon = nextIcon,
            color = color?.takeIf { it.isNotBlank() },
            simplifyDebts = simplifyDebts,
            archived = archived,
            archivedAt = if (archived && existing.archivedAt == null) now else if (!archived) null else existing.archivedAt,
            updatedAt = now,
            groupType = nextType,
            startDate = nextStart,
            endDate = nextEnd,
            enabledChips = enabledChips ?: existing.enabledChips,
            settleSchedule = settleSchedule ?: existing.settleSchedule,
            settleDayOfMonth = settleDayOfMonth ?: existing.settleDayOfMonth,
            settleNextDueDate = nextDue,
            autoArchiveAtEnd = autoArchiveAtEnd ?: existing.autoArchiveAtEnd,
            walletOutOverrideId = nextWalletOut,
            walletInOverrideId = nextWalletIn,
            endPromptDismissed = endPromptDismissed ?: existing.endPromptDismissed,
        )
        engine.upsertGroup(updated, null)
        engine.insertGroupActivity(userId, groupId, "group_updated", activityMessage ?: "Updated group ${updated.name}", "group", groupId)
        com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
            groupId = groupId,
            opType = com.ezfinance.app.data.sync.GroupOpType.GROUP_META,
            payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteGroupMetaDto(
                    groupId = groupId,
                    name = updated.name,
                    currency = updated.defaultCurrency,
                    icon = updated.icon,
                    color = updated.color,
                    simplifyDebts = updated.simplifyDebts,
                    archived = updated.archived,
                    inviteCode = updated.inviteCode,
                ),
            ),
        )
    }

    /** Push an existing local group's members, expenses, and settlements when online sync is enabled. */
    suspend fun seedGroupToSync(groupId: String) {
        if (!OfflineRuntime.isInitialized) return
        val engine = OfflineRuntime.engine
        val userId = userIdProvider()
        val group = engine.listGroups(userId).firstOrNull { it.id == groupId } ?: return
        val members = engine.listGroupMembers(listOf(groupId))
        val membersById = members.associateBy { it.id }

        com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
            groupId = groupId,
            opType = com.ezfinance.app.data.sync.GroupOpType.CREATE_GROUP,
            payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteGroupMetaDto(
                    groupId = group.id,
                    name = group.name,
                    currency = group.defaultCurrency,
                    icon = group.icon,
                    color = group.color,
                    simplifyDebts = group.simplifyDebts,
                    archived = group.archived,
                    inviteCode = group.inviteCode,
                ),
            ),
        )
        members.forEach { m ->
            com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
                groupId = groupId,
                opType = com.ezfinance.app.data.sync.GroupOpType.ADD_MEMBER,
                payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                    com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteMemberDto(
                        memberId = m.id,
                        userId = m.userId,
                        displayName = m.displayName,
                        status = m.status,
                        role = m.role,
                    ),
                ),
            )
        }
        val expenses = engine.listSplitExpenses(listOf(groupId)).filter { it.deletedAt == null }
        val sharesByExp = engine.listSplitShares(listOf(groupId)).groupBy { it.splitExpenseId }
        expenses.forEach { exp ->
            val expShares = sharesByExp[exp.id].orEmpty()
            val cur = exp.currency
            com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
                groupId = groupId,
                opType = com.ezfinance.app.data.sync.GroupOpType.ADD_EXPENSE,
                payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                    com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteExpenseDto(
                        expenseId = exp.id,
                        title = exp.title,
                        amountMinor = exp.amountMinor ?: CurrencySpec.toMinorUnits(exp.amount, cur),
                        amount = exp.amount,
                        currency = cur,
                        date = exp.date,
                        splitRule = exp.splitRule,
                        notes = exp.notes,
                        categoryId = exp.categoryId,
                        primaryPayerKey = exp.payerUserId.orEmpty(),
                        shares = expShares.map { s ->
                            val m = s.groupMemberId?.let { membersById[it] }
                            com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteShareDto(
                                memberId = s.groupMemberId ?: s.userId ?: s.id,
                                userId = s.userId,
                                displayName = m?.displayName ?: "Member",
                                shareMinor = s.shareAmountMinor ?: CurrencySpec.toMinorUnits(s.shareAmount, cur),
                                paidMinor = s.paidAmountMinor ?: CurrencySpec.toMinorUnits(s.paidAmount, cur),
                            )
                        },
                    ),
                ),
            )
        }
        engine.listSettlements(listOf(groupId)).filter { it.deletedAt == null }.forEach { st ->
            val fromName = st.fromMemberId?.let { membersById[it]?.displayName } ?: "Member"
            val toName = st.toMemberId?.let { membersById[it]?.displayName } ?: "Member"
            com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
                groupId = groupId,
                opType = com.ezfinance.app.data.sync.GroupOpType.ADD_SETTLEMENT,
                payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                    com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteSettlementDto(
                        settlementId = st.id,
                        fromUserId = st.fromUserId,
                        toUserId = st.toUserId,
                        fromMemberId = st.fromMemberId,
                        toMemberId = st.toMemberId,
                        fromName = fromName,
                        toName = toName,
                        amountMinor = st.amountMinor ?: CurrencySpec.toMinorUnits(st.amount, st.currency),
                        amount = st.amount,
                        currency = st.currency,
                        method = st.method,
                        date = st.date,
                        notes = st.notes,
                    ),
                ),
            )
        }
    }

    suspend fun setSimplifyDebts(groupId: String, simplify: Boolean): Result<Unit> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        RepoCache.invalidateAll()
        val engine = OfflineRuntime.engine
        val userId = userIdProvider()
        val existing = engine.listGroups(userId).firstOrNull { it.id == groupId } ?: error("Group not found")
        engine.upsertGroup(existing.copy(simplifyDebts = simplify, updatedAt = nowProvider()), null)
    }

    suspend fun setArchived(groupId: String, archived: Boolean): Result<Unit> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        RepoCache.invalidateAll()
        val engine = OfflineRuntime.engine
        val userId = userIdProvider()
        val existing = engine.listGroups(userId).firstOrNull { it.id == groupId } ?: error("Group not found")
        engine.upsertGroup(existing.copy(archived = archived, updatedAt = nowProvider()), null)
        engine.insertGroupActivity(
            userId,
            groupId,
            if (archived) "group_archived" else "group_unarchived",
            if (archived) "Archived group ${existing.name}" else "Restored group ${existing.name}",
            "group",
            groupId,
        )
    }

    /** Zero-balance guardrail: refuses deletion while any member has a non-zero balance. */
    suspend fun deleteGroup(groupId: String): Result<Unit> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        RepoCache.invalidateAll()
        val engine = OfflineRuntime.engine
        val userId = userIdProvider()
        val summary = loadUncached().getOrThrow().firstOrNull { it.id == groupId } ?: error("Group not found")
        val hasOpenBalance = summary.memberNets.any { CurrencySpec.isNonZero(it.amount, it.currency) }
        require(!hasOpenBalance) { "Settle all open balances before deleting this group" }
        val existing = engine.listGroups(userId).first { it.id == groupId }
        val now = nowProvider()
        engine.upsertGroup(existing.copy(deletedAt = now, updatedAt = now), null)
        engine.insertGroupActivity(userId, groupId, "group_deleted", "Deleted group ${existing.name}", "group", groupId)
        com.ezfinance.app.data.sync.LocalSyncStore.markGroupDeleted(groupId)
        com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
            groupId = groupId,
            opType = com.ezfinance.app.data.sync.GroupOpType.GROUP_META,
            payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteGroupMetaDto(
                    groupId = groupId,
                    name = existing.name,
                    currency = existing.defaultCurrency,
                    icon = existing.icon ?: "🍕",
                    deleted = true,
                ),
            ),
        )
        com.ezfinance.app.data.sync.LocalSyncStore.flushNow()
        OfflineRuntime.refreshStatsAsync()
    }

    suspend fun addMember(groupId: String, input: GroupMemberInput): Result<Pair<GroupMemberRow, String?>> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        require(input.displayName.isNotBlank()) { "Member name is required" }
        RepoCache.invalidateAll()
        val engine = OfflineRuntime.engine
        val userId = userIdProvider()
        val now = nowProvider()
        if (runCatching { com.ezfinance.app.data.sync.LocalSyncStore.profile(groupId)?.isLive == true }.getOrDefault(false)) {
            val cloud = com.ezfinance.app.data.entitlement.EntitlementSystem.effective().isCloudPro
            val activeMembers = engine.listGroupMembers(listOf(groupId)).count { it.status != "removed" }
            if (!com.ezfinance.app.data.entitlement.onlineGroupMemberAllows(cloud, activeMembers)) {
                throw IllegalStateException(
                    if (cloud) {
                        "This online group has reached the Cloud Pro limit of ${com.ezfinance.app.domain.tier.OnlineGroupLimits.CLOUD_MEMBERS} members."
                    } else {
                        "Free online groups include up to ${com.ezfinance.app.domain.tier.OnlineGroupLimits.FREE_MEMBERS} members. Upgrade to Cloud Pro for 30 members per group; nothing already added is deleted."
                    },
                )
            }
        }
        val res = addMemberInternal(engine, userId, groupId, input, now)
        val addedMember = res.first
        engine.insertGroupActivity(userId, groupId, "group_member_added", "Added ${input.displayName.trim()} to group", "group", groupId)
        com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
            groupId = groupId,
            opType = com.ezfinance.app.data.sync.GroupOpType.ADD_MEMBER,
            payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteMemberDto(
                    memberId = addedMember.id,
                    userId = addedMember.userId,
                    displayName = addedMember.displayName,
                    status = addedMember.status,
                    role = addedMember.role,
                ),
            ),
        )
        val rawToken = res.second
        val liveProfile = com.ezfinance.app.data.sync.LocalSyncStore.profile(groupId)
        if (!rawToken.isNullOrBlank() && liveProfile != null && liveProfile.isLive) {
            val tokenMac = com.ezfinance.app.data.sync.NostrCrypto.claimTokenMac(
                groupSecretHex = liveProfile.groupSecretHex,
                memberId = addedMember.id,
                rawToken = rawToken,
            )
            com.ezfinance.app.data.sync.LocalSyncStore.recordSyncedInvitationMac(groupId, addedMember.id, tokenMac)
            com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
                groupId = groupId,
                opType = com.ezfinance.app.data.sync.GroupOpType.INVITE_CREATED,
                payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                    com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteInviteCreatedDto(
                        memberId = addedMember.id,
                        tokenMac = tokenMac,
                        expiresAt = Instant.now().plusSeconds(30L * 24 * 3600).toString(),
                    ),
                ),
            )
        }
        res
    }

    private suspend fun addMemberInternal(
        engine: com.ezfinance.app.data.local.LocalFinanceEngine,
        userId: String,
        groupId: String,
        input: GroupMemberInput,
        now: String,
    ): Pair<GroupMemberRow, String?> {
        val memberId = UUID.randomUUID().toString()
        val isCloud = !input.userId.isNullOrBlank()
        val member = GroupMemberRow(
            id = memberId,
            groupId = groupId,
            userId = input.userId?.takeIf { it.isNotBlank() },
            displayName = input.displayName.trim(),
            status = if (isCloud) "active" else "placeholder",
            role = "member",
            updatedAt = now,
        )
        engine.upsertGroupMember(member)
        if (!input.localContactId.isNullOrBlank()) {
            engine.upsertGroupMemberMap(
                GroupMemberLocalMapRow(
                    groupMemberId = memberId,
                    ownerUserId = userId,
                    localContactId = input.localContactId,
                    updatedAt = now,
                ),
            )
        }
        var rawToken: String? = null
        if (!isCloud) {
            val token = com.ezfinance.app.data.sync.NostrCrypto.generateClaimToken128()
            rawToken = token
            engine.insertGroupInvitation(
                GroupMemberInvitationRow(
                    id = UUID.randomUUID().toString(),
                    groupId = groupId,
                    groupMemberId = memberId,
                    claimTokenHash = sha256Hex(token),
                    invitedEmail = input.invitedEmail?.takeIf { it.isNotBlank() },
                    invitedUserId = null,
                    expiresAt = Instant.now().plusSeconds(30L * 24 * 3600).toString(),
                    createdByUserId = userId,
                ),
            )
        }
        return member to rawToken
    }

    suspend fun claimPlaceholder(
        groupId: String,
        groupMemberId: String,
        rawClaimToken: String?,
        displayName: String,
    ): Result<GroupMemberRow> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        RepoCache.invalidateAll()
        val engine = OfflineRuntime.engine
        val userId = userIdProvider()
        val now = nowProvider()
        val hash = rawClaimToken?.trim()?.takeIf { it.isNotBlank() }?.let(::sha256Hex)
        val claimed = engine.claimGroupPlaceholder(groupId, groupMemberId, userId, displayName, hash, now)
        engine.insertGroupActivity(userId, groupId, "group_member_claimed", "${claimed.displayName} joined & claimed slot", "group_member", claimed.id)
        com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
            groupId = groupId,
            opType = com.ezfinance.app.data.sync.GroupOpType.CLAIM_MEMBER,
            payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteMemberDto(
                    memberId = claimed.id,
                    userId = claimed.userId ?: com.ezfinance.app.data.sync.LocalSyncStore.identity().pubKeyHex,
                    displayName = claimed.displayName,
                    status = "active",
                    role = claimed.role,
                    claimToken = rawClaimToken?.trim()?.takeIf { it.isNotBlank() },
                ),
            ),
        )
        claimed
    }

    suspend fun saveExpense(
        groupId: String,
        title: String,
        amount: BigDecimal,
        currency: String,
        date: String,
        mode: SplitMode,
        includedMemberKeys: List<String>,
        payers: List<PayerContribution>,
        exactAmounts: Map<String, BigDecimal> = emptyMap(),
        percentages: Map<String, BigDecimal> = emptyMap(),
        shareWeights: Map<String, BigDecimal> = emptyMap(),
        notes: String? = null,
        categoryId: String? = null,
        receiptLocalPath: String? = null,
        receiptMime: String = "image/jpeg",
        receiptBytes: Long = 0L,
        existingExpenseId: String? = null,
    ): Result<String> = runCatching {
        require(title.isNotBlank()) { "Title is required" }
        if (existingExpenseId == null &&
            runCatching { com.ezfinance.app.data.sync.LocalSyncStore.profile(groupId)?.isLive == true }.getOrDefault(false) &&
            OfflineRuntime.isInitialized
        ) {
            val cloud = com.ezfinance.app.data.entitlement.EntitlementSystem.effective().isCloudPro
            val currentCount = OfflineRuntime.engine.listSplitExpenses(listOf(groupId)).count { it.deletedAt == null }
            if (!com.ezfinance.app.data.entitlement.onlineGroupExpenseAllows(cloud, currentCount)) {
                throw IllegalStateException(
                    "Free online groups include up to ${com.ezfinance.app.domain.tier.OnlineGroupLimits.FREE_EXPENSES} lifetime expenses. Upgrade to Cloud Pro for unlimited expenses; existing records stay intact.",
                )
            }
        }
        val calc = SplitCalculator.calculate(
            SplitCalculationRequest(
                totalAmount = amount,
                currency = currency,
                mode = mode,
                includedMemberIds = includedMemberKeys,
                payers = payers,
                exactAmounts = exactAmounts,
                percentages = percentages,
                shareWeights = shareWeights,
            ),
        ).getOrThrow()

        RepoCache.invalidateAll()
        val cleanCurrency = currency.trim().uppercase()
        val totalMinor = CurrencySpec.toMinorUnits(amount, cleanCurrency)
        val cleanAmount = CurrencySpec.fromMinorUnitsDouble(totalMinor, cleanCurrency)
        val now = nowProvider()
        val userId = userIdProvider()

        if (OfflineRuntime.isInitialized && source is com.ezfinance.app.data.local.LocalGroupsDataSource) {
            val engine = OfflineRuntime.engine
            val expenseId = existingExpenseId ?: UUID.randomUUID().toString()
            val members = engine.listGroupMembers(listOf(groupId))
            val memberByKey = members.associateBy { it.userId ?: it.id }
            val primaryPayerKey = payers.maxByOrNull { it.paidAmount }?.memberId ?: userId

            val expenseRow = SplitExpenseRow(
                id = expenseId,
                groupId = groupId,
                payerUserId = primaryPayerKey,
                title = title.trim(),
                amount = cleanAmount,
                currency = cleanCurrency,
                date = date,
                splitRule = if (payers.count { it.paidAmount > BigDecimal.ZERO } > 1) "${mode.wireName}_multi" else mode.wireName,
                notes = notes?.takeIf { it.isNotBlank() },
                categoryId = categoryId?.takeIf { it.isNotBlank() },
                amountMinor = totalMinor,
                updatedAt = now,
            )
            val shareRows = calc.map { computed ->
                val member = memberByKey[computed.memberId]
                SplitShareRow(
                    id = UUID.randomUUID().toString(),
                    splitExpenseId = expenseId,
                    groupId = groupId,
                    userId = member?.userId ?: if (computed.memberId == userId) userId else null,
                    contactId = null,
                    shareAmount = CurrencySpec.fromMinorUnitsDouble(computed.shareMinor, cleanCurrency),
                    paidAmount = CurrencySpec.fromMinorUnitsDouble(computed.paidMinor, cleanCurrency),
                    currency = cleanCurrency,
                    groupMemberId = member?.id,
                    shareAmountMinor = computed.shareMinor,
                    paidAmountMinor = computed.paidMinor,
                )
            }
            engine.saveSplitExpenseWithShares(expenseRow, shareRows, isUpdate = existingExpenseId != null)
            if (!receiptLocalPath.isNullOrBlank()) {
                engine.insertAttachment(
                    AttachmentInsert(
                        userId = userId,
                        folder = "groups",
                        publicId = UUID.randomUUID().toString(),
                        url = receiptLocalPath,
                        resourceType = "image",
                        mimeType = receiptMime,
                        bytes = receiptBytes,
                        entityType = "split_expense",
                        entityId = expenseId,
                        storageProvider = "supabase",
                        visibility = "private",
                    ),
                )
            }
            engine.insertGroupActivity(
                userId = userId,
                groupId = groupId,
                kind = if (existingExpenseId == null) "split_expense_created" else "split_expense_updated",
                summary = "${if (existingExpenseId == null) "Added" else "Updated"} ${title.trim()} (${com.ezfinance.app.ui.feature.shared.sharedMoney(cleanCurrency, cleanAmount)})",
                entityType = "split_expense",
                entityId = expenseId,
            )
            com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
                groupId = groupId,
                opType = if (existingExpenseId == null) com.ezfinance.app.data.sync.GroupOpType.ADD_EXPENSE else com.ezfinance.app.data.sync.GroupOpType.EDIT_EXPENSE,
                payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                    com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteExpenseDto(
                        expenseId = expenseId,
                        title = title.trim(),
                        amountMinor = totalMinor,
                        amount = cleanAmount,
                        currency = cleanCurrency,
                        date = date,
                        splitRule = expenseRow.splitRule,
                        notes = notes?.takeIf { it.isNotBlank() },
                        categoryId = categoryId?.takeIf { it.isNotBlank() },
                        primaryPayerKey = primaryPayerKey,
                        shares = calc.map { computed ->
                            val member = memberByKey[computed.memberId]
                            com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteShareDto(
                                memberId = member?.id ?: computed.memberId,
                                userId = member?.userId ?: if (computed.memberId == userId) userId else null,
                                displayName = member?.displayName ?: "Member",
                                shareMinor = computed.shareMinor,
                                paidMinor = computed.paidMinor,
                            )
                        },
                    ),
                ),
            )
            // Mirror writes retired: shared spend/cash are projected directly by CombinedFinance.
            OfflineRuntime.refreshStatsAsync()
            expenseId
        } else {
            createExpense(
                groupId = groupId,
                title = title,
                amount = cleanAmount,
                currency = cleanCurrency,
                date = date,
                memberIds = includedMemberKeys,
                payerUserId = payers.firstOrNull()?.memberId ?: userId,
                categoryId = categoryId,
            ).getOrThrow()
        }
    }

    /** Equal-split quick path preserved for voice review compatibility. */
    suspend fun createExpense(
        groupId: String,
        title: String,
        amount: Double,
        currency: String,
        date: String,
        memberIds: List<String>,
        payerUserId: String = userIdProvider(),
        categoryId: String? = null,
    ): Result<String> {
        if (OfflineRuntime.isInitialized && source is com.ezfinance.app.data.local.LocalGroupsDataSource) {
            val cleanAmt = CurrencySpec.quantize(amount, currency)
            val members = (memberIds + payerUserId).distinct()
            return saveExpense(
                groupId = groupId,
                title = title,
                amount = cleanAmt,
                currency = currency,
                date = date,
                mode = SplitMode.EQUAL,
                includedMemberKeys = members,
                payers = listOf(PayerContribution(payerUserId, cleanAmt)),
                categoryId = categoryId,
            )
        }
        return Result.failure(IllegalStateException("Online sync is not available in EZfinance Open."))
    }

    /** Record a settlement payment between two group members. */
    suspend fun settle(
        groupId: String,
        fromUserId: String,
        toUserId: String,
        amount: Double,
        currency: String,
        date: String,
        notes: String? = null,
        method: String = "other",
    ): Result<String> = runCatching {
        require(amount > 0) { "Amount must be greater than zero" }
        require(fromUserId != toUserId) { "From and to must differ" }
        RepoCache.invalidateAll()
        val cleanCurrency = currency.trim().uppercase()
        val minor = CurrencySpec.toMinorUnits(amount, cleanCurrency)
        val cleanAmount = CurrencySpec.fromMinorUnitsDouble(minor, cleanCurrency)

        if (OfflineRuntime.isInitialized && source is com.ezfinance.app.data.local.LocalGroupsDataSource) {
            val engine = OfflineRuntime.engine
            val userId = userIdProvider()
            val members = engine.listGroupMembers(listOf(groupId))
            val fromMember = members.firstOrNull { it.userId == fromUserId || it.id == fromUserId }
            val toMember = members.firstOrNull { it.userId == toUserId || it.id == toUserId }
            val row = SettlementRow(
                id = UUID.randomUUID().toString(),
                groupId = groupId,
                fromUserId = fromMember?.userId ?: fromUserId,
                toUserId = toMember?.userId ?: toUserId,
                amount = cleanAmount,
                currency = cleanCurrency,
                date = date,
                fromMemberId = fromMember?.id,
                toMemberId = toMember?.id,
                amountMinor = minor,
                method = method,
                notes = notes?.takeIf { it.isNotBlank() },
                userId = userId,
            )
            val created = engine.insertSettlement(row)
            val fromLabel = fromMember?.displayName ?: "Member"
            val toLabel = toMember?.displayName ?: "member"
            engine.insertGroupActivity(
                userId = userId,
                groupId = groupId,
                kind = "settlement_recorded",
                summary = "$fromLabel paid $toLabel ${com.ezfinance.app.ui.feature.shared.sharedMoney(cleanCurrency, cleanAmount)}",
                entityType = "settlement",
                entityId = created.id,
            )
            com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
                groupId = groupId,
                opType = com.ezfinance.app.data.sync.GroupOpType.ADD_SETTLEMENT,
                payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                    com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteSettlementDto(
                        settlementId = created.id,
                        fromUserId = row.fromUserId,
                        toUserId = row.toUserId,
                        fromMemberId = row.fromMemberId,
                        toMemberId = row.toMemberId,
                        fromName = fromLabel,
                        toName = toLabel,
                        amountMinor = minor,
                        amount = cleanAmount,
                        currency = cleanCurrency,
                        method = method,
                        date = date,
                        notes = notes?.takeIf { it.isNotBlank() },
                    ),
                ),
            )
            // Mirror writes retired: settlements are projected as wallet cash movements by CombinedFinance.
            OfflineRuntime.refreshStatsAsync()
            created.id
        } else {
            error("Online sync is not available in EZfinance Open.")
        }
    }

    suspend fun deleteSettlement(id: String, groupId: String? = null): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        if (OfflineRuntime.isInitialized && source is com.ezfinance.app.data.local.LocalGroupsDataSource) {
            OfflineRuntime.engine.softDeleteSettlement(id, nowProvider())
            if (!groupId.isNullOrBlank()) {
                com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
                    groupId = groupId,
                    opType = com.ezfinance.app.data.sync.GroupOpType.VOID_EXPENSE,
                    payloadJson = """{"settlementId":"$id","voided":true}""",
                )
            }
        } else {
            error("Online sync is not available in EZfinance Open.")
        }
        Unit
    }

    suspend fun deleteExpense(id: String, groupId: String? = null): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        if (OfflineRuntime.isInitialized && source is com.ezfinance.app.data.local.LocalGroupsDataSource) {
            OfflineRuntime.engine.softDeleteSplitExpense(userIdProvider(), id, nowProvider())
            if (!groupId.isNullOrBlank()) {
                com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
                    groupId = groupId,
                    opType = com.ezfinance.app.data.sync.GroupOpType.VOID_EXPENSE,
                    payloadJson = """{"expenseId":"$id","voided":true}""",
                )
            }
        } else {
            error("Online sync is not available in EZfinance Open.")
        }
        Unit
    }

    suspend fun restoreSettlement(id: String, groupId: String? = null): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        if (OfflineRuntime.isInitialized && source is com.ezfinance.app.data.local.LocalGroupsDataSource) {
            OfflineRuntime.engine.restoreSettlement(userIdProvider(), id)
            if (!groupId.isNullOrBlank()) {
                com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
                    groupId = groupId,
                    opType = com.ezfinance.app.data.sync.GroupOpType.VOID_EXPENSE,
                    payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                        com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteVoidDto(settlementId = id, voided = false),
                    ),
                )
            }
            OfflineRuntime.refreshStatsAsync()
        }
        Unit
    }

    suspend fun restoreExpense(id: String, groupId: String? = null): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        if (OfflineRuntime.isInitialized && source is com.ezfinance.app.data.local.LocalGroupsDataSource) {
            OfflineRuntime.engine.restoreSplitExpense(userIdProvider(), id)
            if (!groupId.isNullOrBlank()) {
                com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
                    groupId = groupId,
                    opType = com.ezfinance.app.data.sync.GroupOpType.VOID_EXPENSE,
                    payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                        com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteVoidDto(expenseId = id, voided = false),
                    ),
                )
            }
            OfflineRuntime.refreshStatsAsync()
        }
        Unit
    }

    suspend fun listComments(expenseId: String): List<SharedCommentRow> =
        if (OfflineRuntime.isInitialized) OfflineRuntime.engine.listSharedComments("split_expense", expenseId) else emptyList()

    suspend fun addComment(groupId: String, expenseId: String, body: String): Result<SharedCommentRow> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        require(body.isNotBlank()) { "Comment cannot be empty" }
        val commentId = UUID.randomUUID().toString()
        val myName = com.ezfinance.app.data.sync.LocalSyncStore.identity().displayName.ifBlank { "You" }
        val row = OfflineRuntime.engine.insertSharedComment(
            SharedCommentRow(
                id = commentId,
                entityType = "split_expense",
                entityId = expenseId,
                groupId = groupId,
                authorUserId = userIdProvider(),
                authorName = myName,
                kind = "comment",
                body = body.trim(),
                createdAt = nowProvider(),
            ),
        )
        com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
            groupId = groupId,
            opType = com.ezfinance.app.data.sync.GroupOpType.ADD_COMMENT,
            payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteCommentDto(
                    commentId = commentId,
                    entityId = expenseId,
                    body = body.trim(),
                    authorName = myName,
                ),
            ),
        )
        row
    }

    suspend fun updateComment(comment: SharedCommentRow, newBody: String): Result<SharedCommentRow> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        val clean = newBody.trim()
        require(clean.isNotEmpty()) { "Comment cannot be empty" }
        val updated = comment.copy(body = clean)
        OfflineRuntime.engine.insertSharedComment(updated)
        updated.groupId?.takeIf { it.isNotBlank() }?.let { gid ->
            com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
                groupId = gid,
                opType = com.ezfinance.app.data.sync.GroupOpType.ADD_COMMENT,
                payloadJson = com.ezfinance.app.data.sync.RemoteGroupSyncApplier.encode(
                    com.ezfinance.app.data.sync.RemoteGroupSyncApplier.RemoteCommentDto(
                        commentId = updated.id,
                        entityId = updated.entityId,
                        body = clean,
                        authorName = updated.authorName ?: "You",
                    ),
                ),
            )
        }
        updated
    }

    suspend fun removeMember(groupId: String, member: GroupMemberRow): Result<Unit> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        val engine = OfflineRuntime.engine
        val updated = member.copy(status = "removed", updatedAt = nowProvider())
        engine.upsertGroupMember(updated)
        engine.insertGroupActivity(
            userId = userIdProvider(),
            groupId = groupId,
            kind = "member_removed",
            summary = "${member.displayName} was removed from the group",
            entityType = "group_member",
            entityId = member.id,
        )
        com.ezfinance.app.data.sync.NostrRelayPool.queueAndMaybePublish(
            groupId = groupId,
            opType = com.ezfinance.app.data.sync.GroupOpType.REMOVE_MEMBER,
            payloadJson = """{"removedMemberId":"${member.id}","removedName":"${member.displayName.replace("\"", "")}"}""",
        )
        RepoCache.invalidateAll()
    }

    suspend fun saveReceiptFromUri(context: Context, uri: Uri): Result<Triple<String, String, Long>> = runCatching {
        val saved = AttachmentStorageService.saveLocalPickerUri(context, uri, prefix = "grp_rcpt").getOrThrow()
        Triple(saved.localPath, saved.mimeType, saved.bytes)
    }
}

@kotlinx.serialization.Serializable
private data class GroupExpenseIdRow(val id: String = "")

@kotlinx.serialization.Serializable
private data class GroupExpenseInsert(
    @kotlinx.serialization.SerialName("group_id") val groupId: String,
    @kotlinx.serialization.SerialName("payer_user_id") val payerUserId: String,
    val title: String,
    @kotlinx.serialization.Serializable(with = com.ezfinance.app.data.model.MoneySerializer::class)
    val amount: Double,
    val currency: String,
    val date: String,
    @kotlinx.serialization.SerialName("split_rule") val splitRule: String = "equal",
    @kotlinx.serialization.SerialName("category_id") val categoryId: String? = null,
)

@kotlinx.serialization.Serializable
private data class SettlementInsertRow(
    @kotlinx.serialization.SerialName("group_id") val groupId: String,
    @kotlinx.serialization.SerialName("from_user_id") val fromUserId: String,
    @kotlinx.serialization.SerialName("to_user_id") val toUserId: String,
    @kotlinx.serialization.Serializable(with = com.ezfinance.app.data.model.MoneySerializer::class)
    val amount: Double,
    val currency: String,
    val date: String,
    val notes: String? = null,
    @kotlinx.serialization.SerialName("user_id") val userId: String,
)

@kotlinx.serialization.Serializable
private data class GroupShareInsert(
    @kotlinx.serialization.SerialName("split_expense_id") val splitExpenseId: String,
    @kotlinx.serialization.SerialName("group_id") val groupId: String,
    @kotlinx.serialization.SerialName("user_id") val userId: String,
    @kotlinx.serialization.SerialName("share_amount")
    @kotlinx.serialization.Serializable(with = com.ezfinance.app.data.model.MoneySerializer::class)
    val shareAmount: Double,
    @kotlinx.serialization.SerialName("paid_amount")
    @kotlinx.serialization.Serializable(with = com.ezfinance.app.data.model.MoneySerializer::class)
    val paidAmount: Double = 0.0,
    val currency: String,
)

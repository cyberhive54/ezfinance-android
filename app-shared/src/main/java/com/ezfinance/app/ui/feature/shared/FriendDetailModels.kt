package com.ezfinance.app.ui.feature.shared

import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.directContactId
import com.ezfinance.app.data.repository.isDirectGroup
import com.ezfinance.app.ui.feature.groups.ExpenseCategoryMeta
import com.ezfinance.app.ui.feature.groups.inferExpenseCategory
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

enum class FriendDetailTab(val label: String) {
    TRANSACTIONS("Transactions"),
    ANALYTICS("Analytics"),
    ACTIVITY("Activity"),
    SETTLEMENTS("Settlements"),
    GROUPS("Groups"),
}

enum class FriendTxFilter(val label: String) {
    ALL("All"),
    DIRECT("Direct"),
    GROUPS("Groups"),
    PAYMENTS("Payments"),
}

data class FriendGroupRow(
    val groupId: String,
    val groupName: String,
    val icon: String,
    val currency: String,
    val delta: Double, // >0 they owe you, <0 you owe them
    val fromUserId: String,
    val toUserId: String,
    val otherUserId: String,
    val isDirect: Boolean,
)

data class FriendCurrencyBalance(
    val currency: String,
    val groupsNet: Double,
    val directNet: Double,
    val legacyContactNet: Double,
) {
    val totalNet: Double get() = groupsNet + directNet + legacyContactNet
}

sealed interface FriendTransactionItem {
    val id: String
    val sortDate: String
    val currency: String
    val groupId: String
    val groupName: String
    val isDirect: Boolean

    data class DirectEntry(
        val expense: SplitExpenseRow,
        override val groupId: String,
        val iGave: Boolean,
    ) : FriendTransactionItem {
        override val id: String get() = "dir-${expense.id}"
        override val sortDate: String get() = expense.date
        override val currency: String get() = expense.currency.trim().uppercase().ifBlank { "INR" }
        override val groupName: String get() = "Direct"
        override val isDirect: Boolean get() = true
    }

    data class GroupExpense(
        val expense: SplitExpenseRow,
        override val groupId: String,
        override val groupName: String,
        val groupIcon: String,
        val myShare: Double,
        val myPaid: Double,
        val friendShare: Double,
        val friendPaid: Double,
        val myImpact: Double, // >0 I paid/am owed, <0 I owe
        val category: ExpenseCategoryMeta,
    ) : FriendTransactionItem {
        override val id: String get() = "grp-${expense.id}"
        override val sortDate: String get() = expense.date
        override val currency: String get() = expense.currency.trim().uppercase().ifBlank { "INR" }
        override val isDirect: Boolean get() = false
    }

    data class Payment(
        val settlement: SettlementRow,
        override val groupId: String,
        override val groupName: String,
        override val isDirect: Boolean,
        val iPaidFriend: Boolean,
    ) : FriendTransactionItem {
        override val id: String get() = "pay-${settlement.id}"
        override val sortDate: String get() = settlement.date
        override val currency: String get() = settlement.currency.trim().uppercase().ifBlank { "INR" }
    }
}

data class FriendActivityItem(
    val id: String,
    val summary: String,
    val createdAt: String,
    val sourceLabel: String,
    val isDirect: Boolean,
    val kind: String,
    val groupId: String,
    val entityType: String? = null,
    val entityId: String? = null,
)

data class FriendMonthlyBucket(
    val yearMonth: YearMonth,
    val label: String,
    val gaveAmount: Double,
    val gotAmount: Double,
)

data class FriendCategoryTotal(
    val meta: ExpenseCategoryMeta,
    val amount: Double,
)

data class FriendBalancePoint(
    val label: String,
    val cumulativeNet: Double,
)

data class FriendGroupContribution(
    val groupId: String,
    val groupName: String,
    val icon: String,
    val volume: Double,
    val net: Double,
)

data class FriendAnalyticsSnapshot(
    val currency: String,
    val totalGave: Double,
    val totalGot: Double,
    val net: Double,
    val directVolume: Double,
    val groupVolume: Double,
    val txCount: Int,
    val monthly: List<FriendMonthlyBucket>,
    val categories: List<FriendCategoryTotal>,
    val balanceTimeline: List<FriendBalancePoint> = emptyList(),
    val groupContributions: List<FriendGroupContribution> = emptyList(),
    val settlementCount: Int = 0,
    val settledTotal: Double = 0.0,
    val topExpenses: List<FriendTransactionItem> = emptyList(),
)

/** Always excludes archived groups from Friend Detail balances, lists, analytics, and activity. */
fun activeGroupsForFriend(
    allGroups: List<GroupSummary>,
    contactId: String?,
    friendName: String,
    currentUserId: String,
): Pair<List<FriendGroupRow>, Map<String, Set<String>>> {
    val active = allGroups.filterNot { it.archived }
    val memberKeysByGroup = LinkedHashMap<String, Set<String>>()
    val rows = active.mapNotNull { g ->
        val directMatch = contactId != null && g.directContactId() == contactId
        val member = g.members.firstOrNull { m ->
            val mKey = m.userId ?: m.id
            mKey != currentUserId && (
                directMatch || m.displayName.trim().equals(friendName.trim(), ignoreCase = true)
                )
        } ?: if (directMatch) g.members.firstOrNull { (it.userId ?: it.id) != currentUserId } else null

        if (member == null && !directMatch) return@mapNotNull null
        val memberKey = member?.let { it.userId ?: it.id } ?: return@mapNotNull null
        val keys = buildSet {
            add(memberKey)
            member.id.takeIf { it.isNotBlank() }?.let { add(it) }
            member.userId?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        memberKeysByGroup[g.id] = keys

        val delta = g.suggestions.sumOf { d ->
            when {
                d.toUserId == currentUserId && d.fromUserId in keys -> d.amount
                d.fromUserId == currentUserId && d.toUserId in keys -> -d.amount
                else -> 0.0
            }
        }
        val fromId = if (delta >= 0) memberKey else currentUserId
        val toId = if (delta >= 0) currentUserId else memberKey
        FriendGroupRow(
            groupId = g.id,
            groupName = if (g.isDirectGroup()) "Direct 1-on-1" else g.name,
            icon = g.icon?.takeIf { it.isNotBlank() } ?: if (g.isDirectGroup()) "🤝" else "👥",
            currency = g.currency.trim().uppercase().ifBlank { "INR" },
            delta = delta,
            fromUserId = fromId,
            toUserId = toId,
            otherUserId = memberKey,
            isDirect = g.isDirectGroup(),
        )
    }
    return rows to memberKeysByGroup
}

/**
 * Computes strictly per-currency balances for a friend so INR and USD are NEVER summed together.
 */
fun computeFriendBalancesByCurrency(
    groupRows: List<FriendGroupRow>,
    directGroup: GroupSummary?,
    legacyContactCurrency: String?,
    legacyContactBalance: Double,
    defaultCurrency: String,
    currentUserId: String,
): Map<String, FriendCurrencyBalance> {
    val groupsByCur = HashMap<String, Double>()
    val directByCur = HashMap<String, Double>()
    val legacyByCur = HashMap<String, Double>()

    // Direct 1-on-1 entries computed accurately per expense currency
    if (directGroup != null) {
        directGroup.expenses.filter { it.deletedAt == null }.forEach { exp ->
            val cur = exp.currency.trim().uppercase().ifBlank { defaultCurrency }
            val sign = if (exp.payerUserId == currentUserId) 1.0 else -1.0
            directByCur[cur] = (directByCur[cur] ?: 0.0) + (sign * exp.amount)
        }
        directGroup.settlements.filter { it.deletedAt == null }.forEach { st ->
            val cur = st.currency.trim().uppercase().ifBlank { defaultCurrency }
            val iPaid = st.fromUserId == currentUserId || st.fromMemberId == currentUserId
            val delta = if (iPaid) st.amount else -st.amount
            directByCur[cur] = (directByCur[cur] ?: 0.0) + delta
        }
    }

    // Shared group balances (non-direct, already filtered to non-archived)
    groupRows.filterNot { it.isDirect }.forEach { row ->
        val cur = row.currency.trim().uppercase().ifBlank { defaultCurrency }
        groupsByCur[cur] = (groupsByCur[cur] ?: 0.0) + row.delta
    }

    if (abs(legacyContactBalance) > 0.005) {
        val cur = legacyContactCurrency?.trim()?.uppercase().orEmpty().ifBlank { defaultCurrency }
        legacyByCur[cur] = (legacyByCur[cur] ?: 0.0) + legacyContactBalance
    }

    val allCurrencies = (groupsByCur.keys + directByCur.keys + legacyByCur.keys).distinct()
    val sortedCurrencies = allCurrencies.sortedWith(
        compareByDescending<String> { it.equals(defaultCurrency, ignoreCase = true) }.thenBy { it },
    )
    return sortedCurrencies.associateWith { cur ->
        FriendCurrencyBalance(
            currency = cur,
            groupsNet = groupsByCur[cur] ?: 0.0,
            directNet = directByCur[cur] ?: 0.0,
            legacyContactNet = legacyByCur[cur] ?: 0.0,
        )
    }
}

/**
 * Builds the combined Transactions feed (1-on-1 Direct + non-archived shared group expenses
 * where this friend participated + settlements involving you and this friend).
 */
fun buildFriendTransactions(
    allGroups: List<GroupSummary>,
    memberKeysByGroup: Map<String, Set<String>>,
    currentUserId: String,
): List<FriendTransactionItem> {
    val active = allGroups.filterNot { it.archived }
    val out = ArrayList<FriendTransactionItem>()

    for (g in active) {
        val friendKeys = memberKeysByGroup[g.id] ?: continue
        val isDirect = g.isDirectGroup()
        val displayName = if (isDirect) "Direct" else g.name
        val icon = g.icon?.takeIf { it.isNotBlank() } ?: if (isDirect) "🤝" else "👥"

        for (exp in g.expenses) {
            if (exp.deletedAt != null) continue
            if (isDirect) {
                out += FriendTransactionItem.DirectEntry(
                    expense = exp,
                    groupId = g.id,
                    iGave = exp.payerUserId == currentUserId,
                )
            } else {
                val shares = g.shares.filter { it.splitExpenseId == exp.id }
                val friendInvolved = exp.payerUserId in friendKeys || shares.any {
                    it.userId in friendKeys || it.groupMemberId in friendKeys
                }
                if (!friendInvolved) continue

                val meInvolved = exp.payerUserId == currentUserId || shares.any {
                    it.userId == currentUserId || it.groupMemberId == currentUserId
                }
                if (!meInvolved && shares.isNotEmpty()) continue

                val myShare = shares.filter { it.userId == currentUserId || it.groupMemberId == currentUserId }
                    .sumOf { it.shareAmount }
                val myPaid = shares.filter { it.userId == currentUserId || it.groupMemberId == currentUserId }
                    .sumOf { it.paidAmount }
                val friendShare = shares.filter { it.userId in friendKeys || it.groupMemberId in friendKeys }
                    .sumOf { it.shareAmount }
                val friendPaid = shares.filter { it.userId in friendKeys || it.groupMemberId in friendKeys }
                    .sumOf { it.paidAmount }

                val myImpact = myPaid - myShare
                out += FriendTransactionItem.GroupExpense(
                    expense = exp,
                    groupId = g.id,
                    groupName = displayName,
                    groupIcon = icon,
                    myShare = myShare,
                    myPaid = myPaid,
                    friendShare = friendShare,
                    friendPaid = friendPaid,
                    myImpact = myImpact,
                    category = inferExpenseCategory(exp.title, exp.categoryId),
                )
            }
        }

        for (st in g.settlements) {
            if (st.deletedAt != null) continue
            val fromIsMe = st.fromUserId == currentUserId || st.fromMemberId == currentUserId
            val toIsMe = st.toUserId == currentUserId || st.toMemberId == currentUserId
            val fromIsFriend = st.fromUserId in friendKeys || st.fromMemberId in friendKeys
            val toIsFriend = st.toUserId in friendKeys || st.toMemberId in friendKeys
            if (!((fromIsMe && toIsFriend) || (fromIsFriend && toIsMe))) continue

            out += FriendTransactionItem.Payment(
                settlement = st,
                groupId = g.id,
                groupName = displayName,
                isDirect = isDirect,
                iPaidFriend = fromIsMe && toIsFriend,
            )
        }
    }

    return out.sortedByDescending { it.sortDate }
}

/**
 * Computes strictly single-currency Analytics for a friend over the last 6 months.
 */
fun computeFriendAnalytics(
    transactions: List<FriendTransactionItem>,
    currency: String,
    includeGroups: Boolean,
    locale: Locale = Locale.getDefault(),
): FriendAnalyticsSnapshot {
    val cleanCur = currency.trim().uppercase()
    val scoped = transactions.filter {
        it.currency.equals(cleanCur, ignoreCase = true) &&
            (includeGroups || it.isDirect)
    }

    var totalGave = 0.0
    var totalGot = 0.0
    var directVolume = 0.0
    var groupVolume = 0.0
    var settlementCount = 0
    var settledTotal = 0.0
    val categoryTotals = HashMap<String, Pair<ExpenseCategoryMeta, Double>>()
    val groupContribMap = LinkedHashMap<String, Triple<Pair<String, String>, Double, Double>>() // id -> ((name, icon), vol, net)

    val nowMonth = YearMonth.now()
    val months = (5 downTo 0).map { nowMonth.minusMonths(it.toLong()) }
    val monthGave = HashMap<YearMonth, Double>()
    val monthGot = HashMap<YearMonth, Double>()

    for (item in scoped) {
        val ym = runCatching { YearMonth.from(parseExpenseDate(item.sortDate)) }.getOrNull()
        when (item) {
            is FriendTransactionItem.DirectEntry -> {
                val amt = item.expense.amount
                directVolume += amt
                if (item.iGave) {
                    totalGave += amt
                    if (ym != null) monthGave[ym] = (monthGave[ym] ?: 0.0) + amt
                } else {
                    totalGot += amt
                    if (ym != null) monthGot[ym] = (monthGot[ym] ?: 0.0) + amt
                }
                val cat = inferExpenseCategory(item.expense.title, item.expense.categoryId)
                val prev = categoryTotals[cat.key]
                categoryTotals[cat.key] = cat to ((prev?.second ?: 0.0) + amt)
            }
            is FriendTransactionItem.GroupExpense -> {
                val amt = if (item.myShare > 0.0) item.myShare else abs(item.myImpact)
                groupVolume += amt
                if (item.myImpact >= 0.0) {
                    totalGave += abs(item.myImpact)
                    if (ym != null) monthGave[ym] = (monthGave[ym] ?: 0.0) + abs(item.myImpact)
                } else {
                    totalGot += abs(item.myImpact)
                    if (ym != null) monthGot[ym] = (monthGot[ym] ?: 0.0) + abs(item.myImpact)
                }
                val prev = categoryTotals[item.category.key]
                categoryTotals[item.category.key] = item.category to ((prev?.second ?: 0.0) + amt)
                val prevG = groupContribMap[item.groupId]
                groupContribMap[item.groupId] = Triple(
                    item.groupName to item.groupIcon,
                    (prevG?.second ?: 0.0) + amt,
                    (prevG?.third ?: 0.0) + item.myImpact,
                )
            }
            is FriendTransactionItem.Payment -> {
                val amt = item.settlement.amount
                settlementCount += 1
                settledTotal += amt
                if (item.isDirect) directVolume += amt else groupVolume += amt
                val netDelta = if (item.iPaidFriend) amt else -amt
                if (item.iPaidFriend) {
                    totalGave += amt
                    if (ym != null) monthGave[ym] = (monthGave[ym] ?: 0.0) + amt
                } else {
                    totalGot += amt
                    if (ym != null) monthGot[ym] = (monthGot[ym] ?: 0.0) + amt
                }
                if (!item.isDirect) {
                    val prevG = groupContribMap[item.groupId]
                    groupContribMap[item.groupId] = Triple(
                        (prevG?.first?.first ?: item.groupName) to (prevG?.first?.second ?: "👥"),
                        (prevG?.second ?: 0.0) + amt,
                        (prevG?.third ?: 0.0) + netDelta,
                    )
                }
            }
        }
    }

    val monthFmt = DateTimeFormatter.ofPattern("MMM", locale)
    val buckets = months.map { ym ->
        FriendMonthlyBucket(
            yearMonth = ym,
            label = ym.format(monthFmt),
            gaveAmount = monthGave[ym] ?: 0.0,
            gotAmount = monthGot[ym] ?: 0.0,
        )
    }

    var runningNet = 0.0
    val balanceTimeline = buckets.map { b ->
        runningNet += (b.gaveAmount - b.gotAmount)
        FriendBalancePoint(label = b.label, cumulativeNet = runningNet)
    }

    val groupContributions = groupContribMap.entries
        .map { (gid, v) ->
            FriendGroupContribution(
                groupId = gid,
                groupName = v.first.first,
                icon = v.first.second,
                volume = v.second,
                net = v.third,
            )
        }
        .sortedByDescending { it.volume }

    val topExpenses = scoped
        .filter { it !is FriendTransactionItem.Payment }
        .sortedByDescending { item ->
            when (item) {
                is FriendTransactionItem.DirectEntry -> item.expense.amount
                is FriendTransactionItem.GroupExpense -> item.expense.amount
                is FriendTransactionItem.Payment -> 0.0
            }
        }
        .take(5)

    val topCats = categoryTotals.values
        .map { FriendCategoryTotal(it.first, it.second) }
        .filter { it.amount > 0.01 }
        .sortedByDescending { it.amount }
        .take(5)

    return FriendAnalyticsSnapshot(
        currency = cleanCur,
        totalGave = totalGave,
        totalGot = totalGot,
        net = totalGave - totalGot,
        directVolume = directVolume,
        groupVolume = groupVolume,
        txCount = scoped.size,
        monthly = buckets,
        categories = topCats,
        balanceTimeline = balanceTimeline,
        groupContributions = groupContributions,
        settlementCount = settlementCount,
        settledTotal = settledTotal,
        topExpenses = topExpenses,
    )
}

fun buildFriendActivityFeed(
    rowsByGroup: Map<String, Pair<GroupSummary, List<ActivityRow>>>,
    friendName: String,
): List<FriendActivityItem> {
    val needle = friendName.trim().lowercase()
    val out = ArrayList<FriendActivityItem>()
    for ((gid, pair) in rowsByGroup) {
        val (group, rows) = pair
        if (group.archived) continue
        val isDirect = group.isDirectGroup()
        val label = if (isDirect) "Direct" else group.name
        for (row in rows) {
            if (!isDirect && needle.isNotBlank()) {
                val matchesName = row.summary.contains(needle, ignoreCase = true)
                val isGroupExpenseEvent = row.entityType == "split_expense" || row.entityType == "settlement" ||
                    row.kind.contains("split_expense") || row.kind.contains("settlement")
                if (!matchesName && !isGroupExpenseEvent) continue
            }
            out += FriendActivityItem(
                id = "$gid-${row.id}",
                summary = row.summary,
                createdAt = row.createdAt,
                sourceLabel = label,
                isDirect = isDirect,
                kind = row.kind,
                groupId = gid,
                entityType = row.entityType,
                entityId = row.entityId,
            )
        }
    }
    return out.sortedByDescending { it.createdAt }
}

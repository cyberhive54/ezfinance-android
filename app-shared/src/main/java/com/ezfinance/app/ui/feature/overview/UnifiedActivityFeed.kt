package com.ezfinance.app.ui.feature.overview

import com.ezfinance.app.data.repository.OverviewSnapshot

/**
 * Filter chips for the unified Home activity stream (DESIGN-RULES v2):
 * All · Expense · Income · Transfer · Borrow/Lend · Split.
 */
enum class ActivityFilter(val key: String, val label: String) {
    ALL("all", "All"),
    EXPENSE("expense", "Expense"),
    INCOME("income", "Income"),
    TRANSFER("transfer", "Transfer"),
    BORROW_LEND("borrow_lend", "Borrow/Lend"),
    SPLIT("split", "Split"),
}

enum class ActivityTone {
    INFLOW,      // Green (colors.success)
    OUTFLOW,     // Neutral primary text (scheme.onSurface) — never red
    UNSETTLED,   // Amber (colors.warning) — unsettled IOU or group share owed
    NEUTRAL,     // Muted/neutral informational activity
}

data class UnifiedFeedEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val filterType: ActivityFilter,
    val amount: Double?,
    val currency: String?,
    val signedPositive: Boolean,
    val tone: ActivityTone,
    val targetRoute: String,
    val sortKey: String,
    val editTransactionId: String? = null,
)

/**
 * Pure mapper combining personal transactions, transfers, borrow/lend contacts,
 * group balances, and shared activity events into one filterable stream. JVM-testable.
 */
fun buildUnifiedFeed(
    snapshot: OverviewSnapshot,
    transactionsRoute: String,
    sharedRoute: String,
): List<UnifiedFeedEntry> {
    val entries = mutableListOf<UnifiedFeedEntry>()

    snapshot.recent.forEach { tx ->
        val isTransfer = tx.isTransfer || tx.direction == "transfer"
        val isIncome = !isTransfer && tx.direction == "in"
        val filter = when {
            isTransfer -> ActivityFilter.TRANSFER
            isIncome -> ActivityFilter.INCOME
            else -> ActivityFilter.EXPENSE
        }
        val tone = when {
            isIncome -> ActivityTone.INFLOW
            else -> ActivityTone.OUTFLOW
        }
        val subtitle = if (isTransfer) {
            val routeLabel = when {
                !tx.accountName.isNullOrBlank() && !tx.peerAccountName.isNullOrBlank() ->
                    "${tx.accountName} → ${tx.peerAccountName}"
                !tx.accountName.isNullOrBlank() -> "${tx.accountName} · Transfer"
                else -> "Wallet transfer"
            }
            "$routeLabel · ${tx.date}"
        } else {
            "${tx.sourceLabel ?: tx.category ?: if (isIncome) "Income" else "Expense"} · ${tx.date}"
        }
        val isPersonalRow = tx.sourceLabel == null
        entries += UnifiedFeedEntry(
            id = "tx_${tx.id}",
            title = tx.description,
            subtitle = subtitle,
            filterType = filter,
            amount = tx.amount,
            currency = tx.currency,
            signedPositive = isIncome,
            tone = tone,
            targetRoute = if (isPersonalRow) transactionsRoute else sharedRoute,
            sortKey = "9_${tx.date}",
            editTransactionId = if (isPersonalRow) tx.id else null,
        )
    }

    snapshot.contacts.forEach { contact ->
        val owedToYou = contact.balance >= 0.0
        entries += UnifiedFeedEntry(
            id = "iou_${contact.id}_${contact.currency}",
            title = contact.name,
            subtitle = if (owedToYou) "Borrow/Lend · Owes you" else "Borrow/Lend · You owe",
            filterType = ActivityFilter.BORROW_LEND,
            amount = kotlin.math.abs(contact.balance),
            currency = contact.currency,
            signedPositive = owedToYou,
            tone = if (owedToYou) ActivityTone.INFLOW else ActivityTone.UNSETTLED,
            targetRoute = sharedRoute,
            sortKey = "5_${contact.name}",
        )
    }

    snapshot.groupNets.forEach { group ->
        val positive = group.amount >= 0.0
        entries += UnifiedFeedEntry(
            id = "grp_${group.groupId}_${group.currency}",
            title = group.name,
            subtitle = if (positive) "Split group · Owed to you" else "Split group · You owe",
            filterType = ActivityFilter.SPLIT,
            amount = kotlin.math.abs(group.amount),
            currency = group.currency,
            signedPositive = positive,
            tone = if (positive) ActivityTone.INFLOW else ActivityTone.UNSETTLED,
            targetRoute = sharedRoute,
            sortKey = "4_${group.name}",
        )
    }

    snapshot.activity.take(4).forEach { act ->
        entries += UnifiedFeedEntry(
            id = "act_${act.id}",
            title = act.summary,
            subtitle = "Shared · ${act.createdAt.take(10)}",
            filterType = ActivityFilter.SPLIT,
            amount = null,
            currency = null,
            signedPositive = true,
            tone = ActivityTone.NEUTRAL,
            targetRoute = sharedRoute,
            sortKey = "3_${act.createdAt}",
        )
    }

    return entries.sortedByDescending { it.sortKey }
}

fun filterUnifiedFeed(entries: List<UnifiedFeedEntry>, filter: ActivityFilter): List<UnifiedFeedEntry> =
    if (filter == ActivityFilter.ALL) entries else entries.filter { it.filterType == filter }

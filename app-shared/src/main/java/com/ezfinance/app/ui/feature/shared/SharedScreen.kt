package com.ezfinance.app.ui.feature.shared

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.sync.LocalSyncStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine

enum class SharedTab(val key: String, val label: String) {
    LEDGER("ledger", "Ledger"),
    GROUPS("groups", "Groups"),
    CONTACTS("contacts", "People"),
    ANALYTICS("analytics", "Analytics"),
    ACTIVITY("activity", "Updates"),
}

private data class PendingReminder(
    val personName: String,
    val groupName: String,
    val formattedAmount: String,
)

/**
 * Shared Hub **Ledger home**. The Ledger is the Splits module home page; Groups,
 * People, Analytics and Updates live on their own sub-pages with the shared
 * sub-page header (back pill + section dropdown) and no dock / app header.
 */
internal fun findMatchingSettleItems(
    clicked: SettleCardItem,
    allItems: List<SettleCardItem>,
): List<SettleCardItem> {
    val clickedId = clicked.otherUserId.trim()
    return allItems.filter { candidate ->
        val candId = candidate.otherUserId.trim()
        if (clickedId.isNotBlank() && candId.isNotBlank()) {
            candId == clickedId
        } else {
            candidate.personName.equals(clicked.personName, ignoreCase = true)
        }
    }
}

internal fun formatSettlePrefillAmount(amount: Double, currency: String): String =
    com.ezfinance.app.domain.CurrencySpec.quantize(amount, currency).toPlainString()

/** Shared refresh signal: debounced repo invalidation + sync completion ticks. */
@Composable
internal fun rememberSharedRefreshSignal(): Int {
    var refreshSignal by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        var first = true
        combine(
            com.ezfinance.app.data.repository.RepoCache.invalidationVersion,
            com.ezfinance.app.data.sync.NostrRelayPool.lastSyncAtMs,
        ) { inv, syncAt -> inv to syncAt }
            .collectLatest {
                if (first) {
                    first = false
                } else {
                    delay(250L)
                    refreshSignal += 1
                }
            }
    }
    return refreshSignal
}

@Composable
fun SharedScreen(
    onOpenGroup: (String) -> Unit = {},
    onOpenNewGroup: () -> Unit = {},
    onOpenAddExpense: (groupId: String) -> Unit = {},
    onOpenAddFriend: () -> Unit = {},
    onOpenJoinGroup: () -> Unit = {},
    onOpenFriend: (contactKey: String) -> Unit = {},
    onOpenSettle: (groupId: String, from: String, to: String, amount: String) -> Unit = { _, _, _, _ -> },
    onOpenSubpage: (SharedTab) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val syncState by LocalSyncStore.state.collectAsState()
    val unreadCount = remember(syncState.seenUpdates) { syncState.seenUpdates.count { !it.read } }
    val refreshSignal = rememberSharedRefreshSignal()

    var loadedGroups by remember { mutableStateOf<List<GroupSummary>>(emptyList()) }

    var showBillToSheet by remember { mutableStateOf(false) }
    var pendingReminder by remember { mutableStateOf<PendingReminder?>(null) }
    var multiGroupSettleOptions by remember { mutableStateOf<List<SettleCardItem>?>(null) }

    Column(modifier.fillMaxSize()) {
        SharedHubOverview(
            refreshSignal = refreshSignal,
            unreadUpdatesCount = unreadCount,
            onGroupsLoaded = { loadedGroups = it },
            onOpenGroup = onOpenGroup,
            onOpenTab = { tab -> if (tab != SharedTab.LEDGER) onOpenSubpage(tab) },
            onAddExpense = { showBillToSheet = true },
            onNewGroup = { _, _ -> onOpenNewGroup() },
            onAddFriend = onOpenAddFriend,
            onJoinGroup = onOpenJoinGroup,
            onRemind = { person, group, amt -> pendingReminder = PendingReminder(person, group, amt) },
            onSettleItem = { clicked, allItems ->
                val matches = findMatchingSettleItems(clicked, allItems)
                if (matches.size > 1) {
                    multiGroupSettleOptions = matches
                } else {
                    onOpenSettle(
                        clicked.groupId,
                        clicked.fromUserId,
                        clicked.toUserId,
                        formatSettlePrefillAmount(clicked.amount, clicked.currency),
                    )
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
    }

    if (showBillToSheet) {
        BillToSheet(
            groups = loadedGroups,
            onDismiss = { showBillToSheet = false },
            onPickGroup = { gid -> onOpenAddExpense(gid) },
            onCreateGroup = { onOpenNewGroup() },
        )
    }

    multiGroupSettleOptions?.let { options ->
        PickGroupToSettleSheet(
            personName = options.firstOrNull()?.personName ?: "Friend",
            options = options,
            onDismiss = { multiGroupSettleOptions = null },
            onPick = { item ->
                multiGroupSettleOptions = null
                onOpenSettle(
                    item.groupId,
                    item.fromUserId,
                    item.toUserId,
                    formatSettlePrefillAmount(item.amount, item.currency),
                )
            },
        )
    }

    pendingReminder?.let { r ->
        SendReminderSheet(
            personName = r.personName,
            groupName = r.groupName,
            amountFormatted = r.formattedAmount,
            onDismiss = { pendingReminder = null },
        )
    }
}

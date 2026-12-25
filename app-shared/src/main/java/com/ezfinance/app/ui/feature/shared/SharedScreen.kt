package com.ezfinance.app.ui.feature.shared

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.ezfinance.app.ui.theme.LocalReduceTransparency
import com.ezfinance.app.ui.common.motionSpec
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
 * Unified Account-Free Shared Hub with **5 tabs**:
 * `Ledger` (hero overview & quick actions), `Groups`, `People`, `Analytics`, `Updates`.
 * Live sync relays & device identity live in App Settings.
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

@Composable
fun SharedScreen(
    analyticsContent: @Composable (onOpenPeopleTab: () -> Unit) -> Unit = { _ -> },
    onOpenGroup: (String) -> Unit = {},
    onOpenNewGroup: () -> Unit = {},
    onOpenAddExpense: (groupId: String) -> Unit = {},
    onOpenAddFriend: () -> Unit = {},
    onOpenJoinGroup: () -> Unit = {},
    onOpenFriend: (contactKey: String) -> Unit = {},
    onOpenSettle: (groupId: String, from: String, to: String, amount: String) -> Unit = { _, _, _, _ -> },
    initialTab: SharedTab = SharedTab.LEDGER,
    requestedTab: SharedTab? = null,
    onRequestedTabConsumed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val spacing = LocalAppSpacing.current
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val reduceMotion = LocalReduceMotion.current
    val reduceTransparency = LocalReduceTransparency.current
    val syncState by LocalSyncStore.state.collectAsState()
    val unreadCount = remember(syncState.seenUpdates) { syncState.seenUpdates.count { !it.read } }

    var activeTab by rememberSaveable { mutableStateOf(requestedTab ?: initialTab) }
    androidx.compose.runtime.LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            activeTab = requestedTab
            onRequestedTabConsumed()
        }
    }
    var loadedGroups by remember { mutableStateOf<List<GroupSummary>>(emptyList()) }
    var refreshSignal by remember { mutableIntStateOf(0) }

    // Observe only atomic repo invalidations and sync completion timestamps (debounced)
    // so visible tabs stay fresh without reload storms during multi-op sync pulls.
    androidx.compose.runtime.LaunchedEffect(Unit) {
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

    var showBillToSheet by remember { mutableStateOf(false) }
    var pendingReminder by remember { mutableStateOf<PendingReminder?>(null) }
    var multiGroupSettleOptions by remember { mutableStateOf<List<SettleCardItem>?>(null) }

    val chromeBg = if (reduceTransparency) scheme.surface else scheme.surface.copy(alpha = 0.88f)

    Column(modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.pageMargin, vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(chromeBg)
                .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                .padding(4.dp),
        ) {
            val tabCount = SharedTab.entries.size
            val tabGap = 2.dp
            val tabWidth = (maxWidth - tabGap * (tabCount - 1)) / tabCount
            val selectedIndex = SharedTab.entries.indexOf(activeTab).coerceAtLeast(0)
            val indicatorX by animateDpAsState(
                targetValue = (tabWidth + tabGap) * selectedIndex,
                animationSpec = motionSpec(reduceMotion),
                label = "shared-tab-indicator",
            )
            Box(
                Modifier
                    .offset(x = indicatorX)
                    .width(tabWidth)
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.accent),
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(tabGap),
            ) {
                SharedTab.entries.forEach { tab ->
                    val isSelected = tab == activeTab
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                        animationSpec = motionSpec(reduceMotion),
                        label = "shared-tab-text",
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .applePressClickable(pressedScale = 0.94f) {
                                activeTab = tab
                            }
                            .testTag("shared_tab_${tab.key}")
                            .semantics { selected = isSelected }
                            .padding(horizontal = 2.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                tab.label,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = textColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                letterSpacing = (-0.1).sp,
                            )
                            if (tab == SharedTab.ACTIVITY && unreadCount > 0 && !isSelected) {
                                Box(
                                    Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(colors.warning),
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedContent(
            targetState = activeTab,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                fadeIn(animationSpec = appleSpringDamped(reduceMotion)) togetherWith
                    fadeOut(animationSpec = appleSpringDamped(reduceMotion))
            },
            label = "shared_tab_content",
        ) { tab ->
            when (tab) {
                SharedTab.LEDGER -> SharedHubOverview(
                    refreshSignal = refreshSignal,
                    onGroupsLoaded = { loadedGroups = it },
                    onOpenGroup = onOpenGroup,
                    onOpenTab = { activeTab = it },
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
                )
                SharedTab.GROUPS -> SharedGroupsTab(
                    refreshSignal = refreshSignal,
                    onOpenGroup = onOpenGroup,
                    onNewGroup = onOpenNewGroup,
                )
                SharedTab.CONTACTS -> SharedPeopleTab(
                    refreshSignal = refreshSignal,
                    onOpenGroup = onOpenGroup,
                    onOpenFriend = onOpenFriend,
                    onAddFriend = onOpenAddFriend,
                    onRemind = { person, group, amt -> pendingReminder = PendingReminder(person, group, amt) },
                )
                SharedTab.ANALYTICS -> analyticsContent { activeTab = SharedTab.CONTACTS }
                SharedTab.ACTIVITY -> SharedUpdatesTab(
                    refreshSignal = refreshSignal,
                    onOpenGroup = onOpenGroup,
                )
            }
        }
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

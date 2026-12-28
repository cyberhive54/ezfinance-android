package com.ezfinance.app.ui.feature.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.isDirectGroup
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.data.sync.NostrRelayPool
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleTnumStyle
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import kotlin.math.abs

data class SettleCardItem(
    val key: String,
    val personName: String,
    val otherUserId: String,
    val fromUserId: String,
    val toUserId: String,
    val groupId: String,
    val groupName: String,
    val currency: String,
    val amount: Double,
    val theyOweYou: Boolean,
)

private data class RecentActivityItem(
    val id: String,
    val title: String,
    val groupId: String,
    val groupName: String,
    val subtitle: String,
    val currency: String,
    val amount: Double,
    val impactAmount: Double, // >0 get back, <0 you owe, 0 settlement/neutral
    val isSettlement: Boolean,
    val date: String,
)

internal data class MonthlyCurrencySummary(
    val currency: String,
    val totalSpend: Double,
    val userShare: Double,
    val userPaid: Double,
) {
    val othersCoveredForYou: Double get() = (userShare - userPaid).coerceAtLeast(0.0)
    val youCoveredForOthers: Double get() = (userPaid - userShare).coerceAtLeast(0.0)
    val shareFraction: Float get() = if (totalSpend > 0.0) (userShare / totalSpend).toFloat().coerceIn(0f, 1f) else 0f
}

internal fun computeExpenseNetImpact(
    expenseAmount: Double,
    payerUserId: String?,
    shares: List<SplitShareRow>,
    expenseId: String,
    currentUserId: String,
): Double {
    val expShares = shares.filter { it.splitExpenseId == expenseId }
    val myShares = expShares.filter { it.userId == currentUserId }
    val myShare = myShares.sumOf { it.shareAmount }
    val hasPaidAmounts = expShares.any { it.paidAmount > 0.0 || (it.paidAmountMinor ?: 0L) > 0L }
    val myPaid = if (hasPaidAmounts) {
        myShares.sumOf { it.paidAmount }
    } else if (payerUserId == currentUserId) {
        expenseAmount
    } else {
        0.0
    }
    return myPaid - myShare
}

internal fun computeMonthlyCurrencySummaries(
    activeGroups: List<GroupSummary>,
    currentUserId: String,
    yearMonthPrefix: String,
    primaryCurrency: String,
): List<MonthlyCurrencySummary> {
    val spendByCur = LinkedHashMap<String, MutableList<Double>>()
    val shareByCur = LinkedHashMap<String, MutableList<Double>>()
    val paidByCur = LinkedHashMap<String, MutableList<Double>>()

    activeGroups.forEach { g ->
        val sharesByExpense = g.shares.groupBy { it.splitExpenseId }
        g.expenses.forEach { e ->
            if (!e.date.startsWith(yearMonthPrefix)) return@forEach
            val cur = e.currency.trim().uppercase().ifBlank { primaryCurrency.uppercase().ifBlank { "INR" } }
            spendByCur.getOrPut(cur) { mutableListOf() }.add(e.amount)

            val expShares = sharesByExpense[e.id].orEmpty()
            val myShares = expShares.filter { it.userId == currentUserId }
            val myShare = myShares.sumOf { it.shareAmount }
            val hasPaidAmounts = expShares.any { it.paidAmount > 0.0 || (it.paidAmountMinor ?: 0L) > 0L }
            val myPaid = if (hasPaidAmounts) {
                myShares.sumOf { it.paidAmount }
            } else if (e.payerUserId == currentUserId) {
                e.amount
            } else {
                0.0
            }
            if (!CurrencySpec.isZero(myShare, cur)) {
                shareByCur.getOrPut(cur) { mutableListOf() }.add(myShare)
            }
            if (!CurrencySpec.isZero(myPaid, cur)) {
                paidByCur.getOrPut(cur) { mutableListOf() }.add(myPaid)
            }
        }
    }

    val primary = primaryCurrency.trim().uppercase()
    val currencies = spendByCur.keys.sortedWith(
        compareBy<String>({ if (primary.isNotBlank() && it == primary) 0 else 1 }, { it }),
    )
    return currencies.map { cur ->
        val spend = spendByCur[cur]?.sum() ?: 0.0
        val share = shareByCur[cur]?.sum() ?: 0.0
        val paid = paidByCur[cur]?.sum() ?: 0.0
        MonthlyCurrencySummary(
            currency = cur,
            totalSpend = CurrencySpec.quantize(spend, cur).toDouble(),
            userShare = CurrencySpec.quantize(share, cur).toDouble(),
            userPaid = CurrencySpec.quantize(paid, cur).toDouble(),
        )
    }
}

/**
 * Shared Hub "Ledger" tab (previously Home) matching the exact reference screenshots:
 * - No greeting, no relay icon, no identity icon (moved to App Settings).
 * - Empty state: "Start your first split" with 4 templates + "I have an invite link or code".
 * - Populated state: Hero card -> 4 quick actions -> Get started (new users) -> conditional
 *   Settle up carousel (full width for 1 card, 1.33 peek for multiple, fixed height) ->
 *   Your groups (max 4 latest) -> Recent activity (max 5 latest) -> This month card.
 */
@Composable
fun SharedHubOverview(
    refreshSignal: Int,
    onGroupsLoaded: (List<GroupSummary>) -> Unit,
    onOpenGroup: (String) -> Unit,
    onOpenTab: (SharedTab) -> Unit,
    onAddExpense: () -> Unit,
    onNewGroup: (emoji: String, type: String) -> Unit,
    onAddFriend: () -> Unit,
    onJoinGroup: () -> Unit,
    onRemind: (personName: String, groupName: String, formattedAmount: String) -> Unit,
    onSettleItem: (SettleCardItem, List<SettleCardItem>) -> Unit = { _, _ -> },
    unreadUpdatesCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val fmt = LocalFormatPreferences.current
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    val syncState by LocalSyncStore.state.collectAsState()
    val currentUserId = remember { OfflineRuntime.activeUserId() }

    var groups by remember { mutableStateOf<List<GroupSummary>>(emptyList()) }
    var groupBudgets by remember { mutableStateOf<Map<String, com.ezfinance.app.data.model.GroupBudgetRow>>(emptyMap()) }
    var recurringBills by remember { mutableStateOf<List<com.ezfinance.app.data.model.RecurringBillRow>>(emptyList()) }
    var activeNudges by remember { mutableStateOf<List<com.ezfinance.app.data.model.SharedNudgeRow>>(emptyList()) }
    var hasSavedFriend by remember { mutableStateOf(false) }
    var savedFriendCount by remember { mutableStateOf(0) }
    var isLoaded by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var localRetry by remember { mutableStateOf(0) }
    var checklistDismissed by remember { mutableStateOf(false) }
    var replyTargetNudge by remember { mutableStateOf<com.ezfinance.app.data.model.SharedNudgeRow?>(null) }

    LaunchedEffect(refreshSignal, localRetry) {
        GroupsRepository().load()
            .onSuccess { loaded ->
                groups = loaded
                loadError = null
                onGroupsLoaded(loaded.filterNot { it.archived || it.isDirectGroup() })
            }
            .onFailure { err ->
                loadError = err.message?.takeIf(String::isNotBlank) ?: "Could not load shared groups right now."
            }
        runCatching {
            val v8 = com.ezfinance.app.data.repository.SharedHubV8Repository
            groupBudgets = v8.listAllGroupBudgets().associateBy { it.groupId }
            recurringBills = v8.listRecurringBills(null)
            activeNudges = v8.listNudges().filter { it.status == "active" }
        }
        val contactRows = runCatching {
            com.ezfinance.app.data.repository.ContactsRepository().load().getOrNull()?.contacts
        }.getOrNull().orEmpty()
        hasSavedFriend = contactRows.isNotEmpty()
        savedFriendCount = contactRows.size
        isLoaded = true
    }

    val activeGroups = remember(groups) { groups.filterNot { it.archived } }
    val visibleGroups = remember(activeGroups) { activeGroups.filterNot { it.isDirectGroup() } }

    // Sort visible groups by latest activity date (hidden 1-on-1 direct groups stay out of the list)
    val latestGroups = remember(visibleGroups) {
        visibleGroups
            .sortedByDescending { g ->
                maxOf(
                    g.expenses.maxOfOrNull { it.date }.orEmpty(),
                    g.settlements.maxOfOrNull { it.date }.orEmpty(),
                )
            }
            .take(4)
    }

    val recoveryState by LocalSyncStore.recoveryState.collectAsState()
    val recoveryContext = androidx.compose.ui.platform.LocalContext.current
    var showConfirmResetStore by remember { mutableStateOf(false) }

    val renderRecoveryDialog: @Composable () -> Unit = {
        if (showConfirmResetStore) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showConfirmResetStore = false },
                title = { Text("Start fresh?") },
                text = {
                    Text("This creates a new sync identity on this phone. Your unreadable file remains backed up safely on disk.")
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { showConfirmResetStore = false }) {
                        Text("Cancel")
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            showConfirmResetStore = false
                            LocalSyncStore.acknowledgeRecoveryAndReset()
                        },
                    ) {
                        Text("Start fresh", color = colors.destructive, fontWeight = FontWeight.Bold)
                    }
                },
            )
        }
    }

    val renderRecoveryBanner: @Composable () -> Unit = {
        if (recoveryState !is LocalSyncStore.StoreRecoveryState.Ok) {
            SyncRecoveryBanner(
                recoveryState = recoveryState,
                onRetry = { LocalSyncStore.retryLoad(recoveryContext.applicationContext) },
                onStartFresh = { showConfirmResetStore = true },
            )
        }
    }

    // Error state on initial load (do not disguise failures as first-run empty state!)
    if (isLoaded && loadError != null && activeGroups.isEmpty()) {
        Column(
            modifier = modifier.fillMaxSize().padding(horizontal = spacing.pageMargin, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            renderRecoveryBanner()
            EZErrorState(
                message = loadError!!,
                onRetry = { localRetry += 1 },
            )
        }
        renderRecoveryDialog()
        return
    }

    // Empty / first-run start state matching Screenshot_20261219_221300_92dff653.jpg
    if (isLoaded && activeGroups.isEmpty()) {
        Column(modifier = modifier.fillMaxSize()) {
            if (recoveryState !is LocalSyncStore.StoreRecoveryState.Ok) {
                Box(Modifier.padding(horizontal = spacing.pageMargin, vertical = 10.dp)) {
                    renderRecoveryBanner()
                }
            }
            StartYourFirstSplitView(
                onSplitWithFriend = { onNewGroup("🧾", "Bill") },
                onPlanTrip = { onNewGroup("🏖️", "Trip") },
                onShareFlat = { onNewGroup("🏠", "Home") },
                onSomethingElse = { onNewGroup("✨", "Other") },
                onJoinWithCode = if (PlatformRuntime.isOnlineAvailable()) onJoinGroup else null,
                modifier = Modifier.weight(1f),
            )
        }
        renderRecoveryDialog()
        return
    }

    val primaryCurrency = remember(activeGroups, fmt.defaultCurrency) {
        activeGroups.firstOrNull()?.currency ?: fmt.defaultCurrency
    }
    val overallNetByCurrency = remember(activeGroups) {
        sumByCurrencyExact(activeGroups.flatMap { g -> g.myNetByCurrency.entries.map { it.key to it.value } })
    }
    val nonZeroOverallNets = remember(overallNetByCurrency, primaryCurrency) {
        nonZeroCurrencyBalances(overallNetByCurrency, primaryCurrency)
    }
    val allMemberNames = remember(activeGroups, syncState.identity.displayName) {
        activeGroups.flatMap { g -> g.members.mapNotNull { it.displayName.takeIf(String::isNotBlank) } }
            .distinct()
            .ifEmpty { listOf(syncState.identity.displayName.ifBlank { "You" }) }
    }

    // ALL pending settlements across groups (both owes-you AND you-owe)
    val settleItems = remember(activeGroups, currentUserId) {
        activeGroups.flatMap { g ->
            g.suggestions.mapNotNull { d ->
                val fromMe = d.fromUserId == currentUserId
                val toMe = d.toUserId == currentUserId
                if (!fromMe && !toMe) return@mapNotNull null
                val otherId = if (fromMe) d.toUserId else d.fromUserId
                val otherName = g.members.firstOrNull { it.userId == otherId || it.id == otherId }
                    ?.displayName?.takeIf(String::isNotBlank)
                    ?: "Member ${otherId.take(4)}"
                SettleCardItem(
                    key = "${g.id}-${d.fromUserId}-${d.toUserId}-${d.currency}",
                    personName = otherName,
                    otherUserId = otherId,
                    fromUserId = d.fromUserId,
                    toUserId = d.toUserId,
                    groupId = g.id,
                    groupName = if (g.isDirectGroup()) "Direct 1-on-1" else g.name,
                    currency = d.currency,
                    amount = d.amount,
                    theyOweYou = toMe,
                )
            }
        }
    }

    // Max 5 latest activity rows across groups and people
    val recentItems = remember(activeGroups, currentUserId) {
        activeGroups.flatMap { g ->
            val memberNames = g.members.associate { (it.userId ?: it.id) to it.displayName }
            val expItems = g.expenses.map { e ->
                val payerName = when {
                    e.payerUserId == currentUserId -> "You"
                    e.payerUserId != null -> memberNames[e.payerUserId] ?: "Someone"
                    else -> "Group"
                }
                val impact = computeExpenseNetImpact(
                    expenseAmount = e.amount,
                    payerUserId = e.payerUserId,
                    shares = g.shares,
                    expenseId = e.id,
                    currentUserId = currentUserId,
                )
                RecentActivityItem(
                    id = "e-${e.id}",
                    title = e.title.ifBlank { "Shared expense" },
                    groupId = g.id,
                    groupName = g.name,
                    subtitle = "${g.name} • $payerName paid ${sharedMoney(e.currency, e.amount)}",
                    currency = e.currency,
                    amount = e.amount,
                    impactAmount = impact,
                    isSettlement = false,
                    date = e.date,
                )
            }
            val payItems = g.settlements.map { s ->
                val fromName = if (s.fromUserId == currentUserId) "You" else memberNames[s.fromUserId] ?: "Member"
                val toName = if (s.toUserId == currentUserId) "you" else memberNames[s.toUserId] ?: "member"
                RecentActivityItem(
                    id = "s-${s.id}",
                    title = "$fromName paid $toName",
                    groupId = g.id,
                    groupName = g.name,
                    subtitle = "${g.name} • Settlement",
                    currency = s.currency,
                    amount = s.amount,
                    impactAmount = 0.0,
                    isSettlement = true,
                    date = s.date,
                )
            }
            expItems + payItems
        }.sortedByDescending { it.date }.take(5)
    }

    val monthlySummaries = remember(activeGroups, currentUserId, primaryCurrency) {
        val ym = LocalDate.now().toString().take(7)
        computeMonthlyCurrencySummaries(activeGroups, currentUserId, ym, primaryCurrency)
    }

    val prevMonthSummaries = remember(activeGroups, currentUserId, primaryCurrency) {
        val ym = LocalDate.now().minusMonths(1).toString().take(7)
        computeMonthlyCurrencySummaries(activeGroups, currentUserId, ym, primaryCurrency)
    }

    // R14 6-step onboarding checklist
    val stepCreateGroup = activeGroups.isNotEmpty()
    val stepAddFriend = hasSavedFriend
    val stepAddExpense = activeGroups.any { it.expenses.isNotEmpty() }
    val stepUnevenSplit = activeGroups.any { g -> g.expenses.any { !it.splitRule.equals("equal", ignoreCase = true) } }
    val stepSettled = activeGroups.any { it.settlements.isNotEmpty() }
    val stepSetBudget = groupBudgets.values.any { it.enabled && (it.groupCapMinor ?: 0L) > 0L }
    val completedSteps = listOf(stepCreateGroup, stepAddFriend, stepAddExpense, stepUnevenSplit, stepSettled, stepSetBudget).count { it }

    val budgetRows = remember(visibleGroups, groupBudgets) {
        visibleGroups.mapNotNull { g ->
            val b = groupBudgets[g.id] ?: return@mapNotNull null
            if (!b.enabled || (b.groupCapMinor ?: 0L) <= 0L) return@mapNotNull null
            val status = com.ezfinance.app.domain.SharedHubLogic.computeGroupBudgetStatus(b, g.expenses, g.shares, g.startDate, g.endDate)
            Triple(g, b, status)
        }.sortedByDescending { it.third.progress }
    }

    val upcomingItems = remember(visibleGroups, recurringBills) {
        val today = LocalDate.now()
        val horizon = today.plusDays(7)
        val list = mutableListOf<Triple<LocalDate, String, Pair<String, String>>>()
        visibleGroups.forEach { g ->
            val settleDue = com.ezfinance.app.domain.SharedHubLogic.computeNextSettleDueDate(
                scheduleKey = g.settleSchedule,
                dayOfMonth = g.settleDayOfMonth,
                groupEndDateIso = g.endDate,
                explicitDueDateIso = g.settleNextDueDate,
                today = today,
            )
            if (settleDue != null && !settleDue.isAfter(horizon)) {
                val tag = if (settleDue.isBefore(today)) "Overdue" else if (settleDue.isEqual(today)) "Today" else settleDue.toString()
                list += Triple(settleDue, g.id, "Settle up · ${g.name}" to tag)
            }
        }
        recurringBills.filter { it.active }.forEach { bill ->
            val due = runCatching { LocalDate.parse(bill.nextDueDate.take(10)) }.getOrNull() ?: return@forEach
            val g = visibleGroups.firstOrNull { it.id == bill.groupId } ?: return@forEach
            val end = g.endDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
            if (end != null && due.isAfter(end)) return@forEach
            if (!due.isAfter(horizon)) {
                val tag = if (due.isBefore(today)) "Overdue" else if (due.isEqual(today)) "Today" else due.toString()
                list += Triple(due, g.id, "${bill.title} · ${g.name}" to tag)
            }
        }
        list.sortedBy { it.first }
    }

    val uiScope = androidx.compose.runtime.rememberCoroutineScope()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(horizontal = spacing.pageMargin, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (recoveryState !is LocalSyncStore.StoreRecoveryState.Ok) {
            item(key = "sync_recovery_banner") {
                renderRecoveryBanner()
            }
        }
        if (loadError != null) {
            item(key = "overview_error_banner") {
                EZErrorState(
                    message = loadError!!,
                    onRetry = { localRetry += 1 },
                )
            }
        }
        // 1. Hero balance card right below the 4-tab subtopnavbar (per-currency without mixing)
        item(key = "hero") {
            val primaryPair = nonZeroOverallNets.firstOrNull()
            val heroTint = when {
                primaryPair == null -> colors.success
                primaryPair.second > 0 -> colors.success
                else -> colors.warning
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                heroTint.copy(alpha = 0.24f),
                                heroTint.copy(alpha = 0.12f),
                                scheme.surface,
                            ),
                        ),
                    )
                    .border(1.dp, heroTint.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 18.dp, vertical = 18.dp),
            ) {
                Text(
                    text = when {
                        primaryPair == null -> "All settled up"
                        primaryPair.second > 0 -> "Overall, you get back"
                        else -> "Overall, you owe"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface.copy(alpha = 0.78f),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (primaryPair == null) {
                        sharedMoney(primaryCurrency, 0.0)
                    } else {
                        sharedMoney(primaryPair.first, abs(primaryPair.second))
                    },
                    style = MaterialTheme.typography.displaySmall.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                    color = heroTint,
                    letterSpacing = (-0.8).sp,
                )
                if (nonZeroOverallNets.size > 1) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        nonZeroOverallNets.drop(1).forEach { (cur, amt) ->
                            val chipTint = if (amt > 0) colors.success else colors.warning
                            val sign = if (amt > 0) "+" else "−"
                            Text(
                                text = "$sign${sharedMoney(cur, abs(amt))}",
                                style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = chipTint,
                                modifier = Modifier
                                    .clip(Capsule())
                                    .background(chipTint.copy(alpha = 0.16f))
                                    .border(0.75.dp, chipTint.copy(alpha = 0.3f), Capsule())
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(scheme.onSurface.copy(alpha = 0.09f)),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        Modifier
                            .applePressClickable { onOpenTab(SharedTab.GROUPS) }
                            .testTag("shared_hero_groups")
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AvatarStackRow(names = allMemberNames, ringColor = scheme.surface)
                        Text(
                            text = "Across ${visibleGroups.size} ${if (visibleGroups.size == 1) "group" else "groups"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurface.copy(alpha = 0.8f),
                        )
                        Icon(
                            SharedIcons.ChevronRight,
                            contentDescription = null,
                            tint = scheme.onSurface.copy(alpha = 0.8f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Row(
                        Modifier
                            .applePressClickable { onOpenTab(SharedTab.CONTACTS) }
                            .testTag("shared_hero_breakdown")
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            "Breakdown",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        Icon(SharedIcons.ChevronRight, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // 2. 4 Quick Action circles matching screenshot icons & destinations
        item(key = "quick_actions") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                QuickActionCircle(
                    icon = SharedIcons.Add,
                    label = "Add expense",
                    tint = scheme.onPrimary,
                    containerColor = colors.success,
                    testTag = "shared_qa_add_expense",
                    onClick = onAddExpense,
                )
                QuickActionCircle(
                    icon = SharedIcons.FolderPlus,
                    label = "New group",
                    tint = colors.warning,
                    containerColor = colors.warning.copy(alpha = 0.16f),
                    testTag = "shared_qa_new_group",
                    onClick = { onNewGroup("🏖️", "Trip") },
                )
                QuickActionCircle(
                    icon = SharedIcons.PersonPlus,
                    label = "Add friend",
                    tint = colors.chartSecondary,
                    containerColor = colors.chartSecondary.copy(alpha = 0.16f),
                    testTag = "shared_qa_add_friend",
                    onClick = onAddFriend,
                )
                QuickActionCircle(
                    icon = SharedIcons.Bell,
                    label = "Updates",
                    tint = colors.accent,
                    containerColor = colors.accentSoft,
                    testTag = "shared_qa_updates",
                    badgeCount = unreadUpdatesCount,
                    onClick = { onOpenTab(SharedTab.ACTIVITY) },
                )
            }
        }

        // 3. Get started checklist (R14: 6 steps, disappears when all done)
        if (!checklistDismissed && completedSteps < 6) {
            item(key = "checklist") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Get started", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "$completedSteps of 6",
                                    style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                                    color = scheme.onSurfaceVariant,
                                )
                                IconButton(
                                    onClick = { checklistDismissed = true },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss checklist", modifier = Modifier.size(16.dp), tint = scheme.onSurfaceVariant)
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { completedSteps / 6f },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(Capsule()),
                            color = colors.success,
                            trackColor = scheme.surfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        ChecklistRow("Create a group", stepCreateGroup) { onNewGroup("🏖️", "Trip") }
                        ChecklistRow("Add a friend", stepAddFriend) { onAddFriend() }
                        ChecklistRow("Add an expense", stepAddExpense) { onAddExpense() }
                        ChecklistRow("Split one unevenly (shares, % or exact)", stepUnevenSplit) {
                            activeGroups.firstOrNull()?.let { onOpenGroup(it.id) } ?: onAddExpense()
                        }
                        ChecklistRow("Settle up", stepSettled) {
                            settleItems.firstOrNull()?.let { onOpenGroup(it.groupId) } ?: onOpenTab(SharedTab.GROUPS)
                        }
                        ChecklistRow("Set a budget", stepSetBudget) {
                            visibleGroups.firstOrNull()?.let { onOpenGroup(it.id) } ?: onOpenTab(SharedTab.GROUPS)
                        }
                    }
                }
            }
        }

        // 3b. Nudges card (inline actions: Pay / Snooze 24h / Reply canned)
        if (activeNudges.isNotEmpty()) {
            item(key = "nudges_card") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Nudges", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        activeNudges.take(3).forEachIndexed { idx, n ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    com.ezfinance.app.data.model.NudgeType.fromKey(n.nudgeType).label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.warning,
                                )
                                Text(n.message, style = MaterialTheme.typography.bodySmall, color = scheme.onSurface)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        val match = n.groupId?.let { gid -> settleItems.firstOrNull { it.groupId == gid } } ?: settleItems.firstOrNull()
                                        if (match != null) onSettleItem(match, settleItems)
                                        else n.groupId?.let(onOpenGroup)
                                    }) {
                                        Text("Pay", color = colors.success, fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(onClick = {
                                        uiScope.launch {
                                            val until = System.currentTimeMillis() + 24L * 3600_000L
                                            com.ezfinance.app.data.repository.SharedHubV8Repository.updateNudgeStatus(n.id, "snoozed", snoozedUntilMs = until)
                                            activeNudges = activeNudges.filterNot { it.id == n.id }
                                        }
                                    }) {
                                        Text("Snooze 24h", color = scheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { replyTargetNudge = n }) {
                                        Text("Reply", color = colors.accent)
                                    }
                                }
                            }
                            if (idx < activeNudges.take(3).lastIndex) AppleHairlineDivider()
                        }
                    }
                }
            }
        }

        // 3c. Budget summary card (overall ring + top 3 nearest cap)
        if (budgetRows.isNotEmpty()) {
            item(key = "budget_summary_card") {
                val totalSpent = budgetRows.sumOf { it.third.spentMinor }
                val totalCap = budgetRows.sumOf { it.third.effectiveCapMinor }.coerceAtLeast(1L)
                val overallProgress = (totalSpent.toFloat() / totalCap.toFloat()).coerceIn(0f, 1f)
                val ringTint = when {
                    overallProgress >= 0.9f -> colors.destructive
                    overallProgress >= 0.7f -> colors.warning
                    else -> colors.success
                }
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    progress = { overallProgress },
                                    color = ringTint,
                                    trackColor = scheme.surfaceVariant,
                                    strokeWidth = 4.dp,
                                    modifier = Modifier.size(44.dp),
                                )
                                Text("${(overallProgress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("Budget summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Top groups nearest their cap", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                            }
                        }
                        budgetRows.take(3).forEachIndexed { idx, (g, b, st) ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .applePressClickable { onOpenGroup(g.id) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(g.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                Text(
                                    "${st.pct}% · ${sharedMoney(b.baseCurrency, com.ezfinance.app.domain.CurrencySpec.fromMinorUnitsDouble(st.spentMinor, b.baseCurrency))}",
                                    style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                    color = if (st.pct >= 90) colors.destructive else if (st.pct >= 70) colors.warning else colors.success,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (idx < budgetRows.take(3).lastIndex) AppleHairlineDivider()
                        }
                    }
                }
            }
        }

        // 3d. Upcoming reminders (next 7 days recurring bills & settle-up due dates, overdue on top)
        if (upcomingItems.isNotEmpty()) {
            item(key = "upcoming_reminders_card") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Upcoming reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        upcomingItems.take(5).forEachIndexed { idx, (_, gid, pair) ->
                            val (title, badge) = pair
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .applePressClickable { onOpenGroup(gid) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (badge == "Overdue") colors.destructive else if (badge == "Today") colors.warning else scheme.onSurfaceVariant,
                                )
                            }
                            if (idx < upcomingItems.take(5).lastIndex) AppleHairlineDivider()
                        }
                    }
                }
            }
        }

        // 4. Conditional Settle up section (hidden completely if zero pending settlements!)
        if (settleItems.isNotEmpty()) {
            item(key = "settle_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Settle up", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${settleItems.size} pending",
                            style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val gap = 10.dp
                        val cardWidth = if (settleItems.size == 1) {
                            maxWidth
                        } else {
                            // Fit 1 full card + ~33% peek of the second card
                            (maxWidth - gap) / 1.33f
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            items(settleItems, key = { it.key }) { item ->
                                SettleUpCard(
                                    item = item,
                                    modifier = Modifier
                                        .width(cardWidth)
                                        .height(148.dp),
                                    onOpenGroup = { onSettleItem(item, settleItems) },
                                    onRemind = {
                                        onRemind(item.personName, item.groupName, sharedMoney(item.currency, item.amount))
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Your groups section (max 4, latest activity)
        item(key = "groups_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Your groups", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { onOpenTab(SharedTab.GROUPS) }) { Text("See all") }
                }
                AppleGroupedCard {
                    Column {
                        latestGroups.forEachIndexed { idx, g ->
                            val groupBalances = nonZeroCurrencyBalances(g.myNetByCurrency, g.currency)
                            val latestExp = g.expenses.maxByOrNull { it.date }
                            val subText = if (latestExp != null) {
                                "${g.members.size.coerceAtLeast(1)} members • ${latestExp.title}"
                            } else {
                                "${g.members.size.coerceAtLeast(1)} members • No expenses yet"
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .applePressClickable { onOpenGroup(g.id) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(colors.accentSoft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(g.icon?.takeIf { it.isNotBlank() } ?: "👥", fontSize = 21.sp)
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(g.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(subText, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (groupBalances.isEmpty()) {
                                    Text(
                                        "✓ settled up",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.success,
                                        modifier = Modifier
                                            .clip(Capsule())
                                            .background(colors.success.copy(alpha = 0.14f))
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                } else {
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        val (firstCur, firstAmt) = groupBalances.first()
                                        Text(
                                            if (firstAmt > 0) "You get back" else "You owe",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (firstAmt > 0) colors.success else colors.warning,
                                        )
                                        Text(
                                            sharedMoney(firstCur, abs(firstAmt)),
                                            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                            fontWeight = FontWeight.Bold,
                                            color = if (firstAmt > 0) colors.success else colors.warning,
                                        )
                                        groupBalances.drop(1).forEach { (extraCur, extraAmt) ->
                                            val sign = if (extraAmt > 0) "+" else "−"
                                            Text(
                                                "$sign${sharedMoney(extraCur, abs(extraAmt))}",
                                                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (extraAmt > 0) colors.success else colors.warning,
                                            )
                                        }
                                    }
                                }
                            }
                            if (idx < latestGroups.lastIndex) AppleHairlineDivider()
                        }
                    }
                }
            }
        }

        // 6. Recent activity section (max 5 latest rows across groups & people)
        if (recentItems.isNotEmpty()) {
            item(key = "recent_activity") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Recent activity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { onOpenTab(SharedTab.ACTIVITY) }) { Text("Updates") }
                    }
                    AppleGroupedCard {
                        Column {
                            recentItems.forEachIndexed { idx, act ->
                                val tint = when {
                                    act.isSettlement -> colors.success
                                    act.impactAmount > 0.01 -> colors.success
                                    act.impactAmount < -0.01 -> colors.warning
                                    else -> colors.accentStrong
                                }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .applePressClickable { onOpenGroup(act.groupId) }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(tint.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (act.isSettlement) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
                                        } else {
                                            Text(
                                                act.title.firstOrNull()?.uppercaseChar()?.toString() ?: "₹",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = tint,
                                            )
                                        }
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(act.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(act.subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        when {
                                            act.isSettlement -> {
                                                Text("Settled", style = MaterialTheme.typography.labelSmall, color = colors.success)
                                                Text(sharedMoney(act.currency, act.amount), style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle), fontWeight = FontWeight.Bold, color = colors.success)
                                            }
                                            act.impactAmount > 0.01 -> {
                                                Text("You get back", style = MaterialTheme.typography.labelSmall, color = colors.success)
                                                Text(sharedMoney(act.currency, act.impactAmount), style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle), fontWeight = FontWeight.Bold, color = colors.success)
                                            }
                                            act.impactAmount < -0.01 -> {
                                                Text("You owe", style = MaterialTheme.typography.labelSmall, color = colors.warning)
                                                Text(sharedMoney(act.currency, abs(act.impactAmount)), style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle), fontWeight = FontWeight.Bold, color = colors.warning)
                                            }
                                            else -> {
                                                Text(sharedMoney(act.currency, act.amount), style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle), fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                                if (idx < recentItems.lastIndex) AppleHairlineDivider()
                            }
                        }
                    }
                }
            }
        }

        // 6b. Shared hub links (Groups / People / Analytics / Updates sub-pages)
        item(key = "shared_hub") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Shared hub", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                AppleGroupedCard {
                    Column {
                        SharedHubLinkRow(
                            icon = SharedIcons.Users,
                            title = "People",
                            subtitle = if (savedFriendCount > 0) {
                                "$savedFriendCount friend${if (savedFriendCount == 1) "" else "s"} · 1-on-1 balances"
                            } else {
                                "1-on-1 balances & shared groups"
                            },
                            testTag = "shared_hub_people",
                            onClick = { onOpenTab(SharedTab.CONTACTS) },
                        )
                        AppleHairlineDivider()
                        SharedHubLinkRow(
                            icon = SharedIcons.BarChart,
                            title = "Analytics",
                            subtitle = "Spending, categories & trends",
                            testTag = "shared_hub_analytics",
                            onClick = { onOpenTab(SharedTab.ANALYTICS) },
                        )
                        AppleHairlineDivider()
                        SharedHubLinkRow(
                            icon = SharedIcons.Bell,
                            title = "Updates",
                            subtitle = if (unreadUpdatesCount > 0) "$unreadUpdatesCount new · group activity" else "Group activity",
                            badgeText = if (unreadUpdatesCount > 0) "$unreadUpdatesCount new" else null,
                            testTag = "shared_hub_updates",
                            onClick = { onOpenTab(SharedTab.ACTIVITY) },
                        )
                    }
                }
            }
        }

        // 7. This month summary card (per-currency without mixing, real payer coverage)
        item(key = "this_month") {
            val locale = LocalLocale.current.platformLocale
            val monthName = LocalDate.now().month.getDisplayName(TextStyle.FULL, locale)
            val rowsToRender = monthlySummaries.ifEmpty {
                listOf(MonthlyCurrencySummary(primaryCurrency, 0.0, 0.0, 0.0))
            }
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(colors.accentSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(SharedIcons.BarChart, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(18.dp))
                            }
                            Text("This month", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            monthName,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.clip(Capsule()).background(scheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    rowsToRender.forEachIndexed { idx, summary ->
                        if (idx > 0) AppleHairlineDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text(
                                        if (rowsToRender.size > 1) "Total spend (${summary.currency})" else "Total group spend",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                    Text(
                                        sharedMoney(summary.currency, summary.totalSpend),
                                        style = MaterialTheme.typography.titleLarge.merge(AppleTnumStyle),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Your net share", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                    Text(
                                        sharedMoney(summary.currency, summary.userShare),
                                        style = MaterialTheme.typography.titleLarge.merge(AppleTnumStyle),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            if (summary.totalSpend > 0.0) {
                                val coverageText = when {
                                    !CurrencySpec.isZero(summary.youCoveredForOthers, summary.currency) ->
                                        "You covered ${sharedMoney(summary.currency, summary.youCoveredForOthers)} for others"
                                    !CurrencySpec.isZero(summary.othersCoveredForYou, summary.currency) ->
                                        "${sharedMoney(summary.currency, summary.othersCoveredForYou)} covered by others"
                                    else -> "Even split this month"
                                }
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(scheme.surfaceVariant.copy(alpha = 0.55f))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            coverageText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.success,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            "${(summary.shareFraction * 100).toInt()}% yours",
                                            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { summary.shareFraction },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(Capsule()),
                                        color = colors.success,
                                        trackColor = scheme.outlineVariant.copy(alpha = 0.4f),
                                    )
                                }
                            }
                        val prev = prevMonthSummaries.firstOrNull { it.currency.equals(summary.currency, ignoreCase = true) }
                        val curReceived = activeGroups.flatMap { it.settlements }.filter {
                            it.deletedAt == null &&
                                it.currency.equals(summary.currency, ignoreCase = true) &&
                                it.date.startsWith(LocalDate.now().toString().take(7)) &&
                                it.toUserId == currentUserId
                        }.sumOf { it.amount }
                        val netDeltaVsLast = summary.userShare - (prev?.userShare ?: 0.0)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "Received: ${sharedMoney(summary.currency, curReceived)}",
                                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                color = colors.success,
                            )
                            Text(
                                "vs last month: ${if (netDeltaVsLast >= 0) "+" else "−"}${sharedMoney(summary.currency, abs(netDeltaVsLast))}",
                                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                color = if (netDeltaVsLast <= 0) colors.success else colors.warning,
                            )
                        }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(92.dp)) }
    }

    replyTargetNudge?.let { nudge ->
        val canned = listOf("On it!", "Paid already", "Will settle tomorrow", "Let's review this bill")
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { replyTargetNudge = null },
            title = { Text("Quick reply") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    canned.forEach { msg ->
                        androidx.compose.material3.TextButton(
                            onClick = {
                                uiScope.launch {
                                    com.ezfinance.app.data.repository.SharedHubV8Repository.updateNudgeStatus(nudge.id, "replied", cannedReply = msg)
                                    activeNudges = activeNudges.filterNot { it.id == nudge.id }
                                    replyTargetNudge = null
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(msg, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { replyTargetNudge = null }) { Text("Cancel") }
            },
        )
    }

    renderRecoveryDialog()
}

@Composable
private fun SyncRecoveryBanner(
    recoveryState: LocalSyncStore.StoreRecoveryState,
    onRetry: () -> Unit,
    onStartFresh: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val msg = when (recoveryState) {
        is LocalSyncStore.StoreRecoveryState.CorruptedQuarantined ->
            "Online sync data could not be read. Your old file was safely backed up — retry before starting fresh."
        is LocalSyncStore.StoreRecoveryState.WriteError ->
            "Could not save online sync changes: ${recoveryState.message}"
        LocalSyncStore.StoreRecoveryState.Ok -> ""
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.warning.copy(alpha = 0.14f))
            .border(1.dp, colors.warning.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = msg,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Retry",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.accent,
                modifier = Modifier
                    .applePressClickable(onClick = onRetry)
                    .padding(vertical = 4.dp, horizontal = 4.dp)
                    .testTag("sync_recovery_retry"),
            )
            if (recoveryState is LocalSyncStore.StoreRecoveryState.CorruptedQuarantined) {
                Text(
                    text = "Start fresh",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.destructive,
                    modifier = Modifier
                        .applePressClickable(onClick = onStartFresh)
                        .padding(vertical = 4.dp, horizontal = 4.dp)
                        .testTag("sync_recovery_reset"),
                )
            }
        }
    }
}

@Composable
private fun SettleUpCard(
    item: SettleCardItem,
    modifier: Modifier,
    onOpenGroup: () -> Unit,
    onRemind: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val accent = if (item.theyOweYou) colors.success else colors.warning

    Column(
        modifier
            .applePressClickable(onClick = onOpenGroup)
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surface)
            .border(0.75.dp, scheme.outlineVariant, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    item.personName.firstOrNull()?.uppercase() ?: "?",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    item.personName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.groupName,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (item.theyOweYou) "Owes you" else "You owe",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    sharedMoney(item.currency, item.amount),
                    style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.theyOweYou) {
                Row(
                    Modifier
                        .applePressClickable(onClick = onRemind)
                        .clip(Capsule())
                        .background(colors.success.copy(alpha = 0.15f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(SharedIcons.Bell, contentDescription = "Remind", tint = colors.success, modifier = Modifier.size(14.dp))
                    Text("Remind", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = colors.success)
                }
            } else {
                Row(
                    Modifier
                        .applePressClickable(onClick = onOpenGroup)
                        .clip(Capsule())
                        .background(colors.warning.copy(alpha = 0.16f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Settle", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = colors.warning)
                }
            }
        }
    }
}

@Composable
private fun SharedHubLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
    badgeText: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .applePressClickable(onClick = onClick)
            .testTag(testTag)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(19.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (badgeText != null) {
            Text(
                badgeText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.accentStrong,
                modifier = Modifier
                    .clip(Capsule())
                    .background(colors.accentSoft)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Icon(SharedIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun ChecklistRow(label: String, done: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .applePressClickable(enabled = !done, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (done) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "Done",
                tint = colors.success,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Box(
                Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, scheme.outline, CircleShape),
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
            color = if (done) scheme.onSurfaceVariant else scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (!done) {
            Icon(SharedIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * Empty / first-run start state matching Screenshot_20261219_221300_92dff653.jpg.
 */
@Composable
private fun StartYourFirstSplitView(
    onSplitWithFriend: () -> Unit,
    onPlanTrip: () -> Unit,
    onShareFlat: () -> Unit,
    onSomethingElse: () -> Unit,
    onJoinWithCode: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = spacing.pageMargin, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Start your first split",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
            Text(
                "Takes about 20 seconds. Then invite your friends with one link.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }

        AppleGroupedCard {
            Column {
                StartOptionRow(
                    title = "Split a bill with a friend",
                    subtitle = "One bill, one person. Fastest way to start.",
                    tileBg = colors.success.copy(alpha = 0.16f),
                    icon = { Icon(SharedIcons.Receipt, contentDescription = null, tint = colors.success, modifier = Modifier.size(22.dp)) },
                    testTag = "start_split_friend",
                    onClick = onSplitWithFriend,
                )
                AppleHairlineDivider()
                StartOptionRow(
                    title = "Plan a trip",
                    subtitle = "Track who paid what for the whole trip.",
                    tileBg = colors.accentSoft,
                    icon = { Text("🏖️", fontSize = 21.sp) },
                    testTag = "start_plan_trip",
                    onClick = onPlanTrip,
                )
                AppleHairlineDivider()
                StartOptionRow(
                    title = "Share a flat",
                    subtitle = "Rent, groceries and bills with flatmates.",
                    tileBg = colors.warning.copy(alpha = 0.16f),
                    icon = { Text("🏠", fontSize = 21.sp) },
                    testTag = "start_share_flat",
                    onClick = onShareFlat,
                )
                AppleHairlineDivider()
                StartOptionRow(
                    title = "Something else",
                    subtitle = "Couple, office lunch, a party…",
                    tileBg = colors.chartSecondary.copy(alpha = 0.16f),
                    icon = { Text("✨", fontSize = 21.sp) },
                    testTag = "start_something_else",
                    onClick = onSomethingElse,
                )
            }
        }

        onJoinWithCode?.let { join ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .applePressClickable(onClick = join)
                    .testTag("start_have_invite_link")
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.surface)
                    .border(0.75.dp, scheme.outlineVariant, RoundedCornerShape(16.dp))
                    .padding(vertical = 15.dp, horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(SharedIcons.Link, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "I have an invite link or code",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.success,
                )
            }
        }
    }
}

@Composable
private fun StartOptionRow(
    title: String,
    subtitle: String,
    tileBg: Color,
    icon: @Composable () -> Unit,
    testTag: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .applePressClickable(onClick = onClick)
            .testTag(testTag)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(tileBg),
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Icon(SharedIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

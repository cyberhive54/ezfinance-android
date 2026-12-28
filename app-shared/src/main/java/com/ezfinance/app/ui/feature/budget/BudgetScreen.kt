package com.ezfinance.app.ui.feature.budget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.BudgetHistoryStatus
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.BudgetSnapshot
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.budgetHistoryGroups
import com.ezfinance.app.data.repository.budgetHistoryStatusOf
import com.ezfinance.app.data.repository.budgetScopeMarkers
import com.ezfinance.app.data.repository.groupBudgets
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleProgressBar
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.ClockIcon
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.HubPillFab
import com.ezfinance.app.ui.common.LayersIcon
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.MultiCurrencySummaryRow
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.TagIcon
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.feature.plan.LocalPlanChrome
import com.ezfinance.app.ui.feature.plan.PlanContextLink
import com.ezfinance.app.ui.feature.plan.PlanPage
import com.ezfinance.app.ui.feature.plan.PlanPillRow
import com.ezfinance.app.ui.feature.plan.PlanSubpageError
import com.ezfinance.app.ui.feature.plan.PlanSubpageSkeleton
import com.ezfinance.app.ui.feature.pro.CapGateDialogHost
import com.ezfinance.app.ui.feature.pro.CapGateState
import com.ezfinance.app.ui.feature.pro.CapReadOnlyPill
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.readOnlyCapIds
import com.ezfinance.app.ui.feature.pro.rememberCapGateState
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import kotlin.math.roundToInt

@Composable
private fun BudgetHeroBand(
    kpis: BudgetKpis,
    historyCount: Int,
    onOpenHistory: () -> Unit,
) {
    val colors = LocalAppColors.current
    val totalBudget = kpis.budgeted.values.sum()
    val totalSpent = kpis.spent.values.sum()
    val overallFraction = if (totalBudget > 0) (totalSpent / totalBudget).toFloat() else 0f

    AppleHeroCard(accentColor = if (kpis.overCount > 0) colors.warning else colors.accent) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                AppleIconBadge(
                    icon = ChartIcon,
                    tint = colors.accentStrong,
                    containerColor = colors.accentSoft,
                    size = 42.dp,
                    iconSize = 21.dp,
                    cornerRadius = 13.dp,
                )
                Text(
                    "Remaining this period",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PlanContextLink(
                text = "History" + if (historyCount > 0) " ($historyCount)" else "",
                icon = ClockIcon,
                onClick = onOpenHistory,
                testTag = "budget_history_link",
            )
        }
        Spacer(Modifier.height(8.dp))
        MultiCurrencySummaryRow(amountsByCurrency = kpis.remaining)
        Spacer(Modifier.height(12.dp))
        AppleProgressBar(
            fraction = overallFraction,
            color = when {
                totalBudget > 0 && totalSpent > totalBudget -> colors.destructive
                overallFraction > 0.85f -> colors.warning
                else -> colors.accent
            },
            height = 8.dp,
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Budgeted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    money(kpis.budgeted),
                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(Modifier.weight(1f)) {
                Text("Spent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    money(kpis.spent),
                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Over", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AppleStatusPill(
                    text = kpis.overCount.toString(),
                    color = if (kpis.overCount > 0) colors.destructive else colors.success,
                    backgroundColor = if (kpis.overCount > 0) colors.destructive.copy(alpha = 0.12f) else colors.success.copy(alpha = 0.12f),
                )
            }
        }
    }
}

@Composable
private fun BudgetHistoryHeroBand(
    snapshot: BudgetSnapshot,
) {
    val kpis = remember(snapshot.history) { budgetKpisFor(snapshot.history) }
    val statuses = remember(snapshot.history, snapshot.logs) {
        snapshot.history.map { budgetHistoryStatusOf(it, snapshot.logs) }
    }
    val slate = Color(0xFF64748B)
    AppleHeroCard(accentColor = slate) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleIconBadge(
                icon = ClockIcon,
                tint = slate,
                containerColor = slate.copy(alpha = 0.14f),
                size = 42.dp,
                iconSize = 21.dp,
                cornerRadius = 13.dp,
            )
            Text(
                "Total spent in history",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        MultiCurrencySummaryRow(amountsByCurrency = kpis.spent)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Finished", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    statuses.count { it == BudgetHistoryStatus.FINISHED }.toString(),
                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Column(Modifier.weight(1f)) {
                Text("Rolled over", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    statuses.count { it == BudgetHistoryStatus.ROLLED_OVER }.toString(),
                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Archived", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    statuses.count { it == BudgetHistoryStatus.ARCHIVED }.toString(),
                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun BudgetRow(
    item: BudgetItem,
    categories: List<CategoryRow>,
    wallets: List<Account>,
    groups: List<GroupSummary>,
    isReadOnly: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val over = item.spent > item.budget.amount
    val near = !over && item.percent >= 85.0
    val barColor = when {
        over -> colors.destructive
        near -> colors.warning
        else -> colors.accent
    }
    val scope = budgetScopeOf(item)
    val category = item.budget.categoryId?.let { id -> categories.firstOrNull { it.id == id } }
    val markers = budgetScopeMarkers(item.budget.notes)
    val wallet = markers.walletId?.let { id -> wallets.firstOrNull { it.id == id } }
    val groupName = markers.groupId?.let { id ->
        groups.firstOrNull { it.id == id }?.name ?: markers.groupName ?: "Group"
    }
    val badgeIcon = when (scope) {
        BudgetScope.CATEGORY -> budgetCategoryIcon(category)
        BudgetScope.WALLET -> WalletIcon
        BudgetScope.PERSONAL -> Icons.Filled.Favorite
        BudgetScope.GROUP -> LayersIcon
        BudgetScope.OVERALL -> ChartIcon
    }
    val scopeChip = when (scope) {
        BudgetScope.CATEGORY -> category?.name ?: "Category"
        BudgetScope.WALLET -> wallet?.name ?: "Wallet"
        BudgetScope.PERSONAL -> "Personal"
        BudgetScope.GROUP -> groupName ?: "Group"
        BudgetScope.OVERALL -> "Overall"
    }
    val percent = item.percent.roundToInt()

    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppleIconBadge(
                    icon = badgeIcon,
                    tint = barColor,
                    containerColor = barColor.copy(alpha = 0.12f),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        item.budget.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${budgetPeriodLabel(item.budget.period)} · $scopeChip",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isReadOnly) {
                    CapReadOnlyPill(modifier = Modifier.testTag("budget_read_only_${item.budget.id}"))
                }
                if (item.budget.recurring) {
                    AppleStatusPill(
                        text = "Recurring",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
                AppleStatusPill(
                    text = "$percent%",
                    color = barColor,
                    backgroundColor = barColor.copy(alpha = 0.12f),
                )
            }
            Spacer(Modifier.height(10.dp))
            AppleProgressBar(
                fraction = (item.percent / 100.0).toFloat().coerceIn(0f, 1f),
                color = barColor,
                height = 7.dp,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val spentStr = money(item.budget.currency, item.spent, prefs)
                val limitStr = money(item.budget.currency, item.budget.amount, prefs)
                Text(
                    "$spentStr of $limitStr",
                    style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (over) "Over by ${money(item.budget.currency, item.spent - item.budget.amount, prefs)}"
                    else "${money(item.budget.currency, (item.budget.amount - item.spent).coerceAtLeast(0.0), prefs)} left",
                    style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = if (over) colors.destructive else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun ActiveBudgetsContent(
    state: BudgetUiState,
    snapshot: BudgetSnapshot,
    viewModel: BudgetViewModel,
    capGate: CapGateState,
    access: com.ezfinance.app.domain.tier.EffectiveAccess,
    onOpenHistory: () -> Unit,
    onOpenBudgets: () -> Unit,
) {
    val spacing = LocalAppSpacing.current
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)
    val readOnlyIds = remember(snapshot.active, access) {
        readOnlyCapIds(
            access,
            CapKind.BUDGETS,
            snapshot.active.map { it.budget }.sortedBy { it.createdAt }.map { it.id },
        )
    }
    val active = snapshot.active
    val filtered = remember(active, state.scopeFilter) {
        active.filter { state.scopeFilter == "all" || budgetScopeOf(it).key == state.scopeFilter }
    }
    val categoryNames = remember(state.categories) { state.categories.associate { it.id to it.name } }
    val groupNames = remember(state.groups) { state.groups.associate { it.id to it.name } }
    val groups = remember(filtered, categoryNames, groupNames, state.scopeFilter) {
        if (state.scopeFilter == "all") groupBudgets(filtered, categoryNames, groupNames) else emptyList()
    }
    val kpis = remember(active) { budgetKpisFor(active) }
    fun requestCreate() {
        capGate.requestCreate(CapKind.BUDGETS, snapshot.active.size, access, viewModel::openCreate)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = spacing.pageMargin, end = spacing.pageMargin, top = 10.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "budget_hero") {
            BudgetHeroBand(kpis = kpis, historyCount = snapshot.history.size, onOpenHistory = onOpenHistory)
        }
        item(key = "budget_scope_pills") {
            PlanPillRow(
                options = listOf("all") + BudgetScope.entries.map { it.key },
                selected = state.scopeFilter,
                onSelect = viewModel::selectScopeFilter,
                label = { key ->
                    if (key == "all") "All" else BudgetScope.entries.firstOrNull { it.key == key }?.label ?: key
                },
                showCheckWhenSelected = { it == "all" },
                testTagFor = { "budget_scope_pill_$it" },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (filtered.isEmpty()) {
            val hasAny = snapshot.active.isNotEmpty() || snapshot.history.isNotEmpty()
            val hasActive = active.isNotEmpty()
            val hasFilter = state.scopeFilter != "all"
            val title = when {
                hasFilter && hasActive -> "No budgets match this filter"
                hasAny && !hasActive -> "No active budgets"
                else -> "No budgets yet"
            }
            val copy = when {
                hasFilter && hasActive -> "Try another scope or show all budgets."
                hasAny && !hasActive -> "Create a new budget or open history to review finished and archived budgets."
                else -> "Create a weekly, monthly, yearly, or custom spending limit across your overall spending, categories, or wallets."
            }
            val primaryLabel = if (hasFilter && hasActive) "Show all budgets" else "Create a budget"
            val primaryAction: () -> Unit = if (hasFilter && hasActive) {
                { viewModel.selectScopeFilter("all") }
            } else {
                { requestCreate() }
            }
            val secondaryLabel = when {
                hasFilter && hasActive -> "Create a budget"
                !hasActive && snapshot.history.isNotEmpty() -> "View history"
                else -> null
            }
            val secondaryAction: (() -> Unit)? = when {
                hasFilter && hasActive -> { { requestCreate() } }
                !hasActive && snapshot.history.isNotEmpty() -> onOpenHistory
                else -> null
            }
            item(key = "budget_empty") {
                EZEmptyState(
                    icon = ChartIcon,
                    title = title,
                    subtitle = copy,
                    primaryActionLabel = primaryLabel,
                    onPrimaryAction = primaryAction,
                    secondaryActionLabel = secondaryLabel,
                    onSecondaryAction = secondaryAction,
                    testTag = "budget_empty_state",
                )
            }
        } else if (state.scopeFilter == "all") {
            groups.forEach { group ->
                item(key = "budget_group_${group.key}_${group.label}") {
                    AppleSectionHeader(title = group.label)
                }
                items(group.items, key = { it.budget.id }) { entry ->
                    BudgetRow(
                        entry,
                        state.categories,
                        state.wallets,
                        state.groups,
                        isReadOnly = entry.budget.id in readOnlyIds,
                    ) { viewModel.openView(entry.budget.id) }
                }
            }
        } else {
            items(filtered, key = { it.budget.id }) { entry ->
                BudgetRow(
                    entry,
                    state.categories,
                    state.wallets,
                    state.groups,
                    isReadOnly = entry.budget.id in readOnlyIds,
                ) { viewModel.openView(entry.budget.id) }
            }
        }
    }
}

@Composable
private fun BudgetHistoryContent(
    state: BudgetUiState,
    snapshot: BudgetSnapshot,
    viewModel: BudgetViewModel,
    capGate: CapGateState,
    access: com.ezfinance.app.domain.tier.EffectiveAccess,
    onOpenBudgets: () -> Unit,
) {
    val spacing = LocalAppSpacing.current
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)
    val readOnlyIds = remember(snapshot.history, access) {
        readOnlyCapIds(
            access,
            CapKind.BUDGETS,
            snapshot.history.map { it.budget }.sortedBy { it.createdAt }.map { it.id },
        )
    }
    val historyGroups = remember(snapshot.history, snapshot.logs) {
        budgetHistoryGroups(snapshot.history, snapshot.logs)
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = spacing.pageMargin, end = spacing.pageMargin, top = 10.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "history_hero") {
            BudgetHistoryHeroBand(snapshot)
        }
        if (snapshot.history.isEmpty()) {
            item(key = "history_empty") {
                EZEmptyState(
                    icon = ClockIcon,
                    title = "No finished budgets yet",
                    subtitle = "Rolled-over and archived budgets appear here so you can review past periods.",
                    primaryActionLabel = "View active budgets",
                    onPrimaryAction = onOpenBudgets,
                    secondaryActionLabel = "Create a budget",
                    onSecondaryAction = {
                        capGate.requestCreate(CapKind.BUDGETS, snapshot.active.size, access, viewModel::openCreate)
                    },
                    testTag = "budget_history_empty_state",
                )
            }
        } else {
            historyGroups.forEach { group ->
                item(key = "history_group_${group.status.name}") {
                    AppleSectionHeader(title = group.status.label)
                }
                items(group.items, key = { it.budget.id }) { entry ->
                    BudgetRow(
                        entry,
                        state.categories,
                        state.wallets,
                        state.groups,
                        isReadOnly = entry.budget.id in readOnlyIds,
                    ) { viewModel.openView(entry.budget.id) }
                }
            }
        }
    }
}

@Composable
fun BudgetScreen(
    viewModel: BudgetViewModel,
    modifier: Modifier = Modifier,
    history: Boolean = false,
) {
    val state by viewModel.uiState.collectAsState()
    val prefs = LocalFormatPreferences.current
    val access = LocalEffectiveAccess.current
    val capGate = rememberCapGateState()
    val chrome = LocalPlanChrome.current
    val page = if (history) PlanPage.BUDGET_HISTORY else PlanPage.BUDGETS
    val pageTitle = if (history) "History" else "Budgets"
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }

    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(prefs.defaultCurrency) { viewModel.setDefaultCurrency(prefs.defaultCurrency) }
    LaunchedEffect(state.feedbackMessage) {
        val message = state.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearFeedback()
    }

    Box(modifier.fillMaxSize()) {
        when {
            state.isLoading || (state.snapshot == null && state.error == null) -> PlanSubpageSkeleton(page)
            state.error != null -> PlanSubpageError(pageTitle, viewModel::load)
            state.snapshot == null -> PlanSubpageError(pageTitle, viewModel::load)
            else -> {
                val snapshot = state.snapshot!!
                val openHistory: () -> Unit = {
                    chrome?.openHistory() ?: viewModel.selectTab(BudgetTab.HISTORY.key)
                }
                val openBudgets: () -> Unit = {
                    chrome?.openPage(PlanPage.BUDGETS) ?: viewModel.selectTab(BudgetTab.ACTIVE.key)
                }
                if (history) {
                    BudgetHistoryContent(
                        state = state,
                        snapshot = snapshot,
                        viewModel = viewModel,
                        capGate = capGate,
                        access = access,
                        onOpenBudgets = openBudgets,
                    )
                } else {
                    ActiveBudgetsContent(
                        state = state,
                        snapshot = snapshot,
                        viewModel = viewModel,
                        capGate = capGate,
                        access = access,
                        onOpenHistory = openHistory,
                        onOpenBudgets = openBudgets,
                    )
                }
            }
        }
        val snapshot = state.snapshot
        val showFab = !state.isLoading && snapshot != null && state.error == null && !history &&
            snapshot.active.isNotEmpty() &&
            snapshot.active.any { state.scopeFilter == "all" || budgetScopeOf(it).key == state.scopeFilter }
        if (showFab) {
            HubPillFab(
                label = "New budget",
                onClick = {
                    capGate.requestCreate(CapKind.BUDGETS, state.snapshot?.active?.size ?: 0, access, viewModel::openCreate)
                },
                testTag = "budget_pill_fab",
                bottomOffset = 44.dp,
                applyNavigationBarInset = true,
            )
        }
        androidx.compose.material3.SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 102.dp),
        )
    }

    CapGateDialogHost(state = capGate, access = access)

    if (state.drawer != BudgetDrawer.None && state.snapshot != null) {
        BudgetDrawerSheet(state, state.snapshot!!, viewModel)
    }
}

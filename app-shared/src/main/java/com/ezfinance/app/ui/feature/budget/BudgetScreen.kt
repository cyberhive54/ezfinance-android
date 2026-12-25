package com.ezfinance.app.ui.feature.budget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.BudgetSnapshot
import com.ezfinance.app.data.repository.extractBudgetWalletId
import com.ezfinance.app.data.repository.groupBudgets
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleProgressBar
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.ui.common.HubPillFab
import com.ezfinance.app.ui.feature.pro.CapGateDialogHost
import com.ezfinance.app.ui.feature.pro.CapReadOnlyPill
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.readOnlyCapIds
import com.ezfinance.app.ui.feature.pro.rememberCapGateState
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.MultiCurrencySummaryRow
import com.ezfinance.app.ui.common.PlusIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.TagIcon
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule

@Composable
private fun KpiBand(kpis: BudgetKpis) {
    val colors = LocalAppColors.current
    val totalBudget = kpis.budgeted.values.sum()
    val totalSpent = kpis.spent.values.sum()
    val overallFraction = if (totalBudget > 0) (totalSpent / totalBudget).toFloat() else 0f

    AppleHeroCard(accentColor = if (kpis.overCount > 0) colors.warning else colors.accent) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleIconBadge(
                icon = ChartIcon,
                tint = colors.accentStrong,
                containerColor = colors.accentSoft,
                size = 42.dp,
                iconSize = 21.dp,
                cornerRadius = 13.dp,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    "Remaining this period",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
private fun BudgetRow(
    item: BudgetItem,
    categories: List<CategoryRow>,
    wallets: List<Account>,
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
    val wallet = extractBudgetWalletId(item.budget.notes)?.let { id -> wallets.firstOrNull { it.id == id } }
    val badgeIcon = when (scope) {
        BudgetScope.CATEGORY -> planningIconForKey(category?.icon, TagIcon)
        BudgetScope.WALLET -> WalletIcon
        BudgetScope.OVERALL -> ChartIcon
    }
    val badgeTint = when (scope) {
        BudgetScope.CATEGORY -> resolvePlanningColor(category?.color, barColor)
        else -> barColor
    }
    val scopeChip = when (scope) {
        BudgetScope.CATEGORY -> category?.name ?: "Category"
        BudgetScope.WALLET -> wallet?.name ?: "Wallet"
        BudgetScope.OVERALL -> "Overall"
    }

    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppleIconBadge(
                    icon = badgeIcon,
                    tint = badgeTint,
                    containerColor = badgeTint.copy(alpha = 0.12f),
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
                    text = "${item.percent.toInt()}%",
                    color = barColor,
                    backgroundColor = barColor.copy(alpha = 0.12f),
                )
            }
            Spacer(Modifier.height(12.dp))
            AppleProgressBar(
                fraction = (item.percent / 100.0).toFloat(),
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
                    else "${money(item.budget.currency, item.remaining, prefs)} left",
                    style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = if (over) colors.destructive else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun BudgetLists(
    state: BudgetUiState,
    snapshot: BudgetSnapshot,
    viewModel: BudgetViewModel,
    modifier: Modifier = Modifier,
) {
    val access = LocalEffectiveAccess.current
    val capGate = rememberCapGateState()
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)
    val readOnlyIds = remember(snapshot.active, access) {
        readOnlyCapIds(
            access,
            CapKind.BUDGETS,
            snapshot.active.map { it.budget }.sortedBy { it.createdAt }.map { it.id },
        )
    }
    val tabItems = itemsForTab(snapshot, state.tab)
    val filteredItems = when (state.scopeFilter) {
        BudgetScope.OVERALL.key -> tabItems.filter { budgetScopeOf(it) == BudgetScope.OVERALL }
        BudgetScope.CATEGORY.key -> tabItems.filter { budgetScopeOf(it) == BudgetScope.CATEGORY }
        BudgetScope.WALLET.key -> tabItems.filter { budgetScopeOf(it) == BudgetScope.WALLET }
        else -> tabItems
    }

    CapGateDialogHost(state = capGate, access = access)

    if (filteredItems.isEmpty()) {
        val isHistory = state.tab == BudgetTab.HISTORY.key
        EZEmptyState(
            icon = ChartIcon,
            title = if (isHistory) "No finished budgets yet" else "No budgets match this filter",
            subtitle = if (isHistory) {
                "Rolled-over and completed budgets appear here so you can review past periods."
            } else {
                "Create a weekly, monthly, or custom spending limit across your overall spending, categories, or wallets."
            },
            primaryActionLabel = "Create a budget",
            onPrimaryAction = {
                capGate.requestCreate(CapKind.BUDGETS, snapshot.active.size, access, viewModel::openCreate)
            },
            secondaryActionLabel = if (state.scopeFilter != "all") "Show all budgets" else if (isHistory) "View active budgets" else null,
            onSecondaryAction = if (state.scopeFilter != "all") {
                { viewModel.selectScopeFilter("all") }
            } else if (isHistory) {
                { viewModel.selectTab(BudgetTab.ACTIVE.key) }
            } else null,
            testTag = if (isHistory) "budget_history_empty_state" else "budget_active_empty_state",
        )
        return
    }

    LazyColumn(
        modifier,
        state = listState,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 104.dp),
    ) {
        if (state.tab == BudgetTab.ACTIVE.key && state.scopeFilter == "all") {
            groupBudgets(filteredItems).forEach { group ->
                val headerLabel = if (group.key != "overall" && group.key != "wallets") {
                    state.categories.firstOrNull { it.id == group.key }?.name ?: group.label
                } else group.label
                item(key = "group_${group.key}_${group.label}") {
                    AppleSectionHeader(title = headerLabel)
                }
                items(group.items, key = { it.budget.id }) { entry ->
                    BudgetRow(
                        entry,
                        state.categories,
                        state.wallets,
                        isReadOnly = entry.budget.id in readOnlyIds,
                    ) { viewModel.openView(entry.budget.id) }
                }
            }
        } else {
            items(filteredItems, key = { it.budget.id }) { entry ->
                BudgetRow(
                    entry,
                    state.categories,
                    state.wallets,
                    isReadOnly = entry.budget.id in readOnlyIds,
                ) { viewModel.openView(entry.budget.id) }
            }
        }
    }
}

@Composable
fun BudgetScreen(viewModel: BudgetViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val spacing = LocalAppSpacing.current
    val prefs = LocalFormatPreferences.current
    val access = LocalEffectiveAccess.current
    val capGate = rememberCapGateState()

    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(prefs.defaultCurrency) { viewModel.setDefaultCurrency(prefs.defaultCurrency) }

    Box(modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = spacing.pageMargin, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            state.isLoading -> EZSkeleton(rows = 5)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.snapshot == null -> EZErrorState(
                message = "Your budgets could not be loaded.",
                onRetry = viewModel::load,
            )
            else -> {
                val snapshot = state.snapshot!!
                KpiBand(budgetKpis(snapshot))
                AppleSegmentedControl(
                    options = BudgetTab.entries,
                    selected = BudgetTab.entries.firstOrNull { it.key == state.tab } ?: BudgetTab.ACTIVE,
                    onSelect = { viewModel.selectTab(it.key) },
                    label = { tab ->
                        when (tab) {
                            BudgetTab.ACTIVE -> "Active (${snapshot.active.size})"
                            BudgetTab.HISTORY -> "History (${snapshot.history.size})"
                        }
                    },
                )
                EZPillRow(
                    options = listOf("all", BudgetScope.OVERALL.key, BudgetScope.CATEGORY.key, BudgetScope.WALLET.key),
                    selected = state.scopeFilter,
                    onSelect = viewModel::selectScopeFilter,
                    label = { filter ->
                        when (filter) {
                            BudgetScope.OVERALL.key -> "Overall"
                            BudgetScope.CATEGORY.key -> "Category"
                            BudgetScope.WALLET.key -> "Wallet"
                            else -> "All"
                        }
                    },
                )
                BudgetLists(state, snapshot, viewModel, Modifier.fillMaxSize().weight(1f))
            }
        }
    }
    if (!state.isLoading && state.error == null && state.snapshot != null) {
        HubPillFab(
            label = "New budget",
            onClick = {
                capGate.requestCreate(CapKind.BUDGETS, state.snapshot?.active?.size ?: 0, access, viewModel::openCreate)
            },
            testTag = "budget_pill_fab",
        )
    }
    }

    CapGateDialogHost(state = capGate, access = access)

    if (state.drawer != BudgetDrawer.None && state.snapshot != null) {
        BudgetDrawerSheet(state, state.snapshot!!, viewModel)
    }
}

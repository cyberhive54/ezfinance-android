package com.ezfinance.app.ui.feature.goals

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.repository.DerivedGoalStatus
import com.ezfinance.app.data.repository.GoalItem
import com.ezfinance.app.data.repository.isSavingsPot
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleProgressBar
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZErrorState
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
import com.ezfinance.app.ui.common.TargetIcon
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule

private fun priorityLabel(item: GoalItem, priorities: List<PriorityRow>): String? =
    priorities.firstOrNull { it.id == item.goal.priorityId }?.name

@Composable
private fun GoalKpiBand(kpis: GoalKpis, isSavingsTab: Boolean) {
    val colors = LocalAppColors.current
    val totalTarget = kpis.target.values.sum()
    val totalSaved = kpis.saved.values.sum()
    val overallFraction = if (totalTarget > 0) (totalSaved / totalTarget).toFloat() else 0f

    AppleHeroCard(accentColor = if (isSavingsTab) colors.success else colors.accent) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleIconBadge(
                icon = if (isSavingsTab) WalletIcon else TargetIcon,
                tint = if (isSavingsTab) colors.success else colors.accentStrong,
                containerColor = if (isSavingsTab) colors.success.copy(alpha = 0.14f) else colors.accentSoft,
                size = 42.dp,
                iconSize = 21.dp,
                cornerRadius = 13.dp,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    if (isSavingsTab) "Total in savings pots" else "Total saved toward goals",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        MultiCurrencySummaryRow(amountsByCurrency = kpis.saved)
        if (totalTarget > 0) {
            Spacer(Modifier.height(12.dp))
            AppleProgressBar(fraction = overallFraction, color = colors.success, height = 8.dp)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Target", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (kpis.target.isEmpty()) "Open-ended" else money(kpis.target),
                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Column(Modifier.weight(1f)) {
                Text("Remaining", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (kpis.remaining.isEmpty()) "—" else money(kpis.remaining),
                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Active", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AppleStatusPill(text = kpis.activeCount.toString())
            }
        }
    }
}

@Composable
private fun SortControl(state: GoalsUiState, viewModel: GoalsViewModel) {
    var expanded by remember { mutableStateOf(false) }
    val label = GOAL_SORT_OPTIONS.firstOrNull { it.first == state.sort }?.second ?: "Sort"
    Box(Modifier.fillMaxWidth()) {
        Pressable(onClick = { expanded = true }) {
            Row(
                Modifier
                    .heightIn(min = 44.dp)
                    .clip(Capsule())
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), Capsule())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "Sort: $label",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Sort options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            GOAL_SORT_OPTIONS.forEach { (value, optionLabel) ->
                DropdownMenuItem(
                    text = { Text(optionLabel) },
                    onClick = {
                        viewModel.selectSort(value)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun GoalRow(
    item: GoalItem,
    priorities: List<PriorityRow>,
    today: String,
    isReadOnly: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val isPot = isSavingsPot(item.goal)
    val defaultTint = when (item.status) {
        DerivedGoalStatus.COMPLETED -> colors.success
        DerivedGoalStatus.DELAYED -> colors.warning
        DerivedGoalStatus.ARCHIVED -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> if (isPot) colors.success else colors.accent
    }
    val customTint = resolvePlanningColor(item.appearance.color, defaultTint)
    val statusColor = if (item.status == DerivedGoalStatus.DELAYED || item.status == DerivedGoalStatus.COMPLETED || item.status == DerivedGoalStatus.ARCHIVED) {
        defaultTint
    } else customTint

    val priorityName = priorityLabel(item, priorities)
    val subtitleParts = buildList {
        add(daysStatus(item.goal, today))
        if (!priorityName.isNullOrBlank()) add(priorityName)
    }

    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppleIconBadge(
                    icon = planningIconForKey(item.appearance.icon, if (isPot) WalletIcon else TargetIcon),
                    tint = customTint,
                    containerColor = customTint.copy(alpha = 0.14f),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        item.goal.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        subtitleParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isReadOnly) {
                    CapReadOnlyPill(modifier = Modifier.testTag("goal_read_only_${item.goal.id}"))
                }
                if (item.paused) {
                    AppleStatusPill(
                        text = "Paused",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                } else if (!isPot || item.goal.targetAmount > 0.0) {
                    AppleStatusPill(
                        text = goalStatusLabel(item.status),
                        color = statusColor,
                        backgroundColor = statusColor.copy(alpha = 0.12f),
                    )
                }
            }
            if (item.goal.targetAmount > 0.0) {
                Spacer(Modifier.height(12.dp))
                AppleProgressBar(
                    fraction = (item.percent / 100.0).toFloat(),
                    color = statusColor,
                    height = 7.dp,
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${money(item.goal.currency, item.goal.currentAmount, prefs)} of ${money(item.goal.currency, item.goal.targetAmount, prefs)}",
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${item.percent.toInt()}%",
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            } else {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Saved balance",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        money(item.goal.currency, item.goal.currentAmount, prefs),
                        style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = customTint,
                    )
                }
            }
        }
    }
}

@Composable
fun GoalsScreen(viewModel: GoalsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val spacing = LocalAppSpacing.current
    val prefs = LocalFormatPreferences.current
    val access = LocalEffectiveAccess.current
    val capGate = rememberCapGateState()
    val activeGoalCount = state.snapshot?.goals
        ?.count { it.goal.deletedAt == null && it.goal.status != "archived" } ?: 0
    val readOnlyGoalIds = remember(state.snapshot, access) {
        readOnlyCapIds(
            access,
            CapKind.GOALS,
            state.snapshot?.goals.orEmpty()
                .map { it.goal }
                .filter { it.deletedAt == null && it.status != "archived" }
                .sortedBy { it.createdAt }
                .map { it.id },
        )
    }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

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
                message = "Your goals could not be loaded.",
                onRetry = viewModel::load,
            )
            else -> {
                val snapshot = state.snapshot!!
                val isSavingsTab = state.activeTab == GoalsTab.SAVINGS.key
                val tabItems = snapshot.goals.filter { isSavingsPot(it.goal) == isSavingsTab }
                val goalsCount = snapshot.goals.count { !isSavingsPot(it.goal) }
                val potsCount = snapshot.goals.count { isSavingsPot(it.goal) }

                GoalKpiBand(
                    kpis = goalKpis(tabItems),
                    isSavingsTab = isSavingsTab,
                )

                AppleSegmentedControl(
                    options = GoalsTab.entries,
                    selected = GoalsTab.entries.firstOrNull { it.key == state.activeTab } ?: GoalsTab.GOALS,
                    onSelect = { viewModel.selectTab(it.key) },
                    label = { tab ->
                        when (tab) {
                            GoalsTab.GOALS -> "Goals ($goalsCount)"
                            GoalsTab.SAVINGS -> "Savings Pots ($potsCount)"
                        }
                    },
                )

                SortControl(state, viewModel)

                val sorted = sortGoals(tabItems.map { it.goal }, state.sort, snapshot.priorities)
                val byId = tabItems.associateBy { it.goal.id }
                val sections = goalSections(sorted.mapNotNull { byId[it.id] })

                if (tabItems.isEmpty()) {
                    EZEmptyState(
                        icon = if (isSavingsTab) WalletIcon else TargetIcon,
                        title = if (isSavingsTab) "No savings pots yet" else "No target goals yet",
                        subtitle = if (isSavingsTab) {
                            "Create open-ended pots for emergency reserves, travel funds, or tax savings."
                        } else {
                            "Set a target amount and deadline to watch your goals grow step by step."
                        },
                        primaryActionLabel = if (isSavingsTab) "Create savings pot" else "Create a goal",
                        onPrimaryAction = {
                            capGate.requestCreate(CapKind.GOALS, activeGoalCount, access, viewModel::openCreate)
                        },
                        testTag = if (isSavingsTab) "savings_empty_state" else "goals_empty_state",
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize().weight(1f),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 104.dp),
                    ) {
                        listOf(GoalSection.ACTIVE, GoalSection.COMPLETED, GoalSection.ARCHIVED).forEach { section ->
                            val entries = sections[section].orEmpty()
                            if (entries.isNotEmpty()) {
                                item(key = "goal_section_${section.name}") {
                                    AppleSectionHeader(
                                        title = when (section) {
                                            GoalSection.ACTIVE -> "Active"
                                            GoalSection.COMPLETED -> "Completed"
                                            GoalSection.ARCHIVED -> "Archived"
                                        },
                                    )
                                }
                                items(entries, key = { it.goal.id }) { entry ->
                                    GoalRow(
                                        entry,
                                        snapshot.priorities,
                                        state.today,
                                        isReadOnly = entry.goal.id in readOnlyGoalIds,
                                    ) {
                                        viewModel.openDetail(entry.goal.id)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (!state.isLoading && state.error == null && state.snapshot != null) {
        val savingsTab = state.activeTab == GoalsTab.SAVINGS.key
        HubPillFab(
            label = if (savingsTab) "New savings pot" else "New goal",
            onClick = {
                capGate.requestCreate(CapKind.GOALS, activeGoalCount, access, viewModel::openCreate)
            },
            testTag = "goals_pill_fab",
        )
    }
    }

    CapGateDialogHost(state = capGate, access = access)

    if (state.drawer != GoalDrawer.None && state.snapshot != null) {
        GoalDrawerSheet(state, state.snapshot!!, viewModel)
    }
}

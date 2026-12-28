package com.ezfinance.app.ui.feature.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.EnrichedSubscription
import com.ezfinance.app.data.repository.renewalCountdownLabel
import com.ezfinance.app.data.repository.subscriptionCycleLabel
import com.ezfinance.app.ui.feature.plan.PlanPage
import com.ezfinance.app.ui.feature.plan.PlanSubpageError
import com.ezfinance.app.ui.feature.plan.PlanSubpageSkeleton
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.ui.common.HubPillFab
import com.ezfinance.app.ui.feature.pro.CapGateDialogHost
import com.ezfinance.app.ui.feature.pro.CapReadOnlyPill
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.readOnlyCapIds
import com.ezfinance.app.ui.feature.pro.rememberCapGateState
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.MultiCurrencySummaryRow
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.RepeatIcon
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(
    viewModel: SubscriptionsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val colors = LocalAppColors.current
    val access = LocalEffectiveAccess.current
    val capGate = rememberCapGateState()
    val readOnlySubIds = remember(state.snapshot.items, access) {
        readOnlyCapIds(
            access,
            CapKind.SUBSCRIPTIONS,
            state.snapshot.items.map { it.row }
                .filter { it.status == "active" }
                .sortedBy { it.createdAt }
                .map { it.id },
        )
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearFeedback()
    }

    Box(modifier.fillMaxSize()) {
        when {
            state.isLoading && state.snapshot.items.isEmpty() -> PlanSubpageSkeleton(PlanPage.SUBSCRIPTIONS)
            !state.error.isNullOrBlank() && state.snapshot.items.isEmpty() -> PlanSubpageError("Subscriptions", { viewModel.refresh() })
            else -> PullToRefreshBox(
                isRefreshing = state.isLoading && state.snapshot.items.isNotEmpty(),
                onRefresh = { viewModel.refresh() },
                modifier = Modifier.fillMaxSize(),
            ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .align(Alignment.TopCenter)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    SubscriptionsHeroCard(state = state)
                }

                item {
                    EZField(
                        label = "Search",
                        value = state.searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        placeholder = "Search service, wallet, category…",
                        modifier = Modifier.testTag("subscriptions_search"),
                    )
                }

                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SubscriptionFilterPill(
                            text = "Active (${state.snapshot.activeCount})",
                            selected = state.filterStatus == SubscriptionFilterStatus.ACTIVE,
                            onClick = { viewModel.setFilterStatus(SubscriptionFilterStatus.ACTIVE) },
                        )
                        SubscriptionFilterPill(
                            text = "All (${state.snapshot.items.size})",
                            selected = state.filterStatus == SubscriptionFilterStatus.ALL,
                            onClick = { viewModel.setFilterStatus(SubscriptionFilterStatus.ALL) },
                        )
                        SubscriptionFilterPill(
                            text = "Paused (${state.snapshot.pausedCount})",
                            selected = state.filterStatus == SubscriptionFilterStatus.PAUSED,
                            onClick = { viewModel.setFilterStatus(SubscriptionFilterStatus.PAUSED) },
                        )
                        SubscriptionFilterPill(
                            text = "Cancelled (${state.snapshot.cancelledCount})",
                            selected = state.filterStatus == SubscriptionFilterStatus.CANCELLED,
                            onClick = { viewModel.setFilterStatus(SubscriptionFilterStatus.CANCELLED) },
                        )
                    }
                }

                if (!state.error.isNullOrBlank()) {
                    item {
                        AppleHeroCard {
                            Text(
                                text = state.error.orEmpty(),
                                color = colors.destructive,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                when {
                    state.isLoading -> item {
                        AppleHeroCard {
                            Text(
                                "Loading subscriptions…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    state.visibleItems.isEmpty() -> item {
                        EZEmptyState(
                            icon = RepeatIcon,
                            title = if (state.snapshot.items.isEmpty()) "No subscriptions yet" else "No matching subscriptions",
                            subtitle = if (state.snapshot.items.isEmpty()) {
                                "Keep tabs on streaming, cloud storage, memberships, and upcoming renewal dates."
                            } else {
                                "Try switching filters or clearing your search."
                            },
                            primaryActionLabel = if (state.snapshot.items.isEmpty()) "Add subscription" else null,
                            onPrimaryAction = if (state.snapshot.items.isEmpty()) {
                                {
                                    capGate.requestCreate(
                                        CapKind.SUBSCRIPTIONS,
                                        state.snapshot.activeCount,
                                        access,
                                        viewModel::openAddForm,
                                    )
                                }
                            } else null,
                        )
                    }
                    else -> {
                        item {
                            AppleSectionHeader("Subscriptions (${state.visibleItems.size})")
                        }
                        item {
                            AppleGroupedList {
                                state.visibleItems.forEachIndexed { index, item ->
                                    if (index > 0) AppleHairlineDivider(startInset = 68.dp)
                                    SubscriptionRowCard(
                                        item = item,
                                        isReadOnly = item.row.id in readOnlySubIds,
                                        onOpen = { viewModel.openDetail(item.row.id) },
                                        onQuickPay = { viewModel.openLogPay(item) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 88.dp),
        )

        if (!state.isLoading && state.error.isNullOrBlank()) {
            HubPillFab(
                label = "Add subscription",
                onClick = {
                    capGate.requestCreate(
                        CapKind.SUBSCRIPTIONS,
                        state.snapshot.activeCount,
                        access,
                        viewModel::openAddForm,
                    )
                },
                testTag = "subscriptions_pill_fab",
                bottomOffset = 44.dp,
                applyNavigationBarInset = true,
            )
        }
    }

    CapGateDialogHost(state = capGate, access = access)

    state.detailItem?.let { item ->
        SubscriptionDetailSheet(
            item = item,
            isBusy = state.isBusy,
            isReadOnly = item.row.id in readOnlySubIds,
            onDismiss = { viewModel.openDetail(null) },
            onLogPay = { viewModel.openLogPay(item) },
            onTogglePause = {
                val next = if (item.row.status == "paused") "active" else "paused"
                viewModel.setStatus(item.row.id, next)
            },
            onToggleCancel = {
                val next = if (item.row.status == "cancelled") "active" else "cancelled"
                viewModel.setStatus(item.row.id, next)
            },
            onEdit = {
                viewModel.openDetail(null)
                viewModel.openEditForm(item)
            },
            onDelete = { viewModel.requestDelete(item) },
        )
    }

    state.form?.let { form ->
        SubscriptionFormSheet(
            state = form,
            defaultCurrency = state.defaultCurrency,
            wallets = state.wallets,
            categories = state.categories,
            isBusy = state.isBusy,
            onChange = viewModel::updateForm,
            onSubmit = viewModel::submitForm,
            onDismiss = viewModel::closeForm,
        )
    }

    state.logPayModal?.let { modal ->
        LogSubscriptionPaymentSheet(
            state = modal,
            wallets = state.wallets,
            isBusy = state.isBusy,
            onChange = viewModel::updateLogPayModal,
            onConfirm = viewModel::confirmLogPay,
            onDismiss = viewModel::dismissLogPay,
        )
    }

    state.deleteTarget?.let { target ->
        AppleConfirmModal(
            title = "Delete “${target.row.name}”?",
            message = "Previously logged wallet transactions stay in your history.",
            confirmLabel = "Delete subscription",
            destructive = true,
            onConfirm = viewModel::confirmDelete,
            onDismiss = { viewModel.requestDelete(null) },
        )
    }
}

@Composable
private fun SubscriptionsHeroCard(
    state: SubscriptionsUiState,
) {
    val snap = state.snapshot
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current

    AppleHeroCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Monthly commitment",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MultiCurrencySummaryRow(amountsByCurrency = snap.monthlyTotalByCurrency)
            }
        }

        Spacer(Modifier.height(10.dp))

        val yearlyText = if (snap.yearlyTotalByCurrency.isEmpty()) {
            "0.00"
        } else {
            snap.yearlyTotalByCurrency.entries.joinToString(" · ") { (cur, amt) -> money(cur, amt, prefs) }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Annual est.: $yearlyText",
                style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (snap.upcomingDueCount > 0) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.warning.copy(alpha = 0.14f))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "${snap.upcomingDueCount} due soon",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.warning,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriptionRowCard(
    item: EnrichedSubscription,
    isReadOnly: Boolean = false,
    onOpen: () -> Unit,
    onQuickPay: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val row = item.row
    val accent = resolvePlanningColor(row.color, colors.accent)
    val icon = planningIconForKey(row.icon, RepeatIcon)
    val countdown = renewalCountdownLabel(item.daysUntilRenewal, row.status)
    val badgeColor = when {
        row.status == "cancelled" -> MaterialTheme.colorScheme.onSurfaceVariant
        row.status == "paused" -> colors.warning
        item.isOverdue -> colors.destructive
        item.isDueSoon -> colors.warning
        else -> colors.success
    }

    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleIconBadge(
            icon = icon,
            tint = accent,
            containerColor = accent.copy(alpha = 0.14f),
        )
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = row.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = countdown,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeColor,
                    )
                }
                if (isReadOnly) {
                    CapReadOnlyPill(modifier = Modifier.testTag("subscription_read_only_${row.id}"))
                }
                val meta = listOfNotNull(
                    subscriptionCycleLabel(row.billingCycle),
                    item.walletName,
                ).joinToString(" · ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = money(row.currency, row.amount, prefs),
                style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (row.status == "active" && !isReadOnly && (item.isOverdue || item.isDueSoon)) {
                SubscriptionFilterPill(
                    text = "Log pay",
                    selected = false,
                    onClick = onQuickPay,
                )
            } else {
                Text(
                    text = row.nextRenewalDate,
                    style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SubscriptionFilterPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Pressable(onClick = onClick, modifier = modifier) {
        Box(
            Modifier
                .heightIn(min = 38.dp)
                .clip(Capsule())
                .background(if (selected) colors.accent else scheme.surfaceVariant.copy(alpha = 0.65f))
                .border(
                    width = 1.dp,
                    color = if (selected) colors.accent else scheme.outlineVariant,
                    shape = Capsule(),
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) scheme.onPrimary else scheme.onSurface,
            )
        }
    }
}

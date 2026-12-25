package com.ezfinance.app.ui.feature.accounts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleProgressBar
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.BankIcon
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.EmptyStateSuggestion
import com.ezfinance.app.ui.common.GlassPill
import com.ezfinance.app.ui.common.HubPillFab
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.ui.feature.pro.CapGateDialogHost
import com.ezfinance.app.ui.feature.pro.CapReadOnlyPill
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.readOnlyCapIds
import com.ezfinance.app.ui.feature.pro.rememberCapGateState
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.PlusIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.common.TargetIcon
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.navigation.Routes
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule

private fun walletIconFor(type: String): ImageVector = when (type.lowercase()) {
    "checking", "bank" -> BankIcon
    "savings" -> TargetIcon
    "credit", "credit_card" -> ReceiptIcon
    "investment" -> ChartIcon
    else -> WalletIcon
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalletHeroSummary(
    activeCount: Int,
    archivedCount: Int,
    totalByCurrency: Map<String, Double>,
    defaultCurrency: String,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme
    val entries = remember(totalByCurrency, defaultCurrency) {
        if (totalByCurrency.isEmpty()) {
            listOf(defaultCurrency to 0.0)
        } else {
            totalByCurrency.entries.sortedBy { if (it.key == defaultCurrency) "" else it.key }
                .map { it.key to it.value }
        }
    }

    AppleHeroCard(accentColor = colors.accent) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleIconBadge(
                icon = WalletIcon,
                tint = colors.accentStrong,
                containerColor = colors.accentSoft,
                size = 42.dp,
                iconSize = 21.dp,
                cornerRadius = 13.dp,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    "Total wallet balance",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                if (entries.size == 1) {
                    val (currency, amount) = entries.first()
                    Text(
                        text = money(currency, amount, prefs),
                        style = MaterialTheme.typography.headlineSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (amount < 0) colors.destructive else scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = "${entries.size} currencies",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                }
            }
        }

        if (entries.size > 1) {
            Spacer(Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wallets_multi_currency_totals"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                entries.forEach { (currency, amount) ->
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(scheme.surfaceVariant.copy(alpha = 0.45f))
                            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = currency,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                        )
                        Text(
                            text = money(currency, amount, prefs),
                            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                            fontWeight = FontWeight.Bold,
                            color = if (amount < 0) colors.destructive else scheme.onSurface,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppleStatusPill(
                text = "$activeCount ${if (activeCount == 1) "wallet" else "wallets"}",
            )
            if (archivedCount > 0) {
                AppleStatusPill(
                    text = "$archivedCount archived",
                    color = scheme.onSurfaceVariant,
                    backgroundColor = scheme.surfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WalletSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = {
            Text(
                "Search wallets by name, type, or currency…",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                Icons.Filled.Search,
                contentDescription = "Search wallets",
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Clear search",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        } else null,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.55f),
            focusedContainerColor = scheme.surface,
            unfocusedContainerColor = scheme.surface,
            cursorColor = colors.accent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wallets_search_input"),
    )
}

@Composable
private fun WalletCardItem(
    wallet: Account,
    metrics: WalletMetrics,
    isReadOnly: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme

    Pressable(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wallet_card_${wallet.id}"),
    ) {
        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleIconBadge(
                    icon = walletIconFor(wallet.type),
                    tint = colors.accentStrong,
                    containerColor = colors.accentSoft,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = wallet.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isReadOnly) {
                            CapReadOnlyPill(modifier = Modifier.testTag("wallet_read_only_${wallet.id}"))
                        }
                        if (wallet.isDefaultCash) {
                            AppleStatusPill(
                                text = "Default",
                                color = colors.accentStrong,
                                backgroundColor = colors.accentSoft,
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append("${walletTypeLabel(wallet.type)} · ${wallet.currency}")
                            wallet.last4?.let { append(" · ··$it") }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = money(wallet.currency, wallet.balance, prefs),
                        style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (wallet.balance < 0) colors.destructive else scheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = wallet.currency,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.surfaceVariant.copy(alpha = 0.42f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "This month",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "+${money(wallet.currency, metrics.monthlyIncome, prefs)}",
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.success,
                    )
                    Text(
                        text = "−${money(wallet.currency, metrics.monthlyExpense, prefs)}",
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                }
            }

            metrics.monthlyBudget?.let { budgetItem ->
                val over = budgetItem.spent > budgetItem.budget.amount
                val near = !over && budgetItem.percent >= 85.0
                val barColor = when {
                    over -> colors.destructive
                    near -> colors.warning
                    else -> colors.accent
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Budget · ${money(budgetItem.budget.currency, budgetItem.spent, prefs)} / ${money(budgetItem.budget.currency, budgetItem.budget.amount, prefs)}",
                        style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    AppleStatusPill(
                        text = "${budgetItem.percent.toInt()}%",
                        color = barColor,
                        backgroundColor = barColor.copy(alpha = 0.12f),
                    )
                }
                Spacer(Modifier.height(6.dp))
                AppleProgressBar(
                    fraction = (budgetItem.percent / 100.0).toFloat(),
                    color = barColor,
                    height = 6.dp,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    viewModel: AccountsViewModel,
    onNavigate: (String) -> Unit = {},
    onTransferWallet: (Account) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val prefs = LocalFormatPreferences.current
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val access = LocalEffectiveAccess.current
    val capGate = rememberCapGateState()
    val readOnlyWalletIds = remember(state.activeWallets, access) {
        readOnlyCapIds(access, CapKind.WALLETS, state.activeWallets.map { it.id })
    }

    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(prefs.defaultCurrency) { viewModel.setDefaultCurrency(prefs.defaultCurrency) }

    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    val filterOptions = remember { listOf("all") + WALLET_TYPES }
    val filteredActive = remember(state.activeWallets, state.searchQuery, state.typeFilter) {
        val needle = state.searchQuery.trim().lowercase()
        state.activeWallets.filter { wallet ->
            val typeOk = state.typeFilter == "all" || wallet.type.equals(state.typeFilter, ignoreCase = true)
            val queryOk = needle.isEmpty() ||
                wallet.name.lowercase().contains(needle) ||
                wallet.currency.lowercase().contains(needle) ||
                walletTypeLabel(wallet.type).lowercase().contains(needle)
            typeOk && queryOk
        }
    }

    Box(modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = spacing.pageMargin, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.inner),
    ) {
        when {
            state.isLoading -> EZSkeleton(rows = 4)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.accounts.isEmpty() -> {
                EZEmptyState(
                    icon = WalletIcon,
                    title = "No wallets yet",
                    subtitle = "Add a savings, checking, cash, or card wallet so your balances stay updated automatically.",
                    primaryActionLabel = "Create your first wallet",
                    onPrimaryAction = {
                        capGate.requestCreate(CapKind.WALLETS, state.activeWallets.size, access, viewModel::openCreate)
                    },
                    suggestions = listOf(
                        EmptyStateSuggestion(
                            label = "Set a budget",
                            onClick = { onNavigate(Routes.BUDGET) },
                            testTag = "accounts_empty_budget",
                        ),
                        EmptyStateSuggestion(
                            label = "Import CSV",
                            onClick = { onNavigate(Routes.SETTINGS_IMPORT) },
                            testTag = "accounts_empty_import",
                        ),
                    ),
                    testTag = "accounts_empty_state",
                )
            }
            else -> {
                LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .weight(1f),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(spacing.inner + 2.dp),
                    contentPadding = PaddingValues(bottom = 108.dp),
                ) {
                    item(key = "wallet_hero") {
                        WalletHeroSummary(
                            activeCount = state.activeWallets.size,
                            archivedCount = state.archivedWallets.size,
                            totalByCurrency = state.totalByCurrency,
                            defaultCurrency = state.defaultCurrency,
                        )
                    }

                    item(key = "wallet_search") {
                        WalletSearchBar(
                            query = state.searchQuery,
                            onQueryChange = viewModel::onSearchChange,
                        )
                    }

                    item(key = "wallet_type_filters") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallets_type_filters"),
                        ) {
                            items(filterOptions, key = { it }) { filterKey ->
                                val label = if (filterKey == "all") "All" else walletTypeLabel(filterKey)
                                GlassPill(
                                    text = label,
                                    selected = state.typeFilter == filterKey,
                                    onClick = { viewModel.onTypeFilterChange(filterKey) },
                                    modifier = Modifier.testTag("wallet_filter_$filterKey"),
                                )
                            }
                        }
                    }

                    if (filteredActive.isEmpty() && state.activeWallets.isNotEmpty()) {
                        item(key = "wallet_filter_empty") {
                            EZEmptyState(
                                icon = WalletIcon,
                                title = "No matching wallets",
                                subtitle = "Try clearing your search or choosing a different wallet type filter.",
                                primaryActionLabel = "Reset filters",
                                onPrimaryAction = {
                                    viewModel.onSearchChange("")
                                    viewModel.onTypeFilterChange("all")
                                },
                                compact = true,
                                testTag = "wallets_filtered_empty",
                            )
                        }
                    } else {
                        items(filteredActive, key = { it.id }) { wallet ->
                            val metrics = state.walletMetrics[wallet.id] ?: WalletMetrics()
                            WalletCardItem(
                                wallet = wallet,
                                metrics = metrics,
                                isReadOnly = wallet.id in readOnlyWalletIds,
                                onClick = { viewModel.openDetail(wallet.id) },
                            )
                        }
                    }

                    if (state.archivedWallets.isNotEmpty()) {
                        item(key = "archived_section") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppleSectionHeader(
                                    title = "Archived wallets (${state.archivedWallets.size})",
                                    trailingLabel = if (state.showArchived) "Hide" else "Show",
                                    onTrailingClick = viewModel::toggleShowArchived,
                                    modifier = Modifier.testTag("wallets_archived_header"),
                                )
                                AnimatedVisibility(visible = state.showArchived) {
                                    AppleGroupedList {
                                        state.archivedWallets.forEachIndexed { index, archived ->
                                            if (index > 0) AppleHairlineDivider()
                                            AppleListRow(
                                                title = archived.name,
                                                subtitle = "${walletTypeLabel(archived.type)} · ${money(archived.currency, archived.balance, prefs)}",
                                                leading = {
                                                    AppleIconBadge(
                                                        icon = walletIconFor(archived.type),
                                                        tint = scheme.onSurfaceVariant,
                                                        containerColor = scheme.surfaceVariant.copy(alpha = 0.7f),
                                                    )
                                                },
                                                trailing = {
                                                    Pressable(
                                                        onClick = { viewModel.restoreWallet(archived.id) },
                                                        modifier = Modifier.testTag("wallet_restore_${archived.id}"),
                                                    ) {
                                                        AppleStatusPill(
                                                            text = "Restore",
                                                            color = colors.accentStrong,
                                                            backgroundColor = colors.accentSoft,
                                                        )
                                                    }
                                                },
                                                onClick = { viewModel.openDetail(archived.id) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (!state.isLoading && state.error == null) {
        HubPillFab(
            label = "Add wallet",
            onClick = {
                capGate.requestCreate(CapKind.WALLETS, state.activeWallets.size, access, viewModel::openCreate)
            },
            testTag = "wallets_pill_fab",
        )
    }
    }

    CapGateDialogHost(state = capGate, access = access)

    // Sheet 1: Wallet Detail Sheet
    state.selectedWallet?.let { wallet ->
        val metrics = state.walletMetrics[wallet.id] ?: WalletMetrics()
        ModalBottomSheet(
            onDismissRequest = viewModel::closeDetail,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            WalletDetailSheet(
                wallet = wallet,
                metrics = metrics,
                isReadOnly = wallet.id in readOnlyWalletIds,
                onEdit = { viewModel.openEdit(wallet) },
                onSetBudget = { viewModel.openSetBudget(wallet) },
                onTransfer = if (wallet.isActive) {
                    {
                        viewModel.closeDetail()
                        onTransferWallet(wallet)
                    }
                } else null,
                onDelete = { viewModel.requestDelete(wallet.id) },
                onRestore = {
                    viewModel.restoreWallet(wallet.id)
                    viewModel.closeDetail()
                },
                onClose = viewModel::closeDetail,
            )
        }
    }

    // Overlapping Sheet: Set Monthly Budget
    if (state.showSetBudget) {
        state.budgetWallet?.let { wallet ->
            SetWalletBudgetSheet(
                wallet = wallet,
                state = state,
                onAmountChange = viewModel::onBudgetAmountChange,
                onSave = viewModel::saveWalletBudget,
                onCancel = viewModel::closeSetBudget,
            )
        }
    }

    // Sheet 2: Create / Edit Wallet Sheet
    if (state.showCreate) {
        CreateEditWalletSheet(state = state, viewModel = viewModel)
    }

    // Delete Confirmation Modal
    state.deleteTargetWallet?.let { target ->
        val linkedCount = state.walletMetrics[target.id]?.linkedTransactionCount ?: 0
        WalletDeleteConfirmModal(
            wallet = target,
            linkedTransactionCount = linkedCount,
            isBusy = state.isDeleting,
            onArchive = { viewModel.confirmDelete(com.ezfinance.app.data.repository.WalletDeleteMode.ARCHIVE) },
            onDeleteUnlink = { viewModel.confirmDelete(com.ezfinance.app.data.repository.WalletDeleteMode.DELETE_UNLINK) },
            onDeleteAll = { viewModel.confirmDelete(com.ezfinance.app.data.repository.WalletDeleteMode.DELETE_ALL) },
            onDismiss = viewModel::cancelDelete,
        )
    }
}

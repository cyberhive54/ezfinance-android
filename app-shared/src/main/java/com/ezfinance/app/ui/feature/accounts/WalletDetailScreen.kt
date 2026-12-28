package com.ezfinance.app.ui.feature.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.walletTypeGroup
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ArrowInIcon
import com.ezfinance.app.ui.common.ArrowOutIcon
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.EditIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.feature.pro.CapGateDialogHost
import com.ezfinance.app.ui.feature.pro.CapReadOnlyNotice
import com.ezfinance.app.ui.feature.pro.CapReadOnlyPill
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.readOnlyCapIds
import com.ezfinance.app.ui.feature.pro.rememberCapGateState
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule

@Composable
internal fun WalletDetailRoute(
    viewModel: AccountsViewModel,
    initialWalletId: String,
    onBack: () -> Unit,
    onTransferWallet: (Account) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val prefs = LocalFormatPreferences.current
    val access = LocalEffectiveAccess.current
    val capGate = rememberCapGateState()
    val readOnlyWalletIds = remember(state.activeWallets, access) {
        readOnlyCapIds(access, CapKind.WALLETS, state.activeWallets.map { it.id })
    }
    var initialised by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.setDefaultCurrency(prefs.defaultCurrency)
        viewModel.load()
    }
    LaunchedEffect(initialWalletId) {
        if (initialWalletId.isNotBlank()) viewModel.openDetail(initialWalletId)
        initialised = true
    }
    LaunchedEffect(state.selectedWalletId, state.isLoading, state.accounts) {
        if (!initialised || state.isLoading) return@LaunchedEffect
        if (state.deleteTargetId != null) return@LaunchedEffect
        if (state.selectedWallet == null && state.accounts.isNotEmpty()) onBack()
        if (state.selectedWalletId == null) onBack()
    }

    val wallet = state.selectedWallet
    if (wallet == null) {
        Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        return
    }
    val metrics = state.walletMetrics[wallet.id] ?: WalletMetrics()
    val isReadOnly = wallet.id in readOnlyWalletIds
    val hidden = WalletBalanceVisibility.hidden

    WalletDetailScreen(
        wallet = wallet,
        metrics = metrics,
        accounts = state.accounts,
        isReadOnly = isReadOnly,
        hidden = hidden,
        onBack = onBack,
        onSwitchWallet = viewModel::openDetail,
        onEdit = { viewModel.openEdit(wallet) },
        onSetBudget = { viewModel.openSetBudget(wallet) },
        onTransfer = if (wallet.isActive) {
            { onTransferWallet(wallet) }
        } else null,
        onDelete = { viewModel.requestDelete(wallet.id) },
        onRestore = { viewModel.restoreWallet(wallet.id) },
        modifier = modifier,
    )

    CapGateDialogHost(state = capGate, access = access)

    if (state.showSetBudget) {
        state.budgetWallet?.let { budgetWallet ->
            SetWalletBudgetSheet(
                wallet = budgetWallet,
                state = state,
                onAmountChange = viewModel::onBudgetAmountChange,
                onSave = viewModel::saveWalletBudget,
                onCancel = viewModel::closeSetBudget,
            )
        }
    }
    if (state.showCreate) {
        CreateEditWalletSheet(state = state, viewModel = viewModel)
    }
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

@Composable
internal fun WalletDetailScreen(
    wallet: Account,
    metrics: WalletMetrics,
    accounts: List<Account>,
    isReadOnly: Boolean,
    hidden: Boolean,
    onBack: () -> Unit,
    onSwitchWallet: (String) -> Unit,
    onEdit: () -> Unit,
    onSetBudget: () -> Unit,
    onTransfer: (() -> Unit)?,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme
    var switcherOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }

    Column(
        modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            // Back pill
            Row(
                Modifier
                    .align(Alignment.CenterStart)
                    .height(44.dp)
                    .clip(Capsule())
                    .background(scheme.surface)
                    .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.8f), Capsule())
                    .clickable(onClick = onBack)
                    .testTag("wallet_detail_back")
                    .padding(start = 8.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = SharedIcons.ChevronDown,
                    contentDescription = "Back to Wallets",
                    tint = scheme.onSurface,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = 90f },
                )
                Text(
                    text = "Wallets",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
            }

            // Center wallet switcher pill
            Box(Modifier.align(Alignment.Center)) {
                Row(
                    Modifier
                        .height(40.dp)
                        .widthIn(max = 190.dp)
                        .clip(Capsule())
                        .background(scheme.surface)
                        .border(1.dp, colors.accent.copy(alpha = 0.24f), Capsule())
                        .clickable { switcherOpen = true }
                        .testTag("wallet_detail_switcher")
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = wallet.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        imageVector = SharedIcons.ChevronDown,
                        contentDescription = "Switch wallet",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { rotationZ = if (switcherOpen) 180f else 0f },
                    )
                }
                DropdownMenu(
                    expanded = switcherOpen,
                    onDismissRequest = { switcherOpen = false },
                ) {
                    accounts.forEach { option ->
                        val selected = option.id == wallet.id
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option.name,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                WalletTypeBadge(
                                    type = option.type,
                                    isDefaultCash = option.isDefaultCash,
                                    size = 24.dp,
                                    iconSize = 13.dp,
                                    cornerRadius = 7.dp,
                                )
                            },
                            trailingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = SharedIcons.Check,
                                        contentDescription = "Selected",
                                        tint = colors.accentStrong,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else if (!option.isActive) {
                                {
                                    Text(
                                        text = "Archived",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            } else null,
                            onClick = {
                                switcherOpen = false
                                if (!selected) onSwitchWallet(option.id)
                            },
                            modifier = Modifier.testTag("wallet_switch_${option.id}"),
                        )
                    }
                }
            }

            // Right three-dot menu
            Box(Modifier.align(Alignment.CenterEnd)) {
                Pressable(
                    onClick = { moreOpen = true },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(scheme.surface)
                        .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.8f), CircleShape)
                        .testTag("wallet_detail_more"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = SharedIcons.MoreVert,
                            contentDescription = "Wallet options",
                            tint = scheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                DropdownMenu(
                    expanded = moreOpen,
                    onDismissRequest = { moreOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit wallet") },
                        leadingIcon = {
                            Icon(EditIcon, contentDescription = null, modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                        },
                        enabled = !isReadOnly,
                        onClick = {
                            moreOpen = false
                            onEdit()
                        },
                        modifier = Modifier.testTag("wallet_more_edit"),
                    )
                    DropdownMenuItem(
                        text = { Text(if (metrics.monthlyBudget != null) "Edit budget" else "Set budget") },
                        leadingIcon = {
                            Icon(ChartIcon, contentDescription = null, modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                        },
                        onClick = {
                            moreOpen = false
                            onSetBudget()
                        },
                        modifier = Modifier.testTag("wallet_more_budget"),
                    )
                    if (wallet.isActive && onTransfer != null) {
                        DropdownMenuItem(
                            text = { Text("Transfer money") },
                            leadingIcon = {
                                Icon(SharedIcons.ArrowOutRight, contentDescription = null, modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                            },
                            onClick = {
                                moreOpen = false
                                onTransfer()
                            },
                            modifier = Modifier.testTag("wallet_more_transfer"),
                        )
                    }
                    HorizontalDivider(thickness = 0.7.dp, color = scheme.outlineVariant.copy(alpha = 0.5f))
                    if (wallet.isDefaultCash) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Default Cash wallet is system-protected and can't be deleted.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            },
                            enabled = false,
                            onClick = {},
                        )
                    } else {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Delete wallet",
                                    color = colors.destructive,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                            leadingIcon = {
                                Icon(SharedIcons.Trash, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.destructive)
                            },
                            onClick = {
                                moreOpen = false
                                onDelete()
                            },
                            modifier = Modifier.testTag("wallet_more_delete"),
                        )
                    }
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Meta + status pills
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${walletTypeSummary(wallet.type, walletProvider(wallet))} · ${currencySymbolLabel(wallet.currency, prefs.numberLocale)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 12.5.sp,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (wallet.isDefaultCash) AppleStatusPill(text = "Default Cash")
                    if (!wallet.includeInBalance) {
                        AppleStatusPill(
                            text = "Excluded",
                            color = scheme.onSurfaceVariant,
                            backgroundColor = scheme.surfaceVariant.copy(alpha = 0.75f),
                        )
                    }
                    if (!wallet.isActive) {
                        AppleStatusPill(
                            text = "Archived",
                            color = scheme.onSurfaceVariant,
                            backgroundColor = scheme.surfaceVariant.copy(alpha = 0.75f),
                        )
                    }
                }
            }

            if (isReadOnly) {
                CapReadOnlyNotice(modifier = Modifier.testTag("wallet_read_only_notice"))
            }

            val negative = wallet.balance < 0.0
            AppleHeroCard(accentColor = if (negative) colors.destructive else colors.accent) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    WalletTypeBadge(
                        type = wallet.type,
                        isDefaultCash = wallet.isDefaultCash,
                        size = 46.dp,
                        iconSize = 23.dp,
                        cornerRadius = 15.dp,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Current balance",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = walletMoney(wallet.currency, wallet.balance, prefs, hidden),
                            fontSize = 30.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (negative) colors.destructive else scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val inc = metrics.monthlyIncome
                    val exp = metrics.monthlyExpense
                    MetricMiniCard(
                        label = "Month income",
                        amount = when {
                            hidden -> "••••••"
                            inc > 0.0 -> "+${walletMoney(wallet.currency, inc, prefs)}"
                            else -> walletMoney(wallet.currency, 0.0, prefs)
                        },
                        tint = if (!hidden && inc > 0.0) colors.success else scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    MetricMiniCard(
                        label = "Month expense",
                        amount = when {
                            hidden -> "••••••"
                            exp > 0.0 -> "−${walletMoney(wallet.currency, exp, prefs)}"
                            else -> walletMoney(wallet.currency, 0.0, prefs)
                        },
                        tint = if (!hidden && exp > 0.0) scheme.onSurface else scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (!wallet.isActive) {
                EZButton(
                    text = "Restore wallet",
                    onClick = onRestore,
                    modifier = Modifier.testTag("wallet_detail_restore_btn"),
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WalletActionTile(
                    label = "Edit",
                    icon = EditIcon,
                    enabled = !isReadOnly,
                    onClick = onEdit,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallet_detail_edit_btn"),
                )
                WalletActionTile(
                    label = if (metrics.monthlyBudget != null) "Edit budget" else "Set budget",
                    icon = ChartIcon,
                    enabled = true,
                    onClick = onSetBudget,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallet_detail_set_budget_btn"),
                )
                WalletActionTile(
                    label = "Transfer",
                    icon = SharedIcons.ArrowOutRight,
                    enabled = wallet.isActive && onTransfer != null,
                    onClick = { onTransfer?.invoke() },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallet_detail_transfer_btn"),
                )
            }

            metrics.monthlyBudget?.let { budget ->
                WalletDetailBudgetCard(
                    currency = wallet.currency,
                    budgetItem = budget,
                    hidden = hidden,
                    onClick = onSetBudget,
                )
            }

            Text(
                text = "Recent transactions",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
            if (metrics.recentTransactions.isEmpty()) {
                AppleGroupedList {
                    AppleListRow(
                        title = "No transactions yet",
                        subtitle = "Transactions for this wallet will appear here.",
                        leading = {
                            AppleIconBadge(
                                icon = ReceiptIcon,
                                tint = scheme.onSurfaceVariant,
                                containerColor = scheme.surfaceVariant.copy(alpha = 0.65f),
                            )
                        },
                    )
                }
            } else {
                AppleGroupedList {
                    metrics.recentTransactions.forEachIndexed { index, tx ->
                        if (index > 0) AppleHairlineDivider(startInset = 64.dp)
                        RecentTransactionRow(tx = tx, hidden = hidden)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun WalletActionTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Pressable(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.alpha(if (enabled) 1f else 0.45f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .clip(shape)
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), shape)
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AppleIconBadge(
                icon = icon,
                tint = colors.accentStrong,
                containerColor = colors.accentSoft,
                size = 34.dp,
                iconSize = 18.dp,
                cornerRadius = 11.dp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WalletDetailBudgetCard(
    currency: String,
    budgetItem: BudgetItem,
    hidden: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme
    val spent = budgetItem.spent
    val amount = budgetItem.budget.amount
    val over = spent > amount
    val near = !over && budgetItem.percent >= 85.0
    val barColor = when {
        over -> colors.destructive
        near -> colors.warning
        else -> colors.accent
    }
    val shape = RoundedCornerShape(20.dp)
    val percentInt = budgetItem.percent.toInt()
    Pressable(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wallet_detail_budget_card"),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), shape)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BudgetRing(
                    percent = if (hidden) 0 else percentInt,
                    color = barColor,
                    label = if (hidden) "••" else "$percentInt%",
                )
                Column(Modifier.weight(1f)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Monthly Budget",
                            fontSize = 14.5.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = when {
                                hidden -> "••••••"
                                over -> "Over by ${walletMoney(currency, spent - amount, prefs)}"
                                else -> "${walletMoney(currency, budgetItem.remaining, prefs)} left"
                            },
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (over) colors.destructive else colors.success,
                            maxLines = 1,
                            modifier = Modifier,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${walletMoney(currency, spent, prefs, hidden)} of ${walletMoney(currency, amount, prefs, hidden)}",
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricMiniCard(
    label: String,
    amount: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.45f))
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            amount,
            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RecentTransactionRow(
    tx: TransactionRow,
    hidden: Boolean,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme
    val isIn = tx.direction == "in"
    val title = tx.description.ifBlank { tx.notes ?: "Transaction" }
    val sign = if (isIn) "+" else "−"
    val amount = if (hidden) "••••••" else "$sign${walletMoney(tx.currency, tx.amount, prefs)}"

    AppleListRow(
        title = title,
        subtitle = formatDateIso(tx.date, prefs),
        leading = {
            AppleIconBadge(
                icon = if (isIn) ArrowInIcon else ArrowOutIcon,
                tint = if (isIn) colors.success else scheme.onSurfaceVariant,
                containerColor = if (isIn) colors.success.copy(alpha = 0.12f) else scheme.surfaceVariant.copy(alpha = 0.65f),
            )
        },
        trailing = {
            Text(
                text = amount,
                style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                fontWeight = FontWeight.SemiBold,
                color = if (isIn) colors.success else scheme.onSurface,
                maxLines = 1,
            )
        },
    )
}

package com.ezfinance.app.ui.feature.transactions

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.ezfinance.app.data.capture.VoiceParse
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.repository.TransactionItem
import com.ezfinance.app.data.repository.TransferSummaryItem
import com.ezfinance.app.data.repository.TxOrigin
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ArrowInIcon
import com.ezfinance.app.ui.common.ArrowOutIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.EmptyStateSuggestion
import com.ezfinance.app.ui.common.GlassPill
import com.ezfinance.app.ui.common.HubPillFab
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.PlusIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.common.SlidersIcon
import com.ezfinance.app.ui.common.SwapIcon
import com.ezfinance.app.ui.common.TagIcon
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule

@Composable
private fun TransactionsHeroSummary(
    items: List<TransactionItem>,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme

    val nonTransfer = remember(items) {
        items.filter {
            !it.isTransfer && (it.origin == TxOrigin.PERSONAL || it.origin == TxOrigin.SHARED)
        }
    }
    val transferCount = remember(items) { buildTransferCount(items) }
    val incomeByCurrency = remember(nonTransfer) {
        nonTransfer.filter { it.direction == "in" }.groupBy { it.currency }.mapValues { (_, list) -> list.sumOf { it.amount } }
    }
    val expenseByCurrency = remember(nonTransfer) {
        nonTransfer.filter { it.direction == "out" }.groupBy { it.currency }.mapValues { (_, list) -> list.sumOf { it.amount } }
    }

    AppleHeroCard(accentColor = colors.accent) {
        Column {
            Text(
                "Cash flow",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Text(
                "${nonTransfer.size} entries · $transferCount ${if (transferCount == 1) "transfer" else "transfers"}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowStatPill(
                label = "Income",
                amountText = if (incomeByCurrency.isEmpty()) money(prefs.defaultCurrency, 0.0, prefs)
                else incomeByCurrency.entries.joinToString(" · ") { "+${money(it.key, it.value, prefs)}" },
                tint = colors.success,
                modifier = Modifier.weight(1f),
            )
            FlowStatPill(
                label = "Expense",
                amountText = if (expenseByCurrency.isEmpty()) money(prefs.defaultCurrency, 0.0, prefs)
                else expenseByCurrency.entries.joinToString(" · ") { "−${money(it.key, it.value, prefs)}" },
                tint = colors.destructive,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun buildTransferCount(items: List<TransactionItem>): Int {
    val txs = items.filter { it.isTransfer || it.isBalanceAdjustment }
    if (txs.isEmpty()) return 0
    return com.ezfinance.app.data.repository.buildTransferSummaries(txs).size
}

@Composable
private fun FlowStatPill(
    label: String,
    amountText: String,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        Text(
            amountText,
            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
            fontWeight = FontWeight.Bold,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TransactionSearchRow(
    query: String,
    onQueryChange: (String) -> Unit,
    activeFilterCount: Int,
    onOpenFilters: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            placeholder = { Text("Search description or note…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotBlank()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = scheme.surfaceVariant.copy(alpha = 0.22f),
                unfocusedContainerColor = scheme.surfaceVariant.copy(alpha = 0.16f),
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.4f),
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("tx_search_input"),
        )
        Pressable(
            onClick = onOpenFilters,
            modifier = Modifier.testTag("tx_open_filters_btn"),
        ) {
            Row(
                Modifier
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (activeFilterCount > 0) colors.accentSoft else scheme.surfaceVariant.copy(alpha = 0.35f))
                    .border(
                        1.dp,
                        if (activeFilterCount > 0) colors.accent else scheme.outlineVariant.copy(alpha = 0.4f),
                        RoundedCornerShape(16.dp),
                    )
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    SlidersIcon,
                    contentDescription = "Filters",
                    tint = if (activeFilterCount > 0) colors.accentStrong else scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                if (activeFilterCount > 0) {
                    Text(
                        "$activeFilterCount",
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = colors.accentStrong,
                    )
                }
            }
        }
    }
}

@Composable
private fun TransactionRowCard(
    item: TransactionItem,
    accounts: Map<String, AccountRow>,
    categories: Map<String, CategoryRow>,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme

    val wallet = item.accountId?.let { accounts[it] }
    val peerWallet = item.transferPeerAccountId?.let { accounts[it] }
    val category = item.categoryId?.let { categories[it] }

    val badgeColor = when {
        item.isTransfer || item.isBalanceAdjustment -> colors.accentStrong
        item.direction == "in" -> colors.success
        else -> colors.destructive
    }
    val icon = when {
        item.isTransfer || item.isBalanceAdjustment -> SwapIcon
        item.direction == "in" -> ArrowInIcon
        else -> ArrowOutIcon
    }
    val catColor = category?.let { resolvePlanningColor(it.color, badgeColor) } ?: badgeColor
    val catIcon = category?.let { planningIconForKey(it.icon, icon) } ?: icon
    val sourceBadge = when (item.origin) {
        TxOrigin.LEDGER -> "Ledger"
        TxOrigin.SHARED -> item.sourceGroupName?.let { "Shared · $it" } ?: "Shared"
        TxOrigin.SETTLEMENT -> item.sourceGroupName?.let { "Settlement · $it" } ?: "Settlement"
        TxOrigin.PERSONAL -> null
    }

    Pressable(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tx_row_${item.id}"),
    ) {
        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleIconBadge(
                    icon = if (item.isTransfer || item.isBalanceAdjustment || category == null) icon else catIcon,
                    tint = if (category != null && !item.isTransfer) catColor else badgeColor,
                    containerColor = (if (category != null && !item.isTransfer) catColor else badgeColor).copy(alpha = 0.13f),
                    size = 42.dp,
                    iconSize = 20.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.description,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitleText = buildString {
                        if (sourceBadge != null) append("$sourceBadge · ")
                        append(formatDateIso(item.date, prefs))
                        if (item.isTransfer && wallet != null && peerWallet != null) {
                            val pairText = if (item.direction == "out") "${wallet.name} → ${peerWallet.name}" else "${peerWallet.name} → ${wallet.name}"
                            append(" · $pairText")
                        } else if (wallet != null) {
                            append(" · ${wallet.name}")
                        }
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val sign = if (item.direction == "in") "+" else "−"
                    Text(
                        text = "$sign${money(item.currency, item.amount, prefs)}",
                        style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                    )
                    if (category != null) {
                        Text(
                            text = category.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            val showBadges = sourceBadge != null || item.isTransfer || item.isBalanceAdjustment || item.hasAttachment || !item.notes.isNullOrBlank()
            if (showBadges) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (sourceBadge != null) {
                        AppleStatusPill(
                            text = sourceBadge,
                            color = colors.accentStrong,
                            backgroundColor = colors.accentSoft,
                        )
                    }
                    when {
                        item.isBalanceAdjustment -> AppleStatusPill(text = "Adjustment", color = colors.warning, backgroundColor = colors.warning.copy(alpha = 0.14f))
                        item.isSavingsTransfer -> AppleStatusPill(text = "Savings")
                        item.isLoanTransfer -> AppleStatusPill(text = "Loan")
                        item.isTransfer && item.origin == TxOrigin.PERSONAL -> AppleStatusPill(text = "Transfer")
                    }
                    if (item.hasAttachment) {
                        Row(
                            Modifier
                                .clip(Capsule())
                                .background(colors.accentSoft)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(ReceiptIcon, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(12.dp))
                            Text("Receipt", style = MaterialTheme.typography.labelSmall, color = colors.accentStrong)
                        }
                    }
                    if (!item.notes.isNullOrBlank()) {
                        Text(
                            item.notes,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferSummaryCard(
    summary: TransferSummaryItem,
    accounts: Map<String, AccountRow>,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme
    val item = summary.primary
    val fromName = summary.fromAccountId?.let { accounts[it]?.name } ?: "External"
    val toName = summary.toAccountId?.let { accounts[it]?.name } ?: "External"
    val isCrossCurrency = summary.sentCurrency != summary.receivedCurrency

    val titleLine = when {
        item.isBalanceAdjustment -> item.description
        item.isSavingsTransfer -> item.description
        item.isLoanTransfer -> item.description
        summary.fromAccountId != null && summary.toAccountId != null -> "$fromName → $toName"
        else -> item.description
    }

    Pressable(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tx_transfer_card_${item.id}"),
    ) {
        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleIconBadge(
                    icon = SwapIcon,
                    tint = colors.accentStrong,
                    containerColor = colors.accentSoft,
                    size = 42.dp,
                    iconSize = 20.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = titleLine,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${formatDateIso(item.date, prefs)} · ${item.description}",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = money(summary.sentCurrency, summary.sentAmount, prefs),
                        style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    if (isCrossCurrency) {
                        Text(
                            text = "→ ${money(summary.receivedCurrency, summary.receivedAmount, prefs)}",
                            style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentStrong,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val tag = when {
                    item.isBalanceAdjustment -> "Balance adjustment"
                    item.isSavingsTransfer -> "Savings transfer"
                    item.isLoanTransfer -> "Loan wallet link"
                    summary.peer != null -> "Paired transfer"
                    else -> "Transfer"
                }
                AppleStatusPill(text = tag)
                if (item.hasAttachment) {
                    AppleStatusPill(text = "Receipt")
                }
            }
        }
    }
}

@Composable
fun TransactionsScreen(
    viewModel: TransactionsViewModel,
    modifier: Modifier = Modifier,
    voicePrefill: VoiceParse? = null,
    onVoiceConsumed: () -> Unit = {},
    initialDirection: String? = null,
    onDirectionConsumed: () -> Unit = {},
    initialCategory: String? = null,
    onCategoryConsumed: () -> Unit = {},
    initialEditId: String? = null,
    onEditConsumed: () -> Unit = {},
    initialTransferAccountId: String? = null,
    onTransferConsumed: () -> Unit = {},
    onSpeakAgain: () -> Unit = {},
    onCreateSplit: (VoiceParse) -> Unit = {},
    onNavigate: (String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val spacing = LocalAppSpacing.current
    LaunchedEffect(Unit) { viewModel.load() }

    LaunchedEffect(voicePrefill) {
        if (voicePrefill != null) {
            viewModel.openPrefilled(
                description = voicePrefill.merchant ?: voicePrefill.contactName ?: voicePrefill.note ?: "",
                amount = voicePrefill.amount,
                direction = voicePrefill.direction,
                date = voicePrefill.date.orEmpty(),
                categoryHint = voicePrefill.categoryHint,
            )
            onVoiceConsumed()
        }
    }
    LaunchedEffect(initialDirection) {
        if (initialDirection != null) {
            if (initialDirection == "transfer") {
                viewModel.onHubTab(TxHubTab.TRANSFERS)
            } else {
                viewModel.onHubTab(TxHubTab.TRANSACTIONS)
                viewModel.onDirectionFilter(initialDirection)
            }
            onDirectionConsumed()
        }
    }
    LaunchedEffect(initialCategory) {
        if (initialCategory != null) {
            viewModel.onHubTab(TxHubTab.TRANSACTIONS)
            viewModel.onCategoryFilter(initialCategory)
            onCategoryConsumed()
        }
    }
    LaunchedEffect(initialEditId, state.allItems) {
        val editId = initialEditId ?: return@LaunchedEffect
        val item = state.allItems.firstOrNull { it.id == editId } ?: return@LaunchedEffect
        viewModel.openEdit(item)
        onEditConsumed()
    }
    LaunchedEffect(initialTransferAccountId, state.accounts) {
        val fromId = initialTransferAccountId ?: return@LaunchedEffect
        if (state.accounts.isNotEmpty()) {
            viewModel.openAdd(defaultTab = TxFormTab.TRANSFER, prefillFromAccountId = fromId)
            onTransferConsumed()
        }
    }

    val accountMap = remember(state.accounts) { state.accounts.associateBy { it.id } }
    val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    Box(modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = spacing.pageMargin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            state.isLoading -> EZSkeleton(rows = 5)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.allItems.isEmpty() -> {
                EZEmptyState(
                    icon = ArrowOutIcon,
                    title = "No transactions yet",
                    subtitle = "Log an expense, income, or wallet transfer—everything works 100% offline.",
                    primaryActionLabel = "Add transaction",
                    onPrimaryAction = { viewModel.openAdd(TxFormTab.EXPENSE) },
                    secondaryActionLabel = if (state.accounts.size >= 2) "New transfer" else null,
                    onSecondaryAction = if (state.accounts.size >= 2) {
                        { viewModel.openAdd(TxFormTab.TRANSFER) }
                    } else null,
                    suggestions = listOf(
                        EmptyStateSuggestion(
                            label = "Log expense",
                            onClick = { viewModel.openAdd(TxFormTab.EXPENSE) },
                            testTag = "tx_empty_expense",
                        ),
                        EmptyStateSuggestion(
                            label = "Log income",
                            onClick = { viewModel.openAdd(TxFormTab.INCOME) },
                            testTag = "tx_empty_income",
                        ),
                    ),
                    testTag = "transactions_empty_state",
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "tx_hero") {
                        TransactionsHeroSummary(items = state.allItems)
                    }

                    item(key = "tx_hub_tabs") {
                        AppleSegmentedControl(
                            options = listOf(TxHubTab.TRANSACTIONS, TxHubTab.TRANSFERS),
                            selected = state.hubTab,
                            onSelect = viewModel::onHubTab,
                            label = { tab ->
                                when (tab) {
                                    TxHubTab.TRANSACTIONS -> "Transactions"
                                    TxHubTab.TRANSFERS -> "Transfers (${state.transferSummaries.size})"
                                }
                            },
                            modifier = Modifier.testTag("tx_hub_tab_selector"),
                        )
                    }

                    item(key = "tx_search") {
                        TransactionSearchRow(
                            query = state.query,
                            onQueryChange = viewModel::onQueryChange,
                            activeFilterCount = state.activeFilterCount,
                            onOpenFilters = { viewModel.setFiltersVisible(true) },
                        )
                    }

                    if (state.hubTab == TxHubTab.TRANSACTIONS) {
                        item(key = "tx_filter_chips") {
                            val chipOptions = listOf(
                                "all" to "All",
                                "out" to "Expense",
                                "in" to "Income",
                                "transfer" to "Transfers",
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tx_direction_chips"),
                            ) {
                                items(chipOptions, key = { it.first }) { (key, label) ->
                                    GlassPill(
                                        text = label,
                                        selected = state.direction == key,
                                        onClick = { viewModel.onDirectionFilter(key) },
                                        modifier = Modifier.testTag("tx_filter_chip_$key"),
                                    )
                                }
                            }
                        }
                    }

                    if (state.hasAnyFilter) {
                        item(key = "tx_active_filters") {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                val count = if (state.hubTab == TxHubTab.TRANSFERS) state.transferSummaries.size else state.visibleItems.size
                                Text(
                                    "$count matching ${if (count == 1) "entry" else "entries"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(
                                    onClick = viewModel::clearFilters,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Clear filters")
                                }
                            }
                        }
                    }

                    if (state.hubTab == TxHubTab.TRANSFERS) {
                        if (state.transferSummaries.isEmpty()) {
                            item(key = "tx_transfers_empty") {
                                EZEmptyState(
                                    icon = SwapIcon,
                                    title = "No transfers yet",
                                    subtitle = "Move funds between your wallets with automatic offline currency conversion.",
                                    primaryActionLabel = "New transfer",
                                    onPrimaryAction = { viewModel.openAdd(TxFormTab.TRANSFER) },
                                    compact = true,
                                    testTag = "tx_transfers_empty_state",
                                )
                            }
                        } else {
                            items(state.transferSummaries, key = { it.primary.id }) { summary ->
                                TransferSummaryCard(
                                    summary = summary,
                                    accounts = accountMap,
                                    onClick = {
                                        if (summary.primary.origin == TxOrigin.PERSONAL) {
                                            viewModel.openTransferDetail(summary)
                                        } else {
                                            onNavigate(com.ezfinance.app.ui.navigation.Routes.SHARED)
                                        }
                                    },
                                )
                            }
                        }
                    } else {
                        if (state.visibleItems.isEmpty()) {
                            item(key = "tx_filtered_empty") {
                                EZEmptyState(
                                    icon = ArrowOutIcon,
                                    title = "No matching transactions",
                                    subtitle = "No entries match your active search or filters.",
                                    primaryActionLabel = "Clear filters",
                                    onPrimaryAction = viewModel::clearFilters,
                                    secondaryActionLabel = "Add transaction",
                                    onSecondaryAction = { viewModel.openAdd(TxFormTab.EXPENSE) },
                                    compact = true,
                                    testTag = "transactions_filtered_empty_state",
                                )
                            }
                        } else {
                            items(state.visibleItems, key = { it.id }) { item ->
                                TransactionRowCard(
                                    item = item,
                                    accounts = accountMap,
                                    categories = categoryMap,
                                    onClick = {
                                        if (item.origin == TxOrigin.PERSONAL) {
                                            viewModel.openDetail(item)
                                        } else {
                                            onNavigate(com.ezfinance.app.ui.navigation.Routes.SHARED)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (!state.isLoading && state.error == null) {
        HubPillFab(
            label = "Add transaction",
            onClick = { viewModel.openAdd(defaultTab = TxFormTab.EXPENSE) },
            testTag = "transactions_pill_fab",
        )
    }
    }

    state.detailItem?.let { detailItem ->
        TransactionDetailSheet(
            item = detailItem,
            transferSummary = state.detailTransfer,
            accounts = state.accounts,
            categories = state.categories,
            onEdit = { viewModel.openEdit(detailItem) },
            onDuplicate = {
                val catName = detailItem.categoryId?.let { categoryMap[it]?.name }
                viewModel.closeDetail()
                viewModel.openPrefilled(
                    description = detailItem.description,
                    amount = detailItem.amount,
                    direction = detailItem.direction,
                    date = detailItem.date,
                    accountIdHint = detailItem.accountId,
                    categoryHint = catName,
                    categoryIdHint = detailItem.categoryId,
                    notesHint = detailItem.notes,
                )
            },
            onDelete = { viewModel.softDelete(detailItem.id) },
            onDismiss = viewModel::closeDetail,
        )
    }

    if (state.showFilters) {
        TransactionsFilterSheet(
            state = state,
            viewModel = viewModel,
            onDismiss = { viewModel.setFiltersVisible(false) },
        )
    }

    if (state.showAdd) {
        TransactionFormModalSheet(
            state = state,
            viewModel = viewModel,
            voiceParse = voicePrefill,
            onSpeakAgain = onSpeakAgain,
            onCreateSplit = onCreateSplit,
        )
    }
}

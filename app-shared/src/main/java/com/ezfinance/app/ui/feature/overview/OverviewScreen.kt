package com.ezfinance.app.ui.feature.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.repository.OverviewSnapshot
import com.ezfinance.app.data.sync.NostrRelayPool
import com.ezfinance.app.data.sync.OnlineSyncBannerState
import com.ezfinance.app.data.sync.OnlineSyncSummary
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleProgressBar
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ArrowInIcon
import com.ezfinance.app.ui.common.ArrowOutIcon
import com.ezfinance.app.ui.common.AnimatedIconSwap
import com.ezfinance.app.ui.common.AnimatedTextValue
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EmptyStateSuggestion
import com.ezfinance.app.ui.common.EyeIcon
import com.ezfinance.app.ui.common.EyeOffIcon
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.GroupPeopleIcon
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.MonthPickerDialog
import com.ezfinance.app.ui.common.MonthRow
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.common.RepeatIcon
import com.ezfinance.app.ui.common.SwapIcon
import com.ezfinance.app.ui.common.TargetIcon
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.shimmer
import com.ezfinance.app.ui.common.symbolMoney
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.navigation.Routes
import com.ezfinance.app.ui.theme.AppSpacing
import com.ezfinance.app.ui.theme.HomeSections
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.ezfinance.app.ui.theme.LocalMinimalMode
import com.kyant.shapes.Capsule
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Documents every Overview card's destination; informational cards stay explicit. */
object OverviewCards {
    val navigableRoutes: List<String> = listOf(
        Routes.ACCOUNTS,
        Routes.TRANSACTIONS,
        Routes.SHARED,
        Routes.BUDGET,
        Routes.GOALS,
        Routes.BILLS,
        Routes.SUBSCRIPTIONS,
    )
    val informational: List<String> = listOf("Balance pulse", "Unified activity feed")
}

/** Symbol-first money for Home cards (₹ for INR); falls back to code prefix. */
fun overviewMoney(values: Map<String, Double>, prefs: FormatPreferences, hidden: Boolean = false): String =
    symbolMoney(values, prefs, hidden)

fun overviewMoneySingle(currency: String, amount: Double, prefs: FormatPreferences, hidden: Boolean = false): String =
    overviewMoney(mapOf(currency to amount), prefs, hidden)

private fun signedMoney(currency: String, amount: Double, positive: Boolean, prefs: FormatPreferences, hidden: Boolean): String {
    if (hidden || prefs.masked) return overviewMoneySingle(currency, amount, prefs, hidden = true)
    val sign = if (positive) "+" else "−"
    return sign + overviewMoneySingle(currency, kotlin.math.abs(amount), prefs, hidden = false)
}

private fun monthShortLabel(month: YearMonth, prefs: FormatPreferences): String =
    month.format(DateTimeFormatter.ofPattern("MMM", Locale.forLanguageTag(prefs.numberLocale)))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(
    viewModel: OverviewViewModel,
    onNavigate: (String) -> Unit,
    onOpenTransactionsDir: (String) -> Unit = {},
    onOpenTransactionEdit: (String) -> Unit = {},
    sectionOrder: List<String> = HomeSections.defaultOrder,
    hiddenSections: Set<String> = emptySet(),
    privacyEnabled: Boolean = false,
    onTogglePrivacy: (() -> Unit)? = null,
    onOpenCustomizeHome: () -> Unit = {},
    onQuickAdd: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val syncSummary by NostrRelayPool.syncSummary.collectAsState()
    val prefs = LocalFormatPreferences.current
    val colors = LocalAppColors.current
    val spacing = LocalAppSpacing.current
    val minimalMode = LocalMinimalMode.current

    LaunchedEffect(Unit) { viewModel.load() }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    var showPicker by remember { mutableStateOf(false) }
    var activeFilter by remember { mutableStateOf(ActivityFilter.ALL) }
    val today = LocalDate.now()
    val currentMonth = YearMonth.from(today)
    val isCurrentMonth = state.month == currentMonth
    val amountsHidden = privacyEnabled || state.eyeHidden

    val dotColor = when {
        state.refreshFailed -> colors.destructive
        state.isStale -> colors.warning
        else -> colors.success
    }

    val visibleSections = remember(sectionOrder, hiddenSections, minimalMode) {
        sectionOrder.filter { id ->
            if (id in hiddenSections) return@filter false
            if (minimalMode && id in setOf(
                    HomeSections.WALLETS_STRIP,
                    HomeSections.QUICK_JUMP,
                    HomeSections.NEEDS_ATTENTION,
                    HomeSections.BUDGETS_GOALS,
                )
            ) {
                return@filter false
            }
            true
        }
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = viewModel::refresh,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = spacing.pageMargin),
    ) {
        when {
            state.isLoading && state.snapshot == null -> OverviewSkeleton(spacing)
            state.error != null && state.snapshot == null ->
                EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.snapshot == null -> Text("Nothing to show yet.", style = MaterialTheme.typography.bodyMedium)
            else -> {
                val snapshot = state.snapshot!!
                val feedEntries = remember(snapshot) {
                    buildUnifiedFeed(snapshot, Routes.TRANSACTIONS, Routes.SHARED)
                }
                val filteredFeed = remember(feedEntries, activeFilter) {
                    filterUnifiedFeed(feedEntries, activeFilter)
                }

                LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .testTag("home_feed_list"),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(spacing.sectionGap),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 104.dp),
                ) {
                    if (state.isStale || state.refreshFailed) {
                        item(key = "cache_banner") {
                            AppleGroupedCard(contentPadding = 12.dp) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        when {
                                            state.refreshFailed -> "Couldn't refresh · showing cached data${state.updatedLabel?.let { " from $it" } ?: ""}"
                                            else -> "Showing cached data · updated ${state.updatedLabel ?: ""}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick = viewModel::refresh,
                                        enabled = !state.isRefreshing,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Refresh")
                                    }
                                }
                            }
                        }
                    }

                    item(key = "month_switcher") {
                        MonthRow(
                            month = state.month,
                            currentMonth = currentMonth,
                            onPrev = { viewModel.stepMonth(-1) },
                            onNext = { viewModel.stepMonth(1) },
                            onOpenPicker = { showPicker = true },
                            right = {
                                IconButton(
                                    onClick = { onTogglePrivacy?.invoke() ?: viewModel.toggleEye() },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("home_privacy_eye_button"),
                                ) {
                                    AnimatedIconSwap(
                                        target = amountsHidden,
                                        modifier = Modifier.size(22.dp),
                                    ) { isHidden ->
                                        androidx.compose.material3.Icon(
                                            if (isHidden) EyeOffIcon else EyeIcon,
                                            contentDescription = if (isHidden) "Show amounts" else "Hide amounts",
                                            tint = if (isHidden) colors.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            },
                        )
                    }

                    if (syncSummary.state != OnlineSyncBannerState.IDLE) {
                        item(key = "home_sync_status") {
                            HomeSyncStatusCard(
                                summary = syncSummary,
                                onRetry = { NostrRelayPool.syncAllLiveGroups() },
                            )
                        }
                    }

                    visibleSections.forEach { sectionId ->
                        when (sectionId) {
                            HomeSections.BALANCE_PULSE -> item(key = sectionId) {
                                BalancePulseCard(
                                    snapshot = snapshot,
                                    prefs = prefs,
                                    hidden = amountsHidden,
                                    dotColor = dotColor,
                                    isCurrentMonth = isCurrentMonth,
                                    periodShort = monthShortLabel(state.month, prefs),
                                    spacing = spacing,
                                    onAccounts = { onNavigate(Routes.ACCOUNTS) },
                                    onIncome = { onOpenTransactionsDir("in") },
                                    onSpent = { onOpenTransactionsDir("out") },
                                )
                            }

                            HomeSections.WALLETS_STRIP -> item(key = sectionId) {
                                WalletsStripSection(
                                    snapshot = snapshot,
                                    prefs = prefs,
                                    hidden = amountsHidden,
                                    onWallets = { onNavigate(Routes.ACCOUNTS) },
                                )
                            }

                            HomeSections.QUICK_JUMP -> item(key = sectionId) {
                                QuickJumpRow(
                                    onWallets = { onNavigate(Routes.ACCOUNTS) },
                                    onBudgets = { onNavigate(Routes.BUDGET) },
                                    onGoals = { onNavigate(Routes.GOALS) },
                                    onBills = { onNavigate(Routes.BILLS) },
                                    onSubscriptions = { onNavigate(Routes.SUBSCRIPTIONS) },
                                )
                            }

                            HomeSections.NEEDS_ATTENTION -> item(key = sectionId) {
                                NeedsAttentionCard(
                                    snapshot = snapshot,
                                    prefs = prefs,
                                    hidden = amountsHidden,
                                    todayIso = today.toString(),
                                    onBills = { onNavigate(Routes.BILLS) },
                                    onSubscriptions = { onNavigate(Routes.SUBSCRIPTIONS) },
                                    onShared = { onNavigate(Routes.SHARED) },
                                    onInbox = { onNavigate(Routes.INBOX) },
                                    onAdjustBalance = viewModel::adjustBalanceForAlert,
                                    onDismissBalanceAlert = viewModel::dismissBalanceAlert,
                                )
                            }

                            HomeSections.BUDGETS_GOALS -> item(key = sectionId) {
                                BudgetsAndGoalsCard(
                                    snapshot = snapshot,
                                    prefs = prefs,
                                    hidden = amountsHidden,
                                    spacing = spacing,
                                    onBudgets = { onNavigate(Routes.BUDGET) },
                                    onGoals = { onNavigate(Routes.GOALS) },
                                )
                            }

                            HomeSections.ACTIVITY_FEED -> item(key = sectionId) {
                                UnifiedActivitySection(
                                    entries = filteredFeed,
                                    activeFilter = activeFilter,
                                    onSelectFilter = { activeFilter = it },
                                    prefs = prefs,
                                    hidden = amountsHidden,
                                    spacing = spacing,
                                    onOpenEntry = { entry ->
                                        if (entry.editTransactionId != null) {
                                            onOpenTransactionEdit(entry.editTransactionId)
                                        } else {
                                            onNavigate(entry.targetRoute)
                                        }
                                    },
                                    onViewAll = { onNavigate(Routes.TRANSACTIONS) },
                                    onQuickAdd = onQuickAdd,
                                    onNavigate = onNavigate,
                                )
                            }
                        }
                    }

                    // Quiet Customize Home footer action
                    item(key = "customize_home_footer") {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Pressable(
                                onClick = onOpenCustomizeHome,
                                modifier = Modifier.testTag("home_customize_button"),
                            ) {
                                Row(
                                    Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(Capsule())
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), Capsule())
                                        .padding(horizontal = 18.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = null,
                                        tint = colors.accentStrong,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        "Customize Home",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        MonthPickerDialog(
            current = state.month,
            selectedDay = if (isCurrentMonth) today.dayOfMonth else 1,
            today = today,
            weekStart = prefs.weekStart,
            numberLocale = prefs.numberLocale,
            onPick = { picked, _ ->
                showPicker = false
                viewModel.selectMonth(picked)
            },
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
private fun BalancePulseCard(
    snapshot: OverviewSnapshot,
    prefs: FormatPreferences,
    hidden: Boolean,
    dotColor: Color,
    isCurrentMonth: Boolean,
    periodShort: String,
    spacing: AppSpacing,
    onAccounts: () -> Unit,
    onIncome: () -> Unit,
    onSpent: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val kpis = snapshot.kpis
    val singleCurrency = kpis.incomeByCurrency.keys.singleOrNull()
    val savingsRate = if (singleCurrency != null && kpis.expensesByCurrency.keys == setOf(singleCurrency)) {
        val inc = kpis.incomeByCurrency[singleCurrency] ?: 0.0
        val spent = kpis.expensesByCurrency[singleCurrency] ?: 0.0
        if (inc > 0) (inc - spent) / inc * 100 else null
    } else {
        null
    }

    AppleHeroCard(
        accentColor = colors.accent,
        modifier = Modifier.testTag("home_balance_pulse"),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Total available balance",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (savingsRate != null) {
                AppleStatusPill(
                    text = "Saved ${"%.1f".format(Locale.US, savingsRate)}%",
                    color = if (savingsRate >= 0) colors.success else colors.warning,
                    backgroundColor = (if (savingsRate >= 0) colors.success else colors.warning).copy(alpha = 0.14f),
                )
                Spacer(Modifier.width(8.dp))
            }
            Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
        }

        Spacer(Modifier.height(spacing.inner))

        Pressable(onClick = onAccounts, modifier = Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                AnimatedTextValue(
                    text = overviewMoney(kpis.balanceByCurrency, prefs, hidden),
                    style = AppleTnumStyle.copy(
                        fontSize = 34.sp,
                        lineHeight = 40.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    ),
                    color = scheme.onSurface,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    contentAlignment = Alignment.CenterStart,
                )
            }
        }

        if (savingsRate == null && kpis.incomeByCurrency.isEmpty() && kpis.expensesByCurrency.isEmpty()) {
            Text(
                "Across ${snapshot.accounts.size} active wallet${if (snapshot.accounts.size == 1) "" else "s"} · ${if (isCurrentMonth) "This month" else periodShort}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        } else if (savingsRate != null) {
            Text(
                if (isCurrentMonth) "Month-to-date cash flow" else "$periodShort cash flow",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(spacing.cardPad))

        // Inflows (green) & Outflows (neutral primary — NEVER red!)
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.inner)) {
            FlowTile(
                label = "Income",
                amountText = overviewMoney(kpis.incomeByCurrency, prefs, hidden),
                icon = ArrowInIcon,
                iconTint = colors.success,
                amountColor = colors.success,
                modifier = Modifier
                    .weight(1f)
                    .testTag("home_income_tile"),
                onClick = onIncome,
            )
            FlowTile(
                label = "Spent",
                amountText = overviewMoney(kpis.expensesByCurrency, prefs, hidden),
                icon = ArrowOutIcon,
                iconTint = scheme.onSurfaceVariant,
                amountColor = scheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .testTag("home_spent_tile"),
                onClick = onSpent,
            )
        }
    }
}

@Composable
private fun FlowTile(
    label: String,
    amountText: String,
    icon: ImageVector,
    iconTint: Color,
    amountColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Pressable(onClick = onClick, modifier = modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceVariant.copy(alpha = 0.58f))
                .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppleIconBadge(
                icon = icon,
                tint = iconTint,
                containerColor = iconTint.copy(alpha = 0.14f),
                size = 32.dp,
                iconSize = 16.dp,
                cornerRadius = 10.dp,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AnimatedTextValue(
                    text = amountText,
                    style = AppleTnumStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = amountColor,
                )
            }
        }
    }
}

@Composable
private fun WalletsStripSection(
    snapshot: OverviewSnapshot,
    prefs: FormatPreferences,
    hidden: Boolean,
    onWallets: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("home_wallets_strip"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppleSectionHeader(
            title = "Wallets",
            trailingLabel = if (snapshot.accounts.isEmpty()) "Add wallet" else "Manage",
            onTrailingClick = onWallets,
        )
        if (snapshot.accounts.isEmpty()) {
            Pressable(onClick = onWallets, modifier = Modifier.testTag("home_wallets_empty")) {
                AppleGroupedCard(contentPadding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppleIconBadge(
                            icon = WalletIcon,
                            tint = colors.accentStrong,
                            containerColor = colors.accentSoft,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "No active wallets yet",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                "Add cash, bank, or card wallets to track live balances",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(snapshot.accounts, key = { it.id }) { wallet ->
                    Pressable(
                        onClick = onWallets,
                        modifier = Modifier.testTag("home_wallet_card_${wallet.id}"),
                    ) {
                        AppleGroupedCard(
                            modifier = Modifier.widthIn(min = 158.dp, max = 204.dp),
                            contentPadding = 14.dp,
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                AppleIconBadge(
                                    icon = WalletIcon,
                                    tint = colors.accentStrong,
                                    containerColor = colors.accentSoft,
                                    size = 32.dp,
                                    iconSize = 16.dp,
                                    cornerRadius = 9.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                AppleStatusPill(
                                    text = buildString {
                                        append(wallet.currency)
                                        if (!wallet.last4.isNullOrBlank()) append(" ··${wallet.last4}")
                                    },
                                    color = scheme.onSurfaceVariant,
                                    backgroundColor = scheme.surfaceVariant.copy(alpha = 0.8f),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                wallet.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            AnimatedTextValue(
                                text = wallet.amount?.let { overviewMoneySingle(wallet.currency, it, prefs, hidden) } ?: "Active",
                                style = AppleTnumStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                                color = if (wallet.amount == null) scheme.onSurfaceVariant else scheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickJumpRow(
    onWallets: () -> Unit,
    onBudgets: () -> Unit,
    onGoals: () -> Unit,
    onBills: () -> Unit,
    onSubscriptions: () -> Unit,
) {
    val jumps = listOf(
        Triple("wallets", "Wallets", WalletIcon to onWallets),
        Triple("budgets", "Budgets", ChartIcon to onBudgets),
        Triple("goals", "Goals", TargetIcon to onGoals),
        Triple("bills", "Bills", ReceiptIcon to onBills),
        Triple("subscriptions", "Subscriptions", RepeatIcon to onSubscriptions),
    )
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_quick_jump_row"),
    ) {
        items(jumps, key = { it.first }) { (id, label, iconAndAction) ->
            val (icon, action) = iconAndAction
            Pressable(
                onClick = action,
                modifier = Modifier.testTag("home_jump_$id"),
            ) {
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(Capsule())
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), Capsule())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = LocalAppColors.current.accentStrong,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

private data class HomeSyncVisual(
    val tint: Color,
    val background: Color,
    val icon: ImageVector,
    val title: String,
    val action: String,
)

@Composable
private fun HomeSyncStatusCard(
    summary: OnlineSyncSummary,
    onRetry: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val visual = when (summary.state) {
        OnlineSyncBannerState.SYNCING -> HomeSyncVisual(
            colors.accent, colors.accentSoft, Icons.Rounded.Refresh, "Syncing", "Please wait",
        )
        OnlineSyncBannerState.PENDING -> HomeSyncVisual(
            colors.warning, colors.warning.copy(alpha = 0.14f), Icons.Rounded.Refresh, "Sync pending", "Tap to retry",
        )
        OnlineSyncBannerState.OFFLINE -> HomeSyncVisual(
            colors.warning, colors.warning.copy(alpha = 0.14f), Icons.Rounded.Refresh, "No internet", "Tap to retry",
        )
        OnlineSyncBannerState.FAILED -> HomeSyncVisual(
            colors.destructive, colors.destructive.copy(alpha = 0.14f), Icons.Rounded.Refresh, "Sync failed", "Tap to retry",
        )
        OnlineSyncBannerState.SYNCED -> HomeSyncVisual(
            colors.success, colors.success.copy(alpha = 0.14f), Icons.Rounded.CheckCircle, "Synced", "Up to date",
        )
        OnlineSyncBannerState.IDLE -> return
    }
    Pressable(
        onClick = onRetry,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_sync_badge"),
    ) {
        AppleGroupedCard(contentPadding = 12.dp) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(visual.background),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = visual.icon,
                            contentDescription = visual.title,
                            tint = visual.tint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (summary.pendingCount > 0) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(visual.tint),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = summary.pendingCount.coerceAtMost(99).toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = visual.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = summary.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = visual.action,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = visual.tint,
                )
            }
        }
    }
}

@Composable
private fun NeedsAttentionCard(
    snapshot: OverviewSnapshot,
    prefs: FormatPreferences,
    hidden: Boolean,
    todayIso: String,
    onBills: () -> Unit,
    onSubscriptions: () -> Unit,
    onShared: () -> Unit,
    onInbox: () -> Unit = {},
    onAdjustBalance: (com.ezfinance.app.data.repository.BalanceAlertItem) -> Unit = {},
    onDismissBalanceAlert: (String) -> Unit = {},
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val bills = snapshot.dueBills
    val subs = snapshot.dueSubscriptions
    val balanceAlerts = snapshot.balanceAlerts
    val owedCount = snapshot.contacts.size + snapshot.groupNets.size
    val hasOverdueBill = bills.any { it.dueDate.isNotBlank() && it.dueDate < todayIso }
    val hasOverdueSub = subs.any { it.isOverdue }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppleSectionHeader(title = "Needs attention")

        if (bills.isEmpty() && subs.isEmpty() && owedCount == 0 && balanceAlerts.isEmpty()) {
            AppleGroupedCard(modifier = Modifier.testTag("home_needs_attention"), contentPadding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppleIconBadge(
                        icon = RepeatIcon,
                        tint = colors.success,
                        containerColor = colors.success.copy(alpha = 0.14f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "No overdue bills, renewals, or unsettled splits",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    AppleStatusPill(
                        text = "Caught up",
                        color = colors.success,
                        backgroundColor = colors.success.copy(alpha = 0.14f),
                    )
                }
            }
            return
        }

        AppleGroupedList(modifier = Modifier.testTag("home_needs_attention")) {
            var hasPrior = false
            balanceAlerts.forEach { alert ->
                if (hasPrior) AppleHairlineDivider(startInset = 64.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("home_attention_balance_${alert.walletId}"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppleIconBadge(
                            icon = WalletIcon,
                            tint = colors.warning,
                            containerColor = colors.warning.copy(alpha = 0.14f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Balance mismatch · ${alert.walletName}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                "Latest SMS: ${overviewMoneySingle(alert.currency, alert.smsBalance, prefs, hidden)} vs Wallet: ${overviewMoneySingle(alert.currency, alert.expectedBalance, prefs, hidden)}",
                                style = AppleTnumStyle.copy(fontSize = 12.sp),
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = { onAdjustBalance(alert) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("home_balance_adjust_${alert.walletId}"),
                        ) {
                            Text("Adjust balance", color = colors.accentStrong, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(
                            onClick = onInbox,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("home_balance_review_${alert.walletId}"),
                        ) {
                            Text("Review")
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = { onDismissBalanceAlert(alert.walletId) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("home_balance_dismiss_${alert.walletId}"),
                        ) {
                            Text("Dismiss", color = scheme.onSurfaceVariant)
                        }
                    }
                }
                hasPrior = true
            }
            if (bills.isNotEmpty()) {
                val nextBill = bills.first()
                val billTint = if (hasOverdueBill) colors.destructive else colors.warning
                Pressable(
                    onClick = onBills,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_attention_bills"),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppleIconBadge(
                            icon = Icons.Filled.DateRange,
                            tint = billTint,
                            containerColor = billTint.copy(alpha = 0.14f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${bills.size} bill${if (bills.size == 1) "" else "s"} ${if (hasOverdueBill) "overdue" else "due soon"}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                "Next: ${nextBill.name} · ${formatDateIso(nextBill.dueDate, prefs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (nextBill.amount != null && !nextBill.currency.isNullOrBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                overviewMoneySingle(nextBill.currency, nextBill.amount, prefs, hidden),
                                style = AppleTnumStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                                color = billTint,
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                hasPrior = true
            }

            if (subs.isNotEmpty()) {
                if (hasPrior) AppleHairlineDivider(startInset = 64.dp)
                val nextSub = subs.first()
                val subTint = if (hasOverdueSub) colors.destructive else colors.warning
                Pressable(
                    onClick = onSubscriptions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_attention_subscriptions"),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppleIconBadge(
                            icon = RepeatIcon,
                            tint = subTint,
                            containerColor = subTint.copy(alpha = 0.14f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${subs.size} subscription${if (subs.size == 1) "" else "s"} ${if (hasOverdueSub) "overdue" else "renewing soon"}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                "Next: ${nextSub.name} · ${formatDateIso(nextSub.renewalDate, prefs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            overviewMoneySingle(nextSub.currency, nextSub.amount, prefs, hidden),
                            style = AppleTnumStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                            color = subTint,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                hasPrior = true
            }

            if (owedCount > 0) {
                if (hasPrior) AppleHairlineDivider(startInset = 64.dp)
                val owedByCur = snapshot.kpis.owedByCurrency
                val oweByCur = snapshot.kpis.oweByCurrency
                Pressable(
                    onClick = onShared,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_attention_shared"),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppleIconBadge(
                            icon = GroupPeopleIcon,
                            tint = colors.warning,
                            containerColor = colors.warning.copy(alpha = 0.14f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "$owedCount unsettled shared balance${if (owedCount == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                buildString {
                                    if (owedByCur.isNotEmpty()) append("Owed ${overviewMoney(owedByCur, prefs, hidden)}")
                                    if (owedByCur.isNotEmpty() && oweByCur.isNotEmpty()) append(" · ")
                                    if (oweByCur.isNotEmpty()) append("You owe ${overviewMoney(oweByCur, prefs, hidden)}")
                                    if (owedByCur.isEmpty() && oweByCur.isEmpty()) append("Tap to review groups & IOUs")
                                },
                                style = AppleTnumStyle.copy(fontSize = 12.sp),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetsAndGoalsCard(
    snapshot: OverviewSnapshot,
    prefs: FormatPreferences,
    hidden: Boolean,
    spacing: AppSpacing,
    onBudgets: () -> Unit,
    onGoals: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Budgets & goals",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            )
            TextButton(onClick = onBudgets, modifier = Modifier.heightIn(min = 48.dp)) { Text("Budgets") }
            TextButton(onClick = onGoals, modifier = Modifier.heightIn(min = 48.dp)) { Text("Goals") }
        }

        AppleGroupedCard(
            modifier = Modifier.testTag("home_budgets_goals"),
            contentPadding = spacing.cardPad,
        ) {
            if (snapshot.budgets.isEmpty() && snapshot.goals.isEmpty()) {
                Text(
                    "Set a monthly spending limit or savings goal to watch your progress here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Pressable(
                        onClick = onBudgets,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_empty_create_budget"),
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.accentSoft)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(ChartIcon, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Create budget",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentStrong,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Pressable(
                        onClick = onGoals,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_empty_create_goal"),
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(scheme.surfaceVariant.copy(alpha = 0.65f))
                                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(TargetIcon, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Start a goal",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                return@AppleGroupedCard
            }

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                snapshot.budgets.forEach { item ->
                    val spentText = item.spent?.let { overviewMoneySingle(item.currency, it, prefs, hidden) } ?: "—"
                    val totalText = item.total?.let { overviewMoneySingle(item.currency, it, prefs, hidden) } ?: "—"
                    val barColor = when {
                        item.percent > 100.0 -> colors.destructive
                        item.percent >= 85.0 -> colors.warning
                        else -> colors.accent
                    }
                    Pressable(onClick = onBudgets, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalArrangement = Arrangement.Center) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    item.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "$spentText / $totalText",
                                    style = AppleTnumStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    color = if (item.percent > 100.0) colors.destructive else scheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(7.dp))
                            AppleProgressBar(
                                fraction = (item.percent / 100.0).coerceIn(0.0, 1.0).toFloat(),
                                color = barColor,
                                height = 7.dp,
                            )
                        }
                    }
                }

                snapshot.goals.firstOrNull()?.let { goal ->
                    val savedText = goal.spent?.let { overviewMoneySingle(goal.currency, it, prefs, hidden) } ?: "—"
                    val totalText = goal.total?.let { overviewMoneySingle(goal.currency, it, prefs, hidden) } ?: "—"
                    Pressable(onClick = onGoals, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalArrangement = Arrangement.Center) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    goal.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "$savedText / $totalText",
                                    style = AppleTnumStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                    color = colors.success,
                                )
                            }
                            Spacer(Modifier.height(7.dp))
                            AppleProgressBar(
                                fraction = (goal.percent / 100.0).coerceIn(0.0, 1.0).toFloat(),
                                color = colors.success,
                                height = 7.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnifiedActivitySection(
    entries: List<UnifiedFeedEntry>,
    activeFilter: ActivityFilter,
    onSelectFilter: (ActivityFilter) -> Unit,
    prefs: FormatPreferences,
    hidden: Boolean,
    spacing: AppSpacing,
    onOpenEntry: (UnifiedFeedEntry) -> Unit,
    onViewAll: () -> Unit,
    onQuickAdd: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current

    Column(
        Modifier
            .fillMaxWidth()
            .testTag("home_activity_feed"),
    ) {
        AppleSectionHeader(
            title = "Activity",
            trailingLabel = "View all",
            onTrailingClick = onViewAll,
        )

        Spacer(Modifier.height(6.dp))

        // 6-type filter strip: All · Expense · Income · Transfer · Borrow/Lend · Split
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = spacing.inner),
        ) {
            items(ActivityFilter.entries, key = { it.key }) { filter ->
                val isSelected = filter == activeFilter
                Box(
                    Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .clip(Capsule())
                        .clickable { onSelectFilter(filter) }
                        .testTag("feed_filter_${filter.key}")
                        .semantics { selected = isSelected },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .heightIn(min = 38.dp)
                            .clip(Capsule())
                            .background(if (isSelected) colors.accent else scheme.surface)
                            .border(
                                1.dp,
                                if (isSelected) colors.accent else scheme.outlineVariant.copy(alpha = 0.6f),
                                Capsule(),
                            )
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            filter.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (entries.isEmpty()) {
            if (activeFilter == ActivityFilter.ALL) {
                EZEmptyState(
                    icon = ArrowOutIcon,
                    title = "No activity yet this month",
                    subtitle = "Log your first expense, income, or transfer to see your monthly pulse come alive.",
                    primaryActionLabel = "Log an entry",
                    onPrimaryAction = onQuickAdd,
                    suggestions = listOf(
                        EmptyStateSuggestion(
                            label = "Add wallet",
                            onClick = { onNavigate(Routes.ACCOUNTS) },
                            testTag = "home_empty_add_wallet",
                        ),
                        EmptyStateSuggestion(
                            label = "Import CSV",
                            onClick = { onNavigate(Routes.SETTINGS_IMPORT) },
                            testTag = "home_empty_import_csv",
                        ),
                    ),
                    compact = true,
                    testTag = "home_activity_empty_state",
                )
            } else {
                EZEmptyState(
                    icon = ArrowOutIcon,
                    title = "No ${activeFilter.label.lowercase()} entries yet",
                    subtitle = "Nothing matches this filter for the selected month.",
                    primaryActionLabel = "Show all activity",
                    onPrimaryAction = { onSelectFilter(ActivityFilter.ALL) },
                    suggestions = listOf(
                        EmptyStateSuggestion(
                            label = "Log an entry",
                            onClick = onQuickAdd,
                            testTag = "home_empty_filtered_log",
                        ),
                    ),
                    compact = true,
                    testTag = "home_activity_filtered_empty_state",
                )
            }
        } else {
            AppleGroupedList {
                entries.take(10).forEachIndexed { index, entry ->
                    if (index > 0) {
                        AppleHairlineDivider(startInset = 64.dp)
                    }
                    UnifiedFeedRow(
                        entry = entry,
                        prefs = prefs,
                        hidden = hidden,
                        spacing = spacing,
                        onClick = { onOpenEntry(entry) },
                    )
                }
            }
        }
    }
}

@Composable
private fun UnifiedFeedRow(
    entry: UnifiedFeedEntry,
    prefs: FormatPreferences,
    hidden: Boolean,
    spacing: AppSpacing,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current

    val icon = when (entry.filterType) {
        ActivityFilter.INCOME -> ArrowInIcon
        ActivityFilter.EXPENSE -> ArrowOutIcon
        ActivityFilter.TRANSFER -> SwapIcon
        ActivityFilter.BORROW_LEND -> GroupPeopleIcon
        ActivityFilter.SPLIT -> GroupPeopleIcon
        ActivityFilter.ALL -> ArrowOutIcon
    }
    val amountColor = when {
        entry.filterType == ActivityFilter.TRANSFER -> colors.accentStrong
        entry.tone == ActivityTone.INFLOW -> colors.success
        entry.tone == ActivityTone.OUTFLOW -> scheme.onSurface
        entry.tone == ActivityTone.UNSETTLED -> colors.warning
        else -> scheme.onSurfaceVariant
    }
    val iconTint = when {
        entry.filterType == ActivityFilter.TRANSFER -> colors.accentStrong
        entry.tone == ActivityTone.INFLOW -> colors.success
        entry.tone == ActivityTone.UNSETTLED -> colors.warning
        else -> scheme.onSurfaceVariant
    }

    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = spacing.cardPad, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppleIconBadge(
                icon = icon,
                tint = iconTint,
                containerColor = iconTint.copy(alpha = 0.12f),
                size = 38.dp,
                iconSize = 18.dp,
                cornerRadius = 11.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    entry.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (entry.amount != null && entry.currency != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    if (entry.filterType == ActivityFilter.TRANSFER) {
                        overviewMoneySingle(entry.currency, entry.amount, prefs, hidden)
                    } else {
                        signedMoney(entry.currency, entry.amount, entry.signedPositive, prefs, hidden)
                    },
                    style = AppleTnumStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = amountColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun OverviewSkeleton(spacing: AppSpacing) {
    val colors = LocalAppColors.current
    fun sk(modifier: Modifier = Modifier) = modifier.background(colors.shimmerBase).shimmer()
    Column(
        Modifier.padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.sectionGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(sk(Modifier.width(220.dp).height(44.dp).clip(Capsule())))
            Spacer(Modifier.weight(1f))
            Box(sk(Modifier.size(44.dp).clip(CircleShape)))
        }
        Box(sk(Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(22.dp))))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) {
                Box(sk(Modifier.width(158.dp).height(100.dp).clip(RoundedCornerShape(20.dp))))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) {
                Box(sk(Modifier.width(92.dp).height(44.dp).clip(Capsule())))
            }
        }
        Box(sk(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(20.dp))))
        Box(sk(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(20.dp))))
    }
}

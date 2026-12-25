package com.ezfinance.app.ui.feature.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.AnalyticsCompactResult
import com.ezfinance.app.data.repository.BudgetHealthSummary
import com.ezfinance.app.data.repository.MonthlyPoint
import com.ezfinance.app.data.repository.SubscriptionBurnSummary
import com.ezfinance.app.data.repository.WalletCurrencySummary
import com.ezfinance.app.domain.tier.Feature
import com.ezfinance.app.ui.common.AlertIcon
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleProgressBar
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.GroupPeopleIcon
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.MonthPickerDialog
import com.ezfinance.app.ui.common.MonthRow
import com.ezfinance.app.ui.common.PersonIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.RepeatIcon
import com.ezfinance.app.ui.common.TagIcon
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.monthShortLabel
import com.ezfinance.app.ui.common.monthYearLabel
import com.ezfinance.app.ui.common.shimmer
import com.ezfinance.app.ui.common.symbolMoneySingle
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.LocalPaywallLauncher
import com.ezfinance.app.ui.feature.pro.ProBadge
import com.ezfinance.app.ui.feature.pro.paywallFor
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.navigation.Routes
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * Compact cross-module Analytics: Apple Health-style KPI hero strip,
 * interactive weekly + 6-month trend bars, budget health, wallet currency net worth,
 * subscriptions burn, category distribution, offline FX transparency, and module drill-downs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    viewModel: AnalyticsViewModel,
    onNavigate: (String) -> Unit,
    onOpenCategory: (String) -> Unit = {},
    onOpenReports: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val prefs = LocalFormatPreferences.current
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val access = LocalEffectiveAccess.current
    val paywallLauncher = LocalPaywallLauncher.current
    LaunchedEffect(Unit) { viewModel.load() }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    var showPicker by remember { mutableStateOf(false) }
    var currencyOpen by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val currentMonth = YearMonth.from(today)
    val result = state.result
    val currencyOptions = remember(result?.availableCurrencies, state.requestedCurrency) {
        ((result?.availableCurrencies ?: emptyList()) + state.requestedCurrency + listOf("USD", "EUR", "GBP", "INR"))
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = spacing.pageMargin, vertical = 10.dp),
    ) {
        MonthRow(
            month = state.month,
            currentMonth = currentMonth,
            onPrev = { viewModel.stepMonth(-1) },
            onNext = { viewModel.stepMonth(1) },
            onOpenPicker = { showPicker = true },
            right = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Pressable(
                        onClick = onOpenReports,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("insights_reports_button"),
                    ) {
                        Box(
                            Modifier
                                .heightIn(min = 42.dp)
                                .clip(Capsule())
                                .background(colors.accentSoft)
                                .border(1.dp, colors.accent.copy(alpha = 0.35f), Capsule())
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Reports",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentStrong,
                            )
                        }
                    }
                    Box {
                        Pressable(
                            onClick = { currencyOpen = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("analytics_currency_picker"),
                        ) {
                            Box(
                                Modifier
                                    .heightIn(min = 42.dp)
                                    .clip(Capsule())
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), Capsule())
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        state.requestedCurrency,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.accentStrong,
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Icon(
                                        Icons.Filled.KeyboardArrowDown,
                                        contentDescription = "Display currency",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        DropdownMenu(expanded = currencyOpen, onDismissRequest = { currencyOpen = false }) {
                            currencyOptions.forEach { currency ->
                                DropdownMenuItem(
                                    text = { Text(currency) },
                                    trailingIcon = if (currency == state.requestedCurrency) {
                                        { Text("✓", color = colors.accentStrong, fontWeight = FontWeight.Bold) }
                                    } else null,
                                    onClick = {
                                        currencyOpen = false
                                        viewModel.selectCurrency(currency)
                                    },
                                )
                            }
                        }
                    }
                }
            },
        )

        Spacer(Modifier.height(10.dp))

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            when {
                state.isLoading && result == null -> AnalyticsSkeleton()
                state.error != null && result == null ->
                    EZErrorState(message = state.error!!, onRetry = viewModel::load)
                result == null -> {
                    AppleGroupedCard {
                        Text("Analytics could not be loaded.", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(10.dp))
                        EZButton("Try again", viewModel::load)
                    }
                }
                else -> {
                    val isEmpty = result.incomeUsd == 0.0 && result.expensesUsd == 0.0 && result.categories.isEmpty()
                    LazyColumn(
                        Modifier.fillMaxSize().testTag("analytics_list"),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 104.dp),
                    ) {
                        if (state.isStale || state.refreshFailed) {
                            item {
                                AppleGroupedCard(contentPadding = 12.dp) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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

                        item { KpiStripCard(result, prefs) }

                        if (result.displayRateUnresolved || result.unconverted > 0 || result.usedOfflineFxFallback || result.displayRateFromFallback) {
                            item {
                                OfflineFxNoticeCard(
                                    result = result,
                                    requestedCurrency = state.requestedCurrency,
                                    onOpenRates = { onNavigate(Routes.SETTINGS_EXCHANGE) },
                                )
                            }
                        }

                        item {
                            TrendCard(
                                result = result,
                                prefs = prefs,
                                selectedWeek = state.trendWeek,
                                isCurrentMonth = state.month == currentMonth,
                                today = today,
                                onSelectWeek = viewModel::selectWeek,
                                onInsights = { onNavigate(Routes.TRANSACTIONS) },
                            )
                        }

                        item {
                            MonthlyTrendCard(
                                result = result,
                                points = result.monthlyTrend,
                                prefs = prefs,
                            )
                        }

                        item { DistributionCard(result, prefs, isEmpty) { categoryId -> onOpenCategory(categoryId) } }
                        if (access.isPro) {
                            item {
                                AdvancedAnalyticsSection(
                                    state = state,
                                    prefs = prefs,
                                    onOpenCategory = onOpenCategory,
                                    onOpenAccount = { onNavigate(Routes.ACCOUNTS) },
                                    onSetRange = viewModel::setAdvancedRange,
                                    onRetry = viewModel::reloadAdvanced,
                                )
                            }
                            item {
                                BudgetHealthCard(
                                    result = result,
                                    summary = result.budgetHealth,
                                    prefs = prefs,
                                    onOpenBudgets = { onNavigate(Routes.BUDGET) },
                                )
                            }
                            item {
                                WalletNetWorthCard(
                                    result = result,
                                    breakdown = result.walletNetWorth,
                                    prefs = prefs,
                                    onOpenWallets = { onNavigate(Routes.ACCOUNTS) },
                                )
                            }
                            item {
                                SubscriptionBurnCard(
                                    result = result,
                                    summary = result.subscriptionBurn,
                                    prefs = prefs,
                                    onOpenSubscriptions = { onNavigate(Routes.SUBSCRIPTIONS) },
                                )
                            }
                            item { ModulesCard(result, prefs, onNavigate) }
                        } else {
                            item {
                                AnalyticsAdvancedPreviewCard(
                                    onUnlock = {
                                        paywallLauncher(paywallFor(Feature.ADVANCED_ANALYTICS))
                                    },
                                )
                            }
                        }
                        val footnote = buildString {
                            append("Display currency: ${result.displayCurrency}.")
                            if (result.displayRateFromFallback || result.usedOfflineFxFallback) {
                                append(" Missing live rates use built-in offline FX references.")
                            }
                            if (result.unconverted > 0) {
                                append(" ${result.unconverted} row${if (result.unconverted == 1) "" else "s"} had no USD rate and were kept unconverted.")
                            }
                        }
                        item {
                            Text(
                                footnote,
                                style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        MonthPickerDialog(
            current = state.month,
            selectedDay = if (state.month == currentMonth) today.dayOfMonth else 1,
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
private fun AnalyticsAdvancedPreviewCard(onUnlock: () -> Unit) {
    val colors = LocalAppColors.current
    AppleGroupedCard(modifier = Modifier.testTag("analytics_advanced_preview")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Advanced analytics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                ProBadge()
            }
            Text(
                "Monthly summary, category breakdown and trend stay free. Pro adds custom date ranges, forecasts and account, net-worth, subscription and group deep breakdowns.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EZButton(
                text = "See Pro plans",
                onClick = onUnlock,
                modifier = Modifier.testTag("analytics_advanced_unlock"),
            )
        }
    }
}

private fun conv(result: AnalyticsCompactResult, prefs: FormatPreferences, usd: Double): String =
    symbolMoneySingle(result.displayCurrency, usd * result.displayRate, prefs)

private fun signedConv(result: AnalyticsCompactResult, prefs: FormatPreferences, usd: Double): String {
    val sign = if (usd < 0) "−" else "+"
    return sign + conv(result, prefs, kotlin.math.abs(usd))
}

@Composable
private fun OfflineFxNoticeCard(
    result: AnalyticsCompactResult,
    requestedCurrency: String,
    onOpenRates: () -> Unit,
) {
    val colors = LocalAppColors.current
    val hasUnconverted = result.displayRateUnresolved || result.unconverted > 0
    val tint = if (hasUnconverted) colors.warning else colors.accentStrong
    val title = when {
        result.displayRateUnresolved -> "No offline FX rate for $requestedCurrency"
        result.unconverted > 0 -> "${result.unconverted} row${if (result.unconverted == 1) "" else "s"} excluded (unconverted)"
        else -> "Converted using offline reference FX rates"
    }
    val subtitle = when {
        result.displayRateUnresolved -> "Showing values in ${result.displayCurrency}. Tap to add a custom rate."
        result.unconverted > 0 && result.usedOfflineFxFallback -> "Fallback applied where known; unknown currencies excluded."
        result.unconverted > 0 -> "No 1:1 assumption made. Tap to manage exchange rates."
        else -> "${result.fallbackConvertedCount} entry conversion${if (result.fallbackConvertedCount == 1) "" else "s"} using built-in rates · Tap to customize"
    }

    Pressable(
        onClick = onOpenRates,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics_fx_notice"),
    ) {
        AppleGroupedCard(contentPadding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppleIconBadge(
                    icon = AlertIcon,
                    tint = tint,
                    containerColor = tint.copy(alpha = 0.14f),
                    size = 36.dp,
                    iconSize = 18.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(6.dp))
                AppleStatusPill(
                    text = if (hasUnconverted) "Unconverted" else "Offline FX",
                    color = tint,
                    backgroundColor = tint.copy(alpha = 0.14f),
                )
            }
        }
    }
}

@Composable
private fun KpiStripCard(result: AnalyticsCompactResult, prefs: FormatPreferences) {
    val colors = LocalAppColors.current
    AppleHeroCard(accentColor = colors.accent) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiCell(
                label = "Income",
                value = conv(result, prefs, result.incomeUsd),
                delta = result.dIncome,
                modifier = Modifier.weight(1f),
            )
            KpiCell(
                label = "Spent",
                value = conv(result, prefs, result.expensesUsd),
                delta = result.dExpenses,
                modifier = Modifier.weight(1f),
            )
            KpiCell(
                label = "Saved",
                value = "${"%.1f".format(Locale.US, result.savingsRate)}%",
                delta = result.dSavingsRatePp,
                unit = "pp",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun KpiCell(label: String, value: String, delta: Double?, unit: String = "%", modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    Column(modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        val deltaText = formatDelta(delta, unit)
        if (deltaText == null) {
            Text(
                "No prior month",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val up = (delta ?: 0.0) >= 0
            AppleStatusPill(
                text = "${if (up) "▲" else "▼"} $deltaText",
                color = if (up) colors.success else colors.destructive,
                backgroundColor = (if (up) colors.success else colors.destructive).copy(alpha = 0.13f),
            )
        }
    }
}

@Composable
private fun TrendCard(
    result: AnalyticsCompactResult,
    prefs: FormatPreferences,
    selectedWeek: Int,
    isCurrentMonth: Boolean,
    today: LocalDate,
    onSelectWeek: (Int) -> Unit,
    onInsights: () -> Unit,
) {
    val colors = LocalAppColors.current
    val weeks = result.weeks
    val defaultWeek = if (isCurrentMonth) {
        minOf(weeks.lastIndex, (today.dayOfMonth - 1) / 7)
    } else {
        weeks.lastIndex
    }
    val selected = if (selectedWeek in weeks.indices) selectedWeek else defaultWeek
    val maxValue = weeks.maxOfOrNull { maxOf(it.incomeUsd, it.expensesUsd) } ?: 1.0
    val month = YearMonth.parse(result.month)

    AppleGroupedCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Weekly pulse · ${monthYearLabel(month, prefs)}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Pressable(onClick = onInsights, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text(
                    "Transactions ›",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentStrong,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Avg ${conv(result, prefs, result.avgSpendPerDayUsd)} / day",
            style = MaterialTheme.typography.titleLarge.merge(AppleTnumStyle),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendItem(colors.accent, "Income (${conv(result, prefs, result.incomeUsd)})")
            LegendItem(colors.chartSecondary ?: colors.accent, "Spent (${conv(result, prefs, result.expensesUsd)})")
        }
        Spacer(Modifier.height(14.dp))
        if (weeks.isEmpty() || weeks.all { it.incomeUsd == 0.0 && it.expensesUsd == 0.0 }) {
            Text(
                "No data for ${monthYearLabel(month, prefs)}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(Modifier.fillMaxWidth().height(150.dp), verticalAlignment = Alignment.Bottom) {
                weeks.forEachIndexed { index, week ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .alpha(if (index == selected) 1f else 0.52f)
                            .clickable { onSelectWeek(index) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Box(
                                Modifier.size(width = 8.dp, height = barHeight(week.incomeUsd, maxValue))
                                    .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                    .background(colors.accent),
                            )
                            Spacer(Modifier.width(3.dp))
                            Box(
                                Modifier.size(width = 8.dp, height = barHeight(week.expensesUsd, maxValue))
                                    .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                    .background(colors.chartSecondary ?: colors.accent),
                            )
                        }
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            )
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                weeks.forEachIndexed { index, week ->
                    Text(
                        "W${week.index + 1}",
                        style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = if (index == selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val selWeek = weeks[selected]
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(Capsule())
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "W${selWeek.index + 1} (${selWeek.startDay}–${selWeek.endDay} ${monthShortLabel(month, prefs)})",
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "In ${conv(result, prefs, selWeek.incomeUsd)} · Out ${conv(result, prefs, selWeek.expensesUsd)}",
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlyTrendCard(
    result: AnalyticsCompactResult,
    points: List<MonthlyPoint>,
    prefs: FormatPreferences,
) {
    val colors = LocalAppColors.current
    var selectedIdx by remember(points) { mutableIntStateOf(points.lastIndex.coerceAtLeast(0)) }
    val totalIn = points.sumOf { it.income }
    val totalOut = points.sumOf { it.expenses }
    val maxValue = points.maxOfOrNull { maxOf(it.income, it.expenses) } ?: 1.0

    AppleGroupedCard(modifier = Modifier.testTag("analytics_monthly_trend_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "6-month cash flow",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            AppleStatusPill(
                text = "Net ${signedConv(result, prefs, totalIn - totalOut)}",
                color = if (totalIn >= totalOut) colors.success else colors.warning,
                backgroundColor = (if (totalIn >= totalOut) colors.success else colors.warning).copy(alpha = 0.14f),
            )
        }

        Spacer(Modifier.height(10.dp))

        if (points.isEmpty() || points.all { it.income == 0.0 && it.expenses == 0.0 }) {
            Text(
                "Log income or expenses across recent months to see the 6-month trend.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@AppleGroupedCard
        }

        Row(Modifier.fillMaxWidth().height(132.dp), verticalAlignment = Alignment.Bottom) {
            points.forEachIndexed { index, point ->
                val isSelected = index == selectedIdx
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .alpha(if (isSelected) 1f else 0.55f)
                        .clickable { selectedIdx = index }
                        .testTag("analytics_month_bar_${point.prefix}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Box(
                            Modifier
                                .size(width = 8.dp, height = ((point.income / maxValue.coerceAtLeast(1.0)) * 114).coerceAtLeast(3.0).dp)
                                .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                .background(colors.success),
                        )
                        Spacer(Modifier.width(3.dp))
                        Box(
                            Modifier
                                .size(width = 8.dp, height = ((point.expenses / maxValue.coerceAtLeast(1.0)) * 114).coerceAtLeast(3.0).dp)
                                .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                .background(colors.chartSecondary ?: colors.accent),
                        )
                    }
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            points.forEachIndexed { index, point ->
                Text(
                    point.month,
                    style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = if (index == selectedIdx) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        val activePoint = points.getOrNull(selectedIdx)
        if (activePoint != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(Capsule())
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        activePoint.prefix,
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "In ${conv(result, prefs, activePoint.income)} · Out ${conv(result, prefs, activePoint.expenses)}",
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetHealthCard(
    result: AnalyticsCompactResult,
    summary: BudgetHealthSummary?,
    prefs: FormatPreferences,
    onOpenBudgets: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    AppleGroupedCard(modifier = Modifier.testTag("analytics_budget_health_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Active budget health",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Pressable(onClick = onOpenBudgets, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text(
                    "Budgets ›",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentStrong,
                )
            }
        }

        if (summary == null || summary.activeCount == 0) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppleIconBadge(icon = ChartIcon, tint = colors.accentStrong, containerColor = colors.accentSoft)
                Spacer(Modifier.width(12.dp))
                Text(
                    "No active budgets for this period yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            return@AppleGroupedCard
        }

        Spacer(Modifier.height(8.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AppleStatusPill(
                text = "${summary.onTrackCount} on track",
                color = colors.success,
                backgroundColor = colors.success.copy(alpha = 0.14f),
            )
            if (summary.nearLimitCount > 0) {
                AppleStatusPill(
                    text = "${summary.nearLimitCount} near limit",
                    color = colors.warning,
                    backgroundColor = colors.warning.copy(alpha = 0.14f),
                )
            }
            if (summary.overBudgetCount > 0) {
                AppleStatusPill(
                    text = "${summary.overBudgetCount} over budget",
                    color = colors.destructive,
                    backgroundColor = colors.destructive.copy(alpha = 0.14f),
                )
            }
            if (summary.unconvertedCount > 0) {
                AppleStatusPill(
                    text = "${summary.unconvertedCount} unconverted",
                    color = colors.warning,
                    backgroundColor = colors.warning.copy(alpha = 0.14f),
                )
            }
        }

        if (summary.totalLimitUsd > 0.0) {
            Spacer(Modifier.height(12.dp))
            val ratio = (summary.totalSpentUsd / summary.totalLimitUsd).toFloat()
            val barColor = when {
                ratio > 1f -> colors.destructive
                ratio >= 0.85f -> colors.warning
                else -> colors.accent
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Overall pacing",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${conv(result, prefs, summary.totalSpentUsd)} / ${conv(result, prefs, summary.totalLimitUsd)}",
                    style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
            }
            Spacer(Modifier.height(7.dp))
            AppleProgressBar(fraction = ratio, color = barColor, height = 7.dp)
        }

        if (summary.topBudgets.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            summary.topBudgets.forEachIndexed { index, b ->
                if (index > 0) AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
                val barColor = when {
                    b.percent > 100.0 -> colors.destructive
                    b.percent >= 85.0 -> colors.warning
                    else -> colors.accent
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            b.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${symbolMoneySingle(b.currency, b.spent, prefs)} / ${symbolMoneySingle(b.currency, b.limit, prefs)}",
                            style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                            color = if (b.percent > 100.0) colors.destructive else scheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    AppleProgressBar(
                        fraction = (b.percent / 100.0).toFloat(),
                        color = barColor,
                        height = 6.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun WalletNetWorthCard(
    result: AnalyticsCompactResult,
    breakdown: List<WalletCurrencySummary>,
    prefs: FormatPreferences,
    onOpenWallets: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    AppleGroupedCard(modifier = Modifier.testTag("analytics_wallet_net_worth_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Wallet net worth",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Pressable(onClick = onOpenWallets, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text(
                    "Wallets ›",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentStrong,
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                conv(result, prefs, result.totalNetWorthUsd),
                style = MaterialTheme.typography.headlineSmall.merge(AppleTnumStyle),
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (result.netWorthUnconverted > 0) {
                AppleStatusPill(
                    text = "${result.netWorthUnconverted} unconverted",
                    color = colors.warning,
                    backgroundColor = colors.warning.copy(alpha = 0.14f),
                )
            }
        }

        if (breakdown.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "No active wallets found.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            return@AppleGroupedCard
        }

        Spacer(Modifier.height(10.dp))
        breakdown.forEachIndexed { index, row ->
            if (index > 0) AppleHairlineDivider(startInset = 48.dp, endInset = 0.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppleIconBadge(
                    icon = WalletIcon,
                    tint = colors.accentStrong,
                    containerColor = colors.accentSoft,
                    size = 34.dp,
                    iconSize = 17.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${row.currency} · ${row.walletCount} wallet${if (row.walletCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Text(
                        if (row.convertedUsd != null) {
                            buildString {
                                append("≈ ${conv(result, prefs, row.convertedUsd)}")
                                if (row.usedOfflineFallback) append(" · Offline FX")
                            }
                        } else {
                            "Unconverted · Missing USD rate"
                        },
                        style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                        color = if (row.convertedUsd == null) colors.warning else scheme.onSurfaceVariant,
                    )
                }
                Text(
                    symbolMoneySingle(row.currency, row.nativeBalance, prefs),
                    style = MaterialTheme.typography.bodyLarge.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubscriptionBurnCard(
    result: AnalyticsCompactResult,
    summary: SubscriptionBurnSummary?,
    prefs: FormatPreferences,
    onOpenSubscriptions: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    AppleGroupedCard(modifier = Modifier.testTag("analytics_subscription_burn_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Subscriptions burn",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Pressable(onClick = onOpenSubscriptions, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text(
                    "Manage ›",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentStrong,
                )
            }
        }

        if (summary == null || summary.activeCount == 0) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppleIconBadge(icon = RepeatIcon, tint = colors.accentStrong, containerColor = colors.accentSoft)
                Spacer(Modifier.width(12.dp))
                Text(
                    "No active recurring subscriptions tracked yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            return@AppleGroupedCard
        }

        Spacer(Modifier.height(10.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(12.dp),
            ) {
                Text(
                    "Monthly burn",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    conv(result, prefs, summary.monthlyBurnUsd),
                    style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(12.dp),
            ) {
                Text(
                    "Yearly burn",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    conv(result, prefs, summary.yearlyBurnUsd),
                    style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AppleStatusPill(
                text = "${summary.activeCount} active",
                color = colors.accentStrong,
                backgroundColor = colors.accentSoft,
            )
            if (summary.dueSoonCount > 0) {
                AppleStatusPill(
                    text = "${summary.dueSoonCount} renewing soon",
                    color = colors.warning,
                    backgroundColor = colors.warning.copy(alpha = 0.14f),
                )
            }
            if (summary.overdueCount > 0) {
                AppleStatusPill(
                    text = "${summary.overdueCount} overdue",
                    color = colors.destructive,
                    backgroundColor = colors.destructive.copy(alpha = 0.14f),
                )
            }
            if (summary.unconvertedCount > 0) {
                AppleStatusPill(
                    text = "${summary.unconvertedCount} unconverted",
                    color = colors.warning,
                    backgroundColor = colors.warning.copy(alpha = 0.14f),
                )
            }
        }

        if (summary.byCurrencyMonthly.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                summary.byCurrencyMonthly.entries.joinToString(" · ") { (cur, amt) ->
                    "${symbolMoneySingle(cur, amt, prefs)}/mo"
                },
                style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

private fun barHeight(value: Double, max: Double): androidx.compose.ui.unit.Dp =
    ((value / max.coerceAtLeast(1.0)) * 128).coerceAtLeast(3.0).dp

@Composable
private fun LegendItem(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle), color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun DistributionCard(
    result: AnalyticsCompactResult,
    prefs: FormatPreferences,
    isEmpty: Boolean,
    onOpenCategory: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    val series = listOfNotNull(
        colors.accent, colors.chartSecondary, colors.success, colors.warning, colors.destructive, colors.accentStrong,
    ).distinct()
    val total = result.categories.sumOf { it.amountUsd }

    AppleGroupedCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Spending distribution",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            AppleStatusPill(
                text = "${result.categories.size} categories",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
        if (isEmpty || result.categories.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                "No spending recorded this month.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@AppleGroupedCard
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 6.dp)
                .height(12.dp)
                .clip(Capsule()),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            result.categories.forEachIndexed { index, category ->
                val weight = if (total > 0) (category.amountUsd / total).toFloat() else 0f
                if (weight > 0f) {
                    Box(
                        Modifier
                            .weight(weight)
                            .fillMaxHeight()
                            .background(series[index % series.size]),
                    )
                }
            }
        }
        val maxAmount = result.categories.maxOfOrNull { it.amountUsd } ?: 1.0
        result.categories.forEachIndexed { index, category ->
            if (index > 0) AppleHairlineDivider(startInset = 48.dp, endInset = 0.dp)
            val color = series[index % series.size]
            val pct = if (total > 0) Math.round(category.amountUsd / total * 100) else 0
            val rowMod = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp)
            val inner: @Composable () -> Unit = {
                Column(rowMod) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppleIconBadge(
                            icon = TagIcon,
                            tint = color,
                            containerColor = color.copy(alpha = 0.14f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                category.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${category.count} transaction${if (category.count == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                conv(result, prefs, category.amountUsd),
                                style = MaterialTheme.typography.bodyLarge.merge(AppleTnumStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                "$pct% of spend",
                                style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (category.categoryId != null) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    AppleProgressBar(
                        fraction = if (maxAmount > 0) (category.amountUsd / maxAmount).toFloat() else 0f,
                        color = color,
                        height = 6.dp,
                    )
                }
            }
            if (category.categoryId != null) {
                Pressable(onClick = { onOpenCategory(category.categoryId) }, modifier = Modifier.fillMaxWidth()) {
                    inner()
                }
            } else {
                inner()
            }
        }
    }
}

@Composable
private fun ModulesCard(result: AnalyticsCompactResult, prefs: FormatPreferences, onNavigate: (String) -> Unit) {
    val colors = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppleSectionHeader(title = "Across your money")
        AppleGroupedList {
            ModuleRow(
                badge = { AppleIconBadge(icon = WalletIcon, tint = colors.accentStrong, containerColor = colors.accentSoft) },
                name = "Personal finance",
                sub = "In ${conv(result, prefs, result.incomeUsd)} · Out ${conv(result, prefs, result.expensesUsd)} · Net ${conv(result, prefs, result.incomeUsd - result.expensesUsd)}",
                onClick = { onNavigate(Routes.TRANSACTIONS) },
            )
            AppleHairlineDivider(startInset = 64.dp)
            ModuleRow(
                badge = { AppleIconBadge(icon = PersonIcon, tint = colors.warning, containerColor = colors.warning.copy(alpha = 0.14f)) },
                name = "Ledger",
                sub = "Gave ${conv(result, prefs, result.ledgerGaveUsd)} · Got ${conv(result, prefs, result.ledgerGotUsd)} · Owed ${conv(result, prefs, result.owedUsd)} · Owe ${conv(result, prefs, result.oweUsd)}",
                onClick = { onNavigate(Routes.SHARED) },
            )
            AppleHairlineDivider(startInset = 64.dp)
            ModuleRow(
                badge = { AppleIconBadge(icon = GroupPeopleIcon, tint = colors.success, containerColor = colors.success.copy(alpha = 0.14f)) },
                name = "Groups",
                sub = "Your share ${conv(result, prefs, result.groupShareUsd)} · Settlements net ${signedConv(result, prefs, result.groupSettlementsNetUsd)}",
                onClick = { onNavigate(Routes.SHARED) },
            )
        }
    }
}

@Composable
private fun ModuleRow(badge: @Composable () -> Unit, name: String, sub: String, onClick: () -> Unit) {
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            badge()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    sub,
                    style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun AnalyticsSkeleton() {
    val colors = LocalAppColors.current
    val cardShape = RoundedCornerShape(20.dp)
    fun sk(modifier: Modifier = Modifier) = modifier.background(colors.shimmerBase).shimmer()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.fillMaxWidth().clip(cardShape)
                .background(colors.shimmerBase)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), cardShape)
                .padding(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    Column(Modifier.weight(1f)) {
                        Box(sk(Modifier.width(48.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
                        Spacer(Modifier.height(8.dp))
                        Box(sk(Modifier.width(72.dp).height(16.dp).clip(RoundedCornerShape(8.dp))))
                        Spacer(Modifier.height(6.dp))
                        Box(sk(Modifier.width(56.dp).height(11.dp).clip(RoundedCornerShape(6.dp))))
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(230.dp).clip(cardShape)
                .background(colors.shimmerBase)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), cardShape)
                .padding(16.dp),
        ) {
            Column {
                Box(sk(Modifier.width(150.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
                Spacer(Modifier.height(12.dp))
                Box(sk(Modifier.width(170.dp).height(20.dp).clip(RoundedCornerShape(8.dp))))
                Spacer(Modifier.height(16.dp))
                Box(sk(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(12.dp))))
            }
        }
        Box(
            Modifier.fillMaxWidth().clip(cardShape)
                .background(colors.shimmerBase)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), cardShape)
                .padding(16.dp),
        ) {
            Column {
                Box(sk(Modifier.width(180.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
                Spacer(Modifier.height(12.dp))
                Box(sk(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))))
                Spacer(Modifier.height(14.dp))
                repeat(3) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(sk(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Box(sk(Modifier.width(110.dp).height(14.dp).clip(RoundedCornerShape(7.dp))))
                            Spacer(Modifier.height(6.dp))
                            Box(sk(Modifier.width(80.dp).height(11.dp).clip(RoundedCornerShape(6.dp))))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }
}

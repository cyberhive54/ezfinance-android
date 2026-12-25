package com.ezfinance.app.ui.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.isDirectGroup
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.feature.pro.LocalPaywallLauncher
import com.ezfinance.app.ui.feature.pro.ProBadge
import com.ezfinance.app.ui.feature.pro.paywallFor
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.domain.tier.Feature
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.feature.shared.sharedMoney
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

enum class InsightsPeriod(val label: String) {
    THIS_MONTH("This month"),
    LAST_MONTH("Last month"),
    LAST_3_MONTHS("Last 3 months"),
    LAST_6_MONTHS("Last 6 months"),
    THIS_YEAR("This year"),
    ALL_TIME("All time"),
}

private data class CategorySlice(
    val name: String,
    val emoji: String,
    val amount: Double,
    val percent: Int,
    val color: Color,
)

private data class GroupSpendRow(
    val groupId: String,
    val name: String,
    val amount: Double,
    val color: Color,
)

private data class MonthBar(
    val ym: YearMonth,
    val label: String,
    val amount: Double,
)

private fun categoryEmoji(name: String): String = when {
    name.contains("grocer", ignoreCase = true) -> "🛒"
    name.contains("food", ignoreCase = true) || name.contains("dinner", ignoreCase = true) || name.contains("meal", ignoreCase = true) -> "🍽️"
    name.contains("transport", ignoreCase = true) || name.contains("taxi", ignoreCase = true) || name.contains("cab", ignoreCase = true) -> "🚕"
    name.contains("rent", ignoreCase = true) || name.contains("home", ignoreCase = true) || name.contains("flat", ignoreCase = true) -> "🏠"
    name.contains("trip", ignoreCase = true) || name.contains("travel", ignoreCase = true) || name.contains("flight", ignoreCase = true) -> "✈️"
    name.contains("direct", ignoreCase = true) -> "🤝"
    else -> "🧾"
}

/**
 * Single clean tabless **Insights** screen matching Screenshots `043621` & `043633`:
 * - Zero `Basic` / `Advanced` tabs, zero PRO badges, zero third-party promos.
 * - Period picker pill + Share/Export button.
 * - 2×2 KPI grid: Your share, You paid, You borrowed, You settled.
 * - Top category highlight banner.
 * - Spending by category stacked bar + breakdown rows.
 * - Month by month bar chart (last 6 months).
 * - By group horizontal progress bars (excludes hidden 1-on-1 direct groups).
 * - Breakdown by people card redirecting to **Shared → People**.
 */
@Composable
fun InsightsScreen(
    onOpenExportImport: () -> Unit,
    onOpenGroup: (groupId: String) -> Unit = {},
    onOpenPeopleBreakdown: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val spacing = LocalAppSpacing.current
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val fmt = LocalFormatPreferences.current
    val locale = LocalLocale.current.platformLocale
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    val currentUserId = remember { OfflineRuntime.activeUserId() }
    var groups by remember { mutableStateOf<List<GroupSummary>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var period by remember { mutableStateOf(InsightsPeriod.THIS_MONTH) }
    var showPeriodMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        GroupsRepository().load().onSuccess { groups = it }
        isLoading = false
    }

    val activeGroups = remember(groups) { groups.filterNot { it.archived } }
    val primaryCurrency = remember(activeGroups, fmt.defaultCurrency) {
        activeGroups.firstOrNull { !it.isDirectGroup() }?.currency
            ?: activeGroups.firstOrNull()?.currency
            ?: fmt.defaultCurrency
    }

    val today = remember { LocalDate.now() }
    val curYm = remember(today) { YearMonth.from(today) }

    val periodSubtitle = remember(period, curYm, locale) {
        when (period) {
            InsightsPeriod.THIS_MONTH -> "${curYm.month.getDisplayName(TextStyle.FULL, locale)} ${curYm.year}"
            InsightsPeriod.LAST_MONTH -> {
                val lm = curYm.minusMonths(1)
                "${lm.month.getDisplayName(TextStyle.FULL, locale)} ${lm.year}"
            }
            else -> period.label
        }
    }

    fun inPeriod(dateStr: String): Boolean {
        val d = runCatching { LocalDate.parse(dateStr.take(10)) }.getOrNull() ?: return period == InsightsPeriod.ALL_TIME
        val ym = YearMonth.from(d)
        return when (period) {
            InsightsPeriod.THIS_MONTH -> ym == curYm
            InsightsPeriod.LAST_MONTH -> ym == curYm.minusMonths(1)
            InsightsPeriod.LAST_3_MONTHS -> !ym.isBefore(curYm.minusMonths(2)) && !ym.isAfter(curYm)
            InsightsPeriod.LAST_6_MONTHS -> !ym.isBefore(curYm.minusMonths(5)) && !ym.isAfter(curYm)
            InsightsPeriod.THIS_YEAR -> d.year == today.year
            InsightsPeriod.ALL_TIME -> true
        }
    }

    val palette = listOf(
        Color(0xFF15C28E),
        Color(0xFFFF6B35),
        Color(0xFF9C5CFF),
        Color(0xFFFFB703),
        Color(0xFF3A86FF),
    )

    val computed = remember(activeGroups, period, currentUserId, primaryCurrency, locale) {
        var yourShare = 0.0
        var youPaid = 0.0
        var youBorrowed = 0.0
        var youSettled = 0.0
        var expenseCount = 0
        val catTotals = LinkedHashMap<String, Double>()
        val groupTotals = LinkedHashMap<String, Pair<String, Double>>()
        val monthTotals = LinkedHashMap<YearMonth, Double>()
        for (i in 5 downTo 0) {
            monthTotals[curYm.minusMonths(i.toLong())] = 0.0
        }

        activeGroups.forEach { g ->
            val myMemberKeys = g.members
                .filter { it.userId == currentUserId || it.id == currentUserId }
                .map { it.userId ?: it.id }
                .toSet() + currentUserId
            val expById = g.expenses.associateBy { it.id }

            g.expenses.filter { it.currency == primaryCurrency }.forEach { exp ->
                val expShares = g.shares.filter { it.splitExpenseId == exp.id }
                val myShare = expShares.filter { (it.userId ?: it.groupMemberId) in myMemberKeys }.sumOf { it.shareAmount }
                val myPaid = expShares.filter { (it.userId ?: it.groupMemberId) in myMemberKeys }.sumOf { it.paidAmount }
                    .let { paid -> if (paid > 0.0) paid else if (exp.payerUserId in myMemberKeys) exp.amount else 0.0 }

                // 6-month bar chart always aggregates last 6 months regardless of period
                val expYm = runCatching { YearMonth.from(LocalDate.parse(exp.date.take(10))) }.getOrNull()
                if (expYm != null && monthTotals.containsKey(expYm)) {
                    monthTotals[expYm] = (monthTotals[expYm] ?: 0.0) + myShare
                }

                if (!inPeriod(exp.date)) return@forEach
                expenseCount++
                yourShare += myShare
                youPaid += myPaid
                youBorrowed += (myShare - myPaid).coerceAtLeast(0.0)

                val catName = exp.categoryId?.takeIf { it.isNotBlank() } ?: "General"
                if (myShare > 0.0) {
                    catTotals[catName] = (catTotals[catName] ?: 0.0) + myShare
                    if (!g.isDirectGroup()) {
                        val prev = groupTotals[g.id]?.second ?: 0.0
                        groupTotals[g.id] = g.name to (prev + myShare)
                    }
                }
            }

            g.settlements.filter { it.currency == primaryCurrency && inPeriod(it.date) }.forEach { st ->
                if (st.fromUserId in myMemberKeys || st.toUserId in myMemberKeys) {
                    youSettled += st.amount
                }
            }
            // Also unused ref guard
            expById.size
        }

        val catSlices = catTotals.entries
            .sortedByDescending { it.value }
            .mapIndexed { idx, (name, amt) ->
                val pct = if (yourShare > 0.0) kotlin.math.round(amt * 100.0 / yourShare).toInt() else 0
                CategorySlice(name, categoryEmoji(name), amt, pct, palette[idx % palette.size])
            }

        val groupRows = groupTotals.entries
            .sortedByDescending { it.value.second }
            .mapIndexed { idx, (gid, pair) ->
                GroupSpendRow(gid, pair.first, pair.second, palette[idx % palette.size])
            }

        val monthBars = monthTotals.entries.map { (ym, amt) ->
            MonthBar(ym, ym.month.getDisplayName(TextStyle.SHORT, locale), amt)
        }

        InsightsData(yourShare, youPaid, youBorrowed, youSettled, expenseCount, catSlices, groupRows, monthBars)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(
            start = spacing.pageMargin,
            end = spacing.pageMargin,
            top = 8.dp,
            bottom = 120.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header row: Insights title | Period pill dropdown | Share/Export icon
        item(key = "header") {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Insights",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    Row(
                        Modifier
                            .applePressClickable(pressedScale = 0.95f) { showPeriodMenu = true }
                            .testTag("insights_period_button")
                            .clip(Capsule())
                            .background(colors.success.copy(alpha = 0.14f))
                            .border(0.75.dp, colors.success.copy(alpha = 0.35f), Capsule())
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            period.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.success,
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Change period", tint = colors.success, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = showPeriodMenu,
                        onDismissRequest = { showPeriodMenu = false },
                    ) {
                        InsightsPeriod.entries.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.label, fontWeight = if (p == period) FontWeight.Bold else FontWeight.Normal) },
                                onClick = {
                                    period = p
                                    showPeriodMenu = false
                                },
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onOpenExportImport,
                    modifier = Modifier.size(48.dp).testTag("insights_export_import_button"),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Export insights", tint = scheme.onSurface)
                }
            }
        }

        if (isLoading) {
            item { EZSkeleton(rows = 5) }
        } else {
            // 2×2 KPI Grid matching screenshot
            item(key = "kpi_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InsightsKpiCard(
                            label = "Your share",
                            value = sharedMoney(primaryCurrency, computed.yourShare),
                            subtitle = periodSubtitle,
                            valueColor = scheme.onSurface,
                            subtitleColor = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        InsightsKpiCard(
                            label = "You paid",
                            value = sharedMoney(primaryCurrency, computed.youPaid),
                            subtitle = "Actual paid out",
                            valueColor = scheme.onSurface,
                            subtitleColor = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InsightsKpiCard(
                            label = "You borrowed",
                            value = sharedMoney(primaryCurrency, computed.youBorrowed),
                            subtitle = "Covered by others",
                            valueColor = colors.warning,
                            subtitleColor = colors.warning,
                            modifier = Modifier.weight(1f),
                        )
                        InsightsKpiCard(
                            label = "You settled",
                            value = sharedMoney(primaryCurrency, computed.youSettled),
                            subtitle = "${computed.expenseCount} ${if (computed.expenseCount == 1) "expense" else "expenses"}",
                            valueColor = scheme.onSurface,
                            subtitleColor = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Highlight banner
            computed.categories.firstOrNull()?.let { topCat ->
                item(key = "highlight_banner") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.success.copy(alpha = 0.14f))
                            .border(0.75.dp, colors.success.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
                        Text(
                            buildAnnotatedString {
                                append("${topCat.emoji} ${topCat.name} was ")
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("${topCat.percent}%") }
                                append(" of your share in $periodSubtitle.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.success,
                        )
                    }
                }
            }

            // Spending by category card
            item(key = "by_category") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Spending by category", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Your share across ${computed.expenseCount} shared ${if (computed.expenseCount == 1) "expense" else "expenses"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        if (computed.categories.isEmpty()) {
                            Text("No shared spending in this period yet.", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        } else {
                            // Stacked horizontal bar
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(Capsule())
                                    .background(scheme.surfaceVariant),
                            ) {
                                computed.categories.forEach { cat ->
                                    if (cat.amount > 0.0) {
                                        Box(
                                            Modifier
                                                .weight(cat.amount.toFloat().coerceAtLeast(0.01f))
                                                .fillMaxHeight()
                                                .background(cat.color),
                                        )
                                    }
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                computed.categories.forEach { cat ->
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(Modifier.size(9.dp).clip(CircleShape).background(cat.color))
                                        Text(cat.emoji, fontSize = 15.sp)
                                        Text(
                                            cat.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${cat.percent}%",
                                            style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                                            color = scheme.onSurfaceVariant,
                                        )
                                        Text(
                                            sharedMoney(primaryCurrency, cat.amount),
                                            style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Month by month bar chart (always last 6 months, matching Screenshot 043633)
            item(key = "month_by_month") {
                val maxBar = computed.monthBars.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Month by month", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(132.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            computed.monthBars.forEach { bar ->
                                val frac = (bar.amount / maxBar).toFloat().coerceIn(0f, 1f)
                                val isLatest = bar.ym == curYm
                                Column(
                                    Modifier.weight(1f).fillMaxHeight(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom,
                                ) {
                                    if (bar.amount > 0.0) {
                                        Text(
                                            sharedMoney(primaryCurrency, bar.amount),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isLatest) scheme.onSurface else scheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                    }
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height((92f * frac).dp.coerceAtLeast(if (bar.amount > 0) 6.dp else 2.dp))
                                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                            .background(if (bar.amount > 0) colors.success else scheme.surfaceVariant),
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        bar.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isLatest) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isLatest) colors.success else scheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // By group card (excludes hidden 1-on-1 direct groups)
            if (computed.groupRows.isNotEmpty()) {
                item(key = "by_group") {
                    val maxGrp = computed.groupRows.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
                    AppleGroupedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("By group", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            computed.groupRows.forEach { gr ->
                                val frac = (gr.amount / maxGrp).toFloat().coerceIn(0.03f, 1f)
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenGroup(gr.groupId) },
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(gr.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(sharedMoney(primaryCurrency, gr.amount), style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle), fontWeight = FontWeight.Bold)
                                    }
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(Capsule())
                                            .background(scheme.surfaceVariant),
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(frac)
                                                .fillMaxHeight()
                                                .clip(Capsule())
                                                .background(gr.color),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Breakdown by people card redirecting straight to Shared -> People tab
            item(key = "people_breakdown") {
                AppleGroupedCard {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .applePressClickable(pressedScale = 0.97f, onClick = onOpenPeopleBreakdown)
                            .testTag("insights_breakdown_people_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.success.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(SharedIcons.PersonPlus, contentDescription = null, tint = colors.success, modifier = Modifier.size(22.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Breakdown by people", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("See who owes you and every 1-on-1 balance", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                        Icon(SharedIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            }

            item(key = "pro_advanced_preview") {
                val launcher = LocalPaywallLauncher.current
                val request = paywallFor(Feature.ADVANCED_ANALYTICS)
                AppleGroupedCard(modifier = Modifier.testTag("insights_pro_preview_card")) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "Advanced analytics & Reports",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                            ProBadge()
                        }
                        Text(
                            "Custom date ranges, category and account drilldowns, group analytics and a simple 30/90-day cash-flow outlook.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Text(
                            "PDF monthly, yearly, category and group statements are included with Pro.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        EZButton(
                            text = "See Pro plans",
                            onClick = { launcher(request) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("insights_pro_preview_cta"),
                        )
                    }
                }
            }
        }
    }
}

private data class InsightsData(
    val yourShare: Double,
    val youPaid: Double,
    val youBorrowed: Double,
    val youSettled: Double,
    val expenseCount: Int,
    val categories: List<CategorySlice>,
    val groupRows: List<GroupSpendRow>,
    val monthBars: List<MonthBar>,
)

@Composable
private fun InsightsKpiCard(
    label: String,
    value: String,
    subtitle: String,
    valueColor: Color,
    subtitleColor: Color,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surface)
            .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.titleLarge.merge(AppleTnumStyle),
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = subtitleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

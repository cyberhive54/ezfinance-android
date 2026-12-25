package com.ezfinance.app.ui.feature.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.ezfinance.app.data.repository.AdvancedAnalyticsResult
import com.ezfinance.app.data.repository.AnalyticsBreakdown
import com.ezfinance.app.data.repository.ForecastSummary
import com.ezfinance.app.data.repository.GroupAnalyticsSummary
import com.ezfinance.app.ui.common.AppleDatePickerDialog
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleProgressBar
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.symbolMoneySingle
import com.ezfinance.app.ui.feature.pro.ProBadge
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule

private fun converted(result: AdvancedAnalyticsResult, prefs: FormatPreferences, usd: Double): String =
    symbolMoneySingle(result.displayCurrency, usd * result.displayRate, prefs)

@Composable
fun AdvancedAnalyticsSection(
    state: AnalyticsUiState,
    prefs: FormatPreferences,
    onOpenCategory: (String) -> Unit,
    onOpenAccount: (String) -> Unit,
    onSetRange: (String, String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickingFrom by remember { mutableStateOf(false) }
    var pickingTo by remember { mutableStateOf(false) }
    val colors = LocalAppColors.current
    val result = state.advanced

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleGroupedCard(modifier = Modifier.testTag("analytics_advanced_section")) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Advanced analytics",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    ProBadge()
                }
                Text(
                    text = "Custom date range, category and account drilldowns, group analytics and a simple 30/90-day outlook.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AdvancedRangeChip(
                        label = "From",
                        isoDate = state.advancedStart,
                        prefs = prefs,
                        onClick = { pickingFrom = true },
                        modifier = Modifier.weight(1f).testTag("analytics_advanced_from"),
                    )
                    AdvancedRangeChip(
                        label = "To",
                        isoDate = state.advancedEnd,
                        prefs = prefs,
                        onClick = { pickingTo = true },
                        modifier = Modifier.weight(1f).testTag("analytics_advanced_to"),
                    )
                }
                if (state.advancedRefreshing) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                state.advancedError?.let { error ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.destructive,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetry) { Text("Retry") }
                    }
                }
            }
        }

        if (result == null) {
            AppleGroupedCard {
                Text(
                    text = if (state.advancedLoading) "Loading advanced analytics…" else "Pick a date range to see advanced analytics.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            AdvancedTotalsCard(result, prefs)
            AdvancedBreakdownsCard(result, prefs, onOpenCategory, onOpenAccount)
            GroupAnalyticsCard(result, prefs)
            ForecastCard(result, prefs)
            val footnote = buildString {
                append("Display currency: ${result.displayCurrency}.")
                if (result.displayRateUnresolved) append(" No rate found for the requested currency; showing USD.")
                if (result.unconverted > 0) {
                    append(" ${result.unconverted} row${if (result.unconverted == 1) "" else "s"} had no usable FX rate and were excluded.")
                }
            }
            Text(
                text = footnote,
                style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    if (pickingFrom) {
        AppleDatePickerDialog(
            initialDateIso = state.advancedStart,
            onDismiss = { pickingFrom = false },
            onConfirm = { picked ->
                pickingFrom = false
                onSetRange(picked, state.advancedEnd)
            },
        )
    }
    if (pickingTo) {
        AppleDatePickerDialog(
            initialDateIso = state.advancedEnd,
            onDismiss = { pickingTo = false },
            onConfirm = { picked ->
                pickingTo = false
                onSetRange(state.advancedStart, picked)
            },
        )
    }
}

@Composable
private fun AdvancedRangeChip(
    label: String,
    isoDate: String,
    prefs: FormatPreferences,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ArrayRowChip(label, isoDate, prefs, onClick, modifier)
}

@Composable
private fun ArrayRowChip(
    label: String,
    isoDate: String,
    prefs: FormatPreferences,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = if (isoDate.isBlank()) "Pick date" else formatDateIso(isoDate, prefs),
            style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AdvancedTotalsCard(result: AdvancedAnalyticsResult, prefs: FormatPreferences) {
    val colors = LocalAppColors.current
    val months = remember(result.monthly) { result.monthly.takeLast(12) }
    val maxValue = remember(months) {
        months.maxOfOrNull { maxOf(it.income, it.expenses) }?.coerceAtLeast(1.0) ?: 1.0
    }
    AppleGroupedCard(modifier = Modifier.testTag("analytics_advanced_totals")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Selected range", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${formatShort(result.rangeStart)} – ${formatShort(result.rangeEnd)}",
                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Net", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        converted(result, prefs, result.netUsd),
                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (result.netUsd < 0) colors.destructive else colors.success,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric(result, prefs, "Income", result.incomeUsd, colors.success, Modifier.weight(1f))
                Metric(result, prefs, "Expenses", result.expensesUsd, colors.destructive, Modifier.weight(1f))
                Metric(result, prefs, "Savings", result.savingsRate, colors.accentStrong, Modifier.weight(1f), percent = true)
            }
            if (months.isNotEmpty()) {
                Text("Monthly trend", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    months.forEach { point ->
                        Column(
                            Modifier.width(34.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Row(
                                Modifier.height(70.dp),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Box(
                                    Modifier
                                        .width(11.dp)
                                        .height((64.0 * (point.income / maxValue)).dp.coerceAtLeast(2.dp))
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                        .background(colors.accent),
                                )
                                Box(
                                    Modifier
                                        .width(11.dp)
                                        .height((64.0 * (point.expenses / maxValue)).dp.coerceAtLeast(2.dp))
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                        .background(colors.chartSecondary),
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = point.month,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (result.monthly.size > months.size) {
                    Text(
                        text = "Showing the last 12 of ${result.monthly.size} months.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Metric(
    result: AdvancedAnalyticsResult,
    prefs: FormatPreferences,
    label: String,
    value: Double,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    percent: Boolean = false,
) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = if (percent) "${value.toInt()}%" else converted(result, prefs, value),
            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AdvancedBreakdownsCard(
    result: AdvancedAnalyticsResult,
    prefs: FormatPreferences,
    onOpenCategory: (String) -> Unit,
    onOpenAccount: (String) -> Unit,
) {
    if (result.byCategory.isEmpty() && result.byAccount.isEmpty()) return
    AppleGroupedCard(modifier = Modifier.testTag("analytics_advanced_breakdowns")) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (result.byCategory.isNotEmpty()) {
                BreakdownGroup(
                    title = "Spending by category",
                    rows = result.byCategory.take(6),
                    result = result,
                    prefs = prefs,
                    onOpen = { id -> onOpenCategory(id) },
                )
            }
            if (result.byAccount.isNotEmpty()) {
                BreakdownGroup(
                    title = "Spending by account",
                    rows = result.byAccount.take(6),
                    result = result,
                    prefs = prefs,
                    onOpen = { id -> onOpenAccount(id) },
                )
            }
        }
    }
}

@Composable
private fun BreakdownGroup(
    title: String,
    rows: List<AnalyticsBreakdown>,
    result: AdvancedAnalyticsResult,
    prefs: FormatPreferences,
    onOpen: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    val max = remember(rows) { rows.maxOfOrNull { it.amountUsd }?.coerceAtLeast(1.0) ?: 1.0 }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        rows.forEach { row ->
            val clickable = row.id != null
            val rowModifier = Modifier
                .fillMaxWidth()
                .then(
                    if (clickable) Modifier.clickable { row.id?.let(onOpen) } else Modifier
                )
            Column(rowModifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = converted(result, prefs, row.amountUsd),
                        style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppleProgressBar(
                        fraction = (row.amountUsd / max).toFloat().coerceIn(0f, 1f),
                        color = colors.accent,
                        height = 5.dp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${row.count} txn${if (row.count == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupAnalyticsCard(result: AdvancedAnalyticsResult, prefs: FormatPreferences) {
    AppleGroupedCard(modifier = Modifier.testTag("analytics_group_analytics_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Group analytics", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (result.groups.isEmpty()) {
                Text(
                    "No shared group expenses in this range.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                result.groups.forEach { group ->
                    GroupAnalyticsRow(group, result, prefs)
                }
            }
        }
    }
}

@Composable
private fun GroupAnalyticsRow(
    group: GroupAnalyticsSummary,
    result: AdvancedAnalyticsResult,
    prefs: FormatPreferences,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = group.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${group.expenseCount} shared",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "Your share ${converted(result, prefs, group.yourShareUsd)} · You paid ${converted(result, prefs, group.youPaidUsd)}",
            style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (kotlin.math.abs(group.settlementNetUsd) >= 0.01) {
            val positive = group.settlementNetUsd > 0
            Text(
                text = "Settlements ${if (positive) "received" else "sent"} ${converted(result, prefs, kotlin.math.abs(group.settlementNetUsd))}",
                style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                color = if (positive) LocalAppColors.current.success else LocalAppColors.current.warning,
            )
        }
    }
}

@Composable
private fun ForecastCard(result: AdvancedAnalyticsResult, prefs: FormatPreferences) {
    val colors = LocalAppColors.current
    AppleGroupedCard(modifier = Modifier.testTag("analytics_forecast_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Cash-flow outlook", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Simple projection from the last ${result.forecast30.basedOnDays} days of average income and spending. Not a guarantee.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ForecastColumn(
                    title = "Next 30 days",
                    summary = result.forecast30,
                    result = result,
                    prefs = prefs,
                    modifier = Modifier.weight(1f),
                )
                ForecastColumn(
                    title = "Next 90 days",
                    summary = result.forecast90,
                    result = result,
                    prefs = prefs,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = "Net is projected income minus projected spending.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ForecastColumn(
    title: String,
    summary: ForecastSummary,
    result: AdvancedAnalyticsResult,
    prefs: FormatPreferences,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "In ${converted(result, prefs, summary.incomeUsd)}",
            style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
            color = colors.success,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "Out ${converted(result, prefs, summary.expensesUsd)}",
            style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
            color = colors.destructive,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "Net ${converted(result, prefs, summary.netUsd)}",
            style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
            fontWeight = FontWeight.Bold,
            color = if (summary.netUsd < 0) colors.destructive else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatShort(iso: String): String = runCatching {
    val date = java.time.LocalDate.parse(iso)
    java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.US).format(date)
}.getOrDefault(iso)

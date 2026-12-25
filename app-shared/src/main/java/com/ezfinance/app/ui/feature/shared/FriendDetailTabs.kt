package com.ezfinance.app.ui.feature.shared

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.feature.groups.formatDetailTimestamp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private fun friendDateHeader(raw: String, locale: Locale): String {
    val parsed = parseExpenseDate(raw)
    val today = LocalDate.now()
    val dayMonth = parsed.format(DateTimeFormatter.ofPattern("d MMM", locale))
    return when (parsed) {
        today -> "Today, $dayMonth"
        today.minusDays(1) -> "Yesterday, $dayMonth"
        else -> parsed.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", locale))
    }
}

fun LazyListScope.friendTransactionsTabContent(
    transactions: List<FriendTransactionItem>,
    filter: FriendTxFilter,
    onFilterChange: (FriendTxFilter) -> Unit,
    sharedGroupRows: List<FriendGroupRow>,
    friendName: String,
    locale: Locale,
    onOpenDirectDetail: (groupId: String, expenseId: String) -> Unit,
    onOpenGroupExpenseDetail: (groupId: String, expenseId: String) -> Unit,
    onOpenPaymentDetail: (groupId: String, settlementId: String) -> Unit,
    onOpenGroup: (groupId: String) -> Unit,
) {
    item(key = "friend_tx_filters") {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FriendTxFilter.entries.forEach { option ->
                val count = when (option) {
                    FriendTxFilter.ALL -> transactions.size
                    FriendTxFilter.DIRECT -> transactions.count { it is FriendTransactionItem.DirectEntry }
                    FriendTxFilter.GROUPS -> transactions.count { it is FriendTransactionItem.GroupExpense }
                    FriendTxFilter.PAYMENTS -> transactions.count { it is FriendTransactionItem.Payment }
                }
                val selected = option == filter
                FilterPillChip(
                    label = if (count > 0) "${option.label} ($count)" else option.label,
                    selected = selected,
                    testTag = "friend_tx_filter_${option.name.lowercase()}",
                    onClick = { onFilterChange(option) },
                )
            }
        }
    }

    val filtered = when (filter) {
        FriendTxFilter.ALL -> transactions
        FriendTxFilter.DIRECT -> transactions.filterIsInstance<FriendTransactionItem.DirectEntry>()
        FriendTxFilter.GROUPS -> transactions.filterIsInstance<FriendTransactionItem.GroupExpense>()
        FriendTxFilter.PAYMENTS -> transactions.filterIsInstance<FriendTransactionItem.Payment>()
    }

    if (filtered.isEmpty()) {
        item(key = "friend_tx_empty") {
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        when (filter) {
                            FriendTxFilter.ALL -> "No transactions yet"
                            FriendTxFilter.DIRECT -> "No 1-on-1 entries yet"
                            FriendTxFilter.GROUPS -> "No shared group expenses yet"
                            FriendTxFilter.PAYMENTS -> "No payments recorded yet"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Tap \"I gave\" or \"I got\" above to log a 1-on-1 entry with $friendName, or add them to a group.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    } else {
        val grouped = filtered.groupBy { parseExpenseDate(it.sortDate).toString() }
        grouped.entries.forEach { (dateKey, dayItems) ->
            item(key = "friend_tx_day_$dateKey") {
                Text(
                    friendDateHeader(dateKey, locale),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp),
                )
            }
            item(key = "friend_tx_card_$dateKey") {
                AppleGroupedCard {
                    Column {
                        dayItems.forEachIndexed { idx, item ->
                            FriendTransactionRow(
                                item = item,
                                locale = locale,
                                onClick = {
                                    when (item) {
                                        is FriendTransactionItem.DirectEntry ->
                                            onOpenDirectDetail(item.groupId, item.expense.id)
                                        is FriendTransactionItem.GroupExpense ->
                                            onOpenGroupExpenseDetail(item.groupId, item.expense.id)
                                        is FriendTransactionItem.Payment ->
                                            onOpenPaymentDetail(item.groupId, item.settlement.id)
                                    }
                                },
                            )
                            if (idx < dayItems.lastIndex) AppleHairlineDivider(startInset = 50.dp)
                        }
                    }
                }
            }
        }
    }

    // Compact shared groups section at the bottom of Transactions
    if (sharedGroupRows.isNotEmpty() && (filter == FriendTxFilter.ALL || filter == FriendTxFilter.GROUPS)) {
        item(key = "friend_groups_hdr") {
            Text(
                "Shared groups (${sharedGroupRows.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        item(key = "friend_groups_card") {
            val colors = LocalAppColors.current
            AppleGroupedCard {
                Column {
                    sharedGroupRows.forEachIndexed { idx, row ->
                        val accent = if (row.delta > 0.01) colors.success else colors.warning
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .applePressClickable { onOpenGroup(row.groupId) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(colors.accentSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(row.icon, fontSize = 18.sp)
                            }
                            Text(
                                row.groupName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (abs(row.delta) <= 0.01) {
                                Text(
                                    "settled",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.success,
                                    modifier = Modifier
                                        .clip(Capsule())
                                        .background(colors.success.copy(alpha = 0.14f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            } else {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        if (row.delta > 0) "owes you" else "you owe",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                    )
                                    Text(
                                        sharedMoney(row.currency, abs(row.delta)),
                                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                    )
                                }
                            }
                        }
                        if (idx < sharedGroupRows.lastIndex) AppleHairlineDivider(startInset = 50.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendTransactionRow(
    item: FriendTransactionItem,
    locale: Locale,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val timeText = formatExpenseShortTime(item.sortDate, locale)

    val (title, subtitle, amountLabel, amountTopText, accent) = when (item) {
        is FriendTransactionItem.DirectEntry -> {
            val a = if (item.iGave) colors.success else colors.warning
            RowVisual(
                title = item.expense.title.ifBlank { if (item.iGave) "I gave" else "I got" },
                subtitle = listOfNotNull(
                    if (item.iGave) "I gave" else "I got",
                    timeText,
                ).joinToString(" · "),
                amountLabel = sharedMoney(item.currency, item.expense.amount),
                amountTop = if (item.iGave) "you gave" else "you got",
                accent = a,
            )
        }
        is FriendTransactionItem.GroupExpense -> {
            val a = when {
                item.myImpact > 0.01 -> colors.success
                item.myImpact < -0.01 -> colors.warning
                else -> scheme.onSurfaceVariant
            }
            val subParts = buildList {
                add("Total ${sharedMoney(item.currency, item.expense.amount)}")
                if (item.myShare > 0.01) add("Your share ${sharedMoney(item.currency, item.myShare)}")
                if (timeText != null) add(timeText)
            }
            RowVisual(
                title = item.expense.title.ifBlank { item.category.label },
                subtitle = subParts.joinToString(" · "),
                amountLabel = sharedMoney(item.currency, abs(item.myImpact)),
                amountTop = when {
                    item.myImpact > 0.01 -> "you lent"
                    item.myImpact < -0.01 -> "you owe"
                    else -> "settled"
                },
                accent = a,
            )
        }
        is FriendTransactionItem.Payment -> {
            val a = if (item.iPaidFriend) colors.accentStrong else colors.success
            RowVisual(
                title = if (item.iPaidFriend) "You paid" else "Received payment",
                subtitle = listOfNotNull(
                    item.settlement.method.replaceFirstChar { it.uppercase() }.ifBlank { "Payment" },
                    timeText,
                ).joinToString(" · "),
                amountLabel = sharedMoney(item.currency, item.settlement.amount),
                amountTop = if (item.iPaidFriend) "paid" else "received",
                accent = a,
            )
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .applePressClickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (item) {
            is FriendTransactionItem.DirectEntry -> {
                val arrowColor = if (item.iGave) colors.success else colors.warning
                val arrowIcon = if (item.iGave) SharedIcons.ArrowOutRight else SharedIcons.ArrowInLeft
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(arrowColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = arrowIcon,
                        contentDescription = if (item.iGave) "I gave" else "I got",
                        tint = arrowColor,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
            is FriendTransactionItem.GroupExpense -> {
                // Match GroupDetailTabs.kt exact expense tile style
                val tileColors = listOf(
                    Color(0xFFFF8F6B) to Color(0xFF1D2229),
                    Color(0xFFEA7BC5) to Color(0xFF1D2229),
                    Color(0xFF42C4DC) to Color(0xFF1D2229),
                    Color(0xFFF6B94E) to Color(0xFF1D2229),
                    Color(0xFF6B85FF) to Color(0xFF1D2229),
                )
                val (tileBg, tileFg) = tileColors[(item.expense.title.lowercase().hashCode() and 0x7FFFFFFF) % tileColors.size]
                val useEmoji = item.category.key != "general"
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (useEmoji) scheme.surfaceVariant.copy(alpha = 0.75f) else tileBg),
                    contentAlignment = Alignment.Center,
                ) {
                    if (useEmoji) {
                        Text(item.category.emoji, fontSize = 21.sp)
                    } else {
                        Text(
                            item.expense.title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = tileFg,
                        )
                    }
                }
            }
            is FriendTransactionItem.Payment -> {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.success.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("💸", fontSize = 20.sp)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SourceBadge(label = item.groupName, isDirect = item.isDirect)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(amountTopText, style = MaterialTheme.typography.labelSmall, color = accent)
            Text(
                amountLabel,
                style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
    }
}

private data class RowVisual(
    val title: String,
    val subtitle: String,
    val amountLabel: String,
    val amountTop: String,
    val accent: Color,
)

@Composable
internal fun SourceBadge(label: String, isDirect: Boolean) {
    val colors = LocalAppColors.current
    val bg = if (isDirect) colors.accentSoft else colors.success.copy(alpha = 0.12f)
    val fg = if (isDirect) colors.accentStrong else colors.success
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = fg,
        maxLines = 1,
        modifier = Modifier
            .clip(Capsule())
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
internal fun FilterPillChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .heightIn(min = 38.dp)
            .clip(Capsule())
            .background(if (selected) colors.success else scheme.surface)
            .border(
                width = 0.75.dp,
                color = if (selected) colors.success else scheme.outlineVariant,
                shape = Capsule(),
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else scheme.onSurface,
            maxLines = 1,
        )
    }
}

fun LazyListScope.friendAnalyticsTabContent(
    snapshot: FriendAnalyticsSnapshot,
    availableCurrencies: List<String>,
    selectedCurrency: String,
    onSelectCurrency: (String) -> Unit,
    includeGroups: Boolean,
    onToggleIncludeGroups: (Boolean) -> Unit,
    onDrillDownFilter: (FriendTxFilter) -> Unit = {},
    onOpenGroup: (groupId: String) -> Unit = {},
) {
    item(key = "friend_analytics_controls") {
        val colors = LocalAppColors.current
        AppleGroupedCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (availableCurrencies.size > 1) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        availableCurrencies.forEach { cur ->
                            FilterPillChip(
                                label = "${sharedCurrencySymbol(cur)} $cur",
                                selected = cur.equals(selectedCurrency, ignoreCase = true),
                                testTag = "friend_analytics_cur_${cur.lowercase()}",
                                onClick = { onSelectCurrency(cur) },
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Include shared groups", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Combine group splits with 1-on-1 entries in ${sharedCurrencySymbol(snapshot.currency)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = includeGroups,
                        onCheckedChange = onToggleIncludeGroups,
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.success),
                        modifier = Modifier.testTag("friend_analytics_include_groups_switch"),
                    )
                }
            }
        }
    }

    if (snapshot.txCount == 0) {
        item(key = "friend_analytics_empty") {
            AppleGroupedCard {
                Text(
                    "No ${sharedCurrencySymbol(snapshot.currency)} transactions yet to chart.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    item(key = "friend_analytics_summary") {
        val colors = LocalAppColors.current
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AnalyticsStatCard(
                label = "You gave / lent",
                value = sharedMoney(snapshot.currency, snapshot.totalGave),
                tint = colors.success,
                modifier = Modifier.weight(1f),
            )
            AnalyticsStatCard(
                label = "You got / owe",
                value = sharedMoney(snapshot.currency, snapshot.totalGot),
                tint = colors.warning,
                modifier = Modifier.weight(1f),
            )
        }
    }

    val totalVol = (snapshot.directVolume + snapshot.groupVolume).coerceAtLeast(0.01)
    if (snapshot.directVolume > 0.0 || snapshot.groupVolume > 0.0) {
        item(key = "friend_analytics_split") {
            val colors = LocalAppColors.current
            val directFrac = (snapshot.directVolume / totalVol).toFloat().coerceIn(0f, 1f)
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Direct vs Groups", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(Capsule())
                            .background(colors.success.copy(alpha = 0.2f)),
                    ) {
                        if (directFrac > 0f) {
                            Box(
                                Modifier
                                    .fillMaxHeight()
                                    .weight(directFrac.coerceAtLeast(0.02f))
                                    .background(colors.accentStrong),
                            )
                        }
                        if (directFrac < 1f) {
                            Box(
                                Modifier
                                    .fillMaxHeight()
                                    .weight((1f - directFrac).coerceAtLeast(0.02f))
                                    .background(colors.success),
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "Direct ${sharedMoney(snapshot.currency, snapshot.directVolume)}",
                            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                            color = colors.accentStrong,
                            modifier = Modifier
                                .clickable { onDrillDownFilter(FriendTxFilter.DIRECT) }
                                .padding(vertical = 4.dp)
                                .testTag("friend_analytics_drill_direct"),
                        )
                        Text(
                            "Groups ${sharedMoney(snapshot.currency, snapshot.groupVolume)}",
                            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                            color = colors.success,
                            modifier = Modifier
                                .clickable { onDrillDownFilter(FriendTxFilter.GROUPS) }
                                .padding(vertical = 4.dp)
                                .testTag("friend_analytics_drill_groups"),
                        )
                    }
                }
            }
        }
    }

    if (snapshot.balanceTimeline.size >= 2) {
        item(key = "friend_analytics_balance_trend") {
            val colors = LocalAppColors.current
            val scheme = MaterialTheme.colorScheme
            val pts = snapshot.balanceTimeline
            val minV = pts.minOf { it.cumulativeNet }.coerceAtMost(0.0)
            val maxV = pts.maxOf { it.cumulativeNet }.coerceAtLeast(0.0)
            val span = (maxV - minV).coerceAtLeast(1.0)
            val endNet = pts.last().cumulativeNet
            val lineColor = if (endNet >= 0.0) colors.success else colors.warning
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Pairwise balance over time", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            (if (endNet >= 0) "+" else "-") + sharedMoney(snapshot.currency, abs(endNet)),
                            style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                            fontWeight = FontWeight.Bold,
                            color = lineColor,
                        )
                    }
                    Canvas(
                        Modifier
                            .fillMaxWidth()
                            .height(86.dp)
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                    ) {
                        val zeroY = size.height * (1f - ((0.0 - minV) / span).toFloat())
                        drawLine(
                            color = scheme.outlineVariant.copy(alpha = 0.6f),
                            start = Offset(0f, zeroY),
                            end = Offset(size.width, zeroY),
                            strokeWidth = 2f,
                        )
                        val path = Path()
                        val stepX = if (pts.size > 1) size.width / (pts.size - 1) else size.width
                        pts.forEachIndexed { idx, p ->
                            val x = idx * stepX
                            val y = size.height * (1f - ((p.cumulativeNet - minV) / span).toFloat())
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path = path, color = lineColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
                        pts.forEachIndexed { idx, p ->
                            val x = idx * stepX
                            val y = size.height * (1f - ((p.cumulativeNet - minV) / span).toFloat())
                            drawCircle(color = lineColor, radius = 6f, center = Offset(x, y))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        pts.forEach { p ->
                            Text(p.label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    // Monthly bars (last 6 months)
    item(key = "friend_analytics_monthly") {
        val colors = LocalAppColors.current
        val scheme = MaterialTheme.colorScheme
        val maxVal = snapshot.monthly.maxOfOrNull { maxOf(it.gaveAmount, it.gotAmount) }?.coerceAtLeast(1.0) ?: 1.0
        AppleGroupedCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Last 6 months", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    snapshot.monthly.forEach { bucket ->
                        val gaveH = ((bucket.gaveAmount / maxVal) * 76).toInt().dp
                        val gotH = ((bucket.gotAmount / maxVal) * 76).toInt().dp
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Box(
                                    Modifier
                                        .width(10.dp)
                                        .height(if (bucket.gaveAmount > 0) gaveH.coerceAtLeast(6.dp) else 2.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (bucket.gaveAmount > 0) colors.success else scheme.outlineVariant.copy(alpha = 0.4f)),
                                )
                                Box(
                                    Modifier
                                        .width(10.dp)
                                        .height(if (bucket.gotAmount > 0) gotH.coerceAtLeast(6.dp) else 2.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (bucket.gotAmount > 0) colors.warning else scheme.outlineVariant.copy(alpha = 0.4f)),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(bucket.label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("● Gave / lent", style = MaterialTheme.typography.labelSmall, color = colors.success)
                    Text("● Got / owe", style = MaterialTheme.typography.labelSmall, color = colors.warning)
                }
            }
        }
    }

    if (snapshot.groupContributions.isNotEmpty()) {
        item(key = "friend_analytics_group_contrib") {
            val colors = LocalAppColors.current
            val scheme = MaterialTheme.colorScheme
            val maxVol = snapshot.groupContributions.maxOf { it.volume }.coerceAtLeast(1.0)
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Shared-group contribution", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    snapshot.groupContributions.forEach { gc ->
                        val frac = (gc.volume / maxVol).toFloat().coerceIn(0.05f, 1f)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .applePressClickable { onOpenGroup(gc.groupId) }
                                .testTag("friend_analytics_group_${gc.groupId}")
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${gc.icon} ${gc.groupName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    sharedMoney(snapshot.currency, gc.volume),
                                    style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(Capsule())
                                    .background(scheme.surfaceVariant),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(frac)
                                        .height(6.dp)
                                        .clip(Capsule())
                                        .background(colors.success),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    item(key = "friend_analytics_settle_history") {
        val colors = LocalAppColors.current
        val scheme = MaterialTheme.colorScheme
        AppleGroupedCard(
            modifier = Modifier
                .applePressClickable { onDrillDownFilter(FriendTxFilter.PAYMENTS) }
                .testTag("friend_analytics_settle_history_card"),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Settle history", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        if (snapshot.settlementCount == 0) "No payments recorded in ${snapshot.currency}"
                        else "${snapshot.settlementCount} ${if (snapshot.settlementCount == 1) "payment" else "payments"} · Tap to view",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    sharedMoney(snapshot.currency, snapshot.settledTotal),
                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                    color = colors.success,
                )
            }
        }
    }

    if (snapshot.topExpenses.isNotEmpty()) {
        item(key = "friend_analytics_top_expenses") {
            val scheme = MaterialTheme.colorScheme
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Top expenses", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    snapshot.topExpenses.forEachIndexed { idx, item ->
                        val title = when (item) {
                            is FriendTransactionItem.DirectEntry -> item.expense.title
                            is FriendTransactionItem.GroupExpense -> item.expense.title
                            is FriendTransactionItem.Payment -> "Payment"
                        }
                        val amt = when (item) {
                            is FriendTransactionItem.DirectEntry -> item.expense.amount
                            is FriendTransactionItem.GroupExpense -> item.expense.amount
                            is FriendTransactionItem.Payment -> item.settlement.amount
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .applePressClickable {
                                    onDrillDownFilter(if (item.isDirect) FriendTxFilter.DIRECT else FriendTxFilter.GROUPS)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.groupName, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                            }
                            Text(sharedMoney(snapshot.currency, amt), style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle), fontWeight = FontWeight.Bold)
                        }
                        if (idx < snapshot.topExpenses.lastIndex) AppleHairlineDivider()
                    }
                }
            }
        }
    }

    if (snapshot.categories.isNotEmpty()) {
        item(key = "friend_analytics_categories") {
            val colors = LocalAppColors.current
            val maxCat = snapshot.categories.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Top categories", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    snapshot.categories.forEach { cat ->
                        val frac = (cat.amount / maxCat).toFloat().coerceIn(0.05f, 1f)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .applePressClickable { onDrillDownFilter(FriendTxFilter.ALL) }
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${cat.meta.emoji} ${cat.meta.label}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(
                                    sharedMoney(snapshot.currency, cat.amount),
                                    style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(Capsule())
                                    .background(colors.accentSoft),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(frac)
                                        .height(6.dp)
                                        .clip(Capsule())
                                        .background(colors.accentStrong),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsStatCard(
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    AppleGroupedCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                fontWeight = FontWeight.Bold,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

fun LazyListScope.friendActivityTabContent(
    items: List<FriendActivityItem>,
    locale: Locale,
    onOpenDirectDetail: (groupId: String, expenseId: String) -> Unit,
    onOpenGroupExpenseDetail: (groupId: String, expenseId: String) -> Unit,
    onOpenPaymentDetail: (groupId: String, settlementId: String) -> Unit,
) {
    if (items.isEmpty()) {
        item(key = "friend_activity_empty") {
            AppleGroupedCard {
                Text(
                    "No activity recorded yet. Adds, edits, deletes, and payments will appear here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    item(key = "friend_activity_card") {
        val scheme = MaterialTheme.colorScheme
        AppleGroupedCard {
            Column {
                items.forEachIndexed { idx, row ->
                    val canOpen = !row.entityId.isNullOrBlank() &&
                        !row.kind.contains("delete", ignoreCase = true)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (canOpen) {
                                    Modifier.applePressClickable {
                                        val eid = row.entityId ?: return@applePressClickable
                                        when {
                                            row.entityType == "settlement" || row.kind.contains("settlement") ->
                                                onOpenPaymentDetail(row.groupId, eid)
                                            row.isDirect ->
                                                onOpenDirectDetail(row.groupId, eid)
                                            else ->
                                                onOpenGroupExpenseDetail(row.groupId, eid)
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                row.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurface,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SourceBadge(label = row.sourceLabel, isDirect = row.isDirect)
                                Text(
                                    formatDetailTimestamp(row.createdAt, locale),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (idx < items.lastIndex) AppleHairlineDivider()
                }
            }
        }
    }
}

fun LazyListScope.friendSettlementsTabContent(
    transactions: List<FriendTransactionItem>,
    friendName: String,
    locale: Locale,
    onOpenPaymentDetail: (groupId: String, settlementId: String) -> Unit,
) {
    val payments = transactions.filterIsInstance<FriendTransactionItem.Payment>()
    if (payments.isEmpty()) {
        item(key = "friend_settlements_empty") {
            AppleGroupedCard {
                Text(
                    "No settlements recorded with $friendName yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    item(key = "friend_settlements_card") {
        val scheme = MaterialTheme.colorScheme
        val colors = LocalAppColors.current
        AppleGroupedCard {
            Column {
                payments.forEachIndexed { idx, p ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .applePressClickable { onOpenPaymentDetail(p.groupId, p.settlement.id) }
                            .testTag("friend_settlement_row_${p.settlement.id}")
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                if (p.iPaidFriend) "You paid $friendName" else "$friendName paid you",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                buildString {
                                    append(p.groupName)
                                    p.settlement.method?.takeIf { it.isNotBlank() }?.let { append(" · ${it.uppercase()}") }
                                    append(" · ${formatDetailTimestamp(p.sortDate, locale)}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                            p.settlement.notes?.takeIf { it.isNotBlank() }?.let { note ->
                                Text(note, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Text(
                            sharedMoney(p.currency, p.settlement.amount),
                            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                            fontWeight = FontWeight.Bold,
                            color = if (p.iPaidFriend) colors.warning else colors.success,
                        )
                    }
                    if (idx < payments.lastIndex) AppleHairlineDivider()
                }
            }
        }
    }
}

fun LazyListScope.friendGroupsTabContent(
    groupRows: List<FriendGroupRow>,
    onOpenGroup: (groupId: String) -> Unit,
    onSettleRow: (FriendGroupRow) -> Unit,
) {
    val shared = groupRows.filterNot { it.isDirect }
    if (shared.isEmpty()) {
        item(key = "friend_groups_empty") {
            AppleGroupedCard {
                Text(
                    "No active shared groups together yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    item(key = "friend_groups_card") {
        val scheme = MaterialTheme.colorScheme
        val colors = LocalAppColors.current
        AppleGroupedCard {
            Column {
                shared.forEachIndexed { idx, row ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .applePressClickable { onOpenGroup(row.groupId) }
                            .testTag("friend_group_row_${row.groupId}")
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(row.icon, fontSize = 22.sp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(row.groupName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                            Text(
                                when {
                                    row.delta > 0.01 -> "Owes you ${sharedMoney(row.currency, row.delta)}"
                                    row.delta < -0.01 -> "You owe ${sharedMoney(row.currency, kotlin.math.abs(row.delta))}"
                                    else -> "Settled up"
                                },
                                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                color = when {
                                    row.delta > 0.01 -> colors.success
                                    row.delta < -0.01 -> colors.warning
                                    else -> scheme.onSurfaceVariant
                                },
                            )
                        }
                        if (kotlin.math.abs(row.delta) > 0.01) {
                            androidx.compose.material3.TextButton(
                                onClick = { onSettleRow(row) },
                                modifier = Modifier.testTag("friend_group_settle_${row.groupId}"),
                            ) {
                                Text("Settle", color = colors.success, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (idx < shared.lastIndex) AppleHairlineDivider(startInset = 36.dp)
                }
            }
        }
    }
}


package com.ezfinance.app.ui.feature.groups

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.GroupBudgetRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.SharedHubLogic
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.feature.shared.sharedMoney
import com.ezfinance.app.ui.feature.shared.SharedAvatarCircle
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

data class ExpenseCategoryMeta(val key: String, val label: String, val emoji: String)

fun inferExpenseCategory(title: String, categoryId: String?): ExpenseCategoryMeta {
    val raw = "${categoryId.orEmpty()} $title".lowercase()
    return when {
        listOf("grocery", "groceries", "blinkit", "zepto", "instamart", "mart", "dmart", "bigbasket", "milk", "veggies").any { it in raw } ->
            ExpenseCategoryMeta("groceries", "Groceries", "🛒")
        listOf("uber", "ola", "rapido", "cab", "taxi", "auto", "metro", "train", "flight", "bus", "fuel", "petrol", "ride", "transport", "travel", "bike").any { it in raw } ->
            ExpenseCategoryMeta("transport", "Transport", "🚕")
        listOf("food", "zomato", "swiggy", "pizza", "burger", "dinner", "lunch", "breakfast", "cafe", "coffee", "tea", "samosa", "litti", "restaurant", "meal").any { it in raw } ->
            ExpenseCategoryMeta("food", "Food", "🍕")
        listOf("rent", "flat", "electricity", "water", "wifi", "internet", "gas", "bill", "utility").any { it in raw } ->
            ExpenseCategoryMeta("bills", "Bills", "🧾")
        listOf("movie", "party", "game", "netflix", "concert", "event", "fun").any { it in raw } ->
            ExpenseCategoryMeta("fun", "Fun", "🎉")
        else -> ExpenseCategoryMeta("general", "General", "🧾")
    }
}

private fun formatHumanDateHeader(isoDate: String, locale: Locale): String {
    val parsed = runCatching { LocalDate.parse(isoDate.take(10)) }.getOrNull() ?: return isoDate.ifBlank { "Recent" }
    val today = LocalDate.now()
    val dayMonth = parsed.format(DateTimeFormatter.ofPattern("d MMM", locale))
    return when (parsed) {
        today -> "Today, $dayMonth"
        today.minusDays(1) -> "Yesterday, $dayMonth"
        else -> parsed.format(DateTimeFormatter.ofPattern("EEE, d MMM", locale))
    }
}

private fun relativeAgoFromIso(iso: String): String {
    val ms = runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull() ?: return iso.take(10)
    val diffSec = ((System.currentTimeMillis() - ms) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "just now"
        diffSec < 3600 -> "${diffSec / 60}m ago"
        diffSec < 86400 -> "${diffSec / 3600}h ago"
        diffSec < 604800 -> "${diffSec / 86400}d ago"
        else -> iso.take(10)
    }
}

sealed interface GroupFeedEntry {
    val sortDate: String
    val id: String
    data class Expense(val row: SplitExpenseRow, val category: ExpenseCategoryMeta) : GroupFeedEntry {
        override val sortDate: String get() = row.date
        override val id: String get() = "exp-${row.id}"
    }
    data class Payment(val row: SettlementRow) : GroupFeedEntry {
        override val sortDate: String get() = row.date
        override val id: String get() = "pay-${row.id}"
    }
}

fun LazyListScope.expensesTabContent(
    summary: GroupSummary,
    currentUserId: String,
    memberNames: Map<String, String>,
    filterKey: String,
    locale: Locale,
    onSelectFilter: (String) -> Unit,
    onEditExpense: (SplitExpenseRow) -> Unit,
    onTapSettlement: (SettlementRow) -> Unit,
    showInlineFilters: Boolean = true,
    pendingExpenseIds: Set<String> = emptySet(),
    pendingSettlementIds: Set<String> = emptySet(),
) {
    val categories = summary.expenses.map { inferExpenseCategory(it.title, it.categoryId) }.distinctBy { it.key }

    if (showInlineFilters) item(key = "exp_filters") {
        val colors = LocalAppColors.current
        val scheme = MaterialTheme.colorScheme
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                Triple("all", "All", true),
                Triple("you_paid", "You paid", false),
                Triple("you_owe", "You owe", false),
            ).forEach { (key, label, isAll) ->
                val active = filterKey == key
                Row(
                    Modifier
                        .applePressClickable(pressedScale = 0.94f) { onSelectFilter(key) }
                        .clip(Capsule())
                        .background(if (active) colors.success.copy(alpha = 0.2f) else scheme.surface)
                        .border(1.dp, if (active) colors.success else scheme.outlineVariant.copy(alpha = 0.55f), Capsule())
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isAll && active) {
                        Icon(SharedIcons.Check, contentDescription = null, tint = colors.success, modifier = Modifier.size(14.dp))
                    }
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) colors.success else scheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
            categories.forEach { cat ->
                val active = filterKey == "cat:${cat.key}"
                Row(
                    Modifier
                        .applePressClickable(pressedScale = 0.94f) { onSelectFilter("cat:${cat.key}") }
                        .clip(Capsule())
                        .background(if (active) colors.success.copy(alpha = 0.2f) else scheme.surface)
                        .border(1.dp, if (active) colors.success else scheme.outlineVariant.copy(alpha = 0.55f), Capsule())
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(cat.emoji, fontSize = 13.sp)
                    Text(
                        cat.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) colors.success else scheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
    }

    val memberKeyByMemberId = summary.members.associate { it.id to (it.userId ?: it.id) }
    val sharesByExpense = summary.shares.groupBy { it.splitExpenseId }

    fun myDeltaForExpense(exp: SplitExpenseRow): Double {
        val expShares = sharesByExpense[exp.id].orEmpty()
        val myShare = expShares.filter {
            val k = it.userId ?: it.groupMemberId?.let { id -> memberKeyByMemberId[id] } ?: it.groupMemberId
            k == currentUserId
        }
        return myShare.sumOf { it.paidAmount - it.shareAmount }
    }

    val feedEntries = buildList {
        summary.expenses.forEach { exp ->
            val cat = inferExpenseCategory(exp.title, exp.categoryId)
            val delta = myDeltaForExpense(exp)
            val include = when {
                filterKey == "all" -> true
                filterKey == "you_paid" -> exp.payerUserId == currentUserId || delta > 0.01
                filterKey == "you_owe" -> delta < -0.01
                filterKey.startsWith("cat:") -> cat.key == filterKey.removePrefix("cat:")
                else -> true
            }
            if (include) add(GroupFeedEntry.Expense(exp, cat))
        }
        if (filterKey == "all") {
            summary.settlements.forEach { add(GroupFeedEntry.Payment(it)) }
        }
    }.sortedWith(compareByDescending<GroupFeedEntry> { it.sortDate }.thenByDescending { it is GroupFeedEntry.Payment })

    if (feedEntries.isEmpty()) {
        item(key = "exp_empty") {
            AppleGroupedCard {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("🧾", fontSize = 28.sp)
                    Text("No matching expenses", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Tap + Add expense below to record your first split.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }

    val byDate = feedEntries.groupBy { it.sortDate.take(10).ifBlank { "Recent" } }
    byDate.forEach { (dateKey, dayEntries) ->
        val daySpendTotal = dayEntries.filterIsInstance<GroupFeedEntry.Expense>().sumOf { it.row.amount }
        item(key = "hdr-$dateKey") {
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp, start = 2.dp, end = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    formatHumanDateHeader(dateKey, locale),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (daySpendTotal > 0.0) {
                    Text(
                        sharedMoney(summary.currency, daySpendTotal),
                        style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item(key = "grp-$dateKey") {
            val colors = LocalAppColors.current
            val scheme = MaterialTheme.colorScheme
            AppleGroupedCard {
                Column {
                    dayEntries.forEachIndexed { idx, entry ->
                        when (entry) {
                            is GroupFeedEntry.Payment -> {
                                val st = entry.row
                                val fromKey = st.fromMemberId?.let { memberKeyByMemberId[it] } ?: st.fromUserId
                                val toKey = st.toMemberId?.let { memberKeyByMemberId[it] } ?: st.toUserId
                                val fromLabel = if (fromKey == currentUserId) "You" else memberNames[fromKey] ?: "Member"
                                val toLabel = if (toKey == currentUserId) "You" else memberNames[toKey] ?: "Member"
                                val methodLabel = st.method.uppercase(locale).ifBlank { "CASH" }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { onTapSettlement(st) }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(Modifier.size(44.dp)) {
                                        Box(
                                            Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(colors.success.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text("💸", fontSize = 20.sp)
                                        }
                                        if (st.id in pendingSettlementIds) {
                                            PendingSyncOverlay(
                                                Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .testTag("pending_sync_settlement_${st.id}"),
                                            )
                                        }
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            "$fromLabel paid $toLabel",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "Payment • $methodLabel",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            sharedMoney(st.currency, st.amount),
                                            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.onSurface,
                                        )
                                        Text(
                                            "Settlement",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            is GroupFeedEntry.Expense -> {
                                val exp = entry.row
                                val expShares = sharesByExpense[exp.id].orEmpty()
                                val payerCount = expShares.count { it.paidAmount > 0.01 }
                                val payerLabel = when {
                                    payerCount > 1 -> "Paid by $payerCount people"
                                    exp.payerUserId == currentUserId -> "Paid by You"
                                    else -> "Paid by ${memberNames[exp.payerUserId] ?: "Member"}"
                                }
                                val splitCount = expShares.count { it.shareAmount > 0.01 }.coerceAtLeast(1)
                                val delta = myDeltaForExpense(exp)
                                val tileColors = listOf(
                                    Color(0xFFFF8F6B) to Color(0xFF1D2229),
                                    Color(0xFFEA7BC5) to Color(0xFF1D2229),
                                    Color(0xFF42C4DC) to Color(0xFF1D2229),
                                    Color(0xFFF6B94E) to Color(0xFF1D2229),
                                    Color(0xFF6B85FF) to Color(0xFF1D2229),
                                )
                                val (tileBg, tileFg) = tileColors[(exp.title.lowercase().hashCode() and 0x7FFFFFFF) % tileColors.size]
                                val useEmoji = entry.category.key != "general"

                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { onEditExpense(exp) }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(Modifier.size(44.dp)) {
                                        Box(
                                            Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (useEmoji) scheme.surfaceVariant.copy(alpha = 0.75f) else tileBg),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (useEmoji) {
                                                Text(entry.category.emoji, fontSize = 21.sp)
                                            } else {
                                                Text(
                                                    exp.title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                                    fontSize = 19.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = tileFg,
                                                )
                                            }
                                        }
                                        if (exp.id in pendingExpenseIds) {
                                            PendingSyncOverlay(
                                                Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .testTag("pending_sync_expense_${exp.id}"),
                                            )
                                        }
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            exp.title.ifBlank { "Expense" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "$payerLabel • $splitCount split",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            sharedMoney(exp.currency, exp.amount),
                                            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.onSurface,
                                        )
                                        when {
                                            abs(delta) <= 0.01 -> Text("Settled", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                            delta > 0 -> Text(
                                                "You get back ${sharedMoney(exp.currency, delta)}",
                                                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.success,
                                            )
                                            else -> Text(
                                                "You owe ${sharedMoney(exp.currency, abs(delta))}",
                                                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.warning,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (idx < dayEntries.lastIndex) AppleHairlineDivider(startInset = 56.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingSyncOverlay(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(Color(0xFFF6B94E))
            .border(1.5.dp, scheme.surface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Waiting to sync",
            tint = Color(0xFF1D2229),
            modifier = Modifier.size(11.dp),
        )
    }
}

fun LazyListScope.balancesTabContent(
    summary: GroupSummary,
    currentUserId: String,
    memberNames: Map<String, String>,
    onToggleSimplify: (Boolean) -> Unit,
    onSettleDebt: (fromKey: String, toKey: String, amount: Double) -> Unit,
    onRecordPayment: () -> Unit,
) {
    item(key = "bal_simplify") {
        val colors = LocalAppColors.current
        val scheme = MaterialTheme.colorScheme
        val count = summary.suggestions.size
        val subtitle = when (count) {
            0 -> "Everyone is settled up"
            1 -> "1 payment settles everyone"
            else -> "$count payments settle everyone"
        }
        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Simplify debts", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                Switch(
                    checked = summary.simplifyDebts,
                    onCheckedChange = onToggleSimplify,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = colors.success,
                    ),
                    modifier = Modifier.testTag("group_simplify_debts_switch"),
                )
            }
        }
    }

    item(key = "bal_suggested_hdr") {
        Text(
            "Suggested payments",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp),
        )
    }

    if (summary.suggestions.isEmpty()) {
        item(key = "bal_suggested_empty") {
            AppleGroupedCard {
                Text(
                    "All settled up — no payments needed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        item(key = "bal_suggested_list") {
            val colors = LocalAppColors.current
            val scheme = MaterialTheme.colorScheme
            AppleGroupedCard {
                Column {
                    summary.suggestions.forEachIndexed { idx, debt ->
                        val fromIsMe = debt.fromUserId == currentUserId
                        val toIsMe = debt.toUserId == currentUserId
                        val fromLabel = if (fromIsMe) "You" else memberNames[debt.fromUserId] ?: "Member"
                        val toLabel = if (toIsMe) "you" else memberNames[debt.toUserId] ?: "Member"
                        val verb = if (fromIsMe) "pay" else "pays"
                        val amountColor = when {
                            fromIsMe -> colors.warning
                            toIsMe -> colors.success
                            else -> scheme.onSurface
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SharedAvatarCircle(name = if (fromIsMe) "You" else fromLabel, sizeDp = 36)
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(fromLabel) }
                                    append(" $verb ")
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(toLabel) }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                sharedMoney(debt.currency, debt.amount),
                                style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                fontWeight = FontWeight.Bold,
                                color = amountColor,
                            )
                            Box(
                                Modifier
                                    .applePressClickable(pressedScale = 0.94f) {
                                        onSettleDebt(debt.fromUserId, debt.toUserId, debt.amount)
                                    }
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                            ) {
                                Text("Settle", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (idx < summary.suggestions.lastIndex) AppleHairlineDivider(startInset = 46.dp)
                    }
                }
            }
        }
    }

    item(key = "bal_everyone_hdr") {
        Text(
            "Everyone's balance",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp),
        )
    }

    item(key = "bal_everyone_card") {
        val colors = LocalAppColors.current
        val scheme = MaterialTheme.colorScheme
        AppleGroupedCard {
            Column {
                summary.members.forEachIndexed { idx, m ->
                    val key = m.userId ?: m.id
                    val isMe = key == currentUserId
                    val net = summary.memberNets.firstOrNull { it.memberId == key && it.currency == summary.currency }?.amount ?: 0.0
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SharedAvatarCircle(name = m.displayName, sizeDp = 38)
                        Row(
                            Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                if (isMe) "${m.displayName} (you)" else m.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (m.status == "placeholder") {
                                Text(
                                    "not joined",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(Capsule())
                                        .background(scheme.surfaceVariant.copy(alpha = 0.75f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (CurrencySpec.isZero(net, summary.currency)) {
                            Text(
                                "✓ settled up",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.success,
                                modifier = Modifier
                                    .clip(Capsule())
                                    .background(colors.success.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    if (net > 0) "is owed" else "owes",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (net > 0) colors.success else colors.warning,
                                )
                                Text(
                                    sharedMoney(summary.currency, abs(net)),
                                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = if (net > 0) colors.success else colors.warning,
                                )
                            }
                        }
                    }
                    if (idx < summary.members.lastIndex) AppleHairlineDivider(startInset = 50.dp)
                }
            }
        }
    }

    item(key = "bal_record_btn") {
        val colors = LocalAppColors.current
        val scheme = MaterialTheme.colorScheme
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .applePressClickable(pressedScale = 0.97f, onClick = onRecordPayment)
                .testTag("group_record_payment_button")
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(SharedIcons.Banknote, contentDescription = null, tint = colors.success, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Text("Record a payment", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.success)
        }
    }
}

fun LazyListScope.groupActivityTabContent(
    activity: List<ActivityRow>,
    actorFallbackName: String,
) {
    if (activity.isEmpty()) {
        item(key = "act_empty") {
            AppleGroupedCard {
                Text(
                    "No activity in this group yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    item(key = "act_card") {
        val scheme = MaterialTheme.colorScheme
        AppleGroupedCard {
            Column {
                activity.forEachIndexed { idx, row ->
                    val ago = remember(row.createdAt) { relativeAgoFromIso(row.createdAt) }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SharedAvatarCircle(name = actorFallbackName, sizeDp = 36)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                row.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                ago,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (idx < activity.lastIndex) AppleHairlineDivider(startInset = 48.dp)
                }
            }
        }
    }
}

fun LazyListScope.analyticsTabContent(
    summary: GroupSummary,
    currentUserId: String,
    memberNames: Map<String, String>,
    onOpenInvite: () -> Unit,
    onOpenSettle: () -> Unit,
    groupBudget: GroupBudgetRow? = null,
    onDrillDownExpenseFilter: (SharedHubLogic.GroupExpenseFilter) -> Unit = {},
    onOpenBudgetSettings: () -> Unit = {},
) {
    val waitingCount = summary.members.count { it.status == "placeholder" }
    if (waitingCount > 0) {
        item(key = "an_banner") {
            val colors = LocalAppColors.current
            Row(
                Modifier
                    .fillMaxWidth()
                    .applePressClickable(pressedScale = 0.98f, onClick = onOpenInvite)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.warning.copy(alpha = 0.14f))
                    .border(0.75.dp, colors.warning.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(SharedIcons.PersonPlus, contentDescription = null, tint = colors.warning, modifier = Modifier.size(20.dp))
                Text(
                    text = if (waitingCount == 1) "1 person is still waiting to join. Send the group link so they can claim their balance."
                    else "$waitingCount people are still waiting to join. Send the group link so they can claim their balance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.warning,
                    modifier = Modifier.weight(1f),
                )
                Icon(SharedIcons.ChevronRight, contentDescription = null, tint = colors.warning, modifier = Modifier.size(16.dp))
            }
        }
    }

    val startDate = SharedHubLogic.parseIsoDateOrNull(summary.startDate)
    val endDate = SharedHubLogic.parseIsoDateOrNull(summary.endDate)
    val hasDateScope = startDate != null || endDate != null
    val scopedExpenses = summary.expenses.filter { exp ->
        if (exp.deletedAt != null || !exp.currency.equals(summary.currency, ignoreCase = true)) return@filter false
        if (!hasDateScope) return@filter true
        val d = SharedHubLogic.parseIsoDateOrNull(exp.date) ?: return@filter false
        (startDate == null || !d.isBefore(startDate)) && (endDate == null || !d.isAfter(endDate))
    }
    val scopedExpenseIds = scopedExpenses.mapTo(mutableSetOf()) { it.id }
    val scopedShares = summary.shares.filter { it.splitExpenseId in scopedExpenseIds && it.currency.equals(summary.currency, ignoreCase = true) }

    val totalSpent = scopedExpenses.sumOf { it.amount }
    val stillToSettle = summary.suggestions.filter { it.currency.equals(summary.currency, ignoreCase = true) }.sumOf { it.amount }
    val activeDays = when {
        startDate != null && endDate != null && !endDate.isBefore(startDate) ->
            (ChronoUnit.DAYS.between(startDate, endDate) + 1L).coerceAtLeast(1L)
        scopedExpenses.isNotEmpty() -> {
            val dates = scopedExpenses.mapNotNull { SharedHubLogic.parseIsoDateOrNull(it.date) }
            if (dates.size >= 2) (ChronoUnit.DAYS.between(dates.min(), dates.max()) + 1L).coerceAtLeast(1L) else 1L
        }
        else -> 1L
    }
    val dailyBurn = totalSpent / activeDays.toDouble()

    val byCat = scopedExpenses
        .groupBy { inferExpenseCategory(it.title, it.categoryId) }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
        .entries
        .sortedByDescending { it.value }
    val topExpenses = scopedExpenses.sortedByDescending { it.amount }.take(5)

    val paidTotals = LinkedHashMap<String, Double>()
    val shareTotals = LinkedHashMap<String, Double>()
    scopedShares.forEach { sh ->
        val member = summary.members.firstOrNull { it.id == sh.groupMemberId }
        val key = sh.userId ?: member?.userId ?: sh.groupMemberId ?: return@forEach
        paidTotals[key] = (paidTotals[key] ?: 0.0) + sh.paidAmount
        shareTotals[key] = (shareTotals[key] ?: 0.0) + sh.shareAmount
    }
    val memberKeys = (paidTotals.keys + shareTotals.keys).distinct()
    val memberStats = memberKeys.map { key ->
        Triple(key, paidTotals[key] ?: 0.0, shareTotals[key] ?: 0.0)
    }.sortedByDescending { maxOf(it.second, it.third) }

    val myNet = summary.myNetByCurrency[summary.currency] ?: 0.0
    val budgetStatus = if (groupBudget != null && groupBudget.enabled && (groupBudget.groupCapMinor ?: 0L) > 0L) {
        SharedHubLogic.computeGroupBudgetStatus(
            budget = groupBudget,
            expenses = summary.expenses,
            shares = summary.shares,
            startDateIso = summary.startDate,
            endDateIso = summary.endDate,
        )
    } else null

    item(key = "an_hdr") {
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp, start = 2.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Group analytics",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasDateScope) {
                val scopeLabel = listOfNotNull(summary.startDate, summary.endDate).joinToString(" – ")
                Text(
                    "Scoped · $scopeLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalAppColors.current.success,
                    modifier = Modifier
                        .clip(Capsule())
                        .background(LocalAppColors.current.success.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }

    item(key = "an_kpi") {
        val colors = LocalAppColors.current
        val scheme = MaterialTheme.colorScheme
        AppleGroupedCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(scheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text("Total spent", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        Text(sharedMoney(summary.currency, totalSpent), style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(scheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text("Daily burn", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        Text(sharedMoney(summary.currency, dailyBurn), style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(scheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text("To settle", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        Text(
                            sharedMoney(summary.currency, stillToSettle),
                            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                            fontWeight = FontWeight.Bold,
                            color = if (stillToSettle > 0.01) colors.warning else colors.success,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    "${scopedExpenses.size} ${if (scopedExpenses.size == 1) "expense" else "expenses"} over $activeDays ${if (activeDays == 1L) "day" else "days"} · Tap any bar or row to filter",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }

    if (budgetStatus != null) {
        item(key = "an_budget_vs_actual") {
            val colors = LocalAppColors.current
            val scheme = MaterialTheme.colorScheme
            val barColor = when {
                budgetStatus.pct >= 100 -> scheme.error
                budgetStatus.pct >= 80 -> colors.warning
                else -> colors.success
            }
            val cur = groupBudget!!.baseCurrency
            val spentAmt = CurrencySpec.fromMinorUnits(budgetStatus.spentMinor, cur)
            val capAmt = CurrencySpec.fromMinorUnits(budgetStatus.effectiveCapMinor, cur)
            AppleGroupedCard(
                modifier = Modifier
                    .applePressClickable(onClick = onOpenBudgetSettings)
                    .testTag("group_analytics_budget_card"),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Budget vs actual", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(budgetStatus.period.label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                        Text(
                            "${budgetStatus.pct}%",
                            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                            fontWeight = FontWeight.Bold,
                            color = barColor,
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(Capsule())
                            .background(scheme.surfaceVariant),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(budgetStatus.progress.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .clip(Capsule())
                                .background(barColor),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(sharedMoney(cur, spentAmt), style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle), fontWeight = FontWeight.SemiBold)
                        Text("of ${sharedMoney(cur, capAmt)}", style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle), color = scheme.onSurfaceVariant)
                    }
                    if (budgetStatus.rolloverCarryoverMinor > 0L) {
                        val carryAmt = CurrencySpec.fromMinorUnits(budgetStatus.rolloverCarryoverMinor, cur)
                        Text(
                            "Includes ${sharedMoney(cur, carryAmt)} rollover carryover",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.success,
                        )
                    }
                    if (budgetStatus.crossedThresholds.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            budgetStatus.crossedThresholds.forEach { t ->
                                Text(
                                    "$t%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (t >= 100) scheme.error else colors.warning,
                                    modifier = Modifier
                                        .clip(Capsule())
                                        .background((if (t >= 100) scheme.error else colors.warning).copy(alpha = 0.14f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    if (budgetStatus.history.size > 1) {
                        val maxH = budgetStatus.history.maxOf { maxOf(it.spentMinor, it.capMinor) }.coerceAtLeast(1L)
                        Row(
                            Modifier.fillMaxWidth().height(64.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            budgetStatus.history.forEach { h ->
                                val hf = (h.spentMinor.toFloat() / maxH.toFloat()).coerceIn(0.05f, 1f)
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                    Box(
                                        Modifier
                                            .width(16.dp)
                                            .height((hf * 42).dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (h.capMinor > 0 && h.spentMinor > h.capMinor) scheme.error else colors.success),
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(h.label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Spend over time (monthly bars or daily buckets for short date ranges)
    item(key = "an_spend_over_time") {
        val colors = LocalAppColors.current
        val scheme = MaterialTheme.colorScheme
        data class TimeBucket(val label: String, val amount: Double, val fromIso: String, val toIso: String)
        val buckets = if (startDate != null && endDate != null && activeDays in 2L..14L) {
            (0 until activeDays.toInt()).map { off ->
                val d = startDate.plusDays(off.toLong())
                val amt = scopedExpenses.filter { SharedHubLogic.parseIsoDateOrNull(it.date) == d }.sumOf { it.amount }
                TimeBucket(d.dayOfMonth.toString(), amt, d.toString(), d.toString())
            }
        } else {
            val curYm = YearMonth.now()
            (5 downTo 0).map { back ->
                val ym = curYm.minusMonths(back.toLong())
                val amt = scopedExpenses.filter {
                    val d = SharedHubLogic.parseIsoDateOrNull(it.date)
                    d != null && YearMonth.from(d) == ym
                }.sumOf { it.amount }
                TimeBucket(
                    ym.format(DateTimeFormatter.ofPattern("MMM")),
                    amt,
                    ym.atDay(1).toString(),
                    ym.atEndOfMonth().toString(),
                )
            }
        }
        val maxB = buckets.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
        AppleGroupedCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Spend over time", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(
                    Modifier.fillMaxWidth().height(92.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    buckets.forEach { b ->
                        val h = ((b.amount / maxB) * 62).toInt().dp
                        Column(
                            Modifier
                                .clickable {
                                    onDrillDownExpenseFilter(
                                        SharedHubLogic.GroupExpenseFilter(dateFrom = b.fromIso, dateTo = b.toIso),
                                    )
                                }
                                .padding(horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Box(
                                Modifier
                                    .width(if (buckets.size > 8) 12.dp else 20.dp)
                                    .height(if (b.amount > 0.0) h.coerceAtLeast(6.dp) else 3.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (b.amount > 0.0) colors.success else scheme.outlineVariant.copy(alpha = 0.45f)),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(b.label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (byCat.isNotEmpty()) {
        item(key = "an_by_cat") {
            val colors = LocalAppColors.current
            val scheme = MaterialTheme.colorScheme
            val maxVal = byCat.maxOf { it.value }.coerceAtLeast(1.0)
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("By category", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    byCat.forEach { (cat, sum) ->
                        val frac = (sum / maxVal).toFloat().coerceIn(0.04f, 1f)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .applePressClickable {
                                    onDrillDownExpenseFilter(SharedHubLogic.GroupExpenseFilter(category = cat.key))
                                }
                                .testTag("group_analytics_cat_${cat.key}")
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${cat.emoji}  ${cat.label}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(sharedMoney(summary.currency, sum), style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle), fontWeight = FontWeight.SemiBold)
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
                                        .fillMaxHeight()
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

    if (memberStats.isNotEmpty()) {
        item(key = "an_by_member") {
            val colors = LocalAppColors.current
            val scheme = MaterialTheme.colorScheme
            val maxM = memberStats.maxOf { maxOf(it.second, it.third) }.coerceAtLeast(1.0)
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("By member", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    memberStats.forEach { (key, paid, share) ->
                        val name = if (key == currentUserId) "You" else memberNames[key] ?: "Member"
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .applePressClickable {
                                    onDrillDownExpenseFilter(SharedHubLogic.GroupExpenseFilter(memberId = key))
                                }
                                .testTag("group_analytics_member_$key")
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Paid ${sharedMoney(summary.currency, paid)} · Share ${sharedMoney(summary.currency, share)}",
                                    style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Box(Modifier.fillMaxWidth().height(5.dp).clip(Capsule()).background(scheme.surfaceVariant)) {
                                Box(Modifier.fillMaxWidth((paid / maxM).toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(Capsule()).background(colors.success))
                            }
                            Box(Modifier.fillMaxWidth().height(4.dp).clip(Capsule()).background(scheme.surfaceVariant)) {
                                Box(Modifier.fillMaxWidth((share / maxM).toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(Capsule()).background(colors.accentStrong))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("● Paid", style = MaterialTheme.typography.labelSmall, color = colors.success)
                        Text("● Share", style = MaterialTheme.typography.labelSmall, color = colors.accentStrong)
                    }
                }
            }
        }
    }

    if (topExpenses.isNotEmpty()) {
        item(key = "an_top_expenses") {
            val scheme = MaterialTheme.colorScheme
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Top expenses", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    topExpenses.forEachIndexed { idx, exp ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .applePressClickable {
                                    onDrillDownExpenseFilter(SharedHubLogic.GroupExpenseFilter(searchQuery = exp.title))
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(exp.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(exp.date, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                            }
                            Text(sharedMoney(exp.currency, exp.amount), style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle), fontWeight = FontWeight.Bold)
                        }
                        if (idx < topExpenses.lastIndex) AppleHairlineDivider()
                    }
                }
            }
        }
    }

    item(key = "an_pos_hdr") {
        Text(
            "Debt summary & your position",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp),
        )
    }

    item(key = "an_pos_card") {
        val colors = LocalAppColors.current
        val scheme = MaterialTheme.colorScheme
        AppleGroupedCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.success.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(SharedIcons.Banknote, contentDescription = null, tint = colors.success, modifier = Modifier.size(22.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when {
                                CurrencySpec.isZero(myNet, summary.currency) -> "You are all settled up"
                                myNet > 0 -> "You are owed ${sharedMoney(summary.currency, myNet)}"
                                else -> "You owe ${sharedMoney(summary.currency, abs(myNet))}"
                            },
                            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            if (summary.suggestions.isEmpty()) "No open debts in this group."
                            else "${summary.suggestions.size} suggested ${if (summary.suggestions.size == 1) "payment" else "payments"} totaling ${sharedMoney(summary.currency, stillToSettle)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    if (!CurrencySpec.isZero(myNet, summary.currency)) {
                        Text(
                            "Settle",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.success,
                            modifier = Modifier
                                .applePressClickable(onClick = onOpenSettle)
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}


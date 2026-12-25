package com.ezfinance.app.ui.feature.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.SharedHubLogic
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.feature.shared.SharedAvatarCircle
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.feature.shared.sharedMoney
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule
import kotlin.math.abs

/**
 * Members tab for Group Detail (all members equal — no admin/member permission split).
 */
fun LazyListScope.groupMembersTabContent(
    summary: GroupSummary,
    currentUserId: String,
    contactsByMemberKey: Map<String, ContactRow>,
    onMemberClick: (GroupMemberRow) -> Unit,
    onAddMember: () -> Unit,
) {
    item(key = "members_header") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${summary.members.size} members · All equal", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onAddMember, modifier = Modifier.testTag("members_tab_add_button")) {
                Text("Add member", fontWeight = FontWeight.Bold)
            }
        }
    }
    items(summary.members, key = { "member_${it.id}" }) { member ->
        val colors = LocalAppColors.current
        val scheme = MaterialTheme.colorScheme
        val key = member.userId ?: member.id
        val net = summary.memberNets.firstOrNull { it.memberId == key && CurrencySpec.isNonZero(it.amount, it.currency) }
        val contact = contactsByMemberKey[key] ?: contactsByMemberKey[member.id]
        AppleGroupedCard(
            modifier = Modifier
                .fillMaxWidth()
                .applePressClickable { onMemberClick(member) }
                .testTag("group_member_row_${member.id}"),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SharedAvatarCircle(name = member.displayName, sizeDp = 40)
                Column(Modifier.weight(1f)) {
                    Text(
                        if (member.userId == currentUserId) "${member.displayName} (You)" else member.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        when {
                            member.status == "placeholder" -> "Placeholder · waiting to claim"
                            contact != null -> "Saved friend"
                            else -> "Member"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = if (net == null) "Settled"
                    else if (net.amount > 0) "+${sharedMoney(net.currency, net.amount)}"
                    else "−${sharedMoney(net.currency, abs(net.amount))}",
                    style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                    color = when {
                        net == null -> scheme.onSurfaceVariant
                        net.amount > 0 -> colors.success
                        else -> colors.warning
                    },
                )
            }
        }
    }
}

/**
 * Full Member Detail Sheet (R9): Net balance, Settle with them, Their expenses,
 * Role & status (all equal), Remove member, Claim/invite, Open friend profile.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupMemberDetailSheet(
    member: GroupMemberRow,
    summary: GroupSummary,
    currentUserId: String,
    linkedContact: ContactRow?,
    onDismiss: () -> Unit,
    onSettleWithMember: () -> Unit,
    onFilterTheirExpenses: () -> Unit,
    onOpenInviteOrClaim: () -> Unit,
    onOpenFriendProfile: (ContactRow) -> Unit,
    onRemoveMember: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val key = member.userId ?: member.id
    val nets = summary.memberNets.filter { it.memberId == key && CurrencySpec.isNonZero(it.amount, it.currency) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = member.displayName, onClose = onDismiss)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SharedAvatarCircle(name = member.displayName, sizeDp = 46)
                Column {
                    Text(
                        if (member.status == "placeholder") "Placeholder member (not yet joined)" else "Active member · Equal access",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    if (nets.isEmpty()) {
                        Text("All settled up", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.success)
                    } else {
                        nets.forEach { n ->
                            Text(
                                "${if (n.amount > 0) "Gets back" else "Owes"} ${sharedMoney(n.currency, abs(n.amount))}",
                                style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                                fontWeight = FontWeight.Bold,
                                color = if (n.amount > 0) colors.success else colors.warning,
                            )
                        }
                    }
                }
            }
            if (member.userId != currentUserId) {
                EZButton(
                    text = "Settle with ${member.displayName}",
                    onClick = { onDismiss(); onSettleWithMember() },
                    modifier = Modifier.fillMaxWidth().testTag("member_sheet_settle"),
                )
            }
            AppleSecondaryButton(
                text = "View their expenses",
                onClick = { onDismiss(); onFilterTheirExpenses() },
                modifier = Modifier.fillMaxWidth().testTag("member_sheet_expenses"),
            )
            if (member.status == "placeholder") {
                AppleSecondaryButton(
                    text = "Claim / Invite",
                    onClick = { onDismiss(); onOpenInviteOrClaim() },
                    modifier = Modifier.fillMaxWidth().testTag("member_sheet_claim"),
                )
            }
            if (linkedContact != null) {
                AppleSecondaryButton(
                    text = "Open friend profile",
                    onClick = { onDismiss(); onOpenFriendProfile(linkedContact) },
                    modifier = Modifier.fillMaxWidth().testTag("member_sheet_friend_profile"),
                )
            }
            if (member.userId != currentUserId) {
                AppleDestructiveButton(
                    text = "Remove from group",
                    outlined = true,
                    onClick = { onDismiss(); onRemoveMember() },
                    modifier = Modifier.fillMaxWidth().testTag("member_sheet_remove"),
                )
            }
        }
    }
}

/** Inline expense filter strip: `All · You paid · You owe` + `Filters` button with active count badge. */
@Composable
fun GroupExpenseInlineFilters(
    filter: SharedHubLogic.GroupExpenseFilter,
    onSelectInline: (String) -> Unit,
    onOpenSheet: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val badge = filter.activeSheetFilterCount
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("all" to "All", "you_paid" to "You paid", "you_owe" to "You owe").forEach { (key, label) ->
            val selected = filter.inlineMode == key
            Box(
                Modifier
                    .heightIn(min = 38.dp)
                    .applePressClickable { onSelectInline(key) }
                    .testTag("expense_inline_filter_$key")
                    .clip(Capsule())
                    .background(if (selected) colors.success.copy(alpha = 0.2f) else scheme.surfaceVariant.copy(alpha = 0.55f))
                    .border(1.dp, if (selected) colors.success else scheme.outlineVariant.copy(alpha = 0.4f), Capsule())
                    .padding(horizontal = 13.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) colors.success else scheme.onSurface)
            }
        }
        Row(
            Modifier
                .heightIn(min = 38.dp)
                .applePressClickable(onClick = onOpenSheet)
                .testTag("expense_filters_button")
                .clip(Capsule())
                .background(if (badge > 0) colors.accentSoft else scheme.surfaceVariant.copy(alpha = 0.55f))
                .border(1.dp, if (badge > 0) colors.accent else scheme.outlineVariant.copy(alpha = 0.4f), Capsule())
                .padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Filters", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = if (badge > 0) colors.accentStrong else scheme.onSurface)
            if (badge > 0) {
                Box(
                    Modifier.size(18.dp).clip(CircleShape).background(colors.accentStrong),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$badge", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

/** Full Expense Filter Sheet (R10): Member, Category, Date range, Paid by, Currency, Type, Amount range, Search. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GroupExpenseFilterSheet(
    initial: SharedHubLogic.GroupExpenseFilter,
    summary: GroupSummary,
    onApply: (SharedHubLogic.GroupExpenseFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var search by remember { mutableStateOf(initial.searchQuery) }
    var memberId by remember { mutableStateOf(initial.memberId) }
    var paidById by remember { mutableStateOf(initial.paidByMemberId) }
    var category by remember { mutableStateOf(initial.category) }
    var currency by remember { mutableStateOf(initial.currency) }
    var expenseType by remember { mutableStateOf(initial.expenseType) }
    var minAmt by remember { mutableStateOf(initial.minAmount?.toString().orEmpty()) }
    var maxAmt by remember { mutableStateOf(initial.maxAmount?.toString().orEmpty()) }
    var dateFrom by remember { mutableStateOf(initial.dateFrom.orEmpty()) }
    var dateTo by remember { mutableStateOf(initial.dateTo.orEmpty()) }
    val currencies = remember(summary) { (listOf(summary.currency) + summary.expenses.map { it.currency }).distinct() }
    val categories = remember(summary) { summary.expenses.mapNotNull { it.categoryId?.takeIf(String::isNotBlank) }.distinct() }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(title = "Filter expenses", onClose = onDismiss)
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search title, notes, category") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("filter_search_input"),
            )
            if (summary.members.isNotEmpty()) {
                Text("Member", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    summary.members.forEach { m ->
                        val k = m.userId ?: m.id
                        FilterChipPill(m.displayName, memberId == k) { memberId = if (memberId == k) null else k }
                    }
                }
                Text("Paid by", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    summary.members.forEach { m ->
                        val k = m.userId ?: m.id
                        FilterChipPill(m.displayName, paidById == k) { paidById = if (paidById == k) null else k }
                    }
                }
            }
            if (categories.isNotEmpty()) {
                Text("Category", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.forEach { c ->
                        FilterChipPill(c, category == c) { category = if (category == c) null else c }
                    }
                }
            }
            if (currencies.size > 1) {
                Text("Currency", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    currencies.forEach { cur ->
                        FilterChipPill(cur, currency == cur) { currency = if (currency == cur) null else cur }
                    }
                }
            }
            Text("Split type", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("equal", "exact", "percent", "shares").forEach { t ->
                    FilterChipPill(t.replaceFirstChar(Char::uppercase), expenseType == t) {
                        expenseType = if (expenseType == t) null else t
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = minAmt,
                    onValueChange = { minAmt = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Min amount") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = maxAmt,
                    onValueChange = { maxAmt = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Max amount") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = dateFrom,
                    onValueChange = { dateFrom = it },
                    label = { Text("From (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = dateTo,
                    onValueChange = { dateTo = it },
                    label = { Text("To (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppleSecondaryButton(
                    text = "Clear all",
                    onClick = {
                        onApply(SharedHubLogic.GroupExpenseFilter(inlineMode = initial.inlineMode))
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).testTag("filter_clear_button"),
                )
                EZButton(
                    text = "Apply",
                    onClick = {
                        onApply(
                            SharedHubLogic.GroupExpenseFilter(
                                inlineMode = initial.inlineMode,
                                memberId = memberId,
                                category = category,
                                dateFrom = dateFrom.ifBlank { null },
                                dateTo = dateTo.ifBlank { null },
                                paidByMemberId = paidById,
                                currency = currency,
                                expenseType = expenseType,
                                minAmount = minAmt.toDoubleOrNull(),
                                maxAmount = maxAmt.toDoubleOrNull(),
                                searchQuery = search,
                            ),
                        )
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).testTag("filter_apply_button"),
                )
            }
        }
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .applePressClickable(onClick = onClick)
            .clip(Capsule())
            .background(if (selected) colors.accentSoft else scheme.surfaceVariant.copy(alpha = 0.5f))
            .border(1.dp, if (selected) colors.accent else scheme.outlineVariant.copy(alpha = 0.4f), Capsule())
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.accentStrong else scheme.onSurface,
        )
    }
}

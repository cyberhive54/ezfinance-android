package com.ezfinance.app.ui.feature.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.capture.VoiceParse
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.PayerContribution
import com.ezfinance.app.domain.SplitMode
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

/** Group-expense quick review sheet for voice splits using offline-first GroupsRepository & BigDecimal SplitCalculator. */
@Composable
fun GroupExpenseSheet(
    parse: VoiceParse,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
    modifier: Modifier = Modifier,
    repository: GroupsRepository = GroupsRepository(),
) {
    val colors = LocalAppColors.current
    var groups by remember { mutableStateOf<List<GroupSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selectedGroupId by remember { mutableStateOf(parse.groupId) }
    var title by remember { mutableStateOf(parse.merchant ?: parse.note ?: "Expense") }
    var amount by remember {
        mutableStateOf(
            parse.amount?.let { v -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() }.orEmpty(),
        )
    }
    var date by remember { mutableStateOf(parse.date?.takeIf { it.isNotBlank() } ?: LocalDate.now().toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val loaded = repository.load().getOrDefault(emptyList())
        groups = loaded
        if (selectedGroupId == null) selectedGroupId = loaded.firstOrNull()?.id
        loading = false
    }

    val selectedGroup = groups.firstOrNull { it.id == selectedGroupId }
    val memberIds = selectedGroup?.let { grp ->
        (grp.members.map { it.userId ?: it.id } + grp.memberNets.map { it.memberId } + listOf(grp.ownerUserId))
            .filter { it.isNotBlank() }
            .distinct()
    }.orEmpty()

    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleSheetHeader(
            title = "Group expense",
            subtitle = selectedGroup?.let { "${it.name} · Split equally (${memberIds.size})" } ?: "Split with a group",
            onClose = onDismiss,
        )

        when {
            loading -> EZSkeleton(rows = 2)
            groups.isEmpty() -> {
                AppleGroupedCard {
                    Text(
                        "No split groups found yet. Create a group in Splits > Groups first, then split into it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AppleSecondaryButton(text = "Close", onClick = onDismiss)
            }
            else -> {
                AppleGroupedCard {
                    if (parse.groupId == null) {
                        Text(
                            "Select group",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        EZPillRow(
                            options = groups,
                            selected = selectedGroup ?: groups.first(),
                            onSelect = { selectedGroupId = it.id },
                            label = { it.name },
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    EZField("Title", title, { title = it; error = null })
                    Spacer(Modifier.height(8.dp))
                    EZField(
                        label = "Amount (${selectedGroup?.currency ?: ""})".trim(),
                        value = amount,
                        onValueChange = { amount = it; error = null },
                    )
                    Spacer(Modifier.height(8.dp))
                    EZField("Date (YYYY-MM-DD)", date, { date = it; error = null })
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Split equally among ${memberIds.size} member(s).",
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    error?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.labelMedium, color = colors.destructive)
                    }
                }
                EZButton(
                    text = if (saving) "Saving…" else "Save expense",
                    onClick = {
                        val value = CurrencySpec.parseDecimalOrNull(amount)
                        val group = selectedGroup
                        when {
                            group == null -> error = "Choose a group first."
                            title.isBlank() -> error = "Title is required."
                            value == null || value <= BigDecimal.ZERO -> error = "Enter an amount greater than zero."
                            date.isBlank() -> error = "Enter a date."
                            else -> {
                                saving = true
                                val payer = group.ownerUserId.ifBlank { memberIds.firstOrNull() ?: "you" }
                                scope.launch {
                                    repository.saveExpense(
                                        groupId = group.id,
                                        title = title,
                                        amount = value,
                                        currency = group.currency,
                                        date = date,
                                        mode = SplitMode.EQUAL,
                                        includedMemberKeys = memberIds.ifEmpty { listOf(payer) },
                                        payers = listOf(PayerContribution(payer, value)),
                                    ).fold(
                                        onSuccess = {
                                            saving = false
                                            onSaved(group.id)
                                        },
                                        onFailure = { e ->
                                            saving = false
                                            error = e.message ?: "Could not save this expense"
                                        },
                                    )
                                }
                            }
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

package com.ezfinance.app.ui.feature.groups

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.SplitMode
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.feature.shared.CheckboxSquare
import com.ezfinance.app.ui.feature.shared.SharedAvatarCircle
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.feature.shared.sharedMoney
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule
import java.util.Locale
import kotlin.math.abs

internal data class ExpenseMemberOption(
    val key: String,
    val displayName: String,
    val isMe: Boolean,
) {
    val labelWithYou: String get() = if (isMe) "$displayName (you)" else displayName
    val shortName: String get() = if (isMe) "You" else displayName
}

internal val EXPENSE_CATEGORIES: List<ExpenseCategoryMeta> = listOf(
    ExpenseCategoryMeta("general", "General", "🧾"),
    ExpenseCategoryMeta("food", "Food", "🍕"),
    ExpenseCategoryMeta("groceries", "Groceries", "🛒"),
    ExpenseCategoryMeta("transport", "Transport", "🚕"),
    ExpenseCategoryMeta("bills", "Bills", "⚡"),
    ExpenseCategoryMeta("fun", "Fun", "🎉"),
)

internal data class QuickMerchantChip(val label: String, val emoji: String, val categoryKey: String)

internal val QUICK_EXPENSE_CHIPS: List<QuickMerchantChip> = listOf(
    QuickMerchantChip("Swiggy", "🍔", "food"),
    QuickMerchantChip("Zomato", "🍕", "food"),
    QuickMerchantChip("Uber", "🚕", "transport"),
    QuickMerchantChip("Blinkit", "🛒", "groceries"),
    QuickMerchantChip("Groceries", "🥬", "groceries"),
    QuickMerchantChip("Dinner", "🍽️", "food"),
    QuickMerchantChip("Rent", "🏠", "bills"),
    QuickMerchantChip("Auto", "🛺", "transport"),
)

/**
 * **"Who paid?"** bottom sheet matching screenshots `014154` & `020243`:
 * - Top segmented toggle: **`One`** | **`Multiple`**
 * - `One` mode: tap any member row to select them as 100% payer.
 * - `Multiple` mode: member rows with `₹` amount input box, live validation strip
 *   (`✓ ₹X of ₹Y` or amber `₹Z still unpaid` / `₹Z too much` + `N payers`), emerald `Done`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhoPaidSheet(
    members: List<ExpenseMemberOption>,
    totalAmount: Double,
    currency: String,
    currencySymbol: String,
    initialMulti: Boolean,
    initialSinglePayerKey: String,
    initialMultiAmounts: Map<String, Double>,
    onConfirmOne: (payerKey: String) -> Unit,
    onConfirmMultiple: (amounts: Map<String, Double>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var isMulti by remember { mutableStateOf(initialMulti) }
    val amountInputs = remember {
        mutableStateMapOf<String, String>().apply {
            members.forEach { m ->
                val v = initialMultiAmounts[m.key] ?: 0.0
                put(m.key, if (v > 0.0) stripTrailingZeros(v) else "")
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header + One | Multiple segmented switch
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "Who paid?",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Row(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.surfaceVariant.copy(alpha = 0.65f))
                        .padding(3.dp),
                ) {
                    listOf(false to "One", true to "Multiple").forEach { (multiOpt, label) ->
                        val active = isMulti == multiOpt
                        Box(
                            Modifier
                                .applePressClickable(pressedScale = 0.95f) { isMulti = multiOpt }
                                .testTag("who_paid_mode_${label.lowercase()}")
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) scheme.surface else Color.Transparent)
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) scheme.onSurface else scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (!isMulti) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    members.forEachIndexed { idx, m ->
                        val selected = m.key == initialSinglePayerKey
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onConfirmOne(m.key) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SharedAvatarCircle(name = m.displayName, sizeDp = 42)
                            Text(
                                m.labelWithYou,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Box(
                                    Modifier
                                        .size(24.dp)
                                        .clip(Capsule())
                                        .background(colors.success),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(SharedIcons.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                        if (idx < members.lastIndex) AppleHairlineDivider(startInset = 54.dp)
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    members.forEach { m ->
                        val text = amountInputs[m.key].orEmpty()
                        val hasVal = (text.toDoubleOrNull() ?: 0.0) > 0.0
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SharedAvatarCircle(name = m.displayName, sizeDp = 42)
                            Text(
                                m.labelWithYou,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            CompactNumberBox(
                                value = text,
                                prefix = currencySymbol,
                                highlighted = hasVal,
                                onValueChange = { raw ->
                                    val cleaned = cleanDecimalInput(raw)
                                    amountInputs[m.key] = cleaned
                                },
                                modifier = Modifier.width(124.dp).testTag("payer_input_${m.key}"),
                            )
                        }
                    }
                }

                val parsedMap = members.associate { m -> m.key to (amountInputs[m.key]?.toDoubleOrNull() ?: 0.0) }
                val totalMinor = CurrencySpec.toMinorUnits(totalAmount, currency)
                val enteredMinor = parsedMap.values.sumOf { CurrencySpec.toMinorUnits(it, currency) }
                val diffMinor = totalMinor - enteredMinor
                val enteredSum = CurrencySpec.fromMinorUnitsDouble(enteredMinor, currency)
                val diff = CurrencySpec.fromMinorUnitsDouble(diffMinor, currency)
                val payersCount = parsedMap.values.count { CurrencySpec.toMinorUnits(it, currency) > 0L }
                val isBalanced = diffMinor == 0L

                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        when {
                            isBalanced -> "✓ ${sharedMoney(currency, enteredSum)} of ${sharedMoney(currency, totalAmount)}"
                            diffMinor > 0L -> "${sharedMoney(currency, diff)} still unpaid"
                            else -> "${sharedMoney(currency, abs(diff))} too much"
                        },
                        style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = if (isBalanced) colors.success else colors.warning,
                    )
                    Text(
                        "$payersCount ${if (payersCount == 1) "payer" else "payers"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .applePressClickable(pressedScale = 0.97f) {
                            onConfirmMultiple(parsedMap.filterValues { it > 0.0 })
                        }
                        .testTag("who_paid_done_button")
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.success),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Done", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

/**
 * **"Split with"** bottom sheet: checklist of group members with `Select all` / `Clear`,
 * live equal preview, and emerald `Done`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SplitWithSheet(
    members: List<ExpenseMemberOption>,
    totalAmount: Double,
    currency: String,
    initialSelectedKeys: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var selected by remember { mutableStateOf(initialSelectedKeys) }
    val allKeys = remember(members) { members.map { it.key }.toSet() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Split with", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                TextButton(
                    onClick = {
                        selected = if (selected.size == allKeys.size) {
                            setOf(members.firstOrNull { it.isMe }?.key ?: members.first().key)
                        } else allKeys
                    },
                ) {
                    Text(
                        if (selected.size == allKeys.size) "Only me" else "Select all",
                        color = colors.success,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                members.forEachIndexed { idx, m ->
                    val checked = m.key in selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                selected = if (checked) selected - m.key else selected + m.key
                            }
                            .padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SharedAvatarCircle(name = m.displayName, sizeDp = 40)
                        Text(
                            m.labelWithYou,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        CheckboxSquare(checked = checked)
                    }
                    if (idx < members.lastIndex) AppleHairlineDivider(startInset = 52.dp)
                }
            }

            val perPerson = if (selected.isNotEmpty() && totalAmount > 0.0) totalAmount / selected.size else 0.0
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "${selected.size} of ${members.size} selected",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                )
                if (perPerson > 0.0) {
                    Text(
                        "${sharedMoney(currency, perPerson)} each (equal)",
                        style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.success,
                    )
                }
            }

            val canDone = selected.isNotEmpty()
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .applePressClickable(enabled = canDone, pressedScale = 0.97f) { onConfirm(selected) }
                    .testTag("split_with_done_button")
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (canDone) colors.success else colors.success.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("Done", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

/**
 * **"How to split?"** bottom sheet: clean 4-way selector (`Equally` | `Exact` | `Percent` | `Shares`)
 * with per-member live preview / inputs, validation footer, and emerald `Done`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SplitMethodSheet(
    includedMembers: List<ExpenseMemberOption>,
    totalAmount: Double,
    currency: String,
    currencySymbol: String,
    initialMode: SplitMode,
    initialExact: Map<String, Double>,
    initialPercent: Map<String, Double>,
    initialShares: Map<String, Double>,
    onConfirm: (
        mode: SplitMode,
        exact: Map<String, Double>,
        percent: Map<String, Double>,
        shares: Map<String, Double>,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var mode by remember { mutableStateOf(initialMode) }

    val exactInputs = remember(includedMembers) {
        mutableStateMapOf<String, String>().apply {
            val equalEach = if (includedMembers.isNotEmpty()) totalAmount / includedMembers.size else 0.0
            includedMembers.forEach { m ->
                val v = initialExact[m.key] ?: if (initialMode == SplitMode.EXACT) 0.0 else equalEach
                put(m.key, if (v > 0.0) stripTrailingZeros(v) else "")
            }
        }
    }
    val pctInputs = remember(includedMembers) {
        mutableStateMapOf<String, String>().apply {
            val equalPct = if (includedMembers.isNotEmpty()) 100.0 / includedMembers.size else 0.0
            includedMembers.forEach { m ->
                val v = initialPercent[m.key] ?: if (initialMode == SplitMode.PERCENT) 0.0 else equalPct
                put(m.key, if (v > 0.0) stripTrailingZeros(v) else "")
            }
        }
    }
    val shareInputs = remember(includedMembers) {
        mutableStateMapOf<String, String>().apply {
            includedMembers.forEach { m ->
                val v = initialShares[m.key] ?: 1.0
                put(m.key, stripTrailingZeros(v))
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("How to split?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = scheme.onSurface)

            // 4-way segmented selector
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.surfaceVariant.copy(alpha = 0.65f))
                    .padding(3.dp),
            ) {
                listOf(
                    SplitMode.EQUAL to "Equally",
                    SplitMode.EXACT to "Exact",
                    SplitMode.PERCENT to "Percent",
                    SplitMode.SHARES to "Shares",
                ).forEach { (opt, label) ->
                    val active = opt == mode
                    Box(
                        Modifier
                            .weight(1f)
                            .applePressClickable(pressedScale = 0.95f) { mode = opt }
                            .testTag("split_mode_${opt.name.lowercase()}")
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (active) scheme.surface else Color.Transparent)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) scheme.onSurface else scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val shareSum = includedMembers.sumOf { shareInputs[it.key]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0 }
                includedMembers.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SharedAvatarCircle(name = m.displayName, sizeDp = 40)
                        Column(Modifier.weight(1f)) {
                            Text(
                                m.labelWithYou,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (mode == SplitMode.PERCENT) {
                                val pct = pctInputs[m.key]?.toDoubleOrNull() ?: 0.0
                                Text(
                                    sharedMoney(currency, totalAmount * (pct / 100.0)),
                                    style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                    color = scheme.onSurfaceVariant,
                                )
                            } else if (mode == SplitMode.SHARES) {
                                val wt = shareInputs[m.key]?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                val est = if (shareSum > 0.0) totalAmount * (wt / shareSum) else 0.0
                                Text(
                                    sharedMoney(currency, est),
                                    style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                        when (mode) {
                            SplitMode.EQUAL -> {
                                val each = if (includedMembers.isNotEmpty()) totalAmount / includedMembers.size else 0.0
                                Text(
                                    sharedMoney(currency, each),
                                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.success,
                                )
                            }
                            SplitMode.EXACT -> CompactNumberBox(
                                value = exactInputs[m.key].orEmpty(),
                                prefix = currencySymbol,
                                highlighted = (exactInputs[m.key]?.toDoubleOrNull() ?: 0.0) > 0.0,
                                onValueChange = { exactInputs[m.key] = cleanDecimalInput(it) },
                                modifier = Modifier.width(116.dp),
                            )
                            SplitMode.PERCENT -> CompactNumberBox(
                                value = pctInputs[m.key].orEmpty(),
                                suffix = "%",
                                highlighted = (pctInputs[m.key]?.toDoubleOrNull() ?: 0.0) > 0.0,
                                onValueChange = { pctInputs[m.key] = cleanDecimalInput(it) },
                                modifier = Modifier.width(104.dp),
                            )
                            SplitMode.SHARES -> CompactNumberBox(
                                value = shareInputs[m.key].orEmpty(),
                                suffix = "x",
                                highlighted = (shareInputs[m.key]?.toDoubleOrNull() ?: 0.0) > 0.0,
                                onValueChange = { shareInputs[m.key] = cleanDecimalInput(it) },
                                modifier = Modifier.width(96.dp),
                            )
                        }
                    }
                }
            }

            // Live validation footer
            val exactMap = includedMembers.associate { it.key to (exactInputs[it.key]?.toDoubleOrNull() ?: 0.0) }
            val pctMap = includedMembers.associate { it.key to (pctInputs[it.key]?.toDoubleOrNull() ?: 0.0) }
            val sharesMap = includedMembers.associate { it.key to (shareInputs[it.key]?.toDoubleOrNull() ?: 0.0) }

            val (statusText, isOk) = when (mode) {
                SplitMode.EQUAL -> "✓ Split equally across ${includedMembers.size} people" to true
                SplitMode.EXACT -> {
                    val totalMinor = CurrencySpec.toMinorUnits(totalAmount, currency)
                    val sumMinor = exactMap.values.sumOf { CurrencySpec.toMinorUnits(it, currency) }
                    val diffMinor = totalMinor - sumMinor
                    val sum = CurrencySpec.fromMinorUnitsDouble(sumMinor, currency)
                    val diff = CurrencySpec.fromMinorUnitsDouble(diffMinor, currency)
                    when {
                        diffMinor == 0L -> "✓ ${sharedMoney(currency, sum)} of ${sharedMoney(currency, totalAmount)}" to true
                        diffMinor > 0L -> "${sharedMoney(currency, diff)} left to assign" to false
                        else -> "${sharedMoney(currency, abs(diff))} over total" to false
                    }
                }
                SplitMode.PERCENT -> {
                    val sum = pctMap.values.sum()
                    val diff = 100.0 - sum
                    when {
                        abs(diff) <= 0.01 -> "✓ 100% assigned" to true
                        diff > 0 -> "${stripTrailingZeros(diff)}% left" to false
                        else -> "${stripTrailingZeros(abs(diff))}% over 100%" to false
                    }
                }
                SplitMode.SHARES -> {
                    val sum = sharesMap.values.sum()
                    if (sum > 0.0) "✓ ${stripTrailingZeros(sum)} total shares" to true
                    else "Assign at least 1 share" to false
                }
            }

            Text(
                statusText,
                style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                fontWeight = FontWeight.SemiBold,
                color = if (isOk) colors.success else colors.warning,
            )

            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .applePressClickable(pressedScale = 0.97f) {
                        onConfirm(mode, exactMap, pctMap, sharesMap)
                    }
                    .testTag("split_method_done_button")
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.success),
                contentAlignment = Alignment.Center,
            ) {
                Text("Done", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

/**
 * Clean category picker sheet for Add/Edit Expense.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpenseCategoryPickerSheet(
    selectedKey: String?,
    onSelect: (ExpenseCategoryMeta?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Category", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(null) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("✨", fontSize = 20.sp)
                Text("Auto-detect from title", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (selectedKey == null) Icon(SharedIcons.Check, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
            }
            AppleHairlineDivider(startInset = 36.dp)
            EXPENSE_CATEGORIES.forEachIndexed { idx, cat ->
                val active = cat.key == selectedKey
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(cat) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(cat.emoji, fontSize = 20.sp)
                    Text(
                        cat.label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (active) Icon(SharedIcons.Check, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
                }
                if (idx < EXPENSE_CATEGORIES.lastIndex) AppleHairlineDivider(startInset = 36.dp)
            }
        }
    }
}

@Composable
private fun CompactNumberBox(
    value: String,
    prefix: String? = null,
    suffix: String? = null,
    highlighted: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) colors.success.copy(alpha = 0.08f) else scheme.surfaceVariant.copy(alpha = 0.45f))
            .border(
                1.2.dp,
                if (highlighted) colors.success else scheme.outlineVariant.copy(alpha = 0.65f),
                RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!prefix.isNullOrBlank()) {
            Text(prefix, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.width(4.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle).copy(
                color = scheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(colors.success),
            modifier = Modifier.weight(1f),
        )
        if (!suffix.isNullOrBlank()) {
            Spacer(Modifier.width(4.dp))
            Text(suffix, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
    }
}

internal fun cleanDecimalInput(raw: String): String {
    val filtered = raw.filter { it.isDigit() || it == '.' }
    val firstDot = filtered.indexOf('.')
    return if (firstDot >= 0) {
        filtered.substring(0, firstDot + 1) + filtered.substring(firstDot + 1).replace(".", "").take(2)
    } else filtered
}

internal fun stripTrailingZeros(value: Double): String {
    val s = String.format(Locale.US, "%.2f", value)
    return s.trimEnd('0').trimEnd('.').ifBlank { "0" }
}

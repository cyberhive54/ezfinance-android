package com.ezfinance.app.ui.feature.subscriptions

import com.ezfinance.app.ui.common.ezSheetContainerColor

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.repository.EnrichedSubscription
import com.ezfinance.app.data.repository.SUBSCRIPTION_CYCLES
import com.ezfinance.app.data.repository.advanceRenewalDate
import com.ezfinance.app.data.repository.renewalCountdownLabel
import com.ezfinance.app.data.repository.subscriptionCycleLabel
import com.ezfinance.app.data.repository.subscriptionStatusLabel
import androidx.compose.foundation.border
import com.ezfinance.app.ui.common.AppleDatePickerDialog
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ColorSwatchPickerRow
import com.ezfinance.app.ui.common.CurrencySearchBottomSheet
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.PlanningDropdownField
import com.ezfinance.app.ui.common.PlanningIconPickerGrid
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.RepeatIcon
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.planningCurrencyLabel
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.ui.feature.pro.CapReadOnlyNotice
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubscriptionFormSheet(
    state: SubscriptionFormState,
    defaultCurrency: String,
    wallets: List<AccountRow>,
    categories: List<CategoryRow>,
    isBusy: Boolean,
    onChange: ((SubscriptionFormState) -> SubscriptionFormState) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    var showCurrencyPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showWalletPicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    val selectedWallet = wallets.firstOrNull { it.id == state.walletId }
    val selectedCategory = categories.firstOrNull { it.id == state.categoryId }
    val tint = resolvePlanningColor(state.color, colors.accent)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ezSheetContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = if (state.isEdit) "Edit subscription" else "New subscription",
                subtitle = "Track recurring billing & renewals",
                onClose = onDismiss,
            )

            EZField(
                label = "Service name",
                value = state.name,
                onValueChange = { next -> onChange { it.copy(name = next) } },
                placeholder = "e.g. Spotify, iCloud+, Gym",
                modifier = Modifier.testTag("sub_form_name"),
            )

            EZField(
                label = "Price",
                value = state.amount,
                onValueChange = { next -> onChange { it.copy(amount = next) } },
                placeholder = "0.00",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.testTag("sub_form_amount"),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Billing cycle",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SUBSCRIPTION_CYCLES.forEach { cycle ->
                        SubscriptionChoicePill(
                            text = subscriptionCycleLabel(cycle),
                            selected = state.billingCycle == cycle,
                            onClick = { onChange { it.copy(billingCycle = cycle) } },
                        )
                    }
                }
            }

            PlanningDropdownField(
                label = "Currency",
                valueText = planningCurrencyLabel(state.currency, prefs.numberLocale),
                onClick = { showCurrencyPicker = true },
                modifier = Modifier.testTag("sub_form_currency"),
            )

            PlanningDropdownField(
                label = "Next renewal date",
                valueText = state.nextRenewalDate,
                placeholder = "Choose date",
                trailingIcon = Icons.Filled.DateRange,
                onClick = { showDatePicker = true },
                modifier = Modifier.testTag("sub_form_date"),
            )

            PlanningDropdownField(
                label = "Linked wallet (optional)",
                valueText = selectedWallet?.let { "${it.name} (${it.currency})" }.orEmpty(),
                placeholder = "No wallet linked",
                onClick = { showWalletPicker = true },
                modifier = Modifier.testTag("sub_form_wallet"),
            )

            PlanningDropdownField(
                label = "Category (optional)",
                valueText = selectedCategory?.name.orEmpty(),
                placeholder = "Uncategorized",
                onClick = { showCategoryPicker = true },
                modifier = Modifier.testTag("sub_form_category"),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Remind before renewal",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0 to "None", 1 to "1 day", 3 to "3 days", 7 to "7 days").forEach { (days, label) ->
                        SubscriptionChoicePill(
                            text = label,
                            selected = state.reminderDaysBefore == days,
                            onClick = { onChange { it.copy(reminderDaysBefore = days) } },
                        )
                    }
                }
            }

            ColorSwatchPickerRow(
                selectedHex = state.color,
                onSelect = { hex -> onChange { it.copy(color = hex) } },
            )

            PlanningIconPickerGrid(
                selectedKey = state.icon,
                accentColor = tint,
                onSelect = { key -> onChange { it.copy(icon = key) } },
            )

            EZField(
                label = "Notes (optional)",
                value = state.notes,
                onValueChange = { next -> onChange { it.copy(notes = next) } },
                placeholder = "Plan tier, cancellation notes, login hint…",
                singleLine = false,
            )

            if (!state.error.isNullOrBlank()) {
                Text(
                    text = state.error,
                    color = colors.destructive,
                    style = MaterialTheme.typography.labelMedium,
                )
            }

            EZButton(
                text = if (isBusy) "Saving…" else if (state.isEdit) "Save changes" else "Add subscription",
                enabled = !isBusy,
                onClick = onSubmit,
                modifier = Modifier.testTag("sub_form_submit"),
            )
            Spacer(Modifier.height(10.dp))
        }
    }

    if (showCurrencyPicker) {
        CurrencySearchBottomSheet(
            selected = state.currency,
            defaultCurrency = defaultCurrency,
            onDismiss = { showCurrencyPicker = false },
            onSelect = { code ->
                onChange { it.copy(currency = code) }
                showCurrencyPicker = false
            },
        )
    }

    if (showDatePicker) {
        AppleDatePickerDialog(
            initialDateIso = state.nextRenewalDate,
            onDismiss = { showDatePicker = false },
            onConfirm = { iso ->
                onChange { it.copy(nextRenewalDate = iso) }
                showDatePicker = false
            },
        )
    }

    if (showWalletPicker) {
        SubscriptionWalletPickerSheet(
            wallets = wallets,
            selectedId = state.walletId,
            onDismiss = { showWalletPicker = false },
            onSelect = { wallet ->
                onChange {
                    it.copy(
                        walletId = wallet?.id,
                        currency = wallet?.currency ?: it.currency,
                    )
                }
                showWalletPicker = false
            },
        )
    }

    if (showCategoryPicker) {
        SubscriptionCategoryPickerSheet(
            categories = categories,
            selectedId = state.categoryId,
            onDismiss = { showCategoryPicker = false },
            onSelect = { category ->
                onChange { it.copy(categoryId = category?.id) }
                showCategoryPicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionDetailSheet(
    item: EnrichedSubscription,
    isBusy: Boolean,
    isReadOnly: Boolean = false,
    onDismiss: () -> Unit,
    onLogPay: () -> Unit,
    onTogglePause: () -> Unit,
    onToggleCancel: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val row = item.row
    val accent = resolvePlanningColor(row.color, colors.accent)
    val icon = planningIconForKey(row.icon, RepeatIcon)
    val countdown = renewalCountdownLabel(item.daysUntilRenewal, row.status)
    val statusColor = when {
        row.status == "cancelled" -> MaterialTheme.colorScheme.onSurfaceVariant
        row.status == "paused" -> colors.warning
        item.isOverdue -> colors.destructive
        item.isDueSoon -> colors.warning
        else -> colors.success
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ezSheetContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = row.name,
                subtitle = "${subscriptionCycleLabel(row.billingCycle)} · ${subscriptionStatusLabel(row.status)}",
                onClose = onDismiss,
            )

            if (isReadOnly) {
                CapReadOnlyNotice(modifier = Modifier.testTag("subscription_read_only_notice"))
            }

            AppleHeroCard {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AppleIconBadge(
                        icon = icon,
                        tint = accent,
                        containerColor = accent.copy(alpha = 0.14f),
                        size = 46.dp,
                        iconSize = 24.dp,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = money(row.currency, row.amount, prefs),
                            style = MaterialTheme.typography.headlineSmall.merge(AppleTnumStyle),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "≈ ${money(row.currency, item.monthlyEquivalent, prefs)}/mo · ${money(row.currency, item.yearlyEquivalent, prefs)}/yr",
                            style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(statusColor.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = countdown,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                        )
                    }
                }
            }

            AppleGroupedList {
                SubscriptionDetailRow(label = "Next renewal", value = row.nextRenewalDate)
                AppleHairlineDivider(startInset = 16.dp)
                SubscriptionDetailRow(label = "Last paid", value = row.lastPaidDate ?: "Not logged yet")
                AppleHairlineDivider(startInset = 16.dp)
                SubscriptionDetailRow(label = "Wallet", value = item.walletName ?: "Not linked")
                AppleHairlineDivider(startInset = 16.dp)
                SubscriptionDetailRow(label = "Category", value = item.categoryName ?: "Uncategorized")
                AppleHairlineDivider(startInset = 16.dp)
                SubscriptionDetailRow(
                    label = "Reminder",
                    value = if (row.reminderDaysBefore <= 0) "Off" else "${row.reminderDaysBefore} days before",
                )
                if (!row.notes.isNullOrBlank()) {
                    AppleHairlineDivider(startInset = 16.dp)
                    AppleListRow(
                        title = "Notes",
                        subtitle = row.notes,
                    )
                }
            }

            if (row.status != "cancelled" && !isReadOnly) {
                EZButton(
                    text = "Log pay & advance renewal",
                    enabled = !isBusy,
                    onClick = onLogPay,
                    modifier = Modifier.testTag("sub_detail_log_pay"),
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!isReadOnly) {
                    AppleSecondaryButton(
                        text = "Edit",
                        enabled = !isBusy,
                        onClick = onEdit,
                        modifier = Modifier.weight(1f).testTag("sub_detail_edit"),
                    )
                }
                if (row.status != "cancelled") {
                    AppleSecondaryButton(
                        text = if (row.status == "paused") "Resume" else "Pause",
                        enabled = !isBusy,
                        onClick = onTogglePause,
                        modifier = Modifier.weight(1f).testTag("sub_detail_pause"),
                    )
                } else {
                    AppleSecondaryButton(
                        text = "Reactivate",
                        enabled = !isBusy,
                        onClick = onToggleCancel,
                        modifier = Modifier.weight(1f).testTag("sub_detail_reactivate"),
                    )
                }
            }

            if (row.status != "cancelled") {
                AppleSecondaryButton(
                    text = "Mark as cancelled",
                    enabled = !isBusy,
                    onClick = onToggleCancel,
                    modifier = Modifier.testTag("sub_detail_cancel"),
                )
            }

            AppleDestructiveButton(
                text = "Delete subscription",
                enabled = !isBusy,
                onClick = onDelete,
                outlined = true,
                modifier = Modifier.testTag("sub_detail_delete"),
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogSubscriptionPaymentSheet(
    state: LogPayModalState,
    wallets: List<AccountRow>,
    isBusy: Boolean,
    onChange: ((LogPayModalState) -> LogPayModalState) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    var showWalletPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    val selectedWallet = wallets.firstOrNull { it.id == state.walletId }
    val sub = state.subscription.row
    val nextRenewal = remember(sub.nextRenewalDate, sub.billingCycle) {
        advanceRenewalDate(sub.nextRenewalDate, sub.billingCycle)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ezSheetContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = "Log payment · ${sub.name}",
                subtitle = "Logs a wallet expense and moves renewal to $nextRenewal",
                onClose = onDismiss,
            )

            PlanningDropdownField(
                label = "Pay from wallet",
                valueText = selectedWallet?.let { "${it.name} (${it.currency})" }.orEmpty(),
                placeholder = if (wallets.isEmpty()) "Create a wallet first" else "Select wallet…",
                enabled = wallets.isNotEmpty(),
                onClick = { showWalletPicker = true },
            )

            EZField(
                label = "Amount",
                value = state.amount,
                onValueChange = { next -> onChange { it.copy(amount = next) } },
                placeholder = "0.00",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )

            PlanningDropdownField(
                label = "Payment date",
                valueText = state.paidDateIso,
                trailingIcon = Icons.Filled.DateRange,
                onClick = { showDatePicker = true },
            )

            if (!state.error.isNullOrBlank()) {
                Text(
                    text = state.error,
                    color = colors.destructive,
                    style = MaterialTheme.typography.labelMedium,
                )
            }

            EZButton(
                text = if (isBusy) "Logging…" else "Log payment",
                enabled = !isBusy && wallets.isNotEmpty(),
                onClick = onConfirm,
                modifier = Modifier.testTag("sub_log_pay_confirm"),
            )
            AppleSecondaryButton(
                text = "Cancel",
                onClick = onDismiss,
            )
            Spacer(Modifier.height(10.dp))
        }
    }

    if (showWalletPicker) {
        SubscriptionWalletPickerSheet(
            wallets = wallets,
            selectedId = state.walletId,
            onDismiss = { showWalletPicker = false },
            onSelect = { wallet ->
                if (wallet != null) onChange { it.copy(walletId = wallet.id) }
                showWalletPicker = false
            },
            allowClear = false,
        )
    }

    if (showDatePicker) {
        AppleDatePickerDialog(
            initialDateIso = state.paidDateIso,
            onDismiss = { showDatePicker = false },
            onConfirm = { iso ->
                onChange { it.copy(paidDateIso = iso) }
                showDatePicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubscriptionWalletPickerSheet(
    wallets: List<AccountRow>,
    selectedId: String?,
    onDismiss: () -> Unit,
    onSelect: (AccountRow?) -> Unit,
    allowClear: Boolean = true,
) {
    val colors = LocalAppColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(wallets, query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) wallets
        else wallets.filter { it.name.lowercase().contains(needle) || it.currency.lowercase().contains(needle) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ezSheetContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(title = "Choose wallet", onClose = onDismiss)
            EZField(
                label = "Search",
                value = query,
                onValueChange = { query = it },
                placeholder = "Filter wallets…",
            )
            AppleGroupedList {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    if (allowClear) {
                        item(key = "none") {
                            AppleListRow(
                                title = "No wallet linked",
                                trailing = if (selectedId.isNullOrBlank()) {
                                    { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp)) }
                                } else null,
                                onClick = { onSelect(null) },
                            )
                            if (filtered.isNotEmpty()) AppleHairlineDivider(startInset = 16.dp)
                        }
                    }
                    items(filtered, key = { it.id }) { wallet ->
                        AppleListRow(
                            title = wallet.name,
                            subtitle = "${com.ezfinance.app.ui.feature.accounts.walletTypeLabel(wallet.type)} · ${wallet.currency}",
                            trailing = if (wallet.id == selectedId) {
                                { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = { onSelect(wallet) },
                        )
                        if (wallet != filtered.lastOrNull()) AppleHairlineDivider(startInset = 16.dp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubscriptionCategoryPickerSheet(
    categories: List<CategoryRow>,
    selectedId: String?,
    onDismiss: () -> Unit,
    onSelect: (CategoryRow?) -> Unit,
) {
    val colors = LocalAppColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(categories, query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) categories else categories.filter { it.name.lowercase().contains(needle) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ezSheetContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(title = "Choose category", onClose = onDismiss)
            EZField(
                label = "Search",
                value = query,
                onValueChange = { query = it },
                placeholder = "Filter expense categories…",
            )
            AppleGroupedList {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    item(key = "none") {
                        AppleListRow(
                            title = "Uncategorized",
                            trailing = if (selectedId.isNullOrBlank()) {
                                { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = { onSelect(null) },
                        )
                        if (filtered.isNotEmpty()) AppleHairlineDivider(startInset = 16.dp)
                    }
                    items(filtered, key = { it.id }) { category ->
                        AppleListRow(
                            title = category.name,
                            trailing = if (category.id == selectedId) {
                                { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = { onSelect(category) },
                        )
                        if (category != filtered.lastOrNull()) AppleHairlineDivider(startInset = 16.dp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SubscriptionDetailRow(label: String, value: String) {
    AppleListRow(
        title = label,
        trailing = {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}

@Composable
private fun SubscriptionChoicePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Pressable(onClick = onClick, modifier = modifier) {
        Box(
            Modifier
                .heightIn(min = 38.dp)
                .clip(Capsule())
                .background(if (selected) colors.accent else scheme.surfaceVariant.copy(alpha = 0.65f))
                .border(
                    width = 1.dp,
                    color = if (selected) colors.accent else scheme.outlineVariant,
                    shape = Capsule(),
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) scheme.onPrimary else scheme.onSurface,
            )
        }
    }
}

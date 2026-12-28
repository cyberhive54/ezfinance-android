package com.ezfinance.app.ui.feature.goals

import com.ezfinance.app.ui.common.ezSheetContainerColor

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
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.GoalLogRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.DerivedGoalStatus
import com.ezfinance.app.data.repository.GoalItem
import com.ezfinance.app.data.repository.GoalsSnapshot
import com.ezfinance.app.data.repository.isSavingsPot
import com.ezfinance.app.data.repository.stripSavingsPotMarker
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleDatePickerDialog
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleProgressBar
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ArchiveIcon
import com.ezfinance.app.ui.common.ClockIcon
import com.ezfinance.app.ui.common.ColorSwatchPickerRow
import com.ezfinance.app.ui.common.CurrencySearchBottomSheet
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EditIcon
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.PlanningDropdownField
import com.ezfinance.app.ui.common.PlanningIconPickerGrid
import com.ezfinance.app.ui.common.TargetIcon
import com.ezfinance.app.ui.common.TrashIcon
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.planningCurrencyLabel
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.ui.feature.pro.CapReadOnlyNotice
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.readOnlyCapIds
import com.ezfinance.app.ui.theme.LocalAppColors
import java.math.BigDecimal

internal fun goalStatusLabel(status: DerivedGoalStatus): String = when (status) {
    DerivedGoalStatus.UPCOMING -> "Upcoming"
    DerivedGoalStatus.IN_PROGRESS -> "In progress"
    DerivedGoalStatus.DELAYED -> "Delayed"
    DerivedGoalStatus.COMPLETED -> "Completed"
    DerivedGoalStatus.ARCHIVED -> "Archived"
}

private fun goalDrawerTargetId(drawer: GoalDrawer): String? = when (drawer) {
    is GoalDrawer.Edit -> drawer.id
    is GoalDrawer.Detail -> drawer.id
    is GoalDrawer.Contribute -> drawer.id
    is GoalDrawer.Action -> drawer.id
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalDrawerSheet(
    state: GoalsUiState,
    snapshot: GoalsSnapshot,
    viewModel: GoalsViewModel,
) {
    if (state.drawer is GoalDrawer.Action) {
        GoalActionModal(state, viewModel)
        return
    }
    ModalBottomSheet(
        onDismissRequest = viewModel::closeDrawer,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ezSheetContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        val access = LocalEffectiveAccess.current
        val readOnlyIds = remember(snapshot.goals, access) {
            readOnlyCapIds(
                access,
                CapKind.GOALS,
                snapshot.goals.map { it.goal }
                    .filter { it.deletedAt == null && it.status != "archived" }
                    .sortedBy { it.createdAt }
                    .map { it.id },
            )
        }
        val selected = goalDrawerTargetId(state.drawer)?.let { id ->
            snapshot.goals.firstOrNull { it.goal.id == id }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
            when {
                state.drawer is GoalDrawer.Create -> GoalFormDrawer(state, snapshot, viewModel)
                state.drawer is GoalDrawer.Edit && selected != null -> GoalFormDrawer(state, snapshot, viewModel)
                state.drawer is GoalDrawer.Detail && selected != null -> GoalDetailDrawer(
                    item = selected,
                    logs = snapshot.logs.filter { it.goalId == selected.goal.id },
                    isReadOnly = selected.goal.id in readOnlyIds,
                    state = state,
                    viewModel = viewModel,
                )
                state.drawer is GoalDrawer.Contribute && selected != null -> GoalContributionDrawer(
                    item = selected,
                    state = state,
                    viewModel = viewModel,
                )
                else -> Unit
            }
        }
    }
}

@Composable
private fun GoalFormDrawer(
    state: GoalsUiState,
    snapshot: GoalsSnapshot,
    viewModel: GoalsViewModel,
) {
    val prefs = LocalFormatPreferences.current
    val colors = LocalAppColors.current
    val isEdit = state.drawer is GoalDrawer.Edit
    var showCurrencyPicker by remember { mutableStateOf(false) }
    var pickingDateFor by remember { mutableStateOf<String?>(null) }

    val pickedAccent = resolvePlanningColor(state.color, colors.accentStrong)

    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleSheetHeader(
            title = when {
                isEdit && state.isSavingsPot -> "Edit savings"
                isEdit -> "Edit goal"
                state.isSavingsPot -> "New savings"
                else -> "New goal"
            },
            subtitle = if (state.isSavingsPot) {
                "Open-ended savings with optional target and deadline."
            } else {
                "Set a target amount and deadline to track progress."
            },
            onClose = viewModel::closeDrawer,
        )

        AppleSegmentedControl(
            options = listOf(false to "Target Goal", true to "Savings"),
            selected = listOf(false to "Target Goal", true to "Savings").first { it.first == state.isSavingsPot },
            onSelect = { viewModel.onIsSavingsPot(it.first) },
            label = { it.second },
        )

        EZField(
            label = if (state.isSavingsPot) "Savings name" else "Goal name",
            value = state.name,
            onValueChange = viewModel::onName,
            placeholder = if (state.isSavingsPot) "e.g. Emergency Fund" else "e.g. Europe Trip",
            error = state.formError,
            modifier = Modifier.testTag("goal_name_input"),
        )
        EZField(
            label = if (state.isSavingsPot) "Target amount (optional)" else "Target amount",
            value = state.target,
            onValueChange = viewModel::onTarget,
            placeholder = if (state.isSavingsPot) "Leave blank for open-ended" else "0.00",
            error = state.formError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.testTag("goal_target_input"),
        )

        PlanningDropdownField(
            label = "Currency",
            valueText = planningCurrencyLabel(state.currency, prefs.numberLocale),
            onClick = { showCurrencyPicker = true },
            modifier = Modifier.testTag("goal_currency_picker"),
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlanningDropdownField(
                label = "Start date (optional)",
                valueText = state.startDate.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) }.orEmpty(),
                placeholder = "Today",
                trailingIcon = Icons.Filled.DateRange,
                onClick = { pickingDateFor = "start" },
                modifier = Modifier.weight(1f),
            )
            PlanningDropdownField(
                label = if (state.isSavingsPot) "Deadline (optional)" else "Deadline",
                valueText = state.endDate.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) }.orEmpty(),
                placeholder = if (state.isSavingsPot) "No deadline" else "Pick date",
                trailingIcon = Icons.Filled.DateRange,
                onClick = { pickingDateFor = "end" },
                modifier = Modifier.weight(1f),
            )
        }

        if (snapshot.priorities.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Priority",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                EZPillRow(
                    options = listOf("") + snapshot.priorities.map { it.id },
                    selected = state.priorityId,
                    onSelect = viewModel::onPriorityId,
                    label = { id ->
                        if (id.isBlank()) "None"
                        else snapshot.priorities.firstOrNull { it.id == id }?.name ?: "Priority"
                    },
                )
            }
        }

        ColorSwatchPickerRow(
            selectedHex = state.color,
            onSelect = viewModel::onColor,
        )

        PlanningIconPickerGrid(
            selectedKey = state.icon,
            accentColor = pickedAccent,
            onSelect = viewModel::onIcon,
        )

        EZField(
            label = "Notes (optional)",
            value = state.notes,
            onValueChange = viewModel::onNotes,
            placeholder = "Add a note or savings rule.",
        )

        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.destructive)
        }

        EZButton(
            text = when {
                state.isSaving -> "Saving…"
                isEdit -> "Save changes"
                state.isSavingsPot -> "Create savings"
                else -> "Create goal"
            },
            onClick = viewModel::save,
            enabled = !state.isSaving,
            modifier = Modifier.testTag("goal_save_btn"),
        )
        AppleSecondaryButton(text = "Cancel", onClick = viewModel::closeDrawer, enabled = !state.isSaving)
        Spacer(Modifier.height(10.dp))
    }

    if (showCurrencyPicker) {
        CurrencySearchBottomSheet(
            selected = state.currency,
            defaultCurrency = state.defaultCurrency,
            onDismiss = { showCurrencyPicker = false },
            onSelect = {
                viewModel.onCurrency(it)
                showCurrencyPicker = false
            },
        )
    }

    pickingDateFor?.let { target ->
        AppleDatePickerDialog(
            initialDateIso = if (target == "start") state.startDate else state.endDate,
            onDismiss = { pickingDateFor = null },
            onConfirm = { picked ->
                if (target == "start") viewModel.onStartDate(picked) else viewModel.onEndDate(picked)
                pickingDateFor = null
            },
            onClear = {
                if (target == "start") viewModel.onStartDate("") else viewModel.onEndDate("")
            },
        )
    }
}

@Composable
private fun GoalDetailDrawer(
    item: GoalItem,
    logs: List<GoalLogRow>,
    isReadOnly: Boolean = false,
    state: GoalsUiState,
    viewModel: GoalsViewModel,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val accent = resolvePlanningColor(item.appearance.color, colors.accentStrong)
    val isPot = isSavingsPot(item.goal)
    val hasTarget = item.goal.targetAmount > 0.0
    val cleanNotes = stripSavingsPotMarker(item.goal.notes)

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val detailSubtitle = listOfNotNull(
            if (isPot) "Savings" else goalStatusLabel(item.status),
            item.goal.endDate?.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) } ?: "No deadline",
            if (item.paused) "Paused" else null,
        ).joinToString(" · ")
        AppleSheetHeader(
            title = item.goal.name,
            subtitle = detailSubtitle,
            onClose = viewModel::closeDrawer,
        )

        if (isReadOnly) {
            CapReadOnlyNotice(modifier = Modifier.testTag("goal_read_only_notice"))
        }

        AppleHeroCard(accentColor = accent) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleIconBadge(
                    icon = planningIconForKey(item.appearance.icon, if (isPot) WalletIcon else TargetIcon),
                    tint = accent,
                    containerColor = accent.copy(alpha = 0.14f),
                    size = 42.dp,
                    iconSize = 21.dp,
                    cornerRadius = 13.dp,
                )
                Text(
                    if (isPot) "Saved balance" else "Total saved",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                money(item.goal.currency, item.goal.currentAmount, prefs),
                style = MaterialTheme.typography.headlineSmall.merge(AppleTnumStyle),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (hasTarget) {
                Spacer(Modifier.height(10.dp))
                AppleProgressBar(fraction = (item.percent / 100.0).toFloat().coerceIn(0f, 1f), color = accent)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Saved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        money(item.goal.currency, item.goal.currentAmount, prefs),
                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text("Target", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (hasTarget) money(item.goal.currency, item.goal.targetAmount, prefs) else "Open-ended",
                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (hasTarget) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Progress", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${item.percent.toInt()}%",
                            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            if (cleanNotes.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(cleanNotes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (!isReadOnly) {
            EZButton(
                text = if (isPot) "Deposit or withdraw" else "Add or deduct contribution",
                onClick = { viewModel.openContribute(item.goal.id) },
                modifier = Modifier.testTag("goal_contribute_btn"),
            )
        }

        AppleGroupedList {
            if (!isReadOnly) {
                AppleListRow(
                    title = if (isPot) "Edit savings" else "Edit goal",
                    leading = { AppleIconBadge(icon = EditIcon) },
                    showChevron = true,
                    onClick = { viewModel.openEdit(item) },
                )
                AppleHairlineDivider()
                AppleListRow(
                    title = if (item.paused) "Resume" else "Pause",
                    leading = { AppleIconBadge(icon = ClockIcon) },
                    showChevron = true,
                    onClick = { viewModel.setPaused(item.goal.id, !item.paused) },
                )
                AppleHairlineDivider()
            }
            AppleListRow(
                title = if (item.status == DerivedGoalStatus.ARCHIVED) "Restore from archive" else "Archive",
                leading = { AppleIconBadge(icon = ArchiveIcon) },
                showChevron = true,
                onClick = {
                    viewModel.openAction(
                        item.goal.id,
                        if (item.status == DerivedGoalStatus.ARCHIVED) GoalAction.UNARCHIVE else GoalAction.ARCHIVE,
                    )
                },
            )
            AppleHairlineDivider()
            AppleListRow(
                title = "Delete",
                titleColor = colors.destructive,
                leading = {
                    AppleIconBadge(
                        icon = TrashIcon,
                        tint = colors.destructive,
                        containerColor = colors.destructive.copy(alpha = 0.12f),
                    )
                },
                onClick = { viewModel.openAction(item.goal.id, GoalAction.DELETE) },
            )
        }

        AppleSectionHeader(title = "Activity")
        if (logs.isEmpty()) {
            AppleGroupedCard {
                Text("No contribution activity yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            AppleGroupedList {
                logs.forEachIndexed { index, log ->
                    if (index > 0) AppleHairlineDivider(startInset = 16.dp)
                    val isDeduction = log.action == "deduction"
                    AppleListRow(
                        title = log.action.replace('_', ' ').replaceFirstChar { it.uppercase() },
                        subtitle = log.createdAt.take(10).takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) },
                        trailing = log.amount?.let { amt ->
                            {
                                Text(
                                    (if (isDeduction) "-" else "") + money(item.goal.currency, amt, prefs),
                                    style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isDeduction) colors.destructive else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalContributionDrawer(
    item: GoalItem,
    state: GoalsUiState,
    viewModel: GoalsViewModel,
) {
    val prefs = LocalFormatPreferences.current
    val colors = LocalAppColors.current
    var showWalletPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val selectedWallet = state.wallets.firstOrNull { it.id == state.contributionWalletId }
    val remaining = (item.goal.targetAmount - item.goal.currentAmount).coerceAtLeast(0.0)
    val quickAmounts = remember(item.goal.currency, remaining, state.contributionMode) {
        val base = when (item.goal.currency.uppercase()) {
            "INR" -> listOf(500.0, 1000.0, 5000.0)
            "JPY" -> listOf(1000.0, 5000.0, 10000.0)
            else -> listOf(50.0, 100.0, 500.0)
        }
        base
    }

    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleSheetHeader(
            title = if (isSavingsPot(item.goal)) "Deposit or withdraw" else "Update contribution",
            subtitle = "${item.goal.name} · Current ${money(item.goal.currency, item.goal.currentAmount, prefs)}",
            onClose = viewModel::closeDrawer,
        )
        AppleSegmentedControl(
            options = listOf("add" to "Add", "deduct" to "Withdraw"),
            selected = listOf("add" to "Add", "deduct" to "Withdraw").firstOrNull { it.first == state.contributionMode }
                ?: ("add" to "Add"),
            onSelect = { viewModel.onContributionMode(it.first) },
            label = { it.second },
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            quickAmounts.forEach { amt ->
                FilterChip(
                    selected = false,
                    onClick = {
                        val current = state.contributionAmount.toDoubleOrNull() ?: 0.0
                        val next = BigDecimal.valueOf(current + amt).stripTrailingZeros().toPlainString()
                        viewModel.onContributionAmount(next)
                    },
                    label = { Text("+${money(item.goal.currency, amt, prefs)}") },
                )
            }
            if (state.contributionMode == "add" && item.goal.targetAmount > 0.0 && remaining > 0.0) {
                FilterChip(
                    selected = false,
                    onClick = {
                        val next = BigDecimal.valueOf(remaining).stripTrailingZeros().toPlainString()
                        viewModel.onContributionAmount(next)
                    },
                    label = { Text("Complete remaining") },
                )
            }
        }

        EZField(
            label = "Amount (${item.goal.currency})",
            value = state.contributionAmount,
            onValueChange = viewModel::onContributionAmount,
            placeholder = "0.00",
            error = state.formError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.testTag("goal_contribution_amount_input"),
        )

        PlanningDropdownField(
            label = "Link to wallet (optional)",
            valueText = selectedWallet?.let { "${it.name} (${money(it.currency, it.balance, prefs)})" }
                ?: "None — track progress only",
            helperText = if (selectedWallet != null) {
                "Creates a savings transfer on ${selectedWallet.name} (excluded from monthly expenses)."
            } else {
                "Pick a wallet to transfer money automatically."
            },
            onClick = { showWalletPicker = true },
        )

        PlanningDropdownField(
            label = "Date",
            valueText = state.linkedDate.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) }.orEmpty(),
            placeholder = "Today",
            trailingIcon = Icons.Filled.DateRange,
            onClick = { showDatePicker = true },
        )

        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.destructive)
        }
        EZButton(
            text = if (state.isSaving) "Saving…" else "Save",
            onClick = { viewModel.contribute(item.goal.id) },
            enabled = !state.isSaving,
            modifier = Modifier.testTag("goal_contribution_save_btn"),
        )
        AppleSecondaryButton(text = "Cancel", onClick = viewModel::closeDrawer, enabled = !state.isSaving)
        Spacer(Modifier.height(10.dp))
    }

    if (showWalletPicker) {
        GoalWalletPickerSheet(
            wallets = state.wallets.filter { it.isActive },
            selectedId = state.contributionWalletId,
            onDismiss = { showWalletPicker = false },
            onSelect = { id ->
                viewModel.onContributionWalletId(id.orEmpty())
                showWalletPicker = false
            },
        )
    }

    if (showDatePicker) {
        AppleDatePickerDialog(
            initialDateIso = state.linkedDate,
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                viewModel.onLinkedDate(picked)
                showDatePicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoalWalletPickerSheet(
    wallets: List<Account>,
    selectedId: String,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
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
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(title = "Link wallet", onClose = onDismiss)
            AppleGroupedList {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                    item(key = "none") {
                        AppleListRow(
                            title = "None — track progress only",
                            trailing = if (selectedId.isBlank()) {
                                { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = { onSelect(null) },
                        )
                    }
                    items(wallets, key = { it.id }) { wallet ->
                        AppleHairlineDivider(startInset = 64.dp)
                        AppleListRow(
                            title = wallet.name,
                            subtitle = money(wallet.currency, wallet.balance, prefs),
                            leading = {
                                AppleIconBadge(icon = WalletIcon, tint = colors.accentStrong, containerColor = colors.accentSoft)
                            },
                            trailing = if (wallet.id == selectedId) {
                                { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = { onSelect(wallet.id) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun GoalActionModal(state: GoalsUiState, viewModel: GoalsViewModel) {
    val drawer = state.drawer as? GoalDrawer.Action ?: return
    val action = drawer.action
    val title = when (action) {
        GoalAction.ARCHIVE -> "Archive this entry?"
        GoalAction.UNARCHIVE -> "Restore from archive?"
        GoalAction.DELETE -> "Delete this entry?"
    }
    val message = when (action) {
        GoalAction.DELETE -> "It will be removed and log history preserved. Linked wallet transfers remain in your transactions."
        GoalAction.ARCHIVE -> "Archived entries leave the active list while keeping their saved history. You can restore anytime."
        GoalAction.UNARCHIVE -> "The entry returns to your active list with its saved balance unchanged."
    }
    val confirmLabel = when (action) {
        GoalAction.DELETE -> "Delete"
        GoalAction.ARCHIVE -> "Archive"
        GoalAction.UNARCHIVE -> "Restore"
    }

    AppleConfirmModal(
        title = title,
        message = message,
        confirmLabel = confirmLabel,
        destructive = action == GoalAction.DELETE,
        busy = state.isSaving,
        secondaryLabel = if (action == GoalAction.DELETE) "Archive instead" else if (action == GoalAction.ARCHIVE) "Pause instead" else null,
        onSecondary = when (action) {
            GoalAction.DELETE -> { { viewModel.openAction(drawer.id, GoalAction.ARCHIVE) } }
            GoalAction.ARCHIVE -> { { viewModel.setPaused(drawer.id, true); viewModel.closeDrawer() } }
            GoalAction.UNARCHIVE -> null
        },
        onConfirm = viewModel::confirmAction,
        onDismiss = viewModel::closeDrawer,
    )
}

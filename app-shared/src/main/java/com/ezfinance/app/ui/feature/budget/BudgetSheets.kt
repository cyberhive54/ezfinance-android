package com.ezfinance.app.ui.feature.budget

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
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
import com.ezfinance.app.data.model.BudgetLogRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.BudgetSnapshot
import com.ezfinance.app.data.repository.extractBudgetWalletId
import com.ezfinance.app.data.repository.periodRange
import com.ezfinance.app.data.repository.stripBudgetWalletMarker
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
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ArrowOutIcon
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.CurrencySearchBottomSheet
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EditIcon
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.PlanningDropdownField
import com.ezfinance.app.ui.common.RepeatIcon
import com.ezfinance.app.ui.common.TagIcon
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

internal fun budgetPeriodLabel(period: String): String = when (period) {
    "weekly" -> "Weekly"
    "monthly" -> "Monthly"
    "yearly" -> "Yearly"
    else -> "Custom"
}

private fun BudgetDrawer.targetId(): String? = when (this) {
    is BudgetDrawer.Edit -> id
    is BudgetDrawer.View -> id
    is BudgetDrawer.Rollover -> id
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BudgetDrawerSheet(
    state: BudgetUiState,
    snapshot: BudgetSnapshot,
    viewModel: BudgetViewModel,
) {
    ModalBottomSheet(
        onDismissRequest = viewModel::closeDrawer,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        val drawer = state.drawer
        val access = LocalEffectiveAccess.current
        val readOnlyIds = remember(snapshot.active, access) {
            readOnlyCapIds(
                access,
                CapKind.BUDGETS,
                snapshot.active.map { it.budget }.sortedBy { it.createdAt }.map { it.id },
            )
        }
        val selected = drawer.targetId()?.let { id ->
            snapshot.active.firstOrNull { it.budget.id == id }
                ?: snapshot.history.firstOrNull { it.budget.id == id }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
            when (drawer) {
                BudgetDrawer.None -> Unit
                BudgetDrawer.Create -> BudgetFormDrawer(state, snapshot, viewModel)
                is BudgetDrawer.Edit -> if (selected != null) BudgetFormDrawer(state, snapshot, viewModel)
                is BudgetDrawer.View -> if (selected != null) {
                    BudgetDetailDrawer(
                        item = selected,
                        logs = snapshot.logs.filter { it.budgetId == selected.budget.id },
                        recentEntries = state.recentEntriesByBudget[selected.budget.id].orEmpty(),
                        categories = state.categories,
                        wallets = state.wallets,
                        isReadOnly = selected.budget.id in readOnlyIds,
                        state = state,
                        viewModel = viewModel,
                    )
                }
                is BudgetDrawer.Rollover -> if (selected != null) {
                    BudgetRolloverDrawer(selected, state, viewModel)
                }
            }
        }
    }
}

@Composable
private fun BudgetFormDrawer(
    state: BudgetUiState,
    snapshot: BudgetSnapshot,
    viewModel: BudgetViewModel,
) {
    val prefs = LocalFormatPreferences.current
    val colors = LocalAppColors.current
    val editingId = (state.drawer as? BudgetDrawer.Edit)?.id
    val isWalletScope = state.scopeType == BudgetScope.WALLET.key

    var showCurrencyPicker by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showWalletPicker by remember { mutableStateOf(false) }
    var showParentPicker by remember { mutableStateOf(false) }
    var pickingDateFor by remember { mutableStateOf<String?>(null) }

    val selectedCategory = state.categories.firstOrNull { it.id == state.categoryId }
    val selectedWallet = state.wallets.firstOrNull { it.id == state.walletId }
    val availableParents = remember(snapshot.active, editingId) {
        snapshot.active.map { it.budget }.filter { it.id != editingId }
    }
    val selectedParent = availableParents.firstOrNull { it.id == state.parentId }

    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleSheetHeader(
            title = if (editingId != null) "Edit budget" else "New budget",
            subtitle = "Track spending for everything, a category, or a specific wallet.",
            onClose = viewModel::closeDrawer,
        )

        EZField(
            label = "Budget name",
            value = state.name,
            onValueChange = viewModel::onName,
            placeholder = "e.g. Monthly Groceries",
            error = state.formError,
            modifier = Modifier.testTag("budget_name_input"),
        )
        EZField(
            label = "Limit amount",
            value = state.amount,
            onValueChange = viewModel::onAmount,
            placeholder = "0.00",
            error = state.formError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.testTag("budget_amount_input"),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Applies to",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppleSegmentedControl(
                options = BudgetScope.entries,
                selected = BudgetScope.entries.firstOrNull { it.key == state.scopeType } ?: BudgetScope.OVERALL,
                onSelect = { viewModel.onScopeType(it.key) },
                label = { it.label },
            )
        }

        if (state.scopeType == BudgetScope.CATEGORY.key) {
            PlanningDropdownField(
                label = "Category",
                valueText = selectedCategory?.name.orEmpty(),
                placeholder = "Choose a category",
                onClick = { showCategoryPicker = true },
                modifier = Modifier.testTag("budget_category_picker"),
            )
        } else if (isWalletScope) {
            PlanningDropdownField(
                label = "Wallet",
                valueText = selectedWallet?.let { "${it.name} (${it.currency})" }.orEmpty(),
                placeholder = "Choose a wallet",
                onClick = { showWalletPicker = true },
                modifier = Modifier.testTag("budget_wallet_picker"),
            )
        }

        PlanningDropdownField(
            label = "Currency",
            valueText = planningCurrencyLabel(state.currency, prefs.numberLocale),
            enabled = !isWalletScope,
            helperText = if (isWalletScope && selectedWallet != null) {
                "Locked to ${selectedWallet.name}'s ${selectedWallet.currency} currency."
            } else null,
            onClick = { showCurrencyPicker = true },
            modifier = Modifier.testTag("budget_currency_picker"),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Period",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EZPillRow(
                options = listOf("weekly", "monthly", "custom"),
                selected = state.period,
                onSelect = viewModel::onPeriod,
                label = { budgetPeriodLabel(it) },
            )
        }

        if (state.period == "custom") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlanningDropdownField(
                    label = "Start date",
                    valueText = state.startDate.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) }.orEmpty(),
                    placeholder = "Pick date",
                    trailingIcon = Icons.Filled.DateRange,
                    onClick = { pickingDateFor = "start" },
                    modifier = Modifier.weight(1f),
                )
                PlanningDropdownField(
                    label = "End date",
                    valueText = state.endDate.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) }.orEmpty(),
                    placeholder = "Pick date",
                    trailingIcon = Icons.Filled.DateRange,
                    onClick = { pickingDateFor = "end" },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        EZField(
            label = "Notes (optional)",
            value = state.notes,
            onValueChange = viewModel::onNotes,
            placeholder = "Add a note or reminder…",
        )

        AppleGroupedList {
            AppleListRow(
                title = "Rollover unused balance",
                subtitle = "Carry remaining funds into the next period",
                trailing = {
                    Switch(checked = state.rolloverEnabled, onCheckedChange = viewModel::onRolloverEnabled)
                },
            )
            AppleHairlineDivider(startInset = 16.dp)
            AppleListRow(
                title = "Recurring",
                subtitle = "Mark as a repeating budget limit",
                trailing = {
                    Switch(checked = state.recurring, onCheckedChange = viewModel::onRecurring)
                },
            )
        }

        AppleGroupedList {
            AppleListRow(
                title = "Advanced",
                subtitle = selectedParent?.let { "Parent: ${it.name}" } ?: "Optional parent budget grouping",
                trailing = {
                    Icon(
                        imageVector = if (state.showAdvanced) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                onClick = viewModel::toggleAdvanced,
            )
            AnimatedVisibility(visible = state.showAdvanced) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                    AppleHairlineDivider()
                    Spacer(Modifier.height(10.dp))
                    PlanningDropdownField(
                        label = "Parent budget (optional)",
                        valueText = selectedParent?.name ?: "None",
                        onClick = { showParentPicker = true },
                    )
                }
            }
        }

        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.destructive)
        }

        EZButton(
            text = if (state.isSaving) "Saving…" else if (editingId != null) "Update budget" else "Create budget",
            onClick = viewModel::save,
            enabled = !state.isSaving,
            modifier = Modifier.testTag("budget_save_btn"),
        )
        AppleSecondaryButton(
            text = "Cancel",
            onClick = viewModel::closeDrawer,
            enabled = !state.isSaving,
        )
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

    if (showCategoryPicker) {
        SearchCategoryBottomSheet(
            categories = state.categories,
            selectedId = state.categoryId,
            onDismiss = { showCategoryPicker = false },
            onSelect = {
                viewModel.onCategoryId(it.id)
                if (state.name.isBlank()) viewModel.onName(it.name)
                showCategoryPicker = false
            },
        )
    }

    if (showWalletPicker) {
        WalletPickerBottomSheet(
            wallets = state.wallets.filter { it.isActive },
            selectedId = state.walletId,
            onDismiss = { showWalletPicker = false },
            onSelect = {
                viewModel.onWalletId(it.id)
                if (state.name.isBlank()) viewModel.onName("${it.name} limit")
                showWalletPicker = false
            },
        )
    }

    if (showParentPicker) {
        ParentBudgetPickerSheet(
            budgets = availableParents,
            selectedId = state.parentId,
            onDismiss = { showParentPicker = false },
            onSelect = { id ->
                viewModel.onParentId(id.orEmpty())
                showParentPicker = false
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
        )
    }
}

@Composable
private fun BudgetDetailDrawer(
    item: BudgetItem,
    logs: List<BudgetLogRow>,
    recentEntries: List<TransactionRow>,
    categories: List<CategoryRow>,
    wallets: List<Account>,
    isReadOnly: Boolean = false,
    state: BudgetUiState,
    viewModel: BudgetViewModel,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val walletId = extractBudgetWalletId(item.budget.notes)
    val wallet = walletId?.let { id -> wallets.firstOrNull { it.id == id } }
    val category = item.budget.categoryId?.let { id -> categories.firstOrNull { it.id == id } }
    val range = periodRange(item.budget.period, state.today)
    val spanLabel = "${formatDateIso(item.budget.startDate ?: range.start, prefs)} → ${formatDateIso(item.budget.endDate ?: range.end, prefs)}"
    val scopeLabel = when {
        wallet != null -> "Wallet: ${wallet.name}"
        category != null -> "Category: ${category.name}"
        else -> "Overall spending"
    }

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AppleSheetHeader(
            title = item.budget.name,
            subtitle = "${budgetPeriodLabel(item.budget.period)} · $scopeLabel" +
                if (item.budget.recurring) " · Recurring" else "",
            onClose = viewModel::closeDrawer,
        )

        if (isReadOnly) {
            CapReadOnlyNotice(modifier = Modifier.testTag("budget_read_only_notice"))
        }

        AppleHeroCard(accentColor = if (item.spent > item.budget.amount) colors.destructive else colors.accent) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Spent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        money(item.budget.currency, item.spent, prefs),
                        style = MaterialTheme.typography.titleLarge.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Limit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        money(item.budget.currency, item.budget.amount, prefs),
                        style = MaterialTheme.typography.titleLarge.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            AppleProgressBar(
                fraction = (item.percent / 100.0).toFloat(),
                color = if (item.spent > item.budget.amount) colors.destructive else colors.accent,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    if (item.spent > item.budget.amount) "Over by ${money(item.budget.currency, item.spent - item.budget.amount, prefs)}"
                    else "Remaining ${money(item.budget.currency, item.remaining, prefs)}",
                    style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                    color = if (item.spent > item.budget.amount) colors.destructive else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    spanLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val cleanNotes = stripBudgetWalletMarker(item.budget.notes)
            if (cleanNotes.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(cleanNotes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        AppleGroupedList {
            if (!isReadOnly) {
                AppleListRow(
                    title = "Edit budget",
                    leading = { AppleIconBadge(icon = EditIcon) },
                    showChevron = true,
                    onClick = { viewModel.openEdit(item) },
                )
                if (item.budget.isActive) {
                    AppleHairlineDivider()
                    AppleListRow(
                        title = "Roll over to next period",
                        leading = { AppleIconBadge(icon = RepeatIcon) },
                        showChevron = true,
                        onClick = { viewModel.openRollover(item.budget.id) },
                    )
                }
                AppleHairlineDivider()
            }
            AppleListRow(
                title = "Remove budget",
                subtitle = "Keeps log history, hides from active budgets",
                titleColor = colors.destructive,
                leading = {
                    AppleIconBadge(
                        icon = TrashIcon,
                        tint = colors.destructive,
                        containerColor = colors.destructive.copy(alpha = 0.12f),
                    )
                },
                onClick = { showDeleteConfirm = true },
            )
        }

        AppleSectionHeader(title = "Recent matching spending")
        if (recentEntries.isEmpty()) {
            AppleGroupedCard {
                Text(
                    "No expenses recorded in this period yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            AppleGroupedList {
                recentEntries.forEachIndexed { index, tx ->
                    if (index > 0) AppleHairlineDivider(startInset = 56.dp)
                    val txWallet = wallets.firstOrNull { it.id == tx.accountId }?.name
                    AppleListRow(
                        title = tx.description.ifBlank { "Expense" },
                        subtitle = listOfNotNull(
                            formatDateIso(tx.date, prefs),
                            txWallet,
                        ).joinToString(" · "),
                        leading = {
                            AppleIconBadge(
                                icon = ArrowOutIcon,
                                tint = colors.destructive,
                                containerColor = colors.destructive.copy(alpha = 0.12f),
                            )
                        },
                        trailing = {
                            Text(
                                "-${money(tx.currency, tx.amount, prefs)}",
                                style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = colors.destructive,
                            )
                        },
                    )
                }
            }
        }

        AppleSectionHeader(title = "Activity log")
        if (logs.isEmpty()) {
            AppleGroupedCard {
                Text(
                    "No budget log entries yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            AppleGroupedList {
                logs.forEachIndexed { index, log ->
                    if (index > 0) AppleHairlineDivider(startInset = 16.dp)
                    AppleListRow(
                        title = log.action.replace("_", " ").replaceFirstChar { it.uppercase() },
                        subtitle = log.createdAt.take(10).takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) },
                        trailing = log.amount?.let { amt ->
                            {
                                Text(
                                    money(item.budget.currency, amt, prefs),
                                    style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (showDeleteConfirm) {
        AppleConfirmModal(
            title = "Remove this budget?",
            message = "Your past log entries stay intact, and \"${item.budget.name}\" is removed from active tracking.",
            confirmLabel = "Remove budget",
            destructive = true,
            busy = state.isSaving,
            onConfirm = {
                showDeleteConfirm = false
                viewModel.remove(item.budget.id)
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}

@Composable
private fun BudgetRolloverDrawer(
    item: BudgetItem,
    state: BudgetUiState,
    viewModel: BudgetViewModel,
) {
    val prefs = LocalFormatPreferences.current
    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleSheetHeader(
            title = "Roll over budget",
            subtitle = "${item.budget.name} · Spent ${money(item.budget.currency, item.spent, prefs)} of ${money(item.budget.currency, item.budget.amount, prefs)}",
            onClose = viewModel::closeDrawer,
        )
        EZField(
            label = "Rollover amount",
            value = state.rolloverAmount,
            onValueChange = viewModel::onRolloverAmount,
            placeholder = "0.00",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        val preview = state.rolloverPreview
        if (preview != null) {
            AppleHeroCard {
                Text("Next period preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    money(item.budget.currency, preview.amount, prefs),
                    style = MaterialTheme.typography.titleLarge.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "${formatDateIso(preview.range.start, prefs)} → ${formatDateIso(preview.range.end, prefs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            AppleGroupedCard {
                Text(
                    "Enter a number to preview the next budget period. Nothing is written until you apply it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.destructive)
        }
        EZButton(
            text = if (state.isSaving) "Applying…" else "Apply rollover",
            onClick = { viewModel.applyRollover(item.budget.id) },
            enabled = !state.isSaving && preview != null,
        )
        AppleSecondaryButton(text = "Cancel", onClick = viewModel::closeDrawer, enabled = !state.isSaving)
        Spacer(Modifier.height(10.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchCategoryBottomSheet(
    categories: List<CategoryRow>,
    selectedId: String,
    onDismiss: () -> Unit,
    onSelect: (CategoryRow) -> Unit,
) {
    val colors = LocalAppColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, categories) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) categories else categories.filter { it.name.lowercase().contains(needle) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
                placeholder = "Search expense categories…",
            )
            if (filtered.isEmpty()) {
                AppleGroupedCard {
                    Text(
                        "No expense categories match.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                AppleGroupedList {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                        items(filtered, key = { it.id }) { cat ->
                            val tint = resolvePlanningColor(cat.color, colors.accentStrong)
                            AppleListRow(
                                title = cat.name,
                                leading = {
                                    AppleIconBadge(
                                        icon = planningIconForKey(cat.icon, TagIcon),
                                        tint = tint,
                                        containerColor = tint.copy(alpha = 0.14f),
                                    )
                                },
                                trailing = if (cat.id == selectedId) {
                                    {
                                        Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp))
                                    }
                                } else null,
                                onClick = { onSelect(cat) },
                            )
                            if (cat.id != filtered.lastOrNull()?.id) AppleHairlineDivider(startInset = 64.dp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalletPickerBottomSheet(
    wallets: List<Account>,
    selectedId: String,
    onDismiss: () -> Unit,
    onSelect: (Account) -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(title = "Choose wallet", onClose = onDismiss)
            if (wallets.isEmpty()) {
                AppleGroupedCard {
                    Text(
                        "Create an active wallet first.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                AppleGroupedList {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                        items(wallets, key = { it.id }) { wallet ->
                            AppleListRow(
                                title = wallet.name,
                                subtitle = "${wallet.currency} · ${money(wallet.currency, wallet.balance, prefs)}",
                                leading = {
                                    AppleIconBadge(icon = WalletIcon, tint = colors.accentStrong, containerColor = colors.accentSoft)
                                },
                                trailing = if (wallet.id == selectedId) {
                                    {
                                        Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp))
                                    }
                                } else null,
                                onClick = { onSelect(wallet) },
                            )
                            if (wallet.id != wallets.lastOrNull()?.id) AppleHairlineDivider(startInset = 64.dp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ParentBudgetPickerSheet(
    budgets: List<com.ezfinance.app.data.model.BudgetRow>,
    selectedId: String,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    val colors = LocalAppColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(title = "Parent budget", onClose = onDismiss)
            AppleGroupedList {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    item(key = "none") {
                        AppleListRow(
                            title = "None (standalone budget)",
                            trailing = if (selectedId.isBlank()) {
                                {
                                    Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp))
                                }
                            } else null,
                            onClick = { onSelect(null) },
                        )
                    }
                    items(budgets, key = { it.id }) { row ->
                        AppleHairlineDivider(startInset = 16.dp)
                        AppleListRow(
                            title = row.name,
                            subtitle = budgetPeriodLabel(row.period),
                            trailing = if (row.id == selectedId) {
                                {
                                    Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp))
                                }
                            } else null,
                            onClick = { onSelect(row.id) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

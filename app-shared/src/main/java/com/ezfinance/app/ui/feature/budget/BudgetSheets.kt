package com.ezfinance.app.ui.feature.budget

import com.ezfinance.app.ui.common.ezSheetContainerColor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.model.BudgetLogRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.BudgetHistoryStatus
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.BudgetSnapshot
import com.ezfinance.app.data.repository.budgetScopeMarkers
import com.ezfinance.app.data.repository.extractBudgetWalletId
import com.ezfinance.app.data.repository.periodRange
import com.ezfinance.app.data.repository.stripBudgetScopeMarkers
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
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ArrowOutIcon
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.ClockIcon
import com.ezfinance.app.ui.common.CurrencySearchBottomSheet
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EditIcon
import com.ezfinance.app.ui.common.LayersIcon
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.MultiCurrencySummaryRow
import com.ezfinance.app.ui.common.PlanningDropdownField
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.common.RepeatIcon
import com.ezfinance.app.ui.common.TagIcon
import com.ezfinance.app.ui.common.TrashIcon
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.planningCurrencyLabel
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.ui.feature.plan.PlanPillRow
import com.ezfinance.app.ui.feature.pro.CapReadOnlyNotice
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.readOnlyCapIds
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.domain.tier.CapKind
import kotlin.math.roundToInt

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
        containerColor = ezSheetContainerColor(),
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
            if (state.wizard != null) {
                BudgetWizardDrawer(state, viewModel)
            } else {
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
                            groups = state.groups,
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
}

@Composable
private fun ScopeInfoCard(
    state: BudgetUiState,
    categories: List<CategoryRow>,
    wallets: List<Account>,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val scope = state.scopeType
    val category = state.categories.firstOrNull { it.id == state.categoryId }
    val wallet = state.wallets.firstOrNull { it.id == state.walletId }
    val group = state.groups.firstOrNull { it.id == state.groupId }
    val title = when (scope) {
        BudgetScope.CATEGORY.key -> category?.name ?: "Category"
        BudgetScope.WALLET.key -> "Wallet · ${wallet?.name ?: "Wallet"}"
        BudgetScope.GROUP.key -> "Group · ${group?.name ?: state.groupName.ifBlank { "Group" }}"
        BudgetScope.PERSONAL.key -> "Personal & split expenses"
        else -> "Overall spending"
    }
    val icon = when (scope) {
        BudgetScope.CATEGORY.key -> budgetCategoryIcon(category)
        BudgetScope.WALLET.key -> WalletIcon
        BudgetScope.GROUP.key -> LayersIcon
        BudgetScope.PERSONAL.key -> Icons.Filled.Favorite
        else -> ChartIcon
    }
    val tint = when (scope) {
        BudgetScope.CATEGORY.key -> resolvePlanningColor(category?.color, colors.accent)
        BudgetScope.WALLET.key -> androidx.compose.ui.graphics.Color(0xFFFF9F0A)
        BudgetScope.GROUP.key -> androidx.compose.ui.graphics.Color(0xFF34C759)
        else -> colors.accent
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surface)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppleIconBadge(icon = icon, tint = tint, containerColor = tint.copy(alpha = 0.14f))
        Column(Modifier.weight(1f)) {
            Text("Budget for", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            Text(
                title,
                fontSize = 15.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
    val isCustom = state.period == "custom"
    val isWalletScope = state.scopeType == BudgetScope.WALLET.key
    val isGroupScope = state.scopeType == BudgetScope.GROUP.key
    val lockedScope = isWalletScope || isGroupScope
    val selectedWallet = state.wallets.firstOrNull { it.id == state.walletId }
    val selectedGroup = state.groups.firstOrNull { it.id == state.groupId }
    val lockName = when {
        isWalletScope -> selectedWallet?.name
        isGroupScope -> selectedGroup?.name ?: state.groupName.ifBlank { null }
        else -> null
    }
    val lockedCurrency = when {
        isWalletScope -> selectedWallet?.currency ?: state.currency
        isGroupScope -> selectedGroup?.currency ?: state.currency
        else -> state.currency
    }

    var showCurrencyPicker by remember { mutableStateOf(false) }
    var showParentPicker by remember { mutableStateOf(false) }
    var pickingDateFor by remember { mutableStateOf<String?>(null) }

    val availableParents = remember(snapshot.active, editingId) {
        snapshot.active.map { it.budget }.filter { it.id != editingId }
    }
    val selectedParent = availableParents.firstOrNull { it.id == state.parentId }
    val nameError = state.formError?.takeIf { it.contains("Name", ignoreCase = true) }
    val amountError = state.formError?.takeIf { it.contains("Amount", ignoreCase = true) }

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
            subtitle = "Update period, limit and advanced options.",
            onClose = viewModel::closeDrawer,
        )

        ScopeInfoCard(state, state.categories, state.wallets)

        EZField(
            label = "Budget name",
            value = state.name,
            onValueChange = viewModel::onName,
            placeholder = "e.g. Monthly Groceries",
            error = nameError,
            modifier = Modifier.testTag("budget_name_input"),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Period",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PlanPillRow(
                options = listOf("weekly", "monthly", "yearly", "custom"),
                selected = state.period,
                onSelect = viewModel::onPeriod,
                label = { budgetPeriodLabel(it) },
                modifier = Modifier.fillMaxWidth(),
                testTagFor = { "budget_period_$it" },
            )
        }

        if (isCustom) {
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
            Text(
                "Recurring and rollover are hidden for custom periods.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            AppleGroupedList {
                AppleListRow(
                    title = "Recurring",
                    subtitle = "Mark as a repeating budget limit",
                    trailing = {
                        Switch(checked = state.recurring, onCheckedChange = viewModel::onRecurring)
                    },
                )
            }
        }

        EZField(
            label = "Limit amount",
            value = state.amount,
            onValueChange = viewModel::onAmount,
            placeholder = "0.00",
            error = amountError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.testTag("budget_amount_input"),
        )

        PlanningDropdownField(
            label = "Currency",
            valueText = planningCurrencyLabel(lockedCurrency, prefs.numberLocale),
            enabled = !lockedScope,
            helperText = if (lockedScope && lockName != null) {
                "Locked to $lockName's $lockedCurrency currency."
            } else null,
            onClick = { showCurrencyPicker = true },
            modifier = Modifier.testTag("budget_currency_picker"),
        )

        EZField(
            label = "Notes (optional)",
            value = state.notes,
            onValueChange = viewModel::onNotes,
            placeholder = "Add a note or reminder…",
            singleLine = false,
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Advanced options",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppleGroupedList {
                if (!isCustom) {
                    AppleListRow(
                        title = "Rollover unused balance",
                        subtitle = "Carry remaining funds into the next period",
                        trailing = {
                            Switch(checked = state.rolloverEnabled, onCheckedChange = viewModel::onRolloverEnabled)
                        },
                    )
                    AppleHairlineDivider(startInset = 16.dp)
                }
                Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    PlanningDropdownField(
                        label = "Parent budget (optional)",
                        valueText = selectedParent?.name ?: "None",
                        placeholder = "None",
                        onClick = { showParentPicker = true },
                    )
                }
            }
        }

        state.formError?.takeIf { nameError == null && amountError == null }?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.destructive)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppleSecondaryButton(
                text = "Cancel",
                onClick = viewModel::closeDrawer,
                enabled = !state.isSaving,
                modifier = Modifier.weight(1f),
            )
            EZButton(
                text = if (state.isSaving) "Saving…" else if (editingId != null) "Update budget" else "Create budget",
                onClick = viewModel::save,
                enabled = !state.isSaving,
                modifier = Modifier.weight(1f).testTag("budget_save_btn"),
            )
        }
        Spacer(Modifier.height(10.dp))
    }

    if (showCurrencyPicker) {
        CurrencySearchBottomSheet(
            selected = lockedCurrency,
            defaultCurrency = state.defaultCurrency,
            onDismiss = { showCurrencyPicker = false },
            onSelect = {
                viewModel.onCurrency(it)
                showCurrencyPicker = false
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
    groups: List<com.ezfinance.app.data.repository.GroupSummary>,
    isReadOnly: Boolean = false,
    state: BudgetUiState,
    viewModel: BudgetViewModel,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    val markers = budgetScopeMarkers(item.budget.notes)
    val wallet = markers.walletId?.let { id -> wallets.firstOrNull { it.id == id } }
    val category = item.budget.categoryId?.let { id -> categories.firstOrNull { it.id == id } }
    val groupName = markers.groupId?.let { id ->
        groups.firstOrNull { it.id == id }?.name ?: markers.groupName ?: "Group"
    }
    val range = periodRange(item.budget.period, state.today)
    val spanLabel = "${formatDateIso(item.budget.startDate ?: range.start, prefs)} – ${formatDateIso(item.budget.endDate ?: range.end, prefs)}"
    val scopeLabel = when {
        wallet != null -> "Wallet: ${wallet.name}"
        markers.groupId != null -> "Group: $groupName"
        markers.personal -> "Personal & split expenses"
        category != null -> "Category: ${category.name}"
        else -> "Overall spending"
    }
    val over = item.spent > item.budget.amount
    val heroLabel = if (over) "Over budget" else "Remaining"
    val heroValue = if (over) (item.spent - item.budget.amount).coerceAtLeast(0.0) else (item.budget.amount - item.spent).coerceAtLeast(0.0)
    val scopeIcon = when {
        wallet != null -> WalletIcon
        markers.groupId != null -> LayersIcon
        markers.personal -> Icons.Filled.Favorite
        category != null -> budgetCategoryIcon(category)
        else -> ChartIcon
    }

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header: title/subtitle + three-dot actions menu (no sheet close X).
        Row(
            Modifier.fillMaxWidth().padding(bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    item.budget.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append(budgetPeriodLabel(item.budget.period))
                        append(" · ")
                        append(scopeLabel)
                        if (item.budget.recurring) append(" · Recurring")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            Box {
                Pressable(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(48.dp).testTag("budget_detail_menu_btn"),
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.accentSoft.copy(alpha = 0.72f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            SharedIcons.MoreVert,
                            contentDescription = "Budget actions",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    shape = RoundedCornerShape(18.dp),
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    shadowElevation = 14.dp,
                ) {
                    Column(Modifier.width(260.dp).padding(4.dp)) {
                        if (!isReadOnly) {
                            BudgetMenuRow(
                                title = "Edit budget",
                                icon = EditIcon,
                                testTag = "budget_menu_edit",
                            ) {
                                menuOpen = false
                                viewModel.openEdit(item)
                            }
                            if (item.budget.isActive) {
                                BudgetMenuRow(
                                    title = "Roll over to next period",
                                    icon = RepeatIcon,
                                    testTag = "budget_menu_rollover",
                                ) {
                                    menuOpen = false
                                    viewModel.openRollover(item.budget.id)
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            )
                        }
                        BudgetMenuRow(
                            title = "Remove budget",
                            icon = TrashIcon,
                            destructive = true,
                            testTag = "budget_menu_remove",
                        ) {
                            menuOpen = false
                            showDeleteConfirm = true
                        }
                    }
                }
            }
        }

        if (isReadOnly) {
            CapReadOnlyNotice(modifier = Modifier.testTag("budget_read_only_notice"))
        }

        AppleHeroCard(accentColor = if (over) colors.destructive else colors.accent) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleIconBadge(
                    icon = scopeIcon,
                    tint = if (over) colors.destructive else colors.accentStrong,
                    containerColor = if (over) colors.destructive.copy(alpha = 0.14f) else colors.accentSoft,
                    size = 42.dp,
                    iconSize = 21.dp,
                    cornerRadius = 13.dp,
                )
                Text(heroLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            MultiCurrencySummaryRow(amountsByCurrency = mapOf(item.budget.currency to heroValue))
            Spacer(Modifier.height(12.dp))
            AppleProgressBar(
                fraction = (item.percent / 100.0).toFloat().coerceIn(0f, 1f),
                color = if (over) colors.destructive else colors.accent,
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Spent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        money(item.budget.currency, item.spent, prefs),
                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text("Limit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        money(item.budget.currency, item.budget.amount, prefs),
                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Period", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        budgetPeriodLabel(item.budget.period),
                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            val cleanNotes = stripBudgetScopeMarkers(item.budget.notes)
            if (cleanNotes.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(cleanNotes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                spanLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AppleSectionHeader(title = "Spending & activity")
        if (recentEntries.isEmpty() && logs.isEmpty()) {
            AppleGroupedCard {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppleIconBadge(icon = ReceiptIcon)
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Nothing here yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "Matching expenses and budget log entries will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            if (recentEntries.isNotEmpty()) {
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
            if (logs.isNotEmpty()) {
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
private fun BudgetMenuRow(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    destructive: Boolean = false,
    testTag: String? = null,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val tint = if (destructive) colors.destructive else scheme.onSurfaceVariant
    Pressable(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (destructive) colors.destructive else scheme.onSurface,
                maxLines = 1,
            )
        }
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
                    "${formatDateIso(preview.range.start, prefs)} – ${formatDateIso(preview.range.end, prefs)}",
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
internal fun ParentBudgetPickerSheet(
    budgets: List<com.ezfinance.app.data.model.BudgetRow>,
    selectedId: String,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    val colors = LocalAppColors.current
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

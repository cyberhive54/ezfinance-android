package com.ezfinance.app.ui.feature.settings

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.CategoryUsageCount
import com.ezfinance.app.data.repository.isSeededCategory
import com.ezfinance.app.data.repository.validateCategoryName
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.ColorSwatchPickerRow
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.PlanningDropdownField
import com.ezfinance.app.ui.common.PlanningIconPickerGrid
import com.ezfinance.app.ui.common.TagIcon
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.ui.theme.LocalAppColors

private fun formatUsageSubtitle(kind: String, usage: CategoryUsageCount?): String {
    if (usage == null || usage.total == 0) {
        return if (kind == "income") "Income · Unused" else "Expense · Unused"
    }
    val parts = buildList {
        if (usage.transactionCount > 0) {
            add("${usage.transactionCount} transaction${if (usage.transactionCount == 1) "" else "s"}")
        }
        if (usage.budgetCount > 0) {
            add("${usage.budgetCount} budget${if (usage.budgetCount == 1) "" else "s"}")
        }
        if (usage.subscriptionCount > 0) {
            add("${usage.subscriptionCount} subscription${if (usage.subscriptionCount == 1) "" else "s"}")
        }
    }
    return parts.joinToString(" · ")
}

/**
 * Categories sub-screen: Expense/Income segmented lists, search, custom icon + color picker,
 * live usage counts, and reassign-or-uncategorized delete flow.
 */
@Composable
fun CategoriesSettingsScreen(viewModel: TaxonomyViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val colors = LocalAppColors.current
    var editing by remember { mutableStateOf<CategoryRow?>(null) }
    var deleting by remember { mutableStateOf<CategoryRow?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    SettingsList(modifier) {
        item {
            AppleSegmentedControl(
                options = listOf("expense", "income"),
                selected = state.kind,
                onSelect = viewModel::setKind,
                label = { if (it == "expense") "Expense" else "Income" },
            )
        }
        item {
            EZField(
                label = "Search",
                value = state.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                placeholder = "Search ${state.kind} categories…",
                modifier = Modifier.testTag("categories_search_input"),
            )
        }
        state.error?.let { message ->
            item {
                SettingsInsetCard {
                    Text(message, color = colors.destructive, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        item {
            SettingsGroupLabel(
                if (state.kind == "expense") "Expense categories (${state.visibleCategories.size})"
                else "Income categories (${state.visibleCategories.size})",
            )
        }
        item {
            when {
                state.isLoading -> SettingsInsetCard {
                    Text(
                        "Loading categories…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.visibleCategories.isEmpty() -> SettingsInsetCard {
                    Text(
                        if (state.searchQuery.isBlank()) "No ${state.kind} categories yet."
                        else "No matching ${state.kind} categories.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> SettingsCardGroup {
                    state.visibleCategories.forEachIndexed { index, category ->
                        if (index > 0) SettingsDivider(startInset = 64.dp)
                        val isIncome = category.kind == "income"
                        val defaultTint = if (isIncome) colors.success else colors.accentStrong
                        val tint = resolvePlanningColor(category.color, defaultTint)
                        val icon = planningIconForKey(category.icon, TagIcon)
                        val usage = state.usageCounts[category.id]
                        SettingsNavRow(
                            title = category.name,
                            subtitle = formatUsageSubtitle(category.kind, usage),
                            tile = {
                                AppleIconBadge(
                                    icon = icon,
                                    tint = tint,
                                    containerColor = tint.copy(alpha = 0.14f),
                                )
                            },
                            chipText = if (isSeededCategory(category.name)) "Default" else null,
                            onClick = { editing = category },
                        )
                    }
                }
            }
        }
        item {
            EZButton(
                text = "Add category",
                onClick = { showAdd = true },
                modifier = Modifier.testTag("categories_add_button"),
            )
        }
        item {
            SettingsFootnote(
                "Customize icons & colors for transactions, budgets, and subscriptions. Reassign records anytime when deleting a category.",
                modifier = Modifier,
            )
        }
    }

    if (showAdd) {
        CategoryEditorSheet(
            title = "New ${state.kind} category",
            initialName = "",
            initialColor = if (state.kind == "income") "#34C759" else "#0A84FF",
            initialIcon = "tag",
            confirmLabel = "Add category",
            onDismiss = { showAdd = false },
            onConfirm = { name, color, icon ->
                viewModel.addCategory(name, color, icon)
                showAdd = false
            },
        )
    }

    editing?.let { category ->
        CategoryEditorSheet(
            title = "Edit category",
            initialName = category.name,
            initialColor = category.color ?: if (category.kind == "income") "#34C759" else "#0A84FF",
            initialIcon = category.icon ?: "tag",
            confirmLabel = "Save changes",
            onDismiss = { editing = null },
            onConfirm = { name, color, icon ->
                viewModel.updateCategoryDetails(category.id, name, color, icon)
                editing = null
            },
            onRequestDelete = {
                editing = null
                deleting = category
            },
        )
    }

    deleting?.let { category ->
        val usage = state.usageCounts[category.id] ?: CategoryUsageCount()
        val candidates = state.allCategoriesOfKind(category.kind).filter { it.id != category.id }
        CategoryDeleteReassignDialog(
            category = category,
            usage = usage,
            candidates = candidates,
            onDismiss = { deleting = null },
            onConfirm = { reassignToId ->
                viewModel.deleteCategoryWithReassign(category.id, reassignToId)
                deleting = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryEditorSheet(
    title: String,
    initialName: String,
    initialColor: String,
    initialIcon: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, color: String, icon: String) -> Unit,
    onRequestDelete: (() -> Unit)? = null,
) {
    var name by remember(title, initialName) { mutableStateOf(initialName) }
    var selectedColor by remember(title, initialColor) { mutableStateOf(initialColor) }
    var selectedIcon by remember(title, initialIcon) { mutableStateOf(initialIcon) }
    var error by remember(title, initialName) { mutableStateOf<String?>(null) }
    val sound = rememberFeedbackSound()
    val colors = LocalAppColors.current
    val resolvedColor = resolvePlanningColor(selectedColor, colors.accent)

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = title,
                subtitle = "Up to 50 characters · ${name.trim().length}/50",
                onClose = onDismiss,
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleIconBadge(
                    icon = planningIconForKey(selectedIcon, TagIcon),
                    tint = resolvedColor,
                    containerColor = resolvedColor.copy(alpha = 0.16f),
                    size = 48.dp,
                    iconSize = 24.dp,
                )
                EZField(
                    label = "Category name",
                    value = name,
                    onValueChange = { name = it; error = null },
                    placeholder = "e.g. Groceries, Utilities, Salary",
                    error = error,
                    modifier = Modifier.weight(1f),
                )
            }

            ColorSwatchPickerRow(
                selectedHex = selectedColor,
                onSelect = { selectedColor = it },
            )

            PlanningIconPickerGrid(
                selectedKey = selectedIcon,
                accentColor = resolvedColor,
                onSelect = { selectedIcon = it },
            )

            Spacer(Modifier.height(4.dp))
            EZButton(
                text = confirmLabel,
                onClick = {
                    val problem = validateCategoryName(name)
                    if (problem != null) {
                        error = problem
                        sound(FeedbackSound.Error)
                    } else {
                        onConfirm(name.trim(), selectedColor, selectedIcon)
                    }
                },
            )
            if (onRequestDelete != null) {
                AppleDestructiveButton(
                    text = "Delete category",
                    onClick = onRequestDelete,
                    outlined = true,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDeleteReassignDialog(
    category: CategoryRow,
    usage: CategoryUsageCount,
    candidates: List<CategoryRow>,
    onDismiss: () -> Unit,
    onConfirm: (reassignToId: String?) -> Unit,
) {
    var reassignToId by remember(category.id) { mutableStateOf<String?>(null) }
    var showTargetSheet by remember { mutableStateOf(false) }
    val selectedTarget = candidates.firstOrNull { it.id == reassignToId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Delete “${category.name}”?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (usage.total > 0) {
                        "${usage.total} record(s) currently use this category (${usage.transactionCount} transactions, ${usage.budgetCount} budgets, ${usage.subscriptionCount} subscriptions)."
                    } else {
                        "No active transactions, budgets, or subscriptions use this category."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (usage.total > 0 && candidates.isNotEmpty()) {
                    PlanningDropdownField(
                        label = "What should happen to linked records?",
                        valueText = selectedTarget?.let { "Move to ${it.name}" } ?: "Keep uncategorized",
                        onClick = { showTargetSheet = true },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(reassignToId) }) {
                Text(
                    text = "Delete",
                    color = LocalAppColors.current.destructive,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )

    if (showTargetSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTargetSheet = false },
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
                AppleSheetHeader(title = "Reassign records to", onClose = { showTargetSheet = false })
                AppleGroupedList {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                        item(key = "uncategorized") {
                            AppleListRow(
                                title = "Keep uncategorized",
                                subtitle = "Leave category blank on existing records",
                                trailing = if (reassignToId == null) {
                                    {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = LocalAppColors.current.accentStrong,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else null,
                                onClick = {
                                    reassignToId = null
                                    showTargetSheet = false
                                },
                            )
                            if (candidates.isNotEmpty()) AppleHairlineDivider(startInset = 16.dp)
                        }
                        items(candidates, key = { it.id }) { target ->
                            AppleListRow(
                                title = "Move to ${target.name}",
                                trailing = if (reassignToId == target.id) {
                                    {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = LocalAppColors.current.accentStrong,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else null,
                                onClick = {
                                    reassignToId = target.id
                                    showTargetSheet = false
                                },
                            )
                            if (target != candidates.lastOrNull()) AppleHairlineDivider(startInset = 16.dp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

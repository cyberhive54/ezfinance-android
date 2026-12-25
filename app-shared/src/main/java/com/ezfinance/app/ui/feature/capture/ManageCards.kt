package com.ezfinance.app.ui.feature.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.capture.ManageKind
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.GoalInput
import com.ezfinance.app.data.repository.BudgetInput
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.repository.GoalItem
import com.ezfinance.app.data.repository.GoalsRepository
import com.ezfinance.app.data.repository.TaxonomyRepository
import com.ezfinance.app.data.repository.isSeededCategory
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleProgressBar
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

/**
 * Apple-styled Manage surfaces inside the fused QuickAdd sheet
 * (Categories / Priorities / Budgets / Goals create+edit+delete).
 */
@Composable
fun ManageView(kind: ManageKind, onClose: () -> Unit) {
    when (kind) {
        ManageKind.CATEGORIES -> CategoriesManage(onClose)
        ManageKind.PRIORITIES -> PrioritiesManage(onClose)
        ManageKind.BUDGETS -> BudgetsManage(onClose)
        ManageKind.GOALS -> GoalsManage(onClose)
    }
}

@Composable
private fun ManageHead(title: String, sub: String, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Pressable(onClick = onClose) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to menu", modifier = Modifier.size(18.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun initialsOf(name: String): String =
    name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "?" }

@Composable
private fun ManageRow(
    title: String,
    sub: String,
    chip: String? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(16.dp)
    Pressable(onClick = onClick) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (selected) colors.accentSoft.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) colors.accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    shape = shape,
                )
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    initialsOf(title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.accentStrong,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    sub,
                    style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                trailing?.invoke()
            }
            if (chip != null) {
                AppleStatusPill(
                    text = chip,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PercentBar(pct: Double) {
    val frac = (if (pct <= 1.0) pct else pct / 100.0).toFloat()
    AppleProgressBar(fraction = frac, height = 6.dp)
}

private fun fmtMoney(value: Double): String {
    val grouped = String.format(Locale("en", "IN"), "%,.0f", value)
    return "₹$grouped"
}

/* ---------------- Categories ---------------- */

@Composable
private fun CategoriesManage(onClose: () -> Unit) {
    val repo = remember { TaxonomyRepository() }
    val colors = LocalAppColors.current
    var kind by remember { mutableStateOf("expense") }
    var items by remember { mutableStateOf<List<CategoryRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<String?>(null) }
    var showDeleteModal by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(kind) {
        loading = true
        items = repo.loadCategories(kind).getOrDefault(emptyList())
        loading = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ManageHead("Categories", "Expense and income names for entries", onClose)
        AppleSegmentedControl(
            options = listOf("expense", "income"),
            selected = kind,
            onSelect = { kind = it; editId = null; name = ""; error = null; showDeleteModal = false },
            label = { if (it == "expense") "Expense" else "Income" },
        )
        if (loading) {
            EZSkeleton(rows = 2)
        } else if (items.isEmpty()) {
            AppleGroupedCard {
                Text("No $kind categories yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items.forEach { category ->
                ManageRow(
                    title = category.name,
                    sub = category.kind.replaceFirstChar { it.uppercase() },
                    chip = if (isSeededCategory(category.name)) "Default" else null,
                    selected = editId == category.id,
                    onClick = { editId = category.id; name = category.name; error = null; showDeleteModal = false },
                )
            }
        }
        AppleGroupedCard {
            AppleSectionHeader(title = if (editId != null) "Edit category" else "New category")
            Spacer(Modifier.height(6.dp))
            EZField(if (editId != null) "Category name" else "New category name", name, { name = it; error = null })
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = colors.destructive, style = MaterialTheme.typography.labelMedium)
            }
            saved?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = colors.success, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(10.dp))
            if (editId != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EZButton(
                            "Save",
                            onClick = {
                                scope.launch {
                                    busy = true
                                    repo.renameCategory(editId!!, name).fold(
                                        onSuccess = {
                                            items = repo.loadCategories(kind).getOrDefault(items)
                                            editId = null; name = ""; saved = "Category saved"; busy = false
                                        },
                                        onFailure = { e -> error = e.message ?: "Could not save this category"; busy = false },
                                    )
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                        )
                        AppleDestructiveButton(
                            "Delete",
                            onClick = { showDeleteModal = true },
                            enabled = !busy,
                            outlined = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    AppleSecondaryButton("Cancel edit", onClick = { editId = null; name = ""; error = null })
                }
            } else {
                EZButton(
                    "Add category",
                    onClick = {
                        scope.launch {
                            busy = true
                            repo.addCategory(name, kind).fold(
                                onSuccess = {
                                    items = repo.loadCategories(kind).getOrDefault(items)
                                    name = ""; saved = "Category added"; busy = false
                                },
                                onFailure = { e -> error = e.message ?: "Could not add this category"; busy = false },
                            )
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Text(
            "Names are limited to 50 characters; seeded categories are marked Default.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
    }

    if (showDeleteModal && editId != null) {
        AppleConfirmModal(
            title = "Delete this category?",
            message = "\"$name\" will be removed from your category list.",
            confirmLabel = "Delete category",
            destructive = true,
            busy = busy,
            onConfirm = {
                scope.launch {
                    busy = true
                    repo.deleteCategory(editId!!).fold(
                        onSuccess = {
                            items = repo.loadCategories(kind).getOrDefault(items)
                            editId = null; name = ""; showDeleteModal = false; saved = "Category deleted"; busy = false
                        },
                        onFailure = { e -> error = e.message ?: "Could not delete this category"; showDeleteModal = false; busy = false },
                    )
                }
            },
            onDismiss = { showDeleteModal = false },
        )
    }
}

/* ---------------- Priorities ---------------- */

@Composable
private fun PrioritiesManage(onClose: () -> Unit) {
    val repo = remember { TaxonomyRepository() }
    val colors = LocalAppColors.current
    var items by remember { mutableStateOf<List<com.ezfinance.app.data.model.PriorityRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<String?>(null) }
    var showDeleteModal by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        items = repo.loadPriorities().getOrDefault(emptyList())
        loading = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ManageHead("Priorities", "Rank-ordered · tap a row to edit", onClose)
        if (loading) {
            EZSkeleton(rows = 2)
        } else if (items.isEmpty()) {
            AppleGroupedCard {
                Text("No priorities yet. Add your first one below.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items.forEach { priority ->
                ManageRow(
                    title = priority.name,
                    sub = "Rank ${priority.rank}",
                    selected = editId == priority.id,
                    onClick = { editId = priority.id; name = priority.name; error = null; showDeleteModal = false },
                )
            }
        }
        AppleGroupedCard {
            AppleSectionHeader(title = if (editId != null) "Edit priority" else "New priority")
            Spacer(Modifier.height(6.dp))
            EZField(if (editId != null) "Priority name" else "New priority name", name, { name = it; error = null })
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = colors.destructive, style = MaterialTheme.typography.labelMedium)
            }
            saved?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = colors.success, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(10.dp))
            if (editId != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EZButton(
                            "Save",
                            onClick = {
                                scope.launch {
                                    busy = true
                                    repo.renamePriority(editId!!, name).fold(
                                        onSuccess = {
                                            items = repo.loadPriorities().getOrDefault(items)
                                            editId = null; name = ""; saved = "Priority saved"; busy = false
                                        },
                                        onFailure = { e -> error = e.message ?: "Could not save this priority"; busy = false },
                                    )
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                        )
                        AppleDestructiveButton(
                            "Delete",
                            onClick = { showDeleteModal = true },
                            enabled = !busy,
                            outlined = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    AppleSecondaryButton("Cancel edit", onClick = { editId = null; name = ""; error = null })
                }
            } else {
                EZButton(
                    "Add custom priority",
                    onClick = {
                        scope.launch {
                            busy = true
                            repo.addPriority(name).fold(
                                onSuccess = {
                                    items = repo.loadPriorities().getOrDefault(items)
                                    name = ""; saved = "Priority added"; busy = false
                                },
                                onFailure = { e -> error = e.message ?: "Could not add this priority"; busy = false },
                            )
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Text(
            "Priorities order your goals. Built-in priorities are created automatically on first visit.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
    }

    if (showDeleteModal && editId != null) {
        AppleConfirmModal(
            title = "Delete this priority?",
            message = "\"$name\" will be removed from your priority list.",
            confirmLabel = "Delete priority",
            destructive = true,
            busy = busy,
            onConfirm = {
                scope.launch {
                    busy = true
                    repo.deletePriority(editId!!).fold(
                        onSuccess = {
                            items = repo.loadPriorities().getOrDefault(items)
                            editId = null; name = ""; showDeleteModal = false; saved = "Priority deleted"; busy = false
                        },
                        onFailure = { e -> error = e.message ?: "Could not delete this priority"; showDeleteModal = false; busy = false },
                    )
                }
            },
            onDismiss = { showDeleteModal = false },
        )
    }
}

/* ---------------- Budgets ---------------- */

@Composable
private fun BudgetsManage(onClose: () -> Unit) {
    val repo = remember { BudgetRepository() }
    val taxonomy = remember { TaxonomyRepository() }
    val colors = LocalAppColors.current
    var items by remember { mutableStateOf<List<com.ezfinance.app.data.repository.BudgetItem>>(emptyList()) }
    var allCategories by remember { mutableStateOf<List<CategoryRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("INR") }
    var period by remember { mutableStateOf("monthly") }
    var startDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var endDate by remember { mutableStateOf(LocalDate.now().plusMonths(1).toString()) }
    var categoryId by remember { mutableStateOf<String?>(null) }
    var parentId by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf("") }
    var rollover by remember { mutableStateOf(false) }
    var recurring by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf<String?>(null) }
    var showDeleteModal by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        items = repo.load().getOrNull()?.active ?: emptyList()
    }

    LaunchedEffect(Unit) {
        reload()
        allCategories = taxonomy.loadCategories("expense").getOrDefault(emptyList()) +
            taxonomy.loadCategories("income").getOrDefault(emptyList())
        loading = false
    }

    fun resetForm() {
        name = ""; amount = ""; currency = "INR"; period = "monthly"
        startDate = LocalDate.now().toString(); endDate = LocalDate.now().plusMonths(1).toString()
        categoryId = null; parentId = null; notes = ""; rollover = false; recurring = false
        editId = null; showDeleteModal = false; error = null
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ManageHead(if (editId != null) "Edit budget" else "Budgets", "Spending limits by period", onClose)
        if (loading) {
            EZSkeleton(rows = 2)
        } else if (items.isEmpty()) {
            AppleGroupedCard {
                Text("No budgets yet. Set your first one below.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items.forEach { item ->
                val b = item.budget
                ManageRow(
                    title = b.name,
                    sub = "${b.period.replaceFirstChar { it.uppercase() }} · ${fmtMoney(item.spent)} of ${fmtMoney(b.amount)} spent",
                    selected = editId == b.id,
                    onClick = {
                        editId = b.id; name = b.name
                        amount = if (b.amount % 1.0 == 0.0) b.amount.toLong().toString() else b.amount.toString()
                        currency = b.currency; period = b.period
                        startDate = b.startDate ?: startDate; endDate = b.endDate ?: endDate
                        categoryId = b.categoryId; parentId = b.parentId; notes = b.notes.orEmpty()
                        rollover = b.rollover; recurring = b.recurring
                        error = null; showDeleteModal = false
                    },
                ) {
                    Spacer(Modifier.height(6.dp))
                    PercentBar(item.percent)
                }
            }
        }
        AppleGroupedCard {
            AppleSectionHeader(title = if (editId != null) "Edit details" else "New budget")
            Spacer(Modifier.height(6.dp))
            EZField("Name", name, { name = it; error = null }, error = error)
            Spacer(Modifier.height(8.dp))
            EZField("Amount", amount, { amount = it; error = null }, error = error)
            Spacer(Modifier.height(10.dp))
            Text("Currency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            EZPillRow(options = listOf("INR", "USD", "EUR"), selected = currency, onSelect = { currency = it }, label = { it })
            Spacer(Modifier.height(10.dp))
            Text("Period", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            EZPillRow(
                options = listOf("weekly", "monthly", "yearly", "custom"),
                selected = period,
                onSelect = { period = it },
                label = { it.replaceFirstChar { c -> c.uppercaseChar() } },
            )
            if (period == "custom") {
                Spacer(Modifier.height(8.dp))
                EZField("Start date (YYYY-MM-DD)", startDate, { startDate = it })
                Spacer(Modifier.height(8.dp))
                EZField("End date (YYYY-MM-DD)", endDate, { endDate = it })
            }
            Spacer(Modifier.height(10.dp))
            Text("Category (optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            EZPillRow(
                options = listOf("None") + allCategories.map { it.name },
                selected = allCategories.firstOrNull { it.id == categoryId }?.name ?: "None",
                onSelect = { label -> categoryId = allCategories.firstOrNull { it.name == label }?.id },
                label = { it },
            )
            Spacer(Modifier.height(10.dp))
            Text("Parent budget (optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            val parentOptions = items.map { it.budget }
            EZPillRow(
                options = listOf("None") + parentOptions.filter { it.id != editId }.map { it.name },
                selected = parentOptions.firstOrNull { it.id == parentId }?.name ?: "None",
                onSelect = { label -> parentId = parentOptions.firstOrNull { it.name == label && it.id != editId }?.id },
                label = { it },
            )
            Spacer(Modifier.height(8.dp))
            EZField("Notes (optional)", notes, { notes = it })
        }

        AppleGroupedList {
            AppleListRow(
                title = "Rollover",
                trailing = { Switch(checked = rollover, onCheckedChange = { rollover = it }) },
            )
            AppleHairlineDivider(startInset = 16.dp)
            AppleListRow(
                title = "Recurring (label only)",
                trailing = { Switch(checked = recurring, onCheckedChange = { recurring = it }) },
            )
        }

        saved?.let { Text(it, color = colors.success, style = MaterialTheme.typography.labelMedium) }

        EZButton(
            if (busy) "Saving…" else if (editId != null) "Save budget" else "Set budget",
            onClick = {
                val amt = amount.toDoubleOrNull()
                if (name.isBlank() || amt == null || amt <= 0) {
                    error = "Name and an amount greater than zero are required."
                    return@EZButton
                }
                busy = true
                scope.launch {
                    val input = BudgetInput(
                        name = name.trim(),
                        amount = amt,
                        currency = currency,
                        period = period,
                        startDate = if (period == "custom") startDate.takeIf { it.isNotBlank() } else null,
                        endDate = if (period == "custom") endDate.takeIf { it.isNotBlank() } else null,
                        categoryId = categoryId,
                        parentId = parentId,
                        rollover = rollover,
                        recurring = recurring,
                        notes = notes.takeIf { it.isNotBlank() },
                    )
                    val result = if (editId != null) repo.update(editId!!, input) else repo.create(input)
                    busy = false
                    result.fold(
                        onSuccess = {
                            saved = if (editId != null) "Budget saved" else "Budget set"
                            resetForm()
                            reload()
                        },
                        onFailure = { e -> error = e.message ?: "Could not save this budget" },
                    )
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        if (editId != null) {
            AppleDestructiveButton(
                text = "Delete budget",
                onClick = { showDeleteModal = true },
                enabled = !busy,
                outlined = true,
            )
            AppleSecondaryButton(text = "Cancel edit", onClick = { resetForm() }, enabled = !busy)
        }
        Spacer(Modifier.height(4.dp))
    }

    if (showDeleteModal && editId != null) {
        AppleConfirmModal(
            title = "Delete this budget?",
            message = "\"$name\" will be removed from your active budgets while keeping its log history.",
            confirmLabel = "Delete budget",
            destructive = true,
            busy = busy,
            onConfirm = {
                busy = true
                scope.launch {
                    repo.softDelete(editId!!).fold(
                        onSuccess = {
                            busy = false
                            saved = "Budget deleted"
                            resetForm()
                            reload()
                        },
                        onFailure = { e ->
                            busy = false
                            showDeleteModal = false
                            error = e.message ?: "Could not delete this budget"
                        },
                    )
                }
            },
            onDismiss = { showDeleteModal = false },
        )
    }
}

/* ---------------- Goals ---------------- */

@Composable
private fun GoalsManage(onClose: () -> Unit) {
    val repo = remember { GoalsRepository() }
    val colors = LocalAppColors.current
    var items by remember { mutableStateOf<List<GoalItem>>(emptyList()) }
    var priorities by remember { mutableStateOf<List<com.ezfinance.app.data.model.PriorityRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("INR") }
    var startDate by remember { mutableStateOf("") }
    var deadline by remember { mutableStateOf(LocalDate.now().plusYears(1).toString()) }
    var priorityId by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<String?>(null) }
    var showDeleteModal by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        repo.load().getOrNull()?.let { snap ->
            items = snap.goals
            priorities = snap.priorities
        }
    }

    LaunchedEffect(Unit) {
        reload()
        loading = false
    }

    fun resetForm() {
        name = ""; target = ""; currency = "INR"; startDate = ""
        deadline = LocalDate.now().plusYears(1).toString()
        priorityId = null; notes = ""; color = ""; icon = ""
        editId = null; showDeleteModal = false; error = null
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ManageHead(if (editId != null) "Edit goal" else "Goals", "Targets you save toward", onClose)
        if (loading) {
            EZSkeleton(rows = 2)
        } else if (items.isEmpty()) {
            AppleGroupedCard {
                Text("No goals yet. Create your first one below.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items.forEach { item ->
                val g = item.goal
                ManageRow(
                    title = g.name,
                    sub = "${fmtMoney(g.currentAmount)} of ${fmtMoney(g.targetAmount)} · ${item.percent.toInt()}%${g.endDate?.let { " · due $it" } ?: ""}",
                    selected = editId == g.id,
                    onClick = {
                        editId = g.id; name = g.name
                        target = if (g.targetAmount % 1.0 == 0.0) g.targetAmount.toLong().toString() else g.targetAmount.toString()
                        currency = g.currency
                        startDate = g.startDate.orEmpty()
                        deadline = g.endDate.orEmpty()
                        priorityId = g.priorityId
                        notes = g.notes.orEmpty()
                        color = item.appearance.color.orEmpty()
                        icon = item.appearance.icon.orEmpty()
                        error = null; showDeleteModal = false
                    },
                ) {
                    Spacer(Modifier.height(6.dp))
                    PercentBar(item.percent)
                }
            }
        }
        AppleGroupedCard {
            AppleSectionHeader(title = if (editId != null) "Edit goal" else "New goal")
            Spacer(Modifier.height(6.dp))
            EZField("Name", name, { name = it; error = null }, error = error)
            Spacer(Modifier.height(8.dp))
            EZField("Target amount", target, { target = it; error = null }, error = error)
            Spacer(Modifier.height(10.dp))
            Text("Currency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            EZPillRow(options = listOf("INR", "USD", "EUR"), selected = currency, onSelect = { currency = it }, label = { it })
            Spacer(Modifier.height(8.dp))
            EZField("Start date (YYYY-MM-DD, optional)", startDate, { startDate = it })
            Spacer(Modifier.height(8.dp))
            EZField("Deadline (YYYY-MM-DD)", deadline, { deadline = it })
            Spacer(Modifier.height(10.dp))
            Text("Priority (optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            EZPillRow(
                options = listOf("None") + priorities.map { it.name },
                selected = priorities.firstOrNull { it.id == priorityId }?.name ?: "None",
                onSelect = { label -> priorityId = priorities.firstOrNull { it.name == label }?.id },
                label = { it },
            )
            Spacer(Modifier.height(8.dp))
            EZField("Notes (optional)", notes, { notes = it })
            Spacer(Modifier.height(8.dp))
            EZField("Color (optional hex)", color, { color = it })
            Spacer(Modifier.height(8.dp))
            EZField("Icon name (optional)", icon, { icon = it })
        }

        saved?.let { Text(it, color = colors.success, style = MaterialTheme.typography.labelMedium) }
        EZButton(
            if (busy) "Saving…" else if (editId != null) "Save goal" else "Set goal",
            onClick = {
                val amt = target.toDoubleOrNull()
                if (name.isBlank() || amt == null || amt <= 0) {
                    error = "Name and a target amount greater than zero are required."
                    return@EZButton
                }
                busy = true
                scope.launch {
                    val input = GoalInput(
                        name = name.trim(),
                        targetAmount = amt,
                        currency = currency,
                        startDate = startDate.takeIf { it.isNotBlank() },
                        endDate = deadline.takeIf { it.isNotBlank() },
                        priorityId = priorityId,
                        notes = notes.takeIf { it.isNotBlank() },
                        color = color.takeIf { it.isNotBlank() },
                        icon = icon.takeIf { it.isNotBlank() },
                    )
                    val result = if (editId != null) repo.update(editId!!, input) else repo.create(input)
                    busy = false
                    result.fold(
                        onSuccess = {
                            saved = if (editId != null) "Goal saved" else "Goal set"
                            resetForm()
                            reload()
                        },
                        onFailure = { e -> error = e.message ?: "Could not save this goal" },
                    )
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        if (editId != null) {
            AppleDestructiveButton(
                text = "Delete goal",
                onClick = { showDeleteModal = true },
                enabled = !busy,
                outlined = true,
            )
            AppleSecondaryButton(text = "Cancel edit", onClick = { resetForm() }, enabled = !busy)
        }
        Spacer(Modifier.height(4.dp))
    }

    if (showDeleteModal && editId != null) {
        AppleConfirmModal(
            title = "Delete this goal?",
            message = "\"$name\" will be removed while keeping your history intact.",
            confirmLabel = "Delete goal",
            destructive = true,
            busy = busy,
            onConfirm = {
                busy = true
                scope.launch {
                    repo.softDelete(editId!!).fold(
                        onSuccess = {
                            busy = false
                            saved = "Goal deleted"
                            resetForm()
                            reload()
                        },
                        onFailure = { e ->
                            busy = false
                            showDeleteModal = false
                            error = e.message ?: "Could not delete this goal"
                        },
                    )
                }
            },
            onDismiss = { showDeleteModal = false },
        )
    }
}

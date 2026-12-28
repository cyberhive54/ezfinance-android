package com.ezfinance.app.ui.feature.budget

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.ui.graphics.vector.ImageVector
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.BudgetInput
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.withBudgetScopeMarkers
import com.ezfinance.app.ui.common.GlobeIcon
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.common.TagIcon
import com.ezfinance.app.ui.common.planningIconForKey
import java.time.LocalDate

/** Category glyph fallback for locally seeded categories whose icon field is blank. */
fun budgetCategoryIcon(category: CategoryRow?): ImageVector {
    val explicit = category?.icon?.trim().orEmpty()
    if (explicit.isNotBlank()) return planningIconForKey(explicit, TagIcon)
    val name = category?.name?.lowercase().orEmpty()
    return when {
        "utilit" in name || "bill" in name -> ReceiptIcon
        "food" in name || "grocer" in name || "dining" in name -> Icons.Filled.ShoppingCart
        "shopping" in name -> Icons.Filled.ShoppingCart
        "travel" in name -> GlobeIcon
        "health" in name || "medical" in name -> Icons.Filled.Favorite
        "home" in name || "housing" in name || "rent" in name -> Icons.Filled.Home
        "entertain" in name -> SparkleIcon
        "transport" in name || "fuel" in name -> planningIconForKey("wallet")
        else -> TagIcon
    }
}

enum class BudgetWizardScope(
    val key: String,
    val label: String,
    val sub: String,
    val iconKey: String,
    val color: String,
) {
    CATEGORIES("categories", "Categories", "Pick one or more categories", "tag", "#0A84FF"),
    PERSONAL("personal", "Personal", "Personal & split expenses", "favorite", "var(--accent)"),
    WALLET("wallet", "Wallet", "For any wallet", "bank", "#FF9F0A"),
    GROUP("group", "Groups", "Shared group spending", "layers", "#34C759"),
}

data class BudgetWizardDraft(
    val uid: String,
    val name: String = "",
    val categoryId: String = "",
    val walletId: String = "",
    val groupId: String = "",
    val groupName: String = "",
    val currency: String = "USD",
    val period: String = "monthly",
    val startDate: String = "",
    val endDate: String = "",
    val recurring: Boolean = false,
    val amount: String = "",
    val notes: String = "",
)

data class BudgetWizardAdvanced(
    val rolloverEnabled: Boolean = false,
    val parentId: String = "",
)

data class BudgetWizardState(
    val step: Int = 1,
    /** 0 = initial/instant, 1 = forward, -1 = back. */
    val direction: Int = 0,
    val scope: BudgetWizardScope? = null,
    val categoryQuery: String = "",
    val selectedCategoryIds: List<String> = emptyList(),
    val categoryDrafts: Map<String, BudgetWizardDraft> = emptyMap(),
    val singleDraft: BudgetWizardDraft? = null,
    val budgets: List<BudgetWizardDraft> = emptyList(),
    val activeBudgetUid: String? = null,
    val advanced: BudgetWizardAdvanced = BudgetWizardAdvanced(),
    val error: String? = null,
    val isSubmitting: Boolean = false,
)

val BUDGET_WIZARD_STEP_TITLES = listOf("Scope", "Target", "Budget setup", "Review & save")

fun addIsoDays(iso: String, days: Long): String =
    runCatching { LocalDate.parse(iso).plusDays(days).toString() }.getOrDefault(iso)

fun newWizardDraft(
    uid: String,
    today: String,
    defaultCurrency: String,
    name: String = "",
    categoryId: String = "",
    walletId: String = "",
    groupId: String = "",
    groupName: String = "",
    currency: String = defaultCurrency,
): BudgetWizardDraft = BudgetWizardDraft(
    uid = uid,
    name = name,
    categoryId = categoryId,
    walletId = walletId,
    groupId = groupId,
    groupName = groupName,
    currency = currency.ifBlank { "USD" },
    period = "monthly",
    startDate = today,
    endDate = addIsoDays(today, 30),
)

fun newBudgetWizardState(): BudgetWizardState = BudgetWizardState()

fun wizardInitScope(
    state: BudgetWizardState,
    scope: BudgetWizardScope,
    today: String,
    defaultCurrency: String,
): BudgetWizardState {
    val base = state.copy(
        step = 2,
        direction = 1,
        scope = scope,
        error = null,
        budgets = emptyList(),
        activeBudgetUid = null,
    )
    return if (scope == BudgetWizardScope.CATEGORIES) {
        base.copy(
            categoryQuery = "",
            selectedCategoryIds = emptyList(),
            categoryDrafts = emptyMap(),
            singleDraft = null,
        )
    } else {
        base.copy(
            singleDraft = newWizardDraft(
                uid = "single",
                today = today,
                defaultCurrency = defaultCurrency,
                currency = defaultCurrency,
            ),
        )
    }
}

fun updateWizardCategoryToggle(
    state: BudgetWizardState,
    category: CategoryRow,
    today: String,
    defaultCurrency: String,
): BudgetWizardState {
    val selected = state.selectedCategoryIds.toMutableList()
    val drafts = state.categoryDrafts.toMutableMap()
    if (category.id in selected) {
        selected.remove(category.id)
    } else {
        selected.add(category.id)
        if (!drafts.containsKey(category.id)) {
            drafts[category.id] = newWizardDraft(
                uid = category.id,
                today = today,
                defaultCurrency = defaultCurrency,
                name = category.name,
                categoryId = category.id,
                currency = defaultCurrency,
            )
        }
    }
    return state.copy(
        selectedCategoryIds = selected,
        categoryDrafts = drafts,
        error = null,
    )
}

fun applyWizardWalletSelection(state: BudgetWizardState, wallet: Account): BudgetWizardState {
    val draft = state.singleDraft ?: return state
    return state.copy(
        singleDraft = draft.copy(
            walletId = wallet.id,
            currency = wallet.currency,
        ),
        error = null,
    )
}

fun applyWizardGroupSelection(state: BudgetWizardState, group: GroupSummary): BudgetWizardState {
    val draft = state.singleDraft ?: return state
    return state.copy(
        singleDraft = draft.copy(
            groupId = group.id,
            groupName = group.name,
            currency = group.currency,
        ),
        error = null,
    )
}

fun wizardValidateDraft(draft: BudgetWizardDraft?, scope: BudgetWizardScope?): String? {
    if (draft == null) return "Budget details are missing."
    if (scope != BudgetWizardScope.CATEGORIES && draft.name.trim().isEmpty()) return "Give your budget a name."
    val amount = draft.amount.trim().toDoubleOrNull()
    if (draft.amount.isBlank() || amount == null || amount <= 0.0) return "Amount must be greater than zero."
    if (draft.period == "custom") {
        if (draft.startDate.isBlank() || draft.endDate.isBlank()) return "Choose both start and end dates."
        if (draft.endDate < draft.startDate) return "End date must be after start date."
    }
    return null
}

fun wizardDraftComplete(draft: BudgetWizardDraft, scope: BudgetWizardScope?): Boolean =
    wizardValidateDraft(draft, scope) == null

fun wizardNextState(state: BudgetWizardState): BudgetWizardState {
    val scope = state.scope ?: return state
    return when (state.step) {
        2 -> {
            if (scope == BudgetWizardScope.CATEGORIES) {
                if (state.selectedCategoryIds.isEmpty()) {
                    return state.copy(error = "Select at least one category.")
                }
                val budgets = state.selectedCategoryIds.mapNotNull { state.categoryDrafts[it] }
                state.copy(
                    budgets = budgets,
                    activeBudgetUid = budgets.firstOrNull()?.uid,
                    step = 3,
                    direction = 1,
                    error = null,
                )
            } else {
                val draft = state.singleDraft ?: return state.copy(error = "Budget details are missing.")
                if (scope == BudgetWizardScope.WALLET && draft.walletId.isBlank()) {
                    return state.copy(error = "Choose a wallet.")
                }
                if (scope == BudgetWizardScope.GROUP && draft.groupId.isBlank()) {
                    return state.copy(error = "Choose a group.")
                }
                if (draft.name.trim().isEmpty()) {
                    return state.copy(error = "Give your budget a name.")
                }
                state.copy(
                    budgets = listOf(draft),
                    activeBudgetUid = draft.uid,
                    step = 3,
                    direction = 1,
                    error = null,
                )
            }
        }
        3 -> {
            val failed = state.budgets.firstOrNull { wizardValidateDraft(it, scope) != null }
            if (failed != null) {
                state.copy(
                    activeBudgetUid = failed.uid,
                    error = wizardValidateDraft(failed, scope),
                    direction = 0,
                )
            } else {
                state.copy(
                    step = 4,
                    direction = 1,
                    error = null,
                )
            }
        }
        else -> state
    }
}

fun wizardBackState(state: BudgetWizardState): BudgetWizardState =
    if (state.step <= 1) state
    else state.copy(step = state.step - 1, direction = -1, error = null)

fun wizardJumpState(state: BudgetWizardState, target: Int): BudgetWizardState =
    if (target in 1 until state.step) {
        state.copy(step = target, direction = -1, error = null)
    } else state

fun wizardSetActiveState(state: BudgetWizardState, uid: String): BudgetWizardState =
    if (state.budgets.any { it.uid == uid }) state.copy(activeBudgetUid = uid, error = null) else state

fun wizardActiveDraft(state: BudgetWizardState): BudgetWizardDraft? =
    state.budgets.firstOrNull { it.uid == state.activeBudgetUid } ?: state.budgets.firstOrNull()

fun wizardUpdateActiveDraft(
    state: BudgetWizardState,
    transform: (BudgetWizardDraft) -> BudgetWizardDraft,
): BudgetWizardState {
    val active = wizardActiveDraft(state) ?: return state
    val updated = transform(active)
    val budgets = state.budgets.map { if (it.uid == active.uid) updated else it }
    val drafts = if (state.scope == BudgetWizardScope.CATEGORIES && active.categoryId.isNotBlank()) {
        state.categoryDrafts + (active.categoryId to updated)
    } else state.categoryDrafts
    val single = if (state.scope != BudgetWizardScope.CATEGORIES && state.singleDraft?.uid == active.uid) updated else state.singleDraft
    return state.copy(budgets = budgets, categoryDrafts = drafts, singleDraft = single, error = null)
}

fun wizardUpdateSingleDraft(
    state: BudgetWizardState,
    transform: (BudgetWizardDraft) -> BudgetWizardDraft,
): BudgetWizardState {
    val draft = state.singleDraft ?: return state
    return state.copy(singleDraft = transform(draft), error = null)
}

fun updateWizardPeriod(state: BudgetWizardState, period: String, today: String): BudgetWizardState =
    wizardUpdateActiveDraft(state) { draft ->
        if (period == "custom") {
            draft.copy(
                period = period,
                recurring = false,
                startDate = draft.startDate.ifBlank { today },
                endDate = draft.endDate.ifBlank { addIsoDays(today, 30) },
            )
        } else {
            draft.copy(period = period)
        }
    }

fun wizardBudgetInputs(
    state: BudgetWizardState,
    categoryNames: Map<String, String> = emptyMap(),
): List<BudgetInput> {
    val scope = state.scope ?: return emptyList()
    return state.budgets.map { draft ->
        val amount = draft.amount.trim().toDoubleOrNull() ?: 0.0
        val isCustom = draft.period == "custom"
        val fallbackName = if (scope == BudgetWizardScope.CATEGORIES) {
            categoryNames[draft.categoryId] ?: draft.name.trim().ifBlank { "Budget" }
        } else draft.name.trim().ifBlank { "Budget" }
        val cleanName = draft.name.trim().ifBlank { fallbackName }
        BudgetInput(
            name = cleanName,
            amount = amount,
            currency = draft.currency.trim().uppercase().ifBlank { "USD" },
            period = draft.period,
            startDate = if (isCustom) draft.startDate.takeIf { it.isNotBlank() } else null,
            endDate = if (isCustom) draft.endDate.takeIf { it.isNotBlank() } else null,
            categoryId = if (scope == BudgetWizardScope.CATEGORIES) draft.categoryId.takeIf { it.isNotBlank() } else null,
            parentId = state.advanced.parentId.trim().takeIf { it.isNotBlank() },
            rollover = !isCustom && state.advanced.rolloverEnabled,
            recurring = !isCustom && draft.recurring,
            notes = withBudgetScopeMarkers(
                notes = draft.notes,
                walletId = if (scope == BudgetWizardScope.WALLET) draft.walletId.takeIf { it.isNotBlank() } else null,
                personal = scope == BudgetWizardScope.PERSONAL,
                groupId = if (scope == BudgetWizardScope.GROUP) draft.groupId.takeIf { it.isNotBlank() } else null,
                groupName = if (scope == BudgetWizardScope.GROUP) draft.groupName.takeIf { it.isNotBlank() } else null,
            ),
        )
    }
}

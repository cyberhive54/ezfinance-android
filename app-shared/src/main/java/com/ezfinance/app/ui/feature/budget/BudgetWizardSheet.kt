package com.ezfinance.app.ui.feature.budget

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.ui.common.AppleDatePickerDialog
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.BankIcon
import com.ezfinance.app.ui.common.CurrencySearchBottomSheet
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.PlanningDropdownField
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.motionSpec
import com.ezfinance.app.ui.common.planningCurrencyLabel
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.ui.feature.plan.PlanPillRow
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch

@Composable
internal fun BudgetWizardDrawer(
    uiState: BudgetUiState,
    viewModel: BudgetViewModel,
) {
    val wizard = uiState.wizard ?: return
    val reduceMotion = LocalReduceMotion.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val prefs = LocalFormatPreferences.current
    var showCurrencyPicker by remember { mutableStateOf(false) }
    var pickingDateFor by remember { mutableStateOf<String?>(null) }
    var showParentPicker by remember { mutableStateOf(false) }

    val titles = BUDGET_WIZARD_STEP_TITLES
    val scrollState = rememberScrollState()
    LaunchedEffect(wizard.step) { scrollState.scrollTo(0) }
    val subtitle = if (wizard.step == 1) {
        "Step 1 of 4 · Choose what to budget for"
    } else {
        "Step ${wizard.step} of 4 · ${titles.getOrElse(wizard.step - 1) { titles.last() }}"
    }

    // Step transition animation (forward slides from right, back from left).
    val stepAppear = remember(wizard.step) { Animatable(if (reduceMotion || wizard.direction == 0) 1f else 0f) }
    LaunchedEffect(wizard.step) {
        if (reduceMotion || wizard.direction == 0) {
            stepAppear.snapTo(1f)
        } else {
            stepAppear.snapTo(0f)
            stepAppear.animateTo(1f, animationSpec = tween(280))
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleSheetHeader(
            title = "New budget",
            subtitle = subtitle,
            onClose = viewModel::closeDrawer,
        )

        BudgetWizardStepper(
            step = wizard.step,
            onJump = viewModel::wizardJumpTo,
        )

        Box(
            Modifier.graphicsLayer {
                val t = stepAppear.value
                alpha = t.coerceIn(0f, 1f)
                translationX = (1f - t) * wizard.direction.toFloat() * 14.dp.toPx()
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (wizard.step) {
                    1 -> WizardStepScope(onSelect = viewModel::wizardSelectScope)
                    2 -> WizardStepTarget(
                        wizard = wizard,
                        state = uiState,
                        viewModel = viewModel,
                        onOpenCurrency = { showCurrencyPicker = true },
                    )
                    3 -> WizardStepSetup(
                        wizard = wizard,
                        state = uiState,
                        viewModel = viewModel,
                        onOpenCurrency = { showCurrencyPicker = true },
                        onPickDate = { pickingDateFor = it },
                    )
                    else -> WizardStepReview(
                        wizard = wizard,
                        state = uiState,
                        viewModel = viewModel,
                        onOpenParentPicker = { showParentPicker = true },
                    )
                }
            }
        }
    }

    if (showCurrencyPicker) {
        val wizardState = uiState.wizard ?: return
        val active = wizardActiveDraft(wizardState)
        CurrencySearchBottomSheet(
            selected = active?.currency ?: uiState.currency,
            defaultCurrency = uiState.defaultCurrency,
            onDismiss = { showCurrencyPicker = false },
            onSelect = { code ->
                if (wizardState.step == 2) {
                    viewModel.wizardUpdateSingleDraftCurrency(code)
                } else {
                    viewModel.wizardOnCurrency(code)
                }
                showCurrencyPicker = false
            },
        )
    }

    if (showParentPicker) {
        val parents = uiState.snapshot?.active?.map { it.budget }.orEmpty()
        val current = uiState.wizard ?: return
        ParentBudgetPickerSheet(
            budgets = parents,
            selectedId = current.advanced.parentId,
            onDismiss = { showParentPicker = false },
            onSelect = { id ->
                viewModel.wizardSetParentId(id.orEmpty())
                showParentPicker = false
            },
        )
    }

    pickingDateFor?.let { target ->
        val current = uiState.wizard ?: return
        val active = wizardActiveDraft(current)
        AppleDatePickerDialog(
            initialDateIso = if (target == "start") active?.startDate.orEmpty() else active?.endDate.orEmpty(),
            onDismiss = { pickingDateFor = null },
            onConfirm = { picked ->
                if (target == "start") viewModel.wizardOnStartDate(picked) else viewModel.wizardOnEndDate(picked)
                pickingDateFor = null
            },
        )
    }
}

/** Keeps a focused wizard field visible above the IME inside the scrollable sheet. */
@Composable
private fun Modifier.bringIntoViewOnFocus(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    return this
        .bringIntoViewRequester(requester)
        .onFocusChanged { state ->
            if (state.hasFocus) {
                scope.launch { requester.bringIntoView() }
            }
        }
}

@Composable
private fun BudgetWizardStepper(
    step: Int,
    onJump: (Int) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val reduceMotion = LocalReduceMotion.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag("budget_wizard_stepper"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        (1..4).forEach { n ->
            val complete = n < step
            val active = n == step
            val nodeBackground by animateColorAsState(
                targetValue = when {
                    complete -> colors.accent
                    active -> colors.accentSoft.copy(alpha = 0.75f)
                    else -> scheme.surface
                },
                animationSpec = motionSpec(reduceMotion),
                label = "wizard-step-bg-$n",
            )
            val nodeBorder by animateColorAsState(
                targetValue = if (complete || active) colors.accent else scheme.outlineVariant.copy(alpha = 0.85f),
                animationSpec = motionSpec(reduceMotion),
                label = "wizard-step-border-$n",
            )
            val connectorColor by animateColorAsState(
                targetValue = if (complete) colors.accent else scheme.outlineVariant.copy(alpha = 0.7f),
                animationSpec = motionSpec(reduceMotion),
                label = "wizard-step-line-$n",
            )
            Row(
                Modifier.then(if (n == 4) Modifier else Modifier.weight(1f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (active) colors.accent.copy(alpha = 0.14f) else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    val node: @Composable () -> Unit = {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(nodeBackground)
                                .border(
                                    width = 1.5.dp,
                                    color = nodeBorder,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (complete) {
                                Icon(
                                    SharedIcons.Check,
                                    contentDescription = "Completed step $n",
                                    tint = scheme.onPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            } else {
                                Text(
                                    n.toString(),
                                    fontSize = 12.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) colors.accentStrong else scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (complete) {
                        Pressable(
                            onClick = { onJump(n) },
                            modifier = Modifier.testTag("budget_wizard_step_$n"),
                        ) { node() }
                    } else {
                        Box(Modifier.testTag("budget_wizard_step_$n")) { node() }
                    }
                }
                if (n < 4) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(2.dp)
                            .padding(horizontal = 3.dp)
                            .clip(Capsule())
                            .background(connectorColor),
                    )
                }
            }
        }
    }
}

@Composable
private fun WizardStepScope(onSelect: (BudgetWizardScope) -> Unit) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BudgetWizardScope.entries.chunked(2).forEach { rowScopes ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowScopes.forEach { scope ->
                    val tint = resolvePlanningColor(scope.color, colors.accent)
                    val icon = when (scope) {
                        BudgetWizardScope.PERSONAL -> Icons.Filled.Favorite
                        else -> planningIconForKey(scope.iconKey)
                    }
                    Pressable(
                        onClick = { onSelect(scope) },
                        modifier = Modifier.weight(1f).testTag("budget_wizard_scope_${scope.key}"),
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 128.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(scheme.surface)
                                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            AppleIconBadge(
                                icon = icon,
                                tint = tint,
                                containerColor = tint.copy(alpha = 0.14f),
                                size = 40.dp,
                                iconSize = 20.dp,
                                cornerRadius = 13.dp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                scope.label,
                                fontSize = 15.sp,
                                lineHeight = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                            Text(
                                scope.sub,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardInfoCard(
    tint: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    val scheme = MaterialTheme.colorScheme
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
            Text(title, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            Text(subtitle, fontSize = 12.sp, lineHeight = 17.sp, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WizardChoiceRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Pressable(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .background(if (selected) colors.accentSoft.copy(alpha = 0.55f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.accentSoft else scheme.surface)
                    .border(
                        width = 1.5.dp,
                        color = if (selected) colors.accent else scheme.outlineVariant.copy(alpha = 0.85f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        SharedIcons.Check,
                        contentDescription = "Selected",
                        tint = colors.accentStrong,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            if (leadingIcon != null) leadingIcon()
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun WizardStepTarget(
    wizard: BudgetWizardState,
    state: BudgetUiState,
    viewModel: BudgetViewModel,
    onOpenCurrency: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val scope = wizard.scope ?: return
    when (scope) {
        BudgetWizardScope.CATEGORIES -> {
            val needle = wizard.categoryQuery.trim().lowercase()
            val filtered = state.categories.filter { needle.isBlank() || it.name.lowercase().contains(needle) }
            val count = wizard.selectedCategoryIds.size
            EZField(
                label = "Search categories",
                value = wizard.categoryQuery,
                onValueChange = viewModel::wizardSetCategoryQuery,
                placeholder = "Search categories…",
                modifier = Modifier.testTag("budget_wizard_category_search").bringIntoViewOnFocus(),
            )
            Text(
                if (count > 0) "$count selected · each gets its own budget, amount and timing"
                else "Select one or more categories · each creates a separate budget",
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            if (filtered.isEmpty()) {
                AppleGroupedCard {
                    Text(
                        if (wizard.categoryQuery.isBlank()) "No expense categories yet."
                        else "No categories match \"${wizard.categoryQuery}\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            } else {
                AppleGroupedList {
                    filtered.forEachIndexed { index, cat ->
                        if (index > 0) AppleHairlineDivider(startInset = 84.dp)
                        val selected = cat.id in wizard.selectedCategoryIds
                        WizardChoiceRow(
                            selected = selected,
                            title = cat.name,
                            subtitle = "Separate budget for this category",
                            onClick = { viewModel.wizardToggleCategory(cat) },
                            testTag = "budget_wizard_category_${cat.id}",
                            leadingIcon = {
                                val tint = resolvePlanningColor(cat.color, colors.accent)
                                AppleIconBadge(
                                    icon = budgetCategoryIcon(cat),
                                    tint = tint,
                                    containerColor = tint.copy(alpha = 0.14f),
                                )
                            },
                        )
                    }
                }
            }
            WizardError(wizard.error)
            WizardFooter(
                onBack = viewModel::wizardBack,
                onPrimary = viewModel::wizardNext,
                primaryLabel = "Continue",
            )
        }
        BudgetWizardScope.PERSONAL -> {
            val draft = wizard.singleDraft ?: return
            WizardInfoCard(
                tint = colors.accent,
                icon = Icons.Filled.Favorite,
                title = "Personal budget",
                subtitle = "Covers your personal expenses and split expenses.",
            )
            EZField(
                label = "Budget name",
                value = draft.name,
                onValueChange = viewModel::wizardUpdateSingleName,
                placeholder = "give it a name",
                modifier = Modifier.testTag("budget_wizard_name_input").bringIntoViewOnFocus(),
            )
            WizardError(wizard.error)
            WizardFooter(
                onBack = viewModel::wizardBack,
                onPrimary = viewModel::wizardNext,
                primaryLabel = "Continue",
            )
        }
        BudgetWizardScope.WALLET -> {
            val draft = wizard.singleDraft ?: return
            val prefs = LocalFormatPreferences.current
            Text(
                "Choose a wallet",
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            val wallets = state.wallets.filter { it.isActive }
            if (wallets.isEmpty()) {
                AppleGroupedCard {
                    Text("Create an active wallet first.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            } else {
                AppleGroupedList {
                    wallets.forEachIndexed { index, wallet ->
                        if (index > 0) AppleHairlineDivider(startInset = 76.dp)
                        WizardChoiceRow(
                            selected = draft.walletId == wallet.id,
                            title = wallet.name,
                            subtitle = "${wallet.currency} · ${money(wallet.currency, wallet.balance, prefs)}",
                            onClick = { viewModel.wizardSelectWallet(wallet) },
                            testTag = "budget_wizard_wallet_${wallet.id}",
                            leadingIcon = {
                                val tint = if (wallet.type == "cash") Color(0xFF34C759) else Color(0xFF0A84FF)
                                AppleIconBadge(
                                    icon = if (wallet.type == "cash") WalletIcon else BankIcon,
                                    tint = tint,
                                    containerColor = tint.copy(alpha = 0.14f),
                                )
                            },
                        )
                    }
                }
            }
            EZField(
                label = "Budget name",
                value = draft.name,
                onValueChange = viewModel::wizardUpdateSingleName,
                placeholder = "give it a name",
                modifier = Modifier.testTag("budget_wizard_name_input").bringIntoViewOnFocus(),
            )
            WizardError(wizard.error)
            WizardFooter(
                onBack = viewModel::wizardBack,
                onPrimary = viewModel::wizardNext,
                primaryLabel = "Continue",
            )
        }
        BudgetWizardScope.GROUP -> {
            val draft = wizard.singleDraft ?: return
            Text(
                "Choose a group",
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            if (state.groups.isEmpty()) {
                AppleGroupedCard {
                    Text(
                        "No groups available yet. Create a group in Splits to budget for shared spending.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            } else {
                AppleGroupedList {
                    state.groups.forEachIndexed { index, group ->
                        if (index > 0) AppleHairlineDivider(startInset = 76.dp)
                        WizardChoiceRow(
                            selected = draft.groupId == group.id,
                            title = group.name,
                            subtitle = "${group.groupType} · ${group.currency}",
                            onClick = { viewModel.wizardSelectGroup(group) },
                            testTag = "budget_wizard_group_${group.id}",
                            leadingIcon = {
                                val tint = resolvePlanningColor(group.color, Color(0xFF34C759))
                                AppleIconBadge(
                                    icon = planningIconForKey(group.icon),
                                    tint = tint,
                                    containerColor = tint.copy(alpha = 0.14f),
                                )
                            },
                        )
                    }
                }
            }
            EZField(
                label = "Budget name",
                value = draft.name,
                onValueChange = viewModel::wizardUpdateSingleName,
                placeholder = "give it a name",
                modifier = Modifier.testTag("budget_wizard_name_input").bringIntoViewOnFocus(),
            )
            WizardError(wizard.error)
            WizardFooter(
                onBack = viewModel::wizardBack,
                onPrimary = viewModel::wizardNext,
                primaryLabel = "Continue",
            )
        }
    }
}

@Composable
private fun WizardStepSetup(
    wizard: BudgetWizardState,
    state: BudgetUiState,
    viewModel: BudgetViewModel,
    onOpenCurrency: () -> Unit,
    onPickDate: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val prefs = LocalFormatPreferences.current
    val scope = wizard.scope ?: return
    val active = wizardActiveDraft(wizard) ?: return
    val isMultiCategory = scope == BudgetWizardScope.CATEGORIES && wizard.budgets.size > 1
    val lockedCurrency = scope == BudgetWizardScope.WALLET || scope == BudgetWizardScope.GROUP
    val wallet = state.wallets.firstOrNull { it.id == active.walletId }
    val group = state.groups.firstOrNull { it.id == active.groupId }
    val lockName = when (scope) {
        BudgetWizardScope.WALLET -> wallet?.name
        BudgetWizardScope.GROUP -> group?.name ?: active.groupName.ifBlank { null }
        else -> null
    }

    if (isMultiCategory) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            wizard.budgets.forEach { draft ->
                val category = state.categories.firstOrNull { it.id == draft.categoryId }
                val selected = draft.uid == active.uid
                val done = wizardDraftComplete(draft, scope)
                Pressable(
                    onClick = { viewModel.wizardSetActive(draft.uid) },
                    modifier = Modifier.testTag("budget_wizard_tab_${draft.uid}"),
                ) {
                    Row(
                        Modifier
                            .height(34.dp)
                            .clip(Capsule())
                            .background(if (selected) colors.accent else colors.accentSoft.copy(alpha = 0.55f))
                            .border(1.dp, if (selected) colors.accent else scheme.outlineVariant, Capsule())
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (done) {
                            Icon(
                                SharedIcons.Check,
                                contentDescription = null,
                                tint = if (selected) scheme.onPrimary else colors.accentStrong,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        Text(
                            category?.name ?: draft.name.ifBlank { "Category" },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) scheme.onPrimary else scheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    if (scope == BudgetWizardScope.CATEGORIES) {
        EZField(
            label = "Budget name",
            value = active.name,
            onValueChange = viewModel::wizardOnName,
            placeholder = "Budget name",
            helperText = "Pre-filled from the category — optional override.",
            modifier = Modifier.testTag("budget_wizard_active_name").bringIntoViewOnFocus(),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "Period",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurfaceVariant,
        )
        PlanPillRow(
            options = listOf("weekly", "monthly", "yearly", "custom"),
            selected = active.period,
            onSelect = viewModel::wizardSetPeriod,
            label = { budgetPeriodLabel(it) },
            modifier = Modifier.fillMaxWidth(),
            testTagFor = { "budget_wizard_period_$it" },
        )
    }

    if (active.period == "custom") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlanningDropdownField(
                label = "Start date",
                valueText = active.startDate.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) }.orEmpty(),
                placeholder = "Pick date",
                trailingIcon = Icons.Filled.DateRange,
                onClick = { onPickDate("start") },
                modifier = Modifier.weight(1f),
            )
            PlanningDropdownField(
                label = "End date",
                valueText = active.endDate.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) }.orEmpty(),
                placeholder = "Pick date",
                trailingIcon = Icons.Filled.DateRange,
                onClick = { onPickDate("end") },
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            "Defaults to today → 30 days later. Recurring and rollover are hidden for custom periods.",
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            color = scheme.onSurfaceVariant,
        )
    } else {
        AppleGroupedList {
            AppleListRow(
                title = "Recurring",
                subtitle = "Mark as a repeating budget limit",
                trailing = {
                    Switch(checked = active.recurring, onCheckedChange = viewModel::wizardOnRecurring)
                },
            )
        }
    }

    EZField(
        label = "Limit amount",
        value = active.amount,
        onValueChange = viewModel::wizardOnAmount,
        placeholder = "0.00",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.testTag("budget_wizard_amount_input").bringIntoViewOnFocus(),
    )

    PlanningDropdownField(
        label = "Currency",
        valueText = planningCurrencyLabel(active.currency, prefs.numberLocale),
        enabled = !lockedCurrency,
        helperText = if (lockedCurrency && lockName != null) {
            "Locked to $lockName's ${active.currency} currency."
        } else null,
        onClick = onOpenCurrency,
        modifier = Modifier.testTag("budget_wizard_currency_picker"),
    )

    EZField(
        label = "Notes (optional)",
        value = active.notes,
        onValueChange = viewModel::wizardOnNotes,
        placeholder = "Add a note or reminder.",
        singleLine = false,
        modifier = Modifier.testTag("budget_wizard_notes_input").bringIntoViewOnFocus(),
    )

    WizardError(wizard.error)
    WizardFooter(
        onBack = viewModel::wizardBack,
        onPrimary = viewModel::wizardNext,
        primaryLabel = "Continue",
    )
}

@Composable
private fun WizardStepReview(
    wizard: BudgetWizardState,
    state: BudgetUiState,
    viewModel: BudgetViewModel,
    onOpenParentPicker: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val prefs = LocalFormatPreferences.current
    val scope = wizard.scope ?: return
    val allCustom = wizard.budgets.isNotEmpty() && wizard.budgets.all { it.period == "custom" }
    val hasMixedCustom = scope == BudgetWizardScope.CATEGORIES && wizard.budgets.any { it.period == "custom" } && !allCustom
    val parents = state.snapshot?.active?.map { it.budget }.orEmpty()
    val selectedParent = parents.firstOrNull { it.id == wizard.advanced.parentId }

    Text(
        if (wizard.budgets.size > 1) "${wizard.budgets.size} separate budgets will be created" else "Review your budget",
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.SemiBold,
        color = scheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 2.dp),
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        wizard.budgets.forEach { draft ->
            val category = if (scope == BudgetWizardScope.CATEGORIES) state.categories.firstOrNull { it.id == draft.categoryId } else null
            val visual = when (scope) {
                BudgetWizardScope.CATEGORIES -> budgetCategoryIcon(category) to resolvePlanningColor(category?.color, Color(0xFF0A84FF))
                BudgetWizardScope.WALLET -> WalletIcon to Color(0xFFFF9F0A)
                BudgetWizardScope.GROUP -> planningIconForKey("layers") to Color(0xFF34C759)
                BudgetWizardScope.PERSONAL -> Icons.Filled.Favorite to colors.accent
            }
            val scopeText = when (scope) {
                BudgetWizardScope.CATEGORIES -> category?.name ?: "Category"
                BudgetWizardScope.PERSONAL -> "Personal & split expenses"
                BudgetWizardScope.WALLET -> "Wallet: ${state.wallets.firstOrNull { it.id == draft.walletId }?.name ?: "Wallet"}"
                BudgetWizardScope.GROUP -> "Group: ${state.groups.firstOrNull { it.id == draft.groupId }?.name ?: draft.groupName.ifBlank { "Group" }}"
            }
            val timingText = if (draft.period == "custom") {
                "${formatDateIso(draft.startDate, prefs)} – ${formatDateIso(draft.endDate, prefs)}"
            } else {
                budgetPeriodLabel(draft.period) + if (draft.recurring) " · Recurring" else ""
            }
            val displayName = draft.name.trim().ifBlank { category?.name ?: "Budget" }
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.surface)
                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("budget_wizard_review_${draft.uid}"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AppleIconBadge(
                        icon = visual.first,
                        tint = visual.second,
                        containerColor = visual.second.copy(alpha = 0.14f),
                        size = 36.dp,
                        iconSize = 18.dp,
                        cornerRadius = 11.dp,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            displayName,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "$scopeText · $timingText",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        money(draft.currency, draft.amount.trim().toDoubleOrNull() ?: 0.0, prefs),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                    )
                }
                if (draft.notes.isNotBlank()) {
                    Text(
                        draft.notes,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "Advanced options",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurfaceVariant,
        )
        AppleGroupedList {
            if (!allCustom) {
                AppleListRow(
                    title = "Rollover unused balance",
                    subtitle = "Carry remaining funds into the next period" +
                        if (hasMixedCustom) " (non-custom budgets only)" else "",
                    trailing = {
                        Switch(
                            checked = wizard.advanced.rolloverEnabled,
                            onCheckedChange = viewModel::wizardSetRollover,
                        )
                    },
                )
                AppleHairlineDivider(startInset = 16.dp)
            }
            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                PlanningDropdownField(
                    label = "Parent budget (optional)",
                    valueText = selectedParent?.name ?: "None",
                    placeholder = "None",
                    onClick = onOpenParentPicker,
                )
            }
        }
        if (allCustom) {
            Text(
                "Rollover is hidden because all budgets use a custom period.",
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = scheme.onSurfaceVariant,
            )
        }
    }

    WizardError(wizard.error)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppleSecondaryButton(
            text = "Back",
            onClick = viewModel::wizardBack,
            enabled = !wizard.isSubmitting,
            modifier = Modifier.weight(1f).testTag("budget_wizard_back"),
        )
        EZButton(
            text = when {
                wizard.isSubmitting -> "Creating…"
                wizard.budgets.size > 1 -> "Create ${wizard.budgets.size} budgets"
                else -> "Create budget"
            },
            onClick = viewModel::wizardCreate,
            enabled = !wizard.isSubmitting,
            modifier = Modifier.weight(1f).testTag("budget_wizard_create"),
        )
    }
}

@Composable
private fun WizardError(error: String?) {
    if (error.isNullOrBlank()) return
    Text(
        error,
        style = MaterialTheme.typography.labelMedium,
        color = LocalAppColors.current.destructive,
        modifier = Modifier.padding(horizontal = 2.dp).testTag("budget_wizard_error"),
    )
}

@Composable
private fun WizardFooter(
    onBack: () -> Unit,
    onPrimary: () -> Unit,
    primaryLabel: String,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppleSecondaryButton(
            text = "Back",
            onClick = onBack,
            modifier = Modifier.weight(1f).testTag("budget_wizard_back"),
        )
        EZButton(
            text = primaryLabel,
            onClick = onPrimary,
            modifier = Modifier.weight(1f).testTag("budget_wizard_next"),
        )
    }
}

package com.ezfinance.app.ui.feature.accounts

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.WalletDeleteMode
import com.ezfinance.app.ui.common.AppleDestructiveButton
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
import com.ezfinance.app.ui.common.ArrowInIcon
import com.ezfinance.app.ui.common.ArrowOutIcon
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.GlassDialog
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.feature.pro.CapReadOnlyNotice
import com.ezfinance.app.ui.theme.LocalAppColors
import java.util.Currency
import java.util.Locale
import kotlin.math.abs

internal val WALLET_TYPES = listOf("savings", "checking", "cash", "credit", "investment", "other")

internal fun walletTypeLabel(type: String): String = when (type.lowercase()) {
    "checking" -> "Checking"
    "savings" -> "Savings"
    "cash" -> "Cash"
    "credit", "credit_card" -> "Credit card"
    "investment" -> "Investment"
    else -> type.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

private fun currencyDisplayLabel(code: String, numberLocale: String): String {
    val clean = code.trim().uppercase()
    val name = runCatching {
        Currency.getInstance(clean).getDisplayName(Locale.forLanguageTag(numberLocale))
    }.getOrDefault(clean)
    return if (name.equals(clean, ignoreCase = true)) clean else "$clean — $name"
}

@Composable
internal fun WalletDetailSheet(
    wallet: Account,
    metrics: WalletMetrics,
    isReadOnly: Boolean = false,
    onEdit: () -> Unit,
    onSetBudget: () -> Unit,
    onTransfer: (() -> Unit)? = null,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AppleSheetHeader(
            title = wallet.name,
            subtitle = buildString {
                append("${walletTypeLabel(wallet.type)} · ${wallet.currency}")
                wallet.last4?.let { append(" · ··$it") }
                if (wallet.isDefaultCash) append(" · Default Cash")
                if (!wallet.isActive) append(" · Archived")
            },
            onClose = onClose,
        )

        if (isReadOnly) {
            CapReadOnlyNotice(modifier = Modifier.testTag("wallet_read_only_notice"))
        }

        AppleHeroCard(accentColor = if (wallet.balance < 0) colors.destructive else colors.accent) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Current balance",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (wallet.isDefaultCash) {
                        AppleStatusPill(
                            text = "Default Cash",
                            color = colors.accentStrong,
                            backgroundColor = colors.accentSoft,
                        )
                    }
                    AppleStatusPill(text = wallet.currency)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                money(wallet.currency, wallet.balance, prefs),
                style = MaterialTheme.typography.headlineMedium.merge(AppleTnumStyle),
                fontWeight = FontWeight.Bold,
                color = if (wallet.balance < 0) colors.destructive else scheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricMiniCard(
                    label = "Month income",
                    amount = "+${money(wallet.currency, metrics.monthlyIncome, prefs)}",
                    tint = colors.success,
                    modifier = Modifier.weight(1f),
                )
                MetricMiniCard(
                    label = "Month expense",
                    amount = "−${money(wallet.currency, metrics.monthlyExpense, prefs)}",
                    tint = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        metrics.monthlyBudget?.let { budgetItem ->
            WalletBudgetCard(
                budgetItem = budgetItem,
                onEditBudget = onSetBudget,
            )
        }

        AppleSectionHeader(
            title = "Recent transactions",
            trailingLabel = if (metrics.linkedTransactionCount > 0) "${metrics.linkedTransactionCount} total" else null,
            onTrailingClick = null,
        )
        if (metrics.recentTransactions.isEmpty()) {
            AppleGroupedCard {
                Text(
                    "No transactions recorded for this wallet yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        } else {
            AppleGroupedList {
                metrics.recentTransactions.forEachIndexed { index, tx ->
                    if (index > 0) AppleHairlineDivider()
                    RecentTransactionRow(tx = tx)
                }
            }
        }

        if (!wallet.isActive) {
            EZButton(
                text = "Restore wallet",
                onClick = onRestore,
                modifier = Modifier.testTag("wallet_detail_restore_btn"),
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSecondaryButton(
                text = "Edit",
                enabled = !isReadOnly,
                onClick = onEdit,
                modifier = Modifier
                    .weight(1f)
                    .testTag("wallet_detail_edit_btn"),
            )
            EZButton(
                text = if (metrics.monthlyBudget != null) "Edit Budget" else "Set Budget",
                onClick = onSetBudget,
                modifier = Modifier
                    .weight(1f)
                    .testTag("wallet_detail_set_budget_btn"),
            )
        }
        if (wallet.isActive && onTransfer != null) {
            AppleSecondaryButton(
                text = "Transfer from ${wallet.name}",
                onClick = onTransfer,
                modifier = Modifier.testTag("wallet_detail_transfer_btn"),
            )
        }
        if (!wallet.isDefaultCash) {
            AppleDestructiveButton(
                text = "Delete wallet",
                onClick = onDelete,
                outlined = true,
                modifier = Modifier.testTag("wallet_detail_delete_btn"),
            )
        } else {
            Text(
                text = "Default Cash wallet is system-protected and cannot be deleted. You can edit its name or balance anytime.",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.testTag("wallet_detail_default_cash_note"),
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun MetricMiniCard(
    label: String,
    amount: String,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            amount,
            style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WalletBudgetCard(
    budgetItem: BudgetItem,
    onEditBudget: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme
    val over = budgetItem.spent > budgetItem.budget.amount
    val near = !over && budgetItem.percent >= 85.0
    val barColor = when {
        over -> colors.destructive
        near -> colors.warning
        else -> colors.accent
    }

    Pressable(
        onClick = onEditBudget,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wallet_detail_budget_card"),
    ) {
        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppleIconBadge(
                    icon = ChartIcon,
                    tint = barColor,
                    containerColor = barColor.copy(alpha = 0.12f),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "Monthly budget",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Text(
                        "${money(budgetItem.budget.currency, budgetItem.spent, prefs)} of ${money(budgetItem.budget.currency, budgetItem.budget.amount, prefs)}",
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        color = scheme.onSurfaceVariant,
                    )
                }
                AppleStatusPill(
                    text = "${budgetItem.percent.toInt()}%",
                    color = barColor,
                    backgroundColor = barColor.copy(alpha = 0.12f),
                )
            }
            Spacer(Modifier.height(10.dp))
            AppleProgressBar(
                fraction = (budgetItem.percent / 100.0).toFloat(),
                color = barColor,
                height = 7.dp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (over) {
                    "Over by ${money(budgetItem.budget.currency, budgetItem.spent - budgetItem.budget.amount, prefs)}"
                } else {
                    "${money(budgetItem.budget.currency, budgetItem.remaining, prefs)} remaining this month"
                },
                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                fontWeight = FontWeight.Medium,
                color = if (over) colors.destructive else scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RecentTransactionRow(tx: TransactionRow) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme
    val isIn = tx.direction == "in"
    val title = tx.description.ifBlank { tx.notes ?: "Transaction" }
    val sign = if (isIn) "+" else "−"

    AppleListRow(
        title = title,
        subtitle = formatDateIso(tx.date, prefs),
        leading = {
            AppleIconBadge(
                icon = if (isIn) ArrowInIcon else ArrowOutIcon,
                tint = if (isIn) colors.success else scheme.onSurfaceVariant,
                containerColor = if (isIn) colors.success.copy(alpha = 0.12f) else scheme.surfaceVariant.copy(alpha = 0.65f),
            )
        },
        trailing = {
            Text(
                "$sign${money(tx.currency, tx.amount, prefs)}",
                style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                fontWeight = FontWeight.SemiBold,
                color = if (isIn) colors.success else scheme.onSurface,
                maxLines = 1,
            )
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SetWalletBudgetSheet(
    wallet: Account,
    state: AccountsUiState,
    onAmountChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    val prefs = LocalFormatPreferences.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = if (state.existingBudgetId != null) "Edit wallet budget" else "Set monthly budget",
                subtitle = "Track monthly spending against a cap for this wallet.",
                onClose = onCancel,
            )

            AppleGroupedCard {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            wallet.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${walletTypeLabel(wallet.type)} · ${wallet.currency}",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        money(wallet.currency, wallet.balance, prefs),
                        style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (wallet.balance < 0) colors.destructive else scheme.onSurface,
                    )
                }
            }

            EZField(
                label = "Monthly budget limit (${wallet.currency})",
                value = state.budgetAmount,
                onValueChange = onAmountChange,
                error = state.budgetError,
                placeholder = "e.g. 15000",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.testTag("wallet_budget_amount_input"),
            )

            AppleGroupedList {
                AppleListRow(
                    title = "Budget period",
                    subtitle = "Wallet budgets always reset monthly",
                    leading = {
                        AppleIconBadge(
                            icon = Icons.Filled.Lock,
                            tint = scheme.onSurfaceVariant,
                            containerColor = scheme.surfaceVariant.copy(alpha = 0.7f),
                        )
                    },
                    trailing = {
                        AppleStatusPill(text = "Monthly")
                    },
                )
            }

            Spacer(Modifier.height(2.dp))
            EZButton(
                text = if (state.isSavingBudget) "Saving…" else "Save",
                onClick = onSave,
                enabled = !state.isSavingBudget,
                modifier = Modifier.testTag("wallet_budget_save_btn"),
            )
            AppleSecondaryButton(
                text = "Cancel",
                onClick = onCancel,
                enabled = !state.isSavingBudget,
                modifier = Modifier.testTag("wallet_budget_cancel_btn"),
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreateEditWalletSheet(
    state: AccountsUiState,
    viewModel: AccountsViewModel,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val prefs = LocalFormatPreferences.current
    var typeExpanded by remember { mutableStateOf(false) }
    var showCurrencyPicker by remember { mutableStateOf(false) }

    val parsedBalance = state.opening.trim().toDoubleOrNull()
    val adjustmentDelta = if (state.isEditMode && parsedBalance != null) {
        parsedBalance - state.editingInitialBalance
    } else {
        0.0
    }

    ModalBottomSheet(
        onDismissRequest = viewModel::closeCreate,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = if (state.isEditMode) "Edit wallet" else "New wallet",
                subtitle = if (state.isEditMode) {
                    "Update wallet details or adjust your current balance."
                } else {
                    "Add a savings, checking, cash, card, or investment wallet."
                },
                onClose = viewModel::closeCreate,
            )

            EZField(
                label = "Wallet name",
                value = state.name,
                onValueChange = viewModel::onNameChange,
                placeholder = "e.g. HDFC Savings",
                error = state.formError?.takeIf { it.contains("Name", ignoreCase = true) },
                modifier = Modifier.testTag("wallet_name_input"),
            )

            // Wallet type dropdown (locked to Cash for default Cash wallet)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Wallet type",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurfaceVariant,
                )
                Box(Modifier.fillMaxWidth()) {
                    Pressable(
                        onClick = { if (!state.isEditingDefaultCash) typeExpanded = true },
                        enabled = !state.isEditingDefaultCash,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wallet_type_dropdown"),
                    ) {
                        DropdownFieldRow(
                            text = walletTypeLabel(state.type),
                            trailingIcon = if (state.isEditingDefaultCash) Icons.Filled.Lock else Icons.Filled.KeyboardArrowDown,
                            enabled = !state.isEditingDefaultCash,
                        )
                    }
                    DropdownMenu(
                        expanded = typeExpanded,
                        onDismissRequest = { typeExpanded = false },
                    ) {
                        WALLET_TYPES.forEach { typeOption ->
                            val selected = state.type.equals(typeOption, ignoreCase = true)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        walletTypeLabel(typeOption),
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                },
                                trailingIcon = if (selected) {
                                    {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = colors.accentStrong,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else null,
                                onClick = {
                                    viewModel.onTypeChange(typeOption)
                                    typeExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            val needsLast4 = com.ezfinance.app.data.repository.requiresLast4ForWalletType(state.type)
            if (!state.isEditingDefaultCash && state.type.lowercase() != "cash") {
                EZField(
                    label = if (needsLast4) "Last 4 digits (Required)" else "Last 4 digits (Optional)",
                    value = state.last4,
                    onValueChange = viewModel::onLast4Change,
                    placeholder = "e.g. 4821",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    error = state.formError?.takeIf { it.contains("4 digits", ignoreCase = true) || it.contains("4 numbers", ignoreCase = true) },
                    modifier = Modifier.testTag("wallet_last4_input"),
                )
            }

            // Searchable Currency dropdown
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Currency",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurfaceVariant,
                )
                Pressable(
                    onClick = { if (!state.isCurrencyLocked) showCurrencyPicker = true },
                    enabled = !state.isCurrencyLocked,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wallet_currency_dropdown"),
                ) {
                    DropdownFieldRow(
                        text = currencyDisplayLabel(state.currency, prefs.numberLocale),
                        trailingIcon = if (state.isCurrencyLocked) Icons.Filled.Lock else Icons.Filled.KeyboardArrowDown,
                        enabled = !state.isCurrencyLocked,
                    )
                }
                if (state.isCurrencyLocked) {
                    Text(
                        "Currency is locked because ${state.editingLinkedCount} " +
                            "${if (state.editingLinkedCount == 1) "transaction is" else "transactions are"} linked to this wallet.",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            EZField(
                label = if (state.isEditMode) "Adjust balance (${state.currency})" else "Opening balance (${state.currency})",
                value = state.opening,
                onValueChange = viewModel::onOpeningChange,
                placeholder = "0.00",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                error = state.formError?.takeIf { it.contains("balance", ignoreCase = true) || it.contains("amount", ignoreCase = true) },
                modifier = Modifier.testTag("wallet_balance_input"),
            )

            if (state.isEditMode && abs(adjustmentDelta) >= 0.005) {
                val isIncomeAdj = adjustmentDelta > 0.0
                val adjFormatted = money(state.currency, abs(adjustmentDelta), prefs)
                Text(
                    if (isIncomeAdj) {
                        "+$adjFormatted balance adjustment will be recorded as income."
                    } else {
                        "−$adjFormatted balance adjustment will be recorded as an expense."
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isIncomeAdj) colors.success else colors.warning,
                )
            }

            state.formError?.let {
                Text(
                    it,
                    color = colors.destructive,
                    style = MaterialTheme.typography.labelMedium,
                )
            }

            Spacer(Modifier.height(4.dp))
            EZButton(
                text = when {
                    state.isSaving -> "Saving…"
                    state.isEditMode -> "Update wallet"
                    else -> "Add wallet"
                },
                onClick = viewModel::saveWallet,
                enabled = !state.isSaving,
                modifier = Modifier.testTag("wallet_form_submit_btn"),
            )
            AppleSecondaryButton(
                text = "Cancel",
                onClick = viewModel::closeCreate,
                enabled = !state.isSaving,
                modifier = Modifier.testTag("wallet_form_cancel_btn"),
            )
            Spacer(Modifier.height(10.dp))
        }
    }

    if (showCurrencyPicker) {
        SearchCurrencyDropdownSheet(
            selected = state.currency.uppercase(),
            defaultCurrency = state.defaultCurrency.uppercase(),
            onDismiss = { showCurrencyPicker = false },
            onSelect = { code ->
                viewModel.onCurrencyChange(code)
                showCurrencyPicker = false
            },
        )
    }
}

@Composable
private fun DropdownFieldRow(
    text: String,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) scheme.surfaceVariant.copy(alpha = 0.2f) else scheme.surfaceVariant.copy(alpha = 0.14f))
            .border(
                1.dp,
                if (enabled) scheme.outlineVariant.copy(alpha = 0.65f) else scheme.outlineVariant.copy(alpha = 0.35f),
                RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = trailingIcon,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchCurrencyDropdownSheet(
    selected: String,
    defaultCurrency: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    var query by remember { mutableStateOf("") }

    val allCurrencies = remember(prefs.numberLocale, defaultCurrency) {
        val popularOrder = listOf(defaultCurrency, "INR", "USD", "EUR", "GBP", "AED", "SGD", "CAD", "AUD", "JPY")
            .distinct()
        Currency.getAvailableCurrencies()
            .map { it.currencyCode }
            .distinct()
            .sortedWith(
                compareBy<String>(
                    { code ->
                        val idx = popularOrder.indexOf(code)
                        if (idx >= 0) idx else Int.MAX_VALUE
                    },
                    { it },
                ),
            )
    }

    val filtered = remember(query, allCurrencies, prefs.numberLocale) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            allCurrencies
        } else {
            allCurrencies.filter { code ->
                code.lowercase().contains(needle) ||
                    currencyDisplayLabel(code, prefs.numberLocale).lowercase().contains(needle)
            }
        }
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
            AppleSheetHeader(title = "Choose currency", onClose = onDismiss)
            EZField(
                label = "Search",
                value = query,
                onValueChange = { query = it },
                placeholder = "Type code or currency name (e.g. INR, Dollar)…",
                modifier = Modifier.testTag("wallet_currency_search_input"),
            )
            AppleGroupedList {
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    items(filtered, key = { it }) { code ->
                        val isSelected = code == selected
                        AppleListRow(
                            title = currencyDisplayLabel(code, prefs.numberLocale),
                            trailing = if (isSelected) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = colors.accentStrong,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else null,
                            onClick = { onSelect(code) },
                        )
                        if (code != filtered.lastOrNull()) {
                            AppleHairlineDivider(startInset = 16.dp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
internal fun WalletDeleteConfirmModal(
    wallet: Account,
    linkedTransactionCount: Int,
    isBusy: Boolean,
    onArchive: () -> Unit,
    onDeleteUnlink: () -> Unit,
    onDeleteAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme
    val txLabel = if (linkedTransactionCount == 1) "1 transaction" else "$linkedTransactionCount transactions"
    val summary = buildString {
        append("${wallet.name} currently holds ${money(wallet.currency, wallet.balance, prefs)}. ")
        if (linkedTransactionCount > 0) {
            append("$txLabel are linked to this wallet. Choose how you want to handle them:")
        } else {
            append("No transactions are linked to this wallet.")
        }
    }

    Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        GlassDialog(Modifier.widthIn(max = 400.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Remove ${wallet.name}?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                EZButton(
                    text = "Archive wallet (keep history)",
                    onClick = onArchive,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("wallet_delete_archive_btn"),
                )
                if (linkedTransactionCount > 0) {
                    AppleSecondaryButton(
                        text = "Delete wallet & keep $txLabel",
                        onClick = onDeleteUnlink,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("wallet_delete_unlink_btn"),
                    )
                    AppleDestructiveButton(
                        text = if (isBusy) "Removing…" else "Delete wallet & $txLabel",
                        onClick = onDeleteAll,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("wallet_delete_all_btn"),
                    )
                } else {
                    AppleDestructiveButton(
                        text = if (isBusy) "Removing…" else "Delete wallet",
                        onClick = onDeleteAll,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("wallet_delete_confirm_btn"),
                    )
                }
                AppleSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("wallet_delete_cancel_btn"),
                )
            }
        }
    }
}

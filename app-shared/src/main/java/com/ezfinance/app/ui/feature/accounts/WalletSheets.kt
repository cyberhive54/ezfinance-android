package com.ezfinance.app.ui.feature.accounts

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.walletTypeGroup
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.GlassDialog
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.theme.LocalAppColors
import java.util.Currency
import kotlin.math.abs

private data class WalletDropdownOption(
    val value: String,
    val title: String,
    val leading: String? = null,
    val keywords: String = "",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletTypeChooserSheet(
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = "Add wallet",
                subtitle = "Choose what kind of wallet you want to add.",
                onClose = onDismiss,
            )
            AppleGroupedList {
                WALLET_TYPE_OPTIONS.forEachIndexed { index, option ->
                    if (index > 0) AppleHairlineDivider(startInset = 64.dp)
                    AppleListRow(
                        title = option.label,
                        subtitle = option.sublabel,
                        leading = {
                            WalletTypeBadge(
                                type = option.key,
                                size = 36.dp,
                                iconSize = 18.dp,
                                cornerRadius = 11.dp,
                            )
                        },
                        showChevron = true,
                        onClick = { onPick(option.key) },
                        modifier = Modifier.testTag("wallet_type_choice_${option.key}"),
                    )
                }
            }
            AppleSecondaryButton(
                text = "Cancel",
                onClick = onDismiss,
                modifier = Modifier.testTag("wallet_type_chooser_cancel"),
            )
            Spacer(Modifier.height(6.dp))
        }
    }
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
    val hidden = WalletBalanceVisibility.hidden
    val symbol = currencySymbolLabel(wallet.currency, prefs.numberLocale)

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
                            "${walletTypeSummary(wallet.type, walletProvider(wallet))} · $symbol",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        walletMoney(wallet.currency, wallet.balance, prefs, hidden),
                        style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (wallet.balance < 0) colors.destructive else scheme.onSurface,
                    )
                }
            }

            EZField(
                label = "Monthly budget limit ($symbol)",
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
    val isEdit = state.isEditMode
    val group = walletTypeGroup(state.type)
    val copy = walletFormCopy(group)
    val symbol = currencySymbolLabel(state.currency, prefs.numberLocale)
    val hidden = WalletBalanceVisibility.hidden

    val parsedBalance = state.opening.trim().toDoubleOrNull()
    val adjustmentDelta = if (isEdit && parsedBalance != null) {
        parsedBalance - state.editingInitialBalance
    } else {
        0.0
    }

    val currencyOptions = remember(prefs.numberLocale, state.defaultCurrency) {
        val popularOrder = listOf(state.defaultCurrency.uppercase(), "INR", "USD", "EUR", "GBP", "AED", "SGD", "CAD", "AUD", "JPY")
            .distinct()
        val codes = (popularOrder + Currency.getAvailableCurrencies().map { it.currencyCode })
            .distinct()
            .sortedWith(
                compareBy<String>(
                    { code -> popularOrder.indexOf(code).takeIf { it >= 0 } ?: Int.MAX_VALUE },
                    { it },
                ),
            )
        codes.map { code ->
            val name = currencyDisplayName(code, prefs.numberLocale)
            val symbolLabel = currencySymbolLabel(code, prefs.numberLocale)
            WalletDropdownOption(
                value = code,
                title = name.ifBlank { code },
                leading = symbolLabel,
                keywords = "$code $name $symbolLabel",
            )
        }
    }
    val providerOptions = remember {
        WALLET_PROVIDERS.map { name -> WalletDropdownOption(value = name, title = name, keywords = name) }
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
                title = if (isEdit) "Edit wallet" else copy.title,
                subtitle = if (isEdit) {
                    "${walletTypeSummary(group, state.provider.ifBlank { null })} · Update details or adjust your balance."
                } else {
                    copy.subtitle
                },
                onClose = viewModel::closeCreate,
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                WalletTypeBadge(
                    type = group,
                    size = 32.dp,
                    iconSize = 17.dp,
                    cornerRadius = 10.dp,
                )
                Text(
                    text = walletTypeSummary(group, if (group == "wallet") state.provider.ifBlank { null } else null),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isEdit) {
                    AppleStatusPill(
                        text = "Editing",
                        color = scheme.onSurfaceVariant,
                        backgroundColor = scheme.surfaceVariant.copy(alpha = 0.7f),
                    )
                } else {
                    Pressable(
                        onClick = viewModel::backToTypeChooser,
                        modifier = Modifier.testTag("wallet_type_back_btn"),
                    ) {
                        Text(
                            text = "Change",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentStrong,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            AppleGroupedCard(contentPadding = 13.dp) {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EZField(
                        label = copy.nameLabel,
                        value = state.name,
                        onValueChange = viewModel::onNameChange,
                        placeholder = copy.namePlaceholder,
                        error = state.formError?.takeIf { it.contains("Name", ignoreCase = true) },
                        modifier = Modifier.testTag("wallet_name_input"),
                    )

                    if (group == "wallet") {
                        InlineSearchableDropdown(
                            label = "Wallet provider",
                            valueText = state.provider,
                            placeholder = "Choose provider",
                            options = providerOptions,
                            selectedValue = state.provider,
                            onSelect = viewModel::onProviderChange,
                            helperText = "Optional · shown on the wallet card",
                            searchPlaceholder = "Search providers",
                            emptyText = "No providers found.",
                            testTag = "wallet_provider_dropdown",
                            searchTag = "wallet_provider_search_input",
                        )
                    }

                    if (group == "bank" || group == "credit") {
                        val required = group == "credit"
                        EZField(
                            label = if (required) "Last 4 digits (Required)" else "Last 4 digits (Optional)",
                            value = state.last4,
                            onValueChange = viewModel::onLast4Change,
                            placeholder = "e.g. 4821",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            error = state.formError?.takeIf {
                                it.contains("4 digits", ignoreCase = true) || it.contains("4 numbers", ignoreCase = true)
                            },
                            helperText = if (required) null else "Used to match bank SMS alerts.",
                            modifier = Modifier.testTag("wallet_last4_input"),
                        )
                    }

                    InlineSearchableDropdown(
                        label = "Currency",
                        valueText = currencyDisplayLabel(state.currency, prefs.numberLocale),
                        placeholder = "Choose currency",
                        options = currencyOptions,
                        selectedValue = state.currency.uppercase(),
                        onSelect = viewModel::onCurrencyChange,
                        enabled = !state.isCurrencyLocked,
                        locked = state.isCurrencyLocked,
                        helperText = if (state.isCurrencyLocked) {
                            "Currency is locked because ${state.editingLinkedCount} " +
                                "${if (state.editingLinkedCount == 1) "transaction is" else "transactions are"} linked to this wallet."
                        } else null,
                        searchPlaceholder = "Search currency",
                        emptyText = "No currencies found.",
                        testTag = "wallet_currency_dropdown",
                        searchTag = "wallet_currency_search_input",
                    )

                    EZField(
                        label = if (isEdit) "Adjust balance ($symbol)" else "Opening balance ($symbol)",
                        value = state.opening,
                        onValueChange = viewModel::onOpeningChange,
                        placeholder = "0.00",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        error = state.formError?.takeIf {
                            it.contains("balance", ignoreCase = true) || it.contains("amount", ignoreCase = true)
                        },
                        modifier = Modifier.testTag("wallet_balance_input"),
                    )

                    if (isEdit && abs(adjustmentDelta) >= 0.005) {
                        val isIncomeAdj = adjustmentDelta > 0.0
                        val adjFormatted = walletMoney(state.currency, abs(adjustmentDelta), prefs, hidden)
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

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.accentSoft.copy(alpha = 0.3f))
                            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(start = 12.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Include in balance",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = if (state.includeInBalance) {
                                    "Counted in total wallet balance"
                                } else {
                                    "Excluded from total wallet balance"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.includeInBalance,
                            onCheckedChange = viewModel::onIncludeInBalanceChange,
                            modifier = Modifier.testTag("wallet_include_in_balance_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.accent,
                                checkedBorderColor = colors.accent,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = scheme.outlineVariant,
                                uncheckedBorderColor = scheme.outlineVariant,
                            ),
                        )
                    }
                }
            }

            state.formError?.let { error ->
                val shownInline = error.contains("Name", ignoreCase = true) ||
                    error.contains("4 digits", ignoreCase = true) ||
                    error.contains("4 numbers", ignoreCase = true) ||
                    error.contains("balance", ignoreCase = true) ||
                    error.contains("amount", ignoreCase = true)
                if (!shownInline) {
                    Text(
                        text = error,
                        color = colors.destructive,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
            EZButton(
                text = when {
                    state.isSaving -> "Saving…"
                    isEdit -> "Save changes"
                    else -> copy.cta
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
}

@Composable
private fun InlineSearchableDropdown(
    label: String,
    valueText: String,
    placeholder: String,
    options: List<WalletDropdownOption>,
    selectedValue: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    locked: Boolean = false,
    helperText: String? = null,
    searchPlaceholder: String = "Search",
    emptyText: String = "No matches.",
    testTag: String = "",
    searchTag: String = "",
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }

    LaunchedEffect(expanded) {
        if (expanded) query = ""
    }

    Column(modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth()) {
            Pressable(
                onClick = { if (enabled) expanded = true },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier),
            ) {
                DropdownFieldRow(
                    text = valueText.ifBlank { placeholder },
                    trailingIcon = if (locked) Icons.Filled.Lock else Icons.Filled.KeyboardArrowDown,
                    enabled = enabled,
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .widthIn(min = 300.dp, max = 340.dp),
            ) {
                Column(
                    Modifier
                        .widthIn(min = 280.dp, max = 320.dp)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LaunchedEffect(expanded) {
                        if (expanded) runCatching { searchFocus.requestFocus() }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = searchPlaceholder,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = SharedIcons.Search,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        shape = RoundedCornerShape(11.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.6f),
                            focusedContainerColor = scheme.surface,
                            unfocusedContainerColor = scheme.surfaceVariant.copy(alpha = 0.35f),
                            cursorColor = colors.accent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocus)
                            .then(if (searchTag.isNotBlank()) Modifier.testTag(searchTag) else Modifier),
                    )
                    val filtered = remember(query, options) {
                        val needle = query.trim().lowercase()
                        if (needle.isEmpty()) {
                            options
                        } else {
                            options.filter { option ->
                                option.title.lowercase().contains(needle) ||
                                    option.leading?.lowercase()?.contains(needle) == true ||
                                    option.keywords.lowercase().contains(needle)
                            }
                        }
                    }
                    Column(
                        Modifier
                            .heightIn(max = 210.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        if (filtered.isEmpty()) {
                            Text(
                                text = emptyText,
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            )
                        }
                        filtered.forEach { option ->
                            val selected = option.value == selectedValue
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) colors.accentSoft else Color.Transparent)
                                    .clickable {
                                        onSelect(option.value)
                                        expanded = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (option.leading != null) {
                                    Text(
                                        text = option.leading,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) colors.accentStrong else scheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.width(24.dp),
                                    )
                                }
                                Text(
                                    text = option.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) colors.accentStrong else scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = SharedIcons.Check,
                                        contentDescription = "Selected",
                                        tint = colors.accentStrong,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (!helperText.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = helperText,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

@Composable
private fun DropdownFieldRow(
    text: String,
    trailingIcon: ImageVector,
    enabled: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) scheme.surfaceVariant.copy(alpha = 0.2f) else scheme.surfaceVariant.copy(alpha = 0.14f))
            .border(
                1.dp,
                if (enabled) scheme.outlineVariant.copy(alpha = 0.65f) else scheme.outlineVariant.copy(alpha = 0.35f),
                RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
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
    val hidden = WalletBalanceVisibility.hidden
    val txLabel = if (linkedTransactionCount == 1) "1 transaction" else "$linkedTransactionCount transactions"
    val summary = buildString {
        append("${wallet.name} currently holds ${walletMoney(wallet.currency, wallet.balance, prefs, hidden)}. ")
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

package com.ezfinance.app.ui.feature.ledger

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.LedgerCorrectionProposalRow
import com.ezfinance.app.data.model.SettlementBatchRow
import com.ezfinance.app.data.repository.CrossSettlementRepository
import com.ezfinance.app.data.repository.LedgerItem
import com.ezfinance.app.domain.CompoundingPeriod
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.InterestConfig
import com.ezfinance.app.domain.InterestEngine
import com.ezfinance.app.domain.InterestMode
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ArrowInIcon
import com.ezfinance.app.ui.common.ArrowOutIcon
import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.EmptyStateSuggestion
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.PersonIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.feature.shared.CrossSettlementSheet
import com.ezfinance.app.ui.feature.shared.PendingUpiReturn
import com.ezfinance.app.ui.feature.shared.SmsIntentHelper
import com.ezfinance.app.ui.feature.shared.SmsPreviewPayload
import com.ezfinance.app.ui.feature.shared.SmsPreviewSheet
import com.ezfinance.app.ui.feature.shared.UpiIntentHelper
import com.ezfinance.app.ui.feature.shared.UpiReturnConfirmDialog
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

private fun moneyInline(currency: String, amount: Double): String = money(currency, amount)

@Composable
private fun KpiBand(
    state: LedgerUiState,
    onNewEntry: () -> Unit,
    onCrossSettle: () -> Unit,
) {
    val kpis = state.snapshot?.kpis
    val colors = LocalAppColors.current
    val disputedCount = state.snapshot?.items?.count { it.isDisputed } ?: 0
    val pendingProposals = state.snapshot?.proposals?.count { it.status == "pending" } ?: 0

    AppleHeroCard(accentColor = colors.accent) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    "Ledger overview",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    if (disputedCount > 0) "Confirmed totals ($disputedCount disputed excluded)"
                    else "Grouped per currency · Offline & P2P ready",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (pendingProposals > 0) {
                AppleStatusPill(
                    text = "$pendingProposals edit pending",
                    color = colors.warning,
                    backgroundColor = colors.warning.copy(alpha = 0.14f),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("You are owed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    kpiText(kpis?.owed ?: emptyMap()),
                    style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                    color = colors.success,
                )
            }
            Column(Modifier.weight(1f)) {
                Text("You owe", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    kpiText(kpis?.owe ?: emptyMap()),
                    style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                    color = colors.destructive,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EZButton(
                text = "New Entry",
                onClick = onNewEntry,
                modifier = Modifier.weight(1f).testTag("ledger_new_entry_button"),
            )
            AppleSecondaryButton(
                text = "Cross-Settle",
                onClick = onCrossSettle,
                modifier = Modifier.weight(1f).testTag("ledger_cross_settle_button"),
            )
        }
    }
}

@Composable
private fun FilterBar(state: LedgerUiState, viewModel: LedgerViewModel) {
    EZField(
        label = "Search ledger",
        value = state.query,
        onValueChange = viewModel::onQuery,
        placeholder = "Contact, note, or amount…",
        modifier = Modifier.testTag("ledger_search_input"),
    )
    EZPillRow(
        options = listOf("all" to "All", "in" to "You Gave", "out" to "You Got"),
        selected = listOf("all" to "All", "in" to "You Gave", "out" to "You Got").firstOrNull { it.first == state.type }
            ?: ("all" to "All"),
        onSelect = { viewModel.onType(it.first) },
        label = { it.second },
    )
    EZPillRow(
        options = DatePreset.entries,
        selected = state.preset,
        onSelect = viewModel::onPreset,
        label = { preset ->
            when (preset) {
                DatePreset.ALL -> "All dates"
                DatePreset.THIS_MONTH -> "This month"
                DatePreset.LAST_30_DAYS -> "30 days"
                DatePreset.LAST_90_DAYS -> "90 days"
                DatePreset.CUSTOM -> "Custom"
            }
        },
    )
    if (state.preset == DatePreset.CUSTOM) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EZField("From", state.customFrom, viewModel::onCustomFrom, placeholder = "YYYY-MM-DD", modifier = Modifier.weight(1f))
            EZField("To", state.customTo, viewModel::onCustomTo, placeholder = "YYYY-MM-DD", modifier = Modifier.weight(1f))
        }
    }
    EZPillRow(
        options = listOf("recent" to "Recent", "highest" to "Highest", "least" to "Least"),
        selected = listOf("recent" to "Recent", "highest" to "Highest", "least" to "Least").firstOrNull { it.first == state.sort }
            ?: ("recent" to "Recent"),
        onSelect = { viewModel.onSort(it.first) },
        label = { it.second },
    )
    if (state.selected.isNotEmpty()) {
        AppleDestructiveButton(
            text = "Delete selected (${state.selected.size})",
            onClick = viewModel::openBulkDelete,
            modifier = Modifier.testTag("ledger_bulk_delete_button"),
        )
    }
}

@Composable
private fun LedgerRow(
    item: LedgerItem,
    selected: Boolean,
    onToggle: () -> Unit,
    onOpenDetail: () -> Unit,
    onEdit: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val isGave = item.viewerDirection == "in"
    val pendingProposals = item.proposals.count { it.status == "pending" }
    val syncBadge = when {
        item.isDisputed -> "Disputed" to colors.destructive
        pendingProposals > 0 -> "Edit proposed" to colors.warning
        item.row.sharingScope != "local" -> "Synced · Confirmed" to colors.success
        else -> null
    }

    Pressable(
        onClick = onOpenDetail,
        modifier = Modifier.fillMaxWidth().testTag("ledger_row_${item.row.id}"),
    ) {
        AppleGroupedCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = selected, onCheckedChange = { onToggle() })
                AppleIconBadge(
                    icon = if (isGave) ArrowOutIcon else ArrowInIcon,
                    tint = if (isGave) colors.success else colors.destructive,
                    containerColor = (if (isGave) colors.success else colors.destructive).copy(alpha = 0.13f),
                    size = 38.dp,
                    iconSize = 18.dp,
                )
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(
                        text = item.contactName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = buildString {
                            append(formatDateIso(item.row.date, prefs))
                            if (item.row.description.isNotBlank()) append(" · ${item.row.description}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${if (isGave) "+" else "−"}${moneyInline(item.row.currency, item.row.amount)}",
                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (isGave) colors.success else colors.destructive,
                    )
                    Text(
                        text = "Bal ${moneyInline(item.row.currency, item.running)}",
                        style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppleStatusPill(
                    text = if (isGave) "You Gave" else "You Got",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                syncBadge?.let { (label, col) ->
                    AppleStatusPill(
                        text = label,
                        color = col,
                        backgroundColor = col.copy(alpha = 0.14f),
                    )
                }
                if (item.privateMeta?.accountId != null || item.row.accountId != null) {
                    AppleStatusPill(text = "Wallet", color = colors.accentStrong, backgroundColor = colors.accentSoft)
                }
                if (!item.row.dueDate.isNullOrBlank()) {
                    AppleStatusPill(text = "Due ${item.row.dueDate}", color = colors.warning, backgroundColor = colors.warning.copy(alpha = 0.12f))
                }
                if (item.accruedInterest > BigDecimal.ZERO) {
                    AppleStatusPill(
                        text = "+Int ${moneyInline(item.row.currency, item.accruedInterest.toDouble())}",
                        color = colors.accentStrong,
                        backgroundColor = colors.accentSoft,
                    )
                }
                if (item.hasBill) {
                    AppleStatusPill(text = "Receipt")
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.heightIn(min = 40.dp).testTag("ledger_row_edit_${item.row.id}"),
                ) { Text("Edit") }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun EntryDrawer(
    state: LedgerUiState,
    viewModel: LedgerViewModel,
    voiceActive: Boolean = false,
    onSpeakAgain: () -> Unit = {},
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val entryDrawer = state.drawer as? LedgerDrawer.Entry
    val isNew = entryDrawer?.id == null
    var showAdvancedInterest by remember { mutableStateOf(state.interestMode != InterestMode.NONE) }
    var contactSearch by remember { mutableStateOf("") }

    val receiptPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.attachReceiptUri(context, uri)
    }

    val contacts = state.snapshot?.contacts.orEmpty()
    val filteredContacts = remember(contacts, contactSearch) {
        val q = contactSearch.trim().lowercase()
        if (q.isBlank()) contacts else contacts.filter { it.name.lowercase().contains(q) }
    }
    val accounts = state.snapshot?.accounts.orEmpty()
    val activeCurrency = state.currency.ifBlank { "USD" }

    val interestPreview = remember(state.amount, activeCurrency, state.interestMode, state.annualRatePercent, state.compoundingPeriod, state.date, state.today) {
        val p = CurrencySpec.parseDecimalOrNull(state.amount) ?: return@remember null
        if (state.interestMode == InterestMode.NONE || p <= BigDecimal.ZERO) return@remember null
        InterestEngine.calculate(
            principal = p,
            currency = activeCurrency,
            config = InterestConfig(
                mode = state.interestMode,
                annualRatePercent = state.annualRatePercent.ifBlank { "0" },
                compounding = state.compoundingPeriod,
                startDate = state.date.ifBlank { state.today },
            ),
            asOfDate = LocalDate.now().plusMonths(1).toString(),
        )
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppleSheetHeader(
            title = when {
                !isNew -> "Edit Ledger Entry"
                entryDrawer?.isSettleMode == true -> "Quick Settle"
                else -> "New Ledger Entry"
            },
            onClose = viewModel::closeDrawer,
        )

        if (voiceActive) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AppleStatusPill(text = "Filled from voice")
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onSpeakAgain) { Text("Speak again") }
            }
        }

        if (isNew) {
            AppleSegmentedControl(
                options = listOf(false, true),
                selected = entryDrawer?.isSettleMode == true,
                onSelect = { settle ->
                    if (settle) {
                        viewModel.openQuickSettle(state.contactId, activeCurrency, state.amount.toDoubleOrNull() ?: 0.0, state.direction == "in")
                    } else {
                        viewModel.openEntry(null)
                    }
                },
                label = { if (it) "Quick Settle" else "New IOU" },
            )
        }

        AppleSegmentedControl(
            options = listOf("in", "out"),
            selected = state.direction,
            onSelect = viewModel::onDirection,
            label = { if (it == "in") "You Gave (Lent)" else "You Got (Borrowed)" },
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EZField(
                label = "Amount",
                value = state.amount,
                onValueChange = viewModel::onAmount,
                placeholder = "0.00",
                modifier = Modifier.weight(1f).testTag("ledger_amount_input"),
            )
            EZField(
                label = "Currency",
                value = state.currency,
                onValueChange = { viewModel.onCurrency(it.take(3)) },
                placeholder = "USD",
                modifier = Modifier.weight(0.55f).testTag("ledger_currency_input"),
            )
        }

        EZPillRow(
            options = listOf("USD", "INR", "EUR", "GBP", "JPY", "KWD"),
            selected = state.currency.ifBlank { "USD" },
            onSelect = viewModel::onCurrency,
            label = { it },
        )

        AppleGroupedCard {
            Text("Contact", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            EZField(
                label = "Filter contacts or enter ID",
                value = contactSearch,
                onValueChange = { contactSearch = it },
                placeholder = "Search contacts…",
            )
            if (filteredContacts.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                EZPillRow(
                    options = filteredContacts,
                    selected = filteredContacts.firstOrNull { it.id == state.contactId } ?: filteredContacts.first(),
                    onSelect = { viewModel.onFormContact(it.id) },
                    label = { it.name },
                )
            }
            if (state.contactId.isNotBlank()) {
                val chosenName = contacts.firstOrNull { it.id == state.contactId }?.name ?: state.contactId
                Spacer(Modifier.height(4.dp))
                Text("Selected: $chosenName", style = MaterialTheme.typography.labelMedium, color = colors.accentStrong)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EZField(
                label = "Date (YYYY-MM-DD)",
                value = state.date,
                onValueChange = viewModel::onDate,
                modifier = Modifier.weight(1f).testTag("ledger_date_input"),
            )
            EZField(
                label = "Due date (optional)",
                value = state.dueDate,
                onValueChange = viewModel::onDueDate,
                placeholder = "YYYY-MM-DD",
                modifier = Modifier.weight(1f).testTag("ledger_due_date_input"),
            )
        }

        if (state.dueDate.isNotBlank()) {
            Text(
                "Local reminder notification will be scheduled at 9:00 AM on ${state.dueDate}.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.accentStrong,
            )
        }

        EZField("Description", state.description, viewModel::onDescription, modifier = Modifier.testTag("ledger_description_input"))
        EZField("Shared notes (visible if P2P synced)", state.notes, viewModel::onNotes)
        EZField("Private notes (owner-only)", state.privateNotes, viewModel::onPrivateNotes)

        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Link to Wallet", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Updates wallet balance as a loan transfer (excluded from Expense Analytics & Budgets)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = state.linkWallet,
                    onCheckedChange = viewModel::onLinkWallet,
                    modifier = Modifier.testTag("ledger_link_wallet_switch"),
                )
            }
            if (state.linkWallet && accounts.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                EZPillRow(
                    options = accounts,
                    selected = accounts.firstOrNull { it.id == state.selectedAccountId } ?: accounts.first(),
                    onSelect = { viewModel.onAccountSelected(it.id) },
                    label = { "${it.name} (${it.currency})" },
                )
            }
        }

        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Advanced · Interest (SI / CI)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (state.interestMode == InterestMode.NONE) "Off (0% interest)" else "${state.interestMode.name} ${state.annualRatePercent}% p.a.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { showAdvancedInterest = !showAdvancedInterest }) {
                    Text(if (showAdvancedInterest) "Hide" else "Configure")
                }
            }
            AnimatedVisibility(visible = showAdvancedInterest) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EZSegmentedSelector(
                        options = InterestMode.entries,
                        selected = state.interestMode,
                        onSelect = viewModel::onInterestMode,
                        label = {
                            when (it) {
                                InterestMode.NONE -> "None"
                                InterestMode.SIMPLE -> "Simple (SI)"
                                InterestMode.COMPOUND -> "Compound (CI)"
                            }
                        },
                    )
                    if (state.interestMode != InterestMode.NONE) {
                        EZField(
                            label = "Annual interest rate (%)",
                            value = state.annualRatePercent,
                            onValueChange = viewModel::onAnnualRate,
                            placeholder = "12",
                        )
                        if (state.interestMode == InterestMode.COMPOUND) {
                            EZPillRow(
                                options = CompoundingPeriod.entries,
                                selected = state.compoundingPeriod,
                                onSelect = viewModel::onCompounding,
                                label = { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } },
                            )
                        }
                        interestPreview?.let { calc ->
                            Text(
                                "30-day estimate: +${moneyInline(activeCurrency, calc.accruedInterest.toDouble())} interest (total ${moneyInline(activeCurrency, calc.totalDue.toDouble())})",
                                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                color = colors.accentStrong,
                            )
                        }
                    }
                }
            }
        }

        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Receipt photo (private)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (state.receiptLocalPath != null) "Attached (${state.receiptBytes / 1024} KB) · indexed in Bills"
                        else "Optional image via Android Photo Picker",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.receiptLocalPath != null) {
                    TextButton(onClick = viewModel::clearReceipt) { Text("Remove") }
                } else {
                    TextButton(
                        onClick = {
                            receiptPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("ledger_attach_receipt_button"),
                    ) { Text("Attach") }
                }
            }
        }

        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.destructive)
        }

        EZButton(
            text = if (state.isSaving) "Saving…" else "Save entry",
            onClick = { viewModel.save(context) },
            enabled = !state.isSaving,
            modifier = Modifier.testTag("ledger_save_entry_button"),
        )
        AppleSecondaryButton(text = "Cancel", onClick = viewModel::closeDrawer)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun DetailDrawer(
    item: LedgerItem,
    state: LedgerUiState,
    viewModel: LedgerViewModel,
    onCrossSettleContact: (String, String) -> Unit,
    onOpenSmsPreview: (SmsPreviewPayload) -> Unit,
    onLaunchUpi: (PendingUpiReturn) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val contact = state.snapshot?.fullContacts?.firstOrNull { it.id == item.row.contactId }
    var disputeReason by remember { mutableStateOf("") }
    var showDisputeBox by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppleSheetHeader(
            title = item.contactName,
            subtitle = "${if (item.viewerDirection == "in") "You Gave" else "You Got"} · ${moneyInline(item.row.currency, item.row.amount)}",
            onClose = viewModel::closeDrawer,
        )

        AppleGroupedCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Date", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(item.row.date, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Running balance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(moneyInline(item.row.currency, item.running), style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle), fontWeight = FontWeight.SemiBold)
            }
            if (item.accruedInterest > BigDecimal.ZERO && item.totalWithInterest != null) {
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Accrued interest", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "+${moneyInline(item.row.currency, item.accruedInterest.toDouble())} (Total ${moneyInline(item.row.currency, item.totalWithInterest.toDouble())})",
                        style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                        color = colors.accentStrong,
                    )
                }
            }
            if (!item.row.notes.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text("Notes: ${item.row.notes}", style = MaterialTheme.typography.bodySmall)
            }
            if (!item.privateMeta?.privateNotes.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("Private note: ${item.privateMeta?.privateNotes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Pending correction proposals
        val pendingProps = item.proposals.filter { it.status == "pending" }
        if (pendingProps.isNotEmpty()) {
            AppleGroupedCard {
                Text("Pending Correction Proposals", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.warning)
                Spacer(Modifier.height(6.dp))
                pendingProps.forEach { prop ->
                    val propAmt = prop.proposedAmountMinor?.let {
                        CurrencySpec.fromMinorUnitsDouble(it, prop.proposedCurrency ?: item.row.currency)
                    }
                    Text(
                        "Proposed amount: ${propAmt?.let { moneyInline(prop.proposedCurrency ?: item.row.currency, it) } ?: "Unchanged"} · ${prop.reason.ifBlank { "No reason" }}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EZButton(
                            text = "Accept",
                            onClick = { viewModel.respondProposal(prop, accept = true) },
                            modifier = Modifier.weight(1f),
                        )
                        AppleSecondaryButton(
                            text = "Reject",
                            onClick = { viewModel.respondProposal(prop, accept = false) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EZButton(
                text = "Settle",
                onClick = {
                    val cId = item.row.contactId.orEmpty()
                    viewModel.openQuickSettle(cId, item.row.currency, item.row.amount, item.viewerDirection == "out")
                },
                modifier = Modifier.weight(1f).testTag("ledger_detail_settle_button"),
            )
            AppleSecondaryButton(
                text = "Cross-Settle",
                onClick = {
                    viewModel.closeDrawer()
                    onCrossSettleContact(item.row.contactId.orEmpty(), item.contactName)
                },
                modifier = Modifier.weight(1f),
            )
        }

        if (!contact?.upiId.isNullOrBlank() && item.viewerDirection == "out") {
            AppleSecondaryButton(
                text = "Pay via UPI (${contact?.upiId})",
                onClick = {
                    val uri = UpiIntentHelper.buildUpiUri(
                        upiId = contact?.upiId.orEmpty(),
                        payeeName = item.contactName,
                        amount = item.row.amount,
                        currency = item.row.currency,
                        note = item.row.description.ifBlank { "Settle IOU" },
                    )
                    UpiIntentHelper.launchUpiPay(context, uri).onSuccess {
                        onLaunchUpi(
                            PendingUpiReturn(
                                title = "Settle with ${item.contactName}",
                                amount = item.row.amount,
                                currency = item.row.currency,
                                counterpartyName = item.contactName,
                                contactId = item.row.contactId,
                                onConfirmRecord = {
                                    viewModel.openQuickSettle(item.row.contactId.orEmpty(), item.row.currency, item.row.amount, youOweThem = true)
                                },
                            ),
                        )
                    }
                },
                modifier = Modifier.testTag("ledger_detail_upi_button"),
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppleSecondaryButton(
                text = "SMS Reminder",
                onClick = {
                    val msg = SmsIntentHelper.buildReminderMessage(
                        contactName = item.contactName,
                        breakdownLines = listOf("${if (item.viewerDirection == "in") "You owe" else "Owed"} ${moneyInline(item.row.currency, item.row.amount)} (${item.row.date})"),
                        netSummary = moneyInline(item.row.currency, item.running),
                        receiverPayId = contact?.upiId,
                    )
                    onOpenSmsPreview(SmsPreviewPayload("Reminder · ${item.contactName}", contact?.phone, msg, contact?.upiId))
                },
                modifier = Modifier.weight(1f).testTag("ledger_detail_sms_button"),
            )
            AppleSecondaryButton(
                text = "Propose Edit",
                onClick = { viewModel.openProposal(item) },
                modifier = Modifier.weight(1f).testTag("ledger_detail_propose_button"),
            )
        }

        if (item.isDisputed) {
            AppleSecondaryButton(
                text = "Mark Dispute Resolved",
                onClick = { viewModel.resolveDispute(item.row.id) },
            )
        } else {
            TextButton(onClick = { showDisputeBox = !showDisputeBox }) {
                Text("Flag as disputed", color = colors.destructive)
            }
            if (showDisputeBox) {
                EZField("Dispute reason", disputeReason, { disputeReason = it })
                AppleDestructiveButton(
                    text = "Confirm Dispute",
                    onClick = { viewModel.flagDispute(item.row.id, disputeReason.ifBlank { "Amount or date disagreed" }) },
                )
            }
        }

        TextButton(onClick = { viewModel.openEntry(item) }, modifier = Modifier.fillMaxWidth()) {
            Text("Edit Entry")
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ProposalDrawer(
    item: LedgerItem,
    state: LedgerUiState,
    viewModel: LedgerViewModel,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppleSheetHeader(
            title = "Propose Correction",
            subtitle = "Sends a non-destructive edit request to ${item.contactName}",
            onClose = viewModel::closeDrawer,
        )
        EZField("Proposed amount (${item.row.currency})", state.proposalAmount, viewModel::onProposalAmount)
        EZField("Proposed description", state.proposalDescription, viewModel::onProposalDescription)
        EZField("Reason for correction", state.proposalReason, viewModel::onProposalReason)
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        EZButton(
            text = if (state.isSaving) "Sending…" else "Send Proposal",
            onClick = { viewModel.submitProposal(item) },
            enabled = !state.isSaving,
        )
        AppleSecondaryButton("Cancel", onClick = viewModel::closeDrawer)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun BulkDeleteDrawer(state: LedgerUiState, viewModel: LedgerViewModel) {
    val count = (state.drawer as? LedgerDrawer.BulkDelete)?.ids?.size ?: 0
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppleSheetHeader(
            title = "Delete $count ${if (count == 1) "entry" else "entries"}?",
            subtitle = "Soft-deleted entries stay recoverable in Shared Activity → Trash.",
            onClose = viewModel::closeDrawer,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = state.includePairedWalletDelete,
                onCheckedChange = viewModel::onIncludePairedWalletDelete,
            )
            Text("Also reverse paired wallet transaction(s)", style = MaterialTheme.typography.bodyMedium)
        }
        EZField("Reason (optional)", state.reason, viewModel::onReason)
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        AppleDestructiveButton(
            text = if (state.isSaving) "Deleting…" else "Soft delete",
            onClick = viewModel::deleteSelected,
            enabled = !state.isSaving,
        )
        AppleSecondaryButton(text = "Cancel", onClick = viewModel::closeDrawer)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LedgerDrawerSheet(
    state: LedgerUiState,
    viewModel: LedgerViewModel,
    voiceActive: Boolean = false,
    onSpeakAgain: () -> Unit = {},
    onCrossSettleContact: (String, String) -> Unit,
    onOpenSmsPreview: (SmsPreviewPayload) -> Unit,
    onLaunchUpi: (PendingUpiReturn) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = viewModel::closeDrawer,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            when (val d = state.drawer) {
                is LedgerDrawer.Entry -> EntryDrawer(state, viewModel, voiceActive, onSpeakAgain)
                is LedgerDrawer.BulkDelete -> BulkDeleteDrawer(state, viewModel)
                is LedgerDrawer.Detail -> DetailDrawer(d.item, state, viewModel, onCrossSettleContact, onOpenSmsPreview, onLaunchUpi)
                is LedgerDrawer.Proposal -> ProposalDrawer(d.item, state, viewModel)
                LedgerDrawer.None -> Unit
            }
        }
    }
}

@Composable
fun LedgerScreen(
    viewModel: LedgerViewModel,
    modifier: Modifier = Modifier,
    voicePrefill: com.ezfinance.app.data.capture.VoiceParse? = null,
    onVoiceConsumed: () -> Unit = {},
    onSpeakAgain: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { viewModel.load() }

    var voiceForBanner by remember { mutableStateOf<com.ezfinance.app.data.capture.VoiceParse?>(null) }
    var crossSettleTarget by remember { mutableStateOf<Pair<String?, String>?>(null) }
    var lastAppliedBatch by remember { mutableStateOf<SettlementBatchRow?>(null) }
    var smsPayload by remember { mutableStateOf<SmsPreviewPayload?>(null) }
    var pendingUpi by remember { mutableStateOf<PendingUpiReturn?>(null) }

    LaunchedEffect(voicePrefill) {
        if (voicePrefill != null) {
            voiceForBanner = voicePrefill
            val contactId = state.snapshot?.contacts
                ?.firstOrNull { it.name.equals(voicePrefill.contactName, ignoreCase = true) }?.id.orEmpty()
            viewModel.openPrefilled(
                amount = voicePrefill.amount?.let { v -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() }.orEmpty(),
                direction = if (voicePrefill.direction == "in") "out" else "in",
                contactId = contactId,
                description = voicePrefill.merchant ?: voicePrefill.note ?: "",
                date = voicePrefill.date.orEmpty(),
            )
            onVoiceConsumed()
        }
    }

    val visible = visibleItems(state.snapshot, state, state.today)
    val page = pageOf(visible, state.page, state.pageSize)
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    Column(
        modifier.fillMaxSize().padding(horizontal = spacing.pageMargin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.statusBanner?.let { banner ->
            AppleGroupedCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(banner, style = MaterialTheme.typography.bodySmall, color = colors.accentStrong, modifier = Modifier.weight(1f))
                    TextButton(onClick = viewModel::clearBanner) { Text("OK") }
                }
            }
        }
        state.walletReconcilePrompt?.let { _ ->
            AppleGroupedCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Proposal accepted. Review paired wallet transaction if you want to adjust your wallet balance.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::clearBanner) { Text("Dismiss") }
                }
            }
        }
        lastAppliedBatch?.let { batch ->
            AppleGroupedCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Cross-settlement batch applied.", style = MaterialTheme.typography.bodySmall, color = colors.success, modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            scope.launch {
                                CrossSettlementRepository().revertBatch(batch.id).onSuccess {
                                    lastAppliedBatch = null
                                    viewModel.load()
                                }
                            }
                        },
                    ) { Text("Undo") }
                }
            }
        }

        when {
            state.isLoading -> EZSkeleton(rows = 5)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.snapshot == null -> {
                Text("The ledger could not be loaded.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Try again", viewModel::load)
            }
            else -> {
                FilterBar(state, viewModel)
                KpiBand(
                    state = state,
                    onNewEntry = { viewModel.openEntry(null) },
                    onCrossSettle = { crossSettleTarget = null to "All Contacts" },
                )
                if (visible.isEmpty()) {
                    val hasAnyEntries = state.snapshot?.items?.isNotEmpty() == true
                    if (!hasAnyEntries) {
                        EZEmptyState(
                            icon = PersonIcon,
                            title = "No Ledger entries yet",
                            subtitle = "Track money you lent or borrowed with running balances, optional wallet linking, and interest.",
                            primaryActionLabel = "Record an entry",
                            onPrimaryAction = { viewModel.openEntry(null) },
                            suggestions = listOf(
                                EmptyStateSuggestion(label = "You gave", onClick = { viewModel.quickAdd("in") }, testTag = "ledger_empty_gave"),
                                EmptyStateSuggestion(label = "You got", onClick = { viewModel.quickAdd("out") }, testTag = "ledger_empty_got"),
                            ),
                            compact = true,
                            testTag = "ledger_empty_state",
                        )
                    } else {
                        EZEmptyState(
                            icon = PersonIcon,
                            title = "No matching entries",
                            subtitle = "No entries match your search, direction, or date filter.",
                            primaryActionLabel = "Show all entries",
                            onPrimaryAction = {
                                viewModel.onQuery("")
                                viewModel.onType("all")
                                viewModel.onPreset(DatePreset.ALL)
                            },
                            secondaryActionLabel = "Record an entry",
                            onSecondaryAction = { viewModel.openEntry(null) },
                            compact = true,
                            testTag = "ledger_filtered_empty_state",
                        )
                    }
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize().weight(1f),
                        state = listState,
                        contentPadding = PaddingValues(bottom = 104.dp),
                    ) {
                        items(page, key = { it.row.id }) { item ->
                            LedgerRow(
                                item = item,
                                selected = item.row.id in state.selected,
                                onToggle = { viewModel.toggle(item.row.id) },
                                onOpenDetail = { viewModel.openDetail(item) },
                                onEdit = { viewModel.openEntry(item) },
                            )
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                TextButton(onClick = viewModel::previousPage, enabled = state.page > 0) { Text("Previous") }
                                Text("Page ${state.page + 1}", style = MaterialTheme.typography.labelMedium)
                                TextButton(onClick = viewModel::nextPage, enabled = (state.page + 1) * state.pageSize < visible.size) {
                                    Text("Next")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.drawer != LedgerDrawer.None) {
        LedgerDrawerSheet(
            state = state,
            viewModel = viewModel,
            voiceActive = voiceForBanner != null,
            onSpeakAgain = onSpeakAgain,
            onCrossSettleContact = { cId, name -> crossSettleTarget = cId.ifBlank { null } to name },
            onOpenSmsPreview = { smsPayload = it },
            onLaunchUpi = { pendingUpi = it },
        )
    }

    crossSettleTarget?.let { (cId, name) ->
        CrossSettlementSheet(
            contactId = cId,
            counterpartyName = name,
            onDismiss = { crossSettleTarget = null },
            onApplied = { batch ->
                crossSettleTarget = null
                lastAppliedBatch = batch
                viewModel.load()
            },
        )
    }

    smsPayload?.let { payload ->
        SmsPreviewSheet(payload = payload, onDismiss = { smsPayload = null })
    }

    UpiReturnConfirmDialog(
        pending = pendingUpi,
        onConfirm = {
            val action = pendingUpi
            pendingUpi = null
            action?.onConfirmRecord?.invoke()
        },
        onDismiss = { pendingUpi = null },
    )
}

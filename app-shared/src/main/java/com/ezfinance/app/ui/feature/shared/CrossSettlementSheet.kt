package com.ezfinance.app.ui.feature.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.SettlementBatchRow
import com.ezfinance.app.data.repository.CrossDebtBucket
import com.ezfinance.app.data.repository.CrossSettlementPlanRequest
import com.ezfinance.app.data.repository.CrossSettlementRepository
import com.ezfinance.app.data.repository.RemainderPolicy
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrossSettlementSheet(
    contactId: String? = null,
    counterpartyName: String = "Counterparty",
    defaultCurrency: String = "INR",
    initialAmount: Double? = null,
    onDismiss: () -> Unit,
    onApplied: (SettlementBatchRow) -> Unit,
) {
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val repo = remember { CrossSettlementRepository() }

    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var localRetry by remember { mutableStateOf(0) }
    var buckets by remember { mutableStateOf<List<CrossDebtBucket>>(emptyList()) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var accounts by remember { mutableStateOf<List<AccountRow>>(emptyList()) }
    var selectedAccountId by remember { mutableStateOf("") }
    var linkWallet by remember { mutableStateOf(true) }

    var sourceCurrency by remember { mutableStateOf(defaultCurrency.uppercase()) }
    var targetCurrency by remember { mutableStateOf(defaultCurrency.uppercase()) }
    var sourceAmountText by remember { mutableStateOf("") }
    var fxRateText by remember { mutableStateOf("1") }
    var fxFeeText by remember { mutableStateOf("0") }
    var remainderPolicy by remember { mutableStateOf(RemainderPolicy.UNALLOCATED) }
    var method by remember { mutableStateOf("upi") }
    var notes by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(contactId, initialAmount, localRetry) {
        loading = true
        loadError = null
        repo.loadOpenBuckets(contactId)
            .onSuccess { loaded ->
                buckets = loaded
                val firstCur = loaded.firstOrNull()?.currency?.uppercase() ?: defaultCurrency.uppercase()
                targetCurrency = firstCur
                selectedIds = loaded.filter { it.currency.equals(firstCur, ignoreCase = true) }.map { it.id }.toSet()
                // Prefill in the selected bucket currency so amount and displayed currency always match.
                sourceCurrency = firstCur
                val openSumMinor = loaded.filter { it.currency.equals(firstCur, ignoreCase = true) }.sumOf { abs(it.openMinor) }
                sourceAmountText = when {
                    initialAmount != null && initialAmount > 0.0 ->
                        CurrencySpec.quantize(initialAmount, sourceCurrency).toPlainString()
                    openSumMinor > 0L ->
                        CurrencySpec.fromMinorUnits(openSumMinor, firstCur).toPlainString()
                    else -> ""
                }
            }
            .onFailure { err ->
                loadError = err.message?.takeIf(String::isNotBlank) ?: "Could not load open balances."
            }
        val uid = OfflineRuntime.activeUserId()
        val accs = if (OfflineRuntime.isInitialized) OfflineRuntime.engine.listAccounts(uid).filter { it.isActive } else emptyList()
        accounts = accs
        selectedAccountId = accs.firstOrNull()?.id.orEmpty()
        loading = false
    }

    val bucketCurrencies = remember(buckets) {
        buckets.map { it.currency.uppercase() }.distinct().sorted()
    }
    val visibleBuckets = remember(buckets, targetCurrency) {
        buckets.filter { it.currency.equals(targetCurrency, ignoreCase = true) }
    }
    val chosenBuckets = remember(visibleBuckets, selectedIds) {
        visibleBuckets.filter { it.id in selectedIds }
    }
    val fxRate = CurrencySpec.parseDecimalOrNull(fxRateText)?.takeIf { it > BigDecimal.ZERO } ?: BigDecimal.ONE
    val sourceMinor = CurrencySpec.parseDecimalOrNull(sourceAmountText)?.let {
        CurrencySpec.toMinorUnits(it, sourceCurrency)
    } ?: 0L
    val targetMinor = if (sourceCurrency.equals(targetCurrency, ignoreCase = true)) {
        sourceMinor
    } else {
        CrossSettlementRepository.convertMinorUnits(sourceMinor, sourceCurrency, targetCurrency, fxRate)
    }
    val fxFeeMinor = CurrencySpec.parseDecimalOrNull(fxFeeText)?.let {
        CurrencySpec.toMinorUnits(it, sourceCurrency)
    } ?: 0L

    // Auto-greedy allocation strictly within buckets matching targetCurrency
    val allocations = remember(chosenBuckets, targetMinor, targetCurrency) {
        allocateCrossBucketsSameCurrency(chosenBuckets, targetMinor, targetCurrency)
    }
    val allocatedTotalMinor = allocations.values.sum()
    val remainderMinor = (targetMinor - allocatedTotalMinor).coerceAtLeast(0L)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = "Cross-Settle Balances",
                subtitle = "Combine Ledger IOUs & Split Groups in one atomic batch",
                onClose = onDismiss,
            )

            when {
                loading -> EZSkeleton(rows = 3)
                loadError != null -> {
                    com.ezfinance.app.ui.common.EZErrorState(
                        message = loadError!!,
                        onRetry = { localRetry += 1 },
                    )
                }
                buckets.isEmpty() -> {
                    AppleGroupedCard {
                        Text(
                            "All balances are settled up across Direct Ledger and Split Groups.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppleSecondaryButton("Close", onClick = onDismiss)
                }
                else -> {
                    AppleGroupedCard {
                        Text(
                            "1. Select open balances to settle",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (bucketCurrencies.size > 1) {
                            Spacer(Modifier.height(8.dp))
                            EZPillRow(
                                options = bucketCurrencies,
                                selected = targetCurrency,
                                onSelect = { newCur ->
                                    targetCurrency = newCur
                                    sourceCurrency = newCur
                                    val matching = buckets.filter { it.currency.equals(newCur, ignoreCase = true) }
                                    selectedIds = matching.map { it.id }.toSet()
                                    val sumMinor = matching.sumOf { abs(it.openMinor) }
                                    sourceAmountText = if (sumMinor > 0L) {
                                        CurrencySpec.fromMinorUnits(sumMinor, newCur).toPlainString()
                                    } else {
                                        ""
                                    }
                                    error = null
                                },
                                label = { it },
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        visibleBuckets.forEach { b ->
                            val isChecked = b.id in selectedIds
                            val dirLabel = if (b.openMinor > 0L) "Owes you" else "You owe"
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) selectedIds + b.id else selectedIds - b.id
                                    },
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(b.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "$dirLabel · ${sharedMoney(b.currency, CurrencySpec.fromMinorUnitsDouble(abs(b.openMinor), b.currency))}",
                                        style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                        color = if (b.openMinor > 0L) colors.success else colors.destructive,
                                    )
                                }
                                AppleStatusPill(
                                    text = if (b.sourceKind == "ledger_iou") "Ledger" else "Group",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                                )
                            }
                        }
                    }

                    AppleGroupedCard {
                        Text(
                            "2. Payment & FX conversion",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EZField(
                                label = "Pay amount ($sourceCurrency)",
                                value = sourceAmountText,
                                onValueChange = { sourceAmountText = it; error = null },
                                modifier = Modifier.weight(1f).testTag("cross_settle_amount_input"),
                            )
                            EZField(
                                label = "Source curr",
                                value = sourceCurrency,
                                onValueChange = { sourceCurrency = it.uppercase().take(3) },
                                modifier = Modifier.weight(0.55f),
                            )
                        }
                        if (!sourceCurrency.equals(targetCurrency, ignoreCase = true)) {
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                EZField(
                                    label = "FX rate (1 $sourceCurrency = ? $targetCurrency)",
                                    value = fxRateText,
                                    onValueChange = { fxRateText = it },
                                    modifier = Modifier.weight(1f),
                                )
                                EZField(
                                    label = "Fee ($sourceCurrency)",
                                    value = fxFeeText,
                                    onValueChange = { fxFeeText = it },
                                    modifier = Modifier.weight(0.55f),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Target converted total: ${sharedMoney(targetCurrency, CurrencySpec.fromMinorUnitsDouble(targetMinor, targetCurrency))}",
                                style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                                color = colors.accentStrong,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        EZPillRow(
                            options = listOf("upi" to "UPI", "bank" to "Bank", "cash" to "Cash", "other" to "Other"),
                            selected = listOf("upi" to "UPI", "bank" to "Bank", "cash" to "Cash", "other" to "Other")
                                .firstOrNull { it.first == method } ?: ("other" to "Other"),
                            onSelect = { method = it.first },
                            label = { it.second },
                        )
                        if (remainderMinor > 0L) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Unallocated excess: ${sharedMoney(targetCurrency, CurrencySpec.fromMinorUnitsDouble(remainderMinor, targetCurrency))}",
                                style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                                color = colors.warning,
                            )
                            EZSegmentedSelector(
                                options = RemainderPolicy.entries,
                                selected = remainderPolicy,
                                onSelect = { remainderPolicy = it },
                                label = {
                                    if (it == RemainderPolicy.UNALLOCATED) "Keep unallocated" else "Record advance credit"
                                },
                            )
                        }
                    }

                    AppleGroupedCard {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Update personal wallet", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    "Logs paired loan transfer (excluded from expense charts)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = linkWallet, onCheckedChange = { linkWallet = it })
                        }
                        if (linkWallet && accounts.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            EZPillRow(
                                options = accounts,
                                selected = accounts.firstOrNull { it.id == selectedAccountId } ?: accounts.first(),
                                onSelect = { selectedAccountId = it.id },
                                label = { "${it.name} (${it.currency})" },
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        EZField("Notes (optional)", notes, { notes = it })
                    }

                    error?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = colors.destructive)
                    }

                    EZButton(
                        text = if (saving) "Applying Batch…" else "Apply Cross-Settlement",
                        onClick = {
                            if (saving) return@EZButton
                            if (chosenBuckets.isEmpty()) {
                                error = "Select at least one open balance."
                                return@EZButton
                            }
                            if (sourceMinor <= 0L || targetMinor <= 0L) {
                                error = "Enter a valid settlement amount greater than zero."
                                return@EZButton
                            }
                            saving = true
                            error = null
                            scope.launch {
                                val resolvedContactId = contactId ?: chosenBuckets.firstNotNullOfOrNull { it.contactId }
                                val req = CrossSettlementPlanRequest(
                                    counterpartyName = counterpartyName,
                                    contactId = resolvedContactId,
                                    buckets = chosenBuckets,
                                    allocationsMinorByBucketId = allocations,
                                    targetCurrency = targetCurrency,
                                    targetAmountMinor = targetMinor,
                                    sourceCurrency = sourceCurrency,
                                    sourceAmountMinor = sourceMinor,
                                    fxRate = fxRate,
                                    fxFeeMinor = fxFeeMinor,
                                    feeCurrency = if (fxFeeMinor > 0L) sourceCurrency else null,
                                    method = method,
                                    accountId = if (linkWallet) selectedAccountId.ifBlank { null } else null,
                                    linkWallet = linkWallet,
                                    remainderPolicy = remainderPolicy,
                                    notes = notes.ifBlank { null },
                                )
                                repo.applyBatch(req).fold(
                                    onSuccess = { batch ->
                                        saving = false
                                        onApplied(batch)
                                    },
                                    onFailure = { e ->
                                        saving = false
                                        error = e.message ?: "Could not apply cross-settlement"
                                    },
                                )
                            }
                        },
                        enabled = !saving,
                        modifier = Modifier.testTag("cross_settle_apply_button"),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/**
 * Greedy allocation strictly restricted to buckets matching [targetCurrency] so
 * different currency minor units are never mixed.
 */
internal fun allocateCrossBucketsSameCurrency(
    buckets: List<CrossDebtBucket>,
    targetMinor: Long,
    targetCurrency: String,
): Map<String, Long> {
    var remaining = targetMinor
    val map = LinkedHashMap<String, Long>()
    for (bucket in buckets) {
        if (remaining <= 0L) break
        if (!bucket.currency.equals(targetCurrency, ignoreCase = true)) continue
        val neededMinor = abs(bucket.openMinor)
        val take = minOf(remaining, neededMinor)
        if (take > 0L) {
            map[bucket.id] = take
            remaining -= take
        }
    }
    return map
}


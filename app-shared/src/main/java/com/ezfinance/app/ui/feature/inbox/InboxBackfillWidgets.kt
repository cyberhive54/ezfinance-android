package com.ezfinance.app.ui.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.ezfinance.app.data.capture.BackfillRunState
import com.ezfinance.app.data.repository.requiresLast4ForWalletType
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.theme.LocalAppColors
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun fmtCount(value: Int): String =
    NumberFormat.getNumberInstance(Locale("en", "IN")).format(value)

internal fun fmtScanDate(epochMs: Long): String = runCatching {
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
        .toLocalDate()
        .format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
}.getOrDefault("")

@Composable
internal fun BackfillDurationRow(
    selectedDays: Int,
    onSelectDays: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            "Scan window",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AppleSegmentedControl(
            options = listOf(90, 365, 0),
            selected = selectedDays,
            onSelect = onSelectDays,
            label = { days ->
                when (days) {
                    0 -> "All"
                    365 -> "1 year"
                    else -> "90 days"
                }
            },
            modifier = Modifier.testTag("backfill_duration_selector"),
        )
    }
}

@Composable
internal fun BackfillBanner(
    state: InboxUiState,
    onView: () -> Unit,
    onResume: () -> Unit,
    onDismiss: () -> Unit,
) {
    val bf = state.backfill ?: return
    if (bf.status == "idle" || bf.updatedAtMs == state.dismissedBackfillAt) return
    when (bf.status) {
        "running" -> Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Scanning SMS… ${fmtCount(bf.scannedCount)} of ${fmtCount(bf.totalCount)} • ${bf.percent}% • ${bf.foundCount} found",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onView, modifier = Modifier.testTag("backfill_banner_view")) { Text("View") }
        }
        "paused", "interrupted", "failed" -> EZCard {
            val headline = when (bf.status) {
                "paused" -> "SMS scan paused at ${bf.percent}%"
                "failed" -> "SMS scan stopped at ${bf.percent}%"
                else -> "SMS scan interrupted at ${bf.percent}%"
            }
            Text(headline, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "${fmtCount(bf.scannedCount)} of ${fmtCount(bf.totalCount)} messages scanned • ${bf.foundCount} new found. " +
                    "Resume continues from the exact next message.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EZButton("Resume scan", onClick = onResume, modifier = Modifier.weight(1f).testTag("backfill_resume_button"))
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
        }
        "done" -> EZCard {
            Text(
                "Scan complete",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "${fmtCount(bf.scannedCount)} of ${fmtCount(bf.totalCount)} messages scanned • " +
                    "${bf.foundCount} new found • ${bf.mergedCount} merged • ${bf.duplicateCount} already seen. " +
                    "Review them below before saving anything.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        }
    }
}

@Composable
private fun BackfillStatRow(label: String, value: Int, isError: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            fmtCount(value),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun BackfillModal(
    state: BackfillRunState,
    onDismissToBackground: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancelScan: () -> Unit,
) {
    val colors = LocalAppColors.current
    val isRunning = state.status == "running"
    val isResumable = state.status in setOf("paused", "interrupted", "failed")
    val isDone = state.status == "done"
    val title = when (state.status) {
        "running" -> "Scanning SMS inbox"
        "paused" -> "Scan paused"
        "done" -> "Scan complete"
        "failed" -> "Scan stopped"
        "interrupted" -> "Scan interrupted"
        else -> "SMS scan"
    }
    val subtitle = when (state.status) {
        "done" -> "Every message in the selected range was checked. Detected payments are waiting in your Inbox for review."
        "paused", "interrupted", "failed" -> "The scan stopped safely. Resume picks up at the exact next message."
        else -> "Reading bank & UPI messages stored on this phone. Progress saves every batch."
    }
    Dialog(onDismissRequest = onDismissToBackground) {
        Box(
            Modifier
                .width(340.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                .padding(24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    AppleStatusPill(
                        text = when {
                            isRunning -> "Live Scan"
                            isDone -> "Finished"
                            isResumable -> "Paused"
                            else -> "Ready"
                        },
                        color = if (isRunning) colors.accentStrong else colors.success,
                        backgroundColor = if (isRunning) colors.accentSoft else colors.success.copy(alpha = 0.14f),
                    )
                    if (isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.accent,
                        )
                    }
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinearProgressIndicator(
                    progress = { state.fraction },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        if (state.totalCount > 0) {
                            "${fmtCount(state.scannedCount)} of ${fmtCount(state.totalCount)} messages"
                        } else {
                            "Counting messages in range…"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${state.percent}%",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.accentStrong,
                        modifier = Modifier.testTag("backfill_percent_label"),
                    )
                }
                val merchant = state.lastMerchant
                if (merchant != null && state.foundCount + state.mergedCount > 0) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                merchant,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                "${state.lastCategory ?: "Payment"} • ${fmtCount(state.foundCount + state.mergedCount)} found",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BackfillStatRow("New transactions found", state.foundCount)
                    BackfillStatRow("Merged from another source", state.mergedCount)
                    BackfillStatRow("Already seen — skipped", state.duplicateCount)
                    BackfillStatRow("Not bank / UPI — skipped", state.skippedNonBankCount)
                    BackfillStatRow("Not a payment — skipped", state.skippedNotPaymentCount)
                    if (state.failedCount > 0) {
                        BackfillStatRow("Failed to save", state.failedCount, isError = true)
                    }
                }
                if (state.rangeEndMs > 0) {
                    Text(
                        "Range ${fmtScanDate(state.rangeStartMs)} – ${fmtScanDate(state.rangeEndMs)} • " +
                            "runs strictly on this device.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when {
                    isRunning -> {
                        EZButton(
                            "Run in background",
                            onClick = onDismissToBackground,
                            modifier = Modifier.testTag("backfill_run_background"),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onPause, modifier = Modifier.testTag("backfill_pause_button")) { Text("Pause") }
                            TextButton(onClick = onCancelScan, modifier = Modifier.testTag("backfill_cancel_button")) { Text("Cancel scan") }
                        }
                    }
                    isResumable -> {
                        EZButton("Resume scan", onClick = onResume, modifier = Modifier.testTag("backfill_modal_resume"))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onDismissToBackground) { Text("Close") }
                            TextButton(onClick = onCancelScan) { Text("Cancel scan") }
                        }
                    }
                    isDone -> {
                        EZButton(
                            "Review detected payments",
                            onClick = onDismissToBackground,
                            modifier = Modifier.testTag("backfill_review_button"),
                        )
                    }
                    else -> {
                        TextButton(onClick = onDismissToBackground) { Text("Close") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WalletLinkingBanner(
    state: InboxUiState,
    onOpenWizard: () -> Unit,
    onDismiss: () -> Unit,
) {
    val count = state.linkCandidates.size
    if (count == 0 || state.linkingDismissed) return
    val colors = LocalAppColors.current
    val first = state.linkCandidates.first()
    EZCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AppleStatusPill(
                text = if (state.hasZeroNonCashWallets) "New accounts found" else "Wallet mapping",
                color = colors.accentStrong,
                backgroundColor = colors.accentSoft,
            )
            Text(
                "$count card/bank${if (count == 1) "" else "s"} unlinked",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (state.hasZeroNonCashWallets) {
                "Stage ${first.suggestedName} for 1-tap wallet creation & automatic future matching."
            } else {
                "Link ${first.suggestedName} to one of your saved wallets so SMS messages auto-assign."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EZButton(
                if (state.hasZeroNonCashWallets) "Confirm wallets ($count)" else "Link wallets ($count)",
                onClick = onOpenWizard,
                modifier = Modifier.weight(1f).testTag("open_wallet_linking_wizard"),
            )
            TextButton(onClick = onDismiss) { Text("Later") }
        }
    }
}

@Composable
internal fun WalletLinkingWizardModal(
    state: InboxUiState,
    viewModel: InboxViewModel,
) {
    if (!state.showLinkingWizard) return
    val candidate = state.linkCandidates.getOrNull(state.linkingStepIndex)
        ?: state.linkCandidates.firstOrNull()
        ?: return
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val nonCashWallets = remember(state.accounts) {
        state.accounts.filter { it.isActive && !it.type.equals("cash", ignoreCase = true) }
    }
    var createMode by remember(candidate.key, state.hasZeroNonCashWallets) {
        mutableStateOf(state.hasZeroNonCashWallets || nonCashWallets.isEmpty())
    }
    var selectedAccountId by remember(candidate.key) {
        mutableStateOf(candidate.prematchedAccountId ?: nonCashWallets.firstOrNull()?.id)
    }
    var walletName by remember(candidate.key) { mutableStateOf(candidate.suggestedName) }
    var walletType by remember(candidate.key) { mutableStateOf(candidate.suggestedType) }
    var last4 by remember(candidate.key) { mutableStateOf(candidate.last4.orEmpty()) }
    var openingText by remember(candidate.key) {
        mutableStateOf(candidate.suggestedOpeningBalance?.toString() ?: "0")
    }

    Dialog(onDismissRequest = viewModel::closeLinkingWizard) {
        Box(
            Modifier
                .width(340.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(26.dp))
                .padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (createMode) "Confirm detected wallet" else "Link SMS to wallet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "${state.linkingStepIndex + 1} / ${state.linkCandidates.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accentStrong,
                    )
                }
                Text(
                    "Detected ${candidate.itemCount} SMS from ${candidate.bankLabel}" +
                        (candidate.last4?.let { " ending ··$it" } ?: "") + ".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (nonCashWallets.isNotEmpty()) {
                    EZPillRow(
                        options = listOf(false to "Existing wallet", true to "Create new"),
                        selected = listOf(false to "Existing wallet", true to "Create new")
                            .first { it.first == createMode },
                        onSelect = { createMode = it.first },
                        label = { it.second },
                    )
                }
                if (!createMode && nonCashWallets.isNotEmpty()) {
                    Text(
                        if (candidate.prematchedAccountId != null) {
                            "Matched by ending digits — confirm below to save this bank rule:"
                        } else {
                            "Pick which wallet this account belongs to:"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    EZPillRow(
                        options = nonCashWallets,
                        selected = nonCashWallets.firstOrNull { it.id == selectedAccountId },
                        onSelect = { selectedAccountId = it.id },
                        label = { w -> listOfNotNull(w.name, w.last4?.let { "··$it" }).joinToString(" ") },
                    )
                    EZButton(
                        "Confirm & save link",
                        onClick = {
                            selectedAccountId?.let { id ->
                                viewModel.confirmLinkWallet(candidate, id, context)
                            }
                        },
                        enabled = !state.isBusy && selectedAccountId != null,
                        modifier = Modifier.testTag("wizard_confirm_link_button"),
                    )
                } else {
                    EZField("Wallet name", walletName, { walletName = it })
                    EZPillRow(
                        options = listOf("savings", "checking", "credit", "investment"),
                        selected = walletType,
                        onSelect = { walletType = it },
                        label = { it.replaceFirstChar { c -> c.uppercase() } },
                    )
                    if (requiresLast4ForWalletType(walletType)) {
                        EZField("Last 4 digits (required)", last4, {
                            last4 = it.filter { ch -> ch.isDigit() }.take(4)
                        })
                    }
                    EZField("Opening balance (${candidate.currency})", openingText, { openingText = it })
                    EZButton(
                        "1-Tap Create & Link",
                        onClick = {
                            viewModel.createAndLinkSuggestedWallet(
                                candidate = candidate,
                                name = walletName,
                                type = walletType,
                                last4 = last4,
                                openingBalance = openingText.toDoubleOrNull() ?: 0.0,
                                context = context,
                            )
                        },
                        enabled = !state.isBusy,
                        modifier = Modifier.testTag("wizard_create_link_button"),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = viewModel::skipLinkingCandidate, enabled = !state.isBusy) {
                        Text("Skip")
                    }
                    TextButton(onClick = viewModel::closeLinkingWizard, enabled = !state.isBusy) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

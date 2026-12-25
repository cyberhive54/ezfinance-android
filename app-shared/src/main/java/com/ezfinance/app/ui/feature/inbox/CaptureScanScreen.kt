package com.ezfinance.app.ui.feature.inbox

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.data.capture.BackfillRunState
import com.ezfinance.app.data.repository.CapturedItem
import com.ezfinance.app.ui.common.AppleDatePickerDialog
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.theme.LocalAppColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CaptureScanScreen(
    onBack: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenSetup: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CaptureScanViewModel = viewModel { CaptureScanViewModel() },
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.start(context) }
    LaunchedEffect(state.presetDays, state.customRange, state.startDate, state.endDate) {
        viewModel.refreshEstimate(context)
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshEstimate(context)
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.startNewScan(context)
    }
    val launchStart: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startNewScan(context)
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("scan_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text(
                "Scan SMS inbox",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (state.isRunning) {
                AppleStatusPill(
                    text = "Scanning ${state.backfill.percent}%",
                    color = colors.accentStrong,
                    backgroundColor = colors.accentSoft,
                )
            } else if (state.isDone) {
                AppleStatusPill(
                    text = "Finished",
                    color = colors.success,
                    backgroundColor = colors.success.copy(alpha = 0.14f),
                )
            } else if (state.isResumable) {
                AppleStatusPill(
                    text = "Paused",
                    color = colors.warning,
                    backgroundColor = colors.warning.copy(alpha = 0.14f),
                )
            }
        }

        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.accent)
            }
        } else {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!state.smsPermission) {
                    ScanNoticeCard(
                        title = "SMS permission needed",
                        body = "EZfinance needs SMS access to read bank and UPI messages stored on this phone.",
                        primaryText = "Grant SMS permission",
                        onPrimary = {
                            smsPermissionLauncher.launch(
                                arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS),
                            )
                        },
                        secondaryText = "Open AutoCapture setup",
                        onSecondary = onOpenSetup,
                    )
                } else if (!state.scanEnabled) {
                    ScanNoticeCard(
                        title = "SMS inbox scan is off",
                        body = "Turn on SMS inbox scan in AutoCapture setup to run a backward scan.",
                        primaryText = "Open AutoCapture setup",
                        onPrimary = onOpenSetup,
                        secondaryText = null,
                        onSecondary = null,
                    )
                }

                if (state.backfill.status != "idle" && state.backfill.updatedAtMs > 0L) {
                    ScanDashboardCard(
                        state = state,
                        onPause = { viewModel.pauseScan(context) },
                        onResume = { viewModel.resumeScan(context) },
                        onCancel = { viewModel.cancelScan(context) },
                        onReview = onOpenReview,
                        onScanAgain = launchStart,
                    )
                }

                if (!state.isRunning) {
                    AppleSectionHeader(title = "Scan window")
                    EZCard {
                        EZPillRow(
                            options = listOf(30, 90, 365, 0, -1),
                            selected = if (state.customRange) -1 else state.presetDays,
                            onSelect = { choice ->
                                if (choice < 0) viewModel.selectCustom() else viewModel.selectPreset(choice)
                            },
                            label = { days ->
                                when (days) {
                                    30 -> "30 days"
                                    90 -> "90 days"
                                    365 -> "1 year"
                                    0 -> "All"
                                    else -> "Custom"
                                }
                            },
                            modifier = Modifier.testTag("scan_range_selector"),
                        )
                        if (state.customRange) {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("From", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                                    TextButton(onClick = { showStartPicker = true }) {
                                        Text(prettyScanDate(state.startDate))
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("To", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                                    TextButton(onClick = { showEndPicker = true }) {
                                        Text(prettyScanDate(state.endDate))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        val estimate = state.estimateCount
                        if (estimate != null) {
                            Text(
                                "${fmtCount(estimate)} message(s) in this range",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                "Grant SMS permission to count messages in this range.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (!state.isDone) {
                        val resumable = state.isResumable
                        if (resumable) {
                            EZButton(
                                "Resume scan (${state.backfill.percent}%)",
                                onClick = { viewModel.resumeScan(context) },
                                enabled = state.scanEnabled && state.smsPermission && !state.starting,
                                modifier = Modifier.testTag("scan_resume_button"),
                            )
                            AppleSecondaryButton(
                                "Start a new scan instead",
                                onClick = launchStart,
                                enabled = state.scanEnabled && state.smsPermission && !state.starting,
                            )
                        } else {
                            EZButton(
                                text = if (state.starting) "Starting…" else "Start scan",
                                onClick = launchStart,
                                enabled = state.scanEnabled && state.smsPermission && !state.starting && !state.isRunning,
                                modifier = Modifier.testTag("scan_start_button"),
                            )
                        }
                    }
                }

                if (state.preview.isNotEmpty()) {
                    AppleSectionHeader(title = "Found so far")
                    state.preview.forEach { item -> ScanPreviewRow(item) }
                }

                state.error?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = scheme.error)
                }
                state.message?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = colors.accentStrong)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showStartPicker) {
        AppleDatePickerDialog(
            initialDateIso = state.startDate,
            onDismiss = { showStartPicker = false },
            onConfirm = {
                showStartPicker = false
                viewModel.setStartDate(it)
            },
        )
    }
    if (showEndPicker) {
        AppleDatePickerDialog(
            initialDateIso = state.endDate,
            onDismiss = { showEndPicker = false },
            onConfirm = {
                showEndPicker = false
                viewModel.setEndDate(it)
            },
        )
    }
}

@Composable
private fun ScanNoticeCard(
    title: String,
    body: String,
    primaryText: String,
    onPrimary: () -> Unit,
    secondaryText: String?,
    onSecondary: (() -> Unit)?,
) {
    EZCard {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        EZButton(primaryText, onClick = onPrimary)
        if (secondaryText != null && onSecondary != null) {
            Spacer(Modifier.height(6.dp))
            AppleSecondaryButton(secondaryText, onClick = onSecondary)
        }
    }
}

@Composable
private fun ScanDashboardCard(
    state: ScanUiState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onReview: () -> Unit,
    onScanAgain: () -> Unit,
) {
    val bf = state.backfill
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val title = when (bf.status) {
        "running" -> "Scanning SMS inbox"
        "paused" -> "Scan paused"
        "interrupted" -> "Scan interrupted"
        "failed" -> "Scan stopped"
        "done" -> "Scan complete"
        else -> "SMS scan"
    }
    AppleHeroCard(accentColor = if (bf.status == "done") colors.success else colors.accent) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("${bf.percent}%", style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle), color = colors.accentStrong)
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { bf.fraction },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (bf.totalCount > 0) {
                "${fmtCount(bf.scannedCount)} of ${fmtCount(bf.totalCount)} messages · ${fmtCount(bf.foundCount)} found"
            } else {
                "Counting messages in range…"
            },
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        if (bf.rangeEndMs > 0) {
            Text(
                "Range ${fmtScanDate(bf.rangeStartMs)} – ${fmtScanDate(bf.rangeEndMs)} · runs on this device",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
        bf.lastMerchant?.takeIf { it.isNotBlank() }?.let { merchant ->
            Spacer(Modifier.height(6.dp))
            Text(
                "Latest: $merchant · ${bf.lastCategory ?: "Payment"}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(8.dp))
        ScanStatRow("New transactions found", bf.foundCount)
        ScanStatRow("Merged from another source", bf.mergedCount)
        ScanStatRow("Already seen — skipped", bf.duplicateCount)
        ScanStatRow("Not bank / UPI — skipped", bf.skippedNonBankCount)
        ScanStatRow("Not a payment — skipped", bf.skippedNotPaymentCount)
        if (bf.failedCount > 0) ScanStatRow("Failed to save", bf.failedCount, isError = true)
        Spacer(Modifier.height(10.dp))
        when (bf.status) {
            "running" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EZButton("Pause", onClick = onPause, modifier = Modifier.weight(1f).testTag("scan_pause_button"))
                TextButton(onClick = onCancel) { Text("Cancel scan", color = colors.destructive) }
            }
            "paused", "interrupted", "failed" -> {
                EZButton("Resume scan", onClick = onResume, modifier = Modifier.testTag("scan_dashboard_resume"))
                TextButton(onClick = onCancel) { Text("Cancel scan", color = colors.destructive) }
            }
            "done" -> {
                if (state.pendingCount > 0) {
                    EZButton(
                        "Review ${fmtCount(state.pendingCount)} payment(s)",
                        onClick = onReview,
                        modifier = Modifier.testTag("scan_review_button"),
                    )
                }
                Spacer(Modifier.height(6.dp))
                AppleSecondaryButton("Scan again", onClick = onScanAgain)
            }
            else -> Unit
        }
    }
}

@Composable
private fun ScanStatRow(label: String, value: Int, isError: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            fmtCount(value),
            style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
            fontWeight = FontWeight.SemiBold,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ScanPreviewRow(item: CapturedItem) {
    val f = item.fields
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    EZCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    f.merchant?.takeIf { it.isNotBlank() } ?: "Payment",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    "${fmtDateTime(item.row.capturedAt)} · ${(f.sources.ifEmpty { listOf(item.row.source) }).joinToString(" + ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                f.amount?.let { money(f.currency, it) } ?: "—",
                style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                color = if (f.direction == "credit") colors.success else scheme.onSurface,
            )
        }
    }
}

private fun prettyScanDate(iso: String): String = runCatching {
    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
}.getOrDefault(iso)

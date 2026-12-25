package com.ezfinance.app.ui.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.ezfinance.app.data.BackupPrefs
import com.ezfinance.app.data.BackupPrefsStore
import com.ezfinance.app.data.PrivacyPrefs
import com.ezfinance.app.data.PrivacyStore
import com.ezfinance.app.data.local.LocalDataWiper
import com.ezfinance.app.data.repository.ExportRepository
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Export, Backup & Start Fresh screen:
 * - Export ZIP snapshot and CSV import wizard.
 * - Start fresh (full local data wipe) protected by multi-step confirmation.
 */
@Composable
fun ExportBackupScreen(
    onOpenImport: () -> Unit,
    onWipedAllData: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val backupStore = remember(context) { BackupPrefsStore(context) }
    val backupPrefs by backupStore.preferences.collectAsState(BackupPrefs())
    val privacyStore = remember(context) { PrivacyStore(context) }
    val privacyPrefs by privacyStore.preferences.collectAsState(PrivacyPrefs())
    var showReAuth by remember { mutableStateOf(false) }
    val exporter = remember { ExportRepository() }
    var isExporting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingName by remember { mutableStateOf("") }

    // Multi-step Start Fresh wipe confirmation state
    var wipeStep by remember { mutableStateOf(0) } // 0=idle, 1=first confirm, 2=type DELETE confirm
    var wipeConfirmText by remember { mutableStateOf("") }
    var isWiping by remember { mutableStateOf(false) }
    val sound = rememberFeedbackSound()

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val bytes = pendingBytes
        if (uri != null && bytes != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                            ?: error("Could not open the destination.")
                    }
                }.fold(
                    onSuccess = {
                        backupStore.recordBackup(Instant.now().toString(), pendingName)
                        message = "Backup saved as $pendingName."
                        error = null
                        sound(FeedbackSound.Success)
                    },
                    onFailure = {
                        error = "The backup file could not be written. Try again."
                        sound(FeedbackSound.Error)
                    },
                )
            }
        }
        pendingBytes = null
    }

    fun startExport() {
        if (isExporting) return
        isExporting = true
        error = null
        message = null
        scope.launch {
            exporter.exportZip().fold(
                onSuccess = { bytes ->
                    val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
                        .withZone(ZoneId.systemDefault()).format(Instant.now())
                    pendingName = "ezfinance-backup-$stamp.zip"
                    pendingBytes = bytes
                    isExporting = false
                    saveLauncher.launch(pendingName)
                },
                onFailure = {
                    isExporting = false
                    error = "The export could not be built. Try again."
                    sound(FeedbackSound.Error)
                },
            )
        }
    }

    fun exportZip() {
        if (privacyPrefs.pinEnabled) showReAuth = true else startExport()
    }

    SettingsList(modifier) {
        item {
            AppleHeroCard(accentColor = colors.accent) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Export & Import",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Build a ZIP snapshot of your data or import CSVs to personal and ledger tables.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (backupPrefs.lastBackupAt.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Last backup: ${backupPrefs.lastBackupName} · ${backupPrefs.lastBackupAt.take(10)}",
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        color = colors.accentStrong,
                    )
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = colors.destructive, style = MaterialTheme.typography.labelMedium)
                }
                message?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = colors.success, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(14.dp))
                EZButton(
                    if (isExporting) "Building ZIP…" else "Export ZIP (preview)",
                    ::exportZip,
                    enabled = !isExporting,
                )
                Spacer(Modifier.height(8.dp))
                AppleSecondaryButton(text = "Import CSV", onClick = onOpenImport)
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppleSectionHeader(title = "Auto-backup preference")
                AppleStatusPill(
                    text = "Coming soon",
                    color = colors.warning,
                    backgroundColor = colors.warning.copy(alpha = 0.14f),
                )
            }
        }
        item {
            SettingsInsetCard {
                ToggleRow("Back up automatically", backupPrefs.autoBackupEnabled) {
                    scope.launch { backupStore.setAutoBackup(it, backupPrefs.autoBackupFrequency) }
                }
                Spacer(Modifier.height(10.dp))
                AppleSegmentedControl(
                    options = listOf("weekly", "monthly"),
                    selected = backupPrefs.autoBackupFrequency,
                    onSelect = { frequency ->
                        scope.launch { backupStore.setAutoBackup(backupPrefs.autoBackupEnabled, frequency) }
                    },
                    label = { if (it == "weekly") "Weekly" else "Monthly" },
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Scheduled background backups will ship once the updated backup schema is finalized.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { AppleSectionHeader(title = "Start fresh") }
        item {
            SettingsInsetCard {
                Text(
                    "Erase all local data",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.destructive,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Permanently removes all wallets, transactions, budgets, goals, contacts, bills, PIN lock, security questions, and profile preferences on this device, and restarts setup from scratch.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                AppleDestructiveButton(
                    text = if (isWiping) "Wiping local data…" else "Start fresh (wipe all data)",
                    onClick = { wipeStep = 1 },
                    enabled = !isWiping,
                    outlined = false,
                    modifier = Modifier.testTag("start_fresh_wipe_button"),
                )
            }
        }
    }

    if (showReAuth) {
        ReAuthDialog(
            store = privacyStore,
            prefs = privacyPrefs,
            onSuccess = {
                showReAuth = false
                startExport()
            },
            onDismiss = { showReAuth = false },
        )
    }

    if (wipeStep == 1) {
        AppleConfirmModal(
            title = "Start fresh?",
            message = "This will permanently delete every wallet, transaction, budget, goal, ledger entry, PIN lock, and setting stored on this device. This cannot be undone.",
            confirmLabel = "Continue",
            destructive = true,
            onConfirm = {
                wipeConfirmText = ""
                wipeStep = 2
            },
            onDismiss = { wipeStep = 0 },
        )
    }

    if (wipeStep == 2) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { if (!isWiping) wipeStep = 0 }) {
            com.ezfinance.app.ui.common.GlassDialog {
                Text(
                    "Final confirmation",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.destructive,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Type WIPE below to permanently erase all local data and return to setup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                EZField(
                    label = "Type WIPE to confirm",
                    value = wipeConfirmText,
                    onValueChange = { wipeConfirmText = it.uppercase() },
                )
                Spacer(Modifier.height(16.dp))
                AppleDestructiveButton(
                    text = if (isWiping) "Wiping…" else "Erase everything",
                    enabled = !isWiping && wipeConfirmText.trim() == "WIPE",
                    onClick = {
                        isWiping = true
                        scope.launch {
                            LocalDataWiper.wipeAllLocalData(context)
                            isWiping = false
                            wipeStep = 0
                            sound(FeedbackSound.Success)
                            onWipedAllData()
                        }
                    },
                    modifier = Modifier.testTag("confirm_final_wipe_button"),
                )
                Spacer(Modifier.height(8.dp))
                AppleSecondaryButton(
                    text = "Cancel",
                    enabled = !isWiping,
                    onClick = { wipeStep = 0 },
                )
            }
        }
    }
}

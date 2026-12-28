package com.ezfinance.app.ui.feature.settings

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.capture.CapturePreferences
import com.ezfinance.app.data.capture.CapturePrefs
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Notifications sub-screen: live AutoCapture push alerts + activity inbox toggles. */
@Composable
fun NotificationsSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val capturePrefs = remember(context) { CapturePrefs(context) }
    val captureState by capturePrefs.preferences.collectAsState(CapturePreferences())
    val backupAlerts = remember { PlatformRuntime.backendOrNull()?.backupAlerts }
    val noBackupAlertsFlow = remember { MutableStateFlow(false) }
    val backupAlertsEnabled by (backupAlerts?.enabled ?: noBackupAlertsFlow).collectAsState()
    val scope = rememberCoroutineScope()
    SettingsList(modifier) {
        item {
            AppleHeroCard(accentColor = colors.accent) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Notification controls",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    AppleStatusPill(
                        text = "Active",
                        color = colors.success,
                        backgroundColor = colors.success.copy(alpha = 0.14f),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Manage AutoCapture local push alerts and choose which activity categories appear in your Review inbox.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { AppleSectionHeader(title = "AutoCapture push alerts") }
        item {
            SettingsInsetCard {
                ToggleRow(
                    label = "New detected transaction alerts",
                    checked = captureState.newTransactionPushEnabled,
                    subtitle = "Local notification on the AutoCapture channel when live SMS or app notifications capture a payment. Tap it to open that item's review.",
                ) { scope.launch { capturePrefs.setNewTransactionPushEnabled(it) } }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                ToggleRow(
                    label = "Balance mismatch alerts",
                    checked = captureState.balanceMismatchPushEnabled,
                    subtitle = "Notify when the latest SMS balance differs from a wallet's balance.",
                ) { scope.launch { capturePrefs.setBalanceMismatchPushEnabled(it) } }
            }
        }
        if (backupAlerts != null) {
            item { AppleSectionHeader(title = "Backup alerts") }
            item {
                SettingsInsetCard {
                    ToggleRow(
                        label = "Automatic backup alerts",
                        checked = backupAlertsEnabled,
                        subtitle = "Notify when an automatic Google Drive backup completes or fails. Requires Android notification permission.",
                    ) { backupAlerts.setEnabled(it) }
                }
            }
        }
        item { AppleSectionHeader(title = "Review & Inbox alerts") }
        item {
            SettingsInsetCard {
                Text(
                    "Choose which activity categories appear in your Review inbox.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow("Expenses", state.notifications.expenses) { viewModel.setNotification("expenses", it) }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                ToggleRow("Settlements", state.notifications.settlements) { viewModel.setNotification("settlements", it) }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                ToggleRow("Comments", state.notifications.comments) { viewModel.setNotification("comments", it) }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                ToggleRow("Members", state.notifications.members) { viewModel.setNotification("members", it) }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                ToggleRow("Other", state.notifications.other) { viewModel.setNotification("other", it) }
            }
        }
    }
}

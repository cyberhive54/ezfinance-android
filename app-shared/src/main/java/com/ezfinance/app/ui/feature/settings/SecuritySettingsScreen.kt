package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.theme.LocalAppColors

/**
 * Security sub-screen: marked Coming soon while offline-first is default;
 * unlocks cloud password & session actions once optional Supabase Cloud sign-in is active.
 */
@Composable
fun SecuritySettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val colors = LocalAppColors.current
    val isSignedIn = PlatformRuntime.currentUser() != null
    var showDeleteDemo by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    val sound = rememberFeedbackSound()
    LaunchedEffect(state.error, state.message) {
        if (state.error != null) sound(FeedbackSound.Error)
        if (state.message != null) sound(FeedbackSound.Success)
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
                        "Cloud account security",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    AppleStatusPill(
                        text = if (isSignedIn) "Cloud active" else "Coming soon",
                        color = if (isSignedIn) colors.success else colors.warning,
                        backgroundColor = (if (isSignedIn) colors.success else colors.warning).copy(alpha = 0.14f),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (isSignedIn) {
                        "Signed in with Supabase Cloud. Password and session controls below apply to your cloud account."
                    } else {
                        "EZfinance runs offline-first by default with no required account or password. Cloud sign-in, password reset, and remote session controls are in development and will unlock automatically when you connect optional Supabase Cloud."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item { AppleSectionHeader(title = "Password") }
        item {
            SettingsInsetCard {
                Text(
                    "Update your cloud account password or request a reset email.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                EZField("Current password", state.currentPassword, viewModel::onCurrentPasswordChange, password = true)
                Spacer(Modifier.height(8.dp))
                EZField("New password", state.newPassword, viewModel::onNewPasswordChange, password = true)
                Spacer(Modifier.height(8.dp))
                EZField("Confirm password", state.confirmPassword, viewModel::onConfirmPasswordChange, password = true)
                state.error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = colors.destructive, style = MaterialTheme.typography.labelMedium)
                }
                state.message?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = colors.success, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(12.dp))
                EZButton("Change password", viewModel::changePassword, enabled = isSignedIn && !state.isSaving)
                Spacer(Modifier.height(8.dp))
                AppleSecondaryButton("Request reset link", viewModel::requestResetLink, enabled = isSignedIn)
            }
        }
        if (isSignedIn) {
            item { AppleSectionHeader(title = "Session") }
            item {
                SettingsSignOutRow(onClick = { confirmSignOut = true })
            }
            item {
                SettingsFootnote("Signing out clears your Munim AI key stored on this device.")
            }
        }
        item { AppleSectionHeader(title = "Account erasure") }
        item {
            SettingsInsetCard {
                Text(
                    "Coming soon: permanent server-side cloud account deletion isn't wired yet. For clearing data on this device, use Start fresh in Export, Backup & Reset.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                AppleDestructiveButton(
                    text = "Delete cloud account (coming soon)",
                    onClick = { showDeleteDemo = true },
                    outlined = true,
                )
            }
        }
    }

    if (confirmSignOut) {
        AppleConfirmModal(
            title = "Sign out?",
            message = "Your data stays safe on this phone. Your Munim AI key and cloud session will be cleared.",
            confirmLabel = "Sign out",
            destructive = true,
            onConfirm = {
                confirmSignOut = false
                viewModel.signOut()
            },
            onDismiss = { confirmSignOut = false },
        )
    }

    if (showDeleteDemo) {
        AppleConfirmModal(
            title = "Cloud deletion coming soon",
            message = "No data was changed. Server-side cloud account deletion will ship alongside optional Supabase Cloud sign-in.",
            confirmLabel = "Got it",
            destructive = false,
            onConfirm = { showDeleteDemo = false },
            onDismiss = { showDeleteDemo = false },
        )
    }
}

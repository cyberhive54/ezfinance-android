package com.ezfinance.app.ui.feature.settings

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.avatar.DiceBearAvatars
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Profile sub-screen: offline-first display name (synced with onboarding name) and a
 * generated DiceBear avatar picker (Thumbs, Lorelei, Notionists, Shape Face — all CC0).
 * There is no profile photo upload or remote profile image flow.
 */
@Composable
fun ProfileSettingsScreen(viewModel: ProfileViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val sound = rememberFeedbackSound()
    var confirmRemoveAvatar by remember { mutableStateOf(false) }

    val localPath = state.localAvatarPath
    var storedBitmap by remember(localPath) { mutableStateOf<Bitmap?>(null) }
    var selectedStyleId by remember {
        mutableStateOf(DiceBearAvatars.selectedStyleFromPath(localPath) ?: DiceBearAvatars.STYLES.first().id)
    }

    LaunchedEffect(localPath) {
        DiceBearAvatars.selectedStyleFromPath(localPath)?.let { selectedStyleId = it }
        storedBitmap = withContext(Dispatchers.IO) {
            if (localPath.isBlank()) {
                null
            } else {
                val file = File(localPath)
                if (file.exists()) runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() else null
            }
        }
    }

    LaunchedEffect(state.message, state.error) {
        if (state.message != null) sound(FeedbackSound.Success)
        if (state.error != null) sound(FeedbackSound.Error)
    }

    val hasStoredAvatar = localPath.isNotBlank()

    SettingsList(modifier) {
        if (PlatformRuntime.isOnlineAvailable()) {
        item {
            AppleHeroCard(accentColor = colors.accent) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .background(colors.accentSoft)
                            .border(1.5.dp, colors.accent.copy(alpha = 0.28f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (storedBitmap != null) {
                            Image(
                                bitmap = storedBitmap!!.asImageBitmap(),
                                contentDescription = "Profile avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(96.dp),
                            )
                        } else {
                            Text(
                                profileInitials(state.name.ifBlank { state.profile?.fullName.orEmpty() }),
                                fontSize = 30.sp,
                                lineHeight = 34.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.accentStrong,
                            )
                        }
                        if (state.isSaving) {
                            Box(
                                Modifier
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Choose your avatar",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    EZPillRow(
                        options = DiceBearAvatars.STYLES,
                        selected = DiceBearAvatars.STYLES.firstOrNull { it.id == selectedStyleId },
                        onSelect = { selectedStyleId = it.id },
                        label = { it.label },
                        enabledFor = { !state.isSaving },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_avatar_styles"),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        DiceBearAvatars.NAMES.forEach { seed ->
                            AvatarOption(
                                styleId = selectedStyleId,
                                seed = seed,
                                selected = DiceBearAvatars.isSelected(localPath, selectedStyleId, seed),
                                enabled = !state.isSaving,
                                onClick = { viewModel.selectAvatar(selectedStyleId, seed) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Generated on this device · works offline · stored privately",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (hasStoredAvatar) {
                        Spacer(Modifier.height(10.dp))
                        AppleDestructiveButton(
                            text = "Remove avatar",
                            onClick = { confirmRemoveAvatar = true },
                            enabled = !state.isSaving,
                            outlined = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_remove_avatar_button"),
                        )
                    }
                    state.error?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = colors.destructive, style = MaterialTheme.typography.labelMedium)
                    }
                    state.message?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = colors.success, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        }
        item { AppleSectionHeader(title = "Profile details") }
        item {
            SettingsInsetCard(modifier = Modifier.fillMaxWidth()) {
                if (state.isLoading) {
                    Text(
                        "Loading your profile…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    EZField("Display name", state.name, viewModel::onNameChange)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Pre-filled from onboarding and saved locally on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Account mode",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            state.email.ifBlank { "Offline local profile" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    EZButton(
                        text = if (state.isSaving) "Saving…" else "Save profile",
                        onClick = viewModel::save,
                        enabled = !state.isSaving,
                        modifier = Modifier.testTag("profile_save_button"),
                    )
                }
            }
        }
    }

    if (confirmRemoveAvatar) {
        AppleConfirmModal(
            title = "Remove avatar?",
            message = "Your profile picture will revert to your initials.",
            confirmLabel = "Remove avatar",
            destructive = true,
            onConfirm = {
                confirmRemoveAvatar = false
                viewModel.removeAvatar()
            },
            onDismiss = { confirmRemoveAvatar = false },
        )
    }
}

@Composable
private fun AvatarOption(
    styleId: String,
    seed: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var bitmap by remember(styleId, seed) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(styleId, seed) {
        bitmap = withContext(Dispatchers.IO) {
            DiceBearAvatars.renderBitmap(context, styleId, seed, sizePx = 160)
        }
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Pressable(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.testTag("profile_avatar_option_${styleId}_${seed.lowercase()}"),
        ) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) colors.accent else colors.accent.copy(alpha = 0.28f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = "$seed avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp),
                    )
                } else {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
        }
        Text(
            text = seed,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.accentStrong else scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

internal fun profileInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}

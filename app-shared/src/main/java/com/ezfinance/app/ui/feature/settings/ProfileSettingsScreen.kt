package com.ezfinance.app.ui.feature.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.repository.validCloudinaryUrl
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL

/**
 * Profile sub-screen: offline-first display name (synced with onboarding name)
 * and on-device profile photo saved privately via Android Photo Picker (zero storage permission).
 */
@Composable
fun ProfileSettingsScreen(viewModel: ProfileViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val sound = rememberFeedbackSound()
    var pickedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var confirmRemovePhoto by remember { mutableStateOf(false) }

    val localPath = state.localAvatarPath
    val remoteUrl = state.profile?.avatarUrl
    var storedBitmap by remember(localPath, remoteUrl) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(localPath, remoteUrl) {
        storedBitmap = withContext(Dispatchers.IO) {
            if (localPath.isNotBlank()) {
                val file = File(localPath)
                if (file.exists()) {
                    runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                } else null
            } else if (!remoteUrl.isNullOrBlank() && validCloudinaryUrl(remoteUrl)) {
                runCatching { URL(remoteUrl).openStream().use { BitmapFactory.decodeStream(it) } }.getOrNull()
            } else {
                null
            }
        }
    }

    // Zero-permission Android Photo Picker (Play policy compliant).
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val processed = withContext(Dispatchers.IO) {
                    decodeAndResizeAvatar(context, uri)
                }
                if (processed != null) {
                    pickedBitmap = processed.first
                    viewModel.saveLocalPhoto(processed.second)
                } else {
                    viewModel.reportPhotoError("That image could not be read. Try choosing another photo.")
                }
            }
        }
    }

    LaunchedEffect(state.message, state.error) {
        if (state.message != null) {
            pickedBitmap = null
            sound(FeedbackSound.Success)
        }
        if (state.error != null) sound(FeedbackSound.Error)
    }

    val shownBitmap = pickedBitmap ?: storedBitmap
    val hasStoredPhoto = localPath.isNotBlank() || !remoteUrl.isNullOrBlank()

    SettingsList(modifier) {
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
                        if (shownBitmap != null) {
                            Image(
                                bitmap = shownBitmap.asImageBitmap(),
                                contentDescription = "Profile photo",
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
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppleSecondaryButton(
                            text = if (shownBitmap != null) "Change photo" else "Upload photo",
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            enabled = !state.isSaving,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profile_upload_photo_button"),
                        )
                        if (hasStoredPhoto && pickedBitmap == null) {
                            AppleDestructiveButton(
                                text = "Remove",
                                onClick = { confirmRemovePhoto = true },
                                enabled = !state.isSaving,
                                outlined = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_remove_photo_button"),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Saved privately on this device · works completely offline",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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

    if (confirmRemovePhoto) {
        AppleConfirmModal(
            title = "Remove profile photo?",
            message = "Your avatar will revert to your initials.",
            confirmLabel = "Remove photo",
            destructive = true,
            onConfirm = {
                confirmRemovePhoto = false
                pickedBitmap = null
                viewModel.removePhoto()
            },
            onDismiss = { confirmRemovePhoto = false },
        )
    }
}

private fun decodeAndResizeAvatar(context: Context, uri: android.net.Uri): Pair<Bitmap, ByteArray>? {
    val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    if (rawBytes.isEmpty()) return null
    val decoded = runCatching { BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) }.getOrNull()
        ?: return null
    val maxDim = 512
    val scale = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height, 1f)
    val resized = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    } else {
        decoded
    }
    val out = ByteArrayOutputStream()
    resized.compress(Bitmap.CompressFormat.JPEG, 88, out)
    return resized to out.toByteArray()
}

internal fun profileInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(1).uppercase()
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}

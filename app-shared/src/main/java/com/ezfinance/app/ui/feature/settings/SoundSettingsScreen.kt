package com.ezfinance.app.ui.feature.settings

import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.SoundFeedback
import com.ezfinance.app.ui.common.SpeakerIcon
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalHapticsEnabled

/** Sound & Haptics sub-screen: Apple grouped feedback controls + tactile previews. */
@Composable
fun SoundSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val prefs = state.theme
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val hapticsNow = LocalHapticsEnabled.current
    val vibrator = remember {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            ?: context.getSystemService(Vibrator::class.java)
    }

    SettingsList(modifier) {
        item { AppleSectionHeader(title = "Haptics") }
        item {
            SettingsInsetCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppleIconBadge(
                        icon = SpeakerIcon,
                        tint = colors.accentStrong,
                        containerColor = colors.accentSoft,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Tactile feedback on press, toggle and long-press across the dock and sheets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                ToggleRow(
                    "Enable haptics",
                    prefs.hapticsEnabled,
                    subtitle = "Press, toggle and long-press feedback everywhere",
                ) { viewModel.setHapticsEnabled(it) }
                Spacer(Modifier.height(8.dp))
                AppleSecondaryButton(
                    text = if (hapticsNow) "Test haptic click" else "Turn on haptics to test",
                    enabled = hapticsNow,
                    onClick = {
                        vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
                    },
                )
            }
        }
        item { AppleSectionHeader(title = "Sounds") }
        item {
            SettingsInsetCard {
                Text(
                    "Short device tones for meaningful outcomes — saving an entry or catching an error. Routine taps stay silent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow("System sounds", prefs.soundsEnabled) { viewModel.setSoundsEnabled(it) }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                Box(Modifier.alpha(if (prefs.soundsEnabled) 1f else 0.45f)) {
                    androidx.compose.foundation.layout.Column {
                        ToggleRow("On success", prefs.soundSuccessEnabled) {
                            viewModel.setSoundSuccessEnabled(it)
                        }
                        SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                        ToggleRow("On error", prefs.soundErrorEnabled) {
                            viewModel.setSoundErrorEnabled(it)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppleSecondaryButton(
                        text = "Preview success",
                        onClick = { SoundFeedback.play(FeedbackSound.Success) },
                        modifier = Modifier.weight(1f),
                    )
                    AppleSecondaryButton(
                        text = "Preview error",
                        onClick = { SoundFeedback.play(FeedbackSound.Error) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        item {
            SettingsFootnote("Previews always play so you can judge tones before enabling sounds.")
        }
    }
}

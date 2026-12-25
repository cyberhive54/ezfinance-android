package com.ezfinance.app.ui.feature.settings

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.PrivacyStore
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.CompactDensityIcon
import com.ezfinance.app.ui.common.EyeIcon
import com.ezfinance.app.ui.common.EyeOffIcon
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.MinimalModeIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.theme.DensityMode
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.Palette
import com.ezfinance.app.ui.theme.PaletteTokens
import com.ezfinance.app.ui.theme.ThemeMode
import com.ezfinance.app.ui.theme.parseDensityMode
import kotlinx.coroutines.launch

/** Appearance sub-screen: palette swatches, theme mode, AMOLED/motion/transparency, and workspace modes. */
@Composable
fun AppearanceSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val privacyStore = remember(context) { PrivacyStore(context) }
    val privacyPrefs by privacyStore.preferences.collectAsState(initial = null)
    val privacyEnabled = privacyPrefs?.privacyModeEnabled == true
    val densityMode = parseDensityMode(state.theme.densityMode)
    val access = com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess.current
    val paywallLauncher = com.ezfinance.app.ui.feature.pro.LocalPaywallLauncher.current
    var currentIcon by remember { mutableStateOf(com.ezfinance.app.data.AppIconManager.current(context)) }

    SettingsList(modifier) {
        item {
            AppleSectionHeader(title = "Colour palette")
        }
        item {
            SettingsInsetCard {
                Text(
                    "Applied live across cards, highlights and Liquid Glass tints.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.theme.palette != Palette.FOREST && !access.isPro) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Your saved ${state.theme.palette.name.lowercase().replaceFirstChar { it.uppercase() }} palette is paused while you're on Free. Forest is shown until you resubscribe.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.accentStrong,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Palette.entries.forEach { palette ->
                        val selected = state.theme.palette == palette
                        val locked = palette != Palette.FOREST && !access.isPro
                        val accent = PaletteTokens.get(palette, false, false).accent
                        Pressable(
                            onClick = {
                                if (locked) {
                                    paywallLauncher(
                                        com.ezfinance.app.ui.feature.pro.paywallFor(
                                            com.ezfinance.app.domain.tier.Feature.PREMIUM_THEME,
                                        ),
                                    )
                                } else {
                                    viewModel.setPalette(palette)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape,
                                        )
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected palette",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    palette.name.lowercase().replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (locked) {
                                    Spacer(Modifier.height(3.dp))
                                    com.ezfinance.app.ui.feature.pro.ProBadge()
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            AppleSectionHeader(title = "App icon")
        }
        item {
            SettingsInsetCard {
                Text(
                    "Choose the EZfinance icon shown on your home screen. Forest is free; additional icons are Pro.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    com.ezfinance.app.data.AppIconChoice.entries.forEach { choice ->
                        val locked = choice.proOnly && !access.isPro
                        val selected = currentIcon == choice
                        val accent = PaletteTokens.get(
                            when (choice) {
                                com.ezfinance.app.data.AppIconChoice.AURORA -> Palette.AURORA
                                com.ezfinance.app.data.AppIconChoice.MIDNIGHT -> Palette.SPACE
                                else -> Palette.FOREST
                            },
                            false,
                            false,
                        ).accent
                        Pressable(
                            onClick = {
                                if (locked) {
                                    paywallLauncher(
                                        com.ezfinance.app.ui.feature.pro.paywallFor(
                                            com.ezfinance.app.domain.tier.Feature.APP_ICONS,
                                        ),
                                    )
                                } else {
                                    com.ezfinance.app.data.AppIconManager.apply(context, choice)
                                    currentIcon = choice
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("app_icon_${choice.key}"),
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape,
                                        )
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected app icon",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    choice.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (locked) {
                                    Spacer(Modifier.height(3.dp))
                                    com.ezfinance.app.ui.feature.pro.ProBadge()
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            AppleSectionHeader(title = "Display & motion")
        }
        item {
            SettingsInsetCard {
                SettingsControlRow("Theme mode") {
                    AppleSegmentedControl(
                        options = ThemeMode.entries,
                        selected = state.theme.mode,
                        onSelect = viewModel::setMode,
                        label = { mode -> mode.name.lowercase().replaceFirstChar { it.uppercase() } },
                    )
                }
                Spacer(Modifier.height(14.dp))
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                Spacer(Modifier.height(4.dp))
                ToggleRow(
                    label = "AMOLED pure black",
                    checked = state.theme.amoled,
                    subtitle = "Uses #000000 backgrounds in dark mode",
                ) { viewModel.setAmoled(it) }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                ToggleRow(
                    label = "Reduce motion",
                    checked = state.theme.reduceMotion,
                    subtitle = "Replaces spring animations with subtle crossfades",
                ) { viewModel.setReduceMotion(it) }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                ToggleRow(
                    label = "Reduce transparency",
                    checked = state.theme.reduceTransparency,
                    subtitle = "Solid surfaces instead of frosted Liquid Glass",
                ) { viewModel.setReduceTransparency(it) }
            }
        }
        item {
            AppleSectionHeader(title = "Workspace & privacy modes")
        }
        item {
            SettingsInsetCard {
                AppearanceModeToggleRow(
                    icon = CompactDensityIcon,
                    label = "Compact mode",
                    subtitle = "Tighter card padding and denser list rows",
                    checked = densityMode == DensityMode.COMPACT,
                    testTag = "appearance_compact_toggle",
                    onChange = { compact ->
                        viewModel.setDensityMode(if (compact) DensityMode.COMPACT else DensityMode.COMFORTABLE)
                    },
                )
                SettingsDivider(startInset = 48.dp, endInset = 0.dp)
                AppearanceModeToggleRow(
                    icon = MinimalModeIcon,
                    label = "Minimal mode",
                    subtitle = "Hide secondary widgets and summaries on Home",
                    checked = state.theme.minimalMode,
                    testTag = "appearance_minimal_toggle",
                    onChange = { viewModel.setMinimalMode(it) },
                )
                SettingsDivider(startInset = 48.dp, endInset = 0.dp)
                AppearanceModeToggleRow(
                    icon = if (privacyEnabled) EyeOffIcon else EyeIcon,
                    label = "Privacy mode",
                    subtitle = "Mask balances and transaction amounts across screens",
                    checked = privacyEnabled,
                    testTag = "appearance_privacy_toggle",
                    onChange = { enabled ->
                        scope.launch { privacyStore.setPrivacyModeEnabled(enabled) }
                    },
                )
            }
        }
        item {
            SettingsFootnote("Appearance and workspace modes update immediately across every tab, sheet and widget.")
        }
    }
}

@Composable
private fun AppearanceModeToggleRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onChange: (Boolean) -> Unit,
) {
    val sound = rememberFeedbackSound()
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconTile(
            icon = icon,
            contentDescription = label,
            tint = if (checked) colors.accentStrong else scheme.onSurfaceVariant,
            containerColor = if (checked) colors.accentSoft else scheme.surfaceVariant.copy(alpha = 0.55f),
        )
        Spacer(Modifier.width(12.dp))
        Column(
            Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = { value ->
                onChange(value)
                sound(FeedbackSound.Tick)
            },
            modifier = Modifier.testTag(testTag),
        )
    }
}

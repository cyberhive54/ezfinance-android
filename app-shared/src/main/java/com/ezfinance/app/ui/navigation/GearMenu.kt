package com.ezfinance.app.ui.navigation

import com.ezfinance.app.platform.PlatformRuntime

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.CompactDensityIcon
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.common.EyeIcon
import com.ezfinance.app.ui.common.EyeOffIcon
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.LockIcon
import com.ezfinance.app.ui.common.MinimalModeIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ShieldIcon
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.common.isLiquidGlassShaderSupported
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.feature.settings.SettingsIconTile
import com.ezfinance.app.ui.theme.DensityMode
import com.ezfinance.app.ui.theme.DockMaterial
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalGlassPrefs
import com.ezfinance.app.ui.theme.LocalReduceTransparency
import com.ezfinance.app.ui.theme.Palette
import com.ezfinance.app.ui.theme.PaletteTokens
import com.ezfinance.app.ui.theme.ThemeMode
import com.ezfinance.app.ui.theme.ThemePreferences
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle

/**
 * Long-press gear popup: frosted glass quick-settings sheet (light frosted in light mode,
 * dark frosted in dark/AMOLED mode) with properly grouped Appearance, Workspace & Modes,
 * Assistant & Security (including immediate Lock now when PIN lock is enabled), and Account controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GearMenu(
    backdrop: Backdrop,
    theme: ThemePreferences,
    systemDark: Boolean,
    privacyEnabled: Boolean,
    densityMode: DensityMode,
    minimalMode: Boolean,
    pinEnabled: Boolean,
    onPalette: (Palette) -> Unit,
    onMode: (ThemeMode) -> Unit,
    onAmoled: (Boolean) -> Unit,
    onDockMaterial: (DockMaterial) -> Unit,
    onTogglePrivacy: (Boolean) -> Unit,
    onSelectDensity: (DensityMode) -> Unit,
    onToggleMinimal: (Boolean) -> Unit,
    onLockNow: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onToggleMunim: (Boolean) -> Unit,
    onOpenMunimSettings: () -> Unit,
    onSignOut: () -> Unit = {},
    onDismiss: () -> Unit,
    signedIn: Boolean = PlatformRuntime.currentUser() != null,
    onSignIn: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val sound = rememberFeedbackSound()
    val online = PlatformRuntime.isOnlineAvailable()
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val glassPrefs = LocalGlassPrefs.current
    val reduceTransparency = LocalReduceTransparency.current
    val glassSupported = remember { isLiquidGlassShaderSupported() }
    val effectiveDark = when (theme.mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val sheetShape = remember { RoundedCornerShape(22.dp) }
    val frostBlurPx = with(LocalDensity.current) {
        (24f * (glassPrefs.blurPct / 100f).coerceIn(0.5f, 1.4f)).dp.toPx()
    }
    val frostTint = when {
        effectiveDark && theme.amoled -> Color(0xFF07080C).copy(alpha = 0.82f)
        effectiveDark -> Color(0xFF131722).copy(alpha = 0.80f)
        else -> Color.White.copy(alpha = 0.80f)
    }
    val fallbackFill = when {
        effectiveDark && theme.amoled -> Color(0xFF090B10).copy(alpha = 0.93f)
        effectiveDark -> Color(0xFF151A26).copy(alpha = 0.92f)
        else -> Color.White.copy(alpha = 0.92f)
    }
    val sheetBorder = if (effectiveDark) {
        Color.White.copy(alpha = if (theme.amoled) 0.16f else 0.14f)
    } else {
        Color.White.copy(alpha = 0.78f)
    }
    val groupFill = if (effectiveDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.56f)
    val groupBorder = if (effectiveDark) Color.White.copy(alpha = 0.11f) else scheme.outlineVariant.copy(alpha = 0.45f)

    val surfaceModifier = when {
        reduceTransparency -> Modifier
            .clip(sheetShape)
            .background(if (effectiveDark && theme.amoled) Color.Black else scheme.surface)
            .border(1.dp, scheme.outlineVariant, sheetShape)
        !glassSupported -> Modifier
            .clip(sheetShape)
            .background(fallbackFill)
            .border(1.dp, sheetBorder, sheetShape)
        else -> Modifier
            .clip(sheetShape)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { sheetShape },
                highlight = {
                    Highlight(
                        width = 1.dp,
                        alpha = if (effectiveDark) 0.30f else 0.90f,
                        style = HighlightStyle.Plain,
                    )
                },
                effects = {
                    vibrancy()
                    blur(frostBlurPx)
                },
                onDrawSurface = { drawRect(frostTint) },
            )
            .border(1.dp, sheetBorder, sheetShape)
    }

    Box(
        modifier
            .width(316.dp)
            .then(surfaceModifier)
            .testTag("gear_menu_sheet"),
    ) {
        Column(
            Modifier
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .heightIn(max = 580.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Quick settings",
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Text(
                        "Display, privacy & shortcuts",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("gear_menu_close"),
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Close quick settings",
                        modifier = Modifier.size(18.dp),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }

            MenuLabel("Appearance")
            FrostedGroupCard(fill = groupFill, border = groupBorder) {
                Text(
                    "Colour palette",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Palette.entries.forEach { palette ->
                        val selected = theme.palette == palette
                        val label = palette.name.lowercase().replaceFirstChar { it.uppercase() }
                        Pressable(
                            onClick = { onPalette(palette) },
                            modifier = Modifier.semantics { contentDescription = "$label theme" },
                        ) {
                            Box(
                                Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) colors.accent else scheme.outline,
                                        shape = CircleShape,
                                    )
                                    .padding(3.dp)
                                    .background(PaletteTokens.get(palette, false, false).accent, CircleShape),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                EZSegmentedSelector(
                    options = ThemeMode.entries,
                    selected = theme.mode,
                    onSelect = onMode,
                    label = { mode -> mode.name.lowercase().replaceFirstChar { it.uppercase() } },
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            "AMOLED black",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (effectiveDark) scheme.onSurface else scheme.onSurfaceVariant,
                        )
                        Text(
                            if (effectiveDark) "Pure black surfaces in dark mode" else "Available in Dark or System-dark",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = theme.amoled,
                        onCheckedChange = { value -> onAmoled(value); sound(FeedbackSound.Tick) },
                        enabled = effectiveDark,
                        modifier = Modifier.testTag("gear_menu_amoled_toggle"),
                    )
                }
                GroupDivider(groupBorder)
                Text(
                    "Dock material",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DockMaterial.entries.forEach { material ->
                        val selected = material.name == theme.dockMaterial
                        Box(
                            Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) colors.accentSoft
                                    else if (effectiveDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.04f),
                                )
                                .border(
                                    1.dp,
                                    if (selected) colors.accent.copy(alpha = 0.55f) else groupBorder,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    onDockMaterial(material)
                                    sound(FeedbackSound.Tick)
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                material.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) colors.accentStrong else scheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            MenuLabel("Workspace & Modes")
            FrostedGroupCard(fill = groupFill, border = groupBorder) {
                QuickModeToggleRow(
                    icon = CompactDensityIcon,
                    title = "Compact mode",
                    subtitle = if (densityMode == DensityMode.COMPACT) "Compact spacing active" else "Comfortable spacing",
                    checked = densityMode == DensityMode.COMPACT,
                    testTag = "gear_menu_compact_toggle",
                    onCheckedChange = { compact ->
                        onSelectDensity(if (compact) DensityMode.COMPACT else DensityMode.COMFORTABLE)
                        sound(FeedbackSound.Tick)
                    },
                )
                GroupDivider(groupBorder)
                QuickModeToggleRow(
                    icon = MinimalModeIcon,
                    title = "Minimal mode",
                    subtitle = if (minimalMode) "Secondary widgets hidden" else "Full dashboard shown",
                    checked = minimalMode,
                    testTag = "gear_menu_minimal_toggle",
                    onCheckedChange = { enabled ->
                        onToggleMinimal(enabled)
                        sound(FeedbackSound.Tick)
                    },
                )
                GroupDivider(groupBorder)
                QuickModeToggleRow(
                    icon = if (privacyEnabled) EyeOffIcon else EyeIcon,
                    title = "Privacy mode",
                    subtitle = if (privacyEnabled) "Amounts masked" else "Amounts visible",
                    checked = privacyEnabled,
                    testTag = "gear_menu_privacy_toggle",
                    onCheckedChange = { enabled ->
                        onTogglePrivacy(enabled)
                        sound(FeedbackSound.Tick)
                    },
                )
            }

            MenuLabel("Assistant & Security")
            FrostedGroupCard(fill = groupFill, border = groupBorder) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsIconTile(SparkleIcon, "Munim AI")
                    Spacer(Modifier.width(10.dp))
                    Pressable(
                        onClick = onOpenMunimSettings,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp),
                    ) {
                        Column {
                            Text(
                                "Munim AI",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                if (theme.munimEnabled) "On · tap for settings" else "Off · tap to configure",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Switch(
                        checked = theme.munimEnabled,
                        onCheckedChange = { value -> onToggleMunim(value); sound(FeedbackSound.Tick) },
                        modifier = Modifier.testTag("gear_menu_munim_toggle"),
                    )
                }

                if (pinEnabled) {
                    GroupDivider(groupBorder)
                    Pressable(
                        onClick = {
                            sound(FeedbackSound.Tick)
                            onLockNow()
                        },
                        modifier = Modifier.testTag("gear_menu_lock_now"),
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SettingsIconTile(
                                icon = LockIcon,
                                contentDescription = "Lock app now",
                                tint = colors.warning,
                                containerColor = colors.warning.copy(alpha = 0.16f),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Lock now",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    "Lock app with PIN immediately",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                GroupDivider(groupBorder)
                Pressable(
                    onClick = onOpenPrivacy,
                    modifier = Modifier.testTag("gear_menu_privacy_settings"),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SettingsIconTile(
                            icon = ShieldIcon,
                            contentDescription = "Privacy & Lock",
                            tint = colors.success,
                            containerColor = colors.success.copy(alpha = 0.14f),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Privacy & Lock",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                if (pinEnabled) "PIN active · fingerprint · timeout" else "PIN · fingerprint · timeout",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            FrostedGroupCard(fill = groupFill, border = groupBorder) {
                if (!online) {
                    Pressable(
                        onClick = onSignIn,
                        modifier = Modifier.testTag("gear_menu_get_pro"),
                    ) {
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Get EZfinance Pro",
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentStrong,
                            )
                        }
                    }
                } else if (signedIn) {
                    Pressable(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("gear_menu_sign_out"),
                    ) {
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Sign out",
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.error,
                            )
                        }
                    }
                } else {
                    Pressable(
                        onClick = onSignIn,
                        modifier = Modifier.testTag("gear_menu_sign_in"),
                    ) {
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Sign in or create account",
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentStrong,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "Long-press the gear any time for this sheet. Tap opens full Settings.",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun FrostedGroupCard(
    fill: Color,
    border: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fill)
            .border(1.dp, border, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        content = content,
    )
}

@Composable
private fun QuickModeToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconTile(
            icon = icon,
            contentDescription = title,
            tint = if (checked) colors.accentStrong else scheme.onSurfaceVariant,
            containerColor = if (checked) colors.accentSoft else scheme.surfaceVariant.copy(alpha = 0.55f),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun MenuLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp),
    )
}

@Composable
private fun GroupDivider(color: Color) {
    HorizontalDivider(
        color = color.copy(alpha = 0.7f),
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

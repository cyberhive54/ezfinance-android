package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSegmentedControl
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import com.ezfinance.app.domain.tier.Feature
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.LocalPaywallLauncher
import com.ezfinance.app.ui.feature.pro.paywallFor
import com.ezfinance.app.ui.theme.forAccess
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.navigation.CompactDock
import com.ezfinance.app.ui.navigation.DockPlusButton
import com.ezfinance.app.ui.navigation.Hubs
import com.ezfinance.app.ui.theme.DockMaterial
import com.ezfinance.app.ui.theme.DockShape
import com.ezfinance.app.ui.theme.EZFinanceTheme
import com.ezfinance.app.ui.theme.GlassPrefs
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalGlassPrefs
import com.ezfinance.app.ui.theme.LocalIsDarkTheme
import com.ezfinance.app.ui.theme.PuckStyle
import com.ezfinance.app.ui.theme.StandardGlassPrefs
import com.ezfinance.app.ui.theme.ThemeMode
import com.ezfinance.app.ui.theme.parseDockMaterial
import com.ezfinance.app.ui.theme.parseDockShape
import com.ezfinance.app.ui.theme.parsePuckStyle
import com.ezfinance.app.ui.theme.toGlassPrefs
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.Capsule

/**
 * Dock & Glass sub-screen:
 * - Sticky, 100%-transparent floating bottom preview box showing BOTH Expanded 5-tab
 *   and Collapsed (+) dock modes simultaneously over the actual scrolling settings content
 * - Page-local Dark / Light toggle (initialized from current app mode, never persisted,
 *   resets automatically on leaving the Dock page)
 * - 6 bar materials, Capsule/Squircle shape, 5 puck styles
 * - Separate Dock outer border & Puck border controls (enabled, thickness, opacity)
 *   engineered to stay disjoint from the glass RIM highlight
 * - Live Liquid Glass tuning sliders with generous bottom scroll clearance above the sticky dock
 */
@Composable
fun DockSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val appDark = LocalIsDarkTheme.current
    val access = LocalEffectiveAccess.current
    // Dock & Glass is free; only the optional palette respects Pro fallback.
    val effectiveTheme = state.theme.forAccess(access.isPro)
    // Screen-local preview lighting state: seeded from current app dark/light on entry,
    // affects ONLY DockSettingsScreen and resets automatically when navigating back out.
    var previewDark by remember { mutableStateOf(appDark) }

    val material = parseDockMaterial(effectiveTheme.dockMaterial)
    val dockShape = parseDockShape(effectiveTheme.dockShape)
    val puckStyle = parsePuckStyle(effectiveTheme.puckStyle)
    val glassActive = material == DockMaterial.REFRACTIVE ||
        material == DockMaterial.TRANSLUCENT ||
        material == DockMaterial.FROSTED ||
        material == DockMaterial.TINTED
    var draft by remember { mutableStateOf(effectiveTheme.toGlassPrefs()) }
    var draggingGlass by remember { mutableStateOf(false) }
    var previewHub by remember { mutableStateOf(Hubs.HOME) }
    val sound = rememberFeedbackSound()

    LaunchedEffect(state.theme, access.isPro) {
        if (!draggingGlass) draft = effectiveTheme.toGlassPrefs()
    }

    val previewThemePrefs = effectiveTheme.copy(
        mode = if (previewDark) ThemeMode.DARK else ThemeMode.LIGHT,
    )

    EZFinanceTheme(preferences = previewThemePrefs) {
        CompositionLocalProvider(LocalGlassPrefs provides draft) {
            val colors = LocalAppColors.current
            val scheme = MaterialTheme.colorScheme
            val previewBackdrop = rememberLayerBackdrop()

            Box(modifier.fillMaxSize()) {
                // Ground layer recorded by previewBackdrop: the actual scrolling Dock settings page
                // flows directly behind the sticky transparent bottom dock preview.
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(scheme.background)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    colors.accentSoft.copy(alpha = 0.22f),
                                    Color.Transparent,
                                ),
                            ),
                        )
                        .layerBackdrop(previewBackdrop),
                ) {
                    SettingsList(
                        modifier = Modifier.fillMaxSize(),
                        bottomPadding = 224.dp,
                    ) {
                        item { AppleSectionHeader(title = "Preview lighting") }
                        item {
                            SettingsInsetCard {
                                AppleSegmentedControl(
                                    options = listOf(false, true),
                                    selected = previewDark,
                                    onSelect = {
                                        previewDark = it
                                        sound(FeedbackSound.Tick)
                                    },
                                    label = { if (it) "Dark" else "Light" },
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Previews the dock in Light or Dark mode on this screen only — resets when you leave.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }

                        item { AppleSectionHeader(title = "Dock shape") }
                        item {
                            SettingsInsetCard {
                                AppleSegmentedControl(
                                    options = DockShape.entries,
                                    selected = dockShape,
                                    onSelect = {
                                        viewModel.setDockShape(it)
                                        sound(FeedbackSound.Tick)
                                    },
                                    label = { it.label },
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Height, width and icon placement stay identical — the active puck adapts its shape automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }

                        item { AppleSectionHeader(title = "Dock material") }
                        item {
                            SettingsInsetCard {
                                DockOptionGrid(
                                    options = DockMaterial.entries,
                                    selected = material,
                                    label = { it.label },
                                    tagPrefix = "dock_material",
                                    onSelect = {
                                        viewModel.setDockMaterial(it)
                                        sound(FeedbackSound.Tick)
                                    },
                                )
                            }
                        }

                        item { AppleSectionHeader(title = "Puck style") }
                        item {
                            SettingsInsetCard {
                                DockOptionGrid(
                                    options = PuckStyle.entries,
                                    selected = puckStyle,
                                    label = { it.label },
                                    tagPrefix = "dock_puck_style",
                                    onSelect = {
                                        viewModel.setPuckStyle(it)
                                        sound(FeedbackSound.Tick)
                                    },
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Changes the active puck's surface, color and border only.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }

                        item { AppleSectionHeader(title = "Dock border") }
                        item {
                            SettingsInsetCard {
                                ToggleRow(
                                    label = "Show dock border",
                                    checked = state.theme.dockBorderEnabled,
                                    subtitle = "Outer hairline sits cleanly outside the glass rim without colliding.",
                                ) { viewModel.setDockBorderEnabled(it) }
                                Column(Modifier.alpha(if (state.theme.dockBorderEnabled) 1f else 0.45f)) {
                                    Spacer(Modifier.height(6.dp))
                                    DockSliderRow(
                                        label = "Border thickness",
                                        valueText = "${"%.1f".format(state.theme.dockBorderWidthDp)}dp",
                                        value = state.theme.dockBorderWidthDp,
                                        valueRange = 0.5f..3.0f,
                                        enabled = state.theme.dockBorderEnabled,
                                        onDragStart = {},
                                        onValueChange = { viewModel.setDockBorderWidthDp(it) },
                                        onValueChangeFinished = {},
                                    )
                                    DockSliderRow(
                                        label = "Border opacity",
                                        valueText = "${state.theme.dockBorderOpacityPct}%",
                                        value = state.theme.dockBorderOpacityPct.toFloat(),
                                        valueRange = 20f..100f,
                                        enabled = state.theme.dockBorderEnabled,
                                        onDragStart = {},
                                        onValueChange = { viewModel.setDockBorderOpacityPct(it.toInt()) },
                                        onValueChangeFinished = {},
                                    )
                                }
                            }
                        }

                        item { AppleSectionHeader(title = "Puck border") }
                        item {
                            SettingsInsetCard {
                                ToggleRow(
                                    label = "Show puck border",
                                    checked = state.theme.puckBorderEnabled,
                                    subtitle = "Optional highlight border around the active tab puck.",
                                ) { viewModel.setPuckBorderEnabled(it) }
                                Column(Modifier.alpha(if (state.theme.puckBorderEnabled) 1f else 0.45f)) {
                                    Spacer(Modifier.height(6.dp))
                                    DockSliderRow(
                                        label = "Puck border thickness",
                                        valueText = "${"%.1f".format(state.theme.puckBorderWidthDp)}dp",
                                        value = state.theme.puckBorderWidthDp,
                                        valueRange = 0.5f..2.5f,
                                        enabled = state.theme.puckBorderEnabled,
                                        onDragStart = {},
                                        onValueChange = { viewModel.setPuckBorderWidthDp(it) },
                                        onValueChangeFinished = {},
                                    )
                                    DockSliderRow(
                                        label = "Puck border opacity",
                                        valueText = "${state.theme.puckBorderOpacityPct}%",
                                        value = state.theme.puckBorderOpacityPct.toFloat(),
                                        valueRange = 20f..100f,
                                        enabled = state.theme.puckBorderEnabled,
                                        onDragStart = {},
                                        onValueChange = { viewModel.setPuckBorderOpacityPct(it.toInt()) },
                                        onValueChangeFinished = {},
                                    )
                                }
                            }
                        }

                        item { AppleSectionHeader(title = "Glass tuning") }
                        item {
                            GlassTuningCard(
                                viewModel = viewModel,
                                material = material,
                                glassActive = glassActive,
                                draft = draft,
                                onDraftChange = { draft = it },
                                onDraggingChange = { draggingGlass = it },
                                onReset = {
                                    draft = StandardGlassPrefs
                                    viewModel.setGlassRefraction(StandardGlassPrefs.refraction)
                                    viewModel.setGlassBlurPct(StandardGlassPrefs.blurPct)
                                    viewModel.setGlassRimDp(StandardGlassPrefs.rimDp)
                                    viewModel.setGlassTintPct(StandardGlassPrefs.tintPct)
                                    viewModel.setDockBorderEnabled(true)
                                    viewModel.setDockBorderWidthDp(1f)
                                    viewModel.setDockBorderOpacityPct(80)
                                    viewModel.setPuckBorderEnabled(true)
                                    viewModel.setPuckBorderWidthDp(1f)
                                    viewModel.setPuckBorderOpacityPct(80)
                                    sound(FeedbackSound.Tick)
                                },
                            )
                        }

                        item {
                            SettingsFootnote("Scroll cards behind the sticky preview below to test glass blur, rim, borders and both expanded + collapsed dock modes.")
                        }
                    }
                }

                // Sticky, 100% transparent floating bottom preview box showing BOTH modes
                // simultaneously: Collapsed (+) button above the full 5-tab Expanded dock.
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .testTag("dock_sticky_preview_box"),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Quick Light/Dark floating glass pill so users can flip mode while scrolled anywhere
                        GlassSurface(
                            backdrop = previewBackdrop,
                            shape = Capsule(),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                listOf(false to "Light", true to "Dark").forEach { (isDarkChoice, label) ->
                                    val selected = previewDark == isDarkChoice
                                    Pressable(
                                        onClick = {
                                            previewDark = isDarkChoice
                                            sound(FeedbackSound.Tick)
                                        },
                                        modifier = Modifier.testTag("dock_preview_mode_${label.lowercase()}"),
                                    ) {
                                        Box(
                                            Modifier
                                                .clip(Capsule())
                                                .background(
                                                    if (selected) colors.accent else Color.Transparent,
                                                    Capsule(),
                                                )
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (selected) scheme.onPrimary else scheme.onSurface,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Collapsed (+) mode preview (anchored right, touches to the left pass straight through to scroll)
                        Column(Modifier.fillMaxWidth()) {
                            CompactDock(
                                backdrop = previewBackdrop,
                                selectedHub = previewHub,
                                onHubTap = {},
                                material = material,
                                shape = dockShape,
                                puckStyle = puckStyle,
                                dockBorderEnabled = state.theme.dockBorderEnabled,
                                dockBorderWidthDp = state.theme.dockBorderWidthDp,
                                dockBorderOpacityPct = state.theme.dockBorderOpacityPct,
                                puckBorderEnabled = state.theme.puckBorderEnabled,
                                puckBorderWidthDp = state.theme.puckBorderWidthDp,
                                puckBorderOpacityPct = state.theme.puckBorderOpacityPct,
                                compactProgress = 1f,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Expanded 5-slot mode preview + separate right-side compact `+`
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompactDock(
                            backdrop = previewBackdrop,
                            selectedHub = previewHub,
                            onHubTap = {
                                previewHub = it
                                sound(FeedbackSound.Tick)
                            },
                            material = material,
                            shape = dockShape,
                            puckStyle = puckStyle,
                            dockBorderEnabled = state.theme.dockBorderEnabled,
                            dockBorderWidthDp = state.theme.dockBorderWidthDp,
                            dockBorderOpacityPct = state.theme.dockBorderOpacityPct,
                            puckBorderEnabled = state.theme.puckBorderEnabled,
                            puckBorderWidthDp = state.theme.puckBorderWidthDp,
                            puckBorderOpacityPct = state.theme.puckBorderOpacityPct,
                            compactProgress = 0f,
                            modifier = Modifier.weight(1f),
                        )
                        DockPlusButton(
                            backdrop = previewBackdrop,
                            onClick = { sound(FeedbackSound.Tick) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> DockOptionGrid(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    tagPrefix: String,
    onSelect: (T) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val rows = options.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { pair ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { item ->
                    val isSelected = item == selected
                    val chipShape = RoundedCornerShape(14.dp)
                    Pressable(
                        onClick = { onSelect(item) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("${tagPrefix}_${item.toString().lowercase()}"),
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(chipShape)
                                .background(
                                    if (isSelected) colors.accentSoft else scheme.surfaceVariant.copy(alpha = 0.45f),
                                )
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) colors.accent else scheme.outlineVariant.copy(alpha = 0.6f),
                                    shape = chipShape,
                                )
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .border(
                                        1.5.dp,
                                        if (isSelected) colors.accent else scheme.outline,
                                        CircleShape,
                                    )
                                    .padding(3.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent),
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = label(item),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) colors.accentStrong else scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun GlassTuningCard(
    viewModel: SettingsViewModel,
    material: DockMaterial,
    glassActive: Boolean,
    draft: GlassPrefs,
    onDraftChange: (GlassPrefs) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    onReset: () -> Unit,
) {
    SettingsInsetCard {
        Text(
            if (glassActive) {
                "Tune blur, specular rim and tint for glass dock presets."
            } else {
                "Select Frosted glass, Tinted glass, Translucent, or Liquid glass above to apply these controls."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Reduce transparency in Appearance always overrides these sliders.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Column(Modifier.alpha(if (glassActive) 1f else 0.45f)) {
            ToggleRow("Refraction", draft.refraction) {
                if (material == DockMaterial.REFRACTIVE) {
                    onDraftChange(draft.copy(refraction = it))
                    viewModel.setGlassRefraction(it)
                }
            }
            if (glassActive && material != DockMaterial.REFRACTIVE) {
                Text(
                    "Refraction lens applies to Liquid glass — other glass presets blur without bending.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(4.dp))
            DockSliderRow(
                label = "Blur",
                valueText = "${draft.blurPct}%",
                value = draft.blurPct.toFloat(),
                valueRange = 0f..100f,
                enabled = glassActive,
                onDragStart = { onDraggingChange(true) },
                onValueChange = { onDraftChange(draft.copy(blurPct = it.toInt())) },
                onValueChangeFinished = {
                    onDraggingChange(false)
                    if (glassActive) viewModel.setGlassBlurPct(draft.blurPct)
                },
            )
            DockSliderRow(
                label = "Rim highlight",
                valueText = "${"%.1f".format(draft.rimDp)}dp",
                value = draft.rimDp,
                valueRange = 0.5f..3f,
                enabled = glassActive,
                onDragStart = { onDraggingChange(true) },
                onValueChange = { onDraggingChange(true); onDraftChange(draft.copy(rimDp = it)) },
                onValueChangeFinished = {
                    onDraggingChange(false)
                    if (glassActive) viewModel.setGlassRimDp(draft.rimDp)
                },
            )
            DockSliderRow(
                label = "Tint darkness",
                valueText = "${draft.tintPct}%",
                value = draft.tintPct.toFloat(),
                valueRange = 0f..100f,
                enabled = glassActive,
                onDragStart = { onDraggingChange(true) },
                onValueChange = { onDraftChange(draft.copy(tintPct = it.toInt())) },
                onValueChangeFinished = {
                    onDraggingChange(false)
                    if (glassActive) viewModel.setGlassTintPct(draft.tintPct)
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        AppleSecondaryButton(
            text = "Reset dock & glass to defaults",
            onClick = onReset,
        )
    }
}

@Composable
private fun DockSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onDragStart: () -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                valueText,
                style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = value,
            onValueChange = { if (enabled) { onDragStart(); onValueChange(it) } },
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

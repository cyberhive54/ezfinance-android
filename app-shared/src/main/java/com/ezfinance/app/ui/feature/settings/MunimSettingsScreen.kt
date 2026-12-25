package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.R
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.feature.munim.LocalModelsSection
import com.ezfinance.app.ui.feature.munim.MunimSettingsSection
import com.ezfinance.app.ui.navigation.resolveMunimEdgePalette
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.MunimEdgeColorPreset
import com.ezfinance.app.ui.theme.parseMunimEdgeColor
import kotlin.math.roundToInt

private enum class MunimSettingsTab(val label: String) {
    FUNCTIONALITY("Setup"),
    LOCAL_AI("Local AI"),
    CUSTOMIZATIONS("Style"),
}

/**
 * Munim sub-screen with three focused tabs:
 * - Setup: provider setup, answer format, manual external route, live test lab, safety limits.
 * - Local AI: device tier, optional GGUF downloads/import, active model and route.
 * - Style: real-time edge handles, thickness, height, transparency, color presets and vertical zone.
 * Live Munim edges remain active on this screen so every tweak can be pulled and tested immediately.
 */
@Composable
fun MunimSettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
    onOpenMunimSheet: () -> Unit = {},
    onOpenMunimWithPrompt: (String) -> Unit = {},
    onTestVoiceToMunim: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val theme = state.theme
    val colors = LocalAppColors.current

    var selectedTab by rememberSaveable { mutableStateOf(MunimSettingsTab.FUNCTIONALITY) }

    // Smooth real-time drafts: sync from DataStore when idle, push to ThemeStore immediately while dragging.
    var draggingThickness by remember { mutableStateOf(false) }
    var thickDraft by remember { mutableFloatStateOf(theme.munimEdgeThicknessDp) }
    LaunchedEffect(theme.munimEdgeThicknessDp) {
        if (!draggingThickness) thickDraft = theme.munimEdgeThicknessDp
    }

    var draggingHeight by remember { mutableStateOf(false) }
    var heightDraft by remember { mutableFloatStateOf(theme.munimEdgeHeightDp) }
    LaunchedEffect(theme.munimEdgeHeightDp) {
        if (!draggingHeight) heightDraft = theme.munimEdgeHeightDp
    }

    var draggingOpacity by remember { mutableStateOf(false) }
    var opacityDraft by remember { mutableIntStateOf(theme.munimEdgeOpacityPct) }
    LaunchedEffect(theme.munimEdgeOpacityPct) {
        if (!draggingOpacity) opacityDraft = theme.munimEdgeOpacityPct
    }

    var draggingLeftY by remember { mutableStateOf(false) }
    var leftYDraft by remember { mutableFloatStateOf(theme.munimEdgeLeftYFraction) }
    LaunchedEffect(theme.munimEdgeLeftYFraction) {
        if (!draggingLeftY) leftYDraft = theme.munimEdgeLeftYFraction
    }

    var draggingRightY by remember { mutableStateOf(false) }
    var rightYDraft by remember { mutableFloatStateOf(theme.munimEdgeRightYFraction) }
    LaunchedEffect(theme.munimEdgeRightYFraction) {
        if (!draggingRightY) rightYDraft = theme.munimEdgeRightYFraction
    }

    val selectedColorPreset = parseMunimEdgeColor(theme.munimEdgeColor)
    val effectiveRightY = if (theme.munimEdgeSyncVertical) leftYDraft else rightYDraft

    Column(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            AppleSegmentedControl(
                options = MunimSettingsTab.entries,
                selected = selectedTab,
                onSelect = { selectedTab = it },
                label = { it.label },
                modifier = Modifier.testTag("munim_settings_tabs"),
            )
        }

        when (selectedTab) {
            MunimSettingsTab.FUNCTIONALITY -> {
                SettingsList(Modifier.weight(1f).testTag("munim_tab_functionality_list")) {
                    item {
                        MunimSettingsSection(
                            onOpenMunimSheet = onOpenMunimSheet,
                            onOpenMunimWithPrompt = onOpenMunimWithPrompt,
                            onTestVoiceToMunim = onTestVoiceToMunim,
                        )
                    }
                }
            }

            MunimSettingsTab.LOCAL_AI -> {
                SettingsList(Modifier.weight(1f).testTag("munim_tab_local_ai_list")) {
                    item {
                        LocalModelsSection(
                            onOpenExternalProviders = { selectedTab = MunimSettingsTab.FUNCTIONALITY },
                        )
                    }
                }
            }

            MunimSettingsTab.CUSTOMIZATIONS -> {
                SettingsList(Modifier.weight(1f).testTag("munim_tab_customizations_list")) {
                    item { AppleSectionHeader(title = "Edge gesture handles") }
                    item {
                        SettingsInsetCard {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "Live edges are active on this page",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                AppleStatusPill(
                                    text = "Live preview",
                                    color = colors.success,
                                    backgroundColor = colors.success.copy(alpha = 0.14f),
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Every slider, color, and height change updates the real screen edges immediately — swipe from either edge right now to test dots, Munim head, and sheet launch.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            MunimEdgePreviewCard(
                                leftEnabled = theme.munimEdgeLeftEnabled,
                                rightEnabled = theme.munimEdgeRightEnabled,
                                thicknessDp = thickDraft,
                                heightDp = heightDraft,
                                opacityPct = opacityDraft,
                                colorPreset = selectedColorPreset,
                                leftYFraction = leftYDraft,
                                rightYFraction = effectiveRightY,
                            )
                            Spacer(Modifier.height(10.dp))
                            AppleSecondaryButton(
                                text = "Open live Munim sheet",
                                onClick = onOpenMunimSheet,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("munim_custom_open_sheet_button"),
                            )
                            Spacer(Modifier.height(12.dp))
                            ToggleRow("Left edge handle", theme.munimEdgeLeftEnabled) {
                                viewModel.setMunimEdgeLeftEnabled(it)
                            }
                            SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                            ToggleRow("Right edge handle", theme.munimEdgeRightEnabled) {
                                viewModel.setMunimEdgeRightEnabled(it)
                            }
                            Spacer(Modifier.height(8.dp))
                            SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                            Spacer(Modifier.height(8.dp))
                            SettingsSliderRow(
                                label = "Line thickness",
                                valueText = "${"%.1f".format(thickDraft)}dp",
                                value = thickDraft,
                                valueRange = 2f..10f,
                                onValueChange = {
                                    draggingThickness = true
                                    thickDraft = it
                                    viewModel.setMunimEdgeThicknessDp(it)
                                },
                                onValueChangeFinished = {
                                    draggingThickness = false
                                    viewModel.setMunimEdgeThicknessDp(thickDraft)
                                },
                            )
                            SettingsSliderRow(
                                label = "Line height",
                                valueText = "${heightDraft.toInt()}dp",
                                value = heightDraft,
                                valueRange = 40f..200f,
                                onValueChange = {
                                    draggingHeight = true
                                    heightDraft = it
                                    viewModel.setMunimEdgeHeightDp(it)
                                },
                                onValueChangeFinished = {
                                    draggingHeight = false
                                    viewModel.setMunimEdgeHeightDp(heightDraft)
                                },
                            )
                            SettingsSliderRow(
                                label = "Transparency (min 25%)",
                                valueText = "$opacityDraft%",
                                value = opacityDraft.toFloat(),
                                valueRange = 25f..100f,
                                onValueChange = {
                                    draggingOpacity = true
                                    val snapped = it.roundToInt().coerceIn(25, 100)
                                    opacityDraft = snapped
                                    viewModel.setMunimEdgeOpacityPct(snapped)
                                },
                                onValueChangeFinished = {
                                    draggingOpacity = false
                                    viewModel.setMunimEdgeOpacityPct(opacityDraft)
                                },
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Edge, dots & Munim head color",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(8.dp))
                            MunimColorPresetRow(
                                selected = selectedColorPreset,
                                onSelect = viewModel::setMunimEdgeColor,
                            )
                        }
                    }

                    item { AppleSectionHeader(title = "Vertical position & back-gesture zone") }
                    item {
                        SettingsInsetCard {
                            Text(
                                "Place each handle anywhere vertically along the screen edge. Android's system back gesture is blocked only across the enabled edge handle span (up to 200dp per side).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            ToggleRow(
                                label = "Same height on both edges",
                                checked = theme.munimEdgeSyncVertical,
                                onChange = viewModel::setMunimEdgeSyncVertical,
                            )
                            Spacer(Modifier.height(8.dp))
                            SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                            Spacer(Modifier.height(8.dp))

                            if (theme.munimEdgeSyncVertical) {
                                SettingsSliderRow(
                                    label = "Edge height position",
                                    valueText = formatVerticalZoneLabel(leftYDraft),
                                    value = leftYDraft,
                                    valueRange = 0f..1f,
                                    onValueChange = {
                                        draggingLeftY = true
                                        leftYDraft = it
                                        viewModel.setMunimEdgeLeftYFraction(it)
                                        viewModel.setMunimEdgeRightYFraction(it)
                                    },
                                    onValueChangeFinished = {
                                        draggingLeftY = false
                                        viewModel.setMunimEdgeLeftYFraction(leftYDraft)
                                        viewModel.setMunimEdgeRightYFraction(leftYDraft)
                                    },
                                )
                                VerticalPresetChips(
                                    current = leftYDraft,
                                    onPick = { target ->
                                        leftYDraft = target
                                        viewModel.setMunimEdgeLeftYFraction(target)
                                        viewModel.setMunimEdgeRightYFraction(target)
                                    },
                                )
                            } else {
                                SettingsSliderRow(
                                    label = "Left edge position",
                                    valueText = formatVerticalZoneLabel(leftYDraft),
                                    value = leftYDraft,
                                    valueRange = 0f..1f,
                                    onValueChange = {
                                        draggingLeftY = true
                                        leftYDraft = it
                                        viewModel.setMunimEdgeLeftYFraction(it)
                                    },
                                    onValueChangeFinished = {
                                        draggingLeftY = false
                                        viewModel.setMunimEdgeLeftYFraction(leftYDraft)
                                    },
                                )
                                VerticalPresetChips(
                                    current = leftYDraft,
                                    onPick = { target ->
                                        leftYDraft = target
                                        viewModel.setMunimEdgeLeftYFraction(target)
                                    },
                                )
                                Spacer(Modifier.height(10.dp))
                                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                                Spacer(Modifier.height(10.dp))
                                SettingsSliderRow(
                                    label = "Right edge position",
                                    valueText = formatVerticalZoneLabel(rightYDraft),
                                    value = rightYDraft,
                                    valueRange = 0f..1f,
                                    onValueChange = {
                                        draggingRightY = true
                                        rightYDraft = it
                                        viewModel.setMunimEdgeRightYFraction(it)
                                    },
                                    onValueChangeFinished = {
                                        draggingRightY = false
                                        viewModel.setMunimEdgeRightYFraction(rightYDraft)
                                    },
                                )
                                VerticalPresetChips(
                                    current = rightYDraft,
                                    onPick = { target ->
                                        rightYDraft = target
                                        viewModel.setMunimEdgeRightYFraction(target)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatVerticalZoneLabel(fraction: Float): String {
    val pct = (fraction.coerceIn(0f, 1f) * 100f).roundToInt()
    val tag = when {
        fraction <= 0.25f -> "Upper"
        fraction >= 0.72f -> "Lower"
        else -> "Middle"
    }
    return "$tag · $pct%"
}

@Composable
private fun MunimColorPresetRow(
    selected: MunimEdgeColorPreset,
    onSelect: (MunimEdgeColorPreset) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MunimEdgeColorPreset.entries.forEach { preset ->
            val resolved = resolveMunimEdgePalette(preset, colors, scheme.onPrimary)
            val active = preset == selected
            Pressable(
                onClick = { onSelect(preset) },
                modifier = Modifier.testTag("munim_edge_color_${preset.name.lowercase()}"),
            ) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (active) colors.accentSoft else scheme.surfaceVariant.copy(alpha = 0.55f),
                        )
                        .border(
                            width = if (active) 1.25.dp else 0.75.dp,
                            color = if (active) colors.accentStrong else scheme.outlineVariant,
                            shape = RoundedCornerShape(999.dp),
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Brush.verticalGradient(listOf(resolved.primary, resolved.secondary)))
                            .border(0.75.dp, scheme.outline.copy(alpha = 0.45f), CircleShape),
                    )
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) colors.accentStrong else scheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun VerticalPresetChips(
    current: Float,
    onPick: (Float) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val presets = listOf(
        "Upper" to 0.15f,
        "Middle" to 0.50f,
        "Lower" to 0.85f,
    )
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        presets.forEach { (label, frac) ->
            val selected = kotlin.math.abs(current - frac) < 0.06f
            Pressable(
                onClick = { onPick(frac) },
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) colors.accentSoft else scheme.surfaceVariant.copy(alpha = 0.5f),
                        )
                        .border(
                            0.75.dp,
                            if (selected) colors.accentStrong else scheme.outlineVariant.copy(alpha = 0.7f),
                            RoundedCornerShape(10.dp),
                        )
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colors.accentStrong else scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MunimEdgePreviewCard(
    leftEnabled: Boolean,
    rightEnabled: Boolean,
    thicknessDp: Float,
    heightDp: Float,
    opacityPct: Int,
    colorPreset: MunimEdgeColorPreset,
    leftYFraction: Float,
    rightYFraction: Float,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val palette = resolveMunimEdgePalette(colorPreset, colors, scheme.onPrimary)
    val density = LocalDensity.current
    val edgeAlpha = (opacityPct.coerceIn(25, 100) / 100f)

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(142.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.45f))
            .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(16.dp)),
    ) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val padYPx = with(density) { 10.dp.toPx() }
        val barHPx = ((heightDp / 200f) * (hPx * 0.48f)).coerceIn(with(density) { 18.dp.toPx() }, hPx - padYPx * 2)
        val spanPx = (hPx - padYPx * 2 - barHPx).coerceAtLeast(0f)
        val leftTopPx = (padYPx + spanPx * leftYFraction.coerceIn(0f, 1f)).roundToInt()
        val rightTopPx = (padYPx + spanPx * rightYFraction.coerceIn(0f, 1f)).roundToInt()

        Canvas(Modifier.fillMaxSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            drawLine(
                color = palette.primary.copy(alpha = 0.45f),
                start = Offset(size.width * 0.5f, 10.dp.toPx()),
                end = Offset(size.width * 0.5f, size.height - 10.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash,
            )
            drawLine(
                color = palette.primary.copy(alpha = 0.38f),
                start = Offset(14.dp.toPx(), size.height * 0.5f),
                end = Offset(size.width - 14.dp.toPx(), size.height * 0.5f),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash,
            )
            val originX = if (rightEnabled || !leftEnabled) size.width else 0f
            val originY = if (rightEnabled || !leftEnabled) rightTopPx + barHPx / 2f else leftTopPx + barHPx / 2f
            val headCenter = Offset(size.width * 0.5f, size.height * 0.44f)
            val steps = 4
            for (i in 1..steps) {
                val t = i.toFloat() / (steps + 1)
                val cx = originX + (headCenter.x - originX) * t
                val cy = originY + (headCenter.y - originY) * t
                drawCircle(
                    color = palette.primary,
                    radius = 2.6.dp.toPx(),
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.40f),
                    radius = 2.6.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 0.7.dp.toPx()),
                )
            }
        }

        Box(
            Modifier
                .align(Alignment.Center)
                .offset(y = (-8).dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(palette.primary, palette.secondary)))
                .border(1.2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_munim_head),
                contentDescription = "Munim head preview",
                tint = palette.iconTint,
                modifier = Modifier.size(20.dp),
            )
        }

        Text(
            text = "Swipe real screen edges anytime to test",
            fontSize = 10.sp,
            color = scheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
        )

        if (leftEnabled) {
            Box(
                Modifier
                    .offset { IntOffset(x = 0, y = leftTopPx) }
                    .width(thicknessDp.coerceIn(2f, 10f).dp)
                    .height(with(density) { barHPx.toDp() })
                    .clip(RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp))
                    .background(Brush.verticalGradient(listOf(palette.primary, palette.secondary)))
                    .alpha(edgeAlpha),
            )
        }
        if (rightEnabled) {
            val barWPx = with(density) { thicknessDp.coerceIn(2f, 10f).dp.toPx() }
            Box(
                Modifier
                    .offset { IntOffset(x = (wPx - barWPx).roundToInt(), y = rightTopPx) }
                    .width(thicknessDp.coerceIn(2f, 10f).dp)
                    .height(with(density) { barHPx.toDp() })
                    .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp))
                    .background(Brush.verticalGradient(listOf(palette.primary, palette.secondary)))
                    .alpha(edgeAlpha),
            )
        }
    }
}

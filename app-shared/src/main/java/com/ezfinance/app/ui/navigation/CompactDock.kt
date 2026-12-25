package com.ezfinance.app.ui.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.GlassPuck
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.common.GroupPeopleIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.TargetIcon
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.isLiquidGlassShaderSupported
import com.ezfinance.app.ui.common.motionSpec
import com.ezfinance.app.ui.theme.DockMaterial
import com.ezfinance.app.ui.theme.DockShape
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalGlassPrefs
import com.ezfinance.app.ui.theme.LocalIsDarkTheme
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.ezfinance.app.ui.theme.LocalReduceTransparency
import com.ezfinance.app.ui.theme.PuckStyle
import com.ezfinance.app.ui.theme.clampBorderOpacityPct
import com.ezfinance.app.ui.theme.clampDockBorderWidthDp
import com.ezfinance.app.ui.theme.clampPuckBorderWidthDp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.shapes.Capsule
import kotlin.math.abs
import kotlin.math.roundToInt

private fun compactHubIcon(hub: String, selected: Boolean): ImageVector = when (hub) {
    Hubs.HOME -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
    Hubs.WALLETS -> WalletIcon
    Hubs.PLAN -> TargetIcon
    Hubs.SPLITS -> GroupPeopleIcon
    Hubs.INSIGHTS -> ChartIcon
    else -> Icons.Filled.Home
}

/**
 * Navigation v3 dock (`docs/NAVIGATION-V3.md`): five equal labelled destination slots,
 * no centre `+`. Scrolling compacts the bar around one shared progress value so the
 * bar height, label fade/shift, active pill growth and puck morph all move at the
 * same pace. The bar is a pure overlay — it never changes the content's layout padding.
 *
 * The legacy v2 `FixedDock` (centre `+`, morph-to-`+`) remains in `DockChrome.kt`.
 */
@Composable
fun CompactDock(
    backdrop: Backdrop,
    selectedHub: String?,
    onHubTap: (String) -> Unit,
    material: DockMaterial,
    modifier: Modifier = Modifier,
    shape: DockShape = DockShape.CAPSULE,
    puckStyle: PuckStyle = PuckStyle.MATCH_BAR,
    dockBorderEnabled: Boolean = true,
    dockBorderWidthDp: Float = 1f,
    dockBorderOpacityPct: Int = 80,
    puckBorderEnabled: Boolean = true,
    puckBorderWidthDp: Float = 1f,
    puckBorderOpacityPct: Int = 80,
    compactProgress: Float = 0f,
) {
    val reduceMotion = LocalReduceMotion.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val dark = LocalIsDarkTheme.current
    val glassPrefs = LocalGlassPrefs.current
    val shaderSupported = remember { isLiquidGlassShaderSupported() }
    val density = LocalDensity.current
    val translucentBlurPx = with(density) { (24f * glassPrefs.blurPct / 100f).dp.toPx() }
    val frostedBlurPx = with(density) { (28f * glassPrefs.blurPct / 100f).dp.toPx() }
    val tintedBlurPx = with(density) { (18f * glassPrefs.blurPct / 100f).dp.toPx() }
    val translucentAlpha = (0.84f * glassPrefs.tintPct / 100f).coerceIn(0.25f, 0.95f)
    val frostedAlpha = ((if (dark) 0.72f else 0.78f) * glassPrefs.tintPct / 100f).coerceIn(0.38f, 0.94f)
    val tintedSurface = lerp(scheme.surface, colors.accent, if (dark) 0.24f else 0.16f)
    val tintedAlpha = (0.78f * glassPrefs.tintPct / 100f).coerceIn(0.34f, 0.92f)
    val translucentPuckAlpha = (0.30f * glassPrefs.tintPct / 100f).coerceIn(0.10f, 0.60f)

    val effectiveMaterial = if (
        LocalReduceTransparency.current &&
        (material == DockMaterial.TRANSLUCENT || material == DockMaterial.FROSTED || material == DockMaterial.TINTED)
    ) {
        DockMaterial.OPAQUE
    } else {
        material
    }

    val clampedDockBorderWidth = clampDockBorderWidthDp(dockBorderWidthDp)
    val dockBorderAlpha = clampBorderOpacityPct(dockBorderOpacityPct) / 100f
    val clampedPuckBorderWidth = clampPuckBorderWidthDp(puckBorderWidthDp)
    val puckBorderAlpha = clampBorderOpacityPct(puckBorderOpacityPct) / 100f
    val borderInsetDp = if (dockBorderEnabled) clampedDockBorderWidth.dp else 0.dp
    val barShape = when (shape) {
        DockShape.CAPSULE -> Capsule()
        DockShape.SQUIRCLE -> RoundedCornerShape(20.dp)
    }
    val innerBarShape = when (shape) {
        DockShape.CAPSULE -> Capsule()
        DockShape.SQUIRCLE -> RoundedCornerShape((20f - borderInsetDp.value).coerceAtLeast(12f).dp)
    }
    val puckShape = when (shape) {
        DockShape.CAPSULE -> Capsule()
        DockShape.SQUIRCLE -> RoundedCornerShape(16.dp)
    }

    val outerDockBorderColor = when (effectiveMaterial) {
        DockMaterial.FROSTED -> Color.White.copy(alpha = (if (dark) 0.34f else 0.88f) * dockBorderAlpha)
        DockMaterial.TINTED -> colors.accent.copy(alpha = (if (dark) 0.56f else 0.44f) * dockBorderAlpha)
        DockMaterial.REFRACTIVE -> (if (dark) Color.White else scheme.outline).copy(alpha = (if (dark) 0.28f else 0.48f) * dockBorderAlpha)
        DockMaterial.TRANSLUCENT -> scheme.outline.copy(alpha = 0.72f * dockBorderAlpha)
        DockMaterial.LIQUID_OPAQUE, DockMaterial.OPAQUE -> scheme.outlineVariant.copy(alpha = dockBorderAlpha)
    }

    val puckTint = if (dark) lerp(scheme.surface, colors.accent, 0.22f) else lerp(scheme.surface, colors.accent, 0.16f)
    val selectedSlotColor = when (puckStyle) {
        PuckStyle.SOLID_ACCENT -> scheme.onPrimary
        PuckStyle.SOFT_TINTED -> colors.accentStrong
        else -> scheme.onSurface
    }
    val idleColor = scheme.onSurfaceVariant

    val q = compactProgressClamped(compactProgress)
    val textMeasurer = rememberTextMeasurer()

    BoxWithConstraints(modifier.height(DOCK_BAR_HEIGHT_DP.dp)) {
        val dockWidthDp = maxWidth.value
        val barHeightDp = compactBarHeightDp(q)
        val barHeight = barHeightDp.dp
        val hasSelection = selectedHub != null
        val selectedIndex = Hubs.all.indexOf(selectedHub).coerceAtLeast(0)
        // Continuous selection position: the puck glides between slots at rest AND
        // while compacted; neighbouring slot growth/label crossfade follow the same spring.
        val glideIndex by animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = motionSpec(reduceMotion),
            label = "compact-dock-glide",
        )
        val selectionAlpha by animateFloatAsState(
            targetValue = if (hasSelection) 1f else 0f,
            animationSpec = motionSpec(reduceMotion),
            label = "compact-dock-selection-alpha",
        )

        val labels = Hubs.all.map { DockGraph.label(it) }
        val labelWidths = labels.map { label ->
            val style = TextStyle(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium)
            with(density) { textMeasurer.measure(label, style).size.width.toDp().value }
        }
        val pillWidths = labelWidths.map { compactActivePillWidthDp(it) }
        val usableWidth = dockWidthDp - 2f * DOCK_SLOT_PADDING_DP - 4f * DOCK_SLOT_GAP_DP
        val restSlotWidth = usableWidth / Hubs.all.size

        // Per-slot activation (0..1) for the current glide position; fades smoothly
        // when a hub-less route (Inbox) becomes active.
        val weights = Hubs.all.indices.map { i ->
            selectionAlpha * (1f - abs(glideIndex - i)).coerceIn(0f, 1f)
        }
        val sumWeights = weights.sum()
        // Slot growth is driven by progress q (same pace as bar height / label fade).
        val focus = Hubs.all.indices.map { i -> weights[i] * q }
        val extraTotal = Hubs.all.indices.sumOf { i ->
            ((pillWidths[i] - restSlotWidth) * focus[i]).toDouble()
        }.toFloat()
        val sumFocus = focus.sum()
        val slotWidths = Hubs.all.indices.map { i ->
            val grow = (pillWidths[i] - restSlotWidth) * focus[i]
            val shrink = if ((Hubs.all.size - sumFocus) > 0.001f) {
                extraTotal * (1f - focus[i]) / (Hubs.all.size - sumFocus)
            } else {
                0f
            }
            (restSlotWidth + grow - shrink).coerceAtLeast(1f)
        }
        val slotLefts = FloatArray(Hubs.all.size)
        var cursor = DOCK_SLOT_PADDING_DP
        for (i in Hubs.all.indices) {
            slotLefts[i] = cursor
            cursor += slotWidths[i] + DOCK_SLOT_GAP_DP
        }

        val activeCenter = if (sumWeights > 0.001f) {
            Hubs.all.indices.sumOf { i -> (weights[i] * (slotLefts[i] + slotWidths[i] / 2f)).toDouble() }.toFloat() / sumWeights
        } else {
            DOCK_SLOT_PADDING_DP + restSlotWidth / 2f
        }
        val activePillWidth = if (sumWeights > 0.001f) {
            Hubs.all.indices.sumOf { i -> (weights[i] * pillWidths[i]).toDouble() }.toFloat() / sumWeights
        } else {
            DOCK_PUCK_WIDTH_DP
        }
        val puckWidth = compactPuckWidthDp(activePillWidth, q)
        val puckHeight = compactPuckHeightDp(q)
        val puckLeft = compactPuckLeftDp(activeCenter, puckWidth, dockWidthDp)
        val puckTop = (DOCK_BAR_HEIGHT_DP - barHeightDp) / 2f +
            (4f + (6f - 4f) * q)

        // Shared linear offsets — same pace as bar height and label opacity.
        val iconTop = 5f + (13f - 5f) * q
        val labelTopRest = 30f
        val labelTopCompact = (48f - 13f) / 2f

        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(dockWidthDp.dp)
                    .height(barHeight),
            ) {
                val innerSurfaceMod = Modifier
                    .fillMaxSize()
                    .padding(borderInsetDp)
                    .clip(innerBarShape)
                when (effectiveMaterial) {
                    DockMaterial.OPAQUE -> Box(
                        innerSurfaceMod.background(scheme.surface, innerBarShape),
                    )
                    DockMaterial.LIQUID_OPAQUE -> {
                        Box(innerSurfaceMod.background(scheme.surface, innerBarShape))
                        Box(
                            innerSurfaceMod.background(
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Black.copy(alpha = 0.10f)),
                                ),
                                innerBarShape,
                            ),
                        )
                    }
                    DockMaterial.FROSTED -> {
                        if (shaderSupported) {
                            Box(
                                innerSurfaceMod.drawBackdrop(
                                    backdrop = backdrop,
                                    shape = { innerBarShape },
                                    highlight = {
                                        Highlight(width = (glassPrefs.rimDp * 0.55f).coerceAtLeast(0.5f).dp, style = HighlightStyle.Plain)
                                    },
                                    effects = {
                                        vibrancy()
                                        blur(frostedBlurPx)
                                    },
                                    onDrawSurface = { drawRect(scheme.surface.copy(alpha = frostedAlpha)) },
                                ),
                            )
                        } else {
                            Box(innerSurfaceMod.background(scheme.surface.copy(alpha = frostedAlpha.coerceAtLeast(0.84f)), innerBarShape))
                        }
                    }
                    DockMaterial.TINTED -> {
                        if (shaderSupported) {
                            Box(
                                innerSurfaceMod.drawBackdrop(
                                    backdrop = backdrop,
                                    shape = { innerBarShape },
                                    highlight = {
                                        Highlight(width = (glassPrefs.rimDp * 0.5f).coerceAtLeast(0.5f).dp, style = HighlightStyle.Plain)
                                    },
                                    effects = {
                                        vibrancy()
                                        blur(tintedBlurPx)
                                    },
                                    onDrawSurface = { drawRect(tintedSurface.copy(alpha = tintedAlpha)) },
                                ),
                            )
                        } else {
                            Box(innerSurfaceMod.background(tintedSurface.copy(alpha = tintedAlpha.coerceAtLeast(0.86f)), innerBarShape))
                        }
                    }
                    DockMaterial.TRANSLUCENT -> {
                        if (shaderSupported) {
                            Box(
                                innerSurfaceMod.drawBackdrop(
                                    backdrop = backdrop,
                                    shape = { innerBarShape },
                                    highlight = {
                                        Highlight(width = (glassPrefs.rimDp * 0.5f).dp, style = HighlightStyle.Plain)
                                    },
                                    effects = {
                                        vibrancy()
                                        blur(translucentBlurPx)
                                    },
                                    onDrawSurface = { drawRect(scheme.surface.copy(alpha = translucentAlpha)) },
                                ),
                            )
                        } else {
                            Box(innerSurfaceMod.background(scheme.surface.copy(alpha = translucentAlpha.coerceAtLeast(0.84f)), innerBarShape))
                        }
                    }
                    DockMaterial.REFRACTIVE -> GlassSurface(
                        backdrop = backdrop,
                        shape = innerBarShape,
                        modifier = Modifier.fillMaxSize().padding(borderInsetDp),
                    ) {}
                }

                if (dockBorderEnabled) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .border(clampedDockBorderWidth.dp, outerDockBorderColor, barShape),
                    )
                }
            }

            // Active puck (lit material chip / liquid glass / user style) — morphs into
            // the inline icon+label pill as the dock compacts.
            val puckModifier = Modifier
                .offset(x = puckLeft.dp, y = puckTop.dp)
                .width(puckWidth.dp)
                .height(puckHeight.dp)
                .alpha(selectionAlpha)

            fun Modifier.optionalPuckBorder(color: Color): Modifier =
                if (puckBorderEnabled) {
                    border(
                        clampedPuckBorderWidth.dp,
                        color.copy(alpha = (color.alpha * puckBorderAlpha).coerceIn(0.08f, 1f)),
                        puckShape,
                    )
                } else {
                    this
                }

            when (puckStyle) {
                PuckStyle.SOLID_ACCENT -> Box(
                    puckModifier
                        .clip(puckShape)
                        .background(Brush.verticalGradient(listOf(colors.accentStrong, colors.accent)), puckShape)
                        .optionalPuckBorder(colors.accentStrong.copy(alpha = 0.65f)),
                )
                PuckStyle.SOFT_TINTED -> Box(
                    puckModifier
                        .clip(puckShape)
                        .background(colors.accentSoft, puckShape)
                        .optionalPuckBorder(colors.accent.copy(alpha = 0.48f)),
                )
                PuckStyle.FROSTED -> {
                    val frostedFill = if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.80f)
                    val frostedBorder = if (dark) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.95f)
                    Box(
                        puckModifier
                            .clip(puckShape)
                            .background(frostedFill, puckShape)
                            .optionalPuckBorder(frostedBorder),
                    )
                }
                PuckStyle.LIQUID_GLASS -> GlassPuck(
                    backdrop = backdrop,
                    modifier = puckModifier,
                    shape = puckShape,
                    borderEnabled = puckBorderEnabled,
                    borderWidthDp = clampedPuckBorderWidth,
                    borderOpacityPct = puckBorderOpacityPct,
                ) {}
                PuckStyle.MATCH_BAR -> when (effectiveMaterial) {
                    DockMaterial.REFRACTIVE -> GlassPuck(
                        backdrop = backdrop,
                        modifier = puckModifier,
                        shape = puckShape,
                        borderEnabled = puckBorderEnabled,
                        borderWidthDp = clampedPuckBorderWidth,
                        borderOpacityPct = puckBorderOpacityPct,
                    ) {}
                    DockMaterial.FROSTED -> Box(
                        puckModifier
                            .clip(puckShape)
                            .background(if (dark) Color.White.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.78f), puckShape)
                            .optionalPuckBorder(if (dark) Color.White.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.92f)),
                    )
                    DockMaterial.TINTED -> Box(
                        puckModifier
                            .clip(puckShape)
                            .background(colors.accent.copy(alpha = if (dark) 0.28f else 0.20f), puckShape)
                            .optionalPuckBorder(colors.accent.copy(alpha = 0.50f)),
                    )
                    DockMaterial.TRANSLUCENT -> Box(
                        puckModifier
                            .clip(puckShape)
                            .background(colors.accent.copy(alpha = translucentPuckAlpha), puckShape)
                            .optionalPuckBorder(Color.White.copy(alpha = if (dark) 0.28f else 0.45f)),
                    )
                    DockMaterial.LIQUID_OPAQUE -> Box(
                        puckModifier
                            .clip(puckShape)
                            .background(puckTint, puckShape)
                            .optionalPuckBorder(colors.accent.copy(alpha = 0.28f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(puckShape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Black.copy(alpha = 0.10f)),
                                    ),
                                    puckShape,
                                ),
                        )
                    }
                    DockMaterial.OPAQUE -> Box(
                        puckModifier
                            .clip(puckShape)
                            .background(puckTint, puckShape)
                            .optionalPuckBorder(colors.accent.copy(alpha = 0.28f)),
                    )
                }
            }

            // Five destination slots. Every value is continuous in q and the gliding
            // activation weight — labels/icon/puck glide & crossfade, never snap.
            for (index in Hubs.all.indices) {
                val hub = Hubs.all[index]
                val isSelected = hasSelection && hub == selectedHub
                val w = weights[index].coerceIn(0f, 1f)
                val slotWidth = slotWidths[index]
                val slotLeft = slotLefts[index]
                val label = labels[index]
                val labelWidth = labelWidths[index]
                val tint = lerp(idleColor, selectedSlotColor, w)
                val iconActive = w > 0.5f

                val restIconX = (slotWidth - DOCK_ICON_SIZE_DP) / 2f
                val restLabelX = (slotWidth - labelWidth) / 2f
                val groupWidth = DOCK_ICON_SIZE_DP + DOCK_LABEL_GAP_DP + labelWidth
                val compactIconX = (slotWidth - groupWidth) / 2f
                val compactLabelX = compactIconX + DOCK_ICON_SIZE_DP + DOCK_LABEL_GAP_DP
                val iconX = restIconX + (compactIconX - restIconX) * w * q
                val labelX = restLabelX + (compactLabelX - restLabelX) * w * q
                val labelY = labelTopRest + (labelTopCompact - labelTopRest) * w * q
                val labelAlpha = (1f - q * (1f - w)).coerceIn(0f, 1f)
                val labelWeight = FontWeight((500f + 100f * w).roundToInt().coerceIn(500, 600))

                Box(
                    Modifier
                        .offset(x = slotLeft.dp, y = 6.dp)
                        .width(slotWidth.dp)
                        .height(48.dp),
                ) {
                    Pressable(
                        onClick = { onHubTap(hub) },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("dock_slot_$hub")
                            .semantics {
                                this.selected = isSelected
                                contentDescription = label
                            },
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            if (hub == Hubs.HOME) {
                                // Crossfade filled/outlined home icon with activation weight.
                                Icon(
                                    Icons.Outlined.Home,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier
                                        .graphicsLayer {
                                            translationX = iconX.dp.toPx()
                                            translationY = iconTop.dp.toPx()
                                        }
                                        .size(DOCK_ICON_SIZE_DP.dp)
                                        .alpha(1f - w),
                                )
                                Icon(
                                    Icons.Filled.Home,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier
                                        .graphicsLayer {
                                            translationX = iconX.dp.toPx()
                                            translationY = iconTop.dp.toPx()
                                        }
                                        .size(DOCK_ICON_SIZE_DP.dp)
                                        .alpha(w),
                                )
                            } else {
                                Icon(
                                    compactHubIcon(hub, iconActive),
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier
                                        .graphicsLayer {
                                            translationX = iconX.dp.toPx()
                                            translationY = iconTop.dp.toPx()
                                        }
                                        .size(DOCK_ICON_SIZE_DP.dp),
                                )
                            }
                            if (labelAlpha > 0.01f) {
                                Text(
                                    label,
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = labelWeight,
                                    color = tint,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .graphicsLayer {
                                            translationX = labelX.dp.toPx()
                                            translationY = labelY.dp.toPx()
                                        }
                                        .alpha(labelAlpha),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Separate compact round `+` button on the right side of the dock (not touching the
 * screen edge). Stays visible on scroll; opens the universal QuickAdd sheet.
 */
@Composable
fun DockPlusButton(
    backdrop: Backdrop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Add",
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .size(DOCK_ADD_BUTTON_SIZE_DP.dp)
            .testTag("dock_add_button"),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            backdrop = backdrop,
            shape = CircleShape,
            modifier = Modifier.fillMaxSize(),
        ) {
            Pressable(
                onClick = onClick,
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(colors.accentStrong, colors.accent))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = contentDescription,
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

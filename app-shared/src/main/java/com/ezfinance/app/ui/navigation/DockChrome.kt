package com.ezfinance.app.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.R
import com.ezfinance.app.data.munim.MunimPoint
import com.ezfinance.app.data.munim.computeMunimEdgeBoundsPx
import com.ezfinance.app.data.munim.computeMunimTetherControl
import com.ezfinance.app.data.munim.evaluateMunim2DPull
import com.ezfinance.app.data.munim.pullHintText
import com.ezfinance.app.data.munim.sampleUniformBezierDots
import com.ezfinance.app.data.munim.uniformMunimDotRadiusDp
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.GlassPuck
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.common.GroupPeopleIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.isLiquidGlassShaderSupported
import com.ezfinance.app.ui.common.motionSpec
import com.ezfinance.app.ui.theme.AppColors
import com.ezfinance.app.ui.theme.DockMaterial
import com.ezfinance.app.ui.theme.DockShape
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalGlassPrefs
import com.ezfinance.app.ui.theme.LocalIsDarkTheme
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.ezfinance.app.ui.theme.LocalReduceTransparency
import com.ezfinance.app.ui.theme.MunimEdgeColorPreset
import com.ezfinance.app.ui.theme.PuckStyle
import com.ezfinance.app.ui.theme.clampBorderOpacityPct
import com.ezfinance.app.ui.theme.clampDockBorderWidthDp
import com.ezfinance.app.ui.theme.clampMunimOpacityPct
import com.ezfinance.app.ui.theme.clampMunimYFraction
import com.ezfinance.app.ui.theme.clampPuckBorderWidthDp
import kotlin.math.hypot
import kotlin.math.roundToInt
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch

/** Collapsed (+) bar geometry: the morph ends as a 56dp circle in the dock's right-end slot. */
const val DOCK_COLLAPSED_SIZE_DP = 56f
private const val DOCK_MORPH_MIN_DP = 40f

/**
 * Pure morph geometry (JVM-testable): bar width while the dock springs from
 * full width to the collapsed circle. [collapseFraction] may overshoot
 * slightly past 0..1 (spring bounce); the width follows the overshoot within
 * sane bounds so the settle reads as liquid, never collapsing to nothing.
 */
fun dockMorphBarWidthDp(fullWidthDp: Float, collapseFraction: Float): Float {
    val f = collapseFraction.coerceIn(-0.08f, 1.12f)
    return (fullWidthDp + (DOCK_COLLAPSED_SIZE_DP - fullWidthDp) * f).coerceAtLeast(DOCK_MORPH_MIN_DP)
}

fun dockMorphBarHeightDp(collapseFraction: Float): Float {
    val f = collapseFraction.coerceIn(-0.08f, 1.12f)
    return (DOCK_BAR_HEIGHT_DP + (DOCK_COLLAPSED_SIZE_DP - DOCK_BAR_HEIGHT_DP) * f)
        .coerceAtLeast(DOCK_MORPH_MIN_DP)
}

/** Slots/labels are fully gone shortly past halfway; the + arrives right after. */
fun dockSlotsAlpha(collapseFraction: Float): Float =
    (1f - collapseFraction.coerceIn(0f, 1f) * 1.8f).coerceIn(0f, 1f)

fun dockPlusAlpha(collapseFraction: Float): Float =
    ((collapseFraction.coerceIn(0f, 1f) - 0.45f) / 0.55f).coerceIn(0f, 1f)

private fun hubIcon(hub: String, selected: Boolean): ImageVector = when (hub) {
    "home" -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
    "accounts" -> WalletIcon
    "shared" -> GroupPeopleIcon
    "insights" -> ChartIcon
    else -> Icons.Filled.Home
}

/**
 * Fixed dock, 60dp tall (UI_POLISH §4): five flex-equal visual slots —
 * four hub slots (74×52 puck, uniform 4dp vertical margins, edge-clamped
 * horizontal travel, 2dp inner margin always kept) around a centre +
 * action slot ([onCenterPlusClick], opens the fused QuickAdd sheet; Inbox
 * lives in the header now). Paint follows the user-selected [DockMaterial],
 * [DockShape] (Rounded capsule or Squircle, puck follows automatically),
 * [PuckStyle], and outer/puck border settings (outer border sits outside
 * the inset glass rim so they never collide).
 */
@Composable
fun FixedDock(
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
    collapseFraction: Float = 0f,
    onCollapsedPlusClick: () -> Unit = {},
    onCenterPlusClick: () -> Unit = {},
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

    // Reduced transparency always wins — blur/glass presets step down to opaque.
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

    // Inset inner glass/rim layer by the outer border width so border never collides with RIM highlight.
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
        DockMaterial.FROSTED -> (if (dark) Color.White else Color.White).copy(alpha = (if (dark) 0.34f else 0.88f) * dockBorderAlpha)
        DockMaterial.TINTED -> colors.accent.copy(alpha = (if (dark) 0.56f else 0.44f) * dockBorderAlpha)
        DockMaterial.REFRACTIVE -> (if (dark) Color.White else scheme.outline).copy(alpha = (if (dark) 0.28f else 0.48f) * dockBorderAlpha)
        DockMaterial.TRANSLUCENT -> scheme.outline.copy(alpha = 0.72f * dockBorderAlpha)
        DockMaterial.LIQUID_OPAQUE, DockMaterial.OPAQUE -> scheme.outlineVariant.copy(alpha = dockBorderAlpha)
    }

    val puckTint = if (dark) {
        lerp(scheme.surface, colors.accent, 0.22f)
    } else {
        lerp(scheme.surface, colors.accent, 0.16f)
    }
    val selectedSlotColor = when (puckStyle) {
        PuckStyle.SOLID_ACCENT -> scheme.onPrimary
        PuckStyle.SOFT_TINTED -> colors.accentStrong
        else -> scheme.onSurface
    }
    val idleColor = scheme.onSurfaceVariant

    BoxWithConstraints(modifier.height(60.dp)) {
        val slotWidth = (maxWidth - 12.dp - 8.dp) / 5
        val selectedIndex = LEGACY_DOCK_HUBS.indexOf(selectedHub).coerceAtLeast(0)
        val puckX by animateDpAsState(
            targetValue = dockPuckLeftDp(dockVisualSlotIndex(selectedIndex), slotWidth.value, maxWidth.value).dp,
            animationSpec = motionSpec(reduceMotion),
            label = "dock-puck-x",
        )
        val puckAlpha by animateFloatAsState(
            targetValue = if (selectedHub == null) 0f else 1f,
            animationSpec = motionSpec(reduceMotion),
            label = "dock-puck-alpha",
        )
        // Scroll morph: bar shrinks from full width to a 56dp circle/squircle anchored
        // at the right end (slots squish toward that edge and fade, + arrives).
        val morphFraction = collapseFraction.coerceIn(0f, 1f)
        val fullWidthDp = maxWidth
        val barWidth = dockMorphBarWidthDp(fullWidthDp.value, collapseFraction).dp
        val barHeight = dockMorphBarHeightDp(collapseFraction).dp
        val slotsAlpha = dockSlotsAlpha(collapseFraction)
        val plusAlpha = dockPlusAlpha(collapseFraction)
        Box(Modifier.fillMaxSize()) {
          Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(barWidth)
                .height(barHeight),
          ) {
            // Inner dock surface + RIM highlight (inset inside outer border so they never collide).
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
                                    Highlight(
                                        width = (glassPrefs.rimDp * 0.55f).coerceAtLeast(0.5f).dp,
                                        style = HighlightStyle.Plain,
                                    )
                                },
                                effects = {
                                    vibrancy()
                                    blur(frostedBlurPx)
                                },
                                onDrawSurface = { drawRect(scheme.surface.copy(alpha = frostedAlpha)) },
                            ),
                        )
                    } else {
                        Box(
                            innerSurfaceMod.background(scheme.surface.copy(alpha = frostedAlpha.coerceAtLeast(0.84f)), innerBarShape),
                        )
                    }
                }
                DockMaterial.TINTED -> {
                    if (shaderSupported) {
                        Box(
                            innerSurfaceMod.drawBackdrop(
                                backdrop = backdrop,
                                shape = { innerBarShape },
                                highlight = {
                                    Highlight(
                                        width = (glassPrefs.rimDp * 0.5f).coerceAtLeast(0.5f).dp,
                                        style = HighlightStyle.Plain,
                                    )
                                },
                                effects = {
                                    vibrancy()
                                    blur(tintedBlurPx)
                                },
                                onDrawSurface = { drawRect(tintedSurface.copy(alpha = tintedAlpha)) },
                            ),
                        )
                    } else {
                        Box(
                            innerSurfaceMod.background(tintedSurface.copy(alpha = tintedAlpha.coerceAtLeast(0.86f)), innerBarShape),
                        )
                    }
                }
                DockMaterial.TRANSLUCENT -> {
                    if (shaderSupported) {
                        Box(
                            innerSurfaceMod.drawBackdrop(
                                backdrop = backdrop,
                                shape = { innerBarShape },
                                highlight = {
                                    Highlight(
                                        width = (glassPrefs.rimDp * 0.5f).dp,
                                        style = HighlightStyle.Plain,
                                    )
                                },
                                effects = {
                                    vibrancy()
                                    blur(translucentBlurPx)
                                },
                                onDrawSurface = { drawRect(scheme.surface.copy(alpha = translucentAlpha)) },
                            ),
                        )
                    } else {
                        Box(
                            innerSurfaceMod.background(scheme.surface.copy(alpha = translucentAlpha.coerceAtLeast(0.84f)), innerBarShape),
                        )
                    }
                }
                DockMaterial.REFRACTIVE -> GlassSurface(
                    backdrop = backdrop,
                    shape = innerBarShape,
                    modifier = Modifier.fillMaxSize().padding(borderInsetDp),
                ) {}
            }

            // Outer dock border on the outermost perimeter (disjoint from inner glass rim).
            if (dockBorderEnabled) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .border(clampedDockBorderWidth.dp, outerDockBorderColor, barShape),
                )
            }

            // Puck paint by PuckStyle (or MATCH_BAR -> follows effectiveMaterial).
            val puckModifier = Modifier
                // Keep the puck visually parked as the bar's left edge travels
                // right during the morph: compensate by the width already shed.
                .offset(
                    x = puckX - (fullWidthDp - barWidth),
                    y = (4f + (2f - 4f) * morphFraction).dp,
                )
                .width(74.dp)
                .height(52.dp)
                .alpha(puckAlpha * slotsAlpha)

            fun Modifier.optionalPuckBorder(color: Color): Modifier =
                if (puckBorderEnabled) {
                    border(clampedPuckBorderWidth.dp, color.copy(alpha = (color.alpha * puckBorderAlpha).coerceIn(0.08f, 1f)), puckShape)
                } else {
                    this
                }

            when (puckStyle) {
                PuckStyle.SOLID_ACCENT -> Box(
                    puckModifier
                        .clip(puckShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(colors.accentStrong, colors.accent),
                            ),
                            puckShape,
                        )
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
                            .background(
                                if (dark) Color.White.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.78f),
                                puckShape,
                            )
                            .optionalPuckBorder(
                                if (dark) Color.White.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.92f),
                            ),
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

            if (slotsAlpha > 0.01f) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .alpha(slotsAlpha)
                        .graphicsLayer {
                            // Squish toward the right edge the bar collapses into,
                            // so the slots read as sucked into the + rather than
                            // merely fading in place.
                            transformOrigin = TransformOrigin(1f, 0.5f)
                            val squishX = 1f - 0.22f * morphFraction
                            val squishY = 1f - 0.10f * morphFraction
                            scaleX = squishX
                            scaleY = squishY
                        }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (slot in 0 until DOCK_SLOT_COUNT) {
                        if (slot > 0) Spacer(Modifier.width(2.dp))
                        if (slot == DOCK_CENTER_SLOT) {
                            // Centre + : the only add affordance (opens the fused
                            // QuickAdd sheet). Accent-gradient circle in its slot.
                            Pressable(
                                onClick = onCenterPlusClick,
                                enabled = morphFraction < 0.4f,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dock_center_add"),
                            ) {
                                Box(
                                    Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(colors.accentStrong, colors.accent),
                                            ),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Filled.Add,
                                        contentDescription = "Add",
                                        tint = scheme.onPrimary,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        } else {
                            val hub = LEGACY_DOCK_HUBS[if (slot < DOCK_CENTER_SLOT) slot else slot - 1]
                            val selected = hub == selectedHub
                            val legacyLabel = LEGACY_DOCK_LABELS[hub].orEmpty()
                            val tint = if (selected) selectedSlotColor else idleColor
                            Pressable(
                                onClick = { onHubTap(hub) },
                                // Slots are gone (and unclickable) once the morph passes ~40%.
                                enabled = morphFraction < 0.4f,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dock_slot_$hub")
                                    .semantics { this.selected = selected },
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        hubIcon(hub, selected),
                                        contentDescription = legacyLabel,
                                        tint = tint,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        legacyLabel,
                                        fontSize = 11.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = tint,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // Collapsed + : fades/scales in as the slots leave.
            if (plusAlpha > 0f) {
                Pressable(
                    onClick = onCollapsedPlusClick,
                    enabled = plusAlpha > 0.5f,
                    haptics = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("dock_collapsed_add")
                        .alpha(plusAlpha)
                        .graphicsLayer {
                            val plusScale = 0.7f + 0.3f * plusAlpha
                            scaleX = plusScale
                            scaleY = plusScale
                        },
                ) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = "Add",
                        tint = scheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
          } // morphing bar
        }
    }
}

/** Gradient stop pair + icon tint for Munim edge handle presets (Theme accent or 4 grey shades). */
data class MunimEdgeResolvedPalette(
    val primary: Color,
    val secondary: Color,
    val iconTint: Color,
)

fun resolveMunimEdgePalette(
    preset: MunimEdgeColorPreset,
    appColors: AppColors,
    onPrimary: Color,
): MunimEdgeResolvedPalette = when (preset) {
    MunimEdgeColorPreset.THEME -> MunimEdgeResolvedPalette(
        primary = appColors.accentStrong,
        secondary = appColors.accent,
        iconTint = onPrimary,
    )
    MunimEdgeColorPreset.GREY_LIGHT -> MunimEdgeResolvedPalette(
        primary = Color(0xFFDCE1EA),
        secondary = Color(0xFFC2C9D6),
        iconTint = Color(0xFF161A22),
    )
    MunimEdgeColorPreset.GREY_SOFT -> MunimEdgeResolvedPalette(
        primary = Color(0xFFA7B0BE),
        secondary = Color(0xFF8C96A6),
        iconTint = Color(0xFF12161E),
    )
    MunimEdgeColorPreset.GREY_SLATE -> MunimEdgeResolvedPalette(
        primary = Color(0xFF6B7483),
        secondary = Color(0xFF535B68),
        iconTint = Color.White,
    )
    MunimEdgeColorPreset.GREY_CHARCOAL -> MunimEdgeResolvedPalette(
        primary = Color(0xFF3E4552),
        secondary = Color(0xFF282D36),
        iconTint = Color.White,
    )
}

/**
 * Munim edge lines + 2D thumb-following pull-to-open:
 * - Left & right handles support customizable color (Theme accent or 4 grey shades),
 *   opacity (25% minimum), thickness, height, and synced or independent vertical Y position.
 * - Dragging follows the user's thumb in 2D with uniform trailing Bezier dots and the custom
 *   Munim Head SVG icon, springing smoothly back into the edge on cancel/short release.
 * - Activates when crossing EITHER 50% horizontal screen width OR 50% vertical threshold
 *   from bottom/top, displaying matching 50% threshold guides & status instruction pill.
 */
@Composable
fun MunimEdgeLayer(
    thicknessDp: Float,
    heightDp: Float,
    leftEnabled: Boolean,
    rightEnabled: Boolean,
    edgeOpacityPct: Int,
    edgeColorPreset: MunimEdgeColorPreset,
    syncVertical: Boolean,
    leftYFraction: Float,
    rightYFraction: Float,
    faded: Boolean,
    imeVisible: Boolean,
    onProgress: (Float) -> Unit,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val headDragOffset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var activeSide by remember { mutableStateOf<String?>(null) }
    var isDragging by remember { mutableStateOf(false) }

    val resolvedPalette = resolveMunimEdgePalette(edgeColorPreset, colors, scheme.onPrimary)
    val baseEdgeAlpha = clampMunimOpacityPct(edgeOpacityPct) / 100f

    BoxWithConstraints(modifier.fillMaxSize()) {
        val screenWPx = with(density) { maxWidth.toPx() }
        val screenHPx = with(density) { maxHeight.toPx() }
        val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
        val navBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
        val edgeSafeMarginPx = with(density) { 8.dp.toPx() }
        val topInsetPx = statusTopPx + edgeSafeMarginPx
        val bottomInsetPx = navBottomPx + edgeSafeMarginPx
        val safeBottomYPx = (screenHPx - bottomInsetPx).coerceAtLeast(topInsetPx + 1f)
        val edgeHeightPx = with(density) { heightDp.dp.toPx() }
        val headSizeDp = 42.dp
        val headHalfPx = with(density) { (headSizeDp / 2).toPx() }

        val leftBounds = computeMunimEdgeBoundsPx(
            containerHeightPx = screenHPx,
            topInsetPx = topInsetPx,
            bottomInsetPx = bottomInsetPx,
            edgeHeightPx = edgeHeightPx,
            yFraction = clampMunimYFraction(leftYFraction),
        )
        val effectiveRightY = if (syncVertical) leftYFraction else rightYFraction
        val rightBounds = computeMunimEdgeBoundsPx(
            containerHeightPx = screenHPx,
            topInsetPx = topInsetPx,
            bottomInsetPx = bottomInsetPx,
            edgeHeightPx = edgeHeightPx,
            yFraction = clampMunimYFraction(effectiveRightY),
        )

        val anchorPoint = when (activeSide) {
            "left" -> MunimPoint(0f, leftBounds.centerYPx)
            "right" -> MunimPoint(screenWPx, rightBounds.centerYPx)
            else -> MunimPoint(0f, leftBounds.centerYPx)
        }
        val dragOffset = headDragOffset.value
        val showStretch = activeSide != null && (isDragging || dragOffset.getDistance() > 1f)
        val currentHeadPoint = MunimPoint(
            x = anchorPoint.x + dragOffset.x,
            y = anchorPoint.y + dragOffset.y,
        )
        val eval = evaluateMunim2DPull(
            anchor = anchorPoint,
            head = currentHeadPoint,
            isLeftEdge = activeSide != "right",
            screenWidthPx = screenWPx,
            safeTopPx = topInsetPx,
            safeBottomPx = safeBottomYPx,
            isDragging = showStretch,
            touchSlopPx = with(density) { 8.dp.toPx() },
        )
        SideEffect { onProgress(eval.progress) }

        val lineAlpha by animateFloatAsState(
            targetValue = if (imeVisible) 0f else if (faded) 0.45f else 1f,
            animationSpec = motionSpec(LocalReduceMotion.current),
            label = "munim-edge-alpha",
        )

        // Left & right edge hit strips placed dynamically at their configured vertical coordinates.
        listOf(
            Triple("left", leftEnabled, leftBounds),
            Triple("right", rightEnabled, rightBounds),
        ).forEach { (side, enabled, bounds) ->
            if (!enabled) return@forEach
            val isLeft = side == "left"
            val sideAnchorY = bounds.centerYPx
            Box(
                Modifier
                    .offset { IntOffset(x = if (isLeft) 0 else (screenWPx - 12.dp.toPx()).roundToInt(), y = bounds.topPx) }
                    .width(12.dp)
                    .height(with(density) { bounds.heightPx.toDp() })
                    .pointerInput(side, screenWPx, screenHPx, topInsetPx, safeBottomYPx, sideAnchorY) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var rawDx = 0f
                            var rawDy = 0f
                            var started = false
                            try {
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull() ?: break
                                    val delta = change.positionChange()
                                    rawDx += delta.x
                                    rawDy += delta.y
                                    if (!started && hypot(rawDx, rawDy) > viewConfiguration.touchSlop) {
                                        started = true
                                        activeSide = side
                                        isDragging = true
                                        scope.launch { headDragOffset.snapTo(Offset.Zero) }
                                    }
                                    if (started) {
                                        change.consume()
                                        val clampedX = if (isLeft) {
                                            rawDx.coerceIn(0f, (screenWPx - headHalfPx).coerceAtLeast(0f))
                                        } else {
                                            rawDx.coerceIn(-(screenWPx - headHalfPx).coerceAtLeast(0f), 0f)
                                        }
                                        val minDy = (topInsetPx + headHalfPx) - sideAnchorY
                                        val maxDy = (safeBottomYPx - headHalfPx) - sideAnchorY
                                        val clampedY = if (minDy <= maxDy) rawDy.coerceIn(minDy, maxDy) else 0f
                                        scope.launch { headDragOffset.snapTo(Offset(clampedX, clampedY)) }
                                    }
                                } while (event.changes.any { it.pressed })
                            } finally {
                                if (started) {
                                    isDragging = false
                                    val finalOffset = headDragOffset.value
                                    val releaseEval = evaluateMunim2DPull(
                                        anchor = MunimPoint(if (isLeft) 0f else screenWPx, sideAnchorY),
                                        head = MunimPoint(
                                            x = (if (isLeft) 0f else screenWPx) + finalOffset.x,
                                            y = sideAnchorY + finalOffset.y,
                                        ),
                                        isLeftEdge = isLeft,
                                        screenWidthPx = screenWPx,
                                        safeTopPx = topInsetPx,
                                        safeBottomPx = safeBottomYPx,
                                        isDragging = true,
                                        touchSlopPx = viewConfiguration.touchSlop,
                                    )
                                    scope.launch {
                                        headDragOffset.animateTo(
                                            Offset.Zero,
                                            spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        )
                                        if (!isDragging && activeSide == side) {
                                            activeSide = null
                                        }
                                    }
                                    if (releaseEval.crossed) onActivate()
                                }
                            }
                            // No consume on plain taps: the 12dp edge strips overlay edge screen bounds,
                            // and consuming the down event here would cancel underlying button clicks.
                        }
                    },
            ) {
                Box(
                    Modifier
                        .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                        .width(thicknessDp.dp)
                        .fillMaxHeight()
                        .clip(
                            RoundedCornerShape(
                                topStart = if (!isLeft) 6.dp else 0.dp,
                                bottomStart = if (!isLeft) 6.dp else 0.dp,
                                topEnd = if (isLeft) 6.dp else 0.dp,
                                bottomEnd = if (isLeft) 6.dp else 0.dp,
                            ),
                        )
                        .background(Brush.verticalGradient(listOf(resolvedPalette.primary, resolvedPalette.secondary)))
                        .alpha(lineAlpha * baseEdgeAlpha),
                )
            }
        }

        if (showStretch) {
            val isLeft = activeSide == "left"
            val dotRadiusPx = with(density) { uniformMunimDotRadiusDp(thicknessDp).dp.toPx() }
            val dotSpacingPx = with(density) { maxOf(13.dp.toPx(), dotRadiusPx * 3.4f) }
            val minArchPx = with(density) { 28.dp.toPx() }
            val controlPoint = computeMunimTetherControl(
                anchor = anchorPoint,
                head = currentHeadPoint,
                isLeftEdge = isLeft,
                minArchPx = minArchPx,
            )
            val trailDots = sampleUniformBezierDots(
                start = anchorPoint,
                control = controlPoint,
                end = currentHeadPoint,
                spacingPx = dotSpacingPx,
                startMarginPx = dotSpacingPx * 0.55f,
                endMarginPx = headHalfPx + dotRadiusPx * 1.4f,
            )

            // Dim background, 50% horizontal + vertical guides, and uniform Bezier trailing dots.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.50f * eval.progress)),
            )
            Canvas(Modifier.fillMaxSize()) {
                val guideStroke = 2.dp.toPx()
                val dashPattern = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))

                // 50% horizontal threshold guide (left/right).
                drawLine(
                    color = if (eval.crossedHorizontal) resolvedPalette.primary else resolvedPalette.primary.copy(alpha = 0.72f),
                    start = Offset(eval.horizontalThresholdX, topInsetPx),
                    end = Offset(eval.horizontalThresholdX, safeBottomYPx),
                    strokeWidth = if (eval.crossedHorizontal) guideStroke * 1.45f else guideStroke,
                    pathEffect = if (eval.crossedHorizontal) null else dashPattern,
                )

                // 50% vertical threshold guide (shown when pulling up/down beyond initial slop).
                val vertTargetY = eval.activeVerticalThresholdY
                if (vertTargetY != null && kotlin.math.abs(dragOffset.y) > 12.dp.toPx()) {
                    drawLine(
                        color = if (eval.crossedVertical) resolvedPalette.primary else resolvedPalette.primary.copy(alpha = 0.72f),
                        start = Offset(16.dp.toPx(), vertTargetY),
                        end = Offset(size.width - 16.dp.toPx(), vertTargetY),
                        strokeWidth = if (eval.crossedVertical) guideStroke * 1.45f else guideStroke,
                        pathEffect = if (eval.crossedVertical) null else dashPattern,
                    )
                }

                // Uniform circular trail dots following the Bezier tether toward the Munim Head.
                val dotFill = resolvedPalette.primary
                val dotRing = if (eval.crossed) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.35f)
                for (dot in trailDots) {
                    drawCircle(
                        color = dotFill,
                        radius = dotRadiusPx,
                        center = Offset(dot.x, dot.y),
                    )
                    drawCircle(
                        color = dotRing,
                        radius = dotRadiusPx,
                        center = Offset(dot.x, dot.y),
                        style = Stroke(width = if (eval.crossed) 1.dp.toPx() else 0.75.dp.toPx()),
                    )
                }
            }

            // Draggable Munim Head SVG puck following the thumb in 2D.
            val headAppear = ((eval.progress + 0.14f) / 0.34f).coerceIn(0.35f, 1f)
            val headGradient = Brush.linearGradient(listOf(resolvedPalette.primary, resolvedPalette.secondary))
            val headIconTint = resolvedPalette.iconTint
            val headBorderColor = if (eval.crossed) Color.White else Color.White.copy(alpha = 0.70f)
            val headScaleBoost = if (eval.crossed) 1.08f else 1f
            Box(
                Modifier
                    .offset {
                        IntOffset(
                            x = (currentHeadPoint.x - headHalfPx).roundToInt(),
                            y = (currentHeadPoint.y - headHalfPx).roundToInt(),
                        )
                    }
                    .size(headSizeDp)
                    .graphicsLayer {
                        val scale = (0.68f + 0.32f * headAppear) * headScaleBoost
                        scaleX = scale
                        scaleY = scale
                        alpha = headAppear
                    }
                    .clip(CircleShape)
                    .background(headGradient)
                    .border(if (eval.crossed) 2.dp else 1.5.dp, headBorderColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_munim_head),
                    contentDescription = "Munim AI",
                    tint = headIconTint,
                    modifier = Modifier.size(25.dp),
                )
            }

            // Progressive status instruction pill near top-center (away from thumb path).
            if (eval.hintStage > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = with(density) { (topInsetPx + 14.dp.toPx()).toDp() })
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (eval.crossed) colors.accent else scheme.surface.copy(alpha = 0.90f))
                        .border(1.dp, if (eval.crossed) colors.accent else scheme.outlineVariant, RoundedCornerShape(999.dp))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        pullHintText(eval.hintStage),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (eval.crossed) scheme.onPrimary else scheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}


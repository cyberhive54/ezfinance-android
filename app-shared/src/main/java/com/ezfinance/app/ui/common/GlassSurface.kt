package com.ezfinance.app.ui.common

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.GlassPrefs
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalGlassPrefs
import com.ezfinance.app.ui.theme.LocalIsDarkTheme
import com.ezfinance.app.ui.theme.LocalReduceTransparency
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.shapes.Capsule

/**
 * RuntimeShader / AGSL refraction requires Android 13 (API 33+).
 * Unified per-screen check so API 31–32 devices use a crisp translucent fallback
 * instead of silently losing glass styling (DESIGN-RULES §4, android-liquid-glass).
 */
fun isLiquidGlassShaderSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/**
 * Regular Liquid Glass surface for floating navigation chrome and controls ONLY
 * (never content cards or scrolling list rows).
 *
 * - Effect order is fixed: vibrancy → blur → lens (chromaticAberration off by default).
 * - Uniform [HighlightStyle.Plain] rim keeps 48dp header circles, the dock capsule,
 *   and the floating Left Sidebar visually consistent.
 * - Automatically steps down to Translucent on API 31–32 and Opaque under Reduce Transparency.
 */
@Composable
fun GlassSurface(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    glassPrefsOverride: GlassPrefs? = null,
    surfaceTintAlpha: Float? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val dark = LocalIsDarkTheme.current
    val glassPrefs = glassPrefsOverride ?: LocalGlassPrefs.current
    val glassSupported = remember { isLiquidGlassShaderSupported() }
    val rimWidth = (glassPrefs.rimDp * 0.5f).coerceAtLeast(1f).dp

    when {
        LocalReduceTransparency.current -> {
            Box(
                modifier
                    .clip(shape)
                    .background(scheme.surface, shape)
                    .border(1.dp, scheme.outlineVariant, shape),
                content = content,
            )
        }
        !glassSupported -> {
            val fallbackAlpha = surfaceTintAlpha ?: if (dark) 0.88f else 0.90f
            val rimColor = if (dark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.72f)
            Box(
                modifier
                    .clip(shape)
                    .background(scheme.surface.copy(alpha = fallbackAlpha), shape)
                    .border(1.dp, rimColor, shape),
                content = content,
            )
        }
        else -> {
            val tintScale = glassPrefs.tintPct / 100f
            val baseAlpha = surfaceTintAlpha ?: if (dark) 0.42f else 0.56f
            val effectiveTint = scheme.surface.copy(alpha = (baseAlpha * tintScale).coerceIn(0.18f, 0.88f))
            Box(
                modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    highlight = {
                        Highlight(
                            width = rimWidth,
                            alpha = if (dark) 0.75f else 0.95f,
                            style = HighlightStyle.Plain,
                        )
                    },
                    effects = {
                        vibrancy()
                        blur((10f * glassPrefs.blurPct / 100f).dp.toPx())
                        if (glassPrefs.refraction) {
                            lens(16f.dp.toPx(), 28f.dp.toPx())
                        }
                    },
                    onDrawSurface = { drawRect(effectiveTint) },
                ),
                content = content,
            )
        }
    }
}

/**
 * Active tab indicator inside a glass bar: a lit material chip (NO nested glass-on-glass).
 * Per DESIGN-RULES §4 and `android-liquid-glass` Iron Rule #3, never call `drawBackdrop`
 * inside another glass surface — render depth with top-bright → bottom-soft vertical light
 * and a specular gradient rim border instead.
 */
@Composable
fun GlassPuck(
    @Suppress("UNUSED_PARAMETER") backdrop: Backdrop,
    modifier: Modifier = Modifier,
    shape: Shape = Capsule(),
    borderEnabled: Boolean = true,
    borderWidthDp: Float = 0.9f,
    borderOpacityPct: Int = 85,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val dark = LocalIsDarkTheme.current
    val glassPrefs = LocalGlassPrefs.current
    val tintScale = (glassPrefs.tintPct / 100f).coerceIn(0.4f, 1f)
    val borderScale = (borderOpacityPct / 100f).coerceIn(0.15f, 1f)

    if (LocalReduceTransparency.current) {
        Box(
            modifier
                .clip(shape)
                .background(colors.accentSoft, shape)
                .then(
                    if (borderEnabled) Modifier.border(borderWidthDp.dp, scheme.outlineVariant.copy(alpha = borderScale), shape)
                    else Modifier,
                ),
            content = content,
        )
    } else {
        val fillBrush = if (dark) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.24f * tintScale),
                    colors.accent.copy(alpha = 0.14f * tintScale),
                    Color.White.copy(alpha = 0.06f * tintScale),
                ),
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.82f * tintScale),
                    colors.accentSoft.copy(alpha = 0.52f * tintScale),
                    Color.White.copy(alpha = 0.36f * tintScale),
                ),
            )
        }
        val borderBrush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = (if (dark) 0.56f else 0.92f) * borderScale),
                Color.White.copy(alpha = (if (dark) 0.08f else 0.18f) * borderScale),
            ),
        )
        Box(
            modifier
                .clip(shape)
                .background(fillBrush, shape)
                .then(
                    if (borderEnabled) Modifier.border(width = borderWidthDp.dp, brush = borderBrush, shape = shape)
                    else Modifier,
                ),
            content = content,
        )
    }
}

/**
 * Convenience host for one glass panel: the recorded ground and the glass are
 * siblings inside the same box. Callers with a page-wide backdrop should use
 * [GlassSurface] directly so every floating control samples the same source.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    ground: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
    },
    content: @Composable BoxScope.() -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    Box(modifier) {
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) { ground() }
        GlassSurface(backdrop = backdrop, modifier = Modifier.fillMaxSize(), shape = shape, content = content)
    }
}

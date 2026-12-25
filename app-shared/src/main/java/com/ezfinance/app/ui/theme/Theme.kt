package com.ezfinance.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * App-owned colors that have no Material role (DESIGN.md §2 semantic tokens).
 * Static is correct here: tokens change only on a theme switch and are read in
 * many places, so a switch invalidates the subtree once instead of subscribing
 * hundreds of readers.
 */
@Immutable
data class AppColors(
    val accent: Color,
    val accentStrong: Color,
    val accentSoft: Color,
    val glass: Color,
    val onGlass: Color,
    val chartSecondary: Color,
    val success: Color,
    val warning: Color,
    val destructive: Color,
    val shimmerBase: Color,
    val shimmerLine: Color,
)

val LocalAppColors = staticCompositionLocalOf { appColors(PaletteTokens.forestLight) }

/** Glass paint preferences (Settings → Glass). Paint only — never geometry (flat-twin rule). */
@Immutable
data class GlassPrefs(
    val refraction: Boolean = true,
    val blurPct: Int = 100,
    val rimDp: Float = 2f,
    val tintPct: Int = 100,
)

/** The shipped recipe (Phase 4): sheets/dialogs/popups are pinned to this, dock + header chrome follow user prefs. */
val StandardGlassPrefs = GlassPrefs()

fun ThemePreferences.toGlassPrefs(): GlassPrefs = GlassPrefs(
    refraction = glassRefraction,
    blurPct = glassBlurPct,
    rimDp = glassRimDp,
    tintPct = glassTintPct,
)

val LocalGlassPrefs = staticCompositionLocalOf { GlassPrefs() }

/** Sound & haptics master gates (Settings → Sound & Haptics). Off by default. */
val LocalHapticsEnabled = staticCompositionLocalOf { false }
val LocalSoundsEnabled = staticCompositionLocalOf { false }
val LocalSoundSuccessEnabled = staticCompositionLocalOf { false }
val LocalSoundErrorEnabled = staticCompositionLocalOf { false }
val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalIsAmoled = staticCompositionLocalOf { false }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalReduceTransparency = staticCompositionLocalOf { false }
val LocalDensityMode = staticCompositionLocalOf { DensityMode.COMFORTABLE }
val LocalMinimalMode = staticCompositionLocalOf { false }

/**
 * Spacing scale driven by [DensityMode] (DESIGN-RULES §2):
 * Comfortable = 8 / 16 / 24, Compact = 4 / 12 / 16.
 * Outer [pageMargin] (16.dp) and [minTouchTarget] (48.dp) remain immutable.
 */
@Immutable
data class AppSpacing(
    val pageMargin: androidx.compose.ui.unit.Dp = 16.dp,
    val minTouchTarget: androidx.compose.ui.unit.Dp = 48.dp,
    val inner: androidx.compose.ui.unit.Dp = 8.dp,
    val cardPad: androidx.compose.ui.unit.Dp = 16.dp,
    val sectionGap: androidx.compose.ui.unit.Dp = 24.dp,
)

fun spacingFor(mode: DensityMode): AppSpacing = when (mode) {
    DensityMode.COMFORTABLE -> AppSpacing(inner = 8.dp, cardPad = 16.dp, sectionGap = 24.dp)
    DensityMode.COMPACT -> AppSpacing(inner = 4.dp, cardPad = 12.dp, sectionGap = 16.dp)
}

val LocalAppSpacing = staticCompositionLocalOf { AppSpacing() }

private fun appColors(t: EZColors) = AppColors(
    accent = t.accent,
    accentStrong = t.accentStrong,
    accentSoft = t.accentSoft,
    glass = t.glass,
    onGlass = t.text,
    chartSecondary = t.chartSecondary ?: t.accent,
    success = t.success,
    warning = t.warning,
    destructive = t.destructive,
    shimmerBase = t.accentSoft,
    shimmerLine = t.border,
)

private fun scheme(t: EZColors, dark: Boolean): ColorScheme {
    val onAccent = t.onAccent
    return if (dark) {
        darkColorScheme(
            primary = t.accent,
            onPrimary = onAccent,
            primaryContainer = t.accentSoft,
            onPrimaryContainer = t.text,
            secondary = t.accent,
            onSecondary = onAccent,
            secondaryContainer = t.accentSoft,
            onSecondaryContainer = t.text,
            tertiary = t.chartSecondary ?: t.accent,
            onTertiary = onAccent,
            tertiaryContainer = t.accentSoft,
            onTertiaryContainer = t.text,
            error = t.destructive,
            onError = t.bg,
            errorContainer = t.accentSoft,
            onErrorContainer = t.text,
            background = t.bg,
            onBackground = t.text,
            surface = t.surface,
            onSurface = t.text,
            surfaceVariant = t.accentSoft,
            onSurfaceVariant = t.textMuted,
            outline = t.border,
            outlineVariant = t.border,
        )
    } else {
        lightColorScheme(
            primary = t.accent,
            onPrimary = onAccent,
            primaryContainer = t.accentSoft,
            onPrimaryContainer = t.text,
            secondary = t.accent,
            onSecondary = onAccent,
            secondaryContainer = t.accentSoft,
            onSecondaryContainer = t.text,
            tertiary = t.chartSecondary ?: t.accent,
            onTertiary = onAccent,
            tertiaryContainer = t.accentSoft,
            onTertiaryContainer = t.text,
            error = t.destructive,
            onError = Color.White,
            errorContainer = t.accentSoft,
            onErrorContainer = t.text,
            background = t.bg,
            onBackground = t.text,
            surface = t.surface,
            onSurface = t.text,
            surfaceVariant = t.accentSoft,
            onSurfaceVariant = t.textMuted,
            outline = t.border,
            outlineVariant = t.border,
        )
    }
}

/** Reduced-motion/transparency policy helpers; glass and springs read these, not the system directly. */
@Composable
fun effectiveGlass(glass: Color): Color =
    if (LocalReduceTransparency.current) glass.copy(alpha = 1f) else glass

@Composable
fun effectiveDuration(millis: Int): Int = if (LocalReduceMotion.current) 0 else millis

/** Locked radius scale: shell 14, cards 12, controls 8, small 4. */
val EZFinanceShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(14.dp),
)

@Composable
fun EZFinanceTheme(
    preferences: ThemePreferences,
    content: @Composable () -> Unit,
) {
    val dark = resolveDark(preferences.mode, isSystemInDarkTheme())
    val tokens = PaletteTokens.get(preferences.palette, dark, dark && preferences.amoled)
    val densityMode = parseDensityMode(preferences.densityMode)
    // Keep system status/navigation bar icons legible against the app's resolved
    // theme (not the OS night mode): dark icons on light surfaces, light on dark.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(
        LocalAppColors provides appColors(tokens),
        LocalIsDarkTheme provides dark,
        LocalIsAmoled provides (dark && preferences.amoled),
        LocalReduceMotion provides preferences.reduceMotion,
        LocalReduceTransparency provides preferences.reduceTransparency,
        LocalHapticsEnabled provides preferences.hapticsEnabled,
        LocalSoundsEnabled provides preferences.soundsEnabled,
        LocalSoundSuccessEnabled provides preferences.soundSuccessEnabled,
        LocalSoundErrorEnabled provides preferences.soundErrorEnabled,
        LocalGlassPrefs provides preferences.toGlassPrefs(),
        LocalDensityMode provides densityMode,
        LocalMinimalMode provides preferences.minimalMode,
        LocalAppSpacing provides spacingFor(densityMode),
    ) {
        MaterialTheme(
            colorScheme = scheme(tokens, dark),
            typography = EZFinanceTypography,
            shapes = EZFinanceShapes,
        ) {
            // Material 3 1.5 does not publish a theme-wide content color; without
            // this, any Text without an explicit color inherits near-black on a
            // dark surface (the brand bar was the visible symptom).
            CompositionLocalProvider(LocalContentColor provides tokens.text) {
                content()
            }
        }
    }
}

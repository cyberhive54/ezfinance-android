package com.ezfinance.app.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalIsDarkTheme

/**
 * Sheet surface matching the prototype `--sheet` token: surface mixed with accent-soft
 * (12% light / 16% dark), avoiding Material3's default lavender surfaceContainer tint.
 */
@Composable
fun ezSheetContainerColor(): Color {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    return lerp(
        scheme.surface,
        colors.accentSoft,
        if (LocalIsDarkTheme.current) 0.16f else 0.12f,
    )
}

package com.ezfinance.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeAccessFallbackTest {

    private val customized = ThemePreferences(
        palette = Palette.AURORA,
        mode = ThemeMode.DARK,
        amoled = true,
        glassRefraction = false,
        glassBlurPct = 42,
        glassRimDp = 0.5f,
        glassTintPct = 55,
        dockMaterial = DockMaterial.OPAQUE.name,
        dockShape = DockShape.SQUIRCLE.name,
        puckStyle = PuckStyle.SOLID_ACCENT.name,
        dockBorderEnabled = false,
        dockBorderWidthDp = 3f,
        dockBorderOpacityPct = 30,
        puckBorderEnabled = false,
        puckBorderWidthDp = 2.5f,
        puckBorderOpacityPct = 45,
    )

    @Test
    fun proKeepsStoredPreferencesUntouched() {
        val effective = customized.forAccess(isPro = true)
        assertSame(customized, effective)
    }
    @Test
    fun freeAndLapseRenderForestWhileKeepingDockAndGlassPreferences() {
        val effective = customized.forAccess(isPro = false)
        assertEquals(Palette.FOREST, effective.palette)
        // Dock & Glass is free on every plan; saved dock preferences stay active.
        assertEquals(customized.dockMaterial, effective.dockMaterial)
        assertEquals(customized.dockShape, effective.dockShape)
        assertEquals(customized.puckStyle, effective.puckStyle)
        assertEquals(customized.glassRefraction, effective.glassRefraction)
        assertEquals(customized.glassBlurPct, effective.glassBlurPct)
        assertEquals(customized.glassRimDp, effective.glassRimDp)
        assertEquals(customized.glassTintPct, effective.glassTintPct)
        assertEquals(customized.dockBorderEnabled, effective.dockBorderEnabled)
        assertEquals(customized.puckBorderEnabled, effective.puckBorderEnabled)
        assertEquals(ThemeMode.DARK, effective.mode)
        assertTrue(effective.amoled)
        assertEquals(Palette.AURORA, customized.palette)
        assertEquals(Palette.AURORA, customized.forAccess(isPro = true).palette)
    }
    @Test
    fun freeForestStaysForest() {
        val forest = ThemePreferences(palette = Palette.FOREST)
        assertEquals(Palette.FOREST, forest.forAccess(isPro = false).palette)
    }
}

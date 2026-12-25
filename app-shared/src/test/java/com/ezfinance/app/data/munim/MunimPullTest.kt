package com.ezfinance.app.data.munim

import androidx.compose.ui.graphics.Color
import com.ezfinance.app.ui.navigation.resolveMunimEdgePalette
import com.ezfinance.app.ui.theme.AppColors
import com.ezfinance.app.ui.theme.MunimEdgeColorPreset
import com.ezfinance.app.ui.theme.PaletteTokens
import com.ezfinance.app.ui.theme.clampMunimOpacityPct
import com.ezfinance.app.ui.theme.clampMunimYFraction
import com.ezfinance.app.ui.theme.parseMunimEdgeColor
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MunimPullTest {

    @Test
    fun `progress reaches one at halfway and clamps beyond`() {
        assertEquals(0f, pullProgress(0f, 360f), 0.001f)
        assertEquals(0.5f, pullProgress(90f, 360f), 0.001f)
        assertEquals(1f, pullProgress(180f, 360f), 0.001f)
        assertEquals(1f, pullProgress(400f, 360f), 0.001f)
        assertEquals(0f, pullProgress(10f, 0f), 0.001f)
    }

    @Test
    fun `crossing halfway requires at least half the screen width`() {
        assertFalse(pullCrossedHalfway(179f, 360f))
        assertTrue(pullCrossedHalfway(180f, 360f))
        assertTrue(pullCrossedHalfway(300f, 360f))
    }

    @Test
    fun `thickness grows from setting to the 12dp cap at halfway`() {
        assertEquals(4f, stretchThicknessDp(4f, 0f), 0.001f)
        assertEquals(8f, stretchThicknessDp(4f, 0.5f), 0.001f)
        assertEquals(12f, stretchThicknessDp(4f, 1f), 0.001f)
        assertEquals(12f, stretchThicknessDp(4f, 2f), 0.001f)
        assertEquals(10f, stretchThicknessDp(10f, 0f), 0.001f)
        assertEquals(12f, stretchThicknessDp(10f, 1f), 0.001f)
    }

    @Test
    fun `hint stages progress from pull to halfway to release`() {
        assertEquals(0, pullHintStage(0f, 360f))
        assertEquals(1, pullHintStage(10f, 360f))
        assertEquals(2, pullHintStage(90f, 360f))
        assertEquals(3, pullHintStage(180f, 360f))
        assertEquals("Release to open Munim", pullHintText(3))
    }

    @Test
    fun `computeMunimEdgeBoundsPx spans accurately from top to bottom inset`() {
        val topBounds = computeMunimEdgeBoundsPx(
            containerHeightPx = 1000f,
            topInsetPx = 100f,
            bottomInsetPx = 100f,
            edgeHeightPx = 200f,
            yFraction = 0f,
        )
        assertEquals(100, topBounds.topPx)
        assertEquals(300, topBounds.bottomPx)

        val midBounds = computeMunimEdgeBoundsPx(
            containerHeightPx = 1000f,
            topInsetPx = 100f,
            bottomInsetPx = 100f,
            edgeHeightPx = 200f,
            yFraction = 0.5f,
        )
        assertEquals(400, midBounds.topPx)
        assertEquals(600, midBounds.bottomPx)

        val bottomBounds = computeMunimEdgeBoundsPx(
            containerHeightPx = 1000f,
            topInsetPx = 100f,
            bottomInsetPx = 100f,
            edgeHeightPx = 200f,
            yFraction = 1f,
        )
        assertEquals(700, bottomBounds.topPx)
        assertEquals(900, bottomBounds.bottomPx)
    }

    @Test
    fun `2D pull activates when crossing 50 percent horizontally from either edge`() {
        val leftEvalNotCrossed = evaluateMunim2DPull(
            anchor = MunimPoint(0f, 750f),
            head = MunimPoint(450f, 740f),
            isLeftEdge = true,
            screenWidthPx = 1000f,
            safeTopPx = 100f,
            safeBottomPx = 900f,
            isDragging = true,
        )
        assertFalse(leftEvalNotCrossed.crossed)

        val leftEvalCrossed = evaluateMunim2DPull(
            anchor = MunimPoint(0f, 750f),
            head = MunimPoint(500f, 740f),
            isLeftEdge = true,
            screenWidthPx = 1000f,
            safeTopPx = 100f,
            safeBottomPx = 900f,
            isDragging = true,
        )
        assertTrue(leftEvalCrossed.crossedHorizontal)
        assertTrue(leftEvalCrossed.crossed)

        val rightEvalCrossed = evaluateMunim2DPull(
            anchor = MunimPoint(1000f, 750f),
            head = MunimPoint(480f, 740f),
            isLeftEdge = false,
            screenWidthPx = 1000f,
            safeTopPx = 100f,
            safeBottomPx = 900f,
            isDragging = true,
        )
        assertTrue(rightEvalCrossed.crossedHorizontal)
        assertTrue(rightEvalCrossed.crossed)
    }

    @Test
    fun `2D pull activates when dragged up or down across 50 percent vertical threshold`() {
        // Lower edge handle (anchorY = 780 in 100..900 -> 50% vertical center is 500)
        val upShort = evaluateMunim2DPull(
            anchor = MunimPoint(1000f, 780f),
            head = MunimPoint(960f, 540f),
            isLeftEdge = false,
            screenWidthPx = 1000f,
            safeTopPx = 100f,
            safeBottomPx = 900f,
            isDragging = true,
        )
        assertFalse(upShort.crossed)
        assertNotNull(upShort.activeVerticalThresholdY)
        assertEquals(500f, upShort.activeVerticalThresholdY!!, 0.5f)

        val upCrossed = evaluateMunim2DPull(
            anchor = MunimPoint(1000f, 780f),
            head = MunimPoint(960f, 495f),
            isLeftEdge = false,
            screenWidthPx = 1000f,
            safeTopPx = 100f,
            safeBottomPx = 900f,
            isDragging = true,
        )
        assertTrue(upCrossed.crossedVertical)
        assertTrue(upCrossed.crossed)

        // Upper edge handle (anchorY = 200 in 100..900) dragged down past 50% center (500)
        val downCrossed = evaluateMunim2DPull(
            anchor = MunimPoint(0f, 200f),
            head = MunimPoint(30f, 510f),
            isLeftEdge = true,
            screenWidthPx = 1000f,
            safeTopPx = 100f,
            safeBottomPx = 900f,
            isDragging = true,
        )
        assertTrue(downCrossed.crossedVertical)
        assertTrue(downCrossed.crossed)
    }

    @Test
    fun `sampleUniformBezierDots maintains consistent spacing across curved diagonal paths`() {
        val anchor = MunimPoint(0f, 800f)
        val head = MunimPoint(350f, 300f)
        val control = computeMunimTetherControl(anchor, head, isLeftEdge = true, minArchPx = 60f)
        val dots = sampleUniformBezierDots(
            start = anchor,
            control = control,
            end = head,
            spacingPx = 30f,
            startMarginPx = 18f,
            endMarginPx = 28f,
        )
        assertTrue(dots.size >= 8)
        for (i in 1 until dots.size) {
            val d = hypot(dots[i].x - dots[i - 1].x, dots[i].y - dots[i - 1].y)
            // Adjacent chord lengths stay uniform within tight curvature tolerance.
            assertTrue("Expected spacing near 30px, got $d", d in 25f..31f)
        }
    }

    @Test
    fun `edge opacity enforces safe minimum and color presets parse safely`() {
        assertEquals(25, clampMunimOpacityPct(0))
        assertEquals(25, clampMunimOpacityPct(10))
        assertEquals(100, clampMunimOpacityPct(140))
        assertEquals(0f, clampMunimYFraction(-0.5f), 0.001f)
        assertEquals(1f, clampMunimYFraction(1.4f), 0.001f)
        assertEquals(MunimEdgeColorPreset.GREY_CHARCOAL, parseMunimEdgeColor("GREY_CHARCOAL"))
        assertEquals(MunimEdgeColorPreset.THEME, parseMunimEdgeColor("UNKNOWN"))
    }

    @Test
    fun `resolveMunimEdgePalette distinguishes theme and all four grey shades`() {
        val t = PaletteTokens.forestLight
        val colors = AppColors(
            accent = t.accent,
            accentStrong = t.accentStrong,
            accentSoft = t.accentSoft,
            glass = t.glass,
            onGlass = t.text,
            chartSecondary = t.accentStrong,
            success = t.success,
            warning = t.warning,
            destructive = t.destructive,
            shimmerBase = t.border,
            shimmerLine = t.surface,
        )
        val palettes = MunimEdgeColorPreset.entries.associateWith { preset ->
            resolveMunimEdgePalette(preset, colors, Color.White)
        }
        assertEquals(colors.accentStrong, palettes[MunimEdgeColorPreset.THEME]?.primary)
        assertEquals(5, palettes.values.map { it.primary }.toSet().size)
        assertNotEquals(
            palettes[MunimEdgeColorPreset.GREY_LIGHT]?.iconTint,
            palettes[MunimEdgeColorPreset.GREY_CHARCOAL]?.iconTint,
        )
    }
}

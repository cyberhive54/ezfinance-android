package com.ezfinance.app.data.munim

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pure Munim edge-pull & positioning math (JVM-testable):
 * - 1D legacy helpers kept for backwards compatibility
 * - Shared vertical edge bounds for Compose rendering + Android system gesture exclusion
 * - 2D thumb-following activation checks (50% horizontal OR 50% vertical top/bottom crossing)
 * - Uniform-arc-length quadratic Bezier dot trail sampling
 */

/** 0 at the edge, 1 at (or past) the halfway line of the screen. */
fun pullProgress(distancePx: Float, screenWidthPx: Float): Float {
    if (screenWidthPx <= 0f) return 0f
    return (distancePx / (screenWidthPx / 2f)).coerceIn(0f, 1f)
}

fun pullCrossedHalfway(distancePx: Float, screenWidthPx: Float): Boolean =
    screenWidthPx > 0f && distancePx >= screenWidthPx / 2f

/** Dotted stretch thickness: starts at the setting, grows to the 12dp cap at halfway. */
fun stretchThicknessDp(settingThicknessDp: Float, progress: Float): Float {
    val start = settingThicknessDp.coerceIn(2f, 10f)
    val max = maxOf(12f, start)
    return start + (max - start) * progress.coerceIn(0f, 1f)
}

/** 0 idle, 1 pull started, 2 pulling toward halfway, 3 crossed (release to open). */
fun pullHintStage(distancePx: Float, screenWidthPx: Float): Int {
    if (distancePx <= 0f) return 0
    return when {
        pullCrossedHalfway(distancePx, screenWidthPx) -> 3
        pullProgress(distancePx, screenWidthPx) < 0.12f -> 1
        else -> 2
    }
}

fun pullHintText(stage: Int): String = when (stage) {
    1 -> "Pull to open Munim"
    2 -> "Pull halfway to open…"
    3 -> "Release to open Munim"
    else -> ""
}

data class MunimPoint(val x: Float, val y: Float)

data class MunimEdgeBoundsPx(
    val topPx: Int,
    val bottomPx: Int,
) {
    val heightPx: Int get() = (bottomPx - topPx).coerceAtLeast(0)
    val centerYPx: Float get() = (topPx + bottomPx) / 2f
}

/**
 * Shared pure edge rectangle bounds used by BOTH [com.ezfinance.app.MainActivity]
 * system gesture exclusion and [com.ezfinance.app.ui.navigation.MunimEdgeLayer]
 * so the rendered edge handle and OS back-gesture blocked region match pixel-for-pixel.
 */
fun computeMunimEdgeBoundsPx(
    containerHeightPx: Float,
    topInsetPx: Float,
    bottomInsetPx: Float,
    edgeHeightPx: Float,
    yFraction: Float,
): MunimEdgeBoundsPx {
    if (containerHeightPx <= 0f) return MunimEdgeBoundsPx(0, 0)
    val safeTop = topInsetPx.coerceIn(0f, containerHeightPx)
    val safeBottom = (containerHeightPx - bottomInsetPx.coerceAtLeast(0f))
        .coerceAtLeast(safeTop + 1f)
    val actualHeight = edgeHeightPx.coerceIn(1f, safeBottom - safeTop)
    val span = (safeBottom - safeTop - actualHeight).coerceAtLeast(0f)
    val fraction = yFraction.coerceIn(0f, 1f)
    val top = safeTop + span * fraction
    val bottom = (top + actualHeight).coerceAtMost(safeBottom)
    return MunimEdgeBoundsPx(
        topPx = top.toInt(),
        bottomPx = bottom.toInt(),
    )
}

data class Munim2DPullEvaluation(
    val progress: Float,
    val horizontalProgress: Float,
    val verticalProgress: Float,
    val crossedHorizontal: Boolean,
    val crossedVertical: Boolean,
    val verticalDirection: Int, // -1 = up, 0 = neutral, +1 = down
    val horizontalThresholdX: Float,
    val activeVerticalThresholdY: Float?,
    val hintStage: Int,
) {
    val crossed: Boolean get() = crossedHorizontal || crossedVertical
}

/**
 * Evaluates a free 2D drag from [anchor] to [head].
 * Summoning Munim activates when crossing EITHER:
 * - 50% of screen width inward from the originating edge, OR
 * - 50% vertical threshold from top/bottom (toward center when coming from an outer half,
 *   or 50% of remaining span to that edge if the handle already sits past center).
 */
fun evaluateMunim2DPull(
    anchor: MunimPoint,
    head: MunimPoint,
    isLeftEdge: Boolean,
    screenWidthPx: Float,
    safeTopPx: Float,
    safeBottomPx: Float,
    isDragging: Boolean,
    touchSlopPx: Float = 0f,
): Munim2DPullEvaluation {
    if (!isDragging || screenWidthPx <= 0f || safeBottomPx <= safeTopPx) {
        return Munim2DPullEvaluation(
            progress = 0f,
            horizontalProgress = 0f,
            verticalProgress = 0f,
            crossedHorizontal = false,
            crossedVertical = false,
            verticalDirection = 0,
            horizontalThresholdX = screenWidthPx * 0.5f,
            activeVerticalThresholdY = null,
            hintStage = 0,
        )
    }

    val inwardX = if (isLeftEdge) (head.x - anchor.x) else (anchor.x - head.x)
    val horizHalf = (screenWidthPx * 0.5f).coerceAtLeast(1f)
    val horizontalProgress = (inwardX / horizHalf).coerceIn(0f, 1f)
    val crossedHorizontal = inwardX >= horizHalf

    val usableHeight = (safeBottomPx - safeTopPx).coerceAtLeast(1f)
    val midY = safeTopPx + usableHeight * 0.5f
    val dy = head.y - anchor.y
    val verticalDirection = when {
        dy < -maxOf(touchSlopPx, 4f) -> -1
        dy > maxOf(touchSlopPx, 4f) -> 1
        else -> 0
    }

    val minVerticalTravel = maxOf(touchSlopPx * 2f, usableHeight * 0.10f)
    val activeVerticalThresholdY = when (verticalDirection) {
        -1 -> if (anchor.y >= safeTopPx + usableHeight * 0.60f) midY else safeTopPx + (anchor.y - safeTopPx) * 0.5f
        1 -> if (anchor.y <= safeTopPx + usableHeight * 0.40f) midY else safeBottomPx - (safeBottomPx - anchor.y) * 0.5f
        else -> null
    }

    val (verticalProgress, crossedVertical) = when (verticalDirection) {
        -1 -> {
            val target = activeVerticalThresholdY ?: midY
            val requiredDist = (anchor.y - target).coerceAtLeast(minVerticalTravel)
            val traveled = (anchor.y - head.y).coerceAtLeast(0f)
            val prog = (traveled / requiredDist).coerceIn(0f, 1f)
            val crossed = traveled >= requiredDist && head.y <= target
            prog to crossed
        }
        1 -> {
            val target = activeVerticalThresholdY ?: midY
            val requiredDist = (target - anchor.y).coerceAtLeast(minVerticalTravel)
            val traveled = (head.y - anchor.y).coerceAtLeast(0f)
            val prog = (traveled / requiredDist).coerceIn(0f, 1f)
            val crossed = traveled >= requiredDist && head.y >= target
            prog to crossed
        }
        else -> 0f to false
    }

    val totalDist = hypot(inwardX.coerceAtLeast(0f), abs(dy))
    val combinedProgress = maxOf(horizontalProgress, verticalProgress)
    val stage = when {
        totalDist <= 0.5f -> 0
        crossedHorizontal || crossedVertical -> 3
        combinedProgress < 0.14f -> 1
        else -> 2
    }

    return Munim2DPullEvaluation(
        progress = combinedProgress,
        horizontalProgress = horizontalProgress,
        verticalProgress = verticalProgress,
        crossedHorizontal = crossedHorizontal,
        crossedVertical = crossedVertical,
        verticalDirection = verticalDirection,
        horizontalThresholdX = horizHalf,
        activeVerticalThresholdY = activeVerticalThresholdY,
        hintStage = stage,
    )
}

/** Fixed dot radius (dp) so all trailing dots stay uniform regardless of direction or stretch length. */
fun uniformMunimDotRadiusDp(settingThicknessDp: Float): Float =
    (settingThicknessDp * 0.45f + 1.4f).coerceIn(2.6f, 4.4f)

/** Compute organic control point perpendicular from screen edge so curve smoothly bends toward thumb. */
fun computeMunimTetherControl(
    anchor: MunimPoint,
    head: MunimPoint,
    isLeftEdge: Boolean,
    minArchPx: Float,
): MunimPoint {
    val inwardSign = if (isLeftEdge) 1f else -1f
    val inwardDx = (head.x - anchor.x) * inwardSign
    val dy = head.y - anchor.y
    val controlInward = maxOf(inwardDx * 0.48f, minOf(minArchPx, abs(dy) * 0.28f))
    return MunimPoint(
        x = anchor.x + inwardSign * controlInward,
        y = anchor.y,
    )
}

/**
 * Samples evenly spaced points by cumulative arc-length along a quadratic Bezier curve
 * from [start] through [control] to [end], keeping every dot uniformly spaced in all directions.
 */
fun sampleUniformBezierDots(
    start: MunimPoint,
    control: MunimPoint,
    end: MunimPoint,
    spacingPx: Float,
    startMarginPx: Float = spacingPx * 0.55f,
    endMarginPx: Float = spacingPx * 0.85f,
    segments: Int = 56,
): List<MunimPoint> {
    if (spacingPx <= 0f || segments < 2) return emptyList()
    val pts = ArrayList<MunimPoint>(segments + 1)
    val cumLen = FloatArray(segments + 1)
    for (i in 0..segments) {
        val t = i.toFloat() / segments
        val u = 1f - t
        val x = u * u * start.x + 2f * u * t * control.x + t * t * end.x
        val y = u * u * start.y + 2f * u * t * control.y + t * t * end.y
        val p = MunimPoint(x, y)
        pts.add(p)
        if (i > 0) {
            val prev = pts[i - 1]
            cumLen[i] = cumLen[i - 1] + hypot(p.x - prev.x, p.y - prev.y)
        }
    }
    val totalLen = cumLen[segments]
    val usableEnd = totalLen - endMarginPx
    if (usableEnd < startMarginPx) return emptyList()

    val dots = mutableListOf<MunimPoint>()
    var s = startMarginPx
    var segIdx = 1
    while (s <= usableEnd + 0.01f) {
        while (segIdx < segments && cumLen[segIdx] < s) {
            segIdx++
        }
        val prevLen = cumLen[segIdx - 1]
        val segLen = (cumLen[segIdx] - prevLen).coerceAtLeast(0.0001f)
        val frac = ((s - prevLen) / segLen).coerceIn(0f, 1f)
        val a = pts[segIdx - 1]
        val b = pts[segIdx]
        dots.add(MunimPoint(a.x + (b.x - a.x) * frac, a.y + (b.y - a.y) * frac))
        s += spacingPx
    }
    return dots
}

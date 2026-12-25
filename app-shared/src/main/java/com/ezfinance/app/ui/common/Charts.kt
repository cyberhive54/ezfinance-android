package com.ezfinance.app.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalReduceMotion

/** Chart data contracts — plain values so all transformations are JVM-testable. */

data class ChartPoint(val label: String, val value: Double)
data class TrendPoint(val label: String, val income: Double, val expenses: Double)
data class ChartBucket(val label: String, val points: List<ChartPoint>)

/** A change against an empty or tiny baseline is absent, not infinite or +100%. */
fun percentDelta(now: Double, before: Double?): Int? {
    if (before == null || before < 1.0) return null
    val raw = ((now - before) * 100.0) / before
    if (raw.isNaN() || raw.isInfinite()) return null
    val rounded = kotlin.math.round(raw).toInt()
    return if (rounded == 0 && raw < 0) -1 else rounded
}

/** Equal-width buckets, newest first; the remainder is deliberately outside the chart. */
fun equalBuckets(points: List<ChartPoint>, size: Int, maxBuckets: Int): List<ChartBucket> {
    require(size > 0) { "bucket size must be positive" }
    require(maxBuckets > 0) { "bucket count must be positive" }
    return points.take(size * maxBuckets).chunked(size).map { chunk ->
        ChartBucket("${chunk.last().label} – ${chunk.first().label}", chunk)
    }
}

/** Coverage is always reachable, including the zero case, and never truncates to a false 0%. */
fun coverageLabel(classified: Int, total: Int): String? {
    if (total <= 0) return null
    val percent = kotlin.math.round(classified.toDouble() * 100.0 / total).toInt()
    return when {
        classified == 0 -> "0% classified"
        percent == 0 -> "<1% classified"
        else -> "$percent% classified"
    }
}

private const val MAX_ARC_SWEEP = 0.92f
private const val RING_CAPACITY = 3

@Composable
private fun seriesColors(): List<Color> {
    val colors = LocalAppColors.current
    return listOf(
        colors.accent,
        colors.chartSecondary,
        colors.warning,
        MaterialTheme.colorScheme.tertiary,
    ).distinct()
}

@Composable
private fun chartTrack(): Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)

@Composable
private fun rememberChartReveal(key: Any?): Animatable<Float, AnimationVector1D> {
    val reduceMotion = LocalReduceMotion.current
    val progress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(key, reduceMotion) {
        if (reduceMotion) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    return progress
}

@Composable
fun TrendBars(points: List<TrendPoint>, modifier: Modifier = Modifier) {
    val colors = seriesColors()
    val incomeColor = LocalAppColors.current.success
    val expenseColor = if (colors.size > 1) colors[1] else colors[0]
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val maxValue = (points.maxOfOrNull { maxOf(it.income, it.expenses) } ?: 0.0).coerceAtLeast(1.0).toFloat()
    val reveal = rememberChartReveal(points)

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(Modifier.fillMaxWidth().height(164.dp).padding(horizontal = 4.dp)) {
            val progress = reveal.value
            val slot = size.width / points.size.coerceAtLeast(1)
            val barWidth = (slot * 0.26f).coerceIn(4f, 18.dp.toPx())
            val radius = CornerRadius(5.dp.toPx())
            val chartTop = size.height * 0.1f
            val chartH = size.height * 0.86f

            // Subtle Apple Stocks horizontal baseline guides
            listOf(0f, 0.5f, 1f).forEach { ratio ->
                val y = chartTop + chartH * ratio
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 0.8.dp.toPx(),
                )
            }

            points.forEachIndexed { index, point ->
                val x = index * slot + slot / 2f - barWidth - 1.5.dp.toPx()
                val incomeHeight = ((point.income.toFloat() / maxValue) * chartH).coerceAtLeast(if (point.income > 0) 4.dp.toPx() else 0f) * progress
                val expenseHeight = ((point.expenses.toFloat() / maxValue) * chartH).coerceAtLeast(if (point.expenses > 0) 4.dp.toPx() else 0f) * progress
                val bottom = chartTop + chartH
                if (incomeHeight > 0f) {
                    drawRoundRect(
                        color = incomeColor,
                        topLeft = Offset(x, bottom - incomeHeight),
                        size = Size(barWidth, incomeHeight),
                        cornerRadius = radius,
                    )
                }
                if (expenseHeight > 0f) {
                    drawRoundRect(
                        color = expenseColor,
                        topLeft = Offset(x + barWidth + 3.dp.toPx(), bottom - expenseHeight),
                        size = Size(barWidth, expenseHeight),
                        cornerRadius = radius,
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot(label = "Income", color = incomeColor)
            LegendDot(label = "Expenses", color = expenseColor)
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun CategoryDonut(points: List<ChartPoint>, modifier: Modifier = Modifier) {
    val colors = seriesColors()
    val total = points.sumOf { it.value }
    val track = chartTrack()
    val prefs = LocalFormatPreferences.current
    val reveal = rememberChartReveal(points)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(184.dp)) {
                val progress = reveal.value
                val diameter = minOf(size.width, size.height) * 0.88f
                val stroke = diameter * 0.11f
                val topLeft = Offset(center.x - diameter / 2f, center.y - diameter / 2f)
                val arcSize = Size(diameter, diameter)
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                var start = -90f
                points.forEachIndexed { index, point ->
                    val sweep = if (total > 0) 360f * MAX_ARC_SWEEP * (point.value / total).toFloat() else 0f
                    val drawnStart = -90f + (start + 90f) * progress
                    if (sweep > 1f) {
                        drawArc(
                            color = colors[index % colors.size],
                            startAngle = drawnStart,
                            sweepAngle = (sweep - 2.5f).coerceAtLeast(1f) * progress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(stroke, cap = StrokeCap.Round),
                        )
                    }
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Total",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    formatAmount(total, prefs),
                    style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            points.take(5).forEachIndexed { index, pt ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(colors[index % colors.size]))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        pt.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        formatAmount(pt.value, prefs),
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** For counts that do not sum to a whole: Apple Fitness-style rounded concentric rings. */
@Composable
fun ConcentricRings(rows: List<ChartPoint>, modifier: Modifier = Modifier) {
    val colors = seriesColors()
    val track = chartTrack()
    val maxValue = rows.maxOf { it.value }.coerceAtLeast(1.0)
    val ordered = rows.sortedByDescending { it.value }
    val reveal = rememberChartReveal(rows)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(Modifier.fillMaxWidth().height(180.dp)) {
            val progress = reveal.value
            val minDimension = minOf(size.width, size.height)
            val stroke = minDimension * 0.09f
            ordered.take(RING_CAPACITY).forEachIndexed { index, row ->
                val radius = minDimension / 2f - stroke / 2f - index * stroke * 1.55f
                if (radius <= 0f) return@forEachIndexed
                val topLeft = Offset(center.x - radius, center.y - radius)
                val arcSize = Size(radius * 2f, radius * 2f)
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                drawArc(
                    color = colors[index % colors.size],
                    startAngle = -90f,
                    sweepAngle = (360f * MAX_ARC_SWEEP * (row.value / maxValue).toFloat()).coerceAtLeast(8f) * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ordered.take(RING_CAPACITY).forEachIndexed { index, row ->
                LegendDot(label = row.label, color = colors[index % colors.size])
            }
            if (ordered.size > RING_CAPACITY) {
                Text(
                    "+${ordered.size - RING_CAPACITY} more",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Account breakdown: Apple-style pill bars with inline tabular readouts. */
@Composable
fun HorizontalBars(points: List<ChartPoint>, modifier: Modifier = Modifier) {
    val colors = seriesColors()
    val barColor = colors.first()
    val max = (points.maxOfOrNull { kotlin.math.abs(it.value) } ?: 0.0).coerceAtLeast(1.0)
    val prefs = LocalFormatPreferences.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        points.forEach { point ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        point.label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        formatAmount(point.value, prefs),
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                AppleProgressBar(
                    fraction = (kotlin.math.abs(point.value) / max).toFloat(),
                    color = if (point.value < 0) LocalAppColors.current.destructive else barColor,
                    height = 8.dp,
                )
            }
        }
    }
}

@Composable
fun ChartTable(points: List<ChartPoint>, modifier: Modifier = Modifier) {
    val prefs = LocalFormatPreferences.current
    Column(modifier.fillMaxWidth()) {
        points.forEachIndexed { index, point ->
            if (index > 0) {
                AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    point.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    formatAmount(point.value, prefs),
                    style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** Apple Health-style chart container with optional coverage disclosure and segmented Chart/Table switch. */
@Composable
fun ChartCard(
    modifier: Modifier = Modifier,
    title: String,
    points: List<ChartPoint>,
    coverage: String? = null,
    chart: @Composable () -> Unit,
) {
    var showTable by remember { mutableStateOf(false) }
    AppleGroupedCard(modifier) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                coverage?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            GlassPill(
                text = if (showTable) "Chart" else "Table",
                selected = showTable,
                onClick = { showTable = !showTable },
            )
        }
        Spacer(Modifier.height(12.dp))
        val reduceMotion = LocalReduceMotion.current
        AnimatedContent(
            targetState = showTable,
            transitionSpec = {
                fadeIn(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 180)) togetherWith
                    fadeOut(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 120))
            },
            label = "chart-table-toggle",
        ) { tableMode ->
            if (tableMode) ChartTable(points) else chart()
        }
    }
}

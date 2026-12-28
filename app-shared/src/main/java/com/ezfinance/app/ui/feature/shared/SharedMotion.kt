package com.ezfinance.app.ui.feature.shared

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.sync.GroupSyncStatus
import com.ezfinance.app.data.sync.NostrCrypto
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.ui.common.keyboardFocusRing
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalHapticsEnabled
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.kyant.shapes.Capsule
import kotlin.math.abs

/**
 * Apple fluid-interface motion primitives:
 * - Critically damped (`1.0f`) default springs for settled transitions.
 * - Under-damped (`0.8f`) springs reserved strictly for momentum/snapping feedback.
 * - Always respects [LocalReduceMotion] and [LocalHapticsEnabled].
 */
fun <T> appleSpringDamped(reduceMotion: Boolean) = if (reduceMotion) {
    tween<T>(durationMillis = 0)
} else {
    spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
}

fun <T> appleSpringMomentum(reduceMotion: Boolean) = if (reduceMotion) {
    tween<T>(durationMillis = 0)
} else {
    spring<T>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
}

/** Tactile touch-down scale & optional haptic click following Apple Fluid Interfaces. */
@Composable
fun Modifier.applePressClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val reduceMotion = LocalReduceMotion.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) pressedScale else 1f,
        animationSpec = appleSpringDamped(reduceMotion),
        label = "apple_press_scale",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .keyboardFocusRing(focused)
        .clickable(
            enabled = enabled,
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onClick = {
                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        )
}

/** Compact sync status pill showing Live E2EE / Drive / Offline / Syncing / Queued. */
@Composable
fun SyncStatusBadge(
    status: GroupSyncStatus,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val (dotColor, bgColor, label) = when (status) {
        is GroupSyncStatus.Live -> Triple(
            colors.success,
            colors.success.copy(alpha = 0.14f),
            "Online",
        )
        GroupSyncStatus.Connecting -> Triple(
            colors.warning,
            colors.warning.copy(alpha = 0.14f),
            "Connecting",
        )
        is GroupSyncStatus.Syncing -> Triple(
            colors.accent,
            colors.accentSoft,
            if (status.pendingOps > 0) "Syncing ${status.pendingOps}" else "Syncing…",
        )
        is GroupSyncStatus.OfflineQueued -> Triple(
            colors.warning,
            colors.warning.copy(alpha = 0.14f),
            "Queued ${status.pendingOps}",
        )
        GroupSyncStatus.OfflineOnly -> Triple(
            scheme.onSurfaceVariant,
            scheme.surfaceVariant.copy(alpha = 0.7f),
            "Offline",
        )
        is GroupSyncStatus.Error -> Triple(
            colors.destructive,
            colors.destructive.copy(alpha = 0.14f),
            "Retry",
        )
    }

    val clickableModifier = if (onClick != null) {
        Modifier.applePressClickable(onClick = onClick)
    } else {
        Modifier
    }

    Row(
        modifier
            .then(clickableModifier)
            .clip(Capsule())
            .background(bgColor)
            .border(0.75.dp, dotColor.copy(alpha = 0.35f), Capsule())
            .padding(horizontal = 9.dp, vertical = 4.dp)
            .semantics { contentDescription = "Sync status: $label" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (status is GroupSyncStatus.Syncing) {
            androidx.compose.material3.CircularProgressIndicator(
                color = dotColor,
                strokeWidth = 1.6.dp,
                modifier = Modifier.size(10.dp),
            )
        } else {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = dotColor,
            maxLines = 1,
            letterSpacing = 0.1.sp,
        )
    }
}

/** Circular tinted quick action button matching the Shared hub prototype. */
@Composable
fun QuickActionCircle(
    icon: ImageVector,
    label: String,
    tint: Color,
    containerColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    Column(
        modifier
            .applePressClickable(pressedScale = 0.92f, onClick = onClick)
            .testTag(testTag)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(containerColor)
                .border(0.75.dp, tint.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
            if (badgeCount > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 1.dp, y = (-1).dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(colors.success),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onPrimary,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            letterSpacing = 0.05.sp,
        )
    }
}

/** Overlapping circular initials cluster shown inside hero balance cards. */
@Composable
fun AvatarStackRow(
    names: List<String>,
    ringColor: Color,
    maxVisible: Int = 4,
    size: Dp = 28.dp,
) {
    val colors = LocalAppColors.current
    val palette = listOf(
        colors.accent,
        colors.chartSecondary,
        colors.success,
        colors.warning,
        colors.accentStrong,
    )
    val visible = names.take(maxVisible)
    val overflow = (names.size - maxVisible).coerceAtLeast(0)
    val step = size * 0.68f
    val totalItems = visible.size + if (overflow > 0) 1 else 0

    Box(
        modifier = Modifier
            .height(size)
            .width(if (totalItems == 0) 0.dp else size + step * (totalItems - 1)),
    ) {
        visible.forEachIndexed { idx, name ->
            val bg = palette[safePaletteIndex(name.hashCode(), palette.size)]
            Box(
                Modifier
                    .offset(x = step * idx)
                    .size(size)
                    .clip(CircleShape)
                    .background(bg.copy(alpha = 0.28f))
                    .border(1.5.dp, ringColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (overflow > 0) {
            Box(
                Modifier
                    .offset(x = step * visible.size)
                    .size(size)
                    .clip(CircleShape)
                    .background(colors.success.copy(alpha = 0.9f))
                    .border(1.5.dp, ringColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$overflow",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

/**
 * Clean geometric invite visual matrix derived deterministically from SHA-256([seed]).
 * Zero third-party barcode dependency; pairs visually with the copyable 6-char code and share link.
 */
@Composable
fun DeterministicShareMatrix(
    seed: String,
    moduleColor: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
) {
    val digest = remember(seed) { NostrCrypto.sha256(seed.toByteArray()) }
    val gridSize = 15
    Canvas(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(backgroundColor)
            .padding(12.dp)
            .semantics { contentDescription = "Group invite visual fingerprint" },
    ) {
        val cell = size.minDimension / gridSize
        val cornerRadius = CornerRadius(cell * 0.26f, cell * 0.26f)

        fun drawFinder(topRow: Int, leftCol: Int) {
            drawRoundRect(
                color = moduleColor,
                topLeft = Offset(leftCol * cell, topRow * cell),
                size = Size(cell * 5f, cell * 5f),
                cornerRadius = CornerRadius(cell * 0.9f, cell * 0.9f),
            )
            drawRoundRect(
                color = backgroundColor,
                topLeft = Offset((leftCol + 1) * cell, (topRow + 1) * cell),
                size = Size(cell * 3f, cell * 3f),
                cornerRadius = CornerRadius(cell * 0.55f, cell * 0.55f),
            )
            drawRoundRect(
                color = moduleColor,
                topLeft = Offset((leftCol + 2) * cell, (topRow + 2) * cell),
                size = Size(cell, cell),
                cornerRadius = cornerRadius,
            )
        }

        drawFinder(0, 0)
        drawFinder(0, gridSize - 5)
        drawFinder(gridSize - 5, 0)

        for (r in 0 until gridSize) {
            for (c in 0 until gridSize) {
                val inTopLeft = r < 6 && c < 6
                val inTopRight = r < 6 && c >= gridSize - 6
                val inBottomLeft = r >= gridSize - 6 && c < 6
                if (inTopLeft || inTopRight || inBottomLeft) continue
                val bitIndex = (r * gridSize + c) % (digest.size * 8)
                val b = digest[bitIndex / 8].toInt() and 0xFF
                if ((b shr (bitIndex % 8)) and 1 == 1) {
                    drawRoundRect(
                        color = moduleColor,
                        topLeft = Offset(c * cell + cell * 0.08f, r * cell + cell * 0.08f),
                        size = Size(cell * 0.84f, cell * 0.84f),
                        cornerRadius = cornerRadius,
                    )
                }
            }
        }
    }
}

/**
 * Safely maps any 32-bit hash (including [Int.MIN_VALUE]) into `0 until size`.
 */
fun safePaletteIndex(hash: Int, size: Int): Int {
    if (size <= 0) return 0
    return (hash and Int.MAX_VALUE) % size
}

/**
 * Sums amounts per currency using integer minor units to avoid floating-point drift
 * and never mixes values from different currencies.
 */
fun sumByCurrencyExact(entries: Iterable<Pair<String, Double>>): Map<String, Double> {
    val minorTotals = LinkedHashMap<String, Long>()
    for ((rawCurrency, amount) in entries) {
        val code = rawCurrency.uppercase().ifBlank { "INR" }
        val delta = CurrencySpec.toMinorUnits(amount, code)
        if (delta != 0L) {
            minorTotals[code] = (minorTotals[code] ?: 0L) + delta
        }
    }
    return minorTotals.entries
        .filter { it.value != 0L }
        .associate { (code, minor) -> code to CurrencySpec.fromMinorUnitsDouble(minor, code) }
}

/**
 * Returns non-zero `(currency, amount)` pairs sorted with [primaryCurrency] first when present.
 */
fun nonZeroCurrencyBalances(
    balances: Map<String, Double>,
    primaryCurrency: String = "",
): List<Pair<String, Double>> {
    val primary = primaryCurrency.uppercase()
    return balances.entries
        .map { (cur, amt) -> cur.uppercase().ifBlank { "INR" } to amt }
        .filter { (cur, amt) -> !CurrencySpec.isZero(amt, cur) }
        .sortedWith(
            compareBy<Pair<String, Double>>(
                { if (primary.isNotBlank() && it.first == primary) 0 else 1 },
                { it.first },
            ),
        )
}

private const val PENDING_EXPORT_MAX_AGE_MS = 3_600_000L

/**
 * Deletes staged export cache files older than [maxAgeMs] so cancelled SAF pickers
 * cannot accumulate stale temporary files in `cacheDir/pending_exports`.
 */
internal fun pruneStalePendingExports(
    dir: java.io.File,
    nowMs: Long = System.currentTimeMillis(),
    maxAgeMs: Long = PENDING_EXPORT_MAX_AGE_MS,
): Int {
    val files = dir.listFiles() ?: return 0
    var deleted = 0
    for (f in files) {
        if (f.isFile && (nowMs - f.lastModified()) > maxAgeMs) {
            if (runCatching { f.delete() }.getOrDefault(false)) deleted += 1
        }
    }
    return deleted
}

/**
 * Stages export bytes into a private cache file so only the generated filename needs
 * to live in `rememberSaveable` across process death during SAF `CreateDocument`.
 */
fun stagePendingExportBytes(
    context: android.content.Context,
    displayName: String,
    bytes: ByteArray,
): Result<String> = runCatching {
    val dir = java.io.File(context.cacheDir, "pending_exports").apply { mkdirs() }
    pruneStalePendingExports(dir)
    val safeDisplay = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "export.bin" }
    val fileName = "${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}_$safeDisplay"
    val target = java.io.File(dir, fileName)
    target.writeBytes(bytes)
    fileName
}

/**
 * Reads and deletes a previously staged export cache file.
 */
fun consumePendingExportBytes(
    context: android.content.Context,
    stagedFileName: String?,
): ByteArray? {
    if (stagedFileName.isNullOrBlank()) return null
    if ('/' in stagedFileName || '\\' in stagedFileName || ".." in stagedFileName) return null
    val dir = java.io.File(context.cacheDir, "pending_exports")
    val file = java.io.File(dir, stagedFileName)
    return try {
        if (file.isFile) file.readBytes() else null
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { file.delete() }
    }
}

/**
 * Serializes a `Map<String, Double>` to a JSON string for `rememberSaveable`.
 */
fun encodeDoubleMapJson(map: Map<String, Double>): String {
    val obj = org.json.JSONObject()
    map.forEach { (k, v) ->
        if (v.isFinite()) obj.put(k, v)
    }
    return obj.toString()
}

/**
 * Restores a `Map<String, Double>` from a JSON string created by [encodeDoubleMapJson].
 */
fun decodeDoubleMapJson(raw: String?): Map<String, Double> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
        val obj = org.json.JSONObject(raw)
        val out = LinkedHashMap<String, Double>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optDouble(k, Double.NaN)
            if (v.isFinite()) out[k] = v
        }
        out
    }.getOrDefault(emptyMap())
}

/**
 * Serializes [PendingUpiReturn] (excluding lambda) into a JSON string for `rememberSaveable`.
 */
fun encodePendingUpiJson(pending: PendingUpiReturn?): String {
    if (pending == null) return ""
    val obj = org.json.JSONObject()
    obj.put("title", pending.title)
    obj.put("amount", pending.amount)
    obj.put("currency", pending.currency)
    obj.put("counterpartyName", pending.counterpartyName)
    pending.contactId?.let { obj.put("contactId", it) }
    pending.groupId?.let { obj.put("groupId", it) }
    pending.fromUserId?.let { obj.put("fromUserId", it) }
    pending.toUserId?.let { obj.put("toUserId", it) }
    return obj.toString()
}

/**
 * Restores [PendingUpiReturn] from JSON and rebinds [onConfirmRecord].
 */
fun decodePendingUpiJson(raw: String?, onConfirmRecord: () -> Unit): PendingUpiReturn? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
        val obj = org.json.JSONObject(raw)
        val amt = obj.optDouble("amount", Double.NaN)
        if (!amt.isFinite() || amt <= 0.0) return null
        PendingUpiReturn(
            title = obj.optString("title"),
            amount = amt,
            currency = obj.optString("currency", "INR"),
            counterpartyName = obj.optString("counterpartyName"),
            contactId = obj.optString("contactId").takeIf { it.isNotBlank() },
            groupId = obj.optString("groupId").takeIf { it.isNotBlank() },
            fromUserId = obj.optString("fromUserId").takeIf { it.isNotBlank() },
            toUserId = obj.optString("toUserId").takeIf { it.isNotBlank() },
            onConfirmRecord = onConfirmRecord,
        )
    }.getOrNull()
}




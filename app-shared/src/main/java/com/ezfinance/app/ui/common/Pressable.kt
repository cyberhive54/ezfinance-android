package com.ezfinance.app.ui.common

import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalHapticsEnabled
import com.ezfinance.app.ui.theme.LocalReduceMotion

/**
 * Scroll-safe pressable surface with Apple-style spring press scale (0.97f)
 * and haptic feedback on commit. Uses Compose's [combinedClickable] so drags
 * inside vertical/horizontal scroll containers cleanly cancel presses without
 * firing accidental clicks.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    haptics: Boolean = true,
    onLongPress: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    // Master haptics gate (Settings → Sound & Haptics) ANDs with the per-call flag.
    val hapticsMaster = LocalHapticsEnabled.current
    // minSdk is 31, so VibratorManager (API 31+) is always available.
    val vibrator = remember(context) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            ?: context.getSystemService(Vibrator::class.java)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = motionSpec(LocalReduceMotion.current),
        label = "press-scale",
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .keyboardFocusRing(focused)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    if (haptics && hapticsMaster) {
                        vibrator?.vibrate(
                            VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK),
                        )
                    }
                    onClick()
                },
                onLongClick = onLongPress?.let { longAction ->
                    {
                        if (haptics && hapticsMaster) {
                            vibrator?.vibrate(
                                VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK),
                            )
                        }
                        longAction()
                    }
                },
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Visible focus treatment for keyboard, D-pad, and switch-access traversal. */
@Composable
internal fun Modifier.keyboardFocusRing(focused: Boolean): Modifier {
    val color = com.ezfinance.app.ui.theme.LocalAppColors.current.accent
    if (!focused) return this
    return drawWithContent {
        drawContent()
        if (size.width <= 0f || size.height <= 0f) return@drawWithContent
        val stroke = 2.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius(12.dp.toPx()),
            style = Stroke(width = stroke),
        )
    }
}

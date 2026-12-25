package com.ezfinance.app.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.theme.LocalReduceMotion

/**
 * Fade-through numeric/text value: when the formatted value changes, the old
 * text fades/shrinks out while the new one fades/settles in. Keeps tabular
 * widths stable (callers pass AppleTnumStyle) and respects reduced motion.
 */
@Composable
fun AnimatedTextValue(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    softWrap: Boolean = false,
    contentAlignment: Alignment = Alignment.CenterStart,
) {
    val reduceMotion = LocalReduceMotion.current
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(tween(REDUCED_MOTION_DURATION_MS)) togetherWith
                    fadeOut(tween(REDUCED_MOTION_DURATION_MS))
            } else {
                (fadeIn(tween(200)) + scaleIn(initialScale = 0.985f)) togetherWith
                    (fadeOut(tween(130)) + scaleOut(targetScale = 1.012f))
            }
        },
        contentAlignment = contentAlignment,
        modifier = modifier,
        label = "animated-text-value",
    ) { value ->
        Text(
            value,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            softWrap = softWrap,
        )
    }
}

/** Small spring pop helper for icons/badges that switch on a boolean. */
@Composable
fun <T> AnimatedIconSwap(
    target: T,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    AnimatedContent(
        targetState = target,
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(tween(REDUCED_MOTION_DURATION_MS)) togetherWith
                    fadeOut(tween(REDUCED_MOTION_DURATION_MS))
            } else {
                (fadeIn(tween(180)) + scaleIn(initialScale = 0.82f)) togetherWith
                    (fadeOut(tween(120)) + scaleOut(targetScale = 0.82f))
            }
        },
        modifier = modifier,
        label = "icon-swap",
    ) { value -> content(value) }
}

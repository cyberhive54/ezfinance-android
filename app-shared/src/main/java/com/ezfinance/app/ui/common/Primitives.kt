package com.ezfinance.app.ui.common

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.ezfinance.app.ui.theme.LocalReduceMotion

/** Self-measuring shimmer; a solid base underneath guarantees a painted first frame. */
fun Modifier.shimmer(): Modifier = composed {
    val colors = LocalAppColors.current
    val reduceMotion = LocalReduceMotion.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    val offsetX by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -2f * size.width,
        targetValue = 2f * size.width,
        animationSpec = infiniteRepeatable(
            animation = tween<Float>(durationMillis = 1000),
        ),
        label = "shimmer-offset",
    )
    if (reduceMotion) {
        background(colors.shimmerBase)
    } else {
        background(
            Brush.linearGradient(
                colors = listOf(colors.shimmerBase, colors.shimmerLine, colors.shimmerBase),
                start = Offset(offsetX, 0f),
                end = Offset(offsetX + size.width, size.height.toFloat()),
            ),
        ).onGloballyPositioned { size = it.size }
    }
}

@Composable
fun EZButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(14.dp)
    Pressable(onClick = onClick, modifier = modifier, enabled = enabled) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clip(shape)
                .background(if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun EZCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val pad = LocalAppSpacing.current.cardPad
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape)
            .padding(pad),
        content = { Column { content() } },
    )
}

@Composable
@Suppress("DEPRECATION") // Material3's SecureTextField migration is tracked for a later slice.
fun EZField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    singleLine: Boolean = true,
    password: Boolean = false,
    placeholder: String? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailingIcon: (@Composable () -> Unit)? = null,
    helperText: String? = null,
) {
    val shape = RoundedCornerShape(14.dp)
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val errorText = error
    Column(modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            isError = error != null,
            singleLine = singleLine,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            trailingIcon = trailingIcon,
            placeholder = placeholder?.let { hint ->
                {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant.copy(alpha = 0.58f),
                    )
                }
            },
            visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation()
            else androidx.compose.ui.text.input.VisualTransformation.None,
            shape = shape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.accent,
                unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.65f),
                focusedContainerColor = scheme.surfaceVariant.copy(alpha = 0.25f),
                unfocusedContainerColor = scheme.surfaceVariant.copy(alpha = 0.2f),
                disabledBorderColor = scheme.outlineVariant.copy(alpha = 0.4f),
                disabledContainerColor = scheme.surfaceVariant.copy(alpha = 0.14f),
                errorBorderColor = colors.destructive,
                errorContainerColor = colors.destructive.copy(alpha = 0.05f),
                cursorColor = colors.accent,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = label
                    if (errorText != null) error(errorText)
                },
        )
        if (errorText != null) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.labelSmall,
                color = colors.destructive,
                modifier = Modifier
                    .padding(top = 4.dp, start = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else if (!helperText.isNullOrBlank()) {
            Text(
                text = helperText,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp),
            )
        }
    }
}

@Composable
fun EZErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppleGroupedCard(modifier = modifier) {
        RowContentError(message = message, onRetry = onRetry)
    }
}

@Composable
private fun RowContentError(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        AppleIconBadge(
            icon = AlertIcon,
            tint = LocalAppColors.current.destructive,
            containerColor = LocalAppColors.current.destructive.copy(alpha = 0.12f),
            size = 44.dp,
            iconSize = 22.dp,
            cornerRadius = 14.dp,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(14.dp))
        EZButton(text = "Try again", onClick = onRetry)
    }
}

@Composable
fun EZSkeleton(
    modifier: Modifier = Modifier,
    rows: Int = 4,
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.fillMaxWidth()) {
        repeat(rows) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(76.dp)
                    .clip(shape)
                    .background(colors.shimmerBase)
                    .shimmer(),
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

package com.ezfinance.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.kyant.shapes.Capsule

data class EmptyStateSuggestion(
    val label: String,
    val onClick: () -> Unit,
    val testTag: String? = null,
)

/**
 * Reusable actionable empty state (DESIGN-RULES v2 + design-guidelines):
 * Layered concentric icon medallion, clear sentence-case title, helpful tip,
 * primary active-verb CTA (>= 48dp), and optional quick suggestion pills.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EZEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    badgeLabel: String? = null,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    suggestions: List<EmptyStateSuggestion> = emptyList(),
    compact: Boolean = false,
    testTag: String? = null,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val reduceMotion = LocalReduceMotion.current

    val reveal = remember { Animatable(if (reduceMotion) 1f else 0.92f) }
    val alphaAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            reveal.animateTo(
                1f,
                spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }
    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            alphaAnim.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
            )
        }
    }

    Column(
        modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .graphicsLayer {
                scaleX = reveal.value
                scaleY = reveal.value
                alpha = alphaAnim.value
            }
            .clip(RoundedCornerShape(20.dp))
            .background(scheme.surface)
            .border(1.dp, scheme.outlineVariant, RoundedCornerShape(20.dp))
            .padding(
                horizontal = if (compact) 16.dp else 24.dp,
                vertical = if (compact) 18.dp else 26.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Layered concentric icon medallion
        Box(
            Modifier
                .size(if (compact) 56.dp else 72.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            colors.accent.copy(alpha = 0.22f),
                            colors.accentSoft.copy(alpha = 0.45f),
                            Color.Transparent,
                        ),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(if (compact) 42.dp else 52.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft)
                    .border(1.dp, colors.accent.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(if (compact) 20.dp else 24.dp),
                )
            }
        }

        if (!badgeLabel.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .clip(Capsule())
                    .background(colors.accentSoft)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accent,
                )
            }
        }

        Spacer(Modifier.height(if (compact) 10.dp else 14.dp))

        Text(
            title,
            style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(6.dp))

        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        if (primaryActionLabel != null && onPrimaryAction != null) {
            Spacer(Modifier.height(if (compact) 14.dp else 18.dp))
            EZButton(
                text = primaryActionLabel,
                onClick = onPrimaryAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (testTag != null) Modifier.testTag("${testTag}_primary_cta") else Modifier),
            )
        }

        if (secondaryActionLabel != null && onSecondaryAction != null) {
            Spacer(Modifier.height(8.dp))
            Pressable(
                onClick = onSecondaryAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .then(if (testTag != null) Modifier.testTag("${testTag}_secondary_cta") else Modifier),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, scheme.outlineVariant, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        secondaryActionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                }
            }
        }

        if (suggestions.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                suggestions.forEach { suggestion ->
                    Pressable(
                        onClick = suggestion.onClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .then(if (suggestion.testTag != null) Modifier.testTag(suggestion.testTag) else Modifier),
                    ) {
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(Capsule())
                                .background(scheme.surfaceVariant.copy(alpha = 0.72f))
                                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.7f), Capsule())
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                suggestion.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

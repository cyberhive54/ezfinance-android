package com.ezfinance.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EyeOffIcon
import com.ezfinance.app.ui.common.REDUCED_MOTION_DURATION_MS
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalIsAmoled
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.kyant.shapes.Capsule

enum class TourAnchor {
    TOP_LEFT_MENU,
    TOP_BALANCE,
    BOTTOM_CENTER_ADD,
    BOTTOM_DOCK,
    CENTER_CUSTOMIZE,
}

data class AppTourStep(
    val id: String,
    val title: String,
    val description: String,
    val anchor: TourAnchor,
    val badge: String,
)

object AppTourSteps {
    val all: List<AppTourStep> = listOf(
        AppTourStep(
            id = "sidebar",
            title = "Your Frosted Glass drawer",
            description = "Tap the top-left menu anytime for Wallets, Budgets, Goals, Bills, and instant Privacy, Density, and Minimal mode toggles.",
            anchor = TourAnchor.TOP_LEFT_MENU,
            badge = "Navigation",
        ),
        AppTourStep(
            id = "pulse",
            title = "Balance pulse & Privacy eye",
            description = "See your net worth, green inflows, and neutral outflows at a glance. Tap the eye icon to mask all amounts instantly.",
            anchor = TourAnchor.TOP_BALANCE,
            badge = "Home",
        ),
        AppTourStep(
            id = "quick_add",
            title = "One '+' button for everything",
            description = "Log expenses, income, transfers, IOUs, voice entries, or scan receipts from anywhere in the app.",
            anchor = TourAnchor.BOTTOM_CENTER_ADD,
            badge = "Quick Add",
        ),
        AppTourStep(
            id = "dock",
            title = "Flat 5-slot bottom dock",
            description = "Switch smoothly across Home, Wallets, Shared (IOUs & Groups), and Insights (Analytics & Reports).",
            anchor = TourAnchor.BOTTOM_DOCK,
            badge = "Dock",
        ),
        AppTourStep(
            id = "customize",
            title = "Customize your Home layout",
            description = "Reorder or hide Home widgets anytime from the bottom of Home or inside the Left Sidebar.",
            anchor = TourAnchor.CENTER_CUSTOMIZE,
            badge = "Personalize",
        ),
    )
}

private fun tourIcon(anchor: TourAnchor): ImageVector = when (anchor) {
    TourAnchor.TOP_LEFT_MENU -> Icons.Filled.Menu
    TourAnchor.TOP_BALANCE -> EyeOffIcon
    TourAnchor.BOTTOM_CENTER_ADD -> Icons.Filled.Add
    TourAnchor.BOTTOM_DOCK -> Icons.Filled.Home
    TourAnchor.CENTER_CUSTOMIZE -> Icons.Filled.Edit
}

/**
 * Interactive skippable App Tour coach-mark overlay (DESIGN-RULES v2):
 * Highlights key UI regions over the live Home screen with a pulsing beacon,
 * step indicator, Skip tour on every step, Back, and Next/Done controls.
 */
@Composable
fun AppTourOverlay(
    visible: Boolean,
    onFinish: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val isAmoled = LocalIsAmoled.current
    val reduceMotion = LocalReduceMotion.current

    var stepIndex by rememberSaveable(visible) { mutableIntStateOf(0) }
    val steps = AppTourSteps.all
    val step = steps.getOrElse(stepIndex) { steps.first() }

    BackHandler(enabled = visible) { onSkip() }

    val pulseAlpha = if (reduceMotion) {
        0.85f
    } else {
        val infinite = rememberInfiniteTransition(label = "tour-beacon-pulse")
        infinite.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "beacon-alpha",
        ).value
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 220)),
        exit = fadeOut(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 180)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isAmoled) 0.72f else 0.56f))
                .testTag("app_tour_overlay")
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {},
        ) {
            // Visual highlight beacon positioned over the target chrome region
            TourBeacon(
                anchor = step.anchor,
                accent = colors.accent,
                pulseAlpha = pulseAlpha,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            )

            // Coach-mark card anchored away from the highlighted target
            val cardAlignment = when (step.anchor) {
                TourAnchor.TOP_LEFT_MENU, TourAnchor.TOP_BALANCE -> Alignment.BottomCenter
                TourAnchor.BOTTOM_CENTER_ADD, TourAnchor.BOTTOM_DOCK -> Alignment.TopCenter
                TourAnchor.CENTER_CUSTOMIZE -> Alignment.Center
            }
            val cardPaddingTop = if (cardAlignment == Alignment.TopCenter) 88.dp else 16.dp
            val cardPaddingBottom = if (cardAlignment == Alignment.BottomCenter) 104.dp else 16.dp

            Box(
                Modifier
                    .align(cardAlignment)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = cardPaddingTop, bottom = cardPaddingBottom),
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(tween(REDUCED_MOTION_DURATION_MS)) togetherWith
                                fadeOut(tween(REDUCED_MOTION_DURATION_MS))
                        } else {
                            (fadeIn(tween(200)) + scaleIn(
                                initialScale = 0.95f,
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                            )) togetherWith (fadeOut(tween(140)) + scaleOut(targetScale = 0.97f))
                        }
                    },
                    label = "tour-card-transition",
                ) { current ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (isAmoled) Color.Black else scheme.surface)
                            .border(
                                width = 1.dp,
                                color = colors.accent.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(24.dp),
                            )
                            .padding(20.dp)
                            .testTag("app_tour_card_${current.id}"),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.accentSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    tourIcon(current.anchor),
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    current.badge,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.accent,
                                )
                                Text(
                                    "Step ${stepIndex + 1} of ${steps.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = onSkip,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tour_skip_button"),
                            ) {
                                Text("Skip tour", color = scheme.onSurfaceVariant)
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Text(
                            current.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            current.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )

                        Spacer(Modifier.height(18.dp))

                        // Progress dots + Back/Next buttons
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (stepIndex > 0) {
                                Box(
                                    Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, scheme.outlineVariant, RoundedCornerShape(12.dp))
                                        .clickable { stepIndex -= 1 }
                                        .testTag("tour_back_button")
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "Back",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                    )
                                }
                            }
                            EZButton(
                                text = if (stepIndex == steps.lastIndex) "Done" else "Next",
                                onClick = {
                                    if (stepIndex == steps.lastIndex) onFinish()
                                    else stepIndex += 1
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tour_next_button"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TourBeacon(
    anchor: TourAnchor,
    accent: Color,
    pulseAlpha: Float,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        when (anchor) {
            TourAnchor.TOP_LEFT_MENU -> {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = 8.dp)
                        .size(56.dp)
                        .graphicsLayer { alpha = pulseAlpha }
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.22f))
                        .border(2.5.dp, accent, CircleShape),
                )
            }
            TourAnchor.TOP_BALANCE -> {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 124.dp, start = 16.dp, end = 16.dp)
                        .fillMaxWidth()
                        .height(148.dp)
                        .graphicsLayer { alpha = pulseAlpha }
                        .clip(RoundedCornerShape(22.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .border(2.dp, accent, RoundedCornerShape(22.dp)),
                )
            }
            TourAnchor.BOTTOM_CENTER_ADD -> {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                        .size(62.dp)
                        .graphicsLayer { alpha = pulseAlpha }
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.24f))
                        .border(2.5.dp, accent, CircleShape),
                )
            }
            TourAnchor.BOTTOM_DOCK -> {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .fillMaxWidth()
                        .height(66.dp)
                        .graphicsLayer { alpha = pulseAlpha }
                        .clip(Capsule())
                        .background(accent.copy(alpha = 0.16f))
                        .border(2.dp, accent, Capsule()),
                )
            }
            TourAnchor.CENTER_CUSTOMIZE -> Unit
        }
    }
}

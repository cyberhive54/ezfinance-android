package com.ezfinance.app.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.kyant.shapes.Capsule

/**
 * Shared-Hub-style floating pill action for standalone hub pages.
 * Anchored bottom-end above the floating dock, matching the Groups ("New group") and
 * People ("Add friend") FABs so every hub shares one add-affordance language.
 */
@Composable
fun BoxScope.HubPillFab(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = PlusIcon,
    testTag: String = "hub_pill_fab",
    bottomOffset: Dp = 98.dp,
    applyNavigationBarInset: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val spacing = LocalAppSpacing.current
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val enterScale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.86f,
        animationSpec = motionSpec(LocalReduceMotion.current),
        label = "hub-fab-scale",
    )
    val enterAlpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = motionSpec(LocalReduceMotion.current),
        label = "hub-fab-alpha",
    )
    Row(
        modifier
            .align(Alignment.BottomEnd)
            .then(if (applyNavigationBarInset) Modifier.navigationBarsPadding() else Modifier)
            .padding(end = spacing.pageMargin, bottom = bottomOffset)
            .graphicsLayer {
                scaleX = enterScale
                scaleY = enterScale
                alpha = enterAlpha
            }
            .shadow(elevation = 8.dp, shape = Capsule(), clip = false)
            .applePressClickable(pressedScale = 0.94f, onClick = onClick)
            .testTag(testTag)
            .clip(Capsule())
            .background(colors.accent)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = scheme.onPrimary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = scheme.onPrimary,
        )
    }
}

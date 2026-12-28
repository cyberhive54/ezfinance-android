package com.ezfinance.app.ui.feature.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.shimmer
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule

/** Compact Plan pill (36dp visual) used by scope filters and period pickers. */
@Composable
fun PlanPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showCheckWhenSelected: Boolean = false,
    height: Dp = 36.dp,
    testTag: String? = null,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Pressable(
        onClick = onClick,
        modifier = modifier
            .semantics { this.selected = selected }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Row(
            Modifier
                .height(height)
                .clip(Capsule())
                .background(if (selected) colors.accentSoft else scheme.surface)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) colors.accent else scheme.outlineVariant.copy(alpha = 0.65f),
                    shape = Capsule(),
                )
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (selected && showCheckWhenSelected) {
                Icon(
                    SharedIcons.Check,
                    contentDescription = null,
                    tint = colors.accentStrong,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.accentStrong else scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** Horizontally scrollable Plan pill row. */
@Composable
fun <T> PlanPillRow(
    options: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    showCheckWhenSelected: (T) -> Boolean = { false },
    testTagFor: ((T) -> String)? = null,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { option ->
            PlanPill(
                text = label(option),
                selected = option == selected,
                onClick = { onSelect(option) },
                showCheckWhenSelected = showCheckWhenSelected(option),
                testTag = testTagFor?.invoke(option),
            )
        }
    }
}

@Composable
private fun PlanSkeletonBox(width: Modifier, height: Dp, radius: Dp) {
    val colors = LocalAppColors.current
    Box(
        width
            .height(height)
            .clip(RoundedCornerShape(radius))
            .background(colors.shimmerBase)
            .shimmer(),
    )
}

/** Page-specific skeleton shown while a Plan subpage loads. */
@Composable
fun PlanSubpageSkeleton(page: PlanPage, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("plan_subpage_skeleton_${page.key}"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (page) {
            PlanPage.BUDGETS -> {
                PlanSkeletonBox(Modifier.fillMaxWidth(), 186.dp, 22.dp)
                PlanSkeletonBox(Modifier.fillMaxWidth(), 48.dp, 16.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(76, 86, 92, 86).forEach { w -> PlanSkeletonBox(Modifier.width(w.dp), 42.dp, 999.dp) }
                }
                PlanSkeletonBox(Modifier.width(92.dp), 20.dp, 8.dp)
                PlanSkeletonBox(Modifier.fillMaxWidth(), 98.dp, 20.dp)
                PlanSkeletonBox(Modifier.fillMaxWidth(), 98.dp, 20.dp)
            }
            PlanPage.GOALS, PlanPage.SAVINGS, PlanPage.BUDGET_HISTORY -> {
                PlanSkeletonBox(Modifier.fillMaxWidth(), 186.dp, 22.dp)
                PlanSkeletonBox(Modifier.width(190.dp), 44.dp, 999.dp)
                PlanSkeletonBox(Modifier.width(72.dp), 20.dp, 8.dp)
                PlanSkeletonBox(Modifier.fillMaxWidth(), 104.dp, 20.dp)
                PlanSkeletonBox(Modifier.fillMaxWidth(), 104.dp, 20.dp)
            }
            PlanPage.BILLS -> {
                PlanSkeletonBox(Modifier.fillMaxWidth(), 148.dp, 22.dp)
                PlanSkeletonBox(Modifier.fillMaxWidth(), 48.dp, 16.dp)
                PlanSkeletonBox(Modifier.fillMaxWidth(), 68.dp, 14.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(80, 72, 64, 74).forEach { w -> PlanSkeletonBox(Modifier.width(w.dp), 42.dp, 999.dp) }
                }
                PlanSkeletonBox(Modifier.fillMaxWidth(), 86.dp, 20.dp)
                PlanSkeletonBox(Modifier.fillMaxWidth(), 86.dp, 20.dp)
            }
            else -> {
                PlanSkeletonBox(Modifier.fillMaxWidth(), 132.dp, 22.dp)
                PlanSkeletonBox(Modifier.fillMaxWidth(), 68.dp, 14.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(84, 70, 82, 100).forEach { w -> PlanSkeletonBox(Modifier.width(w.dp), 38.dp, 999.dp) }
                }
                PlanSkeletonBox(Modifier.fillMaxWidth(), 82.dp, 20.dp)
                PlanSkeletonBox(Modifier.fillMaxWidth(), 82.dp, 20.dp)
            }
        }
    }
}

@Composable
fun PlanSubpageError(title: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
        EZErrorState(
            message = "$title couldn't be loaded.",
            onRetry = onRetry,
            modifier = Modifier.fillMaxWidth().testTag("plan_subpage_error"),
        )
    }
}

@Composable
fun PlanContextLink(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Pressable(
        onClick = onClick,
        modifier = modifier.then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Row(
            Modifier
                .height(30.dp)
                .clip(Capsule())
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.75f), Capsule())
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(15.dp))
            Text(
                text,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.accentStrong,
                maxLines = 1,
            )
        }
    }
}

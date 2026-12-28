package com.ezfinance.app.ui.feature.plan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.ui.common.shimmer
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing

private val HubCardShape = RoundedCornerShape(24.dp)

/**
 * Plan hub landing (2026-12-28 refinement):
 * wide Budgets hero card -> Goals + Savings pair -> "Commitments" header ->
 * grouped Bills + Subscriptions card. All summary copy/formatting stays pure in
 * [planHubCards]; decorative glyphs are non-semantic and carry no data meaning.
 */
@Composable
fun PlanHubScreen(
    state: PlanHubUiState,
    onRetry: () -> Unit,
    onOpenPage: (PlanPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        state.isLoading -> PlanHubSkeleton(modifier)
        state.error != null || state.summary == null -> Box(
            modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            EZErrorState(
                message = "Your Plan data could not be loaded.",
                onRetry = onRetry,
                modifier = Modifier.fillMaxWidth().testTag("plan_hub_error"),
            )
        }
        else -> {
            val prefs = LocalFormatPreferences.current
            val cards = planHubCards(state.summary) { currency, amount -> money(currency, amount, prefs) }
                .associateBy { it.page }
            val listState = rememberLazyListState()
            RegisterScrollChrome(listState)
            LazyColumn(
                modifier = modifier.fillMaxSize().testTag("plan_hub"),
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                cards[PlanPage.BUDGETS]?.let { card ->
                    item(key = "hub_budgets") {
                        PlanHubHeroCard(card) { onOpenPage(card.page) }
                    }
                }
                item(key = "hub_goals_savings") {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        cards[PlanPage.GOALS]?.let { card ->
                            PlanHubCompactCard(
                                card = card,
                                modifier = Modifier.weight(1f),
                                ringIcon = true,
                                onClick = { onOpenPage(card.page) },
                            )
                        }
                        cards[PlanPage.SAVINGS]?.let { card ->
                            PlanHubCompactCard(
                                card = card,
                                modifier = Modifier.weight(1f),
                                showBars = true,
                                onClick = { onOpenPage(card.page) },
                            )
                        }
                    }
                }
                item(key = "hub_commitments_header") {
                    CommitmentsHeader()
                }
                item(key = "hub_commitments") {
                    val bills = cards[PlanPage.BILLS]
                    val subs = cards[PlanPage.SUBSCRIPTIONS]
                    if (bills != null || subs != null) {
                        val scheme = MaterialTheme.colorScheme
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(HubCardShape)
                                .background(scheme.surface)
                                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.65f), HubCardShape),
                        ) {
                            bills?.let { card ->
                                CommitmentRow(card) { onOpenPage(card.page) }
                            }
                            if (bills != null && subs != null) {
                                AppleHairlineDivider(startInset = 68.dp, endInset = 14.dp)
                            }
                            subs?.let { card ->
                                CommitmentRow(card) { onOpenPage(card.page) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanHubHeroCard(
    card: PlanHubCard,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = resolvePlanningColor(card.color, LocalAppColors.current.accent)
    Pressable(
        onClick = onClick,
        modifier = Modifier.testTag("plan_hub_card_${card.page.key}"),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(HubCardShape)
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.65f), HubCardShape)
                .padding(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppleIconBadge(
                    icon = planningIconForKey(card.iconKey),
                    tint = tint,
                    containerColor = tint.copy(alpha = 0.14f),
                    size = 48.dp,
                    iconSize = 24.dp,
                    cornerRadius = 15.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        card.title,
                        fontSize = 18.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        card.sub,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                HubMiniBars(tint)
            }
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(
                thickness = 0.7.dp,
                color = scheme.outlineVariant.copy(alpha = 0.55f),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    card.foot,
                    modifier = Modifier.weight(1f),
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = tint,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    SharedIcons.ChevronRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun PlanHubCompactCard(
    card: PlanHubCard,
    modifier: Modifier = Modifier,
    ringIcon: Boolean = false,
    showBars: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = resolvePlanningColor(card.color, LocalAppColors.current.accent)
    Pressable(
        onClick = onClick,
        modifier = modifier.testTag("plan_hub_card_${card.page.key}"),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 164.dp)
                .clip(HubCardShape)
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.65f), HubCardShape)
                .padding(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (ringIcon) {
                    HubGoalRing(tint)
                } else {
                    AppleIconBadge(
                        icon = planningIconForKey(card.iconKey),
                        tint = tint,
                        containerColor = tint.copy(alpha = 0.14f),
                        size = 44.dp,
                        iconSize = 22.dp,
                        cornerRadius = 14.dp,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (showBars) HubMiniBars(tint)
                    Icon(
                        SharedIcons.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                card.title,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                card.sub,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Text(
                card.foot,
                modifier = Modifier.padding(top = 8.dp),
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Bold,
                color = tint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CommitmentsHeader() {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("plan_hub_commitments_header"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "COMMITMENTS",
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            color = scheme.onSurfaceVariant,
        )
        Text(
            "Bills & recurring",
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurfaceVariant.copy(alpha = 0.85f),
        )
    }
}

@Composable
private fun CommitmentRow(
    card: PlanHubCard,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = resolvePlanningColor(card.color, LocalAppColors.current.accent)
    Pressable(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("plan_hub_card_${card.page.key}"),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 360.dp
            if (stacked) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CommitmentBadge(card, tint)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            CommitmentTitle(card, scheme)
                        }
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            SharedIcons.ChevronRight,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        card.footLabel?.let { label ->
                            Text(
                                label,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.3.sp,
                                color = tint.copy(alpha = 0.85f),
                                maxLines = 1,
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            card.foot,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = tint,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CommitmentBadge(card, tint)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        CommitmentTitle(card, scheme)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        card.footLabel?.let { label ->
                            Text(
                                label,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.3.sp,
                                color = tint.copy(alpha = 0.85f),
                                maxLines = 1,
                            )
                        }
                        Text(
                            card.foot,
                            modifier = Modifier.widthIn(max = 128.dp),
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = tint,
                            textAlign = TextAlign.End,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        SharedIcons.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CommitmentBadge(card: PlanHubCard, tint: Color) {
    AppleIconBadge(
        icon = planningIconForKey(card.iconKey),
        tint = tint,
        containerColor = tint.copy(alpha = 0.14f),
        size = 42.dp,
        iconSize = 21.dp,
        cornerRadius = 13.dp,
    )
}

@Composable
private fun CommitmentTitle(card: PlanHubCard, scheme: androidx.compose.material3.ColorScheme) {
    Text(
        card.title,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Bold,
        color = scheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Text(
        card.sub,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        color = scheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Decorative rounded bar glyph for Budgets/Savings; not data-driven and hidden from semantics. */
@Composable
private fun HubMiniBars(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 26.dp, height = 22.dp)) {
        val barWidth = 4.dp.toPx()
        val gap = 2.5.dp.toPx()
        val heights = listOf(0.42f, 0.68f, 1f, 0.55f)
        val alphas = listOf(0.45f, 0.70f, 1f, 0.55f)
        heights.forEachIndexed { index, fraction ->
            val left = index * (barWidth + gap)
            val barHeight = size.height * fraction
            drawRoundRect(
                color = tint.copy(alpha = alphas[index]),
                topLeft = Offset(left, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

/** Decorative ring target glyph for Goals; purely visual and hidden from semantics. */
@Composable
private fun HubGoalRing(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(44.dp)) {
        val stroke = 2.4.dp.toPx()
        val inset = stroke / 2f + 1.dp.toPx()
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val topLeft = Offset(inset, inset)
        drawArc(
            color = tint.copy(alpha = 0.22f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawArc(
            color = tint,
            startAngle = -90f,
            sweepAngle = 255f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawCircle(
            color = tint.copy(alpha = 0.95f),
            radius = size.minDimension * 0.20f,
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )
        drawCircle(
            color = tint,
            radius = size.minDimension * 0.06f,
            center = center,
        )
    }
}

@Composable
private fun PlanHubSkeleton(modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    val spacing = LocalAppSpacing.current
    Column(
        modifier.fillMaxSize().padding(horizontal = spacing.pageMargin, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        HubSkeletonBox(
            modifier = Modifier.fillMaxWidth().height(134.dp),
            color = colors.shimmerBase,
            radius = 24.dp,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(2) {
                HubSkeletonBox(
                    modifier = Modifier.weight(1f).height(164.dp),
                    color = colors.shimmerBase,
                    radius = 24.dp,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HubSkeletonBox(
                modifier = Modifier.width(108.dp).height(12.dp),
                color = colors.shimmerBase,
                radius = 6.dp,
            )
            HubSkeletonBox(
                modifier = Modifier.width(96.dp).height(12.dp),
                color = colors.shimmerBase,
                radius = 6.dp,
            )
        }
        HubSkeletonBox(
            modifier = Modifier.fillMaxWidth().height(142.dp),
            color = colors.shimmerBase,
            radius = 24.dp,
        )
    }
}

@Composable
private fun HubSkeletonBox(
    modifier: Modifier,
    color: Color,
    radius: androidx.compose.ui.unit.Dp,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .background(color)
            .shimmer(),
    )
}

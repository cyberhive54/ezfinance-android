package com.ezfinance.app.ui.feature.shared

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.kyant.shapes.Capsule

private val SHARED_SUBPAGES = listOf(
    SharedTab.GROUPS,
    SharedTab.CONTACTS,
    SharedTab.ANALYTICS,
    SharedTab.ACTIVITY,
)

private fun sharedSubpageIcon(tab: SharedTab): ImageVector = when (tab) {
    SharedTab.ANALYTICS -> SharedIcons.BarChart
    SharedTab.ACTIVITY -> SharedIcons.Bell
    else -> SharedIcons.Users
}

/**
 * Splits sub-page shell (Groups / People / Analytics / Updates):
 * - No app header and no bottom dock.
 * - Back pill (Splits) on the left, centre section dropdown pill on the right.
 * - Spring drop-in animation for the page content.
 */
@Composable
fun SharedSubpageScaffold(
    section: SharedTab,
    onBack: () -> Unit,
    onSelectSection: (SharedTab) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val reduceMotion = LocalReduceMotion.current
    var menuOpen by remember { mutableStateOf(false) }
    val appear = remember { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(section) {
        if (reduceMotion) {
            appear.snapTo(1f)
        } else {
            appear.snapTo(0f)
            appear.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow,
                ),
            )
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Row(
                Modifier
                    .align(Alignment.CenterStart)
                    .height(44.dp)
                    .clip(Capsule())
                    .background(scheme.surface)
                    .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.8f), Capsule())
                    .applePressClickable(pressedScale = 0.96f, onClick = onBack)
                    .testTag("shared_subpage_back")
                    .padding(start = 8.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = SharedIcons.ChevronDown,
                    contentDescription = "Back to Splits",
                    tint = scheme.onSurface,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = 90f },
                )
                Text(
                    "Splits",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
            }

            Box(Modifier.align(Alignment.Center)) {
                Row(
                    Modifier
                        .height(40.dp)
                        .clip(Capsule())
                        .background(scheme.surface)
                        .border(0.75.dp, colors.success.copy(alpha = 0.32f), Capsule())
                        .applePressClickable(pressedScale = 0.96f) { menuOpen = true }
                        .testTag("shared_subpage_selector")
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        section.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = SharedIcons.ChevronDown,
                        contentDescription = "Switch section",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { rotationZ = if (menuOpen) 180f else 0f },
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    SHARED_SUBPAGES.forEach { tab ->
                        val selected = tab == section
                        DropdownMenuItem(
                            text = {
                                Text(
                                    tab.label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = sharedSubpageIcon(tab),
                                    contentDescription = null,
                                    tint = if (selected) colors.success else scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            trailingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = SharedIcons.Check,
                                        contentDescription = "Selected",
                                        tint = colors.success,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else null,
                            onClick = {
                                menuOpen = false
                                if (!selected) onSelectSection(tab)
                            },
                            modifier = Modifier.testTag("shared_subpage_menu_${tab.key}"),
                        )
                    }
                }
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = appear.value
                    translationY = (1f - appear.value) * -56f
                    val s = 0.97f + 0.03f * appear.value
                    scaleX = s
                    scaleY = s
                },
        ) {
            content()
        }
    }
}

package com.ezfinance.app.ui.feature.plan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalReduceMotion

/**
 * Plan shell: separate hub landing and subpages. Header, dock and the contextual selector
 * live in AppNavHost and read the same [PlanChromeState] via [LocalPlanChrome].
 */
@Composable
fun PlanScreen(
    chrome: PlanChromeState,
    hubContent: @Composable () -> Unit,
    budgetsContent: @Composable (history: Boolean) -> Unit,
    goalsContent: @Composable (savings: Boolean) -> Unit,
    billsContent: @Composable (view: PlanBillsView) -> Unit,
    subscriptionsContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalPlanChrome provides chrome) {
        Box(modifier.fillMaxSize()) {
            if (chrome.page == PlanPage.HUB) {
                hubContent()
            } else {
                key(chrome.page, chrome.billsView) {
                    val reduceMotion = LocalReduceMotion.current
                    val appear = remember { Animatable(if (reduceMotion) 1f else 0f) }
                    LaunchedEffect(Unit) {
                        if (reduceMotion) {
                            appear.snapTo(1f)
                        } else {
                            appear.snapTo(0f)
                            appear.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.78f,
                                    stiffness = Spring.StiffnessLow,
                                ),
                            )
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val t = appear.value
                                alpha = t.coerceIn(0f, 1f)
                                val s = 0.97f + 0.03f * t
                                scaleX = s
                                scaleY = s
                                translationY = (1f - t) * -42.dp.toPx()
                                transformOrigin = TransformOrigin(0.5f, 0f)
                            },
                    ) {
                        when (chrome.page) {
                            PlanPage.BUDGETS -> budgetsContent(false)
                            PlanPage.BUDGET_HISTORY -> budgetsContent(true)
                            PlanPage.GOALS -> goalsContent(false)
                            PlanPage.SAVINGS -> goalsContent(true)
                            PlanPage.BILLS -> billsContent(chrome.billsView)
                            PlanPage.SUBSCRIPTIONS -> subscriptionsContent()
                            PlanPage.HUB -> Unit
                        }
                    }
                }
            }
        }
    }
}

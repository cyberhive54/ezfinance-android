package com.ezfinance.app.ui.feature.plan

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.REDUCED_MOTION_DURATION_MS
import com.ezfinance.app.ui.common.SelectorTrack
import com.ezfinance.app.ui.navigation.PlanTab
import com.ezfinance.app.ui.theme.LocalReduceMotion

/**
 * Plan hub (Navigation v3): one destination hosting Budgets · Goals · Bills ·
 * Subscriptions as selector pills over the existing screens. Only the active tab
 * composes, so its list registers with the scroll chrome (compact dock).
 */
@Composable
fun PlanScreen(
    requestedTab: PlanTab?,
    onRequestedTabConsumed: () -> Unit,
    budgetsContent: @Composable () -> Unit,
    goalsContent: @Composable () -> Unit,
    billsContent: @Composable () -> Unit,
    subscriptionsContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeKey by rememberSaveable {
        mutableStateOf((requestedTab ?: PlanTab.BUDGET).key)
    }
    val activeTab = PlanTab.entries.firstOrNull { it.key == activeKey } ?: PlanTab.BUDGET
    val reduceMotion = LocalReduceMotion.current

    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            activeKey = requestedTab.key
            onRequestedTabConsumed()
        }
    }

    Column(modifier.fillMaxSize()) {
        SelectorTrack(
            options = PlanTab.entries,
            selected = activeTab,
            onSelect = { activeKey = it.key },
            label = { it.label },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 4.dp)
                .testTag("plan_tabs_track"),
        )
        AnimatedContent(
            targetState = activeTab,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                fadeIn(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 180)) togetherWith
                    fadeOut(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 140))
            },
            label = "plan_tab_content",
        ) { tab ->
            when (tab) {
                PlanTab.BUDGET -> budgetsContent()
                PlanTab.GOALS -> goalsContent()
                PlanTab.BILLS -> billsContent()
                PlanTab.SUBSCRIPTIONS -> subscriptionsContent()
            }
        }
    }
}

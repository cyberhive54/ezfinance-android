package com.ezfinance.app.ui.feature.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.HomeSections
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalMinimalMode
import com.ezfinance.app.ui.theme.moveHomeSection

private fun sectionSubtitle(id: String): String = when (id) {
    HomeSections.BALANCE_PULSE -> "Net balance, monthly inflows and outflows"
    HomeSections.WALLETS_STRIP -> "Active wallets with live offline balances"
    HomeSections.QUICK_JUMP -> "Shortcuts to Wallets, Budgets, Goals, Bills, and Subscriptions"
    HomeSections.NEEDS_ATTENTION -> "Upcoming bills, subscriptions, and unsettled shared balances"
    HomeSections.BUDGETS_GOALS -> "Active budget limits and savings goal progress"
    HomeSections.ACTIVITY_FEED -> "Unified stream of personal, transfer, ledger, and split entries"
    else -> HomeSections.subtitle(id)
}

/**
 * Bottom sheet for toggling and reordering Home sections (DESIGN-RULES v2).
 * Uses clear visibility switches and up/down reorder buttons (all >= 48dp touch
 * targets) persisted via ThemeStore.
 */
@Composable
fun CustomizeHomeSheet(
    order: List<String>,
    hidden: Set<String>,
    onOrderChange: (List<String>) -> Unit,
    onHiddenChange: (Set<String>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val minimalMode = LocalMinimalMode.current

    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Customize Home",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    "Show, hide, or reorder your Home sections",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = onReset,
                modifier = Modifier.testTag("customize_reset_button"),
            ) {
                Text("Reset")
            }
        }

        if (minimalMode) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    "Minimal mode is currently on — secondary widgets stay tucked away until you turn Minimal mode off in the sidebar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurface,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            order.forEachIndexed { index, id ->
                val isVisible = id !in hidden
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(scheme.surface)
                        .border(1.dp, scheme.outlineVariant, RoundedCornerShape(16.dp))
                        .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            HomeSections.label(id),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        Text(
                            sectionSubtitle(id),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = { onOrderChange(moveHomeSection(order, id, -1)) },
                        enabled = index > 0,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("customize_up_$id"),
                    ) {
                        Icon(
                            Icons.Filled.KeyboardArrowUp,
                            contentDescription = "Move ${HomeSections.label(id)} up",
                            tint = if (index > 0) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.35f),
                        )
                    }
                    IconButton(
                        onClick = { onOrderChange(moveHomeSection(order, id, +1)) },
                        enabled = index < order.lastIndex,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("customize_down_$id"),
                    ) {
                        Icon(
                            Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Move ${HomeSections.label(id)} down",
                            tint = if (index < order.lastIndex) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.35f),
                        )
                    }
                    Switch(
                        checked = isVisible,
                        onCheckedChange = { checked ->
                            val next = if (checked) hidden - id else hidden + id
                            onHiddenChange(next)
                        },
                        modifier = Modifier.testTag("customize_toggle_$id"),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        TextButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("customize_done_button"),
        ) {
            Text("Done")
        }
        Spacer(Modifier.height(8.dp))
    }
}

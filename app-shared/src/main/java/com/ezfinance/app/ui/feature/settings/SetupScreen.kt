package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.theme.LocalAppColors

/** Setup sub-screen: Apple numbered walkthrough preview + status modal. */
@Composable
fun SetupScreen(modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    var showDemo by remember { mutableStateOf(false) }
    val steps = listOf(
        "Welcome" to "What EZfinance keeps track of, in one screen.",
        "Modules" to "Turn Personal, Ledger and Groups on or off.",
        "Formatting" to "Currency, number and date format defaults.",
        "Done" to "Landing on Home with your first account ready.",
    )
    SettingsList(modifier) {
        item {
            AppleHeroCard(accentColor = colors.accent) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Re-run setup",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    AppleStatusPill(
                        text = "Coming soon",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Replay the first-run walkthrough anytime. Existing records, balances and settings are untouched.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SettingsCardGroup {
                steps.forEachIndexed { index, (title, body) ->
                    if (index > 0) SettingsDivider(startInset = 64.dp)
                    SettingsNavRow(
                        title = title,
                        subtitle = body,
                        tile = {
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.accentStrong,
                                )
                            }
                        },
                        onClick = null,
                    )
                }
            }
        }
        item {
            EZButton("Run setup again", { showDemo = true })
        }
        item {
            SettingsFootnote("The walkthrough replay isn't wired yet — your existing data stays safe either way.")
        }
    }
    if (showDemo) {
        AppleConfirmModal(
            title = "Setup replay coming soon",
            message = "Re-running the Welcome → Modules → Formatting walkthrough will be enabled in a future update without altering any saved records.",
            confirmLabel = "Got it",
            destructive = false,
            onConfirm = { showDemo = false },
            onDismiss = { showDemo = false },
        )
    }
}

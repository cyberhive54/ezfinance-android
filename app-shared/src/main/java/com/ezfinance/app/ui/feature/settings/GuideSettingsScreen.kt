package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.InfoCircleIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.theme.LocalAppColors

private val GUIDE_TOPICS = listOf(
    "Navigation & Core Menus" to "The bottom dock switches between Home, Wallets, Plan, Splits and Insights. The menu button opens the sidebar for Transactions, History, Reports, Categories, Priorities and Export & Import. The bell opens Inbox; the gear opens Settings.",
    "Quick Add, Voice & AutoCapture" to "The dock + opens Quick Add for expenses, income, wallets, budgets, goals, bills, subscriptions and shared splits. AutoCapture reads bank SMS and allowlisted notifications locally, then stages payments in Inbox for one-by-one confirmation.",
    "Munim AI & Edge Gestures" to "Munim is an optional BYOK assistant. When enabled, thin edge handles on the left and right edges swipe in to open the Munim sheet. Nothing is sent unless you configure a provider key.",
    "Dock, Liquid Glass & Visual Styling" to "Choose palette, light/dark/system mode, dock material and shape, puck style and glass blur/rim/tint. Forest Light is the default look; all tokens are shared across modules.",
    "Money Workspaces & Shared Splits" to "Wallets track cash, bank, card and savings balances. Plan covers budgets, goals, bills and subscriptions. Splits groups shared expenses by group and friend, with settle-up and balances per currency.",
    "Offline storage & optional cloud sync" to "EZfinance Open stores everything in local private storage with no INTERNET permission. Export & Backup creates ZIP snapshots you control. Online sync is only available in the paid app.",
    "Privacy, Lock, Updates & Backups" to "Privacy & Lock protects the app with a PIN, security questions and optional biometrics. Privacy Mode masks amounts. Backups and updates are manual and local.",
)

/** App Guide: pending/coming-soon heading, searchable accordion guide. */
@Composable
fun GuideSettingsScreen(modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf<Int?>(null) }
    val q = query.trim().lowercase()
    val topics = GUIDE_TOPICS.mapIndexed { index, pair -> Triple(index, pair.first, pair.second) }
        .filter { t -> q.isEmpty() || "${t.second} ${t.third}".lowercase().contains(q) }

    SettingsList(modifier.testTag("guide_settings_screen")) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleIconBadge(icon = InfoCircleIcon, tint = colors.accentStrong, containerColor = colors.accentSoft, size = 42.dp, iconSize = 22.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        "App Guide",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        "Navigation, features & privacy",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                AppleStatusPill(
                    text = "Pending · Coming soon",
                    color = colors.warning,
                    backgroundColor = colors.warning.copy(alpha = 0.14f),
                )
            }
        }

        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surface)
                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = "Search guide",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            "Search App Guide…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                        cursorBrush = SolidColor(colors.success),
                        modifier = Modifier.fillMaxWidth().testTag("guide_search_input"),
                    )
                }
                if (query.isNotEmpty()) {
                    Pressable(onClick = { query = "" }, modifier = Modifier.testTag("guide_clear_search")) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Clear search",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (topics.isEmpty()) {
            item {
                SettingsInsetCard {
                    Text(
                        "No guide topics match \"${query.trim()}\".",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Try another search or clear the search.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Pressable(onClick = { query = "" }, modifier = Modifier.testTag("guide_clear_search_empty")) {
                        Text(
                            "Clear search",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentStrong,
                        )
                    }
                }
            }
        } else {
            item {
                SettingsCardGroup {
                    topics.forEachIndexed { pos, triple ->
                        val index = triple.first
                        val title = triple.second
                        val body = triple.third
                        if (pos > 0) SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                        val isOpen = expanded == index
                        Pressable(
                            onClick = { expanded = if (isOpen) null else index },
                            modifier = Modifier.testTag("guide_topic_$index"),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.accentSoft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "${index + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.accentStrong,
                                    )
                                }
                                Text(
                                    title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = if (isOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                    contentDescription = if (isOpen) "Collapse" else "Expand",
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (isOpen) {
                            Text(
                                body,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 54.dp, end = 14.dp, bottom = 14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

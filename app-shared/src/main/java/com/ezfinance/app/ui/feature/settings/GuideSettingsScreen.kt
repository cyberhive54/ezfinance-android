package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.InfoCircleIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.theme.LocalAppColors

private data class GuideChapterOutline(
    val id: String,
    val number: String,
    val title: String,
    val summary: String,
    val bullets: List<String>,
)

private val GUIDE_OUTLINE_CHAPTERS = listOf(
    GuideChapterOutline(
        id = "navigation",
        number = "01",
        title = "Navigation & Core Menus",
        summary = "Where every workspace, menu, and shortcut lives.",
        bullets = listOf(
            "Bottom 5-slot dock: Home, Accounts, + Quick Add, Shared, and Insights",
            "Left Sidebar drawer: Budgets, Goals, Bills, Transactions, Ledger, Groups, Reports & Updates",
            "Header shortcuts: Inbox & alerts bell, Settings gear, and long-press quick menu",
        ),
    ),
    GuideChapterOutline(
        id = "capture",
        number = "02",
        title = "Quick Add, Voice & AutoCapture",
        summary = "Fastest ways to log expenses, receipts, and SMS alerts.",
        bullets = listOf(
            "Center + button for instant expense, income, or transfer entry",
            "Voice & Receipt Scan entry sheets with editable parsed amounts",
            "Local SMS & notification detection routed into Inbox for review",
        ),
    ),
    GuideChapterOutline(
        id = "munim",
        number = "03",
        title = "Munim AI & Edge Gestures",
        summary = "Summon Munim from screen edges and manage BYOK keys.",
        bullets = listOf(
            "Pull any direction from Left or Right edge handles across 50% guides",
            "Configure edge color, transparency floor, thickness, height, and vertical placement",
            "Add your own OpenAI / OpenRouter / Gemini / custom HTTPS key stored in Keystore",
        ),
    ),
    GuideChapterOutline(
        id = "customisation",
        number = "04",
        title = "Dock, Liquid Glass & Visual Styling",
        summary = "Tune the dock, theme palettes, borders, and dark/AMOLED modes.",
        bullets = listOf(
            "6 dock materials (Liquid glass to Opaque), Rounded vs Squircle shape, and Puck styles",
            "Outer dock & puck border thickness/opacity with dual-mode Light/Dark preview",
            "Custom Home section ordering, density mode, and minimal focus mode",
        ),
    ),
    GuideChapterOutline(
        id = "finance",
        number = "05",
        title = "Money Workspaces & Shared Splits",
        summary = "How balances, multi-currency accounts, groups, and bills stay accurate.",
        bullets = listOf(
            "Wallets & Accounts separated cleanly per currency without forced conversions",
            "Contacts Ledger & Shared Groups for split bills and one-tap settlements",
            "Budgets, Savings Goals, Recurring Bills, and CSV/PDF export tools",
        ),
    ),
    GuideChapterOutline(
        id = "supabase",
        number = "06",
        title = "Offline storage & optional cloud sync",
        summary = "Stay on your phone or connect optional cloud sync.",
        bullets = listOf(
            "Works right on your phone with zero sign-in required",
            "Step-by-step Supabase project URL, anon key, and SQL schema checklist",
            "Row-level security (RLS) sync rules and conflict handling overview",
        ),
    ),
    GuideChapterOutline(
        id = "security_updates",
        number = "07",
        title = "Privacy, Lock, Updates & Backups",
        summary = "Keep data protected, updated, and safely backed up.",
        bullets = listOf(
            "4 or 6-digit PIN lock, biometric unlock, and 10+ security questions recovery",
            "Privacy Mode balance masking & screenshot protection",
            "In-app verified GitHub updates, What's New history, and ZIP/CSV backups",
        ),
    ),
)

private val PLANNED_GUIDE_EXTRAS = listOf(
    "Interactive Screen Highlights",
    "Direct Jump-to-Setting Links",
    "Supabase SQL Checklist",
    "Quick Visual Cards",
)

/** Outline of the upcoming in-app App Guide inside Settings → Support. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuideSettingsScreen(modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var expandedId by remember { mutableStateOf<String?>("navigation") }

    SettingsList(modifier.testTag("guide_settings_screen")) {
        item {
            AppleHeroCard(accentColor = colors.accent) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppleIconBadge(
                        icon = InfoCircleIcon,
                        tint = colors.accentStrong,
                        containerColor = colors.accentSoft,
                        size = 42.dp,
                        iconSize = 22.dp,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            "App Guide",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        Text(
                            "Structured outline · full guide coming next",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    AppleStatusPill(
                        text = "Coming soon",
                        color = colors.warning,
                        backgroundColor = colors.warning.copy(alpha = 0.14f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Explore the planned chapters below. Once core screens and Supabase flows are finalized, each chapter will expand with visual walkthroughs and direct shortcuts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        item { AppleSectionHeader(title = "Guide outline") }

        item {
            SettingsCardGroup {
                GUIDE_OUTLINE_CHAPTERS.forEachIndexed { index, chapter ->
                    if (index > 0) SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                    val expanded = expandedId == chapter.id
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Pressable(
                            onClick = { expandedId = if (expanded) null else chapter.id },
                            modifier = Modifier.testTag("guide_chapter_${chapter.id}"),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.accentSoft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        chapter.number,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.accentStrong,
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        chapter.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                    )
                                    Text(
                                        chapter.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                AppleStatusPill(
                                    text = "Coming soon",
                                    color = colors.warning,
                                    backgroundColor = colors.warning.copy(alpha = 0.14f),
                                )
                                Icon(
                                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                    contentDescription = if (expanded) "Collapse" else "Expand",
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        if (expanded) {
                            Spacer(Modifier.height(10.dp))
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(scheme.surfaceVariant.copy(alpha = 0.42f))
                                    .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    "What this chapter will cover",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.accentStrong,
                                )
                                chapter.bullets.forEach { bullet ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            "•",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.accentStrong,
                                        )
                                        Text(
                                            bullet,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { AppleSectionHeader(title = "Upcoming interactive options") }
        item {
            SettingsInsetCard {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PLANNED_GUIDE_EXTRAS.forEach { label ->
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(scheme.surfaceVariant.copy(alpha = 0.5f))
                                .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurface,
                            )
                            Text(
                                "· Soon",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.warning,
                            )
                        }
                    }
                }
            }
        }
    }
}

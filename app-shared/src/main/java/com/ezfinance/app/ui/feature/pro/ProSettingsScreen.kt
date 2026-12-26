package com.ezfinance.app.ui.feature.pro

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.premium.PremiumRuntime
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.feature.settings.SettingsCardGroup
import com.ezfinance.app.ui.feature.settings.SettingsList
import com.ezfinance.app.ui.theme.LocalAppColors

/**
 * EZfinance Open's "EZfinance Pro" screen.
 *
 * The OSS edition is always the Free tier and never talks to billing or the network.
 * This screen states that plainly and offers the two official ways to get the paid app:
 * Google Play (EZfinance) and the public GitHub releases page (Direct APK).
 */
@Composable
internal fun OssProSettingsScreen(
    @Suppress("UNUSED_PARAMETER") onOpenCloudSync: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val links = PremiumRuntime.upgradeLinks()
    val openUrl = { url: String ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
        Unit
    }

    SettingsList(modifier) {
        item {
            AppleHeroCard(accentColor = colors.accent) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppleIconBadge(
                        icon = SparkleIcon,
                        tint = colors.accentStrong,
                        containerColor = colors.accentSoft,
                        size = 44.dp,
                        iconSize = 22.dp,
                    )
                    Column(Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "EZfinance Pro",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            AppleStatusPill(
                                text = "Free edition",
                                color = colors.accentStrong,
                                backgroundColor = colors.accentSoft,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "You are using EZfinance Open - free, offline and open source.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item { AppleSectionHeader(title = "What EZfinance Pro adds") }
        item {
            SettingsCardGroup {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    defaultProBenefits.forEach { line ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text("•", color = colors.accentStrong, fontWeight = FontWeight.Bold)
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        item { AppleSectionHeader(title = "Get the paid app") }
        item {
            SettingsCardGroup {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "EZfinance Open has no billing, no accounts and no internet permission. Install the separate paid app to unlock Pro - your local Open data stays here and can be exported any time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    EZButton(
                        text = "Get EZfinance Pro",
                        onClick = { openUrl(links.playStoreUrl) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pro_get_play"),
                    )
                    AppleSecondaryButton(
                        text = "Direct APK from GitHub",
                        onClick = { openUrl(links.githubReleasesUrl) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pro_get_github"),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Google Play: ${links.playStoreUrl}\nGitHub releases: ${links.githubReleasesUrl}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item { AppleSectionHeader(title = "About this edition") }
        item {
            SettingsCardGroup {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "EZfinance Open is licensed under Apache-2.0. It keeps the full local-first bookkeeping experience: accounts, ledger, splits, budgets, goals, bills, subscriptions, reports, exports and encrypted backups. Free-tier limits still apply to Pro-only local tools.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun ProSettingsScreen(
    onOpenCloudSync: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val paid = PlatformRuntime.backendOrNull()?.ui?.proSettingsScreen
    if (paid != null) {
        paid(onOpenCloudSync, modifier)
    } else {
        OssProSettingsScreen(onOpenCloudSync, modifier)
    }
}

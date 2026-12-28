package com.ezfinance.app.ui.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.BuildConfig
import com.ezfinance.app.R
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.CloudIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.InfoCircleIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.common.ShieldIcon
import com.ezfinance.app.ui.theme.LocalAppColors

private const val REPO_URL = "https://github.com/cyberhive54/ezfinance-android"
private const val RELEASES_URL = "https://github.com/cyberhive54/Ezfinance-android-releases"
private const val BUG_URL = "https://github.com/cyberhive54/ezfinance-android/issues/new?labels=bug"
private const val FEATURE_URL = "https://github.com/cyberhive54/ezfinance-android/issues/new?labels=enhancement"
private const val WEBSITE_URL = "https://github.com/cyberhive54/ezfinance-android"
private const val POLICY_VERSION = "v1.0"
private const val POLICY_UPDATED = "27 Dec 2026"

private fun openExternal(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private val FAQ_ITEMS = listOf(
    "How do balances work?" to "Every account, contact and group balance comes from one shared engine over your ledger entries, per currency. Nothing is rounded across currencies - unconverted totals stay visibly unconverted instead of silently pretending to be 1:1.",
    "Where does my data live?" to "Everything stays privately on your phone. EZfinance Open has no accounts, no cloud sync and no network permission. Use Settings > Data > Export, Backup & Reset to save your own backups wherever you choose.",
    "How do I back up or export?" to "Settings > Data > Export, Backup & Reset builds a ZIP snapshot with your data. Save it somewhere you control, then Import replays CSVs through the wizard.",
    "Does EZfinance Open need the internet?" to "No. The open-source edition is strictly offline and does not request the INTERNET permission. Online features such as cloud sync, online groups and support live in the paid EZfinance app.",
    "What is AutoCapture and how does it work?" to "AutoCapture reads bank/UPI SMS and notifications from apps you allow, entirely on this phone. Detected payments are staged in Inbox; nothing is saved until you review and confirm it.",
    "Does the app show ads or track me?" to "No. EZfinance Open has no ads, no analytics and no tracking SDKs, and it does not request the INTERNET permission. Your data never leaves this phone.",
    "What happens if I uninstall EZfinance Open?" to "Uninstalling removes the app's private storage, including wallets, transactions, budgets and attachments. Export a backup first from Settings > Data > Export, Backup & Reset and keep it somewhere safe.",
    "Can I use more than one currency?" to "Yes. Wallets, budgets and groups can each have their own currency. Totals stay per currency instead of being silently rounded into one number.",
    "How do I update the app?" to "Open Settings > Help & About > About and tap App updates to open GitHub Releases, then install the APK manually. EZfinance Open never downloads updates automatically.",
    "I forgot my PIN. Am I locked out?" to "No. Tap Forgot PIN on the lock screen to recover access using 2 of your security questions, or choose Wipe all app data to start fresh.",
)

@Composable
fun HelpCentreScreen(
    onOpenSupportCentre: () -> Unit = {},
    onOpenGuide: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var expanded by remember { mutableStateOf<Int?>(null) }

    SettingsList(modifier.testTag("help_centre_screen")) {
        item { AppleSectionHeader(title = "App Guide") }
        item {
            SettingsInsetCard {
                AppleListRow(
                    title = "App Guide",
                    subtitle = "Navigation, features & privacy",
                    leading = { AppleIconBadge(icon = InfoCircleIcon) },
                    showChevron = true,
                    onClick = onOpenGuide,
                    modifier = Modifier.testTag("help_open_guide"),
                )
            }
        }

        item { AppleSectionHeader(title = "Frequently asked") }
        item {
            SettingsInsetCard {
                FAQ_ITEMS.forEachIndexed { index, (question, answer) ->
                    if (index > 0) SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                    val isOpen = expanded == index
                    Pressable(
                        onClick = { expanded = if (isOpen) null else index },
                        modifier = Modifier.testTag("help_faq_$index"),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                question,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = if (isOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = if (isOpen) "Collapse" else "Expand",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (isOpen) {
                        Text(
                            answer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                }
            }
        }

        item { AppleSectionHeader(title = "GitHub") }
        item {
            SettingsInsetCard {
                AppleListRow(
                    title = "Report issue on GitHub",
                    subtitle = "Open a bug report in the public repository",
                    leading = { AppleIconBadge(icon = InfoCircleIcon) },
                    trailing = {
                        Text(
                            "\u2197",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.accentStrong,
                        )
                    },
                    onClick = { openExternal(context, BUG_URL) },
                    modifier = Modifier.testTag("help_report_issue"),
                )
                SettingsDivider(startInset = 64.dp)
                AppleListRow(
                    title = "Request a feature on GitHub",
                    subtitle = "Share an idea in the public repository",
                    leading = { AppleIconBadge(icon = CloudIcon) },
                    trailing = {
                        Text(
                            "\u2197",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.accentStrong,
                        )
                    },
                    onClick = { openExternal(context, FEATURE_URL) },
                    modifier = Modifier.testTag("help_request_feature"),
                )
            }
        }
    }
}

@Composable
fun AboutScreen(
    onOpenPolicy: () -> Unit,
    onOpenLicences: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    SettingsList(modifier.testTag("about_screen")) {
        item {
            AppleHeroCard(accentColor = colors.accent) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = "EZfinance Open",
                        modifier = Modifier.size(72.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "EZfinance Open",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    AppleStatusPill(
                        text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        color = colors.accentStrong,
                        backgroundColor = colors.accentSoft,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Offline-first personal, ledger and group finances with one precision balance engine. Open source under Apache-2.0.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            SettingsCardGroup {
                AppleListRow(
                    title = "App updates",
                    subtitle = "GitHub Releases",
                    leading = { AppleIconBadge(icon = CloudIcon, tint = colors.accentStrong, containerColor = colors.accentSoft) },
                    trailing = {
                        Text("\u2197", style = MaterialTheme.typography.titleMedium, color = colors.accentStrong)
                    },
                    onClick = { openExternal(context, RELEASES_URL) },
                    modifier = Modifier.testTag("about_app_updates"),
                )
                SettingsDivider(startInset = 64.dp)
                AppleListRow(
                    title = "Privacy Policy",
                    subtitle = "$POLICY_VERSION - Updated $POLICY_UPDATED",
                    leading = { AppleIconBadge(icon = ShieldIcon, tint = colors.accentStrong, containerColor = colors.accentSoft) },
                    showChevron = true,
                    onClick = onOpenPolicy,
                    modifier = Modifier.testTag("about_privacy_policy"),
                )
                SettingsDivider(startInset = 64.dp)
                AppleListRow(
                    title = "Open-source licences",
                    subtitle = "Libraries, notices & licence texts",
                    leading = { AppleIconBadge(icon = ReceiptIcon, tint = colors.warning, containerColor = colors.warning.copy(alpha = 0.14f)) },
                    showChevron = true,
                    onClick = onOpenLicences,
                    modifier = Modifier.testTag("about_licences"),
                )
            }
        }
        item {
            AppleHeroCard(accentColor = colors.accent) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppleIconBadge(icon = InfoCircleIcon, tint = colors.accentStrong, containerColor = colors.accentSoft)
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Open source",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "Apache-2.0 - public repository",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppleStatusPill(
                        text = "Open source",
                        color = colors.accentStrong,
                        backgroundColor = colors.accentSoft,
                    )
                }
                Spacer(Modifier.height(10.dp))
                AppleSecondaryButton(
                    text = "Source code \u2197",
                    onClick = { openExternal(context, REPO_URL) },
                    modifier = Modifier.fillMaxWidth().testTag("about_source_code"),
                )
            }
        }
    }
}

private val POLICY_SECTIONS = listOf(
    "The short version" to "EZfinance Open keeps your money data on your phone. There is no account, no cloud sync, no advertising and no tracking.",
    "What stays on your phone" to "Your wallets, transactions, budgets, goals, bills, subscriptions, shared groups, contacts, receipts, profile photo, categories and preferences are stored in the app's private storage on this device.",
    "Permissions we ask for" to "SMS access powers AutoCapture (optional). Notification access lets AutoCapture read payment notifications from apps you choose (optional). Notifications show local alerts. Microphone is used for optional voice entry. Biometrics is used for optional app unlock. Denying an optional permission only disables that feature.",
    "AutoCapture" to "With your permission, EZfinance Open reads bank/UPI SMS and notifications from allowlisted apps on this device to suggest payments in Inbox. Nothing is saved until you confirm it, and nothing is uploaded.",
    "Exports, backups and external links" to "Exports and backups are created only when you ask and are saved wherever you choose. EZfinance Open does not request the INTERNET permission. Links to our website or GitHub open in your browser and are handled by your browser and those websites.",
    "Open source" to "The code for EZfinance Open is open source under Apache-2.0. You can inspect, audit and build it yourself.",
    "Changes to this policy" to "If this policy changes, the policy version and updated date inside the app will change too. You can always read the latest version on the website.",
    "Questions?" to "Open an issue on GitHub or read the source code. EZfinance Open is provided as-is under the Apache-2.0 licence.",
)

@Composable
fun PrivacyPolicyScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    SettingsList(modifier.testTag("privacy_policy_screen")) {
        item {
            SettingsInsetCard {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Privacy Policy",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    AppleStatusPill(
                        text = POLICY_VERSION,
                        color = colors.accentStrong,
                        backgroundColor = colors.accentSoft,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Updated $POLICY_UPDATED",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                POLICY_SECTIONS.forEach { (title, body) ->
                    PolicySection(title, body)
                }
                if (true) {
                    Pressable(
                        onClick = { openExternal(context, REPO_URL) },
                        modifier = Modifier.padding(top = 6.dp).testTag("policy_open_source"),
                    ) {
                        Text(
                            "open source \u2197",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentStrong,
                        )
                    }
                }
            }
        }
        item {
            SettingsInsetCard {
                AppleListRow(
                    title = "View latest policy on website",
                    subtitle = "Policy version $POLICY_VERSION",
                    leading = { AppleIconBadge(icon = CloudIcon) },
                    showChevron = true,
                    onClick = { openExternal(context, WEBSITE_URL) },
                    modifier = Modifier.testTag("policy_website"),
                )
            }
        }
    }
}

@Composable
private fun PolicySection(title: String, body: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
    Text(
        body,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

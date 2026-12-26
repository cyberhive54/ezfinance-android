package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.Image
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.BuildConfig
import com.ezfinance.app.R
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.common.ShieldIcon
import com.ezfinance.app.ui.theme.LocalAppColors

private val FAQ_ITEMS = listOf(
    "How do balances work?" to "Every account, contact and group balance comes from one shared engine over your ledger entries, per currency. Nothing is rounded across currencies — unconverted totals stay visibly unconverted instead of silently pretending to be 1:1.",
    "Where does my data live?" to "Everything stays privately on your phone. EZfinance Open has no accounts, no cloud sync and no network permission. Use Settings → Export & Backup to save your own encrypted copies wherever you choose.",
    "How do I back up or export?" to "Settings → Export & Backup builds the same ZIP as Reports → Export: personal.csv, ledger.csv, groups.csv and snapshot.json. Save it somewhere you control, then Import replays CSVs through the wizard.",
    "Does EZfinance Open need the internet?" to "No. The open-source edition is strictly offline and does not request the INTERNET permission. Online features such as cloud sync, online groups and support live in the paid EZfinance app.",
    "I forgot my PIN. Am I locked out?" to "No. Tap Forgot PIN on the lock screen to recover access using 2 of your security questions, or choose Wipe all app data to start fresh.",
)

@Composable
fun HelpCentreScreen(
    onOpenSupportCentre: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val online = PlatformRuntime.isOnlineAvailable()
    var expanded by remember { mutableStateOf<Int?>(0) }
    val colors = LocalAppColors.current
    SettingsList(modifier) {
        item { AppleSectionHeader(title = "Frequently asked") }
        item {
            SettingsInsetCard {
                FAQ_ITEMS.forEachIndexed { index, (question, answer) ->
                    if (index > 0) SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                    Pressable(onClick = { expanded = if (expanded == index) null else index }) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                question,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                if (expanded == index) "-" else "+",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                        }
                    }
                    if (expanded == index) {
                        Text(
                            answer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                }
            }
        }
        if (online) {
            item { AppleSectionHeader(title = "Contact support") }
            item {
                AppleHeroCard(accentColor = colors.accent) {
                    Text(
                        "Support Centre",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Create a request, track replies in one thread, and attach a screenshot. Replies arrive in-app and as notifications.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    EZButton(
                        text = "Open Support Centre",
                        onClick = onOpenSupportCentre,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            item { AppleSectionHeader(title = "Community") }
            item {
                AppleHeroCard(accentColor = colors.accent) {
                    Text(
                        "EZfinance is open source",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Report bugs, request features or read the source at github.com/cyberhive54/ezfinance-android. This offline edition never sends data anywhere.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
    val colors = LocalAppColors.current
    SettingsList(modifier) {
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
                    title = "Privacy Policy",
                    subtitle = "How your local data is handled",
                    leading = { AppleIconBadge(icon = ShieldIcon) },
                    showChevron = true,
                    onClick = onOpenPolicy,
                )
                SettingsDivider(startInset = 64.dp)
                AppleListRow(
                    title = "Open-source licences",
                    subtitle = "Third-party libraries and notices",
                    leading = { AppleIconBadge(icon = ReceiptIcon, tint = colors.warning, containerColor = colors.warning.copy(alpha = 0.14f)) },
                    showChevron = true,
                    onClick = onOpenLicences,
                )
            }
        }
    }
}

@Composable
fun PrivacyPolicyScreen(modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    SettingsList(modifier) {
        item {
            SettingsInsetCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Privacy Policy",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    AppleStatusPill(
                        text = "Open edition",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "EZfinance Open is a strictly offline application. It does not request the INTERNET permission and contains no analytics, advertising or tracking SDKs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.warning,
                )
                Spacer(Modifier.height(12.dp))
                PolicySection(
                    "Your data stays on your device",
                    "Accounts, transactions, budgets, goals, bills, subscriptions, contacts, groups and attachments are stored only in the app's private storage on this device. Nothing is uploaded anywhere.",
                )
                PolicySection(
                    "No accounts or cloud sync",
                    "This edition has no sign-in, no cloud backup and no online groups. You control exports and backups yourself through Settings → Export & Backup.",
                )
                PolicySection(
                    "Photos and attachments",
                    "Receipt images, screenshots and profile photos are processed and stored locally on your device. They are never uploaded.",
                )
                PolicySection(
                    "AutoCapture (SMS and notifications)",
                    "With your permission, the app scans SMS on this device and listens to notifications from apps you enable, parsing payment details locally to suggest entries in Inbox.",
                )
                PolicySection(
                    "Device security features",
                    "The optional PIN lock is stored on this device as a salted hash. Privacy Mode masks amounts on screen, and screenshot blocking protects lock/PIN screens.",
                )
                PolicySection(
                    "Exports and backups",
                    "Export ZIP files and .ezbackup archives are created on your request and saved locally where you choose. You are responsible for keeping those files safe.",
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

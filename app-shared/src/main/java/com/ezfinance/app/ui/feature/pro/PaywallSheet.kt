package com.ezfinance.app.ui.feature.pro

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.premium.PremiumRuntime
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.GlassDialog
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.theme.LocalAppColors

/**
 * EZfinance Open paywall: explains the Pro feature, then points to the paid app.
 *
 * The open-source build has no billing SDK and no network permission. "Get EZfinance Pro"
 * opens the Play Store listing, and a secondary action opens the public GitHub releases
 * page (for the Direct build). Nothing is purchased inside this app.
 */
@Composable
internal fun OssPaywallSheet(
    request: PaywallRequest,
    onDismiss: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenCloudSync: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onOpenProScreen: () -> Unit = {},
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
        onDismiss()
    }
    Dialog(onDismissRequest = onDismiss) {
        GlassDialog(
            modifier = modifier
                .fillMaxWidth()
                .testTag("paywall_sheet"),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppleIconBadge(
                    icon = SparkleIcon,
                    tint = colors.accentStrong,
                    containerColor = colors.accentSoft,
                    size = 44.dp,
                    iconSize = 22.dp,
                    cornerRadius = 14.dp,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = request.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = request.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                ) {
                    request.benefits.forEach { line ->
                        Text(
                            "• $line",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "This is EZfinance Open, the offline free edition. Pro features live in the separate paid app (${links.paidAppName}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(14.dp))
                EZButton(
                    text = "Get EZfinance Pro",
                    onClick = { openUrl(links.playStoreUrl) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paywall_get_pro"),
                )
                Spacer(Modifier.height(8.dp))
                AppleSecondaryButton(
                    text = "Direct APK from GitHub",
                    onClick = { openUrl(links.githubReleasesUrl) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paywall_github_releases"),
                )
                Spacer(Modifier.height(8.dp))
                AppleSecondaryButton(
                    text = "Not now",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun PaywallSheet(
    request: PaywallRequest,
    onDismiss: () -> Unit,
    onOpenCloudSync: () -> Unit = {},
    onOpenProScreen: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val paid = PlatformRuntime.backendOrNull()?.ui?.paywallSheet
    if (paid != null) {
        paid(request, onDismiss, onOpenCloudSync, onOpenProScreen, modifier)
    } else {
        OssPaywallSheet(request, onDismiss, onOpenCloudSync, onOpenProScreen, modifier)
    }
}

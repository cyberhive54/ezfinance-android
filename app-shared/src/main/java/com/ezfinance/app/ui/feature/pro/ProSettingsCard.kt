package com.ezfinance.app.ui.feature.pro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.entitlement.TierSnapshot
import com.ezfinance.app.domain.tier.EffectiveAccess
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.theme.LocalAppColors

/**
 * Settings root card for EZfinance Pro: shows live status, renewal/trial date
 * and opens the Pro screen. Before the cache resolves it shows a neutral
 * "Checking your plan…" line instead of flashing a Free paywall prompt.
 */
@Composable
fun ProSettingsCard(
    snapshot: TierSnapshot,
    access: EffectiveAccess,
    signedIn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val headline = entitlementHeadline(access, snapshot)
    val detail = entitlementDetail(access, snapshot, signedIn)
    Pressable(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_pro_card")
            .semantics(mergeDescendants = true) {},
    ) {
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
                    size = 40.dp,
                    iconSize = 20.dp,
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
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (snapshot.loaded && access.isPro) ProBadge()
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (snapshot.loaded && access.isPro) colors.accentStrong else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (snapshot.loaded) {
                    AppleStatusPill(
                        text = if (access.isPro) "Manage" else "See plans",
                        color = colors.accentStrong,
                        backgroundColor = colors.accentSoft,
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

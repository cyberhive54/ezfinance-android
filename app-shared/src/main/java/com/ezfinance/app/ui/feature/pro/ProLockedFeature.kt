package com.ezfinance.app.ui.feature.pro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ezfinance.app.domain.tier.Feature
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.theme.LocalAppColors

/**
 * Full-screen Pro preview for built-but-locked destinations (e.g. Reports).
 * Shows the Pro pill, a short honest description and one contextual paywall CTA.
 */
@Composable
fun ProLockedFeature(
    feature: Feature,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val request = paywallFor(feature)
    val paywallLauncher = LocalPaywallLauncher.current
    val colors = LocalAppColors.current
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 10.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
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
                    size = 44.dp,
                    iconSize = 22.dp,
                )
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = request.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        ProBadge()
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = request.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        AppleGroupedCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                request.benefits.forEach { line ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text("•", color = colors.accentStrong, fontWeight = FontWeight.Bold)
                        Text(
                            line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        Text(
            "Free keeps basic Insights, all transactions, raw CSV/JSON/ZIP export and every local-only feature.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        EZButton(
            text = "See Pro plans",
            onClick = { paywallLauncher(request) },
        )
        AppleSecondaryButton(text = "Back", onClick = onBack)
    }
}

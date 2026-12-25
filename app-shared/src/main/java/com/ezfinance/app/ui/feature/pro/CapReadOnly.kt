package com.ezfinance.app.ui.feature.pro

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.domain.tier.EffectiveAccess
import com.ezfinance.app.domain.tier.readOnlyIds
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.theme.LocalAppColors

/**
 * Newest excess active items are read-only while over the Free cap. Archive and
 * delete stay available; the remaining oldest items stay editable.
 */
fun readOnlyCapIds(
    access: EffectiveAccess,
    kind: CapKind,
    idsOldestFirst: List<String>,
): Set<String> = readOnlyIds(idsOldestFirst, access.limitFor(kind))

@Composable
fun CapReadOnlyPill(modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    AppleStatusPill(
        text = "Read-only",
        modifier = modifier.testTag("cap_read_only_pill"),
        color = colors.warning,
        backgroundColor = colors.warning.copy(alpha = 0.14f),
    )
}

/** Explains why an over-cap item cannot be edited; never blocks archive or delete. */
@Composable
fun CapReadOnlyNotice(modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    AppleGroupedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cap_read_only_notice"),
        contentPadding = 12.dp,
    ) {
        Column(modifier = Modifier.padding(2.dp)) {
            Text(
                text = "Read-only while over the Free limit",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.warning,
            )
            Text(
                text = "Archive or delete a newer item, or upgrade to EZfinance Pro, to edit this again.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

package com.ezfinance.app.ui.feature.pro

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.GlassDialog
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.theme.LocalAppColors

/**
 * Non-destructive cap prompt. Explains the Free allowance, says existing items
 * are never deleted, and offers Pro without trapping the user.
 */
@Composable
fun CapLimitDialog(
    kind: CapKind,
    limit: Int?,
    onUpgrade: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val copy = capLimitCopy(kind, limit)
    val colors = LocalAppColors.current
    Dialog(onDismissRequest = onDismiss) {
        GlassDialog(
            modifier = modifier
                .fillMaxWidth()
                .testTag("cap_limit_dialog"),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(4.dp),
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
                    text = copy.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = copy.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                EZButton(text = copy.actionLabel, onClick = onUpgrade)
                Spacer(Modifier.height(8.dp))
                AppleSecondaryButton(text = "Not now", onClick = onDismiss)
            }
        }
    }
}

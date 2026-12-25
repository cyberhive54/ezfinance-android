package com.ezfinance.app.ui.feature.pro

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule

/**
 * Small, non-interactive "Pro" pill. Accent colour is reserved for state, so
 * the pill only appears next to Pro-locked controls or an active Pro status.
 */
@Composable
fun ProBadge(
    modifier: Modifier = Modifier,
    label: String = "Pro",
) {
    val colors = LocalAppColors.current
    Box(
        modifier
            .clip(Capsule())
            .background(colors.accentSoft)
            .border(1.dp, colors.accent.copy(alpha = 0.35f), Capsule())
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .clearAndSetSemantics { contentDescription = "EZfinance Pro" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = colors.accentStrong,
            maxLines = 1,
        )
    }
}

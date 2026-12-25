package com.ezfinance.app.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.ezfinance.app.ui.theme.StandardGlassPrefs
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.Capsule

/**
 * Shared surface wrappers aligned with Apple Design System + Kyant Liquid Glass policy:
 *  - chrome, sheets, dialogs, and summary KPI cards refract;
 *  - cards inside scrolling lists, fields, and buttons stay solid semantic surfaces with hairline rims.
 */

private val CardShape = RoundedCornerShape(20.dp)
private val ControlShape = RoundedCornerShape(14.dp)
private val DialogShape = RoundedCornerShape(24.dp)
private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

private val scrim: Color
    @Composable get() = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)

@Composable
private fun AmbientGround() {
    val colors = LocalAppColors.current
    val bg = MaterialTheme.colorScheme.background
    Box(
        Modifier
            .fillMaxSize()
            .background(bg)
            .background(
                Brush.verticalGradient(
                    listOf(colors.accentSoft.copy(alpha = 0.35f), Color.Transparent),
                ),
            ),
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val pad = LocalAppSpacing.current.cardPad
    Column(
        modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), CardShape)
            .padding(pad),
        content = content,
    )
}

@Composable
fun GlassSummaryCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    val pad = LocalAppSpacing.current.cardPad
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) { AmbientGround() }
        GlassSurface(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = CardShape,
            glassPrefsOverride = StandardGlassPrefs,
        ) {
            Column(
                Modifier
                    .padding(1.dp)
                    .clip(CardShape)
                    .background(scrim)
                    .padding(pad),
                content = content,
            )
        }
    }
}

enum class GlassButtonKind { Primary, Secondary }

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: GlassButtonKind = GlassButtonKind.Primary,
    enabled: Boolean = true,
) {
    val fill = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant
        kind == GlassButtonKind.Primary -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        kind == GlassButtonKind.Primary -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = if (kind == GlassButtonKind.Primary && enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    }
    Pressable(onClick = onClick, modifier = modifier, enabled = enabled) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(ControlShape)
                .background(fill)
                .border(1.dp, borderColor, ControlShape)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun GlassPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    badge: Int? = null,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val fill by animateColorAsState(
        targetValue = when {
            !enabled -> scheme.surfaceVariant
            selected -> colors.accentSoft
            else -> scheme.surface
        },
        label = "pill-fill",
    )
    val borderColor by animateColorAsState(
        targetValue = if (enabled && selected) colors.accent else scheme.outlineVariant.copy(alpha = 0.65f),
        label = "pill-border",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (enabled && selected) 1.5.dp else 1.dp,
        label = "pill-border-width",
    )
    Pressable(
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected && enabled },
        enabled = enabled,
    ) {
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clip(Capsule())
                .background(fill)
                .border(borderWidth, borderColor, Capsule())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected && enabled) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        !enabled -> scheme.onSurfaceVariant.copy(alpha = 0.5f)
                        selected -> colors.accentStrong
                        else -> scheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
                if (badge != null && badge > 0) {
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Box(
                        Modifier
                            .heightIn(min = 20.dp)
                            .clip(Capsule())
                            .background(if (selected) colors.accent else scheme.surfaceVariant)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (badge > 99) "99+" else badge.toString(),
                            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GlassSheet(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) { AmbientGround() }
        GlassSurface(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = SheetShape,
            glassPrefsOverride = StandardGlassPrefs,
        ) {
            Column(
                Modifier
                    .padding(1.dp)
                    .clip(SheetShape)
                    .background(scrim)
                    .padding(18.dp),
                content = content,
            )
        }
    }
}

@Composable
fun GlassDialog(
    modifier: Modifier = Modifier,
    shape: Shape = DialogShape,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    Box(modifier) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) { AmbientGround() }
        GlassSurface(
            backdrop = backdrop,
            modifier = Modifier,
            shape = shape,
            glassPrefsOverride = StandardGlassPrefs,
        ) {
            Column(
                Modifier
                    .padding(1.dp)
                    .clip(shape)
                    .background(scrim)
                    .padding(18.dp),
                content = content,
            )
        }
    }
}

@Composable
fun GlassField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    singleLine: Boolean = true,
    password: Boolean = false,
) {
    EZField(
        label = label,
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        error = error,
        singleLine = singleLine,
        password = password,
    )
}

@Composable
fun GlassRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

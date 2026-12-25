package com.ezfinance.app.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.kyant.shapes.Capsule

/** Shared tabular numeral style for all monetary figures, counters, and progress labels. */
val AppleTnumStyle: TextStyle = TextStyle(fontFeatureSettings = "tnum")

/** Sentence-case Apple-style section header sitting cleanly above an inset grouped card. */
@Composable
fun AppleSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingLabel: String? = null,
    onTrailingClick: (() -> Unit)? = null,
) {
    val colors = LocalAppColors.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailingLabel != null && onTrailingClick != null) {
            Pressable(
                onClick = onTrailingClick,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Box(
                    Modifier
                        .clip(Capsule())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = trailingLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentStrong,
                    )
                }
            }
        }
    }
}

/** Apple iOS-style inset grouped card: 20dp corners, solid surface, hairline 1dp border. */
@Composable
fun AppleGroupedCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = LocalAppSpacing.current.cardPad,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape)
            .padding(contentPadding),
        content = content,
    )
}

/** Apple iOS-style grouped list container without inner horizontal padding so dividers align cleanly. */
@Composable
fun AppleGroupedList(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape),
        content = content,
    )
}

/** Apple Wallet / Health hero card with subtle radial/vertical top accent wash inside a crisp card. */
@Composable
fun AppleHeroCard(
    modifier: Modifier = Modifier,
    accentColor: Color = LocalAppColors.current.accent,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val spacing = LocalAppSpacing.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .background(
                Brush.verticalGradient(
                    listOf(
                        accentColor.copy(alpha = 0.11f),
                        accentColor.copy(alpha = 0.03f),
                        Color.Transparent,
                    ),
                ),
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), shape)
            .padding(spacing.cardPad),
        content = content,
    )
}

/** Apple Settings / Wallet rounded-square icon badge. */
@Composable
fun AppleIconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = LocalAppColors.current.accentStrong,
    containerColor: Color = LocalAppColors.current.accentSoft,
    size: Dp = 36.dp,
    iconSize: Dp = 19.dp,
    cornerRadius: Dp = 10.dp,
    contentDescription: String? = null,
) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(containerColor)
            .border(0.75.dp, tint.copy(alpha = 0.16f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** Apple Settings-style hairline divider indented past the icon badge by default. */
@Composable
fun AppleHairlineDivider(
    modifier: Modifier = Modifier,
    startInset: Dp = 64.dp,
    endInset: Dp = 16.dp,
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startInset, end = endInset),
        thickness = 0.7.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f),
    )
}

/** Apple grouped row with optional leading badge, subtitle, pill badge, and chevron. */
@Composable
fun AppleListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    badge: String? = null,
    showChevron: Boolean = false,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
) {
    val rowContent: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (leading != null) {
                leading()
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (badge != null) {
                AppleStatusPill(
                    text = badge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
            if (trailing != null) {
                trailing()
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    if (onClick != null) {
        Pressable(onClick = onClick, modifier = modifier.fillMaxWidth()) {
            rowContent()
        }
    } else {
        Box(modifier.fillMaxWidth()) { rowContent() }
    }
}

/** Compact capsule status badge with tabular numeral support. */
@Composable
fun AppleStatusPill(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalAppColors.current.accentStrong,
    backgroundColor: Color = LocalAppColors.current.accentSoft,
) {
    Box(
        modifier
            .clip(Capsule())
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
        )
    }
}

/** Apple-style 48dp minimum height secondary button (subtle surface fill + hairline border). */
@Composable
fun AppleSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Pressable(onClick = onClick, modifier = modifier, enabled = enabled) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (enabled) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                )
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** Apple-style destructive CTA button (used inside delete/remove modals and sheets). */
@Composable
fun AppleDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    outlined: Boolean = false,
) {
    val colors = LocalAppColors.current
    val fill = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant
        outlined -> colors.destructive.copy(alpha = 0.10f)
        else -> colors.destructive
    }
    val textColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        outlined -> colors.destructive
        else -> MaterialTheme.colorScheme.onError
    }
    Pressable(onClick = onClick, modifier = modifier, enabled = enabled) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(fill)
                .then(
                    if (outlined) Modifier.border(1.dp, colors.destructive.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    else Modifier,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
            )
        }
    }
}

/** Apple iOS-style bottom sheet header with bold title, optional subtitle, and circular close button. */
@Composable
fun AppleSheetHeader(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
        }
        if (trailingAction != null) {
            trailingAction()
        }
        Pressable(onClick = onClose, modifier = Modifier.size(48.dp)) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Apple-style centered modal for irreversible/destructive decisions (DESIGN-RULES §6).
 * Uses GlassDialog + stacked full-width Apple buttons with clear action hierarchy.
 */
@Composable
fun AppleConfirmModal(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
    busy: Boolean = false,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    cancelLabel: String = "Cancel",
    testTag: String? = null,
) {
    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        GlassDialog(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (destructive) {
                    AppleIconBadge(
                        icon = TrashIcon,
                        tint = LocalAppColors.current.destructive,
                        containerColor = LocalAppColors.current.destructive.copy(alpha = 0.12f),
                        size = 44.dp,
                        iconSize = 22.dp,
                        cornerRadius = 14.dp,
                    )
                    Spacer(Modifier.height(12.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                if (destructive) {
                    AppleDestructiveButton(
                        text = if (busy) "Working…" else confirmLabel,
                        onClick = onConfirm,
                        enabled = !busy,
                    )
                } else {
                    EZButton(
                        text = if (busy) "Working…" else confirmLabel,
                        onClick = onConfirm,
                        enabled = !busy,
                    )
                }
                if (secondaryLabel != null && onSecondary != null) {
                    Spacer(Modifier.height(8.dp))
                    AppleSecondaryButton(
                        text = secondaryLabel,
                        onClick = onSecondary,
                        enabled = !busy,
                    )
                }
                Spacer(Modifier.height(8.dp))
                AppleSecondaryButton(
                    text = cancelLabel,
                    onClick = onDismiss,
                    enabled = !busy,
                )
            }
        }
    }
}

/** True iOS-style capsule/squircle segmented control with animated selection pill. */
@Composable
fun <T> AppleSegmentedControl(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val trackShape = RoundedCornerShape(14.dp)
    val thumbShape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), trackShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { opt ->
            val isSelected = opt == selected
            val bg by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                animationSpec = if (reduceMotion) tween(140) else spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium),
                label = "apple-seg-bg",
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = if (reduceMotion) tween(140) else spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium),
                label = "apple-seg-fg",
            )
            Pressable(
                onClick = { onSelect(opt) },
                modifier = Modifier.weight(1f).semantics { this.selected = isSelected },
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(thumbShape)
                        .background(bg)
                        .then(
                            if (isSelected) Modifier.border(
                                0.75.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                thumbShape,
                            )
                            else Modifier,
                        )
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label(opt),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Apple-style rounded progress bar with smooth track and rounded fill ends. */
@Composable
fun AppleProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = LocalAppColors.current.accent,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
    height: Dp = 8.dp,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val animated by androidx.compose.animation.core.animateFloatAsState(
        targetValue = clamped,
        animationSpec = motionSpec(LocalReduceMotion.current),
        label = "progress-fraction",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(Capsule())
            .background(trackColor),
    ) {
        if (animated > 0.001f) {
            Box(
                Modifier
                    .fillMaxWidth(animated.coerceIn(0f, 1f))
                    .height(height)
                    .clip(Capsule())
                    .background(color),
            )
        }
    }
}

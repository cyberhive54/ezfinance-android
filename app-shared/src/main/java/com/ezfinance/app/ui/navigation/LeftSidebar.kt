package com.ezfinance.app.ui.navigation

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.R
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.ClockIcon
import com.ezfinance.app.ui.common.DownloadIcon
import com.ezfinance.app.ui.common.FlagIcon
import com.ezfinance.app.ui.common.MoonIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.REDUCED_MOTION_DURATION_MS
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.common.SunIcon
import com.ezfinance.app.ui.common.SwapIcon
import com.ezfinance.app.ui.common.SystemThemeIcon
import com.ezfinance.app.ui.common.TagIcon
import com.ezfinance.app.ui.common.motionSpec
import com.ezfinance.app.ui.common.isLiquidGlassShaderSupported
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.feature.settings.profileInitials
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalGlassPrefs
import com.ezfinance.app.ui.theme.LocalIsAmoled
import com.ezfinance.app.ui.theme.LocalIsDarkTheme
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.ezfinance.app.ui.theme.LocalReduceTransparency
import com.ezfinance.app.ui.theme.ThemeMode
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Full-height edge-attached Frosted Glass Left Sidebar Drawer:
 * Keeps only focused secondary destinations (Records, Planning, Organize & Data, Munim AI)
 * plus storage status and a fixed sticky Profile bar pinned at the bottom.
 */
@Composable
fun LeftSidebar(
    visible: Boolean,
    backdrop: Backdrop,
    currentRoute: String,
    userEmail: String?,
    displayName: String = "",
    localAvatarPath: String = "",
    storageStatusLabel: String = "Saved on your phone",
    isCloudConnected: Boolean = false,
    pendingSyncCount: Int = 0,
    currentMode: ThemeMode = ThemeMode.SYSTEM,
    onSelectMode: (ThemeMode) -> Unit = {},
    onNavigate: (String) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenMunimSheet: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val reduceTransparency = LocalReduceTransparency.current
    val dark = LocalIsDarkTheme.current
    val isAmoled = LocalIsAmoled.current
    val glassPrefs = LocalGlassPrefs.current
    val glassSupported = remember { isLiquidGlassShaderSupported() }
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val drawerShape = remember {
        RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = 24.dp, bottomEnd = 24.dp)
    }
    val frostBlurPx = with(LocalDensity.current) {
        (24f * (glassPrefs.blurPct / 100f).coerceIn(0.45f, 1.4f)).dp.toPx()
    }
    val frostTint = when {
        isAmoled -> Color(0xFF07080C).copy(alpha = 0.80f)
        dark -> Color(0xFF121622).copy(alpha = 0.78f)
        else -> Color.White.copy(alpha = 0.78f)
    }
    val fallbackSurface = when {
        isAmoled -> Color(0xFF08090D).copy(alpha = 0.92f)
        dark -> Color(0xFF141824).copy(alpha = 0.90f)
        else -> Color.White.copy(alpha = 0.90f)
    }
    val cardFill = if (dark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.58f)
    val cardBorder = if (dark) Color.White.copy(alpha = 0.12f) else scheme.outlineVariant.copy(alpha = 0.50f)
    val drawerBorder = if (dark) {
        Color.White.copy(alpha = if (isAmoled) 0.16f else 0.14f)
    } else {
        scheme.outlineVariant.copy(alpha = 0.55f)
    }

    var avatarBitmap by remember(localAvatarPath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(localAvatarPath) {
        avatarBitmap = if (localAvatarPath.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                val file = File(localAvatarPath)
                if (file.exists()) runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() else null
            }
        }
    }

    val online = PlatformRuntime.isOnlineAvailable()
    val resolvedName = displayName.trim().ifBlank {
        userEmail?.substringBefore('@')?.takeIf { it.isNotBlank() } ?: "EZfinance Profile"
    }
    val resolvedSubtitle = userEmail?.takeIf { it.isNotBlank() }
        ?: if (displayName.isNotBlank()) "On-device profile" else "Tap to manage profile"
    val initials = remember(resolvedName) {
        profileInitials(resolvedName).takeIf { it != "?" } ?: "EZ"
    }

    BackHandler(enabled = visible) { onDismiss() }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val drawerWidth = (maxWidth * 0.84f)
            .coerceIn(296.dp, 368.dp)
            .coerceAtMost((maxWidth - 28.dp).coerceAtLeast(280.dp))

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 220)),
            exit = fadeOut(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 180)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isAmoled) 0.56f else if (dark) 0.44f else 0.30f))
                    .testTag("left_sidebar_scrim")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onDismiss() },
            )
        }

        AnimatedVisibility(
            visible = visible,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight(),
            enter = if (reduceMotion) {
                fadeIn(tween(REDUCED_MOTION_DURATION_MS))
            } else {
                fadeIn(tween(180)) + slideInHorizontally(
                    initialOffsetX = { -it },
                    animationSpec = spring(
                        dampingRatio = 0.90f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            },
            exit = if (reduceMotion) {
                fadeOut(tween(REDUCED_MOTION_DURATION_MS))
            } else {
                fadeOut(tween(160)) + slideOutHorizontally(
                    targetOffsetX = { -it },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            },
        ) {
            val drawerSurfaceModifier = when {
                reduceTransparency -> Modifier
                    .clip(drawerShape)
                    .background(if (isAmoled) Color.Black else scheme.surface)
                    .border(1.dp, drawerBorder, drawerShape)
                !glassSupported -> Modifier
                    .clip(drawerShape)
                    .background(fallbackSurface)
                    .border(1.dp, drawerBorder, drawerShape)
                else -> Modifier
                    .clip(drawerShape)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { drawerShape },
                        highlight = {
                            Highlight(
                                width = 1.dp,
                                alpha = if (dark) 0.32f else 0.85f,
                                style = HighlightStyle.Plain,
                            )
                        },
                        effects = {
                            vibrancy()
                            blur(frostBlurPx)
                        },
                        onDrawSurface = { drawRect(frostTint) },
                    )
                    .border(1.dp, drawerBorder, drawerShape)
            }

            Box(
                Modifier
                    .fillMaxHeight()
                    .width(drawerWidth)
                    .then(drawerSurfaceModifier)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {}
                    .testTag("left_sidebar_panel"),
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    // Header: brand + close
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.accentSoft)
                                .border(1.dp, colors.accent.copy(alpha = 0.22f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_foreground),
                                contentDescription = "EZfinance",
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "EZfinance",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "Money workspace",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .applePressClickable(pressedScale = 0.94f, onClick = onDismiss)
                                .testTag("left_sidebar_close"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(cardFill)
                                    .border(1.dp, cardBorder, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Close sidebar",
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    // Inline appearance slider: Light / Dark / System
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardFill)
                            .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Appearance",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                "Theme mode",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        SidebarModePills(selected = currentMode, onSelect = onSelectMode)
                    }

                    Spacer(Modifier.height(8.dp))

                    HorizontalDivider(
                        color = cardBorder.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )

                    // Scrollable focused navigation groups
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp)
                            .padding(top = 10.dp, bottom = 8.dp),
                    ) {
                        // Storage / sync status
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardFill)
                                .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                                .applePressClickable(pressedScale = 0.985f) {
                                    onDismiss()
                                    onNavigate(if (online) Routes.SETTINGS_ACCOUNT else Routes.SETTINGS_PRO)
                                }
                                .testTag("sidebar_storage_pill")
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (isCloudConnected) colors.success else colors.accent),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    storageStatusLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    when {
                                        pendingSyncCount > 0 -> "$pendingSyncCount local changes queued"
                                        !online -> "Offline only - no account needed"
                                        userEmail.isNullOrBlank() -> "Tap to sign in or manage sync"
                                        else -> "Tap to manage local & Supabase sync"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        SidebarGroupHeader("Records")
                        SidebarNavItem(
                            label = "Transactions",
                            icon = SwapIcon,
                            selected = currentRoute == Routes.TRANSACTIONS,
                            testTag = "sidebar_nav_transactions",
                            onClick = {
                                onDismiss()
                                onNavigate(Routes.TRANSACTIONS)
                            },
                        )
                        SidebarNavItem(
                            label = "History",
                            icon = ClockIcon,
                            selected = currentRoute == Routes.HISTORY,
                            testTag = "sidebar_nav_history",
                            onClick = {
                                onDismiss()
                                onNavigate(Routes.HISTORY)
                            },
                        )

                        SidebarNavItem(
                            label = "Reports",
                            icon = ChartIcon,
                            selected = currentRoute == Routes.REPORTS,
                            testTag = "sidebar_nav_reports",
                            onClick = {
                                onDismiss()
                                onNavigate(Routes.REPORTS)
                            },
                        )

                        SidebarSectionDivider(cardBorder)

                        SidebarGroupHeader("Organize & data")
                        SidebarNavItem(
                            label = "Categories",
                            icon = TagIcon,
                            selected = currentRoute == Routes.SETTINGS_CATEGORIES,
                            testTag = "sidebar_nav_categories",
                            onClick = {
                                onDismiss()
                                onNavigate(Routes.SETTINGS_CATEGORIES)
                            },
                        )
                        SidebarNavItem(
                            label = "Priorities",
                            icon = FlagIcon,
                            selected = currentRoute == Routes.SETTINGS_PRIORITIES,
                            testTag = "sidebar_nav_priorities",
                            onClick = {
                                onDismiss()
                                onNavigate(Routes.SETTINGS_PRIORITIES)
                            },
                        )
                        SidebarNavItem(
                            label = "Export & Import",
                            icon = DownloadIcon,
                            selected = currentRoute == Routes.SETTINGS_EXPORT_BACKUP ||
                                currentRoute == Routes.IMPORT,
                            testTag = "sidebar_nav_export_import",
                            onClick = {
                                onDismiss()
                                onNavigate(Routes.SETTINGS_EXPORT_BACKUP)
                            },
                        )

                        SidebarSectionDivider(cardBorder)

                        SidebarGroupHeader("Assistant")
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.accentSoft.copy(alpha = if (dark) 0.42f else 0.75f))
                                .border(
                                    1.dp,
                                    colors.accent.copy(alpha = if (dark) 0.34f else 0.28f),
                                    RoundedCornerShape(14.dp),
                                )
                                .applePressClickable(pressedScale = 0.985f) {
                                    onDismiss()
                                    onOpenMunimSheet()
                                }
                                .testTag("sidebar_nav_munim")
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(colors.accent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    SparkleIcon,
                                    contentDescription = null,
                                    tint = colors.accentStrong,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Munim AI",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "Open AI sheet",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.accentStrong,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    // Fixed, sticky bottom Profile footer
                    HorizontalDivider(color = cardBorder.copy(alpha = 0.85f))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardFill)
                            .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                            .applePressClickable(pressedScale = 0.985f) {
                                onDismiss()
                                onOpenProfile()
                            }
                            .testTag("sidebar_profile_bar")
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(colors.accentSoft)
                                .border(1.dp, colors.accent.copy(alpha = 0.30f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (avatarBitmap != null) {
                                Image(
                                    bitmap = avatarBitmap!!.asImageBitmap(),
                                    contentDescription = "Profile avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.accentStrong,
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = resolvedName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = resolvedSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open profile",
                            tint = scheme.onSurfaceVariant.copy(alpha = 0.78f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarModePills(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val dark = LocalIsDarkTheme.current
    val options = listOf(
        Triple(ThemeMode.LIGHT, SunIcon, "Light"),
        Triple(ThemeMode.DARK, MoonIcon, "Dark"),
        Triple(ThemeMode.SYSTEM, SystemThemeIcon, "System"),
    )
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val itemWidth = 34.dp
    val pad = 3.dp
    val indicatorX by animateDpAsState(
        targetValue = itemWidth * selectedIndex,
        animationSpec = motionSpec(reduceMotion),
        label = "sidebar-mode-indicator",
    )
    val trackShape = RoundedCornerShape(19.dp)
    val pillShape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .width(itemWidth * options.size + pad * 2)
            .height(38.dp)
            .clip(trackShape)
            .background(
                if (dark) Color.White.copy(alpha = 0.07f)
                else scheme.onSurface.copy(alpha = 0.055f),
            )
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.55f), trackShape)
            .padding(pad),
    ) {
        Box(
            Modifier
                .offset(x = indicatorX)
                .width(itemWidth)
                .height(32.dp)
                .clip(pillShape)
                .background(colors.accentSoft)
                .border(1.dp, colors.accent.copy(alpha = 0.30f), pillShape),
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            options.forEach { (mode, icon, label) ->
                val isSelected = mode == selected
                Pressable(
                    onClick = { onSelect(mode) },
                    haptics = false,
                    modifier = Modifier
                        .width(itemWidth)
                        .height(32.dp)
                        .testTag("sidebar_mode_${mode.name.lowercase()}")
                        .semantics {
                            this.selected = isSelected
                            contentDescription = label
                        },
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = if (isSelected) colors.accentStrong else scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarGroupHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
        modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
    )
}

@Composable
private fun SidebarSectionDivider(color: Color) {
    HorizontalDivider(
        Modifier.padding(vertical = 8.dp),
        color = color.copy(alpha = 0.65f),
    )
}

@Composable
private fun SidebarNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    badgeCount: Int = 0,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val itemShape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(itemShape)
            .background(if (selected) colors.accentSoft.copy(alpha = 0.85f) else Color.Transparent)
            .then(
                if (selected) {
                    Modifier.border(1.dp, colors.accent.copy(alpha = 0.26f), itemShape)
                } else {
                    Modifier
                },
            )
            .applePressClickable(pressedScale = 0.985f, onClick = onClick)
            .testTag(testTag)
            .semantics { this.selected = selected }
            .padding(horizontal = 7.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (selected) colors.accent.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) colors.accentStrong else scheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(11.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) scheme.onSurface else scheme.onSurface.copy(alpha = 0.90f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (badgeCount > 0) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(colors.accent)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (badgeCount > 99) "99+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onPrimary,
                )
            }
        }
    }
}

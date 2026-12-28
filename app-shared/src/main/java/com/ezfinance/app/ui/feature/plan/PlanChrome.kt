package com.ezfinance.app.ui.feature.plan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalReduceMotion

/**
 * Hoisted Plan navigation chrome shared by AppNavHost (header/dock/menu) and PlanScreen
 * (hub/subpage content). Lives in the shared module so Open and Pro use the identical shell.
 */
@Stable
class PlanChromeState(
    initialPage: PlanPage = PlanPage.HUB,
    initialBillsView: PlanBillsView = PlanBillsView.VAULT,
) {
    var page by mutableStateOf(initialPage)
        private set
    var billsView by mutableStateOf(initialBillsView)
        private set
    var menuOpen by mutableStateOf(false)
        private set

    val isSubpage: Boolean get() = page != PlanPage.HUB
    val title: String get() = planPageTitle(page, billsView)

    fun openHub() {
        page = PlanPage.HUB
        menuOpen = false
    }

    fun openPage(target: PlanPage, view: PlanBillsView? = null) {
        if (target == PlanPage.BILLS) {
            billsView = view ?: PlanBillsView.VAULT
        }
        page = target
        menuOpen = false
    }

    fun openBillsView(view: PlanBillsView) {
        billsView = view
        page = PlanPage.BILLS
        menuOpen = false
    }

    fun openHistory() = openPage(PlanPage.BUDGET_HISTORY)

    fun selectMenuItem(item: PlanMenuItem) {
        if (item.page == PlanPage.BILLS) {
            openBillsView(item.billsView ?: PlanBillsView.VAULT)
        } else {
            openPage(item.page)
        }
    }

    fun toggleMenu() {
        menuOpen = !menuOpen
    }

    fun closeMenu() {
        menuOpen = false
    }

    companion object {
        val Saver: Saver<PlanChromeState, Any> = listSaver(
            save = { listOf(it.page.key, it.billsView.key) },
            restore = { saved ->
                val page = PlanPage.entries.firstOrNull { it.key == saved.getOrNull(0) } ?: PlanPage.HUB
                val view = PlanBillsView.entries.firstOrNull { it.key == saved.getOrNull(1) } ?: PlanBillsView.VAULT
                PlanChromeState(page, view)
            },
        )
    }
}

/** Present inside the Plan route subtree so Plan screens can adapt FAB placement/navigation. */
val LocalPlanChrome = compositionLocalOf<PlanChromeState?> { null }

@Composable
fun rememberPlanChromeState(): PlanChromeState =
    androidx.compose.runtime.saveable.rememberSaveable(saver = PlanChromeState.Saver) {
        PlanChromeState()
    }

/**
 * Anchored contextual selector menu. [anchorTopPx] is the root-relative bottom edge of the
 * centered title pill; the menu is centered beneath it.
 */
@Composable
fun PlanPageMenuOverlay(
    chrome: PlanChromeState,
    anchorTopPx: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val scheme = MaterialTheme.colorScheme
    val rows = remember(chrome.page, chrome.billsView, chrome.menuOpen) {
        planMenuModel(chrome.page, chrome.billsView)
    }
    val appear = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduceMotion) appear.snapTo(1f) else appear.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }
    val scrimAlpha = if (reduceMotion) 1f else appear.value.coerceIn(0f, 1f)

    Box(modifier.fillMaxSize().testTag("plan_page_menu_overlay")) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.24f * scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = with(androidx.compose.ui.platform.LocalDensity.current) { anchorTopPx.toDp() } + 6.dp)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .graphicsLayer {
                        val t = appear.value
                        alpha = t.coerceIn(0f, 1f)
                        scaleX = 0.94f + 0.06f * t
                        scaleY = 0.94f + 0.06f * t
                        translationY = (1f - t.coerceAtMost(1.05f)) * -14f
                    }
                    .shadow(18.dp, RoundedCornerShape(20.dp), clip = false)
                    .widthIn(min = 214.dp, max = 330.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(scheme.surface.copy(alpha = 0.97f))
                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                    .testTag("plan_page_menu")
                    .padding(6.dp),
            ) {
                rows.forEach { row ->
                    when (row) {
                        is PlanMenuRow.Item -> PlanMenuRowView(item = row.item, onClick = { chrome.selectMenuItem(row.item) })
                        is PlanMenuRow.Group -> PlanMenuGroupView(group = row.group, onClick = { chrome.selectMenuItem(it) })
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanMenuRowView(
    item: PlanMenuItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(13.dp)
    Row(
        modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(if (item.selected) colors.accentSoft else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("plan_menu_${item.page.key}_${item.billsView?.key ?: "default"}")
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            if (item.selected) {
                Icon(
                    SharedIcons.Check,
                    contentDescription = "Selected",
                    tint = colors.accentStrong,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Icon(
            planningIconForKey(item.iconKey),
            contentDescription = null,
            tint = resolvePlanningColor(item.color, colors.accent),
            modifier = Modifier.size(20.dp),
        )
        Text(
            item.title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp),
            fontWeight = FontWeight.SemiBold,
            color = if (item.selected) colors.accentStrong else scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlanMenuGroupView(
    group: PlanMenuGroup,
    onClick: (PlanMenuItem) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 36.dp, end = 10.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                planningIconForKey(group.iconKey),
                contentDescription = null,
                tint = resolvePlanningColor(group.color, colors.accent),
                modifier = Modifier.size(20.dp),
            )
            Text(
                group.title.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
                fontWeight = FontWeight.Bold,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        val lineColor = scheme.onSurfaceVariant.copy(alpha = 0.38f)
        Column(
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    val x = 47.dp.toPx()
                    val rowH = 40.dp.toPx()
                    drawLine(lineColor, start = androidx.compose.ui.geometry.Offset(x, 0f), end = androidx.compose.ui.geometry.Offset(x, size.height - 10.dp.toPx()), strokeWidth = 1.dp.toPx())
                    group.children.indices.forEach { index ->
                        val y = index * rowH + rowH / 2f
                        drawLine(lineColor, start = androidx.compose.ui.geometry.Offset(x, y), end = androidx.compose.ui.geometry.Offset(56.dp.toPx(), y), strokeWidth = 1.dp.toPx())
                    }
                },
        ) {
            group.children.forEach { item ->
                PlanMenuChildRow(item = item, onClick = { onClick(item) })
            }
        }
    }
}

@Composable
private fun PlanMenuChildRow(
    item: PlanMenuItem,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(13.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .padding(horizontal = 0.dp)
            .clip(shape)
            .background(if (item.selected) colors.accentSoft else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("plan_menu_${item.page.key}_${item.billsView?.key ?: "default"}"),
    ) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 10.dp)
                .size(18.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (item.selected) {
                Icon(
                    SharedIcons.Check,
                    contentDescription = "Selected",
                    tint = colors.accentStrong,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Row(
            Modifier
                .fillMaxSize()
                .padding(start = 56.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                planningIconForKey(item.iconKey),
                contentDescription = null,
                tint = resolvePlanningColor(item.color, colors.accent),
                modifier = Modifier.size(20.dp),
            )
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp, lineHeight = 20.sp),
                fontWeight = FontWeight.SemiBold,
                color = if (item.selected) colors.accentStrong else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

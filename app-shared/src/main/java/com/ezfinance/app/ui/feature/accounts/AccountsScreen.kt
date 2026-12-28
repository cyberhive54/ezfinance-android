package com.ezfinance.app.ui.feature.accounts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.WALLET_GROUP_TYPES
import com.ezfinance.app.data.repository.walletTypeGroup
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.EyeIcon
import com.ezfinance.app.ui.common.EyeOffIcon
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.HubPillFab
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.feature.pro.CapGateDialogHost
import com.ezfinance.app.ui.feature.pro.CapReadOnlyPill
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.readOnlyCapIds
import com.ezfinance.app.ui.feature.pro.rememberCapGateState
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch

private val POCKET_CARD_COLORS = listOf(
    Color(0xFFF02B67) to Color(0xFFD41758),
    Color(0xFF38B96C) to Color(0xFF1E9E56),
    Color(0xFFF7A13E) to Color(0xFFE47B1C),
)
private val PocketBackTop = Color(0xFF3B423F)
private val PocketFront = Color(0xFF333936)
private val PocketFrontDeep = Color(0xFF1B201E)

@Composable
private fun WalletPocketHero(
    activeWallets: List<Account>,
    entries: List<Pair<String, Double>>,
    archivedCount: Int,
    excludedCount: Int,
    prefs: FormatPreferences,
    hidden: Boolean,
    onToggleHidden: () -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = entries.firstOrNull() ?: ("USD" to 0.0)
    val others = entries.drop(1)
    val negative = entries.size == 1 && primary.second < 0.0
    val totalText = walletMoney(primary.first, primary.second, prefs, hidden)
    val countBits = buildList {
        add("${activeWallets.size} wallet${if (activeWallets.size == 1) "" else "s"}")
        if (excludedCount > 0) add("$excludedCount excluded")
        if (archivedCount > 0) add("$archivedCount archived")
        others.forEach { (currency, amount) -> add(walletMoney(currency, amount, prefs, hidden)) }
    }
    val pocketWallets = activeWallets.take(3)

    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(252.dp),
        ) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(238.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.verticalGradient(
                            0f to PocketBackTop,
                            0.36f to PocketFront,
                            1f to PocketFrontDeep,
                        ),
                    ),
            )

            pocketWallets.forEachIndexed { index, wallet ->
                val colors = POCKET_CARD_COLORS[index.coerceAtMost(POCKET_CARD_COLORS.lastIndex)]
                val top = when (index) {
                    0 -> 0.dp
                    1 -> 36.dp
                    else -> 72.dp
                }
                val inset = when (index) {
                    0 -> 24.dp
                    1 -> 28.dp
                    else -> 32.dp
                }
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .zIndex((index + 1).toFloat())
                        .offset(y = top)
                        .padding(horizontal = inset)
                        .fillMaxWidth()
                        .height(78.dp)
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
                        .background(Brush.linearGradient(listOf(colors.first, colors.second)))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = wallet.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.94f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = walletMoney(wallet.currency, wallet.balance, prefs, hidden),
                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }

            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(4f)
                    .fillMaxWidth()
                    .height(130.dp)
                    .shadow(12.dp, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 30.dp, bottomEnd = 30.dp))
                    .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 30.dp, bottomEnd = 30.dp))
                    .background(Brush.verticalGradient(listOf(PocketFront, PocketFrontDeep)))
                    .drawBehind {
                        val inset = 11.dp.toPx()
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.25f),
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - inset * 2f, size.height - inset * 2f),
                            cornerRadius = CornerRadius(18.dp.toPx()),
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()), 0f),
                            ),
                        )
                    }
                    .padding(start = 18.dp, end = 18.dp, top = 15.dp, bottom = 14.dp),
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Total Balance",
                            color = Color.White.copy(alpha = 0.64f),
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Pressable(
                            onClick = onToggleHidden,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                .testTag("wallet_hide_balance_btn"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (hidden) EyeIcon else EyeOffIcon,
                                    contentDescription = if (hidden) "Show balance" else "Hide balance",
                                    tint = Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = totalText,
                        fontSize = 30.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (negative) Color(0xFFFF8F8B) else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = countBits.joinToString(" · "),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.56f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (activeWallets.isNotEmpty()) {
            Pressable(
                onClick = onSeeAll,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("wallet_see_all_caption"),
            ) {
                Row(
                    Modifier.padding(vertical = 8.dp, horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Tap to see all your cards",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        imageVector = SharedIcons.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WalletSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = {
            Text(
                "Search name, type, or currency",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                Icons.Filled.Search,
                contentDescription = "Search wallets",
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Clear search",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        } else null,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.55f),
            focusedContainerColor = scheme.surface,
            unfocusedContainerColor = scheme.surface,
            cursorColor = colors.accent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wallets_search_input"),
    )
}

@Composable
private fun WalletFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Pressable(
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected },
    ) {
        Row(
            Modifier
                .heightIn(min = 34.dp)
                .clip(Capsule())
                .background(if (selected) colors.accentSoft else scheme.surface)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) colors.accent else scheme.outlineVariant.copy(alpha = 0.65f),
                    shape = Capsule(),
                )
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (selected) {
                Icon(
                    imageVector = SharedIcons.Check,
                    contentDescription = null,
                    tint = colors.accentStrong,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = label,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) colors.accentStrong else scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WalletCardItem(
    wallet: Account,
    metrics: WalletMetrics,
    isReadOnly: Boolean = false,
    hidden: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme
    val group = walletTypeGroup(wallet.type)
    val accent = walletTypeAccent(group)
    val shape = RoundedCornerShape(22.dp)

    Pressable(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wallet_card_${wallet.id}"),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(elevation = 6.dp, shape = shape, clip = false)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        0f to lerp(scheme.surface, accent, 0.07f),
                        0.46f to scheme.surface,
                    ),
                )
                .border(1.dp, lerp(scheme.outlineVariant, accent, 0.32f), shape),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 15.dp, bottom = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WalletTypeBadge(
                    type = wallet.type,
                    isDefaultCash = wallet.isDefaultCash,
                    size = 48.dp,
                    iconSize = 24.dp,
                    cornerRadius = 16.dp,
                )
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = wallet.name,
                            fontSize = 18.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isReadOnly) {
                            CapReadOnlyPill(modifier = Modifier.testTag("wallet_read_only_${wallet.id}"))
                        }
                        if (wallet.isDefaultCash) {
                            AppleStatusPill(
                                text = "Default",
                                color = lerp(accent, scheme.onSurface, 0.32f),
                                backgroundColor = accent.copy(alpha = 0.12f),
                                modifier = Modifier.testTag("wallet_default_pill_${wallet.id}"),
                            )
                        }
                        if (!wallet.includeInBalance) {
                            AppleStatusPill(
                                text = "Excluded",
                                color = scheme.onSurfaceVariant,
                                backgroundColor = scheme.surfaceVariant.copy(alpha = 0.75f),
                                modifier = Modifier.testTag("wallet_excluded_pill_${wallet.id}"),
                            )
                        }
                    }
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = walletCardMeta(wallet),
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = walletMoney(wallet.currency, wallet.balance, prefs, hidden),
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (wallet.balance < 0) colors.destructive else scheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier,
                    )
                    if (group == "credit" && wallet.balance < 0) {
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .clip(Capsule())
                                .background(colors.destructive.copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "DUE",
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.destructive,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.7.dp,
                color = scheme.outlineVariant.copy(alpha = 0.45f),
            )

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "This month",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurfaceVariant,
                    )
                    if (hidden) {
                        Text(
                            text = "••••••",
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val income = metrics.monthlyIncome
                            val expense = metrics.monthlyExpense
                            Text(
                                text = if (income > 0.0) {
                                    "+${walletMoney(wallet.currency, income, prefs)}"
                                } else {
                                    walletMoney(wallet.currency, 0.0, prefs)
                                },
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = if (income > 0.0) FontWeight.Bold else FontWeight.Medium,
                                color = if (income > 0.0) colors.success else scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Text(
                                text = if (expense > 0.0) {
                                    "−${walletMoney(wallet.currency, expense, prefs)}"
                                } else {
                                    walletMoney(wallet.currency, 0.0, prefs)
                                },
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = if (expense > 0.0) FontWeight.Bold else FontWeight.Medium,
                                color = if (expense > 0.0) colors.destructive else scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (!hidden) {
                    WalletFlowBar(
                        income = metrics.monthlyIncome,
                        expense = metrics.monthlyExpense,
                    )
                }
            }

            metrics.monthlyBudget?.let { budgetItem ->
                WalletCardBudgetSection(
                    currency = wallet.currency,
                    budgetItem = budgetItem,
                    typeAccent = accent,
                    prefs = prefs,
                    hidden = hidden,
                )
            }
        }
    }
}

@Composable
private fun WalletCardBudgetSection(
    currency: String,
    budgetItem: BudgetItem,
    typeAccent: Color,
    prefs: FormatPreferences,
    hidden: Boolean,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val spent = budgetItem.spent
    val amount = budgetItem.budget.amount
    val over = spent > amount
    val near = !over && budgetItem.percent >= 85.0
    val barColor = when {
        over -> colors.destructive
        near -> colors.warning
        else -> typeAccent
    }
    val sectionBg = when {
        over -> colors.destructive.copy(alpha = 0.06f)
        near -> colors.warning.copy(alpha = 0.07f)
        else -> typeAccent.copy(alpha = 0.05f)
    }
    val percentInt = budgetItem.percent.toInt()
    val leftText = when {
        hidden -> "••••••"
        over -> "Over by ${walletMoney(currency, spent - amount, prefs)}"
        else -> "${walletMoney(currency, budgetItem.remaining, prefs)} left"
    }
    HorizontalDivider(
        thickness = 0.7.dp,
        color = scheme.outlineVariant.copy(alpha = 0.45f),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(sectionBg)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BudgetRing(
            percent = if (hidden) 0 else percentInt,
            color = barColor,
            label = if (hidden) "••" else "$percentInt%",
        )
        Column(Modifier.weight(1f)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Monthly Budget",
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = leftText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (over) colors.destructive else colors.success,
                    maxLines = 1,
                    modifier = Modifier.semantics { },
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${walletMoney(currency, spent, prefs, hidden)} of ${walletMoney(currency, amount, prefs, hidden)}",
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun AccountsScreen(
    viewModel: AccountsViewModel,
    onNavigate: (String) -> Unit = {},
    onTransferWallet: (Account) -> Unit = {},
    onOpenWallet: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val prefs = LocalFormatPreferences.current
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val access = LocalEffectiveAccess.current
    val capGate = rememberCapGateState()
    val reduceMotion = LocalReduceMotion.current
    val readOnlyWalletIds = remember(state.activeWallets, access) {
        readOnlyCapIds(access, CapKind.WALLETS, state.activeWallets.map { it.id })
    }
    val hidden = WalletBalanceVisibility.hidden

    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(prefs.defaultCurrency) { viewModel.setDefaultCurrency(prefs.defaultCurrency) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    RegisterScrollChrome(listState)

    val entries = remember(state.totalByCurrency, state.defaultCurrency) {
        if (state.totalByCurrency.isEmpty()) {
            listOf(state.defaultCurrency to 0.0)
        } else {
            state.totalByCurrency.entries
                .sortedBy { if (it.key == state.defaultCurrency) "" else it.key }
                .map { it.key to it.value }
        }
    }
    val filterOptions = remember { listOf("all") + WALLET_GROUP_TYPES }
    val filteredActive = remember(state.activeWallets, state.searchQuery, state.typeFilter, prefs.numberLocale) {
        val needle = state.searchQuery.trim().lowercase()
        state.activeWallets.filter { wallet ->
            val typeOk = state.typeFilter == "all" ||
                walletTypeGroup(wallet.type) == walletTypeGroup(state.typeFilter)
            val symbol = currencySymbolLabel(wallet.currency, prefs.numberLocale)
            val queryOk = needle.isEmpty() ||
                wallet.name.lowercase().contains(needle) ||
                wallet.currency.lowercase().contains(needle) ||
                symbol.lowercase().contains(needle) ||
                walletTypeLabel(wallet.type).lowercase().contains(needle) ||
                walletProvider(wallet).orEmpty().lowercase().contains(needle) ||
                wallet.last4.orEmpty().contains(needle)
            typeOk && queryOk
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = spacing.pageMargin, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(spacing.inner),
        ) {
            when {
                state.isLoading -> EZSkeleton(rows = 5)
                state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
                state.accounts.isEmpty() -> {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(spacing.inner),
                    ) {
                        WalletPocketHero(
                            activeWallets = emptyList(),
                            entries = listOf(state.defaultCurrency to 0.0),
                            archivedCount = 0,
                            excludedCount = 0,
                            prefs = prefs,
                            hidden = hidden,
                            onToggleHidden = { WalletBalanceVisibility.hidden = !hidden },
                            onSeeAll = {},
                        )
                        EZEmptyState(
                            icon = WalletIcon,
                            title = "No wallets yet",
                            subtitle = "Add a bank account, credit card, wallet, or other wallet so your balances stay updated automatically.",
                            primaryActionLabel = "Create your first wallet",
                            onPrimaryAction = {
                                capGate.requestCreate(CapKind.WALLETS, state.activeWallets.size, access, viewModel::openCreate)
                            },
                            testTag = "accounts_empty_state",
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        Modifier
                            .fillMaxSize()
                            .weight(1f),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(spacing.inner),
                        contentPadding = PaddingValues(bottom = 108.dp),
                    ) {
                        item(key = "wallet_hero") {
                            WalletPocketHero(
                                activeWallets = state.activeWallets,
                                entries = entries,
                                archivedCount = state.archivedWallets.size,
                                excludedCount = state.activeWallets.count { !it.includeInBalance },
                                prefs = prefs,
                                hidden = hidden,
                                onToggleHidden = { WalletBalanceVisibility.hidden = !hidden },
                                onSeeAll = {
                                    scope.launch {
                                        if (reduceMotion) listState.scrollToItem(1) else listState.animateScrollToItem(1)
                                    }
                                },
                            )
                        }

                        item(key = "wallet_search") {
                            WalletSearchBar(
                                query = state.searchQuery,
                                onQueryChange = viewModel::onSearchChange,
                            )
                        }

                        item(key = "wallet_type_filters") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wallets_type_filters"),
                            ) {
                                items(filterOptions, key = { it }) { filterKey ->
                                    val label = if (filterKey == "all") "All" else walletTypeLabel(filterKey)
                                    WalletFilterPill(
                                        label = label,
                                        selected = state.typeFilter == filterKey,
                                        onClick = { viewModel.onTypeFilterChange(filterKey) },
                                        modifier = Modifier.testTag("wallet_filter_$filterKey"),
                                    )
                                }
                            }
                        }

                        if (filteredActive.isEmpty() && state.activeWallets.isNotEmpty()) {
                            item(key = "wallet_filter_empty") {
                                EZEmptyState(
                                    icon = WalletIcon,
                                    title = "No matching wallets",
                                    subtitle = "Try clearing your search or choosing a different wallet type filter.",
                                    primaryActionLabel = "Reset filters",
                                    onPrimaryAction = {
                                        viewModel.onSearchChange("")
                                        viewModel.onTypeFilterChange("all")
                                    },
                                    compact = true,
                                    testTag = "wallets_filtered_empty",
                                )
                            }
                        } else {
                            items(filteredActive, key = { it.id }) { wallet ->
                                val metrics = state.walletMetrics[wallet.id] ?: WalletMetrics()
                                WalletCardItem(
                                    wallet = wallet,
                                    metrics = metrics,
                                    isReadOnly = wallet.id in readOnlyWalletIds,
                                    hidden = hidden,
                                    onClick = { onOpenWallet(wallet.id) },
                                )
                            }
                        }

                        if (state.archivedWallets.isNotEmpty()) {
                            item(key = "archived_section") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AppleSectionHeader(
                                        title = "Archived wallets (${state.archivedWallets.size})",
                                        trailingLabel = if (state.showArchived) "Hide" else "Show",
                                        onTrailingClick = viewModel::toggleShowArchived,
                                        modifier = Modifier.testTag("wallets_archived_header"),
                                    )
                                    AnimatedVisibility(visible = state.showArchived) {
                                        AppleGroupedList {
                                            state.archivedWallets.forEachIndexed { index, archived ->
                                                if (index > 0) AppleHairlineDivider(startInset = 64.dp)
                                                AppleListRow(
                                                    title = archived.name,
                                                    subtitle = "${walletTypeSummary(archived.type, walletProvider(archived))} · ${walletMoney(archived.currency, archived.balance, prefs, hidden)}",
                                                    leading = {
                                                        WalletTypeBadge(
                                                            type = archived.type,
                                                            isDefaultCash = archived.isDefaultCash,
                                                            size = 36.dp,
                                                            iconSize = 18.dp,
                                                            cornerRadius = 11.dp,
                                                        )
                                                    },
                                                    trailing = {
                                                        Pressable(
                                                            onClick = { viewModel.restoreWallet(archived.id) },
                                                            modifier = Modifier.testTag("wallet_restore_${archived.id}"),
                                                        ) {
                                                            Box(
                                                                Modifier
                                                                    .heightIn(min = 44.dp)
                                                                    .clip(Capsule())
                                                                    .background(colors.accentSoft)
                                                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                                                contentAlignment = Alignment.Center,
                                                            ) {
                                                                Text(
                                                                    text = "Restore",
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = colors.accentStrong,
                                                                )
                                                            }
                                                        }
                                                    },
                                                    onClick = { onOpenWallet(archived.id) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (!state.isLoading && state.error == null) {
            HubPillFab(
                label = "Add wallet",
                onClick = {
                    capGate.requestCreate(CapKind.WALLETS, state.activeWallets.size, access, viewModel::openCreate)
                },
                testTag = "wallets_pill_fab",
            )
        }
    }

    CapGateDialogHost(state = capGate, access = access)

    if (state.showTypeChooser) {
        WalletTypeChooserSheet(
            onPick = viewModel::pickCreateType,
            onDismiss = viewModel::closeCreate,
        )
    }
    if (state.showCreate) {
        CreateEditWalletSheet(state = state, viewModel = viewModel)
    }
}

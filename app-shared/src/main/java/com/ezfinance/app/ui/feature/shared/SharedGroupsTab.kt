package com.ezfinance.app.ui.feature.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.model.SharedGroupType
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.isDirectGroup
import com.ezfinance.app.data.sync.GroupSyncStatus
import com.ezfinance.app.data.sync.NostrRelayPool
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlin.math.abs

enum class GroupSortOption(val label: String) {
    RECENT("Recent activity"),
    NAME("Name"),
    AMOUNT_SPENT("Amount spent"),
    NEWEST("Newest"),
}

internal fun filterAndSortGroups(
    groups: List<GroupSummary>,
    typeFilter: SharedGroupType?,
    query: String,
    sort: GroupSortOption,
): List<GroupSummary> {
    val q = query.trim().lowercase()
    val filtered = groups.filter { g ->
        val matchesType = typeFilter == null || SharedGroupType.fromKey(g.groupType) == typeFilter
        val matchesQuery = q.isEmpty() ||
            g.name.contains(q, ignoreCase = true) ||
            g.members.any { it.displayName.contains(q, ignoreCase = true) }
        matchesType && matchesQuery
    }
    return when (sort) {
        GroupSortOption.RECENT -> filtered.sortedByDescending { g ->
            maxOf(
                g.expenses.maxOfOrNull { it.date }.orEmpty(),
                g.settlements.maxOfOrNull { it.date }.orEmpty(),
            )
        }
        GroupSortOption.NAME -> filtered.sortedBy { it.name.lowercase() }
        GroupSortOption.AMOUNT_SPENT -> filtered.sortedByDescending { g ->
            g.expenses.filter { it.deletedAt == null }.sumOf { it.amount }
        }
        GroupSortOption.NEWEST -> filtered.sortedByDescending { it.id }
    }
}

/**
 * Shared Hub **Groups** tab:
 * - Inline thin search bar (matches group + member names) + same-height sort dropdown.
 * - Group type filter chips (`All` + 8 types).
 * - Archived toggle + overlapping member avatars + create FAB.
 */
@Composable
fun SharedGroupsTab(
    refreshSignal: Int,
    onOpenGroup: (String) -> Unit,
    onNewGroup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    var groups by remember { mutableStateOf<List<GroupSummary>>(emptyList()) }
    var isLoaded by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var localRetry by remember { mutableStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<SharedGroupType?>(null) }
    var sortOption by remember { mutableStateOf(GroupSortOption.RECENT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }

    LaunchedEffect(refreshSignal, localRetry) {
        GroupsRepository().load()
            .onSuccess {
                groups = it
                loadError = null
            }
            .onFailure { err ->
                loadError = err.message?.takeIf(String::isNotBlank) ?: "Could not load groups right now."
            }
        isLoaded = true
    }

    val rawActive = remember(groups) { groups.filterNot { it.archived || it.isDirectGroup() } }
    val activeGroups = remember(rawActive, typeFilter, searchQuery, sortOption) {
        filterAndSortGroups(rawActive, typeFilter, searchQuery, sortOption)
    }
    val archivedGroups = remember(groups) { groups.filter { it.archived && !it.isDirectGroup() } }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(
                start = spacing.pageMargin,
                end = spacing.pageMargin,
                top = 10.dp,
                bottom = 160.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loadError != null) {
                item(key = "groups_error") {
                    EZErrorState(
                        message = loadError!!,
                        onRetry = { localRetry += 1 },
                    )
                }
            }

            // Inline thin search bar + same-height sort dropdown
            if (rawActive.isNotEmpty()) {
                item(key = "groups_search_sort") {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(scheme.surface)
                                .border(0.75.dp, scheme.outlineVariant, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                SharedIcons.Search,
                                contentDescription = "Search groups",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Box(Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        "Search group or member…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(color = scheme.onSurface),
                                    cursorBrush = SolidColor(colors.success),
                                    modifier = Modifier.fillMaxWidth().testTag("groups_search_input"),
                                )
                            }
                        }

                        Box {
                            Row(
                                Modifier
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(scheme.surface)
                                    .border(0.75.dp, scheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .applePressClickable { showSortMenu = true }
                                    .testTag("groups_sort_dropdown")
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    sortOption.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                )
                                Icon(
                                    SharedIcons.ChevronDown,
                                    contentDescription = "Sort groups",
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                GroupSortOption.entries.forEach { opt ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                opt.label,
                                                fontWeight = if (opt == sortOption) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            sortOption = opt
                                            showSortMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Type filter chips
                item(key = "groups_type_filters") {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GroupFilterChip(
                            label = "All (${rawActive.size})",
                            selected = typeFilter == null,
                            testTag = "groups_type_all",
                            onClick = { typeFilter = null },
                        )
                        SharedGroupType.entries.forEach { t ->
                            GroupFilterChip(
                                label = "${t.emoji} ${t.label}",
                                selected = typeFilter == t,
                                testTag = "groups_type_${t.key}",
                                onClick = { typeFilter = if (typeFilter == t) null else t },
                            )
                        }
                    }
                }
            }

            if (isLoaded && loadError == null && rawActive.isEmpty() && archivedGroups.isEmpty()) {
                item(key = "empty") {
                    AppleGroupedCard {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colors.warning.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("🗂️", fontSize = 26.sp)
                            }
                            Text("No groups yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Create a group to split trips, rent, food, or everyday bills.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            EZButton(text = "New group", onClick = onNewGroup)
                        }
                    }
                }
            } else if (isLoaded && rawActive.isNotEmpty() && activeGroups.isEmpty()) {
                item(key = "filtered_empty") {
                    AppleGroupedCard {
                        Text(
                            "No groups match your search or filter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }
            } else if (activeGroups.isNotEmpty()) {
                item(key = "groups_list") {
                    AppleGroupedCard {
                        Column {
                            activeGroups.forEachIndexed { idx, g ->
                                val memberCount = g.members.size.coerceAtLeast(1)
                                val memberLabel = if (memberCount == 1) "1 member" else "$memberCount members"
                                val latestExp = g.expenses.maxByOrNull { it.date }
                                val subtitle = if (latestExp != null) {
                                    "$memberLabel • ${latestExp.title.ifBlank { "Expense" }}"
                                } else {
                                    "$memberLabel • No expenses yet"
                                }
                                val groupBalances = nonZeroCurrencyBalances(g.myNetByCurrency, g.currency)
                                val status by NostrRelayPool.statusForGroup(g.id).collectAsState()
                                val tileBg = when (idx % 3) {
                                    0 -> colors.warning.copy(alpha = 0.16f)
                                    1 -> colors.success.copy(alpha = 0.16f)
                                    else -> colors.accentSoft
                                }
                                val typeEmoji = SharedGroupType.fromKey(g.groupType).emoji

                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .applePressClickable { onOpenGroup(g.id) }
                                        .testTag("shared_group_row_${g.id}")
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(tileBg),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = g.icon?.takeIf { it.isNotBlank() } ?: typeEmoji,
                                            fontSize = 22.sp,
                                        )
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                g.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (status is GroupSyncStatus.Live) {
                                                Box(
                                                    Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(colors.success),
                                                )
                                            }
                                        }
                                        Text(
                                            subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (g.members.isNotEmpty()) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                g.members.take(4).forEachIndexed { mIdx, m ->
                                                    SharedAvatarCircle(
                                                        name = m.displayName,
                                                        sizeDp = 18,
                                                        modifier = Modifier
                                                            .offset(x = (-5 * mIdx).dp)
                                                            .border(1.dp, scheme.surface, CircleShape),
                                                    )
                                                }
                                                if (g.members.size > 4) {
                                                    Spacer(Modifier.width((4 - 5 * 3).coerceAtLeast(2).dp))
                                                    Text(
                                                        "+${g.members.size - 4}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = scheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (groupBalances.isEmpty()) {
                                        Text(
                                            "✓ settled up",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.success,
                                            modifier = Modifier
                                                .clip(Capsule())
                                                .background(colors.success.copy(alpha = 0.14f))
                                                .border(0.75.dp, colors.success.copy(alpha = 0.25f), Capsule())
                                                .padding(horizontal = 11.dp, vertical = 5.dp),
                                        )
                                    } else {
                                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            val (firstCur, firstAmt) = groupBalances.first()
                                            Text(
                                                if (firstAmt > 0) "You get back" else "You owe",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (firstAmt > 0) colors.success else colors.warning,
                                            )
                                            Text(
                                                sharedMoney(firstCur, abs(firstAmt)),
                                                style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                                fontWeight = FontWeight.Bold,
                                                color = if (firstAmt > 0) colors.success else colors.warning,
                                            )
                                            groupBalances.drop(1).forEach { (extraCur, extraAmt) ->
                                                val sign = if (extraAmt > 0) "+" else "−"
                                                Text(
                                                    "$sign${sharedMoney(extraCur, abs(extraAmt))}",
                                                    style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (extraAmt > 0) colors.success else colors.warning,
                                                )
                                            }
                                        }
                                    }
                                }
                                if (idx < activeGroups.lastIndex) AppleHairlineDivider()
                            }
                        }
                    }
                }
            }

            if (archivedGroups.isNotEmpty()) {
                item(key = "archived_toggle") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .applePressClickable { showArchived = !showArchived }
                            .testTag("groups_archived_toggle")
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Archived (${archivedGroups.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                        )
                        Icon(
                            if (showArchived) SharedIcons.ChevronDown else SharedIcons.ChevronRight,
                            contentDescription = if (showArchived) "Collapse archived" else "Expand archived",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (showArchived) {
                    item(key = "archived_list") {
                        AppleGroupedCard {
                            Column {
                                archivedGroups.forEachIndexed { idx, g ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .applePressClickable { onOpenGroup(g.id) }
                                            .padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(scheme.surfaceVariant.copy(alpha = 0.6f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(g.icon?.takeIf { it.isNotBlank() } ?: "📦", fontSize = 19.sp)
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(g.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = scheme.onSurfaceVariant)
                                            Text("Archived · ${g.members.size.coerceAtLeast(1)} members", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant.copy(alpha = 0.75f))
                                        }
                                        Icon(SharedIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                    if (idx < archivedGroups.lastIndex) AppleHairlineDivider(startInset = 52.dp)
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = spacing.pageMargin, bottom = 18.dp)
                .shadow(elevation = 8.dp, shape = Capsule(), clip = false)
                .applePressClickable(pressedScale = 0.94f, onClick = onNewGroup)
                .testTag("groups_fab_new_group")
                .clip(Capsule())
                .background(colors.success)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                SharedIcons.FolderPlus,
                contentDescription = "New group",
                tint = scheme.onPrimary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                "New group",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onPrimary,
            )
        }
    }
}

@Composable
private fun GroupFilterChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .heightIn(min = 38.dp)
            .applePressClickable(pressedScale = 0.95f, onClick = onClick)
            .testTag(testTag)
            .clip(Capsule())
            .background(if (selected) colors.success else scheme.surface)
            .border(0.75.dp, if (selected) colors.success else scheme.outlineVariant, Capsule())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) scheme.onPrimary else scheme.onSurface,
            maxLines = 1,
        )
    }
}

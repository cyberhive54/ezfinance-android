package com.ezfinance.app.ui.feature.shared

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.SharedNudgeRow
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.SharedHubV8Repository
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.domain.SharedHubLogic
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import java.time.Instant

private enum class UpdatesFilter(val label: String) {
    ALL("All"),
    MONEY("Money"),
    PEOPLE("People"),
    UNREAD("Unread"),
}

internal fun isMoneyEvent(kind: String): Boolean {
    val k = kind.lowercase()
    return "expense" in k || "settl" in k || "payment" in k || "ledger" in k || "split" in k
}

internal fun isPeopleEvent(kind: String): Boolean {
    val k = kind.lowercase()
    return "member" in k || "group_" in k || "joined" in k || "link" in k || "claim" in k || "friend" in k || "contact" in k
}

private fun isUndoableDelete(row: ActivityRow): Boolean {
    val k = row.kind.lowercase()
    val hasEntity = !row.entityId.isNullOrBlank()
    return hasEntity && ("deleted" in k && ("expense" in k || "settl" in k || "payment" in k))
}

internal data class UnreadPartitionResult(
    val newRows: List<ActivityRow>,
    val earlierRows: List<ActivityRow>,
    val matchedActorByRowId: Map<String, String>,
)

/**
 * Matches activity rows against snapshotted unread updates using exact update ID or canonical
 * entity ID (never title substring). Each matched unread update is consumed once so a single
 * update cannot light multiple rows sharing the same entity ID (e.g. an edit and a void).
 */
internal fun partitionUnreadActivityRows(
    rows: List<ActivityRow>,
    unreadSnapshots: List<LocalSyncStore.LocalSharedUpdate>,
): UnreadPartitionResult {
    if (unreadSnapshots.isEmpty()) {
        return UnreadPartitionResult(emptyList(), rows, emptyMap())
    }
    val remaining = unreadSnapshots.toMutableList()
    val newRows = ArrayList<ActivityRow>()
    val earlierRows = ArrayList<ActivityRow>()
    val matchedActors = LinkedHashMap<String, String>()

    for (row in rows) {
        val matchIdx = remaining.indexOfFirst { u ->
            u.id == row.id ||
                (!row.entityId.isNullOrBlank() && (
                    (!u.entityId.isNullOrBlank() && u.entityId == row.entityId) ||
                        (!u.expenseId.isNullOrBlank() && u.expenseId == row.entityId)
                    ))
        }
        if (matchIdx >= 0) {
            val matched = remaining.removeAt(matchIdx)
            newRows.add(row)
            val actor = matched.actorName?.trim().orEmpty()
            if (actor.isNotBlank()) matchedActors[row.id] = actor
        } else {
            earlierRows.add(row)
        }
    }
    return UnreadPartitionResult(newRows, earlierRows, matchedActors)
}

private val SUMMARY_ACTION_VERBS = setOf(
    "added", "updated", "deleted", "created", "restored", "joined", "paid", "settled", "recorded", "removed", "archived",
)

internal fun resolveUpdateActorName(
    row: ActivityRow,
    matchedActor: String?,
    groupName: String?,
): String {
    matchedActor?.trim()?.takeIf(String::isNotBlank)?.let { return it }
    val summary = row.summary.trim()
    if (summary.isNotBlank()) {
        val tokens = summary.split(Regex("\\s+"))
        val verbIdx = tokens.indexOfFirst { it.lowercase() in SUMMARY_ACTION_VERBS }
        if (verbIdx > 0) {
            val candidate = tokens.subList(0, verbIdx).joinToString(" ").trim()
            if (candidate.isNotBlank() && !candidate.equals("a", ignoreCase = true)) {
                return candidate
            }
        }
    }
    return groupName?.trim()?.takeIf(String::isNotBlank) ?: "?"
}

private fun relativeTimeLabel(iso: String): String {
    val ms = runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull() ?: return iso.take(10)
    val diffSec = ((System.currentTimeMillis() - ms) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "just now"
        diffSec < 3600 -> "${diffSec / 60}m ago"
        diffSec < 86400 -> "${diffSec / 3600}h ago"
        diffSec < 604800 -> "${diffSec / 86400}d ago"
        else -> iso.take(10)
    }
}

/**
 * Shared Hub **Updates** tab:
 * - Filters: `All`, `Money`, `People`, `Unread` (no System filter, no actionable queue).
 * - Shows active incoming nudges with inline `Pay / Snooze 24h / Reply` (canned replies only).
 * - Supports inline row expansion showing summary, event metadata, related entity jump card, and Undo.
 */
@Composable
fun SharedUpdatesTab(
    refreshSignal: Int,
    onOpenGroup: (groupId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    var filter by remember { mutableStateOf(UpdatesFilter.ALL) }
    var rows by remember { mutableStateOf<List<ActivityRow>>(emptyList()) }
    var activeNudges by remember { mutableStateOf<List<SharedNudgeRow>>(emptyList()) }
    var groupNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var localRetry by remember { mutableStateOf(0) }
    var expandedRowId by remember { mutableStateOf<String?>(null) }
    var replyTargetNudge by remember { mutableStateOf<SharedNudgeRow?>(null) }
    val undoneEntityIds = remember { mutableStateListOf<String>() }
    val undoingEntityIds = remember { mutableStateListOf<String>() }
    var unreadSnapshots by remember { mutableStateOf<List<LocalSyncStore.LocalSharedUpdate>>(emptyList()) }

    suspend fun reload(snapshotUnread: Boolean = false) {
        val groupsRes = GroupsRepository().load()
        var groupErr: String? = null
        groupsRes
            .onSuccess { groups -> groupNames = groups.associate { it.id to it.name } }
            .onFailure { err -> groupErr = err.message?.takeIf(String::isNotBlank) ?: "Could not load group names." }
        activeNudges = SharedHubV8Repository.listNudges().filter { it.status == "active" }
        val feedRes = ActivityRepository().loadActivity(null)
        feedRes
            .onSuccess { feed ->
                if (snapshotUnread) {
                    val unread = LocalSyncStore.state.value.seenUpdates.filter { !it.read }
                    if (unread.isNotEmpty()) {
                        unreadSnapshots = (unreadSnapshots + unread).distinctBy { it.id }
                        LocalSyncStore.markUpdatesRead(unread.map { it.id })
                    }
                }
                rows = feed.rows
                loadError = groupErr
            }
            .onFailure { err ->
                loadError = err.message?.takeIf(String::isNotBlank) ?: "Could not load updates right now."
            }
        isLoading = false
    }

    fun performUndo(row: ActivityRow) {
        val entityId = row.entityId ?: return
        if (entityId in undoingEntityIds || entityId in undoneEntityIds) return
        val k = row.kind.lowercase()
        undoingEntityIds.add(entityId)
        scope.launch {
            try {
                val repo = GroupsRepository()
                val result = if ("expense" in k) {
                    repo.restoreExpense(entityId, groupId = row.groupId)
                } else {
                    repo.restoreSettlement(entityId, groupId = row.groupId)
                }
                result.onSuccess {
                    undoneEntityIds.add(entityId)
                    Toast.makeText(context, "Restored", Toast.LENGTH_SHORT).show()
                    reload()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Could not undo", Toast.LENGTH_SHORT).show()
                }
            } finally {
                undoingEntityIds.remove(entityId)
            }
        }
    }

    LaunchedEffect(refreshSignal, localRetry) {
        reload(snapshotUnread = true)
    }

    val allPartition = remember(rows, unreadSnapshots) {
        partitionUnreadActivityRows(rows, unreadSnapshots)
    }
    val unreadIds = remember(allPartition) { allPartition.newRows.mapTo(mutableSetOf()) { it.id } }

    val filtered = remember(rows, filter, unreadIds) {
        rows.filter { r ->
            when (filter) {
                UpdatesFilter.ALL -> true
                UpdatesFilter.MONEY -> isMoneyEvent(r.kind)
                UpdatesFilter.PEOPLE -> isPeopleEvent(r.kind)
                UpdatesFilter.UNREAD -> r.id in unreadIds
            }
        }
    }

    val partition = remember(filtered, unreadSnapshots) {
        partitionUnreadActivityRows(filtered, unreadSnapshots)
    }
    val newRows = partition.newRows
    val earlierRows = partition.earlierRows

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(
            start = spacing.pageMargin,
            end = spacing.pageMargin,
            top = 10.dp,
            bottom = 140.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Filter pills: All | Money | People | Unread
        item(key = "updates_filters") {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UpdatesFilter.entries.forEach { f ->
                    val selected = f == filter
                    val label = if (f == UpdatesFilter.UNREAD && unreadIds.isNotEmpty()) "${f.label} (${unreadIds.size})" else f.label
                    Box(
                        Modifier
                            .applePressClickable(pressedScale = 0.94f) { filter = f }
                            .testTag("updates_filter_${f.label.lowercase()}")
                            .clip(Capsule())
                            .background(if (selected) colors.success.copy(alpha = 0.2f) else scheme.surface)
                            .border(
                                1.dp,
                                if (selected) colors.success else scheme.outlineVariant.copy(alpha = 0.55f),
                                Capsule(),
                            )
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) colors.success else scheme.onSurface,
                        )
                    }
                }
            }
        }

        if (activeNudges.isNotEmpty() && (filter == UpdatesFilter.ALL || filter == UpdatesFilter.UNREAD)) {
            item(key = "updates_nudges_hdr") {
                Text(
                    "Nudges (${activeNudges.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 2.dp, top = 2.dp),
                )
            }
            item(key = "updates_nudges_card") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        activeNudges.forEachIndexed { idx, nudge ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    if (nudge.direction == "outgoing") "Sent to ${nudge.targetName}" else "From ${nudge.senderName.ifBlank { "Member" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.success,
                                )
                                Text(nudge.message, style = MaterialTheme.typography.bodySmall, color = scheme.onSurface)
                                if (nudge.direction != "outgoing") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(
                                            "Pay",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.success,
                                            modifier = Modifier
                                                .clickable {
                                                    scope.launch {
                                                        SharedHubV8Repository.updateNudgeStatus(nudge.id, "done")
                                                        nudge.groupId?.let(onOpenGroup)
                                                        reload()
                                                    }
                                                }
                                                .testTag("updates_nudge_pay_${nudge.id}")
                                                .padding(vertical = 4.dp),
                                        )
                                        Text(
                                            "Snooze 24h",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.warning,
                                            modifier = Modifier
                                                .clickable {
                                                    scope.launch {
                                                        SharedHubV8Repository.updateNudgeStatus(
                                                            nudge.id,
                                                            "snoozed",
                                                            snoozedUntilMs = System.currentTimeMillis() + SharedHubLogic.FIXED_SNOOZE_MS,
                                                        )
                                                        reload()
                                                    }
                                                }
                                                .testTag("updates_nudge_snooze_${nudge.id}")
                                                .padding(vertical = 4.dp),
                                        )
                                        Text(
                                            "Reply",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = scheme.primary,
                                            modifier = Modifier
                                                .clickable { replyTargetNudge = nudge }
                                                .testTag("updates_nudge_reply_${nudge.id}")
                                                .padding(vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                            if (idx < activeNudges.lastIndex) AppleHairlineDivider()
                        }
                    }
                }
            }
        }

        if (!isLoading && loadError != null && rows.isNotEmpty()) {
            item(key = "updates_error_banner") {
                EZErrorState(message = loadError!!, onRetry = { localRetry += 1 })
            }
        }

        when {
            isLoading -> item { EZSkeleton(rows = 5) }
            loadError != null && rows.isEmpty() -> item(key = "updates_error") {
                EZErrorState(
                    message = loadError!!,
                    onRetry = {
                        isLoading = true
                        localRetry += 1
                    },
                )
            }
            filtered.isEmpty() -> item {
                AppleGroupedCard {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(SharedIcons.Bell, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
                        Text(
                            if (filter == UpdatesFilter.UNREAD) "You're all caught up" else "No updates yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Expenses, payments, edits, and group changes will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
            else -> {
                if (newRows.isNotEmpty()) {
                    item(key = "hdr_new") {
                        Text(
                            "New",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 2.dp, top = 2.dp),
                        )
                    }
                    item(key = "grp_new") {
                        UpdatesSectionCard(
                            items = newRows,
                            showUnreadDot = true,
                            matchedActorByRowId = partition.matchedActorByRowId,
                            groupNames = groupNames,
                            expandedRowId = expandedRowId,
                            undoneEntityIds = undoneEntityIds,
                            undoingEntityIds = undoingEntityIds,
                            onToggleExpand = { id -> expandedRowId = if (expandedRowId == id) null else id },
                            onOpenGroup = onOpenGroup,
                            onUndo = ::performUndo,
                        )
                    }
                }

                if (earlierRows.isNotEmpty()) {
                    item(key = "hdr_earlier") {
                        Text(
                            "Earlier",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 2.dp, top = 2.dp),
                        )
                    }
                    item(key = "grp_earlier") {
                        UpdatesSectionCard(
                            items = earlierRows,
                            showUnreadDot = false,
                            matchedActorByRowId = partition.matchedActorByRowId,
                            groupNames = groupNames,
                            expandedRowId = expandedRowId,
                            undoneEntityIds = undoneEntityIds,
                            undoingEntityIds = undoingEntityIds,
                            onToggleExpand = { id -> expandedRowId = if (expandedRowId == id) null else id },
                            onOpenGroup = onOpenGroup,
                            onUndo = ::performUndo,
                        )
                    }
                }
            }
        }
    }

    replyTargetNudge?.let { target ->
        AlertDialog(
            onDismissRequest = { replyTargetNudge = null },
            title = { Text("Quick reply") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SharedHubLogic.CANNED_NUDGE_REPLIES.forEach { reply ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(scheme.surfaceVariant.copy(alpha = 0.6f))
                                .clickable {
                                    scope.launch {
                                        SharedHubV8Repository.updateNudgeStatus(target.id, "replied", cannedReply = reply)
                                        replyTargetNudge = null
                                        reload()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(reply, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { replyTargetNudge = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun UpdatesSectionCard(
    items: List<ActivityRow>,
    showUnreadDot: Boolean,
    matchedActorByRowId: Map<String, String>,
    groupNames: Map<String, String>,
    expandedRowId: String?,
    undoneEntityIds: List<String>,
    undoingEntityIds: List<String>,
    onToggleExpand: (String) -> Unit,
    onOpenGroup: (String) -> Unit,
    onUndo: (ActivityRow) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    AppleGroupedCard {
        Column {
            items.forEachIndexed { idx, row ->
                val gName = row.groupId?.let { groupNames[it] }.orEmpty()
                val actor = remember(row.id, row.summary, matchedActorByRowId[row.id], gName) {
                    resolveUpdateActorName(row, matchedActorByRowId[row.id], gName)
                }
                val ago = remember(row.createdAt) { relativeTimeLabel(row.createdAt) }
                val subtitle = listOf(gName, ago).filter { it.isNotBlank() }.joinToString(" · ")
                val entityId = row.entityId
                val isUndoing = entityId != null && entityId in undoingEntityIds
                val showUndo = isUndoableDelete(row) && entityId != null && entityId !in undoneEntityIds
                val expanded = expandedRowId == row.id

                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onToggleExpand(row.id) }
                        .testTag("updates_row_${row.id}")
                        .padding(vertical = 11.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (showUnreadDot) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.success),
                            )
                        }
                        SharedAvatarCircle(name = actor, sizeDp = 36)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                row.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                                maxLines = if (expanded) 8 else 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (showUndo) {
                            Text(
                                if (isUndoing) "Undoing…" else "Undo",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isUndoing) scheme.onSurfaceVariant else colors.success,
                                modifier = Modifier
                                    .let { base ->
                                        if (isUndoing) base else base.applePressClickable(pressedScale = 0.92f) { onUndo(row) }
                                    }
                                    .testTag("updates_undo_${row.id}")
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, start = if (showUnreadDot) 53.dp else 46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(scheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                "Type: ${row.kind.replace('_', ' ')}",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                            if (!row.entityId.isNullOrBlank()) {
                                Text(
                                    "Entity: ${row.entityType ?: "record"} · #${row.entityId.take(8)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            if (!row.groupId.isNullOrBlank()) {
                                Text(
                                    "Open ${gName.ifBlank { "group" }} →",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.success,
                                    modifier = Modifier
                                        .clickable { onOpenGroup(row.groupId) }
                                        .testTag("updates_jump_group_${row.id}")
                                        .padding(vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
                if (idx < items.lastIndex) AppleHairlineDivider(startInset = if (showUnreadDot) 53.dp else 46.dp)
            }
        }
    }
}

package com.ezfinance.app.ui.feature.groups

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SharedCommentRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.GroupBudgetRow
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.model.SharedNudgeRow
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupMemberInput
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.SharedHubV8Repository
import com.ezfinance.app.data.sync.GroupSyncStatus
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.data.sync.NostrRelayPool
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.PayerContribution
import com.ezfinance.app.domain.SharedHubLogic
import com.ezfinance.app.domain.SplitMode
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.feature.shared.GroupInviteAndSyncSheet
import com.ezfinance.app.ui.feature.shared.SendNudgeSheet
import com.ezfinance.app.ui.feature.shared.SharedAvatarCircle
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.feature.shared.SyncStatusBadge
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.feature.shared.nonZeroCurrencyBalances
import com.ezfinance.app.ui.feature.shared.sharedMoney
import com.ezfinance.app.ui.feature.shared.sumByCurrencyExact
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.math.abs

enum class GroupDetailTab(val label: String) {
    EXPENSES("Expenses"),
    BALANCES("Balances"),
    ACTIVITY("Activity"),
    ANALYTICS("Analytics"),
    MEMBERS("Members"),
}

fun expenseTotalsByCurrency(summary: GroupSummary): Map<String, Double> =
    summary.expenses.groupingBy { it.currency }.fold(0.0) { acc, row -> acc + row.amount }

data class GroupDetailUiState(
    val summary: GroupSummary? = null,
    val activity: List<ActivityRow> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val contactsByMemberKey: Map<String, ContactRow> = emptyMap(),
    val commentsByExpense: Map<String, List<SharedCommentRow>> = emptyMap(),
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val deleted: Boolean = false,
    val archived: Boolean = false,
    val banner: String? = null,
    val error: String? = null,
)

class GroupDetailViewModel(
    private val groupsRepository: GroupsRepository,
    private val activityRepository: ActivityRepository,
    private val contactsRepository: ContactsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GroupDetailUiState())
    val uiState: StateFlow<GroupDetailUiState> = _uiState.asStateFlow()

    fun load(groupId: String) {
        _uiState.update { it.copy(isLoading = it.summary == null, error = null) }
        viewModelScope.launch {
            val summary = groupsRepository.load().getOrNull()?.firstOrNull { it.id == groupId }
            if (summary == null) {
                _uiState.update {
                    it.copy(isLoading = false, error = "Group not found or no longer available")
                }
                return@launch
            }
            val activity = activityRepository.loadActivity(groupId).getOrNull()?.rows.orEmpty()
            val allContacts = runCatching {
                contactsRepository.load().getOrThrow().contacts.map { it.contact }
            }.getOrDefault(emptyList())
            val contactNames = allContacts.associate { it.id to it.name }
            val memberNamesMap = summary.members.associate { (it.userId ?: it.id) to it.displayName }
            val mergedNames = contactNames + memberNamesMap

            val engine = if (OfflineRuntime.isInitialized) OfflineRuntime.engine else null
            val maps = engine?.listGroupMemberMaps(OfflineRuntime.activeUserId()).orEmpty().associateBy { it.groupMemberId }
            val contactsById = allContacts.associateBy { it.id }
            val contactsByKey = buildMap {
                summary.members.forEach { m ->
                    val cid = maps[m.id]?.localContactId
                    val c = contactsById[cid]
                    if (c != null) put(m.userId ?: m.id, c)
                }
            }
            val commentsMap = buildMap {
                summary.expenses.forEach { exp ->
                    put(exp.id, groupsRepository.listComments(exp.id))
                }
            }

            _uiState.update {
                it.copy(
                    summary = summary,
                    activity = activity,
                    memberNames = mergedNames,
                    contactsByMemberKey = contactsByKey,
                    commentsByExpense = commentsMap,
                    archived = summary.archived,
                    isLoading = false,
                )
            }
        }
    }

    fun clearBanner() = _uiState.update { it.copy(banner = null, error = null) }

    fun toggleSimplifyDebts(groupId: String, simplify: Boolean) {
        viewModelScope.launch {
            groupsRepository.setSimplifyDebts(groupId, simplify).onSuccess { load(groupId) }
        }
    }

    fun setArchived(groupId: String, archived: Boolean, onDone: () -> Unit = {}) {
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            groupsRepository.setArchived(groupId, archived).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, archived = archived) }
                    onDone()
                    load(groupId)
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, banner = err.message ?: "Could not update group") }
                },
            )
        }
    }

    fun saveExpense(
        groupId: String,
        title: String,
        amount: BigDecimal,
        currency: String,
        date: String,
        mode: SplitMode,
        includedKeys: List<String>,
        payers: List<PayerContribution>,
        exactAmounts: Map<String, BigDecimal>,
        percentages: Map<String, BigDecimal>,
        shareWeights: Map<String, BigDecimal>,
        notes: String?,
        receiptPath: String?,
        receiptMime: String,
        receiptBytes: Long,
        existingId: String?,
        onDone: () -> Unit,
    ) {
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            groupsRepository.saveExpense(
                groupId = groupId,
                title = title,
                amount = amount,
                currency = currency,
                date = date,
                mode = mode,
                includedMemberKeys = includedKeys,
                payers = payers,
                exactAmounts = exactAmounts,
                percentages = percentages,
                shareWeights = shareWeights,
                notes = notes,
                receiptLocalPath = receiptPath,
                receiptMime = receiptMime,
                receiptBytes = receiptBytes,
                existingExpenseId = existingId,
            ).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, banner = if (existingId == null) "Expense added" else "Expense updated") }
                    onDone()
                    load(groupId)
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, banner = err.message ?: "Could not save expense") }
                },
            )
        }
    }

    fun deleteExpense(groupId: String, expenseId: String, onDone: () -> Unit) {
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            groupsRepository.deleteExpense(expenseId, groupId = groupId).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, banner = "Expense moved to trash") }
                    onDone()
                    load(groupId)
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, banner = err.message ?: "Could not delete expense") }
                },
            )
        }
    }

    fun deleteSettlement(groupId: String, settlementId: String, onDone: () -> Unit = {}) {
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            groupsRepository.deleteSettlement(settlementId, groupId = groupId).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, banner = "Payment deleted") }
                    onDone()
                    load(groupId)
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, banner = err.message ?: "Could not delete payment") }
                },
            )
        }
    }

    fun addMember(groupId: String, input: GroupMemberInput, onDone: () -> Unit) {
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            groupsRepository.addMember(groupId, input).fold(
                onSuccess = { (member, _) ->
                    _uiState.update { it.copy(isBusy = false, banner = "Added ${member.displayName}") }
                    onDone()
                    load(groupId)
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, banner = err.message ?: "Could not add member") }
                },
            )
        }
    }

    fun updateGroup(groupId: String, name: String, icon: String?, simplifyDebts: Boolean, onDone: () -> Unit) {
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            groupsRepository.updateGroup(groupId, name, icon, null, simplifyDebts, archived = _uiState.value.archived).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, banner = "Group updated") }
                    onDone()
                    load(groupId)
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, banner = err.message ?: "Could not update group") }
                },
            )
        }
    }

    fun deleteGroup(groupId: String, onDone: () -> Unit) {
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            groupsRepository.deleteGroup(groupId).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, deleted = true) }
                    onDone()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, banner = err.message ?: "Could not delete group") }
                },
            )
        }
    }

    fun recordSettle(
        groupId: String,
        fromUserId: String,
        toUserId: String,
        amount: Double,
        currency: String,
        method: String = "cash",
    ) {
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            groupsRepository.settle(
                groupId = groupId,
                fromUserId = fromUserId,
                toUserId = toUserId,
                amount = amount,
                currency = currency,
                date = LocalDate.now().toString(),
                method = method,
            ).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, banner = "Settlement recorded") }
                    load(groupId)
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, banner = err.message ?: "Could not record settlement") }
                },
            )
        }
    }
}

/**
 * Full-screen **Per-Group Detail** screen (NO dock, NO app header):
 * - Top bar: back arrow, group name, live sync badge (online groups only, left of `⋮`), and `⋮` popup
 *   menu (`Add from your people`, `Add someone new`, `Edit group`, `Archive group`).
 * - Emerald **Your balance** hero card with progress bar & overlapping avatars.
 * - `Settle up` & `Invite / QR` buttons opening dedicated full-screen pages.
 * - 4 tabs: `Expenses (N)`, `Balances (N)`, `Activity`, `Analytics` (Chat deferred).
 * - Floating bottom-right emerald `+ Add expense` pill.
 */
@Composable
fun GroupDetailScreen(
    groupId: String,
    viewModel: GroupDetailViewModel,
    onBack: () -> Unit = {},
    onOpenSettle: (fromKey: String, toKey: String, amount: String) -> Unit = { _, _, _ -> },
    onOpenInvite: () -> Unit = {},
    onOpenExpenseDetail: (expenseId: String) -> Unit = {},
    onOpenPaymentDetail: (settlementId: String) -> Unit = {},
    onOpenAddExpense: (expenseId: String) -> Unit = {},
    onOpenEditGroup: () -> Unit = {},
    onOpenClaimName: () -> Unit = {},
    onOpenCsvImport: () -> Unit = {},
    onOpenFriendProfile: (contactId: String) -> Unit = {},
    onSwitchGroup: (groupId: String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val currentUserId = remember { OfflineRuntime.activeUserId() }

    LaunchedEffect(groupId) { viewModel.load(groupId) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, groupId) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.load(groupId)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val syncState by LocalSyncStore.state.collectAsState()
    val syncProfile = syncState.profiles[groupId]
    val isOnlineGroup = syncProfile?.isLive == true
    val syncStatus by NostrRelayPool.statusForGroup(groupId).collectAsState()
    val pendingExpenseIds = remember(syncState.opsByGroup, groupId) { LocalSyncStore.pendingExpenseIds(groupId) }
    val pendingSettlementIds = remember(syncState.opsByGroup, groupId) { LocalSyncStore.pendingSettlementIds(groupId) }

    var tab by remember { mutableStateOf(GroupDetailTab.EXPENSES) }
    var expenseFilterState by remember { mutableStateOf(SharedHubLogic.GroupExpenseFilter()) }
    var showExpenseFilterSheet by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var selectedMemberForSheet by remember { mutableStateOf<GroupMemberRow?>(null) }
    var groupBudget by remember(groupId) { mutableStateOf<GroupBudgetRow?>(null) }
    var groupNudges by remember(groupId) { mutableStateOf<List<SharedNudgeRow>>(emptyList()) }
    var nudgeTargetMember by remember { mutableStateOf<GroupMemberRow?>(null) }
    var nudgeReloadTick by remember { mutableStateOf(0) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showGroupSwitcher by remember { mutableStateOf(false) }
    var switchGroups by remember { mutableStateOf<List<GroupSummary>>(emptyList()) }
    LaunchedEffect(groupId) {
        switchGroups = GroupsRepository().load().getOrNull().orEmpty()
    }
    var showAddFromPeople by remember { mutableStateOf(false) }
    var showAddMemberSheet by remember { mutableStateOf(false) }
    var showArchiveConfirm by remember { mutableStateOf(false) }
    var showSyncSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var selectedSettlement by remember { mutableStateOf<SettlementRow?>(null) }
    val uiScope = rememberCoroutineScope()

    LaunchedEffect(groupId, state.summary?.updatedAtSafe(), nudgeReloadTick) {
        groupBudget = SharedHubV8Repository.getGroupBudget(groupId)
        groupNudges = SharedHubV8Repository.listNudges(groupId = groupId)
        val s = state.summary ?: return@LaunchedEffect
        if (SharedHubLogic.shouldAutoArchiveAtEnd(s.endDate, s.autoArchiveAtEnd, s.archived)) {
            GroupsRepository().updateGroup(
                groupId = s.id,
                name = s.name,
                icon = s.icon,
                color = s.color,
                simplifyDebts = s.simplifyDebts,
                archived = true,
                activityMessage = "Auto-archived group at end date",
            ).onSuccess {
                viewModel.load(groupId)
            }
        }
    }

    if (showSettings && state.summary != null) {
        GroupSettingsScreen(
            summary = state.summary!!,
            onBack = { showSettings = false },
            onChanged = { viewModel.load(groupId) },
        )
        return
    }

    val listState = rememberLazyListState()

    Box(
        modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            // Custom top bar: Back | Group name | (Live Sync badge for online only) | ⋮ menu
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("group_detail_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
                }
                val ringColor = when {
                    !isOnlineGroup -> scheme.onSurfaceVariant.copy(alpha = 0.55f)
                    syncStatus is GroupSyncStatus.OfflineQueued || syncStatus is GroupSyncStatus.Syncing -> colors.warning
                    else -> colors.success
                }
                val activeBudgetStatus = remember(groupBudget, state.summary) {
                    val b = groupBudget
                    val s = state.summary
                    if (b != null && s != null && (b.groupCapMinor ?: 0L) > 0L) {
                        SharedHubLogic.computeGroupBudgetStatus(b, s.expenses, s.shares, s.startDate, s.endDate)
                    } else null
                }
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .border(2.dp, ringColor, CircleShape)
                        .background(scheme.surfaceVariant.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (activeBudgetStatus != null) {
                        CircularProgressIndicator(
                            progress = { activeBudgetStatus.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.size(38.dp),
                            color = if (activeBudgetStatus.pct >= 100) colors.destructive else ringColor,
                            trackColor = Color.Transparent,
                            strokeWidth = 2.5.dp,
                        )
                    }
                    Text(state.summary?.icon?.takeIf { it.isNotBlank() } ?: "✨", fontSize = 16.sp)
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Box {
                        Row(
                            Modifier
                                .widthIn(max = 210.dp)
                                .clip(Capsule())
                                .background(scheme.surface)
                                .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.85f), Capsule())
                                .applePressClickable(pressedScale = 0.97f) { showGroupSwitcher = true }
                                .testTag("group_detail_title_selector")
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = state.summary?.name ?: "Group",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Icon(
                                imageVector = SharedIcons.ChevronDown,
                                contentDescription = "Switch group",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showGroupSwitcher,
                            onDismissRequest = { showGroupSwitcher = false },
                        ) {
                            switchGroups.forEach { g ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(g.icon?.takeIf { it.isNotBlank() } ?: "\uD83D\uDC65", fontSize = 16.sp)
                                            Text(
                                                g.name,
                                                fontWeight = if (g.id == groupId) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (g.archived) {
                                                Text(
                                                    "Archived",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    },
                                    leadingIcon = if (g.id == groupId) {
                                        {
                                            Icon(
                                                imageVector = SharedIcons.Check,
                                                contentDescription = "Selected",
                                                tint = colors.success,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        showGroupSwitcher = false
                                        if (g.id != groupId) onSwitchGroup(g.id)
                                    },
                                    modifier = Modifier.testTag("group_switch_${g.id}"),
                                )
                            }
                        }
                    }
                    val countdown = remember(state.summary?.startDate, state.summary?.endDate) {
                        SharedHubLogic.computeGroupCountdown(state.summary?.startDate, state.summary?.endDate)
                    }
                    if (countdown != null) {
                        val rangeTxt = listOfNotNull(state.summary?.startDate, state.summary?.endDate).joinToString(" – ")
                        Text(
                            text = if (rangeTxt.isNotBlank()) "$rangeTxt · ${countdown.label}" else countdown.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (countdown.kind == SharedHubLogic.CountdownKind.ENDED) colors.warning else scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (isOnlineGroup) {
                    SyncStatusBadge(
                        status = if (syncStatus is GroupSyncStatus.OfflineOnly) GroupSyncStatus.Connecting else syncStatus,
                        onClick = { showSyncSheet = true },
                    )
                }
                if (state.summary != null) {
                    IconButton(
                        onClick = { showSettings = true },
                        modifier = Modifier.testTag("group_detail_settings_button"),
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Group settings", tint = scheme.onSurface)
                    }
                }
                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.testTag("group_detail_more_button"),
                    ) {
                        Icon(SharedIcons.MoreVert, contentDescription = "Group options", tint = scheme.onSurface)
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Add from your people") },
                            onClick = {
                                showOverflowMenu = false
                                showAddFromPeople = true
                            },
                            modifier = Modifier.testTag("group_menu_add_from_people"),
                        )
                        DropdownMenuItem(
                            text = { Text("Add someone new") },
                            onClick = {
                                showOverflowMenu = false
                                showAddMemberSheet = true
                            },
                            modifier = Modifier.testTag("group_menu_add_someone_new"),
                        )
                        DropdownMenuItem(
                            text = { Text("Edit group") },
                            onClick = {
                                showOverflowMenu = false
                                onOpenEditGroup()
                            },
                            modifier = Modifier.testTag("group_menu_edit_group"),
                        )
                        if (state.summary?.members.orEmpty().any { it.status == "placeholder" }) {
                            DropdownMenuItem(
                                text = { Text("Claim your name") },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenClaimName()
                                },
                                modifier = Modifier.testTag("group_menu_claim_name"),
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Import CSV") },
                            onClick = {
                                showOverflowMenu = false
                                onOpenCsvImport()
                            },
                            modifier = Modifier.testTag("group_menu_import_csv"),
                        )
                        DropdownMenuItem(
                            text = { Text("Group settings") },
                            onClick = {
                                showOverflowMenu = false
                                showSettings = true
                            },
                            modifier = Modifier.testTag("group_menu_settings"),
                        )
                    }
                }
            }

            when {
                state.deleted -> {
                    LaunchedEffect(Unit) { onBack() }
                }
                state.isLoading -> Box(Modifier.padding(horizontal = spacing.pageMargin)) { EZSkeleton(rows = 5) }
                state.error != null -> Box(Modifier.padding(horizontal = spacing.pageMargin)) {
                    EZErrorState(message = state.error!!, onRetry = { viewModel.load(groupId) })
                }
                state.summary != null -> {
                    val summary = state.summary!!
                    val nonZeroNets = nonZeroCurrencyBalances(summary.myNetByCurrency, summary.currency)
                    val spentByCurrency = sumByCurrencyExact(summary.expenses.map { it.currency to it.amount })
                    val orderedSpent = nonZeroCurrencyBalances(spentByCurrency, summary.currency)
                    val totalMembers = summary.members.size.coerceAtLeast(1)
                    val settledMembers = summary.members.count { m ->
                        val key = m.userId ?: m.id
                        val nets = summary.memberNets.filter { it.memberId == key }
                        nets.isEmpty() || nets.all { CurrencySpec.isZero(it.amount, it.currency) }
                    }
                    val progressFrac = (settledMembers.toFloat() / totalMembers.toFloat()).coerceIn(0f, 1f)
                    val defaultSuggestion = summary.suggestions.firstOrNull { it.fromUserId == currentUserId || it.toUserId == currentUserId }
                        ?: summary.suggestions.firstOrNull()

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = PaddingValues(
                            start = spacing.pageMargin,
                            end = spacing.pageMargin,
                            top = 6.dp,
                            bottom = 110.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (summary.archived) {
                            item(key = "archived_banner") {
                                AppleGroupedCard {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Archived · Read-only", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.warning)
                                            Text("Excluded from People balances.", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                        }
                                        TextButton(onClick = { uiScope.launch { GroupsRepository().updateGroup(groupId = summary.id, name = summary.name, icon = summary.icon, color = summary.color, simplifyDebts = summary.simplifyDebts, archived = false, activityMessage = "Restored group ${summary.name}").onSuccess { viewModel.load(groupId) } } }) { Text("Restore", fontWeight = FontWeight.Bold) }
                                    }
                                }
                            }
                        }

                        if (SharedHubLogic.shouldPromptSettleAtEnd(summary.endDate, summary.archived, summary.endPromptDismissed, nonZeroNets.isNotEmpty())) {
                            item(key = "settle_end_banner") {
                                AppleGroupedCard {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Group reached its end date", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.success)
                                            Text("Ready to settle remaining balances?", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                        }
                                        TextButton(onClick = {
                                            val d = defaultSuggestion
                                            onOpenSettle(d?.fromUserId ?: "", d?.toUserId ?: "", d?.amount?.let { "%.2f".format(java.util.Locale.US, it) } ?: "")
                                        }) { Text("Settle up", fontWeight = FontWeight.Bold) }
                                    }
                                }
                            }
                        }

                        state.banner?.let { banner ->
                            item(key = "banner") {
                                AppleGroupedCard {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(banner, style = MaterialTheme.typography.bodySmall, color = colors.success, modifier = Modifier.weight(1f))
                                        TextButton(onClick = viewModel::clearBanner) { Text("OK") }
                                    }
                                }
                            }
                        }

                        // Emerald "Your balance" hero card matching screenshots
                        item(key = "hero_card") {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF0A4733), Color(0xFF0C3A2C)),
                                        ),
                                    )
                                    .border(1.dp, colors.success.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
                                    .padding(18.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Your balance", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.72f))
                                            if (nonZeroNets.isEmpty()) {
                                                Text(
                                                    "All settled up",
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF4BE3A1),
                                                )
                                            } else {
                                                val (firstCur, firstNet) = nonZeroNets.first()
                                                if (firstNet > 0) {
                                                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Text(
                                                            sharedMoney(firstCur, firstNet),
                                                            style = MaterialTheme.typography.headlineMedium.merge(AppleTnumStyle),
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF4BE3A1),
                                                        )
                                                        Text("get back", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 4.dp))
                                                    }
                                                } else {
                                                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Text(
                                                            sharedMoney(firstCur, abs(firstNet)),
                                                            style = MaterialTheme.typography.headlineMedium.merge(AppleTnumStyle),
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFFFFB26B),
                                                        )
                                                        Text("to pay", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 4.dp))
                                                    }
                                                }
                                                nonZeroNets.drop(1).forEach { (extraCur, extraNet) ->
                                                    val sign = if (extraNet > 0) "+" else "−"
                                                    Text(
                                                        "$sign${sharedMoney(extraCur, abs(extraNet))} ${if (extraNet > 0) "get back" else "to pay"}",
                                                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (extraNet > 0) Color(0xFF4BE3A1) else Color(0xFFFFB26B),
                                                    )
                                                }
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Group spent", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.72f))
                                            if (orderedSpent.isEmpty()) {
                                                Text(
                                                    sharedMoney(summary.currency, 0.0),
                                                    style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                )
                                            } else {
                                                val (firstSpentCur, firstSpentAmt) = orderedSpent.first()
                                                Text(
                                                    sharedMoney(firstSpentCur, firstSpentAmt),
                                                    style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                )
                                                orderedSpent.drop(1).forEach { (extraCur, extraAmt) ->
                                                    Text(
                                                        sharedMoney(extraCur, extraAmt),
                                                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                                                        color = Color.White.copy(alpha = 0.82f),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Progress bar
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(Capsule())
                                            .background(Color.White.copy(alpha = 0.16f)),
                                    ) {
                                        if (progressFrac > 0f) {
                                            Box(
                                                Modifier
                                                    .fillMaxWidth(progressFrac)
                                                    .fillMaxHeight()
                                                    .clip(Capsule())
                                                    .background(Color(0xFF4BE3A1)),
                                            )
                                        }
                                    }

                                    // Overlapping avatars + "X of Y settled up"
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        val shown = summary.members.take(4)
                                        Box(Modifier.width((26 + (shown.size - 1).coerceAtLeast(0) * 16).dp).height(26.dp)) {
                                            shown.forEachIndexed { idx, m ->
                                                Box(Modifier.offset(x = (idx * 16).dp)) {
                                                    SharedAvatarCircle(name = m.displayName, sizeDp = 26)
                                                }
                                            }
                                        }
                                        Text(
                                            "$settledMembers of $totalMembers settled up",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.82f),
                                        )
                                    }
                                }
                            }
                        }

                        // Side-by-side Settle up & Invite / QR buttons
                        item(key = "hero_actions") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .applePressClickable(pressedScale = 0.96f) {
                                            val d = defaultSuggestion
                                            onOpenSettle(
                                                d?.fromUserId ?: "",
                                                d?.toUserId ?: "",
                                                d?.amount?.let { "%.2f".format(java.util.Locale.US, it) } ?: "",
                                            )
                                        }
                                        .testTag("group_open_settle_button")
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(scheme.surface)
                                        .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(SharedIcons.Handshake, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(7.dp))
                                    Text("Settle up", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.success)
                                }
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .applePressClickable(pressedScale = 0.96f, onClick = onOpenInvite)
                                        .testTag("group_open_invite_button")
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(scheme.surface)
                                        .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(SharedIcons.Link, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(7.dp))
                                    Text("Invite", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.success)
                                }
                            }
                        }

                        // 4 Tabs: Expenses (N), Balances (N), Activity, Analytics (no Chat for now)
                        item(key = "detail_tabs") {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                GroupDetailTab.entries.forEach { t ->
                                    val selected = t == tab
                                    val countBadge = when (t) {
                                        GroupDetailTab.EXPENSES -> summary.expenses.size.takeIf { it > 0 }
                                        GroupDetailTab.BALANCES -> summary.suggestions.size.takeIf { it > 0 }
                                        else -> null
                                    }
                                    Row(
                                        Modifier
                                            .applePressClickable(pressedScale = 0.94f) { tab = t }
                                            .testTag("group_tab_${t.label.lowercase()}")
                                            .clip(Capsule())
                                            .background(if (selected) colors.success.copy(alpha = 0.2f) else Color.Transparent)
                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            t.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) colors.success else scheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                        if (countBadge != null) {
                                            Box(
                                                Modifier
                                                    .clip(CircleShape)
                                                    .background(if (selected) colors.success.copy(alpha = 0.3f) else scheme.surfaceVariant)
                                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    "$countBadge",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (selected) colors.success else scheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        when (tab) {
                            GroupDetailTab.EXPENSES -> {
                                val filteredExpenses = SharedHubLogic.filterGroupExpenses(
                                    expenses = summary.expenses,
                                    shares = summary.shares,
                                    filter = expenseFilterState,
                                    currentUserId = currentUserId,
                                )
                                item(key = "v8_expense_filters") {
                                    GroupExpenseInlineFilters(
                                        filter = expenseFilterState,
                                        onSelectInline = { mode -> expenseFilterState = expenseFilterState.copy(inlineMode = mode) },
                                        onOpenSheet = { showExpenseFilterSheet = true },
                                    )
                                }
                                expensesTabContent(
                                    summary = summary.copy(expenses = filteredExpenses),
                                    currentUserId = currentUserId,
                                    memberNames = state.memberNames,
                                    filterKey = expenseFilterState.inlineMode,
                                    locale = locale,
                                    onSelectFilter = { mode -> expenseFilterState = expenseFilterState.copy(inlineMode = mode) },
                                    onEditExpense = { exp -> onOpenExpenseDetail(exp.id) },
                                    onTapSettlement = { st -> onOpenPaymentDetail(st.id) },
                                    showInlineFilters = false,
                                    pendingExpenseIds = pendingExpenseIds,
                                    pendingSettlementIds = pendingSettlementIds,
                                )
                            }
                            GroupDetailTab.BALANCES -> balancesTabContent(
                                summary = summary,
                                currentUserId = currentUserId,
                                memberNames = state.memberNames,
                                onToggleSimplify = { on -> viewModel.toggleSimplifyDebts(groupId, on) },
                                onSettleDebt = { fromKey, toKey, amount ->
                                    onOpenSettle(fromKey, toKey, "%.2f".format(java.util.Locale.US, amount))
                                },
                                onRecordPayment = { onOpenSettle("", "", "") },
                            )
                            GroupDetailTab.ACTIVITY -> {
                                val firstOther = summary.members.firstOrNull { (it.userId ?: it.id) != currentUserId && it.status != "removed" }
                                if (firstOther != null || groupNudges.isNotEmpty()) {
                                    item(key = "grp_activity_nudge_hdr") {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                if (groupNudges.isEmpty()) "Activity & nudges" else "Nudges (${groupNudges.size})",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = scheme.onSurfaceVariant,
                                            )
                                            if (firstOther != null) {
                                                Text(
                                                    "Send nudge",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.success,
                                                    modifier = Modifier
                                                        .applePressClickable { nudgeTargetMember = firstOther }
                                                        .testTag("group_activity_send_nudge_button")
                                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                if (groupNudges.isNotEmpty()) {
                                    item(key = "grp_activity_nudges_card") {
                                        AppleGroupedCard {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                groupNudges.forEachIndexed { idx, n ->
                                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text(
                                                            if (n.direction == "outgoing") "Sent to ${n.targetName}" else "From ${n.senderName}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = colors.success,
                                                        )
                                                        Text(n.message, style = MaterialTheme.typography.bodySmall)
                                                    }
                                                    if (idx < groupNudges.lastIndex) com.ezfinance.app.ui.common.AppleHairlineDivider()
                                                }
                                            }
                                        }
                                    }
                                }
                                groupActivityTabContent(
                                    activity = state.activity,
                                    actorFallbackName = state.memberNames[currentUserId] ?: LocalSyncStore.identity().displayName,
                                )
                            }
                            GroupDetailTab.ANALYTICS -> analyticsTabContent(
                                summary = summary,
                                currentUserId = currentUserId,
                                memberNames = state.memberNames,
                                onOpenInvite = onOpenInvite,
                                onOpenSettle = {
                                    val d = defaultSuggestion
                                    onOpenSettle(
                                        d?.fromUserId ?: "",
                                        d?.toUserId ?: "",
                                        d?.amount?.let { "%.2f".format(java.util.Locale.US, it) } ?: "",
                                    )
                                },
                                groupBudget = groupBudget,
                                onDrillDownExpenseFilter = { filter ->
                                    expenseFilterState = filter
                                    tab = GroupDetailTab.EXPENSES
                                },
                                onOpenBudgetSettings = { showSettings = true },
                            )
                            GroupDetailTab.MEMBERS -> groupMembersTabContent(
                                summary = summary,
                                currentUserId = currentUserId,
                                contactsByMemberKey = state.contactsByMemberKey,
                                onMemberClick = { selectedMemberForSheet = it },
                                onAddMember = { showAddFromPeople = true },
                            )
                        }
                    }
                }
            }
        }

        // Bottom-right floating `+ Add expense` emerald pill (hidden when archived/read-only)
        if (state.summary != null && !state.deleted && !state.summary!!.archived) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = spacing.pageMargin, bottom = 20.dp)
                    .shadow(elevation = 8.dp, shape = Capsule(), clip = false)
                    .applePressClickable(pressedScale = 0.94f) {
                        onOpenAddExpense("")
                    }
                    .testTag("group_add_expense_button")
                    .clip(Capsule())
                    .background(colors.success)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(SharedIcons.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Text("Add expense", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }

    val summary = state.summary
    if (showAddFromPeople && summary != null) {
        AddToGroupSheet(
            groupId = groupId,
            groupName = summary.name,
            existingMemberNames = summary.members.map { it.displayName }.toSet(),
            onDismiss = { showAddFromPeople = false },
            onAddSomeoneNew = { showAddMemberSheet = true },
            onMembersAdded = {
                showAddFromPeople = false
                viewModel.load(groupId)
            },
        )
    }

    if (showAddMemberSheet) {
        AddGroupMemberSheet(
            isBusy = state.isBusy,
            onAdd = { input -> viewModel.addMember(groupId, input) { showAddMemberSheet = false } },
            onDismiss = { showAddMemberSheet = false },
        )
    }

    if (showArchiveConfirm && summary != null) {
        AlertDialog(
            onDismissRequest = { showArchiveConfirm = false },
            title = { Text("Archive \"${summary.name}\"?") },
            text = { Text("This hides the group from your active list. You can restore it anytime from the Archived section in Groups.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showArchiveConfirm = false
                        viewModel.setArchived(groupId, true) {
                            Toast.makeText(context, "Archived ${summary.name}", Toast.LENGTH_SHORT).show()
                            onBack()
                        }
                    },
                ) { Text("Archive", color = colors.warning, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveConfirm = false }) { Text("Cancel") }
            },
        )
    }

    selectedSettlement?.let { st ->
        AlertDialog(
            onDismissRequest = { selectedSettlement = null },
            title = { Text("Payment · ${sharedMoney(st.currency, st.amount)}") },
            text = { Text("Recorded on ${st.date} via ${st.method.uppercase(locale)}.${if (!st.notes.isNullOrBlank()) "\n\n${st.notes}" else ""}") },
            confirmButton = {
                TextButton(onClick = { selectedSettlement = null }) { Text("Close") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        selectedSettlement = null
                        viewModel.deleteSettlement(groupId, st.id)
                    },
                ) { Text("Delete", color = colors.destructive) }
            },
        )
    }

    if (showSyncSheet && summary != null) {
        GroupInviteAndSyncSheet(
            groupId = groupId,
            groupName = summary.name,
            emoji = summary.icon?.takeIf { it.isNotBlank() } ?: "🍕",
            currency = summary.currency,
            onDismiss = { showSyncSheet = false },
        )
    }

    if (showExportSheet && summary != null) {
        GroupExportSheet(
            summary = summary,
            memberNames = state.memberNames,
            onDismiss = { showExportSheet = false },
        )
    }

    if (showExpenseFilterSheet && summary != null) {
        GroupExpenseFilterSheet(
            initial = expenseFilterState,
            summary = summary,
            onApply = { expenseFilterState = it },
            onDismiss = { showExpenseFilterSheet = false },
        )
    }

    selectedMemberForSheet?.let { member ->
        if (summary != null) {
            val key = member.userId ?: member.id
            val linked = state.contactsByMemberKey[key] ?: state.contactsByMemberKey[member.id]
            GroupMemberDetailSheet(
                member = member,
                summary = summary,
                currentUserId = currentUserId,
                linkedContact = linked,
                onDismiss = { selectedMemberForSheet = null },
                onSettleWithMember = {
                    val d = summary.suggestions.firstOrNull {
                        it.fromUserId == key || it.toUserId == key
                    }
                    onOpenSettle(d?.fromUserId ?: currentUserId, d?.toUserId ?: key, d?.amount?.let { "%.2f".format(java.util.Locale.US, it) } ?: "")
                },
                onFilterTheirExpenses = {
                    expenseFilterState = SharedHubLogic.GroupExpenseFilter(memberId = key)
                    tab = GroupDetailTab.EXPENSES
                },
                onOpenInviteOrClaim = {
                    if (member.status == "placeholder") onOpenClaimName() else onOpenInvite()
                },
                onOpenFriendProfile = { contact ->
                    onOpenFriendProfile(contact.id)
                },
                onRemoveMember = {
                    uiScope.launch {
                        GroupsRepository().removeMember(summary.id, member).onSuccess {
                            Toast.makeText(context, "${member.displayName} removed", Toast.LENGTH_SHORT).show()
                            viewModel.load(groupId)
                        }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Could not remove member", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
        }
    }

    nudgeTargetMember?.let { target ->
        if (summary != null) {
            SendNudgeSheet(
                targetName = target.displayName,
                groupId = summary.id,
                groupName = summary.name,
                targetMemberId = target.id,
                recipientPubKey = SharedHubLogic.resolveMemberPubKey(
                    memberId = target.id,
                    memberUserId = target.userId,
                    ops = LocalSyncStore.opsForGroup(summary.id),
                    approvedMemberPubKeys = syncProfile?.approvedMemberPubKeys.orEmpty(),
                    myPubKeyHex = LocalSyncStore.identity().pubKeyHex,
                ),
                isPlaceholderOrOffline = target.status == "placeholder" || !isOnlineGroup,
                onSent = { nudgeReloadTick++ },
                onDismiss = { nudgeTargetMember = null },
            )
        }
    }

}

private fun GroupSummary.updatedAtSafe(): String =
    "${expenses.size}_${settlements.size}_${archived}_${startDate.orEmpty()}_${endDate.orEmpty()}"

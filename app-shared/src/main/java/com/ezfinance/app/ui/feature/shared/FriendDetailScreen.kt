package com.ezfinance.app.ui.feature.shared

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.ContactInput
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.SharedNudgeRow
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.ContactSummary
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupMemberInput
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.SharedHubV8Repository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.directContactId
import com.ezfinance.app.data.repository.isDirectGroup
import com.ezfinance.app.data.sync.GroupSyncStatus
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.data.sync.NostrRelayPool
import com.ezfinance.app.domain.SharedHubLogic
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Full-screen **Friend detail** screen (NO dock, NO app header):
 * - Per-currency Hero balance across non-archived shared groups + hidden 1-on-1 direct ledger
 *   (never sums different currencies together).
 * - **Connect online** action for offline friends (with history policy & group safety).
 * - `I gave` / `I got` opening full-screen [FriendDirectEntryScreen] with currency, date, time, note & receipt.
 * - Pilled tabs: **Transactions** (default & first), **Analytics**, **Activity** — combining
 *   direct 1-on-1 entries and non-archived shared group records.
 */
@Composable
fun FriendDetailScreen(
    contactKey: String,
    onBack: () -> Unit,
    onOpenGroup: (groupId: String) -> Unit,
    onOpenSettle: (groupId: String, from: String, to: String, amount: String) -> Unit,
    onOpenDirectEntry: (contactKey: String, iGave: Boolean) -> Unit = { _, _ -> },
    onOpenDirectDetail: (contactKey: String, groupId: String, expenseId: String) -> Unit = { _, _, _ -> },
    onOpenGroupExpenseDetail: (groupId: String, expenseId: String) -> Unit = { _, _ -> },
    onOpenPaymentDetail: (groupId: String, settlementId: String) -> Unit = { _, _ -> },
    onOpenJoinGroup: () -> Unit = {},
    onOpenOtherFriend: (contactKey: String) -> Unit = {},
    onSwitchFriend: (contactKey: String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val fmt = LocalFormatPreferences.current
    val currentUserId = remember { OfflineRuntime.activeUserId() }

    var isLoading by remember { mutableStateOf(true) }
    var contactSummary by remember { mutableStateOf<ContactSummary?>(null) }
    var activeGroups by remember { mutableStateOf<List<GroupSummary>>(emptyList()) }
    var activityByGroup by remember { mutableStateOf<Map<String, Pair<GroupSummary, List<ActivityRow>>>>(emptyMap()) }
    var friendNudges by remember { mutableStateOf<List<SharedNudgeRow>>(emptyList()) }
    var resolvedName by remember { mutableStateOf("Friend") }
    var reloadTick by remember { mutableIntStateOf(0) }

    var selectedTab by remember { mutableStateOf(FriendDetailTab.TRANSACTIONS) }
    var txFilter by remember { mutableStateOf(FriendTxFilter.ALL) }
    var selectedCurrency by remember { mutableStateOf("") }
    var analyticsIncludeGroups by remember { mutableStateOf(true) }

    var showReminderSheet by remember { mutableStateOf(false) }
    var showPickGroupToSettle by remember { mutableStateOf(false) }
    var showAddToGroupSheet by remember { mutableStateOf(false) }
    var showEditContactSheet by remember { mutableStateOf(false) }
    var showConnectSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showFriendSwitcher by remember { mutableStateOf(false) }
    var allContacts by remember { mutableStateOf<List<ContactSummary>>(emptyList()) }
    var showSyncSheet by remember { mutableStateOf(false) }
    var syncSheetGroupId by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        val loadedContacts = ContactsRepository().load().getOrNull()?.contacts.orEmpty()
        allContacts = loadedContacts
        // Archived groups are ALWAYS hidden on the Friend page.
        val loadedGroups = GroupsRepository().load().getOrDefault(emptyList()).filterNot { it.archived }
        activeGroups = loadedGroups

        val cleanKey = contactKey.trim()
        val byContact = when {
            cleanKey.startsWith("c-") -> loadedContacts.firstOrNull { it.contact.id == cleanKey.removePrefix("c-") }
            else -> loadedContacts.firstOrNull {
                it.contact.id == cleanKey || it.contact.name.equals(cleanKey.removePrefix("name:"), ignoreCase = true)
            }
        }
        contactSummary = byContact
        resolvedName = when {
            byContact != null -> byContact.contact.name
            cleanKey.startsWith("name:") -> cleanKey.removePrefix("name:")
            cleanKey.startsWith("m-") -> {
                val memberKey = cleanKey.removePrefix("m-")
                loadedGroups.flatMap { it.members }
                    .firstOrNull { (it.userId ?: it.id) == memberKey }?.displayName ?: "Friend"
            }
            else -> loadedContacts.firstOrNull { it.contact.id == cleanKey }?.contact?.name ?: "Friend"
        }

        val (gRows, _) = activeGroupsForFriend(loadedGroups, byContact?.contact?.id, resolvedName, currentUserId)
        val actRepo = ActivityRepository()
        val groupsById = loadedGroups.associateBy { it.id }
        val actMap = LinkedHashMap<String, Pair<GroupSummary, List<ActivityRow>>>()
        for (gr in gRows) {
            val g = groupsById[gr.groupId] ?: continue
            val rows = actRepo.loadActivity(g.id).getOrNull()?.rows.orEmpty()
            actMap[g.id] = g to rows
        }
        activityByGroup = actMap
        friendNudges = SharedHubV8Repository.listNudges(contactId = contactSummary?.contact?.id ?: contactKey)
        isLoading = false
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, contactKey) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) reloadTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(contactKey, reloadTick) { reload() }

    val defaultCurrency = remember(fmt.defaultCurrency) {
        fmt.defaultCurrency.trim().uppercase().ifBlank { "INR" }
    }

    val (groupRows, memberKeysByGroup) = remember(activeGroups, resolvedName, contactSummary, currentUserId) {
        activeGroupsForFriend(activeGroups, contactSummary?.contact?.id, resolvedName, currentUserId)
    }
    val sharedGroupRows = remember(groupRows) { groupRows.filterNot { it.isDirect } }
    val pendingSettleRows = remember(groupRows) { groupRows.filter { abs(it.delta) > 0.01 } }
    val directGroup = remember(activeGroups, contactSummary, resolvedName) {
        val cId = contactSummary?.contact?.id
        activeGroups.firstOrNull { g ->
            g.isDirectGroup() && (
                (cId != null && g.directContactId() == cId) ||
                    g.name.equals(resolvedName.trim(), ignoreCase = true)
                )
        }
    }

    val balancesByCurrency = remember(groupRows, directGroup, contactSummary, defaultCurrency, currentUserId) {
        computeFriendBalancesByCurrency(
            groupRows = groupRows,
            directGroup = directGroup,
            legacyContactCurrency = contactSummary?.currency,
            legacyContactBalance = contactSummary?.balance ?: 0.0,
            defaultCurrency = defaultCurrency,
            currentUserId = currentUserId,
        )
    }

    val transactions = remember(activeGroups, memberKeysByGroup, currentUserId) {
        buildFriendTransactions(activeGroups, memberKeysByGroup, currentUserId)
    }
    val activityFeed = remember(activityByGroup, resolvedName) {
        buildFriendActivityFeed(activityByGroup, resolvedName)
    }

    val availableCurrencies = remember(balancesByCurrency, transactions, contactSummary, defaultCurrency) {
        val fromBalances = balancesByCurrency.keys
        val fromTx = transactions.map { it.currency }
        val list = (fromBalances + fromTx).distinct()
        if (list.isNotEmpty()) {
            list.sortedWith(compareByDescending<String> { it.equals(defaultCurrency, ignoreCase = true) }.thenBy { it })
        } else {
            val fallback = contactSummary?.currency?.takeIf { it.isNotBlank() } ?: defaultCurrency
            listOf(fallback)
        }
    }

    val activeCurrency = remember(selectedCurrency, availableCurrencies, defaultCurrency) {
        when {
            selectedCurrency.isNotBlank() && availableCurrencies.any { it.equals(selectedCurrency, ignoreCase = true) } ->
                selectedCurrency.uppercase()
            availableCurrencies.isNotEmpty() -> availableCurrencies.first()
            else -> defaultCurrency
        }
    }

    val activeBalance = balancesByCurrency[activeCurrency]
        ?: FriendCurrencyBalance(activeCurrency, 0.0, 0.0, 0.0)

    val analyticsSnapshot = remember(transactions, activeCurrency, analyticsIncludeGroups, locale) {
        computeFriendAnalytics(transactions, activeCurrency, analyticsIncludeGroups, locale)
    }

    val candidateGroupsToJoin = remember(activeGroups, sharedGroupRows) {
        val inIds = sharedGroupRows.map { it.groupId }.toSet()
        activeGroups.filter { !it.isDirectGroup() && it.id !in inIds }
    }

    val syncState by LocalSyncStore.state.collectAsState()
    val directGroupId = directGroup?.id.orEmpty()
    val isDirectLive = directGroupId.isNotBlank() && syncState.profiles[directGroupId]?.isLive == true
    val syncStatus by NostrRelayPool.statusForGroup(directGroupId).collectAsState()
    val isConnected = isDirectLive || contactSummary?.linkDetails?.link?.status == "accepted"
    val isPendingLink = !isConnected && contactSummary?.linkDetails?.link?.status == "pending"

    val myPubKeyHex = remember { LocalSyncStore.identity().pubKeyHex }
    val friendNudgeGroupId = remember(directGroupId, isDirectLive, sharedGroupRows, syncState.profiles) {
        directGroupId.takeIf { it.isNotBlank() && isDirectLive }
            ?: sharedGroupRows.firstOrNull { syncState.profiles[it.groupId]?.isLive == true }?.groupId
            ?: sharedGroupRows.firstOrNull()?.groupId
    }
    val friendPubKey = remember(
        contactSummary,
        directGroupId,
        isDirectLive,
        sharedGroupRows,
        activeGroups,
        memberKeysByGroup,
        syncState.profiles,
        myPubKeyHex,
    ) {
        val linked = SharedHubLogic.normalizePubKeyHex(contactSummary?.contact?.linkedUserId)
            ?.takeIf { it != myPubKeyHex.trim().lowercase() }
        if (linked != null) return@remember linked
        val directProfile = directGroupId.takeIf { it.isNotBlank() }?.let { syncState.profiles[it] }
        if (directProfile?.isLive == true) {
            val peer = SharedHubLogic.resolveSinglePeerPubKey(directProfile.approvedMemberPubKeys, myPubKeyHex)
            if (peer != null) return@remember peer
        }
        sharedGroupRows.firstNotNullOfOrNull { row ->
            val profile = syncState.profiles[row.groupId] ?: return@firstNotNullOfOrNull null
            if (!profile.isLive) return@firstNotNullOfOrNull null
            val group = activeGroups.firstOrNull { it.id == row.groupId } ?: return@firstNotNullOfOrNull null
            val keys = memberKeysByGroup[row.groupId].orEmpty()
            val member = group.members.firstOrNull { (it.userId ?: it.id) in keys } ?: return@firstNotNullOfOrNull null
            SharedHubLogic.resolveMemberPubKey(
                memberId = member.id,
                memberUserId = member.userId,
                ops = LocalSyncStore.opsForGroup(row.groupId),
                approvedMemberPubKeys = profile.approvedMemberPubKeys,
                myPubKeyHex = myPubKeyHex,
            )
        }
    }

    suspend fun ensureContactId(): String {
        contactSummary?.contact?.id?.let { return it }
        val existing = ContactsRepository().load().getOrNull()?.contacts.orEmpty()
            .firstOrNull { it.contact.name.equals(resolvedName.trim(), ignoreCase = true) }
        if (existing != null) {
            contactSummary = existing
            return existing.contact.id
        }
        val created = ContactsRepository().create(ContactInput(name = resolvedName)).getOrThrow()
        contactSummary = created
        return created.contact.id
    }

    Column(
        modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top bar
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("friend_detail_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Box(Modifier.weight(1f)) {
                Row(
                    Modifier
                        .widthIn(max = 220.dp)
                        .clip(Capsule())
                        .background(scheme.surface)
                        .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.85f), Capsule())
                        .applePressClickable(pressedScale = 0.97f) { showFriendSwitcher = true }
                        .testTag("friend_detail_title_selector")
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        resolvedName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        imageVector = SharedIcons.ChevronDown,
                        contentDescription = "Switch friend",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
                DropdownMenu(
                    expanded = showFriendSwitcher,
                    onDismissRequest = { showFriendSwitcher = false },
                ) {
                    allContacts.forEach { cs ->
                        val key = "c-${cs.contact.id}"
                        val selected = key == contactKey || cs.contact.name.equals(resolvedName, ignoreCase = true)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    cs.contact.name,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = if (selected) {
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
                                showFriendSwitcher = false
                                if (!selected) onSwitchFriend(key)
                            },
                            modifier = Modifier.testTag("friend_switch_${cs.contact.id}"),
                        )
                    }
                }
            }
            if (isDirectLive) {
                SyncStatusBadge(
                    status = if (syncStatus is GroupSyncStatus.OfflineOnly) GroupSyncStatus.Connecting else syncStatus,
                    onClick = {
                        syncSheetGroupId = directGroupId
                        showSyncSheet = true
                    },
                    modifier = Modifier.testTag("friend_detail_sync_badge"),
                )
                Spacer(Modifier.width(4.dp))
            }
            val friendOwesMe = activeBalance.totalNet > 0.01
            val iOweFriend = activeBalance.totalNet < -0.01 && pendingSettleRows.isNotEmpty()
            Box {
                IconButton(
                    onClick = { showOverflowMenu = true },
                    modifier = Modifier.testTag("friend_detail_more_button"),
                ) {
                    Icon(SharedIcons.MoreVert, contentDescription = "More options", tint = scheme.onSurface)
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                ) {
                    if (friendOwesMe) {
                        DropdownMenuItem(
                            text = { Text("Remind") },
                            onClick = {
                                showOverflowMenu = false
                                showReminderSheet = true
                            },
                            modifier = Modifier.testTag("friend_menu_remind"),
                        )
                    } else if (iOweFriend) {
                        DropdownMenuItem(
                            text = { Text("Settle up") },
                            onClick = {
                                showOverflowMenu = false
                                if (pendingSettleRows.size == 1) {
                                    val row = pendingSettleRows.first()
                                    onOpenSettle(
                                        row.groupId,
                                        row.fromUserId,
                                        row.toUserId,
                                        String.format(java.util.Locale.US, "%.2f", abs(row.delta)),
                                    )
                                } else {
                                    showPickGroupToSettle = true
                                }
                            },
                            modifier = Modifier.testTag("friend_menu_settle"),
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Add to group") },
                        onClick = {
                            showOverflowMenu = false
                            showAddToGroupSheet = true
                        },
                        modifier = Modifier.testTag("friend_menu_add_to_group"),
                    )
                    DropdownMenuItem(
                        text = { Text(if (isDirectLive) "Online sync & code" else "Link online") },
                        onClick = {
                            showOverflowMenu = false
                            if (isDirectLive) {
                                syncSheetGroupId = directGroupId
                                showSyncSheet = true
                            } else {
                                showConnectSheet = true
                            }
                        },
                        modifier = Modifier.testTag("friend_menu_link_online"),
                    )
                    if (contactSummary != null) {
                        DropdownMenuItem(
                            text = { Text("Edit friend") },
                            onClick = {
                                showOverflowMenu = false
                                showEditContactSheet = true
                            },
                            modifier = Modifier.testTag("friend_menu_edit"),
                        )
                    }
                }
            }
        }

        if (isLoading) {
            Box(Modifier.padding(spacing.pageMargin)) { EZSkeleton(rows = 5) }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = spacing.pageMargin, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Hero card (strictly per currency)
                item(key = "hero") {
                    val heroTint = when {
                        activeBalance.totalNet > 0.01 -> colors.success
                        activeBalance.totalNet < -0.01 -> colors.warning
                        else -> colors.success
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(heroTint.copy(alpha = 0.24f), heroTint.copy(alpha = 0.10f), scheme.surface),
                                ),
                            )
                            .border(1.dp, heroTint.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SharedAvatarCircle(
                                name = resolvedName,
                                sizeDp = 46,
                                avatarKey = contactSummary?.contact?.avatarKey,
                                photoUrl = contactSummary?.contact?.photoUrl,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    when {
                                        activeBalance.totalNet > 0.01 -> "$resolvedName owes you"
                                        activeBalance.totalNet < -0.01 -> "You owe $resolvedName"
                                        else -> "All settled up"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurface.copy(alpha = 0.78f),
                                )
                                Text(
                                    sharedMoney(activeCurrency, abs(activeBalance.totalNet)),
                                    style = MaterialTheme.typography.displaySmall.merge(AppleTnumStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = heroTint,
                                )
                            }
                        }

                        // Multi-currency switcher pills when friend has 2+ currencies
                        if (availableCurrencies.size > 1) {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                availableCurrencies.forEach { cur ->
                                    val bal = balancesByCurrency[cur]?.totalNet ?: 0.0
                                    val selected = cur.equals(activeCurrency, ignoreCase = true)
                                    val label = if (abs(bal) > 0.01) {
                                        "${sharedCurrencySymbol(cur)} ${sharedMoney(cur, abs(bal)).removePrefix(sharedCurrencySymbol(cur))}"
                                    } else {
                                        "${sharedCurrencySymbol(cur)} $cur"
                                    }
                                    FilterPillChip(
                                        label = label,
                                        selected = selected,
                                        testTag = "friend_hero_cur_${cur.lowercase()}",
                                        onClick = { selectedCurrency = cur },
                                    )
                                }
                            }
                        }

                        val statusLabel = when {
                            isConnected -> "Connected online"
                            isPendingLink -> "Invite pending"
                            else -> "Offline friend"
                        }
                        val meta = listOfNotNull(
                            contactSummary?.contact?.upiId?.takeIf { it.isNotBlank() },
                            contactSummary?.contact?.phone?.takeIf { it.isNotBlank() },
                            statusLabel,
                        ).joinToString(" · ")
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)

                        if (abs(activeBalance.groupsNet) > 0.01 || abs(activeBalance.directNet) > 0.01) {
                            Text(
                                "Groups ${sharedMoney(activeCurrency, activeBalance.groupsNet)} · Direct ${sharedMoney(activeCurrency, activeBalance.directNet)}",
                                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                color = scheme.onSurfaceVariant,
                            )
                        }

                        var walletLabel by remember { mutableStateOf<String?>(null) }
                        LaunchedEffect(Unit) {
                            walletLabel = com.ezfinance.app.data.repository.WalletMirrorService
                                .resolveWalletSummary(isOutgoing = activeBalance.totalNet < 0.0)
                                ?.formattedLabel
                        }
                        walletLabel?.let { wl ->
                            Text(
                                "Linked wallet: $wl",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant.copy(alpha = 0.85f),
                            )
                        }
                    }
                }

                // I gave / I got buttons -> full-screen FriendDirectEntryScreen
                item(key = "direct_actions") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .applePressClickable(pressedScale = 0.96f) {
                                    onOpenDirectEntry(contactKey, true)
                                }
                                .testTag("friend_i_gave_button")
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.success.copy(alpha = 0.16f))
                                .border(1.dp, colors.success.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    SharedIcons.ArrowOutRight,
                                    contentDescription = null,
                                    tint = colors.success,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    "I gave ${sharedCurrencySymbol(activeCurrency)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.success,
                                )
                            }
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .applePressClickable(pressedScale = 0.96f) {
                                    onOpenDirectEntry(contactKey, false)
                                }
                                .testTag("friend_i_got_button")
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.warning.copy(alpha = 0.16f))
                                .border(1.dp, colors.warning.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    SharedIcons.ArrowInLeft,
                                    contentDescription = null,
                                    tint = colors.warning,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    "I got ${sharedCurrencySymbol(activeCurrency)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.warning,
                                )
                            }
                        }
                    }
                }

                // Pilled tabs: Transactions · Analytics · Activity · Settlements · Groups (no Accounts tab)
                item(key = "friend_tabs") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .clip(Capsule())
                            .background(scheme.surfaceVariant.copy(alpha = 0.65f))
                            .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.55f), Capsule())
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FriendDetailTab.entries.forEach { tab ->
                            val selected = tab == selectedTab
                            val label = when (tab) {
                                FriendDetailTab.TRANSACTIONS -> if (transactions.isNotEmpty()) "${tab.label} (${transactions.size})" else tab.label
                                FriendDetailTab.GROUPS -> {
                                    val c = sharedGroupRows.count { !it.isDirect }
                                    if (c > 0) "${tab.label} ($c)" else tab.label
                                }
                                FriendDetailTab.SETTLEMENTS -> {
                                    val c = transactions.count { it is FriendTransactionItem.Payment }
                                    if (c > 0) "${tab.label} ($c)" else tab.label
                                }
                                else -> tab.label
                            }
                            Box(
                                Modifier
                                    .heightIn(min = 40.dp)
                                    .clip(Capsule())
                                    .background(if (selected) scheme.surface else Color.Transparent)
                                    .clickable { selectedTab = tab }
                                    .testTag("friend_tab_${tab.name.lowercase()}")
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) colors.success else scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                when (selectedTab) {
                    FriendDetailTab.TRANSACTIONS -> friendTransactionsTabContent(
                        transactions = transactions,
                        filter = txFilter,
                        onFilterChange = { txFilter = it },
                        sharedGroupRows = sharedGroupRows,
                        friendName = resolvedName,
                        locale = locale,
                        onOpenDirectDetail = { gid, eid -> onOpenDirectDetail(contactKey, gid, eid) },
                        onOpenGroupExpenseDetail = onOpenGroupExpenseDetail,
                        onOpenPaymentDetail = onOpenPaymentDetail,
                        onOpenGroup = onOpenGroup,
                    )
                    FriendDetailTab.ANALYTICS -> friendAnalyticsTabContent(
                        snapshot = analyticsSnapshot,
                        availableCurrencies = availableCurrencies,
                        selectedCurrency = activeCurrency,
                        onSelectCurrency = { selectedCurrency = it },
                        includeGroups = analyticsIncludeGroups,
                        onToggleIncludeGroups = { analyticsIncludeGroups = it },
                        onDrillDownFilter = { f ->
                            txFilter = f
                            selectedTab = FriendDetailTab.TRANSACTIONS
                        },
                        onOpenGroup = onOpenGroup,
                    )
                    FriendDetailTab.ACTIVITY -> {
                        item(key = "friend_activity_nudge_bar") {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (friendNudges.isEmpty()) "Activity & nudges" else "Nudges (${friendNudges.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = scheme.onSurfaceVariant,
                                )
                                Text(
                                    "Send nudge",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.success,
                                    modifier = Modifier
                                        .applePressClickable { showReminderSheet = true }
                                        .testTag("friend_activity_send_nudge_button")
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                )
                            }
                        }
                        if (friendNudges.isNotEmpty()) {
                            item(key = "friend_activity_nudges_card") {
                                AppleGroupedCard {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        friendNudges.forEachIndexed { idx, n ->
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    if (n.direction == "outgoing") "Sent nudge" else "From ${n.senderName}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.success,
                                                )
                                                Text(n.message, style = MaterialTheme.typography.bodySmall)
                                            }
                                            if (idx < friendNudges.lastIndex) AppleHairlineDivider()
                                        }
                                    }
                                }
                            }
                        }
                        friendActivityTabContent(
                            items = activityFeed,
                            locale = locale,
                            onOpenDirectDetail = { gid, eid -> onOpenDirectDetail(contactKey, gid, eid) },
                            onOpenGroupExpenseDetail = onOpenGroupExpenseDetail,
                            onOpenPaymentDetail = onOpenPaymentDetail,
                        )
                    }
                    FriendDetailTab.SETTLEMENTS -> friendSettlementsTabContent(
                        transactions = transactions,
                        friendName = resolvedName,
                        locale = locale,
                        onOpenPaymentDetail = onOpenPaymentDetail,
                    )
                    FriendDetailTab.GROUPS -> friendGroupsTabContent(
                        groupRows = sharedGroupRows,
                        onOpenGroup = onOpenGroup,
                        onSettleRow = { row ->
                            onOpenSettle(
                                row.groupId,
                                row.fromUserId,
                                row.toUserId,
                                String.format(java.util.Locale.US, "%.2f", abs(row.delta)),
                            )
                        },
                    )
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showConnectSheet) {
        LaunchedEffect(Unit) {
            if (contactSummary == null) {
                runCatching { ensureContactId() }
                    .onFailure { err ->
                        showConnectSheet = false
                        Toast.makeText(
                            context,
                            err.message?.takeIf(String::isNotBlank) ?: "Could not prepare friend profile to connect",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
            }
        }
        val cid = contactSummary?.contact?.id
        if (cid != null) {
            ConnectFriendSheet(
                contactId = cid,
                friendName = resolvedName,
                defaultCurrency = activeCurrency,
                hasPastDirectEntries = transactions.any { it.isDirect },
                sharedGroupCount = sharedGroupRows.size,
                onDismiss = { showConnectSheet = false },
                onConnected = { msg ->
                    showConnectSheet = false
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    scope.launch { reload() }
                },
                onCreatedOnlineCode = { gid, _ ->
                    showConnectSheet = false
                    syncSheetGroupId = gid
                    showSyncSheet = true
                    scope.launch { reload() }
                },
                onOpenJoinGroup = onOpenJoinGroup,
                onOpenOtherFriend = { otherId -> onOpenOtherFriend("c-$otherId") },
            )
        }
    }

    val activeSyncGroupId = syncSheetGroupId?.takeIf { it.isNotBlank() } ?: directGroupId.takeIf { it.isNotBlank() }
    if (showSyncSheet && activeSyncGroupId != null) {
        GroupInviteAndSyncSheet(
            groupId = activeSyncGroupId,
            groupName = resolvedName,
            emoji = "🤝",
            type = "Direct",
            currency = activeCurrency,
            onDismiss = { showSyncSheet = false },
        )
    }

    if (showReminderSheet) {
        SendNudgeSheet(
            targetName = resolvedName,
            groupId = friendNudgeGroupId,
            groupName = sharedGroupRows.firstOrNull()?.groupName ?: directGroup?.name ?: "Direct 1-on-1",
            contactId = contactSummary?.contact?.id ?: contactKey,
            recipientPubKey = friendPubKey,
            isPlaceholderOrOffline = friendPubKey.isNullOrBlank(),
            onSent = { reloadTick++ },
            onDismiss = { showReminderSheet = false },
        )
    }

    if (showPickGroupToSettle) {
        PickGroupToSettleSheet(
            personName = resolvedName,
            options = pendingSettleRows.map { r ->
                SettleCardItem(
                    key = "${r.groupId}-${r.currency}-${r.fromUserId}-${r.toUserId}",
                    personName = resolvedName,
                    otherUserId = r.otherUserId,
                    fromUserId = r.fromUserId,
                    toUserId = r.toUserId,
                    groupId = r.groupId,
                    groupName = r.groupName,
                    currency = r.currency,
                    amount = abs(r.delta),
                    theyOweYou = r.delta > 0,
                )
            },
            onDismiss = { showPickGroupToSettle = false },
            onPick = { item ->
                showPickGroupToSettle = false
                onOpenSettle(
                    item.groupId,
                    item.fromUserId,
                    item.toUserId,
                    String.format(java.util.Locale.US, "%.2f", item.amount),
                )
            },
        )
    }

    if (showAddToGroupSheet) {
        AddFriendToExistingGroupSheet(
            friendName = resolvedName,
            groups = candidateGroupsToJoin,
            onDismiss = { showAddToGroupSheet = false },
            onPick = { g ->
                scope.launch {
                    val cid = runCatching { ensureContactId() }.getOrNull()
                    GroupsRepository().addMember(
                        g.id,
                        GroupMemberInput(displayName = resolvedName, localContactId = cid),
                    ).onSuccess {
                        Toast.makeText(context, "Added $resolvedName to ${g.name}", Toast.LENGTH_SHORT).show()
                        showAddToGroupSheet = false
                        reload()
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Could not add to group", Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    if (showEditContactSheet && contactSummary != null) {
        EditFriendSheet(
            contact = contactSummary!!.contact,
            onDismiss = { showEditContactSheet = false },
            onSave = { updated ->
                scope.launch {
                    ContactsRepository().update(contactSummary!!.contact.id, updated).onSuccess {
                        showEditContactSheet = false
                        reload()
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddFriendToExistingGroupSheet(
    friendName: String,
    groups: List<GroupSummary>,
    onDismiss: () -> Unit,
    onPick: (GroupSummary) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = "Add $friendName to group", onClose = onDismiss)
            if (groups.isEmpty()) {
                Text(
                    "$friendName is already in all your active groups, or you haven't created any groups yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            } else {
                AppleGroupedCard {
                    Column {
                        groups.forEachIndexed { idx, g ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .applePressClickable { onPick(g) }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(g.icon?.takeIf { it.isNotBlank() } ?: "👥", fontSize = 20.sp)
                                Column(Modifier.weight(1f)) {
                                    Text(g.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${g.members.size} members · ${sharedCurrencySymbol(g.currency)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (idx < groups.lastIndex) AppleHairlineDivider()
                        }
                    }
                }
            }
        }
    }
}

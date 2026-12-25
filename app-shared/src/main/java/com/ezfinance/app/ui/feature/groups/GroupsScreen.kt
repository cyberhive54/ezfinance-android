package com.ezfinance.app.ui.feature.groups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupMemberInput
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.domain.SimplifiedDebt
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.CloudIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.GroupPeopleIcon
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.LockIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.formatAmount
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.feature.shared.CrossSettlementSheet
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing

@Composable
private fun nets(values: Map<String, Double>): String =
    if (values.isEmpty()) "Settled up" else money(values, LocalFormatPreferences.current)

private fun nameOf(state: GroupsUiState, id: String): String = state.memberNames[id] ?: "Member ${id.take(8)}"

@Composable
private fun GroupCard(group: GroupSummary, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val settled = group.myNetByCurrency.isEmpty()
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag("group_card_${group.id}")) {
        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleIconBadge(
                    icon = GroupPeopleIcon,
                    tint = if (selected) colors.accentStrong else colors.accent,
                    containerColor = colors.accentSoft,
                    size = 42.dp,
                    iconSize = 21.dp,
                    cornerRadius = 12.dp,
                )
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = group.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        AppleStatusPill(
                            text = group.currency,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${group.members.size.coerceAtLeast(group.memberNets.size)} members · ${group.expenses.size} expenses",
                        style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = nets(group.myNetByCurrency),
                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (settled) colors.success else colors.accentStrong,
                        maxLines = 1,
                    )
                    group.inviteCode?.takeIf { it.isNotBlank() }?.let { code ->
                        Spacer(Modifier.height(2.dp))
                        AppleStatusPill(text = "Code $code")
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open group",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SettleUp(suggestions: List<SimplifiedDebt>, memberNames: Map<String, String>) {
    val prefs = LocalFormatPreferences.current
    val colors = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppleSectionHeader(title = "Settle up suggestions")
        if (suggestions.isEmpty()) {
            AppleGroupedCard {
                Text(
                    "Nothing to settle right now.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            AppleGroupedList {
                suggestions.forEachIndexed { index, debt ->
                    if (index > 0) AppleHairlineDivider(startInset = 16.dp)
                    val from = memberNames[debt.fromUserId] ?: "Member ${debt.fromUserId.take(8)}"
                    val to = memberNames[debt.toUserId] ?: "Member ${debt.toUserId.take(8)}"
                    AppleListRow(
                        title = "$from → $to",
                        subtitle = "Simplified transfer",
                        trailing = {
                            Text(
                                text = money(debt.currency, debt.amount, prefs),
                                style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                fontWeight = FontWeight.Bold,
                                color = colors.accentStrong,
                            )
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateGroupSheet(
    isSaving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onCreate: (name: String, currency: String, icon: String?, simplifyDebts: Boolean, customCode: String?, members: List<GroupMemberInput>) -> Unit,
) {
    val fmtDefaultCurrency = com.ezfinance.app.ui.common.LocalFormatPreferences.current.defaultCurrency.uppercase().ifBlank { "INR" }
    var name by remember { mutableStateOf("") }
    var currency by remember(fmtDefaultCurrency) { mutableStateOf(fmtDefaultCurrency) }
    var icon by remember { mutableStateOf("trip") }
    var customCode by remember { mutableStateOf("") }
    var simplifyDebts by remember { mutableStateOf(true) }
    var contacts by remember { mutableStateOf<List<ContactRow>>(emptyList()) }
    var selectedContactIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var extraPlaceholderName by remember { mutableStateOf("") }
    var placeholders by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(Unit) {
        contacts = runCatching { ContactsRepository().load().getOrThrow().contacts.map { it.contact } }.getOrDefault(emptyList())
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(
                title = "New Split Group",
                subtitle = "Works offline and syncs automatically when online sync is on",
                onClose = onDismiss,
            )
            EZField("Group name", name, { name = it }, placeholder = "e.g. Goa Trip or Apartment 4B", modifier = Modifier.testTag("create_group_name_input"))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EZField("Currency", currency, { currency = it.uppercase().take(3) }, modifier = Modifier.weight(0.5f))
                EZField("Invite code (optional)", customCode, { customCode = it.uppercase() }, placeholder = "Auto", modifier = Modifier.weight(1f))
            }
            EZPillRow(
                options = listOf("trip" to "Trip", "home" to "Home", "food" to "Food", "event" to "Event", "other" to "Other"),
                selected = listOf("trip" to "Trip", "home" to "Home", "food" to "Food", "event" to "Event", "other" to "Other")
                    .firstOrNull { it.first == icon } ?: ("other" to "Other"),
                onSelect = { icon = it.first },
                label = { it.second },
            )
            AppleGroupedCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("Simplify group debts", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("Minimizes number of transfers across members", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = simplifyDebts, onCheckedChange = { simplifyDebts = it })
                }
            }
            if (contacts.isNotEmpty()) {
                AppleGroupedCard {
                    Text("Include Contacts as members", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    contacts.take(10).forEach { c ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = c.id in selectedContactIds,
                                onCheckedChange = { checked ->
                                    selectedContactIds = if (checked) selectedContactIds + c.id else selectedContactIds - c.id
                                },
                            )
                            Text(c.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            AppleGroupedCard {
                Text("Add placeholder member (before they join)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EZField("Member name", extraPlaceholderName, { extraPlaceholderName = it }, placeholder = "Alex", modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            val clean = extraPlaceholderName.trim()
                            if (clean.isNotBlank()) {
                                placeholders = placeholders + clean
                                extraPlaceholderName = ""
                            }
                        },
                    ) { Text("Add") }
                }
                if (placeholders.isNotEmpty()) {
                    Text("Added: ${placeholders.joinToString(", ")}", style = MaterialTheme.typography.labelSmall)
                }
            }
            error?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error) }
            EZButton(
                text = if (isSaving) "Creating…" else "Create Group",
                onClick = {
                    val memberInputs = contacts.filter { it.id in selectedContactIds }.map {
                        GroupMemberInput(displayName = it.name, localContactId = it.id, invitedEmail = it.email)
                    } + placeholders.map { GroupMemberInput(displayName = it) }
                    onCreate(name, currency.ifBlank { fmtDefaultCurrency }, icon, simplifyDebts, customCode.ifBlank { null }, memberInputs)
                },
                enabled = !isSaving && name.isNotBlank(),
                modifier = Modifier.testTag("create_group_submit_button"),
            )
            AppleSecondaryButton("Cancel", onClick = onDismiss)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JoinGroupSheet(
    codeInput: String,
    isSaving: Boolean,
    error: String?,
    onCodeChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit,
) {
    var displayName by remember { mutableStateOf("You") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(
                title = "Join or Claim Group Slot",
                subtitle = "Enter a group invite code",
                onClose = onDismiss,
            )
            EZField("Group invite code", codeInput, onCodeChanged, placeholder = "e.g. UHUZBVN4", modifier = Modifier.testTag("join_group_code_input"))
            EZField("Your display name", displayName, { displayName = it })
            error?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error) }
            EZButton(
                text = if (isSaving) "Joining…" else "Join & Claim",
                onClick = { onJoin(displayName.ifBlank { "You" }) },
                enabled = !isSaving && codeInput.isNotBlank(),
                modifier = Modifier.testTag("join_group_submit_button"),
            )
            AppleSecondaryButton("Cancel", onClick = onDismiss)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun GroupsScreen(
    viewModel: GroupsViewModel,
    modifier: Modifier = Modifier,
    onOpenGroup: (String) -> Unit = {},
    onOpenCloudSync: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val cloudPrefs by OfflineRuntime.preferences.collectAsState()
    val isCloudActive = OfflineRuntime.isCloudSyncActive()
    LaunchedEffect(cloudPrefs?.storageMode, isCloudActive) {
        viewModel.load()
    }
    var showCrossSettle by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = spacing.pageMargin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.lastInviteBanner?.let { banner ->
            AppleGroupedCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(banner, style = MaterialTheme.typography.bodySmall, color = colors.accentStrong, modifier = Modifier.weight(1f))
                    TextButton(onClick = viewModel::clearBanner) { Text("OK") }
                }
            }
        }

        when {
            state.isLoading -> EZSkeleton(rows = 3)
            state.error != null && state.groups.isEmpty() -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.groups.isEmpty() -> EZEmptyState(
                icon = GroupPeopleIcon,
                badgeLabel = if (isCloudActive) "Saved + Cloud sync" else "Saved on your phone",
                title = "No split groups yet",
                subtitle = "Create a group to split trips, rent, or bills in 5 flexible modes — even offline.",
                primaryActionLabel = "New Group",
                onPrimaryAction = viewModel::openCreateSheet,
                secondaryActionLabel = "Join by Code",
                onSecondaryAction = viewModel::openJoinSheet,
                testTag = "groups_empty_state",
            )
            else -> {
                LazyColumn(
                    Modifier.fillMaxSize().weight(1f),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 104.dp),
                ) {
                    item(key = "groups-hero") {
                        AppleHeroCard(accentColor = colors.accent) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    AppleIconBadge(
                                        icon = if (isCloudActive) CloudIcon else LockIcon,
                                        tint = if (isCloudActive) colors.success else colors.accentStrong,
                                        containerColor = (if (isCloudActive) colors.success else colors.accent).copy(alpha = 0.14f),
                                    )
                                    Column {
                                        Text(
                                            "Split Groups",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            if (isCloudActive) "${state.groups.size} groups · Online sync"
                                            else "${state.groups.size} groups · Saved on your phone",
                                            style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Pressable(onClick = onOpenCloudSync) {
                                    AppleStatusPill(
                                        text = if (isCloudActive) "Synced" else "Offline",
                                        color = if (isCloudActive) colors.success else colors.accentStrong,
                                        backgroundColor = if (isCloudActive) colors.success.copy(alpha = 0.14f) else colors.accentSoft,
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                EZButton(
                                    text = "+ New Group",
                                    onClick = viewModel::openCreateSheet,
                                    modifier = Modifier.weight(1f).testTag("groups_new_button"),
                                )
                                AppleSecondaryButton(
                                    text = "Join Code",
                                    onClick = viewModel::openJoinSheet,
                                    modifier = Modifier.weight(0.75f).testTag("groups_join_button"),
                                )
                                AppleSecondaryButton(
                                    text = "Cross-Settle",
                                    onClick = { showCrossSettle = true },
                                    modifier = Modifier.weight(0.85f).testTag("groups_cross_settle_button"),
                                )
                            }
                        }
                    }

                    state.selected?.let { group ->
                        item(key = "selected-summary") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppleSectionHeader(title = "${group.name} · balances")
                                if (group.memberNets.isNotEmpty()) {
                                    AppleGroupedList {
                                        group.memberNets.forEachIndexed { idx, net ->
                                            if (idx > 0) AppleHairlineDivider(startInset = 16.dp)
                                            AppleListRow(
                                                title = nameOf(state, net.memberId),
                                                trailing = {
                                                    Text(
                                                        text = "${net.currency} ${formatAmount(net.amount, prefs)}",
                                                        style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (net.amount >= 0) colors.success else colors.destructive,
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                                SettleUp(group.suggestions, state.memberNames)
                            }
                        }
                    }

                    item(key = "groups-list-header") {
                        AppleSectionHeader(title = "All groups")
                    }

                    items(state.groups, key = { it.id }) { group ->
                        GroupCard(group, group.id == state.selectedId) {
                            viewModel.select(group.id)
                            onOpenGroup(group.id)
                        }
                    }
                }
            }
        }
    }

    if (state.showCreateSheet) {
        CreateGroupSheet(
            isSaving = state.isSaving,
            error = state.error,
            onDismiss = viewModel::closeCreateSheet,
            onCreate = { name, cur, icon, simplify, code, members ->
                viewModel.createGroup(name, cur, icon, null, simplify, code, members)
            },
        )
    }

    if (state.showJoinSheet) {
        JoinGroupSheet(
            codeInput = state.joinCodeInput,
            isSaving = state.isSaving,
            error = state.error,
            onCodeChanged = viewModel::onJoinCodeChanged,
            onDismiss = viewModel::closeJoinSheet,
            onJoin = { displayName -> viewModel.joinOrClaimByCode(displayName) },
        )
    }

    if (showCrossSettle) {
        CrossSettlementSheet(
            onDismiss = { showCrossSettle = false },
            onApplied = {
                showCrossSettle = false
                viewModel.load()
            },
        )
    }
}

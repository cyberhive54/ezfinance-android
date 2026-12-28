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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.repository.ContactSummary
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.isDirectGroup
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlin.math.abs

private enum class PeopleFilter(val label: String) {
    ALL("All"),
    OWE_YOU("Owe you"),
    YOU_OWE("You owe"),
    SETTLED("Settled"),
}

enum class PeopleSortOption(val label: String) {
    BALANCE("Balance"),
    NAME("Name"),
    RECENT("Recent activity"),
}

internal data class PersonRowModel(
    val key: String,
    val name: String,
    val subtitle: String,
    val balancesByCurrency: Map<String, Double>, // currency -> (>0 owes you, <0 you owe)
    val targetGroupId: String? = null,
    val avatarKey: String? = null,
    val photoUrl: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val upiId: String? = null,
    val sharedGroupsCount: Int = 0,
    val lastActivityDate: String = "",
) {
    val hasOwedToYou: Boolean get() = balancesByCurrency.any { (c, v) -> !CurrencySpec.isZero(v, c) && v > 0 }
    val hasYouOwe: Boolean get() = balancesByCurrency.any { (c, v) -> !CurrencySpec.isZero(v, c) && v < 0 }
    val isSettled: Boolean get() = balancesByCurrency.all { (c, v) -> CurrencySpec.isZero(v, c) }
    val maxAbsBalance: Double get() = balancesByCurrency.values.maxOfOrNull { abs(it) } ?: 0.0
}

internal fun filterAndSortPeople(
    people: List<PersonRowModel>,
    query: String,
    sort: PeopleSortOption,
): List<PersonRowModel> {
    val q = query.trim().lowercase()
    val searched = if (q.isEmpty()) people else people.filter { p ->
        p.name.contains(q, ignoreCase = true) ||
            p.phone.orEmpty().contains(q, ignoreCase = true) ||
            p.email.orEmpty().contains(q, ignoreCase = true) ||
            p.upiId.orEmpty().contains(q, ignoreCase = true)
    }
    return when (sort) {
        PeopleSortOption.BALANCE -> searched.sortedWith(compareByDescending<PersonRowModel> { it.maxAbsBalance }.thenBy { it.name.lowercase() })
        PeopleSortOption.NAME -> searched.sortedWith(compareBy({ it.name.lowercase() }, { it.key }))
        PeopleSortOption.RECENT -> searched.sortedWith(compareByDescending<PersonRowModel> { it.lastActivityDate }.thenBy { it.name.lowercase() })
    }
}

internal fun buildPeopleRows(
    contacts: List<ContactSummary>,
    activeGroups: List<GroupSummary>,
    currentUserId: String,
    primaryCurrency: String,
    memberToContactId: Map<String, String>,
    isGroupLive: (String) -> Boolean,
): List<PersonRowModel> {
    val byId = LinkedHashMap<String, PersonRowModel>()

    // 1. Seed from saved local contacts keyed strictly by contact ID (never display name).
    contacts.forEach { cs ->
        val name = cs.contact.name.trim()
        if (name.isBlank()) return@forEach
        val rowKey = "c-${cs.contact.id}"
        val directGroup = activeGroups.firstOrNull { g ->
            g.isDirectGroup() &&
                g.description == "${com.ezfinance.app.data.repository.DIRECT_GROUP_MARKER}:${cs.contact.id}"
        }
        val isOnline = (directGroup != null && isGroupLive(directGroup.id)) ||
            cs.linkDetails?.link?.status == "accepted"
        val sub = when {
            !cs.contact.upiId.isNullOrBlank() -> cs.contact.upiId
            !cs.contact.phone.isNullOrBlank() -> cs.contact.phone
            isOnline -> "Connected online"
            else -> "Offline friend"
        }
        val seeded = if (cs.breakdownByCurrency.isNotEmpty()) {
            val pairs = cs.breakdownByCurrency.entries.mapNotNull { (curRaw, br) ->
                val cur = curRaw.trim().uppercase().ifBlank { primaryCurrency }
                val amt = br.combined
                if (CurrencySpec.isZero(amt, cur)) null else cur to amt
            }
            sumByCurrencyExact(pairs)
        } else {
            val cur = cs.currency.uppercase().ifBlank { primaryCurrency }
            if (!CurrencySpec.isZero(cs.balance, cur)) mapOf(cur to cs.balance) else emptyMap()
        }
        val sharedCount = activeGroups.count { g ->
            !g.isDirectGroup() && g.members.any { m ->
                memberToContactId[m.id] == cs.contact.id ||
                    (m.userId != null && memberToContactId[m.userId] == cs.contact.id)
            }
        }
        val lastDate = activeGroups.filter { g ->
            g.id == directGroup?.id || g.members.any { m ->
                memberToContactId[m.id] == cs.contact.id ||
                    (m.userId != null && memberToContactId[m.userId] == cs.contact.id)
            }
        }.maxOfOrNull { g ->
            maxOf(g.expenses.maxOfOrNull { it.date }.orEmpty(), g.settlements.maxOfOrNull { it.date }.orEmpty())
        }.orEmpty()
        byId[rowKey] = PersonRowModel(
            key = rowKey,
            name = name,
            subtitle = if (sharedCount > 0) "$sub · $sharedCount ${if (sharedCount == 1) "group" else "groups"}" else sub,
            balancesByCurrency = seeded,
            targetGroupId = directGroup?.id,
            avatarKey = cs.contact.avatarKey,
            photoUrl = cs.contact.photoUrl,
            phone = cs.contact.phone,
            email = cs.contact.email,
            upiId = cs.contact.upiId,
            sharedGroupsCount = sharedCount,
            lastActivityDate = lastDate,
        )
    }

    // 2. Add unlinked group members strictly keyed by member key.
    // Explicitly mapped members already contribute via ContactCurrencyBreakdown.combinedMinor above,
    // so we attach targetGroupId without double-counting their group suggestions.
    activeGroups.forEach { g ->
        g.members.forEach { m ->
            if (m.userId == currentUserId || m.id == currentUserId) return@forEach
            val name = m.displayName.trim()
            if (name.isBlank() || name.equals("You", ignoreCase = true)) return@forEach
            val memberKey = m.userId ?: m.id
            val linkedContactId = memberToContactId[m.id] ?: m.userId?.let { memberToContactId[it] }
            val linkedRowKey = linkedContactId?.let { "c-$it" }
            if (linkedRowKey != null && byId.containsKey(linkedRowKey)) {
                val existing = byId[linkedRowKey]!!
                if (existing.targetGroupId == null) {
                    byId[linkedRowKey] = existing.copy(targetGroupId = g.id)
                }
                return@forEach
            }

            val rowKey = "m-$memberKey"
            val deltaPairs = g.suggestions.mapNotNull { d ->
                when {
                    d.toUserId == currentUserId && d.fromUserId == memberKey -> d.currency to d.amount
                    d.fromUserId == currentUserId && d.toUserId == memberKey -> d.currency to -d.amount
                    else -> null
                }
            }
            val prev = byId[rowKey]
            if (prev == null) {
                byId[rowKey] = PersonRowModel(
                    key = rowKey,
                    name = name,
                    subtitle = if (g.isDirectGroup()) "Direct 1-on-1" else "Guest · not on EZfinance yet",
                    balancesByCurrency = sumByCurrencyExact(deltaPairs),
                    targetGroupId = g.id,
                )
            } else {
                val combined = prev.balancesByCurrency.entries.map { it.key to it.value } + deltaPairs
                byId[rowKey] = prev.copy(
                    balancesByCurrency = sumByCurrencyExact(combined),
                    targetGroupId = prev.targetGroupId ?: g.id,
                )
            }
        }
    }

    return byId.values.sortedWith(compareBy({ it.name.lowercase() }, { it.key }))
}

/**
 * Overhauled Shared Hub **People** tab matching Screenshot_20261219_224236_6dd4b132.jpg:
 * - Top summary card: `Overall, you owe` / `get back` / `All settled up`, large amount,
 *   and `Owed ₹X · you owe ₹Y` breakdown underneath.
 * - Filter chips: `All (N)`, `Owe you`, `You owe`, `Settled`.
 * - Single clean grouped card holding people rows with colored initial avatars and right status.
 * - Floating bottom-right emerald pill button: `Add friend`.
 */
@Composable
fun SharedPeopleTab(
    refreshSignal: Int,
    onOpenGroup: (String) -> Unit,
    onOpenFriend: (contactKey: String) -> Unit = {},
    onAddFriend: () -> Unit,
    onRemind: (personName: String, groupName: String, formattedAmount: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val fmt = LocalFormatPreferences.current
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    val currentUserId = remember { OfflineRuntime.activeUserId() }
    var contacts by remember { mutableStateOf<List<ContactSummary>>(emptyList()) }
    var groups by remember { mutableStateOf<List<GroupSummary>>(emptyList()) }
    var memberToContactId by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var isLoaded by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var localRetry by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf(PeopleFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf(PeopleSortOption.NAME) }
    var showSortMenu by remember { mutableStateOf(false) }

    LaunchedEffect(refreshSignal, localRetry) {
        val cRes = ContactsRepository().load()
        val gRes = GroupsRepository().load()
        if (OfflineRuntime.isInitialized) {
            runCatching {
                OfflineRuntime.engine.listGroupMemberMaps(currentUserId)
                    .associate { it.groupMemberId to it.localContactId }
            }.onSuccess { memberToContactId = it }
        }
        val err = cRes.exceptionOrNull() ?: gRes.exceptionOrNull()
        loadError = if (cRes.isFailure || gRes.isFailure) {
            err?.message?.takeIf(String::isNotBlank) ?: "Could not load people right now."
        } else {
            null
        }
        cRes.onSuccess { contacts = it.contacts }
        gRes.onSuccess { groups = it }
        isLoaded = true
    }

    val activeGroups = remember(groups) { groups.filterNot { it.archived } }
    val primaryCurrency = remember(activeGroups, fmt.defaultCurrency) {
        activeGroups.firstOrNull()?.currency ?: fmt.defaultCurrency
    }

    val syncState by com.ezfinance.app.data.sync.LocalSyncStore.state.collectAsState()
    val people = remember(contacts, activeGroups, currentUserId, primaryCurrency, memberToContactId, syncState.profiles) {
        buildPeopleRows(
            contacts = contacts,
            activeGroups = activeGroups,
            currentUserId = currentUserId,
            primaryCurrency = primaryCurrency,
            memberToContactId = memberToContactId,
            isGroupLive = { gid -> syncState.profiles[gid]?.isLive == true },
        )
    }

    val owedByCurrency = remember(people) {
        sumByCurrencyExact(people.flatMap { p -> p.balancesByCurrency.entries.filter { it.value > 0 }.map { it.key to it.value } })
    }
    val youOweByCurrency = remember(people) {
        sumByCurrencyExact(people.flatMap { p -> p.balancesByCurrency.entries.filter { it.value < 0 }.map { it.key to abs(it.value) } })
    }
    val netByCurrency = remember(people) {
        sumByCurrencyExact(people.flatMap { p -> p.balancesByCurrency.entries.map { it.key to it.value } })
    }
    val nonZeroNets = remember(netByCurrency, primaryCurrency) {
        nonZeroCurrencyBalances(netByCurrency, primaryCurrency)
    }

    val filtered = remember(people, filter, searchQuery, sortOption) {
        val byBalance = when (filter) {
            PeopleFilter.ALL -> people
            PeopleFilter.OWE_YOU -> people.filter { it.hasOwedToYou }
            PeopleFilter.YOU_OWE -> people.filter { it.hasYouOwe }
            PeopleFilter.SETTLED -> people.filter { it.isSettled }
        }
        filterAndSortPeople(byBalance, searchQuery, sortOption)
    }

    val avatarPalette = listOf(
        colors.destructive,
        colors.accent,
        colors.chartSecondary,
        colors.success,
        colors.warning,
    )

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (loadError != null && people.isEmpty()) {
                item(key = "people_error") {
                    EZErrorState(
                        message = loadError!!,
                        onRetry = { localRetry += 1 },
                    )
                }
            } else {
                if (loadError != null) {
                    item(key = "people_error_banner") {
                        EZErrorState(
                            message = loadError!!,
                            onRetry = { localRetry += 1 },
                        )
                    }
                }
                // Top summary card matching screenshot 224236 (per-currency without mixing)
                item(key = "people_summary") {
                    val primaryPair = nonZeroNets.firstOrNull()
                    val heroTint = when {
                        primaryPair == null -> colors.success
                        primaryPair.second > 0 -> colors.success
                        else -> colors.warning
                    }
                    AppleGroupedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = when {
                                    primaryPair == null -> "All settled up"
                                    primaryPair.second > 0 -> "Overall, you get back"
                                    else -> "Overall, you owe"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (primaryPair == null) {
                                    sharedMoney(primaryCurrency, 0.0)
                                } else {
                                    sharedMoney(primaryPair.first, abs(primaryPair.second))
                                },
                                style = MaterialTheme.typography.displaySmall.merge(AppleTnumStyle),
                                fontWeight = FontWeight.Bold,
                                color = heroTint,
                            )
                            if (nonZeroNets.size > 1) {
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    nonZeroNets.drop(1).forEach { (cur, amt) ->
                                        val chipTint = if (amt > 0) colors.success else colors.warning
                                        val sign = if (amt > 0) "+" else "−"
                                        Text(
                                            text = "$sign${sharedMoney(cur, abs(amt))}",
                                            style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                                            fontWeight = FontWeight.SemiBold,
                                            color = chipTint,
                                            modifier = Modifier
                                                .clip(Capsule())
                                                .background(chipTint.copy(alpha = 0.14f))
                                                .border(0.75.dp, chipTint.copy(alpha = 0.28f), Capsule())
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                            val allBreakdownCurrencies = (owedByCurrency.keys + youOweByCurrency.keys + primaryCurrency)
                                .map { it.uppercase() }
                                .distinct()
                                .filter { cur ->
                                    (owedByCurrency[cur] ?: 0.0) > 0 || (youOweByCurrency[cur] ?: 0.0) > 0 || cur == primaryCurrency.uppercase()
                                }
                            allBreakdownCurrencies.forEach { cur ->
                                val owed = owedByCurrency[cur] ?: 0.0
                                val youOwe = youOweByCurrency[cur] ?: 0.0
                                Text(
                                    text = "Owed ${sharedMoney(cur, owed)} · you owe ${sharedMoney(cur, youOwe)}",
                                    style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Inline search bar + same-height sort dropdown BELOW the main card
            item(key = "people_search_sort") {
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
                            contentDescription = "Search people",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Box(Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    "Search name, phone, email, UPI…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            androidx.compose.foundation.text.BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = scheme.onSurface),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.success),
                                modifier = Modifier.fillMaxWidth().testTag("people_search_input"),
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
                                .testTag("people_sort_dropdown")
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
                                contentDescription = "Sort people",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        androidx.compose.material3.DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            PeopleSortOption.entries.forEach { opt ->
                                androidx.compose.material3.DropdownMenuItem(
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

            // Filter pills row
            item(key = "people_filters") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PeopleFilter.entries.forEach { option ->
                        val selected = filter == option
                        val label = if (option == PeopleFilter.ALL) "All (${people.size})" else option.label
                        Box(
                            Modifier
                                .heightIn(min = 42.dp)
                                .applePressClickable(pressedScale = 0.95f) { filter = option }
                                .testTag("people_filter_${option.name.lowercase()}")
                                .clip(Capsule())
                                .background(if (selected) colors.success else scheme.surface)
                                .border(
                                    0.75.dp,
                                    if (selected) colors.success else scheme.outlineVariant,
                                    Capsule(),
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) scheme.onPrimary else scheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Clean grouped people list
            item(key = "people_list") {
                if (isLoaded && loadError == null && filtered.isEmpty()) {
                    AppleGroupedCard {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                if (people.isEmpty()) "No friends added yet" else "No one in this filter",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                if (people.isEmpty()) "Add friends to track who owes what across groups and one-on-one bills."
                                else "Try switching the filter above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                            if (people.isEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                EZButton(text = "Add friend", onClick = onAddFriend)
                            }
                        }
                    }
                } else if (filtered.isNotEmpty()) {
                    AppleGroupedCard {
                        Column {
                            filtered.forEachIndexed { idx, p ->
                                val avTint = avatarPalette[safePaletteIndex(p.name.hashCode(), avatarPalette.size)]
                                val rowBalances = nonZeroCurrencyBalances(p.balancesByCurrency, primaryCurrency)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .applePressClickable {
                                            onOpenFriend(p.key)
                                        }
                                        .testTag("shared_person_row_${p.key}")
                                        .padding(vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    SharedAvatarCircle(
                                        name = p.name,
                                        sizeDp = 42,
                                        avatarKey = p.avatarKey,
                                        photoUrl = p.photoUrl,
                                    )
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            p.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            p.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (rowBalances.isEmpty()) {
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
                                            val (firstCur, firstAmt) = rowBalances.first()
                                            Text(
                                                if (firstAmt > 0) "owes you" else "you owe",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (firstAmt > 0) colors.success else colors.warning,
                                            )
                                            Text(
                                                sharedMoney(firstCur, abs(firstAmt)),
                                                style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                                fontWeight = FontWeight.Bold,
                                                color = if (firstAmt > 0) colors.success else colors.warning,
                                            )
                                            rowBalances.drop(1).forEach { (extraCur, extraAmt) ->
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
                                if (idx < filtered.lastIndex) AppleHairlineDivider()
                            }
                        }
                    }
                }
            }
        }

        // Bottom-right floating pill button matching screenshot
        Row(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = spacing.pageMargin, bottom = 18.dp)
                .shadow(elevation = 8.dp, shape = Capsule(), clip = false)
                .applePressClickable(pressedScale = 0.94f, onClick = onAddFriend)
                .testTag("people_fab_add_friend")
                .clip(Capsule())
                .background(colors.success)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                SharedIcons.PersonPlus,
                contentDescription = "Add friend",
                tint = scheme.onPrimary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                "Add friend",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onPrimary,
            )
        }
    }
}

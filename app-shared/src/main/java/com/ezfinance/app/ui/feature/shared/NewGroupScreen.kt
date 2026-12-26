package com.ezfinance.app.ui.feature.shared

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.model.GroupFeatureChip
import com.ezfinance.app.data.model.SharedGroupType
import com.ezfinance.app.data.repository.ContactSummary
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupMemberInput
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.entitlement.OnlineGroupBlockReason
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.data.entitlement.currentOnlineGroupGate
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.data.sync.NostrRelayPool
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.domain.tier.Feature
import com.ezfinance.app.ui.feature.pro.CapLimitDialog
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.LocalPaywallLauncher
import com.ezfinance.app.ui.feature.pro.paywallFor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch

data class SharedCurrencyOption(val code: String, val symbol: String, val name: String)

val SHARED_CURRENCIES: List<SharedCurrencyOption> = listOf(
    SharedCurrencyOption("INR", "₹", "Indian Rupee"),
    SharedCurrencyOption("USD", "$", "US Dollar"),
    SharedCurrencyOption("EUR", "€", "Euro"),
    SharedCurrencyOption("GBP", "£", "British Pound"),
    SharedCurrencyOption("JPY", "¥", "Japanese Yen"),
    SharedCurrencyOption("AUD", "A$", "Australian Dollar"),
    SharedCurrencyOption("CAD", "C$", "Canadian Dollar"),
    SharedCurrencyOption("SGD", "S$", "Singapore Dollar"),
    SharedCurrencyOption("AED", "د.إ", "UAE Dirham"),
    SharedCurrencyOption("CHF", "CHF", "Swiss Franc"),
    SharedCurrencyOption("NZD", "NZ$", "New Zealand Dollar"),
    SharedCurrencyOption("HKD", "HK$", "Hong Kong Dollar"),
    SharedCurrencyOption("CNY", "¥", "Chinese Yuan"),
    SharedCurrencyOption("KRW", "₩", "South Korean Won"),
    SharedCurrencyOption("THB", "฿", "Thai Baht"),
    SharedCurrencyOption("MYR", "RM", "Malaysian Ringgit"),
    SharedCurrencyOption("IDR", "Rp", "Indonesian Rupiah"),
    SharedCurrencyOption("PHP", "₱", "Philippine Peso"),
    SharedCurrencyOption("VND", "₫", "Vietnamese Dong"),
    SharedCurrencyOption("BDT", "৳", "Bangladeshi Taka"),
    SharedCurrencyOption("PKR", "₨", "Pakistani Rupee"),
    SharedCurrencyOption("LKR", "Rs", "Sri Lankan Rupee"),
    SharedCurrencyOption("NPR", "Rs", "Nepalese Rupee"),
    SharedCurrencyOption("SAR", "﷼", "Saudi Riyal"),
    SharedCurrencyOption("QAR", "﷼", "Qatari Riyal"),
    SharedCurrencyOption("ZAR", "R", "South African Rand"),
    SharedCurrencyOption("BRL", "R$", "Brazilian Real"),
    SharedCurrencyOption("MXN", "$", "Mexican Peso"),
    SharedCurrencyOption("TRY", "₺", "Turkish Lira"),
    SharedCurrencyOption("SEK", "kr", "Swedish Krona"),
)

private data class GroupTypePreset(val label: String, val emoji: String)

private val GROUP_TYPE_PRESETS = SharedGroupType.entries.map { GroupTypePreset(it.label, it.emoji) }

/** Deterministic warm/cool avatar palette reused across New Group, Group Detail, and Updates. */
fun sharedAvatarTint(seed: String): Pair<Color, Color> {
    val palettes = listOf(
        Color(0xFF9E6B1E) to Color(0xFFFFD89B),
        Color(0xFF145E6E) to Color(0xFF9EE8F5),
        Color(0xFF6B2552) to Color(0xFFFFB8DE),
        Color(0xFF1E6A4C) to Color(0xFF9CF2CE),
        Color(0xFF47418B) to Color(0xFFCEC9FF),
        Color(0xFF7D3A24) to Color(0xFFFFC8B4),
    )
    val idx = (seed.trim().lowercase().hashCode() and 0x7FFFFFFF) % palettes.size
    return palettes[idx]
}

val FRIEND_AVATAR_PRESETS: List<Pair<String, String>> = listOf(
    "smile" to "😊",
    "cool" to "😎",
    "star" to "🌟",
    "coffee" to "☕",
    "pizza" to "🍕",
    "rocket" to "🚀",
    "bike" to "🚲",
    "music" to "🎧",
    "camera" to "📷",
    "heart" to "❤️",
    "sparkles" to "✨",
    "cat" to "🐱",
    "dog" to "🐶",
    "fox" to "🦊",
    "panda" to "🐼",
    "travel" to "✈️",
)

fun avatarEmojiForKey(key: String?): String? =
    if (key.isNullOrBlank()) null else FRIEND_AVATAR_PRESETS.firstOrNull { it.first == key }?.second ?: key.takeIf { it.length <= 3 }

@Composable
fun SharedAvatarCircle(
    name: String,
    sizeDp: Int = 38,
    avatarKey: String? = null,
    photoUrl: String? = null,
    modifier: Modifier = Modifier,
) {
    val (bg, fg) = remember(name) { sharedAvatarTint(name) }
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val emoji = remember(avatarKey) { avatarEmojiForKey(avatarKey) }
    val bitmap = remember(photoUrl) {
        if (photoUrl.isNullOrBlank()) null
        else runCatching {
            val f = java.io.File(photoUrl)
            if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.absolutePath) else null
        }.getOrNull()
    }
    Box(
        modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> {
                androidx.compose.foundation.Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "$name photo",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            emoji != null -> {
                Text(
                    text = emoji,
                    fontSize = (sizeDp * 0.48f).sp,
                )
            }
            else -> {
                Text(
                    text = initial,
                    fontSize = (sizeDp * 0.42f).sp,
                    fontWeight = FontWeight.Bold,
                    color = fg,
                )
            }
        }
    }
}

/**
 * Full-screen **New group** page (NO dock, NO app header):
 * - Top bar: back arrow, `New group`, right chip `Join a group instead`.
 * - Card 1: Group name (with clear `×`), 8 Group type chips with icons, searchable Currency picker
 *   bottom sheet, and `Online group (local always, live sync)` toggle OFF by default.
 * - Card 2: `Who is in it?` with live count, add-by-name input + chips, Suggested friends checklist.
 * - Sticky bottom `✓ Create group` button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewGroupScreen(
    onBack: () -> Unit,
    onGroupCreated: (groupId: String) -> Unit,
    editGroupId: String = "",
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val spacing = LocalAppSpacing.current
    val scheme = MaterialTheme.colorScheme
    val defaultCode = LocalFormatPreferences.current.defaultCurrency.uppercase()
    val isEditMode = editGroupId.isNotBlank()

    var originalName by remember { mutableStateOf("") }
    var groupName by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var selectedTypeLabel by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(GROUP_TYPE_PRESETS.first().label) }
    var selectedType by remember {
        mutableStateOf(GROUP_TYPE_PRESETS.firstOrNull { it.label == selectedTypeLabel } ?: GROUP_TYPE_PRESETS.first())
    }
    LaunchedEffect(selectedType) { selectedTypeLabel = selectedType.label }
    var selectedCurrency by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(defaultCode) }
    var simplifyDebts by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var isArchived by remember { mutableStateOf(false) }
    var hasOpenBalances by remember { mutableStateOf(false) }
    var onlineGroup by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) } // OFF by default per user spec
    var wasOnlineGroup by remember { mutableStateOf(false) }
    var showCurrencySheet by remember { mutableStateOf(false) }
    var showJoinSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var dateRangeEnabled by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(SharedGroupType.fromKey(selectedTypeLabel).defaultDateRange)
    }
    var budgetChipEnabled by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var recurringChipEnabled by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var startDateIso by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var endDateIso by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var pickingDateTarget by remember { mutableStateOf<String?>(null) } // "start" | "end"

    var memberSearch by remember { mutableStateOf("") }
    val customNames = remember { mutableStateListOf<String>() }
    val selectedContactIds = remember { mutableStateListOf<String>() }
    var contacts by remember { mutableStateOf<List<ContactSummary>>(emptyList()) }
    var isBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // Online groups require sign-in; Free includes 2, Cloud Pro 20.
    val access = LocalEffectiveAccess.current
    val paywallLauncher = LocalPaywallLauncher.current
    var onlineCapBlocked by remember { mutableStateOf(false) }
    var wasTripOnLoad by remember { mutableStateOf(false) }

    fun requestOnlineGroupChange(enabled: Boolean) {
        if (!enabled) {
            if (!wasOnlineGroup) onlineGroup = false
            return
        }
        if (selectedType.label == SharedGroupType.TRIP.label && !access.isCloudPro) {
            paywallLauncher(paywallFor(Feature.ONLINE_TRIP))
            return
        }
        when (currentOnlineGroupGate(alreadyOnline = wasOnlineGroup).blockReason) {
            OnlineGroupBlockReason.SIGN_IN_REQUIRED -> paywallLauncher(paywallFor(Feature.ONLINE_GROUP))
            OnlineGroupBlockReason.PRO_REQUIRED -> onlineCapBlocked = true
            null -> onlineGroup = true
        }
    }

    if (onlineCapBlocked) {
        CapLimitDialog(
            kind = CapKind.ONLINE_GROUPS,
            limit = 2,
            onUpgrade = {
                onlineCapBlocked = false
                paywallLauncher(paywallFor(Feature.ONLINE_GROUP))
            },
            onDismiss = { onlineCapBlocked = false },
        )
    }

    LaunchedEffect(editGroupId) {
        ContactsRepository().load().onSuccess { contacts = it.contacts }
        if (isEditMode) {
            val loaded = GroupsRepository().load().getOrNull()?.firstOrNull { it.id == editGroupId }
            if (loaded != null) {
                originalName = loaded.name
                groupName = loaded.name
                selectedCurrency = loaded.currency.uppercase()
                simplifyDebts = loaded.simplifyDebts
                isArchived = loaded.archived
                hasOpenBalances = loaded.memberNets.any { CurrencySpec.isNonZero(it.amount, it.currency) }
                val gType = SharedGroupType.fromKey(loaded.groupType.ifBlank { loaded.icon })
                selectedType = GROUP_TYPE_PRESETS.firstOrNull { it.label == gType.label } ?: GROUP_TYPE_PRESETS.last()
                wasTripOnLoad = gType == SharedGroupType.TRIP
                dateRangeEnabled = GroupFeatureChip.DATE_RANGE.key in loaded.enabledChips ||
                    !loaded.startDate.isNullOrBlank() || !loaded.endDate.isNullOrBlank()
                budgetChipEnabled = GroupFeatureChip.BUDGET.key in loaded.enabledChips
                recurringChipEnabled = GroupFeatureChip.RECURRING_BILLS.key in loaded.enabledChips
                startDateIso = loaded.startDate.orEmpty()
                endDateIso = loaded.endDate.orEmpty()
                val live = LocalSyncStore.profile(editGroupId)?.isLive == true
                onlineGroup = live
                wasOnlineGroup = live
            }
        }
    }

    val currencyMeta = remember(selectedCurrency) {
        SHARED_CURRENCIES.firstOrNull { it.code == selectedCurrency }
            ?: SharedCurrencyOption(selectedCurrency, selectedCurrency, selectedCurrency)
    }

    val totalInGroup = 1 + customNames.size + selectedContactIds.size
    val filteredContacts = remember(contacts, memberSearch) {
        val q = memberSearch.trim().lowercase()
        if (q.isEmpty()) contacts else contacts.filter { it.contact.name.lowercase().contains(q) }
    }

    fun addCustomName() {
        val clean = memberSearch.trim()
        if (clean.isEmpty()) return
        val existingMatch = contacts.firstOrNull { it.contact.name.equals(clean, ignoreCase = true) }
        if (existingMatch != null) {
            if (existingMatch.contact.id !in selectedContactIds) selectedContactIds += existingMatch.contact.id
        } else if (customNames.none { it.equals(clean, ignoreCase = true) }) {
            customNames += clean
        }
        memberSearch = ""
    }

    Column(
        modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Top bar with `Join a group instead` chip on the right
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("new_group_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text(
                if (isEditMode) "Edit \"${originalName.ifBlank { "group" }}\"" else "New group",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!isEditMode) {
                Row(
                    Modifier
                        .applePressClickable(pressedScale = 0.95f) { showJoinSheet = true }
                        .testTag("new_group_join_instead_chip")
                        .clip(Capsule())
                        .background(colors.accentSoft)
                        .border(0.75.dp, colors.accent.copy(alpha = 0.35f), Capsule())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(SharedIcons.Link, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(14.dp))
                    Text(
                        "Join a group instead",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentStrong,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = spacing.pageMargin, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Card 1: Name, Group type (8 chips), Currency (searchable sheet), Online group toggle
            item(key = "details_card") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Group name",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant,
                            )
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(scheme.surfaceVariant.copy(alpha = 0.6f))
                                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .padding(start = 14.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (groupName.isEmpty()) {
                                        Text(
                                            "e.g. Goa Weekend, Flat 302",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        )
                                    }
                                    BasicTextField(
                                        value = groupName,
                                        onValueChange = { groupName = it; error = null },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                                            color = scheme.onSurface,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        cursorBrush = SolidColor(colors.accent),
                                        modifier = Modifier.fillMaxWidth().testTag("new_group_name_input"),
                                    )
                                }
                                if (groupName.isNotEmpty()) {
                                    IconButton(onClick = { groupName = "" }) {
                                        Box(
                                            Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(scheme.onSurfaceVariant.copy(alpha = 0.35f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear name", tint = scheme.surface, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }

                        // Group type chips (8 presets, single-line horizontally scrollable)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Group type",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant,
                            )
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                GROUP_TYPE_PRESETS.forEach { preset ->
                                    val isSelected = preset == selectedType
                                    Row(
                                        Modifier
                                            .applePressClickable(pressedScale = 0.94f) {
                                                if (preset.label == SharedGroupType.TRIP.label && !access.isPro) {
                                                    paywallLauncher(paywallFor(Feature.LOCAL_TRIP_PLANNER))
                                                } else {
                                                    selectedType = preset
                                                    if (!isEditMode) {
                                                        dateRangeEnabled = SharedGroupType.fromKey(preset.label).defaultDateRange
                                                    }
                                                }
                                            }
                                            .testTag("new_group_type_${preset.label.lowercase()}")
                                            .clip(Capsule())
                                            .background(if (isSelected) colors.success.copy(alpha = 0.2f) else scheme.surfaceVariant.copy(alpha = 0.55f))
                                            .border(
                                                1.dp,
                                                if (isSelected) colors.success else scheme.outlineVariant.copy(alpha = 0.45f),
                                                Capsule(),
                                            )
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Text(preset.emoji, fontSize = 15.sp)
                                        Text(
                                            if (preset.label == SharedGroupType.TRIP.label && !access.isPro) "${preset.label} · Pro" else preset.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) colors.success else scheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        // Optional feature chips (Budget & Recurring on every type; Date range default ON only for Trip & Event)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Optional features",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val chipItems = listOf(
                                    Triple(GroupFeatureChip.DATE_RANGE, dateRangeEnabled) { dateRangeEnabled = !dateRangeEnabled },
                                    Triple(GroupFeatureChip.BUDGET, budgetChipEnabled) { budgetChipEnabled = !budgetChipEnabled },
                                    Triple(GroupFeatureChip.RECURRING_BILLS, recurringChipEnabled) { recurringChipEnabled = !recurringChipEnabled },
                                )
                                chipItems.forEach { (chip, active, onToggle) ->
                                    Row(
                                        Modifier
                                            .applePressClickable(pressedScale = 0.94f, onClick = onToggle)
                                            .testTag("new_group_chip_${chip.key.lowercase()}")
                                            .clip(Capsule())
                                            .background(if (active) colors.accentSoft else scheme.surfaceVariant.copy(alpha = 0.5f))
                                            .border(1.dp, if (active) colors.accent else scheme.outlineVariant.copy(alpha = 0.45f), Capsule())
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            chip.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                            color = if (active) colors.accentStrong else scheme.onSurface,
                                        )
                                    }
                                }
                            }
                            if (dateRangeEnabled) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .applePressClickable { pickingDateTarget = "start" }
                                            .testTag("new_group_start_date_button")
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(scheme.surfaceVariant.copy(alpha = 0.55f))
                                            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        Text(
                                            if (startDateIso.isBlank()) "Start date" else "Start: $startDateIso",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (startDateIso.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .applePressClickable { pickingDateTarget = "end" }
                                            .testTag("new_group_end_date_button")
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(scheme.surfaceVariant.copy(alpha = 0.55f))
                                            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        Text(
                                            if (endDateIso.isBlank()) "End date" else "End: $endDateIso",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (endDateIso.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Text(
                                    "Budget caps and reminders can be set in Group Settings after creation.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }

                        // Currency row opening searchable bottom sheet (locked in edit mode if unsettled)
                        val currencyLocked = isEditMode && hasOpenBalances
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Currency",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant,
                            )
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .applePressClickable(enabled = !currencyLocked) {
                                        showCurrencySheet = true
                                    }
                                    .testTag("new_group_currency_row")
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (currencyLocked) scheme.surfaceVariant.copy(alpha = 0.35f)
                                        else scheme.surfaceVariant.copy(alpha = 0.6f),
                                    )
                                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "${currencyMeta.symbol} ${currencyMeta.code} · ${currencyMeta.name}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = if (currencyLocked) scheme.onSurfaceVariant else scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    if (currencyLocked) Icons.Rounded.Lock else SharedIcons.ChevronRight,
                                    contentDescription = if (currencyLocked) "Currency locked" else "Select currency",
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (currencyLocked) {
                                Text(
                                    "Settle all balances to change default currency",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.warning,
                                )
                            }
                        }

                        AppleHairlineDivider()

                        // Online group toggle right below Currency (OFF by default)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !wasOnlineGroup) {
                                    if (onlineGroup) {
                                        if (!wasOnlineGroup) onlineGroup = false
                                    } else {
                                        requestOnlineGroupChange(true)
                                    }
                                }
                                .testTag("new_group_online_toggle_row")
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                SharedIcons.Link,
                                contentDescription = null,
                                tint = if (onlineGroup) colors.success else scheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "Online group (local always, live sync)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    when {
                                        wasOnlineGroup -> "Live encrypted sync is active for this group."
                                        onlineGroup -> "Stored locally and synced end-to-end encrypted with an invite code."
                                        else -> "Offline-only on this device. You can turn on live sync later from group settings."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = onlineGroup,
                                enabled = !wasOnlineGroup,
                                onCheckedChange = { requestOnlineGroupChange(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = colors.success,
                                ),
                                modifier = Modifier.testTag("new_group_online_switch"),
                            )
                        }

                        if (isEditMode) {
                            AppleHairlineDivider()
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { simplifyDebts = !simplifyDebts }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Simplify group debts",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                    )
                                    Text(
                                        "Combine balances to minimize total payments",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = simplifyDebts,
                                    onCheckedChange = { simplifyDebts = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = colors.success,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            if (isEditMode) {
                item(key = "delete_group_card") {
                    AppleDestructiveButton(
                        text = if (hasOpenBalances) "Delete group (settle balances first)" else "Delete group",
                        outlined = true,
                        enabled = !isBusy,
                        onClick = {
                            if (hasOpenBalances) {
                                error = "Settle all open balances before deleting this group."
                            } else {
                                showDeleteConfirm = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("edit_group_delete_button"),
                    )
                }
            }

            // Card 2: Who is in it? (Create mode only)
            if (!isEditMode) item(key = "members_card") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Who is in it?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "$totalInGroup in group",
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            "You are in already. Add the others now or later.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )

                        // Add by name / search input
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(scheme.surfaceVariant.copy(alpha = 0.6f))
                                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(SharedIcons.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (memberSearch.isEmpty()) {
                                    Text("Add by name…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant.copy(alpha = 0.65f))
                                }
                                BasicTextField(
                                    value = memberSearch,
                                    onValueChange = { memberSearch = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                                    cursorBrush = SolidColor(colors.accent),
                                    modifier = Modifier.fillMaxWidth().testTag("new_group_member_input"),
                                )
                            }
                            IconButton(
                                onClick = { addCustomName() },
                                modifier = Modifier.testTag("new_group_add_name_button"),
                            ) {
                                Icon(SharedIcons.PersonPlus, contentDescription = "Add person", tint = colors.success, modifier = Modifier.size(20.dp))
                            }
                        }

                        // Selected chips
                        if (customNames.isNotEmpty() || selectedContactIds.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                customNames.forEach { name ->
                                    SelectedMemberChip(
                                        name = name,
                                        onRemove = { customNames.remove(name) },
                                    )
                                }
                                selectedContactIds.forEach { cid ->
                                    val cName = contacts.firstOrNull { it.contact.id == cid }?.contact?.name ?: "Friend"
                                    SelectedMemberChip(
                                        name = cName,
                                        onRemove = { selectedContactIds.remove(cid) },
                                    )
                                }
                            }
                        }

                        if (filteredContacts.isNotEmpty()) {
                            AppleHairlineDivider()
                            Text(
                                "Suggested friends",
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSurfaceVariant,
                            )
                            Column {
                                filteredContacts.forEachIndexed { idx, cs ->
                                    val checked = cs.contact.id in selectedContactIds
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (checked) selectedContactIds.remove(cs.contact.id)
                                                else selectedContactIds.add(cs.contact.id)
                                            }
                                            .padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        SharedAvatarCircle(name = cs.contact.name, sizeDp = 38)
                                        Column(Modifier.weight(1f)) {
                                            Text(cs.contact.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "Not on EZfinance yet",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = scheme.onSurfaceVariant,
                                            )
                                        }
                                        CheckboxSquare(checked = checked)
                                    }
                                    if (idx < filteredContacts.lastIndex) AppleHairlineDivider(startInset = 50.dp)
                                }
                            }
                        }
                    }
                }
            }

            error?.let { err ->
                item {
                    Text(err, style = MaterialTheme.typography.bodySmall, color = colors.destructive, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }

        // Sticky bottom Create / Save button
        Box(
            Modifier
                .fillMaxWidth()
                .background(scheme.background)
                .padding(horizontal = spacing.pageMargin, vertical = 12.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .applePressClickable(enabled = !isBusy && groupName.trim().isNotBlank(), pressedScale = 0.97f) {
                        if (isBusy) return@applePressClickable
                        val cleanName = groupName.trim()
                        if (cleanName.isBlank()) return@applePressClickable
                        if (selectedType.label == SharedGroupType.TRIP.label && !access.isPro && !wasTripOnLoad) {
                            paywallLauncher(paywallFor(Feature.LOCAL_TRIP_PLANNER))
                            return@applePressClickable
                        }
                        if (selectedType.label == SharedGroupType.TRIP.label && onlineGroup && !access.isCloudPro) {
                            paywallLauncher(paywallFor(Feature.ONLINE_TRIP))
                            return@applePressClickable
                        }
                        if (onlineGroup && !wasOnlineGroup) {
                            when (currentOnlineGroupGate(alreadyOnline = false).blockReason) {
                                OnlineGroupBlockReason.SIGN_IN_REQUIRED -> {
                                    paywallLauncher(paywallFor(Feature.ONLINE_GROUP))
                                    return@applePressClickable
                                }
                                OnlineGroupBlockReason.PRO_REQUIRED -> {
                                    onlineCapBlocked = true
                                    return@applePressClickable
                                }
                                null -> Unit
                            }
                        }
                        PlatformRuntime.backendOrNull()?.cloud?.serverActionBlockedMessage()?.let { blocked ->
                            error = blocked
                            return@applePressClickable
                        }
                        isBusy = true
                        error = null
                        scope.launch {
                            val activeChips = buildList {
                                if (dateRangeEnabled) add(GroupFeatureChip.DATE_RANGE.key)
                                if (budgetChipEnabled) add(GroupFeatureChip.BUDGET.key)
                                if (recurringChipEnabled) add(GroupFeatureChip.RECURRING_BILLS.key)
                            }
                            if (isEditMode) {
                                GroupsRepository().updateGroup(
                                    groupId = editGroupId,
                                    name = cleanName,
                                    icon = selectedType.emoji,
                                    color = null,
                                    simplifyDebts = simplifyDebts,
                                    archived = isArchived,
                                    defaultCurrency = selectedCurrency,
                                    groupType = selectedType.label,
                                    startDate = if (dateRangeEnabled) startDateIso.ifBlank { null } else null,
                                    endDate = if (dateRangeEnabled) endDateIso.ifBlank { null } else null,
                                    enabledChips = activeChips,
                                ).onSuccess {
                                    if (onlineGroup && !wasOnlineGroup) {
                                        NostrRelayPool.enableLiveSync(
                                            groupId = editGroupId,
                                            name = cleanName,
                                            emoji = selectedType.emoji,
                                            type = selectedType.label,
                                            currency = selectedCurrency,
                                        )
                                        GroupsRepository().seedGroupToSync(editGroupId)
                                    }
                                    Toast.makeText(context, "Saved $cleanName", Toast.LENGTH_SHORT).show()
                                    isBusy = false
                                    onBack()
                                }.onFailure { ex ->
                                    error = ex.message ?: "Could not save changes"
                                    isBusy = false
                                }
                            } else {
                                val members = buildList {
                                    selectedContactIds.forEach { cid ->
                                        contacts.firstOrNull { it.contact.id == cid }?.let { cs ->
                                            add(GroupMemberInput(displayName = cs.contact.name, localContactId = cs.contact.id))
                                        }
                                    }
                                    customNames.forEach { n ->
                                        add(GroupMemberInput(displayName = n))
                                    }
                                }
                                GroupsRepository().createGroup(
                                    name = cleanName,
                                    defaultCurrency = selectedCurrency,
                                    icon = selectedType.emoji,
                                    members = members,
                                    groupType = selectedType.label,
                                    startDate = if (dateRangeEnabled) startDateIso.ifBlank { null } else null,
                                    endDate = if (dateRangeEnabled) endDateIso.ifBlank { null } else null,
                                    enabledChips = activeChips,
                                ).onSuccess { created ->
                                    if (onlineGroup) {
                                        NostrRelayPool.enableLiveSync(
                                            groupId = created.id,
                                            name = cleanName,
                                            emoji = selectedType.emoji,
                                            type = selectedType.label,
                                            currency = selectedCurrency,
                                        )
                                        GroupsRepository().seedGroupToSync(created.id)
                                    }
                                    scope.launch {
                                        PlatformRuntime.backendOrNull()?.store?.qualifyReferral(created.id)
                                    }
                                    Toast.makeText(context, "Created $cleanName", Toast.LENGTH_SHORT).show()
                                    isBusy = false
                                    onGroupCreated(created.id)
                                }.onFailure { ex ->
                                    error = ex.message ?: "Could not create group"
                                    isBusy = false
                                }
                            }
                        }
                    }
                    .testTag("new_group_submit_button")
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (!isBusy && groupName.trim().isNotBlank()) colors.success else colors.success.copy(alpha = 0.45f)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(SharedIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        isBusy && isEditMode -> "Saving…"
                        isBusy -> "Creating…"
                        isEditMode -> "Save changes"
                        else -> "Create group"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
    }

    if (showDeleteConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete \"${originalName.ifBlank { groupName }}\"?") },
            text = { Text("This removes the group from your active list.") },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        if (isBusy) return@TextButton
                        showDeleteConfirm = false
                        isBusy = true
                        scope.launch {
                            GroupsRepository().deleteGroup(editGroupId).onSuccess {
                                Toast.makeText(context, "Group deleted", Toast.LENGTH_SHORT).show()
                                isBusy = false
                                onGroupCreated("")
                            }.onFailure { ex ->
                                error = ex.message ?: "Could not delete group"
                                isBusy = false
                            }
                        }
                    },
                ) { Text("Delete", color = colors.destructive, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showCurrencySheet) {
        CurrencyPickerSheet(
            selectedCode = selectedCurrency,
            onDismiss = { showCurrencySheet = false },
            onSelect = { code ->
                selectedCurrency = code
                showCurrencySheet = false
            },
        )
    }

    if (showJoinSheet) {
        JoinGroupSheet(
            onDismiss = { showJoinSheet = false },
            onJoined = { gid, _ ->
                showJoinSheet = false
                if (gid.isNotBlank()) onGroupCreated(gid) else onBack()
            },
        )
    }

    if (pickingDateTarget != null) {
        val currentIso = if (pickingDateTarget == "start") startDateIso else endDateIso
        val initialMillis = runCatching {
            if (currentIso.isNotBlank()) {
                LocalDate.parse(currentIso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            } else {
                System.currentTimeMillis()
            }
        }.getOrDefault(System.currentTimeMillis())
        val pickerState = androidx.compose.material3.rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { pickingDateTarget = null },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            val iso = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()
                            if (pickingDateTarget == "start") startDateIso = iso else endDateIso = iso
                        }
                        pickingDateTarget = null
                    },
                ) { Text("OK", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pickingDateTarget = null }) { Text("Cancel") }
            },
        ) {
            androidx.compose.material3.DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun SelectedMemberChip(name: String, onRemove: () -> Unit) {
    val colors = LocalAppColors.current
    Row(
        Modifier
            .applePressClickable(pressedScale = 0.94f, onClick = onRemove)
            .clip(Capsule())
            .background(colors.success.copy(alpha = 0.22f))
            .border(0.75.dp, colors.success.copy(alpha = 0.45f), Capsule())
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = colors.success)
        Icon(Icons.Rounded.Close, contentDescription = "Remove $name", tint = colors.success, modifier = Modifier.size(14.dp))
    }
}

@Composable
fun CheckboxSquare(checked: Boolean, enabled: Boolean = true) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(
                when {
                    checked && enabled -> colors.success
                    checked && !enabled -> colors.success.copy(alpha = 0.55f)
                    else -> Color.Transparent
                },
            )
            .border(
                1.5.dp,
                if (checked) Color.Transparent else scheme.outlineVariant,
                RoundedCornerShape(6.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(SharedIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
        }
    }
}

/** Searchable currency picker bottom sheet with the current/default currency pre-selected. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyPickerSheet(
    selectedCode: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, selectedCode) {
        val q = query.trim().lowercase()
        val list = if (q.isEmpty()) SHARED_CURRENCIES else SHARED_CURRENCIES.filter {
            it.code.lowercase().contains(q) || it.name.lowercase().contains(q) || it.symbol.lowercase().contains(q)
        }
        list.sortedByDescending { it.code == selectedCode }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = "Select currency", onClose = onDismiss)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceVariant.copy(alpha = 0.6f))
                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(SharedIcons.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text("Search currency or code…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant.copy(alpha = 0.7f))
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.fillMaxWidth().testTag("currency_search_input"),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }
            }
            LazyColumn(
                Modifier.fillMaxWidth().height(380.dp),
            ) {
                items(filtered, key = { it.code }) { item ->
                    val isSelected = item.code == selectedCode
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(item.code) }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) colors.success.copy(alpha = 0.18f) else scheme.surfaceVariant.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                item.symbol,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) colors.success else scheme.onSurface,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(item.code, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                            Text(item.name, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                        if (isSelected) {
                            Icon(SharedIcons.Check, contentDescription = "Selected", tint = colors.success, modifier = Modifier.size(20.dp))
                        }
                    }
                    AppleHairlineDivider()
                }
            }
        }
    }
}

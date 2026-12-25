package com.ezfinance.app.ui.feature.groups

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.SharedCommentRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.feature.shared.sharedMoney
import com.ezfinance.app.ui.feature.shared.SendReminderSheet
import com.ezfinance.app.ui.feature.shared.SharedAvatarCircle
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

internal fun formatDetailTimestamp(isoOrDate: String?, locale: Locale): String {
    if (isoOrDate.isNullOrBlank()) return "Recent"
    val zoned = runCatching { Instant.parse(isoOrDate).atZone(ZoneId.systemDefault()) }.getOrNull()
    if (zoned != null) {
        return zoned.format(DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", locale))
    }
    val date = runCatching { LocalDate.parse(isoOrDate.take(10)) }.getOrNull()
    return date?.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale)) ?: isoOrDate
}

internal fun splitRuleTitle(splitRule: String): String = when {
    splitRule.startsWith("exact") -> "Exact amounts"
    splitRule.startsWith("percent") -> "By percentage"
    splitRule.startsWith("shares") -> "By shares"
    else -> "Split equally"
}

private data class ExpenseParticipantLine(
    val key: String,
    val name: String,
    val isMe: Boolean,
    val isPlaceholder: Boolean,
    val paid: Double,
    val share: Double,
    val net: Double,
)

/**
 * Full-screen **Expense Detail** screen (NO dock, NO app header):
 * - Matching screenshots `014004` ("You owe") and `014013` ("You get back").
 * - Hero card with category/initial tile, group & category label, bold total, payer/date,
 *   and tinted `You owe` / `You get back` share bar.
 * - Split breakdown card showing each member's paid/share and net to receive / owes.
 * - `History` timeline card (added / edited events with vertical connector).
 * - Bottom pinned bar: `Edit` (and emerald `Send reminder` side by side when you get back).
 */
@Composable
fun GroupExpenseDetailScreen(
    groupId: String,
    expenseId: String,
    onBack: () -> Unit,
    onEditExpense: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val currentUserId = remember { OfflineRuntime.activeUserId() }

    var summary by remember { mutableStateOf<GroupSummary?>(null) }
    var expense by remember { mutableStateOf<SplitExpenseRow?>(null) }
    var shares by remember { mutableStateOf<List<SplitShareRow>>(emptyList()) }
    var history by remember { mutableStateOf<List<ActivityRow>>(emptyList()) }
    var comments by remember { mutableStateOf<List<SharedCommentRow>>(emptyList()) }
    var newCommentText by remember { mutableStateOf("") }
    var editingCommentId by remember { mutableStateOf<String?>(null) }
    var editingCommentText by remember { mutableStateOf("") }
    var memberNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var contactsByKey by remember { mutableStateOf<Map<String, ContactRow>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showOverflow by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var reminderTarget by remember { mutableStateOf<Triple<String, Double, String?>?>(null) }
    var reloadTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                reloadTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(groupId, expenseId, reloadTick) {
        if (summary == null) isLoading = true
        error = null
        val loaded = GroupsRepository().load().getOrNull()?.firstOrNull { it.id == groupId }
        val exp = loaded?.expenses?.firstOrNull { it.id == expenseId }
        if (loaded == null || exp == null) {
            error = "Expense not found or already deleted"
            isLoading = false
            return@LaunchedEffect
        }
        val allContacts = runCatching {
            ContactsRepository().load().getOrThrow().contacts.map { it.contact }
        }.getOrDefault(emptyList())
        val contactsById = allContacts.associateBy { it.id }
        val engine = if (OfflineRuntime.isInitialized) OfflineRuntime.engine else null
        val maps = engine?.listGroupMemberMaps(currentUserId).orEmpty().associateBy { it.groupMemberId }
        val mappedContacts = buildMap {
            loaded.members.forEach { m ->
                val cid = maps[m.id]?.localContactId
                contactsById[cid]?.let { put(m.userId ?: m.id, it) }
            }
        }
        val names = allContacts.associate { it.id to it.name } +
            loaded.members.associate { (it.userId ?: it.id) to it.displayName }

        val actRows = ActivityRepository().loadActivity(groupId).getOrNull()?.rows.orEmpty()
            .filter {
                it.entityId == expenseId ||
                    (it.entityType == "split_expense" && it.summary.contains(exp.title, ignoreCase = true) && exp.title.isNotBlank())
            }
            .sortedBy { it.createdAt }

        val loadedComments = GroupsRepository().listComments(expenseId)
        summary = loaded
        expense = exp
        shares = loaded.shares.filter { it.splitExpenseId == expenseId }
        history = actRows
        comments = loadedComments
        memberNames = names
        contactsByKey = mappedContacts
        isLoading = false
    }

    val g = summary
    val exp = expense
    val myDisplayName = remember(memberNames, currentUserId) {
        val raw = memberNames[currentUserId] ?: LocalSyncStore.identity().displayName
        raw.ifBlank { "You" }
    }

    fun shareExpenseText() {
        if (g == null || exp == null) return
        val cat = inferExpenseCategory(exp.title, exp.categoryId)
        val text = buildString {
            append("${exp.title} — ${sharedMoney(exp.currency, exp.amount)}\n")
            append("${cat.label} · ${g.name} · ${splitRuleTitle(exp.splitRule)}\n")
            append("Date: ${exp.date}")
            if (!exp.notes.isNullOrBlank()) append("\nNote: ${exp.notes}")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share expense"))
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
            IconButton(onClick = onBack, modifier = Modifier.testTag("expense_detail_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text(
                "Expense",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (exp != null) {
                IconButton(onClick = ::shareExpenseText, modifier = Modifier.testTag("expense_detail_share_button")) {
                    Icon(SharedIcons.Share, contentDescription = "Share expense", tint = scheme.onSurface, modifier = Modifier.size(21.dp))
                }
                Box {
                    IconButton(onClick = { showOverflow = true }, modifier = Modifier.testTag("expense_detail_more_button")) {
                        Icon(SharedIcons.MoreVert, contentDescription = "Expense options", tint = scheme.onSurface)
                    }
                    DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                        DropdownMenuItem(
                            text = { Text("Edit expense") },
                            onClick = {
                                showOverflow = false
                                onEditExpense()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Share") },
                            onClick = {
                                showOverflow = false
                                shareExpenseText()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete expense", color = colors.destructive) },
                            onClick = {
                                showOverflow = false
                                showDeleteConfirm = true
                            },
                        )
                    }
                }
            }
        }

        when {
            isLoading -> Box(Modifier.padding(horizontal = spacing.pageMargin)) { EZSkeleton(rows = 5) }
            error != null || g == null || exp == null -> Box(Modifier.padding(horizontal = spacing.pageMargin)) {
                EZErrorState(message = error ?: "Expense unavailable", onRetry = onBack)
            }
            else -> {
                val memberById = g.members.associateBy { it.id }
                val memberByKey = g.members.associateBy { it.userId ?: it.id }
                val cat = inferExpenseCategory(exp.title, exp.categoryId)

                val lines = remember(shares, g, currentUserId, memberNames) {
                    shares.map { sh ->
                        val member = sh.groupMemberId?.let { memberById[it] }
                        val key = sh.userId ?: member?.userId ?: sh.groupMemberId.orEmpty()
                        val isMe = key == currentUserId
                        val name = memberNames[key] ?: member?.displayName ?: if (isMe) myDisplayName else "Member"
                        ExpenseParticipantLine(
                            key = key,
                            name = name,
                            isMe = isMe,
                            isPlaceholder = member?.status == "placeholder" || memberByKey[key]?.status == "placeholder",
                            paid = sh.paidAmount,
                            share = sh.shareAmount,
                            net = sh.paidAmount - sh.shareAmount,
                        )
                    }.sortedWith(compareByDescending<ExpenseParticipantLine> { it.paid }.thenByDescending { it.share })
                }

                val myLine = lines.firstOrNull { it.isMe }
                val myDelta = myLine?.net ?: 0.0
                val myShare = myLine?.share ?: 0.0
                val othersShare = (exp.amount - myShare).coerceAtLeast(0.0)
                val payers = lines.filter { it.paid > 0.01 }
                val primaryPayer = payers.maxByOrNull { it.paid }
                val payerText = when {
                    payers.size > 1 -> "Paid by ${payers.size} people"
                    primaryPayer?.isMe == true -> "Paid by $myDisplayName (You)"
                    primaryPayer != null -> "Paid by ${primaryPayer.name}"
                    exp.payerUserId == currentUserId -> "Paid by $myDisplayName (You)"
                    else -> "Paid by ${memberNames[exp.payerUserId] ?: "Member"}"
                }
                val timestampText = formatDetailTimestamp(exp.updatedAt.ifBlank { exp.date }, locale)
                val tileColors = listOf(
                    Color(0xFFFF8F6B),
                    Color(0xFFEA7BC5),
                    Color(0xFF42C4DC),
                    Color(0xFFF6B94E),
                    Color(0xFF6B85FF),
                )
                val tileBg = tileColors[(exp.title.lowercase().hashCode() and 0x7FFFFFFF) % tileColors.size]
                val useEmoji = cat.key != "general"

                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = spacing.pageMargin, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Hero card
                    AppleGroupedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (useEmoji) scheme.surfaceVariant.copy(alpha = 0.75f) else tileBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (useEmoji) {
                                        Text(cat.emoji, fontSize = 24.sp)
                                    } else {
                                        Text(
                                            exp.title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        exp.title.ifBlank { "Expense" },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${cat.emoji} ${cat.label} · ${g.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    sharedMoney(exp.currency, exp.amount),
                                    style = MaterialTheme.typography.displaySmall.merge(AppleTnumStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    "$payerText • $timestampText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }

                            // Tinted "You owe" / "You get back" / "Settled" box
                            val isOwed = myDelta > 0.01
                            val isOwing = myDelta < -0.01
                            val boxTint = when {
                                isOwed -> colors.success
                                isOwing -> colors.warning
                                else -> scheme.onSurfaceVariant
                            }
                            val barFraction = if (exp.amount > 0.0) {
                                (myShare / exp.amount).toFloat().coerceIn(0.04f, 1f)
                            } else 0f

                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(boxTint.copy(alpha = 0.14f))
                                    .border(0.75.dp, boxTint.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        when {
                                            isOwed -> "You get back"
                                            isOwing -> "You owe"
                                            myLine == null -> "You're not involved"
                                            else -> "You're settled"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isOwed || isOwing) scheme.onSurface else scheme.onSurfaceVariant,
                                    )
                                    if (isOwed || isOwing) {
                                        Text(
                                            sharedMoney(exp.currency, abs(myDelta)),
                                            style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                                            fontWeight = FontWeight.Bold,
                                            color = boxTint,
                                        )
                                    }
                                }
                                if (myLine != null) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(Capsule())
                                            .background(Color.White.copy(alpha = 0.14f)),
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(barFraction)
                                                .fillMaxHeight()
                                                .clip(Capsule())
                                                .background(boxTint),
                                        )
                                    }
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            "Your share: ${sharedMoney(exp.currency, myShare)}",
                                            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                            color = scheme.onSurfaceVariant,
                                        )
                                        Text(
                                            "Others: ${sharedMoney(exp.currency, othersShare)}",
                                            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Split breakdown header
                    val splitPeopleCount = lines.count { it.share > 0.005 || it.paid > 0.005 }
                    val isEqual = exp.splitRule.startsWith("equal")
                    val eachAmt = if (lines.isNotEmpty()) lines.firstOrNull { it.share > 0.0 }?.share ?: 0.0 else 0.0
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            splitRuleTitle(exp.splitRule),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        Text(
                            if (isEqual && eachAmt > 0.0) "${sharedMoney(exp.currency, eachAmt)} each · $splitPeopleCount people"
                            else "$splitPeopleCount ${if (splitPeopleCount == 1) "person" else "people"}",
                            style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                            color = scheme.onSurfaceVariant,
                        )
                    }

                    // Participants breakdown card
                    AppleGroupedCard {
                        Column {
                            lines.forEachIndexed { idx, line ->
                                val subText = buildString {
                                    if (line.paid > 0.01) {
                                        append("Paid ${sharedMoney(exp.currency, line.paid)} • Share ${sharedMoney(exp.currency, line.share)}")
                                    } else {
                                        append("Share ${sharedMoney(exp.currency, line.share)}")
                                    }
                                    if (line.isPlaceholder) append(" • not joined yet")
                                }
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    SharedAvatarCircle(name = line.name, sizeDp = 42)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                line.name,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = scheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (line.isMe) {
                                                Text(
                                                    "YOU",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = scheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .clip(Capsule())
                                                        .background(scheme.surfaceVariant)
                                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            subText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        when {
                                            line.net > 0.01 -> {
                                                Text(
                                                    "+${sharedMoney(exp.currency, line.net)}",
                                                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.success,
                                                )
                                                Text(
                                                    "Net to receive",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.success,
                                                )
                                            }
                                            line.net < -0.01 -> {
                                                Text(
                                                    sharedMoney(exp.currency, abs(line.net)),
                                                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                                    fontWeight = FontWeight.Bold,
                                                    color = scheme.onSurface,
                                                )
                                                val owesLabel = if (payers.size > 1) "To pay"
                                                else if (primaryPayer?.isMe == true) "Owes you"
                                                else "Owes ${primaryPayer?.name ?: "payer"}"
                                                Text(
                                                    owesLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                            else -> {
                                                Text(
                                                    "Settled",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                                if (idx < lines.lastIndex) AppleHairlineDivider(startInset = 54.dp)
                            }
                        }
                    }

                    if (!exp.notes.isNullOrBlank()) {
                        AppleGroupedCard {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Notes", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                                Text(exp.notes, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                            }
                        }
                    }

                    // Comments section (separate & editable, placed ABOVE History per decisions doc)
                    Text(
                        "Comments (${comments.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                    AppleGroupedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (comments.isEmpty()) {
                                Text(
                                    "No comments yet. Add a note for this expense.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            } else {
                                comments.forEachIndexed { idx, c ->
                                    if (editingCommentId == c.id) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            androidx.compose.material3.OutlinedTextField(
                                                value = editingCommentText,
                                                onValueChange = { editingCommentText = it },
                                                singleLine = false,
                                                maxLines = 3,
                                                modifier = Modifier.weight(1f).testTag("expense_comment_edit_input"),
                                                label = { Text("Edit comment") },
                                            )
                                            TextButton(
                                                onClick = {
                                                    val body = editingCommentText.trim()
                                                    if (body.isNotEmpty()) {
                                                        scope.launch {
                                                            GroupsRepository().updateComment(c, body).onSuccess { updated ->
                                                                comments = comments.map { if (it.id == updated.id) updated else it }
                                                                editingCommentId = null
                                                                editingCommentText = ""
                                                            }.onFailure { err ->
                                                                Toast.makeText(context, err.message ?: "Could not update comment", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.testTag("expense_comment_save_button"),
                                            ) { Text("Save", color = colors.success, fontWeight = FontWeight.Bold) }
                                        }
                                    } else {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            SharedAvatarCircle(name = c.authorName ?: "You", sizeDp = 30)
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    c.authorName ?: "Member",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = scheme.onSurface,
                                                )
                                                Text(
                                                    c.body,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = scheme.onSurface,
                                                )
                                                Text(
                                                    formatDetailTimestamp(c.createdAt, locale),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    editingCommentId = c.id
                                                    editingCommentText = c.body
                                                },
                                                modifier = Modifier.testTag("expense_comment_edit_${c.id}"),
                                            ) {
                                                Icon(
                                                    SharedIcons.Edit,
                                                    contentDescription = "Edit comment",
                                                    tint = scheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }
                                    if (idx < comments.lastIndex) AppleHairlineDivider(startInset = 40.dp)
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                androidx.compose.material3.OutlinedTextField(
                                    value = newCommentText,
                                    onValueChange = { newCommentText = it },
                                    singleLine = true,
                                    placeholder = { Text("Add a comment…") },
                                    modifier = Modifier.weight(1f).testTag("expense_comment_input"),
                                )
                                TextButton(
                                    enabled = newCommentText.isNotBlank(),
                                    onClick = {
                                        val body = newCommentText.trim()
                                        scope.launch {
                                            GroupsRepository().addComment(groupId, expenseId, body).onSuccess { created ->
                                                comments = comments + created
                                                newCommentText = ""
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "Could not add comment", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("expense_comment_post_button"),
                                ) { Text("Post", color = colors.success, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }

                    // History section
                    Text(
                        "History",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                    AppleGroupedCard {
                        val timelineItems = if (history.isNotEmpty()) {
                            history.map { row ->
                                val isEdit = row.kind.contains("edit", ignoreCase = true) || row.kind.contains("update", ignoreCase = true)
                                Triple(
                                    isEdit,
                                    row.summary,
                                    "${formatDetailTimestamp(row.createdAt, locale)} • ${sharedMoney(exp.currency, exp.amount)}",
                                )
                            }
                        } else {
                            listOf(
                                Triple(
                                    false,
                                    "$myDisplayName added \"${exp.title}\"",
                                    "$timestampText • ${sharedMoney(exp.currency, exp.amount)}",
                                ),
                            )
                        }
                        Column {
                            timelineItems.forEachIndexed { idx, (isEdit, headline, sub) ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(colors.success.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                if (isEdit) SharedIcons.Edit else SharedIcons.PlusCircle,
                                                contentDescription = null,
                                                tint = colors.success,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        if (idx < timelineItems.lastIndex) {
                                            Box(
                                                Modifier
                                                    .width(1.5.dp)
                                                    .height(26.dp)
                                                    .background(scheme.outlineVariant.copy(alpha = 0.5f)),
                                            )
                                        }
                                    }
                                    Column(
                                        Modifier.weight(1f).padding(top = 2.dp, bottom = if (idx < timelineItems.lastIndex) 14.dp else 2.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        val firstSpace = headline.indexOf(' ')
                                        Text(
                                            text = if (firstSpace > 0) buildAnnotatedString {
                                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(headline.substring(0, firstSpace)) }
                                                append(headline.substring(firstSpace))
                                            } else buildAnnotatedString { append(headline) },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = scheme.onSurface,
                                        )
                                        Text(sub, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }

                // Bottom pinned actions
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(scheme.background)
                        .padding(horizontal = spacing.pageMargin, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val owesMe = lines.filter { !it.isMe && it.net < -0.01 }.sortedBy { it.net }
                    val showRemind = myDelta > 0.01 && owesMe.isNotEmpty()
                    Row(
                        Modifier
                            .then(if (showRemind) Modifier.weight(0.95f) else Modifier.fillMaxWidth())
                            .heightIn(min = 52.dp)
                            .applePressClickable(pressedScale = 0.97f, onClick = onEditExpense)
                            .testTag("expense_detail_edit_button")
                            .clip(RoundedCornerShape(16.dp))
                            .background(scheme.surface)
                            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(SharedIcons.Edit, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Edit", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.success)
                    }
                    if (showRemind) {
                        val topDebtor = owesMe.first()
                        Row(
                            Modifier
                                .weight(1.45f)
                                .heightIn(min = 52.dp)
                                .applePressClickable(pressedScale = 0.97f) {
                                    reminderTarget = Triple(
                                        topDebtor.name,
                                        abs(topDebtor.net),
                                        contactsByKey[topDebtor.key]?.phone,
                                    )
                                }
                                .testTag("expense_detail_remind_button")
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.success),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(SharedIcons.Bell, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Send reminder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && exp != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete \"${exp.title}\"?") },
            text = { Text("This expense will be removed from group balances. You can undo this from Updates.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            GroupsRepository().deleteExpense(exp.id, groupId = groupId).onSuccess {
                                Toast.makeText(context, "Expense deleted", Toast.LENGTH_SHORT).show()
                                onBack()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Could not delete expense", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                ) { Text("Delete", color = colors.destructive, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    reminderTarget?.let { (name, amt, phone) ->
        if (g != null && exp != null) {
            SendReminderSheet(
                personName = name,
                groupName = g.name,
                amountFormatted = sharedMoney(exp.currency, amt),
                phoneNumber = phone,
                onDismiss = { reminderTarget = null },
            )
        }
    }
}

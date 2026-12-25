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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.feature.shared.sharedMoney
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import kotlinx.coroutines.launch

/**
 * Full-screen **Payment / Settlement Detail** screen (NO dock, NO app header):
 * - Matching screenshot `013924`.
 * - Top bar: back arrow, `Payment`, Share icon, `⋮` menu (`Share`, `Delete payment`).
 * - Hero card: green flying-money icon tile, `Dr paid You`, `Settlement · CASH · Try`,
 *   bold `₹131.67`, `Recorded <timestamp>`.
 * - `History` card: green circular `+` icon, `<Name> recorded a payment`, `<timestamp> • ₹131.67`.
 * - Bottom pinned full-width dark pill `Delete payment` button (amber/orange text) with confirm dialog.
 */
@Composable
fun GroupPaymentDetailScreen(
    groupId: String,
    settlementId: String,
    onBack: () -> Unit,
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
    var settlement by remember { mutableStateOf<SettlementRow?>(null) }
    var history by remember { mutableStateOf<List<ActivityRow>>(emptyList()) }
    var memberNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showOverflow by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(groupId, settlementId) {
        isLoading = true
        error = null
        val loaded = GroupsRepository().load().getOrNull()?.firstOrNull { it.id == groupId }
        val st = loaded?.settlements?.firstOrNull { it.id == settlementId }
        if (loaded == null || st == null) {
            error = "Payment not found or already deleted"
            isLoading = false
            return@LaunchedEffect
        }
        val allContacts = runCatching {
            ContactsRepository().load().getOrThrow().contacts.map { it.contact }
        }.getOrDefault(emptyList())
        val names = allContacts.associate { it.id to it.name } +
            loaded.members.associate { (it.userId ?: it.id) to it.displayName }

        val actRows = ActivityRepository().loadActivity(groupId).getOrNull()?.rows.orEmpty()
            .filter { it.entityId == settlementId }
            .sortedBy { it.createdAt }

        summary = loaded
        settlement = st
        history = actRows
        memberNames = names
        isLoading = false
    }

    val g = summary
    val st = settlement
    val myDisplayName = remember(memberNames, currentUserId) {
        val raw = memberNames[currentUserId] ?: LocalSyncStore.identity().displayName
        raw.ifBlank { "You" }
    }

    fun paymentParticipants(group: GroupSummary, row: SettlementRow): Pair<String, String> {
        val memberKeyByMemberId = group.members.associate { it.id to (it.userId ?: it.id) }
        val fromKey = row.fromMemberId?.let { memberKeyByMemberId[it] } ?: row.fromUserId
        val toKey = row.toMemberId?.let { memberKeyByMemberId[it] } ?: row.toUserId
        val fromLabel = if (fromKey == currentUserId) "You" else memberNames[fromKey] ?: "Member"
        val toLabel = if (toKey == currentUserId) "You" else memberNames[toKey] ?: "Member"
        return fromLabel to toLabel
    }

    fun sharePaymentText() {
        if (g == null || st == null) return
        val (fromLabel, toLabel) = paymentParticipants(g, st)
        val methodLabel = st.method.uppercase(locale).ifBlank { "CASH" }
        val text = buildString {
            append("$fromLabel paid $toLabel — ${sharedMoney(st.currency, st.amount)}\n")
            append("Settlement · $methodLabel · ${g.name}\n")
            append("Date: ${st.date}")
            if (!st.notes.isNullOrBlank()) append("\nNote: ${st.notes}")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share payment"))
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
            IconButton(onClick = onBack, modifier = Modifier.testTag("payment_detail_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text(
                "Payment",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (st != null) {
                IconButton(onClick = ::sharePaymentText, modifier = Modifier.testTag("payment_detail_share_button")) {
                    Icon(SharedIcons.Share, contentDescription = "Share payment", tint = scheme.onSurface, modifier = Modifier.size(21.dp))
                }
                Box {
                    IconButton(onClick = { showOverflow = true }, modifier = Modifier.testTag("payment_detail_more_button")) {
                        Icon(SharedIcons.MoreVert, contentDescription = "Payment options", tint = scheme.onSurface)
                    }
                    DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                        DropdownMenuItem(
                            text = { Text("Share") },
                            onClick = {
                                showOverflow = false
                                sharePaymentText()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete payment", color = colors.warning) },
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
            isLoading -> Box(Modifier.padding(horizontal = spacing.pageMargin)) { EZSkeleton(rows = 4) }
            error != null || g == null || st == null -> Box(Modifier.padding(horizontal = spacing.pageMargin)) {
                EZErrorState(message = error ?: "Payment unavailable", onRetry = onBack)
            }
            else -> {
                val (fromLabel, toLabel) = paymentParticipants(g, st)
                val methodLabel = st.method.uppercase(locale).ifBlank { "CASH" }
                val recordedIso = history.firstOrNull()?.createdAt ?: st.date
                val recordedLabel = formatDetailTimestamp(recordedIso, locale)

                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = spacing.pageMargin, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Hero Card matching screenshot 013924
                    AppleGroupedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(colors.success.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("💸", fontSize = 26.sp)
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        "$fromLabel paid $toLabel",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "Settlement · $methodLabel · ${g.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    sharedMoney(st.currency, st.amount),
                                    style = MaterialTheme.typography.displaySmall.merge(AppleTnumStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    "Recorded $recordedLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (!st.notes.isNullOrBlank()) {
                        AppleGroupedCard {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Notes", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                                Text(st.notes, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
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
                        val headline = "$myDisplayName recorded a payment"
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(colors.success.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(SharedIcons.PlusCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val firstSpace = headline.indexOf(' ')
                                Text(
                                    text = if (firstSpace > 0) buildAnnotatedString {
                                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(headline.substring(0, firstSpace)) }
                                        append(headline.substring(firstSpace))
                                    } else buildAnnotatedString { append(headline) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    "$recordedLabel • ${sharedMoney(st.currency, st.amount)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Bottom pinned Delete payment button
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
                            .applePressClickable(pressedScale = 0.97f) { showDeleteConfirm = true }
                            .testTag("payment_detail_delete_button")
                            .clip(RoundedCornerShape(16.dp))
                            .background(scheme.surface)
                            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(SharedIcons.Trash, contentDescription = null, tint = colors.warning, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Delete payment",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.warning,
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && st != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete this payment?") },
            text = { Text("Deleting ${sharedMoney(st.currency, st.amount)} will restore the previous group balances. You can undo this from Updates.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            GroupsRepository().deleteSettlement(st.id, groupId = groupId).onSuccess {
                                Toast.makeText(context, "Payment deleted", Toast.LENGTH_SHORT).show()
                                onBack()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Could not delete payment", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                ) { Text("Delete", color = colors.warning, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

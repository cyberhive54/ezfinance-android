package com.ezfinance.app.ui.feature.shared

import android.content.Intent
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.feature.groups.formatDetailTimestamp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import java.io.File

/**
 * Full-screen **1-on-1 Friend Transaction Detail** screen.
 * Shows hero amount (symbol-first), direction, date & time, note, currency, device/sync status,
 * receipt attachment preview (tap for full-screen), history timeline, edit/share/delete actions,
 * and reminder button when your friend owes you.
 */
@Composable
fun FriendDirectDetailScreen(
    contactKey: String,
    groupId: String,
    expenseId: String,
    onBack: () -> Unit,
    onEditEntry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val currentUserId = remember { OfflineRuntime.activeUserId() }

    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var friendName by remember { mutableStateOf("Friend") }
    var isConnected by remember { mutableStateOf(false) }
    var expense by remember { mutableStateOf<SplitExpenseRow?>(null) }
    var attachments by remember { mutableStateOf<List<AttachmentRow>>(emptyList()) }
    var history by remember { mutableStateOf<List<ActivityRow>>(emptyList()) }

    var showOverflow by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showReminderSheet by remember { mutableStateOf(false) }
    var showFullImage by remember { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) reloadTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(contactKey, groupId, expenseId, reloadTick) {
        val groupsRepo = GroupsRepository()
        val contacts = ContactsRepository().load().getOrNull()?.contacts.orEmpty()
        val cleanKey = contactKey.trim()
        val cs = when {
            cleanKey.startsWith("c-") -> contacts.firstOrNull { it.contact.id == cleanKey.removePrefix("c-") }
            else -> contacts.firstOrNull {
                it.contact.id == cleanKey || it.contact.name.equals(cleanKey.removePrefix("name:"), ignoreCase = true)
            }
        }
        isConnected = cs?.linkDetails != null ||
            com.ezfinance.app.data.sync.LocalSyncStore.state.value.profiles[groupId]?.isLive == true
        val group = groupsRepo.load().getOrDefault(emptyList()).firstOrNull { it.id == groupId }
        val row = group?.expenses?.firstOrNull { it.id == expenseId }
        if (row == null) {
            error = "This entry is no longer available."
            isLoading = false
            return@LaunchedEffect
        }
        friendName = cs?.contact?.name
            ?: group.name.takeIf { it.isNotBlank() }
            ?: "Friend"
        expense = row
        attachments = groupsRepo.listExpenseAttachments(row.id)
        history = ActivityRepository().loadActivity(groupId).getOrNull()?.rows.orEmpty()
            .filter {
                it.entityId == row.id ||
                    (it.entityType == "split_expense" && row.title.isNotBlank() && it.summary.contains(row.title, ignoreCase = true))
            }
            .sortedByDescending { it.createdAt }
        error = null
        isLoading = false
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
            IconButton(onClick = onBack, modifier = Modifier.testTag("direct_detail_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text(
                "Entry details",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (expense != null) {
                Box {
                    IconButton(
                        onClick = { showOverflow = true },
                        modifier = Modifier.testTag("direct_detail_more_button"),
                    ) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = scheme.onSurface)
                    }
                    DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                        DropdownMenuItem(
                            text = { Text("Edit entry") },
                            onClick = {
                                showOverflow = false
                                onEditEntry()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Share summary") },
                            onClick = {
                                showOverflow = false
                                val exp = expense ?: return@DropdownMenuItem
                                val dir = if (exp.payerUserId == currentUserId) "I gave $friendName" else "I got from $friendName"
                                val shareText = "$dir: ${sharedMoney(exp.currency, exp.amount)}\n" +
                                    "${exp.notes?.takeIf { it.isNotBlank() } ?: exp.title}\n" +
                                    formatExpenseDateTimeLabel(exp.date, locale)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share entry"))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete entry", color = colors.destructive) },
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
            isLoading -> Box(Modifier.padding(spacing.pageMargin)) { EZSkeleton(rows = 5) }
            error != null || expense == null -> Box(Modifier.padding(spacing.pageMargin)) {
                EZErrorState(message = error ?: "Entry not found", onRetry = onBack)
            }
            else -> {
                val exp = expense!!
                val iGave = exp.payerUserId == currentUserId
                val accent = if (iGave) colors.success else colors.warning
                val dateTimeLabel = formatExpenseDateTimeLabel(exp.date, locale)
                val receipt = attachments.lastOrNull()
                val receiptBitmap = remember(receipt?.url) {
                    receipt?.url?.let { path ->
                        runCatching {
                            val f = File(path)
                            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
                        }.getOrNull()
                    }
                }

                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = spacing.pageMargin, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Hero card
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(accent.copy(alpha = 0.20f), accent.copy(alpha = 0.08f), scheme.surface),
                                ),
                            )
                            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SharedAvatarCircle(name = friendName, sizeDp = 44)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    exp.title.ifBlank { if (iGave) "You gave $friendName" else "You got from $friendName" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    dateTimeLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                "Direct 1-on-1",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentStrong,
                                modifier = Modifier
                                    .clip(Capsule())
                                    .background(colors.accentSoft)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }

                        Text(
                            sharedMoney(exp.currency, exp.amount),
                            style = MaterialTheme.typography.displaySmall.merge(AppleTnumStyle),
                            fontWeight = FontWeight.Bold,
                            color = accent,
                        )

                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(accent.copy(alpha = 0.14f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                if (iGave) {
                                    "You gave $friendName · they owe you ${sharedMoney(exp.currency, exp.amount)}"
                                } else {
                                    "You got from $friendName · you owe ${sharedMoney(exp.currency, exp.amount)}"
                                },
                                style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = accent,
                            )
                        }
                    }

                    // Details card
                    AppleGroupedCard {
                        Column {
                            DetailRow(label = "With", value = friendName)
                            AppleHairlineDivider()
                            DetailRow(label = "Direction", value = if (iGave) "I gave" else "I got", valueColor = accent)
                            AppleHairlineDivider()
                            DetailRow(label = "Currency", value = "${sharedCurrencySymbol(exp.currency)} ${exp.currency.uppercase()}")
                            AppleHairlineDivider()
                            DetailRow(label = "Date & time", value = dateTimeLabel)
                            if (!exp.notes.isNullOrBlank()) {
                                AppleHairlineDivider()
                                DetailRow(label = "Note", value = exp.notes.orEmpty())
                            }
                            AppleHairlineDivider()
                            DetailRow(
                                label = "Sync status",
                                value = if (isConnected) "Connected friend" else "Saved on this device",
                            )
                        }
                    }

                    // Attachment card
                    AppleGroupedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Receipt or photo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                TextButton(onClick = onEditEntry) {
                                    Text(if (receipt != null) "Change" else "Attach", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (receipt == null) {
                                Text(
                                    "No photo attached yet. Tap Attach to add a receipt or screenshot.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            } else if (receiptBitmap != null) {
                                Image(
                                    bitmap = receiptBitmap.asImageBitmap(),
                                    contentDescription = "Receipt photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { showFullImage = receipt.url }
                                        .testTag("direct_detail_receipt_image"),
                                )
                                Text(
                                    "Tap photo to view full screen",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            } else {
                                Text(
                                    "This photo is no longer available on this device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // History card
                    AppleGroupedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("History", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (history.isEmpty()) {
                                Text(
                                    "Recorded · ${formatDetailTimestamp(exp.updatedAt.ifBlank { exp.date }, locale)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            } else {
                                history.forEachIndexed { idx, row ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(row.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                        Text(
                                            formatDetailTimestamp(row.createdAt, locale),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    if (idx < history.lastIndex) AppleHairlineDivider()
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // Sticky bottom bar
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(scheme.background)
                        .padding(horizontal = spacing.pageMargin, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .clip(Capsule())
                            .border(1.dp, scheme.outlineVariant, Capsule())
                            .background(scheme.surface)
                            .clickable(onClick = onEditEntry)
                            .testTag("direct_detail_edit_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Edit", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                    }
                    if (iGave) {
                        EZButton(
                            text = "Send reminder",
                            onClick = { showReminderSheet = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("direct_detail_remind_button"),
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && expense != null) {
        val exp = expense!!
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete this entry?") },
            text = {
                Text("${exp.title} (${sharedMoney(exp.currency, exp.amount)}) will be removed from your 1-on-1 balance.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            GroupsRepository().deleteExpense(exp.id, groupId = groupId).fold(
                                onSuccess = {
                                    Toast.makeText(context, "Entry deleted", Toast.LENGTH_SHORT).show()
                                    onBack()
                                },
                                onFailure = { err ->
                                    Toast.makeText(context, err.message ?: "Could not delete entry", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    },
                ) {
                    Text("Delete", color = colors.destructive, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showReminderSheet && expense != null) {
        val exp = expense!!
        SendReminderSheet(
            personName = friendName,
            groupName = "Direct 1-on-1",
            amountFormatted = sharedMoney(exp.currency, exp.amount),
            onDismiss = { showReminderSheet = false },
        )
    }

    showFullImage?.let { path ->
        val bmp = remember(path) {
            runCatching { BitmapFactory.decodeFile(File(path).absolutePath) }.getOrNull()
        }
        Dialog(onDismissRequest = { showFullImage = null }) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black),
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Full receipt photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(420.dp),
                    )
                }
                IconButton(
                    onClick = { showFullImage = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(48.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close preview", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.38f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = valueColor,
            modifier = Modifier.weight(0.62f),
        )
    }
}

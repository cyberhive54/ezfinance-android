package com.ezfinance.app.ui.feature.groups

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.sync.BackupManager
import com.ezfinance.app.data.sync.GroupSyncProfile
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.data.sync.NostrRelayPool
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.feature.shared.SharedAvatarCircle
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Full-screen **Invite people** page (NO dock, NO app header):
 * - For **Offline-only** groups: hides invite link/email sections; offers "Turn on online sync" and "Share .ezgroup file".
 * - For **Online** groups: shows spaced invite code, Copy link, share actions, expiry picker (7d/30d/Never, default Never),
 *   reset invite code, and joined members. No QR codes and no legacy format hints.
 */
@Composable
fun GroupInviteScreen(
    groupId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = LocalLocale.current.platformLocale
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    val syncState by LocalSyncStore.state.collectAsState()
    var summary by remember { mutableStateOf<GroupSummary?>(null) }
    var profileOverride by remember { mutableStateOf<GroupSyncProfile?>(null) }
    val profile = syncState.profiles[groupId] ?: profileOverride
    var emailDraft by remember { mutableStateOf("") }
    var showAddFromPeople by remember { mutableStateOf(false) }
    var showAddMemberSheet by remember { mutableStateOf(false) }
    var showExpiresSheet by remember { mutableStateOf(false) }
    var showOldRecordsSheet by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        GroupsRepository().load()
            .onSuccess { list ->
                val found = list.firstOrNull { it.id == groupId }
                summary = found
                loadError = if (found == null) "This group could not be found." else null
            }
            .onFailure { err ->
                loadError = err.message?.takeIf(String::isNotBlank) ?: "Could not load group details."
            }
        profileOverride = LocalSyncStore.profile(groupId)
    }

    LaunchedEffect(groupId) { reload() }

    val g = summary
    val isOnline = profile?.isLive == true
    val rawCode = profile?.inviteCode.orEmpty()
    val displayCode = remember(rawCode) {
        if (rawCode.length >= 6) "${rawCode.take(rawCode.length / 2)} ${rawCode.drop(rawCode.length / 2)}" else rawCode
    }
    val shareLink = remember(profile, g) {
        if (isOnline && g != null) {
            NostrRelayPool.buildShareLink(groupId, g.name, g.icon ?: "🍕", "Group") ?: "ezfinance://join?code=$rawCode"
        } else {
            ""
        }
    }
    val qrLink = remember(profile, shareLink) {
        if (isOnline) NostrRelayPool.buildCompactQrLink(groupId) ?: shareLink else ""
    }
    val inviteMessage = remember(g, shareLink, displayCode) {
        "Join \"${g?.name ?: "our group"}\" on EZfinance to split expenses together!\n\nCode: $displayCode\n$shareLink"
    }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    fun shareEmail(toEmail: String? = null) {
        val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:${toEmail.orEmpty()}")
            putExtra(Intent.EXTRA_SUBJECT, "Join \"${g?.name ?: "our group"}\" on EZfinance")
            putExtra(Intent.EXTRA_TEXT, inviteMessage)
        }
        runCatching { context.startActivity(mailIntent) }.onFailure {
            Toast.makeText(context, "No email app found", Toast.LENGTH_SHORT).show()
        }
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
            IconButton(onClick = onBack, modifier = Modifier.testTag("invite_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text("Invite people", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = scheme.onSurface)
        }

        if (g == null) {
            Box(Modifier.padding(spacing.pageMargin)) {
                if (loadError != null) {
                    EZErrorState(
                        message = loadError!!,
                        onRetry = {
                            loadError = null
                            scope.launch { reload() }
                        },
                    )
                } else {
                    EZSkeleton(rows = 4)
                }
            }
        } else {
            val memberCount = g.members.size.coerceAtLeast(1)
            val waitingMembers = g.members.filter { it.status == "placeholder" }
            val activeMembers = g.members.filter { it.status != "placeholder" }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = spacing.pageMargin, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Compact group header
                item(key = "hdr") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.success.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(g.icon?.takeIf { it.isNotBlank() } ?: "🏖️", fontSize = 21.sp)
                        }
                        Column {
                            Text(g.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                if (memberCount == 1) "1 person so far" else "$memberCount people so far",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Already know them? (Always available for both offline & online groups)
                item(key = "known_card") {
                    AppleGroupedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Already know them?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "People you have split with before go straight in. No link needed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .applePressClickable(pressedScale = 0.97f) { showAddFromPeople = true }
                                    .testTag("invite_add_from_people_button")
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(scheme.surfaceVariant.copy(alpha = 0.45f))
                                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(SharedIcons.PersonPlus, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Add from your people", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.success)
                            }
                        }
                    }
                }

                if (!isOnline) {
                    // Offline-only group notice (invite link and email sections strictly hidden)
                    item(key = "offline_notice") {
                        AppleGroupedCard {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.warning, modifier = Modifier.size(20.dp))
                                    Text("Offline-only group", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    "Invite codes, links, and email invites are only available for online groups. Turn on online sync (private & encrypted, no sign-in needed) or share a group backup file.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .applePressClickable(pressedScale = 0.97f) {
                                            val updated = NostrRelayPool.enableLiveSync(
                                                groupId = groupId,
                                                name = g.name,
                                                emoji = g.icon?.takeIf { it.isNotBlank() } ?: "🍕",
                                                type = "Group",
                                                currency = g.currency,
                                            )
                                            scope.launch { GroupsRepository().seedGroupToSync(groupId) }
                                            profileOverride = updated
                                            Toast.makeText(context, "Online sync turned on", Toast.LENGTH_SHORT).show()
                                        }
                                        .testTag("invite_enable_online_button")
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(colors.success),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("Turn on online sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 46.dp)
                                        .applePressClickable(pressedScale = 0.97f) {
                                            scope.launch {
                                                BackupManager.buildEzGroupPackage(
                                                    groupId = groupId,
                                                    groupName = g.name,
                                                    emoji = g.icon ?: "🍕",
                                                    type = "Group",
                                                    currency = g.currency,
                                                    passphrase = null,
                                                ).onSuccess { bytes ->
                                                    val file = BackupManager.writeTempShareFile(context, BackupManager.defaultGroupFileName(g.name), bytes)
                                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "application/octet-stream"
                                                        putExtra(Intent.EXTRA_STREAM, uri)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    context.startActivity(Intent.createChooser(intent, "Share .ezgroup file"))
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "Could not export group file", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(7.dp))
                                    Text("Share .ezgroup file", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                } else {
                    // ONLINE GROUP ONLY: Invite code card (QR removed per decision)
                    item(key = "code_card") {
                        AppleGroupedCard {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text("Share this invite code", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Friends can enter the code in Join a group or open your invite link.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.applePressClickable { copyText("Invite code", rawCode) },
                                ) {
                                    Text(
                                        displayCode,
                                        fontSize = 24.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.success,
                                        letterSpacing = 2.sp,
                                    )
                                    Icon(SharedIcons.Copy, contentDescription = "Copy code", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                                Row(
                                    Modifier
                                        .applePressClickable(pressedScale = 0.95f) { copyText("Invite link", shareLink) }
                                        .testTag("invite_copy_link_button")
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(SharedIcons.Link, contentDescription = null, tint = colors.success, modifier = Modifier.size(16.dp))
                                    Text("Copy invite link", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.success)
                                }
                            }
                        }
                    }

                    // Send the invite
                    item(key = "send_hdr") {
                        Text(
                            "Send the invite",
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                    }
                    item(key = "send_card") {
                        AppleGroupedCard {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                InviteCircleButton(SharedIcons.ChatBubble, "WhatsApp", Color(0xFF16C65B), Color.White) {
                                    val wa = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        setPackage("com.whatsapp")
                                        putExtra(Intent.EXTRA_TEXT, inviteMessage)
                                    }
                                    runCatching { context.startActivity(wa) }.onFailure {
                                        val fb = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, inviteMessage)
                                        }
                                        context.startActivity(Intent.createChooser(fb, "Send invite"))
                                    }
                                }
                                InviteCircleButton(Icons.Rounded.Email, "Email", Color(0xFF20344A), Color(0xFF6DA6FF)) {
                                    shareEmail()
                                }
                                InviteCircleButton(SharedIcons.Link, "Copy link", Color(0xFF31214F), Color(0xFFB68AFF)) {
                                    copyText("Invite link", shareLink)
                                }
                                InviteCircleButton(Icons.Rounded.Share, "More", scheme.surfaceVariant, scheme.onSurface) {
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, inviteMessage)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share invite"))
                                }
                            }
                        }
                    }

                    // Invite specific people by email
                    item(key = "email_hdr") {
                        Text(
                            "Invite specific people by email",
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                    }
                    item(key = "email_card") {
                        AppleGroupedCard {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(scheme.surfaceVariant.copy(alpha = 0.6f))
                                            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text("@", style = MaterialTheme.typography.titleSmall, color = scheme.onSurfaceVariant)
                                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                            if (emailDraft.isEmpty()) {
                                                Text("friend@email.com", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant.copy(alpha = 0.65f))
                                            }
                                            BasicTextField(
                                                value = emailDraft,
                                                onValueChange = { emailDraft = it },
                                                singleLine = true,
                                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                                                cursorBrush = SolidColor(colors.accent),
                                                modifier = Modifier.fillMaxWidth().testTag("invite_email_input"),
                                            )
                                        }
                                    }
                                    Box(
                                        Modifier
                                            .heightIn(min = 48.dp)
                                            .applePressClickable(pressedScale = 0.95f) {
                                                val clean = emailDraft.trim()
                                                if (clean.contains("@")) {
                                                    shareEmail(clean)
                                                    emailDraft = ""
                                                } else {
                                                    Toast.makeText(context, "Enter a valid email address", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            .testTag("invite_email_add_button")
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(colors.success)
                                            .padding(horizontal = 20.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("Add", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                                Text(
                                    "Opens your own mail app with the invite written. EZfinance never stores their address.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // Link settings card (4 rows!)
                    item(key = "settings_hdr") {
                        Text(
                            "Link settings",
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                    }
                    item(key = "settings_card") {
                        val curProf = profile!!
                        val expiryText = remember(curProf.inviteExpiryDays, curProf.inviteCreatedAtMs, locale) {
                            val days = curProf.inviteExpiryDays
                            if (days == null) {
                                "Never"
                            } else {
                                val expDate = Instant.ofEpochMilli(curProf.inviteCreatedAtMs)
                                    .plusSeconds(days.toLong() * 86_400L)
                                    .atZone(ZoneId.systemDefault())
                                    .toLocalDate()
                                    .format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
                                "In $days days · $expDate"
                            }
                        }
                        val oldRecText = when (curProf.oldRecordsPolicy) {
                            "own" -> "New joinee can see their own records"
                            "after_join" -> "New joinee starts after being joined"
                            else -> "New joinee can see old records"
                        }
                        AppleGroupedCard {
                            Column {
                                // 1. Expires (editable bottom sheet with right arrow!)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { showExpiresSheet = true }
                                        .testTag("invite_expires_row")
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(SharedIcons.Clock, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Expires", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(expiryText, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                    }
                                    Icon(SharedIcons.ChevronRight, contentDescription = "Edit expiry", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                                AppleHairlineDivider(startInset = 32.dp)

                                // 2. Who can use it (fixed)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(SharedIcons.PersonPlus, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Who can use it", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "Anyone with the link or code, as many times as needed",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                AppleHairlineDivider(startInset = 32.dp)

                                // 3. Old records for new joinee (editable 3-option sheet!)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { showOldRecordsSheet = true }
                                        .testTag("invite_old_records_row")
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(SharedIcons.Receipt, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Old records for new joinee", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(oldRecText, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                    }
                                    Icon(SharedIcons.ChevronRight, contentDescription = "Edit old records policy", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                                AppleHairlineDivider(startInset = 32.dp)

                                // 4. Reset invite code
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { showResetConfirm = true }
                                        .testTag("invite_reset_code_row")
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = colors.warning, modifier = Modifier.size(20.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Reset invite code", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = colors.warning)
                                        Text("Turns the current code and link off", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                // Waiting to join
                if (waitingMembers.isNotEmpty()) {
                    item(key = "waiting_hdr") {
                        Text(
                            "Waiting to join",
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                    }
                    item(key = "waiting_card") {
                        AppleGroupedCard {
                            Column {
                                waitingMembers.forEachIndexed { idx, m ->
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        SharedAvatarCircle(name = m.displayName, sizeDp = 38)
                                        Column(Modifier.weight(1f)) {
                                            Text(m.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                            Text("Claims this name and balance on joining", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                        }
                                    }
                                    if (idx < waitingMembers.lastIndex) AppleHairlineDivider(startInset = 50.dp)
                                }
                            }
                        }
                    }
                }

                // Already in
                item(key = "already_hdr") {
                    Text(
                        "Already in",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                }
                item(key = "already_card") {
                    AppleGroupedCard {
                        Column {
                            activeMembers.forEachIndexed { idx, m ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    SharedAvatarCircle(name = m.displayName, sizeDp = 38)
                                    Column(Modifier.weight(1f)) {
                                        Text(m.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                        Text("On EZfinance", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                    }
                                }
                                if (idx < activeMembers.lastIndex) AppleHairlineDivider(startInset = 50.dp)
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (showAddFromPeople && g != null) {
        AddToGroupSheet(
            groupId = groupId,
            groupName = g.name,
            existingMemberNames = g.members.map { it.displayName }.toSet(),
            onDismiss = { showAddFromPeople = false },
            onAddSomeoneNew = { showAddMemberSheet = true },
            onMembersAdded = {
                showAddFromPeople = false
                scope.launch { reload() }
            },
        )
    }

    if (showAddMemberSheet) {
        AddGroupMemberSheet(
            isBusy = isBusy,
            onAdd = { input ->
                if (isBusy) return@AddGroupMemberSheet
                isBusy = true
                scope.launch {
                    val res = GroupsRepository().addMember(groupId, input)
                    isBusy = false
                    res.onSuccess {
                        showAddMemberSheet = false
                        Toast.makeText(context, "Added ${input.displayName}", Toast.LENGTH_SHORT).show()
                        reload()
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Could not add member", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { showAddMemberSheet = false },
        )
    }

    if (showExpiresSheet && profile != null) {
        InviteOptionPickerSheet(
            title = "Invite link expires",
            options = listOf(
                Triple("7", "In 7 days", "Good for quick trips or dinners"),
                Triple("30", "In 30 days", "Expires automatically after a month"),
                Triple("never", "Never", "Default — stays active until you reset the code"),
            ),
            selectedKey = profile!!.inviteExpiryDays?.toString() ?: "never",
            onDismiss = { showExpiresSheet = false },
            onPick = { key ->
                val updated = profile!!.copy(
                    inviteExpiryDays = if (key == "never") null else key.toIntOrNull(),
                    inviteCreatedAtMs = System.currentTimeMillis(),
                )
                LocalSyncStore.upsertProfile(updated)
                profileOverride = updated
                g?.let {
                    NostrRelayPool.syncGroupPolicy(groupId, it.name, it.icon ?: "🍕", "Group", it.currency)
                }
                showExpiresSheet = false
            },
        )
    }

    if (showOldRecordsSheet && profile != null) {
        InviteOptionPickerSheet(
            title = "Old records for new joinee",
            options = listOf(
                Triple("all", "New joinee can see old records", "Shows the full group history from the beginning"),
                Triple(
                    "own",
                    "New joinee can see their own records",
                    "Online groups only — map an existing unmapped person in the group to the new joinee",
                ),
                Triple("after_join", "New joinee starts after being joined", "Only expenses added after they join are visible to them"),
            ),
            selectedKey = profile!!.oldRecordsPolicy,
            onDismiss = { showOldRecordsSheet = false },
            onPick = { key ->
                val updated = profile!!.copy(oldRecordsPolicy = key)
                LocalSyncStore.upsertProfile(updated)
                profileOverride = updated
                g?.let {
                    NostrRelayPool.syncGroupPolicy(groupId, it.name, it.icon ?: "🍕", "Group", it.currency)
                }
                showOldRecordsSheet = false
            },
        )
    }

    if (showResetConfirm && g != null) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset the invite code?", fontWeight = FontWeight.Bold) },
            text = { Text("The old code and link stop working straight away. Everyone who already joined stays in the group.") },
            confirmButton = {
                Box(
                    Modifier
                        .applePressClickable(pressedScale = 0.95f) {
                            showResetConfirm = false
                            val updated = NostrRelayPool.resetInviteCode(
                                groupId = groupId,
                                name = g.name,
                                emoji = g.icon ?: "🍕",
                                type = "Group",
                                currency = g.currency,
                            )
                            if (updated != null) profileOverride = updated
                            Toast.makeText(context, "Invite code reset", Toast.LENGTH_SHORT).show()
                        }
                        .testTag("invite_reset_confirm_button")
                        .clip(Capsule())
                        .background(colors.success)
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text("Reset", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel", color = colors.success, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

@Composable
private fun InviteCircleButton(
    icon: ImageVector,
    label: String,
    bg: Color,
    tint: Color,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InviteOptionPickerSheet(
    title: String,
    options: List<Triple<String, String, String>>,
    selectedKey: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppleSheetHeader(title = title, onClose = onDismiss)
            options.forEachIndexed { idx, (key, label, subtitle) ->
                val active = key == selectedKey
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) colors.success.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onPick(key) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = if (active) colors.success else scheme.onSurface)
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    }
                    if (active) {
                        Icon(SharedIcons.Check, contentDescription = "Selected", tint = colors.success, modifier = Modifier.size(20.dp))
                    }
                }
                if (idx < options.lastIndex) AppleHairlineDivider()
            }
        }
    }
}

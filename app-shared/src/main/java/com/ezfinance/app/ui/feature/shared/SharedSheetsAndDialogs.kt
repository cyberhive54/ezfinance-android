package com.ezfinance.app.ui.feature.shared

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.data.sync.BackupManager
import com.ezfinance.app.data.sync.GroupSyncMode
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.data.sync.NostrCrypto
import com.ezfinance.app.data.sync.NostrRelayPool
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch

/** Copy helper with gentle toast feedback. */
private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

private fun readClipboard(context: Context): String {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
}

private fun sharePlainText(context: Context, subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, subject))
}

private fun shareFile(context: Context, fileName: String, bytes: ByteArray, subject: String) {
    val file = BackupManager.writeTempShareFile(context, fileName, bytes)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/octet-stream"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, subject)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, subject))
}

/** Join Group sheet: paste invite link, 6-char relay code, or import `.ezgroup` file. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinGroupSheet(
    onDismiss: () -> Unit,
    onJoined: (groupId: String, name: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var linkDraft by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var codeDraft by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var feedback by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            feedback = null
            val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            if (bytes == null) {
                feedback = "Could not read selected file."
                isBusy = false
                return@launch
            }
            BackupManager.importEzGroupPackage(bytes)
                .onSuccess { (pkg, merged) ->
                    val gid = pkg.syncProfile?.groupId ?: pkg.ops.firstOrNull()?.groupId.orEmpty()
                    Toast.makeText(context, "Imported ${pkg.groupName} ($merged updates)", Toast.LENGTH_SHORT).show()
                    isBusy = false
                    onJoined(gid, pkg.groupName)
                }
                .onFailure {
                    feedback = it.message ?: "Could not open .ezgroup file."
                    isBusy = false
                }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = "Join a group", onClose = onDismiss)
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Paste the invite link", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EZField(
                            label = "Invite link",
                            value = linkDraft,
                            onValueChange = { linkDraft = it; feedback = null },
                            placeholder = "Paste invite link",
                            modifier = Modifier.weight(1f).testTag("join_link_input"),
                        )
                        IconButton(
                            onClick = {
                                val pasted = readClipboard(context)
                                if (pasted.isNotBlank()) {
                                    linkDraft = pasted.trim()
                                    feedback = null
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("join_paste_button"),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Paste invite link", tint = colors.accent)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider(Modifier.weight(1f))
                        Text("or", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        HorizontalDivider(Modifier.weight(1f))
                    }
                    Text("Type the 8-character code", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    EZField(
                        label = "Code",
                        value = codeDraft,
                        onValueChange = { codeDraft = NostrCrypto.normalizeInviteCode(it); feedback = null },
                        placeholder = "UHUZ BVN4",
                        modifier = Modifier.fillMaxWidth().testTag("join_code_input"),
                    )
                }
            }

            feedback?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.destructive)
            }

            EZButton(
                text = if (isBusy) "Joining…" else "Join group",
                enabled = !isBusy && (linkDraft.isNotBlank() || codeDraft.length in 6..8),
                onClick = {
                    if (isBusy) return@EZButton
                    isBusy = true
                    feedback = null
                    val trimmedLink = linkDraft.trim()
                    val normalizedCode = NostrCrypto.normalizeInviteCode(codeDraft)
                    scope.launch {
                        if (trimmedLink.isNotBlank()) {
                            val payload = NostrCrypto.parseJoinUri(trimmedLink)
                            if (payload != null) {
                                val sourceOrigin = NostrCrypto.extractSyncServerBaseFromWebJoinUrl(trimmedLink)
                                when (val res = NostrRelayPool.joinFromLinkPayload(payload, sourceOrigin)) {
                                    is NostrRelayPool.JoinResult.Joined -> {
                                        com.ezfinance.app.data.sync.RemoteGroupSyncApplier.ensureLocalGroupForJoin(
                                            profile = res.profile,
                                            name = payload.name,
                                            emoji = payload.emoji,
                                            currency = payload.currency,
                                        )
                                        isBusy = false
                                        onJoined(res.profile.groupId, res.name)
                                    }
                                    is NostrRelayPool.JoinResult.Failed -> {
                                        feedback = res.reason
                                        isBusy = false
                                    }
                                }
                                return@launch
                            }
                            val shortCode = NostrCrypto.extractJoinCode(trimmedLink)
                            if (shortCode != null) {
                                val shortOrigin = NostrCrypto.extractSyncServerBaseFromWebJoinUrl(trimmedLink)
                                when (val res = NostrRelayPool.joinByInviteCode(shortCode, serverUrlOverride = shortOrigin)) {
                                    is NostrRelayPool.JoinResult.Joined -> {
                                        com.ezfinance.app.data.sync.RemoteGroupSyncApplier.ensureLocalGroupForJoin(
                                            profile = res.profile,
                                            name = res.name,
                                            emoji = res.emoji,
                                            currency = res.currency,
                                        )
                                        isBusy = false
                                        onJoined(res.profile.groupId, res.name)
                                    }
                                    is NostrRelayPool.JoinResult.Failed -> {
                                        feedback = res.reason
                                        isBusy = false
                                    }
                                }
                                return@launch
                            }
                            if (normalizedCode.length !in 6..8) {
                                feedback = "That doesn't look like a valid EZfinance invite link."
                                isBusy = false
                                return@launch
                            }
                            Toast.makeText(context, "Using the invite code below", Toast.LENGTH_SHORT).show()
                        }
                        when (val res = NostrRelayPool.joinByInviteCode(normalizedCode)) {
                            is NostrRelayPool.JoinResult.Joined -> {
                                com.ezfinance.app.data.sync.RemoteGroupSyncApplier.ensureLocalGroupForJoin(
                                    profile = res.profile,
                                    name = res.name,
                                    emoji = res.emoji,
                                    currency = res.currency,
                                )
                                isBusy = false
                                onJoined(res.profile.groupId, res.name)
                            }
                            is NostrRelayPool.JoinResult.Failed -> {
                                feedback = res.reason
                                isBusy = false
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("join_submit_button"),
            )

            AppleSecondaryButton(
                text = "Import group file",
                onClick = { importLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth().testTag("join_import_ezgroup_button"),
            )

            Text(
                "Only people with this link or code can join and see group expenses.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Cloudflare Workers + D1 live sync server status & configuration sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RelaysSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val syncState by LocalSyncStore.state.collectAsState()
    val connectedCount by NostrRelayPool.connectedRelayCount.collectAsState()
    val currentUrl = syncState.prefs.syncServerUrl.ifBlank { com.ezfinance.app.data.sync.DEFAULT_CLOUDFLARE_SYNC_URL }
    var urlDraft by remember(currentUrl) { mutableStateOf(currentUrl) }
    var isTesting by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val onlineGroups = syncState.profiles.values.count { it.isLive }
    val queuedOps = syncState.opsByGroup.values.flatten().count { it.syncState == com.ezfinance.app.data.sync.OpSyncState.QUEUED.key }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = "Online sync", onClose = onDismiss)
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (connectedCount > 0) colors.success else colors.warning),
                        )
                        Text(
                            if (connectedCount > 0) "Connected" else "Waiting to connect",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        "$onlineGroups online group(s) · $queuedOps waiting to sync. Your expenses are always kept private.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            EZField(
                label = "Sync address (advanced)",
                value = urlDraft,
                onValueChange = { urlDraft = it; error = null; feedback = null },
                placeholder = com.ezfinance.app.data.sync.DEFAULT_CLOUDFLARE_SYNC_URL,
                modifier = Modifier.fillMaxWidth().testTag("sync_server_url_input"),
            )
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.destructive) }
            feedback?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.success) }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppleSecondaryButton(
                    text = "Save",
                    onClick = {
                        val cleaned = urlDraft.trim().trimEnd('/')
                        if (!NostrCrypto.isSafeSyncServerUrl(cleaned)) {
                            error = "Please enter a valid secure web link (https://)"
                        } else {
                            LocalSyncStore.updatePrefs { it.copy(syncServerUrl = cleaned) }
                            feedback = "Sync address saved"
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("sync_server_save_button"),
                )
                EZButton(
                    text = if (isTesting) "Checking…" else "Check & Sync",
                    enabled = !isTesting,
                    onClick = {
                        val target = urlDraft.trim().trimEnd('/')
                        if (!NostrCrypto.isSafeSyncServerUrl(target)) {
                            error = "Please enter a valid secure web link (https://)"
                            return@EZButton
                        }
                        scope.launch {
                            isTesting = true
                            error = null
                            feedback = null
                            val cloud = PlatformRuntime.backendOrNull()?.cloud
                            if (cloud == null) {
                                error = "Online sync is not available in EZfinance Open. Offline groups need no server."
                            } else {
                                cloud.checkSyncServer(target).fold(
                                    onSuccess = { ok ->
                                        if (ok) {
                                            LocalSyncStore.updatePrefs { it.copy(syncServerUrl = target) }
                                            NostrRelayPool.syncAllLiveGroups()
                                            feedback = "Connected! Syncing your online groups."
                                            android.widget.Toast.makeText(context, "Sync is ready", android.widget.Toast.LENGTH_SHORT).show()
                                        } else {
                                            error = "Could not connect right now. Check your internet and try again."
                                        }
                                    },
                                    onFailure = { err ->
                                        error = err.message ?: "Could not connect right now. Check your internet and try again."
                                    },
                                )
                            }
                            isTesting = false
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("sync_server_test_button"),
                )
            }
            TextButton(
                onClick = {
                    val def = com.ezfinance.app.data.sync.DEFAULT_CLOUDFLARE_SYNC_URL
                    urlDraft = def
                    LocalSyncStore.updatePrefs { it.copy(syncServerUrl = def) }
                    error = null
                    feedback = "Restored default sync address"
                },
            ) {
                Text("Use default address")
            }
        }
    }
}

/** Plain-language explanation sheet for EZfinance's zero-account sync stack. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HowSyncWorksSheet(onDismiss: () -> Unit) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = "How sync works", onClose = onDismiss)
            InfoBullet(Icons.Rounded.CheckCircle, "Works offline first", "Every expense works without internet. No email, password, or account needed.", colors.accent)
            InfoBullet(Icons.Rounded.Lock, "Private online sync", "Online groups lock your expenses on your phone before syncing them with others.", colors.success)
            InfoBullet(Icons.Rounded.Share, "Your Google Drive (optional)", "Back up or share bill photos straight to your own Google Drive whenever you want.", colors.chartSecondary)
            InfoBullet(Icons.Rounded.Star, "Easy backup files", "Save a password-protected backup file anytime for WhatsApp, USB, or a new phone.", colors.warning)
            Spacer(Modifier.height(4.dp))
            EZButton(text = "Got it", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun InfoBullet(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String, tint: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Local cryptographic identity modal (display name + npub + backup shortcut). */
@Composable
fun SharedIdentityDialog(
    onDismiss: () -> Unit,
    onOpenBackupSettings: () -> Unit,
) {
    val context = LocalContext.current
    val identity = remember { LocalSyncStore.identity() }
    var nameDraft by remember { mutableStateOf(identity.displayName) }
    val colors = LocalAppColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your device identity") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "EZfinance creates a silent signing key on your device so shared groups stay end-to-end encrypted without sign-ins.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                EZField(
                    label = "Display name",
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    placeholder = "Your name",
                    modifier = Modifier.fillMaxWidth().testTag("identity_name_input"),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        identity.npub.take(18) + "…" + identity.npub.takeLast(8),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { copyToClipboard(context, "Sync ID", identity.npub) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Copy public key", tint = colors.accent)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { onDismiss(); onOpenBackupSettings() }) {
                Text("Back up key")
            }
        },
        confirmButton = {
            EZButton(
                text = "Save",
                onClick = {
                    if (nameDraft.isNotBlank()) LocalSyncStore.updateDisplayName(nameDraft.trim())
                    onDismiss()
                },
            )
        },
    )
}

/**
 * Group Invite, Live Sync, Google Drive Receipt Folder & `.ezgroup` Share Sheet.
 * Replaces legacy server-only invite flow with zero-account E2EE controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInviteAndSyncSheet(
    groupId: String,
    groupName: String,
    emoji: String = "🍕",
    type: String = "Trip",
    currency: String = "INR",
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val syncState by LocalSyncStore.state.collectAsState()
    val profile = syncState.profiles[groupId]
    val status by NostrRelayPool.statusForGroup(groupId).collectAsState()
    var driveFolderDraft by remember(profile?.driveFolderUrl) { mutableStateOf(profile?.driveFolderUrl.orEmpty()) }
    var encryptReceipts by remember(profile?.encryptDriveReceipts) { mutableStateOf(profile?.encryptDriveReceipts ?: true) }
    var confirmRotate by remember { mutableStateOf(false) }

    var pendingSaveFileName by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val saveDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val stagedName = pendingSaveFileName
        pendingSaveFileName = null
        val bytes = consumePendingExportBytes(context, stagedName)
        if (uri != null && bytes != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            }.onSuccess {
                Toast.makeText(context, "Saved .ezgroup file", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Could not save file", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val pendingOpsCount = remember(syncState.opsByGroup, groupId) {
        syncState.opsByGroup[groupId].orEmpty().count { it.syncState == com.ezfinance.app.data.sync.OpSyncState.QUEUED.key }
    }

    val shareLink = remember(groupId, profile?.groupSecretHex, profile?.inviteCode) {
        NostrRelayPool.buildShareLink(groupId, groupName, emoji, type)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppleSheetHeader(title = "Invite & Sync", onClose = onDismiss)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(groupName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                SyncStatusBadge(status = status)
            }

            if (profile?.isLive == true && shareLink != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(scheme.surface)
                        .border(1.dp, scheme.outlineVariant, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Invite code", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    Text(
                        NostrCrypto.formatInviteCode(profile.inviteCode),
                        style = MaterialTheme.typography.headlineSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 3.sp,
                        color = colors.accentStrong,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppleSecondaryButton(
                            text = "Copy link",
                            onClick = { copyToClipboard(context, "Invite link", shareLink) },
                            modifier = Modifier.weight(1f).testTag("invite_copy_link"),
                        )
                        EZButton(
                            text = "Share",
                            onClick = {
                                sharePlainText(
                                    context,
                                    "Join $groupName on EZfinance",
                                    "Join $groupName on EZfinance to split expenses together!\nCode: ${NostrCrypto.formatInviteCode(profile.inviteCode)}\nLink: $shareLink",
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("invite_share_link"),
                        )
                    }
                    TextButton(
                        onClick = {
                            NostrRelayPool.resetInviteCode(groupId, groupName, emoji, type, currency)
                            Toast.makeText(context, "Invite code updated", Toast.LENGTH_SHORT).show()
                        },
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Reset invite code")
                    }
                }
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Auto-sync changes", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (profile.autoSync) "New expenses and settlements update automatically."
                                    else "Paused — updates wait on your phone until you tap Sync now.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = profile.autoSync,
                                onCheckedChange = { NostrRelayPool.setAutoSync(groupId, it) },
                                modifier = Modifier.testTag("group_autosync_switch"),
                            )
                        }
                        val syncError = (status as? com.ezfinance.app.data.sync.GroupSyncStatus.Error)?.message
                        if (!syncError.isNullOrBlank()) {
                            Text(
                                syncError,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.destructive,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.destructive.copy(alpha = 0.10f))
                                    .padding(10.dp),
                            )
                        }
                        if (pendingOpsCount > 0 || !profile.autoSync || !syncError.isNullOrBlank()) {
                            EZButton(
                                text = when {
                                    !syncError.isNullOrBlank() -> "Retry sync"
                                    pendingOpsCount > 0 -> "Sync now ($pendingOpsCount waiting)"
                                    else -> "Sync now"
                                },
                                onClick = {
                                    scope.launch {
                                        NostrRelayPool.syncAllLiveGroups()
                                        Toast.makeText(context, "Syncing updates…", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("group_sync_now_button"),
                            )
                        }
                    }
                }
            } else {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Offline only", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Turn on online sync so everyone in this group gets updates automatically — no account needed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        EZButton(
                            text = "Turn on online sync",
                            onClick = {
                                NostrRelayPool.enableLiveSync(groupId, groupName, emoji, type, currency)
                                scope.launch { com.ezfinance.app.data.repository.GroupsRepository().seedGroupToSync(groupId) }
                                Toast.makeText(context, "Online sync turned on", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth().testTag("group_enable_live_sync"),
                        )
                    }
                }
            }

            // Shared Google Drive receipts folder section (drive.file scoped).
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
                        Text("Shared receipts folder (Google Drive)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    EZField(
                        label = "Shared folder link",
                        value = driveFolderDraft,
                        onValueChange = { driveFolderDraft = it },
                        placeholder = "https://drive.google.com/drive/folders/...",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Encrypt bill photos", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("On = readable only inside EZfinance with group key", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                        Switch(checked = encryptReceipts, onCheckedChange = { encryptReceipts = it })
                    }
                    AppleSecondaryButton(
                        text = "Save folder settings",
                        onClick = {
                            val current = LocalSyncStore.profile(groupId) ?: com.ezfinance.app.data.sync.GroupSyncProfile(
                                groupId = groupId,
                                syncMode = GroupSyncMode.LOCAL.key,
                                groupSecretHex = NostrCrypto.randomSecretHex(),
                                channelTag = "",
                                inviteCode = NostrCrypto.generateInviteCode(),
                            )
                            val urlClean = driveFolderDraft.trim().ifBlank { null }
                            val folderId = urlClean?.substringAfter("/folders/")?.substringBefore("?")?.takeIf { it.isNotBlank() }
                            val nextMode = when {
                                current.isLive && folderId != null -> GroupSyncMode.NOSTR_DRIVE.key
                                current.isLive -> GroupSyncMode.NOSTR.key
                                else -> GroupSyncMode.LOCAL.key
                            }
                            LocalSyncStore.upsertProfile(
                                current.copy(
                                    syncMode = nextMode,
                                    driveFolderUrl = urlClean,
                                    driveFolderId = folderId,
                                    encryptDriveReceipts = encryptReceipts,
                                ),
                            )
                            Toast.makeText(context, "Drive settings saved", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Export .ezgroup delta package via Share sheet or SAF save-to-file.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppleSecondaryButton(
                    text = "Share .ezgroup",
                    onClick = {
                        scope.launch {
                            BackupManager.buildEzGroupPackage(groupId, groupName, emoji, type, currency)
                                .onSuccess { bytes ->
                                    shareFile(context, BackupManager.defaultGroupFileName(groupName), bytes, "Share $groupName (.ezgroup)")
                                }
                                .onFailure {
                                    Toast.makeText(context, it.message ?: "Export failed", Toast.LENGTH_SHORT).show()
                                }
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("invite_share_ezgroup"),
                )
                AppleSecondaryButton(
                    text = "Save file",
                    onClick = {
                        scope.launch {
                            BackupManager.buildEzGroupPackage(groupId, groupName, emoji, type, currency)
                                .onSuccess { bytes ->
                                    val defaultName = BackupManager.defaultGroupFileName(groupName)
                                    stagePendingExportBytes(context, defaultName, bytes)
                                        .onSuccess { staged ->
                                            pendingSaveFileName = staged
                                            saveDocumentLauncher.launch(defaultName)
                                        }
                                        .onFailure { err ->
                                            Toast.makeText(context, err.message ?: "Export failed", Toast.LENGTH_SHORT).show()
                                        }
                                }
                                .onFailure {
                                    Toast.makeText(context, it.message ?: "Export failed", Toast.LENGTH_SHORT).show()
                                }
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("invite_save_ezgroup"),
                )
            }
            if (profile?.isLive == true) {
                if (NostrRelayPool.canRotateGroupKey(groupId)) {
                    AppleSecondaryButton(
                        text = "Reset privacy lock",
                        onClick = { confirmRotate = true },
                        modifier = Modifier.fillMaxWidth().testTag("invite_rotate_key"),
                    )
                }
                TextButton(
                    onClick = {
                        scope.launch {
                            NostrRelayPool.deleteCloudCopy(groupId)
                                .onSuccess { Toast.makeText(context, "Online sync turned off (kept on phone)", Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, it.message ?: "Could not turn off online sync", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("group_disable_online_sync"),
                ) {
                    Text("Turn off online sync (keep on this phone)", color = colors.destructive)
                }
            }
        }
    }

    if (confirmRotate) {
        AlertDialog(
            onDismissRequest = { confirmRotate = false },
            title = { Text("Rotate group key?") },
            text = {
                Text("Generates a brand-new encryption key and invite code so removed members cannot decrypt future expenses. Share the new invite with remaining members.")
            },
            dismissButton = { TextButton(onClick = { confirmRotate = false }) { Text("Cancel") } },
            confirmButton = {
                EZButton(
                    text = "Rotate key",
                    onClick = {
                        confirmRotate = false
                        scope.launch {
                            NostrRelayPool.rotateGroupKey(groupId)
                                .onSuccess {
                                    Toast.makeText(context, "Group encryption key rotated", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.message ?: "Could not rotate the group key right now.",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                        }
                    },
                )
            },
        )
    }
}

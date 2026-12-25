package com.ezfinance.app.ui.feature.shared

import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.sync.BackupManager
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.data.sync.NostrCrypto
import com.ezfinance.app.data.sync.NostrRelayPool
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import kotlinx.coroutines.launch

/** Returns the placeholder member whose trimmed display name matches [myName] case-insensitively. */
fun findExactPlaceholderMatch(
    placeholders: List<GroupMemberRow>,
    myName: String,
): GroupMemberRow? {
    val norm = myName.trim()
    if (norm.isEmpty()) return null
    return placeholders.firstOrNull { it.displayName.trim().equals(norm, ignoreCase = true) }
}

/**
 * Full-screen **Join a group** page (NO dock, NO app header):
 * - Paste invite link (with clipboard paste button)
 * - Type the 6-character code
 * - Import `.ezgroup` file via SAF
 * Manual entry only (no camera QR scanner) so zero camera permissions are required.
 */
@Composable
fun JoinGroupScreen(
    onBack: () -> Unit,
    onJoined: (groupId: String, groupName: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    var linkDraft by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var codeDraft by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var feedback by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var pendingClaimGroupId by remember { mutableStateOf<String?>(null) }
    var pendingClaimGroupName by remember { mutableStateOf("") }
    var pendingPlaceholders by remember { mutableStateOf<List<GroupMemberRow>>(emptyList()) }
    var selectedPlaceholderId by remember { mutableStateOf<String?>(null) }
    val myDisplayName = remember { LocalSyncStore.identity().displayName.ifBlank { "You" } }

    suspend fun finishJoinOrShowClaim(groupId: String, groupName: String) {
        val loaded = GroupsRepository().load().getOrNull()?.firstOrNull { it.id == groupId }
        val placeholders = loaded?.members.orEmpty().filter { it.status == "placeholder" }
        if (placeholders.isNotEmpty()) {
            pendingClaimGroupId = groupId
            pendingClaimGroupName = groupName
            pendingPlaceholders = placeholders
            selectedPlaceholderId = findExactPlaceholderMatch(placeholders, myDisplayName)?.id
            isBusy = false
        } else {
            isBusy = false
            onJoined(groupId, groupName)
        }
    }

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
                    finishJoinOrShowClaim(gid, pkg.groupName)
                }
                .onFailure {
                    feedback = it.message ?: "Could not open .ezgroup file."
                    isBusy = false
                }
        }
    }

    fun readClip(): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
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
            IconButton(onClick = onBack, modifier = Modifier.testTag("join_group_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text(
                "Join a group",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }

        if (pendingClaimGroupId != null) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.pageMargin, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Who are you in \"$pendingClaimGroupName\"?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Claim an existing placeholder member to inherit their balance, or skip to join as someone new.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pendingPlaceholders.forEach { member ->
                            val isSelected = selectedPlaceholderId == member.id
                            val isExactMatch = member.displayName.trim().equals(myDisplayName.trim(), ignoreCase = true)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .applePressClickable { selectedPlaceholderId = member.id }
                                    .testTag("join_claim_member_${member.id}")
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) colors.accentSoft else scheme.surfaceVariant.copy(alpha = 0.4f))
                                    .border(
                                        1.dp,
                                        if (isSelected) colors.accent else scheme.outlineVariant.copy(alpha = 0.4f),
                                        RoundedCornerShape(12.dp),
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SharedAvatarCircle(name = member.displayName, sizeDp = 34)
                                Column(Modifier.weight(1f)) {
                                    Text(member.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    if (isExactMatch) {
                                        Text("Exact name match", style = MaterialTheme.typography.labelSmall, color = colors.accentStrong)
                                    }
                                }
                                if (isSelected) {
                                    Icon(SharedIcons.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                EZButton(
                    text = if (isBusy) "Claiming…" else "Claim selected name",
                    enabled = !isBusy && selectedPlaceholderId != null,
                    onClick = {
                        val gid = pendingClaimGroupId ?: return@EZButton
                        val memberId = selectedPlaceholderId ?: return@EZButton
                        val member = pendingPlaceholders.firstOrNull { it.id == memberId } ?: return@EZButton
                        isBusy = true
                        scope.launch {
                            GroupsRepository().claimPlaceholder(
                                groupId = gid,
                                groupMemberId = memberId,
                                rawClaimToken = null,
                                displayName = member.displayName,
                            ).onSuccess {
                                isBusy = false
                                onJoined(gid, pendingClaimGroupName)
                            }.onFailure { err ->
                                isBusy = false
                                feedback = err.message ?: "Could not claim member"
                                Toast.makeText(context, feedback, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("join_claim_confirm_button"),
                )
                AppleSecondaryButton(
                    text = "Skip & join as new",
                    onClick = {
                        val gid = pendingClaimGroupId ?: return@AppleSecondaryButton
                        onJoined(gid, pendingClaimGroupName)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("join_claim_skip_button"),
                )
            }
            return@Column
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.pageMargin, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Paste an invite link, enter the 8-character code, or import an .ezgroup file from a friend.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )

            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Paste the invite link", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EZField(
                            label = "Invite link",
                            value = linkDraft,
                            onValueChange = { linkDraft = it; feedback = null },
                            placeholder = "Paste invite link",
                            modifier = Modifier.weight(1f).testTag("join_screen_link_input"),
                        )
                        IconButton(
                            onClick = {
                                val pasted = readClip()
                                if (pasted.isNotBlank()) {
                                    linkDraft = pasted.trim()
                                    feedback = null
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("join_screen_paste_button"),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Paste invite link", tint = colors.accent)
                        }
                    }

                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(Modifier.weight(1f))
                        Text("or", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        HorizontalDivider(Modifier.weight(1f))
                    }

                    Text("Enter the 8-character code", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    EZField(
                        label = "Invite code",
                        value = codeDraft,
                        onValueChange = { codeDraft = NostrCrypto.normalizeInviteCode(it); feedback = null },
                        placeholder = "UHUZ BVN4",
                        modifier = Modifier.fillMaxWidth().testTag("join_screen_code_input"),
                    )
                }
            }

            feedback?.let {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.destructive.copy(alpha = 0.12f))
                        .border(0.75.dp, colors.destructive.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.destructive)
                }
            }

            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Have an offline group file?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Import a shared .ezgroup snapshot sent via WhatsApp, email, or files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    AppleSecondaryButton(
                        text = "Import .ezgroup file",
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth().testTag("join_screen_import_button"),
                    )
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.success, modifier = Modifier.size(16.dp))
                Text(
                    "Only people with this link or code can join and read group expenses.",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                )
            }

            Spacer(Modifier.height(4.dp))
        }

        // Sticky bottom CTA
        Box(
            Modifier
                .fillMaxWidth()
                .background(scheme.background)
                .padding(horizontal = spacing.pageMargin, vertical = 14.dp),
        ) {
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
                                        finishJoinOrShowClaim(res.profile.groupId, res.name)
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
                                        finishJoinOrShowClaim(res.profile.groupId, res.name)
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
                                finishJoinOrShowClaim(res.profile.groupId, res.name)
                            }
                            is NostrRelayPool.JoinResult.Failed -> {
                                feedback = res.reason
                                isBusy = false
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("join_screen_submit_button"),
            )
        }
    }
}

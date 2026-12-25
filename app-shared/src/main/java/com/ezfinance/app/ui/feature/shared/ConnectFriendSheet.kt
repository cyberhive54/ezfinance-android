package com.ezfinance.app.ui.feature.shared

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.FriendLinkResult
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

/**
 * Links an existing offline friend online later:
 * - Enter their **8-character code or share link** to join their encrypted 1-on-1 ledger, OR
 * - Tap **Create code to share** to enable live sync for this friend and mint a real 8-character code.
 * Lets the user choose whether to share all past 1-on-1 entries or only new entries going forward.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectFriendSheet(
    contactId: String,
    friendName: String,
    defaultCurrency: String = "INR",
    hasPastDirectEntries: Boolean,
    sharedGroupCount: Int,
    onDismiss: () -> Unit,
    onConnected: (message: String) -> Unit,
    onCreatedOnlineCode: (groupId: String, code: String) -> Unit = { _, _ -> },
    onOpenJoinGroup: () -> Unit = {},
    onOpenOtherFriend: (otherContactId: String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    var codeOrLink by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var shareAllPast by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var isCreatingCode by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showGroupRedirect by remember { mutableStateOf(false) }
    var duplicateFriend by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun readClip(): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = "Connect $friendName online",
                subtitle = "Enter their 8-character code or link, or turn on online sync and share your code with them.",
                onClose = onDismiss,
            )

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EZField(
                    label = "Friend code or invite link",
                    value = codeOrLink,
                    onValueChange = {
                        codeOrLink = it
                        errorMessage = null
                        showGroupRedirect = false
                        duplicateFriend = null
                    },
                    placeholder = "e.g. UHUZ-BVN4 or share link",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("connect_friend_code_input"),
                )
                IconButton(
                    onClick = {
                        val pasted = readClip()
                        if (pasted.isNotBlank()) {
                            codeOrLink = pasted.trim()
                            errorMessage = null
                            showGroupRedirect = false
                            duplicateFriend = null
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("connect_friend_paste_button"),
                ) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "Paste friend code",
                        tint = colors.accent,
                    )
                }
            }

            // Old history sharing policy
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Past 1-on-1 entries",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.surfaceVariant.copy(alpha = 0.6f))
                        .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        false to "New entries only",
                        true to "All past entries",
                    ).forEach { (isAll, label) ->
                        val selected = shareAllPast == isAll
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) colors.success else Color.Transparent)
                                .clickable { shareAllPast = isAll }
                                .testTag(if (isAll) "connect_history_all" else "connect_history_new")
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Text(
                    if (hasPastDirectEntries) {
                        if (shareAllPast) {
                            "Existing 1-on-1 entries with $friendName will sync encrypted right away."
                        } else {
                            "Existing 1-on-1 entries stay private on this device. Only new entries will sync."
                        }
                    } else {
                        "Choose whether past entries should sync when both phones connect."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            if (sharedGroupCount > 0) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentSoft)
                        .padding(12.dp),
                ) {
                    Text(
                        "$friendName is already in $sharedGroupCount shared ${if (sharedGroupCount == 1) "group" else "groups"}. All group expenses and balances stay safely linked.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurface,
                    )
                }
            }

            if (showGroupRedirect) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.warning.copy(alpha = 0.12f))
                        .border(0.75.dp, colors.warning.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "That looks like a group invite link.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.warning,
                    )
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenJoinGroup()
                        },
                        modifier = Modifier.testTag("connect_friend_open_join_group"),
                    ) {
                        Text("Open Join group instead", fontWeight = FontWeight.Bold)
                    }
                }
            }

            duplicateFriend?.let { (otherId, otherName) ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.warning.copy(alpha = 0.12f))
                        .border(0.75.dp, colors.warning.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "This code is already linked to $otherName.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.warning,
                    )
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenOtherFriend(otherId)
                        },
                    ) {
                        Text("Open $otherName", fontWeight = FontWeight.Bold)
                    }
                }
            }

            errorMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.destructive)
            }

            EZButton(
                text = if (isBusy) "Connecting…" else "Join with code or link",
                enabled = !isBusy && !isCreatingCode,
                onClick = {
                    if (isBusy || isCreatingCode) return@EZButton
                    val clean = codeOrLink.trim()
                    if (clean.length < 6) {
                        errorMessage = "Enter your friend's 8-character code or invite link."
                        return@EZButton
                    }
                    isBusy = true
                    errorMessage = null
                    showGroupRedirect = false
                    duplicateFriend = null
                    scope.launch {
                        val result = ContactsRepository().connectOnlineFriend(
                            contactId = contactId,
                            rawCodeOrLink = clean,
                            shareAllPast = shareAllPast,
                            friendName = friendName,
                            defaultCurrency = defaultCurrency,
                        )
                        isBusy = false
                        when (result) {
                            is FriendLinkResult.Connected -> {
                                onConnected("$friendName is now synced online")
                            }
                            is FriendLinkResult.PendingInvite -> {
                                onConnected("Friend invite saved (${result.code})")
                            }
                            is FriendLinkResult.LooksLikeGroupInvite -> {
                                showGroupRedirect = true
                            }
                            is FriendLinkResult.AlreadyLinkedToOther -> {
                                duplicateFriend = result.otherContactId to result.otherName
                            }
                            is FriendLinkResult.Error -> {
                                errorMessage = result.message
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("connect_friend_submit_button"),
            )

            // Alternate option: generate a real 8-character code to share with the friend
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.accentSoft)
                    .border(0.75.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable(enabled = !isBusy && !isCreatingCode) {
                        scope.launch {
                            isCreatingCode = true
                            errorMessage = null
                            ContactsRepository()
                                .enableFriendOnlineSync(
                                    contactId = contactId,
                                    friendName = friendName,
                                    defaultCurrency = defaultCurrency,
                                    shareAllPast = shareAllPast,
                                )
                                .fold(
                                    onSuccess = { (groupId, code) ->
                                        isCreatingCode = false
                                        onCreatedOnlineCode(groupId, code)
                                    },
                                    onFailure = { err ->
                                        isCreatingCode = false
                                        errorMessage = err.message ?: "Could not turn on online sync right now."
                                    },
                                )
                        }
                    }
                    .testTag("connect_friend_create_code_button"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (isCreatingCode) "Creating online code…" else "Turn on sync & share my code",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.accentStrong,
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

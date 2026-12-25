package com.ezfinance.app.ui.feature.shared

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.model.ContactInput
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.local.AttachmentStorageService
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.FriendLinkResult
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch

/**
 * Full-screen **Add a friend** page (manual form + invite code ONLY; no QR scan, contact picker,
 * or pending-invites list per decisions doc).
 * Also shares [FriendFormFields] and [EditFriendSheet] so editing a friend reuses the exact form
 * relabeled "Edit friend" and prefilled.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFriendScreen(
    onBack: () -> Unit,
    onAdded: (contactId: String) -> Unit = { onBack() },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val fmt = LocalFormatPreferences.current

    var name by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var phone by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var upiId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var email by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var notes by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var avatarKey by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var photoUrl by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var showJoinOnlineSheet by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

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
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("add_friend_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text(
                "Add a friend",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                Modifier
                    .applePressClickable(pressedScale = 0.95f) { showJoinOnlineSheet = true }
                    .testTag("add_friend_join_online_chip")
                    .clip(Capsule())
                    .background(colors.accentSoft)
                    .border(0.75.dp, colors.accent.copy(alpha = 0.35f), Capsule())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(SharedIcons.Link, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(14.dp))
                Text(
                    "Invite code",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentStrong,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.pageMargin, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FriendFormFields(
                subtitle = "Keep track of bills and 1-on-1 entries right away. You can connect them online with an invite code anytime.",
                name = name,
                onNameChange = { name = it; error = null },
                phone = phone,
                onPhoneChange = { phone = it },
                email = email,
                onEmailChange = { email = it },
                upiId = upiId,
                onUpiIdChange = { upiId = it },
                notes = notes,
                onNotesChange = { notes = it },
                avatarKey = avatarKey,
                onAvatarKeyChange = { avatarKey = it },
                photoUrl = photoUrl,
                onPhotoUrlChange = { photoUrl = it },
            )

            error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.destructive)
            }
            Spacer(Modifier.height(4.dp))
        }

        Box(
            Modifier
                .fillMaxWidth()
                .background(scheme.background)
                .padding(horizontal = spacing.pageMargin, vertical = 14.dp),
        ) {
            EZButton(
                text = if (isBusy) "Saving…" else "Save friend",
                enabled = !isBusy,
                onClick = {
                    if (isBusy) return@EZButton
                    val cleanName = name.trim()
                    if (cleanName.isBlank()) {
                        error = "Enter your friend's name"
                        return@EZButton
                    }
                    isBusy = true
                    error = null
                    scope.launch {
                        val input = ContactInput(
                            name = cleanName,
                            phone = phone.trim().takeIf { it.isNotBlank() },
                            upiId = upiId.trim().takeIf { it.isNotBlank() },
                            email = email.trim().takeIf { it.isNotBlank() },
                            notes = notes.trim().takeIf { it.isNotBlank() },
                            photoUrl = photoUrl?.takeIf { it.isNotBlank() },
                            avatarKey = avatarKey?.takeIf { it.isNotBlank() },
                        )
                        ContactsRepository().create(input).fold(
                            onSuccess = { created ->
                                Toast.makeText(context, "Added $cleanName", Toast.LENGTH_SHORT).show()
                                isBusy = false
                                onAdded(created.contact.id)
                            },
                            onFailure = { err ->
                                error = err.message ?: "Could not save friend"
                                isBusy = false
                            },
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_friend_save_button"),
            )
        }
    }

    if (showJoinOnlineSheet) {
        JoinOnlineFriendSheet(
            initialName = name.trim(),
            defaultCurrency = fmt.defaultCurrency.uppercase().ifBlank { "INR" },
            readClipboard = ::readClip,
            onDismiss = { showJoinOnlineSheet = false },
            onConnected = { contactId, friendName ->
                showJoinOnlineSheet = false
                Toast.makeText(context, "Connected with $friendName", Toast.LENGTH_SHORT).show()
                onAdded(contactId)
            },
        )
    }
}

/**
 * Reusable form fields shared by **Add a friend** and **Edit friend**:
 * Name, Phone, Email, UPI ID, Photo (optional), Avatar (picker modal), Notes.
 */
@Composable
fun FriendFormFields(
    subtitle: String?,
    name: String,
    onNameChange: (String) -> Unit,
    phone: String,
    onPhoneChange: (String) -> Unit,
    email: String,
    onEmailChange: (String) -> Unit,
    upiId: String,
    onUpiIdChange: (String) -> Unit,
    notes: String,
    onNotesChange: (String) -> Unit,
    avatarKey: String?,
    onAvatarKeyChange: (String?) -> Unit,
    photoUrl: String?,
    onPhotoUrlChange: (String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var showAvatarPicker by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                AttachmentStorageService.saveLocalPickerUri(context, uri, prefix = "friend_photo")
                    .onSuccess { saved ->
                        onPhotoUrlChange(saved.localPath)
                        Toast.makeText(context, "Photo updated", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(context, err.message ?: "Could not load photo", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }

    AppleGroupedCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SharedAvatarCircle(
                    name = name.ifBlank { "?" },
                    sizeDp = 56,
                    avatarKey = avatarKey,
                    photoUrl = photoUrl,
                    modifier = Modifier
                        .clickable { showAvatarPicker = true }
                        .testTag("friend_avatar_preview"),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { showAvatarPicker = true },
                            modifier = Modifier.testTag("friend_pick_avatar_button"),
                        ) {
                            Text("Choose avatar", color = colors.success, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.testTag("friend_pick_photo_button"),
                        ) {
                            Text(if (photoUrl.isNullOrBlank()) "Add photo" else "Change photo", color = colors.accent)
                        }
                    }
                    if (!photoUrl.isNullOrBlank()) {
                        TextButton(onClick = { onPhotoUrlChange(null) }) {
                            Text("Remove photo", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            if (!subtitle.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.success, modifier = Modifier.size(16.dp))
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }

            EZField(
                label = "Name",
                value = name,
                onValueChange = onNameChange,
                placeholder = "e.g. Rohan Sharma",
                modifier = Modifier.fillMaxWidth().testTag("add_friend_name_input"),
            )
            EZField(
                label = "Phone (optional)",
                value = phone,
                onValueChange = onPhoneChange,
                placeholder = "+91 98765 43210",
                modifier = Modifier.fillMaxWidth().testTag("add_friend_phone_input"),
            )
            EZField(
                label = "Email (optional)",
                value = email,
                onValueChange = onEmailChange,
                placeholder = "rohan@example.com",
                modifier = Modifier.fillMaxWidth().testTag("add_friend_email_input"),
            )
            EZField(
                label = "UPI ID (optional)",
                value = upiId,
                onValueChange = onUpiIdChange,
                placeholder = "rohan@upi",
                modifier = Modifier.fillMaxWidth().testTag("add_friend_upi_input"),
            )
            EZField(
                label = "Notes (optional)",
                value = notes,
                onValueChange = onNotesChange,
                placeholder = "Flatmate, college friend, etc.",
                modifier = Modifier.fillMaxWidth().testTag("add_friend_note_input"),
            )
        }
    }

    if (showAvatarPicker) {
        FriendAvatarPickerModal(
            selectedKey = avatarKey,
            onPick = { key ->
                onAvatarKeyChange(key)
                showAvatarPicker = false
            },
            onDismiss = { showAvatarPicker = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FriendAvatarPickerModal(
    selectedKey: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose avatar", fontWeight = FontWeight.Bold) },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FRIEND_AVATAR_PRESETS.forEach { (key, emoji) ->
                    val selected = selectedKey == key
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (selected) colors.success.copy(alpha = 0.2f) else scheme.surfaceVariant)
                            .border(
                                width = if (selected) 2.dp else 0.dp,
                                color = if (selected) colors.success else androidx.compose.ui.graphics.Color.Transparent,
                                shape = CircleShape,
                            )
                            .clickable { onPick(key) }
                            .testTag("avatar_option_$key"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(emoji, fontSize = 24.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
        dismissButton = {
            TextButton(onClick = { onPick(null) }) { Text("Use initial") }
        },
    )
}

/**
 * Reuses the exact Add Friend form relabeled "Edit friend" and prefilled.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditFriendSheet(
    contact: ContactRow,
    onDismiss: () -> Unit,
    onSave: (ContactInput) -> Unit,
) {
    var name by remember(contact.id) { mutableStateOf(contact.name) }
    var phone by remember(contact.id) { mutableStateOf(contact.phone.orEmpty()) }
    var email by remember(contact.id) { mutableStateOf(contact.email.orEmpty()) }
    var upiId by remember(contact.id) { mutableStateOf(contact.upiId.orEmpty()) }
    var notes by remember(contact.id) { mutableStateOf(contact.notes.orEmpty()) }
    var avatarKey by remember(contact.id) { mutableStateOf(contact.avatarKey) }
    var photoUrl by remember(contact.id) { mutableStateOf(contact.photoUrl) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = "Edit friend", onClose = onDismiss)
            FriendFormFields(
                subtitle = null,
                name = name,
                onNameChange = { name = it },
                phone = phone,
                onPhoneChange = { phone = it },
                email = email,
                onEmailChange = { email = it },
                upiId = upiId,
                onUpiIdChange = { upiId = it },
                notes = notes,
                onNotesChange = { notes = it },
                avatarKey = avatarKey,
                onAvatarKeyChange = { avatarKey = it },
                photoUrl = photoUrl,
                onPhotoUrlChange = { photoUrl = it },
            )
            EZButton(
                text = "Save changes",
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        ContactInput(
                            name = name.trim(),
                            type = contact.type,
                            phone = phone.trim().takeIf { it.isNotBlank() },
                            email = email.trim().takeIf { it.isNotBlank() },
                            address = contact.address,
                            notes = notes.trim().takeIf { it.isNotBlank() },
                            photoUrl = photoUrl?.takeIf { it.isNotBlank() },
                            upiId = upiId.trim().takeIf { it.isNotBlank() },
                            avatarKey = avatarKey?.takeIf { it.isNotBlank() },
                        ),
                    )
                },
                modifier = Modifier.fillMaxWidth().testTag("edit_friend_save_button"),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JoinOnlineFriendSheet(
    initialName: String,
    defaultCurrency: String,
    readClipboard: () -> String,
    onDismiss: () -> Unit,
    onConnected: (contactId: String, friendName: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current

    var friendName by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initialName) }
    var codeOrLink by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var createdContactId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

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
                title = "Connect with invite code",
                subtitle = "Enter the 8-character code or invite link your friend shared with you.",
                onClose = onDismiss,
            )
            EZField(
                label = "Friend's name",
                value = friendName,
                onValueChange = { friendName = it; error = null },
                placeholder = "e.g. Rohan Sharma",
                modifier = Modifier.fillMaxWidth().testTag("add_friend_online_name_input"),
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EZField(
                    label = "Code or invite link",
                    value = codeOrLink,
                    onValueChange = { codeOrLink = it; error = null },
                    placeholder = "e.g. UHUZ-BVN4 or share link",
                    modifier = Modifier.weight(1f).testTag("add_friend_code_input"),
                )
                IconButton(
                    onClick = {
                        val pasted = readClipboard()
                        if (pasted.isNotBlank()) {
                            codeOrLink = pasted.trim()
                            error = null
                        }
                    },
                    modifier = Modifier.size(48.dp).testTag("add_friend_paste_button"),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Paste code or link", tint = colors.accent)
                }
            }
            error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.destructive)
            }
            EZButton(
                text = if (isBusy) "Connecting…" else "Connect friend",
                enabled = !isBusy,
                onClick = {
                    if (isBusy) return@EZButton
                    val cleanName = friendName.trim()
                    val cleanCode = codeOrLink.trim()
                    if (cleanName.isBlank()) {
                        error = "Enter your friend's name"
                        return@EZButton
                    }
                    if (cleanCode.length < 6) {
                        error = "Enter your friend's 8-character code or invite link"
                        return@EZButton
                    }
                    isBusy = true
                    error = null
                    scope.launch {
                        val repo = ContactsRepository()
                        val contactId = createdContactId ?: repo.create(ContactInput(name = cleanName)).getOrElse { err ->
                            isBusy = false
                            error = err.message ?: "Could not save friend"
                            return@launch
                        }.contact.id.also { createdContactId = it }

                        when (
                            val res = repo.connectOnlineFriend(
                                contactId = contactId,
                                rawCodeOrLink = cleanCode,
                                shareAllPast = true,
                                friendName = cleanName,
                                defaultCurrency = defaultCurrency,
                            )
                        ) {
                            is FriendLinkResult.Connected -> {
                                isBusy = false
                                onConnected(contactId, cleanName)
                            }
                            is FriendLinkResult.PendingInvite -> {
                                isBusy = false
                                onConnected(contactId, cleanName)
                            }
                            is FriendLinkResult.LooksLikeGroupInvite -> {
                                isBusy = false
                                error = "That looks like a group link. Use Join group instead."
                            }
                            is FriendLinkResult.AlreadyLinkedToOther -> {
                                isBusy = false
                                error = "This code is already linked to ${res.otherName}."
                            }
                            is FriendLinkResult.Error -> {
                                isBusy = false
                                error = res.message
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("add_friend_online_submit_button"),
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

package com.ezfinance.app.ui.feature.shared

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.sync.NostrRelayPool
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch

/**
 * "Add a bill to…" bottom sheet (matching HTML prototype SH1 / sheet-bill-to.html).
 * Opens directly from the Ledger quick action "Add expense".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillToSheet(
    groups: List<GroupSummary>,
    onDismiss: () -> Unit,
    onPickGroup: (groupId: String) -> Unit,
    onCreateGroup: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = "Add a bill to…", onClose = onDismiss)
            Text(
                "Pick where this expense belongs.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            if (groups.isNotEmpty()) {
                AppleGroupedCard {
                    Column {
                        groups.forEachIndexed { idx, g ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .applePressClickable {
                                        onDismiss()
                                        onPickGroup(g.id)
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colors.accentSoft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(g.icon?.takeIf { it.isNotBlank() } ?: "👥", fontSize = 19.sp)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(g.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${g.members.size.coerceAtLeast(1)} members · ${g.currency}", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                }
                                Icon(SharedIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                            if (idx < groups.lastIndex) AppleHairlineDivider()
                        }
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .applePressClickable {
                        onDismiss()
                        onCreateGroup()
                    }
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.accentSoft)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(colors.accent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(SharedIcons.FolderPlus, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Create a new group", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.accentStrong)
                    Text("Trip, flat, friend split, or anything else", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
                Icon(SharedIcons.ChevronRight, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Quick "Add friend" sheet opened directly from the Ledger quick action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddFriendSheet(
    onDismiss: () -> Unit,
    onAdded: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    var name by remember { mutableStateOf("") }
    var phoneOrUpi by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = "Add friend", onClose = onDismiss)
            EZField(
                label = "Name",
                value = name,
                onValueChange = { name = it; error = null },
                placeholder = "e.g. Rahul",
                modifier = Modifier.fillMaxWidth().testTag("add_friend_name_input"),
            )
            EZField(
                label = "Phone or UPI ID (optional)",
                value = phoneOrUpi,
                onValueChange = { phoneOrUpi = it },
                placeholder = "+91 98… or name@upi",
                modifier = Modifier.fillMaxWidth().testTag("add_friend_contact_input"),
            )
            error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.destructive)
            }
            Spacer(Modifier.height(2.dp))
            EZButton(
                text = if (isBusy) "Saving…" else "Save friend",
                enabled = !isBusy && name.trim().isNotBlank(),
                onClick = {
                    val cleanName = name.trim()
                    val extra = phoneOrUpi.trim()
                    val isUpi = extra.contains("@")
                    scope.launch {
                        isBusy = true
                        ContactsRepository().create(
                            ContactInput(
                                name = cleanName,
                                phone = if (!isUpi && extra.isNotBlank()) extra else null,
                                upiId = if (isUpi) extra else null,
                            ),
                        ).onSuccess {
                            Toast.makeText(context, "Added $cleanName", Toast.LENGTH_SHORT).show()
                            isBusy = false
                            onAdded()
                        }.onFailure {
                            error = it.message ?: "Could not add friend"
                            isBusy = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("add_friend_submit_button"),
            )
        }
    }
}

/**
 * Multi-group settle picker sheet: when a friend has pending balances in 2+ groups,
 * lets the user choose which specific group balance to settle (scoped strictly per-group).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickGroupToSettleSheet(
    personName: String,
    options: List<SettleCardItem>,
    onDismiss: () -> Unit,
    onPick: (SettleCardItem) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = "Settle with $personName", onClose = onDismiss)
            Text(
                "Pick which group balance to settle. Amounts stay scoped to that group so every ledger stays accurate.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            AppleGroupedCard {
                Column {
                    options.forEachIndexed { idx, item ->
                        val accent = if (item.theyOweYou) colors.success else colors.warning
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .applePressClickable { onPick(item) }
                                .testTag("pick_settle_group_${item.groupId}")
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SharedAvatarCircle(name = item.groupName, sizeDp = 40)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.groupName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    if (item.theyOweYou) "Owes you" else "You owe",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                sharedMoney(item.currency, item.amount),
                                style = MaterialTheme.typography.titleSmall.merge(com.ezfinance.app.ui.common.AppleTnumStyle),
                                fontWeight = FontWeight.Bold,
                                color = accent,
                            )
                            Icon(SharedIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                        if (idx < options.lastIndex) AppleHairlineDivider(startInset = 52.dp)
                    }
                }
            }
        }
    }
}


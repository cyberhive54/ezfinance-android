package com.ezfinance.app.ui.feature.groups

import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.ContactSummary
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupMemberInput
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.feature.shared.CheckboxSquare
import com.ezfinance.app.ui.feature.shared.SharedAvatarCircle
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

/**
 * Reusable **"Add to <Group>"** bottom sheet matching Screenshot_2026_1220_011212_ce65b6e6.jpg:
 * - Search bar (`Search your people`).
 * - Top row: `Add someone new` (`Saved to your people for next time`).
 * - Contacts list showing `Already in this group` (checked & locked) or `Guest · not on EZfinance yet`.
 * - Sticky bottom button (`Select people` / `Add N people`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToGroupSheet(
    groupId: String,
    groupName: String,
    existingMemberNames: Set<String>,
    onDismiss: () -> Unit,
    onAddSomeoneNew: () -> Unit,
    onMembersAdded: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    var contacts by remember { mutableStateOf<List<ContactSummary>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    val pickedIds = remember { mutableStateListOf<String>() }
    var isBusy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        ContactsRepository().load().onSuccess { contacts = it.contacts }
    }

    val existingNormalized = remember(existingMemberNames) {
        existingMemberNames.map { it.trim().lowercase() }.toSet()
    }
    val filtered = remember(contacts, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) contacts else contacts.filter { it.contact.name.lowercase().contains(q) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = "Add to $groupName", onClose = onDismiss)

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
                    if (search.isEmpty()) {
                        Text("Search your people", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant.copy(alpha = 0.7f))
                    }
                    BasicTextField(
                        value = search,
                        onValueChange = { search = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.fillMaxWidth().testTag("add_to_group_search"),
                    )
                }
                if (search.isNotEmpty()) {
                    IconButton(onClick = { search = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // "Add someone new" row
            Row(
                Modifier
                    .fillMaxWidth()
                    .applePressClickable {
                        onDismiss()
                        onAddSomeoneNew()
                    }
                    .testTag("add_to_group_someone_new")
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.success.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(SharedIcons.PersonPlus, contentDescription = null, tint = colors.success, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Add someone new", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                    Text("Saved to your people for next time", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
            }

            AppleHairlineDivider()

            LazyColumn(
                Modifier.fillMaxWidth().height(280.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            if (search.isBlank()) "No saved people yet. Tap \"Add someone new\" above."
                            else "No matches for \"$search\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 20.dp),
                        )
                    }
                } else {
                    itemsIndexed(filtered, key = { _, cs -> cs.contact.id }) { idx, cs ->
                        val name = cs.contact.name
                        val alreadyIn = name.trim().lowercase() in existingNormalized
                        val selected = alreadyIn || cs.contact.id in pickedIds
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !alreadyIn) {
                                    if (cs.contact.id in pickedIds) pickedIds.remove(cs.contact.id)
                                    else pickedIds.add(cs.contact.id)
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SharedAvatarCircle(name = name, sizeDp = 40)
                            Column(Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                                Text(
                                    if (alreadyIn) "Already in this group" else "Guest · not on EZfinance yet",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            CheckboxSquare(checked = selected, enabled = !alreadyIn)
                        }
                        if (idx < filtered.lastIndex) AppleHairlineDivider(startInset = 52.dp)
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            val btnEnabled = pickedIds.isNotEmpty() && !isBusy
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .applePressClickable(enabled = btnEnabled, pressedScale = 0.97f) {
                        if (isBusy || pickedIds.isEmpty()) return@applePressClickable
                        isBusy = true
                        val repo = GroupsRepository()
                        val toAdd = contacts.filter { it.contact.id in pickedIds }
                        scope.launch {
                            var successCount = 0
                            val failedNames = mutableListOf<String>()
                            var firstError: String? = null
                            toAdd.forEach { cs ->
                                repo.addMember(
                                    groupId,
                                    GroupMemberInput(displayName = cs.contact.name, localContactId = cs.contact.id),
                                ).onSuccess {
                                    successCount += 1
                                }.onFailure { err ->
                                    failedNames += cs.contact.name
                                    if (firstError == null) firstError = err.message
                                }
                            }
                            isBusy = false
                            when {
                                successCount == 0 -> {
                                    Toast.makeText(
                                        context,
                                        firstError ?: "Could not add selected people",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                failedNames.isNotEmpty() -> {
                                    Toast.makeText(
                                        context,
                                        "Added $successCount, ${failedNames.size} failed",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    onMembersAdded()
                                }
                                else -> {
                                    Toast.makeText(
                                        context,
                                        if (successCount == 1) "Added ${toAdd.first().contact.name}" else "Added $successCount people",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    onMembersAdded()
                                }
                            }
                        }
                    }
                    .testTag("add_to_group_confirm_button")
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (btnEnabled) colors.success else scheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = when {
                        isBusy -> "Adding…"
                        pickedIds.isEmpty() -> "Select people"
                        pickedIds.size == 1 -> "Add 1 person"
                        else -> "Add ${pickedIds.size} people"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (btnEnabled) Color.White else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

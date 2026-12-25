package com.ezfinance.app.ui.feature.groups

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupMemberInput
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.PayerContribution
import com.ezfinance.app.domain.SplitMode
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.theme.LocalAppColors
import java.math.BigDecimal
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddGroupMemberSheet(
    isBusy: Boolean,
    onAdd: (GroupMemberInput) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var contacts by remember { mutableStateOf<List<ContactRow>>(emptyList()) }
    var onlineMode by remember { mutableStateOf(false) }
    var customName by remember { mutableStateOf("") }
    var invitedEmail by remember { mutableStateOf("") }
    var friendCode by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        contacts = runCatching { ContactsRepository().load().getOrThrow().contacts.map { it.contact } }.getOrDefault(emptyList())
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(
                title = "Add someone new",
                subtitle = "Offline placeholder or online friend code / link",
                onClose = onDismiss,
            )
            if (contacts.isNotEmpty()) {
                Text("Quick add from People", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                contacts.take(6).forEach { c ->
                    AppleGroupedCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                val sub = c.upiId ?: c.phone ?: c.email
                                sub?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant) }
                            }
                            TextButton(
                                onClick = {
                                    onAdd(GroupMemberInput(displayName = c.name, localContactId = c.id, invitedEmail = c.email))
                                },
                                enabled = !isBusy,
                            ) { Text("Add") }
                        }
                    }
                }
            }
            AppleGroupedCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EZPillRow(
                        options = listOf(false, true),
                        selected = onlineMode,
                        onSelect = { onlineMode = it },
                        label = { if (it) "Friend code / link" else "Offline guest" },
                    )
                    EZField("Name", customName, { customName = it }, placeholder = "Sam")
                    if (!onlineMode) {
                        EZField("Email (optional)", invitedEmail, { invitedEmail = it }, placeholder = "sam@example.com")
                        EZButton(
                            text = if (isBusy) "Adding…" else "Add person",
                            onClick = {
                                onAdd(GroupMemberInput(displayName = customName.trim(), invitedEmail = invitedEmail.ifBlank { null }))
                            },
                            enabled = !isBusy && customName.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        EZField("Friend code or invite link", friendCode, { friendCode = it }, placeholder = "UHUZBVN4 or invite link")
                        Text(
                            "Links this person automatically once they accept or join.",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                        EZButton(
                            text = if (isBusy) "Adding…" else "Add & link person",
                            onClick = {
                                val cleaned = friendCode.trim()
                                onAdd(
                                    GroupMemberInput(
                                        displayName = customName.trim(),
                                        userId = cleaned.takeIf { it.length >= 6 },
                                    ),
                                )
                            },
                            enabled = !isBusy && customName.isNotBlank() && friendCode.trim().length >= 4,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            AppleSecondaryButton("Close", onClick = onDismiss)
            Spacer(Modifier.height(12.dp))
        }
    }
}


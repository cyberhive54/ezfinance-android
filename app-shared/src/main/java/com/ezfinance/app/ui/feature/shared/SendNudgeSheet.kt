package com.ezfinance.app.ui.feature.shared

import android.content.Intent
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.ezfinance.app.data.model.NudgeType
import com.ezfinance.app.data.model.SettleNudgeTone
import com.ezfinance.app.data.model.SharedNudgeRow
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.data.repository.SharedHubV8Repository
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.domain.SharedHubLogic
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import java.util.UUID

private val ACTIONABLE_NUDGE_TYPES: List<NudgeType> = listOf(
    NudgeType.SETTLE_UP,
    NudgeType.MISSING_EXPENSE,
    NudgeType.PAYMENT_CONFIRMATION,
    NudgeType.APPROVAL_REQUEST,
)

/**
 * Reusable fixed-type **Send nudge** bottom sheet for Group/Friend balance cards and Activity tabs.
 * Enforces cooldowns via [SharedHubV8Repository.canSendNudge] and never accepts free-text messages.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendNudgeSheet(
    targetName: String,
    groupId: String? = null,
    groupName: String = "",
    contactId: String? = null,
    targetMemberId: String? = null,
    recipientPubKey: String? = null,
    isPlaceholderOrOffline: Boolean = false,
    onSent: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedType by remember { mutableStateOf(NudgeType.SETTLE_UP) }
    var selectedTone by remember { mutableStateOf(SettleNudgeTone.FRIENDLY) }
    var selectedDayWord by remember { mutableStateOf("today") }
    var isSending by remember { mutableStateOf(false) }
    val allowedMap = remember { mutableStateMapOf<NudgeType, Boolean>() }

    val personKey = remember(groupId, contactId, targetMemberId, targetName) {
        listOfNotNull(groupId, contactId, targetMemberId, targetName.trim().lowercase()).joinToString(":")
    }

    LaunchedEffect(personKey) {
        ACTIONABLE_NUDGE_TYPES.forEach { t ->
            allowedMap[t] = SharedHubV8Repository.canSendNudge(t, personKey)
        }
    }

    val previewMessage = remember(selectedType, selectedTone, groupName, selectedDayWord) {
        SharedHubLogic.buildFixedNudgeMessage(
            type = selectedType,
            tone = selectedTone,
            groupName = groupName,
            dayWord = selectedDayWord,
        )
    }
    val isAllowed = allowedMap[selectedType] != false

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "Send nudge to $targetName",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Text(
                "Fixed-type reminder (no free text)",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ACTIONABLE_NUDGE_TYPES.forEach { type ->
                    val selected = type == selectedType
                    val allowed = allowedMap[type] != false
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) colors.success.copy(alpha = 0.14f) else scheme.surfaceVariant.copy(alpha = 0.4f))
                            .border(
                                1.dp,
                                if (selected) colors.success else Color.Transparent,
                                RoundedCornerShape(12.dp),
                            )
                            .clickable { selectedType = type }
                            .testTag("nudge_type_${type.key}")
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            type.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = scheme.onSurface,
                        )
                        if (!allowed) {
                            Text(
                                "Cooldown",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.warning,
                            )
                        }
                    }
                }
            }

            if (selectedType == NudgeType.SETTLE_UP) {
                Text("Tone", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettleNudgeTone.entries.forEach { tone ->
                        val active = tone == selectedTone
                        Box(
                            Modifier
                                .clip(Capsule())
                                .background(if (active) colors.success else scheme.surfaceVariant)
                                .clickable { selectedTone = tone }
                                .testTag("nudge_tone_${tone.key}")
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                tone.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.White else scheme.onSurface,
                            )
                        }
                    }
                }
            }

            if (selectedType == NudgeType.MISSING_EXPENSE) {
                Text("Day", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("today", "yesterday").forEach { dayWord ->
                        val active = dayWord == selectedDayWord
                        Box(
                            Modifier
                                .clip(Capsule())
                                .background(if (active) colors.success else scheme.surfaceVariant)
                                .clickable { selectedDayWord = dayWord }
                                .testTag("nudge_day_$dayWord")
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                dayWord.replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.White else scheme.onSurface,
                            )
                        }
                    }
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(12.dp),
            ) {
                Text(previewMessage, style = MaterialTheme.typography.bodySmall, color = scheme.onSurface)
            }

            Button(
                onClick = {
                    if (isSending || !isAllowed) return@Button
                    isSending = true
                    scope.launch {
                        val meName = LocalSyncStore.identity().displayName.ifBlank { "You" }
                        val row = SharedNudgeRow(
                            id = "nd_${UUID.randomUUID()}",
                            nudgeType = selectedType.key,
                            direction = "outgoing",
                            groupId = groupId,
                            contactId = contactId,
                            targetMemberId = targetMemberId,
                            targetName = targetName,
                            senderName = meName,
                            tone = if (selectedType == NudgeType.SETTLE_UP) selectedTone.key else SettleNudgeTone.NEUTRAL.key,
                            message = previewMessage,
                            status = "active",
                        )
                        SharedHubV8Repository.saveNudge(row, personKey = personKey)
                            .onSuccess { saved ->
                                if (!isPlaceholderOrOffline && !recipientPubKey.isNullOrBlank()) {
                                    runCatching {
                                        PlatformRuntime.backendOrNull()?.cloud?.sendNudgePush(saved, recipientPubKey)
                                    }
                                }
                                Toast.makeText(context, "Nudge sent to $targetName", Toast.LENGTH_SHORT).show()
                                onSent()
                                onDismiss()
                            }
                            .onFailure { err ->
                                Toast.makeText(context, err.message ?: "Cooldown active", Toast.LENGTH_SHORT).show()
                            }
                        isSending = false
                    }
                },
                enabled = isAllowed && !isSending,
                colors = ButtonDefaults.buttonColors(containerColor = colors.success, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().testTag("send_nudge_confirm_button"),
            ) {
                Text(
                    when {
                        isSending -> "Sending…"
                        !isAllowed -> "Cooldown active (try later)"
                        else -> "Send nudge"
                    },
                )
            }

            if (isPlaceholderOrOffline || recipientPubKey.isNullOrBlank()) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Reminder for $targetName: $previewMessage")
                            }
                            context.startActivity(Intent.createChooser(send, "Share reminder"))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("send_nudge_share_external_button"),
                ) {
                    Text("Share via WhatsApp / SMS")
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

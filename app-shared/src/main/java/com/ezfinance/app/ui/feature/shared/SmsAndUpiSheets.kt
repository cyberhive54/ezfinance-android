package com.ezfinance.app.ui.feature.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.theme.LocalAppColors

data class SmsPreviewPayload(
    val title: String,
    val phone: String? = null,
    val initialMessage: String,
    val receiverPayId: String? = null,
)

data class PendingUpiReturn(
    val title: String,
    val amount: Double,
    val currency: String,
    val counterpartyName: String,
    val contactId: String? = null,
    val groupId: String? = null,
    val fromUserId: String? = null,
    val toUserId: String? = null,
    val onConfirmRecord: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsPreviewSheet(
    payload: SmsPreviewPayload,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var message by remember(payload) { mutableStateOf(payload.initialMessage) }
    var phone by remember(payload) { mutableStateOf(payload.phone.orEmpty()) }
    var feedback by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = payload.title,
                subtitle = "Zero-permission SMS & share preview",
                onClose = onDismiss,
                trailingAction = {
                    if (!payload.receiverPayId.isNullOrBlank()) {
                        AppleStatusPill(text = "UPI included")
                    }
                },
            )
            AppleGroupedCard {
                EZField(
                    label = "Recipient phone (optional)",
                    value = phone,
                    onValueChange = { phone = it; feedback = null },
                    placeholder = "+91 98765 43210",
                    modifier = Modifier.testTag("sms_preview_phone_input"),
                )
                Spacer(Modifier.height(10.dp))
                EZField(
                    label = "Editable reminder text",
                    value = message,
                    onValueChange = { message = it; feedback = null },
                    singleLine = false,
                    modifier = Modifier.testTag("sms_preview_message_input"),
                )
            }
            feedback?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = colors.accentStrong)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EZButton(
                    text = "Open SMS App",
                    onClick = {
                        SmsIntentHelper.launchSms(context, phone.ifBlank { null }, message).fold(
                            onSuccess = { onDismiss() },
                            onFailure = { feedback = it.message ?: "No SMS or messaging app found" },
                        )
                    },
                    enabled = message.isNotBlank(),
                    modifier = Modifier.weight(1f).testTag("sms_preview_send_button"),
                )
                AppleSecondaryButton(
                    text = "Share",
                    onClick = {
                        SmsIntentHelper.launchShare(context, message).fold(
                            onSuccess = { onDismiss() },
                            onFailure = { feedback = it.message ?: "Could not open share sheet" },
                        )
                    },
                    enabled = message.isNotBlank(),
                    modifier = Modifier.weight(0.75f).testTag("sms_preview_share_button"),
                )
            }
            AppleSecondaryButton(
                text = "Copy Message",
                onClick = {
                    SmsIntentHelper.copyToClipboard(context, "Reminder", message)
                    feedback = "Copied reminder text to clipboard"
                },
                modifier = Modifier.testTag("sms_preview_copy_button"),
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun UpiReturnConfirmDialog(
    pending: PendingUpiReturn?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (pending == null) return
    AppleConfirmModal(
        title = "Did you complete this payment?",
        message = "If you finished paying ${pending.counterpartyName} (${pending.currency} ${pending.amount}) in your UPI app, record the settlement in EZfinance now.",
        confirmLabel = "Record Settlement",
        cancelLabel = "Not Yet",
        destructive = false,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        testTag = "upi_return_confirm_dialog",
    )
}

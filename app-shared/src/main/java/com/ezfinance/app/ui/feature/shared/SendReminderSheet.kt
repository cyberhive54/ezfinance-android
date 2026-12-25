package com.ezfinance.app.ui.feature.shared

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule

enum class ReminderTone(val label: String) {
    FRIENDLY("Friendly"),
    NEUTRAL("Neutral"),
    FIRM("Firm"),
}

private fun buildReminderCopy(
    tone: ReminderTone,
    personName: String,
    groupName: String,
    amountFormatted: String,
): String = when (tone) {
    ReminderTone.FRIENDLY -> "Hey $personName! Whenever you get a chance — $amountFormatted from $groupName. No rush 🙂"
    ReminderTone.NEUTRAL -> "Hi $personName, a reminder about $amountFormatted outstanding from $groupName."
    ReminderTone.FIRM -> "$personName, $amountFormatted from $groupName is still outstanding. Could you settle it this week?"
}

/**
 * **"Send a reminder"** bottom sheet matching IMG_20261220_012844 / 012822 / 012802:
 * - Tone pills (`Friendly`, `Neutral`, `Firm`) with live emerald preview box.
 * - 4 actions: `WhatsApp`, `SMS`, `Share`, `Copy`.
 * - Footer: "EZfinance never sends this for you — it opens the app you choose with the words ready."
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendReminderSheet(
    personName: String,
    groupName: String,
    amountFormatted: String,
    phoneNumber: String? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    var tone by remember { mutableStateOf(ReminderTone.FRIENDLY) }
    val message = remember(tone, personName, groupName, amountFormatted) {
        buildReminderCopy(tone, personName, groupName, amountFormatted)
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Send a reminder", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                Text(
                    "$personName owes you $amountFormatted in $groupName",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }

            // 3 Tone pills
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReminderTone.entries.forEach { t ->
                    val selected = t == tone
                    Box(
                        Modifier
                            .applePressClickable(pressedScale = 0.94f) { tone = t }
                            .testTag("reminder_tone_${t.label.lowercase()}")
                            .clip(Capsule())
                            .background(if (selected) colors.success.copy(alpha = 0.22f) else Color.Transparent)
                            .border(
                                1.dp,
                                if (selected) colors.success else scheme.outlineVariant.copy(alpha = 0.6f),
                                Capsule(),
                            )
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    ) {
                        Text(
                            t.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) colors.success else scheme.onSurface,
                        )
                    }
                }
            }

            // Message preview box
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.success.copy(alpha = 0.14f))
                    .border(1.dp, colors.success.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurface,
                )
            }

            // 4 Actions: WhatsApp | SMS | Share | Copy
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ReminderActionItem(
                    icon = SharedIcons.ChatBubble,
                    label = "WhatsApp",
                    bg = Color(0xFF16C65B),
                    tint = Color.White,
                    onClick = {
                        val waIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            setPackage("com.whatsapp")
                            putExtra(Intent.EXTRA_TEXT, message)
                        }
                        runCatching { context.startActivity(waIntent) }.onFailure {
                            val fallback = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, message)
                            }
                            context.startActivity(Intent.createChooser(fallback, "Send reminder"))
                        }
                    },
                )
                ReminderActionItem(
                    icon = SharedIcons.Sms,
                    label = "SMS",
                    bg = scheme.surfaceVariant,
                    tint = scheme.onSurface,
                    onClick = {
                        val uri = Uri.parse("smsto:${phoneNumber.orEmpty()}")
                        val smsIntent = Intent(Intent.ACTION_SENDTO, uri).apply {
                            putExtra("sms_body", message)
                        }
                        runCatching { context.startActivity(smsIntent) }.onFailure {
                            Toast.makeText(context, "No SMS app found", Toast.LENGTH_SHORT).show()
                        }
                    },
                )
                ReminderActionItem(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    bg = scheme.surfaceVariant,
                    tint = scheme.onSurface,
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, message)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Send reminder"))
                    },
                )
                ReminderActionItem(
                    icon = SharedIcons.Copy,
                    label = "Copy",
                    bg = scheme.surfaceVariant,
                    tint = scheme.onSurface,
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Reminder", message))
                        Toast.makeText(context, "Reminder copied", Toast.LENGTH_SHORT).show()
                    },
                )
            }

            Text(
                "EZfinance never sends this for you — it opens the app you choose with the words ready.",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun ReminderActionItem(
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
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(bg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    }
}

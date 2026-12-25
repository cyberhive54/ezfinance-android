package com.ezfinance.app.data.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Live SMS capture: protected by android.permission.BROADCAST_SMS, combines multipart PDUs,
 * checks the Settings -> AutoCapture live-SMS toggle, and delegates off the main thread
 * to [LiveCaptureProcessor].
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        receiverScope.launch {
            try {
                val prefs = CapturePrefs(appContext).preferences.first()
                if (!prefs.liveSmsEnabled) return@launch
                // Group multipart SMS segments from the same originating address so >160 char bank SMS stay intact.
                val grouped = messages.groupBy { it.displayOriginatingAddress.orEmpty() }
                grouped.forEach { (sender, parts) ->
                    val body = parts.joinToString("") { it.messageBody.orEmpty() }.trim()
                    if (body.isBlank()) return@forEach
                    val ts = parts.firstOrNull { it.timestampMillis > 0 }?.timestampMillis
                        ?: System.currentTimeMillis()
                    LiveCaptureProcessor.processOrQueue(
                        context = appContext,
                        sourceName = "sms_live",
                        sender = sender,
                        body = body,
                        timestampEpochMs = ts,
                        packageName = null,
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    }
}

package com.ezfinance.app.data.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Low-RAM notification listener for user-permitted bank/UPI/wallet apps.
 * Gates on master toggle + per-app allowlist FIRST off the main thread before inspecting
 * extras or invoking any regex parsers, preventing main-thread notification stalls.
 */
class CaptureNotificationListenerService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val target = sbn ?: return
        val pkg = target.packageName?.takeIf { it.isNotBlank() } ?: return
        val postTime = target.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        val notification = target.notification ?: return

        serviceScope.launch {
            val prefs = runCatching { CapturePrefs(applicationContext).preferences.first() }.getOrNull() ?: return@launch
            if (!prefs.notificationListenerEnabled) return@launch

            val enabledApps = runCatching { CaptureAppFilterStore(applicationContext).enabledPackages.first() }
                .getOrDefault(emptySet())
            if (!shouldListenToPackage(pkg, enabledApps)) return@launch

            val extras = notification.extras ?: return@launch
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
            val body = listOf(title, text, bigText)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" ")
                .trim()
            if (body.isBlank()) return@launch

            LiveCaptureProcessor.processOrQueue(
                context = applicationContext,
                sourceName = "notification",
                sender = pkg,
                body = body,
                timestampEpochMs = postTime,
                packageName = pkg,
            )
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}

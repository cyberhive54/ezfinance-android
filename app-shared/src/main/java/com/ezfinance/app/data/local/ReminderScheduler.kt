package com.ezfinance.app.data.local

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PersistableBundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ezfinance.app.R
import com.ezfinance.app.data.PrivacyStore
import com.ezfinance.app.data.model.NotificationRow
import com.ezfinance.app.domain.CurrencySpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * Zero-dependency local notification & due-date reminder scheduler backed by
 * Android [JobScheduler] + [NotificationManagerCompat] and in-app `notifications` table.
 */
object ReminderScheduler {
    const val CHANNEL_ID = "ezfinance_shared_reminders"
    /** Dedicated channel for AutoCapture transaction/balance alerts (separate OS controls). */
    const val AUTOCAPTURE_CHANNEL_ID = "ezfinance_autocapture"
    const val EXTRA_REVIEW_CAPTURE_ID = "ezfinance_review_capture_id"
    private const val EXTRA_TITLE = "title"
    private const val EXTRA_BODY = "body"
    private const val EXTRA_KIND = "kind"
    private const val EXTRA_ENTITY_ID = "entity_id"
    private const val PREFS_NAME = "ezfinance_reminders"

    @Volatile
    private var appContext: Context? = null

    /** Stores the application context so background sync code can post local notifications. */
    fun init(context: Context) {
        appContext = context.applicationContext
        ensureChannel(context)
    }

    fun currentContext(): Context? = appContext

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Ledger & Group Reminders",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Due-date IOU alerts, friend link updates, and unsettled group balances"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(channel)
        }
        if (manager.getNotificationChannel(AUTOCAPTURE_CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                AUTOCAPTURE_CHANNEL_ID,
                "AutoCapture alerts",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "New detected payments and SMS balance mismatch alerts"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun scheduleDueDateReminder(
        context: Context,
        entryId: String,
        contactName: String,
        amount: Double,
        currency: String,
        dueDateIso: String,
    ) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val targetDate = runCatching { LocalDate.parse(dueDateIso.take(10)) }.getOrNull() ?: return
        val targetMillis = targetDate.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val delayMs = (targetMillis - System.currentTimeMillis()).coerceAtLeast(5_000L)
        val formatted = "${currency.uppercase()} ${CurrencySpec.quantize(amount, currency).toPlainString()}"
        val extras = PersistableBundle().apply {
            putString(EXTRA_TITLE, "IOU due: $contactName")
            putString(EXTRA_BODY, "$formatted due on $targetDate")
            putString(EXTRA_KIND, "iou_due_reminder")
            putString(EXTRA_ENTITY_ID, entryId)
        }
        val jobId = ("iou_$entryId").hashCode() and 0x7FFFFFFF
        val info = JobInfo.Builder(jobId, ComponentName(context, SharedReminderJobService::class.java))
            .setMinimumLatency(delayMs)
            .setOverrideDeadline(delayMs + 3_600_000L)
            .setPersisted(true)
            .setExtras(extras)
            .build()
        runCatching { scheduler.schedule(info) }
    }

    fun scheduleGroupBalanceNudge(
        context: Context,
        groupId: String,
        groupName: String,
        summaryText: String,
        delayMillis: Long = 24L * 3600_000L,
    ) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val extras = PersistableBundle().apply {
            putString(EXTRA_TITLE, "Group reminder: $groupName")
            putString(EXTRA_BODY, summaryText)
            putString(EXTRA_KIND, "group_balance_reminder")
            putString(EXTRA_ENTITY_ID, groupId)
        }
        val jobId = ("grp_$groupId").hashCode() and 0x7FFFFFFF
        val info = JobInfo.Builder(jobId, ComponentName(context, SharedReminderJobService::class.java))
            .setMinimumLatency(delayMillis.coerceAtLeast(5_000L))
            .setOverrideDeadline(delayMillis.coerceAtLeast(5_000L) + 3_600_000L)
            .setPersisted(true)
            .setExtras(extras)
            .build()
        runCatching { scheduler.schedule(info) }
    }

    fun cancelReminder(context: Context, prefixAndId: String) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        scheduler.cancel(prefixAndId.hashCode() and 0x7FFFFFFF)
    }

    suspend fun emitLocalNotification(
        context: Context,
        title: String,
        body: String,
        kind: String,
        entityId: String? = null,
    ) {
        ensureChannel(context)
        if (OfflineRuntime.isInitialized) {
            runCatching {
                OfflineRuntime.engine.upsertNotification(
                    NotificationRow(
                        id = UUID.randomUUID().toString(),
                        userId = OfflineRuntime.activeUserId(),
                        kind = kind,
                        title = title,
                        body = body,
                        entityId = entityId,
                        createdAt = Instant.now().toString(),
                    ),
                )
            }
        }
        val canPost = if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!canPost) return
        val nid = (entityId ?: title).hashCode() and 0x7FFFFFFF
        val isCaptureAlert = kind.startsWith("capture") || kind == "balance_mismatch"
        val channelId = if (isCaptureAlert) AUTOCAPTURE_CHANNEL_ID else CHANNEL_ID
        val privacyMode = runCatching {
            PrivacyStore(context).preferences.first().privacyModeEnabled
        }.getOrDefault(false)
        val displayTitle = if (privacyMode) "EZfinance" else title
        val displayBody = if (privacyMode) "Open EZfinance to review your alert." else body
        val openIntent = Intent(context, com.ezfinance.app.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(com.ezfinance.app.data.capture.ShareActivity.EXTRA_OPEN_INBOX, true)
            if (kind == "capture_new_tx" && !entityId.isNullOrBlank()) {
                putExtra(EXTRA_REVIEW_CAPTURE_ID, entityId)
            }
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            nid,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val publicVersion = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("EZfinance")
            .setContentText(if (isCaptureAlert) "New AutoCapture alert" else "New notification")
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(displayTitle)
            .setContentText(displayBody)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(nid, notification) }
    }

    /**
     * Evaluates active groups for:
     * 1) Date-driven lifecycle: auto-archive at group end date (pauses syncing, R2).
     * 2) Settle-up schedule reminders (day before + on the due date; deduped per due date).
     * 3) Recurring bill confirmations (3, 2, 1 days before + on due date; stops at group end date).
     */
    suspend fun evaluateAndScheduleGroupReminders(
        context: Context,
        today: LocalDate = LocalDate.now(),
    ) {
        if (!OfflineRuntime.isInitialized) return
        val groups = runCatching { OfflineRuntime.engine.listGroups(OfflineRuntime.activeUserId()) }.getOrDefault(emptyList())
        val repo = com.ezfinance.app.data.repository.SharedHubV8Repository
        val reminderPrefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        groups.filterNot { it.archived }.forEach groupLoop@ { group ->
            // 1) Auto-archive at end date (works in background, not only when the group screen opens)
            if (com.ezfinance.app.domain.SharedHubLogic.shouldAutoArchiveAtEnd(
                    endDateIso = group.endDate,
                    autoArchiveAtEnd = group.autoArchiveAtEnd,
                    archived = group.archived,
                    today = today,
                )
            ) {
                val archived = runCatching {
                    com.ezfinance.app.data.repository.GroupsRepository().updateGroup(
                        groupId = group.id,
                        name = group.name,
                        icon = group.icon,
                        color = group.color,
                        simplifyDebts = group.simplifyDebts,
                        archived = true,
                        activityMessage = "Auto-archived group at end date",
                    )
                }.getOrNull()?.isSuccess == true
                if (archived) {
                    com.ezfinance.app.data.sync.LocalSyncStore.profile(group.id)?.let { p ->
                        com.ezfinance.app.data.sync.LocalSyncStore.upsertProfile(p.copy(autoSync = false))
                    }
                    emitLocalNotification(
                        context = context,
                        title = "Group archived: ${group.name}",
                        body = "${group.name} reached its end date and was archived.",
                        kind = "group_archived",
                        entityId = group.id,
                    )
                }
                return@groupLoop
            }

            val pref = repo.getNotificationPref("group", group.id)
            if (pref.muted) return@groupLoop

            // 2) Settle-up schedule: day-before + due-date pushes (deduped per due-date key)
            com.ezfinance.app.domain.SharedHubLogic.computeSettleRemindersDueToday(
                groupId = group.id,
                groupName = group.name,
                scheduleKey = group.settleSchedule,
                dayOfMonth = group.settleDayOfMonth,
                groupEndDateIso = group.endDate,
                explicitDueDateIso = group.settleNextDueDate,
                today = today,
            ).forEach remLoop@ { rem ->
                val dedupeKey = "settle_${group.id}"
                if (reminderPrefs.getString(dedupeKey, null) == rem.key) return@remLoop
                emitLocalNotification(
                    context = context,
                    title = rem.title,
                    body = rem.body,
                    kind = "settle_schedule_reminder",
                    entityId = rem.key,
                )
                reminderPrefs.edit().putString(dedupeKey, rem.key).apply()
            }

            // 3) Recurring bill reminders: 3, 2, 1, 0 days before due date; stop at group end date
            val bills = repo.listRecurringBills(group.id)
            bills.filter { it.active }.forEach billLoop@ { bill ->
                val offset = com.ezfinance.app.domain.SharedHubLogic.recurringReminderOffsetDueToday(
                    bill = bill,
                    groupEndDateIso = group.endDate,
                    today = today,
                ) ?: return@billLoop
                val reminderKey = "${bill.id}_${bill.nextDueDate}_d$offset"
                if (bill.lastReminderKey == reminderKey) return@billLoop
                val whenLabel = if (offset == 0) "today" else "in $offset ${if (offset == 1) "day" else "days"}"
                emitLocalNotification(
                    context = context,
                    title = "Recurring bill due $whenLabel: ${bill.title}",
                    body = "${group.name} · confirm your share so it can post",
                    kind = "recurring_bill_reminder",
                    entityId = bill.id,
                )
                repo.saveRecurringBill(bill.copy(lastReminderKey = reminderKey))
            }
        }
    }
}

class SharedReminderJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        val extras = params?.extras ?: return false
        val title = extras.getString("title") ?: return false
        val body = extras.getString("body") ?: return false
        val kind = extras.getString("kind") ?: "shared_reminder"
        val entityId = extras.getString("entity_id")
        scope.launch {
            ReminderScheduler.emitLocalNotification(applicationContext, title, body, kind, entityId)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = false
}

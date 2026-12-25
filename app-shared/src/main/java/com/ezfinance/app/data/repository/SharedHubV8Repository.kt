package com.ezfinance.app.data.repository

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.local.SqliteLocalFinanceEngine
import com.ezfinance.app.data.model.GroupBudgetAlertRow
import com.ezfinance.app.data.model.GroupBudgetRow
import com.ezfinance.app.data.model.GroupCategoryRow
import com.ezfinance.app.data.model.NudgeType
import com.ezfinance.app.data.model.RecurringBillRow
import com.ezfinance.app.data.model.RecurringConfirmationRow
import com.ezfinance.app.data.model.SharedNotificationPrefRow
import com.ezfinance.app.data.model.SharedNudgeRow
import com.ezfinance.app.data.model.SharedQueuedNotificationRow
import com.ezfinance.app.data.model.SharedWalletSettingsRow
import com.ezfinance.app.domain.SharedHubLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID

/**
 * Real SQLite repository for all Shared Hub v8 tables (isolated group budgets, custom categories,
 * recurring bills & confirmations, fixed-type nudges & cooldowns, notification prefs & offline queue,
 * and hub-level linked wallet settings).
 * Falls back cleanly to process-local memory during non-Android JVM unit tests.
 */
object SharedHubV8Repository {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // JVM test fallback maps (used only when OfflineRuntime is not backed by SqliteLocalFinanceEngine)
    private val memBudgets = mutableMapOf<String, GroupBudgetRow>()
    private val memBudgetAlerts = mutableListOf<GroupBudgetAlertRow>()
    private val memCategories = mutableListOf<GroupCategoryRow>()
    private val memBills = mutableListOf<RecurringBillRow>()
    private val memConfirmations = mutableListOf<RecurringConfirmationRow>()
    private val memNudges = mutableListOf<SharedNudgeRow>()
    private val memCooldowns = mutableMapOf<String, Long>()
    private val memNotifPrefs = mutableMapOf<String, SharedNotificationPrefRow>()
    private val memNotifQueue = mutableListOf<SharedQueuedNotificationRow>()
    private val memWalletSettings = mutableMapOf<String, SharedWalletSettingsRow>()

    private fun sqliteOrNull(): SqliteLocalFinanceEngine? =
        if (OfflineRuntime.isInitialized) OfflineRuntime.engine as? SqliteLocalFinanceEngine else null

    private fun nowIso(): String = Instant.now().toString()
    private fun currentUserId(): String =
        runCatching { OfflineRuntime.activeUserId() }.getOrDefault("local-user")

    // ── Group Budgets (R7: isolated from personal budgets) ───────────────────────────────────────

    suspend fun getGroupBudget(groupId: String): GroupBudgetRow? = withContext(Dispatchers.IO) {
        val db = sqliteOrNull()?.readableDatabase ?: return@withContext memBudgets[groupId]
        db.rawQuery("SELECT * FROM group_budgets WHERE group_id = ? LIMIT 1", arrayOf(groupId)).use { c ->
            if (!c.moveToFirst()) return@withContext null
            GroupBudgetRow(
                groupId = c.getString(c.getColumnIndexOrThrow("group_id")),
                baseCurrency = c.getString(c.getColumnIndexOrThrow("base_currency")),
                groupCapMinor = c.getColumnIndex("group_cap_minor").let { if (it >= 0 && !c.isNull(it)) c.getLong(it) else null },
                perPersonCapMinor = c.getColumnIndex("per_person_cap_minor").let { if (it >= 0 && !c.isNull(it)) c.getLong(it) else null },
                rolloverEnabled = c.getInt(c.getColumnIndexOrThrow("rollover_enabled")) != 0,
                lastRolloverCarryoverMinor = c.getLong(c.getColumnIndexOrThrow("last_rollover_carryover_minor")),
                lastRolloverPeriodKey = c.getColumnIndex("last_rollover_period_key").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
                enabled = c.getInt(c.getColumnIndexOrThrow("enabled")) != 0,
                updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
            )
        }
    }

    suspend fun listAllGroupBudgets(): List<GroupBudgetRow> = withContext(Dispatchers.IO) {
        val db = sqliteOrNull()?.readableDatabase ?: return@withContext memBudgets.values.toList()
        val out = mutableListOf<GroupBudgetRow>()
        db.rawQuery("SELECT * FROM group_budgets WHERE enabled = 1", null).use { c ->
            while (c.moveToNext()) {
                out += GroupBudgetRow(
                    groupId = c.getString(c.getColumnIndexOrThrow("group_id")),
                    baseCurrency = c.getString(c.getColumnIndexOrThrow("base_currency")),
                    groupCapMinor = c.getColumnIndex("group_cap_minor").let { if (it >= 0 && !c.isNull(it)) c.getLong(it) else null },
                    perPersonCapMinor = c.getColumnIndex("per_person_cap_minor").let { if (it >= 0 && !c.isNull(it)) c.getLong(it) else null },
                    rolloverEnabled = c.getInt(c.getColumnIndexOrThrow("rollover_enabled")) != 0,
                    lastRolloverCarryoverMinor = c.getLong(c.getColumnIndexOrThrow("last_rollover_carryover_minor")),
                    lastRolloverPeriodKey = c.getColumnIndex("last_rollover_period_key").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
                    enabled = c.getInt(c.getColumnIndexOrThrow("enabled")) != 0,
                    updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
                )
            }
        }
        out
    }

    suspend fun saveGroupBudget(row: GroupBudgetRow): GroupBudgetRow = withContext(Dispatchers.IO) {
        val stamped = row.copy(updatedAt = nowIso())
        val db = sqliteOrNull()?.writableDatabase
        if (db == null) {
            memBudgets[stamped.groupId] = stamped
            return@withContext stamped
        }
        val cv = ContentValues().apply {
            put("group_id", stamped.groupId)
            put("base_currency", stamped.baseCurrency)
            if (stamped.groupCapMinor != null) put("group_cap_minor", stamped.groupCapMinor) else putNull("group_cap_minor")
            if (stamped.perPersonCapMinor != null) put("per_person_cap_minor", stamped.perPersonCapMinor) else putNull("per_person_cap_minor")
            put("rollover_enabled", if (stamped.rolloverEnabled) 1 else 0)
            put("last_rollover_carryover_minor", stamped.lastRolloverCarryoverMinor)
            put("last_rollover_period_key", stamped.lastRolloverPeriodKey)
            put("enabled", if (stamped.enabled) 1 else 0)
            put("updated_at", stamped.updatedAt)
        }
        db.insertWithOnConflict("group_budgets", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        RepoCache.invalidateAll()
        stamped
    }

    /** Returns true if this alert threshold has NOT fired yet for `(groupId, periodKey, scope, targetId)` and records it. */
    suspend fun recordBudgetAlertIfNew(
        groupId: String,
        periodKey: String,
        scope: String,
        targetId: String,
        thresholdPct: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean = withContext(Dispatchers.IO) {
        val id = "${groupId}_${periodKey}_${scope}_${targetId}_$thresholdPct"
        val db = sqliteOrNull()?.writableDatabase
        if (db == null) {
            if (memBudgetAlerts.any { it.id == id }) return@withContext false
            memBudgetAlerts += GroupBudgetAlertRow(id, groupId, periodKey, scope, targetId, thresholdPct, nowMs)
            return@withContext true
        }
        val cv = ContentValues().apply {
            put("id", id)
            put("group_id", groupId)
            put("period_key", periodKey)
            put("scope", scope)
            put("target_id", targetId)
            put("threshold_pct", thresholdPct)
            put("fired_at_ms", nowMs)
        }
        db.insertWithOnConflict("group_budget_alerts", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    // ── Group Custom Categories (defaults locked) ────────────────────────────────────────────────

    suspend fun listGroupCategories(groupId: String): List<GroupCategoryRow> = withContext(Dispatchers.IO) {
        val db = sqliteOrNull()?.readableDatabase
        val custom = if (db == null) {
            memCategories.filter { it.groupId == groupId }
        } else {
            val out = mutableListOf<GroupCategoryRow>()
            db.rawQuery(
                "SELECT * FROM group_categories WHERE group_id = ? ORDER BY name ASC",
                arrayOf(groupId),
            ).use { c ->
                while (c.moveToNext()) {
                    out += GroupCategoryRow(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        groupId = c.getString(c.getColumnIndexOrThrow("group_id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        emoji = c.getString(c.getColumnIndexOrThrow("emoji")),
                        isDefault = c.getInt(c.getColumnIndexOrThrow("is_default")) != 0,
                        createdBy = c.getString(c.getColumnIndexOrThrow("created_by")),
                        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
                    )
                }
            }
            out
        }
        SharedHubLogic.mergedGroupCategories(custom)
    }

    suspend fun addCustomCategory(groupId: String, name: String, emoji: String = "🏷️"): GroupCategoryRow =
        withContext(Dispatchers.IO) {
            val clean = name.trim()
            require(clean.isNotEmpty()) { "Category name is required" }
            val created = GroupCategoryRow(
                id = "cat_${UUID.randomUUID()}",
                groupId = groupId,
                name = clean,
                emoji = emoji.ifBlank { "🏷️" },
                isDefault = false,
                createdBy = currentUserId(),
                createdAt = nowIso(),
            )
            val db = sqliteOrNull()?.writableDatabase
            if (db == null) {
                memCategories += created
            } else {
                val cv = ContentValues().apply {
                    put("id", created.id)
                    put("group_id", created.groupId)
                    put("name", created.name)
                    put("emoji", created.emoji)
                    put("is_default", 0)
                    put("created_by", created.createdBy)
                    put("created_at", created.createdAt)
                }
                db.insertWithOnConflict("group_categories", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                RepoCache.invalidateAll()
            }
            created
        }

    // ── Recurring Bills & Confirmations (R4) ─────────────────────────────────────────────────────

    suspend fun listRecurringBills(groupId: String? = null): List<RecurringBillRow> = withContext(Dispatchers.IO) {
        val db = sqliteOrNull()?.readableDatabase ?: return@withContext (
            if (groupId == null) memBills.toList() else memBills.filter { it.groupId == groupId }
            )
        val out = mutableListOf<RecurringBillRow>()
        val sql = if (groupId == null) "SELECT * FROM recurring_bills WHERE active = 1 ORDER BY next_due_date ASC"
        else "SELECT * FROM recurring_bills WHERE group_id = ? ORDER BY next_due_date ASC"
        val args = if (groupId == null) null else arrayOf(groupId)
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                out += RecurringBillRow(
                    id = c.getString(c.getColumnIndexOrThrow("id")),
                    groupId = c.getString(c.getColumnIndexOrThrow("group_id")),
                    title = c.getString(c.getColumnIndexOrThrow("title")),
                    amountMinor = c.getLong(c.getColumnIndexOrThrow("amount_minor")),
                    currency = c.getString(c.getColumnIndexOrThrow("currency")),
                    category = c.getString(c.getColumnIndexOrThrow("category")),
                    intervalKind = c.getString(c.getColumnIndexOrThrow("interval_kind")),
                    customIntervalDays = c.getInt(c.getColumnIndexOrThrow("custom_interval_days")),
                    nextDueDate = c.getString(c.getColumnIndexOrThrow("next_due_date")),
                    payerMemberId = c.getColumnIndex("payer_member_id").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
                    splitMemberIds = runCatching {
                        json.decodeFromString<List<String>>(c.getString(c.getColumnIndexOrThrow("split_member_ids_json")))
                    }.getOrDefault(emptyList()),
                    active = c.getInt(c.getColumnIndexOrThrow("active")) != 0,
                    lastReminderKey = c.getColumnIndex("last_reminder_key").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
                    createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
                    updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
                )
            }
        }
        out
    }

    suspend fun saveRecurringBill(bill: RecurringBillRow): RecurringBillRow = withContext(Dispatchers.IO) {
        val now = nowIso()
        val stamped = bill.copy(
            id = bill.id.ifBlank { "rb_${UUID.randomUUID()}" },
            createdAt = bill.createdAt.ifBlank { now },
            updatedAt = now,
        )
        val db = sqliteOrNull()?.writableDatabase
        if (db == null) {
            memBills.removeAll { it.id == stamped.id }
            memBills += stamped
            return@withContext stamped
        }
        val cv = ContentValues().apply {
            put("id", stamped.id)
            put("group_id", stamped.groupId)
            put("title", stamped.title)
            put("amount_minor", stamped.amountMinor)
            put("currency", stamped.currency)
            put("category", stamped.category)
            put("interval_kind", stamped.intervalKind)
            put("custom_interval_days", stamped.customIntervalDays)
            put("next_due_date", stamped.nextDueDate)
            put("payer_member_id", stamped.payerMemberId)
            put("split_member_ids_json", json.encodeToString(stamped.splitMemberIds))
            put("active", if (stamped.active) 1 else 0)
            put("last_reminder_key", stamped.lastReminderKey)
            put("created_at", stamped.createdAt)
            put("updated_at", stamped.updatedAt)
        }
        db.insertWithOnConflict("recurring_bills", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        RepoCache.invalidateAll()
        stamped
    }

    suspend fun listConfirmations(billId: String, dueDate: String): List<RecurringConfirmationRow> =
        withContext(Dispatchers.IO) {
            val db = sqliteOrNull()?.readableDatabase ?: return@withContext memConfirmations.filter {
                it.billId == billId && it.dueDate == dueDate
            }
            val out = mutableListOf<RecurringConfirmationRow>()
            db.rawQuery(
                "SELECT * FROM recurring_confirmations WHERE bill_id = ? AND due_date = ?",
                arrayOf(billId, dueDate),
            ).use { c ->
                while (c.moveToNext()) {
                    out += RecurringConfirmationRow(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        billId = c.getString(c.getColumnIndexOrThrow("bill_id")),
                        groupId = c.getString(c.getColumnIndexOrThrow("group_id")),
                        dueDate = c.getString(c.getColumnIndexOrThrow("due_date")),
                        memberId = c.getString(c.getColumnIndexOrThrow("member_id")),
                        confirmed = c.getInt(c.getColumnIndexOrThrow("confirmed")) != 0,
                        autoConfirmed = c.getInt(c.getColumnIndexOrThrow("auto_confirmed")) != 0,
                        confirmedAtMs = c.getColumnIndex("confirmed_at_ms").let { if (it >= 0 && !c.isNull(it)) c.getLong(it) else null },
                    )
                }
            }
            out
        }

    suspend fun confirmRecurringShare(
        billId: String,
        groupId: String,
        dueDate: String,
        memberId: String,
        autoConfirmed: Boolean = false,
    ): RecurringConfirmationRow = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val id = "${billId}_${dueDate}_$memberId"
        val row = RecurringConfirmationRow(id, billId, groupId, dueDate, memberId, true, autoConfirmed, now)
        val db = sqliteOrNull()?.writableDatabase
        if (db == null) {
            memConfirmations.removeAll { it.id == id }
            memConfirmations += row
            return@withContext row
        }
        val cv = ContentValues().apply {
            put("id", row.id)
            put("bill_id", row.billId)
            put("group_id", row.groupId)
            put("due_date", row.dueDate)
            put("member_id", row.memberId)
            put("confirmed", 1)
            put("auto_confirmed", if (autoConfirmed) 1 else 0)
            put("confirmed_at_ms", now)
        }
        db.insertWithOnConflict("recurring_confirmations", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        row
    }

    // ── Nudges & Cooldowns ───────────────────────────────────────────────────────────────────────

    suspend fun listNudges(groupId: String? = null, contactId: String? = null): List<SharedNudgeRow> =
        withContext(Dispatchers.IO) {
            val db = sqliteOrNull()?.readableDatabase
            val raw = if (db == null) {
                memNudges.toList()
            } else {
                val out = mutableListOf<SharedNudgeRow>()
                db.rawQuery("SELECT * FROM shared_nudges ORDER BY created_at_ms DESC LIMIT 200", null).use { c ->
                    while (c.moveToNext()) {
                        out += SharedNudgeRow(
                            id = c.getString(c.getColumnIndexOrThrow("id")),
                            nudgeType = c.getString(c.getColumnIndexOrThrow("nudge_type")),
                            direction = c.getString(c.getColumnIndexOrThrow("direction")),
                            groupId = c.getColumnIndex("group_id").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
                            contactId = c.getColumnIndex("contact_id").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
                            targetMemberId = c.getColumnIndex("target_member_id").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
                            targetName = c.getString(c.getColumnIndexOrThrow("target_name")),
                            senderName = c.getString(c.getColumnIndexOrThrow("sender_name")),
                            entityId = c.getColumnIndex("entity_id").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
                            entityType = c.getColumnIndex("entity_type").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
                            tone = c.getString(c.getColumnIndexOrThrow("tone")),
                            message = c.getString(c.getColumnIndexOrThrow("message")),
                            status = c.getString(c.getColumnIndexOrThrow("status")),
                            cannedReply = c.getColumnIndex("canned_reply").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
                            snoozedUntilMs = c.getColumnIndex("snoozed_until_ms").let { if (it >= 0 && !c.isNull(it)) c.getLong(it) else null },
                            createdAtMs = c.getLong(c.getColumnIndexOrThrow("created_at_ms")),
                        )
                    }
                }
                out
            }
            val now = System.currentTimeMillis()
            raw.filter { n ->
                (groupId == null || n.groupId == groupId) &&
                    (contactId == null || n.contactId == contactId) &&
                    (n.status != "snoozed" || (n.snoozedUntilMs ?: 0L) <= now)
            }
        }

    suspend fun canSendNudge(type: NudgeType, personKey: String, nowMs: Long = System.currentTimeMillis()): Boolean =
        withContext(Dispatchers.IO) {
            val key = "${type.key}::$personKey"
            val db = sqliteOrNull()?.readableDatabase
            val last = if (db == null) {
                memCooldowns[key]
            } else {
                db.rawQuery(
                    "SELECT last_sent_at_ms FROM shared_nudge_cooldowns WHERE cooldown_key = ? LIMIT 1",
                    arrayOf(key),
                ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
            }
            SharedHubLogic.isNudgeAllowedByCooldown(type, last, nowMs)
        }

    suspend fun saveNudge(nudge: SharedNudgeRow, personKey: String? = null): Result<SharedNudgeRow> =
        withContext(Dispatchers.IO) {
            runCatching {
                val type = NudgeType.fromKey(nudge.nudgeType)
                val now = System.currentTimeMillis()
                if (!personKey.isNullOrBlank()) {
                    require(canSendNudge(type, personKey, now)) {
                        "Cooldown active for ${type.label}. Please wait before sending again."
                    }
                }
                val stamped = nudge.copy(id = nudge.id.ifBlank { "nd_${UUID.randomUUID()}" }, createdAtMs = now)
                val db = sqliteOrNull()?.writableDatabase
                if (db == null) {
                    memNudges.removeAll { it.id == stamped.id }
                    memNudges.add(0, stamped)
                    if (!personKey.isNullOrBlank()) memCooldowns["${type.key}::$personKey"] = now
                    return@runCatching stamped
                }
                val cv = ContentValues().apply {
                    put("id", stamped.id)
                    put("nudge_type", stamped.nudgeType)
                    put("direction", stamped.direction)
                    put("group_id", stamped.groupId)
                    put("contact_id", stamped.contactId)
                    put("target_member_id", stamped.targetMemberId)
                    put("target_name", stamped.targetName)
                    put("sender_name", stamped.senderName)
                    put("entity_id", stamped.entityId)
                    put("entity_type", stamped.entityType)
                    put("tone", stamped.tone)
                    put("message", stamped.message)
                    put("status", stamped.status)
                    put("canned_reply", stamped.cannedReply)
                    if (stamped.snoozedUntilMs != null) put("snoozed_until_ms", stamped.snoozedUntilMs) else putNull("snoozed_until_ms")
                    put("created_at_ms", stamped.createdAtMs)
                }
                db.insertWithOnConflict("shared_nudges", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                if (!personKey.isNullOrBlank()) {
                    val cd = ContentValues().apply {
                        put("cooldown_key", "${type.key}::$personKey")
                        put("nudge_type", type.key)
                        put("person_key", personKey)
                        put("last_sent_at_ms", now)
                    }
                    db.insertWithOnConflict("shared_nudge_cooldowns", null, cd, SQLiteDatabase.CONFLICT_REPLACE)
                }
                RepoCache.invalidateAll()
                stamped
            }
        }

    suspend fun updateNudgeStatus(
        nudgeId: String,
        status: String,
        cannedReply: String? = null,
        snoozedUntilMs: Long? = null,
    ) = withContext(Dispatchers.IO) {
        val db = sqliteOrNull()?.writableDatabase
        if (db == null) {
            val idx = memNudges.indexOfFirst { it.id == nudgeId }
            if (idx >= 0) {
                memNudges[idx] = memNudges[idx].copy(
                    status = status,
                    cannedReply = cannedReply ?: memNudges[idx].cannedReply,
                    snoozedUntilMs = snoozedUntilMs,
                )
            }
            return@withContext
        }
        val cv = ContentValues().apply {
            put("status", status)
            if (cannedReply != null) put("canned_reply", cannedReply)
            if (snoozedUntilMs != null) put("snoozed_until_ms", snoozedUntilMs) else putNull("snoozed_until_ms")
        }
        db.update("shared_nudges", cv, "id = ?", arrayOf(nudgeId))
        RepoCache.invalidateAll()
    }

    // ── Notification prefs & offline queue ───────────────────────────────────────────────────────

    suspend fun getNotificationPref(scopeType: String, targetId: String): SharedNotificationPrefRow =
        withContext(Dispatchers.IO) {
            val key = "${scopeType}_$targetId"
            val db = sqliteOrNull()?.readableDatabase
                ?: return@withContext memNotifPrefs[key] ?: SharedNotificationPrefRow(key, scopeType, targetId)
            db.rawQuery("SELECT * FROM shared_notification_prefs WHERE scope_key = ? LIMIT 1", arrayOf(key)).use { c ->
                if (!c.moveToFirst()) return@withContext SharedNotificationPrefRow(key, scopeType, targetId)
                SharedNotificationPrefRow(
                    scopeKey = c.getString(c.getColumnIndexOrThrow("scope_key")),
                    scopeType = c.getString(c.getColumnIndexOrThrow("scope_type")),
                    targetId = c.getString(c.getColumnIndexOrThrow("target_id")),
                    muted = c.getInt(c.getColumnIndexOrThrow("muted")) != 0,
                    digestMode = c.getInt(c.getColumnIndexOrThrow("digest_mode")) != 0,
                    quietHoursEnabled = c.getInt(c.getColumnIndexOrThrow("quiet_hours_enabled")) != 0,
                    lastDigestSentAtMs = c.getLong(c.getColumnIndexOrThrow("last_digest_sent_at_ms")),
                    updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
                )
            }
        }

    suspend fun saveNotificationPref(pref: SharedNotificationPrefRow) = withContext(Dispatchers.IO) {
        val stamped = pref.copy(updatedAt = nowIso())
        val db = sqliteOrNull()?.writableDatabase
        if (db == null) {
            memNotifPrefs[stamped.scopeKey] = stamped
            return@withContext
        }
        val cv = ContentValues().apply {
            put("scope_key", stamped.scopeKey)
            put("scope_type", stamped.scopeType)
            put("target_id", stamped.targetId)
            put("muted", if (stamped.muted) 1 else 0)
            put("digest_mode", if (stamped.digestMode) 1 else 0)
            put("quiet_hours_enabled", if (stamped.quietHoursEnabled) 1 else 0)
            put("last_digest_sent_at_ms", stamped.lastDigestSentAtMs)
            put("updated_at", stamped.updatedAt)
        }
        db.insertWithOnConflict("shared_notification_prefs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun enqueueOfflineNotification(item: SharedQueuedNotificationRow) = withContext(Dispatchers.IO) {
        val db = sqliteOrNull()?.writableDatabase
        if (db == null) {
            memNotifQueue += item
            return@withContext
        }
        val cv = ContentValues().apply {
            put("id", item.id.ifBlank { "nq_${UUID.randomUUID()}" })
            put("scope_key", item.scopeKey)
            put("title", item.title)
            put("body", item.body)
            put("entity_type", item.entityType)
            put("entity_id", item.entityId)
            put("group_id", item.groupId)
            put("is_actionable", if (item.isActionable) 1 else 0)
            put("created_at_ms", item.createdAtMs)
        }
        db.insertWithOnConflict("shared_notification_queue", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Non-destructive read of everything still waiting in the offline/digest notification queue. */
    suspend fun listQueuedNotifications(): List<SharedQueuedNotificationRow> = withContext(Dispatchers.IO) {
        val db = sqliteOrNull()?.readableDatabase ?: return@withContext memNotifQueue.toList()
        val out = mutableListOf<SharedQueuedNotificationRow>()
        db.rawQuery("SELECT * FROM shared_notification_queue ORDER BY created_at_ms ASC", null).use { c ->
            while (c.moveToNext()) out += cursorToQueuedNotification(c)
        }
        out
    }

    private fun cursorToQueuedNotification(c: android.database.Cursor): SharedQueuedNotificationRow =
        SharedQueuedNotificationRow(
            id = c.getString(c.getColumnIndexOrThrow("id")),
            scopeKey = c.getString(c.getColumnIndexOrThrow("scope_key")),
            title = c.getString(c.getColumnIndexOrThrow("title")),
            body = c.getString(c.getColumnIndexOrThrow("body")),
            entityType = c.getColumnIndex("entity_type").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
            entityId = c.getColumnIndex("entity_id").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
            groupId = c.getColumnIndex("group_id").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
            isActionable = c.getInt(c.getColumnIndexOrThrow("is_actionable")) != 0,
            createdAtMs = c.getLong(c.getColumnIndexOrThrow("created_at_ms")),
        )

    suspend fun drainOfflineNotifications(scopeKey: String? = null): List<SharedQueuedNotificationRow> =
        withContext(Dispatchers.IO) {
            val db = sqliteOrNull()?.writableDatabase
            if (db == null) {
                val out = if (scopeKey == null) memNotifQueue.toList() else memNotifQueue.filter { it.scopeKey == scopeKey }
                if (scopeKey == null) memNotifQueue.clear() else memNotifQueue.removeAll { it.scopeKey == scopeKey }
                return@withContext out
            }
            val out = mutableListOf<SharedQueuedNotificationRow>()
            val sql = if (scopeKey == null) "SELECT * FROM shared_notification_queue ORDER BY created_at_ms ASC"
            else "SELECT * FROM shared_notification_queue WHERE scope_key = ? ORDER BY created_at_ms ASC"
            val args = if (scopeKey == null) null else arrayOf(scopeKey)
            db.rawQuery(sql, args).use { c ->
                while (c.moveToNext()) out += cursorToQueuedNotification(c)
            }
            if (out.isNotEmpty()) {
                if (scopeKey == null) db.delete("shared_notification_queue", null, null)
                else db.delete("shared_notification_queue", "scope_key = ?", arrayOf(scopeKey))
            }
            out
        }

    // ── Hub-linked Wallet Settings ───────────────────────────────────────────────────────────────

    suspend fun getWalletSettings(userId: String = currentUserId()): SharedWalletSettingsRow =
        withContext(Dispatchers.IO) {
            val db = sqliteOrNull()?.readableDatabase
                ?: return@withContext memWalletSettings[userId] ?: SharedWalletSettingsRow(userId = userId)
            db.rawQuery("SELECT * FROM shared_wallet_settings WHERE user_id = ? LIMIT 1", arrayOf(userId)).use { c ->
                if (!c.moveToFirst()) return@withContext SharedWalletSettingsRow(userId = userId)
                SharedWalletSettingsRow(
                    userId = c.getString(c.getColumnIndexOrThrow("user_id")),
                    defaultOutgoingWalletId = c.getColumnIndex("default_outgoing_wallet_id").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
                    defaultIncomingWalletId = c.getColumnIndex("default_incoming_wallet_id").let { if (it >= 0 && !c.isNull(it)) c.getString(it) else null },
                    mirrorEnabled = c.getInt(c.getColumnIndexOrThrow("mirror_enabled")) != 0,
                    updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
                )
            }
        }

    suspend fun saveWalletSettings(settings: SharedWalletSettingsRow) = withContext(Dispatchers.IO) {
        val stamped = settings.copy(updatedAt = nowIso())
        val db = sqliteOrNull()?.writableDatabase
        if (db == null) {
            memWalletSettings[stamped.userId] = stamped
            return@withContext
        }
        val cv = ContentValues().apply {
            put("user_id", stamped.userId)
            put("default_outgoing_wallet_id", stamped.defaultOutgoingWalletId)
            put("default_incoming_wallet_id", stamped.defaultIncomingWalletId)
            put("mirror_enabled", if (stamped.mirrorEnabled) 1 else 0)
            put("updated_at", stamped.updatedAt)
        }
        db.insertWithOnConflict("shared_wallet_settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }
}

package com.ezfinance.app.domain

import com.ezfinance.app.data.model.GroupBudgetRow
import com.ezfinance.app.data.model.GroupCategoryRow
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.NudgeType
import com.ezfinance.app.data.model.RecurringBillRow
import com.ezfinance.app.data.model.RecurringConfirmationRow
import com.ezfinance.app.data.model.SettleNudgeTone
import com.ezfinance.app.data.model.SettleScheduleMode
import com.ezfinance.app.data.model.SharedWalletSettingsRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.sync.GroupOp
import com.ezfinance.app.data.sync.GroupOpLogEngine
import com.ezfinance.app.data.sync.GroupOpType
import com.ezfinance.app.data.sync.RemoteGroupSyncApplier
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Pure Kotlin domain engine for all finalized Shared Hub rules:
 * - Locked default categories + group custom categories
 * - Isolated group budgets (group cap counts full expenses; per-person cap counts member share for alerts only)
 * - Opt-in capped carryover rollover (max 1× base cap)
 * - Budget thresholds: 50, 70, 80, 90, 100%
 * - Date-driven lifecycle (countdown, budget period fallback to monthly, settle-at-end, auto-archive)
 * - Settle-up schedule reminders (Manual / Monthly / At end / On due date; day before + due date)
 * - Recurring bills (3, 2, 1, 0 days before due date; stop at group end date; online confirm gating)
 * - Wallet precedence (per-group override > hub default)
 * - Expense filters & active badge count
 * - Nudge cooldowns, canned replies, 24h snooze, quiet hours 23:00–07:00, hourly digest
 * - Export payload generator (CSV / JSON with section checkboxes & date-range filter)
 */
object SharedHubLogic {

    val BUDGET_ALERT_THRESHOLDS: List<Int> = listOf(50, 70, 80, 90, 100)
    const val FIXED_SNOOZE_MS: Long = 24L * 3_600_000L
    const val DIGEST_WINDOW_MS: Long = 3_600_000L

    val CANNED_NUDGE_REPLIES: List<String> = listOf(
        "Paid just now",
        "Will settle tonight",
        "Sending tomorrow",
        "Let's check the split",
    )

    val DEFAULT_GROUP_CATEGORIES: List<GroupCategoryRow> = listOf(
        GroupCategoryRow(id = "default_general", groupId = "", name = "General", emoji = "🧾", isDefault = true),
        GroupCategoryRow(id = "default_food", groupId = "", name = "Food & Dining", emoji = "🍽️", isDefault = true),
        GroupCategoryRow(id = "default_travel", groupId = "", name = "Travel", emoji = "✈️", isDefault = true),
        GroupCategoryRow(id = "default_stay", groupId = "", name = "Stay", emoji = "🏨", isDefault = true),
        GroupCategoryRow(id = "default_groceries", groupId = "", name = "Groceries", emoji = "🛒", isDefault = true),
        GroupCategoryRow(id = "default_bills", groupId = "", name = "Bills", emoji = "⚡", isDefault = true),
        GroupCategoryRow(id = "default_transport", groupId = "", name = "Transport", emoji = "🚗", isDefault = true),
        GroupCategoryRow(id = "default_shopping", groupId = "", name = "Shopping", emoji = "🛍️", isDefault = true),
        GroupCategoryRow(id = "default_entertainment", groupId = "", name = "Entertainment", emoji = "🎬", isDefault = true),
        GroupCategoryRow(id = "default_health", groupId = "", name = "Health", emoji = "💊", isDefault = true),
        GroupCategoryRow(id = "default_other", groupId = "", name = "Other", emoji = "✨", isDefault = true),
    )

    fun mergedGroupCategories(customCategories: List<GroupCategoryRow>): List<GroupCategoryRow> =
        DEFAULT_GROUP_CATEGORIES + customCategories.filterNot { it.isDefault }

    // ── Dates & Lifecycle (R2) ───────────────────────────────────────────────────────────────────

    data class BudgetPeriod(
        val key: String,
        val start: LocalDate,
        val end: LocalDate,
        val isDateRangeScoped: Boolean,
        val label: String,
    )

    fun parseIsoDateOrNull(raw: String?): LocalDate? {
        if (raw.isNullOrBlank()) return null
        return runCatching { LocalDate.parse(raw.trim().take(10)) }.getOrNull()
    }

    /** Follows group start/end dates when configured; falls back to calendar month otherwise. */
    fun resolveBudgetPeriod(
        startDateIso: String?,
        endDateIso: String?,
        today: LocalDate = LocalDate.now(),
    ): BudgetPeriod {
        val start = parseIsoDateOrNull(startDateIso)
        val end = parseIsoDateOrNull(endDateIso)
        if (start != null && end != null && !end.isBefore(start)) {
            return BudgetPeriod(
                key = "range_${start}_${end}",
                start = start,
                end = end,
                isDateRangeScoped = true,
                label = "${formatShortDate(start)} – ${formatShortDate(end)}",
            )
        }
        val ym = YearMonth.from(today)
        return BudgetPeriod(
            key = ym.toString(),
            start = ym.atDay(1),
            end = ym.atEndOfMonth(),
            isDateRangeScoped = false,
            label = ym.format(DateTimeFormatter.ofPattern("MMM yyyy")),
        )
    }

    private fun formatShortDate(date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("d MMM"))

    enum class CountdownKind { UPCOMING, ACTIVE, ENDS_TODAY, ENDED }

    data class GroupCountdown(
        val kind: CountdownKind,
        val days: Long,
        val label: String,
    )

    fun computeGroupCountdown(
        startDateIso: String?,
        endDateIso: String?,
        today: LocalDate = LocalDate.now(),
    ): GroupCountdown? {
        val start = parseIsoDateOrNull(startDateIso)
        val end = parseIsoDateOrNull(endDateIso)
        if (start == null && end == null) return null
        if (start != null && today.isBefore(start)) {
            val days = ChronoUnit.DAYS.between(today, start)
            return GroupCountdown(CountdownKind.UPCOMING, days, if (days == 1L) "Starts tomorrow" else "Starts in $days days")
        }
        if (end != null) {
            return when {
                today.isEqual(end) -> GroupCountdown(CountdownKind.ENDS_TODAY, 0, "Ends today")
                today.isBefore(end) -> {
                    val days = ChronoUnit.DAYS.between(today, end)
                    GroupCountdown(CountdownKind.ACTIVE, days, if (days == 1L) "1 day left" else "$days days left")
                }
                else -> {
                    val days = ChronoUnit.DAYS.between(end, today)
                    GroupCountdown(CountdownKind.ENDED, days, if (days == 1L) "Ended yesterday" else "Ended $days days ago")
                }
            }
        }
        val elapsed = ChronoUnit.DAYS.between(start!!, today)
        return GroupCountdown(CountdownKind.ACTIVE, elapsed, "Day ${elapsed + 1}")
    }

    fun shouldPromptSettleAtEnd(
        endDateIso: String?,
        archived: Boolean,
        endPromptDismissed: Boolean,
        hasOpenBalances: Boolean,
        today: LocalDate = LocalDate.now(),
    ): Boolean {
        if (archived || endPromptDismissed || !hasOpenBalances) return false
        val end = parseIsoDateOrNull(endDateIso) ?: return false
        return !today.isBefore(end)
    }

    fun shouldAutoArchiveAtEnd(
        endDateIso: String?,
        autoArchiveAtEnd: Boolean,
        archived: Boolean,
        today: LocalDate = LocalDate.now(),
    ): Boolean {
        if (!autoArchiveAtEnd || archived) return false
        val end = parseIsoDateOrNull(endDateIso) ?: return false
        return today.isAfter(end)
    }

    // ── Settle-up schedule reminders ─────────────────────────────────────────────────────────────

    data class DueReminder(
        val key: String,
        val dueDate: LocalDate,
        val daysBefore: Int, // 1 = day before, 0 = on due date
        val title: String,
        val body: String,
    )

    fun computeNextSettleDueDate(
        scheduleKey: String?,
        dayOfMonth: Int,
        groupEndDateIso: String?,
        explicitDueDateIso: String?,
        today: LocalDate = LocalDate.now(),
    ): LocalDate? = when (SettleScheduleMode.fromKey(scheduleKey)) {
        SettleScheduleMode.MANUAL -> null
        SettleScheduleMode.AT_END -> parseIsoDateOrNull(groupEndDateIso)
        SettleScheduleMode.ON_DUE_DATE -> parseIsoDateOrNull(explicitDueDateIso)
        SettleScheduleMode.MONTHLY -> {
            val safeDay = dayOfMonth.coerceIn(1, 28)
            val thisMonth = YearMonth.from(today).atDay(safeDay)
            if (!today.isAfter(thisMonth)) thisMonth else YearMonth.from(today).plusMonths(1).atDay(safeDay)
        }
    }

    /** Returns day-before (1) or due-date (0) reminders due today for a group's settle-up schedule. */
    fun computeSettleRemindersDueToday(
        groupId: String,
        groupName: String,
        scheduleKey: String?,
        dayOfMonth: Int,
        groupEndDateIso: String?,
        explicitDueDateIso: String?,
        today: LocalDate = LocalDate.now(),
    ): List<DueReminder> {
        val due = computeNextSettleDueDate(scheduleKey, dayOfMonth, groupEndDateIso, explicitDueDateIso, today) ?: return emptyList()
        val diff = ChronoUnit.DAYS.between(today, due).toInt()
        if (diff != 0 && diff != 1) return emptyList()
        val key = "settle_${groupId}_${due}_d$diff"
        val body = if (diff == 0) "Today is settle-up day for $groupName." else "Settle-up for $groupName is due tomorrow."
        return listOf(DueReminder(key, due, diff, "Settle up · $groupName", body))
    }

    // ── Isolated Group Budgets (R7) ──────────────────────────────────────────────────────────────

    data class PeriodSpendBar(
        val periodKey: String,
        val label: String,
        val spentMinor: Long,
        val capMinor: Long,
    )

    data class GroupBudgetStatus(
        val period: BudgetPeriod,
        val baseCapMinor: Long,
        val rolloverCarryoverMinor: Long,
        val effectiveCapMinor: Long,
        val spentMinor: Long,
        val progress: Float,
        val pct: Int,
        val crossedThresholds: List<Int>,
        val perPersonAlerts: Map<String, List<Int>>, // memberId -> crossed thresholds (alerts only)
        val history: List<PeriodSpendBar>,
    )

    /** Compute capped carryover rollover: unspent previous period capped at 1× base cap. */
    fun computeCarryoverMinor(
        baseCapMinor: Long,
        previousPeriodSpentMinor: Long,
        rolloverEnabled: Boolean,
    ): Long {
        if (!rolloverEnabled || baseCapMinor <= 0L) return 0L
        val unspent = (baseCapMinor - previousPeriodSpentMinor).coerceAtLeast(0L)
        return min(unspent, baseCapMinor)
    }

    fun crossedThresholds(spentMinor: Long, capMinor: Long): List<Int> {
        if (capMinor <= 0L || spentMinor <= 0L) return emptyList()
        val pct = (spentMinor * 100.0) / capMinor.toDouble()
        return BUDGET_ALERT_THRESHOLDS.filter { pct + 1e-6 >= it }
    }

    fun computeGroupBudgetStatus(
        budget: GroupBudgetRow,
        expenses: List<SplitExpenseRow>,
        shares: List<SplitShareRow>,
        startDateIso: String?,
        endDateIso: String?,
        today: LocalDate = LocalDate.now(),
    ): GroupBudgetStatus {
        val period = resolveBudgetPeriod(startDateIso, endDateIso, today)
        val baseCurrency = budget.baseCurrency.uppercase()
        val activeExpenses = expenses.filter { it.deletedAt == null && it.currency.equals(baseCurrency, ignoreCase = true) }

        fun expenseMinor(e: SplitExpenseRow): Long =
            e.amountMinor ?: CurrencySpec.toMinorUnits(e.amount, e.currency)

        fun inRange(e: SplitExpenseRow, s: LocalDate, end: LocalDate): Boolean {
            val d = parseIsoDateOrNull(e.date) ?: return false
            return !d.isBefore(s) && !d.isAfter(end)
        }

        // Group cap counts EVERY expense in full (even subset splits)
        val periodExpenses = activeExpenses.filter { inRange(it, period.start, period.end) }
        val spentMinor = periodExpenses.sumOf(::expenseMinor)

        val baseCap = (budget.groupCapMinor ?: 0L).coerceAtLeast(0L)
        val carryover = if (budget.rolloverEnabled && !period.isDateRangeScoped && baseCap > 0L) {
            val prevYm = YearMonth.from(period.start).minusMonths(1)
            val prevSpent = activeExpenses
                .filter { inRange(it, prevYm.atDay(1), prevYm.atEndOfMonth()) }
                .sumOf(::expenseMinor)
            computeCarryoverMinor(baseCap, prevSpent, rolloverEnabled = true)
        } else {
            budget.lastRolloverCarryoverMinor.coerceAtLeast(0L)
        }
        val effectiveCap = baseCap + carryover
        val progress = if (effectiveCap > 0L) (spentMinor.toFloat() / effectiveCap.toFloat()).coerceIn(0f, 1.5f) else 0f
        val pct = if (effectiveCap > 0L) ((spentMinor * 100.0) / effectiveCap.toDouble()).roundToLong().toInt() else 0

        // Per-person cap charges each member ONLY their share (alerts only; no per-person rows in UI)
        val perPersonAlerts = mutableMapOf<String, List<Int>>()
        val ppCap = budget.perPersonCapMinor ?: 0L
        if (ppCap > 0L) {
            val periodExpenseIds = periodExpenses.mapTo(mutableSetOf()) { it.id }
            val shareByMember = mutableMapOf<String, Long>()
            shares.filter { it.splitExpenseId in periodExpenseIds && it.currency.equals(baseCurrency, ignoreCase = true) }
                .forEach { sh ->
                    val key = sh.userId ?: sh.groupMemberId ?: return@forEach
                    val m = sh.shareAmountMinor ?: CurrencySpec.toMinorUnits(sh.shareAmount, sh.currency)
                    shareByMember[key] = (shareByMember[key] ?: 0L) + m
                }
            shareByMember.forEach { (memberId, mSpent) ->
                val hit = crossedThresholds(mSpent, ppCap)
                if (hit.isNotEmpty()) perPersonAlerts[memberId] = hit
            }
        }

        // History bars vs cap (current period + up to 5 previous periods for monthly groups)
        val history = if (period.isDateRangeScoped) {
            listOf(PeriodSpendBar(period.key, period.label, spentMinor, effectiveCap))
        } else {
            val curYm = YearMonth.from(period.start)
            (5 downTo 0).map { back ->
                val ym = curYm.minusMonths(back.toLong())
                val s = activeExpenses.filter { inRange(it, ym.atDay(1), ym.atEndOfMonth()) }.sumOf(::expenseMinor)
                PeriodSpendBar(
                    periodKey = ym.toString(),
                    label = ym.format(DateTimeFormatter.ofPattern("MMM")),
                    spentMinor = s,
                    capMinor = if (back == 0) effectiveCap else baseCap,
                )
            }
        }

        return GroupBudgetStatus(
            period = period,
            baseCapMinor = baseCap,
            rolloverCarryoverMinor = carryover,
            effectiveCapMinor = effectiveCap,
            spentMinor = spentMinor,
            progress = progress,
            pct = pct,
            crossedThresholds = crossedThresholds(spentMinor, effectiveCap),
            perPersonAlerts = perPersonAlerts,
            history = history,
        )
    }

    // ── Recurring bills (R4) ─────────────────────────────────────────────────────────────────────

    /** Returns reminder days-before offset (3, 2, 1, or 0) due today, or null. Stops at group end date. */
    fun recurringReminderOffsetDueToday(
        bill: RecurringBillRow,
        groupEndDateIso: String?,
        today: LocalDate = LocalDate.now(),
    ): Int? {
        if (!bill.active) return null
        val due = parseIsoDateOrNull(bill.nextDueDate) ?: return null
        val groupEnd = parseIsoDateOrNull(groupEndDateIso)
        if (groupEnd != null && due.isAfter(groupEnd)) return null
        val diff = ChronoUnit.DAYS.between(today, due).toInt()
        return diff.takeIf { it in 0..3 }
    }

    fun nextRecurringDueDate(bill: RecurringBillRow, groupEndDateIso: String?): LocalDate? {
        val current = parseIsoDateOrNull(bill.nextDueDate) ?: return null
        val next = when (bill.intervalKind.lowercase()) {
            "weekly" -> current.plusWeeks(1)
            "custom" -> current.plusDays(bill.customIntervalDays.coerceAtLeast(1).toLong())
            else -> current.plusMonths(1)
        }
        val groupEnd = parseIsoDateOrNull(groupEndDateIso)
        return if (groupEnd != null && next.isAfter(groupEnd)) null else next
    }

    /** Online groups require all active members to confirm; placeholder members auto-confirm (R4). */
    fun unconfirmedActiveMembers(
        isOnlineGroup: Boolean,
        splitMembers: List<GroupMemberRow>,
        confirmations: List<RecurringConfirmationRow>,
    ): List<GroupMemberRow> {
        if (!isOnlineGroup) return emptyList()
        val confirmedIds = confirmations.filter { it.confirmed || it.autoConfirmed }.mapTo(mutableSetOf()) { it.memberId }
        return splitMembers.filter { member ->
            member.status == "active" && member.id !in confirmedIds && (member.userId == null || member.userId !in confirmedIds)
        }
    }

    fun canPostRecurringExpense(
        isOnlineGroup: Boolean,
        splitMembers: List<GroupMemberRow>,
        confirmations: List<RecurringConfirmationRow>,
    ): Boolean = unconfirmedActiveMembers(isOnlineGroup, splitMembers, confirmations).isEmpty()

    // ── Wallets precedence ───────────────────────────────────────────────────────────────────────

    fun resolveEffectiveWalletId(
        isOutgoing: Boolean,
        groupWalletOutOverrideId: String?,
        groupWalletInOverrideId: String?,
        hubSettings: SharedWalletSettingsRow?,
    ): String? {
        val override = if (isOutgoing) groupWalletOutOverrideId else groupWalletInOverrideId
        if (!override.isNullOrBlank()) return override
        return if (isOutgoing) hubSettings?.defaultOutgoingWalletId else hubSettings?.defaultIncomingWalletId
    }

    // ── Expense Filters (R10) ────────────────────────────────────────────────────────────────────

    data class GroupExpenseFilter(
        val inlineMode: String = "all", // "all" | "you_paid" | "you_owe"
        val memberId: String? = null,
        val category: String? = null,
        val dateFrom: String? = null,
        val dateTo: String? = null,
        val paidByMemberId: String? = null,
        val currency: String? = null,
        val expenseType: String? = null, // "equal" | "exact" | "percent" | "shares"
        val minAmount: Double? = null,
        val maxAmount: Double? = null,
        val searchQuery: String = "",
    ) {
        /** Number of active sheet filters shown as badge on the Filters button. */
        val activeSheetFilterCount: Int
            get() = listOfNotNull(
                memberId?.takeIf { it.isNotBlank() },
                category?.takeIf { it.isNotBlank() },
                dateFrom?.takeIf { it.isNotBlank() } ?: dateTo?.takeIf { it.isNotBlank() },
                paidByMemberId?.takeIf { it.isNotBlank() },
                currency?.takeIf { it.isNotBlank() },
                expenseType?.takeIf { it.isNotBlank() },
                if (minAmount != null || maxAmount != null) "amt" else null,
                searchQuery.trim().takeIf { it.isNotEmpty() },
            ).size
    }

    fun filterGroupExpenses(
        expenses: List<SplitExpenseRow>,
        shares: List<SplitShareRow>,
        filter: GroupExpenseFilter,
        currentUserId: String,
    ): List<SplitExpenseRow> {
        val sharesByExpense = shares.groupBy { it.splitExpenseId }
        val fromDate = parseIsoDateOrNull(filter.dateFrom)
        val toDate = parseIsoDateOrNull(filter.dateTo)
        val q = filter.searchQuery.trim().lowercase()
        return expenses.filter { e ->
            if (e.deletedAt != null) return@filter false
            val eShares = sharesByExpense[e.id].orEmpty()
            val myShare = eShares.firstOrNull { it.userId == currentUserId }
            val matchesInline = when (filter.inlineMode) {
                "you_paid" -> e.payerUserId == currentUserId || (myShare?.paidAmount ?: 0.0) > 0.0
                "you_owe" -> myShare != null && (myShare.shareAmount - myShare.paidAmount) > 0.005
                else -> true
            }
            if (!matchesInline) return@filter false
            if (!filter.memberId.isNullOrBlank()) {
                val hasMember = e.payerUserId == filter.memberId || eShares.any {
                    it.userId == filter.memberId || it.groupMemberId == filter.memberId
                }
                if (!hasMember) return@filter false
            }
            if (!filter.category.isNullOrBlank() && !e.categoryId.equals(filter.category, ignoreCase = true)) {
                return@filter false
            }
            val eDate = parseIsoDateOrNull(e.date)
            if (fromDate != null && (eDate == null || eDate.isBefore(fromDate))) return@filter false
            if (toDate != null && (eDate == null || eDate.isAfter(toDate))) return@filter false
            if (!filter.paidByMemberId.isNullOrBlank()) {
                val paid = e.payerUserId == filter.paidByMemberId || eShares.any {
                    (it.userId == filter.paidByMemberId || it.groupMemberId == filter.paidByMemberId) && it.paidAmount > 0.0
                }
                if (!paid) return@filter false
            }
            if (!filter.currency.isNullOrBlank() && !e.currency.equals(filter.currency, ignoreCase = true)) {
                return@filter false
            }
            if (!filter.expenseType.isNullOrBlank() && !e.splitRule.equals(filter.expenseType, ignoreCase = true)) {
                return@filter false
            }
            if (filter.minAmount != null && e.amount < filter.minAmount) return@filter false
            if (filter.maxAmount != null && e.amount > filter.maxAmount) return@filter false
            if (q.isNotEmpty()) {
                val hit = e.title.lowercase().contains(q) ||
                    (e.notes?.lowercase()?.contains(q) == true) ||
                    (e.categoryId?.lowercase()?.contains(q) == true)
                if (!hit) return@filter false
            }
            true
        }
    }

    // ── Nudges & Notification Policy ─────────────────────────────────────────────────────────────

    private val pushJson = Json { ignoreUnknownKeys = true }

    /** Returns the lowercased 64-char hex pubkey, or null when [raw] is not a valid pubkey. */
    fun normalizePubKeyHex(raw: String?): String? {
        val clean = raw?.trim()?.lowercase() ?: return null
        if (clean.length != 64) return null
        return clean.takeIf { s -> s.all { it in '0'..'9' || it in 'a'..'f' } }
    }

    /** For 1:1 direct groups: the single approved pubkey that isn't mine. */
    fun resolveSinglePeerPubKey(approvedMemberPubKeys: List<String>, myPubKeyHex: String): String? {
        val me = myPubKeyHex.trim().lowercase()
        return approvedMemberPubKeys
            .mapNotNull { normalizePubKeyHex(it) }
            .filter { it != me }
            .distinct()
            .singleOrNull()
    }

    /**
     * Resolves a group member's push pubkey:
     * 1) A 64-hex `userId` (cloud/linked identity) when present and not me.
     * 2) The author pubkey of the member's `CLAIM_MEMBER` op (the joining device's identity).
     * 3) A snapshot `MemberPayload.pubKeyHex`, when present.
     */
    fun resolveMemberPubKey(
        memberId: String,
        memberUserId: String?,
        ops: List<GroupOp>,
        approvedMemberPubKeys: List<String>,
        myPubKeyHex: String,
    ): String? {
        val me = myPubKeyHex.trim().lowercase()
        normalizePubKeyHex(memberUserId)?.takeIf { it != me }?.let { return it }
        if (memberId.isBlank()) return null
        val approved = approvedMemberPubKeys.mapNotNull { normalizePubKeyHex(it) }.toSet()
        val claimAuthor = ops.asReversed().asSequence()
            .filter { it.opType == GroupOpType.CLAIM_MEMBER.key }
            .mapNotNull { op ->
                val payloadMemberId = runCatching {
                    pushJson.decodeFromString<RemoteGroupSyncApplier.RemoteMemberDto>(op.payloadJson).memberId
                }.getOrNull()
                if (payloadMemberId != memberId) return@mapNotNull null
                normalizePubKeyHex(op.authorPubKey)
            }
            .firstOrNull { it != me && (approved.isEmpty() || it in approved) }
        if (claimAuthor != null) return claimAuthor
        return ops.asReversed().asSequence()
            .filter { it.opType == GroupOpType.SNAPSHOT.key }
            .mapNotNull { op ->
                runCatching {
                    pushJson.decodeFromString<GroupOpLogEngine.SnapshotPayload>(op.payloadJson)
                }.getOrNull()?.members?.firstOrNull { it.memberId == memberId }?.pubKeyHex
            }
            .mapNotNull { normalizePubKeyHex(it) }
            .firstOrNull { it != me }
    }

    /** Maps an incoming remote sync op type to its fixed automatic nudge type (null = no notification). */
    fun activityNudgeTypeForOp(opType: String?): NudgeType? = when (GroupOpType.fromKey(opType.orEmpty())) {
        GroupOpType.ADD_EXPENSE, GroupOpType.EDIT_EXPENSE, GroupOpType.VOID_EXPENSE -> NudgeType.EXPENSE_ADDED
        GroupOpType.ADD_SETTLEMENT -> NudgeType.SETTLEMENT_RECORDED
        GroupOpType.ADD_MEMBER, GroupOpType.CLAIM_MEMBER -> NudgeType.MEMBER_JOINED
        GroupOpType.REMOVE_MEMBER -> NudgeType.MEMBER_LEFT
        GroupOpType.ADD_COMMENT -> NudgeType.COMMENT_REPLY
        GroupOpType.BUDGET_UPDATE -> NudgeType.BUDGET_ALERT
        GroupOpType.RECURRING_UPDATE -> NudgeType.RECURRING_BILL_ALERT
        else -> null
    }

    fun buildFixedNudgeMessage(
        type: NudgeType,
        tone: SettleNudgeTone = SettleNudgeTone.FRIENDLY,
        groupName: String = "",
        dayWord: String = "today",
    ): String = when (type) {
        NudgeType.SETTLE_UP -> when (tone) {
            SettleNudgeTone.FRIENDLY -> "Friendly reminder to settle up in ${groupName.ifBlank { "our group" }} when you have a moment!"
            SettleNudgeTone.NEUTRAL -> "Reminder: you have an open balance to settle in ${groupName.ifBlank { "our group" }}."
            SettleNudgeTone.FIRM -> "Please settle your pending balance in ${groupName.ifBlank { "our group" }} soon."
        }
        NudgeType.MISSING_EXPENSE -> "You haven't added your share of $dayWord's expenses yet."
        NudgeType.PAYMENT_CONFIRMATION -> "Please confirm your recent payment in ${groupName.ifBlank { "our group" }}."
        NudgeType.APPROVAL_REQUEST -> "An update in ${groupName.ifBlank { "our group" }} is waiting for your approval."
        NudgeType.EXPENSE_ADDED -> "New expense added in ${groupName.ifBlank { "our group" }}."
        NudgeType.SETTLEMENT_RECORDED -> "Settlement recorded in ${groupName.ifBlank { "our group" }}."
        NudgeType.MEMBER_JOINED -> "A new member joined ${groupName.ifBlank { "our group" }}."
        NudgeType.MEMBER_LEFT -> "A member left ${groupName.ifBlank { "our group" }}."
        NudgeType.COMMENT_REPLY -> "New comment in ${groupName.ifBlank { "our group" }}."
        NudgeType.GROUP_ENDED -> "${groupName.ifBlank { "Your group" }} has reached its end date."
        NudgeType.BUDGET_ALERT -> "${groupName.ifBlank { "Group" }} reached a budget threshold."
        NudgeType.RECURRING_BILL_ALERT -> "Recurring bill confirmation needed in ${groupName.ifBlank { "our group" }}."
    }

    fun isNudgeAllowedByCooldown(
        type: NudgeType,
        lastSentAtMs: Long?,
        nowMs: Long,
    ): Boolean {
        if (lastSentAtMs == null || lastSentAtMs <= 0L) return true
        if (type.oncePerLifetime) return false
        return (nowMs - lastSentAtMs) >= type.cooldownMs
    }

    /** Quiet hours apply strictly to 23:00–07:00 for actionable nudges; activity notifications are instant. */
    fun isInQuietHours(localTime: LocalTime, isActionable: Boolean, quietHoursEnabled: Boolean): Boolean {
        if (!isActionable || !quietHoursEnabled) return false
        return localTime >= LocalTime.of(23, 0) || localTime < LocalTime.of(7, 0)
    }

    fun shouldSendDigestNow(digestMode: Boolean, lastDigestSentAtMs: Long, nowMs: Long): Boolean =
        !digestMode || (nowMs - lastDigestSentAtMs) >= DIGEST_WINDOW_MS

    // ── Export options & formatter (R13) ─────────────────────────────────────────────────────────

    data class GroupExportOptions(
        val format: String = "csv", // "csv" | "json" | "ezgroup"
        val includeExpenses: Boolean = true,
        val includeSettlements: Boolean = true,
        val includeMembers: Boolean = true,
        val includeCategories: Boolean = true,
        val includeSettings: Boolean = true,
        val includeReceipts: Boolean = true,
        val dateFrom: String? = null,
        val dateTo: String? = null,
    )

    fun exportGroupCsv(
        summary: GroupSummary,
        categories: List<GroupCategoryRow>,
        options: GroupExportOptions,
    ): String {
        val from = parseIsoDateOrNull(options.dateFrom)
        val to = parseIsoDateOrNull(options.dateTo)
        fun inDate(raw: String): Boolean {
            val d = parseIsoDateOrNull(raw) ?: return true
            return (from == null || !d.isBefore(from)) && (to == null || !d.isAfter(to))
        }
        fun esc(s: String): String = "\"${s.replace("\"", "\"\"")}\""
        val sb = StringBuilder()
        sb.appendLine("section,id,title_or_name,amount,currency,date,extra")
        if (options.includeExpenses) {
            summary.expenses.filter { it.deletedAt == null && inDate(it.date) }.forEach { e ->
                sb.appendLine("expense,${esc(e.id)},${esc(e.title)},${e.amount},${e.currency},${e.date},${esc(e.categoryId.orEmpty())}")
            }
        }
        if (options.includeSettlements) {
            summary.settlements.filter { it.deletedAt == null && inDate(it.date) }.forEach { s ->
                sb.appendLine("settlement,${esc(s.id)},${esc("${s.fromUserId}->${s.toUserId}")},${s.amount},${s.currency},${s.date},${esc(s.method)}")
            }
        }
        if (options.includeMembers) {
            summary.members.forEach { m ->
                sb.appendLine("member,${esc(m.id)},${esc(m.displayName)},0,${summary.currency},,${esc(m.status)}")
            }
        }
        if (options.includeCategories) {
            categories.forEach { c ->
                sb.appendLine("category,${esc(c.id)},${esc(c.name)},0,${summary.currency},,${esc(if (c.isDefault) "default" else "custom")}")
            }
        }
        if (options.includeSettings) {
            sb.appendLine("setting,type,${esc(summary.groupType)},0,${summary.currency},,${esc("schedule=${summary.settleSchedule}")}")
        }
        if (options.includeReceipts) {
            summary.expenses.filter { it.deletedAt == null && inDate(it.date) && !it.notes.isNullOrBlank() }.forEach { e ->
                sb.appendLine("receipt_note,${esc(e.id)},${esc(e.title)},${e.amount},${e.currency},${e.date},${esc(e.notes.orEmpty())}")
            }
        }
        return sb.toString()
    }

    fun exportGroupJson(
        summary: GroupSummary,
        categories: List<GroupCategoryRow>,
        budget: GroupBudgetRow?,
        options: GroupExportOptions,
    ): String {
        val from = parseIsoDateOrNull(options.dateFrom)
        val to = parseIsoDateOrNull(options.dateTo)
        fun inDate(raw: String): Boolean {
            val d = parseIsoDateOrNull(raw) ?: return true
            return (from == null || !d.isBefore(from)) && (to == null || !d.isAfter(to))
        }
        return buildJsonObject {
            put("groupId", summary.id)
            put("groupName", summary.name)
            put("currency", summary.currency)
            if (options.includeExpenses) {
                put("expenses", buildJsonArray {
                    summary.expenses.filter { it.deletedAt == null && inDate(it.date) }.forEach { e ->
                        add(buildJsonObject {
                            put("id", e.id); put("title", e.title); put("amount", e.amount)
                            put("currency", e.currency); put("date", e.date); put("category", e.categoryId.orEmpty())
                        })
                    }
                })
            }
            if (options.includeSettlements) {
                put("settlements", buildJsonArray {
                    summary.settlements.filter { it.deletedAt == null && inDate(it.date) }.forEach { s ->
                        add(buildJsonObject {
                            put("id", s.id); put("from", s.fromUserId); put("to", s.toUserId)
                            put("amount", s.amount); put("currency", s.currency); put("date", s.date); put("method", s.method)
                        })
                    }
                })
            }
            if (options.includeMembers) {
                put("members", buildJsonArray {
                    summary.members.forEach { m ->
                        add(buildJsonObject { put("id", m.id); put("name", m.displayName); put("status", m.status) })
                    }
                })
            }
            if (options.includeCategories) {
                put("categories", buildJsonArray {
                    categories.forEach { c ->
                        add(buildJsonObject { put("id", c.id); put("name", c.name); put("emoji", c.emoji); put("isDefault", c.isDefault) })
                    }
                })
            }
            if (options.includeSettings) {
                put("settings", buildJsonObject {
                    put("groupType", summary.groupType)
                    put("startDate", summary.startDate.orEmpty())
                    put("endDate", summary.endDate.orEmpty())
                    put("settleSchedule", summary.settleSchedule)
                    put("autoArchiveAtEnd", summary.autoArchiveAtEnd)
                    put("simplifyDebts", summary.simplifyDebts)
                    budget?.let {
                        put("groupCapMinor", it.groupCapMinor ?: 0L)
                        put("perPersonCapMinor", it.perPersonCapMinor ?: 0L)
                        put("rolloverEnabled", it.rolloverEnabled)
                    }
                })
            }
        }.toString()
    }
}

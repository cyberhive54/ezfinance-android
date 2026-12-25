package com.ezfinance.app

import com.ezfinance.app.data.model.GroupBudgetRow
import com.ezfinance.app.data.model.GroupCategoryRow
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.model.NudgeType
import com.ezfinance.app.data.model.RecurringBillRow
import com.ezfinance.app.data.model.RecurringConfirmationRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SharedGroupType
import com.ezfinance.app.data.model.SharedWalletSettingsRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.sync.GroupOpLogEngine
import com.ezfinance.app.data.sync.NostrCrypto
import com.ezfinance.app.domain.SharedHubLogic
import com.ezfinance.app.ui.feature.shared.GroupSortOption
import com.ezfinance.app.ui.feature.shared.PeopleSortOption
import com.ezfinance.app.ui.feature.shared.PersonRowModel
import com.ezfinance.app.ui.feature.shared.filterAndSortGroups
import com.ezfinance.app.ui.feature.shared.filterAndSortPeople
import com.ezfinance.app.ui.feature.shared.findExactPlaceholderMatch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class SharedHubV8LogicTest {

    // 1. Group budget math
    @Test
    fun groupBudget_countsFullExpenses_shareOnlyPerPerson_thresholds_andCappedRollover() {
        val today = LocalDate.of(2026, 6, 15)
        // Carryover capped at 1× base cap
        assertEquals(10_000L, SharedHubLogic.computeCarryoverMinor(10_000L, 0L, rolloverEnabled = true))
        assertEquals(3_000L, SharedHubLogic.computeCarryoverMinor(10_000L, 7_000L, rolloverEnabled = true))
        assertEquals(0L, SharedHubLogic.computeCarryoverMinor(10_000L, 12_000L, rolloverEnabled = true))
        assertEquals(0L, SharedHubLogic.computeCarryoverMinor(10_000L, 0L, rolloverEnabled = false))

        // Thresholds 50/70/80/90/100%
        assertEquals(listOf(50, 70, 80), SharedHubLogic.crossedThresholds(8_000L, 10_000L))
        assertEquals(listOf(50, 70, 80, 90, 100), SharedHubLogic.crossedThresholds(10_500L, 10_000L))

        val budget = GroupBudgetRow(
            groupId = "g1",
            baseCurrency = "INR",
            groupCapMinor = 10_000L, // 100.00
            perPersonCapMinor = 5_000L, // 50.00
            rolloverEnabled = true,
        )
        // Previous month had 40.00 spent -> unspent 60.00 -> carryover 60.00 -> effective cap 160.00
        val prevExp = SplitExpenseRow(id = "e0", groupId = "g1", title = "Prev", amount = 40.0, amountMinor = 4_000L, currency = "INR", date = "2026-05-10", payerUserId = "u1")
        // Current month full expense = 100.00 (counts in full for group cap)
        val curExp = SplitExpenseRow(id = "e1", groupId = "g1", title = "Dinner", amount = 100.0, amountMinor = 10_000L, currency = "INR", date = "2026-06-12", payerUserId = "u1")
        val shares = listOf(
            SplitShareRow(id = "s1", splitExpenseId = "e1", groupId = "g1", userId = "u1", shareAmount = 45.0, shareAmountMinor = 4_500L, paidAmount = 100.0, currency = "INR"),
            SplitShareRow(id = "s2", splitExpenseId = "e1", groupId = "g1", userId = "u2", shareAmount = 55.0, shareAmountMinor = 5_500L, paidAmount = 0.0, currency = "INR"),
        )

        val monthlyStatus = SharedHubLogic.computeGroupBudgetStatus(budget, listOf(prevExp, curExp), shares, null, null, today)
        assertFalse(monthlyStatus.period.isDateRangeScoped)
        assertEquals(6_000L, monthlyStatus.rolloverCarryoverMinor)
        assertEquals(16_000L, monthlyStatus.effectiveCapMinor)
        assertEquals(10_000L, monthlyStatus.spentMinor)
        assertEquals(listOf(50), monthlyStatus.crossedThresholds) // 62.5%
        // Per-person: u1 has 45/50 (90%), u2 has 55/50 (110%)
        assertEquals(listOf(50, 70, 80, 90), monthlyStatus.perPersonAlerts["u1"])
        assertEquals(listOf(50, 70, 80, 90, 100), monthlyStatus.perPersonAlerts["u2"])

        // Date-range scoped overrides monthly fallback
        val rangedStatus = SharedHubLogic.computeGroupBudgetStatus(
            budget.copy(rolloverEnabled = false),
            listOf(prevExp, curExp),
            shares,
            "2026-06-10",
            "2026-06-20",
            today,
        )
        assertTrue(rangedStatus.period.isDateRangeScoped)
        assertEquals(10_000L, rangedStatus.spentMinor)
        assertEquals(1, rangedStatus.history.size)
    }

    // 2. Date lifecycle
    @Test
    fun dateLifecycle_countdown_settlePrompt_andAutoArchive() {
        val today = LocalDate.of(2026, 6, 15)
        assertEquals(
            SharedHubLogic.CountdownKind.UPCOMING,
            SharedHubLogic.computeGroupCountdown("2026-06-20", "2026-06-25", today)?.kind,
        )
        assertEquals(
            SharedHubLogic.CountdownKind.ACTIVE,
            SharedHubLogic.computeGroupCountdown("2026-06-10", "2026-06-20", today)?.kind,
        )
        assertEquals(
            SharedHubLogic.CountdownKind.ENDS_TODAY,
            SharedHubLogic.computeGroupCountdown("2026-06-10", "2026-06-15", today)?.kind,
        )
        assertEquals(
            SharedHubLogic.CountdownKind.ENDED,
            SharedHubLogic.computeGroupCountdown("2026-06-01", "2026-06-10", today)?.kind,
        )

        assertTrue(SharedHubLogic.shouldPromptSettleAtEnd("2026-06-15", archived = false, endPromptDismissed = false, hasOpenBalances = true, today = today))
        assertFalse(SharedHubLogic.shouldPromptSettleAtEnd("2026-06-16", archived = false, endPromptDismissed = false, hasOpenBalances = true, today = today))
        assertFalse(SharedHubLogic.shouldPromptSettleAtEnd("2026-06-10", archived = false, endPromptDismissed = true, hasOpenBalances = true, today = today))

        assertTrue(SharedHubLogic.shouldAutoArchiveAtEnd("2026-06-14", autoArchiveAtEnd = true, archived = false, today = today))
        assertFalse(SharedHubLogic.shouldAutoArchiveAtEnd("2026-06-15", autoArchiveAtEnd = true, archived = false, today = today))
        assertFalse(SharedHubLogic.shouldAutoArchiveAtEnd("2026-06-10", autoArchiveAtEnd = false, archived = false, today = today))
    }

    // 3. Settle-up schedule reminders
    @Test
    fun settleScheduleReminders_fireDayBeforeAndDueDate() {
        val dayBefore = SharedHubLogic.computeSettleRemindersDueToday(
            groupId = "g1",
            groupName = "Flat",
            scheduleKey = "monthly",
            dayOfMonth = 20,
            groupEndDateIso = null,
            explicitDueDateIso = null,
            today = LocalDate.of(2026, 6, 19),
        )
        assertEquals(1, dayBefore.size)
        assertEquals(1, dayBefore.first().daysBefore)

        val dueDate = SharedHubLogic.computeSettleRemindersDueToday(
            groupId = "g1",
            groupName = "Flat",
            scheduleKey = "monthly",
            dayOfMonth = 20,
            groupEndDateIso = null,
            explicitDueDateIso = null,
            today = LocalDate.of(2026, 6, 20),
        )
        assertEquals(1, dueDate.size)
        assertEquals(0, dueDate.first().daysBefore)

        val tooEarly = SharedHubLogic.computeSettleRemindersDueToday(
            groupId = "g1",
            groupName = "Flat",
            scheduleKey = "monthly",
            dayOfMonth = 20,
            groupEndDateIso = null,
            explicitDueDateIso = null,
            today = LocalDate.of(2026, 6, 10),
        )
        assertTrue(tooEarly.isEmpty())
    }

    // 4. Export section checkboxes & date-range filter
    @Test
    fun exportCsvAndJson_respectSectionCheckboxesAndDateRange() {
        val summary = GroupSummary(
            id = "g1",
            name = "Goa",
            currency = "INR",
            myNetByCurrency = emptyMap(),
            memberNets = emptyList(),
            suggestions = emptyList(),
            inviteCode = null,
            expenses = listOf(
                SplitExpenseRow(id = "e1", groupId = "g1", title = "Cab", amount = 500.0, currency = "INR", date = "2026-06-10", payerUserId = "u1"),
                SplitExpenseRow(id = "e2", groupId = "g1", title = "Hotel", amount = 3000.0, currency = "INR", date = "2026-06-25", payerUserId = "u1"),
            ),
            settlements = listOf(
                SettlementRow(id = "st1", groupId = "g1", fromUserId = "u2", toUserId = "u1", amount = 250.0, currency = "INR", date = "2026-06-12", method = "upi"),
            ),
            members = listOf(GroupMemberRow(id = "m1", groupId = "g1", displayName = "Alice", status = "active")),
        )
        val cats = listOf(GroupCategoryRow(id = "c1", groupId = "g1", name = "Beach", isDefault = false))
        val opts = SharedHubLogic.GroupExportOptions(
            includeExpenses = true,
            includeSettlements = false,
            includeMembers = false,
            includeCategories = false,
            includeSettings = false,
            includeReceipts = false,
            dateFrom = "2026-06-01",
            dateTo = "2026-06-15",
        )
        val csv = SharedHubLogic.exportGroupCsv(summary, cats, opts)
        assertTrue(csv.contains("Cab"))
        assertFalse(csv.contains("Hotel"))
        assertFalse(csv.contains("st1"))
        assertFalse(csv.contains("Alice"))

        val jsonStr = SharedHubLogic.exportGroupJson(summary, cats, null, opts)
        assertTrue(jsonStr.contains("\"Cab\""))
        assertFalse(jsonStr.contains("\"Hotel\""))
        assertFalse(jsonStr.contains("\"settlements\""))
        assertFalse(jsonStr.contains("\"members\""))
    }

    // 5. Placeholder exact-name match
    @Test
    fun findExactPlaceholderMatch_isCaseInsensitiveAndTrimmed() {
        val placeholders = listOf(
            GroupMemberRow(id = "p1", groupId = "g1", displayName = "Rahul Verma", status = "placeholder"),
            GroupMemberRow(id = "p2", groupId = "g1", displayName = "Priya", status = "placeholder"),
        )
        assertEquals("p1", findExactPlaceholderMatch(placeholders, "  rahul verma ")?.id)
        assertNull(findExactPlaceholderMatch(placeholders, "Rahul"))
        assertNull(findExactPlaceholderMatch(placeholders, "   "))
    }

    // 6. Wallet override precedence
    @Test
    fun resolveEffectiveWalletId_groupOverrideBeatsHubDefault() {
        val hub = SharedWalletSettingsRow(userId = "u1", defaultOutgoingWalletId = "hub_out", defaultIncomingWalletId = "hub_in")
        assertEquals("grp_out", SharedHubLogic.resolveEffectiveWalletId(true, "grp_out", "grp_in", hub))
        assertEquals("hub_out", SharedHubLogic.resolveEffectiveWalletId(true, null, "grp_in", hub))
        assertEquals("grp_in", SharedHubLogic.resolveEffectiveWalletId(false, "grp_out", "grp_in", hub))
        assertEquals("hub_in", SharedHubLogic.resolveEffectiveWalletId(false, null, "", hub))
    }

    // 7. Recurring gating
    @Test
    fun recurringBills_reminderOffsets_endDateStop_andOnlineConfirmGating() {
        val bill = RecurringBillRow(
            id = "rb1",
            groupId = "g1",
            title = "WiFi",
            amountMinor = 100_000L,
            nextDueDate = "2026-06-20",
        )
        assertEquals(3, SharedHubLogic.recurringReminderOffsetDueToday(bill, null, LocalDate.of(2026, 6, 17)))
        assertEquals(0, SharedHubLogic.recurringReminderOffsetDueToday(bill, null, LocalDate.of(2026, 6, 20)))
        assertNull(SharedHubLogic.recurringReminderOffsetDueToday(bill, null, LocalDate.of(2026, 6, 16)))
        assertNull(SharedHubLogic.recurringReminderOffsetDueToday(bill, "2026-06-19", LocalDate.of(2026, 6, 18)))

        val activeM = GroupMemberRow(id = "m1", groupId = "g1", userId = "u1", displayName = "A", status = "active")
        val placeholderM = GroupMemberRow(id = "m2", groupId = "g1", displayName = "B", status = "placeholder")
        // Online waits for active member confirmation; placeholder auto-confirms
        assertFalse(SharedHubLogic.canPostRecurringExpense(true, listOf(activeM, placeholderM), emptyList()))
        val conf = RecurringConfirmationRow(id = "c1", billId = "rb1", groupId = "g1", dueDate = "2026-06-20", memberId = "m1", confirmed = true)
        assertTrue(SharedHubLogic.canPostRecurringExpense(true, listOf(activeM, placeholderM), listOf(conf)))
        // Offline posts without waiting
        assertTrue(SharedHubLogic.canPostRecurringExpense(false, listOf(activeM, placeholderM), emptyList()))
    }

    // 8. Nudge cooldowns, quiet hours, digest
    @Test
    fun nudgeCooldown_quietHours_andDigestPolicy() {
        val now = 100_000_000L
        assertTrue(SharedHubLogic.isNudgeAllowedByCooldown(NudgeType.SETTLE_UP, null, now))
        assertFalse(SharedHubLogic.isNudgeAllowedByCooldown(NudgeType.SETTLE_UP, now - 3_600_000L, now))
        assertTrue(SharedHubLogic.isNudgeAllowedByCooldown(NudgeType.SETTLE_UP, now - 25L * 3_600_000L, now))
        assertFalse(SharedHubLogic.isNudgeAllowedByCooldown(NudgeType.MEMBER_JOINED, 1L, now))

        // Quiet hours 23:00–07:00 apply to actionable nudges only
        assertTrue(SharedHubLogic.isInQuietHours(LocalTime.of(23, 30), isActionable = true, quietHoursEnabled = true))
        assertTrue(SharedHubLogic.isInQuietHours(LocalTime.of(6, 59), isActionable = true, quietHoursEnabled = true))
        assertFalse(SharedHubLogic.isInQuietHours(LocalTime.of(7, 0), isActionable = true, quietHoursEnabled = true))
        assertFalse(SharedHubLogic.isInQuietHours(LocalTime.of(23, 30), isActionable = false, quietHoursEnabled = true))

        // Hourly digest
        assertTrue(SharedHubLogic.shouldSendDigestNow(digestMode = false, lastDigestSentAtMs = now, nowMs = now + 1000))
        assertFalse(SharedHubLogic.shouldSendDigestNow(digestMode = true, lastDigestSentAtMs = now, nowMs = now + 10_000))
        assertTrue(SharedHubLogic.shouldSendDigestNow(digestMode = true, lastDigestSentAtMs = now, nowMs = now + SharedHubLogic.DIGEST_WINDOW_MS))
    }

    // 9. Locked defaults + custom categories
    @Test
    fun mergedGroupCategories_preservesLockedDefaultsAndAppendsCustom() {
        val custom = listOf(
            GroupCategoryRow(id = "d_dup", groupId = "g1", name = "Fake Default", isDefault = true),
            GroupCategoryRow(id = "c1", groupId = "g1", name = "Fuel", emoji = "⛽", isDefault = false),
        )
        val merged = SharedHubLogic.mergedGroupCategories(custom)
        assertEquals(SharedHubLogic.DEFAULT_GROUP_CATEGORIES.size + 1, merged.size)
        assertTrue(merged.any { it.name == "Fuel" && !it.isDefault })
        assertFalse(merged.any { it.id == "d_dup" })
    }

    // 10. ezf2:-only invite rejection
    @Test(expected = IllegalArgumentException::class)
    fun openInviteMetadata_rejectsLegacyEzf1Envelope() {
        NostrCrypto.openInviteMetadata("ABC123", "ezf1:legacy_payload_should_fail")
    }

    // 11. Unknown-field snapshot merge
    @Test
    fun mergeSnapshotJsonPreservingUnknownFields_keepsFutureFields() {
        val existing = """{"name":"Goa","futureFlag":true,"nested":{"old":1,"futureNested":"keep"}}"""
        val incoming = """{"name":"Goa 2026","nested":{"old":2}}"""
        val merged = GroupOpLogEngine.mergeSnapshotJsonPreservingUnknownFields(existing, incoming)
        val obj = Json.parseToJsonElement(merged).jsonObject
        assertEquals("Goa 2026", obj["name"]?.jsonPrimitive?.content)
        assertEquals("true", obj["futureFlag"]?.jsonPrimitive?.content)
        val nested = obj["nested"]?.jsonObject
        assertNotNull(nested)
        assertEquals("2", nested?.get("old")?.jsonPrimitive?.content)
        assertEquals("keep", nested?.get("futureNested")?.jsonPrimitive?.content)
    }

    // 12. Expense filter badge counts + Groups/People search & sort
    @Test
    fun expenseFilterCounts_andGroupsPeopleSearchSort() {
        val f = SharedHubLogic.GroupExpenseFilter(
            inlineMode = "you_paid", // inline chips do NOT count toward sheet badge
            memberId = "m1",
            category = "food",
            dateFrom = "2026-06-01",
            searchQuery = "dinner",
        )
        assertEquals(4, f.activeSheetFilterCount)

        val g1 = GroupSummary(
            id = "g1", name = "Beta Trip", currency = "INR", myNetByCurrency = emptyMap(),
            memberNets = emptyList(), suggestions = emptyList(), inviteCode = null,
            groupType = "Trip",
            expenses = listOf(SplitExpenseRow(id = "e1", groupId = "g1", title = "Flight", amount = 5000.0, currency = "INR", date = "2026-06-01", payerUserId = "u1")),
        )
        val g2 = GroupSummary(
            id = "g2", name = "Alpha Home", currency = "INR", myNetByCurrency = emptyMap(),
            memberNets = emptyList(), suggestions = emptyList(), inviteCode = null,
            groupType = "Home",
            members = listOf(GroupMemberRow(id = "m1", groupId = "g2", displayName = "Zara", status = "active")),
            expenses = listOf(SplitExpenseRow(id = "e2", groupId = "g2", title = "Rent", amount = 12000.0, currency = "INR", date = "2026-06-15", payerUserId = "u1")),
        )
        assertEquals(listOf("g2"), filterAndSortGroups(listOf(g1, g2), SharedGroupType.HOME, "", GroupSortOption.NAME).map { it.id })
        assertEquals(listOf("g2"), filterAndSortGroups(listOf(g1, g2), null, "zara", GroupSortOption.NAME).map { it.id })
        assertEquals(listOf("g2", "g1"), filterAndSortGroups(listOf(g1, g2), null, "", GroupSortOption.AMOUNT_SPENT).map { it.id })
        assertEquals(listOf("g2", "g1"), filterAndSortGroups(listOf(g1, g2), null, "", GroupSortOption.NAME).map { it.id })

        val p1 = PersonRowModel(key = "k1", name = "Dev", subtitle = "Friend", balancesByCurrency = mapOf("INR" to 100.0), upiId = "dev@upi", lastActivityDate = "2026-06-10")
        val p2 = PersonRowModel(key = "k2", name = "Asha", subtitle = "Friend", balancesByCurrency = mapOf("INR" to 500.0), phone = "9876543210", lastActivityDate = "2026-06-20")
        assertEquals(listOf("k2", "k1"), filterAndSortPeople(listOf(p1, p2), "", PeopleSortOption.BALANCE).map { it.key })
        assertEquals(listOf("k2", "k1"), filterAndSortPeople(listOf(p1, p2), "", PeopleSortOption.NAME).map { it.key })
        assertEquals(listOf("k2", "k1"), filterAndSortPeople(listOf(p1, p2), "", PeopleSortOption.RECENT).map { it.key })
        assertEquals(listOf("k1"), filterAndSortPeople(listOf(p1, p2), "dev@upi", PeopleSortOption.NAME).map { it.key })
        assertEquals(listOf("k2"), filterAndSortPeople(listOf(p1, p2), "98765", PeopleSortOption.NAME).map { it.key })
    }
}

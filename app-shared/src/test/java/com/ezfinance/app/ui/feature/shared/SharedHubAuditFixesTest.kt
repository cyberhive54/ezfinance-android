package com.ezfinance.app.ui.feature.shared

import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.repository.ContactActivity
import com.ezfinance.app.data.repository.ContactCurrencyBreakdown
import com.ezfinance.app.data.repository.ContactSummary
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.sync.GroupOp
import com.ezfinance.app.data.sync.GroupOpType
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.data.sync.RemoteGroupSyncApplier
import com.ezfinance.app.domain.SimplifiedDebt
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SharedHubAuditFixesTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun legacyLocalSharedUpdateJsonDecodesWithoutNewFields() {
        val legacyJson = """
            {"id":"op-legacy-1","kind":"money","title":"Alice updated a shared group","body":"add expense","groupId":"g1","atMs":12345,"read":false}
        """.trimIndent()
        val decoded = json.decodeFromString<LocalSyncStore.LocalSharedUpdate>(legacyJson)
        assertEquals("op-legacy-1", decoded.id)
        assertNull(decoded.entityId)
        assertNull(decoded.actorName)
        assertNull(decoded.expenseId)
        assertFalse(decoded.read)
    }

    @Test
    fun extractUpdateMetaReadsCanonicalEntityIds() {
        val expOp = GroupOp(
            opId = "1",
            groupId = "g1",
            opType = GroupOpType.ADD_EXPENSE.key,
            authorPubKey = "pk1",
            hlcWallMs = 1000L,
            payloadJson = json.encodeToString(
                RemoteGroupSyncApplier.RemoteExpenseDto(expenseId = "exp-42", title = "Dinner", amountMinor = 5000L),
            ),
            signature = "sig1",
        )
        val expMeta = RemoteGroupSyncApplier.extractUpdateMeta(expOp)
        assertEquals("exp-42", expMeta.entityId)
        assertEquals("exp-42", expMeta.expenseId)

        val setOp = GroupOp(
            opId = "2",
            groupId = "g1",
            opType = GroupOpType.ADD_SETTLEMENT.key,
            authorPubKey = "pk1",
            hlcWallMs = 1001L,
            payloadJson = json.encodeToString(
                RemoteGroupSyncApplier.RemoteSettlementDto(settlementId = "set-9"),
            ),
            signature = "sig2",
        )
        val setMeta = RemoteGroupSyncApplier.extractUpdateMeta(setOp)
        assertEquals("set-9", setMeta.entityId)
        assertNull(setMeta.expenseId)

        val memOp = GroupOp(
            opId = "3",
            groupId = "g1",
            opType = GroupOpType.ADD_MEMBER.key,
            authorPubKey = "pk1",
            hlcWallMs = 1002L,
            payloadJson = json.encodeToString(
                RemoteGroupSyncApplier.RemoteMemberDto(memberId = "mem-7", displayName = "Sam"),
            ),
            signature = "sig3",
        )
        assertEquals("mem-7", RemoteGroupSyncApplier.extractUpdateMeta(memOp).entityId)
    }

    @Test
    fun markUpdatesReadOnlyMarksSnapshottedIds() {
        LocalSyncStore.initForTest()
        try {
            LocalSyncStore.pushUpdate(
                LocalSyncStore.LocalSharedUpdate(id = "u-snap-1", title = "t1", body = "b1", read = false),
            )
            LocalSyncStore.pushUpdate(
                LocalSyncStore.LocalSharedUpdate(id = "u-race-2", title = "t2", body = "b2", read = false),
            )
            LocalSyncStore.markUpdatesRead(listOf("u-snap-1"))
            val updates = LocalSyncStore.state.value.seenUpdates.associateBy { it.id }
            assertTrue(updates["u-snap-1"]?.read == true)
            assertFalse(updates["u-race-2"]?.read == true)
        } finally {
            LocalSyncStore.resetForTest()
        }
    }

    @Test
    fun partitionUnreadConsumesSingleUpdateAndAvoidsTitleFallback() {
        val rows = listOf(
            ActivityRow(id = "a1", kind = "split_expense_updated", summary = "Alice updated Dinner", createdAt = "2026-12-20T10:00:00Z", groupId = "g1", entityId = "exp-1"),
            ActivityRow(id = "a2", kind = "split_expense_deleted", summary = "Alice deleted Dinner", createdAt = "2026-12-20T10:01:00Z", groupId = "g1", entityId = "exp-1"),
            ActivityRow(id = "a3", kind = "split_expense_created", summary = "Alice updated a shared group", createdAt = "2026-12-20T10:02:00Z", groupId = "g1", entityId = "exp-other"),
        )
        val unread = listOf(
            LocalSyncStore.LocalSharedUpdate(
                id = "op-1",
                title = "Alice updated a shared group",
                body = "edit expense",
                groupId = "g1",
                entityId = "exp-1",
                actorName = "Alice",
            ),
            LocalSyncStore.LocalSharedUpdate(
                id = "op-legacy",
                title = "Alice updated a shared group",
                body = "add expense",
                groupId = "g1",
                entityId = null,
            ),
        )

        val result = partitionUnreadActivityRows(rows, unread)
        assertEquals(listOf("a1"), result.newRows.map { it.id })
        assertEquals(listOf("a2", "a3"), result.earlierRows.map { it.id })
        assertEquals("Alice", result.matchedActorByRowId["a1"])
    }

    @Test
    fun resolveUpdateActorAndPeopleEventFilter() {
        val row1 = ActivityRow(id = "r1", kind = "split_expense_created", summary = "Priya added Lunch", createdAt = "2026-12-20T10:00:00Z")
        assertEquals("Bob", resolveUpdateActorName(row1, matchedActor = "Bob", groupName = "Trip"))
        assertEquals("Priya", resolveUpdateActorName(row1, matchedActor = null, groupName = "Trip"))

        val row2 = ActivityRow(id = "r2", kind = "group_deleted", summary = "Deleted group Goa", createdAt = "2026-12-20T10:00:00Z")
        assertEquals("Goa", resolveUpdateActorName(row2, matchedActor = null, groupName = "Goa"))

        assertTrue(isPeopleEvent("group_joined"))
        assertTrue(isPeopleEvent("group_deleted"))
        assertTrue(isPeopleEvent("group_member_added"))
        assertFalse(isPeopleEvent("split_expense_created"))
    }

    @Test
    fun peopleRowsKeepSameNamesSeparateAndAvoidDoubleCountingLinkedContacts() {
        val contact1 = ContactSummary(
            contact = ContactRow(id = "c1", name = "Alex"),
            balance = 50.0,
            currency = "USD",
            activity = ContactActivity(1, "2026-12-10", 50.0),
            breakdownByCurrency = mapOf(
                "INR" to ContactCurrencyBreakdown("INR", 20000L, 20000L, 10000L, 30000L),
                "USD" to ContactCurrencyBreakdown("USD", 5000L, 5000L, 0L, 5000L),
            ),
        )
        val contact2 = ContactSummary(
            contact = ContactRow(id = "c2", name = "Alex"),
            balance = 0.0,
            currency = "INR",
            activity = ContactActivity(0, "", null),
            breakdownByCurrency = emptyMap(),
        )
        val group = GroupSummary(
            id = "g1",
            name = "Trip",
            currency = "INR",
            myNetByCurrency = mapOf("INR" to 150.0),
            memberNets = emptyList(),
            members = listOf(
                GroupMemberRow(id = "m-me", groupId = "g1", userId = "me", displayName = "Me"),
                GroupMemberRow(id = "m-linked", groupId = "g1", userId = "u-linked", displayName = "Alex"),
                GroupMemberRow(id = "m-guest", groupId = "g1", userId = null, displayName = "Alex"),
            ),
            suggestions = listOf(
                SimplifiedDebt(fromUserId = "u-linked", toUserId = "me", amount = 100.0, currency = "INR"),
                SimplifiedDebt(fromUserId = "m-guest", toUserId = "me", amount = 50.0, currency = "INR"),
            ),
            inviteCode = null,
        )

        val rows = buildPeopleRows(
            contacts = listOf(contact1, contact2),
            activeGroups = listOf(group),
            currentUserId = "me",
            primaryCurrency = "INR",
            memberToContactId = mapOf("m-linked" to "c1"),
            isGroupLive = { false },
        )

        assertEquals(3, rows.size)
        val c1 = rows.first { it.key == "c-c1" }
        val c2 = rows.first { it.key == "c-c2" }
        val guest = rows.first { it.key == "m-m-guest" }

        // c1 gets both INR (300 combined, NOT 400 double-counted) and USD (50)
        assertEquals(300.0, c1.balancesByCurrency["INR"]!!, 0.001)
        assertEquals(50.0, c1.balancesByCurrency["USD"]!!, 0.001)
        assertEquals("g1", c1.targetGroupId)

        // c2 stays separate and settled
        assertTrue(c2.balancesByCurrency.isEmpty())

        // unlinked same-name group member stays separate
        assertEquals(50.0, guest.balancesByCurrency["INR"]!!, 0.001)
        assertEquals("g1", guest.targetGroupId)
    }

    @Test
    fun settlePickerMatchesIdFirstWithBlankIdFallback() {
        val a1 = SettleCardItem("k1", "Sam", "u-1", "u-1", "me", "g1", "Trip", "INR", 100.0, true)
        val a2 = SettleCardItem("k2", "Sam", "u-1", "u-1", "me", "g2", "Flat", "INR", 200.0, true)
        val otherSam = SettleCardItem("k3", "Sam", "u-2", "u-2", "me", "g3", "Office", "INR", 300.0, true)
        val legacySam = SettleCardItem("k4", "Sam", "", "", "me", "g4", "Old", "INR", 50.0, true)

        val matchedForA1 = findMatchingSettleItems(a1, listOf(a1, a2, otherSam, legacySam))
        assertEquals(listOf("k1", "k2", "k4"), matchedForA1.map { it.key })

        val matchedForOther = findMatchingSettleItems(otherSam, listOf(a1, a2, otherSam))
        assertEquals(listOf("k3"), matchedForOther.map { it.key })

        val matchedForLegacy = findMatchingSettleItems(legacySam, listOf(a1, a2, legacySam))
        assertEquals(listOf("k1", "k2", "k4"), matchedForLegacy.map { it.key })
    }

    @Test
    fun settlePrefillAndDynamicMoneyFormattingPreservePrecision() {
        assertEquals("1.234", formatSettlePrefillAmount(1.234, "BHD"))
        assertEquals("1200", formatSettlePrefillAmount(1200.0, "JPY"))
        assertEquals("12.50", formatSettlePrefillAmount(12.5, "USD"))

        assertEquals("¥1,200", formatSharedMoneyWithDigits("¥", "JPY", 1200.0, 0))
        assertEquals("$12.50", formatSharedMoneyWithDigits("$", "USD", 12.5, 2))
        assertEquals("$12", formatSharedMoneyWithDigits("$", "USD", 12.0, 2))
        assertEquals("BD1.234", formatSharedMoneyWithDigits("BD", "BHD", 1.234, 3))
        assertEquals("UF1.2345", formatSharedMoneyWithDigits("UF", "CLF", 1.2345, 4))
        assertEquals("-UF0.0002", formatSharedMoneyWithDigits("UF", "CLF", -0.0002, 4))
        assertEquals("UF0", formatSharedMoneyWithDigits("UF", "CLF", -0.00001, 4))
    }

    @Test
    fun overviewMultiPayerImpactAndMonthlyCoverage() {
        val shares = listOf(
            SplitShareRow("s1", "e1", "g1", userId = "me", shareAmount = 50.0, paidAmount = 40.0, currency = "INR"),
            SplitShareRow("s2", "e1", "g1", userId = "alice", shareAmount = 50.0, paidAmount = 60.0, currency = "INR"),
        )
        // Multi-payer: I paid 40, my share is 50 -> net impact is -10 (NOT -50 or +50)
        assertEquals(-10.0, computeExpenseNetImpact(100.0, "alice", shares, "e1", "me"), 0.001)

        val group = GroupSummary(
            id = "g1",
            name = "EuroTrip",
            currency = "INR",
            myNetByCurrency = emptyMap(),
            memberNets = emptyList(),
            suggestions = emptyList(),
            inviteCode = null,
            expenses = listOf(
                SplitExpenseRow(id = "e1", groupId = "g1", payerUserId = "alice", title = "Cab", amount = 100.0, currency = "INR", date = "2026-12-05"),
                SplitExpenseRow(id = "e2", groupId = "g1", payerUserId = "me", title = "Hotel", amount = 200.0, currency = "EUR", date = "2026-12-06"),
            ),
            shares = shares + listOf(
                SplitShareRow("s3", "e2", "g1", userId = "me", shareAmount = 100.0, paidAmount = 200.0, currency = "EUR"),
                SplitShareRow("s4", "e2", "g1", userId = "alice", shareAmount = 100.0, paidAmount = 0.0, currency = "EUR"),
            ),
        )

        val summaries = computeMonthlyCurrencySummaries(listOf(group), "me", "2026-12", "INR")
        assertEquals(2, summaries.size)
        val inr = summaries[0]
        val eur = summaries[1]
        assertEquals("INR", inr.currency)
        assertEquals(10.0, inr.othersCoveredForYou, 0.001)
        assertEquals(0.0, inr.youCoveredForOthers, 0.001)
        assertEquals("EUR", eur.currency)
        assertEquals(100.0, eur.youCoveredForOthers, 0.001)
        assertEquals(0.0, eur.othersCoveredForYou, 0.001)
    }

    @Test
    fun pruneStalePendingExportsDeletesOnlyOldFiles() {
        val dir = Files.createTempDirectory("pending_exports_test").toFile()
        try {
            val stale = File(dir, "old.ezgroup").apply { writeText("old") }
            val fresh = File(dir, "new.ezgroup").apply { writeText("new") }
            val now = 10_000_000L
            stale.setLastModified(now - 7_200_000L)
            fresh.setLastModified(now - 60_000L)

            val deleted = pruneStalePendingExports(dir, nowMs = now, maxAgeMs = 3_600_000L)
            assertEquals(1, deleted)
            assertFalse(stale.exists())
            assertTrue(fresh.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}

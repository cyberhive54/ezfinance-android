package com.ezfinance.app.ui.feature.shared

import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.repository.DIRECT_GROUP_MARKER
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.contactBalances
import com.ezfinance.app.domain.SimplifiedDebt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

class FriendDetailModelsTest {

    @Test
    fun dateTimeRoundTripAndLegacyDateOnly() {
        val d = LocalDate.of(2026, 12, 20)
        val t = LocalTime.of(14, 35)
        val encoded = formatExpenseDateTimeValue(d, t)
        assertEquals("2026-12-20T14:35", encoded)
        assertEquals(d, parseExpenseDate(encoded))
        assertEquals(t, parseExpenseTime(encoded))
        assertEquals(d, parseExpenseDate("2026-12-20"))
        assertNull(parseExpenseTime("2026-12-20"))
        assertTrue(formatExpenseDateTimeLabel(encoded, Locale.US).contains("2:35"))
    }

    @Test
    fun emptyContactBalancesAndSummaryDefaultDoNotForceUsd() {
        val contact = ContactRow(id = "c1", userId = "u1", name = "Rohan")
        val balances = contactBalances(listOf(contact), emptyList())
        assertEquals(0.0, balances["c1"] ?: -1.0, 0.001)
    }

    @Test
    fun archivedGroupsAndNonParticipatingExpensesAreAlwaysExcluded() {
        val me = "me"
        val friendId = "f1"
        val otherId = "o1"

        val activeGroup = GroupSummary(
            id = "g-active",
            name = "Goa Trip",
            currency = "INR",
            myNetByCurrency = mapOf("INR" to 500.0),
            memberNets = emptyList(),
            suggestions = listOf(SimplifiedDebt(friendId, me, 500.0, "INR")),
            inviteCode = "ABCDEFGH",
            members = listOf(
                GroupMemberRow(id = "m-me", groupId = "g-active", userId = me, displayName = "You"),
                GroupMemberRow(id = "m-f", groupId = "g-active", userId = friendId, displayName = "Rohan"),
                GroupMemberRow(id = "m-o", groupId = "g-active", userId = otherId, displayName = "Sam"),
            ),
            expenses = listOf(
                SplitExpenseRow(id = "e-shared", groupId = "g-active", payerUserId = me, title = "Dinner", amount = 1000.0, currency = "INR", date = "2026-12-19T20:00"),
                SplitExpenseRow(id = "e-skip", groupId = "g-active", payerUserId = me, title = "Solo cab", amount = 300.0, currency = "INR", date = "2026-12-19T21:00"),
            ),
            shares = listOf(
                SplitShareRow(id = "s1", splitExpenseId = "e-shared", groupId = "g-active", userId = me, shareAmount = 500.0, paidAmount = 1000.0, currency = "INR"),
                SplitShareRow(id = "s2", splitExpenseId = "e-shared", groupId = "g-active", userId = friendId, shareAmount = 500.0, paidAmount = 0.0, currency = "INR"),
                SplitShareRow(id = "s3", splitExpenseId = "e-skip", groupId = "g-active", userId = me, shareAmount = 150.0, paidAmount = 300.0, currency = "INR"),
                SplitShareRow(id = "s4", splitExpenseId = "e-skip", groupId = "g-active", userId = otherId, shareAmount = 150.0, paidAmount = 0.0, currency = "INR"),
            ),
            settlements = listOf(
                SettlementRow(id = "st-ok", groupId = "g-active", fromUserId = friendId, toUserId = me, amount = 200.0, currency = "INR", date = "2026-12-20T10:00"),
                SettlementRow(id = "st-other", groupId = "g-active", fromUserId = otherId, toUserId = me, amount = 150.0, currency = "INR", date = "2026-12-20T11:00"),
            ),
        )

        val archivedGroup = activeGroup.copy(id = "g-archived", name = "Old Trip", archived = true)
        val directUsdGroup = GroupSummary(
            id = "g-direct",
            name = "Rohan",
            currency = "USD",
            myNetByCurrency = emptyMap(),
            memberNets = emptyList(),
            suggestions = emptyList(),
            inviteCode = null,
            description = "$DIRECT_GROUP_MARKER:c1",
            members = listOf(
                GroupMemberRow(id = "dm-me", groupId = "g-direct", userId = me, displayName = "You"),
                GroupMemberRow(id = "dm-f", groupId = "g-direct", userId = friendId, displayName = "Rohan"),
            ),
            expenses = listOf(
                SplitExpenseRow(id = "d-usd", groupId = "g-direct", payerUserId = me, title = "Coffee", amount = 10.0, currency = "USD", date = "2026-12-20T09:00"),
            ),
        )

        val all = listOf(activeGroup, archivedGroup, directUsdGroup)
        val (gRows, keys) = activeGroupsForFriend(all, "c1", "Rohan", me)
        assertEquals(2, gRows.size) // archived excluded

        val tx = buildFriendTransactions(all, keys, me)
        val ids = tx.map { it.id }.toSet()
        assertTrue("grp-e-shared" in ids)
        assertTrue("pay-st-ok" in ids)
        assertTrue("dir-d-usd" in ids)
        assertTrue("grp-e-skip" !in ids) // friend did not participate
        assertTrue("pay-st-other" !in ids) // third-party settlement

        // Currencies remain strictly separated
        val balances = computeFriendBalancesByCurrency(gRows, directUsdGroup, "", 0.0, "INR", me)
        assertEquals(500.0, balances["INR"]!!.totalNet, 0.001)
        assertEquals(10.0, balances["USD"]!!.totalNet, 0.001)
        assertEquals(2, balances.size)
    }
}

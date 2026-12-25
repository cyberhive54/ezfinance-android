package com.ezfinance.app.data.munim

import com.ezfinance.app.data.local.InMemoryLocalFinanceEngine
import com.ezfinance.app.data.local.LOCAL_USER_ID
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.local.StorageMode
import com.ezfinance.app.data.local.CloudSyncPreferences
import com.ezfinance.app.data.model.RecurringBillRow
import com.ezfinance.app.data.repository.GroupMemberInput
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.SharedHubV8Repository
import com.ezfinance.app.data.sync.LocalSyncStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MunimPhaseCBackendTest {

    private lateinit var engine: InMemoryLocalFinanceEngine
    private lateinit var registry: MunimToolRegistry

    @Before
    fun setUp() {
        engine = InMemoryLocalFinanceEngine()
        OfflineRuntime.initForTest(engine, CloudSyncPreferences(storageMode = StorageMode.OFFLINE_ONLY))
        LocalSyncStore.initForTest()
        registry = MunimToolRegistry()
    }

    @After
    fun tearDown() {
        OfflineRuntime.resetForTest()
        LocalSyncStore.resetForTest()
    }

    private fun obj(outcome: ToolOutcome): kotlinx.serialization.json.JsonObject {
        assertTrue("Expected ToolOutcome.Auto but was $outcome", outcome is ToolOutcome.Auto)
        val auto = (outcome as ToolOutcome.Auto).value
        return Json.parseToJsonElement(auto.resultText).jsonObject
    }

    private suspend fun confirm(name: String, args: String): PendingMunimAction {
        val outcome = registry.execute(name, args)
        assertTrue("Expected ToolOutcome.Confirm for $name but was $outcome", outcome is ToolOutcome.Confirm)
        return (outcome as ToolOutcome.Confirm).action
    }

    private suspend fun runConfirmed(name: String, args: String): ToolAuto {
        val action = confirm(name, args)
        return action.execute()
    }

    private fun jsonId(auto: ToolAuto): String =
        Json.parseToJsonElement(auto.resultText).jsonObject["id"]!!.jsonPrimitive.content

    @Test
    fun `core read tools work fully offline and transaction detail comes from local row`() = runBlocking {
        val walletAuto = runConfirmed(
            "create_account",
            """{"name":"Offline Wallet","type":"checking","currency":"INR","openingBalance":0}""",
        )
        val accountId = jsonId(walletAuto)

        val txAuto = runConfirmed(
            "add_transaction",
            """{"description":"Team Coffee","amount":120,"direction":"out","accountId":"$accountId","date":"2026-05-10","notes":"offline note"}""",
        )
        val txId = jsonId(txAuto)

        val search = obj(registry.execute("search_transactions", """{"query":"team coffee"}"""))
        assertEquals(1, search["count"]!!.jsonPrimitive.content.toInt())
        assertEquals(txId, search["transactions"]!!.jsonArray.first().jsonObject["id"]!!.jsonPrimitive.content)

        val detail = obj(registry.execute("get_transaction_detail", """{"id":"$txId"}"""))
        assertEquals("Team Coffee", detail["description"]!!.jsonPrimitive.content)
        assertEquals("offline note", detail["notes"]!!.jsonPrimitive.content)

        val balances = obj(registry.execute("account_balances", "{}"))
        assertTrue(
            balances["accounts"]!!.jsonArray.any {
                it.jsonObject["id"]!!.jsonPrimitive.content == accountId
            },
        )

        // Every read-only tool must return data (not an Error) with no cloud configuration.
        listOf(
            "budget_status" to "{}",
            "goal_progress" to "{}",
            "group_balances" to "{}",
            "monthly_summary" to "{}",
            "list_contacts" to "{}",
            "list_ledger_entries" to "{}",
            "list_categories" to "{}",
            "analytics_summary" to "{}",
            "reports_summary" to "{}",
            "recurring_status" to "{}",
            "exchange_rates_list" to "{}",
            "recent_activity_feed" to "{}",
            "account_activity" to "{}",
        ).forEach { (name, args) ->
            val outcome = registry.execute(name, args)
            assertTrue("$name should auto-run offline but was $outcome", outcome is ToolOutcome.Auto)
        }
        val groups = obj(registry.execute("group_balances", "{}"))
        assertEquals(LOCAL_USER_ID, groups["myUserId"]!!.jsonPrimitive.content)
    }

    @Test
    fun `group create expense settle and undo work on local engine`() = runBlocking {
        val created = runConfirmed("create_group", """{"name":"Weekend Trip","currency":"INR"}""")
        val emptyGroupId = jsonId(created)
        val groupsAfterCreate = obj(registry.execute("group_balances", "{}"))
        assertTrue(
            groupsAfterCreate["groups"]!!.jsonArray.any {
                it.jsonObject["id"]!!.jsonPrimitive.content == emptyGroupId
            },
        )
        assertTrue(registry.undo(UndoAction("delete_group", emptyGroupId)).isSuccess)
        val groupsAfterUndo = obj(registry.execute("group_balances", "{}"))
        assertFalse(
            groupsAfterUndo["groups"]!!.jsonArray.any {
                it.jsonObject["id"]!!.jsonPrimitive.content == emptyGroupId
            },
        )

        // Two-member group exercises balance math + settlement + undo paths.
        val group = GroupsRepository().createGroup(
            name = "Roommates",
            defaultCurrency = "INR",
            members = listOf(GroupMemberInput(displayName = "Alice")),
        ).getOrThrow()
        val balances = obj(registry.execute("group_balances", "{}"))
        val groupJson = balances["groups"]!!.jsonArray
            .map { it.jsonObject }
            .first { it["id"]!!.jsonPrimitive.content == group.id }
        val aliceKey = groupJson["members"]!!.jsonArray
            .map { it.jsonObject }
            .first { it["userId"]!!.jsonPrimitive.content != LOCAL_USER_ID }["userId"]!!.jsonPrimitive.content

        val expenseAuto = runConfirmed(
            "add_group_expense",
            """{"groupId":"${group.id}","title":"Cab","amount":100,"currency":"INR","payerUserId":"$LOCAL_USER_ID","memberUserIds":["$LOCAL_USER_ID","$aliceKey"],"date":"2026-05-10"}""",
        )
        val expenseId = jsonId(expenseAuto)
        val afterExpense = obj(registry.execute("group_balances", "{}"))
        val expenseGroup = afterExpense["groups"]!!.jsonArray
            .map { it.jsonObject }
            .first { it["id"]!!.jsonPrimitive.content == group.id }
        val suggestion = expenseGroup["suggestions"]!!.jsonArray.first().jsonObject
        assertEquals(aliceKey, suggestion["from"]!!.jsonPrimitive.content)
        assertEquals(LOCAL_USER_ID, suggestion["to"]!!.jsonPrimitive.content)
        assertEquals(50.0, suggestion["amount"]!!.jsonPrimitive.content.toDouble(), 0.01)

        val settlementAuto = runConfirmed(
            "settle_up",
            """{"groupId":"${group.id}","fromUserId":"$aliceKey","toUserId":"$LOCAL_USER_ID","amount":50,"currency":"INR","date":"2026-05-11"}""",
        )
        val settlementId = jsonId(settlementAuto)
        val afterSettle = obj(registry.execute("group_balances", "{}"))
        val settledGroup = afterSettle["groups"]!!.jsonArray
            .map { it.jsonObject }
            .first { it["id"]!!.jsonPrimitive.content == group.id }
        assertTrue(settledGroup["suggestions"]!!.jsonArray.isEmpty())

        assertTrue(registry.undo(UndoAction("delete_settlement", settlementId)).isSuccess)
        assertTrue(registry.undo(UndoAction("delete_group_expense", expenseId)).isSuccess)

        val detail = obj(registry.execute("group_detail", """{"groupId":"${group.id}"}"""))
        assertEquals("Roommates", detail["name"]!!.jsonPrimitive.content)
        assertTrue(detail["members"]!!.jsonArray.any { it.jsonObject["name"]!!.jsonPrimitive.content == "Alice" })
    }

    @Test
    fun `account undo deactivates locally without cloud`() = runBlocking {
        val accountId = jsonId(
            runConfirmed("create_account", """{"name":"Temp Wallet","type":"cash","currency":"INR"}"""),
        )
        assertTrue(registry.undo(UndoAction("delete_account", accountId)).isSuccess)
        val row = engine.listAccounts(LOCAL_USER_ID).first { it.id == accountId }
        assertFalse(row.isActive)
    }

    @Test
    fun `recurring status reads local shared-hub recurring bills`() = runBlocking {
        SharedHubV8Repository.saveRecurringBill(
            RecurringBillRow(
                id = "rb_phase_c_test",
                groupId = "g_phase_c_test",
                title = "Home Internet",
                amountMinor = 150_000L,
                currency = "INR",
                intervalKind = "monthly",
                nextDueDate = "2026-12-31",
            ),
        )
        val json = obj(registry.execute("recurring_status", "{}"))
        val bill = json["recurringGroupExpenses"]!!.jsonArray
            .map { it.jsonObject }
            .first { it["id"]!!.jsonPrimitive.content == "rb_phase_c_test" }
        assertEquals("Home Internet", bill["title"]!!.jsonPrimitive.content)
        assertEquals(1500.0, bill["amount"]!!.jsonPrimitive.content.toDouble(), 0.01)
        assertEquals("monthly", bill["frequency"]!!.jsonPrimitive.content)
        assertEquals("2026-12-31", bill["nextRunDate"]!!.jsonPrimitive.content)
    }

    @Test
    fun `audit log is owner-scoped, outbox-backed, idempotent and fails closed`() = runBlocking {
        val log = InMemoryMunimAuditLog()
        var online = false
        var owner = "alice"
        val repo = MunimAuditRepository(
            userIdProvider = { owner },
            log = log,
            remoteSync = { _, _ -> online },
        )
        assertTrue(
            repo.record(
                "add_transaction", """{"amount":5}""", "before", "res-1", "approve", "pending",
                actionId = "call-1",
            ),
        )
        assertFalse(repo.hasCompletedAction("call-1"))
        assertEquals(1, repo.pendingOutbox().size)
        assertTrue(
            repo.record(
                "add_transaction", """{"amount":5}""", "before", "res-1", "approve", "done",
                actionId = "call-1",
            ),
        )
        assertTrue(repo.hasCompletedAction("call-1"))
        assertEquals(2, repo.localEntries().size)
        assertEquals(2, repo.pendingOutbox().size)
        assertEquals(0, repo.flushPending())
        online = true
        assertEquals(2, repo.flushPending())
        assertTrue(repo.pendingOutbox().isEmpty())
        assertTrue(repo.localEntries().all { it.syncedAtMs != null })

        // Owner scoping: bob sees none of alice's rows or idempotency keys.
        owner = "bob"
        assertTrue(repo.localEntries().isEmpty())
        assertFalse(repo.hasCompletedAction("call-1"))
        assertTrue(repo.record("create_budget", "{}", null, null, "approve", "done", actionId = "call-2"))
        assertEquals(1, repo.localEntries().size)
        assertTrue(repo.hasCompletedAction("call-2"))

        owner = "alice"
        assertEquals(2, repo.localEntries().size)
        assertTrue(repo.localEntries().none { it.actionId == "call-2" })
        assertNotEquals(munimAuditOwnerKey("alice"), munimAuditOwnerKey("bob"))
        assertFalse(munimAuditOwnerKey("alice").contains("alice"))

        // Append failure must fail closed.
        val failingLog = object : MunimAuditLog by log {
            override suspend fun append(entry: MunimAuditEntry): Boolean = false
        }
        val failingRepo = MunimAuditRepository(userIdProvider = { "alice" }, log = failingLog)
        assertFalse(failingRepo.record("delete_transaction", "{}", null, null, "approve", "done"))

        val entry = MunimAuditEntry(ownerKey = "k", toolName = "add_budget", actionId = "a1")
        val encoded = Json { encodeDefaults = true }.encodeToString(entry)
        assertEquals(entry, Json.decodeFromString<MunimAuditEntry>(encoded))
    }

    @Test
    fun `undo action survives encrypted workspace round trip`() {
        val session = StoredMunimSession(
            id = "s-undo",
            title = "Undo test",
            undoKind = "delete_transaction",
            undoTargetId = "tx-1",
            undoExtra = "extra",
            undoLabel = "Undo: add_transaction",
        )
        val encoded = Json { encodeDefaults = true }.encodeToString(session)
        val decoded = Json.decodeFromString<StoredMunimSession>(encoded)
        assertEquals(session, decoded)
        assertEquals(UndoAction("delete_transaction", "tx-1", "extra"), decoded.undoAction())
        assertEquals("Undo: add_transaction", decoded.undoLabel)
        assertNull(StoredMunimSession(id = "fresh").undoAction())
        assertNotNull(decoded.undoAction())
    }
}

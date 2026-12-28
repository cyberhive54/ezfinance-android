package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.BudgetInsert
import com.ezfinance.app.data.model.BudgetLifecycleUpdate
import com.ezfinance.app.data.model.BudgetLogInsert
import com.ezfinance.app.data.model.BudgetLogRow
import com.ezfinance.app.data.model.BudgetRecurringUpdate
import com.ezfinance.app.data.model.BudgetRow
import com.ezfinance.app.data.model.BudgetUpdate
import com.ezfinance.app.data.model.TransactionRow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TODAY = "2026-11-28"
private const val NOW = "2026-11-28T10:00:00Z"

private fun budget(
    id: String = "b1",
    name: String = "Groceries",
    amount: Double = 100.0,
    period: String = "monthly",
    startDate: String? = null,
    endDate: String? = null,
    categoryId: String? = null,
    rollover: Boolean = false,
    recurring: Boolean = false,
    isActive: Boolean = true,
    deletedAt: String? = null,
    notes: String? = null,
) = BudgetRow(
    id = id,
    userId = "user-1",
    name = name,
    amount = amount,
    currency = "USD",
    period = period,
    startDate = startDate,
    endDate = endDate,
    categoryId = categoryId,
    rollover = rollover,
    recurring = recurring,
    isActive = isActive,
    deletedAt = deletedAt,
    notes = notes,
)

private fun entry(
    id: String,
    amount: Double,
    direction: String = "out",
    date: String = "2026-11-10",
    categoryId: String? = null,
    fxRateToUsd: Double = 1.0,
    deletedAt: String? = null,
    source: String = "personal",
    transferPairId: String? = null,
    currency: String = "USD",
) = TransactionRow(
    id = id,
    userId = "user-1",
    amount = amount,
    direction = direction,
    source = source,
    categoryId = categoryId,
    currency = currency,
    fxRateToUsd = fxRateToUsd,
    date = date,
    deletedAt = deletedAt,
    transferPairId = transferPairId,
)

private class FakeBudgetSource(
    private var budgets: MutableList<BudgetRow> = mutableListOf(),
    val logs: MutableList<BudgetLogRow> = mutableListOf(),
    private val entries: List<TransactionRow> = emptyList(),
) : BudgetDataSource {
    var lastUserId: String? = null
        private set

    override suspend fun listBudgets(userId: String) = budgets.toList().also { lastUserId = userId }
    override suspend fun listLogs(userId: String) = logs.toList()
    override suspend fun listPersonalEntries(userId: String) = entries

    override suspend fun insertBudget(row: BudgetInsert): BudgetRow {
        val created = budget(
            id = "new-budget",
            name = row.name,
            amount = row.amount,
            period = row.period,
            startDate = row.startDate,
            endDate = row.endDate,
            categoryId = row.categoryId,
            rollover = row.rollover,
            recurring = row.recurring,
            isActive = row.isActive,
        )
        budgets.add(created)
        return created
    }

    override suspend fun updateBudget(userId: String, id: String, row: BudgetUpdate): BudgetRow {
        val index = budgets.indexOfFirst { it.id == id }.also { check(it >= 0) }
        val updated = budgets[index].copy(
            name = row.name,
            amount = row.amount,
            currency = row.currency,
            period = row.period,
            startDate = row.startDate,
            endDate = row.endDate,
            categoryId = row.categoryId,
            rollover = row.rollover,
            recurring = row.recurring,
            notes = row.notes,
        ).also { budgets[index] = it }
        return updated
    }

    override suspend fun softDelete(userId: String, id: String, row: BudgetLifecycleUpdate): BudgetRow {
        val index = budgets.indexOfFirst { it.id == id }.also { check(it >= 0) }
        budgets[index] = budgets[index].copy(deletedAt = row.deletedAt, isActive = row.isActive)
        return budgets[index]
    }

    override suspend fun deactivate(userId: String, id: String, row: com.ezfinance.app.data.model.BudgetDeactivateUpdate): BudgetRow {
        val index = budgets.indexOfFirst { it.id == id }.also { check(it >= 0) }
        budgets[index] = budgets[index].copy(isActive = row.isActive)
        return budgets[index]
    }

    override suspend fun setRecurring(userId: String, id: String, row: BudgetRecurringUpdate): BudgetRow {
        val index = budgets.indexOfFirst { it.id == id }.also { check(it >= 0) }
        budgets[index] = budgets[index].copy(recurring = row.recurring)
        return budgets[index]
    }

    override suspend fun insertLog(row: BudgetLogInsert): BudgetLogRow {
        val saved = BudgetLogRow(
            id = "log-${logs.size + 1}",
            budgetId = row.budgetId,
            userId = row.userId,
            action = row.action,
            amount = row.amount,
            metadata = row.metadata,
            createdAt = NOW,
        )
        logs.add(saved)
        return saved
    }
}

class BudgetRepositoryTest {

    @Test
    fun `named period ranges are inclusive and anchored on today`() {
        assertEquals(DateSpan("2026-11-23", "2026-11-29"), periodRange("weekly", TODAY))
        assertEquals(DateSpan("2026-11-01", "2026-11-30"), periodRange("monthly", TODAY))
        assertEquals(DateSpan("2026-01-01", "2026-12-31"), periodRange("yearly", TODAY))
        assertEquals(DateSpan(TODAY, TODAY), periodRange("custom", TODAY))
    }

    @Test
    fun `next period advances a whole week month or year`() {
        assertEquals(
            DateSpan("2026-11-30", "2026-12-06"),
            nextPeriodRange(budget(period = "weekly", startDate = "2026-11-23", endDate = "2026-11-29"), TODAY),
        )
        assertEquals(
            DateSpan("2026-12-01", "2026-12-31"),
            nextPeriodRange(budget(startDate = "2026-11-01", endDate = "2026-11-30"), TODAY),
        )
        assertEquals(
            DateSpan("2027-01-01", "2027-12-31"),
            nextPeriodRange(budget(period = "yearly", startDate = "2026-01-01", endDate = "2026-12-31"), TODAY),
        )
    }

    @Test
    fun `custom rollover keeps the original span length`() {
        val result = nextPeriodRange(
            budget(period = "custom", startDate = "2026-11-05", endDate = "2026-11-15"),
            TODAY,
        )
        assertEquals(DateSpan("2026-11-16", "2026-11-26"), result)
    }

    @Test
    fun `spend uses the USD snapshot and only live personal out entries in the period`() {
        val rows = listOf(
            entry("e1", 20.0, fxRateToUsd = 1.5),
            entry("e2", 10.0, date = "2026-11-30"),
            entry("e3", 5.0, direction = "in"),
            entry("e4", 7.0, deletedAt = NOW),
            entry("e5", 8.0, source = "ledger"),
            entry("e6", 9.0, transferPairId = "pair"),
            entry("e7", 3.0, categoryId = "other"),
        )
        assertEquals(43.0, budgetSpent(budget(startDate = "2026-11-01", endDate = "2026-11-30"), rows), 1e-9)
        assertEquals(3.0, budgetSpent(budget(startDate = "2026-11-01", endDate = "2026-11-30", categoryId = "other"), rows), 1e-9)
    }

    @Test
    fun `spend converts USD total into the budget currency (audit C2)`() {
        // INR 10,000 budget; INR entries carry fxRateToUsd 0.012 snapshots.
        val rows = listOf(
            entry("e1", 5000.0, fxRateToUsd = 0.012, currency = "INR"),
            entry("e2", 2500.0, fxRateToUsd = 0.012, currency = "INR"),
        )
        val inrBudget = budget(startDate = "2026-11-01", endDate = "2026-11-30")
        // USD spend is 90.0; converted at the budget-currency rate it is 7,500 INR.
        assertEquals(7500.0, budgetSpent(inrBudget, rows, TODAY, budgetRateToUsd = 0.012), 1e-9)
        val item = buildBudgetItem(inrBudget.copy(amount = 10000.0), 7500.0)
        assertEquals(2500.0, item.remaining, 1e-9)
        assertEquals(75.0, item.percent, 1e-9)
        // Snapshot fallback derivation matches the entries' own currency rate.
        assertEquals(0.012, latestSnapshotRateToUsd(rows, "INR")!!, 1e-12)
    }

    @Test
    fun `grouping puts overall first then category budgets`() {
        val items = listOf(
            budget("c2", categoryId = "cat-2").withSpend(),
            budget("o1").withSpend(),
            budget("c1", categoryId = "cat-1").withSpend(),
        )
        val groups = groupBudgets(items)
        assertEquals(listOf("overall", "cat-2", "cat-1"), groups.map { it.key })
        assertEquals("Overall", groups.first().label)
    }

    @Test
    fun `validation rejects weak amounts missing currencies and broken custom ranges`() {
        assertNull(validateBudgetInput(BudgetInput("Groceries", 100.0, "USD", "monthly", null, null)))
        assertEquals("Give your budget a name.", validateBudgetInput(BudgetInput(" ", 100.0, "USD", "monthly", null, null)))
        assertEquals("Amount must be greater than zero.", validateBudgetInput(BudgetInput("G", 0.0, "USD", "monthly", null, null)))
        assertEquals("Choose a currency", validateBudgetInput(BudgetInput("G", 1.0, "", "monthly", null, null)))
        assertEquals("Choose both start and end dates.", validateBudgetInput(BudgetInput("G", 1.0, "USD", "custom", null, "2026-11-30")))
        assertEquals("End date must be after start date.", validateBudgetInput(BudgetInput("G", 1.0, "USD", "custom", "2026-11-30", "2026-11-01")))
    }

    @Test
    fun `rollover preview clamps to the original amount and never goes negative`() {
        val preview = rolloverPreview(budget(amount = 100.0), spent = 40.0, rollover = 20.0, periodRange("monthly", TODAY))
        assertEquals(80.0, preview.amount, 1e-9)
        assertEquals(100.0, rolloverPreview(budget(amount = 100.0), 5.0, 50.0, periodRange("monthly", TODAY)).amount, 1e-9)
        assertEquals(0.0, rolloverPreview(budget(amount = 100.0), 300.0, 10.0, periodRange("monthly", TODAY)).amount, 1e-9)
    }

    @Test
    fun `load excludes soft deleted budgets and computes spend per budget`() = runBlocking {
        val source = FakeBudgetSource(
            budgets = mutableListOf(budget(), budget("b2", deletedAt = NOW)),
            entries = listOf(entry("e1", 25.0), entry("e2", 25.0, date = "2026-12-02")),
        )
        val snapshot = BudgetRepository(source, { "user-1" }, { NOW }, { TODAY }).load().getOrThrow()
        assertEquals("user-1", source.lastUserId)
        assertEquals(1, snapshot.active.size)
        assertEquals(25.0, snapshot.active.first().spent, 1e-9)
        assertEquals(75.0, snapshot.active.first().remaining, 1e-9)
    }

    @Test
    fun `create validates and writes a created audit log`() = runBlocking {
        val source = FakeBudgetSource()
        val repo = BudgetRepository(source, { "user-1" }, { NOW }, { TODAY })
        assertTrue(repo.create(BudgetInput("", 10.0, "USD", "monthly", null, null)).isFailure)
        val result = repo.create(BudgetInput("New", 10.0, "USD", "monthly", null, null))
        assertTrue(result.isSuccess)
        assertEquals(listOf("created"), source.logs.map { it.action })
    }

    @Test
    fun `soft delete sets the timestamp and writes a deleted log`() = runBlocking {
        val source = FakeBudgetSource(budgets = mutableListOf(budget()))
        BudgetRepository(source, { "user-1" }, { NOW }, { TODAY }).softDelete("b1").getOrThrow()
        assertEquals(NOW, source.listBudgets("user-1").first().deletedAt)
        assertFalse(source.listBudgets("user-1").first().isActive)
        assertEquals(listOf("deleted"), source.logs.map { it.action })
    }

    @Test
    fun `scope markers round-trip and preserve legacy wallet markers and user notes`() {
        val personal = withBudgetScopeMarkers(notes = "weekly shop", personal = true)
        assertTrue(personal!!.contains("[scope:personal]"))
        assertEquals("weekly shop", stripBudgetScopeMarkers(personal))
        assertTrue(isPersonalBudgetNotes(personal))

        val group = withBudgetScopeMarkers(notes = "trip food", groupId = "grp-goa", groupName = "Goa Trip")
        assertTrue(group!!.contains("[group:grp-goa|Goa Trip]"))
        assertEquals("grp-goa", extractBudgetGroupId(group))
        assertEquals("Goa Trip", extractBudgetGroupName(group))
        assertEquals("trip food", stripBudgetScopeMarkers(group))

        val legacy = "[wallet:w-1]\nold note"
        assertEquals("w-1", extractBudgetWalletId(legacy))
        assertEquals("old note", stripBudgetScopeMarkers(legacy))
        assertFalse(isPersonalBudgetNotes(legacy))
    }

    @Test
    fun `grouping orders overall personal wallets then named groups alphabetically`() {
        val items = listOf(
            budget("g2", notes = "[group:g2|Zeta]").withSpend(),
            budget("w1", notes = "[wallet:w1]").withSpend(),
            budget("p1", notes = "[scope:personal]").withSpend(),
            budget("c1", categoryId = "cat-1").withSpend(),
            budget("o1").withSpend(),
            budget("g1", notes = "[group:g1|Alpha]").withSpend(),
        )
        val groups = groupBudgets(items, categoryNames = mapOf("cat-1" to "Bills"), groupNames = mapOf("g1" to "Alpha", "g2" to "Zeta"))
        assertEquals(listOf("overall", "personal", "wallets", "group:g1", "cat-1", "group:g2"), groups.map { it.key })
        assertEquals(listOf("Overall", "Personal", "Wallets", "Alpha", "Bills", "Zeta"), groups.map { it.label })
    }

    @Test
    fun `history groups finished rolled over and archived from logs`() {
        val finished = budget("f1", isActive = false).withSpend()
        val rolled = budget("r1", isActive = false).withSpend()
        val archived = budget("a1", isActive = false).withSpend()
        val logs = listOf(
            BudgetLogRow(id = "l1", budgetId = "r1", userId = "user-1", action = "rollover"),
            BudgetLogRow(id = "l2", budgetId = "a1", userId = "user-1", action = "archived"),
        )
        val groups = budgetHistoryGroups(listOf(finished, rolled, archived), logs)
        assertEquals(listOf(BudgetHistoryStatus.FINISHED, BudgetHistoryStatus.ROLLED_OVER, BudgetHistoryStatus.ARCHIVED), groups.map { it.status })
        assertEquals("f1", groups[0].items.single().budget.id)
        assertEquals("r1", groups[1].items.single().budget.id)
        assertEquals("a1", groups[2].items.single().budget.id)
    }

    @Test
    fun `group scoped budget matches shared entries for that group only`() {
        val shared = entry("s1", 30.0, source = CombinedFinance.SOURCE_SHARED).copy(
            metadata = JsonObject(mapOf("group_id" to JsonPrimitive("grp-goa"))),
        )
        val other = entry("s2", 20.0, source = CombinedFinance.SOURCE_SHARED).copy(
            metadata = JsonObject(mapOf("group_id" to JsonPrimitive("grp-flat"))),
        )
        val personal = entry("p1", 10.0)
        val groupBudget = budget(notes = "[group:grp-goa|Goa Trip]")
        val matched = matchingBudgetEntries(groupBudget, listOf(shared, other, personal), TODAY)
        assertEquals(listOf("s1"), matched.map { it.id })
    }

    @Test
    fun `rollover writes the next budget a rollover log and stops the source recurring`() = runBlocking {
        val source = FakeBudgetSource(
            budgets = mutableListOf(budget(amount = 100.0, recurring = true)),
            entries = listOf(entry("e1", 40.0)),
        )
        val repo = BudgetRepository(source, { "user-1" }, { NOW }, { TODAY })
        val preview = repo.rolloverPreview("b1", 20.0).getOrThrow()
        assertEquals(80.0, preview.amount, 1e-9)

        val next = repo.rollover("b1", 20.0).getOrThrow()
        assertEquals(80.0, next.budget.amount, 1e-9)
        assertEquals(DateSpan("2026-12-01", "2026-12-31"), DateSpan(next.budget.startDate!!, next.budget.endDate!!))
        assertFalse(source.listBudgets("user-1").first { it.id == "b1" }.recurring)
        assertEquals(listOf("rollover"), source.logs.map { it.action })
        assertEquals(2, source.listBudgets("user-1").size)
    }
}

private fun BudgetRow.withSpend() = BudgetItem(this, 0.0, amount, 0.0)

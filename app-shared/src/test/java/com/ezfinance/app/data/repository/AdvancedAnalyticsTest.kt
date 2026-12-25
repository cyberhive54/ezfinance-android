package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.TransactionRow
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

private fun advancedTx(
    id: String,
    amount: Double,
    direction: String,
    date: String,
    source: String = "personal",
    categoryId: String? = null,
    accountId: String? = null,
    currency: String = "USD",
    fxRateToUsd: Double = 1.0,
) = TransactionRow(
    id = id,
    userId = "user-1",
    amount = amount,
    direction = direction,
    source = source,
    accountId = accountId,
    categoryId = categoryId,
    currency = currency,
    fxRateToUsd = fxRateToUsd,
    date = date,
    description = id,
    metadata = JsonObject(emptyMap()),
)

class AdvancedAnalyticsTest {

    private val today = LocalDate.parse("2026-12-31")

    private fun build(
        personal: List<TransactionRow>,
        expenses: List<SplitExpenseRow> = emptyList(),
        shares: List<SplitShareRow> = emptyList(),
        settlements: List<SettlementRow> = emptyList(),
        rangeStart: LocalDate = LocalDate.parse("2026-10-01"),
        rangeEnd: LocalDate = LocalDate.parse("2026-12-31"),
    ) = buildAdvancedAnalytics(
        personal = personal,
        categories = listOf(CategoryRow("c1", "Housing"), CategoryRow("c2", "Food")),
        accounts = listOf(
            AccountRow(
                id = "a1",
                userId = "user-1",
                name = "Bank",
                type = "savings",
                currency = "USD",
                openingBalance = 0.0,
            ),
        ),
        groups = listOf(GroupRow(id = "g1", name = "Goa trip", defaultCurrency = "USD")),
        expenses = expenses,
        shares = shares,
        settlements = settlements,
        rates = emptyList(),
        userId = "user-1",
        rangeStart = rangeStart,
        rangeEnd = rangeEnd,
        today = today,
        displayCurrency = "USD",
    )

    @Test
    fun `custom range totals, savings rate and monthly trend span multiple months`() {
        val result = build(
            personal = listOf(
                advancedTx("inc-oct", 600.0, "in", "2026-10-20"),
                advancedTx("out-nov", 150.0, "out", "2026-11-05", categoryId = "c2", accountId = "a1"),
                advancedTx("out-dec", 300.0, "out", "2026-12-10", categoryId = "c1", accountId = "a1"),
                advancedTx("inc-dec", 900.0, "in", "2026-12-15"),
                // Outside the selected range: excluded from totals and monthly trend.
                advancedTx("inc-before", 500.0, "in", "2026-09-30"),
            ),
        )
        assertEquals("2026-10-01", result.rangeStart)
        assertEquals("2026-12-31", result.rangeEnd)
        assertEquals(1500.0, result.incomeUsd, 1e-9)
        assertEquals(450.0, result.expensesUsd, 1e-9)
        assertEquals(1050.0, result.netUsd, 1e-9)
        assertEquals(70.0, result.savingsRate, 1e-9)
        assertEquals(listOf("2026-10", "2026-11", "2026-12"), result.monthly.map { it.prefix })
        assertEquals(600.0, result.monthly[0].income, 1e-9)
        assertEquals(150.0, result.monthly[1].expenses, 1e-9)
        assertEquals(900.0, result.monthly[2].income, 1e-9)
        assertEquals(300.0, result.monthly[2].expenses, 1e-9)
    }

    @Test
    fun `category and account breakdowns aggregate outflows and skip unconverted rows`() {
        val result = build(
            personal = listOf(
                advancedTx("out-housing", 300.0, "out", "2026-12-02", categoryId = "c1", accountId = "a1"),
                advancedTx("out-food", 120.0, "out", "2026-12-03", categoryId = "c2", accountId = "a1"),
                advancedTx("out-uncat", 80.0, "out", "2026-12-04", accountId = "missing"),
                advancedTx("out-unconverted", 50.0, "out", "2026-12-05", currency = "ZZZ", fxRateToUsd = 0.0),
            ),
        )
        assertEquals(1, result.unconverted)
        assertEquals(500.0, result.expensesUsd, 1e-9)
        val housing = result.byCategory.first { it.name == "Housing" }
        assertEquals("c1", housing.id)
        assertEquals(300.0, housing.amountUsd, 1e-9)
        assertEquals(1, housing.count)
        assertEquals(listOf("Housing", "Food", "Uncategorized"), result.byCategory.map { it.name })
        val bank = result.byAccount.first { it.name == "Bank" }
        assertEquals("a1", bank.id)
        assertEquals(420.0, bank.amountUsd, 1e-9)
        assertEquals(2, bank.count)
        assertEquals("Unspecified", result.byAccount.last().name)
    }

    @Test
    fun `group analytics uses my share, paid amount and settlements within range`() {
        val result = build(
            personal = emptyList(),
            expenses = listOf(
                SplitExpenseRow(
                    id = "e1",
                    groupId = "g1",
                    payerUserId = "user-1",
                    title = "Dinner",
                    amount = 1000.0,
                    currency = "USD",
                    date = "2026-12-01",
                ),
                SplitExpenseRow(
                    id = "e2",
                    groupId = "g1",
                    payerUserId = "user-2",
                    title = "Old trip",
                    amount = 500.0,
                    currency = "USD",
                    date = "2026-09-01",
                ),
            ),
            shares = listOf(
                SplitShareRow(
                    id = "s1",
                    splitExpenseId = "e1",
                    groupId = "g1",
                    userId = "user-1",
                    shareAmount = 250.0,
                    paidAmount = 1000.0,
                    currency = "USD",
                ),
            ),
            settlements = listOf(
                SettlementRow(
                    id = "st1",
                    groupId = "g1",
                    fromUserId = "user-2",
                    toUserId = "user-1",
                    amount = 200.0,
                    currency = "USD",
                    date = "2026-12-12",
                ),
            ),
        )
        assertEquals(1, result.groups.size)
        val group = result.groups.single()
        assertEquals("g1", group.groupId)
        assertEquals("Goa trip", group.name)
        assertEquals(250.0, group.yourShareUsd, 1e-9)
        assertEquals(1000.0, group.youPaidUsd, 1e-9)
        assertEquals(200.0, group.settlementNetUsd, 1e-9)
        assertEquals(1, group.expenseCount)
    }

    @Test
    fun `forecast projects recent 90-day averages into 30 and 90 days`() {
        val result = build(
            personal = listOf(
                advancedTx("inc-oct", 600.0, "in", "2026-10-20"),
                advancedTx("out-nov", 150.0, "out", "2026-11-05"),
                advancedTx("out-dec", 300.0, "out", "2026-12-10"),
                advancedTx("inc-dec", 900.0, "in", "2026-12-15"),
                // Outside the 90-day forecast window, even though inside older history.
                advancedTx("inc-sep", 4000.0, "in", "2026-09-01"),
            ),
        )
        val f30 = result.forecast30
        assertEquals(30, f30.days)
        assertEquals(90, f30.basedOnDays)
        assertEquals(500.0, f30.incomeUsd, 1e-9)
        assertEquals(150.0, f30.expensesUsd, 1e-9)
        assertEquals(350.0, f30.netUsd, 1e-9)
        val f90 = result.forecast90
        assertEquals(1500.0, f90.incomeUsd, 1e-9)
        assertEquals(450.0, f90.expensesUsd, 1e-9)
        assertEquals(1050.0, f90.netUsd, 1e-9)
    }

    @Test
    fun `transfers are excluded from income and spending`() {
        val transfer = advancedTx("t1", 500.0, "out", "2026-12-01").copy(transferPairId = "t2")
        val result = build(
            personal = listOf(
                advancedTx("inc", 100.0, "in", "2026-12-01"),
                transfer,
            ),
        )
        assertEquals(100.0, result.incomeUsd, 1e-9)
        assertEquals(0.0, result.expensesUsd, 1e-9)
        assertTrue(result.transfers >= 1)
    }

    @Test
    fun `reversed range is normalized`() {
        val result = build(
            personal = listOf(advancedTx("inc", 100.0, "in", "2026-12-01")),
            rangeStart = LocalDate.parse("2026-12-31"),
            rangeEnd = LocalDate.parse("2026-10-01"),
        )
        assertEquals("2026-10-01", result.rangeStart)
        assertEquals("2026-12-31", result.rangeEnd)
        assertEquals(100.0, result.incomeUsd, 1e-9)
    }
}

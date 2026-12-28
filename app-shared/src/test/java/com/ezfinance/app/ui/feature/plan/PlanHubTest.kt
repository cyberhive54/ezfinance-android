package com.ezfinance.app.ui.feature.plan

import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.model.BudgetRow
import com.ezfinance.app.data.model.GoalAppearance
import com.ezfinance.app.data.model.GoalRow
import com.ezfinance.app.data.repository.BudgetItem
import com.ezfinance.app.data.repository.BudgetSnapshot
import com.ezfinance.app.data.repository.DerivedGoalStatus
import com.ezfinance.app.data.repository.GoalItem
import com.ezfinance.app.data.repository.GoalsSnapshot
import com.ezfinance.app.data.repository.SubscriptionsSnapshot
import com.ezfinance.app.data.repository.withBillMeta
import com.ezfinance.app.data.repository.withSavingsPotMarker
import org.junit.Assert.assertEquals
import org.junit.Test

class PlanHubTest {

    @Test
    fun `hub summary aggregates counts feet and currency maps`() {
        val budgets = BudgetSnapshot(
            active = listOf(
                BudgetItem(
                    budget = BudgetRow(id = "b1", name = "Groceries", amount = 100.0, currency = "INR", isActive = true),
                    spent = 25.0,
                    remaining = 75.0,
                    percent = 25.0,
                ),
            ),
            history = emptyList(),
            groups = emptyList(),
            logs = emptyList(),
        )
        val goalsSnapshot = GoalsSnapshot(
            goals = listOf(
                GoalItem(
                    goal = GoalRow(id = "g1", name = "Trip", targetAmount = 100.0, currentAmount = 40.0, currency = "INR", status = "active"),
                    status = DerivedGoalStatus.IN_PROGRESS,
                    paused = false,
                    appearance = GoalAppearance(),
                    percent = 40.0,
                ),
                GoalItem(
                    goal = GoalRow(
                        id = "p1",
                        name = "Pot",
                        targetAmount = 0.0,
                        currentAmount = 70.0,
                        currency = "INR",
                        status = "active",
                        notes = withSavingsPotMarker(true, null),
                    ),
                    status = DerivedGoalStatus.IN_PROGRESS,
                    paused = false,
                    appearance = GoalAppearance(),
                    percent = 0.0,
                ),
            ),
            logs = emptyList(),
            priorities = emptyList(),
        )
        val bills = listOf(
            BillRow(
                id = "bill1",
                billNumber = "A",
                billAmount = 200.0,
                notes = withBillMeta("Utilities", "unpaid", "2026-12-20", null, null),
                imageUrl = "ezbill://no-image",
            ),
            BillRow(
                id = "bill2",
                billNumber = "B",
                billAmount = 50.0,
                notes = withBillMeta("General", "paid", "2026-12-01", null, null),
                imageUrl = "ezbill://no-image",
            ),
        )
        val subs = SubscriptionsSnapshot(activeCount = 2, monthlyTotalByCurrency = mapOf("INR" to 748.0))
        val summary = buildPlanHubSummary(
            budgetSnapshot = budgets,
            goalsSnapshot = goalsSnapshot,
            bills = bills,
            subscriptions = subs,
            defaultCurrency = "INR",
            today = "2026-12-27",
        )
        assertEquals(1, summary.activeBudgetCount)
        assertEquals(75.0, summary.budgetRemaining["INR"]!!, 1e-9)
        assertEquals(1, summary.goalCount)
        assertEquals(40.0, summary.goalSaved["INR"]!!, 1e-9)
        assertEquals(1, summary.savingsCount)
        assertEquals(70.0, summary.savingsSaved["INR"]!!, 1e-9)
        assertEquals(2, summary.billCount)
        assertEquals(1, summary.overdueBillCount)
        assertEquals(200.0, summary.unpaidBillTotal["INR"]!!, 1e-9)
        assertEquals(2, summary.activeSubscriptionCount)
        assertEquals(748.0, summary.subscriptionMonthly["INR"]!!, 1e-9)

        val cards = planHubCards(summary) { cur, amt -> "$cur ${amt.toInt()}" }.associateBy { it.page }
        assertEquals("1 active", cards.getValue(PlanPage.BUDGETS).sub)
        assertEquals("INR 75 left", cards.getValue(PlanPage.BUDGETS).foot)
        assertEquals("2 in vault · 1 overdue", cards.getValue(PlanPage.BILLS).sub)
        assertEquals("INR 748/mo", cards.getValue(PlanPage.SUBSCRIPTIONS).foot)
        assertEquals("Monthly", cards.getValue(PlanPage.SUBSCRIPTIONS).footLabel)
        assertEquals(null, cards.getValue(PlanPage.BILLS).footLabel)
    }
}

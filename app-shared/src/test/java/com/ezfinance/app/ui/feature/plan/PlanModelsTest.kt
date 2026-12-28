package com.ezfinance.app.ui.feature.plan

import com.ezfinance.app.ui.navigation.Routes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanModelsTest {

    @Test
    fun `legacy routes map to plan subpages and bills titles follow view`() {
        assertEquals(PlanPage.BUDGETS, planPageForRoute(Routes.BUDGET))
        assertEquals(PlanPage.GOALS, planPageForRoute(Routes.GOALS))
        assertEquals(PlanPage.SAVINGS, planPageForRoute(Routes.SAVINGS))
        assertEquals(PlanPage.BILLS, planPageForRoute(Routes.BILLS))
        assertEquals(PlanPage.SUBSCRIPTIONS, planPageForRoute(Routes.SUBSCRIPTIONS))
        assertEquals(null, planPageForRoute(Routes.PLAN))
        assertEquals(Routes.SAVINGS, PlanPage.SAVINGS.route)
        assertEquals(Routes.PLAN, PlanPage.HUB.route)
        assertEquals("Plan", planPageTitle(PlanPage.HUB))
        assertEquals("Bills vault", planPageTitle(PlanPage.BILLS, PlanBillsView.VAULT))
        assertEquals("Bills receipts", planPageTitle(PlanPage.BILLS, PlanBillsView.RECEIPTS))
        assertEquals("History", planPageTitle(PlanPage.BUDGET_HISTORY))
    }

    @Test
    fun `budgets context menu groups budgets and history at top`() {
        val rows = planMenuModel(PlanPage.BUDGETS, PlanBillsView.VAULT)
        assertTrue(rows.first() is PlanMenuRow.Group)
        val group = rows.first() as PlanMenuRow.Group
        assertEquals("Budgets", group.group.title)
        assertEquals(listOf("Budgets", "History"), group.group.children.map { it.title })
        assertTrue(group.group.children[0].selected)
        assertEquals(
            listOf("Budgets", "Goals", "Savings", "Bills", "Subscriptions"),
            rows.mapNotNull { row ->
                when (row) {
                    is PlanMenuRow.Group -> row.group.title
                    is PlanMenuRow.Item -> row.item.title
                }
            },
        )
        val history = planMenuModel(PlanPage.BUDGET_HISTORY, PlanBillsView.VAULT).first() as PlanMenuRow.Group
        assertTrue(history.group.children[1].selected)
    }

    @Test
    fun `bills context menu groups vault and receipts and only in bills context`() {
        val rows = planMenuModel(PlanPage.BILLS, PlanBillsView.RECEIPTS)
        val group = rows.filterIsInstance<PlanMenuRow.Group>().single()
        assertEquals("Bills", group.group.title)
        assertEquals(listOf("Vault", "Receipts"), group.group.children.map { it.title })
        assertEquals(PlanBillsView.RECEIPTS, group.group.children[1].billsView)
        assertTrue(group.group.children[1].selected)
        assertEquals(
            listOf("Budgets", "Goals", "Savings", "Bills", "Subscriptions"),
            rows.mapNotNull { row ->
                when (row) {
                    is PlanMenuRow.Group -> row.group.title
                    is PlanMenuRow.Item -> row.item.title
                }
            },
        )
        // No Context-specific groups elsewhere.
        val goalsRows = planMenuModel(PlanPage.GOALS)
        assertTrue(goalsRows.none { it is PlanMenuRow.Group })
        val goalsItems = goalsRows.filterIsInstance<PlanMenuRow.Item>().map { it.item.title }
        assertEquals(listOf("Budgets", "Goals", "Savings", "Bills", "Subscriptions"), goalsItems)
        assertTrue(goalsRows.filterIsInstance<PlanMenuRow.Item>().first { it.item.page == PlanPage.GOALS }.item.selected)
    }

    @Test
    fun `hub cards match prototype copy and multi currency formatting`() {
        val summary = PlanHubSummary(
            activeBudgetCount = 2,
            budgetRemaining = linkedMapOf("INR" to 9000.0, "USD" to 20.0),
            goalCount = 1,
            goalSaved = mapOf("INR" to 5000.0),
            savingsCount = 1,
            savingsSaved = emptyMap(),
            billCount = 3,
            overdueBillCount = 2,
            unpaidBillTotal = mapOf("INR" to 1840.0),
            activeSubscriptionCount = 2,
            subscriptionMonthly = mapOf("INR" to 748.0),
        )
        val cards = planHubCards(summary) { cur, amt -> "$cur ${amt.toInt()}" }
        assertEquals(
            listOf(PlanPage.BUDGETS, PlanPage.GOALS, PlanPage.SAVINGS, PlanPage.BILLS, PlanPage.SUBSCRIPTIONS),
            cards.map { it.page },
        )
        val byPage = cards.associateBy { it.page }
        assertEquals("2 active", byPage.getValue(PlanPage.BUDGETS).sub)
        assertEquals("INR 9000 · USD 20 left", byPage.getValue(PlanPage.BUDGETS).foot)
        assertEquals("1 goal", byPage.getValue(PlanPage.GOALS).sub)
        assertEquals("INR 5000 saved", byPage.getValue(PlanPage.GOALS).foot)
        // 2026-12-28 hub refinement: Budgets is the wide hero card; Savings pairs with Goals.
        assertTrue(byPage.getValue(PlanPage.BUDGETS).wide)
        assertTrue(!byPage.getValue(PlanPage.SAVINGS).wide)
        assertEquals("1 active", byPage.getValue(PlanPage.SAVINGS).sub)
        assertEquals("No savings yet", byPage.getValue(PlanPage.SAVINGS).foot)
        assertEquals("3 in vault · 2 overdue", byPage.getValue(PlanPage.BILLS).sub)
        assertEquals("INR 1840 unpaid", byPage.getValue(PlanPage.BILLS).foot)
        assertEquals("2 active", byPage.getValue(PlanPage.SUBSCRIPTIONS).sub)
        assertEquals("INR 748/mo", byPage.getValue(PlanPage.SUBSCRIPTIONS).foot)
        assertEquals("Monthly", byPage.getValue(PlanPage.SUBSCRIPTIONS).footLabel)
        assertEquals(null, byPage.getValue(PlanPage.BILLS).footLabel)
        assertEquals(null, byPage.getValue(PlanPage.BUDGETS).footLabel)
    }

    @Test
    fun `hub cards show empty copy without data`() {
        val cards = planHubCards(PlanHubSummary()) { _, _ -> "x" }
        val byPage = cards.associateBy { it.page }
        assertEquals("No budgets yet", byPage.getValue(PlanPage.BUDGETS).foot)
        assertEquals("0 goals", byPage.getValue(PlanPage.GOALS).sub)
        assertEquals("No goals yet", byPage.getValue(PlanPage.GOALS).foot)
        assertEquals("No savings yet", byPage.getValue(PlanPage.SAVINGS).foot)
        assertEquals("0 in vault", byPage.getValue(PlanPage.BILLS).sub)
        assertEquals("No unpaid bills", byPage.getValue(PlanPage.BILLS).foot)
        assertEquals("No subscriptions yet", byPage.getValue(PlanPage.SUBSCRIPTIONS).foot)
        assertEquals(null, byPage.getValue(PlanPage.SUBSCRIPTIONS).footLabel)
    }

    @Test
    fun `hub sections keep layout grouping with budgets wide and commitments pair last`() {
        assertEquals(
            listOf(PlanPage.BUDGETS, PlanPage.GOALS, PlanPage.SAVINGS, PlanPage.BILLS, PlanPage.SUBSCRIPTIONS),
            PLAN_HUB_SECTIONS.map { it.page },
        )
        assertEquals(listOf(PlanPage.BUDGETS), PLAN_HUB_SECTIONS.filter { it.wide }.map { it.page })
    }

    @Test
    fun `chrome state navigates pages bills view and menu selection`() {
        val chrome = PlanChromeState()
        assertTrue(chrome.page == PlanPage.HUB)
        chrome.openPage(PlanPage.BUDGETS)
        assertEquals("Budgets", chrome.title)
        chrome.openHistory()
        assertEquals(PlanPage.BUDGET_HISTORY, chrome.page)
        chrome.openBillsView(PlanBillsView.RECEIPTS)
        assertEquals("Bills receipts", chrome.title)
        chrome.toggleMenu()
        assertTrue(chrome.menuOpen)
        chrome.selectMenuItem(PlanMenuItem(PlanPage.BILLS, "Vault", "layers", "#FF9F0A", PlanBillsView.VAULT))
        assertEquals(PlanBillsView.VAULT, chrome.billsView)
        assertTrue(!chrome.menuOpen)
        chrome.openHub()
        assertEquals(PlanPage.HUB, chrome.page)
    }
}

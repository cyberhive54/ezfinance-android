package com.ezfinance.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DockStateTest {

    @Test
    fun `five destination hubs in locked v3 order`() {
        assertEquals(listOf("home", "wallets", "plan", "splits", "insights"), Hubs.all)
        assertEquals(Routes.OVERVIEW, DockGraph.root(Hubs.HOME))
        assertEquals(Routes.ACCOUNTS, DockGraph.root(Hubs.WALLETS))
        assertEquals(Routes.PLAN, DockGraph.root(Hubs.PLAN))
        assertEquals(Routes.SHARED, DockGraph.root(Hubs.SPLITS))
        assertEquals(Routes.INSIGHTS, DockGraph.root(Hubs.INSIGHTS))
        assertEquals("Home", DockGraph.label(Hubs.HOME))
        assertEquals("Wallets", DockGraph.label(Hubs.WALLETS))
        assertEquals("Plan", DockGraph.label(Hubs.PLAN))
        assertEquals("Splits", DockGraph.label(Hubs.SPLITS))
        assertEquals("Insights", DockGraph.label(Hubs.INSIGHTS))
    }

    @Test
    fun `hub page groups map secondary routes back to their dock hub`() {
        assertEquals(
            listOf("Home", "Transactions", "History"),
            DockGraph.pages[Hubs.HOME]!!.map { it.label },
        )
        assertEquals(
            listOf("Wallets"),
            DockGraph.pages[Hubs.WALLETS]!!.map { it.label },
        )
        assertEquals(
            listOf("Plan", "Budgets", "Goals", "Savings", "Bills", "Subscriptions"),
            DockGraph.pages[Hubs.PLAN]!!.map { it.label },
        )
        assertEquals(
            listOf("Splits"),
            DockGraph.pages[Hubs.SPLITS]!!.map { it.label },
        )
        assertEquals(
            listOf("Insights", "Reports"),
            DockGraph.pages[Hubs.INSIGHTS]!!.map { it.label },
        )
    }

    @Test
    fun `utility routes are in no hub page list`() {
        val allPages = DockGraph.pages.values.flatten().map { it.route }
        assertTrue(Routes.IMPORT !in allPages)
        assertTrue(allPages.none { it == Routes.SETTINGS })
        assertTrue(allPages.none { it == Routes.INBOX })
    }

    @Test
    fun `every hub page maps back to exactly one hub`() {
        DockGraph.pages.forEach { (hub, pages) ->
            pages.forEach { page -> assertEquals(hub, DockGraph.hubFor(page.route)) }
        }
        assertEquals(Hubs.PLAN, DockGraph.hubFor(Routes.PLAN))
        assertEquals(Hubs.PLAN, DockGraph.hubFor(Routes.BUDGET))
        assertEquals(Hubs.PLAN, DockGraph.hubFor(Routes.GOALS))
        assertEquals(Hubs.PLAN, DockGraph.hubFor(Routes.SAVINGS))
        assertEquals(Hubs.PLAN, DockGraph.hubFor(Routes.BILLS))
        assertEquals(Hubs.PLAN, DockGraph.hubFor(Routes.SUBSCRIPTIONS))
        assertEquals(Hubs.HOME, DockGraph.hubFor(Routes.HISTORY))
        assertEquals(Hubs.INSIGHTS, DockGraph.hubFor(Routes.REPORTS))
        assertNull(DockGraph.hubFor(Routes.INBOX))
        assertNull(DockGraph.hubFor(Routes.SETTINGS))
        assertNull(DockGraph.hubFor(Routes.IMPORT))
    }

    @Test
    fun `page labels and hub labels`() {
        assertEquals("Budgets", DockGraph.pageLabel(Routes.BUDGET))
        assertEquals("Home", DockGraph.label(Hubs.HOME))
        assertEquals("Splits", DockGraph.label(Hubs.SPLITS))
        assertEquals("Insights", DockGraph.label(Hubs.INSIGHTS))
        assertEquals("", DockGraph.label("inbox"))
        assertNull(DockGraph.pageLabel(Routes.SETTINGS))
    }

    @Test
    fun `plan legacy routes map to Plan subpages`() {
        assertEquals(com.ezfinance.app.ui.feature.plan.PlanPage.BUDGETS, com.ezfinance.app.ui.feature.plan.planPageForRoute(Routes.BUDGET))
        assertEquals(com.ezfinance.app.ui.feature.plan.PlanPage.GOALS, com.ezfinance.app.ui.feature.plan.planPageForRoute(Routes.GOALS))
        assertEquals(com.ezfinance.app.ui.feature.plan.PlanPage.SAVINGS, com.ezfinance.app.ui.feature.plan.planPageForRoute(Routes.SAVINGS))
        assertEquals(com.ezfinance.app.ui.feature.plan.PlanPage.BILLS, com.ezfinance.app.ui.feature.plan.planPageForRoute(Routes.BILLS))
        assertEquals(com.ezfinance.app.ui.feature.plan.PlanPage.SUBSCRIPTIONS, com.ezfinance.app.ui.feature.plan.planPageForRoute(Routes.SUBSCRIPTIONS))
        assertEquals(Routes.PLAN, DockGraph.root(Hubs.PLAN))
        assertNull(com.ezfinance.app.ui.feature.plan.planPageForRoute(Routes.PLAN))
        assertNull(com.ezfinance.app.ui.feature.plan.planPageForRoute(Routes.ACCOUNTS))
    }

    @Test
    fun `legacy hub mapping falls back to v2 ids and roots`() {
        assertEquals("home", legacyHubFor(Hubs.HOME))
        assertEquals("accounts", legacyHubFor(Hubs.WALLETS))
        assertEquals("accounts", legacyHubFor(Hubs.PLAN))
        assertEquals("shared", legacyHubFor(Hubs.SPLITS))
        assertEquals("insights", legacyHubFor(Hubs.INSIGHTS))
        assertEquals(listOf("home", "accounts", "shared", "insights"), LEGACY_DOCK_HUBS)
        assertEquals(Routes.ACCOUNTS, legacyHubRoot("accounts"))
        assertEquals(Routes.SHARED, legacyHubRoot("shared"))
        assertEquals(Routes.INSIGHTS, legacyHubRoot("insights"))
        assertEquals(Routes.OVERVIEW, legacyHubRoot("home"))
        // Legacy dock keeps its centre-plus slot geometry for the fallback.
        assertEquals(5, DOCK_SLOT_COUNT)
        assertEquals(2, DOCK_CENTER_SLOT)
        assertEquals(listOf(0, 1, 3, 4), LEGACY_DOCK_HUBS.indices.map { dockVisualSlotIndex(it) })
    }

    @Test
    fun `puck centres on middle slots and clamps inward at both edge slots (legacy)`() {
        val slotW = 63.2f
        val dockW = 336f
        assertEquals(3f, dockPuckLeftDp(0, slotW, dockW), 0.001f)
        assertEquals(7f + 2 * 65.2f + (63.2f - 74f) / 2f, dockPuckLeftDp(2, slotW, dockW), 0.001f)
        assertEquals(259f, dockPuckLeftDp(4, slotW, dockW), 0.001f)
    }

    @Test
    fun `hub roots are the first page in each hub`() {
        Hubs.all.forEach { hub ->
            assertEquals(DockGraph.pages[hub]!!.first().route, DockGraph.root(hub))
        }
    }

    @Test
    fun `compact progress drives height puck and labels linearly at the same pace`() {
        assertEquals(60f, compactBarHeightDp(0f), 0.001f)
        assertEquals(54f, compactBarHeightDp(0.5f), 0.001f)
        assertEquals(48f, compactBarHeightDp(1f), 0.001f)
        assertEquals(52f, compactPuckHeightDp(0f), 0.001f)
        assertEquals(36f, compactPuckHeightDp(1f), 0.001f)
        assertEquals(1f, compactInactiveLabelAlpha(0f), 0.001f)
        assertEquals(0.5f, compactInactiveLabelAlpha(0.5f), 0.001f)
        assertEquals(0f, compactInactiveLabelAlpha(1f), 0.001f)
        // Out-of-range progress is clamped.
        assertEquals(48f, compactBarHeightDp(3f), 0.001f)
        assertEquals(60f, compactBarHeightDp(-2f), 0.001f)
    }

    @Test
    fun `compact active slot grows while the other four share the remainder`() {
        val dockW = 320f
        val pillW = 92f
        val usable = dockW - 12f - 8f
        val rest = usable / 5f
        assertEquals(rest, compactActiveSlotWidthDp(dockW, pillW, 0f), 0.001f)
        assertEquals(pillW, compactActiveSlotWidthDp(dockW, pillW, 1f), 0.001f)
        assertEquals((rest + pillW) / 2f, compactActiveSlotWidthDp(dockW, pillW, 0.5f), 0.001f)

        // Slot geometry tiles the full usable width with no overlap at any progress.
        for (p in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val activeW = compactActiveSlotWidthDp(dockW, pillW, p)
            val lefts = Hubs.all.indices.map { compactSlotLeftDp(it, 2, dockW, activeW) }
            assertEquals(6f, lefts.first(), 0.001f)
            val lastLeft = lefts.last()
            val lastW = (usable - activeW) / 4f
            assertEquals(dockW - 6f, lastLeft + lastW, 0.01f)
            lefts.zipWithNext().forEach { (a, b) -> assertTrue(b > a) }
            // Active slot centre stays inside its own bounds.
            val center = compactActiveSlotCenterDp(2, dockW, pillW, p)
            assertTrue(center > lefts[2])
            assertTrue(center < lefts[2] + activeW)
        }
    }

    @Test
    fun `compact puck morphs from 74 to the active pill and stays clamped inside`() {
        val pillW = 92f
        assertEquals(74f, compactPuckWidthDp(pillW, 0f), 0.001f)
        assertEquals(pillW, compactPuckWidthDp(pillW, 1f), 0.001f)
        assertEquals(83f, compactPuckWidthDp(pillW, 0.5f), 0.001f)
        // Never narrower than 56dp even for a tiny label.
        assertEquals(56f, compactPuckWidthDp(40f, 1f), 0.001f)
        // Clamped inside the dock with the 3dp inner margin at the first/last slot.
        assertEquals(3f, compactPuckLeftDp(centerDp = 10f, puckWidthDp = 74f, dockWidthDp = 336f), 0.001f)
        assertEquals(336f - 3f - 74f, compactPuckLeftDp(centerDp = 330f, puckWidthDp = 74f, dockWidthDp = 336f), 0.001f)
        assertEquals(131f, compactPuckLeftDp(centerDp = 168f, puckWidthDp = 74f, dockWidthDp = 336f), 0.001f)
    }

    @Test
    fun `add button geometry is a compact circle beside the dock`() {
        assertNotNull(com.ezfinance.app.ui.feature.plan.PlanPage.BUDGETS)
        assertEquals(56f, DOCK_ADD_BUTTON_SIZE_DP, 0.001f)
        assertEquals(8f, DOCK_ADD_GAP_DP, 0.001f)
        // 360dp phone: 336dp row - 8 gap - 56 button = 272dp dock -> 50.4dp slots.
        val dockWidth = 360f - 24f - 8f - 56f
        val slot = (dockWidth - 12f - 8f) / 5f
        assertTrue(slot >= 48f)
    }
}

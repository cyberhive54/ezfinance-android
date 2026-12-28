package com.ezfinance.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutesTest {

    @Test
    fun `graph has unified hub roots plus all reachable destinations`() {
        assertEquals(16, Routes.all.size)
        assertEquals(Routes.all.size, Routes.all.toSet().size)
        assertEquals(5, Routes.bottomTabs.size)
        assertTrue(Routes.PLAN in Routes.all)
        assertTrue(Routes.SHARED in Routes.all)
        assertTrue(Routes.INSIGHTS in Routes.all)
        assertTrue(Routes.REPORTS in Routes.all)
        assertTrue(Routes.SAVINGS in Routes.all)
        assertTrue(Routes.SUBSCRIPTIONS in Routes.all)
        assertTrue(Routes.SETTINGS in Routes.all)
        assertTrue(Routes.HISTORY in Routes.all)
        assertTrue(Routes.INBOX in Routes.all)
        assertTrue(Routes.all.all { Routes.label(it).isNotBlank() })
    }

    @Test
    fun `bottom tabs are Home, Wallets, Plan, Splits, and Insights`() {
        assertEquals(
            listOf(Routes.OVERVIEW, Routes.ACCOUNTS, Routes.PLAN, Routes.SHARED, Routes.INSIGHTS),
            Routes.bottomTabs,
        )
        assertTrue(Routes.SETTINGS !in Routes.bottomTabs)
        assertTrue(Routes.INBOX !in Routes.bottomTabs)
    }

    @Test
    fun `tab index and route at round trip`() {
        Routes.all.forEachIndexed { index, route ->
            assertEquals(index, tabIndex(route))
            assertEquals(route, routeAt(index))
        }
    }

    @Test
    fun `unknown routes fall back to overview`() {
        assertEquals(0, tabIndex("unknown"))
        assertEquals(Routes.OVERVIEW, routeAt(99))
        assertEquals(Routes.OVERVIEW, routeAt(-1))
    }

    @Test
    fun `labels for unified and utility routes`() {
        assertEquals("Home", Routes.label(Routes.OVERVIEW))
        assertEquals("Wallets", Routes.label(Routes.ACCOUNTS))
        assertEquals("Plan", Routes.label(Routes.PLAN))
        assertEquals("Splits", Routes.label(Routes.SHARED))
        assertEquals("Insights", Routes.label(Routes.INSIGHTS))
        assertEquals("Inbox", Routes.label(Routes.INBOX))
        assertEquals("Reports", Routes.label(Routes.REPORTS))
        assertEquals("History", Routes.label(Routes.HISTORY))
    }

    @Test
    fun `import is a utility route reachable from module actions only`() {
        assertEquals("Import", Routes.label(Routes.IMPORT))
        assertFalse(Routes.IMPORT in Routes.all)
        assertEquals(Routes.OVERVIEW, singlePathNavigate(Routes.OVERVIEW, Routes.IMPORT))
    }

    @Test
    fun `single path navigation stays inside the graph`() {
        assertEquals(Routes.ACCOUNTS, singlePathNavigate(Routes.OVERVIEW, Routes.ACCOUNTS))
        assertEquals(Routes.PLAN, singlePathNavigate(Routes.OVERVIEW, Routes.PLAN))
        assertEquals(Routes.SHARED, singlePathNavigate(Routes.OVERVIEW, Routes.SHARED))
        assertEquals(Routes.INSIGHTS, singlePathNavigate(Routes.OVERVIEW, Routes.INSIGHTS))
        assertEquals(Routes.INBOX, singlePathNavigate(Routes.OVERVIEW, Routes.INBOX))
        assertEquals(Routes.ACCOUNTS, singlePathNavigate(Routes.ACCOUNTS, Routes.ACCOUNTS))
        assertEquals(Routes.BUDGET, singlePathNavigate(Routes.BUDGET, "not-a-route"))
    }

    @Test
    fun `settings subroutes are settings routes with labels`() {
        assertTrue(isSettingsRoute(Routes.SETTINGS))
        assertTrue(isSettingsRoute(Routes.SETTINGS_PROFILE))
        assertTrue(isSettingsRoute(Routes.SETTINGS_EXCHANGE))
        assertFalse(isSettingsRoute(Routes.OVERVIEW))
        assertFalse(isSettingsRoute("settingsx"))
        assertEquals("Profile", Routes.label(Routes.SETTINGS_PROFILE))
        assertEquals("Exchange rates", Routes.label(Routes.SETTINGS_EXCHANGE))
        assertEquals("Dock", Routes.label(Routes.SETTINGS_DOCK))
        assertEquals("Privacy & Lock", Routes.label(Routes.SETTINGS_PRIVACY))
        assertEquals("Sound & Haptics", Routes.label(Routes.SETTINGS_SOUND))
        assertEquals("Export & Backup", Routes.label(Routes.SETTINGS_EXPORT_BACKUP))
        assertTrue(isSettingsRoute(Routes.SETTINGS_PRIVACY))
        assertTrue(isSettingsRoute(Routes.SETTINGS_IMPORT))
        assertEquals(16, Routes.all.size)
        assertEquals(
            Routes.SETTINGS_FORMATTING,
            singlePathNavigate(Routes.SETTINGS, Routes.SETTINGS_FORMATTING),
        )
    }

    @Test
    fun `wallet detail is a full screen subpage under wallets`() {
        val route = walletDetailRoute("w-1")
        assertEquals("wallet_detail/w-1", route)
        assertTrue(isFullScreenWalletRoute(route))
        assertFalse(isFullScreenWalletRoute(Routes.ACCOUNTS))
        assertEquals(Routes.ACCOUNTS, hubRouteFor(route))
        assertEquals("Wallet", Routes.label(route))
        assertEquals(16, Routes.all.size)
    }

    @Test
    fun `every overview card is navigable or explicitly informational`() {
        val cards = com.ezfinance.app.ui.feature.overview.OverviewCards
        assertTrue(cards.navigableRoutes.isNotEmpty())
        assertEquals(cards.navigableRoutes.size, cards.navigableRoutes.toSet().size)
        assertTrue(cards.navigableRoutes.all { it in Routes.all })
        assertTrue(cards.informational.all { it.isNotBlank() })
        assertTrue(Routes.BUDGET in cards.navigableRoutes)
        assertTrue(Routes.SHARED in cards.navigableRoutes)
    }
}

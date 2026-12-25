package com.ezfinance.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationDeepLinkTest {

    @Test
    fun `support notifications and home map to deep link targets`() {
        assertEquals(DeepLinkTarget.SUPPORT, deepLinkTarget("ezfinance://support/thread-1"))
        assertEquals(DeepLinkTarget.SUPPORT, deepLinkTarget("ezfinance://support?id=thread-1"))
        assertEquals(DeepLinkTarget.NOTIFICATIONS, deepLinkTarget("ezfinance://notifications"))
        assertEquals(DeepLinkTarget.HOME, deepLinkTarget("ezfinance://home"))
    }

    @Test
    fun `support thread id and route helpers round trip`() {
        assertEquals("thread-1", supportThreadId("ezfinance://support/thread-1"))
        assertEquals("thread 1", supportThreadId("ezfinance://support/thread%201"))
        assertEquals("settings/support/thread/thread-1", supportThreadRoute("thread-1"))
        assertEquals("settings/support/thread/thread%201", supportThreadRoute("thread 1"))
        assertTrue(isSettingsRoute(supportThreadRoute("thread-1")))
    }

    @Test
    fun `support and notification routes are labelled`() {
        assertEquals("Support Centre", Routes.label(Routes.SETTINGS_SUPPORT))
        assertEquals("Support thread", Routes.label(Routes.SETTINGS_SUPPORT_THREAD))
        assertEquals("Notifications", Routes.label(Routes.NOTIFICATIONS))
        assertTrue(isSettingsRoute(Routes.SETTINGS_SUPPORT))
        assertTrue(isSettingsRoute(Routes.SETTINGS_SUPPORT_THREAD))
        assertTrue(isSettingsRoute(Routes.NOTIFICATIONS))
        assertEquals(Routes.NOTIFICATIONS, singlePathNavigate(Routes.OVERVIEW, Routes.NOTIFICATIONS))
        assertEquals(Routes.SETTINGS_SUPPORT, singlePathNavigate(Routes.OVERVIEW, Routes.SETTINGS_SUPPORT))
    }
}

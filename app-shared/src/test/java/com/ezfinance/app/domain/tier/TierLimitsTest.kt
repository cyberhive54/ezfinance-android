package com.ezfinance.app.domain.tier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TierLimitsTest {

    @Test
    fun freeCoreEntitiesAreUnlimitedAndOnlyOnlineGroupsAreCapped() {
        val free = TierLimits.Free
        assertNull(free.wallets)
        assertNull(free.budgets)
        assertNull(free.goals)
        assertNull(free.bills)
        assertNull(free.subscriptions)
        assertEquals(2, free.onlineGroups)
        for (kind in listOf(
            CapKind.WALLETS,
            CapKind.BUDGETS,
            CapKind.GOALS,
            CapKind.BILLS,
            CapKind.SUBSCRIPTIONS,
        )) {
            assertNull(kind.name, free.limitFor(kind))
            assertTrue(kind.name, free.allows(kind, 1_000))
            assertNull(kind.name, free.remaining(kind, 1_000))
        }
    }

    @Test
    fun cloudProCoreIsUnlimitedAndOnlineGroupsCapAtTwenty() {
        val pro = TierLimits.Pro
        for (kind in CapKind.entries - CapKind.ONLINE_GROUPS) {
            assertNull(kind.name, pro.limitFor(kind))
            assertTrue(kind.name, pro.allows(kind, 1_000))
            assertNull(kind.name, pro.remaining(kind, 1_000))
        }
        assertEquals(20, pro.limitFor(CapKind.ONLINE_GROUPS))
        assertTrue(pro.allows(CapKind.ONLINE_GROUPS, 19))
        assertFalse(pro.allows(CapKind.ONLINE_GROUPS, 20))
    }

    @Test
    fun freeOnlineGroupAllowsTwoAndBlocksThird() {
        val free = TierLimits.Free
        assertEquals(2, free.limitFor(CapKind.ONLINE_GROUPS))
        assertTrue(free.allows(CapKind.ONLINE_GROUPS, 0))
        assertTrue(free.allows(CapKind.ONLINE_GROUPS, 1))
        assertFalse(free.allows(CapKind.ONLINE_GROUPS, 2))
        assertEquals(2, free.remaining(CapKind.ONLINE_GROUPS, 0))
        assertEquals(1, free.remaining(CapKind.ONLINE_GROUPS, 1))
        assertEquals(0, free.remaining(CapKind.ONLINE_GROUPS, 2))
        assertEquals(0, free.remaining(CapKind.ONLINE_GROUPS, 7))
    }

    @Test
    fun topLevelHelpersDelegateToLimits() {
        val free = TierLimits.Free
        assertTrue(free.allows(currentCount = 0, limit = 2))
        assertFalse(free.allows(currentCount = 2, limit = 2))
        assertTrue(free.allows(currentCount = 999, limit = null))
        assertNull(free.remaining(currentCount = 2, limit = null))
        assertEquals(2, free.remaining(currentCount = 1, limit = 3))
    }

    @Test
    fun limitsAreSelectedByCloudTier() {
        assertEquals(TierLimits.Free, limitsFor(Tier.FREE))
        assertEquals(TierLimits.Pro, limitsFor(Tier.PRO))
    }

    @Test
    fun featureMatrixContainsRevisionFeaturesAndClassifiesCloudFeatures() {
        assertEquals(
            setOf(
                Feature.CLOUD_SYNC,
                Feature.ONLINE_GROUP,
                Feature.ONLINE_TRIP,
                Feature.ADVANCED_ANALYTICS,
                Feature.REPORTS,
                Feature.ADVANCED_EXPORT,
                Feature.PREMIUM_THEME,
                Feature.CUSTOM_CATEGORY_COLOR,
                Feature.LOCAL_TRIP_PLANNER,
                Feature.APP_ICONS,
                Feature.ADVANCED_WIDGETS,
            ),
            Feature.entries.toSet(),
        )
        assertEquals(
            setOf(Feature.CLOUD_SYNC, Feature.ONLINE_GROUP, Feature.ONLINE_TRIP),
            Feature.entries.filter { it.requiresCloud }.toSet(),
        )
        for (feature in Feature.entries) {
            assertFalse("$feature must be gated on Free", featureAllowed(feature, localPro = false, cloudPro = false))
            assertTrue("$feature must be allowed on Cloud", featureAllowed(feature, localPro = true, cloudPro = true))
            if (feature.requiresCloud) {
                assertFalse("$feature must not unlock from Local Lifetime", featureAllowed(feature, localPro = true, cloudPro = false))
            } else {
                assertTrue("$feature must unlock from Local Lifetime", featureAllowed(feature, localPro = true, cloudPro = false))
            }
        }
    }
}

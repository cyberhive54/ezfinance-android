package com.ezfinance.app.domain.tier

import com.ezfinance.app.data.entitlement.BillingProvider
import com.ezfinance.app.data.entitlement.ReceiptClaims
import com.ezfinance.app.data.entitlement.SignedEntitlement
import com.ezfinance.app.data.entitlement.TierSnapshot
import com.ezfinance.app.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntitlementRulesTest {

    private val now = 1_800_000_000_000L
    private val day = 24L * 60L * 60L * 1000L
    private val user = "user-1"

    private fun snapshot(
        claims: ReceiptClaims = ReceiptClaims(
            userId = user,
            tier = Tier.PRO,
            status = EntitlementStatus.ACTIVE,
            currentPeriodEnd = now + 10 * day,
            issuedAt = now - day,
            keyId = "k1",
        ),
        verified: Boolean = true,
        loaded: Boolean = true,
        status: EntitlementStatus = claims.status,
    ): TierSnapshot = TierSnapshot(
        tier = claims.tier,
        status = status,
        currentPeriodEnd = claims.currentPeriodEnd,
        trialEnd = claims.trialEnd,
        trialUsed = claims.trialUsed,
        provider = BillingProvider.MANUAL,
        attachmentLimitMb = claims.attachmentLimitMb,
        lastVerifiedAt = now,
        signedReceipt = SignedEntitlement("k1", "payload", "signature"),
        claims = claims,
        receiptVerified = verified,
        loaded = loaded,
    )

    @Test
    fun coldStartNotLoadedIsFree() {
        val access = EntitlementRules.effective(TierSnapshot(), now, user)
        assertFalse(access.isPro)
        assertEquals(EntitlementStatus.NONE, access.status)
    }

    @Test
    fun activeReceiptWithinPeriodIsPro() {
        val access = EntitlementRules.effective(snapshot(), now, user)
        assertTrue(access.isPro)
        assertFalse(access.inGrace)
        assertFalse(access.isTrialing)
        assertEquals(EntitlementStatus.ACTIVE, access.status)
        assertEquals(500, access.attachmentLimitMb)
        assertTrue(access.canUse(Feature.CLOUD_SYNC))
        assertTrue(access.canUse(Feature.REPORTS))
        assertNull(access.limitFor(CapKind.WALLETS))
        assertTrue(access.limits().allows(CapKind.WALLETS, 500))
    }

    @Test
    fun trialingReceiptIsProUntilTrialEnd() {
        val claims = ReceiptClaims(
            userId = user,
            tier = Tier.PRO,
            status = EntitlementStatus.TRIALING,
            currentPeriodEnd = now + 6 * day,
            trialEnd = now + 6 * day,
            trialUsed = true,
            issuedAt = now - day,
            keyId = "k1",
        )
        val beforeEnd = EntitlementRules.effective(snapshot(claims), now, user)
        assertTrue(beforeEnd.isPro)
        assertTrue(beforeEnd.isTrialing)
        assertFalse(beforeEnd.inGrace)

        val afterEnd = EntitlementRules.effective(snapshot(claims), now + 7 * day, user)
        assertTrue(afterEnd.isPro)
        assertTrue(afterEnd.inGrace)
        assertFalse(afterEnd.isTrialing)
        assertEquals(EntitlementStatus.GRACE, afterEnd.status)
    }

    @Test
    fun trialEndCapsEffectiveEndWhenEarlierThanPeriodEnd() {
        val claims = ReceiptClaims(
            userId = user,
            tier = Tier.PRO,
            status = EntitlementStatus.TRIALING,
            currentPeriodEnd = now + 30 * day,
            trialEnd = now + 2 * day,
            issuedAt = now,
            keyId = "k1",
        )
        val access = EntitlementRules.effective(snapshot(claims), now + 3 * day, user)
        assertTrue(access.isPro)
        assertTrue(access.inGrace)
    }

    @Test
    fun withinSevenDayGraceStaysProAndMarksGrace() {
        val claims = ReceiptClaims(
            userId = user,
            tier = Tier.PRO,
            status = EntitlementStatus.ACTIVE,
            currentPeriodEnd = now - day,
            issuedAt = now - 30 * day,
            keyId = "k1",
        )
        val access = EntitlementRules.effective(snapshot(claims), now, user)
        assertTrue(access.isPro)
        assertTrue(access.inGrace)
        assertEquals(EntitlementStatus.GRACE, access.status)
        assertTrue(access.canUse(Feature.CLOUD_SYNC))
    }

    @Test
    fun graceBoundaryIsInclusiveAtExactlySevenDays() {
        val end = now
        val claims = ReceiptClaims(
            userId = user,
            tier = Tier.PRO,
            status = EntitlementStatus.ACTIVE,
            currentPeriodEnd = end,
            keyId = "k1",
        )
        assertTrue(EntitlementRules.effective(snapshot(claims), end + GRACE_PERIOD_MS, user).isPro)
        assertFalse(EntitlementRules.effective(snapshot(claims), end + GRACE_PERIOD_MS + 1, user).isPro)
    }

    @Test
    fun afterGraceIsFreeAndExpired() {
        val claims = ReceiptClaims(
            userId = user,
            tier = Tier.PRO,
            status = EntitlementStatus.GRACE,
            currentPeriodEnd = now - 20 * day,
            keyId = "k1",
        )
        val access = EntitlementRules.effective(snapshot(claims), now, user)
        assertFalse(access.isPro)
        assertFalse(access.inGrace)
        assertEquals(EntitlementStatus.EXPIRED, access.status)
        assertFalse(access.canUse(Feature.CLOUD_SYNC))
        assertNull(access.limitFor(CapKind.WALLETS))
        assertTrue(access.allows(CapKind.WALLETS, 5))
        assertEquals(2, access.limitFor(CapKind.ONLINE_GROUPS))
        assertFalse(access.allows(CapKind.ONLINE_GROUPS, 2))
        assertEquals(0, access.attachmentLimitMb)
    }

    @Test
    fun expiredStatusIsFreeEvenIfTimestampLooksValid() {
        val claims = ReceiptClaims(
            userId = user,
            tier = Tier.PRO,
            status = EntitlementStatus.EXPIRED,
            currentPeriodEnd = now + 10 * day,
            keyId = "k1",
        )
        assertFalse(EntitlementRules.effective(snapshot(claims), now, user).isPro)
    }

    @Test
    fun signedOutIsFree() {
        assertFalse(EntitlementRules.effective(snapshot(), now, null).isPro)
        assertFalse(EntitlementRules.effective(snapshot(), now, "").isPro)
    }

    @Test
    fun mismatchedUserIsFree() {
        assertFalse(EntitlementRules.effective(snapshot(), now, "other-user").isPro)
        assertEquals(EntitlementStatus.NONE, EntitlementRules.effective(snapshot(), now, "other-user").status)
    }

    @Test
    fun unverifiedOrMissingReceiptIsFree() {
        assertFalse(EntitlementRules.effective(snapshot(verified = false), now, user).isPro)
        assertFalse(EntitlementRules.effective(snapshot(loaded = false), now, user).isPro)
        assertFalse(EntitlementRules.effective(snapshot().copy(claims = null), now, user).isPro)
        assertFalse(EntitlementRules.effective(snapshot().copy(signedReceipt = null), now, user).isPro)
    }

    @Test
    fun freeTierReceiptNeverUnlocksPro() {
        val claims = ReceiptClaims(
            userId = user,
            tier = Tier.FREE,
            status = EntitlementStatus.ACTIVE,
            currentPeriodEnd = now + 10 * day,
            keyId = "k1",
        )
        assertFalse(EntitlementRules.effective(snapshot(claims), now, user).isPro)
    }

    @Test
    fun paletteAndDockGatesFallBackWithoutChangingPreference() {
        assertTrue(EntitlementRules.paletteAllowed(Palette.FOREST, isPro = false))
        for (palette in Palette.entries - Palette.FOREST) {
            assertFalse(palette.name, EntitlementRules.paletteAllowed(palette, isPro = false))
            assertTrue(palette.name, EntitlementRules.paletteAllowed(palette, isPro = true))
            assertEquals(Palette.FOREST, EntitlementRules.effectivePalette(palette, isPro = false))
            assertEquals(palette, EntitlementRules.effectivePalette(palette, isPro = true))
        }
        assertTrue(EntitlementRules.dockCustomizationAllowed())
    }

    @Test
    fun localLifetimeUnlocksLocalFeaturesButNeverCloudFeatures() {
        val claims = ReceiptClaims(
            userId = user,
            tier = Tier.FREE,
            status = EntitlementStatus.NONE,
            localLifetime = true,
            cloudDiscountPct = 10,
            issuedAt = now,
            keyId = "k1",
        )
        val access = EntitlementRules.effective(snapshot(claims), now, user)
        assertTrue(access.isPro)
        assertTrue(access.localLifetime)
        assertFalse(access.isCloudPro)
        assertEquals(10, access.cloudDiscountPct)
        assertTrue(access.canUse(Feature.ADVANCED_ANALYTICS))
        assertTrue(access.canUse(Feature.REPORTS))
        assertTrue(access.canUse(Feature.PREMIUM_THEME))
        assertTrue(access.canUse(Feature.CUSTOM_CATEGORY_COLOR))
        assertTrue(access.canUse(Feature.LOCAL_TRIP_PLANNER))
        assertTrue(access.canUse(Feature.APP_ICONS))
        assertTrue(access.canUse(Feature.ADVANCED_WIDGETS))
        assertFalse(access.canUse(Feature.CLOUD_SYNC))
        assertFalse(access.canUse(Feature.ONLINE_GROUP))
        assertFalse(access.canUse(Feature.ONLINE_TRIP))
        assertFalse(access.limits().allows(CapKind.ONLINE_GROUPS, 2))
        assertEquals(0, access.attachmentLimitMb)
    }

    @Test
    fun cloudIncludesLocalFeaturesAndLifetimeDiscountSurvivesCloudLapse() {
        val activeClaims = ReceiptClaims(
            userId = user,
            tier = Tier.PRO,
            status = EntitlementStatus.ACTIVE,
            currentPeriodEnd = now + 5 * day,
            localLifetime = true,
            cloudDiscountPct = 10,
            issuedAt = now - day,
            keyId = "k1",
        )
        val active = EntitlementRules.effective(snapshot(activeClaims), now, user)
        assertTrue(active.isCloudPro)
        assertTrue(active.isPro)
        assertTrue(active.localLifetime)
        assertEquals(10, active.cloudDiscountPct)
        assertTrue(active.canUse(Feature.CLOUD_SYNC))
        assertEquals(20, active.limitFor(CapKind.ONLINE_GROUPS))

        val lapsed = EntitlementRules.effective(snapshot(activeClaims), now + 20 * day, user)
        assertTrue(lapsed.isPro)
        assertFalse(lapsed.isCloudPro)
        assertTrue(lapsed.localLifetime)
        assertEquals(EntitlementStatus.EXPIRED, lapsed.status)
        assertFalse(lapsed.canUse(Feature.CLOUD_SYNC))
        assertTrue(lapsed.canUse(Feature.REPORTS))
        assertEquals(10, lapsed.cloudDiscountPct)
    }

    @Test
    fun trialAvailabilityUsesServerFlagAndVerifiedEmail() {
        assertTrue(EntitlementRules.trialAvailable(trialUsed = false, isSignedIn = true, isVerifiedEmail = true))
        assertFalse(EntitlementRules.trialAvailable(trialUsed = true, isSignedIn = true, isVerifiedEmail = true))
        assertFalse(EntitlementRules.trialAvailable(trialUsed = false, isSignedIn = false, isVerifiedEmail = true))
        assertFalse(EntitlementRules.trialAvailable(trialUsed = false, isSignedIn = true, isVerifiedEmail = false))
    }
}

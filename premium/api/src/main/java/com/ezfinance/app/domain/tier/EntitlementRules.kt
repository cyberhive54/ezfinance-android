package com.ezfinance.app.domain.tier

import com.ezfinance.app.data.entitlement.ReceiptClaims
import com.ezfinance.app.data.entitlement.TierSnapshot
import com.ezfinance.app.ui.theme.Palette

/** 7-day non-destructive grace window after `currentPeriodEnd` (spec §1, §5.1). */
const val GRACE_PERIOD_MS: Long = 7L * 24L * 60L * 60L * 1000L

/** Self-serve trial length. Server-enforced once per verified email. */
const val TRIAL_PERIOD_MS: Long = 7L * 24L * 60L * 60L * 1000L

/** Permanent Local Pro Lifetime Cloud discount. */
const val LOCAL_LIFETIME_CLOUD_DISCOUNT_PCT: Int = 10

/** Local Pro Lifetime one-time price (INR, inclusive of taxes). */
const val LOCAL_LIFETIME_PRICE_INR: Int = 199

/** Resolved access for the current moment and signed-in account. */
data class EffectiveAccess(
    /** Local feature access: Local Pro Lifetime OR active Cloud (trial/active/grace). */
    val isPro: Boolean,
    val inGrace: Boolean,
    val isTrialing: Boolean,
    val status: EntitlementStatus,
    val attachmentLimitMb: Int,
    val attachmentBytesUsed: Long = 0L,
    /** Cloud/server features (sync, storage, Pro online groups, online trips). */
    val isCloudPro: Boolean = isPro,
    /** One-time Local Pro Lifetime owned (never expires, independent of Cloud). */
    val localLifetime: Boolean = false,
    /** 10 when Local Pro Lifetime is owned, otherwise 0. */
    val cloudDiscountPct: Int = 0,
) {
    fun canUse(feature: Feature): Boolean =
        if (feature.requiresCloud) isCloudPro else isPro

    fun limitFor(kind: CapKind): Int? =
        if (isCloudPro) TierLimits.Pro.limitFor(kind) else TierLimits.Free.limitFor(kind)

    fun allows(kind: CapKind, currentCount: Int): Boolean {
        val limit = limitFor(kind)
        return limit == null || currentCount < limit
    }

    fun limits(): TierLimits = TierLimits.forTier(if (isCloudPro) Tier.PRO else Tier.FREE)

    companion object {
        val Free = EffectiveAccess(
            isPro = false,
            inGrace = false,
            isTrialing = false,
            status = EntitlementStatus.NONE,
            attachmentLimitMb = 0,
            isCloudPro = false,
            localLifetime = false,
            cloudDiscountPct = 0,
        )
    }
}

object EntitlementRules {

    /**
     * Effective access from a verified, account-bound signed receipt.
     *
     * - Cloud: `tier == PRO`, status ACTIVE/TRIALING/GRACE, within `end + 7 days`
     *   (trial end caps period end when earlier).
     * - Local Lifetime: `claims.localLifetime` forever, even when Cloud has lapsed.
     * - Missing/tampered/expired-session/mismatched receipts resolve to Free.
     * - Local Pro Lifetime never unlocks Cloud-only features (`isCloudPro` stays false).
     */
    fun effective(
        snapshot: TierSnapshot?,
        nowMs: Long,
        currentUserId: String?,
    ): EffectiveAccess {
        if (snapshot == null || !snapshot.loaded) return EffectiveAccess.Free
        if (currentUserId.isNullOrBlank()) return EffectiveAccess.Free
        if (!snapshot.receiptVerified || snapshot.signedReceipt == null) return EffectiveAccess.Free
        val claims: ReceiptClaims = snapshot.claims ?: return EffectiveAccess.Free
        if (claims.userId != currentUserId) return EffectiveAccess.Free

        val localLifetime = claims.localLifetime
        val discount = if (localLifetime) {
            maxOf(claims.cloudDiscountPct, LOCAL_LIFETIME_CLOUD_DISCOUNT_PCT)
        } else {
            claims.cloudDiscountPct.coerceIn(0, 100)
        }
        val attachmentLimit = claims.attachmentLimitMb.coerceAtLeast(0)
        val attachmentUsed = claims.attachmentBytesUsed.coerceAtLeast(0)

        fun localOnly(status: EntitlementStatus, inGrace: Boolean = false): EffectiveAccess? =
            if (localLifetime) {
                EffectiveAccess(
                    isPro = true,
                    inGrace = inGrace,
                    isTrialing = false,
                    status = status,
                    attachmentLimitMb = 0,
                    attachmentBytesUsed = 0,
                    isCloudPro = false,
                    localLifetime = true,
                    cloudDiscountPct = discount,
                )
            } else if (status == EntitlementStatus.EXPIRED) {
                EffectiveAccess(
                    isPro = false,
                    inGrace = false,
                    isTrialing = false,
                    status = EntitlementStatus.EXPIRED,
                    attachmentLimitMb = 0,
                    isCloudPro = false,
                    localLifetime = false,
                    cloudDiscountPct = discount,
                )
            } else {
                null
            }

        if (claims.tier != Tier.PRO || claims.status !in PRO_STATUSES) {
            val status = if (claims.status == EntitlementStatus.EXPIRED) {
                EntitlementStatus.EXPIRED
            } else {
                EntitlementStatus.NONE
            }
            return localOnly(status) ?: EffectiveAccess.Free.copy(
                cloudDiscountPct = discount,
            )
        }

        val periodEnd = claims.currentPeriodEnd ?: return localOnly(EntitlementStatus.EXPIRED)
            ?: EffectiveAccess.Free.copy(status = EntitlementStatus.EXPIRED, cloudDiscountPct = discount)
        val end = if (claims.status == EntitlementStatus.TRIALING && claims.trialEnd != null) {
            minOf(periodEnd, claims.trialEnd)
        } else {
            periodEnd
        }
        val graceEnd = if (end > Long.MAX_VALUE - GRACE_PERIOD_MS) Long.MAX_VALUE else end + GRACE_PERIOD_MS

        return when {
            nowMs <= end -> EffectiveAccess(
                isPro = true,
                inGrace = false,
                isTrialing = claims.status == EntitlementStatus.TRIALING,
                status = claims.status,
                attachmentLimitMb = attachmentLimit,
                attachmentBytesUsed = attachmentUsed,
                isCloudPro = true,
                localLifetime = localLifetime,
                cloudDiscountPct = discount,
            )
            nowMs <= graceEnd -> EffectiveAccess(
                isPro = true,
                inGrace = true,
                isTrialing = false,
                status = EntitlementStatus.GRACE,
                attachmentLimitMb = attachmentLimit,
                attachmentBytesUsed = attachmentUsed,
                isCloudPro = true,
                localLifetime = localLifetime,
                cloudDiscountPct = discount,
            )
            else -> localOnly(EntitlementStatus.EXPIRED) ?: EffectiveAccess.Free.copy(
                status = EntitlementStatus.EXPIRED,
                cloudDiscountPct = discount,
            )
        }
    }

    private val PRO_STATUSES = setOf(
        EntitlementStatus.ACTIVE,
        EntitlementStatus.TRIALING,
        EntitlementStatus.GRACE,
    )

    /** Forest (and AMOLED, a modifier on any palette) stays free; the other five palettes are Pro. */
    fun paletteAllowed(palette: Palette, isPro: Boolean): Boolean =
        isPro || palette == Palette.FOREST

    /** Render a Pro palette as Forest while preserving the stored preference. */
    fun effectivePalette(palette: Palette, isPro: Boolean): Palette =
        if (paletteAllowed(palette, isPro)) palette else Palette.FOREST

    /** Dock & Glass is free on every plan. */
    fun dockCustomizationAllowed(): Boolean = true

    /** Client never starts trials: `trialUsed` from the signed receipt is honored as-is. */
    fun trialAvailable(trialUsed: Boolean, isSignedIn: Boolean, isVerifiedEmail: Boolean): Boolean =
        !trialUsed && isSignedIn && isVerifiedEmail
}

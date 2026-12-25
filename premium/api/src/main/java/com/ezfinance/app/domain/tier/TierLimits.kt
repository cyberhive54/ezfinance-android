package com.ezfinance.app.domain.tier

/** Pure count limits. `null` means unlimited. */
data class TierLimits(
    val wallets: Int?,
    val budgets: Int?,
    val goals: Int?,
    val bills: Int?,
    val subscriptions: Int?,
    val onlineGroups: Int?,
) {
    fun limitFor(kind: CapKind): Int? = when (kind) {
        CapKind.WALLETS -> wallets
        CapKind.BUDGETS -> budgets
        CapKind.GOALS -> goals
        CapKind.BILLS -> bills
        CapKind.SUBSCRIPTIONS -> subscriptions
        CapKind.ONLINE_GROUPS -> onlineGroups
    }

    fun allows(kind: CapKind, currentCount: Int): Boolean =
        allows(currentCount, limitFor(kind))

    fun remaining(kind: CapKind, currentCount: Int): Int? =
        remaining(currentCount, limitFor(kind))

    companion object {
        val Free = TierLimits(
            // Core local entities are unlimited on every plan; only online groups
            // have a server-backed Free allowance (2 groups; member/expense caps are
            // client-enforced for live E2EE groups).
            wallets = null,
            budgets = null,
            goals = null,
            bills = null,
            subscriptions = null,
            onlineGroups = OnlineGroupLimits.FREE_GROUPS,
        )
        val Pro = TierLimits(
            wallets = null,
            budgets = null,
            goals = null,
            bills = null,
            subscriptions = null,
            onlineGroups = OnlineGroupLimits.CLOUD_GROUPS,
        )

        fun forTier(tier: Tier): TierLimits = if (tier == Tier.PRO) Pro else Free
    }
}

/** Online-group quotas: server enforces group count; client enforces members/expenses. */
object OnlineGroupLimits {
    const val FREE_GROUPS = 2
    const val CLOUD_GROUPS = 20
    const val FREE_MEMBERS = 5
    const val CLOUD_MEMBERS = 30
    const val FREE_EXPENSES = 100
}

/** True when another item may be created: unlimited, or strictly below the cap. */
fun TierLimits.allows(currentCount: Int, limit: Int?): Boolean =
    limit == null || currentCount < limit

/** Remaining slots before the cap; null when unlimited, 0 when at or over cap. */
fun TierLimits.remaining(currentCount: Int, limit: Int?): Int? =
    if (limit == null) null else (limit - currentCount).coerceAtLeast(0)

/** Feature access helper kept for callers that only know the resolved Cloud/local state. */
fun featureAllowed(feature: Feature, localPro: Boolean, cloudPro: Boolean = localPro): Boolean =
    if (feature.requiresCloud) cloudPro else localPro

fun limitsFor(tier: Tier): TierLimits = TierLimits.forTier(tier)

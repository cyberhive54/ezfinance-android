package com.ezfinance.app.domain.tier

import kotlinx.serialization.Serializable

/** Cloud subscription tier. Local Pro Lifetime is tracked separately on the signed receipt. */
@Serializable
enum class Tier { FREE, PRO }

/** Server-reported lifecycle state of a Cloud entitlement. */
@Serializable
enum class EntitlementStatus { NONE, ACTIVE, TRIALING, GRACE, EXPIRED }

/**
 * Paid capabilities. Local features require local Pro (`localProLifetime || cloudPro`);
 * Cloud features require an active Cloud entitlement (trial/active/grace).
 * Everything not listed here is never gated: transactions, wallets, budgets, goals, bills,
 * subscriptions, offline groups, Splits people/ledger, Munim AI, AutoCapture, privacy/PIN,
 * Forest, AMOLED, Dock & Glass, raw CSV, `.ezbackup` and the two existing widgets.
 */
enum class Feature {
    CLOUD_SYNC,
    ONLINE_GROUP,
    ONLINE_TRIP,
    ADVANCED_ANALYTICS,
    REPORTS,
    ADVANCED_EXPORT,
    PREMIUM_THEME,
    CUSTOM_CATEGORY_COLOR,
    LOCAL_TRIP_PLANNER,
    APP_ICONS,
    ADVANCED_WIDGETS;

    /** True for server-backed capabilities that Local Pro Lifetime must never unlock. */
    val requiresCloud: Boolean
        get() = this == CLOUD_SYNC || this == ONLINE_GROUP || this == ONLINE_TRIP
}

/** Countable entities with a cap. Core local entities are unlimited on every plan. */
enum class CapKind {
    WALLETS,
    BUDGETS,
    GOALS,
    BILLS,
    SUBSCRIPTIONS,
    ONLINE_GROUPS,
}

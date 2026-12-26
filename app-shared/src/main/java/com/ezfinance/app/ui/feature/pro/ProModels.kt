package com.ezfinance.app.ui.feature.pro

import androidx.compose.runtime.staticCompositionLocalOf
import com.ezfinance.app.data.entitlement.BillingProvider
import com.ezfinance.app.data.entitlement.TierSnapshot
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.domain.tier.EffectiveAccess
import com.ezfinance.app.domain.tier.EntitlementStatus
import com.ezfinance.app.domain.tier.Feature
import com.ezfinance.app.domain.tier.GRACE_PERIOD_MS
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Entitlement snapshot provided at the app root; default is the safe Free loading state. */
val LocalEntitlement = staticCompositionLocalOf { TierSnapshot.Loading }

/** Effective access resolved from [LocalEntitlement], signed-in user and current time. */
val LocalEffectiveAccess = staticCompositionLocalOf { EffectiveAccess.Free }

/** Opens the contextual bottom-sheet paywall from any screen. */
val LocalPaywallLauncher = staticCompositionLocalOf<(PaywallRequest) -> Unit> { {} }

/** Navigates to the Settings → EZfinance Pro screen. */
val LocalProScreenLauncher = staticCompositionLocalOf<() -> Unit> { {} }

data class PaywallRequest(
    val feature: Feature? = null,
    val title: String = "Upgrade to EZfinance Pro",
    val message: String = "Unlock cloud sync, online groups and the rest of Pro. Free stays local-first and generous.",
    val benefits: List<String> = defaultProBenefits,
    /** Open directly on plan selection to extend an active Pro plan. */
    val renew: Boolean = false,
    /** Preselect the plan id chosen on the Pro screen, when provided. */
    val initialPlanId: String? = null,
)

data class CapLimitCopy(
    val title: String,
    val message: String,
    val actionLabel: String = "See Pro plans",
)

val defaultProBenefits: List<String> = listOf(
    "Cloud sync and backup, with 500 MB of compressed receipt storage",
    "20 online groups with 30 members and unlimited expenses",
    "Advanced analytics, custom ranges and full reports",
    "PDF, JSON and ZIP exports (CSV and .ezbackup stay free)",
    "Frost, Lava, Space, Cyber and Aurora themes, plus custom colors, icons and widgets",
)

fun paywallFor(feature: Feature?): PaywallRequest = when (feature) {
    Feature.CLOUD_SYNC -> PaywallRequest(
        feature = feature,
        title = "Unlock cloud sync and backup",
        message = "Keep your wallets, plans and history backed up and restorable across devices, with 500 MB of compressed receipt storage included.",
        benefits = listOf(
            "Encrypted cloud backup on your EZfinance account",
            "Restore on a new phone without losing local data",
            "500 MB of compressed receipt and bill images",
            "Local-only mode, CSV and .ezbackup stay free",
        ),
    )
    Feature.ONLINE_GROUP -> PaywallRequest(
        feature = feature,
        title = "Unlock more online groups",
        message = "Free includes 2 online groups with up to 5 members and 100 lifetime expenses each. Cloud Pro raises that to 20 groups, 30 members and unlimited expenses.",
        benefits = listOf(
            "20 online groups with live multi-device sync",
            "Up to 30 members and unlimited expenses per group",
            "Create and join groups with invite links",
            "Offline groups stay unlimited and free",
        ),
    )
    Feature.ONLINE_TRIP -> PaywallRequest(
        feature = feature,
        title = "Unlock online trip groups",
        message = "Trip planner is a paid local feature, and sharing a trip online additionally needs Cloud Pro for sync and online-group quotas.",
        benefits = listOf(
            "Keep a trip in sync across phones",
            "Counts within your 20 online-group allowance",
            "Up to 30 members and unlimited expenses",
            "Local trip data is never deleted on lapse",
        ),
    )
    Feature.ADVANCED_ANALYTICS -> PaywallRequest(
        feature = feature,
        title = "Unlock advanced analytics",
        message = "Monthly summary, category breakdown and trend are free. Pro adds custom date ranges, forecasts and account, net-worth, subscription and group deep breakdowns.",
        benefits = listOf(
            "Custom date ranges and multi-month deep trends",
            "Account, net-worth and subscription breakdowns",
            "Group analytics for Splits",
            "Simple 30 and 90-day forecast from recent averages",
        ),
    )
    Feature.REPORTS -> PaywallRequest(
        feature = feature,
        title = "Unlock full reports",
        message = "Your personal date-range report, category breakdown and CSV are free. Pro adds ledger, groups and combined views, custom ranges and forecasts.",
        benefits = listOf(
            "Ledger, Groups and Combined report views",
            "Custom date ranges and cash-flow outlook",
            "Category, account and group breakdowns",
            "Standalone CSV export stays free",
        ),
    )
    Feature.ADVANCED_EXPORT -> PaywallRequest(
        feature = feature,
        title = "Unlock JSON, ZIP and PDF exports",
        message = "Standalone CSV and encrypted .ezbackup are free. Pro adds JSON, full ZIP archives and polished PDF statements.",
        benefits = listOf(
            "Monthly and yearly PDF statements",
            "Category and group PDF reports",
            "JSON snapshot and ZIP archive exports",
            "CSV and .ezbackup stay free forever",
        ),
    )
    Feature.PREMIUM_THEME -> PaywallRequest(
        feature = feature,
        title = "Unlock premium themes",
        message = "Choose from Frost, Lava, Space, Cyber and Aurora in light, dark and AMOLED. Forest and AMOLED stay free.",
        benefits = listOf(
            "Five extra hand-tuned palettes",
            "Light, dark and AMOLED for every palette",
            "Your saved palette returns when you resubscribe",
            "Forest stays free forever",
        ),
    )
    Feature.CUSTOM_CATEGORY_COLOR -> PaywallRequest(
        feature = feature,
        title = "Unlock custom category colors",
        message = "Preset color swatches are free. Pro lets you pick any custom color for categories and priorities.",
        benefits = listOf(
            "Any custom hex color, not just presets",
            "Matches your palette and charts",
            "Saved custom colors stay intact on Free",
            "Preset swatches stay free forever",
        ),
    )
    Feature.LOCAL_TRIP_PLANNER -> PaywallRequest(
        feature = feature,
        title = "Unlock Trip planner",
        message = "Trip groups add date ranges, trip budgets and shared planning. Create a Trip group with an active Pro plan or a yearly plan (which keeps local Pro features permanently).",
        benefits = listOf(
            "Trip groups with date ranges and budgets",
            "Works fully offline and local-first",
            "Existing trips stay viewable and exportable",
            "Yearly plans keep local Pro features forever",
        ),
    )
    Feature.APP_ICONS -> PaywallRequest(
        feature = feature,
        title = "Unlock additional app icons",
        message = "Choose an extra home-screen icon for EZfinance. The default icon stays free.",
        benefits = listOf(
            "Additional hand-tuned launcher icons",
            "Switch any time from Appearance",
            "Your current icon stays active on lapse",
            "Default icon stays free forever",
        ),
    )
    Feature.ADVANCED_WIDGETS -> PaywallRequest(
        feature = feature,
        title = "Unlock advanced widgets",
        message = "Mini Overview and Quick Actions stay free. Pro adds Budget rings, Goal rings and Upcoming bills & subscriptions widgets.",
        benefits = listOf(
            "Budget rings widget for your limits",
            "Goal rings widget for progress",
            "Upcoming bills and subscriptions widget",
            "Existing overview and quick-action widgets stay free",
        ),
    )
    null -> PaywallRequest()
}
fun capLimitCopy(kind: CapKind, limit: Int?): CapLimitCopy {
    val cap = limit ?: 0
    return when (kind) {
        CapKind.WALLETS, CapKind.BUDGETS, CapKind.GOALS, CapKind.BILLS, CapKind.SUBSCRIPTIONS ->
            CapLimitCopy(
                title = "No limit",
                message = "Wallets, budgets, goals, bills and subscriptions are unlimited on every EZfinance plan.",
            )
        CapKind.ONLINE_GROUPS -> CapLimitCopy(
            title = "Online group limit reached",
            message = "Free includes $cap online groups. Your oldest $cap online groups stay active; Cloud Pro allows 20 online groups with more members and unlimited expenses. Offline groups stay free and nothing is deleted.",
        )
    }
}

fun formatEntitlementDate(epochMs: Long?): String? {
    if (epochMs == null) return null
    return runCatching {
        Instant.ofEpochMilli(epochMs)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
    }.getOrNull()
}

/** Short headline for the Pro card and Pro screen. */
fun entitlementHeadline(access: EffectiveAccess, snapshot: TierSnapshot): String = when {
    !snapshot.loaded -> "Checking your plan..."
    access.isCloudPro && access.isTrialing -> "Free trial"
    access.isCloudPro && access.inGrace -> "Pro - grace period"
    access.isCloudPro -> "EZfinance Pro"
    access.localLifetime -> "Local Pro lifetime"
    access.status == EntitlementStatus.EXPIRED -> "Pro expired"
    else -> "Free plan"
}

/** Supporting line: renewal, trial end, grace window, or what Free keeps. */
fun entitlementDetail(
    access: EffectiveAccess,
    snapshot: TierSnapshot,
    signedIn: Boolean,
    nowMs: Long = System.currentTimeMillis(),
): String {
    if (!snapshot.loaded) return "Manage your plan, trial and payments."
    if (access.isCloudPro) {
        val providerNote = when (snapshot.provider) {
            BillingProvider.GOOGLE_PLAY -> "Google Play"
            BillingProvider.RAZORPAY -> "Razorpay"
            BillingProvider.LICENSE_KEY -> "License key"
            else -> null
        }
        if (access.isTrialing) {
            val end = formatEntitlementDate(snapshot.trialEnd ?: snapshot.currentPeriodEnd)
            return if (end != null) "Trial ends $end · 7 days free" else "7-day free trial"
        }
        if (access.inGrace) {
            val end = formatEntitlementDate((snapshot.currentPeriodEnd ?: nowMs) + GRACE_PERIOD_MS)
            return if (end != null) "Grace period until $end" else "Grace period active"
        }
        val end = formatEntitlementDate(snapshot.currentPeriodEnd)
        val base = when {
            end != null && providerNote != null -> "Active until $end · $providerNote"
            end != null -> "Active until $end"
            providerNote != null -> "Active · $providerNote"
            else -> "All Pro features unlocked"
        }
        return if (access.localLifetime) "$base · Local Pro lifetime owned" else base
    }
    if (access.localLifetime) {
        return "Local Pro features unlocked forever on this account"
    }
    if (access.status == EntitlementStatus.EXPIRED) {
        return "Free plan applies. Nothing was deleted - renew to restore Pro."
    }
    return if (signedIn) {
        "Local-first bookkeeping is free forever. Upgrade for cloud sync, online groups and Pro tools."
    } else {
        "Local-first bookkeeping is free forever. Sign in to upgrade or start a trial."
    }
}

fun formatStorageUsage(usedBytes: Long, limitMb: Int): String {
    val usedMb = usedBytes.coerceAtLeast(0) / (1024.0 * 1024.0)
    val limit = limitMb.coerceAtLeast(0)
    val usedLabel = when {
        usedMb <= 0.0 -> "0 MB"
        usedMb < 10.0 -> String.format(Locale.US, "%.1f MB", usedMb)
        else -> "${usedMb.toInt()} MB"
    }
    return "$usedLabel of $limit MB used"
}

fun storageUsageFraction(usedBytes: Long, limitMb: Int): Float {
    if (limitMb <= 0) return 0f
    val limitBytes = limitMb.toLong() * 1024L * 1024L
    return (usedBytes.toFloat() / limitBytes.toFloat()).coerceIn(0f, 1f)
}

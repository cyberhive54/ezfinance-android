package com.ezfinance.app.ui.navigation

/**
 * Navigation v3 (2026-12-22, `docs/NAVIGATION-V3.md`): flat 5-destination dock —
 * [Home] · [Wallets] · [Plan] · [Splits] · [Insights]. The universal `+`
 * action is a separate compact round button on the right side; Inbox and
 * Settings live top-right.
 */
object Hubs {
    const val HOME = "home"
    const val WALLETS = "wallets"
    const val PLAN = "plan"
    const val SPLITS = "splits"
    const val INSIGHTS = "insights"
    val all = listOf(HOME, WALLETS, PLAN, SPLITS, INSIGHTS)
}

/**
 * Set true to fall back to the legacy v2 dock (`FixedDock` in `DockChrome.kt`:
 * centre `+`, 4 hubs, scroll morph-to-`+`). The legacy implementation is kept
 * intact in source so it can be restored if the v3 dock misbehaves.
 */
const val USE_LEGACY_DOCK = false

/** Legacy v2 dock hub ids, kept for the [FixedDock] fallback. */
val LEGACY_DOCK_HUBS = listOf("home", "accounts", "shared", "insights")

val LEGACY_DOCK_LABELS = mapOf(
    "home" to "Home",
    "accounts" to "Wallets",
    "shared" to "Shared",
    "insights" to "Insights",
)

/** Map a v3 hub id to the closest legacy v2 hub id (fallback dock only). */
fun legacyHubFor(hub: String?): String = when (hub) {
    Hubs.WALLETS -> "accounts"
    Hubs.PLAN -> "accounts"
    Hubs.SPLITS -> "shared"
    Hubs.INSIGHTS -> "insights"
    else -> "home"
}

/** Root route for a legacy v2 hub id (fallback dock only). */
fun legacyHubRoot(hub: String): String = when (hub) {
    "accounts" -> Routes.ACCOUNTS
    "shared" -> Routes.SHARED
    "insights" -> Routes.INSIGHTS
    else -> Routes.OVERVIEW
}

/** Visual slot geometry of the legacy v2 dock (4 hubs around a centre `+`). */
const val DOCK_SLOT_COUNT = 5
const val DOCK_CENTER_SLOT = 2

/** Hub index (0..3) → legacy visual slot index (0..4), skipping the centre + slot. */
fun dockVisualSlotIndex(hubIndex: Int): Int =
    if (hubIndex < DOCK_CENTER_SLOT) hubIndex else hubIndex + 1

data class HubPage(val label: String, val route: String)

/** Plan hub tabs (formerly separate sidebar routes). Order = selector pill order. */
enum class PlanTab(val key: String, val label: String, val route: String) {
    BUDGET("budget", "Budgets", Routes.BUDGET),
    GOALS("goals", "Goals", Routes.GOALS),
    BILLS("bills", "Bills", Routes.BILLS),
    SUBSCRIPTIONS("subscriptions", "Subscriptions", Routes.SUBSCRIPTIONS),
}

fun planTabForRoute(route: String): PlanTab? =
    PlanTab.entries.firstOrNull { it.route == route }

/**
 * Unified 5-destination dock graph (v3):
 * Pure helpers, no Compose dependency — JVM-testable.
 */
object DockGraph {
    val labels = mapOf(
        Hubs.HOME to "Home",
        Hubs.WALLETS to "Wallets",
        Hubs.PLAN to "Plan",
        Hubs.SPLITS to "Splits",
        Hubs.INSIGHTS to "Insights",
    )

    val roots = mapOf(
        Hubs.HOME to Routes.OVERVIEW,
        Hubs.WALLETS to Routes.ACCOUNTS,
        Hubs.PLAN to Routes.PLAN,
        Hubs.SPLITS to Routes.SHARED,
        Hubs.INSIGHTS to Routes.INSIGHTS,
    )

    val pages: Map<String, List<HubPage>> = mapOf(
        Hubs.HOME to listOf(
            HubPage("Home", Routes.OVERVIEW),
            HubPage("Transactions", Routes.TRANSACTIONS),
            HubPage("History", Routes.HISTORY),
        ),
        Hubs.WALLETS to listOf(
            HubPage("Wallets", Routes.ACCOUNTS),
        ),
        Hubs.PLAN to listOf(
            HubPage("Plan", Routes.PLAN),
            HubPage("Budgets", Routes.BUDGET),
            HubPage("Goals & Savings", Routes.GOALS),
            HubPage("Bills", Routes.BILLS),
            HubPage("Subscriptions", Routes.SUBSCRIPTIONS),
        ),
        Hubs.SPLITS to listOf(
            HubPage("Splits", Routes.SHARED),
        ),
        Hubs.INSIGHTS to listOf(
            HubPage("Insights", Routes.INSIGHTS),
            HubPage("Reports", Routes.REPORTS),
        ),
    )

    fun label(hub: String): String = labels[hub].orEmpty()

    fun root(hub: String): String = roots[hub] ?: Routes.OVERVIEW

    /** Null for non-hub routes (Settings, Inbox, Notifications, Import, Export). */
    fun hubFor(route: String): String? = pages.entries.firstOrNull { (_, entries) ->
        entries.any { it.route == route }
    }?.key

    fun pageLabel(route: String): String? = pages.values.flatten().firstOrNull { it.route == route }?.label
}

// ---------------------------------------------------------------------------
// Legacy dock geometry (kept for FixedDock fallback + DockMorphTest)
// ---------------------------------------------------------------------------

/**
 * Dock puck left edge (dp) relative to the dock's outer box: centred on its slot,
 * but at the first/last slots the overflow shifts inward so at least 2dp of space
 * always remains between the puck and the dock's inner edge.
 * Dock geometry: 6dp padding, 2dp slot gaps, 1dp border (outer offset 7dp first slot).
 */
fun dockPuckLeftDp(
    index: Int,
    slotWidthDp: Float,
    dockWidthDp: Float,
    puckWidthDp: Float = 74f,
    gapDp: Float = 2f,
    firstSlotLeftDp: Float = 7f,
    minInnerMarginDp: Float = 2f,
): Float {
    val centered = firstSlotLeftDp + index * (slotWidthDp + gapDp) + (slotWidthDp - puckWidthDp) / 2f
    val maxLeft = (dockWidthDp - 1f - minInnerMarginDp - puckWidthDp).coerceAtLeast(1f + minInnerMarginDp)
    return centered.coerceIn(1f + minInnerMarginDp, maxLeft)
}

// ---------------------------------------------------------------------------
// Compact dock geometry (v3) — one progress value drives every dimension.
// ---------------------------------------------------------------------------

const val DOCK_BAR_HEIGHT_DP = 60f
const val COMPACT_BAR_HEIGHT_DP = 48f
const val COMPACT_PUCK_HEIGHT_DP = 36f
const val DOCK_PUCK_WIDTH_DP = 74f
const val DOCK_PUCK_HEIGHT_DP = 52f
const val DOCK_SLOT_PADDING_DP = 6f
const val DOCK_SLOT_GAP_DP = 2f
const val DOCK_ICON_SIZE_DP = 22f
const val DOCK_LABEL_GAP_DP = 4f
const val DOCK_PILL_PADDING_DP = 12f
const val DOCK_ADD_BUTTON_SIZE_DP = 56f
const val DOCK_ADD_GAP_DP = 8f

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** Single compact progress value clamped to 0..1. */
fun compactProgressClamped(progress: Float): Float = progress.coerceIn(0f, 1f)

/** Dock bar height: 60dp at rest → 48dp compact. */
fun compactBarHeightDp(progress: Float): Float =
    lerpF(DOCK_BAR_HEIGHT_DP, COMPACT_BAR_HEIGHT_DP, compactProgressClamped(progress))

/** Puck height: 52dp at rest → 36dp inline pill. */
fun compactPuckHeightDp(progress: Float): Float =
    lerpF(DOCK_PUCK_HEIGHT_DP, COMPACT_PUCK_HEIGHT_DP, compactProgressClamped(progress))

/** Inactive slot labels fade out linearly with progress (same pace as everything else). */
fun compactInactiveLabelAlpha(progress: Float): Float = 1f - compactProgressClamped(progress)

/** Expanded pill width for the active slot: icon + gap + label + horizontal padding. */
fun compactActivePillWidthDp(labelWidthDp: Float): Float =
    DOCK_ICON_SIZE_DP + DOCK_LABEL_GAP_DP + labelWidthDp + 2f * DOCK_PILL_PADDING_DP

/**
 * Slot widths at any progress. At rest all five slots share the usable width
 * equally; compacted, the active slot grows to [activePillWidthDp] (never
 * smaller than a resting slot) and the other four share the remainder.
 */
fun compactActiveSlotWidthDp(
    dockWidthDp: Float,
    activePillWidthDp: Float,
    progress: Float,
): Float {
    val usable = dockWidthDp - 2f * DOCK_SLOT_PADDING_DP - 4f * DOCK_SLOT_GAP_DP
    val restSlot = usable / Hubs.all.size
    val expanded = maxOf(restSlot, activePillWidthDp)
    return lerpF(restSlot, expanded, compactProgressClamped(progress))
}

/** Left edge (dp) of slot [index] given the active slot width. */
fun compactSlotLeftDp(
    index: Int,
    activeIndex: Int,
    dockWidthDp: Float,
    activeSlotWidthDp: Float,
): Float {
    val usable = dockWidthDp - 2f * DOCK_SLOT_PADDING_DP - 4f * DOCK_SLOT_GAP_DP
    val other = (usable - activeSlotWidthDp) / (Hubs.all.size - 1)
    var x = DOCK_SLOT_PADDING_DP
    for (i in 0 until index) {
        val w = if (i == activeIndex) activeSlotWidthDp else other
        x += w + DOCK_SLOT_GAP_DP
    }
    return x
}

/** Centre x of the active slot at any progress (used by the puck). */
fun compactActiveSlotCenterDp(
    activeIndex: Int,
    dockWidthDp: Float,
    activePillWidthDp: Float,
    progress: Float,
): Float {
    val activeW = compactActiveSlotWidthDp(dockWidthDp, activePillWidthDp, progress)
    val left = compactSlotLeftDp(activeIndex, activeIndex, dockWidthDp, activeW)
    return left + activeW / 2f
}

/** Puck width: 74dp at rest → expanded active pill width when compacted. */
fun compactPuckWidthDp(activePillWidthDp: Float, progress: Float): Float =
    lerpF(DOCK_PUCK_WIDTH_DP, maxOf(activePillWidthDp, 56f), compactProgressClamped(progress))

/** Puck left edge: centred on [centerDp], clamped inside the dock with a 3dp inner margin. */
fun compactPuckLeftDp(
    centerDp: Float,
    puckWidthDp: Float,
    dockWidthDp: Float,
    minInnerMarginDp: Float = 3f,
): Float {
    val minLeft = minInnerMarginDp
    val maxLeft = (dockWidthDp - minInnerMarginDp - puckWidthDp).coerceAtLeast(minLeft)
    return (centerDp - puckWidthDp / 2f).coerceIn(minLeft, maxLeft)
}

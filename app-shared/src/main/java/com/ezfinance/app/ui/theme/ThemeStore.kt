package com.ezfinance.app.ui.theme

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ezfinance.app.ui.common.FormatPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_theme")

/** SYSTEM follows the OS and updates live, as locked in DESIGN.md §2. */
enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** Spacing density mode (DESIGN-RULES §2): page margin (16dp) & touch target (48dp) remain immutable. */
enum class DensityMode(val label: String) {
    COMFORTABLE("Comfortable"),
    COMPACT("Compact"),
}

fun parseDensityMode(value: String?): DensityMode =
    runCatching { value?.let(DensityMode::valueOf) }.getOrNull() ?: DensityMode.COMFORTABLE

/** Modular Home widget identifiers in default display order (DESIGN-RULES §5). */
object HomeSections {
    const val BALANCE_PULSE = "balance_pulse"
    const val WALLETS_STRIP = "wallets_strip"
    const val QUICK_JUMP = "quick_jump"
    const val NEEDS_ATTENTION = "needs_attention"
    const val BUDGETS_GOALS = "budgets_goals"
    const val ACTIVITY_FEED = "activity_feed"

    val defaultOrder: List<String> = listOf(
        BALANCE_PULSE,
        WALLETS_STRIP,
        QUICK_JUMP,
        NEEDS_ATTENTION,
        BUDGETS_GOALS,
        ACTIVITY_FEED,
    )

    fun label(id: String): String = when (id) {
        BALANCE_PULSE -> "Balance pulse"
        WALLETS_STRIP -> "Wallets"
        QUICK_JUMP -> "Quick jump links"
        NEEDS_ATTENTION -> "Needs attention"
        BUDGETS_GOALS -> "Budgets & goals"
        ACTIVITY_FEED -> "Unified activity feed"
        else -> id
    }

    fun subtitle(id: String): String = when (id) {
        BALANCE_PULSE -> "Net worth, monthly inflows and outflows"
        WALLETS_STRIP -> "Active wallets and live offline balances"
        QUICK_JUMP -> "Direct shortcuts to Wallets, Budgets, Goals, Bills, Subscriptions"
        NEEDS_ATTENTION -> "Upcoming bills, subscriptions, and unsettled shared balances"
        BUDGETS_GOALS -> "Live progress bars for budgets and savings goals"
        ACTIVITY_FEED -> "Personal, transfer, ledger, and split entries in one timeline"
        else -> ""
    }
}

/** Pure, JVM-testable ordering helpers for Customize Home. */
fun normalizeHomeOrder(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return HomeSections.defaultOrder
    val known = HomeSections.defaultOrder.toSet()
    val parsed = raw.split(',').map { it.trim() }.filter { it in known }.distinct()
    return parsed + HomeSections.defaultOrder.filter { it !in parsed }
}

fun parseHiddenHomeSections(raw: String?): Set<String> {
    if (raw.isNullOrBlank()) return emptySet()
    val known = HomeSections.defaultOrder.toSet()
    return raw.split(',').map { it.trim() }.filter { it in known }.toSet()
}

fun moveHomeSection(order: List<String>, id: String, delta: Int): List<String> {
    val idx = order.indexOf(id)
    if (idx < 0) return order
    val target = (idx + delta).coerceIn(0, order.lastIndex)
    if (target == idx) return order
    return order.toMutableList().apply {
        val item = removeAt(idx)
        add(target, item)
    }
}

data class ThemePreferences(
    val palette: Palette = Palette.FOREST,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val amoled: Boolean = false,
    val reduceMotion: Boolean = false,
    val reduceTransparency: Boolean = false,
    /** Munim kill switch (Phase 1 skeleton; BYOK engine is Phase 5). Off by default. */
    val munimEnabled: Boolean = false,
    /** Glass paint prefs (defaults = the shipped recipe, so nothing changes until touched). */
    val glassRefraction: Boolean = true,
    val glassBlurPct: Int = 100,
    val glassRimDp: Float = 2f,
    val glassTintPct: Int = 100,
    /** Dock material (6 presets): Regular Liquid Glass default with automatic fallback. */
    val dockMaterial: String = DockMaterial.REFRACTIVE.name,
    /** Dock geometry: Rounded capsule or Squircle (puck automatically follows). */
    val dockShape: String = DockShape.CAPSULE.name,
    /** Puck surface/color/border style (exact same dimensions & placement). */
    val puckStyle: String = PuckStyle.MATCH_BAR.name,
    /** Dock outer border controls (separate from specular rim highlight). */
    val dockBorderEnabled: Boolean = true,
    val dockBorderWidthDp: Float = 1f,
    val dockBorderOpacityPct: Int = 80,
    /** Puck border controls. */
    val puckBorderEnabled: Boolean = true,
    val puckBorderWidthDp: Float = 1f,
    val puckBorderOpacityPct: Int = 80,
    /** Density mode (DESIGN-RULES §2): Comfortable (8/16/24) or Compact (4/12/16). */
    val densityMode: String = DensityMode.COMFORTABLE.name,
    /** Minimal mode (DESIGN-RULES §2): hides secondary Home widgets/charts for focus. */
    val minimalMode: Boolean = false,
    /** User-customized Home widget ordering & visibility. */
    val homeSectionsOrder: List<String> = HomeSections.defaultOrder,
    val hiddenHomeSections: Set<String> = emptySet(),
    /** Munim edge lines (UI_POLISH): thickness 2–10dp, height 40–200dp (defaults 4/60). */
    val munimEdgeThicknessDp: Float = 4f,
    val munimEdgeHeightDp: Float = 60f,
    val munimEdgeLeftEnabled: Boolean = true,
    val munimEdgeRightEnabled: Boolean = true,
    /** Edge transparency (25..100% opacity so handles stay visible). */
    val munimEdgeOpacityPct: Int = 100,
    /** Edge color preset: Theme accent or 4 grey shades from light to charcoal. */
    val munimEdgeColor: String = MunimEdgeColorPreset.THEME.name,
    /** Whether left & right edges share the same vertical position or configure independently. */
    val munimEdgeSyncVertical: Boolean = true,
    /** Vertical placement fraction along safe edge height (0f = top, 0.5f = middle, 1f = bottom). */
    val munimEdgeLeftYFraction: Float = 0.85f,
    val munimEdgeRightYFraction: Float = 0.85f,
    /** Sound & haptics (Settings redesign): device-local feedback prefs. Off by default. */
    val hapticsEnabled: Boolean = false,
    val soundsEnabled: Boolean = false,
    val soundSuccessEnabled: Boolean = false,
    val soundErrorEnabled: Boolean = false,
    /** Updater (Phase 8): automatic update checks on launch, plus remind-later & post-update What's New tracking. */
    val autoUpdateEnabled: Boolean = true,
    val lastUpdateCheckEpochMs: Long = 0L,
    val remindUpdateNextLaunch: Boolean = false,
    val lastSeenVersionCode: Long = 0L,
    /** Formatting prefs: local cache of the DB settings row (web parity, step 35). */
    val defaultCurrency: String = "INR",
    val numberLocale: String = "en-US",
    val dateFormat: String = "locale",
    val weekStart: Int = 1,
    val timezone: String = "Asia/Kolkata",
    /** First-run onboarding & interactive app tour flags. */
    val onboardingCompleted: Boolean = false,
    val appTourCompleted: Boolean = false,
    val displayName: String = "",
    /** Local on-device avatar file path (filesDir/avatars/...). */
    val localAvatarPath: String = "",
)

enum class DockMaterial(val label: String) {
    OPAQUE("Complete opaque"),
    LIQUID_OPAQUE("Liquid opaque"),
    FROSTED("Frosted glass"),
    TINTED("Tinted glass"),
    TRANSLUCENT("Translucent"),
    REFRACTIVE("Liquid glass"),
}

enum class DockShape(val label: String) {
    CAPSULE("Rounded"),
    SQUIRCLE("Squircle"),
}

enum class PuckStyle(val label: String) {
    MATCH_BAR("Match bar"),
    SOLID_ACCENT("Solid accent"),
    SOFT_TINTED("Soft tinted"),
    FROSTED("Frosted"),
    LIQUID_GLASS("Liquid glass"),
}

fun parseDockMaterial(value: String?): DockMaterial =
    runCatching { value?.let(DockMaterial::valueOf) }.getOrNull() ?: DockMaterial.REFRACTIVE

fun parseDockShape(value: String?): DockShape =
    runCatching { value?.let(DockShape::valueOf) }.getOrNull() ?: DockShape.CAPSULE

fun parsePuckStyle(value: String?): PuckStyle =
    runCatching { value?.let(PuckStyle::valueOf) }.getOrNull() ?: PuckStyle.MATCH_BAR

/** Dock & puck border safe limits (pure, JVM-testable). */
fun clampDockBorderWidthDp(dp: Float): Float = dp.coerceIn(0.5f, 3f)
fun clampPuckBorderWidthDp(dp: Float): Float = dp.coerceIn(0.5f, 2.5f)
fun clampBorderOpacityPct(pct: Int): Int = pct.coerceIn(20, 100)

enum class MunimEdgeColorPreset(val label: String) {
    THEME("Theme accent"),
    GREY_LIGHT("Light grey"),
    GREY_SOFT("Soft grey"),
    GREY_SLATE("Slate grey"),
    GREY_CHARCOAL("Charcoal"),
}

fun parseMunimEdgeColor(value: String?): MunimEdgeColorPreset =
    runCatching { value?.let(MunimEdgeColorPreset::valueOf) }.getOrNull() ?: MunimEdgeColorPreset.THEME

/** Munim edge ranges: thickness 2–10dp, height 40–200dp, min opacity 25%, Y fraction 0..1. */
fun clampMunimThicknessDp(dp: Float): Float = dp.coerceIn(2f, 10f)
fun clampMunimHeightDp(dp: Float): Float = dp.coerceIn(40f, 200f)
fun clampMunimOpacityPct(pct: Int): Int = pct.coerceIn(25, 100)
fun clampMunimYFraction(fraction: Float): Float = fraction.coerceIn(0f, 1f)

/**
 * Entitlement-effective appearance. Stored preferences are always preserved; a
 * lapsed Pro palette renders Forest and custom dock/glass controls fall back to
 * the shipped defaults until Pro returns. Pure & JVM-testable.
 */
fun ThemePreferences.forAccess(isPro: Boolean): ThemePreferences {
    if (isPro) return this
    return copy(
        palette = com.ezfinance.app.domain.tier.EntitlementRules.effectivePalette(palette, isPro = false),
    )
}

/** Pure resolution helpers: no Android types, so they are JVM-unit-testable. */
fun resolveDark(mode: ThemeMode, systemInDarkTheme: Boolean): Boolean = when (mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> systemInDarkTheme
}

/** AMOLED is a dark-only modifier, never a seventh mode (DESIGN.md §2). */
fun resolveTokens(
    palette: Palette,
    mode: ThemeMode,
    systemInDarkTheme: Boolean,
    amoled: Boolean,
): EZColors {
    val dark = resolveDark(mode, systemInDarkTheme)
    return PaletteTokens.get(palette, dark, dark && amoled)
}

fun parsePalette(value: String?): Palette = runCatching { value?.let(Palette::valueOf) }.getOrNull() ?: Palette.FOREST

fun parseMode(value: String?): ThemeMode = runCatching { value?.let(ThemeMode::valueOf) }.getOrNull() ?: ThemeMode.SYSTEM

private object Keys {
    val PALETTE = stringPreferencesKey("palette")
    val MODE = stringPreferencesKey("mode")
    val AMOLED = booleanPreferencesKey("amoled")
    val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
    val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
    val MUNIM_ENABLED = booleanPreferencesKey("munim_enabled")
    val GLASS_REFRACTION = booleanPreferencesKey("glass_refraction")
    val GLASS_BLUR_PCT = intPreferencesKey("glass_blur_pct")
    val GLASS_RIM_DP = floatPreferencesKey("glass_rim_dp")
    val GLASS_TINT_PCT = intPreferencesKey("glass_tint_pct")
    val DOCK_MATERIAL = stringPreferencesKey("dock_material")
    val DOCK_SHAPE = stringPreferencesKey("dock_shape")
    val PUCK_STYLE = stringPreferencesKey("puck_style")
    val DOCK_BORDER_ENABLED = booleanPreferencesKey("dock_border_enabled")
    val DOCK_BORDER_WIDTH_DP = floatPreferencesKey("dock_border_width_dp")
    val DOCK_BORDER_OPACITY_PCT = intPreferencesKey("dock_border_opacity_pct")
    val PUCK_BORDER_ENABLED = booleanPreferencesKey("puck_border_enabled")
    val PUCK_BORDER_WIDTH_DP = floatPreferencesKey("puck_border_width_dp")
    val PUCK_BORDER_OPACITY_PCT = intPreferencesKey("puck_border_opacity_pct")
    val DENSITY_MODE = stringPreferencesKey("density_mode")
    val MINIMAL_MODE = booleanPreferencesKey("minimal_mode")
    val HOME_SECTIONS_ORDER = stringPreferencesKey("home_sections_order")
    val HIDDEN_HOME_SECTIONS = stringPreferencesKey("hidden_home_sections")
    val MUNIM_EDGE_THICKNESS = floatPreferencesKey("munim_edge_thickness_dp")
    val MUNIM_EDGE_HEIGHT = floatPreferencesKey("munim_edge_height_dp")
    val MUNIM_EDGE_LEFT = booleanPreferencesKey("munim_edge_left")
    val MUNIM_EDGE_RIGHT = booleanPreferencesKey("munim_edge_right")
    val MUNIM_EDGE_OPACITY_PCT = intPreferencesKey("munim_edge_opacity_pct")
    val MUNIM_EDGE_COLOR = stringPreferencesKey("munim_edge_color")
    val MUNIM_EDGE_SYNC_VERTICAL = booleanPreferencesKey("munim_edge_sync_vertical")
    val MUNIM_EDGE_LEFT_Y = floatPreferencesKey("munim_edge_left_y_fraction")
    val MUNIM_EDGE_RIGHT_Y = floatPreferencesKey("munim_edge_right_y_fraction")
    val HAPTICS = booleanPreferencesKey("haptics_enabled")
    val SOUNDS = booleanPreferencesKey("sounds_enabled")
    val SOUND_SUCCESS = booleanPreferencesKey("sound_success")
    val SOUND_ERROR = booleanPreferencesKey("sound_error")
    val AUTO_UPDATE = booleanPreferencesKey("auto_update_enabled")
    val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check_epoch_ms")
    val REMIND_UPDATE_NEXT_LAUNCH = booleanPreferencesKey("remind_update_next_launch")
    val LAST_SEEN_VERSION_CODE = longPreferencesKey("last_seen_version_code")
    val FMT_CURRENCY = stringPreferencesKey("fmt_currency")
    val FMT_NUMBER_LOCALE = stringPreferencesKey("fmt_number_locale")
    val FMT_DATE_FORMAT = stringPreferencesKey("fmt_date_format")
    val FMT_WEEK_START = intPreferencesKey("fmt_week_start")
    val FMT_TIMEZONE = stringPreferencesKey("fmt_timezone")
    val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    val APP_TOUR_COMPLETED = booleanPreferencesKey("app_tour_completed")
    val DISPLAY_NAME = stringPreferencesKey("display_name")
    val LOCAL_AVATAR_PATH = stringPreferencesKey("local_avatar_path")
}

/** Single owner of persisted theme & workspace mode state; no second state container. */
class ThemeStore(private val context: Context) {

    val preferences: Flow<ThemePreferences> = context.themeDataStore.data.map { prefs ->
        ThemePreferences(
            palette = parsePalette(prefs[Keys.PALETTE]),
            mode = parseMode(prefs[Keys.MODE]),
            amoled = prefs[Keys.AMOLED] ?: false,
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
            reduceTransparency = prefs[Keys.REDUCE_TRANSPARENCY] ?: false,
            munimEnabled = prefs[Keys.MUNIM_ENABLED] ?: false,
            glassRefraction = prefs[Keys.GLASS_REFRACTION] ?: true,
            glassBlurPct = (prefs[Keys.GLASS_BLUR_PCT] ?: 100).coerceIn(0, 100),
            glassRimDp = (prefs[Keys.GLASS_RIM_DP] ?: 2f).coerceIn(0.5f, 3f),
            glassTintPct = (prefs[Keys.GLASS_TINT_PCT] ?: 100).coerceIn(0, 100),
            dockMaterial = prefs[Keys.DOCK_MATERIAL] ?: DockMaterial.REFRACTIVE.name,
            dockShape = prefs[Keys.DOCK_SHAPE] ?: DockShape.CAPSULE.name,
            puckStyle = prefs[Keys.PUCK_STYLE] ?: PuckStyle.MATCH_BAR.name,
            dockBorderEnabled = prefs[Keys.DOCK_BORDER_ENABLED] ?: true,
            dockBorderWidthDp = clampDockBorderWidthDp(prefs[Keys.DOCK_BORDER_WIDTH_DP] ?: 1f),
            dockBorderOpacityPct = clampBorderOpacityPct(prefs[Keys.DOCK_BORDER_OPACITY_PCT] ?: 80),
            puckBorderEnabled = prefs[Keys.PUCK_BORDER_ENABLED] ?: true,
            puckBorderWidthDp = clampPuckBorderWidthDp(prefs[Keys.PUCK_BORDER_WIDTH_DP] ?: 1f),
            puckBorderOpacityPct = clampBorderOpacityPct(prefs[Keys.PUCK_BORDER_OPACITY_PCT] ?: 80),
            densityMode = prefs[Keys.DENSITY_MODE] ?: DensityMode.COMFORTABLE.name,
            minimalMode = prefs[Keys.MINIMAL_MODE] ?: false,
            homeSectionsOrder = normalizeHomeOrder(prefs[Keys.HOME_SECTIONS_ORDER]),
            hiddenHomeSections = parseHiddenHomeSections(prefs[Keys.HIDDEN_HOME_SECTIONS]),
            munimEdgeThicknessDp = clampMunimThicknessDp(prefs[Keys.MUNIM_EDGE_THICKNESS] ?: 4f),
            munimEdgeHeightDp = clampMunimHeightDp(prefs[Keys.MUNIM_EDGE_HEIGHT] ?: 60f),
            munimEdgeLeftEnabled = prefs[Keys.MUNIM_EDGE_LEFT] ?: true,
            munimEdgeRightEnabled = prefs[Keys.MUNIM_EDGE_RIGHT] ?: true,
            munimEdgeOpacityPct = clampMunimOpacityPct(prefs[Keys.MUNIM_EDGE_OPACITY_PCT] ?: 100),
            munimEdgeColor = prefs[Keys.MUNIM_EDGE_COLOR] ?: MunimEdgeColorPreset.THEME.name,
            munimEdgeSyncVertical = prefs[Keys.MUNIM_EDGE_SYNC_VERTICAL] ?: true,
            munimEdgeLeftYFraction = clampMunimYFraction(prefs[Keys.MUNIM_EDGE_LEFT_Y] ?: 0.85f),
            munimEdgeRightYFraction = clampMunimYFraction(prefs[Keys.MUNIM_EDGE_RIGHT_Y] ?: 0.85f),
            hapticsEnabled = prefs[Keys.HAPTICS] ?: false,
            soundsEnabled = prefs[Keys.SOUNDS] ?: false,
            soundSuccessEnabled = prefs[Keys.SOUND_SUCCESS] ?: false,
            soundErrorEnabled = prefs[Keys.SOUND_ERROR] ?: false,
            autoUpdateEnabled = prefs[Keys.AUTO_UPDATE] ?: true,
            lastUpdateCheckEpochMs = prefs[Keys.LAST_UPDATE_CHECK] ?: 0L,
            remindUpdateNextLaunch = prefs[Keys.REMIND_UPDATE_NEXT_LAUNCH] ?: false,
            lastSeenVersionCode = prefs[Keys.LAST_SEEN_VERSION_CODE] ?: 0L,
            defaultCurrency = prefs[Keys.FMT_CURRENCY] ?: "INR",
            numberLocale = prefs[Keys.FMT_NUMBER_LOCALE] ?: "en-US",
            dateFormat = prefs[Keys.FMT_DATE_FORMAT] ?: "locale",
            weekStart = prefs[Keys.FMT_WEEK_START] ?: 1,
            timezone = prefs[Keys.FMT_TIMEZONE] ?: "Asia/Kolkata",
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            appTourCompleted = prefs[Keys.APP_TOUR_COMPLETED] ?: false,
            displayName = prefs[Keys.DISPLAY_NAME] ?: "",
            localAvatarPath = prefs[Keys.LOCAL_AVATAR_PATH] ?: "",
        )
    }

    suspend fun setPalette(palette: Palette) = edit { it[Keys.PALETTE] = palette.name }

    suspend fun setMode(mode: ThemeMode) = edit { it[Keys.MODE] = mode.name }

    suspend fun setAmoled(enabled: Boolean) = edit { it[Keys.AMOLED] = enabled }

    suspend fun setReduceMotion(enabled: Boolean) = edit { it[Keys.REDUCE_MOTION] = enabled }

    suspend fun setReduceTransparency(enabled: Boolean) = edit {
        it[Keys.REDUCE_TRANSPARENCY] = enabled
    }

    suspend fun setMunimEnabled(enabled: Boolean) = edit {
        it[Keys.MUNIM_ENABLED] = enabled
    }

    suspend fun setGlassRefraction(enabled: Boolean) = edit { it[Keys.GLASS_REFRACTION] = enabled }

    suspend fun setGlassBlurPct(pct: Int) = edit { it[Keys.GLASS_BLUR_PCT] = pct.coerceIn(0, 100) }

    suspend fun setGlassRimDp(dp: Float) = edit { it[Keys.GLASS_RIM_DP] = dp.coerceIn(0.5f, 3f) }

    suspend fun setGlassTintPct(pct: Int) = edit { it[Keys.GLASS_TINT_PCT] = pct.coerceIn(0, 100) }

    suspend fun setDockMaterial(material: DockMaterial) = edit { it[Keys.DOCK_MATERIAL] = material.name }

    suspend fun setDockShape(shape: DockShape) = edit { it[Keys.DOCK_SHAPE] = shape.name }

    suspend fun setPuckStyle(style: PuckStyle) = edit { it[Keys.PUCK_STYLE] = style.name }

    suspend fun setDockBorderEnabled(enabled: Boolean) = edit { it[Keys.DOCK_BORDER_ENABLED] = enabled }

    suspend fun setDockBorderWidthDp(dp: Float) = edit { it[Keys.DOCK_BORDER_WIDTH_DP] = clampDockBorderWidthDp(dp) }

    suspend fun setDockBorderOpacityPct(pct: Int) = edit { it[Keys.DOCK_BORDER_OPACITY_PCT] = clampBorderOpacityPct(pct) }

    suspend fun setPuckBorderEnabled(enabled: Boolean) = edit { it[Keys.PUCK_BORDER_ENABLED] = enabled }

    suspend fun setPuckBorderWidthDp(dp: Float) = edit { it[Keys.PUCK_BORDER_WIDTH_DP] = clampPuckBorderWidthDp(dp) }

    suspend fun setPuckBorderOpacityPct(pct: Int) = edit { it[Keys.PUCK_BORDER_OPACITY_PCT] = clampBorderOpacityPct(pct) }

    suspend fun setDensityMode(mode: DensityMode) = edit { it[Keys.DENSITY_MODE] = mode.name }

    suspend fun setMinimalMode(enabled: Boolean) = edit { it[Keys.MINIMAL_MODE] = enabled }

    suspend fun setHomeSectionsOrder(order: List<String>) = edit {
        it[Keys.HOME_SECTIONS_ORDER] = order.joinToString(",")
    }

    suspend fun setHiddenHomeSections(hidden: Set<String>) = edit {
        it[Keys.HIDDEN_HOME_SECTIONS] = hidden.joinToString(",")
    }

    suspend fun resetHomeLayout() = edit {
        it.remove(Keys.HOME_SECTIONS_ORDER)
        it.remove(Keys.HIDDEN_HOME_SECTIONS)
    }

    suspend fun setMunimEdgeThicknessDp(dp: Float) = edit { it[Keys.MUNIM_EDGE_THICKNESS] = clampMunimThicknessDp(dp) }

    suspend fun setMunimEdgeHeightDp(dp: Float) = edit { it[Keys.MUNIM_EDGE_HEIGHT] = clampMunimHeightDp(dp) }

    suspend fun setMunimEdgeLeftEnabled(enabled: Boolean) = edit { it[Keys.MUNIM_EDGE_LEFT] = enabled }

    suspend fun setMunimEdgeRightEnabled(enabled: Boolean) = edit { it[Keys.MUNIM_EDGE_RIGHT] = enabled }

    suspend fun setMunimEdgeOpacityPct(pct: Int) = edit { it[Keys.MUNIM_EDGE_OPACITY_PCT] = clampMunimOpacityPct(pct) }

    suspend fun setMunimEdgeColor(preset: MunimEdgeColorPreset) = edit { it[Keys.MUNIM_EDGE_COLOR] = preset.name }

    suspend fun setMunimEdgeSyncVertical(sync: Boolean) = edit { it[Keys.MUNIM_EDGE_SYNC_VERTICAL] = sync }

    suspend fun setMunimEdgeLeftYFraction(fraction: Float) = edit {
        it[Keys.MUNIM_EDGE_LEFT_Y] = clampMunimYFraction(fraction)
    }

    suspend fun setMunimEdgeRightYFraction(fraction: Float) = edit {
        it[Keys.MUNIM_EDGE_RIGHT_Y] = clampMunimYFraction(fraction)
    }

    suspend fun setHapticsEnabled(enabled: Boolean) = edit { it[Keys.HAPTICS] = enabled }

    suspend fun setSoundsEnabled(enabled: Boolean) = edit { it[Keys.SOUNDS] = enabled }

    suspend fun setSoundSuccessEnabled(enabled: Boolean) = edit { it[Keys.SOUND_SUCCESS] = enabled }

    suspend fun setSoundErrorEnabled(enabled: Boolean) = edit { it[Keys.SOUND_ERROR] = enabled }

    suspend fun setAutoUpdateEnabled(enabled: Boolean) = edit { it[Keys.AUTO_UPDATE] = enabled }

    suspend fun setLastUpdateCheckEpochMs(epochMs: Long) = edit { it[Keys.LAST_UPDATE_CHECK] = epochMs }

    suspend fun setRemindUpdateNextLaunch(remind: Boolean) = edit {
        it[Keys.REMIND_UPDATE_NEXT_LAUNCH] = remind
    }

    suspend fun setLastSeenVersionCode(versionCode: Long) = edit {
        it[Keys.LAST_SEEN_VERSION_CODE] = versionCode
    }

    suspend fun setFormatPreferences(prefs: FormatPreferences) = edit {
        it[Keys.FMT_CURRENCY] = prefs.defaultCurrency
        it[Keys.FMT_NUMBER_LOCALE] = prefs.numberLocale
        it[Keys.FMT_DATE_FORMAT] = prefs.dateFormat
        it[Keys.FMT_WEEK_START] = prefs.weekStart
        it[Keys.FMT_TIMEZONE] = prefs.timezone
    }

    suspend fun setOnboardingCompleted(completed: Boolean) = edit {
        it[Keys.ONBOARDING_COMPLETED] = completed
    }

    suspend fun setAppTourCompleted(completed: Boolean) = edit {
        it[Keys.APP_TOUR_COMPLETED] = completed
    }

    suspend fun setDisplayName(name: String) = edit {
        it[Keys.DISPLAY_NAME] = name.trim()
    }

    suspend fun setLocalAvatarPath(path: String) = edit {
        if (path.isBlank()) it.remove(Keys.LOCAL_AVATAR_PATH) else it[Keys.LOCAL_AVATAR_PATH] = path
    }

    suspend fun clearAll() = edit { it.clear() }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.themeDataStore.edit(block)
    }
}

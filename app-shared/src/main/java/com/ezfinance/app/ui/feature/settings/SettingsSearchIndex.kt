package com.ezfinance.app.ui.feature.settings

import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.ui.navigation.Routes

/** One settings section: where it lives, its group, and the items inside it. */
data class SettingsSectionDef(
    val id: String,
    val title: String,
    val group: String,
    val route: String,
    val items: List<String> = emptyList(),
    /** Optional pill badge shown on the Settings row (e.g. "Coming soon", "In review"). */
    val statusBadge: String? = null,
    /** Deferred sections are non-interactive and excluded from search. */
    val deferred: Boolean = false,
)

/** One search hit: a section, or an item inside a section (context = the section). */
data class SettingsSearchResult(
    val sectionTitle: String,
    val itemLabel: String?,
    val route: String,
)

const val SETTINGS_GROUP_PERSONALISATION = "Personalisation"
const val SETTINGS_GROUP_DATA = "Data"
const val SETTINGS_GROUP_CAPTURE = "Capture & AI"
const val SETTINGS_GROUP_ACCOUNT = "Account"
const val SETTINGS_GROUP_SUPPORT = "Support"

val SETTINGS_GROUPS = listOf(
    SETTINGS_GROUP_PERSONALISATION,
    SETTINGS_GROUP_DATA,
    SETTINGS_GROUP_CAPTURE,
    SETTINGS_GROUP_ACCOUNT,
    SETTINGS_GROUP_SUPPORT,
)

val SETTINGS_SECTIONS = listOf(
    SettingsSectionDef(
        "profile", "Profile", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_PROFILE,
        items = listOf("Profile photo", "Name", "Email"),
    ),
    SettingsSectionDef(
        "appearance", "Appearance", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_APPEARANCE,
        items = listOf("Theme", "Mode", "AMOLED", "Reduce motion", "Reduce transparency", "Compact mode", "Density", "Minimal mode", "Privacy mode"),
    ),
    SettingsSectionDef(
        "formatting", "Formatting", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_FORMATTING,
        items = listOf("Display currency", "Number format", "Date format", "Week starts on", "Timezone"),
    ),
    SettingsSectionDef(
        "setup", "Setup", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_SETUP,
        items = listOf("Re-run setup", "First-run steps"),
    ),
    SettingsSectionDef(
        "sound", "Sound & Haptics", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_SOUND,
        items = listOf("Haptics", "Sounds", "Success sound", "Error sound"),
    ),
    SettingsSectionDef(
        "dock", "Dock", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_DOCK,
        items = listOf(
            "Dock material", "Complete opaque", "Liquid opaque", "Frosted glass",
            "Tinted glass", "Translucent", "Liquid glass", "Dock shape", "Squircle",
            "Puck style", "Refraction", "Blur", "Rim", "Tint darkness",
        ),
    ),
    SettingsSectionDef(
        "cloud-sync", "Storage & Backup", SETTINGS_GROUP_DATA, Routes.SETTINGS_CLOUD_SYNC,
        items = listOf("Saved on your phone", "Group sync", "Sync ID", "Private & encrypted", "Backup", "Export ZIP"),
    ),
    SettingsSectionDef(
        "exchange", "Exchange rates", SETTINGS_GROUP_DATA, Routes.SETTINGS_EXCHANGE,
        items = listOf("Refresh daily rates", "Manual rate", "Cached exchange rates", "Frankfurter"),
        statusBadge = "In review",
    ),
    SettingsSectionDef(
        "notifications", "Notifications", SETTINGS_GROUP_DATA, Routes.SETTINGS_NOTIFICATIONS,
        items = listOf("AutoCapture alerts", "Balance mismatch alerts", "Expenses", "Settlements", "Comments", "Members", "Other"),
    ),
    SettingsSectionDef(
        "import", "Import", SETTINGS_GROUP_DATA, Routes.SETTINGS_IMPORT,
        items = listOf("Import CSV", "CSV wizard", "Personal", "Ledger", "Groups"),
    ),
    SettingsSectionDef(
        "export-backup", "Export, Backup & Reset", SETTINGS_GROUP_DATA, Routes.SETTINGS_EXPORT_BACKUP,
        items = listOf("Export ZIP", "Backup", "Auto-backup", "Start fresh", "Wipe local data"),
    ),
    SettingsSectionDef(
        "autocapture", "AutoCapture", SETTINGS_GROUP_CAPTURE, Routes.SETTINGS_AUTOCAPTURE,
        items = listOf("SMS inbox scan", "Live SMS detection", "App notification detection", "New transaction alerts", "Balance mismatch alerts", "SMS scan range"),
    ),
    SettingsSectionDef(
        "capture_rules", "Capture Rules", SETTINGS_GROUP_CAPTURE, Routes.SETTINGS_CAPTURE_RULES,
        items = listOf("Bank map rules", "Card last 4", "Merchant categories", "People & group rules"),
    ),
    SettingsSectionDef(
        "munim", "Munim", SETTINGS_GROUP_CAPTURE, Routes.SETTINGS_MUNIM,
        items = listOf("AI key", "BYOK", "Provider", "Enable Munim", "Left edge line", "Right edge line", "Line thickness", "Line height"),
    ),
    SettingsSectionDef(
        "pro", "EZfinance Pro", SETTINGS_GROUP_ACCOUNT, Routes.SETTINGS_PRO,
        items = listOf("Subscription", "Free trial", "Restore purchase", "Order history", "Receipt storage", "Manage plan"),
    ),
    SettingsSectionDef(
        "security", "Security", SETTINGS_GROUP_ACCOUNT, Routes.SETTINGS_SECURITY,
        items = listOf("App lock", "Privacy", "Local data"),
    ),
    SettingsSectionDef(
        "privacy", "Privacy & Lock", SETTINGS_GROUP_ACCOUNT, Routes.SETTINGS_PRIVACY,
        items = listOf("PIN lock", "Change PIN", "Security questions", "Fingerprint", "Face unlock", "Lock timeout", "Privacy Mode", "Hide balances", "Screenshots"),
    ),
    SettingsSectionDef(
        "permissions", "Permissions", SETTINGS_GROUP_ACCOUNT, Routes.SETTINGS_PERMISSIONS,
        items = listOf("Permissions", "SMS messages", "Microphone", "Notification access", "Notifications", "Biometric unlock", "Manifest"),
    ),
    SettingsSectionDef(
        "help", "Help Centre", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_HELP,
        items = listOf("FAQ", "Community", "Offline"),
    ),
    SettingsSectionDef(
        "guide", "App Guide", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_GUIDE,
        items = listOf("Navigation", "Menus", "Dock & Glass", "Privacy & PIN", "Walkthrough"),
    ),
    SettingsSectionDef(
        "about", "About", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_ABOUT,
        items = listOf("Version", "Privacy policy", "Licences", "Third-party notices"),
    ),
)

val SETTINGS_SECTIONS_ONLINE = listOf(
    SettingsSectionDef(
        "profile", "Profile", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_PROFILE,
        items = listOf("Profile photo", "Name", "Email"),
    ),
    SettingsSectionDef(
        "appearance", "Appearance", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_APPEARANCE,
        items = listOf("Theme", "Mode", "AMOLED", "Reduce motion", "Reduce transparency", "Compact mode", "Density", "Minimal mode", "Privacy mode"),
    ),
    SettingsSectionDef(
        "formatting", "Formatting", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_FORMATTING,
        items = listOf("Display currency", "Number format", "Date format", "Week starts on", "Timezone"),
    ),
    SettingsSectionDef(
        "setup", "Setup", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_SETUP,
        items = listOf("Re-run setup", "First-run steps"),
    ),
    SettingsSectionDef(
        "sound", "Sound & Haptics", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_SOUND,
        items = listOf("Haptics", "Sounds", "Success sound", "Error sound"),
    ),
    SettingsSectionDef(
        "dock", "Dock", SETTINGS_GROUP_PERSONALISATION, Routes.SETTINGS_DOCK,
        items = listOf(
            "Dock material", "Complete opaque", "Liquid opaque", "Frosted glass",
            "Tinted glass", "Translucent", "Liquid glass", "Dock shape", "Squircle",
            "Puck style", "Refraction", "Blur", "Rim", "Tint darkness",
        ),
    ),
    SettingsSectionDef(
        "cloud-sync", "Storage & Cloud Sync", SETTINGS_GROUP_DATA, Routes.SETTINGS_CLOUD_SYNC,
        items = listOf("Saved on your phone", "Online sync", "Sync ID", "Private & encrypted", "Cloud sync", "Sync now", "Sync address", "Backup"),
    ),
    SettingsSectionDef(
        "exchange", "Exchange rates", SETTINGS_GROUP_DATA, Routes.SETTINGS_EXCHANGE,
        items = listOf("Refresh daily rates", "Manual rate", "Cached exchange rates", "Frankfurter"),
        statusBadge = "In review",
    ),
    SettingsSectionDef(
        "notifications", "Notifications", SETTINGS_GROUP_DATA, Routes.SETTINGS_NOTIFICATIONS,
        items = listOf("AutoCapture alerts", "Balance mismatch alerts", "Expenses", "Settlements", "Comments", "Members", "Other"),
    ),
    SettingsSectionDef(
        "notifications_inbox", "Notification inbox", SETTINGS_GROUP_DATA, Routes.NOTIFICATIONS,
        items = listOf("Inbox", "Support replies", "Announcements", "Mark all read", "Unread"),
    ),
    SettingsSectionDef(
        "import", "Import", SETTINGS_GROUP_DATA, Routes.SETTINGS_IMPORT,
        items = listOf("Import CSV", "CSV wizard", "Personal", "Ledger", "Groups"),
    ),
    SettingsSectionDef(
        "export-backup", "Export, Backup & Reset", SETTINGS_GROUP_DATA, Routes.SETTINGS_EXPORT_BACKUP,
        items = listOf("Export ZIP", "Backup", "Auto-backup", "Start fresh", "Wipe local data"),
    ),
    SettingsSectionDef(
        "autocapture", "AutoCapture", SETTINGS_GROUP_CAPTURE, Routes.SETTINGS_AUTOCAPTURE,
        items = listOf("SMS inbox scan", "Live SMS detection", "App notification detection", "New transaction alerts", "Balance mismatch alerts", "SMS scan range"),
    ),
    SettingsSectionDef(
        "capture_rules", "Capture Rules", SETTINGS_GROUP_CAPTURE, Routes.SETTINGS_CAPTURE_RULES,
        items = listOf("Bank map rules", "Card last 4", "Merchant categories", "People & group rules"),
    ),
    SettingsSectionDef(
        "munim", "Munim", SETTINGS_GROUP_CAPTURE, Routes.SETTINGS_MUNIM,
        items = listOf("AI key", "BYOK", "Provider", "Enable Munim", "Left edge line", "Right edge line", "Line thickness", "Line height"),
    ),
    SettingsSectionDef(
        "account", "Account & Sign in", SETTINGS_GROUP_ACCOUNT, Routes.SETTINGS_ACCOUNT,
        items = listOf(
            "Sign in", "Create account", "Sign up", "Forgot password", "Reset password",
            "Email", "Password", "Cloud sync", "Supabase", "Account", "Sign out",
        ),
    ),
    SettingsSectionDef(
        "pro", "EZfinance Pro", SETTINGS_GROUP_ACCOUNT, Routes.SETTINGS_PRO,
        items = listOf("Subscription", "Free trial", "Restore purchase", "Order history", "Receipt storage", "Manage plan"),
    ),
    SettingsSectionDef(
        "security", "Security", SETTINGS_GROUP_ACCOUNT, Routes.SETTINGS_SECURITY,
        items = listOf("Current password", "New password", "Sign out", "Reset link", "Delete account"),
    ),
    SettingsSectionDef(
        "privacy", "Privacy & Lock", SETTINGS_GROUP_ACCOUNT, Routes.SETTINGS_PRIVACY,
        items = listOf("PIN lock", "Change PIN", "Security questions", "Fingerprint", "Face unlock", "Lock timeout", "Privacy Mode", "Hide balances", "Screenshots"),
    ),
    SettingsSectionDef(
        "permissions", "Permissions", SETTINGS_GROUP_ACCOUNT, Routes.SETTINGS_PERMISSIONS,
        items = listOf("Permissions", "SMS messages", "Microphone", "Notification access", "Notifications", "Biometric unlock", "Manifest"),
    ),
    SettingsSectionDef(
        "support_center", "Support Centre", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_SUPPORT,
        items = listOf("Support tickets", "New request", "Replies", "Reopen request", "Screenshot", "Contact support"),
    ),
    SettingsSectionDef(
        "help", "Help Centre", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_HELP,
        items = listOf("FAQ", "Contact support"),
    ),
    SettingsSectionDef(
        "request", "Request Centre", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_REQUEST,
        items = listOf("Bug report", "Feature request", "Send request"),
    ),
    SettingsSectionDef(
        "guide", "App Guide", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_GUIDE,
        items = listOf("Navigation", "Menus", "Dock & Glass", "Munim AI", "Supabase setup", "Privacy & PIN", "Walkthrough"),
    ),
    SettingsSectionDef(
        "updates", "Updates", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_UPDATES,
        items = listOf("Check for updates", "Changelog", "GitHub releases"),
    ),
    SettingsSectionDef(
        "about", "About", SETTINGS_GROUP_SUPPORT, Routes.SETTINGS_ABOUT,
        items = listOf("Version", "Privacy policy", "Licences", "Third-party notices"),
    ),
)

fun effectiveSettingsSections(): List<SettingsSectionDef> =
    if (PlatformRuntime.isOnlineAvailable()) SETTINGS_SECTIONS_ONLINE else SETTINGS_SECTIONS

/**
 * Search covers section titles and the items inside them. A section hit comes
 * first (item null); matching items follow with the section as context.
 * Deferred sections never produce hits.
 */
fun searchSettings(query: String): List<SettingsSearchResult> =
    searchSettingsIn(query, effectiveSettingsSections())

fun searchSettingsIn(query: String, sections: List<SettingsSectionDef>): List<SettingsSearchResult> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return emptyList()
    val results = mutableListOf<SettingsSearchResult>()
    for (section in sections) {
        if (section.deferred) continue
        if (section.title.lowercase().contains(needle)) {
            results += SettingsSearchResult(section.title, null, section.route)
        }
        for (item in section.items) {
            if (item.lowercase().contains(needle)) {
                results += SettingsSearchResult(section.title, item, section.route)
            }
        }
    }
    return results
}

package com.ezfinance.app.ui.navigation

/**
 * Top-level destinations. One NavHost, one back stack. The dock has five fixed
 * slots ([Home] · [Accounts] · [+] · [Shared] · [Insights]); Settings is reached
 * from the header gear or Left Sidebar, and Inbox/Notifications from the header.
 * All legacy routes remain registered for Left Sidebar links, in-page links,
 * deep links, and widgets.
 */
object Routes {
    const val OVERVIEW = "overview"
    const val TRANSACTIONS = "transactions"
    const val ACCOUNTS = "accounts"
    const val WALLET_DETAIL = "wallet_detail/{walletId}"
    const val SHARED = "shared"
    const val SHARED_GROUPS = "shared/groups"
    const val SHARED_PEOPLE = "shared/people"
    const val SHARED_ANALYTICS = "shared/analytics"
    const val SHARED_UPDATES = "shared/updates"
    const val INSIGHTS = "insights"
    const val PLAN = "plan"
    const val GROUPS = "groups"
    const val SETTINGS = "settings"

    /** Settings sub-screens: tap-through pages under the settings root. */
    const val SETTINGS_PRO = "settings/pro"
    const val SETTINGS_PROFILE = "settings/profile"
    const val SETTINGS_APPEARANCE = "settings/appearance"
    const val SETTINGS_FORMATTING = "settings/formatting"
    const val SETTINGS_SETUP = "settings/setup"
    const val SETTINGS_SOUND = "settings/sound-haptics"
    const val SETTINGS_DOCK = "settings/dock"
    const val SETTINGS_ACCOUNT = "settings/account"
    const val SETTINGS_CATEGORIES = "settings/categories"
    const val SETTINGS_PRIORITIES = "settings/priorities"
    const val SETTINGS_EXCHANGE = "settings/exchange"
    const val SETTINGS_NOTIFICATIONS = "settings/notifications"
    const val SETTINGS_IMPORT = "settings/import"
    const val SETTINGS_EXPORT_BACKUP = "settings/export-backup"
    const val SETTINGS_AUTOCAPTURE = "settings/autocapture"
    const val SETTINGS_CAPTURE_RULES = "settings/capture_rules"
    const val SETTINGS_MUNIM = "settings/munim"
    const val SETTINGS_SECURITY = "settings/security"
    const val SETTINGS_PRIVACY = "settings/privacy"
    const val SETTINGS_PERMISSIONS = "settings/permissions"
    const val SETTINGS_HELP = "settings/help"
    const val SETTINGS_REQUEST = "settings/request"
    const val SETTINGS_SUPPORT = "settings/support"
    const val SETTINGS_SUPPORT_THREAD = "settings/support/thread/{threadId}"
    const val SETTINGS_ABOUT = "settings/about"
    const val SETTINGS_UPDATES = "settings/updates"
    const val SETTINGS_GUIDE = "settings/guide"
    const val SETTINGS_POLICY = "settings/privacy-policy"
    const val SETTINGS_LICENCES = "settings/licences"

    const val BUDGET = "budget"
    const val GOALS = "goals"
    const val SAVINGS = "savings"
    const val REPORTS = "reports"
    const val BILLS = "bills"
    const val SUBSCRIPTIONS = "subscriptions"

    const val GROUP_DETAIL = "group_detail/{groupId}"
    const val NEW_GROUP = "shared_new_group"
    const val EDIT_GROUP = "group_edit/{groupId}"
    const val GROUP_SETTLE = "group_settle/{groupId}?from={from}&to={to}&amount={amount}"
    const val GROUP_INVITE = "group_invite/{groupId}"
    const val GROUP_EXPENSE_DETAIL = "group_expense/{groupId}/{expenseId}"
    const val GROUP_PAYMENT_DETAIL = "group_payment/{groupId}/{settlementId}"
    const val GROUP_ADD_EXPENSE = "group_add_expense/{groupId}?expenseId={expenseId}"
    const val ADD_FRIEND = "shared_add_friend"
    const val JOIN_GROUP = "shared_join_group"
    const val FRIEND_DETAIL = "friend_detail/{contactKey}"
    const val FRIEND_DIRECT_ENTRY = "friend_direct_entry/{contactKey}?groupId={groupId}&expenseId={expenseId}&iGave={iGave}"
    const val FRIEND_DIRECT_DETAIL = "friend_direct_detail/{contactKey}/{groupId}/{expenseId}"
    const val CLAIM_NAME = "group_claim_name/{groupId}"
    const val GROUP_CSV_IMPORT = "group_csv_import/{groupId}"
    const val INBOX = "inbox"
    // Notification inbox lives under settings/ so the settings search/routing contract holds;
    // FCM/deep links still target `ezfinance://notifications` -> DeepLinkTarget.NOTIFICATIONS.
    const val NOTIFICATIONS = "settings/notifications-inbox"
    const val CAPTURE_SCAN = "capture_scan"
    const val CAPTURE_REVIEW = "capture_review/{itemId}"
    const val HISTORY = "history"

    /** Utility screens reachable from module actions and Left Sidebar. */
    const val IMPORT = "import"

    /** Dock destinations (v3); the universal `+` is a separate right-side action. */
    val bottomTabs: List<String> = listOf(OVERVIEW, ACCOUNTS, PLAN, SHARED, INSIGHTS)

    /** Every destination registered in the NavHost (utilities excluded). */
    val all: List<String> = listOf(
        OVERVIEW, ACCOUNTS, PLAN, SHARED, INSIGHTS,
        REPORTS, HISTORY,
        TRANSACTIONS, BUDGET, GOALS, SAVINGS,
        BILLS, SUBSCRIPTIONS,
        GROUPS,
        INBOX, SETTINGS,
    )

    fun label(route: String): String {
        if (route.startsWith("settings/support/thread/")) return "Support thread"
        if (route.startsWith("wallet_detail/")) return "Wallet"
        return when (route) {
        OVERVIEW -> "Home"
        TRANSACTIONS -> "Transactions"
        ACCOUNTS -> "Wallets"
        SHARED -> "Splits"
        SHARED_GROUPS -> "Groups"
        SHARED_PEOPLE -> "People"
        SHARED_ANALYTICS -> "Analytics"
        SHARED_UPDATES -> "Updates"
        INSIGHTS -> "Insights"
        PLAN -> "Plan"
        GROUPS -> "Groups"
        SETTINGS -> "Settings"
        SETTINGS_PRO -> "EZfinance Pro"
        SETTINGS_PROFILE -> "Profile"
        SETTINGS_APPEARANCE -> "Appearance"
        SETTINGS_FORMATTING -> "Formatting"
        SETTINGS_SETUP -> "Setup"
        SETTINGS_SOUND -> "Sound & Haptics"
        SETTINGS_DOCK -> "Dock"
        SETTINGS_ACCOUNT -> "Account & Sign in"
        SETTINGS_CATEGORIES -> "Categories"
        SETTINGS_PRIORITIES -> "Priorities"
        SETTINGS_EXCHANGE -> "Exchange rates"
        SETTINGS_NOTIFICATIONS -> "Notifications"
        SETTINGS_IMPORT -> "Import"
        SETTINGS_EXPORT_BACKUP -> "Export & Backup"
        SETTINGS_AUTOCAPTURE -> "AutoCapture"
        SETTINGS_CAPTURE_RULES -> "Capture Rules"
        SETTINGS_MUNIM -> "Munim"
        SETTINGS_SECURITY -> "Security"
        SETTINGS_PRIVACY -> "Privacy & Lock"
        SETTINGS_PERMISSIONS -> "Permissions"
        SETTINGS_HELP -> "Help Centre"
        SETTINGS_REQUEST -> "Request Centre"
        SETTINGS_SUPPORT -> "Support Centre"
        SETTINGS_SUPPORT_THREAD -> "Support thread"
        SETTINGS_ABOUT -> "About"
        SETTINGS_UPDATES -> "Updates"
        SETTINGS_GUIDE -> "App Guide"
        SETTINGS_POLICY -> "Privacy Policy"
        SETTINGS_LICENCES -> "Licences"
        BUDGET -> "Budgets"
        GOALS -> "Goals"
        SAVINGS -> "Savings"
        REPORTS -> "Reports"
        BILLS -> "Bills"
        SUBSCRIPTIONS -> "Subscriptions"
        INBOX -> "Inbox"
        NOTIFICATIONS -> "Notifications"
        CAPTURE_SCAN -> "Scan SMS"
        CAPTURE_REVIEW -> "Review payment"
        HISTORY -> "History"
        IMPORT -> "Import"
        else -> "Home"
        }
    }
}

/** Pure route-graph helpers: JVM-testable without a Compose nav controller. */
fun tabIndex(route: String): Int = Routes.all.indexOf(route).takeIf { it >= 0 } ?: 0

fun routeAt(index: Int): String = Routes.all.getOrElse(index) { Routes.OVERVIEW }

fun sharedSubpageRoute(section: String): String = when (section.lowercase()) {
    "groups" -> Routes.SHARED_GROUPS
    "people", "contacts" -> Routes.SHARED_PEOPLE
    "analytics" -> Routes.SHARED_ANALYTICS
    "updates", "activity" -> Routes.SHARED_UPDATES
    else -> Routes.SHARED
}

fun groupDetailRoute(groupId: String): String = "group_detail/$groupId"

fun walletDetailRoute(walletId: String): String {
    val enc = runCatching { java.net.URLEncoder.encode(walletId, "UTF-8") }.getOrDefault(walletId)
    return "wallet_detail/$enc"
}

/** Full-screen wallet detail page with its own top bar and NO floating dock / app header. */
fun isFullScreenWalletRoute(route: String): Boolean = route.startsWith("wallet_detail/")

fun editGroupRoute(groupId: String): String = "group_edit/$groupId"

fun groupInviteRoute(groupId: String): String = "group_invite/$groupId"

fun groupExpenseDetailRoute(groupId: String, expenseId: String): String =
    "group_expense/$groupId/$expenseId"

fun groupPaymentDetailRoute(groupId: String, settlementId: String): String =
    "group_payment/$groupId/$settlementId"

fun groupAddExpenseRoute(groupId: String, expenseId: String = ""): String {
    val enc = { s: String -> java.net.URLEncoder.encode(s, "UTF-8") }
    return "group_add_expense/$groupId?expenseId=${enc(expenseId)}"
}

fun groupSettleRoute(
    groupId: String,
    from: String = "",
    to: String = "",
    amount: String = "",
): String {
    val enc = { s: String -> java.net.URLEncoder.encode(s, "UTF-8") }
    return "group_settle/$groupId?from=${enc(from)}&to=${enc(to)}&amount=${enc(amount)}"
}

fun friendDetailRoute(contactKey: String): String {
    val enc = java.net.URLEncoder.encode(contactKey, "UTF-8")
    return "friend_detail/$enc"
}

fun friendDirectEntryRoute(
    contactKey: String,
    groupId: String = "",
    expenseId: String = "",
    iGave: Boolean = true,
): String {
    val enc = { s: String -> java.net.URLEncoder.encode(s, "UTF-8") }
    return "friend_direct_entry/${enc(contactKey)}?groupId=${enc(groupId)}&expenseId=${enc(expenseId)}&iGave=$iGave"
}

fun friendDirectDetailRoute(
    contactKey: String,
    groupId: String,
    expenseId: String,
): String {
    val enc = { s: String -> java.net.URLEncoder.encode(s, "UTF-8") }
    return "friend_direct_detail/${enc(contactKey)}/${enc(groupId)}/${enc(expenseId)}"
}

fun claimNameRoute(groupId: String): String = "group_claim_name/$groupId"

fun groupCsvImportRoute(groupId: String): String = "group_csv_import/$groupId"

fun captureReviewRoute(itemId: String? = null): String {
    val raw = itemId?.takeIf { it.isNotBlank() } ?: "start"
    val enc = runCatching { java.net.URLEncoder.encode(raw, "UTF-8") }.getOrDefault("start")
    return "capture_review/$enc"
}

fun supportThreadRoute(threadId: String): String {
    val enc = runCatching {
        java.net.URLEncoder.encode(threadId.trim(), "UTF-8").replace("+", "%20")
    }.getOrDefault(threadId.trim())
    return "settings/support/thread/$enc"
}

/** Full-screen capture sub-pages with their own top bar and NO floating dock / app header. */
fun isFullScreenCaptureRoute(route: String): Boolean =
    route == Routes.CAPTURE_SCAN || route.startsWith("capture_review/")

/** Resolve a nav pattern with arguments to its hub page route (detail -> Shared). */
fun hubRouteFor(current: String): String =
    when {
        isFullScreenSharedRoute(current) -> Routes.SHARED
        isFullScreenWalletRoute(current) -> Routes.ACCOUNTS
        else -> current
    }

/** Settings root and every sub-screen: no dock, glass-back header. */
fun isSettingsRoute(route: String): Boolean =
    route == Routes.SETTINGS || route.startsWith("settings/")

/** Full-screen Shared sub-pages with their own top bar and NO floating dock / app header. */
fun isFullScreenSharedRoute(route: String): Boolean =
    route == Routes.SHARED_GROUPS ||
        route == Routes.SHARED_PEOPLE ||
        route == Routes.SHARED_ANALYTICS ||
        route == Routes.SHARED_UPDATES ||
        route == Routes.NEW_GROUP ||
        route.startsWith("group_detail/") ||
        route.startsWith("group_settle/") ||
        route.startsWith("group_invite/") ||
        route.startsWith("group_expense/") ||
        route.startsWith("group_payment/") ||
        route.startsWith("group_add_expense/") ||
        route.startsWith("group_edit/") ||
        route == Routes.ADD_FRIEND ||
        route == Routes.JOIN_GROUP ||
        route.startsWith("friend_detail/") ||
        route.startsWith("friend_direct_entry/") ||
        route.startsWith("friend_direct_detail/") ||
        route.startsWith("group_claim_name/") ||
        route.startsWith("group_csv_import/")

/** One-path navigation: destinations inside the graph navigate, others stay put. */
fun singlePathNavigate(current: String, target: String): String =
    if (
        target != current && (
            target in Routes.all ||
                target == Routes.NOTIFICATIONS ||
                isSettingsRoute(target) ||
                isFullScreenSharedRoute(target) ||
                isFullScreenCaptureRoute(target) ||
                isFullScreenWalletRoute(target)
            )
    ) {
        target
    } else {
        current
    }

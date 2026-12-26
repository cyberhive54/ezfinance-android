package com.ezfinance.app.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import android.app.Activity
import android.view.WindowManager
import com.ezfinance.app.BuildConfig
import com.ezfinance.app.R
import com.ezfinance.app.data.PrivacyPrefs
import com.ezfinance.app.data.PrivacyStore
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.CaptureRepository
import com.ezfinance.app.data.repository.AnalyticsRepository
import com.ezfinance.app.data.repository.BillsRepository
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.ExportRepository
import com.ezfinance.app.data.repository.GoalsRepository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.HttpSignerBridge
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.data.repository.OverviewRepository
import com.ezfinance.app.data.repository.AnalyticsCache
import com.ezfinance.app.data.repository.ReportsCache
import com.ezfinance.app.data.repository.OverviewCache
import com.ezfinance.app.data.repository.ReportsRepository
import com.ezfinance.app.data.repository.SettingsRepository
import com.ezfinance.app.data.repository.SubscriptionsRepository
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.GlassPuck
import com.ezfinance.app.ui.common.GlassSurface
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.REDUCED_MOTION_DURATION_MS
import com.ezfinance.app.ui.common.motionSpec
import com.ezfinance.app.ui.feature.accounts.AccountsScreen
import com.ezfinance.app.ui.feature.accounts.AccountsViewModel
import com.ezfinance.app.ui.feature.analytics.AnalyticsScreen
import com.ezfinance.app.ui.feature.analytics.AnalyticsViewModel
import com.ezfinance.app.ui.feature.bills.BillsScreen
import com.ezfinance.app.ui.feature.bills.BillsViewModel
import com.ezfinance.app.ui.feature.budget.BudgetScreen
import com.ezfinance.app.ui.feature.budget.BudgetViewModel
import com.ezfinance.app.ui.feature.goals.GoalsScreen
import com.ezfinance.app.ui.feature.goals.GoalsViewModel
import com.ezfinance.app.ui.feature.groups.GroupDetailScreen
import com.ezfinance.app.ui.feature.groups.GroupDetailViewModel
import com.ezfinance.app.ui.feature.history.HistoryScreen
import com.ezfinance.app.ui.feature.import.ImportScreen
import com.ezfinance.app.ui.feature.import.ImportViewModel
import com.ezfinance.app.ui.feature.inbox.InboxScreen
import com.ezfinance.app.ui.feature.insights.InsightsScreen
import com.ezfinance.app.ui.feature.onboarding.OnboardingScreen
import com.ezfinance.app.ui.feature.overview.CustomizeHomeSheet
import com.ezfinance.app.ui.feature.overview.OverviewScreen
import com.ezfinance.app.ui.feature.overview.OverviewViewModel
import com.ezfinance.app.ui.feature.plan.PlanScreen
import com.ezfinance.app.ui.feature.reports.ReportsExportSheet
import com.ezfinance.app.ui.feature.reports.ReportsScreen
import com.ezfinance.app.ui.feature.reports.ReportsViewModel
import com.ezfinance.app.data.entitlement.EntitlementSystem
import com.ezfinance.app.domain.tier.EntitlementRules
import com.ezfinance.app.domain.tier.Feature
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.ProLockedFeature
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.ui.common.CloudIcon
import com.ezfinance.app.ui.feature.auth.AuthScreen
import com.ezfinance.app.ui.feature.auth.LocalAuthLauncher
import com.ezfinance.app.ui.feature.pro.LocalEntitlement
import com.ezfinance.app.ui.feature.pro.LocalPaywallLauncher
import com.ezfinance.app.ui.feature.pro.LocalProScreenLauncher
import com.ezfinance.app.ui.feature.pro.PaywallRequest
import com.ezfinance.app.ui.feature.pro.PaywallSheet
import com.ezfinance.app.ui.feature.pro.ProSettingsScreen
import com.ezfinance.app.ui.feature.settings.SettingsScreen
import com.ezfinance.app.ui.feature.shared.SharedScreen
import com.ezfinance.app.data.repository.ProfileRepository
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.formatPreferencesOf
import com.ezfinance.app.ui.theme.forAccess
import com.ezfinance.app.ui.feature.settings.AppearanceSettingsScreen
import com.ezfinance.app.ui.feature.settings.AutoCaptureSettingsScreen
import com.ezfinance.app.ui.feature.settings.CaptureRulesScreen
import com.ezfinance.app.ui.feature.settings.CategoriesSettingsScreen
import com.ezfinance.app.ui.feature.settings.DockSettingsScreen
import com.ezfinance.app.ui.feature.settings.ExchangeSettingsScreen
import com.ezfinance.app.ui.feature.settings.ExchangeViewModel
import com.ezfinance.app.ui.feature.settings.AboutScreen
import com.ezfinance.app.ui.feature.settings.ExportBackupScreen
import com.ezfinance.app.ui.feature.settings.FormattingSettingsScreen
import com.ezfinance.app.ui.feature.settings.GuideSettingsScreen
import com.ezfinance.app.ui.feature.settings.HelpCentreScreen
import com.ezfinance.app.ui.feature.settings.LockScreen
import com.ezfinance.app.ui.feature.settings.MunimSettingsScreen
import com.ezfinance.app.ui.feature.settings.NotificationsSettingsScreen
import com.ezfinance.app.ui.feature.settings.PrioritiesSettingsScreen
import com.ezfinance.app.ui.feature.settings.PrivacyPolicyScreen
import com.ezfinance.app.ui.feature.settings.LicencesSettingsScreen
import com.ezfinance.app.ui.common.InfoCircleIcon
import com.ezfinance.app.ui.feature.settings.PermissionsSettingsScreen
import com.ezfinance.app.ui.feature.settings.PrivacySettingsScreen
import com.ezfinance.app.ui.feature.settings.ProfileSettingsScreen
import com.ezfinance.app.ui.feature.settings.ProfileViewModel
import com.ezfinance.app.ui.feature.settings.SecuritySettingsScreen
import com.ezfinance.app.ui.feature.settings.SetupScreen
import com.ezfinance.app.ui.feature.settings.SoundSettingsScreen
import com.ezfinance.app.ui.feature.settings.SettingsViewModel
import com.ezfinance.app.ui.feature.settings.TaxonomyViewModel
import com.ezfinance.app.ui.feature.subscriptions.SubscriptionsScreen
import com.ezfinance.app.ui.feature.subscriptions.SubscriptionsViewModel
import com.ezfinance.app.ui.feature.transactions.TransactionsScreen
import com.ezfinance.app.ui.feature.transactions.TransactionsViewModel
import com.ezfinance.app.data.capture.VoiceParse
import com.ezfinance.app.data.munim.munimSelectedRouteReady
import com.ezfinance.app.ui.common.MicIcon
import com.ezfinance.app.ui.common.ScanIcon
import com.ezfinance.app.ui.common.SelectorTrack
import com.ezfinance.app.ui.feature.groups.GroupExpenseSheet
import com.ezfinance.app.ui.feature.capture.QuickAddIntent
import com.ezfinance.app.ui.feature.capture.QuickAddSheet
import com.ezfinance.app.ui.feature.voice.VoiceMode
import com.ezfinance.app.ui.feature.voice.VoiceSheet
import com.ezfinance.app.ui.widget.WidgetUpdater
import com.ezfinance.app.data.local.LocalDataWiper
import com.ezfinance.app.ui.theme.DockMaterial
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.ThemePreferences
import com.ezfinance.app.ui.theme.parseDensityMode
import com.ezfinance.app.ui.theme.parseDockMaterial
import com.ezfinance.app.ui.theme.parseDockShape
import com.ezfinance.app.ui.theme.parsePuckStyle
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.ezfinance.app.ui.theme.ThemeStore
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.Capsule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private fun signerHosts(): List<String> = BuildConfig.ATTACHMENTS_SIGNER_HOSTS
    .split(',')
    .map { it.trim().lowercase() }
    .filter { it.isNotEmpty() }

/** 48dp touch target with a 40dp visual glass circle (UI_POLISH §2); badge is a small count chip. */
@Composable
private fun GlassCircleButton(
    backdrop: Backdrop,
    contentDescription: String,
    badge: Int = 0,
    testTag: String? = null,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.dp)) {
            GlassSurface(backdrop = backdrop, shape = CircleShape, modifier = Modifier.fillMaxSize()) {
                Pressable(onClick = onClick, onLongPress = onLongPress, modifier = Modifier.fillMaxSize()) { content() }
            }
        }
        AnimatedContent(
            targetState = if (badge > 0) (if (badge > 9) "9+" else badge.toString()) else "",
            transitionSpec = {
                (fadeIn(tween(150)) + scaleIn(initialScale = 0.65f, animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium))) togetherWith
                    (fadeOut(tween(100)) + scaleOut(targetScale = 0.65f))
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 2.dp, y = (-2).dp)
                .size(20.dp),
            label = "header-badge",
        ) { badgeText ->
            if (badgeText.isNotEmpty()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onError,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/** Settings header: glass back + title + Guide & Updates pills on Settings root. */
@Composable
private fun SettingsHeaderRow(
    backdrop: Backdrop,
    title: String,
    isRootSettings: Boolean,
    hasUpdateAvailable: Boolean,
    onBack: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenUpdates: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(60.dp).padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassCircleButton(backdrop = backdrop, contentDescription = "Back", onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight(650),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (isRootSettings) {
            Spacer(Modifier.width(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsHeaderPill(
                    backdrop = backdrop,
                    label = "Guide",
                    icon = InfoCircleIcon,
                    accentDot = false,
                    testTag = "settings_header_guide_pill",
                    onClick = onOpenGuide,
                )
                if (PlatformRuntime.isOnlineAvailable()) {
                    SettingsHeaderPill(
                        backdrop = backdrop,
                        label = "Updates",
                        icon = CloudIcon,
                        accentDot = hasUpdateAvailable,
                        testTag = "settings_header_updates_pill",
                        onClick = onOpenUpdates,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsHeaderPill(
    backdrop: Backdrop,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentDot: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    com.ezfinance.app.ui.common.Pressable(
        onClick = onClick,
        modifier = Modifier.testTag(testTag),
    ) {
        GlassSurface(
            backdrop = backdrop,
            shape = com.kyant.shapes.Capsule(),
        ) {
            Row(
                Modifier
                    .height(36.dp)
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accentStrong,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                if (accentDot) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.accentStrong),
                    )
                }
            }
        }
    }
}

/** One NavHost, one back stack, fixed dock + collapsing header + selector bar. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val current = backStackEntry?.destination?.route ?: Routes.OVERVIEW
    val glassBackdrop = rememberLayerBackdrop()
    val themeContext = LocalContext.current
    val themeStore = remember(themeContext) { ThemeStore(themeContext) }
    val loadedThemePrefs by themeStore.preferences.collectAsState(initial = null)
    // Entitlement provider: safe Free default until the DataStore cache resolves;
    // receipts are account-bound so the signed-in user id is part of the resolution.
    val entitlementSnapshot by EntitlementSystem.snapshot.collectAsState()
    val platformSession by PlatformRuntime.authSession().collectAsState()
    LaunchedEffect(platformSession?.userId) {
        runCatching {
            PlatformRuntime.backendOrNull()?.cloud?.onSessionChanged(
                themeContext.applicationContext,
                platformSession?.userId,
            )
        }
    }
    val effectiveAccess = remember(entitlementSnapshot, platformSession?.userId) {
        EntitlementRules.effective(
            snapshot = entitlementSnapshot,
            nowMs = System.currentTimeMillis(),
            currentUserId = platformSession?.userId ?: entitlementSnapshot.claims?.userId,
        )
    }
    // Render-only fallback: Pro palette/dock prefs are preserved in DataStore but
    // Forest + default dock are used while Free or lapsed.
    val themePrefs = (loadedThemePrefs ?: ThemePreferences()).forAccess(effectiveAccess.isPro)
    var paywallRequest by remember { mutableStateOf<PaywallRequest?>(null) }
    val authLauncher = LocalAuthLauncher.current
    val settingsRepository = remember(themeContext) {
        SettingsRepository(themeContext, themeStore)
    }
    LaunchedEffect(Unit) {
        if (com.ezfinance.app.data.local.OfflineRuntime.isCloudSyncActive()) {
            settingsRepository.syncFromDatabase()
        }
    }
    // PIN lock gate (Settings redesign): locked at cold start when enabled;
    // enabling mid-session counts as unlocked (the user just set it).
    val privacyStore = remember(themeContext) { PrivacyStore(themeContext) }
    val privacyPrefs by privacyStore.preferences.collectAsState(null)
    var unlocked by remember { mutableStateOf(false) }
    var launchChecked by remember { mutableStateOf(false) }
    var previousPinEnabled by remember { mutableStateOf(false) }
    LaunchedEffect(privacyPrefs?.pinEnabled) {
        val enabled = privacyPrefs?.pinEnabled ?: return@LaunchedEffect
        if (!launchChecked) {
            launchChecked = true
            previousPinEnabled = enabled
        } else if (enabled && !previousPinEnabled) {
            unlocked = true
            previousPinEnabled = true
        } else {
            previousPinEnabled = enabled
        }
    }
    var backgroundedAt by remember { mutableStateOf<Long?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val lockTimeoutMinutes = privacyPrefs?.lockTimeoutMinutes ?: 0
    val pinEnabledNow = privacyPrefs?.pinEnabled == true
    DisposableEffect(lifecycleOwner, pinEnabledNow, lockTimeoutMinutes) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> backgroundedAt = System.currentTimeMillis()
                Lifecycle.Event.ON_START -> {
                    val at = backgroundedAt
                    if (at != null && pinEnabledNow) {
                        val elapsed = System.currentTimeMillis() - at
                        if (lockTimeoutMinutes == 0 || elapsed >= lockTimeoutMinutes * 60_000L) {
                            unlocked = false
                        }
                    }
                    backgroundedAt = null
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val isLocked = pinEnabledNow && !unlocked
    // Screenshot blocking (Phase 3, separate feature): FLAG_SECURE only while a
    // lock/PIN screen is visible, and only when the user toggle is on.
    val pinScreenVisible = isLocked || current == Routes.SETTINGS_PRIVACY
    val screenshotBlockOn = privacyPrefs?.screenshotBlockEnabled == true
    LaunchedEffect(pinScreenVisible, screenshotBlockOn) {
        val window = (themeContext as? Activity)?.window ?: return@LaunchedEffect
        if (pinScreenVisible && screenshotBlockOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    var showGearMenu by remember { mutableStateOf(false) }
    var showSidebar by remember { mutableStateOf(false) }
    var showCustomizeHome by remember { mutableStateOf(false) }
    val userEmail = platformSession?.email ?: settingsRepository.currentEmail()
    val dockMaterial = parseDockMaterial(themePrefs.dockMaterial)
    val dockShape = parseDockShape(themePrefs.dockShape)
    val puckStyle = parsePuckStyle(themePrefs.puckStyle)
    var pullProgress by remember { mutableFloatStateOf(0f) }
    val chrome = remember { ScrollChromeState() }
    val reduceMotion = LocalReduceMotion.current
    val colors = LocalAppColors.current
    val density = LocalDensity.current
    val statusTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val hideThresholdPx = remember(density) { with(density) { 24.dp.toPx().toInt() } }

    var scroll by remember { mutableStateOf(ChromeScroll()) }
    LaunchedEffect(current) { scroll = ChromeScroll() }
    LaunchedEffect(current, chrome.listState) {
        val listState = chrome.listState ?: return@LaunchedEffect
        var previousTotal = scrollTotal(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        // Accumulate in a local reducer; only publish when hidden flips so the
        // scaffold doesn't recompose on every scrolled pixel.
        var reducerState = ChromeScroll()
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                val total = scrollTotal(index, offset)
                reducerState = nextChromeScroll(reducerState, previousTotal, total, hideThresholdPx)
                previousTotal = total
                if (scroll.hidden != reducerState.hidden) {
                    scroll = reducerState
                }
            }
    }

    var showMunim by remember { mutableStateOf(false) }
    var showVoice by remember { mutableStateOf(false) }
    var voiceMode by remember { mutableStateOf(VoiceMode.LOCAL) }
    var pendingTxVoice by remember { mutableStateOf<VoiceParse?>(null) }
    var pendingTxDirection by remember { mutableStateOf<String?>(null) }
    var pendingTxCategory by remember { mutableStateOf<String?>(null) }
    var pendingSharedTab by remember { mutableStateOf<com.ezfinance.app.ui.feature.shared.SharedTab?>(null) }
    var pendingPlanTab by remember { mutableStateOf<PlanTab?>(null) }
    var pendingTxEditId by remember { mutableStateOf<String?>(null) }
    var pendingTxTransferAccountId by remember { mutableStateOf<String?>(null) }
    var pendingGroupVoice by remember { mutableStateOf<VoiceParse?>(null) }
    var pendingMunimText by remember { mutableStateOf<String?>(null) }
    var showCapture by remember { mutableStateOf(false) }
    var quickAddIntent by remember { mutableStateOf(QuickAddIntent.NONE) }
    fun openQuickAdd(intent: QuickAddIntent) {
        quickAddIntent = intent
        showCapture = true
    }
    var pendingBill by remember { mutableStateOf<com.ezfinance.app.data.repository.CapturedItem?>(null) }
    val navScope = rememberCoroutineScope()
    fun navigateTo(target: String) {
        var dest = target
        if (dest == Routes.GROUPS) {
            pendingSharedTab = com.ezfinance.app.ui.feature.shared.SharedTab.GROUPS
            dest = Routes.SHARED
        }
        // Plan hub: legacy planning routes open Plan with the matching tab selected.
        planTabForRoute(dest)?.let { tab ->
            pendingPlanTab = tab
            dest = Routes.PLAN
        }
        if (dest == Routes.IMPORT || isSettingsRoute(dest)) {
            navController.navigate(dest)
            return
        }
        if (isFullScreenCaptureRoute(dest)) {
            navController.navigate(dest) { launchSingleTop = true }
            return
        }
        val activeRoute = navController.currentBackStackEntry?.destination?.route ?: current
        val next = singlePathNavigate(activeRoute, dest)
        if (next != activeRoute) {
            if (next == Routes.OVERVIEW) {
                if (!navController.popBackStack(Routes.OVERVIEW, inclusive = false, saveState = true)) {
                    navController.navigate(Routes.OVERVIEW) {
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            } else {
                navController.navigate(next) {
                    launchSingleTop = true
                    restoreState = true
                    popUpTo(Routes.OVERVIEW) { saveState = true }
                }
            }
        }
    }

    fun onHubTap(hub: String) = navigateTo(DockGraph.root(hub))

    LaunchedEffect(themePrefs.palette, themePrefs.mode, themePrefs.amoled) {
        WidgetUpdater.refreshAllAsync(themeContext)
    }
    LaunchedEffect(DeepLinkHolder.pending) {
        val uri = DeepLinkHolder.pending ?: return@LaunchedEffect
        val target = deepLinkTarget(uri)
        DeepLinkHolder.consume()
        when (target) {
            DeepLinkTarget.ADD_TRANSACTION -> {
                navigateTo(Routes.TRANSACTIONS)
                pendingTxVoice = VoiceParse(amountMissing = true)
            }
            DeepLinkTarget.VOICE -> openQuickAdd(QuickAddIntent.VOICE)
            DeepLinkTarget.SCAN -> openQuickAdd(QuickAddIntent.SCAN)
            DeepLinkTarget.MUNIM -> showMunim = true
            DeepLinkTarget.INBOX -> navigateTo(Routes.INBOX)
            DeepLinkTarget.SHARED -> navigateTo(Routes.SHARED)
            DeepLinkTarget.REVIEW -> {
                val itemId = captureReviewItemId(uri)
                navController.navigate(captureReviewRoute(itemId)) { launchSingleTop = true }
            }
            DeepLinkTarget.SUPPORT -> {
                if (PlatformRuntime.isOnlineAvailable()) {
                    val threadId = supportThreadId(uri)
                    if (threadId != null) {
                        navController.navigate(supportThreadRoute(threadId)) { launchSingleTop = true }
                    } else {
                        navController.navigate(Routes.SETTINGS_SUPPORT) { launchSingleTop = true }
                    }
                } else {
                    navigateTo(Routes.SETTINGS_HELP)
                }
            }
            DeepLinkTarget.NOTIFICATIONS -> {
                if (PlatformRuntime.isOnlineAvailable()) {
                    navController.navigate(Routes.NOTIFICATIONS) { launchSingleTop = true }
                } else {
                    navigateTo(Routes.SETTINGS_HELP)
                }
            }
            DeepLinkTarget.HOME -> navigateTo(Routes.OVERVIEW)
            null -> Unit
        }
    }

    fun routeVoiceParse(parse: VoiceParse) {
        when {
            parse.groupId != null -> pendingGroupVoice = parse
            parse.contactName != null -> {
                pendingSharedTab = com.ezfinance.app.ui.feature.shared.SharedTab.LEDGER
                navigateTo(Routes.SHARED)
            }
            else -> {
                navigateTo(Routes.TRANSACTIONS)
                pendingTxVoice = parse
            }
        }
    }

    val isSettings = isSettingsRoute(current)
    val isFullScreenShared = isFullScreenSharedRoute(current) || isFullScreenCaptureRoute(current)
    val hubCurrent = hubRouteFor(current)
    val selectedHub = DockGraph.hubFor(hubCurrent)
    // Fixed header: content top padding never animates on scroll (no up/down push).
    val contentTopPadding = if (isFullScreenShared) 0.dp else statusTopDp + 68.dp
    // Keyboard up: dock + Munim hide behind it.
    val imeVisible = WindowInsets.isImeVisible
    // Navigation v3 scroll behaviour: compact (docs/NAVIGATION-V3.md). One
    // progress value drives bar height, label fade/shift, active pill growth and
    // puck morph at the same pace — critically damped, no bounce.
    val dockCompactTarget = if (scroll.hidden && !imeVisible) 1f else 0f
    val dockCompactProgress by animateFloatAsState(
        targetValue = dockCompactTarget,
        animationSpec = if (reduceMotion) {
            tween(REDUCED_MOTION_DURATION_MS)
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 1700f)
        },
        label = "dock-compact",
    )
    val dockSlideY by animateDpAsState(
        targetValue = if (imeVisible) 96.dp else 0.dp,
        animationSpec = motionSpec(reduceMotion),
        label = "dock-slide-y",
    )
    val chromeAlpha by animateFloatAsState(
        targetValue = if (imeVisible) 0f else 1f,
        animationSpec = motionSpec(reduceMotion),
        label = "chrome-ime-alpha",
    )
    var unreadCount by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var detectedCount by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var historyCount by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var accountsCount by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(current) {
        WidgetUpdater.refreshAllAsync(themeContext)
        unreadCount = 0
        detectedCount = CaptureRepository().detectedCount()
        historyCount = runCatching { ActivityRepository().loadActivity().getOrThrow().rows.size }.getOrDefault(0)
        accountsCount = runCatching { AccountsRepository().load().getOrThrow().accounts.count { it.isActive } }.getOrDefault(0)
    }

    CompositionLocalProvider(
        LocalEntitlement provides entitlementSnapshot,
        LocalEffectiveAccess provides effectiveAccess,
        LocalPaywallLauncher provides { paywallRequest = it },
        LocalProScreenLauncher provides {
            navController.navigate(Routes.SETTINGS_PRO) { launchSingleTop = true }
        },
    ) {
    Box(modifier.fillMaxSize()) {
      Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                renderEffect = if (pullProgress > 0.02f) {
                    val r = 2f + 6f * pullProgress
                    BlurEffect(r, r, TileMode.Decal)
                } else null
            },
      ) {
        // Recorded ground: sibling of every glass surface (dock, puck, header
        // buttons, Munim). Content scrolls under the floating dock; the ground
        // gradient continues behind it with a soft fade (no black band).
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, colors.accentSoft.copy(alpha = 0.10f)),
                    ),
                )
                .layerBackdrop(glassBackdrop),
        ) {
            CompositionLocalProvider(
                LocalScrollChrome provides chrome,
                // Privacy Mode (Phase 3): masked amounts flow through the central
                // formatter; formatting settings/previews use unmasked prefs.
                LocalFormatPreferences provides formatPreferencesOf(themePrefs)
                    .copy(masked = privacyPrefs?.privacyModeEnabled == true),
            ) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.OVERVIEW,
                    modifier = Modifier.padding(top = contentTopPadding),
                    enterTransition = {
                        val enteringSettings = isSettingsRoute(targetState.destination.route.orEmpty())
                        if (enteringSettings && !reduceMotion) {
                            slideInHorizontally(tween(230)) { it } + fadeIn(tween(180))
                        } else {
                            fadeIn(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 180))
                        }
                    },
                    exitTransition = {
                        val enteringSettings = isSettingsRoute(targetState.destination.route.orEmpty())
                        if (enteringSettings && !reduceMotion) {
                            slideOutHorizontally(tween(230)) { -it / 4 } + fadeOut(tween(180))
                        } else {
                            fadeOut(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 150))
                        }
                    },
                    popEnterTransition = {
                        val poppingSettings = isSettingsRoute(initialState.destination.route.orEmpty())
                        if (poppingSettings && !reduceMotion) {
                            slideInHorizontally(tween(230)) { -it / 4 } + fadeIn(tween(180))
                        } else {
                            fadeIn(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 180))
                        }
                    },
                    popExitTransition = {
                        val poppingSettings = isSettingsRoute(initialState.destination.route.orEmpty())
                        if (poppingSettings && !reduceMotion) {
                            slideOutHorizontally(tween(230)) { it } + fadeOut(tween(180))
                        } else {
                            fadeOut(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 150))
                        }
                    },
                ) {
                    composable(Routes.OVERVIEW) {
                        val overviewContext = LocalContext.current
                        val privacyOn = privacyPrefs?.privacyModeEnabled == true
                        OverviewScreen(
                            viewModel = viewModel {
                                OverviewViewModel(OverviewRepository(), cache = OverviewCache(overviewContext))
                            },
                            onNavigate = ::navigateTo,
                            onOpenTransactionsDir = { direction ->
                                pendingTxDirection = direction
                                navigateTo(Routes.TRANSACTIONS)
                            },
                            onOpenTransactionEdit = { txId ->
                                pendingTxEditId = txId
                                navigateTo(Routes.TRANSACTIONS)
                            },
                            sectionOrder = themePrefs.homeSectionsOrder,
                            hiddenSections = themePrefs.hiddenHomeSections,
                            privacyEnabled = privacyOn,
                            onTogglePrivacy = {
                                navScope.launch { privacyStore.setPrivacyModeEnabled(!privacyOn) }
                            },
                            onOpenCustomizeHome = { showCustomizeHome = true },
                            onQuickAdd = { openQuickAdd(QuickAddIntent.NONE) },
                        )
                    }
                    composable(Routes.TRANSACTIONS) {
                        TransactionsScreen(
                            viewModel = viewModel { TransactionsViewModel(TransactionsRepository()) },
                            voicePrefill = pendingTxVoice,
                            onVoiceConsumed = { pendingTxVoice = null },
                            initialDirection = pendingTxDirection,
                            onDirectionConsumed = { pendingTxDirection = null },
                            initialCategory = pendingTxCategory,
                            onCategoryConsumed = { pendingTxCategory = null },
                            initialEditId = pendingTxEditId,
                            onEditConsumed = { pendingTxEditId = null },
                            initialTransferAccountId = pendingTxTransferAccountId,
                            onTransferConsumed = { pendingTxTransferAccountId = null },
                            onNavigate = ::navigateTo,
                            onSpeakAgain = {
                                voiceMode = VoiceMode.LOCAL
                                showVoice = true
                            },
                            onCreateSplit = { parse -> pendingGroupVoice = parse },
                        )
                    }
                    composable(Routes.ACCOUNTS) {
                        AccountsScreen(
                            viewModel = viewModel {
                                AccountsViewModel(
                                    repository = AccountsRepository(),
                                    initialDefaultCurrency = formatPreferencesOf(themePrefs).defaultCurrency,
                                )
                            },
                            onNavigate = ::navigateTo,
                            onTransferWallet = { wallet ->
                                pendingTxTransferAccountId = wallet.id
                                navigateTo(Routes.TRANSACTIONS)
                            },
                        )
                    }
                    composable(Routes.SHARED) {
                        SharedScreen(
                            analyticsContent = { onOpenPeopleTab ->
                                val analyticsContext = LocalContext.current
                                val analyticsSettingsRepo = remember(analyticsContext) {
                                    SettingsRepository(analyticsContext, ThemeStore(analyticsContext))
                                }
                                val analyticsReportsVm = viewModel(key = "shared_analytics_reports") {
                                    ReportsViewModel(
                                        ReportsRepository(),
                                        ExportRepository(),
                                        cache = ReportsCache(analyticsContext),
                                        settingsRepository = analyticsSettingsRepo,
                                    )
                                }
                                val analyticsReportsState by analyticsReportsVm.uiState.collectAsState()
                                InsightsScreen(
                                    onOpenExportImport = { analyticsReportsVm.openExport() },
                                    onOpenGroup = { groupId -> navController.navigate(groupDetailRoute(groupId)) },
                                    onOpenPeopleBreakdown = onOpenPeopleTab,
                                )
                                if (analyticsReportsState.showExport) {
                                    ReportsExportSheet(
                                        viewModel = analyticsReportsVm,
                                        onDismiss = analyticsReportsVm::dismissExport,
                                    )
                                }
                            },
                            onOpenGroup = { groupId -> navController.navigate(groupDetailRoute(groupId)) },
                            onOpenNewGroup = { navController.navigate(Routes.NEW_GROUP) },
                            onOpenAddExpense = { groupId -> navController.navigate(groupAddExpenseRoute(groupId, "")) },
                            onOpenAddFriend = { navController.navigate(Routes.ADD_FRIEND) },
                            onOpenJoinGroup = { navController.navigate(Routes.JOIN_GROUP) },
                            onOpenFriend = { key -> navController.navigate(friendDetailRoute(key)) },
                            onOpenSettle = { groupId, from, to, amount ->
                                navController.navigate(groupSettleRoute(groupId, from, to, amount))
                            },
                            initialTab = pendingSharedTab ?: com.ezfinance.app.ui.feature.shared.SharedTab.LEDGER,
                            requestedTab = pendingSharedTab,
                            onRequestedTabConsumed = { pendingSharedTab = null },
                        )
                    }
                    composable(Routes.INSIGHTS) {
                        val analyticsContext = LocalContext.current
                        val analyticsSettingsRepo = remember(analyticsContext) {
                            SettingsRepository(analyticsContext, ThemeStore(analyticsContext))
                        }
                        AnalyticsScreen(
                            viewModel = viewModel {
                                AnalyticsViewModel(
                                    AnalyticsRepository(),
                                    cache = AnalyticsCache(analyticsContext),
                                    settingsRepository = analyticsSettingsRepo,
                                )
                            },
                            onNavigate = ::navigateTo,
                            onOpenCategory = { categoryId ->
                                pendingTxCategory = categoryId
                                navigateTo(Routes.TRANSACTIONS)
                            },
                            onOpenReports = { navigateTo(Routes.REPORTS) },
                        )
                    }
                    composable(Routes.GROUPS) {
                        LaunchedEffect(Unit) {
                            pendingSharedTab = com.ezfinance.app.ui.feature.shared.SharedTab.GROUPS
                            navController.navigate(Routes.SHARED) {
                                popUpTo(Routes.GROUPS) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                    composable(Routes.NEW_GROUP) {
                        com.ezfinance.app.ui.feature.shared.NewGroupScreen(
                            onBack = { navController.popBackStack() },
                            onGroupCreated = { gid ->
                                navController.navigate(groupDetailRoute(gid)) {
                                    popUpTo(Routes.NEW_GROUP) { inclusive = true }
                                }
                            },
                        )
                    }
                    composable(Routes.EDIT_GROUP) { entry ->
                        val groupId = entry.arguments?.getString("groupId").orEmpty()
                        com.ezfinance.app.ui.feature.shared.NewGroupScreen(
                            editGroupId = groupId,
                            onBack = { navController.popBackStack() },
                            onGroupCreated = {
                                val popped = navController.popBackStack(Routes.SHARED, inclusive = false)
                                if (!popped) {
                                    navController.navigate(Routes.SHARED) {
                                        popUpTo(navController.graph.startDestinationId) { inclusive = false }
                                        launchSingleTop = true
                                    }
                                }
                            },
                        )
                    }
                    composable(Routes.ADD_FRIEND) {
                        com.ezfinance.app.ui.feature.shared.AddFriendScreen(
                            onBack = { navController.popBackStack() },
                            onAdded = { contactId ->
                                navController.navigate(friendDetailRoute("c-$contactId")) {
                                    popUpTo(Routes.ADD_FRIEND) { inclusive = true }
                                }
                            },
                        )
                    }
                    composable(Routes.JOIN_GROUP) {
                        com.ezfinance.app.ui.feature.shared.JoinGroupScreen(
                            onBack = { navController.popBackStack() },
                            onJoined = { gid, _ ->
                                if (gid.isNotBlank()) {
                                    val policy = com.ezfinance.app.data.sync.LocalSyncStore.profile(gid)?.oldRecordsPolicy
                                    val dest = if (policy == "own") claimNameRoute(gid) else groupDetailRoute(gid)
                                    navController.navigate(dest) {
                                        popUpTo(Routes.JOIN_GROUP) { inclusive = true }
                                    }
                                } else {
                                    navController.popBackStack()
                                }
                            },
                        )
                    }
                    composable(Routes.FRIEND_DETAIL) { entry ->
                        val dec = { s: String? -> runCatching { java.net.URLDecoder.decode(s.orEmpty(), "UTF-8") }.getOrDefault(s.orEmpty()) }
                        val contactKey = dec(entry.arguments?.getString("contactKey"))
                        com.ezfinance.app.ui.feature.shared.FriendDetailScreen(
                            contactKey = contactKey,
                            onBack = { navController.popBackStack() },
                            onOpenGroup = { gid -> navController.navigate(groupDetailRoute(gid)) },
                            onOpenSettle = { gid, from, to, amount ->
                                navController.navigate(groupSettleRoute(gid, from, to, amount))
                            },
                            onOpenDirectEntry = { ck, iGave ->
                                navController.navigate(friendDirectEntryRoute(ck, iGave = iGave))
                            },
                            onOpenDirectDetail = { ck, gid, eid ->
                                navController.navigate(friendDirectDetailRoute(ck, gid, eid))
                            },
                            onOpenGroupExpenseDetail = { gid, eid ->
                                navController.navigate(groupExpenseDetailRoute(gid, eid))
                            },
                            onOpenPaymentDetail = { gid, sid ->
                                navController.navigate(groupPaymentDetailRoute(gid, sid))
                            },
                            onOpenJoinGroup = { navController.navigate(Routes.JOIN_GROUP) },
                            onOpenOtherFriend = { otherKey -> navController.navigate(friendDetailRoute(otherKey)) },
                        )
                    }
                    composable(Routes.FRIEND_DIRECT_ENTRY) { entry ->
                        val dec = { s: String? -> runCatching { java.net.URLDecoder.decode(s.orEmpty(), "UTF-8") }.getOrDefault(s.orEmpty()) }
                        val contactKey = dec(entry.arguments?.getString("contactKey"))
                        val groupId = dec(entry.arguments?.getString("groupId"))
                        val expenseId = dec(entry.arguments?.getString("expenseId"))
                        val iGave = entry.arguments?.getString("iGave")?.toBooleanStrictOrNull() ?: true
                        com.ezfinance.app.ui.feature.shared.FriendDirectEntryScreen(
                            contactKey = contactKey,
                            existingGroupId = groupId,
                            existingExpenseId = expenseId,
                            initialIGave = iGave,
                            onBack = { navController.popBackStack() },
                            onSaved = { _, _ -> navController.popBackStack() },
                        )
                    }
                    composable(Routes.FRIEND_DIRECT_DETAIL) { entry ->
                        val dec = { s: String? -> runCatching { java.net.URLDecoder.decode(s.orEmpty(), "UTF-8") }.getOrDefault(s.orEmpty()) }
                        val contactKey = dec(entry.arguments?.getString("contactKey"))
                        val groupId = dec(entry.arguments?.getString("groupId"))
                        val expenseId = dec(entry.arguments?.getString("expenseId"))
                        com.ezfinance.app.ui.feature.shared.FriendDirectDetailScreen(
                            contactKey = contactKey,
                            groupId = groupId,
                            expenseId = expenseId,
                            onBack = { navController.popBackStack() },
                            onEditEntry = {
                                navController.navigate(
                                    friendDirectEntryRoute(
                                        contactKey = contactKey,
                                        groupId = groupId,
                                        expenseId = expenseId,
                                    ),
                                )
                            },
                        )
                    }
                    composable(Routes.GROUP_DETAIL) { entry ->
                        val groupId = entry.arguments?.getString("groupId").orEmpty()
                        GroupDetailScreen(
                            groupId = groupId,
                            viewModel = viewModel {
                                GroupDetailViewModel(GroupsRepository(), ActivityRepository(), ContactsRepository())
                            },
                            onBack = { navController.popBackStack() },
                            onOpenSettle = { fromKey, toKey, amount ->
                                navController.navigate(groupSettleRoute(groupId, fromKey, toKey, amount))
                            },
                            onOpenInvite = {
                                navController.navigate(groupInviteRoute(groupId))
                            },
                            onOpenExpenseDetail = { expenseId ->
                                navController.navigate(groupExpenseDetailRoute(groupId, expenseId))
                            },
                            onOpenPaymentDetail = { settlementId ->
                                navController.navigate(groupPaymentDetailRoute(groupId, settlementId))
                            },
                            onOpenAddExpense = { expenseId ->
                                navController.navigate(groupAddExpenseRoute(groupId, expenseId))
                            },
                            onOpenEditGroup = {
                                navController.navigate(editGroupRoute(groupId))
                            },
                            onOpenClaimName = {
                                navController.navigate(claimNameRoute(groupId))
                            },
                            onOpenCsvImport = {
                                navController.navigate(groupCsvImportRoute(groupId))
                            },
                            onOpenFriendProfile = { contactId ->
                                navController.navigate(friendDetailRoute(contactId))
                            },
                        )
                    }
                    composable(Routes.CLAIM_NAME) { entry ->
                        val groupId = entry.arguments?.getString("groupId").orEmpty()
                        com.ezfinance.app.ui.feature.groups.ClaimNameScreen(
                            groupId = groupId,
                            onBack = { navController.popBackStack() },
                            onDone = {
                                navController.popBackStack(Routes.CLAIM_NAME, inclusive = true)
                                navController.popBackStack(Routes.GROUP_DETAIL, inclusive = true)
                                navController.navigate(groupDetailRoute(groupId)) {
                                    launchSingleTop = true
                                }
                            },
                        )
                    }
                    composable(Routes.GROUP_CSV_IMPORT) { entry ->
                        val groupId = entry.arguments?.getString("groupId").orEmpty()
                        com.ezfinance.app.ui.feature.groups.GroupCsvImportScreen(
                            groupId = groupId,
                            onBack = { navController.popBackStack() },
                            onImported = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.GROUP_EXPENSE_DETAIL) { entry ->
                        val groupId = entry.arguments?.getString("groupId").orEmpty()
                        val expenseId = entry.arguments?.getString("expenseId").orEmpty()
                        com.ezfinance.app.ui.feature.groups.GroupExpenseDetailScreen(
                            groupId = groupId,
                            expenseId = expenseId,
                            onBack = { navController.popBackStack() },
                            onEditExpense = {
                                navController.navigate(groupAddExpenseRoute(groupId, expenseId))
                            },
                        )
                    }
                    composable(Routes.GROUP_PAYMENT_DETAIL) { entry ->
                        val groupId = entry.arguments?.getString("groupId").orEmpty()
                        val settlementId = entry.arguments?.getString("settlementId").orEmpty()
                        com.ezfinance.app.ui.feature.groups.GroupPaymentDetailScreen(
                            groupId = groupId,
                            settlementId = settlementId,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.GROUP_ADD_EXPENSE) { entry ->
                        val groupId = entry.arguments?.getString("groupId").orEmpty()
                        val dec = { s: String? -> runCatching { java.net.URLDecoder.decode(s.orEmpty(), "UTF-8") }.getOrDefault(s.orEmpty()) }
                        val expenseId = dec(entry.arguments?.getString("expenseId"))
                        com.ezfinance.app.ui.feature.groups.GroupAddExpenseScreen(
                            groupId = groupId,
                            existingExpenseId = expenseId,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.GROUP_INVITE) { entry ->
                        val groupId = entry.arguments?.getString("groupId").orEmpty()
                        com.ezfinance.app.ui.feature.groups.GroupInviteScreen(
                            groupId = groupId,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.GROUP_SETTLE) { entry ->
                        val groupId = entry.arguments?.getString("groupId").orEmpty()
                        val dec = { s: String? -> runCatching { java.net.URLDecoder.decode(s.orEmpty(), "UTF-8") }.getOrDefault(s.orEmpty()) }
                        com.ezfinance.app.ui.feature.groups.GroupSettleScreen(
                            groupId = groupId,
                            initialFrom = dec(entry.arguments?.getString("from")),
                            initialTo = dec(entry.arguments?.getString("to")),
                            initialAmount = dec(entry.arguments?.getString("amount")),
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.INBOX) {
                        InboxScreen(
                            onOpenCaptureScan = { openQuickAdd(QuickAddIntent.SCAN) },
                            onOpenSmsScan = {
                                navController.navigate(Routes.CAPTURE_SCAN) { launchSingleTop = true }
                            },
                            onOpenReview = {
                                navController.navigate(captureReviewRoute()) { launchSingleTop = true }
                            },
                            onOpenAutoCaptureSetup = {
                                navController.navigate(Routes.SETTINGS_AUTOCAPTURE) { launchSingleTop = true }
                            },
                            onSaveAsBill = { item ->
                                navigateTo(Routes.BILLS)
                                pendingBill = item
                            },
                            onOpenRoute = ::navigateTo,
                        )
                    }
                    composable(Routes.CAPTURE_SCAN) {
                        com.ezfinance.app.ui.feature.inbox.CaptureScanScreen(
                            onBack = { navController.popBackStack() },
                            onOpenReview = {
                                navController.navigate(captureReviewRoute()) { launchSingleTop = true }
                            },
                            onOpenSetup = {
                                navController.navigate(Routes.SETTINGS_AUTOCAPTURE) { launchSingleTop = true }
                            },
                        )
                    }
                    composable(
                        route = Routes.CAPTURE_REVIEW,
                        arguments = listOf(navArgument("itemId") {
                            type = NavType.StringType
                            defaultValue = "start"
                        }),
                    ) { entry ->
                        val raw = entry.arguments?.getString("itemId").orEmpty()
                        val decoded = runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
                        com.ezfinance.app.ui.feature.inbox.CaptureReviewScreen(
                            startItemId = decoded.takeIf { it.isNotBlank() && it != "start" },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.HISTORY) { HistoryScreen() }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            viewModel { SettingsViewModel(settingsRepository) },
                            onOpenSection = { route ->
                                navController.navigate(route) { launchSingleTop = true }
                            },
                        )
                    }
                    composable(Routes.SETTINGS_ACCOUNT) {
                        val paidCloud = PlatformRuntime.backendOrNull()?.ui?.cloudSyncScreen
                        if (paidCloud != null) paidCloud() else ProSettingsScreen()
                    }
                    composable(Routes.SETTINGS_PRO) {
                        ProSettingsScreen(
                            onOpenCloudSync = { authLauncher(AuthScreen.SIGN_IN) },
                        )
                    }
                    composable(Routes.SETTINGS_PROFILE) {
                        ProfileSettingsScreen(
                            viewModel {
                                ProfileViewModel(
                                    ProfileRepository(),
                                    themeStore = themeStore,
                                    appContext = themeContext.applicationContext,
                                    emailProvider = { settingsRepository.currentEmail().orEmpty() },
                                    signerConfigured = PlatformRuntime.backendOrNull()?.cloud?.signerBridge() != null,
                                )
                            },
                        )
                    }
                    composable(Routes.SETTINGS_APPEARANCE) {
                        AppearanceSettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.SETTINGS_FORMATTING) {
                        FormattingSettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.SETTINGS_SETUP) {
                        SetupScreen()
                    }
                    composable(Routes.SETTINGS_SOUND) {
                        SoundSettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.SETTINGS_IMPORT) {
                        ImportScreen(
                            viewModel = viewModel { ImportViewModel(TransactionsRepository(), LedgerRepository()) },
                            onViewTransactions = { navigateTo(Routes.TRANSACTIONS) },
                        )
                    }
                    composable(Routes.SETTINGS_EXPORT_BACKUP) {
                        var showLegacyExport by remember { mutableStateOf(false) }
                        var showLegacySelfHosted by remember { mutableStateOf(false) }
                        androidx.activity.compose.BackHandler(enabled = showLegacyExport || showLegacySelfHosted) {
                            showLegacyExport = false
                            showLegacySelfHosted = false
                        }
                        val paidUi = PlatformRuntime.backendOrNull()?.ui
                        val backupScreen = paidUi?.backupAndSyncScreen
                        when {
                            showLegacySelfHosted -> paidUi?.cloudSyncScreen?.invoke()
                            showLegacyExport -> ExportBackupScreen(
                                onOpenImport = { navController.navigate(Routes.SETTINGS_IMPORT) },
                                onWipedAllData = {
                                    navController.popBackStack(Routes.OVERVIEW, inclusive = false)
                                },
                            )
                            backupScreen != null -> backupScreen(
                                { showLegacyExport = true },
                                { showLegacySelfHosted = true },
                                { navController.navigate(Routes.SETTINGS_ACCOUNT) { launchSingleTop = true } },
                                Modifier,
                            )
                            else -> ExportBackupScreen(
                                onOpenImport = { navController.navigate(Routes.SETTINGS_IMPORT) },
                                onWipedAllData = {
                                    navController.popBackStack(Routes.OVERVIEW, inclusive = false)
                                },
                            )
                        }
                    }
                    composable(Routes.SETTINGS_PRIVACY) {
                        PrivacySettingsScreen()
                    }
                    composable(Routes.SETTINGS_PERMISSIONS) {
                        PermissionsSettingsScreen()
                    }
                    composable(Routes.SETTINGS_HELP) {
                        val paidUi = PlatformRuntime.backendOrNull()?.ui
                        HelpCentreScreen(
                            onOpenSupportCentre = {
                                if (paidUi?.supportCenterScreen != null) {
                                    navController.navigate(Routes.SETTINGS_SUPPORT) { launchSingleTop = true }
                                }
                            },
                        )
                    }
                    composable(Routes.SETTINGS_REQUEST) {
                        val supportCenter = PlatformRuntime.backendOrNull()?.ui?.supportCenterScreen
                        if (supportCenter != null) {
                            supportCenter(
                                { threadId ->
                                    navController.navigate(supportThreadRoute(threadId)) { launchSingleTop = true }
                                },
                                { authLauncher(AuthScreen.SIGN_IN) },
                                true,
                                "bug",
                                Modifier,
                            )
                        } else {
                            HelpCentreScreen()
                        }
                    }
                    composable(Routes.SETTINGS_SUPPORT) {
                        val supportCenter = PlatformRuntime.backendOrNull()?.ui?.supportCenterScreen
                        if (supportCenter != null) {
                            supportCenter(
                                { threadId ->
                                    navController.navigate(supportThreadRoute(threadId)) { launchSingleTop = true }
                                },
                                { authLauncher(AuthScreen.SIGN_IN) },
                                false,
                                "question",
                                Modifier,
                            )
                        } else {
                            HelpCentreScreen()
                        }
                    }
                    composable(
                        route = Routes.SETTINGS_SUPPORT_THREAD,
                        arguments = listOf(navArgument("threadId") { type = NavType.StringType }),
                    ) { entry ->
                        val supportThread = PlatformRuntime.backendOrNull()?.ui?.supportThreadScreen
                        if (supportThread != null) {
                            val raw = entry.arguments?.getString("threadId").orEmpty()
                            val threadId = runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
                            supportThread(
                                threadId,
                                { authLauncher(AuthScreen.SIGN_IN) },
                                Modifier,
                            )
                        } else {
                            HelpCentreScreen()
                        }
                    }
                    composable(Routes.NOTIFICATIONS) {
                        val notifications = PlatformRuntime.backendOrNull()?.ui?.notificationsScreen
                        if (notifications != null) {
                            notifications(
                                { threadId ->
                                    navController.navigate(supportThreadRoute(threadId)) { launchSingleTop = true }
                                },
                                { navigateTo(Routes.OVERVIEW) },
                                { navigateTo(Routes.INBOX) },
                                { authLauncher(AuthScreen.SIGN_IN) },
                                Modifier,
                            )
                        } else {
                            HelpCentreScreen()
                        }
                    }
                    composable(Routes.SETTINGS_UPDATES) {
                        val updates = PlatformRuntime.backendOrNull()?.ui?.updatesScreen
                        if (updates != null) {
                            updates(Modifier)
                        } else {
                            HelpCentreScreen()
                        }
                    }
                    composable(Routes.SETTINGS_ABOUT) {
                        AboutScreen(
                            onOpenPolicy = { navController.navigate(Routes.SETTINGS_POLICY) },
                            onOpenLicences = { navController.navigate(Routes.SETTINGS_LICENCES) },
                        )
                    }
                    composable(Routes.SETTINGS_GUIDE) {
                        GuideSettingsScreen()
                    }
                    composable(Routes.SETTINGS_POLICY) {
                        PrivacyPolicyScreen()
                    }
                    composable(Routes.SETTINGS_LICENCES) {
                        LicencesSettingsScreen()
                    }
                    composable(Routes.SETTINGS_DOCK) {
                        DockSettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.SETTINGS_CLOUD_SYNC) {
                        var showLegacyExport by remember { mutableStateOf(false) }
                        var showLegacySelfHosted by remember { mutableStateOf(false) }
                        androidx.activity.compose.BackHandler(enabled = showLegacyExport || showLegacySelfHosted) {
                            showLegacyExport = false
                            showLegacySelfHosted = false
                        }
                        val paidUi = PlatformRuntime.backendOrNull()?.ui
                        val backupScreen = paidUi?.backupAndSyncScreen
                        when {
                            showLegacySelfHosted -> paidUi?.cloudSyncScreen?.invoke()
                            showLegacyExport -> ExportBackupScreen(
                                onOpenImport = { navController.navigate(Routes.SETTINGS_IMPORT) },
                                onWipedAllData = {
                                    navController.popBackStack(Routes.OVERVIEW, inclusive = false)
                                },
                            )
                            backupScreen != null -> backupScreen(
                                { showLegacyExport = true },
                                { showLegacySelfHosted = true },
                                { navController.navigate(Routes.SETTINGS_ACCOUNT) { launchSingleTop = true } },
                                Modifier,
                            )
                            else -> ExportBackupScreen(
                                onOpenImport = { navController.navigate(Routes.SETTINGS_IMPORT) },
                                onWipedAllData = {
                                    navController.popBackStack(Routes.OVERVIEW, inclusive = false)
                                },
                            )
                        }
                    }
                    composable(Routes.SETTINGS_CATEGORIES) {
                        CategoriesSettingsScreen(viewModel { TaxonomyViewModel() })
                    }
                    composable(Routes.SETTINGS_PRIORITIES) {
                        PrioritiesSettingsScreen(viewModel { TaxonomyViewModel() })
                    }
                    composable(Routes.SETTINGS_EXCHANGE) {
                        ExchangeSettingsScreen(
                            viewModel {
                                ExchangeViewModel(
                                    defaultCurrencyProvider = { formatPreferencesOf(themePrefs).defaultCurrency },
                                )
                            },
                        )
                    }
                    composable(Routes.SETTINGS_NOTIFICATIONS) {
                        NotificationsSettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.SETTINGS_AUTOCAPTURE) {
                        AutoCaptureSettingsScreen(
                            onOpenCaptureRules = {
                                navController.navigate(Routes.SETTINGS_CAPTURE_RULES) { launchSingleTop = true }
                            },
                        )
                    }
                    composable(Routes.SETTINGS_CAPTURE_RULES) {
                        CaptureRulesScreen()
                    }
                    composable(Routes.SETTINGS_MUNIM) {
                        MunimSettingsScreen(
                            viewModel = viewModel { SettingsViewModel(settingsRepository) },
                            onOpenMunimSheet = { showMunim = true },
                            onOpenMunimWithPrompt = { text ->
                                pendingMunimText = text
                                showMunim = true
                            },
                            onTestVoiceToMunim = {
                                navScope.launch {
                                    val canChat = runCatching { munimSelectedRouteReady(themeContext) }.getOrDefault(false)
                                    voiceMode = if (canChat && themePrefs.munimEnabled) VoiceMode.TO_MUNIM else VoiceMode.LOCAL
                                    showVoice = true
                                }
                            },
                        )
                    }
                    composable(Routes.SETTINGS_SECURITY) {
                        SecuritySettingsScreen(viewModel { SettingsViewModel(settingsRepository) })
                    }
                    composable(Routes.PLAN) {
                        val defaultCurr = formatPreferencesOf(themePrefs).defaultCurrency
                        PlanScreen(
                            requestedTab = pendingPlanTab,
                            onRequestedTabConsumed = { pendingPlanTab = null },
                            budgetsContent = {
                                val vm = viewModel {
                                    BudgetViewModel(
                                        repository = BudgetRepository(),
                                        initialDefaultCurrency = defaultCurr,
                                    )
                                }
                                LaunchedEffect(defaultCurr) { vm.setDefaultCurrency(defaultCurr) }
                                BudgetScreen(vm)
                            },
                            goalsContent = {
                                val vm = viewModel {
                                    GoalsViewModel(
                                        repository = GoalsRepository(),
                                        initialDefaultCurrency = defaultCurr,
                                    )
                                }
                                LaunchedEffect(defaultCurr) { vm.setDefaultCurrency(defaultCurr) }
                                GoalsScreen(vm)
                            },
                            billsContent = {
                                BillsScreen(
                                    pendingBill = pendingBill,
                                    onPendingBillConsumed = { pendingBill = null },
                                    viewModel = viewModel {
                                        BillsViewModel(
                                            BillsRepository(
                                                signer = (PlatformRuntime.backendOrNull()?.cloud?.signerBridge() ?: HttpSignerBridge(BuildConfig.ATTACHMENTS_SIGNER_URL, signerHosts())),
                                            ),
                                            ContactsRepository(
                                                signer = (PlatformRuntime.backendOrNull()?.cloud?.signerBridge() ?: HttpSignerBridge(BuildConfig.ATTACHMENTS_SIGNER_URL, signerHosts())),
                                            ),
                                        )
                                    },
                                )
                            },
                            subscriptionsContent = {
                                SubscriptionsScreen(
                                    viewModel = viewModel {
                                        SubscriptionsViewModel(
                                            repository = SubscriptionsRepository(),
                                            initialDefaultCurrency = defaultCurr,
                                        )
                                    },
                                )
                            },
                        )
                    }
                    composable(Routes.BUDGET) {
                        val defaultCurr = formatPreferencesOf(themePrefs).defaultCurrency
                        val vm = viewModel {
                            BudgetViewModel(
                                repository = BudgetRepository(),
                                initialDefaultCurrency = defaultCurr,
                            )
                        }
                        LaunchedEffect(defaultCurr) { vm.setDefaultCurrency(defaultCurr) }
                        BudgetScreen(vm)
                    }
                    composable(Routes.GOALS) {
                        val defaultCurr = formatPreferencesOf(themePrefs).defaultCurrency
                        val vm = viewModel {
                            GoalsViewModel(
                                repository = GoalsRepository(),
                                initialDefaultCurrency = defaultCurr,
                            )
                        }
                        LaunchedEffect(defaultCurr) { vm.setDefaultCurrency(defaultCurr) }
                        GoalsScreen(vm)
                    }
                    composable(Routes.REPORTS) {
                        val reportsContext = LocalContext.current
                        ReportsScreen(
                            viewModel = viewModel {
                                ReportsViewModel(
                                    ReportsRepository(),
                                    ExportRepository(),
                                    cache = ReportsCache(reportsContext),
                                    settingsRepository = settingsRepository,
                                )
                            },
                            onNavigate = ::navigateTo,
                            onOpenTransaction = { txId ->
                                pendingTxEditId = txId
                                navigateTo(Routes.TRANSACTIONS)
                            },
                            onOpenGroup = { groupId -> navController.navigate(groupDetailRoute(groupId)) },
                        )
                    }
                    composable(Routes.IMPORT) {
                        ImportScreen(
                            viewModel = viewModel { ImportViewModel(TransactionsRepository(), LedgerRepository()) },
                            onViewTransactions = { navigateTo(Routes.TRANSACTIONS) },
                        )
                    }
                    composable(Routes.BILLS) {
                        BillsScreen(
                            pendingBill = pendingBill,
                            onPendingBillConsumed = { pendingBill = null },
                            viewModel = viewModel {
                                BillsViewModel(
                                    BillsRepository(
                                        signer = (PlatformRuntime.backendOrNull()?.cloud?.signerBridge() ?: HttpSignerBridge(BuildConfig.ATTACHMENTS_SIGNER_URL, signerHosts())),
                                    ),
                                    ContactsRepository(
                                        signer = (PlatformRuntime.backendOrNull()?.cloud?.signerBridge() ?: HttpSignerBridge(BuildConfig.ATTACHMENTS_SIGNER_URL, signerHosts())),
                                    ),
                                )
                            },
                        )
                    }
                    composable(Routes.SUBSCRIPTIONS) {
                        val defaultCurr = formatPreferencesOf(themePrefs).defaultCurrency
                        SubscriptionsScreen(
                            viewModel = viewModel {
                                SubscriptionsViewModel(
                                    repository = SubscriptionsRepository(),
                                    initialDefaultCurrency = defaultCurr,
                                )
                            },
                        )
                    }
                }
            }
        }

        // Top Navigation Bar (DESIGN-RULES v2):
        // Floating top-left Liquid Glass Sidebar menu button + sentence-case title +
        // top-right Inbox/Bell & Settings gear circular Liquid Glass buttons.
        // Zero top hub selector bar.
        if (!isFullScreenShared) {
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            if (isSettings) {
                SettingsHeaderRow(
                    backdrop = glassBackdrop,
                    title = Routes.label(current),
                    isRootSettings = current == Routes.SETTINGS,
                    hasUpdateAvailable = PlatformRuntime.backendOrNull()?.ui?.hasUpdateAvailable() == true,
                    onBack = { if (!navController.popBackStack()) navigateTo(Routes.OVERVIEW) },
                    onOpenGuide = { navController.navigate(Routes.SETTINGS_GUIDE) { launchSingleTop = true } },
                    onOpenUpdates = { navController.navigate(Routes.SETTINGS_UPDATES) { launchSingleTop = true } },
                )
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                            GlassCircleButton(
                                backdrop = glassBackdrop,
                                contentDescription = "Open navigation menu",
                                testTag = "sidebar_menu_button",
                                onClick = { showSidebar = true },
                            ) {
                                Icon(
                                    Icons.Filled.Menu,
                                    contentDescription = "Open navigation menu",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (current.startsWith("group_detail/")) "Group" else Routes.label(current),
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 18.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { heading() },
                            )
                            GlassCircleButton(
                                backdrop = glassBackdrop,
                                contentDescription = "Inbox & notifications",
                                badge = detectedCount + unreadCount,
                                testTag = "header_inbox_button",
                                onClick = { navigateTo(Routes.INBOX) },
                            ) {
                                Icon(
                                    Icons.Filled.Notifications,
                                    contentDescription = "Inbox & notifications",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            GlassCircleButton(
                                backdrop = glassBackdrop,
                                contentDescription = "Settings",
                                testTag = "header_settings_button",
                                onClick = { navigateTo(Routes.SETTINGS) },
                                onLongPress = { showGearMenu = true },
                            ) {
                                Icon(
                                    Icons.Filled.Settings,
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                }
            }
        }
        }

        // Bottom dock (Navigation v3): 5 destinations + separate right-side compact `+`.
        // The previous FixedDock remains available behind USE_LEGACY_DOCK.
        if (!isSettings && !isFullScreenShared) {
            Box(
                Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .offset(y = dockSlideY),
                ) {
                    if (USE_LEGACY_DOCK) {
                        FixedDock(
                            backdrop = glassBackdrop,
                            selectedHub = if (selectedHub == null) null else legacyHubFor(selectedHub),
                            onHubTap = { legacyHub -> navigateTo(legacyHubRoot(legacyHub)) },
                            material = dockMaterial,
                            shape = dockShape,
                            puckStyle = puckStyle,
                            dockBorderEnabled = themePrefs.dockBorderEnabled,
                            dockBorderWidthDp = themePrefs.dockBorderWidthDp,
                            dockBorderOpacityPct = themePrefs.dockBorderOpacityPct,
                            puckBorderEnabled = themePrefs.puckBorderEnabled,
                            puckBorderWidthDp = themePrefs.puckBorderWidthDp,
                            puckBorderOpacityPct = themePrefs.puckBorderOpacityPct,
                            modifier = Modifier.fillMaxWidth(),
                            onCenterPlusClick = { openQuickAdd(QuickAddIntent.NONE) },
                            collapseFraction = dockCompactProgress,
                            onCollapsedPlusClick = { openQuickAdd(QuickAddIntent.NONE) },
                        )
                    } else {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CompactDock(
                                backdrop = glassBackdrop,
                                selectedHub = selectedHub,
                                onHubTap = ::onHubTap,
                                material = dockMaterial,
                                shape = dockShape,
                                puckStyle = puckStyle,
                                dockBorderEnabled = themePrefs.dockBorderEnabled,
                                dockBorderWidthDp = themePrefs.dockBorderWidthDp,
                                dockBorderOpacityPct = themePrefs.dockBorderOpacityPct,
                                puckBorderEnabled = themePrefs.puckBorderEnabled,
                                puckBorderWidthDp = themePrefs.puckBorderWidthDp,
                                puckBorderOpacityPct = themePrefs.puckBorderOpacityPct,
                                compactProgress = dockCompactProgress,
                                modifier = Modifier.weight(1f),
                            )
                            DockPlusButton(
                                backdrop = glassBackdrop,
                                onClick = { openQuickAdd(QuickAddIntent.NONE) },
                            )
                        }
                    }
                }
            }
        }


      } // end blurred content wrapper

        // Gear long-press quick menu (Settings redesign): scrim + liquid popup
        // anchored to the gear corner, spring-expanding from that origin.
        if (showGearMenu && !isLocked) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.15f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        showGearMenu = false
                    },
            )
        }
        BackHandler(enabled = showGearMenu && !isLocked) { showGearMenu = false }
        AnimatedVisibility(
            visible = showGearMenu && !isLocked,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = statusTopDp + 66.dp, end = 10.dp),
            enter = if (reduceMotion) {
                fadeIn(tween(120))
            } else {
                fadeIn(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)) +
                    scaleIn(
                        initialScale = 0.88f,
                        transformOrigin = TransformOrigin(1f, 0f),
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    )
            },
            exit = if (reduceMotion) {
                fadeOut(tween(100))
            } else {
                fadeOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)) +
                    scaleOut(
                        targetScale = 0.92f,
                        transformOrigin = TransformOrigin(1f, 0f),
                        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                    )
            },
        ) {
            GearMenu(
                backdrop = glassBackdrop,
                theme = themePrefs,
                systemDark = androidx.compose.foundation.isSystemInDarkTheme(),
                privacyEnabled = privacyPrefs?.privacyModeEnabled == true,
                densityMode = parseDensityMode(themePrefs.densityMode),
                minimalMode = themePrefs.minimalMode,
                pinEnabled = pinEnabledNow,
                onPalette = { palette ->
                    if (palette != com.ezfinance.app.ui.theme.Palette.FOREST && !effectiveAccess.isPro) {
                        paywallRequest = com.ezfinance.app.ui.feature.pro.paywallFor(
                            com.ezfinance.app.domain.tier.Feature.PREMIUM_THEME,
                        )
                    } else {
                        navScope.launch { settingsRepository.setPalette(palette) }
                    }
                },
                onMode = { navScope.launch { settingsRepository.setMode(it) } },
                onAmoled = { navScope.launch { settingsRepository.setAmoled(it) } },
                onDockMaterial = { material ->
                    navScope.launch { settingsRepository.setDockMaterial(material) }
                },
                onTogglePrivacy = { enabled -> navScope.launch { privacyStore.setPrivacyModeEnabled(enabled) } },
                onSelectDensity = { mode -> navScope.launch { themeStore.setDensityMode(mode) } },
                onToggleMinimal = { enabled -> navScope.launch { themeStore.setMinimalMode(enabled) } },
                onLockNow = {
                    showGearMenu = false
                    if (pinEnabledNow) unlocked = false
                },
                onOpenPrivacy = {
                    showGearMenu = false
                    navigateTo(Routes.SETTINGS_PRIVACY)
                },
                onToggleMunim = { navScope.launch { settingsRepository.setMunimEnabled(it) } },
                onOpenMunimSettings = {
                    showGearMenu = false
                    navigateTo(Routes.SETTINGS_MUNIM)
                },
                onSignOut = {
                    showGearMenu = false
                    navScope.launch { settingsRepository.signOut() }
                },
                signedIn = platformSession != null,
                onSignIn = {
                    showGearMenu = false
                    if (PlatformRuntime.isOnlineAvailable()) {
                        authLauncher(AuthScreen.SIGN_IN)
                    } else {
                        navController.navigate(Routes.SETTINGS_PRO) { launchSingleTop = true }
                    }
                },
                onDismiss = { showGearMenu = false },
            )
        }

        if ((!isSettings || current == Routes.SETTINGS_MUNIM) && !isLocked) {
            MunimEdgeLayer(
                thicknessDp = themePrefs.munimEdgeThicknessDp,
                heightDp = themePrefs.munimEdgeHeightDp,
                leftEnabled = themePrefs.munimEdgeLeftEnabled,
                rightEnabled = themePrefs.munimEdgeRightEnabled,
                edgeOpacityPct = themePrefs.munimEdgeOpacityPct,
                edgeColorPreset = com.ezfinance.app.ui.theme.parseMunimEdgeColor(themePrefs.munimEdgeColor),
                syncVertical = themePrefs.munimEdgeSyncVertical,
                leftYFraction = themePrefs.munimEdgeLeftYFraction,
                rightYFraction = themePrefs.munimEdgeRightYFraction,
                faded = if (current == Routes.SETTINGS_MUNIM) false else scroll.hidden,
                imeVisible = imeVisible,
                onProgress = { pullProgress = it },
                onActivate = { showMunim = true },
            )
        }

        // Full-height Frosted Glass Left Sidebar drawer (sits above Munim edge strips)
        if (!isLocked) {
            val localStats by com.ezfinance.app.data.local.OfflineRuntime.stats.collectAsState()
            LeftSidebar(
                visible = showSidebar,
                backdrop = glassBackdrop,
                currentRoute = current,
                userEmail = userEmail,
                displayName = themePrefs.displayName,
                localAvatarPath = themePrefs.localAvatarPath,
                storageStatusLabel = if (com.ezfinance.app.data.local.OfflineRuntime.isCloudSyncActive()) "Cloud sync active" else "Saved on your phone",
                isCloudConnected = com.ezfinance.app.data.local.OfflineRuntime.isCloudSyncActive(),
                pendingSyncCount = localStats.pendingSyncCount,
                currentMode = themePrefs.mode,
                onSelectMode = { mode -> navScope.launch { settingsRepository.setMode(mode) } },
                onNavigate = ::navigateTo,
                onOpenProfile = { navigateTo(Routes.SETTINGS_PROFILE) },
                onOpenMunimSheet = { showMunim = true },
                onDismiss = { showSidebar = false },
            )
        }

        if (showCustomizeHome) {
            ModalBottomSheet(
                onDismissRequest = { showCustomizeHome = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                CustomizeHomeSheet(
                    order = themePrefs.homeSectionsOrder,
                    hidden = themePrefs.hiddenHomeSections,
                    onOrderChange = { nextOrder ->
                        navScope.launch { themeStore.setHomeSectionsOrder(nextOrder) }
                    },
                    onHiddenChange = { nextHidden ->
                        navScope.launch { themeStore.setHiddenHomeSections(nextHidden) }
                    },
                    onReset = {
                        navScope.launch { themeStore.resetHomeLayout() }
                    },
                    onDismiss = { showCustomizeHome = false },
                )
            }
        }


        if (showVoice) {
            ModalBottomSheet(
                onDismissRequest = { showVoice = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                VoiceSheet(
                    mode = voiceMode,
                    onParsed = { parse ->
                        showVoice = false
                        routeVoiceParse(parse)
                    },
                    onTranscriptForMunim = { text ->
                        showVoice = false
                        pendingMunimText = text
                        showMunim = true
                    },
                    onManualAdd = {
                        showVoice = false
                        navigateTo(Routes.TRANSACTIONS)
                        pendingTxVoice = VoiceParse(amountMissing = true)
                    },
                    onDismiss = { showVoice = false },
                )
            }
        }

        if (showCapture) {
            ModalBottomSheet(
                onDismissRequest = { showCapture = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                QuickAddSheet(
                    intent = quickAddIntent,
                    onSendToMunimText = { text ->
                        showCapture = false
                        pendingMunimText = text
                        showMunim = true
                    },
                    onDismiss = { showCapture = false },
                )
            }
        }

        if (pendingGroupVoice != null) {
            val groupParse = pendingGroupVoice!!
            ModalBottomSheet(
                onDismissRequest = { pendingGroupVoice = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                GroupExpenseSheet(
                    parse = groupParse,
                    onDismiss = { pendingGroupVoice = null },
                    onSaved = { groupId ->
                        pendingGroupVoice = null
                        navController.navigate(groupDetailRoute(groupId))
                    },
                )
            }
        }

        if (showMunim) {
            ModalBottomSheet(
                onDismissRequest = { showMunim = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                com.ezfinance.app.ui.feature.munim.MunimSheet(
                    onDismiss = { showMunim = false },
                    onOpenSettings = {
                        showMunim = false
                        if (current != Routes.SETTINGS_MUNIM) {
                            navigateTo(Routes.SETTINGS_MUNIM)
                        }
                    },
                    onVoiceRequest = {
                        navScope.launch {
                            val canChat = runCatching { munimSelectedRouteReady(themeContext) }.getOrDefault(false)
                            voiceMode = if (canChat && themePrefs.munimEnabled) VoiceMode.TO_MUNIM else VoiceMode.LOCAL
                            showVoice = true
                        }
                    },
                    pendingText = pendingMunimText,
                    onPendingTextConsumed = { pendingMunimText = null },
                    onOpenCapture = { mode ->
                        showMunim = false
                        openQuickAdd(mode)
                    },
                )
            }
        }

        // Interactive skippable App Tour overlay (Home screen, after onboarding)
        val showAppTour = loadedThemePrefs != null &&
            loadedThemePrefs!!.onboardingCompleted &&
            !loadedThemePrefs!!.appTourCompleted &&
            !isLocked &&
            !isSettings &&
            !showSidebar &&
            current == Routes.OVERVIEW
        AppTourOverlay(
            visible = showAppTour,
            onFinish = { navScope.launch { themeStore.setAppTourCompleted(true) } },
            onSkip = { navScope.launch { themeStore.setAppTourCompleted(true) } },
        )

        // Full-bleed animated multi-step Onboarding flow (first launch or replayed)
        val showOnboarding = loadedThemePrefs != null &&
            !loadedThemePrefs!!.onboardingCompleted &&
            !isLocked
        AnimatedVisibility(
            visible = showOnboarding,
            enter = fadeIn(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 260)),
            exit = fadeOut(tween(if (reduceMotion) REDUCED_MOTION_DURATION_MS else 220)),
        ) {
            OnboardingScreen(
                themePrefs = themePrefs,
                privacyEnabled = privacyPrefs?.privacyModeEnabled == true,
                onSelectPalette = { palette ->
                    if (palette != com.ezfinance.app.ui.theme.Palette.FOREST && !effectiveAccess.isPro) {
                        paywallRequest = com.ezfinance.app.ui.feature.pro.paywallFor(
                            com.ezfinance.app.domain.tier.Feature.PREMIUM_THEME,
                        )
                    } else {
                        navScope.launch { settingsRepository.setPalette(palette) }
                    }
                },
                onSelectMode = { mode ->
                    navScope.launch { settingsRepository.setMode(mode) }
                },
                onToggleAmoled = { enabled ->
                    navScope.launch { settingsRepository.setAmoled(enabled) }
                },
                onSelectDensity = { mode ->
                    navScope.launch { themeStore.setDensityMode(mode) }
                },
                onTogglePrivacy = { enabled ->
                    navScope.launch { privacyStore.setPrivacyModeEnabled(enabled) }
                },
                onSaveProfileAndFormat = { name, format ->
                    navScope.launch {
                        themeStore.setDisplayName(name)
                        settingsRepository.setFormatPreferences(format)
                    }
                },
                onComplete = { startTour ->
                    navScope.launch {
                        themeStore.setOnboardingCompleted(true)
                        themeStore.setAppTourCompleted(!startTour)
                    }
                },
            )
        }

        // PIN lock gate: covers the entire scaffold (incl. Munim edges above).
        val lockedPrefs = privacyPrefs
        if (isLocked && lockedPrefs != null) {
            LockScreen(
                prefs = lockedPrefs,
                onUnlocked = { unlocked = true },
                onWipeAllData = {
                    navScope.launch {
                        LocalDataWiper.wipeAllLocalData(themeContext)
                        unlocked = true
                        navController.popBackStack(Routes.OVERVIEW, inclusive = false)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    paywallRequest?.let { request ->
        PaywallSheet(
            request = request,
            onDismiss = { paywallRequest = null },
            onOpenCloudSync = {
                paywallRequest = null
                authLauncher(AuthScreen.SIGN_IN)
            },
            onOpenProScreen = {
                paywallRequest = null
                navController.navigate(Routes.SETTINGS_PRO) { launchSingleTop = true }
            },
        )
    }
    PlatformRuntime.backendOrNull()?.ui?.updateOverlays?.invoke(glassBackdrop) {
        navController.navigate(Routes.SETTINGS_UPDATES) { launchSingleTop = true }
    }
    }
}

package com.ezfinance.app

import android.content.Intent
import android.graphics.Rect
import android.os.Bundle
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.ezfinance.app.data.local.ReminderScheduler
import com.ezfinance.app.ui.navigation.AppNavHost
import com.ezfinance.app.ui.navigation.DeepLinkHolder
import com.ezfinance.app.ui.theme.EZFinanceTheme
import com.ezfinance.app.ui.theme.ThemePreferences
import com.ezfinance.app.ui.theme.ThemeStore
import com.ezfinance.app.ui.theme.forAccess
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.ezfinance.app.data.local.OfflineRuntime.init(applicationContext)
        com.ezfinance.app.data.entitlement.EntitlementSystem.init(applicationContext)
        com.ezfinance.app.data.sync.LocalSyncStore.init(applicationContext)
        ReminderScheduler.init(applicationContext)
        enableEdgeToEdge()
        // Audit M3: never block the main thread on a DataStore disk read at cold start.
        // Seed exclusions from defaults synchronously; the collector below corrects
        // the rects on its first emission (invisible one-frame difference).
        val initialPrefs = ThemePreferences()
        latestMunimPrefs = initialPrefs
        window.decorView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            latestMunimPrefs?.let { updateMunimGestureExclusions(it) }
        }
        updateMunimGestureExclusions(initialPrefs)
        // Munim edge strips own their positioned edge zones: exclude ONLY those exact rects
        // from system gesture dispatch so the Munim pull wins there and Android back still
        // works everywhere else along the screen edges.
        lifecycleScope.launch {
            ThemeStore(applicationContext).preferences.collect { prefs ->
                latestMunimPrefs = prefs
                updateMunimGestureExclusions(prefs)
            }
        }
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { ReminderScheduler.evaluateAndScheduleGroupReminders(applicationContext) }
        }
        render(intent)
    }

    private var latestMunimPrefs: ThemePreferences? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        latestMunimPrefs?.let { updateMunimGestureExclusions(it) }
    }

    override fun onResume() {
        super.onResume()
        latestMunimPrefs?.let { updateMunimGestureExclusions(it) }
        com.ezfinance.app.data.entitlement.EntitlementSystem.refreshAsync()
    }

    override fun onStop() {
        super.onStop()
        com.ezfinance.app.data.sync.LocalSyncStore.flushNow()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) latestMunimPrefs?.let { updateMunimGestureExclusions(it) }
    }

    private fun updateMunimGestureExclusions(prefs: ThemePreferences) {
        val decor = window.decorView
        decor.post {
            if (decor.height <= 0 || decor.width <= 0) return@post
            val density = resources.displayMetrics.density
            val stripWidthPx = (maxOf(12f, prefs.munimEdgeThicknessDp) * density).toInt()
            // Android limits system gesture exclusion to 200dp per edge.
            val maxOsExclusionPx = (200f * density).toInt()
            val stripHeightPx = (prefs.munimEdgeHeightDp * density).coerceAtMost(maxOsExclusionPx.toFloat())
            val insets = decor.rootWindowInsets
            val statusTop = insets?.getInsets(WindowInsets.Type.statusBars())?.top ?: 0
            val navBottom = insets?.getInsets(WindowInsets.Type.navigationBars())?.bottom ?: 0
            val safeMarginPx = 8f * density

            val rects = mutableListOf<Rect>()
            if (prefs.munimEdgeLeftEnabled) {
                val bounds = com.ezfinance.app.data.munim.computeMunimEdgeBoundsPx(
                    containerHeightPx = decor.height.toFloat(),
                    topInsetPx = statusTop + safeMarginPx,
                    bottomInsetPx = navBottom + safeMarginPx,
                    edgeHeightPx = stripHeightPx,
                    yFraction = prefs.munimEdgeLeftYFraction,
                )
                val clampedBottom = minOf(bounds.bottomPx, bounds.topPx + maxOsExclusionPx)
                if (clampedBottom > bounds.topPx) {
                    rects += Rect(0, bounds.topPx, stripWidthPx, clampedBottom)
                }
            }
            if (prefs.munimEdgeRightEnabled) {
                val rightFraction = if (prefs.munimEdgeSyncVertical) {
                    prefs.munimEdgeLeftYFraction
                } else {
                    prefs.munimEdgeRightYFraction
                }
                val bounds = com.ezfinance.app.data.munim.computeMunimEdgeBoundsPx(
                    containerHeightPx = decor.height.toFloat(),
                    topInsetPx = statusTop + safeMarginPx,
                    bottomInsetPx = navBottom + safeMarginPx,
                    edgeHeightPx = stripHeightPx,
                    yFraction = rightFraction,
                )
                val clampedBottom = minOf(bounds.bottomPx, bounds.topPx + maxOsExclusionPx)
                if (clampedBottom > bounds.topPx) {
                    rects += Rect(decor.width - stripWidthPx, bounds.topPx, decor.width, clampedBottom)
                }
            }
            decor.setSystemGestureExclusionRects(rects)
            window.setSystemGestureExclusionRects(rects)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        render(intent)
    }

    // setContent must run exactly once: calling it again on every onNewIntent
    // (launcher relaunch from Recents/Home) recreated the NavHost, losing the
    // back stack and forcing every screen to reload from scratch.
    private var contentRendered = false

    private fun render(intent: Intent) {
        val dataStr = intent.dataString
        // Local deep links only (review / inbox / local routes); online group joins/refs
        // are not part of EZfinance Open.
        val reviewCaptureId = intent.getStringExtra(ReminderScheduler.EXTRA_REVIEW_CAPTURE_ID)
        if (!reviewCaptureId.isNullOrBlank()) {
            DeepLinkHolder.offer("ezfinance://review?item=${android.net.Uri.encode(reviewCaptureId)}")
        } else if (intent.getBooleanExtra(com.ezfinance.app.data.capture.ShareActivity.EXTRA_OPEN_INBOX, false)) {
            DeepLinkHolder.offer("ezfinance://inbox")
        } else if (!dataStr.isNullOrBlank()) {
            DeepLinkHolder.offer(dataStr)
        }
        if (contentRendered) return
        contentRendered = true
        setContent {
            val themeStore = remember { ThemeStore(applicationContext) }
            val preferences by themeStore.preferences.collectAsState(ThemePreferences())
            val entitlementSnapshot by com.ezfinance.app.data.entitlement.EntitlementSystem.snapshot.collectAsState()
            val isPro = remember(entitlementSnapshot) {
                com.ezfinance.app.data.entitlement.EntitlementSystem.effectiveCached().isPro
            }
            val effectivePreferences = remember(preferences, isPro) { preferences.forAccess(isPro) }
            EZFinanceTheme(preferences = effectivePreferences) {
                AppNavHost()
            }
        }
    }
}
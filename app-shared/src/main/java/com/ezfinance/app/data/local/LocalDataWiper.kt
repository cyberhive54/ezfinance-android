package com.ezfinance.app.data.local

import android.content.Context
import com.ezfinance.app.data.BackupPrefsStore
import com.ezfinance.app.data.PrivacyStore
import com.ezfinance.app.data.capture.CaptureAppFilterStore
import com.ezfinance.app.data.capture.CapturePrefs
import com.ezfinance.app.data.capture.CaptureQueue
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.data.repository.RepoCache
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.ui.theme.ThemeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Completely wipes all local on-device EZfinance data: SQLite ledger/wallets/budgets/goals/etc.,
 * Theme & onboarding preferences, PIN & security questions, Munim local data, AutoCapture raw queue
 * and settings, permission prompts, export/scan caches and profile avatars. Leaves the app in a
 * clean first-launch state.
 */
object LocalDataWiper {

    suspend fun wipeAllLocalData(context: Context) {
        val appContext = context.applicationContext
        withContext(Dispatchers.IO) {
            runCatching { PlatformRuntime.backendOrNull()?.auth?.signOut() }
            runCatching { MunimStore(appContext).clearKey() }
            runCatching { OfflineRuntime.setStorageMode(StorageMode.OFFLINE_ONLY) }
            runCatching { OfflineRuntime.clearCustomSupabaseConfig() }
            runCatching { OfflineRuntime.wipeAndReinit(appContext) }
            runCatching { PrivacyStore(appContext).clearAll() }
            runCatching { ThemeStore(appContext).clearAll() }
            runCatching { BackupPrefsStore(appContext).clearAll() }
            runCatching { CaptureQueue.clear(appContext) }
            runCatching { CapturePrefs(appContext).clearAll() }
            runCatching { CaptureAppFilterStore(appContext).clearAll() }
            runCatching {
                appContext.getSharedPreferences("ezfinance_permissions", Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .commit()
            }
            listOf(
                File(appContext.filesDir, "avatars"),
                File(appContext.filesDir, "attachments_cache"),
                File(appContext.cacheDir, "shared_exports"),
                File(appContext.filesDir, "shared_exports"),
                File(appContext.cacheDir, "scan_images"),
                File(appContext.cacheDir, "shared_scan"),
                File(appContext.cacheDir, "pending_exports"),
                File(appContext.cacheDir, "updates"),
            ).forEach { path -> runCatching { path.deleteRecursively() } }
            RepoCache.invalidateAll()
        }
    }
}

package com.ezfinance.app.premium

import android.content.Context
import com.ezfinance.app.data.entitlement.TierSnapshot
import com.ezfinance.app.domain.tier.Tier
import kotlinx.coroutines.flow.StateFlow

/**
 * External places where EZfinance Open points users who want the paid app.
 * Centralised here so links are never scattered through shared UI code.
 */
data class UpgradeLinks(
    val playStoreUrl: String = "https://play.google.com/store/apps/details?id=com.ezfinance.app",
    val githubReleasesUrl: String = "https://github.com/cyberhive54/Ezfinance-android-releases",
    val paidAppName: String = "EZfinance Pro",
)

/**
 * Contract implemented by each distribution:
 *  - `premium-oss` supplies the Free-only, strictly offline implementation.
 *  - the private paid build supplies the Play Billing / manual-order implementations.
 */
interface PremiumBackend {
    /** False for EZfinance Open (no online/cloud features). */
    val isOnlineAvailable: Boolean

    /** Current entitlement snapshot. Never null; default is Free. */
    val snapshot: StateFlow<TierSnapshot>

    fun init(context: Context)
    fun refreshAsync(minIntervalMs: Long = 20_000L) {}
    suspend fun refresh(): Result<TierSnapshot>
    suspend fun restore(): Result<TierSnapshot>
    suspend fun startTrial(): Result<TierSnapshot>
    fun setDebugOverride(tier: Tier?) {}
    fun debugOverride(): Tier? = null
    fun onSignedIn() {}
    suspend fun onSignedOut() {}
    fun upgradeLinks(): UpgradeLinks
}

/**
 * Small service locator installed once by the application entry point.
 * Shared code must only depend on this contract, never on a concrete paid SDK.
 */
object PremiumRuntime {
    @Volatile
    private var backend: PremiumBackend? = null

    fun install(backend: PremiumBackend) {
        this.backend = backend
    }

    fun backendOrNull(): PremiumBackend? = backend

    fun deepen(): PremiumBackend =
        backend ?: error("PremiumRuntime backend was not installed by the Application class")

    fun isOnlineAvailable(): Boolean = backend?.isOnlineAvailable == true

    fun upgradeLinks(): UpgradeLinks = backend?.upgradeLinks() ?: UpgradeLinks()

    fun snapshotOrDefault(): StateFlow<TierSnapshot>? = backend?.snapshot
}

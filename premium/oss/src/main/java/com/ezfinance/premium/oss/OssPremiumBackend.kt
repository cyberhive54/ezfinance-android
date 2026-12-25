package com.ezfinance.premium.oss

import android.content.Context
import com.ezfinance.app.data.entitlement.TierSnapshot
import com.ezfinance.app.premium.PremiumBackend
import com.ezfinance.app.premium.UpgradeLinks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * EZfinance Open implementation of the premium contract.
 *
 * - Always resolves to the Free tier; there is no Pro entitlement or trial.
 * - No online services, no billing SDK and no network calls.
 * - Free-tier feature gates show the shared "Get EZfinance Pro" prompt pointing
 *   to the Play Store and the public releases repository.
 */
class OssPremiumBackend : PremiumBackend {
    override val isOnlineAvailable: Boolean = false

    private val state = MutableStateFlow(TierSnapshot.Free)
    override val snapshot: StateFlow<TierSnapshot> = state.asStateFlow()

    private val links = UpgradeLinks(
        playStoreUrl = "https://play.google.com/store/apps/details?id=com.ezfinance.app",
        githubReleasesUrl = "https://github.com/cyberhive54/Ezfinance-android-releases",
        paidAppName = "EZfinance Pro",
    )

    override fun init(context: Context) {
        state.value = TierSnapshot.Free
    }

    override suspend fun refresh(): Result<TierSnapshot> = Result.success(TierSnapshot.Free)

    override suspend fun restore(): Result<TierSnapshot> = Result.success(TierSnapshot.Free)

    override suspend fun startTrial(): Result<TierSnapshot> = Result.failure(
        IllegalStateException("EZfinance Open is the offline free edition. Install EZfinance Pro for online features and Pro tools."),
    )

    override fun upgradeLinks(): UpgradeLinks = links
}

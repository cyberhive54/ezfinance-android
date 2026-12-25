package com.ezfinance.app.data.entitlement

import android.content.Context
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.domain.tier.EffectiveAccess
import com.ezfinance.app.domain.tier.EntitlementRules
import com.ezfinance.app.domain.tier.Feature
import com.ezfinance.app.domain.tier.Tier
import com.ezfinance.app.domain.tier.TierLimits
import com.ezfinance.app.premium.PremiumRuntime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Non-Compose seam for repositories/viewmodels that need entitlement checks. */
interface TierGate {
    val snapshot: StateFlow<TierSnapshot>
    fun effective(nowMs: Long = System.currentTimeMillis()): EffectiveAccess
    fun isPro(nowMs: Long = System.currentTimeMillis()): Boolean = effective(nowMs).isPro
    fun isCloudPro(nowMs: Long = System.currentTimeMillis()): Boolean = effective(nowMs).isCloudPro
    fun canUse(feature: Feature): Boolean = effective().canUse(feature)
    fun allows(kind: CapKind, currentCount: Int): Boolean = effective().allows(kind, currentCount)
    fun limitFor(kind: CapKind): Int? = effective().limitFor(kind)
    fun limits(): TierLimits = effective().limits()
}

/**
 * Shared entitlement facade.
 *
 * The actual entitlement source is injected through [PremiumRuntime] by the app
 * entry point:
 *  - EZfinance Open (`premium-oss`) permanently resolves to the Free tier, offline.
 *  - The private paid builds can install their billing/receipt-backed implementation.
 *
 * Safe default before initialization is Free.
 */
object EntitlementSystem : TierGate {

    private val freeFallback = MutableStateFlow(TierSnapshot.Free)

    @Volatile
    private var appContext: Context? = null

    fun applicationContextOrNull(): Context? = appContext

    override val snapshot: StateFlow<TierSnapshot>
        get() = PremiumRuntime.backendOrNull()?.snapshot ?: freeFallback

    @Synchronized
    fun init(context: Context) {
        val application = context.applicationContext
        appContext = application
        PremiumRuntime.backendOrNull()?.init(application)
    }

    override fun effective(nowMs: Long): EffectiveAccess = effectiveCached(nowMs)

    /** Hot-path variant used by widgets; reads the current snapshot without blocking. */
    fun effectiveCached(nowMs: Long = System.currentTimeMillis()): EffectiveAccess {
        val snap = snapshot.value
        if (!snap.loaded) return EffectiveAccess.Free
        val userId = snap.claims?.userId ?: "offline-local"
        return EntitlementRules.effective(snap, nowMs, userId)
    }

    fun refreshAsync(minIntervalMs: Long = 20_000L) {
        PremiumRuntime.backendOrNull()?.refreshAsync(minIntervalMs)
    }

    suspend fun refresh(): Result<TierSnapshot> =
        PremiumRuntime.backendOrNull()?.refresh() ?: Result.success(snapshot.value)

    suspend fun restore(): Result<TierSnapshot> =
        PremiumRuntime.backendOrNull()?.restore() ?: Result.success(snapshot.value)

    suspend fun startTrial(): Result<TierSnapshot> =
        PremiumRuntime.backendOrNull()?.startTrial()
            ?: Result.failure(IllegalStateException("Entitlement layer is not ready."))

    fun onSignedIn() {
        PremiumRuntime.backendOrNull()?.onSignedIn()
    }

    suspend fun onSignedOut() {
        PremiumRuntime.backendOrNull()?.onSignedOut()
    }

    fun setDebugOverride(tier: Tier?) {
        PremiumRuntime.backendOrNull()?.setDebugOverride(tier)
    }

    fun debugOverride(): Tier? = PremiumRuntime.backendOrNull()?.debugOverride()
}

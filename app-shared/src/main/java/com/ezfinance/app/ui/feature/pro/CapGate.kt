package com.ezfinance.app.ui.feature.pro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.domain.tier.EffectiveAccess
import com.ezfinance.app.domain.tier.Feature
import com.ezfinance.app.domain.tier.TierLimits

/** Small per-screen state holder for the create pre-check + cap dialog. */
class CapGateState {
    var blockedKind by mutableStateOf<CapKind?>(null)
        private set

    fun block(kind: CapKind) {
        blockedKind = kind
    }

    fun clear() {
        blockedKind = null
    }

    /**
     * Runs [onAllowed] when another active item fits the effective allowance;
     * otherwise opens the non-destructive cap dialog. Over-cap items are never
     * deleted or blocked from archive/delete.
     */
    fun requestCreate(
        kind: CapKind,
        currentCount: Int,
        access: EffectiveAccess,
        onAllowed: () -> Unit,
    ) {
        if (access.allows(kind, currentCount)) onAllowed() else block(kind)
    }
}

@Composable
fun rememberCapGateState(): CapGateState = remember { CapGateState() }

@Composable
fun CapGateDialogHost(
    state: CapGateState,
    access: EffectiveAccess,
) {
    val kind = state.blockedKind ?: return
    val paywallLauncher = LocalPaywallLauncher.current
    val limit = access.limitFor(kind) ?: TierLimits.Free.limitFor(kind)
    CapLimitDialog(
        kind = kind,
        limit = limit,
        onUpgrade = {
            state.clear()
            // Only server-backed online groups have a Free cap now; local core
            // entities (wallets/budgets/goals/bills/subscriptions) are unlimited.
            if (kind == CapKind.ONLINE_GROUPS) {
                paywallLauncher(paywallFor(Feature.ONLINE_GROUP))
            }
        },
        onDismiss = { state.clear() },
    )
}

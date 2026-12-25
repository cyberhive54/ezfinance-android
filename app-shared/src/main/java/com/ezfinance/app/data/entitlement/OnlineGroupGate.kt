package com.ezfinance.app.data.entitlement

import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.domain.tier.OnlineGroupLimits

/** Pure online-group quota rule: Free logged-in accounts get 2 online groups; Cloud gets 20. */
fun onlineGroupQuotaAllows(isCloudPro: Boolean, onlineCount: Int): Boolean =
    if (isCloudPro) {
        onlineCount < OnlineGroupLimits.CLOUD_GROUPS
    } else {
        onlineCount < OnlineGroupLimits.FREE_GROUPS
    }

fun onlineGroupMemberLimit(isCloudPro: Boolean): Int =
    if (isCloudPro) OnlineGroupLimits.CLOUD_MEMBERS else OnlineGroupLimits.FREE_MEMBERS

fun onlineGroupMemberAllows(isCloudPro: Boolean, activeMembers: Int): Boolean =
    activeMembers < onlineGroupMemberLimit(isCloudPro)

/** Lifetime expense cap for live/E2EE online groups; Cloud is unlimited. */
fun onlineGroupExpenseAllows(isCloudPro: Boolean, currentExpenses: Int): Boolean =
    isCloudPro || currentExpenses < OnlineGroupLimits.FREE_EXPENSES

enum class OnlineGroupBlockReason { SIGN_IN_REQUIRED, PRO_REQUIRED }

data class OnlineGroupGate(
    val signedIn: Boolean,
    val isCloudPro: Boolean,
    val onlineCount: Int,
    val alreadyOnline: Boolean,
) {
    val blockReason: OnlineGroupBlockReason?
        get() = when {
            alreadyOnline -> null
            !signedIn -> OnlineGroupBlockReason.SIGN_IN_REQUIRED
            !onlineGroupQuotaAllows(isCloudPro, onlineCount) -> OnlineGroupBlockReason.PRO_REQUIRED
            else -> null
        }

    val allowed: Boolean get() = blockReason == null
}

/**
 * Client-side gate for creating/joining/enabling online groups.
 *
 * EZfinance Open has no accounts and no online sync, so online groups always require
 * the paid cloud app. Local/offline groups are unlimited and do not pass through here.
 */
@Suppress("UNUSED_PARAMETER")
fun currentOnlineGroupGate(alreadyOnline: Boolean = false): OnlineGroupGate {
    val onlineCount = runCatching { LocalSyncStore.allProfiles().size }.getOrDefault(0)
    return OnlineGroupGate(
        signedIn = false,
        isCloudPro = false,
        onlineCount = onlineCount,
        alreadyOnline = false,
    )
}

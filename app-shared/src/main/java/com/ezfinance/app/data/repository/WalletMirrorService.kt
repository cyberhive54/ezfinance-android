package com.ezfinance.app.data.repository

import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.SharedWalletSettingsRow
import com.ezfinance.app.domain.SharedHubLogic
import com.ezfinance.app.ui.feature.shared.sharedMoney
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Hub-linked wallet helper.
 *
 * Mirror row writes (`source = "shared_mirror"`) are retired: shared expenses, settlements and
 * ledger IOUs are now projected directly into combined views by [CombinedFinance] without
 * duplicating personal transactions. This object keeps only the effective-wallet resolution
 * helper used for labels and hub wallet settings.
 */
object WalletMirrorService {

    data class LinkedWalletSummary(
        val account: AccountRow,
        val computedBalance: Double,
        val formattedLabel: String,
    )

    suspend fun resolveWalletSummary(
        groupWalletOutOverrideId: String? = null,
        groupWalletInOverrideId: String? = null,
        isOutgoing: Boolean = true,
    ): LinkedWalletSummary? = withContext(Dispatchers.IO) {
        if (!OfflineRuntime.isInitialized) return@withContext null
        val userId = OfflineRuntime.activeUserId()
        val settings = runCatching { SharedHubV8Repository.getWalletSettings(userId) }.getOrNull()
        val accounts = runCatching { OfflineRuntime.engine.listAccounts(userId) }.getOrDefault(emptyList())
        if (accounts.isEmpty()) return@withContext null
        val targetId = SharedHubLogic.resolveEffectiveWalletId(
            isOutgoing = isOutgoing,
            groupWalletOutOverrideId = groupWalletOutOverrideId,
            groupWalletInOverrideId = groupWalletInOverrideId,
            hubSettings = settings,
        )
        val account = accounts.firstOrNull { it.id == targetId && it.isActive }
            ?: accounts.firstOrNull { it.isActive }
            ?: accounts.first()
        val entries = runCatching { OfflineRuntime.engine.listAccountLedgerEntries(userId) }.getOrDefault(emptyList())
        val groupData = CombinedFinance.loadGroupData(userId)
        val combinedCash = CombinedFinance.sharedCashLedgerEntries(userId, accounts, groupData)
        val snap = buildAccountsSnapshot(listOf(account), entries + combinedCash)
        val bal = snap.accounts.firstOrNull()?.balance ?: account.openingBalance
        LinkedWalletSummary(
            account = account,
            computedBalance = bal,
            formattedLabel = "${account.name} (${sharedMoney(account.currency, bal)})",
        )
    }

    suspend fun getHubSettings(): SharedWalletSettingsRow =
        SharedHubV8Repository.getWalletSettings(
            if (OfflineRuntime.isInitialized) OfflineRuntime.activeUserId() else "local-user",
        )

    suspend fun saveHubSettings(
        defaultOutgoingWalletId: String?,
        defaultIncomingWalletId: String?,
        mirrorEnabled: Boolean,
    ) {
        val userId = if (OfflineRuntime.isInitialized) OfflineRuntime.activeUserId() else "local-user"
        SharedHubV8Repository.saveWalletSettings(
            SharedWalletSettingsRow(
                userId = userId,
                defaultOutgoingWalletId = defaultOutgoingWalletId?.takeIf { it.isNotBlank() },
                defaultIncomingWalletId = defaultIncomingWalletId?.takeIf { it.isNotBlank() },
                mirrorEnabled = mirrorEnabled,
            ),
        )
    }
}

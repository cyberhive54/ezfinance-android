package com.ezfinance.app.data.repository

import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.LedgerEntryRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SharedWalletSettingsRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.domain.SharedHubLogic
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Single combined money model across the personal ledger, borrow/lend IOUs (`source = "ledger"`)
 * and shared split groups.
 *
 * Accounting rules (confirmed with the product owner):
 * - Your **share** of a shared expense is spend (budgets, charts, totals).
 * - What you **paid** moves your wallet balance (cash), and is never counted as extra spend.
 * - Settlements move wallets (incoming/outgoing) but are not new spend.
 * - Borrow/lend IOUs are informational rows; their wallet leg is already a paired personal
 *   transfer transaction, so they never double-count balances or spend.
 * - Each shared expense appears exactly once; legacy `source = "shared_mirror"` rows are ignored.
 */
object CombinedFinance {

    const val SOURCE_PERSONAL = "personal"
    const val SOURCE_LEDGER = "ledger"
    const val SOURCE_SHARED = "shared"
    const val SOURCE_SHARED_CASH = "shared_cash"
    const val SOURCE_MIRROR = "shared_mirror"

    /** Raw combined inputs loaded from the active data source. */
    data class GroupData(
        val groups: List<GroupRow> = emptyList(),
        val expenses: List<SplitExpenseRow> = emptyList(),
        val shares: List<SplitShareRow> = emptyList(),
        val settlements: List<SettlementRow> = emptyList(),
        val rates: List<ExchangeRateRow> = emptyList(),
        val hubSettings: SharedWalletSettingsRow? = null,
    )

    suspend fun loadGroupData(userId: String): GroupData {
        if (!OfflineRuntime.isInitialized) return GroupData()
        val engine = OfflineRuntime.engine
        return runCatching {
            val groups = engine.listGroups(userId)
            val ids = groups.map { it.id }
            GroupData(
                groups = groups,
                expenses = if (ids.isEmpty()) emptyList() else engine.listSplitExpenses(ids),
                shares = if (ids.isEmpty()) emptyList() else engine.listSplitShares(ids),
                settlements = if (ids.isEmpty()) emptyList() else engine.listSettlements(ids),
                rates = runCatching { engine.listExchangeRates(userId) }.getOrDefault(emptyList()),
                hubSettings = runCatching { SharedHubV8Repository.getWalletSettings(userId) }.getOrNull(),
            )
        }.getOrDefault(GroupData())
    }

    fun isSharedGroup(group: GroupRow): Boolean =
        !group.isDirectGroup() && !group.archived && group.deletedAt == null

    fun resolvedRate(currency: String, entryFx: Double?, rates: List<ExchangeRateRow>): Double {
        if (currency.trim().equals("USD", ignoreCase = true)) return 1.0
        val res = OfflineFxResolver.resolveToUsd(
            currency = currency,
            entryFx = entryFx?.takeIf { it > 0.0 },
            rates = rates,
            useOfflineFallback = true,
        )
        return res.rateToUsd ?: 0.0
    }

    private fun transferMeta(
        kind: String,
        groupId: String,
        entityId: String,
        isTransfer: Boolean = true,
    ): JsonObject = JsonObject(
        mapOf(
            "transfer" to JsonPrimitive(isTransfer),
            "combined_kind" to JsonPrimitive(kind),
            "group_id" to JsonPrimitive(groupId),
            "combined_entity_id" to JsonPrimitive(entityId),
        ),
    )

    private fun shareMeta(groupId: String, groupName: String, expenseId: String): JsonObject = JsonObject(
        mapOf(
            "group_id" to JsonPrimitive(groupId),
            "group_name" to JsonPrimitive(groupName),
            "split_expense_id" to JsonPrimitive(expenseId),
        ),
    )

    /**
     * Synthetic spend rows: one per live shared expense the user participates in, using the
     * user's share amount. Direct (1:1 IOU) groups are excluded because their ledger entries
     * are the canonical rows. `source = "shared"`, no accountId so they never move balances.
     */
    fun sharedSpendRows(
        userId: String,
        data: GroupData,
    ): List<TransactionRow> {
        val groupsById = data.groups.filter(::isSharedGroup).associateBy { it.id }
        val expensesById = data.expenses
            .filter { it.deletedAt == null && it.groupId in groupsById }
            .associateBy { it.id }
        val mySharesByExpense = data.shares
            .filter { it.userId == userId && it.splitExpenseId in expensesById }
            .groupBy { it.splitExpenseId }
        return mySharesByExpense.mapNotNull { (expenseId, shares) ->
            val expense = expensesById[expenseId] ?: return@mapNotNull null
            val share = shares.firstOrNull() ?: return@mapNotNull null
            if (share.shareAmount <= 0.0) return@mapNotNull null
            val group = groupsById[expense.groupId] ?: return@mapNotNull null
            TransactionRow(
                id = "shared_$expenseId",
                userId = userId,
                amount = share.shareAmount,
                direction = "out",
                source = SOURCE_SHARED,
                accountId = null,
                categoryId = expense.categoryId,
                currency = expense.currency,
                fxRateToUsd = resolvedRate(expense.currency, expense.fxRateToUsd, data.rates),
                date = expense.date,
                description = expense.title.ifBlank { "Shared expense" },
                notes = expense.notes,
                metadata = shareMeta(expense.groupId, group.name, expense.id),
                createdAt = expense.updatedAt,
            )
        }.sortedByDescending { it.date }
    }

    /**
     * Synthetic cash rows (never spend: `metadata.transfer = true`): shared expenses the user
     * paid and settlements involving the user, posted to the resolved wallet. These drive wallet
     * balances everywhere without writing duplicate mirror rows.
     */
    fun sharedCashRows(
        userId: String,
        accounts: List<AccountRow>,
        data: GroupData,
    ): List<TransactionRow> {
        val sharedGroups = data.groups.filter(::isSharedGroup).associateBy { it.id }
        val activeIds = accounts.filter { it.isActive }.map { it.id }.toSet()
        val fallbackAccountId = accounts.firstOrNull { it.isActive }?.id ?: accounts.firstOrNull()?.id

        fun walletFor(isOutgoing: Boolean, group: GroupRow?): String? {
            val resolved = SharedHubLogic.resolveEffectiveWalletId(
                isOutgoing = isOutgoing,
                groupWalletOutOverrideId = group?.walletOutOverrideId,
                groupWalletInOverrideId = group?.walletInOverrideId,
                hubSettings = data.hubSettings,
            )
            return resolved?.takeIf { it in activeIds } ?: fallbackAccountId
        }

        val rows = mutableListOf<TransactionRow>()
        val mySharesByExpense = data.shares.filter { it.userId == userId }.groupBy { it.splitExpenseId }
        for (expense in data.expenses) {
            if (expense.deletedAt != null) continue
            val group = sharedGroups[expense.groupId] ?: continue
            val myShares = mySharesByExpense[expense.id].orEmpty()
            val paid = myShares.sumOf { it.paidAmount }.takeIf { it > 0.0 }
                ?: if (expense.payerUserId == userId) expense.amount else 0.0
            if (paid <= 0.0) continue
            val accountId = walletFor(isOutgoing = true, group = group) ?: continue
            rows += TransactionRow(
                id = "shared_cash_exp_${expense.id}",
                userId = userId,
                amount = paid,
                direction = "out",
                source = SOURCE_SHARED_CASH,
                accountId = accountId,
                currency = expense.currency,
                fxRateToUsd = resolvedRate(expense.currency, expense.fxRateToUsd, data.rates),
                date = expense.date,
                description = expense.title.ifBlank { "Shared expense" },
                notes = expense.notes,
                metadata = transferMeta("shared_expense", expense.groupId, expense.id, isTransfer = false),
                createdAt = expense.updatedAt,
            )
        }
        for (settlement in data.settlements) {
            if (settlement.deletedAt != null) continue
            val group = sharedGroups[settlement.groupId] ?: continue
            val outgoing = settlement.fromUserId == userId
            val incoming = settlement.toUserId == userId
            if (!outgoing && !incoming) continue
            val accountId = walletFor(isOutgoing = outgoing, group = group) ?: continue
            rows += TransactionRow(
                id = "shared_cash_settle_${settlement.id}",
                userId = userId,
                amount = settlement.amount,
                direction = if (outgoing) "out" else "in",
                source = SOURCE_SHARED_CASH,
                accountId = accountId,
                currency = settlement.currency,
                fxRateToUsd = resolvedRate(settlement.currency, null, data.rates),
                date = settlement.date,
                description = if (outgoing) {
                    "Settlement paid · ${group.name}"
                } else {
                    "Settlement received · ${group.name}"
                },
                notes = settlement.notes,
                metadata = transferMeta("settlement", settlement.groupId, settlement.id),
            )
        }
        return rows.sortedByDescending { it.date }
    }

    fun sharedCashLedgerEntries(
        userId: String,
        accounts: List<AccountRow>,
        data: GroupData,
    ): List<LedgerEntryRow> = sharedCashRows(userId, accounts, data).map { row ->
        LedgerEntryRow(
            id = row.id,
            userId = row.userId,
            amount = row.amount,
            direction = row.direction,
            source = row.source,
            accountId = row.accountId,
            currency = row.currency,
            fxRateToUsd = row.fxRateToUsd,
            date = row.date,
            deletedAt = row.deletedAt,
        )
    }

    /** Personal rows (excluding retired mirror rows) plus synthetic shared spend + cash rows. */
    fun combinedTransactionRows(
        userId: String,
        personalRows: List<TransactionRow>,
        accounts: List<AccountRow>,
        data: GroupData,
    ): List<TransactionRow> {
        val personal = personalRows.filter { it.deletedAt == null && it.source != SOURCE_MIRROR }
        return personal + sharedSpendRows(userId, data) + sharedCashRows(userId, accounts, data)
    }

    // ── Unified display rows for Transactions ────────────────────────────────────────────────

    fun ledgerDisplayItems(ledgerRows: List<TransactionRow>): List<TransactionItem> =
        ledgerRows.filter { it.deletedAt == null }.map { row ->
            // Ledger direction "in" = You Gave (cash out), "out" = You Got (cash in).
            val displayDirection = if (row.direction == "in") "out" else "in"
            TransactionItem(
                id = "ledger_${row.id}",
                description = row.description.ifBlank {
                    if (row.direction == "in") "You gave · Ledger" else "You got · Ledger"
                },
                amount = row.amount,
                direction = displayDirection,
                currency = row.currency,
                date = row.date,
                accountId = row.accountId,
                categoryId = row.categoryId,
                hasAttachment = false,
                fxRateToUsd = row.fxRateToUsd,
                notes = row.notes,
                metadata = row.metadata,
                createdAt = row.createdAt,
                origin = TxOrigin.LEDGER,
            )
        }

    fun sharedDisplayItems(
        userId: String,
        data: GroupData,
    ): List<TransactionItem> {
        val groupsById = data.groups.filter(::isSharedGroup).associateBy { it.id }
        val expensesById = data.expenses
            .filter { it.deletedAt == null && it.groupId in groupsById }
            .associateBy { it.id }
        val mySharesByExpense = data.shares
            .filter { it.userId == userId && it.splitExpenseId in expensesById }
            .groupBy { it.splitExpenseId }

        val expenseItems = mySharesByExpense.mapNotNull { (expenseId, shares) ->
            val expense = expensesById[expenseId] ?: return@mapNotNull null
            val share = shares.firstOrNull() ?: return@mapNotNull null
            if (share.shareAmount <= 0.0) return@mapNotNull null
            val group = groupsById[expense.groupId] ?: return@mapNotNull null
            TransactionItem(
                id = "shared_$expenseId",
                description = expense.title.ifBlank { "Shared expense" },
                amount = share.shareAmount,
                direction = "out",
                currency = expense.currency,
                date = expense.date,
                accountId = null,
                categoryId = expense.categoryId,
                hasAttachment = false,
                fxRateToUsd = resolvedRate(expense.currency, expense.fxRateToUsd, data.rates),
                notes = expense.notes,
                metadata = shareMeta(expense.groupId, group.name, expense.id),
                createdAt = expense.updatedAt,
                origin = TxOrigin.SHARED,
                sourceGroupId = expense.groupId,
                sourceGroupName = group.name,
            )
        }

        val settlementItems = data.settlements.filter { it.deletedAt == null }.mapNotNull { settlement ->
            val group = groupsById[settlement.groupId] ?: return@mapNotNull null
            val outgoing = settlement.fromUserId == userId
            val incoming = settlement.toUserId == userId
            if (!outgoing && !incoming) return@mapNotNull null
            TransactionItem(
                id = "settlement_${settlement.id}",
                description = if (outgoing) {
                    "Settlement paid · ${group.name}"
                } else {
                    "Settlement received · ${group.name}"
                },
                amount = settlement.amount,
                direction = if (outgoing) "out" else "in",
                currency = settlement.currency,
                date = settlement.date,
                accountId = null,
                categoryId = null,
                hasAttachment = false,
                fxRateToUsd = resolvedRate(settlement.currency, null, data.rates),
                notes = settlement.notes,
                metadata = shareMeta(settlement.groupId, group.name, settlement.id),
                origin = TxOrigin.SETTLEMENT,
                isTransfer = true,
                sourceGroupId = settlement.groupId,
                sourceGroupName = group.name,
            )
        }

        return expenseItems + settlementItems
    }

    /** Full unified Transactions stream: personal + ledger IOUs + shared expenses + settlements. */
    fun combinedDisplayItems(
        userId: String,
        personalItems: List<TransactionItem>,
        ledgerRows: List<TransactionRow>,
        data: GroupData,
    ): List<TransactionItem> {
        val cleanPersonal = personalItems.filter { item ->
            val src = (item.metadata["source"] as? JsonPrimitive)?.content
            src != SOURCE_MIRROR
        }
        val combined = cleanPersonal + ledgerDisplayItems(ledgerRows) + sharedDisplayItems(userId, data)
        return combined.sortedWith(
            compareByDescending<TransactionItem> { it.date }.thenByDescending { it.createdAt },
        )
    }
}

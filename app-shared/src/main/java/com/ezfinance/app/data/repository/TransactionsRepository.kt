package com.ezfinance.app.data.repository

import android.content.Context
import android.net.Uri
import com.ezfinance.app.data.local.AttachmentStorageService
import com.ezfinance.app.data.local.SavedLocalMedia
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.AttachmentInsert
import com.ezfinance.app.data.model.AttachmentRefRow
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.DeletedAtUpdate
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.TransactionInsert
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.TransactionUpdate
import com.ezfinance.app.data.model.TransferPairUpdate
import com.ezfinance.app.domain.CurrencySpec
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate

data class TransactionReceiptMeta(
    val attachmentId: String,
    val entityId: String,
    val url: String,
    val localFilePath: String? = null,
    val objectPath: String? = null,
    val mimeType: String = "image/jpeg",
    val bytes: Long = 0L,
    val storageProvider: String = "supabase",
)

enum class TxOrigin {
    PERSONAL,
    LEDGER,
    SHARED,
    SETTLEMENT,
}

data class TransactionItem(
    val id: String,
    val description: String,
    val amount: Double,
    val direction: String,
    val currency: String,
    val date: String,
    val accountId: String?,
    val categoryId: String?,
    val hasAttachment: Boolean,
    val fxRateToUsd: Double,
    val notes: String? = null,
    val transferPairId: String? = null,
    val metadata: JsonObject = JsonObject(emptyMap()),
    val isTransfer: Boolean = false,
    val isSavingsTransfer: Boolean = false,
    val isLoanTransfer: Boolean = false,
    val isBalanceAdjustment: Boolean = false,
    val transferPeerAccountId: String? = null,
    val transferPeerAmount: Double? = null,
    val transferPeerCurrency: String? = null,
    val createdAt: String = "",
    val receipt: TransactionReceiptMeta? = null,
    val origin: TxOrigin = TxOrigin.PERSONAL,
    val sourceGroupId: String? = null,
    val sourceGroupName: String? = null,
)

data class TransferSummaryItem(
    val primary: TransactionItem,
    val peer: TransactionItem?,
    val fromAccountId: String?,
    val toAccountId: String?,
    val sentAmount: Double,
    val sentCurrency: String,
    val receivedAmount: Double,
    val receivedCurrency: String,
)

data class TransferConversionPreview(
    val fromCurrency: String,
    val toCurrency: String,
    val fromRateToUsd: Double,
    val toRateToUsd: Double,
    val convertedAmount: Double,
    val effectiveRate: Double,
)

data class TransactionsSnapshot(
    val items: List<TransactionItem>,
    val accounts: List<AccountRow>,
    val categories: List<CategoryRow>,
)

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface TransactionsDataSource {
    suspend fun listEntries(userId: String): List<TransactionRow>
    suspend fun listAccounts(userId: String): List<AccountRow>
    suspend fun listCategories(userId: String): List<CategoryRow>
    suspend fun listRates(userId: String, currency: String, date: String): List<ExchangeRateRow>
    suspend fun listAttachmentRefs(userId: String): List<AttachmentRefRow>
    suspend fun listTransactionAttachments(userId: String): List<TransactionReceiptMeta> = emptyList()
    suspend fun insertTransactionAttachment(row: AttachmentInsert): AttachmentRow? = null
    suspend fun deleteTransactionAttachments(userId: String, transactionId: String) {}
    suspend fun insertEntry(row: TransactionInsert): TransactionRow
    suspend fun updateTransferPair(userId: String, id: String, pairId: String) {}
    suspend fun setDeletedAt(userId: String, id: String, deletedAt: String?) {}
    suspend fun updateEntry(userId: String, id: String, row: TransactionUpdate) {}
}

/** Pure helpers: no Android or network dependency, hence JVM-unit-testable. */

/**
 * Rate to USD for [currency] (audit C1): accepts CUR->USD rows directly and
 * USD->CUR rows inverted. Manual rows win over provider rows regardless of
 * date (web resolver parity); within a source, the latest `as_of` wins.
 */
fun pickRate(rows: List<ExchangeRateRow>, currency: String): Double? {
    if (currency == "USD") return 1.0
    val converted = rows.mapNotNull { row ->
        val rateToUsd = when {
            row.fromCurrency == currency && row.toCurrency == "USD" -> row.rate
            row.fromCurrency == "USD" && row.toCurrency == currency ->
                if (row.rate > 0.0) 1.0 / row.rate else null
            else -> null
        } ?: return@mapNotNull null
        row to rateToUsd
    }
    return converted
        .maxWithOrNull(compareBy<Pair<ExchangeRateRow, Double>> { it.first.source == "manual" }.thenBy { it.first.asOf })
        ?.second
}

fun buildTransactionItems(
    rows: List<TransactionRow>,
    attachmentRefs: List<AttachmentRefRow>,
    receipts: List<TransactionReceiptMeta> = emptyList(),
): List<TransactionItem> {
    val attached = attachmentRefs.mapNotNull { it.entityId }.toSet()
    val receiptByEntity = receipts.associateBy { it.entityId }
    val liveRows = rows.filter { it.deletedAt == null && it.source != CombinedFinance.SOURCE_MIRROR }
    val byId = liveRows.associateBy { it.id }

    return liveRows.map { row ->
        val meta = row.metadata
        val transferFlag = isTransfer(row)
        val savingsFlag = (meta["savings_transfer"] as? JsonPrimitive)?.booleanOrNull == true
        val loanFlag = (meta["loan_transfer"] as? JsonPrimitive)?.booleanOrNull == true
        val adjustFlag = (meta["adjust_balance"] as? JsonPrimitive)?.booleanOrNull == true
        val peer = row.transferPairId?.let { byId[it] } ?: byId.values.firstOrNull { it.transferPairId == row.id }
        val receipt = receiptByEntity[row.id]
        TransactionItem(
            id = row.id,
            description = row.description.ifBlank { row.notes ?: "Transaction" },
            amount = row.amount,
            direction = row.direction,
            currency = row.currency,
            date = row.date,
            accountId = row.accountId,
            categoryId = row.categoryId,
            hasAttachment = (row.id in attached) || (receipt != null),
            fxRateToUsd = row.fxRateToUsd,
            notes = row.notes,
            transferPairId = row.transferPairId,
            metadata = meta,
            isTransfer = transferFlag,
            isSavingsTransfer = savingsFlag,
            isLoanTransfer = loanFlag,
            isBalanceAdjustment = adjustFlag,
            transferPeerAccountId = peer?.accountId,
            transferPeerAmount = peer?.amount,
            transferPeerCurrency = peer?.currency,
            createdAt = row.createdAt,
            receipt = receipt,
        )
    }
}

fun filterTransactions(
    items: List<TransactionItem>,
    query: String,
    direction: String,
    accountId: String?,
    categoryId: String?,
    fromDate: String?,
    toDate: String?,
): List<TransactionItem> {
    val needle = query.trim().lowercase()
    return items.filter { item ->
        val matchesText = needle.isEmpty() ||
            item.description.lowercase().contains(needle) ||
            (item.notes?.lowercase()?.contains(needle) == true)
        val matchesDirection = when (direction) {
            "all" -> true
            "transfer" -> item.isTransfer || item.isBalanceAdjustment
            "in" -> item.direction == "in" && !item.isTransfer
            "out" -> item.direction == "out" && !item.isTransfer
            else -> item.direction == direction
        }
        val matchesAccount = accountId.isNullOrBlank() ||
            item.accountId == accountId ||
            (direction == "transfer" && item.transferPeerAccountId == accountId)
        val matchesCategory = categoryId.isNullOrBlank() || item.categoryId == categoryId
        val matchesFrom = fromDate.isNullOrBlank() || item.date >= fromDate
        val matchesTo = toDate.isNullOrBlank() || item.date <= toDate
        matchesText && matchesDirection && matchesAccount && matchesCategory && matchesFrom && matchesTo
    }
}

/** Deduplicates paired wallet transfer legs into unified cards for the dedicated Transfer tab. */
fun buildTransferSummaries(items: List<TransactionItem>): List<TransferSummaryItem> {
    val transferItems = items.filter { it.isTransfer || it.isBalanceAdjustment }
    val byId = transferItems.associateBy { it.id }
    val consumed = HashSet<String>()
    val result = mutableListOf<TransferSummaryItem>()

    for (item in transferItems) {
        if (item.id in consumed) continue
        val peerId = item.transferPairId
        val peer = peerId?.let { byId[it] } ?: transferItems.firstOrNull { it.transferPairId == item.id }
        consumed += item.id
        if (peer != null) consumed += peer.id

        val outLeg = when {
            item.direction == "out" -> item
            peer != null && peer.direction == "out" -> peer
            else -> item
        }
        val inLeg = when {
            peer == null -> null
            outLeg.id == item.id -> peer
            else -> item
        }

        if (peer != null && outLeg.id != inLeg?.id) {
            result += TransferSummaryItem(
                primary = outLeg,
                peer = inLeg,
                fromAccountId = outLeg.accountId,
                toAccountId = inLeg?.accountId,
                sentAmount = outLeg.amount,
                sentCurrency = outLeg.currency,
                receivedAmount = inLeg?.amount ?: outLeg.amount,
                receivedCurrency = inLeg?.currency ?: outLeg.currency,
            )
        } else {
            val fromId = if (item.direction == "out") item.accountId else item.transferPeerAccountId
            val toId = if (item.direction == "in") item.accountId else item.transferPeerAccountId
            result += TransferSummaryItem(
                primary = item,
                peer = null,
                fromAccountId = fromId,
                toAccountId = toId,
                sentAmount = if (item.direction == "out") item.amount else (item.transferPeerAmount ?: item.amount),
                sentCurrency = if (item.direction == "out") item.currency else (item.transferPeerCurrency ?: item.currency),
                receivedAmount = if (item.direction == "in") item.amount else (item.transferPeerAmount ?: item.amount),
                receivedCurrency = if (item.direction == "in") item.currency else (item.transferPeerCurrency ?: item.currency),
            )
        }
    }
    return result
}

data class TransactionInput(
    val description: String,
    val amount: Double,
    val direction: String,
    val date: String,
    val accountId: String,
    val categoryId: String?,
    val notes: String? = null,
)

fun validateTransactionInput(
    description: String,
    amount: Double,
    accountId: String,
    date: String,
    direction: String = "out",
): String? = when {
    description.isBlank() -> "Description is required"
    direction !in setOf("in", "out") -> "Choose income or expense"
    amount <= 0.0 -> "Amount must be greater than zero"
    accountId.isBlank() -> "Choose a wallet"
    date.isBlank() -> "Choose a date"
    else -> null
}

data class TransferInput(
    val amount: Double,
    val fromAccountId: String,
    val toAccountId: String,
    val date: String,
    val description: String,
    val notes: String? = null,
    val toAmount: Double? = null,
)

fun validateTransferInput(
    amount: Double,
    fromAccountId: String,
    toAccountId: String,
    date: String,
    description: String,
    toAmount: Double? = null,
): String? = when {
    amount <= 0.0 -> "Amount must be greater than zero"
    toAmount != null && toAmount <= 0.0 -> "Received amount must be greater than zero"
    fromAccountId.isBlank() || toAccountId.isBlank() -> "Choose both wallets"
    fromAccountId == toAccountId -> "From and to wallets must differ"
    date.isBlank() -> "Choose a date"
    description.isBlank() -> "Description is required"
    else -> null
}

class TransactionsRepository(
    private val source: TransactionsDataSource = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
        com.ezfinance.app.data.local.OfflineRuntime.transactionsDataSource()
    } else { com.ezfinance.app.data.local.OfflineRuntime.uninitializedDataSource() },
    private val userIdProvider: () -> String = {
        com.ezfinance.app.data.local.OfflineRuntime.resolveUserId("Sign in to manage transactions")
    },
) {

    suspend fun load(): Result<TransactionsSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "transactions:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<TransactionsSnapshot> = runCatching {
        val id = userIdProvider()
        val entries = source.listEntries(id)
        val refs = source.listAttachmentRefs(id)
        val receipts = runCatching { source.listTransactionAttachments(id) }.getOrDefault(emptyList())
        val accounts = source.listAccounts(id)
        val categories = source.listCategories(id)
        val personalItems = buildTransactionItems(entries, refs, receipts)
        val combinedItems = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
            val groupData = CombinedFinance.loadGroupData(id)
            val ledgerRows = runCatching {
                com.ezfinance.app.data.local.OfflineRuntime.engine.listLedgerEntriesForViewer(id)
            }.getOrDefault(emptyList())
            CombinedFinance.combinedDisplayItems(id, personalItems, ledgerRows, groupData)
        } else {
            personalItems
        }
        TransactionsSnapshot(
            items = combinedItems,
            accounts = accounts,
            categories = categories,
        )
    }

    suspend fun loadAllPersonalEntries(): Result<List<TransactionRow>> = runCatching {
        source.listEntries(userIdProvider())
    }

    suspend fun previewTransferConversion(
        fromAccountId: String,
        toAccountId: String,
        amount: Double,
        date: String,
    ): Result<TransferConversionPreview> = runCatching {
        val userId = userIdProvider()
        val accounts = source.listAccounts(userId)
        val from = accounts.firstOrNull { it.id == fromAccountId } ?: error("Source wallet not found")
        val to = accounts.firstOrNull { it.id == toAccountId } ?: error("Destination wallet not found")
        val fromRate = pickRate(source.listRates(userId, from.currency, date), from.currency)
            ?: error("No exchange rate is available for ${from.currency} on $date")
        val toRate = pickRate(source.listRates(userId, to.currency, date), to.currency)
            ?: error("No exchange rate is available for ${to.currency} on $date")
        val effectiveRate = if (from.currency == to.currency) 1.0 else (fromRate / toRate)
        val converted = if (from.currency == to.currency) {
            CurrencySpec.quantize(amount, to.currency).toDouble()
        } else {
            CurrencySpec.quantize(amount * effectiveRate, to.currency).toDouble()
        }
        TransferConversionPreview(
            fromCurrency = from.currency,
            toCurrency = to.currency,
            fromRateToUsd = fromRate,
            toRateToUsd = toRate,
            convertedAmount = converted,
            effectiveRate = effectiveRate,
        )
    }

    suspend fun create(input: TransactionInput): Result<TransactionItem> = runCatching {
        RepoCache.invalidateAll()
        validateTransactionInput(input.description, input.amount, input.accountId, input.date, input.direction)
            ?.let { error(it) }
        val id = userIdProvider()
        val account = source.listAccounts(id).firstOrNull { it.id == input.accountId }
            ?: error("Choose a wallet you own")
        val rate = pickRate(source.listRates(id, account.currency, input.date), account.currency)
            ?: error("No exchange rate is available for ${account.currency} on ${input.date}")
        val quantizedAmount = CurrencySpec.quantize(input.amount, account.currency).toDouble()
        val row = source.insertEntry(
            TransactionInsert(
                userId = id,
                amount = quantizedAmount,
                direction = input.direction,
                currency = account.currency,
                fxRateToUsd = rate,
                date = input.date,
                description = input.description.trim(),
                notes = input.notes?.takeIf { it.isNotBlank() },
                accountId = input.accountId,
                categoryId = input.categoryId,
            ),
        )
        buildTransactionItems(listOf(row), emptyList()).first()
    }

    /**
     * Records a balance adjustment transaction (`adjust_balance`) toward income (when newBalance > current)
     * or expense (when newBalance < current) so both wallet balance and monthly flows stay accurate.
     */
    suspend fun createBalanceAdjustment(
        accountId: String,
        currentBalance: Double,
        targetBalance: Double,
        date: String = LocalDate.now().toString(),
    ): Result<TransactionItem?> = runCatching {
        val diff = targetBalance - currentBalance
        if (kotlin.math.abs(diff) < 0.005) return@runCatching null
        RepoCache.invalidateAll()
        val id = userIdProvider()
        val account = source.listAccounts(id).firstOrNull { it.id == accountId }
            ?: error("Choose a wallet you own")
        val direction = if (diff > 0.0) "in" else "out"
        val amount = CurrencySpec.quantize(kotlin.math.abs(diff), account.currency).toDouble()
        val entries by lazy { emptyList<TransactionRow>() }
        val rate = pickRate(source.listRates(id, account.currency, date), account.currency)
            ?: latestSnapshotRateToUsd(runCatching { source.listEntries(id) }.getOrDefault(entries), account.currency)
            ?: 1.0
        val marker = buildJsonObject { put("adjust_balance", JsonPrimitive(true)) }
        val row = source.insertEntry(
            TransactionInsert(
                userId = id,
                amount = amount,
                direction = direction,
                currency = account.currency,
                fxRateToUsd = rate,
                date = date,
                description = "Balance adjustment",
                accountId = accountId,
                metadata = marker,
            ),
        )
        buildTransactionItems(listOf(row), emptyList()).first()
    }

    /**
     * Records a savings/goal transfer on a wallet (`transfer = true`, excluded from monthly expense/budget charts,
     * while accurately adjusting the wallet's balance).
     */
    suspend fun createSavingsTransfer(
        accountId: String,
        goalId: String,
        goalName: String,
        amount: Double,
        isDepositToGoal: Boolean,
        date: String = LocalDate.now().toString(),
    ): Result<TransactionItem> = runCatching {
        require(amount > 0.0) { "Amount must be greater than zero" }
        RepoCache.invalidateAll()
        val id = userIdProvider()
        val account = source.listAccounts(id).firstOrNull { it.id == accountId }
            ?: error("Choose a wallet you own")
        val entries by lazy { emptyList<TransactionRow>() }
        val rate = pickRate(source.listRates(id, account.currency, date), account.currency)
            ?: latestSnapshotRateToUsd(runCatching { source.listEntries(id) }.getOrDefault(entries), account.currency)
            ?: 1.0
        val direction = if (isDepositToGoal) "out" else "in"
        val label = if (isDepositToGoal) "Saved to $goalName" else "Withdrawn from $goalName"
        val metadata = buildJsonObject {
            put("transfer", JsonPrimitive(true))
            put("savings_transfer", JsonPrimitive(true))
            put(
                "goalAllocations",
                kotlinx.serialization.json.JsonArray(
                    listOf(
                        buildJsonObject {
                            put("goalId", JsonPrimitive(goalId))
                            put("amount", JsonPrimitive(amount))
                        },
                    ),
                ),
            )
        }
        val row = source.insertEntry(
            TransactionInsert(
                userId = id,
                amount = CurrencySpec.quantize(amount, account.currency).toDouble(),
                direction = direction,
                currency = account.currency,
                fxRateToUsd = rate,
                date = date,
                description = label,
                accountId = accountId,
                metadata = metadata,
            ),
        )
        buildTransactionItems(listOf(row), emptyList()).first()
    }

    /** Logs a direct wallet expense (used by Bills Pay and Subscriptions Log Pay). */
    suspend fun createWalletPayment(
        accountId: String,
        amount: Double,
        description: String,
        date: String = LocalDate.now().toString(),
        categoryId: String? = null,
        notes: String? = null,
        metadata: JsonObject = JsonObject(emptyMap()),
    ): Result<TransactionItem> = runCatching {
        require(amount > 0.0) { "Amount must be greater than zero" }
        RepoCache.invalidateAll()
        val id = userIdProvider()
        val account = source.listAccounts(id).firstOrNull { it.id == accountId }
            ?: error("Choose a wallet you own")
        val entries by lazy { emptyList<TransactionRow>() }
        val rate = pickRate(source.listRates(id, account.currency, date), account.currency)
            ?: latestSnapshotRateToUsd(runCatching { source.listEntries(id) }.getOrDefault(entries), account.currency)
            ?: 1.0
        val row = source.insertEntry(
            TransactionInsert(
                userId = id,
                amount = CurrencySpec.quantize(amount, account.currency).toDouble(),
                direction = "out",
                currency = account.currency,
                fxRateToUsd = rate,
                date = date,
                description = description.trim().ifBlank { "Payment" },
                notes = notes?.takeIf { it.isNotBlank() },
                accountId = accountId,
                categoryId = categoryId,
                metadata = metadata,
            ),
        )
        buildTransactionItems(listOf(row), emptyList()).first()
    }

    /**
     * Own-account transfer as ONE transaction: a linked out/in pair
     * (`transfer_pair_id` both ways + `metadata.transfer=true`).
     * Supports cross-currency FX conversion via offline/stored rates plus manual destination override.
     */
    suspend fun createTransfer(input: TransferInput): Result<List<String>> = runCatching {
        RepoCache.invalidateAll()
        validateTransferInput(input.amount, input.fromAccountId, input.toAccountId, input.date, input.description, input.toAmount)
            ?.let { error(it) }
        val userId = userIdProvider()
        val accounts = source.listAccounts(userId)
        val from = accounts.firstOrNull { it.id == input.fromAccountId } ?: error("Choose a wallet you own")
        val to = accounts.firstOrNull { it.id == input.toAccountId } ?: error("Choose a wallet you own")
        val fromRate = pickRate(source.listRates(userId, from.currency, input.date), from.currency)
            ?: error("No exchange rate is available for ${from.currency} on ${input.date}")
        val toRate = pickRate(source.listRates(userId, to.currency, input.date), to.currency)
            ?: error("No exchange rate is available for ${to.currency} on ${input.date}")
        val sourceAmount = CurrencySpec.quantize(input.amount, from.currency).toDouble()
        val targetAmount = when {
            input.toAmount != null -> CurrencySpec.quantize(input.toAmount, to.currency).toDouble()
            from.currency == to.currency -> CurrencySpec.quantize(sourceAmount, to.currency).toDouble()
            else -> CurrencySpec.quantize(sourceAmount * (fromRate / toRate), to.currency).toDouble()
        }
        val marker = buildJsonObject {
            put("transfer", JsonPrimitive(true))
            if (from.currency != to.currency) {
                put("fx_source_amount", JsonPrimitive(sourceAmount))
                put("fx_source_currency", JsonPrimitive(from.currency))
                put("fx_target_amount", JsonPrimitive(targetAmount))
                put("fx_target_currency", JsonPrimitive(to.currency))
            }
        }
        val description = input.description.trim()
        val notes = input.notes?.takeIf { it.isNotBlank() }
        val outRow = source.insertEntry(
            TransactionInsert(
                userId = userId,
                amount = sourceAmount,
                direction = "out",
                currency = from.currency,
                fxRateToUsd = fromRate,
                date = input.date,
                description = description,
                notes = notes,
                accountId = from.id,
                metadata = marker,
            ),
        )
        val inRow = source.insertEntry(
            TransactionInsert(
                userId = userId,
                amount = targetAmount,
                direction = "in",
                currency = to.currency,
                fxRateToUsd = toRate,
                date = input.date,
                description = description,
                notes = notes,
                accountId = to.id,
                transferPairId = outRow.id,
                metadata = marker,
            ),
        )
        source.updateTransferPair(userId, outRow.id, inRow.id)
        listOf(outRow.id, inRow.id)
    }

    /** Always syncs edits across BOTH paired legs (`out` + `in`) of a wallet transfer. */
    suspend fun updateTransfer(primaryId: String, peerId: String?, input: TransferInput): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        validateTransferInput(input.amount, input.fromAccountId, input.toAccountId, input.date, input.description, input.toAmount)
            ?.let { error(it) }
        val userId = userIdProvider()
        val accounts = source.listAccounts(userId)
        val from = accounts.firstOrNull { it.id == input.fromAccountId } ?: error("Choose a wallet you own")
        val to = accounts.firstOrNull { it.id == input.toAccountId } ?: error("Choose a wallet you own")
        val fromRate = pickRate(source.listRates(userId, from.currency, input.date), from.currency)
            ?: error("No exchange rate is available for ${from.currency} on ${input.date}")
        val toRate = pickRate(source.listRates(userId, to.currency, input.date), to.currency)
            ?: error("No exchange rate is available for ${to.currency} on ${input.date}")
        val sourceAmount = CurrencySpec.quantize(input.amount, from.currency).toDouble()
        val targetAmount = when {
            input.toAmount != null -> CurrencySpec.quantize(input.toAmount, to.currency).toDouble()
            from.currency == to.currency -> CurrencySpec.quantize(sourceAmount, to.currency).toDouble()
            else -> CurrencySpec.quantize(sourceAmount * (fromRate / toRate), to.currency).toDouble()
        }
        val entries = source.listEntries(userId)
        val primary = entries.firstOrNull { it.id == primaryId } ?: error("Transfer entry not found")
        val resolvedPeerId = peerId ?: primary.transferPairId
            ?: entries.firstOrNull { it.transferPairId == primaryId }?.id
        val peer = resolvedPeerId?.let { pid -> entries.firstOrNull { it.id == pid } }
        val description = input.description.trim()
        val notes = input.notes?.takeIf { it.isNotBlank() }

        val outRow = when {
            primary.direction == "out" -> primary
            peer?.direction == "out" -> peer
            else -> primary
        }
        val inRow = when {
            peer == null -> null
            outRow.id == primary.id -> peer
            else -> primary
        }

        source.updateEntry(
            userId,
            outRow.id,
            TransactionUpdate(
                amount = sourceAmount,
                direction = "out",
                accountId = from.id,
                categoryId = null,
                currency = from.currency,
                fxRateToUsd = fromRate,
                date = input.date,
                description = description,
                notes = notes,
            ),
        )

        if (inRow != null) {
            source.updateEntry(
                userId,
                inRow.id,
                TransactionUpdate(
                    amount = targetAmount,
                    direction = "in",
                    accountId = to.id,
                    categoryId = null,
                    currency = to.currency,
                    fxRateToUsd = toRate,
                    date = input.date,
                    description = description,
                    notes = notes,
                ),
            )
        } else {
            val marker = buildJsonObject { put("transfer", JsonPrimitive(true)) }
            val createdIn = source.insertEntry(
                TransactionInsert(
                    userId = userId,
                    amount = targetAmount,
                    direction = "in",
                    currency = to.currency,
                    fxRateToUsd = toRate,
                    date = input.date,
                    description = description,
                    notes = notes,
                    accountId = to.id,
                    transferPairId = outRow.id,
                    metadata = marker,
                ),
            )
            source.updateTransferPair(userId, outRow.id, createdIn.id)
        }
        Unit
    }

    /** Soft delete (deleted_at) — automatically syncs BOTH paired transfer legs when `transfer_pair_id` is set. */
    suspend fun softDelete(id: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val now = Instant.now().toString()
        val entries = runCatching { source.listEntries(userId) }.getOrDefault(emptyList())
        val target = entries.firstOrNull { it.id == id }
        val siblingId = target?.transferPairId ?: entries.firstOrNull { it.transferPairId == id }?.id
        source.setDeletedAt(userId, id, now)
        if (!siblingId.isNullOrBlank() && siblingId != id) {
            source.setDeletedAt(userId, siblingId, now)
        }
        Unit
    }

    suspend fun restore(id: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val entries = runCatching { source.listEntries(userId) }.getOrDefault(emptyList())
        val target = entries.firstOrNull { it.id == id }
        val siblingId = target?.transferPairId ?: entries.firstOrNull { it.transferPairId == id }?.id
        source.setDeletedAt(userId, id, null)
        if (!siblingId.isNullOrBlank() && siblingId != id) {
            source.setDeletedAt(userId, siblingId, null)
        }
        Unit
    }

    /** Full-row edit through the same validators/FX rules as [create]. */
    suspend fun update(id: String, input: TransactionInput): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        validateTransactionInput(input.description, input.amount, input.accountId, input.date, input.direction)
            ?.let { error(it) }
        val userId = userIdProvider()
        val account = source.listAccounts(userId).firstOrNull { it.id == input.accountId }
            ?: error("Choose a wallet you own")
        val rate = pickRate(source.listRates(userId, account.currency, input.date), account.currency)
            ?: error("No exchange rate is available for ${account.currency} on ${input.date}")
        source.updateEntry(
            userId,
            id,
            TransactionUpdate(
                amount = CurrencySpec.quantize(input.amount, account.currency).toDouble(),
                direction = input.direction,
                accountId = input.accountId,
                categoryId = input.categoryId,
                currency = account.currency,
                fxRateToUsd = rate,
                date = input.date,
                description = input.description.trim(),
                notes = input.notes?.takeIf { it.isNotBlank() },
            ),
        )
        Unit
    }

    suspend fun saveReceiptFromUri(context: Context, uri: Uri): Result<SavedLocalMedia> =
        AttachmentStorageService.saveLocalPickerUri(context, uri, prefix = "tx_rcpt")

    suspend fun attachReceiptToTransaction(
        transactionId: String,
        localPath: String,
        mimeType: String,
        bytes: Long,
    ): Result<AttachmentRow?> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        source.deleteTransactionAttachments(userId, transactionId)
        source.insertTransactionAttachment(
            AttachmentInsert(
                userId = userId,
                folder = "transactions",
                publicId = "tx_${transactionId.take(8)}",
                url = localPath,
                resourceType = "image",
                mimeType = mimeType,
                bytes = bytes,
                entityType = "transaction",
                entityId = transactionId,
                storageProvider = "supabase",
                objectPath = null,
                visibility = "private",
            ),
        )
    }

    suspend fun removeReceiptFromTransaction(transactionId: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        source.deleteTransactionAttachments(userIdProvider(), transactionId)
    }
}

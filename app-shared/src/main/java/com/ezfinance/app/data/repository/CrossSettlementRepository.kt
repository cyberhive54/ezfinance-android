package com.ezfinance.app.data.repository

import com.ezfinance.app.data.local.LocalFinanceEngine
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.LedgerEntryInsert
import com.ezfinance.app.data.model.PaymentLegPrivateMetaRow
import com.ezfinance.app.data.model.PaymentLegRow
import com.ezfinance.app.data.model.SettlementAllocationRow
import com.ezfinance.app.data.model.SettlementBatchRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.TransactionInsert
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.LedgerPerspective
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

enum class RemainderPolicy(val wireName: String, val label: String) {
    UNALLOCATED("unallocated", "Keep unallocated remainder"),
    ADVANCE_CREDIT("advance_credit", "Record excess as advance credit"),
}

data class CrossDebtBucket(
    val id: String,
    val sourceKind: String, // "ledger_iou" | "group_net"
    val label: String,
    val currency: String,
    val openMinor: Long, // positive = they owe you; negative = you owe them
    val contactId: String? = null,
    val groupId: String? = null,
    val targetMemberKey: String? = null,
    val targetMemberId: String? = null,
    val ledgerEntryId: String? = null,
)

data class CrossSettlementPlanRequest(
    val counterpartyName: String,
    val contactId: String?,
    val buckets: List<CrossDebtBucket>,
    val allocationsMinorByBucketId: Map<String, Long>,
    val targetCurrency: String,
    val targetAmountMinor: Long,
    val sourceCurrency: String,
    val sourceAmountMinor: Long,
    val fxRate: BigDecimal = BigDecimal.ONE,
    val fxDirection: String = "source_to_target",
    val conversionDate: String = LocalDate.now().toString(),
    val fxFeeMinor: Long = 0L,
    val feeCurrency: String? = null,
    val method: String = "other",
    val accountId: String? = null,
    val linkWallet: Boolean = true,
    val remainderPolicy: RemainderPolicy = RemainderPolicy.UNALLOCATED,
    val notes: String? = null,
)

/**
 * 3-Tier Cross-Settlement Repository:
 * Tier 1: [SettlementBatchRow] (idempotency_key + atomic revert)
 * Tier 2: [PaymentLegRow] + owner-only [PaymentLegPrivateMetaRow] (exact FX & fee fields)
 * Tier 3: [SettlementAllocationRow] items generating concrete Ledger settlement entries, Group settlements,
 *         and optional paired wallet loan-transfer transactions.
 */
class CrossSettlementRepository(
    private val engineProvider: () -> LocalFinanceEngine = { OfflineRuntime.engine },
    private val userIdProvider: () -> String = { OfflineRuntime.resolveUserId("Sign in to settle balances") },
    private val nowProvider: () -> String = { Instant.now().toString() },
) {
    suspend fun loadOpenBuckets(contactId: String? = null): Result<List<CrossDebtBucket>> = runCatching {
        val engine = engineProvider()
        val userId = userIdProvider()
        val contacts = engine.listContacts(userId).associateBy { it.id }
        val buckets = mutableListOf<CrossDebtBucket>()

        // 1. Confirmed direct Ledger IOUs grouped per (contact, currency)
        val ledgerRows = engine.listLedgerEntriesForViewer(userId)
            .filter { it.deletedAt == null && !LedgerPerspective.isDisputed(it) }
            .filter { contactId == null || it.contactId == contactId }
        for ((cid, rows) in ledgerRows.groupBy { it.contactId }) {
            if (cid.isNullOrBlank()) continue
            val cName = contacts[cid]?.name ?: "Contact"
            val perCur = LedgerPerspective.computeContactCurrencyBalances(rows, userId)
            for ((cur, bal) in perCur) {
                if (bal.confirmedMinor != 0L) {
                    val sampleEntryId = rows.firstOrNull { it.currency.equals(cur, ignoreCase = true) }?.id
                    buckets += CrossDebtBucket(
                        id = "ledger_${cid}_$cur",
                        sourceKind = "ledger_iou",
                        label = "$cName · Direct Ledger ($cur)",
                        currency = cur,
                        openMinor = bal.confirmedMinor,
                        contactId = cid,
                        ledgerEntryId = sampleEntryId,
                    )
                }
            }
        }

        // 2. Open Split Group nets where viewer owes or is owed
        val groups = engine.listGroups(userId).filter { it.deletedAt == null }
        if (groups.isNotEmpty()) {
            val gIds = groups.map { it.id }
            val members = engine.listGroupMembers(gIds)
            val memberMaps = engine.listGroupMemberMaps(userId).associateBy { it.groupMemberId }
            val summaries = buildGroupSummaries(
                groups = groups,
                expenses = engine.listSplitExpenses(gIds),
                shares = engine.listSplitShares(gIds),
                settlements = engine.listSettlements(gIds),
                userId = userId,
                membersByGroup = members.groupBy { it.groupId },
            )
            for (summary in summaries) {
                val gMembers = summary.members
                for (debt in summary.suggestions) {
                    if (debt.fromUserId != userId && debt.toUserId != userId) continue
                    val peerKey = if (debt.fromUserId == userId) debt.toUserId else debt.fromUserId
                    val peerMember = gMembers.firstOrNull { (it.userId ?: it.id) == peerKey }
                    val mappedContactId = peerMember?.let { memberMaps[it.id]?.localContactId }
                    if (contactId != null && mappedContactId != contactId) continue
                    val signedMinor = CurrencySpec.toMinorUnits(debt.amount, debt.currency) *
                        if (debt.toUserId == userId) 1L else -1L
                    if (signedMinor == 0L) continue
                    val peerLabel = peerMember?.displayName ?: contacts[mappedContactId]?.name ?: peerKey.take(8)
                    buckets += CrossDebtBucket(
                        id = "group_${summary.id}_${peerKey}_${debt.currency}",
                        sourceKind = "group_net",
                        label = "${summary.name} · $peerLabel (${debt.currency})",
                        currency = debt.currency,
                        openMinor = signedMinor,
                        contactId = mappedContactId,
                        groupId = summary.id,
                        targetMemberKey = peerKey,
                        targetMemberId = peerMember?.id,
                    )
                }
            }
        }
        buckets
    }

    suspend fun applyBatch(plan: CrossSettlementPlanRequest): Result<SettlementBatchRow> = runCatching {
        val engine = engineProvider()
        val userId = userIdProvider()
        val now = nowProvider()
        val targetCur = plan.targetCurrency.uppercase()
        val sourceCur = plan.sourceCurrency.uppercase()
        require(plan.targetAmountMinor > 0L && plan.sourceAmountMinor > 0L) {
            "Settlement payment amount must be greater than zero"
        }

        val selectedBuckets = plan.buckets.mapNotNull { b ->
            val alloc = plan.allocationsMinorByBucketId[b.id] ?: 0L
            if (alloc > 0L) b to alloc else null
        }
        require(selectedBuckets.isNotEmpty()) { "Allocate payment to at least one debt bucket" }

        val totalAllocatedMinor = selectedBuckets.sumOf { it.second }
        require(totalAllocatedMinor <= plan.targetAmountMinor) {
            "Allocated total cannot exceed payment target amount"
        }
        val remainderMinor = plan.targetAmountMinor - totalAllocatedMinor

        val batchId = UUID.randomUUID().toString()
        val legId = UUID.randomUUID().toString()

        val payingOutToPeer = selectedBuckets.first().first.openMinor < 0L
        val payerRef = if (payingOutToPeer) userId else (plan.contactId ?: "peer")
        val payeeRef = if (payingOutToPeer) (plan.contactId ?: "peer") else userId

        val batch = SettlementBatchRow(
            id = batchId,
            idempotencyKey = UUID.randomUUID().toString(),
            userId = userId,
            status = "applied",
            date = plan.conversionDate,
            notes = plan.notes?.takeIf { it.isNotBlank() },
            createdAt = now,
            updatedAt = now,
        )

        val leg = PaymentLegRow(
            id = legId,
            batchId = batchId,
            payerRef = payerRef,
            payeeRef = payeeRef,
            sourceAmountMinor = plan.sourceAmountMinor,
            sourceCurrency = sourceCur,
            targetAmountMinor = plan.targetAmountMinor,
            targetCurrency = targetCur,
            fxRate = plan.fxRate.stripTrailingZeros().toPlainString(),
            fxDirection = plan.fxDirection,
            conversionDate = plan.conversionDate,
            fxFeeMinor = plan.fxFeeMinor,
            feeCurrency = plan.feeCurrency?.takeIf { it.isNotBlank() },
            method = plan.method,
            remainderMinor = remainderMinor,
            remainderPolicy = plan.remainderPolicy.wireName,
        )

        val createdLedgerEntries = mutableListOf<LedgerEntryInsert>()
        val createdGroupSettlements = mutableListOf<SettlementRow>()
        val createdWalletEntries = mutableListOf<TransactionInsert>()
        val allocations = mutableListOf<SettlementAllocationRow>()

        val ledgerRate = pickRate(engine.listRatesForCurrency(userId, targetCur, plan.conversionDate), targetCur) ?: 1.0
        val sourceRate = pickRate(engine.listRatesForCurrency(userId, sourceCur, plan.conversionDate), sourceCur) ?: 1.0

        for ((bucket, allocMinor) in selectedBuckets) {
            val allocAmt = CurrencySpec.fromMinorUnitsDouble(allocMinor, bucket.currency)
            if (bucket.sourceKind == "ledger_iou") {
                val settleDir = if (bucket.openMinor > 0L) "out" else "in"
                val ledgerInsert = LedgerEntryInsert(
                    userId = userId,
                    contactId = bucket.contactId,
                    direction = settleDir,
                    amount = allocAmt,
                    currency = bucket.currency,
                    fxRateToUsd = pickRate(engine.listRatesForCurrency(userId, bucket.currency, plan.conversionDate), bucket.currency) ?: ledgerRate,
                    date = plan.conversionDate,
                    description = "Batch Settle · ${plan.counterpartyName}",
                    notes = plan.notes,
                    metadata = JsonObject(mapOf("settlement" to JsonPrimitive(true), "batch_id" to JsonPrimitive(batchId))),
                    amountMinor = allocMinor,
                    settlementBatchId = batchId,
                )
                createdLedgerEntries += ledgerInsert
                allocations += SettlementAllocationRow(
                    id = UUID.randomUUID().toString(),
                    legId = legId,
                    targetLedgerEntryId = bucket.ledgerEntryId,
                    allocatedAmountMinor = allocMinor,
                )
            } else if (bucket.sourceKind == "group_net" && bucket.groupId != null) {
                val fromUser = if (bucket.openMinor < 0L) userId else (bucket.targetMemberKey ?: "member")
                val toUser = if (bucket.openMinor < 0L) (bucket.targetMemberKey ?: "member") else userId
                val settlementRow = SettlementRow(
                    id = UUID.randomUUID().toString(),
                    groupId = bucket.groupId,
                    fromUserId = fromUser,
                    toUserId = toUser,
                    amount = allocAmt,
                    currency = bucket.currency,
                    date = plan.conversionDate,
                    fromMemberId = if (bucket.openMinor > 0L) bucket.targetMemberId else null,
                    toMemberId = if (bucket.openMinor < 0L) bucket.targetMemberId else null,
                    amountMinor = allocMinor,
                    method = plan.method,
                    notes = plan.notes ?: "Cross-settlement batch",
                    settlementBatchId = batchId,
                    userId = userId,
                )
                createdGroupSettlements += settlementRow
                allocations += SettlementAllocationRow(
                    id = UUID.randomUUID().toString(),
                    legId = legId,
                    targetGroupId = bucket.groupId,
                    allocatedAmountMinor = allocMinor,
                    createdSettlementId = settlementRow.id,
                )
            }
        }

        // Advance credit if remainderPolicy == ADVANCE_CREDIT and remainderMinor > 0 and contactId != null
        if (plan.remainderPolicy == RemainderPolicy.ADVANCE_CREDIT && remainderMinor > 0L && plan.contactId != null) {
            val advDir = if (payingOutToPeer) "in" else "out"
            createdLedgerEntries += LedgerEntryInsert(
                userId = userId,
                contactId = plan.contactId,
                direction = advDir,
                amount = CurrencySpec.fromMinorUnitsDouble(remainderMinor, targetCur),
                currency = targetCur,
                fxRateToUsd = ledgerRate,
                date = plan.conversionDate,
                description = "Advance credit · ${plan.counterpartyName}",
                notes = plan.notes,
                amountMinor = remainderMinor,
                settlementBatchId = batchId,
            )
        }

        var walletTxId: String? = null
        val legPrivateMetas = mutableListOf<PaymentLegPrivateMetaRow>()
        if (plan.linkWallet && !plan.accountId.isNullOrBlank()) {
            val walletDir = if (payingOutToPeer) "out" else "in"
            createdWalletEntries += TransactionInsert(
                userId = userId,
                amount = CurrencySpec.fromMinorUnitsDouble(plan.sourceAmountMinor, sourceCur),
                direction = walletDir,
                source = "personal",
                accountId = plan.accountId,
                currency = sourceCur,
                fxRateToUsd = sourceRate,
                date = plan.conversionDate,
                description = "Cross-Settle · ${plan.counterpartyName}",
                notes = plan.notes,
                metadata = JsonObject(
                    mapOf(
                        "transfer" to JsonPrimitive(true),
                        "loan_transfer" to JsonPrimitive(true),
                        "settlement_batch_id" to JsonPrimitive(batchId),
                    ),
                ),
            )
            legPrivateMetas += PaymentLegPrivateMetaRow(
                legId = legId,
                ownerUserId = userId,
                accountId = plan.accountId,
                walletTxId = walletTxId,
                privateNotes = plan.notes,
                updatedAt = now,
            )
        }

        RepoCache.invalidateAll()
        val applied = engine.applyCrossSettlementBatch(
            batch = batch,
            legs = listOf(leg),
            legPrivateMetas = legPrivateMetas,
            allocations = allocations,
            createdLedgerEntries = createdLedgerEntries,
            createdGroupSettlements = createdGroupSettlements,
            createdWalletEntries = createdWalletEntries,
        )
        OfflineRuntime.refreshStatsAsync()
        applied
    }

    suspend fun revertBatch(batchId: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        engineProvider().revertCrossSettlementBatch(userIdProvider(), batchId, nowProvider())
        OfflineRuntime.refreshStatsAsync()
    }

    companion object {
        fun convertMinorUnits(
            sourceMinor: Long,
            sourceCurrency: String,
            targetCurrency: String,
            fxRate: BigDecimal,
            fxDirection: String = "source_to_target",
        ): Long {
            val srcMajor = CurrencySpec.fromMinorUnits(sourceMinor, sourceCurrency)
            val rate = if (fxRate > BigDecimal.ZERO) fxRate else BigDecimal.ONE
            val targetMajor = if (fxDirection == "target_to_source") {
                srcMajor.divide(rate, MathContext(12, RoundingMode.HALF_UP))
            } else {
                srcMajor.multiply(rate, MathContext(12, RoundingMode.HALF_UP))
            }
            return CurrencySpec.toMinorUnits(targetMajor, targetCurrency)
        }
    }
}

package com.ezfinance.app.domain

import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.toLedgerEntry
import java.math.BigDecimal

/**
 * Pure perspective & dispute projection layer for Shared P2P Ledger entries.
 *
 * Canonical rule:
 * - On shared rows (`sharingScope == "shared"`), `creditorUserId` is the lender ("in" = owed to viewer)
 *   and `debtorUserId` is the borrower ("out" = viewer owes).
 * - On local rows (`sharingScope != "shared"`), legacy `row.direction` applies unchanged.
 * - Disputed rows (`disputeStatus == "disputed"`) remain visible in Recorded balances,
 *   while Confirmed balances and automatic settlement suggestions exclude them until resolved.
 */
object LedgerPerspective {

    fun isDisputed(row: TransactionRow): Boolean =
        row.disputeStatus.equals("disputed", ignoreCase = true)

    fun viewerDirection(row: TransactionRow, viewerUserId: String): String {
        if (!row.sharingScope.equals("shared", ignoreCase = true)) return row.direction
        return when (viewerUserId) {
            row.creditorUserId -> "in"
            row.debtorUserId -> "out"
            else -> row.direction
        }
    }

    fun toDomainForViewer(row: TransactionRow, viewerUserId: String, resolvedContactId: String? = row.contactId): LedgerEntry {
        val dir = viewerDirection(row, viewerUserId)
        return row.toLedgerEntry().copy(
            direction = dir,
            contactId = resolvedContactId,
        )
    }

    /**
     * Exact minor-unit Recorded vs. Confirmed balances for a single contact & currency.
     * Positive = they owe viewer; negative = viewer owes them.
     */
    data class ContactCurrencyBalances(
        val currency: String,
        val recordedMinor: Long,
        val confirmedMinor: Long,
        val disputedCount: Int,
    ) {
        val recordedAmount: BigDecimal get() = CurrencySpec.fromMinorUnits(recordedMinor, currency)
        val confirmedAmount: BigDecimal get() = CurrencySpec.fromMinorUnits(confirmedMinor, currency)
        val hasDisputes: Boolean get() = disputedCount > 0
    }

    fun computeContactCurrencyBalances(
        rows: List<TransactionRow>,
        viewerUserId: String,
    ): Map<String, ContactCurrencyBalances> {
        val live = rows.filter { it.source == "ledger" && it.deletedAt == null }
        val byCurrency = live.groupBy { it.currency.uppercase() }
        val result = LinkedHashMap<String, ContactCurrencyBalances>()
        for ((currency, currencyRows) in byCurrency) {
            var recorded = 0L
            var confirmed = 0L
            var disputed = 0
            for (row in currencyRows) {
                val minor = CurrencySpec.toMinorUnits(row.amount, currency)
                val signed = if (viewerDirection(row, viewerUserId) == "in") minor else -minor
                recorded += signed
                if (isDisputed(row)) {
                    disputed++
                } else {
                    confirmed += signed
                }
            }
            result[currency] = ContactCurrencyBalances(
                currency = currency,
                recordedMinor = recorded,
                confirmedMinor = confirmed,
                disputedCount = disputed,
            )
        }
        return result
    }
}

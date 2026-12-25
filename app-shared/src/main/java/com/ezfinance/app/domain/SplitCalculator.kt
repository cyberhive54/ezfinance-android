package com.ezfinance.app.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

enum class SplitMode(val wireName: String, val label: String) {
    EQUAL("equal", "Equal"),
    EXACT("exact", "Exact"),
    PERCENT("percent", "Percent"),
    SHARES("shares", "Shares"),
    ;

    companion object {
        fun fromWire(value: String?): SplitMode =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) } ?: EQUAL
    }
}

data class PayerContribution(
    val memberId: String,
    val paidAmount: BigDecimal,
)

data class ComputedSplitShare(
    val memberId: String,
    val shareMinor: Long,
    val paidMinor: Long,
    val shareAmount: BigDecimal,
    val paidAmount: BigDecimal,
)

data class SplitCalculationRequest(
    val totalAmount: BigDecimal,
    val currency: String,
    val mode: SplitMode,
    val includedMemberIds: List<String>,
    val payers: List<PayerContribution>,
    val exactAmounts: Map<String, BigDecimal> = emptyMap(),
    val percentages: Map<String, BigDecimal> = emptyMap(),
    val shareWeights: Map<String, BigDecimal> = emptyMap(),
)

/**
 * Exact BigDecimal + integer minor-unit SplitCalculator supporting:
 * Equal, Exact, Percent, Shares, and Multi-Payer splits.
 *
 * Guarantees exact conservation:
 * - sum(shareMinor) == totalMinor
 * - sum(paidMinor) == totalMinor
 */
object SplitCalculator {

    private val MC = MathContext(18, RoundingMode.HALF_UP)

    fun calculate(request: SplitCalculationRequest): Result<List<ComputedSplitShare>> = runCatching {
        val currency = request.currency.uppercase()
        val totalMinor = CurrencySpec.toMinorUnits(request.totalAmount, currency)
        require(totalMinor > 0L) { "Expense amount must be greater than zero" }

        val included = request.includedMemberIds.distinct()
        require(included.isNotEmpty()) { "Select at least one member to include in the split" }

        val paidByMember = LinkedHashMap<String, Long>()
        for (payer in request.payers) {
            val paidMinor = CurrencySpec.toMinorUnits(payer.paidAmount, currency)
            require(paidMinor >= 0L) { "Paid amount cannot be negative" }
            if (paidMinor > 0L) {
                paidByMember[payer.memberId] = (paidByMember[payer.memberId] ?: 0L) + paidMinor
            }
        }
        val totalPaidMinor = paidByMember.values.sum()
        require(totalPaidMinor == totalMinor) {
            val expected = CurrencySpec.fromMinorUnits(totalMinor, currency).toPlainString()
            val actual = CurrencySpec.fromMinorUnits(totalPaidMinor, currency).toPlainString()
            "Payer amounts ($actual $currency) must equal total expense ($expected $currency)"
        }

        val allParticipants = (included + paidByMember.keys).distinct()
        val shareByMember: Map<String, Long> = when (request.mode) {
            SplitMode.EQUAL -> allocateEqual(totalMinor, included, paidByMember.keys)
            SplitMode.EXACT -> allocateExact(totalMinor, currency, included, request.exactAmounts)
            SplitMode.PERCENT -> allocateByWeights(
                totalMinor = totalMinor,
                members = included,
                weights = included.associateWith { request.percentages[it] ?: BigDecimal.ZERO },
                requiredSum = BigDecimal("100"),
                sumLabel = "Percentages must total 100%",
            )
            SplitMode.SHARES -> allocateByWeights(
                totalMinor = totalMinor,
                members = included,
                weights = included.associateWith { request.shareWeights[it] ?: BigDecimal.ONE },
                requiredSum = null,
                sumLabel = "Total share weights must be greater than zero",
            )
        }

        allParticipants.map { memberId ->
            val shareMinor = shareByMember[memberId] ?: 0L
            val paidMinor = paidByMember[memberId] ?: 0L
            ComputedSplitShare(
                memberId = memberId,
                shareMinor = shareMinor,
                paidMinor = paidMinor,
                shareAmount = CurrencySpec.fromMinorUnits(shareMinor, currency),
                paidAmount = CurrencySpec.fromMinorUnits(paidMinor, currency),
            )
        }
    }

    private fun allocateEqual(
        totalMinor: Long,
        included: List<String>,
        payerIds: Set<String>,
    ): Map<String, Long> {
        val count = included.size.toLong()
        val base = totalMinor / count
        val remainder = (totalMinor % count).toInt()
        // Deterministic ordering: payers first (preserves primary-payer remainder rule), then remaining members.
        val order = included.sortedBy { if (it in payerIds) 0 else 1 }
        val result = LinkedHashMap<String, Long>(included.size)
        for (member in included) {
            result[member] = base
        }
        for (i in 0 until remainder) {
            val recipient = order[i]
            result[recipient] = (result[recipient] ?: 0L) + 1L
        }
        return result
    }

    private fun allocateExact(
        totalMinor: Long,
        currency: String,
        included: List<String>,
        exactAmounts: Map<String, BigDecimal>,
    ): Map<String, Long> {
        val result = LinkedHashMap<String, Long>(included.size)
        var sumMinor = 0L
        for (member in included) {
            val raw = exactAmounts[member] ?: BigDecimal.ZERO
            val minor = CurrencySpec.toMinorUnits(raw, currency)
            require(minor >= 0L) { "Exact share amounts cannot be negative" }
            result[member] = minor
            sumMinor += minor
        }
        require(sumMinor == totalMinor) {
            val expected = CurrencySpec.fromMinorUnits(totalMinor, currency).toPlainString()
            val actual = CurrencySpec.fromMinorUnits(sumMinor, currency).toPlainString()
            "Exact shares ($actual $currency) must equal total ($expected $currency)"
        }
        return result
    }

    /**
     * Hamilton (largest-remainder) integer minor-unit allocation for Percent and Shares modes.
     * Guarantees sum(allocatedMinor) == totalMinor cleanly for 0, 2, and 3 decimal currencies.
     */
    private fun allocateByWeights(
        totalMinor: Long,
        members: List<String>,
        weights: Map<String, BigDecimal>,
        requiredSum: BigDecimal?,
        sumLabel: String,
    ): Map<String, Long> {
        var totalWeight = BigDecimal.ZERO
        for (member in members) {
            val w = weights[member] ?: BigDecimal.ZERO
            require(w >= BigDecimal.ZERO) { "Split weights/percentages cannot be negative" }
            totalWeight = totalWeight.add(w)
        }
        require(totalWeight > BigDecimal.ZERO) { sumLabel }
        if (requiredSum != null) {
            val diff = totalWeight.subtract(requiredSum).abs()
            require(diff <= BigDecimal("0.01")) { sumLabel }
        }

        val totalBd = BigDecimal.valueOf(totalMinor)
        data class AllocationPart(val memberId: String, val floorMinor: Long, val remainder: BigDecimal, val index: Int)

        val parts = members.mapIndexed { index, memberId ->
            val weight = weights[memberId] ?: BigDecimal.ZERO
            val exact = totalBd.multiply(weight, MC).divide(totalWeight, MC)
            val floor = exact.toLong()
            val rem = exact.subtract(BigDecimal.valueOf(floor))
            AllocationPart(memberId, floor, rem, index)
        }

        val result = LinkedHashMap<String, Long>(members.size)
        var allocated = 0L
        for (p in parts) {
            result[p.memberId] = p.floorMinor
            allocated += p.floorMinor
        }

        val leftover = (totalMinor - allocated).toInt()
        if (leftover > 0) {
            val sorted = parts.sortedWith(
                compareByDescending<AllocationPart> { it.remainder }
                    .thenBy { it.index },
            )
            for (i in 0 until leftover) {
                val target = sorted[i].memberId
                result[target] = (result[target] ?: 0L) + 1L
            }
        }
        return result
    }
}

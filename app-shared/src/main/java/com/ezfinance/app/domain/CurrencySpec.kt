package com.ezfinance.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow

/**
 * Authoritative currency metadata, exact minor-unit quantization, unified rounding policy,
 * and minor-unit zero-balance rules used across calculations, persistence, JSON, and display.
 *
 * No scattered currency sets or hardcoded `* 100` math elsewhere in the codebase.
 */
object CurrencySpec {

    private val ZERO_DECIMAL_CURRENCIES = setOf(
        "JPY", "KRW", "VND", "CLP", "BIF", "DJF", "GNF", "ISK",
        "KMF", "PYG", "RWF", "UGX", "VUV", "XAF", "XOF", "XPF",
    )

    private val THREE_DECIMAL_CURRENCIES = setOf(
        "BHD", "IQD", "JOD", "KWD", "LYD", "OMR", "TND",
    )

    fun minorDigits(currency: String?): Int {
        val code = currency?.trim()?.uppercase().orEmpty()
        return when {
            code in ZERO_DECIMAL_CURRENCIES -> 0
            code in THREE_DECIMAL_CURRENCIES -> 3
            else -> 2
        }
    }

    fun minorFactor(currency: String?): Long =
        when (minorDigits(currency)) {
            0 -> 1L
            3 -> 1000L
            else -> 100L
        }

    /** Unified rounding policy: symmetric HALF_UP at currency minor-unit precision. */
    fun quantize(amount: BigDecimal, currency: String?): BigDecimal {
        val scale = minorDigits(currency)
        return amount.setScale(scale, RoundingMode.HALF_UP)
    }

    fun quantize(amount: Double, currency: String?): BigDecimal {
        if (!amount.isFinite()) return BigDecimal.ZERO.setScale(minorDigits(currency))
        return quantize(BigDecimal.valueOf(amount), currency)
    }

    fun toMinorUnits(amount: BigDecimal, currency: String?): Long {
        val scale = minorDigits(currency)
        return amount.setScale(scale, RoundingMode.HALF_UP)
            .movePointRight(scale)
            .longValueExact()
    }

    fun toMinorUnits(amount: Double, currency: String?): Long {
        if (!amount.isFinite()) return 0L
        return toMinorUnits(BigDecimal.valueOf(amount), currency)
    }

    fun fromMinorUnits(minorUnits: Long, currency: String?): BigDecimal {
        val scale = minorDigits(currency)
        return BigDecimal.valueOf(minorUnits, scale)
    }

    fun fromMinorUnitsDouble(minorUnits: Long, currency: String?): Double =
        fromMinorUnits(minorUnits, currency).toDouble()

    /**
     * Explicit zero-balance rule: quantize into integer minor units for [currency];
     * a balance is zero / settled strictly when minorUnits == 0L.
     */
    fun isZero(amount: BigDecimal, currency: String?): Boolean =
        toMinorUnits(amount, currency) == 0L

    fun isZero(amount: Double, currency: String?): Boolean =
        toMinorUnits(amount, currency) == 0L

    fun isNonZero(amount: Double, currency: String?): Boolean = !isZero(amount, currency)

    fun isNonZero(amount: BigDecimal, currency: String?): Boolean = !isZero(amount, currency)

    /** Display/legacy threshold equivalent to half a minor unit in [currency]. */
    fun halfMinorUnit(currency: String?): Double =
        0.5 / 10.0.pow(minorDigits(currency))

    fun parseDecimalOrNull(raw: String?): BigDecimal? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return runCatching { BigDecimal(cleaned) }.getOrNull()
    }

    fun toExactJsonString(amount: BigDecimal, currency: String?): String =
        quantize(amount, currency).toPlainString()

    fun toExactJsonString(amount: Double, currency: String?): String =
        quantize(amount, currency).toPlainString()
}

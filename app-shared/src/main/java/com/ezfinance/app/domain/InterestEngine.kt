package com.ezfinance.app.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Serializable
enum class InterestMode {
    @SerialName("none") NONE,
    @SerialName("simple") SIMPLE,
    @SerialName("compound") COMPOUND,
}

@Serializable
enum class CompoundingPeriod(val periodsPerYear: Int, val label: String) {
    @SerialName("daily") DAILY(365, "Daily"),
    @SerialName("monthly") MONTHLY(12, "Monthly"),
    @SerialName("quarterly") QUARTERLY(4, "Quarterly"),
    @SerialName("annual") ANNUAL(1, "Annual"),
}

@Serializable
data class InterestConfig(
    val mode: InterestMode = InterestMode.NONE,
    @SerialName("annual_rate_percent") val annualRatePercent: String = "0",
    val compounding: CompoundingPeriod = CompoundingPeriod.MONTHLY,
    @SerialName("start_date") val startDate: String = "",
)

data class InterestCalculation(
    val principal: BigDecimal,
    val accruedInterest: BigDecimal,
    val totalDue: BigDecimal,
    val daysElapsed: Long,
    val currency: String,
)

/**
 * Pure BigDecimal Simple Interest (SI) and Compound Interest (CI) calculator
 * quantized strictly by [CurrencySpec].
 */
object InterestEngine {

    private val MC = MathContext(18, RoundingMode.HALF_UP)
    private val HUNDRED = BigDecimal("100")
    private val DAYS_IN_YEAR = BigDecimal("365")

    fun calculate(
        principal: BigDecimal,
        currency: String,
        config: InterestConfig,
        asOfDate: String,
    ): InterestCalculation {
        val cleanPrincipal = CurrencySpec.quantize(principal.max(BigDecimal.ZERO), currency)
        val ratePercent = CurrencySpec.parseDecimalOrNull(config.annualRatePercent) ?: BigDecimal.ZERO
        if (config.mode == InterestMode.NONE || cleanPrincipal <= BigDecimal.ZERO || ratePercent <= BigDecimal.ZERO) {
            return InterestCalculation(
                principal = cleanPrincipal,
                accruedInterest = BigDecimal.ZERO.setScale(CurrencySpec.minorDigits(currency)),
                totalDue = cleanPrincipal,
                daysElapsed = 0L,
                currency = currency,
            )
        }

        val start = runCatching { LocalDate.parse(config.startDate.take(10)) }.getOrNull()
        val end = runCatching { LocalDate.parse(asOfDate.take(10)) }.getOrNull()
        val daysElapsed = if (start != null && end != null) ChronoUnit.DAYS.between(start, end).coerceAtLeast(0L) else 0L
        if (daysElapsed <= 0L) {
            return InterestCalculation(
                principal = cleanPrincipal,
                accruedInterest = BigDecimal.ZERO.setScale(CurrencySpec.minorDigits(currency)),
                totalDue = cleanPrincipal,
                daysElapsed = 0L,
                currency = currency,
            )
        }

        val rateDecimal = ratePercent.divide(HUNDRED, MC)
        val years = BigDecimal.valueOf(daysElapsed).divide(DAYS_IN_YEAR, MC)

        val rawInterest = when (config.mode) {
            InterestMode.NONE -> BigDecimal.ZERO
            InterestMode.SIMPLE -> cleanPrincipal.multiply(rateDecimal, MC).multiply(years, MC)
            InterestMode.COMPOUND -> {
                val n = BigDecimal.valueOf(config.compounding.periodsPerYear.toLong())
                val perPeriod = rateDecimal.divide(n, MC)
                val exactPeriods = n.multiply(years, MC)
                val wholePeriods = exactPeriods.toInt()
                val fracPeriod = exactPeriods.subtract(BigDecimal.valueOf(wholePeriods.toLong()), MC)
                val baseFactor = BigDecimal.ONE.add(perPeriod, MC)
                val compoundFactor = baseFactor.pow(wholePeriods, MC)
                    .multiply(BigDecimal.ONE.add(perPeriod.multiply(fracPeriod, MC), MC), MC)
                cleanPrincipal.multiply(compoundFactor.subtract(BigDecimal.ONE, MC), MC)
            }
        }

        val quantizedInterest = CurrencySpec.quantize(rawInterest.max(BigDecimal.ZERO), currency)
        val total = CurrencySpec.quantize(cleanPrincipal.add(quantizedInterest), currency)
        return InterestCalculation(
            principal = cleanPrincipal,
            accruedInterest = quantizedInterest,
            totalDue = total,
            daysElapsed = daysElapsed,
            currency = currency,
        )
    }
}

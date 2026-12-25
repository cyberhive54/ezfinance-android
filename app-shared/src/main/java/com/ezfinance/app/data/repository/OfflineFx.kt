package com.ezfinance.app.data.repository

import com.ezfinance.app.data.local.OfflineReferenceRates
import com.ezfinance.app.data.model.ExchangeRateRow
import kotlin.math.floor

enum class FxResolutionSource {
    IDENTITY,
    SNAPSHOT,
    CACHED_RATE,
    OFFLINE_FALLBACK,
    UNCONVERTED,
}

data class FxRateResolution(
    val rateToUsd: Double?,
    val source: FxResolutionSource,
)

data class UsdToCurrencyResolution(
    val rate: Double?,
    val source: FxResolutionSource,
)

data class DisplayCurrencyResolution(
    val currency: String,
    val displayRate: Double,
    val source: FxResolutionSource,
    val resolved: Boolean,
)

data class ConvertedAmount(
    val amount: Double?,
    val source: FxResolutionSource,
) {
    val usedOfflineFallback: Boolean
        get() = source == FxResolutionSource.OFFLINE_FALLBACK
}

object OfflineFxResolver {
    fun roundCents(value: Double): Double = floor(value * 100.0 + 0.5) / 100.0

    fun resolveToUsd(
        currency: String,
        entryFx: Double?,
        rates: List<ExchangeRateRow>,
        asOfDate: String? = null,
        useOfflineFallback: Boolean = false,
    ): FxRateResolution {
        val code = currency.trim().uppercase()
        if (code == "USD") return FxRateResolution(1.0, FxResolutionSource.IDENTITY)
        if (entryFx != null && entryFx > 0.0) {
            return FxRateResolution(entryFx, FxResolutionSource.SNAPSHOT)
        }
        val matchingRate = bestRateToUsd(code, rates, asOfDate)
        if (matchingRate != null && matchingRate > 0.0) {
            return FxRateResolution(matchingRate, FxResolutionSource.CACHED_RATE)
        }
        if (useOfflineFallback) {
            val refUsdToCur = OfflineReferenceRates.usdToCurrencyOrNull(code)
            if (refUsdToCur != null && refUsdToCur > 0.0) {
                return FxRateResolution(1.0 / refUsdToCur, FxResolutionSource.OFFLINE_FALLBACK)
            }
        }
        return FxRateResolution(null, FxResolutionSource.UNCONVERTED)
    }

    fun resolveUsdToCurrency(
        targetCurrency: String,
        rates: List<ExchangeRateRow>,
        asOfDate: String? = null,
        useOfflineFallback: Boolean = false,
    ): UsdToCurrencyResolution {
        val code = targetCurrency.trim().uppercase()
        if (code == "USD") return UsdToCurrencyResolution(1.0, FxResolutionSource.IDENTITY)
        val cached = bestUsdToCurrency(code, rates, asOfDate)
        if (cached != null && cached > 0.0) {
            return UsdToCurrencyResolution(cached, FxResolutionSource.CACHED_RATE)
        }
        if (useOfflineFallback) {
            val ref = OfflineReferenceRates.usdToCurrencyOrNull(code)
            if (ref != null && ref > 0.0) {
                return UsdToCurrencyResolution(ref, FxResolutionSource.OFFLINE_FALLBACK)
            }
        }
        return UsdToCurrencyResolution(null, FxResolutionSource.UNCONVERTED)
    }

    fun resolveDisplayCurrency(
        requestedCurrency: String,
        rates: List<ExchangeRateRow>,
        useOfflineFallback: Boolean = false,
    ): DisplayCurrencyResolution {
        val code = requestedCurrency.trim().uppercase().ifBlank { "USD" }
        if (code == "USD") {
            return DisplayCurrencyResolution("USD", 1.0, FxResolutionSource.IDENTITY, resolved = true)
        }
        val res = resolveUsdToCurrency(code, rates, asOfDate = null, useOfflineFallback = useOfflineFallback)
        return if (res.rate != null && res.rate > 0.0) {
            DisplayCurrencyResolution(code, res.rate, res.source, resolved = true)
        } else {
            DisplayCurrencyResolution("USD", 1.0, FxResolutionSource.UNCONVERTED, resolved = false)
        }
    }

    fun convertAmount(
        amount: Double,
        currency: String,
        entryFx: Double?,
        rates: List<ExchangeRateRow>,
        displayCurrency: String,
        asOfDate: String? = null,
        useOfflineFallback: Boolean = false,
    ): ConvertedAmount {
        val from = currency.trim().uppercase()
        val to = displayCurrency.trim().uppercase()
        if (from == to) return ConvertedAmount(roundCents(amount), FxResolutionSource.IDENTITY)

        val toUsd = resolveToUsd(from, entryFx, rates, asOfDate, useOfflineFallback)
        val rateToUsd = toUsd.rateToUsd ?: return ConvertedAmount(null, FxResolutionSource.UNCONVERTED)
        val usdAmount = amount * rateToUsd
        if (to == "USD") return ConvertedAmount(roundCents(usdAmount), toUsd.source)

        val fromUsd = resolveUsdToCurrency(to, rates, asOfDate, useOfflineFallback)
        val usdToTarget = fromUsd.rate ?: return ConvertedAmount(null, FxResolutionSource.UNCONVERTED)
        val combinedSource = if (
            toUsd.source == FxResolutionSource.OFFLINE_FALLBACK ||
            fromUsd.source == FxResolutionSource.OFFLINE_FALLBACK
        ) {
            FxResolutionSource.OFFLINE_FALLBACK
        } else {
            FxResolutionSource.CACHED_RATE
        }
        return ConvertedAmount(roundCents(usdAmount * usdToTarget), combinedSource)
    }

    private fun bestRateToUsd(
        currency: String,
        rates: List<ExchangeRateRow>,
        asOfDate: String?,
    ): Double? {
        val eligible = if (asOfDate.isNullOrBlank()) rates else rates.filter { it.asOf <= asOfDate }
        val candidates = eligible.mapNotNull { row ->
            val from = row.fromCurrency.trim().uppercase()
            val to = row.toCurrency.trim().uppercase()
            val rateToUsd = when {
                from == currency && to == "USD" && row.rate > 0.0 -> row.rate
                from == "USD" && to == currency && row.rate > 0.0 -> 1.0 / row.rate
                else -> null
            } ?: return@mapNotNull null
            row to rateToUsd
        }
        return candidates
            .maxWithOrNull(compareBy<Pair<ExchangeRateRow, Double>> { it.first.source == "manual" }.thenBy { it.first.asOf })
            ?.second
    }

    private fun bestUsdToCurrency(
        currency: String,
        rates: List<ExchangeRateRow>,
        asOfDate: String?,
    ): Double? {
        val eligible = if (asOfDate.isNullOrBlank()) rates else rates.filter { it.asOf <= asOfDate }
        val candidates = eligible.mapNotNull { row ->
            val from = row.fromCurrency.trim().uppercase()
            val to = row.toCurrency.trim().uppercase()
            val usdToCur = when {
                from == "USD" && to == currency && row.rate > 0.0 -> row.rate
                from == currency && to == "USD" && row.rate > 0.0 -> 1.0 / row.rate
                else -> null
            } ?: return@mapNotNull null
            row to usdToCur
        }
        return candidates
            .maxWithOrNull(compareBy<Pair<ExchangeRateRow, Double>> { it.first.source == "manual" }.thenBy { it.first.asOf })
            ?.second
    }
}

fun buildCurrencyOptions(
    defaultCurrency: String,
    walletCurrencies: List<String> = emptyList(),
    extraCurrencies: List<String> = emptyList(),
): List<String> = (
    listOf(defaultCurrency, "USD", "INR", "EUR", "GBP") +
        walletCurrencies +
        extraCurrencies +
        OfflineReferenceRates.usdToCurrency.keys
    )
    .map { it.trim().uppercase() }
    .filter { it.length == 3 }
    .distinct()

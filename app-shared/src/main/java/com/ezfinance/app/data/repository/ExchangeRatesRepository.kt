package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.ExchangeRateInsert
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.data.model.ExchangeRateRow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate

data class FrankfurterSnapshot(val date: String, val rates: Map<String, Double>)

/** Parses api.frankfurter.app `/latest` / `/{date}` payloads (base USD). */
fun parseFrankfurter(jsonText: String): FrankfurterSnapshot {
    val root = Json.parseToJsonElement(jsonText).jsonObject
    val date = root["date"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        ?: error("Frankfurter response had no date")
    val ratesElement = root["rates"]?.jsonObject ?: error("Frankfurter response had no rates")
    val rates = ratesElement.mapValues { (_, value) ->
        value.jsonPrimitive.doubleOrNull ?: error("Frankfurter rate was not a number")
    }
    return FrankfurterSnapshot(date = date, rates = rates)
}

fun validateManualRate(from: String, to: String, date: String, rate: Double): String? {
    val fromCode = from.trim().uppercase()
    val toCode = to.trim().uppercase()
    val codeOk = Regex("[A-Z]{3}")
    return when {
        !codeOk.matches(fromCode) || !codeOk.matches(toCode) -> "Choose two currency codes."
        fromCode == toCode -> "Choose two different currencies."
        runCatching { LocalDate.parse(date.trim()) }.isFailure -> "Choose the date this rate applies to."
        rate.isNaN() || rate.isInfinite() || rate <= 0.0 -> "Enter a positive rate."
        else -> null
    }
}

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface ExchangeDataSource {
    suspend fun listRates(userId: String): List<ExchangeRateRow>
    suspend fun insertRate(row: ExchangeRateInsert): ExchangeRateRow
    suspend fun upsertRates(userId: String, rows: List<ExchangeRateInsert>)
}

/** Frankfurter daily reference rates (ECB data, free, no key). */
interface FrankfurterSource {
    suspend fun fetchLatest(from: String, to: List<String>): Result<FrankfurterSnapshot>
}

/** Offline OSS build: daily online rate refresh is disabled; manual rates still work. */
class HttpFrankfurterSource : FrankfurterSource {
    override suspend fun fetchLatest(from: String, to: List<String>): Result<FrankfurterSnapshot> =
        Result.failure(
            IllegalStateException("Daily online exchange rates are not available in EZfinance Open. Add manual rates instead."),
        )
}

class ExchangeRatesRepository(
    private val source: ExchangeDataSource = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
        com.ezfinance.app.data.local.OfflineRuntime.exchangeDataSource()
    } else { com.ezfinance.app.data.local.OfflineRuntime.uninitializedDataSource() },
    private val frankfurter: FrankfurterSource =
        PlatformRuntime.backendOrNull()?.cloud?.frankfurterSource() ?: HttpFrankfurterSource(),
    private val userIdProvider: () -> String = {
        com.ezfinance.app.data.local.OfflineRuntime.resolveUserId("Sign in to view rates")
    },
) {
    suspend fun load(): Result<List<ExchangeRateRow>> = runCatching {
        source.listRates(userIdProvider()).sortedByDescending { it.asOf }
    }

    suspend fun saveManual(from: String, to: String, date: String, rate: Double): Result<ExchangeRateRow> =
        runCatching {
            validateManualRate(from, to, date, rate)?.let { error(it) }
            source.insertRate(
                ExchangeRateInsert(
                    userId = userIdProvider(),
                    fromCurrency = from.trim().uppercase(),
                    toCurrency = to.trim().uppercase(),
                    rate = rate,
                    asOf = LocalDate.parse(date.trim()).toString(),
                    source = "manual",
                ),
            )
        }

    /**
     * Web parity: refresh USD -> {default currency} (plus any extras) from
     * Frankfurter and cache per user. Manual rows for the same pair/date win
     * because the web resolver prefers source = manual; the unique key here
     * means an upsert would overwrite a manual row for the same day, so the
     * UI surfaces the count and manual entry stays a separate insert.
     */
    suspend fun refreshDaily(defaultCurrency: String, extra: List<String> = emptyList()): Result<Int> =
        runCatching {
            val userId = userIdProvider()
            val codes = (
                listOf("USD", defaultCurrency.trim().uppercase()) +
                    extra.map { it.trim().uppercase() }
                ).distinct().filter { it.isNotBlank() && it != "USD" }
            if (codes.isEmpty()) return@runCatching 0
            val snapshot = frankfurter.fetchLatest("USD", codes).getOrThrow()
            val rows = snapshot.rates.entries
                .filter { (code, rate) -> code != "USD" && rate > 0.0 }
                .map { (code, rate) ->
                    ExchangeRateInsert(userId, "USD", code, rate, snapshot.date, "frankfurter")
                }
            if (rows.isEmpty()) {
                0
            } else {
                source.upsertRates(userId, rows)
                rows.size
            }
        }
}

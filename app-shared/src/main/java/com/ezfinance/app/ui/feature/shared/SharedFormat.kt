package com.ezfinance.app.ui.feature.shared

import com.ezfinance.app.domain.CurrencySpec
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Currency
import java.util.Locale
import kotlin.math.pow

/**
 * Resolves the display currency symbol (e.g. `INR` -> `₹`, `USD` -> `$`, `EUR` -> `€`, `GBP` -> `£`)
 * deterministically from [SHARED_CURRENCIES] with a [java.util.Currency] fallback.
 * Never returns `"IN"` or `"INR"` when a real symbol exists.
 */
fun sharedCurrencySymbol(code: String?, locale: Locale = Locale.US): String {
    val clean = code?.trim()?.uppercase().orEmpty().ifBlank { "INR" }
    SHARED_CURRENCIES.firstOrNull { it.code.equals(clean, ignoreCase = true) }?.let {
        return it.symbol
    }
    val jdkSymbol = runCatching { Currency.getInstance(clean).getSymbol(locale) }.getOrNull()
    if (!jdkSymbol.isNullOrBlank() && jdkSymbol != clean) return jdkSymbol
    return clean
}

/**
 * Symbol-first money formatter for every screen in the Shared & Groups ecosystem:
 * - Always renders currency symbols (`₹131.67`, `$12.50`, `€9`, `¥1,200`) instead of ISO codes (`INR 131.67`).
 * - Respects zero-decimal currencies (`JPY`, `KRW`, `VND`, etc.) and 3-decimal currencies.
 * - Drops `.00` on whole amounts (`₹200` instead of `₹200.00`) while keeping meaningful decimals (`₹131.67`).
 */
fun sharedMoney(currency: String?, amount: Double): String {
    val code = currency?.trim()?.uppercase().orEmpty().ifBlank { "INR" }
    val sym = sharedCurrencySymbol(code)
    val digits = CurrencySpec.minorDigits(code)
    return formatSharedMoneyWithDigits(sym = sym, code = code, amount = amount, digits = digits)
}

internal fun formatSharedMoneyWithDigits(
    sym: String,
    code: String,
    amount: Double,
    digits: Int,
): String {
    val safeDigits = digits.coerceAtLeast(0)
    val safe = if (amount.isFinite()) amount else 0.0
    val absVal = kotlin.math.abs(safe)
    val threshold = 0.5 / 10.0.pow(safeDigits)
    val symbols = DecimalFormatSymbols(if (code == "INR") Locale("en", "IN") else Locale.US)
    val isWhole = kotlin.math.abs(absVal - kotlin.math.floor(absVal + 0.5)) < threshold
    val pattern = when {
        safeDigits == 0 || isWhole -> "#,##0"
        safeDigits == 2 -> "#,##0.00"
        else -> "#,##0.${"#".repeat(safeDigits)}"
    }
    val formatted = DecimalFormat(pattern, symbols).format(absVal)
    return if (safe < -threshold) "-$sym$formatted" else "$sym$formatted"
}

fun sharedMoney(currency: String?, amount: BigDecimal): String =
    sharedMoney(currency, amount.toDouble())

/** Formats a [java.time.LocalDate] and optional [java.time.LocalTime] for storage in `SplitExpenseRow.date`. */
fun formatExpenseDateTimeValue(date: java.time.LocalDate, time: java.time.LocalTime? = null): String =
    if (time == null) {
        date.toString()
    } else {
        "${date}T${String.format(Locale.US, "%02d:%02d", time.hour, time.minute)}"
    }

/** Parses `YYYY-MM-DD` or `YYYY-MM-DDTHH:mm...` safely into a [java.time.LocalDate]. */
fun parseExpenseDate(raw: String?): java.time.LocalDate =
    runCatching { java.time.LocalDate.parse(raw.orEmpty().trim().take(10)) }
        .getOrDefault(java.time.LocalDate.now())

/** Parses optional time component from `YYYY-MM-DDTHH:mm...`; returns null for date-only rows. */
fun parseExpenseTime(raw: String?): java.time.LocalTime? {
    val clean = raw.orEmpty().trim()
    val tIdx = clean.indexOf('T')
    if (tIdx < 0 || tIdx + 5 > clean.length) return null
    val timePart = clean.substring(tIdx + 1).take(5)
    return runCatching { java.time.LocalTime.parse(timePart) }.getOrNull()
}

/** Human-friendly date + optional time label, e.g. `Today, 20 Dec · 2:35 PM` or `15 Dec 2026`. */
fun formatExpenseDateTimeLabel(raw: String?, locale: Locale = Locale.getDefault()): String {
    val clean = raw.orEmpty().trim()
    if (clean.isBlank()) return "Recent"
    val parsedDate = runCatching { java.time.LocalDate.parse(clean.take(10)) }.getOrNull() ?: return clean
    val today = java.time.LocalDate.now()
    val datePart = when (parsedDate) {
        today -> "Today, ${parsedDate.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", locale))}"
        today.minusDays(1) -> "Yesterday, ${parsedDate.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", locale))}"
        else -> parsedDate.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", locale))
    }
    val timePart = parseExpenseTime(clean)?.format(
        java.time.format.DateTimeFormatter.ofPattern("h:mm a", locale),
    )
    return if (timePart != null) "$datePart · $timePart" else datePart
}

/** Compact time-only string (`2:35 PM`) when stored on the entry. */
fun formatExpenseShortTime(raw: String?, locale: Locale = Locale.getDefault()): String? =
    parseExpenseTime(raw)?.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", locale))


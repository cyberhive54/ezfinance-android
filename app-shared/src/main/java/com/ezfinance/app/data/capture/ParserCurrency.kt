package com.ezfinance.app.data.capture

import java.util.Locale

/**
 * Currency and amount catalog shared by the generic parser and bank profiles.
 * Broad ISO-code support is needed for international bank messages while keeping the
 * existing Indian symbol behavior.
 */
object ParserCurrencyCatalog {

    private data class CurrencyRule(
        val code: String,
        val patterns: List<String>,
    )

    private val RULES: List<CurrencyRule> = listOf(
        CurrencyRule("INR", listOf("""Rs\.?""", """INR""", """₹""")),
        CurrencyRule("USD", listOf("""USD""", """US\$""", """\$""")),
        CurrencyRule("EUR", listOf("""EUR""", """€""")),
        CurrencyRule("GBP", listOf("""GBP""", """£""")),
        CurrencyRule("JPY", listOf("""JPY""", """¥""")),
        CurrencyRule("AED", listOf("""AED""")),
        CurrencyRule("SAR", listOf("""SAR""")),
        CurrencyRule("QAR", listOf("""QAR""")),
        CurrencyRule("OMR", listOf("""OMR""")),
        CurrencyRule("EGP", listOf("""EGP""")),
        CurrencyRule("KES", listOf("""KES""", """KSh""")),
        CurrencyRule("TZS", listOf("""TZS""", """TSh""")),
        CurrencyRule("NGN", listOf("""NGN""", """₦""")),
        CurrencyRule("BDT", listOf("""BDT""", """৳""")),
        CurrencyRule("NPR", listOf("""NPR""", """रू""")),
        CurrencyRule("LKR", listOf("""LKR""")),
        CurrencyRule("THB", listOf("""THB""", """฿""")),
        CurrencyRule("PKR", listOf("""PKR""")),
        CurrencyRule("IRR", listOf("""IRR""")),
        CurrencyRule("TRY", listOf("""TRY""", """₺""")),
        CurrencyRule("RUB", listOf("""RUB""", """₽""")),
        CurrencyRule("BYN", listOf("""BYN""")),
        CurrencyRule("MZN", listOf("""MZN""")),
        CurrencyRule("ETB", listOf("""ETB""")),
        CurrencyRule("JOD", listOf("""JOD""")),
        CurrencyRule("COP", listOf("""COP""")),
        CurrencyRule("CZK", listOf("""CZK""", """Kč""")),
    )

    /** Ordered amount patterns (symbol/code before the amount). */
    val amountSymbols: List<Pair<Regex, String>> = buildList {
        for (rule in RULES) {
            for (pattern in rule.patterns) {
                val regex = Regex("""(?:$pattern)\s*[:.]?\s*([\d][\d,]*(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
                add(regex to rule.code)
            }
        }
    }

    private val CURRENCYLESS_AMOUNT_PATTERNS = listOf(
        Regex("""\bdebited\s+by\s+([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE) to "INR",
        Regex("""\btransaction\s+of\s+([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE) to "INR",
    )

    private fun parseAmount(raw: String): Double? = parseFlexibleAmount(raw)

    /** Finds the leftmost currency-tagged amount; falls back to currency-less debit/transaction forms. */
    fun leftmostAmount(text: String): CurrencyAmount? {
        var best: CurrencyAmount? = null
        for ((regex, code) in amountSymbols) {
            val match = regex.find(text) ?: continue
            val value = parseAmount(match.groupValues[1]) ?: continue
            if (best == null || match.range.first < best.index) {
                best = CurrencyAmount(value, match.range.first, code)
            }
        }
        for ((regex, code) in CURRENCYLESS_AMOUNT_PATTERNS) {
            val match = regex.find(text) ?: continue
            val value = parseAmount(match.groupValues[1]) ?: continue
            val fallbackCurrency = detectCurrency(text) ?: code
            if (best == null || match.range.first < best.index) {
                best = CurrencyAmount(value, match.range.first, fallbackCurrency)
            }
        }
        return best
    }

    /** Detects an explicit currency token in the body (leftmost wins). */
    fun detectCurrency(text: String): String? {
        var bestCode: String? = null
        var bestIndex = Int.MAX_VALUE
        for ((regex, code) in amountSymbols) {
            val match = regex.find(text) ?: continue
            if (match.range.first < bestIndex) {
                bestIndex = match.range.first
                bestCode = code
            }
        }
        // Suffix codes ("1,234.56 USD", "100.00 MZN") are uppercase-only to avoid
        // mistaking ordinary words (e.g. "try") for a currency.
        CODE_TOKEN.find(text)?.let { match ->
            if (match.range.first < bestIndex) {
                bestIndex = match.range.first
                bestCode = match.value
            }
        }
        return bestCode
    }

    private val CODE_TOKEN = Regex(
        """\b(?:${RULES.joinToString("|") { it.code }})\b"""
    )

    fun currencyOfAmount(text: String): String = detectCurrency(text) ?: "INR"

    fun formatCurrency(code: String): String = code.trim().uppercase(Locale.US).ifBlank { "INR" }
}

/** Parses Indian/Western and European decimal-comma amount captures. */
internal fun parseFlexibleAmount(raw: String): Double? {
    val s = raw.trim().replace(" ", "").replace("\u00A0", "")
    if (s.isEmpty()) return null
    s.toDoubleOrNull()?.let { return it }
    // Repeated dots without commas: "55.000.00" / "1.234.567" (thousands dots).
    if (s.count { it == '.' } > 1 && ',' !in s) {
        val lastDot = s.lastIndexOf('.')
        val tail = s.substring(lastDot + 1)
        return if (tail.length in 1..2) {
            (s.replace(".", "").dropLast(tail.length) + "." + tail).toDoubleOrNull()
        } else {
            s.replace(".", "").toDoubleOrNull()
        }
    }
    val lastComma = s.lastIndexOf(',')
    val lastDot = s.lastIndexOf('.')
    return when {
        lastComma >= 0 && lastDot >= 0 ->
            if (lastComma > lastDot) s.replace(".", "").replace(',', '.').toDoubleOrNull()
            else s.replace(",", "").toDoubleOrNull()
        lastComma >= 0 -> {
            val after = s.substringAfterLast(',')
            if (after.length in 1..2) s.replace(',', '.').toDoubleOrNull()
            else s.replace(",", "").toDoubleOrNull()
        }
        else -> null
    }
}

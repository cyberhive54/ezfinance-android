package com.ezfinance.app.ui.feature.onboarding

/**
 * Multi-step onboarding progression (pure, JVM-testable).
 * Every step supports jumping straight out via Skip so returning or power users
 * are never trapped.
 */
enum class OnboardingStep(val index: Int, val label: String) {
    WELCOME(0, "Welcome"),
    PROFILE_CURRENCY(1, "Currency"),
    APPEARANCE(2, "Appearance"),
    FIRST_WALLET(3, "Wallet"),
    READY(4, "Ready");

    fun next(): OnboardingStep = entries.getOrElse(index + 1) { READY }
    fun previous(): OnboardingStep = entries.getOrElse(index - 1) { WELCOME }
    val isFirst: Boolean get() = index == 0
    val isLast: Boolean get() = index == entries.lastIndex
}

data class CurrencyPreset(
    val code: String,
    val symbol: String,
    val name: String,
    val defaultLocale: String,
)

data class WalletTypePreset(
    val type: String,
    val label: String,
    val suggestedName: String,
)

object OnboardingPresets {
    val currencies: List<CurrencyPreset> = listOf(
        CurrencyPreset("INR", "₹", "Indian Rupee", "en-IN"),
        CurrencyPreset("USD", "$", "US Dollar", "en-US"),
        CurrencyPreset("EUR", "€", "Euro", "de-DE"),
        CurrencyPreset("GBP", "£", "British Pound", "en-GB"),
        CurrencyPreset("AED", "AED", "UAE Dirham", "en-AE"),
        CurrencyPreset("CAD", "CA$", "Canadian Dollar", "en-CA"),
        CurrencyPreset("AUD", "A$", "Australian Dollar", "en-AU"),
        CurrencyPreset("JPY", "¥", "Japanese Yen", "ja-JP"),
    )

    val walletTypes: List<WalletTypePreset> = listOf(
        WalletTypePreset("checking", "Bank", "Main Bank"),
        WalletTypePreset("cash", "Cash", "Cash Wallet"),
        WalletTypePreset("savings", "Savings", "Savings Account"),
        WalletTypePreset("credit", "Credit", "Credit Card"),
        WalletTypePreset("other", "UPI / Digital", "UPI Wallet"),
    )
}

/** Parses an optional opening balance field cleanly; empty text becomes 0.0. */
fun parseOpeningBalance(raw: String): Double? {
    val cleaned = raw.trim().replace(",", "")
    if (cleaned.isEmpty()) return 0.0
    return cleaned.toDoubleOrNull()
}

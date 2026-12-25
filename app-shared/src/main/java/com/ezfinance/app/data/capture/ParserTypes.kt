package com.ezfinance.app.data.capture

import java.util.Locale

/** Raw transaction type matching the legacy parser output; kept separately from app direction. */
enum class ParserTransactionType { EXPENSE, INCOME, INVESTMENT, TRANSFER, CREDIT, BALANCE_UPDATE }

data class ReportedAvailableCredit(
    val amount: Double,
    val currency: String,
)

data class CurrencyAmount(
    val amount: Double,
    val index: Int,
    val currency: String,
)

/**
 * Everything a bank profile or the generic template parser needs to decide a parse.
 * [source] is informational (sms_live, sms_backfill, notification, scan).
 */
data class ParserContext(
    val sender: String,
    val body: String,
    val packageName: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    val source: String = "",
) {
    val senderUpper: String get() = sender.trim().uppercase(Locale.US)

    val senderCore: String?
        get() = DLT_SENDER.find(senderUpper)?.groupValues?.get(2)
            ?: senderCandidates.firstOrNull { it in BANK_SMS_HEADERS }

    val verifiedBankName: String?
        get() = senderCandidates.firstNotNullOfOrNull { BANK_SMS_HEADERS[it] }

    /** DLT core and raw sender candidates used by profile matching. */
    val senderCandidates: Set<String> by lazy {
        val out = linkedSetOf<String>()
        val raw = sender.trim()
        if (raw.isNotBlank()) {
            out += raw.uppercase(Locale.US)
            if (raw.contains('.')) out += raw.lowercase(Locale.US)
        }
        DLT_SENDER.find(senderUpper)?.let { m -> out += m.groupValues[2] }
        out
    }

    companion object {
        private val DLT_SENDER = Regex("""^([A-Z]{2})-([A-Z0-9]{4,11})(?:-([STPG]))?$""")
    }
}

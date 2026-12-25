package com.ezfinance.app.data.capture

import java.util.Locale

/**
 * Own safety rules shared by the generic parser and bank profiles.
 *
 * These mirror the legacy non-transaction guards so every parser tier (profiles,
 * template parser, fallback) rejects the same messages. Only obvious
 * non-transactions are rejected globally; bank profiles can add their own
 * [BankProfile.rejectPatterns] / [BankProfile.futurePatterns].
 */
object ParserSafety {

    private val FAILURE_PATTERNS = listOf(
        Regex("""\b(?:declined|failed|unsuccessful|not\s+successful|rejected|cancelled|canceled)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:was|were)\s+not\s+(?:completed|processed|successful)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:could|can)\s*not\s+be\s+(?:completed|processed)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:returned\s+unpaid|dishonou?red|bounced)\b""", RegexOption.IGNORE_CASE),
    )

    private val SECURITY_PATTERNS = listOf(
        Regex("""\b(?:otp|one[-\s]?time\s+password|verification\s+code|security\s+code|passcode|mpin|cvv)\b""", RegexOption.IGNORE_CASE),
        Regex("""\byour\s+code\s+is\b""", RegexOption.IGNORE_CASE),
    )

    private val OPERATIONAL_PATTERNS = listOf(
        Regex("""\b(?:scheduled\s+maintenance|service\s+interruption|service\s+is\s+unavailable)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:terms\s+and\s+conditions\s+apply|exclusive\s+offer|cashback\s+offer)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:learn\s+more|click\s+here|shop\s+now|buy\s+now|claim\s+now)\b""", RegexOption.IGNORE_CASE),
    )

    private val PAYMENT_REQUEST_PATTERNS = listOf(
        Regex(
            """\b(?:has\s+requested|payment\s+request|collect\s+request|requesting\s+payment|requests\s+rs|ignore\s+if\s+already\s+paid|ignore\s+if\s+paid|have\s+received\s+payment)\b""",
            RegexOption.IGNORE_CASE,
        ),
    )

    private val ASBA_PATTERNS = listOf(
        Regex("""\basba\b""", RegexOption.IGNORE_CASE),
        Regex("""\bis\s+blocked\s+in\s+your\b""", RegexOption.IGNORE_CASE),
    )

    private val CONVERT_EMI_WORDS = Regex("""\bconvert\b""", RegexOption.IGNORE_CASE)
    private val EMI_DEBIT_VERB = Regex("""\b(?:debited|deducted|spent|charged|withdrawn)\b""", RegexOption.IGNORE_CASE)
    private val CONVERT_SPENT_OFFER = Regex(
        """\bconvert\s+(?:rs\.?|inr|₹)\s*[\d,]+(?:\.\d+)?\s+spent\b""",
        RegexOption.IGNORE_CASE,
    )

    private val CREDITED_TO_BENEFICIARY = Regex(
        """\bcredited\s+to\s+(?:the\s+)?beneficiary\b""",
        RegexOption.IGNORE_CASE,
    )

    /** Legacy skip-list: future debit intimations are never booked even if other verbs appear. */
    private val FUTURE_DEBIT_HARD = Regex(
        """\bwill\s+be\s+(?:auto[-\s]?debited|auto\s+debited|debited)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val UPCOMING_PATTERNS = listOf(
        Regex("""\b(?:will|would|shall)\s+be\s+(?:debited|deducted|auto[-\s]?debited|charged|credited)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:scheduled|expected)\s+to\s+be\s+(?:debited|credited)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:is\s+due|due\s+on|reminder\s*:|upcoming\s+mandate|mandate\s+set\s+for)\b""", RegexOption.IGNORE_CASE),
    )

    private val BILL_DUE_HARD = Regex(
        """\b(?:is\s+due|min(?:imum)?\s+amount\s+due|in\s+arrears|is\s+overdue)\b|\bpls\s+pay\b[^\n]{0,60}\bmin\s+of\b""",
        RegexOption.IGNORE_CASE,
    )

    private val DUE_ON = Regex("""\bdue\s+on\b""", RegexOption.IGNORE_CASE)

    private val CARD_BILL_PATTERNS = listOf(
        Regex("""\b(?:credit\s+card|monthly|billing|e-?)\s*statement\b""", RegexOption.IGNORE_CASE),
        Regex("""\bstatement\s+(?:is\s+|has\s+been\s+)?(?:generated|ready|available|due|period)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:total|min(?:imum)?)\s+(?:amount\s+)?due\b""", RegexOption.IGNORE_CASE),
        Regex("""\bbill\s+(?:has\s+been\s+)?generated\b""", RegexOption.IGNORE_CASE),
    )

    private val MANDATE_PATTERNS = listOf(
        Regex("""\b(?:e-?mandate|upi-?mandate)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bmandate\b[^\n]{0,60}\b(?:created|successfully\s+created|registered)\b""", RegexOption.IGNORE_CASE),
    )

    private val PROCESSED_PAYMENT_CUE = Regex(
        """\b(?:processed\s+successfully|payment\s+successful(?:ly)?)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val COMPLETED_MONEY_VERB = Regex(
        """\b(?:debited|deducted|credited|deposited|withdrawn|spent|received|transferred|sent|charged|used|refunded|reversed|paid|purchased)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun hasCompletedMoneyVerb(body: String): Boolean = COMPLETED_MONEY_VERB.containsMatchIn(body)

    fun isFailure(body: String): Boolean = FAILURE_PATTERNS.any { it.containsMatchIn(body) }

    fun isSecurityCode(body: String): Boolean = SECURITY_PATTERNS.any { it.containsMatchIn(body) }

    fun isOperationalNotice(body: String): Boolean = OPERATIONAL_PATTERNS.any { it.containsMatchIn(body) }

    fun isUpcoming(body: String): Boolean = UPCOMING_PATTERNS.any { it.containsMatchIn(body) }

    fun isCardBillOrStatement(body: String): Boolean = CARD_BILL_PATTERNS.any { it.containsMatchIn(body) }

    fun isMandateNotice(body: String): Boolean = MANDATE_PATTERNS.any { it.containsMatchIn(body) }

    private fun isConvertToEmiOffer(body: String): Boolean {
        if (!CONVERT_EMI_WORDS.containsMatchIn(body)) return false
        val mentionsEmi = body.contains("smartemi", ignoreCase = true) || body.contains("into emi", ignoreCase = true)
        if (!mentionsEmi) return false
        return !EMI_DEBIT_VERB.containsMatchIn(body) || CONVERT_SPENT_OFFER.containsMatchIn(body)
    }

    /** Global veto used before profile/template parsing. Mirrors the existing app safety contract. */
    fun isGlobalVeto(body: String): Boolean {
        if (isSpamOrStatement(body)) return true
        if (isHardRejectedBody(body)) return true
        // Failed/declined/statement messages are never booked even if a later clause contains
        // a verb such as "No amount has been debited".
        if (isFailure(body)) return true
        if (isCardBillOrStatement(body)) return true
        if (FUTURE_DEBIT_HARD.containsMatchIn(body)) return true
        if (PAYMENT_REQUEST_PATTERNS.any { it.containsMatchIn(body) }) return true
        if (ASBA_PATTERNS.any { it.containsMatchIn(body) }) return true
        if (CREDITED_TO_BENEFICIARY.containsMatchIn(body)) return true
        if (isConvertToEmiOffer(body)) return true
        if (BILL_DUE_HARD.containsMatchIn(body)) return true
        // A genuine payment may mention a due date; only skip "due on" without a completed verb.
        if (DUE_ON.containsMatchIn(body) && !hasCompletedMoneyVerb(body)) return true
        if (isMandateNotice(body) && !hasCompletedMoneyVerb(body) &&
            !PROCESSED_PAYMENT_CUE.containsMatchIn(body)
        ) return true
        if (isOperationalNotice(body)) return true
        if (isUpcomingOnly(body)) return true
        // Extra OTP wording not covered by the legacy regex list.
        if (isSecurityCode(body) && !hasCompletedMoneyVerb(body)) return true
        return false
    }

    /** A future/upcoming message is rejected only when no completed debit/credit verb is present. */
    fun isUpcomingOnly(body: String): Boolean =
        isUpcoming(body) && !hasCompletedMoneyVerb(stripFutureClauses(body))
}

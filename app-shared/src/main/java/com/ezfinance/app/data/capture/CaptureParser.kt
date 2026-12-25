package com.ezfinance.app.data.capture

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * On-device SMS/notification payment parser v2 (ordered pipeline).
 *
 * Pipeline (first match wins; order IS the safety):
 *  0. normalize -> 1. bound OTP -> 2. hard non-financial (failed/declined/promo/cheque...)
 *  -> 3. card bill -> 4. reversal -> 5. upcoming (tense-stripped) -> 6. credit
 *  -> 7. debit parse (amount post-mask, leftmost; direction anchored)
 *  -> 8. informational balance/limit -> 9. amount-only REVIEW.
 *
 * Amount search runs AFTER balance/limit clauses are masked to spaces (length preserved),
 * so a balance can never be booked as the transaction. Amounts are capped; over-cap
 * messages degrade to amount-only review, never a booking.
 *
 * Text-only: sender trust is decided by the app flow (SenderRegistry), not here.
 * Pure Kotlin: no Android imports, JVM-unit-testable.
 */
data class ParsedCapture(
    val amount: Double,
    /** "debit" (money out), "credit" (money in), or "" = amount-only, needs review. */
    val direction: String,
    val merchant: String? = null,
    val accountLast4: String? = null,
    val currency: String = "INR",
    val ref: String? = null,
    val balanceAfter: Double? = null,
    val categoryHint: String? = null,
    val confidence: String = "low",
    /** Per-field confidence 0-100: amount, direction, merchant, account, ref, balance, category, overall. */
    val confidences: Map<String, Int> = emptyMap(),
    /** Fields the review modal must ask the user for before saving. */
    val missing: List<String> = emptyList(),
    /** Optional type hint such as "transfer" when parser signals an inter-account transfer. */
    val suggestedKind: String? = null,
    // ── Extended parser contract (full parity with the legacy parser output) ──────────────
    val bankName: String? = null,
    val creditLimit: Double? = null,
    val isFromCard: Boolean = false,
    val fromAccount: String? = null,
    val toAccount: String? = null,
    val isMobileWallet: Boolean = false,
    val accountCurrency: String? = null,
    val reportedAvailableCredit: Double? = null,
    val reportedAvailableCreditCurrency: String? = null,
    val transactionType: ParserTransactionType? = null,
    val transactionHash: String? = null,
    val sourceSender: String? = null,
    val sourceBody: String? = null,
    val timestampEpochMs: Long = 0L,
    /** Internal: a profile explicitly reports no balance (card available-credit alert). */
    val balanceSuppressed: Boolean = false,
) {
    val confidencePct: Int get() = confidencePctForTier(confidence)

    /** True when the review modal should ask for [missing] fields. */
    val needsFollowUp: Boolean get() = missing.isNotEmpty()

    /** JSON for the review modal: parsed fields + confidence + missing args. */
    fun toJsonString(): String {
        val obj = buildJsonObject {
            put("amount", amount)
            put("direction", direction)
            put("currency", currency)
            put("merchant", merchant?.let(::JsonPrimitive) ?: JsonNull)
            put("accountLast4", accountLast4?.let(::JsonPrimitive) ?: JsonNull)
            put("ref", ref?.let(::JsonPrimitive) ?: JsonNull)
            put("balanceAfter", balanceAfter?.let(::JsonPrimitive) ?: JsonNull)
            put("categoryHint", categoryHint?.let(::JsonPrimitive) ?: JsonNull)
            put("suggestedKind", suggestedKind?.let(::JsonPrimitive) ?: JsonNull)
            put("confidence", buildJsonObject { confidences.forEach { (k, v) -> put(k, v) } })
            put("missing", JsonArray(missing.map(::JsonPrimitive)))
            bankName?.let { put("bankName", it) }
            transactionType?.let { put("transactionType", it.name) }
            creditLimit?.let { put("creditLimit", it) }
            if (isFromCard) put("isFromCard", true)
            if (isMobileWallet) put("isMobileWallet", true)
            fromAccount?.let { put("fromAccount", it) }
            toAccount?.let { put("toAccount", it) }
            accountCurrency?.let { put("accountCurrency", it) }
            reportedAvailableCredit?.let { put("reportedAvailableCredit", it) }
            reportedAvailableCreditCurrency?.let { put("reportedAvailableCreditCurrency", it) }
            transactionHash?.let { put("transactionHash", it) }
        }
        return Json.encodeToString(obj)
    }
}

data class CaptureRule(
    val merchantKeyword: String,
    val category: String? = null,
    val accountId: String? = null,
)

interface CaptureParser {
    /** Returns a match (full or amount-only) or null to try the next parser. */
    fun tryParse(sender: String, body: String): ParsedCapture?
}

/** ₹5,00,000 cap: above this a "debit" is far likelier a balance, a limit or a misread. */
internal const val AMOUNT_CAP: Double = 500_000.0

private fun parseAmount(raw: String): Double? = parseFlexibleAmount(raw)

private val AMOUNT_SYMBOLS: List<Pair<Regex, String>> = ParserCurrencyCatalog.amountSymbols

private val MASK_CURRENCY_PREFIX = """(?:rs\.?|inr|₹|\$|€|£|¥|usd|eur|gbp|jpy)"""

/** Balance / limit clauses: masked out before any amount search. Length preserved. */
private const val BALANCE_VERB_BLOCK =
    """(?:(?!\b(?:debited|credited|spent|paid|withdrawn|deducted|transferred|sent|received|refund(?:ed)?)\b)[^\d\n])"""

/** Balance / limit clauses: masked out before any amount search. Length preserved. */
private val BALANCE_CLAUSE_PATTERNS: List<Regex> = listOf(
    Regex("""\b(?:avl|avbl|avlb|available|total|updated|remaining|closing|clear)\.?\s*(?:credit\s+)?(?:bal(?:ance)?|lmt|limit)\b$BALANCE_VERB_BLOCK{0,30}(?:$MASK_CURRENCY_PREFIX)?\s*[:.]?\s*[\d,]+(?:\.\d{1,2})?""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:balance|credit\s+limit)\s*(?:as\s+on\b[^\n]{0,20})?(?:is|:)$BALANCE_VERB_BLOCK{0,20}(?:$MASK_CURRENCY_PREFIX)?\s*[:.]?\s*[\d,]+(?:\.\d{1,2})?""", RegexOption.IGNORE_CASE),
    Regex("""\boutstanding\b[^\d\n]{0,20}(?:$MASK_CURRENCY_PREFIX)?\s*[:.]?\s*[\d,]+(?:\.\d{1,2})?""", RegexOption.IGNORE_CASE),
    // Bare "Bal Rs 5,000" / "Bal: $5000" (no Avl prefix) - common HDFC/SBI phrasing.
    Regex("""\bbal(?:ance)?\.?\s*[:.]?\s*(?:$MASK_CURRENCY_PREFIX)?\s*[:.]?\s*[\d,]+(?:\.\d{1,2})?""", RegexOption.IGNORE_CASE),
)

internal fun maskBalanceClauses(body: String): String =
    BALANCE_CLAUSE_PATTERNS.fold(body) { text, re -> re.replace(text) { m -> " ".repeat(m.value.length) } }

private val OTP_PATTERNS: List<Regex> = listOf(
    Regex("""\b\d{3,8}\s+is\s+(?:the\s+|your\s+|an?\s+)?(?:otp|one[- ]time\s+password|verification\s+code)\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:otp|one[- ]time\s+password|verification\s+code)\b[^\n]{0,60}?(?:\bis\b|:)\s*\d{3,8}\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:use|enter)\s+(?:otp|one[- ]time\s+password)\s*:?\s*\d{3,8}\b""", RegexOption.IGNORE_CASE),
)

private val NON_FINANCIAL_PATTERNS: List<Regex> = listOf(
    Regex("""\b(?:declined|failed|unsuccessful)\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:cashback\s+offer|win\s+cashback|get\s+(?:up\s*to\s+)?[\d%]+(?:\s*%)?\s*cashback|discount|coupon\s+code|promo\s+code|e-?voucher|gift\s+voucher|pre[- ]?approved|lucky draw)\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:returned unpaid|dishonou?red|bounced)\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:fixed deposit|matures on|maturity date)\b""", RegexOption.IGNORE_CASE),
    Regex("""(?:rs\.?|inr|₹)\s?[\d,]+(?:\.\d{1,2})?\s*(?:off|cashback(?!\s+(?:credited|received|added|deposited)))\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:flat|upto|up to|at just|starting at|only)\s+(?:rs\.?|inr|₹)""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:shop now|buy now|claim now|t&c apply|terms and conditions apply)\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:congratulations|you have won|you've won)\b""", RegexOption.IGNORE_CASE),
    Regex("""\bspent\b[^\n]{0,80}\bthis\s+(?:month|week|year)\b""", RegexOption.IGNORE_CASE),
    Regex("""\bspend\s+(?:analysis|summary|report|insights)\b""", RegexOption.IGNORE_CASE),
    Regex("""\bin the (?:last|past)\s+\d+\s+days\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:order\s+now|get\s+flat\s+\d+%|flat\s+\d+%\s*off)\b""", RegexOption.IGNORE_CASE),
)

/** Hard vetoes from the legacy template parser, shared by profiles via ParserSafety. */
internal fun isHardRejectedBody(body: String): Boolean =
    anyMatch(OTP_PATTERNS, body) ||
        anyMatch(NON_FINANCIAL_PATTERNS, body) ||
        anyMatch(CARD_BILL_PATTERNS, body)

private val CARD_BILL_PATTERNS: List<Regex> = listOf(
    Regex("""\b(?:statement\s+(?:is\s+|has\s+been\s+)?(?:generated|ready|available|due|period)|(?:credit\s+card|monthly|billing|e-?)\s*statement)\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:total|min(?:imum)?)\s+(?:amount\s+)?due\b""", RegexOption.IGNORE_CASE),
    Regex("""\bbill\s+(?:has been\s+)?generated\b""", RegexOption.IGNORE_CASE),
    Regex("""\bmin(?:imum)?\s+amt\b""", RegexOption.IGNORE_CASE),
)

private val REVERSAL_PATTERNS: List<Regex> = listOf(Regex("""\brevers(?:ed|al)\b""", RegexOption.IGNORE_CASE))

internal fun isReversalMessage(body: String): Boolean = anyMatch(REVERSAL_PATTERNS, body)

private val BALANCE_ALERT_ONLY = Regex(
    """\b(?:avl|avbl|avlb|available|updated|current|closing|clear)\.?\s*(?:credit\s+)?(?:bal(?:ance)?)\b|\bbalance\s+(?:is|as\s+on)\b""",
    RegexOption.IGNORE_CASE,
)

/** Balance-only alerts are handled by parseBalanceOnly, never as review transactions. */
internal fun isBalanceAlertOnly(body: String): Boolean =
    BALANCE_ALERT_ONLY.containsMatchIn(body) && directionOf(body) == null

private val FUTURE_DEBIT_PATTERNS: List<Regex> = listOf(
    Regex("""\b(?:will|would|shall)\s+be\s+(?:debited|deducted|auto[- ]?debited|charged)\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:will|would|shall)\s+(?:be\s+)?(?:auto[- ]?debit|debit|deduct)\b""", RegexOption.IGNORE_CASE),
)

private val FUTURE_CREDIT_PATTERNS: List<Regex> = listOf(
    Regex("""\b(?:will|would|shall)\s+be\s+credited\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:scheduled|expected)\s+to\s+be\s+credited\b""", RegexOption.IGNORE_CASE),
)

private val UPCOMING_PATTERNS: List<Regex> = FUTURE_DEBIT_PATTERNS + FUTURE_CREDIT_PATTERNS + listOf(
    Regex("""\b(?:reminder|due on|is due|scheduled for)\b""", RegexOption.IGNORE_CASE),
)

private val CREDIT_PATTERNS: List<Regex> = listOf(
    Regex("""\bcredited\b""", RegexOption.IGNORE_CASE),
    Regex("""\brefund(?:ed)?\b""", RegexOption.IGNORE_CASE),
    Regex("""\breceived\b""", RegexOption.IGNORE_CASE),
)

private val NON_CREDIT_RECEIVED_PATTERN =
    Regex("""\b(?:request|order|complaint|application|enquiry|ticket)\b[^\n]{0,40}\breceived\b""", RegexOption.IGNORE_CASE)

private val DEBIT_VERBS: List<Regex> = listOf(
    Regex("""\bdebited\b""", RegexOption.IGNORE_CASE),
    Regex("""\bwithdrawn\b""", RegexOption.IGNORE_CASE),
    Regex("""\bdebit\s+by\s+transfer\b""", RegexOption.IGNORE_CASE),
    Regex("""\bdebit\s+(?:of\s+)?(?:$MASK_CURRENCY_PREFIX)""", RegexOption.IGNORE_CASE),                          // "Debit INR 500" noun form
    Regex("""(?:$MASK_CURRENCY_PREFIX)\s?[\d,]+(?:\.\d{1,2})?\s+(?:\w+\s+){0,3}(?:spent|paid)\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:sent|paid)\s+(?:$MASK_CURRENCY_PREFIX)""", RegexOption.IGNORE_CASE),
    Regex("""\bspent\s+card\s+(?:no\.?|number)?\s*[Xx*\d]""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:has been|was)\s+used\s+for\s+an?\s+(?:transaction|purchase)\s+of\s+(?:$MASK_CURRENCY_PREFIX)""", RegexOption.IGNORE_CASE),
    Regex("""\bfor\s+(?:$MASK_CURRENCY_PREFIX)\s?[\d,]+(?:\.\d{1,2})?\s+(?:towards|at)\b""", RegexOption.IGNORE_CASE), // "using your Debit Card for INR 749 towards/at X"
    Regex("""\b(?:using|used)\s+(?:your\s+)?[^\n.]{0,40}\bcard\b[^\n.]{0,30}\bfor\s+(?:$MASK_CURRENCY_PREFIX)\s?[\d,]+(?:\.\d{1,2})?""", RegexOption.IGNORE_CASE),
    Regex("""\bpaying\s+(?:$MASK_CURRENCY_PREFIX)""", RegexOption.IGNORE_CASE),                                  // "Thanks for paying Rs…"
    Regex("""\bcharged\b""", RegexOption.IGNORE_CASE),
    Regex("""\bpurchased\b""", RegexOption.IGNORE_CASE),
    Regex("""\btransferred\s+(?:from|out|to\s+(?!your\s+(?:a/c|acct|account)))""", RegexOption.IGNORE_CASE),
)

private val INFORMATIONAL_PATTERNS: List<Regex> = listOf(
    Regex("""\b(?:avl|available)\s*(?:bal|balance|lmt|limit)\b""", RegexOption.IGNORE_CASE),
    Regex("""\bbalance\s+is\b""", RegexOption.IGNORE_CASE),
    Regex("""\bcredit\s+limit\b""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:reward\s+points|points\s+worth|bonus\s+points)\b""", RegexOption.IGNORE_CASE),
)

private val REF_PATTERNS: List<Regex> = listOf(
    Regex("""\bref(?:erence)?\.?\s*(?:no|number)?\.?\s*:?\s*([A-Z]{0,5}\d{9,16})\b""", RegexOption.IGNORE_CASE),
    Regex("""\butr\.?\s*(?:no|number)?\.?\s*:?\s*([A-Z]{0,5}\d{9,16})\b""", RegexOption.IGNORE_CASE),
    Regex("""\brrn\.?\s*(?:no|number)?\.?\s*:?\s*([A-Z]{0,5}\d{9,16})\b""", RegexOption.IGNORE_CASE),
)

private val MERCHANT_PATTERNS: List<Regex> = listOf(
    Regex("""\b(?:to|towards)\s+(?:VPA\s+)?([A-Za-z0-9][A-Za-z0-9._-]*@[A-Za-z][A-Za-z0-9.]*)""", RegexOption.IGNORE_CASE),
    Regex("""\bInfo\b\s*[:\-]\s*([^.;\n]+)""", RegexOption.IGNORE_CASE),
    Regex("""\b(?:at|to|towards)\s+(?!\d{1,2}:\d{2}\b|[A-Za-z]{2}:[A-Za-z]{2}\b)([A-Za-z][A-Za-z0-9 .&'-]{1,40}?)(?=\s+(?:on|dated|ref|refno|upi|avl)\b|[.;,:(\n]|$)""", RegexOption.IGNORE_CASE),
)

private val ACCOUNT_REFERENCE_MERCHANT = Regex("""^(?:AC|A/C|ACCOUNT|ACCT|TELEBIRR\s+ACCOUNT)\b""", RegexOption.IGNORE_CASE)

private data class AmountMatchHit(val amount: Double, val index: Int, val currency: String)

private val CURRENCY_LESS_AMOUNT_PATTERNS: List<Regex> = listOf(
    Regex("""\bdebited\s+by\s+([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE),
    Regex("""\btransaction\s+of\s+([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE),
)

private fun leftmostAmountWithCurrency(maskedText: String): AmountMatchHit? {
    var best: AmountMatchHit? = null
    for ((symbol, code) in AMOUNT_SYMBOLS) {
        val m = symbol.find(maskedText) ?: continue
        val value = parseAmount(m.groupValues[1]) ?: continue
        if (best == null || m.range.first < best.index) {
            best = AmountMatchHit(value, m.range.first, code)
        }
    }
    for (re in CURRENCY_LESS_AMOUNT_PATTERNS) {
        val m = re.find(maskedText) ?: continue
        val value = parseAmount(m.groupValues[1]) ?: continue
        if (best == null || m.range.first < best.index) {
            best = AmountMatchHit(value, m.range.first, currencyOfMasked(maskedText))
        }
    }
    return best
}

private fun currencyOfMasked(maskedText: String): String {
    var bestCurrency: String? = null
    var bestPos = Int.MAX_VALUE
    for ((symbol, currency) in AMOUNT_SYMBOLS) {
        val m = symbol.find(maskedText) ?: continue
        if (m.range.first < bestPos) {
            bestPos = m.range.first
            bestCurrency = currency
        }
    }
    return bestCurrency ?: "INR"
}

internal fun amountMatch(body: String): Double? = leftmostAmountWithCurrency(maskBalanceClauses(body))?.amount

internal fun currencyOfAmount(body: String): String {
    val masked = maskBalanceClauses(body)
    return leftmostAmountWithCurrency(masked)?.currency ?: currencyOfMasked(body)
}

internal fun amountMatches(body: String): List<Double> =
    AMOUNT_SYMBOLS.flatMap { (symbol, _) -> symbol.findAll(body).mapNotNull { parseAmount(it.groupValues[1]) } }

internal fun stripFutureClauses(text: String): String =
    (FUTURE_DEBIT_PATTERNS + FUTURE_CREDIT_PATTERNS).fold(text) { t, re -> re.replace(t, " ") }

private fun anyMatch(patterns: List<Regex>, text: String): Boolean = patterns.any { it.containsMatchIn(text) }

private val DIRECTION_NOISE_REGEX =
    Regex("""\b(?:credit\s+card|debit\s+card|credit\s+limit)\b""", RegexOption.IGNORE_CASE)

internal fun directionOf(body: String): String? {
    val cleaned = DIRECTION_NOISE_REGEX.replace(maskBalanceClauses(body), " ").lowercase(Locale.US)
    val debitRegex = Regex("""\b(?:debited|debit|paid|sent|transacted|withdrawn|withdrawal|withdrew|withdraw|spent|purchase|purchased|charged|deducted|paying|transfered|transferiste|pagaste|compraste|compra|pagou|enviou|levantaste|levantou|saque|debitad[ao]|débito|debito|débité|prélevé|dépensé|payé|envoyé|achat|paiement|retrait|kulipwa|malipo|umetumwa|imeondolewa|imekutwa|cash[-\s]?out|harcama|ödeme)\b|\bauth\s+pmt\b|\btransferred\s+(?:from|out|to\s+(?!your\s+(?:a/c|acct|account)))|\bcard\b[^\n]{0,60}\bfor\s+(?:[A-Z]{3}|rs\.?|inr|\$)\s*[\d,]|\bcard\s+transaction\b|\bamount\s*:\s*[A-Z]{3}\s*[0-9]""", RegexOption.IGNORE_CASE)
    val creditRegex = Regex("""\b(?:credited|credit|received|recebeste|depositaste|deposited|refund|refunded|credito|crédito|creditad[ao]|recebeu|receber|reembolso|cash[-\s]?in)\b|\btransferred\s+(?:to|into)\s+your\b""", RegexOption.IGNORE_CASE)
    val debitUnicode = Regex("""(?:شراء|خصم|سحب|تحويل|دفع|Покупка|Списание|Перевод|Оплата|Снятие|platba|výběr)""", RegexOption.IGNORE_CASE)
    val creditUnicode = Regex("""(?:إيداع|راتب|حوالة|استلام|دائن|Пополнение|Зачисление|Поступление|Возврат|příchozí|uznání)""", RegexOption.IGNORE_CASE)
    val debitHit = debitRegex.containsMatchIn(cleaned) || debitUnicode.containsMatchIn(cleaned)
    val creditHit = (creditRegex.containsMatchIn(cleaned) || creditUnicode.containsMatchIn(cleaned)) &&
        !NON_CREDIT_RECEIVED_PATTERN.containsMatchIn(cleaned)
    return when {
        debitHit && !creditHit -> "debit"
        creditHit && !debitHit -> "credit"
        else -> null
    }
}

internal fun accountLast4(body: String): String? {
    val patterns = listOf(
        Regex("""(?:ending|endswith|xx|XX|\*\*\*?|a/c|account|card)[^\d]{0,12}(\d{4})\b"""),
        Regex("""(\d{4})\s*(?:debited|credited)"""),
    )
    return patterns.firstNotNullOfOrNull { it.find(body)?.groupValues?.get(1) }
}

internal fun upiRef(body: String): String? = REF_PATTERNS.firstNotNullOfOrNull { it.find(body)?.groupValues?.get(1) }

internal fun balanceAfter(body: String): Double? {
    val match = Regex(
        """\b(?:(?:avl|avbl|avlb|available|updated|current|closing|clear)\.?\s*(?:bal(?:ance)?)|bal(?:ance)?)(?:\s+as\s+on\s+\S+)?\s*(?:is|[:.\-])?\s*(?:(?:rs\.?|inr|₹|usd|\$|eur|€|gbp|£|jpy|¥|aed|egp|kes|tzs|ngn|bdt|npr|lkr|thb|sar|qar|omr)\s*[:.]?\s*)?([\d][\d,]*(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE,
    ).find(body) ?: return null
    return parseAmount(match.groupValues[1])
}

private val categoryKeywords: List<Pair<String, String>> = listOf(
    "sabzi" to "Groceries", "kirana" to "Groceries", "groceries" to "Groceries",
    "swiggy" to "Food", "zomato" to "Food", "restaurant" to "Food", "cafe" to "Food",
    "uber" to "Travel", "ola" to "Travel", "irctc" to "Travel", "metro" to "Travel",
    "hpcl" to "Fuel", "indian oil" to "Fuel", "petrol" to "Fuel", "fuel" to "Fuel",
    "electricity" to "Utilities", "bescom" to "Utilities", "water bill" to "Utilities",
    "broadband" to "Utilities", "jio" to "Utilities", "airtel" to "Utilities",
    "amazon" to "Shopping", "flipkart" to "Shopping", "myntra" to "Shopping",
    "salary" to "Income", "interest credited" to "Income", "refund" to "Income",
    "rent" to "Housing", "emi" to "Loan", "loan" to "Loan",
)

fun categoryHintFor(text: String): String? {
    val lower = text.lowercase(Locale.US)
    return categoryKeywords.firstOrNull { it.first in lower }?.second
}

fun confidenceFor(parsed: ParsedCapture): String = when {
    parsed.direction.isEmpty() -> "low"
    parsed.merchant != null || parsed.accountLast4 != null -> "high"
    else -> "medium"
}

/** Statement-due and promo messages must never become payments. */
fun isSpamOrStatement(body: String): Boolean {
    val lower = body.lowercase(Locale.US)
    if (anyMatch(OTP_PATTERNS, body)) return true
    val isStatement = "statement" in lower && ("due" in lower || "total amount" in lower)
    val hasPaymentVerb = listOf("debited", "credited", "paid", "received", "sent").any { it in lower }
    if (isStatement && !hasPaymentVerb) return true
    val promoWords = listOf("pre-approved", "pre approved", "win cash", "click here", "offer expires", "loan approved", "cashback offer")
    if (promoWords.any { it in lower } && !hasPaymentVerb) return true
    return false
}

internal fun merchantFrom(body: String, amountIndex: Int = 0): String? {
    val text = if (amountIndex > 0) body.substring(amountIndex) else body
    for (pattern in MERCHANT_PATTERNS) {
        val match = pattern.find(text) ?: continue
        val raw = match.groupValues[1]
        val cleaned = (if (raw.contains('@')) raw.substringBefore('@') else raw).trim().trim('.', ',')
        if (cleaned.length >= 2 && cleaned.first().isLetter() && !ACCOUNT_REFERENCE_MERCHANT.containsMatchIn(cleaned)) {
            return cleaned
        }
    }
    return null
}

/** Fills per-field confidences and the fields the review modal must ask for. */
internal fun finalized(p: ParsedCapture): ParsedCapture {
    val amtConf = 90
    val dirConf = when (p.direction) { "debit", "credit" -> 92; else -> 40 }
    val merchConf = if (p.merchant != null) 80 else 0
    val accConf = if (p.accountLast4 != null) 90 else 0
    val refConf = if (p.ref != null) 95 else 0
    val balConf = if (p.balanceAfter != null) 90 else 0
    val catConf = if (p.categoryHint != null) 60 else 0
    val overall = (when (p.confidence) { "high" -> 90; "medium" -> 70; else -> 50 }).coerceAtMost(minOf(amtConf, dirConf))
    val missing = when (p.direction) {
        "debit", "credit" -> listOf("accountId")
        else -> listOf("direction", "accountId")
    }
    return p.copy(confidences = mapOf("amount" to amtConf, "direction" to dirConf, "merchant" to merchConf,
        "account" to accConf, "ref" to refConf, "balance" to balConf, "category" to catConf, "overall" to overall),
        missing = missing)
}

/** Ordered classification shared by both parser classes. */
internal fun classifyBody(body: String): ParsedCapture? {
    val text = body.trim()
    if (text.isEmpty()) return null

    // 1. OTP first: it quotes the purchase amount BEFORE the purchase happens.
    if (anyMatch(OTP_PATTERNS, text)) return null
    // 2. Bodies that can never be a completed debit.
    if (anyMatch(NON_FINANCIAL_PATTERNS, text)) return null
    // 3. Card bill: the swipes already booked; the bill would double-count.
    if (anyMatch(CARD_BILL_PATTERNS, text)) return null

    val masked = maskBalanceClauses(text)
    val amountHit = leftmostAmountWithCurrency(masked)

    // 4. Reversal: money came back; keep amount for review, never book as a spend.
    if (anyMatch(REVERSAL_PATTERNS, text)) {
        val hit = amountHit ?: return null
        return finalized(
            ParsedCapture(
                amount = hit.amount,
                direction = "",
                merchant = merchantFrom(text, hit.index) ?: merchantFrom(text, 0),
                accountLast4 = accountLast4(text),
                currency = hit.currency,
                ref = upiRef(text),
                balanceAfter = balanceAfter(text),
                confidence = "low",
            ),
        )
    }
    val completed = stripFutureClauses(text)
    val debitDirection = anyMatch(DEBIT_VERBS, completed)
    val creditDirection = anyMatch(CREDIT_PATTERNS, completed) && !NON_CREDIT_RECEIVED_PATTERN.containsMatchIn(completed)
    // 5. Upcoming pre-notice: a debit/credit that has NOT happened yet.
    if (!debitDirection && !creditDirection && anyMatch(UPCOMING_PATTERNS, text)) return null
    // 6. Incoming money, only when no debit verb settles direction.
    if (!debitDirection && creditDirection) {
        val hit = amountHit ?: return null
        if (hit.amount > AMOUNT_CAP) {
            return finalized(
                ParsedCapture(
                    amount = hit.amount,
                    direction = "",
                    merchant = merchantFrom(text, hit.index) ?: merchantFrom(text, 0),
                    accountLast4 = accountLast4(text),
                    currency = hit.currency,
                    ref = upiRef(text),
                    balanceAfter = balanceAfter(text),
                    categoryHint = categoryHintFor(text),
                    confidence = "low",
                ),
            )
        }
        return finalized(
            ParsedCapture(
                amount = hit.amount,
                direction = "credit",
                merchant = merchantFrom(text, hit.index) ?: merchantFrom(text, 0),
                accountLast4 = accountLast4(text),
                currency = hit.currency,
                ref = upiRef(text),
                balanceAfter = balanceAfter(text),
                categoryHint = categoryHintFor(text),
                confidence = "medium",
            ),
        )
    }
    // 7. Debit parse: masked leftmost amount + anchored direction.
    if (amountHit != null) {
        val (amount, index, currency) = amountHit
        if (amount > AMOUNT_CAP) {
            // Over-cap: keep visible for review, never book.
            return finalized(ParsedCapture(amount, "", merchantFrom(text, index), accountLast4(text), currency, upiRef(text), balanceAfter(text), categoryHintFor(text), "low"))
        }
        val direction = directionOf(completed)
        if (direction == "debit" || debitDirection) {
            val parsed = ParsedCapture(amount, "debit", merchantFrom(text, index), accountLast4(text),
                currency, upiRef(text), balanceAfter(text), categoryHintFor(text))
            return finalized(parsed.copy(confidence = confidenceFor(parsed)))
        }
        // 8. Informational amount (balance/limit) OR ambiguous direction -> review, never a booking.
        return finalized(ParsedCapture(amount, "", merchantFrom(text, index), accountLast4(text), currency, upiRef(text), balanceAfter(text), categoryHintFor(text), "low"))
    }
    return null
}

/** Indian bank/UPI templates (synthetic public-format templates, no personal data). */
class IndiaParser : CaptureParser {
    override fun tryParse(sender: String, body: String): ParsedCapture? = classifyBody(body)
}

/** Amount-only messages still surface (Low confidence) for manual completion - but never for vetoed bodies. */
fun parseAnyAmount(sender: String, body: String): ParsedCapture? {
    if (isSpamOrStatement(body) || anyMatch(OTP_PATTERNS, body) || anyMatch(REVERSAL_PATTERNS, body)) return null
    if (anyMatch(NON_FINANCIAL_PATTERNS, body) || anyMatch(UPCOMING_PATTERNS, body) || anyMatch(CARD_BILL_PATTERNS, body)) return null
    val hit = leftmostAmountWithCurrency(maskBalanceClauses(body)) ?: return null
    return finalized(ParsedCapture(hit.amount, "", merchantFrom(body, hit.index), accountLast4(body), hit.currency, upiRef(body), confidence = "low"))
}

object ParserRegistry {
    val parsers: List<CaptureParser> = listOf(IndiaParser())

    /** Profile + generic template; own parser only. */
    fun parse(
        sender: String,
        body: String,
        timestampEpochMs: Long = System.currentTimeMillis(),
        packageName: String? = null,
        sourceName: String = "",
    ): ParsedCapture? {
        if (ParserSafety.isGlobalVeto(body)) return null
        if (isBalanceAlertOnly(body)) return null
        val ctx = ParserContext(
            sender = sender,
            body = body,
            packageName = packageName,
            timestampMs = timestampEpochMs,
            source = sourceName,
        )
        val profileResult = BankProfileRegistry.candidates(ctx)
            .firstNotNullOfOrNull { profile -> BankProfileEngine.parse(profile, ctx) }
        val primary = parsers.firstNotNullOfOrNull { it.tryParse(sender, body) }
        if (profileResult?.direction?.isNotBlank() == true) {
            return attachSource(mergeResults(primary, profileResult), ctx)
        }
        if (primary?.direction?.isNotBlank() == true) {
            return attachSource(mergeResults(primary, profileResult), ctx)
        }
        val merged = mergeResults(primary, profileResult) ?: parseAnyAmount(sender, body)
        return attachSource(merged, ctx)
    }

    private fun attachSource(parsed: ParsedCapture?, ctx: ParserContext): ParsedCapture? = parsed?.let {
        if (it.sourceSender != null && it.sourceBody != null && it.timestampEpochMs > 0L) it
        else it.copy(
            sourceSender = it.sourceSender ?: ctx.sender,
            sourceBody = it.sourceBody ?: ctx.body,
            timestampEpochMs = if (it.timestampEpochMs > 0L) it.timestampEpochMs else ctx.timestampMs,
        )
    }

    /**
     * Chooses a direction-bearing result and fills its null fields from the other candidate
     * so a generic amount-only result never loses a merchant/ref/balance when a profile wins.
     */
    private fun mergeResults(
        primary: ParsedCapture?,
        profile: ParsedCapture?,
    ): ParsedCapture? {
        val candidates = listOfNotNull(primary, profile)
        if (candidates.isEmpty()) return null
        val base = profile?.takeIf { it.direction.isNotBlank() }
            ?: primary?.takeIf { it.direction.isNotBlank() }
            ?: profile ?: primary
            ?: return null
        val merged = base.copy(
            merchant = base.merchant ?: candidates.firstNotNullOfOrNull { it.merchant },
            accountLast4 = base.accountLast4 ?: candidates.firstNotNullOfOrNull { it.accountLast4 },
            ref = base.ref ?: candidates.firstNotNullOfOrNull { it.ref },
            balanceAfter = if (base.balanceSuppressed) null
                else base.balanceAfter ?: candidates.firstNotNullOfOrNull { it.balanceAfter },
            categoryHint = base.categoryHint ?: candidates.firstNotNullOfOrNull { it.categoryHint },
            bankName = base.bankName ?: candidates.firstNotNullOfOrNull { it.bankName },
            creditLimit = base.creditLimit ?: candidates.firstNotNullOfOrNull { it.creditLimit },
            isFromCard = base.isFromCard || candidates.any { it.isFromCard },
            fromAccount = base.fromAccount ?: candidates.firstNotNullOfOrNull { it.fromAccount },
            toAccount = base.toAccount ?: candidates.firstNotNullOfOrNull { it.toAccount },
            isMobileWallet = base.isMobileWallet || candidates.any { it.isMobileWallet },
            accountCurrency = base.accountCurrency ?: candidates.firstNotNullOfOrNull { it.accountCurrency },
            reportedAvailableCredit = base.reportedAvailableCredit
                ?: candidates.firstNotNullOfOrNull { it.reportedAvailableCredit },
            reportedAvailableCreditCurrency = base.reportedAvailableCreditCurrency
                ?: candidates.firstNotNullOfOrNull { it.reportedAvailableCreditCurrency },
            transactionType = base.transactionType ?: candidates.firstNotNullOfOrNull { it.transactionType },
            transactionHash = base.transactionHash ?: candidates.firstNotNullOfOrNull { it.transactionHash },
        )
        return finalized(merged)
    }
}

/** Balance-only alert extracted when an SMS reports available balance without a booked transaction. */
data class BalanceOnlyCapture(
    val balance: Double,
    val currency: String = "INR",
    val accountLast4: String? = null,
)

private val BALANCE_ONLY_PHRASE = Regex(
    """\b(?:avl\.?\s*(?:bal(?:ance)?)|available\s+bal(?:ance)?|updated\s+bal(?:ance)?|current\s+bal(?:ance)?|closing\s+bal(?:ance)?|bal(?:ance)?\s*(?:is|:))\b""",
    RegexOption.IGNORE_CASE,
)

fun parseBalanceOnly(sender: String, body: String): BalanceOnlyCapture? {
    val trimmed = body.trim()
    if (trimmed.isEmpty() || OtpScrubber.isOtpMessage(trimmed)) return null
    if (anyMatch(NON_FINANCIAL_PATTERNS, trimmed) || anyMatch(CARD_BILL_PATTERNS, trimmed)) return null
    if (!BALANCE_ONLY_PHRASE.containsMatchIn(trimmed)) return null
    val bal = balanceAfter(trimmed) ?: return null
    return BalanceOnlyCapture(
        balance = bal,
        currency = currencyOfAmount(trimmed),
        accountLast4 = accountLast4(trimmed),
    )
}

/** Scrubs OTPs, PINs, and verification codes before saving any local parser diagnostic row. */
object OtpScrubber {
    private val EXTRA_OTP_CUE = Regex(
        """\b(?:otp|one[- ]time\s+password|verification\s+code|security\s+code|passcode|mpin|cvv)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val TXN_CONFIRM_VERB = Regex(
        """\b(?:debited|credited|withdrawn|spent|paid|received|deposited)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val SCRUB_AFTER_LABEL = Regex(
        """\b(otp|one[- ]time\s+password|verification\s+code|security\s+code|passcode|mpin|pin|cvv)\b([^\d\n]{0,20}?)\b(\d{3,8})\b""",
        RegexOption.IGNORE_CASE,
    )
    private val SCRUB_BEFORE_LABEL = Regex(
        """\b(\d{3,8})(\s+is\s+(?:the\s+|your\s+|an?\s+)?(?:otp|one[- ]time\s+password|verification\s+code|security\s+code|passcode|pin)\b)""",
        RegexOption.IGNORE_CASE,
    )

    fun isOtpMessage(body: String): Boolean {
        if (anyMatch(OTP_PATTERNS, body)) return true
        return EXTRA_OTP_CUE.containsMatchIn(body) && !TXN_CONFIRM_VERB.containsMatchIn(body)
    }

    fun scrub(body: String): String {
        var cleaned = SCRUB_AFTER_LABEL.replace(body) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}[REDACTED]"
        }
        cleaned = SCRUB_BEFORE_LABEL.replace(cleaned) { m ->
            "[REDACTED]${m.groupValues[2]}"
        }
        return cleaned
    }

    fun isDiagnosticWorthy(body: String, senderClass: SenderClass): Boolean {
        val trimmed = body.trim()
        if (trimmed.isEmpty() || senderClass.untrusted || isOtpMessage(trimmed)) return false
        if (anyMatch(NON_FINANCIAL_PATTERNS, trimmed)) return false
        return when (senderClass.kind) {
            SenderKind.BANK_SMS,
            SenderKind.HEADER_MISMATCH,
            SenderKind.BANK_APP,
            SenderKind.UPI_APP,
            SenderKind.WALLET,
            SenderKind.ALLOWED_APP, -> true
            SenderKind.SCAN,
            SenderKind.UNKNOWN, -> looksLikeStructuralTransaction(trimmed) && !isSpamOrStatement(trimmed)
        }
    }
}

/** Dedup layer 1: SHA-256(sender + body + 5-minute bucket). Same SMS never twice. */
fun dedupHash(sender: String, body: String, timestampEpochMs: Long): String {
    val bucket = timestampEpochMs / 300_000L
    val input = "$sender|$body|$bucket"
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/** Dedup layer 2: same payment seen via two sources merges (amount + ±5min + merchant similarity). */
fun reconciles(a: ParsedCapture, aTimeMs: Long, b: ParsedCapture, bTimeMs: Long): Boolean {
    if (a.amount != b.amount || a.direction != b.direction) return false
    if (kotlin.math.abs(aTimeMs - bTimeMs) > 300_000L) return false
    val am = a.merchant?.lowercase()
    val bm = b.merchant?.lowercase()
    if (am == null || bm == null) return true
    return am.contains(bm) || bm.contains(am) || am.take(6) == bm.take(6)
}

/** Learned user rules override parser guesses (category/account). */
fun applyRules(parsed: ParsedCapture, rules: List<CaptureRule>): ParsedCapture {
    val merchant = parsed.merchant?.lowercase() ?: return parsed
    val rule = rules.firstOrNull { merchant.contains(it.merchantKeyword.lowercase()) } ?: return parsed
    return parsed.copy(categoryHint = rule.category ?: parsed.categoryHint)
}

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

fun capturedDate(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(epochMs).atZone(zone).format(dateFormatter)

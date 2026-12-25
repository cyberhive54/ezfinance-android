package com.ezfinance.app.data.capture

/** Source classes for capture items (refinement plan §2). */
enum class SenderKind { BANK_SMS, HEADER_MISMATCH, UPI_APP, BANK_APP, WALLET, ALLOWED_APP, SCAN, UNKNOWN }

data class SenderClass(
    val kind: SenderKind,
    /** Registry bank key from the SMS sender id or notification package (links key). */
    val bankKey: String? = null,
    val label: String? = null,
    /** Why a sender is untrusted (personal number, promo suffix, numeric header...). */
    val reason: String? = null,
    /** True when the sender can never be a transactional financial sender. */
    val untrusted: Boolean = false,
) {
    /** Unknown and header-mismatch senders cap confidence and never auto-book silently. */
    val confidenceCap: Int
        get() = when (kind) {
            SenderKind.UNKNOWN -> 74
            SenderKind.HEADER_MISMATCH -> 65
            else -> 99
        }
}

/** Fallback labels for well-known Indian & international bank headers (BANK_SMS_HEADERS is the verified list). */
private val BANK_SMS_LABELS = mapOf(
    "HDFCBK" to "HDFC Bank", "HDFCBN" to "HDFC Bank", "HDFCCC" to "HDFC Bank",
    "SBIINB" to "State Bank of India", "SBIBK" to "State Bank of India",
    "SBICARD" to "SBI Card", "SBICRD" to "SBI Card",
    "ICICIB" to "ICICI Bank", "ICICIC" to "ICICI Bank",
    "AXISBK" to "Axis Bank", "KOTAKB" to "Kotak Bank", "KOTAKM" to "Kotak Mahindra",
    "PNBSMS" to "Punjab National Bank", "BOBSMS" to "Bank of Baroda", "CANBNK" to "Canara Bank",
    "UBIBNK" to "Union Bank", "UNIONB" to "Union Bank of India",
    "IOBSMS" to "Indian Overseas Bank", "BOIIND" to "Bank of India",
    "INDUSB" to "IndusInd Bank", "INDUSIND" to "IndusInd Bank",
    "FEDBNK" to "Federal Bank", "RBLBNK" to "RBL Bank",
    "IDFCFB" to "IDFC First Bank", "IDFCBK" to "IDFC First Bank",
    "YESBNK" to "YES Bank", "HSBCBK" to "HSBC",
    "SCBNIN" to "Standard Chartered", "DBSBNK" to "DBS Bank",
    "ONECRD" to "OneCard", "ONECARD" to "OneCard",
    "PAYTM" to "Paytm", "PAYTMB" to "Paytm",
    "PHONPE" to "PhonePe", "PHONEPE" to "PhonePe",
    "SLICE" to "Slice", "SLICEPAY" to "Slice",
    "JUPITER" to "Jupiter", "JUPITR" to "Jupiter",
    "LAZYPAY" to "LazyPay", "LAZYPY" to "LazyPay",
    "CRED" to "CRED", "CREDCL" to "CRED", "SIMPL" to "Simpl",
    // International bank & mobile-money headers (spaces/underscores supported)
    "MASHREQ NEO" to "Mashreq NEO",
    "MASHREQ" to "Mashreq Bank",
    "BANQUE MISR" to "Banque Misr",
    "DISCOVER" to "Discover Card",
    "NSBI_ALERT" to "Nepal SBI Bank",
    "CTZN_ALERT" to "Citizens Bank",
    "MBL_ALERT" to "Machhapuchchhre Bank",
    "SC_ALERT" to "Standard Chartered",
    "LBBL_SMART" to "Lumbini Bikas Bank",
    "NBL_ALERT" to "Nepal Bank",
    "CHASE" to "Chase",
    "CITIBANK" to "Citibank",
    "CITI" to "Citibank",
    "BKASH" to "bKash",
    "MPESA" to "M-Pesa",
    "M-PESA" to "M-Pesa",
    "OPAY" to "OPay",
    "MONIEPOINT" to "Moniepoint",
    "GTBANK" to "GTBank",
    "EMOLA" to "eMola",
    "ADCB" to "ADCB",
    "FAB" to "First Abu Dhabi Bank",
    "EMIRATESNBD" to "Emirates NBD",
    "QNB" to "QNB",
    "DOHABANK" to "Doha Bank",
)

private val COMPACT_BANK_SMS_LABELS: Map<String, String> =
    BANK_SMS_LABELS.mapKeys { (key, _) -> key.replace(" ", "").replace("-", "").replace("_", "") }

private val PACKAGE_CLASSES: Map<String, SenderClass> = mapOf(
    // UPI apps
    "com.google.android.apps.nbu.paisa.user" to SenderClass(SenderKind.UPI_APP, "GPAY", "Google Pay"),
    "com.phonepe.app" to SenderClass(SenderKind.UPI_APP, "PHONEPE", "PhonePe"),
    "net.one97.paytm" to SenderClass(SenderKind.UPI_APP, "PAYTM", "Paytm"),
    "com.paytm.android.app" to SenderClass(SenderKind.UPI_APP, "PAYTM", "Paytm"),
    "in.org.npci.upi_lite" to SenderClass(SenderKind.UPI_APP, "BHIM", "BHIM UPI"),
    "in.org.npci.upiapp" to SenderClass(SenderKind.UPI_APP, "BHIM", "BHIM UPI"),
    // Wallets / merchant apps
    "com.amazon.mshop.android.shopping" to SenderClass(SenderKind.WALLET, "AMAZONPAY", "Amazon Pay"),
    "com.mobikwik_new" to SenderClass(SenderKind.WALLET, "MOBIKWIK", "Mobikwik"),
    "com.mobikwik_new.mobikwik" to SenderClass(SenderKind.WALLET, "MOBIKWIK", "Mobikwik"),
    "com.freecharge.android" to SenderClass(SenderKind.WALLET, "FREECHARGE", "Freecharge"),
    "com.dreamplug.androidapp" to SenderClass(SenderKind.WALLET, "CRED", "CRED"),
    "com.slice.pay" to SenderClass(SenderKind.WALLET, "SLICE", "Slice"),
    // Bank apps
    "com.sbi.lotusintouch" to SenderClass(SenderKind.BANK_APP, "SBIINB", "State Bank of India"),
    "com.sbi.sbinewapp" to SenderClass(SenderKind.BANK_APP, "SBIINB", "State Bank of India"),
    "com.hdfcbankmobile" to SenderClass(SenderKind.BANK_APP, "HDFCBK", "HDFC Bank"),
    "com.hdfcbank.mobilebanking" to SenderClass(SenderKind.BANK_APP, "HDFCBK", "HDFC Bank"),
    "com.icicibank.mainista" to SenderClass(SenderKind.BANK_APP, "ICICIB", "ICICI Bank"),
    "icici.bank.imobile" to SenderClass(SenderKind.BANK_APP, "ICICIB", "ICICI Bank"),
    "com.csam.icici.bank.imobile" to SenderClass(SenderKind.BANK_APP, "ICICIB", "ICICI Bank"),
    "com.axis.mobile" to SenderClass(SenderKind.BANK_APP, "AXISBK", "Axis Bank"),
    "com.axis.mobilebanking" to SenderClass(SenderKind.BANK_APP, "AXISBK", "Axis Bank"),
    "com.kotak811" to SenderClass(SenderKind.BANK_APP, "KOTAKB", "Kotak Bank"),
    "money.super.payments" to SenderClass(SenderKind.BANK_APP, "JUPITR", "Jupiter"),
)

private val PACKAGE_BANK_HINTS: Map<String, String> = mapOf(
    "com.google.android.apps.nbu.paisa.user" to "Google Pay",
    "com.phonepe.app" to "PhonePe",
    "net.one97.paytm" to "Paytm",
    "com.paytm.android.app" to "Paytm",
    "in.org.npci.upi_lite" to "BHIM",
    "in.org.npci.upiapp" to "BHIM",
    "com.amazon.mshop.android.shopping" to "Amazon Pay",
    "com.mobikwik_new" to "Mobikwik",
    "com.mobikwik_new.mobikwik" to "Mobikwik",
    "com.freecharge.android" to "Freecharge",
    "com.dreamplug.androidapp" to "CRED",
    "com.slice.pay" to "Slice",
    "com.sbi.lotusintouch" to "SBI",
    "com.sbi.sbinewapp" to "SBI",
    "com.hdfcbankmobile" to "HDFC",
    "com.hdfcbank.mobilebanking" to "HDFC",
    "com.icicibank.mainista" to "ICICI",
    "icici.bank.imobile" to "ICICI",
    "com.csam.icici.bank.imobile" to "ICICI",
    "com.axis.mobile" to "Axis",
    "com.axis.mobilebanking" to "Axis",
    "com.kotak811" to "Kotak",
    "money.super.payments" to "Jupiter",
)

fun bankHintForPackage(packageName: String): String? =
    PACKAGE_BANK_HINTS[packageName.trim().lowercase()]

/**
 * DLT sender grammar (TRAI/TCCCPR): `[operator+circle]-[HEADER]-[category]`, e.g. `VM-HDFCBK-S`.
 * The 2-letter prefix is a delivery route (never identity), the header is the registered
 * identity, and the suffix is stamped by the telco: T=transactional, S=service,
 * P=promotional, G=government.
 */
private val DLT_SENDER = Regex("""^([A-Z]{2})-([A-Z0-9]{4,11})(?:-([STPG]))?$""")
/** Legacy no-hyphen form some OEM inboxes surface (`HDFCBK`, `VMHDFCBK`). */
private val LEGACY_SENDER = Regex("""^([A-Z0-9]{4,11})$""")
/** International alphanumeric headers with spaces/underscores/hyphens (`Mashreq NEO`, `NSBI_ALERT`). */
private val INTERNATIONAL_SENDER = Regex("""^[A-Z][A-Z0-9 _-]{1,22}[A-Z0-9]$""")
/** A bare phone number is never a bank: the phishing class. */
private val PERSONAL_NUMBER = Regex("""^\+?[\d\s()-]{7,}$""")

private val STRUCTURAL_AMOUNT_REGEX = Regex(
    """(?:rs\.?|inr|₹|usd|\$|eur|€|gbp|£|jpy|¥|aed|egp|kes|tzs|ngn|bdt|npr|lkr|thb|sar|qar|omr)\s*[:.]?\s*[\d,]+(?:\.\d{1,2})?|\b(?:debited|credited|spent|paid)\s+(?:by|for|of)?\s*[\d,]+(?:\.\d{1,2})?""",
    RegexOption.IGNORE_CASE,
)
private val STRUCTURAL_BANK_CUE_REGEX = Regex(
    """\b(?:debited|credited|withdrawn|spent|paid|received|transferred|transaction|purchase|a/c|acct|account|card|upi|avl\s*bal|available\s*bal(?:ance)?|bal(?:ance)?)\b""",
    RegexOption.IGNORE_CASE,
)

/**
 * Secondary Layer-1 structural detector: returns true when an SMS body looks structurally like
 * a bank/wallet transaction (contains an amount + currency/verb AND a financial account/verb cue)
 * and is NOT an OTP message.
 */
fun looksLikeStructuralTransaction(body: String): Boolean {
    val trimmed = body.trim()
    if (trimmed.length < 12) return false
    if (OtpScrubber.isOtpMessage(trimmed)) return false
    return STRUCTURAL_AMOUNT_REGEX.containsMatchIn(trimmed) && STRUCTURAL_BANK_CUE_REGEX.containsMatchIn(trimmed)
}

/**
 * Classify a capture sender: SMS sender id (`VM-HDFCBK-S`), notification package,
 * or scan source. Pure regex/map logic - JVM-testable without Android.
 *
 * Layer-1 rule (Inbox): personal numbers, numeric promo headers and promotional (`-P`)
 * senders are always untrusted. Verified DLT/international headers and allowlisted
 * packages map to BANK_SMS / UPI_APP / BANK_APP / WALLET. Unknown alphanumeric headers
 * whose [body] passes [looksLikeStructuralTransaction] degrade cleanly to [SenderKind.HEADER_MISMATCH]
 * (capped confidence, visible warning badge) rather than silently dropping real banks.
 */
fun classifySender(sender: String, sourceName: String = "", body: String = ""): SenderClass {
    if (sourceName == "scan") return SenderClass(SenderKind.SCAN)
    PACKAGE_CLASSES[sender.trim().lowercase()]?.let { return it }
    // The notification listener only forwards packages the user explicitly allowlisted.
    // Any such package (including custom apps not in PACKAGE_CLASSES) is an allowed app.
    if (sourceName == "notification" && sender.contains('.') && !sender.any { it.isWhitespace() }) {
        return SenderClass(SenderKind.ALLOWED_APP, label = null)
    }
    val raw = sender.trim().uppercase()
    if (raw.isEmpty()) return SenderClass(SenderKind.UNKNOWN, reason = "empty sender")
    if (PERSONAL_NUMBER.matches(raw)) {
        return SenderClass(SenderKind.UNKNOWN, reason = "personal number", untrusted = true)
    }
    val dlt = DLT_SENDER.find(raw)
    val suffix = dlt?.groupValues?.get(3).orEmpty()
    if (suffix == "P") return SenderClass(SenderKind.UNKNOWN, reason = "promotional suffix", untrusted = true)
    val core = dlt?.groupValues?.get(2)
        ?: LEGACY_SENDER.find(raw)?.groupValues?.get(1)
        ?: if (INTERNATIONAL_SENDER.matches(raw)) raw else null
        ?: return SenderClass(SenderKind.UNKNOWN, reason = "not a DLT header")
    if (core.all { it.isDigit() }) {
        return SenderClass(SenderKind.UNKNOWN, reason = "numeric promo header", untrusted = true)
    }
    BANK_SMS_HEADERS[core]?.let { bank -> return SenderClass(SenderKind.BANK_SMS, bankKey = core, label = bank) }
    BANK_SMS_LABELS[core]?.let { label -> return SenderClass(SenderKind.BANK_SMS, bankKey = core, label = label) }
    // Handle underscore/hyphen-stripped fallback if an international sender varies separator
    val compactCore = core.replace(" ", "").replace("-", "").replace("_", "")
    BANK_SMS_HEADERS[compactCore]?.let { bank -> return SenderClass(SenderKind.BANK_SMS, bankKey = compactCore, label = bank) }
    COMPACT_BANK_SMS_LABELS[compactCore]?.let { label -> return SenderClass(SenderKind.BANK_SMS, bankKey = compactCore, label = label) }

    if (body.isNotBlank() && looksLikeStructuralTransaction(body)) {
        return SenderClass(
            kind = SenderKind.HEADER_MISMATCH,
            bankKey = core,
            label = null,
            reason = "unverified sender header",
            untrusted = false,
        )
    }
    return SenderClass(SenderKind.UNKNOWN, reason = "unverified DLT header")
}

/** Stable key for learned account links (capture_rules acct: rows). */
fun accountLinkKey(bankKey: String?, last4: String?): String? {
    val key = bankKey?.uppercase()?.takeIf { it.isNotBlank() } ?: return null
    val digits = last4?.filter { it.isDigit() }?.takeIf { it.length >= 4 } ?: return null
    return "acct:$key:${digits.takeLast(4)}"
}

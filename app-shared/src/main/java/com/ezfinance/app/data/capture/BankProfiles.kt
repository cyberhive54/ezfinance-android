package com.ezfinance.app.data.capture

internal const val INDIAN_CURRENCY_TOKEN =
    """(?:rs\.?|inr|₹|usd|us\$|\$|eur|€|gbp|£|jpy|¥)"""

/**
 * Card spends are `TransactionType.CREDIT` in the legacy model but book as debits.
 * Requires a spend/debit verb or the "using your card for <amount>" form, so a bare
 * "Credit Card bill/due" message can never be classified as a spend.
 */
internal fun BankProfileBuilder.indianCardSpendRule() {
    rule(
        """(?:\b(?:spent|txn|transaction(?:\s+of)?|used\s+(?:on|for|at)|purchase[sd]?|charged|deducted|debited)\b[^\n]{0,80}\b(?:credit\s+card|debit\s+card|card)\b|\b(?:credit\s+card|debit\s+card)\b[^\n]{0,80}\b(?:spent|txn|transaction(?:\s+of)?|used\s+(?:on|for|at)|purchase[sd]?|charged|deducted|debited)\b|\busing\s+your\b[^\n]{0,50}\bcards?\b[^\n]{0,40}\bfor\s+$INDIAN_CURRENCY_TOKEN\s?[\d,])""",
        ParserTransactionType.CREDIT,
        "debit",
    )
}

private const val INVESTMENT_CUES =
    """(?:iccl|indian\s+clearing\s+corporation|nsccl|nse\s+clearing|clearing\s+corporation|groww|zerodha|upstox|kuvera|paytm\s+money|etmoney|coin\s+by\s+zerodha|smallcase|angel\s+one|angel\s+broking|5paisa|icici\s+securities|icici\s+direct|hdfc\s+securities|kotak\s+securities|motilal\s+oswal|sharekhan|edelweiss|axis\s+direct|sbi\s+securities|mutual\s+fund|folio|demat|stockbroker|digital\s+gold|sovereign\s+gold|cdsl|nsdl|\b(?:nse|sip|kite|ipo|bse|elss)\b)"""

internal fun BankProfileBuilder.investmentRule() {
    rule(
        """^(?!(?:[\s\S])*\b(?:loans?|emi)\b)(?:[\s\S])*$INVESTMENT_CUES""",
        ParserTransactionType.INVESTMENT,
        "debit",
    )
    rule(
        """^(?!(?:[\s\S])*(?:housin|home\s*loan|loans?\b|emi\b|financ))(?:[\s\S])*(?:\b|info)(?:n?ach|ecs)\b""",
        ParserTransactionType.INVESTMENT,
        "debit",
    )
}

internal fun BankProfileBuilder.indianCommonFields() {
    investmentRule()
    currency("INR")
    merchant("""VPA\s+[^@\s]+@[^\s]+\s*\((?!\s*(?:UPI\s*)?Ref(?:\s*No)?\b)([^)]+)\)""")
    merchant("""\bVPA\s+([^\s@()]+)@""")
    merchant("""\bInfo:\s*(?:UPI/)?([^/.\n]+?)(?:/|$)""")
    merchant("""\bat\s+([A-Za-z][A-Za-z0-9 .&'-]{1,60}?)(?=\s+(?:on|dated|ref|upi)\b|[.;,\n]|$)""")
    merchant("""\b(?:to|towards)\s+([A-Za-z][A-Za-z0-9 .&'-]{1,60}?)(?=\s+(?:on|ref(?:no|erence)?|dated|upi)\b|[.;,\n]|$)""")
    account("""(?:ending|ends\s+with|ending\s+with|xx|a/c|account|card)[^\d]{0,12}(\d{4})\b""")
    reference("""\b(?:Ref|Reference|Txn|Transaction)\.?(?:\s*No\.?)?\s*[:\s]\s*([A-Z0-9]*\d[A-Z0-9]*)\b""")
    reference("""\bUPI[:\s]+(\d{6,})\b""")
    balance("""\b(?:Avl|Available|Updated|Remaining|Closing)\.?\s*(?:Bal(?:ance)?)\b[^\d\n]{0,20}(?:Rs\.?|INR|₹)?\s*[:.\-]?\s*([\d,]+(?:\.\d{1,2})?)""")
    creditLimit("""\b(?:available|avl)\.?\s+(?:credit\s+)?(?:limit|lmt)\b[^\d\n]{0,20}(?:Rs\.?|INR|₹)?\s*[:.\-]?\s*([\d,]+(?:\.\d{1,2})?)""")
    future("""\b(?:will\s+be\s+(?:debited|credited)|scheduled\s+to\s+be\s+debited)\b""")
    reject("""\b(?:bill\s+alert|total\s+amount\s+due|minimum\s+amount\s+due|min\s+amt\s+due)\b""")
}

internal fun BankProfileBuilder.indianDefaultDirections() {
    // Debit verbs win over credit cues, matching the legacy parser precedence.
    debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|sent|transferred)\b""")
    creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
}

/**
 * Ordered bank profile registry. India profiles come first; the generic verified-header
 * profile is the fallback for every TRAI-verified Indian bank header not yet specialized.
 * Order is significant and mirrors the legacy parser shadowing rules.
 */
object BankProfiles {
    val all: List<BankProfile> = listOf(
        hdfcMutualFundProfile(),
        naviMutualFundProfile(),
        hdfcProfile(),
        sbiProfile(),
        iciciProfile(),
        axisProfile(),
        kotakProfile(),
        pnbProfile(),
        canaraProfile(),
        bankOfBarodaProfile(),
        idfcFirstProfile(),
        unionBankProfile(),
        centralBankProfile(),
        jkBankProfile(),
        cityUnionProfile(),
        indusIndProfile(),
        auSmallFinanceProfile(),
        yesBankProfile(),
        federalProfile(),
        equitasProfile(),
        indianBankProfile(),
        karnatakaProfile(),
        cashfreeProfile(),
        utkarshProfile(),
        jioPayProfile(),
        amexProfile(),
        keralaGraminProfile(),
        *remainingIndiaLegacyProfiles().toTypedArray(),
        phonePeWalletProfile(),
        payZappWalletProfile(),
        bandhanProfile(),
        nsdlPaymentsProfile(),
        airtelPaymentsProfile(),
        ucoProfile(),
        jioPaymentsProfile(),
        oneCardProfile(),
        suryodayProfile(),
        idbiProfile(),
        credProfile(),
        jupiterProfile(),
        lazyPayProfile(),
        *remainingPackageProfiles().toTypedArray(),
        *remainingInternationalLegacyProfiles().toTypedArray(),
        genericIndianProfile(),
    )

    private fun hdfcProfile(): BankProfile = bankProfile("HDFC", "HDFC Bank") {
        region = "IN"
        senders("HDFCBK", "HDFCBN", "HDFCCC", "HDFC", "HDFCB", "HDFCDC", "HDFCBANK")
        dltHeaders("HDFCBK", "HDFCBN", "HDFCCC", "HDFC", "HDFCB", "HDFCDC")
        senderRegex("""^[A-Z]{2}-HDFC.*$""")
        senderRegex("""^HDFC-[A-Z]+$""")
        packages("com.hdfcbankmobile", "com.hdfcbank.mobilebanking")
        reject("""PayZapp\s+Wallet""")
        indianCommonFields()
        indianCardSpendRule()
        debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|sent|transferred)\b""")
        creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
        merchant("""\bspent\s+on\s+card\b.*?\bat\s+([^.\n]+?)\s+on\s+\d{2}""")
        merchant("""\bdebited\s+for\s+([^.\n]+?)\s+on\s+\d{2}""")
        merchant("""\bCredit\s+Card\b.*?\bfor\s+\S+\s+[\d,.]+\s+at\s+([A-Za-z0-9 .&'-]+?)\s+on\b""")
        merchant("""\bto\s+(?!\s*(?:your\s+)?(?:A/c|acct|account)\b)([^.\n]+?)\s+on\s+\d""")
        account("""ending\s+(?:with\s+)?(\d{4})\b""")
        account("""HDFC\s+Bank\s+A/c\s+(?:XX+)?(\d{3,6})""")
        reference("""\bRef\s+(?:No\.?\s*)?(\d{9,16})\b""")
        reference("""\bUPI\s+Ref\s+No\s+(\d{12})\b""")
    }

    private fun sbiProfile(): BankProfile = bankProfile("SBI", "State Bank of India") {
        region = "IN"
        senders("SBIINB", "SBIBK", "SBICARD", "SBICRD", "SBIUPI", "ATMSBI", "SBI", "SBIN", "SBIBNK")
        dltHeaders("SBIINB", "SBIBK", "SBICARD", "SBICRD", "SBIUPI", "ATMSBI", "SBI", "SBIN", "SBIBNK")
        packages("com.sbi.lotusintouch", "com.sbi.sbinewapp")
        indianCommonFields()
        indianCardSpendRule()
        rule(
            """\bpayment\s+of\b.*\bcredited\s+to\s+your\s+sbi\s+credit\s+card\b""",
            ParserTransactionType.INCOME,
            "credit",
        )
        debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|sent|transferred)\b""")
        creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
        merchant("""\bat\s+([A-Za-z0-9\s&._-]+?)\s+on\s+\d""")
        account("""ending\s+(?:with\s+)?(\d{4})\b""")
    }

    private fun iciciProfile(): BankProfile = bankProfile("ICICI", "ICICI Bank") {
        region = "IN"
        senders("ICICIB", "ICICIC", "ICICIBANK", "ICICI", "ICICID")
        dltHeaders("ICICIB", "ICICIC", "ICICIBANK", "ICICI", "ICICID")
        packages("com.icicibank.mainista", "icici.bank.imobile", "com.csam.icici.bank.imobile")
        indianCommonFields()
        indianCardSpendRule()
        debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|sent|transferred)\b""")
        creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
        merchant("""\bInfo[:\-]\s*(.+?)\.\s+(?:The\s+)?(?:Available|Avl|Call|Not\s+you)\b""")
        merchant("""\bInfo\s+NEFT-[A-Za-z0-9]+-(.+?)(?:\.|$)""")
        account("""(?:Acct|A/c|Account)\s+([X*\d]+)""")
        reference("""\b(?:Ref|Reference|Txn|Transaction)\.?(?:\s+No\.?)?[:\s]+([A-Z0-9]*\d[A-Z0-9]*)""")
    }

    private fun axisProfile(): BankProfile = bankProfile("AXIS", "Axis Bank") {
        region = "IN"
        senders("AXISBK", "AXISB", "AXIS")
        dltHeaders("AXISBK", "AXISB", "AXIS")
        packages("com.axis.mobile", "com.axis.mobilebanking")
        indianCommonFields()
        indianCardSpendRule()
        debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|sent|transferred)\b""")
        creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
        merchant("""\bUPI/[^/]+/[^/]+/([^.\n]+?)(?:\s*Not\s+you|\s*$)""")
        merchant("""\bInfo\s*[-–]\s*([^.\n]+?)(?:\.\s*Chk|\s*$)""")
        account("""A/c\s+no\.\s+([X*xX\d]+)""")
        account("""Card\s+no\.\s+([X*\d]+)""")
    }

    private fun kotakProfile(): BankProfile = bankProfile("KOTAK", "Kotak Bank") {
        region = "IN"
        senders("KOTAKB", "KOTAKM", "KOTAKD", "KOTAK")
        dltHeaders("KOTAKB", "KOTAKM", "KOTAKD", "KOTAK")
        packages("com.kotak811")
        indianCommonFields()
        indianCardSpendRule()
        debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|sent|transferred)\b""")
        creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
        merchant("""(?:INR|Rs\.?|₹)\s*[0-9,]+(?:\.\d{2})?\s+from\s+(.+?)\s+refunded\b""")
        merchant("""\bvia\s+NEFT\s+from\s+(?:beneficiary\s+)?(.+?)\s*(?:\.\s*(?:UTR|Ref|Avl|Bal|Not|Call|Info)\b|\.?\s*$)""")
        account("""A/c\s+no\.\s+([X*xX\d]+)""")
        account("""Card\s+no\.\s+([X*\d]+)""")
    }

    private fun phonePeWalletProfile(): BankProfile = bankProfile("PHONEPE_WALLET", "PhonePe Wallet") {
        region = "IN"
        currency("INR")
        wallet()
        senders("PHONPE", "PHONEPE")
        packages("com.phonepe.app")
        dltHeaders("PHONPE", "PHONEPE")
        requirePattern("""PhonePe\s+wallet""")
        debitWhen("""\b(?:paid|debited)\b""")
        creditWhen("""\b(?:refund|credited|added|loaded)\b""")
        merchant("""via\s+PhonePe\s+wallet\s+(?:for|to|at)\s+(.+?)\.(?:\s|$)""")
        balance("""Remaining\s+balance:?\s*(?:Rs\.?|INR|₹)\s*([0-9,]+(?:\.\d{1,2})?)""")
    }

    /** Fallback for every TRAI-verified Indian bank header not yet specialized. */
    private fun genericIndianProfile(): BankProfile = bankProfile("IN_VERIFIED", "") {
        region = "IN"
        anyVerifiedIndianBankHeader()
        indianCommonFields()
        indianDefaultDirections()
        merchant("""\b(?:from|to)\s+([A-Za-z][A-Za-z0-9 .&'-]{1,40}?)(?=\s+(?:on|ref|dated)\b|[.;,\n]|$)""")
    }
}

object BankProfileRegistry {
    val profiles: List<BankProfile> get() = BankProfiles.all

    fun candidates(ctx: ParserContext): List<BankProfile> =
        profiles.filter { it.matchesSender(ctx) }

    fun find(ctx: ParserContext): BankProfile? = candidates(ctx).firstOrNull()
}

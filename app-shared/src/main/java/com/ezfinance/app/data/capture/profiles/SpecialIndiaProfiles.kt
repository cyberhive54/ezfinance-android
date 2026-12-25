package com.ezfinance.app.data.capture

private val CARD_INFLOW_CUE = Regex(
    """\b(?:refund(?:ed)?|credited|payment\s+(?:received|credited)|cashback\s+credited|reversed\s+to)\b""",
    RegexOption.IGNORE_CASE,
)

internal fun hdfcMutualFundProfile(): BankProfile = bankProfile("HDFC_MUTUAL_FUND", "HDFC Mutual Fund") {
    region = "IN"
    currency("INR")
    senderRegex("""HDFCMF""")
    requirePattern("""\b(?:sip\s+purchase|has\s+been\s+processed|folio|\bnav\b|redemption)\b""")
    amount("""Rs\.?\s*([\d,]+\.?\d*)""")
    rule("""\b(?:sip\s+purchase|purchase)\b""", ParserTransactionType.INVESTMENT, "debit")
    creditWhen("""\bredemption\b""")
    merchant("""under\s+(.+?)\s+for""")
}

internal fun naviMutualFundProfile(): BankProfile = bankProfile("NAVI_MUTUAL_FUND", "Navi Mutual Fund") {
    region = "IN"
    currency("INR")
    senderRegex("""NAVAMC""")
    requireAllPatterns("""\bunit\s+allotment\b""", """\bsip\s+purchase\b""")
    amount("""purchase\s+of\s+Rs\.?\s*([0-9,]+(?:\.\d+)?)""")
    rule("""\bunit\s+allotment\b""", ParserTransactionType.INVESTMENT, "debit")
    merchant("""\bin\s+(.+?)\s+has\s+been\s+processed""")
}

internal fun cashfreeProfile(): BankProfile = bankProfile("CASHFREE", "Cashfree") {
    region = "IN"
    currency("INR")
    senderRegex("""CSHFRE""")
    amount("""Payment\s+INR\s+([0-9,]+(?:\.\d{1,2})?)""")
    rule("""\bpayment\b.*\bconfirmed\s+for\s+order\b""", ParserTransactionType.EXPENSE, "debit")
    merchant("""confirmed\s+for\s+order\s+#\S+\s+on\s+([^.\n\r]+?)(?:\.|$)""")
    reference("""\(ID:\s*([A-Za-z0-9]+)\)""")
}

private fun BankProfileBuilder.cardTypeCreditDirections() {
    rule(CARD_INFLOW_CUE.pattern, ParserTransactionType.CREDIT, "credit")
    rule(
        """\b(?:debited|withdrawn|spent|charged|paid|purchased?|deducted|sent|transferred)\b""",
        ParserTransactionType.CREDIT,
        "debit",
    )
    rule("""\b(?:credited|received|deposited|refund(?:ed)?)\b""", ParserTransactionType.CREDIT, "credit")
}

internal fun utkarshProfile(): BankProfile = bankProfile("UTKARSH_BANK", "Utkarsh Bank") {
    region = "IN"
    senders("UTKSPR", "UTKARSH", "UTKSFB")
    senderRegex("""UTKSPR|UTKARSH|UTKSFB""")
    indianCommonFields()
    cardTypeCreditDirections()
}

internal fun jioPayProfile(): BankProfile = bankProfile("JIO_PAY", "JioPay") {
    region = "IN"
    currency("INR")
    senderRegex("""JIOPAY""")
    indianCommonFields()
    cardTypeCreditDirections()
}

internal fun amexProfile(): BankProfile = bankProfile("AMEX_BANK", "American Express") {
    region = "IN"
    senderRegex("""AMEX""")
    indianCommonFields()
    cardTypeCreditDirections()
    cardWhen("""AMEX\s+card""")
    accountWith("""AMEX\s+card\s+\*+\s*(\d+)""") { match ->
        match.groupValues[1].takeLast(4).takeIf { it.isNotEmpty() }
    }
}

internal fun keralaGraminProfile(): BankProfile = bankProfile("KERALA_GRAMIN_BANK", "Kerala Gramin Bank") {
    region = "IN"
    currency("INR")
    senderRegex("""KGBANK|KERALA\s*GRAMIN|KERALAGR""")
    requirePattern("""\b(?:debited\s+for|is\s+debited|credited\s+with|is\s+credited)\b""")
    amount("""(?:debited\s+for|credited\s+with)\s+(?:Rs\.?|INR)\s*([0-9,]+(?:\.[0-9]{2})?)""")
    debitWhen("""\b(?:debited\s+for|is\s+debited)\b""")
    creditWhen("""\b(?:credited\s+with|is\s+credited)\b""")
    merchantWith("""\bdebited\b[\s\S]*\bcredited\s+to\b""") { "UPI Transfer" }
    merchantWith("""\bfrom\s+([^.\s]+@[a-z]+)""") { match ->
        val name = match.groupValues[1].substringBefore("@")
        if (name.matches(Regex("""\d+"""))) "UPI Payment" else name.trim()
    }
    account("""(?:a/c no\.|Account)\s+[X\d]*?(\d{4})\b""")
    account("""(?:a/c no\.|Account)\s+[X\d]*?(\d{3})\b""")
    reference("""UPI Ref\.?\s*no\.?\s*(\d+)""")
    indianCommonFields()
}

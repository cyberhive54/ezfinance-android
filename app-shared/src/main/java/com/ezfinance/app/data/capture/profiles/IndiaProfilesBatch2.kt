package com.ezfinance.app.data.capture

/**
 * Phase 2 batch 2 — Indian banks, cards and wallets.
 *
 * Each profile mirrors the sender grammar, direction/type semantics and field
 * extraction of its original bank parser counterpart. Keep specific profiles ahead of
 * [BankProfiles]'s IN_VERIFIED fallback; shared ordering mirrors the factory precedence.
 */

internal fun payZappWalletProfile(): BankProfile = bankProfile("PAYZAPP_WALLET", "PayZapp Wallet") {
    region = "IN"
    wallet()
    senders("PAYZAP", "HDFCBK", "HDFCBN", "HDFCCC", "HDFC", "HDFCB", "HDFCDC", "HDFCBANK")
    dltHeaders("PAYZAP")
    requirePattern("""(?:credited\s+to\s+your|from)\s+PayZapp\s+Wallet""")
    reject("""\bcredit\s+card\b""")
    amount("""(?:Rs\.?|INR|₹)\s*[:.]?\s*([\d][\d,]*(?:\.\d{1,2})?)""")
    debitWhen("""\bdeducted\b""")
    creditWhen("""\bcredited\b""")
    balance("""\bBal\s*:?\s*(?:Rs\.?|INR|₹)\s*([0-9,]+(?:\.\d{1,2})?)""")
    merchantStopWords("YOUR PAYZAPP WALLET", "PAYZAPP WALLET")
}

internal fun bandhanProfile(): BankProfile = bankProfile("BANDHAN", "Bandhan Bank") {
    region = "IN"
    senders("BDNSMS", "BANDHN", "BANDHAN")
    senderRegex("""\bBANDHAN\b""")
    merchant("""towards\s+UPI/[^/\s]+/[^/\s]+/([^/\n.]+)""")
    merchant("""towards\s+([^.\n]+?)(?:\s+Value|\s+on|\s+dt|\s+at|\.|$)""")
    matchMerchantAlias("interest", "Interest")
    merchantStopWords("UPI")
    reference("""UPI/[A-Z]{2}/([A-Z0-9]+)""")
    balance("""Clear\s+Bal\s+(?:is\s+)?(?:INR\s*)?([0-9,]+(?:\.\d{2})?)""")
    indianCommonFields()
    indianDefaultDirections()
}

internal fun nsdlPaymentsProfile(): BankProfile = bankProfile("NSDL_PAYMENTS", "NSDL Payments Bank") {
    region = "IN"
    senders("NSDLPB")
    senderRegex("""NSDLPB""")
    merchant("""for\s+linked\s+(?:[^\s@]+\s+)*([^\s@]+)@""")
    merchant("""for\s+linked\s+(.+?)(?:\.\s|$)""")
    account("""A/c(?:\s+no)?\s+(?:[X*]+)?(\d{4})\b""")
    reference("""UPI\s+Ref(?:\s+No)?\s+(\d+)""")
    indianCommonFields()
    indianDefaultDirections()
}

internal fun airtelPaymentsProfile(): BankProfile = bankProfile("AIRTEL_PAYMENTS", "Airtel Payments Bank") {
    region = "IN"
    senders("AIRBNK")
    senderRegex("""AIRBNK""")
    merchant("""(Airtel\s+Payments\s+Bank)""")
    matchMerchantAlias("airtel payments bank", "Airtel Payments Bank Transaction")
    reference("""Txn\s+ID[:\s]+([A-Z0-9]+)""")
    reference("""Transaction\s+ID[:\s]+([A-Z0-9]+)""")
    balance("""\bBal[:\s]+(?:Rs\.?|INR|₹)?\s*([0-9,]+(?:\.\d{2})?)""")
    balance("""Balance[:\s]+Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    indianCommonFields()
    debitWhen("""\b(?:debited|debit)\b""")
    creditWhen("""\b(?:credited|credit)\b""")
}

internal fun ucoProfile(): BankProfile = bankProfile("UCO", "UCO Bank") {
    region = "IN"
    senders("UCOBNK", "UCOBANK", "UCO BANK")
    senderRegex("""UCOBNK|UCOBANK""")
    amount("""(?:debited|credited)\s+with\s+Rs\.?\s*(\d[\d,]*(?:\.\d{1,2})?|\.\d{1,2})""")
    merchant("""by\s+([^.]+?)(?:\.Avl|$)""")
    matchMerchantAlias("UCO-UPI", "UPI Transfer")
    account("""A/c\s+(?:[X*]+)?(\d{4})\b""")
    balance("""Avl\s+Bal(?:\s+in\s+your\s+A/c\s+is)?\s*[:.]?\s*Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    reference("""ref[:#]?\s*([\w]+)""")
    reference("""txn[:#]?\s*([\w]+)""")
    reference("""transaction\s+id[:#]?\s*([\w]+)""")
    indianCommonFields()
    debitWhen("""\bdebited\s+with\b""")
    creditWhen("""\bcredited\s+with\b""")
}

internal fun jioPaymentsProfile(): BankProfile = bankProfile("JIO_PAYMENTS", "Jio Payments Bank") {
    region = "IN"
    senders("JIOPBS")
    senderRegex("""JIOPBS""")
    merchant("""UPI/(?:CR|DR)/[\d]+/([^.\n]+?)(?:\s*\.|$)""")
    account("""JPB\s+A/c\s+(?:[xX]+)?(\d{4})\b""")
    account("""\bfrom\s+[xX]*(\d{4})\b""")
    balance("""Avl\.?\s*Bal:\s*Rs\.?\s*([\d,]+(?:\.\d{1,2})?)""")
    reference("""UPI/(?:CR|DR)/(\d+)""")
    indianCommonFields()
    creditWhen("""\b(?:credited|upi/cr)\b""")
    debitWhen("""\b(?:debited|upi/dr|sent\s+from)\b""")
}

internal fun oneCardProfile(): BankProfile = bankProfile("ONECARD", "OneCard") {
    region = "IN"
    senders("ONECRD", "ONECARD")
    senderRegex("""ONECRD|ONECARD""")
    requirePattern("""\b(?:made\s+a|spent|fueled|booking\s+of|transaction\s+of)\b""")
    merchant("""at\s+([^.\n]+?)\s+on\s+card""")
    merchant("""on\s+([^.\n]+?)\s+on\s+card""")
    merchant("""at\s+([^.\n]+?)\s+on\b""")
    account("""card\s+ending\s+(?:[Xx*]+)?(\d{4})\b""")
    account("""on\s+card\s+(?:[Xx*]+)?(\d{4})\b""")
    creditWhen("""\b(?:refund(?:ed)?|credited|reversed?)\b""")
    rule(
        """\b(?:made\s+a|spent|fueled|booking\s+of|transaction\s+of)\b""",
        ParserTransactionType.CREDIT,
        "debit",
    )
    card()
}

internal fun suryodayProfile(): BankProfile = bankProfile("SURYODAY", "Suryoday Small Finance Bank") {
    region = "IN"
    senders("SSFBNK", "SURYODAY")
    senderRegex("""SSFBNK|SURYODAY""")
    amount("""^\s*(?:Rs\.?|INR)\s*([0-9,]+(?:\.\d{1,2})?)\s+spent\b""")
    rule(
        """\bspent\s+on\s+.*?\bCC\s+\d{4}\b""",
        ParserTransactionType.CREDIT,
        "debit",
    )
    cardWhen("""\bspent\s+on\s+.*?\bCC\s+\d{4}\b""")
    account("""\bCC\s+(\d{4})\b""")
    creditLimit("""\bAvlb\.?\s+(?:Rs\.?|INR)\s*([0-9,]+(?:\.\d{1,2})?)""")
    indianCommonFields()
    debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|sent|transferred)\b""")
    creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
}

internal fun idbiProfile(): BankProfile = bankProfile("IDBI", "IDBI Bank") {
    region = "IN"
    senderRegex("""IDBI""")
    merchant("""towards\s+([^.\n]+?)\s+for""")
    merchant("""(?:Bal\s+(?:Rs\.?|INR|₹)?\s*[0-9,]+(?:\.\d{1,2})?\s+|;\s*)([^.\n]+?)\s+credited\.""")
    merchant("""from\s+([^.\n]+?)(?:\.\s*UPI|\s+UPI)""")
    account("""IDBI\s+Bank\s+Acct\s+(?:[X*]+)?(\d{4})\b""")
    account("""Acct\s+(?:[X*]+)?(\d{4})\b""")
    account("""(?:A/c|a/c)\s+(?:[X*]+)?(\d{4})\b""")
    reference("""(?:RRN|Ref\s+no)\s+([A-Za-z0-9]+)""")
    reference("""UPI:([A-Za-z0-9]+)""")
    balance("""(?:Avl\s+Bal|Bal)\s+(?:Rs\.?|INR|₹)?\s*([0-9,]+(?:\.\d{1,2})?)""")
    indianCommonFields()
    indianDefaultDirections()
}

internal fun credProfile(): BankProfile = bankProfile("CRED", "CRED") {
    region = "IN"
    senders("CREDIN", "CRED")
    packages("com.dreamplug.androidapp")
    senderRegex("""\bCRED(?:IN)?\b""")
    requireAllPatterns("""\bpayment\s+of\b""", """\bcredited\s+towards\s+your\b""")
    amount("""Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    merchant("""towards\s+your\s+(.+?\s+Credit\s+Card)""")
    rule("""\bpayment\s+of\b""", ParserTransactionType.TRANSFER, "debit", "transfer")
}

internal fun jupiterProfile(): BankProfile = bankProfile("JUPITER", "Jupiter") {
    region = "IN"
    senders("JTEDGE", "JUPITER", "JUPITR")
    packages("money.super.payments")
    senderRegex("""\bJTEDGE\b""")
    account("""(?:Card\s+)?ending\s+(?:[Xx*]+)?(\d{4})\b""")
    reference("""UPI\s+Ref\s+no\.?\s*([A-Za-z0-9]+)""")
    indianCommonFields()
    indianCardSpendRule()
    debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|sent|transferred)\b""")
    creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
}

internal fun lazyPayProfile(): BankProfile = bankProfile("LAZYPAY", "LazyPay") {
    region = "IN"
    senders("LZYPAY", "LAZYPAY", "LAZYPY")
    senderRegex("""LZYPAY|LAZYPAY""")
    requirePattern(
        """\b(?:payment\s+of|was\s+successful|against\s+your\s+LazyPay\s+statement|thanks\s+for\s+your\s+payment)\b""",
    )
    reject(
        """\b(?:could\s+not\s+be\s+processed|due\s+to\s+a\s+failure|payment\s+failed|transaction\s+failed|unsuccessful)\b""",
    )
    merchant("""on\s+([^.]+?)\s+was\s+successful""")
    merchant("""(against\s+your\s+LazyPay\s+statement)""")
    matchMerchantAlias("against your lazypay statement", "LazyPay Repayment")
    matchMerchantAlias("zepto marketplace", "Zepto")
    matchMerchantAlias("innovative retail concepts", "BigBasket")
    amount("""Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    reference("""txn\s+([A-Z0-9]+)""")
    creditWhen("""\b(?:refund(?:ed)?|credited|payment\s+(?:received|credited)|cashback\s+credited|reversed\s+to)\b""")
    defaultDirection("debit", ParserTransactionType.CREDIT)
}

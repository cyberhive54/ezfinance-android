package com.ezfinance.app.data.capture

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Phase 2 batch 3 — major Indian banks.
 *
 * Mirrors legacy sender grammars, direction/type precedence and field extraction.
 * Specific profiles stay ahead of IN_VERIFIED and are ordered to preserve legacy
 * shadowing behavior.
 */

internal fun pnbProfile(): BankProfile = bankProfile("PNB", "Punjab National Bank") {
    region = "IN"
    senders("PNBBNK", "PUNBN", "PNBSMS", "PNBCCD", "PNB")
    senderRegex("""\b(?:PUNJAB\s+NATIONAL\s+BANK|PNBBNK|PUNBN|PNBSMS|PNBCCD|PNB)\b""")
    reject(
        """\breceived\s+as\s+payment\s+towards\s+your\s+pnb\s+credit\s+card\b""",
        """\bUPI[-\s]?Mandate\b[^\n]*\bsuccessfully\s+created\b""",
    )
    amount("""debited\s+for\s+(?:Rs\.?|INR|₹)\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""initial\s+amount\s+of\s+(?:Rs\.?|INR|₹)\s*([0-9,]+(?:\.\d{2})?)\s+has\s+been\s+debited""")
    amount("""debited\s+(?:(?:with|by)\s+)?(?:Rs\.?|INR|₹)\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""(?:Rs\.?|INR|₹)\s*([0-9,]+(?:\.\d{2})?)\s+(?:has\s+been\s+)?credited""")
    amount("""credited\s+(?:(?:with|by|for)\s+)?(?:Rs\.?|INR|₹)\s*([0-9,]+(?:\.\d{2})?)""")
    rule(
        """\bPNB\s+Credit\s+Card\s+(?:XX)?\d{4}\s+debited\b""",
        ParserTransactionType.CREDIT,
        "debit",
    )
    cardWhen("""\bPNB\s+Credit\s+Card\s+(?:XX)?\d{4}\s+debited\b|\bPNBCCD\b""")
    debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|sent|transferred)\b""")
    creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
    merchant("""\b(IMPS)\b""")
    matchMerchantAlias("IMPS", "IMPS Transfer")
    merchant("""auto\s+pay.*?activated.*?from\s+([^.]+?)(?:\s+An\s+initial|\.|$)""")
    merchant("""UPI-Mandate.*towards\s+(.+?)\s+for""")
    merchant("""thru\s+card\s+([X*]+\d{4})""")
    merchant("""(PNB\s+ATM)""")
    matchMerchantAlias("PNB ATM", "PNB ATM Withdrawal")
    merchant("""\b(ATM)\b""")
    matchMerchantAlias("ATM", "ATM Transaction")
    merchant("""\b(NEFT)\b""")
    matchMerchantAlias("NEFT", "NEFT Transfer")
    merchant("""\bto\s+(.+?)\s+thru\s+UPI\s*:""")
    merchant("""\bby\s+((?:(?!\bby\b).)+?)\s+thru\s+UPI\b""")
    merchant("""\bfrom\s+([^/\r\n]+)/""")
    merchant("""\b(UPI)\b""")
    matchMerchantAlias("UPI", "UPI Transaction")
    merchant("""\bat\s+(.+?)\s+on\s+\d""")
    account("""(?:a/c\s+(?:no\.?\s*)?|ac\s+)[X*]*\d*(\d{4})\b""")
    account("""(?:A/c(?:\s*No\.)?|Ac|Card)\s*(?:[X*]+)?\d*(\d{4})\b""")
    reference("""\bRRN\s*[-:]\s*(\d{6,})""")
    reference("""IMPS\s+\w*\s*Ref\s*(?:no\.?\s*)?(\d{6,})""")
    reference("""IMPS[^0-9]*(\d{12,})""")
    reference("""ref\s+no\.\s+([A-Z0-9]+)""")
    reference("""UPI\s+Ref\s+ID:?\s*(\d+)""")
    reference("""UPI:\s*([0-9]+)""")
    balance("""(?:Aval\s+Bal|Avl\s+Bal|Avl|Bal)\s*(?:INR\s*|Rs\.?\s*|₹\s*)?([0-9,]+(?:\.\d{2})?)(?:\s+(?:CR|DR))?""")
    balance("""Bal\s*([0-9,]+(?:\.\d{2})?)\s+(?:CR|DR)""")
    creditLimit("""Avl\s+limit\s*(?:Rs\.?|INR)\s*([0-9,]+(?:\.\d{1,2})?)""")
    indianCommonFields()
}

internal fun bankOfBarodaProfile(): BankProfile = bankProfile("BANK_OF_BARODA", "Bank of Baroda") {
    region = "IN"
    senderRegex("""\b(?:BOB[A-Z0-9]*|BARODA[A-Z0-9]*)\b""")
    reject("""\bpayment\s+of\b[^\n]*\breceived\s+for\s+your\s+bobcard\b""")
    amount("""ALERT:\s*INR\s*([\d,]+(?:\.\d{2})?)\s+is\s+spent""")
    amount("""Rs\.?\s*([\d,]+(?:\.\d{2})?)\s+transferred\s+from""")
    amount("""Rs\.?\s*([\d,]+(?:\.\d{2})?)\s+Dr\.?\s+from""")
    amount("""credited\s+with\s+INR\s+([\d,]+(?:\.\d{2})?)""")
    amount("""Rs\.?\s*([\d,]+(?:\.\d{2})?)\s+Credited\s+to""")
    amount("""Rs\.?\s*([\d,]+(?:\.\d{2})?)\s+.*?Cr\.?\s+to""")
    amount("""Rs\.?\s*([\d,]+(?:\.\d{2})?)\s+deposited\s+in\s+cash""")
    rule(
        """\bspent\s+on\s+your\s+bobcard\b|\bbobcard\b[^\n]*\bis\s+spent\b|\bbobcard\b[^\n]*\bspent\b""",
        ParserTransactionType.CREDIT,
        "debit",
    )
    cardWhen("""\bBOBCARD\b""")
    debitWhen("""\b(?:transferred\s+from|dr\.|debited|withdrawn|spent|paid|charged|purchased?|deducted)\b""")
    creditWhen("""\b(?:cr\.|credited|deposited|received|refund(?:ed)?)\b""")
    merchant("""transferred\s+from\s+A/c\s+[^\s]+\s+to:\s*(.+?)(?:\s+Total\s+Bal|\.|$)""")
    merchant("""Cr\.?\s+to\s+([^\s@]+)@""")
    matchMerchantAlias("redacted", "UPI Payment")
    merchant("""IMPS/[\d]+\s+by\s+([^.]+?)(?:\s*\.|$)""")
    merchant("""\b(IMPS)\b""")
    matchMerchantAlias("IMPS", "IMPS Transfer")
    merchant("""(deposited\s+in\s+cash)""")
    matchMerchantAlias("deposited in cash", "Cash Deposit")
    merchant("""\b(UPI)\b""")
    matchMerchantAlias("UPI", "UPI Payment")
    account("""BOBCARD\s+ending\s+(\d{4})""")
    account("""A/[Cc]\s+[X.*]*\d*(\d{4})\b""")
    reference("""Ref:\s*(\d+)""")
    reference("""UPI\s+Ref\s+No\s+(\d+)""")
    reference("""IMPS/(\d+)""")
    balance("""AvlBal:\s*Rs\.?\s*([\d,]+(?:\.\d{2})?)""")
    balance("""Total\s+Bal:\s*Rs\.?\s*([\d,]+(?:\.\d{2})?)""")
    balance("""Avlbl\s+Amt:\s*Rs\.?\s*([\d,]+(?:\.\d{2})?)""")
    creditLimit("""Available\s+credit\s+limit\s+is\s+Rs\.?\s*([\d,]+(?:\.\d{2})?)""")
    indianCommonFields()
}

internal fun canaraProfile(): BankProfile = bankProfile("CANARA", "Canara Bank") {
    region = "IN"
    senders("CANBNK", "CANARA")
    senderRegex("""CANBNK|CANARA""")
    reject("""\breceived\s+for\s+canarabank\s+credit\s*card\b""")
    amount("""\bDr\.?\s*(?:INR|Rs\.?|₹)\s*([\d,]+(?:\.\d{1,2})?)""")
    amount("""\bCr\.?\s*(?:INR|Rs\.?|₹)\s*([\d,]+(?:\.\d{1,2})?)""")
    amount("""Rs\.?\s*([\d,]+(?:\.\d{2})?)\s+paid""")
    amount("""INR\s+([\d,]+(?:\.\d{2})?)\s+has\s+been\s+DEBITED""")
    rule("""\bDr\.?\s*(?:INR|Rs\.?|₹)""", ParserTransactionType.EXPENSE, "debit")
    rule("""\bCr\.?\s*(?:INR|Rs\.?|₹)""", ParserTransactionType.INCOME, "credit")
    debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|sent|transferred)\b""")
    creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
    merchant("""by\s+Sender\s+([^,]+?)(?:,\s*IFSC|,\s*Sender\s+A/c|\s*$)""")
    merchant("""\b(?:to|from)\s+([^;]+?)\s*;\s*(?:UPI|IMPS|NEFT|RTGS)""")
    merchant("""\sto\s+([^,;]+?)(?:[,;]\s*UPI|\.|-Canara)""")
    merchant("""\b(DEBITED)\b""")
    matchMerchantAlias("DEBITED", "Canara Bank Debit")
    account("""(?:account|A/C)\s+(?:[X*]+)?\d*(\d{4})\b""")
    reference("""UPI\s+Ref\s+(\d+)""")
    reference("""\b(?:IMPS|NEFT|RTGS)\s*:\s*(\w+)""")
    balance("""(?:Total\s+)?Avail\.?bal\s+INR\s+([\d,]+(?:\.\d{2})?)""")
    indianCommonFields()
}

internal fun unionBankProfile(): BankProfile = bankProfile("UNION_BANK", "Union Bank of India") {
    region = "IN"
    senders("UNIONB", "UNIONBANK", "UBOI")
    senderRegex("""UNIONB|UBOI""")
    amount("""Rs[:.]?\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""INR\s+([0-9,]+(?:\.\d{2})?)""")
    rule("""\bCr\.?\s+(?:Rs|INR)""", ParserTransactionType.INCOME, "credit")
    rule("""\bDr\.?\s+(?:Rs|INR)""", ParserTransactionType.EXPENSE, "debit")
    debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|sent|transferred)\b""")
    creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
    merchant("""\bby\s+MB\s+\d+\s+([^,]+?)\s*,\s*Bal\b""")
    merchant("""(by\s+MB\b)""")
    matchMerchantAlias("by MB", "Mobile Banking Transfer")
    merchant("""(Mob\s+Bk)""")
    matchMerchantAlias("Mob Bk", "Mobile Banking Transfer")
    merchant("""\bUPI[/:]?\s*([^,.\s]+)""")
    merchant("""VPA\s+([^@\s]+)@""")
    merchant("""\bto\s+([^.\n]+?)(?:\s+on|\s+Avl|$)""")
    merchant("""\bfrom\s+([^.\n]+?)(?:\s+on|\s+Avl|$)""")
    merchant("""(ATM)""")
    matchMerchantAlias("ATM", "ATM Withdrawal")
    account("""A/[Cc]\s*[*X](\d{4})""")
    account("""Account\s*[*X](\d{4})""")
    account("""Acc\s*[*X](\d{4})""")
    account("""A/[Cc]\s+(\d{4})""")
    reference("""\bby\s+MB\s+(\d+)""")
    reference("""ref\s+no\s+([\w]+)""")
    reference("""ref[:#]?\s*([\w]+)""")
    reference("""reference[:#]?\s*([\w]+)""")
    reference("""txn[:#]?\s*([\w]+)""")
    balance("""Avl\s+Bal\s+Rs[:.]?\s*([0-9,]+(?:\.\d{2})?)""")
    balance("""Available\s+Balance[:.]?\s*Rs[:.]?\s*([0-9,]+(?:\.\d{2})?)""")
    balance("""Balance[:.]?\s*Rs[:.]?\s*([0-9,]+(?:\.\d{2})?)""")
    balance("""Bal[:.]?\s*Rs[:.]?\s*([0-9,]+(?:\.\d{2})?)""")
    indianCommonFields()
}

internal fun indusIndProfile(): BankProfile = bankProfile("INDUSIND", "IndusInd Bank") {
    region = "IN"
    senders("INDUSB", "INDUSIND")
    senderRegex("""INDUSB|INDUSIND""")
    packages("in.indusind.indie")
    reject("""\bnet\s+interest\b[^\n]*\bdeposit\s+no\b""")
    amount("""(?:INR|Rs\.?|₹)\s*([0-9,]+(?:\.\d{2})?)\s+(?:debited|credited|spent|withdrawn|paid|purchase)""")
    rule(
        """(?=.*\bcard\b)(?=.*\bavl\s+lmt\b)""",
        ParserTransactionType.CREDIT,
        "debit",
    )
    cardWhen("""(?=.*\bcard\b)(?=.*\bavl\s+lmt\b)|\bcredit\s+card\b""")
    debitWhen("""\b(?:spent|debited|purchase|withdrawn|paid|charged|deducted|transferred)\b""")
    creditWhen("""\b(?:credited|deposited|received|refund(?:ed)?)\b""")
    merchant("""refund\s+of\s+(?:INR|Rs\.?|₹)\s*[0-9,]+(?:\.\d{2})?\s+from\s+(.+?)(?:\s+(?:Limited|Ltd\.?|Pvt\.?|Private).*?)?\s+has\s+been\s+credited""")
    merchant("""towards\s+([^@\s]+)@""")
    merchant("""towards\s+(\S+)""")
    merchant("""from\s+account\s+[^\s/]+/([^\s(]+)""")
    merchant("""from\s+([^@\s]+)@""")
    merchant("""from\s+(?!A/?[Cc]\b)(\S+)""")
    merchant("""at\s+([^\n]+?)(?:\s+Ref|\s+on|\.\s|$)""")
    merchant("""/([^/\.\s]+)\.\s*Bal""")
    account("""IndusInd\s+Account\s+[\dX]*(\d{4})\b""")
    account("""(?:IndusInd\s+)?account\s+[X\d]*(\d{4})\b""")
    account("""A/?C\s+[\d*xX#]*(\d{4})\b""")
    reference("""RRN[:\s]+([0-9]+)""")
    reference("""(?:IMPS\s+)?Ref\s+no\.?\s*([0-9]+)""")
    balance("""Avl\s*BAL\s+of\s+INR\s*([0-9,]+(?:\.\d{2})?)""")
    balance("""(?:Avl\s*BAL|Available\s+Balance(?:\s+is)?|Bal)[:\s]+INR\s*([0-9,]+(?:\.\d{2})?)""")
    creditLimit("""Avl\s+Lmt:?\s*(?:INR|Rs\.?)\s*([0-9,]+(?:\.\d{2})?)""")
    indianCommonFields()
}

internal fun idfcFirstProfile(): BankProfile = bankProfile("IDFC_FIRST", "IDFC First Bank") {
    region = "IN"
    senderRegex("""IDFC""")
    amount("""[A-Z]{3}\s+([0-9,]+(?:\.\d{2})?)\s+spent""")
    amount("""Debit\s+Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""debited\s+by\s+Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""debited\s+by\s+INR\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""credited\s+by\s+Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""credited\s+with\s+INR\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""credited\s+by\s+INR\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""interest\s+of\s+Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    cardWhen("""credit\s+card|debit\s+card""")
    debitWhen("""\b(?:debit|debited|spent|withdrawn|withdrawal|paid|transferred|charged|purchased?)\b""")
    creditWhen("""\b(?:credited|deposited|deposit|interest|monthly\s+interest)\b""")
    merchant("""(monthly\s+interest)""")
    matchMerchantAlias("monthly interest", "Interest Credit")
    merchant(""";\s*([A-Z][A-Z0-9\s]+?)\s+credited""")
    merchant("""(?:to|from|at)\s+([a-zA-Z0-9._-]+@[a-zA-Z0-9]+)""")
    merchant("""mobile\s+[X]*(\d{3,4})""")
    merchant("""\b(NEFT)\b""")
    matchMerchantAlias("NEFT", "NEFT Transfer")
    merchant("""\b(RTGS)\b""")
    matchMerchantAlias("RTGS", "RTGS Transfer")
    merchant("""ATM\s+([A-Z]{2}\d+)""")
    merchant("""(cash\s+deposit)""")
    matchMerchantAlias("cash deposit", "Cash Deposit")
    merchant("""(?:to|at|for)\s+([A-Z][A-Z0-9\s&.-]+?)(?:\s+on|\s+New|\.|\,|$)""")
    merchant("""(UPI)""")
    matchMerchantAlias("UPI", "UPI Transaction")
    merchant("""(IMPS)""")
    matchMerchantAlias("IMPS", "IMPS Transfer")
    merchant("""(ATM)""")
    matchMerchantAlias("ATM", "ATM Transaction")
    account("""Credit\s+Card\s+ending\s+[X\d]*(\d{4})\b""")
    account("""A/C\s+[X\d]*(\d{4})\b""")
    reference("""RRN\s+(\d+)""")
    reference("""IMPS\s+Ref\s+no\s+(\d+)""")
    reference("""UPI[:/]\s*([0-9]+)""")
    reference("""(?:txn|transaction)\s*(?:id|ref|no)[:\s]*([A-Z0-9]+)""")
    balance("""New\s+Bal\s*:\s*(?:INR|Rs\.?)\s*([0-9,]+(?:\.\d{2})?)""")
    balance("""New\s+balance\s+is\s+INR\s*([0-9,]+(?:\.\d{2})?)""")
    balance("""Updated\s+balance\s+is\s+INR\s*([0-9,]+(?:\.\d{2})?)""")
    balance("""Available\s+balance\s+Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    indianCommonFields()
}

internal fun yesBankProfile(): BankProfile = bankProfile("YES_BANK", "Yes Bank") {
    region = "IN"
    senders("YESBNK", "YESBANK")
    senderRegex("""YESBNK|YESBANK""")
    amount("""INR\s+([0-9,]+(?:\.\d{2})?)\s+spent""")
    rule(
        """(?=.*\bspent\b)(?=.*\byes\s+bank\s+card\b)(?=.*\bavl\s+lmt\b)""",
        ParserTransactionType.CREDIT,
        "debit",
    )
    cardWhen("""YES\s+BANK\s+Card|SMS\s+BLKCC""")
    debitWhen("""\b(?:debited|withdrawn|spent|charged|paid|purchased?|deducted|transferred)\b""")
    creditWhen("""\b(?:credited|deposited|received|refund(?:ed)?)\b""")
    merchant("""@UPI_([^0-9]+?)(?:\s+\d{2}-\d{2}-\d{4})""")
    merchant("""@UPI_([A-Z\s]+)""")
    account("""YES\s+BANK\s+Card\s+[X\d]*(\d{4})\b""")
    account("""SMS\s+BLKCC\s+(\d{4})""")
    creditLimit("""Avl\s+Lmt\s+INR\s+([0-9,]+(?:\.\d{2})?)""")
    indianCommonFields()
}

internal fun federalProfile(): BankProfile = bankProfile("FEDERAL", "Federal Bank") {
    region = "IN"
    senderRegex("""FEDBNK|FEDERAL|FEDFIB|FEDSMS|FEDSCP""")
    amount("""₹\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""INR\s+([0-9,]+(?:\.\d{2})?)\s+spent""")
    amount("""you've\s+received\s+INR\s+([0-9,]+(?:\.\d{2})?)""")
    amount("""Rs\s+([0-9,]+(?:\.\d{2})?)\s+debited""")
    amount("""Rs\s+([0-9,]+(?:\.\d{2})?)\s+sent""")
    amount("""Rs\s+([0-9,]+(?:\.\d{2})?)\s+credited""")
    amount("""has\s+received\s+Rs\s+([0-9,]+(?:\.\d{2})?)\s+from""")
    amount("""withdrawn\s+Rs\s+([0-9,]+(?:\.\d{2})?)""")
    rule(
        """has\s+received\s+Rs\s+[\d,.]+\s+from\s+your\s+A/c""",
        ParserTransactionType.EXPENSE,
        "debit",
    )
    rule(
        """received\s+your\s+payment\b[^\n]*\bcredit\s+card\b""",
        ParserTransactionType.TRANSFER,
        "debit",
        "transfer",
    )
    rule(
        """(?=.*credit\s+card)(?=.*\b(?:spent|was\s+successful|txn\s+of)\b)""",
        ParserTransactionType.CREDIT,
        "debit",
    )
    rule(
        """(?=.*(?:e-mandate|payment\s+of))(?=.*processed\s+successfully)""",
        ParserTransactionType.EXPENSE,
        "debit",
    )
    cardWhen("""credit\s+card|debit\s+card|card\s+xx\*\*|card\s+ending\s+with|INR\s+[\d,.]+\s+spent""")
    debitWhen("""\b(?:sent\s+via\s+upi|debited|withdrawn|spent|paid|charged|purchased?|deducted|transferred)\b""")
    creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
    merchant("""(withdrawn)""")
    matchMerchantAlias("withdrawn", "Cash Withdrawal")
    merchant("""^([A-Z][A-Za-z0-9\s]+?)\s+has\s+received\s+Rs""")
    merchant("""\bat\s+([^\s@]+)@[^\s]*\s+on\s+your\b""")
    merchant("""\bat\s+([^\n]+?)\s+on\s+your\b""")
    merchant("""\bat\s+([^.\n]+?)\s+on\s+\d""")
    merchant("""payment\s+of\s+[^.]+?\s+for\s+([^.\n]+?)\s+via\s+e-mandate""")
    merchant("""\bto\s+VPA\s+([^@\s]+)@""")
    matchMerchantAlias("swiggy", "Swiggy")
    matchMerchantAlias("zomato", "Zomato")
    matchMerchantAlias("amazon", "Amazon")
    matchMerchantAlias("flipkart", "Flipkart")
    matchMerchantAlias("myntra", "Myntra")
    matchMerchantAlias("uber", "Uber")
    matchMerchantAlias("ola", "Ola")
    matchMerchantAlias("paytm", "Paytm")
    matchMerchantAlias("bharatpe", "BharatPe")
    matchMerchantAlias("meesho", "Meesho")
    matchMerchantAlias("rapido", "Rapido")
    merchant("""\bvia\s+UPI\s+to\s+([^@\s]+)@\S*?\.?\s+Ref\b""")
    merchant("""\bto\s+([^.\n]+?)(?:\.\s*Ref|Ref\s+No|$)""")
    merchant("""It\s+was\s+sent\s+by\s+([^.\n]+?)(?:\s+on|$)""")
    merchant("""\bfrom\s+([^.\n]+?)(?:\.\s*|$)""")
    merchant("""(cash\s+deposit)""")
    matchMerchantAlias("cash deposit", "Cash Deposit")
    account("""(?:credit|debit)\s+card\s+ending\s+with\s+(\d{4})""")
    account("""card\s+XX\*\*?(\d{4})""")
    account("""(?:Federal\s+Bank\s+)?(?:Debit|Credit)\s+Card\s+(\d{4})""")
    account("""A/c\s+[X*\d]*(\d{4})\b""")
    account("""Account\s+[X*\d]*(\d{4})\b""")
    indianCommonFields()
}

internal fun auSmallFinanceProfile(): BankProfile = bankProfile("AU_SMALL_FINANCE", "AU Small Finance Bank") {
    region = "IN"
    senders("AUBANK", "AUSFB")
    senderRegex("""AUBANK|AUSFB""")
    amount("""Credited\s+INR\s+([0-9,]+(?:\.\d{2})?)\s+to""")
    amount("""Debited\s+INR\s+([0-9,]+(?:\.\d{2})?)\s+from""")
    amount("""\b(?:Dr|Cr)\s+INR\s+([0-9,]+(?:\.\d{2})?)""")
    amount("""INR\s+([0-9,]+(?:\.\d{2})?)\s+spent""")
    amount("""withdrawn\s+INR\s+([0-9,]+(?:\.\d{2})?)""")
    rule(
        """\b(?:refund(?:ed)?|credited|payment\s+(?:received|credited)|cashback\s+credited|reversed\s+to)\b""",
        ParserTransactionType.CREDIT,
        "credit",
    )
    rule("""\bcredit\s+card\b""", ParserTransactionType.CREDIT, "debit")
    cardWhen("""\bcredit\s+card\b""")
    rule("""\bDr\s+INR\b""", ParserTransactionType.EXPENSE, "debit")
    rule("""\bCr\s+INR\b""", ParserTransactionType.INCOME, "credit")
    creditWhen("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
    debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|transferred)\b""")
    merchant("""spent\s+at\s+(.+?)\s+on\s+(?:AU\s+Bank|$)""")
    merchant("""UPI/(?:DR|CR)/\d+/([^/]+)/[A-Z]{4}\d*/\d+""")
    merchant("""UPI/(?:DR|CR)/\d+/(?!Bank\s+Account\s+X+)([^/\n]+?)(?:/[A-Z]|/\s|\n|$)""")
    merchant("""Ref\s+UPI/[^/]+/[^/]+/[^/]+\s+([^(]+)\([^)]+\)""")
    merchant("""UPI/[^/]+/[^/]+/[^/]+\s+[^(]*\(([^)]+)\)""")
    merchant("""(ATM)""")
    matchMerchantAlias("ATM", "ATM Withdrawal")
    merchant("""(withdrawn)""")
    matchMerchantAlias("withdrawn", "ATM Withdrawal")
    merchant("""(?:to|from)\s+(?!A/c)([^.\n]+?)(?:\.\s*|$)""")
    account("""A/c\s+[A-Za-z]*\d*(\d{4})\b""")
    balance("""Bal\s+INR\s+([0-9,]+(?:\.\d{2})?)""")
    indianCommonFields()
}

internal fun equitasProfile(): BankProfile = bankProfile("EQUITAS", "Equitas Small Finance Bank") {
    region = "IN"
    senderRegex("""EQUTAS|EQUITA|EQUITS|EQUITAS""")
    amount("""INR\s+([0-9,]+(?:\.\d{2})?)\s+(?:debited|credited)""")
    debitWhen("""\b(?:debited|withdrawn|paid|transferred)\b""")
    creditWhen("""\b(?:credited|deposited|received|refund(?:ed)?)\b""")
    merchant("""on\s+\d{2}-\d{2}-\d{2}\s+to\s+([^.]+?)(?:\.\s*Avl|\.\s*Not|\.Not|\.$)""")
    merchant("""to\s+([^.]+?)\s+on\s+\d{2}[-/]\d{2}[-/]\d{2,4}""")
    merchant("""on\s+\d{2}-\d{2}-\d{2}\s+from\s+([^.]+?)(?:\.\s*Avl|\.\s*Not|\.Not|\.$)""")
    merchant("""from\s+([^.]+?)\s+on\s+\d{2}[-/]\d{2}[-/]\d{2,4}""")
    merchant("""(via\s+UPI)""")
    matchMerchantAlias("via UPI", "UPI Transaction")
    account("""Equitas-[X\d]*(\d{4})\b""")
    account("""(?:Equitas\s+)?A/c\s+[X\d]*(\d{4})\b""")
    reference("""-?Ref[:\s]*([A-Z0-9]+)""")
    balance("""(?:Avl\s+Bal\s+is|Bal)\s+INR\s+([0-9,]+(?:\.\d{2})?)""")
    indianCommonFields()
}

internal fun indianBankProfile(): BankProfile = bankProfile("INDIAN_BANK", "Indian Bank") {
    region = "IN"
    senders("INDBNK", "INDIAN", "INDIANBK")
    senderRegex("""INDBNK|INDIAN\s*BANK|INDIANBANK|INDIANBK""")
    amount("""debited\s+Rs\.?\s*(\d+(?:,\d{3})*(?:\.\d{2})?)""")
    amount("""credited\s+Rs\.?\s*(\d+(?:,\d{3})*(?:\.\d{2})?)""")
    amount("""Rs\.?\s*(\d+(?:,\d{3})*(?:\.\d{2})?)\s+credited\s+to""")
    amount("""withdrawn\s+Rs\.?\s*(\d+(?:,\d{3})*(?:\.\d{2})?)""")
    amount("""UPI\s+payment\s+of\s+Rs\.?\s*(\d+(?:,\d{3})*(?:\.\d{2})?)""")
    amount("""Sent\s+Rs\.?\s*(\d+(?:,\d{3})*(?:\.\d{2})?)""")
    debitWhen("""\b(?:debited|withdrawn|sent\s+rs)\b""")
    debitWhen("""\bUPI\s+payment\b""")
    creditWhen("""\b(?:credited|deposited|received|refund(?:ed)?)\b""")
    merchant("""to\s+([^.\n]+?)\.RRN\b""")
    merchant("""to\s+([^.\n]+?)(?:\.\s*UPI:|UPI:|$)""")
    merchant("""from\s+([^.\n]+?)(?:\.\s*UPI:|UPI:|$)""")
    merchant("""VPA\s+([\w.-]+)@""")
    merchant("""ATM\s+(?:withdrawal\s+)?at\s+([^.\n]+?)(?:\s+on|$)""")
    account("""A/c\s+[X*\d]*(\d{4})\b""")
    account("""Account\s+[X*\d]*(\d{4})\b""")
    account("""A/c\s+ending\s+(\d{4})""")
    reference("""UPI:(\d+)""")
    reference("""UPI\s+Ref\s+no\s+(\d+)""")
    reference("""RRN\s+(\d+)""")
    reference("""Ref\s+No\.?\s*(\w+)""")
    reference("""Transaction\s+ID:?\s*(\w+)""")
    balance("""Bal[:\s-]+Rs\.?\s*(\d+(?:,\d{3})*(?:\.\d{2})?)""")
    balance("""Available\s+Balance:?\s+Rs\.?\s*(\d+(?:,\d{3})*(?:\.\d{2})?)""")
    indianCommonFields()
}

internal fun centralBankProfile(): BankProfile = bankProfile("CENTRAL_BANK", "Central Bank of India") {
    region = "IN"
    senderRegex("""CENTBK|CBOI|CENTRAL""")
    amount("""(?:Credited|Debited)\s+by\s+Rs\.?\s*([\d,]+(?:\.\d{2})?)""")
    amount("""Rs\.?\s*([\d,]+(?:\.\d{2})?)\s+(?:credited|debited)""")
    creditWhen("""\b(?:credited|deposited|received)\b""")
    debitWhen("""\b(?:debited|withdrawn|paid)\b""")
    merchant("""\bBy[.\s]+(?!Rs\.?|INR)([A-Za-z][^.\n]{1,60}?)(?:\s*-?CBoI|\s*-?CBOI|\s*-?CENTBK|$)""")
    merchant("""\bfrom\s+([A-Z0-9]+|[^\s]+?)(?:\s+via|\s+Ref|\.|$)""")
    merchant("""\bto\s+([^\s]+?)(?:\s+via|\s+Ref|\.|$)""")
    account("""A/c\s+[xX*\d]*(\d{4})\b""")
    account("""account\s+[xX*\d]*(\d{4})\b""")
    account("""A/C\s+ending\s+[xX*]*(\d{4})\b""")
    reference("""Ref\s+No\.?\s*(\w+)""")
    balance("""Total\s+Bal\s+Rs\.?\s*([\d,]+(?:\.\d{2})?)""")
    balance("""Clear\s+Bal\s+Rs\.?\s*([\d,]+(?:\.\d{2})?)""")
    indianCommonFields()
}

internal fun karnatakaProfile(): BankProfile = bankProfile("KARNATAKA", "Karnataka Bank") {
    region = "IN"
    senderRegex("""KARNATAKA\s*BANK|KARNATAKABANK|KBLBNK|KTKBANK|KARBANK""")
    amount("""DEBITED\s+for\s+Rs\.?([0-9,]+(?:\.\d{2})?)/?\-?""")
    amount("""credited\s+by\s+Rs\.?([0-9,]+(?:\.\d{2})?)""")
    debitWhen("""\b(?:debited|withdrawn|spent|paid|charged|purchased?|deducted|transferred)\b""")
    creditWhen("""\b(?:credited|deposited|received|refund(?:ed)?)\b""")
    merchant("""ACH[A-Za-z]*-([^/]+)/""")
    merchant("""from\s+(.+?)\s+on\s+\d""")
    merchant("""trf\s+to\s+(.+?)\s*\.\s*(?:UPI\b|For\b|$)""")
    merchant("""(LIC\s+of\s+India)""")
    matchMerchantAlias("LIC of India", "LIC of India")
    merchant("""(UPI)""")
    matchMerchantAlias("UPI", "UPI Transaction")
    account("""Account\s+[xX\d]*(\d{4})[xX]*\b""")
    account("""a/c\s+[xX\d]*(\d{4})[xX]*\b""")
    reference("""UPI\s+Ref\s+no\s+([0-9]+)""")
    balance("""Balance\s+is\s+Rs\.?([0-9,]+(?:\.\d{2})?)""")
    indianCommonFields()
}

internal fun cityUnionProfile(): BankProfile = bankProfile("CITY_UNION", "City Union Bank") {
    region = "IN"
    senders("CUBANK", "CUBLTD", "CUB")
    senderRegex("""CUBANK|CUBLTD|\bCUB\b""")
    amount("""debited\s+for\s+Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""credited\s+for\s+Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""credited\s+with\s+INR\s*([0-9,]+(?:\.\d{2})?)""")
    amount("""debited\s+with\s+(?:Rs\.?|INR)?\s*([0-9,]+(?:\.\d{1,2})?)""")
    merchantWith("""credited\s+to\s+a/c\s+no\.\s+([A-Z0-9]+)""") { match ->
        "UPI Transfer to A/C XX${match.groupValues[1].takeLast(4)}"
    }
    merchantWith("""debited\s+from\s+a/c\s+no\.\s+([A-Z0-9]+)""") { match ->
        "UPI Transfer from A/C XX${match.groupValues[1].takeLast(4)}"
    }
    rule("""\byour\s+a/c[^\n]*\bis\s+credited\b""", ParserTransactionType.INCOME, "credit")
    rule("""\byour\s+a/c[^\n]*\bis\s+debited\b""", ParserTransactionType.EXPENSE, "debit")
    debitWhen("""\bdebited\b""")
    creditWhen("""\b(?:credited|neft\s+trf)\b""")
    merchant("""BY\s+NEFT\s+TRF:([^:]+)""")
    merchant("""(NEFT\s+TRF)""")
    matchMerchantAlias("NEFT TRF", "NEFT Transfer")
    merchant("""towards\s+(.+?)\s+UPI\s+Autopay""")
    merchant("""credited\s+to\s+a/c\s+no\.\s+([A-Z0-9]+)""")
    merchant("""debited\s+from\s+a/c\s+no\.\s+([A-Z0-9]+)""")
    merchant("""(UPI\s+Ref)""")
    matchMerchantAlias("UPI Ref", "UPI Transfer")
    merchant("""(credited\s+to\s+a/c|debited\s+from\s+a/c)""")
    matchMerchantAlias("credited to a/c", "Account Transfer")
    matchMerchantAlias("debited from a/c", "Account Transfer")
    account("""Your\s+a/c\s+no\.\s+[X\d]*(\d{4})\b""")
    account("""Savings\s+No\s+[X\d]*(\d{4})\b""")
    reference("""\(UPI\s+Ref\s+no\s+(\d+)\)""")
    reference("""NEFT[:/]\s*([A-Z0-9]+)""")
    balance("""Avl\s+Bal\s+([0-9,]+(?:\.\d{2})?)""")
    indianCommonFields()
}

internal fun jkBankProfile(): BankProfile = bankProfile("JK_BANK", "JK Bank") {
    region = "IN"
    senders("JKBANK", "JKB", "JKBANKL", "JKBNK")
    senderRegex("""^[A-Z]{2}-JKB.*$|^JKBANK-[A-Z]+$|^JKB-[A-Z]+$""")
    reject("""\byour\s+(?:rtgs|neft|imps)\s+txn\b[^\n]*\bhas\s+been\s+credited\b""")
    rule(
        """\b(?:clearing\s+corpo|indian\s+clearing|nse\s+clearing|bse\s+clearing|iccl|nscl)\b""",
        ParserTransactionType.INVESTMENT,
        "debit",
    )
    debitWhen("""\b(?:has\s+been\s+debited|debited|withdrawn|spent|charged|paid|purchase|transferred)\b""")
    creditWhen("""\b(?:has\s+been\s+credited|credited|deposited|received|refund(?:ed)?|cashback)\b""")
    merchant("""Amt\s+received\s+from\s+([^h]+?)(?:\s+having\s+A/C|$)""")
    merchant("""received\s+from\s+([^.\n]+?)(?:\s+having|\s+with|$)""")
    merchant("""(TIN/Tax\s+Informat\w*)""")
    matchMerchantAlias("TIN/Tax Information", "Tax Information Network")
    merchant("""(ATM\s+RECOVERY)""")
    matchMerchantAlias("ATM RECOVERY", "ATM Recovery Charge")
    merchant("""towards\s+([^.\n]+?)(?:\.\s*Avl|\.\s*Available|\.\s*To\s+dispute|$)""")
    merchant("""(?:Debited|Credited)\s+by\s+INR\s+[\d,]+(?:\.\d{2})?\s+at\s+[\d:]+\s+by\s+([^.\n]+?)(?:\.|Available|$)""")
    merchant("""by\s+([^.\n]+?)(?:\.|Available|$)""")
    merchant("""via\s+UPI\s+from\s+([^.\n]+?)\s+on""")
    merchant("""mTFR/\d+/([^.\n]+?)(?:\.|A/C|$)""")
    merchant("""to\s+([^@\s]+)@""")
    merchant("""to\s+([^.\n]+?)\s+via\s+UPI""")
    merchant("""(via\s+UPI)""")
    matchMerchantAlias("via UPI", "UPI")
    merchant("""from\s+([^.\n]+?)(?:\s+on|\s+Ref|$)""")
    merchant("""at\s+([^.\n]+?)(?:\s+on|\s+Ref|$)""")
    merchant("""for\s+([^.\n]+?)(?:\s+on|\s+Ref|$)""")
    merchant("""(ATM)""")
    matchMerchantAlias("ATM", "ATM")
    account("""JK\s+Bank\s+A/c\s+no\.\s+[X\d]*(\d{4})\b""")
    account("""A/c\s+[X\d]*(\d{4})\b""")
    account("""Account\s+[X\d]*(\d{4})\b""")
    account("""A/c\s+ending\s+(\d{4})""")
    reference("""RRN\s+No\.?\s*(\d+)""")
    reference("""UPI\s+Ref[:\s]+(\d+)""")
    reference("""txn\s+Ref[:\s]+([A-Z0-9]+)""")
    reference("""Reference[:\s]+([A-Z0-9]+)""")
    reference("""Ref\s+No[:\s]+([A-Z0-9]+)""")
    balance("""Available\s+Bal\s+is\s+INR\s*([0-9,]+(?:\.\d{2})?)""")
    balance("""A/C\s+Bal\s+is\s+INR\s*([0-9,]+(?:\.\d{2})?)""")
    balance("""Avl\s+Bal[:\s]+Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    balance("""Balance[:\s]+Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    balance("""Bal\s+Rs\.?\s*([0-9,]+(?:\.\d{2})?)""")
    indianCommonFields()
    hashWith { ctx, parsed ->
        val normalizedAmount = BigDecimal.valueOf(parsed.amount)
            .setScale(2, RoundingMode.HALF_UP).toPlainString()
        val reference = parsed.ref
        val timePatterns = listOf(
            Regex("""at\s+(\d{1,2}:\d{2}(?::\d{2})?)""", RegexOption.IGNORE_CASE),
            Regex("""on\s+(\d{1,2}-\w{3}-\d{2,4})""", RegexOption.IGNORE_CASE),
        )
        val transactionTime = timePatterns.firstNotNullOfOrNull { re ->
            re.find(ctx.body)?.groupValues?.get(1)
        }
        val normalizedBalance = parsed.balanceAfter?.let {
            BigDecimal.valueOf(it).setScale(2, RoundingMode.HALF_UP).toPlainString()
        }
        val hashData = when {
            reference != null && transactionTime != null ->
                "JKBANK|$normalizedAmount|REF:$reference|TIME:$transactionTime"
            reference != null -> "JKBANK|$normalizedAmount|REF:$reference"
            transactionTime != null && normalizedBalance != null ->
                "JKBANK|$normalizedAmount|TIME:$transactionTime|BAL:$normalizedBalance"
            transactionTime != null -> "JKBANK|$normalizedAmount|TIME:$transactionTime"
            normalizedBalance != null ->
                "JKBANK|$normalizedAmount|${ctx.sender}|BAL:$normalizedBalance"
            else -> "${ctx.sender}|$normalizedAmount|${ctx.timestampMs}"
        }
        ParserHashing.md5Hex(hashData)
    }
}

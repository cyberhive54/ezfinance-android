package com.ezfinance.app.data.capture

private fun titleCaseLegacy(raw: String): String =
    raw.trim().split(Regex("""\s+""")).joinToString(" ") { word ->
        word.lowercase().replaceFirstChar { it.uppercase() }
    }

private fun cleanTzMerchant(raw: String): String =
    raw.replace(Regex("""\s*\([^)]*\)\s*$"""), "")
        .replace(Regex("""\s+on\s+\d.*""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+tarehe\s+\d.*""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+for\s+account.*""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+Total\s+fee.*""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*,.*$"""), "")
        .replace(Regex("""\.\s*$"""), "")
        .replace(Regex("""\s*-\s*$"""), "")
        .trim()

private fun lastFourDigits(raw: String): String? =
    raw.filter { it.isDigit() }.takeLast(4).takeIf { it.isNotEmpty() }

/**
 * Profile-specific declarative corrections for data-driven legacy profiles whose
 * message grammar differs from the shared [internationalCommonFields] /
 * [indianCommonFields] defaults. Called before shared fields are added so custom
 * patterns and rules take precedence.
 */
internal fun BankProfileBuilder.applyLegacyProfileCustomizations(profileId: String) {
    when (profileId) {
        // ---------------- remaining Indian profiles ----------------
        "SARASWAT_BANK" -> {
            debitWhen("""\b(?:is\s+debited|debited\s+with|withdrawn)\b""")
            creditWhen("""\b(?:is\s+credited|credited\s+with)\b""")
            merchantWith("""\btowards\s+(.+?)(?:\.\s*Current|\s*Current|$)""") { match ->
                match.groupValues[1].trim()
                    .replace(Regex("""^(?i)ACH\s+(?:Credit|Debit):\s*"""), "")
                    .replace(Regex("""(?i)\s+(?:LIMITED|LTD\.?|PVT\.?|PRIVATE\s+LIMITED)$"""), "")
                    .trim()
            }
            merchantWith("""\bfor\s+([A-Za-z.]+?)(?:\.\s+Current|\s+Current|$)""") { match ->
                val value = match.groupValues[1].trim().removeSuffix(".")
                when (value.uppercase()) {
                    "S.I", "SI" -> "Standing Instruction"
                    "NEFT" -> "NEFT Transfer"
                    "RTGS" -> "RTGS Transfer"
                    "IMPS" -> "IMPS Transfer"
                    else -> value
                }
            }
            merchantWith("""\b(?:ATM|withdrawn)\b""") { "ATM Withdrawal" }
            account("""A/c\s+no\.\s+(?:ending\s+with\s+)?\d*(\d{4})\b""")
            account("""account\s+no\.\s+ending\s+with\s+(\d{4})""")
        }
        "SLICE" -> {
            rule("""\btransaction\b[\s\S]*\b(?:successful|success|approved|confirmed)\b""", ParserTransactionType.EXPENSE, "debit")
            cardWhen("""\btransaction\s+of\b[\s\S]*\bat\s""")
            merchantWith("""\bat\s+(.+?)(?:\s+from\b|\s+on\b|\s+is\b|\.\s|$)""") { it.groupValues[1].trim() }
            merchantWith("""\bto\s+(.+?)(?:\s+on\b|\s+via\b|\.\s|$)""") { it.groupValues[1].trim() }
            merchantWith("""\b(?:from|to)\s+(.+?)(?:\s+in\s+your\b|\s+on\b|\s+via\b|\s+is\b|\s*\(|\.\s|$)""") { it.groupValues[1].trim() }
        }
        "KERALA_BANK" -> {
            amount("""(?:credited|debited)\s+with\s+([0-9,]+(?:\.[0-9]{2})?)""")
            debitWhen("""\bis\s+debited\b""")
            creditWhen("""\bis\s+credited\b""")
            merchantWith("""\bby\s+(.+?)(?:\s+From\s*:|\s*-\s*Kerala\s+Bank|\.|$)""") { it.groupValues[1].trim() }
            balance("""Balance\s+is\s+(-?[0-9,]+(?:\.[0-9]{2})?)""")
        }
        "BANK_OF_INDIA" -> {
            debitWhen("""\bdebited\b[\s\S]*\band\s+credited\s+to\b""")
            creditWhen("""\bcredited\b[\s\S]*\band\s+debited\s+from\b""")
            merchantWith("""credited\s+to\s+([^.\n]+?)(?:\s+via|\s+Ref|\s+on|$)""") { it.groupValues[1].trim() }
            merchantWith("""\bBy\s+NEFTINWARD\s+[^/]+/(.+?)(?:\s*\.Avl|\s*\.|-BOI|$)""") { it.groupValues[1].trim() }
            merchantWith("""\btowards\s+([^,\n]+?)(?:\s+for|\s*,|$)""") { match ->
                match.groupValues[1].trim().replace(Regex("""\s*-\s*Autopa.*$""", RegexOption.IGNORE_CASE), "").trim()
            }
            merchantWith("""\bvia\s+([A-Za-z0-9]+)""") { it.groupValues[1].trim() }
        }
        "JANA_SMALL_FINANCE_BANK" -> {
            merchantWith("""credited[\s\S]*?\bfrom\s+(.+?)(?:\.\s|\s+UPI\b|\s+on\b|$)""") { match ->
                match.groupValues[1].substringBefore('@').trim().trimEnd('.', ',', ';').trim()
            }
            merchantWith("""debited[\s\S]*?\bto\s+(.+?)(?:\.\s|\s+UPI\b|\s+on\b|$)""") { match ->
                match.groupValues[1].substringBefore('@').trim().trimEnd('.', ',', ';').trim()
            }
            accountWith("""acct\s+([X*\d]+)""") { lastFourDigits(it.groupValues[1]) }
        }
        "SOUTH_INDIAN_BANK" -> {
            merchantWith("""(?:DEBIT|CREDIT)\s*:?\s*(?:Rs\.?|INR)?\s*[0-9,.]+\s+(.+?)(?:\s+Bal\b|\.|$)""") {
                it.groupValues[1].trim()
            }
        }
        "DHANLAXMI_BANK" -> {
            merchant("""(?:from|to)\s+(A/c\s+[Xx*\d]+)(?![\s\S]*\bto\s+[A-Za-z])""")
        }
        // ---------------- international profiles ----------------
        "LIV_BANK" -> {
            merchantWith("""\bhas\s+been\s+credited\s+to\s+account\b""") { "Account Credit" }
            accountWith("""account\s+([0-9XxOo]+)""") { lastFourDigits(it.groupValues[1]) }
        }
        "DISCOVER_CARD" -> {
            debitWhen("""\btransaction\b""")
        }
        "OLD_HICKORY" -> {
            debitWhen("""\btransaction\b""")
            merchantWith("""\btransaction\b""") { "Transaction Alert" }
        }
        "NAVY_FEDERAL" -> {
            debitWhen("""\b(?:transaction|withdrawn)\b""")
            merchantStopWords("your acct")
            accountWith("""acct\.?\s+end\.?\s+in\s+(\d{4})""") { it.groupValues[1] }
        }
        "ALECU_BANK" -> {
            merchantWith("""\bfrom\s+([^\n]+?)\s+for\s+(?:\$|[A-Z]{3}\b)""") { it.groupValues[1].trim() }
            accountWith("""account\s+\*?([0-9=]+)""") { lastFourDigits(it.groupValues[1].replace("=", "")) }
        }
        "MASHREQ_BANK" -> {
            rule("""debit\s+card[\s\S]*?\bfor\s+[A-Z]{3}\s+[0-9,]""", ParserTransactionType.EXPENSE, "debit")
            rule("""credit\s+card[\s\S]*?\bfor\s+[A-Z]{3}\s+[0-9,]""", ParserTransactionType.CREDIT, "debit")
            rule("""card\s+ending[\s\S]*?\bfor\s+[A-Z]{3}\s+[0-9,][\s\S]*?(?:Avl\.?\s*Limit|Available\s+Limit)""", ParserTransactionType.CREDIT, "debit")
            rule("""\batm\b[\s\S]*\bwithdrawn\b""", ParserTransactionType.EXPENSE, "debit")
            rule("""\batm\b[\s\S]*\bdeposited\b""", ParserTransactionType.INCOME, "credit")
            rule("""\btransfer\b""", ParserTransactionType.TRANSFER, "debit")
            creditWhen("""\bcredited\b""")
            debitWhen("""\bdebited\b""")
            cardWhen("""debit\s+card|credit\s+card|card\s+ending""")
            merchantWith("""\bat\s+([^,\n]+?)\s+on\s+\d{1,2}-[A-Z]{3}-\d{4}""") { it.groupValues[1].trim() }
            merchantWith("""\batm\b[\s\S]*\bwithdrawn\b""") { "ATM Withdrawal" }
            merchantWith("""\btransfer\b""") { "Transfer" }
            reference("""\bon\s+(\d{1,2}-[A-Z]{3}-\d{4}\s+\d{1,2}:\d{2}\s+[AP]M)""")
            balance("""Available Balance is\s+[A-Z]{3}\s+(?:X,?)?([0-9][0-9,]*(?:\.\d{2})?)""")
        }
        "STANDARD_BANK_MOZAMBIQUE" -> {
            amount("""\bde\s+([0-9]{1,3}(?:\.[0-9]{3})*,[0-9]{2})""")
            accountWith("""na\s+sua\s+conta\s+(\d+)""") { lastFourDigits(it.groupValues[1]) }
            merchantWith("""\d{2}:\d{2},\s+([^.]+?)\.\s*Comissao""") { it.groupValues[1].trim() }
        }
        "E_MOLA" -> {
            amount("""(?:transfered|received|withdrew)\s+([0-9,]+(?:\.[0-9]{2})?)\s*MT""", "MZN")
            debitWhen("""(?:transfered|withdrew|withdrawn)""")
            creditWhen("""received""")
            merchantWith("""\bname:\s*([^,]+?)\s+at\s+\d{2}:\d{2}:\d{2}""") { it.groupValues[1].trim() }
            merchantWith("""\bName\s+([^,]+?)\s+at\s+\d{2}:\d{2}:\d{2}""") { it.groupValues[1].trim() }
            reference("""Transaction\s+ID:?\s*([A-Za-z0-9.]+)""")
        }
        "MILLENNIUM_BIM" -> {
            accountWith("""A\s+conta\s+(\d+)""") { lastFourDigits(it.groupValues[1]) }
        }
        "M_PESA_MOZAMBIQUE" -> {
            debitWhen("""\b(?:transferiste|levantaste|levantou|comprou|operacao\s+de\s+compra)\b""")
            creditWhen("""\b(?:recebeste|recebeu|depositaste|depositou)\b""")
            merchantWith("""\bno\s+agente\s+(?:\d+[Xx*\d]*\s*-\s*)?([A-Za-z][A-Za-z .'-]+?)(?:\s*\.\.\.|\s*$)""") {
                it.groupValues[1].trim()
            }
            reference("""(?:Confirmado|Confirmada)\s+([A-Z0-9]+)""")
        }
        "M_PESA_TANZANIA" -> {
            creditWhen("""\b(?:umepokea|received)\b""")
            debitWhen("""\b(?:sent\s+to|paid\s+to|withdraw|deducted)\b""")
            reference("""^\s*([A-Z0-9]{8,12})\s+(?:Confirmed|confirmed|imethibitishwa)""")
            reference("""TIPS\s+Reference[:\s]+([A-Z0-9]+)""")
            merchantWith("""\bWithdraw\s+(?:TZS|Tshs?|Tsh)""") { "Agent Withdrawal" }
            merchantWith("""\brepayment of\s+(.+?)\s+service""") { it.groupValues[1].trim() }
            merchantWith("""\bsent to business\s+(.+?)(?:\s+on\s+\d|\s+for\s+account|\s+Total\s+fee|$)""") {
                cleanTzMerchant(it.groupValues[1])
            }
            merchantWith("""\bsent to\s+(.+?)\s+for\s+account""") { cleanTzMerchant(it.groupValues[1]) }
            merchantWith("""\bsent to\s+(.+?)(?:\s*\(|\s+on\s+\d|\s+Total\s+fee|$)""") { cleanTzMerchant(it.groupValues[1]) }
            merchantWith("""\bpaid to\s+(.+?)(?:\s+for\s+account|\s+on\s+\d|\s*\(Merchant|\s+and\s+charged|$)""") {
                cleanTzMerchant(it.groupValues[1])
            }
            merchantWith("""\breceived\s+a\s+payment\s+of\s+(?:TZS|Tshs?|Tsh)\s*[0-9,]+(?:\.[0-9]{1,2})?\s+from\s+(.+?)(?:\s+on\s+\d|$)""") {
                cleanTzMerchant(it.groupValues[1].replace(Regex("""^\d+\s*-\s*"""), ""))
            }
            merchantWith("""\bkutoka\s+(.+?)(?:\s*,|\s+Akaunti|\s+tarehe|$)""") { cleanTzMerchant(it.groupValues[1]) }
            merchantWith("""\breceived\s+(?:TZS|Tshs?|Tsh)\s*[0-9,]+(?:\.[0-9]{1,2})?\s+from\s+(.+?)(?:\s*\(|\s+on\s+\d|$)""") {
                cleanTzMerchant(it.groupValues[1])
            }
            hashWith { _, parsed -> parsed.ref?.takeIf { it.isNotBlank() }?.let { "mpesa-tz:$it" } }
        }
        "SELCOM_PESA" -> {
            reference("""^\s*([A-Z0-9]{8,9})\s+(?:Confirmed|Accepted)""")
            reference("""TIPS\s+Reference[:\s]+([A-Z0-9]+)""")
            merchantWith("""\bfrom\s+([A-Z][A-Za-z\s]+?)(?:\s+-\s+[^(]+)?\s*\([^)]+\)""") { it.groupValues[1].trim() }
            merchantWith("""\bto\s+([A-Z][A-Za-z\s]+?)(?:\s+-\s+[^(]+)?\s*\([^)]+\)""") { it.groupValues[1].trim() }
            merchantWith("""\bpaid\s+TZS\s+[0-9,]+(?:\.[0-9]{2})?\s+to\s+([A-Za-z0-9\s]+?)(?:\s+using|\s+on)""") {
                it.groupValues[1].trim()
            }
            merchantWith("""\bat\s+ATM\s+-?\s*([^u]+?)(?:\s+using|$)""") { match ->
                val loc = match.groupValues[1].trim()
                if (loc.isNotEmpty()) "ATM - $loc" else "ATM Withdrawal"
            }
            merchantWith("""\bwithdrawn\b[\s\S]*\bATM\b""") { "ATM Withdrawal" }
        }
        "CRDB_BANK" -> {
            rule("""\bumepokea\b""", ParserTransactionType.INCOME, "credit")
            rule("""\b(?:umefanikiwa kutuma|umetuma)\b""", ParserTransactionType.EXPENSE, "debit")
            rule("""\b(?:withdrawn|paid:|malipo yamekamilika|imelipwa)\b""", ParserTransactionType.EXPENSE, "debit")
            rule("""\b(?:received|deposited)\b""", ParserTransactionType.INCOME, "credit")
            rule("""\b(?:kwenda|muamala umefanikiwa)\b""", ParserTransactionType.EXPENSE, "debit")
            amount("""Paid:.*?\b[A-Z]{3}\s*([0-9][0-9,]*(?:\.\d{1,2})?)\s*Card:""")
            amount("""TZS\s*([0-9][0-9,]*(?:\.\d{1,2})?)""", "TZS")
            cardWhen("""\bCard:?\s*[0-9*]+""")
            merchantWith("""Paid:\s*(.+?)\s+[A-Z]{3}\s+[0-9]""") { it.groupValues[1].trim().trimEnd(',').trim() }
            merchantWith("""\bwithdrawn using a Card\b""") { "ATM Withdrawal" }
            merchantWith("""\bkwenda\s+(?:LIPA\s+)?(.+?)(?=\s+(?:\d|[0-9X*]{4,}|AC\b|A/C\b|Risiti\b|REF\b|Balance\b|Bal\b)|[.,]|$)""") {
                it.groupValues[1].trim().trimEnd('.', ',')
            }
            merchantWith("""Malipo yamekamilika\s+(.+?)\s+TZS""") { it.groupValues[1].trim() }
            merchantWith("""Malipo yamekamilika[\s\S]*""") { "LUKU" }
            reference("""Risiti:\s*([A-Za-z0-9-]+)""")
            reference("""KUMB:\s*([A-Za-z0-9]+)""")
            balance("""(?:Balance is|Bal:)\s*TZS\s*([0-9][0-9,]*(?:\.\d{1,2})?)""")
            accountWith("""Card:?\s*([0-9*]{4,})""") { lastFourDigits(it.groupValues[1]) }
            accountWith("""(?:akaunti yako nambari|bank account|account|AC No\.?)[:\s]*([0-9*]{4,})""") {
                lastFourDigits(it.groupValues[1])
            }
        }
        "CBE_BANK" -> {
            merchantWith("""has\s+been\s+credited\s+by\s+(.+?)\s+with\s+ETB\b""") { it.groupValues[1].trim() }
            merchantWith("""has\s+been\s+debited\s+for\s+(.+?)\s+with\s+ETB\b""") { it.groupValues[1].trim() }
            merchantWith("""from\s+(?!your\s+account\b)(.+?),\s*on\s+\d{2}/\d{2}/\d{4}""") {
                it.groupValues[1].trim().replace("*", "")
            }
            merchantWith("""\bto\s+([^,\s]+\*{0,5}[^,\s]*)""") { it.groupValues[1].trim().replace("*", "") }
            accountWith("""(?:Account|your account)\s+([\d*]+)""") { lastFourDigits(it.groupValues[1]) }
        }
        "ALTANA_FCU" -> {
            merchantWith("""\bat\s+(.+?)\s+for\s+Debit\b""") { it.groupValues[1].trim() }
        }
        "NMB_BANK" -> {
            amount("""\bof\s+([0-9,]+(?:\.[0-9]{2})?)\s+is\s+successful""", "NPR")
            debitWhen("""\b(?:fund\s+transfer|withdrawn|wallet\s+load)\b""")
            creditWhen("""\b(?:credited|deposited)\b""")
            merchantWith("""\b(?:Fund\s+transfer|\btransfer\b)""") { "Fund Transfer" }
            merchantWith("""\bwithdrawn\b[\s\S]*\bat\s+([^.\n]+?)(?:\s+on|\.)""") { "ATM - ${it.groupValues[1].trim()}" }
            merchantWith("""\bwithdrawn\b""") { "ATM Withdrawal" }
            merchantWith("""Esewa\s+Wallet\s+Load[\s\S]*""") { "Esewa Wallet Load" }
            merchantWith("""\bWallet\s+Load\b""") { "Wallet Load" }
            accountWith("""A/C\s+([0-9]+)#([0-9]+)""") { lastFourDigits(it.groupValues[1] + it.groupValues[2]) }
            accountWith("""A/C\s+([0-9]{4,})""") { lastFourDigits(it.groupValues[1]) }
        }
        "FAYSAL_BANK" -> {
            amount("""PKR\s*([0-9.,]+)""", "PKR")
            rule("""\bsent\s+to\b""", ParserTransactionType.TRANSFER, "debit")
            rule("""\b(?:received|credited)\b""", ParserTransactionType.INCOME, "credit")
            rule("""\b(?:debit card purchase|atm cash withdrawal)\b""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""\bsent to\s+([A-Za-z.\s]+?)\s+A/C""") { it.groupValues[1].trim() }
            merchantWith("""debit card purchase at\s+(.+?)\s+from""") { it.groupValues[1].replace("*", "").replace(",", "").trim() }
            merchantWith("""received[\s\S]*?\bfrom\s+([A-Za-z\s.]+?)\s+(?:A/C|IBAN)""") { it.groupValues[1].trim() }
            accountWith("""FBL\s+A/C\s*[*#Xx]+(\d{4})""") { it.groupValues[1] }
            fromAccount("""\bfrom\s+(?:FBL\s+)?A/C\s*[*#Xx]+(\d{4})""")
            reference("""Ref\s*#?:?\s*([A-Za-z0-9-]+)""")
        }
        "T_BANK" -> {
            amount("""([0-9][0-9,]*(?:[.,]\d{1,2})?)\s*₽""", "RUB")
            debitWhen("""(?:Покупка|Списание|Перевод|Оплата|Снятие)""")
            creditWhen("""(?:Пополнение|Зачисление|Поступление|Возврат)""")
            merchantWith("""₽\.\s*(.+?)(?:\.\s*Доступно|\.|$)""") { it.groupValues[1].trim() }
            balance("""(?:Доступно|Баланс)\s+([0-9][0-9,]*(?:[.,]\d{1,2})?)""")
            accountWith("""счет\s+карты\s+\*(\d{4})""") { it.groupValues[1] }
            cardWhen("""счет\s+карты""")
        }
        "CHASE_BANK" -> {
            rule("""\b(?:refund|credit\s+was\s+posted)\b""", ParserTransactionType.INCOME, "credit")
            rule("""\b(?:transaction|purchase|charged)\b""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""transaction\s+with\s+(.+?)\s+on\s+""") { it.groupValues[1].trim() }
            merchantWith("""purchase\s+at\s+(.+?)\s+on\s+""") { it.groupValues[1].trim() }
        }
        "AL_RAJHI_BANK" -> {
            senderRegex("""ALRAJHI|RAJHI|الراجحي""")
            amount("""Amount\s*:\s*(?:SAR|SR)\s*([0-9,]+(?:\.\d{1,2})?)""", "SAR")
            amount("""القسط:\s*([0-9,]+(?:\.\d{1,2})?)\s*SAR""", "SAR")
            creditWhen("""(?:واردة|استرجاع|كاش\s*باك|إيداع)""")
            debitWhen("""(?:شراء|سحب|صادرة|خصم|سداد|PoS\s+Purchase|Online\s+Purchase)""")
            merchantWith("""لـ\s*([^\s.\n]+)""") { it.groupValues[1].trim() }
            merchantWith("""\bالى:\s*([^\s\n]+)""") { it.groupValues[1].trim() }
            merchantWith("""\bمن:\s*([^\s\n]+)""") { it.groupValues[1].trim() }
            merchantWith("""\bمكان\s+السحب:([^\n]+)""") { it.groupValues[1].trim() }
            merchantWith("""\bAt:\s*([^\n]+)""") { it.groupValues[1].trim() }
        }
        "INDIAN_OVERSEAS_BANK" -> {
            creditWhen("""\b(?:credited\s+by|credited\s+with|is\s+credited)\b""")
            debitWhen("""\b(?:debited\s+by|debited\s+for|is\s+debited)\b""")
            merchantWith("""\bfrom\s+([^(]+?)(?:\(UPI|$)""") { match ->
                val payer = match.groupValues[1].trim()
                if (payer.contains('@') && payer.contains('-')) {
                    val parts = payer.split('-', limit = 2)
                    "UPI - ${parts[0].trim()} (${parts[1].trim()})"
                } else {
                    payer
                }
            }
            merchantWith("""Payer\s+Remark\s*-\s*([^-]+)""") { it.groupValues[1].trim() }
            merchantWith("""(?:to|for)\s+([^,.-]+)""") { it.groupValues[1].trim() }
        }
        "STANDARD_CHARTERED_NIGERIA" -> {
            merchantWith("""\bDesc:\s*(.+?)(?=,\s*Date:|$)""") { it.groupValues[1].trim() }
        }
        "NATIONS_TRUST_BANK" -> {
            rule("""approved\s+on\s+your\s+card""", ParserTransactionType.CREDIT, "debit")
            merchantWith("""\bat\s+(.+?)\s+Available\s+Bal""") { it.groupValues[1].trim() }
            accountWith("""Card\s+\d+\*+(\d{4})""") { it.groupValues[1] }
            availableCredit("""Available\s+Bal\s+LKR\s+([0-9,]+\.\d{2})""", "LKR")
            creditLimit("""Available\s+Bal\s+LKR\s+([0-9,]+\.\d{2})""")
            cardWhen("""approved\s+on\s+your\s+card""")
            withoutBalance()
        }
        "NATIONAL_SAVINGS_BANK" -> {
            merchantWith("""@\s+(.+?)\.\s""") { it.groupValues[1].trim() }
            merchantWith("""AvlBal\s+LKR\s+[0-9,]+\.\d{2}\.\s*(.+?)\.\s*Thank\s+you""") {
                it.groupValues[1].trim().removePrefix("Transaction ").trim()
            }
            accountWith("""A/c\s+X+(\d{4})""") { it.groupValues[1] }
            balance("""AvlBal\s+LKR\s+([0-9,]+\.\d{2})""")
        }
        "NDB_BANK" -> {
            merchantWith("""\bat\s+(.+?)\.\s*Avl\s+Bal""") { it.groupValues[1].trim() }
            merchantWith("""\bas\s+(.+?)\.\s*Avl\s+Bal""") { it.groupValues[1].trim() }
            accountWith("""AC\s+X+(\d{4})""") { it.groupValues[1] }
            balance("""Avl\s+Bal\s+(?:LKR\s+)?([0-9,]+\.\d{2})""")
        }
        "HNB_BANK" -> {
            rule("""HNB\s+(?:SMS\s+ALERT|ATM\s+Withdrawal)""", ParserTransactionType.EXPENSE, "debit")
            amount("""(?:Amount|Amt)\(Approx\.\)\s*:\s*([0-9][0-9,]*(?:\.\d+)?)\s*(?:LKR)?[,]?""", "LKR")
            merchantWith("""HNB\s+ATM\s+Withdrawal\s+e-Receipt""") { "ATM Withdrawal" }
            merchantWith("""Location\s*:\s*(.+?)(?:\s*,\s*[A-Za-z]{2,3})?\s*,\s*Amount""") { it.groupValues[1].trim() }
            accountWith("""(?:Debit\s+)?Account\s*:\s*([0-9*Xx]*\d{4})""") { lastFourDigits(it.groupValues[1]) }
            accountWith("""A/C\s*:\s*([0-9*Xx]*\d{4})""") { lastFourDigits(it.groupValues[1]) }
            balance("""Avl\s*Bal\s*:\s*([0-9][0-9,]*(?:\.\d+)?)\s*(?:LKR)?""")
            reference("""Txn\s*No\s*:\s*([A-Za-z0-9]+)""")
        }
        "BANQUE_MISR" -> {
            senderRegex("""BANQUEMISR""")
            handler { ctx, profile ->
                val body = ctx.body.replace(Regex("[\u061C\u200E\u200F\u202A-\u202E\u2066-\u2069]"), "")
                    .replace(Regex("[\u064B-\u0652]"), "")
                if (Regex("""لم\s+يكن\s+(?:قد\s+)?تم""").containsMatchIn(body)) return@handler null
                val amountPattern = Regex("""([\d,]*\.?\d+)""")
                fun last4(raw: String?): String? =
                    raw?.filter { it.isDigit() }?.takeLast(4)?.takeIf { it.isNotEmpty() }
                fun amount(group: String): Double? = parseFlexibleAmount(group)
                val credit = Regex(
                    """تمت?\s+[إا]ضافة\s+مبلغ\s+([\d,]*\.?\d+)\s*[A-Z]{3}\s+[إا]لى\s+حساب\s+رقم\s+([Xx*]*\d+)"""
                ).find(body)
                if (credit != null) {
                    val amt = amount(credit.groupValues[1]) ?: return@handler null
                    val insta = Regex("""التحويل\s+اللحظي""").containsMatchIn(body)
                    return@handler ParsedCapture(
                        amount = amt,
                        direction = "credit",
                        merchant = if (insta) "InstaPay Transfer" else "Account Credit",
                        accountLast4 = last4(credit.groupValues[2]),
                        currency = "EGP",
                        confidence = "high",
                        bankName = profile.bankName,
                        transactionType = ParserTransactionType.INCOME,
                        sourceSender = ctx.sender,
                        sourceBody = ctx.body,
                        timestampEpochMs = ctx.timestampMs,
                    )
                }
                val cancelled = Regex(
                    """تم\s+[إا]لغاء\s+تحويل\s+مبلغ\s+([\d,]*\.?\d+)\s*[A-Z]{3}\s+من\s+حساب\s+رقم\s+([Xx*]*\d+)\s+[إا]لى\s+كارت\s+ائتمان"""
                ).find(body)
                if (cancelled != null) {
                    val amt = amount(cancelled.groupValues[1]) ?: return@handler null
                    val acct = last4(cancelled.groupValues[2])
                    return@handler ParsedCapture(
                        amount = amt,
                        direction = "credit",
                        merchant = "Card Payment Reversal",
                        accountLast4 = acct,
                        currency = "EGP",
                        confidence = "high",
                        bankName = profile.bankName,
                        fromAccount = acct,
                        toAccount = acct,
                        transactionType = ParserTransactionType.TRANSFER,
                        sourceSender = ctx.sender,
                        sourceBody = ctx.body,
                        timestampEpochMs = ctx.timestampMs,
                    )
                }
                val debit = Regex(
                    """تم\s+تحويل\s+مبلغ\s+([\d,]*\.?\d+)\s*[A-Z]{3}\s+من\s+حساب\s+رقم\s+([Xx*]*\d+)""" +
                        """(?:\s+[إا]لى\s+(?:حساب\s+رقم\s+(?:([A-Z]{2}\d{2}[A-Z0-9]{8,30})|([Xx*]*\d+))|(كارت\s+ائتمان)))?"""
                ).find(body)
                if (debit != null) {
                    val amt = amount(debit.groupValues[1]) ?: return@handler null
                    val from = last4(debit.groupValues[2])
                    val iban = debit.groups[3]?.value
                    val to = last4(debit.groups[4]?.value)
                    val card = debit.groups[5]?.value
                    val insta = Regex("""التحويل\s+اللحظي""").containsMatchIn(body)
                    val (type, merchant, dir) = when {
                        card != null -> Triple(ParserTransactionType.TRANSFER, "Credit Card Payment", "debit")
                        iban != null -> Triple(ParserTransactionType.EXPENSE, "Transfer to IBAN ****${iban.takeLast(4)}", "debit")
                        to != null -> Triple(ParserTransactionType.TRANSFER, "Account Transfer", "debit")
                        else -> Triple(ParserTransactionType.EXPENSE, if (insta) "InstaPay Transfer" else "Bank Transfer", "debit")
                    }
                    return@handler ParsedCapture(
                        amount = amt,
                        direction = dir,
                        merchant = merchant,
                        accountLast4 = from,
                        currency = "EGP",
                        confidence = "high",
                        bankName = profile.bankName,
                        fromAccount = if (card != null || to != null) from else null,
                        toAccount = if (to != null) to else null,
                        transactionType = type,
                        sourceSender = ctx.sender,
                        sourceBody = ctx.body,
                        timestampEpochMs = ctx.timestampMs,
                    )
                }
                val arabicCard = Regex(
                    """بطاقة\s+بنك\s+مصر\s+الائتمانية\s*([Xx*]*\d+)[\s،,]*تم\s+خصم\s+مبلغ\s+([A-Z]{3})\s*([\d,]*\.?\d+)\s+ف[ىي]\s+(.+?)\s+بتاريخ\s+[\d/]+""" +
                        """(?:[\s،,]*الرصيد\s*المتاح\s*([A-Z]{3})\s*([\d,]*\.?\d+))?"""
                ).find(body)
                if (arabicCard != null) {
                    val amt = amount(arabicCard.groupValues[3]) ?: return@handler null
                    val currency = arabicCard.groupValues[2]
                    val avail = arabicCard.groups[6]?.value?.let { amount(it) }
                    val availCur = arabicCard.groups[5]?.value
                    return@handler ParsedCapture(
                        amount = amt,
                        direction = "debit",
                        merchant = arabicCard.groupValues[4].trim(),
                        accountLast4 = last4(arabicCard.groupValues[1]),
                        currency = currency,
                        confidence = "high",
                        bankName = profile.bankName,
                        creditLimit = avail,
                        isFromCard = true,
                        accountCurrency = availCur?.takeIf { it != currency },
                        transactionType = ParserTransactionType.CREDIT,
                        sourceSender = ctx.sender,
                        sourceBody = ctx.body,
                        timestampEpochMs = ctx.timestampMs,
                    )
                }
                null
            }
        }
        "NEPAL_SBI_BANK" -> {
            merchantWith("""\bRef:\s*([^.,\n]+)""") { it.groupValues[1].trim() }
            reference("""\bRef:\s*([^.,\n]+)""")
        }
        "LAXMI_BANK" -> {
            merchantWith("""Remarks:\s*\(?([^)]+)\)?""") { match ->
                val remarks = match.groupValues[1].trim()
                when {
                    remarks.contains("ESEWA LOAD", ignoreCase = true) -> "ESEWA"
                    remarks.contains("STIPEND PMT", ignoreCase = true) -> "Stipend Payment"
                    remarks.contains("/") -> remarks.substringBefore("/").trim()
                    else -> remarks
                }
            }
            reference("""\bon\s+(\d{2}/\d{2}/\d{2})""")
            reference("""Remarks:.*?([0-9]{6,})""")
            accountWith("""Your\s+#(\d+)\s+has\s+been""") { lastFourDigits(it.groupValues[1]) }
        }
        "EVEREST_BANK" -> {
            merchantWith("""For:\s*CWDR/[\s\S]*""") { "ATM Withdrawal" }
            merchantWith("""For:\s*FPY:([^:]+):[\s\S]*""") { "Fonepay ${it.groupValues[1].uppercase()}" }
            merchantWith("""For:\s*([^.\n]+?)(?:\.\s|$)""") { match ->
                val content = match.groupValues[1].trim()
                when {
                    content.contains("/") && content.contains(",") -> {
                        val parts = content.split(",").first().split("/")
                        parts.getOrNull(1)?.trim()?.takeIf { p -> p.isNotEmpty() && !p.all { it.isDigit() } }
                            ?: parts.firstOrNull { p -> p.isNotBlank() && !p.all { it.isDigit() } }?.trim()
                    }
                    else -> content
                }
            }
            reference("""For:\s*CWDR/([^/]+/[^.]+)""")
            reference("""For:\s*[^.\n]*?(\d{6,})""")
            accountWith("""A/c\s+([^\s]+)""") { match ->
                val a = match.groupValues[1].trim()
                if (a != "{Account}") lastFourDigits(a) else null
            }
        }
        "NABIL_BANK" -> {
            reference("""Remarks[:\s]*([A-Z0-9\-~]+)""")
            reference("""(MTXN[0-9A-Z\-]+)""")
            accountWith("""#+(\d{4,})""") { lastFourDigits(it.groupValues[1]) }
        }
        "MANJUSHREE_FINANCE" -> {
            merchantWith("""\btransfer\s+([^,~\n]+)""") { it.groupValues[1].trim() }
            reference("""Remarks[:\s]*([^,]+)""")
        }
        "CITIZENS_BANK" -> {
            merchantWith("""Remarks:\s*(.+?)(?:\s+Av\s+Bal\s*:|$)""") { match ->
                val raw = match.groupValues[1].trim()
                when {
                    raw.uppercase().startsWith("ATM") -> "ATM Withdrawal"
                    raw.uppercase().contains("VISA") -> "VISA Transaction"
                    raw.contains("/") -> raw.substringBefore("/").trim()
                    else -> raw
                }
            }
            reference("""Remarks:\s*(.+?)(?:\s+Av\s+Bal\s*:|$)""")
            accountWith("""#+(\d{4})""") { it.groupValues[1] }
            balance("""Av\s+Bal[:\s]+([0-9,]+(?:\.\d{2})?)""")
        }
        "MACHCHHAPUCHRE_BANK" -> {
            merchantWith("""Remarks:\s*(.+?)(?:\s+Available\s+Bal\s*:|$)""") { match ->
                val raw = match.groupValues[1].trim()
                if (raw.contains(",")) raw.substringBefore(",").trim() else raw
            }
            reference("""Remarks:\s*(.+?)(?:\s+Available\s+Bal\s*:|$)""")
            accountWith("""#+(\d{4})""") { it.groupValues[1] }
            balance("""Available\s+Bal[:\s]+([0-9,]+(?:\.\d{2})?)""")
        }
        "STANDARD_CHARTERED_NEPAL" -> {
            merchantWith("""\batm\b""") { "ATM Withdrawal" }
            merchantWith("""\bvisa\b""") { "VISA Transaction" }
            accountWith("""your account\s+(\d{4,})""") { lastFourDigits(it.groupValues[1]) }
        }
        "LUMBINI_BIKASH_BANK" -> {
            merchantWith("""Remarks:\s*([^;\n]+)""") { it.groupValues[1].trim() }
            reference("""Remarks:\s*([^;]+)""")
            accountWith("""A/C\s+\d*#+(\d{4})""") { it.groupValues[1] }
        }
        "NEPAL_BANK" -> {
            merchantWith("""\bvisa\b""") { "VISA Transaction" }
            accountWith("""#+(\d{3,})""") { lastFourDigits(it.groupValues[1]) }
            reference("""\d{2}:\d{2}:\d{2},\s*([^,\s]+)""")
        }
        "PRIME_COMMERCIAL_BANK" -> {
            merchantWith("""Rmk:\s*([^.\s]+)""") { it.groupValues[1].trim() }
            accountWith("""#(\d{4})""") { it.groupValues[1] }
            reference("""\bon\s+(\d{2}/\d{2}/\d{4}\s+\d{2}:\d{2})\b""")
        }
        "KTC_CREDIT_CARD" -> {
            card()
        }
        "MELLI_BANK", "PARSIAN_BANK" -> {
            amount("""مبلغ\s*(\d{1,3}(?:,\d{3})*|\d+)\s*(?:ریال|تومان)""", "IRR")
            amount("""(\d{1,3}(?:,\d{3})*|\d+)\s*(?:ریال|تومان)""", "IRR")
            debitWhen("""(?:برداشت|پرداخت|خرید|انتقال|مصرف)""")
            creditWhen("""(?:واریز|credited)""")
            balance("""مانده\s*:?\s*(\d{1,3}(?:,\d{3})*)""")
            cardWhen("""کارت|\bcard\b""")
            merchantWith("""(\d{4}[-\s]?\d{4}[-\s]?\d{4}[-\s]?\d{4})""") { "Card ${it.groupValues[1]}" }
            accountWith("""\d{4}[-\s]?(\d{4})""") { it.groupValues[1] }
        }
        "BANKINO_BANK" -> {
            senderRegex("""20004861""")
            amount("""[+-]\s*([0-9][0-9,]*)""", "IRR")
            rule("""(?m)^\s*-[0-9]""", ParserTransactionType.EXPENSE, "debit")
            rule("""(?m)^\s*\+[0-9]""", ParserTransactionType.INCOME, "credit")
            merchantWith("""^$""") { null }
            accountWith("""کارت\s+(\d{3,})""") { lastFourDigits(it.groupValues[1]) }
            balance("""مانده\s+([0-9][0-9,]*)""")
            cardWhen("""کارت""")
        }
        "BLU_BANK" -> {
            senderRegex("""87641|9999987641""")
            amount("""([0-9][0-9,]*)\s*ریال""", "IRR")
            debitWhen("""(?:برداشت\s+پول|پرید)""")
            creditWhen("""(?:واریز\s+پول|نشست)""")
            balance("""موجودی:\s*([0-9][0-9,]*)\s*ریال""")
            withoutMerchant()
            withoutAccount()
        }
        "ZENITH_BANK" -> {
            senderRegex("""ZENITH""")
            amount("""(?:DR|CR)\s*Amt:\s*([0-9,]+(?:\.\d{1,2})?)""", "NGN")
            rule("""(?im)^\s*DR\s*Amt:""", ParserTransactionType.EXPENSE, "debit")
            rule("""(?im)^\s*CR\s*Amt:""", ParserTransactionType.INCOME, "credit")
            merchantWith("""(?m)^(.+)\r?\n\s*(?:DR|CR)\s*Amt:""") { match ->
                val line = match.groupValues[1].trim()
                line.takeIf { it.isNotBlank() && !it.startsWith("DT:", true) && !it.startsWith("Acct:", true) }
            }
            accountWith("""Acct:\s*[0-9]*\*+([0-9]+)""") { lastFourDigits(it.groupValues[1]) }
            accountWith("""Acct:\s*([0-9]+)""") { lastFourDigits(it.groupValues[1]) }
            balance("""\bBal:\s*([0-9,]+(?:\.\d{1,2})?)""")
        }
        "JAIZ_BANK" -> {
            amount("""Amt:\s*N\s*([0-9,]+(?:\.\d{1,2})?)\s*(?:DR|CR)""", "NGN")
            rule("""Amt:\s*N\s*[0-9,.]+\s*DR\b""", ParserTransactionType.EXPENSE, "debit")
            rule("""Amt:\s*N\s*[0-9,.]+\s*CR\b""", ParserTransactionType.INCOME, "credit")
            merchantWith("""Desc:[ \t]*([^\n]+)""") { it.groupValues[1].trim() }
            accountWith("""Acct:\s*\**([0-9]+)""") { lastFourDigits(it.groupValues[1]) }
            balance("""\bBal:\s*N\s*([0-9,]+(?:\.\d{1,2})?)""")
        }
        "OPAY_BANK" -> {
            amount("""N\s*([0-9,]+(?:\.\d{1,2})?)\s+has\s+been""", "NGN")
            rule("""has\s+been\s+debited""", ParserTransactionType.EXPENSE, "debit")
            rule("""has\s+been\s+credited""", ParserTransactionType.INCOME, "credit")
            merchantWith("""has\s+been\s+(?:debited|credited)\s+for\s+(.+?)\s+on\s+\d{1,2}-[A-Za-z]{3}-\d{2,4}""") {
                it.groupValues[1].trim()
            }
            strictAccountExtraction()
        }
        "MONIEPOINT" -> {
            amount("""Amt:\s*NGN\s*([0-9,]+(?:\.\d{1,2})?)""", "NGN")
            rule("""\bcredit\s+alert\b""", ParserTransactionType.INCOME, "credit")
            rule("""\bdebit\s+alert\b""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""Desc:[ \t]*([^\n]+)""") { it.groupValues[1].trim() }
            accountWith("""Acc:\s*([0-9*]+)""") { lastFourDigits(it.groupValues[1]) }
            balance("""\bBal:\s*NGN\s*([0-9,]+(?:\.\d{1,2})?)""")
        }
        "VFD_BANK" -> {
            amount("""Amt:\s*N\s*([0-9,]+(?:\.\d{1,2})?)\s*(?:DR|CR)""", "NGN")
            rule("""Amt:\s*N\s*[0-9,.]+\s*DR\b""", ParserTransactionType.EXPENSE, "debit")
            rule("""Amt:\s*N\s*[0-9,.]+\s*CR\b""", ParserTransactionType.INCOME, "credit")
            merchantWith("""Desc:[ \t]*([^\n]+)""") { it.groupValues[1].trim() }
            accountWith("""Acct:\s*x*([0-9]+)""") { lastFourDigits(it.groupValues[1]) }
            balance("""Balance:\s*N\s*([0-9,]+(?:\.\d{1,2})?)""")
        }
        "DUBAI_FIRST" -> {
            senderRegex("""DUBAIFIRST""")
            amount("""\bAmount:\s*[A-Z]{3}\s*([0-9,]+(?:\.\d{1,2})?)""")
            rule("""\b(?:refund|reversal|reversed)\b""", ParserTransactionType.INCOME, "credit")
            rule("""[\s\S]+""", ParserTransactionType.CREDIT, "debit")
            merchantWith("""\bAt:\s*(.+?)\s*(?=\n|\bDate:|\bAvailable\s+Balance:|$)""") { it.groupValues[1].trim() }
            accountWith("""Card\s+ending\s+with:\s*(\d{4})""") { it.groupValues[1] }
            creditLimit("""Available\s+Balance:\s*[A-Z]{3}\s*([0-9,]+(?:\.\d{1,2})?)""")
            availableCredit("""Available\s+Balance:\s*AED\s*([0-9,]+(?:\.\d{1,2})?)""", "AED")
            withoutBalance()
            card()
        }
        "CHASE_UK" -> {
            senderRegex("""CHASEUK""")
            amount("""A£\s*([0-9,]+(?:\.\d{1,2})?)\s+just\s+landed""", "GBP")
            rule("""just\s+landed|landed\s+in""", ParserTransactionType.INCOME, "credit")
            merchantWith("""just\s+landed\s+in\s+.+?\s+from\s+(.+?)\s*[.!]?\s*$""") { it.groupValues[1].trim() }
            strictAccountExtraction()
        }
        "TRADING212" -> {
            senderRegex("""TRADING212""")
            amount("""earned\s+£\s*([0-9,]+(?:\.\d{1,2})?)""", "GBP")
            rule("""earned\s+[^\n]*interest""", ParserTransactionType.INCOME, "credit")
            merchantWith("""earned\s+£[\s\S]*""") { "Trading 212 Interest" }
            strictAccountExtraction()
        }
        "CITI_BANK" -> {
            amount("""\$([0-9,]+(?:\.[0-9]{2})?)\s+transaction""", "USD")
            amount("""transaction[^\$]*\$([0-9,]+(?:\.[0-9]{2})?)""", "USD")
            rule("""\b(?:transaction|card\s+ending|not\s+present)\b""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""transaction was made at\s+([^.]+?)(?:\s+on|$)""") { it.groupValues[1].trim() }
            merchantWith("""transaction at\s+([^.]+?)(?:\s+View|\.|$)""") { it.groupValues[1].trim() }
            accountWith("""card ending in\s+(\d{4})""") { it.groupValues[1] }
        }
        "HUNTINGTON_BANK" -> {
            senderRegex("""HUNTINGTON|446622""")
            amount("""withdrawal:\s+\$([0-9,]+(?:\.\d{2})?)\s+at""", "USD")
            rule("""\bwithdrawal\b""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""\bat\s+(.+?)\.\s+Acct""") { it.groupValues[1].trim() }
            accountWith("""Acct\s+CK(\d{4})""") { it.groupValues[1] }
            balance("""has\s+a\s+-?\$([0-9,]+(?:\.\d{2})?)\s+bal""")
            cardWhen("""debit\s+card\s+withdrawal|atm\s+withdrawal""")
        }
        "ADEL_FI" -> {
            senderRegex("""42141""")
            amount("""\(\$([0-9]+(?:\.[0-9]{2})?)\)""", "USD")
            rule("""had\s+a\s+transaction""", ParserTransactionType.CREDIT, "debit")
            merchantWith("""Description:\s*(.+?)(?:\.\s*Date:|$)""") {
                it.groupValues[1].replace(Regex("""^\d+\s+"""), "").trim()
            }
            accountWith("""\*\*(\d{4})""") { it.groupValues[1] }
            cardWhen("""\bcard\b""")
        }
        "MPESA" -> {
            amount("""Ksh([0-9,]+(?:\.[0-9]{2})?)\s+(?:paid|sent|received)""", "KES")
            amount("""received\s+Ksh([0-9,]+(?:\.[0-9]{2})?)""", "KES")
            rule("""received\s+(?:Ksh|KES)""", ParserTransactionType.INCOME, "credit")
            rule("""\b(?:paid|sent)\s+to\b""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""paid to\s+(.+?)\s+\d+\.\s+on""") { it.groupValues[1].trim() }
            merchantWith("""sent to\s+(.+?)\s+for account""") { it.groupValues[1].trim() }
            merchantWith("""sent to\s+(.+?)\s+(?:\+?254|0)\d(?:\s?\d){7,9}\b""") { it.groupValues[1].trim() }
            merchantWith("""received\s+(?:Ksh[0-9,]+(?:\.[0-9]{2})?\s+)?from\s+(.+?)\s+on""") {
                it.groupValues[1].trim().removeSuffix(".").replace(Regex("""\s+0\d{10}$"""), "")
                    .replace(Regex("""\s+\d{6,}$"""), "").trim()
            }
            merchantWith("""from\s+([^.]+)\.\s+on""") { it.groupValues[1].trim().replace(Regex("""\s+0\d{10}$"""), "") }
            reference("""^([A-Z0-9]{10})\s+Confirmed""")
            reference("""^([A-Z0-9]{10})\s+Confirmed\.""")
            reference("""Congratulations!\s+([A-Z0-9]{10})\s+confirmed""")
            balance("""New\s+M-PESA\s+balance\s+is\s+Ksh([0-9,]+(?:\.[0-9]{2})?)""")
            withoutAccount()
        }
        "EQUITY_BANK_KENYA" -> {
            senderRegex("""EQUITY""")
            amount("""(?:Kshs?|KES)\.?\s*([0-9,]+(?:\.\d{1,2})?)""", "KES")
            amount("""([0-9,]+(?:\.\d{1,2})?)\s*(?:Kshs?|KES)\b""", "KES")
            rule("""you\s+have\s+received""", ParserTransactionType.INCOME, "credit")
            rule("""has\s+been\s+credited\s+to""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""credited\s+to\s+(?:\+?\d{9,13}\s+)?(.+?)\.\s+Ref""") { it.groupValues[1].trim() }
            merchantWith("""received\s+.+?\s+from\s+(.+?)\s+(?:[0-9*X]{4,}|to\s+your)""") { it.groupValues[1].trim() }
            reference("""\bRef\.\s+([A-Z0-9]+)""")
            accountWith("""to\s+your\s+Equity\s+account\s+[0-9*X]*?(\d{4})\b""") { it.groupValues[1] }
        }
        "ACCESS_BANK" -> {
            amount("""Amt:\s*NGN\s*([0-9,]+(?:\.\d{1,2})?)""", "NGN")
            rule("""(?im)^\s*debit\b""", ParserTransactionType.EXPENSE, "debit")
            rule("""(?im)^\s*credit\b""", ParserTransactionType.INCOME, "credit")
            merchantWith("""Desc:[ \t]*([^\n]+)""") { it.groupValues[1].trim() }
            accountWith("""Acc:\s*[0-9]*\*+([0-9]+)""") { lastFourDigits(it.groupValues[1]) }
            accountWith("""Acc:\s*([0-9]+)""") { lastFourDigits(it.groupValues[1]) }
            balance("""Avail\s*Bal:\s*NGN\s*([0-9,]+(?:\.\d{1,2})?)""")
        }
        "KEYSTONE_BANK" -> {
            amount("""Amt:\s*NGN\s*-?\s*([0-9,]+(?:\.\d{1,2})?)""", "NGN")
            rule("""(?im)^\s*debit!""", ParserTransactionType.EXPENSE, "debit")
            rule("""(?im)^\s*credit!""", ParserTransactionType.INCOME, "credit")
            rule("""Amt:\s*NGN\s*-""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""Desc:[ \t]*([^\n]+)""") { it.groupValues[1].trim() }
            accountWith("""Acct:\s*[0-9]*\*+([0-9]+)""") { lastFourDigits(it.groupValues[1]) }
            accountWith("""Acct:\s*([0-9]+)""") { lastFourDigits(it.groupValues[1]) }
            balance("""\bBal:\s*NGN\s*([0-9,]+(?:\.\d{1,2})?)""")
        }
        "GT_BANK" -> {
            amount("""Amt:\s*NGN\s*([0-9,]+(?:\.\d{1,2})?)""", "NGN")
            rule("""Amt:\s*NGN\s*[0-9,.]+\s*DR\b""", ParserTransactionType.EXPENSE, "debit")
            rule("""Amt:\s*NGN\s*[0-9,.]+\s*CR\b""", ParserTransactionType.INCOME, "credit")
            merchantWith("""Desc:[ \t]*([^\n]+)""") { it.groupValues[1].trim() }
            accountWith("""Acct:\s*\**([0-9]+)""") { lastFourDigits(it.groupValues[1]) }
            balance("""\bBal:\s*NGN\s*([0-9,]+(?:\.\d{1,2})?)""")
        }
        "STC_BANK" -> {
            amount("""\bAmount\s*:?\s*([0-9,]+(?:\.\d{1,2})?)\s*(?:SAR|SR)\b""", "SAR")
            rule("""(?:adding\s+money\s+to\s+account|wallet\s+top|apple\s+pay[\s\S]*funding|internal\s+transfer)""", ParserTransactionType.TRANSFER, "debit")
            rule("""\b(?:refund|reversal|reverse\s+transaction)\b""", ParserTransactionType.INCOME, "credit")
            rule("""\b(?:purchase|withdrawal|withdraw|payment|debit|transfer\s+out|sent\s+to)\b""", ParserTransactionType.EXPENSE, "debit")
            rule("""\b(?:deposit|received)\b""", ParserTransactionType.INCOME, "credit")
            rule("""\bcredit\b(?!\s+card)""", ParserTransactionType.INCOME, "credit")
            merchantWith("""\bFrom\s*:\s*([^\n]+?)(?:\n|At\s*:|$)""") { it.groupValues[1].trim() }
            merchantWith("""\bTo\s*:\s*([^\n]+?)(?:\n|At\s*:|$)""") { it.groupValues[1].trim() }
            accountWith("""\*+(\d{4})\b""") { it.groupValues[1] }
            accountWith("""Via\s*:\s*(\d{4})""") { it.groupValues[1] }
            cardWhen("""\*+\d{4}|Via\s*:\s*\d{4}""")
        }
        "SPARKASSE_RHEIN_MAAS" -> {
            amount("""[+-]?\s*([0-9]{1,3}(?:\.[0-9]{3})*(?:,\d{1,2})?|\d+(?:,\d{1,2})?)\s*EUR""", "EUR")
            rule("""\bGehaltswecker\b""", ParserTransactionType.INCOME, "credit")
            rule("""\bKartenwecker\b""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""(?m)^(?!\s*Neuer\s+Saldo)([^:\n]+):\s*[+-]?\s*[0-9][0-9.,]*\s*EUR""") {
                it.groupValues[1].trim()
            }
            accountWith("""Konto\s*\*+\s*(\d{3,})""") { lastFourDigits(it.groupValues[1]) }
            balance("""Neuer\s+Saldo:?\s*([+-]?[0-9]{1,3}(?:\.[0-9]{3})*(?:,\d{1,2})?|[0-9]+(?:,\d{1,2})?)\s*EUR""")
            cardWhen("""Kartenwecker|Kartenumsatz""")
        }
        "BSF_BANK" -> {
            amount("""(?:القيمة|مبلغ)\s*:?\s*SAR\s*([0-9,]+(?:\.[0-9]{1,2})?)""", "SAR")
            amount("""(?:القيمة|مبلغ)\s*:?\s*([0-9,]+(?:\.[0-9]{1,2})?)\s*SAR""", "SAR")
            creditWhen("""واردة""")
            debitWhen("""(?:صادرة|خصم)""")
            merchantWith("""صادرة[\s\S]*?إلى\s*:?\s*([^\n]+)""") { match ->
                match.groupValues[1].trim().trimEnd('*', '×', ' ').takeIf { v ->
                    v.isNotBlank() && !v.all { it == '*' || it == '×' || it.isDigit() || it.isWhitespace() }
                }
            }
            merchantWith("""واردة[\s\S]*?من\s*:?\s*([^\n]+)""") { match ->
                match.groupValues[1].trim().trimEnd('*', '×', ' ').takeIf { v ->
                    v.isNotBlank() && !v.all { it == '*' || it == '×' || it.isDigit() || it.isWhitespace() }
                }
            }
            accountWith("""حساب\s*\*+\s*(\d{3,4})""") { lastFourDigits(it.groupValues[1]) }
            reference("""آيبان\s*:?\s*([*A-Z0-9]+)""")
            strictAccountExtraction()
        }
        "SNB_AL_AHLI_BANK" -> {
            rule("""(?:استرجاع|مرتجع|إرجاع|عكس\s+العملية|إعادة\s+شراء|اعادة\s+شراء)""", ParserTransactionType.INCOME, "credit")
            rule("""سداد[\s\S]*(?:بطاقة|ائتمان)""", ParserTransactionType.TRANSFER, "debit")
            rule("""واردة""", ParserTransactionType.INCOME, "credit")
            rule("""حوالة\s+بين\s+حساباتك""", ParserTransactionType.TRANSFER, "debit")
            rule("""إيداع""", ParserTransactionType.INCOME, "credit")
            rule("""(?:شراء|سحب|صادرة|خصم|سداد)""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""(?m)(?:^|\n)من[ \t]+([^\n]+)""") { match ->
                match.groupValues[1].trim().replace(Regex("""^(?:[0-9*]+)[ \t]*"""), "").trim()
            }
            merchantWith("""\bالى\s*:?\s*([^\n]+?)(?:\n|$)""") { it.groupValues[1].trim() }
            merchantWith("""\bصراف\b""") { "ATM Withdrawal" }
            accountWith("""مدى(?:\s*-\s*ابل)?\s*\*+\s*(\d{3,4})\*?""") { lastFourDigits(it.groupValues[1]) }
            accountWith("""بطاقة\s*\*+\s*(\d{3,4})""") { lastFourDigits(it.groupValues[1]) }
            balance("""الرصيد(?:\s*المتاح)?\s*:?\s*(?:SAR|SR)\s*([0-9,]+(?:\.[0-9]{1,2})?)""")
            cardWhen("""مدى|بطاقة|نقاط\s+بيع|SamsungPay|ApplePay""")
        }
        "M_BANK_CZ" -> {
            amount("""([0-9][0-9\s]*(?:,\d{1,2})?)\s*CZK""", "CZK")
            creditWhen("""příchozí""")
            debitWhen("""(?:nová\s+platba\s+kartou|odchozí|výběr|platba\s+kartou)""")
            cardWhen("""platba\s+kartou""")
            merchantWith("""v\s+obchodě\s+([^\n]+?)\.(?:\s|$)""") { it.groupValues[1].trim() }
            merchantWith("""od\s+odesílatele\s+([^\n]+?)\.(?:\s|$)""") { it.groupValues[1].trim() }
            merchantWith("""na\s+účet\s+([^\n]+?)\.(?:\s|$)""") { it.groupValues[1].trim() }
        }
        "ENPARA_BANK" -> {
            amount("""([0-9][0-9.,]*)\s*TL\s+tutarında""", "TRY")
            amount("""sonucunda\s+([0-9][0-9.,]*)\s*TL""", "TRY")
            creditWhen("""giriş\s+oldu""")
            debitWhen("""(?:harcama\s+yapıldı|para\s+transferi)""")
            balance("""İşlem\s+sonrası\s+hesap\s+bakiyesi:\s*([0-9][0-9.,]*)\s*TL""")
            accountWith("""bağlı\s+(\d{4})\s+ile\s+biten""") { it.groupValues[1] }
            cardWhen("""Encard""")
        }
        "BANK_MUSCAT" -> {
            rule("""تم\s+إيداع""", ParserTransactionType.INCOME, "credit")
            rule("""تم\s+تحويل""", ParserTransactionType.TRANSFER, "debit")
            rule("""تم\s+(?:خصم|سداد)""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""في\s+(.+?)\s+بتاريخ""") { match ->
                match.groupValues[1].trim()
                    .replace(Regex("""^\d{4,}-"""), "")
                    .replace(Regex("""-\d{4,}$"""), "")
                    .replace(Regex("""-\d{4,}\s"""), " ")
                    .trim()
            }
            accountWith("""حسابك\s+رقم\s+([X*\d]+)""") { lastFourDigits(it.groupValues[1]) }
            balance("""رصيدك\s+الحالي\s+هو\s+([\d,]+(?:\.\d+)?)\s*OMR""")
            cardWhen("""بطاقة""")
        }
        "SAMPATH_BANK" -> {
            debitWhen("""\bauth\s+pmt\b""")
            creditWhen("""\bcredited\s+to\b""")
            debitWhen("""\bdebited\s+from\b""")
            merchantWith("""\bat\s+(.+?)\s+Avl\s+Bal""") { it.groupValues[1].trim() }
            merchantWith("""for\s+Remittance\s+ID\s*:\s*\[[^\]]+\]\s*:\s*([^\n]+)""") { it.groupValues[1].trim() }
            merchantWith("""\bfor\s+(.+?)(?:\n|$)""") { match ->
                match.groupValues[1].trim().replace(Regex("""\s+-\s+\S+$"""), "").trim()
            }
            reference("""Remittance\s+ID\s*:\s*\[([^\]]+)\]""")
            reference("""\bfor\s+.+?\s+-\s+(\d+)""")
            accountWith("""(?:AC|Crd\s+no\.*)\s*\*+\s*(\d{3,})""") { lastFourDigits(it.groupValues[1]) }
            balance("""Avl\s+Bal\s+[A-Z]{3}\s+([0-9,]+\.\d{2})""")
            cardWhen("""Cr\s+Crd\s+no|cr\s+crd""")
        }
        "PLUXEE_BANK" -> {
            rule("""\b(?:Spend|spent)\b""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""\bat\s+(.+?)\s*\.\s*Avl\s+bal""") { it.groupValues[1].trim() }
            accountWith("""card\s+no\.?\s*(?:xx|XX|\*)*(\d{4})""") { it.groupValues[1] }
        }
        "BANK_OF_ABYSSINIA", "APOLLO" -> {
            if (profileId == "BANK_OF_ABYSSINIA") {
                accountWith("""(?:your\s+)?account\s+([\d*]+)""") { lastFourDigits(it.groupValues[1]) }
            }
            merchantWith("""credited\s+with\s+ETB\s*[0-9,]+(?:\.[0-9]{1,2})?\s+by\s+([^.]+?)\.""") {
                it.groupValues[1].replace(Regex("""\s+"""), " ").trim()
            }
        }
        "AWASH_BANK" -> {
            debitWhen("""\b(?:Telebirr\s+transfer|Transfer\s+of)\b""")
        }
        "BKASH" -> {
            amount("""Tk\s+([0-9,]+\.\d{2})""", "BDT")
            creditWhen("""(?:you\s+have\s+received|cash\s+in)""")
            debitWhen("""(?:payment\s+of|send\s+money)""")
            balance("""Balance\s+Tk\s+([0-9,]+\.\d{2})""")
            reference("""TrxID\s+([A-Za-z0-9]+)""")
            withoutMerchant()
        }
        "BRAC_BANK" -> {
            amount("""^\s*(?:TK|BDT)\.?\s*([0-9,]+(?:\.\d{1,2})?)""", "BDT")
            creditWhen("""\bcredited\s+to\b""")
            debitWhen("""\b(?:withdrawn|transacted\s+at|debited\s+from|transferred\s+from)\b""")
            merchantWith("""\bwithdrawn\b[\s\S]*\bATM\b""") { "ATM Withdrawal" }
            merchantWith("""transacted\s+at\s+(.+?)\s+on\s+\d""") { it.groupValues[1].replace(Regex("""\s+"""), " ").trim() }
            merchantWith("""credited\s+to\s+.+?\bfrom\s+(.+?)\.\s""") { it.groupValues[1].trim() }
            merchantWith("""\btransferred\s+from\b""") { "Fund Transfer" }
            merchantWith("""\bnpsb\s+transfer\b""") { "NPSB Transfer" }
            accountWith("""Card#\**(\d{4})""") { it.groupValues[1] }
            accountWith("""A/C[#:]\s*\d*\*+(\d{3,4})""") { it.groupValues[1] }
            balance("""balance(?:\s+is)?:?\s*(?:TK|BDT)\.?\s*([0-9,]+(?:\.\d{1,2})?)""")
            cardWhen("""Card#""")
        }
        "DIAMOND_TRUST_BANK" -> {
            merchantWith("""has\s+been\s+(?:debited|credited)\s+with\s+TZS\s*[0-9][0-9,]*(?:\.\d+)?\s+for\s+(.+?)\s+on\s+\d""") {
                titleCaseLegacy(it.groupValues[1])
            }
            merchantWith("""\bTIPS\s+transaction\s+of\b[\s\S]*""") { "TIPS Transfer" }
            merchantWith("""\bLUKU\b""") { "LUKU" }
            cardWhen("""has\s+been\s+(?:debited|credited)\s+with[\s\S]*?\bfor\s+(?:POS|ATM)\b""")
        }
        "CIB_EGYPT" -> {
            rule("""credit\s+card.*was\s+charged""", ParserTransactionType.CREDIT, "debit")
            merchantWith("""\bcharged\s+for\s+[A-Z]{3}\s+[0-9.,]+\s+at\s+(.+?)\s+on\s+""") { it.groupValues[1].trim() }
            merchantWith("""\bfrom\s+([A-Za-z0-9][A-Za-z0-9 .&'-]+?)\s+with\s+[A-Z]{3}\b""") { it.groupValues[1].trim() }
            accountWith("""credit\s+card#?\s*([Xx*\d]+)""") { lastFourDigits(it.groupValues[1]) }
            cardWhen("""credit\s+card""")
        }
        "STANDARD_CHARTERED_BANK" -> {
            rule("""\bsent\s+to\s+scb\s+pk\b""", ParserTransactionType.INCOME, "credit")
            rule("""\belectronic\s+funds\s+transfer\b[\s\S]*\binto\s+your\s+account\b""", ParserTransactionType.INCOME, "credit")
            rule("""\b(?:NEFT|RTGS|IMPS)\s+credit\b""", ParserTransactionType.INCOME, "credit")
            rule("""\bhas\s+been\s+credited\b""", ParserTransactionType.INCOME, "credit")
            rule("""\b(?:is\s+debited\s+for|withdrawn\s+from\s+account|payment\s+of[\s\S]*financing)\b""", ParserTransactionType.EXPENSE, "debit")
            rule("""\bpaid\s+at\b""", ParserTransactionType.EXPENSE, "debit")
            merchantWith("""\bsent\s+to\s+scb\s+pk\b""") { "RAAST Transfer" }
            merchantWith("""\bfinancing\s+facility\b""") { "Financing Payment" }
            merchantWith("""\bwithdrawn\b|\bcash\s+withdrawal\b""") { "ATM Cash Withdrawal" }
            merchantWith("""credited\s+to\s+a/c\s+([Xx*\d]+)""") { "UPI Transfer to ${it.groupValues[1]}" }
            merchantWith("""\b(?:NEFT|RTGS|IMPS)\s+credit\b""") { "${it.groupValues[0].substringBefore(' ').uppercase()} Credit" }
            merchantWith("""\bpaid\s+at\s+([A-Za-z0-9\s.\-]+?)\s+on\b""") { it.groupValues[1].trim() }
            merchantWith("""\belectronic\s+funds\s+transfer\b[\s\S]*""") { "IBFT Transfer" }
        }
        "SIDDHARTHA_BANK" -> {
            merchantWith("""\bfor\s+Fund\s+Trf\s+to\s+A/C\s+PAYABLE\s+IBFT\b""") { "Fund Transfer (IBFT)" }
            merchantWith("""\bfor\s+Fund\s+Trf\s+frm\b[\s\S]*""") { "Fund Transfer" }
        }
        "MIXX_BY_YAS" -> {
            merchantWith("""Money\s+sent\s+successfully[\s\S]*""") { "Mobile Money Transfer" }
            merchantWith("""\bCash\s+Out\b[\s\S]*""") { "Agent Cash Out" }
            merchantWith("""\bpaid\s+your\s+([A-Za-z0-9 ]+?)\s+Balance\s+by\b""") { it.groupValues[1].trim() }
        }
        "TIGO_PESA" -> {
            creditWhen("""\bcash[-\s]?in\b""")
            debitWhen("""\bcash[-\s]?out\b""")
            merchantWith("""\bfrom\s+TIPS[._]Selcom\w*[\s\S]*""") { "Selcom (TIPS Transfer)" }
            merchantWith("""\b(?:from|to)\s+([^\n]+?)(?:\s+is\s+successful|\s+with\s+CashOut|\s+on\b|[.;,\n]|$)""") {
                val raw = it.groupValues[1].trim()
                raw.replace(Regex("""^(?:\+?\d[\dXx*\s]{6,})\s*-\s*"""), "").trim()
            }

        }
        "M_PESA_TANZANIA_EXTRA" -> Unit
        else -> Unit
    }
}

package com.ezfinance.app.data.capture

import java.util.Locale

/** Executes a declarative [BankProfile] against a [ParserContext]. */
object BankProfileEngine {

    /** High-denomination currencies need a larger review cap than INR's ₹5,00,000. */
    private fun amountCapFor(currency: String): Double = when (currency.uppercase()) {
        "IRR" -> 1_000_000_000_000.0
        else -> AMOUNT_CAP
    }

    fun parse(profile: BankProfile, ctx: ParserContext): ParsedCapture? {
        val body = ctx.body.trim()
        if (body.isEmpty()) return null
        if (ParserSafety.isGlobalVeto(body)) return null
        // Reversals stay review-only through the template parser; profiles must not book them.
        if (isReversalMessage(body)) return null
        if (profile.requiredPatterns.any { !it.containsMatchIn(body) }) return null
        if (profile.rejectPatterns.any { it.containsMatchIn(body) }) return null
        val completedBody = stripFutureClauses(body)
        if (profile.futurePatterns.any { it.containsMatchIn(body) } &&
            !ParserSafety.hasCompletedMoneyVerb(completedBody)
        ) return null

        profile.customHandler?.let { custom ->
            custom.parse(ctx, profile)?.let { result ->
                return finalized(attachSource(result, ctx))
            }
        }

        val amount = extractAmount(profile, body) ?: return null
        if (amount.amount <= 0.0) return null
        val currency = amount.currency.ifBlank {
            ParserCurrencyCatalog.detectCurrency(body) ?: profile.currency
        }.ifBlank { profile.currency }

        val matchedRule = profile.directionRules.firstOrNull { it.pattern.containsMatchIn(completedBody) }
        val direction: String
        val type: ParserTransactionType?
        val suggestedKind: String?
        if (matchedRule != null) {
            direction = matchedRule.direction
            type = matchedRule.type
            suggestedKind = matchedRule.suggestedKind
        } else if (profile.defaultDirection != null) {
            direction = profile.defaultDirection.orEmpty()
            type = profile.defaultType
            suggestedKind = null
        } else {
            val genericDirection = directionOf(completedBody) ?: ""
            direction = genericDirection
            type = when (genericDirection) {
                "debit" -> ParserTransactionType.EXPENSE
                "credit" -> ParserTransactionType.INCOME
                else -> null
            }
            suggestedKind = null
        }

        val overCap = amount.amount > amountCapFor(currency)
        // Legacy bank parsers return null when transaction type cannot be determined;
        // amount-only review items are produced by the template/fallback tiers instead.
        // Over-cap matches stay visible as review-only results (never booked).
        if (direction.isBlank() && !overCap) return null

        val merchant = if (profile.suppressMerchant) null else extractMerchant(profile, body, amount.index)
        val accountValue = if (profile.suppressAccount) null else {
            profile.accountTransforms.firstNotNullOfOrNull { (regex, transform) ->
                regex.find(body)?.let { match ->
                    transform.transform(match)?.trim()?.takeIf { it.isNotBlank() }
                }
            } ?: firstGroup(profile.accountPatterns, body)
                ?: if (profile.strictAccount) null else accountLast4(body)
        }
        val ref = firstGroup(profile.referencePatterns, body) ?: upiRef(body)
        val balanceValue = if (profile.suppressBalance) null
            else firstAmount(profile.balancePatterns, body) ?: balanceAfter(body)
        val creditLimit = firstAmount(profile.creditLimitPatterns, body)
        val reportedCredit = firstCurrencyAmount(profile.reportedAvailableCreditPatterns, body)

        val baseParsed = ParsedCapture(
            amount = amount.amount,
            direction = if (overCap) "" else direction,
            merchant = merchant,
            accountLast4 = accountValue,
            currency = currency,
            ref = ref,
            balanceAfter = balanceValue,
            categoryHint = categoryHintFor(body),
            confidence = "low",
            suggestedKind = suggestedKind,
            bankName = profile.bankName.ifBlank { ctx.verifiedBankName ?: profile.bankName },
            creditLimit = creditLimit,
            isFromCard = profile.isFromCard || profile.cardPatterns.any { it.containsMatchIn(body) } ||
                looksLikeCardMessage(body),
            fromAccount = firstGroup(profile.fromAccountPatterns, body),
            toAccount = firstGroup(profile.toAccountPatterns, body),
            isMobileWallet = profile.isMobileWallet,
            accountCurrency = profile.accountCurrency,
            reportedAvailableCredit = reportedCredit?.amount,
            reportedAvailableCreditCurrency = reportedCredit?.currency
                ?: if (reportedCredit != null) profile.currency else null,
            transactionType = if (overCap) null else type,
            sourceSender = ctx.sender,
            sourceBody = body,
            timestampEpochMs = ctx.timestampMs,
            balanceSuppressed = profile.suppressBalance,
        )
        val parsed = profile.hashProvider?.compute(ctx, baseParsed)?.let {
            baseParsed.copy(transactionHash = it)
        } ?: baseParsed
        val confident = if (overCap || direction.isBlank()) parsed
        else parsed.copy(confidence = confidenceFor(parsed))
        return finalized(confident)
    }

    private fun attachSource(result: ParsedCapture, ctx: ParserContext): ParsedCapture =
        if (result.sourceSender != null && result.sourceBody != null && result.timestampEpochMs > 0L) result
        else result.copy(
            sourceSender = result.sourceSender ?: ctx.sender,
            sourceBody = result.sourceBody ?: ctx.body,
            timestampEpochMs = if (result.timestampEpochMs > 0L) result.timestampEpochMs else ctx.timestampMs,
        )

    private fun extractAmount(profile: BankProfile, body: String): CurrencyAmount? {
        val masked = maskForAmount(profile, body)
        if (profile.amountPatterns.isNotEmpty()) {
            for (rule in profile.amountPatterns) {
                val match = rule.regex.find(masked) ?: continue
                val raw = match.groupValues.drop(1).firstOrNull { it.isNotBlank() } ?: continue
                val value = parseFlexibleAmount(raw) ?: continue
                val code = rule.currency
                    ?: ParserCurrencyCatalog.detectCurrency(match.value)
                    ?: ParserCurrencyCatalog.detectCurrency(body)
                    ?: profile.currency
                return CurrencyAmount(value, match.range.first, code)
            }
        }
        return ParserCurrencyCatalog.leftmostAmount(masked)
            ?: ParserCurrencyCatalog.leftmostAmount(maskBalanceClauses(body))
    }

    private fun maskForAmount(profile: BankProfile, body: String): String {
        var text = maskBalanceClauses(body)
        for (regex in profile.amountMaskPatterns) {
            text = regex.replace(text) { m -> " ".repeat(m.value.length) }
        }
        return text
    }

    private fun extractMerchant(profile: BankProfile, body: String, amountIndex: Int): String? {
        val transformed = profile.merchantTransforms.firstNotNullOfOrNull { (regex, transform) ->
            regex.find(body)?.let { match ->
                transform.transform(match)?.trim()?.trim('.', ',', '-', ':')?.takeIf { it.isNotBlank() }
            }
        }
        val fromProfile = transformed ?: firstGroup(profile.merchantPatterns, body)
        val raw = fromProfile ?: merchantFrom(body, amountIndex) ?: return null
        val cleaned = raw.trim().trim('.', ',', '-', ':').trim()
        if (cleaned.isBlank()) return null
        val upper = cleaned.uppercase(Locale.US)
        if (upper in profile.merchantStopWords) return null
        return profile.merchantAliases[upper] ?: cleaned
    }

    private fun firstGroup(patterns: List<Regex>, body: String): String? {
        for (regex in patterns) {
            val match = regex.find(body) ?: continue
            val value = match.groupValues.drop(1).firstOrNull { it.isNotBlank() } ?: continue
            return value.trim().trim('.', ',', '-', ':').trim().takeIf { it.isNotBlank() }
        }
        return null
    }

    private fun firstAmount(patterns: List<Regex>, body: String): Double? {
        for (regex in patterns) {
            val match = regex.find(body) ?: continue
            val raw = match.groupValues.drop(1).firstOrNull { it.isNotBlank() } ?: continue
            parseFlexibleAmount(raw)?.let { return it }
        }
        return null
    }

    private fun firstCurrencyAmount(patterns: List<ProfileCurrencyPattern>, body: String): CurrencyAmount? {
        for (rule in patterns) {
            val match = rule.regex.find(body) ?: continue
            val raw = match.groupValues.drop(1).firstOrNull { it.isNotBlank() } ?: continue
            val amount = parseFlexibleAmount(raw) ?: continue
            val currency = rule.currency
                ?: ParserCurrencyCatalog.detectCurrency(match.value)
                ?: ParserCurrencyCatalog.detectCurrency(body)
                ?: "INR"
            return CurrencyAmount(amount, match.range.first, currency)
        }
        return null
    }

    private fun looksLikeCardMessage(body: String): Boolean {
        val lower = body.lowercase(Locale.US)
        return "credit card" in lower || "debit card" in lower || "card ending" in lower ||
            "card xx" in lower || "card x" in lower
    }
}

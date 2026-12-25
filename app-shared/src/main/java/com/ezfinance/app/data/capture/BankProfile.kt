package com.ezfinance.app.data.capture

import java.util.Locale

/** Currency-annotated profile amount pattern (e.g. reported available credit). */
data class ProfileCurrencyPattern(
    val regex: Regex,
    val currency: String? = null,
)

/** Sender/package matcher for one bank profile. */
data class SenderMatcher(
    val exactSenders: Set<String> = emptySet(),
    val dltHeaders: Set<String> = emptySet(),
    val packageNames: Set<String> = emptySet(),
    val senderRegexes: List<Regex> = emptyList(),
    val verifiedIndianHeaders: Boolean = false,
) {
    fun matches(ctx: ParserContext): Boolean {
        val candidates = ctx.senderCandidates
        if (exactSenders.any { candidate ->
                candidate.equals(ctx.sender.trim(), ignoreCase = true) ||
                    candidate.uppercase(Locale.US) in candidates
            }
        ) return true
        if (dltHeaders.any { it.uppercase(Locale.US) in candidates }) return true
        val packages = listOfNotNull(ctx.packageName, ctx.sender).map { it.trim().lowercase(Locale.US) }
        if (packageNames.any { it.lowercase(Locale.US) in packages }) return true
        if (verifiedIndianHeaders && candidates.any { it in BANK_SMS_HEADERS }) return true
        return senderRegexes.any { it.containsMatchIn(ctx.sender) || it.containsMatchIn(ctx.senderUpper) }
    }
}

data class DirectionRule(
    val pattern: Regex,
    val type: ParserTransactionType,
    val direction: String,
    val suggestedKind: String? = null,
)

data class ProfileAmountPattern(
    val regex: Regex,
    val currency: String? = null,
)

/** Optional hook for a bank whose rules cannot be expressed declaratively. */
fun interface BankProfileHandler {
    fun parse(ctx: ParserContext, profile: BankProfile): ParsedCapture?
}

/** Optional bank-specific transaction hash provider (e.g. JK Bank's composite hash). */
fun interface ProfileHashProvider {
    fun compute(ctx: ParserContext, parsed: ParsedCapture): String?
}

/** Optional rewrite of a regex capture into a legacy-formatted merchant string. */
fun interface ProfileMerchantTransform {
    fun transform(match: MatchResult): String?
}

/** Optional transform for account captures (e.g. "095XXX71XXXO1" -> "5711"). */
fun interface ProfileAccountTransform {
    fun transform(match: MatchResult): String?
}

/**
 * Declarative description of one bank/wallet message format. Shared bases live in
 * `BankProfiles.kt`; a profile only overrides what differs from its base.
 */
data class BankProfile(
    val id: String,
    val bankName: String,
    val region: String = "",
    val currency: String = "INR",
    /** Currency of the account, when it differs from the transaction currency. */
    val accountCurrency: String? = null,
    val senderMatcher: SenderMatcher = SenderMatcher(),
    val requiredPatterns: List<Regex> = emptyList(),
    val rejectPatterns: List<Regex> = emptyList(),
    val futurePatterns: List<Regex> = emptyList(),
    val amountMaskPatterns: List<Regex> = emptyList(),
    val amountPatterns: List<ProfileAmountPattern> = emptyList(),
    val directionRules: List<DirectionRule> = emptyList(),
    val defaultDirection: String? = null,
    val defaultType: ParserTransactionType? = null,
    val merchantPatterns: List<Regex> = emptyList(),
    val merchantTransforms: List<Pair<Regex, ProfileMerchantTransform>> = emptyList(),
    val merchantStopWords: Set<String> = emptySet(),
    val accountPatterns: List<Regex> = emptyList(),
    val accountTransforms: List<Pair<Regex, ProfileAccountTransform>> = emptyList(),
    val referencePatterns: List<Regex> = emptyList(),
    val balancePatterns: List<Regex> = emptyList(),
    val creditLimitPatterns: List<Regex> = emptyList(),
    val fromAccountPatterns: List<Regex> = emptyList(),
    val toAccountPatterns: List<Regex> = emptyList(),
    val reportedAvailableCreditPatterns: List<ProfileCurrencyPattern> = emptyList(),
    val cardPatterns: List<Regex> = emptyList(),
    val merchantAliases: Map<String, String> = emptyMap(),
    val suppressMerchant: Boolean = false,
    val suppressBalance: Boolean = false,
    val strictAccount: Boolean = false,
    val suppressAccount: Boolean = false,
    val hashProvider: ProfileHashProvider? = null,
    val isMobileWallet: Boolean = false,
    val isFromCard: Boolean = false,
    val customHandler: BankProfileHandler? = null,
) {
    fun matchesSender(ctx: ParserContext): Boolean = senderMatcher.matches(ctx)
}

class BankProfileBuilder(
    val id: String,
    val bankName: String,
) {
    var region: String = ""
    var defaultCurrency: String = "INR"
    var accountCurrency: String? = null
    private val exactSenders = linkedSetOf<String>()
    private val dltHeaders = linkedSetOf<String>()
    private val packageNames = linkedSetOf<String>()
    private val senderRegexes = mutableListOf<Regex>()
    private var verifiedIndianHeaders: Boolean = false
    private val requiredPatterns = mutableListOf<Regex>()
    private val rejectPatterns = mutableListOf<Regex>()
    private val futurePatterns = mutableListOf<Regex>()
    private val amountMaskPatterns = mutableListOf<Regex>()
    private val amountPatterns = mutableListOf<ProfileAmountPattern>()
    private val directionRules = mutableListOf<DirectionRule>()
    private var defaultDirection: String? = null
    private var defaultType: ParserTransactionType? = null
    private val merchantPatterns = mutableListOf<Regex>()
    private val merchantTransforms = mutableListOf<Pair<Regex, ProfileMerchantTransform>>()
    private val merchantStopWords = mutableSetOf<String>()
    private val accountPatterns = mutableListOf<Regex>()
    private val accountTransforms = mutableListOf<Pair<Regex, ProfileAccountTransform>>()
    private val referencePatterns = mutableListOf<Regex>()
    private val balancePatterns = mutableListOf<Regex>()
    private val creditLimitPatterns = mutableListOf<Regex>()
    private val fromAccountPatterns = mutableListOf<Regex>()
    private val toAccountPatterns = mutableListOf<Regex>()
    private val reportedAvailableCreditPatterns = mutableListOf<ProfileCurrencyPattern>()
    private val cardPatterns = mutableListOf<Regex>()
    private val merchantAliases = linkedMapOf<String, String>()
    private var suppressMerchant: Boolean = false
    private var suppressBalance: Boolean = false
    private var strictAccount: Boolean = false
    private var suppressAccount: Boolean = false
    private var hashProvider: ProfileHashProvider? = null
    private var isMobileWallet: Boolean = false
    private var isFromCard: Boolean = false
    private var customHandler: BankProfileHandler? = null

    fun currency(code: String) {
        defaultCurrency = code.trim().uppercase(Locale.US)
    }

    fun accountCurrencyCode(code: String) {
        accountCurrency = code.trim().uppercase(Locale.US)
    }

    fun senders(vararg values: String) {
        exactSenders += values.map { it.trim().uppercase(Locale.US) }
    }

    fun dltHeaders(vararg values: String) {
        dltHeaders += values.map { it.trim().uppercase(Locale.US) }
    }

    fun packages(vararg values: String) {
        packageNames += values.map { it.trim().lowercase(Locale.US) }
    }

    fun senderRegex(pattern: String) {
        senderRegexes += Regex(pattern, RegexOption.IGNORE_CASE)
    }

    fun anyVerifiedIndianBankHeader() {
        verifiedIndianHeaders = true
    }

    fun requirePattern(pattern: String) {
        // All patterns added with requirePattern()/requireAllPatterns() must match.
        requiredPatterns += Regex(pattern, RegexOption.IGNORE_CASE)
    }

    fun requireAllPatterns(vararg patterns: String) {
        requiredPatterns += patterns.map { Regex(it, RegexOption.IGNORE_CASE) }
    }

    fun reject(vararg patterns: String) {
        rejectPatterns += patterns.map { Regex(it, RegexOption.IGNORE_CASE) }
    }

    fun future(vararg patterns: String) {
        futurePatterns += patterns.map { Regex(it, RegexOption.IGNORE_CASE) }
    }

    fun maskAmount(vararg patterns: String) {
        amountMaskPatterns += patterns.map { Regex(it, RegexOption.IGNORE_CASE) }
    }

    fun amount(pattern: String, currency: String? = null) {
        amountPatterns += ProfileAmountPattern(Regex(pattern, RegexOption.IGNORE_CASE), currency)
    }

    fun rule(
        pattern: String,
        type: ParserTransactionType,
        direction: String,
        suggestedKind: String? = null,
    ) {
        directionRules += DirectionRule(Regex(pattern, RegexOption.IGNORE_CASE), type, direction, suggestedKind)
    }

    fun debitWhen(pattern: String, type: ParserTransactionType = ParserTransactionType.EXPENSE, suggestedKind: String? = null) {
        rule(pattern, type, "debit", suggestedKind)
    }

    fun creditWhen(pattern: String, type: ParserTransactionType = ParserTransactionType.INCOME) {
        rule(pattern, type, "credit")
    }

    fun defaultDirection(direction: String, type: ParserTransactionType) {
        defaultDirection = direction
        defaultType = type
    }

    fun merchant(pattern: String) {
        merchantPatterns += Regex(pattern, RegexOption.IGNORE_CASE)
    }

    fun merchantWith(pattern: String, transform: (MatchResult) -> String?) {
        merchantTransforms += Regex(pattern, RegexOption.IGNORE_CASE) to
            ProfileMerchantTransform { match -> transform(match) }
    }

    fun matchMerchantAlias(from: String, to: String) {
        merchantAliases[from.trim().uppercase(Locale.US)] = to
    }

    /** Legacy parser never emits a merchant for this profile (e.g. masked bKash counterparty). */
    fun withoutMerchant() {
        suppressMerchant = true
    }

    /** Legacy parser reports available credit/limit but no account balance (card alerts). */
    fun withoutBalance() {
        suppressBalance = true
    }

    /** Only profile-declared account rules may extract an account (no generic fallback). */
    fun strictAccountExtraction() {
        strictAccount = true
    }

    /** Legacy parser never emits an account for this mobile-money wallet. */
    fun withoutAccount() {
        suppressAccount = true
    }

    fun merchantStopWords(vararg words: String) {
        merchantStopWords += words.map { it.trim().uppercase(Locale.US) }
    }

    fun account(pattern: String) {
        accountPatterns += Regex(pattern, RegexOption.IGNORE_CASE)
    }

    fun accountWith(pattern: String, transform: (MatchResult) -> String?) {
        accountTransforms += Regex(pattern, RegexOption.IGNORE_CASE) to
            ProfileAccountTransform { match -> transform(match) }
    }

    fun reference(pattern: String) {
        referencePatterns += Regex(pattern, RegexOption.IGNORE_CASE)
    }

    fun balance(pattern: String) {
        balancePatterns += Regex(pattern, RegexOption.IGNORE_CASE)
    }

    fun creditLimit(pattern: String) {
        creditLimitPatterns += Regex(pattern, RegexOption.IGNORE_CASE)
    }

    fun fromAccount(pattern: String) {
        fromAccountPatterns += Regex(pattern, RegexOption.IGNORE_CASE)
    }

    fun toAccount(pattern: String) {
        toAccountPatterns += Regex(pattern, RegexOption.IGNORE_CASE)
    }

    /** Available credit reported by a card message (stored separately from balance/limit). */
    fun availableCredit(pattern: String, currency: String? = null) {
        reportedAvailableCreditPatterns += ProfileCurrencyPattern(
            Regex(pattern, RegexOption.IGNORE_CASE),
            currency?.trim()?.uppercase(Locale.US),
        )
    }

    fun wallet() {
        isMobileWallet = true
    }

    fun card() {
        isFromCard = true
    }

    /** Marks a message body as card-originated without forcing every message of the profile to be a card. */
    fun cardWhen(pattern: String) {
        cardPatterns += Regex(pattern, RegexOption.IGNORE_CASE)
    }

    fun handler(handler: BankProfileHandler) {
        customHandler = handler
    }

    fun hashWith(provider: ProfileHashProvider) {
        hashProvider = provider
    }

    fun build(): BankProfile = BankProfile(
        id = id,
        bankName = bankName,
        region = region,
        currency = defaultCurrency,
        accountCurrency = accountCurrency,
        senderMatcher = SenderMatcher(
            exactSenders = exactSenders.toSet(),
            dltHeaders = dltHeaders.toSet(),
            packageNames = packageNames.toSet(),
            senderRegexes = senderRegexes.toList(),
            verifiedIndianHeaders = verifiedIndianHeaders,
        ),
        requiredPatterns = requiredPatterns.toList(),
        rejectPatterns = rejectPatterns.toList(),
        futurePatterns = futurePatterns.toList(),
        amountMaskPatterns = amountMaskPatterns.toList(),
        amountPatterns = amountPatterns.toList(),
        directionRules = directionRules.toList(),
        defaultDirection = defaultDirection,
        defaultType = defaultType,
        merchantPatterns = merchantPatterns.toList(),
        merchantTransforms = merchantTransforms.toList(),
        merchantStopWords = merchantStopWords.toSet(),
        accountPatterns = accountPatterns.toList(),
        accountTransforms = accountTransforms.toList(),
        referencePatterns = referencePatterns.toList(),
        balancePatterns = balancePatterns.toList(),
        creditLimitPatterns = creditLimitPatterns.toList(),
        fromAccountPatterns = fromAccountPatterns.toList(),
        toAccountPatterns = toAccountPatterns.toList(),
        reportedAvailableCreditPatterns = reportedAvailableCreditPatterns.toList(),
        cardPatterns = cardPatterns.toList(),
        merchantAliases = merchantAliases.toMap(),
        suppressMerchant = suppressMerchant,
        suppressBalance = suppressBalance,
        strictAccount = strictAccount,
        suppressAccount = suppressAccount,
        hashProvider = hashProvider,
        isMobileWallet = isMobileWallet,
        isFromCard = isFromCard,
        customHandler = customHandler,
    )
}

fun bankProfile(
    id: String,
    bankName: String,
    block: BankProfileBuilder.() -> Unit,
): BankProfile = BankProfileBuilder(id, bankName).apply(block).build()

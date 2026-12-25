package com.ezfinance.app.data.capture

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.util.Locale

/** A group the voice parser may route a split utterance to. */
data class GroupRef(
    val id: String,
    val name: String,
    val memberNames: List<String> = emptyList(),
)

/**
 * Suggestion-only voice parse (plan §1.4): never writes anything. The review
 * drawer prefills from these fields and every field stays editable.
 *
 * v2 (2026-12-18): adds per-field [confidences] (0-100), [missing] required
 * arguments for the inferred [transactionType], and [toJsonString] so the app
 * can prompt the user for the fields that are still needed.
 */
data class VoiceParse(
    val amount: Double? = null,
    val direction: String = "out",
    val merchant: String? = null,
    val contactName: String? = null,
    val groupId: String? = null,
    val groupName: String? = null,
    val categoryHint: String? = null,
    val date: String? = null,
    val isSplit: Boolean = false,
    val splitPeople: List<String> = emptyList(),
    val needsGroupPick: Boolean = false,
    val amountMissing: Boolean = false,
    val note: String? = null,
    /** Inferred transaction type: expense | person | income | split | transfer | savings. */
    val transactionType: String? = null,
    /** Per-field confidence 0-100: amount, direction, merchant, contact, date, split, group, overall. */
    val confidences: Map<String, Int> = emptyMap(),
    /** Required arguments for [transactionType] that are still unknown (the app asks for these). */
    val missing: List<String> = emptyList(),
) {
    /** Local confidence 5–99 from field completeness (plan C1); derived, not stored. */
    val confidencePct: Int get() = voiceConfidencePct(this)

    /** True when the app should ask the user for [missing] fields. */
    val needsFollowUp: Boolean get() = missing.isNotEmpty()

    /** JSON the app can hand to the follow-up sheet: parsed fields + missing args + confidence. */
    fun toJsonString(): String {
        val obj = buildJsonObject {
            put("amount", amount?.let(::JsonPrimitive) ?: JsonNull)
            put("direction", direction)
            put("transactionType", transactionType?.let(::JsonPrimitive) ?: JsonNull)
            put("merchant", merchant?.let(::JsonPrimitive) ?: JsonNull)
            put("contactName", contactName?.let(::JsonPrimitive) ?: JsonNull)
            put("groupId", groupId?.let(::JsonPrimitive) ?: JsonNull)
            put("groupName", groupName?.let(::JsonPrimitive) ?: JsonNull)
            put("categoryHint", categoryHint?.let(::JsonPrimitive) ?: JsonNull)
            put("date", date?.let(::JsonPrimitive) ?: JsonNull)
            put("note", note?.let(::JsonPrimitive) ?: JsonNull)
            put("isSplit", isSplit)
            put("splitPeople", JsonArray(splitPeople.map(::JsonPrimitive)))
            put("needsGroupPick", needsGroupPick)
            put("amountMissing", amountMissing)
            put("confidence", buildJsonObject { confidences.forEach { (k, v) -> put(k, v) } })
            put("missing", JsonArray(missing.map(::JsonPrimitive)))
        }
        return Json.encodeToString(obj)
    }
}

private val unitWords = mapOf(
    "ek" to 1.0, "one" to 1.0,
    "do" to 2.0, "two" to 2.0,
    "teen" to 3.0, "three" to 3.0,
    "chaar" to 4.0, "four" to 4.0,
    "paanch" to 5.0, "five" to 5.0,
    "chhah" to 6.0, "six" to 6.0,
    "saat" to 7.0, "seven" to 7.0,
    "aath" to 8.0, "eight" to 8.0,
    "nau" to 9.0, "nine" to 9.0,
    "das" to 10.0, "ten" to 10.0,
    "gyarah" to 11.0, "eleven" to 11.0,
    "baarah" to 12.0, "twelve" to 12.0,
    "terah" to 13.0, "thirteen" to 13.0,
    "chaudah" to 14.0, "fourteen" to 14.0,
    "pandrah" to 15.0, "fifteen" to 15.0,
    "solah" to 16.0, "sixteen" to 16.0,
    "satrah" to 17.0, "seventeen" to 17.0,
    "atharah" to 18.0, "eighteen" to 18.0,
    "unnis" to 19.0, "nineteen" to 19.0,
    "bees" to 20.0, "twenty" to 20.0,
    "ikkis" to 21.0, "twentyone" to 21.0,
    "baais" to 22.0, "twentytwo" to 22.0,
    "tees" to 30.0, "thirty" to 30.0,
    "chaalees" to 40.0, "forty" to 40.0,
    "pachaas" to 50.0, "fifty" to 50.0,
    "saath" to 60.0, "sixty" to 60.0,
    "sattar" to 70.0, "seventy" to 70.0,
    "assi" to 80.0, "eighty" to 80.0,
    "nabbe" to 90.0, "ninety" to 90.0,
    // Devanagari number words (common ones)
    "एक" to 1.0, "दो" to 2.0, "तीन" to 3.0, "चार" to 4.0, "पांच" to 5.0, "पाँच" to 5.0, "छह" to 6.0,
    "सात" to 7.0, "आठ" to 8.0, "नौ" to 9.0, "दस" to 10.0, "बीस" to 20.0, "तीस" to 30.0,
    "चालीस" to 40.0, "पचास" to 50.0, "साठ" to 60.0, "सत्तर" to 70.0, "अस्सी" to 80.0, "नब्बे" to 90.0,
)

private val scaleWords = mapOf(
    "sau" to 100.0, "hundred" to 100.0, "सौ" to 100.0,
    "hazaar" to 1_000.0, "hajar" to 1_000.0, "thousand" to 1_000.0, "हज़ार" to 1_000.0, "हजार" to 1_000.0,
    "lakh" to 100_000.0, "लाख" to 100_000.0,
    "crore" to 10_000_000.0, "करोड़" to 10_000_000.0,
    "million" to 1_000_000.0,
)

private val factorWords = mapOf(
    "dhai" to 2.5, "aadha" to 0.5, "dedh" to 1.5,
    "ढाई" to 2.5, "आधा" to 0.5, "डेढ़" to 1.5,
)

/** "saade saat sau" = 7.5 x 100: an additive half-unit, not a multiplier. */
private val halfUnitWords = mapOf("saade" to 0.5, "साढ़े" to 0.5, "sava" to 0.25, "सवा" to 0.25)

private val merchantKeywords = listOf(
    "swiggy", "zomato", "petrol", "uber", "ola", "amazon", "flipkart", "myntra",
    "irctc", "bescom", "electricity", "goldman", "cafe", "restaurant", "pizza",
    "jio", "airtel", "blinkit", "zepto", "instamart", "bigbasket", "dmart",
    "pvr", "inox", "netflix", "spotify", "phonepe", "paytm", "gpay",
)

// Money-in stems (money comes TO the user) and money-out stems.
private val creditStems = listOf("mila", "mile", "mili", "aaya", "aayi", "aaye", "receiv", "credit", "salary", "refund",
                                 "wapas", "laut", "return", "back", "got", "cashback", "gift", "cleared", "settled",
                                 "मिला", "मिले", "मिली", "आया", "आए", "आई", "वापस", "लौट")
private val debitStems = listOf("kharch", "diya", "diye", "gaya", "paid", "spent", "liya", "dalwaya", "bheja", "feka",
                                "खर्च", "दिया", "दिए", "लिया", "भेजा", "काट")
private val futureStems = listOf("karunga", "karungi", "dunga", "dungi", "hoga", "hogi", "denge", "bhejunga",
                                 "aayega", "aayegi", "aayenge",
                                 "करूंगा", "दूंगा", "होगा", "आएगा")

fun levenshtein(a: String, b: String): Int {
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length
    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)
    for (i in 1..a.length) {
        curr[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
        }
        val swap = prev; prev = curr; curr = swap
    }
    return prev[b.length]
}

internal fun tokenize(transcript: String): List<String> =
    transcript.lowercase(Locale.US)
        .split(Regex("""[^\p{L}\p{M}\p{N}.,]+"""))
        .map { it.trim('.', ',') }
        .filter { it.isNotEmpty() }

/** Evaluate a run of number words: units/tens add, scales flush, factors (dhai…) scale the next scale. */
private fun evaluateWordPhrase(words: List<String>): Double? {
    var total = 0.0
    var current = 0.0
    var pendingFactor: Double? = null
    var pendingAdd: Double = 0.0
    var decimalDivisor: Double? = null
    var sawNumber = false
    for (word in words) {
        when {
            word == "point" -> decimalDivisor = 10.0
            word in halfUnitWords -> pendingAdd = halfUnitWords.getValue(word)
            word in factorWords -> {
                pendingFactor = factorWords[word]
                sawNumber = true
            }
            word in scaleWords -> {
                val scale = scaleWords.getValue(word)
                val base = when {
                    current != 0.0 -> current * (pendingFactor ?: 1.0)
                    pendingFactor != null -> pendingFactor
                    pendingAdd > 0.0 -> 1.0 + pendingAdd
                    else -> 1.0
                }
                total += base * scale
                current = 0.0
                pendingFactor = null
                pendingAdd = 0.0
                decimalDivisor = null
                sawNumber = true
            }
            word in unitWords -> {
                val value = unitWords.getValue(word)
                if (decimalDivisor != null) {
                    current += value / decimalDivisor
                    decimalDivisor *= 10.0
                } else {
                    current += value + pendingAdd
                }
                pendingAdd = 0.0
                sawNumber = true
            }
        }
    }
    if (!sawNumber) return null
    val tail = if (pendingFactor != null && current == 0.0) {
        total + pendingFactor
    } else {
        total + current * (pendingFactor ?: 1.0)
    }
    return tail.takeIf { it > 0 }
}

/** Money verbs that mark the real transaction amount (balance-first messages). */
private val amountVerbs = setOf(
    "kharch", "spent", "paid", "diye", "diya", "bheja", "bheje", "liya", "liye", "debited", "transferred",
    "खर्च", "दिए", "दिया", "भेजा", "भेजे", "लिया",
)

/** Returns amount + confidence. Prefers a candidate near a money verb (balance-first messages),
 *  over a leading balance, across BOTH digit and word-number forms. */
private fun findAmount(tokens: List<String>): Pair<Double?, Int> {
    data class Cand(val value: Double, val index: Int, val near: Boolean, val digit: Boolean)
    val cands = mutableListOf<Cand>()
    val dateFallback = mutableListOf<Cand>()
    for ((index, token) in tokens.withIndex()) {
        if (token.firstOrNull()?.isDigit() != true) continue
        val next = tokens.getOrNull(index + 1)
        if (next == "tarikh" || next == "तारीख") continue
        val kForm = Regex("""^(\d+(?:\.\d+)?)k$""").find(token)
        var value = if (kForm != null) kForm.groupValues[1].toDoubleOrNull()?.times(1000)
        else token.replace(",", "").toDoubleOrNull()
        if (value == null) continue
        val isDateKo = next in setOf("ko", "को") && value in 1.0..31.0 && value % 1.0 == 0.0
        val prev = tokens.getOrNull(index - 1)
        if (prev != null && prev in factorWords) value *= factorWords.getValue(prev)
        if (next != null && next in scaleWords) value *= scaleWords.getValue(next)
        val near = tokens.subList(maxOf(0, index - 3), minOf(tokens.size, index + 4)).any { it in amountVerbs }
        if (value > 0) {
            val cand = Cand(value, index, near, true)
            if (isDateKo) dateFallback += cand else cands += cand
        }
    }
    var run = mutableListOf<String>()
    var runStart = 0
    fun flush() {
        if (run.isNotEmpty()) {
            val v = evaluateWordPhrase(run)
            if (v != null) {
                val near = tokens.subList(maxOf(0, runStart - 3), minOf(tokens.size, runStart + run.size + 3)).any { it in amountVerbs }
                cands += Cand(v, runStart, near, false)
            }
            run = mutableListOf()
        }
    }
    for ((index, token) in tokens.withIndex()) {
        if (token in unitWords || token in scaleWords || token in factorWords || token in halfUnitWords || token == "point") {
            if (run.isEmpty()) runStart = index
            run += token
        } else flush()
    }
    flush()
    val pool = if (cands.isNotEmpty()) cands else dateFallback
    if (pool.isEmpty()) return null to 0
    val best = pool.firstOrNull { it.near } ?: pool.minByOrNull { it.index }!!
    var value = best.value
    var conf = when {
        best.near && best.digit -> 96
        best.near -> 88
        best.digit -> 80
        else -> 75
    }
    // "Paid half to X... total was 150, paid half": the transaction is half the stated total.
    val halfAfterPay = tokens.indices.any { i ->
        tokens[i] in setOf("paid", "diya", "दिया") && tokens.getOrNull(i + 1) in setOf("half", "aadha", "आधा")
    }
    if (halfAfterPay) { value *= 0.5; conf -= 8 }
    return value to conf
}

/** Fuzzy name match: 1 edit always, 2 edits only for long names, and never across a different first letter. */
private fun fuzzyNameOk(a: String, b: String): Boolean {
    if (a.firstOrNull() != b.firstOrNull()) return false
    val d = levenshtein(a, b)
    return d <= 1 || (d == 2 && minOf(a.length, b.length) >= 8)
}

private fun matchContactDetails(tokens: List<String>, transcriptLower: String, contacts: List<String>): Pair<List<String>, Int> {
    val tokenSet = tokens.toSet()
    val matched = contacts.filter { contact ->
        val name = contact.lowercase(Locale.US).trim()
        if (name.isEmpty()) return@filter false
        if (name in transcriptLower) return@filter true
        val nameTokens = name.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        nameTokens.any { token ->
            token in tokenSet ||
                (token.length >= 5 && tokens.any { it.length >= 5 && fuzzyNameOk(it, token) })
        }
    }
    val conf = when {
        matched.isEmpty() -> 0
        matched.any { it.lowercase(Locale.US) in transcriptLower } -> 96
        else -> 72
    }
    return matched to conf
}

private fun matchContacts(tokens: List<String>, transcriptLower: String, contacts: List<String>): List<String> =
    matchContactDetails(tokens, transcriptLower, contacts).first

private val merchantStopwords = setOf("the", "maine", "main", "aur", "and", "saath", "split", "karo", "kal", "aaj",
                                      "parso", "ko", "se", "mein", "hai", "tha", "ke", "ka", "ki", "par",
                                      "my", "our", "bhai", "upi", "account", "inr", "rs", "bank", "wallet",
                                      "और", "में", "को", "से", "के", "का", "की", "पर")

private val nonPersonNouns = setOf(
    "chai", "coffee", "pizza", "petrol", "sabzi", "lunch", "dinner", "breakfast",
    "cab", "taxi", "auto", "metro", "rent", "electricity", "groceries", "fuel",
    "phonepe", "gpay", "paytm", "bhim", "cash", "card",
)

private fun isCapitalizedIn(original: String, word: String): Boolean {
    if (original.isBlank()) return true
    if (word.lowercase(Locale.US) in nonPersonNouns) return false
    return Regex("""(?<![\p{L}\p{N}])${Regex.escape(word)}(?![\p{L}\p{N}])""", RegexOption.IGNORE_CASE)
        .findAll(original)
        .any { m -> m.value.firstOrNull()?.isUpperCase() == true }
}

private fun merchantFromVoice(tokens: List<String>, transcriptLower: String, original: String = ""): String? {
    // Fuzzy keyword match ("zomto" ~ "zomato").
    merchantKeywords.firstOrNull { it in tokenSet(tokens) }?.let { return it }
    tokens.firstOrNull { tok -> merchantKeywords.any { kw -> tok.length >= 4 && kw.startsWith(tok.take(4)) && levenshtein(tok, kw) <= 1 } }
        ?.let { tok -> return merchantKeywords.minByOrNull { levenshtein(tok, it) } }
    // "client Shreya cleared…" / "Varun bhai ne bheje" / "Harsh bhai se freelance…": the person is the counterparty.
    // Precision guard: the name must be CAPITALIZED in the original text (or Devanagari).
    val clientSource = if (original.isNotBlank()) original else transcriptLower
    Regex("""\bclient\s+([\p{L}][\p{L}\p{M}\p{N}_]*)""", RegexOption.IGNORE_CASE).find(clientSource)?.let { m ->
        val raw = m.groupValues[1]
        val lowerName = raw.lowercase(Locale.US)
        val hasCase = raw.any { it.isUpperCase() != it.isLowerCase() }
        if (!hasCase || isCapitalizedIn(original, lowerName)) return lowerName
    }
    for (i in tokens.indices) {
        if (tokens[i] != "ne" && tokens[i] != "se") continue
        var j = i - 1
        if (tokens.getOrNull(j) == "bhai") j -= 1
        val cand = tokens.getOrNull(j)
        if (cand != null && cand !in merchantStopwords && cand.first().isLetter() &&
            cand !in unitWords && cand !in scaleWords && cand !in factorWords && cand !in halfUnitWords &&
            isCapitalizedIn(original, cand)
        ) return cand
    }
    val parIndex = tokens.indexOf("par").takeIf { it > 0 } ?: tokens.indexOf("पर").takeIf { it > 0 } ?: tokens.indexOf("pe").takeIf { it > 0 } ?: -1
    if (parIndex > 0 && tokens[parIndex - 1] !in merchantStopwords) return tokens[parIndex - 1]
    val atIndex = tokens.indexOf("at")
    if (atIndex >= 0) {
        val merchant = tokens.drop(atIndex + 1)
            .filter { it != "the" }
            .takeWhile { it !in listOf("ke", "ko", "par") && it !in unitWords && it !in scaleWords }
        if (merchant.isNotEmpty()) return merchant.take(3).joinToString(" ")
    }
    // "Paid 150 for dinner" / "spent on books" / "Bought chai for 250" / "के लिए"
    for (marker in listOf("for", "on", "bought", "खरीदा")) {
        val idx = tokens.indexOf(marker)
        if (idx >= 0 && idx < tokens.size - 1) {
            val cand = tokens.drop(idx + 1).takeWhile { it !in merchantStopwords && it !in unitWords && it !in scaleWords && !it.first().isDigit() }
            if (cand.isNotEmpty()) return cand.take(2).joinToString(" ")
        }
    }
    // "from PVR Inox worth 268": from X up to worth/for/on.
    val fromIdx = tokens.indexOf("from")
    if (fromIdx >= 0) {
        val cand = tokens.drop(fromIdx + 1).takeWhile { it !in setOf("worth", "for", "on", "to") && it !in merchantStopwords && !it.first().isDigit() }
        if (cand.isNotEmpty()) return cand.take(2).joinToString(" ")
    }
    // "Zepto Marketplace se 536": up to 2 tokens before "se".
    val seIdx = tokens.indexOf("se")
    if (seIdx > 0) {
        val cand = mutableListOf<String>()
        var j = seIdx - 1
        while (j >= 0 && cand.size < 2 && tokens[j] !in merchantStopwords && tokens[j].first().isLetter()) { cand.add(0, tokens[j]); j -= 1 }
        if (cand.isNotEmpty()) return cand.joinToString(" ")
    }
    // "stashed 804 away in emergency fund"
    val inIdx = tokens.indexOf("in")
    if (inIdx >= 0) {
        val cand = tokens.drop(inIdx + 1).takeWhile { it !in merchantStopwords && !it.first().isDigit() }
        if (cand.isNotEmpty()) return cand.take(2).joinToString(" ")
    }
    val keIndex = tokens.indexOf("ke").takeIf { it > 0 } ?: tokens.indexOf("के").takeIf { it > 0 } ?: -1
    if (keIndex > 0 && tokens[keIndex - 1] !in merchantStopwords) return tokens[keIndex - 1]
    return null
}

private fun tokenSet(tokens: List<String>): Set<String> = tokens.toSet()

private fun voiceDate(tokens: List<String>, transcriptLower: String, today: LocalDate): Pair<String, Int> {
    val tarikh = Regex("""(\d{1,2})\s*(?:tarikh|तारीख)""").find(transcriptLower)
    if (tarikh != null) {
        val day = tarikh.groupValues[1].toIntOrNull()
        if (day != null) {
            val clamped = day.coerceIn(1, today.lengthOfMonth())
            return today.withDayOfMonth(clamped).toString() to 95
        }
    }
    val isFuture = tokens.any { token -> futureStems.any { token.startsWith(it) } } || "tomorrow" in tokens
    val explicit = when {
        "day after tomorrow" in transcriptLower || "parso" in tokens || "परसों" in tokens -> today.plusDays(2) to 90
        "last week" in transcriptLower || "pichle hafte" in transcriptLower || "last hafte" in transcriptLower -> today.minusDays(7) to 90
        "last month" in transcriptLower || "pichle mahine" in transcriptLower -> today.minusMonths(1) to 90
        "yesterday" in tokens -> today.minusDays(1) to 92
        "kal" in tokens || "कल" in tokens -> (if (isFuture) today.plusDays(1) else today.minusDays(1)) to 90
        "tomorrow" in tokens -> today.plusDays(1) to 92
        "aaj" in tokens || "आज" in tokens -> today to 95
        else -> null
    }
    if (explicit != null) return explicit.first.toString() to explicit.second
    val ordinal = Regex("""(\d{1,2})(?:st|nd|rd|th)\b""").find(transcriptLower)
        ?: Regex("""(\d{1,2})\s*(?:ko|date)\b""").find(transcriptLower)
    val day = ordinal?.groupValues?.get(1)?.toIntOrNull()
    if (day != null) {
        val clamped = day.coerceIn(1, 28)
        val thisMonth = today.withDayOfMonth(clamped.coerceAtMost(today.lengthOfMonth()))
        return (if (clamped <= today.dayOfMonth) thisMonth else thisMonth.minusMonths(1)).toString() to 80
    }
    return today.toString() to 60
}

/** Required arguments per inferred transaction type; the app asks the user for whatever is missing. */
private fun missingFor(type: String, amount: Double?, contact: String?, splitPeople: List<String>,
                       groupId: String?, needsGroupPick: Boolean): List<String> {
    val required = when (type) {
        "split" -> listOf("amount", "splitPeople", "groupId")
        "transfer" -> listOf("amount", "fromAccountId", "toAccountId")
        "savings" -> listOf("amount", "goalId")
        "person" -> listOf("amount", "contactId")
        "income" -> listOf("amount", "accountId")
        else -> listOf("amount", "accountId")
    }
    return required.filter {
        when (it) {
            "amount" -> amount == null
            "splitPeople" -> splitPeople.isEmpty()
            "groupId" -> groupId == null && needsGroupPick
            "contactId" -> contact == null
            else -> true // accountId/fromAccountId/toAccountId/goalId are resolved by the app, never by this parser
        }
    }
}

/**
 * Parse a voice transcript into review-drawer suggestions. Pure: callers load
 * contact names and group refs; this function never writes anything.
 */
fun parseVoice(
    transcript: String,
    contacts: List<String>,
    groups: List<GroupRef>,
    today: LocalDate = LocalDate.now(),
): VoiceParse {
    val tokens = tokenize(transcript)
    val lower = transcript.lowercase(Locale.US)
    val (amount, amountConf) = findAmount(tokens)
    val neBheje = Regex("""\bne\b.{0,25}\bbheje\b""").containsMatchIn(lower) && !Regex("""\bko\b.{0,15}\bbheje\b""").containsMatchIn(lower)
    val tookFrom = Regex("""\btook\b.{0,30}\bfrom\b""").containsMatchIn(lower)
    val hasCredit = tokens.any { token -> creditStems.any { token.startsWith(it) } } || neBheje || tookFrom ||
        Regex("""\b(?:gave|sent|paid|transferred)\s+me\b""").containsMatchIn(lower) ||
        Regex("""\bne\s+mujhe\b""").containsMatchIn(lower) ||
        ("मुझे" in tokens && tokens.any { it in setOf("दिए", "दिया", "भेजे") })
    val hasDebit = tokens.any { token -> debitStems.any { token.startsWith(it) } }
    val returnWord = tokens.any { it in setOf("wapas", "laut", "return", "returned", "back", "वापस", "लौट") } || "return" in lower
    val willGiveBack = tokens.any { it in setOf("dega", "degi", "denge", "dunga", "देगा", "देंगे", "दूंगा") }
    // "udhar liye" = borrowed (money in) even though "liye" is a debit stem; "udhar diye" = lent (out).
    val borrowed = lower.contains("udhar li") || lower.contains("उधार लि") || lower.contains("udhaar li") ||
        lower.contains("udhar pakda") || lower.contains("borrow") || Regex("""\b(?:took|take)\b.{0,20}\bloan\b""").containsMatchIn(lower) ||
        lower.contains("कर्ज़ लि") || lower.contains("क़र्ज़ लि") || lower.contains("karz li")
    val owes = lower.contains("dena hai") || lower.contains("dena h") || lower.contains("देने हैं") || lower.contains("dunga") || lower.contains("दूंगा")
    val direction = when {
        borrowed -> "in"
        owes -> "out"
        returnWord && willGiveBack -> "out" // "he will give it back" = you lent it
        "refund" in lower -> "in"  // a refund is money back by definition
        returnWord && !willGiveBack && (hasDebit || hasCredit) -> "in"
        hasCredit && !hasDebit -> "in"
        hasDebit && !hasCredit -> "out"
        hasCredit && hasDebit -> "out"
        else -> "out"
    }
    val directionConf = when {
        borrowed || owes -> 85
        "refund" in lower -> 90
        returnWord && !willGiveBack && (hasDebit || hasCredit) -> 88
        hasCredit && !hasDebit -> 92
        hasDebit && !hasCredit -> 92
        hasCredit && hasDebit -> 50
        else -> 55 // default out, no evidence
    }
    val (matchedContacts, contactConf) = matchContactDetails(tokens, lower, contacts)
    val hasSplitWord = "split" in tokens || "बाँटो" in tokens || "बांटो" in tokens || "बाटो" in tokens || "बाँटा" in tokens ||
        "बांटा" in tokens || "baanto" in tokens || "baant" in tokens || "hissa" in tokens || "हिस्सा" in tokens
    val namedGroup = groups.firstOrNull { group ->
        val gn = group.name.trim().lowercase(Locale.US)
        gn.isNotEmpty() && Regex("""(?<![\p{L}\p{N}])${Regex.escape(gn)}(?![\p{L}\p{N}])""").containsMatchIn(lower)
    }
    fun groupContainsAll(group: GroupRef): Boolean {
        if (matchedContacts.isEmpty()) return false
        val members = group.memberNames.map { it.lowercase(Locale.US) }
        return matchedContacts.all { contact ->
            val c = contact.lowercase(Locale.US)
            members.any { it == c || it.startsWith(c) || c.startsWith(it) }
        }
    }
    val uniqueGroup = namedGroup ?: groups.filter { groupContainsAll(it) }.singleOrNull()
    val isSplit = hasSplitWord || (matchedContacts.size >= 2 && amountsBeforeSplit(transcript))
    val merchant = if (matchedContacts.isNotEmpty() && !isSplit) null else merchantFromVoice(tokens, lower, transcript)
    val contactName = if (matchedContacts.isNotEmpty() && !isSplit) matchedContacts.first() else null
    val (date, dateConf) = voiceDate(tokens, lower, today)
    val categoryHint = categoryHintFor(transcript)
    val groupConf = when {
        !isSplit -> 0
        namedGroup != null -> 90
        uniqueGroup != null -> 92
        else -> 40
    }
    val splitConf = when {
        !isSplit -> 0
        hasSplitWord -> 92
        else -> 80
    }
    val needsGroupPick = isSplit && uniqueGroup == null
    val type = when {
        isSplit -> "split"
        tokens.any { it in setOf("transfer", "transferred", "स्थानांतरित") } -> "transfer"
        tokens.any { it in setOf("sip", "savings", "invest", "mutual", "बचत", "निवेश") } -> "savings"
        contactName != null -> "person"
        direction == "in" -> "income"
        else -> "expense"
    }
    val missing = missingFor(type, amount, contactName, matchedContacts, uniqueGroup?.id, needsGroupPick)
    val merchantConf = if (merchant != null) (if (merchantKeywords.any { it in merchant.lowercase() }) 90 else 70) else 0
    val confidences = mapOf(
        "amount" to amountConf,
        "direction" to directionConf,
        "merchant" to merchantConf,
        "contact" to contactConf,
        "date" to dateConf,
        "split" to splitConf,
        "group" to groupConf,
    )
    val extras = listOf(merchantConf, contactConf, dateConf, splitConf, groupConf).filter { it > 0 }
    val overall = if (amount == null) 10
    else {
        val critical = minOf(amountConf, directionConf)
        val extrasAvg = if (extras.isNotEmpty()) extras.average() else critical.toDouble()
        ((critical * 2 + extrasAvg) / 3).toInt().coerceIn(5, 99).let { minOf(it, critical) }
    }
    return VoiceParse(
        amount = amount,
        direction = direction,
        merchant = merchant,
        contactName = contactName,
        groupId = if (isSplit) uniqueGroup?.id else null,
        groupName = if (isSplit) uniqueGroup?.name else null,
        categoryHint = categoryHint,
        date = date,
        isSplit = isSplit,
        splitPeople = if (isSplit) matchedContacts else emptyList(),
        needsGroupPick = needsGroupPick,
        amountMissing = amount == null,
        note = if (isSplit && uniqueGroup == null && matchedContacts.isNotEmpty()) {
            "Split with ${matchedContacts.joinToString(", ")}"
        } else null,
        transactionType = type,
        confidences = confidences + ("overall" to overall),
        missing = missing,
    )
}

private fun amountsBeforeSplit(transcript: String): Boolean {
    // Named-people split heuristics need a split hint somewhere; amounts alone
    // are handled by contacts everywhere else. Kept explicit: "split" word or
    // "saath" (with) + at least two matched people is decided by caller via isSplit.
    return "split" in transcript.lowercase(Locale.US) || "saath" in transcript.lowercase(Locale.US)
}

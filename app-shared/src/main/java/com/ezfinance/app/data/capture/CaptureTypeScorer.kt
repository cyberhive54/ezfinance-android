package com.ezfinance.app.data.capture

import com.ezfinance.app.data.repository.CapturedItem

enum class CaptureSaveTarget(
    val wireKey: String,
    val label: String,
    val subtitle: String,
) {
    EXPENSE("expense", "Expense", "Money spent from a wallet"),
    INCOME("income", "Income", "Money received into a wallet"),
    TRANSFER("transfer", "Transfer", "Move between your own wallets"),
    LENT("lent", "I Gave (Lent)", "You lent or paid on someone's behalf"),
    BORROWED("borrowed", "I Got (Borrow)", "Someone paid or lent money to you"),
    SUBSCRIPTION("subscription", "Subscription", "Track as a recurring bill"),
    SPLIT("split", "Split", "Split this expense inside a group"),
    GROUP_EXPENSE("group", "Group Expense", "Add straight to a shared group"),
    ;

    companion object {
        fun fromWire(key: String?): CaptureSaveTarget? =
            entries.firstOrNull { it.wireKey.equals(key?.trim(), ignoreCase = true) }
    }
}

data class CaptureTypeScore(
    val target: CaptureSaveTarget,
    val confidencePct: Int,
    val missingFields: List<String> = emptyList(),
    val reason: String? = null,
) {
    val isReadyForOneTap: Boolean get() = missingFields.isEmpty()
}

object CaptureTypeScorer {
    private val SUBSCRIPTION_KEYWORDS = listOf(
        "netflix", "spotify", "youtube", "apple", "icloud", "google one", "prime",
        "hotstar", "jiohotstar", "disney", "chatgpt", "openai", "adobe", "canva",
        "microsoft", "dropbox", "gym", "cult.fit", "patreon", "membership",
    )

    private val P2P_HINT_KEYWORDS = listOf(
        "upi", "imps", "neft", "rtgs", "p2p", "sent to", "paid to", "received from", "from ",
    )

    private val PERSON_NAME_PATTERN = Regex("^[A-Za-z][A-Za-z .'-]{1,40}$")

    fun rank(
        item: CapturedItem,
        selectedAccountId: String? = item.fields.suggestedAccountId,
        selectedToAccountId: String? = null,
        selectedContactId: String? = item.fields.suggestedContactId,
        selectedGroupId: String? = item.fields.matchedTargetId?.takeIf { item.fields.matchedTargetType == "group" },
    ): List<CaptureTypeScore> {
        val f = item.fields
        val amountMissing = f.amount == null || f.amount <= 0.0
        val directionMissing = f.direction.isBlank()
        val isDebit = f.direction == "debit"
        val isCredit = f.direction == "credit"
        val merchantLower = f.merchant?.trim()?.lowercase().orEmpty()
        val hasContact = !selectedContactId.isNullOrBlank() || f.matchedTargetType == "contact"
        val hasGroup = !selectedGroupId.isNullOrBlank() || f.matchedTargetType == "group"
        val isTransferCue = item.possibleTransfer ||
            f.suggestedKind == "transfer" ||
            "self transfer" in merchantLower ||
            "own account" in merchantLower
        val isSubscriptionCue = f.categoryHint.equals("Subscriptions", ignoreCase = true) ||
            SUBSCRIPTION_KEYWORDS.any { it in merchantLower }
        val looksLikePerson = hasContact ||
            (f.merchant != null &&
                PERSON_NAME_PATTERN.matches(f.merchant.trim()) &&
                f.merchant.trim().split(Regex("\\s+")).size in 1..3 &&
                P2P_HINT_KEYWORDS.any { it in (item.row.rawBody?.lowercase().orEmpty()) })

        fun baseMissing(vararg extras: Pair<String, Boolean>): List<String> = buildList {
            if (amountMissing) add("amount")
            extras.forEach { (k, isMissing) -> if (isMissing) add(k) }
        }

        val expensePct = when {
            isTransferCue -> 48
            isDebit && hasGroup -> 62
            isDebit && isSubscriptionCue -> 74
            isDebit && hasContact -> 60
            isDebit -> 92
            directionMissing -> 68
            else -> 16
        }
        val incomePct = when {
            isTransferCue -> 34
            isCredit && hasContact -> 62
            isCredit -> 92
            directionMissing -> 46
            else -> 14
        }
        val transferPct = when {
            item.possibleTransfer -> 95
            f.suggestedKind == "transfer" -> 86
            !directionMissing -> 34
            else -> 24
        }
        val lentPct = when {
            hasContact && isDebit -> 88
            looksLikePerson && isDebit -> 66
            isDebit -> 32
            directionMissing -> 30
            else -> 12
        }
        val borrowedPct = when {
            hasContact && isCredit -> 88
            looksLikePerson && isCredit -> 66
            isCredit -> 32
            directionMissing -> 28
            else -> 12
        }
        val subPct = when {
            isSubscriptionCue && isDebit -> 90
            isSubscriptionCue -> 58
            isDebit -> 36
            else -> 10
        }
        val groupPct = when {
            f.suggestedKind == "group" -> 92
            hasGroup && isDebit -> 89
            hasGroup -> 70
            isDebit -> 28
            else -> 10
        }
        val splitPct = when {
            f.suggestedKind == "split" -> 94
            hasGroup && isDebit -> 80
            (hasContact || f.categoryHint.equals("Dining", ignoreCase = true)) && isDebit -> 54
            isDebit -> 24
            else -> 10
        }

        return listOf(
            CaptureTypeScore(
                target = CaptureSaveTarget.EXPENSE,
                confidencePct = expensePct,
                missingFields = baseMissing(
                    "accountId" to selectedAccountId.isNullOrBlank(),
                    "direction" to isCredit,
                ).filterNot { it == "direction" && !directionMissing },
                reason = if (isDebit) "Debit payment detected" else null,
            ),
            CaptureTypeScore(
                target = CaptureSaveTarget.INCOME,
                confidencePct = incomePct,
                missingFields = baseMissing(
                    "accountId" to selectedAccountId.isNullOrBlank(),
                ),
                reason = if (isCredit) "Credit inflow detected" else null,
            ),
            CaptureTypeScore(
                target = CaptureSaveTarget.TRANSFER,
                confidencePct = transferPct,
                missingFields = baseMissing(
                    "accountId" to selectedAccountId.isNullOrBlank(),
                    "toAccountId" to selectedToAccountId.isNullOrBlank(),
                ),
                reason = if (isTransferCue) "Matched own-account transfer pattern" else null,
            ),
            CaptureTypeScore(
                target = CaptureSaveTarget.LENT,
                confidencePct = lentPct,
                missingFields = baseMissing(
                    "contactId" to selectedContactId.isNullOrBlank(),
                ),
                reason = if (hasContact && isDebit) "Matched contact (you paid/gave)" else null,
            ),
            CaptureTypeScore(
                target = CaptureSaveTarget.BORROWED,
                confidencePct = borrowedPct,
                missingFields = baseMissing(
                    "contactId" to selectedContactId.isNullOrBlank(),
                ),
                reason = if (hasContact && isCredit) "Matched contact (you received)" else null,
            ),
            CaptureTypeScore(
                target = CaptureSaveTarget.GROUP_EXPENSE,
                confidencePct = groupPct,
                missingFields = baseMissing(
                    "groupId" to selectedGroupId.isNullOrBlank(),
                ),
                reason = if (hasGroup) "Matched group or member" else null,
            ),
            CaptureTypeScore(
                target = CaptureSaveTarget.SPLIT,
                confidencePct = splitPct,
                missingFields = baseMissing(
                    "friends" to false,
                ),
                reason = if (f.suggestedKind == "split" || hasGroup) "Split candidate" else null,
            ),
        ).sortedWith(compareByDescending<CaptureTypeScore> { it.confidencePct }.thenBy { it.target.ordinal })
    }
}

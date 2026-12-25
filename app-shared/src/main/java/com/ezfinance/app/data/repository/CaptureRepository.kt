package com.ezfinance.app.data.repository

import com.ezfinance.app.data.capture.BalanceOnlyCapture
import com.ezfinance.app.data.capture.CaptureSaveTarget
import com.ezfinance.app.data.capture.OtpScrubber
import com.ezfinance.app.data.capture.ParsedCapture
import com.ezfinance.app.data.capture.SenderKind
import com.ezfinance.app.data.capture.accountLinkKey
import com.ezfinance.app.data.capture.applyRules
import com.ezfinance.app.data.capture.classifySender
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.capture.capturedDate
import com.ezfinance.app.data.capture.dedupHash
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CaptureRuleRow
import com.ezfinance.app.data.model.CapturedFields
import com.ezfinance.app.data.model.CapturedItemRow
import com.ezfinance.app.data.model.CapturedParsedUpdate
import com.ezfinance.app.data.model.CapturedStatusUpdate
import com.ezfinance.app.data.model.UnrecognizedSmsRow
import com.ezfinance.app.data.model.WalletBalanceCheckpointRow
import com.ezfinance.app.data.model.fieldsFromJson
import com.ezfinance.app.data.model.toJson
import java.math.BigDecimal
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CapturedItem(
    val row: CapturedItemRow,
    val fields: CapturedFields,
    /** Opposite-direction pair with both accounts resolved — likely an own transfer (suggestion only). */
    val possibleTransfer: Boolean = false,
)

/** Result of inserting a captured row: distinct from a silent dedup conflict. */
data class CaptureInsertResult(
    val inserted: Boolean,
    val itemId: String? = null,
)

fun toCapturedItem(row: CapturedItemRow): CapturedItem =
    CapturedItem(row = row, fields = fieldsFromJson(row.parsed))

enum class StageKind { INSERTED, MERGED_BY_REF, DUPLICATE_IGNORED }

data class StageOutcome(val kind: StageKind, val itemId: String? = null)

/** Account inference: last-4 match on name/institution, else the most-used (first) account. */
fun inferAccount(last4: String?, accounts: List<AccountRow>): AccountRow? {
    if (accounts.isEmpty()) return null
    if (last4 != null) {
        accounts.firstOrNull {
            last4 in it.name || (it.institution?.contains(last4) == true)
        }?.let { return it }
    }
    return accounts.first()
}

interface CaptureDataSource {
    suspend fun listItems(userId: String, status: String): List<CapturedItemRow>
    suspend fun listDetected(userId: String): List<CapturedItemRow>
    /** Returns whether a new row was inserted; false means an existing row matched dedup_hash. */
    suspend fun insertItem(row: CapturedItemRow): CaptureInsertResult
    suspend fun updateStatus(userId: String, id: String, update: CapturedStatusUpdate)
    suspend fun updateParsed(userId: String, id: String, update: CapturedParsedUpdate)
    suspend fun listRules(userId: String): List<CaptureRuleRow>
    suspend fun upsertRule(row: CaptureRuleRow)
    suspend fun deleteRule(userId: String, id: String) {}

    /** Lightweight preview query for the scan dashboard / review queue. */
    suspend fun listRecentItems(userId: String, status: String, limit: Int): List<CapturedItemRow> =
        listItems(userId, status).take(limit.coerceAtLeast(0))
}

data class CaptureApprovalRequest(
    val item: CapturedItem,
    val target: CaptureSaveTarget,
    val accountId: String? = null,
    val toAccountId: String? = null,
    val category: String? = null,
    val direction: String = item.fields.direction.ifBlank { "debit" },
    val amount: Double = item.fields.amount ?: 0.0,
    val date: String = capturedDate(
        runCatching { Instant.parse(item.row.capturedAt).toEpochMilli() }.getOrDefault(System.currentTimeMillis()),
    ),
    val description: String = item.fields.merchant?.takeIf { it.isNotBlank() } ?: "Payment",
    val contactId: String? = item.fields.suggestedContactId,
    val groupId: String? = item.fields.matchedTargetId?.takeIf { item.fields.matchedTargetType == "group" },
    val billingCycle: String = "monthly",
)

class CaptureRepository(
    private val source: CaptureDataSource = if (OfflineRuntime.isInitialized && !OfflineRuntime.isCloudModeEnabled()) {
        OfflineRuntime.captureDataSource()
    } else { com.ezfinance.app.data.local.OfflineRuntime.uninitializedDataSource() },
    private val transactions: TransactionsRepository = TransactionsRepository(),
    private val ledger: LedgerRepository = LedgerRepository(),
    private val userIdProvider: () -> String = {
        if (OfflineRuntime.isInitialized) OfflineRuntime.activeUserId() else "local"
    },
    private val subscriptions: SubscriptionsRepository = SubscriptionsRepository(),
    private val groups: GroupsRepository = GroupsRepository(),
    private val taxonomy: TaxonomyRepository = TaxonomyRepository(),
) {
    suspend fun load(status: String): Result<List<CapturedItem>> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "capture:$uid:$status") { loadUncached(status) }
    }

    private suspend fun loadUncached(status: String): Result<List<CapturedItem>> = runCatching {
        val userId = userIdProvider()
        val rules = runCatching { source.listRules(userId) }.getOrDefault(emptyList())
        val parsedRules = rules.map {
            com.ezfinance.app.data.capture.CaptureRule(it.merchantKeyword, it.category, it.accountId)
        }
        val txSnapshot = if (status == "detected") {
            runCatching { transactions.load().getOrThrow() }.getOrNull()
        } else {
            null
        }
        val existingAmounts = txSnapshot?.items?.map { it.amount to it.date }?.toSet() ?: emptySet()
        val accountLinks = parsedRules
            .filter { it.merchantKeyword.startsWith("acct:") && it.accountId != null }
            .associate { it.merchantKeyword to it.accountId!! }
        val personRules = rules.filter { it.merchantKeyword.startsWith("person:") }
        val ledgerContacts = if (status == "detected" && OfflineRuntime.isInitialized) {
            runCatching { ledger.load().getOrThrow().contacts }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val groupSummaries = if (status == "detected" && OfflineRuntime.isInitialized) {
            runCatching { groups.load().getOrThrow() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val activeNonCashWallets = txSnapshot?.accounts.orEmpty().filter {
            it.isActive && !it.type.equals("cash", ignoreCase = true)
        }
        val hasZeroNonCashWallets = txSnapshot != null && activeNonCashWallets.isEmpty()

        val rows = source.listItems(userId, status)
        val mapped = withContext(Dispatchers.Default) {
        rows.map { row ->
            val base = toCapturedItem(row)
            val item = if (status == "detected" && (base.fields.amount to row.capturedAt.take(10)) in existingAmounts) {
                base.copy(row = base.row.copy(possibleDuplicate = true))
            } else {
                base
            }
            val parsed = item.fields.amount?.let { amount ->
                applyRules(
                    ParsedCapture(
                        amount = amount,
                        direction = item.fields.direction,
                        merchant = item.fields.merchant,
                        accountLast4 = item.fields.accountLast4,
                        currency = item.fields.currency,
                        ref = item.fields.ref,
                        categoryHint = item.fields.categoryHint,
                        suggestedKind = item.fields.suggestedKind,
                    ),
                    parsedRules.filterNot {
                        it.merchantKeyword.startsWith("acct:") || it.merchantKeyword.startsWith("person:")
                    },
                )
            }
            val senderClass = classifySender(row.sender, row.source, row.rawBody.orEmpty())
            val bankKey = senderClass.bankKey
            val ruleAccountId = item.fields.merchant?.lowercase()?.let { m ->
                parsedRules.firstOrNull {
                    !it.merchantKeyword.startsWith("acct:") &&
                        !it.merchantKeyword.startsWith("person:") &&
                        it.accountId != null &&
                        m.contains(it.merchantKeyword.lowercase())
                }?.accountId
            }
            val resolvedAccountId = item.fields.suggestedAccountId
                ?: accountLinkKey(bankKey, item.fields.accountLast4)?.let { accountLinks[it] }
                ?: ruleAccountId
                ?: item.fields.accountLast4?.let { last4 ->
                    txSnapshot?.accounts?.firstOrNull { account ->
                        account.currency.equals(item.fields.currency, ignoreCase = true) &&
                            Regex("\\d{4,}").find(account.notes.orEmpty())?.value?.takeLast(4) == last4
                    }?.id
                }

            val merchantLower = item.fields.merchant?.trim()?.lowercase().orEmpty()
            val bodyLower = row.rawBody?.lowercase().orEmpty()
            val matchedPersonRule = if (merchantLower.isNotBlank() || bodyLower.isNotBlank()) {
                personRules.firstOrNull { r ->
                    val kw = r.merchantKeyword.removePrefix("person:").trim().lowercase()
                    kw.isNotBlank() && (merchantLower.contains(kw) || bodyLower.contains(kw))
                }
            } else {
                null
            }

            val resolvedContactId = item.fields.suggestedContactId
                ?: matchedPersonRule?.accountId?.takeIf { matchedPersonRule.category == "contact" }
                ?: item.fields.merchant?.let { merchant ->
                    ledgerContacts.firstOrNull { c ->
                        c.name.equals(merchant.trim(), ignoreCase = true) ||
                            merchant.trim().lowercase().contains(c.name.trim().lowercase())
                    }?.id
                }
            val matchedGroup = matchedPersonRule?.accountId
                ?.takeIf { matchedPersonRule.category == "group" || matchedPersonRule.category == "split" }
                ?.let { gid -> groupSummaries.firstOrNull { it.id == gid } }
                ?: groupSummaries.firstOrNull { grp ->
                    (merchantLower.isNotBlank() && grp.name.lowercase() in merchantLower) ||
                        (merchantLower.isNotBlank() && grp.members.any { m ->
                            m.displayName.trim().length >= 3 && merchantLower.contains(m.displayName.trim().lowercase())
                        })
                }
            val targetType = item.fields.matchedTargetType ?: when {
                matchedGroup != null -> "group"
                resolvedContactId != null -> "contact"
                else -> null
            }
            val targetId = item.fields.matchedTargetId ?: matchedGroup?.id ?: resolvedContactId

            val headerStatus = if (item.fields.headerStatus != "verified") {
                item.fields.headerStatus
            } else if (senderClass.kind == SenderKind.HEADER_MISMATCH) {
                "header_mismatch"
            } else if (
                senderClass.kind == SenderKind.BANK_APP ||
                senderClass.kind == SenderKind.UPI_APP ||
                senderClass.kind == SenderKind.WALLET ||
                senderClass.kind == SenderKind.ALLOWED_APP
            ) {
                "allowed_app"
            } else {
                "verified"
            }

            val suggestedNewWalletName = item.fields.suggestedNewWalletName ?: if (
                status == "detected" &&
                resolvedAccountId == null &&
                hasZeroNonCashWallets &&
                (bankKey != null || item.fields.accountLast4 != null)
            ) {
                val baseLabel = bankKey ?: senderClass.label
                item.fields.accountLast4?.let { "$baseLabel ··$it" } ?: baseLabel
            } else {
                null
            }

            val updatedMissing = item.fields.missing.filterNot { key ->
                (key == "accountId" && resolvedAccountId != null) ||
                    (key == "direction" && item.fields.direction.isNotBlank()) ||
                    (key == "contactId" && resolvedContactId != null)
            }
            item.copy(
                fields = item.fields.copy(
                    categoryHint = parsed?.categoryHint ?: item.fields.categoryHint,
                    suggestedAccountId = resolvedAccountId,
                    suggestedContactId = resolvedContactId,
                    matchedTargetType = targetType,
                    matchedTargetId = targetId,
                    headerStatus = headerStatus,
                    suggestedKind = item.fields.suggestedKind ?: when (matchedPersonRule?.category) {
                        "split" -> "split"
                        "group" -> "group"
                        else -> null
                    },
                    suggestedNewWalletName = suggestedNewWalletName,
                    missing = updatedMissing,
                ),
            )
        }
        }
        // Dedup + duplicate/own-transfer reconciliation moved off the main thread and
        // rewritten to bucket by (amount, direction) instead of an O(n²) full scan.
        if (status != "detected" || mapped.size < 2) mapped else withContext(Dispatchers.Default) { reconcileCapturedItems(mapped) }
    }

    suspend fun detectedCount(): Int = withContext(Dispatchers.IO) {
        runCatching { source.listDetected(userIdProvider()).size }.getOrDefault(0)
    }

    /** Lightweight preview query (no reconciliation) for the scan dashboard/review queue. */
    suspend fun loadRecent(status: String = "detected", limit: Int = 6): Result<List<CapturedItem>> = runCatching {
        withContext(Dispatchers.IO) {
            source.listRecentItems(userIdProvider(), status, limit.coerceIn(1, 50))
                .map { row -> toCapturedItem(row) }
        }
    }

    suspend fun listUnrecognized(): Result<List<UnrecognizedSmsRow>> = runCatching {
        if (!OfflineRuntime.isInitialized) return@runCatching emptyList()
        OfflineRuntime.engine.listUnrecognizedSms(OfflineRuntime.activeUserId())
    }

    /**
     * Records an SMS that could not be turned into a payment ONLY when it is transaction-like
     * or a bank-header miss, with all OTPs/PINs/verification codes redacted before storage.
     */
    suspend fun saveUnrecognized(
        sender: String,
        body: String,
        timestampEpochMs: Long,
        reason: String,
        sourceName: String = "sms_live",
    ) {
        if (!OfflineRuntime.isInitialized) return
        val senderClass = classifySender(sender, sourceName, body)
        if (!OtpScrubber.isDiagnosticWorthy(body, senderClass)) return
        val cleanBody = OtpScrubber.scrub(body)
        runCatching {
            OfflineRuntime.engine.insertUnrecognizedSms(
                UnrecognizedSmsRow(
                    userId = OfflineRuntime.activeUserId(),
                    sender = sender,
                    body = cleanBody,
                    reason = reason,
                    receivedAt = Instant.ofEpochMilli(timestampEpochMs).toString(),
                    createdAt = Instant.now().toString(),
                ),
            )
        }
    }

    /** Apply Munim-enhanced fields to a still-detected item (re-confirm required before adding). */
    suspend fun updateDetectedFields(id: String, fields: CapturedFields, confidence: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        source.updateParsed(userIdProvider(), id, CapturedParsedUpdate(fields.toJson(), confidence))
    }

    suspend fun stage(
        sourceName: String,
        sender: String,
        body: String,
        timestampEpochMs: Long,
        parsed: ParsedCapture,
        thumbPath: String? = null,
        originalPath: String? = null,
        dateIso: String? = null,
        knownHashes: MutableSet<String>? = null,
        knownRefs: MutableMap<String, CapturedItemRow>? = null,
    ): Result<StageOutcome> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val hash = dedupHash(sender, body, timestampEpochMs)
        if (knownHashes != null && hash in knownHashes) {
            return@runCatching StageOutcome(StageKind.DUPLICATE_IGNORED)
        }
        val senderClass = classifySender(sender, sourceName, body)
        val cappedPct = minOf(parsed.confidencePct, senderClass.confidenceCap)
        val cappedTier = com.ezfinance.app.data.capture.tierForPct(cappedPct)
        val headerStatus = when (senderClass.kind) {
            SenderKind.HEADER_MISMATCH -> "header_mismatch"
            SenderKind.BANK_APP, SenderKind.UPI_APP, SenderKind.WALLET, SenderKind.ALLOWED_APP -> "allowed_app"
            SenderKind.SCAN -> "scan"
            SenderKind.UNKNOWN -> "unknown"
            SenderKind.BANK_SMS -> "verified"
        }
        val mergedRef = parsed.ref
        if (mergedRef != null && senderClass.kind != SenderKind.UNKNOWN) {
            val existingRow = if (knownRefs != null) {
                knownRefs[mergedRef]
            } else {
                runCatching { source.listDetected(userId) }.getOrDefault(emptyList())
                    .firstOrNull { fieldsFromJson(it.parsed).ref == mergedRef }
            }
            if (existingRow != null) {
                val existing = fieldsFromJson(existingRow.parsed)
                val mergedAmount = existing.amount ?: parsed.amount
                val mergedDirection = existing.direction.takeIf { it.isNotBlank() } ?: parsed.direction
                val merged = existing.copy(
                    amount = mergedAmount,
                    direction = mergedDirection,
                    merchant = existing.merchant ?: parsed.merchant,
                    accountLast4 = existing.accountLast4 ?: parsed.accountLast4,
                    currency = existing.currency,
                    ref = mergedRef,
                    categoryHint = existing.categoryHint ?: parsed.categoryHint,
                    balanceAfter = parsed.balanceAfter ?: existing.balanceAfter,
                    suggestedKind = existing.suggestedKind ?: parsed.suggestedKind,
                    headerStatus = if (existing.headerStatus == "verified") existing.headerStatus else headerStatus,
                    sources = (existing.sources + sourceName).distinct(),
                    bankName = existing.bankName ?: parsed.bankName,
                    creditLimit = existing.creditLimit ?: parsed.creditLimit,
                    isFromCard = existing.isFromCard || parsed.isFromCard,
                    fromAccount = existing.fromAccount ?: parsed.fromAccount,
                    toAccount = existing.toAccount ?: parsed.toAccount,
                    isMobileWallet = existing.isMobileWallet || parsed.isMobileWallet,
                    accountCurrency = existing.accountCurrency ?: parsed.accountCurrency,
                    reportedAvailableCredit = existing.reportedAvailableCredit
                        ?: parsed.reportedAvailableCredit,
                    reportedAvailableCreditCurrency = existing.reportedAvailableCreditCurrency
                        ?: parsed.reportedAvailableCreditCurrency,
                    transactionType = existing.transactionType ?: parsed.transactionType?.name,
                    transactionHash = existing.transactionHash ?: parsed.transactionHash,
                    missing = (existing.missing + parsed.missing).distinct().filterNot { key ->
                        (key == "amount" && mergedAmount != null) ||
                            (key == "direction" && mergedDirection.isNotBlank())
                    },
                )
                val conf = if (com.ezfinance.app.data.capture.confidencePctForTier(existingRow.confidence) >= cappedPct) {
                    existingRow.confidence
                } else {
                    cappedTier
                }
                source.updateParsed(userId, existingRow.id, CapturedParsedUpdate(merged.toJson(), conf))
                knownHashes?.add(hash)
                knownRefs?.let { refs ->
                    refs[mergedRef] = existingRow.copy(parsed = merged.toJson(), confidence = conf)
                }
                return@runCatching StageOutcome(StageKind.MERGED_BY_REF, itemId = existingRow.id)
            }
        }
        val capturedAt = dateIso?.let { iso ->
            runCatching {
                java.time.LocalDate.parse(iso)
                    .atStartOfDay(java.time.ZoneId.systemDefault())
                    .toInstant()
                    .toString()
            }.getOrDefault(Instant.ofEpochMilli(timestampEpochMs).toString())
        } ?: Instant.ofEpochMilli(timestampEpochMs).toString()
        val metadataMap = buildMap<String, String> {
            put("sender", sender)
            put("channel", sourceName)
            put("smsEpochMs", timestampEpochMs.toString())
            senderClass.bankKey?.let { put("bankKey", it) }
        }
        val insertResult = source.insertItem(
            CapturedItemRow(
                userId = userId,
                dedupHash = hash,
                source = sourceName,
                sender = sender,
                capturedAt = capturedAt,
                rawBody = body,
                parsed = CapturedFields(
                    amount = parsed.amount,
                    direction = parsed.direction,
                    merchant = parsed.merchant,
                    accountLast4 = parsed.accountLast4,
                    currency = parsed.currency,
                    ref = parsed.ref,
                    categoryHint = parsed.categoryHint,
                    dateStr = dateIso,
                    thumbPath = thumbPath,
                    originalPath = originalPath,
                    balanceAfter = parsed.balanceAfter,
                    sources = listOf(sourceName),
                    missing = parsed.missing,
                    confidences = parsed.confidences,
                    rawMetadata = metadataMap,
                    headerStatus = headerStatus,
                    suggestedKind = parsed.suggestedKind,
                    bankName = parsed.bankName,
                    creditLimit = parsed.creditLimit,
                    isFromCard = parsed.isFromCard,
                    fromAccount = parsed.fromAccount,
                    toAccount = parsed.toAccount,
                    isMobileWallet = parsed.isMobileWallet,
                    accountCurrency = parsed.accountCurrency,
                    reportedAvailableCredit = parsed.reportedAvailableCredit,
                    reportedAvailableCreditCurrency = parsed.reportedAvailableCreditCurrency,
                    transactionType = parsed.transactionType?.name,
                    transactionHash = parsed.transactionHash,
                ).toJson(),
                confidence = cappedTier,
                status = "detected",
            ),
        )
        knownHashes?.add(hash)
        if (!insertResult.inserted) {
            StageOutcome(StageKind.DUPLICATE_IGNORED, itemId = insertResult.itemId)
        } else {
            StageOutcome(StageKind.INSERTED, itemId = insertResult.itemId)
        }
    }

    /** What [stage] actually did — backfill counters depend on the distinction. */
    suspend fun preloadKnownCaptures(): Result<Pair<MutableSet<String>, MutableMap<String, CapturedItemRow>>> =
        runCatching {
            val userId = userIdProvider()
            // Include saved + ignored rows too: their dedup hashes must not resurface on rescan.
            val rows = source.listItems(userId, "detected") +
                source.listItems(userId, "added") +
                source.listItems(userId, "dismissed")
            val hashes = rows.map { it.dedupHash }.toMutableSet()
            val refs = mutableMapOf<String, CapturedItemRow>()
            rows.filter { it.status == "detected" }.forEach { row ->
                fieldsFromJson(row.parsed).ref?.let { ref -> refs.putIfAbsent(ref, row) }
            }
            hashes to refs
        }

    private suspend fun resolveCategoryIdOrUncategorised(
        kind: String,
        preferredName: String?,
    ): String? {
        val categories = runCatching { transactions.load().getOrThrow().categories }.getOrDefault(emptyList())
        val targetName = preferredName?.trim()?.takeIf { it.isNotBlank() }
        if (targetName != null) {
            categories.firstOrNull {
                it.name.equals(targetName, ignoreCase = true) && it.kind == kind
            }?.let { return it.id }
            categories.firstOrNull { it.name.equals(targetName, ignoreCase = true) }?.let { return it.id }
        }
        val existingUncat = categories.firstOrNull {
            it.name.equals("Uncategorised", ignoreCase = true) && it.kind == kind
        } ?: categories.firstOrNull { it.name.equals("Uncategorised", ignoreCase = true) }
        if (existingUncat != null) return existingUncat.id
        return if (OfflineRuntime.isInitialized) {
            runCatching {
                taxonomy.addCategory(name = "Uncategorised", kind = kind).getOrNull()?.id
            }.getOrNull()
        } else {
            null
        }
    }

    /**
     * Post a detected item as a standard Expense or Income transaction.
     * Raw SMS/notification body stays strictly offline for audit history.
     */
    suspend fun add(item: CapturedItem, accountId: String, category: String?, direction: String, amount: Double, date: String): Result<String> = runCatching {
        RepoCache.invalidateAll()
        val description = item.fields.merchant?.takeIf { it.isNotBlank() } ?: "Payment"
        val isCredit = direction == "credit"
        val catKind = if (isCredit) "income" else "expense"
        val categoryName = category?.takeIf { it.isNotBlank() } ?: item.fields.categoryHint
        val resolvedCategoryId = resolveCategoryIdOrUncategorised(catKind, categoryName)
        val notes = buildList {
            if (resolvedCategoryId == null) {
                categoryName?.takeIf { it.isNotBlank() }?.let { add("AutoCapture category: $it") }
            }
            item.fields.ref?.let { add("Ref: $it") }
        }.joinToString(" · ").ifBlank { null }
        val created = transactions.create(
            TransactionInput(
                description = description,
                amount = amount,
                direction = if (isCredit) "in" else "out",
                date = date,
                accountId = accountId,
                categoryId = resolvedCategoryId,
                notes = notes,
            ),
        ).getOrThrow()
        val userId = userIdProvider()
        val updatedFields = item.fields.copy(
            linkedEntityType = "transaction",
            linkedEntityId = created.id,
            suggestedAccountId = accountId,
            categoryHint = categoryName ?: "Uncategorised",
        )
        source.updateParsed(userId, item.row.id, CapturedParsedUpdate(updatedFields.toJson(), item.row.confidence))
        source.updateStatus(
            userId,
            item.row.id,
            CapturedStatusUpdate(status = "added", linkedTransactionId = created.id, clearRawBody = false),
        )
        val merchant = item.fields.merchant?.trim()?.lowercase().orEmpty()
        val learnedCategory = categoryName?.takeIf { it.isNotBlank() && !it.equals("Uncategorised", ignoreCase = true) }
        if (merchant.isNotBlank() && learnedCategory != null) {
            runCatching {
                source.upsertRule(
                    CaptureRuleRow(
                        userId = userId,
                        merchantKeyword = merchant,
                        category = learnedCategory,
                        accountId = accountId,
                    ),
                )
            }
        }
        learnAccountLink(item, accountId)
        markMergedDuplicatesDismissed(item)
        created.id
    }

    /**
     * Ledger-routed add: posts through the ledger entry path.
     * Debt direction contract:
     * - credit / Borrowed (I Got) -> money in -> ledger direction "out" (You Got)
     * - debit / Lent (I Gave) -> money out -> ledger direction "in" (You Gave)
     */
    suspend fun addLedger(
        item: CapturedItem,
        contactId: String,
        direction: String,
        amount: Double,
        date: String,
        accountId: String? = item.fields.suggestedAccountId,
    ): Result<String> = runCatching {
        RepoCache.invalidateAll()
        val created = ledger.create(
            LedgerInput(
                amount = amount,
                direction = if (direction == "credit") "out" else "in",
                contactId = contactId,
                date = date,
                description = item.fields.merchant?.takeIf { it.isNotBlank() } ?: "Payment",
                currency = item.fields.currency,
                accountId = accountId,
                linkWallet = !accountId.isNullOrBlank(),
            ),
        ).getOrThrow()
        val userId = userIdProvider()
        val updatedFields = item.fields.copy(
            linkedEntityType = "ledger",
            linkedEntityId = created.row.id,
            suggestedContactId = contactId,
            matchedTargetType = "contact",
            matchedTargetId = contactId,
        )
        source.updateParsed(userId, item.row.id, CapturedParsedUpdate(updatedFields.toJson(), item.row.confidence))
        source.updateStatus(
            userId,
            item.row.id,
            CapturedStatusUpdate(status = "added", linkedTransactionId = created.row.id, clearRawBody = false),
        )
        item.fields.merchant?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { merchant ->
            runCatching {
                source.upsertRule(
                    CaptureRuleRow(
                        userId = userId,
                        merchantKeyword = "person:$merchant",
                        category = "contact",
                        accountId = contactId,
                    ),
                )
            }
        }
        learnAccountLink(item, accountId)
        markMergedDuplicatesDismissed(item)
        created.row.id
    }

    /** Unified booking across all 8 ranked "Save as" targets. */
    suspend fun approveLinked(request: CaptureApprovalRequest): Result<String> = runCatching {
        val item = request.item
        val cleanDate = request.date.take(10)
        val savedId = when (request.target) {
            CaptureSaveTarget.EXPENSE -> {
                val accId = request.accountId ?: error("Choose a wallet first")
                val patched = item.copy(fields = item.fields.copy(merchant = request.description))
                add(patched, accId, request.category, "debit", request.amount, cleanDate).getOrThrow()
            }
            CaptureSaveTarget.INCOME -> {
                val accId = request.accountId ?: error("Choose a wallet first")
                val patched = item.copy(fields = item.fields.copy(merchant = request.description))
                add(patched, accId, request.category, "credit", request.amount, cleanDate).getOrThrow()
            }
            CaptureSaveTarget.TRANSFER -> {
                val fromId = request.accountId ?: error("Choose a source wallet")
                val toId = request.toAccountId ?: error("Choose a destination wallet")
                require(fromId != toId) { "Choose two different wallets for a transfer" }
                RepoCache.invalidateAll()
                val pair = transactions.createTransfer(
                    TransferInput(
                        amount = request.amount,
                        fromAccountId = fromId,
                        toAccountId = toId,
                        date = cleanDate,
                        description = request.description,
                        notes = item.fields.ref?.let { "Ref: $it" },
                    ),
                ).getOrThrow()
                val primaryId = pair.first()
                val userId = userIdProvider()
                val updatedFields = item.fields.copy(
                    linkedEntityType = "transfer",
                    linkedEntityId = primaryId,
                    suggestedAccountId = fromId,
                )
                source.updateParsed(userId, item.row.id, CapturedParsedUpdate(updatedFields.toJson(), item.row.confidence))
                source.updateStatus(
                    userId,
                    item.row.id,
                    CapturedStatusUpdate(status = "added", linkedTransactionId = primaryId, clearRawBody = false),
                )
                learnAccountLink(item, fromId)
                primaryId
            }
            CaptureSaveTarget.LENT -> {
                val contactId = request.contactId ?: error("Choose a contact")
                addLedger(item, contactId, "debit", request.amount, cleanDate, request.accountId).getOrThrow()
            }
            CaptureSaveTarget.BORROWED -> {
                val contactId = request.contactId ?: error("Choose a contact")
                addLedger(item, contactId, "credit", request.amount, cleanDate, request.accountId).getOrThrow()
            }
            CaptureSaveTarget.SUBSCRIPTION -> {
                val accId = request.accountId
                val nextRenewal = advanceRenewalDate(cleanDate, request.billingCycle)
                val catId = resolveCategoryIdOrUncategorised("expense", request.category ?: "Subscriptions")
                RepoCache.invalidateAll()
                val createdSub = subscriptions.create(
                    SubscriptionInput(
                        name = request.description,
                        amount = request.amount,
                        currency = item.fields.currency,
                        billingCycle = request.billingCycle,
                        nextRenewalDate = nextRenewal,
                        walletId = accId,
                        categoryId = catId,
                        notes = item.fields.ref?.let { "AutoCapture Ref: $it" },
                    ),
                ).getOrThrow()
                if (accId != null) {
                    runCatching {
                        transactions.create(
                            TransactionInput(
                                description = request.description,
                                amount = request.amount,
                                direction = "out",
                                date = cleanDate,
                                accountId = accId,
                                categoryId = catId,
                                notes = "Subscription: ${createdSub.name}",
                            ),
                        )
                    }
                }
                val userId = userIdProvider()
                val updatedFields = item.fields.copy(
                    linkedEntityType = "subscription",
                    linkedEntityId = createdSub.id,
                    suggestedAccountId = accId,
                )
                source.updateParsed(userId, item.row.id, CapturedParsedUpdate(updatedFields.toJson(), item.row.confidence))
                source.updateStatus(
                    userId,
                    item.row.id,
                    CapturedStatusUpdate(status = "added", linkedTransactionId = createdSub.id, clearRawBody = false),
                )
                learnAccountLink(item, accId)
                createdSub.id
            }
            CaptureSaveTarget.SPLIT, CaptureSaveTarget.GROUP_EXPENSE -> {
                val groupId = request.groupId ?: error("Choose a group")
                val groupList = groups.load().getOrThrow()
                val group = groupList.firstOrNull { it.id == groupId } ?: error("Group not found")
                val userId = userIdProvider()
                val included = group.members
                    .filter { it.status != "removed" }
                    .map { it.userId ?: it.id }
                    .distinct()
                    .ifEmpty { listOf(userId) }
                val payerKey = group.members.firstOrNull { it.userId == userId }?.let { it.userId ?: it.id } ?: userId
                val amtDecimal = BigDecimal.valueOf(request.amount)
                val catId = resolveCategoryIdOrUncategorised("expense", request.category)
                RepoCache.invalidateAll()
                val expenseId = groups.saveExpense(
                    groupId = groupId,
                    title = request.description,
                    amount = amtDecimal,
                    currency = item.fields.currency.ifBlank { group.currency },
                    date = cleanDate,
                    mode = com.ezfinance.app.domain.SplitMode.EQUAL,
                    includedMemberKeys = included,
                    payers = listOf(com.ezfinance.app.domain.PayerContribution(payerKey, amtDecimal)),
                    notes = item.fields.ref?.let { "Ref: $it" },
                    categoryId = catId,
                ).getOrThrow()
                val entityKind = if (request.target == CaptureSaveTarget.SPLIT) "split" else "group"
                val updatedFields = item.fields.copy(
                    linkedEntityType = entityKind,
                    linkedEntityId = expenseId,
                    matchedTargetType = "group",
                    matchedTargetId = groupId,
                )
                source.updateParsed(userId, item.row.id, CapturedParsedUpdate(updatedFields.toJson(), item.row.confidence))
                source.updateStatus(
                    userId,
                    item.row.id,
                    CapturedStatusUpdate(status = "added", linkedTransactionId = expenseId, clearRawBody = false),
                )
                item.fields.merchant?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { merchant ->
                    runCatching {
                        source.upsertRule(
                            CaptureRuleRow(
                                userId = userId,
                                merchantKeyword = "person:$merchant",
                                category = if (request.target == CaptureSaveTarget.SPLIT) "split" else "group",
                                accountId = groupId,
                            ),
                        )
                    }
                }
                expenseId
            }
        }
        markMergedDuplicatesDismissed(item)
        savedId
    }

    /**
     * Split save target: pick friends from contacts, create/reuse a group containing exactly
     * those friends, save an equal split, and remember the merchant → group/friends rule.
     */
    suspend fun approveSplitWithFriends(
        item: CapturedItem,
        friendNames: List<String>,
        friendContactIds: List<String>,
        amount: Double,
        date: String,
        description: String,
        category: String?,
        accountId: String?,
    ): Result<String> = runCatching {
        require(friendNames.isNotEmpty()) { "Choose at least one friend to split with" }
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val cleanDate = date.take(10)
        val wantedNames = friendNames.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val groupList = groups.load().getOrThrow()
        val existing = groupList.firstOrNull { grp ->
            if (grp.archived) return@firstOrNull false
            val others = grp.members
                .filter { m -> m.status != "removed" && m.userId != userId }
                .map { it.displayName.trim().lowercase() }
                .filter { it.isNotBlank() }
                .toSet()
            others.isNotEmpty() && others == wantedNames
        }
        val group = existing ?: run {
            val members = friendContactIds.zip(friendNames).map { (contactId, name) ->
                GroupMemberInput(displayName = name.trim(), localContactId = contactId.takeIf { it.isNotBlank() })
            }
            groups.createGroup(
                name = description.takeIf { it.isNotBlank() } ?: "Split",
                defaultCurrency = item.fields.currency.ifBlank { "INR" },
                members = members,
                creatorName = "You",
                groupType = "Others",
            ).getOrThrow()
        }
        val freshGroup = existing?.let { grp -> groupList.firstOrNull { it.id == grp.id } ?: grp }
            ?: groups.load().getOrThrow().first { it.id == group.id }
        val included = freshGroup.members
            .filter { it.status != "removed" }
            .map { it.userId ?: it.id }
            .distinct()
            .ifEmpty { listOf(userId) }
        val payerKey = freshGroup.members.firstOrNull { it.userId == userId }?.let { it.userId ?: it.id } ?: userId
        val amtDecimal = BigDecimal.valueOf(amount)
        val catId = resolveCategoryIdOrUncategorised("expense", category)
        val expenseId = groups.saveExpense(
            groupId = freshGroup.id,
            title = description.takeIf { it.isNotBlank() } ?: "Payment",
            amount = amtDecimal,
            currency = item.fields.currency.ifBlank { freshGroup.currency },
            date = cleanDate,
            mode = com.ezfinance.app.domain.SplitMode.EQUAL,
            includedMemberKeys = included,
            payers = listOf(com.ezfinance.app.domain.PayerContribution(payerKey, amtDecimal)),
            notes = item.fields.ref?.let { "Ref: $it" },
            categoryId = catId,
        ).getOrThrow()
        val updatedFields = item.fields.copy(
            linkedEntityType = "split",
            linkedEntityId = expenseId,
            matchedTargetType = "group",
            matchedTargetId = freshGroup.id,
            suggestedAccountId = accountId ?: item.fields.suggestedAccountId,
            categoryHint = category ?: item.fields.categoryHint,
        )
        source.updateParsed(userId, item.row.id, CapturedParsedUpdate(updatedFields.toJson(), item.row.confidence))
        source.updateStatus(
            userId,
            item.row.id,
            CapturedStatusUpdate(status = "added", linkedTransactionId = expenseId, clearRawBody = false),
        )
        item.fields.merchant?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { merchant ->
            runCatching {
                source.upsertRule(
                    CaptureRuleRow(
                        userId = userId,
                        merchantKeyword = "person:$merchant",
                        category = "split",
                        accountId = freshGroup.id,
                    ),
                )
            }
        }
        learnAccountLink(item, accountId)
        markMergedDuplicatesDismissed(item)
        expenseId
    }

    /** Persist a bank-key+last4 -> account link so future captures resolve instantly. */
    suspend fun upsertAccountLink(bankKey: String?, last4: String?, accountId: String): Result<Unit> = runCatching {
        val key = accountLinkKey(bankKey, last4) ?: return@runCatching
        RepoCache.invalidateAll()
        source.upsertRule(
            CaptureRuleRow(
                userId = userIdProvider(),
                merchantKeyword = key,
                category = null,
                accountId = accountId,
            ),
        )
    }

    suspend fun listRules(): Result<List<CaptureRuleRow>> = runCatching {
        source.listRules(userIdProvider())
    }

    suspend fun upsertRule(merchantKeyword: String, category: String?, accountId: String?): Result<Unit> = runCatching {
        val cleanKey = merchantKeyword.trim().lowercase()
        require(cleanKey.isNotBlank()) { "Rule keyword is required" }
        RepoCache.invalidateAll()
        source.upsertRule(
            CaptureRuleRow(
                userId = userIdProvider(),
                merchantKeyword = cleanKey,
                category = category?.takeIf { it.isNotBlank() },
                accountId = accountId?.takeIf { it.isNotBlank() },
            ),
        )
    }

    suspend fun deleteRule(id: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        source.deleteRule(userIdProvider(), id)
    }

    private suspend fun learnAccountLink(item: CapturedItem, accountId: String?) {
        val last4 = item.fields.accountLast4 ?: return
        val bankKey = classifySender(item.row.sender, item.row.source, item.row.rawBody.orEmpty()).bankKey ?: return
        val resolvedAccountId = accountId ?: item.fields.suggestedAccountId ?: return
        val key = accountLinkKey(bankKey, last4) ?: return
        runCatching {
            source.upsertRule(
                CaptureRuleRow(
                    userId = userIdProvider(),
                    merchantKeyword = key,
                    category = null,
                    accountId = resolvedAccountId,
                ),
            )
        }
    }

    /** Move a detected item to Ignored and purge its raw message (raw is kept only for saved records). */
    suspend fun dismiss(id: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        source.updateStatus(
            userIdProvider(),
            id,
            CapturedStatusUpdate(status = "dismissed", clearRawBody = true),
        )
    }

    suspend fun dismissItem(item: CapturedItem): Result<Unit> = runCatching {
        dismiss(item.row.id).getOrThrow()
        markMergedDuplicatesDismissed(item).getOrThrow()
    }

    /** Cross-source duplicate rows merged into [item] are marked dismissed when the primary is actioned. */
    suspend fun markMergedDuplicatesDismissed(item: CapturedItem): Result<Unit> = runCatching {
        val mergedIds = item.row.mergedRowIds.filter { it != item.row.id }
        if (mergedIds.isEmpty()) return@runCatching
        val userId = userIdProvider()
        mergedIds.forEach { id ->
            runCatching {
                source.updateStatus(
                    userId,
                    id,
                    CapturedStatusUpdate(status = "dismissed", clearRawBody = true),
                )
            }
        }
    }

    /** Restore an Ignored item back into Detected ("Review again"). */
    suspend fun restoreIgnored(id: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        source.updateStatus(
            userIdProvider(),
            id,
            CapturedStatusUpdate(status = "detected", clearRawBody = false),
        )
    }

    /**
     * Records a balance observation from an SMS (either txn with balanceAfter or balance-only SMS).
     * Only updates if the message maps to a known wallet AND is chronologically newer than existing checkpoint.
     */
    suspend fun recordLatestBalanceObservation(
        sender: String,
        body: String,
        timestampEpochMs: Long,
        balance: Double,
        currency: String,
        accountLast4: String?,
        explicitAccountId: String? = null,
    ): BalanceAlertItem? {
        if (!OfflineRuntime.isInitialized) return null
        val userId = userIdProvider()
        val accountsSnapshot = runCatching { transactions.load().getOrThrow().accounts }.getOrNull() ?: return null
        val rules = runCatching { source.listRules(userId) }.getOrDefault(emptyList())
        val senderClass = classifySender(sender, "sms_live", body)
        val linkAccountId = accountLinkKey(senderClass.bankKey, accountLast4)?.let { key ->
            rules.firstOrNull { it.merchantKeyword == key }?.accountId
        }
        val walletId = explicitAccountId
            ?: linkAccountId
            ?: accountLast4?.let { last4 ->
                accountsSnapshot.firstOrNull { acct ->
                    acct.isActive &&
                        acct.currency.equals(currency, ignoreCase = true) &&
                        Regex("\\d{4,}").find(acct.notes.orEmpty())?.value?.takeLast(4) == last4
                }?.id
            }
            ?: return null

        val checkpoint = WalletBalanceCheckpointRow(
            walletId = walletId,
            userId = userId,
            latestSmsEpochMs = timestampEpochMs,
            smsBalance = balance,
            currency = currency.uppercase().ifBlank { "INR" },
            sender = sender,
            smsSnippet = OtpScrubber.scrub(body).take(120),
            updatedAt = Instant.now().toString(),
        )
        runCatching { OfflineRuntime.engine.upsertWalletBalanceCheckpoint(checkpoint) }
        return computeWalletBalanceAlerts(userId).firstOrNull { it.walletId == walletId }
    }

    /**
     * Scans all detected & added items for balanceAfter observations, keeps ONLY the chronologically
     * latest SMS balance per mapped wallet, persists checkpoints, and returns current drift alerts.
     */
    suspend fun reconcileLatestWalletBalances(): List<BalanceAlertItem> {
        if (!OfflineRuntime.isInitialized) return emptyList()
        val userId = userIdProvider()
        val detected = runCatching { source.listItems(userId, "detected") }.getOrDefault(emptyList())
        val added = runCatching { source.listItems(userId, "added") }.getOrDefault(emptyList())
        val txSnapshot = runCatching { transactions.load().getOrThrow() }.getOrNull() ?: return emptyList()
        val rules = runCatching { source.listRules(userId) }.getOrDefault(emptyList())
        val accountLinks = rules.filter { it.merchantKeyword.startsWith("acct:") && it.accountId != null }
            .associate { it.merchantKeyword to it.accountId!! }

        data class Obs(val walletId: String, val epochMs: Long, val balance: Double, val currency: String, val sender: String, val snippet: String)
        val latestByWallet = mutableMapOf<String, Obs>()

        (detected + added).forEach { row ->
            val f = fieldsFromJson(row.parsed)
            val bal = f.balanceAfter ?: return@forEach
            val epochMs = f.rawMetadata["smsEpochMs"]?.toLongOrNull()
                ?: runCatching { Instant.parse(row.capturedAt).toEpochMilli() }.getOrDefault(0L)
            if (epochMs <= 0L) return@forEach
            val senderClass = classifySender(row.sender, row.source, row.rawBody.orEmpty())
            val walletId = f.suggestedAccountId
                ?: accountLinkKey(senderClass.bankKey, f.accountLast4)?.let { accountLinks[it] }
                ?: f.accountLast4?.let { l4 ->
                    txSnapshot.accounts.firstOrNull { acct ->
                        acct.isActive &&
                            acct.currency.equals(f.currency, ignoreCase = true) &&
                            Regex("\\d{4,}").find(acct.notes.orEmpty())?.value?.takeLast(4) == l4
                    }?.id
                }
                ?: return@forEach
            val prev = latestByWallet[walletId]
            if (prev == null || epochMs > prev.epochMs) {
                latestByWallet[walletId] = Obs(
                    walletId = walletId,
                    epochMs = epochMs,
                    balance = bal,
                    currency = f.currency,
                    sender = row.sender,
                    snippet = OtpScrubber.scrub(row.rawBody.orEmpty()).take(120),
                )
            }
        }
        latestByWallet.values.forEach { obs ->
            runCatching {
                OfflineRuntime.engine.upsertWalletBalanceCheckpoint(
                    WalletBalanceCheckpointRow(
                        walletId = obs.walletId,
                        userId = userId,
                        latestSmsEpochMs = obs.epochMs,
                        smsBalance = obs.balance,
                        currency = obs.currency,
                        sender = obs.sender,
                        smsSnippet = obs.snippet,
                        updatedAt = Instant.now().toString(),
                    ),
                )
            }
        }
        return computeWalletBalanceAlerts(userId)
    }

    suspend fun computeWalletBalanceAlerts(userId: String = userIdProvider()): List<BalanceAlertItem> {
        if (!OfflineRuntime.isInitialized) return emptyList()
        val accountsSnap = runCatching { AccountsRepository(userIdProvider = { userId }).load().getOrThrow() }.getOrNull()
            ?: return emptyList()
        val checkpoints = runCatching { OfflineRuntime.engine.listWalletBalanceCheckpoints(userId) }.getOrDefault(emptyList())
        return checkpoints.mapNotNull { cp ->
            if (cp.dismissedAt != null) return@mapNotNull null
            val wallet = accountsSnap.accounts.firstOrNull { it.id == cp.walletId && it.isActive } ?: return@mapNotNull null
            if (!wallet.currency.equals(cp.currency, ignoreCase = true)) return@mapNotNull null
            val delta = cp.smsBalance - wallet.balance
            if (kotlin.math.abs(delta) < 1.0) return@mapNotNull null
            BalanceAlertItem(
                walletId = wallet.id,
                walletName = wallet.name,
                currency = wallet.currency,
                expectedBalance = wallet.balance,
                smsBalance = cp.smsBalance,
                delta = delta,
                latestSmsEpochMs = cp.latestSmsEpochMs,
                sender = cp.sender,
                smsSnippet = cp.smsSnippet,
            )
        }
    }

    suspend fun dismissBalanceAlert(walletId: String): Result<Unit> = runCatching {
        if (!OfflineRuntime.isInitialized) return@runCatching
        RepoCache.invalidateAll()
        OfflineRuntime.engine.dismissWalletBalanceCheckpoint(userIdProvider(), walletId, Instant.now().toString())
    }

    fun todayFor(timestampEpochMs: Long): String = capturedDate(timestampEpochMs)
}

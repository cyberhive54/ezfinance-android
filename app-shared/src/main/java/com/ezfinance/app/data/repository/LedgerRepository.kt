package com.ezfinance.app.data.repository

import android.content.Context
import android.net.Uri
import com.ezfinance.app.data.local.AttachmentStorageService
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.local.ReminderScheduler
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.ActivityInsert
import com.ezfinance.app.data.model.AttachmentInsert
import com.ezfinance.app.data.model.BillInsert
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.LedgerBillRefRow
import com.ezfinance.app.data.model.LedgerContactRow
import com.ezfinance.app.data.model.LedgerCorrectionProposalRow
import com.ezfinance.app.data.model.LedgerEntryInsert
import com.ezfinance.app.data.model.LedgerEntryUpdate
import com.ezfinance.app.data.model.LedgerPrivateMetaRow
import com.ezfinance.app.data.model.LedgerSoftDeleteUpdate
import com.ezfinance.app.data.model.SharedCommentRow
import com.ezfinance.app.data.model.TransactionInsert
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.TransactionUpdate
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.InterestConfig
import com.ezfinance.app.domain.InterestEngine
import com.ezfinance.app.domain.InterestMode
import com.ezfinance.app.domain.LedgerPerspective
import com.ezfinance.app.ui.common.FilterRange
import com.ezfinance.app.ui.common.matchesDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

private val interestJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

data class LedgerFilter(
    val query: String = "",
    val searchIn: String = "all",
    val type: String = "all",
    val contactId: String? = null,
    val range: FilterRange = FilterRange.None,
    val sort: String = "recent",
)

data class LedgerKpis(
    val owed: Map<String, Double>,
    val owe: Map<String, Double>,
    val net: Map<String, Double>,
    val entries: Int,
    val confirmedOwed: Map<String, Double> = owed,
    val confirmedOwe: Map<String, Double> = owe,
    val disputedCount: Int = 0,
)

data class LedgerItem(
    val row: TransactionRow,
    val contactName: String,
    val running: Double,
    val hasBill: Boolean,
    val viewerDirection: String = row.direction,
    val isDisputed: Boolean = LedgerPerspective.isDisputed(row),
    val accruedInterest: BigDecimal = BigDecimal.ZERO,
    val totalWithInterest: BigDecimal? = null,
    val privateMeta: LedgerPrivateMetaRow? = null,
    val proposals: List<LedgerCorrectionProposalRow> = emptyList(),
)

data class LedgerSnapshot(
    val items: List<LedgerItem>,
    val kpis: LedgerKpis,
    val contacts: List<LedgerContactRow>,
    val accounts: List<AccountRow> = emptyList(),
    val proposals: List<LedgerCorrectionProposalRow> = emptyList(),
    val currentUserId: String = "",
    val fullContacts: List<ContactRow> = emptyList(),
)

data class LedgerInput(
    val amount: Double,
    val direction: String,
    val contactId: String?,
    val date: String,
    val description: String,
    val notes: String? = null,
    /** Null = user's default currency (audit M1: ledger is no longer USD-hardcoded). */
    val currency: String? = null,
    val accountId: String? = null,
    val categoryId: String? = null,
    val linkWallet: Boolean = true,
    val dueDate: String? = null,
    val reminderAt: String? = null,
    val interestConfig: InterestConfig? = null,
    val privateNotes: String? = null,
    val receiptLocalPath: String? = null,
    val receiptMime: String = "image/jpeg",
    val receiptBytes: Long = 0L,
    val isSettlement: Boolean = false,
)

data class AuditPayload(
    val kind: String,
    val summary: String,
    val entityType: String,
    val entityId: String?,
    val metadata: JsonObject,
)

fun labelForDirection(direction: String): String = if (direction == "in") "You Gave" else "You Got"

private fun liveLedger(rows: List<TransactionRow>) =
    rows.filter { it.source == "ledger" && it.deletedAt == null }

/** Canonical engine only; running balance per (contactId, currency) in exact minor units. */
fun runningBalances(rows: List<TransactionRow>, viewerUserId: String? = null): Map<String, Double> {
    val ordered = liveLedger(rows).sortedWith(compareBy<TransactionRow> { it.date }.thenBy { it.createdAt })
    val runningMinor = HashMap<Pair<String?, String>, Long>()
    val result = LinkedHashMap<String, Double>()
    for (row in ordered) {
        val currency = row.currency.uppercase()
        val key = row.contactId to currency
        val minor = row.amountMinor ?: CurrencySpec.toMinorUnits(row.amount, currency)
        val dir = if (viewerUserId != null) LedgerPerspective.viewerDirection(row, viewerUserId) else row.direction
        val signedMinor = if (dir == "in") minor else -minor
        val next = (runningMinor[key] ?: 0L) + signedMinor
        runningMinor[key] = next
        result[row.id] = CurrencySpec.fromMinorUnitsDouble(next, currency)
    }
    return result
}

/** Positive contact balance = "You are owed"; negative = "You owe". Currencies never mix. */
fun ledgerKpis(rows: List<TransactionRow>, viewerUserId: String? = null): LedgerKpis {
    val live = liveLedger(rows)
    val owedMinor = LinkedHashMap<String, Long>()
    val oweMinor = LinkedHashMap<String, Long>()
    val confirmedOwedMinor = LinkedHashMap<String, Long>()
    val confirmedOweMinor = LinkedHashMap<String, Long>()
    var disputedCount = 0

    for (contactId in live.mapNotNull { it.contactId }.distinct()) {
        for ((currency, contactRows) in live.filter { it.contactId == contactId }.groupBy { it.currency.uppercase() }) {
            var recordedNet = 0L
            var confirmedNet = 0L
            for (row in contactRows) {
                val minor = row.amountMinor ?: CurrencySpec.toMinorUnits(row.amount, currency)
                val dir = if (viewerUserId != null) LedgerPerspective.viewerDirection(row, viewerUserId) else row.direction
                val signed = if (dir == "in") minor else -minor
                recordedNet += signed
                if (LedgerPerspective.isDisputed(row)) {
                    disputedCount++
                } else {
                    confirmedNet += signed
                }
            }
            if (recordedNet > 0L) owedMinor[currency] = (owedMinor[currency] ?: 0L) + recordedNet
            else if (recordedNet < 0L) oweMinor[currency] = (oweMinor[currency] ?: 0L) + -recordedNet

            if (confirmedNet > 0L) confirmedOwedMinor[currency] = (confirmedOwedMinor[currency] ?: 0L) + confirmedNet
            else if (confirmedNet < 0L) confirmedOweMinor[currency] = (confirmedOweMinor[currency] ?: 0L) + -confirmedNet
        }
    }
    val owed = owedMinor.mapValues { (cur, m) -> CurrencySpec.fromMinorUnitsDouble(m, cur) }
    val owe = oweMinor.mapValues { (cur, m) -> CurrencySpec.fromMinorUnitsDouble(m, cur) }
    val confirmedOwed = confirmedOwedMinor.mapValues { (cur, m) -> CurrencySpec.fromMinorUnitsDouble(m, cur) }
    val confirmedOwe = confirmedOweMinor.mapValues { (cur, m) -> CurrencySpec.fromMinorUnitsDouble(m, cur) }
    val net = LinkedHashMap<String, Double>()
    (owedMinor.keys + oweMinor.keys).distinct().forEach { currency ->
        val netMinor = (owedMinor[currency] ?: 0L) - (oweMinor[currency] ?: 0L)
        net[currency] = CurrencySpec.fromMinorUnitsDouble(netMinor, currency)
    }
    return LedgerKpis(owed, owe, net, live.size, confirmedOwed, confirmedOwe, disputedCount)
}

/** Unified five presets arrive as a FilterRange; search/sort stay pure and JVM-testable. */
fun filterLedgerEntries(
    rows: List<TransactionRow>,
    contacts: List<LedgerContactRow>,
    filter: LedgerFilter,
    viewerUserId: String? = null,
): List<TransactionRow> {
    val names = contacts.associate { it.id to it.name }
    val needle = filter.query.trim().lowercase()
    val filtered = liveLedger(rows).filter { row ->
        val dir = if (viewerUserId != null) LedgerPerspective.viewerDirection(row, viewerUserId) else row.direction
        val inRange = matchesDate(row.date, filter.range)
        val typeOk = when (filter.type) {
            "all" -> true
            "disputed" -> LedgerPerspective.isDisputed(row)
            else -> filter.type == dir
        }
        val contactOk = filter.contactId.isNullOrBlank() || filter.contactId == row.contactId
        val searchOk = needle.isEmpty() || when (filter.searchIn) {
            "notes" -> row.notes.orEmpty().lowercase().contains(needle)
            "description" -> row.description.lowercase().contains(needle)
            "contacts" -> names[row.contactId].orEmpty().lowercase().contains(needle)
            "amount" -> row.amount.toString().contains(needle)
            else -> listOf(row.description, row.notes.orEmpty(), names[row.contactId].orEmpty())
                .any { it.lowercase().contains(needle) }
        }
        inRange && typeOk && contactOk && searchOk
    }
    return when (filter.sort) {
        "oldest" -> filtered.sortedWith(compareBy<TransactionRow> { it.date }.thenBy { it.createdAt })
        "highest" -> filtered.sortedByDescending { it.amount }
        "least" -> filtered.sortedBy { it.amount }
        "contact" -> filtered.sortedWith(
            compareBy<TransactionRow> { names[it.contactId].orEmpty().lowercase() }.thenByDescending { it.date },
        )
        else -> filtered.sortedWith(
            compareByDescending<TransactionRow> { it.date }.thenByDescending { it.createdAt },
        )
    }
}

/** One row for the whole bulk, entity_id null, ids + reason + timestamp in metadata. */
fun bulkDeleteAudit(ids: List<String>, reason: String, now: String) = AuditPayload(
    kind = "ledger_entries_deleted",
    summary = "${ids.size} ledger ${if (ids.size == 1) "entry" else "entries"} soft-deleted",
    entityType = "ledger",
    entityId = null,
    metadata = JsonObject(
        mapOf(
            "ids" to JsonArray(ids.map { JsonPrimitive(it) }),
            "reason" to JsonPrimitive(reason),
            "deleted_at" to JsonPrimitive(now),
        ),
    ),
)

fun validateLedgerInput(input: LedgerInput): String? = when {
    input.amount <= 0.0 -> "Amount must be greater than zero"
    input.direction !in setOf("in", "out") -> "Choose You Gave or You Got"
    input.date.isBlank() -> "Choose a date"
    else -> null
}

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface LedgerDataSource {
    suspend fun listEntries(userId: String): List<TransactionRow>
    suspend fun listContacts(userId: String): List<LedgerContactRow>
    suspend fun listBillRefs(userId: String): List<LedgerBillRefRow>
    suspend fun listRates(userId: String, currency: String, date: String): List<ExchangeRateRow>
    suspend fun insertEntry(row: LedgerEntryInsert): TransactionRow
    suspend fun updateEntry(userId: String, id: String, row: LedgerEntryUpdate): TransactionRow
    suspend fun softDelete(userId: String, ids: List<String>, row: LedgerSoftDeleteUpdate): Int
    suspend fun restore(userId: String, ids: List<String>) {
        // Local data sources override this; cloud-backed implementations live in the paid build.
    }
    suspend fun insertActivity(row: ActivityInsert): ActivityInsert
}

class LedgerRepository(
    private val source: LedgerDataSource = if (OfflineRuntime.isInitialized) {
        OfflineRuntime.ledgerDataSource()
    } else { com.ezfinance.app.data.local.OfflineRuntime.uninitializedDataSource() },
    private val userIdProvider: () -> String = {
        OfflineRuntime.resolveUserId("Sign in to manage the ledger")
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
    private val defaultCurrencyProvider: () -> String = { "USD" },
) {
    suspend fun load(): Result<LedgerSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "ledger:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<LedgerSnapshot> = runCatching {
        val userId = userIdProvider()
        val rows = source.listEntries(userId)
        val contacts = source.listContacts(userId)
        val names = contacts.associate { it.id to it.name }
        val billIds = source.listBillRefs(userId).mapNotNull { it.ledgerEntryId }.toSet()
        val running = runningBalances(rows, userId)
        val engine = if (OfflineRuntime.isInitialized) OfflineRuntime.engine else null
        val accounts = engine?.listAccounts(userId)?.filter { it.isActive }.orEmpty()
        val privateMetas = engine?.listLedgerPrivateMeta(userId)?.associateBy { it.ledgerEntryId }.orEmpty()
        val proposals = engine?.listCorrectionProposals(userId).orEmpty()
        val proposalsByEntry = proposals.groupBy { it.ledgerEntryId }
        val today = LocalDate.now().toString()

        LedgerSnapshot(
            items = liveLedger(rows).map { row ->
                val cfg = row.interestConfigJson?.let { raw ->
                    runCatching { interestJson.decodeFromString<InterestConfig>(raw) }.getOrNull()
                }
                val calc = if (cfg != null && cfg.mode != InterestMode.NONE) {
                    InterestEngine.calculate(
                        principal = CurrencySpec.quantize(row.amount, row.currency),
                        currency = row.currency,
                        config = cfg.copy(startDate = cfg.startDate.ifBlank { row.date }),
                        asOfDate = today,
                    )
                } else {
                    null
                }
                LedgerItem(
                    row = row,
                    contactName = names[row.contactId] ?: "Unspecified",
                    running = running[row.id] ?: 0.0,
                    hasBill = row.id in billIds,
                    viewerDirection = LedgerPerspective.viewerDirection(row, userId),
                    isDisputed = LedgerPerspective.isDisputed(row),
                    accruedInterest = calc?.accruedInterest ?: BigDecimal.ZERO,
                    totalWithInterest = calc?.totalDue,
                    privateMeta = privateMetas[row.id],
                    proposals = proposalsByEntry[row.id].orEmpty(),
                )
            },
            kpis = ledgerKpis(rows, userId),
            contacts = contacts,
            accounts = accounts,
            proposals = proposals,
            currentUserId = userId,
            fullContacts = engine?.listContacts(userId).orEmpty(),
        )
    }

    suspend fun create(input: LedgerInput, context: Context? = null): Result<LedgerItem> = runCatching {
        RepoCache.invalidateAll()
        validateLedgerInput(input)?.let { error(it) }
        val userId = userIdProvider()
        val currency = (input.currency?.takeIf { it.isNotBlank() } ?: defaultCurrencyProvider()).uppercase()
        val rate = pickRate(source.listRates(userId, currency, input.date), currency)
            ?: error("No exchange rate is available for $currency on ${input.date}")
        val amountMinor = CurrencySpec.toMinorUnits(input.amount, currency)
        val cleanAmount = CurrencySpec.fromMinorUnitsDouble(amountMinor, currency)
        val interestJsonStr = input.interestConfig?.takeIf { it.mode != InterestMode.NONE }?.let {
            interestJson.encodeToString(it.copy(startDate = it.startDate.ifBlank { input.date }))
        }
        val engine = if (OfflineRuntime.isInitialized && source is com.ezfinance.app.data.local.LocalLedgerDataSource) {
            OfflineRuntime.engine
        } else {
            null
        }

        val (creditorId, debtorId, linkId, scope) = if (engine != null && !input.contactId.isNullOrBlank()) {
            resolveP2pLink(engine, userId, input.contactId, input.direction)
        } else {
            P2pResolution(null, null, null, "local")
        }

        val metaJson = if (input.isSettlement) {
            JsonObject(mapOf("settlement" to JsonPrimitive(true)))
        } else {
            JsonObject(emptyMap())
        }

        val insertRow = LedgerEntryInsert(
            userId = userId,
            contactId = input.contactId?.takeIf { it.isNotBlank() },
            direction = input.direction,
            amount = cleanAmount,
            currency = currency,
            fxRateToUsd = rate,
            date = input.date,
            description = input.description.trim(),
            notes = input.notes?.takeIf { it.isNotBlank() },
            accountId = if (input.linkWallet) input.accountId?.takeIf { it.isNotBlank() } else null,
            categoryId = input.categoryId?.takeIf { it.isNotBlank() },
            metadata = metaJson,
            amountMinor = amountMinor,
            creditorUserId = creditorId,
            debtorUserId = debtorId,
            contactLinkId = linkId,
            sharingScope = scope,
            dueDate = input.dueDate?.takeIf { it.isNotBlank() },
            interestConfigJson = interestJsonStr,
        )

        val created = if (engine != null) {
            val walletTx = buildPairedWalletTx(
                userId = userId,
                accountId = if (input.linkWallet) input.accountId?.takeIf { it.isNotBlank() } else null,
                ledgerDirection = input.direction,
                amount = cleanAmount,
                currency = currency,
                rate = rate,
                date = input.date,
                description = input.description.trim().ifBlank { labelForDirection(input.direction) },
                categoryId = input.categoryId,
            )
            val pair = engine.createPairedWalletLedgerEntry(
                ledgerRow = insertRow,
                walletTx = walletTx,
                privateNotes = input.privateNotes?.takeIf { it.isNotBlank() },
                reminderAt = input.reminderAt?.takeIf { it.isNotBlank() },
            )
            OfflineRuntime.refreshStatsAsync()
            pair.first
        } else {
            source.insertEntry(insertRow)
        }

        if (engine != null && !input.receiptLocalPath.isNullOrBlank()) {
            val att = engine.insertAttachment(
                AttachmentInsert(
                    userId = userId,
                    folder = "ledger",
                    publicId = UUID.randomUUID().toString(),
                    url = input.receiptLocalPath,
                    resourceType = "image",
                    mimeType = input.receiptMime,
                    bytes = input.receiptBytes,
                    entityType = "ledger_entry",
                    entityId = created.id,
                    storageProvider = "supabase",
                    visibility = "private",
                ),
            )
            engine.insertBill(
                BillInsert(
                    userId = userId,
                    ledgerEntryId = created.id,
                    contactId = input.contactId?.takeIf { it.isNotBlank() },
                    attachmentId = att.id,
                    billNumber = input.description.trim().takeIf { it.isNotBlank() },
                    billDate = input.date,
                    billAmount = cleanAmount,
                    notes = input.notes?.takeIf { it.isNotBlank() },
                    imageUrl = input.receiptLocalPath,
                ),
            )
        }

        if (context != null && !input.dueDate.isNullOrBlank()) {
            val contactName = source.listContacts(userId).firstOrNull { it.id == input.contactId }?.name ?: "Contact"
            ReminderScheduler.scheduleDueDateReminder(
                context = context,
                entryId = created.id,
                contactName = contactName,
                amount = cleanAmount,
                currency = currency,
                dueDateIso = input.dueDate,
            )
        }

        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "ledger_entry_created",
                summary = "${labelForDirection(input.direction)} ${input.amount}",
                entityId = created.id,
            ),
        )
        LedgerItem(created, "", runningBalances(listOf(created), userId)[created.id] ?: 0.0, !input.receiptLocalPath.isNullOrBlank())
    }

    suspend fun update(id: String, input: LedgerInput): Result<LedgerItem> = runCatching {
        RepoCache.invalidateAll()
        validateLedgerInput(input)?.let { error(it) }
        val userId = userIdProvider()
        val existing = source.listEntries(userId).firstOrNull { it.id == id && it.deletedAt == null }
            ?: error("Ledger entry not found")
        val currency = existing.currency
        val rate = pickRate(source.listRates(userId, currency, input.date), currency)
            ?: error("No exchange rate is available for $currency on ${input.date}")
        val amountMinor = CurrencySpec.toMinorUnits(input.amount, currency)
        val cleanAmount = CurrencySpec.fromMinorUnitsDouble(amountMinor, currency)
        val now = nowProvider()
        val interestJsonStr = input.interestConfig?.takeIf { it.mode != InterestMode.NONE }?.let {
            interestJson.encodeToString(it.copy(startDate = it.startDate.ifBlank { input.date }))
        }

        val engine = if (OfflineRuntime.isInitialized && source is com.ezfinance.app.data.local.LocalLedgerDataSource) {
            OfflineRuntime.engine
        } else {
            null
        }
        val updateRow = LedgerEntryUpdate(
            contactId = input.contactId?.takeIf { it.isNotBlank() },
            direction = input.direction,
            amount = cleanAmount,
            currency = currency,
            fxRateToUsd = rate,
            date = input.date,
            description = input.description.trim(),
            notes = input.notes?.takeIf { it.isNotBlank() },
            accountId = if (input.linkWallet) input.accountId?.takeIf { it.isNotBlank() } else null,
            categoryId = input.categoryId?.takeIf { it.isNotBlank() },
            updatedAt = now,
            amountMinor = amountMinor,
            dueDate = input.dueDate?.takeIf { it.isNotBlank() },
            interestConfigJson = interestJsonStr,
        )

        val updated = if (engine != null) {
            val accId = if (input.linkWallet) input.accountId?.takeIf { it.isNotBlank() } else null
            val existingPairId = engine.listLedgerPrivateMeta(userId)
                .firstOrNull { it.ledgerEntryId == id }?.transferPairId ?: existing.transferPairId
            val walletDir = if (input.direction == "in") "out" else "in"
            val walletUpdate = if (accId != null && existingPairId != null) {
                TransactionUpdate(
                    amount = cleanAmount,
                    direction = walletDir,
                    accountId = accId,
                    categoryId = input.categoryId,
                    currency = currency,
                    fxRateToUsd = rate,
                    date = input.date,
                    description = "Ledger: ${input.description.trim()}",
                    notes = input.notes,
                )
            } else {
                null
            }
            val walletInsert = if (accId != null && existingPairId == null) {
                buildPairedWalletTx(
                    userId = userId,
                    accountId = accId,
                    ledgerDirection = input.direction,
                    amount = cleanAmount,
                    currency = currency,
                    rate = rate,
                    date = input.date,
                    description = input.description.trim(),
                    categoryId = input.categoryId,
                )
            } else {
                null
            }
            engine.updatePairedWalletLedgerEntry(
                userId = userId,
                id = id,
                ledgerUpdate = updateRow,
                walletTxUpdate = walletUpdate,
                walletTxInsertIfNew = walletInsert,
                unlinkWallet = accId == null && existingPairId != null,
                privateNotes = input.privateNotes?.takeIf { it.isNotBlank() },
                reminderAt = input.reminderAt?.takeIf { it.isNotBlank() },
            )
        } else {
            source.updateEntry(userId, id, updateRow)
        }

        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "ledger_entry_updated",
                summary = "Updated a ledger entry",
                entityId = id,
            ),
        )
        LedgerItem(updated, "", runningBalances(listOf(updated), userId)[updated.id] ?: 0.0, false)
    }

    suspend fun restore(ids: List<String>, includePairedWallet: Boolean = true): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        if (ids.isEmpty()) return@runCatching
        val userId = userIdProvider()
        if (OfflineRuntime.isInitialized && source is com.ezfinance.app.data.local.LocalLedgerDataSource) {
            OfflineRuntime.engine.restorePairedLedgerEntries(userId, ids, includePairedWallet)
            OfflineRuntime.refreshStatsAsync()
        } else {
            source.restore(userId, ids)
        }
        Unit
    }

    suspend fun softDelete(ids: List<String>, reason: String, includePairedWallet: Boolean = true): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        if (ids.isEmpty()) return@runCatching
        val userId = userIdProvider()
        val now = nowProvider()
        if (OfflineRuntime.isInitialized && source is com.ezfinance.app.data.local.LocalLedgerDataSource) {
            OfflineRuntime.engine.softDeletePairedLedgerEntries(userId, ids, now, now, includePairedWallet)
            OfflineRuntime.refreshStatsAsync()
        } else {
            source.softDelete(userId, ids, LedgerSoftDeleteUpdate(now, now))
        }
        val audit = bulkDeleteAudit(ids, reason, now)
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = audit.kind,
                summary = audit.summary,
                entityType = audit.entityType,
                entityId = audit.entityId,
                metadata = audit.metadata,
            ),
        )
    }

    suspend fun saveReceiptFromUri(context: Context, uri: Uri): Result<Triple<String, String, Long>> = runCatching {
        val saved = AttachmentStorageService.saveLocalPickerUri(context, uri, prefix = "iou_rcpt").getOrThrow()
        Triple(saved.localPath, saved.mimeType, saved.bytes)
    }

    suspend fun submitProposal(
        entry: TransactionRow,
        proposedAmount: Double?,
        proposedDescription: String?,
        reason: String,
    ): Result<LedgerCorrectionProposalRow> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val proposal = LedgerCorrectionProposalRow(
            id = UUID.randomUUID().toString(),
            ledgerEntryId = entry.id,
            proposerUserId = userId,
            baseVersion = entry.version,
            proposedAmountMinor = proposedAmount?.let { CurrencySpec.toMinorUnits(it, entry.currency) },
            proposedCurrency = entry.currency,
            proposedDate = entry.date,
            proposedDescription = proposedDescription?.trim()?.takeIf { it.isNotBlank() },
            reason = reason.trim().ifBlank { "Requested correction" },
            status = "pending",
            createdAt = nowProvider(),
        )
        OfflineRuntime.engine.submitCorrectionProposal(proposal)
    }

    suspend fun respondProposal(proposalId: String, accept: Boolean): Result<LedgerCorrectionProposalRow> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        RepoCache.invalidateAll()
        OfflineRuntime.engine.respondCorrectionProposal(userIdProvider(), proposalId, accept, nowProvider())
    }

    suspend fun flagDispute(entryId: String, reason: String): Result<TransactionRow> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        RepoCache.invalidateAll()
        OfflineRuntime.engine.setLedgerDisputeStatus(userIdProvider(), entryId, "disputed", reason.ifBlank { "Disputed" }, nowProvider())
    }

    suspend fun resolveDispute(entryId: String): Result<TransactionRow> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        RepoCache.invalidateAll()
        OfflineRuntime.engine.setLedgerDisputeStatus(userIdProvider(), entryId, "resolved", null, nowProvider())
    }

    suspend fun listComments(entryId: String): List<SharedCommentRow> =
        if (OfflineRuntime.isInitialized) OfflineRuntime.engine.listSharedComments("ledger_entry", entryId) else emptyList()

    suspend fun addComment(entryId: String, body: String): Result<SharedCommentRow> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        require(body.isNotBlank()) { "Comment cannot be empty" }
        val userId = userIdProvider()
        OfflineRuntime.engine.insertSharedComment(
            SharedCommentRow(
                id = UUID.randomUUID().toString(),
                entityType = "ledger_entry",
                entityId = entryId,
                authorUserId = userId,
                authorName = "You",
                kind = "comment",
                body = body.trim(),
                createdAt = nowProvider(),
            ),
        )
    }

    private data class P2pResolution(
        val creditorUserId: String?,
        val debtorUserId: String?,
        val linkId: String?,
        val scope: String,
    )

    private suspend fun resolveP2pLink(
        engine: com.ezfinance.app.data.local.LocalFinanceEngine,
        userId: String,
        contactId: String,
        direction: String,
    ): P2pResolution {
        val map = engine.listContactLinkMaps(userId).firstOrNull { it.localContactId == contactId }
            ?: return P2pResolution(null, null, null, "local")
        val link = engine.listContactLinks(userId).firstOrNull { it.id == map.contactLinkId }
            ?: return P2pResolution(null, null, null, "local")
        if (link.status != "accepted") return P2pResolution(null, null, null, "local")
        val peerUserId = (if (link.requesterUserId == userId) link.targetUserId else link.requesterUserId)
            ?: return P2pResolution(null, null, null, "local")
        val creditor = if (direction == "in") userId else peerUserId
        val debtor = if (direction == "in") peerUserId else userId
        return P2pResolution(creditor, debtor, link.id, "shared")
    }

    private fun buildPairedWalletTx(
        userId: String,
        accountId: String?,
        ledgerDirection: String,
        amount: Double,
        currency: String,
        rate: Double,
        date: String,
        description: String,
        categoryId: String?,
    ): TransactionInsert? {
        if (accountId.isNullOrBlank()) return null
        val walletDir = if (ledgerDirection == "in") "out" else "in"
        return TransactionInsert(
            userId = userId,
            amount = amount,
            direction = walletDir,
            source = "personal",
            accountId = accountId,
            categoryId = categoryId,
            currency = currency,
            fxRateToUsd = rate,
            date = date,
            description = "Loan transfer · $description",
            metadata = JsonObject(
                mapOf(
                    "transfer" to JsonPrimitive(true),
                    "loan_transfer" to JsonPrimitive(true),
                ),
            ),
        )
    }
}

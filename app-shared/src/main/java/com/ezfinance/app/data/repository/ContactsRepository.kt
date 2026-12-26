package com.ezfinance.app.data.repository

import android.content.Context
import android.net.Uri
import com.ezfinance.app.data.local.AttachmentStorageService
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.data.model.ActivityInsert
import com.ezfinance.app.data.model.AttachmentInsert
import com.ezfinance.app.data.model.ContactInput
import com.ezfinance.app.data.model.ContactInsert
import com.ezfinance.app.data.model.ContactInvitationRow
import com.ezfinance.app.data.model.ContactLinkLocalMapRow
import com.ezfinance.app.data.model.ContactLinkRow
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.ContactUpdate
import com.ezfinance.app.data.model.LedgerSharingConsentRow
import com.ezfinance.app.data.model.SignerRequest
import com.ezfinance.app.data.model.SignerResponse
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.toLedgerEntry
import com.ezfinance.app.domain.BalanceEngine
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.LedgerPerspective
import com.ezfinance.app.domain.Settlement
import com.ezfinance.app.domain.SplitExpense
import com.ezfinance.app.domain.SplitShare
import com.ezfinance.app.domain.roundMoney
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.InputStream
import java.net.URL
import java.security.SecureRandom
import java.time.Instant
import java.util.UUID
import kotlin.math.floor

data class ScoredContact(val contact: ContactRow, val score: Int)
data class ContactActivity(val count: Int, val lastDate: String, val lastAmount: Double?)

/**
 * Per-currency 3-row breakdown for Contact Detail:
 * - Row 1: Direct IOUs (Recorded & Confirmed, separating disputed entries)
 * - Row 2: Split Groups net with this contact (mapped via group_member_local_map)
 * - Row 3: Combined Net (confirmed IOUs + group net)
 */
data class ContactCurrencyBreakdown(
    val currency: String,
    val directRecordedMinor: Long,
    val directConfirmedMinor: Long,
    val groupNetMinor: Long,
    val combinedMinor: Long,
    val disputedCount: Int = 0,
) {
    val directRecorded: Double get() = CurrencySpec.fromMinorUnitsDouble(directRecordedMinor, currency)
    val directConfirmed: Double get() = CurrencySpec.fromMinorUnitsDouble(directConfirmedMinor, currency)
    val groupNet: Double get() = CurrencySpec.fromMinorUnitsDouble(groupNetMinor, currency)
    val combined: Double get() = CurrencySpec.fromMinorUnitsDouble(combinedMinor, currency)
}

data class ContactLinkDetails(
    val link: ContactLinkRow,
    val invitation: ContactInvitationRow? = null,
    val consents: List<LedgerSharingConsentRow> = emptyList(),
)

data class ContactSummary(
    val contact: ContactRow,
    val balance: Double,
    val activity: ContactActivity,
    val currency: String = "",
    val breakdownByCurrency: Map<String, ContactCurrencyBreakdown> = emptyMap(),
    val linkDetails: ContactLinkDetails? = null,
)

data class ContactsSnapshot(
    val contacts: List<ContactSummary>,
    val incomingLinks: List<ContactLinkDetails> = emptyList(),
)

private fun normalized(value: String?): String = value?.trim()?.lowercase().orEmpty()

/** Web parity: name weight 1000, phone/email 400; a prefix always outranks a substring. */
fun scoreContact(name: String?, phone: String?, email: String?, query: String): Int {
    val needle = normalized(query)
    if (needle.isBlank()) return 0
    var best = 0
    listOf(name to 1000, phone to 400, email to 400).forEach { (value, weight) ->
        val text = normalized(value)
        if (text.isEmpty()) return@forEach
        if (text.startsWith(needle)) {
            best = maxOf(best, weight + (100 - minOf(text.length, 99)))
        } else {
            val index = text.indexOf(needle)
            if (index >= 0) best = maxOf(best, floor(weight / 2.0).toInt() - index)
        }
    }
    return best
}

fun smartSearchContacts(contacts: List<ContactRow>, query: String): List<ScoredContact> {
    if (query.isBlank()) return contacts.map { ScoredContact(it, 0) }
    return contacts.map { scoreContact(it.name, it.phone, it.email, query) to it }
        .filter { (score, _) -> score > 0 }
        .sortedWith(compareByDescending<Pair<Int, ContactRow>> { it.first }.thenBy { it.second.name })
        .map { (score, contact) -> ScoredContact(contact, score) }
}

/**
 * Canonical engine only; zero balances are kept so "settled up" can be derived.
 */
fun contactBalances(contacts: List<ContactRow>, entries: List<TransactionRow>): Map<String, Double> {
    val domain = entries.filter { it.deletedAt == null }.map { it.toLedgerEntry() }
    return contacts.associate { contact ->
        val rows = domain.filter { it.contactId == contact.id }
        val latestCurrency = rows.maxByOrNull { it.date }?.currency
            ?: return@associate contact.id to 0.0
        val subset = rows.filter { it.currency == latestCurrency }
        contact.id to roundMoney(BalanceEngine.computeContactBalance(subset, contact.id))
    }
}

fun activityFor(entries: List<TransactionRow>): ContactActivity {
    var count = 0
    var lastDate = ""
    var lastAmount: Double? = null
    for (entry in entries) {
        if (entry.deletedAt != null) continue
        count++
        if (entry.date > lastDate) {
            lastDate = entry.date
            lastAmount = entry.amount
        }
    }
    return ContactActivity(count, lastDate, lastAmount)
}

/** Nine sorts; missing "recent" dates go last, other ties break by name ascending. */
fun sortContacts(
    contacts: List<ContactRow>,
    sort: String,
    balances: Map<String, Double>,
    lastDates: Map<String, String>,
): List<ContactRow> {
    val byName = compareBy<ContactRow> { it.name }
    return when (sort) {
        "name-asc" -> contacts.sortedWith(byName)
        "name-desc" -> contacts.sortedWith(byName.reversed())
        "added-desc" -> contacts.sortedWith(compareByDescending<ContactRow> { it.createdAt }.then(byName))
        "added-asc" -> contacts.sortedWith(compareBy<ContactRow> { it.createdAt }.then(byName))
        "balance-desc" -> contacts.sortedWith(compareByDescending<ContactRow> { balances[it.id] ?: 0.0 }.then(byName))
        "balance-asc" -> contacts.sortedWith(compareBy<ContactRow> { balances[it.id] ?: 0.0 }.then(byName))
        "recent-desc", "recent-asc" -> {
            val newestFirst = sort == "recent-desc"
            contacts.sortedWith { a, b ->
                val left = lastDates[a.id].orEmpty()
                val right = lastDates[b.id].orEmpty()
                when {
                    left.isEmpty() && right.isEmpty() -> byName.compare(a, b)
                    left.isEmpty() -> 1
                    right.isEmpty() -> -1
                    else -> {
                        val comparison = left.compareTo(right)
                        (if (newestFirst) -comparison else comparison).let { if (it != 0) it else byName.compare(a, b) }
                    }
                }
            }
        }
        else -> contacts
    }
}

fun validSignerUrl(url: String): Boolean {
    if (!url.startsWith("https://", ignoreCase = true)) return false
    return runCatching {
        val parsed = URL(url)
        parsed.host.isNotBlank() && parsed.userInfo == null && (parsed.port == -1 || parsed.port == 443)
    }.getOrDefault(false)
}

/** Uploads and viewers only accept Cloudinary's HTTPS hosts. */
fun validCloudinaryUrl(url: String): Boolean {
    if (!validSignerUrl(url)) return false
    val host = URL(url).host.lowercase()
    return host == "res.cloudinary.com" || host.endsWith(".cloudinary.com")
}

private const val MAX_RESPONSE_BYTES = 256 * 1024

fun readBounded(stream: InputStream?, limit: Int = MAX_RESPONSE_BYTES): String {
    if (stream == null) return ""
    val buffer = ByteArray(8 * 1024)
    val out = java.io.ByteArrayOutputStream()
    var total = 0
    while (true) {
        val read = stream.read(buffer)
        if (read < 0) break
        total += read
        if (total > limit) error("Response exceeded the safe size limit")
        out.write(buffer, 0, read)
    }
    return out.toString(Charsets.UTF_8.name())
}

internal fun safeMultipartValue(value: String, boundary: String): String {
    require(!value.contains('\r') && !value.contains('\n') && !value.contains(boundary)) {
        "Unsafe value in signed upload response"
    }
    return value
}

private val ALLOWED_MIMES = setOf("image/jpeg", "image/png", "image/webp")

fun signerRequest(module: String, mime: String, size: Int): SignerRequest {
    require(mime in ALLOWED_MIMES) { "Only JPEG, PNG and WebP images are supported" }
    val limit = if (module == "ledger-contacts" || module == "profile") 3 * 1024 * 1024 else 6 * 1024 * 1024
    require(size in 1..limit) { "Image must be between 1 byte and ${limit / (1024 * 1024)} MB" }
    return SignerRequest(module, mime, size)
}

private val signerJson = Json { ignoreUnknownKeys = true }

interface SignerBridge {
    suspend fun sign(request: SignerRequest): Result<SignerResponse>
}

/** Offline OSS build: signed remote attachment uploads are a paid/online feature. */
class HttpSignerBridge(
    @Suppress("UNUSED_PARAMETER") baseUrl: String,
    @Suppress("UNUSED_PARAMETER") allowedHosts: List<String> = emptyList(),
) : SignerBridge {
    override suspend fun sign(request: SignerRequest): Result<SignerResponse> =
        Result.failure(IllegalStateException("Online attachment upload is not available in EZfinance Open."))
}

interface ContactsDataSource {
    suspend fun listContacts(userId: String): List<ContactRow>
    suspend fun listEntries(userId: String): List<TransactionRow>
    suspend fun listActivities(userId: String): List<ActivityInsert>
    suspend fun insertContact(row: ContactInsert): ContactRow
    suspend fun updateContact(userId: String, id: String, row: ContactUpdate): ContactRow
    suspend fun insertActivity(row: ActivityInsert): ActivityInsert
}

private val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray()
private val CODE_RNG = SecureRandom()

fun generateInviteCode(length: Int = 8): String =
    CharArray(length) { CODE_ALPHABET[CODE_RNG.nextInt(CODE_ALPHABET.size)] }.concatToString()

/**
 * ContactsRepository with 5 categories, UPI/Pay IDs, offline-first PickVisualMedia photo storage,
 * P2P Link & Invite Consent workflows, and 3-row per-currency breakdown (Direct IOUs + Split Groups).
 */
class ContactsRepository(
    private val source: ContactsDataSource = if (OfflineRuntime.isInitialized) {
        OfflineRuntime.contactsDataSource()
    } else { com.ezfinance.app.data.local.OfflineRuntime.uninitializedDataSource() },
    private val signer: SignerBridge? = PlatformRuntime.backendOrNull()?.cloud?.signerBridge(),
    private val userIdProvider: () -> String = {
        OfflineRuntime.resolveUserId("Sign in to manage contacts")
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
) {
    suspend fun load(): Result<ContactsSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "contacts:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<ContactsSnapshot> = runCatching {
        val userId = userIdProvider()
        val entries = source.listEntries(userId)
        val deletedIds = source.listActivities(userId)
            .filter { it.kind == "contact_deleted" }
            .mapNotNull { it.entityId }
            .toSet()
        val contacts = source.listContacts(userId).filterNot { it.id in deletedIds }
        val balances = contactBalances(contacts, entries)

        val engine = if (OfflineRuntime.isInitialized) OfflineRuntime.engine else null
        val links = engine?.listContactLinks(userId).orEmpty()
        val linkMaps = engine?.listContactLinkMaps(userId).orEmpty()
        val invites = engine?.listContactInvitations(userId).orEmpty()
        val consentsByLink = links.associate { link ->
            link.id to (engine?.listSharingConsents(link.id).orEmpty())
        }
        val groupBalancesByContact = if (engine != null) computeGroupBalancesByContact(userId) else emptyMap()

        val mapByContactId = linkMaps.associateBy { it.localContactId }
        val linksById = links.associateBy { it.id }
        val invitesByLink = invites.associateBy { it.contactLinkId }

        val mappedLinkIds = linkMaps.map { it.contactLinkId }.toSet()
        val incomingLinks = links.filter {
            it.status == "pending" && it.id !in mappedLinkIds && it.requesterUserId != userId
        }.map { link ->
            ContactLinkDetails(link, invitesByLink[link.id], consentsByLink[link.id].orEmpty())
        }

        ContactsSnapshot(
            contacts = contacts.map { contact ->
                val rows = entries.filter { it.contactId == contact.id }
                val directPerCur = LedgerPerspective.computeContactCurrencyBalances(rows, userId)
                val groupPerCur = groupBalancesByContact[contact.id].orEmpty()
                val allCurrencies = (directPerCur.keys + groupPerCur.keys).distinct()
                val breakdown = allCurrencies.associateWith { cur ->
                    val d = directPerCur[cur]
                    val gMinor = groupPerCur[cur] ?: 0L
                    val confirmed = d?.confirmedMinor ?: 0L
                    ContactCurrencyBreakdown(
                        currency = cur,
                        directRecordedMinor = d?.recordedMinor ?: 0L,
                        directConfirmedMinor = confirmed,
                        groupNetMinor = gMinor,
                        combinedMinor = confirmed + gMinor,
                        disputedCount = d?.disputedCount ?: 0,
                    )
                }
                val linkId = mapByContactId[contact.id]?.contactLinkId
                val link = linkId?.let { linksById[it] }
                val linkDetails = link?.let {
                    ContactLinkDetails(it, invitesByLink[it.id], consentsByLink[it.id].orEmpty())
                }

                ContactSummary(
                    contact = contact,
                    balance = balances[contact.id] ?: 0.0,
                    activity = activityFor(rows),
                    currency = rows.maxByOrNull { it.date }?.currency ?: allCurrencies.firstOrNull().orEmpty(),
                    breakdownByCurrency = breakdown,
                    linkDetails = linkDetails,
                )
            },
            incomingLinks = incomingLinks,
        )
    }

    private suspend fun computeGroupBalancesByContact(userId: String): Map<String, Map<String, Long>> {
        val engine = if (OfflineRuntime.isInitialized) OfflineRuntime.engine else return emptyMap()
        val memberMaps = engine.listGroupMemberMaps(userId)
        if (memberMaps.isEmpty()) return emptyMap()
        val groups = engine.listGroups(userId).filter { it.deletedAt == null }
        if (groups.isEmpty()) return emptyMap()
        val groupIds = groups.map { it.id }
        val members = engine.listGroupMembers(groupIds)
        val expenses = engine.listSplitExpenses(groupIds).filter { it.deletedAt == null }
        val shares = engine.listSplitShares(groupIds)
        val settlements = engine.listSettlements(groupIds).filter { it.deletedAt == null }

        val result = HashMap<String, MutableMap<String, Long>>()
        for (group in groups) {
            val memberKeyByMemberId = members
                .filter { it.groupId == group.id }
                .associate { it.id to (it.userId ?: it.id) }
            val gExp = expenses.filter { it.groupId == group.id }.map {
                SplitExpense(it.id, it.payerUserId, it.amount, it.currency, it.splitRule, it.date, it.deletedAt)
            }
            val gSh = shares.filter { it.groupId == group.id }.map {
                val resolvedKey = it.userId ?: it.groupMemberId?.let(memberKeyByMemberId::get) ?: it.groupMemberId
                SplitShare(it.id, it.splitExpenseId, resolvedKey, it.contactId, it.shareAmount, it.paidAmount, it.currency)
            }
            val gSt = settlements.filter { it.groupId == group.id }.map {
                val resolvedFrom = it.fromMemberId?.let(memberKeyByMemberId::get) ?: it.fromUserId
                val resolvedTo = it.toMemberId?.let(memberKeyByMemberId::get) ?: it.toUserId
                Settlement(it.id, resolvedFrom, resolvedTo, it.amount, it.currency)
            }
            val currencies = (gExp.map { it.currency } + gSh.map { it.currency } + gSt.map { it.currency } + group.defaultCurrency).distinct()
            val groupMemberIds = memberKeyByMemberId.keys
            for (map in memberMaps) {
                if (map.groupMemberId !in groupMemberIds) continue
                val keyId = memberKeyByMemberId[map.groupMemberId] ?: continue
                val perCur = result.getOrPut(map.localContactId) { HashMap() }
                for (cur in currencies) {
                    val net = BalanceEngine.computeSplitNet(gExp, gSh, gSt, keyId, cur)
                    val minor = CurrencySpec.toMinorUnits(net, cur)
                    // From viewer's perspective relative to that contact: if contact's group net is negative,
                    // they owe the group (positive toward viewer's receivables in pairwise settlement),
                    // or use signed balance difference cleanly; negate member's net when computing pairwise debt.
                    if (minor != 0L) perCur[cur] = (perCur[cur] ?: 0L) + (-minor)
                }
            }
        }
        return result
    }

    suspend fun create(input: ContactInput): Result<ContactSummary> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val created = source.insertContact(input.toInsert(userId))
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "contact_created",
                summary = "Added contact ${input.name.trim()}",
                entityId = created.id,
            ),
        )
        ContactSummary(created, 0.0, ContactActivity(0, "", null))
    }

    suspend fun update(id: String, input: ContactInput): Result<ContactSummary> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val updated = source.updateContact(
            userId,
            id,
            ContactUpdate(
                name = input.name.trim(),
                type = input.type,
                phone = input.phone?.takeIf { it.isNotBlank() },
                email = input.email?.takeIf { it.isNotBlank() },
                address = input.address?.takeIf { it.isNotBlank() },
                notes = input.notes?.takeIf { it.isNotBlank() },
                photoUrl = input.photoUrl?.takeIf { it.isNotBlank() },
                updatedAt = nowProvider(),
                upiId = input.upiId?.takeIf { it.isNotBlank() },
            ),
        )
        source.insertActivity(
            ActivityInsert(userId = userId, kind = "contact_updated", summary = "Updated a contact", entityId = id),
        )
        val entries = source.listEntries(userId).filter { it.contactId == id }
        ContactSummary(updated, contactBalances(listOf(updated), entries)[id] ?: 0.0, activityFor(entries))
    }

    /** One audit row, no hard delete; linked entries keep their amounts and dates. */
    suspend fun softDelete(id: String, reason: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val linked = source.listEntries(userId).filter { it.contactId == id }
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "contact_deleted",
                summary = "Deleted a contact",
                entityId = id,
                metadata = JsonObject(
                    mapOf(
                        "reason" to JsonPrimitive(reason),
                        "deleted_at" to JsonPrimitive(nowProvider()),
                        "linked_entries" to JsonPrimitive(linked.size),
                    ),
                ),
            ),
        )
    }

    /**
     * Offline-safe PickVisualMedia contact avatar persistence: saves image bytes under private app files
     * and creates an attachment row queued for Supabase private Storage upload when cloud sync runs.
     */
    suspend fun saveLocalPhoto(context: Context, uri: Uri, contactId: String? = null): Result<String> = runCatching {
        val saved = AttachmentStorageService.saveLocalPickerUri(context, uri, prefix = "contact").getOrThrow()
        if (OfflineRuntime.isInitialized) {
            val uid = userIdProvider()
            OfflineRuntime.engine.insertAttachment(
                AttachmentInsert(
                    userId = uid,
                    folder = "contacts",
                    publicId = UUID.randomUUID().toString(),
                    url = saved.localPath,
                    resourceType = "image",
                    mimeType = saved.mimeType,
                    bytes = saved.bytes,
                    entityType = "contact",
                    entityId = contactId ?: "",
                    storageProvider = "supabase",
                    visibility = "private",
                ),
            )
        }
        saved.localPath
    }

    /** Create a Contact Link & private Invitation (email/invite code/QR) without exposing email on ContactLinkRow. */
    suspend fun sendLinkInvite(
        contactId: String,
        invitedEmail: String? = null,
        customCode: String? = null,
    ): Result<ContactInvitationRow> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val now = nowProvider()
        val linkId = UUID.randomUUID().toString()
        val code = customCode?.trim()?.uppercase()?.takeIf { it.length >= 4 } ?: generateInviteCode()
        val link = ContactLinkRow(
            id = linkId,
            requesterUserId = userId,
            targetUserId = null,
            status = "pending",
            createdAt = now,
            updatedAt = now,
        )
        val localMap = ContactLinkLocalMapRow(
            contactLinkId = linkId,
            ownerUserId = userId,
            localContactId = contactId,
            updatedAt = now,
        )
        val invitation = ContactInvitationRow(
            id = UUID.randomUUID().toString(),
            contactLinkId = linkId,
            requesterUserId = userId,
            invitedEmail = invitedEmail?.trim()?.takeIf { it.isNotBlank() },
            inviteCode = code,
            status = "pending",
            expiresAt = Instant.now().plusSeconds(14L * 24 * 3600).toString(),
            createdAt = now,
        )
        OfflineRuntime.engine.createContactLinkAndInvite(link, localMap, invitation)
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "contact_link_invited",
                summary = "Created friend link invite $code",
                entityType = "contact_link",
                entityId = linkId,
            ),
        )
        invitation
    }

    /**
     * Accept a friend link by linkId or invite code, defaulting to `future_only` consent.
     * Optionally elevates specific historical entry IDs under an immutable [LedgerSharingConsentRow].
     */
    suspend fun acceptInvite(
        codeOrLinkId: String,
        localContactId: String,
        consentScope: String = "future_only",
        selectedHistoricalEntryIds: List<String> = emptyList(),
    ): Result<Unit> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        RepoCache.invalidateAll()
        val engine = OfflineRuntime.engine
        val userId = userIdProvider()
        val now = nowProvider()
        val needle = codeOrLinkId.trim()
        val inv = engine.listContactInvitations(userId)
            .firstOrNull { it.inviteCode.equals(needle, ignoreCase = true) || it.contactLinkId == needle }
            ?: engine.findPendingContactInvitationByCode(needle)
        val linkId = inv?.contactLinkId ?: needle
        val scopeValue = if (selectedHistoricalEntryIds.isNotEmpty() && consentScope == "future_only") {
            "selected_historical"
        } else {
            consentScope
        }
        val consent = LedgerSharingConsentRow(
            id = UUID.randomUUID().toString(),
            contactLinkId = linkId,
            consentedByUserId = userId,
            scope = scopeValue,
            selectedEntryIds = selectedHistoricalEntryIds,
            policyVersion = 1,
            bothConsented = false,
            consentedAt = now,
        )
        val inviteCodeArg = if (inv != null) {
            inv.inviteCode
        } else if (runCatching { UUID.fromString(needle) }.isFailure) {
            needle
        } else {
            null
        }
        engine.acceptContactLink(linkId, userId, localContactId, consent, now, inviteCode = inviteCodeArg)
        if (selectedHistoricalEntryIds.isNotEmpty()) {
            val link = engine.listContactLinks(userId).firstOrNull { it.id == linkId }
            val peerUserId = if (link?.requesterUserId == userId) link.targetUserId else link?.requesterUserId
            if (!peerUserId.isNullOrBlank()) {
                val entries = engine.listLedgerEntries(userId, "ledger").filter { it.id in selectedHistoricalEntryIds }
                val creditorIds = entries.filter { it.direction == "in" }.map { it.id }.toSet()
                engine.recordSharingConsent(consent, selectedHistoricalEntryIds, peerUserId, creditorIds)
            }
        }
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "contact_link_accepted",
                summary = "Accepted friend link (${scopeValue.replace('_', ' ')})",
                entityType = "contact_link",
                entityId = linkId,
            ),
        )
        Unit
    }

    suspend fun declineLink(linkId: String, localContactId: String? = null): Result<Unit> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        OfflineRuntime.engine.updateContactLinkStatus(linkId, "declined", localContactId, userId, nowProvider())
    }

    /** Transition an accepted link to `unlinked_settling` so old shared debts remain visible/settleable without syncing new ones. */
    suspend fun unlinkSettling(linkId: String, localContactId: String? = null): Result<Unit> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        OfflineRuntime.engine.updateContactLinkStatus(linkId, "unlinked_settling", localContactId, userId, nowProvider())
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "contact_link_unlinked",
                summary = "Unlinked friend sync (existing shared balances retained for settlement)",
                entityType = "contact_link",
                entityId = linkId,
            ),
        )
    }

    suspend fun shareHistoricalEntries(
        linkId: String,
        localContactId: String,
        entryIds: List<String>,
    ): Result<Unit> = runCatching {
        check(OfflineRuntime.isInitialized) { "Local engine not initialized" }
        require(entryIds.isNotEmpty()) { "Select at least one historical entry" }
        RepoCache.invalidateAll()
        val engine = OfflineRuntime.engine
        val userId = userIdProvider()
        val link = engine.listContactLinks(userId).firstOrNull { it.id == linkId }
            ?: error("Contact link not found")
        val peerUserId = (if (link.requesterUserId == userId) link.targetUserId else link.requesterUserId)
            ?: error("Friend has not accepted the link yet")
        val entries = engine.listLedgerEntries(userId, "ledger").filter { it.id in entryIds && it.contactId == localContactId }
        val creditorIds = entries.filter { it.direction == "in" }.map { it.id }.toSet()
        val consent = LedgerSharingConsentRow(
            id = UUID.randomUUID().toString(),
            contactLinkId = linkId,
            consentedByUserId = userId,
            scope = "selected_historical",
            selectedEntryIds = entryIds,
            policyVersion = 1,
            bothConsented = false,
            consentedAt = nowProvider(),
        )
        engine.recordSharingConsent(consent, entryIds, peerUserId, creditorIds)
    }

    suspend fun signUpload(mime: String, size: Int, module: String = "ledger-contacts"): Result<SignerResponse> {
        val bridge = signer ?: return Result.failure(IllegalStateException("Attachments signer is not configured"))
        return bridge.sign(signerRequest(module, mime, size))
    }

    suspend fun uploadPhoto(
        bytes: ByteArray,
        mime: String,
        module: String = "ledger-contacts",
    ): Result<String> {
        val cloud = PlatformRuntime.backendOrNull()?.cloud
            ?: return Result.failure(
                IllegalStateException("Online photo upload is not available in EZfinance Open."),
            )
        return cloud.uploadImage(bytes, mime, module)
    }

    private fun buildMultipart(
        boundary: String,
        signature: SignerResponse,
        bytes: ByteArray,
        mime: String,
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        fun field(name: String, value: String) {
            val safe = safeMultipartValue(value, boundary)
            out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$safe\r\n".toByteArray())
        }
        field("api_key", signature.apiKey)
        field("timestamp", signature.timestamp.toString())
        field("signature", signature.signature)
        field("folder", signature.folder)
        out.write("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"photo\"\r\n".toByteArray())
        out.write("Content-Type: $mime\r\n\r\n".toByteArray())
        out.write(bytes)
        out.write("\r\n--$boundary--\r\n".toByteArray())
        return out.toByteArray()
    }

    private fun ContactInput.toInsert(userId: String) = ContactInsert(
        userId = userId,
        name = name.trim(),
        type = type,
        phone = phone?.takeIf { it.isNotBlank() },
        email = email?.takeIf { it.isNotBlank() },
        address = address?.takeIf { it.isNotBlank() },
        notes = notes?.takeIf { it.isNotBlank() },
        photoUrl = photoUrl?.takeIf { it.isNotBlank() },
        upiId = upiId?.takeIf { it.isNotBlank() },
    )

    /**
     * Enables real end-to-end online sync for a 1-on-1 friend by registering their hidden
     * direct group on the live sync server, minting a real 8-character code, and optionally
     * seeding past direct entries when [shareAllPast] is true.
     */
    suspend fun enableFriendOnlineSync(
        contactId: String,
        friendName: String,
        defaultCurrency: String,
        shareAllPast: Boolean,
    ): Result<Pair<String, String>> = runCatching {
        error("Online friend sync is not available in EZfinance Open.")
        @Suppress("UNREACHABLE_CODE")
        val cleanCur = defaultCurrency.trim().uppercase().ifBlank { "INR" }
        val directGroup = GroupsRepository()
            .getOrCreateDirectGroup(contactId, friendName, cleanCur)
            .getOrThrow()
        val policy = if (shareAllPast) "all" else "own"
        val profile = com.ezfinance.app.data.sync.NostrRelayPool.enableLiveSync(
            groupId = directGroup.id,
            name = friendName.trim().ifBlank { "Friend" },
            emoji = "ðŸ¤",
            type = "Direct",
            currency = cleanCur,
            oldRecordsPolicy = policy,
        )
        if (shareAllPast) {
            GroupsRepository().seedGroupToSync(directGroup.id)
        }
        // Record a matching local contact link entry so the friend reflects online state immediately.
        runCatching {
            val inv = sendLinkInvite(contactId = contactId).getOrNull()
            if (inv != null) {
                acceptInvite(
                    codeOrLinkId = inv.inviteCode,
                    localContactId = contactId,
                    consentScope = if (shareAllPast) "all_historical" else "future_only",
                )
            }
        }
        directGroup.id to profile.inviteCode
    }

    /**
     * Links an offline friend using their real 8-character code or share link backed by
     * the live sync server. Guards against self-linking and duplicate links.
     */
    suspend fun connectOnlineFriend(
        contactId: String,
        rawCodeOrLink: String,
        shareAllPast: Boolean,
        friendName: String = "Friend",
        defaultCurrency: String = "INR",
    ): FriendLinkResult {
        return FriendLinkResult.Error("Online friend sync is not available in EZfinance Open.")
        @Suppress("UNREACHABLE_CODE")
        if (!OfflineRuntime.isInitialized) return FriendLinkResult.Error("App storage is still loading. Try again in a moment.")
        val raw = rawCodeOrLink.trim()
        if (raw.length < 4) return FriendLinkResult.Error("Enter a valid friend code or invite link.")

        // Guard against self-linking
        val myIdentity = com.ezfinance.app.data.sync.LocalSyncStore.identity()
        val normalized = com.ezfinance.app.data.sync.NostrCrypto.normalizeInviteCode(raw)
        if (raw.equals(myIdentity.pubKeyHex, ignoreCase = true) ||
            raw.equals(myIdentity.npub, ignoreCase = true) ||
            (normalized.length >= 6 && myIdentity.npub.contains(normalized, ignoreCase = true))
        ) {
            return FriendLinkResult.Error("That's your own code. Ask your friend to share theirs.")
        }

        val userId = userIdProvider()
        val engine = OfflineRuntime.engine

        // Check if input is a full share link carrying an encrypted payload in `#fragment`
        val parsedLink = com.ezfinance.app.data.sync.NostrCrypto.parseJoinUri(raw)
        val extractedCode = when {
            parsedLink != null -> parsedLink.inviteCode.ifBlank { normalized }
            !raw.contains("://") && normalized.length in 6..8 -> normalized
            else -> normalized.take(12)
        }

        // Guard against linking two different offline contacts to the same code
        val existingInvites = engine.listContactInvitations(userId)
        val existingMaps = engine.listContactLinkMaps(userId).associateBy { it.contactLinkId }
        val duplicateInv = existingInvites.firstOrNull { inv ->
            extractedCode.length >= 6 &&
                inv.inviteCode.equals(extractedCode, ignoreCase = true) &&
                existingMaps[inv.contactLinkId]?.localContactId?.let { it != contactId } == true
        }
        if (duplicateInv != null) {
            val otherContactId = existingMaps[duplicateInv.contactLinkId]?.localContactId.orEmpty()
            val otherName = source.listContacts(userId).firstOrNull { it.id == otherContactId }?.name ?: "another friend"
            return FriendLinkResult.AlreadyLinkedToOther(otherContactId, otherName)
        }

        val directMarker = "$DIRECT_GROUP_MARKER:$contactId"

        // 1. Try joining via full encrypted share link payload
        if (parsedLink != null) {
            val sourceOrigin = runCatching {
                val u = java.net.URI(raw)
                if (u.scheme.equals("https", ignoreCase = true) && !u.host.isNullOrBlank()) {
                    "https://${u.host}"
                } else {
                    null
                }
            }.getOrNull()
            val res = com.ezfinance.app.data.sync.NostrRelayPool.joinFromLinkPayload(
                parsedLink,
                sourceServerUrl = sourceOrigin,
            )
            if (res is com.ezfinance.app.data.sync.NostrRelayPool.JoinResult.Joined) {
                com.ezfinance.app.data.sync.RemoteGroupSyncApplier.ensureLocalGroupForJoin(
                    profile = res.profile,
                    name = friendName.ifBlank { res.name },
                    emoji = "ðŸ¤",
                    currency = res.currency.ifBlank { defaultCurrency },
                    description = directMarker,
                )
                recordLocalContactLink(contactId, extractedCode, shareAllPast)
                return FriendLinkResult.Connected(
                    shareAllPast = shareAllPast,
                    code = res.profile.inviteCode.ifBlank { extractedCode },
                    directGroupId = res.profile.groupId,
                )
            }
            if (res is com.ezfinance.app.data.sync.NostrRelayPool.JoinResult.Failed) {
                return FriendLinkResult.Error(res.reason)
            }
        }

        // 2. Try resolving a real 6â€“8 character code via Cloudflare Workers + D1
        if (!raw.contains("://") && normalized.length in 6..8) {
            when (val res = com.ezfinance.app.data.sync.NostrRelayPool.joinByInviteCode(normalized)) {
                is com.ezfinance.app.data.sync.NostrRelayPool.JoinResult.Joined -> {
                    com.ezfinance.app.data.sync.RemoteGroupSyncApplier.ensureLocalGroupForJoin(
                        profile = res.profile,
                        name = friendName.ifBlank { res.name },
                        emoji = "ðŸ¤",
                        currency = res.currency.ifBlank { defaultCurrency },
                        description = directMarker,
                    )
                    recordLocalContactLink(contactId, normalized, shareAllPast)
                    return FriendLinkResult.Connected(
                        shareAllPast = shareAllPast,
                        code = res.profile.inviteCode.ifBlank { normalized },
                        directGroupId = res.profile.groupId,
                    )
                }
                is com.ezfinance.app.data.sync.NostrRelayPool.JoinResult.Failed -> {
                    return FriendLinkResult.Error(res.reason)
                }
            }
        }

        // 3. Fallback for malformed/non-code links
        val looksLikeGroupLink = raw.contains("/g/", ignoreCase = true) || raw.contains("ezfinance://join", ignoreCase = true)
        if (looksLikeGroupLink) {
            return FriendLinkResult.LooksLikeGroupInvite(raw)
        }
        return FriendLinkResult.Error("Enter your friend's 8-character code or invite link.")
    }

    private suspend fun recordLocalContactLink(
        contactId: String,
        code: String,
        shareAllPast: Boolean,
    ) {
        val scopeValue = if (shareAllPast) "all_historical" else "future_only"
        val cleanCode = code.trim().uppercase().take(10).ifBlank { generateInviteCode(8) }
        val accepted = acceptInvite(
            codeOrLinkId = cleanCode,
            localContactId = contactId,
            consentScope = scopeValue,
        )
        if (accepted.isFailure) {
            val inv = sendLinkInvite(contactId = contactId, customCode = cleanCode).getOrNull()
            if (inv != null) {
                acceptInvite(
                    codeOrLinkId = inv.inviteCode,
                    localContactId = contactId,
                    consentScope = scopeValue,
                )
            }
        }
    }
}

sealed interface FriendLinkResult {
    data class Connected(val shareAllPast: Boolean, val code: String, val directGroupId: String = "") : FriendLinkResult
    data class PendingInvite(val code: String, val shareAllPast: Boolean) : FriendLinkResult
    data class LooksLikeGroupInvite(val raw: String) : FriendLinkResult
    data class AlreadyLinkedToOther(val otherContactId: String, val otherName: String) : FriendLinkResult
    data class Error(val message: String) : FriendLinkResult
}

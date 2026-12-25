package com.ezfinance.app.data.repository

import android.content.Context
import com.ezfinance.app.data.model.ActivityInsert
import com.ezfinance.app.data.model.AttachmentInsert
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.BillInput
import com.ezfinance.app.data.model.BillInsert
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.model.BillUpdate
import com.ezfinance.app.data.model.BillUpload
import com.ezfinance.app.data.model.SignerResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.UUID

private const val BILL_FOLDER = "ezfinance/ledger-bills"
const val BILL_NO_IMAGE_URI = "ezbill://no-image"

val DEFAULT_BILL_FOLDERS = listOf("General", "Utilities", "Invoices", "Receipts", "Medical", "Warranty", "Shared")

data class BillMeta(
    val folder: String = "General",
    val status: String = "unpaid", // "unpaid" | "paid"
    val dueDate: String? = null,
    val transactionId: String? = null,
    val cleanNotes: String = "",
)

private val FOLDER_TAG = Regex("\\[folder:([^\\]]+)\\]")
private val STATUS_TAG = Regex("\\[status:([^\\]]+)\\]")
private val DUE_TAG = Regex("\\[due:([^\\]]+)\\]")
private val TX_TAG = Regex("\\[tx:([^\\]]+)\\]")

fun extractBillMeta(notes: String?): BillMeta {
    val raw = notes.orEmpty()
    val folder = FOLDER_TAG.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() } ?: "General"
    val status = STATUS_TAG.find(raw)?.groupValues?.getOrNull(1)?.trim()?.lowercase()
        ?.takeIf { it == "paid" || it == "unpaid" } ?: "unpaid"
    val due = DUE_TAG.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    val tx = TX_TAG.find(raw)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    val clean = raw
        .replace(FOLDER_TAG, "")
        .replace(STATUS_TAG, "")
        .replace(DUE_TAG, "")
        .replace(TX_TAG, "")
        .trim()
    return BillMeta(folder = folder, status = status, dueDate = due, transactionId = tx, cleanNotes = clean)
}

fun withBillMeta(
    folder: String,
    status: String,
    dueDate: String?,
    transactionId: String?,
    notes: String?,
): String? {
    val clean = extractBillMeta(notes).cleanNotes
    val tags = buildList {
        val f = folder.trim().ifBlank { "General" }
        if (f != "General") add("[folder:$f]")
        val s = if (status.lowercase() == "paid") "paid" else "unpaid"
        add("[status:$s]")
        dueDate?.trim()?.takeIf { it.isNotBlank() }?.let { add("[due:$it]") }
        transactionId?.trim()?.takeIf { it.isNotBlank() }?.let { add("[tx:$it]") }
    }
    return buildString {
        if (tags.isNotEmpty()) append(tags.joinToString(" "))
        if (clean.isNotBlank()) {
            if (isNotEmpty()) append('\n')
            append(clean)
        }
    }.takeIf { it.isNotBlank() }
}

fun validHttpsImageUrl(url: String): Boolean = url.startsWith("https://", ignoreCase = true) &&
    runCatching { URL(url).host.isNotBlank() }.getOrDefault(false)

fun validBillImageUrl(url: String): Boolean =
    url == BILL_NO_IMAGE_URI || url.startsWith("file://", ignoreCase = true) || validHttpsImageUrl(url)

fun billSignerRequest(mime: String, size: Int) = signerRequest("ledger-bills", mime, size)

fun validateBill(input: BillInput): String? = when {
    input.imageUrl.isBlank() -> "A bill image is required"
    !validBillImageUrl(input.imageUrl) -> "Image URL must use https"
    input.billAmount != null && input.billAmount <= 0.0 -> "Amount must be greater than zero"
    input.billDate?.isNotBlank() == true && !validDate(input.billDate) -> "Bill date must be YYYY-MM-DD"
    else -> null
}

private fun validDate(value: String): Boolean = try {
    LocalDate.parse(value)
    true
} catch (_: DateTimeParseException) {
    false
}

private val billJson = Json { ignoreUnknownKeys = true }

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface BillsDataSource {
    suspend fun listBills(userId: String): List<BillRow>
    suspend fun listActivity(userId: String): List<ActivityInsert>
    suspend fun insertBill(row: BillInsert): BillRow
    suspend fun updateBill(userId: String, id: String, row: BillUpdate): BillRow =
        throw UnsupportedOperationException("updateBill not implemented")
    suspend fun listAttachments(userId: String): List<AttachmentRow> = emptyList()
    suspend fun insertAttachment(row: AttachmentInsert): AttachmentRow
    suspend fun updateAttachmentEntity(userId: String, attachmentId: String, row: com.ezfinance.app.data.model.AttachmentEntityUpdate)
    suspend fun insertActivity(row: ActivityInsert): ActivityInsert
}

/**
 * ledger_bills has no deleted_at column, so an activity tombstone hides a bill
 * from reads. The attachment record is retained by design.
 */
class BillsRepository(
    private val source: BillsDataSource = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
        com.ezfinance.app.data.local.OfflineRuntime.billsDataSource()
    } else { com.ezfinance.app.data.local.OfflineRuntime.uninitializedDataSource() },
    private val signer: SignerBridge? = null,
    private val userIdProvider: () -> String = {
        com.ezfinance.app.data.local.OfflineRuntime.resolveUserId("Sign in to manage bills")
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
    private val tierGate: com.ezfinance.app.data.entitlement.TierGate =
        com.ezfinance.app.data.entitlement.EntitlementSystem,
) {
    suspend fun load(): Result<List<BillRow>> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "bills:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<List<BillRow>> = runCatching {
        val userId = userIdProvider()
        val deleted = source.listActivity(userId)
            .filter { it.kind == "bill_deleted" }
            .mapNotNull { it.entityId }
            .toSet()
        source.listBills(userId).filterNot { it.id in deleted }
    }

    suspend fun loadTransactionAttachments(): Result<List<AttachmentRow>> = runCatching {
        val userId = userIdProvider()
        source.listAttachments(userId).filter { it.entityType == "transaction" }
    }

    private suspend fun activeBillsOldestFirst(userId: String): List<BillRow> {
        val deleted = source.listActivity(userId)
            .filter { it.kind == "bill_deleted" }
            .mapNotNull { it.entityId }
            .toSet()
        return source.listBills(userId)
            .filterNot { it.id in deleted }
            .sortedBy { it.createdAt }
    }

    suspend fun create(input: BillInput): Result<BillRow> = runCatching {
        RepoCache.invalidateAll()
        validateBill(input)?.let { error(it) }
        val userId = userIdProvider()
        val activeBills = activeBillsOldestFirst(userId).size
        com.ezfinance.app.data.entitlement.requireCapAllowed(
            com.ezfinance.app.domain.tier.CapKind.BILLS,
            activeBills,
            tierGate,
        )
        val publicId = input.imageUrl.substringAfterLast('/').substringBefore('?')
        val attachment = source.insertAttachment(
            AttachmentInsert(
                userId = userId,
                folder = BILL_FOLDER,
                publicId = publicId,
                url = input.imageUrl,
                mimeType = "image/*",
                bytes = 0,
                entityType = "bill",
                entityId = "pending",
            ),
        )
        val created = source.insertBill(
            BillInsert(
                userId = userId,
                ledgerEntryId = input.ledgerEntryId?.takeIf { it.isNotBlank() },
                contactId = input.contactId?.takeIf { it.isNotBlank() },
                attachmentId = attachment.id,
                billNumber = input.billNumber?.takeIf { it.isNotBlank() },
                billDate = input.billDate?.takeIf { it.isNotBlank() },
                billAmount = input.billAmount,
                notes = input.notes?.takeIf { it.isNotBlank() },
                imageUrl = input.imageUrl,
            ),
        )
        runCatching {
            source.updateAttachmentEntity(
                userId,
                attachment.id,
                com.ezfinance.app.data.model.AttachmentEntityUpdate(entityId = created.id),
            )
        }
        source.insertActivity(
            ActivityInsert(userId = userId, kind = "bill_added", summary = "Added a ledger bill", entityId = created.id),
        )
        created
    }

    suspend fun update(id: String, input: BillInput): Result<BillRow> = runCatching {
        RepoCache.invalidateAll()
        validateBill(input)?.let { error(it) }
        val userId = userIdProvider()
        com.ezfinance.app.data.entitlement.requireEditableCapItem(
            com.ezfinance.app.domain.tier.CapKind.BILLS,
            id,
            activeBillsOldestFirst(userId).map { it.id },
            tierGate,
        )
        val updated = source.updateBill(
            userId,
            id,
            BillUpdate(
                ledgerEntryId = input.ledgerEntryId?.takeIf { it.isNotBlank() },
                contactId = input.contactId?.takeIf { it.isNotBlank() },
                billNumber = input.billNumber?.takeIf { it.isNotBlank() },
                billDate = input.billDate?.takeIf { it.isNotBlank() },
                billAmount = input.billAmount,
                notes = input.notes?.takeIf { it.isNotBlank() },
                imageUrl = input.imageUrl,
                updatedAt = nowProvider(),
            ),
        )
        source.insertActivity(
            ActivityInsert(userId = userId, kind = "bill_updated", summary = "Updated a bill", entityId = updated.id),
        )
        updated
    }

    /** Saves an offline local copy first, then upgrades to Cloudinary HTTPS URL when online signer is configured. */
    suspend fun saveLocalAndMaybeUpload(context: Context, bytes: ByteArray, mime: String): Result<BillUpload> = runCatching {
        val localFile = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val dir = File(context.filesDir, "bills").apply { mkdirs() }
            val ext = if (mime.contains("png", ignoreCase = true)) "png" else "jpg"
            val target = File(dir, "bill_${UUID.randomUUID()}.$ext")
            target.writeBytes(bytes)
            target
        }
        val localUrl = "file://${localFile.absolutePath}"
        val remote = runCatching { uploadImage(bytes, mime).getOrNull() }.getOrNull()
        remote ?: BillUpload(url = localUrl, publicId = localFile.nameWithoutExtension)
    }

    /** Offline OSS build: bills stay local; remote Cloudinary upload is a paid/online feature. */
    suspend fun uploadImage(@Suppress("UNUSED_PARAMETER") bytes: ByteArray, @Suppress("UNUSED_PARAMETER") mime: String): Result<BillUpload> =
        Result.failure(IllegalStateException("Online bill image upload is not available in EZfinance Open."))

    /** One audit row; no hard delete; attachment metadata is left untouched. */
    suspend fun softDelete(id: String, reason: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val now = nowProvider()
        source.insertActivity(
            ActivityInsert(
                userId = userId,
                kind = "bill_deleted",
                summary = "Deleted a ledger bill",
                entityId = id,
                metadata = JsonObject(
                    mapOf(
                        "reason" to JsonPrimitive(reason),
                        "deleted_at" to JsonPrimitive(now),
                        "attachment_retained" to JsonPrimitive(true),
                    ),
                ),
            ),
        )
    }
}

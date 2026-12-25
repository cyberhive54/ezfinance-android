package com.ezfinance.app.data.local

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.ContactInvitationRow
import com.ezfinance.app.data.model.ContactLinkLocalMapRow
import com.ezfinance.app.data.model.ContactLinkRow
import com.ezfinance.app.data.model.GroupMemberInvitationRow
import com.ezfinance.app.data.model.GroupMemberLocalMapRow
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.LedgerCorrectionProposalRow
import com.ezfinance.app.data.model.LedgerEntryInsert
import com.ezfinance.app.data.model.LedgerEntryUpdate
import com.ezfinance.app.data.model.LedgerPrivateMetaRow
import com.ezfinance.app.data.model.LedgerSharingConsentRow
import com.ezfinance.app.data.model.LocalAttachmentStateRow
import com.ezfinance.app.data.model.NotificationRow
import com.ezfinance.app.data.model.PaymentLegPrivateMetaRow
import com.ezfinance.app.data.model.PaymentLegRow
import com.ezfinance.app.data.model.SettlementAllocationRow
import com.ezfinance.app.data.model.SettlementBatchRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SharedCommentRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.TransactionInsert
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.TransactionUpdate
import com.ezfinance.app.domain.CurrencySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.util.UUID

/**
 * Modular SQLite v4 persistence delegate for P2P Shared Ledger, Private Meta,
 * Contact Linking & Immutable Consents, Offline-first Groups & Placeholder Claims,
 * 3-Tier Cross-Settlement Batches, Shared Comments, and Device Attachment State.
 */
internal class SqliteSharedDelegate(
    private val helper: SQLiteOpenHelper,
    private val cursorToTx: (Cursor) -> TransactionRow,
    private val txValues: (TransactionRow) -> ContentValues,
    private val enqueueDual: (db: SQLiteDatabase, table: String, recordId: String, operation: String, payloadJson: String, opKind: String, idempotencyKey: String?) -> Unit,
) {
    private fun newId(): String = UUID.randomUUID().toString()
    private fun nowIso(): String = Instant.now().toString()

    private inline fun <T> queryList(sql: String, args: Array<String>, mapper: (Cursor) -> T): List<T> {
        val out = mutableListOf<T>()
        helper.readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out += mapper(c)
        }
        return out
    }

    private fun Cursor.strOrNull(col: String): String? {
        val idx = getColumnIndexOrThrow(col)
        return if (isNull(idx)) null else getString(idx)
    }

    private fun Cursor.longOrNull(col: String): Long? {
        val idx = getColumnIndexOrThrow(col)
        return if (isNull(idx)) null else getLong(idx)
    }

    // ── Attachments & Local Media State ──────────────────────────────────────────────────────

    suspend fun markAttachmentUploaded(
        userId: String,
        attachmentId: String,
        objectPath: String,
        storageProvider: String,
        updatedAt: String,
    ) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("object_path", objectPath)
                put("storage_provider", storageProvider)
            }
            db.update("attachments", cv, "id = ? AND user_id = ?", arrayOf(attachmentId, userId))

            val stateCv = ContentValues().apply {
                put("upload_status", "uploaded")
                putNull("last_upload_error")
                put("updated_at", updatedAt)
            }
            db.update("local_attachment_state", stateCv, "attachment_id = ?", arrayOf(attachmentId))

            queryList("SELECT * FROM attachments WHERE id = ? LIMIT 1", arrayOf(attachmentId)) { c ->
                AttachmentRow(
                    id = c.getString(c.getColumnIndexOrThrow("id")),
                    userId = c.getString(c.getColumnIndexOrThrow("user_id")),
                    folder = c.getString(c.getColumnIndexOrThrow("folder")),
                    publicId = c.getString(c.getColumnIndexOrThrow("public_id")),
                    url = c.getString(c.getColumnIndexOrThrow("url")),
                    resourceType = c.strOrNull("resource_type") ?: "image",
                    mimeType = c.strOrNull("mime_type") ?: "image/*",
                    bytes = c.longOrNull("bytes") ?: 0L,
                    entityType = c.strOrNull("entity_type") ?: "",
                    entityId = c.strOrNull("entity_id") ?: "",
                    storageProvider = c.strOrNull("storage_provider") ?: "supabase",
                    objectPath = c.strOrNull("object_path"),
                    visibility = c.strOrNull("visibility") ?: "private",
                )
            }.firstOrNull()?.let { att ->
                // Never include device file paths in cloud-bound attachment metadata
                val cleanCloudAtt = att.copy(
                    url = if (att.url.startsWith("https://")) att.url else "",
                )
                enqueueDual(db, "attachments", att.id, "upsert", localSyncJson.encodeToString(cleanCloudAtt), "state_snapshot", null)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun upsertAttachmentFromCloud(row: AttachmentRow) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("user_id", row.userId)
            put("folder", row.folder)
            put("public_id", row.publicId)
            put("url", row.url)
            put("resource_type", row.resourceType)
            put("mime_type", row.mimeType)
            if (row.bytes != null) put("bytes", row.bytes) else putNull("bytes")
            put("entity_type", row.entityType)
            put("entity_id", row.entityId)
            put("storage_provider", row.storageProvider)
            put("object_path", row.objectPath)
            put("visibility", row.visibility)
        }
        helper.writableDatabase.insertWithOnConflict("attachments", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    suspend fun listLocalAttachmentStates(): List<LocalAttachmentStateRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM local_attachment_state", emptyArray()) { c ->
            LocalAttachmentStateRow(
                attachmentId = c.getString(c.getColumnIndexOrThrow("attachment_id")),
                localFilePath = c.getString(c.getColumnIndexOrThrow("local_file_path")),
                uploadStatus = c.getString(c.getColumnIndexOrThrow("upload_status")),
                retryCount = c.getInt(c.getColumnIndexOrThrow("retry_count")),
                lastUploadError = c.strOrNull("last_upload_error"),
                localCacheStatus = c.getString(c.getColumnIndexOrThrow("local_cache_status")),
                updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
            )
        }
    }

    suspend fun upsertLocalAttachmentState(row: LocalAttachmentStateRow) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("attachment_id", row.attachmentId)
            put("local_file_path", row.localFilePath)
            put("upload_status", row.uploadStatus)
            put("retry_count", row.retryCount)
            put("last_upload_error", row.lastUploadError)
            put("local_cache_status", row.localCacheStatus)
            put("updated_at", row.updatedAt)
        }
        helper.writableDatabase.insertWithOnConflict("local_attachment_state", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    // ── Shared Ledger, Private Meta & Paired Wallet Transactions ─────────────────────────────

    private fun cursorToMeta(c: Cursor) = LedgerPrivateMetaRow(
        ledgerEntryId = c.getString(c.getColumnIndexOrThrow("ledger_entry_id")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        localContactId = c.strOrNull("local_contact_id"),
        accountId = c.strOrNull("account_id"),
        transferPairId = c.strOrNull("transfer_pair_id"),
        categoryId = c.strOrNull("category_id"),
        privateNotes = c.strOrNull("private_notes"),
        reminderAt = c.strOrNull("reminder_at"),
        updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
    )

    private fun metaValues(row: LedgerPrivateMetaRow) = ContentValues().apply {
        put("ledger_entry_id", row.ledgerEntryId)
        put("user_id", row.userId)
        put("local_contact_id", row.localContactId)
        put("account_id", row.accountId)
        put("transfer_pair_id", row.transferPairId)
        put("category_id", row.categoryId)
        put("private_notes", row.privateNotes)
        put("reminder_at", row.reminderAt)
        put("updated_at", row.updatedAt)
    }

    suspend fun listLedgerPrivateMeta(userId: String): List<LedgerPrivateMetaRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM ledger_private_meta WHERE user_id = ?", arrayOf(userId), ::cursorToMeta)
    }

    suspend fun upsertLedgerPrivateMeta(row: LedgerPrivateMetaRow) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("ledger_private_meta", null, metaValues(row), SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "ledger_private_meta", row.ledgerEntryId, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun upsertLedgerPrivateMetaFromCloud(row: LedgerPrivateMetaRow) = withContext(Dispatchers.IO) {
        helper.writableDatabase.insertWithOnConflict("ledger_private_meta", null, metaValues(row), SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    suspend fun listLedgerEntriesForViewer(userId: String): List<TransactionRow> = withContext(Dispatchers.IO) {
        val metas = listLedgerPrivateMeta(userId).associateBy { it.ledgerEntryId }
        val rows = queryList(
            """
            SELECT * FROM ledger_entries
            WHERE source = 'ledger'
              AND (user_id = ? OR (sharing_scope = 'shared' AND (creditor_user_id = ? OR debtor_user_id = ?)))
            ORDER BY date DESC, created_at DESC
            """.trimIndent(),
            arrayOf(userId, userId, userId),
            cursorToTx,
        )
        rows.map { row ->
            val meta = metas[row.id]
            if (meta != null) {
                row.copy(
                    contactId = meta.localContactId ?: row.contactId,
                    accountId = meta.accountId ?: row.accountId,
                    transferPairId = meta.transferPairId ?: row.transferPairId,
                    categoryId = meta.categoryId ?: row.categoryId,
                )
            } else {
                row
            }
        }
    }

    suspend fun createPairedWalletLedgerEntry(
        ledgerRow: LedgerEntryInsert,
        walletTx: TransactionInsert?,
        privateNotes: String?,
        reminderAt: String?,
    ): Pair<TransactionRow, TransactionRow?> = withContext(Dispatchers.IO) {
        val now = nowIso()
        val ledgerId = newId()
        var createdWallet: TransactionRow? = null
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            if (walletTx != null) {
                val walletId = newId()
                val walletMinor = CurrencySpec.toMinorUnits(walletTx.amount, walletTx.currency)
                createdWallet = TransactionRow(
                    id = walletId,
                    userId = walletTx.userId,
                    amount = walletTx.amount,
                    amountMinor = walletMinor,
                    direction = walletTx.direction,
                    source = walletTx.source,
                    accountId = walletTx.accountId,
                    categoryId = walletTx.categoryId,
                    transferPairId = ledgerId,
                    currency = walletTx.currency,
                    fxRateToUsd = walletTx.fxRateToUsd,
                    date = walletTx.date,
                    description = walletTx.description,
                    notes = walletTx.notes,
                    frequency = walletTx.frequency,
                    metadata = walletTx.metadata,
                    createdAt = now,
                    updatedAt = now,
                )
                db.insertWithOnConflict("ledger_entries", null, txValues(createdWallet), SQLiteDatabase.CONFLICT_REPLACE)
                enqueueDual(db, "ledger_entries", createdWallet.id, "upsert", localSyncJson.encodeToString(createdWallet), "state_snapshot", null)
            }
            val ledgerMinor = ledgerRow.amountMinor ?: CurrencySpec.toMinorUnits(ledgerRow.amount, ledgerRow.currency)
            val createdLedger = TransactionRow(
                id = ledgerId,
                userId = ledgerRow.userId,
                amount = ledgerRow.amount,
                amountMinor = ledgerMinor,
                direction = ledgerRow.direction,
                source = ledgerRow.source,
                accountId = ledgerRow.accountId,
                categoryId = ledgerRow.categoryId,
                contactId = ledgerRow.contactId,
                transferPairId = createdWallet?.id,
                currency = ledgerRow.currency,
                fxRateToUsd = ledgerRow.fxRateToUsd,
                date = ledgerRow.date,
                description = ledgerRow.description,
                notes = ledgerRow.notes,
                frequency = ledgerRow.frequency,
                metadata = ledgerRow.metadata,
                createdAt = now,
                creditorUserId = ledgerRow.creditorUserId,
                debtorUserId = ledgerRow.debtorUserId,
                contactLinkId = ledgerRow.contactLinkId,
                sharingScope = ledgerRow.sharingScope,
                dueDate = ledgerRow.dueDate,
                interestConfigJson = ledgerRow.interestConfigJson,
                settlementBatchId = ledgerRow.settlementBatchId,
                updatedAt = now,
            )
            db.insertWithOnConflict("ledger_entries", null, txValues(createdLedger), SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "ledger_entries", createdLedger.id, "upsert", localSyncJson.encodeToString(createdLedger), "state_snapshot", null)

            val meta = LedgerPrivateMetaRow(
                ledgerEntryId = createdLedger.id,
                userId = ledgerRow.userId,
                localContactId = ledgerRow.contactId,
                accountId = ledgerRow.accountId,
                transferPairId = createdWallet?.id,
                categoryId = ledgerRow.categoryId,
                privateNotes = privateNotes,
                reminderAt = reminderAt,
                updatedAt = now,
            )
            db.insertWithOnConflict("ledger_private_meta", null, metaValues(meta), SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "ledger_private_meta", meta.ledgerEntryId, "upsert", localSyncJson.encodeToString(meta), "state_snapshot", null)
            db.setTransactionSuccessful()
            createdLedger to createdWallet
        } finally {
            db.endTransaction()
        }
    }

    suspend fun updatePairedWalletLedgerEntry(
        userId: String,
        id: String,
        ledgerUpdate: LedgerEntryUpdate,
        walletTxUpdate: TransactionUpdate?,
        walletTxInsertIfNew: TransactionInsert?,
        unlinkWallet: Boolean,
        privateNotes: String?,
        reminderAt: String?,
    ): TransactionRow = withContext(Dispatchers.IO) {
        val now = nowIso()
        val existing = queryList(
            "SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1",
            arrayOf(id, userId),
            cursorToTx,
        ).firstOrNull() ?: throw IllegalArgumentException("Ledger entry not found")
        var pairedWalletId = existing.transferPairId
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            if (unlinkWallet && pairedWalletId != null) {
                val wRow = queryList("SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1", arrayOf(pairedWalletId, userId), cursorToTx).firstOrNull()
                if (wRow != null) {
                    val delW = wRow.copy(deletedAt = now, updatedAt = now)
                    db.insertWithOnConflict("ledger_entries", null, txValues(delW), SQLiteDatabase.CONFLICT_REPLACE)
                    enqueueDual(db, "ledger_entries", delW.id, "upsert", localSyncJson.encodeToString(delW), "state_snapshot", null)
                }
                pairedWalletId = null
            } else if (walletTxUpdate != null && pairedWalletId != null) {
                val wRow = queryList("SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1", arrayOf(pairedWalletId, userId), cursorToTx).firstOrNull()
                if (wRow != null) {
                    val upW = wRow.copy(
                        amount = walletTxUpdate.amount,
                        amountMinor = CurrencySpec.toMinorUnits(walletTxUpdate.amount, walletTxUpdate.currency),
                        direction = walletTxUpdate.direction,
                        accountId = walletTxUpdate.accountId,
                        categoryId = walletTxUpdate.categoryId,
                        currency = walletTxUpdate.currency,
                        fxRateToUsd = walletTxUpdate.fxRateToUsd,
                        date = walletTxUpdate.date,
                        description = walletTxUpdate.description,
                        notes = walletTxUpdate.notes,
                        deletedAt = null,
                        updatedAt = now,
                    )
                    db.insertWithOnConflict("ledger_entries", null, txValues(upW), SQLiteDatabase.CONFLICT_REPLACE)
                    enqueueDual(db, "ledger_entries", upW.id, "upsert", localSyncJson.encodeToString(upW), "state_snapshot", null)
                }
            } else if (walletTxInsertIfNew != null && pairedWalletId == null) {
                val wId = newId()
                val newW = TransactionRow(
                    id = wId,
                    userId = walletTxInsertIfNew.userId,
                    amount = walletTxInsertIfNew.amount,
                    amountMinor = CurrencySpec.toMinorUnits(walletTxInsertIfNew.amount, walletTxInsertIfNew.currency),
                    direction = walletTxInsertIfNew.direction,
                    source = walletTxInsertIfNew.source,
                    accountId = walletTxInsertIfNew.accountId,
                    categoryId = walletTxInsertIfNew.categoryId,
                    transferPairId = id,
                    currency = walletTxInsertIfNew.currency,
                    fxRateToUsd = walletTxInsertIfNew.fxRateToUsd,
                    date = walletTxInsertIfNew.date,
                    description = walletTxInsertIfNew.description,
                    notes = walletTxInsertIfNew.notes,
                    frequency = walletTxInsertIfNew.frequency,
                    metadata = walletTxInsertIfNew.metadata,
                    createdAt = now,
                    updatedAt = now,
                )
                db.insertWithOnConflict("ledger_entries", null, txValues(newW), SQLiteDatabase.CONFLICT_REPLACE)
                enqueueDual(db, "ledger_entries", newW.id, "upsert", localSyncJson.encodeToString(newW), "state_snapshot", null)
                pairedWalletId = wId
            }

            val updated = existing.copy(
                contactId = ledgerUpdate.contactId,
                direction = ledgerUpdate.direction,
                amount = ledgerUpdate.amount,
                amountMinor = ledgerUpdate.amountMinor ?: CurrencySpec.toMinorUnits(ledgerUpdate.amount, ledgerUpdate.currency),
                currency = ledgerUpdate.currency,
                fxRateToUsd = ledgerUpdate.fxRateToUsd,
                date = ledgerUpdate.date,
                description = ledgerUpdate.description,
                notes = ledgerUpdate.notes,
                accountId = if (unlinkWallet) null else ledgerUpdate.accountId,
                categoryId = ledgerUpdate.categoryId,
                transferPairId = pairedWalletId,
                dueDate = ledgerUpdate.dueDate,
                interestConfigJson = ledgerUpdate.interestConfigJson,
                version = existing.version + 1,
                updatedAt = ledgerUpdate.updatedAt,
            )
            db.insertWithOnConflict("ledger_entries", null, txValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated), "state_snapshot", null)

            val meta = LedgerPrivateMetaRow(
                ledgerEntryId = id,
                userId = userId,
                localContactId = ledgerUpdate.contactId,
                accountId = updated.accountId,
                transferPairId = pairedWalletId,
                categoryId = ledgerUpdate.categoryId,
                privateNotes = privateNotes,
                reminderAt = reminderAt,
                updatedAt = now,
            )
            db.insertWithOnConflict("ledger_private_meta", null, metaValues(meta), SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "ledger_private_meta", meta.ledgerEntryId, "upsert", localSyncJson.encodeToString(meta), "state_snapshot", null)
            db.setTransactionSuccessful()
            updated
        } finally {
            db.endTransaction()
        }
    }

    suspend fun softDeletePairedLedgerEntries(
        userId: String,
        ids: List<String>,
        deletedAt: String,
        updatedAt: String,
        includePairedWallet: Boolean,
    ): Int = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext 0
        var count = 0
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            for (id in ids) {
                val cur = queryList("SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1", arrayOf(id, userId), cursorToTx).firstOrNull() ?: continue
                val del = cur.copy(deletedAt = deletedAt, updatedAt = updatedAt)
                db.insertWithOnConflict("ledger_entries", null, txValues(del), SQLiteDatabase.CONFLICT_REPLACE)
                enqueueDual(db, "ledger_entries", del.id, "upsert", localSyncJson.encodeToString(del), "state_snapshot", null)
                count++
                if (includePairedWallet && cur.transferPairId != null) {
                    val wRow = queryList("SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1", arrayOf(cur.transferPairId, userId), cursorToTx).firstOrNull()
                    if (wRow != null) {
                        val delW = wRow.copy(deletedAt = deletedAt, updatedAt = updatedAt)
                        db.insertWithOnConflict("ledger_entries", null, txValues(delW), SQLiteDatabase.CONFLICT_REPLACE)
                        enqueueDual(db, "ledger_entries", delW.id, "upsert", localSyncJson.encodeToString(delW), "state_snapshot", null)
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        count
    }

    suspend fun restorePairedLedgerEntries(userId: String, ids: List<String>, includePairedWallet: Boolean) =
        withContext(Dispatchers.IO) {
            if (ids.isEmpty()) return@withContext
            val now = nowIso()
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                for (id in ids) {
                    val cur = queryList("SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1", arrayOf(id, userId), cursorToTx).firstOrNull() ?: continue
                    val res = cur.copy(deletedAt = null, updatedAt = now)
                    db.insertWithOnConflict("ledger_entries", null, txValues(res), SQLiteDatabase.CONFLICT_REPLACE)
                    enqueueDual(db, "ledger_entries", res.id, "upsert", localSyncJson.encodeToString(res), "state_snapshot", null)
                    if (includePairedWallet && cur.transferPairId != null) {
                        val wRow = queryList("SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1", arrayOf(cur.transferPairId, userId), cursorToTx).firstOrNull()
                        if (wRow != null) {
                            val resW = wRow.copy(deletedAt = null, updatedAt = now)
                            db.insertWithOnConflict("ledger_entries", null, txValues(resW), SQLiteDatabase.CONFLICT_REPLACE)
                            enqueueDual(db, "ledger_entries", resW.id, "upsert", localSyncJson.encodeToString(resW), "state_snapshot", null)
                        }
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

    // ── Correction Proposals & Disputes ───────────────────────────────────────────────────────

    private fun cursorToProposal(c: Cursor) = LedgerCorrectionProposalRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        ledgerEntryId = c.getString(c.getColumnIndexOrThrow("ledger_entry_id")),
        proposerUserId = c.getString(c.getColumnIndexOrThrow("proposer_user_id")),
        baseVersion = c.getInt(c.getColumnIndexOrThrow("base_version")),
        proposedAmountMinor = c.longOrNull("proposed_amount_minor"),
        proposedCurrency = c.strOrNull("proposed_currency"),
        proposedDate = c.strOrNull("proposed_date"),
        proposedDescription = c.strOrNull("proposed_description"),
        reason = c.getString(c.getColumnIndexOrThrow("reason")),
        status = c.getString(c.getColumnIndexOrThrow("status")),
        reviewedAt = c.strOrNull("reviewed_at"),
        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
    )

    private fun proposalValues(row: LedgerCorrectionProposalRow) = ContentValues().apply {
        put("id", row.id)
        put("ledger_entry_id", row.ledgerEntryId)
        put("proposer_user_id", row.proposerUserId)
        put("base_version", row.baseVersion)
        if (row.proposedAmountMinor != null) put("proposed_amount_minor", row.proposedAmountMinor) else putNull("proposed_amount_minor")
        put("proposed_currency", row.proposedCurrency)
        put("proposed_date", row.proposedDate)
        put("proposed_description", row.proposedDescription)
        put("reason", row.reason)
        put("status", row.status)
        put("reviewed_at", row.reviewedAt)
        put("created_at", row.createdAt)
    }

    suspend fun listCorrectionProposals(userId: String): List<LedgerCorrectionProposalRow> = withContext(Dispatchers.IO) {
        queryList(
            """
            SELECT p.* FROM ledger_correction_proposals p
            JOIN ledger_entries e ON p.ledger_entry_id = e.id
            WHERE e.user_id = ? OR e.creditor_user_id = ? OR e.debtor_user_id = ?
            ORDER BY p.created_at DESC
            """.trimIndent(),
            arrayOf(userId, userId, userId),
            ::cursorToProposal,
        )
    }

    suspend fun submitCorrectionProposal(proposal: LedgerCorrectionProposalRow): LedgerCorrectionProposalRow =
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            val now = nowIso()
            db.beginTransaction()
            try {
                db.insertWithOnConflict("ledger_correction_proposals", null, proposalValues(proposal), SQLiteDatabase.CONFLICT_REPLACE)
                val entry = queryList("SELECT * FROM ledger_entries WHERE id = ? LIMIT 1", arrayOf(proposal.ledgerEntryId), cursorToTx).firstOrNull()
                if (entry != null) {
                    val disputed = entry.copy(disputeStatus = "disputed", disputeReason = proposal.reason, updatedAt = now)
                    db.insertWithOnConflict("ledger_entries", null, txValues(disputed), SQLiteDatabase.CONFLICT_REPLACE)
                }
                enqueueDual(db, "ledger_correction_proposals", proposal.id, "upsert", localSyncJson.encodeToString(proposal), "state_snapshot", null)
                val rpcPayload = buildJsonObject {
                    put("p_entry_id", proposal.ledgerEntryId)
                    put("p_status", "disputed")
                    put("p_reason", proposal.reason)
                }.toString()
                enqueueDual(
                    db,
                    "rpc_set_ledger_dispute_status",
                    proposal.ledgerEntryId,
                    "rpc",
                    rpcPayload,
                    "rpc_command",
                    "dispute_${proposal.ledgerEntryId}_${proposal.id}",
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            proposal
        }

    suspend fun respondCorrectionProposal(
        userId: String,
        proposalId: String,
        accept: Boolean,
        reviewedAt: String,
    ): LedgerCorrectionProposalRow = withContext(Dispatchers.IO) {
        val proposal = queryList("SELECT * FROM ledger_correction_proposals WHERE id = ? LIMIT 1", arrayOf(proposalId), ::cursorToProposal)
            .firstOrNull() ?: throw IllegalArgumentException("Proposal not found")
        val entry = queryList("SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1", arrayOf(proposal.ledgerEntryId, userId), cursorToTx)
            .firstOrNull() ?: throw IllegalArgumentException("Only the creator can accept or reject proposals")
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val updatedEntry = if (accept) {
                require(entry.version == proposal.baseVersion) {
                    "Entry version mismatch: expected ${proposal.baseVersion}, got ${entry.version}"
                }
                val newCurrency = proposal.proposedCurrency ?: entry.currency
                val newMinor = proposal.proposedAmountMinor ?: entry.amountMinor ?: CurrencySpec.toMinorUnits(entry.amount, entry.currency)
                entry.copy(
                    amount = CurrencySpec.fromMinorUnitsDouble(newMinor, newCurrency),
                    amountMinor = newMinor,
                    currency = newCurrency,
                    date = proposal.proposedDate ?: entry.date,
                    description = proposal.proposedDescription ?: entry.description,
                    disputeStatus = "resolved",
                    disputeReason = null,
                    version = entry.version + 1,
                    updatedAt = reviewedAt,
                )
            } else {
                entry.copy(disputeStatus = "none", updatedAt = reviewedAt)
            }
            val updatedProp = proposal.copy(status = if (accept) "accepted" else "rejected", reviewedAt = reviewedAt)
            db.insertWithOnConflict("ledger_entries", null, txValues(updatedEntry), SQLiteDatabase.CONFLICT_REPLACE)
            db.insertWithOnConflict("ledger_correction_proposals", null, proposalValues(updatedProp), SQLiteDatabase.CONFLICT_REPLACE)
            val rpcPayload = buildJsonObject {
                put("p_proposal_id", proposalId)
                put("p_accept", accept)
            }.toString()
            enqueueDual(
                db,
                "rpc_respond_correction_proposal",
                proposalId,
                "rpc",
                rpcPayload,
                "rpc_command",
                "respond_prop_${proposalId}_$accept",
            )
            db.setTransactionSuccessful()
            updatedProp
        } finally {
            db.endTransaction()
        }
    }

    suspend fun setLedgerDisputeStatus(
        userId: String,
        entryId: String,
        status: String,
        reason: String?,
        updatedAt: String,
    ): TransactionRow = withContext(Dispatchers.IO) {
        val entry = queryList(
            "SELECT * FROM ledger_entries WHERE id = ? AND (user_id = ? OR creditor_user_id = ? OR debtor_user_id = ?) LIMIT 1",
            arrayOf(entryId, userId, userId, userId),
            cursorToTx,
        ).firstOrNull() ?: throw IllegalArgumentException("Ledger entry not found")
        val updated = entry.copy(disputeStatus = status, disputeReason = reason, updatedAt = updatedAt)
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("ledger_entries", null, txValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
            val rpcPayload = buildJsonObject {
                put("p_entry_id", entryId)
                put("p_status", status)
                if (reason != null) put("p_reason", reason) else put("p_reason", JsonPrimitive(null as String?))
            }.toString()
            enqueueDual(
                db,
                "rpc_set_ledger_dispute_status",
                entryId,
                "rpc",
                rpcPayload,
                "rpc_command",
                "dispute_${entryId}_${status}_$updatedAt",
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        updated
    }

    // ── Contact Links, Invitations & Consents ─────────────────────────────────────────────────

    suspend fun listContactLinks(userId: String): List<ContactLinkRow> = withContext(Dispatchers.IO) {
        queryList(
            "SELECT * FROM contact_links WHERE requester_user_id = ? OR target_user_id = ?",
            arrayOf(userId, userId),
        ) { c ->
            ContactLinkRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                requesterUserId = c.getString(c.getColumnIndexOrThrow("requester_user_id")),
                targetUserId = c.strOrNull("target_user_id"),
                status = c.getString(c.getColumnIndexOrThrow("status")),
                createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
                acceptedAt = c.strOrNull("accepted_at"),
                archivedAt = c.strOrNull("archived_at"),
                updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
            )
        }
    }

    suspend fun listContactLinkMaps(userId: String): List<ContactLinkLocalMapRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM contact_link_local_map WHERE owner_user_id = ?", arrayOf(userId)) { c ->
            ContactLinkLocalMapRow(
                contactLinkId = c.getString(c.getColumnIndexOrThrow("contact_link_id")),
                ownerUserId = c.getString(c.getColumnIndexOrThrow("owner_user_id")),
                localContactId = c.getString(c.getColumnIndexOrThrow("local_contact_id")),
                updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
            )
        }
    }

    suspend fun listContactInvitations(userId: String): List<ContactInvitationRow> = withContext(Dispatchers.IO) {
        queryList(
            """
            SELECT i.* FROM contact_invitations i
            LEFT JOIN contact_links l ON i.contact_link_id = l.id
            WHERE i.requester_user_id = ? OR l.target_user_id = ?
            ORDER BY i.created_at DESC
            """.trimIndent(),
            arrayOf(userId, userId),
        ) { c ->
            ContactInvitationRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                contactLinkId = c.getString(c.getColumnIndexOrThrow("contact_link_id")),
                requesterUserId = c.getString(c.getColumnIndexOrThrow("requester_user_id")),
                invitedEmail = c.strOrNull("invited_email"),
                inviteCode = c.getString(c.getColumnIndexOrThrow("invite_code")),
                status = c.getString(c.getColumnIndexOrThrow("status")),
                expiresAt = c.strOrNull("expires_at"),
                createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
            )
        }
    }

    suspend fun findPendingContactInvitationByCode(inviteCode: String): ContactInvitationRow? = withContext(Dispatchers.IO) {
        queryList(
            """
            SELECT * FROM contact_invitations
            WHERE LOWER(invite_code) = LOWER(?) AND status = 'pending'
            ORDER BY created_at DESC LIMIT 1
            """.trimIndent(),
            arrayOf(inviteCode.trim()),
        ) { c ->
            ContactInvitationRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                contactLinkId = c.getString(c.getColumnIndexOrThrow("contact_link_id")),
                requesterUserId = c.getString(c.getColumnIndexOrThrow("requester_user_id")),
                invitedEmail = c.strOrNull("invited_email"),
                inviteCode = c.getString(c.getColumnIndexOrThrow("invite_code")),
                status = c.getString(c.getColumnIndexOrThrow("status")),
                expiresAt = c.strOrNull("expires_at"),
                createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
            )
        }.firstOrNull()
    }

    suspend fun listSharingConsents(contactLinkId: String): List<LedgerSharingConsentRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM ledger_sharing_consents WHERE contact_link_id = ? ORDER BY consented_at DESC", arrayOf(contactLinkId)) { c ->
            val rawIds = c.getString(c.getColumnIndexOrThrow("selected_entry_ids_json"))
            val parsedIds = runCatching { localSyncJson.decodeFromString<List<String>>(rawIds) }.getOrDefault(emptyList())
            LedgerSharingConsentRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                contactLinkId = c.getString(c.getColumnIndexOrThrow("contact_link_id")),
                consentedByUserId = c.getString(c.getColumnIndexOrThrow("consented_by_user_id")),
                scope = c.getString(c.getColumnIndexOrThrow("scope")),
                selectedEntryIds = parsedIds,
                policyVersion = c.getInt(c.getColumnIndexOrThrow("policy_version")),
                bothConsented = c.getInt(c.getColumnIndexOrThrow("both_consented")) != 0,
                consentedAt = c.getString(c.getColumnIndexOrThrow("consented_at")),
            )
        }
    }

    suspend fun createContactLinkAndInvite(
        link: ContactLinkRow,
        localMap: ContactLinkLocalMapRow,
        invitation: ContactInvitationRow,
    ) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val lCv = ContentValues().apply {
                put("id", link.id)
                put("requester_user_id", link.requesterUserId)
                put("target_user_id", link.targetUserId)
                put("status", link.status)
                put("created_at", link.createdAt)
                put("accepted_at", link.acceptedAt)
                put("archived_at", link.archivedAt)
                put("updated_at", link.updatedAt)
            }
            db.insertWithOnConflict("contact_links", null, lCv, SQLiteDatabase.CONFLICT_REPLACE)

            val mCv = ContentValues().apply {
                put("contact_link_id", localMap.contactLinkId)
                put("owner_user_id", localMap.ownerUserId)
                put("local_contact_id", localMap.localContactId)
                put("updated_at", localMap.updatedAt)
            }
            db.insertWithOnConflict("contact_link_local_map", null, mCv, SQLiteDatabase.CONFLICT_REPLACE)

            val iCv = ContentValues().apply {
                put("id", invitation.id)
                put("contact_link_id", invitation.contactLinkId)
                put("requester_user_id", invitation.requesterUserId)
                put("invited_email", invitation.invitedEmail)
                put("invite_code", invitation.inviteCode)
                put("status", invitation.status)
                put("expires_at", invitation.expiresAt)
                put("created_at", invitation.createdAt)
            }
            db.insertWithOnConflict("contact_invitations", null, iCv, SQLiteDatabase.CONFLICT_REPLACE)

            val cCv = ContentValues().apply {
                put("link_status", "pending")
                put("updated_at", link.updatedAt)
            }
            db.update("contacts", cCv, "id = ? AND user_id = ?", arrayOf(localMap.localContactId, localMap.ownerUserId))

            enqueueDual(db, "contact_links", link.id, "upsert", localSyncJson.encodeToString(link), "state_snapshot", null)
            enqueueDual(db, "contact_link_local_map", "${localMap.contactLinkId}_${localMap.ownerUserId}", "upsert", localSyncJson.encodeToString(localMap), "state_snapshot", null)
            enqueueDual(db, "contact_invitations", invitation.id, "upsert", localSyncJson.encodeToString(invitation), "state_snapshot", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun acceptContactLink(
        linkId: String,
        acceptorUserId: String,
        localContactId: String,
        consent: LedgerSharingConsentRow,
        acceptedAt: String,
        inviteCode: String? = null,
    ) = withContext(Dispatchers.IO) {
        val existing = listContactLinks(acceptorUserId).firstOrNull { it.id == linkId }
            ?: queryList("SELECT * FROM contact_links WHERE id = ? LIMIT 1", arrayOf(linkId)) { c ->
                ContactLinkRow(
                    id = c.getString(c.getColumnIndexOrThrow("id")),
                    requesterUserId = c.getString(c.getColumnIndexOrThrow("requester_user_id")),
                    targetUserId = c.strOrNull("target_user_id"),
                    status = c.getString(c.getColumnIndexOrThrow("status")),
                    createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
                    acceptedAt = c.strOrNull("accepted_at"),
                    archivedAt = c.strOrNull("archived_at"),
                    updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
                )
            }.firstOrNull()
        val db = helper.writableDatabase
        if (existing == null) {
            require(!inviteCode.isNullOrBlank()) { "Contact link not found" }
            val cleanCode = inviteCode.trim()
            db.beginTransaction()
            try {
                val cCv = ContentValues().apply {
                    put("link_status", "pending")
                    put("updated_at", acceptedAt)
                }
                db.update("contacts", cCv, "id = ? AND user_id = ?", arrayOf(localContactId, acceptorUserId))
                val rpcPayload = buildJsonObject {
                    put("p_link_id", JsonPrimitive(null as String?))
                    put("p_invite_code", cleanCode)
                    put("p_local_contact_id", localContactId)
                    put("p_consent_id", consent.id)
                    put("p_scope", consent.scope)
                    put("p_selected_entry_ids", buildJsonArray { consent.selectedEntryIds.forEach { add(JsonPrimitive(it)) } })
                }.toString()
                enqueueDual(
                    db,
                    "rpc_accept_contact_link",
                    cleanCode,
                    "rpc",
                    rpcPayload,
                    "rpc_command",
                    "accept_code_${cleanCode}_$acceptorUserId",
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            return@withContext
        }
        val updatedLink = existing.copy(
            targetUserId = existing.targetUserId ?: acceptorUserId,
            status = "accepted",
            acceptedAt = acceptedAt,
            updatedAt = acceptedAt,
        )
        db.beginTransaction()
        try {
            val lCv = ContentValues().apply {
                put("target_user_id", updatedLink.targetUserId)
                put("status", "accepted")
                put("accepted_at", acceptedAt)
                put("updated_at", acceptedAt)
            }
            db.update("contact_links", lCv, "id = ?", arrayOf(linkId))

            val map = ContactLinkLocalMapRow(linkId, acceptorUserId, localContactId, acceptedAt)
            val mCv = ContentValues().apply {
                put("contact_link_id", map.contactLinkId)
                put("owner_user_id", map.ownerUserId)
                put("local_contact_id", map.localContactId)
                put("updated_at", map.updatedAt)
            }
            db.insertWithOnConflict("contact_link_local_map", null, mCv, SQLiteDatabase.CONFLICT_REPLACE)

            val scCv = ContentValues().apply {
                put("id", consent.id)
                put("contact_link_id", consent.contactLinkId)
                put("consented_by_user_id", consent.consentedByUserId)
                put("scope", consent.scope)
                put("selected_entry_ids_json", localSyncJson.encodeToString(consent.selectedEntryIds))
                put("policy_version", consent.policyVersion)
                put("both_consented", if (consent.bothConsented) 1 else 0)
                put("consented_at", consent.consentedAt)
            }
            db.insertWithOnConflict("ledger_sharing_consents", null, scCv, SQLiteDatabase.CONFLICT_REPLACE)

            val invCv = ContentValues().apply { put("status", "accepted") }
            db.update("contact_invitations", invCv, "contact_link_id = ? AND status = 'pending'", arrayOf(linkId))

            val peerId = if (updatedLink.requesterUserId == acceptorUserId) updatedLink.targetUserId else updatedLink.requesterUserId
            val cCv = ContentValues().apply {
                put("link_status", "accepted")
                put("linked_user_id", peerId)
                put("updated_at", acceptedAt)
            }
            db.update("contacts", cCv, "id = ? AND user_id = ?", arrayOf(localContactId, acceptorUserId))

            val rpcPayload = buildJsonObject {
                put("p_link_id", linkId)
                put("p_invite_code", JsonPrimitive(null as String?))
                put("p_local_contact_id", JsonPrimitive(null as String?))
                put("p_consent_id", consent.id)
                put("p_scope", consent.scope)
                put("p_selected_entry_ids", buildJsonArray { consent.selectedEntryIds.forEach { add(JsonPrimitive(it)) } })
            }.toString()
            enqueueDual(db, "rpc_accept_contact_link", linkId, "rpc", rpcPayload, "rpc_command", "accept_${linkId}_$acceptorUserId")
            enqueueDual(db, "contact_link_local_map", "${linkId}_$acceptorUserId", "upsert", localSyncJson.encodeToString(map), "state_snapshot", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun updateContactLinkStatus(
        linkId: String,
        status: String,
        localContactId: String?,
        ownerUserId: String?,
        updatedAt: String,
    ) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val lCv = ContentValues().apply {
                put("status", status)
                if (status == "archived") put("archived_at", updatedAt)
                put("updated_at", updatedAt)
            }
            db.update("contact_links", lCv, "id = ?", arrayOf(linkId))
            if (localContactId != null && ownerUserId != null) {
                val cCv = ContentValues().apply {
                    put("link_status", status)
                    put("updated_at", updatedAt)
                }
                db.update("contacts", cCv, "id = ? AND user_id = ?", arrayOf(localContactId, ownerUserId))
            }
            queryList("SELECT * FROM contact_links WHERE id = ? LIMIT 1", arrayOf(linkId)) { c ->
                ContactLinkRow(
                    id = c.getString(c.getColumnIndexOrThrow("id")),
                    requesterUserId = c.getString(c.getColumnIndexOrThrow("requester_user_id")),
                    targetUserId = c.strOrNull("target_user_id"),
                    status = c.getString(c.getColumnIndexOrThrow("status")),
                    createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
                    acceptedAt = c.strOrNull("accepted_at"),
                    archivedAt = c.strOrNull("archived_at"),
                    updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
                )
            }.firstOrNull()?.let { row ->
                enqueueDual(db, "contact_links", row.id, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun recordSharingConsent(
        consent: LedgerSharingConsentRow,
        entryIdsToShare: List<String>,
        peerUserId: String,
        localUserIsCreditorIds: Set<String>,
    ) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        val now = consent.consentedAt.ifBlank { nowIso() }
        db.beginTransaction()
        try {
            val scCv = ContentValues().apply {
                put("id", consent.id)
                put("contact_link_id", consent.contactLinkId)
                put("consented_by_user_id", consent.consentedByUserId)
                put("scope", consent.scope)
                put("selected_entry_ids_json", localSyncJson.encodeToString(consent.selectedEntryIds))
                put("policy_version", consent.policyVersion)
                put("both_consented", if (consent.bothConsented) 1 else 0)
                put("consented_at", now)
            }
            db.insertWithOnConflict("ledger_sharing_consents", null, scCv, SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "ledger_sharing_consents", consent.id, "upsert", localSyncJson.encodeToString(consent), "state_snapshot", null)

            if (entryIdsToShare.isNotEmpty() && consent.bothConsented) {
                for (eid in entryIdsToShare) {
                    val row = queryList("SELECT * FROM ledger_entries WHERE id = ? LIMIT 1", arrayOf(eid), cursorToTx).firstOrNull() ?: continue
                    val ownerIsCreditor = eid in localUserIsCreditorIds || row.direction == "in"
                    val updated = row.copy(
                        contactLinkId = consent.contactLinkId,
                        sharingScope = "shared",
                        creditorUserId = if (ownerIsCreditor) row.userId else peerUserId,
                        debtorUserId = if (ownerIsCreditor) peerUserId else row.userId,
                        updatedAt = now,
                    )
                    db.insertWithOnConflict("ledger_entries", null, txValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                    enqueueDual(db, "ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated), "state_snapshot", null)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ── Offline-first Groups, Normalized Members & Claim Invitations ──────────────────────────

    private fun cursorToGroup(c: Cursor) = GroupRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        name = c.getString(c.getColumnIndexOrThrow("name")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        description = c.strOrNull("description"),
        defaultCurrency = c.getString(c.getColumnIndexOrThrow("default_currency")),
        inviteCode = c.strOrNull("invite_code"),
        memberUserIds = runCatching {
            localSyncJson.decodeFromString<List<String>>(c.getString(c.getColumnIndexOrThrow("member_user_ids_json")))
        }.getOrDefault(emptyList()),
        archived = c.getInt(c.getColumnIndexOrThrow("archived")) != 0,
        deletedAt = c.strOrNull("deleted_at"),
        icon = c.strOrNull("icon"),
        color = c.strOrNull("color"),
        simplifyDebts = c.getInt(c.getColumnIndexOrThrow("simplify_debts")) != 0,
        updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
        groupType = c.strOrNull("group_type") ?: "Others",
        startDate = c.strOrNull("start_date"),
        endDate = c.strOrNull("end_date"),
        enabledChips = runCatching {
            val raw = c.strOrNull("enabled_chips_json")
            if (raw.isNullOrBlank()) emptyList() else localSyncJson.decodeFromString<List<String>>(raw)
        }.getOrDefault(emptyList()),
        settleSchedule = c.strOrNull("settle_schedule") ?: "manual",
        settleDayOfMonth = c.getColumnIndex("settle_day_of_month").let { if (it >= 0 && !c.isNull(it)) c.getInt(it) else 1 },
        settleNextDueDate = c.strOrNull("settle_next_due_date"),
        autoArchiveAtEnd = c.getColumnIndex("auto_archive_at_end").let { if (it >= 0 && !c.isNull(it)) c.getInt(it) != 0 else false },
        walletOutOverrideId = c.strOrNull("wallet_out_override_id"),
        walletInOverrideId = c.strOrNull("wallet_in_override_id"),
        archivedAt = c.strOrNull("archived_at"),
        endPromptDismissed = c.getColumnIndex("end_prompt_dismissed").let { if (it >= 0 && !c.isNull(it)) c.getInt(it) != 0 else false },
    )

    private fun groupValues(row: GroupRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("name", row.name)
        put("description", row.description)
        put("default_currency", row.defaultCurrency)
        put("invite_code", row.inviteCode)
        put("member_user_ids_json", localSyncJson.encodeToString(row.memberUserIds))
        put("archived", if (row.archived) 1 else 0)
        put("deleted_at", row.deletedAt)
        put("icon", row.icon)
        put("color", row.color)
        put("simplify_debts", if (row.simplifyDebts) 1 else 0)
        put("updated_at", row.updatedAt)
        put("group_type", row.groupType)
        put("start_date", row.startDate)
        put("end_date", row.endDate)
        put("enabled_chips_json", localSyncJson.encodeToString(row.enabledChips))
        put("settle_schedule", row.settleSchedule)
        put("settle_day_of_month", row.settleDayOfMonth)
        put("settle_next_due_date", row.settleNextDueDate)
        put("auto_archive_at_end", if (row.autoArchiveAtEnd) 1 else 0)
        put("wallet_out_override_id", row.walletOutOverrideId)
        put("wallet_in_override_id", row.walletInOverrideId)
        put("archived_at", row.archivedAt)
        put("end_prompt_dismissed", if (row.endPromptDismissed) 1 else 0)
    }

    private fun cursorToMember(c: Cursor) = GroupMemberRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        groupId = c.getString(c.getColumnIndexOrThrow("group_id")),
        userId = c.strOrNull("user_id"),
        displayName = c.getString(c.getColumnIndexOrThrow("display_name")),
        status = c.getString(c.getColumnIndexOrThrow("status")),
        role = c.getString(c.getColumnIndexOrThrow("role")),
        updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
    )

    private fun memberValues(row: GroupMemberRow) = ContentValues().apply {
        put("id", row.id)
        put("group_id", row.groupId)
        put("user_id", row.userId)
        put("display_name", row.displayName)
        put("status", row.status)
        put("role", row.role)
        put("updated_at", row.updatedAt)
    }

    suspend fun listGroups(userId: String): List<GroupRow> = withContext(Dispatchers.IO) {
        val all = queryList("SELECT * FROM groups", emptyArray(), ::cursorToGroup)
        val memberGids = queryList(
            "SELECT DISTINCT group_id FROM group_members WHERE user_id = ? AND status != 'removed'",
            arrayOf(userId),
        ) { it.getString(0) }.toSet()
        all.filter { it.userId == userId || userId in it.memberUserIds || it.id in memberGids }
    }

    suspend fun upsertGroup(row: GroupRow, initialAdmin: GroupMemberRow?) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("groups", null, groupValues(row), SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "groups", row.id, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
            if (initialAdmin != null) {
                db.insertWithOnConflict("group_members", null, memberValues(initialAdmin), SQLiteDatabase.CONFLICT_REPLACE)
                enqueueDual(db, "group_members", initialAdmin.id, "upsert", localSyncJson.encodeToString(initialAdmin), "state_snapshot", null)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun listGroupMembers(groupIds: List<String>): List<GroupMemberRow> = withContext(Dispatchers.IO) {
        if (groupIds.isEmpty()) return@withContext emptyList()
        val placeholders = groupIds.joinToString(",") { "?" }
        queryList("SELECT * FROM group_members WHERE group_id IN ($placeholders)", groupIds.toTypedArray(), ::cursorToMember)
    }

    suspend fun upsertGroupMember(row: GroupMemberRow) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            if (row.userId != null) {
                db.delete("group_members", "group_id = ? AND user_id = ? AND id != ?", arrayOf(row.groupId, row.userId, row.id))
            }
            db.insertWithOnConflict("group_members", null, memberValues(row), SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "group_members", row.id, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun listGroupMemberMaps(userId: String): List<GroupMemberLocalMapRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM group_member_local_map WHERE owner_user_id = ?", arrayOf(userId)) { c ->
            GroupMemberLocalMapRow(
                groupMemberId = c.getString(c.getColumnIndexOrThrow("group_member_id")),
                ownerUserId = c.getString(c.getColumnIndexOrThrow("owner_user_id")),
                localContactId = c.getString(c.getColumnIndexOrThrow("local_contact_id")),
                updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
            )
        }
    }

    suspend fun upsertGroupMemberMap(row: GroupMemberLocalMapRow) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        val cv = ContentValues().apply {
            put("group_member_id", row.groupMemberId)
            put("owner_user_id", row.ownerUserId)
            put("local_contact_id", row.localContactId)
            put("updated_at", row.updatedAt)
        }
        db.beginTransaction()
        try {
            db.insertWithOnConflict("group_member_local_map", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "group_member_local_map", "${row.groupMemberId}_${row.ownerUserId}", "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun listGroupInvitations(groupId: String): List<GroupMemberInvitationRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM group_member_invitations WHERE group_id = ?", arrayOf(groupId)) { c ->
            GroupMemberInvitationRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                groupId = c.getString(c.getColumnIndexOrThrow("group_id")),
                groupMemberId = c.getString(c.getColumnIndexOrThrow("group_member_id")),
                claimTokenHash = c.getString(c.getColumnIndexOrThrow("claim_token_hash")),
                invitedEmail = c.strOrNull("invited_email"),
                invitedUserId = c.strOrNull("invited_user_id"),
                expiresAt = c.getString(c.getColumnIndexOrThrow("expires_at")),
                consumedAt = c.strOrNull("consumed_at"),
                createdByUserId = c.getString(c.getColumnIndexOrThrow("created_by_user_id")),
            )
        }
    }

    suspend fun insertGroupInvitation(row: GroupMemberInvitationRow) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        val cv = ContentValues().apply {
            put("id", row.id)
            put("group_id", row.groupId)
            put("group_member_id", row.groupMemberId)
            put("claim_token_hash", row.claimTokenHash)
            put("invited_email", row.invitedEmail)
            put("invited_user_id", row.invitedUserId)
            put("expires_at", row.expiresAt)
            put("consumed_at", row.consumedAt)
            put("created_by_user_id", row.createdByUserId)
        }
        db.beginTransaction()
        try {
            db.insertWithOnConflict("group_member_invitations", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "group_member_invitations", row.id, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    suspend fun claimGroupPlaceholder(
        groupId: String,
        groupMemberId: String,
        claimUserId: String,
        displayName: String,
        tokenHash: String?,
        nowIso: String,
    ): GroupMemberRow = withContext(Dispatchers.IO) {
        val target = queryList("SELECT * FROM group_members WHERE id = ? AND group_id = ? LIMIT 1", arrayOf(groupMemberId, groupId), ::cursorToMember)
            .firstOrNull() ?: throw IllegalArgumentException("Group placeholder member not found")
        require(target.status == "placeholder" && target.userId == null) { "This member slot has already been claimed" }
        val existingUser = queryList("SELECT * FROM group_members WHERE group_id = ? AND user_id = ? AND status = 'active' LIMIT 1", arrayOf(groupId, claimUserId), ::cursorToMember)
        require(existingUser.isEmpty()) { "You are already a member of this group" }
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val openInvites = listGroupInvitations(groupId).filter {
                it.groupMemberId == groupMemberId && it.consumedAt == null
            }
            if (tokenHash != null) {
                val inv = openInvites.firstOrNull { it.claimTokenHash == tokenHash }
                    ?: throw IllegalArgumentException("Invalid or already used claim token")
                require(inv.expiresAt >= nowIso) { "Claim invitation has expired" }
                val cv = ContentValues().apply { put("consumed_at", nowIso) }
                db.update("group_member_invitations", cv, "id = ?", arrayOf(inv.id))
            } else if (openInvites.isNotEmpty()) {
                throw IllegalArgumentException("A claim token is required to claim this member slot")
            }
            val claimed = target.copy(
                userId = claimUserId,
                displayName = displayName.ifBlank { target.displayName },
                status = "active",
                updatedAt = nowIso,
            )
            db.insertWithOnConflict("group_members", null, memberValues(claimed), SQLiteDatabase.CONFLICT_REPLACE)
            val sCv = ContentValues().apply { put("user_id", claimUserId) }
            db.update("split_shares", sCv, "group_id = ? AND group_member_id = ? AND user_id IS NULL", arrayOf(groupId, groupMemberId))

            val g = queryList("SELECT * FROM groups WHERE id = ? LIMIT 1", arrayOf(groupId), ::cursorToGroup).firstOrNull()
            if (g != null && claimUserId !in g.memberUserIds) {
                val updatedG = g.copy(memberUserIds = g.memberUserIds + claimUserId, updatedAt = nowIso)
                db.insertWithOnConflict("groups", null, groupValues(updatedG), SQLiteDatabase.CONFLICT_REPLACE)
            }
            val rpcPayload = buildJsonObject {
                put("p_group_id", groupId)
                put("p_group_member_id", groupMemberId)
                put("p_display_name", claimed.displayName)
                if (tokenHash != null) put("p_claim_token_hash", tokenHash) else put("p_claim_token_hash", JsonPrimitive(null as String?))
            }.toString()
            enqueueDual(
                db,
                "rpc_claim_group_member",
                groupMemberId,
                "rpc",
                rpcPayload,
                "rpc_command",
                "claim_${groupMemberId}_${claimUserId}_$nowIso",
            )
            db.setTransactionSuccessful()
            claimed
        } finally {
            db.endTransaction()
        }
    }

    private fun cursorToSplitExpense(c: Cursor) = SplitExpenseRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        groupId = c.getString(c.getColumnIndexOrThrow("group_id")),
        payerUserId = c.strOrNull("payer_user_id"),
        title = c.getString(c.getColumnIndexOrThrow("title")),
        amount = c.getDouble(c.getColumnIndexOrThrow("amount")),
        currency = c.getString(c.getColumnIndexOrThrow("currency")),
        date = c.getString(c.getColumnIndexOrThrow("date")),
        splitRule = c.getString(c.getColumnIndexOrThrow("split_rule")),
        deletedAt = c.strOrNull("deleted_at"),
        fxRateToUsd = c.longOrNull("fx_rate_to_usd")?.toDouble() ?: if (c.isNull(c.getColumnIndexOrThrow("fx_rate_to_usd"))) null else c.getDouble(c.getColumnIndexOrThrow("fx_rate_to_usd")),
        notes = c.strOrNull("notes"),
        categoryId = c.strOrNull("category_id"),
        amountMinor = c.longOrNull("amount_minor"),
        updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
    )

    private fun expenseValues(row: SplitExpenseRow) = ContentValues().apply {
        put("id", row.id)
        put("group_id", row.groupId)
        put("payer_user_id", row.payerUserId)
        put("title", row.title)
        put("amount", row.amount)
        put("amount_minor", row.amountMinor ?: CurrencySpec.toMinorUnits(row.amount, row.currency))
        put("currency", row.currency)
        put("date", row.date)
        put("split_rule", row.splitRule)
        put("deleted_at", row.deletedAt)
        if (row.fxRateToUsd != null) put("fx_rate_to_usd", row.fxRateToUsd) else putNull("fx_rate_to_usd")
        put("notes", row.notes)
        put("category_id", row.categoryId)
        put("updated_at", row.updatedAt)
    }

    private fun cursorToSplitShare(c: Cursor) = SplitShareRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        splitExpenseId = c.getString(c.getColumnIndexOrThrow("split_expense_id")),
        groupId = c.getString(c.getColumnIndexOrThrow("group_id")),
        userId = c.strOrNull("user_id"),
        contactId = c.strOrNull("contact_id"),
        shareAmount = c.getDouble(c.getColumnIndexOrThrow("share_amount")),
        paidAmount = c.getDouble(c.getColumnIndexOrThrow("paid_amount")),
        currency = c.getString(c.getColumnIndexOrThrow("currency")),
        groupMemberId = c.strOrNull("group_member_id"),
        shareAmountMinor = c.longOrNull("share_amount_minor"),
        paidAmountMinor = c.longOrNull("paid_amount_minor"),
    )

    private fun shareValues(row: SplitShareRow) = ContentValues().apply {
        put("id", row.id)
        put("split_expense_id", row.splitExpenseId)
        put("group_id", row.groupId)
        put("user_id", row.userId)
        put("contact_id", row.contactId)
        put("group_member_id", row.groupMemberId)
        put("share_amount", row.shareAmount)
        put("share_amount_minor", row.shareAmountMinor ?: CurrencySpec.toMinorUnits(row.shareAmount, row.currency))
        put("paid_amount", row.paidAmount)
        put("paid_amount_minor", row.paidAmountMinor ?: CurrencySpec.toMinorUnits(row.paidAmount, row.currency))
        put("currency", row.currency)
    }

    suspend fun listSplitExpenses(groupIds: List<String>): List<SplitExpenseRow> = withContext(Dispatchers.IO) {
        if (groupIds.isEmpty()) return@withContext emptyList()
        val p = groupIds.joinToString(",") { "?" }
        queryList("SELECT * FROM split_expenses WHERE group_id IN ($p) ORDER BY date DESC", groupIds.toTypedArray(), ::cursorToSplitExpense)
    }

    suspend fun listSplitShares(groupIds: List<String>): List<SplitShareRow> = withContext(Dispatchers.IO) {
        if (groupIds.isEmpty()) return@withContext emptyList()
        val p = groupIds.joinToString(",") { "?" }
        queryList("SELECT * FROM split_shares WHERE group_id IN ($p)", groupIds.toTypedArray(), ::cursorToSplitShare)
    }

    suspend fun saveSplitExpenseWithShares(expense: SplitExpenseRow, shares: List<SplitShareRow>, isUpdate: Boolean) =
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict("split_expenses", null, expenseValues(expense), SQLiteDatabase.CONFLICT_REPLACE)
                db.delete("split_shares", "split_expense_id = ?", arrayOf(expense.id))
                shares.forEach { db.insertWithOnConflict("split_shares", null, shareValues(it), SQLiteDatabase.CONFLICT_REPLACE) }
                val payload = """{"expense":${localSyncJson.encodeToString(expense)},"shares":${localSyncJson.encodeToString(shares)}}"""
                enqueueDual(db, "rpc_save_split_expense", expense.id, "rpc", payload, "rpc_command", "${expense.id}_${expense.updatedAt}_${if (isUpdate) "upd" else "ins"}")
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

    suspend fun softDeleteSplitExpense(userId: String, expenseId: String, deletedAt: String) = withContext(Dispatchers.IO) {
        val cur = queryList("SELECT * FROM split_expenses WHERE id = ? LIMIT 1", arrayOf(expenseId), ::cursorToSplitExpense).firstOrNull()
            ?: return@withContext
        val updated = cur.copy(deletedAt = deletedAt, updatedAt = deletedAt)
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("split_expenses", null, expenseValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "split_expenses", expenseId, "upsert", localSyncJson.encodeToString(updated), "state_snapshot", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        insertGroupActivity(userId, cur.groupId, "split_expense_deleted", "Deleted group expense ${cur.title}", "split_expense", expenseId)
    }

    suspend fun restoreSplitExpense(userId: String, expenseId: String) = withContext(Dispatchers.IO) {
        val cur = queryList("SELECT * FROM split_expenses WHERE id = ? LIMIT 1", arrayOf(expenseId), ::cursorToSplitExpense).firstOrNull()
            ?: return@withContext
        val updated = cur.copy(deletedAt = null, updatedAt = java.time.Instant.now().toString())
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("split_expenses", null, expenseValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "split_expenses", expenseId, "upsert", localSyncJson.encodeToString(updated), "state_snapshot", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        insertGroupActivity(userId, cur.groupId, "split_expense_restored", "Restored group expense ${cur.title}", "split_expense", expenseId)
    }

    private fun cursorToSettlement(c: Cursor) = SettlementRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        groupId = c.getString(c.getColumnIndexOrThrow("group_id")),
        fromUserId = c.getString(c.getColumnIndexOrThrow("from_user_id")),
        toUserId = c.getString(c.getColumnIndexOrThrow("to_user_id")),
        amount = c.getDouble(c.getColumnIndexOrThrow("amount")),
        currency = c.getString(c.getColumnIndexOrThrow("currency")),
        date = c.getString(c.getColumnIndexOrThrow("date")),
        fromMemberId = c.strOrNull("from_member_id"),
        toMemberId = c.strOrNull("to_member_id"),
        amountMinor = c.longOrNull("amount_minor"),
        method = c.getString(c.getColumnIndexOrThrow("method")),
        notes = c.strOrNull("notes"),
        settlementBatchId = c.strOrNull("settlement_batch_id"),
        deletedAt = c.strOrNull("deleted_at"),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
    )

    private fun settlementValues(row: SettlementRow) = ContentValues().apply {
        put("id", row.id)
        put("group_id", row.groupId)
        put("from_user_id", row.fromUserId)
        put("to_user_id", row.toUserId)
        put("from_member_id", row.fromMemberId)
        put("to_member_id", row.toMemberId)
        put("amount", row.amount)
        put("amount_minor", row.amountMinor ?: CurrencySpec.toMinorUnits(row.amount, row.currency))
        put("currency", row.currency)
        put("date", row.date)
        put("method", row.method)
        put("notes", row.notes)
        put("settlement_batch_id", row.settlementBatchId)
        put("deleted_at", row.deletedAt)
        put("user_id", row.userId)
    }

    suspend fun listSettlements(groupIds: List<String>): List<SettlementRow> = withContext(Dispatchers.IO) {
        if (groupIds.isEmpty()) return@withContext emptyList()
        val p = groupIds.joinToString(",") { "?" }
        queryList("SELECT * FROM settlements WHERE group_id IN ($p) AND deleted_at IS NULL ORDER BY date DESC", groupIds.toTypedArray(), ::cursorToSettlement)
    }

    suspend fun insertSettlement(row: SettlementRow): SettlementRow = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("settlements", null, settlementValues(row), SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "settlements", row.id, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        row
    }

    suspend fun softDeleteSettlement(id: String, deletedAt: String) = withContext(Dispatchers.IO) {
        val cur = queryList("SELECT * FROM settlements WHERE id = ? LIMIT 1", arrayOf(id), ::cursorToSettlement).firstOrNull() ?: return@withContext
        val updated = cur.copy(deletedAt = deletedAt)
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("settlements", null, settlementValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "settlements", id, "upsert", localSyncJson.encodeToString(updated), "state_snapshot", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        insertGroupActivity(cur.userId, cur.groupId, "settlement_deleted", "Deleted a payment (${cur.currency} ${cur.amount})", "settlement", id)
    }

    suspend fun restoreSettlement(userId: String, id: String) = withContext(Dispatchers.IO) {
        val cur = queryList("SELECT * FROM settlements WHERE id = ? LIMIT 1", arrayOf(id), ::cursorToSettlement).firstOrNull() ?: return@withContext
        val updated = cur.copy(deletedAt = null)
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("settlements", null, settlementValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "settlements", id, "upsert", localSyncJson.encodeToString(updated), "state_snapshot", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        insertGroupActivity(userId, cur.groupId, "settlement_restored", "Restored a payment (${cur.currency} ${cur.amount})", "settlement", id)
    }

    suspend fun upsertGroupBundleFromCloud(
        groups: List<GroupRow>,
        members: List<GroupMemberRow>,
        expenses: List<SplitExpenseRow>,
        shares: List<SplitShareRow>,
        settlements: List<SettlementRow>,
    ) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            groups.forEach { db.insertWithOnConflict("groups", null, groupValues(it), SQLiteDatabase.CONFLICT_REPLACE) }
            members.forEach { db.insertWithOnConflict("group_members", null, memberValues(it), SQLiteDatabase.CONFLICT_REPLACE) }
            expenses.forEach { db.insertWithOnConflict("split_expenses", null, expenseValues(it), SQLiteDatabase.CONFLICT_REPLACE) }
            shares.forEach { db.insertWithOnConflict("split_shares", null, shareValues(it), SQLiteDatabase.CONFLICT_REPLACE) }
            settlements.forEach { db.insertWithOnConflict("settlements", null, settlementValues(it), SQLiteDatabase.CONFLICT_REPLACE) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ── 3-Tier Cross-Settlement Batches ───────────────────────────────────────────────────────

    suspend fun listSettlementBatches(userId: String): List<SettlementBatchRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM settlement_batches WHERE user_id = ? ORDER BY created_at DESC", arrayOf(userId)) { c ->
            SettlementBatchRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                idempotencyKey = c.getString(c.getColumnIndexOrThrow("idempotency_key")),
                userId = c.getString(c.getColumnIndexOrThrow("user_id")),
                status = c.getString(c.getColumnIndexOrThrow("status")),
                date = c.getString(c.getColumnIndexOrThrow("date")),
                notes = c.strOrNull("notes"),
                deletedAt = c.strOrNull("deleted_at"),
                createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
                updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
            )
        }
    }

    suspend fun listPaymentLegs(batchIds: List<String>): List<PaymentLegRow> = withContext(Dispatchers.IO) {
        if (batchIds.isEmpty()) return@withContext emptyList()
        val p = batchIds.joinToString(",") { "?" }
        queryList("SELECT * FROM payment_legs WHERE batch_id IN ($p)", batchIds.toTypedArray()) { c ->
            PaymentLegRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                batchId = c.getString(c.getColumnIndexOrThrow("batch_id")),
                payerRef = c.getString(c.getColumnIndexOrThrow("payer_ref")),
                payeeRef = c.getString(c.getColumnIndexOrThrow("payee_ref")),
                sourceAmountMinor = c.getLong(c.getColumnIndexOrThrow("source_amount_minor")),
                sourceCurrency = c.getString(c.getColumnIndexOrThrow("source_currency")),
                targetAmountMinor = c.getLong(c.getColumnIndexOrThrow("target_amount_minor")),
                targetCurrency = c.getString(c.getColumnIndexOrThrow("target_currency")),
                fxRate = c.getString(c.getColumnIndexOrThrow("fx_rate")),
                fxDirection = c.getString(c.getColumnIndexOrThrow("fx_direction")),
                conversionDate = c.getString(c.getColumnIndexOrThrow("conversion_date")),
                fxFeeMinor = c.getLong(c.getColumnIndexOrThrow("fx_fee_minor")),
                feeCurrency = c.strOrNull("fee_currency"),
                method = c.getString(c.getColumnIndexOrThrow("method")),
                remainderMinor = c.getLong(c.getColumnIndexOrThrow("remainder_minor")),
                remainderPolicy = c.getString(c.getColumnIndexOrThrow("remainder_policy")),
            )
        }
    }

    suspend fun listPaymentLegPrivateMeta(userId: String): List<PaymentLegPrivateMetaRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM payment_leg_private_meta WHERE owner_user_id = ?", arrayOf(userId)) { c ->
            PaymentLegPrivateMetaRow(
                legId = c.getString(c.getColumnIndexOrThrow("leg_id")),
                ownerUserId = c.getString(c.getColumnIndexOrThrow("owner_user_id")),
                accountId = c.strOrNull("account_id"),
                walletTxId = c.strOrNull("wallet_tx_id"),
                privateNotes = c.strOrNull("private_notes"),
                updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
            )
        }
    }

    suspend fun listSettlementAllocations(legIds: List<String>): List<SettlementAllocationRow> = withContext(Dispatchers.IO) {
        if (legIds.isEmpty()) return@withContext emptyList()
        val p = legIds.joinToString(",") { "?" }
        queryList("SELECT * FROM settlement_allocations WHERE leg_id IN ($p)", legIds.toTypedArray()) { c ->
            SettlementAllocationRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                legId = c.getString(c.getColumnIndexOrThrow("leg_id")),
                targetLedgerEntryId = c.strOrNull("target_ledger_entry_id"),
                targetGroupId = c.strOrNull("target_group_id"),
                allocatedAmountMinor = c.getLong(c.getColumnIndexOrThrow("allocated_amount_minor")),
                createdLedgerEntryId = c.strOrNull("created_ledger_entry_id"),
                createdSettlementId = c.strOrNull("created_settlement_id"),
            )
        }
    }

    suspend fun applyCrossSettlementBatch(
        batch: SettlementBatchRow,
        legs: List<PaymentLegRow>,
        legPrivateMetas: List<PaymentLegPrivateMetaRow>,
        allocations: List<SettlementAllocationRow>,
        createdLedgerEntries: List<LedgerEntryInsert>,
        createdGroupSettlements: List<SettlementRow>,
        createdWalletEntries: List<TransactionInsert>,
    ): SettlementBatchRow = withContext(Dispatchers.IO) {
        listSettlementBatches(batch.userId).firstOrNull { it.idempotencyKey == batch.idempotencyKey }?.let { return@withContext it }
        for (leg in legs) {
            val legSum = allocations.filter { it.legId == leg.id }.sumOf { it.allocatedAmountMinor }
            require(legSum <= leg.targetAmountMinor) {
                "Allocation sum ($legSum) exceeds leg target (${leg.targetAmountMinor})"
            }
        }
        val now = nowIso()
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val bCv = ContentValues().apply {
                put("id", batch.id)
                put("idempotency_key", batch.idempotencyKey)
                put("user_id", batch.userId)
                put("status", batch.status)
                put("date", batch.date)
                put("notes", batch.notes)
                put("deleted_at", batch.deletedAt)
                put("created_at", batch.createdAt.ifBlank { now })
                put("updated_at", batch.updatedAt.ifBlank { now })
            }
            db.insertWithOnConflict("settlement_batches", null, bCv, SQLiteDatabase.CONFLICT_REPLACE)
            legs.forEach { leg ->
                val lCv = ContentValues().apply {
                    put("id", leg.id)
                    put("batch_id", leg.batchId)
                    put("payer_ref", leg.payerRef)
                    put("payee_ref", leg.payeeRef)
                    put("source_amount_minor", leg.sourceAmountMinor)
                    put("source_currency", leg.sourceCurrency)
                    put("target_amount_minor", leg.targetAmountMinor)
                    put("target_currency", leg.targetCurrency)
                    put("fx_rate", leg.fxRate)
                    put("fx_direction", leg.fxDirection)
                    put("conversion_date", leg.conversionDate)
                    put("fx_fee_minor", leg.fxFeeMinor)
                    put("fee_currency", leg.feeCurrency)
                    put("method", leg.method)
                    put("remainder_minor", leg.remainderMinor)
                    put("remainder_policy", leg.remainderPolicy)
                }
                db.insertWithOnConflict("payment_legs", null, lCv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            legPrivateMetas.forEach { pm ->
                val pCv = ContentValues().apply {
                    put("leg_id", pm.legId)
                    put("owner_user_id", pm.ownerUserId)
                    put("account_id", pm.accountId)
                    put("wallet_tx_id", pm.walletTxId)
                    put("private_notes", pm.privateNotes)
                    put("updated_at", pm.updatedAt)
                }
                db.insertWithOnConflict("payment_leg_private_meta", null, pCv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            val resolvedAllocs = allocations.toMutableList()
            for (ins in createdLedgerEntries) {
                val tx = TransactionRow(
                    id = newId(),
                    userId = ins.userId,
                    amount = ins.amount,
                    amountMinor = ins.amountMinor ?: CurrencySpec.toMinorUnits(ins.amount, ins.currency),
                    direction = ins.direction,
                    source = "ledger",
                    accountId = ins.accountId,
                    contactId = ins.contactId,
                    currency = ins.currency,
                    fxRateToUsd = ins.fxRateToUsd,
                    date = ins.date,
                    description = ins.description,
                    notes = ins.notes,
                    creditorUserId = ins.creditorUserId,
                    debtorUserId = ins.debtorUserId,
                    contactLinkId = ins.contactLinkId,
                    sharingScope = ins.sharingScope,
                    settlementBatchId = batch.id,
                    createdAt = now,
                    updatedAt = now,
                )
                db.insertWithOnConflict("ledger_entries", null, txValues(tx), SQLiteDatabase.CONFLICT_REPLACE)
                val aIdx = resolvedAllocs.indexOfFirst { it.targetLedgerEntryId != null && it.createdLedgerEntryId == null }
                if (aIdx >= 0) resolvedAllocs[aIdx] = resolvedAllocs[aIdx].copy(createdLedgerEntryId = tx.id)
            }
            for (gs in createdGroupSettlements) {
                db.insertWithOnConflict("settlements", null, settlementValues(gs.copy(settlementBatchId = batch.id)), SQLiteDatabase.CONFLICT_REPLACE)
            }
            for (wt in createdWalletEntries) {
                val tx = TransactionRow(
                    id = newId(),
                    userId = wt.userId,
                    amount = wt.amount,
                    amountMinor = CurrencySpec.toMinorUnits(wt.amount, wt.currency),
                    direction = wt.direction,
                    source = wt.source,
                    accountId = wt.accountId,
                    categoryId = wt.categoryId,
                    transferPairId = wt.transferPairId,
                    currency = wt.currency,
                    fxRateToUsd = wt.fxRateToUsd,
                    date = wt.date,
                    description = wt.description,
                    notes = wt.notes,
                    metadata = wt.metadata,
                    settlementBatchId = batch.id,
                    createdAt = now,
                    updatedAt = now,
                )
                db.insertWithOnConflict("ledger_entries", null, txValues(tx), SQLiteDatabase.CONFLICT_REPLACE)
            }
            resolvedAllocs.forEach { al ->
                val aCv = ContentValues().apply {
                    put("id", al.id)
                    put("leg_id", al.legId)
                    put("target_ledger_entry_id", al.targetLedgerEntryId)
                    put("target_group_id", al.targetGroupId)
                    put("allocated_amount_minor", al.allocatedAmountMinor)
                    put("created_ledger_entry_id", al.createdLedgerEntryId)
                    put("created_settlement_id", al.createdSettlementId)
                }
                db.insertWithOnConflict("settlement_allocations", null, aCv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            enqueueDual(db, "rpc_apply_cross_settlement_batch", batch.id, "rpc", localSyncJson.encodeToString(batch), "rpc_command", batch.idempotencyKey)
            db.setTransactionSuccessful()
            batch
        } finally {
            db.endTransaction()
        }
    }

    suspend fun revertCrossSettlementBatch(userId: String, batchId: String, nowIso: String) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val bCv = ContentValues().apply {
                put("status", "reverted")
                put("deleted_at", nowIso)
                put("updated_at", nowIso)
            }
            db.update("settlement_batches", bCv, "id = ? AND user_id = ?", arrayOf(batchId, userId))

            val affectedTx = queryList("SELECT * FROM ledger_entries WHERE settlement_batch_id = ? AND user_id = ?", arrayOf(batchId, userId), cursorToTx)
            affectedTx.forEach { tx ->
                val del = tx.copy(deletedAt = nowIso, updatedAt = nowIso)
                db.insertWithOnConflict("ledger_entries", null, txValues(del), SQLiteDatabase.CONFLICT_REPLACE)
                enqueueDual(db, "ledger_entries", tx.id, "upsert", localSyncJson.encodeToString(del), "state_snapshot", null)
            }

            val affectedSt = queryList("SELECT * FROM settlements WHERE settlement_batch_id = ?", arrayOf(batchId), ::cursorToSettlement)
            affectedSt.forEach { st ->
                val del = st.copy(deletedAt = nowIso)
                db.insertWithOnConflict("settlements", null, settlementValues(del), SQLiteDatabase.CONFLICT_REPLACE)
                enqueueDual(db, "settlements", st.id, "upsert", localSyncJson.encodeToString(del), "state_snapshot", null)
            }
            enqueueDual(db, "settlement_batches", batchId, "upsert", """{"id":"$batchId","status":"reverted"}""", "rpc_command", "${batchId}_revert_$nowIso")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ── Shared Comments, Notifications & Group Activity ────────────────────────────────────────

    suspend fun listSharedComments(entityType: String, entityId: String): List<SharedCommentRow> = withContext(Dispatchers.IO) {
        queryList(
            "SELECT * FROM shared_comments WHERE entity_type = ? AND entity_id = ? ORDER BY created_at ASC",
            arrayOf(entityType, entityId),
        ) { c ->
            SharedCommentRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                entityType = c.getString(c.getColumnIndexOrThrow("entity_type")),
                entityId = c.getString(c.getColumnIndexOrThrow("entity_id")),
                groupId = c.strOrNull("group_id"),
                authorUserId = c.getString(c.getColumnIndexOrThrow("author_user_id")),
                authorName = c.getString(c.getColumnIndexOrThrow("author_name")),
                kind = c.getString(c.getColumnIndexOrThrow("kind")),
                body = c.getString(c.getColumnIndexOrThrow("body")),
                createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
            )
        }
    }

    suspend fun insertSharedComment(row: SharedCommentRow): SharedCommentRow = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        val cv = ContentValues().apply {
            put("id", row.id)
            put("entity_type", row.entityType)
            put("entity_id", row.entityId)
            put("group_id", row.groupId)
            put("author_user_id", row.authorUserId)
            put("author_name", row.authorName)
            put("kind", row.kind)
            put("body", row.body)
            put("created_at", row.createdAt)
        }
        db.beginTransaction()
        try {
            db.insertWithOnConflict("shared_comments", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            enqueueDual(db, "shared_comments", row.id, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        row
    }

    suspend fun upsertNotification(row: NotificationRow) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("user_id", row.userId)
            put("group_id", row.groupId)
            put("kind", row.kind)
            put("title", row.title)
            put("body", row.body)
            put("entity_type", row.entityType)
            put("entity_id", row.entityId)
            put("read_at", row.readAt)
            put("created_at", row.createdAt)
        }
        helper.writableDatabase.insertWithOnConflict("notifications", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    suspend fun insertGroupActivity(
        userId: String,
        groupId: String?,
        kind: String,
        summary: String,
        entityType: String?,
        entityId: String?,
    ) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", newId())
            put("user_id", userId)
            put("kind", kind)
            put("summary", summary)
            put("created_at", nowIso())
            put("group_id", groupId)
            put("entity_type", entityType)
            put("entity_id", entityId)
        }
        helper.writableDatabase.insertWithOnConflict("activity_events", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    // ── Non-Enqueuing Cloud Pull Upserts ──────────────────────────────────────────────────────

    suspend fun upsertContactLinkFromCloud(row: ContactLinkRow) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("requester_user_id", row.requesterUserId)
            put("target_user_id", row.targetUserId)
            put("status", row.status)
            put("created_at", row.createdAt)
            put("accepted_at", row.acceptedAt)
            put("archived_at", row.archivedAt)
            put("updated_at", row.updatedAt)
        }
        helper.writableDatabase.insertWithOnConflict("contact_links", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    suspend fun upsertContactLinkMapFromCloud(row: ContactLinkLocalMapRow) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("contact_link_id", row.contactLinkId)
            put("owner_user_id", row.ownerUserId)
            put("local_contact_id", row.localContactId)
            put("updated_at", row.updatedAt)
        }
        helper.writableDatabase.insertWithOnConflict("contact_link_local_map", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    suspend fun upsertContactInvitationFromCloud(row: ContactInvitationRow) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("contact_link_id", row.contactLinkId)
            put("requester_user_id", row.requesterUserId)
            put("invited_email", row.invitedEmail)
            put("invite_code", row.inviteCode)
            put("status", row.status)
            put("expires_at", row.expiresAt)
            put("created_at", row.createdAt)
        }
        helper.writableDatabase.insertWithOnConflict("contact_invitations", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    suspend fun upsertSharingConsentFromCloud(row: LedgerSharingConsentRow) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("contact_link_id", row.contactLinkId)
            put("consented_by_user_id", row.consentedByUserId)
            put("scope", row.scope)
            put("selected_entry_ids_json", localSyncJson.encodeToString(row.selectedEntryIds))
            put("policy_version", row.policyVersion)
            put("both_consented", if (row.bothConsented) 1 else 0)
            put("consented_at", row.consentedAt)
        }
        helper.writableDatabase.insertWithOnConflict("ledger_sharing_consents", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    suspend fun upsertCorrectionProposalFromCloud(row: LedgerCorrectionProposalRow) = withContext(Dispatchers.IO) {
        helper.writableDatabase.insertWithOnConflict("ledger_correction_proposals", null, proposalValues(row), SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    suspend fun upsertGroupMemberMapFromCloud(row: GroupMemberLocalMapRow) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("group_member_id", row.groupMemberId)
            put("owner_user_id", row.ownerUserId)
            put("local_contact_id", row.localContactId)
            put("updated_at", row.updatedAt)
        }
        helper.writableDatabase.insertWithOnConflict("group_member_local_map", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    suspend fun upsertGroupInvitationFromCloud(row: GroupMemberInvitationRow) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("group_id", row.groupId)
            put("group_member_id", row.groupMemberId)
            put("claim_token_hash", row.claimTokenHash)
            put("invited_email", row.invitedEmail)
            put("invited_user_id", row.invitedUserId)
            put("expires_at", row.expiresAt)
            put("consumed_at", row.consumedAt)
            put("created_by_user_id", row.createdByUserId)
        }
        helper.writableDatabase.insertWithOnConflict("group_member_invitations", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    suspend fun upsertSharedCommentFromCloud(row: SharedCommentRow) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", row.id)
            put("entity_type", row.entityType)
            put("entity_id", row.entityId)
            put("group_id", row.groupId)
            put("author_user_id", row.authorUserId)
            put("author_name", row.authorName)
            put("kind", row.kind)
            put("body", row.body)
            put("created_at", row.createdAt)
        }
        helper.writableDatabase.insertWithOnConflict("shared_comments", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    private inline fun <T> queryListDb(db: SQLiteDatabase, sql: String, args: Array<String>, mapper: (Cursor) -> T): List<T> {
        val out = mutableListOf<T>()
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out += mapper(c)
        }
        return out
    }

    /**
     * Adopts all P2P, Group, and Comment columns referencing [LOCAL_USER_ID] into [targetUserId]
     * inside the caller's open SQLite transaction and re-enqueues cloud-ready payloads.
     */
    fun adoptLocalUser(db: SQLiteDatabase, targetUserId: String) {
        fun replaceCol(table: String, col: String) {
            val cv = ContentValues().apply { put(col, targetUserId) }
            db.update(table, cv, "$col = ?", arrayOf(LOCAL_USER_ID))
        }
        replaceCol("contact_links", "requester_user_id")
        replaceCol("contact_links", "target_user_id")
        replaceCol("contact_invitations", "requester_user_id")
        replaceCol("ledger_sharing_consents", "consented_by_user_id")
        replaceCol("ledger_correction_proposals", "proposer_user_id")
        replaceCol("group_member_invitations", "created_by_user_id")
        replaceCol("group_member_invitations", "invited_user_id")
        replaceCol("split_expenses", "payer_user_id")
        replaceCol("split_shares", "user_id")
        replaceCol("settlements", "from_user_id")
        replaceCol("settlements", "to_user_id")
        replaceCol("shared_comments", "author_user_id")

        queryListDb(db, "SELECT * FROM groups", emptyArray(), ::cursorToGroup).forEach { g ->
            val newMembers = g.memberUserIds.map { if (it == LOCAL_USER_ID) targetUserId else it }.distinct()
            if (newMembers != g.memberUserIds) {
                val updated = g.copy(memberUserIds = newMembers)
                db.insertWithOnConflict("groups", null, groupValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
            }
        }

        queryListDb(db, "SELECT * FROM ledger_private_meta WHERE user_id = ?", arrayOf(targetUserId), ::cursorToMeta)
            .forEach { enqueueDual(db, "ledger_private_meta", it.ledgerEntryId, "upsert", localSyncJson.encodeToString(it), "state_snapshot", null) }

        queryListDb(db, "SELECT * FROM contact_links WHERE requester_user_id = ? OR target_user_id = ?", arrayOf(targetUserId, targetUserId)) { c ->
            ContactLinkRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                requesterUserId = c.getString(c.getColumnIndexOrThrow("requester_user_id")),
                targetUserId = c.strOrNull("target_user_id"),
                status = c.getString(c.getColumnIndexOrThrow("status")),
                createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
                acceptedAt = c.strOrNull("accepted_at"),
                archivedAt = c.strOrNull("archived_at"),
                updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
            )
        }.forEach { enqueueDual(db, "contact_links", it.id, "upsert", localSyncJson.encodeToString(it), "state_snapshot", null) }

        queryListDb(db, "SELECT * FROM contact_link_local_map WHERE owner_user_id = ?", arrayOf(targetUserId)) { c ->
            ContactLinkLocalMapRow(
                contactLinkId = c.getString(c.getColumnIndexOrThrow("contact_link_id")),
                ownerUserId = c.getString(c.getColumnIndexOrThrow("owner_user_id")),
                localContactId = c.getString(c.getColumnIndexOrThrow("local_contact_id")),
                updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
            )
        }.forEach { enqueueDual(db, "contact_link_local_map", "${it.contactLinkId}_$targetUserId", "upsert", localSyncJson.encodeToString(it), "state_snapshot", null) }

        queryListDb(db, "SELECT * FROM contact_invitations WHERE requester_user_id = ?", arrayOf(targetUserId)) { c ->
            ContactInvitationRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                contactLinkId = c.getString(c.getColumnIndexOrThrow("contact_link_id")),
                requesterUserId = c.getString(c.getColumnIndexOrThrow("requester_user_id")),
                invitedEmail = c.strOrNull("invited_email"),
                inviteCode = c.getString(c.getColumnIndexOrThrow("invite_code")),
                status = c.getString(c.getColumnIndexOrThrow("status")),
                expiresAt = c.strOrNull("expires_at"),
                createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
            )
        }.forEach { enqueueDual(db, "contact_invitations", it.id, "upsert", localSyncJson.encodeToString(it), "state_snapshot", null) }

        queryListDb(db, "SELECT * FROM ledger_sharing_consents WHERE consented_by_user_id = ?", arrayOf(targetUserId)) { c ->
            val rawIds = c.getString(c.getColumnIndexOrThrow("selected_entry_ids_json"))
            LedgerSharingConsentRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                contactLinkId = c.getString(c.getColumnIndexOrThrow("contact_link_id")),
                consentedByUserId = c.getString(c.getColumnIndexOrThrow("consented_by_user_id")),
                scope = c.getString(c.getColumnIndexOrThrow("scope")),
                selectedEntryIds = runCatching { localSyncJson.decodeFromString<List<String>>(rawIds) }.getOrDefault(emptyList()),
                policyVersion = c.getInt(c.getColumnIndexOrThrow("policy_version")),
                bothConsented = c.getInt(c.getColumnIndexOrThrow("both_consented")) != 0,
                consentedAt = c.getString(c.getColumnIndexOrThrow("consented_at")),
            )
        }.forEach { enqueueDual(db, "ledger_sharing_consents", it.id, "upsert", localSyncJson.encodeToString(it), "state_snapshot", null) }

        queryListDb(db, "SELECT * FROM ledger_correction_proposals WHERE proposer_user_id = ?", arrayOf(targetUserId), ::cursorToProposal)
            .forEach { enqueueDual(db, "ledger_correction_proposals", it.id, "upsert", localSyncJson.encodeToString(it), "state_snapshot", null) }

        val ownedGroups = queryListDb(db, "SELECT * FROM groups WHERE user_id = ?", arrayOf(targetUserId), ::cursorToGroup)
        ownedGroups.forEach { enqueueDual(db, "groups", it.id, "upsert", localSyncJson.encodeToString(it), "state_snapshot", null) }

        queryListDb(db, "SELECT * FROM group_members WHERE user_id = ?", arrayOf(targetUserId), ::cursorToMember)
            .forEach { enqueueDual(db, "group_members", it.id, "upsert", localSyncJson.encodeToString(it), "state_snapshot", null) }

        queryListDb(db, "SELECT * FROM group_member_local_map WHERE owner_user_id = ?", arrayOf(targetUserId)) { c ->
            GroupMemberLocalMapRow(
                groupMemberId = c.getString(c.getColumnIndexOrThrow("group_member_id")),
                ownerUserId = c.getString(c.getColumnIndexOrThrow("owner_user_id")),
                localContactId = c.getString(c.getColumnIndexOrThrow("local_contact_id")),
                updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
            )
        }.forEach { enqueueDual(db, "group_member_local_map", "${it.groupMemberId}_$targetUserId", "upsert", localSyncJson.encodeToString(it), "state_snapshot", null) }

        queryListDb(db, "SELECT * FROM group_member_invitations WHERE created_by_user_id = ? OR invited_user_id = ?", arrayOf(targetUserId, targetUserId)) { c ->
            GroupMemberInvitationRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                groupId = c.getString(c.getColumnIndexOrThrow("group_id")),
                groupMemberId = c.getString(c.getColumnIndexOrThrow("group_member_id")),
                claimTokenHash = c.getString(c.getColumnIndexOrThrow("claim_token_hash")),
                invitedEmail = c.strOrNull("invited_email"),
                invitedUserId = c.strOrNull("invited_user_id"),
                expiresAt = c.getString(c.getColumnIndexOrThrow("expires_at")),
                consumedAt = c.strOrNull("consumed_at"),
                createdByUserId = c.getString(c.getColumnIndexOrThrow("created_by_user_id")),
            )
        }.forEach { enqueueDual(db, "group_member_invitations", it.id, "upsert", localSyncJson.encodeToString(it), "state_snapshot", null) }

        val adoptedExpenses = queryListDb(db, "SELECT * FROM split_expenses WHERE payer_user_id = ?", arrayOf(targetUserId), ::cursorToSplitExpense)
        adoptedExpenses.forEach { exp ->
            val shares = queryListDb(db, "SELECT * FROM split_shares WHERE split_expense_id = ?", arrayOf(exp.id), ::cursorToSplitShare)
            val payload = """{"expense":${localSyncJson.encodeToString(exp)},"shares":${localSyncJson.encodeToString(shares)}}"""
            enqueueDual(db, "rpc_save_split_expense", exp.id, "rpc", payload, "rpc_command", "${exp.id}_${exp.updatedAt}_adopt")
        }

        queryListDb(db, "SELECT * FROM settlements WHERE user_id = ? OR from_user_id = ? OR to_user_id = ?", arrayOf(targetUserId, targetUserId, targetUserId), ::cursorToSettlement)
            .forEach { enqueueDual(db, "settlements", it.id, "upsert", localSyncJson.encodeToString(it), "state_snapshot", null) }

        queryListDb(db, "SELECT * FROM shared_comments WHERE author_user_id = ?", arrayOf(targetUserId)) { c ->
            SharedCommentRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                entityType = c.getString(c.getColumnIndexOrThrow("entity_type")),
                entityId = c.getString(c.getColumnIndexOrThrow("entity_id")),
                groupId = c.strOrNull("group_id"),
                authorUserId = c.getString(c.getColumnIndexOrThrow("author_user_id")),
                authorName = c.getString(c.getColumnIndexOrThrow("author_name")),
                kind = c.getString(c.getColumnIndexOrThrow("kind")),
                body = c.getString(c.getColumnIndexOrThrow("body")),
                createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
            )
        }.forEach { enqueueDual(db, "shared_comments", it.id, "upsert", localSyncJson.encodeToString(it), "state_snapshot", null) }
    }
}

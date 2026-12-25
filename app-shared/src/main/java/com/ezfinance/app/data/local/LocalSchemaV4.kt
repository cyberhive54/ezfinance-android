package com.ezfinance.app.data.local

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.ezfinance.app.domain.CurrencySpec
import java.time.Instant
import java.util.UUID

/**
 * Atomic SQLite v4 schema creation and safe v3 -> v4 data migration.
 *
 * Preserves every existing user record, ID, contact reference, note, receipt, and
 * pending sync_queue item while introducing:
 * - Integer minor units (`amount_minor`) & P2P columns on `ledger_entries`
 * - `ledger_private_meta` for owner-only wallet/category/private note bindings
 * - Dual outbox semantics (`seq`, `op_kind`, `idempotency_key`) on `sync_queue`
 * - Contact linking (`contact_links`, `contact_link_local_map`, `contact_invitations`, `ledger_sharing_consents`)
 * - Counterparty correction proposals (`ledger_correction_proposals`)
 * - Offline-first Groups (`groups`, `group_members`, `group_member_invitations`, `group_member_local_map`, `split_expenses`, `split_shares`, `settlements`)
 * - 3-tier Cross-Settlements (`settlement_batches`, `payment_legs`, `payment_leg_private_meta`, `settlement_allocations`)
 * - `shared_comments` and device-only `local_attachment_state`
 */
object LocalSchemaV4 {

    const val DB_VERSION = 4

    fun createV4TablesAndIndexes(db: SQLiteDatabase) {
        // Ensure upgraded base columns exist before creating indexes referencing them
        ensureBaseV4Columns(db)

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ledger_private_meta (
                ledger_entry_id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                local_contact_id TEXT,
                account_id TEXT,
                transfer_pair_id TEXT,
                category_id TEXT,
                private_notes TEXT,
                reminder_at TEXT,
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_private_meta_user ON ledger_private_meta(user_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS contact_links (
                id TEXT PRIMARY KEY,
                requester_user_id TEXT NOT NULL,
                target_user_id TEXT,
                status TEXT NOT NULL DEFAULT 'pending',
                created_at TEXT NOT NULL DEFAULT '',
                accepted_at TEXT,
                archived_at TEXT,
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS contact_link_local_map (
                contact_link_id TEXT NOT NULL,
                owner_user_id TEXT NOT NULL,
                local_contact_id TEXT NOT NULL,
                updated_at TEXT NOT NULL DEFAULT '',
                PRIMARY KEY (contact_link_id, owner_user_id)
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS contact_invitations (
                id TEXT PRIMARY KEY,
                contact_link_id TEXT NOT NULL,
                requester_user_id TEXT NOT NULL,
                invited_email TEXT,
                invite_code TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'pending',
                expires_at TEXT,
                created_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ledger_sharing_consents (
                id TEXT PRIMARY KEY,
                contact_link_id TEXT NOT NULL,
                consented_by_user_id TEXT NOT NULL,
                scope TEXT NOT NULL DEFAULT 'future_only',
                selected_entry_ids_json TEXT NOT NULL DEFAULT '[]',
                policy_version INTEGER NOT NULL DEFAULT 1,
                both_consented INTEGER NOT NULL DEFAULT 0,
                consented_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ledger_correction_proposals (
                id TEXT PRIMARY KEY,
                ledger_entry_id TEXT NOT NULL,
                proposer_user_id TEXT NOT NULL,
                base_version INTEGER NOT NULL DEFAULT 1,
                proposed_amount_minor INTEGER,
                proposed_currency TEXT,
                proposed_date TEXT,
                proposed_description TEXT,
                reason TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL DEFAULT 'pending',
                reviewed_at TEXT,
                created_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_proposals_entry ON ledger_correction_proposals(ledger_entry_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS groups (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                name TEXT NOT NULL,
                description TEXT,
                default_currency TEXT NOT NULL DEFAULT 'USD',
                invite_code TEXT,
                member_user_ids_json TEXT NOT NULL DEFAULT '[]',
                archived INTEGER NOT NULL DEFAULT 0,
                deleted_at TEXT,
                icon TEXT,
                color TEXT,
                simplify_debts INTEGER NOT NULL DEFAULT 1,
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_members (
                id TEXT PRIMARY KEY,
                group_id TEXT NOT NULL,
                user_id TEXT,
                display_name TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'active',
                role TEXT NOT NULL DEFAULT 'member',
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_group_members_unique_user ON group_members(group_id, user_id) WHERE user_id IS NOT NULL")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_member_invitations (
                id TEXT PRIMARY KEY,
                group_id TEXT NOT NULL,
                group_member_id TEXT NOT NULL,
                claim_token_hash TEXT NOT NULL,
                invited_email TEXT,
                invited_user_id TEXT,
                expires_at TEXT NOT NULL,
                consumed_at TEXT,
                created_by_user_id TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_member_local_map (
                group_member_id TEXT NOT NULL,
                owner_user_id TEXT NOT NULL,
                local_contact_id TEXT NOT NULL,
                updated_at TEXT NOT NULL DEFAULT '',
                PRIMARY KEY (group_member_id, owner_user_id)
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS split_expenses (
                id TEXT PRIMARY KEY,
                group_id TEXT NOT NULL,
                payer_user_id TEXT,
                title TEXT NOT NULL,
                amount REAL NOT NULL,
                amount_minor INTEGER,
                currency TEXT NOT NULL,
                date TEXT NOT NULL,
                split_rule TEXT NOT NULL DEFAULT 'equal',
                deleted_at TEXT,
                fx_rate_to_usd REAL,
                notes TEXT,
                category_id TEXT,
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_split_expenses_group ON split_expenses(group_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS split_shares (
                id TEXT PRIMARY KEY,
                split_expense_id TEXT NOT NULL,
                group_id TEXT NOT NULL,
                user_id TEXT,
                contact_id TEXT,
                group_member_id TEXT,
                share_amount REAL NOT NULL,
                share_amount_minor INTEGER,
                paid_amount REAL NOT NULL DEFAULT 0.0,
                paid_amount_minor INTEGER,
                currency TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_split_shares_expense ON split_shares(split_expense_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS settlements (
                id TEXT PRIMARY KEY,
                group_id TEXT NOT NULL,
                from_user_id TEXT NOT NULL,
                to_user_id TEXT NOT NULL,
                from_member_id TEXT,
                to_member_id TEXT,
                amount REAL NOT NULL,
                amount_minor INTEGER,
                currency TEXT NOT NULL,
                date TEXT NOT NULL,
                method TEXT NOT NULL DEFAULT 'other',
                notes TEXT,
                settlement_batch_id TEXT,
                deleted_at TEXT,
                user_id TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_settlements_group ON settlements(group_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS settlement_batches (
                id TEXT PRIMARY KEY,
                idempotency_key TEXT NOT NULL,
                user_id TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'applied',
                date TEXT NOT NULL,
                notes TEXT,
                deleted_at TEXT,
                created_at TEXT NOT NULL DEFAULT '',
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_settlement_batch_idemp ON settlement_batches(idempotency_key)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS payment_legs (
                id TEXT PRIMARY KEY,
                batch_id TEXT NOT NULL,
                payer_ref TEXT NOT NULL,
                payee_ref TEXT NOT NULL,
                source_amount_minor INTEGER NOT NULL,
                source_currency TEXT NOT NULL,
                target_amount_minor INTEGER NOT NULL,
                target_currency TEXT NOT NULL,
                fx_rate TEXT NOT NULL DEFAULT '1',
                fx_direction TEXT NOT NULL DEFAULT 'source_to_target',
                conversion_date TEXT NOT NULL DEFAULT '',
                fx_fee_minor INTEGER NOT NULL DEFAULT 0,
                fee_currency TEXT,
                method TEXT NOT NULL DEFAULT 'other',
                remainder_minor INTEGER NOT NULL DEFAULT 0,
                remainder_policy TEXT NOT NULL DEFAULT 'unallocated'
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS payment_leg_private_meta (
                leg_id TEXT PRIMARY KEY,
                owner_user_id TEXT NOT NULL,
                account_id TEXT,
                wallet_tx_id TEXT,
                private_notes TEXT,
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS settlement_allocations (
                id TEXT PRIMARY KEY,
                leg_id TEXT NOT NULL,
                target_ledger_entry_id TEXT,
                target_group_id TEXT,
                allocated_amount_minor INTEGER NOT NULL,
                created_ledger_entry_id TEXT,
                created_settlement_id TEXT
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS shared_comments (
                id TEXT PRIMARY KEY,
                entity_type TEXT NOT NULL,
                entity_id TEXT NOT NULL,
                group_id TEXT,
                author_user_id TEXT NOT NULL,
                author_name TEXT NOT NULL DEFAULT '',
                kind TEXT NOT NULL DEFAULT 'comment',
                body TEXT NOT NULL,
                created_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_shared_comments_entity ON shared_comments(entity_type, entity_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS local_attachment_state (
                attachment_id TEXT PRIMARY KEY,
                local_file_path TEXT NOT NULL,
                upload_status TEXT NOT NULL DEFAULT 'pending_upload',
                retry_count INTEGER NOT NULL DEFAULT 0,
                last_upload_error TEXT,
                local_cache_status TEXT NOT NULL DEFAULT 'cached',
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
    }

    fun upgradeV3ToV4(db: SQLiteDatabase) {
        db.beginTransaction()
        try {
            createV4TablesAndIndexes(db)
            backfillMinorUnitsAndPrivateMeta(db)
            backfillLocalAttachmentStates(db)
            backfillSyncQueueSeq(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun ensureBaseV4Columns(db: SQLiteDatabase) {
        addColumnIfMissing(db, "ledger_entries", "amount_minor", "INTEGER")
        addColumnIfMissing(db, "ledger_entries", "creditor_user_id", "TEXT")
        addColumnIfMissing(db, "ledger_entries", "debtor_user_id", "TEXT")
        addColumnIfMissing(db, "ledger_entries", "contact_link_id", "TEXT")
        addColumnIfMissing(db, "ledger_entries", "sharing_scope", "TEXT NOT NULL DEFAULT 'local'")
        addColumnIfMissing(db, "ledger_entries", "dispute_status", "TEXT NOT NULL DEFAULT 'none'")
        addColumnIfMissing(db, "ledger_entries", "dispute_reason", "TEXT")
        addColumnIfMissing(db, "ledger_entries", "version", "INTEGER NOT NULL DEFAULT 1")
        addColumnIfMissing(db, "ledger_entries", "due_date", "TEXT")
        addColumnIfMissing(db, "ledger_entries", "interest_config_json", "TEXT")
        addColumnIfMissing(db, "ledger_entries", "settlement_batch_id", "TEXT")
        addColumnIfMissing(db, "ledger_entries", "updated_at", "TEXT NOT NULL DEFAULT ''")

        addColumnIfMissing(db, "contacts", "upi_id", "TEXT")
        addColumnIfMissing(db, "contacts", "link_status", "TEXT NOT NULL DEFAULT 'unlinked'")
        addColumnIfMissing(db, "contacts", "linked_user_id", "TEXT")

        addColumnIfMissing(db, "attachments", "storage_provider", "TEXT NOT NULL DEFAULT 'supabase'")
        addColumnIfMissing(db, "attachments", "object_path", "TEXT")
        addColumnIfMissing(db, "attachments", "visibility", "TEXT NOT NULL DEFAULT 'private'")

        addColumnIfMissing(db, "sync_queue", "seq", "INTEGER NOT NULL DEFAULT 0")
        addColumnIfMissing(db, "sync_queue", "op_kind", "TEXT NOT NULL DEFAULT 'state_snapshot'")
        addColumnIfMissing(db, "sync_queue", "idempotency_key", "TEXT")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sync_queue_seq ON sync_queue(seq, created_at)")
    }

    private fun addColumnIfMissing(db: SQLiteDatabase, table: String, column: String, typeSql: String) {
        val exists = db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            val nameIdx = c.getColumnIndexOrThrow("name")
            var found = false
            while (c.moveToNext()) {
                if (c.getString(nameIdx) == column) {
                    found = true
                    break
                }
            }
            found
        }
        if (!exists) {
            db.execSQL("ALTER TABLE $table ADD COLUMN $column $typeSql")
        }
    }

    private fun backfillMinorUnitsAndPrivateMeta(db: SQLiteDatabase) {
        val now = Instant.now().toString()
        db.rawQuery(
            "SELECT id, user_id, amount, currency, source, contact_id, account_id, transfer_pair_id, category_id, notes, amount_minor FROM ledger_entries",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val userId = c.getString(1)
                val amount = c.getDouble(2)
                val currency = c.getString(3)
                val source = c.getString(4)
                val contactId = if (c.isNull(5)) null else c.getString(5)
                val accountId = if (c.isNull(6)) null else c.getString(6)
                val transferPairId = if (c.isNull(7)) null else c.getString(7)
                val categoryId = if (c.isNull(8)) null else c.getString(8)
                val notes = if (c.isNull(9)) null else c.getString(9)
                val existingMinor = if (c.isNull(10)) null else c.getLong(10)

                if (existingMinor == null) {
                    val minor = CurrencySpec.toMinorUnits(amount, currency)
                    val cv = ContentValues().apply { put("amount_minor", minor) }
                    db.update("ledger_entries", cv, "id = ?", arrayOf(id))
                }

                if (source == "ledger") {
                    val metaCv = ContentValues().apply {
                        put("ledger_entry_id", id)
                        put("user_id", userId)
                        put("local_contact_id", contactId)
                        put("account_id", accountId)
                        put("transfer_pair_id", transferPairId)
                        put("category_id", categoryId)
                        put("private_notes", notes)
                        put("updated_at", now)
                    }
                    db.insertWithOnConflict("ledger_private_meta", null, metaCv, SQLiteDatabase.CONFLICT_IGNORE)
                }
            }
        }
    }

    private fun backfillLocalAttachmentStates(db: SQLiteDatabase) {
        val now = Instant.now().toString()
        db.rawQuery("SELECT id, url, object_path FROM attachments", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val url = c.getString(1)
                val objectPath = if (c.isNull(2)) null else c.getString(2)
                val isLocalFile = url.startsWith("file://") || url.startsWith("/")
                val status = if (isLocalFile && objectPath.isNullOrBlank()) "pending_upload" else "uploaded"
                val cv = ContentValues().apply {
                    put("attachment_id", id)
                    put("local_file_path", if (isLocalFile) url else "")
                    put("upload_status", status)
                    put("local_cache_status", if (isLocalFile) "cached" else "missing")
                    put("updated_at", now)
                }
                db.insertWithOnConflict("local_attachment_state", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }
    }

    private fun backfillSyncQueueSeq(db: SQLiteDatabase) {
        var nextSeq = 1L
        db.rawQuery("SELECT id FROM sync_queue ORDER BY created_at ASC", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val cv = ContentValues().apply {
                    put("seq", nextSeq++)
                    put("op_kind", "state_snapshot")
                    put("idempotency_key", UUID.randomUUID().toString())
                }
                db.update("sync_queue", cv, "id = ?", arrayOf(id))
            }
        }
    }
}

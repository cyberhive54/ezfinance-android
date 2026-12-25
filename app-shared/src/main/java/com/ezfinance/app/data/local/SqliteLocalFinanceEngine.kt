package com.ezfinance.app.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.ezfinance.app.data.model.AccountInsert
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.AccountUpdate
import com.ezfinance.app.data.model.ActivityInsert
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.AttachmentEntityUpdate
import com.ezfinance.app.data.model.AttachmentInsert
import com.ezfinance.app.data.model.AttachmentRefRow
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.BillInsert
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.model.BillUpdate
import com.ezfinance.app.data.model.BudgetDeactivateUpdate
import com.ezfinance.app.data.model.BudgetInsert
import com.ezfinance.app.data.model.BudgetLifecycleUpdate
import com.ezfinance.app.data.model.BudgetLogInsert
import com.ezfinance.app.data.model.BudgetLogRow
import com.ezfinance.app.data.model.BudgetRecurringUpdate
import com.ezfinance.app.data.model.BudgetRow
import com.ezfinance.app.data.model.BudgetUpdate
import com.ezfinance.app.data.model.CaptureRuleRow
import com.ezfinance.app.data.model.CapturedItemRow
import com.ezfinance.app.data.model.CapturedParsedUpdate
import com.ezfinance.app.data.model.CapturedStatusUpdate
import com.ezfinance.app.data.model.UnrecognizedSmsRow
import com.ezfinance.app.data.model.CategoryDetailsUpdate
import com.ezfinance.app.data.model.CategoryInsert
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.CategoryUpdate
import com.ezfinance.app.data.model.CategoryUsageCount
import com.ezfinance.app.data.model.ContactInsert
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.ContactUpdate
import com.ezfinance.app.data.model.EntryMetadataUpdate
import com.ezfinance.app.data.model.ExchangeRateInsert
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.GoalCurrentUpdate
import com.ezfinance.app.data.model.GoalDeleteUpdate
import com.ezfinance.app.data.model.GoalEntryRow
import com.ezfinance.app.data.model.GoalInsert
import com.ezfinance.app.data.model.GoalLogInsert
import com.ezfinance.app.data.model.GoalLogRow
import com.ezfinance.app.data.model.GoalRow
import com.ezfinance.app.data.model.GoalStatusUpdate
import com.ezfinance.app.data.model.GoalUpdate
import com.ezfinance.app.data.model.LedgerBillRefRow
import com.ezfinance.app.data.model.LedgerContactRow
import com.ezfinance.app.data.model.LedgerEntryInsert
import com.ezfinance.app.data.model.LedgerEntryRow
import com.ezfinance.app.data.model.LedgerEntryUpdate
import com.ezfinance.app.data.model.LedgerSoftDeleteUpdate
import com.ezfinance.app.data.model.NotificationRow
import com.ezfinance.app.data.model.PriorityDetailsUpdate
import com.ezfinance.app.data.model.PriorityInsert
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.model.PriorityUpdate
import com.ezfinance.app.data.model.ContactInvitationRow
import com.ezfinance.app.data.model.ContactLinkLocalMapRow
import com.ezfinance.app.data.model.ContactLinkRow
import com.ezfinance.app.data.model.GroupMemberInvitationRow
import com.ezfinance.app.data.model.GroupMemberLocalMapRow
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.LedgerCorrectionProposalRow
import com.ezfinance.app.data.model.LedgerPrivateMetaRow
import com.ezfinance.app.data.model.LedgerSharingConsentRow
import com.ezfinance.app.data.model.LocalAttachmentStateRow
import com.ezfinance.app.data.model.PaymentLegPrivateMetaRow
import com.ezfinance.app.data.model.PaymentLegRow
import com.ezfinance.app.data.model.SettlementAllocationRow
import com.ezfinance.app.data.model.SettlementBatchRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SharedCommentRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.SubscriptionInsert
import com.ezfinance.app.data.model.SubscriptionRow
import com.ezfinance.app.data.model.SubscriptionUpdate
import com.ezfinance.app.data.model.TransactionInsert
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.TransactionUpdate
import com.ezfinance.app.data.model.WalletBalanceCheckpointRow
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.ui.feature.reports.ReportContactRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.util.UUID

/**
 * On-device SQLite implementation of [LocalFinanceEngine].
 *
 * Uses Android's built-in WAL-enabled SQLite database with tables mirroring the
 * optional Supabase SQL schema, plus a local `sync_queue` outbox for two-way sync.
 */
class SqliteLocalFinanceEngine(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION),
    LocalFinanceEngine {

    private val sharedDelegate by lazy {
        SqliteSharedDelegate(
            helper = this,
            cursorToTx = ::cursorToTransaction,
            txValues = ::transactionValues,
            enqueueDual = { db, table, recordId, op, payloadJson, opKind, idemp ->
                enqueue(db, table, recordId, op, payloadJson, opKind, idemp)
            },
        )
    }

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS wallets (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                name TEXT NOT NULL,
                type TEXT NOT NULL,
                currency TEXT NOT NULL DEFAULT 'USD',
                opening_balance REAL NOT NULL DEFAULT 0.0,
                institution TEXT,
                is_active INTEGER NOT NULL DEFAULT 1,
                notes TEXT,
                is_default_cash INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_wallets_user ON wallets(user_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ledger_entries (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                amount REAL NOT NULL,
                direction TEXT NOT NULL,
                source TEXT NOT NULL,
                account_id TEXT,
                category_id TEXT,
                contact_id TEXT,
                transfer_pair_id TEXT,
                currency TEXT NOT NULL DEFAULT 'USD',
                fx_rate_to_usd REAL NOT NULL DEFAULT 1.0,
                date TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                notes TEXT,
                frequency TEXT NOT NULL DEFAULT 'one_time',
                deleted_at TEXT,
                metadata_json TEXT NOT NULL DEFAULT '{}',
                created_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_entries_user_source ON ledger_entries(user_id, source, date)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS budgets (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                name TEXT NOT NULL,
                amount REAL NOT NULL,
                currency TEXT NOT NULL DEFAULT 'USD',
                period TEXT NOT NULL DEFAULT 'monthly',
                start_date TEXT,
                end_date TEXT,
                category_id TEXT,
                is_active INTEGER NOT NULL DEFAULT 1,
                deleted_at TEXT,
                parent_id TEXT,
                rollover INTEGER NOT NULL DEFAULT 0,
                recurring INTEGER NOT NULL DEFAULT 0,
                notes TEXT,
                created_at TEXT NOT NULL DEFAULT '',
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_budgets_user ON budgets(user_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS budget_logs (
                id TEXT PRIMARY KEY,
                budget_id TEXT NOT NULL,
                user_id TEXT NOT NULL,
                action TEXT NOT NULL,
                amount REAL,
                metadata_json TEXT NOT NULL DEFAULT '{}',
                created_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS goals (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                name TEXT NOT NULL,
                target_amount REAL NOT NULL,
                current_amount REAL NOT NULL DEFAULT 0.0,
                currency TEXT NOT NULL DEFAULT 'USD',
                status TEXT NOT NULL DEFAULT 'active',
                deleted_at TEXT,
                priority_id TEXT,
                start_date TEXT,
                end_date TEXT,
                notes TEXT,
                created_at TEXT NOT NULL DEFAULT '',
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_goals_user ON goals(user_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS goal_logs (
                id TEXT PRIMARY KEY,
                goal_id TEXT NOT NULL,
                user_id TEXT NOT NULL,
                action TEXT NOT NULL,
                amount REAL,
                metadata_json TEXT NOT NULL DEFAULT '{}',
                created_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS contacts (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                name TEXT NOT NULL,
                type TEXT NOT NULL DEFAULT 'person',
                phone TEXT,
                email TEXT,
                address TEXT,
                photo_url TEXT,
                notes TEXT,
                created_at TEXT NOT NULL DEFAULT '',
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_contacts_user ON contacts(user_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ledger_bills (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                ledger_entry_id TEXT,
                contact_id TEXT,
                attachment_id TEXT,
                bill_number TEXT,
                bill_date TEXT,
                bill_amount REAL,
                notes TEXT,
                image_url TEXT,
                created_at TEXT NOT NULL DEFAULT '',
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_bills_user ON ledger_bills(user_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS attachments (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                folder TEXT NOT NULL,
                public_id TEXT NOT NULL,
                url TEXT NOT NULL,
                resource_type TEXT NOT NULL DEFAULT 'image',
                mime_type TEXT,
                bytes INTEGER,
                entity_type TEXT,
                entity_id TEXT
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS categories (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                name TEXT NOT NULL,
                is_active INTEGER NOT NULL DEFAULT 1,
                group_id TEXT,
                kind TEXT NOT NULL DEFAULT 'expense',
                color TEXT,
                icon TEXT,
                created_at TEXT NOT NULL DEFAULT '',
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_categories_user ON categories(user_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS priorities (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                name TEXT NOT NULL,
                rank INTEGER NOT NULL DEFAULT 0,
                color TEXT,
                created_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_priorities_user ON priorities(user_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS subscriptions (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                name TEXT NOT NULL,
                amount REAL NOT NULL,
                currency TEXT NOT NULL DEFAULT 'USD',
                billing_cycle TEXT NOT NULL DEFAULT 'monthly',
                next_renewal_date TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'active',
                wallet_id TEXT,
                category_id TEXT,
                reminder_days_before INTEGER NOT NULL DEFAULT 3,
                notes TEXT,
                last_paid_date TEXT,
                color TEXT,
                icon TEXT,
                created_at TEXT NOT NULL DEFAULT '',
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_subscriptions_user ON subscriptions(user_id)")

        createCaptureTablesAndIndexes(db)

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS exchange_rates (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                from_currency TEXT NOT NULL,
                to_currency TEXT NOT NULL,
                rate REAL NOT NULL,
                as_of TEXT NOT NULL,
                source TEXT NOT NULL DEFAULT 'manual'
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_exchange_rates_user ON exchange_rates(user_id, as_of)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS activity_events (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                kind TEXT NOT NULL,
                summary TEXT NOT NULL,
                created_at TEXT NOT NULL,
                group_id TEXT,
                entity_type TEXT,
                entity_id TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_activity_user ON activity_events(user_id, created_at)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS notifications (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                group_id TEXT,
                kind TEXT NOT NULL,
                title TEXT NOT NULL,
                body TEXT,
                entity_type TEXT,
                entity_id TEXT,
                read_at TEXT,
                created_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sync_queue (
                id TEXT PRIMARY KEY,
                table_name TEXT NOT NULL,
                record_id TEXT NOT NULL,
                operation TEXT NOT NULL,
                payload_json TEXT NOT NULL,
                created_at TEXT NOT NULL,
                last_error TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sync_queue_created ON sync_queue(created_at)")
        LocalSchemaV4.createV4TablesAndIndexes(db)
        LocalSchemaV8.upgradeToV8(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            val hasOld = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='money_accounts'",
                null,
            ).use { it.moveToFirst() }
            val hasNew = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='wallets'",
                null,
            ).use { it.moveToFirst() }
            if (hasOld && !hasNew) {
                db.execSQL("ALTER TABLE money_accounts RENAME TO wallets")
            } else if (!hasNew) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS wallets (
                        id TEXT PRIMARY KEY,
                        user_id TEXT NOT NULL,
                        name TEXT NOT NULL,
                        type TEXT NOT NULL,
                        currency TEXT NOT NULL DEFAULT 'USD',
                        opening_balance REAL NOT NULL DEFAULT 0.0,
                        institution TEXT,
                        is_active INTEGER NOT NULL DEFAULT 1,
                        notes TEXT
                    )
                    """.trimIndent(),
                )
            }
            db.execSQL("DROP INDEX IF EXISTS idx_money_accounts_user")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_wallets_user ON wallets(user_id)")
        }
        if (oldVersion < 3) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS subscriptions (
                    id TEXT PRIMARY KEY,
                    user_id TEXT NOT NULL,
                    name TEXT NOT NULL,
                    amount REAL NOT NULL,
                    currency TEXT NOT NULL DEFAULT 'USD',
                    billing_cycle TEXT NOT NULL DEFAULT 'monthly',
                    next_renewal_date TEXT NOT NULL,
                    status TEXT NOT NULL DEFAULT 'active',
                    wallet_id TEXT,
                    category_id TEXT,
                    reminder_days_before INTEGER NOT NULL DEFAULT 3,
                    notes TEXT,
                    last_paid_date TEXT,
                    color TEXT,
                    icon TEXT,
                    created_at TEXT NOT NULL DEFAULT '',
                    updated_at TEXT NOT NULL DEFAULT ''
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_subscriptions_user ON subscriptions(user_id)")

        }
        if (oldVersion < 4) {
            LocalSchemaV4.upgradeV3ToV4(db)
        }
        if (oldVersion < 5) {
            createCaptureTablesAndIndexes(db)
        }
        if (oldVersion < 6) {
            createCaptureTablesAndIndexes(db)
        }
        if (oldVersion < 7) {
            val hasDefaultCash = db.rawQuery("PRAGMA table_info(wallets)", null).use { c ->
                var found = false
                val idx = c.getColumnIndex("name")
                while (c.moveToNext()) {
                    if (idx >= 0 && c.getString(idx) == "is_default_cash") {
                        found = true
                        break
                    }
                }
                found
            }
            if (!hasDefaultCash) {
                db.execSQL("ALTER TABLE wallets ADD COLUMN is_default_cash INTEGER NOT NULL DEFAULT 0")
            }
            createCaptureTablesAndIndexes(db)
        }
        if (oldVersion < 8) {
            LocalSchemaV8.upgradeToV8(db)
        }
    }

    private fun createCaptureTablesAndIndexes(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS captured_items (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                dedup_hash TEXT NOT NULL,
                source TEXT NOT NULL,
                sender TEXT NOT NULL DEFAULT '',
                captured_at TEXT NOT NULL,
                raw_body TEXT,
                parsed TEXT NOT NULL DEFAULT '{}',
                confidence TEXT NOT NULL DEFAULT 'low',
                status TEXT NOT NULL DEFAULT 'detected',
                linked_transaction_id TEXT,
                possible_duplicate INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL DEFAULT '',
                UNIQUE(user_id, dedup_hash)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_captured_items_user_status ON captured_items(user_id, status)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS capture_rules (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                merchant_keyword TEXT NOT NULL,
                category TEXT,
                account_id TEXT,
                created_at TEXT NOT NULL DEFAULT '',
                UNIQUE(user_id, merchant_keyword)
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS unrecognized_sms (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                sender TEXT NOT NULL DEFAULT '',
                body TEXT NOT NULL,
                reason TEXT,
                received_at TEXT NOT NULL DEFAULT '',
                created_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_unrecognized_sms_user ON unrecognized_sms(user_id)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS wallet_balance_checkpoints (
                wallet_id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                latest_sms_epoch_ms INTEGER NOT NULL,
                sms_balance REAL NOT NULL,
                currency TEXT NOT NULL DEFAULT 'INR',
                sender TEXT NOT NULL DEFAULT '',
                sms_snippet TEXT NOT NULL DEFAULT '',
                dismissed_at TEXT,
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_wallet_balance_checkpoints_user ON wallet_balance_checkpoints(user_id)")
    }

    private fun newId(): String = UUID.randomUUID().toString()
    private fun nowIso(): String = Instant.now().toString()

    private fun parseJsonObj(raw: String?): JsonObject =
        if (raw.isNullOrBlank()) JsonObject(emptyMap())
        else runCatching { localSyncJson.decodeFromString<JsonObject>(raw) }.getOrDefault(JsonObject(emptyMap()))

    private fun encodeJsonObj(obj: JsonObject?): String =
        if (obj == null) "{}" else localSyncJson.encodeToString(obj)

    private fun nextOutboxSeq(db: SQLiteDatabase): Long {
        db.rawQuery("SELECT COALESCE(MAX(seq), 0) + 1 FROM sync_queue", null).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 1L
        }
    }

    private fun enqueue(
        db: SQLiteDatabase,
        table: String,
        recordId: String,
        operation: String,
        payloadJson: String,
        opKind: String = "state_snapshot",
        idempotencyKey: String? = null,
    ) {
        if (opKind == "rpc_command" && idempotencyKey != null) {
            db.delete(
                "sync_queue",
                "op_kind = 'rpc_command' AND idempotency_key = ?",
                arrayOf(idempotencyKey),
            )
        } else {
            db.delete(
                "sync_queue",
                "(op_kind IS NULL OR op_kind != 'rpc_command') AND table_name = ? AND record_id = ?",
                arrayOf(table, recordId),
            )
        }
        val seq = nextOutboxSeq(db)
        val cv = ContentValues().apply {
            put("id", newId())
            put("table_name", table)
            put("record_id", recordId)
            put("operation", operation)
            put("payload_json", payloadJson)
            put("created_at", nowIso())
            putNull("last_error")
            put("seq", seq)
            put("op_kind", opKind)
            put("idempotency_key", idempotencyKey)
        }
        db.insertWithOnConflict("sync_queue", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private inline fun <T> queryList(sql: String, args: Array<String>, mapper: (Cursor) -> T): List<T> {
        val out = mutableListOf<T>()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out += mapper(c)
        }
        return out
    }

    private fun queryCount(sql: String, args: Array<String>): Int {
        readableDatabase.rawQuery(sql, args).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    // ── Accounts ──────────────────────────────────────────────────────────────────────────────

    private fun cursorToAccount(c: Cursor) = AccountRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        name = c.getString(c.getColumnIndexOrThrow("name")),
        type = c.getString(c.getColumnIndexOrThrow("type")),
        currency = c.getString(c.getColumnIndexOrThrow("currency")),
        openingBalance = c.getDouble(c.getColumnIndexOrThrow("opening_balance")),
        institution = c.getStringOrNull("institution"),
        isActive = c.getInt(c.getColumnIndexOrThrow("is_active")) != 0,
        notes = c.getStringOrNull("notes"),
        isDefaultCash = c.getIntOrDefaultSafe("is_default_cash", 0) != 0,
    )

    private fun accountValues(row: AccountRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("name", row.name)
        put("type", row.type)
        put("currency", row.currency)
        put("opening_balance", row.openingBalance)
        put("institution", row.institution)
        put("is_active", if (row.isActive) 1 else 0)
        put("notes", row.notes)
        put("is_default_cash", if (row.isDefaultCash) 1 else 0)
    }

    override suspend fun listAccounts(userId: String): List<AccountRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM wallets WHERE user_id = ? ORDER BY is_default_cash DESC, name ASC", arrayOf(userId), ::cursorToAccount)
    }

    override suspend fun insertAccount(row: AccountInsert): AccountRow = withContext(Dispatchers.IO) {
        val created = AccountRow(
            id = newId(),
            userId = row.userId,
            name = row.name,
            type = row.type,
            currency = row.currency,
            openingBalance = row.openingBalance,
            institution = row.institution,
            isActive = row.isActive,
            notes = row.notes,
            isDefaultCash = row.isDefaultCash,
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("wallets", null, accountValues(created), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "money_accounts", created.id, "upsert", localSyncJson.encodeToString(created))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        created
    }

    override suspend fun updateAccount(userId: String, id: String, row: AccountUpdate): AccountRow =
        withContext(Dispatchers.IO) {
            val existing = queryList(
                "SELECT * FROM wallets WHERE id = ? AND user_id = ? LIMIT 1",
                arrayOf(id, userId),
                ::cursorToAccount,
            ).firstOrNull() ?: throw IllegalArgumentException("Wallet not found")
            val updated = existing.copy(
                name = row.name,
                type = row.type,
                currency = row.currency,
                openingBalance = row.openingBalance,
                institution = row.institution,
                notes = row.notes,
            )
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict("wallets", null, accountValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "money_accounts", updated.id, "upsert", localSyncJson.encodeToString(updated))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            updated
        }

    override suspend fun setAccountActive(userId: String, id: String, isActive: Boolean): AccountRow =
        withContext(Dispatchers.IO) {
            val existing = queryList(
                "SELECT * FROM wallets WHERE id = ? AND user_id = ? LIMIT 1",
                arrayOf(id, userId),
                ::cursorToAccount,
            ).firstOrNull() ?: throw IllegalArgumentException("Wallet not found")
            val updated = existing.copy(isActive = isActive)
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict("wallets", null, accountValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "money_accounts", updated.id, "upsert", localSyncJson.encodeToString(updated))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            updated
        }

    override suspend fun unlinkAccountEntries(userId: String, accountId: String) = withContext(Dispatchers.IO) {
        val affected = queryList(
            "SELECT * FROM ledger_entries WHERE user_id = ? AND account_id = ?",
            arrayOf(userId, accountId),
            ::cursorToTransaction,
        )
        if (affected.isEmpty()) return@withContext
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { putNull("account_id") }
            db.update("ledger_entries", cv, "user_id = ? AND account_id = ?", arrayOf(userId, accountId))
            affected.forEach { entry ->
                val updated = entry.copy(accountId = null)
                enqueue(db, "ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun softDeleteAccountEntries(userId: String, accountId: String, deletedAt: String) =
        withContext(Dispatchers.IO) {
            val affected = queryList(
                "SELECT * FROM ledger_entries WHERE user_id = ? AND account_id = ? AND deleted_at IS NULL",
                arrayOf(userId, accountId),
                ::cursorToTransaction,
            )
            if (affected.isEmpty()) return@withContext
            val db = writableDatabase
            db.beginTransaction()
            try {
                val cv = ContentValues().apply { put("deleted_at", deletedAt) }
                db.update(
                    "ledger_entries",
                    cv,
                    "user_id = ? AND account_id = ? AND deleted_at IS NULL",
                    arrayOf(userId, accountId),
                )
                affected.forEach { entry ->
                    val updated = entry.copy(deletedAt = deletedAt)
                    enqueue(db, "ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

    override suspend fun deleteAccount(userId: String, id: String) = withContext(Dispatchers.IO) {
        val existing = queryList(
            "SELECT * FROM wallets WHERE id = ? AND user_id = ? LIMIT 1",
            arrayOf(id, userId),
            ::cursorToAccount,
        ).firstOrNull()
        if (existing?.isDefaultCash == true) {
            throw IllegalStateException("The default Cash wallet cannot be deleted.")
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("wallets", "id = ? AND user_id = ?", arrayOf(id, userId))
            enqueue(db, "money_accounts", id, "delete", "{}")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        Unit
    }

    override suspend fun ensureDefaultCashWallet(userId: String, defaultCurrency: String): AccountRow =
        withContext(Dispatchers.IO) {
            val all = listAccounts(userId)
            all.firstOrNull { it.isDefaultCash }?.let { return@withContext it }
            val existingCash = all.firstOrNull { it.type.equals("cash", ignoreCase = true) && it.isActive }
            if (existingCash != null) {
                val promoted = existingCash.copy(isDefaultCash = true)
                val db = writableDatabase
                db.beginTransaction()
                try {
                    db.insertWithOnConflict("wallets", null, accountValues(promoted), SQLiteDatabase.CONFLICT_REPLACE)
                    enqueue(db, "money_accounts", promoted.id, "upsert", localSyncJson.encodeToString(promoted))
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                return@withContext promoted
            }
            val cleanCurrency = defaultCurrency.trim().uppercase().takeIf { it.length == 3 } ?: "INR"
            val created = AccountRow(
                id = newId(),
                userId = userId,
                name = "Cash",
                type = "cash",
                currency = cleanCurrency,
                openingBalance = 0.0,
                institution = null,
                isActive = true,
                notes = "Default Cash Wallet",
                isDefaultCash = true,
            )
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict("wallets", null, accountValues(created), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "money_accounts", created.id, "upsert", localSyncJson.encodeToString(created))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            created
        }

    override suspend fun upsertAccountFromCloud(row: AccountRow): Unit = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("wallets", null, accountValues(row), SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ── Ledger Entries ────────────────────────────────────────────────────────────────────────

    private fun cursorToTransaction(c: Cursor) = TransactionRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        amount = c.getDouble(c.getColumnIndexOrThrow("amount")),
        direction = c.getString(c.getColumnIndexOrThrow("direction")),
        source = c.getString(c.getColumnIndexOrThrow("source")),
        accountId = c.getStringOrNull("account_id"),
        categoryId = c.getStringOrNull("category_id"),
        contactId = c.getStringOrNull("contact_id"),
        transferPairId = c.getStringOrNull("transfer_pair_id"),
        currency = c.getString(c.getColumnIndexOrThrow("currency")),
        fxRateToUsd = c.getDouble(c.getColumnIndexOrThrow("fx_rate_to_usd")),
        date = c.getString(c.getColumnIndexOrThrow("date")),
        description = c.getString(c.getColumnIndexOrThrow("description")),
        notes = c.getStringOrNull("notes"),
        frequency = c.getString(c.getColumnIndexOrThrow("frequency")),
        deletedAt = c.getStringOrNull("deleted_at"),
        metadata = parseJsonObj(c.getStringOrNull("metadata_json")),
        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
        amountMinor = c.getLongOrNull("amount_minor"),
        creditorUserId = c.getStringOrNull("creditor_user_id"),
        debtorUserId = c.getStringOrNull("debtor_user_id"),
        contactLinkId = c.getStringOrNull("contact_link_id"),
        sharingScope = c.getStringOrNull("sharing_scope") ?: "local",
        disputeStatus = c.getStringOrNull("dispute_status") ?: "none",
        disputeReason = c.getStringOrNull("dispute_reason"),
        version = c.getIntOrDefault("version", 1),
        dueDate = c.getStringOrNull("due_date"),
        interestConfigJson = c.getStringOrNull("interest_config_json"),
        settlementBatchId = c.getStringOrNull("settlement_batch_id"),
        updatedAt = c.getStringOrNull("updated_at").orEmpty(),
    )

    private fun transactionValues(row: TransactionRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("amount", row.amount)
        put("amount_minor", row.amountMinor ?: CurrencySpec.toMinorUnits(row.amount, row.currency))
        put("direction", row.direction)
        put("source", row.source)
        put("account_id", row.accountId)
        put("category_id", row.categoryId)
        put("contact_id", row.contactId)
        put("transfer_pair_id", row.transferPairId)
        put("currency", row.currency)
        put("fx_rate_to_usd", row.fxRateToUsd)
        put("date", row.date)
        put("description", row.description)
        put("notes", row.notes)
        put("frequency", row.frequency)
        put("deleted_at", row.deletedAt)
        put("metadata_json", encodeJsonObj(row.metadata))
        put("created_at", row.createdAt)
        put("creditor_user_id", row.creditorUserId)
        put("debtor_user_id", row.debtorUserId)
        put("contact_link_id", row.contactLinkId)
        put("sharing_scope", row.sharingScope)
        put("dispute_status", row.disputeStatus)
        put("dispute_reason", row.disputeReason)
        put("version", row.version)
        put("due_date", row.dueDate)
        put("interest_config_json", row.interestConfigJson)
        put("settlement_batch_id", row.settlementBatchId)
        put("updated_at", row.updatedAt)
    }

    override suspend fun listLedgerEntries(userId: String, source: String?): List<TransactionRow> =
        withContext(Dispatchers.IO) {
            if (source == null) {
                queryList(
                    "SELECT * FROM ledger_entries WHERE user_id = ? ORDER BY date DESC, created_at DESC",
                    arrayOf(userId),
                    ::cursorToTransaction,
                )
            } else {
                queryList(
                    "SELECT * FROM ledger_entries WHERE user_id = ? AND source = ? ORDER BY date DESC, created_at DESC",
                    arrayOf(userId, source),
                    ::cursorToTransaction,
                )
            }
        }

    override suspend fun listAccountLedgerEntries(userId: String): List<LedgerEntryRow> =
        listLedgerEntries(userId, "personal").map {
            LedgerEntryRow(
                id = it.id,
                userId = it.userId,
                amount = it.amount,
                direction = it.direction,
                source = it.source,
                accountId = it.accountId,
                currency = it.currency,
                fxRateToUsd = it.fxRateToUsd,
                date = it.date,
                deletedAt = it.deletedAt,
            )
        }

    override suspend fun insertPersonalEntry(row: TransactionInsert): TransactionRow = withContext(Dispatchers.IO) {
        val now = nowIso()
        val created = TransactionRow(
            id = newId(),
            userId = row.userId,
            amount = row.amount,
            direction = row.direction,
            source = row.source,
            accountId = row.accountId,
            categoryId = row.categoryId,
            transferPairId = row.transferPairId,
            currency = row.currency,
            fxRateToUsd = row.fxRateToUsd,
            date = row.date,
            description = row.description,
            notes = row.notes,
            frequency = row.frequency,
            metadata = row.metadata,
            createdAt = now,
            amountMinor = CurrencySpec.toMinorUnits(row.amount, row.currency),
            updatedAt = now,
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("ledger_entries", null, transactionValues(created), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "ledger_entries", created.id, "upsert", localSyncJson.encodeToString(created))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        created
    }

    override suspend fun updatePersonalEntry(userId: String, id: String, row: TransactionUpdate) =
        withContext(Dispatchers.IO) {
            val existing = queryList(
                "SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1",
                arrayOf(id, userId),
                ::cursorToTransaction,
            ).firstOrNull() ?: return@withContext
            val updated = existing.copy(
                amount = row.amount,
                amountMinor = CurrencySpec.toMinorUnits(row.amount, row.currency),
                direction = row.direction,
                accountId = row.accountId,
                categoryId = row.categoryId,
                currency = row.currency,
                fxRateToUsd = row.fxRateToUsd,
                date = row.date,
                description = row.description,
                notes = row.notes,
                version = existing.version + 1,
                updatedAt = nowIso(),
            )
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict("ledger_entries", null, transactionValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

    override suspend fun updateTransferPair(userId: String, id: String, pairId: String) = withContext(Dispatchers.IO) {
        val existing = queryList(
            "SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1",
            arrayOf(id, userId),
            ::cursorToTransaction,
        ).firstOrNull() ?: return@withContext
        val updated = existing.copy(
            transferPairId = pairId,
            version = existing.version + 1,
            updatedAt = nowIso(),
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("ledger_entries", null, transactionValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun setEntryDeletedAt(userId: String, id: String, deletedAt: String?) = withContext(Dispatchers.IO) {
        val existing = queryList(
            "SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1",
            arrayOf(id, userId),
            ::cursorToTransaction,
        ).firstOrNull() ?: return@withContext
        val updated = existing.copy(
            deletedAt = deletedAt,
            version = existing.version + 1,
            updatedAt = nowIso(),
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("ledger_entries", null, transactionValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun insertLedgerEntry(row: LedgerEntryInsert): TransactionRow = withContext(Dispatchers.IO) {
        val now = nowIso()
        val minor = row.amountMinor ?: CurrencySpec.toMinorUnits(row.amount, row.currency)
        val created = TransactionRow(
            id = newId(),
            userId = row.userId,
            amount = row.amount,
            direction = row.direction,
            source = row.source,
            accountId = row.accountId,
            categoryId = row.categoryId,
            contactId = row.contactId,
            currency = row.currency,
            fxRateToUsd = row.fxRateToUsd,
            date = row.date,
            description = row.description,
            notes = row.notes,
            frequency = row.frequency,
            metadata = row.metadata,
            createdAt = now,
            amountMinor = minor,
            creditorUserId = row.creditorUserId,
            debtorUserId = row.debtorUserId,
            contactLinkId = row.contactLinkId,
            sharingScope = row.sharingScope,
            dueDate = row.dueDate,
            interestConfigJson = row.interestConfigJson,
            settlementBatchId = row.settlementBatchId,
            updatedAt = now,
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("ledger_entries", null, transactionValues(created), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "ledger_entries", created.id, "upsert", localSyncJson.encodeToString(created))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        created
    }

    override suspend fun updateLedgerEntry(userId: String, id: String, row: LedgerEntryUpdate): TransactionRow =
        withContext(Dispatchers.IO) {
            val existing = queryList(
                "SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1",
                arrayOf(id, userId),
                ::cursorToTransaction,
            ).firstOrNull() ?: throw IllegalArgumentException("Ledger entry not found")
            val updated = existing.copy(
                contactId = row.contactId,
                direction = row.direction,
                amount = row.amount,
                amountMinor = row.amountMinor ?: CurrencySpec.toMinorUnits(row.amount, row.currency),
                currency = row.currency,
                fxRateToUsd = row.fxRateToUsd,
                date = row.date,
                description = row.description,
                notes = row.notes,
                accountId = row.accountId,
                categoryId = row.categoryId,
                dueDate = row.dueDate,
                interestConfigJson = row.interestConfigJson,
                version = existing.version + 1,
                updatedAt = row.updatedAt,
            )
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict("ledger_entries", null, transactionValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            updated
        }

    override suspend fun softDeleteLedgerEntries(userId: String, ids: List<String>, row: LedgerSoftDeleteUpdate): Int =
        withContext(Dispatchers.IO) {
            if (ids.isEmpty()) return@withContext 0
            var count = 0
            val db = writableDatabase
            db.beginTransaction()
            try {
                for (id in ids) {
                    val existing = queryList(
                        "SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1",
                        arrayOf(id, userId),
                        ::cursorToTransaction,
                    ).firstOrNull() ?: continue
                    val updated = existing.copy(deletedAt = row.deletedAt)
                    db.insertWithOnConflict("ledger_entries", null, transactionValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                    enqueue(db, "ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
                    count++
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            count
        }

    override suspend fun listGoalEntryRows(userId: String): List<GoalEntryRow> =
        listLedgerEntries(userId, null).map { GoalEntryRow(it.id, it.direction, it.deletedAt, it.metadata) }

    override suspend fun updateEntryMetadata(userId: String, id: String, row: EntryMetadataUpdate): GoalEntryRow =
        withContext(Dispatchers.IO) {
            val existing = queryList(
                "SELECT * FROM ledger_entries WHERE id = ? AND user_id = ? LIMIT 1",
                arrayOf(id, userId),
                ::cursorToTransaction,
            ).firstOrNull() ?: throw IllegalArgumentException("Entry not found")
            val updated = existing.copy(metadata = row.metadata)
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict("ledger_entries", null, transactionValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            GoalEntryRow(updated.id, updated.direction, updated.deletedAt, updated.metadata)
        }

    override suspend fun upsertEntryFromCloud(row: TransactionRow): Unit = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("ledger_entries", null, transactionValues(row), SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ── Budgets ───────────────────────────────────────────────────────────────────────────────

    private fun cursorToBudget(c: Cursor) = BudgetRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        name = c.getString(c.getColumnIndexOrThrow("name")),
        amount = c.getDouble(c.getColumnIndexOrThrow("amount")),
        currency = c.getString(c.getColumnIndexOrThrow("currency")),
        period = c.getString(c.getColumnIndexOrThrow("period")),
        startDate = c.getStringOrNull("start_date"),
        endDate = c.getStringOrNull("end_date"),
        categoryId = c.getStringOrNull("category_id"),
        isActive = c.getInt(c.getColumnIndexOrThrow("is_active")) != 0,
        deletedAt = c.getStringOrNull("deleted_at"),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        parentId = c.getStringOrNull("parent_id"),
        rollover = c.getInt(c.getColumnIndexOrThrow("rollover")) != 0,
        recurring = c.getInt(c.getColumnIndexOrThrow("recurring")) != 0,
        notes = c.getStringOrNull("notes"),
        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
        updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
    )

    private fun budgetValues(row: BudgetRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("name", row.name)
        put("amount", row.amount)
        put("currency", row.currency)
        put("period", row.period)
        put("start_date", row.startDate)
        put("end_date", row.endDate)
        put("category_id", row.categoryId)
        put("is_active", if (row.isActive) 1 else 0)
        put("deleted_at", row.deletedAt)
        put("parent_id", row.parentId)
        put("rollover", if (row.rollover) 1 else 0)
        put("recurring", if (row.recurring) 1 else 0)
        put("notes", row.notes)
        put("created_at", row.createdAt)
        put("updated_at", row.updatedAt)
    }

    override suspend fun listBudgets(userId: String): List<BudgetRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM budgets WHERE user_id = ? ORDER BY created_at DESC", arrayOf(userId), ::cursorToBudget)
    }

    override suspend fun listBudgetLogs(userId: String): List<BudgetLogRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM budget_logs WHERE user_id = ? ORDER BY created_at DESC", arrayOf(userId)) { c ->
            BudgetLogRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                budgetId = c.getString(c.getColumnIndexOrThrow("budget_id")),
                userId = c.getString(c.getColumnIndexOrThrow("user_id")),
                action = c.getString(c.getColumnIndexOrThrow("action")),
                amount = c.getDoubleOrNull("amount"),
                metadata = parseJsonObj(c.getStringOrNull("metadata_json")),
                createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
            )
        }
    }

    override suspend fun insertBudget(row: BudgetInsert): BudgetRow = withContext(Dispatchers.IO) {
        val now = nowIso()
        val created = BudgetRow(
            id = newId(),
            name = row.name,
            amount = row.amount,
            currency = row.currency,
            period = row.period,
            startDate = row.startDate,
            endDate = row.endDate,
            categoryId = row.categoryId,
            isActive = row.isActive,
            userId = row.userId,
            parentId = row.parentId,
            rollover = row.rollover,
            recurring = row.recurring,
            notes = row.notes,
            createdAt = now,
            updatedAt = now,
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("budgets", null, budgetValues(created), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "budgets", created.id, "upsert", localSyncJson.encodeToString(created))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        created
    }

    private suspend fun mutateBudget(userId: String, id: String, transform: (BudgetRow) -> BudgetRow): BudgetRow =
        withContext(Dispatchers.IO) {
            val existing = queryList(
                "SELECT * FROM budgets WHERE id = ? AND user_id = ? LIMIT 1",
                arrayOf(id, userId),
                ::cursorToBudget,
            ).firstOrNull() ?: throw IllegalArgumentException("Budget not found")
            val updated = transform(existing)
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict("budgets", null, budgetValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "budgets", updated.id, "upsert", localSyncJson.encodeToString(updated))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            updated
        }

    override suspend fun updateBudget(userId: String, id: String, row: BudgetUpdate): BudgetRow =
        mutateBudget(userId, id) {
            it.copy(
                name = row.name,
                amount = row.amount,
                currency = row.currency,
                period = row.period,
                startDate = row.startDate,
                endDate = row.endDate,
                categoryId = row.categoryId,
                parentId = row.parentId,
                rollover = row.rollover,
                recurring = row.recurring,
                notes = row.notes,
                updatedAt = row.updatedAt,
            )
        }

    override suspend fun softDeleteBudget(userId: String, id: String, row: BudgetLifecycleUpdate): BudgetRow =
        mutateBudget(userId, id) { it.copy(deletedAt = row.deletedAt, isActive = row.isActive, updatedAt = row.updatedAt) }

    override suspend fun deactivateBudget(userId: String, id: String, row: BudgetDeactivateUpdate): BudgetRow =
        mutateBudget(userId, id) { it.copy(isActive = row.isActive, updatedAt = row.updatedAt) }

    override suspend fun setBudgetRecurring(userId: String, id: String, row: BudgetRecurringUpdate): BudgetRow =
        mutateBudget(userId, id) { it.copy(recurring = row.recurring, updatedAt = row.updatedAt) }

    override suspend fun insertBudgetLog(row: BudgetLogInsert): BudgetLogRow = withContext(Dispatchers.IO) {
        val created = BudgetLogRow(newId(), row.budgetId, row.userId, row.action, row.amount, row.metadata, nowIso())
        val cv = ContentValues().apply {
            put("id", created.id)
            put("budget_id", created.budgetId)
            put("user_id", created.userId)
            put("action", created.action)
            if (created.amount != null) put("amount", created.amount) else putNull("amount")
            put("metadata_json", encodeJsonObj(created.metadata))
            put("created_at", created.createdAt)
        }
        writableDatabase.insertWithOnConflict("budget_logs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        created
    }

    override suspend fun upsertBudgetFromCloud(row: BudgetRow): Unit = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("budgets", null, budgetValues(row), SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ── Goals ─────────────────────────────────────────────────────────────────────────────────

    private fun cursorToGoal(c: Cursor) = GoalRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        name = c.getString(c.getColumnIndexOrThrow("name")),
        targetAmount = c.getDouble(c.getColumnIndexOrThrow("target_amount")),
        currentAmount = c.getDouble(c.getColumnIndexOrThrow("current_amount")),
        currency = c.getString(c.getColumnIndexOrThrow("currency")),
        status = c.getString(c.getColumnIndexOrThrow("status")),
        deletedAt = c.getStringOrNull("deleted_at"),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        priorityId = c.getStringOrNull("priority_id"),
        startDate = c.getStringOrNull("start_date"),
        endDate = c.getStringOrNull("end_date"),
        notes = c.getStringOrNull("notes"),
        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
        updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
    )

    private fun goalValues(row: GoalRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("name", row.name)
        put("target_amount", row.targetAmount)
        put("current_amount", row.currentAmount)
        put("currency", row.currency)
        put("status", row.status)
        put("deleted_at", row.deletedAt)
        put("priority_id", row.priorityId)
        put("start_date", row.startDate)
        put("end_date", row.endDate)
        put("notes", row.notes)
        put("created_at", row.createdAt)
        put("updated_at", row.updatedAt)
    }

    override suspend fun listGoals(userId: String): List<GoalRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM goals WHERE user_id = ? ORDER BY created_at DESC", arrayOf(userId), ::cursorToGoal)
    }

    override suspend fun listGoalLogs(userId: String): List<GoalLogRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM goal_logs WHERE user_id = ? ORDER BY created_at DESC", arrayOf(userId)) { c ->
            GoalLogRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                goalId = c.getString(c.getColumnIndexOrThrow("goal_id")),
                userId = c.getString(c.getColumnIndexOrThrow("user_id")),
                action = c.getString(c.getColumnIndexOrThrow("action")),
                amount = c.getDoubleOrNull("amount"),
                metadata = parseJsonObj(c.getStringOrNull("metadata_json")),
                createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
            )
        }
    }

    override suspend fun insertGoal(row: GoalInsert): GoalRow = withContext(Dispatchers.IO) {
        val now = nowIso()
        val created = GoalRow(
            id = newId(),
            name = row.name,
            targetAmount = row.targetAmount,
            currentAmount = 0.0,
            currency = row.currency,
            status = row.status,
            userId = row.userId,
            priorityId = row.priorityId,
            startDate = row.startDate,
            endDate = row.endDate,
            notes = row.notes,
            createdAt = now,
            updatedAt = now,
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("goals", null, goalValues(created), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "goals", created.id, "upsert", localSyncJson.encodeToString(created))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        created
    }

    private suspend fun mutateGoal(userId: String, id: String, transform: (GoalRow) -> GoalRow): GoalRow =
        withContext(Dispatchers.IO) {
            val existing = queryList(
                "SELECT * FROM goals WHERE id = ? AND user_id = ? LIMIT 1",
                arrayOf(id, userId),
                ::cursorToGoal,
            ).firstOrNull() ?: throw IllegalArgumentException("Goal not found")
            val updated = transform(existing)
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict("goals", null, goalValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "goals", updated.id, "upsert", localSyncJson.encodeToString(updated))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            updated
        }

    override suspend fun updateGoal(userId: String, id: String, row: GoalUpdate): GoalRow =
        mutateGoal(userId, id) {
            it.copy(
                name = row.name,
                targetAmount = row.targetAmount,
                currency = row.currency,
                status = row.status,
                startDate = row.startDate,
                endDate = row.endDate,
                priorityId = row.priorityId,
                notes = row.notes,
                updatedAt = row.updatedAt,
            )
        }

    override suspend fun updateGoalCurrent(userId: String, id: String, row: GoalCurrentUpdate): GoalRow =
        mutateGoal(userId, id) { it.copy(currentAmount = row.currentAmount, updatedAt = row.updatedAt) }

    override suspend fun updateGoalCurrentCas(
        userId: String,
        id: String,
        expectedCurrent: Double,
        row: GoalCurrentUpdate,
    ): GoalRow? = withContext(Dispatchers.IO) {
        val existing = queryList(
            "SELECT * FROM goals WHERE id = ? AND user_id = ? LIMIT 1",
            arrayOf(id, userId),
            ::cursorToGoal,
        ).firstOrNull() ?: return@withContext null
        if (existing.currentAmount != expectedCurrent) return@withContext null
        updateGoalCurrent(userId, id, row)
    }

    override suspend fun updateGoalStatus(userId: String, id: String, row: GoalStatusUpdate): GoalRow =
        mutateGoal(userId, id) { it.copy(status = row.status, updatedAt = row.updatedAt) }

    override suspend fun softDeleteGoal(userId: String, id: String, row: GoalDeleteUpdate): GoalRow =
        mutateGoal(userId, id) { it.copy(deletedAt = row.deletedAt, updatedAt = row.updatedAt) }

    override suspend fun insertGoalLog(row: GoalLogInsert): GoalLogRow = withContext(Dispatchers.IO) {
        val created = GoalLogRow(newId(), row.goalId, row.userId, row.action, row.amount, row.metadata, nowIso())
        val cv = ContentValues().apply {
            put("id", created.id)
            put("goal_id", created.goalId)
            put("user_id", created.userId)
            put("action", created.action)
            if (created.amount != null) put("amount", created.amount) else putNull("amount")
            put("metadata_json", encodeJsonObj(created.metadata))
            put("created_at", created.createdAt)
        }
        writableDatabase.insertWithOnConflict("goal_logs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        created
    }

    override suspend fun upsertGoalFromCloud(row: GoalRow): Unit = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("goals", null, goalValues(row), SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ── Contacts ──────────────────────────────────────────────────────────────────────────────

    private fun cursorToContact(c: Cursor) = ContactRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        name = c.getString(c.getColumnIndexOrThrow("name")),
        type = c.getString(c.getColumnIndexOrThrow("type")),
        phone = c.getStringOrNull("phone"),
        email = c.getStringOrNull("email"),
        address = c.getStringOrNull("address"),
        linkedUserId = c.getStringOrNull("linked_user_id"),
        photoUrl = c.getStringOrNull("photo_url"),
        notes = c.getStringOrNull("notes"),
        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
        updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
        upiId = c.getStringOrNull("upi_id"),
        linkStatus = c.getStringOrNull("link_status") ?: "unlinked",
        avatarKey = c.getStringOrNull("avatar_key"),
    )

    private fun contactValues(row: ContactRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("name", row.name)
        put("type", row.type)
        put("phone", row.phone)
        put("email", row.email)
        put("address", row.address)
        put("linked_user_id", row.linkedUserId)
        put("photo_url", row.photoUrl)
        put("notes", row.notes)
        put("created_at", row.createdAt)
        put("updated_at", row.updatedAt)
        put("upi_id", row.upiId)
        put("link_status", row.linkStatus)
        put("avatar_key", row.avatarKey)
    }

    override suspend fun listContacts(userId: String): List<ContactRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM contacts WHERE user_id = ? ORDER BY name ASC", arrayOf(userId), ::cursorToContact)
    }

    override suspend fun listLedgerContacts(userId: String): List<LedgerContactRow> =
        listContacts(userId).map { LedgerContactRow(it.id, it.name) }

    override suspend fun listReportContacts(userId: String): List<ReportContactRow> =
        listContacts(userId).map { ReportContactRow(it.id, it.name) }

    override suspend fun insertContact(row: ContactInsert): ContactRow = withContext(Dispatchers.IO) {
        val now = nowIso()
        val created = ContactRow(
            id = newId(),
            userId = row.userId,
            name = row.name,
            type = row.type,
            phone = row.phone,
            email = row.email,
            address = row.address,
            photoUrl = row.photoUrl,
            notes = row.notes,
            createdAt = now,
            updatedAt = now,
            upiId = row.upiId,
            linkStatus = row.linkStatus,
            avatarKey = row.avatarKey,
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("contacts", null, contactValues(created), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "contacts", created.id, "upsert", localSyncJson.encodeToString(created))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        created
    }

    override suspend fun updateContact(userId: String, id: String, row: ContactUpdate): ContactRow =
        withContext(Dispatchers.IO) {
            val existing = queryList(
                "SELECT * FROM contacts WHERE id = ? AND user_id = ? LIMIT 1",
                arrayOf(id, userId),
                ::cursorToContact,
            ).firstOrNull() ?: throw IllegalArgumentException("Contact not found")
            val updated = existing.copy(
                name = row.name,
                type = row.type,
                phone = row.phone,
                email = row.email,
                address = row.address,
                notes = row.notes,
                photoUrl = row.photoUrl,
                updatedAt = row.updatedAt,
                upiId = row.upiId ?: existing.upiId,
                linkStatus = row.linkStatus ?: existing.linkStatus,
                avatarKey = row.avatarKey,
            )
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict("contacts", null, contactValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "contacts", updated.id, "upsert", localSyncJson.encodeToString(updated))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            updated
        }

    override suspend fun upsertContactFromCloud(row: ContactRow): Unit = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("contacts", null, contactValues(row), SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ── Bills & Attachments ───────────────────────────────────────────────────────────────────

    private fun cursorToBill(c: Cursor) = BillRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        ledgerEntryId = c.getStringOrNull("ledger_entry_id"),
        contactId = c.getStringOrNull("contact_id"),
        attachmentId = c.getStringOrNull("attachment_id"),
        billNumber = c.getStringOrNull("bill_number"),
        billDate = c.getStringOrNull("bill_date"),
        billAmount = c.getDoubleOrNull("bill_amount"),
        notes = c.getStringOrNull("notes"),
        imageUrl = c.getStringOrNull("image_url").orEmpty(),
        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
        updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
    )

    private fun billValues(row: BillRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("ledger_entry_id", row.ledgerEntryId)
        put("contact_id", row.contactId)
        put("attachment_id", row.attachmentId)
        put("bill_number", row.billNumber)
        put("bill_date", row.billDate)
        if (row.billAmount != null) put("bill_amount", row.billAmount) else putNull("bill_amount")
        put("notes", row.notes)
        put("image_url", row.imageUrl)
        put("created_at", row.createdAt)
        put("updated_at", row.updatedAt)
    }

    override suspend fun listBills(userId: String): List<BillRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM ledger_bills WHERE user_id = ? ORDER BY created_at DESC", arrayOf(userId), ::cursorToBill)
    }

    override suspend fun listBillRefs(userId: String): List<LedgerBillRefRow> =
        listBills(userId).map { LedgerBillRefRow(it.ledgerEntryId) }

    override suspend fun insertBill(row: BillInsert): BillRow = withContext(Dispatchers.IO) {
        val now = nowIso()
        val created = BillRow(
            id = newId(),
            userId = row.userId,
            ledgerEntryId = row.ledgerEntryId,
            contactId = row.contactId,
            attachmentId = row.attachmentId,
            billNumber = row.billNumber,
            billDate = row.billDate,
            billAmount = row.billAmount,
            notes = row.notes,
            imageUrl = row.imageUrl,
            createdAt = now,
            updatedAt = now,
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("ledger_bills", null, billValues(created), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "ledger_bills", created.id, "upsert", localSyncJson.encodeToString(created))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        created
    }

    override suspend fun updateBill(userId: String, id: String, row: BillUpdate): BillRow = withContext(Dispatchers.IO) {
        val existing = queryList(
            "SELECT * FROM ledger_bills WHERE id = ? AND user_id = ? LIMIT 1",
            arrayOf(id, userId),
            ::cursorToBill,
        ).firstOrNull() ?: throw IllegalArgumentException("Bill not found")
        val updated = existing.copy(
            ledgerEntryId = row.ledgerEntryId,
            contactId = row.contactId,
            billNumber = row.billNumber,
            billDate = row.billDate,
            billAmount = row.billAmount,
            notes = row.notes,
            imageUrl = row.imageUrl,
            updatedAt = row.updatedAt,
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("ledger_bills", null, billValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "ledger_bills", updated.id, "upsert", localSyncJson.encodeToString(updated))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        updated
    }

    override suspend fun upsertBillFromCloud(row: BillRow): Unit = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("ledger_bills", null, billValues(row), SQLiteDatabase.CONFLICT_REPLACE)
    }

    override suspend fun listAttachments(userId: String): List<AttachmentRow> = withContext(Dispatchers.IO) {
        queryList(
            "SELECT * FROM attachments WHERE user_id = ?",
            arrayOf(userId),
        ) { c ->
            AttachmentRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                userId = c.getString(c.getColumnIndexOrThrow("user_id")),
                folder = c.getString(c.getColumnIndexOrThrow("folder")),
                publicId = c.getString(c.getColumnIndexOrThrow("public_id")),
                url = c.getString(c.getColumnIndexOrThrow("url")),
                resourceType = c.getStringOrNull("resource_type") ?: "image",
                mimeType = c.getStringOrNull("mime_type") ?: "image/*",
                bytes = c.getLongOrNull("bytes") ?: 0L,
                entityType = c.getStringOrNull("entity_type") ?: "",
                entityId = c.getStringOrNull("entity_id") ?: "",
                storageProvider = c.getStringOrNull("storage_provider") ?: "supabase",
                objectPath = c.getStringOrNull("object_path"),
                visibility = c.getStringOrNull("visibility") ?: "private",
            )
        }
    }

    override suspend fun listTransactionAttachmentRefs(userId: String): List<AttachmentRefRow> =
        withContext(Dispatchers.IO) {
            queryList(
                "SELECT entity_id FROM attachments WHERE user_id = ? AND entity_type = 'transaction'",
                arrayOf(userId),
            ) { c -> AttachmentRefRow(c.getStringOrNull("entity_id")) }
        }

    override suspend fun insertAttachment(row: AttachmentInsert): AttachmentRow = withContext(Dispatchers.IO) {
        val now = nowIso()
        val created = AttachmentRow(
            id = newId(),
            userId = row.userId,
            folder = row.folder,
            publicId = row.publicId,
            url = row.url,
            resourceType = row.resourceType,
            mimeType = row.mimeType,
            bytes = row.bytes,
            entityType = row.entityType,
            entityId = row.entityId,
            storageProvider = row.storageProvider,
            objectPath = row.objectPath,
            visibility = row.visibility,
        )
        val cv = ContentValues().apply {
            put("id", created.id)
            put("user_id", created.userId)
            put("folder", created.folder)
            put("public_id", created.publicId)
            put("url", created.url)
            put("resource_type", created.resourceType)
            put("mime_type", created.mimeType)
            if (created.bytes != null) put("bytes", created.bytes) else putNull("bytes")
            put("entity_type", created.entityType)
            put("entity_id", created.entityId)
            put("storage_provider", created.storageProvider)
            put("object_path", created.objectPath)
            put("visibility", created.visibility)
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("attachments", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            val isLocal = row.url.startsWith("file://") || row.url.startsWith("/")
            val stCv = ContentValues().apply {
                put("attachment_id", created.id)
                put("local_file_path", if (isLocal) row.url else "")
                put("upload_status", if (isLocal && row.objectPath.isNullOrBlank()) "pending_upload" else "uploaded")
                put("retry_count", 0)
                putNull("last_upload_error")
                put("local_cache_status", if (isLocal) "cached" else "missing")
                put("updated_at", now)
            }
            db.insertWithOnConflict("local_attachment_state", null, stCv, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        created
    }

    override suspend fun updateAttachmentEntity(userId: String, attachmentId: String, row: AttachmentEntityUpdate): Unit =
        withContext(Dispatchers.IO) {
            val cv = ContentValues().apply { put("entity_id", row.entityId) }
            writableDatabase.update("attachments", cv, "id = ? AND user_id = ?", arrayOf(attachmentId, userId))
        }

    override suspend fun deleteAttachmentsForEntity(userId: String, entityType: String, entityId: String): Unit =
        withContext(Dispatchers.IO) {
            val ids = queryList(
                "SELECT id FROM attachments WHERE user_id = ? AND entity_type = ? AND entity_id = ?",
                arrayOf(userId, entityType, entityId),
            ) { c -> c.getString(c.getColumnIndexOrThrow("id")) }
            if (ids.isEmpty()) return@withContext
            val db = writableDatabase
            db.beginTransaction()
            try {
                for (attId in ids) {
                    db.delete("local_attachment_state", "attachment_id = ?", arrayOf(attId))
                    db.delete("attachments", "id = ? AND user_id = ?", arrayOf(attId, userId))
                    enqueue(db, "attachments", attId, "delete", "{}")
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

    // ── Categories & Priorities (with first-run offline defaults) ─────────────────────────────

    private fun cursorToCategory(c: Cursor) = CategoryRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        name = c.getString(c.getColumnIndexOrThrow("name")),
        isActive = c.getInt(c.getColumnIndexOrThrow("is_active")) != 0,
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        groupId = c.getStringOrNull("group_id"),
        kind = c.getString(c.getColumnIndexOrThrow("kind")),
        color = c.getStringOrNull("color"),
        icon = c.getStringOrNull("icon"),
        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
        updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
    )

    private fun categoryValues(row: CategoryRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("name", row.name)
        put("is_active", if (row.isActive) 1 else 0)
        put("group_id", row.groupId)
        put("kind", row.kind)
        put("color", row.color)
        put("icon", row.icon)
        put("created_at", row.createdAt)
        put("updated_at", row.updatedAt)
    }

    private fun seedDefaultCategoriesIfEmpty(userId: String) {
        if (queryCount("SELECT COUNT(*) FROM categories WHERE user_id = ?", arrayOf(userId)) > 0) return
        val now = nowIso()
        val defaults = listOf(
            Triple("Food & Dining", "expense", "#F97316"),
            Triple("Groceries", "expense", "#22C55E"),
            Triple("Transport", "expense", "#3B82F6"),
            Triple("Housing & Rent", "expense", "#8B5CF6"),
            Triple("Utilities & Bills", "expense", "#06B6D4"),
            Triple("Shopping", "expense", "#EC4899"),
            Triple("Health", "expense", "#EF4444"),
            Triple("Entertainment", "expense", "#A855F7"),
            Triple("Salary", "income", "#10B981"),
            Triple("Freelance", "income", "#14B8A6"),
            Triple("Other Income", "income", "#6366F1"),
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            for ((name, kind, color) in defaults) {
                val cat = CategoryRow(
                    id = newId(),
                    name = name,
                    isActive = true,
                    userId = userId,
                    kind = kind,
                    color = color,
                    createdAt = now,
                    updatedAt = now,
                )
                db.insertWithOnConflict("categories", null, categoryValues(cat), SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun listCategories(userId: String, activeOnly: Boolean): List<CategoryRow> =
        withContext(Dispatchers.IO) {
            seedDefaultCategoriesIfEmpty(userId)
            if (activeOnly) {
                queryList(
                    "SELECT * FROM categories WHERE user_id = ? AND is_active = 1 ORDER BY name ASC",
                    arrayOf(userId),
                    ::cursorToCategory,
                )
            } else {
                queryList(
                    "SELECT * FROM categories WHERE user_id = ? ORDER BY name ASC",
                    arrayOf(userId),
                    ::cursorToCategory,
                )
            }
        }

    override suspend fun insertCategory(row: CategoryInsert): CategoryRow = withContext(Dispatchers.IO) {
        val now = nowIso()
        val created = CategoryRow(
            id = newId(),
            name = row.name,
            isActive = row.isActive,
            userId = row.userId,
            groupId = row.groupId,
            kind = row.kind,
            color = row.color,
            icon = row.icon,
            createdAt = now,
            updatedAt = now,
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("categories", null, categoryValues(created), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "categories", created.id, "upsert", localSyncJson.encodeToString(created))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        created
    }

    override suspend fun updateCategory(userId: String, id: String, row: CategoryUpdate): CategoryRow =
        withContext(Dispatchers.IO) {
            val existing = queryList(
                "SELECT * FROM categories WHERE id = ? AND user_id = ? LIMIT 1",
                arrayOf(id, userId),
                ::cursorToCategory,
            ).firstOrNull() ?: throw IllegalArgumentException("Category not found")
            val updated = existing.copy(name = row.name, updatedAt = row.updatedAt)
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict("categories", null, categoryValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "categories", updated.id, "upsert", localSyncJson.encodeToString(updated))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            updated
        }

    override suspend fun updateCategoryDetails(
        userId: String,
        id: String,
        row: CategoryDetailsUpdate,
    ): CategoryRow = withContext(Dispatchers.IO) {
        val existing = queryList(
            "SELECT * FROM categories WHERE id = ? AND user_id = ? LIMIT 1",
            arrayOf(id, userId),
            ::cursorToCategory,
        ).firstOrNull() ?: throw IllegalArgumentException("Category not found")
        val updated = existing.copy(
            name = row.name,
            color = row.color,
            icon = row.icon,
            updatedAt = row.updatedAt,
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("categories", null, categoryValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "categories", updated.id, "upsert", localSyncJson.encodeToString(updated))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        updated
    }

    override suspend fun listCategoryUsageCounts(userId: String): Map<String, CategoryUsageCount> =
        withContext(Dispatchers.IO) {
            val map = mutableMapOf<String, CategoryUsageCount>()
            readableDatabase.rawQuery(
                "SELECT category_id, COUNT(*) FROM ledger_entries WHERE user_id = ? AND deleted_at IS NULL AND category_id IS NOT NULL GROUP BY category_id",
                arrayOf(userId),
            ).use { c ->
                while (c.moveToNext()) {
                    val cid = c.getString(0) ?: continue
                    val count = c.getInt(1)
                    map[cid] = (map[cid] ?: CategoryUsageCount()).copy(transactionCount = count)
                }
            }
            readableDatabase.rawQuery(
                "SELECT category_id, COUNT(*) FROM budgets WHERE user_id = ? AND deleted_at IS NULL AND category_id IS NOT NULL GROUP BY category_id",
                arrayOf(userId),
            ).use { c ->
                while (c.moveToNext()) {
                    val cid = c.getString(0) ?: continue
                    val count = c.getInt(1)
                    map[cid] = (map[cid] ?: CategoryUsageCount()).copy(budgetCount = count)
                }
            }
            readableDatabase.rawQuery(
                "SELECT category_id, COUNT(*) FROM subscriptions WHERE user_id = ? AND category_id IS NOT NULL GROUP BY category_id",
                arrayOf(userId),
            ).use { c ->
                while (c.moveToNext()) {
                    val cid = c.getString(0) ?: continue
                    val count = c.getInt(1)
                    map[cid] = (map[cid] ?: CategoryUsageCount()).copy(subscriptionCount = count)
                }
            }
            map
        }

    override suspend fun reassignCategory(
        userId: String,
        fromCategoryId: String,
        toCategoryId: String?,
    ) = withContext(Dispatchers.IO) {
        val db = writableDatabase
        val now = nowIso()
        db.beginTransaction()
        try {
            val txRows = queryList(
                "SELECT * FROM ledger_entries WHERE user_id = ? AND category_id = ?",
                arrayOf(userId, fromCategoryId),
                ::cursorToTransaction,
            )
            txRows.forEach { tx ->
                val updated = tx.copy(categoryId = toCategoryId)
                db.insertWithOnConflict("ledger_entries", null, transactionValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
            }
            val budgetRows = queryList(
                "SELECT * FROM budgets WHERE user_id = ? AND category_id = ?",
                arrayOf(userId, fromCategoryId),
                ::cursorToBudget,
            )
            budgetRows.forEach { b ->
                val updated = b.copy(categoryId = toCategoryId, updatedAt = now)
                db.insertWithOnConflict("budgets", null, budgetValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "budgets", updated.id, "upsert", localSyncJson.encodeToString(updated))
            }
            val subCv = ContentValues().apply {
                if (toCategoryId == null) putNull("category_id") else put("category_id", toCategoryId)
                put("updated_at", now)
            }
            db.update("subscriptions", subCv, "user_id = ? AND category_id = ?", arrayOf(userId, fromCategoryId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun deleteCategory(userId: String, id: String) = withContext(Dispatchers.IO) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("categories", "id = ? AND user_id = ?", arrayOf(id, userId))
            enqueue(db, "categories", id, "delete", "{}")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun upsertCategoryFromCloud(row: CategoryRow): Unit = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("categories", null, categoryValues(row), SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun cursorToPriority(c: Cursor) = PriorityRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        name = c.getString(c.getColumnIndexOrThrow("name")),
        rank = c.getInt(c.getColumnIndexOrThrow("rank")),
        color = c.getStringOrNull("color"),
        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
    )

    private fun priorityValues(row: PriorityRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("name", row.name)
        put("rank", row.rank)
        put("color", row.color)
        put("created_at", row.createdAt)
    }

    private fun seedDefaultPrioritiesIfEmpty(userId: String) {
        if (queryCount("SELECT COUNT(*) FROM priorities WHERE user_id = ?", arrayOf(userId)) > 0) return
        val now = nowIso()
        val defaults = listOf(
            Triple("Low", 1, "#34C759"),
            Triple("Medium", 2, "#FF9F0A"),
            Triple("High", 3, "#0A84FF"),
            Triple("Critical", 4, "#FF3B30"),
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            for ((name, rank, color) in defaults) {
                val p = PriorityRow(newId(), userId, name, rank, color, now)
                db.insertWithOnConflict("priorities", null, priorityValues(p), SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun listPriorities(userId: String): List<PriorityRow> = withContext(Dispatchers.IO) {
        seedDefaultPrioritiesIfEmpty(userId)
        queryList("SELECT * FROM priorities WHERE user_id = ? ORDER BY rank ASC", arrayOf(userId), ::cursorToPriority)
    }

    override suspend fun insertPriority(row: PriorityInsert): PriorityRow = withContext(Dispatchers.IO) {
        val created = PriorityRow(newId(), row.userId, row.name, row.rank, row.color, nowIso())
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("priorities", null, priorityValues(created), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "priorities", created.id, "upsert", localSyncJson.encodeToString(created))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        created
    }

    override suspend fun updatePriority(userId: String, id: String, row: PriorityUpdate): PriorityRow =
        withContext(Dispatchers.IO) {
            val existing = queryList(
                "SELECT * FROM priorities WHERE id = ? AND user_id = ? LIMIT 1",
                arrayOf(id, userId),
                ::cursorToPriority,
            ).firstOrNull() ?: throw IllegalArgumentException("Priority not found")
            val updated = existing.copy(name = row.name)
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict("priorities", null, priorityValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
                enqueue(db, "priorities", updated.id, "upsert", localSyncJson.encodeToString(updated))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            updated
        }

    override suspend fun updatePriorityDetails(
        userId: String,
        id: String,
        row: PriorityDetailsUpdate,
    ): PriorityRow = withContext(Dispatchers.IO) {
        val existing = queryList(
            "SELECT * FROM priorities WHERE id = ? AND user_id = ? LIMIT 1",
            arrayOf(id, userId),
            ::cursorToPriority,
        ).firstOrNull() ?: throw IllegalArgumentException("Priority not found")
        val updated = existing.copy(name = row.name, rank = row.rank, color = row.color)
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("priorities", null, priorityValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "priorities", updated.id, "upsert", localSyncJson.encodeToString(updated))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        updated
    }

    override suspend fun deletePriority(userId: String, id: String) = withContext(Dispatchers.IO) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("priorities", "id = ? AND user_id = ?", arrayOf(id, userId))
            enqueue(db, "priorities", id, "delete", "{}")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun upsertPriorityFromCloud(row: PriorityRow): Unit = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("priorities", null, priorityValues(row), SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ── Subscriptions ────────────────────────────────────────────────────────────────────────

    private fun cursorToSubscription(c: Cursor) = SubscriptionRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        name = c.getString(c.getColumnIndexOrThrow("name")),
        amount = c.getDouble(c.getColumnIndexOrThrow("amount")),
        currency = c.getString(c.getColumnIndexOrThrow("currency")),
        billingCycle = c.getString(c.getColumnIndexOrThrow("billing_cycle")),
        nextRenewalDate = c.getString(c.getColumnIndexOrThrow("next_renewal_date")),
        status = c.getString(c.getColumnIndexOrThrow("status")),
        walletId = c.getStringOrNull("wallet_id"),
        categoryId = c.getStringOrNull("category_id"),
        reminderDaysBefore = c.getInt(c.getColumnIndexOrThrow("reminder_days_before")),
        notes = c.getStringOrNull("notes"),
        lastPaidDate = c.getStringOrNull("last_paid_date"),
        color = c.getStringOrNull("color"),
        icon = c.getStringOrNull("icon"),
        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
        updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
    )

    private fun subscriptionValues(row: SubscriptionRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("name", row.name)
        put("amount", row.amount)
        put("currency", row.currency)
        put("billing_cycle", row.billingCycle)
        put("next_renewal_date", row.nextRenewalDate)
        put("status", row.status)
        put("wallet_id", row.walletId)
        put("category_id", row.categoryId)
        put("reminder_days_before", row.reminderDaysBefore)
        put("notes", row.notes)
        put("last_paid_date", row.lastPaidDate)
        put("color", row.color)
        put("icon", row.icon)
        put("created_at", row.createdAt)
        put("updated_at", row.updatedAt)
    }

    override suspend fun listSubscriptions(userId: String): List<SubscriptionRow> = withContext(Dispatchers.IO) {
        queryList(
            "SELECT * FROM subscriptions WHERE user_id = ? ORDER BY next_renewal_date ASC",
            arrayOf(userId),
            ::cursorToSubscription,
        )
    }

    override suspend fun insertSubscription(row: SubscriptionInsert): SubscriptionRow = withContext(Dispatchers.IO) {
        val now = nowIso()
        val created = SubscriptionRow(
            id = newId(),
            userId = row.userId,
            name = row.name,
            amount = row.amount,
            currency = row.currency,
            billingCycle = row.billingCycle,
            nextRenewalDate = row.nextRenewalDate,
            status = row.status,
            walletId = row.walletId,
            categoryId = row.categoryId,
            reminderDaysBefore = row.reminderDaysBefore,
            notes = row.notes,
            lastPaidDate = null,
            color = row.color,
            icon = row.icon,
            createdAt = now,
            updatedAt = now,
        )
        writableDatabase.insertWithOnConflict("subscriptions", null, subscriptionValues(created), SQLiteDatabase.CONFLICT_REPLACE)
        created
    }

    override suspend fun updateSubscription(
        userId: String,
        id: String,
        row: SubscriptionUpdate,
    ): SubscriptionRow = withContext(Dispatchers.IO) {
        val existing = queryList(
            "SELECT * FROM subscriptions WHERE id = ? AND user_id = ? LIMIT 1",
            arrayOf(id, userId),
            ::cursorToSubscription,
        ).firstOrNull() ?: throw IllegalArgumentException("Subscription not found")
        val updated = existing.copy(
            name = row.name,
            amount = row.amount,
            currency = row.currency,
            billingCycle = row.billingCycle,
            nextRenewalDate = row.nextRenewalDate,
            status = row.status,
            walletId = row.walletId,
            categoryId = row.categoryId,
            reminderDaysBefore = row.reminderDaysBefore,
            notes = row.notes,
            lastPaidDate = row.lastPaidDate,
            color = row.color,
            icon = row.icon,
            updatedAt = row.updatedAt,
        )
        writableDatabase.insertWithOnConflict("subscriptions", null, subscriptionValues(updated), SQLiteDatabase.CONFLICT_REPLACE)
        updated
    }

    override suspend fun deleteSubscription(userId: String, id: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete("subscriptions", "id = ? AND user_id = ?", arrayOf(id, userId))
        Unit
    }

    // ---- AutoCapture inbox (captured_items + capture_rules) ----

    private fun cursorToCapturedItem(c: Cursor) = CapturedItemRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        dedupHash = c.getString(c.getColumnIndexOrThrow("dedup_hash")),
        source = c.getString(c.getColumnIndexOrThrow("source")),
        sender = c.getString(c.getColumnIndexOrThrow("sender")),
        capturedAt = c.getString(c.getColumnIndexOrThrow("captured_at")),
        rawBody = c.getStringOrNull("raw_body"),
        parsed = parseJsonObj(c.getStringOrNull("parsed")),
        confidence = c.getString(c.getColumnIndexOrThrow("confidence")),
        status = c.getString(c.getColumnIndexOrThrow("status")),
        linkedTransactionId = c.getStringOrNull("linked_transaction_id"),
        possibleDuplicate = c.getInt(c.getColumnIndexOrThrow("possible_duplicate")) != 0,
        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
    )

    private fun capturedItemValues(row: CapturedItemRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("dedup_hash", row.dedupHash)
        put("source", row.source)
        put("sender", row.sender)
        put("captured_at", row.capturedAt)
        put("raw_body", row.rawBody)
        put("parsed", encodeJsonObj(row.parsed))
        put("confidence", row.confidence)
        put("status", row.status)
        put("linked_transaction_id", row.linkedTransactionId)
        put("possible_duplicate", if (row.possibleDuplicate) 1 else 0)
        put("created_at", row.createdAt)
    }

    private fun cursorToCaptureRule(c: Cursor) = CaptureRuleRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        merchantKeyword = c.getString(c.getColumnIndexOrThrow("merchant_keyword")),
        category = c.getStringOrNull("category"),
        accountId = c.getStringOrNull("account_id"),
        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
    )

    private fun captureRuleValues(row: CaptureRuleRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("merchant_keyword", row.merchantKeyword)
        put("category", row.category)
        put("account_id", row.accountId)
        put("created_at", row.createdAt)
    }

    override suspend fun listCapturedItems(userId: String, status: String?, limit: Int?): List<CapturedItemRow> = withContext(Dispatchers.IO) {
        val lim = limit?.takeIf { it > 0 }
        when {
            status == null && lim != null ->
                queryList(
                    "SELECT * FROM captured_items WHERE user_id = ? ORDER BY captured_at DESC LIMIT ?",
                    arrayOf(userId, lim.toString()),
                    ::cursorToCapturedItem,
                )
            status == null ->
                queryList("SELECT * FROM captured_items WHERE user_id = ? ORDER BY captured_at DESC", arrayOf(userId), ::cursorToCapturedItem)
            lim != null ->
                queryList(
                    "SELECT * FROM captured_items WHERE user_id = ? AND status = ? ORDER BY captured_at DESC LIMIT ?",
                    arrayOf(userId, status, lim.toString()),
                    ::cursorToCapturedItem,
                )
            else ->
                queryList("SELECT * FROM captured_items WHERE user_id = ? AND status = ? ORDER BY captured_at DESC", arrayOf(userId, status), ::cursorToCapturedItem)
        }
    }

    override suspend fun insertCapturedItem(row: CapturedItemRow): CapturedItemRow = withContext(Dispatchers.IO) {
        val created = row.copy(id = row.id.ifBlank { newId() }, createdAt = row.createdAt.ifBlank { nowIso() })
        writableDatabase.insertWithOnConflict("captured_items", null, capturedItemValues(created), SQLiteDatabase.CONFLICT_IGNORE)
        queryList(
            "SELECT * FROM captured_items WHERE user_id = ? AND dedup_hash = ? LIMIT 1",
            arrayOf(created.userId, created.dedupHash),
            ::cursorToCapturedItem,
        ).firstOrNull() ?: created
    }

    override suspend fun updateCapturedItemStatus(userId: String, id: String, update: CapturedStatusUpdate) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("status", update.status)
            update.linkedTransactionId?.let { put("linked_transaction_id", it) }
            if (update.clearRawBody) {
                putNull("raw_body")
            } else if (update.rawBody != null) {
                put("raw_body", update.rawBody)
            }
        }
        writableDatabase.update("captured_items", values, "user_id = ? AND id = ?", arrayOf(userId, id))
        Unit
    }

    override suspend fun updateCapturedItemParsed(userId: String, id: String, update: CapturedParsedUpdate) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("parsed", encodeJsonObj(update.parsed))
            put("confidence", update.confidence)
        }
        writableDatabase.update("captured_items", values, "user_id = ? AND id = ?", arrayOf(userId, id))
        Unit
    }

    override suspend fun listCaptureRules(userId: String): List<CaptureRuleRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM capture_rules WHERE user_id = ? ORDER BY id ASC", arrayOf(userId), ::cursorToCaptureRule)
    }

    override suspend fun upsertCaptureRule(row: CaptureRuleRow): CaptureRuleRow = withContext(Dispatchers.IO) {
        val existingId = queryList(
            "SELECT * FROM capture_rules WHERE user_id = ? AND merchant_keyword = ? LIMIT 1",
            arrayOf(row.userId, row.merchantKeyword),
            ::cursorToCaptureRule,
        ).firstOrNull()?.id
        val stored = row.copy(
            id = row.id.ifBlank { existingId ?: newId() },
            createdAt = row.createdAt.ifBlank { nowIso() },
        )
        writableDatabase.insertWithOnConflict("capture_rules", null, captureRuleValues(stored), SQLiteDatabase.CONFLICT_REPLACE)
        stored
    }

    override suspend fun deleteCaptureRule(userId: String, id: String) = withContext(Dispatchers.IO) {
        writableDatabase.delete("capture_rules", "user_id = ? AND id = ?", arrayOf(userId, id))
        Unit
    }

    private fun cursorToBalanceCheckpoint(c: Cursor) = WalletBalanceCheckpointRow(
        walletId = c.getString(c.getColumnIndexOrThrow("wallet_id")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        latestSmsEpochMs = c.getLong(c.getColumnIndexOrThrow("latest_sms_epoch_ms")),
        smsBalance = c.getDouble(c.getColumnIndexOrThrow("sms_balance")),
        currency = c.getString(c.getColumnIndexOrThrow("currency")),
        sender = c.getString(c.getColumnIndexOrThrow("sender")),
        smsSnippet = c.getString(c.getColumnIndexOrThrow("sms_snippet")),
        dismissedAt = c.getStringOrNull("dismissed_at"),
        updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at")),
    )

    private fun balanceCheckpointValues(row: WalletBalanceCheckpointRow) = ContentValues().apply {
        put("wallet_id", row.walletId)
        put("user_id", row.userId)
        put("latest_sms_epoch_ms", row.latestSmsEpochMs)
        put("sms_balance", row.smsBalance)
        put("currency", row.currency)
        put("sender", row.sender)
        put("sms_snippet", row.smsSnippet)
        put("dismissed_at", row.dismissedAt)
        put("updated_at", row.updatedAt)
    }

    override suspend fun upsertWalletBalanceCheckpoint(row: WalletBalanceCheckpointRow): WalletBalanceCheckpointRow =
        withContext(Dispatchers.IO) {
            val existing = queryList(
                "SELECT * FROM wallet_balance_checkpoints WHERE wallet_id = ? AND user_id = ? LIMIT 1",
                arrayOf(row.walletId, row.userId),
                ::cursorToBalanceCheckpoint,
            ).firstOrNull()
            if (existing != null && existing.latestSmsEpochMs > row.latestSmsEpochMs) {
                return@withContext existing
            }
            val nextDismissed = if (existing != null &&
                existing.latestSmsEpochMs == row.latestSmsEpochMs &&
                existing.smsBalance == row.smsBalance
            ) {
                existing.dismissedAt
            } else {
                null
            }
            val stored = row.copy(
                dismissedAt = nextDismissed,
                updatedAt = row.updatedAt.ifBlank { nowIso() },
            )
            writableDatabase.insertWithOnConflict(
                "wallet_balance_checkpoints",
                null,
                balanceCheckpointValues(stored),
                SQLiteDatabase.CONFLICT_REPLACE,
            )
            stored
        }

    override suspend fun listWalletBalanceCheckpoints(userId: String): List<WalletBalanceCheckpointRow> =
        withContext(Dispatchers.IO) {
            queryList(
                "SELECT * FROM wallet_balance_checkpoints WHERE user_id = ? ORDER BY latest_sms_epoch_ms DESC",
                arrayOf(userId),
                ::cursorToBalanceCheckpoint,
            )
        }

    override suspend fun dismissWalletBalanceCheckpoint(userId: String, walletId: String, dismissedAt: String) =
        withContext(Dispatchers.IO) {
            val cv = ContentValues().apply {
                put("dismissed_at", dismissedAt)
                put("updated_at", nowIso())
            }
            writableDatabase.update(
                "wallet_balance_checkpoints",
                cv,
                "user_id = ? AND wallet_id = ?",
                arrayOf(userId, walletId),
            )
            Unit
        }

    private fun cursorToUnrecognizedSms(c: Cursor) = UnrecognizedSmsRow(
        id = c.getString(c.getColumnIndexOrThrow("id")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        sender = c.getString(c.getColumnIndexOrThrow("sender")),
        body = c.getString(c.getColumnIndexOrThrow("body")),
        reason = c.getStringOrNull("reason"),
        receivedAt = c.getString(c.getColumnIndexOrThrow("received_at")),
        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
    )

    private fun unrecognizedSmsValues(row: UnrecognizedSmsRow) = ContentValues().apply {
        put("id", row.id)
        put("user_id", row.userId)
        put("sender", row.sender)
        put("body", row.body)
        put("reason", row.reason)
        put("received_at", row.receivedAt)
        put("created_at", row.createdAt)
    }

    override suspend fun insertUnrecognizedSms(row: UnrecognizedSmsRow): UnrecognizedSmsRow = withContext(Dispatchers.IO) {
        val created = row.copy(id = row.id.ifBlank { newId() }, createdAt = row.createdAt.ifBlank { nowIso() })
        writableDatabase.insertWithOnConflict("unrecognized_sms", null, unrecognizedSmsValues(created), SQLiteDatabase.CONFLICT_REPLACE)
        created
    }

    override suspend fun listUnrecognizedSms(userId: String): List<UnrecognizedSmsRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM unrecognized_sms WHERE user_id = ? ORDER BY received_at DESC", arrayOf(userId), ::cursorToUnrecognizedSms)
    }

    // ── Exchange Rates ────────────────────────────────────────────────────────────────────────

    private fun cursorToRate(c: Cursor) = ExchangeRateRow(
        fromCurrency = c.getString(c.getColumnIndexOrThrow("from_currency")),
        toCurrency = c.getString(c.getColumnIndexOrThrow("to_currency")),
        rate = c.getDouble(c.getColumnIndexOrThrow("rate")),
        asOf = c.getString(c.getColumnIndexOrThrow("as_of")),
        id = c.getString(c.getColumnIndexOrThrow("id")),
        userId = c.getString(c.getColumnIndexOrThrow("user_id")),
        source = c.getString(c.getColumnIndexOrThrow("source")),
    )

    private fun rateValues(row: ExchangeRateRow) = ContentValues().apply {
        put("id", row.id.ifBlank { newId() })
        put("user_id", row.userId)
        put("from_currency", row.fromCurrency)
        put("to_currency", row.toCurrency)
        put("rate", row.rate)
        put("as_of", row.asOf)
        put("source", row.source)
    }

    override suspend fun listExchangeRates(userId: String): List<ExchangeRateRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM exchange_rates WHERE user_id = ? ORDER BY as_of DESC", arrayOf(userId), ::cursorToRate)
    }

    override suspend fun listRatesForCurrency(userId: String, currency: String, date: String): List<ExchangeRateRow> =
        withContext(Dispatchers.IO) {
            val code = currency.trim().uppercase()
            if (code == "USD") return@withContext emptyList()
            val stored = queryList(
                """
                SELECT * FROM exchange_rates
                WHERE user_id = ? AND as_of <= ?
                  AND ((from_currency = ? AND to_currency = 'USD') OR (from_currency = 'USD' AND to_currency = ?))
                ORDER BY as_of DESC
                """.trimIndent(),
                arrayOf(userId, date, code, code),
                ::cursorToRate,
            )
            if (stored.isNotEmpty()) return@withContext stored
            listOf(
                ExchangeRateRow(
                    fromCurrency = code,
                    toCurrency = "USD",
                    rate = OfflineReferenceRates.rateToUsd(code),
                    asOf = "2020-01-01",
                    id = "offline_$code",
                    userId = userId,
                    source = "offline_default",
                ),
            )
        }

    override suspend fun insertExchangeRate(row: ExchangeRateInsert): ExchangeRateRow = withContext(Dispatchers.IO) {
        val created = ExchangeRateRow(
            fromCurrency = row.fromCurrency,
            toCurrency = row.toCurrency,
            rate = row.rate,
            asOf = row.asOf,
            id = newId(),
            userId = row.userId,
            source = row.source,
        )
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("exchange_rates", null, rateValues(created), SQLiteDatabase.CONFLICT_REPLACE)
            enqueue(db, "exchange_rates", created.id, "upsert", localSyncJson.encodeToString(created))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        created
    }

    override suspend fun upsertExchangeRates(userId: String, rows: List<ExchangeRateInsert>) =
        withContext(Dispatchers.IO) {
            val db = writableDatabase
            db.beginTransaction()
            try {
                for (row in rows) {
                    db.delete(
                        "exchange_rates",
                        "user_id = ? AND from_currency = ? AND to_currency = ? AND as_of = ?",
                        arrayOf(userId, row.fromCurrency, row.toCurrency, row.asOf),
                    )
                    val created = ExchangeRateRow(
                        fromCurrency = row.fromCurrency,
                        toCurrency = row.toCurrency,
                        rate = row.rate,
                        asOf = row.asOf,
                        id = newId(),
                        userId = row.userId,
                        source = row.source,
                    )
                    db.insertWithOnConflict("exchange_rates", null, rateValues(created), SQLiteDatabase.CONFLICT_REPLACE)
                    enqueue(db, "exchange_rates", created.id, "upsert", localSyncJson.encodeToString(created))
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

    override suspend fun upsertExchangeRateFromCloud(row: ExchangeRateRow): Unit = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict("exchange_rates", null, rateValues(row), SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ── Activity & Notifications ──────────────────────────────────────────────────────────────

    override suspend fun listActivity(userId: String, groupId: String?): List<ActivityRow> =
        withContext(Dispatchers.IO) {
            if (groupId != null) {
                queryList(
                    "SELECT * FROM activity_events WHERE group_id = ? ORDER BY created_at DESC LIMIT 200",
                    arrayOf(groupId),
                ) { c ->
                    ActivityRow(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        kind = c.getString(c.getColumnIndexOrThrow("kind")),
                        summary = c.getString(c.getColumnIndexOrThrow("summary")),
                        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
                        groupId = c.getStringOrNull("group_id"),
                        entityType = c.getStringOrNull("entity_type"),
                        entityId = c.getStringOrNull("entity_id"),
                    )
                }
            } else {
                queryList(
                    "SELECT * FROM activity_events WHERE user_id = ? ORDER BY created_at DESC LIMIT 200",
                    arrayOf(userId),
                ) { c ->
                    ActivityRow(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        kind = c.getString(c.getColumnIndexOrThrow("kind")),
                        summary = c.getString(c.getColumnIndexOrThrow("summary")),
                        createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
                        groupId = c.getStringOrNull("group_id"),
                        entityType = c.getStringOrNull("entity_type"),
                        entityId = c.getStringOrNull("entity_id"),
                    )
                }
            }
        }

    override suspend fun listActivityInserts(userId: String): List<ActivityInsert> =
        listActivity(userId, null).map {
            ActivityInsert(userId, it.kind, it.summary, it.entityType ?: "ledger", it.entityId)
        }

    override suspend fun insertActivity(row: ActivityInsert): ActivityInsert = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", newId())
            put("user_id", row.userId)
            put("kind", row.kind)
            put("summary", row.summary)
            put("created_at", nowIso())
            putNull("group_id")
            put("entity_type", row.entityType)
            put("entity_id", row.entityId)
        }
        writableDatabase.insertWithOnConflict("activity_events", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        row
    }

    override suspend fun listNotifications(userId: String): List<NotificationRow> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM notifications WHERE user_id = ? ORDER BY created_at DESC LIMIT 100", arrayOf(userId)) { c ->
            NotificationRow(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                userId = c.getString(c.getColumnIndexOrThrow("user_id")),
                groupId = c.getStringOrNull("group_id"),
                kind = c.getString(c.getColumnIndexOrThrow("kind")),
                title = c.getString(c.getColumnIndexOrThrow("title")),
                body = c.getStringOrNull("body"),
                entityType = c.getStringOrNull("entity_type"),
                entityId = c.getStringOrNull("entity_id"),
                readAt = c.getStringOrNull("read_at"),
                createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
            )
        }
    }

    override suspend fun markNotificationRead(userId: String, id: String, readAt: String): Unit =
        withContext(Dispatchers.IO) {
            val cv = ContentValues().apply { put("read_at", readAt) }
            writableDatabase.update("notifications", cv, "id = ? AND user_id = ?", arrayOf(id, userId))
        }

    // ── Sync Queue, Migration & Stats ─────────────────────────────────────────────────────────

    override suspend fun listPendingSync(): List<SyncQueueItem> = withContext(Dispatchers.IO) {
        queryList("SELECT * FROM sync_queue ORDER BY seq ASC, created_at ASC", emptyArray()) { c ->
            SyncQueueItem(
                id = c.getString(c.getColumnIndexOrThrow("id")),
                tableName = c.getString(c.getColumnIndexOrThrow("table_name")),
                recordId = c.getString(c.getColumnIndexOrThrow("record_id")),
                operation = c.getString(c.getColumnIndexOrThrow("operation")),
                payloadJson = c.getString(c.getColumnIndexOrThrow("payload_json")),
                createdAt = c.getString(c.getColumnIndexOrThrow("created_at")),
                lastError = c.getStringOrNull("last_error"),
                seq = c.getLongOrNull("seq") ?: 0L,
                opKind = c.getStringOrNull("op_kind") ?: "state_snapshot",
                idempotencyKey = c.getStringOrNull("idempotency_key"),
            )
        }
    }

    override suspend fun markSyncComplete(queueId: String): Unit = withContext(Dispatchers.IO) {
        writableDatabase.delete("sync_queue", "id = ?", arrayOf(queueId))
    }

    override suspend fun markSyncFailed(queueId: String, error: String): Unit = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply { put("last_error", error.take(400)) }
        writableDatabase.update("sync_queue", cv, "id = ?", arrayOf(queueId))
    }

    override suspend fun adoptLocalUser(targetUserId: String) = withContext(Dispatchers.IO) {
        if (targetUserId == LOCAL_USER_ID || targetUserId.isBlank()) return@withContext
        val db = writableDatabase
        val tables = listOf(
            "wallets",
            "ledger_entries",
            "ledger_private_meta",
            "budgets",
            "budget_logs",
            "goals",
            "goal_logs",
            "contacts",
            "groups",
            "group_members",
            "settlements",
            "settlement_batches",
            "ledger_bills",
            "attachments",
            "categories",
            "priorities",
            "subscriptions",
            "exchange_rates",
            "activity_events",
            "notifications",
        )
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { put("user_id", targetUserId) }
            for (table in tables) {
                db.update(table, cv, "user_id = ?", arrayOf(LOCAL_USER_ID))
            }
            val ownerCv = ContentValues().apply { put("owner_user_id", targetUserId) }
            db.update("contact_link_local_map", ownerCv, "owner_user_id = ?", arrayOf(LOCAL_USER_ID))
            db.update("group_member_local_map", ownerCv, "owner_user_id = ?", arrayOf(LOCAL_USER_ID))
            db.update("payment_leg_private_meta", ownerCv, "owner_user_id = ?", arrayOf(LOCAL_USER_ID))

            // Migrate AutoCapture items, diagnostics & learned rules without colliding on UNIQUE constraints
            db.updateWithOnConflict("captured_items", cv, "user_id = ?", arrayOf(LOCAL_USER_ID), SQLiteDatabase.CONFLICT_IGNORE)
            db.delete("captured_items", "user_id = ?", arrayOf(LOCAL_USER_ID))
            db.updateWithOnConflict("capture_rules", cv, "user_id = ?", arrayOf(LOCAL_USER_ID), SQLiteDatabase.CONFLICT_IGNORE)
            db.delete("capture_rules", "user_id = ?", arrayOf(LOCAL_USER_ID))
            db.updateWithOnConflict("unrecognized_sms", cv, "user_id = ?", arrayOf(LOCAL_USER_ID), SQLiteDatabase.CONFLICT_IGNORE)
            db.delete("unrecognized_sms", "user_id = ?", arrayOf(LOCAL_USER_ID))
            db.updateWithOnConflict("wallet_balance_checkpoints", cv, "user_id = ?", arrayOf(LOCAL_USER_ID), SQLiteDatabase.CONFLICT_IGNORE)
            db.delete("wallet_balance_checkpoints", "user_id = ?", arrayOf(LOCAL_USER_ID))

            val credCv = ContentValues().apply { put("creditor_user_id", targetUserId) }
            db.update("ledger_entries", credCv, "creditor_user_id = ?", arrayOf(LOCAL_USER_ID))
            val debtCv = ContentValues().apply { put("debtor_user_id", targetUserId) }
            db.update("ledger_entries", debtCv, "debtor_user_id = ?", arrayOf(LOCAL_USER_ID))

            val localToken = "\"$LOCAL_USER_ID\""
            val targetToken = "\"$targetUserId\""
            db.rawQuery("SELECT id, payload_json FROM sync_queue", emptyArray()).use { c ->
                while (c.moveToNext()) {
                    val qId = c.getString(0)
                    val payload = c.getString(1)
                    if (payload.contains(localToken)) {
                        val qCv = ContentValues().apply { put("payload_json", payload.replace(localToken, targetToken)) }
                        db.update("sync_queue", qCv, "id = ?", arrayOf(qId))
                    }
                }
            }

            // Re-enqueue adopted records for cloud push
            queryList("SELECT * FROM wallets WHERE user_id = ?", arrayOf(targetUserId), ::cursorToAccount)
                .forEach { enqueue(db, "money_accounts", it.id, "upsert", localSyncJson.encodeToString(it)) }
            queryList("SELECT * FROM categories WHERE user_id = ?", arrayOf(targetUserId), ::cursorToCategory)
                .forEach { enqueue(db, "categories", it.id, "upsert", localSyncJson.encodeToString(it)) }
            queryList("SELECT * FROM priorities WHERE user_id = ?", arrayOf(targetUserId), ::cursorToPriority)
                .forEach { enqueue(db, "priorities", it.id, "upsert", localSyncJson.encodeToString(it)) }
            queryList("SELECT * FROM contacts WHERE user_id = ?", arrayOf(targetUserId), ::cursorToContact)
                .forEach { enqueue(db, "contacts", it.id, "upsert", localSyncJson.encodeToString(it)) }
            queryList(
                "SELECT * FROM ledger_entries WHERE user_id = ? OR creditor_user_id = ? OR debtor_user_id = ?",
                arrayOf(targetUserId, targetUserId, targetUserId),
                ::cursorToTransaction,
            ).forEach { enqueue(db, "ledger_entries", it.id, "upsert", localSyncJson.encodeToString(it)) }
            queryList("SELECT * FROM budgets WHERE user_id = ?", arrayOf(targetUserId), ::cursorToBudget)
                .forEach { enqueue(db, "budgets", it.id, "upsert", localSyncJson.encodeToString(it)) }
            queryList("SELECT * FROM goals WHERE user_id = ?", arrayOf(targetUserId), ::cursorToGoal)
                .forEach { enqueue(db, "goals", it.id, "upsert", localSyncJson.encodeToString(it)) }
            queryList("SELECT * FROM ledger_bills WHERE user_id = ?", arrayOf(targetUserId), ::cursorToBill)
                .forEach { enqueue(db, "ledger_bills", it.id, "upsert", localSyncJson.encodeToString(it)) }
            queryList("SELECT * FROM exchange_rates WHERE user_id = ?", arrayOf(targetUserId), ::cursorToRate)
                .forEach { enqueue(db, "exchange_rates", it.id, "upsert", localSyncJson.encodeToString(it)) }

            sharedDelegate.adoptLocalUser(db, targetUserId)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun stats(userId: String): LocalDbStats = withContext(Dispatchers.IO) {
        LocalDbStats(
            accountsCount = queryCount("SELECT COUNT(*) FROM wallets WHERE user_id = ?", arrayOf(userId)),
            transactionsCount = queryCount(
                "SELECT COUNT(*) FROM ledger_entries WHERE user_id = ? AND source = 'personal' AND deleted_at IS NULL",
                arrayOf(userId),
            ),
            budgetsCount = queryCount(
                "SELECT COUNT(*) FROM budgets WHERE user_id = ? AND deleted_at IS NULL",
                arrayOf(userId),
            ),
            goalsCount = queryCount(
                "SELECT COUNT(*) FROM goals WHERE user_id = ? AND deleted_at IS NULL",
                arrayOf(userId),
            ),
            ledgerCount = queryCount(
                "SELECT COUNT(*) FROM ledger_entries WHERE user_id = ? AND source = 'ledger' AND deleted_at IS NULL",
                arrayOf(userId),
            ),
            contactsCount = queryCount("SELECT COUNT(*) FROM contacts WHERE user_id = ?", arrayOf(userId)),
            billsCount = queryCount("SELECT COUNT(*) FROM ledger_bills WHERE user_id = ?", arrayOf(userId)),
            pendingSyncCount = queryCount("SELECT COUNT(*) FROM sync_queue", emptyArray()),
            groupsCount = queryCount("SELECT COUNT(*) FROM groups WHERE deleted_at IS NULL", emptyArray()),
        )
    }

    // ── Shared Hub, P2P Ledger, Contact Links, Groups & Cross-Settlement Delegations ──────────

    override suspend fun markAttachmentUploaded(userId: String, attachmentId: String, objectPath: String, storageProvider: String, updatedAt: String) =
        sharedDelegate.markAttachmentUploaded(userId, attachmentId, objectPath, storageProvider, updatedAt)

    override suspend fun upsertAttachmentFromCloud(row: AttachmentRow) = sharedDelegate.upsertAttachmentFromCloud(row)
    override suspend fun listLocalAttachmentStates(): List<LocalAttachmentStateRow> = sharedDelegate.listLocalAttachmentStates()
    override suspend fun upsertLocalAttachmentState(row: LocalAttachmentStateRow) = sharedDelegate.upsertLocalAttachmentState(row)

    override suspend fun listLedgerPrivateMeta(userId: String): List<LedgerPrivateMetaRow> = sharedDelegate.listLedgerPrivateMeta(userId)
    override suspend fun upsertLedgerPrivateMeta(row: LedgerPrivateMetaRow) = sharedDelegate.upsertLedgerPrivateMeta(row)
    override suspend fun upsertLedgerPrivateMetaFromCloud(row: LedgerPrivateMetaRow) = sharedDelegate.upsertLedgerPrivateMetaFromCloud(row)
    override suspend fun listLedgerEntriesForViewer(userId: String): List<TransactionRow> = sharedDelegate.listLedgerEntriesForViewer(userId)
    override suspend fun createPairedWalletLedgerEntry(
        ledgerRow: LedgerEntryInsert,
        walletTx: TransactionInsert?,
        privateNotes: String?,
        reminderAt: String?,
    ): Pair<TransactionRow, TransactionRow?> = sharedDelegate.createPairedWalletLedgerEntry(ledgerRow, walletTx, privateNotes, reminderAt)

    override suspend fun updatePairedWalletLedgerEntry(
        userId: String,
        id: String,
        ledgerUpdate: LedgerEntryUpdate,
        walletTxUpdate: TransactionUpdate?,
        walletTxInsertIfNew: TransactionInsert?,
        unlinkWallet: Boolean,
        privateNotes: String?,
        reminderAt: String?,
    ): TransactionRow = sharedDelegate.updatePairedWalletLedgerEntry(
        userId, id, ledgerUpdate, walletTxUpdate, walletTxInsertIfNew, unlinkWallet, privateNotes, reminderAt,
    )

    override suspend fun softDeletePairedLedgerEntries(userId: String, ids: List<String>, deletedAt: String, updatedAt: String, includePairedWallet: Boolean): Int =
        sharedDelegate.softDeletePairedLedgerEntries(userId, ids, deletedAt, updatedAt, includePairedWallet)

    override suspend fun restorePairedLedgerEntries(userId: String, ids: List<String>, includePairedWallet: Boolean) =
        sharedDelegate.restorePairedLedgerEntries(userId, ids, includePairedWallet)

    override suspend fun listCorrectionProposals(userId: String): List<LedgerCorrectionProposalRow> =
        sharedDelegate.listCorrectionProposals(userId)

    override suspend fun submitCorrectionProposal(proposal: LedgerCorrectionProposalRow): LedgerCorrectionProposalRow =
        sharedDelegate.submitCorrectionProposal(proposal)

    override suspend fun respondCorrectionProposal(userId: String, proposalId: String, accept: Boolean, reviewedAt: String): LedgerCorrectionProposalRow =
        sharedDelegate.respondCorrectionProposal(userId, proposalId, accept, reviewedAt)

    override suspend fun setLedgerDisputeStatus(userId: String, entryId: String, status: String, reason: String?, updatedAt: String): TransactionRow =
        sharedDelegate.setLedgerDisputeStatus(userId, entryId, status, reason, updatedAt)

    override suspend fun listContactLinks(userId: String): List<ContactLinkRow> = sharedDelegate.listContactLinks(userId)
    override suspend fun listContactLinkMaps(userId: String): List<ContactLinkLocalMapRow> = sharedDelegate.listContactLinkMaps(userId)
    override suspend fun listContactInvitations(userId: String): List<ContactInvitationRow> = sharedDelegate.listContactInvitations(userId)
    override suspend fun findPendingContactInvitationByCode(inviteCode: String): ContactInvitationRow? =
        sharedDelegate.findPendingContactInvitationByCode(inviteCode)
    override suspend fun listSharingConsents(contactLinkId: String): List<LedgerSharingConsentRow> = sharedDelegate.listSharingConsents(contactLinkId)
    override suspend fun createContactLinkAndInvite(link: ContactLinkRow, localMap: ContactLinkLocalMapRow, invitation: ContactInvitationRow) =
        sharedDelegate.createContactLinkAndInvite(link, localMap, invitation)

    override suspend fun acceptContactLink(linkId: String, acceptorUserId: String, localContactId: String, consent: LedgerSharingConsentRow, acceptedAt: String, inviteCode: String?) =
        sharedDelegate.acceptContactLink(linkId, acceptorUserId, localContactId, consent, acceptedAt, inviteCode)

    override suspend fun updateContactLinkStatus(linkId: String, status: String, localContactId: String?, ownerUserId: String?, updatedAt: String) =
        sharedDelegate.updateContactLinkStatus(linkId, status, localContactId, ownerUserId, updatedAt)

    override suspend fun recordSharingConsent(consent: LedgerSharingConsentRow, entryIdsToShare: List<String>, peerUserId: String, localUserIsCreditorIds: Set<String>) =
        sharedDelegate.recordSharingConsent(consent, entryIdsToShare, peerUserId, localUserIsCreditorIds)

    override suspend fun listGroups(userId: String): List<GroupRow> = sharedDelegate.listGroups(userId)
    override suspend fun upsertGroup(row: GroupRow, initialAdmin: GroupMemberRow?) = sharedDelegate.upsertGroup(row, initialAdmin)
    override suspend fun listGroupMembers(groupIds: List<String>): List<GroupMemberRow> = sharedDelegate.listGroupMembers(groupIds)
    override suspend fun upsertGroupMember(row: GroupMemberRow) = sharedDelegate.upsertGroupMember(row)
    override suspend fun listGroupMemberMaps(userId: String): List<GroupMemberLocalMapRow> = sharedDelegate.listGroupMemberMaps(userId)
    override suspend fun upsertGroupMemberMap(row: GroupMemberLocalMapRow) = sharedDelegate.upsertGroupMemberMap(row)
    override suspend fun listGroupInvitations(groupId: String): List<GroupMemberInvitationRow> = sharedDelegate.listGroupInvitations(groupId)
    override suspend fun insertGroupInvitation(row: GroupMemberInvitationRow) = sharedDelegate.insertGroupInvitation(row)
    override suspend fun claimGroupPlaceholder(groupId: String, groupMemberId: String, claimUserId: String, displayName: String, tokenHash: String?, nowIso: String): GroupMemberRow =
        sharedDelegate.claimGroupPlaceholder(groupId, groupMemberId, claimUserId, displayName, tokenHash, nowIso)

    override suspend fun listSplitExpenses(groupIds: List<String>): List<SplitExpenseRow> = sharedDelegate.listSplitExpenses(groupIds)
    override suspend fun listSplitShares(groupIds: List<String>): List<SplitShareRow> = sharedDelegate.listSplitShares(groupIds)
    override suspend fun saveSplitExpenseWithShares(expense: SplitExpenseRow, shares: List<SplitShareRow>, isUpdate: Boolean) =
        sharedDelegate.saveSplitExpenseWithShares(expense, shares, isUpdate)

    override suspend fun softDeleteSplitExpense(userId: String, expenseId: String, deletedAt: String) =
        sharedDelegate.softDeleteSplitExpense(userId, expenseId, deletedAt)

    override suspend fun restoreSplitExpense(userId: String, expenseId: String) =
        sharedDelegate.restoreSplitExpense(userId, expenseId)

    override suspend fun listSettlements(groupIds: List<String>): List<SettlementRow> = sharedDelegate.listSettlements(groupIds)
    override suspend fun insertSettlement(row: SettlementRow): SettlementRow = sharedDelegate.insertSettlement(row)
    override suspend fun softDeleteSettlement(id: String, deletedAt: String) = sharedDelegate.softDeleteSettlement(id, deletedAt)
    override suspend fun restoreSettlement(userId: String, id: String) = sharedDelegate.restoreSettlement(userId, id)
    override suspend fun upsertGroupBundleFromCloud(
        groups: List<GroupRow>,
        members: List<GroupMemberRow>,
        expenses: List<SplitExpenseRow>,
        shares: List<SplitShareRow>,
        settlements: List<SettlementRow>,
    ) = sharedDelegate.upsertGroupBundleFromCloud(groups, members, expenses, shares, settlements)

    override suspend fun listSettlementBatches(userId: String): List<SettlementBatchRow> = sharedDelegate.listSettlementBatches(userId)
    override suspend fun listPaymentLegs(batchIds: List<String>): List<PaymentLegRow> = sharedDelegate.listPaymentLegs(batchIds)
    override suspend fun listPaymentLegPrivateMeta(userId: String): List<PaymentLegPrivateMetaRow> = sharedDelegate.listPaymentLegPrivateMeta(userId)
    override suspend fun listSettlementAllocations(legIds: List<String>): List<SettlementAllocationRow> = sharedDelegate.listSettlementAllocations(legIds)
    override suspend fun applyCrossSettlementBatch(
        batch: SettlementBatchRow,
        legs: List<PaymentLegRow>,
        legPrivateMetas: List<PaymentLegPrivateMetaRow>,
        allocations: List<SettlementAllocationRow>,
        createdLedgerEntries: List<LedgerEntryInsert>,
        createdGroupSettlements: List<SettlementRow>,
        createdWalletEntries: List<TransactionInsert>,
    ): SettlementBatchRow = sharedDelegate.applyCrossSettlementBatch(
        batch, legs, legPrivateMetas, allocations, createdLedgerEntries, createdGroupSettlements, createdWalletEntries,
    )

    override suspend fun revertCrossSettlementBatch(userId: String, batchId: String, nowIso: String) =
        sharedDelegate.revertCrossSettlementBatch(userId, batchId, nowIso)

    override suspend fun listSharedComments(entityType: String, entityId: String): List<SharedCommentRow> =
        sharedDelegate.listSharedComments(entityType, entityId)

    override suspend fun insertSharedComment(row: SharedCommentRow): SharedCommentRow =
        sharedDelegate.insertSharedComment(row)

    override suspend fun upsertNotification(row: NotificationRow) = sharedDelegate.upsertNotification(row)

    override suspend fun insertGroupActivity(userId: String, groupId: String?, kind: String, summary: String, entityType: String?, entityId: String?) =
        sharedDelegate.insertGroupActivity(userId, groupId, kind, summary, entityType, entityId)

    override suspend fun upsertContactLinkFromCloud(row: ContactLinkRow) = sharedDelegate.upsertContactLinkFromCloud(row)
    override suspend fun upsertContactLinkMapFromCloud(row: ContactLinkLocalMapRow) = sharedDelegate.upsertContactLinkMapFromCloud(row)
    override suspend fun upsertContactInvitationFromCloud(row: ContactInvitationRow) = sharedDelegate.upsertContactInvitationFromCloud(row)
    override suspend fun upsertSharingConsentFromCloud(row: LedgerSharingConsentRow) = sharedDelegate.upsertSharingConsentFromCloud(row)
    override suspend fun upsertCorrectionProposalFromCloud(row: LedgerCorrectionProposalRow) = sharedDelegate.upsertCorrectionProposalFromCloud(row)
    override suspend fun upsertGroupMemberMapFromCloud(row: GroupMemberLocalMapRow) = sharedDelegate.upsertGroupMemberMapFromCloud(row)
    override suspend fun upsertGroupInvitationFromCloud(row: GroupMemberInvitationRow) = sharedDelegate.upsertGroupInvitationFromCloud(row)
    override suspend fun upsertSharedCommentFromCloud(row: SharedCommentRow) = sharedDelegate.upsertSharedCommentFromCloud(row)

    private fun Cursor.getStringOrNull(col: String): String? {
        val idx = getColumnIndexOrThrow(col)
        return if (isNull(idx)) null else getString(idx)
    }

    private fun Cursor.getDoubleOrNull(col: String): Double? {
        val idx = getColumnIndexOrThrow(col)
        return if (isNull(idx)) null else getDouble(idx)
    }

    private fun Cursor.getLongOrNull(col: String): Long? {
        val idx = getColumnIndexOrThrow(col)
        return if (isNull(idx)) null else getLong(idx)
    }

    private fun Cursor.getIntOrDefault(col: String, default: Int): Int {
        val idx = getColumnIndexOrThrow(col)
        return if (isNull(idx)) default else getInt(idx)
    }

    private fun Cursor.getIntOrDefaultSafe(col: String, default: Int): Int {
        val idx = getColumnIndex(col)
        return if (idx < 0 || isNull(idx)) default else getInt(idx)
    }

    companion object {
        internal const val DB_NAME = "ezfinance_local.db"
        internal const val DB_VERSION = LocalSchemaV8.DB_VERSION
    }
}

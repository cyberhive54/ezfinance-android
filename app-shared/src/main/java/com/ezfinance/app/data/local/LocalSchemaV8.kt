package com.ezfinance.app.data.local

import android.database.sqlite.SQLiteDatabase

/**
 * Idempotent SQLite v8 schema helper for Shared Hub decisions:
 * - Group type, dates, feature chips, settle-up schedule, auto-archive, wallet overrides
 * - Contact avatar key
 * - Isolated group budgets & alert thresholds (separate from personal wallet budgets)
 * - Locked default + custom group categories
 * - Recurring bills & per-member confirmations
 * - Fixed-type nudges & cooldown tracking
 * - Per-group/per-friend notification prefs, quiet hours, digest & offline queue
 * - Hub-level linked outgoing/incoming wallet settings
 */
internal object LocalSchemaV8 {
    const val DB_VERSION = 8

    fun upgradeToV8(db: SQLiteDatabase) {
        // Group metadata & date/schedule/wallet extensions
        addColumnIfMissing(db, "groups", "group_type", "TEXT NOT NULL DEFAULT 'Others'")
        addColumnIfMissing(db, "groups", "start_date", "TEXT")
        addColumnIfMissing(db, "groups", "end_date", "TEXT")
        addColumnIfMissing(db, "groups", "enabled_chips_json", "TEXT NOT NULL DEFAULT '[]'")
        addColumnIfMissing(db, "groups", "settle_schedule", "TEXT NOT NULL DEFAULT 'manual'")
        addColumnIfMissing(db, "groups", "settle_day_of_month", "INTEGER NOT NULL DEFAULT 1")
        addColumnIfMissing(db, "groups", "settle_next_due_date", "TEXT")
        addColumnIfMissing(db, "groups", "auto_archive_at_end", "INTEGER NOT NULL DEFAULT 0")
        addColumnIfMissing(db, "groups", "wallet_out_override_id", "TEXT")
        addColumnIfMissing(db, "groups", "wallet_in_override_id", "TEXT")
        addColumnIfMissing(db, "groups", "archived_at", "TEXT")
        addColumnIfMissing(db, "groups", "end_prompt_dismissed", "INTEGER NOT NULL DEFAULT 0")

        // Contact avatar key (renders everywhere friend icon appears)
        addColumnIfMissing(db, "contacts", "avatar_key", "TEXT")

        // Isolated group budget domain (R7: separate from personal `budgets` table)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_budgets (
                group_id TEXT PRIMARY KEY,
                base_currency TEXT NOT NULL DEFAULT 'INR',
                group_cap_minor INTEGER,
                per_person_cap_minor INTEGER,
                rollover_enabled INTEGER NOT NULL DEFAULT 0,
                last_rollover_carryover_minor INTEGER NOT NULL DEFAULT 0,
                last_rollover_period_key TEXT,
                enabled INTEGER NOT NULL DEFAULT 1,
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_budget_alerts (
                id TEXT PRIMARY KEY,
                group_id TEXT NOT NULL,
                period_key TEXT NOT NULL,
                scope TEXT NOT NULL,
                target_id TEXT NOT NULL,
                threshold_pct INTEGER NOT NULL,
                fired_at_ms INTEGER NOT NULL,
                UNIQUE(group_id, period_key, scope, target_id, threshold_pct)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_group_budget_alerts_group ON group_budget_alerts(group_id, period_key)")

        // Group custom categories (defaults locked in code; custom added per group)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS group_categories (
                id TEXT PRIMARY KEY,
                group_id TEXT NOT NULL,
                name TEXT NOT NULL,
                emoji TEXT NOT NULL DEFAULT '🏷️',
                is_default INTEGER NOT NULL DEFAULT 0,
                created_by TEXT NOT NULL DEFAULT '',
                created_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_group_categories_group ON group_categories(group_id)")

        // Group recurring bills (remind-then-confirm; stops at group end date)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS recurring_bills (
                id TEXT PRIMARY KEY,
                group_id TEXT NOT NULL,
                title TEXT NOT NULL,
                amount_minor INTEGER NOT NULL,
                currency TEXT NOT NULL DEFAULT 'INR',
                category TEXT NOT NULL DEFAULT 'Bills',
                interval_kind TEXT NOT NULL DEFAULT 'monthly',
                custom_interval_days INTEGER NOT NULL DEFAULT 30,
                next_due_date TEXT NOT NULL,
                payer_member_id TEXT,
                split_member_ids_json TEXT NOT NULL DEFAULT '[]',
                active INTEGER NOT NULL DEFAULT 1,
                last_reminder_key TEXT,
                created_at TEXT NOT NULL DEFAULT '',
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_recurring_bills_group ON recurring_bills(group_id, active)")

        // Per-member recurring confirmation state (placeholder members auto-confirmed)
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS recurring_confirmations (
                id TEXT PRIMARY KEY,
                bill_id TEXT NOT NULL,
                group_id TEXT NOT NULL,
                due_date TEXT NOT NULL,
                member_id TEXT NOT NULL,
                confirmed INTEGER NOT NULL DEFAULT 0,
                auto_confirmed INTEGER NOT NULL DEFAULT 0,
                confirmed_at_ms INTEGER,
                UNIQUE(bill_id, due_date, member_id)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_recurring_conf_bill ON recurring_confirmations(bill_id, due_date)")

        // Fixed-type nudges & replies
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS shared_nudges (
                id TEXT PRIMARY KEY,
                nudge_type TEXT NOT NULL,
                direction TEXT NOT NULL,
                group_id TEXT,
                contact_id TEXT,
                target_member_id TEXT,
                target_name TEXT NOT NULL DEFAULT '',
                sender_name TEXT NOT NULL DEFAULT '',
                entity_id TEXT,
                entity_type TEXT,
                tone TEXT NOT NULL DEFAULT 'friendly',
                message TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'active',
                canned_reply TEXT,
                snoozed_until_ms INTEGER,
                created_at_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_shared_nudges_status ON shared_nudges(status, created_at_ms)")

        // Per (nudge_type x person_key) cooldown tracking
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS shared_nudge_cooldowns (
                cooldown_key TEXT PRIMARY KEY,
                nudge_type TEXT NOT NULL,
                person_key TEXT NOT NULL,
                last_sent_at_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )

        // Per-group / per-friend notification preferences & digest / quiet hours
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS shared_notification_prefs (
                scope_key TEXT PRIMARY KEY,
                scope_type TEXT NOT NULL,
                target_id TEXT NOT NULL,
                muted INTEGER NOT NULL DEFAULT 0,
                digest_mode INTEGER NOT NULL DEFAULT 0,
                quiet_hours_enabled INTEGER NOT NULL DEFAULT 1,
                last_digest_sent_at_ms INTEGER NOT NULL DEFAULT 0,
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )

        // Offline notification queue for reconnect batching
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS shared_notification_queue (
                id TEXT PRIMARY KEY,
                scope_key TEXT NOT NULL,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                entity_type TEXT,
                entity_id TEXT,
                group_id TEXT,
                is_actionable INTEGER NOT NULL DEFAULT 0,
                created_at_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_shared_notif_queue_scope ON shared_notification_queue(scope_key, created_at_ms)")

        // Hub-linked default wallets (outgoing & incoming) for automatic ledger mirroring
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS shared_wallet_settings (
                user_id TEXT PRIMARY KEY,
                default_outgoing_wallet_id TEXT,
                default_incoming_wallet_id TEXT,
                mirror_enabled INTEGER NOT NULL DEFAULT 1,
                updated_at TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent(),
        )
    }

    private fun addColumnIfMissing(db: SQLiteDatabase, table: String, column: String, definition: String) {
        val exists = db.rawQuery("PRAGMA table_info($table)", null).use { c ->
            val nameIdx = c.getColumnIndex("name")
            var found = false
            while (c.moveToNext()) {
                if (nameIdx >= 0 && c.getString(nameIdx) == column) {
                    found = true
                    break
                }
            }
            found
        }
        if (!exists) {
            db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
        }
    }
}

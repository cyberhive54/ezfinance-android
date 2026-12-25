package com.ezfinance.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cloudSyncDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ezfinance_cloud_sync",
)

/**
 * Storage architecture mode (user-locked decision):
 * - [OFFLINE_ONLY] is the default: 100% on-device SQLite, zero forced login.
 * - [SUPABASE_CLOUD] is optional: enables user-configured or built-in Supabase SQL sync
 *   and live multi-user Split Groups.
 */
enum class StorageMode(val key: String, val label: String) {
    OFFLINE_ONLY("offline_only", "Offline-only (On-device SQLite)"),
    SUPABASE_CLOUD("supabase_cloud", "Optional Supabase Cloud (SQL)"),
}

fun parseStorageMode(raw: String?): StorageMode =
    StorageMode.entries.firstOrNull { it.key == raw } ?: StorageMode.OFFLINE_ONLY

data class CloudSyncPreferences(
    val storageMode: StorageMode = StorageMode.OFFLINE_ONLY,
    val customSupabaseUrl: String = "",
    val customSupabaseAnonKey: String = "",
    val autoSyncEnabled: Boolean = true,
    val lastSyncedEpochMs: Long = 0L,
    val lastSyncSummary: String = "",
)

data class SyncQueueItem(
    val id: String,
    val tableName: String,
    val recordId: String,
    val operation: String, // "upsert" | "delete" | "rpc"
    val payloadJson: String,
    val createdAt: String,
    val lastError: String? = null,
    val seq: Long = 0L,
    val opKind: String = "state_snapshot", // "state_snapshot" | "rpc_command"
    val idempotencyKey: String? = null,
)

data class LocalDbStats(
    val accountsCount: Int = 0,
    val transactionsCount: Int = 0,
    val budgetsCount: Int = 0,
    val goalsCount: Int = 0,
    val ledgerCount: Int = 0,
    val contactsCount: Int = 0,
    val billsCount: Int = 0,
    val pendingSyncCount: Int = 0,
    val groupsCount: Int = 0,
) {
    val totalRecords: Int
        get() = accountsCount + transactionsCount + budgetsCount + goalsCount +
            ledgerCount + contactsCount + billsCount + groupsCount
}

/**
 * Built-in baseline reference rates (USD -> CUR) so offline transactions,
 * budgets, and reports never block when creating entries in non-USD currencies.
 * Users can override manually or refresh live via Frankfurter when online.
 */
object OfflineReferenceRates {
    val usdToCurrency: Map<String, Double> = linkedMapOf(
        "INR" to 84.50,
        "EUR" to 0.92,
        "GBP" to 0.79,
        "JPY" to 153.0,
        "CAD" to 1.39,
        "AUD" to 1.54,
        "SGD" to 1.34,
        "AED" to 3.6725,
        "CHF" to 0.88,
        "NZD" to 1.68,
        "MXN" to 20.10,
        "BRL" to 5.80,
        "CNY" to 7.24,
        "HKD" to 7.78,
        "KRW" to 1390.0,
    )

    fun usdToCurrencyOrNull(currency: String): Double? {
        val code = currency.trim().uppercase()
        if (code == "USD") return 1.0
        return usdToCurrency[code]?.takeIf { it > 0.0 }
    }

    fun rateToUsd(currency: String): Double {
        val code = currency.trim().uppercase()
        if (code == "USD") return 1.0
        val usdToCur = usdToCurrency[code]
        return if (usdToCur != null && usdToCur > 0.0) 1.0 / usdToCur else 1.0
    }
}

class CloudSyncStore(private val context: Context) {
    private object Keys {
        val STORAGE_MODE = stringPreferencesKey("storage_mode")
        val CUSTOM_SUPABASE_URL = stringPreferencesKey("custom_supabase_url")
        val CUSTOM_SUPABASE_ANON_KEY = stringPreferencesKey("custom_supabase_anon_key")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync_enabled")
        val LAST_SYNCED_MS = longPreferencesKey("last_synced_epoch_ms")
        val LAST_SYNC_SUMMARY = stringPreferencesKey("last_sync_summary")
    }

    val preferences: Flow<CloudSyncPreferences> = context.cloudSyncDataStore.data.map { prefs ->
        CloudSyncPreferences(
            storageMode = parseStorageMode(prefs[Keys.STORAGE_MODE]),
            customSupabaseUrl = prefs[Keys.CUSTOM_SUPABASE_URL].orEmpty(),
            customSupabaseAnonKey = prefs[Keys.CUSTOM_SUPABASE_ANON_KEY].orEmpty(),
            autoSyncEnabled = prefs[Keys.AUTO_SYNC] ?: true,
            lastSyncedEpochMs = prefs[Keys.LAST_SYNCED_MS] ?: 0L,
            lastSyncSummary = prefs[Keys.LAST_SYNC_SUMMARY].orEmpty(),
        )
    }

    suspend fun setStorageMode(mode: StorageMode) {
        context.cloudSyncDataStore.edit { it[Keys.STORAGE_MODE] = mode.key }
    }

    suspend fun setCustomSupabaseConfig(url: String, anonKey: String) {
        context.cloudSyncDataStore.edit {
            it[Keys.CUSTOM_SUPABASE_URL] = url.trim().trimEnd('/')
            it[Keys.CUSTOM_SUPABASE_ANON_KEY] = anonKey.trim()
        }
    }

    suspend fun clearCustomSupabaseConfig() {
        context.cloudSyncDataStore.edit {
            it.remove(Keys.CUSTOM_SUPABASE_URL)
            it.remove(Keys.CUSTOM_SUPABASE_ANON_KEY)
        }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        context.cloudSyncDataStore.edit { it[Keys.AUTO_SYNC] = enabled }
    }

    suspend fun recordSyncResult(epochMs: Long, summary: String) {
        context.cloudSyncDataStore.edit {
            it[Keys.LAST_SYNCED_MS] = epochMs
            it[Keys.LAST_SYNC_SUMMARY] = summary
        }
    }
}

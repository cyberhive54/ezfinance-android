package com.ezfinance.app.data.munim

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.platform.PlatformRuntime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.munimAuditDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_munim_audit")

const val MAX_LOCAL_AUDIT_ENTRIES = 2_000

/** Remote sync row shape (0012_ai_audit.sql); local encrypted audit is the source of truth. */
@Serializable
data class AiAuditInsert(
    @SerialName("user_id") val userId: String,
    @SerialName("tool_name") val toolName: String,
    val args: JsonObject = JsonObject(emptyMap()),
    @SerialName("before_snapshot") val beforeSnapshot: JsonObject? = null,
    @SerialName("result_id") val resultId: String? = null,
    val actor: String = "auto",
    val status: String = "done",
    @SerialName("undo_note") val undoNote: String? = null,
)

/**
 * One local audit event. Rows are stored inside an AES/GCM encrypted DataStore blob and
 * scoped by [ownerKey] (a hash of the active local/cloud user id) so a shared device's
 * next account cannot read the previous account's audit trail.
 */
@Serializable
data class MunimAuditEntry(
    val id: String = UUID.randomUUID().toString(),
    val ownerKey: String,
    /** Stable tool-call id used as the idempotency key for approved writes. */
    val actionId: String? = null,
    val toolName: String,
    val argsJson: String = "{}",
    val beforeSnapshot: String? = null,
    val resultId: String? = null,
    val actor: String = "auto",
    val status: String = "done",
    val undoNote: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    /** Null until pushed to the cloud outbox destination; best-effort only. */
    val syncedAtMs: Long? = null,
)

private fun hex(bytes: ByteArray): String = buildString(bytes.size * 2) {
    val digits = "0123456789abcdef"
    bytes.forEach { byte ->
        val v = byte.toInt() and 0xFF
        append(digits[v ushr 4]); append(digits[v and 0x0F])
    }
}

/** Non-reversible owner scope stored beside/in audit rows (never the raw account id). */
fun munimAuditOwnerKey(userId: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest("ezfinance:munim-audit:${userId.trim()}".toByteArray(Charsets.UTF_8))
    return hex(digest).take(32)
}

interface MunimAuditLog {
    suspend fun append(entry: MunimAuditEntry): Boolean
    suspend fun entries(ownerKey: String): List<MunimAuditEntry>
    suspend fun pendingSync(ownerKey: String): List<MunimAuditEntry>
    suspend fun markSynced(ownerKey: String, ids: Set<String>, syncedAtMs: Long): Boolean
    suspend fun clearOwner(ownerKey: String)
    suspend fun clearAll()
}

/** Deterministic JVM test double / fallback when no Android Context is supplied. */
class InMemoryMunimAuditLog(private val maxEntries: Int = MAX_LOCAL_AUDIT_ENTRIES) : MunimAuditLog {
    private val mutex = Mutex()
    private val rows = mutableListOf<MunimAuditEntry>()

    override suspend fun append(entry: MunimAuditEntry): Boolean = mutex.withLock {
        if (rows.size >= maxEntries) rows.removeAt(0)
        rows += entry
        true
    }

    override suspend fun entries(ownerKey: String): List<MunimAuditEntry> = mutex.withLock {
        rows.filter { it.ownerKey == ownerKey }.sortedBy { it.createdAtMs }
    }

    override suspend fun pendingSync(ownerKey: String): List<MunimAuditEntry> = mutex.withLock {
        rows.filter { it.ownerKey == ownerKey && it.syncedAtMs == null }.sortedBy { it.createdAtMs }
    }

    override suspend fun markSynced(ownerKey: String, ids: Set<String>, syncedAtMs: Long): Boolean = mutex.withLock {
        var changed = false
        for (i in rows.indices) {
            val row = rows[i]
            if (row.ownerKey == ownerKey && row.id in ids && row.syncedAtMs == null) {
                rows[i] = row.copy(syncedAtMs = syncedAtMs)
                changed = true
            }
        }
        changed
    }

    override suspend fun clearOwner(ownerKey: String) {
        mutex.withLock { rows.removeAll { it.ownerKey == ownerKey } }
    }

    override suspend fun clearAll() {
        mutex.withLock { rows.clear() }
    }
}

/**
 * Encrypted on-device audit + sync outbox (Phase C). Like chat history, the whole row list
 * is one AES/GCM ciphertext blob under its own Android Keystore alias. Cleared on sign-out
 * and full local-data wipe; survives toggling Munim off.
 */
class EncryptedMunimAuditLog(context: Context) : MunimAuditLog {

    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val AUDIT_ENC = stringPreferencesKey("audit_enc")
    }

    override suspend fun append(entry: MunimAuditEntry): Boolean = mutex.withLock {
        runCatching {
            val next = (readAll() + entry).takeLast(MAX_LOCAL_AUDIT_ENTRIES)
            writeAll(next)
            true
        }.getOrDefault(false)
    }

    override suspend fun entries(ownerKey: String): List<MunimAuditEntry> = mutex.withLock {
        readAll().filter { it.ownerKey == ownerKey }.sortedBy { it.createdAtMs }
    }

    override suspend fun pendingSync(ownerKey: String): List<MunimAuditEntry> = mutex.withLock {
        readAll().filter { it.ownerKey == ownerKey && it.syncedAtMs == null }.sortedBy { it.createdAtMs }
    }

    override suspend fun markSynced(ownerKey: String, ids: Set<String>, syncedAtMs: Long): Boolean = mutex.withLock {
        val rows = readAll()
        var changed = false
        val next = rows.map { row ->
            if (row.ownerKey == ownerKey && row.id in ids && row.syncedAtMs == null) {
                changed = true
                row.copy(syncedAtMs = syncedAtMs)
            } else row
        }
        if (changed) writeAll(next)
        changed
    }

    override suspend fun clearOwner(ownerKey: String) = mutex.withLock {
        writeAll(readAll().filterNot { it.ownerKey == ownerKey })
    }

    override suspend fun clearAll() {
        mutex.withLock {
            appContext.munimAuditDataStore.edit { it.remove(Keys.AUDIT_ENC) }
        }
    }

    private suspend fun readAll(): List<MunimAuditEntry> {
        val stored = appContext.munimAuditDataStore.data.first()[Keys.AUDIT_ENC] ?: return emptyList()
        val plain = decrypt(stored) ?: return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(MunimAuditEntry.serializer()), plain)
        }.getOrDefault(emptyList())
    }

    private suspend fun writeAll(rows: List<MunimAuditEntry>) {
        if (rows.isEmpty()) {
            appContext.munimAuditDataStore.edit { it.remove(Keys.AUDIT_ENC) }
            return
        }
        val payload = json.encodeToString(ListSerializer(MunimAuditEntry.serializer()), rows)
        val encrypted = encrypt(payload)
        appContext.munimAuditDataStore.edit { it[Keys.AUDIT_ENC] = encrypted }
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val encrypted = Base64.encodeToString(cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        return "$iv:$encrypted"
    }

    private fun decrypt(stored: String): String? {
        val parts = stored.split(":", limit = 2)
        if (parts.size != 2) return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                key(),
                GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)),
            )
            String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ALIAS = "munim_audit_key_v1"
    }
}

/**
 * Local-first Munim audit repository:
 * 1. Append encrypted local row (owner-scoped) — failure fails closed for gated writes.
 * 2. Best-effort cloud push when cloud sync is active; unsuccessful rows stay in the
 *    encrypted outbox ([pendingOutbox]) for [flushPending].
 * 3. [hasCompletedAction] provides a durable idempotency check so approving the same
 *    tool-call id twice never executes a money write twice.
 */
class MunimAuditRepository(
    context: Context? = null,
    private val userIdProvider: () -> String = {
        OfflineRuntime.resolveUserId("Sign in to use Munim")
    },
    private val log: MunimAuditLog = context?.let { EncryptedMunimAuditLog(it) } ?: InMemoryMunimAuditLog(),
    private val remoteSync: (suspend (ownerId: String, entry: MunimAuditEntry) -> Boolean)? = null,
) {

    private suspend fun currentOwnerId(): String? =
        runCatching { userIdProvider() }.getOrNull()?.trim()?.takeIf { it.isNotBlank() }

    /**
     * Audit M11: returns false when local encrypted audit recording fails; callers fail
     * closed for writes instead of letting Munim write with no evidence trail.
     */
    suspend fun record(
        toolName: String,
        argsJson: String,
        before: String?,
        resultId: String?,
        actor: String,
        status: String,
        undoNote: String? = null,
        actionId: String? = null,
    ): Boolean {
        val ownerId = currentOwnerId() ?: return false
        val ownerKey = munimAuditOwnerKey(ownerId)
        val entry = MunimAuditEntry(
            ownerKey = ownerKey,
            actionId = actionId?.takeIf { it.isNotBlank() },
            toolName = toolName,
            argsJson = argsJson.take(20_000),
            beforeSnapshot = before?.take(2_000),
            resultId = resultId,
            actor = actor,
            status = status,
            undoNote = undoNote?.take(2_000),
        )
        val appended = runCatching { log.append(entry) }.getOrDefault(false)
        if (!appended) return false
        if (remoteSync != null || OfflineRuntime.isCloudSyncActive()) {
            if (syncRemote(ownerId, entry)) {
                runCatching { log.markSynced(ownerKey, setOf(entry.id), System.currentTimeMillis()) }
            }
        }
        return true
    }

    suspend fun localEntries(): List<MunimAuditEntry> {
        val owner = currentOwnerId() ?: return emptyList()
        return runCatching { log.entries(munimAuditOwnerKey(owner)) }.getOrDefault(emptyList())
    }

    suspend fun pendingOutbox(): List<MunimAuditEntry> {
        val owner = currentOwnerId() ?: return emptyList()
        return runCatching { log.pendingSync(munimAuditOwnerKey(owner)) }.getOrDefault(emptyList())
    }

    /** Durable idempotency guard for approved writes keyed by the stable tool-call id. */
    suspend fun hasCompletedAction(actionId: String?): Boolean {
        if (actionId.isNullOrBlank()) return false
        val owner = currentOwnerId() ?: return false
        val ownerKey = munimAuditOwnerKey(owner)
        return runCatching {
            log.entries(ownerKey).any { it.actionId == actionId && it.status in COMPLETED_STATUSES }
        }.getOrDefault(false)
    }

    /** Attempts to push pending encrypted-outbox rows to the cloud; returns count synced. */
    suspend fun flushPending(): Int {
        val owner = currentOwnerId() ?: return 0
        if (remoteSync == null && !OfflineRuntime.isCloudSyncActive()) return 0
        val ownerKey = munimAuditOwnerKey(owner)
        val pending = runCatching { log.pendingSync(ownerKey) }.getOrDefault(emptyList())
        var synced = 0
        for (entry in pending) {
            if (syncRemote(owner, entry)) {
                runCatching { log.markSynced(ownerKey, setOf(entry.id), System.currentTimeMillis()) }
                synced++
            }
        }
        return synced
    }

    private suspend fun syncRemote(ownerId: String, entry: MunimAuditEntry): Boolean {
        remoteSync?.let { return runCatching { it(ownerId, entry) }.getOrDefault(false) }
        val cloud = PlatformRuntime.backendOrNull()?.cloud ?: return false
        if (!OfflineRuntime.isCloudSyncActive()) return false
        return runCatching { cloud.saveAiAudit(ownerId, entry) }.getOrDefault(false)
    }

    private companion object {
        val COMPLETED_STATUSES = setOf("done", "undone")
    }
}

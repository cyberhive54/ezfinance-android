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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.munimHistoryDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_munim_history")

/** Retention caps (Phase 3, user-locked): newest 50 turns, 512KB stored payload. */
const val MAX_STORED_TURNS = 50
const val MAX_STORED_CHARS = 512_000
const val MAX_STORED_TOOL_CHARS = 8_000
/** Request-side history budget (~60k tokens by the chars/4 estimate). */
const val MAX_REQUEST_HISTORY_CHARS = 240_000
/** Multi-chat workspace limits (Phase C). */
const val MAX_STORED_SESSIONS = 20
const val MAX_WORKSPACE_CHARS = 1_200_000
const val WORKSPACE_SCHEMA_VERSION = 3

@Serializable
data class StoredToolCall(val id: String, val name: String, val argumentsJson: String)

@Serializable
data class StoredChatMessage(
    val role: String,
    val content: String,
    val toolCalls: List<StoredToolCall> = emptyList(),
    val toolCallId: String? = null,
)

@Serializable
data class StoredAttachment(val name: String, val isImage: Boolean, val sizeLabel: String = "")

@Serializable
data class StoredUiLine(
    val kind: String, // user | assistant | tool | note
    val text: String = "",
    val ts: Long = 0L,
    val callId: String = "",
    val name: String = "",
    val status: String = "",
    val model: String? = null,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val totalTokens: Int? = null,
    val attachments: List<StoredAttachment> = emptyList(),
    /** Tool-card expansion payloads (Phase 4), empty for older stored rows. */
    val summary: String = "",
    val resultPreview: String = "",
    /** Provider/model that produced an assistant row: "External · OpenAI · gpt-…" or "Local · model". */
    val provenance: String? = null,
    /** Provider-reported cached input tokens for this reply (Phase B). */
    val cachedInputTokens: Int? = null,
    val cacheWriteTokens: Int? = null,
)

/** An unapproved write captured at pause time; re-dispatched fresh on restore. */
@Serializable
data class StoredPending(val id: String, val name: String, val argumentsJson: String)

@Serializable
data class StoredMunimHistory(
    val messages: List<StoredChatMessage> = emptyList(),
    val lines: List<StoredUiLine> = emptyList(),
    /** Legacy single pending (Phase 3); superseded by [pendingBatch]. */
    val pending: StoredPending? = null,
    val sessionTokens: Int = 0,
    /** Grouped pending writes (batch confirm), oldest first. */
    val pendingBatch: List<StoredPending> = emptyList(),
) {
    /** Effective pending list: batch when present, else the legacy single. */
    fun effectivePending(): List<StoredPending> =
        pendingBatch.ifEmpty { listOfNotNull(pending) }
}

/** One persisted chat (Phase C multi-chat). Everything except the id is encrypted in the workspace blob. */
@Serializable
data class StoredMunimSession(
    val id: String,
    val title: String = "New conversation",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val messages: List<StoredChatMessage> = emptyList(),
    val lines: List<StoredUiLine> = emptyList(),
    /** Legacy single pending (kept parallel to [pendingBatch] for migration compatibility). */
    val pending: StoredPending? = null,
    /** Unapproved batch writes, oldest first. */
    val pendingBatch: List<StoredPending> = emptyList(),
    val sessionTokens: Int = 0,
    /** Session-total provider-reported cached input tokens (Phase B). */
    val sessionCachedTokens: Int = 0,
    /** Last available undo action, persisted so Undo survives process death (Phase C). */
    val undoKind: String? = null,
    val undoTargetId: String? = null,
    val undoExtra: String = "",
    val undoLabel: String? = null,
) {
    fun effectivePending(): List<StoredPending> =
        pendingBatch.ifEmpty { listOfNotNull(pending) }

    fun undoAction(): UndoAction? {
        val kind = undoKind?.takeIf { it.isNotBlank() } ?: return null
        val target = undoTargetId?.takeIf { it.isNotBlank() } ?: return null
        return UndoAction(kind, target, undoExtra)
    }

    fun toLegacyHistory(): StoredMunimHistory =
        StoredMunimHistory(messages, lines, pending, sessionTokens, pendingBatch)
}

/** Encrypted multi-session workspace. Schema versioned for migration/downgrade safety. */
@Serializable
data class StoredMunimWorkspace(
    val version: Int = WORKSPACE_SCHEMA_VERSION,
    val activeSessionId: String? = null,
    val sessions: List<StoredMunimSession> = emptyList(),
) {
    fun effectiveActive(): StoredMunimSession? =
        sessions.firstOrNull { it.id == activeSessionId } ?: sessions.maxByOrNull { it.updatedAt }
}

/** Index where the newest [maxTurns] user-starting turns begin (0 = keep all). */
internal fun retainedStartIndex(roles: List<String>, maxTurns: Int): Int {
    val userIndices = roles.indices.filter { roles[it] == "user" }
    if (userIndices.size <= maxTurns) return 0
    return userIndices[userIndices.size - maxTurns]
}

fun trimStoredMessages(messages: List<StoredChatMessage>, maxTurns: Int = MAX_STORED_TURNS): List<StoredChatMessage> =
    messages.drop(retainedStartIndex(messages.map { it.role }, maxTurns))

fun trimStoredLines(lines: List<StoredUiLine>, maxTurns: Int = MAX_STORED_TURNS): List<StoredUiLine> =
    lines.drop(retainedStartIndex(lines.map { it.kind }, maxTurns))

/** Drops the oldest user-started turn (user + following assistant/tool rows). */
private fun <T> dropOldestTurn(items: List<T>, isUserStart: (T) -> Boolean): List<T> {
    val first = items.indexOfFirst { isUserStart(it) }
    if (first < 0) return items
    val next = items.indices.firstOrNull { it > first && isUserStart(items[it]) } ?: return emptyList()
    return items.subList(next, items.size)
}

/**
 * Repairs a restored transcript for provider rules: drops orphan tool
 * results and any assistant message whose tool calls never got results
 * (app died mid-loop). Keeps everything else byte-identical.
 */
fun sanitizeStoredMessages(messages: List<StoredChatMessage>): List<StoredChatMessage> {
    val result = mutableListOf<StoredChatMessage>()
    var pendingToolIds: Set<String> = emptySet()
    fun dropDanglingAssistant() {
        if (pendingToolIds.isEmpty()) return
        val idx = result.indexOfLast { it.role == "assistant" && it.toolCalls.isNotEmpty() }
        if (idx >= 0) result.removeAt(idx)
        pendingToolIds = emptySet()
    }
    for (msg in messages) {
        when (msg.role) {
            "tool" -> {
                val id = msg.toolCallId
                if (id != null && id in pendingToolIds) {
                    result += msg
                    pendingToolIds = pendingToolIds - id
                }
            }
            "assistant" -> {
                dropDanglingAssistant()
                result += msg
                pendingToolIds = msg.toolCalls.map { it.id }.toSet()
            }
            "user" -> {
                dropDanglingAssistant()
                result += msg
            }
            else -> result += msg
        }
    }
    dropDanglingAssistant()
    return result
}

/**
 * Request-side context budget: drops oldest atomic turns from a COPY of the
 * history until the rough char size fits [maxChars]. The system prefix
 * (everything before the first user message) is always kept; a single
 * oversized turn is returned as-is rather than split illegally.
 */
fun trimHistoryForRequest(messages: List<MunimChatMessage>, maxChars: Int = MAX_REQUEST_HISTORY_CHARS): List<MunimChatMessage> {
    fun sizeOf(list: List<MunimChatMessage>): Int =
        list.sumOf { it.content.length + it.toolCalls.sumOf { call -> call.argumentsJson.length + call.name.length } }
    var result = messages
    while (sizeOf(result) > maxChars) {
        val firstUser = result.indexOfFirst { it.role == "user" }
        if (firstUser < 0) break
        val nextUser = result.indices.firstOrNull { it > firstUser && result[it].role == "user" } ?: break
        result = result.subList(0, firstUser) + result.subList(nextUser, result.size)
    }
    return result
}

/**
 * Encrypted on-device Munim conversation persistence (Phase 3). The whole
 * transcript is one AES/GCM ciphertext blob (own Keystore alias, separate
 * from the BYOK key) in its own DataStore file. Image payloads are never
 * stored — restored turns carry attachment names only. Cleared on
 * sign-out via [MunimStore.clearKey].
 */
class MunimHistoryStore(private val context: Context) {

    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val HISTORY_ENC = stringPreferencesKey("history_enc")
        val WORKSPACE_ENC = stringPreferencesKey("workspace_enc")
    }

    private fun shrinkSession(session: StoredMunimSession, maxChars: Int = MAX_STORED_CHARS): StoredMunimSession {
        var messages = trimStoredMessages(session.messages)
        var lines = trimStoredLines(session.lines)
        var current = session.copy(messages = messages, lines = lines)
        var payload = json.encodeToString(StoredMunimSession.serializer(), current)
        while (payload.length > maxChars) {
            val nextMessages = dropOldestTurn(messages) { it.role == "user" }
            val nextLines = dropOldestTurn(lines) { it.kind == "user" }
            if (nextMessages.size == messages.size && nextLines.size == lines.size) {
                if (messages.isEmpty() && lines.isEmpty()) break
                messages = emptyList()
                lines = emptyList()
            } else {
                messages = nextMessages
                lines = nextLines
            }
            current = current.copy(messages = messages, lines = lines)
            payload = json.encodeToString(StoredMunimSession.serializer(), current)
        }
        return current
    }

    suspend fun save(state: StoredMunimHistory) = mutex.withLock {
        var messages = trimStoredMessages(state.messages)
        var lines = trimStoredLines(state.lines)
        var payload = json.encodeToString(
            StoredMunimHistory.serializer(),
            StoredMunimHistory(messages, lines, state.pending, state.sessionTokens, state.pendingBatch),
        )
        while (payload.length > MAX_STORED_CHARS && messages.isNotEmpty()) {
            messages = dropOldestTurn(messages) { it.role == "user" }
            lines = dropOldestTurn(lines) { it.kind == "user" }
            payload = json.encodeToString(
                StoredMunimHistory.serializer(),
                StoredMunimHistory(messages, lines, state.pending, state.sessionTokens, state.pendingBatch),
            )
        }
        val encrypted = encrypt(payload)
        context.munimHistoryDataStore.edit { it[Keys.HISTORY_ENC] = encrypted }
    }

    suspend fun load(): StoredMunimHistory? {
        val stored = context.munimHistoryDataStore.data.first()[Keys.HISTORY_ENC] ?: return null
        val plain = decrypt(stored) ?: return null
        val decoded = runCatching {
            json.decodeFromString(StoredMunimHistory.serializer(), plain)
        }.getOrNull() ?: return null
        return decoded.copy(messages = sanitizeStoredMessages(decoded.messages))
    }

    /**
     * Saves the encrypted multi-session workspace. Per-session caps are applied first, then
     * oldest non-active sessions are evicted until the total payload fits. The active session
     * and its pending approvals are never evicted.
     */
    suspend fun saveWorkspace(workspace: StoredMunimWorkspace) = mutex.withLock {
        val activeId = workspace.activeSessionId ?: workspace.effectiveActive()?.id
        var sessions = workspace.sessions.map { shrinkSession(it) }
        while (sessions.size > MAX_STORED_SESSIONS) {
            val victim = sessions.filter { it.id != activeId }.minByOrNull { it.updatedAt } ?: break
            sessions = sessions.filterNot { it.id == victim.id }
        }
        fun encode(): String = json.encodeToString(
            StoredMunimWorkspace.serializer(),
            StoredMunimWorkspace(
                version = WORKSPACE_SCHEMA_VERSION,
                activeSessionId = activeId,
                sessions = sessions.sortedByDescending { it.updatedAt },
            ),
        )
        var payload = encode()
        while (payload.length > MAX_WORKSPACE_CHARS && sessions.any { it.id != activeId }) {
            val victim = sessions.filter { it.id != activeId }.minByOrNull { it.updatedAt } ?: break
            sessions = sessions.filterNot { it.id == victim.id }
            payload = encode()
        }
        context.munimHistoryDataStore.edit { it[Keys.WORKSPACE_ENC] = encrypt(payload) }
    }

    /**
     * Loads the encrypted workspace. If only the pre-Phase-C single-history blob exists, it is
     * migrated into one session and saved under the new key while the legacy blob is retained
     * (downgrade safety).
     */
    suspend fun loadWorkspace(): StoredMunimWorkspace? {
        val prefs = context.munimHistoryDataStore.data.first()
        prefs[Keys.WORKSPACE_ENC]?.let { stored ->
            val plain = decrypt(stored) ?: return null
            val decoded = runCatching {
                json.decodeFromString(StoredMunimWorkspace.serializer(), plain)
            }.getOrNull() ?: return null
            val sessions = decoded.sessions.map { it.copy(messages = sanitizeStoredMessages(it.messages)) }
            if (sessions.isEmpty()) return decoded.copy(version = WORKSPACE_SCHEMA_VERSION, activeSessionId = null)
            val activeId = decoded.activeSessionId?.takeIf { id -> sessions.any { it.id == id } }
                ?: sessions.maxByOrNull { it.updatedAt }?.id
            return decoded.copy(version = WORKSPACE_SCHEMA_VERSION, activeSessionId = activeId, sessions = sessions)
        }
        val legacyStored = prefs[Keys.HISTORY_ENC] ?: return null
        val legacyPlain = decrypt(legacyStored) ?: return null
        val legacy = runCatching {
            json.decodeFromString(StoredMunimHistory.serializer(), legacyPlain)
        }.getOrNull() ?: return null
        val now = System.currentTimeMillis()
        val firstUser = legacy.messages.firstOrNull { it.role == "user" }?.content
        val title = firstUser
            ?.replace('\n', ' ')
            ?.trim()
            ?.take(48)
            ?.takeIf { it.isNotBlank() }
            ?: "Saved conversation"
        val session = StoredMunimSession(
            id = "legacy_conversation",
            title = title,
            createdAt = legacy.lines.minOfOrNull { it.ts }?.takeIf { it > 0L } ?: now,
            updatedAt = legacy.lines.maxOfOrNull { it.ts }?.takeIf { it > 0L } ?: now,
            messages = sanitizeStoredMessages(legacy.messages),
            lines = legacy.lines,
            pending = legacy.pending,
            pendingBatch = legacy.pendingBatch,
            sessionTokens = legacy.sessionTokens,
        )
        val workspace = StoredMunimWorkspace(
            version = WORKSPACE_SCHEMA_VERSION,
            activeSessionId = session.id,
            sessions = listOf(session),
        )
        // Keep legacy HISTORY_ENC intact so an older APK can still read it.
        runCatching { saveWorkspace(workspace) }
        return workspace
    }

    suspend fun clear() = mutex.withLock {
        context.munimHistoryDataStore.edit {
            it.remove(Keys.HISTORY_ENC)
            it.remove(Keys.WORKSPACE_ENC)
        }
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
        const val ALIAS = "munim_history_key_v1"
    }
}

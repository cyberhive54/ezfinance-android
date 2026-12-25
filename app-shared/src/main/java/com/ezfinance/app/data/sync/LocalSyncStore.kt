package com.ezfinance.app.data.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Base64
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Persistent device-local sync state (identity keypair, group sync profiles, append-only
 * op log, HLC clocks, tombstones, relay config, and Drive backup preferences).
 *
 * Durability guarantees:
 * - Read/decrypt failures **never** overwrite the existing store file; unreadable files are
 *   copied to a timestamped quarantine path and surfaced via [recoveryState].
 * - Mutations update memory immediately and coalesce disk writes onto a single serialized
 *   writer coroutine. Explicit [flushNow] checkpoints force a synchronous commit before
 *   publishing ops, on app stop, and before background jobs finish.
 * - Disk write failures are surfaced via [lastWriteError] / [recoveryState] instead of swallowed.
 */
object LocalSyncStore {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "ezfinance_sync_master_key_v1"
    private const val STORE_DIR = "ezsync"
    private const val STORE_FILE = "sync_store_v1.enc"
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val MAX_APPLIED_OP_IDS_PER_GROUP = 2_000
    private const val MAX_DELETED_GROUPS = 500
    private const val WRITE_COALESCE_MS = 120L

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val writerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    sealed interface StoreRecoveryState {
        data object Ok : StoreRecoveryState
        data class CorruptedQuarantined(val quarantinePath: String, val reason: String) : StoreRecoveryState
        data class WriteError(val message: String) : StoreRecoveryState
    }

    sealed interface DiskReadResult {
        data object Missing : DiskReadResult
        data class Loaded(val state: PersistedSyncState) : DiskReadResult
        data class Failed(val reason: String) : DiskReadResult
    }

    @Serializable
    data class PersistedSyncState(
        val identity: LocalDeviceIdentity,
        val profiles: Map<String, GroupSyncProfile> = emptyMap(),
        val opsByGroup: Map<String, List<GroupOp>> = emptyMap(),
        val relays: List<RelayConfig> = DEFAULT_NOSTR_RELAYS.map { RelayConfig(it, enabled = true, isDefault = true) },
        val prefs: SyncBackupPrefs = SyncBackupPrefs(),
        val seenUpdates: List<LocalSharedUpdate> = emptyList(),
        val lastHlcByGroup: Map<String, HlcClock> = emptyMap(),
        val appliedOpIdsByGroup: Map<String, List<String>> = emptyMap(),
        val entityHlcByGroup: Map<String, Map<String, HlcClock>> = emptyMap(),
        val pendingVoidExpensesByGroup: Map<String, List<String>> = emptyMap(),
        val pendingVoidSettlementsByGroup: Map<String, List<String>> = emptyMap(),
        val deletedGroupIds: List<String> = emptyList(),
        val syncedInvitationMacsByGroup: Map<String, Map<String, String>> = emptyMap(),
    )

    @Serializable
    data class LocalSharedUpdate(
        val id: String,
        val kind: String = "money",
        val title: String,
        val body: String,
        val groupId: String? = null,
        val expenseId: String? = null,
        val entityId: String? = null,
        val actorName: String? = null,
        val atMs: Long = System.currentTimeMillis(),
        val read: Boolean = false,
    )

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var testMode: Boolean = false

    @Volatile
    private var storeLockedForCorruption: Boolean = false

    private val lock = Any()
    private val writeLock = Any()
    private val dirtyVersion = AtomicLong(0L)
    private val writtenVersion = AtomicLong(0L)
    private val writerScheduled = AtomicBoolean(false)

    // Optional hooks for JVM unit tests verifying quarantine & write-failure semantics.
    internal var customStoreReader: (() -> DiskReadResult)? = null
    internal var customStoreWriter: ((PersistedSyncState) -> Result<Unit>)? = null
    internal var customQuarantineHandler: ((String) -> String)? = null

    private val _state = MutableStateFlow(createInitialState())
    val state: StateFlow<PersistedSyncState> = _state.asStateFlow()

    private val _recoveryState = MutableStateFlow<StoreRecoveryState>(StoreRecoveryState.Ok)
    val recoveryState: StateFlow<StoreRecoveryState> = _recoveryState.asStateFlow()

    private val _lastWriteError = MutableStateFlow<String?>(null)
    val lastWriteError: StateFlow<String?> = _lastWriteError.asStateFlow()

    private fun createInitialState(): PersistedSyncState {
        val kp = NostrCrypto.generateKeyPair()
        return PersistedSyncState(
            identity = LocalDeviceIdentity(
                pubKeyHex = kp.pubHex,
                secretHex = kp.secretHex,
                npub = kp.npub,
                displayName = "You",
                deviceId = UUID.randomUUID().toString(),
            ),
        )
    }

    fun init(context: Context) {
        synchronized(lock) {
            if (testMode) return
            if (appContext != null) return
            val ctx = context.applicationContext
            appContext = ctx
            initializeFromReader(
                reader = { readFromDisk(ctx) },
                writer = { s -> writeToDisk(ctx, s) },
                quarantine = { reason -> quarantineFile(ctx, reason) },
            )
        }
    }

    internal fun initializeFromReader(
        reader: () -> DiskReadResult,
        writer: (PersistedSyncState) -> Result<Unit>,
        quarantine: (String) -> String,
    ) {
        when (val result = reader()) {
            is DiskReadResult.Loaded -> {
                val ensured = if (result.state.identity.deviceId.isBlank()) {
                    result.state.copy(identity = result.state.identity.copy(deviceId = UUID.randomUUID().toString()))
                } else {
                    result.state
                }
                storeLockedForCorruption = false
                _state.value = ensured
                _recoveryState.value = StoreRecoveryState.Ok
                _lastWriteError.value = null
            }
            DiskReadResult.Missing -> {
                storeLockedForCorruption = false
                val fresh = createInitialState()
                _state.value = fresh
                _recoveryState.value = StoreRecoveryState.Ok
                writer(fresh).onFailure { err ->
                    val msg = err.message ?: "Could not save sync settings"
                    _lastWriteError.value = msg
                    _recoveryState.value = StoreRecoveryState.WriteError(msg)
                }
            }
            is DiskReadResult.Failed -> {
                // CRITICAL: never overwrite the unreadable file on disk.
                val qPath = quarantine(result.reason)
                storeLockedForCorruption = true
                _state.value = createInitialState()
                _recoveryState.value = StoreRecoveryState.CorruptedQuarantined(qPath, result.reason)
            }
        }
    }

    /** Retry reading the encrypted store after a transient keystore/IO failure. */
    fun retryLoad(context: Context): Boolean {
        synchronized(lock) {
            val ctx = context.applicationContext
            appContext = ctx
            val res = customStoreReader?.invoke() ?: readFromDisk(ctx)
            if (res is DiskReadResult.Loaded) {
                storeLockedForCorruption = false
                _state.value = res.state
                _recoveryState.value = StoreRecoveryState.Ok
                _lastWriteError.value = null
                return true
            }
            return false
        }
    }

    /** Called ONLY after explicit user confirmation to start fresh (quarantined backup stays on disk). */
    fun acknowledgeRecoveryAndReset() {
        synchronized(lock) {
            storeLockedForCorruption = false
            val fresh = createInitialState()
            _state.value = fresh
            _recoveryState.value = StoreRecoveryState.Ok
            _lastWriteError.value = null
            dirtyVersion.incrementAndGet()
        }
        flushNow()
    }

    fun initForTest(initial: PersistedSyncState? = null) {
        synchronized(lock) {
            testMode = true
            appContext = null
            storeLockedForCorruption = false
            customStoreReader = null
            customStoreWriter = null
            customQuarantineHandler = null
            _recoveryState.value = StoreRecoveryState.Ok
            _lastWriteError.value = null
            dirtyVersion.set(0L)
            writtenVersion.set(0L)
            writerScheduled.set(false)
            _state.value = initial ?: createInitialState()
        }
    }

    fun resetForTest() {
        synchronized(lock) {
            testMode = false
            appContext = null
            storeLockedForCorruption = false
            customStoreReader = null
            customStoreWriter = null
            customQuarantineHandler = null
            _recoveryState.value = StoreRecoveryState.Ok
            _lastWriteError.value = null
            dirtyVersion.set(0L)
            writtenVersion.set(0L)
            writerScheduled.set(false)
            _state.value = createInitialState()
        }
    }

    private fun mutate(transform: (PersistedSyncState) -> PersistedSyncState): PersistedSyncState {
        val updated = synchronized(lock) {
            val prev = _state.value
            val next = transform(prev)
            if (next === prev) return prev
            _state.value = next
            dirtyVersion.incrementAndGet()
            next
        }
        scheduleAsyncFlush()
        return updated
    }

    private fun scheduleAsyncFlush() {
        if (storeLockedForCorruption) return
        if (testMode && customStoreWriter == null) return
        if (!testMode && appContext == null) return
        if (writerScheduled.compareAndSet(false, true)) {
            writerScope.launch {
                try {
                    delay(WRITE_COALESCE_MS)
                    flushNow()
                } finally {
                    writerScheduled.set(false)
                    if (writtenVersion.get() < dirtyVersion.get()) {
                        scheduleAsyncFlush()
                    }
                }
            }
        }
    }

    /**
     * Force a synchronous encrypted commit of the latest in-memory snapshot.
     * Call before publishing ops, on app stop, and before background jobs exit.
     */
    fun flushNow(): Boolean {
        if (storeLockedForCorruption) return false
        val writer: ((PersistedSyncState) -> Result<Unit>)? = customStoreWriter ?: appContext?.let { ctx ->
            if (testMode) null else { s -> writeToDisk(ctx, s) }
        }
        if (writer == null) return true
        synchronized(writeLock) {
            val targetVer = dirtyVersion.get()
            if (targetVer <= writtenVersion.get()) return true
            val snapshot = _state.value
            val res = writer(snapshot)
            return res.fold(
                onSuccess = {
                    writtenVersion.set(targetVer)
                    _lastWriteError.value = null
                    if (_recoveryState.value is StoreRecoveryState.WriteError) {
                        _recoveryState.value = StoreRecoveryState.Ok
                    }
                    true
                },
                onFailure = { err ->
                    val msg = err.message ?: "Could not save sync state to device storage"
                    _lastWriteError.value = msg
                    _recoveryState.value = StoreRecoveryState.WriteError(msg)
                    false
                },
            )
        }
    }

    fun isDirty(): Boolean = dirtyVersion.get() > writtenVersion.get()

    // ---- Identity ----
    fun identity(): LocalDeviceIdentity = _state.value.identity

    fun updateDisplayName(name: String) {
        val trimmed = name.trim().take(48).ifBlank { return }
        mutate { s -> s.copy(identity = s.identity.copy(displayName = trimmed)) }
    }

    fun replaceIdentity(identity: LocalDeviceIdentity) {
        val withDevice = if (identity.deviceId.isBlank()) identity.copy(deviceId = UUID.randomUUID().toString()) else identity
        mutate { s -> s.copy(identity = withDevice) }
    }

    // ---- Group sync profiles ----
    fun profile(groupId: String): GroupSyncProfile? = _state.value.profiles[groupId]
    fun allProfiles(): Map<String, GroupSyncProfile> = _state.value.profiles

    fun upsertProfile(profile: GroupSyncProfile) {
        mutate { s -> s.copy(profiles = s.profiles + (profile.groupId to profile)) }
    }

    fun removeProfile(groupId: String) {
        mutate { s ->
            s.copy(
                profiles = s.profiles - groupId,
                opsByGroup = s.opsByGroup - groupId,
                lastHlcByGroup = s.lastHlcByGroup - groupId,
                appliedOpIdsByGroup = s.appliedOpIdsByGroup - groupId,
                entityHlcByGroup = s.entityHlcByGroup - groupId,
                pendingVoidExpensesByGroup = s.pendingVoidExpensesByGroup - groupId,
                pendingVoidSettlementsByGroup = s.pendingVoidSettlementsByGroup - groupId,
                syncedInvitationMacsByGroup = s.syncedInvitationMacsByGroup - groupId,
            )
        }
    }

    fun updateLastSynced(groupId: String, epochSec: Long) {
        mutate { s ->
            val cur = s.profiles[groupId] ?: return@mutate s
            if (epochSec <= cur.lastSyncedEpochSec) return@mutate s
            s.copy(profiles = s.profiles + (groupId to cur.copy(lastSyncedEpochSec = epochSec)))
        }
    }

    // ---- Group deletion tombstones ----
    fun isGroupDeleted(groupId: String): Boolean = groupId in _state.value.deletedGroupIds

    fun markGroupDeleted(groupId: String) {
        mutate { s ->
            if (groupId in s.deletedGroupIds) return@mutate s
            s.copy(deletedGroupIds = (s.deletedGroupIds + groupId).takeLast(MAX_DELETED_GROUPS))
        }
    }

    fun clearGroupDeleted(groupId: String) {
        mutate { s ->
            if (groupId !in s.deletedGroupIds) return@mutate s
            s.copy(deletedGroupIds = s.deletedGroupIds.filterNot { it == groupId })
        }
    }

    // ---- Cached O(1) HLC clock ----
    fun nextHlc(groupId: String, nowWallMs: Long = System.currentTimeMillis()): Pair<Long, Int> {
        var wall = nowWallMs
        var counter = 0
        mutate { s ->
            val prev = s.lastHlcByGroup[groupId]
            if (prev != null) {
                if (prev.wallMs > nowWallMs) {
                    wall = prev.wallMs
                    counter = prev.counter + 1
                } else if (prev.wallMs == nowWallMs) {
                    wall = nowWallMs
                    counter = prev.counter + 1
                }
            }
            s.copy(lastHlcByGroup = s.lastHlcByGroup + (groupId to HlcClock(wall, counter)))
        }
        return wall to counter
    }

    fun observeHlc(groupId: String, wallMs: Long, counter: Int) {
        mutate { s ->
            val prev = s.lastHlcByGroup[groupId]
            val incoming = HlcClock(wallMs, counter)
            if (prev != null && !incoming.isNewerThan(prev)) return@mutate s
            s.copy(lastHlcByGroup = s.lastHlcByGroup + (groupId to incoming))
        }
    }

    // ---- Persisted applied opIds & per-entity HLC LWW guards ----
    fun isOpApplied(groupId: String, opId: String): Boolean =
        _state.value.appliedOpIdsByGroup[groupId]?.contains(opId) == true

    fun markOpApplied(groupId: String, opId: String) {
        mutate { s ->
            val list = s.appliedOpIdsByGroup[groupId].orEmpty()
            if (opId in list) return@mutate s
            val updated = (list + opId).takeLast(MAX_APPLIED_OP_IDS_PER_GROUP)
            s.copy(appliedOpIdsByGroup = s.appliedOpIdsByGroup + (groupId to updated))
        }
    }

    fun shouldApplyEntity(groupId: String, entityKey: String, clock: HlcClock): Boolean {
        val current = _state.value.entityHlcByGroup[groupId]?.get(entityKey) ?: return true
        return clock.isNewerThan(current)
    }

    fun recordEntityHlc(groupId: String, entityKey: String, clock: HlcClock) {
        mutate { s ->
            val map = s.entityHlcByGroup[groupId].orEmpty()
            val cur = map[entityKey]
            if (cur != null && !clock.isNewerThan(cur)) return@mutate s
            s.copy(entityHlcByGroup = s.entityHlcByGroup + (groupId to (map + (entityKey to clock))))
        }
    }

    // ---- Pending early-void tombstones ----
    fun addPendingVoidExpense(groupId: String, expenseId: String) {
        mutate { s ->
            val cur = s.pendingVoidExpensesByGroup[groupId].orEmpty()
            if (expenseId in cur) return@mutate s
            s.copy(pendingVoidExpensesByGroup = s.pendingVoidExpensesByGroup + (groupId to (cur + expenseId).takeLast(500)))
        }
    }

    fun isExpenseTombstoned(groupId: String, expenseId: String): Boolean =
        _state.value.pendingVoidExpensesByGroup[groupId]?.contains(expenseId) == true

    fun addPendingVoidSettlement(groupId: String, settlementId: String) {
        mutate { s ->
            val cur = s.pendingVoidSettlementsByGroup[groupId].orEmpty()
            if (settlementId in cur) return@mutate s
            s.copy(pendingVoidSettlementsByGroup = s.pendingVoidSettlementsByGroup + (groupId to (cur + settlementId).takeLast(500)))
        }
    }

    fun isSettlementTombstoned(groupId: String, settlementId: String): Boolean =
        _state.value.pendingVoidSettlementsByGroup[groupId]?.contains(settlementId) == true

    // ---- Synced invitation HMAC proofs (memberId -> tokenMac) ----
    fun recordSyncedInvitationMac(groupId: String, memberId: String, tokenMac: String) {
        mutate { s ->
            val map = s.syncedInvitationMacsByGroup[groupId].orEmpty()
            s.copy(syncedInvitationMacsByGroup = s.syncedInvitationMacsByGroup + (groupId to (map + (memberId to tokenMac))))
        }
    }

    fun syncedInvitationMac(groupId: String, memberId: String): String? =
        _state.value.syncedInvitationMacsByGroup[groupId]?.get(memberId)

    // ---- Append-only CRDT operations ----
    fun opsForGroup(groupId: String): List<GroupOp> = _state.value.opsByGroup[groupId].orEmpty()
    fun allOps(): Map<String, List<GroupOp>> = _state.value.opsByGroup

    fun appendOp(op: GroupOp): Boolean {
        var added = false
        mutate { s ->
            val existing = s.opsByGroup[op.groupId].orEmpty()
            if (existing.any { it.opId == op.opId }) return@mutate s
            added = true
            val merged = GroupOpLogEngine.mergeOps(existing, listOf(op))
            val prevClock = s.lastHlcByGroup[op.groupId]
            val incomingClock = HlcClock(op.hlcWallMs, op.hlcCounter, op.opId)
            val nextClocks = if (prevClock == null || incomingClock.isNewerThan(prevClock)) {
                s.lastHlcByGroup + (op.groupId to incomingClock)
            } else {
                s.lastHlcByGroup
            }
            s.copy(
                opsByGroup = s.opsByGroup + (op.groupId to merged),
                lastHlcByGroup = nextClocks,
            )
        }
        return added
    }

    fun mergeOps(groupId: String, incoming: List<GroupOp>): Int {
        var addedCount = 0
        mutate { s ->
            val existing = s.opsByGroup[groupId].orEmpty()
            val merged = GroupOpLogEngine.mergeOps(existing, incoming)
            addedCount = (merged.size - existing.size).coerceAtLeast(0)
            if (addedCount == 0) return@mutate s
            s.copy(opsByGroup = s.opsByGroup + (groupId to merged))
        }
        return addedCount
    }

    fun markOpSyncState(groupId: String, opId: String, syncState: OpSyncState) {
        mutate { s ->
            val list = s.opsByGroup[groupId].orEmpty()
            val idx = list.indexOfFirst { it.opId == opId }
            if (idx < 0 || list[idx].syncState == syncState.key) return@mutate s
            val updated = list.toMutableList().apply { this[idx] = this[idx].copy(syncState = syncState.key) }
            s.copy(opsByGroup = s.opsByGroup + (groupId to updated))
        }
    }

    fun queuedOps(): List<GroupOp> =
        _state.value.opsByGroup.values.flatten().filter { it.syncState == OpSyncState.QUEUED.key }

    // ---- Relays ----
    fun relays(): List<RelayConfig> = _state.value.relays
    fun enabledRelayUrls(): List<String> = _state.value.relays.filter { it.enabled && NostrCrypto.isSafeRelayUrl(it.url) }.map { it.url }

    fun addRelay(url: String): Boolean {
        val clean = url.trim().trimEnd('/')
        if (!NostrCrypto.isSafeRelayUrl(clean)) return false
        var added = false
        mutate { s ->
            if (s.relays.any { it.url.equals(clean, ignoreCase = true) }) return@mutate s
            added = true
            s.copy(relays = s.relays + RelayConfig(url = clean, enabled = true, isDefault = false))
        }
        return added
    }

    fun removeRelay(url: String) {
        mutate { s -> s.copy(relays = s.relays.filterNot { it.url.equals(url, ignoreCase = true) }) }
    }

    fun setRelayEnabled(url: String, enabled: Boolean) {
        mutate { s ->
            s.copy(relays = s.relays.map { if (it.url.equals(url, ignoreCase = true)) it.copy(enabled = enabled) else it })
        }
    }

    fun recordRelayStatus(url: String, ok: Boolean, error: String? = null) {
        mutate { s ->
            s.copy(
                relays = s.relays.map {
                    if (it.url.equals(url, ignoreCase = true)) {
                        it.copy(
                            lastOkAtMs = if (ok) System.currentTimeMillis() else it.lastOkAtMs,
                            lastError = if (ok) null else error,
                        )
                    } else {
                        it
                    }
                },
            )
        }
    }

    fun resetDefaultRelays() {
        mutate { s ->
            s.copy(relays = DEFAULT_NOSTR_RELAYS.map { RelayConfig(it, enabled = true, isDefault = true) })
        }
    }

    // ---- Preferences ----
    fun prefs(): SyncBackupPrefs = _state.value.prefs

    fun updatePrefs(transform: (SyncBackupPrefs) -> SyncBackupPrefs) {
        mutate { s -> s.copy(prefs = transform(s.prefs)) }
    }

    // ---- Local shared updates feed ----
    fun pushUpdate(update: LocalSharedUpdate) {
        mutate { s ->
            val next = (listOf(update) + s.seenUpdates.filterNot { it.id == update.id }).take(200)
            s.copy(seenUpdates = next)
        }
    }

    fun markUpdateRead(id: String) {
        mutate { s -> s.copy(seenUpdates = s.seenUpdates.map { if (it.id == id) it.copy(read = true) else it }) }
    }

    fun markUpdatesRead(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val idSet = ids.toSet()
        mutate { s ->
            s.copy(
                seenUpdates = s.seenUpdates.map { if (it.id in idSet && !it.read) it.copy(read = true) else it },
            )
        }
    }

    fun markAllUpdatesRead() {
        mutate { s -> s.copy(seenUpdates = s.seenUpdates.map { it.copy(read = true) }) }
    }

    fun unreadMoneyCount(): Int = _state.value.seenUpdates.count { !it.read && it.kind == "money" }

    // ---- Backup snapshot / restore ----
    fun exportState(): PersistedSyncState = _state.value

    fun restoreState(incoming: PersistedSyncState, replace: Boolean) {
        synchronized(lock) {
            if (replace) storeLockedForCorruption = false
        }
        mutate { current ->
            if (replace) {
                incoming.copy(
                    identity = if (incoming.identity.deviceId.isBlank()) {
                        incoming.identity.copy(deviceId = UUID.randomUUID().toString())
                    } else {
                        incoming.identity
                    },
                )
            } else {
                val mergedProfiles = LinkedHashMap(current.profiles)
                incoming.profiles.forEach { (id, prof) ->
                    if (!mergedProfiles.containsKey(id)) mergedProfiles[id] = prof
                }
                val mergedOps = LinkedHashMap(current.opsByGroup)
                incoming.opsByGroup.forEach { (gid, ops) ->
                    mergedOps[gid] = GroupOpLogEngine.mergeOps(mergedOps[gid].orEmpty(), ops)
                }
                val mergedRelays = (current.relays + incoming.relays).distinctBy { it.url.lowercase() }
                val mergedUpdates = (current.seenUpdates + incoming.seenUpdates)
                    .distinctBy { it.id }
                    .sortedByDescending { it.atMs }
                    .take(200)
                current.copy(
                    profiles = mergedProfiles,
                    opsByGroup = mergedOps,
                    relays = mergedRelays,
                    seenUpdates = mergedUpdates,
                )
            }
        }
        flushNow()
    }

    // ---- Keystore AES-256-GCM disk persistence ----
    private fun getOrCreateMasterKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun storeFile(ctx: Context): File =
        File(File(ctx.filesDir, STORE_DIR).apply { mkdirs() }, STORE_FILE)

    private fun quarantineFile(ctx: Context, reason: String): String = runCatching {
        val src = storeFile(ctx)
        if (!src.exists()) return ""
        val dst = File(src.parentFile, "$STORE_FILE.quarantine.${System.currentTimeMillis()}")
        src.copyTo(dst, overwrite = true)
        dst.absolutePath
    }.getOrDefault("quarantine-unavailable ($reason)")

    private fun writeToDisk(ctx: Context, state: PersistedSyncState): Result<Unit> = runCatching {
        val plaintext = json.encodeToString(state).toByteArray(StandardCharsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plaintext)
        val payload = Base64.getEncoder().encodeToString(iv + ct)
        val target = storeFile(ctx)
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(payload, StandardCharsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(payload, StandardCharsets.UTF_8)
            tmp.delete()
        }
    }

    private fun readFromDisk(ctx: Context): DiskReadResult {
        val file = storeFile(ctx)
        if (!file.exists()) return DiskReadResult.Missing
        return runCatching {
            val blob = Base64.getDecoder().decode(file.readText(StandardCharsets.UTF_8).trim())
            require(blob.size > GCM_IV_LEN + 16) { "Encrypted sync store is truncated" }
            val iv = blob.copyOfRange(0, GCM_IV_LEN)
            val ct = blob.copyOfRange(GCM_IV_LEN, blob.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plaintext = String(cipher.doFinal(ct), StandardCharsets.UTF_8)
            DiskReadResult.Loaded(json.decodeFromString<PersistedSyncState>(plaintext))
        }.getOrElse { err ->
            DiskReadResult.Failed(err.message ?: err.javaClass.simpleName)
        }
    }
}

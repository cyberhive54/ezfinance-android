package com.ezfinance.app.data.sync

import com.ezfinance.app.platform.PlatformRuntime

import kotlinx.serialization.Serializable

/** EZfinance Open is strictly offline: online sync endpoints are not bundled. */
val DEFAULT_CLOUDFLARE_SYNC_URL: String
    get() = PlatformRuntime.backendOrNull()?.cloud?.defaultSyncServerUrl ?: ""

/** No default relays in the offline edition; shared sync types stay compatible with paid data. */
val DEFAULT_NOSTR_RELAYS: List<String>
    get() = PlatformRuntime.backendOrNull()?.cloud?.defaultNostrRelays ?: emptyList()

enum class GroupSyncMode(val key: String) {
    LOCAL("local"),
    NOSTR("nostr"),
    NOSTR_DRIVE("nostr_drive");

    companion object {
        fun fromKey(raw: String?): GroupSyncMode =
            entries.firstOrNull { it.key == raw } ?: LOCAL
    }
}

enum class GroupOpType(val key: String) {
    CREATE_GROUP("create_group"),
    GROUP_META("group_meta"),
    ADD_MEMBER("add_member"),
    INVITE_CREATED("invite_created"),
    CLAIM_MEMBER("claim_member"),
    REMOVE_MEMBER("remove_member"),
    ADD_EXPENSE("add_expense"),
    EDIT_EXPENSE("edit_expense"),
    VOID_EXPENSE("void_expense"),
    ADD_SETTLEMENT("add_settlement"),
    ADD_COMMENT("add_comment"),
    ROTATE_KEY("rotate_key"),
    SNAPSHOT("snapshot"),
    BUDGET_UPDATE("budget_update"),
    SETTINGS_UPDATE("settings_update"),
    CATEGORY_UPDATE("category_update"),
    RECURRING_UPDATE("recurring_update"),
    RECURRING_CONFIRM("recurring_confirm"),
    NUDGE("nudge");

    companion object {
        fun fromKey(raw: String): GroupOpType? =
            entries.firstOrNull { it.key == raw }
    }
}

enum class OpSyncState(val key: String) {
    LOCAL_ONLY("local_only"),
    QUEUED("queued"),
    PUBLISHED("published"),
    REMOTE_APPLIED("remote_applied"),
}

@Serializable
data class LocalDeviceIdentity(
    val pubKeyHex: String,
    val secretHex: String,
    val npub: String,
    val displayName: String = "You",
    val createdAtMs: Long = System.currentTimeMillis(),
    val deviceId: String = "",
)

@Serializable
data class ReceiptPointer(
    val driveFileId: String,
    val sha256Hex: String,
    val mimeType: String = "image/jpeg",
    val encrypted: Boolean = true,
    val sizeBytes: Long = 0L,
    val fileName: String = "receipt.jpg",
)

@Serializable
data class GroupSyncProfile(
    val groupId: String,
    val syncMode: String = GroupSyncMode.LOCAL.key,
    val groupSecretHex: String = "",
    val channelTag: String = "",
    val inviteCode: String = "",
    val driveFolderId: String? = null,
    val driveFolderUrl: String? = null,
    val encryptDriveReceipts: Boolean = true,
    val keyEpoch: Int = 1,
    val approvedMemberPubKeys: List<String> = emptyList(),
    val adminPubKeyHex: String? = null,
    val lastSyncedEpochSec: Long = 0L,
    val relays: List<String> = DEFAULT_NOSTR_RELAYS,
    val createdAtMs: Long = System.currentTimeMillis(),
    val inviteExpiryDays: Int? = null,
    val inviteCreatedAtMs: Long = System.currentTimeMillis(),
    /** "all" | "own" | "after_join" */
    val oldRecordsPolicy: String = "all",
    val autoSync: Boolean = true,
    /** Random 256-bit bearer token kept locally (only SHA-256 hash stored on Cloudflare D1). */
    val authToken: String = "",
    /** Last pulled server sequence ID (`group_ops.id`) for incremental sync. */
    val lastSyncedSeq: Long = 0L,
    /** Cloudflare Workers sync base URL (HTTPS only). */
    val syncServerUrl: String = DEFAULT_CLOUDFLARE_SYNC_URL,
    /** Whether this group has finished registering on the Cloudflare backend. */
    val registeredOnServer: Boolean = false,
    /** True when the last invite read came from legacy SHA-256 `ezf1:` encryption (reissue recommended). */
    val lastInviteUsesLegacy: Boolean = false,
    /** Previous epoch secrets kept (bounded) so in-flight ops sealed before a key rotation stay readable. */
    val epochSecrets: Map<Int, String> = emptyMap(),
) {
    val mode: GroupSyncMode get() = GroupSyncMode.fromKey(syncMode)
    val isLive: Boolean get() = mode != GroupSyncMode.LOCAL && groupSecretHex.length == 64
}

/**
 * Immutable append-only group operation (CRDT event-log entry).
 * Identical wire format across Nostr relays, Google Drive JSON archive, and `.ezgroup` delta files.
 */
@Serializable
data class GroupOp(
    val opId: String,
    val groupId: String,
    val authorPubKey: String,
    val authorName: String = "",
    val hlcWallMs: Long,
    val hlcCounter: Int = 0,
    val keyEpoch: Int = 1,
    val opType: String,
    val payloadJson: String,
    val signature: String,
    val syncState: String = OpSyncState.LOCAL_ONLY.key,
    val receiptPointer: ReceiptPointer? = null,
    val deviceId: String = "",
    val schemaVersion: Int = 1,
) {
    /** Canonical string signed by [authorPubKey] to prove authorship & prevent tampering. */
    fun signableContent(): String =
        "$opId|$groupId|$authorPubKey|$hlcWallMs|$hlcCounter|$keyEpoch|$opType|$payloadJson"
}

@Serializable
data class HlcClock(
    val wallMs: Long = 0L,
    val counter: Int = 0,
    val opId: String = "",
) {
    fun isNewerThan(other: HlcClock): Boolean = when {
        wallMs != other.wallMs -> wallMs > other.wallMs
        counter != other.counter -> counter > other.counter
        else -> opId > other.opId
    }
}

@Serializable
data class RelayConfig(
    val url: String,
    val enabled: Boolean = true,
    val isDefault: Boolean = false,
    val lastOkAtMs: Long = 0L,
    val lastError: String? = null,
)

@Serializable
data class SyncBackupPrefs(
    val driveAutoBackupEnabled: Boolean = false,
    val driveMirrorReceipts: Boolean = true,
    val lastDriveBackupAtMs: Long = 0L,
    val lastDriveBackupName: String? = null,
    val lastLocalBackupAtMs: Long = 0L,
    val recoveryPhraseSaved: Boolean = false,
    val advancedSelfHostedEnabled: Boolean = false,
    val backgroundSyncEnabled: Boolean = true,
    val syncServerUrl: String = DEFAULT_CLOUDFLARE_SYNC_URL,
)

sealed interface GroupSyncStatus {
    data object OfflineOnly : GroupSyncStatus
    data object Connecting : GroupSyncStatus
    data class Live(val connectedRelays: Int, val driveLinked: Boolean = false) : GroupSyncStatus
    data class Syncing(val pendingOps: Int) : GroupSyncStatus
    data class OfflineQueued(val pendingOps: Int) : GroupSyncStatus
    data object DriveNeedsLink : GroupSyncStatus
    data class Error(val message: String) : GroupSyncStatus
}

@Serializable
data class BackupManifest(
    val formatVersion: Int = 1,
    val appSchemaVersion: Int = 5,
    val createdAtMs: Long = System.currentTimeMillis(),
    val kind: String = "ezbackup", // ezbackup | ezgroup
    val encryption: String = "aes-256-gcm-pbkdf2-sha256",
    val kdfIterations: Int = 120_000,
    val entityCounts: Map<String, Int> = emptyMap(),
    val attachmentChecksums: Map<String, String> = emptyMap(),
    val includesIdentityKey: Boolean = false,
    val groupId: String? = null,
    val groupName: String? = null,
)

/** Clean wire payload stored inside `.ezgroup` delta exports/imports. */
@Serializable
data class EzGroupPackagePayload(
    val groupName: String,
    val emoji: String = "🍕",
    val type: String = "Trip",
    val currency: String = "INR",
    val syncProfile: GroupSyncProfile? = null,
    val ops: List<GroupOp> = emptyList(),
)

/**
 * Per-recipient key-rotation envelope: the new epoch credentials sealed to one member's
 * public key using ephemeral secp256k1 ECDH + HKDF-SHA256 + AES-256-GCM.
 */
@Serializable
data class WrappedKeyEnvelope(
    /** X-only public key of the fresh ephemeral keypair (hex, 64 chars). */
    val ephemeralPubHex: String,
    /** Base64 12-byte AES-GCM nonce. */
    val nonceB64: String,
    /** Base64 AES-256-GCM ciphertext (includes the 128-bit tag). */
    val ciphertextB64: String,
)

/** Credentials delivered to each remaining member inside a ROTATE_KEY wrapped envelope. */
@Serializable
data class RotationSecretPayload(
    val newSecretHex: String,
    val newAuthToken: String,
    val newInviteCode: String? = null,
)

/**
 * Applies an unwrapped rotation payload to a profile, keeping a bounded `epoch -> secret`
 * history so ops still in flight under older epochs remain decryptable.
 */
fun GroupSyncProfile.applyRotation(
    newEpoch: Int,
    payload: RotationSecretPayload,
    keepEpochs: Int = 5,
): GroupSyncProfile {
    val history = (epochSecrets + (keyEpoch to groupSecretHex))
        .filterKeys { it != newEpoch && it > newEpoch - keepEpochs }
        .filterValues { it.length == 64 }
    return copy(
        groupSecretHex = payload.newSecretHex,
        authToken = payload.newAuthToken.ifBlank { authToken },
        inviteCode = payload.newInviteCode?.takeIf { it.isNotBlank() } ?: inviteCode,
        keyEpoch = newEpoch,
        epochSecrets = history,
        lastInviteUsesLegacy = false,
    )
}

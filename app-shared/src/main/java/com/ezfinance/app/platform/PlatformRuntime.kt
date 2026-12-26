package com.ezfinance.app.platform

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.kyant.backdrop.Backdrop
import com.ezfinance.app.data.AuthOutcome
import com.ezfinance.app.data.local.CloudSyncPreferences
import com.ezfinance.app.data.local.LocalFinanceEngine
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.SharedNudgeRow
import com.ezfinance.app.data.munim.InstalledLocalModel
import com.ezfinance.app.data.munim.LocalModelSpec
import com.ezfinance.app.data.munim.LocalModelStore
import com.ezfinance.app.data.munim.MunimAuditEntry
import com.ezfinance.app.data.munim.MunimChatMessage
import com.ezfinance.app.data.munim.MunimProfile
import com.ezfinance.app.data.munim.MunimReply
import com.ezfinance.app.data.munim.MunimToolDef
import com.ezfinance.app.data.repository.FrankfurterSource
import com.ezfinance.app.data.repository.ProfileDataSource
import com.ezfinance.app.data.repository.SettingsDbDataSource
import com.ezfinance.app.data.sync.GroupOp
import com.ezfinance.app.data.sync.GroupOpType
import com.ezfinance.app.data.sync.GroupSyncProfile
import com.ezfinance.app.data.sync.GroupSyncStatus
import com.ezfinance.app.data.sync.NostrRelayPool
import com.ezfinance.app.ui.feature.pro.PaywallRequest
import com.ezfinance.app.ui.feature.settings.LicenceEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Minimal signed-in identity exposed to shared UI without depending on any auth SDK. */
data class PlatformUser(
    val userId: String,
    val email: String? = null,
)

/** Online/auth state contract implemented by the private paid platform. */
interface PlatformAuth {
    val isAvailable: Boolean
    val session: StateFlow<PlatformUser?>
    fun currentUser(): PlatformUser?
    suspend fun signOut(): AuthOutcome<Unit>
    suspend fun sendPasswordReset(email: String): AuthOutcome<Unit>
    suspend fun changePassword(current: String, next: String): AuthOutcome<Unit>
}

/** Online/cloud hooks implemented by the private paid platform. */
interface PlatformCloud {
    fun configure(prefs: CloudSyncPreferences)
    fun isCloudModeEnabled(prefs: CloudSyncPreferences): Boolean
    fun isCloudSyncActive(prefs: CloudSyncPreferences): Boolean
    fun currentUserId(): String?
    suspend fun setCustomSupabaseConfig(url: String, anonKey: String)
    suspend fun clearCustomSupabaseConfig()

    /** Optional cloud-backed sources; shared repositories fall back to local stores when null. */
    fun profileDataSource(): ProfileDataSource? = null
    fun settingsDbDataSource(): SettingsDbDataSource? = null

    /** Online-only helpers used by shared screens. */
    fun canStageShare(): Boolean = true
    fun serverActionBlockedMessage(): String? = null
    fun frankfurterSource(): FrankfurterSource? = null
    suspend fun saveAiAudit(ownerId: String, entry: MunimAuditEntry): Boolean = false
    suspend fun uploadPendingAttachments(engine: LocalFinanceEngine, userId: String): Int = 0
    suspend fun resolveCloudAttachment(attachment: AttachmentRow): String? = null
    suspend fun uploadProfilePhoto(bytes: ByteArray, mime: String): Result<String> =
        uploadImage(bytes, mime, "profile")
    suspend fun uploadImage(bytes: ByteArray, mime: String, module: String): Result<String> =
        Result.failure(IllegalStateException("Online image upload is not available."))
    fun signerBridge(): com.ezfinance.app.data.repository.SignerBridge? = null
    suspend fun sendNudgePush(nudge: SharedNudgeRow, recipientPubKey: String?): Result<Unit> =
        Result.success(Unit)
    val defaultSyncServerUrl: String get() = ""
    val defaultNostrRelays: List<String> get() = emptyList()
    suspend fun checkSyncServer(url: String): Result<Boolean> =
        Result.failure(IllegalStateException("Online sync is not available in this build."))
    suspend fun onSessionChanged(context: Context, userId: String?) {}
}

/** Local GGUF download (network) contract; null/offline implementation fails fast in OSS. */
interface PlatformModelDownloader {
    suspend fun download(
        store: LocalModelStore,
        spec: LocalModelSpec,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<InstalledLocalModel>
}

/** Remote OpenAI-compatible Munim transport; local-model inference stays shared. */
interface PlatformMunimRemote {
    fun cancel()
    suspend fun chat(
        profile: MunimProfile,
        apiKey: String,
        messages: List<MunimChatMessage>,
        tools: List<MunimToolDef>,
        stream: Boolean = true,
        onTextDelta: (String) -> Unit = {},
    ): MunimReply
    suspend fun fetchOpenRouterModels(): List<String>
    suspend fun testConnection(profile: MunimProfile, apiKey: String): Result<String>
}

/** Online group sync backend (Cloudflare sync + Nostr-compatible envelopes). */
interface PlatformOnlineGroups {
    val connectedRelayCount: StateFlow<Int>
    val lastSyncAtMs: StateFlow<Long>
    var onRemoteOpApplied: ((groupId: String, op: GroupOp) -> Unit)?

    fun statusForGroup(groupId: String): StateFlow<GroupSyncStatus>
    fun ensureConnected(urls: List<String> = emptyList())
    fun disconnectAll()
    fun enableLiveSync(
        groupId: String,
        name: String,
        emoji: String,
        type: String,
        currency: String,
        oldRecordsPolicy: String? = null,
    ): GroupSyncProfile
    fun syncGroupPolicy(groupId: String, name: String, emoji: String, type: String, currency: String)
    fun resetInviteCode(groupId: String, name: String, emoji: String, type: String, currency: String): GroupSyncProfile?
    fun publishOp(op: GroupOp, forceSend: Boolean = false)
    fun queueAndMaybePublish(groupId: String, opType: GroupOpType, payloadJson: String)
    fun setAutoSync(groupId: String, enabled: Boolean)
    fun flushOutbox()
    fun subscribeGroup(profile: GroupSyncProfile)
    fun syncAllLiveGroups()
    suspend fun syncAllLiveGroupsSuspend()
    suspend fun deleteCloudCopy(groupId: String): Result<Unit>
    fun canRotateGroupKey(groupId: String): Boolean
    suspend fun rotateGroupKey(groupId: String, removedMemberId: String? = null): Result<GroupSyncProfile>
    fun joinFromLinkPayload(
        payload: com.ezfinance.app.data.sync.NostrCrypto.InviteLinkPayload,
        sourceServerUrl: String? = null,
    ): NostrRelayPool.JoinResult
    suspend fun joinByInviteCode(rawCode: String, serverUrlOverride: String? = null): NostrRelayPool.JoinResult
    fun buildShareLink(groupId: String, name: String, emoji: String, type: String): String?
    fun buildCompactQrLink(groupId: String): String?
}

/** Store/referral hooks used from shared screens (no UI duplication). */
interface PlatformStore {
    suspend fun qualifyReferral(groupId: String) {}
}

/** Paid-only composable screens injected by the private platform. */
typealias PaywallSheetHook = @Composable (
    request: PaywallRequest,
    onDismiss: () -> Unit,
    onOpenCloudSync: () -> Unit,
    onOpenProScreen: () -> Unit,
    modifier: Modifier,
) -> Unit

typealias ProSettingsScreenHook = @Composable (
    onOpenCloudSync: () -> Unit,
    modifier: Modifier,
) -> Unit

typealias CloudSyncScreenHook = @Composable () -> Unit

typealias BackupAndSyncScreenHook = @Composable (
    onOpenLegacyExport: () -> Unit,
    onOpenLegacySelfHosted: () -> Unit,
    onOpenAccount: () -> Unit,
    modifier: Modifier,
) -> Unit

typealias SupportCenterScreenHook = @Composable (
    onOpenThread: (String) -> Unit,
    onSignIn: () -> Unit,
    initialCompose: Boolean,
    defaultType: String,
    modifier: Modifier,
) -> Unit

typealias SupportThreadScreenHook = @Composable (
    threadId: String,
    onSignIn: () -> Unit,
    modifier: Modifier,
) -> Unit

typealias NotificationsScreenHook = @Composable (
    onOpenSupportThread: (String) -> Unit,
    onOpenHome: () -> Unit,
    onOpenInbox: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier,
) -> Unit

typealias UpdatesScreenHook = @Composable (modifier: Modifier) -> Unit
typealias UpdateOverlaysHook = @Composable (backdrop: Backdrop, onOpenUpdates: () -> Unit) -> Unit

interface PlatformUi {
    val paywallSheet: PaywallSheetHook?
    val proSettingsScreen: ProSettingsScreenHook?
    val cloudSyncScreen: CloudSyncScreenHook?
    val backupAndSyncScreen: BackupAndSyncScreenHook?
    val supportCenterScreen: SupportCenterScreenHook?
    val supportThreadScreen: SupportThreadScreenHook?
    val notificationsScreen: NotificationsScreenHook?
    val updatesScreen: UpdatesScreenHook?
    val updateOverlays: UpdateOverlaysHook?
    fun hasUpdateAvailable(): Boolean = false
}

/**
 * Private paid platform installation. OSS installs nothing and shared code falls back
 * to its offline/local behavior.
 */
interface PlatformBackend {
    val isOnlineAvailable: Boolean
    val auth: PlatformAuth?
    val cloud: PlatformCloud?
    val ui: PlatformUi?
    val store: PlatformStore?
    val onlineGroups: PlatformOnlineGroups?
    val modelDownloader: PlatformModelDownloader?
    val munimRemote: PlatformMunimRemote?
    /** Non-null overrides the shared licence catalog (Direct lists ML Kit/Supabase/Ktor). */
    val licenceEntries: List<LicenceEntry>?
    /** Overrides for app version / signer config used by shared screens. */
    val appVersionName: String?
    val appVersionCode: Int?
    val attachmentsSignerUrl: String?
    val attachmentsSignerHosts: String?
    fun mainActivityClass(): Class<*>? = null
    fun init(context: Context) {}
}

object PlatformRuntime {
    @Volatile
    private var backend: PlatformBackend? = null

    fun install(platform: PlatformBackend) {
        backend = platform
    }

    fun backendOrNull(): PlatformBackend? = backend

    fun resetForTests() {
        backend = null
    }

    fun isOnlineAvailable(): Boolean = backend?.isOnlineAvailable == true

    fun currentUser(): PlatformUser? = backend?.auth?.currentUser()

    fun currentUserId(): String? = backend?.auth?.currentUser()?.userId

    fun authSession(): StateFlow<PlatformUser?> =
        backend?.auth?.session ?: offlineSession

    fun appVersionName(fallback: String): String =
        backend?.appVersionName?.takeIf { it.isNotBlank() } ?: fallback

    fun appVersionCode(fallback: Int): Int = backend?.appVersionCode ?: fallback

    fun attachmentsSignerUrl(fallback: String): String =
        backend?.attachmentsSignerUrl?.takeIf { it.isNotBlank() } ?: fallback

    fun attachmentsSignerHosts(fallback: String): String =
        backend?.attachmentsSignerHosts?.takeIf { it.isNotBlank() } ?: fallback

    private val offlineSession = MutableStateFlow<PlatformUser?>(null).asStateFlow()
}

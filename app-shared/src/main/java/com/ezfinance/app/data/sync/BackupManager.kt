package com.ezfinance.app.data.sync

import android.content.Context
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.model.BudgetRow
import com.ezfinance.app.data.model.CaptureRuleRow
import com.ezfinance.app.data.model.CapturedItemRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.GoalRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.SubscriptionRow
import com.ezfinance.app.data.model.TransactionRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Full portable encrypted `.ezbackup` & `.ezgroup` delta manager.
 *
 * Security safeguards:
 * - Passphrase-encrypted AES-256-GCM payload (`PBKDF2WithHmacSHA256`, 120k iterations)
 * - Zip-slip confinement check on every extracted entry
 * - Zip-bomb limits (max 2,000 entries, max 25 MB single file, max 120 MB total extracted)
 * - SHA-256 manifest verification before touching live SQLite state
 * - Zero API keys / zero Google OAuth required (works on every AGPL fork via Android SAF)
 */
object BackupManager {

    private const val MAX_ZIP_ENTRIES = 2_000
    private const val MAX_ENTRY_BYTES = 25L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = 120L * 1024L * 1024L
    private const val MANIFEST_ENTRY = "manifest.json"
    private const val PAYLOAD_ENTRY = "payload.ezb"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    data class WorkspaceSnapshot(
        val accounts: List<AccountRow> = emptyList(),
        val transactions: List<TransactionRow> = emptyList(),
        val ledgerEntries: List<TransactionRow> = emptyList(),
        val contacts: List<ContactRow> = emptyList(),
        val categories: List<CategoryRow> = emptyList(),
        val groups: List<GroupRow> = emptyList(),
        val splitExpenses: List<SplitExpenseRow> = emptyList(),
        val splitShares: List<SplitShareRow> = emptyList(),
        val settlements: List<SettlementRow> = emptyList(),
        val budgets: List<BudgetRow> = emptyList(),
        val goals: List<GoalRow> = emptyList(),
        val bills: List<BillRow> = emptyList(),
        val subscriptions: List<SubscriptionRow> = emptyList(),
        val captureRules: List<CaptureRuleRow> = emptyList(),
        val capturedItems: List<CapturedItemRow> = emptyList(),
        val syncState: LocalSyncStore.PersistedSyncState,
    )

    data class BackupPreview(
        val manifest: BackupManifest,
        val snapshot: WorkspaceSnapshot? = null,
        val groupPayload: EzGroupPackagePayload? = null,
        val attachmentBytesByName: Map<String, ByteArray> = emptyMap(),
    )

    data class RestoreSummary(
        val accountsRestored: Int,
        val groupsRestored: Int,
        val opsMerged: Int,
        val contactsRestored: Int,
        val rulesRestored: Int,
        val attachmentsRestored: Int,
    )

    suspend fun buildBackupZip(
        passphrase: String,
        attachmentsDir: File? = null,
        includeAttachments: Boolean = true,
    ): Result<Pair<ByteArray, BackupManifest>> = withContext(Dispatchers.IO) {
        runCatching {
            require(passphrase.length >= 6) { "Use a passphrase of at least 6 characters" }
            val engine = OfflineRuntime.engine
            val userId = OfflineRuntime.activeUserId()
            val groups = engine.listGroups(userId)
            val groupIds = groups.map { it.id }

            val snapshot = WorkspaceSnapshot(
                accounts = engine.listAccounts(userId),
                transactions = engine.listLedgerEntries(userId, source = "personal"),
                ledgerEntries = engine.listLedgerEntries(userId, source = "ledger"),
                contacts = engine.listContacts(userId),
                categories = engine.listCategories(userId),
                groups = groups,
                splitExpenses = if (groupIds.isNotEmpty()) engine.listSplitExpenses(groupIds) else emptyList(),
                splitShares = if (groupIds.isNotEmpty()) engine.listSplitShares(groupIds) else emptyList(),
                settlements = if (groupIds.isNotEmpty()) engine.listSettlements(groupIds) else emptyList(),
                budgets = engine.listBudgets(userId),
                goals = engine.listGoals(userId),
                bills = engine.listBills(userId),
                subscriptions = engine.listSubscriptions(userId),
                captureRules = engine.listCaptureRules(userId),
                capturedItems = engine.listCapturedItems(userId),
                syncState = LocalSyncStore.exportState(),
            )

            val attachmentFiles = if (includeAttachments && attachmentsDir != null && attachmentsDir.exists()) {
                attachmentsDir.listFiles().orEmpty()
                    .filter { it.isFile && it.length() in 1L..MAX_ENTRY_BYTES }
                    .take(500)
            } else {
                emptyList()
            }

            val checksums = LinkedHashMap<String, String>()
            val payloadBytes = json.encodeToString(snapshot).toByteArray(StandardCharsets.UTF_8)
            val encryptedPayload = BackupCrypto.encrypt(payloadBytes, passphrase)

            val bos = ByteArrayOutputStream()
            ZipOutputStream(bos).use { zos ->
                zos.putNextEntry(ZipEntry(PAYLOAD_ENTRY))
                zos.write(encryptedPayload)
                zos.closeEntry()

                for (file in attachmentFiles) {
                    val safeName = sanitizeEntryName(file.name) ?: continue
                    val raw = file.readBytes()
                    checksums[safeName] = NostrCrypto.sha256Hex(raw)
                    val encAtt = BackupCrypto.encrypt(raw, passphrase)
                    zos.putNextEntry(ZipEntry("attachments/$safeName.ezb"))
                    zos.write(encAtt)
                    zos.closeEntry()
                }

                val manifest = BackupManifest(
                    kind = "ezbackup",
                    entityCounts = mapOf(
                        "accounts" to snapshot.accounts.size,
                        "transactions" to snapshot.transactions.size,
                        "ledger" to snapshot.ledgerEntries.size,
                        "contacts" to snapshot.contacts.size,
                        "groups" to snapshot.groups.size,
                        "group_ops" to snapshot.syncState.opsByGroup.values.sumOf { it.size },
                        "rules" to snapshot.captureRules.size,
                        "attachments" to checksums.size,
                    ),
                    attachmentChecksums = checksums,
                    includesIdentityKey = true,
                )
                zos.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zos.write(json.encodeToString(manifest).toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()

                LocalSyncStore.updatePrefs { it.copy(lastLocalBackupAtMs = System.currentTimeMillis()) }
                return@runCatching bos.toByteArray() to manifest
            }
        }
    }

    /**
     * Re-encrypts an existing `.ezbackup` archive for a new passphrase without touching local data.
     * Decrypts and verifies the payload plus every attachment before returning a fresh archive
     * with the same manifest and entry layout (only the encryption envelopes change).
     */
    suspend fun reencryptBackupZip(
        zipBytes: ByteArray,
        oldPassphrase: String,
        newPassphrase: String,
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            require(newPassphrase.length >= 6) { "Use a passphrase of at least 6 characters" }
            val entries = safeUnzip(zipBytes)
            val manifestRaw = entries[MANIFEST_ENTRY] ?: error("Missing backup manifest")
            val manifest = json.decodeFromString<BackupManifest>(String(manifestRaw, StandardCharsets.UTF_8))
            require(manifest.kind == "ezbackup") { "Selected file is not an .ezbackup archive" }
            val iterations = manifest.kdfIterations
            val encPayload = entries[PAYLOAD_ENTRY] ?: error("Missing encrypted payload")
            val payload = decryptBackupEnvelope(encPayload, oldPassphrase, iterations)
            val reencryptedPayload = try {
                BackupCrypto.encrypt(payload, newPassphrase, iterations)
            } finally {
                payload.fill(0)
            }
            val reencryptedAttachments = LinkedHashMap<String, ByteArray>()
            entries.forEach { (name, bytes) ->
                if (!name.startsWith("attachments/")) return@forEach
                val mainEntry = if (name.endsWith(".ezb")) name.removeSuffix(".ezb") else name
                val baseName = mainEntry.removePrefix("attachments/")
                val clear = decryptBackupEnvelope(bytes, oldPassphrase, iterations)
                try {
                    manifest.attachmentChecksums[baseName]?.let { expectedHash ->
                        check(NostrCrypto.sha256Hex(clear) == expectedHash) {
                            "Attachment checksum mismatch in backup"
                        }
                    }
                    reencryptedAttachments[name] = BackupCrypto.encrypt(clear, newPassphrase, iterations)
                } finally {
                    clear.fill(0)
                }
            }
            val bos = ByteArrayOutputStream()
            ZipOutputStream(bos).use { zos ->
                zos.putNextEntry(ZipEntry(PAYLOAD_ENTRY))
                zos.write(reencryptedPayload)
                zos.closeEntry()
                reencryptedAttachments.forEach { (name, bytes) ->
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(bytes)
                    zos.closeEntry()
                }
                entries.forEach { (name, bytes) ->
                    if (name == PAYLOAD_ENTRY || name == MANIFEST_ENTRY || name.startsWith("attachments/")) {
                        return@forEach
                    }
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(bytes)
                    zos.closeEntry()
                }
                zos.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zos.write(manifestRaw)
                zos.closeEntry()
            }
            bos.toByteArray()
        }
    }

    private fun decryptBackupEnvelope(
        envelope: ByteArray,
        passphrase: String,
        iterations: Int,
    ): ByteArray = try {
        BackupCrypto.decrypt(envelope, passphrase, iterations)
    } catch (_: Exception) {
        error("Current backup passphrase is incorrect or the archive is corrupted.")
    }

    /** Parse & decrypt `.ezbackup` archive safely without modifying local DB until user confirms. */
    suspend fun previewBackupZip(zipBytes: ByteArray, passphrase: String): Result<BackupPreview> =
        withContext(Dispatchers.IO) {
            runCatching {
                val entries = safeUnzip(zipBytes)
                val manifestRaw = entries[MANIFEST_ENTRY] ?: error("Missing backup manifest")
                val manifest = json.decodeFromString<BackupManifest>(String(manifestRaw, StandardCharsets.UTF_8))
                require(manifest.kind == "ezbackup") { "Selected file is not an .ezbackup archive" }
                val encPayload = entries[PAYLOAD_ENTRY] ?: error("Missing encrypted payload")
                val decPayload = BackupCrypto.decrypt(encPayload, passphrase, manifest.kdfIterations)
                val snapshot = json.decodeFromString<WorkspaceSnapshot>(String(decPayload, StandardCharsets.UTF_8))

                val attachments = LinkedHashMap<String, ByteArray>()
                for ((name, expectedHash) in manifest.attachmentChecksums) {
                    val safeName = sanitizeEntryName(name) ?: continue
                    val encBytes = entries["attachments/$safeName.ezb"] ?: continue
                    val decBytes = BackupCrypto.decrypt(encBytes, passphrase, manifest.kdfIterations)
                    if (NostrCrypto.sha256Hex(decBytes) == expectedHash) {
                        attachments[safeName] = decBytes
                    }
                }
                BackupPreview(manifest = manifest, snapshot = snapshot, attachmentBytesByName = attachments)
            }
        }

    /** Apply a verified [BackupPreview] into local storage (Merge or Replace). */
    suspend fun applyBackupPreview(
        preview: BackupPreview,
        replace: Boolean,
        attachmentsDir: File? = null,
    ): Result<RestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val snap = preview.snapshot ?: error("Backup preview contains no workspace snapshot")
            val engine = OfflineRuntime.engine
            val userId = OfflineRuntime.activeUserId()

            val existingAccIds = engine.listAccounts(userId).map { it.id }.toSet()
            var accountsCount = 0
            for (acc in snap.accounts) {
                if (replace || acc.id !in existingAccIds) {
                    engine.upsertAccountFromCloud(acc.copy(userId = userId))
                    accountsCount++
                }
            }

            val existingContactIds = engine.listContacts(userId).map { it.id }.toSet()
            var contactsCount = 0
            for (c in snap.contacts) {
                if (replace || c.id !in existingContactIds) {
                    engine.upsertContactFromCloud(c.copy(userId = userId))
                    contactsCount++
                }
            }

            val existingRules = engine.listCaptureRules(userId).map { it.merchantKeyword.lowercase() }.toSet()
            var rulesCount = 0
            for (r in snap.captureRules) {
                if (replace || r.merchantKeyword.lowercase() !in existingRules) {
                    engine.upsertCaptureRule(r.copy(userId = userId))
                    rulesCount++
                }
            }

            var opsMerged = 0
            val prevOpsCount = LocalSyncStore.allOps().values.sumOf { it.size }
            LocalSyncStore.restoreState(snap.syncState, replace = replace)
            val newOpsCount = LocalSyncStore.allOps().values.sumOf { it.size }
            opsMerged = (newOpsCount - prevOpsCount).coerceAtLeast(0)

            var attCount = 0
            if (attachmentsDir != null && preview.attachmentBytesByName.isNotEmpty()) {
                val baseDir = attachmentsDir.apply { mkdirs() }.canonicalFile
                for ((safeName, bytes) in preview.attachmentBytesByName) {
                    val out = File(baseDir, safeName).canonicalFile
                    if (out.path.startsWith(baseDir.path + File.separator)) {
                        out.writeBytes(bytes)
                        attCount++
                    }
                }
            }

            RestoreSummary(
                accountsRestored = accountsCount,
                groupsRestored = snap.groups.size,
                opsMerged = opsMerged,
                contactsRestored = contactsCount,
                rulesRestored = rulesCount,
                attachmentsRestored = attCount,
            )
        }
    }

    /** Export a single group's CRDT delta snapshot as a compact encrypted `.ezgroup` package. */
    suspend fun buildEzGroupPackage(
        groupId: String,
        groupName: String,
        emoji: String = "🍕",
        type: String = "Trip",
        currency: String = "INR",
        passphrase: String? = null,
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val profile = LocalSyncStore.profile(groupId)
            val ops = LocalSyncStore.opsForGroup(groupId)
            val payload = EzGroupPackagePayload(
                groupName = groupName,
                emoji = emoji,
                type = type,
                currency = currency,
                syncProfile = profile,
                ops = ops,
            )
            val rawPayload = json.encodeToString(payload).toByteArray(StandardCharsets.UTF_8)
            val effectiveKey = when {
                !passphrase.isNullOrBlank() -> passphrase
                profile?.isLive == true -> profile.groupSecretHex
                else -> null
            }
            val payloadBytes = if (effectiveKey != null) BackupCrypto.encrypt(rawPayload, effectiveKey) else rawPayload
            val manifest = BackupManifest(
                kind = "ezgroup",
                encryption = if (effectiveKey != null) "aes-256-gcm-pbkdf2-sha256" else "none",
                entityCounts = mapOf("ops" to ops.size),
                groupId = groupId,
                groupName = groupName,
            )
            val bos = ByteArrayOutputStream()
            ZipOutputStream(bos).use { zos ->
                zos.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zos.write(json.encodeToString(manifest).toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry(if (effectiveKey != null) PAYLOAD_ENTRY else "group.json"))
                zos.write(payloadBytes)
                zos.closeEntry()
            }
            bos.toByteArray()
        }
    }

    /** Import an `.ezgroup` delta file cleanly (idempotent CRDT merge by `opId`). */
    suspend fun importEzGroupPackage(
        zipBytes: ByteArray,
        passphraseOrGroupSecret: String? = null,
    ): Result<Pair<EzGroupPackagePayload, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            val entries = safeUnzip(zipBytes)
            val manifest = json.decodeFromString<BackupManifest>(
                String(entries[MANIFEST_ENTRY] ?: error("Missing .ezgroup manifest"), StandardCharsets.UTF_8),
            )
            require(manifest.kind == "ezgroup") { "Selected file is not an .ezgroup package" }
            val rawBytes = when {
                entries.containsKey("group.json") -> entries.getValue("group.json")
                entries.containsKey(PAYLOAD_ENTRY) -> {
                    val key = passphraseOrGroupSecret?.takeIf { it.isNotBlank() }
                        ?: manifest.groupId?.let { LocalSyncStore.profile(it)?.groupSecretHex }
                        ?: error("Enter the passphrase or group key to open this encrypted .ezgroup file")
                    BackupCrypto.decrypt(entries.getValue(PAYLOAD_ENTRY), key, manifest.kdfIterations)
                }
                else -> error("Invalid .ezgroup package contents")
            }
            val pkg = json.decodeFromString<EzGroupPackagePayload>(String(rawBytes, StandardCharsets.UTF_8))
            val gid = pkg.syncProfile?.groupId ?: manifest.groupId ?: pkg.ops.firstOrNull()?.groupId ?: error("Missing groupId in .ezgroup")
            pkg.syncProfile?.let { LocalSyncStore.upsertProfile(it) }
            val allowedPubKeys = pkg.syncProfile?.approvedMemberPubKeys?.takeIf { it.isNotEmpty() }?.toSet()
            val verifiedOps = pkg.ops.filter { GroupOpLogEngine.verifyOpSignature(it, allowedPubKeys) }
            val merged = LocalSyncStore.mergeOps(gid, verifiedOps)
            pkg to merged
        }
    }

    private fun sanitizeEntryName(name: String): String? {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
        if (base.isBlank() || base == "." || base == ".." || base.contains("..")) return null
        return base.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)
    }

    /** Safely reads zip bytes with strict entry count, size, and path-traversal guards. */
    fun safeUnzip(zipBytes: ByteArray): Map<String, ByteArray> {
        require(zipBytes.size.toLong() <= MAX_TOTAL_BYTES) { "Archive exceeds maximum allowed size" }
        val result = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0L
        var count = 0
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                count++
                require(count <= MAX_ZIP_ENTRIES) { "Archive contains too many files" }
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val normalized = entry.name.replace('\\', '/')
                require(!normalized.startsWith("/") && !normalized.contains("..")) { "Unsafe path in archive: ${entry.name}" }
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var entrySize = 0L
                while (true) {
                    val read = zis.read(buf)
                    if (read <= 0) break
                    entrySize += read
                    totalBytes += read
                    require(entrySize <= MAX_ENTRY_BYTES) { "Archive entry exceeds size limit" }
                    require(totalBytes <= MAX_TOTAL_BYTES) { "Expanded archive exceeds safety limit" }
                    out.write(buf, 0, read)
                }
                result[normalized] = out.toByteArray()
                zis.closeEntry()
            }
        }
        return result
    }

    fun defaultBackupFileName(): String {
        val day = java.time.LocalDate.now().toString()
        return "EZfinance-backup-$day.ezbackup"
    }

    fun defaultGroupFileName(groupName: String): String {
        val slug = groupName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "group" }
        return "ezfinance-$slug.ezgroup"
    }

    fun writeTempShareFile(context: Context, fileName: String, bytes: ByteArray): File {
        val dir = File(context.cacheDir, "shared_exports").apply { mkdirs() }
        val file = File(dir, sanitizeEntryName(fileName) ?: "export.ezgroup")
        file.writeBytes(bytes)
        return file
    }
}

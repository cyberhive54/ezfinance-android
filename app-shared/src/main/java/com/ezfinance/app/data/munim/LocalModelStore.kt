package com.ezfinance.app.data.munim

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/** Installed local model metadata (stored in app-private prefs; model files are app-private). */
@Serializable
data class InstalledLocalModel(
    val id: String,
    val displayName: String,
    val tierKey: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val installedAtMs: Long,
    /** "catalog" for curated HuggingFace downloads, "imported" for SAF/user GGUF files. */
    val source: String,
    val licenseLabel: String,
    val licenseUrl: String? = null,
    val verified: Boolean = true,
    val parametersLabel: String = "",
    val quantization: String = "",
    val contextWindow: Int = 0,
)

/**
 * App-private model storage + installed registry (Phase A).
 *
 * - Verified model files live in `filesDir/munim_models/`.
 * - Partial downloads/imports live in `filesDir/munim_models_pending/` and are never
 *   auto-detected as installed.
 * - Manual imports validate the GGUF magic/version and record their SHA-256 locally; custom
 *   models are clearly marked as user-supplied.
 */
class LocalModelStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Any()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val modelsRoot = File(appContext.filesDir, "munim_models")
    private val pendingRoot = File(appContext.filesDir, "munim_models_pending")

    fun modelsDir(): File = modelsRoot.also { it.mkdirs() }
    fun pendingDir(): File = pendingRoot.also { it.mkdirs() }

    fun modelFile(model: InstalledLocalModel): File = File(modelsDir(), model.fileName)

    fun downloadPartFile(spec: LocalModelSpec): File =
        File(pendingDir(), "${spec.id}.part")

    fun installed(): List<InstalledLocalModel> = synchronized(lock) {
        val stored = readInstalled()
        val live = stored.filter { model ->
            val file = File(modelsRoot, model.fileName)
            file.isFile && file.length() == model.sizeBytes
        }
        if (live.size != stored.size) writeInstalled(live)
        live.sortedByDescending { it.installedAtMs }
    }

    fun activeId(): String? = synchronized(lock) {
        val active = prefs.getString(KEY_ACTIVE, null)
        if (active != null && installed().any { it.id == active }) active else null
    }

    fun activeModel(): InstalledLocalModel? = synchronized(lock) {
        val active = activeId() ?: return@synchronized null
        installed().firstOrNull { it.id == active }
    }

    fun onboardingDismissed(): Boolean = prefs.getBoolean(KEY_ONBOARDING_DISMISSED, false)

    fun markOnboardingDismissed() {
        prefs.edit().putBoolean(KEY_ONBOARDING_DISMISSED, true).apply()
    }

    fun setActive(id: String?) = synchronized(lock) {
        if (id == null) {
            prefs.edit().remove(KEY_ACTIVE).apply()
            return@synchronized
        }
        val live = installed()
        if (live.none { it.id == id }) return@synchronized
        prefs.edit().putString(KEY_ACTIVE, id).apply()
    }

    fun register(model: InstalledLocalModel) = synchronized(lock) {
        val existing = readInstalled().filterNot { it.id == model.id }
        val next = (existing + model).sortedByDescending { it.installedAtMs }
        writeInstalled(next)
        if (prefs.getString(KEY_ACTIVE, null).isNullOrBlank()) {
            prefs.edit().putString(KEY_ACTIVE, model.id).apply()
        }
        Unit
    }

    fun delete(id: String): Boolean = synchronized(lock) {
        val stored = readInstalled()
        val target = stored.firstOrNull { it.id == id } ?: return@synchronized false
        runCatching { File(modelsRoot, target.fileName).delete() }
        val next = stored.filterNot { it.id == id }
        writeInstalled(next)
        if (prefs.getString(KEY_ACTIVE, null) == id) {
            val replacement = next.maxByOrNull { it.installedAtMs }?.id
            if (replacement != null) prefs.edit().putString(KEY_ACTIVE, replacement).apply()
            else prefs.edit().remove(KEY_ACTIVE).apply()
        }
        true
    }

    /** Removes every downloaded/imported model and its pending partials. */
    fun clearAll() = synchronized(lock) {
        runCatching { modelsRoot.deleteRecursively() }
        runCatching { pendingRoot.deleteRecursively() }
        prefs.edit().remove(KEY_INSTALLED).remove(KEY_ACTIVE).apply()
        Unit
    }

    /** Moves a verified downloaded file into the models folder and registers it. */
    fun finalizeCatalogDownload(
        spec: LocalModelSpec,
        part: File,
        alreadyVerified: Boolean = false,
    ): InstalledLocalModel {
        require(part.isFile) { "Downloaded file is missing." }
        require(part.length() == spec.sizeBytes) { "Downloaded file size mismatch." }
        if (!alreadyVerified) {
            require(sha256(part).equals(spec.sha256, ignoreCase = true)) {
                "Checksum mismatch. The download was discarded; please try again."
            }
        }
        val headerProblem = validateGgufHeader(part)
        require(headerProblem == null) { headerProblem ?: "Invalid GGUF file." }
        val target = File(modelsDir(), spec.fileName)
        moveAtomically(part, target)
        val model = InstalledLocalModel(
            id = spec.id,
            displayName = spec.displayName,
            tierKey = spec.tier.key,
            fileName = spec.fileName,
            sizeBytes = spec.sizeBytes,
            sha256 = spec.sha256,
            installedAtMs = System.currentTimeMillis(),
            source = SOURCE_CATALOG,
            licenseLabel = spec.licenseLabel,
            licenseUrl = spec.licenseUrl,
            verified = true,
            parametersLabel = spec.parametersLabel,
            quantization = spec.quantization,
            contextWindow = spec.contextWindow,
        )
        register(model)
        return model
    }

    /**
     * Imports a user-picked `.gguf` via SAF. The file is streamed to a temp file, validated
     * for basic GGUF structure, hashed locally, then atomically moved into app-private storage.
     */
    suspend fun importFromUri(
        uri: Uri,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): Result<InstalledLocalModel> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = appContext.contentResolver
            val displayName = queryDisplayName(uri)?.substringBeforeLast('.').orEmpty()
                .replace(Regex("[^A-Za-z0-9 _.-]"), " ")
                .trim()
                .take(42)
                .ifBlank { "Imported model" }
            val declaredSize = querySize(uri)?.takeIf { it > 0L }
            if (declaredSize != null && declaredSize > LocalModelCatalog.MAX_IMPORT_BYTES) {
                error("Model file is larger than the 8 GB import limit.")
            }
            val requiredHeadroom = (declaredSize ?: 0L) + LocalModelCatalog.EXTRA_STORAGE_HEADROOM_BYTES
            val free = modelsDir().usableSpace
            if (free < requiredHeadroom.coerceAtLeast(LocalModelCatalog.EXTRA_STORAGE_HEADROOM_BYTES)) {
                error(
                    "Not enough free space. Needs " +
                        formatLocalBytes(requiredHeadroom.coerceAtLeast(LocalModelCatalog.EXTRA_STORAGE_HEADROOM_BYTES)) +
                        " free.",
                )
            }
            val temp = File(pendingDir(), "import_${System.currentTimeMillis()}.part")
            val digest = MessageDigest.getInstance("SHA-256")
            var copied = 0L
            val input = resolver.openInputStream(uri) ?: error("Could not open the selected file.")
            try {
                input.use { inp ->
                    FileOutputStream(temp).use { out ->
                        val buffer = ByteArray(256 * 1024)
                        while (true) {
                            val read = inp.read(buffer)
                            if (read <= 0) break
                            copied += read
                            if (copied > LocalModelCatalog.MAX_IMPORT_BYTES) {
                                error("Model file is larger than the 8 GB import limit.")
                            }
                            out.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            onProgress(copied, declaredSize ?: -1L)
                        }
                    }
                }
                val headerProblem = validateGgufHeader(temp)
                if (headerProblem != null) error(headerProblem)
                val sha = hexDigest(digest.digest())
                val id = "custom_${sha.take(12)}"
                val targetName = "$id.gguf"
                val target = File(modelsDir(), targetName)
                moveAtomically(temp, target)
                val model = InstalledLocalModel(
                    id = id,
                    displayName = displayName,
                    tierKey = "custom",
                    fileName = targetName,
                    sizeBytes = copied,
                    sha256 = sha,
                    installedAtMs = System.currentTimeMillis(),
                    source = SOURCE_IMPORTED,
                    licenseLabel = "User-supplied file",
                    licenseUrl = null,
                    // Header validated and local digest recorded; license/quality is user's responsibility.
                    verified = false,
                    parametersLabel = "Custom GGUF",
                    quantization = "",
                    contextWindow = 0,
                )
                register(model)
                model
            } catch (t: Throwable) {
                runCatching { temp.delete() }
                throw t
            }
        }
    }

    private fun readInstalled(): List<InstalledLocalModel> {
        val raw = prefs.getString(KEY_INSTALLED, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(InstalledLocalModel.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    private fun writeInstalled(models: List<InstalledLocalModel>) {
        val encoded = json.encodeToString(ListSerializer(InstalledLocalModel.serializer()), models)
        prefs.edit().putString(KEY_INSTALLED, encoded).apply()
    }

    private fun queryDisplayName(uri: Uri): String? =
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()

    private fun querySize(uri: Uri): Long? =
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
                }
        }.getOrNull()

    private fun moveAtomically(source: File, target: File) {
        if (target.exists()) target.delete()
        if (source.renameTo(target)) return
        source.copyTo(target, overwrite = true)
        source.delete()
    }

    companion object {
        const val SOURCE_CATALOG = "catalog"
        const val SOURCE_IMPORTED = "imported"
        private const val PREFS = "ezfinance_local_models"
        private const val KEY_INSTALLED = "installed_json"
        private const val KEY_ACTIVE = "active_id"
        private const val KEY_ONBOARDING_DISMISSED = "onboarding_dismissed"
        private const val MIN_GGUF_BYTES = 64L * 1024L

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return hexDigest(digest.digest())
        }

        private fun hexDigest(bytes: ByteArray): String = buildString(bytes.size * 2) {
            bytes.forEach { byte ->
                val value = byte.toInt() and 0xFF
                append(HEX[value ushr 4])
                append(HEX[value and 0x0F])
            }
        }

        private const val HEX = "0123456789abcdef"

        fun validateGgufHeader(file: File): String? {
            if (!file.isFile) return "Model file is missing."
            if (file.length() < MIN_GGUF_BYTES) return "File is too small to be a GGUF model."
            val header = ByteArray(8)
            val read = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(0)
            if (read < 8) return "File is too small to be a GGUF model."
            return validateGgufHeaderBytes(header)
        }

        /** Pure header check: magic `GGUF` + supported little-endian version (1..3). */
        fun validateGgufHeaderBytes(header: ByteArray): String? = ggufHeaderProblem(header)
    }
}

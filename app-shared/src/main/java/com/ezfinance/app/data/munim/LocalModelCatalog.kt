package com.ezfinance.app.data.munim

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import java.util.Locale

/** Device suitability tier for on-device GGUF inference (Phase A). */
enum class LocalDeviceTier(val key: String, val label: String) {
    UNSUPPORTED("unsupported", "Unavailable"),
    BASIC("basic", "Local basic"),
    RECOMMENDED("recommended", "Local recommended"),
}

/** Model tier — mirrors the two supported phone RAM classes. */
enum class LocalModelTier(val key: String, val label: String) {
    BASIC("basic", "Local basic"),
    RECOMMENDED("recommended", "Local recommended"),
}

/**
 * APK-bundled catalog entry. Models are never bundled in the APK: only metadata + pinned
 * HuggingFace URLs + SHA-256 live here; GGUF weights download/import separately.
 */
data class LocalModelSpec(
    val id: String,
    val displayName: String,
    val tier: LocalModelTier,
    val fileName: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
    val parametersLabel: String,
    val quantization: String,
    val licenseLabel: String,
    val licenseUrl: String,
    val contextWindow: Int,
    val qualityNote: String,
    val sourceRepo: String,
    val revision: String,
    val vision: Boolean = false,
)

/** Encrypted-session-preferred, app-local interpretation of a device's local-AI capability. */
data class LocalDeviceProfile(
    val tier: LocalDeviceTier,
    val abiSupported: Boolean,
    val totalRamBytes: Long,
    val availableRamBytes: Long? = null,
    val freeStorageBytes: Long,
    val reason: String,
) {
    val canRunLocal: Boolean get() = tier != LocalDeviceTier.UNSUPPORTED
}

data class LocalModelFit(
    val allowed: Boolean,
    val reason: String? = null,
)

object LocalModelCatalog {

    /** Required free storage headroom beyond the model file itself. */
    const val EXTRA_STORAGE_HEADROOM_BYTES: Long = 2L * 1024 * 1024 * 1024
    /** Imported GGUF file cap (defensive; official models are far smaller). */
    const val MAX_IMPORT_BYTES: Long = 8L * 1024 * 1024 * 1024
    /** Calibrated against Android's totalMem (typically ~0.5–0.8 GiB below marketed RAM). */
    const val BASIC_MIN_TOTAL_MEM_BYTES: Long = 5L * 1024 * 1024 * 1024
    const val RECOMMENDED_MIN_TOTAL_MEM_BYTES: Long = 7L * 1024 * 1024 * 1024

    val models: List<LocalModelSpec> = listOf(
        LocalModelSpec(
            id = "qwen2_5_1_5b_instruct_q4_k_m",
            displayName = "Qwen 2.5 · 1.5B Instruct",
            tier = LocalModelTier.BASIC,
            fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
            url = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/91cad51170dc346986eccefdc2dd33a9da36ead9/qwen2.5-1.5b-instruct-q4_k_m.gguf",
            sha256 = "6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e",
            sizeBytes = 1_117_320_736L,
            parametersLabel = "1.5B",
            quantization = "Q4_K_M",
            licenseLabel = "Apache 2.0",
            licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            contextWindow = 8192,
            qualityNote = "Fast and light for simple lookups. Complex multi-step writes may need patience.",
            sourceRepo = "Qwen/Qwen2.5-1.5B-Instruct-GGUF",
            revision = "91cad51170dc346986eccefdc2dd33a9da36ead9",
        ),
        LocalModelSpec(
            id = "phi_3_5_mini_instruct_q4_k_m",
            displayName = "Phi 3.5 · 3.8B Mini Instruct",
            tier = LocalModelTier.RECOMMENDED,
            fileName = "Phi-3.5-mini-instruct-Q4_K_M.gguf",
            url = "https://huggingface.co/bartowski/Phi-3.5-mini-instruct-GGUF/resolve/6d70da17e749a471ccb62ade694486011a75cda3/Phi-3.5-mini-instruct-Q4_K_M.gguf",
            sha256 = "e4165e3a71af97f1b4820da61079826d8752a2088e313af0c7d346796c38eff5",
            sizeBytes = 2_393_232_672L,
            parametersLabel = "3.8B",
            quantization = "Q4_K_M",
            licenseLabel = "MIT",
            licenseUrl = "https://opensource.org/license/mit",
            contextWindow = 8192,
            qualityNote = "Better multi-step planning and tool use. Needs an 8 GB class phone and more storage.",
            sourceRepo = "bartowski/Phi-3.5-mini-instruct-GGUF",
            revision = "6d70da17e749a471ccb62ade694486011a75cda3",
        ),
    )

    fun byId(id: String): LocalModelSpec? = models.firstOrNull { it.id == id }

    fun forTier(tier: LocalModelTier): List<LocalModelSpec> = models.filter { it.tier == tier }

    /** Models offered for a device tier; recommended devices may also choose the basic model. */
    fun selectableFor(deviceTier: LocalDeviceTier): List<LocalModelSpec> = when (deviceTier) {
        LocalDeviceTier.UNSUPPORTED -> emptyList()
        LocalDeviceTier.BASIC -> models.filter { it.tier == LocalModelTier.BASIC }
        LocalDeviceTier.RECOMMENDED -> models
    }

    /** Pure integrity check for the bundled catalog; returns human-readable problems. */
    fun validateCatalog(): List<String> {
        val problems = mutableListOf<String>()
        val ids = mutableSetOf<String>()
        models.forEach { spec ->
            if (spec.id.isBlank()) problems += "Blank model id"
            if (!ids.add(spec.id)) problems += "Duplicate model id: ${spec.id}"
            if (!spec.url.startsWith("https://")) problems += "${spec.id}: URL is not HTTPS"
            if (!spec.url.contains("/resolve/${spec.revision}/")) problems += "${spec.id}: URL is not commit-pinned"
            if (!Regex("[0-9a-f]{64}").matches(spec.sha256)) problems += "${spec.id}: invalid SHA-256"
            if (spec.sizeBytes <= 0L) problems += "${spec.id}: invalid size"
            if (spec.contextWindow !in 2048..65536) problems += "${spec.id}: invalid context window"
            if (spec.fileName.contains("/") || spec.fileName.contains("..")) problems += "${spec.id}: unsafe file name"
            if (spec.vision) problems += "${spec.id}: local vision is not supported in this phase"
        }
        return problems
    }

    fun requiredStorageBytes(spec: LocalModelSpec): Long = spec.sizeBytes + EXTRA_STORAGE_HEADROOM_BYTES
}

fun classifyLocalDeviceTier(abiSupported: Boolean, totalRamBytes: Long): LocalDeviceTier = when {
    !abiSupported -> LocalDeviceTier.UNSUPPORTED
    totalRamBytes >= LocalModelCatalog.RECOMMENDED_MIN_TOTAL_MEM_BYTES -> LocalDeviceTier.RECOMMENDED
    totalRamBytes >= LocalModelCatalog.BASIC_MIN_TOTAL_MEM_BYTES -> LocalDeviceTier.BASIC
    else -> LocalDeviceTier.UNSUPPORTED
}

fun localModelFit(
    profile: LocalDeviceProfile,
    spec: LocalModelSpec,
    freeStorageBytes: Long = profile.freeStorageBytes,
): LocalModelFit {
    if (profile.tier == LocalDeviceTier.UNSUPPORTED) {
        return LocalModelFit(false, profile.reason)
    }
    if (spec.tier == LocalModelTier.RECOMMENDED && profile.tier == LocalDeviceTier.BASIC) {
        return LocalModelFit(false, "This model is for 8 GB+ phones. Choose Local basic.")
    }
    val required = LocalModelCatalog.requiredStorageBytes(spec)
    if (freeStorageBytes < required) {
        return LocalModelFit(
            false,
            "Needs ${formatLocalBytes(required)} free (including 2 GB headroom). ${formatLocalBytes(freeStorageBytes)} available.",
        )
    }
    return LocalModelFit(true)
}

fun detectLocalDeviceProfile(context: Context): LocalDeviceProfile {
    val abiSupported = Build.SUPPORTED_ABIS.any { it.equals("arm64-v8a", ignoreCase = true) }
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val mi = ActivityManager.MemoryInfo()
    runCatching { am?.getMemoryInfo(mi) }
    val totalRam = mi.totalMem.takeIf { it > 0L } ?: 0L
    val availRam = mi.availMem.takeIf { it > 0L }
    val freeStorage = runCatching { StatFs(context.filesDir.absolutePath).availableBytes }.getOrDefault(0L)
    val tier = classifyLocalDeviceTier(abiSupported, totalRam)
    val reason = when (tier) {
        LocalDeviceTier.UNSUPPORTED -> when {
            !abiSupported -> "Local AI needs a 64-bit ARM phone."
            else -> "Local AI needs at least 6 GB RAM on this phone."
        }
        LocalDeviceTier.BASIC -> "Runs 1–2B Q4 models; larger models need an 8 GB+ phone."
        LocalDeviceTier.RECOMMENDED -> "Can run larger 3–4B Q4 models on this phone."
    }
    return LocalDeviceProfile(
        tier = tier,
        abiSupported = abiSupported,
        totalRamBytes = totalRam,
        availableRamBytes = availRam,
        freeStorageBytes = freeStorage,
        reason = reason,
    )
}

/** Pure GGUF header check used by import and download verification: magic `GGUF` + version 1..3. */
fun ggufHeaderProblem(header: ByteArray): String? {
    if (header.size < 8) return "Not a GGUF file."
    if (header[0] != 0x47.toByte() || header[1] != 0x47.toByte() ||
        header[2] != 0x55.toByte() || header[3] != 0x46.toByte()
    ) {
        return "Not a GGUF file (missing GGUF magic)."
    }
    val version = (header[4].toInt() and 0xFF) or
        ((header[5].toInt() and 0xFF) shl 8) or
        ((header[6].toInt() and 0xFF) shl 16) or
        ((header[7].toInt() and 0xFF) shl 24)
    if (version !in 1..3) return "Unsupported GGUF version ($version)."
    return null
}

fun formatLocalBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) String.format(Locale.US, "%.2f GB", gb)
    else String.format(Locale.US, "%.0f MB", bytes / (1024.0 * 1024.0))
}

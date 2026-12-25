package com.ezfinance.app.data.munim

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File

/** True when the manually selected route has a ready provider; never switches routes. */
suspend fun munimSelectedRouteReady(
    context: Context,
    store: MunimStore = MunimStore(context),
): Boolean = withContext(Dispatchers.IO) {
    val route = runCatching { store.settings.first() }.getOrDefault(MunimSettings()).providerRoute
    when (route) {
        MunimChatRoute.LOCAL ->
            LocalModelStore(context).activeModel() != null && LlamaCppLocalEngine.isRuntimeBundled(context)
        MunimChatRoute.EXTERNAL -> store.hasKey()
    }
}

/** Result of one on-device completion. Implementations must never fall back to a network provider. */
interface LocalInferenceEngine {
    val available: Boolean

    suspend fun chat(
        model: InstalledLocalModel,
        messages: List<MunimChatMessage>,
        tools: List<MunimToolDef>,
        onTextDelta: (String) -> Unit = {},
    ): MunimReply

    fun cancel()
    fun close() {}
}

/**
 * JNI bridge to the bundled arm64 llama.cpp runtime (`libezmunim_llama.so`).
 *
 * The native library is shipped in the base APK; GGUF model weights live in app-private
 * storage managed by [LocalModelStore]. When the library is missing (for example a 32-bit
 * build or an un-integrated build), [available] is false and the app shows setup guidance
 * instead of crashing or sending prompts to an external provider.
 */
class LlamaCppLocalEngine(context: Context) : LocalInferenceEngine {

    private val appContext = context.applicationContext
    private val store = LocalModelStore(appContext)
    private val lock = Any()

    override val available: Boolean get() = nativeAvailable

    override suspend fun chat(
        model: InstalledLocalModel,
        messages: List<MunimChatMessage>,
        tools: List<MunimToolDef>,
        onTextDelta: (String) -> Unit,
    ): MunimReply = withContext(Dispatchers.IO) {
        if (!nativeAvailable) {
            throw MunimException("Local inference runtime is not bundled in this build.")
        }
        if (messages.any { it.imageDataUrls.isNotEmpty() }) {
            throw MunimException("Local models are text-only. Remove images/PDFs or switch to an external provider.")
        }
        val modelsDir = store.modelsDir().canonicalFile
        val modelFile = store.modelFile(model).canonicalFile
        if (!modelFile.path.startsWith(modelsDir.path + File.separator)) {
            throw MunimException("Local model path is invalid.")
        }
        if (!modelFile.isFile) {
            throw MunimException("Local model file is missing. Download or import it again in Settings → Munim → Local AI.")
        }
        val requestJson = buildLocalChatRequest(messages, tools, maxTokens = DEFAULT_MAX_TOKENS)
        val contextSize = model.contextWindow.takeIf { it > 0 }?.coerceIn(2048, 8192) ?: DEFAULT_CONTEXT_SIZE
        val raw = synchronized(lock) {
            nativeChat(
                modelPath = modelFile.absolutePath,
                contextSize = contextSize,
                requestJson = requestJson,
            )
        }
        if (raw.isNullOrBlank()) {
            throw MunimException("Local model returned an empty response.")
        }
        val reply = parseMunimOpenAiReply(raw)
        reply.message.content.takeIf { it.isNotEmpty() }?.let(onTextDelta)
        reply
    }

    override fun cancel() {
        if (nativeAvailable) runCatching { nativeCancel() }
    }

    override fun close() {
        if (nativeAvailable) runCatching { nativeClose() }
    }

    // JNI contract (native side: app/src/main/cpp/ezmunim_llama.cpp):
    // - nativeChat(modelPath, contextSize, requestJson) returns an OpenAI-compatible JSON string
    //   (`choices[0].message.content`, optional `tool_calls`, `finish_reason`, `usage`) or null.
    // - requestJson is produced by buildLocalChatRequest: messages (including tool calls/results)
    //   plus tool definitions; the native side applies the GGUF chat template and tool grammar.
    // - nativeCancel sets a cooperative cancellation flag; nativeClose releases the active context.
    private external fun nativeChat(modelPath: String, contextSize: Int, requestJson: String): String?
    private external fun nativeCancel()
    private external fun nativeClose()

    companion object {
        const val LIBRARY_NAME = "ezmunim_llama"
        private const val DEFAULT_CONTEXT_SIZE = 4096
        private const val DEFAULT_MAX_TOKENS = 1024
        private val requestJson = Json { ignoreUnknownKeys = true }

        val nativeAvailable: Boolean by lazy {
            runCatching { System.loadLibrary(LIBRARY_NAME) }.isSuccess
        }

        /** True when the native runtime can be loaded on this device/build. */
        fun isRuntimeBundled(): Boolean = nativeAvailable

        fun isRuntimeBundled(context: Context): Boolean {
            if (nativeAvailable) return true
            val lib = File(context.applicationInfo.nativeLibraryDir, "lib$LIBRARY_NAME.so")
            return lib.isFile && runCatching { System.loadLibrary(LIBRARY_NAME) }.isSuccess
        }

        /** Pure request builder shared with native tests so the JNI contract stays explicit. */
        internal fun buildLocalChatRequest(
            messages: List<MunimChatMessage>,
            tools: List<MunimToolDef>,
            maxTokens: Int,
        ): String = buildJsonObject {
            put("maxTokens", maxTokens)
            putJsonArray("messages") {
                messages.forEach { message ->
                    add(buildJsonObject {
                        put("role", message.role)
                        put("content", message.content)
                        message.toolCallId?.let { put("tool_call_id", it) }
                        if (message.toolCalls.isNotEmpty()) {
                            putJsonArray("tool_calls") {
                                message.toolCalls.forEach { call ->
                                    add(buildJsonObject {
                                        put("id", call.id)
                                        put("type", "function")
                                        putJsonObject("function") {
                                            put("name", call.name)
                                            put("arguments", call.argumentsJson)
                                        }
                                    })
                                }
                            }
                        }
                    })
                }
            }
            if (tools.isNotEmpty()) {
                putJsonArray("tools") {
                    tools.forEach { tool ->
                        add(buildJsonObject {
                            put("type", "function")
                            putJsonObject("function") {
                                put("name", tool.name)
                                put("description", tool.description)
                                put(
                                    "parameters",
                                    runCatching { requestJson.parseToJsonElement(tool.parametersJson) }
                                        .getOrElse { buildJsonObject {} },
                                )
                            }
                        })
                    }
                }
            }
        }.toString()
    }
}

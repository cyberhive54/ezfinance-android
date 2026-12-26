package com.ezfinance.app.data.munim

import kotlinx.coroutines.CoroutineDispatcher
import com.ezfinance.app.platform.PlatformRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

data class MunimToolCall(val id: String, val name: String, val argumentsJson: String)

data class MunimChatMessage(
    val role: String,
    val content: String,
    val toolCalls: List<MunimToolCall> = emptyList(),
    val toolCallId: String? = null,
    /** Vision payload (user messages only): data URLs sent as image_url parts. */
    val imageDataUrls: List<String> = emptyList(),
)

/** Normalized token usage (OpenAI prompt/completion and Anthropic input/output spellings). */
data class MunimUsage(
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val totalTokens: Int? = null,
    /** Cached (cache-read) portion of input tokens when reported by the provider. */
    val cachedInputTokens: Int? = null,
    /** Tokens written into a provider prompt cache when reported (cache-write billing category). */
    val cacheWriteTokens: Int? = null,
) {
    fun resolvedTotal(): Int? =
        totalTokens ?: if (inputTokens != null && outputTokens != null) inputTokens + outputTokens else null

    /** Cached input tokens clamped to the reported input total, for display/accounting. */
    fun effectiveCachedInputTokens(): Int {
        val cached = cachedInputTokens ?: return 0
        val input = inputTokens
        return if (input != null && input >= 0) cached.coerceIn(0, input) else cached.coerceAtLeast(0)
    }

    fun cacheHitRatePercent(): Int? {
        val input = inputTokens?.takeIf { it > 0 } ?: return null
        cachedInputTokens ?: return null
        return ((effectiveCachedInputTokens() * 100f) / input).toInt()
    }
}

fun addUsage(acc: MunimUsage?, next: MunimUsage?): MunimUsage? {
    if (next == null) return acc
    if (acc == null) return next
    fun sum(a: Int?, b: Int?): Int? = if (a == null && b == null) null else (a ?: 0) + (b ?: 0)
    val input = sum(acc.inputTokens, next.inputTokens)
    val output = sum(acc.outputTokens, next.outputTokens)
    return MunimUsage(
        inputTokens = input,
        outputTokens = output,
        // Once both sides are known their sum is the accurate total; otherwise
        // fall back to summing provider-reported totals.
        totalTokens = if (input != null && output != null) input + output else sum(acc.totalTokens, next.totalTokens),
        cachedInputTokens = sum(acc.cachedInputTokens, next.cachedInputTokens),
        cacheWriteTokens = sum(acc.cacheWriteTokens, next.cacheWriteTokens),
    )
}

data class MunimReply(
    val message: MunimChatMessage,
    val usage: MunimUsage? = null,
    /** Provider finish reason (stop/tool_calls/length/content_filter…), when reported. */
    val finishReason: String? = null,
)

data class MunimToolDef(val name: String, val description: String, val parametersJson: String)

class MunimException(
    message: String,
    val status: Int? = null,
    /** Parsed Retry-After seconds (429s), when the provider sent a plain-seconds header. */
    val retryAfterSeconds: Int? = null,
) : Exception(message)

/** Parses a Retry-After header: plain non-negative seconds only, else null. */
fun parseRetryAfterSeconds(header: String?): Int? {
    val value = header?.trim()?.toIntOrNull() ?: return null
    return value.takeIf { it >= 0 }
}

private fun munimUsageOf(root: kotlinx.serialization.json.JsonObject): MunimUsage? {
    val usageObj = root["usage"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: return null
    fun intIn(obj: kotlinx.serialization.json.JsonObject?, vararg names: String): Int? =
        names.firstNotNullOfOrNull { name ->
            obj?.get(name)?.let { runCatching { it.jsonPrimitive.contentOrNull?.toIntOrNull() }.getOrNull() }
        }
    fun objIn(name: String): kotlinx.serialization.json.JsonObject? =
        usageObj[name]?.let { runCatching { it.jsonObject }.getOrNull() }

    val promptDetails = objIn("prompt_tokens_details")
    val inputDetails = objIn("input_tokens_details")
    val cacheRead = intIn(usageObj, "cache_read_input_tokens")
    val cacheWrite = intIn(usageObj, "cache_creation_input_tokens", "cache_creation_tokens", "prompt_cache_write_tokens")
        ?: intIn(promptDetails, "cache_creation_input_tokens", "cache_write_tokens")
        ?: intIn(inputDetails, "cache_creation_input_tokens", "cache_write_tokens")
    val cachedInput = intIn(usageObj, "prompt_cache_hit_tokens", "cached_tokens", "cache_read_input_tokens")
        ?: intIn(promptDetails, "cached_tokens", "cache_read_input_tokens", "cache_read")
        ?: intIn(inputDetails, "cached_tokens", "cache_read_input_tokens", "cache_read")
    val promptTokens = intIn(usageObj, "prompt_tokens")
    val rawInputTokens = intIn(usageObj, "input_tokens")
    // Anthropic native usage excludes cache read/write from input_tokens; add them back so
    // input/out/cached stay comparable. OpenAI-compatible prompt_tokens already include cached.
    val anthropicNative = cacheRead != null || cacheWrite != null
    val inputTokens = when {
        promptTokens != null -> promptTokens
        anthropicNative -> (rawInputTokens ?: 0) + (cachedInput ?: 0) + (cacheWrite ?: 0)
        else -> rawInputTokens
    }
    return MunimUsage(
        inputTokens = inputTokens,
        outputTokens = intIn(usageObj, "completion_tokens", "output_tokens"),
        totalTokens = intIn(usageObj, "total_tokens"),
        cachedInputTokens = cachedInput,
        cacheWriteTokens = cacheWrite,
    ).takeIf {
        it.inputTokens != null || it.outputTokens != null || it.totalTokens != null ||
            it.cachedInputTokens != null || it.cacheWriteTokens != null
    }
}

/** Parses the OpenAI-compatible non-streaming response shape (also emitted by the local engine). */
fun parseMunimOpenAiReply(responseText: String): MunimReply {
    val json = Json { ignoreUnknownKeys = true }
    val root = runCatching { json.parseToJsonElement(responseText).jsonObject }
        .getOrElse { throw MunimException("Provider returned unreadable JSON") }
    // Local engine errors and provider-style error bodies surface their message.
    root["error"]?.let { errorElement ->
        val detail = runCatching {
            errorElement.jsonObject["message"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        throw MunimException(detail ?: "Provider returned an error")
    }
    val choices = root["choices"]?.jsonArray
        ?: throw MunimException("Provider response had no choices")
    val message = choices.firstOrNull()?.jsonObject?.get("message")?.jsonObject
        ?: throw MunimException("Provider response had no message")
    val content = message["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val toolCalls = message["tool_calls"]?.let { element ->
        runCatching {
            (element as JsonArray).mapNotNull { item ->
                val obj = item.jsonObject
                val fn = obj["function"]?.jsonObject ?: return@mapNotNull null
                MunimToolCall(
                    id = obj["id"]?.jsonPrimitive?.contentOrNull ?: fn["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    name = fn["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    argumentsJson = fn["arguments"]?.jsonPrimitive?.contentOrNull ?: "{}",
                ).takeIf { it.name.isNotBlank() }
            }
        }.getOrDefault(emptyList())
    }.orEmpty()
    val finishReason = choices.firstOrNull()?.jsonObject
        ?.get("finish_reason")?.jsonPrimitive?.contentOrNull
    return MunimReply(
        message = MunimChatMessage(role = "assistant", content = content, toolCalls = toolCalls),
        usage = munimUsageOf(root),
        finishReason = finishReason,
    )
}

/**
 * Pure SSE delta assembler (Phase 2): joins content deltas, fragmented
 * tool_calls (by index, arguments concatenated), finish_reason and usage
 * chunks into one [MunimReply]. Reasoning-only deltas are ignored.
 * [accept] returns false on the `[DONE]` sentinel.
 */
class MunimStreamAssembler {
    private val text = StringBuilder()
    private val toolCalls = sortedMapOf<Int, Triple<String?, String?, StringBuilder>>()
    private var finishReasonValue: String? = null
    private var usageValue: MunimUsage? = null
    private var done = false

    /** Text added by the most recent [accept] call (for live bubble updates). */
    var lastDeltaText: String? = null
        private set

    fun accept(payload: String): Boolean {
        lastDeltaText = null
        if (done) return false
        if (payload.trim() == "[DONE]") {
            done = true
            return false
        }
        val root = runCatching { Json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return true
        munimUsageOf(root)?.let { usageValue = it }
        val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: return true
        choice["finish_reason"]?.jsonPrimitive?.contentOrNull?.let { finishReasonValue = it }
        val delta = choice["delta"]?.jsonObject ?: return true
        delta["content"]?.jsonPrimitive?.contentOrNull?.let { chunk ->
            text.append(chunk)
            lastDeltaText = chunk
        }
        delta["tool_calls"]?.jsonArray?.forEach { element ->
            val obj = runCatching { element.jsonObject }.getOrNull() ?: return@forEach
            val index = obj["index"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                ?: toolCalls.size
            val existing = toolCalls[index]
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: existing?.first
            val fn = obj["function"]?.jsonObject
            val name = fn?.get("name")?.jsonPrimitive?.contentOrNull ?: existing?.second
            val args = existing?.third ?: StringBuilder()
            fn?.get("arguments")?.jsonPrimitive?.contentOrNull?.let { args.append(it) }
            toolCalls[index] = Triple(id, name, args)
        }
        return true
    }

    fun toReply(): MunimReply = MunimReply(
        message = MunimChatMessage(
            role = "assistant",
            content = text.toString(),
            toolCalls = toolCalls.values.mapNotNull { (id, name, args) ->
                val toolName = name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                MunimToolCall(
                    id = id?.takeIf { it.isNotBlank() } ?: toolName,
                    name = toolName,
                    argumentsJson = args.toString().ifBlank { "{}" },
                )
            },
        ),
        usage = usageValue,
        finishReason = finishReasonValue,
    )
}

/**
 * EZfinance Open build: online AI provider transport is stripped. Pure endpoint
 * validation stays for shared tests; chat calls fail with a clear message and
 * users can import a local GGUF model instead.
 */
class MunimClient(private val io: CoroutineDispatcher = Dispatchers.IO) {

    companion object {
        /** Hard cap on any provider response body (chars read as UTF-8 text). */
        const val MAX_RESPONSE_CHARS = 2_000_000
    }

    private val json = Json { ignoreUnknownKeys = true }
    fun cancel() {
        PlatformRuntime.backendOrNull()?.munimRemote?.cancel()
    }

    fun endpoint(baseUrl: String, path: String): String {
        val base = baseUrl.trim().trimEnd('/')
        require(base.startsWith("https://") || base.startsWith("http://localhost") || base.startsWith("http://127.0.0.1")) {
            "Munim endpoint must use HTTPS"
        }
        val suffix = if (base.endsWith("/chat/completions") && path == "chat/completions") "" else "/$path"
        return if (suffix.isEmpty()) base else base + suffix
    }

    suspend fun chat(
        profile: MunimProfile,
        apiKey: String,
        messages: List<MunimChatMessage>,
        tools: List<MunimToolDef>,
        stream: Boolean = true,
        onTextDelta: (String) -> Unit = {},
    ): MunimReply {
        val remote = PlatformRuntime.backendOrNull()?.munimRemote
            ?: throw MunimException(
                "Online AI providers are not available in EZfinance Open. Import a local model to chat offline.",
            )
        return remote.chat(profile, apiKey, messages, tools, stream, onTextDelta)
    }

    /** Tiny non-streaming chat ping: true when the endpoint answers at all. */
    suspend fun probeChat(profile: MunimProfile, apiKey: String, messages: List<MunimChatMessage>, tools: List<MunimToolDef>): Boolean =
        runCatching { chat(profile, apiKey, messages, tools, stream = false) }.isSuccess

    /** Capability probe (Phase 2): does this model accept tool definitions? */
    suspend fun probeTools(profile: MunimProfile, apiKey: String): Boolean = probeChat(
        profile, apiKey,
        listOf(MunimChatMessage("user", "Reply with OK.")),
        listOf(MunimToolDef("ping", "Reply pong.", """{"type":"object","properties":{},"required":[],"additionalProperties":false}""")),
    )

    /** Capability probe (Phase 2): does this model accept image content? */
    suspend fun probeVision(profile: MunimProfile, apiKey: String): Boolean = probeChat(
        profile, apiKey,
        listOf(
            MunimChatMessage(
                "user", "Describe this image in one word.",
                imageDataUrls = listOf("data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8Xw8AAwMCAO+ip1sAAAAASUVORK5CYII="),
            ),
        ),
        emptyList(),
    )

    /** Remote model catalog is fetched only when the paid platform is installed. */
    suspend fun fetchOpenRouterModels(): List<String> =
        PlatformRuntime.backendOrNull()?.munimRemote?.fetchOpenRouterModels() ?: emptyList()

    suspend fun testConnection(profile: MunimProfile, apiKey: String): Result<String> =
        PlatformRuntime.backendOrNull()?.munimRemote?.testConnection(profile, apiKey) ?: Result.failure(
            IllegalStateException("Online AI providers are not available in EZfinance Open. Import a local model to chat offline."),
        )
}

package com.ezfinance.app.data.munim

/** Default per-request input budget (system prompt + tools + conversation history). */
const val DEFAULT_MAX_INPUT_TOKENS = 24_000
const val MIN_MAX_INPUT_TOKENS = 4_000
const val MAX_MAX_INPUT_TOKENS = 128_000

/** Conservative fixed estimates used only for request budgeting, never billing. */
const val MUNIM_IMAGE_TOKEN_ESTIMATE = 1_024
const val MUNIM_MESSAGE_OVERHEAD_TOKENS = 4
const val MUNIM_TOOL_OVERHEAD_TOKENS = 16

/** Local llama.cpp context defaults (Phase A). */
const val LOCAL_DEFAULT_CONTEXT_WINDOW = 4_096
const val LOCAL_CONTEXT_OUTPUT_RESERVE = 1_024

fun clampMunimMaxInputTokens(value: Int): Int =
    value.coerceIn(MIN_MAX_INPUT_TOKENS, MAX_MAX_INPUT_TOKENS)

private fun safeTokenEstimate(text: String): Int =
    if (text.isEmpty()) 0 else estimateTextTokens(text)

fun estimateMunimMessageTokens(message: MunimChatMessage): Int {
    val toolTokens = message.toolCalls.sumOf { call ->
        safeTokenEstimate(call.id) + safeTokenEstimate(call.name) + safeTokenEstimate(call.argumentsJson) + 2
    }
    val imageTokens = message.imageDataUrls.size * MUNIM_IMAGE_TOKEN_ESTIMATE
    val toolCallIdTokens = message.toolCallId?.let { safeTokenEstimate(it) } ?: 0
    return MUNIM_MESSAGE_OVERHEAD_TOKENS +
        safeTokenEstimate(message.content) +
        toolCallIdTokens +
        toolTokens +
        imageTokens
}

fun estimateMunimToolDefsTokens(tools: List<MunimToolDef>): Int =
    tools.sumOf { tool ->
        MUNIM_TOOL_OVERHEAD_TOKENS +
            safeTokenEstimate(tool.name) +
            safeTokenEstimate(tool.description) +
            safeTokenEstimate(tool.parametersJson)
    }

private fun estimateMunimMessagesTokens(messages: List<MunimChatMessage>): Int =
    messages.sumOf(::estimateMunimMessageTokens)

private fun countUserTurns(messages: List<MunimChatMessage>): Int =
    messages.count { it.role == "user" }

data class PreparedMunimContext(
    val messages: List<MunimChatMessage>,
    /** Estimated input tokens including tool definitions. */
    val estimatedInputTokens: Int,
    val toolSchemaTokens: Int,
    /** Older whole turns omitted from this request to fit the budget. */
    val droppedTurns: Int,
    /** True when the current turn alone still exceeds the configured budget. */
    val budgetExceeded: Boolean,
)

/**
 * Cache-friendly, token-aware request context.
 *
 * - System prefix is always preserved byte-identical.
 * - Older user-started turns are dropped atomically (never splitting a tool-call/result pair),
 *   which keeps the retained prefix stable for providers with automatic prompt caching.
 * - The newest turn is never split; if it alone exceeds the budget it is sent as-is and
 *   flagged with [PreparedMunimContext.budgetExceeded].
 * - Tool schemas count against the same input budget as messages.
 */
fun prepareMunimContext(
    messages: List<MunimChatMessage>,
    tools: List<MunimToolDef>,
    maxInputTokens: Int = DEFAULT_MAX_INPUT_TOKENS,
    maxHistoryChars: Int = MAX_REQUEST_HISTORY_CHARS,
): PreparedMunimContext {
    val budget = clampMunimMaxInputTokens(maxInputTokens)
    val toolTokens = estimateMunimToolDefsTokens(tools)
    // Honor the token budget even above the legacy 240k-char request cap.
    val charCap = maxOf(maxHistoryChars, budget * 4)
    val charTrimmed = trimHistoryForRequest(messages, maxChars = charCap)
    var dropped = (countUserTurns(messages) - countUserTurns(charTrimmed)).coerceAtLeast(0)
    var result = charTrimmed
    // Leave at least a small usable message budget even when tool schemas are large.
    val messageBudget = (budget - toolTokens).coerceAtLeast(256)
    while (estimateMunimMessagesTokens(result) > messageBudget) {
        val firstUser = result.indexOfFirst { it.role == "user" }
        if (firstUser < 0) break
        val nextUser = result.indices.firstOrNull { it > firstUser && result[it].role == "user" } ?: break
        result = result.subList(0, firstUser) + result.subList(nextUser, result.size)
        dropped++
    }
    val estimated = toolTokens + estimateMunimMessagesTokens(result)
    return PreparedMunimContext(
        messages = result,
        estimatedInputTokens = estimated,
        toolSchemaTokens = toolTokens,
        droppedTurns = dropped,
        budgetExceeded = estimated > budget,
    )
}

/** Effective request input budget for a local model: never exceed its llama.cpp context window. */
fun localModelInputBudget(model: InstalledLocalModel, configuredMaxInputTokens: Int): Int =
    localModelContextInputBudget(model.contextWindow, configuredMaxInputTokens)

fun localModelInputBudget(spec: LocalModelSpec, configuredMaxInputTokens: Int): Int =
    localModelContextInputBudget(spec.contextWindow, configuredMaxInputTokens)

fun localModelContextInputBudget(contextWindow: Int, configuredMaxInputTokens: Int): Int {
    val context = contextWindow.takeIf { it > 0 }?.coerceIn(2048, 8192) ?: LOCAL_DEFAULT_CONTEXT_WINDOW
    val maxInput = (context - LOCAL_CONTEXT_OUTPUT_RESERVE).coerceAtLeast(512)
    return minOf(clampMunimMaxInputTokens(configuredMaxInputTokens), maxInput)
}

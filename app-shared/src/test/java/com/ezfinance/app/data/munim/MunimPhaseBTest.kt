package com.ezfinance.app.data.munim

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MunimPhaseBTest {

    @Test
    fun `openai prompt cache usage is parsed and clamped for display`() {
        val reply = parseMunimOpenAiReply(
            """{"choices":[{"message":{"content":"ok"},"finish_reason":"stop"}],"usage":{"prompt_tokens":100,"completion_tokens":20,"total_tokens":120,"prompt_tokens_details":{"cached_tokens":80}}}""",
        )
        val usage = reply.usage
        assertNotNull(usage)
        assertEquals(100, usage!!.inputTokens)
        assertEquals(20, usage.outputTokens)
        assertEquals(120, usage.resolvedTotal())
        assertEquals(80, usage.cachedInputTokens)
        assertEquals(80, usage.effectiveCachedInputTokens())
        assertEquals(80, usage.cacheHitRatePercent())
        assertNull(usage.cacheWriteTokens)
    }

    @Test
    fun `stream assembler parses cached tokens from final usage chunk`() {
        val assembler = MunimStreamAssembler()
        assembler.accept("""{"choices":[{"delta":{"content":"hi"},"finish_reason":null}]}""")
        assembler.accept(
            """{"choices":[{"delta":{},"finish_reason":"stop"}],"usage":{"prompt_tokens":200,"completion_tokens":10,"prompt_tokens_details":{"cached_tokens":150}}}""",
        )
        val reply = assembler.toReply()
        assertEquals(210, reply.usage?.resolvedTotal())
        assertEquals(150, reply.usage?.cachedInputTokens)
    }

    @Test
    fun `deepseek and anthropic native cache usage shapes normalize`() {
        val deepseek = parseMunimOpenAiReply(
            """{"choices":[{"message":{"content":""},"finish_reason":"stop"}],"usage":{"prompt_tokens":100,"completion_tokens":10,"total_tokens":110,"prompt_cache_hit_tokens":40,"prompt_cache_miss_tokens":60}}""",
        ).usage
        assertEquals(100, deepseek?.inputTokens)
        assertEquals(40, deepseek?.cachedInputTokens)
        assertNull(deepseek?.cacheWriteTokens)

        val anthropic = parseMunimOpenAiReply(
            """{"choices":[{"message":{"content":""},"finish_reason":"stop"}],"usage":{"input_tokens":10,"output_tokens":5,"cache_read_input_tokens":100,"cache_creation_input_tokens":20}}""",
        ).usage
        assertEquals(130, anthropic?.inputTokens)
        assertEquals(5, anthropic?.outputTokens)
        assertEquals(100, anthropic?.cachedInputTokens)
        assertEquals(20, anthropic?.cacheWriteTokens)
        assertEquals(135, anthropic?.resolvedTotal())
    }

    @Test
    fun `usage summation carries cached and cache write tokens`() {
        val first = MunimUsage(
            inputTokens = 100, outputTokens = 10, totalTokens = 110,
            cachedInputTokens = 60, cacheWriteTokens = 5,
        )
        val second = MunimUsage(inputTokens = 50, outputTokens = 5, totalTokens = 55, cachedInputTokens = 10)
        val sum = addUsage(first, second)
        assertEquals(150, sum?.inputTokens)
        assertEquals(15, sum?.outputTokens)
        assertEquals(165, sum?.resolvedTotal())
        assertEquals(70, sum?.cachedInputTokens)
        assertEquals(5, sum?.cacheWriteTokens)
        // Missing cached data stays null rather than inventing zero.
        val plain = addUsage(MunimUsage(10, 2, 12), MunimUsage(5, 1, 6))
        assertNull(plain?.cachedInputTokens)
        assertNull(plain?.cacheWriteTokens)
    }

    @Test
    fun `context preparation drops oldest complete turns to fit token budget`() {
        val messages = listOf(
            MunimChatMessage("system", "rules"),
            MunimChatMessage("user", "a".repeat(9_000)),
            MunimChatMessage("assistant", "b".repeat(9_000)),
            MunimChatMessage("user", "latest"),
            MunimChatMessage("assistant", "ok"),
        )
        val prepared = prepareMunimContext(messages, tools = emptyList(), maxInputTokens = 4_000)
        assertEquals(1, prepared.droppedTurns)
        assertEquals("system", prepared.messages.first().role)
        assertEquals(listOf("latest", "ok"), prepared.messages.drop(1).map { it.content })
        assertFalse(prepared.budgetExceeded)
        assertTrue(prepared.estimatedInputTokens <= 4_000)
    }

    @Test
    fun `context preparation never splits tool pairs and never drops the current turn`() {
        val messages = listOf(
            MunimChatMessage("system", "rules"),
            MunimChatMessage("user", "u".repeat(9_000)),
            MunimChatMessage(
                "assistant", "",
                toolCalls = listOf(MunimToolCall("c1", "account_balances", "{}")),
            ),
            MunimChatMessage("tool", "t".repeat(9_000), toolCallId = "c1"),
            MunimChatMessage("user", "now"),
            MunimChatMessage("assistant", "done"),
        )
        val prepared = prepareMunimContext(messages, tools = emptyList(), maxInputTokens = 4_000)
        assertEquals(1, prepared.droppedTurns)
        assertEquals(listOf("system", "user", "assistant"), prepared.messages.map { it.role })
        assertEquals("now", prepared.messages[1].content)
        assertTrue(prepared.messages.none { it.role == "tool" })

        val hugeSingleTurn = listOf(
            MunimChatMessage("system", "rules"),
            MunimChatMessage("user", "x".repeat(20_000)),
        )
        val over = prepareMunimContext(hugeSingleTurn, tools = emptyList(), maxInputTokens = 4_000)
        assertEquals(0, over.droppedTurns)
        assertTrue(over.budgetExceeded)
        assertEquals(2, over.messages.size)
    }

    @Test
    fun `tool schemas and images count against estimated input budget`() {
        val tools = listOf(MunimToolDef("tool_a", "does a thing", """{"type":"object","properties":{"x":{"type":"string"}}}"""))
        assertTrue(estimateMunimToolDefsTokens(tools) > 0)

        val imageMessage = MunimChatMessage("user", "look", imageDataUrls = listOf("data:image/jpeg;base64,AAAA"))
        val textOnly = MunimChatMessage("user", "look")
        assertTrue(
            estimateMunimMessageTokens(imageMessage) >=
                estimateMunimMessageTokens(textOnly) + MUNIM_IMAGE_TOKEN_ESTIMATE,
        )

        val prepared = prepareMunimContext(
            messages = listOf(MunimChatMessage("system", "rules"), MunimChatMessage("user", "hello")),
            tools = tools,
            maxInputTokens = 4_000,
        )
        assertEquals(estimateMunimToolDefsTokens(tools), prepared.toolSchemaTokens)
        assertEquals(
            prepared.toolSchemaTokens + prepared.messages.sumOf(::estimateMunimMessageTokens),
            prepared.estimatedInputTokens,
        )
    }

    @Test
    fun `token limits clamp and local context budget respects model window`() {
        assertEquals(4_000, clampMunimMaxInputTokens(100))
        assertEquals(128_000, clampMunimMaxInputTokens(999_999))
        assertEquals(24_000, clampMunimMaxInputTokens(24_000))

        val qwen = LocalModelCatalog.models.first { it.tier == LocalModelTier.BASIC }
        val qwenInstalled = InstalledLocalModel(
            id = qwen.id,
            displayName = qwen.displayName,
            tierKey = qwen.tier.name,
            fileName = qwen.fileName,
            sizeBytes = qwen.sizeBytes,
            sha256 = qwen.sha256,
            installedAtMs = 1L,
            source = LocalModelStore.SOURCE_CATALOG,
            licenseLabel = qwen.licenseLabel,
            contextWindow = qwen.contextWindow,
        )
        assertEquals(8192 - 1024, localModelInputBudget(qwenInstalled, 24_000))
        assertEquals(4_000, localModelInputBudget(qwenInstalled, 4_000))

        val custom = InstalledLocalModel(
            id = "custom_abc",
            displayName = "Custom",
            tierKey = "custom",
            fileName = "custom_abc.gguf",
            sizeBytes = 100,
            sha256 = "0".repeat(64),
            installedAtMs = 1L,
            source = LocalModelStore.SOURCE_IMPORTED,
            licenseLabel = "User-supplied file",
            contextWindow = 0,
        )
        assertEquals(4096 - 1024, localModelInputBudget(custom, 24_000))
    }

    @Test
    fun `cached usage fields round trip in stored lines and sessions`() {
        val session = StoredMunimSession(
            id = "s1",
            sessionTokens = 500,
            sessionCachedTokens = 320,
            lines = listOf(
                StoredUiLine(
                    kind = "assistant",
                    text = "hello",
                    cachedInputTokens = 300,
                    cacheWriteTokens = 12,
                ),
            ),
        )
        val encoded = Json.encodeToString(StoredMunimSession.serializer(), session)
        val decoded = Json.decodeFromString(StoredMunimSession.serializer(), encoded)
        assertEquals(session, decoded)
        assertEquals(320, decoded.sessionCachedTokens)
        assertEquals(300, decoded.lines.single().cachedInputTokens)
        assertEquals(12, decoded.lines.single().cacheWriteTokens)
    }
}

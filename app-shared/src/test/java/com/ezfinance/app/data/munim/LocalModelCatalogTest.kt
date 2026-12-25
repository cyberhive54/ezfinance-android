package com.ezfinance.app.data.munim

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalModelCatalogTest {

    private val gib = 1024L * 1024L * 1024L

    @Test
    fun `bundled catalog passes integrity checks`() {
        assertEquals(emptyList<String>(), LocalModelCatalog.validateCatalog())
        assertTrue(LocalModelCatalog.models.size in 2..4)
    }

    @Test
    fun `tier classification maps 6-7gb to basic and 8-11gb to recommended`() {
        assertEquals(LocalDeviceTier.UNSUPPORTED, classifyLocalDeviceTier(false, 8 * gib))
        assertEquals(LocalDeviceTier.UNSUPPORTED, classifyLocalDeviceTier(true, 4 * gib))
        assertEquals(LocalDeviceTier.BASIC, classifyLocalDeviceTier(true, 5 * gib + 512L * 1024 * 1024))
        assertEquals(LocalDeviceTier.RECOMMENDED, classifyLocalDeviceTier(true, 7 * gib + 512L * 1024 * 1024))
    }

    @Test
    fun `basic device only offers basic model and recommended offers both`() {
        val basicOptions = LocalModelCatalog.selectableFor(LocalDeviceTier.BASIC)
        assertTrue(basicOptions.isNotEmpty())
        assertTrue(basicOptions.all { it.tier == LocalModelTier.BASIC })

        val recommendedOptions = LocalModelCatalog.selectableFor(LocalDeviceTier.RECOMMENDED)
        assertTrue(recommendedOptions.any { it.tier == LocalModelTier.BASIC })
        assertTrue(recommendedOptions.any { it.tier == LocalModelTier.RECOMMENDED })
        assertTrue(LocalModelCatalog.selectableFor(LocalDeviceTier.UNSUPPORTED).isEmpty())
    }

    @Test
    fun `fit enforces tier and storage headroom`() {
        val basicProfile = LocalDeviceProfile(
            tier = LocalDeviceTier.BASIC,
            abiSupported = true,
            totalRamBytes = 6 * gib,
            freeStorageBytes = 64 * gib,
            reason = "basic",
        )
        val recommendedSpec = LocalModelCatalog.models.first { it.tier == LocalModelTier.RECOMMENDED }
        assertFalse(localModelFit(basicProfile, recommendedSpec).allowed)

        val recommendedProfile = basicProfile.copy(tier = LocalDeviceTier.RECOMMENDED, totalRamBytes = 8 * gib)
        val required = LocalModelCatalog.requiredStorageBytes(recommendedSpec)
        assertTrue(localModelFit(recommendedProfile, recommendedSpec, required).allowed)
        assertFalse(localModelFit(recommendedProfile, recommendedSpec, required - 1).allowed)
    }

    @Test
    fun `gguf header accepts versions 1 through 3 and rejects bad input`() {
        assertNull(ggufHeaderProblem(byteArrayOf(0x47, 0x47, 0x55, 0x46, 1, 0, 0, 0)))
        assertNull(ggufHeaderProblem(byteArrayOf(0x47, 0x47, 0x55, 0x46, 3, 0, 0, 0)))
        assertNotNull(ggufHeaderProblem(byteArrayOf(0x47, 0x47, 0x55, 0x46, 4, 0, 0, 0)))
        assertNotNull(ggufHeaderProblem(byteArrayOf(1, 2, 3, 4, 3, 0, 0, 0)))
        assertNotNull(ggufHeaderProblem(byteArrayOf(0x47, 0x47)))
    }

    @Test
    fun `route key parsing defaults to external`() {
        assertEquals(MunimChatRoute.LOCAL, MunimChatRoute.fromKey("LOCAL"))
        assertEquals(MunimChatRoute.EXTERNAL, MunimChatRoute.fromKey("external"))
        assertEquals(MunimChatRoute.EXTERNAL, MunimChatRoute.fromKey(null))
        assertEquals(MunimChatRoute.EXTERNAL, MunimChatRoute.fromKey("unexpected"))
    }

    @Test
    fun `openai response parser extracts tool calls and usage`() {
        val reply = parseMunimOpenAiReply(
            """{"choices":[{"message":{"content":"","tool_calls":[{"id":"c1","type":"function","function":{"name":"add_transaction","arguments":"{\"amount\":5}"}}]},"finish_reason":"tool_calls"}],"usage":{"prompt_tokens":10,"completion_tokens":4}}""",
        )
        assertEquals("add_transaction", reply.message.toolCalls.single().name)
        assertEquals("c1", reply.message.toolCalls.single().id)
        assertEquals("tool_calls", reply.finishReason)
        assertEquals(14, reply.usage?.resolvedTotal())
    }

    @Test
    fun `local chat request includes messages tools and tool calls`() {
        val request = Json.parseToJsonElement(
            LlamaCppLocalEngine.buildLocalChatRequest(
                messages = listOf(
                    MunimChatMessage("system", "rules"),
                    MunimChatMessage(
                        "assistant",
                        "",
                        toolCalls = listOf(MunimToolCall("c1", "tool_a", "{}")),
                    ),
                    MunimChatMessage("tool", "ok", toolCallId = "c1"),
                ),
                tools = listOf(MunimToolDef("tool_a", "desc", "{}")),
                maxTokens = 256,
            ),
        ).jsonObject
        assertEquals(256, request["maxTokens"]?.jsonPrimitive?.content?.toInt())
        assertEquals(3, request["messages"]?.jsonArray?.size)
        val tool = request["tools"]!!.jsonArray.first().jsonObject
        assertEquals("function", tool["type"]!!.jsonPrimitive.content)
        assertEquals("tool_a", tool["function"]!!.jsonObject["name"]!!.jsonPrimitive.content)
        val assistantCall = request["messages"]!!.jsonArray[1].jsonObject["tool_calls"]!!.jsonArray.first().jsonObject
        assertEquals("c1", assistantCall["id"]!!.jsonPrimitive.content)
        assertEquals("tool_a", assistantCall["function"]!!.jsonObject["name"]!!.jsonPrimitive.content)
        assertEquals(
            "c1",
            request["messages"]!!.jsonArray[2].jsonObject["tool_call_id"]?.jsonPrimitive?.content,
        )
    }
}

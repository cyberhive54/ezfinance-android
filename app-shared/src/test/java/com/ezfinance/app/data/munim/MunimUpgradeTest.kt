package com.ezfinance.app.data.munim

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MunimUpgradeTest {

    @Test
    fun `endpoint origin ignores path and normalizes scheme host and port`() {
        assertEquals("https://api.openai.com", munimEndpointOrigin("https://API.OpenAI.com/v1/"))
        assertEquals("http://127.0.0.1:11434", munimEndpointOrigin("http://127.0.0.1:11434/v1"))
    }

    @Test
    fun `consent key binds preset origin and model`() {
        val base = MunimProfile(id = "p1", presetId = "OPENAI", baseUrl = "https://api.openai.com/v1", model = "gpt-a")
        val same = base.copy(id = "p2", baseUrl = "https://api.openai.com/v1/chat")
        assertEquals(munimConsentKey(base), munimConsentKey(same))

        assertNotEquals(munimConsentKey(base), munimConsentKey(base.copy(baseUrl = "https://proxy.example/v1")))
        assertNotEquals(munimConsentKey(base), munimConsentKey(base.copy(model = "gpt-b")))
        assertNotEquals(munimConsentKey(base), munimConsentKey(base.copy(presetId = "ANTHROPIC")))
    }

    @Test
    fun `workspace round trips sessions pending and provenance`() {
        val workspace = StoredMunimWorkspace(
            activeSessionId = "s1",
            sessions = listOf(
                StoredMunimSession(
                    id = "s1",
                    title = "Budget check",
                    createdAt = 100L,
                    updatedAt = 200L,
                    messages = listOf(StoredChatMessage(role = "user", content = "How much did I spend?")),
                    lines = listOf(
                        StoredUiLine(kind = "user", text = "How much did I spend?", ts = 100L),
                        StoredUiLine(
                            kind = "assistant",
                            text = "You spent...",
                            ts = 200L,
                            model = "gpt-a",
                            provenance = "External · OpenAI · gpt-a",
                        ),
                    ),
                    pending = StoredPending("c1", "add_transaction", "{}"),
                    sessionTokens = 42,
                ),
                StoredMunimSession(id = "s2", title = "Goals", updatedAt = 150L),
            ),
        )
        val encoded = Json.encodeToString(StoredMunimWorkspace.serializer(), workspace)
        val decoded = Json.decodeFromString(StoredMunimWorkspace.serializer(), encoded)
        assertEquals(workspace, decoded)
        assertEquals("s1", decoded.effectiveActive()?.id)
        assertEquals("External · OpenAI · gpt-a", decoded.sessions.first().lines.last().provenance)
        assertEquals(listOf("c1"), decoded.sessions.first().effectivePending().map { it.id })
    }
}

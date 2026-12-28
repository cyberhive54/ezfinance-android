package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.ProfileRow
import com.ezfinance.app.data.model.ProfileUpdate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileRepositoryTest {

    private class FakeProfileSource(var profile: ProfileRow) : ProfileDataSource {
        var lastUpdate: ProfileUpdate? = null
        override suspend fun fetchProfile(userId: String): ProfileRow = profile
        override suspend fun updateProfile(userId: String, update: ProfileUpdate): ProfileRow {
            lastUpdate = update
            profile = profile.copy(
                fullName = update.fullName,
                timezone = update.timezone,
                locale = update.locale,
                avatarUrl = update.avatarUrl,
            )
            return profile
        }
    }

    private fun repository(source: FakeProfileSource) =
        ProfileRepository(
            source = source,
            userIdProvider = { "user-1" },
            nowProvider = { "2026-12-11T00:00:00Z" },
        )

    @Test
    fun `name validation matches the web messages`() {
        assertEquals("Name is required.", validateProfileName("  "))
        assertEquals("Use 60 characters or fewer.", validateProfileName("x".repeat(61)))
        assertNull(validateProfileName("Aarav Rathore"))
    }

    @Test
    fun `saveName preserves timezone locale and avatar`() = runBlocking {
        val source = FakeProfileSource(
            ProfileRow(id = "user-1", fullName = "Old", avatarUrl = "https://img", timezone = "Asia/Kolkata", locale = "en-IN"),
        )
        val saved = repository(source).saveName("  Aarav Rathore  ").getOrThrow()
        assertEquals("Aarav Rathore", saved.fullName)
        assertEquals("Asia/Kolkata", saved.timezone)
        assertEquals("en-IN", saved.locale)
        assertEquals("https://img", saved.avatarUrl)
        assertEquals("2026-12-11T00:00:00Z", source.lastUpdate?.updatedAt)
    }

    @Test
    fun `blank name fails without touching the source`() = runBlocking {
        val source = FakeProfileSource(ProfileRow(id = "user-1", fullName = "Old"))
        val result = repository(source).saveName("")
        assertTrue(result.isFailure)
        assertNull(source.lastUpdate)
    }

    @Test
    fun `saveName preserves the legacy remote avatar without any upload path`() = runBlocking {
        val source = FakeProfileSource(ProfileRow(id = "user-1", fullName = "Aarav", avatarUrl = "https://img"))
        val saved = repository(source).saveName("Aarav").getOrThrow()
        assertEquals("https://img", saved.avatarUrl)
    }
}

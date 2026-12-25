package com.ezfinance.app.data.repository

import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.ProfileRow
import com.ezfinance.app.data.model.ProfileUpdate
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

fun validateProfileName(name: String): String? = when {
    name.isBlank() -> "Name is required."
    name.trim().length > 60 -> "Use 60 characters or fewer."
    else -> null
}

/** Seam for JVM tests; the OSS datasource is local-only. */
interface ProfileDataSource {
    suspend fun fetchProfile(userId: String): ProfileRow
    suspend fun updateProfile(userId: String, update: ProfileUpdate): ProfileRow
}

/** Offline profile store (in-memory; theme/settings persistence lives in ThemeStore/DataStore). */
class LocalProfileDataSource : ProfileDataSource {
    private val cache = ConcurrentHashMap<String, ProfileRow>()

    override suspend fun fetchProfile(userId: String): ProfileRow =
        cache[userId] ?: ProfileRow(id = userId).also { cache[userId] = it }

    override suspend fun updateProfile(userId: String, update: ProfileUpdate): ProfileRow {
        val current = fetchProfile(userId)
        val next = ProfileRow(
            id = userId,
            fullName = update.fullName,
            avatarUrl = update.avatarUrl,
            defaultCurrency = current.defaultCurrency,
            locale = update.locale,
            timezone = update.timezone,
            updatedAt = update.updatedAt,
        )
        cache[userId] = next
        return next
    }
}

class ProfileRepository(
    private val source: ProfileDataSource = LocalProfileDataSource(),
    /** Remote photo upload is a paid/online feature; null in EZfinance Open. */
    private val photoUploader: (suspend (bytes: ByteArray, mime: String) -> Result<String>)? = null,
    private val userIdProvider: () -> String = {
        if (OfflineRuntime.isInitialized) OfflineRuntime.activeUserId() else "local"
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
) {
    suspend fun load(): Result<ProfileRow> = runCatching {
        val userId = userIdProvider()
        source.fetchProfile(userId)
    }

    /** Name only; timezone/locale/avatar are preserved from the stored row. */
    suspend fun saveName(name: String): Result<ProfileRow> = runCatching {
        validateProfileName(name)?.let { error(it) }
        val userId = userIdProvider()
        val current = source.fetchProfile(userId)
        source.updateProfile(
            userId,
            ProfileUpdate(
                fullName = name.trim(),
                timezone = current.timezone,
                locale = current.locale,
                avatarUrl = current.avatarUrl,
                updatedAt = nowProvider(),
            ),
        )
    }

    /** Clears the avatar, keeping name/timezone/locale from the stored row. */
    suspend fun removePhoto(): Result<ProfileRow> = runCatching {
        val userId = userIdProvider()
        val current = source.fetchProfile(userId)
        source.updateProfile(
            userId,
            ProfileUpdate(
                fullName = current.fullName,
                timezone = current.timezone,
                locale = current.locale,
                avatarUrl = null,
                updatedAt = nowProvider(),
            ),
        )
    }

    suspend fun uploadPhoto(bytes: ByteArray, mime: String): Result<ProfileRow> = runCatching {
        val uploader = photoUploader
            ?: error("Online photo upload is not available in EZfinance Open.")
        val url = uploader(bytes, mime).getOrThrow()
        val userId = userIdProvider()
        val current = source.fetchProfile(userId)
        source.updateProfile(
            userId,
            ProfileUpdate(
                fullName = current.fullName,
                timezone = current.timezone,
                locale = current.locale,
                avatarUrl = url,
                updatedAt = nowProvider(),
            ),
        )
    }
}

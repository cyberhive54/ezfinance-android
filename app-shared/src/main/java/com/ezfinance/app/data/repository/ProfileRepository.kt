package com.ezfinance.app.data.repository

import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.data.model.ProfileRow
import com.ezfinance.app.data.model.ProfileUpdate
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

fun validateProfileName(name: String): String? = when {
    name.isBlank() -> "Name is required."
    name.trim().length > 60 -> "Use 60 characters or fewer."
    else -> null
}

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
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
    private val source: ProfileDataSource =
        PlatformRuntime.backendOrNull()?.cloud?.profileDataSource() ?: LocalProfileDataSource(),
    /** Server-signed Cloudinary upload (module "profile"); null = not configured. */
    private val photoUploader: (suspend (bytes: ByteArray, mime: String) -> Result<String>)? = null,
    private val userIdProvider: () -> String = {
        if (OfflineRuntime.isInitialized) OfflineRuntime.activeUserId()
        else error("Sign in to edit your profile")
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
) {
    private val offlineLocalMode: Boolean
        get() = source !is LocalProfileDataSource &&
            OfflineRuntime.isInitialized &&
            !OfflineRuntime.isCloudSyncActive()

    private fun localRow(userId: String): ProfileRow =
        cache[userId] ?: ProfileRow(id = userId).also { cache[userId] = it }

    private suspend fun fetchOrFallback(userId: String): ProfileRow {
        if (offlineLocalMode) return localRow(userId)
        return runCatching { source.fetchProfile(userId) }.getOrElse { error ->
            cache[userId] ?: if (OfflineRuntime.isInitialized && !OfflineRuntime.isCloudSyncActive()) {
                localRow(userId)
            } else {
                throw error
            }
        }.also { cache[userId] = it }
    }

    private suspend fun persist(userId: String, current: ProfileRow, update: ProfileUpdate): ProfileRow {
        if (offlineLocalMode) {
            val local = ProfileRow(
                id = userId,
                fullName = update.fullName,
                avatarUrl = update.avatarUrl,
                defaultCurrency = current.defaultCurrency,
                locale = update.locale,
                timezone = update.timezone,
                updatedAt = update.updatedAt,
            )
            cache[userId] = local
            return local
        }
        return runCatching { source.updateProfile(userId, update) }.getOrElse { error ->
            if (OfflineRuntime.isInitialized && !OfflineRuntime.isCloudSyncActive()) {
                val local = ProfileRow(
                    id = userId,
                    fullName = update.fullName,
                    avatarUrl = update.avatarUrl,
                    defaultCurrency = current.defaultCurrency,
                    locale = update.locale,
                    timezone = update.timezone,
                    updatedAt = update.updatedAt,
                )
                cache[userId] = local
                local
            } else {
                throw error
            }
        }.also { cache[userId] = it }
    }

    suspend fun load(): Result<ProfileRow> = runCatching {
        val userId = userIdProvider()
        fetchOrFallback(userId)
    }

    /** Name only; timezone/locale/avatar are preserved from the stored row (web parity). */
    suspend fun saveName(name: String): Result<ProfileRow> = runCatching {
        validateProfileName(name)?.let { error(it) }
        val userId = userIdProvider()
        val current = fetchOrFallback(userId)
        persist(
            userId,
            current,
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
        val current = fetchOrFallback(userId)
        persist(
            userId,
            current,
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
        val url = photoUploader?.invoke(bytes, mime)?.getOrThrow()
            ?: PlatformRuntime.backendOrNull()?.cloud?.uploadProfilePhoto(bytes, mime)?.getOrThrow()
            ?: error("Photo upload is not configured on this device yet.")
        val userId = userIdProvider()
        val current = fetchOrFallback(userId)
        persist(
            userId,
            current,
            ProfileUpdate(
                fullName = current.fullName,
                timezone = current.timezone,
                locale = current.locale,
                avatarUrl = url,
                updatedAt = nowProvider(),
            ),
        )
    }

    companion object {
        /** Process-wide offline cache so the profile summary and editor share the last known row. */
        private val cache = ConcurrentHashMap<String, ProfileRow>()
    }
}

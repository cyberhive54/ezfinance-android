package com.ezfinance.app.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

/**
 * Process-wide TTL cache for repository loads.
 *
 * Navigation pops destroy screen ViewModels, so without this every hop back to a
 * screen refetched (and flashed skeletons) even seconds later. Entries are keyed
 * by user + query, live for [TTL_MS], and are dropped wholesale by any write
 * (mutations call [invalidateAll]). Fake sources in unit tests bypass the cache
 * entirely (`cacheable = false`) so tests never see cross-test pollution.
 */
object RepoCache {

    const val TTL_MS: Long = 120_000

    private data class Entry(val value: Any?, val storedAtMs: Long)

    private val entries = ConcurrentHashMap<String, Entry>()
    private val _invalidationVersion = MutableStateFlow(0L)
    val invalidationVersion: StateFlow<Long> = _invalidationVersion.asStateFlow()

    fun isFresh(storedAtMs: Long, nowMs: Long, ttlMs: Long = TTL_MS): Boolean =
        nowMs - storedAtMs < ttlMs

    suspend fun <T> cached(
        enabled: Boolean,
        key: String,
        ttlMs: Long = TTL_MS,
        force: Boolean = false,
        loader: suspend () -> Result<T>,
    ): Result<T> {
        if (enabled && !force) {
            val hit = entries[key]
            if (hit != null && isFresh(hit.storedAtMs, System.currentTimeMillis(), ttlMs)) {
                @Suppress("UNCHECKED_CAST")
                return Result.success(hit.value as T)
            }
        }
        val result = loader()
        if (enabled && result.isSuccess) {
            entries[key] = Entry(result.getOrThrow(), System.currentTimeMillis())
        }
        return result
    }

    fun invalidateAll() {
        entries.clear()
        _invalidationVersion.update { it + 1L }
    }

    fun invalidatePrefix(prefix: String) {
        entries.keys.filter { it.startsWith(prefix) }.forEach { entries.remove(it) }
        _invalidationVersion.update { it + 1L }
    }

    fun clear() {
        entries.clear()
        _invalidationVersion.update { it + 1L }
    }
}

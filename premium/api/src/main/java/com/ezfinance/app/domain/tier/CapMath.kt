package com.ezfinance.app.domain.tier

/**
 * Cap classification for active (non-archived) items.
 * - [UnderCap]: more items may be created.
 * - [AtCap]: creation is blocked; every existing item is editable.
 * - [OverCap]: creation is blocked; the newest [excess] items are read-only.
 */
sealed interface CapState {
    data object UnderCap : CapState
    data object AtCap : CapState
    data class OverCap(val excess: Int) : CapState
}

fun capState(count: Int, limit: Int?): CapState {
    require(count >= 0) { "count must be >= 0" }
    if (limit == null) return CapState.UnderCap
    return when {
        count < limit -> CapState.UnderCap
        count == limit -> CapState.AtCap
        else -> CapState.OverCap(count - limit)
    }
}

/** Creation is blocked at or over the cap; unlimited never blocks. */
fun canCreate(count: Int, limit: Int?): Boolean = limit == null || count < limit

/**
 * Newest excess ids are read-only. [idsOldestFirst] must contain only active
 * (non-archived) items in oldest→newest order (e.g. created_at, then id).
 * Unlimited limits mark nothing read-only. Archiving or deleting an older item
 * shrinks the list, so the next item becomes editable again.
 */
fun readOnlyIds(idsOldestFirst: List<String>, limit: Int?): Set<String> {
    if (limit == null || limit < 0) return emptySet()
    if (idsOldestFirst.size <= limit) return emptySet()
    return idsOldestFirst.drop(limit).toSet()
}

fun isReadOnlyId(id: String, idsOldestFirst: List<String>, limit: Int?): Boolean =
    id in readOnlyIds(idsOldestFirst, limit)

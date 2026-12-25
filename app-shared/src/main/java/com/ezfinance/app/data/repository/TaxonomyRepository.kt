package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.CategoryDetailsUpdate
import com.ezfinance.app.data.model.CategoryInsert
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.CategoryUpdate
import com.ezfinance.app.data.model.CategoryUsageCount
import com.ezfinance.app.data.model.PriorityDetailsUpdate
import com.ezfinance.app.data.model.PriorityInsert
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.model.PriorityUpdate
import java.time.Instant

/** Names shipped by supabase/seed.sql — surfaced as Default, not deletable-by-default (web parity). */
val SEEDED_CATEGORY_NAMES = setOf(
    "groceries", "salary", "rent", "utilities", "dining", "transport", "freelance", "food", "travel",
)

fun isSeededCategory(name: String): Boolean = name.trim().lowercase() in SEEDED_CATEGORY_NAMES

fun validateCategoryName(name: String): String? = when {
    name.isBlank() -> "Category name is required."
    name.trim().length > 50 -> "Use 50 characters or fewer."
    else -> null
}

fun validatePriorityName(name: String): String? = when {
    name.isBlank() -> "Name is required."
    name.trim().length > 40 -> "Use 40 characters or fewer."
    else -> null
}

data class PrioritySeed(val name: String, val rank: Int, val color: String)

/** Web's built-in priorities, created on first load when the user has none. */
val DEFAULT_PRIORITIES = listOf(
    PrioritySeed("Low", 1, "var(--success)"),
    PrioritySeed("Medium", 2, "var(--warning)"),
    PrioritySeed("High", 3, "var(--accent)"),
    PrioritySeed("Critical", 4, "var(--destructive)"),
)

/**
 * Next free rank. Web uses count+1, which can collide after a middle deletion;
 * max+1 is identical in the no-deletion case and never collides.
 */
fun nextPriorityRank(priorities: List<PriorityRow>): Int =
    (priorities.maxOfOrNull { it.rank } ?: 0) + 1

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface TaxonomyDataSource {
    suspend fun listCategories(userId: String): List<CategoryRow>
    suspend fun insertCategory(row: CategoryInsert): CategoryRow
    suspend fun updateCategory(userId: String, id: String, row: CategoryUpdate): CategoryRow
    suspend fun updateCategoryDetails(userId: String, id: String, row: CategoryDetailsUpdate): CategoryRow =
        updateCategory(userId, id, CategoryUpdate(row.name, row.updatedAt))
    suspend fun listCategoryUsageCounts(userId: String): Map<String, CategoryUsageCount> = emptyMap()
    suspend fun reassignCategory(userId: String, fromCategoryId: String, toCategoryId: String?) {}
    suspend fun deleteCategory(userId: String, id: String)
    suspend fun listPriorities(userId: String): List<PriorityRow>
    suspend fun insertPriority(row: PriorityInsert): PriorityRow
    suspend fun updatePriority(userId: String, id: String, row: PriorityUpdate): PriorityRow
    suspend fun updatePriorityDetails(userId: String, id: String, row: PriorityDetailsUpdate): PriorityRow =
        updatePriority(userId, id, PriorityUpdate(row.name, row.updatedAt))
    suspend fun deletePriority(userId: String, id: String)
}

class TaxonomyRepository(
    private val source: TaxonomyDataSource = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
        com.ezfinance.app.data.local.OfflineRuntime.taxonomyDataSource()
    } else { com.ezfinance.app.data.local.OfflineRuntime.uninitializedDataSource() },
    private val userIdProvider: () -> String = {
        com.ezfinance.app.data.local.OfflineRuntime.resolveUserId("Sign in to manage categories")
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
) {
    /** Personal categories only (group_id null), sorted by name within [kind]. */
    suspend fun loadCategories(kind: String): Result<List<CategoryRow>> = runCatching {
        source.listCategories(userIdProvider())
            .filter { it.groupId == null && it.kind == kind }
            .sortedBy { it.name.lowercase() }
    }

    suspend fun addCategory(
        name: String,
        kind: String,
        color: String? = null,
        icon: String? = null,
    ): Result<CategoryRow> = runCatching {
        validateCategoryName(name)?.let { error(it) }
        source.insertCategory(
            CategoryInsert(
                userId = userIdProvider(),
                name = name.trim(),
                kind = kind,
                color = color?.takeIf { it.isNotBlank() },
                icon = icon?.takeIf { it.isNotBlank() },
            ),
        )
    }

    suspend fun renameCategory(id: String, name: String): Result<CategoryRow> = runCatching {
        validateCategoryName(name)?.let { error(it) }
        source.updateCategory(userIdProvider(), id, CategoryUpdate(name.trim(), nowProvider()))
    }

    suspend fun updateCategoryDetails(
        id: String,
        name: String,
        color: String? = null,
        icon: String? = null,
    ): Result<CategoryRow> = runCatching {
        validateCategoryName(name)?.let { error(it) }
        source.updateCategoryDetails(
            userIdProvider(),
            id,
            CategoryDetailsUpdate(
                name = name.trim(),
                color = color?.takeIf { it.isNotBlank() },
                icon = icon?.takeIf { it.isNotBlank() },
                updatedAt = nowProvider(),
            ),
        )
    }

    suspend fun loadCategoryUsageCounts(): Result<Map<String, CategoryUsageCount>> = runCatching {
        source.listCategoryUsageCounts(userIdProvider())
    }

    suspend fun deleteCategory(id: String): Result<Unit> = runCatching {
        source.deleteCategory(userIdProvider(), id)
    }

    suspend fun deleteCategoryWithReassign(id: String, reassignToCategoryId: String?): Result<Unit> = runCatching {
        val userId = userIdProvider()
        source.reassignCategory(userId, id, reassignToCategoryId?.takeIf { it.isNotBlank() && it != id })
        source.deleteCategory(userId, id)
    }

    /** Raw list without seeding (settings-menu summary counts must not write). */
    suspend fun peekPriorities(): Result<List<PriorityRow>> = runCatching {
        source.listPriorities(userIdProvider()).sortedBy { it.rank }
    }

    /** Seeds the web defaults on first load when the user has no priorities yet. */
    suspend fun loadPriorities(): Result<List<PriorityRow>> = runCatching {
        val userId = userIdProvider()
        val existing = source.listPriorities(userId)
        if (existing.isNotEmpty()) {
            existing.sortedBy { it.rank }
        } else {
            DEFAULT_PRIORITIES.forEach { seed ->
                source.insertPriority(PriorityInsert(userId, seed.name, seed.rank, seed.color))
            }
            source.listPriorities(userId).sortedBy { it.rank }
        }
    }

    suspend fun addPriority(name: String, color: String? = null): Result<PriorityRow> = runCatching {
        validatePriorityName(name)?.let { error(it) }
        val userId = userIdProvider()
        val rank = nextPriorityRank(source.listPriorities(userId))
        source.insertPriority(
            PriorityInsert(
                userId = userId,
                name = name.trim(),
                rank = rank,
                color = color?.takeIf { it.isNotBlank() } ?: "#0A84FF",
            ),
        )
    }

    suspend fun renamePriority(id: String, name: String): Result<PriorityRow> = runCatching {
        validatePriorityName(name)?.let { error(it) }
        source.updatePriority(userIdProvider(), id, PriorityUpdate(name.trim(), nowProvider()))
    }

    suspend fun updatePriorityDetails(
        id: String,
        name: String,
        rank: Int,
        color: String?,
    ): Result<PriorityRow> = runCatching {
        validatePriorityName(name)?.let { error(it) }
        source.updatePriorityDetails(
            userIdProvider(),
            id,
            PriorityDetailsUpdate(
                name = name.trim(),
                rank = rank,
                color = color?.takeIf { it.isNotBlank() },
                updatedAt = nowProvider(),
            ),
        )
    }

    suspend fun reorderPriorities(orderedIds: List<String>): Result<Unit> = runCatching {
        val userId = userIdProvider()
        val existing = source.listPriorities(userId).associateBy { it.id }
        val now = nowProvider()
        orderedIds.forEachIndexed { idx, id ->
            val current = existing[id] ?: return@forEachIndexed
            val targetRank = idx + 1
            if (current.rank != targetRank) {
                source.updatePriorityDetails(
                    userId,
                    id,
                    PriorityDetailsUpdate(
                        name = current.name,
                        rank = targetRank,
                        color = current.color,
                        updatedAt = now,
                    ),
                )
            }
        }
    }

    suspend fun deletePriority(id: String): Result<Unit> = runCatching {
        source.deletePriority(userIdProvider(), id)
    }
}

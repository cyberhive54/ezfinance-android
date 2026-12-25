package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.BudgetDeactivateUpdate
import com.ezfinance.app.data.model.BudgetInsert
import com.ezfinance.app.data.model.BudgetLifecycleUpdate
import com.ezfinance.app.data.model.BudgetLogInsert
import com.ezfinance.app.data.model.BudgetLogRow
import com.ezfinance.app.data.model.BudgetRecurringUpdate
import com.ezfinance.app.data.model.BudgetRow
import com.ezfinance.app.data.model.BudgetUpdate
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.TransactionRow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class DateSpan(val start: String, val end: String)

data class BudgetItem(
    val budget: BudgetRow,
    val spent: Double,
    val remaining: Double,
    val percent: Double,
)

data class BudgetGroup(val key: String, val label: String, val items: List<BudgetItem>)

data class BudgetSnapshot(
    val active: List<BudgetItem>,
    val history: List<BudgetItem>,
    val groups: List<BudgetGroup>,
    val logs: List<BudgetLogRow>,
)

data class BudgetInput(
    val name: String,
    val amount: Double,
    val currency: String,
    val period: String,
    val startDate: String? = null,
    val endDate: String? = null,
    val categoryId: String? = null,
    val parentId: String? = null,
    val rollover: Boolean = false,
    val recurring: Boolean = false,
    val notes: String? = null,
)

data class RolloverPreview(
    val amount: Double,
    val range: DateSpan,
    val spent: Double,
    val rollover: Double,
    val previousAmount: Double,
)

private val PERIODS = setOf("weekly", "monthly", "yearly", "custom")

/** Inclusive period range anchored on `today`; mirrors the web's periodRangeFor exactly. */
fun periodRange(period: String, today: String): DateSpan {
    val end = LocalDate.parse(today)
    val start = when (period) {
        "weekly" -> end.with(DayOfWeek.MONDAY)
        "monthly" -> end.withDayOfMonth(1)
        "yearly" -> end.withDayOfYear(1)
        else -> end
    }
    val last = when (period) {
        "weekly" -> start.plusDays(6)
        "monthly" -> end.withDayOfMonth(YearMonth.from(end).lengthOfMonth())
        "yearly" -> end.withDayOfYear(end.lengthOfYear())
        else -> end
    }
    return DateSpan(start.toString(), last.toString())
}

/** Range of the period after an existing budget; custom keeps its original length. */
fun nextPeriodRange(budget: BudgetRow, today: String): DateSpan {
    val current = periodRange(budget.period, today)
    val start = budget.startDate?.let { LocalDate.parse(it) } ?: LocalDate.parse(current.start)
    val end = budget.endDate?.let { LocalDate.parse(it) } ?: LocalDate.parse(current.end)
    return when (budget.period) {
        "weekly" -> {
            val next = start.plusWeeks(1)
            DateSpan(next.toString(), next.plusDays(6).toString())
        }
        "monthly" -> {
            val next = YearMonth.from(start).plusMonths(1).atDay(1)
            DateSpan(next.toString(), YearMonth.from(next).atEndOfMonth().toString())
        }
        "yearly" -> {
            val year = start.year + 1
            DateSpan("$year-01-01", "$year-12-31")
        }
        else -> {
            val length = ChronoUnit.DAYS.between(start, end)
            val next = end.plusDays(1)
            DateSpan(next.toString(), next.plusDays(length).toString())
        }
    }
}

/** Latest stored fxRateToUsd snapshot among entries already in [currency] (audit C2 fallback). */
fun latestSnapshotRateToUsd(entries: List<TransactionRow>, currency: String): Double? =
    entries.filter { it.currency == currency && it.fxRateToUsd > 0.0 }
        .maxByOrNull { it.date }?.fxRateToUsd

private val WALLET_MARKER_REGEX = Regex("\\[wallet:([^\\]]+)\\]")

fun extractBudgetWalletId(notes: String?): String? =
    notes?.let { WALLET_MARKER_REGEX.find(it)?.groupValues?.getOrNull(1)?.trim() }?.takeIf { it.isNotBlank() }

fun stripBudgetWalletMarker(notes: String?): String =
    notes.orEmpty().replace(WALLET_MARKER_REGEX, "").trim()

fun withBudgetWalletMarker(walletId: String?, notes: String?): String? {
    val cleaned = stripBudgetWalletMarker(notes)
    if (walletId.isNullOrBlank()) return cleaned.takeIf { it.isNotBlank() }
    val tag = "[wallet:$walletId]"
    return if (cleaned.isBlank()) tag else "$tag\n$cleaned"
}

/**
 * Spend is Σ(personal live out entries in period) × the stored USD snapshot,
 * converted into the budget's own currency when [budgetRateToUsd] is supplied
 * (audit C2: USD spend must never be compared against a non-USD budget amount).
 * When scoped to a wallet (`[wallet:<id>]` in notes), sums matching wallet entries directly
 * in the wallet's native currency when currencies match.
 */
fun matchingBudgetEntries(
    budget: BudgetRow,
    entries: List<TransactionRow>,
    today: String = LocalDate.now().toString(),
): List<TransactionRow> {
    val range = periodRange(budget.period, today)
    val start = budget.startDate ?: range.start
    val end = budget.endDate ?: range.end
    val walletId = extractBudgetWalletId(budget.notes)
    return entries.filter {
        (it.source == "personal" || it.source == CombinedFinance.SOURCE_SHARED) &&
            it.deletedAt == null &&
            !isTransfer(it) &&
            it.direction == "out" &&
            it.date in start..end &&
            (budget.categoryId == null || it.categoryId == budget.categoryId) &&
            (walletId == null || it.accountId == walletId)
    }
}

fun budgetSpent(
    budget: BudgetRow,
    entries: List<TransactionRow>,
    today: String = LocalDate.now().toString(),
    budgetRateToUsd: Double? = null,
): Double {
    val walletId = extractBudgetWalletId(budget.notes)
    val matching = matchingBudgetEntries(budget, entries, today)
    if (walletId != null && matching.all { it.currency == budget.currency }) {
        return matching.sumOf { it.amount }
    }
    val spentUsd = matching.sumOf { it.amount * it.fxRateToUsd }
    return if (budgetRateToUsd != null && budgetRateToUsd > 0.0) spentUsd / budgetRateToUsd else spentUsd
}

fun buildBudgetItem(budget: BudgetRow, spent: Double): BudgetItem = BudgetItem(
    budget = budget,
    spent = spent,
    remaining = budget.amount - spent,
    percent = if (budget.amount > 0) spent / budget.amount * 100.0 else 0.0,
)

fun buildBudgetSnapshot(
    budgets: List<BudgetRow>,
    logs: List<BudgetLogRow>,
    entries: List<TransactionRow>,
    today: String,
    budgetRatesToUsd: Map<String, Double> = emptyMap(),
): BudgetSnapshot {
    val live = budgets.filter { it.deletedAt == null }
    fun item(budget: BudgetRow) = buildBudgetItem(
        budget,
        budgetSpent(
            budget,
            entries,
            today,
            budgetRatesToUsd[budget.currency] ?: latestSnapshotRateToUsd(entries, budget.currency),
        ),
    )
    val active = live.filter { it.isActive }.map(::item)
    return BudgetSnapshot(
        active = active,
        history = live.filterNot { it.isActive }.map(::item),
        groups = groupBudgets(active),
        logs = logs,
    )
}

/** Overall budgets first, then category groups, then wallet budgets. */
fun groupBudgets(items: List<BudgetItem>): List<BudgetGroup> {
    val overall = items.filter { it.budget.categoryId == null && extractBudgetWalletId(it.budget.notes) == null }
    val wallets = items.filter { extractBudgetWalletId(it.budget.notes) != null }
    val categories = LinkedHashMap<String, List<BudgetItem>>()
    for (item in items) {
        if (extractBudgetWalletId(item.budget.notes) != null) continue
        val id = item.budget.categoryId ?: continue
        categories[id] = (categories[id] ?: emptyList()) + item
    }
    return buildList {
        if (overall.isNotEmpty()) add(BudgetGroup("overall", "Overall", overall))
        categories.forEach { (id, group) -> add(BudgetGroup(id, "Category", group)) }
        if (wallets.isNotEmpty()) add(BudgetGroup("wallets", "Wallets", wallets))
    }
}

fun validateBudgetInput(input: BudgetInput): String? = when {
    input.name.isBlank() -> "Name is required"
    input.amount <= 0.0 -> "Amount must be greater than zero"
    input.currency.isBlank() -> "Choose a currency"
    input.period !in PERIODS -> "Choose a valid period"
    input.period == "custom" && (input.startDate.isNullOrBlank() || input.endDate.isNullOrBlank()) ->
        "Choose both custom dates"
    input.startDate != null && input.endDate != null && input.startDate > input.endDate ->
        "End date must be on or after the start date"
    else -> null
}

/** Explicit preview only: no budget is written until the user confirms the rollover. */
fun rolloverPreview(
    budget: BudgetRow,
    spent: Double,
    rollover: Double,
    range: DateSpan,
): RolloverPreview {
    val source = budget.amount
    val amount = (source + rollover - spent).coerceIn(0.0, source)
    return RolloverPreview(amount, range, spent, rollover, source)
}

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface BudgetDataSource {
    suspend fun listBudgets(userId: String): List<BudgetRow>
    suspend fun listLogs(userId: String): List<BudgetLogRow>
    suspend fun listPersonalEntries(userId: String): List<TransactionRow>
    suspend fun listRates(userId: String, currency: String, date: String): List<ExchangeRateRow> = emptyList()
    suspend fun insertBudget(row: BudgetInsert): BudgetRow
    suspend fun updateBudget(userId: String, id: String, row: BudgetUpdate): BudgetRow
    suspend fun softDelete(userId: String, id: String, row: BudgetLifecycleUpdate): BudgetRow
    suspend fun deactivate(userId: String, id: String, row: BudgetDeactivateUpdate): BudgetRow
    suspend fun setRecurring(userId: String, id: String, row: BudgetRecurringUpdate): BudgetRow
    suspend fun insertLog(row: BudgetLogInsert): BudgetLogRow
}

class BudgetRepository(
    private val source: BudgetDataSource = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
        com.ezfinance.app.data.local.OfflineRuntime.budgetDataSource()
    } else { com.ezfinance.app.data.local.OfflineRuntime.uninitializedDataSource() },
    private val userIdProvider: () -> String = {
        com.ezfinance.app.data.local.OfflineRuntime.resolveUserId("Sign in to manage budgets")
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
    private val todayProvider: () -> String = { LocalDate.now().toString() },
    private val tierGate: com.ezfinance.app.data.entitlement.TierGate =
        com.ezfinance.app.data.entitlement.EntitlementSystem,
) {

    suspend fun load(): Result<BudgetSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "budget:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<BudgetSnapshot> = runCatching {
        val id = userIdProvider()
        val budgets = source.listBudgets(id)
        val personalEntries = source.listPersonalEntries(id)
        val entries = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
            personalEntries + CombinedFinance.sharedSpendRows(id, CombinedFinance.loadGroupData(id))
        } else {
            personalEntries
        }
        val today = todayProvider()
        val rates = budgets.map { it.currency }.distinct()
            .filter { it != "USD" }
            .associateWith { ccy ->
                pickRate(source.listRates(id, ccy, today), ccy)
                    ?: latestSnapshotRateToUsd(entries, ccy)
                    ?: 1.0
            }
        buildBudgetSnapshot(budgets, source.listLogs(id), entries, today, rates)
    }

    private suspend fun budgetRateToUsd(userId: String, currency: String, date: String, entries: List<TransactionRow>): Double? =
        pickRate(source.listRates(userId, currency, date), currency)
            ?: latestSnapshotRateToUsd(entries, currency)

    suspend fun create(input: BudgetInput): Result<BudgetItem> = runCatching {
        RepoCache.invalidateAll()
        validateBudgetInput(input)?.let { error(it) }
        val id = userIdProvider()
        val activeCount = source.listBudgets(id).count { it.deletedAt == null && it.isActive }
        com.ezfinance.app.data.entitlement.requireCapAllowed(
            com.ezfinance.app.domain.tier.CapKind.BUDGETS,
            activeCount,
            tierGate,
        )
        val row = source.insertBudget(
            BudgetInsert(
                userId = id,
                name = input.name.trim(),
                amount = input.amount,
                currency = input.currency,
                period = input.period,
                startDate = input.startDate,
                endDate = input.endDate,
                categoryId = input.categoryId,
                parentId = input.parentId,
                rollover = input.rollover,
                recurring = input.recurring,
                notes = input.notes?.takeIf { it.isNotBlank() },
            ),
        )
        source.insertLog(
            BudgetLogInsert(
                budgetId = row.id,
                userId = id,
                action = "created",
                amount = row.amount,
                metadata = JsonObject(mapOf("name" to JsonPrimitive(row.name))),
            ),
        )
        buildBudgetItem(row, 0.0)
    }

    suspend fun update(id: String, input: BudgetInput): Result<BudgetItem> = runCatching {
        RepoCache.invalidateAll()
        validateBudgetInput(input)?.let { error(it) }
        val userId = userIdProvider()
        val allBudgets = source.listBudgets(userId)
        val budget = allBudgets.firstOrNull { it.id == id && it.deletedAt == null }
            ?: error("Budget not found")
        com.ezfinance.app.data.entitlement.requireEditableCapItem(
            com.ezfinance.app.domain.tier.CapKind.BUDGETS,
            id,
            allBudgets.filter { it.deletedAt == null && it.isActive }
                .sortedBy { it.createdAt }
                .map { it.id },
            tierGate,
        )
        val row = source.updateBudget(
            userId,
            id,
            BudgetUpdate(
                name = input.name.trim(),
                amount = input.amount,
                currency = input.currency,
                period = input.period,
                startDate = input.startDate,
                endDate = input.endDate,
                categoryId = input.categoryId,
                rollover = input.rollover,
                recurring = input.recurring,
                notes = input.notes?.takeIf { it.isNotBlank() },
                updatedAt = nowProvider(),
                parentId = input.parentId,
            ),
        )
        source.insertLog(
            BudgetLogInsert(
                budgetId = id,
                userId = userId,
                action = "updated",
                amount = row.amount,
                metadata = JsonObject(emptyMap()),
            ),
        )
        val entries = source.listPersonalEntries(userId)
        val rate = budgetRateToUsd(userId, row.currency, todayProvider(), entries)
        buildBudgetItem(row, budgetSpent(row, entries, todayProvider(), rate))
    }

    suspend fun softDelete(id: String): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val now = nowProvider()
        source.softDelete(userId, id, BudgetLifecycleUpdate(deletedAt = now, isActive = false, updatedAt = now))
        source.insertLog(BudgetLogInsert(budgetId = id, userId = userId, action = "deleted"))
    }

    /** Preview is pure; this method is the only path that performs an explicit rollover. */
    suspend fun rolloverPreview(id: String, rollover: Double): Result<RolloverPreview> = runCatching {
        val userId = userIdProvider()
        val budget = source.findBudget(userId, id)
        val entries = source.entries(userId)
        val rate = budgetRateToUsd(userId, budget.currency, todayProvider(), entries)
        val spent = budgetSpent(budget, entries, todayProvider(), rate)
        rolloverPreview(budget, spent, rollover, nextPeriodRange(budget, todayProvider()))
    }

    suspend fun rollover(id: String, rollover: Double): Result<BudgetItem> = runCatching {
        RepoCache.invalidateAll()
        val userId = userIdProvider()
        val budget = source.findBudget(userId, id)
        val entries = source.entries(userId)
        val today = todayProvider()
        val spent = budgetSpent(budget, entries, today, budgetRateToUsd(userId, budget.currency, today, entries))
        val preview = rolloverPreview(budget, spent, rollover, nextPeriodRange(budget, today))
        val created = source.insertBudget(
            BudgetInsert(
                userId = userId,
                name = budget.name,
                amount = preview.amount,
                currency = budget.currency,
                period = budget.period,
                startDate = preview.range.start,
                endDate = preview.range.end,
                categoryId = budget.categoryId,
                parentId = budget.parentId,
                rollover = budget.rollover,
                recurring = budget.recurring,
                isActive = true,
                notes = budget.notes,
            ),
        )
        source.setRecurring(userId, id, BudgetRecurringUpdate(recurring = false, updatedAt = nowProvider()))
        // Audit H5: the rolled-over source budget leaves the active list (it stays
        // visible in History via is_active=false, not as a duplicate active card).
        source.deactivate(userId, id, BudgetDeactivateUpdate(updatedAt = nowProvider()))
        source.insertLog(
            BudgetLogInsert(
                budgetId = id,
                userId = userId,
                action = "rollover",
                amount = preview.amount,
                metadata = JsonObject(
                    mapOf(
                        "next_budget_id" to JsonPrimitive(created.id),
                        "previous_amount" to JsonPrimitive(preview.previousAmount),
                        "rollover" to JsonPrimitive(rollover),
                        "spent" to JsonPrimitive(spent),
                        "next_amount" to JsonPrimitive(preview.amount),
                        "period_start" to JsonPrimitive(preview.range.start),
                        "period_end" to JsonPrimitive(preview.range.end),
                    ),
                ),
            ),
        )
        buildBudgetItem(created, 0.0)
    }

    private suspend fun BudgetDataSource.findBudget(userId: String, id: String): BudgetRow =
        listBudgets(userId).firstOrNull { it.id == id && it.deletedAt == null } ?: error("Budget not found")

    private suspend fun BudgetDataSource.entries(userId: String): List<TransactionRow> = listPersonalEntries(userId)
}

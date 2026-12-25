package com.ezfinance.app.ui.feature.reports

import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.OfflineFxResolver
import com.ezfinance.app.data.repository.isTransfer
import com.ezfinance.app.ui.common.FilterRange
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.matchesDate
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.floor

/** Unified Reports only: one four-tab surface, never a dedicated ledger report module. */
object ReportTabs {
    const val COMBINED = "combined"
    const val PERSONAL = "personal"
    const val LEDGER = "ledger"
    const val GROUPS = "groups"
    val ALL = listOf(COMBINED, PERSONAL, LEDGER, GROUPS)
}

@Serializable
data class ReportContactRow(val id: String, val name: String)

@Serializable
data class PersonalReportRow(
    val id: String,
    val date: String,
    val description: String,
    val category: String,
    val type: String,
    val amount: Double,
    val currency: String,
    val fxRateToUsd: Double? = null,
)

@Serializable
data class LedgerReportRow(
    val id: String,
    val date: String,
    val contact: String,
    val typeLabel: String,
    val description: String,
    val amount: Double,
    val currency: String,
    val fxRateToUsd: Double? = null,
)

@Serializable
data class GroupsReportRow(
    val id: String,
    val groupId: String = "",
    val groupName: String,
    val date: String,
    val expense: String,
    val splitRule: String,
    val amount: Double,
    val currency: String,
    val fxRateToUsd: Double? = null,
)

data class Convertible(
    val id: String,
    val amount: Double,
    val currency: String,
    val date: String,
    val fxRateToUsd: Double?,
)

@Serializable
data class ConvertedRow<T>(
    val row: T,
    val amount: Double?,
    val original: Double,
    val currency: String,
    val usedOfflineFallback: Boolean = false,
)

@Serializable
data class ConversionResult<T>(
    val items: List<ConvertedRow<T>>,
    val total: Double?,
    val unconverted: Int,
    val fallbackCount: Int = 0,
)

data class GroupsRowsResult(val rows: List<GroupsReportRow>, val settlements: Int)

@Serializable
data class CombinedRow(
    val key: String,
    val module: String,
    val records: Int,
    val detail: String,
    val total: Double?,
    val href: String,
    val linkLabel: String,
)

@Serializable
data class ReportsSnapshot(
    val personal: ConversionResult<PersonalReportRow>,
    val ledger: ConversionResult<LedgerReportRow>,
    val groups: ConversionResult<GroupsReportRow>,
    val combined: List<CombinedRow>,
    val unconverted: Int,
    val displayCurrency: String,
    val fallbackConverted: Int = 0,
    val availableCurrencies: List<String> = emptyList(),
)

private fun roundCents(value: Double): Double = floor(value * 100.0 + 0.5) / 100.0

/** Pro Reports outlook derived from the same recent-average rule as advanced analytics. */
data class ReportsForecast(
    val basedOnDays: Int,
    val income30: Double?,
    val expenses30: Double?,
    val net30: Double?,
    val income90: Double?,
    val expenses90: Double?,
    val net90: Double?,
)

fun buildReportsForecast(
    snapshot: ReportsSnapshot?,
    todayIso: String = LocalDate.now().toString(),
): ReportsForecast? {
    if (snapshot == null || snapshot.personal.items.isEmpty()) return null
    val today = runCatching { LocalDate.parse(todayIso.take(10)) }.getOrNull() ?: return null
    val start = today.minusDays(89)
    val window = snapshot.personal.items.filter { item ->
        val date = runCatching { LocalDate.parse(item.row.date.take(10)) }.getOrNull() ?: return@filter false
        !date.isBefore(start) && !date.isAfter(today)
    }
    if (window.isEmpty()) return null
    val days = (ChronoUnit.DAYS.between(start, today).toInt() + 1).coerceAtLeast(1)
    fun sumOrNull(rows: List<Double?>): Double? =
        if (rows.any { it == null }) null else rows.sumOf { it ?: 0.0 }
    val income = sumOrNull(window.filter { it.row.type == "Income" }.map { it.amount })
    val expenses = sumOrNull(window.filter { it.row.type == "Expense" }.map { it.amount })
    fun project(total: Double?, daysAhead: Int): Double? =
        total?.let { OfflineFxResolver.roundCents(it / days * daysAhead) }
    fun net(incomeValue: Double?, expenseValue: Double?): Double? =
        if (incomeValue != null && expenseValue != null) roundCents(incomeValue - expenseValue) else null

    val income30 = project(income, 30)
    val expenses30 = project(expenses, 30)
    val income90 = project(income, 90)
    val expenses90 = project(expenses, 90)
    return ReportsForecast(
        basedOnDays = days,
        income30 = income30,
        expenses30 = expenses30,
        net30 = net(income30, expenses30),
        income90 = income90,
        expenses90 = expenses90,
        net90 = net(income90, expenses90),
    )
}

/** A non-positive snapshot is absence, never a silent 1:1 fallback. */
fun snapshotRate(value: Double?): Double? = value?.takeIf { it > 0.0 }

fun reportMoney(value: Double?, currency: String): String =
    if (value == null) "Unconverted" else money(currency, value)

/** One null amount nulls the whole total; counts are never summed as money. */
fun <T> convertRows(
    items: List<T>,
    toConvertible: (T) -> Convertible,
    rates: List<ExchangeRateRow>,
    displayCurrency: String,
    useOfflineFallback: Boolean = false,
): ConversionResult<T> {
    val converted = items.map { row ->
        val source = toConvertible(row)
        val res = com.ezfinance.app.data.repository.OfflineFxResolver.convertAmount(
            amount = source.amount,
            currency = source.currency,
            entryFx = snapshotRate(source.fxRateToUsd),
            rates = rates,
            displayCurrency = source.date.let { displayCurrency },
            asOfDate = source.date,
            useOfflineFallback = useOfflineFallback,
        )
        ConvertedRow(
            row = row,
            amount = res.amount,
            original = source.amount,
            currency = source.currency,
            usedOfflineFallback = res.usedOfflineFallback,
        )
    }
    val total = if (converted.any { it.amount == null }) null
    else roundCents(converted.sumOf { it.amount ?: 0.0 })
    return ConversionResult(
        items = converted,
        total = total,
        unconverted = converted.count { it.amount == null },
        fallbackCount = converted.count { it.amount != null && it.usedOfflineFallback },
    )
}

fun personalRows(
    entries: List<TransactionRow>,
    categories: List<CategoryRow>,
    range: FilterRange,
): List<PersonalReportRow> {
    val names = categories.associate { it.id to it.name }
    return entries.filter {
        it.deletedAt == null && it.source == "personal" && !isTransfer(it) && matchesDate(it.date, range)
    }.map { row ->
        PersonalReportRow(
            id = row.id,
            date = row.date,
            description = row.description,
            category = names[row.categoryId] ?: "Uncategorized",
            type = if (row.direction == "in") "Income" else "Expense",
            amount = row.amount,
            currency = row.currency,
            fxRateToUsd = snapshotRate(row.fxRateToUsd),
        )
    }
}

fun ledgerRows(
    entries: List<TransactionRow>,
    contacts: List<ReportContactRow>,
    range: FilterRange,
): List<LedgerReportRow> {
    val names = contacts.associate { it.id to it.name }
    return entries.filter {
        it.deletedAt == null && it.source == "ledger" && matchesDate(it.date, range)
    }.map { row ->
        LedgerReportRow(
            id = row.id,
            date = row.date,
            contact = names[row.contactId] ?: "Unspecified",
            typeLabel = if (row.direction == "in") "You Gave" else "You Got",
            description = row.description,
            amount = row.amount,
            currency = row.currency,
            fxRateToUsd = snapshotRate(row.fxRateToUsd),
        )
    }
}

fun groupsRows(
    groups: List<GroupRow>,
    expenses: List<SplitExpenseRow>,
    settlements: List<SettlementRow>,
    range: FilterRange,
    shares: List<SplitShareRow> = emptyList(),
    userId: String = "",
): GroupsRowsResult {
    val names = groups.associate { it.id to it.name }
    val myShareByExpense = shares.filter { it.userId == userId }.groupBy { it.splitExpenseId }
    val rows = expenses.filter { it.deletedAt == null && matchesDate(it.date, range) }.mapNotNull { row ->
        val amount = if (shares.isEmpty()) {
            row.amount
        } else {
            myShareByExpense[row.id].orEmpty().sumOf { it.shareAmount }.takeIf { it > 0.0 }
                ?: return@mapNotNull null
        }
        GroupsReportRow(
            id = row.id,
            groupId = row.groupId,
            groupName = names[row.groupId] ?: "Unknown group",
            date = row.date,
            expense = row.title,
            splitRule = row.splitRule,
            amount = amount,
            currency = row.currency,
            fxRateToUsd = snapshotRate(row.fxRateToUsd),
        )
    }
    return GroupsRowsResult(rows, settlements.count { matchesDate(it.date, range) })
}

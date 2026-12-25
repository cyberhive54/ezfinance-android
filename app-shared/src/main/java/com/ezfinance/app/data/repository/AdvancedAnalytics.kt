package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.TransactionRow
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Pro advanced analytics: custom date range, multi-month trend, category and
 * account breakdowns, group analytics and a simple 30/90-day outlook derived
 * from recent averages. All money is internal USD and rendered by the UI in
 * the resolved display currency, matching [AnalyticsCompactResult].
 *
 * Pure Kotlin so the engine is JVM-testable; unconverted rows are excluded and
 * counted, never silently converted 1:1.
 */
data class AnalyticsBreakdown(
    val id: String? = null,
    val name: String,
    val amountUsd: Double,
    val count: Int,
)

data class GroupAnalyticsSummary(
    val groupId: String,
    val name: String,
    val yourShareUsd: Double,
    val youPaidUsd: Double,
    val settlementNetUsd: Double,
    val expenseCount: Int,
)

data class ForecastSummary(
    val days: Int,
    val basedOnDays: Int,
    val incomeUsd: Double,
    val expensesUsd: Double,
    val netUsd: Double,
)

data class AdvancedAnalyticsResult(
    val rangeStart: String,
    val rangeEnd: String,
    val incomeUsd: Double,
    val expensesUsd: Double,
    val netUsd: Double,
    val savingsRate: Double,
    val monthly: List<MonthlyPoint>,
    val byCategory: List<AnalyticsBreakdown>,
    val byAccount: List<AnalyticsBreakdown>,
    val groups: List<GroupAnalyticsSummary>,
    val forecast30: ForecastSummary,
    val forecast90: ForecastSummary,
    val unconverted: Int,
    val transfers: Int,
    val displayCurrency: String,
    val displayRate: Double,
    val usedOfflineFallback: Boolean,
    val displayRateUnresolved: Boolean,
)

private fun monthPoint(ym: YearMonth): MonthlyPoint = MonthlyPoint(
    month = ym.month.getDisplayName(TextStyle.SHORT, Locale.US),
    prefix = ym.toString(),
    income = 0.0,
    expenses = 0.0,
)

private fun forecastSummary(incomeUsd: Double, expensesUsd: Double, basedOnDays: Int, days: Int): ForecastSummary {
    val safeDays = basedOnDays.coerceAtLeast(1)
    val income = OfflineFxResolver.roundCents(incomeUsd / safeDays * days)
    val expenses = OfflineFxResolver.roundCents(expensesUsd / safeDays * days)
    return ForecastSummary(
        days = days,
        basedOnDays = safeDays,
        incomeUsd = income,
        expensesUsd = expenses,
        netUsd = OfflineFxResolver.roundCents(income - expenses),
    )
}

fun buildAdvancedAnalytics(
    personal: List<TransactionRow>,
    categories: List<CategoryRow>,
    accounts: List<AccountRow>,
    groups: List<GroupRow>,
    expenses: List<SplitExpenseRow>,
    shares: List<SplitShareRow>,
    settlements: List<SettlementRow>,
    rates: List<ExchangeRateRow>,
    userId: String,
    rangeStart: LocalDate,
    rangeEnd: LocalDate,
    today: LocalDate,
    displayCurrency: String,
    useOfflineFallback: Boolean = true,
): AdvancedAnalyticsResult {
    val start = if (rangeEnd < rangeStart) rangeEnd else rangeStart
    val end = if (rangeEnd < rangeStart) rangeStart else rangeEnd
    val startStr = start.toString()
    val endStr = end.toString()

    var fallbackUsed = false
    var unconverted = 0

    fun usdOf(amount: Double, currency: String, entryFx: Double?): Double? {
        val res = OfflineFxResolver.resolveToUsd(
            currency = currency,
            entryFx = entryFx,
            rates = rates,
            asOfDate = null,
            useOfflineFallback = useOfflineFallback,
        )
        if (res.source == FxResolutionSource.OFFLINE_FALLBACK) fallbackUsed = true
        return res.rateToUsd?.let { amount * it }
    }

    val displayRes = OfflineFxResolver.resolveDisplayCurrency(
        requestedCurrency = displayCurrency,
        rates = rates,
        useOfflineFallback = useOfflineFallback,
    )
    if (displayRes.source == FxResolutionSource.OFFLINE_FALLBACK) fallbackUsed = true

    val validPersonal = personal.filter {
        it.deletedAt == null && (it.source == "personal" || it.source == CombinedFinance.SOURCE_SHARED)
    }
    val rangeEntries = validPersonal.filter { entry ->
        val day = entry.date.take(10)
        day in startStr..endStr && !isTransfer(entry)
    }

    var incomeUsd = 0.0
    var expensesUsd = 0.0
    for (entry in rangeEntries) {
        val usd = usdOf(entry.amount, entry.currency, entry.fxRateToUsd)
        if (usd == null) {
            unconverted++
            continue
        }
        if (entry.direction == "in") incomeUsd += usd else expensesUsd += usd
    }
    incomeUsd = OfflineFxResolver.roundCents(incomeUsd)
    expensesUsd = OfflineFxResolver.roundCents(expensesUsd)
    val netUsd = OfflineFxResolver.roundCents(incomeUsd - expensesUsd)
    val savingsRate = if (incomeUsd > 0.0) (incomeUsd - expensesUsd) / incomeUsd * 100.0 else 0.0

    // Multi-month trend covering the selected range.
    val months = mutableListOf<YearMonth>()
    var cursor = YearMonth.from(start)
    val lastMonth = YearMonth.from(end)
    while (!cursor.isAfter(lastMonth)) {
        months.add(cursor)
        cursor = cursor.plusMonths(1)
    }
    val monthly = months.map(::monthPoint).toMutableList()
    val monthIndex = monthly.withIndex().associate { (index, point) -> point.prefix to index }
    for (entry in rangeEntries) {
        val idx = monthIndex[entry.date.take(7)] ?: continue
        val usd = usdOf(entry.amount, entry.currency, entry.fxRateToUsd) ?: continue
        val point = monthly[idx]
        monthly[idx] = if (entry.direction == "in") {
            point.copy(income = point.income + usd)
        } else {
            point.copy(expenses = point.expenses + usd)
        }
    }
    val roundedMonthly = monthly.map {
        it.copy(
            income = OfflineFxResolver.roundCents(it.income),
            expenses = OfflineFxResolver.roundCents(it.expenses),
        )
    }

    val categoryNames = categories.associate { it.id to it.name }
    val accountNames = accounts.associate { it.id to it.name }
    val categoryTotals = LinkedHashMap<String, Triple<String, Double, Int>>()
    val accountTotals = LinkedHashMap<String, Triple<String, Double, Int>>()
    for (entry in rangeEntries.filter { it.direction == "out" }) {
        val usd = usdOf(entry.amount, entry.currency, entry.fxRateToUsd) ?: continue
        val categoryKey = entry.categoryId?.takeIf { it.isNotBlank() }
            ?: if (entry.source == CombinedFinance.SOURCE_SHARED) "__shared__" else "__uncategorized__"
        val categoryName = when {
            entry.categoryId != null -> categoryNames[entry.categoryId] ?: "Uncategorized"
            entry.source == CombinedFinance.SOURCE_SHARED -> "Shared"
            else -> "Uncategorized"
        }
        val cat = categoryTotals[categoryKey]
        categoryTotals[categoryKey] = Triple(
            categoryName,
            (cat?.second ?: 0.0) + usd,
            (cat?.third ?: 0) + 1,
        )
        val accountKey = entry.accountId?.takeIf { it.isNotBlank() } ?: "__unspecified__"
        val accountName = entry.accountId?.let { accountNames[it] } ?: "Unspecified"
        val acc = accountTotals[accountKey]
        accountTotals[accountKey] = Triple(
            accountName,
            (acc?.second ?: 0.0) + usd,
            (acc?.third ?: 0) + 1,
        )
    }
    val byCategory = categoryTotals.map { (id, value) ->
        AnalyticsBreakdown(
            id = id.takeUnless { it.startsWith("__") },
            name = value.first,
            amountUsd = OfflineFxResolver.roundCents(value.second),
            count = value.third,
        )
    }.sortedByDescending { it.amountUsd }
    val byAccount = accountTotals.map { (id, value) ->
        AnalyticsBreakdown(
            id = id.takeUnless { it.startsWith("__") },
            name = value.first,
            amountUsd = OfflineFxResolver.roundCents(value.second),
            count = value.third,
        )
    }.sortedByDescending { it.amountUsd }

    // Group analytics for the signed-in member within the selected range.
    val groupsById = groups.filter { it.deletedAt == null }.associateBy { it.id }
    val sharesByExpense = shares.filter { it.userId == userId }.groupBy { it.splitExpenseId }
    val groupAcc = LinkedHashMap<String, GroupAccumulator>()
    for (expense in expenses) {
        if (expense.deletedAt != null) continue
        val day = expense.date.take(10)
        if (day !in startStr..endStr) continue
        val group = groupsById[expense.groupId] ?: continue
        val myShares = sharesByExpense[expense.id].orEmpty()
        val shareRaw = if (myShares.isNotEmpty()) myShares.sumOf { it.shareAmount }
        else if (expense.payerUserId == userId) expense.amount else 0.0
        val paidRows = myShares.sumOf { it.paidAmount }
        val paidRaw = if (paidRows > 0.0) paidRows
        else if (expense.payerUserId == userId) expense.amount else 0.0
        if (shareRaw <= 0.0 && paidRaw <= 0.0) continue
        val shareUsd = usdOf(shareRaw, expense.currency, expense.fxRateToUsd)
        val paidUsd = usdOf(paidRaw, expense.currency, expense.fxRateToUsd)
        if (shareUsd == null || paidUsd == null) {
            unconverted++
            continue
        }
        val acc = groupAcc.getOrPut(group.id) { GroupAccumulator(group.id, group.name) }
        acc.share += shareUsd
        acc.paid += paidUsd
        acc.count += 1
    }
    for (settlement in settlements) {
        if (settlement.deletedAt != null) continue
        val day = settlement.date.take(10)
        if (day !in startStr..endStr) continue
        if (settlement.toUserId != userId && settlement.fromUserId != userId) continue
        val group = groupsById[settlement.groupId] ?: continue
        val usd = usdOf(settlement.amount, settlement.currency, null)
        if (usd == null) {
            unconverted++
            continue
        }
        val acc = groupAcc.getOrPut(group.id) { GroupAccumulator(group.id, group.name) }
        if (settlement.toUserId == userId) acc.settlementNet += usd
        if (settlement.fromUserId == userId) acc.settlementNet -= usd
    }
    val groupSummaries = groupAcc.values.map { acc ->
        GroupAnalyticsSummary(
            groupId = acc.groupId,
            name = acc.name,
            yourShareUsd = OfflineFxResolver.roundCents(acc.share),
            youPaidUsd = OfflineFxResolver.roundCents(acc.paid),
            settlementNetUsd = OfflineFxResolver.roundCents(acc.settlementNet),
            expenseCount = acc.count,
        )
    }.sortedByDescending { it.yourShareUsd + it.youPaidUsd }

    // Simple outlook: average daily income/expense across the 90 days ending at
    // the range end (clamped to today so future ranges do not invent activity).
    val baseEnd = minOf(end, today)
    val baseStart = baseEnd.minusDays(89)
    var baseIncome = 0.0
    var baseExpenses = 0.0
    for (entry in validPersonal) {
        val day = runCatching { LocalDate.parse(entry.date.take(10)) }.getOrNull() ?: continue
        if (day < baseStart || day > baseEnd || isTransfer(entry)) continue
        val usd = usdOf(entry.amount, entry.currency, entry.fxRateToUsd) ?: continue
        if (entry.direction == "in") baseIncome += usd else baseExpenses += usd
    }
    val basedOnDays = (ChronoUnit.DAYS.between(baseStart, baseEnd).toInt() + 1).coerceAtLeast(1)
    val forecast30 = forecastSummary(baseIncome, baseExpenses, basedOnDays, 30)
    val forecast90 = forecastSummary(baseIncome, baseExpenses, basedOnDays, 90)

    return AdvancedAnalyticsResult(
        rangeStart = startStr,
        rangeEnd = endStr,
        incomeUsd = incomeUsd,
        expensesUsd = expensesUsd,
        netUsd = netUsd,
        savingsRate = savingsRate,
        monthly = roundedMonthly,
        byCategory = byCategory,
        byAccount = byAccount,
        groups = groupSummaries,
        forecast30 = forecast30,
        forecast90 = forecast90,
        unconverted = unconverted,
        transfers = validPersonal.count(::isTransfer),
        displayCurrency = displayRes.currency,
        displayRate = displayRes.displayRate,
        usedOfflineFallback = fallbackUsed,
        displayRateUnresolved = !displayRes.resolved,
    )
}

private data class GroupAccumulator(
    val groupId: String,
    val name: String,
    var share: Double = 0.0,
    var paid: Double = 0.0,
    var settlementNet: Double = 0.0,
    var count: Int = 0,
)

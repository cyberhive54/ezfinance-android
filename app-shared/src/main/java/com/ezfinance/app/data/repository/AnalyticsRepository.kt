package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.BudgetRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.SubscriptionRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.toLedgerEntry
import com.ezfinance.app.domain.BalanceEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.floor

@Serializable
data class MonthlyPoint(
    val month: String,
    val prefix: String,
    val income: Double,
    val expenses: Double,
)

data class Bucket(val name: String, val value: Double)

data class AnalyticsResult(
    val monthly: List<MonthlyPoint>,
    val byCategory: List<Bucket>,
    val byAccount: List<Bucket>,
    val transfers: Int,
    val availableYears: List<Int> = emptyList(),
    val unconverted: Int = 0,
)

/**
 * Semantic palette roles, not colors: the UI resolves each name against the
 * current Material scheme so AMOLED/theme changes repaint every chart at once.
 */
object AnalyticsTokens {
    const val INCOME = "accent"
    const val EXPENSES = "chartSecondary"
    const val ACCOUNT_BAR = "chartSecondary"
    const val GRID = "border"
    const val AXIS = "textMuted"
    val ORDER = listOf("accent", "chartSecondary", "success", "warning", "destructive", "accentStrong", "textMuted")
}

private fun roundCents(value: Double): Double = floor(value * 100.0 + 0.5) / 100.0

fun isTransfer(entry: TransactionRow): Boolean =
    entry.transferPairId != null || (entry.metadata["transfer"] as? JsonPrimitive)?.booleanOrNull == true

/** Missing or non-positive snapshots are absence, never a 1:1 guess. */
private fun usdValue(entry: TransactionRow): Double? {
    if (entry.currency == "USD") return entry.amount
    val rate = entry.fxRateToUsd.takeIf { it > 0.0 } ?: return null
    return entry.amount * rate
}

private fun emptyMonth(anchor: LocalDate, offset: Int): MonthlyPoint {
    val month = anchor.withDayOfMonth(1).minusMonths(offset.toLong())
    return MonthlyPoint(
        month = month.month.getDisplayName(TextStyle.SHORT, Locale.US),
        prefix = month.toString().take(7),
        income = 0.0,
        expenses = 0.0,
    )
}

/** Web parity: six months ending at the anchor; buckets use only the anchor month. */
fun buildAnalytics(
    entries: List<TransactionRow>,
    categories: List<CategoryRow> = emptyList(),
    accounts: List<AccountRow> = emptyList(),
    anchor: LocalDate,
): AnalyticsResult {
    val valid = entries.filter { it.deletedAt == null && it.source == "personal" }
    val monthly = (5 downTo 0).map { offset -> emptyMonth(anchor, offset) }.toMutableList()

    for (entry in valid) {
        if (isTransfer(entry)) continue
        val prefix = entry.date.take(7)
        val point = monthly.firstOrNull { it.prefix == prefix } ?: continue
        val value = usdValue(entry) ?: continue
        val index = monthly.indexOf(point)
        monthly[index] = if (entry.direction == "in") {
            point.copy(income = point.income + value)
        } else {
            point.copy(expenses = point.expenses + value)
        }
    }
    val rounded = monthly.map { it.copy(income = roundCents(it.income), expenses = roundCents(it.expenses)) }

    val anchorPrefix = anchor.withDayOfMonth(1).toString().take(7)
    val anchorMonthOut = valid.filter {
        it.date.startsWith(anchorPrefix) && it.direction == "out" && !isTransfer(it)
    }
    val categoryNames = categories.associate { it.id to it.name }
    val accountNames = accounts.associate { it.id to it.name }

    fun sumBy(nameFor: (TransactionRow) -> String): List<Bucket> {
        val totals = LinkedHashMap<String, Double>()
        for (entry in anchorMonthOut) {
            val value = usdValue(entry) ?: continue
            val name = nameFor(entry)
            totals[name] = (totals[name] ?: 0.0) + value
        }
        return totals.map { (name, total) -> Bucket(name, roundCents(total)) }.sortedByDescending { it.value }
    }

    return AnalyticsResult(
        monthly = rounded,
        byCategory = sumBy { categoryNames[it.categoryId] ?: "Uncategorized" },
        byAccount = sumBy { accountNames[it.accountId] ?: "Unspecified" },
        transfers = valid.count(::isTransfer),
        availableYears = valid.mapNotNull { it.date.take(4).toIntOrNull() }.filter { it > 0 }.distinct().sorted(),
        unconverted = valid.count { !isTransfer(it) && usdValue(it) == null },
    )
}

/** Web presentation math: null baseline is absence, not +100%; denominator is absolute. */
fun analyticsPercentChange(current: Double, previous: Double?): Double? {
    if (previous == null || previous == 0.0) return null
    val change = ((current - previous) / kotlin.math.abs(previous)) * 100.0
    return if (change.isNaN() || change.isInfinite()) null else change
}

/** Category chart slices: top six plus a positive remainder bucket. */
fun categorySlices(rows: List<Bucket>): List<Bucket> {
    val top = rows.take(6)
    val other = rows.drop(6).sumOf { it.value }
    return if (other > 0) top + Bucket("Other", roundCents(other)) else top
}

@Serializable
data class WeekBucket(
    val index: Int,
    val startDay: Int,
    val endDay: Int,
    val incomeUsd: Double,
    val expensesUsd: Double,
)

@Serializable
data class CategorySpend(
    val categoryId: String?,
    val name: String,
    val amountUsd: Double,
    val count: Int,
)

@Serializable
data class BudgetHealthItem(
    val id: String,
    val name: String,
    val currency: String,
    val spent: Double,
    val limit: Double,
    val percent: Double,
)

@Serializable
data class BudgetHealthSummary(
    val activeCount: Int,
    val overBudgetCount: Int,
    val nearLimitCount: Int,
    val onTrackCount: Int,
    val totalLimitUsd: Double,
    val totalSpentUsd: Double,
    val unconvertedCount: Int = 0,
    val topBudgets: List<BudgetHealthItem> = emptyList(),
)

@Serializable
data class WalletCurrencySummary(
    val currency: String,
    val walletCount: Int,
    val nativeBalance: Double,
    val convertedUsd: Double?,
    val usedOfflineFallback: Boolean = false,
)

@Serializable
data class SubscriptionBurnSummary(
    val activeCount: Int,
    val dueSoonCount: Int,
    val overdueCount: Int,
    val monthlyBurnUsd: Double,
    val yearlyBurnUsd: Double,
    val unconvertedCount: Int = 0,
    val byCurrencyMonthly: Map<String, Double> = emptyMap(),
)

/** Compact cross-module analytics (step 36): USD-based internals; the UI
 *  multiplies by [displayRate] to render in [displayCurrency]. */
@Serializable
data class AnalyticsCompactResult(
    val month: String,
    val incomeUsd: Double,
    val expensesUsd: Double,
    val savingsRate: Double,
    val dIncome: Double?,
    val dExpenses: Double?,
    val dSavingsRatePp: Double?,
    val weeks: List<WeekBucket>,
    val avgSpendPerDayUsd: Double,
    val categories: List<CategorySpend>,
    val ledgerGaveUsd: Double,
    val ledgerGotUsd: Double,
    val owedUsd: Double,
    val oweUsd: Double,
    val groupShareUsd: Double,
    val groupSettlementsNetUsd: Double,
    val unconverted: Int,
    val transfers: Int,
    val displayCurrency: String,
    val displayRate: Double,
    val monthlyTrend: List<MonthlyPoint> = emptyList(),
    val budgetHealth: BudgetHealthSummary? = null,
    val walletNetWorth: List<WalletCurrencySummary> = emptyList(),
    val totalNetWorthUsd: Double = 0.0,
    val netWorthUnconverted: Int = 0,
    val subscriptionBurn: SubscriptionBurnSummary? = null,
    val usedOfflineFxFallback: Boolean = false,
    val fallbackConvertedCount: Int = 0,
    val displayRateFromFallback: Boolean = false,
    val displayRateUnresolved: Boolean = false,
    val availableCurrencies: List<String> = emptyList(),
)

/**
 * Compact builder (step 36): personal in/out + weekly buckets + category
 * counts, ledger gave/got + outstanding, groups share/settlements — all in
 * USD via stored snapshots or the latest cached rates, never a guessed 1:1
 * (unconverted rows are excluded and counted).
 */
fun buildCompactAnalytics(
    personal: List<TransactionRow>,
    ledger: List<TransactionRow>,
    categories: List<CategoryRow>,
    groups: List<GroupRow>,
    expenses: List<SplitExpenseRow>,
    shares: List<SplitShareRow>,
    settlements: List<SettlementRow>,
    rates: List<ExchangeRateRow>,
    userId: String,
    month: YearMonth,
    today: LocalDate,
    displayCurrency: String,
    accounts: List<AccountRow> = emptyList(),
    budgets: List<BudgetRow> = emptyList(),
    subscriptions: List<SubscriptionRow> = emptyList(),
    useOfflineFallback: Boolean = false,
): AnalyticsCompactResult {
    var fallbackConvertedCount = 0

    fun usdResolution(amount: Double, currency: String, entryFx: Double?): Pair<Double?, Boolean> {
        val res = OfflineFxResolver.resolveToUsd(
            currency = currency,
            entryFx = entryFx,
            rates = rates,
            asOfDate = null,
            useOfflineFallback = useOfflineFallback,
        )
        val rate = res.rateToUsd ?: return null to false
        return (amount * rate) to (res.source == FxResolutionSource.OFFLINE_FALLBACK)
    }

    fun usdOf(amount: Double, currency: String, entryFx: Double?): Double? =
        usdResolution(amount, currency, entryFx).first

    val displayRes = OfflineFxResolver.resolveDisplayCurrency(
        requestedCurrency = displayCurrency,
        rates = rates,
        useOfflineFallback = useOfflineFallback,
    )
    val resolvedCurrency = displayRes.currency
    val resolvedRate = displayRes.displayRate
    val displayRateFromFallback = displayRes.source == FxResolutionSource.OFFLINE_FALLBACK
    val displayRateUnresolved = !displayRes.resolved

    val monthStart = month.atDay(1).toString()
    val monthEnd = month.atEndOfMonth().toString()
    val prevMonth = month.minusMonths(1)
    val prevStart = prevMonth.atDay(1).toString()
    val prevEnd = prevMonth.atEndOfMonth().toString()

    val validPersonal = personal.filter {
        it.deletedAt == null && (it.source == "personal" || it.source == CombinedFinance.SOURCE_SHARED)
    }
    fun convertedIn(start: String, end: String, direction: String): Double =
        validPersonal.filter {
            it.date in start..end && it.direction == direction && !isTransfer(it)
        }.sumOf { usdOf(it.amount, it.currency, it.fxRateToUsd) ?: 0.0 }
    val incomeUsd = roundCents(convertedIn(monthStart, monthEnd, "in"))
    val expensesUsd = roundCents(convertedIn(monthStart, monthEnd, "out"))
    val prevIncome = convertedIn(prevStart, prevEnd, "in")
    val prevExpenses = convertedIn(prevStart, prevEnd, "out")
    val savingsRate = if (incomeUsd > 0) (incomeUsd - expensesUsd) / incomeUsd * 100.0 else 0.0
    val prevRate = if (prevIncome > 0) (prevIncome - prevExpenses) / prevIncome * 100.0 else null

    val monthEntries = validPersonal.filter { it.date in monthStart..monthEnd && !isTransfer(it) }
    var unconverted = 0
    for (entry in monthEntries) {
        val (usd, usedFallback) = usdResolution(entry.amount, entry.currency, entry.fxRateToUsd)
        if (usd == null) unconverted++
        else if (usedFallback) fallbackConvertedCount++
    }
    val transfers = validPersonal.count(::isTransfer)

    // 6-month income vs expense bar trend ending at selected month.
    val trendAnchor = month.atDay(1)
    val trendBuckets = (5 downTo 0).map { offset -> emptyMonth(trendAnchor, offset) }.toMutableList()
    for (entry in validPersonal) {
        if (isTransfer(entry)) continue
        val prefix = entry.date.take(7)
        val idx = trendBuckets.indexOfFirst { it.prefix == prefix }
        if (idx < 0) continue
        val usd = usdOf(entry.amount, entry.currency, entry.fxRateToUsd) ?: continue
        val bucket = trendBuckets[idx]
        trendBuckets[idx] = if (entry.direction == "in") {
            bucket.copy(income = bucket.income + usd)
        } else {
            bucket.copy(expenses = bucket.expenses + usd)
        }
    }
    val monthlyTrend = trendBuckets.map {
        it.copy(income = roundCents(it.income), expenses = roundCents(it.expenses))
    }

    val spans = listOf(1 to 7, 8 to 14, 15 to 21, 22 to 28, 29 to month.lengthOfMonth())
    val weeks = spans.mapIndexed { index, (startDay, endDay) ->
        val inSpan = monthEntries.filter { it.date.takeLast(2).toIntOrNull() in startDay..endDay }
        WeekBucket(
            index = index,
            startDay = startDay,
            endDay = endDay,
            incomeUsd = roundCents(inSpan.filter { it.direction == "in" }.sumOf { usdOf(it.amount, it.currency, it.fxRateToUsd) ?: 0.0 }),
            expensesUsd = roundCents(inSpan.filter { it.direction == "out" }.sumOf { usdOf(it.amount, it.currency, it.fxRateToUsd) ?: 0.0 }),
        )
    }
    val daysElapsed = if (month == YearMonth.from(today)) today.dayOfMonth.coerceAtLeast(1) else month.lengthOfMonth()
    val avgSpendPerDayUsd = if (daysElapsed > 0) expensesUsd / daysElapsed else 0.0

    val categoryNames = categories.associate { it.id to it.name }
    val catTotals = LinkedHashMap<Pair<String?, Boolean>, Pair<Double, Int>>()
    for (entry in monthEntries.filter { it.direction == "out" }) {
        val usd = usdOf(entry.amount, entry.currency, entry.fxRateToUsd) ?: continue
        val key = entry.categoryId to (entry.source == CombinedFinance.SOURCE_SHARED)
        val (sum, count) = catTotals[key] ?: (0.0 to 0)
        catTotals[key] = (sum + usd) to (count + 1)
    }
    val catRows = catTotals.map { (key, pair) ->
        val id = key.first
        val name = when {
            id != null -> categoryNames[id] ?: "Uncategorized"
            key.second -> "Shared"
            else -> "Uncategorized"
        }
        CategorySpend(id, name, roundCents(pair.first), pair.second)
    }.sortedByDescending { it.amountUsd }
    val categorySpends = if (catRows.size > 8) {
        val rest = catRows.drop(8)
        catRows.take(8) + CategorySpend(null, "Other", roundCents(rest.sumOf { it.amountUsd }), rest.sumOf { it.count })
    } else {
        catRows
    }

    val validLedger = ledger.filter { it.deletedAt == null && it.source == "ledger" }
    fun ledgerUsdInMonth(direction: String): Double =
        validLedger.filter { it.date in monthStart..monthEnd && it.direction == direction }
            .sumOf { usdOf(it.amount, it.currency, it.fxRateToUsd) ?: 0.0 }
    val ledgerGaveUsd = roundCents(ledgerUsdInMonth("in"))
    val ledgerGotUsd = roundCents(ledgerUsdInMonth("out"))
    var owedUsd = 0.0
    var oweUsd = 0.0
    val domainLedger = validLedger.filter { it.date <= monthEnd }.map { it.toLedgerEntry() }
    for (contactId in domainLedger.mapNotNull { it.contactId }.distinct()) {
        // Audit H4: net per currency before USD conversion, never blended.
        for ((currency, rows) in domainLedger.filter { it.contactId == contactId }.groupBy { it.currency }) {
            val net = BalanceEngine.computeContactBalance(rows, contactId)
            if (kotlin.math.abs(net) < 0.01) continue
            val (converted, usedFallback) = usdResolution(kotlin.math.abs(net), currency, null)
            if (converted == null) {
                unconverted++
                continue
            }
            if (usedFallback) fallbackConvertedCount++
            if (net > 0) owedUsd += converted else oweUsd += converted
        }
    }

    val monthExpenseIds = expenses.filter { it.deletedAt == null && it.date in monthStart..monthEnd }.map { it.id }.toSet()
    val expenseFx = expenses.associate { it.id to it.fxRateToUsd }
    val groupShareUsd = roundCents(
        shares.filter { it.userId == userId && it.splitExpenseId in monthExpenseIds }
            .sumOf { share ->
                val (usd, usedFallback) = usdResolution(share.shareAmount, share.currency, expenseFx[share.splitExpenseId])
                if (usd == null) unconverted++ else if (usedFallback) fallbackConvertedCount++
                usd ?: 0.0
            },
    )
    var settlementsNetUsd = 0.0
    for (settlement in settlements.filter { it.date in monthStart..monthEnd }) {
        val (usd, usedFallback) = usdResolution(settlement.amount, settlement.currency, null)
        if (usd == null) {
            unconverted++
            continue
        }
        if (usedFallback) fallbackConvertedCount++
        when (settlement.toUserId) {
            userId -> settlementsNetUsd += usd
        }
        when (settlement.fromUserId) {
            userId -> settlementsNetUsd -= usd
        }
    }

    // Active budget health summary for anchor month/date.
    val budgetAnchorDate = if (month == YearMonth.from(today)) today.toString() else monthEnd
    val activeBudgets = budgets.filter { it.isActive && it.deletedAt == null }
    val budgetHealth = if (activeBudgets.isEmpty()) {
        null
    } else {
        var overCount = 0
        var nearCount = 0
        var okCount = 0
        var totalLimitUsd = 0.0
        var totalSpentUsd = 0.0
        var budgetUnconverted = 0
        val healthItems = activeBudgets.map { budget ->
            val matched = matchingBudgetEntries(budget, personal, budgetAnchorDate)
            val budgetRateRes = OfflineFxResolver.resolveToUsd(
                currency = budget.currency,
                entryFx = latestSnapshotRateToUsd(personal, budget.currency),
                rates = rates,
                useOfflineFallback = useOfflineFallback,
            )
            val allSameCurrency = matched.isNotEmpty() && matched.all { it.currency.equals(budget.currency, ignoreCase = true) }
            val spentInBudgetCurrency = if (allSameCurrency) {
                matched.sumOf { it.amount }
            } else {
                val matchedUsd = matched.sumOf { entry ->
                    val (u, fb) = usdResolution(entry.amount, entry.currency, entry.fxRateToUsd)
                    if (fb) fallbackConvertedCount++
                    u ?: 0.0
                }
                val bRate = budgetRateRes.rateToUsd
                if (bRate != null && bRate > 0.0) matchedUsd / bRate else matchedUsd
            }
            val pct = if (budget.amount > 0.0) (spentInBudgetCurrency / budget.amount) * 100.0 else 0.0
            when {
                pct > 100.0 -> overCount++
                pct >= 85.0 -> nearCount++
                else -> okCount++
            }
            val bRate = budgetRateRes.rateToUsd
            if (bRate != null && bRate > 0.0) {
                if (budgetRateRes.source == FxResolutionSource.OFFLINE_FALLBACK) fallbackConvertedCount++
                totalLimitUsd += budget.amount * bRate
                totalSpentUsd += spentInBudgetCurrency * bRate
            } else {
                budgetUnconverted++
            }
            BudgetHealthItem(
                id = budget.id,
                name = budget.name,
                currency = budget.currency,
                spent = roundCents(spentInBudgetCurrency),
                limit = roundCents(budget.amount),
                percent = pct,
            )
        }.sortedByDescending { it.percent }.take(4)

        BudgetHealthSummary(
            activeCount = activeBudgets.size,
            overBudgetCount = overCount,
            nearLimitCount = nearCount,
            onTrackCount = okCount,
            totalLimitUsd = roundCents(totalLimitUsd),
            totalSpentUsd = roundCents(totalSpentUsd),
            unconvertedCount = budgetUnconverted,
            topBudgets = healthItems,
        )
    }

    // Net worth breakdown by wallet currency (as of monthEnd).
    val asOfDomainEntries = personal.filter { it.deletedAt == null && it.date <= monthEnd }.map { it.toLedgerEntry() }
    val activeWallets = accounts.filter { it.isActive }
    val walletGroups = activeWallets.groupBy { it.currency.uppercase() }
    var totalNetWorthUsd = 0.0
    var netWorthUnconverted = 0
    val walletNetWorth = walletGroups.map { (currency, walletsInCur) ->
        val curEntries = asOfDomainEntries.filter { it.currency.equals(currency, ignoreCase = true) }
        val nativeSum = roundCents(
            walletsInCur.sumOf { wallet ->
                BalanceEngine.computeAccountBalance(curEntries, wallet.id, wallet.openingBalance)
            },
        )
        val (usdVal, usedFallback) = usdResolution(
            nativeSum,
            currency,
            latestSnapshotRateToUsd(personal, currency),
        )
        if (usdVal == null) {
            netWorthUnconverted++
        } else {
            totalNetWorthUsd += usdVal
            if (usedFallback) fallbackConvertedCount++
        }
        WalletCurrencySummary(
            currency = currency,
            walletCount = walletsInCur.size,
            nativeBalance = nativeSum,
            convertedUsd = usdVal?.let(::roundCents),
            usedOfflineFallback = usedFallback,
        )
    }.sortedByDescending { kotlin.math.abs(it.convertedUsd ?: it.nativeBalance) }

    // Subscriptions monthly & yearly burn summary.
    val activeSubs = subscriptions.filter { it.status == "active" }
    val subscriptionBurn = if (activeSubs.isEmpty()) {
        null
    } else {
        var monthlyBurnUsd = 0.0
        var yearlyBurnUsd = 0.0
        var subsUnconverted = 0
        var dueSoon = 0
        var overdue = 0
        val byCurrencyMonthly = LinkedHashMap<String, Double>()
        for (sub in activeSubs) {
            val days = daysUntilRenewal(sub.nextRenewalDate, today)
            if (days < 0) overdue++ else if (days <= 7L) dueSoon++
            val monthly = monthlyEquivalent(sub.amount, sub.billingCycle)
            val yearly = yearlyEquivalent(sub.amount, sub.billingCycle)
            byCurrencyMonthly[sub.currency] = roundCents((byCurrencyMonthly[sub.currency] ?: 0.0) + monthly)
            val snapFx = latestSnapshotRateToUsd(personal, sub.currency)
            val (mUsd, mFb) = usdResolution(monthly, sub.currency, snapFx)
            val (yUsd, _) = usdResolution(yearly, sub.currency, snapFx)
            if (mUsd == null || yUsd == null) {
                subsUnconverted++
            } else {
                monthlyBurnUsd += mUsd
                yearlyBurnUsd += yUsd
                if (mFb) fallbackConvertedCount++
            }
        }
        SubscriptionBurnSummary(
            activeCount = activeSubs.size,
            dueSoonCount = dueSoon,
            overdueCount = overdue,
            monthlyBurnUsd = roundCents(monthlyBurnUsd),
            yearlyBurnUsd = roundCents(yearlyBurnUsd),
            unconvertedCount = subsUnconverted,
            byCurrencyMonthly = byCurrencyMonthly,
        )
    }

    val availableCurrencies = buildCurrencyOptions(
        defaultCurrency = displayCurrency,
        walletCurrencies = activeWallets.map { it.currency },
        extraCurrencies = personal.map { it.currency } + activeSubs.map { it.currency },
    )

    return AnalyticsCompactResult(
        month = month.toString(),
        incomeUsd = incomeUsd,
        expensesUsd = expensesUsd,
        savingsRate = savingsRate,
        dIncome = analyticsPercentChange(incomeUsd, prevIncome),
        dExpenses = analyticsPercentChange(expensesUsd, prevExpenses),
        dSavingsRatePp = prevRate?.let { savingsRate - it },
        weeks = weeks,
        avgSpendPerDayUsd = avgSpendPerDayUsd,
        categories = categorySpends,
        ledgerGaveUsd = ledgerGaveUsd,
        ledgerGotUsd = ledgerGotUsd,
        owedUsd = roundCents(owedUsd),
        oweUsd = roundCents(oweUsd),
        groupShareUsd = groupShareUsd,
        groupSettlementsNetUsd = roundCents(settlementsNetUsd),
        unconverted = unconverted,
        transfers = transfers,
        displayCurrency = resolvedCurrency,
        displayRate = resolvedRate,
        monthlyTrend = monthlyTrend,
        budgetHealth = budgetHealth,
        walletNetWorth = walletNetWorth,
        totalNetWorthUsd = roundCents(totalNetWorthUsd),
        netWorthUnconverted = netWorthUnconverted,
        subscriptionBurn = subscriptionBurn,
        usedOfflineFxFallback = fallbackConvertedCount > 0 || displayRateFromFallback,
        fallbackConvertedCount = fallbackConvertedCount,
        displayRateFromFallback = displayRateFromFallback,
        displayRateUnresolved = displayRateUnresolved,
        availableCurrencies = availableCurrencies,
    )
}

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface AnalyticsDataSource {
    suspend fun listEntries(userId: String): List<TransactionRow>
    suspend fun listCategories(userId: String): List<CategoryRow>
    suspend fun listAccounts(userId: String): List<AccountRow>
    suspend fun listLedgerEntries(userId: String): List<TransactionRow>
    suspend fun listGroups(): List<GroupRow>
    suspend fun listExpenses(groupIds: List<String>): List<SplitExpenseRow>
    suspend fun listShares(groupIds: List<String>): List<SplitShareRow>
    suspend fun listSettlements(groupIds: List<String>): List<SettlementRow>
    suspend fun listRates(userId: String): List<ExchangeRateRow>
    suspend fun listBudgets(userId: String): List<BudgetRow> = emptyList()
    suspend fun listSubscriptions(userId: String): List<SubscriptionRow> = emptyList()
}

/** Read-only: analytics never writes a row. */
class AnalyticsRepository(
    private val source: AnalyticsDataSource = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
        com.ezfinance.app.data.local.OfflineRuntime.analyticsDataSource()
    } else { com.ezfinance.app.data.local.OfflineRuntime.uninitializedDataSource() },
    private val userIdProvider: () -> String = {
        com.ezfinance.app.data.local.OfflineRuntime.resolveUserId("Sign in to view analytics")
    },
    private val anchorProvider: () -> LocalDate = { LocalDate.now().withDayOfMonth(1) },
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
) {
    suspend fun load(anchor: LocalDate? = null): Result<AnalyticsResult> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "analytics:$uid:$anchor") { loadUncached(anchor) }
    }

    suspend fun loadCompact(month: YearMonth, displayCurrency: String): Result<AnalyticsCompactResult> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "analytic:$uid:$month:${displayCurrency.uppercase()}") {
            loadCompactUncached(month, displayCurrency)
        }
    }

    suspend fun loadAdvanced(
        start: java.time.LocalDate,
        end: java.time.LocalDate,
        displayCurrency: String,
    ): Result<AdvancedAnalyticsResult> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "advanced:$uid:$start:$end:${displayCurrency.uppercase()}") {
            loadAdvancedUncached(start, end, displayCurrency)
        }
    }

    private suspend fun loadAdvancedUncached(
        start: java.time.LocalDate,
        end: java.time.LocalDate,
        displayCurrency: String,
    ): Result<AdvancedAnalyticsResult> = runCatching {
        val id = userIdProvider()
        val groups = source.listGroups()
        val groupIds = groups.map { it.id }
        val accounts = source.listAccounts(id)
        val basePersonal = source.listEntries(id)
        val combinedPersonal = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
            val data = CombinedFinance.loadGroupData(id)
            basePersonal +
                CombinedFinance.sharedSpendRows(id, data) +
                CombinedFinance.sharedCashRows(id, accounts, data)
        } else {
            basePersonal
        }
        buildAdvancedAnalytics(
            personal = combinedPersonal,
            categories = source.listCategories(id),
            accounts = accounts,
            groups = groups,
            expenses = source.listExpenses(groupIds),
            shares = source.listShares(groupIds),
            settlements = source.listSettlements(groupIds),
            rates = source.listRates(id),
            userId = id,
            rangeStart = start,
            rangeEnd = end,
            today = todayProvider(),
            displayCurrency = displayCurrency,
            useOfflineFallback = true,
        )
    }

    private suspend fun loadCompactUncached(month: YearMonth, displayCurrency: String): Result<AnalyticsCompactResult> = runCatching {
        val id = userIdProvider()
        val groups = source.listGroups()
        val groupIds = groups.map { it.id }
        val accounts = source.listAccounts(id)
        val basePersonal = source.listEntries(id)
        val combinedPersonal = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
            val data = CombinedFinance.loadGroupData(id)
            basePersonal +
                CombinedFinance.sharedSpendRows(id, data) +
                CombinedFinance.sharedCashRows(id, accounts, data)
        } else {
            basePersonal
        }
        buildCompactAnalytics(
            personal = combinedPersonal,
            ledger = source.listLedgerEntries(id),
            categories = source.listCategories(id),
            groups = groups,
            expenses = source.listExpenses(groupIds),
            shares = source.listShares(groupIds),
            settlements = source.listSettlements(groupIds),
            rates = source.listRates(id),
            userId = id,
            month = month,
            today = todayProvider(),
            displayCurrency = displayCurrency,
            accounts = accounts,
            budgets = runCatching { source.listBudgets(id) }.getOrDefault(emptyList()),
            subscriptions = runCatching { source.listSubscriptions(id) }.getOrDefault(emptyList()),
            useOfflineFallback = true,
        )
    }

    private suspend fun loadUncached(anchor: LocalDate? = null): Result<AnalyticsResult> = runCatching {
        val id = userIdProvider()
        buildAnalytics(source.listEntries(id), source.listCategories(id), source.listAccounts(id), anchor ?: anchorProvider())
    }
}

package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.common.resolveDateRange
import com.ezfinance.app.ui.feature.reports.CombinedRow
import com.ezfinance.app.ui.feature.reports.Convertible
import com.ezfinance.app.ui.feature.reports.ReportContactRow
import com.ezfinance.app.ui.feature.reports.ReportsSnapshot
import com.ezfinance.app.ui.feature.reports.convertRows
import com.ezfinance.app.ui.feature.reports.groupsRows
import com.ezfinance.app.ui.feature.reports.ledgerRows
import com.ezfinance.app.ui.feature.reports.personalRows
import java.time.LocalDate

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface ReportsDataSource {
    suspend fun personalEntries(userId: String): List<TransactionRow>
    suspend fun ledgerEntries(userId: String): List<TransactionRow>
    suspend fun categories(userId: String): List<CategoryRow>
    suspend fun contacts(userId: String): List<ReportContactRow>
    suspend fun groups(userId: String): List<GroupRow>
    suspend fun expenses(userId: String, groupIds: List<String>): List<SplitExpenseRow>
    suspend fun shares(userId: String, groupIds: List<String>): List<SplitShareRow> = emptyList()
    suspend fun settlements(userId: String, groupIds: List<String>): List<SettlementRow>
    suspend fun rates(userId: String): List<ExchangeRateRow>
}

/**
 * One unified Reports surface. Per-module totals stay side by side; only record
 * counts are added. A missing rate yields null, rendered as "Unconverted".
 */
class ReportsRepository(
    private val source: ReportsDataSource = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
        com.ezfinance.app.data.local.OfflineRuntime.reportsDataSource()
    } else { com.ezfinance.app.data.local.OfflineRuntime.uninitializedDataSource() },
    private val userIdProvider: () -> String = {
        com.ezfinance.app.data.local.OfflineRuntime.resolveUserId("Sign in to view reports")
    },
    private val todayProvider: () -> String = { LocalDate.now().toString() },
) {
    suspend fun load(
        preset: DatePreset,
        customFrom: String? = null,
        customTo: String? = null,
        displayCurrency: String = "USD",
    ): Result<ReportsSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "reports:$uid:$preset:$customFrom:$customTo:$displayCurrency") { loadUncached(preset, customFrom, customTo, displayCurrency) }
    }

    private suspend fun loadUncached(
        preset: DatePreset,
        customFrom: String? = null,
        customTo: String? = null,
        displayCurrency: String = "USD",
    ): Result<ReportsSnapshot> = runCatching {
        val userId = userIdProvider()
        val range = resolveDateRange(preset, todayProvider(), customFrom, customTo)
        val groups = source.groups(userId)
        val groupIds = groups.map { it.id }
        val rates = source.rates(userId)

        val personalEntries = source.personalEntries(userId)
        val ledgerEntries = source.ledgerEntries(userId)
        val groupExpenses = source.expenses(userId, groupIds)

        val personal = convertRows(
            personalRows(personalEntries, source.categories(userId), range),
            { Convertible(it.id, it.amount, it.currency, it.date, it.fxRateToUsd) },
            rates,
            displayCurrency,
            useOfflineFallback = true,
        )
        val ledger = convertRows(
            ledgerRows(ledgerEntries, source.contacts(userId), range),
            { Convertible(it.id, it.amount, it.currency, it.date, it.fxRateToUsd) },
            rates,
            displayCurrency,
            useOfflineFallback = true,
        )
        val groupData = groupsRows(
            groups,
            groupExpenses,
            source.settlements(userId, groupIds),
            range,
            shares = source.shares(userId, groupIds),
            userId = userId,
        )
        val groupsConverted = convertRows(
            groupData.rows,
            { Convertible(it.id, it.amount, it.currency, it.date, it.fxRateToUsd) },
            rates,
            displayCurrency,
            useOfflineFallback = true,
        )

        val combined = listOf(
            CombinedRow(
                key = "personal",
                module = "Personal finance",
                records = personal.items.size,
                detail = "Income and expenses",
                total = personal.total,
                href = "transactions",
                linkLabel = "View transactions",
            ),
            CombinedRow(
                key = "ledger",
                module = "Ledger",
                records = ledger.items.size + groupData.settlements,
                detail = "Money owed",
                total = ledger.total,
                href = "ledger",
                linkLabel = "View ledger",
            ),
            CombinedRow(
                key = "groups",
                module = "Groups",
                records = groupsConverted.items.size + groupData.settlements,
                detail = "Shared expenses",
                total = groupsConverted.total,
                href = "groups",
                linkLabel = "View groups",
            ),
        )

        val fallbackCount = personal.fallbackCount + ledger.fallbackCount + groupsConverted.fallbackCount
        val currencies = buildCurrencyOptions(
            defaultCurrency = displayCurrency,
            extraCurrencies = personalEntries.map { it.currency } +
                ledgerEntries.map { it.currency } +
                groupExpenses.map { it.currency },
        )

        ReportsSnapshot(
            personal = personal,
            ledger = ledger,
            groups = groupsConverted,
            combined = combined,
            unconverted = personal.unconverted + ledger.unconverted + groupsConverted.unconverted,
            displayCurrency = displayCurrency,
            fallbackConverted = fallbackCount,
            availableCurrencies = currencies,
        )
    }
}

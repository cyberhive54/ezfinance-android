package com.ezfinance.app.ui.feature.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.repository.AdvancedAnalyticsResult
import com.ezfinance.app.data.repository.AnalyticsCache
import com.ezfinance.app.data.repository.AnalyticsCompactResult
import com.ezfinance.app.data.repository.AnalyticsRepository
import com.ezfinance.app.data.repository.AnalyticsResult
import com.ezfinance.app.data.repository.SettingsRepository
import com.ezfinance.app.data.repository.analyticsPercentChange
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class AnalyticsKpis(
    val income: Double,
    val expenses: Double,
    val savingsRate: Double,
    val net: Double,
    val deltas: Map<String, Double?>,
)

/** A fall smaller than a tenth never rounds into a positive zero. */
fun formatDelta(change: Double?, unit: String = "%"): String? {
    if (change == null) return null
    val value = if (change < 0.0 && change > -0.05) -0.1 else change
    return "${if (value > 0) "+" else ""}${String.format(Locale.US, "%.1f", value)}$unit"
}

fun yearOptions(dataYears: List<Int>, anchorYear: Int, selectedYear: Int): List<Int> =
    (dataYears + anchorYear + selectedYear).distinct().sorted()

fun analyticsKpis(result: AnalyticsResult): AnalyticsKpis {
    val current = result.monthly.lastOrNull()
    val previous = result.monthly.dropLast(1).lastOrNull()
    val income = current?.income ?: 0.0
    val expenses = current?.expenses ?: 0.0
    val previousIncome = previous?.income ?: 0.0
    val previousExpenses = previous?.expenses ?: 0.0
    val rate = if (income > 0) (income - expenses) / income * 100.0 else 0.0
    val previousRate = if (previousIncome > 0) (previousIncome - previousExpenses) / previousIncome * 100.0 else 0.0
    return AnalyticsKpis(
        income = income,
        expenses = expenses,
        savingsRate = rate,
        net = income - expenses,
        deltas = mapOf(
            "income" to analyticsPercentChange(income, previousIncome),
            "expenses" to analyticsPercentChange(expenses, previousExpenses),
            "savingsRate" to analyticsPercentChange(rate, previousRate),
            "net" to analyticsPercentChange(income - expenses, previousIncome - previousExpenses),
        ),
    )
}

fun monthLabel(month: Int): String =
    Month.of(month).getDisplayName(TextStyle.FULL, Locale.US)

data class AnalyticsUiState(
    val result: AnalyticsCompactResult? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val month: YearMonth = YearMonth.now(),
    val requestedCurrency: String = "USD",
    val currencyOverride: String? = null,
    val isStale: Boolean = false,
    val refreshFailed: Boolean = false,
    val updatedLabel: String? = null,
    /** -1 = default week (current week for this month, else last bucket). */
    val trendWeek: Int = -1,
    val advanced: AdvancedAnalyticsResult? = null,
    val advancedStart: String = "",
    val advancedEnd: String = "",
    val advancedLoading: Boolean = false,
    val advancedRefreshing: Boolean = false,
    val advancedError: String? = null,
)

class AnalyticsViewModel(
    private val repository: AnalyticsRepository,
    private val cache: AnalyticsCache? = null,
    private val settingsRepository: SettingsRepository? = null,
    private val userIdProvider: () -> String = {
        if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) com.ezfinance.app.data.local.OfflineRuntime.activeUserId() else "anon"
    },
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        run {
            val today = todayProvider()
            AnalyticsUiState(
                month = YearMonth.from(today),
                advancedStart = today.minusDays(89).toString(),
                advancedEnd = today.toString(),
            )
        },
    )
    val uiState: StateFlow<AnalyticsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var advancedJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository?.formatPreferences?.collect { prefs ->
                val requested = (_uiState.value.currencyOverride ?: prefs.defaultCurrency).uppercase()
                val current = _uiState.value
                if (requested != current.requestedCurrency || (current.result == null && !current.isLoading)) {
                    _uiState.update { it.copy(requestedCurrency = requested) }
                    loadMonth(current.month, requested, forceRefresh = false)
                    loadAdvanced(forceRefresh = false)
                }
            }
        }
    }

    fun load() {
        loadMonth(_uiState.value.month, _uiState.value.requestedCurrency, forceRefresh = false)
        loadAdvanced(forceRefresh = false)
    }

    fun refresh() {
        loadMonth(_uiState.value.month, _uiState.value.requestedCurrency, forceRefresh = true)
        loadAdvanced(forceRefresh = true)
    }

    fun reloadAdvanced() = loadAdvanced(forceRefresh = true)

    fun setAdvancedRange(startIso: String, endIso: String) {
        val start = runCatching { LocalDate.parse(startIso.take(10)) }.getOrNull() ?: return
        val end = runCatching { LocalDate.parse(endIso.take(10)) }.getOrNull() ?: return
        val today = todayProvider()
        val lo = if (end < start) end else start
        val hi = if (end < start) start else end
        val clampedHi = if (hi > today) today else hi
        val clampedLo = if (lo > clampedHi) clampedHi else lo
        _uiState.update {
            it.copy(advancedStart = clampedLo.toString(), advancedEnd = clampedHi.toString())
        }
        loadAdvanced(forceRefresh = false)
    }

    fun selectMonth(month: YearMonth) {
        val clamped = clampMonth(month)
        if (clamped == _uiState.value.month) return
        _uiState.update { it.copy(trendWeek = -1) }
        loadMonth(clamped, _uiState.value.requestedCurrency, forceRefresh = false)
    }

    fun stepMonth(delta: Long) = selectMonth(_uiState.value.month.plusMonths(delta))

    fun selectCurrency(currency: String) {
        val requested = currency.uppercase()
        _uiState.update { it.copy(currencyOverride = requested, requestedCurrency = requested, trendWeek = -1) }
        loadMonth(_uiState.value.month, requested, forceRefresh = false)
        loadAdvanced(forceRefresh = false)
    }

    fun selectWeek(index: Int) = _uiState.update { it.copy(trendWeek = index) }

    private fun loadAdvanced(forceRefresh: Boolean) {
        val current = _uiState.value
        val startStr = current.advancedStart.ifBlank { todayProvider().minusDays(89).toString() }
        val endStr = current.advancedEnd.ifBlank { todayProvider().toString() }
        val currency = current.requestedCurrency
        val start = runCatching { LocalDate.parse(startStr) }.getOrNull() ?: return
        val end = runCatching { LocalDate.parse(endStr) }.getOrNull() ?: return
        advancedJob?.cancel()
        _uiState.update {
            it.copy(
                advancedStart = startStr,
                advancedEnd = endStr,
                advancedLoading = it.advanced == null,
                advancedRefreshing = it.advanced != null && forceRefresh,
                advancedError = null,
            )
        }
        advancedJob = viewModelScope.launch {
            repository.loadAdvanced(start, end, currency).fold(
                onSuccess = { result ->
                    _uiState.update {
                        it.copy(
                            advanced = result,
                            advancedLoading = false,
                            advancedRefreshing = false,
                            advancedError = null,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            advancedLoading = false,
                            advancedRefreshing = false,
                            advancedError = error.message ?: "Could not load advanced analytics",
                        )
                    }
                },
            )
        }
    }

    private fun clampMonth(month: YearMonth): YearMonth {
        val max = YearMonth.from(todayProvider())
        val min = YearMonth.of(2020, 1)
        return when {
            month.isBefore(min) -> min
            month.isAfter(max) -> max
            else -> month
        }
    }

    private fun loadMonth(month: YearMonth, currency: String, forceRefresh: Boolean) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val clamped = clampMonth(month)
            val monthKey = clamped.toString()
            val uid = runCatching { userIdProvider() }.getOrDefault("anon")
            val cached = if (forceRefresh) null else cache?.read(uid, monthKey, currency)
            val hasCurrent = _uiState.value.result?.month == monthKey && _uiState.value.requestedCurrency == currency.uppercase()
            _uiState.update {
                it.copy(
                    month = clamped,
                    requestedCurrency = currency.uppercase(),
                    error = null,
                    refreshFailed = false,
                    isRefreshing = forceRefresh,
                    isLoading = cached == null && !hasCurrent,
                    result = when {
                        cached != null -> cached.result
                        hasCurrent -> it.result
                        else -> null
                    },
                    isStale = cached != null,
                    updatedLabel = cached?.let { c -> formatTime(c.fetchedAtMs) } ?: it.updatedLabel,
                )
            }
            repository.loadCompact(clamped, currency).fold(
                onSuccess = { result ->
                    val nowMs = nowMsProvider()
                    cache?.write(uid, monthKey, currency, result, nowMs)
                    _uiState.update {
                        it.copy(
                            result = result,
                            isLoading = false,
                            isRefreshing = false,
                            isStale = false,
                            refreshFailed = false,
                            updatedLabel = formatTime(nowMs),
                            error = null,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { current ->
                        if (current.result != null && current.month == clamped) {
                            current.copy(isLoading = false, isRefreshing = false, isStale = true, refreshFailed = true, error = null)
                        } else {
                            current.copy(
                                isLoading = false,
                                isRefreshing = false,
                                error = error.message ?: "Could not load analytics",
                            )
                        }
                    }
                },
            )
        }
    }

    private fun formatTime(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(TIME_FORMAT)

    private companion object {
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    }
}

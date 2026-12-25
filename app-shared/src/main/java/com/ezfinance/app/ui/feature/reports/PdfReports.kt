package com.ezfinance.app.ui.feature.reports

import com.ezfinance.app.ui.common.FilterRange
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.resolveDateRange
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class PdfReportType(val title: String, val fileStem: String) {
    MONTHLY("Monthly statement", "ezfinance-monthly-statement"),
    YEARLY("Yearly statement", "ezfinance-yearly-statement"),
    CATEGORY("Category report", "ezfinance-category-report"),
    GROUP("Group report", "ezfinance-group-report"),
}

data class PdfLine(
    val label: String,
    val value: String,
    val detail: String = "",
)

data class PdfSection(
    val heading: String,
    val lines: List<PdfLine>,
)

data class PdfReportData(
    val reportType: PdfReportType,
    val title: String,
    val subtitle: String,
    val generatedAt: String,
    val currency: String,
    val sections: List<PdfSection>,
    val footerNote: String = "",
)

private fun displayMoney(currency: String, value: Double?): String =
    if (value == null) "Unconverted" else money(currency, value)

private fun sumOrNull(amounts: List<Double?>): Double? =
    if (amounts.any { it == null }) null else amounts.sumOf { it ?: 0.0 }

private fun rangeLabel(state: ReportsUiState, todayIso: String): String {
    val range = resolveDateRange(
        state.preset,
        todayIso,
        state.customFrom.takeIf { it.isNotBlank() },
        state.customTo.takeIf { it.isNotBlank() },
    )
    return when (range) {
        is FilterRange.Range -> "${range.range.from} to ${range.range.to}"
        FilterRange.None -> "All dates"
        FilterRange.NoRows -> "Custom range"
    }
}

private fun personalTotals(snapshot: ReportsSnapshot): Triple<Double?, Double?, Double?> {
    val rows = snapshot.personal.items
    val income = sumOrNull(rows.filter { it.row.type == "Income" }.map { it.amount })
    val spent = sumOrNull(rows.filter { it.row.type == "Expense" }.map { it.amount })
    val net = if (income != null && spent != null) income - spent else null
    return Triple(income, spent, net)
}

private fun categorySummary(snapshot: ReportsSnapshot, currency: String): List<PdfLine> {
    val grouped = LinkedHashMap<String, MutableList<Double?>>()
    for (item in snapshot.personal.items.filter { it.row.type == "Expense" }) {
        val key = item.row.category.ifBlank { "Uncategorized" }
        grouped.getOrPut(key) { mutableListOf() }.add(item.amount)
    }
    return grouped.entries
        .map { (name, amounts) -> Triple(name, sumOrNull(amounts), amounts.size) }
        .sortedWith(
            compareBy<Triple<String, Double?, Int>>(
                { it.second == null },
                { -(it.second ?: 0.0) },
            ),
        )
        .map { (name, total, count) ->
            PdfLine(
                label = name,
                value = displayMoney(currency, total),
                detail = "$count transaction${if (count == 1) "" else "s"}",
            )
        }
}

private fun transactionLines(snapshot: ReportsSnapshot, currency: String): List<PdfLine> =
    snapshot.personal.items.map { item ->
        PdfLine(
            label = "${item.row.date} · ${item.row.description.ifBlank { item.row.category }}",
            value = displayMoney(currency, item.amount),
            detail = "${item.row.category} · ${item.row.type}",
        )
    }

private fun monthlySummaryLines(snapshot: ReportsSnapshot, currency: String): List<PdfLine> {
    val grouped = LinkedHashMap<String, MutableList<Pair<String, Double?>>>()
    for (item in snapshot.personal.items) {
        val month = item.row.date.take(7).ifBlank { "Unknown" }
        grouped.getOrPut(month) { mutableListOf() }.add(item.row.type to item.amount)
    }
    return grouped.entries.sortedBy { it.key }.map { (month, rows) ->
        val income = sumOrNull(rows.filter { it.first == "Income" }.map { it.second })
        val spent = sumOrNull(rows.filter { it.first == "Expense" }.map { it.second })
        val incomeText = displayMoney(currency, income)
        val spentText = displayMoney(currency, spent)
        val net = if (income != null && spent != null) income - spent else null
        PdfLine(
            label = month,
            value = displayMoney(currency, net),
            detail = "In $incomeText · Out $spentText",
        )
    }
}

private fun buildMonthlyOrYearly(
    type: PdfReportType,
    snapshot: ReportsSnapshot?,
    state: ReportsUiState,
    generatedAt: String,
    todayIso: String,
): PdfReportData {
    val currency = snapshot?.displayCurrency ?: state.displayCurrency
    val sections = mutableListOf<PdfSection>()
    if (snapshot == null) {
        sections.add(PdfSection("Report", listOf(PdfLine("Data", "No report data available"))))
    } else {
        val (income, spent, net) = personalTotals(snapshot)
        sections.add(
            PdfSection(
                heading = "Summary",
                lines = listOf(
                    PdfLine("Income", displayMoney(currency, income)),
                    PdfLine("Spent", displayMoney(currency, spent)),
                    PdfLine("Net", displayMoney(currency, net)),
                    PdfLine("Transactions", snapshot.personal.items.size.toString()),
                ),
            ),
        )
        if (type == PdfReportType.YEARLY) {
            val months = monthlySummaryLines(snapshot, currency)
            if (months.isNotEmpty()) sections.add(PdfSection("Monthly summary", months))
        }
        val categories = categorySummary(snapshot, currency)
        if (categories.isNotEmpty()) sections.add(PdfSection("Spending by category", categories))
        val rows = transactionLines(snapshot, currency)
        if (rows.isNotEmpty()) sections.add(PdfSection("Transactions", rows))
    }
    return PdfReportData(
        reportType = type,
        title = type.title,
        subtitle = "${rangeLabel(state, todayIso)} · ${state.displayCurrency}",
        generatedAt = generatedAt,
        currency = currency,
        sections = sections,
        footerNote = "Generated locally on your device. Converted rows use the report's offline FX rules; unconverted rows are never guessed 1:1.",
    )
}

private fun buildCategoryReport(
    snapshot: ReportsSnapshot?,
    state: ReportsUiState,
    generatedAt: String,
    todayIso: String,
): PdfReportData {
    val currency = snapshot?.displayCurrency ?: state.displayCurrency
    val sections = mutableListOf<PdfSection>()
    if (snapshot == null) {
        sections.add(PdfSection("Category report", listOf(PdfLine("Data", "No report data available"))))
    } else {
        val summary = categorySummary(snapshot, currency)
        sections.add(
            PdfSection(
                heading = "Category totals",
                lines = summary.ifEmpty { listOf(PdfLine("Spending", "No category spending in this range")) },
            ),
        )
        val expenses = snapshot.personal.items.filter { it.row.type == "Expense" }
        val grouped = expenses.groupBy { it.row.category.ifBlank { "Uncategorized" } }
        grouped.entries.sortedByDescending { entry -> entry.value.size }.take(8).forEach { (category, rows) ->
            sections.add(
                PdfSection(
                    heading = category,
                    lines = rows.take(60).map { item ->
                        PdfLine(
                            label = "${item.row.date} · ${item.row.description.ifBlank { "Expense" }}",
                            value = displayMoney(currency, item.amount),
                        )
                    },
                ),
            )
        }
    }
    return PdfReportData(
        reportType = PdfReportType.CATEGORY,
        title = PdfReportType.CATEGORY.title,
        subtitle = "${rangeLabel(state, todayIso)} · ${state.displayCurrency}",
        generatedAt = generatedAt,
        currency = currency,
        sections = sections,
        footerNote = "Generated locally on your device. Only personal expense rows are included in category totals.",
    )
}

private fun buildGroupReport(
    snapshot: ReportsSnapshot?,
    state: ReportsUiState,
    generatedAt: String,
    todayIso: String,
): PdfReportData {
    val currency = snapshot?.displayCurrency ?: state.displayCurrency
    val sections = mutableListOf<PdfSection>()
    if (snapshot == null) {
        sections.add(PdfSection("Group report", listOf(PdfLine("Data", "No report data available"))))
    } else {
        val groups = LinkedHashMap<String, MutableList<Double?>>()
        for (item in snapshot.groups.items) {
            val key = item.row.groupName.ifBlank { "Group" }
            groups.getOrPut(key) { mutableListOf() }.add(item.amount)
        }
        val totals = groups.entries.map { (name, amounts) ->
            PdfLine(
                label = name,
                value = displayMoney(currency, sumOrNull(amounts)),
                detail = "${amounts.size} expense${if (amounts.size == 1) "" else "s"}",
            )
        }.sortedBy { it.label.lowercase() }
        val settlementCount = (snapshot.combined.firstOrNull { it.key == "groups" }?.records
            ?: snapshot.groups.items.size) - snapshot.groups.items.size
        val overview = mutableListOf<PdfLine>()
        overview.add(PdfLine("Shared expenses", snapshot.groups.items.size.toString()))
        if (settlementCount > 0) overview.add(PdfLine("Settlements", settlementCount.toString()))
        if (totals.isNotEmpty()) overview.addAll(totals)
        sections.add(PdfSection("Group totals", overview.ifEmpty { listOf(PdfLine("Groups", "No shared expenses in this range")) }))
        if (snapshot.groups.items.isNotEmpty()) {
            sections.add(
                PdfSection(
                    heading = "Group expenses",
                    lines = snapshot.groups.items.map { item ->
                        PdfLine(
                            label = "${item.row.date} · ${item.row.groupName} · ${item.row.expense}",
                            value = displayMoney(currency, item.amount),
                            detail = item.row.splitRule,
                        )
                    },
                ),
            )
        }
    }
    return PdfReportData(
        reportType = PdfReportType.GROUP,
        title = PdfReportType.GROUP.title,
        subtitle = "${rangeLabel(state, todayIso)} · ${state.displayCurrency}",
        generatedAt = generatedAt,
        currency = currency,
        sections = sections,
        footerNote = "Generated locally on your device. Shared rows show your share where split shares are available.",
    )
}

fun buildPdfReport(
    type: PdfReportType,
    snapshot: ReportsSnapshot?,
    state: ReportsUiState,
    generatedAt: String,
    todayIso: String = LocalDate.now().toString(),
): PdfReportData = when (type) {
    PdfReportType.MONTHLY, PdfReportType.YEARLY ->
        buildMonthlyOrYearly(type, snapshot, state, generatedAt, todayIso)
    PdfReportType.CATEGORY -> buildCategoryReport(snapshot, state, generatedAt, todayIso)
    PdfReportType.GROUP -> buildGroupReport(snapshot, state, generatedAt, todayIso)
}

fun pdfFileName(type: PdfReportType, todayIso: String = LocalDate.now().toString()): String {
    val stamp = runCatching {
        val date = LocalDate.parse(todayIso)
        DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US).format(date)
    }.getOrDefault(todayIso.replace("-", ""))
    return "${type.fileStem}-$stamp.pdf"
}

fun pdfTimestampLabel(nowMs: Long): String =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)
        .format(java.time.Instant.ofEpochMilli(nowMs).atZone(java.time.ZoneId.systemDefault()))

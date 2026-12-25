package com.ezfinance.app.ui.feature.reports

import com.ezfinance.app.ui.common.DatePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun personalItem(
    id: String,
    date: String,
    category: String,
    type: String,
    amount: Double?,
) = ConvertedRow(
    row = PersonalReportRow(
        id = id,
        date = date,
        description = id,
        category = category,
        type = type,
        amount = amount ?: 0.0,
        currency = "USD",
        fxRateToUsd = null,
    ),
    amount = amount,
    original = amount ?: 0.0,
    currency = "USD",
)

private fun groupItem(
    id: String,
    group: String,
    date: String,
    amount: Double?,
) = ConvertedRow(
    row = GroupsReportRow(
        id = id,
        groupId = "g1",
        groupName = group,
        date = date,
        expense = id,
        splitRule = "equal",
        amount = amount ?: 0.0,
        currency = "USD",
        fxRateToUsd = null,
    ),
    amount = amount,
    original = amount ?: 0.0,
    currency = "USD",
)

private fun snapshot(
    personal: List<ConvertedRow<PersonalReportRow>> = emptyList(),
    groups: List<ConvertedRow<GroupsReportRow>> = emptyList(),
    combined: List<CombinedRow> = emptyList(),
): ReportsSnapshot = ReportsSnapshot(
    personal = ConversionResult(personal, personal.sumOf { it.amount ?: 0.0 }, personal.count { it.amount == null }),
    ledger = ConversionResult(emptyList(), 0.0, 0),
    groups = ConversionResult(groups, groups.sumOf { it.amount ?: 0.0 }, groups.count { it.amount == null }),
    combined = combined,
    unconverted = 0,
    displayCurrency = "USD",
)

class PdfReportsTest {

    private val baseState = ReportsUiState(
        preset = DatePreset.THIS_MONTH,
        displayCurrency = "USD",
    )

    @Test
    fun `monthly statement includes summary, category totals and transactions`() {
        val snap = snapshot(
            personal = listOf(
                personalItem("inc", "2026-12-01", "Salary", "Income", 1000.0),
                personalItem("rent", "2026-12-02", "Housing", "Expense", 300.0),
                personalItem("food", "2026-12-03", "Food", "Expense", 100.0),
            ),
        )
        val report = buildPdfReport(
            type = PdfReportType.MONTHLY,
            snapshot = snap,
            state = baseState,
            generatedAt = "2026-12-31 10:00",
            todayIso = "2026-12-31",
        )
        assertEquals("Monthly statement", report.title)
        assertEquals("2026-12-01 to 2026-12-31 · USD", report.subtitle)
        val summary = report.sections.first { it.heading == "Summary" }.lines.associate { it.label to it.value }
        assertEquals("USD 1,000.00", summary["Income"])
        assertEquals("USD 400.00", summary["Spent"])
        assertEquals("USD 600.00", summary["Net"])
        assertEquals("3", summary["Transactions"])
        val categories = report.sections.first { it.heading == "Spending by category" }.lines
        assertEquals(listOf("Housing", "Food"), categories.map { it.label })
        assertEquals("USD 300.00", categories.first().value)
        val tx = report.sections.first { it.heading == "Transactions" }.lines
        assertEquals(3, tx.size)
        assertTrue(tx.any { it.label.contains("rent") && it.value == "USD 300.00" })
    }

    @Test
    fun `category report lists category totals and per-category details only for expenses`() {
        val snap = snapshot(
            personal = listOf(
                personalItem("inc", "2026-12-01", "Salary", "Income", 1000.0),
                personalItem("rent", "2026-12-02", "Housing", "Expense", 300.0),
                personalItem("food1", "2026-12-03", "Food", "Expense", 100.0),
                personalItem("food2", "2026-12-04", "Food", "Expense", 50.0),
            ),
        )
        val report = buildPdfReport(
            type = PdfReportType.CATEGORY,
            snapshot = snap,
            state = baseState,
            generatedAt = "2026-12-31 10:00",
            todayIso = "2026-12-31",
        )
        val totals = report.sections.first { it.heading == "Category totals" }.lines
        assertEquals(listOf("Housing", "Food"), totals.map { it.label })
        assertEquals("USD 300.00", totals.first().value)
        assertEquals("2 transactions", totals[1].detail)
        assertTrue(report.sections.none { it.heading == "Salary" })
        assertEquals(2, report.sections.first { it.heading == "Food" }.lines.size)
    }

    @Test
    fun `group report aggregates group totals and settlement count`() {
        val snap = snapshot(
            groups = listOf(
                groupItem("dinner", "Goa trip", "2026-12-01", 250.0),
                groupItem("cab", "Goa trip", "2026-12-02", 50.0),
                groupItem("lunch", "Office", "2026-12-03", 100.0),
            ),
            combined = listOf(
                CombinedRow(
                    key = "groups",
                    module = "Groups",
                    records = 4,
                    detail = "Shared expenses",
                    total = 400.0,
                    href = "groups",
                    linkLabel = "View groups",
                ),
            ),
        )
        val report = buildPdfReport(
            type = PdfReportType.GROUP,
            snapshot = snap,
            state = baseState,
            generatedAt = "2026-12-31 10:00",
            todayIso = "2026-12-31",
        )
        val totals = report.sections.first { it.heading == "Group totals" }.lines.associate { it.label to it.value }
        assertEquals("3", totals["Shared expenses"])
        assertEquals("1", totals["Settlements"])
        assertEquals("USD 300.00", totals["Goa trip"])
        assertEquals("USD 100.00", totals["Office"])
        assertEquals(3, report.sections.first { it.heading == "Group expenses" }.lines.size)
    }

    @Test
    fun `yearly statement includes monthly summary`() {
        val snap = snapshot(
            personal = listOf(
                personalItem("inc", "2026-11-01", "Salary", "Income", 500.0),
                personalItem("out", "2026-12-02", "Housing", "Expense", 200.0),
            ),
        )
        val report = buildPdfReport(
            type = PdfReportType.YEARLY,
            snapshot = snap,
            state = baseState.copy(preset = DatePreset.ALL),
            generatedAt = "2026-12-31 10:00",
            todayIso = "2026-12-31",
        )
        val months = report.sections.first { it.heading == "Monthly summary" }.lines
        assertEquals(listOf("2026-11", "2026-12"), months.map { it.label })
        assertEquals("USD 500.00", months[0].value)
        assertEquals("USD -200.00", months[1].value)
    }

    @Test
    fun `pdf file names include report type and date`() {
        assertEquals("ezfinance-monthly-statement-20261231.pdf", pdfFileName(PdfReportType.MONTHLY, "2026-12-31"))
        assertEquals("ezfinance-group-report-20261231.pdf", pdfFileName(PdfReportType.GROUP, "2026-12-31"))
    }

    @Test
    fun `reports forecast projects recent 90-day personal activity`() {
        val snap = snapshot(
            personal = listOf(
                personalItem("inc-recent", "2026-12-15", "Salary", "Income", 900.0),
                personalItem("out-recent", "2026-12-10", "Food", "Expense", 300.0),
                personalItem("inc-old", "2026-09-01", "Salary", "Income", 9000.0),
            ),
        )
        val forecast = buildReportsForecast(snap, "2026-12-31")
        assertNotNull(forecast)
        forecast!!
        assertEquals(90, forecast.basedOnDays)
        assertEquals(300.0, forecast.income30!!, 1e-9)
        assertEquals(100.0, forecast.expenses30!!, 1e-9)
        assertEquals(200.0, forecast.net30!!, 1e-9)
        assertEquals(900.0, forecast.income90!!, 1e-9)
        assertEquals(300.0, forecast.expenses90!!, 1e-9)
        assertEquals(600.0, forecast.net90!!, 1e-9)
    }

    @Test
    fun `reports forecast returns null when no recent activity or data is missing`() {
        assertNull(buildReportsForecast(null, "2026-12-31"))
        val empty = snapshot(personal = listOf(personalItem("old", "2026-01-01", "Salary", "Income", 100.0)))
        assertNull(buildReportsForecast(empty, "2026-12-31"))
        val unconverted = snapshot(
            personal = listOf(personalItem("inc", "2026-12-15", "Salary", "Income", null)),
        )
        val forecast = buildReportsForecast(unconverted, "2026-12-31")
        assertNotNull(forecast)
        assertNull(forecast!!.income30)
        assertNull(forecast.net30)
    }
}

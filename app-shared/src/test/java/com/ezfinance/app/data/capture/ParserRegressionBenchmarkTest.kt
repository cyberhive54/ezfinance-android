package com.ezfinance.app.data.capture

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * Unbiased local dataset regression benchmark.
 *
 * Evaluates the own parser on every local dataset split.
 * Skips when parser-dataset/sms-notification is absent. Writes a JSON report to
 * PARSER_BENCH_OUT when set.
 */
class ParserRegressionBenchmarkTest {

    private data class EvalRow(
        val dataset: String,
        val split: String,
        val id: String,
        val sender: String,
        val packageName: String?,
        val body: String,
        val expectedClass: String, // debit, credit, negative, reversal
        val expectedDirection: String?,
        val expectedAmount: Double?,
        val expectedCurrency: String?,
        val expectedMerchant: String?,
        val expectedAccountLast4: String?,
        val expectedReference: String?,
        val language: String? = null,
        val category: String? = null,
    )

    private data class Outcome(
        val amount: Double,
        val direction: String,
        val merchant: String?,
        val accountLast4: String?,
        val currency: String,
        val ref: String?,
    )

    private data class Stats(
        var rows: Int = 0,
        var debitRows: Int = 0,
        var creditRows: Int = 0,
        var negativeRows: Int = 0,
        var reversalRows: Int = 0,
        var detected: Int = 0,
        var dirCorrect: Int = 0,
        var amountChecked: Int = 0,
        var amountCorrect: Int = 0,
        var coreChecked: Int = 0,
        var coreCorrect: Int = 0,
        var merchantChecked: Int = 0,
        var merchantCorrect: Int = 0,
        var accountChecked: Int = 0,
        var accountCorrect: Int = 0,
        var refChecked: Int = 0,
        var refCorrect: Int = 0,
        var currencyChecked: Int = 0,
        var currencyCorrect: Int = 0,
        var negFalseBookings: Int = 0,
        var negFalseSurface: Int = 0,
        var revFalseBookings: Int = 0,
        var revSurfaced: Int = 0,
        var exceptions: Int = 0,
    )


    private fun datasetDir(): File? = listOfNotNull(
        System.getenv("PARSER_DATASET_DIR")?.let(::File),
        File("parser-dataset/sms-notification"),
        File("../parser-dataset/sms-notification"),
        File("../../parser-dataset/sms-notification"),
    ).firstOrNull { it.isDirectory }

    private fun normalized(text: String): String = text.replace("â‚¹", "₹")

    private fun digits(value: String?): String? =
        value?.filter { it.isDigit() }?.takeIf { it.length >= 4 }?.takeLast(4)

    private fun loadRows(dir: File): List<EvalRow> {
        val rows = mutableListOf<EvalRow>()
        fun readJsonl(file: File, block: (JsonObject, String) -> Unit) {
            if (!file.isFile) return
            file.readLines().filter { it.isNotBlank() }.forEach { line ->
                val obj = Json.parseToJsonElement(line) as JsonObject
                block(obj, file.nameWithoutExtension)
            }
        }
        // ExpenseFlow v1
        for (name in listOf("expenseflow-v1-train-sms.jsonl", "expenseflow-v1-eval-sms.jsonl")) {
            readJsonl(File(dir, name)) { obj, split ->
                val body = normalized(obj.str("raw_input") ?: return@readJsonl)
                val expected = obj["expected"] as? JsonObject ?: return@readJsonl
                val isTx = (expected["is_transaction"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() == true
                val type = expected.str("type").orEmpty()
                val posDirection = when {
                    !isTx || type == "ignore" -> null
                    type == "debit" -> "debit"
                    type == "credit" || type == "refund" -> "credit"
                    else -> null
                }
                val expectedClass = if (type in listOf("debit", "credit", "refund") && isTx) {
                    if (posDirection == "credit") "credit" else "debit"
                } else {
                    "negative"
                }
                rows += EvalRow(
                    dataset = "expenseflow-v1",
                    split = split,
                    id = obj.str("id") ?: split,
                    sender = "",
                    packageName = null,
                    body = body,
                    expectedClass = expectedClass,
                    expectedDirection = posDirection,
                    expectedAmount = (expected["amount"] as? JsonPrimitive)?.content?.toDoubleOrNull(),
                    expectedCurrency = expected.str("currency"),
                    expectedMerchant = expected.str("merchant"),
                    expectedAccountLast4 = digits(expected.str("account_hint")),
                    expectedReference = null,
                    category = obj.str("domain"),
                )
            }
        }

        // ExpenseFlow v2
        for (name in listOf("expenseflow-v2-train-notification.jsonl", "expenseflow-v2-eval_hard-notification.jsonl")) {
            readJsonl(File(dir, name)) { obj, split ->
                val body = normalized(obj.str("text") ?: return@readJsonl)
                val label = obj.str("label").orEmpty()
                val expectedClass = when (label) {
                    "EXPENSE" -> "debit"
                    "INCOME" -> "credit"
                    else -> "negative"
                }
                rows += EvalRow(
                    dataset = "expenseflow-v2",
                    split = split,
                    id = obj.str("id") ?: split,
                    sender = "",
                    packageName = null,
                    body = body,
                    expectedClass = expectedClass,
                    expectedDirection = when (label) {
                        "EXPENSE" -> "debit"
                        "INCOME" -> "credit"
                        else -> null
                    },
                    expectedAmount = (obj["amount"] as? JsonPrimitive)?.content?.toDoubleOrNull(),
                    expectedCurrency = null,
                    expectedMerchant = obj.str("merchant"),
                    expectedAccountLast4 = digits(obj.str("account")),
                    expectedReference = null,
                    language = obj.str("language"),
                    category = label,
                )
            }
        }

        // Skyaara
        val skyaara = File(dir, "skyaara-indian-payment-sms-dataset.json")
        if (skyaara.isFile) {
            val root = Json.parseToJsonElement(skyaara.readText()) as JsonObject
            val jsonRows = root["rows"] as? JsonArray ?: JsonArray(emptyList())
            jsonRows.forEach { element ->
                val obj = element as? JsonObject ?: return@forEach
                val body = normalized(obj.str("raw_sms") ?: return@forEach)
                val expected = obj["expected"] as? JsonObject ?: return@forEach
                val kind = obj.str("kind").orEmpty()
                val expectedClass = when (kind) {
                    "debit" -> "debit"
                    "credit", "refund" -> "credit"
                    "reversal" -> "reversal"
                    else -> "negative"
                }
                val header = obj.str("sender_header").orEmpty()
                val sender = if (header.isBlank()) "" else "VM-$header-S"
                val expectedAmount = (expected["transaction_amount_paise"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.div(100.0)
                rows += EvalRow(
                    dataset = "skyaara",
                    split = "full",
                    id = obj.str("id") ?: "skyaara",
                    sender = sender,
                    packageName = null,
                    body = body,
                    expectedClass = expectedClass,
                    expectedDirection = when (expectedClass) {
                        "debit" -> "debit"
                        "credit" -> "credit"
                        else -> null
                    },
                    expectedAmount = expectedAmount,
                    expectedCurrency = expected.str("currency"),
                    expectedMerchant = expected.str("merchant"),
                    expectedAccountLast4 = digits(expected.str("account_last4") ?: expected.str("card_last4")),
                    expectedReference = expected.str("reference"),
                    category = kind,
                )
            }
        }
        return rows
    }

    private fun JsonObject.str(key: String): String? {
        val p = this[key] as? JsonPrimitive ?: return null
        return if (p is JsonNull) null else p.content
    }

    private fun toOutcome(p: ParsedCapture?): Outcome? = p?.let {
        Outcome(it.amount, it.direction, it.merchant, it.accountLast4, it.currency, it.ref)
    }



    private fun normMerchant(value: String?): String =
        value.orEmpty().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun merchantMatches(actual: String?, expected: String?): Boolean {
        val a = normMerchant(actual)
        val b = normMerchant(expected)
        if (a.isBlank() || b.isBlank()) return false
        return a == b || a.contains(b) || b.contains(a)
    }

    private fun evaluate(
        rows: List<EvalRow>,
        parserName: String,
        parser: (EvalRow) -> Outcome?,
        stats: Stats,
    ) {
        for (row in rows) {
            stats.rows++
            val outcome = try {
                parser(row)
            } catch (_: Throwable) {
                stats.exceptions++
                null
            }
            when (row.expectedClass) {
                "debit", "credit" -> {
                    if (row.expectedClass == "debit") stats.debitRows++ else stats.creditRows++
                    if (outcome != null) stats.detected++
                    val dirOk = outcome != null && row.expectedDirection != null && outcome.direction == row.expectedDirection
                    if (dirOk) stats.dirCorrect++
                    val amountOk = if (row.expectedAmount != null) {
                        stats.amountChecked++
                        outcome != null && abs(outcome.amount - row.expectedAmount) <= 0.005
                    } else false
                    if (amountOk) stats.amountCorrect++
                    if (row.expectedAmount != null && row.expectedDirection != null) {
                        stats.coreChecked++
                        if (dirOk && amountOk) stats.coreCorrect++
                    }
                    if (!row.expectedMerchant.isNullOrBlank()) {
                        stats.merchantChecked++
                        if (outcome != null && merchantMatches(outcome.merchant, row.expectedMerchant)) stats.merchantCorrect++
                    }
                    if (!row.expectedAccountLast4.isNullOrBlank()) {
                        stats.accountChecked++
                        if (outcome?.accountLast4 == row.expectedAccountLast4) stats.accountCorrect++
                    }
                    if (!row.expectedReference.isNullOrBlank()) {
                        stats.refChecked++
                        if (outcome?.ref != null && outcome.ref.equals(row.expectedReference, ignoreCase = true)) stats.refCorrect++
                    }
                    if (!row.expectedCurrency.isNullOrBlank()) {
                        stats.currencyChecked++
                        if (outcome?.currency != null && outcome.currency.equals(row.expectedCurrency, ignoreCase = true)) stats.currencyCorrect++
                    }
                }
                "negative" -> {
                    stats.negativeRows++
                    if (outcome != null) stats.negFalseSurface++
                    if (outcome != null && outcome.direction in setOf("debit", "credit")) stats.negFalseBookings++
                }
                "reversal" -> {
                    stats.reversalRows++
                    if (outcome != null) stats.revSurfaced++
                    if (outcome != null && outcome.direction in setOf("debit", "credit")) stats.revFalseBookings++
                }
            }
        }
    }

    private fun pct(n: Int, d: Int): Double = if (d <= 0) 0.0 else (n * 1000.0 / d).toInt() / 10.0

    private fun statsJson(s: Stats): kotlinx.serialization.json.JsonObject = buildJsonObject {
        put("rows", s.rows)
        put("positives", s.debitRows + s.creditRows)
        put("debit_positives", s.debitRows)
        put("credit_positives", s.creditRows)
        put("negatives", s.negativeRows)
        put("reversals", s.reversalRows)
        put("detected", s.detected)
        put("detected_pct", pct(s.detected, s.debitRows + s.creditRows))
        put("direction_correct", s.dirCorrect)
        put("direction_pct", pct(s.dirCorrect, s.debitRows + s.creditRows))
        put("amount_checked", s.amountChecked)
        put("amount_correct", s.amountCorrect)
        put("amount_pct", pct(s.amountCorrect, s.amountChecked))
        put("core_checked", s.coreChecked)
        put("core_correct", s.coreCorrect)
        put("core_pct", pct(s.coreCorrect, s.coreChecked))
        put("merchant_checked", s.merchantChecked)
        put("merchant_correct", s.merchantCorrect)
        put("merchant_pct", pct(s.merchantCorrect, s.merchantChecked))
        put("account_checked", s.accountChecked)
        put("account_correct", s.accountCorrect)
        put("account_pct", pct(s.accountCorrect, s.accountChecked))
        put("reference_checked", s.refChecked)
        put("reference_correct", s.refCorrect)
        put("reference_pct", pct(s.refCorrect, s.refChecked))
        put("currency_checked", s.currencyChecked)
        put("currency_correct", s.currencyCorrect)
        put("currency_pct", pct(s.currencyCorrect, s.currencyChecked))
        put("negative_false_bookings", s.negFalseBookings)
        put("negative_false_surface", s.negFalseSurface)
        put("negative_booking_pct", pct(s.negFalseBookings, s.negativeRows))
        put("negative_surface_pct", pct(s.negFalseSurface, s.negativeRows))
        put("reversal_false_bookings", s.revFalseBookings)
        put("reversal_surfaced", s.revSurfaced)
        put("exceptions", s.exceptions)
    }

    @Test
    fun `regression benchmark on all local dataset splits`() {
        val dir = datasetDir()
        assumeTrue("parser-dataset/sms-notification not present locally", dir != null)
        val rows = loadRows(dir!!)
        assertTrue("Expected dataset rows", rows.isNotEmpty())

        val parsers = listOf<Pair<String, (EvalRow) -> Outcome?>>(
            "own_parser" to { row ->
                toOutcome(
                    ParserRegistry.parse(
                        sender = row.sender,
                        body = row.body,
                        timestampEpochMs = FIXED_TS,
                        packageName = row.packageName,
                    ),
                )
            },
        )

        val grouped = rows.groupBy { it.dataset to it.split }
        val report = buildJsonObject {
            put("rows_total", rows.size)
            put("results", buildJsonObject {
                for ((key, group) in grouped) {
                    val dataset = key.first
                    val split = key.second
                    put("$dataset/$split", buildJsonObject {
                        put("rows", group.size)
                        put("parsers", buildJsonObject {
                            for ((parserName, parser) in parsers) {
                                val stats = Stats()
                                evaluate(group, parserName, parser, stats)
                                put(parserName, statsJson(stats))
                            }
                        })
                        // Language breakdown for v2
                        if (dataset == "expenseflow-v2") {
                            put("by_language", buildJsonObject {
                                for ((lang, langRows) in group.groupBy { it.language ?: "unknown" }) {
                                    put(lang, buildJsonObject {
                                        for ((parserName, parser) in parsers) {
                                            val stats = Stats()
                                            evaluate(langRows, parserName, parser, stats)
                                            put(parserName, statsJson(stats))
                                        }
                                    })
                                }
                            })
                        }
                    })
                }
            })
        }

        val jsonText = report.toString()
        val outPath = System.getenv("PARSER_BENCH_OUT") ?: "parser-regression-report.json"
        runCatching { File(outPath).writeText(jsonText) }

        // Human-readable console summary for Gradle/CI logs.
        println("=== PARSER REGRESSION BENCHMARK ===")
        for ((key, group) in grouped) {
            println("--- ${key.first}/${key.second} rows=${group.size} ---")
            for ((parserName, parser) in parsers) {
                val stats = Stats()
                evaluate(group, parserName, parser, stats)
                val pos = stats.debitRows + stats.creditRows
                println(
                    "$parserName: detected=${stats.detected}/$pos dir=${stats.dirCorrect}/$pos " +
                        "amount=${stats.amountCorrect}/${stats.amountChecked} core=${stats.coreCorrect}/${stats.coreChecked} " +
                        "merchant=${stats.merchantCorrect}/${stats.merchantChecked} account=${stats.accountCorrect}/${stats.accountChecked} " +
                        "ref=${stats.refCorrect}/${stats.refChecked} negBooks=${stats.negFalseBookings}/${stats.negativeRows} " +
                        "negSurface=${stats.negFalseSurface}/${stats.negativeRows} revBooks=${stats.revFalseBookings}/${stats.reversalRows} " +
                        "errors=${stats.exceptions}",
                )
            }
        }
        println("Report written to $outPath")
        assertTrue("Expected all parser configurations evaluated", rows.size >= 100)
    }

    private companion object {
        const val FIXED_TS = 1_700_000_000_000L
    }
}

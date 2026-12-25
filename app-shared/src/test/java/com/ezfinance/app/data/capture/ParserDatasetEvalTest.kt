package com.ezfinance.app.data.capture

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * Local-only baseline evaluation over parser-dataset/sms-notification.
 *
 * The ExpenseFlow datasets are research/eval-only and must not be committed or
 * redistributed; this test skips when the local dataset directory is absent.
 */
class ParserDatasetEvalTest {

    private data class EvalCounts(
        var rows: Int = 0,
        var expectedPositives: Int = 0,
        var detectedPositives: Int = 0,
        var detectedWithCorrectAmount: Int = 0,
        var correctDirection: Int = 0,
        var correctMerchant: Int = 0,
        var correctAccount: Int = 0,
        var correctReference: Int = 0,
        var expectedNegatives: Int = 0,
        var falseBookings: Int = 0,
    ) {
        fun report(name: String) {
            println(
                "PARSER_EVAL $name rows=$rows positives=$expectedPositives " +
                    "detected=$detectedPositives amountHit=$detectedWithCorrectAmount " +
                    "dirHit=$correctDirection merchantHit=$correctMerchant " +
                    "accountHit=$correctAccount refHit=$correctReference " +
                    "negatives=$expectedNegatives falseBookings=$falseBookings",
            )
        }
    }

    private fun datasetDir(): File? = listOf(
        File("parser-dataset/sms-notification"),
        File("../parser-dataset/sms-notification"),
        File("../../parser-dataset/sms-notification"),
    ).firstOrNull { it.isDirectory }

    private fun normalized(text: String): String = text.replace("â‚¹", "₹")

    private fun JsonObject.str(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull

    private fun JsonObject.num(key: String): Double? =
        this[key]?.jsonPrimitive?.doubleOrNull

    private fun JsonObject.bool(key: String): Boolean? =
        this[key]?.jsonPrimitive?.booleanOrNull

    private fun parseText(sender: String, text: String): ParsedCapture? =
        ParserRegistry.parse(sender = sender, body = normalized(text), sourceName = "eval")

    private fun evaluateV1(file: File, counts: EvalCounts) {
        file.readLines().filter { it.isNotBlank() }.forEach { line ->
            val row = Json.parseToJsonElement(line).jsonObject
            val input = normalized(row.str("raw_input") ?: return@forEach)
            val expected = row["expected"]?.jsonObject ?: return@forEach
            counts.rows++
            val isTx = expected.bool("is_transaction") == true
            val pal = parseText("", input)
            if (!isTx) {
                counts.expectedNegatives++
                if (pal != null && pal.direction.isNotBlank()) counts.falseBookings++
                return@forEach
            }
            counts.expectedPositives++
            if (pal == null) return@forEach
            counts.detectedPositives++
            val expectedAmount = expected.num("amount")
            val expectedType = expected.str("type")
            val expectedDirection = when (expectedType) {
                "debit" -> "debit"
                "credit", "refund" -> "credit"
                else -> ""
            }
            if (expectedAmount != null && kotlin.math.abs(pal.amount - expectedAmount) < 0.005) {
                counts.detectedWithCorrectAmount++
            }
            if (expectedDirection.isNotBlank() && pal.direction == expectedDirection) counts.correctDirection++
            val expectedMerchant = expected.str("merchant")
            if (!expectedMerchant.isNullOrBlank() && merchantMatches(pal.merchant, expectedMerchant)) counts.correctMerchant++
            val hint = expected.str("account_hint")
            val last4 = hint?.filter { it.isDigit() }?.takeLast(4)
            if (!last4.isNullOrBlank() && pal.accountLast4 == last4) counts.correctAccount++
        }
    }

    private fun evaluateV2(file: File, counts: EvalCounts) {
        file.readLines().filter { it.isNotBlank() }.forEach { line ->
            val row = Json.parseToJsonElement(line).jsonObject
            val text = normalized(row.str("text") ?: return@forEach)
            val label = row.str("label").orEmpty()
            counts.rows++
            val pal = parseText("", text)
            if (label == "SPAM_PROMO_OTP" || label == "BILL_OR_ORDER_ALERT") {
                counts.expectedNegatives++
                if (pal != null && pal.direction.isNotBlank()) counts.falseBookings++
                return@forEach
            }
            counts.expectedPositives++
            if (pal == null) return@forEach
            counts.detectedPositives++
            val amount = row.num("amount")
            if (amount != null && kotlin.math.abs(pal.amount - amount) < 0.005) counts.detectedWithCorrectAmount++
            val expectedDirection = when (label) {
                "EXPENSE" -> "debit"
                "INCOME" -> "credit"
                else -> ""
            }
            if (expectedDirection.isNotBlank() && pal.direction == expectedDirection) counts.correctDirection++
            row.str("merchant")?.takeIf { it.isNotBlank() }?.let { if (merchantMatches(pal.merchant, it)) counts.correctMerchant++ }
            row.str("account")?.filter { it.isDigit() }?.takeLast(4)?.takeIf { it.length == 4 }?.let {
                if (pal.accountLast4 == it) counts.correctAccount++
            }
        }
    }

    private fun evaluateSkyaara(file: File, counts: EvalCounts) {
        val root = Json.parseToJsonElement(file.readText()).jsonObject
        val rows = root["rows"]?.jsonArray ?: return
        rows.forEach { element ->
            val row = element.jsonObject
            val text = normalized(row.str("raw_sms") ?: return@forEach)
            val expected = row["expected"]?.jsonObject ?: return@forEach
            val sender = row.str("sender_header").orEmpty()
            val kind = row.str("kind").orEmpty()
            counts.rows++
            val pal = parseText(if (sender.isBlank()) "" else "VM-$sender-S", text)
            val bookable = expected.bool("bookable") == true
            if (!bookable) {
                counts.expectedNegatives++
                if (kind == "debit" && pal != null && pal.direction.isNotBlank()) counts.falseBookings++
                return@forEach
            }
            counts.expectedPositives++
            if (pal == null) return@forEach
            counts.detectedPositives++
            val expectedAmount = expected.num("transaction_amount_paise")?.let { it / 100.0 }
            if (expectedAmount != null && kotlin.math.abs(pal.amount - expectedAmount) < 0.005) counts.detectedWithCorrectAmount++
            val dir = expected.str("direction")
            if (dir == "credit" || dir == "debit") {
                if (pal.direction == dir) counts.correctDirection++
            }
            expected.str("merchant")?.takeIf { it.isNotBlank() }?.let { if (merchantMatches(pal.merchant, it)) counts.correctMerchant++ }
            expected.str("account_last4")?.takeIf { it.isNotBlank() }?.let { if (pal.accountLast4 == it) counts.correctAccount++ }
            expected.str("reference")?.takeIf { it.isNotBlank() }?.let { if (pal.ref == it) counts.correctReference++ }
        }
    }

    private fun merchantMatches(actual: String?, expected: String): Boolean {
        val a = actual?.trim()?.lowercase(Locale.US).orEmpty()
        val b = expected.trim().lowercase(Locale.US)
        if (a.isBlank() || b.isBlank()) return false
        return a == b || a.contains(b) || b.contains(a)
    }

    @Test
    fun `local parser dataset baseline`() {
        val dir = datasetDir()
        assumeTrue("parser-dataset/sms-notification not present locally", dir != null)
        val counts = EvalCounts()
        dir!!.let { d ->
            File(d, "expenseflow-v1-eval-sms.jsonl").takeIf { it.isFile }?.let { evaluateV1(it, counts) }
            val v2 = EvalCounts()
            File(d, "expenseflow-v2-eval_hard-notification.jsonl").takeIf { it.isFile }?.let { evaluateV2(it, v2) }
            val sky = EvalCounts()
            File(d, "skyaara-indian-payment-sms-dataset.json").takeIf { it.isFile }?.let { evaluateSkyaara(it, sky) }
            counts.report("expenseflow-v1-eval")
            v2.report("expenseflow-v2-eval-hard")
            sky.report("skyaara")
        }
    }
}

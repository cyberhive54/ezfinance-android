package com.ezfinance.app.data.capture

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * Full-struct golden regression gate over committed synthetic fixtures.
 *
 * Expected snapshots were recorded from the legacy parser before its removal and are
 * stored in `parser-golden-snapshots.jsonl`; this test now exercises only the own
 * parser (no legacy code or fallback dependency).
 */
class ParserGoldenFixturesTest {

    private data class Fixture(
        val id: String,
        val source: String,
        val sender: String,
        val packageName: String?,
        val body: String,
        val timestampMs: Long,
        val allowLegacyNull: Boolean = false,
        val acceptedDiffs: Set<String> = emptySet(),
        val note: String? = null,
    )

    private data class Snapshot(
        val amount: Double?,
        val transactionType: String?,
        val merchant: String?,
        val ref: String?,
        val accountLast4: String?,
        val balanceAfter: Double?,
        val creditLimit: Double?,
        val currency: String?,
        val isFromCard: Boolean?,
        val isMobileWallet: Boolean?,
        val accountCurrency: String?,
        val reportedAvailableCredit: Double?,
        val reportedAvailableCreditCurrency: String?,
        val bankName: String?,
        val transactionHash: String?,
        val fromAccount: String?,
        val toAccount: String?,
        val sourceSender: String?,
        val sourceBody: String?,
        val timestampEpochMs: Long?,
    )

    private fun findResource(name: String): File? = listOf(
        File("src/test/resources/$name"),
        File("app/src/test/resources/$name"),
        File("../app/src/test/resources/$name"),
        File("../../app/src/test/resources/$name"),
    ).firstOrNull { it.isFile }

    private fun JsonObject.str(key: String): String? {
        val p = this[key] as? JsonPrimitive ?: return null
        return if (p is JsonNull) null else p.content
    }

    private fun JsonObject.num(key: String): Double? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toDoubleOrNull()

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toBooleanStrictOrNull()

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toLongOrNull()

    private fun loadFixtures(file: File): List<Fixture> =
        file.readLines().filter { it.isNotBlank() }.map { line ->
            val obj = Json.parseToJsonElement(line) as JsonObject
            Fixture(
                id = obj.str("id") ?: "?",
                source = obj.str("source") ?: "sms_live",
                sender = obj.str("sender") ?: "",
                packageName = obj.str("packageName"),
                body = (obj.str("body") ?: "").replace("A��?sA1", "�,1"),
                timestampMs = obj.long("timestampMs") ?: 1_700_000_000_000L,
                allowLegacyNull = obj.bool("allowLegacyNull") == true,
                acceptedDiffs = ((obj["acceptedDiffs"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList()).toSet(),
                note = obj.str("note"),
            )
        }

    private fun loadGoldenSnapshots(file: File): Map<String, Snapshot?> =
        file.readLines().filter { it.isNotBlank() }.associate { line ->
            val obj = Json.parseToJsonElement(line) as JsonObject
            val id = obj.str("id") ?: "?"
            val present = obj.bool("present") == true
            if (!present) {
                id to null
            } else {
                id to Snapshot(
                    amount = obj.num("amount"),
                    transactionType = obj.str("transactionType"),
                    merchant = obj.str("merchant"),
                    ref = obj.str("ref"),
                    accountLast4 = obj.str("accountLast4"),
                    balanceAfter = obj.num("balanceAfter"),
                    creditLimit = obj.num("creditLimit"),
                    currency = obj.str("currency"),
                    isFromCard = obj.bool("isFromCard"),
                    isMobileWallet = obj.bool("isMobileWallet"),
                    accountCurrency = obj.str("accountCurrency"),
                    reportedAvailableCredit = obj.num("reportedAvailableCredit"),
                    reportedAvailableCreditCurrency = obj.str("reportedAvailableCreditCurrency"),
                    bankName = obj.str("bankName"),
                    transactionHash = obj.str("transactionHash"),
                    fromAccount = obj.str("fromAccount"),
                    toAccount = obj.str("toAccount"),
                    sourceSender = obj.str("sourceSender"),
                    sourceBody = obj.str("sourceBody"),
                    timestampEpochMs = obj.long("timestampEpochMs"),
                )
            }
        }

    private fun newSnapshot(p: ParsedCapture): Snapshot = Snapshot(
        amount = p.amount,
        transactionType = p.transactionType?.name,
        merchant = p.merchant,
        ref = p.ref,
        accountLast4 = p.accountLast4,
        balanceAfter = p.balanceAfter,
        creditLimit = p.creditLimit,
        currency = p.currency,
        isFromCard = p.isFromCard,
        isMobileWallet = p.isMobileWallet,
        accountCurrency = p.accountCurrency,
        reportedAvailableCredit = p.reportedAvailableCredit,
        reportedAvailableCreditCurrency = p.reportedAvailableCreditCurrency,
        bankName = p.bankName,
        transactionHash = p.transactionHash,
        fromAccount = p.fromAccount,
        toAccount = p.toAccount,
        sourceSender = p.sourceSender,
        sourceBody = p.sourceBody,
        timestampEpochMs = p.timestampEpochMs,
    )

    private fun eqMoney(a: Double?, b: Double?): Boolean =
        if (a == null || b == null) a == b else abs(a - b) <= 0.005

    private fun eqStr(a: String?, b: String?): Boolean {
        val na = a?.trim()?.takeIf { it.isNotEmpty() } ?: return b.isNullOrBlank()
        val nb = b?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        return na == nb
    }

    private fun diffs(old: Snapshot?, new: Snapshot?): List<String> {
        if (old == null || new == null) {
            return listOf("presence old=${old != null} new=${new != null}")
        }
        val out = mutableListOf<String>()
        fun check(name: String, ok: Boolean) { if (!ok) out += name }
        check("amount", eqMoney(old.amount, new.amount))
        check("transactionType", old.transactionType == new.transactionType)
        check("merchant", eqStr(old.merchant, new.merchant))
        check("ref", eqStr(old.ref, new.ref))
        check("accountLast4", eqStr(old.accountLast4, new.accountLast4))
        check("balanceAfter", eqMoney(old.balanceAfter, new.balanceAfter))
        check("creditLimit", eqMoney(old.creditLimit, new.creditLimit))
        check("currency", eqStr(old.currency, new.currency))
        check("isFromCard", old.isFromCard == new.isFromCard)
        check("isMobileWallet", old.isMobileWallet == new.isMobileWallet)
        check("accountCurrency", eqStr(old.accountCurrency, new.accountCurrency))
        check("reportedAvailableCredit", eqMoney(old.reportedAvailableCredit, new.reportedAvailableCredit))
        check("reportedAvailableCreditCurrency", eqStr(old.reportedAvailableCreditCurrency, new.reportedAvailableCreditCurrency))
        check("bankName", eqStr(old.bankName, new.bankName))
        check("transactionHash", eqStr(old.transactionHash, new.transactionHash))
        check("fromAccount", eqStr(old.fromAccount, new.fromAccount))
        check("toAccount", eqStr(old.toAccount, new.toAccount))
        check("sourceSender", eqStr(old.sourceSender, new.sourceSender))
        check("sourceBody", eqStr(old.sourceBody, new.sourceBody))
        check("timestampEpochMs", old.timestampEpochMs == new.timestampEpochMs)
        return out
    }

    @Test
    fun `golden full struct fixtures`() {
        val file = findResource("parser-parity-fixtures.jsonl")
        assumeTrue("parser-parity-fixtures.jsonl not present", file != null)
        val goldenFile = findResource("parser-golden-snapshots.jsonl")
        assertTrue("parser-golden-snapshots.jsonl not present", goldenFile != null)
        val fixtures = loadFixtures(file!!)
        val golden = loadGoldenSnapshots(goldenFile!!)
        assertTrue("fixtures should not be empty", fixtures.isNotEmpty())
        assertTrue(
            "Missing golden snapshots: ${fixtures.map { it.id }.filterNot { it in golden }.take(10)}",
            fixtures.all { it.id in golden },
        )

        val mismatches = mutableListOf<JsonObject>()
        val lines = mutableListOf<String>()
        for (f in fixtures) {
            val own = runCatching {
                ParserRegistry.parse(
                    sender = f.sender,
                    body = f.body,
                    timestampEpochMs = f.timestampMs,
                    packageName = f.packageName,
                    sourceName = f.source,
                )
            }.getOrNull()
            val ownSnap = own?.let(::newSnapshot)
            val goldenSnap = golden[f.id]
            if (goldenSnap == null && ownSnap == null) continue
            if (goldenSnap == null && ownSnap != null && f.allowLegacyNull) {
                lines += "NEW_COVERAGE ${f.id}: ${f.note ?: "legacy null, new parsed"}"
                continue
            }
            val diff = diffs(goldenSnap, ownSnap)
            val unexpected = diff.filterNot { it in f.acceptedDiffs }
            if (unexpected.isNotEmpty()) {
                val line = "MISMATCH ${f.id}: ${unexpected.joinToString()} (all=${diff.joinToString()}) | golden=$goldenSnap | new=$ownSnap"
                lines += line
                mismatches += buildJsonObject {
                    put("id", f.id)
                    put("diffs", unexpected.joinToString())
                    put("acceptedDiffs", diff.filter { it in f.acceptedDiffs }.joinToString())
                    put("note", f.note.orEmpty())
                    put("golden", goldenSnap?.toString() ?: "null")
                    put("new", ownSnap?.toString() ?: "null")
                }
            } else if (diff.isNotEmpty()) {
                lines += "ACCEPTED ${f.id}: ${diff.joinToString()} — ${f.note.orEmpty()}"
            }
        }
        val report = buildJsonObject {
            put("fixtures", fixtures.size)
            put("mismatches", mismatches.size)
            put("details", JsonArray(mismatches))
        }
        val outPath = System.getenv("PARSER_GOLDEN_OUT") ?: "parser-golden-report.json"
        runCatching { File(outPath).writeText(report.toString()) }
        lines.forEach(::println)
        println("GOLDEN fixtures=${fixtures.size} mismatches=${mismatches.size} report=$outPath")
        assertTrue("Golden mismatches:\n${lines.joinToString("\n")}", mismatches.isEmpty())
    }
}

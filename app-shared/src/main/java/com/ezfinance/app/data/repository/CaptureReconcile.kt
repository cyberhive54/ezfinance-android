package com.ezfinance.app.data.repository

import com.ezfinance.app.data.capture.ParsedCapture
import com.ezfinance.app.data.capture.reconciles
import java.time.Instant

private fun epochOfIso(iso: String): Long =
    runCatching { Instant.parse(iso).toEpochMilli() }.getOrDefault(0L)

private fun parsedOf(item: CapturedItem): ParsedCapture? = item.fields.amount?.let { amount ->
    ParsedCapture(
        amount = amount,
        direction = item.fields.direction,
        merchant = item.fields.merchant,
    )
}

/**
 * Pure, O(n log n)-ish reconciliation run once per Inbox load (on a background dispatcher):
 *  - Cross-source duplicates (same amount + direction + ±5 min + merchant similarity seen
 *    through two different channels, e.g. bank SMS + UPI notification) merge into one review
 *    item, with both sources listed and [CapturedItemRow.mergedRowIds] tracked so the other
 *    rows can be dismissed when the user saves/ignores the merged item.
 *  - Same-source matches are only flagged `possibleDuplicate`.
 *  - Opposite-direction own-account pairs are flagged `possibleTransfer`.
 */
fun reconcileCapturedItems(items: List<CapturedItem>): List<CapturedItem> {
    if (items.isEmpty()) return items
    val epochs = items.map { epochOfIso(it.row.capturedAt) }
    val parsed = items.map { parsedOf(it) }

    val buckets = LinkedHashMap<String, MutableList<Int>>()
    items.forEachIndexed { index, item ->
        val p = parsed[index] ?: return@forEachIndexed
        val start = if (p.direction.isBlank()) "" else p.direction
        buckets.getOrPut("${p.amount}|$start") { mutableListOf() }.add(index)
    }

    val consumed = BooleanArray(items.size)
    val out = ArrayList<CapturedItem>(items.size)
    val sameSourceDuplicates = mutableSetOf<String>()

    items.indices.forEach { i ->
        if (consumed[i]) return@forEach
        val p = parsed[i]
        if (p == null) {
            consumed[i] = true
            out += items[i]
            return@forEach
        }
        val key = "${p.amount}|${if (p.direction.isBlank()) "" else p.direction}"
        val candidates = buckets[key].orEmpty().filter { j ->
            j != i && !consumed[j] && kotlin.math.abs(epochs[i] - epochs[j]) <= WINDOW_MS
        }
        val crossSource = candidates.filter { j ->
            val other = items[j]
            other.row.source != items[i].row.source && reconciles(p, epochs[i], parsed[j]!!, epochs[j])
        }
        val sameSource = candidates.filter { j ->
            val other = items[j]
            other.row.source == items[i].row.source && reconciles(p, epochs[i], parsed[j]!!, epochs[j])
        }
        sameSource.forEach { j ->
            sameSourceDuplicates += items[i].row.id
            sameSourceDuplicates += items[j].row.id
        }

        if (crossSource.isEmpty()) {
            consumed[i] = true
            out += items[i]
            return@forEach
        }

        // Choose the primary record (prefer the one carrying the most parsed fields).
        val group = (listOf(i) + crossSource).distinct()
        group.forEach { consumed[it] = true }
        val primaryIndex = group.maxByOrNull { idx ->
            val f = items[idx].fields
            listOf(
                f.amount != null,
                f.merchant != null,
                f.ref != null,
                f.accountLast4 != null,
                f.categoryHint != null,
                f.balanceAfter != null,
            ).count { it }
        } ?: i
        val primary = items[primaryIndex]
        val others = group.filter { it != primaryIndex }.map { items[it] }
        val mergedSources = (
            (primary.fields.sources.ifEmpty { listOf(primary.row.source) }) +
                others.flatMap { it.fields.sources.ifEmpty { listOf(it.row.source) } }
            ).distinct()
        val mergedFields = primary.fields.copy(
            merchant = primary.fields.merchant ?: others.firstNotNullOfOrNull { it.fields.merchant },
            accountLast4 = primary.fields.accountLast4 ?: others.firstNotNullOfOrNull { it.fields.accountLast4 },
            ref = primary.fields.ref ?: others.firstNotNullOfOrNull { it.fields.ref },
            categoryHint = primary.fields.categoryHint ?: others.firstNotNullOfOrNull { it.fields.categoryHint },
            balanceAfter = primary.fields.balanceAfter ?: others.firstNotNullOfOrNull { it.fields.balanceAfter },
            suggestedKind = primary.fields.suggestedKind ?: others.firstNotNullOfOrNull { it.fields.suggestedKind },
            sources = mergedSources,
            missing = primary.fields.missing.distinct(),
            rawMetadata = primary.fields.rawMetadata + others.fold(emptyMap<String, String>()) { acc, other ->
                acc + other.fields.rawMetadata
            },
        )
        val mergedRow = primary.row.copy(
            possibleDuplicate = false,
            mergedRowIds = (primary.row.mergedRowIds + others.flatMap { listOf(it.row.id) + it.row.mergedRowIds }).distinct(),
        )
        out += primary.copy(row = mergedRow, fields = mergedFields)
    }

    val flagged = if (sameSourceDuplicates.isEmpty()) out else out.map { item ->
        if (item.row.id in sameSourceDuplicates && !item.row.possibleDuplicate) {
            item.copy(row = item.row.copy(possibleDuplicate = true))
        } else {
            item
        }
    }

    // Own-transfer suggestion: opposite directions, same amount, ±5 min, different own accounts.
    val byAmount = flagged.groupBy { it.fields.amount }
    val transferIds = mutableSetOf<String>()
    byAmount.forEach { (amount, group) ->
        if (amount == null || group.size < 2) return@forEach
        for (a in group.indices) {
            for (b in a + 1 until group.size) {
                val x = group[a]
                val y = group[b]
                val xAccount = x.fields.suggestedAccountId ?: continue
                val yAccount = y.fields.suggestedAccountId ?: continue
                if (xAccount == yAccount) continue
                if (x.fields.direction == y.fields.direction) continue
                val dx = epochOfIso(x.row.capturedAt)
                val dy = epochOfIso(y.row.capturedAt)
                if (kotlin.math.abs(dx - dy) > WINDOW_MS) continue
                transferIds += x.row.id
                transferIds += y.row.id
            }
        }
    }
    return if (transferIds.isEmpty()) flagged else flagged.map { item ->
        if (item.row.id in transferIds) item.copy(possibleTransfer = true) else item
    }
}

private const val WINDOW_MS = 300_000L

package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.CapturedFields
import com.ezfinance.app.data.model.CapturedItemRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureReconcileTest {

    private fun item(
        id: String,
        source: String,
        capturedAt: String,
        amount: Double = 250.0,
        direction: String = "debit",
        merchant: String = "Swiggy",
    ) = CapturedItem(
        row = CapturedItemRow(
            id = id,
            userId = "u1",
            dedupHash = "hash-$id",
            source = source,
            sender = if (source == "notification") "com.phonepe.app" else "VM-HDFCBK",
            capturedAt = capturedAt,
        ),
        fields = CapturedFields(
            amount = amount,
            direction = direction,
            merchant = merchant,
            currency = "INR",
            sources = listOf(source),
        ),
    )

    @Test
    fun `cross-source same payment merges into one review item with both sources`() {
        val sms = item("a", "sms_live", "2026-12-20T10:00:00Z")
        val notification = item("b", "notification", "2026-12-20T10:01:00Z")
        val out = reconcileCapturedItems(listOf(sms, notification))
        assertEquals(1, out.size)
        assertEquals(setOf("sms_live", "notification"), out.first().fields.sources.toSet())
        assertEquals(listOf("b"), out.first().row.mergedRowIds)
    }

    @Test
    fun `same-source duplicates are flagged but not merged`() {
        val a = item("a", "sms_live", "2026-12-20T10:00:00Z")
        val b = item("b", "sms_live", "2026-12-20T10:02:00Z", amount = 250.0, merchant = "Swiggy")
        val out = reconcileCapturedItems(listOf(a, b))
        assertEquals(2, out.size)
        assertTrue(out.all { it.row.possibleDuplicate })
        assertTrue(out.all { it.row.mergedRowIds.isEmpty() })
    }

    @Test
    fun `opposite direction own-account pair is flagged possible transfer`() {
        val outItem = item("a", "sms_live", "2026-12-20T10:00:00Z").let {
            it.copy(fields = it.fields.copy(suggestedAccountId = "wallet-1"))
        }
        val inItem = item("b", "notification", "2026-12-20T10:01:00Z", direction = "credit").let {
            it.copy(fields = it.fields.copy(suggestedAccountId = "wallet-2", merchant = "Self transfer"))
        }
        val out = reconcileCapturedItems(listOf(outItem, inItem))
        assertEquals(2, out.size)
        assertTrue(out.all { it.possibleTransfer })
        assertTrue(out.none { it.row.possibleDuplicate })
    }
}

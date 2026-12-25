package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankProfileEngineTest {

    private val demoProfile = bankProfile("demo", "Demo Bank") {
        currency("INR")
        senders("DEMOBK")
        dltHeaders("DEMOBK")
        debitWhen("""\bdebited\b""")
        amount("""(?:Rs\.?|INR)\s*[:.]?\s*([\d,]+(?:\.\d{1,2})?)""")
        merchant("""\bat\s+([A-Za-z][A-Za-z0-9 .&'-]{1,40}?)(?=\s+(?:on|ref|dated)\b|[.;,\n]|$)""")
        account("""(?:A/c|account|card)[^\d]{0,12}(\d{4})\b""")
        reference("""\b(?:Ref|Txn)\s*(?:No\.?)?\s*:?\s*([A-Za-z0-9]{6,20})\b""")
        balance("""\b(?:Avl|Available)\s+Bal(?:ance)?\s*(?:Rs\.?|INR)?\s*[:.]?\s*([\d,]+(?:\.\d{1,2})?)""")
    }

    @Test
    fun `profile matcher handles DLT sender core`() {
        val ctx = ParserContext(sender = "VM-DEMOBK-S", body = "Rs. 10 debited")
        assertTrue(demoProfile.matchesSender(ctx))
        assertFalse(demoProfile.matchesSender(ParserContext(sender = "VM-OTHERBK-S", body = "Rs. 10 debited")))
    }

    @Test
    fun `declarative profile populates full capture contract`() {
        val body = "Rs. 250.00 debited from A/c XX1234 at BIGBAZAAR on 12-08-26. Ref 123456789012. Avl Bal Rs. 5,000.00"
        val ctx = ParserContext(sender = "VM-DEMOBK-S", body = body, timestampMs = 1_700_000_000_000L, source = "sms_live")
        val parsed = BankProfileEngine.parse(demoProfile, ctx)
        assertNotNull(parsed)
        parsed!!
        assertEquals(250.0, parsed.amount, 0.0)
        assertEquals("debit", parsed.direction)
        assertEquals("Demo Bank", parsed.bankName)
        assertEquals("1234", parsed.accountLast4)
        assertEquals("123456789012", parsed.ref)
        assertEquals(5000.0, parsed.balanceAfter!!, 0.0)
        assertEquals("INR", parsed.currency)
        assertEquals(ParserTransactionType.EXPENSE, parsed.transactionType)
        assertEquals(body, parsed.sourceBody)
        assertEquals("VM-DEMOBK-S", parsed.sourceSender)
        assertEquals(1_700_000_000_000L, parsed.timestampEpochMs)
        assertTrue("accountId" in parsed.missing)
    }

    @Test
    fun `declarative profile populates transfer card and available credit fields`() {
        val profile = bankProfile("XFER", "Transfer Bank") {
            currency("INR")
            senders("XFRBK")
            fromAccount("""from\s+A/c\s+XX(\d{4})""")
            toAccount("""to\s+A/c\s+XX(\d{4})""")
            availableCredit("""Avl\s+(?:credit\s+)?limit\s+INR\s*([\d,.]+)""")
            cardWhen("""Credit\s+Card""")
            merchant("""\bto\s+(?!A/c)([A-Za-z][A-Za-z0-9 .&'-]*?)(?=\s+on\b|[.;,]|$)""")
            matchMerchantAlias("ZOMATO", "Zomato India")
            rule("""\btransferred\b""", ParserTransactionType.TRANSFER, "debit", "transfer")
        }
        val body = "Rs 500 transferred from A/c XX1111 to A/c XX2222 to ZOMATO on Credit Card. Avl Limit INR 9,000.00"
        val parsed = BankProfileEngine.parse(profile, ParserContext(sender = "VM-XFRBK-S", body = body))
        assertNotNull(parsed)
        parsed!!
        assertEquals("debit", parsed.direction)
        assertEquals(ParserTransactionType.TRANSFER, parsed.transactionType)
        assertEquals("transfer", parsed.suggestedKind)
        assertEquals("1111", parsed.fromAccount)
        assertEquals("2222", parsed.toAccount)
        assertEquals("Zomato India", parsed.merchant)
        assertTrue(parsed.isFromCard)
        assertEquals(9000.0, parsed.reportedAvailableCredit!!, 0.0)
        assertEquals("INR", parsed.reportedAvailableCreditCurrency)
    }
}

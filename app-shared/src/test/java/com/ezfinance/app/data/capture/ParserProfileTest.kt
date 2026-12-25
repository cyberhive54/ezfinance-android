package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserProfileTest {

    @Test
    fun `hdfc credit card spend is a debit with CREDIT raw type`() {
        val parsed = ParserRegistry.parse(
            "VM-HDFCBK",
            "Thank you for using your HDFC Bank Credit Card ending 8899 for USD 42.50 at OPENAI on 14-12-26.",
        )
        assertNotNull(parsed)
        parsed!!
        assertEquals(42.50, parsed.amount, 0.0)
        assertEquals("debit", parsed.direction)
        assertEquals("USD", parsed.currency)
        assertEquals(ParserTransactionType.CREDIT, parsed.transactionType)
        assertEquals("HDFC Bank", parsed.bankName)
        assertEquals("OPENAI", parsed.merchant)
        assertEquals("8899", parsed.accountLast4)
    }

    @Test
    fun `upcoming and failed messages never book from a profile`() {
        assertNull(
            ParserRegistry.parse(
                "VM-HDFCBK",
                "Reminder: Rs.5,000.00 will be debited from your A/c XX1234 on 15-Aug-26 towards HOME LOAN EMI.",
            ),
        )
        assertNull(
            ParserRegistry.parse(
                "VM-HDFCBK",
                "Your payment of Rs.899.00 to SWIGGY has failed. No amount has been debited from A/c XX1234.",
            ),
        )
    }

    @Test
    fun `generic verified indian header fallback resolves amount and bank`() {
        val parsed = ParserRegistry.parse(
            "VM-AUBANK-S",
            "Rs. 250.00 debited from A/c XX1234 at BIGBAZAAR on 12-08-26.",
        )
        assertNotNull(parsed)
        parsed!!
        assertEquals(250.0, parsed.amount, 0.0)
        assertEquals("debit", parsed.direction)
        assertTrue(!parsed.bankName.isNullOrBlank())
    }

    @Test
    fun `profile registry is ordered with specific indian banks before fallback`() {
        val ids = BankProfiles.all.map { it.id }
        assertEquals("IN_VERIFIED", ids.last())
        assertTrue(ids.indexOf("HDFC") < ids.indexOf("IN_VERIFIED"))
    }

    @Test
    fun `credit card bill and due reminders never parse as a debit`() {
        assertNull(
            ParserRegistry.parse(
                "VM-HDFCBK",
                "Your HDFC Bank Credit Card bill of INR 12,000 is due on 28-12-26.",
            ),
        )
        assertNull(
            ParserRegistry.parse(
                "VM-HDFCBK",
                "Reminder: Rs.500 is due on 15-Aug-26 from your HDFC Bank A/c XX1234.",
            ),
        )
    }

    @Test
    fun `mixed debit and credit cues resolve as debit`() {
        val parsed = ParserRegistry.parse(
            "VM-HDFCBK",
            "Rs.500.00 debited from A/c XX1234 at SWIGGY on 12-08-26. Cashback of Rs.20.00 credited to your account.",
        )
        assertNotNull(parsed)
        assertEquals("debit", parsed!!.direction)
        assertEquals(ParserTransactionType.EXPENSE, parsed.transactionType)
    }
}

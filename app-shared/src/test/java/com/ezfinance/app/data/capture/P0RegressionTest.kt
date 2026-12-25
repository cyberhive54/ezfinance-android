package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class P0RegressionTest {

    @Test
    fun `hdfc reversal is review-only not a booked card spend`() {
        val parsed = ParserRegistry.parse(
            "VM-HDFCCC-S",
            "Transaction Reversed! On HDFC Bank CREDIT Card xx5555 Amt: Rs.862.16 By AMAZON on 2026-08-21 05:20:26",
        )
        assertNotNull(parsed)
        assertEquals("", parsed!!.direction)
        assertEquals(862.16, parsed.amount, 0.0)
        assertEquals("5555", parsed.accountLast4)
    }

    @Test
    fun `hdfc upi credit vpa merchant is extracted not reference text`() {
        val parsed = ParserRegistry.parse(
            "VM-HDFCBK-S",
            "HDFC Bank: Rs.1.00 credited to a/c XXXXXX2002 on 23-08-26 by a/c linked to VPA example@fam (UPI Ref No 123456789012).",
        )
        assertNotNull(parsed)
        assertEquals("example", parsed!!.merchant)
        assertEquals("credit", parsed.direction)
        assertEquals(1.0, parsed.amount, 0.0)
    }

    @Test
    fun `balance alert and promo catalog are not staged as review transactions`() {
        assertNull(
            ParserRegistry.parse(
                "VM-HDFCBK-S",
                "Avl Bal in HDFC Bank A/c XX4412 as on 01-12-26 is INR 29,593.00. Download statement via mobile app.",
            ),
        )
        assertNull(
            ParserRegistry.parse(
                "VM-HDFCBK-S",
                "Swiggy: When energy dips, munch on this! Buy Masala Paneer Roll (1 pc) @ Rs. 69. Order now & get flat 20% off!",
            ),
        )
    }
}

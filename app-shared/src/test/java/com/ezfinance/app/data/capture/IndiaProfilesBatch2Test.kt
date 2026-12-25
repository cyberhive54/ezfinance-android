package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndiaProfilesBatch2Test {

    private fun parse(sender: String, body: String): ParsedCapture {
        val parsed = ParserRegistry.parse(sender, body)
        assertNotNull("Expected parse for $body", parsed)
        return parsed!!
    }

    @Test
    fun `payzapp wallet takes precedence over hdfc and is a mobile wallet`() {
        val parsed = parse(
            "VM-HDFCBK",
            "Rs.8500 Deducted\nFrom PayZapp Wallet\nOn 04-12-2026 19:49:34\nBal: Rs.4136.18",
        )
        assertEquals(8500.0, parsed.amount, 0.0)
        assertEquals("debit", parsed.direction)
        assertEquals("PayZapp Wallet", parsed.bankName)
        assertTrue(parsed.isMobileWallet)
        assertEquals(4136.18, parsed.balanceAfter!!, 0.0)
    }

    @Test
    fun `bandhan credit extracts account interest and clear balance`() {
        val parsed = parse(
            "VM-BDNSMS-S",
            "Dear Customer, your account XXXXXXXXXX1234 is credited with INR 3.00 on 01-OCT-2025 towards interest. Clear Bal is INR 30,123.00. Bandhan Bank",
        )
        assertEquals(3.0, parsed.amount, 0.0)
        assertEquals("credit", parsed.direction)
        assertEquals("Bandhan Bank", parsed.bankName)
        assertEquals("1234", parsed.accountLast4)
        assertEquals("Interest", parsed.merchant)
        assertEquals(30123.0, parsed.balanceAfter!!, 0.0)
    }

    @Test
    fun `cred card payment is a transfer with card merchant`() {
        val parsed = parse(
            "VM-CREDIN-S",
            "Payment of Rs.5,000 has been successfully credited towards your ICICI Bank Credit Card. Your payment was settled in 3 seconds - CRED",
        )
        assertEquals(5000.0, parsed.amount, 0.0)
        assertEquals("debit", parsed.direction)
        assertEquals(ParserTransactionType.TRANSFER, parsed.transactionType)
        assertEquals("transfer", parsed.suggestedKind)
        assertEquals("ICICI Bank Credit Card", parsed.merchant)
        assertEquals("CRED", parsed.bankName)
    }

    @Test
    fun `onecard booking is a credit-card spend`() {
        val parsed = parse(
            "CP-ONECRD-S",
            "You've made a booking of Rs. 1,250.00 on MYNTRA on card ending 4321",
        )
        assertEquals(1250.0, parsed.amount, 0.0)
        assertEquals("debit", parsed.direction)
        assertEquals(ParserTransactionType.CREDIT, parsed.transactionType)
        assertEquals("MYNTRA", parsed.merchant)
        assertEquals("4321", parsed.accountLast4)
        assertTrue(parsed.isFromCard)
    }

    @Test
    fun `suryoday card spend reports available credit and no fake merchant`() {
        val parsed = parse(
            "VM-SSFBNK-T",
            "Rs 553.00 spent on Stable Money Suryoday SFB CC 1111 on 20-10-2026 at 23:38:50. Avlb Rs 41628.18 Not you SMS BLOCK CC 1111",
        )
        assertEquals(553.0, parsed.amount, 0.0)
        assertEquals("debit", parsed.direction)
        assertEquals(ParserTransactionType.CREDIT, parsed.transactionType)
        assertEquals("1111", parsed.accountLast4)
        assertTrue(parsed.isFromCard)
        assertEquals(41628.18, parsed.creditLimit!!, 0.0)
        assertNull(parsed.reportedAvailableCredit)
        assertNull(parsed.merchant)
    }

    @Test
    fun `lazypay payment defaults to credit-type debit and normalizes merchant`() {
        val parsed = parse(
            "BP-LZYPAY-S",
            "Your payment of Rs. 235.76 for txn TXN512924131 on Zepto Marketplace was successful.",
        )
        assertEquals(235.76, parsed.amount, 0.0)
        assertEquals("debit", parsed.direction)
        assertEquals(ParserTransactionType.CREDIT, parsed.transactionType)
        assertEquals("Zepto", parsed.merchant)
        assertEquals("TXN512924131", parsed.ref)
    }

    @Test
    fun `airtel payments bank debit extracts txn id and balance`() {
        val parsed = parse(
            "AD-AIRBNK-S",
            "Rs. 5.00 debited from Airtel Payments Bank a/c Txn ID 560992310006 Bal:15.56 Call 180023400 for help",
        )
        assertEquals(5.0, parsed.amount, 0.0)
        assertEquals("debit", parsed.direction)
        assertEquals("Airtel Payments Bank Transaction", parsed.merchant)
        assertEquals("560992310006", parsed.ref)
        assertEquals(15.56, parsed.balanceAfter!!, 0.0)
    }

    @Test
    fun `jio and jupiter and uco and nsdl and idbi parse core formats`() {
        val jio = parse(
            "VM-JIOPBS-S",
            "Rs. 1170.00 Sent from JPB A/c x4288 UPI/DR/520300007125/AMAN KUMAR",
        )
        assertEquals(1170.0, jio.amount, 0.0)
        assertEquals("debit", jio.direction)
        assertEquals("4288", jio.accountLast4)
        assertEquals("AMAN KUMAR", jio.merchant)
        assertEquals("520300007125", jio.ref)

        val jupiter = parse(
            "VM-JTEDGE-S",
            "Rs.130.00 debited to your Edge CSB Bank RuPay Credit Card ending 6852 on 12-08-26",
        )
        assertEquals(130.0, jupiter.amount, 0.0)
        assertEquals("debit", jupiter.direction)
        assertEquals(ParserTransactionType.CREDIT, jupiter.transactionType)
        assertEquals("6852", jupiter.accountLast4)
        assertEquals("Jupiter", jupiter.bankName)

        val uco = parse(
            "VM-UCOBNK-S",
            "A/c XX1111 Debited with Rs.2000.00 on 21-09-2025 by UCO-UPI.Avl Bal Rs.11111.11. Report Dispute https://spgrs.ucoonline.in/Home_Page.jsp",
        )
        assertEquals(2000.0, uco.amount, 0.0)
        assertEquals("debit", uco.direction)
        assertEquals("1111", uco.accountLast4)
        assertEquals("UPI Transfer", uco.merchant)
        assertEquals(11111.11, uco.balanceAfter!!, 0.0)

        val nsdl = parse(
            "VM-NSDLPB-S",
            "Rs.100 debited from A/c XX1234 for linked merchant.name@oksbi. UPI Ref 122345526539",
        )
        assertEquals(100.0, nsdl.amount, 0.0)
        assertEquals("debit", nsdl.direction)
        assertEquals("1234", nsdl.accountLast4)
        assertEquals("merchant.name", nsdl.merchant)
        assertEquals("122345526539", nsdl.ref)

        val idbi = parse(
            "VM-IDBIBK-S",
            "IDBI Bank Acct XX1234 debited for Rs 1040.00 on 12-08-26 towards ZOMATO for food. Bal Rs 3694.38",
        )
        assertEquals(1040.0, idbi.amount, 0.0)
        assertEquals("debit", idbi.direction)
        assertEquals("1234", idbi.accountLast4)
        assertEquals("ZOMATO", idbi.merchant)
        assertEquals(3694.38, idbi.balanceAfter!!, 0.0)
    }
}

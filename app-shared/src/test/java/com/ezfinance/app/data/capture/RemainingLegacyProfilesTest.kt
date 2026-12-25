package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemainingLegacyProfilesTest {

    private fun parse(sender: String, body: String): ParsedCapture {
        val parsed = ParserRegistry.parse(sender, body, packageName = sender.takeIf { it.contains('.') })
        assertNotNull("Expected parse for sender=$sender body=$body", parsed)
        return parsed!!
    }

    @Test
    fun `all legacy profiles are represented with unique ids`() {
        val ids = BankProfiles.all.map { it.id }
        assertEquals("Duplicate profile ids: ${ids.groupingBy { it }.eachCount().filter { it.value > 1 }}", ids.size, ids.distinct().size)
        assertTrue("Expected at least 185 profiles, got ${ids.size}", ids.size >= 185)
        assertEquals("IN_VERIFIED", ids.last())
    }

    @Test
    fun `remaining indian bank and app profiles parse`() {
        val boi = parse(
            "AD-BOIIND-S",
            "Rs.200.00 debited from A/c XX1234 at ZOMATO on 12-08-26. Avl Bal Rs 500.00",
        )
        assertEquals(200.0, boi.amount, 0.0)
        assertEquals("debit", boi.direction)
        assertEquals("Bank of India", boi.bankName)
        assertEquals("1234", boi.accountLast4)

        // Legacy HDFC MF parser rejects this body (no SIP/folio/NAV cue); HDFC Bank parser
        // claims it and classifies the mutual-fund debit as INVESTMENT.
        val hdfcMf = parse("VM-HDFCMF-S", "Rs 1000.00 debited towards HDFC Mutual Fund on 12-08-26")
        assertEquals("HDFC Bank", hdfcMf.bankName)
        assertEquals(ParserTransactionType.INVESTMENT, hdfcMf.transactionType)
        assertEquals(1000.0, hdfcMf.amount, 0.0)

        val slice = parse("com.slice.pay", "Rs 250.00 spent at SWIGGY on 12-08-26")
        assertEquals("Slice", slice.bankName)
        assertEquals("debit", slice.direction)

        val paytm = parse("net.one97.paytm", "Rs 120.00 paid to ZOMATO on 12-08-26")
        assertEquals("Paytm", paytm.bankName)
        assertEquals("debit", paytm.direction)

        val gpay = parse("com.google.android.apps.nbu.paisa.user", "Rs 80.00 paid to SWIGGY on 12-08-26")
        assertEquals("Google Pay", gpay.bankName)
        assertEquals("debit", gpay.direction)

        val amazon = parse("com.amazon.mshop.android.shopping", "Rs 500.00 spent at Amazon on 12-08-26")
        assertEquals("Amazon Pay", amazon.bankName)
    }

    @Test
    fun `phonepe wallet still wins over generic phonepe package profile`() {
        val wallet = parse(
            "com.phonepe.app",
            "You've paid Rs.14.36 via PhonePe wallet for SHOP NAME. Remaining balance: Rs.0",
        )
        assertEquals("PhonePe Wallet", wallet.bankName)
        assertTrue(wallet.isMobileWallet)
        assertEquals(14.36, wallet.amount, 0.0)

        val upi = parse("com.phonepe.app", "Paid Rs 250.00 to SWIGGY on 12-08-26")
        assertEquals("PhonePe", upi.bankName)
        assertEquals("debit", upi.direction)
    }

    @Test
    fun `international profiles parse representative markets`() {
        val nepal = parse(
            "NSBI_ALERT",
            "NPR 1,000.00 debited from your account 1234567890 on 12-08-26",
        )
        assertEquals("Nepal SBI Bank", nepal.bankName)
        assertEquals("NPR", nepal.currency)
        assertEquals(1000.0, nepal.amount, 0.0)

        val uae = parse(
            "VM-FAB-S",
            "AED 100.00 spent at CARREFOUR on 12-08-26. Available Balance AED 5,000.00",
        )
        assertEquals("First Abu Dhabi Bank", uae.bankName)
        assertEquals("AED", uae.currency)
        assertEquals("debit", uae.direction)
        assertEquals(100.0, uae.amount, 0.0)

        val us = parse("VM-CHASE-S", "\$25.00 spent at STARBUCKS on 12-08-26")
        assertEquals("Chase", us.bankName)
        assertEquals("USD", us.currency)
        assertEquals("debit", us.direction)

        val uk = parse("CHASEUK", "£1,000.00 just landed in your account from ACME LTD")
        assertEquals("Chase UK", uk.bankName)
        assertEquals("GBP", uk.currency)
        assertEquals("credit", uk.direction)

        val nigeria = parse("ACCESSBANK", "NGN 5,000.00 debited from your account 0123456789")
        assertEquals("Access Bank", nigeria.bankName)
        assertEquals("NGN", nigeria.currency)
        assertEquals("debit", nigeria.direction)

        val kenya = parse("MPESA", "KES 500.00 sent to JOHN DOE on 12-08-26")
        assertEquals("M-PESA", kenya.bankName)
        assertEquals("KES", kenya.currency)
        assertEquals("debit", kenya.direction)

        val thai = parse("BBL", "THB 250.00 spent at CENTRAL on 12-08-26")
        assertEquals("Bangkok Bank", thai.bankName)
        assertEquals("THB", thai.currency)
        assertEquals("debit", thai.direction)
    }
}

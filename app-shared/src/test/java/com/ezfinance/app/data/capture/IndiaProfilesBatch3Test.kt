package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndiaProfilesBatch3Test {

    private fun parse(sender: String, body: String): ParsedCapture {
        val parsed = ParserRegistry.parse(sender, body)
        assertNotNull("Expected parse for $body", parsed)
        return parsed!!
    }

    @Test
    fun `pnb debit and bobcard spend parse core fields`() {
        val pnb = parse(
            "VM-PNBSMS-S",
            "A/c XX1234 is debited for Rs 7519.00 on 12-08-26 by UPI. RRN-123456789012 Avl Bal Rs 50000.00",
        )
        assertEquals(7519.0, pnb.amount, 0.0)
        assertEquals("debit", pnb.direction)
        assertEquals("Punjab National Bank", pnb.bankName)
        assertEquals("1234", pnb.accountLast4)
        assertEquals("123456789012", pnb.ref)
        assertEquals(50000.0, pnb.balanceAfter!!, 0.0)

        val bob = parse(
            "VM-BOBSMS-S",
            "ALERT: INR 1,250.00 is spent on your BOBCARD ending 1234 on 12-08-26. Available credit limit is Rs 42,981.46",
        )
        assertEquals(1250.0, bob.amount, 0.0)
        assertEquals("debit", bob.direction)
        assertEquals(ParserTransactionType.CREDIT, bob.transactionType)
        assertEquals("Bank of Baroda", bob.bankName)
        assertEquals("1234", bob.accountLast4)
        assertEquals(42981.46, bob.creditLimit!!, 0.0)
    }

    @Test
    fun `canara compact dr and union short form parse merchant ref and balance`() {
        val canara = parse(
            "VM-CANBNK-S",
            "A/c XX1234 Dr. INR 500.00 on 12-08-26 to SWIGGY; UPI Ref 123456789012. Avail.bal INR 1,092.62",
        )
        assertEquals(500.0, canara.amount, 0.0)
        assertEquals("debit", canara.direction)
        assertEquals("Canara Bank", canara.bankName)
        assertEquals("SWIGGY", canara.merchant)
        assertEquals("1234", canara.accountLast4)
        assertEquals("123456789012", canara.ref)
        assertEquals(1092.62, canara.balanceAfter!!, 0.0)

        val union = parse(
            "VM-UNIONB-S",
            "A/c*1234 Dr Rs166.00 on 15-11-26 by MB 6685456898 PAYEE, Bal Rs137.57",
        )
        assertEquals(166.0, union.amount, 0.0)
        assertEquals("debit", union.direction)
        assertEquals("Union Bank of India", union.bankName)
        assertEquals("PAYEE", union.merchant)
        assertEquals("1234", union.accountLast4)
        assertEquals("6685456898", union.ref)
        assertEquals(137.57, union.balanceAfter!!, 0.0)
    }

    @Test
    fun `indusind credit card spend reports limit and rrn`() {
        val parsed = parse(
            "VM-INDUSB-S",
            "INR 250.00 spent on IndusInd Bank Credit Card XX1234 at SWIGGY. Avl Lmt: INR 45,000.00. RRN: 519766155631",
        )
        assertEquals(250.0, parsed.amount, 0.0)
        assertEquals("debit", parsed.direction)
        assertEquals(ParserTransactionType.CREDIT, parsed.transactionType)
        assertEquals("SWIGGY", parsed.merchant)
        assertEquals("1234", parsed.accountLast4)
        assertEquals("519766155631", parsed.ref)
        assertEquals(45000.0, parsed.creditLimit!!, 0.0)
    }

    @Test
    fun `idfc and yes bank parse balance reference and card fields`() {
        val idfc = parse(
            "VM-IDFCBK-S",
            "Your A/C XXXXXXXX1234 is debited by INR 68.00 on 06/08/25 17:36. New Bal :INR 5,000.00 UPI:123456789012",
        )
        assertEquals(68.0, idfc.amount, 0.0)
        assertEquals("debit", idfc.direction)
        assertEquals("IDFC First Bank", idfc.bankName)
        assertEquals("1234", idfc.accountLast4)
        assertEquals(5000.0, idfc.balanceAfter!!, 0.0)
        assertEquals("123456789012", idfc.ref)

        val yes = parse(
            "VM-YESBNK-S",
            "INR 300.00 spent on YES BANK Card XXXXX @UPI_AMAZON INDIA 12-08-2026 10:00. Avl Lmt INR 45,000.00 SMS BLKCC 4321",
        )
        assertEquals(300.0, yes.amount, 0.0)
        assertEquals("debit", yes.direction)
        assertEquals(ParserTransactionType.CREDIT, yes.transactionType)
        assertEquals("AMAZON INDIA", yes.merchant)
        assertEquals("4321", yes.accountLast4)
        assertEquals(45000.0, yes.creditLimit!!, 0.0)
    }

    @Test
    fun `federal and au small finance parse upi debits`() {
        val federal = parse(
            "AD-FEDBNK-S",
            "Rs 34.51 debited via UPI on 08-05-2025 13:48:03 to VPA swiggy@okaxis. Ref No 123456789012. Avl Bal Rs 500.00",
        )
        assertEquals(34.51, federal.amount, 0.0)
        assertEquals("debit", federal.direction)
        assertEquals("Federal Bank", federal.bankName)
        assertEquals("Swiggy", federal.merchant)
        assertEquals("123456789012", federal.ref)
        assertEquals(500.0, federal.balanceAfter!!, 0.0)

        val au = parse(
            "VM-AUBANK-S",
            "Debited INR 750.00 from A/c X7013 on 12-08-2026 Ref UPI/DR/123456789012/ZOMATO/IFSC/123456. Bal INR 10,000.00",
        )
        assertEquals(750.0, au.amount, 0.0)
        assertEquals("debit", au.direction)
        assertEquals("AU Small Finance Bank", au.bankName)
        assertEquals("ZOMATO", au.merchant)
        assertEquals("7013", au.accountLast4)
        assertEquals(10000.0, au.balanceAfter!!, 0.0)
    }

    @Test
    fun `equitas indian and karnataka parse styles`() {
        val equitas = parse(
            "VM-EQUTAS-S",
            "INR 123.00 debited via UPI from Equitas A/c 1234 -Ref:571987071234 on 19-12-25 to SWIGGY. Avl Bal is INR 5,000.00",
        )
        assertEquals(123.0, equitas.amount, 0.0)
        assertEquals("debit", equitas.direction)
        assertEquals("Equitas Small Finance Bank", equitas.bankName)
        assertEquals("SWIGGY", equitas.merchant)
        assertEquals("1234", equitas.accountLast4)
        assertEquals("571987071234", equitas.ref)
        assertEquals(5000.0, equitas.balanceAfter!!, 0.0)

        val indian = parse(
            "VM-INDBNK-S",
            "Sent Rs.440.00 from A/c XX1234 to NARMADA FOODS.RRN 213416112187. Avl Bal Rs. 50000.00",
        )
        assertEquals(440.0, indian.amount, 0.0)
        assertEquals("debit", indian.direction)
        assertEquals("Indian Bank", indian.bankName)
        assertEquals("NARMADA FOODS", indian.merchant)
        assertEquals("1234", indian.accountLast4)
        assertEquals("213416112187", indian.ref)
        assertEquals(50000.0, indian.balanceAfter!!, 0.0)

        val karnataka = parse(
            "VM-KBLBNK-S",
            "Your Account x001234x has been DEBITED for Rs.6368/- on 12-08-26 trf to SK FAST FOOD CORNER. UPI:6*********39.For dispute call",
        )
        assertEquals(6368.0, karnataka.amount, 0.0)
        assertEquals("debit", karnataka.direction)
        assertEquals("Karnataka Bank", karnataka.bankName)
        assertEquals("SK FAST FOOD CORNER", karnataka.merchant)
        assertEquals("1234", karnataka.accountLast4)
        assertNull(karnataka.ref)
    }

    @Test
    fun `central city union and jk bank parse and jk hashes like legacy`() {
        val central = parse(
            "VM-CENTBK-S",
            "Dear Customer, your A/c XX3113 is debited by Rs.100.50 on 12-08-26 via UPI to ZOMATO. Total Bal Rs.5000.00 CR. Ref No.541986000003 -CBoI",
        )
        assertEquals(100.5, central.amount, 0.0)
        assertEquals("debit", central.direction)
        assertEquals("Central Bank of India", central.bankName)
        assertEquals("ZOMATO", central.merchant)
        assertEquals("3113", central.accountLast4)
        assertEquals("541986000003", central.ref)
        assertEquals(5000.0, central.balanceAfter!!, 0.0)

        val cub = parse(
            "VM-CUBLTD-S",
            "Your a/c no. XXXXXXXXXXXXXXX is debited for Rs.111.00 on 01-09-2025 and credited to a/c no. YYYYYYYYYYYYYYY (UPI Ref no 123456789012)",
        )
        assertEquals(111.0, cub.amount, 0.0)
        assertEquals("debit", cub.direction)
        assertEquals("City Union Bank", cub.bankName)
        assertEquals("123456789012", cub.ref)

        val jkBody =
            "Rs 5,000.00 has been debited from your A/c XXXXXXXX9651 towards ZOMATO. Available Bal is INR 25,000.00. at 10:43 Ref No: 987654321012"
        val jk = parse("AD-JKBANK-S", jkBody)
        assertEquals(5000.0, jk.amount, 0.0)
        assertEquals("debit", jk.direction)
        assertEquals("JK Bank", jk.bankName)
        assertEquals("ZOMATO", jk.merchant)
        assertEquals("9651", jk.accountLast4)
        assertEquals("987654321012", jk.ref)
        assertEquals(25000.0, jk.balanceAfter!!, 0.0)
        assertEquals(
            ParserHashing.md5Hex("JKBANK|5000.00|REF:987654321012|TIME:10:43"),
            jk.transactionHash,
        )
        assertTrue(jk.transactionHash!!.length == 32)
    }
}

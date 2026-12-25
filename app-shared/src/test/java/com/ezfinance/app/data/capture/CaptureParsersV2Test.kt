package com.ezfinance.app.data.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Behaviour tests for the v2 SMS pipeline and the v8 voice contract (missing fields, confidence, JSON). */
class CaptureParsersV2Test {

    private val today: LocalDate = LocalDate.of(2026, 12, 16)
    private val contacts = listOf("Rahul Sharma", "Aman Gupta", "Meera Nair")

    // ---------- CaptureParser v2 ----------

    @Test
    fun `failed payment is never a debit`() {
        assertNull(ParserRegistry.parse("VM-HDFCBK", "Your payment of Rs.899.00 to SWIGGY has failed. No amount has been debited from A/c XX1234."))
    }

    @Test
    fun `upcoming pre-notice is never a debit`() {
        assertNull(ParserRegistry.parse("VM-HDFCBK", "Reminder: Rs.5,000.00 will be debited from your A/c XX1234 on 15-Aug-26 towards HOME LOAN EMI."))
    }

    @Test
    fun `balance clause is masked so the spend is the amount`() {
        val parsed = ParserRegistry.parse("VM-HDFCBK", "Bal Rs 5,000. Spent Rs 250 at BIGBAZAAR on 12-08-26.")
        assertNotNull(parsed)
        assertEquals(250.0, parsed!!.amount, 0.0)
        assertEquals("debit", parsed.direction)
    }

    @Test
    fun `over-cap amount is review-only, never booked`() {
        val parsed = ParserRegistry.parse("VM-HDFCBK", "Rs.5,00,00,000 debited from A/c XX1234 towards SETTLEMENT on 12-08-26.")
        assertNotNull(parsed)
        assertEquals("", parsed!!.direction)
    }

    @Test
    fun `currency-less debited-by amount is read`() {
        val parsed = ParserRegistry.parse("VM-SBIBK", "Dear UPI user A/C X5678 debited by 420.50 on date 12Aug26 trf to COFFEE SHOP Refno 123456789003.")
        assertEquals(420.50, parsed!!.amount, 0.0)
        assertEquals("debit", parsed.direction)
    }

    @Test
    fun `colon form Rs colon is read`() {
        val parsed = ParserRegistry.parse("VM-UNIONB", "A/c *9172 Debited for Rs:50.00 on 11-08-2026 by Mob Bk ref no 123456789007 Avl Bal Rs:1870.55.")
        assertEquals(50.0, parsed!!.amount, 0.0)
    }

    @Test
    fun `noun form Debit INR is a debit`() {
        val parsed = ParserRegistry.parse("VM-AXISBK", "Debit INR 500.00 A/c no. XX8926 on 12-08-26. Info- UPI/P2M/123456789004/ZOMATO. Avl Bal- INR 5,000.00")
        assertEquals(500.0, parsed!!.amount, 0.0)
        assertEquals("debit", parsed.direction)
    }

    @Test
    fun `refund reads as credit, not debit`() {
        val parsed = ParserRegistry.parse("VM-HDFCCC", "Rs.1,299.00 has been refunded to your HDFC Bank Card x1234 by AMAZON.")
        assertNotNull(parsed)
        assertEquals("credit", parsed!!.direction)
    }

    @Test
    fun `review contract exposes missing accountId and valid JSON`() {
        val parsed = ParserRegistry.parse("VM-HDFCBK", "Rs.250.00 debited from A/c XX1234 at BIGBAZAAR on 12-08-26.")
        assertNotNull(parsed)
        assertTrue("accountId" in parsed!!.missing)
        assertTrue(parsed.needsFollowUp)
        val json = parsed.toJsonString()
        assertTrue(json.contains("\"missing\":["))
        assertTrue(json.contains("\"confidence\":{"))
        assertEquals(250.0, parsed.amount, 0.0)
    }

    // ---------- VoiceParser v8 ----------

    @Test
    fun `voice missing fields drive the follow-up contract`() {
        val parsed = parseVoice("Add an expense for chai", contacts, emptyList(), today)
        assertTrue("amount" in parsed.missing)
        assertTrue("accountId" in parsed.missing)
        assertTrue(parsed.needsFollowUp)
        assertTrue(parsed.toJsonString().contains("\"missing\":["))
    }

    @Test
    fun `borrowed phrases are money in`() {
        assertEquals("in", parseVoice("Rahul se 500 udhar liye", contacts, emptyList(), today).direction)
        assertEquals("in", parseVoice("took 900 from Aman to cover cab fare", contacts, emptyList(), today).direction)
    }

    @Test
    fun `refund is money in`() {
        assertEquals("in", parseVoice("refund aaya 2000 rupay", contacts, emptyList(), today).direction)
    }

    @Test
    fun `future give-back stays money out`() {
        assertEquals("out", parseVoice("Siddharth ko 500 dekar aaya wapas dega", contacts, emptyList(), today).direction)
    }

    @Test
    fun `Devanagari tokens survive and amounts parse`() {
        val parsed = parseVoice("राहुल को 500 दिए", contacts, emptyList(), today)
        assertEquals(500.0, parsed.amount!!, 0.0)
    }

    @Test
    fun `saade saat sau is seven hundred fifty`() {
        assertEquals(750.0, parseVoice("saade saat sau ka lunch liya", contacts, emptyList(), today).amount!!, 0.0)
    }

    @Test
    fun `k-notation amounts parse`() {
        assertEquals(5000.0, parseVoice("5k movie tickets pe kharch kiya", contacts, emptyList(), today).amount!!, 0.0)
    }

    @Test
    fun `paid half is halved`() {
        val parsed = parseVoice("Paid half to Vikram, total was 150, paid half yesterday", contacts, emptyList(), today)
        assertEquals(75.0, parsed.amount!!, 0.0)
    }

    // ---------- Regression & security fixes ----------

    @Test
    fun `json serialization escapes newlines quotes and backslashes cleanly`() {
        val sms = ParsedCapture(
            amount = 42.0,
            direction = "debit",
            merchant = "Cafe \"O'Brien\"\nLine2\\end",
            ref = "R\"1\\2\n3",
            confidences = mapOf("amount" to 95),
            missing = listOf("accountId"),
        )
        val smsDecoded = kotlinx.serialization.json.Json.parseToJsonElement(sms.toJsonString())
        assertNotNull(smsDecoded)

        val voice = parseVoice("lunch \"special\"\npaid 250 yesterday", contacts, emptyList(), today)
            .copy(note = "Split line 1\n\"quote\"\\slash")
        val voiceJson = voice.toJsonString()
        val voiceDecoded = kotlinx.serialization.json.Json.parseToJsonElement(voiceJson)
        assertNotNull(voiceDecoded)
        assertTrue(voiceJson.contains("\\\"quote\\\""))
        assertTrue(voiceJson.contains("\\n"))
    }

    @Test
    fun `usd spend with inr available balance picks USD and debit amount`() {
        val body = "Spent $20.50 at OPENAI on HDFC Card XX1234 on 12-08-26. Avl Bal INR 40,000.00"
        val parsed = ParserRegistry.parse("AX-HDFCBK", body)
        assertNotNull(parsed)
        assertEquals("USD", parsed!!.currency)
        assertEquals(20.50, parsed.amount, 0.0)
        assertEquals("debit", parsed.direction)
        assertEquals(40000.0, parsed.balanceAfter!!, 0.0)
    }

    @Test
    fun `balance with Rs colon is parsed cleanly`() {
        val parsed = ParserRegistry.parse("VM-UNIONB", "A/c *9172 Debited for Rs:50.00 on 11-08-2026 by Mob Bk ref no 123456789007 Avl Bal Rs:1870.55.")
        assertNotNull(parsed)
        assertEquals(1870.55, parsed!!.balanceAfter!!, 0.0)
    }

    @Test
    fun `paid using credit card is debit while statement generated is rejected`() {
        val debit = ParserRegistry.parse("AX-ICICIB", "Paid Rs.850.00 to ZOMATO using ICICI Credit Card XX4321. View mini statement in app.")
        assertNotNull(debit)
        assertEquals("debit", debit!!.direction)
        assertEquals(850.0, debit.amount, 0.0)

        assertNull(ParserRegistry.parse("VM-HDFCCC", "Your HDFC Credit Card statement is generated for Rs.12,400.00."))
    }

    @Test
    fun `future credit notice is skipped and over-cap credit downgrades to review-only`() {
        assertNull(ParserRegistry.parse("VM-HDFCBK", "Cashback of Rs.250.00 will be credited to your A/c XX1234 within 7 days."))
        val creditedCashback = ParserRegistry.parse("VM-HDFCBK", "Rs.150.00 cashback credited to your HDFC Bank Card XX1234.")
        assertNotNull(creditedCashback)
        assertEquals("credit", creditedCashback!!.direction)

        val overCapCredit = ParserRegistry.parse("VM-HDFCBK", "INR 10,00,000.00 credited to your A/c XX1234 on 12-08-26.")
        assertNotNull(overCapCredit)
        assertEquals("", overCapCredit!!.direction)
    }

    @Test
    fun `reversal preserves currency and merchant`() {
        val rev = ParserRegistry.parse("AX-HDFCBK", "Reversal of USD 45.00 at STEAM on Card XX1234.")
        assertNotNull(rev)
        assertEquals("", rev!!.direction)
        assertEquals("USD", rev.currency)
        assertEquals("STEAM", rev.merchant)
        assertEquals(45.0, rev.amount, 0.0)
    }

    @Test
    fun `voice seventy, sava sau, standalone dhai, date vs amount, and income missing accountId`() {
        assertEquals(70.0, parseVoice("sattar rupay chai", contacts, emptyList(), today).amount!!, 0.0)
        assertEquals(70.0, parseVoice("spent seventy rupees on coffee", contacts, emptyList(), today).amount!!, 0.0)
        assertEquals(70.0, parseVoice("सत्तर रुपए चाय", contacts, emptyList(), today).amount!!, 0.0)
        assertEquals(125.0, parseVoice("sava sau rupay kharch", contacts, emptyList(), today).amount!!, 0.0)
        assertEquals(2.5, parseVoice("dhai rupay ka toffee", contacts, emptyList(), today).amount!!, 0.0)
        assertEquals(500.0, parseVoice("15 ko 500 kharch kiye", contacts, emptyList(), today).amount!!, 0.0)

        val inc = parseVoice("salary mili 50000", contacts, emptyList(), today)
        assertEquals("income", inc.transactionType)
        assertTrue("accountId" in inc.missing)

        val chaiCap = parseVoice("Chai se 20 diye", contacts, emptyList(), today)
        assertNull(chaiCap.contactName)

        val varunSent = parseVoice("Varun ne 500 bheje", contacts, emptyList(), today)
        assertEquals(500.0, varunSent.amount!!, 0.0)
    }

    @Test
    fun `sender registry recognizes curated packages, amazon casing, and AX DLT headers`() {
        assertEquals(SenderKind.WALLET, classifySender("com.amazon.mShop.android.shopping", "notification").kind)
        assertEquals(SenderKind.WALLET, classifySender("com.amazon.mshop.android.shopping", "notification").kind)
        assertEquals("PAYTM", classifySender("com.paytm.android.app", "notification").bankKey)
        assertEquals("SBIINB", classifySender("com.sbi.SBINewApp", "notification").bankKey)
        assertEquals("HDFCBK", classifySender("com.hdfcbank.mobilebanking", "notification").bankKey)
        assertEquals("ICICIB", classifySender("icici.bank.imobile", "notification").bankKey)
        assertEquals("MOBIKWIK", classifySender("com.mobikwik_new.mobikwik", "notification").bankKey)
        assertEquals("KOTAKB", classifySender("com.kotak811", "notification").bankKey)
        assertEquals("FREECHARGE", classifySender("com.freecharge.android", "notification").bankKey)

        val ax = classifySender("AX-HDFCBK-S", "sms_live")
        assertEquals(SenderKind.BANK_SMS, ax.kind)
        assertEquals("HDFCBK", ax.bankKey)
    }
}

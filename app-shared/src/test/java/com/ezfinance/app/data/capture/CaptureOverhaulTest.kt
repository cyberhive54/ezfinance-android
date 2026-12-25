package com.ezfinance.app.data.capture

import com.ezfinance.app.data.local.CloudSyncPreferences
import com.ezfinance.app.data.local.InMemoryLocalFinanceEngine
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.local.StorageMode
import com.ezfinance.app.data.model.CapturedFields
import com.ezfinance.app.data.model.CapturedItemRow
import com.ezfinance.app.data.model.ContactInput
import com.ezfinance.app.data.repository.AccountInput
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.CaptureApprovalRequest
import com.ezfinance.app.data.repository.CaptureRepository
import com.ezfinance.app.data.repository.StageKind
import com.ezfinance.app.data.repository.CapturedItem
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.data.repository.WalletDeleteMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CaptureOverhaulTest {

    private lateinit var engine: InMemoryLocalFinanceEngine

    @Before
    fun setUp() {
        engine = InMemoryLocalFinanceEngine()
        OfflineRuntime.initForTest(engine, CloudSyncPreferences(storageMode = StorageMode.OFFLINE_ONLY))
    }

    @After
    fun tearDown() {
        OfflineRuntime.resetForTest()
    }

    @Test
    fun `card spend maps to debit while refund stays credit and preserves currency`() {
        val spend = ParserRegistry.parse(
            "VM-HDFCBK",
            "Thank you for using your HDFC Bank Credit Card ending 8899 for USD 42.50 at OPENAI on 14-12-26.",
        )
        assertNotNull(spend)
        assertEquals("debit", spend!!.direction)
        assertEquals("USD", spend.currency)

        val refund = ParserRegistry.parse(
            "VM-HDFCBK",
            "Refund of USD 42.50 credited to your HDFC Credit Card ending 8899 on 15-12-26.",
        )
        assertNotNull(refund)
        assertEquals("credit", refund!!.direction)
        assertEquals("USD", refund.currency)
    }

    @Test
    fun `redos hardened parsers return quickly on adversarial whitespace`() {
        val poison = "Discover Card " + "A ".repeat(400) + "spent at store"
        val startMs = System.currentTimeMillis()
        ParserRegistry.parse("DISCOVER", poison)
        val elapsedMs = System.currentTimeMillis() - startMs
        assertTrue("Parser took too long: ${elapsedMs}ms", elapsedMs < 500L)
    }

    @Test
    fun `sender registry handles new indian and global headers plus header mismatch`() {
        val sbi = classifySender("JD-SBIBK", "sms_live", "Rs 500 debited from A/c XX1234")
        assertEquals(SenderKind.BANK_SMS, sbi.kind)
        assertEquals("SBIBK", sbi.bankKey)
        assertNotNull(sbi.label)

        val mashreq = classifySender("MashreqNeo", "sms_live", "AED 120.00 spent at Carrefour")
        assertEquals(SenderKind.BANK_SMS, mashreq.kind)

        val mismatch = classifySender(
            "UNKNOWNHDR",
            "sms_live",
            "Your A/c XX4821 debited by Rs. 1,250.00 at ZOMATO. Avl Bal Rs. 8,000.00. Ref 1234567890",
        )
        assertEquals(SenderKind.HEADER_MISMATCH, mismatch.kind)
        assertEquals(65, mismatch.confidenceCap)

        val phoneSpam = classifySender(
            "+919876543210",
            "sms_live",
            "A/c XX4821 debited Rs 1000 Avl Bal Rs 2000",
        )
        assertEquals(SenderKind.UNKNOWN, phoneSpam.kind)
    }

    @Test
    fun `otp scrubber blocks pure otp and redacts verification codes in diagnostics`() {
        assertTrue(OtpScrubber.isOtpMessage("482910 is your OTP to complete transaction of Rs. 500"))
        val scrubbed = OtpScrubber.scrub("Txn Rs 500 debited at Amazon. Use MPIN: 987654 for login.")
        assertFalse(scrubbed.contains("987654"))
        assertTrue(scrubbed.contains("[REDACTED]"))

        val bankSender = classifySender("VM-HDFCBK", "sms_live")
        assertFalse(OtpScrubber.isDiagnosticWorthy("Your OTP is 123456", bankSender))
        assertTrue(
            OtpScrubber.isDiagnosticWorthy(
                "Txn paid from A/c XX1234 with MPIN 554433 at unusual portal",
                bankSender,
            ),
        )
    }

    @Test
    fun `parseBalanceOnly extracts balance-only SMS cleanly`() {
        val bal = parseBalanceOnly(
            "VM-HDFCBK",
            "Your A/c XX4821 Avl Bal is INR 24,550.75 as on 18-12-26.",
        )
        assertNotNull(bal)
        assertEquals(24550.75, bal!!.balance, 0.0)
        assertEquals("4821", bal.accountLast4)
        assertEquals("INR", bal.currency)
    }

    @Test
    fun `ranked scorer ranks all 7 targets and preserves Lent vs Borrowed ledger polarity`() = runBlocking {
        val contactsRepo = ContactsRepository()
        val contact = contactsRepo.create(ContactInput(name = "Rahul", type = "friend")).getOrThrow()
        val captureRepo = CaptureRepository()
        val ledgerRepo = LedgerRepository()
        val accountsRepo = AccountsRepository()
        val cash = accountsRepo.ensureDefaultCash("INR").getOrThrow()!!

        val lentItem = CapturedItem(
            row = CapturedItemRow(
                id = "cap-lent",
                userId = "local",
                dedupHash = "h1",
                source = "sms_live",
                sender = "VM-HDFCBK",
                capturedAt = "2026-12-18T10:00:00Z",
                rawBody = "Paid Rs 500 to Rahul via UPI",
            ),
            fields = CapturedFields(
                amount = 500.0,
                direction = "debit",
                merchant = "Rahul",
                suggestedContactId = contact.contact.id,
                suggestedAccountId = cash.id,
            ),
        )
        val ranked = CaptureTypeScorer.rank(lentItem)
        assertEquals(7, ranked.size)
        assertEquals(CaptureSaveTarget.LENT, ranked.first().target)

        // Stage & approve Lent -> debit -> ledger "in" (You Gave)
        engine.insertCapturedItem(lentItem.row)
        captureRepo.approveLinked(
            CaptureApprovalRequest(
                item = lentItem,
                target = CaptureSaveTarget.LENT,
                contactId = contact.contact.id,
                accountId = cash.id,
                amount = 500.0,
                date = "2026-12-18",
                description = "Rahul",
            ),
        ).getOrThrow()

        val entries = ledgerRepo.load().getOrThrow().items
        assertEquals(1, entries.size)
        assertEquals("in", entries.first().row.direction)
    }

    @Test
    fun `latest SMS balance checkpoint ignores older backfill balances and detects drift`() = runBlocking {
        val accountsRepo = AccountsRepository()
        val captureRepo = CaptureRepository()
        val wallet = accountsRepo.create(
            AccountInput(
                name = "HDFC",
                type = "savings",
                currency = "INR",
                openingBalance = 10_000.0,
                last4 = "4821",
                requireLast4 = true,
            ),
        ).getOrThrow()

        // Newer balance observation
        val alert1 = captureRepo.recordLatestBalanceObservation(
            sender = "VM-HDFCBK",
            body = "A/c XX4821 Avl Bal INR 8500.00",
            timestampEpochMs = 2_000_000L,
            balance = 8_500.0,
            currency = "INR",
            accountLast4 = "4821",
            explicitAccountId = wallet.id,
        )
        assertNotNull(alert1)
        assertEquals(8_500.0, alert1!!.smsBalance, 0.0)
        assertEquals(10_000.0, alert1.expectedBalance, 0.0)

        // Older backfill SMS balance must NOT overwrite newer checkpoint
        val alertAfterOlder = captureRepo.recordLatestBalanceObservation(
            sender = "VM-HDFCBK",
            body = "A/c XX4821 Avl Bal INR 9900.00",
            timestampEpochMs = 1_000_000L,
            balance = 9_900.0,
            currency = "INR",
            accountLast4 = "4821",
            explicitAccountId = wallet.id,
        )
        assertEquals(8_500.0, alertAfterOlder!!.smsBalance, 0.0)

        captureRepo.dismissBalanceAlert(wallet.id).getOrThrow()
        assertTrue(captureRepo.computeWalletBalanceAlerts().isEmpty())
    }

    @Test
    fun `staging a same-ref capture merges extended parser fields`() = runBlocking {
        val captureRepo = CaptureRepository()
        val first = ParsedCapture(
            amount = 250.0,
            direction = "",
            ref = "REF-MERGE-1",
            sourceBody = "first body",
        )
        captureRepo.stage(
            sourceName = "sms_live",
            sender = "VM-HDFCBK",
            body = "first body",
            timestampEpochMs = 1_700_000_000_000L,
            parsed = first,
        ).getOrThrow()
        val second = ParsedCapture(
            amount = 250.0,
            direction = "debit",
            merchant = "Swiggy",
            ref = "REF-MERGE-1",
            accountLast4 = "1234",
            bankName = "HDFC Bank",
            isFromCard = true,
            transactionType = ParserTransactionType.EXPENSE,
            sourceBody = "second body",
        )
        val outcome = captureRepo.stage(
            sourceName = "sms_backfill",
            sender = "VM-HDFCBK",
            body = "second body",
            timestampEpochMs = 1_700_000_060_000L,
            parsed = second,
        ).getOrThrow()
        assertEquals(StageKind.MERGED_BY_REF, outcome.kind)
        val item = captureRepo.load("detected").getOrThrow().single()
        assertEquals("debit", item.fields.direction)
        assertEquals("Swiggy", item.fields.merchant)
        assertEquals("1234", item.fields.accountLast4)
        assertEquals("HDFC Bank", item.fields.bankName)
        assertEquals("EXPENSE", item.fields.transactionType)
        assertTrue(item.fields.isFromCard)
    }

    @Test
    fun `default cash cannot be deleted, bank wallet requires 4 digits, and rules CRUD works`() = runBlocking {
        val accountsRepo = AccountsRepository()
        val cash = accountsRepo.ensureDefaultCash("INR").getOrThrow()!!
        assertTrue(cash.isDefaultCash)
        assertTrue(accountsRepo.deleteWallet(cash.id, WalletDeleteMode.DELETE_ALL).isFailure)
        assertTrue(accountsRepo.deleteWallet(cash.id, WalletDeleteMode.ARCHIVE).isFailure)

        val missingLast4 = accountsRepo.create(
            AccountInput(
                name = "ICICI",
                type = "savings",
                currency = "INR",
                openingBalance = 0.0,
                requireLast4 = true,
            ),
        )
        assertTrue(missingLast4.isFailure)

        val captureRepo = CaptureRepository()
        captureRepo.upsertRule("acct:hdfcbk:4821", null, cash.id).getOrThrow()
        captureRepo.upsertRule("swiggy", "Food", null).getOrThrow()
        val rules = captureRepo.listRules().getOrThrow()
        assertEquals(2, rules.size)
        val foodRule = rules.first { it.merchantKeyword == "swiggy" }
        captureRepo.deleteRule(foodRule.id).getOrThrow()
        assertEquals(1, captureRepo.listRules().getOrThrow().size)
    }
}

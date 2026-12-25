package com.ezfinance.app

import com.ezfinance.app.data.local.CloudSyncPreferences
import com.ezfinance.app.data.local.InMemoryLocalFinanceEngine
import com.ezfinance.app.data.local.LOCAL_USER_ID
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.local.StorageMode
import com.ezfinance.app.data.model.ContactInvitationRow
import com.ezfinance.app.data.model.ContactInsert
import com.ezfinance.app.data.model.ContactLinkLocalMapRow
import com.ezfinance.app.data.model.ContactLinkRow
import com.ezfinance.app.data.model.ExchangeRateInsert
import com.ezfinance.app.data.model.GroupMemberInvitationRow
import com.ezfinance.app.data.model.GroupMemberLocalMapRow
import com.ezfinance.app.data.model.LedgerCorrectionProposalRow
import com.ezfinance.app.data.model.LedgerPrivateMetaRow
import com.ezfinance.app.data.model.LedgerSharingConsentRow
import com.ezfinance.app.data.model.PaymentLegRow
import com.ezfinance.app.data.model.SettlementAllocationRow
import com.ezfinance.app.data.model.SettlementBatchRow
import com.ezfinance.app.data.model.SharedCommentRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.AccountInput
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.CrossSettlementPlanRequest
import com.ezfinance.app.data.repository.CrossSettlementRepository
import com.ezfinance.app.data.repository.GroupMemberInput
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.LedgerInput
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.data.repository.OverviewRepository
import com.ezfinance.app.data.repository.RemainderPolicy
import com.ezfinance.app.domain.CompoundingPeriod
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.InterestConfig
import com.ezfinance.app.domain.InterestEngine
import com.ezfinance.app.domain.InterestMode
import com.ezfinance.app.domain.LedgerPerspective
import com.ezfinance.app.domain.PayerContribution
import com.ezfinance.app.domain.SplitCalculationRequest
import com.ezfinance.app.domain.SplitCalculator
import com.ezfinance.app.domain.SplitMode
import com.ezfinance.app.ui.feature.shared.SmsIntentHelper
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.util.UUID

class SharedHubOverhaulTest {

    private lateinit var engine: InMemoryLocalFinanceEngine
    private var currentUserId: String = LOCAL_USER_ID

    @Before
    fun setUp() {
        engine = InMemoryLocalFinanceEngine()
        currentUserId = LOCAL_USER_ID
        OfflineRuntime.initForTest(engine, CloudSyncPreferences(storageMode = StorageMode.OFFLINE_ONLY))
    }

    @After
    fun tearDown() {
        OfflineRuntime.resetForTest()
    }

    @Test
    fun currencySpecHandlesZeroTwoAndThreeDecimalsAndExactZeroRule() {
        assertEquals(0, CurrencySpec.minorDigits("JPY"))
        assertEquals(2, CurrencySpec.minorDigits("USD"))
        assertEquals(3, CurrencySpec.minorDigits("KWD"))

        assertEquals(1500L, CurrencySpec.toMinorUnits(BigDecimal("1500.4"), "JPY"))
        assertEquals(1235L, CurrencySpec.toMinorUnits(BigDecimal("12.345"), "USD"))
        assertEquals(12345L, CurrencySpec.toMinorUnits(BigDecimal("12.345"), "KWD"))

        assertTrue(CurrencySpec.isZero(BigDecimal("0.0004"), "KWD"))
        assertFalse(CurrencySpec.isZero(BigDecimal("0.0005"), "KWD"))
        assertEquals("12.340", CurrencySpec.toExactJsonString(BigDecimal("12.34"), "KWD"))
    }

    @Test
    fun splitCalculatorHandlesEqualExactPercentSharesAndMultiPayer() {
        // Equal split with remainder: $10.00 / 3
        val equal = SplitCalculator.calculate(
            SplitCalculationRequest(
                totalAmount = BigDecimal("10.00"),
                currency = "USD",
                mode = SplitMode.EQUAL,
                includedMemberIds = listOf("a", "b", "c"),
                payers = listOf(PayerContribution("a", BigDecimal("10.00"))),
            ),
        ).getOrThrow()
        assertEquals(1000L, equal.sumOf { it.shareMinor })
        assertEquals(1000L, equal.sumOf { it.paidMinor })
        assertEquals(334L, equal.first { it.memberId == "a" }.shareMinor)

        // Exact mismatch fails
        val badExact = SplitCalculator.calculate(
            SplitCalculationRequest(
                totalAmount = BigDecimal("100"),
                currency = "USD",
                mode = SplitMode.EXACT,
                includedMemberIds = listOf("a", "b"),
                payers = listOf(PayerContribution("a", BigDecimal("100"))),
                exactAmounts = mapOf("a" to BigDecimal("40"), "b" to BigDecimal("50")),
            ),
        )
        assertTrue(badExact.isFailure)

        // Percent sum = 100%
        val percent = SplitCalculator.calculate(
            SplitCalculationRequest(
                totalAmount = BigDecimal("100.00"),
                currency = "USD",
                mode = SplitMode.PERCENT,
                includedMemberIds = listOf("a", "b"),
                payers = listOf(PayerContribution("a", BigDecimal("100.00"))),
                percentages = mapOf("a" to BigDecimal("30"), "b" to BigDecimal("70")),
            ),
        ).getOrThrow()
        assertEquals(3000L, percent.first { it.memberId == "a" }.shareMinor)
        assertEquals(7000L, percent.first { it.memberId == "b" }.shareMinor)

        // Shares + Multi-payer + subset exclusion ('c' paid 500 JPY, excluded from shares)
        val shares = SplitCalculator.calculate(
            SplitCalculationRequest(
                totalAmount = BigDecimal("1000"),
                currency = "JPY",
                mode = SplitMode.SHARES,
                includedMemberIds = listOf("a", "b"),
                payers = listOf(
                    PayerContribution("a", BigDecimal("500")),
                    PayerContribution("c", BigDecimal("500")),
                ),
                shareWeights = mapOf("a" to BigDecimal("1"), "b" to BigDecimal("2")),
            ),
        ).getOrThrow()
        assertEquals(1000L, shares.sumOf { it.shareMinor })
        assertEquals(1000L, shares.sumOf { it.paidMinor })
        assertEquals(0L, shares.first { it.memberId == "c" }.shareMinor)
        assertEquals(500L, shares.first { it.memberId == "c" }.paidMinor)
        assertEquals(667L, shares.first { it.memberId == "b" }.shareMinor)
    }

    @Test
    fun interestEngineComputesSimpleAndCompoundInterest() {
        val simple = InterestEngine.calculate(
            principal = BigDecimal("10000"),
            currency = "INR",
            config = InterestConfig(
                mode = InterestMode.SIMPLE,
                annualRatePercent = "12",
                startDate = "2026-01-01",
            ),
            asOfDate = "2027-01-01",
        )
        assertEquals(365L, simple.daysElapsed)
        assertEquals(BigDecimal("1200.00"), simple.accruedInterest)
        assertEquals(BigDecimal("11200.00"), simple.totalDue)

        val compound = InterestEngine.calculate(
            principal = BigDecimal("10000"),
            currency = "INR",
            config = InterestConfig(
                mode = InterestMode.COMPOUND,
                annualRatePercent = "12",
                compounding = CompoundingPeriod.MONTHLY,
                startDate = "2026-01-01",
            ),
            asOfDate = "2027-01-01",
        )
        assertTrue(compound.accruedInterest > simple.accruedInterest)
        assertEquals(BigDecimal("1268.25"), compound.accruedInterest)
    }

    @Test
    fun ledgerPerspectiveFlipsSharedDirectionAndSeparatesDisputedBalances() {
        val rows = listOf(
            TransactionRow(
                id = "e1",
                userId = "userA",
                amount = 500.0,
                amountMinor = 50000L,
                direction = "in",
                source = "ledger",
                contactId = "c1",
                currency = "USD",
                date = "2026-05-01",
                creditorUserId = "userA",
                debtorUserId = "userB",
                sharingScope = "shared",
                disputeStatus = "none",
            ),
            TransactionRow(
                id = "e2",
                userId = "userA",
                amount = 200.0,
                amountMinor = 20000L,
                direction = "in",
                source = "ledger",
                contactId = "c1",
                currency = "USD",
                date = "2026-05-02",
                creditorUserId = "userA",
                debtorUserId = "userB",
                sharingScope = "shared",
                disputeStatus = "disputed",
            ),
        )
        val aBalances = LedgerPerspective.computeContactCurrencyBalances(rows, "userA")["USD"]!!
        val bBalances = LedgerPerspective.computeContactCurrencyBalances(rows, "userB")["USD"]!!

        assertEquals(70000L, aBalances.recordedMinor)
        assertEquals(50000L, aBalances.confirmedMinor)
        assertEquals(-70000L, bBalances.recordedMinor)
        assertEquals(-50000L, bBalances.confirmedMinor)
        assertEquals(1, aBalances.disputedCount)
    }

    @Test
    fun pairedWalletLoanTransferAdjustsWalletOnlyAndExcludesFromOverviewExpenses() = runBlocking {
        val accountsRepo = AccountsRepository(userIdProvider = { currentUserId })
        val ledgerRepo = LedgerRepository(userIdProvider = { currentUserId })
        val overviewRepo = OverviewRepository(userIdProvider = { currentUserId }, todayProvider = { "2026-05-15" })

        val wallet = accountsRepo.create(
            AccountInput(name = "Main Checking", type = "checking", currency = "USD", openingBalance = 1000.0),
        ).getOrThrow()
        val contact = engine.insertContact(ContactInsert(userId = currentUserId, name = "Alice", type = "friend"))

        val item = ledgerRepo.create(
            LedgerInput(
                amount = 250.0,
                direction = "in", // You Gave (lent) -> wallet goes out by 250
                contactId = contact.id,
                date = "2026-05-10",
                description = "Dinner loan",
                currency = "USD",
                accountId = wallet.id,
                linkWallet = true,
                privateNotes = "Secret lender memo",
            ),
        ).getOrThrow()

        // Wallet dropped from 1000 to 750
        val walletSnap = accountsRepo.load().getOrThrow().accounts.first { it.id == wallet.id }
        assertEquals(750.0, walletSnap.balance, 0.001)

        // Private meta isolated properly
        val metas = engine.listLedgerPrivateMeta(currentUserId)
        assertEquals("Secret lender memo", metas.first { it.ledgerEntryId == item.row.id }.privateNotes)

        // Overview Analytics must exclude paired loan_transfer from income/expenses
        val overview = overviewRepo.load().getOrThrow()
        assertEquals(0.0, overview.kpis.expensesByCurrency["USD"] ?: 0.0, 0.001)
        assertEquals(0.0, overview.kpis.incomeByCurrency["USD"] ?: 0.0, 0.001)
        assertEquals(250.0, overview.kpis.owedByCurrency["USD"] ?: 0.0, 0.001)

        // Soft delete + restore paired wallet tx
        ledgerRepo.softDelete(listOf(item.row.id), "Typo", includePairedWallet = true).getOrThrow()
        assertEquals(1000.0, accountsRepo.load().getOrThrow().accounts.first { it.id == wallet.id }.balance, 0.001)

        ledgerRepo.restore(listOf(item.row.id), includePairedWallet = true).getOrThrow()
        assertEquals(750.0, accountsRepo.load().getOrThrow().accounts.first { it.id == wallet.id }.balance, 0.001)
    }

    @Test
    fun contactLinkHandshakeFutureOnlyConsentProposalVersioningAndUnlink() = runBlocking {
        val userA = "userA"
        val userB = "userB"
        val contactsA = ContactsRepository(userIdProvider = { userA })
        val contactsB = ContactsRepository(userIdProvider = { userB })
        val ledgerA = LedgerRepository(userIdProvider = { userA })

        val contactBInA = engine.insertContact(ContactInsert(userId = userA, name = "Bob", type = "friend"))
        val contactAInB = engine.insertContact(ContactInsert(userId = userB, name = "Alice", type = "friend"))

        // Historical pre-link entry belongs strictly to userA
        val preLink = ledgerA.create(
            LedgerInput(
                amount = 100.0,
                direction = "in",
                contactId = contactBInA.id,
                date = "2026-05-01",
                description = "Old pre-link coffee",
                currency = "USD",
                linkWallet = false,
            ),
        ).getOrThrow()

        val invite = contactsA.sendLinkInvite(contactBInA.id, invitedEmail = "bob@example.com").getOrThrow()
        contactsB.acceptInvite(invite.inviteCode, contactAInB.id, consentScope = "future_only").getOrThrow()

        // Pre-link entry is NOT visible to userB until explicit both-party consent
        assertFalse(engine.listLedgerEntriesForViewer(userB).any { it.id == preLink.row.id })

        // New post-link entry IS automatically shared
        val postLink = ledgerA.create(
            LedgerInput(
                amount = 300.0,
                direction = "in",
                contactId = contactBInA.id,
                date = "2026-05-05",
                description = "Post-link shared loan",
                currency = "USD",
                linkWallet = false,
            ),
        ).getOrThrow()
        assertEquals("shared", postLink.row.sharingScope)
        assertTrue(engine.listLedgerEntriesForViewer(userB).any { it.id == postLink.row.id })

        // Elevating historical entry requires bothConsented = true
        engine.recordSharingConsent(
            consent = LedgerSharingConsentRow(
                id = UUID.randomUUID().toString(),
                contactLinkId = invite.contactLinkId,
                consentedByUserId = userB,
                scope = "selected_historical",
                selectedEntryIds = listOf(preLink.row.id),
                policyVersion = 1,
                bothConsented = true,
                consentedAt = "2026-05-06T00:00:00Z",
            ),
            entryIdsToShare = listOf(preLink.row.id),
            peerUserId = userB,
            localUserIsCreditorIds = setOf(preLink.row.id),
        )
        assertTrue(engine.listLedgerEntriesForViewer(userB).any { it.id == preLink.row.id })

        // Counterparty correction proposal + version increment + stale proposal check
        val ledgerB = LedgerRepository(userIdProvider = { userB })
        val proposal = ledgerB.submitProposal(postLink.row, proposedAmount = 275.0, proposedDescription = "Corrected", reason = "Split change").getOrThrow()
        val staleProposal = ledgerB.submitProposal(postLink.row, proposedAmount = 260.0, proposedDescription = null, reason = "Duplicate").getOrThrow()

        val accepted = ledgerA.respondProposal(proposal.id, accept = true).getOrThrow()
        assertEquals("accepted", accepted.status)
        val updatedRow = engine.listLedgerEntriesForViewer(userA).first { it.id == postLink.row.id }
        assertEquals(275.0, updatedRow.amount, 0.001)
        assertEquals(2, updatedRow.version)

        // Accepting stale proposal against old baseVersion must fail
        val staleResult = ledgerA.respondProposal(staleProposal.id, accept = true)
        assertTrue(staleResult.isFailure)

        // Unlink into settling retains existing entries for settlement
        contactsA.unlinkSettling(invite.contactLinkId, contactBInA.id).getOrThrow()
        assertEquals("unlinked_settling", engine.listContactLinks(userA).first { it.id == invite.contactLinkId }.status)
        assertTrue(engine.listLedgerEntriesForViewer(userB).any { it.id == postLink.row.id })
    }

    @Test
    fun offlineGroupsPlaceholderClaimZeroBalanceGuardAndDuplicateRejection() = runBlocking {
        val owner = "owner_1"
        val joiner = "joiner_2"
        val groupsOwner = GroupsRepository(userIdProvider = { owner })
        val groupsJoiner = GroupsRepository(userIdProvider = { joiner })

        val bobContact = engine.insertContact(ContactInsert(userId = owner, name = "Bob", type = "friend"))
        val summary = groupsOwner.createGroup(
            name = "Goa Trip",
            defaultCurrency = "INR",
            creatorName = "Alice",
            members = listOf(GroupMemberInput(displayName = "Bob", localContactId = bobContact.id)),
        ).getOrThrow()

        val placeholderMember = summary.members.first { it.status == "placeholder" }
        val invitation = engine.listGroupInvitations(summary.id).first()

        // We know sha256Hex is stored; let's add a second placeholder via addMember to capture rawToken cleanly
        val (charlieMember, rawToken) = groupsOwner.addMember(
            summary.id,
            GroupMemberInput(displayName = "Charlie"),
        ).getOrThrow()
        assertNotNull(rawToken)
        assertEquals("placeholder", charlieMember.status)

        // Record expense including owner + charlieMember
        groupsOwner.saveExpense(
            groupId = summary.id,
            title = "Hotel",
            amount = BigDecimal("2000"),
            currency = "INR",
            date = "2026-05-12",
            mode = SplitMode.EQUAL,
            includedMemberKeys = listOf(owner, charlieMember.id),
            payers = listOf(PayerContribution(owner, BigDecimal("2000"))),
        ).getOrThrow()

        // Zero-balance guardrail: cannot delete group with open debts
        assertTrue(groupsOwner.deleteGroup(summary.id).isFailure)

        // Claim Charlie's placeholder via single-use raw token
        val claimed = groupsJoiner.claimPlaceholder(
            groupId = summary.id,
            groupMemberId = charlieMember.id,
            rawClaimToken = rawToken,
            displayName = "Charlie Cloud",
        ).getOrThrow()
        assertEquals("active", claimed.status)
        assertEquals(joiner, claimed.userId)

        // Duplicate claim attempt must be rejected
        assertTrue(
            groupsJoiner.claimPlaceholder(summary.id, charlieMember.id, rawToken, "Hacker").isFailure,
        )

        // Settle the 1000 INR balance so group reaches zero, then deletion succeeds
        groupsOwner.settle(summary.id, joiner, owner, 1000.0, "INR", "2026-05-13").getOrThrow()
        assertTrue(groupsOwner.deleteGroup(summary.id).isSuccess)
    }

    @Test
    fun crossSettlementBatchCombinesLedgerAndGroupsWithFxAndAtomicRevert() = runBlocking {
        val ledgerRepo = LedgerRepository(userIdProvider = { currentUserId })
        val groupsRepo = GroupsRepository(userIdProvider = { currentUserId })
        val crossRepo = CrossSettlementRepository(userIdProvider = { currentUserId })
        val accountsRepo = AccountsRepository(userIdProvider = { currentUserId })

        val wallet = accountsRepo.create(
            AccountInput(name = "USD Bank", type = "checking", currency = "USD", openingBalance = 500.0),
        ).getOrThrow()
        val peer = engine.insertContact(ContactInsert(userId = currentUserId, name = "Priya", type = "friend"))

        engine.insertExchangeRate(
            ExchangeRateInsert(
                userId = currentUserId,
                fromCurrency = "INR",
                toCurrency = "USD",
                rate = 0.012,
                asOf = "2026-05-10",
                source = "manual",
            ),
        )

        // 1. Direct Ledger debt: user owes Priya 1000 INR (direction="out" = You Got)
        ledgerRepo.create(
            LedgerInput(
                amount = 1000.0,
                direction = "out",
                contactId = peer.id,
                date = "2026-05-10",
                description = "Cab fare",
                currency = "INR",
                linkWallet = false,
            ),
        ).getOrThrow()

        // 2. Group net debt: user owes Priya 2000 INR in Dinner Club
        val group = groupsRepo.createGroup(
            name = "Dinner Club",
            defaultCurrency = "INR",
            creatorName = "You",
            members = listOf(GroupMemberInput(displayName = "Priya", localContactId = peer.id)),
        ).getOrThrow()
        val priyaMemberId = group.members.first { it.displayName == "Priya" }.id
        groupsRepo.saveExpense(
            groupId = group.id,
            title = "Team Dinner",
            amount = BigDecimal("4000"),
            currency = "INR",
            date = "2026-05-10",
            mode = SplitMode.EQUAL,
            includedMemberKeys = listOf(currentUserId, priyaMemberId),
            payers = listOf(PayerContribution(priyaMemberId, BigDecimal("4000"))),
        ).getOrThrow()

        val openBuckets = crossRepo.loadOpenBuckets(peer.id).getOrThrow()
        assertEquals(2, openBuckets.size)
        assertEquals(-300000L, openBuckets.sumOf { it.openMinor }) // user owes 3000.00 INR

        // Allocation invariant guard: SUM(allocations) <= targetAmountMinor
        val badLegId = UUID.randomUUID().toString()
        val overAllocated = runCatching {
            engine.applyCrossSettlementBatch(
                batch = SettlementBatchRow(
                    id = UUID.randomUUID().toString(),
                    userId = currentUserId,
                    idempotencyKey = "k_bad",
                    date = "2026-05-10",
                ),
                legs = listOf(
                    PaymentLegRow(
                        id = badLegId,
                        batchId = "b",
                        payerRef = currentUserId,
                        payeeRef = peer.id,
                        sourceCurrency = "USD",
                        sourceAmountMinor = 4000L,
                        targetCurrency = "INR",
                        targetAmountMinor = 100000L,
                    ),
                ),
                legPrivateMetas = emptyList(),
                allocations = listOf(
                    SettlementAllocationRow(
                        id = UUID.randomUUID().toString(),
                        legId = badLegId,
                        allocatedAmountMinor = 150000L,
                    ),
                ),
                createdLedgerEntries = emptyList(),
                createdGroupSettlements = emptyList(),
                createdWalletEntries = emptyList(),
            )
        }
        assertTrue(overAllocated.isFailure)

        // Apply valid FX batch: pay 36 USD @ 83.3333 INR/USD (~3000 INR) + 1 USD fee
        val batch = crossRepo.applyBatch(
            CrossSettlementPlanRequest(
                counterpartyName = "Priya",
                contactId = peer.id,
                buckets = openBuckets,
                allocationsMinorByBucketId = openBuckets.associate { it.id to kotlin.math.abs(it.openMinor) },
                targetCurrency = "INR",
                targetAmountMinor = 300000L,
                sourceCurrency = "USD",
                sourceAmountMinor = 3600L,
                fxRate = BigDecimal("83.3333"),
                fxFeeMinor = 100L,
                feeCurrency = "USD",
                method = "upi",
                accountId = wallet.id,
                linkWallet = true,
                remainderPolicy = RemainderPolicy.UNALLOCATED,
            ),
        ).getOrThrow()

        // All buckets settled!
        assertTrue(crossRepo.loadOpenBuckets(peer.id).getOrThrow().isEmpty())
        assertEquals(464.0, accountsRepo.load().getOrThrow().accounts.first { it.id == wallet.id }.balance, 0.001)

        // Outbox contains rpc_command for cross-settlement batch with monotonically increasing seq
        val queue = engine.listPendingSync()
        assertTrue(queue.any { it.opKind == "rpc_command" && it.tableName == "rpc_apply_cross_settlement_batch" })
        assertTrue(queue.zipWithNext().all { (a, b) -> a.seq < b.seq })

        // Atomic revert restores open debts cleanly
        crossRepo.revertBatch(batch.id).getOrThrow()
        assertEquals(-300000L, crossRepo.loadOpenBuckets(peer.id).getOrThrow().sumOf { it.openMinor })
    }

    @Test
    fun smsReminderTemplateFormatsBreakdownAndPayId() {
        val msg = SmsIntentHelper.buildReminderMessage(
            contactName = "Rohan",
            breakdownLines = listOf("Direct Ledger (INR): Owes you ₹1,200.00", "Goa Trip (INR): Owes you ₹800.00"),
            netSummary = "₹2,000.00",
            receiverPayId = "me@okaxis",
            senderName = "Nikhil",
        )
        assertTrue(msg.contains("Hi Rohan,"))
        assertTrue(msg.contains("Direct Ledger (INR)"))
        assertTrue(msg.contains("Net total: ₹2,000.00"))
        assertTrue(msg.contains("Pay ID / UPI: me@okaxis"))
        assertTrue(msg.contains("— Nikhil"))
    }

    @Test
    fun sqlRpcOutboxPayloadsAndInviteCodeAcceptMatchPostgresContracts() = runBlocking {
        val contactsRepo = ContactsRepository(userIdProvider = { "user_bob" })
        val bobContactForAlice = engine.insertContact(ContactInsert(userId = "user_bob", name = "Alice", type = "friend"))

        // Cross-device invite acceptance when contact_links is NOT yet cached locally
        contactsRepo.acceptInvite(
            codeOrLinkId = "INV-CROSS-99",
            localContactId = bobContactForAlice.id,
            consentScope = "future_only",
        ).getOrThrow()

        val acceptCmd = engine.listPendingSync().lastOrNull { it.tableName == "rpc_accept_contact_link" }
        assertNotNull(acceptCmd)
        assertEquals("rpc_command", acceptCmd!!.opKind)
        val acceptJson = Json.parseToJsonElement(acceptCmd.payloadJson).jsonObject
        assertEquals("INV-CROSS-99", acceptJson["p_invite_code"]?.jsonPrimitive?.content)
        assertEquals(bobContactForAlice.id, acceptJson["p_local_contact_id"]?.jsonPrimitive?.content)
        assertEquals("future_only", acceptJson["p_scope"]?.jsonPrimitive?.content)
        assertTrue("p_consent_id" in acceptJson)
        assertTrue("p_selected_entry_ids" in acceptJson)

        // Dispute + correction proposal response emit rpc_set_ledger_dispute_status & rpc_respond_correction_proposal
        val ledgerOwner = LedgerRepository(userIdProvider = { "user_alice" })
        val ledgerPeer = LedgerRepository(userIdProvider = { "user_bob" })
        val aliceContact = engine.insertContact(ContactInsert(userId = "user_alice", name = "Bob", type = "friend"))
        val invite = ContactsRepository(userIdProvider = { "user_alice" })
            .sendLinkInvite(aliceContact.id, invitedEmail = "bob@example.com")
            .getOrThrow()
        contactsRepo.acceptInvite(invite.inviteCode, bobContactForAlice.id, consentScope = "future_only").getOrThrow()

        val entry = ledgerOwner.create(
            LedgerInput(
                amount = 400.0,
                direction = "in",
                contactId = aliceContact.id,
                date = "2026-05-14",
                description = "Flight split",
                currency = "USD",
                linkWallet = false,
            ),
        ).getOrThrow()

        val prop = ledgerPeer.submitProposal(
            entry.row,
            proposedAmount = 350.0,
            proposedDescription = null,
            reason = "Bag fee shared",
        ).getOrThrow()
        ledgerOwner.respondProposal(prop.id, accept = true).getOrThrow()

        val pending = engine.listPendingSync()
        val disputeCmd = pending.firstOrNull { it.tableName == "rpc_set_ledger_dispute_status" }
        assertNotNull(disputeCmd)
        val disputeJson = Json.parseToJsonElement(disputeCmd!!.payloadJson).jsonObject
        assertEquals(entry.row.id, disputeJson["p_entry_id"]?.jsonPrimitive?.content)
        assertEquals("disputed", disputeJson["p_status"]?.jsonPrimitive?.content)

        val respondCmd = pending.firstOrNull { it.tableName == "rpc_respond_correction_proposal" }
        assertNotNull(respondCmd)
        val respondJson = Json.parseToJsonElement(respondCmd!!.payloadJson).jsonObject
        assertEquals(prop.id, respondJson["p_proposal_id"]?.jsonPrimitive?.content)
        assertEquals(true, respondJson["p_accept"]?.jsonPrimitive?.boolean)

        // Claim group placeholder emits rpc_claim_group_member
        val groupsOwner = GroupsRepository(userIdProvider = { "user_alice" })
        val groupsBob = GroupsRepository(userIdProvider = { "user_bob" })
        val group = groupsOwner.createGroup("Road Trip", "USD", "Alice").getOrThrow()
        val (placeholder, token) = groupsOwner.addMember(group.id, GroupMemberInput("Bob")).getOrThrow()
        groupsBob.claimPlaceholder(group.id, placeholder.id, token, "Bob Cloud").getOrThrow()

        val claimCmd = engine.listPendingSync().lastOrNull { it.tableName == "rpc_claim_group_member" }
        assertNotNull(claimCmd)
        val claimJson = Json.parseToJsonElement(claimCmd!!.payloadJson).jsonObject
        assertEquals(group.id, claimJson["p_group_id"]?.jsonPrimitive?.content)
        assertEquals(placeholder.id, claimJson["p_group_member_id"]?.jsonPrimitive?.content)
        assertEquals("Bob Cloud", claimJson["p_display_name"]?.jsonPrimitive?.content)
    }

    @Test
    fun adoptLocalUserAndNonEnqueuingCloudPullUpsertsPreserveSyncHygiene() = runBlocking {
        val accountsRepo = AccountsRepository(userIdProvider = { currentUserId })
        val ledgerRepo = LedgerRepository(userIdProvider = { currentUserId })
        val groupsRepo = GroupsRepository(userIdProvider = { currentUserId })

        val wallet = accountsRepo.create(AccountInput("Cash", "cash", "USD", 200.0)).getOrThrow()
        val contact = engine.insertContact(ContactInsert(userId = currentUserId, name = "Sam", type = "friend"))
        ledgerRepo.create(
            LedgerInput(
                amount = 50.0,
                direction = "in",
                contactId = contact.id,
                date = "2026-05-14",
                description = "Lunch",
                currency = "USD",
                accountId = wallet.id,
                linkWallet = true,
            ),
        ).getOrThrow()
        val grp = groupsRepo.createGroup("Housemates", "USD", "Me").getOrThrow()
        groupsRepo.saveExpense(
            groupId = grp.id,
            title = "Internet",
            amount = BigDecimal("60.00"),
            currency = "USD",
            date = "2026-05-14",
            mode = SplitMode.EQUAL,
            includedMemberKeys = listOf(currentUserId),
            payers = listOf(PayerContribution(currentUserId, BigDecimal("60.00"))),
        ).getOrThrow()

        val cloudUid = "11111111-2222-3333-4444-555555555555"
        engine.adoptLocalUser(cloudUid)

        val adoptedGroups = engine.listGroups(cloudUid)
        assertEquals(1, adoptedGroups.size)
        assertTrue(cloudUid in adoptedGroups.first().memberUserIds)
        assertFalse(LOCAL_USER_ID in adoptedGroups.first().memberUserIds)

        val adoptedQueue = engine.listPendingSync()
        assertFalse(adoptedQueue.any { it.payloadJson.contains("\"$LOCAL_USER_ID\"") })
        assertTrue(adoptedQueue.any { it.tableName == "ledger_private_meta" })
        assertTrue(adoptedQueue.any { it.tableName == "rpc_save_split_expense" })

        // Drain queue, then verify *FromCloud upserts add zero sync_queue entries
        adoptedQueue.forEach { engine.markSyncComplete(it.id) }
        assertTrue(engine.listPendingSync().isEmpty())

        engine.upsertLedgerPrivateMetaFromCloud(
            LedgerPrivateMetaRow(
                ledgerEntryId = UUID.randomUUID().toString(),
                userId = cloudUid,
                privateNotes = "Pulled note",
                updatedAt = "2026-05-15T00:00:00Z",
            ),
        )
        engine.upsertContactLinkFromCloud(
            ContactLinkRow(
                id = UUID.randomUUID().toString(),
                requesterUserId = cloudUid,
                targetUserId = "peer_9",
                status = "accepted",
                createdAt = "2026-05-15T00:00:00Z",
                updatedAt = "2026-05-15T00:00:00Z",
            ),
        )
        engine.upsertContactLinkMapFromCloud(
            ContactLinkLocalMapRow(
                contactLinkId = "cl_1",
                ownerUserId = cloudUid,
                localContactId = contact.id,
                updatedAt = "2026-05-15T00:00:00Z",
            ),
        )
        engine.upsertContactInvitationFromCloud(
            ContactInvitationRow(
                id = UUID.randomUUID().toString(),
                contactLinkId = "cl_1",
                requesterUserId = cloudUid,
                inviteCode = "ABC123",
                status = "accepted",
                createdAt = "2026-05-15T00:00:00Z",
            ),
        )
        engine.upsertSharingConsentFromCloud(
            LedgerSharingConsentRow(
                id = UUID.randomUUID().toString(),
                contactLinkId = "cl_1",
                consentedByUserId = cloudUid,
                scope = "future_only",
                bothConsented = true,
                consentedAt = "2026-05-15T00:00:00Z",
            ),
        )
        engine.upsertCorrectionProposalFromCloud(
            LedgerCorrectionProposalRow(
                id = UUID.randomUUID().toString(),
                ledgerEntryId = "le_1",
                proposerUserId = "peer_9",
                baseVersion = 1,
                reason = "Typo",
                createdAt = "2026-05-15T00:00:00Z",
            ),
        )
        engine.upsertGroupMemberMapFromCloud(
            GroupMemberLocalMapRow(
                groupMemberId = "gm_1",
                ownerUserId = cloudUid,
                localContactId = contact.id,
                updatedAt = "2026-05-15T00:00:00Z",
            ),
        )
        engine.upsertGroupInvitationFromCloud(
            GroupMemberInvitationRow(
                id = UUID.randomUUID().toString(),
                groupId = grp.id,
                groupMemberId = "gm_1",
                claimTokenHash = "hash",
                expiresAt = "2026-06-15T00:00:00Z",
                createdByUserId = cloudUid,
            ),
        )
        engine.upsertSharedCommentFromCloud(
            SharedCommentRow(
                id = UUID.randomUUID().toString(),
                entityType = "split_expense",
                entityId = "exp_1",
                groupId = grp.id,
                authorUserId = "peer_9",
                authorName = "Sam",
                body = "Looks right",
                createdAt = "2026-05-15T00:00:00Z",
            ),
        )

        assertTrue("Cloud pull upserts must never enqueue outbound mutations", engine.listPendingSync().isEmpty())
    }

    @Test
    fun bundledSqlMigrationsExistAndMatchRootSqlScripts() {
        val assetDir = listOf("src/main/assets/sql", "app/src/main/assets/sql")
            .map(::File)
            .firstOrNull { it.isDirectory }
        assertNotNull("Expected bundled assets/sql directory", assetDir)
        val rootDir = listOf("../sql", "sql")
            .map(::File)
            .firstOrNull { it.isDirectory }
        assertNotNull("Expected root sql/ directory", rootDir)

        val names = listOf("001_accounts.sql", "002_ledgers.sql", "003_groups.sql")
        for (name in names) {
            val assetFile = File(assetDir, name)
            val rootFile = File(rootDir, name)
            assertTrue("Missing asset $name", assetFile.isFile)
            assertTrue("Missing root $name", rootFile.isFile)
            assertEquals("Asset and root $name must stay identical", rootFile.readText(), assetFile.readText())
        }
        val ledgersSql = File(assetDir, "002_ledgers.sql").readText()
        assertTrue(ledgersSql.contains("rpc_accept_contact_link"))
        assertTrue(ledgersSql.contains("rpc_set_ledger_dispute_status"))
        assertTrue(ledgersSql.contains("rpc_respond_correction_proposal"))

        val groupsSql = File(assetDir, "003_groups.sql").readText()
        assertTrue(groupsSql.contains("rpc_save_split_expense"))
        assertTrue(groupsSql.contains("rpc_claim_group_member"))
        assertTrue(groupsSql.contains("rpc_join_group_by_code"))
        assertTrue(groupsSql.contains("rpc_soft_delete_group"))
    }
}

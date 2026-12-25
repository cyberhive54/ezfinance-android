package com.ezfinance.app.data.local

import com.ezfinance.app.data.model.GoalInput
import com.ezfinance.app.data.repository.AccountInput
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.BudgetInput
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.repository.GoalsRepository
import com.ezfinance.app.data.repository.LedgerInput
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.data.repository.OverviewRepository
import com.ezfinance.app.data.repository.TransactionInput
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.data.repository.TransferInput
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OfflineFirstTest {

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
    fun storageModeDefaultsToOfflineOnly() {
        assertEquals(StorageMode.OFFLINE_ONLY, parseStorageMode(null))
        assertEquals(StorageMode.OFFLINE_ONLY, parseStorageMode("unknown"))
        assertEquals(StorageMode.SUPABASE_CLOUD, parseStorageMode("supabase_cloud"))
        assertFalse(OfflineRuntime.isCloudSyncActive())
        assertEquals(LOCAL_USER_ID, OfflineRuntime.activeUserId())
    }

    @Test
    fun offlineReferenceRatesProvideNonUsdFallback() {
        assertEquals(1.0, OfflineReferenceRates.rateToUsd("USD"), 0.0001)
        assertTrue(OfflineReferenceRates.rateToUsd("INR") > 0.0)
        assertTrue(OfflineReferenceRates.rateToUsd("EUR") > 0.0)
        assertTrue(OfflineReferenceRates.rateToUsd("GBP") > 0.0)
    }

    @Test
    fun accountsAndNonUsdTransactionsWorkCompletelyOffline() = runBlocking {
        val accountsRepo = AccountsRepository()
        val txRepo = TransactionsRepository()

        val wallet = accountsRepo.create(
            AccountInput(name = "Main INR", type = "checking", currency = "INR", openingBalance = 10_000.0),
        ).getOrThrow()
        val savings = accountsRepo.create(
            AccountInput(name = "Savings INR", type = "savings", currency = "INR", openingBalance = 5_000.0),
        ).getOrThrow()

        val expense = txRepo.create(
            TransactionInput(
                description = "Groceries",
                amount = 1_500.0,
                direction = "out",
                date = "2026-05-10",
                accountId = wallet.id,
                categoryId = null,
            ),
        ).getOrThrow()

        assertEquals("INR", expense.currency)
        assertTrue(expense.fxRateToUsd > 0.0)

        // Update + transfer + softDelete + restore all work offline via SQLite engine
        txRepo.update(
            expense.id,
            TransactionInput(
                description = "Supermarket",
                amount = 2_000.0,
                direction = "out",
                date = "2026-05-10",
                accountId = wallet.id,
                categoryId = null,
            ),
        ).getOrThrow()

        val transferPair = txRepo.createTransfer(
            TransferInput(
                amount = 1_000.0,
                fromAccountId = wallet.id,
                toAccountId = savings.id,
                date = "2026-05-11",
                description = "Move to savings",
            ),
        ).getOrThrow()
        assertEquals(2, transferPair.size)

        val snapshot = accountsRepo.load().getOrThrow()
        val mainBalance = snapshot.accounts.first { it.id == wallet.id }.balance
        val savingsBalance = snapshot.accounts.first { it.id == savings.id }.balance
        assertEquals(7_000.0, mainBalance, 0.01)
        assertEquals(6_000.0, savingsBalance, 0.01)

        txRepo.softDelete(expense.id).getOrThrow()
        assertEquals(2, txRepo.load().getOrThrow().items.size)
        txRepo.restore(expense.id).getOrThrow()
        assertEquals(3, txRepo.load().getOrThrow().items.size)
    }

    @Test
    fun budgetsGoalsLedgerAndOverviewWorkOffline() = runBlocking {
        val budgetsRepo = BudgetRepository(todayProvider = { "2026-05-15" })
        val goalsRepo = GoalsRepository(todayProvider = { "2026-05-15" })
        val ledgerRepo = LedgerRepository(defaultCurrencyProvider = { "USD" })
        val overviewRepo = OverviewRepository(todayProvider = { "2026-05-15" })

        val budget = budgetsRepo.create(
            BudgetInput(name = "Monthly Food", amount = 500.0, currency = "USD", period = "monthly"),
        ).getOrThrow()
        assertEquals("Monthly Food", budget.budget.name)

        val goal = goalsRepo.create(
            GoalInput(name = "Emergency Fund", targetAmount = 2_000.0, currency = "USD", endDate = "2026-12-31"),
        ).getOrThrow()
        val updatedGoal = goalsRepo.contribute(goal.goal.id, 400.0, "add").getOrThrow()
        assertEquals(400.0, updatedGoal.goal.currentAmount, 0.01)

        val iou = ledgerRepo.create(
            LedgerInput(amount = 75.0, direction = "in", contactId = null, date = "2026-05-12", description = "Lunch split"),
        ).getOrThrow()
        ledgerRepo.softDelete(listOf(iou.row.id), "test").getOrThrow()
        assertTrue(ledgerRepo.load().getOrThrow().items.isEmpty())
        ledgerRepo.restore(listOf(iou.row.id)).getOrThrow()
        assertEquals(1, ledgerRepo.load().getOrThrow().items.size)

        val overview = overviewRepo.load().getOrThrow()
        assertTrue(overview.groupNets.isEmpty())
        assertEquals(1, overview.budgets.size)
        assertEquals(1, overview.goals.size)
    }

    @Test
    fun adoptLocalUserMigratesRecordsAndSyncQueueTracksPendingItems() = runBlocking {
        val accountsRepo = AccountsRepository()
        accountsRepo.create(AccountInput("Cash", "cash", "USD", 250.0)).getOrThrow()
        engine.upsertCaptureRule(
            com.ezfinance.app.data.model.CaptureRuleRow(userId = LOCAL_USER_ID, merchantKeyword = "coffee", category = "Food"),
        )

        val initialStats = engine.stats(LOCAL_USER_ID)
        assertEquals(1, initialStats.accountsCount)
        assertTrue(initialStats.pendingSyncCount >= 1)

        val cloudUserId = "supabase-user-42"
        engine.adoptLocalUser(cloudUserId)

        assertTrue(engine.listAccounts(LOCAL_USER_ID).isEmpty())
        assertEquals(1, engine.listAccounts(cloudUserId).size)
        assertTrue(engine.listCaptureRules(LOCAL_USER_ID).isEmpty())
        assertEquals(1, engine.listCaptureRules(cloudUserId).size)

        val pending = engine.listPendingSync()
        assertTrue(pending.isNotEmpty())
        val first = pending.first()
        engine.markSyncFailed(first.id, "Offline")
        assertEquals("Offline", engine.listPendingSync().first { it.id == first.id }.lastError)

        engine.markSyncComplete(first.id)
        assertFalse(engine.listPendingSync().any { it.id == first.id })
    }

    @Test
    fun captureRetainsRawBodyOfflineAndRestoresIgnoredAndClearsMissingAccountId() = runBlocking {
        val accountsRepo = AccountsRepository()
        val captureRepo = com.ezfinance.app.data.repository.CaptureRepository()
        val wallet = accountsRepo.create(
            AccountInput(name = "HDFC", type = "checking", currency = "INR", openingBalance = 5_000.0, notes = "Card ··1234"),
        ).getOrThrow()

        val firstBody = "Rs.350.00 debited from A/c XX1234 at SWIGGY on 12-08-26. Ref No 987654321012"
        val parsed = com.ezfinance.app.data.capture.ParserRegistry.parse("AX-HDFCBK", firstBody)!!
        captureRepo.stage(
            sourceName = "sms_live",
            sender = "AX-HDFCBK",
            body = firstBody,
            timestampEpochMs = 1_700_000_000_000L,
            parsed = parsed,
        ).getOrThrow()

        val detected = captureRepo.load("detected").getOrThrow()
        assertEquals(1, detected.size)
        val stagedItem = detected.first()
        assertEquals(wallet.id, stagedItem.fields.suggestedAccountId)
        assertFalse("accountId" in stagedItem.fields.missing)

        captureRepo.add(
            item = stagedItem,
            accountId = wallet.id,
            category = "Food",
            direction = "debit",
            amount = 350.0,
            date = "2026-08-12",
        ).getOrThrow()

        val added = engine.listCapturedItems(LOCAL_USER_ID, "added")
        assertEquals(1, added.size)
        assertEquals(firstBody, added.first().rawBody)

        // Staging a second capture and ignoring it clears rawBody (raw is kept only for saved records)
        val secondBody = "Rs.99.00 debited from A/c XX1234 at CAFE on 13-08-26."
        captureRepo.stage(
            sourceName = "sms_live",
            sender = "AX-HDFCBK",
            body = secondBody,
            timestampEpochMs = 1_700_000_900_000L,
            parsed = com.ezfinance.app.data.capture.ParserRegistry.parse("AX-HDFCBK", secondBody)!!,
        ).getOrThrow()
        val secondId = engine.listCapturedItems(LOCAL_USER_ID, "detected").first().id
        captureRepo.dismiss(secondId).getOrThrow()
        val dismissed = engine.listCapturedItems(LOCAL_USER_ID, "dismissed")
        assertEquals(1, dismissed.size)
        assertNull(dismissed.first().rawBody)

        captureRepo.restoreIgnored(secondId).getOrThrow()
        val restored = engine.listCapturedItems(LOCAL_USER_ID, "detected")
        assertEquals(1, restored.size)
        assertNull(restored.first().rawBody)
    }
}

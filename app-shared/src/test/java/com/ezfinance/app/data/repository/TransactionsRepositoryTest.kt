package com.ezfinance.app.data.repository

import com.ezfinance.app.data.local.InMemoryLocalFinanceEngine
import com.ezfinance.app.data.local.LOCAL_USER_ID
import com.ezfinance.app.data.local.LocalTransactionsDataSource
import com.ezfinance.app.data.model.AccountInsert
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.AttachmentInsert
import com.ezfinance.app.data.model.AttachmentRefRow
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.TransactionInsert
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.TransactionUpdate
import com.ezfinance.app.ui.feature.transactions.TransactionsUiState
import com.ezfinance.app.ui.feature.transactions.visibleFor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeTransactionsSource(
    entries: List<TransactionRow> = emptyList(),
    private val accounts: List<AccountRow> = emptyList(),
    private val categories: List<CategoryRow> = emptyList(),
    private val rates: List<ExchangeRateRow> = emptyList(),
    private val attachments: List<AttachmentRefRow> = emptyList(),
) : TransactionsDataSource {
    val storedEntries = entries.toMutableList()
    var inserted: TransactionInsert? = null
        private set

    override suspend fun listEntries(userId: String) = storedEntries.toList()
    override suspend fun listAccounts(userId: String) = accounts
    override suspend fun listCategories(userId: String) = categories
    override suspend fun listRates(userId: String, currency: String, date: String) =
        rates.filter { it.fromCurrency == currency || it.toCurrency == currency }

    override suspend fun listAttachmentRefs(userId: String) = attachments

    override suspend fun insertEntry(row: TransactionInsert): TransactionRow {
        inserted = row
        val created = TransactionRow(
            id = "new-entry-${storedEntries.size + 1}",
            userId = row.userId,
            amount = row.amount,
            direction = row.direction,
            source = row.source,
            accountId = row.accountId,
            categoryId = row.categoryId,
            transferPairId = row.transferPairId,
            currency = row.currency,
            fxRateToUsd = row.fxRateToUsd,
            date = row.date,
            description = row.description,
            notes = row.notes,
            metadata = row.metadata,
        )
        storedEntries += created
        return created
    }

    override suspend fun updateTransferPair(userId: String, id: String, pairId: String) {
        val idx = storedEntries.indexOfFirst { it.id == id }
        if (idx >= 0) storedEntries[idx] = storedEntries[idx].copy(transferPairId = pairId)
    }

    override suspend fun setDeletedAt(userId: String, id: String, deletedAt: String?) {
        val idx = storedEntries.indexOfFirst { it.id == id }
        if (idx >= 0) storedEntries[idx] = storedEntries[idx].copy(deletedAt = deletedAt)
    }

    override suspend fun updateEntry(userId: String, id: String, row: TransactionUpdate) {
        val idx = storedEntries.indexOfFirst { it.id == id }
        if (idx >= 0) {
            storedEntries[idx] = storedEntries[idx].copy(
                amount = row.amount,
                direction = row.direction,
                accountId = row.accountId,
                categoryId = row.categoryId,
                currency = row.currency,
                fxRateToUsd = row.fxRateToUsd,
                date = row.date,
                description = row.description,
                notes = row.notes,
            )
        }
    }
}

private fun entry(
    id: String,
    description: String,
    direction: String = "out",
    accountId: String = "a1",
    categoryId: String? = null,
    date: String = "2026-01-15",
    amount: Double = 50.0,
    deleted: String? = null,
) = TransactionRow(
    id = id,
    userId = "user-1",
    amount = amount,
    direction = direction,
    source = "personal",
    accountId = accountId,
    categoryId = categoryId,
    currency = "USD",
    date = date,
    description = description,
    deletedAt = deleted,
)

private fun items(vararg rows: TransactionRow) = buildTransactionItems(rows.toList(), emptyList())

private fun account(id: String = "a1", currency: String = "USD", name: String = "Checking") = AccountRow(
    id = id,
    userId = "user-1",
    name = name,
    type = "checking",
    currency = currency,
    openingBalance = 0.0,
)

class TransactionsRepositoryTest {

    @Test
    fun `build items ignores soft deleted rows and marks attachments`() {
        val items = buildTransactionItems(
            listOf(entry("live", "Coffee"), entry("gone", "Old", deleted = "2026-02-01T00:00:00Z")),
            listOf(AttachmentRefRow("live")),
        )
        assertEquals(1, items.size)
        assertEquals("Coffee", items.first().description)
        assertTrue(items.first().hasAttachment)
    }

    @Test
    fun `filters combine search direction account category and date range`() {
        val rows = items(
            entry("1", "Salary", "in", "a1", date = "2026-01-01", amount = 2000.0),
            entry("2", "Groceries", "out", "a1", "food", "2026-01-15", 60.0),
            entry("3", "Groceries", "out", "a2", "food", "2026-02-02", 40.0),
        )
        assertEquals(2, filterTransactions(rows, "grocer", "out", null, null, null, null).size)
        assertEquals(1, filterTransactions(rows, "", "out", "a1", null, null, null).size)
        assertEquals(1, filterTransactions(rows, "", "in", null, null, "2026-01-01", "2026-01-31").size)
        assertTrue(filterTransactions(rows, "", "out", "a1", "food", "2026-02-01", null).isEmpty())
    }

    @Test
    fun `view model filter projection uses the same pure function`() {
        val state = TransactionsUiState(allItems = items(entry("1", "Rent"), entry("2", "Pay", "in")))
        assertEquals(2, visibleFor(state).size)
        assertEquals(1, visibleFor(state.copy(direction = "in", query = "pay")).size)
    }

    @Test
    fun `rate picker uses the latest stored snapshot and USD base`() {
        val rows = listOf(
            ExchangeRateRow("INR", "USD", 81.0, "2025-12-01"),
            ExchangeRateRow("INR", "USD", 83.0, "2026-01-10"),
        )
        assertEquals(1.0, pickRate(emptyList(), "USD"))
        assertEquals(83.0, pickRate(rows, "INR")!!, 1e-9)
        assertNull(pickRate(emptyList(), "INR"))
    }

    @Test
    fun `rate picker inverts USD-base Frankfurter rows and prefers manual (audit C1)`() {
        val frankfurter = listOf(
            ExchangeRateRow("USD", "INR", 83.2, "2026-01-10", source = "frankfurter"),
        )
        assertEquals(1.0 / 83.2, pickRate(frankfurter, "INR")!!, 1e-12)
        // Manual CUR->USD row wins over a NEWER Frankfurter USD->CUR row.
        val mixed = frankfurter + ExchangeRateRow("INR", "USD", 0.0125, "2026-01-01", source = "manual")
        assertEquals(0.0125, pickRate(mixed, "INR")!!, 1e-12)
        // Zero/negative provider rates never invert.
        assertNull(pickRate(listOf(ExchangeRateRow("USD", "INR", 0.0, "2026-01-10")), "INR"))
    }

    @Test
    fun `load combines entries accounts and categories`() = runBlocking {
        val snapshot = TransactionsRepository(
            FakeTransactionsSource(
                entries = listOf(entry("1", "Coffee")),
                accounts = listOf(account()),
                categories = listOf(CategoryRow("c1", "Food")),
                attachments = listOf(AttachmentRefRow("1")),
            ),
        ) { "user-1" }.load().getOrThrow()

        assertEquals(1, snapshot.items.size)
        assertTrue(snapshot.items.first().hasAttachment)
        assertEquals("Checking", snapshot.accounts.first().name)
        assertEquals("Food", snapshot.categories.first().name)
    }

    @Test
    fun `create uses account currency and stored rate with no silent fallback`() = runBlocking {
        val rows = listOf(ExchangeRateRow("INR", "USD", 83.0, "2026-01-01"))
        val source = FakeTransactionsSource(accounts = listOf(account(currency = "INR")), rates = rows)
        val repo = TransactionsRepository(source) { "user-1" }

        val created = repo.create(
            TransactionInput("Groceries", 830.0, "out", "2026-01-15", "a1", "c1"),
        ).getOrThrow()
        assertEquals("INR", created.currency)
        assertEquals(83.0, source.inserted?.fxRateToUsd!!, 1e-9)
        assertEquals("Groceries", source.inserted?.description)

        val missingRate = TransactionsRepository(FakeTransactionsSource(accounts = listOf(account(currency = "EUR")))) { "user-1" }
        assertTrue(
            missingRate.create(
                TransactionInput("Coffee", 5.0, "out", "2026-01-15", "a1", null),
            ).isFailure,
        )
    }

    @Test
    fun `transaction input validation rejects bad forms`() {
        assertNull(validateTransactionInput("Coffee", 5.0, "a1", "2026-01-15"))
        assertEquals("Description is required", validateTransactionInput("", 5.0, "a1", "2026-01-15"))
        assertEquals("Amount must be greater than zero", validateTransactionInput("Coffee", 0.0, "a1", "2026-01-15"))
        assertEquals("Choose a wallet", validateTransactionInput("Coffee", 5.0, "", "2026-01-15"))
    }

    @Test
    fun `cross currency transfer auto converts offline and supports manual override plus paired sync`() = runBlocking {
        val engine = InMemoryLocalFinanceEngine()
        val usdWallet = engine.insertAccount(AccountInsert(LOCAL_USER_ID, "US Checking", "checking", "USD", 1000.0))
        val inrWallet = engine.insertAccount(AccountInsert(LOCAL_USER_ID, "India Bank", "savings", "INR", 0.0))
        val repo = TransactionsRepository(LocalTransactionsDataSource(engine)) { LOCAL_USER_ID }

        val preview = repo.previewTransferConversion(usdWallet.id, inrWallet.id, 100.0, "2026-04-01").getOrThrow()
        assertEquals("USD", preview.fromCurrency)
        assertEquals("INR", preview.toCurrency)
        assertEquals(8450.0, preview.convertedAmount, 0.01)

        // Manual override of destination amount
        val pairIds = repo.createTransfer(
            TransferInput(
                amount = 100.0,
                fromAccountId = usdWallet.id,
                toAccountId = inrWallet.id,
                date = "2026-04-01",
                description = "Remittance",
                notes = "Bank fee included",
                toAmount = 8325.0,
            ),
        ).getOrThrow()
        assertEquals(2, pairIds.size)

        var snapshot = repo.load().getOrThrow()
        val outItem = snapshot.items.first { it.id == pairIds[0] }
        val inItem = snapshot.items.first { it.id == pairIds[1] }
        assertTrue(outItem.isTransfer)
        assertEquals(100.0, outItem.amount, 0.001)
        assertEquals("USD", outItem.currency)
        assertEquals(8325.0, inItem.amount, 0.001)
        assertEquals("INR", inItem.currency)
        assertEquals(10000L, engine.listLedgerEntries(LOCAL_USER_ID).first { it.id == outItem.id }.amountMinor)

        // Dedicated transfer summary deduplicates paired legs into one card
        val summaries = buildTransferSummaries(snapshot.items)
        assertEquals(1, summaries.size)
        assertEquals(100.0, summaries.first().sentAmount, 0.001)
        assertEquals(8325.0, summaries.first().receivedAmount, 0.001)

        // Filtering Income/Expense excludes internal transfers; Transfer chip includes them
        assertTrue(filterTransactions(snapshot.items, "", "in", null, null, null, null).isEmpty())
        assertTrue(filterTransactions(snapshot.items, "", "out", null, null, null, null).isEmpty())
        assertEquals(2, filterTransactions(snapshot.items, "", "transfer", null, null, null, null).size)

        // Editing updates BOTH legs simultaneously
        repo.updateTransfer(
            primaryId = inItem.id,
            peerId = outItem.id,
            input = TransferInput(
                amount = 150.0,
                fromAccountId = usdWallet.id,
                toAccountId = inrWallet.id,
                date = "2026-04-02",
                description = "Updated Remittance",
                notes = "Revised rate",
                toAmount = 12500.0,
            ),
        ).getOrThrow()

        snapshot = repo.load().getOrThrow()
        val updatedOut = snapshot.items.first { it.id == outItem.id }
        val updatedIn = snapshot.items.first { it.id == inItem.id }
        assertEquals(150.0, updatedOut.amount, 0.001)
        assertEquals(12500.0, updatedIn.amount, 0.001)
        assertEquals("Updated Remittance", updatedIn.description)

        // Soft delete + restore syncs BOTH paired legs
        repo.softDelete(inItem.id).getOrThrow()
        assertTrue(repo.load().getOrThrow().items.isEmpty())

        repo.restore(outItem.id).getOrThrow()
        assertEquals(2, repo.load().getOrThrow().items.size)
    }

    @Test
    fun `receipt attachment persists and removes offline via local engine`() = runBlocking {
        val engine = InMemoryLocalFinanceEngine()
        val wallet = engine.insertAccount(AccountInsert(LOCAL_USER_ID, "Cash", "cash", "USD", 200.0))
        val repo = TransactionsRepository(LocalTransactionsDataSource(engine)) { LOCAL_USER_ID }

        val created = repo.create(TransactionInput("Dinner", 45.0, "out", "2026-04-01", wallet.id, null)).getOrThrow()
        repo.attachReceiptToTransaction(created.id, "/tmp/tx_rcpt_1.jpg", "image/jpeg", 4096L).getOrThrow()

        val withReceipt = repo.load().getOrThrow().items.first { it.id == created.id }
        assertTrue(withReceipt.hasAttachment)
        assertNotNull(withReceipt.receipt)
        assertEquals("/tmp/tx_rcpt_1.jpg", withReceipt.receipt?.localFilePath)

        repo.removeReceiptFromTransaction(created.id).getOrThrow()
        val withoutReceipt = repo.load().getOrThrow().items.first { it.id == created.id }
        assertFalse(withoutReceipt.hasAttachment)
        assertNull(withoutReceipt.receipt)
    }
}

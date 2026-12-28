package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.AccountInsert
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.AccountUpdate
import com.ezfinance.app.data.model.LedgerEntryRow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeSource(
    private val rows: List<AccountRow> = emptyList(),
    private val entries: List<LedgerEntryRow> = emptyList(),
    private val failure: Throwable? = null,
) : AccountsDataSource {
    var lastUserId: String? = null
        private set
    var inserted: AccountInsert? = null
        private set
    var updated: AccountUpdate? = null
        private set

    override suspend fun listAccounts(userId: String): List<AccountRow> {
        lastUserId = userId
        failure?.let { throw it }
        return rows
    }

    override suspend fun listPersonalEntries(userId: String): List<LedgerEntryRow> = entries

    override suspend fun createAccount(row: AccountInsert): AccountRow {
        failure?.let { throw it }
        inserted = row
        return AccountRow(
            id = "new-account",
            userId = row.userId,
            name = row.name,
            type = row.type,
            currency = row.currency,
            openingBalance = row.openingBalance,
        )
    }

    override suspend fun updateAccount(userId: String, id: String, row: AccountUpdate): AccountRow {
        failure?.let { throw it }
        updated = row
        return AccountRow(
            id = id,
            userId = userId,
            name = row.name,
            type = row.type,
            currency = row.currency,
            openingBalance = row.openingBalance,
            institution = row.institution,
            notes = row.notes,
        )
    }
}

private fun row(id: String = "a1", opening: Double = 250.0) = AccountRow(
    id = id,
    userId = "user-1",
    name = "Checking",
    type = "checking",
    currency = "USD",
    openingBalance = opening,
)

private fun entry(id: String, accountId: String, amount: Double, direction: String, deleted: String? = null) =
    LedgerEntryRow(
        id = id,
        userId = "user-1",
        amount = amount,
        direction = direction,
        source = "personal",
        accountId = accountId,
        currency = "USD",
        date = "2026-01-01",
        deletedAt = deleted,
    )

class AccountsRepositoryTest {

    @Test
    fun `load uses the signed in user and derives balances from the ported engine`() = runBlocking {
        val source = FakeSource(
            rows = listOf(row()),
            entries = listOf(
                entry("in", "a1", 100.0, "in"),
                entry("out", "a1", 30.0, "out"),
                entry("deleted", "a1", 500.0, "in", "2026-02-01T00:00:00Z"),
                entry("other", "a2", 700.0, "in"),
            ),
        )
        val result = AccountsRepository(source) { "user-1" }.load()

        assertTrue(result.isSuccess)
        val snapshot = result.getOrThrow()
        assertEquals("user-1", source.lastUserId)
        assertEquals(320.0, snapshot.accounts.first().balance, 1e-9)
        assertEquals(320.0, snapshot.totalByCurrency.getValue("USD"), 1e-9)
    }

    @Test
    fun `load surfaces repository errors`() = runBlocking {
        val result = AccountsRepository(FakeSource(failure = RuntimeException("network down"))) { "user-1" }.load()
        assertTrue(result.isFailure)
        assertEquals("network down", result.exceptionOrNull()?.message)
    }

    @Test
    fun `create normalises input and never writes an invalid row`() = runBlocking {
        val source = FakeSource()
        val repo = AccountsRepository(source) { "user-1" }

        assertTrue(repo.create(AccountInput("", "checking", "USD", 0.0)).isFailure)
        assertNull(source.inserted)

        val result = repo.create(AccountInput("  Savings ", "savings", "usd", 100.0))
        assertTrue(result.isSuccess)
        assertEquals("Savings", source.inserted?.name)
        assertEquals("USD", source.inserted?.currency)
        assertEquals("user-1", source.inserted?.userId)
        assertEquals(100.0, result.getOrThrow().openingBalance, 1e-9)
    }

    @Test
    fun `update normalises input and rejects unknown accounts`() = runBlocking {
        val source = FakeSource(rows = listOf(row()))
        val repo = AccountsRepository(source) { "user-1" }

        assertTrue(repo.update("missing", AccountInput("Renamed", "savings", "inr", 10.0)).isFailure)
        assertNull(source.updated)

        val result = repo.update("a1", AccountInput("  Renamed ", "savings", "inr", 10.0, institution = " HDFC "))
        assertTrue(result.isSuccess)
        assertEquals("Renamed", source.updated?.name)
        assertEquals("INR", source.updated?.currency)
        assertEquals("Renamed", result.getOrThrow().name)
    }

    @Test
    fun `account input validation matches the canonical type list`() {
        assertNull(validateAccountInput("Cash", "cash", "INR"))
        assertNull(validateAccountInput("HDFC", "bank", "INR"))
        assertNull(validateAccountInput("ICICI", "credit", "INR"))
        assertNull(validateAccountInput("PhonePe", "wallet", "INR"))
        assertNull(validateAccountInput("Gold", "other", "INR"))
        assertEquals("Name is required", validateAccountInput(" ", "cash", "INR"))
        assertEquals("Choose a valid wallet type", validateAccountInput("Cash", "unknown", "INR"))
        assertEquals("Currency must be a 3-letter code", validateAccountInput("Cash", "cash", "IN"))
    }

    @Test
    fun `wallet type groups map legacy stored types to the four UI groups`() {
        assertEquals("bank", walletTypeGroup("savings"))
        assertEquals("bank", walletTypeGroup("checking"))
        assertEquals("bank", walletTypeGroup("bank"))
        assertEquals("credit", walletTypeGroup("credit"))
        assertEquals("credit", walletTypeGroup("credit_card"))
        assertEquals("wallet", walletTypeGroup("wallet"))
        assertEquals("other", walletTypeGroup("cash"))
        assertEquals("other", walletTypeGroup("investment"))
        assertEquals("other", walletTypeGroup("other"))
        assertEquals("bank", walletTypeGroup("SAVINGS"))
    }

    @Test
    fun `include in balance marker round trips and excluded wallets stay out of totals`() {
        val excludedNotes = applyIncludeInBalanceMarker("A/c ··4821", includeInBalance = false)
        assertTrue(isExcludedFromBalance(excludedNotes))
        assertTrue(excludedNotes.orEmpty().contains("··4821"))

        val includedNotes = applyIncludeInBalanceMarker(excludedNotes, includeInBalance = true)
        assertFalse(isExcludedFromBalance(includedNotes))
        assertEquals("A/c ··4821", includedNotes)

        val snapshot = buildAccountsSnapshot(
            rows = listOf(
                row(id = "a1", opening = 100.0).copy(notes = excludedNotes),
                row(id = "a2", opening = 40.0),
            ),
            entries = emptyList(),
        )
        assertFalse(snapshot.accounts.first { it.id == "a1" }.includeInBalance)
        assertTrue(snapshot.accounts.first { it.id == "a2" }.includeInBalance)
        assertEquals(40.0, snapshot.totalByCurrency.getValue("USD"), 1e-9)
    }

    @Test
    fun `create stores provider institution and include toggle marker for wallet type`() = runBlocking {
        val source = FakeSource()
        val repo = AccountsRepository(source) { "user-1" }
        val result = repo.create(
            AccountInput(
                name = "PhonePe Wallet",
                type = "wallet",
                currency = "INR",
                openingBalance = 250.0,
                institution = "PhonePe",
                includeInBalance = false,
            ),
        )
        assertTrue(result.isSuccess)
        assertEquals("wallet", source.inserted?.type)
        assertEquals("PhonePe", source.inserted?.institution)
        assertTrue(isExcludedFromBalance(source.inserted?.notes))
    }
}

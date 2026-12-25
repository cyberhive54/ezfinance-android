package com.ezfinance.app.data.entitlement

import com.ezfinance.app.data.model.AccountInsert
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.AccountUpdate
import com.ezfinance.app.data.model.LedgerEntryRow
import com.ezfinance.app.data.repository.AccountInput
import com.ezfinance.app.data.repository.AccountsDataSource
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.domain.tier.EffectiveAccess
import com.ezfinance.app.domain.tier.EntitlementStatus
import com.ezfinance.app.domain.tier.Tier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeTierGate(private val pro: Boolean) : TierGate {
    override val snapshot: StateFlow<TierSnapshot> = MutableStateFlow(TierSnapshot.Loading)
    override fun effective(nowMs: Long): EffectiveAccess =
        if (pro) EffectiveAccess(true, false, false, EntitlementStatus.ACTIVE, 500) else EffectiveAccess.Free
}

private class WalletSource(initial: List<AccountRow> = emptyList()) : AccountsDataSource {
    val rows = initial.toMutableList()
    override suspend fun listAccounts(userId: String): List<AccountRow> = rows.toList()
    override suspend fun listPersonalEntries(userId: String): List<LedgerEntryRow> = emptyList()
    override suspend fun createAccount(row: AccountInsert): AccountRow {
        val created = AccountRow(
            id = "w${rows.size + 1}",
            userId = row.userId,
            name = row.name,
            type = row.type,
            currency = row.currency,
            openingBalance = row.openingBalance,
            institution = row.institution,
            isActive = row.isActive,
        )
        rows += created
        return created
    }
    override suspend fun updateAccount(userId: String, id: String, row: AccountUpdate): AccountRow {
        val index = rows.indexOfFirst { it.id == id }
        require(index >= 0) { "missing wallet" }
        val updated = rows[index].copy(
            name = row.name,
            type = row.type,
            currency = row.currency,
            openingBalance = row.openingBalance,
            institution = row.institution,
            notes = row.notes,
        )
        rows[index] = updated
        return updated
    }
}

class CapLimitGuardTest {

    @Test
    fun requireCapAllowedPassesForUnlimitedCoreAndProOnlineGroups() {
        requireCapAllowed(CapKind.WALLETS, 5_000, FakeTierGate(pro = false))
        requireCapAllowed(CapKind.BUDGETS, 5_000, FakeTierGate(pro = false))
        requireCapAllowed(CapKind.GOALS, 5_000, FakeTierGate(pro = false))
        requireCapAllowed(CapKind.BILLS, 5_000, FakeTierGate(pro = false))
        requireCapAllowed(CapKind.SUBSCRIPTIONS, 5_000, FakeTierGate(pro = false))
        requireCapAllowed(CapKind.WALLETS, 500, FakeTierGate(pro = true))
        requireCapAllowed(CapKind.ONLINE_GROUPS, 19, FakeTierGate(pro = true))
    }

    @Test
    fun requireCapAllowedThrowsTypedLimitAtFreeOnlineGroupCap() {
        val error = runCatching {
            requireCapAllowed(CapKind.ONLINE_GROUPS, 2, FakeTierGate(pro = false))
        }.exceptionOrNull()
        assertTrue(error is CapLimitExceededException)
        val limit = error as CapLimitExceededException
        assertEquals(CapKind.ONLINE_GROUPS, limit.kind)
        assertEquals(2, limit.limit)
    }

    @Test
    fun readOnlyIdsUseEffectiveGateLimitForOnlineGroupsOnly() {
        val ids = listOf("a", "b", "c", "d", "e", "f")
        assertTrue(capReadOnlyIds(CapKind.WALLETS, ids, FakeTierGate(pro = false)).isEmpty())
        assertEquals(
            setOf("c", "d", "e", "f"),
            capReadOnlyIds(CapKind.ONLINE_GROUPS, ids, FakeTierGate(pro = false)),
        )
        assertTrue(capReadOnlyIds(CapKind.ONLINE_GROUPS, ids, FakeTierGate(pro = true)).isEmpty())
    }

    @Test
    fun accountsRepositoryAllowsUnlimitedWalletsForFree() = runBlocking {
        val activeRows = (1..5).map { i ->
            AccountRow(
                id = "a$i",
                userId = "user-1",
                name = "Wallet $i",
                type = "savings",
                currency = "INR",
                openingBalance = 0.0,
                isActive = true,
            )
        }
        val source = WalletSource(activeRows)
        val repo = AccountsRepository(
            source = source,
            userIdProvider = { "user-1" },
            tierGate = FakeTierGate(pro = false),
        )
        val result = repo.create(AccountInput("Sixth", "savings", "INR", 0.0))
        assertTrue(result.isSuccess)
        assertEquals(6, source.rows.size)
    }

    @Test
    fun archivedWalletsAreIrrelevantToUnlimitedCore() = runBlocking {
        val rows = (1..5).map { i ->
            AccountRow(
                id = "a$i",
                userId = "user-1",
                name = "Wallet $i",
                type = "savings",
                currency = "INR",
                openingBalance = 0.0,
                isActive = i != 3,
            )
        }
        val source = WalletSource(rows)
        val repo = AccountsRepository(
            source = source,
            userIdProvider = { "user-1" },
            tierGate = FakeTierGate(pro = false),
        )
        val result = repo.create(AccountInput("Replacement", "savings", "INR", 0.0))
        assertTrue(result.isSuccess)
        assertEquals(6, source.rows.size)
    }

    @Test
    fun overCoreCountWalletsRemainEditableForFree() = runBlocking {
        val rows = (1..6).map { i ->
            AccountRow(
                id = "a$i",
                userId = "user-1",
                name = "Wallet $i",
                type = "savings",
                currency = "INR",
                openingBalance = 0.0,
                isActive = true,
            )
        }
        val source = WalletSource(rows)
        val repo = AccountsRepository(
            source = source,
            userIdProvider = { "user-1" },
            tierGate = FakeTierGate(pro = false),
        )
        val newest = repo.update("a6", AccountInput("Renamed 6", "savings", "INR", 0.0))
        assertTrue(newest.isSuccess)
        assertEquals("Renamed 6", source.rows.first { it.id == "a6" }.name)

        val oldest = repo.update("a1", AccountInput("Renamed 1", "savings", "INR", 0.0))
        assertTrue(oldest.isSuccess)
        assertEquals("Renamed 1", source.rows.first { it.id == "a1" }.name)
    }

    @Test
    fun proGateAllowsUnlimitedWallets() = runBlocking {
        val rows = (1..10).map { i ->
            AccountRow(
                id = "a$i",
                userId = "user-1",
                name = "Wallet $i",
                type = "savings",
                currency = "INR",
                openingBalance = 0.0,
                isActive = true,
            )
        }
        val source = WalletSource(rows)
        val repo = AccountsRepository(
            source = source,
            userIdProvider = { "user-1" },
            tierGate = FakeTierGate(pro = true),
        )
        assertTrue(repo.create(AccountInput("Eleventh", "savings", "INR", 0.0)).isSuccess)
        assertFalse(source.rows.size == 10)
    }
}

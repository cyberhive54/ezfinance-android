package com.ezfinance.app.data.repository

import com.ezfinance.app.data.local.InMemoryLocalFinanceEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SubscriptionsRepositoryTest {

    @Test
    fun `subscription mutations invalidate repo cache so hub summaries refresh`() = runBlocking {
        val engine = InMemoryLocalFinanceEngine()
        val repo = SubscriptionsRepository(
            engine = engine,
            userIdProvider = { "u-sub-test" },
            nowProvider = { "2026-12-28T00:00:00Z" },
            todayProvider = { LocalDate.of(2026, 12, 28) },
        )
        val input = SubscriptionInput(
            name = "Netflix",
            amount = 749.0,
            currency = "INR",
            billingCycle = "monthly",
            nextRenewalDate = "2027-01-28",
        )

        val beforeCreate = RepoCache.invalidationVersion.value
        val created = repo.create(input).getOrThrow()
        val afterCreate = RepoCache.invalidationVersion.value
        assertTrue(afterCreate > beforeCreate)

        repo.update(created.id, input.copy(amount = 799.0)).getOrThrow()
        val afterUpdate = RepoCache.invalidationVersion.value
        assertTrue(afterUpdate > afterCreate)

        repo.setStatus(created.id, "paused").getOrThrow()
        val afterStatus = RepoCache.invalidationVersion.value
        assertTrue(afterStatus > afterUpdate)

        repo.delete(created.id).getOrThrow()
        val afterDelete = RepoCache.invalidationVersion.value
        assertTrue(afterDelete > afterStatus)
    }
}

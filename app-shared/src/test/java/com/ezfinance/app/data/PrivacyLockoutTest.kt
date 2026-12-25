package com.ezfinance.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyLockoutTest {

    @Test
    fun `increments failures without cooldown below limit`() {
        val next = nextLockoutState(currentFailedAttempts = 0, currentCooldownUntilMs = 0L, nowMs = 1_000L)
        assertEquals(1, next.failedAttempts)
        assertEquals(0L, next.cooldownUntilMs)
        assertFalse(next.isCoolingDown(1_000L))
    }

    @Test
    fun `starts cooldown on the fifth failure`() {
        val next = nextLockoutState(
            currentFailedAttempts = 4,
            currentCooldownUntilMs = 0L,
            nowMs = 10_000L,
        )
        assertEquals(MAX_LOCKOUT_ATTEMPTS, next.failedAttempts)
        assertEquals(10_000L + LOCKOUT_COOLDOWN_MS, next.cooldownUntilMs)
        assertTrue(next.isCoolingDown(10_001L))
    }

    @Test
    fun `keeps active cooldown unchanged`() {
        val next = nextLockoutState(
            currentFailedAttempts = 5,
            currentCooldownUntilMs = 20_000L,
            nowMs = 10_000L,
        )
        assertEquals(5, next.failedAttempts)
        assertEquals(20_000L, next.cooldownUntilMs)
    }

    @Test
    fun `expired cooldown starts a fresh attempt window`() {
        val next = nextLockoutState(
            currentFailedAttempts = 5,
            currentCooldownUntilMs = 10_000L,
            nowMs = 10_001L,
        )
        assertEquals(1, next.failedAttempts)
        assertEquals(0L, next.cooldownUntilMs)
        assertFalse(next.isCoolingDown(10_001L))
    }

    @Test
    fun `respects custom limits`() {
        val next = nextLockoutState(
            currentFailedAttempts = 1,
            currentCooldownUntilMs = 0L,
            nowMs = 500L,
            maxAttempts = 2,
            cooldownMs = 5_000L,
        )
        assertEquals(2, next.failedAttempts)
        assertEquals(5_500L, next.cooldownUntilMs)
    }
}

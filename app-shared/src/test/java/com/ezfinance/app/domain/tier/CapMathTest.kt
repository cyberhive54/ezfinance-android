package com.ezfinance.app.domain.tier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapMathTest {

    @Test
    fun unlimitedIsAlwaysUnderCapAndAllowsCreate() {
        assertEquals(CapState.UnderCap, capState(0, null))
        assertEquals(CapState.UnderCap, capState(50, null))
        assertTrue(canCreate(50, null))
        assertTrue(readOnlyIds(listOf("a", "b", "c"), null).isEmpty())
    }

    @Test
    fun classifiesUnderAtAndOverCap() {
        assertEquals(CapState.UnderCap, capState(0, 3))
        assertEquals(CapState.UnderCap, capState(2, 3))
        assertEquals(CapState.AtCap, capState(3, 3))
        assertEquals(CapState.OverCap(1), capState(4, 3))
        assertEquals(CapState.OverCap(4), capState(7, 3))
    }

    @Test
    fun creationIsBlockedAtAndOverCapOnly() {
        assertTrue(canCreate(2, 3))
        assertFalse(canCreate(3, 3))
        assertFalse(canCreate(4, 3))
        assertFalse(canCreate(0, 0))
    }

    @Test
    fun newestExcessItemsBecomeReadOnlyOldestStayEditable() {
        val oldestFirst = listOf("w1", "w2", "w3", "w4", "w5", "w6", "w7")
        val readOnly = readOnlyIds(oldestFirst, limit = 5)
        assertEquals(setOf("w6", "w7"), readOnly)
        assertFalse(isReadOnlyId("w1", oldestFirst, 5))
        assertFalse(isReadOnlyId("w5", oldestFirst, 5))
        assertTrue(isReadOnlyId("w6", oldestFirst, 5))
        assertTrue(isReadOnlyId("w7", oldestFirst, 5))
    }

    @Test
    fun withinCapNothingIsReadOnly() {
        val ids = listOf("g1", "g2")
        assertTrue(readOnlyIds(ids, limit = 2).isEmpty())
        assertTrue(readOnlyIds(emptyList(), limit = 0).isEmpty())
    }

    @Test
    fun archivingAnOlderItemRestoresEditabilityOfNextNewest() {
        val before = listOf("w1", "w2", "w3", "w4", "w5", "w6", "w7")
        assertEquals(setOf("w6", "w7"), readOnlyIds(before, limit = 5))
        // Archive w2: active list shrinks to 6, so only w7 stays excess.
        val after = before - "w2"
        assertEquals(setOf("w7"), readOnlyIds(after, limit = 5))
        // Archive another: back within cap, nothing read-only.
        assertEquals(emptySet<String>(), readOnlyIds(after - "w3", limit = 5))
    }
}

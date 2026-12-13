package com.calcsuite.ui.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Batch L: 19-16 / 27-F19 handoff slot clearing. */
class ToolHandoffBatchLTest {

    @Test
    fun matchingTakeReturnsValuesOnce() {
        val handoff = ToolHandoff()
        handoff.handOver("tool/a", mapOf("x" to "1"))
        assertEquals(mapOf("x" to "1"), handoff.take("tool/a"))
        assertTrue(handoff.take("tool/a").isEmpty())
    }

    @Test
    fun mismatchedTakeClearsPending19_16() {
        val handoff = ToolHandoff()
        handoff.handOver("tool/a", mapOf("x" to "1"))
        assertTrue(handoff.take("tool/b").isEmpty())
        assertTrue("abandoned pending must not resurface", handoff.take("tool/a").isEmpty())
    }

    @Test
    fun clearThrowsAwayPending19_16() {
        val handoff = ToolHandoff()
        handoff.handOver("tool/a", mapOf("x" to "1"))
        handoff.clear()
        assertTrue(handoff.take("tool/a").isEmpty())
    }
}

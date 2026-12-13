package com.calcsuite.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Batch L: 27-F23 plausible legacy calculator spellings. */
class BatchLHistoryOpenTargetTest {

    @Test
    fun scientificAliases27_F23() {
        assertEquals(HistoryOpenTarget.Scientific, HistoryOpenTarget.forToolId("scientific_calculator"))
        assertEquals(HistoryOpenTarget.Scientific, HistoryOpenTarget.forToolId("sci"))
        assertEquals(HistoryOpenTarget.Scientific, HistoryOpenTarget.forToolId("calc.scientific"))
    }

    @Test
    fun standardAliases27_F23() {
        assertEquals(HistoryOpenTarget.Calculator, HistoryOpenTarget.forToolId("basic_calculator"))
        assertEquals(HistoryOpenTarget.Calculator, HistoryOpenTarget.forToolId("calculator_main"))
        assertEquals(HistoryOpenTarget.Calculator, HistoryOpenTarget.forToolId("calc.standard"))
    }

    @Test
    fun toolIdsStillPassThrough27_F23() {
        val target = HistoryOpenTarget.forToolId("other.ohms_law")
        assertTrue(target is HistoryOpenTarget.Tool)
        assertEquals("other.ohms_law", (target as HistoryOpenTarget.Tool).toolId)
    }
}

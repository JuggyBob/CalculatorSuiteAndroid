package com.calcsuite.ui.tools.calculus

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * JVM checks for the pure prefill seams behind the calculus screens
 * (Batch I, from the Batch F slice 25 screen-side specs): the limit side
 * handed over by `ToolDestinations` and the complex mode a handed-over AI
 * operation opens on. No Compose or Android runtime is needed.
 */
class BatchIPrefillTest {

    // The screen's SegmentedChoice keys are these exact words; ToolDestinations
    // emits them under the "side" prefill key (25-F14).
    @Test
    fun limitSidePrefillAcceptsTheScreenWordsExactly() {
        assertEquals("Both sides", limitSideFromPrefill("Both sides"))
        assertEquals("From right", limitSideFromPrefill("From right"))
        assertEquals("From left", limitSideFromPrefill("From left"))
    }

    @Test
    fun limitSidePrefillIsTrimmedAndCaseInsensitive() {
        assertEquals("From right", limitSideFromPrefill("  from right "))
        assertEquals("From left", limitSideFromPrefill("FROM LEFT"))
        assertEquals("Both sides", limitSideFromPrefill("both sides"))
    }

    @Test
    fun limitSidePrefillFallsBackToBothSidesWhenMissingOrUnknown() {
        assertEquals("Both sides", limitSideFromPrefill(null))
        assertEquals("Both sides", limitSideFromPrefill(""))
        assertEquals("Both sides", limitSideFromPrefill("  "))
        assertEquals("Both sides", limitSideFromPrefill("sideways"))
    }

    // 25-F18: both executor operations are Function-section work (the section
    // evaluates f(z) and recomputes the Cauchy-Riemann check), so both open
    // there; the hyphenated spelling is normalised like the executor does.
    @Test
    fun complexOperationPrefillOpensTheFunctionSection() {
        assertEquals("Function", complexModeForOperationPrefill("cauchy_riemann"))
        assertEquals("Function", complexModeForOperationPrefill("cauchy-riemann"))
        assertEquals("Function", complexModeForOperationPrefill("Cauchy_Riemann"))
        assertEquals("Function", complexModeForOperationPrefill("evaluate"))
        assertEquals("Function", complexModeForOperationPrefill(" EVALUATE "))
    }

    @Test
    fun complexOperationPrefillKeepsTheCalculatorDefaultOtherwise() {
        assertEquals("Calculator", complexModeForOperationPrefill(null))
        assertEquals("Calculator", complexModeForOperationPrefill(""))
        assertEquals("Calculator", complexModeForOperationPrefill("contour"))
        assertEquals("Calculator", complexModeForOperationPrefill("Add"))
    }
}

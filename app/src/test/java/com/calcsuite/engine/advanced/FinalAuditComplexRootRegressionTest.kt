package com.calcsuite.engine.advanced

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.calculus.CalculusParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Root materialisation and integer exponents must remain bounded. */
class FinalAuditComplexRootRegressionTest {

    @Test(timeout = 1000)
    fun excessiveRootCountsAreRejectedBeforeAllocation() {
        for (n in listOf(0, -1, ComplexNum.MAX_ROOTS + 1, Int.MAX_VALUE)) {
            try {
                ComplexNum.ONE.roots(n)
                fail("root count $n should be rejected")
            } catch (_: IllegalArgumentException) {
                // Expected: validation happens before (0 until n).map.
            }
        }
        assertEquals(ComplexNum.MAX_ROOTS, ComplexNum.ONE.roots(ComplexNum.MAX_ROOTS).size)
    }

    @Test(timeout = 1000)
    fun integerPowerValidationRejectsMinValueAndOutOfRangeValues() {
        assertFalse(ComplexNum.isValidPowerExponent(Int.MIN_VALUE))
        assertFalse(ComplexNum.isValidPowerExponent(ComplexNum.MAX_POWER_EXPONENT + 1))
        for (n in listOf(Int.MIN_VALUE, ComplexNum.MAX_POWER_EXPONENT + 1)) {
            try {
                ComplexNum.ONE.pow(n)
                fail("exponent $n should be rejected")
            } catch (_: IllegalArgumentException) {
                // Expected.
            }
        }
        assertTrue(ComplexNum.isValidPowerExponent(-ComplexNum.MAX_POWER_EXPONENT))
        assertTrue(ComplexNum.isValidPowerExponent(ComplexNum.MAX_POWER_EXPONENT))

        val expression = (CalculusParser.parse("z^1025") as CalcResult.Ok).value
        assertNull(
            ComplexEvaluator.eval(expression, mapOf("z" to ComplexNum.ONE)),
        )
    }
}

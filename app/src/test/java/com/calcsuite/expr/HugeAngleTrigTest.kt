package com.calcsuite.expr

import com.calcsuite.core.CalcResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * H1 regression: TrigTable.niceIndex() used to call toInt() on an unbounded
 * multiple of 15°, wrapping modulo 2^32 for large angles and returning a
 * confidently exact but wrong entry of the table.
 */
class HugeAngleTrigTest {

    private fun ok(expr: String, mode: AngleMode): EvalValue {
        val result = ExpressionEngine.evaluate(expr, mode)
        assertTrue("Expected \"$expr\" to succeed, was $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    private fun assertValue(expected: String, expr: String, mode: AngleMode, exact: Boolean? = null) {
        val value = ok(expr, mode)
        assertEquals(
            "$expr → expected $expected, was ${value.value}",
            0,
            value.value.compareTo(BigDecimal(expected)),
        )
        if (exact != null) assertEquals("$expr → exact flag", exact, value.exact)
    }

    private fun assertApproximate(expr: String, mode: AngleMode, notExpected: String) {
        val value = ok(expr, mode)
        assertFalse("$expr must not be reported as exact", value.exact)
        assertTrue(
            "$expr must not return the table value $notExpected, was ${value.value}",
            value.value.compareTo(BigDecimal(notExpected)) != 0,
        )
    }

    // ---- 1. huge DEG multiples of 15° --------------------------------------

    @Test fun hugePositiveDegreeAngleUsesTheReducedTableIndex() {
        // 150000000000 / 15 = 1e10; 1e10 mod 24 = 16 (240°), not the wrapped 8.
        assertValue("-0.866025403784438646763723170753", "sin(150000000000)", AngleMode.DEG, exact = true)
        assertValue("-0.5", "cos(150000000000)", AngleMode.DEG, exact = true)
    }

    @Test fun hugeNegativeDegreeAngleUsesTheReducedTableIndex() {
        // −1e10 mod 24 = 8 (120°); the old code wrapped it to 16.
        assertValue("0.866025403784438646763723170753", "sin(-150000000000)", AngleMode.DEG, exact = true)
        assertValue("-0.5", "cos(-150000000000)", AngleMode.DEG, exact = true)
    }

    @Test fun hugeDegreeAngleKeepsTanDomainUndefined() {
        // (150000000000 + 30) / 15 = 1e10 + 2 ≡ 18 (mod 24) → cos = 0.
        val result = ExpressionEngine.evaluate("tan(150000000030)", AngleMode.DEG)
        assertTrue("tan at a huge 90° + k·180° angle must fail, was $result", result is CalcResult.Err)
    }

    // ---- 2. huge RAD multiples of π/12 -------------------------------------

    @Test fun hugePositiveRadianAngleUsesTheReducedTableIndex() {
        assertValue("0", "sin(100000000000*pi)", AngleMode.RAD, exact = true)
        assertValue("1", "cos(100000000000*pi)", AngleMode.RAD, exact = true)
        // 1e11·π/12 = 1e11 steps of π/12; 1e11 mod 24 = 16 (240°).
        assertValue("-0.866025403784438646763723170753", "sin(100000000000*pi/12)", AngleMode.RAD, exact = true)
    }

    @Test fun hugeNegativeRadianAngleUsesTheReducedTableIndex() {
        assertValue("0", "sin(-100000000000*pi)", AngleMode.RAD, exact = true)
        assertValue("0.866025403784438646763723170753", "sin(-100000000000*pi/12)", AngleMode.RAD, exact = true)
    }

    // ---- 3. just off an exact multiple -------------------------------------

    @Test fun hugeAngleJustOffAnExactMultipleFallsBackToApproximation() {
        assertApproximate("sin(150000000000.5)", AngleMode.DEG, "-0.866025403784438646763723170753")
        assertApproximate("sin(100000000000*pi + 0.001)", AngleMode.RAD, "0")
    }

    // ---- 4. ordinary angles are unchanged ----------------------------------

    @Test fun ordinaryNiceAnglesAreUnchanged() {
        assertValue("0", "sin(0)", AngleMode.DEG, exact = true)
        assertValue("0.5", "sin(30)", AngleMode.DEG, exact = true)
        assertValue("0.707106781186547524400844362105", "sin(45)", AngleMode.DEG, exact = false)
        assertValue("1", "sin(90)", AngleMode.DEG, exact = true)
        assertValue("0.5", "sin(pi/6)", AngleMode.RAD, exact = true)
        assertValue("0.707106781186547524400844362105", "sin(pi/4)", AngleMode.RAD, exact = false)
    }
}

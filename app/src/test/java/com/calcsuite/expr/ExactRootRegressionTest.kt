package com.calcsuite.expr

import com.calcsuite.core.CalcResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Device D3: perfect roots were evaluated with the right value but labelled
 * `≈` because [Evaluator] never set the exactness flag for `root`. These tests
 * pin the value *and* the flag, which is what the UI uses to drop the "≈".
 */
class ExactRootRegressionTest {

    private fun eval(expression: String): EvalValue {
        val result = ExpressionEngine.evaluate(expression)
        assertTrue("Expected success for \"$expression\" but was $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    @Test
    fun perfectFourthRootIsExact() {
        val value = eval("root(16, 4)")
        assertEquals(0, value.value.compareTo(BigDecimal("2")))
        assertTrue("root(16, 4) must be exact, not \"≈ 2\"", value.exact)
    }

    @Test
    fun perfectCubeRootIsExact() {
        val cbrt = eval("cbrt(27)")
        assertEquals(0, cbrt.value.compareTo(BigDecimal("3")))
        assertTrue(cbrt.exact)

        // The general root form had the same defect for degree 3.
        val root = eval("root(27, 3)")
        assertEquals(0, root.value.compareTo(BigDecimal("3")))
        assertTrue(root.exact)
    }

    @Test
    fun irrationalRootStaysApproximate() {
        val value = eval("root(2, 2)")
        assertFalse("root(2, 2) has no exact decimal value", value.exact)
        assertTrue(abs(value.value.toDouble() - sqrt(2.0)) < 1e-12)
    }

    @Test
    fun rationalPerfectRootsAreExactToo() {
        val half = eval("root(0.25, 2)")
        assertEquals(0, half.value.compareTo(BigDecimal("0.5")))
        assertTrue(half.exact)

        val fifth = eval("root(1/16, 4)")
        assertEquals(0, fifth.value.compareTo(BigDecimal("0.5")))
        assertTrue(fifth.exact)
    }

    @Test
    fun oddRootOfANegativePerfectPowerIsExact() {
        val value = eval("root(-27, 3)")
        assertEquals(0, value.value.compareTo(BigDecimal("-3")))
        assertTrue(value.exact)
    }

    @Test
    fun identityIndexKeepsTheOperandExactness() {
        assertTrue(eval("root(7, 1)").exact)
        assertFalse(eval("root(1/3, 1)").exact)
    }
}

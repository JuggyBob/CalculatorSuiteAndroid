package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln

/**
 * Regressions for bug-hunt slice 06 findings 06-1, 06-2, 06-4, 06-7 and 06-9.
 * Each test name carries its finding id.
 */
class CalculusSlice06RegressionTest {

    private fun <T> okValue(result: CalcResult<T>): T {
        assertTrue("Expected success but was " + result, result is CalcResult.Ok)
        return (result as CalcResult.Ok<T>).value
    }

    private fun derivativeAt(expr: String, at: Double): Double {
        val d = okValue(DifferentiationEngine.derivative(expr, "x")).derivative
        val node = okValue(CalculusParser.parse(d))
        return okValue(Evaluator.eval(node, mapOf("x" to at)))
    }

    // ------------------------------------------------------------ 06-1 limits

    @Test
    fun finding06_1CeilFromTheRightIsOneNotTheFunctionValue() {
        val result = okValue(CalculusEngine.limit("ceil(x)", "x", "0", true, false))
        assertEquals("1", result.value)
    }

    @Test
    fun finding06_1FloorFromTheLeftIsMinusOneNotTheFunctionValue() {
        val result = okValue(CalculusEngine.limit("floor(x)", "x", "0", false, true))
        assertEquals("-1", result.value)
    }

    @Test
    fun finding06_1SignFromBothSidesDoesNotExist() {
        val result = okValue(CalculusEngine.limit("sign(x)", "x", "0", true, true))
        assertEquals("does not exist", result.value)
    }

    @Test
    fun finding06_1SidesThatDoAgreeStillUseTheFunctionValue() {
        // floor from the right really is 0, and a continuous function is unchanged.
        assertEquals("0", okValue(CalculusEngine.limit("floor(x)", "x", "0", true, false)).value)
        assertEquals("2", okValue(CalculusEngine.limit("x + 1", "x", "1", true, true)).value)
        assertEquals("0", okValue(CalculusEngine.limit("sqrt(abs(x))", "x", "0", true, true)).value)
    }

    @Test
    fun finding06_1LeftLimitOfSqrtAtZeroIsNotZero() {
        val result = CalculusEngine.limit("sqrt(x)", "x", "0", false, true)
        assertTrue("expected an error but got " + result, result is CalcResult.Err)
        assertEquals(ErrorKind.Domain, (result as CalcResult.Err).error.kind)
    }

    // ------------------------------------------------- 06-2 limits at infinity

    @Test
    fun finding06_2OneOverLogConvergesToZeroAtInfinity() {
        val value = okValue(CalculusEngine.limit("1/ln(x)", "x", "Infinity", true, true)).value
        assertFalse("must not be -infinity: " + value, value.contains("∞"))
        assertTrue("expected near 0 but got " + value, abs(value.toDouble()) < 0.01)
    }

    @Test
    fun finding06_2OneMinusPowerConvergesToOneAtInfinity() {
        val value = okValue(CalculusEngine.limit("1 - x^(-0.1)", "x", "Infinity", true, true)).value
        assertFalse("must not be +infinity: " + value, value.contains("∞"))
        assertEquals(1.0, value.toDouble(), 1e-6)
    }

    @Test
    fun finding06_2DecayingOscillationConvergesToItsMeanAtInfinity() {
        val value = okValue(CalculusEngine.limit("2 + sin(x)/x", "x", "Infinity", true, true)).value
        assertEquals(2.0, value.toDouble(), 1e-6)
    }

    @Test
    fun finding06_2SlowDivergenceAndOscillationAreStillDetected() {
        // ln(x) has constant increments per decade: still +infinity.
        assertEquals("∞", okValue(CalculusEngine.limit("ln(x)", "x", "Infinity", true, true)).value)
        // sin(x) oscillates without decaying: still does not exist.
        assertEquals("does not exist", okValue(CalculusEngine.limit("sin(x)", "x", "Infinity", true, true)).value)
        assertEquals("∞", okValue(CalculusEngine.limit("e^x", "x", "Infinity", true, true)).value)
    }

    // ------------------------------------------ 06-4 definite integral poles

    @Test
    fun finding06_4OffDyadicPoleIsAnErrorNotAFiniteNumber() {
        val result = IntegrationEngine.definite("1/(x - 0.3)", "x", "0", "1")
        assertTrue("expected an error but got " + result, result is CalcResult.Err)
        assertEquals(ErrorKind.Domain, (result as CalcResult.Err).error.kind)
    }

    @Test
    fun finding06_4PolePositionDoesNotMatter() {
        val result = IntegrationEngine.definite("1/(x - 0.31)", "x", "0", "1")
        assertTrue("expected an error but got " + result, result is CalcResult.Err)
        val dyadic = IntegrationEngine.definite("1/(x - 0.25)", "x", "0", "1")
        assertTrue("expected an error but got " + dyadic, dyadic is CalcResult.Err)
    }

    @Test
    fun finding06_4IntegrableSquareRootSingularityStillIntegrates() {
        val result = okValue(IntegrationEngine.definite("1/sqrt(abs(x - 0.3))", "x", "0", "1"))
        // True value is 2*sqrt(0.3) + 2*sqrt(0.7) = 2.768765168...; the
        // adaptive estimate at the depth limit is only required to be close.
        assertEquals(2.768765168, result.value.toDouble(), 0.05)
    }

    // --------------------------------------------- 06-7 two-argument derivatives

    @Test
    fun finding06_7AtanWithConstantSecondArgument() {
        assertEquals(0.5, derivativeAt("atan(x, 2)", 0.0), 1e-12)
        assertEquals(0.4, derivativeAt("atan(x, 2)", 1.0), 1e-12)
    }

    @Test
    fun finding06_7AtanWithVaryingSecondArgument() {
        assertEquals(-0.2, derivativeAt("atan(1, x)", 2.0), 1e-12)
        assertEquals(0.5, derivativeAt("atan2(x, 2)", 0.0), 1e-12)
    }

    @Test
    fun finding06_7LogWithVaryingBase() {
        val expected = -ln(10.0) / (2.0 * ln(2.0) * ln(2.0))
        assertEquals(expected, derivativeAt("log(10, x)", 2.0), 1e-9)
    }

    @Test
    fun finding06_7LogOfXBaseXIsConstant() {
        assertEquals(0.0, derivativeAt("log(x, x)", 2.0), 1e-9)
    }

    @Test
    fun finding06_7LogWithConstantBaseIsUnchanged() {
        assertEquals(1.0 / (2.0 * ln(2.0)), derivativeAt("log(x, 2)", 2.0), 1e-12)
        assertEquals(1.0 / (2.0 * ln(10.0)), derivativeAt("log(x)", 2.0), 1e-12)
    }

    // ------------------------------------------------------------ 06-9 series

    @Test
    fun finding06_9OverflowingTermsAreUnknownNotConvergent() {
        val result = okValue(CalculusEngine.series("k^k", "k", 100L, 200L))
        assertFalse("must not claim convergence: " + result.verdict, result.verdict.contains("Converges numerically"))
        assertTrue(result.verdict.contains("could not be determined"))
    }

    @Test
    fun finding06_9TermsTendingToOneOverEDiverge() {
        val result = okValue(CalculusEngine.series("(k/(k+1))^k", "k", 1L, 1000L))
        assertFalse("must not claim convergence: " + result.verdict, result.verdict.contains("Converges numerically"))
        assertTrue("expected divergence but got " + result.verdict, result.verdict.contains("Diverges"))
    }

    @Test
    fun finding06_9GenuinelyVanishingTermsStillConvergeNumerically() {
        val vanishing = okValue(CalculusEngine.series("(1/(k+1))^k", "k", 1L, 100L))
        assertEquals("Converges numerically", vanishing.verdict)
        val growing = okValue(CalculusEngine.series("(k+1)^2", "k", 1L, 100L))
        assertTrue("expected divergence but got " + growing.verdict, growing.verdict.contains("Diverges"))
    }
}

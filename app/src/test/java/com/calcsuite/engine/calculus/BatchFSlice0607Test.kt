package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Batch F regressions for bug-hunt slices 06/07 (Medium wrong-math pass):
 * 06-3, 06-5, 06-6, 06-8, 06-10, 06-11, 06-12, 06-13, 06-14, 06-15 and
 * 07-F5, 07-F6, 07-F7, 07-F8, 07-F9, 07-F10, 07-F11, 07-F12, 07-F13, 07-F15.
 * Each test name carries its finding id.
 */
class BatchFSlice0607Test {

    private fun <T> okValue(result: CalcResult<T>): T {
        assertTrue("Expected success but was " + result, result is CalcResult.Ok)
        return (result as CalcResult.Ok<T>).value
    }

    private fun errOf(result: CalcResult<*>): CalcResult.Err {
        assertTrue("Expected error but was " + result, result is CalcResult.Err)
        return result as CalcResult.Err
    }

    private fun derivativeValueAt(expr: String, at: Double): Double {
        val d = okValue(DifferentiationEngine.derivative(expr, "x")).derivative
        val node = okValue(CalculusParser.parse(d))
        return okValue(Evaluator.eval(node, mapOf("x" to at)))
    }

    // ------------------------------------------------------------- 06-3 limits

    @Test
    fun finding06_3SlowLogConvergenceIsZeroNotDoesNotExist() {
        val result = okValue(CalculusEngine.limit("1/ln(1/abs(x))", "x", "0", true, true))
        assertFalse("must not be does-not-exist: " + result.value, result.value.contains("does not exist"))
        assertTrue("expected near 0 but was " + result.value, abs(result.value.toDouble()) < 1e-6)
    }

    @Test
    fun finding06_3LargeFiniteLimitIsNotInfinity() {
        val result = okValue(CalculusEngine.limit("(1 - cos(1000000*x))/x^2", "x", "0", true, true))
        assertFalse("must not be infinity: " + result.value, result.value.contains("∞"))
        assertEquals(5e11, result.value.toDouble(), 5e11 * 0.02)
    }

    // ---------------------------------------------------- 06-5 improper integrals

    @Test
    fun finding06_5ImproperIntegralToInfinity() {
        val r = okValue(IntegrationEngine.definite("exp(-x)", "x", "0", "Infinity"))
        assertEquals(1.0, r.value.toDouble(), 1e-6)
    }

    @Test
    fun finding06_5IntegrableEndpointSingularities() {
        assertEquals(2.0, okValue(IntegrationEngine.definite("1/sqrt(x)", "x", "0", "1")).value.toDouble(), 1e-6)
        assertEquals(-1.0, okValue(IntegrationEngine.definite("ln(x)", "x", "0", "1")).value.toDouble(), 1e-6)
        assertEquals(
            0.946083070367183,
            okValue(IntegrationEngine.definite("sin(x)/x", "x", "0", "1")).value.toDouble(),
            1e-6,
        )
    }

    @Test
    fun finding06_5DivergentEndpointPoleIsStillAnError() {
        val result = IntegrationEngine.definite("1/x", "x", "0", "1")
        assertEquals(ErrorKind.Domain, errOf(result).error.kind)
    }

    // ------------------------------------------- 06-6 narrow feature not missed

    @Test
    fun finding06_6NarrowGaussianIsNotReportedAsZero() {
        val r = okValue(IntegrationEngine.definite("exp(-((x - 0.1)/0.001)^2)", "x", "0", "1"))
        assertEquals(0.001772453850905516, r.value.toDouble(), 1e-8)
        assertFalse(r.method.contains("not fully converged"))
    }

    // ------------------------------------------- 06-8 / 07-F9 root derivative

    @Test
    fun finding06_8RootDerivativeIsDefinedForNegativeOddRoots() {
        assertEquals(1.0 / 12.0, derivativeValueAt("root(x, 3)", -8.0), 1e-9)
    }

    @Test
    fun finding07_F9TaylorOfCubeRootAboutNegativeCentre() {
        val r = okValue(CalculusEngine.taylor("root(x, 3)", "x", "-8", "2"))
        assertTrue("expected the 1/12 coefficient in " + r.steps, r.steps.any { it.contains("0.0833333333") })
    }

    // ------------------------------------------- 06-10 / 07-F7 series labelling

    @Test
    fun finding06_10CappedSeriesLabelsTheRangeActuallySummed() {
        // Generic (non-recognised) series over a huge range: the partial sum
        // must be labelled with the capped range actually summed, not the
        // requested one. (1/k itself is now recognised as a p-series, see
        // finding07_F7HarmonicSeriesInDivSpellingDiverges.)
        val r = okValue(CalculusEngine.series("cbrt(k)", "k", 1L, 1000000L))
        assertEquals("Series too long to evaluate", r.verdict)
        assertTrue("steps must show the capped range: " + r.steps, r.steps.any { it.contains("∑ from 1 to 5000 of") })
        assertFalse("steps must not claim the full range: " + r.steps, r.steps.any { it.contains("∑ from 1 to 1000000 of") })
        var cbrtSum5000 = 0.0
        for (k in 1..5000) cbrtSum5000 += Math.cbrt(k.toDouble())
        val partial = r.steps.first { it.startsWith("Partial sum = ") }.removePrefix("Partial sum = ")
        assertEquals(cbrtSum5000, partial.toDouble(), 1e-6)
    }

    @Test
    fun finding07_F7HarmonicSeriesInDivSpellingDiverges() {
        val r = okValue(CalculusEngine.series("1/k", "k", 1L, 40L))
        assertTrue("expected Diverges but got " + r.verdict, r.verdict.contains("Diverges"))
    }

    @Test
    fun finding07_F15PSeriesWithUndefinedFirstTermIsAnError() {
        val result = CalculusEngine.series("k^-2", "k", 0L, 100L)
        assertEquals(ErrorKind.Domain, errOf(result).error.kind)
    }

    // ------------------------------------------------- 06-11 geometric bases

    @Test
    fun finding06_11NegativeBaseIsRecognisedAsGeometric() {
        val r = okValue(CalculusEngine.series("-0.9999^k", "k", 0L, 1000000L))
        assertEquals("Converges", r.verdict)
        val exact = r.steps.last { it.startsWith("Exact sum") }.substringAfterLast("= ")
        assertEquals(0.5000250013, exact.toDouble(), 1e-8)
    }

    @Test
    fun finding06_11FractionalBaseIsRecognisedAsGeometric() {
        val r = okValue(CalculusEngine.series("(1/2)^k", "k", 0L, 100L))
        assertEquals("Converges", r.verdict)
    }

    @Test
    fun finding06_11NegatedTwoPowDiverges() {
        val r = okValue(CalculusEngine.series("-2^k", "k", 0L, 10L))
        assertTrue("expected Diverges but got " + r.verdict, r.verdict.contains("Diverges"))
    }

    @Test
    fun finding07_F6MinusOnePowDiverges() {
        val r = okValue(CalculusEngine.series("(-1)^k", "k", 1L, 100L))
        assertTrue("expected Diverges but got " + r.verdict, r.verdict.contains("Diverges"))
    }

    // ------------------------------------------------- 06-12 indefinite patterns

    @Test
    fun finding06_12ElementaryIntegrandsAreIntegratedExactly() {
        val cases = listOf(
            "sqrt(x)" to "x^1.5",
            "ln(x)" to "ln",
            "tan(x)" to "cos",
            "2^x" to "2^x",
            "1/(1 + x^2)" to "atan",
            "x^-1" to "ln",
            "1/(x^2)" to "x^-1",
        )
        for ((expr, needle) in cases) {
            val r = okValue(IntegrationEngine.indefinite(expr, "x"))
            assertTrue(expr + " must be exact, got " + r.value, r.exact)
            assertTrue(expr + " antiderivative must contain " + needle + ", got " + r.value, r.value.contains(needle))
        }
    }

    @Test
    fun finding06_12UnfoundAntiderivativeDoesNotClaimNonElementarity() {
        val r = okValue(IntegrationEngine.indefinite("sin(x^2)", "x"))
        assertFalse(r.exact)
        assertTrue(
            "fallback must not assert non-elementarity: " + r.value,
            r.value.startsWith("No elementary antiderivative found by the available rules"),
        )
    }

    // ------------------------------------------- 06-13 odd-root antiderivatives

    @Test
    fun finding06_13CbrtAntiderivativeIsDefinedAtNegativePoints() {
        val r = okValue(IntegrationEngine.indefinite("cbrt(x)", "x"))
        assertTrue(r.exact)
        assertTrue("antiderivative must stay in cbrt form: " + r.value, r.value.contains("cbrt(x)"))
        val body = r.value.removeSuffix(" + C")
        val node = okValue(CalculusParser.parse(body))
        assertEquals(12.0, okValue(Evaluator.eval(node, mapOf("x" to -8.0))), 1e-9)
    }

    @Test
    fun finding06_13RootAntiderivativeIsDefinedAtNegativePoints() {
        val r = okValue(IntegrationEngine.indefinite("root(x, 3)", "x"))
        assertTrue(r.exact)
        assertTrue("antiderivative must stay in root form: " + r.value, r.value.contains("root(x, 3)"))
        val body = r.value.removeSuffix(" + C")
        val node = okValue(CalculusParser.parse(body))
        assertEquals(12.0, okValue(Evaluator.eval(node, mapOf("x" to -8.0))), 1e-9)
    }

    // ------------------------------------------- 06-14 printer round-trip (fixed in Batch A)

    @Test
    fun finding06_14PrintedQuotientWithProductDenominatorRoundTrips() {
        val printed = NodePrinter.print(okValue(CalculusParser.parse("1/(2*x)")))
        val node = okValue(CalculusParser.parse(printed))
        assertEquals(0.125, okValue(Evaluator.eval(node, mapOf("x" to 4.0))), 1e-12)
    }

    // ------------------------------------------------- 06-15 / 07-F10 formatting

    @Test
    fun finding06_15TinySummationResultIsNotZero() {
        val r = okValue(CalculusEngine.summation("0.00000000001", "k", "1", "1"))
        assertEquals("1e-11", r.verdict)
        assertEquals(1e-11, r.verdict.toDouble(), 1e-21)
    }

    @Test
    fun finding07_F10TinyNegativeResultIsNotNegativeZero() {
        val r = okValue(CalculusEngine.summation("-0.00000000001", "k", "1", "1"))
        assertEquals("-1e-11", r.verdict)
    }

    @Test
    fun finding06_15TinyDerivativeCoefficientSurvivesPrinting() {
        assertEquals(6e-11, derivativeValueAt("0.00000000001*x^2", 3.0), 1e-21)
    }

    @Test
    fun finding07_F10TinyQuadraticExtremaHasItsMinimum() {
        val r = okValue(EquationEngine.extrema("0.000000000001*x^2", "-2", "2"))
        assertTrue(
            "expected a minimum at 0, got " + r.points,
            r.points.any { abs(it.first) < 1e-6 && it.third.contains("minimum", ignoreCase = true) },
        )
    }

    // ------------------------------------------------- 07-F5 endpoint extrema

    @Test
    fun finding07_F5EndpointMaximumIsReported() {
        val r = okValue(EquationEngine.extrema("x^2", "-5", "0"))
        assertTrue(
            "expected endpoint maximum at -5, got " + r.points,
            r.points.any { abs(it.first + 5.0) < 1e-9 && it.third.contains("Endpoint", ignoreCase = true) && it.third.contains("maximum", ignoreCase = true) },
        )
    }

    @Test
    fun finding07_F5MonotonicFunctionHasBothEndpointExtrema() {
        val r = okValue(EquationEngine.extrema("x", "0", "5"))
        assertTrue(
            "expected endpoint minimum at 0, got " + r.points,
            r.points.any { abs(it.first) < 1e-9 && abs(it.second) < 1e-9 && it.third.contains("Endpoint", ignoreCase = true) },
        )
        assertTrue(
            "expected endpoint maximum at 5, got " + r.points,
            r.points.any { abs(it.first - 5.0) < 1e-9 && abs(it.second - 5.0) < 1e-9 && it.third.contains("Endpoint", ignoreCase = true) },
        )
    }

    // ------------------------------------------------- 07-F8 truncated Taylor

    @Test
    fun finding07_F8TaylorWithUndefinedDerivativeIsAnError() {
        val result = CalculusEngine.taylor("abs(x)", "x", "0", "3")
        assertEquals(ErrorKind.Domain, errOf(result).error.kind)
    }

    // ------------------------------------------------- 07-F11 hardcoded variable x

    @Test
    fun finding07_F11RootsUseTheExpressionsOwnVariable() {
        val r = okValue(EquationEngine.solveRoots("t - 2", "0", "5"))
        assertTrue("expected a root near 2, got " + r.roots, r.roots.any { abs(it - 2.0) < 1e-6 })
    }

    @Test
    fun finding07_F11ExtremaUseTheExpressionsOwnVariable() {
        val r = okValue(EquationEngine.extrema("t^2", "-1", "1"))
        assertTrue(
            "expected a minimum at 0, got " + r.points,
            r.points.any { abs(it.first) < 1e-6 && it.third.contains("minimum", ignoreCase = true) },
        )
    }

    @Test
    fun finding07_F11MultiVariableRootsAreAnErrorNotEmptyOk() {
        val result = EquationEngine.solveRoots("x + t", "0", "5")
        assertEquals(ErrorKind.InvalidInput, errOf(result).error.kind)
    }

    // ------------------------------------------------- 07-F12 non-finite inputs

    @Test
    fun finding07_F12NaNAndInfiniteBoundsAreRejected() {
        assertEquals(ErrorKind.InvalidInput, errOf(EquationEngine.solveRoots("x - 1", "NaN", "5")).error.kind)
        assertEquals(ErrorKind.InvalidInput, errOf(EquationEngine.extrema("x^2", "-Infinity", "1")).error.kind)
        assertEquals(ErrorKind.InvalidInput, errOf(CalculusEngine.taylor("x", "x", "NaN", "2")).error.kind)
        assertEquals(ErrorKind.InvalidInput, errOf(CalculusEngine.taylor("5", "x", "Infinity", "2")).error.kind)
        assertEquals(ErrorKind.InvalidInput, errOf(IntegrationEngine.definite("x", "x", "NaN", "1")).error.kind)
    }

    // ------------------------------------------------- 07-F13 summation caps

    @Test
    fun finding07_F13SummationAndProductCapsCountTerms() {
        assertEquals(
            ErrorKind.InvalidInput,
            errOf(CalculusEngine.summation("1", "k", "0", "100000")).error.kind,
        )
        assertEquals(
            ErrorKind.InvalidInput,
            errOf(CalculusEngine.product("1", "k", "0", "5000")).error.kind,
        )
        val okSum = okValue(CalculusEngine.summation("1", "k", "0", "99999"))
        assertEquals("100000", okSum.verdict)
    }
}

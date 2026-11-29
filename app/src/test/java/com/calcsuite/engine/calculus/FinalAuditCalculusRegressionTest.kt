package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM regressions for the calculus/ODE issues in the final mathematics audit. */
class FinalAuditCalculusRegressionTest {

    private fun <T> okValue(result: CalcResult<T>): T {
        assertTrue("Expected success but was $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok<T>).value
    }

    private fun node(expr: String): Node = okValue(CalculusParser.parse(expr))

    @Test
    fun exactAntiderivativesRoundTripTheAuditExamples() {
        val cases = listOf(
            "y" to mapOf("x" to 0.7, "y" to 3.0),
            "(2*x + 1)^2" to mapOf("x" to -1.2),
            "1/(2*x)" to mapOf("x" to 0.7),
            "sin(2*x)" to mapOf("x" to 0.4),
        )
        for ((expr, environment) in cases) {
            val integrand = node(expr)
            val anti = IntegrationEngine.antiderivative(integrand, "x")
            assertNotNull("no verified antiderivative for $expr", anti)
            val derivative = okValue(DifferentiationEngine.differentiate(anti!!, "x"))
            val expected = okValue(Evaluator.eval(integrand, environment))
            val actual = okValue(Evaluator.eval(derivative, environment))
            assertEquals("F'(x) != $expr", expected, actual, 1e-9)

            val result = okValue(IntegrationEngine.indefinite(expr, "x"))
            assertTrue("$expr must be reported as exact", result.exact)
        }
    }

    @Test
    fun unverifiedAntiderivativePatternsAreNotReportedAsExact() {
        // Neither a non-constant chain factor nor a composite sine has a
        // recognized constant-coefficient substitution in this integrator.
        assertTrue(IntegrationEngine.antiderivative(node("(x^2)^3"), "x") == null)
        val result = okValue(IntegrationEngine.indefinite("sin(x^2)", "x"))
        assertFalse(result.exact)
    }

    @Test
    fun oneSidedPolesDivergeAndOppositeInfinitiesDoNotFormALimit() {
        assertEquals("∞", okValue(CalculusEngine.limit("1/x", "x", "0", true, false)).value)
        assertEquals("-∞", okValue(CalculusEngine.limit("1/x", "x", "0", false, true)).value)
        assertEquals("does not exist", okValue(CalculusEngine.limit("1/x", "x", "0", true, true)).value)
    }

    @Test
    fun infinityLimitsDistinguishOscillationAndLargeFiniteAsymptotes() {
        assertEquals("does not exist", okValue(CalculusEngine.limit("sin(x)", "x", "Infinity", true, true)).value)
        assertEquals(
            "10000000000000",
            okValue(CalculusEngine.limit("1e13 + 1/x", "x", "Infinity", true, true)).value,
        )
    }

    @Test
    fun removableLimitsStillConvergeNumerically() {
        val result = okValue(CalculusEngine.limit("sin(x)/x", "x", "0", true, true))
        assertEquals(1.0, result.value.toDouble(), 1e-6)
    }

    @Test
    fun zeroSecondDerivativeDoesNotAutomaticallyMeanInflection() {
        val quartic = okValue(EquationEngine.extrema("x^4", "-2", "2"))
        val origin = quartic.points.first { kotlin.math.abs(it.first) < 1e-8 }
        assertEquals("Local minimum", origin.third)

        val cubic = okValue(EquationEngine.extrema("x^3", "-2", "2"))
        val cubicOrigin = cubic.points.first { kotlin.math.abs(it.first) < 1e-8 }
        assertEquals("Stationary point (inflection)", cubicOrigin.third)
    }

    @Test
    fun absoluteValueDerivativeIsUndefinedAtTheCusp() {
        val derivative = okValue(DifferentiationEngine.derivative("abs(x)", "x")).derivative
        assertEquals(1.0, okValue(Evaluator.eval(node(derivative), mapOf("x" to 2.0))), 1e-12)
        assertEquals(-1.0, okValue(Evaluator.eval(node(derivative), mapOf("x" to -2.0))), 1e-12)
        val atCusp = Evaluator.eval(node(derivative), mapOf("x" to 0.0))
        assertTrue("the cusp must not evaluate to sign(0)=0: $atCusp", atCusp is CalcResult.Err)
        assertEquals(ErrorKind.Domain, (atCusp as CalcResult.Err).error.kind)
    }
}

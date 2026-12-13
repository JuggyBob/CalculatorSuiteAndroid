package com.calcsuite.engine.calculus.ode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch L slice 08 regression tests: 08-15 (vacuous verification),
 * 08-19 (error reports over truncated points) and 08-20 (non-finite
 * condition numbers).
 */
class BatchL08Test {

    private fun condition(order: Int, at: Double, value: Double) =
        OdeCondition(order, at, value, "y(" + at + ") = " + value)

    @Test
    fun verificationIsNotVacuousWhenThePotentialCannotBeSampled() {
        // 08-15: (x*z)*y' + z*y = x^2 is exact (M = z*y - x^2, N = x*z, both
        // mixed partials are z), but the potential x*z*y - x^3/3 mentions the
        // parameter z, which verifyPotential does not bind. Every sample
        // used to fail, the worst residual stayed 0, and the potential was
        // reported verified. It must not be.
        val result = OdeSolver.solve(OdeRequest("(x*z)*y' + z*y = x^2"))
        val verified = (result as? OdeResult.Solved)?.solution?.verification?.verified
        assertTrue(
            "a potential that could not be sampled at any point must not verify, but got: " + result,
            verified != true,
        )
    }

    @Test
    fun anOrdinaryExactEquationStillVerifies() {
        // 08-15 control: a genuinely exact equation whose potential samples
        // all evaluate still produces a verified solution.
        val result = OdeSolver.solve(OdeRequest("x*y' + 2y = y + x^2"))
        assertTrue("expected a solution but got " + result, result is OdeResult.Solved)
        val solution = (result as OdeResult.Solved).solution
        assertEquals(OdeMethod.EXACT, solution.method)
        assertTrue("the potential should verify", solution.verification!!.verified)
    }

    @Test
    fun numericalErrorIndicatorCoversStepsBeyondTheStoredPoints() {
        // 08-19: 5000 RK4 steps at h = 0.001 are truncated to 2000 stored
        // points. The old indicator recomputed step changes over the stored
        // list, whose last jump (step ~1999 to the endpoint) is about 141;
        // the true largest per-step change is about 0.148.
        val result = OdeSolver.solve(
            OdeRequest(
                "y' = y",
                mode = SolveMode.NUMERICAL,
                conditions = listOf(condition(0, 0.0, 1.0)),
                numerical = NumericalSettings(from = 0.0, to = 5.0, step = 0.001, method = NumericalMethod.RK4),
            ),
        )
        assertTrue("expected a solution but got " + result, result is OdeResult.Solved)
        val numerical = (result as OdeResult.Solved).solution.numerical!!
        assertEquals(NumericalOdeSolver.MAX_POINTS, numerical.points.size)
        val indicator = numerical.errorIndicator!!
        val largest = indicator.substringAfter(": ").substringBefore(". This").toDouble()
        assertTrue(
            "largest step change should be about 0.148 over all 5000 steps, but was " + largest,
            largest in 0.1..0.2,
        )
    }

    @Test
    fun numericalComparisonCoversStepsBeyondTheStoredPoints() {
        // 08-19: Euler on y' = cos(x) with h = 0.001 to x = 5. The true
        // largest error (near x = pi) is 0.001; over the stored points only
        // (steps to x ~ 2 plus the endpoint) it is about 0.000707.
        val result = OdeSolver.solve(
            OdeRequest(
                "y' = cos(x)",
                mode = SolveMode.NUMERICAL,
                conditions = listOf(condition(0, 0.0, 0.0)),
                numerical = NumericalSettings(
                    from = 0.0, to = 5.0, step = 0.001,
                    method = NumericalMethod.EULER, knownSolution = "sin(x)",
                ),
            ),
        )
        assertTrue("expected a solution but got " + result, result is OdeResult.Solved)
        val comparison = (result as OdeResult.Solved).solution.numerical!!.comparison!!
        val worst = comparison.substringAfterLast("is ").trimEnd('.').toDouble()
        assertTrue(
            "largest error over all steps should be about 0.001, but was " + worst,
            worst in 0.0009..0.0011,
        )
    }

    @Test
    fun conditionParserRejectsNonFiniteNumbers() {
        // 08-20: NaN, Infinity and overflows such as 1e999 parse as doubles
        // in Kotlin but are not usable condition points or values.
        assertNull(OdeConditionParser.parse("y(0) = NaN"))
        assertNull(OdeConditionParser.parse("y(0) = Infinity"))
        assertNull(OdeConditionParser.parse("y(0) = -Infinity"))
        assertNull(OdeConditionParser.parse("y(0) = 1e999"))
        assertNull(OdeConditionParser.parse("y(NaN) = 1"))
        assertNull(OdeConditionParser.parse("y(Infinity) = 1"))
        assertNull(OdeConditionParser.parse("y(1e999) = 1"))
        val parsed = OdeConditionParser.parse("y'(0) = -2.5")
        assertNotNull(parsed)
        assertEquals(1, parsed!!.order)
        assertEquals(0.0, parsed.at, 0.0)
        assertEquals(-2.5, parsed.value, 0.0)
    }
}

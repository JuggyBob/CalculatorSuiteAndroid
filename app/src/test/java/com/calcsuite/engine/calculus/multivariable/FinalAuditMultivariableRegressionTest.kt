package com.calcsuite.engine.calculus.multivariable

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.engine.calculus.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regressions for critical-point refinement, oriented integrals and partial order. */
class FinalAuditMultivariableRegressionTest {

    private fun parse(text: String): Node =
        (MultivariableEngine.parse(text, listOf("x", "y", "z")) as CalcResult.Ok).value

    @Test
    fun criticalPointSearchDoesNotReturnOutOfBoxOrNoncriticalPoints() {
        val function = parse("x^2 + y^2 - 100")
        val variables = listOf("x", "y")
        val box = listOf(doubleArrayOf(-1.0, 1.0), doubleArrayOf(-1.0, 1.0))
        val result = MultivariableEngine.criticalPoints(function, variables, box)
        assertTrue("expected a completed search but got $result", result is CalcResult.Ok)
        val points = (result as CalcResult.Ok).value
        // Despite the audit's wording, x²+y²−100 itself has a critical point
        // at (0,0). The defect was publishing Newton's out-of-box image (100,0)
        // as another minimum. Only the genuine in-box critical point may remain.
        assertEquals(1, points.size)
        assertEquals(0.0, points.single().point[0], 1e-12)
        assertEquals(0.0, points.single().point[1], 1e-12)
        assertEquals(PointClass.MINIMUM, points.single().classification)

        // A separate search with a real root must still return only points in
        // the box whose gradient residual is numerically zero.
        val shifted = MultivariableEngine.criticalPoints(
            parse("(x - 0.2)^2 + (y + 0.3)^2"), variables, box,
        )
        val found = (shifted as CalcResult.Ok).value
        assertEquals(1, found.size)
        val point = found.single().point
        assertTrue(point[0] in -1.0..1.0 && point[1] in -1.0..1.0)
        val gradient = (MultivariableEngine.gradient(parse("(x - 0.2)^2 + (y + 0.3)^2"), variables) as CalcResult.Ok).value
        val residual = gradient.sumOf { component ->
            val value = MultivariableEngine.evaluate(component, variables, point)!!
            value * value
        }
        assertEquals(0.0, kotlin.math.sqrt(residual), 1e-7)
    }

    @Test
    fun reversedDoubleIntegralBoundsKeepTheirOrientation() {
        val result = MultivariableEngine.doubleIntegral(
            parse("1"), listOf("x", "y"),
            listOf(doubleArrayOf(1.0, 0.0), doubleArrayOf(0.0, 1.0)),
        )
        assertEquals(-1.0, (result as CalcResult.Ok).value, 1e-12)
    }

    @Test
    fun reversedTripleIntegralBoundsMultiplyTheirSigns() {
        val oneReversed = MultivariableEngine.tripleIntegral(
            parse("1"), listOf("x", "y", "z"),
            listOf(
                doubleArrayOf(1.0, 0.0),
                doubleArrayOf(0.0, 2.0),
                doubleArrayOf(0.0, 1.0),
            ),
        )
        assertEquals(-2.0, (oneReversed as CalcResult.Ok).value, 1e-12)

        val twoReversed = MultivariableEngine.tripleIntegral(
            parse("1"), listOf("x", "y", "z"),
            listOf(
                doubleArrayOf(1.0, 0.0),
                doubleArrayOf(2.0, 0.0),
                doubleArrayOf(0.0, 1.0),
            ),
        )
        assertEquals(2.0, (twoReversed as CalcResult.Ok).value, 1e-12)
    }

    @Test
    fun partialDerivativeRequiresAPositiveOrder() {
        for (order in listOf(-1, 0)) {
            val result = MultivariableEngine.partialDerivative(parse("x^2 + y^2"), "x", order)
            assertTrue("order $order must be rejected", result is CalcResult.Err)
            assertEquals(ErrorKind.InvalidInput, (result as CalcResult.Err).error.kind)
        }
    }
}

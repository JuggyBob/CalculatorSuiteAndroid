package com.calcsuite.engine.calculus.ode

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.calculus.Evaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp

/** Regressions for symbolic and numerical ODE defects from the final audit. */
class FinalAuditOdeRegressionTest {

    private fun condition(order: Int, at: Double, value: Double) =
        OdeCondition(order, at, value, "condition")

    private fun solve(request: OdeRequest): OdeSolution {
        val result = OdeSolver.solve(request)
        assertTrue("expected a solution but got $result", result is OdeResult.Solved)
        return (result as OdeResult.Solved).solution
    }

    private fun evaluate(solution: OdeSolution, x: Double): Double {
        assertNotNull("the solution should have a verification tree", solution.solutionNode)
        return (Evaluator.eval(solution.solutionNode!!, mapOf("x" to x)) as CalcResult.Ok).value
    }

    @Test
    fun nonhomogeneousConstantCoefficientIvpIncludesTheParticularSolution() {
        val solution = solve(
            OdeRequest(
                "y'' + y = 1",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, 0.0), condition(1, 0.0, 0.0)),
            ),
        )
        assertEquals(listOf("C1" to "-1", "C2" to "0"), solution.constants)
        assertEquals(0.0, evaluate(solution, 0.0), 1e-12)
        assertEquals(2.0, evaluate(solution, Math.PI), 1e-12)
        assertTrue("expected 1-cos(x), got ${solution.particularSolution}", solution.particularSolution!!.contains("cos(x)"))
        assertEquals("1 − cos(x)", solution.particularSolution)
        assertTrue("ODE residual verification should pass", solution.verification!!.verified)
        assertTrue(
            "condition residuals should be part of verification: ${solution.verification!!.detail}",
            solution.verification!!.detail!!.contains("initial-condition residual"),
        )
    }

    @Test
    fun repeatedComplexRootsProduceTheFullPolynomialTimesTrigBasis() {
        val parsed = OdeParser.parse("y'''' + 2*y'' + y = 0") as CalcResult.Ok
        val result = ConstantCoefficientSolver.solve(parsed.value)
        assertNotNull(result)
        assertEquals(4, result!!.basis.size)
        val homogeneous = result.homogeneous
        assertTrue("missing cos(x) in $homogeneous", homogeneous.contains("cos(x)"))
        assertTrue("missing sin(x) in $homogeneous", homogeneous.contains("sin(x)"))
        assertTrue("missing x·cos(x) in $homogeneous", homogeneous.contains("x·cos(x)"))
        assertTrue("missing x·sin(x) in $homogeneous", homogeneous.contains("x·sin(x)"))

        val solution = solve(OdeRequest("y'''' + 2*y'' + y = 0"))
        assertTrue(solution.generalSolution!!.contains("x·cos(x)"))
        assertTrue(solution.generalSolution!!.contains("x·sin(x)"))
    }

    @Test
    fun undefinedStartingSlopeIsAnInvalidNumericalResult() {
        val request = OdeRequest(
            "y' = 1/y",
            mode = SolveMode.NUMERICAL,
            conditions = listOf(condition(0, 0.0, 0.0)),
            numerical = NumericalSettings(from = 0.0, to = 1.0, step = 0.1),
        )
        val result = OdeSolver.solve(request)
        assertTrue("an undefined slope must not be Solved: $result", result is OdeResult.Invalid)
        assertTrue((result as OdeResult.Invalid).message.contains("undefined"))
        assertTrue(result.message.contains("x = 0"))
        assertTrue(result.message.contains("y = 0"))
    }

    @Test
    fun undefinedLaterRkStageIsAnInvalidNumericalResult() {
        val request = OdeRequest(
            "y' = 1/(x - 0.5)",
            mode = SolveMode.NUMERICAL,
            conditions = listOf(condition(0, 0.0, 0.0)),
            numerical = NumericalSettings(from = 0.0, to = 1.0, step = 1.0),
        )
        val result = OdeSolver.solve(request)
        assertTrue("a later undefined stage must not be Solved: $result", result is OdeResult.Invalid)
        assertTrue((result as OdeResult.Invalid).message.contains("x = 0.5"))
    }

    @Test
    fun nonDivisibleNumericalIntervalTakesAShortenedFinalStep() {
        val solution = solve(
            OdeRequest(
                "y' = 1",
                mode = SolveMode.NUMERICAL,
                conditions = listOf(condition(0, 0.0, 0.0)),
                numerical = NumericalSettings(from = 0.0, to = 1.0, step = 0.3),
            ),
        )
        val numerical = solution.numerical!!
        assertEquals(1.0, numerical.points.last().x, 1e-12)
        assertEquals(1.0, numerical.points.last().y, 1e-12)
        assertEquals(5, numerical.points.size)
        assertEquals(0.9, numerical.points[3].x, 1e-12)
    }

    @Test
    fun stepLargerThanIntervalStillTakesOneShortenedStep() {
        val solution = solve(
            OdeRequest(
                "y' = 1",
                mode = SolveMode.NUMERICAL,
                conditions = listOf(condition(0, 0.0, 0.0)),
                numerical = NumericalSettings(from = 0.0, to = 1.0, step = 2.0),
            ),
        )
        val points = solution.numerical!!.points
        assertEquals(2, points.size)
        assertEquals(1.0, points.last().x, 1e-12)
        assertEquals(1.0, points.last().y, 1e-12)
    }

    @Test
    fun separableLogInversionPreservesANegativeInitialValue() {
        val solution = solve(
            OdeRequest(
                "y' = y",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, -1.0)),
            ),
        )
        assertEquals(listOf("C" to "-1"), solution.constants)
        assertEquals(-exp(1.0), evaluate(solution, 1.0), 1e-12)
        assertTrue(solution.verification!!.verified)
    }

    @Test
    fun separableZeroInitialValueSelectsTheLostConstantSolution() {
        val solution = solve(
            OdeRequest(
                "y' = y",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, 0.0)),
            ),
        )
        assertEquals("y = 0", solution.particularSolution)
        assertEquals(0.0, evaluate(solution, 1.0), 1e-12)
        assertTrue(solution.verification!!.verified)
    }

    @Test
    fun logarithmicSeparationWithACoefficientUsesTheSameFactorInItsTree() {
        val solution = solve(
            OdeRequest(
                "y' = 0.5*y",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, 2.0)),
            ),
        )
        assertEquals(2.0 * exp(0.5), evaluate(solution, 1.0), 1e-12)
        assertTrue(abs(evaluate(solution, 1.0) - 2.0 * exp(0.5)) < 1e-12)
    }
}

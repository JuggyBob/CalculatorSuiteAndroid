package com.calcsuite.engine.calculus.ode

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.calculus.Evaluator
import com.calcsuite.engine.calculus.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch A slice 08 regression tests. Each test names the finding it pins:
 * 08-1 (numerical route on higher-order equations), 08-3 (zero coefficients
 * in the constant-coefficient particular solver), 08-4 (fractional exponents
 * in SeparableSolver.toPoly) and 08-5 (homogeneous first-order equations).
 */
class BatchA08Test {

    private fun solve(request: OdeRequest): OdeSolution {
        val result = OdeSolver.solve(request)
        assertTrue("expected a solution but got $result", result is OdeResult.Solved)
        return (result as OdeResult.Solved).solution
    }

    private fun condition(order: Int, at: Double, value: Double) =
        OdeCondition(order, at, value, "y($at) = $value")

    private fun parsed(text: String): ParsedOde {
        val result = OdeParser.parse(text)
        assertTrue("the equation should parse: $text", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    // ------------------------------------------------------------ 08-1

    @Test
    fun numericalModeRefusesASecondOrderEquation() {
        // 08-1 repro: this used to return a bogus Solved(NUMERICAL) with
        // y identically zero, silently ignoring y'(0) = 1.
        val result = OdeSolver.solve(
            OdeRequest(
                "y'' = 2*x*y",
                mode = SolveMode.NUMERICAL,
                conditions = listOf(condition(0, 0.0, 0.0), condition(1, 0.0, 1.0)),
                numerical = NumericalSettings(from = 0.0, to = 1.0, step = 0.1, method = NumericalMethod.RK4),
            ),
        )
        assertTrue("expected Invalid but got $result", result is OdeResult.Invalid)
        assertTrue(
            "the message should say the stepper is first-order only",
            (result as OdeResult.Invalid).message.contains("first-order"),
        )
    }

    @Test
    fun initialValueFallbackRefusesASecondOrderEquation() {
        // 08-1: the INITIAL_VALUE fallback reaches the same numerical route
        // when no closed form is produced, so it must refuse there too.
        val result = OdeSolver.solve(
            OdeRequest(
                "y'' = 2*x*y",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, 0.0), condition(1, 0.0, 1.0)),
                numerical = NumericalSettings(from = 0.0, to = 1.0, step = 0.1, method = NumericalMethod.RK4),
            ),
        )
        assertTrue("expected Invalid but got $result", result is OdeResult.Invalid)
        assertTrue(
            "the message should say the stepper is first-order only",
            (result as OdeResult.Invalid).message.contains("first-order"),
        )
    }

    @Test
    fun directNumericalSolverRefusesASecondOrderEquation() {
        // 08-1: the guard also lives in NumericalOdeSolver itself, so direct
        // callers cannot step y⁽ⁿ⁾ as if it were y′ either.
        val result = NumericalOdeSolver.solve(
            parsed("y'' = 2*x*y"), NumericalMethod.RK4, 0.0, 0.0, 1.0, 0.1,
        )
        assertNotNull("a failure should be recorded", result.failure)
        assertTrue(result.failure!!.contains("first-order"))
        assertTrue("no points may be published for a refused run", result.points.isEmpty())
    }

    // ------------------------------------------------------------ 08-3

    @Test
    fun zeroMiddleCoefficientStillDifferentiatesTheTrial() {
        // 08-3 repro: y'' + y = x has the particular solution y_p = x.
        // Skipping differentiation at the zero y' coefficient used to apply
        // the operator as (x + 1) and fail verification with Invalid.
        val solution = solve(OdeRequest("y'' + y = x"))
        assertEquals(OdeMethod.CONSTANT_COEFFICIENT, solution.method)
        assertTrue(
            "the particular solution should be x, but the steps were: ${solution.steps}",
            solution.steps.any { it.contains("y_p = x") },
        )
        val general = solution.generalSolution!!
        assertTrue("expected cos(x) in $general", general.contains("cos(x)"))
        assertTrue("expected sin(x) in $general", general.contains("sin(x)"))
        assertNotNull(solution.verification)
        assertTrue("the answer should verify", solution.verification!!.verified)
    }

    @Test
    fun zeroMiddleCoefficientWithQuadraticForcing() {
        // 08-3: y'' + y = x^2 has the particular solution y_p = x^2 - 2.
        val solution = solve(OdeRequest("y'' + y = x^2"))
        assertEquals(OdeMethod.CONSTANT_COEFFICIENT, solution.method)
        assertTrue(
            "a particular solution should have been produced, but the steps were: ${solution.steps}",
            solution.steps.any { it.contains("y_p = x^2") },
        )
        assertNotNull(solution.verification)
        assertTrue("the answer should verify", solution.verification!!.verified)
    }

    // ------------------------------------------------------------ 08-4

    @Test
    fun toPolyRejectsFractionalExponents() {
        // 08-4: x^0.5 used to truncate to the constant polynomial 1.
        assertNull(SeparableSolver.toPoly(Node.Pow(Node.Var("x"), Node.Num(0.5)), "x"))
        assertNull(SeparableSolver.toPoly(Node.Pow(Node.Var("x"), Node.Num(2.5)), "x"))
        assertNull(SeparableSolver.toPoly(Node.Pow(Node.Var("x"), Node.Num(-0.5)), "x"))
        val squared = SeparableSolver.toPoly(Node.Pow(Node.Var("x"), Node.Num(2.0)), "x")
        assertNotNull(squared)
        assertEquals(2, squared!!.degree)
    }

    @Test
    fun fractionalForcingDoesNotInventAParticularSolution() {
        // 08-4 repro: y' + y = x^0.5 used to claim the particular solution 1
        // (general solution 1 + C·e^(-x)), which does not satisfy the equation.
        val solution = solve(OdeRequest("y' + y = x^0.5"))
        assertEquals(OdeMethod.FIRST_ORDER_LINEAR, solution.method)
        assertNull("no polynomial particular exists here", solution.particularSolution)
        assertTrue(
            "the quadrature form should be reported, but the general solution was ${solution.generalSolution}",
            solution.generalSolution!!.contains("∫"),
        )
    }

    // ------------------------------------------------------------ 08-5

    @Test
    fun homogeneousDetectionAcceptsAnAbsentYTerm() {
        // 08-5 repro A: in dy/dx = ... there is no a0 term, which must be
        // read as a0 = 0, not as "homogeneous method not applicable".
        val classification = OdeClassifier.classify(parsed("dy/dx = y/x + 1"))
        assertTrue(classification.isHomogeneousFirstOrder)
    }

    @Test
    fun homogeneousDetectionRejectsABareSum() {
        // 08-5: x and y merely both occurring is not dependence on y/x alone.
        val classification = OdeClassifier.classify(parsed("y' + 0*y = x + y"))
        assertFalse(classification.isHomogeneousFirstOrder)
    }

    @Test
    fun dyDxEqualsYOverXPlusOneGivesTheLogarithmicSolution() {
        // 08-5 repro A: a = 1, b ≠ 0 gives y = x·(ln|x| + C).
        val solution = solve(OdeRequest("dy/dx = y/x + 1"))
        assertEquals(OdeMethod.HOMOGENEOUS, solution.method)
        assertEquals("y = x·(ln|x| + C)", solution.generalSolution)
    }

    @Test
    fun dyDxEqualsYOverXGivesLinesThroughTheOrigin() {
        // 08-5 repro A: a = 1, b = 0 gives y = C·x.
        val solution = solve(OdeRequest("dy/dx = y/x"))
        assertEquals(OdeMethod.HOMOGENEOUS, solution.method)
        assertEquals("y = C·x", solution.generalSolution)
    }

    @Test
    fun homogeneousInitialConditionIsApplied() {
        // 08-5 repro B: y' = 2·(y/x) with y(1) = 5 gives the particular 5x².
        val solution = solve(
            OdeRequest(
                "y' + 0*y = 2*(y/x)",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 1.0, 5.0)),
            ),
        )
        assertEquals(OdeMethod.HOMOGENEOUS, solution.method)
        assertEquals(listOf("C" to "5"), solution.constants)
        assertNotNull("the particular solution should be produced", solution.particularSolution)
        assertTrue(
            "the particular solution should contain the constant 5, but was ${solution.particularSolution}",
            solution.particularSolution!!.contains("5"),
        )
        val node = solution.solutionNode!!
        // 5x² at x = 2 is 20.
        assertEquals(20.0, Evaluator.eval(node, mapOf("x" to 2.0)).valueOrNull()!!, 1e-9)
        assertNotNull(solution.verification)
        assertTrue("the answer should verify", solution.verification!!.verified)
    }

    @Test
    fun homogeneousLogCaseAppliesItsInitialCondition() {
        // 08-5: dy/dx = y/x + 1 with y(1) = 2 gives C = 2 in x·(ln|x| + C).
        val solution = solve(
            OdeRequest(
                "dy/dx = y/x + 1",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 1.0, 2.0)),
            ),
        )
        assertEquals(OdeMethod.HOMOGENEOUS, solution.method)
        assertEquals(listOf("C" to "2"), solution.constants)
        assertTrue(
            "the particular solution should mention ln, but was ${solution.particularSolution}",
            solution.particularSolution!!.contains("ln"),
        )
    }

    @Test
    fun homogeneousConditionNoSolutionCanMeetIsInvalid() {
        // 08-5: every y = C·x has y(0) = 0, so y(0) = 5 has no such solution
        // and must be reported rather than silently dropped.
        val result = OdeSolver.solve(
            OdeRequest(
                "y' = y/x",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, 5.0)),
            ),
        )
        assertTrue("expected Invalid but got $result", result is OdeResult.Invalid)
    }
}
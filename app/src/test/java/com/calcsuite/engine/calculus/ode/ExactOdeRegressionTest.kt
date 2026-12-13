package com.calcsuite.engine.calculus.ode

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.calculus.Evaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regressions for the exact-equation path.
 *
 * The engine's standard form is a1·y′ + a0·y = F, so moving everything to one
 * side gives M = a0·y − F and N = a1. These checks pin the potential of that
 * form rather than the potential of a form with the y factor dropped.
 */
class ExactOdeRegressionTest {

    private fun condition(order: Int, at: Double, value: Double) =
        OdeCondition(order, at, value, "y($at) = $value")

    private fun solve(request: OdeRequest): OdeSolution {
        val result = OdeSolver.solve(request)
        assertTrue("expected a solution but got $result", result is OdeResult.Solved)
        return (result as OdeResult.Solved).solution
    }

    private fun evaluate(solution: OdeSolution, at: Double): Double {
        val node = solution.solutionNode
        assertNotNull("the exact solution should carry a verification tree", node)
        return (Evaluator.eval(node!!, mapOf("x" to at)) as CalcResult.Ok).value
    }

    @Test
    fun exactEquationBuildsThePotentialOfA0TimesYMinusF() {
        // x·y′ + 2y = y + x²  →  (x·y)′ = x²  →  x·y − x³/3 = C.
        // The old path integrated a0 = 2 and a1 = x separately and reported
        // 2x + x·y = C, which is not a potential of this equation.
        val parsed = OdeParser.parse("x*y' + 2y = y + x^2") as CalcResult.Ok
        assertTrue("the corrected test should call this exact", OdeClassifier.classify(parsed.value).isExact)

        val solution = solve(OdeRequest("x*y' + 2y = y + x^2"))
        assertEquals(OdeMethod.EXACT, solution.method)
        val general = solution.generalSolution!!
        assertTrue("expected the potential x·y − x³/3, got $general", general.contains("C + x^3 ÷ 3"))
        assertFalse("the dropped-y potential must not reappear: $general", general.contains("2x +"))
        assertNotNull("the potential should be verified", solution.verification)
        assertTrue("the potential residual should vanish", solution.verification!!.verified)
        assertTrue(
            "the potential check should be reported: ${solution.verification!!.detail}",
            solution.verification!!.detail!!.contains("potential residual"),
        )
        assertTrue("the steps should name M", solution.steps.any { it.contains("M = a0·y − F") })
    }

    @Test
    fun exactInitialValueProblemIsSolvedAndVerified() {
        // x·y − x³/3 = C with y(1) = 2 gives C = 5/3, so y = (5/3 + x³/3)/x.
        val solution = solve(
            OdeRequest(
                "x*y' + 2y = y + x^2",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 1.0, 2.0)),
            ),
        )
        assertEquals(OdeMethod.EXACT, solution.method)
        assertEquals(listOf("C" to "1.6666666667"), solution.constants)
        assertEquals(13.0 / 6.0, evaluate(solution, 2.0), 1e-12)
        assertEquals(2.0, evaluate(solution, 1.0), 1e-12)
        assertNotNull("the answer must be checked", solution.verification)
        assertTrue("the substitution check should pass", solution.verification!!.verified)
        assertTrue(
            "the condition residual must be included: ${solution.verification!!.detail}",
            solution.verification!!.detail!!.contains("initial-condition residual"),
        )
    }

    @Test
    fun exactEquationWithNonConstantCoefficientsAndYInM() {
        // x²·y′ + 3x·y = x·y + x²  →  M = 2xy − x², N = x²,
        // ∂M/∂y = 2x = ∂N/∂x. The potential is x²y − x³/3 = C.
        val text = "x^2*y' + 3*x*y = x*y + x^2"
        val parsed = OdeParser.parse(text) as CalcResult.Ok
        val classification = OdeClassifier.classify(parsed.value)
        assertTrue("M really does depend on y here", classification.isExact)

        val solution = solve(OdeRequest(text))
        assertEquals(OdeMethod.EXACT, solution.method)
        assertTrue(
            "expected the x² potential, got ${solution.generalSolution}",
            solution.generalSolution!!.contains("(C + x^3 ÷ 3) ÷ x^2"),
        )
        assertTrue("the potential should verify", solution.verification!!.verified)

        val ivp = solve(
            OdeRequest(
                text,
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 1.0, 2.0)),
            ),
        )
        assertEquals(OdeMethod.EXACT, ivp.method)
        // y = x/3 + 5/(3x²); at x = 2 this is 13/12.
        assertEquals(13.0 / 12.0, evaluate(ivp, 2.0), 1e-12)
        assertTrue("the initial-value answer should verify", ivp.verification!!.verified)
    }

    @Test
    fun aNonExactEquationDoesNotEnterTheExactPath() {
        // x·y′ + 3y = y + x: M = 2y − x has ∂M/∂y = 2 while ∂N/∂x = 1.
        // The dropped-y form would have called this exact (∂(F−a0)/∂y = 1).
        val text = "x*y' + 3y = y + x"
        val parsed = OdeParser.parse(text) as CalcResult.Ok
        assertFalse("this equation is not exact", OdeClassifier.classify(parsed.value).isExact)

        // 08-7 standardisation moves the RHS y term into the coefficients,
        // so this now solves as first-order linear (still not via exact).
        val symbolic = OdeSolver.solve(OdeRequest(text))
        assertTrue(
            "standardised form should solve as FIRST_ORDER_LINEAR, but got $symbolic",
            symbolic is OdeResult.Solved && symbolic.solution.method == OdeMethod.FIRST_ORDER_LINEAR,
        )

        val ivp = solve(
            OdeRequest(
                text,
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 1.0, 2.0)),
                numerical = NumericalSettings(from = 1.0, to = 2.0, step = 0.1),
            ),
        )
        assertEquals("the initial value problem solves in the standardised linear form", OdeMethod.FIRST_ORDER_LINEAR, ivp.method)
    }
}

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
import kotlin.math.exp

/**
 * Batch F slice 08 regression tests (Medium wrong-math pass). Each test names
 * the bug-hunt finding it pins: 08-6 (vacuous exactness test), 08-7
 * (classifier gates / RHS linear terms), 08-8 (negative constant P),
 * 08-9 (separable particulars lost without an inversion), 08-10
 * (exponential particular leading coefficient), 08-11 (resonant polynomial
 * particulars), 08-12 (toPoly division by a constant). Findings 08-13 (PDE)
 * live in PdeEngineTest and 08-14 in BatchF08MultivariableTest.
 */
class BatchF08Test {

    private fun solve(request: OdeRequest): OdeSolution {
        val result = OdeSolver.solve(request)
        assertTrue("expected a solution but got " + result, result is OdeResult.Solved)
        return (result as OdeResult.Solved).solution
    }

    private fun condition(order: Int, at: Double, value: Double) =
        OdeCondition(order, at, value, "y(" + at + ") = " + value)

    private fun parsed(text: String): ParsedOde {
        val result = OdeParser.parse(text)
        assertTrue("the equation should parse: " + text, result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    private fun evaluate(node: Node, at: Double): Double =
        Evaluator.eval(node, mapOf("x" to at)).valueOrNull()!!

    // ------------------------------------------------------------ 08-6

    @Test
    fun exactnessIsNotVacuousWhenThePartialsMentionY() {
        // 08-6 repro: M = -x-y^2 gives dM/dy = -2y, dN/dx = 0. The old
        // sampler bound only a literal x, -2y never evaluated, and the
        // test fell through to true.
        val classification = OdeClassifier.classify(parsed("y' = x + y^2"))
        assertFalse("y' = x + y^2 is not exact", classification.isExact)
    }

    @Test
    fun exactnessIsNotVacuousForANonXIndependentVariable() {
        // 08-6: the same vacuity hit equations in t, whose partials cannot
        // be sampled with a hardcoded x either.
        val result = OdeParser.parse("dy/dt = t + y^2", "t")
        assertTrue("the equation should parse: " + result, result is CalcResult.Ok)
        val classification = OdeClassifier.classify((result as CalcResult.Ok).value)
        assertFalse("dy/dt = t + y^2 is not exact", classification.isExact)
    }

    @Test
    fun aGenuinelyExactEquationIsStillDetected() {
        // 08-6 non-regression: x*y' + 2y = y + x^2 is exact (both mixed
        // partials are 1), and must stay exact after the sampler fix.
        val classification = OdeClassifier.classify(parsed("x*y' + 2y = y + x^2"))
        assertTrue("x*y' + 2y = y + x^2 is exact", classification.isExact)
    }

    @Test
    fun aNonExactEquationIsNotSuggestedAsExact() {
        // 08-6 impact: the vacuous exactness verdict sent this equation
        // down the exact path and suggested EXACT on failure.
        val result = OdeSolver.solve(OdeRequest("y' = x + y^2"))
        assertTrue("expected Unsupported but got " + result, result is OdeResult.Unsupported)
        val failure = (result as OdeResult.Unsupported).failure
        assertTrue(
            "EXACT must not be suggested for a non-exact equation",
            failure.suggestedMethod != OdeMethod.EXACT,
        )
    }

    // ------------------------------------------------------------ 08-7

    @Test
    fun linearTermsOnTheRightAreMovedIntoTheCoefficients() {
        // 08-7 repro A at parse level: y' = x + y is y' - y = x.
        val ode = parsed("y' = x + y")
        assertEquals(-1.0, OdeParser.numericValue(ode.coefficient(0))!!, 1e-12)
        assertFalse(
            "no linear y term may stay on the right",
            OdeParser.containsVariable(ode.rhs, "y"),
        )
        val classification = OdeClassifier.classify(ode)
        assertTrue("y' = x + y is first-order linear", classification.isFirstOrderLinear)
        assertTrue("its coefficients are constant", classification.hasConstantCoefficients)
    }

    @Test
    fun yPrimeEqualsXPlusYIsSolvedSymbolically() {
        // 08-7 repro A end to end: this used to be Unsupported with a
        // summary claiming the equation is not linear in y.
        val solution = solve(OdeRequest("y' = x + y"))
        assertEquals(OdeMethod.FIRST_ORDER_LINEAR, solution.method)
        assertTrue(
            "the steps should show P(x), but were: " + solution.steps,
            solution.steps.any { it.contains("P(x)") },
        )
        assertTrue(
            "the general solution should contain e^x growth, but was " + solution.generalSolution,
            solution.generalSolution!!.contains("e^"),
        )
    }

    @Test
    fun secondOrderWithYOnTheRightIsConstantCoefficient() {
        // 08-7 repro B: y'' = -y is the harmonic oscillator y'' + y = 0.
        val ode = parsed("y'' = -y")
        assertEquals(1.0, OdeParser.numericValue(ode.coefficient(0))!!, 1e-12)
        val classification = OdeClassifier.classify(ode)
        assertTrue("y'' = -y has constant coefficients", classification.hasConstantCoefficients)

        val solution = solve(OdeRequest("y'' = -y"))
        assertEquals(OdeMethod.CONSTANT_COEFFICIENT, solution.method)
        assertTrue(
            "the characteristic equation should be r^2 + 1, steps: " + solution.steps,
            solution.steps.any { it.contains("r^2 + 1") },
        )
        val general = solution.generalSolution!!
        assertTrue("expected cos(x) in " + general, general.contains("cos(x)"))
        assertTrue("expected sin(x) in " + general, general.contains("sin(x)"))
    }

    @Test
    fun aVariableCoefficientOfYIsNotConstantCoefficient() {
        // 08-7 repro C: the y coefficient is x, so this is not a
        // constant-coefficient equation (the old loop never looked at k=0).
        val classification = OdeClassifier.classify(parsed("y'' + x*y = 1"))
        assertFalse("y'' + x*y = 1 is not constant-coefficient", classification.hasConstantCoefficients)
    }

    @Test
    fun derivativeTermsOnTheRightMoveForSecondOrder() {
        // 08-7: y'' = -y' is y'' + y' = 0, with roots 0 and -1.
        val ode = parsed("y'' = -y'")
        assertEquals(1.0, OdeParser.numericValue(ode.coefficient(1))!!, 1e-12)
        assertTrue("the right-hand side should be zero", OdeParser.isZero(ode.rhs))
        val solution = solve(OdeRequest("y'' = -y'"))
        assertEquals(OdeMethod.CONSTANT_COEFFICIENT, solution.method)
        assertTrue(
            "expected e^(-x) in " + solution.generalSolution,
            solution.generalSolution!!.contains("e^(-x)"),
        )
    }

    // ------------------------------------------------------------ 08-8

    @Test
    fun negativeConstantPHasAPolynomialParticular() {
        // 08-8 repro at solver level: for y' - y = x the particular is
        // -(x+1), since (-(x+1))' - (-(x+1)) = -1 + x + 1 = x. (The hunt
        // report stated x-1, which does not satisfy y' - y = x.)
        val particular = LinearFirstOrderSolver.particularSolution(
            Node.Neg(Node.Num(1.0)), Node.Var("x"), "x",
        )
        assertNotNull("P = -1 should produce a particular", particular)
        assertEquals(-3.0, evaluate(particular!!, 2.0), 1e-12)
    }

    @Test
    fun yMinusYEqualsXInitialValueProblemDropsNothing() {
        // 08-8 repro end to end: y' - y = x, y(0) = 0 gives
        // y = e^x - x - 1. The old code returned the quadrature form,
        // claimed no elementary antiderivative, and dropped the condition.
        val solution = solve(
            OdeRequest(
                "y' - y = x",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, 0.0)),
            ),
        )
        assertEquals(OdeMethod.FIRST_ORDER_LINEAR, solution.method)
        assertEquals(listOf("C" to "1"), solution.constants)
        assertNotNull("the particular should be emitted", solution.particularSolution)
        assertEquals(exp(1.0) - 2.0, evaluate(solution.solutionNode!!, 1.0), 1e-9)
        assertNotNull(solution.verification)
        assertTrue("the answer should verify", solution.verification!!.verified)
    }

    // ------------------------------------------------------------ 08-9

    @Test
    fun separableIvpGainsAParticularWhenTheYIntegralIsY() {
        // 08-9 repro: y' = 2x, y(0) = 1 gives y = x^2 + 1. The y-integral
        // is y itself, which no registered inversion recognised, so the
        // particular was lost even though the steps showed C.
        val solution = solve(
            OdeRequest(
                "y' = 2*x",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, 1.0)),
            ),
        )
        assertEquals(OdeMethod.SEPARABLE, solution.method)
        assertEquals(listOf("C" to "1"), solution.constants)
        assertNotNull("the particular should be emitted", solution.particularSolution)
        assertTrue(
            "the particular should mention x^2, but was " + solution.particularSolution,
            solution.particularSolution!!.contains("x^2"),
        )
        assertEquals(5.0, evaluate(solution.solutionNode!!, 2.0), 1e-12)
        assertNotNull(solution.verification)
        assertTrue("the answer should verify", solution.verification!!.verified)
    }

    @Test
    fun separableIvpGainsAParticularForAPowerYIntegral() {
        // 08-9: y' = x*y^2, y(0) = 1 gives -1/y = x^2/2 - 1, i.e.
        // y = 1 / (1 - x^2/2), which is 2 at x = 1. The y-integral is
        // -1/y, a scaled power the old matcher could never match.
        val solution = solve(
            OdeRequest(
                "y' = x*y^2",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, 1.0)),
            ),
        )
        assertEquals(OdeMethod.SEPARABLE, solution.method)
        assertNotNull("the particular should be emitted", solution.particularSolution)
        assertEquals(2.0, evaluate(solution.solutionNode!!, 1.0), 1e-9)
        assertNotNull(solution.verification)
        assertTrue("the answer should verify", solution.verification!!.verified)
    }

    @Test
    fun powerInversionConvertsTheConstantWithTheScaleFactor() {
        // 08-9 unit level: G(y) = y^-1 / -1 = -1/y against F = x^2/2.
        // The solver passes additive = F(x0) - G(y0); for the condition
        // above that additive is 1, and the shown constant (so that
        // y = (F/c + shown)^-1 with c = -1) must also be 1, giving y(1) = 2.
        val gIntegral = Node.Div(
            Node.Pow(Node.Var("y"), Node.Num(-1.0)), Node.Num(-1.0),
        )
        val fIntegral = Node.Div(
            Node.Pow(Node.Var("x"), Node.Num(2.0)), Node.Num(2.0),
        )
        val inversion = SeparableSolver.invert(gIntegral, fIntegral, "x", "y")
        assertNotNull("the y^m/m shape should invert", inversion)
        assertEquals(1.0, inversion!!.constant(1.0), 1e-12)
        assertEquals(2.0, evaluate(inversion!!.node!!(1.0), 1.0), 1e-12)
    }

    @Test
    fun negatedCosInversionDoesNotEmbedCosOfY() {
        // 08-9: the old template was y = arccos(-cos(y) + C), inserting
        // the dependent variable where the x-side integral belongs.
        val gIntegral = Node.Neg(Node.Fun("cos", listOf(Node.Var("y"))))
        val inversion = SeparableSolver.invert(gIntegral, Node.Var("x"), "x", "y")
        assertNotNull("the -cos(y) shape should invert", inversion)
        val inv = inversion!!
        assertFalse(
            "the template must not mention cos(y): " + inv.template,
            inv.template.contains("cos(y"),
        )
        assertTrue(
            "the template should use the x-side integral: " + inv.template,
            inv.template.contains("arccos(-(x)"),
        )
        // Implicit form -cos(y) = F - additive, so the shown constant
        // entering arccos(-F + C) is the additive constant unchanged.
        assertEquals(2.0, inv.constant(2.0), 1e-12)
    }

    // ------------------------------------------------------------ 08-10

    @Test
    fun exponentialParticularDividesByTheLeadingCoefficient() {
        // 08-10 repro: 2y'' + 2y = e^x has particular (1/4)e^x. The old
        // code used the normalised characteristic r^2+1 and produced
        // (1/2)e^x, which verification then rejected as Invalid.
        val solution = solve(OdeRequest("2*y'' + 2*y = exp(x)"))
        assertEquals(OdeMethod.CONSTANT_COEFFICIENT, solution.method)
        assertTrue(
            "the particular amplitude should be 0.25, steps: " + solution.steps,
            solution.steps.any { it.contains("y_p = 0.25") },
        )
        assertNotNull(solution.verification)
        assertTrue("the answer should verify", solution.verification!!.verified)
    }

    @Test
    fun resonantExponentialParticularDividesByTheLeadingCoefficient() {
        // 08-10 resonant case: 2y'' - 2y' = e^x has particular
        // (1/2)*x*e^x, because the unnormalised p'(1) is 2, not 1.
        val solution = solve(OdeRequest("2*y'' - 2*y' = exp(x)"))
        assertEquals(OdeMethod.CONSTANT_COEFFICIENT, solution.method)
        assertTrue(
            "the resonant amplitude should be 0.5, steps: " + solution.steps,
            solution.steps.any { it.contains("0.5") && it.contains("e^(x)") },
        )
        assertNotNull(solution.verification)
        assertTrue("the answer should verify", solution.verification!!.verified)
    }

    // ------------------------------------------------------------ 08-11

    @Test
    fun resonantPolynomialParticularForYDoublePrimeEqualsOne() {
        // 08-11 repro: y'' = 1 has particular x^2/2. The old square
        // system included the identically-zero columns for 1 and x and
        // was singular by construction.
        val solution = solve(OdeRequest("y'' = 1"))
        assertEquals(OdeMethod.CONSTANT_COEFFICIENT, solution.method)
        assertTrue(
            "the particular should be 1/2*x^2, steps: " + solution.steps,
            solution.steps.any { it.contains("y_p = 1/2") },
        )
        assertNotNull(solution.verification)
        assertTrue("the answer should verify", solution.verification!!.verified)
    }

    @Test
    fun resonantPolynomialParticularWithALowerDerivativeTerm() {
        // 08-11: y'' + y' = x has particular -x + x^2/2 (0 is a
        // characteristic root of multiplicity 1, so the trial is raised
        // by one and the x coefficient is part of the solution).
        val solution = solve(OdeRequest("y'' + y' = x"))
        assertEquals(OdeMethod.CONSTANT_COEFFICIENT, solution.method)
        assertTrue(
            "the particular should be 1/2*x^2, steps: " + solution.steps,
            solution.steps.any { it.contains("y_p = 1/2") },
        )
        assertNotNull(solution.verification)
        assertTrue("the answer should verify", solution.verification!!.verified)
    }

    @Test
    fun resonantPolynomialIvpAppliesBothConditions() {
        // 08-11 with conditions: y'' = 1, y(0) = 1, y'(0) = 0 gives
        // y = x^2/2 + 1, which is 3 at x = 2.
        val solution = solve(
            OdeRequest(
                "y'' = 1",
                mode = SolveMode.INITIAL_VALUE,
                conditions = listOf(condition(0, 0.0, 1.0), condition(1, 0.0, 0.0)),
            ),
        )
        assertEquals(2, solution.constants.size)
        assertEquals(3.0, evaluate(solution.solutionNode!!, 2.0), 1e-12)
        assertNotNull(solution.verification)
        assertTrue("the answer should verify", solution.verification!!.verified)
    }

    // ------------------------------------------------------------ 08-12

    @Test
    fun toPolyDividesByAConstant() {
        // 08-12: a numeric denominator is stored as the power-0 term, so
        // x/2 and (x^2+1)/2 are polynomials; division by zero is not.
        val half = SeparableSolver.toPoly(Node.Div(Node.Var("x"), Node.Num(2.0)), "x")
        assertNotNull("x/2 should be a polynomial", half)
        assertEquals(1, half!!.degree)
        assertEquals(0.5, half.coeffs[1].toDouble(), 1e-12)
        assertEquals(0.0, half.coeffs[0].toDouble(), 1e-12)

        val shifted = SeparableSolver.toPoly(
            Node.Div(Node.Add(Node.Pow(Node.Var("x"), Node.Num(2.0)), Node.Num(1.0)), Node.Num(2.0)),
            "x",
        )
        assertNotNull("(x^2+1)/2 should be a polynomial", shifted)
        assertEquals(2, shifted!!.degree)
        assertEquals(0.5, shifted.coeffs[2].toDouble(), 1e-12)
        assertEquals(0.5, shifted.coeffs[0].toDouble(), 1e-12)

        assertNull(
            "division by zero must stay refused",
            SeparableSolver.toPoly(Node.Div(Node.Var("x"), Node.Num(0.0)), "x"),
        )
    }

    @Test
    fun fractionalForcingGainsAFirstOrderLinearParticular() {
        // 08-12 end to end: y' + y = x/2 has particular x/2 - 1/2. The
        // old code fell back to a quadrature form claiming no elementary
        // antiderivative exists.
        val solution = solve(OdeRequest("y' + y = x/2"))
        assertEquals(OdeMethod.FIRST_ORDER_LINEAR, solution.method)
        assertTrue(
            "a particular should be produced, steps: " + solution.steps,
            solution.steps.any { it.contains("y_p") },
        )
        assertTrue(
            "the general solution should contain 0.5, but was " + solution.generalSolution,
            solution.generalSolution!!.contains("0.5"),
        )
    }

    @Test
    fun fractionalForcingGainsAConstantCoefficientParticular() {
        // 08-12 end to end: y'' + y = x/2 has particular x/2.
        val solution = solve(OdeRequest("y'' + y = x/2"))
        assertEquals(OdeMethod.CONSTANT_COEFFICIENT, solution.method)
        assertTrue(
            "the particular should be 1/2*x, steps: " + solution.steps,
            solution.steps.any { it.contains("y_p = 1/2") },
        )
        assertNotNull(solution.verification)
        assertTrue("the answer should verify", solution.verification!!.verified)
    }
}

package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.advanced.ComplexEvaluator
import com.calcsuite.engine.advanced.ComplexNum
import com.calcsuite.engine.calculus.multivariable.MultivariableEngine
import com.calcsuite.engine.calculus.ode.OdeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression coverage for the shared function aliases on the calculus stack.
 *
 * The aliases are folded into existing tree nodes, so they must agree with the
 * canonical forms for every operation that consumes a [Node]: evaluation,
 * differentiation, integration, limits, series and the complex evaluator.
 */
class CalculusAliasRegressionTest {

    private fun <T> ok(result: CalcResult<T>): T {
        assertTrue("Expected success but was $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    private fun value(expr: String, env: Map<String, Double> = emptyMap()): Double =
        ok(Evaluator.eval(ok(CalculusParser.parse(expr)), env))

    private fun derivativeAt(expr: String, at: Double): Double {
        val text = ok(DifferentiationEngine.derivative(expr, "x")).derivative
        return ok(Evaluator.eval(ok(CalculusParser.parse(text)), mapOf("x" to at)))
    }

    private fun complex(expr: String, env: Map<String, ComplexNum> = emptyMap()): ComplexNum =
        ComplexEvaluator.eval(ok(CalculusParser.parse(expr)), env)
            ?: throw AssertionError("No complex value for $expr")

    // ---------------------------------------------------------------- parsing

    @Test
    fun aliasCallsAreNormalisedIntoExistingNodes() {
        val x = Node.Var("x")
        assertEquals(Node.Pow(x, Node.Num(2.0)), ok(CalculusParser.parse("sqr(x)")))
        assertEquals(Node.Pow(x, Node.Num(2.0)), ok(CalculusParser.parse("square(x)")))
        assertEquals(Node.Pow(x, Node.Num(3.0)), ok(CalculusParser.parse("cube(x)")))
        assertEquals(Node.Pow(x, Node.Num(3.0)), ok(CalculusParser.parse("pow(x, 3)")))
        // nroot keeps the canonical root node and its value-first order.
        assertEquals(
            Node.Fun("root", listOf(x, Node.Num(3.0))),
            ok(CalculusParser.parse("nroot(x, 3)")),
        )
    }

    @Test
    fun aliasesEvaluateLikeTheirCanonicalForms() {
        assertEquals(9.0, value("sqr(3)"), 1e-12)
        assertEquals(9.0, value("square(3)"), 1e-12)
        assertEquals(8.0, value("cube(2)"), 1e-12)
        assertEquals(1024.0, value("pow(2, 10)"), 1e-12)
        assertEquals(3.0, value("root(27, 3)"), 1e-12)
        assertEquals(3.0, value("nroot(27, 3)"), 1e-12)
        assertEquals(-2.0, value("nroot(-8, 3)"), 1e-12)
        assertEquals(3.0, value("cbrt(27)"), 1e-12)
        // p is the shared spelling of pi; unicode constants still work.
        assertEquals(Math.PI, value("p"), 1e-12)
        assertEquals(Math.PI, value("π"), 1e-12)
    }

    @Test
    fun powerAliasesRejectTheWrongArity() {
        assertTrue(CalculusParser.parse("sqr(1, 2)") is CalcResult.Err)
        assertTrue(CalculusParser.parse("cube()") is CalcResult.Err)
        assertTrue(CalculusParser.parse("pow(2)") is CalcResult.Err)
    }

    // ------------------------------------------------------------- derivative

    @Test
    fun derivativesOfAliasesMatchTheAnalyticValues() {
        assertEquals(6.0, derivativeAt("sqr(x)", 3.0), 1e-9)
        assertEquals(6.0, derivativeAt("square(x)", 3.0), 1e-9)
        assertEquals(12.0, derivativeAt("cube(x)", 2.0), 1e-9)
        assertEquals(12.0, derivativeAt("pow(x, 3)", 2.0), 1e-9)
        assertEquals(1.0 / 12.0, derivativeAt("cbrt(x)", 8.0), 1e-9)
        assertEquals(1.0 / 12.0, derivativeAt("root(x, 3)", 8.0), 1e-9)
        assertEquals(1.0 / 12.0, derivativeAt("nroot(x, 3)", 8.0), 1e-9)
    }

    // -------------------------------------------------------------- integral

    @Test
    fun indefiniteIntegralsOfPowerAliasesAreExact() {
        assertEquals("x^3 ÷ 3 + C", ok(IntegrationEngine.indefinite("sqr(x)", "x")).value)
        assertEquals("x^4 ÷ 4 + C", ok(IntegrationEngine.indefinite("cube(x)", "x")).value)
        assertEquals("x^3 ÷ 3 + C", ok(IntegrationEngine.indefinite("pow(x, 2)", "x")).value)
    }

    @Test
    fun definiteIntegralsOfRootAliasesMatchTheCanonicalForms() {
        assertEquals(9.0, ok(IntegrationEngine.definite("sqr(x)", "x", "0", "3")).value.toDouble(), 1e-6)
        assertEquals(9.0, ok(IntegrationEngine.definite("x^2", "x", "0", "3")).value.toDouble(), 1e-6)
        assertEquals(12.0, ok(IntegrationEngine.definite("cbrt(x)", "x", "0", "8")).value.toDouble(), 1e-5)
        assertEquals(12.0, ok(IntegrationEngine.definite("root(x, 3)", "x", "0", "8")).value.toDouble(), 1e-5)
        assertEquals(12.0, ok(IntegrationEngine.definite("nroot(x, 3)", "x", "0", "8")).value.toDouble(), 1e-5)
    }

    @Test
    fun rootAliasesHaveExactAntiderivativesForNumericDegrees() {
        // 06-13: odd-root antiderivatives stay in root form (defined for
        // negative x too) instead of the old x^1.333... power form.
        val cases = listOf("cbrt(x)" to "cbrt(x)", "root(x, 3)" to "root(x, 3)", "nroot(x, 3)" to "root(x, 3)")
        for ((expr, needle) in cases) {
            val result = ok(IntegrationEngine.indefinite(expr, "x"))
            assertTrue("$expr must be exact: ${result.value}", result.exact)
            assertTrue("$expr antiderivative: ${result.value}", result.value.contains(needle))
            assertTrue(result.value.endsWith("+ C"))
        }
    }

    // ---------------------------------------------------------- limits/series

    @Test
    fun limitsOfAliasesUseDirectSubstitution() {
        assertEquals("4", ok(CalculusEngine.limit("sqr(x)", "x", "2", true, true)).value)
        assertEquals("8", ok(CalculusEngine.limit("cube(x)", "x", "2", true, true)).value)
        assertEquals("9", ok(CalculusEngine.limit("pow(x, 2)", "x", "3", true, true)).value)
        assertEquals("2", ok(CalculusEngine.limit("cbrt(x)", "x", "8", true, true)).value)
        assertEquals("3", ok(CalculusEngine.limit("root(x, 3)", "x", "27", true, true)).value)
        assertEquals("3", ok(CalculusEngine.limit("nroot(x, 3)", "x", "27", true, true)).value)
    }

    @Test
    fun seriesOfAliasesKeepTheirPowerAndRootBehaviour() {
        assertEquals(30.0, ok(CalculusEngine.summation("sqr(k)", "k", "1", "4")).verdict.toDouble(), 1e-9)
        assertEquals(100.0, ok(CalculusEngine.summation("cube(k)", "k", "1", "4")).verdict.toDouble(), 1e-9)
        assertTrue(ok(CalculusEngine.series("sqr(k)", "k", 1L, 4L)).verdict.contains("Diverges"))
        assertTrue(ok(CalculusEngine.series("pow(k, -2)", "k", 1L, 4L)).verdict.contains("Converges"))
        assertTrue(ok(CalculusEngine.series("cbrt(k)", "k", 1L, 4L)).verdict.contains("Partial sum"))
        assertTrue(ok(CalculusEngine.series("root(k, 2)", "k", 1L, 4L)).verdict.contains("Partial sum"))
        assertTrue(ok(CalculusEngine.series("nroot(k, 2)", "k", 1L, 4L)).verdict.contains("Partial sum"))
    }

    // ---------------------------------------------------------------- complex

    @Test
    fun complexEvaluatorUnderstandsAliasesAndUnicodeConstants() {
        assertEquals(9.0, complex("sqr(z)", mapOf("z" to ComplexNum(3.0))).re, 1e-12)
        assertEquals(4.0, complex("square(z)", mapOf("z" to ComplexNum(2.0))).re, 1e-12)
        assertEquals(8.0, complex("cube(z)", mapOf("z" to ComplexNum(2.0))).re, 1e-12)
        assertEquals(-1.0, complex("pow(z, 2)", mapOf("z" to ComplexNum(0.0, 1.0))).re, 1e-12)
        assertEquals(2.0, complex("nroot(z, 3)", mapOf("z" to ComplexNum(8.0))).re, 1e-9)
        assertEquals(2.0, complex("root(z, 3)", mapOf("z" to ComplexNum(-8.0))).modulus, 1e-9)
        assertEquals(Math.PI, complex("p").re, 1e-12)
        assertEquals(Math.PI, complex("π").re, 1e-12)
        assertEquals(2 * Math.PI, complex("τ").re, 1e-12)
        assertEquals((1 + Math.sqrt(5.0)) / 2, complex("φ").re, 1e-12)
        assertEquals(Math.E, complex("e").re, 1e-12)
    }

    // ------------------------------------------------- code-built trees/tools

    @Test
    fun directlyBuiltAliasTreesAreNormalisedToo() {
        val sqrTree = Node.Fun("sqr", listOf(Node.Num(3.0)))
        assertEquals(9.0, ok(Evaluator.eval(sqrTree, emptyMap())), 1e-12)
        assertEquals(9.0, ComplexEvaluator.eval(sqrTree, emptyMap())!!.re, 1e-12)
        val cubeDerivative = ok(
            DifferentiationEngine.differentiate(Node.Fun("cube", listOf(Node.Var("x"))), "x"),
        )
        assertEquals(12.0, ok(Evaluator.eval(cubeDerivative, mapOf("x" to 2.0))), 1e-9)
        val nrootTree = Node.Fun("nroot", listOf(Node.Num(27.0), Node.Num(3.0)))
        assertEquals(3.0, ok(Evaluator.eval(nrootTree, emptyMap())), 1e-12)
    }

    @Test
    fun aliasesParseInOdeAndMultivariableTools() {
        assertTrue(OdeParser.parse("dy/dx = sqr(x)") is CalcResult.Ok)
        val function = ok(MultivariableEngine.parse("sqr(x) + cube(y)", listOf("x", "y")))
        assertEquals(
            17.0,
            ok(Evaluator.eval(function, mapOf("x" to 3.0, "y" to 2.0))),
            1e-12,
        )
    }
}

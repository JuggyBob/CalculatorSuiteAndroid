package com.calcsuite.engine.calculus

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch L regressions for bug-hunt slices 06/07 (Low/Info sweep):
 * 06-16 / 07-F14 missing derivatives, 06-17 arity, 06-18 numerical
 * derivative step/kinks, 06-19 Simplifier domain erasure.
 * 07-F16 test-strengthening lives in CalculusEngineTest.
 * Each test name carries its finding id.
 */
class BatchLSlice0607Test {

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

    private fun simplified(expr: String): Node =
        Simplifier.simplify(okValue(CalculusParser.parse(expr)))

    // ------------------------------------------ 06-16 / 07-F14 derivatives

    @Test
    fun finding06_16ReciprocalTrigDerivatives() {
        val at = 0.5
        val sec = 1.0 / Math.cos(at)
        val csc = 1.0 / Math.sin(at)
        val cot = Math.cos(at) / Math.sin(at)
        assertEquals(sec * Math.tan(at), derivativeValueAt("sec(x)", at), 1e-9)
        assertEquals(-csc * cot, derivativeValueAt("csc(x)", at), 1e-9)
        assertEquals(-(1.0 + cot * cot), derivativeValueAt("cot(x)", at), 1e-9)
        // chain rule through a non-trivial argument
        val inner = 2.0 * at
        val expectedChain = 2.0 * (1.0 / Math.cos(inner)) * Math.tan(inner)
        assertEquals(expectedChain, derivativeValueAt("sec(2*x)", at), 1e-9)
    }

    @Test
    fun finding06_16InverseHyperbolicDerivatives() {
        assertEquals(1.0 / Math.sqrt(0.25 + 1.0), derivativeValueAt("asinh(x)", 0.5), 1e-9)
        assertEquals(1.0 / Math.sqrt(2.25 - 1.0), derivativeValueAt("acosh(x)", 1.5), 1e-9)
        assertEquals(1.0 / (1.0 - 0.25), derivativeValueAt("atanh(x)", 0.5), 1e-9)
    }

    @Test
    fun finding07_F14TaylorOfSecAndCscNowWorks() {
        val secTaylor = okValue(CalculusEngine.taylor("sec(x)", "x", "0", "2"))
        assertTrue("expected sec/2 coefficient 0.5 in " + secTaylor.steps,
            secTaylor.steps.any { it.contains("(f^2 / 2!) = 0.5") })
        val cscAt1 = -1.0 / (Math.sin(1.0) * Math.sin(1.0)) * Math.cos(1.0)
        val cscTaylor = okValue(CalculusEngine.taylor("csc(x)", "x", "1", "1"))
        assertTrue("expected csc coefficient in " + cscTaylor.steps,
            cscTaylor.steps.any { it.contains("(f^1 / 1!) = " + NodePrinter.format(cscAt1)) })
    }

    // ------------------------------------------------------- 06-17 arity

    @Test
    fun finding06_17ExtraArgumentsAreRejectedAtParse() {
        assertTrue(CalculusParser.parse("sin(0, 999)") is CalcResult.Err)
        assertTrue(CalculusParser.parse("sin(x, 999)") is CalcResult.Err)
        assertTrue(CalculusParser.parse("sqrt(4, 999)") is CalcResult.Err)
        assertTrue(CalculusParser.parse("log(x, 2, 3)") is CalcResult.Err)
        assertTrue(CalculusParser.parse("root(x)") is CalcResult.Err)
        assertTrue(CalculusParser.parse("atan2(x)") is CalcResult.Err)
        assertTrue(CalculusParser.parse("min()") is CalcResult.Err)
        assertTrue(DifferentiationEngine.derivative("sin(x, 999)", "x") is CalcResult.Err)
    }

    @Test
    fun finding06_17MissingArgumentMessageNamesExpectedCount() {
        val parsed = CalculusParser.parse("sin()")
        val message = errOf(parsed).error.message
        assertTrue("message was: " + message, message.contains("needs 1 argument"))
        assertFalse(message, message.contains("needs 0"))
        // A bare name builds a zero-argument call; evaluation must say 1 too.
        val bare = Evaluator.eval(okValue(CalculusParser.parse("sin")), emptyMap())
        assertTrue(errOf(bare).error.message.contains("needs 1 argument"))
    }

    @Test
    fun finding06_17CodeBuiltTreesAreCheckedDefensively() {
        val extra = Evaluator.eval(
            Node.Fun("sin", listOf(Node.Num(0.0), Node.Num(999.0))), emptyMap())
        assertTrue(errOf(extra).error.message.contains("needs 1 argument"))
        val noArgs = Evaluator.eval(Node.Fun("sqrt", emptyList()), emptyMap())
        assertTrue(errOf(noArgs).error.message.contains("needs 1 argument"))
        val oneArgRoot = Evaluator.eval(Node.Fun("root", listOf(Node.Var("x"))), mapOf("x" to 4.0))
        assertTrue(errOf(oneArgRoot).error.message.contains("needs 2 argument"))
        val differentiated = DifferentiationEngine.differentiate(
            Node.Fun("sin", listOf(Node.Var("x"), Node.Num(999.0))), "x")
        assertEquals(ErrorKind.InvalidInput, errOf(differentiated).error.kind)
    }

    @Test
    fun finding06_17VariableArityFunctionsStillWork() {
        assertEquals(1.0, okValue(Evaluator.eval(
            okValue(CalculusParser.parse("min(3, 1, 2)")), emptyMap())), 1e-12)
        assertEquals(1.23, okValue(Evaluator.eval(
            okValue(CalculusParser.parse("round(1.2345, 2)")), emptyMap())), 1e-12)
        // two-argument log derivative (06-7, Batch A) is unaffected
        assertEquals(1.0 / (2.0 * Math.log(2.0)), derivativeValueAt("log(x, 2)", 2.0), 1e-9)
    }

    // ------------------------------------- 06-18 numerical derivative step

    @Test
    fun finding06_18NumericalDerivativeScalesWithPoint() {
        val node = okValue(CalculusParser.parse("x^2"))
        val atLarge = okValue(DifferentiationEngine.numericalDerivative(node, "x", 1e12))
        assertEquals(2e12, atLarge, 2e6)
        val atHuge = okValue(DifferentiationEngine.numericalDerivative(node, "x", 1e9))
        assertEquals(2e9, atHuge, 1e4)
    }

    @Test
    fun finding06_18NumericalDerivativeRefusesKink() {
        val node = okValue(CalculusParser.parse("abs(x)"))
        val result = DifferentiationEngine.numericalDerivative(node, "x", 0.0)
        assertEquals(ErrorKind.Domain, errOf(result).error.kind)
        assertTrue(errOf(result).error.message.contains("kink"))
        // smooth points and a removable point still return estimates
        val cubic = okValue(CalculusParser.parse("x^3"))
        assertEquals(12.0, okValue(DifferentiationEngine.numericalDerivative(cubic, "x", 2.0)), 1e-4)
        val removable = okValue(CalculusParser.parse("sin(x)/x"))
        assertEquals(0.0, okValue(DifferentiationEngine.numericalDerivative(removable, "x", 0.0)), 1e-6)
    }

    // ------------------------------------------ 06-19 Simplifier domains

    @Test
    fun finding06_19ZeroPowersAndQuotientsStayUndefined() {
        val negPow = simplified("0^-1")
        assertFalse(negPow is Node.Num)
        assertTrue(Evaluator.eval(negPow, emptyMap()) is CalcResult.Err)
        val zeroOverZero = simplified("0/0")
        assertFalse(zeroOverZero is Node.Num)
        assertTrue(Evaluator.eval(zeroOverZero, emptyMap()) is CalcResult.Err)
        val zeroPowVar = simplified("0^x")
        assertTrue(Evaluator.eval(zeroPowVar, mapOf("x" to -1.0)) is CalcResult.Err)
        assertEquals(0.0, okValue(Evaluator.eval(zeroPowVar, mapOf("x" to 2.0))), 1e-12)
    }

    @Test
    fun finding06_19ZeroTimesSingularFactorStaysUndefined() {
        val product = simplified("0*(1/x)")
        assertFalse(product is Node.Num)
        assertTrue(Evaluator.eval(product, mapOf("x" to 0.0)) is CalcResult.Err)
        assertEquals(0.0, okValue(Evaluator.eval(product, mapOf("x" to 2.0))), 1e-12)
        // derivative of 0/x is undefined at 0, zero elsewhere
        val derivative = okValue(DifferentiationEngine.derivative("0/x", "x")).derivative
        val node = okValue(CalculusParser.parse(derivative))
        assertTrue(Evaluator.eval(node, mapOf("x" to 0.0)) is CalcResult.Err)
        assertEquals(0.0, okValue(Evaluator.eval(node, mapOf("x" to 2.0))), 1e-12)
    }

    @Test
    fun finding06_19SafeZeroCollapsesArePreserved() {
        assertEquals(0.0, okValue(Evaluator.eval(simplified("0/2"), emptyMap())), 1e-12)
        assertTrue(simplified("0/2") is Node.Num)
        assertTrue(simplified("0^2") is Node.Num)
        assertTrue(simplified("0*x") is Node.Num)
        // the constant-derivative collapse Taylor relies on still happens
        assertEquals(0.0, derivativeValueAt("(5/2^1)/10", 0.0), 1e-12)
        val taylor = okValue(CalculusEngine.taylor("x^3 - 5/2^1/10", "x", "0", "3"))
        assertEquals("Taylor series (order 3)", taylor.verdict)
    }
}

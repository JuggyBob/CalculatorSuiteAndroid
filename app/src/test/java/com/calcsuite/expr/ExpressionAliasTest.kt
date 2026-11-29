package com.calcsuite.expr

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Parser/evaluator coverage for catalog aliases and the root contract. */
class ExpressionAliasTest {

    private fun value(expr: String, mode: AngleMode = AngleMode.RAD): BigDecimal {
        val result = ExpressionEngine.evaluate(expr, mode)
        assertTrue("Expected success for \"$expr\" but was $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value.value
    }

    /** Display-level comparison (15 significant digits). */
    private fun assertNumber(expected: String, expr: String) {
        val actual = value(expr).round(MathContext(15, RoundingMode.HALF_UP))
        assertEquals(
            "$expr → expected $expected, was $actual",
            0,
            actual.compareTo(BigDecimal(expected).round(MathContext(15, RoundingMode.HALF_UP))),
        )
    }

    private fun assertExact(expected: String, expr: String) =
        assertEquals("$expr → expected exactly $expected", 0, value(expr).compareTo(BigDecimal(expected)))

    private fun assertError(kind: ErrorKind, expr: String) {
        val result = ExpressionEngine.evaluate(expr, AngleMode.RAD)
        assertTrue("Expected failure for \"$expr\" but was $result", result is CalcResult.Err)
        assertEquals(expr, kind, (result as CalcResult.Err).error.kind)
    }

    @Test
    fun squareCubeAndPowerAliases() {
        assertExact("25", "sqr(5)")
        assertExact("25", "square(5)")
        assertExact("27", "cube(3)")
        assertExact("1024", "pow(2, 10)")
        assertExact("0.25", "pow(2, -2)")
        assertExact("9", "sqr(-3)")
        assertExact("-27", "cube(-3)")
        assertExact("8", "pow(2, 3)")
    }

    @Test
    fun powerAliasesShareTheCaretOperatorDomain() {
        assertError(ErrorKind.Domain, "pow(0, 0)")
        assertError(ErrorKind.Domain, "0^0")
        assertError(ErrorKind.Domain, "pow(-2, 0.5)")
        assertError(ErrorKind.Domain, "(-2)^0.5")
        assertError(ErrorKind.Syntax, "pow(2)")
        assertError(ErrorKind.Syntax, "sqr(2, 3)")
    }

    @Test
    fun rootAndNrootKeepValueFirstArgumentOrder() {
        assertExact("2", "root(4, 2)")
        assertNumber("3", "root(27, 3)")
        assertNumber("3", "nroot(27, 3)")
        assertNumber("2", "nroot(32, 5)")
        assertNumber("-2", "root(-8, 3)")
        assertNumber("-2", "nroot(-8, 3)")
        assertNumber("3", "cbrt(27)")
        assertNumber("3", "∛(27)")
        assertExact("4", "√(16)")
    }

    @Test
    fun rootArityAndDomainErrors() {
        assertError(ErrorKind.Syntax, "root(4)")
        assertError(ErrorKind.Syntax, "root(4, 2, 3)")
        assertError(ErrorKind.Syntax, "nroot(4)")
        assertError(ErrorKind.Syntax, "nroot(4, 2, 3)")
        assertError(ErrorKind.Domain, "root(16, 0)")
        assertError(ErrorKind.Domain, "nroot(16, 0)")
        assertError(ErrorKind.Domain, "root(-4, 2)")
        assertError(ErrorKind.Domain, "nroot(-4, 2)")
    }

    @Test
    fun log10IsARealTypedFunction() {
        assertNumber("2", "log10(100)")
        assertNumber("3", "log10(1000)")
        assertNumber("2", "log(100)")
        assertError(ErrorKind.Syntax, "log10(100, 2)")
        assertError(ErrorKind.Domain, "log10(-5)")
    }

    @Test
    fun factAndFactorialAreTheSameFunction() {
        assertExact("120", "fact(5)")
        assertExact("120", "factorial(5)")
        assertExact("120", "5!")
        assertExact("1", "factorial(0)")
        assertError(ErrorKind.Domain, "factorial(2.5)")
        assertError(ErrorKind.Domain, "fact(-1)")
    }

    @Test
    fun pIsAcceptedAsPi() {
        assertNumber("3.14159265358979", "p")
        assertNumber("6.28318530717959", "2p")
        assertNumber("3.14159265358979", "pi")
    }
}

package com.calcsuite.expr

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Regression tests for the robustness fixes in the expression engine:
 * bounded parse/eval depth, bounded exponents and integer magnitudes,
 * `round` digit validation and the cosecant table check.
 */
class ExpressionRobustnessTest {

    private fun result(expr: String, mode: AngleMode = AngleMode.DEG): CalcResult<EvalValue> =
        ExpressionEngine.evaluate(expr, mode)

    private fun errorKind(expr: String, mode: AngleMode = AngleMode.DEG): ErrorKind {
        val r = result(expr, mode)
        assertTrue("Expected \"$expr\" to fail, was $r", r is CalcResult.Err)
        return (r as CalcResult.Err).error.kind
    }

    private fun assertNumber(expected: String, expr: String, mode: AngleMode = AngleMode.DEG) {
        val r = result(expr, mode)
        assertTrue("Expected \"$expr\" to succeed, was $r", r is CalcResult.Ok)
        val actual = (r as CalcResult.Ok).value.value
        assertEquals(
            "$expr → expected $expected, was $actual",
            0,
            actual.round(MathContext(15, RoundingMode.HALF_UP))
                .compareTo(BigDecimal(expected).round(MathContext(15, RoundingMode.HALF_UP))),
        )
    }

    // ---- 1. recursion depth -------------------------------------------------

    @Test fun deeplyNestedParenthesesReturnAnError() {
        // 02-17: parser nesting failures are Overflow, matching the
        // evaluator's classification of the same resource limit.
        val expr = "(".repeat(5_000) + "1" + ")".repeat(5_000)
        assertEquals(ErrorKind.Overflow, errorKind(expr))
    }

    @Test fun longUnaryChainReturnsAnError() {
        assertEquals(ErrorKind.Overflow, errorKind("-".repeat(5_000) + "1"))
    }

    @Test fun deepButLegalExpressionReturnsOverflowInsteadOfCrashing() {
        // Addition is parsed in a loop, so the parser accepts this input; the
        // resulting tree is left-deep and must be rejected while evaluating.
        val expr = List(5_000) { "1" }.joinToString("+")
        assertEquals(ErrorKind.Overflow, errorKind(expr))
    }

    @Test fun stackOverflowErrorIsCaughtByTheEngine() {
        // Build a tree far deeper than any stack can hold and bypass the
        // normal depth guard to exercise the engine's safety net directly.
        var deep: Expr = Expr.Num(BigDecimal.ONE)
        repeat(500_000) { deep = Expr.Unary(UnOp.Pos, deep) }
        val r = ExpressionEngine.evaluate(deep, maxDepth = Int.MAX_VALUE)
        assertTrue(r is CalcResult.Err)
        assertEquals(ErrorKind.Overflow, (r as CalcResult.Err).error.kind)
    }

    // ---- 2. exponent / magnitude bounds -----------------------------------

    @Test fun scientificExponentsAreBounded() {
        assertEquals(ErrorKind.Syntax, errorKind("1e999999"))
        assertEquals(ErrorKind.Syntax, errorKind("1e-999999"))
        assertTrue(result("1e10000") is CalcResult.Ok)
    }

    @Test fun hugeFactorialIsRejectedBeforeAllocating() {
        val hugeInteger = "9".repeat(10_001)
        assertEquals(ErrorKind.Overflow, errorKind("fact($hugeInteger)"))
        assertTrue(result("fact(1e999999)") is CalcResult.Err)
        assertNumber("120", "5!")
    }

    @Test fun hugeIntegerArgumentsToGcdAreRejected() {
        val hugeInteger = "9".repeat(10_001)
        assertEquals(ErrorKind.Overflow, errorKind("gcd($hugeInteger, 2)"))
        assertTrue(result("gcd(1e999999, 2)") is CalcResult.Err)
        assertNumber("6", "gcd(18, 24)")
    }

    @Test fun hugeValuesPassedToRoundingAreErrors() {
        assertTrue(result("floor(1e999999)") is CalcResult.Err)
        assertTrue(result("round(1e999999, 2)") is CalcResult.Err)
        assertNumber("3", "floor(3.7)")
    }

    // ---- 3. combinations ----------------------------------------------------

    @Test fun combinationSelectionsAreBounded() {
        assertEquals(ErrorKind.Overflow, errorKind("ncr(1000000, 500000)"))
        assertEquals(ErrorKind.Overflow, errorKind("npr(1000000, 500000)"))
        assertNumber("10", "ncr(5, 2)")
    }

    @Test fun hugeCombinationArgumentsAreRejected() {
        assertTrue(result("ncr(1e999999, 2)") is CalcResult.Err)
    }

    // ---- 5. round digits ----------------------------------------------------

    @Test fun roundDigitsAreValidatedBeforeTruncation() {
        assertEquals(ErrorKind.Overflow, errorKind("round(1, 1000000000)"))
        assertEquals(ErrorKind.Overflow, errorKind("round(1, 1001)"))
        assertEquals(ErrorKind.Overflow, errorKind("round(1, -1001)"))
        assertEquals(ErrorKind.Domain, errorKind("round(1, 1.5)"))
        assertNumber("3.14", "round(3.14159, 2)")
        assertNumber("1000", "round(1234, -3)")
    }

    // ---- 6. cosecant --------------------------------------------------------

    @Test fun cosecantWorksAtNonZeroNiceAngles() {
        assertNumber("2", "csc(30)", AngleMode.DEG)
        assertNumber("1", "csc(90)", AngleMode.DEG)
        assertEquals(ErrorKind.Domain, errorKind("csc(180)", AngleMode.DEG))
        assertEquals(ErrorKind.Domain, errorKind("csc(0)", AngleMode.DEG))
    }

    // ---- 7. finding 02-1: secant / cotangent at undefined nice angles ------

    @Test fun finding02_1_secIsUndefinedAt90DegreeMultiples() {
        assertEquals(ErrorKind.Domain, errorKind("sec(90)", AngleMode.DEG))
        assertEquals(ErrorKind.Domain, errorKind("sec(270)", AngleMode.DEG))
        assertEquals(ErrorKind.Domain, errorKind("sec(450)", AngleMode.DEG))
        assertEquals(ErrorKind.Domain, errorKind("sec(-90)", AngleMode.DEG))
        assertEquals(ErrorKind.Domain, errorKind("sec(pi/2)", AngleMode.RAD))
        assertEquals(ErrorKind.Domain, errorKind("sec(100)", AngleMode.GRAD))
        // Defined nice angles still work.
        assertNumber("1", "sec(0)", AngleMode.DEG)
        assertNumber("2", "sec(60)", AngleMode.DEG)
        assertNumber("-1", "sec(180)", AngleMode.DEG)
    }

    @Test fun finding02_1_cotIsUndefinedAt180DegreeMultiples() {
        assertEquals(ErrorKind.Domain, errorKind("cot(0)", AngleMode.DEG))
        assertEquals(ErrorKind.Domain, errorKind("cot(180)", AngleMode.DEG))
        assertEquals(ErrorKind.Domain, errorKind("cot(360)", AngleMode.DEG))
        assertEquals(ErrorKind.Domain, errorKind("cot(pi)", AngleMode.RAD))
        assertEquals(ErrorKind.Domain, errorKind("cot(200)", AngleMode.GRAD))
        // Defined nice angles still work.
        assertNumber("1", "cot(45)", AngleMode.DEG)
        assertNumber("-1", "cot(135)", AngleMode.DEG)
    }

    // ---- Batch L, slice 02 findings 12-18 ----

    @Test fun finding02_18_expectUsesClosingParenNotTokenName() {
        val r = result("(2+3")
        assertTrue(r is CalcResult.Err)
        val message = (r as CalcResult.Err).error.message
        assertEquals("Expected \")\"", message)
    }

    @Test fun finding02_14_verifiedExactResultsAreFlaggedExact() {
        fun exactValue(expr: String, mode: AngleMode = AngleMode.DEG): EvalValue {
            val r = result(expr, mode)
            assertTrue("Expected success for " + expr + ", was " + r, r is CalcResult.Ok)
            return (r as CalcResult.Ok).value
        }
        // Verified by re-powering / perfect-square / rational table values.
        assertTrue(exactValue("log(100)").exact)
        assertEquals(0, exactValue("log(100)").value.compareTo(BigDecimal("2")))
        assertTrue(exactValue("log10(1000)").exact)
        assertTrue(exactValue("log2(1024)").exact)
        assertTrue(exactValue("log(8, 2)").exact)
        assertTrue(exactValue("exp(0)").exact)
        assertTrue(exactValue("hypot(3, 4)").exact)
        assertEquals(0, exactValue("hypot(3, 4)").value.compareTo(BigDecimal("5")))
        assertTrue(exactValue("ln(1)").exact)
        assertTrue(exactValue("csc(90)", AngleMode.DEG).exact)
        assertTrue(exactValue("sec(60)", AngleMode.DEG).exact)
        assertTrue(exactValue("cot(45)", AngleMode.DEG).exact)
        assertTrue(exactValue("cot(90)", AngleMode.DEG).exact)
        assertEquals(0, exactValue("cot(90)", AngleMode.DEG).value.compareTo(BigDecimal.ZERO))
        // Counterparts with no exact proof stay inexact.
        assertTrue(!exactValue("log(2)").exact)
        assertTrue(!exactValue("hypot(1, 1)").exact)
        assertTrue(!exactValue("exp(1)").exact)
        assertTrue(!exactValue("csc(45)", AngleMode.DEG).exact)
        assertTrue(!exactValue("ln(e)").exact)
    }

    @Test fun finding02_16_gluedLogNamesWinLongestPrefix() {
        // Longest known bare prefix wins: log10(100), not log(10100).
        assertNumber("2", "log10100")
        assertNumber("3", "log28")
        assertNumber("0.5", "sin30", AngleMode.DEG)
        assertNumber("2", "log10(100)")
        assertNumber("4.00432137378264", "log(10100)")
        // mod directly before a digit is the operator.
        assertNumber("1", "10mod3")
        assertNumber("1", "10 mod3")
    }

    @Test fun finding02_12_13_15_documentedPrecedenceConventionsPinned() {
        // 02-12: a bare argument is one unary/power expression; a following
        // implicit product or quotient applies to the call result.
        assertNumber("2.85664211604366", "sin 2pi", AngleMode.RAD)
        assertNumber("0", "sin 30^2", AngleMode.DEG)
        val sinPiOver2 = result("sin pi/2", AngleMode.RAD)
        assertTrue(sinPiOver2 is CalcResult.Ok)
        val sinPiOver2Value = (sinPiOver2 as CalcResult.Ok).value.value.toDouble()
        assertTrue("sin(pi/2) bare-arg value was $sinPiOver2Value", kotlin.math.abs(sinPiOver2Value) < 1e-15)
        // 02-13: implicit multiplication is left-to-right with division.
        assertNumber("1.5707963267949", "1/2pi", AngleMode.RAD)
        assertNumber("0.159154943091895", "1/(2pi)", AngleMode.RAD)
        // 02-15: mod is the truncated remainder (sign of the dividend).
        assertNumber("-2", "-5 mod 3")
        assertNumber("2", "5 mod -3")
        assertNumber("1.5", "5.5 mod 2")
    }
}

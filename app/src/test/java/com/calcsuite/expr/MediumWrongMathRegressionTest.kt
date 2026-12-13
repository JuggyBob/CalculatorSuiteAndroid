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
 * Batch F slice 02 regressions for the MEDIUM wrong-math findings in
 * bug-hunt 02 (02-3..02-9), plus the Low findings in functions already
 * being fixed (02-10 TrigTable.niceIndex, 02-11 evalCall domain checks).
 * Every method name carries its finding id. All of these failed before
 * the fix (wrong value, wrong error kind, or a spurious Overflow/Domain).
 */
class MediumWrongMathRegressionTest {

    private fun evalOk(expr: String, mode: AngleMode = AngleMode.RAD): EvalValue {
        val result = ExpressionEngine.evaluate(expr, mode)
        assertTrue("Expected success for \"$expr\" but was $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    private fun evalValue(expr: String, mode: AngleMode = AngleMode.RAD): BigDecimal =
        evalOk(expr, mode).value

    private fun evalError(expr: String, mode: AngleMode = AngleMode.RAD): ErrorKind {
        val result = ExpressionEngine.evaluate(expr, mode)
        assertTrue("Expected failure for \"$expr\" but was $result", result is CalcResult.Err)
        return (result as CalcResult.Err).error.kind
    }

    /** Compares to 15 significant digits (display-level precision). */
    private fun assertNumber(expected: String, expr: String, mode: AngleMode = AngleMode.RAD) {
        val actual = evalValue(expr, mode)
        val cmp = actual.round(MathContext(15, RoundingMode.HALF_UP))
            .compareTo(BigDecimal(expected).round(MathContext(15, RoundingMode.HALF_UP)))
        assertEquals("$expr -> expected $expected, was $actual", 0, cmp)
    }

    private fun assertExact(expected: String, expr: String, mode: AngleMode = AngleMode.RAD) {
        val actual = evalValue(expr, mode)
        assertEquals("$expr -> expected exactly $expected, was $actual", 0, actual.compareTo(BigDecimal(expected)))
    }

    // ---- 02-3: huge non-nice trig angles ------------------------------------

    @Test fun finding02_3_hugeNonNiceTrigAnglesAreReducedBeforeDoubleConversion() {
        // Was: double conversion first, off by a whole radian/degree.
        assertNumber("-0.10563514251095012", "sin(10000000000000001)", AngleMode.RAD)
        assertNumber("0.42261826174069944", "sin(10000000000012345)", AngleMode.DEG)
        assertNumber("-0.7604059656000308", "sin(10000000000012345)", AngleMode.GRAD)
    }

    // ---- 02-4: fractional root degree ----------------------------------------

    @Test fun finding02_4_rootFractionalDegreeIsDomainError() {
        // Was: degree silently rounded (1.5 -> 2 gave root(16,1.5) = 4).
        assertEquals(ErrorKind.Domain, evalError("root(16, 1.5)"))
        assertEquals(ErrorKind.Domain, evalError("root(16, 2.5)"))
        assertEquals(ErrorKind.Domain, evalError("root(-8, 2.5)"))
        assertEquals(ErrorKind.Domain, evalError("root(16, 0.4)"))
        // Integer-valued degrees, including 2.0, still work.
        assertExact("4", "root(16, 2)")
        assertExact("4", "root(16, 2.0)")
        assertExact("2", "root(32, 5)")
    }

    // ---- 02-5: mod precedence -------------------------------------------------

    @Test fun finding02_5_modBindsLikeMultiplication() {
        // Was additive: (10 + 6) mod 4 = 0 and 20 mod (6 * 2) = 8.
        assertExact("12", "10 + 6 mod 4")
        assertExact("4", "20 mod 6 * 2")
        assertExact("1", "10 mod 3")
    }

    // ---- 02-6: mod with a >34-digit quotient ----------------------------------

    @Test fun finding02_6_modWithLargeQuotientComputesRemainder() {
        // Was: Overflow ("Division impossible" from remainder with ctx).
        assertExact("91", "10^40 mod 97")
        assertExact("92", "(10^40 + 1) mod 97")
    }

    // ---- 02-7: power guard fall-through ---------------------------------------

    @Test fun finding02_7_powerGuardDoesNotMisclassifyIntegerPowers() {
        val minusOne = evalOk("(-1)^100001")
        assertEquals("(-1)^100001", 0, minusOne.value.compareTo(BigDecimal("-1")))
        assertTrue("(-1)^100001 must be exact", minusOne.exact)
        assertExact("1", "(-1)^100000")
        // Was: false Domain "negative number to a non-integer power".
        assertEquals(ErrorKind.Overflow, evalError("(-2)^100001"))
        // Was: 0 from double underflow.
        assertNumber("6.16638096184426E-2108", "2^-7000")
        // Was: Overflow from double (estimate charged 4 digits/unit for base 10).
        assertExact("1E7000", "10^7000")
        // Was: Overflow from double infinity.
        assertEquals(ErrorKind.DivisionByZero, evalError("0^-0.5"))
        assertExact("0", "0^0.5")
    }

    // ---- 02-8: silent 34-digit rounding with exact = true ---------------------

    @Test fun finding02_8_exactArithmeticDoesNotRoundSilently() {
        // Was: 0 with exact = true (10^40 + 1 rounded away under ctx).
        val cancelled = evalOk("(10^40+1)-10^40")
        assertEquals("(10^40+1)-10^40", 0, cancelled.value.compareTo(BigDecimal.ONE))
        assertTrue("(10^40+1)-10^40 must be exact", cancelled.exact)
        assertExact("1", "(2^200+1)-2^200")
        val negated = evalOk("-(10^40+1)")
        assertEquals("-(10^40+1)", 0, negated.value.compareTo(BigDecimal("-1" + "0".repeat(39) + "1")))
        assertTrue("-(10^40+1) must be exact", negated.exact)
        val product = evalOk("(10^40+1)*10^40")
        assertEquals(
            "(10^40+1)*10^40", 0,
            product.value.compareTo(BigDecimal("1" + "0".repeat(39) + "1" + "0".repeat(40))),
        )
        assertTrue("(10^40+1)*10^40 must be exact", product.exact)
    }

    // ---- 02-9: double-range functions ------------------------------------------

    @Test fun finding02_9_doubleRangeFunctionsUseScaledEvaluation() {
        // Was: Overflow (ln/log10 of Infinity) for 1e400.
        assertNumber("921.034037197618", "ln(1e400)")
        assertNumber("400", "log10(1e400)")
        // Was: Domain "not a number" (Infinity/Infinity).
        val ratio = evalValue("log(1e400, 1e401)")
        assertTrue(
            "log(1e400, 1e401) -> expected approx 0.997506234413965, was $ratio",
            ratio.subtract(BigDecimal("0.997506234413965")).abs() < BigDecimal("1E-12"),
        )
        // Was: Domain although the input is positive (underflow to 0.0).
        assertNumber("-921.034037197618", "ln(1e-400)")
        // Was: Overflow (sqrt of Infinity / 0).
        assertExact("1E200", "sqrt(1e400)")
        assertExact("1E-200", "sqrt(1e-400)")
        assertNumber("2.15443469003188E133", "cbrt(1e400)")
        // Was: Overflow (double exp) and 0 (double exp underflow).
        assertNumber("1.97007111401705E434", "exp(1000)")
        assertNumber("5.07595889754946E-435", "exp(-1000)")
        assertNumber("9.85035557008523E433", "sinh(1000)")
        // Was: Overflow (double hypot = Infinity).
        assertNumber("2.12132034355964E308", "hypot(1.5e308, 1.5e308)")
    }

    // ---- 02-10 (Low, same function as 02-3): niceIndex reduction ---------------

    @Test fun finding02_10_niceIndexReducesHugeAnglesBeforeRounding() {
        // 15 * (10^50 + 1) degrees: true step k = 10^50 + 1, k mod 24 = 17 (255°).
        // Was: k rounded to 40 significant digits first, giving k = 16 (240°)
        // with exact = true.
        val angle = BigDecimal(15)
            .multiply(BigDecimal.TEN.pow(50).add(BigDecimal.ONE))
            .toPlainString()
        val value = evalOk("sin($angle)", AngleMode.DEG)
        assertEquals(
            "sin($angle)", 0,
            value.value.compareTo(BigDecimal("-0.965925826289068286749743199729")),
        )
        // sin(255 deg) is irrational: the table value is returned exactly but
        // flagged inexact by the isRational convention (like sqrt(2)).
        assertTrue("sin(255 deg) is irrational, so exact must be false", !value.exact)
    }

    // ---- 02-11 (Low, same function as 02-9): BigDecimal domain checks ---------

    @Test fun finding02_11_domainChecksUseBigDecimalArguments() {
        // Was: accepted as asin(1) because the Double conversion rounds to 1.0.
        assertEquals(ErrorKind.Domain, evalError("asin(1.00000000000000001)"))
        assertEquals(ErrorKind.Domain, evalError("acosh(0.99999999999999999)"))
        // Was: approx 0 (toDouble underflows to -0.0, which passes >= 0).
        assertEquals(ErrorKind.Domain, evalError("sqrt(-1e-400)"))
        // Was: Domain "base must not equal 1" although the base is not 1 (Double ln(1+1e-17)=0).
        // Base is not exactly 1 in BigDecimal, and ln(base) no longer rounds
        // to 0: the true value is huge but finite (ln(100)/ln(1+1e-17)).
        val logHuge = evalValue("log(100, 1.00000000000000001)")
        assertTrue("log(100, 1+1e-17) should be huge but finite, was $logHuge",
            logHuge.compareTo(BigDecimal("1e17")) > 0)
        // Was: Domain (Double saturates to 1.0); true value is finite.
        assertNumber("19.9185468807294", "atanh(0.99999999999999999)")
        assertExact("90", "asin(1)", AngleMode.DEG)
    }
}

package com.calcsuite.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.math.BigInteger
import java.util.Locale

/**
 * Regression tests for the robustness of the shared numeric primitives:
 * non-throwing conversions, locale round-trips, Long-safe exponents and a
 * bounded root-isolation recursion.
 */
class CoreRobustnessTest {

    // ---- 4. Rat / Poly checked variants -----------------------------------

    @Test fun ofDecimalNeverThrowsOnBadOrOutOfRangeInput() {
        assertNull(Rat.ofDecimalOrNull("not a number"))
        assertNull(Rat.ofDecimalOrNull("1e20000"))
        assertNull(Rat.ofDecimalOrNull("1e-20000"))
        assertEquals(Rat.ZERO, Rat.ofDecimal("not a number"))
        assertEquals(Rat.of(3L, 2L), Rat.ofDecimal("1.5"))
        assertEquals(Rat.of(10_000_000_000L), Rat.ofDecimal("1e10"))
    }

    @Test fun rationalCheckedPrimitivesReturnNullInsteadOfThrowing() {
        assertNull(Rat.ofOrNull(BigInteger.ONE, BigInteger.ZERO))
        assertNull(Rat.ONE.divOrNull(Rat.ZERO))
        assertEquals(Rat.of(1L, 2L), Rat.ONE.divOrNull(Rat.TWO))
        assertEquals(Rat.of(-1L, 2L), Rat.ofOrNull(BigInteger.ONE, BigInteger.valueOf(-2)))
    }

    @Test fun polynomialCheckedDivisionReturnsNullInsteadOfThrowing() {
        assertNull(Poly.ONE.divmodOrNull(Poly.ZERO))
        val dividend = Poly.of(listOf(Rat.of(-1L), Rat.ZERO, Rat.ONE)) // x² − 1
        val divisor = Poly.of(listOf(Rat.of(-1L), Rat.ONE))            // x − 1
        val (quotient, remainder) = dividend.divmodOrNull(divisor)!!
        assertEquals("x + 1", quotient.toString())
        assertTrue(remainder.isZero())
    }

    // ---- 7. locale decimal marks ------------------------------------------

    @Test fun localeFormattedNumberParsesBack() {
        val locale = Locale.forLanguageTag("ar-EG")
        val formatted = Num.format(BigDecimal("1234567.891"), 12, Num.sepsFor(locale, true))
        assertEquals(0, BigDecimal("1234567.891").compareTo(Num.parseOrNull(formatted)!!))
        // Common non-Latin marks are accepted directly too.
        assertEquals(0, BigDecimal("1.5").compareTo(Num.parseOrNull("1٫5")!!))
        assertEquals(0, BigDecimal("1.5").compareTo(Num.parseOrNull("1٬5")!!))
    }

    @Test fun groupingRulesArePreservedWithLocaleMarks() {
        assertEquals(0, BigDecimal("1234567").compareTo(Num.parseOrNull("1٬234٬567")!!))
        assertEquals(0, BigDecimal("1234567").compareTo(Num.parseOrNull("1٫234٫567")!!))
        assertNull(Num.parseOrNull("12٬345٬67"))
        assertEquals(0, BigDecimal("1.5").compareTo(Num.parseOrNull("1.5")!!))
        assertEquals(0, BigDecimal("1.5").compareTo(Num.parseOrNull("1,5")!!))
    }

    // ---- 8. exponent arithmetic -------------------------------------------

    @Test fun extremeScalesDoNotOverflowExponentArithmetic() {
        val tiny = BigDecimal(BigInteger.ONE, Int.MIN_VALUE)
        assertTrue(Num.format(tiny).isNotEmpty())
        assertTrue(Num.formatForCopy(tiny).isNotEmpty())
        val huge = BigDecimal(BigInteger.ONE, Int.MAX_VALUE)
        assertTrue(Num.format(huge).isNotEmpty())
        assertTrue(Num.formatForCopy(huge).isNotEmpty())
    }

    // ---- 9. root isolation -------------------------------------------------

    @Test fun isolationIsBoundedOnExtremeIntervals() {
        // Cauchy's bound is about 1e100, so isolating the single real root of
        // x³ − 1e100 needs far more than 256 subdivision levels.
        val p = Poly.of(listOf(Rat.ofDecimal("-1e100"), Rat.ZERO, Rat.ZERO, Rat.ONE))
        val roots = PolynomialRoots.numericalRoots(p, tolerance = Double.MIN_VALUE)
        assertEquals(1, roots.size)
        assertTrue(roots[0] > 0 && roots[0].isFinite())
    }

    @Test fun hugeLeadingCoefficientDoesNotThrow() {
        // 2^64 used to truncate to zero in divisorsOf(), which made
        // rationalRootOf() call Rat.of(n, 0) and throw. The rational-root
        // search should skip the oversized candidate and fall through to the
        // quadratic solver instead.
        val p = Poly.of(listOf(Rat.of(-1L), Rat.ZERO, Rat.of(BigInteger.ONE.shiftLeft(64))))
        val roots = PolynomialRoots.realRoots(p)
        assertEquals(2, roots.size)
        assertEquals(-1.0 / (1L shl 32), roots[0].value, 1e-18)
        assertEquals(1.0 / (1L shl 32), roots[1].value, 1e-18)
    }

    @Test fun rationalRootSearchStillHandlesOrdinaryAndNegativeCoefficients() {
        // (1,000,000x − 1)(x − 2): both roots are found at the scan boundary.
        val boundary = Poly.of(listOf(Rat.of(2L), Rat.of(-2_000_001L), Rat.of(1_000_000L)))
        val boundaryRoots = PolynomialRoots.realRoots(boundary)
        assertEquals(2, boundaryRoots.size)
        assertEquals(1.0 / 1_000_000, boundaryRoots[0].value, 1e-18)
        assertEquals(2.0, boundaryRoots[1].value, 1e-18)

        // Negative leading coefficient: −3x − 3 has the root −1.
        val negative = Poly.of(listOf(Rat.of(-3L), Rat.of(-3L)))
        val negativeRoots = PolynomialRoots.realRoots(negative)
        assertEquals(1, negativeRoots.size)
        assertEquals(-1.0, negativeRoots[0].value, 1e-18)
    }

    // ---- slice 01 finding 3: Poly.toString signs ---------------------------

    @Test fun polyToStringWritesEachSignExactlyOnce() {
        fun poly(vararg coeffs: Long): Poly = Poly.of(coeffs.map { Rat.of(it) })
        // Leading negative coefficient keeps its minus.
        assertEquals("−2·x + 3", poly(3, -2).toString())
        // A -1 coefficient after the separator does not print a second minus.
        assertEquals("x^2 − x", poly(0, -1, 1).toString())
        assertEquals("−x^2 + 2·x − 1", poly(-1, 2, -1).toString())
        assertEquals("−x", poly(0, -1).toString())
        assertEquals("−5", poly(-5).toString())
        // Positive cases already covered elsewhere stay unchanged.
        assertEquals("x + 1", poly(1, 1).toString())
        assertEquals("2·x − 5", poly(-5, 2).toString())
        val halfLeading = Poly.of(listOf(Rat.ZERO, Rat.ZERO, Rat.of(-1L, 2L)))
        assertEquals("−1/2·x^2", halfLeading.toString())
    }

    // ---- slice 01 finding 4: repeated roots reported once ------------------

    @Test fun repeatedRationalRootsAreReportedOnce() {
        fun poly(vararg coeffs: Long): Poly = Poly.of(coeffs.map { Rat.of(it) })
        // (x - 2)^2
        val square = PolynomialRoots.realRoots(poly(4, -4, 1))
        assertEquals(1, square.size)
        assertEquals(listOf("2"), square.map { it.display })
        // (x - 2)^3 = x^3 - 6x^2 + 12x - 8
        val cube = PolynomialRoots.realRoots(poly(-8, 12, -6, 1))
        assertEquals(1, cube.size)
        assertEquals(listOf("2"), cube.map { it.display })
    }

    @Test fun repeatedQuadraticRootsAreReportedOnce() {
        fun poly(vararg coeffs: Long): Poly = Poly.of(coeffs.map { Rat.of(it) })
        // Zero discriminant through the perfect-square branch directly.
        val direct = PolynomialRoots.quadraticRoots(poly(4, -4, 1))
        assertEquals(1, direct.size)
        assertEquals("2", direct[0].display)
        // (1000001x - 1)^2: the divisor scan is skipped at this leading
        // coefficient, so the root arrives via the quadratic branch with
        // discriminant 0 and must still be reported once.
        val p = Poly.of(
            listOf(Rat.of(1L), Rat.of(-2_000_002L), Rat.of(BigInteger("1000002000001"))),
        )
        val roots = PolynomialRoots.realRoots(p)
        assertEquals(1, roots.size)
        assertEquals("1/1000001", roots[0].display)
        assertEquals(1.0 / 1_000_001, roots[0].value, 1e-18)
    }

    // ---- slice 01 finding 2: Cauchy bound at extreme magnitudes ------------

    @Test fun cauchyBoundOverflowDoesNotDiscardRootsOutsideUnitInterval() {
        // x^3 - 10^309: the constant overflows Double, but the root 10^103
        // must still be found (expected root computed independently).
        val p = Poly.of(
            listOf(Rat.of(BigInteger.TEN.pow(309).negate()), Rat.ZERO, Rat.ZERO, Rat.ONE),
        )
        val roots = PolynomialRoots.realRoots(p)
        assertEquals(1, roots.size)
        val expected = 1e103
        assertTrue(roots[0].value > 0 && roots[0].value.isFinite())
        assertTrue(
            "root ${roots[0].value} must be within 1e-9 relative of $expected",
            kotlin.math.abs(roots[0].value - expected) <= expected * 1e-9,
        )
    }

    @Test fun cauchyBoundUnderflowDoesNotDiscardRootsOutsideUnitInterval() {
        // 10^-400 x^3 - 1: the leading coefficient underflows Double to 0,
        // but the root 10^(400/3) must still be found.
        val p = Poly.of(
            listOf(Rat.of(-1L), Rat.ZERO, Rat.ZERO, Rat.of(BigInteger.ONE, BigInteger.TEN.pow(400))),
        )
        val roots = PolynomialRoots.realRoots(p)
        assertEquals(1, roots.size)
        val expected = Math.pow(10.0, 400.0 / 3.0)
        assertTrue(roots[0].value > 0 && roots[0].value.isFinite())
        assertTrue(
            "root ${roots[0].value} must be within 1e-9 relative of $expected",
            kotlin.math.abs(roots[0].value - expected) <= expected * 1e-9,
        )
    }

    // ---- Batch L, slice 01 findings 5, 7-13, 16-18 ----

    @Test fun formatNumberNeverPrintsMinusZeroOrHugePlainExpansions() {
        assertEquals("0", formatNumber(0.0))
        assertEquals("0", formatNumber(-0.0))
        assertEquals("1e-12", formatNumber(1e-12))
        assertEquals("-1e-12", formatNumber(-1e-12))
        assertEquals("NaN", formatNumber(Double.NaN))
        assertEquals("∞", formatNumber(Double.POSITIVE_INFINITY))
        assertEquals("−∞", formatNumber(Double.NEGATIVE_INFINITY))
        val huge = formatNumber(1e300)
        assertTrue(huge, huge.contains("e"))
        assertTrue(huge, huge.length < 20)
        assertEquals("2.5", formatNumber(2.5))
    }

    @Test fun ratToDoubleHandlesHugeReducedFractions() {
        // (10^400 + 1)/10^400 is about 1, but num/den separately overflow.
        val both = Rat.of(BigInteger.TEN.pow(400).add(BigInteger.ONE), BigInteger.TEN.pow(400))
        assertEquals(1.0, both.toDouble(), 1e-12)
        assertEquals(1.0, both.squareRootAsDouble(), 1e-12)
        val huge = Rat.of(BigInteger.TEN.pow(400))
        assertEquals(Double.POSITIVE_INFINITY, huge.toDouble(), 0.0)
        assertEquals(1e200, huge.squareRootAsDouble(), 1e185)
    }

    @Test fun quadraticSmallRootSurvivesCancellation() {
        // x^2 - 10^12 x + 1: centre-spread in Double loses the 10^-12 root.
        val p = Poly.of(listOf(Rat.ONE, Rat.of(-1_000_000_000_000L), Rat.ONE))
        val roots = PolynomialRoots.quadraticRoots(p)
        assertEquals(2, roots.size)
        assertEquals(1e-12, roots[0].value, 1e-21)
        assertEquals(1e12, roots[1].value, 1e-3)
        val numeric = PolynomialRoots.numericalRoots(p)
        assertEquals(2, numeric.size)
        assertEquals(1e-12, numeric[0], 1e-21)
        // Mirrored sign: x^2 + 10^12 x + 1.
        val q = Poly.of(listOf(Rat.ONE, Rat.of(1_000_000_000_000L), Rat.ONE))
        val qRoots = PolynomialRoots.quadraticRoots(q)
        assertEquals(-1e12, qRoots[0].value, 1e-3)
        assertEquals(-1e-12, qRoots[1].value, 1e-21)
    }

    @Test fun clusteredRootsAreNotLostByIsolateTerminalTest() {
        // (x+5)(x-1)(x-1.00000000002): two roots 2e-11 apart, inside the
        // 1e-10 tolerance window where isolate used to bisect only once.
        val p = Poly.of(listOf(Rat.of(5L), Rat.ONE)) *
            Poly.of(listOf(Rat.of(-1L), Rat.ONE)) *
            Poly.of(listOf(Rat.ofDecimal("-1.00000000002"), Rat.ONE))
        val roots = PolynomialRoots.numericalRoots(p)
        assertEquals(3, roots.size)
        assertEquals(-5.0, roots[0], 1e-9)
        assertEquals(1.0, roots[1], 1e-12)
        assertEquals(1.00000000002, roots[2], 1e-12)
    }

    @Test fun tinyRootKeepsRelativeAccuracyInBisect() {
        // Root at 10^-12 from (x-10^-12)(x-2)(x+3): the old absolute 1e-15
        // bisection stop allowed roughly 5e-16 absolute error there.
        val p = Poly.of(listOf(Rat.ofDecimal("-0.000000000001"), Rat.ONE)) *
            Poly.of(listOf(Rat.of(-2L), Rat.ONE)) *
            Poly.of(listOf(Rat.of(3L), Rat.ONE))
        val roots = PolynomialRoots.numericalRoots(p)
        assertEquals(3, roots.size)
        assertEquals(1e-12, roots[1], 2e-18)
    }

    @Test fun ratApproximateGridSemanticsAndGuards() {
        // Documented grid semantics: nearest multiple of 1/limit.
        assertEquals(Rat.of(3L, 10L), Rat.approximate(1.0 / 3.0, 10L))
        assertEquals(Rat.ZERO, Rat.approximate(Double.NaN))
        var threw = false
        try {
            Rat.approximate(1.5, 0L)
        } catch (e: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test fun ofDecimalAcceptsLongTrailingZeroLiteral() {
        assertEquals(Rat.ONE, Rat.ofDecimal("1." + "0".repeat(20_000)))
        assertEquals(Rat.of(3L, 2L), Rat.ofDecimalOrNull("1.5000" + "0".repeat(20_000)))
        assertNull(Rat.ofDecimalOrNull("1e20000"))
    }

    @Test fun polyContentUsesLcmOfDenominators() {
        val p = Poly.of(listOf(Rat.of(2L, 3L), Rat.of(4L, 5L)))
        assertEquals(Rat.of(2L, 15L), p.content())
        assertEquals(listOf(Rat.of(5L), Rat.of(6L)), p.primitive().coeffs)
    }

    @Test fun withoutZeroRootRemovesAllXFactors() {
        val xSquared = Poly.of(listOf(Rat.ZERO, Rat.ZERO, Rat.ONE))
        assertEquals(Poly.ONE.coeffs, xSquared.withoutZeroRoot().coeffs)
        val shifted = Poly.of(listOf(Rat.ZERO, Rat.ONE, Rat.ONE))
        assertEquals(listOf(Rat.ONE, Rat.ONE), shifted.withoutZeroRoot().coeffs)
        val noZero = Poly.of(listOf(Rat.of(1L), Rat.ONE))
        assertEquals(noZero.coeffs, noZero.withoutZeroRoot().coeffs)
        assertTrue(Poly.ZERO.withoutZeroRoot().isZero())
    }

    @Test fun polyOfCopiesCallerList() {
        val source = mutableListOf(Rat.ONE, Rat.of(2L))
        val p = Poly.of(source)
        source[1] = Rat.of(99L)
        assertEquals(Rat.of(2L), p.coefficient(1))
    }
}

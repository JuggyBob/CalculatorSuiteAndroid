package com.calcsuite.engine.advanced

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.calculus.CalculusParser
import com.calcsuite.engine.calculus.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/**
 * Tests for the complex analysis: the evaluation of complex functions, the
 * Cauchy–Riemann check, the contour integrals and the residues.
 */
class ComplexAnalysisTest {

    private fun parse(text: String) =
        (CalculusParser.parse(text) as CalcResult.Ok).value

    @Test fun aComplexFunctionIsEvaluated() {
        // z² at 1 + i is 2i.
        val value = ComplexAnalysis.evaluate(parse("z^2"), "z", ComplexNum(1.0, 1.0))
        assertNotNull(value)
        assertEquals(0.0, value!!.re, 1e-12)
        assertEquals(2.0, value.im, 1e-12)
    }

    @Test fun theCauchyRiemannEquationsHoldForAFunctionThatIsHolomorphic() {
        // z² is holomorphic everywhere, so the residual is zero.
        val check = ComplexAnalysis.cauchyRiemann(parse("z^2"), "z", ComplexNum(1.0, 1.0))
        assertNotNull(check)
        assertTrue("the residual should be small, but it was ${check!!.residual}", check.residual < 1e-6)
        assertTrue("the check should pass", check.holds)
    }

    @Test fun theCauchyRiemannEquationsFailForAFunctionThatIsNotHolomorphic() {
        // The modulus of z is not holomorphic, so the residual is not zero.
        val check = ComplexAnalysis.cauchyRiemann(parse("abs(z)"), "z", ComplexNum(1.0, 1.0))
        assertNotNull(check)
        assertTrue(
            "the residual should not be zero, but it was ${check!!.residual}",
            check.residual > 1e-3,
        )
        assertTrue("the check should fail", !check.holds)
    }

    @Test fun theContourIntegralOfOneOverZIsTwoPiI() {
        // The integral of 1/z around the unit circle, once, is 2πi.
        val contour = ComplexAnalysis.Contour(
            x = parse("cos(t)"),
            y = parse("sin(t)"),
            from = 0.0,
            to = 2 * PI,
            description = "the unit circle",
        )
        val value = ComplexAnalysis.contourIntegral(parse("1/z"), "z", contour)
        assertNotNull(value)
        assertEquals(0.0, value!!.re, 1e-6)
        assertEquals(2 * PI, value.im, 1e-6)
    }

    @Test fun theContourIntegralOfAPolynomialIsZero() {
        // The integral of a function with no pole inside is zero.
        val contour = ComplexAnalysis.Contour(
            x = parse("cos(t)"),
            y = parse("sin(t)"),
            from = 0.0,
            to = 2 * PI,
            description = "the unit circle",
        )
        val value = ComplexAnalysis.contourIntegral(parse("z"), "z", contour)
        assertNotNull(value)
        assertEquals(0.0, value!!.re, 1e-6)
        assertEquals(0.0, value.im, 1e-6)
    }

    @Test fun aSimplePoleIsFoundWithItsResidue() {
        val result = ComplexAnalysis.singularity(parse("1/z"), "z", ComplexNum(0.0, 0.0))
        assertEquals(ComplexAnalysis.Singularity.SIMPLE_POLE, result.classification)
        assertEquals(1, result.order)
        assertNotNull(result.residue)
        assertEquals(1.0, result.residue!!.re, 1e-6)
        assertEquals(0.0, result.residue.im, 1e-6)
    }

    @Test fun aPoleOfHigherOrderIsFound() {
        // 1/z² has a pole of order two, and its residue is zero.
        val result = ComplexAnalysis.singularity(parse("1/z^2"), "z", ComplexNum(0.0, 0.0))
        assertEquals(ComplexAnalysis.Singularity.POLE, result.classification)
        assertEquals(2, result.order)
    }

    @Test fun aRegularPointIsRecognised() {
        val result = ComplexAnalysis.singularity(parse("z"), "z", ComplexNum(1.0, 1.0))
        assertEquals(ComplexAnalysis.Singularity.REGULAR, result.classification)
    }

    @Test fun aLargeFiniteValueIsStillARegularPoint() {
        val result = ComplexAnalysis.singularity(parse("1e20"), "z", ComplexNum.ZERO)
        assertEquals(ComplexAnalysis.Singularity.REGULAR, result.classification)
        val overflowingModulus = ComplexAnalysis.singularity(
            parse("z"), "z", ComplexNum(Double.MAX_VALUE, Double.MAX_VALUE),
        )
        assertEquals(ComplexAnalysis.Singularity.REGULAR, overflowingModulus.classification)
    }

    @Test fun aSeventhOrderPoleIsNotCalledEssential() {
        val result = ComplexAnalysis.singularity(parse("1/z^7"), "z", ComplexNum.ZERO)
        assertEquals(ComplexAnalysis.Singularity.POLE, result.classification)
        assertEquals(7, result.order)
    }

    @Test fun anOrderAboveTheSearchLimitIsUnknownRatherThanEssential() {
        val result = ComplexAnalysis.singularity(parse("1/z^33"), "z", ComplexNum.ZERO)
        assertEquals(ComplexAnalysis.Singularity.UNKNOWN, result.classification)
    }

    @Test fun theResidueTheoremGivesTwoPiITimesTheSum() {
        val residues = listOf(ComplexNum(0.0, 0.0) to ComplexNum(1.0, 0.0))
        val value = ComplexAnalysis.residueTheorem(residues)
        assertEquals(0.0, value.re, 1e-12)
        assertEquals(2 * PI, value.im, 1e-12)
    }

    @Test fun theComplexEvaluatorHandlesTheFunctions() {
        val environment = mapOf("z" to ComplexNum(0.5, 0.25))
        val value = ComplexEvaluator.eval(parse("exp(z)"), environment)
        assertNotNull(value)
        // e^(0.5 + 0.25i) = e^0.5·(cos 0.25 + i·sin 0.25).
        assertEquals(Math.exp(0.5) * Math.cos(0.25), value!!.re, 1e-9)
        assertEquals(Math.exp(0.5) * Math.sin(0.25), value.im, 1e-9)
    }

    @Test fun theInverseSinesTakeThePrincipalValues() {
        // The arcsine of a real number is real.
        val value = ComplexEvaluator.eval(parse("asin(z)"), mapOf("z" to ComplexNum(0.5, 0.0)))
        assertNotNull(value)
        assertEquals(Math.asin(0.5), value!!.re, 1e-9)
        assertEquals(0.0, value.im, 1e-9)

        // The arccosine of a real number is real as well.
        val other = ComplexEvaluator.eval(parse("acos(z)"), mapOf("z" to ComplexNum(0.5, 0.0)))
        assertNotNull(other)
        assertEquals(Math.acos(0.5), other!!.re, 1e-9)
        assertEquals(0.0, other.im, 1e-9)
    }

    @Test fun asinAndAcosTakeThePrincipalValuesInQuadrantThree() {
        // 09-1: 1 - (2+i)^2 = -2-4i, so these go through sqrt in quadrant III.
        val z = ComplexNum(2.0, 1.0)
        val asin = ComplexEvaluator.eval(parse("asin(z)"), mapOf("z" to z))
        assertNotNull(asin)
        assertEquals(1.063440023577752, asin!!.re, 1e-9)
        assertEquals(1.4693517443681852, asin.im, 1e-9)
        val acos = ComplexEvaluator.eval(parse("acos(z)"), mapOf("z" to z))
        assertNotNull(acos)
        assertEquals(0.5073563032171445, acos!!.re, 1e-9)
        assertEquals(-1.4693517443681852, acos.im, 1e-9)
    }

    @Test fun theArctangentMatchesTheRealOne() {
        val value = ComplexEvaluator.eval(parse("atan(z)"), mapOf("z" to ComplexNum(0.3, 0.0)))
        assertNotNull(value)
        assertEquals(Math.atan(0.3), value!!.re, 1e-9)
        assertEquals(0.0, value.im, 1e-9)
    }

    @Test fun aRotatedExponentialIsNotMisclassifiedAsASimplePole() {
        // 09-8: exp(-i/z) at 0, with i built as sqrt(-1) (principal branch).
        // Its blow-up sector is the lower half-plane, which the old
        // four-direction cross (0, 45, 90 and 135 degrees) never sampled;
        // the old code reported a simple pole with a residue.
        val function = Node.Fun(
            "exp",
            listOf(
                Node.Div(
                    Node.Neg(Node.Fun("sqrt", listOf(Node.Num(-1.0)))),
                    Node.Var("z"),
                ),
            ),
        )
        // At z = -i the exponent is 1, so the value there is e.
        val atMinusI = ComplexAnalysis.evaluate(function, "z", ComplexNum(0.0, -1.0))
        assertNotNull(atMinusI)
        assertEquals(Math.exp(1.0), atMinusI!!.re, 1e-12)
        assertEquals(0.0, atMinusI.im, 1e-12)

        val result = ComplexAnalysis.singularity(function, "z", ComplexNum.ZERO)
        // 09-11: with full-circle sampling (09-8) the Casorati signature is
        // visible, so this rotated exponential is essential rather than
        // merely unknown. It is still not a simple pole.
        assertEquals(ComplexAnalysis.Singularity.ESSENTIAL, result.classification)
        assertEquals(0, result.order)
        assertNull(result.residue)
    }

    @Test fun theCauchyRiemannVerdictIsScaleRelative() {
        // 09-7: 1e-6 * |z|^2 is not holomorphic anywhere, but its residual
        // (about 4e-6) is below the old absolute 1e-4 threshold.
        val tiny = ComplexAnalysis.cauchyRiemann(
            parse("1e-6*abs(z)^2"), "z", ComplexNum(1.0, 1.0),
        )
        assertNotNull(tiny)
        assertTrue("tiny non-holomorphic residual was ${tiny!!.residual}", tiny.residual > 0.0)
        assertTrue("the tiny non-holomorphic check should fail", !tiny.holds)

        // The holomorphic function of the same tiny scale still passes.
        val tinyAnalytic = ComplexAnalysis.cauchyRiemann(
            parse("1e-6*z^2"), "z", ComplexNum(1.0, 1.0),
        )
        assertNotNull(tinyAnalytic)
        assertTrue("the tiny holomorphic check should pass", tinyAnalytic!!.holds)

        // A holomorphic function of large scale passes too: cancellation
        // noise in its finite differences is not held against it.
        val largeAnalytic = ComplexAnalysis.cauchyRiemann(
            parse("1e8*z^3"), "z", ComplexNum(1.0, 1.0),
        )
        assertNotNull(largeAnalytic)
        assertTrue("the large holomorphic check should pass", largeAnalytic!!.holds)
    }

    @Test fun theCauchyRiemannCheckRejectsBadSteps() {
        // 09-7: a zero, negative or non-finite step divides by 2h.
        val function = parse("z^2")
        val at = ComplexNum(1.0, 1.0)
        assertNull(ComplexAnalysis.cauchyRiemann(function, "z", at, step = 0.0))
        assertNull(ComplexAnalysis.cauchyRiemann(function, "z", at, step = -1e-5))
        assertNull(ComplexAnalysis.cauchyRiemann(function, "z", at, step = Double.NaN))
        assertNull(
            ComplexAnalysis.cauchyRiemann(
                function, "z", at, step = Double.POSITIVE_INFINITY,
            ),
        )
    }

    @Test fun branchPointsAndCutPointsAreNotRegular() {
        // 09-10: finite at the point is not analytic at the point.
        val sqrtAtZero = ComplexAnalysis.singularity(parse("sqrt(z)"), "z", ComplexNum.ZERO)
        assertEquals(ComplexAnalysis.Singularity.UNKNOWN, sqrtAtZero.classification)
        assertNull(sqrtAtZero.residue)

        val sqrtOnCut = ComplexAnalysis.singularity(
            parse("sqrt(z)"), "z", ComplexNum(-1.0, 0.0),
        )
        assertEquals(ComplexAnalysis.Singularity.UNKNOWN, sqrtOnCut.classification)
        assertNull(sqrtOnCut.residue)

        val lnOnCut = ComplexAnalysis.singularity(
            parse("ln(z)"), "z", ComplexNum(-1.0, 0.0),
        )
        assertEquals(ComplexAnalysis.Singularity.UNKNOWN, lnOnCut.classification)
        assertNull(lnOnCut.residue)

        // Away from the cut the same functions are regular.
        val sqrtAtOne = ComplexAnalysis.singularity(
            parse("sqrt(z)"), "z", ComplexNum(1.0, 0.0),
        )
        assertEquals(ComplexAnalysis.Singularity.REGULAR, sqrtAtOne.classification)
    }

    @Test fun aLogarithmicBranchPointIsUnknownNotAPole() {
        // 09-9: z*ln(z) tends to 0 only like h*log(h), so the product
        // never settles; 0 is a branch point, not a simple pole.
        val result = ComplexAnalysis.singularity(parse("ln(z)"), "z", ComplexNum.ZERO)
        assertEquals(ComplexAnalysis.Singularity.UNKNOWN, result.classification)
        assertNull(result.residue)
    }

    @Test fun aMixedOrderPoleIsFoundAtTheRightOrder() {
        // 09-9: the 1e-4/z^2 part dominates only below |z| = 1e-4, past
        // where the old two-scale limit stopped. Order 2, residue 1.
        val result = ComplexAnalysis.singularity(
            parse("1/z + 1e-4/z^2"), "z", ComplexNum.ZERO,
        )
        assertEquals(ComplexAnalysis.Singularity.POLE, result.classification)
        assertEquals(2, result.order)
        assertNotNull(result.residue)
        assertEquals(1.0, result.residue!!.re, 1e-3)
        assertEquals(0.0, result.residue.im, 1e-3)
    }

    @Test fun textbookEssentialSingularitiesAreClassified() {
        // 09-11: exp(1/z) and sin(1/z) at 0 are the standard essential
        // singularities; the Casorati signature separates them from a
        // pole above the search cap (1/z^33, still UNKNOWN above).
        val exponential = ComplexAnalysis.singularity(
            parse("exp(1/z)"), "z", ComplexNum.ZERO,
        )
        assertEquals(ComplexAnalysis.Singularity.ESSENTIAL, exponential.classification)
        assertEquals(0, exponential.order)
        assertNull(exponential.residue)

        val sine = ComplexAnalysis.singularity(parse("sin(1/z)"), "z", ComplexNum.ZERO)
        assertEquals(ComplexAnalysis.Singularity.ESSENTIAL, sine.classification)
        assertEquals(0, sine.order)
        assertNull(sine.residue)
    }

    @Test fun theCubeRootIsThePrincipalOne() {
        val value = ComplexEvaluator.eval(parse("cbrt(z)"), mapOf("z" to ComplexNum(8.0, 0.0)))
        assertNotNull(value)
        assertEquals(2.0, value!!.re, 1e-9)
        assertEquals(0.0, value.im, 1e-9)
    }
}

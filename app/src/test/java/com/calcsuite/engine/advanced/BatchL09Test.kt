package com.calcsuite.engine.advanced

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.calculus.CalculusParser
import com.calcsuite.engine.calculus.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * Batch L slice 09 regression tests: findings 09-2, 09-3, 09-5, 09-6,
 * 09-12, 09-15 and 09-16 (remaining Lows of the complex/Fourier engines).
 */
class BatchL09Test {

    private fun parse(text: String) =
        (CalculusParser.parse(text) as CalcResult.Ok).value

    @Test
    fun zeroToANonPositivePowerIsUndefined() {
        // 09-2: 0^w is 0 only for Re(w) > 0. Negative powers blow up and
        // purely imaginary powers have no limiting phase; both used to
        // return a fabricated 0.
        assertFalse(ComplexNum(0.0, 0.0).pow(ComplexNum(-0.5, 0.0)).isFinite)
        assertFalse(ComplexNum(0.0, 0.0).pow(ComplexNum(0.0, 1.0)).isFinite)
        assertEquals(ComplexNum(0.0, 0.0), ComplexNum(0.0, 0.0).pow(ComplexNum(0.5, 0.0)))
        assertEquals(ComplexNum(0.0, 0.0), ComplexNum(0.0, 0.0).pow(ComplexNum(1.0, 1.0)))
        // The integer path is preserved: 0^0 = 1.
        assertEquals(ComplexNum(1.0, 0.0), ComplexNum(0.0, 0.0).pow(ComplexNum(0.0, 0.0)))
        // Through the evaluator a non-finite power is undefined, not 0.
        assertNull(ComplexEvaluator.eval(parse("0^(-0.5)"), emptyMap()))
        val zero = ComplexEvaluator.eval(parse("0^0.5"), emptyMap())
        assertNotNull(zero)
        assertEquals(ComplexNum(0.0, 0.0), zero)
    }

    @Test
    fun smallComponentsAreNotDisplayedAsZero() {
        // 09-3: components below the 6-decimal resolution used to print as
        // "0"/"-0" (or vanish from cartesian() entirely under 1e-12).
        assertEquals("1 + 4e-7i", ComplexNum(1.0, 4e-7).cartesian())
        assertEquals("1 − 4e-7i", ComplexNum(1.0, -4e-7).cartesian())
        assertEquals("1 + 9e-13i", ComplexNum(1.0, 9e-13).cartesian())
        assertEquals("2.5", ComplexNum(2.5, 0.0).cartesian())
        assertEquals("-4e-7", formatReal(-4e-7))
        assertEquals("0", formatReal(0.0))
        assertEquals("0", formatReal(-0.0))
        assertEquals("0.000001", formatReal(1e-6))
        // A Fourier coefficient of -4e-7 used to print as the term "-0·sin(...)".
        val tiny = FourierEngine.Series(
            a0 = 0.0,
            cosine = listOf(-4e-7),
            sine = listOf(4e-7, 1.0),
            period = 2 * PI,
            from = 0.0,
            to = 2 * PI,
            harmonics = 2,
            numerical = true,
        )
        val rendered = tiny.render()
        assertFalse("tiny coefficients must be skipped, but rendered: " + rendered, rendered.contains("cos"))
        assertTrue("the unit sine coefficient must render, but was: " + rendered, rendered.contains("sin"))
        assertFalse("no term may print as a zero coefficient: " + rendered, rendered.contains("0·sin"))
    }

    @Test
    fun tinyFiniteValuesAreNotRejectedByAbsoluteCutoffs() {
        // 09-5: 1/1e-301 is the finite 1e301, log base 1e-16 is legitimate,
        // and sign(1e-16) is 1 - the old absolute thresholds rejected all.
        val dividend = ComplexEvaluator.eval(parse("1/1e-301"), emptyMap())
        assertNotNull(dividend)
        assertTrue(dividend!!.isFinite)
        assertEquals(1e301, dividend!!.re, 1e289)
        assertNull(ComplexEvaluator.eval(parse("1/0"), emptyMap()))

        val log = ComplexEvaluator.apply("log", listOf(ComplexNum(8.0, 0.0), ComplexNum(1e-16, 0.0)))
        assertNotNull(log)
        assertEquals(Math.log(8.0) / Math.log(1e-16), log!!.re, 1e-15)
        assertEquals(0.0, log!!.im, 1e-15)
        assertNull(ComplexEvaluator.apply("log", listOf(ComplexNum(8.0, 0.0), ComplexNum(1.0, 0.0))))
        assertNull(ComplexEvaluator.apply("log", listOf(ComplexNum(8.0, 0.0), ComplexNum(0.0, 0.0))))

        assertEquals(ComplexNum(1.0, 0.0), ComplexEvaluator.apply("sign", listOf(ComplexNum(1e-16, 0.0))))
        assertEquals(ComplexNum(0.0, 0.0), ComplexEvaluator.apply("sign", listOf(ComplexNum(0.0, 0.0))))
        val sign = ComplexEvaluator.apply("sign", listOf(ComplexNum(-3.0, -4.0)))!!
        assertEquals(-0.6, sign.re, 1e-15)
        assertEquals(-0.8, sign.im, 1e-15)
    }

    @Test
    fun complexMinMaxKeepTheWinningArgument() {
        // 09-6: max(3+10i, 2) used to return 3+0i, discarding the imaginary
        // part of the winner. Ordering is lexicographic (re, im) and the
        // winning argument itself is returned.
        assertEquals(
            ComplexNum(3.0, 10.0),
            ComplexEvaluator.apply("max", listOf(ComplexNum(3.0, 10.0), ComplexNum(2.0, 0.0))),
        )
        assertEquals(
            ComplexNum(2.0, 0.0),
            ComplexEvaluator.apply("min", listOf(ComplexNum(3.0, 10.0), ComplexNum(2.0, 0.0))),
        )
        assertEquals(
            ComplexNum(1.0, 1.0),
            ComplexEvaluator.apply("min", listOf(ComplexNum(1.0, 2.0), ComplexNum(1.0, 1.0))),
        )
        assertNull(ComplexEvaluator.apply("max", emptyList()))
    }

    @Test
    fun aSamplingFailureDoesNotFabricateAZeroResidue() {
        // 09-12: f has a pole of order 2 at 0 with residue 1, plus a tiny
        // extra pole exactly on the residue sampling circle of radius 1e-3
        // at angle pi/16 - a point the 32-sample extraction hits exactly,
        // where f is undefined. The old code returned residue 0 there; the
        // extraction now retries on a neighbouring circle and finds 1.
        val angle = 2 * Math.PI * 1 / 32
        val offset = ComplexNum.euler(angle) * ComplexNum(1e-3, 0.0)
        val atPole = Node.Add(
            Node.Num(offset.re),
            Node.Mul(Node.Num(offset.im), Node.Fun("sqrt", listOf(Node.Num(-1.0)))),
        )
        val function = Node.Add(
            Node.Add(
                Node.Div(Node.Num(3.0), Node.Pow(Node.Var("z"), Node.Num(2.0))),
                Node.Div(Node.Num(1.0), Node.Var("z")),
            ),
            Node.Div(Node.Num(1e-6), Node.Sub(Node.Var("z"), atPole)),
        )
        val result = ComplexAnalysis.singularity(function, "z", ComplexNum.ZERO)
        assertEquals(ComplexAnalysis.Singularity.POLE, result.classification)
        assertEquals(2, result.order)
        assertNotNull("the residue must be computed, not fabricated as 0", result.residue)
        assertEquals(1.0, result.residue!!.re, 1e-3)
        assertEquals(0.0, result.residue.im, 1e-3)
        assertFalse(
            "the steps must not claim a zero residue: " + result.steps,
            result.steps.any { it == "The residue is 0." },
        )
    }

    @Test
    fun fourierSeriesAcceptsAnUpperCaseVariable() {
        // 09-15: with variable "X" every evaluation used to miss (the
        // evaluator looks up "x") and the whole series came back null.
        val series = FourierEngine.series(parse("sin(x)"), "X", 2 * PI, 3)
        assertNotNull(series)
        assertEquals(1.0, series!!.sine[0], 1e-6)
        val upper = FourierEngine.series(parse("sin(X)"), "X", 2 * PI, 3)
        assertNotNull(upper)
        assertEquals(1.0, upper!!.sine[0], 1e-6)
        val error = FourierEngine.rmsErrorOrNull(parse("sin(x)"), "X", series, 50)
        assertNotNull(error)
        assertTrue("the rms error should be small, but was " + error, error!! < 0.01)
        assertEquals(3, FourierEngine.sampleFunction(parse("sin(x)"), "X", 0.0, PI / 2, 3).size)
    }

    @Test
    fun inverseTransformRejectsNonHermitianSpectra() {
        // 09-16: [0, i] is not the spectrum of any real signal (its Nyquist
        // bin is not real); the true inverse is purely imaginary and used
        // to be silently discarded as [0, 0].
        assertNull(
            FourierEngine.inverseTransformOrNull(
                listOf(ComplexNum(0.0, 0.0), ComplexNum(0.0, 1.0)),
            ),
        )
        assertNull(
            FourierEngine.inverseTransformOrNull(
                listOf(ComplexNum(1.0, 0.0), ComplexNum(1.0, 1.0), ComplexNum(0.0, 0.0), ComplexNum(0.0, 0.0)),
            ),
        )
        assertNull(
            FourierEngine.inverseTransformOrNull(
                listOf(ComplexNum(0.0, 1.0), ComplexNum(0.0, 0.0), ComplexNum(0.0, 0.0), ComplexNum(0.0, 0.0)),
            ),
        )
        assertThrows(IllegalArgumentException::class.java) {
            FourierEngine.inverseTransform(listOf(ComplexNum(0.0, 1.0)))
        }
        // Genuine real-signal spectra still invert.
        val samples = doubleArrayOf(0.0, 1.0, 0.0, -1.0)
        val transform = FourierEngine.transform(samples, 1.0)
        val restored = FourierEngine.inverseTransformOrNull(transform.values)
        assertNotNull(restored)
        for (i in samples.indices) {
            assertEquals(samples[i], restored!![i], 1e-9)
        }
        val zeros = FourierEngine.inverseTransformOrNull(List(4) { ComplexNum.ZERO })
        assertNotNull(zeros)
        assertTrue(zeros!!.all { it == 0.0 })
    }
}

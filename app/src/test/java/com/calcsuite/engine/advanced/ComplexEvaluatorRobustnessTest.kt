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
import kotlin.math.acosh
import kotlin.math.asinh
import kotlin.math.atanh

/**
 * Regressions for non-finite results and deep expression trees.
 */
class ComplexEvaluatorRobustnessTest {

    private fun parse(text: String) =
        (CalculusParser.parse(text) as CalcResult.Ok).value

    @Test fun nonFiniteResultsAreRejected() {
        assertNull(ComplexEvaluator.eval(parse("exp(1000)"), emptyMap()))
        assertNull(ComplexEvaluator.eval(parse("ln(0)"), emptyMap()))
        assertNull(ComplexEvaluator.eval(parse("1/0"), emptyMap()))
        assertNull(ComplexEvaluator.eval(Node.Num(Double.NaN), emptyMap()))
        assertNull(
            ComplexEvaluator.eval(
                Node.Var("z"),
                mapOf("z" to ComplexNum(Double.POSITIVE_INFINITY, 0.0)),
            ),
        )
    }

    @Test fun ordinaryValuesAreUnchanged() {
        val value = ComplexEvaluator.eval(parse("log(8,2)"), emptyMap())
        assertNotNull(value)
        assertEquals(3.0, value!!.re, 1e-9)
        assertEquals(0.0, value.im, 1e-9)
        val at = ComplexEvaluator.eval(
            parse("z^2 + 1"), mapOf("z" to ComplexNum(0.0, 1.0)),
        )
        assertNotNull(at)
        assertEquals(0.0, at!!.re, 1e-12)
        assertEquals(0.0, at.im, 1e-12)
    }

    @Test fun aDeepTreeIsRejectedWithoutOverflowingTheStack() {
        var deep: Node = Node.Num(1.0)
        repeat(300) { deep = Node.Neg(deep) }
        assertNull(ComplexEvaluator.eval(deep, emptyMap()))

        var shallow: Node = Node.Num(1.0)
        repeat(100) { shallow = Node.Neg(shallow) }
        val value = ComplexEvaluator.eval(shallow, emptyMap())
        assertNotNull(value)
        assertEquals(1.0, value!!.re, 1e-12)
    }

    @Test fun reciprocalAndInverseHyperbolicFunctionsEvaluate() {
        // 09-4: the real engine supports these functions, so the complex
        // evaluator must not fail wholesale on them.
        fun evalAt(text: String, z: ComplexNum): ComplexNum {
            val value = ComplexEvaluator.eval(parse(text), mapOf("z" to z))
            assertNotNull("$text at $z should have a value", value)
            return value!!
        }

        val secZero = evalAt("sec(z)", ComplexNum.ZERO)
        assertEquals(1.0, secZero.re, 1e-12)
        assertEquals(0.0, secZero.im, 1e-12)

        val cscHalfPi = evalAt("csc(z)", ComplexNum(PI / 2, 0.0))
        assertEquals(1.0, cscHalfPi.re, 1e-12)
        assertEquals(0.0, cscHalfPi.im, 1e-12)

        val cotQuarterPi = evalAt("cot(z)", ComplexNum(PI / 4, 0.0))
        assertEquals(1.0, cotQuarterPi.re, 1e-12)
        assertEquals(0.0, cotQuarterPi.im, 1e-12)

        val asinhZero = evalAt("asinh(z)", ComplexNum.ZERO)
        assertEquals(0.0, asinhZero.re, 1e-12)
        assertEquals(0.0, asinhZero.im, 1e-12)

        val asinhOne = evalAt("asinh(z)", ComplexNum(1.0, 0.0))
        assertEquals(asinh(1.0), asinhOne.re, 1e-12)
        assertEquals(0.0, asinhOne.im, 1e-12)

        val acoshOne = evalAt("acosh(z)", ComplexNum(1.0, 0.0))
        assertEquals(0.0, acoshOne.re, 1e-12)
        assertEquals(0.0, acoshOne.im, 1e-12)

        val acoshTwo = evalAt("acosh(z)", ComplexNum(2.0, 0.0))
        assertEquals(acosh(2.0), acoshTwo.re, 1e-12)
        assertEquals(0.0, acoshTwo.im, 1e-12)

        val atanhZero = evalAt("atanh(z)", ComplexNum.ZERO)
        assertEquals(0.0, atanhZero.re, 1e-12)
        assertEquals(0.0, atanhZero.im, 1e-12)

        val atanhHalf = evalAt("atanh(z)", ComplexNum(0.5, 0.0))
        assertEquals(atanh(0.5), atanhHalf.re, 1e-12)
        assertEquals(0.0, atanhHalf.im, 1e-12)

        // Off the real axis the values must invert their hyperbolics,
        // which pins the principal branches (including across the
        // acosh cut, where the wrong formula returns the conjugate).
        val z = ComplexNum(1.0, 1.0)
        val sinhBack = evalAt("asinh(z)", z).sinh()
        assertEquals(z.re, sinhBack.re, 1e-9)
        assertEquals(z.im, sinhBack.im, 1e-9)

        val w = ComplexNum(-1.0, 1.0)
        val coshBack = evalAt("acosh(z)", w).cosh()
        assertEquals(w.re, coshBack.re, 1e-9)
        assertEquals(w.im, coshBack.im, 1e-9)

        val tanhBack = evalAt("atanh(z)", z)
        val tanhValue = tanhBack.sinh() / tanhBack.cosh()
        assertEquals(z.re, tanhValue.re, 1e-9)
        assertEquals(z.im, tanhValue.im, 1e-9)
    }

    @Test fun complexNumbersReportFiniteness() {
        assertTrue(ComplexNum(1.0, 2.0).isFinite)
        assertTrue(!ComplexNum(Double.NaN, 0.0).isFinite)
        assertTrue(!ComplexNum(0.0, Double.NEGATIVE_INFINITY).isFinite)
    }
}

package com.calcsuite.engine.calculus.multivariable

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.calculus.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch L slice 08 regression tests: 08-16 (Hessian labelling and the
 * off-diagonal entries used by classify/Newton) and 08-17 (false or
 * mismatched multivariable explanation prose).
 */
class BatchL08MultivariableTest {

    private fun parse(text: String, variables: List<String>): Node {
        val result = MultivariableEngine.parse(text, variables)
        assertTrue("the expression should be read", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    @Test
    fun hessianStepsLabelTheSecondVariableFirst() {
        // 08-16: entry [0][1] differentiates with respect to x first and y
        // second, so its label is the second partial with y named first.
        // The old label named the row variable first for every entry.
        val result = MultivariableOperations.run(
            MultiOperation.HESSIAN,
            parse("x^2*y", listOf("x", "y")),
            listOf("x", "y"),
            doubleArrayOf(2.0, 3.0),
            MultiExtras(),
        ).valueOrNull()
        assertNotNull(result)
        val steps = result!!.explanation.steps
        // steps[0] is the intro, then entries row by row.
        assertTrue(
            "entry [0][1] should be labelled with y first, but was: " + steps[2],
            steps[2].contains("∂²f / ∂y∂x"),
        )
        assertTrue(
            "entry [1][0] should be labelled with x first, but was: " + steps[3],
            steps[3].contains("∂²f / ∂x∂y"),
        )
    }

    @Test
    fun classifyUsesBothOffDiagonalEntries() {
        // 08-16: the determinant is a*c - h01*h10 (= 1 here), not
        // a*c - h01^2 (= -3, which used to call this a saddle).
        val classification = MultivariableEngine.classify(
            listOf(doubleArrayOf(1.0, 2.0), doubleArrayOf(0.0, 1.0)),
        )
        assertEquals(PointClass.MINIMUM, classification.first)
        // Symmetric control is unchanged: det = 1 - 4 < 0 is a saddle.
        val saddle = MultivariableEngine.classify(
            listOf(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 1.0)),
        )
        assertEquals(PointClass.SADDLE, saddle.first)
    }

    @Test
    fun partialExplanationUsesTheFullVariableNameAndTrueCondition() {
        // 08-17: the formula used only the first character of the variable
        // name, and the conditions claimed the answer is a function of the
        // differentiated variable alone (for x*y the x-partial is y).
        val result = MultivariableOperations.run(
            MultiOperation.PARTIAL,
            parse("time^2 * x", listOf("time", "x")),
            listOf("time", "x"),
            doubleArrayOf(2.0, 3.0),
            MultiExtras(order = 1),
        ).valueOrNull()
        assertNotNull(result)
        val formula = result!!.explanation.formula!!
        assertTrue("the formula should name time in full, but was: " + formula, formula.contains("∂time"))
        assertTrue("the formula should shift time, but was: " + formula, formula.contains("time + h"))
        val condition = result!!.explanation.conditions[1]
        assertTrue(
            "the condition should admit dependence on other variables, but was: " + condition,
            condition.contains("may still depend on the other variables"),
        )
    }

    @Test
    fun curlExplanationUsesTheActualVariableNames() {
        // 08-17: with variables (u, v, w) the curl formula and steps used
        // to describe the (x, y, z) coordinate system instead.
        val variables = listOf("u", "v", "w")
        val field = listOf(
            parse("w^2", variables),
            parse("u^2", variables),
            parse("v^2", variables),
        )
        val result = MultivariableOperations.run(
            MultiOperation.CURL,
            parse("u", variables),
            variables,
            doubleArrayOf(1.0, 2.0, 3.0),
            MultiExtras(vectorField = field),
        ).valueOrNull()
        assertNotNull(result)
        val formula = result!!.explanation.formula!!
        assertTrue("the formula should use v and w, but was: " + formula, formula.contains("∂F₃/∂v"))
        assertTrue("the formula should use w, but was: " + formula, formula.contains("∂F₂/∂w"))
        assertFalse("the formula must not hardcode y, but was: " + formula, formula.contains("∂F₃/∂y"))
        val steps = result!!.explanation.steps.joinToString(" ")
        assertTrue("the steps should use v and w, but were: " + steps, steps.contains("∂F₃/∂v"))
        assertFalse("the steps must not hardcode y, but were: " + steps, steps.contains("∂F₃/∂y"))
    }
}

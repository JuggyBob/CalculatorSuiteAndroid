package com.calcsuite.engine.calculus.multivariable

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.calculus.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch A slice 08 regression tests for finding 08-2: the multivariable
 * PARTIAL operation must honour MultiExtras.secondVariable instead of
 * silently returning a pure partial derivative.
 */
class BatchA08MultivariableTest {

    private fun parse(text: String): Node {
        val result = MultivariableEngine.parse(text, listOf("x", "y"))
        assertTrue("the expression should be read", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    @Test
    fun mixedPartialThroughThePartialOperation() {
        // 08-2 repro: ∂²/∂x∂y (x²·y) = 2x, which is 4 at (2, 3). The pure
        // partial ∂f/∂x = 2xy (value 12) used to be returned instead.
        val result = MultivariableOperations.run(
            MultiOperation.PARTIAL,
            parse("x^2*y"),
            listOf("x", "y"),
            doubleArrayOf(2.0, 3.0),
            MultiExtras(order = 1, secondVariable = "y"),
        ).valueOrNull()
        assertNotNull(result)
        assertEquals("2x", result!!.values.first())
        assertEquals(4.0, result.valueAtPoint!!, 1e-12)
        val steps = result.explanation.steps.joinToString(" ")
        assertTrue("the steps should name the mixed partial, but were: $steps", steps.contains("mixed partial"))
    }

    @Test
    fun orderAppliesToTheFirstVariableBeforeTheSecond() {
        // 08-2 semantics: order differentiations with respect to the first
        // variable, then one with respect to the second. For x³·y that is
        // ∂/∂y(∂²/∂x²) = 6x, which is 12 at x = 2.
        val result = MultivariableOperations.run(
            MultiOperation.PARTIAL,
            parse("x^3*y"),
            listOf("x", "y"),
            doubleArrayOf(2.0, 3.0),
            MultiExtras(order = 2, secondVariable = "y"),
        ).valueOrNull()
        assertNotNull(result)
        assertEquals("6x", result!!.values.first())
        assertEquals(12.0, result.valueAtPoint!!, 1e-12)
    }

    @Test
    fun secondVariableOutsideTheVariableListIsReported() {
        // 08-2: an unknown second variable must be an error, not a silent
        // pure partial.
        val result = MultivariableOperations.run(
            MultiOperation.PARTIAL,
            parse("x^2*y"),
            listOf("x", "y"),
            doubleArrayOf(2.0, 3.0),
            MultiExtras(order = 1, secondVariable = "z"),
        )
        assertTrue("expected an error but got $result", result is CalcResult.Err)
    }

    @Test
    fun purePartialIsUnchangedWithoutASecondVariable() {
        // 08-2 non-regression: with no second variable the pure partial
        // ∂/∂x (x²·y) = 2xy, value 12 at (2, 3), is still returned.
        val result = MultivariableOperations.run(
            MultiOperation.PARTIAL,
            parse("x^2*y"),
            listOf("x", "y"),
            doubleArrayOf(2.0, 3.0),
            MultiExtras(order = 1),
        ).valueOrNull()
        assertNotNull(result)
        assertEquals(12.0, result!!.valueAtPoint!!, 1e-12)
        assertTrue(
            "expected the pure partial 2x\u00B7y but got ${result.values.first()}",
            result.values.first().contains("2x\u00B7y"),
        )
    }
}
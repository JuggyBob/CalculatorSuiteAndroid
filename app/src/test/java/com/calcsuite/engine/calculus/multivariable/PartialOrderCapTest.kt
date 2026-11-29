package com.calcsuite.engine.calculus.multivariable

import com.calcsuite.core.CalcResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A typed partial-derivative order is bounded and can be cancelled. */
class PartialOrderCapTest {

    private class Abort : RuntimeException("cancelled")

    private fun function() = (MultivariableEngine.parse("x^2 + y", listOf("x", "y"))
        as CalcResult.Ok).value

    @Test
    fun rejectsAnUnboundedOrderWithoutDifferentiatingThatManyTimes() {
        val result = MultivariableEngine.partialDerivative(function(), "x", Int.MAX_VALUE)
        assertTrue(result is CalcResult.Err)
    }

    @Test
    fun rejectsZeroAndOrdersAboveTheSharedCap() {
        assertTrue(MultivariableEngine.partialDerivative(function(), "x", 0) is CalcResult.Err)
        assertTrue(
            MultivariableEngine.partialDerivative(
                function(), "x", MultivariableEngine.MAX_PARTIAL_ORDER + 1,
            ) is CalcResult.Err,
        )
    }

    @Test(expected = Abort::class)
    fun repeatedDifferentiationIsCooperative() {
        MultivariableEngine.partialDerivative(function(), "x", 2) { throw Abort() }
    }

    @Test
    fun allowedOrderStillWorks() {
        val result = MultivariableEngine.partialDerivative(function(), "x", 2)
        assertTrue(result is CalcResult.Ok)
        val value = MultivariableEngine.evaluate(
            (result as CalcResult.Ok).value,
            listOf("x", "y"),
            doubleArrayOf(5.0, 1.0),
        )
        assertEquals(2.0, value ?: Double.NaN, 1e-12)
    }
}

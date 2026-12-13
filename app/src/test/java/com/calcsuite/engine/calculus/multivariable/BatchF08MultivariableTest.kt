package com.calcsuite.engine.calculus.multivariable

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.calculus.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch F slice 08 regression tests for finding 08-14: the double-integral
 * explanation must not fabricate a second computation or guarantee an
 * error bound the adaptive Simpson integrator does not provide.
 */
class BatchF08MultivariableTest {

    private fun parse(text: String): Node {
        val result = MultivariableEngine.parse(text, listOf("x", "y"))
        assertTrue("the expression should be read", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    @Test
    fun doubleIntegralExplanationDoesNotFabricateASecondComputation() {
        // 08-14 repro (any double integral): the explanation used to say
        // the value was computed twice from each end and that the error
        // was far below the last digit shown. The engine makes exactly
        // one nested adaptive Simpson pass.
        val result = MultivariableOperations.run(
            MultiOperation.DOUBLE_INTEGRAL,
            parse("1"),
            listOf("x", "y"),
            doubleArrayOf(0.0, 0.0),
            MultiExtras(
                bounds = listOf(doubleArrayOf(0.0, 1.0), doubleArrayOf(0.0, 1.0)),
            ),
        ).valueOrNull()
        assertNotNull(result)
        assertEquals(1.0, result!!.valueAtPoint!!, 1e-9)
        val explanation = result!!.explanation
        val verification = explanation.verification ?: ""
        assertFalse(
            "no second computation is made: " + verification,
            verification.contains("computed twice"),
        )
        assertTrue(
            "the verification should say so plainly: " + verification,
            verification.contains("No independent second computation"),
        )
        val limitations = explanation.limitations ?: ""
        assertFalse(
            "no error guarantee is given: " + limitations,
            limitations.contains("far below"),
        )
        assertTrue(
            "the limitation should disclaim guaranteed digits: " + limitations,
            limitations.contains("no guaranteed"),
        )
    }
}

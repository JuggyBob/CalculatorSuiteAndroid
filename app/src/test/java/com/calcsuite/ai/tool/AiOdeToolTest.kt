package com.calcsuite.ai.tool

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp

/**
 * The differential-equation tool must solve the problem it was given.
 *
 * The model supplies the independent variable and the starting value as well
 * as the equation. Both are part of the initial-value problem: changing either
 * one changes the answer, so neither may be dropped on the way to the engine.
 */
class AiOdeToolTest {

    private fun run(arguments: Map<String, String>): CalcResult<AiToolOutcome> =
        AiToolExecutor.run("calculus.ode", arguments)

    private fun answer(arguments: Map<String, String>): AiToolOutcome {
        val result = run(arguments)
        assertTrue(
            "the tool should have solved the problem: " +
                (result as? CalcResult.Err)?.error?.message,
            result is CalcResult.Ok,
        )
        return (result as CalcResult.Ok).value
    }

    /** The final y in the numerical headline, checked by rounding to a plain decimal. */
    private fun finalY(outcome: AiToolOutcome): Double =
        outcome.headline.substringAfterLast("y = ").toDoubleOrNull()
            ?: throw AssertionError("no numerical answer in: ${outcome.headline}")

    private fun error(arguments: Map<String, String>): String {
        val result = run(arguments)
        assertTrue("malformed input must be refused", result is CalcResult.Err)
        val err = result as CalcResult.Err
        assertEquals(ErrorKind.InvalidInput, err.error.kind)
        return err.error.message
    }

    // --------------------------------------------------- the initial value

    @Test fun aDifferentInitialValueGivesADifferentSolution() {
        val first = finalY(
            answer(mapOf("equation" to "dy/dx = 2y", "initialValue" to "1")),
        )
        val second = finalY(
            answer(mapOf("equation" to "dy/dx = 2y", "initialValue" to "2")),
        )
        assertTrue(
            "the initial value must reach the engine: $first and $second",
            first != second,
        )
        assertEquals("the solution must start from y0", 2.0, second / first, 1e-9)
    }

    @Test fun theAdvertisedDefaultInitialValueIsApplied() {
        // Left out, the tool uses initialValue = 1: y(5) = e^10 for y' = 2y.
        // Previously the engine was given no condition and started at y = 0.
        val outcome = answer(mapOf("equation" to "dy/dx = 2y"))
        assertEquals("1", outcome.input!!.arguments["initialValue"])
        assertEquals(exp(10.0), finalY(outcome), exp(10.0) * 1e-3)
    }

    @Test fun theInitialPointMovesTheStartOfTheSolution() {
        // From x = 1 to x = 5 the solution grows for four units, not five.
        val outcome = answer(
            mapOf(
                "equation" to "dy/dx = 2y",
                "initialPoint" to "1",
                "initialValue" to "1",
            ),
        )
        assertEquals(exp(8.0), finalY(outcome), exp(8.0) * 1e-3)
    }

    // ---------------------------------------------------------- the variable

    @Test fun aVariableInTheDerivativeIsHonoured() {
        // dy/dt has to be read with t as the independent variable, so the
        // denominator cannot stay hard-coded to x.
        val outcome = answer(
            mapOf(
                "equation" to "dy/dt = 2y",
                "variable" to "t",
                "initialValue" to "1",
            ),
        )
        assertEquals("t", outcome.input!!.arguments["variable"])
        assertEquals(exp(10.0), finalY(outcome), exp(10.0) * 1e-3)
    }

    @Test fun aVariableOnTheRightHandSideIsHonoured() {
        val outcome = answer(
            mapOf(
                "equation" to "y' = 2t",
                "variable" to "t",
                "initialValue" to "1",
            ),
        )
        assertTrue(
            "the problem shown must use t, not x: ${outcome.expression}",
            outcome.expression.contains("t"),
        )
        // y' = 2t with y(0) = 1 gives y(t) = t² + 1, so y(5) = 26.
        // RK4 integrates a polynomial of this degree exactly.
        val expected = 5.0 * 5.0 + 1.0
        assertEquals(expected, finalY(outcome), 1e-6)
    }

    @Test fun aVariableNamedAfterTheDependentVariableIsRefused() {
        val message = error(
            mapOf(
                "equation" to "dy/dx = 2y",
                "variable" to "y",
            ),
        )
        assertTrue(message, message.contains("cannot be y"))
    }

    // ------------------------------------------------------- malformed input

    @Test fun aVariableThatIsNotANameIsRefused() {
        for (bad in listOf("t+", "t t", "1t", "t.")) {
            val message = error(
                mapOf(
                    "equation" to "dy/dx = 2y",
                    "variable" to bad,
                ),
            )
            assertTrue(message, message.contains("not a variable name"))
        }
    }

    @Test fun anInitialValueThatIsNotANumberIsRefused() {
        val message = error(
            mapOf(
                "equation" to "dy/dx = 2y",
                "initialValue" to "not a number",
            ),
        )
        assertTrue(message, message.contains("initial value"))
        assertTrue(message, message.contains("not a number"))
    }

    @Test fun anInitialPointThatIsNotANumberIsRefused() {
        val message = error(
            mapOf(
                "equation" to "dy/dx = 2y",
                "initialPoint" to "?",
            ),
        )
        assertTrue(message, message.contains("initial point"))
        assertTrue(message, message.contains("not a number"))
    }

    @Test fun aNonFiniteInitialValueIsRefused() {
        for (bad in listOf("Infinity", "NaN")) {
            val message = error(
                mapOf(
                    "equation" to "dy/dx = 2y",
                    "initialValue" to bad,
                ),
            )
            assertTrue(message, message.contains("initial value"))
        }
    }
}

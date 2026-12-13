package com.calcsuite.ai.tool

import com.calcsuite.core.CalcResult
import com.calcsuite.data.ToolDestinations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch F (slice 25) Medium-pass tests: 25-F13..F18. Each test names the
 * finding it pins; before the fix the named behaviour was different.
 */
class AiMediumPassTest {

    private fun run(toolId: String, arguments: Map<String, String>) =
        AiToolExecutor.run(toolId, arguments)

    private fun headline(result: CalcResult<AiToolOutcome>): String {
        assertTrue(
            "expected Ok but was: " + (result as? CalcResult.Err)?.error?.message,
            result is CalcResult.Ok,
        )
        return (result as CalcResult.Ok).value.headline
    }

    private fun errorMessage(result: CalcResult<*>): String {
        assertTrue("expected Err but was Ok", result is CalcResult.Err)
        return (result as CalcResult.Err).error.message
    }

    // ------------------------------------------------------------ 25-F13

    @Test fun integralWithOnlyLowerBoundIsRefusedNotMadeIndefinite() {
        val result = run(
            "calculus.integral",
            mapOf("expression" to "x", "lowerBound" to "0"),
        )
        val message = errorMessage(result)
        assertTrue(
            "the missing bound must be named, was: $message",
            message.contains("upperBound"),
        )
    }

    @Test fun integralWithOnlyUpperBoundIsRefusedNotMadeIndefinite() {
        val result = run(
            "calculus.integral",
            mapOf("expression" to "x", "upperBound" to "1"),
        )
        assertTrue(errorMessage(result).contains("lowerBound"))
    }

    // ------------------------------------------------------------ 25-F14

    @Test fun aRightHandLimitUsesOnlyTheRightSide() {
        val text = headline(
            run(
                "calculus.limit",
                mapOf(
                    "expression" to "abs(x)/x", "variable" to "x",
                    "point" to "0", "side" to "right",
                ),
            ),
        )
        val value = text.toDoubleOrNull()
        assertTrue("right-hand limit of |x|/x at 0 is 1, was: $text", value != null && Math.abs(value - 1.0) < 1e-6)
    }

    @Test fun aLeftHandLimitUsesOnlyTheLeftSide() {
        val text = headline(
            run(
                "calculus.limit",
                mapOf(
                    "expression" to "abs(x)/x", "variable" to "x",
                    "point" to "0", "side" to "left",
                ),
            ),
        )
        val value = text.toDoubleOrNull()
        assertTrue("left-hand limit of |x|/x at 0 is -1, was: $text", value != null && Math.abs(value + 1.0) < 1e-6)
    }

    @Test fun anUnknownLimitSideIsRefused() {
        val result = run(
            "calculus.limit",
            mapOf(
                "expression" to "sin(x)/x", "variable" to "x",
                "point" to "0", "side" to "up",
            ),
        )
        assertTrue(errorMessage(result).contains("side"))
    }

    @Test fun theLimitSideOpensTheToolOnTheSameSide() {
        val destination = ToolDestinations.forAiTool(
            "calculus.limit",
            mapOf(
                "expression" to "abs(x)/x", "variable" to "x",
                "point" to "0", "side" to "right",
            ),
        )
        assertEquals("From right", destination?.values?.get("side"))
        assertEquals("0", destination?.values?.get("atPoint"))
    }

    // ------------------------------------------------------------ 25-F15

    @Test fun anUnknownArgumentNameIsRefusedByName() {
        val result = run(
            "calculus.integral",
            mapOf("expression" to "x^2", "lower" to "0", "upper" to "1"),
        )
        assertTrue(
            "the unknown name must be in the message, was: ${errorMessage(result)}",
            errorMessage(result).contains("lower"),
        )
    }

    @Test fun aNonNumberGivenForANumberArgumentIsRefusedInPrepare() {
        val spec = AiToolRegistry.byId("calculus.summation")!!
        val prepared = AiToolExecutor.prepare(
            spec,
            mapOf("expression" to "n", "from" to "abc", "to" to "10"),
        )
        val message = errorMessage(prepared)
        assertTrue("the field must be named, was: $message", message.contains("from"))
    }

    @Test fun aNonWholeNumberGivenForAnIntegerArgumentIsRefusedInPrepare() {
        val spec = AiToolRegistry.byId("calculus.taylor")!!
        val prepared = AiToolExecutor.prepare(
            spec,
            mapOf("expression" to "sin(x)", "order" to "five"),
        )
        assertTrue(errorMessage(prepared).contains("order"))
    }

    @Test fun aNonNameGivenForAVariableArgumentIsRefusedInPrepare() {
        val spec = AiToolRegistry.byId("calculus.derivative")!!
        val prepared = AiToolExecutor.prepare(
            spec,
            mapOf("expression" to "x^2", "variable" to "x y"),
        )
        assertTrue(errorMessage(prepared).contains("variable"))
    }

    @Test fun aMalformedFourierBoundIsRefusedInsteadOfInventingAnInterval() {
        val result = run(
            "advanced.fourier",
            mapOf("expression" to "sin(x)", "from" to "abc", "to" to "1"),
        )
        assertTrue(errorMessage(result).contains("from"))
    }

    // ------------------------------------------------------------ 25-F16

    @Test fun aLargeCombinationCountKeepsEveryDigit() {
        val text = headline(
            run("algebra.combinatorics", mapOf("n" to "100", "r" to "50")),
        )
        // C(100, 50) exactly; through Double the tail digits are wrong.
        assertTrue(
            "C(100,50) must be exact, was: $text",
            text.contains("100891344545564193334812497256"),
        )
    }

    @Test fun aLargeLinearRootKeepsEveryDigit() {
        val text = headline(
            run(
                "algebra.linear",
                mapOf(
                    "equation" to "x - 12345678901234567890 = 0",
                    "variable" to "x",
                ),
            ),
        )
        assertEquals("x = 12345678901234567890", text)
    }

    // ------------------------------------------------------------ 25-F17

    @Test fun aLinearHeadlineNamesTheSolvedForVariable() {
        val text = headline(
            run(
                "algebra.linear",
                mapOf("equation" to "2t + 4 = 10", "variable" to "t"),
            ),
        )
        assertEquals("t = 3", text)
    }

    @Test fun aQuadraticHeadlineNamesTheSolvedForVariable() {
        val text = headline(
            run(
                "algebra.quadratic",
                mapOf("equation" to "t^2 - 5t + 6 = 0", "variable" to "t"),
            ),
        )
        assertTrue("was: $text", text.contains("t = 2") && text.contains("t = 3"))
        assertFalse("was: $text", text.contains("x ="))
    }

    // ------------------------------------------------------------ 25-F18

    @Test fun theComplexToolChecksCauchyRiemannWhenAsked() {
        val text = headline(
            run(
                "advanced.complex",
                mapOf(
                    "expression" to "z^2", "point" to "1, 1",
                    "operation" to "cauchy_riemann",
                ),
            ),
        )
        assertTrue(
            "z^2 is holomorphic, so CR must hold, was: $text",
            text.contains("equations hold at"),
        )
    }

    @Test fun theComplexToolRefusesAnExpressionInAnotherVariable() {
        val result = run(
            "advanced.complex",
            mapOf("expression" to "x^2", "point" to "1, 1"),
        )
        assertTrue(
            "the message must say the variable must be z, was: ${errorMessage(result)}",
            errorMessage(result).contains("z"),
        )
    }

    @Test fun theComplexToolRefusesAnUnknownOperation() {
        val result = run(
            "advanced.complex",
            mapOf(
                "expression" to "z^2", "point" to "1, 1",
                "operation" to "derivative",
            ),
        )
        assertTrue(errorMessage(result).contains("operation"))
    }

    @Test fun theComplexToolStillEvaluatesByDefault() {
        val text = headline(
            run(
                "advanced.complex",
                mapOf("expression" to "z^2", "point" to "1, 1"),
            ),
        )
        // (1 + i)^2 = 2i.
        assertTrue("was: $text", text.contains("2") && text.contains("i"))
    }
}
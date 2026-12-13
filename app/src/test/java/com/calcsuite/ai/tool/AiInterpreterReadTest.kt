package com.calcsuite.ai.tool

import com.calcsuite.core.CalcResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch L (slice 25) Low-pass tests: 25-F31 (blank recognizedProblem is
 * synthesised from the arguments; toolId casing drift resolves to the
 * canonical registry id).
 */
class AiInterpreterReadTest {

    private fun read(reply: String): AiInterpretation {
        val result = AiInterpreter.read(reply)
        assertTrue(
            "expected Ok but was: " + (result as? CalcResult.Err)?.error?.message,
            result is CalcResult.Ok,
        )
        return (result as CalcResult.Ok).value
    }

    @Test fun blankRecognizedProblemIsSynthesisedFromTheArguments() {
        val interpretation = read(
            """{"status":"ready","recognizedProblem":"","toolId":"calculus.derivative","arguments":{"expression":"x^2","variable":"x"}}""",
        )
        assertTrue(interpretation.recognizedProblem.isNotBlank())
        assertTrue(interpretation.recognizedProblem.contains("x^2"))
        assertEquals("calculus.derivative", interpretation.toolId)
    }

    @Test fun blankProblemWithNoArgumentsIsRefused() {
        val result = AiInterpreter.read(
            """{"status":"ready","recognizedProblem":"  ","toolId":"calculus.derivative","arguments":{}}""",
        )
        assertTrue(result is CalcResult.Err)
        assertEquals(
            "The problem was not read.",
            (result as CalcResult.Err).error.message,
        )
    }

    @Test fun toolIdCasingDriftResolvesToTheCanonicalId() {
        val interpretation = read(
            """{"status":"ready","recognizedProblem":"differentiate x^2","toolId":"CALCULUS.DERIVATIVE","arguments":{"expression":"x^2"}}""",
        )
        assertEquals("calculus.derivative", interpretation.toolId)
    }
}

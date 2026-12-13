package com.calcsuite.ai.tool

import com.calcsuite.core.CalcResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batch L (slice 25) Low-pass tests: 25-F25 (unbounded ends render open)
 * and 25-F26 (a named variable that disagrees with the text is refused).
 */
class AiInequalityLowTest {

    private fun run(arguments: Map<String, String>) =
        AiToolExecutor.run("algebra.inequality", arguments)

    private fun headline(result: CalcResult<AiToolOutcome>): String {
        assertTrue(
            "expected Ok but was: " + (result as? CalcResult.Err)?.error?.message,
            result is CalcResult.Ok,
        )
        return (result as CalcResult.Ok).value.headline
    }

    @Test fun unboundedEndsRenderWithOpenBrackets() {
        // 25-F25: x < 3 used to render as [-∞, 3).
        assertEquals(
            "(\u2212\u221E, 3)",
            headline(run(mapOf("inequality" to "x < 3"))),
        )
        assertEquals(
            "[0, +\u221E)",
            headline(run(mapOf("inequality" to "x >= 0"))),
        )
    }

    @Test fun boundedClosedEndsKeepClosedBrackets() {
        assertEquals(
            "[0, 3]",
            headline(run(mapOf("inequality" to "0 <= x <= 3"))),
        )
    }

    @Test fun aNamedVariableThatDisagreesWithTheTextIsRefused() {
        // 25-F26: the model named t, but the inequality is in x.
        val result = run(mapOf("inequality" to "2x + 3 < 11", "variable" to "t"))
        assertTrue(result is CalcResult.Err)
        val message = (result as CalcResult.Err).error.message
        assertTrue(
            "the mismatch must be named, was: $message",
            message.contains("t") && message.contains("x"),
        )
    }

    @Test fun anOmittedVariableKeepsTheSolvedInAnswer() {
        // 25-F26: with no variable given (prepare fills the default x), a
        // problem in t still solves in t instead of being refused.
        val text = headline(run(mapOf("inequality" to "2t + 3 < 11")))
        assertTrue(text.contains("4"))
    }

    @Test fun aMatchingNamedVariableIsAccepted() {
        val text = headline(run(mapOf("inequality" to "2t + 3 < 11", "variable" to "t")))
        assertTrue(text.contains("4"))
    }
}

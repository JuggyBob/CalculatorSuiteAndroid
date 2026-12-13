package com.calcsuite.ai

import com.calcsuite.core.CalcResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 25-F24: provider replies whose content is an array of parts, and replies
 * with more than one text block, must be read in full instead of as empty.
 */
class AiContentParsingTest {

    private fun textOf(provider: AiProvider, reply: String): String {
        val parsed = AiClient(provider, "key", "model").parseResponse(reply)
        assertTrue(
            "expected a reply but was: " + (parsed as? CalcResult.Err)?.error?.message,
            parsed is CalcResult.Ok,
        )
        return (parsed as CalcResult.Ok).value.text
    }

    @Test fun openAiArrayContentPartsAreJoined() {
        val text = textOf(
            AiProvider.OPENAI,
            """{"choices":[{"message":{"content":[{"type":"text","text":"Hello "},{"type":"text","text":"world"}]}}]}""",
        )
        assertEquals("Hello world", text)
    }

    @Test fun anthropicTextBlocksAreAllJoined() {
        val text = textOf(
            AiProvider.ANTHROPIC,
            """{"content":[{"type":"thinking","thinking":"x"},{"type":"text","text":"Hello "},{"type":"text","text":"world"}]}""",
        )
        assertEquals("Hello world", text)
    }

    private fun errorOf(provider: AiProvider, reply: String): com.calcsuite.core.CalcResult.Err {
        val parsed = AiClient(provider, "key", "model").parseResponse(reply)
        assertTrue(
            "expected an error but was: " + (parsed as? CalcResult.Ok)?.value?.text,
            parsed is CalcResult.Err,
        )
        return parsed as CalcResult.Err
    }

    // 25-F30 (Low): each format's truncation signal maps to Overflow,
    // not a generic empty/unreadable reply.
    @Test fun anthropicMaxTokensIsReportedAsCutShort() {
        val err = errorOf(AiProvider.ANTHROPIC, """{"stop_reason":"max_tokens","content":[]}""")
        assertEquals(com.calcsuite.core.ErrorKind.Overflow, err.error.kind)
        assertTrue(err.error.message.contains("cut short"))
    }

    @Test fun geminiMaxTokensIsReportedAsCutShort() {
        val err = errorOf(AiProvider.GEMINI, """{"candidates":[{"finishReason":"MAX_TOKENS","content":{"parts":[]}}]}""")
        assertEquals(com.calcsuite.core.ErrorKind.Overflow, err.error.kind)
        assertTrue(err.error.message.contains("cut short"))
    }

    @Test fun openAiLengthWithPartialTextIsReportedAsCutShort() {
        val err = errorOf(AiProvider.OPENAI, """{"choices":[{"message":{"content":"partial"},"finish_reason":"length"}]}""")
        assertEquals(com.calcsuite.core.ErrorKind.Overflow, err.error.kind)
    }

    @Test fun geminiTextPartsAreAllJoined() {
        val text = textOf(
            AiProvider.GEMINI,
            """{"candidates":[{"content":{"parts":[{"text":"Hello "},{"text":"world"}]}}]}""",
        )
        assertEquals("Hello world", text)
    }
}
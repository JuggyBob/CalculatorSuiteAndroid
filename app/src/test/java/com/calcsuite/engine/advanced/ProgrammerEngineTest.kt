package com.calcsuite.engine.advanced

import com.calcsuite.core.CalcResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgrammerEngineTest {

    private fun evalOk(expression: String, radix: Int = 10, wordBits: Int = 64): ProgrammerEngine.Result {
        val result = ProgrammerEngine.evaluate(expression, radix, wordBits)
        assertTrue("expected Ok for '$expression' but was $result", result is CalcResult.Ok)
        return (result as CalcResult.Ok).value
    }

    private fun evalErrKey(expression: String, radix: Int = 10, wordBits: Int = 64): String {
        val result = ProgrammerEngine.evaluate(expression, radix, wordBits)
        assertTrue("expected Err for '$expression' but was $result", result is CalcResult.Err)
        return (result as CalcResult.Err).error.l10n?.key ?: "NOKEY"
    }

    @Test
    fun hexBitwiseAnd() {
        val result = evalOk("0xFF & 0x0F", radix = 16)
        assertEquals(15UL, result.pattern)
        assertEquals("F", result.render(16, uppercase = true))
        assertEquals(15L, result.signedDecimal)
    }

    @Test
    fun hexLettersWithoutPrefix() {
        assertEquals(255UL, evalOk("ff", radix = 16).pattern)
        assertEquals(255UL, evalOk("FF", radix = 16).pattern)
    }

    @Test
    fun wordWrapAt8Bits() {
        val result = evalOk("255 + 1", radix = 10, wordBits = 8)
        assertEquals(0UL, result.pattern)
        assertEquals(255UL, evalOk("0x1FF", radix = 16, wordBits = 8).pattern)
    }

    @Test
    fun precedenceIsProgrammerOrder() {
        // additive binds tighter than shift; & tighter than ^ tighter than |
        assertEquals(24UL, evalOk("1 + 2 << 3").pattern)
        assertEquals(8UL, evalOk("1 << 2 + 1").pattern)
        assertEquals(3UL, evalOk("1 | 2 & 3").pattern)
        assertEquals(0UL, evalOk("1 ^ 3 & 1").pattern)
        assertEquals(9UL, evalOk("(1 + 2) * 3").pattern)
    }

    @Test
    fun unaryOps() {
        assertEquals(255UL, evalOk("~0", wordBits = 8).pattern)
        assertEquals(255UL, evalOk("-1", wordBits = 8).pattern)
        assertEquals(-1L, evalOk("~0", wordBits = 8).signedDecimal)
    }

    @Test
    fun shifts() {
        assertEquals(16UL, evalOk("1 << 4").pattern)
        // logical: 0x80 >>> 1 == 0x40 in 8 bits
        assertEquals(64UL, evalOk("0x80 >>> 1", radix = 16, wordBits = 8).pattern)
        // arithmetic: -128 >> 1 == -64 -> pattern 0xC0
        assertEquals(192UL, evalOk("0x80 >> 1", radix = 16, wordBits = 8).pattern)
        // counts modulo word size: 65 mod 64 == 1
        assertEquals(2UL, evalOk("1 << 65").pattern)
    }

    @Test
    fun signedDivisionAndRemainder() {
        assertEquals(-3L, evalOk("-7 / 2").signedDecimal)
        assertEquals(-1L, evalOk("-7 % 2").signedDecimal)
        assertEquals("error_convert_programmer_division_by_zero", evalErrKey("1 / 0"))
        assertEquals("error_convert_programmer_division_by_zero", evalErrKey("1 % 0"))
    }

    @Test
    fun invalidDigitNamesBase() {
        assertEquals("error_convert_base_invalid_digit", evalErrKey("2", radix = 2))
        assertEquals("error_convert_base_invalid_digit", evalErrKey("G", radix = 16))
    }

    @Test
    fun prefixedLiteralsSwitchRadix() {
        assertEquals(26UL, evalOk("0b1010 + 0x10", radix = 10).pattern)
        assertEquals(15UL, evalOk("0o17", radix = 10).pattern)
    }

    @Test
    fun parseErrors() {
        assertEquals("error_convert_programmer_empty", evalErrKey("   "))
        assertEquals(
            "error_convert_programmer_invalid_expression",
            evalErrKey("(1 + 2"),
        )
        assertEquals(
            "error_convert_programmer_invalid_expression",
            evalErrKey("1 +"),
        )
        assertEquals(
            "error_convert_programmer_invalid_expression",
            evalErrKey("1 2"),
        )
    }

    @Test
    fun rendersInEveryBase() {
        val result = evalOk("255", radix = 10, wordBits = 16)
        assertEquals("1111 1111", result.render(2, groupBinary = true))
        assertEquals("377", result.render(8))
        assertEquals("255", result.unsignedDecimal)
        assertEquals("FF", result.render(16, uppercase = true))
        assertEquals(-1L, evalOk("0xFFFF", radix = 16, wordBits = 16).signedDecimal)
        assertEquals(65535UL, evalOk("0xFFFF", radix = 16, wordBits = 16).pattern)
    }
}
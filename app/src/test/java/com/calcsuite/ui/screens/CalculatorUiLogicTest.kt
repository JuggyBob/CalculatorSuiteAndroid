package com.calcsuite.ui.screens

import com.calcsuite.core.ErrorKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Pure tests for the display and motion seams used by [CalculatorPanel].
 * No Compose/Android runtime is needed, so these run on the JVM.
 */
class CalculatorUiLogicTest {

    @Test
    fun previewIsNormalizedBeforeItIsComparedWithTheExpression() {
        assertEquals("15", CalculatorUiLogic.plainPreview("≈ 15"))
        assertEquals("15", CalculatorUiLogic.plainPreview("  15  "))
        assertEquals("15", CalculatorUiLogic.plainPreview("≈  15 "))
        assertNull(CalculatorUiLogic.plainPreview(null))
        assertNull(CalculatorUiLogic.plainPreview("≈ "))
        assertNull(CalculatorUiLogic.plainPreview("   "))
    }

    @Test
    fun identicalPreviewIsSuppressedButACommittedAnswerAlwaysShows() {
        // Typing `2` must not render a second `2` directly below it.
        assertFalse(CalculatorUiLogic.showAnswer("2", null, "≈ 2"))
        assertFalse(CalculatorUiLogic.showAnswer("  root(16, 4)  ", null, "≈ root(16, 4)"))
        assertTrue(CalculatorUiLogic.showAnswer("2+3", null, "≈ 5"))
        assertTrue(CalculatorUiLogic.showAnswer("root(16, 4)", null, "≈ 2"))
        // `=` keeps its highlighted result even when it repeats the expression.
        assertTrue(CalculatorUiLogic.showAnswer("2", "2", "≈ 2"))
        assertTrue(CalculatorUiLogic.showAnswer("2+3", "≈ 5", null))
        // No preview and no answer: leave the row empty.
        assertFalse(CalculatorUiLogic.showAnswer("", null, null))
        assertFalse(CalculatorUiLogic.showAnswer("1+", null, null))
    }

    @Test
    fun ansInsertsLastAnswerEvenOnABlankField_18_6() {
        // The Ans key is labelled "Last answer": on a blank field (e.g. after
        // C, which deliberately keeps lastAnswer) it must insert that answer,
        // not a literal 0. With no previous answer it still inserts 0.
        assertEquals("42", CalculatorUiLogic.answerFor("42"))
        assertEquals("2", CalculatorUiLogic.answerFor("2"))
        assertEquals("0", CalculatorUiLogic.answerFor(null))
    }

    @Test
    fun repeatedEqualsDoesNotRecordHistoryAgain_18_17() {
        // First "=" records; a repeated "=" on the committed result does not.
        assertTrue(CalculatorUiLogic.shouldRecordHistory(false, null))
        assertFalse(CalculatorUiLogic.shouldRecordHistory(true, "≈ 1"))
        assertFalse(CalculatorUiLogic.shouldRecordHistory(true, "4"))
        // After an error (justEvaluated, nothing committed) a retry may record.
        assertTrue(CalculatorUiLogic.shouldRecordHistory(true, null))
    }

    @Test
    fun previewIsGatedAndBounded_18_14() {
        // No debounce: evaluation is off-main and cancellable, and the last
        // good preview is kept while the expression is incomplete (18-14).
        assertTrue(CalculatorUiLogic.shouldPreview("2+2", null))
        assertFalse(CalculatorUiLogic.shouldPreview("", null))
        assertFalse(CalculatorUiLogic.shouldPreview("2+2", "≈ 4"))
        assertFalse(
            CalculatorUiLogic.shouldPreview(
                "x".repeat(CalculatorUiLogic.PREVIEW_MAX_LENGTH + 1),
                null,
            ),
        )
    }

    @Test
    fun incompleteExpressionsKeepTheLastPreview() {
        // Trailing operator / open paren / exponent marker: still being typed,
        // so the panel keeps the last good preview instead of flickering it away.
        assertTrue("case '12+'", CalculatorUiLogic.isIncompleteExpression("12+"))
        assertTrue("case '12+3×'", CalculatorUiLogic.isIncompleteExpression("12+3×"))
        assertTrue("case 'sin('", CalculatorUiLogic.isIncompleteExpression("sin("))
        assertTrue("case '2.'", CalculatorUiLogic.isIncompleteExpression("2."))
        assertTrue("case '1e'", CalculatorUiLogic.isIncompleteExpression("1e"))
        assertFalse("case '12+34'", CalculatorUiLogic.isIncompleteExpression("12+34"))
        assertFalse("case '1÷0'", CalculatorUiLogic.isIncompleteExpression("1÷0"))
        assertFalse("case ''", CalculatorUiLogic.isIncompleteExpression(""))
        assertFalse("case 'sin(2)'", CalculatorUiLogic.isIncompleteExpression("sin(2)"))
    }

    @Test
    fun previewIsTaggedWithItsExpression() {
        // Exact match: shown. Stale snapshot against a new complete
        // expression: hidden (this flashed for a frame on every keystroke).
        assertEquals("15", CalculatorUiLogic.previewToShow("12+3", "12+3", "15"))
        assertEquals(null, CalculatorUiLogic.previewToShow("12+34", "12+3", "15"))
        // Incomplete current expression keeps the last good preview.
        assertEquals("15", CalculatorUiLogic.previewToShow("12+3+", "12+3", "15"))
        assertEquals("9", CalculatorUiLogic.previewToShow("9+", "9", "9"))
        assertEquals(null, CalculatorUiLogic.previewToShow("12+3", null, null))
        assertEquals(null, CalculatorUiLogic.previewToShow("12+3", "12+3", null))
    }

    @Test
    fun overflowPreviewShowsTooLarge() {
        assertEquals(
            "Too large",
            CalculatorUiLogic.overflowPreviewText(ErrorKind.Overflow, "Too large"),
        )
        assertEquals(
            null,
            CalculatorUiLogic.overflowPreviewText(ErrorKind.InvalidInput, "Too large"),
        )
        assertEquals(null, CalculatorUiLogic.overflowPreviewText(null, "Too large"))
    }

    @Test
    fun cheapSyncPreviewBoundaries() {
        assertTrue(CalculatorUiLogic.isCheapForSyncPreview("12+34"))
        assertTrue(CalculatorUiLogic.isCheapForSyncPreview("9".repeat(65)))
        assertFalse(CalculatorUiLogic.isCheapForSyncPreview("9".repeat(CalculatorUiLogic.PREVIEW_MAX_LENGTH + 1)))
        // Bounded power/factorial stay synchronous; chained or huge ones go async.
        assertTrue(CalculatorUiLogic.isCheapForSyncPreview("2^256"))
        assertTrue(CalculatorUiLogic.isCheapForSyncPreview("2^9999"))
        assertFalse(CalculatorUiLogic.isCheapForSyncPreview("2^10000"))
        assertFalse(CalculatorUiLogic.isCheapForSyncPreview("9^9^9"))
        assertTrue(CalculatorUiLogic.isCheapForSyncPreview("5!"))
        assertTrue(CalculatorUiLogic.isCheapForSyncPreview("100!"))
        assertFalse(CalculatorUiLogic.isCheapForSyncPreview("101!"))
        assertFalse(CalculatorUiLogic.isCheapForSyncPreview("(5+5)!"))
    }

    @Test
    fun memoryIsStoredBoundedAndRoundTrips_18_10() {
        assertEquals("42", CalculatorUiLogic.formatMemory(BigDecimal("42")))
        assertEquals("-5.5", CalculatorUiLogic.formatMemory(BigDecimal("-5.5")))
        // A 101-digit power stores in engineering form, tens of characters.
        val huge = BigDecimal("1" + "0".repeat(100))
        val stored = CalculatorUiLogic.formatMemory(huge)
        assertTrue(stored.length < 50)
        assertEquals(0, CalculatorUiLogic.parseMemory(stored)!!.compareTo(huge))
        // A long mantissa rounds to 34 significant digits rather than dumping.
        val longStored = CalculatorUiLogic.formatMemory(
            BigDecimal("123456789012345678901234567890123456789"),
        )
        assertTrue(longStored.length < 50)
        assertTrue(longStored.startsWith("123.4567890"))
    }

    @Test
    fun parseMemoryAcceptsEngineeringExponentsBeyondNumCap_18_10() {
        assertEquals(0, CalculatorUiLogic.parseMemory("1E+100")!!.compareTo(BigDecimal("1E+100")))
        assertEquals(0, CalculatorUiLogic.parseMemory(" 42 ")!!.compareTo(BigDecimal("42")))
        assertNull(CalculatorUiLogic.parseMemory("junk"))
        assertNull(CalculatorUiLogic.parseMemory(null))
    }

    @Test
    fun animationStateConstantsAreSharedByMotionAndDisplay() {
        assertEquals(260, CalculatorUiLogic.FX_ANIMATION_MS)
        assertTrue(CalculatorUiLogic.FX_ANIMATION_MS > 0)
        // fx motion is short enough to feel immediate.
        assertTrue(CalculatorUiLogic.FX_ANIMATION_MS <= 500)
        assertTrue(CalculatorUiLogic.DISPLAY_LIFT_DP > 0)
        assertTrue(CalculatorUiLogic.DISPLAY_GAP_DP > 0)
        // Every key stays above the 48 dp accessibility touch target.
        assertTrue(CalculatorUiLogic.KEY_HEIGHT_DP >= 48)
    }

    @Test
    fun fxGridDimensionsMatchTheKeymap() {
        assertEquals(3, CalculatorUiLogic.FX_ROWS)
        assertEquals(6, CalculatorUiLogic.FX_COLUMNS)
        assertEquals(
            CalculatorUiLogic.FX_ROWS * CalculatorUiLogic.FX_COLUMNS,
            CalculatorKeymap.allScientificKeys(false).size,
        )
    }

    @Test
    fun fxGateReservesSpaceForAllThreeRows() {
        // 50.dp keys + 2.dp row padding on each side, three times.
        assertEquals(162, CalculatorUiLogic.FX_TOTAL_HEIGHT_DP)
        assertTrue(
            "the gate must reserve at least one key height per fx row",
            CalculatorUiLogic.FX_TOTAL_HEIGHT_DP >=
                CalculatorUiLogic.FX_ROWS * CalculatorUiLogic.KEY_HEIGHT_DP,
        )
    }

    @Test
    fun shrinkToFitScaleIsOneWhenTheContentAlreadyFits() {
        assertEquals(1f, CalculatorUiLogic.fitFontScale(100, 200, 0.35f), 0.0001f)
        assertEquals(1f, CalculatorUiLogic.fitFontScale(200, 200, 0.35f), 0.0001f)
    }

    @Test
    fun shrinkToFitScaleMatchesTheWidthRatio() {
        // The 21-char worst-case result at precision 15 needs about this ratio
        // on a 360dp screen, and must land well above the legibility floor.
        assertEquals(0.5f, CalculatorUiLogic.fitFontScale(400, 200, 0.35f), 0.0001f)
        assertEquals(0.75f, CalculatorUiLogic.fitFontScale(400, 300, 0.35f), 0.0001f)
    }

    @Test
    fun shrinkToFitScaleNeverDropsBelowItsFloor() {
        assertEquals(0.35f, CalculatorUiLogic.fitFontScale(10_000, 100, 0.35f), 0.0001f)
        assertEquals(0.5f, CalculatorUiLogic.fitFontScale(10_000, 100, 0.5f), 0.0001f)
    }

    @Test
    fun shrinkToFitIgnoresDegenerateWidths() {
        assertEquals(1f, CalculatorUiLogic.fitFontScale(0, 200, 0.35f), 0.0001f)
        assertEquals(1f, CalculatorUiLogic.fitFontScale(200, 0, 0.35f), 0.0001f)
        assertEquals(1f, CalculatorUiLogic.fitFontScale(-5, 200, 0.35f), 0.0001f)
    }

    @Test
    fun lineAwareScaleUsesAllLinesBeforeShrinking() {
        // Capacity is 3 * 100px of intrinsic width, so 300px still fits full-size.
        assertEquals(1f, CalculatorUiLogic.fitFontScaleForLines(300, 100, 3, 0.45f), 0.0001f)
        assertEquals(0.5f, CalculatorUiLogic.fitFontScaleForLines(600, 100, 3, 0.45f), 0.0001f)
        assertEquals(0.45f, CalculatorUiLogic.fitFontScaleForLines(100_000, 100, 3, 0.45f), 0.0001f)
        assertEquals(1f, CalculatorUiLogic.fitFontScaleForLines(600, 100, 0, 0.45f), 0.0001f)
        assertEquals(1f, CalculatorUiLogic.fitFontScaleForLines(600, 0, 3, 0.45f), 0.0001f)
    }

    @Test
    fun shrinkFloorsStayInsideTheUnitRange() {
        listOf(
            CalculatorUiLogic.MIN_ANSWER_FONT_SCALE,
            CalculatorUiLogic.MIN_EXPRESSION_FONT_SCALE,
            CalculatorUiLogic.MIN_KEY_FONT_SCALE,
        ).forEach { floor ->
            assertTrue(floor > 0f && floor < 1f)
        }
        assertEquals(3, CalculatorUiLogic.EXPRESSION_MAX_LINES)
        assertTrue(CalculatorUiLogic.EXPRESSION_MEASURE_MIN_CHARS > 0)
    }
}

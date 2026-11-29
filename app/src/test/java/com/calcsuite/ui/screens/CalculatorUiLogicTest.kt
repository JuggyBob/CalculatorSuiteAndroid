package com.calcsuite.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun blankFieldAnsInsertsZeroEvenWhenAPreviousAnswerIsRemembered() {
        assertEquals("0", CalculatorUiLogic.answerFor("", "2", false))
        assertEquals("0", CalculatorUiLogic.answerFor("   ", "42", false))
        assertEquals("0", CalculatorUiLogic.answerFor("", null, false))
    }

    @Test
    fun ansKeepsItsExistingBehaviourOutsideTheBlankFieldCase() {
        // Continuation from a just-evaluated result still replaces everything.
        assertEquals("42", CalculatorUiLogic.answerFor("6×7", "42", true))
        // A non-blank expression inserts the literal answer at the caret.
        assertEquals("42", CalculatorUiLogic.answerFor("6×7", "42", false))
        assertEquals("0", CalculatorUiLogic.answerFor("1+", null, false))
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
}

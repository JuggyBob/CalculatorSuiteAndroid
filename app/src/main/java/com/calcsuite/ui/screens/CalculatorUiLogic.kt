package com.calcsuite.ui.screens

/**
 * Pure display-layout, answer-suppression and motion math for [CalculatorPanel].
 *
 * No Android/Compose types live here: the numbers that drive the animated
 * display, the "is this preview just a duplicate?" rule and the blank-field
 * `Ans` rule are asserted by JVM tests while the panel reads the very same
 * constants, so the tests cannot drift from the rendered UI.
 */
object CalculatorUiLogic {
    /** Duration of the fx rows' fade + expand + slide motion. */
    const val FX_ANIMATION_MS = 260

    /** Extra upward lift applied to the display while the fx rows are open. */
    const val DISPLAY_LIFT_DP = 8

    /** Breathing room between the display block and the memory row. */
    const val DISPLAY_GAP_DP = 12

    /** One height for every keypad key; 50 dp keeps the 48 dp touch target. */
    const val KEY_HEIGHT_DP = 50

    const val FX_ROWS = 3
    const val FX_COLUMNS = 6

    /**
     * Minimum height the fx gate reserves for all three rows: a key is
     * [KEY_HEIGHT_DP] tall and each key row adds 2.dp above and below it.
     * AnimatedVisibility sizes itself from its *largest direct child*, so the
     * rows must be wrapped in one Column of at least this height — three
     * sibling Rows would be stacked at (0,0) and only one row would be laid out.
     */
    const val FX_TOTAL_HEIGHT_DP = FX_ROWS * (KEY_HEIGHT_DP + 2 * 2)

    /** `"≈ 15"` to `"15"`; blank and null previews normalize to null. */
    fun plainPreview(preview: String?): String? =
        preview?.removePrefix("≈ ")?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * A preview that merely repeats the expression carries no information and
     * is hidden, so the display does not look duplicated. A committed answer
     * always shows (and is highlighted): `=` must keep its visible result.
     */
    fun showAnswer(expr: String, committed: String?, preview: String?): Boolean {
        if (committed != null) return true
        val value = plainPreview(preview) ?: return false
        return value != expr.trim()
    }

    /**
     * With an empty expression and no just-evaluated result, `Ans` inserts a
     * literal `0` even when a stale [lastAnswer] is still remembered.
     */
    fun answerFor(expression: String, lastAnswer: String?, justEvaluated: Boolean): String =
        if (expression.isBlank() && !justEvaluated) "0" else CalculatorKeyLogic.answerText(lastAnswer)
}

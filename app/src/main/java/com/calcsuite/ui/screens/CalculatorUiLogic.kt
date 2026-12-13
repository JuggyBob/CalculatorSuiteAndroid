package com.calcsuite.ui.screens

import com.calcsuite.core.ErrorKind
import com.calcsuite.core.Num
import java.math.BigDecimal
import java.math.MathContext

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

    /** Longest expression lines shown before the field scrolls to the caret. */
    const val EXPRESSION_MAX_LINES = 3

    /** Below this many characters the expression always renders at full size. */
    const val EXPRESSION_MEASURE_MIN_CHARS = 20

    /**
     * Floors for the shrink-to-fit scales below. A floor keeps the text
     * legible when the available width is extremely small; past the floor the
     * caller ellipsizes instead, which is still better than a hard clip.
     * The floors are relative to the nominal size, so at a system font scale
     * of 2.0 a 0.35 floor on the 32sp answer still renders at an effective
     * 22.4sp.
     */
    const val MIN_ANSWER_FONT_SCALE = 0.35f
    const val MIN_EXPRESSION_FONT_SCALE = 0.45f
    const val MIN_KEY_FONT_SCALE = 0.5f

    /**
     * Font scale in the range (minScale, 1] that makes contentWidthPx fit
     * availableWidthPx on a single line. Callers measure the real glyph
     * widths (system font scale and custom fonts included) with a text
     * measurer and pass the intrinsic width here, so this stays pure.
     */
    /**
     * Snaps a shrink-to-fit scale down to a 0.05 step (never below [floor]):
     * as a long number grows digit by digit the continuous ratio otherwise
     * pulses the font size every keystroke, which reads as flashing.
     */
    private fun quantizeScale(raw: Float, floor: Float): Float =
        maxOf(floor, (raw * 20f).toInt() / 20f).coerceAtMost(1f)
    fun fitFontScale(contentWidthPx: Int, availableWidthPx: Int, minScale: Float): Float {
        if (contentWidthPx <= 0 || availableWidthPx <= 0) return 1f
        if (contentWidthPx <= availableWidthPx) return 1f
        val floor = minScale.coerceIn(0f, 1f)
        return quantizeScale((availableWidthPx.toFloat() / contentWidthPx.toFloat()).coerceIn(floor, 1f), floor)
    }

    /**
     * Like fitFontScale, but the content may use up to maxLines lines:
     * the single-line intrinsic width is compared against
     * maxLines * availableWidthPx. Used for the wrapping expression field.
     */
    fun fitFontScaleForLines(
        contentWidthPx: Int,
        availableWidthPx: Int,
        maxLines: Int,
        minScale: Float,
    ): Float {
        if (contentWidthPx <= 0 || availableWidthPx <= 0 || maxLines <= 0) return 1f
        val capacityPx = availableWidthPx.toFloat() * maxLines.toFloat()
        if (contentWidthPx.toFloat() <= capacityPx) return 1f
        val floor = minScale.coerceIn(0f, 1f)
        return quantizeScale((capacityPx / contentWidthPx.toFloat()).coerceIn(floor, 1f), floor)
    }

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
     * 18-6: `Ans` inserts the last answer whenever one exists — including on
     * a blank field, where the key's "Last answer" label promises exactly
     * that (the old blank-field `0` rule is gone). With no previous answer
     * it still inserts a valid literal `0`.
     */
    fun answerFor(lastAnswer: String?): String = CalculatorKeyLogic.answerText(lastAnswer)

    /** 18-17: only the transition into a committed result records history. */
    fun shouldRecordHistory(justEvaluatedBefore: Boolean, committedBefore: String?): Boolean =
        !(justEvaluatedBefore && committedBefore != null)

    // 18-14: live-preview debounce and sanity bound. The panel waits this long
    // after the last edit, then evaluates off the composition thread; a
    // pathological (pasted) expression longer than the bound shows no preview
    // (`=` still evaluates it on demand).
    const val PREVIEW_MAX_LENGTH = 512

    fun shouldPreview(expr: String, committed: String?): Boolean =
        expr.isNotBlank() && committed == null && expr.length <= PREVIEW_MAX_LENGTH

    /**
     * Preview text for a failed evaluation: overflow errors (exponent or
     * result too large, huge factorial) show [tooLargeText] instead of
     * silently hiding the preview; every other error hides it.
     */
    fun overflowPreviewText(kind: ErrorKind?, tooLargeText: String): String? =
        if (kind == ErrorKind.Overflow) tooLargeText else null
    /**
     * The preview to display for [expr]: the snapshot computed for exactly
     * this expression, or — while the current expression is incomplete —
     * the last good one. A stale preview from a previous complete
     * expression is never shown against a new one (it flashed for a frame
     * on every keystroke when it was stored untagged).
     */
    fun previewToShow(expr: String, snapshotExpr: String?, snapshotValue: String?): String? {
        if (snapshotValue == null) return null
        return if (snapshotExpr == expr || isIncompleteExpression(expr)) snapshotValue else null
    }

    /**
     * True while [expr] ends mid-thought (trailing operator, open
     * parenthesis, decimal point, exponent marker): the last good preview
     * is kept on screen instead of flickering away between keystrokes.
     */
    fun isIncompleteExpression(expr: String): Boolean {
        val last = expr.trim().lastOrNull() ?: return false
        return last in "+-\u2212\u00d7\u00f7*/%^,.(" || last == 'e' || last == 'E'
    }

    /**
     * Expressions the preview may evaluate synchronously in composition:
     * everything up to the preview length cap, including bounded single
     * powers (exponent <= 9999, short base) and small factorials (operand
     * <= 100). Chained/huge powers and big factorials keep the off-thread
     * path so a pathological expression cannot jank typing at any length.
     */
    fun isCheapForSyncPreview(expr: String): Boolean {
        if (expr.length > PREVIEW_MAX_LENGTH) return false
        if (expr.contains('!')) {
            val operand = expr.substringBeforeLast('!').takeLastWhile { it.isDigit() }.toIntOrNull()
            if (operand == null || operand > 100) return false
        }
        if (expr.count { it == '^' } > 1) return false
        if (expr.contains('^')) {
            val exponent = expr.substringAfterLast('^').filter { it.isDigit() }.toIntOrNull()
            if (exponent == null || exponent > 9999 || expr.length > 64) return false
        }
        return true
    }

    // 18-10: memory is stored bounded. Values are rounded to this many
    // significant digits and rendered with Num.formatForCopy (engineering
    // form for extremes), so M+ of e.g. 9999! stores ~40 characters instead
    // of a ~35k-digit plain string in saveable state and in the expression.
    const val MEMORY_MAX_SIGNIFICANT_DIGITS = 34

    fun formatMemory(value: BigDecimal): String =
        Num.formatForCopy(value.round(MathContext(MEMORY_MAX_SIGNIFICANT_DIGITS)))

    /**
     * Parses a stored memory / copy string back to a value. Unlike
     * Num.parseOrNull this accepts engineering exponents beyond ±10000
     * (e.g. a stored 1E+35659), which BigDecimal's own parser handles.
     */
    fun parseMemory(raw: String?): BigDecimal? = raw?.trim()?.toBigDecimalOrNull()
}

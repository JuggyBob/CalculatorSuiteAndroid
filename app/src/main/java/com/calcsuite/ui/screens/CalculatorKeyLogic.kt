package com.calcsuite.ui.screens

/**
 * Pure keypad data and insertion logic shared by [CalculatorPanel] and JVM
 * tests. No Android/Compose types live here: [CalculatorPanel] only maps these
 * descriptions onto buttons and applies the returned [Edit] to a
 * `TextFieldValue`.
 */

enum class KeyKind { Digit, Operator, Function, Equals, Utility }

data class CalcKey(
    /** Stable across the 1st/2nd layer flip, so tests never match a changing label. */
    val id: String,
    val label: String,
    val insert: String = "",
    val kind: KeyKind = KeyKind.Digit,
    val action: String? = null,
    /** True for the n-th root key, whose long press opens the index dialog. */
    val longPress: Boolean = false,
)

object CalculatorKeymap {

    private fun key(
        id: String,
        label: String,
        insert: String = "",
        kind: KeyKind = KeyKind.Function,
        action: String? = null,
        longPress: Boolean = false,
    ): CalcKey = CalcKey(id, label, insert, kind, action, longPress)

    /**
     * The three fx rows shown between the memory row and the digit pad.
     *
     * Source of truth is the pre-calculator-presets backup: its 5+5+5 fx keys
     * plus the `2nd` / `(` / `)` utility row are all still here — 18 IDs, no
     * removals. The four groups were only rearranged into a clean 3x6 grid:
     * row 0 = sin/cos/tan + 2nd/(/), row 1 = pi/e/x²/xʸ/ln/log,
     * row 2 = √/x⁻¹/ⁿ√/Ans/n!/mod. Every row has six equal keys in both layers;
     * the toggle and parentheses are ordinary keys, not a wide utility row.
     * IDs stay fixed across the layer flip; only labels and inserts change.
     */
    fun scientificRows(second: Boolean): List<List<CalcKey>> = listOf(
        listOf(
            key("sin", if (second) "sin⁻¹" else "sin", if (second) "asin(" else "sin("),
            key("cos", if (second) "cos⁻¹" else "cos", if (second) "acos(" else "cos("),
            key("tan", if (second) "tan⁻¹" else "tan", if (second) "atan(" else "tan("),
            key("second", if (second) "1st" else "2nd", kind = KeyKind.Utility, action = "second"),
            key("paren_left", "(", "("),
            key("paren_right", ")", ")"),
        ),
        listOf(
            key("pi", "π", "π"),
            key("e", "e", "e"),
            key("x2", if (second) "x³" else "x²", if (second) "^3" else "^2"),
            key("xy", "xʸ", "^"),
            key("ln", if (second) "eˣ" else "ln", if (second) "exp(" else "ln("),
            key("log", if (second) "10ˣ" else "log", if (second) "10^(" else "log("),
        ),
        listOf(
            key("sqrt", if (second) "∛" else "√", if (second) "cbrt(" else "sqrt("),
            key("inverse", "x⁻¹", "^(-1)"),
            key("root", "ⁿ√", "root(", action = "root", longPress = true),
            key("ans", "Ans", action = "ans"),
            key("fact", "n!", "!"),
            key("mod", "mod", " mod "),
        ),
    )

    fun allScientificKeys(second: Boolean): List<CalcKey> =
        scientificRows(second).flatten()

    fun basicRows(decimalLabel: String): List<List<CalcKey>> = listOf(
        listOf(
            key("clear", "C", kind = KeyKind.Utility, action = "clear"),
            key("backspace", "⌫", kind = KeyKind.Utility, action = "backspace"),
            key("percent", "%", "%", KeyKind.Utility),
            key("divide", "÷", "÷", KeyKind.Operator),
        ),
        listOf(key("7", "7", "7"), key("8", "8", "8"), key("9", "9", "9"), key("multiply", "×", "×", KeyKind.Operator)),
        listOf(key("4", "4", "4"), key("5", "5", "5"), key("6", "6", "6"), key("subtract", "−", "−", KeyKind.Operator)),
        listOf(key("1", "1", "1"), key("2", "2", "2"), key("3", "3", "3"), key("add", "+", "+", KeyKind.Operator)),
        listOf(
            key("sign", "±", kind = KeyKind.Utility, action = "sign"),
            key("0", "0", "0"),
            key("decimal", decimalLabel, ".", KeyKind.Digit, action = "decimal"),
            key("equals", "=", kind = KeyKind.Equals, action = "equals"),
        ),
    )
}

object CalculatorKeyLogic {

    /** Text plus the caret position after an insertion. */
    data class Edit(val text: String, val caret: Int)

    const val ROOT_PREFIX = "root("
    const val ROOT_DEFAULT_INDEX = 3
    const val ROOT_INDEX_MIN = 2
    const val ROOT_INDEX_MAX = 64

    /**
     * Inserts [snippet] over the current selection and places the caret
     * [caretInSnippet] characters into the snippet. Out-of-range values are
     * clamped so the caret can never point outside the resulting text.
     */
    fun insert(text: String, start: Int, end: Int, snippet: String, caretInSnippet: Int = snippet.length): Edit {
        val from = start.coerceIn(0, text.length)
        val to = end.coerceIn(from, text.length)
        val result = text.substring(0, from) + snippet + text.substring(to)
        return Edit(result, from + caretInSnippet.coerceIn(0, snippet.length))
    }

    /**
     * Continues typing at a single caret position, with no selection to
     * replace. Keypad keys must use this instead of concatenating at the end:
     * the root dialog deliberately leaves the caret after `(`, so typing `16`
     * into `root(, 4)` has to produce `root(16, 4)`, not `root(, 4)16`.
     */
    fun insertAtCaret(text: String, caret: Int, snippet: String): Edit {
        val position = caret.coerceIn(0, text.length)
        return insert(text, position, position, snippet)
    }

    /** Tap: `root(` with the caret at the end. Long press: `root(, n)` with the caret after `(`. */
    fun root(text: String, start: Int, end: Int, index: Int?): Edit {
        val snippet = if (index == null) ROOT_PREFIX else "$ROOT_PREFIX, $index)"
        return insert(text, start, end, snippet, ROOT_PREFIX.length)
    }

    fun rootIndexSnippet(index: Int): String = "$ROOT_PREFIX, $index)"

    fun parseRootIndex(raw: String): Int? =
        raw.trim().toIntOrNull()?.takeIf { it in ROOT_INDEX_MIN..ROOT_INDEX_MAX }

    /** No previous result yet: the key still inserts a valid literal. */
    fun answerText(lastAnswer: String?): String = lastAnswer ?: "0"

    /**
     * After "=" the whole expression is replaced by the answer, matching the
     * existing "next input continues from the result" rule. Otherwise the
     * literal answer is inserted at the caret (no `ans` token is produced).
     */
    fun answer(text: String, start: Int, end: Int, answer: String, replaceAll: Boolean): Edit =
        if (replaceAll) Edit(answer, answer.length) else insert(text, start, end, answer)

    /** The host argument is the initial value; the panel then owns the toggle. */
    fun initialScientificVisible(hostScientific: Boolean): Boolean = hostScientific

    fun toggleScientific(current: Boolean): Boolean = !current
}

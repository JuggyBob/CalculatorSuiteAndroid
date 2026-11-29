package com.calcsuite.ui.screens

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure tests for the keypad model: layout, fx state and caret-safe insertion. */
class CalculatorKeyLogicTest {

    @Test
    fun exactlyOneParenthesisPairIsShownInEitherLayer() {
        listOf(false, true).forEach { second ->
            val rows = CalculatorKeymap.scientificRows(second)
            val keys = rows.flatten()
            assertEquals(1, keys.count { it.id == "paren_left" })
            assertEquals(1, keys.count { it.id == "paren_right" })
            assertEquals(1, keys.count { it.label == "(" })
            assertEquals(1, keys.count { it.label == ")" })
            // The pair now lives at the end of the first fx row, next to the
            // layer toggle. No other row may duplicate either parenthesis.
            assertEquals(
                listOf("second", "paren_left", "paren_right"),
                rows[0].takeLast(3).map { it.id },
            )
            assertTrue(rows[1].none { it.label == "(" || it.label == ")" })
            assertTrue(rows[2].none { it.label == "(" || it.label == ")" })
        }
    }

    @Test
    fun rootAndAnsReplaceTheDuplicateParentheses() {
        val row = CalculatorKeymap.scientificRows(false)[2]
        assertEquals(listOf("sqrt", "inverse", "root", "ans", "fact", "mod"), row.map { it.id })
        val root = row.first { it.id == "root" }
        assertEquals("ⁿ√", root.label)
        assertEquals("root(", root.insert)
        assertTrue(root.longPress)
        val ans = row.first { it.id == "ans" }
        assertEquals("Ans", ans.label)
        assertEquals("ans", ans.action)
        assertEquals("", ans.insert)
    }

    @Test
    fun layerFlippingKeysKeepStableIds() {
        val first = CalculatorKeymap.allScientificKeys(false)
        val second = CalculatorKeymap.allScientificKeys(true)
        assertEquals(first.map { it.id }, second.map { it.id })
        assertEquals("sin", first.first { it.id == "sin" }.label)
        assertEquals("sin⁻¹", second.first { it.id == "sin" }.label)
        assertEquals("asin(", second.first { it.id == "sin" }.insert)
    }

    @Test
    fun fxToggleStartsFromTheHostAndFlips() {
        assertFalse(CalculatorKeyLogic.initialScientificVisible(false))
        assertTrue(CalculatorKeyLogic.initialScientificVisible(true))
        assertTrue(CalculatorKeyLogic.toggleScientific(false))
        assertFalse(CalculatorKeyLogic.toggleScientific(true))
    }

    @Test
    fun rootTapInsertsPrefixAtTheCaret() {
        val edit = CalculatorKeyLogic.root("2+", 2, 2, null)
        assertEquals("2+root(", edit.text)
        assertEquals(7, edit.caret)
        assertEquals(edit.text.length, edit.caret)
    }

    @Test
    fun rootDialogInsertsTemplateWithCaretAfterTheOpeningParen() {
        val edit = CalculatorKeyLogic.root("", 0, 0, 5)
        assertEquals("root(, 5)", edit.text)
        assertEquals(5, edit.caret)
        assertEquals('(', edit.text[edit.caret - 1])
        assertEquals(", 5)", edit.text.substring(edit.caret))

        val intoExpression = CalculatorKeyLogic.root("1+", 2, 2, 3)
        assertEquals("1+root(, 3)", intoExpression.text)
        assertEquals(7, intoExpression.caret)
    }

    @Test
    fun typingAfterTheRootTemplateInsertsAtTheSelectionNotAtTheEnd() {
        // Device D1: the template was correct but digit keys concatenated at
        // the end, giving `root(, 4)16` instead of `root(16, 4)`.
        var edit = CalculatorKeyLogic.root("", 0, 0, 4)
        assertEquals("root(, 4)", edit.text)
        assertEquals(5, edit.caret)

        edit = CalculatorKeyLogic.insertAtCaret(edit.text, edit.caret, "1")
        edit = CalculatorKeyLogic.insertAtCaret(edit.text, edit.caret, "6")

        assertEquals("root(16, 4)", edit.text)
        assertEquals(7, edit.caret)
        assertEquals("root(16", edit.text.substring(0, edit.caret))
        assertEquals(", 4)", edit.text.substring(edit.caret))

        // Same value the panel hands to BasicTextField: a collapsed selection
        // immediately after '(' rather than at the end of the template.
        val field = TextFieldValue(edit.text, TextRange(edit.caret))
        assertEquals(TextRange(7), field.selection)
        assertEquals('(', field.text[4])
        assertEquals(", 4)", field.text.substring(field.selection.start))
    }

    @Test
    fun rootIndexIsValidated() {
        assertEquals(2, CalculatorKeyLogic.parseRootIndex("2"))
        assertEquals(3, CalculatorKeyLogic.parseRootIndex(" 3 "))
        assertEquals(64, CalculatorKeyLogic.parseRootIndex("64"))
        assertEquals(null, CalculatorKeyLogic.parseRootIndex(""))
        assertEquals(null, CalculatorKeyLogic.parseRootIndex("1"))
        assertEquals(null, CalculatorKeyLogic.parseRootIndex("65"))
        assertEquals(null, CalculatorKeyLogic.parseRootIndex("3.5"))
        assertEquals(null, CalculatorKeyLogic.parseRootIndex("abc"))
        assertEquals("root(, 4)", CalculatorKeyLogic.rootIndexSnippet(4))
    }

    @Test
    fun answerInsertsALiteralResultAndNeverAnAnsToken() {
        assertEquals("0", CalculatorKeyLogic.answerText(null))
        assertEquals("42", CalculatorKeyLogic.answerText("42"))

        val inserted = CalculatorKeyLogic.answer("6×7", 3, 3, "42", replaceAll = false)
        assertEquals("6×742", inserted.text)
        assertEquals(5, inserted.caret)
        assertFalse(inserted.text.contains("ans"))

        val atStart = CalculatorKeyLogic.answer("6×7", 0, 0, "42", replaceAll = false)
        assertEquals("426×7", atStart.text)
        assertEquals(2, atStart.caret)

        val afterEquals = CalculatorKeyLogic.answer("6×7", 3, 3, "42", replaceAll = true)
        assertEquals("42", afterEquals.text)
        assertEquals(2, afterEquals.caret)

        val replacingSelection = CalculatorKeyLogic.insert("16", 0, 2, "0")
        assertEquals("0", replacingSelection.text)
        assertEquals(1, replacingSelection.caret)
    }

    @Test
    fun allKeysHaveStableTestTagIds() {
        listOf(false, true).forEach { second ->
            val fx = CalculatorKeymap.allScientificKeys(second)
            assertEquals(18, fx.size)
            val ids = fx + CalculatorKeymap.basicRows(",").flatten()
            assertEquals(ids.size, ids.map { it.id }.toSet().size)
            ids.forEach { assertNotNull(it.id) }
        }
    }

    @Test
    fun fxIsThreeRowsOfSixInBothLayersWithNoWideToggle() {
        val expectedIds = setOf(
            "sin", "cos", "tan", "second", "paren_left", "paren_right",
            "pi", "e", "x2", "xy", "ln", "log",
            "sqrt", "inverse", "root", "ans", "fact", "mod",
        )
        listOf(false, true).forEach { second ->
            val rows = CalculatorKeymap.scientificRows(second)
            assertEquals(CalculatorUiLogic.FX_ROWS, rows.size)
            rows.forEach { assertEquals(CalculatorUiLogic.FX_COLUMNS, it.size) }
            val keys = rows.flatten()
            assertEquals(expectedIds, keys.map { it.id }.toSet())
            assertEquals(expectedIds.size, keys.size)
            // The toggle and parentheses are ordinary keys in row 1, never a
            // separate weight(2f) utility row.
            assertEquals("second", rows[0][3].id)
            assertNotNull(rows[0][3].action)
            assertEquals("second", rows[0][3].action)
        }
    }

    @Test
    fun layerFlipKeepsEveryKeyInTheSameGridPosition() {
        val first = CalculatorKeymap.scientificRows(false)
        val second = CalculatorKeymap.scientificRows(true)
        assertEquals(first.map { it.map { key -> key.id } }, second.map { it.map { key -> key.id } })
        // Labels/inserts flip, but no function is added or removed.
        assertEquals("2nd", first[0][3].label)
        assertEquals("1st", second[0][3].label)
        assertEquals("sin(", first[0][0].insert)
        assertEquals("asin(", second[0][0].insert)
        assertEquals("x²", first[1][2].label)
        assertEquals("x³", second[1][2].label)
        assertEquals("ln(", first[1][4].insert)
        assertEquals("exp(", second[1][4].insert)
        assertEquals("√", first[2][0].label)
        assertEquals("∛", second[2][0].label)
        assertEquals("Ans", first[2][3].label)
        assertEquals("Ans", second[2][3].label)
    }
}

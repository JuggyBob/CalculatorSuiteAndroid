package com.calcsuite.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Source-seam guards for the calculator UI fixes. These are pure JVM tests:
 * they read the real Kotlin/XML sources so the structural decisions (full-width
 * field, animated fx gate, one explainer card, keypad grid, parity strings)
 * cannot silently regress while the pure logic tests stay green.
 */
class CalculatorUiSeamTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private fun resRoot(): File {
        val inModule = File("src/main/res")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res")
    }

    private fun screens(name: String): String = File(sourceRoot(), "ui/screens/$name").readText()

    @Test
    fun displayFieldIsFullWidthRightAlignedAndTagged() {
        val source = screens("CalculatorPanel.kt")
        assertTrue("the inner text node must fill the field", source.contains("inner(Modifier.fillMaxWidth())"))
        assertTrue("expression field tag", source.contains("calc_expr_field"))
        assertTrue("answer tag", source.contains("calc_answer"))
        assertTrue("error tag", source.contains("calc_error"))
        assertTrue("larger expression type", source.contains("MaterialTheme.typography.headlineMedium.fontSize"))
        assertTrue("larger answer type", source.contains("MaterialTheme.typography.headlineLarge.fontSize"))
        assertTrue("duplicate suppression seam", source.contains("CalculatorUiLogic.showAnswer("))
        assertTrue("`=` only recolours the answer text", source.contains("val answerColor = if (committed != null)"))
        assertFalse("no flashy `=` highlight state may remain", source.contains("answerFlash"))
        assertTrue("Ans blank-field seam", source.contains("CalculatorUiLogic.answerFor("))
    }

    @Test
    fun weightSpacerSitsAboveTheDisplayAndBelowTheToolbar() {
        val source = screens("CalculatorPanel.kt")
        val spacer = source.indexOf("Spacer(Modifier.weight(1f))")
        val field = source.indexOf("calc_expr_field")
        assertTrue("flexible spacer missing", spacer >= 0)
        assertTrue("expression field missing", field >= 0)
        assertTrue(
            "the spacer must absorb slack above the display, not below it",
            spacer < field,
        )
        assertTrue("display/memory gap", source.contains("CalculatorUiLogic.DISPLAY_GAP_DP.dp"))
    }

    @Test
    fun fxRowsUseOneAnimatedGateWithA260MsSpec() {
        val source = screens("CalculatorPanel.kt")
        assertTrue("AnimatedVisibility gate missing", source.contains("AnimatedVisibility("))
        assertFalse("the abrupt if gate is still present", source.contains("if (sciVisible) {"))
        for (motion in listOf("fadeIn(", "fadeOut(", "expandVertically(", "shrinkVertically(", "slideInVertically(", "slideOutVertically(")) {
            assertTrue("missing fx motion $motion", source.contains(motion))
        }
        assertTrue("fx motion must share the pure duration", source.contains("CalculatorUiLogic.FX_ANIMATION_MS"))
        assertTrue("display lift is animated", source.contains("animateDpAsState("))
    }

    @Test
    fun keypadHasNoWideSecondKeyAndNoMixedHeights() {
        val source = screens("CalculatorPanel.kt")
        assertFalse("2nd was given a double-width weight", source.contains("if (key.id == \"second\") 2f"))
        assertTrue("keys share one weight", source.contains("Modifier.weight(1f)"))
        assertTrue("keys share one height", source.contains("CalculatorUiLogic.KEY_HEIGHT_DP.dp"))
        assertTrue("fx rows are addressable", source.contains("calc_fx_row_"))
        val keymap = screens("CalculatorKeyLogic.kt")
        assertFalse("the old wide utility row is still emitted", keymap.contains("utilityRow("))
        assertTrue("Ans description is now used", source.contains("R.string.calc_ans_cd"))
    }

    @Test
    fun scientificHelpIsOneExplainerCardUsingScientificText() {
        val source = screens("ScientificScreen.kt")
        assertTrue("ExplainerCard missing", source.contains("ExplainerCard("))
        assertFalse("old sibling accordions remain", source.contains("ExpandablePanel("))
        assertEquals(
            "expected exactly three help entries, not duplicated accordions",
            3,
            Regex("ExplainerEntry\\(").findAll(source).count(),
        )
        assertTrue(source.contains("ScientificText.description"))
        assertTrue(source.contains("ScientificText.operatorUsage"))
        assertTrue(source.contains("ScientificText.operatorMeaning"))
        assertTrue("help card tag", source.contains("sci_help_card"))
    }

    @Test
    fun newLabelExistsAsEnglishFallbackInAllSevenCalculatorResourceFiles() {
        val locales = listOf("values", "values-de", "values-fr", "values-it", "values-ja", "values-ru", "values-zh")
        locales.forEach { locale ->
            val file = File(resRoot(), "$locale/strings_calculator.xml")
            assertTrue("missing ${file.path}", file.isFile)
            assertTrue(
                "$locale missing calc_answer_cd fallback",
                file.readText().contains("name=\"calc_answer_cd\""),
            )
        }
    }

    @Test
    fun expressionNodeIsEndAnchoredAtTheAnswerEdge() {
        val source = screens("CalculatorPanel.kt")
        val decoration = source.indexOf("decorationBox = { innerTextField ->")
        // The framework node is content-sized, so a fillMaxWidth Box is not enough:
        // the seam must both force it to measure at the full width and end-anchor it.
        assertTrue(
            "the inner text node must be measured at the full box width",
            source.contains("constraints.copy(minWidth = constraints.maxWidth)", true),
        )
        assertTrue(
            "the forced-width node must be laid out at the box width",
            source.contains("layout(constraints.maxWidth, placeable.height)"),
        )
        assertTrue(
            "the inner text node itself must be end-anchored",
            source.contains("Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd)", true),
        )
        val inset = source.indexOf(".padding(horizontal = 8.dp)", decoration)
        val place = source.indexOf("inner(Modifier.fillMaxWidth())", decoration)
        assertTrue(
            "the expression box must share the answer's 8.dp end inset so both glyph edges stop at the same x",
            inset >= 0 && place >= 0 && inset < place,
        )
        val field = source.indexOf("calc_expr_field")
        val fieldModifier = source.substring(source.lastIndexOf("modifier = Modifier", field), field)
        assertTrue("expression field must fill the width", fieldModifier.contains(".fillMaxWidth()"))
        assertFalse(
            "no fixed-width constraint may reintroduce the left-anchored box",
            fieldModifier.contains("widthIn(") || fieldModifier.contains(".width("),
        )
        assertTrue("text must stay right-aligned", source.contains("textAlign = TextAlign.End"))
        assertTrue("long expressions wrap inside the box instead of stretching it", source.contains("maxLines = 3"))
        assertTrue(
            "the answer box uses the same end inset",
            source.contains(".padding(horizontal = 8.dp, vertical = 2.dp)"),
        )
    }

    @Test
    fun scientificScreenUsesTheSharedEndAlignedField() {
        val sci = screens("ScientificScreen.kt")
        assertTrue("scientific screen must use the shared panel", sci.contains("CalculatorPanel("))
        assertFalse("scientific screen must not declare its own expression field", sci.contains("BasicTextField("))
        assertTrue(
            "the scientific host must document the shared full-width, end-anchored field",
            sci.contains("end-anchored in a full-width box"),
        )
        assertTrue(
            "the shared field must carry the full-width, end-anchoring seam",
            screens("CalculatorPanel.kt").contains("constraints.copy(minWidth = constraints.maxWidth)", true),
        )
    }

    @Test
    fun equalsOnlyRecoloursTextWithNoFlashScaleOrOffset() {
        val source = screens("CalculatorPanel.kt")
        for (gone in listOf("answerFlash", "calcAnswerFlash", "animateColorAsState(", "ANSWER_FLASH_MS", "flashColor")) {
            assertFalse("`=` must not animate a flash: $gone", source.contains(gone))
        }
        val answer = source.substring(source.indexOf("val answerColor"))
        assertFalse("no background flash behind the answer", answer.contains(".background(flashColor"))
        assertFalse("no scale/offset animation on the answer", answer.contains("scale(") || answer.contains("offset("))
        assertTrue("committed answer uses the highlight colour", source.contains("val answerColor = if (committed != null)"))
        assertTrue("fx motion is kept", source.contains("slideInVertically(") && source.contains("expandVertically("))
    }

    @Test
    fun everyOriginalFxKeyIsRestoredFromThePrePresetsBackup() {
        val backup = File(
            "A:/Projects/Archive/Backups/CalcSuite/" +
                "CalcSuite-pre-calculator-presets-explanations-20261129-20261129-110048/" +
                "app/src/main/java/com/calcsuite/ui/screens/CalculatorKeyLogic.kt",
        )
        assertTrue("backup source of truth missing: ${backup.path}", backup.isFile)
        val text = backup.readText()
        val fxSource = text.substring(
            text.indexOf("fun scientificRows"),
            text.indexOf("fun basicRows"),
        )
        // The backup's 18 fx keys: 5+5+5 in three rows plus the 2nd / ( / ) utility row.
        val originalIds = Regex("key\\(\"([a-z0-9_]+)\"")
            .findAll(fxSource)
            .map { it.groupValues[1] }
            .toSet()
        assertEquals(18, originalIds.size)
        listOf(false, true).forEach { second ->
            val current = CalculatorKeymap.allScientificKeys(second).map { it.id }.toSet()
            assertEquals("$second layer must contain every original fx key", originalIds, current)
        }
        val rows = CalculatorKeymap.scientificRows(false)
        assertEquals(CalculatorUiLogic.FX_ROWS, rows.size)
        rows.forEach { assertEquals(CalculatorUiLogic.FX_COLUMNS, it.size) }
        assertTrue(
            "the panel must render every fx row inside the animated gate",
            screens("CalculatorPanel.kt").contains("scientificRows.forEachIndexed"),
        )
    }

    @Test
    fun animatedFxGateHasOneColumnChildReservingAllThreeRows() {
        val source = screens("CalculatorPanel.kt")
        val gate = source.indexOf("AnimatedVisibility(")
        val loop = source.indexOf("scientificRows.forEachIndexed")
        assertTrue("animated fx gate missing", gate >= 0)
        assertTrue("fx row loop missing", loop >= 0)
        assertTrue("fx rows must be emitted inside the gate", loop > gate)
        // AnimatedVisibility measures its largest direct child and places every
        // direct child at (0,0). Three sibling Rows would overlap into one row.
        val wrapper = source.indexOf("Column(", gate)
        assertTrue("the fx rows need a single Column wrapper", wrapper >= 0 && wrapper < loop)
        val reserve = source.indexOf("heightIn(min = CalculatorUiLogic.FX_TOTAL_HEIGHT_DP.dp)")
        assertTrue("the wrapper must reserve all three rows", reserve >= 0 && reserve < loop)
        assertTrue("fx rows tag", source.contains("calc_fx_rows"))
        assertTrue("fx row indices remain addressable", source.contains("calc_fx_row_\$index"))
        // Motion and bottom anchoring are preserved.
        assertTrue("expand motion kept", source.contains("expandVertically("))
        assertTrue("slide motion kept", source.contains("slideInVertically("))
        assertTrue("spacer still above the display", source.indexOf("Spacer(Modifier.weight(1f))") < source.indexOf("calc_expr_field"))
    }
}

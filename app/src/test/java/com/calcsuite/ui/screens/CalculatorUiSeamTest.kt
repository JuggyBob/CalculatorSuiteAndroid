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
    fun statusChipDoesNotConsumeTheToolbarRow() {
        // Device regression (18-8 follow-up): widthIn(min) on the Surface plus
        // a fillMaxWidth content Box let the DEG/RAD chip expand to the full
        // toolbar width, pushing the History and fx controls offscreen.
        val source = screens("CalculatorPanel.kt")
        val start = source.indexOf("private fun StatusChip(")
        assertTrue("StatusChip missing", start >= 0)
        val nextFn = source.indexOf("\nprivate fun ", start + 10)
        val body = source.substring(start, if (nextFn < 0) source.length else nextFn)
        assertTrue("chip keeps its 64.dp minimum width", body.contains(".widthIn(min = 64.dp)"))
        assertFalse(
            "chip content must not fill the available width",
            body.contains(".fillMaxWidth()")
        )
    }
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
    fun everyOriginalFxKeyIsRestored() {
        // The pre-presets keypad's 18 fx keys: 5+5+5 in three rows plus the 2nd / ( / ) row.
        // Kept inline so CI does not depend on a local backup path outside the repository.
        val originalIds = setOf(
            "sin", "cos", "tan", "second", "paren_left", "paren_right",
            "pi", "e", "x2", "xy", "ln", "log",
            "sqrt", "inverse", "root", "ans", "fact", "mod",
        )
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

    @Test
    fun longResultsAndExpressionsShrinkInsteadOfClipping() {
        val source = screens("CalculatorPanel.kt")
        // 18-7: the answer is measured and shrunk to one line (ellipsis floor),
        // and long expressions shrink toward the three-line budget.
        assertTrue("answer shrink seam", source.contains("CalculatorUiLogic.fitFontScale("))
        assertTrue("expression shrink seam", source.contains("CalculatorUiLogic.fitFontScaleForLines("))
        assertTrue("answer stays on one line", source.contains("maxLines = 1"))
        assertTrue("ellipsis floor instead of a hard clip", source.contains("TextOverflow.Ellipsis"))
        assertTrue("no mid-value wrap", source.contains("softWrap = false"))
        assertTrue("measurer is shared with the panel", source.contains("rememberTextMeasurer()"))
    }

    @Test
    fun fxAndChipLabelsShrinkOrGrowInsteadOfClipping() {
        val source = screens("CalculatorPanel.kt")
        // 18-8: key labels are measured against each key's own width...
        assertTrue("key label shrink seam", source.contains("MIN_KEY_FONT_SCALE"))
        assertTrue("key labels measured in a bounded box", source.contains("BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center)"))
        // ...and the angle chip wraps its content instead of a fixed width.
        assertTrue("chip grows past 64.dp at large font scales", source.contains("widthIn(min = 64.dp)"))
        assertFalse("fixed chip width is gone", source.contains(".width(64.dp)"))
    }

    @Test
    fun batchFSlice18SeamsHold() {
        val source = screens("CalculatorPanel.kt")
        val keyLogic = screens("CalculatorKeyLogic.kt")
        // 18-2: every expr-mutating path routes through clearTransientAfterInput,
        // which must drop committedCopy so Copy cannot copy a stale answer.
        val clearRegion = source.substring(
            source.indexOf("fun clearTransientAfterInput"),
            source.indexOf("fun inputPoint"),
        )
        assertTrue("18-2 clearTransient drops committedCopy", clearRegion.contains("committedCopy = null"))
        // 18-11: angle change drops committed result and error.
        val angleRegion = source.substring(source.indexOf("LaunchedEffect(settings.angleMode)"))
        assertTrue("18-11 angle effect", angleRegion.contains("committedCopy = null"))
        assertTrue("18-11 angle effect clears error", angleRegion.contains("errorText = null"))
        // 18-14: preview is debounced in a LaunchedEffect off the Default dispatcher.
        assertTrue("18-14 preview effect", source.contains("LaunchedEffect("))
        assertTrue("18-14 keep-last-preview seam", source.contains("CalculatorUiLogic.isIncompleteExpression"))
        assertTrue("18-14 off-main evaluation", source.contains("withContext(Dispatchers.Default)"))
        assertFalse("18-14 synchronous remember preview is gone", source.contains("val livePreview: String? = remember("))
        // 18-13: selection and IME composition are preserved through the field value.
        assertTrue("18-13 selection kept", source.contains("selStart = it.selection.min"))
        assertTrue("18-13 composition kept", source.contains("compStart = it.composition"))
        assertTrue("18-13 composition rebuilt", source.contains("composition = if (compStart"))
        // 18-15/18-12/18-16 key behaviours are wired in the panel.
        assertTrue("18-15 paired insert wired", source.contains("CalculatorKeyLogic.pairedInsert("))
        assertTrue("18-15 close paren wired", source.contains("CalculatorKeyLogic.closeParen("))
        assertTrue("18-12 euler wired", source.contains("CalculatorKeyLogic.eulerSnippet("))
        assertTrue("18-16 unlatch wired", source.contains("CalculatorKeyLogic.shouldUnlatchSecond("))
        // 18-17: repeated "=" neither records nor re-evaluates; history shows ≈.
        assertTrue("18-17 record guard wired", source.contains("CalculatorUiLogic.shouldRecordHistory("))
        assertTrue("18-17 history records the displayed string", source.contains("onRecord(expr, committed"))
        // 18-18/18-10: memory feedback and bounded storage.
        assertTrue("18-18 M± feedback", source.contains("addToMemory("))
        assertTrue("18-18 MR dimmed when empty", source.contains("enabled = memory != \"0\""))
        assertTrue("18-10 bounded memory store", source.contains("CalculatorUiLogic.formatMemory("))
        assertTrue("18-10 memory parse", source.contains("CalculatorUiLogic.parseMemory("))
        assertTrue("18-10 readout ellipsizes", source.contains("overflow = TextOverflow.Ellipsis"))
        // 18-4: decimal key face matches the inserted engine-syntax dot.
        assertTrue("18-4 decimal label is the inserted char", source.contains("basicRows(\".\")"))
        // 18-21: root long-press is announced; the previously unused string is wired.
        assertTrue("18-21 root cd wired", source.contains("R.string.sci_root_cd"))
        assertTrue("18-21 long-click label wired", source.contains("onLongClickLabel"))
        // KeyLogic helpers exist (pure logic behind the seams above).
        for (helper in listOf("fun backspace(", "fun decimal(", "fun pairedInsert(", "fun closeParen(", "fun eulerSnippet(", "fun shouldUnlatchSecond(")) {
            assertTrue("missing KeyLogic helper $helper", keyLogic.contains(helper))
        }
    }

    @Test
    fun panelScrollsWhenItsContentExceedsTheWindowHeight() {
        val source = screens("CalculatorPanel.kt")
        // 18-9: the below-toolbar content lives in a bounded, bottom-packed
        // viewport that scrolls instead of clipping the bottom rows.
        assertTrue("bounded viewport", source.contains("BoxWithConstraints(Modifier.weight(1f).fillMaxWidth())"))
        assertTrue("viewport scrolls", source.contains("verticalScroll(panelScrollState)"))
        assertTrue("content bottom-packs when it fits", source.contains("verticalArrangement = Arrangement.Bottom"))
        assertTrue("viewport at least fills the window when it fits", source.contains("heightIn(min = if (boundedHeight) maxHeight else 0.dp)"))
        assertTrue("unbounded hosts keep the page scroll", source.contains("maxHeight.value.isFinite()"))
        // MainScreen applies no imePadding of its own, so the panel must.
        assertTrue("panel shrinks for the IME", source.contains(".imePadding()"))
        assertTrue(
            "the viewport wraps the display",
            source.indexOf("BoxWithConstraints(Modifier.weight(1f).fillMaxWidth())") < source.indexOf("calc_expr_field"),
        )
    }
}

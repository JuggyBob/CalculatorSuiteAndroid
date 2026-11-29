package com.calcsuite.ui.tools.finance

import com.calcsuite.engine.advanced.LocalizedText
import com.calcsuite.ui.i18n.EngineExplanationRes
import com.calcsuite.ui.i18n.ExplanationFormat
import com.calcsuite.ui.i18n.FinanceExplanationProse
import com.calcsuite.ui.i18n.FinanceStepL10n
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Static seam guards for the Finance explainer migration (pure JVM, no Gradle
 * task, no device). Every screen must render exactly one shared accordion:
 * formula, symbol legend and method now live in the `FinanceExplanations.Content`
 * block, and the standalone FormulaCard is gone. Interactive panels, result
 * tables and disclaimers stay outside the card, and the new English-fallback
 * labels must exist in all seven locale files.
 */
class FinanceExplanationSeamTest {

    private fun resRoot(): File {
        val inModule = File("src/main/res")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res")
    }

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private val screens = listOf(
        "TaxToolScreen.kt",
        "LoanToolScreen.kt",
        "InterestToolScreen.kt",
        "TipToolScreen.kt",
        "CurrencyToolScreen.kt",
        "UnitPriceToolScreen.kt",
    )

    private fun screen(name: String): String =
        File(sourceRoot(), "ui/tools/finance/$name").readText()

    /** Slice one call's argument list, balanced by parentheses. */
    private fun balancedCall(source: String, marker: String): String {
        val start = source.indexOf(marker)
        assertTrue("missing $marker", start >= 0)
        var depth = 0
        for (i in start until source.length) {
            when (source[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return source.substring(start, i + 1)
                }
            }
        }
        throw AssertionError("unbalanced $marker")
    }

    private fun countOccurrences(source: String, marker: String): Int =
        source.split(marker).size - 1

    private fun contentBlock(name: String): String =
        balancedCall(screen(name), "FinanceExplanations.Content(")

    @Test
    fun everyFinanceScreenRendersThroughOneSharedExplanationCards() {
        screens.forEach { name ->
            val source = screen(name)
            assertEquals(
                "$name must render exactly one unified ExplanationCards accordion",
                1,
                countOccurrences(source, "ExplanationCards("),
            )
            assertEquals(
                "$name must not keep a standalone FormulaCard",
                0,
                countOccurrences(source, "FormulaCard("),
            )
            assertTrue(
                "$name must build its sections with FinanceExplanations",
                source.contains("FinanceExplanations.build("),
            )
            assertFalse(
                "$name must not add a second accordion",
                source.contains("ExplainerCard(") || source.contains("ExplainerTags"),
            )
            assertFalse(
                "$name must not construct Explanation directly",
                source.contains("= Explanation("),
            )
        }
    }

    @Test
    fun interactivePanelsAndResultsStayOutsideTheExplainer() {
        // Result tables, inputs and the schedule control are not prose: they must
        // remain separate surfaces instead of being folded into the accordion.
        assertTrue(
            "the loan schedule controls must stay outside the card",
            screen("LoanToolScreen.kt").contains("ExpandablePanel(") &&
                screen("LoanToolScreen.kt").contains("LazyColumn("),
        )
        assertTrue(
            "the contributions panel must stay outside the card",
            screen("InterestToolScreen.kt").contains("ExpandablePanel("),
        )
        assertTrue(
            "the currency refresh control must stay outside the card",
            screen("CurrencyToolScreen.kt").contains("Button(onClick = { refresh() }"),
        )
        assertTrue(
            "the tax receipt table must stay outside the card",
            screen("TaxToolScreen.kt").contains("SectionCard(title = stringResource(R.string.tools_finance_tax_receipt))"),
        )
    }

    @Test
    fun formulaLegendAndMethodMoveIntoTheExplainer() {
        screens.forEach { name ->
            val content = contentBlock(name)
            listOf("definition =", "formula =", "symbols =", "method =").forEach { marker ->
                assertEquals(
                    "$name must carry $marker exactly once in the shared accordion",
                    1,
                    countOccurrences(content, marker),
                )
            }
            assertFalse(
                "$name must not render the formula on a second surface",
                screen(name).contains("FormulaCard("),
            )
            if (name == "UnitPriceToolScreen.kt") {
                // This tool's formula has no symbol legend of its own; keep the
                // slot explicit so the Formula section stays uniform.
                assertTrue(content.contains("symbols = emptyList()"))
            } else {
                assertTrue(
                    "$name must move its symbol legend into the explainer",
                    Regex("symbols = \\w+Variables").containsMatchIn(content),
                )
            }
        }
    }

    @Test
    fun disclaimersAndComputedNotesArePreserved() {
        assertTrue(screen("LoanToolScreen.kt").contains("LoanEngine.DISCLAIMER"))
        assertTrue(screen("TaxToolScreen.kt").contains("TaxEngine.MULTI_NOTE"))
        assertTrue(screen("UnitPriceToolScreen.kt").contains("UnitPriceEngine.CROSS_DIMENSION_NOTE"))
        assertTrue(screen("CurrencyToolScreen.kt").contains("tools_finance_currency_reference_rates_note"))
        assertTrue(screen("InterestToolScreen.kt").contains("tools_finance_interest_note"))
        assertTrue(screen("TipToolScreen.kt").contains("tools_finance_tip_note"))
    }

    @Test
    fun accordionMotionAndTagsAreDefinedOnlyInTheSharedCard() {
        val shared = File(sourceRoot(), "ui/components/ExplainerCard.kt").readText()
        assertTrue(shared.contains("tween(200, easing = FastOutSlowInEasing)"))
        assertTrue(shared.contains("HorizontalDivider("))
        assertTrue(shared.contains("ExplainerTags.CARD"))
        assertTrue(shared.contains("ExplainerTags.row(index)"))
        assertTrue(shared.contains("ExplainerTags.body(index)"))
        screens.forEach { name ->
            assertFalse(
                "$name must not restate the accordion animation",
                screen(name).contains("FastOutSlowInEasing"),
            )
        }
    }

    private val newKeys = listOf(
        "explain_finance_unit_price_formula",
        "explain_finance_unit_price_explanation",
        "explain_finance_tip_formula",
        "explain_finance_currency_formula",
    )

    @Test
    fun newFallbackLabelsExistInAllSevenLocaleFiles() {
        val locales = listOf("values", "values-de", "values-fr", "values-it", "values-ja", "values-ru", "values-zh")
        val re = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        locales.forEach { locale ->
            val file = File(resRoot(), "$locale/strings_explain_finance.xml")
            assertTrue("missing $file", file.isFile)
            val bodies = mutableMapOf<String, String>()
            for (match in re.findAll(file.readText())) {
                bodies[match.groupValues[1]] = match.groupValues[2]
            }
            newKeys.forEach { key ->
                val body = bodies[key]
                assertNotNull("$locale missing $key", body)
                assertTrue("$locale $key must carry the English fallback", body!!.isNotBlank())
            }
        }
    }

    private fun englishBody(key: String): String {
        val re = Regex("<string name=\"$key\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        val match = re.find(File(resRoot(), "values/strings_explain_finance.xml").readText())
        assertNotNull("missing English body for $key", match)
        return match!!.groupValues[1]
    }

    private fun assertStepRoundTrip(english: String) {
        val text: LocalizedText = FinanceStepL10n.taxStep(english)
            ?: throw AssertionError("unmapped finance step: $english")
        assertNotNull("unregistered key ${text.key}", EngineExplanationRes.idFor(text.key))
        val template = englishBody(text.key)
        assertEquals(
            "${text.key} argument count",
            text.args.size,
            ExplanationFormat.indices(template).size,
        )
        assertEquals("$text round trip", english, ExplanationFormat.format(template, text.args))
    }

    @Test
    fun taxWorkingStepsSurviveTheLocalizedSeam() {
        listOf(
            "tax = 10.00 × 10% = 1.00",
            "gross = 100.00 + 1.00 = 101.00",
            "net = 101.00 ÷ (1 + 10%) = 91.82",
            "tax = 101.00 − 91.82 = 9.18",
        ).forEach(::assertStepRoundTrip)
    }

    @Test
    fun financeEngineNotesResolveThroughTheCategoryProse() {
        val notes = listOf(
            "Estimate only. Fees, insurance, property taxes and rate changes are excluded, and the result is not a lender offer.",
            "Every component rate is applied to the same pre-tax base and the results are added; no component is charged on another component's tax (no tax-on-tax compounding).",
            "Products measured in the same dimension can be compared (mass per kg, volume per L, count per item or length per m). Products in different dimensions cannot be compared.",
        )
        notes.forEach { english ->
            val text = FinanceExplanationProse.text(english)
            assertNotNull("unmapped finance note: $english", text)
            assertNotNull("unregistered key ${text!!.key}", EngineExplanationRes.idFor(text.key))
        }
    }
}

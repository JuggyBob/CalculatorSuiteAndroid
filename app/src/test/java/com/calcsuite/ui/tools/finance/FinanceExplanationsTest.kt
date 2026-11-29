package com.calcsuite.ui.tools.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM checks for the Finance section builder. Screens do the Android
 * resource resolution; this test locks the mapping into the canonical
 * [com.calcsuite.engine.advanced.Explanation] model, guards the deliberately
 * empty `l10n` slot (finance keys live in the category's own resolvers, not in
 * the shared ExplanationRes registry), and enforces the unified-accordion
 * contract: formula, symbol legend and method now travel through [Content]
 * instead of a standalone FormulaCard, so the shared card renders each once.
 */
class FinanceExplanationsTest {

    private val expectedFields = listOf(
        "definition", "formula", "symbols", "conditions", "method",
        "steps", "interpretation", "verification", "limitations",
    )

    @Test
    fun contentHasFormulaLegendAndMethodSlots() {
        val fields = FinanceExplanations.Content::class.java.declaredFields.map { it.name }
        expectedFields.forEach { name ->
            assertTrue("Content must carry $name so the one accordion can render it", name in fields)
        }
    }

    @Test
    fun buildKeepsEveryResolvedSectionInTheOneAccordion() {
        val content = FinanceExplanations.Content(
            definition = "Add or extract tax, tax-inclusive prices",
            formula = "gross = net × (1 + r ÷ 100)",
            symbols = listOf(
                "r" to "tax rate in percent",
                "net" to "amount before tax",
                "gross" to "amount after tax",
            ),
            conditions = listOf("Every rate uses the same net base", "Estimate only"),
            method = "The rate is a percentage; intermediate math keeps 20 digits.",
            steps = listOf(
                "tax = 10.00 × 10% = 1.00",
                "gross = 100.00 + 1.00 = 101.00",
            ),
            interpretation = "Exact to the cent",
            verification = "tax + net = gross",
            limitations = "Fees are excluded",
        )

        val explanation = FinanceExplanations.build(content)
        assertEquals(content.definition, explanation.definition)
        assertEquals(content.formula, explanation.formula)
        assertEquals(content.symbols, explanation.symbols)
        assertEquals(content.conditions, explanation.conditions)
        assertEquals(content.method, explanation.method)
        assertEquals(content.steps, explanation.steps)
        assertEquals(content.interpretation, explanation.interpretation)
        assertEquals(content.verification, explanation.verification)
        assertEquals(content.limitations, explanation.limitations)

        // Finance resolves prose at the seam; it must not use the shared registry.
        assertNull("finance must not use the shared l10n registry", explanation.l10n)
        assertEquals(2, explanation.steps.size)
    }

    @Test
    fun buildDropsBlankConditionsButKeepsOrderedStepsAndCardOwnedSections() {
        val explanation = FinanceExplanations.build(
            FinanceExplanations.Content(
                definition = "Compare price per kg, litre, item or metre",
                formula = "unit price = effective price ÷ quantity",
                symbols = listOf("price" to "paid amount"),
                conditions = listOf("", "Same dimension only", "  "),
                method = "Convert every product to one comparison unit.",
                steps = listOf("step one", "step two", "step three"),
            ),
        )
        assertEquals(listOf("Same dimension only"), explanation.conditions)
        assertEquals(listOf("step one", "step two", "step three"), explanation.steps)
        assertEquals("unit price = effective price ÷ quantity", explanation.formula)
        assertEquals(listOf("price" to "paid amount"), explanation.symbols)
        assertEquals("Convert every product to one comparison unit.", explanation.method)
    }

    @Test
    fun buildOmitsSectionsTheScreenDidNotProvide() {
        val explanation = FinanceExplanations.build(
            FinanceExplanations.Content(definition = "Tip"),
        )
        assertEquals("Tip", explanation.definition)
        assertNull(explanation.formula)
        assertTrue(explanation.symbols.isEmpty())
        assertTrue(explanation.conditions.isEmpty())
        assertNull(explanation.method)
        assertTrue(explanation.steps.isEmpty())
        assertNull(explanation.interpretation)
        assertNull(explanation.verification)
        assertNull(explanation.limitations)
        assertNull(explanation.l10n)
    }

    @Test
    fun buildDoesNotMutateTheScreenContent() {
        val conditions = mutableListOf("one", "")
        val symbols = mutableListOf("P" to "principal")
        val content = FinanceExplanations.Content(
            definition = "Tip",
            conditions = conditions,
            symbols = symbols,
        )
        FinanceExplanations.build(content)
        assertEquals(listOf("one", ""), conditions)
        assertEquals(listOf("P" to "principal"), symbols)
    }
}

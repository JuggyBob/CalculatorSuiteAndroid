package com.calcsuite.ui.tools.electrical

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Static seam guards for the electrical explainer migration (pure JVM).
 *
 * The two render sites must go through the category adapter, the adapter must
 * delegate to the one shared accordion, and the rich engine fields plus the
 * existing `explain_electrical_*` carrier must stay intact.
 */
class ElectricalExplanationSeamTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private fun resRoot(): File {
        val inModule = File("src/main/res")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res")
    }

    private fun source(path: String): String = File(sourceRoot(), path).readText()

    private val renderSites = listOf(
        "ui/tools/electrical/ElectricalCircuitsScreen.kt",
        "ui/tools/electrical/ElectricalCalculatorPanels.kt",
    )

    @Test fun everyElectricalRenderSiteUsesTheAdapter() {
        renderSites.forEach { path ->
            val text = source(path)
            assertTrue("$path must call ElectricalExplanationCards", text.contains("ElectricalExplanationCards("))
            assertFalse("$path must not use the legacy renderer", text.contains("ExplanationSections("))
            assertFalse("$path must not stack explanation panels", text.contains("ExpandablePanel("))
            assertFalse("$path must not restate the accordion", text.contains("FastOutSlowInEasing"))
        }
        assertFalse(
            "the legacy renderer is retired",
            File(sourceRoot(), "ui/components/ExplanationSections.kt").exists(),
        )
    }

    @Test fun theAdapterDelegatesToTheSharedCardAndKeepsRichFields() {
        val adapter = source("ui/tools/electrical/ElectricalExplanationCards.kt")
        assertTrue(adapter.contains("ExplainerCard(entries = entries"))
        assertTrue(adapter.contains("ExplainerEntry("))
        assertTrue(adapter.contains("localizedElectricalSections("))
        assertTrue("steps keep their substitution", adapter.contains("step.substitution?.let"))
        assertTrue("steps keep their arithmetic", adapter.contains("step.calculation?.let"))
        assertTrue("variables keep their unit", adapter.contains("variable.unit"))
        assertTrue("the formula entry still starts open", adapter.contains("initiallyExpanded = true"))
    }

    @Test fun sharedAccordionOwnsTheMotionDividersAndTags() {
        val card = source("ui/components/ExplainerCard.kt")
        assertTrue(card.contains("tween(200, easing = FastOutSlowInEasing)"))
        assertTrue(card.contains("HorizontalDivider("))
        assertTrue(card.contains("ExplainerTags.CARD"))
        assertTrue(card.contains("ExplainerTags.row(index)"))
        assertTrue(card.contains("ExplainerTags.body(index)"))
    }

    @Test fun theExistingElectricalExplanationKeysSurviveInEveryLocale() {
        fun keys(locale: String?): Set<String> {
            val dir = File(resRoot(), if (locale == null) "values" else "values-$locale")
            val text = File(dir, "strings_explain_electrical.xml").readText()
            return Regex("\\bname=\"([^\"]+)\"")
                .findAll(text).map { it.groupValues[1] }.toSet()
        }
        val english = keys(null)
        assertTrue("the electrical prose corpus is not empty", english.isNotEmpty())
        for (locale in listOf("de", "fr", "it", "ja", "ru", "zh")) {
            assertTrue(
                "values-$locale must keep every explain_electrical_* key",
                english.filter { it.startsWith("explain_electrical_") }
                    .all { it in keys(locale) },
            )
        }
    }
}

package com.calcsuite.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Static seams for the Converters explanation-format migration.
 *
 * The migration must not introduce a second accordion, must keep interactive
 * input panels outside the explainer, and must preserve the already-localised
 * prose and values. All checks are pure JVM file reads: no Android runtime,
 * no Compose, no Gradle task.
 */
class ConvertExplanationSeamTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private fun resRoot(): File {
        val inModule = File("src/main/res")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res")
    }

    private fun screen(name: String): String =
        File(sourceRoot(), "ui/tools/convert/$name").readText()

    private fun count(source: String, token: String): Int =
        Regex(Regex.escape(token)).findAll(source).count()

    @Test
    fun everyProseBearingConverterScreenRoutesThroughTheSharedExplainer() {
        // LinearConverterScreen also serves the 14 simple family screens plus
        // Flow and DataTransfer, so these seven files cover the whole category.
        val screens = listOf(
            "LinearConverterScreen.kt",
            "TemperatureToolScreen.kt",
            "CookingToolScreen.kt",
            "FuelToolScreen.kt",
            "RomanToolScreen.kt",
            "RingSizeToolScreen.kt",
            "ShoeSizeToolScreen.kt",
        )
        for (name in screens) {
            val source = screen(name)
            assertTrue(
                "$name does not use ConvertExplanationCards",
                source.contains("ConvertExplanationCards("),
            )
            assertTrue(
                "$name does not build section data with ConvertExplanations",
                source.contains("ConvertExplanations.build("),
            )
            assertFalse(
                "$name still renders a standalone FormulaCard prose block",
                source.contains("FormulaCard("),
            )
            assertFalse(
                "$name still renders explanation prose as standalone InfoNotes",
                source.contains("InfoNote("),
            )
        }
    }

    @Test
    fun delegatedScreensKeepTheirInteractivePanels() {
        // Flow and DataTransfer delegate their top-level explainer to
        // LinearConverterScreen; their volume/time and transfer calculators are
        // interactive controls and must not be folded into the card.
        val flow = screen("FlowToolScreen.kt")
        val transfer = screen("DataTransferToolScreen.kt")
        assertTrue(flow.contains("LinearConverterScreen("))
        assertTrue(transfer.contains("LinearConverterScreen("))
        assertEquals(2, count(flow, "ExpandablePanel("))
        assertEquals(2, count(transfer, "ExpandablePanel("))
        assertEquals("the flow-time formula card stays in its panel", 1, count(flow, "FormulaCard("))
    }

    @Test
    fun interactivePanelsAndTheirFormulaCardsStayOutsideTheExplainer() {
        val expectedPanels = mapOf(
            "CookingToolScreen.kt" to 1,
            "FuelToolScreen.kt" to 1,
            "RomanToolScreen.kt" to 1,
            "NumericBaseToolScreen.kt" to 2,
        )
        for ((name, expected) in expectedPanels) {
            assertEquals("$name panel count", expected, count(screen(name), "ExpandablePanel("))
        }
        // NumericBase has no standalone explanation prose: its only InfoNote is
        // inside the fixed-width control panel, so it is intentionally unchanged.
        val base = screen("NumericBaseToolScreen.kt")
        assertFalse(base.contains("ConvertExplanationCards("))
        assertEquals(1, count(base, "InfoNote("))
    }

    @Test
    fun notesLabelIsUsedAndMirroredWithEnglishFallbackInAllSevenLocales() {
        val wrapper = File(sourceRoot(), "ui/tools/convert/ConvertExplanationCards.kt").readText()
        assertTrue(
            "the Notes label must come from resources",
            wrapper.contains("R.string.explain_convert_notes_title"),
        )

        // Every locale translates this label (German uses "Hinweise"), so the
        // contract is that the key exists, is non-empty and stays translatable
        // in all seven value sets — not that it repeats the English text.
        val locales = listOf(null, "de", "fr", "it", "ja", "ru", "zh")
        val re = Regex("<string name=\"explain_convert_notes_title\"([^>]*)>(.*?)</string>")
        for (locale in locales) {
            val dir = if (locale == null) "values" else "values-$locale"
            val file = File(resRoot(), "$dir/strings_explain_convert.xml")
            assertTrue("missing $dir/strings_explain_convert.xml", file.isFile)
            val match = re.find(file.readText())
            assertNotNull("$dir is missing explain_convert_notes_title", match)
            assertTrue("$dir has an empty notes label", match!!.groupValues[2].isNotBlank())
            assertFalse(
                "$dir key must stay translatable",
                match.groupValues[1].contains("translatable=\"false\""),
            )
        }
    }

    @Test
    fun oneSharedAccordionOwnsTagsDividersAndOneOpenState() {
        val card = File(sourceRoot(), "ui/components/ExplainerCard.kt").readText()

        // Stable tags are declared once in the shared accordion; every migrated
        // category inherits them without per-tool test tags.
        assertTrue(card.contains("object ExplainerTags"))
        assertTrue(card.contains("explainer_card"))
        assertTrue(card.contains("explainer_row_"))
        assertTrue(card.contains("explainer_body_"))
        assertTrue("dividers separate rows", card.contains("HorizontalDivider("))
        assertTrue("one open row at a time", card.contains("openIndex = if (expanded) -1 else index"))
        assertTrue("200 ms chevron", card.contains("tween(200"))

        // The converter wrapper delegates to that one implementation and adds
        // no accordion state, chevron, divider or animation of its own.
        val wrapper = File(sourceRoot(), "ui/tools/convert/ConvertExplanationCards.kt").readText()
        assertTrue(wrapper.contains("ExplainerCard(entries = entries"))
        assertFalse(wrapper.contains("HorizontalDivider("))
        assertFalse(wrapper.contains("AnimatedVisibility("))
        assertFalse(wrapper.contains("animateFloatAsState("))
        assertFalse(wrapper.contains("mutableIntStateOf("))

        val convertDir = File(sourceRoot(), "ui/tools/convert")
        val sources = convertDir.listFiles { it.isFile && it.name.endsWith(".kt") }.orEmpty()
        assertTrue("no converter sources found", sources.isNotEmpty())
        for (file in sources) {
            val source = file.readText()
            assertFalse("${file.name} duplicates the accordion state", source.contains("openIndex"))
            assertFalse(
                "${file.name} duplicates the chevron icon",
                source.contains("Icons.Filled.ExpandMore"),
            )
        }
    }
}

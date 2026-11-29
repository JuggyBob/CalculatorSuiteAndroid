package com.calcsuite.ui.tools.electrical

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Static seam guards for the Electrical Circuits header actions (pure JVM).
 *
 * The edit action must stay a compact icon button: a text button steals the
 * title's horizontal budget and truncates the localized tool name. These
 * assertions read the real sources so the tag, description, editor navigation
 * and neighbouring actions cannot silently regress.
 */
class ElectricalHeaderSeamTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private fun resRoot(): File {
        val inModule = File("src/main/res")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res")
    }

    private fun source(path: String): String = File(sourceRoot(), path).readText()

    private fun editActionBlock(screen: String): String {
        val navigation = "onClick = { saved = saved.copy(editorOpen = true) }"
        val click = screen.indexOf(navigation)
        assertTrue("the header action must still open the editor", click >= 0)
        // The localized description is resolved into a val just before the
        // IconButton, so the block must start there to cover the whole action
        // (declaration, semantics and icon) rather than the button alone.
        val declaration = screen.lastIndexOf("val editCircuit = stringResource(", click)
        assertTrue("the edit description must come from a localized resource", declaration >= 0)
        val start = screen.lastIndexOf("IconButton(", click)
        assertTrue("the edit action must be an IconButton", start >= 0)
        assertTrue("the description must belong to the edit action", declaration < start)
        val icon = screen.indexOf("Icon(Icons.Filled.Edit", click)
        assertTrue("the edit action must use the pen icon", icon >= 0)
        return screen.substring(declaration, minOf(screen.length, icon + 120))
    }

    @Test
    fun editCircuitIsACompactIconButtonWithALocalizedDescription() {
        val block = editActionBlock(source("ui/tools/electrical/ElectricalCircuitsScreen.kt"))
        assertTrue("test tag moved or disappeared", block.contains("testTag(\"edit_circuit_button\")"))
        assertTrue(
            "content description must come from the localized string",
            block.contains("stringResource(R.string.tools_electrical_edit_circuit)"),
        )
        assertTrue("the button semantics must announce the description", block.contains(".semantics { contentDescription = editCircuit }"))
        assertTrue("the icon must announce the description", block.contains("contentDescription = editCircuit"))
        assertFalse("a text button would squeeze the page title again", block.contains("TextButton("))
    }

    @Test
    fun editorNavigationAndFavouriteActionAreUntouched() {
        val screen = source("ui/tools/electrical/ElectricalCircuitsScreen.kt")
        assertTrue("favourite state must still be passed through", screen.contains("favorite = args.favorite"))
        assertTrue("favourite toggle must still be passed through", screen.contains("onToggleFavorite = args.onToggleFavorite"))
        val scaffold = source("ui/components/Scaffolding.kt")
        assertTrue("ToolScaffold must keep the favourite icon action", scaffold.contains("Icons.Filled.Star"))
        assertTrue("ToolScaffold must keep the favourite callback", scaffold.contains("onToggleFavorite"))
        val gradle = if (File("src/main/res").isDirectory) {
            File("build.gradle.kts")
        } else {
            File("app/build.gradle.kts")
        }
        assertTrue("the edit icon dependency must be declared", gradle.readText().contains("material-icons-extended"))
    }

    @Test
    fun editCircuitDescriptionExistsInEveryLocale() {
        for (locale in listOf(null, "de", "fr", "it", "ja", "ru", "zh")) {
            val dir = File(resRoot(), if (locale == null) "values" else "values-$locale")
            val text = File(dir, "strings_tools_electrical.xml").readText()
            assertTrue(
                "${dir.name} must keep tools_electrical_edit_circuit",
                Regex("name=\"tools_electrical_edit_circuit\"").containsMatchIn(text),
            )
        }
    }
}

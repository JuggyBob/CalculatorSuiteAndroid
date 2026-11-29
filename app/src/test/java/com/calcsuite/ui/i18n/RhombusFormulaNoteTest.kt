package com.calcsuite.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The formula note must describe diagonal *lengths*, matching the steps
 * (a√(2 ∓ 2cos θ)), instead of saying the diagonals "sit on either side" of
 * two half-diagonal expressions. Resource-backed so every locale is checked.
 */
class RhombusFormulaNoteTest {

    private val noteName = "explain_geometry_shape_rhombus_side_angle_explanation"

    private fun note(localeDir: String): String {
        val file = listOf(
            File("src/main/res/$localeDir/strings_explain_geometry.xml"),
            File("../app/src/main/res/$localeDir/strings_explain_geometry.xml"),
        ).first { it.exists() }
        val match = Regex(
            """<string name="$noteName">(.*?)</string>""",
            RegexOption.DOT_MATCHES_ALL,
        ).find(file.readText())
        assertTrue("missing $noteName in $localeDir", match != null)
        return match!!.groupValues[1]
    }

    private val awkwardPhrases = listOf(
        "sit on either side",
        "una da ciascun lato",
        "по разные стороны",
    )

    @Test
    fun noLocaleDescribesDiagonalsAsSittingOnEitherSide() {
        for (locale in listOf("values", "values-en", "values-it", "values-de", "values-fr", "values-ru", "values-zh", "values-ja")) {
            val dir = File("src/main/res/$locale").takeIf { it.exists() }
                ?: File("../app/src/main/res/$locale").takeIf { it.exists() }
                ?: continue
            val text = note(locale)
            awkwardPhrases.forEach { assertFalse("$locale still says '$it'", text.contains(it, ignoreCase = true)) }
        }
    }

    @Test
    fun englishItalianAndRussianStateTheLengthsExplicitly() {
        assertTrue(note("values").contains("lengths"))
        assertTrue(note("values-it").contains("lunghe"))
        assertTrue(note("values-ru").contains("длины"))
    }

    @Test
    fun everyLocalizedNoteKeepsTheFourFormatArguments() {
        for (locale in listOf("values", "values-it", "values-de", "values-fr", "values-ru", "values-zh", "values-ja")) {
            val text = note(locale)
            for (index in 1..4) {
                assertTrue("$locale lost %$index\$s", text.contains("%$index\$s"))
            }
            assertEquals(4, Regex("%[1-4]\\\$s").findAll(text).count())
        }
    }
}

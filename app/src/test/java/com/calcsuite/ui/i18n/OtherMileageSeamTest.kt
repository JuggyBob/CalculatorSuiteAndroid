package com.calcsuite.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Seams for slice 24 findings 1 and 3: mileage notes must resolve through
 * EngineExplanationRes (their keys live there, not in ExplanationRes), and
 * the Average/Prime/Random FormulaCards must take their formula sentences
 * from resources instead of hardcoded English literals. Pure JVM file reads
 * plus the pure registries: no Android runtime, no Compose, no Gradle task.
 */
class OtherMileageSeamTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private fun resRoot(): File {
        val inModule = File("src/main/res")
        return if (inModule.isDirectory) inModule else File("../app/src/main/res")
    }

    private val mileageNotes = listOf(
        "Exact definitions: 1 mile = 1.609 344 km, 1 US gallon = 3.785 411 784 L, 1 imperial gallon = 4.546 09 L.",
        "Trip distance, fuel economy (L/100 km, mpg), fuel consumption (km/L) and trip cost are distinct quantities and are shown separately.",
        "US and imperial gallons differ by about 20%: check which gallon your pump and vehicle figures use.",
        "The price is interpreted per litres, the unit the fuel was entered in.",
    )

    @Test
    fun mileageNotesResolveThroughEngineRegistry() {
        for (note in mileageNotes) {
            val text = OtherExplanationProse.text(note)
            assertNotNull("no prose mapping for mileage note: " + note, text)
            assertTrue(
                "mileage key must be in EngineExplanationRes: " + text!!.key,
                EngineExplanationRes.IDS.containsKey(text.key),
            )
            assertFalse(
                "mileage key must not be expected in ExplanationRes: " + text.key,
                ExplanationRes.IDS.containsKey(text.key),
            )
        }
        val price = OtherExplanationProse.text(mileageNotes[3])!!
        assertEquals(listOf("litres"), price.args)
        assertNotNull(
            "price-unit token must be mappable by OtherTokenL10n",
            OtherTokenL10n.idFor("litres"),
        )
    }

    @Test
    fun otherNotesRouteThroughEngineRegistryOhmsStaysOnExplanationRes() {
        val source = File(sourceRoot(), "ui/i18n/OtherTokenL10n.kt").readText()
        val engineStart = source.indexOf("fun localizedOtherEngineText")
        assertTrue("localizedOtherEngineText missing", engineStart >= 0)
        val engineBody = source.substring(engineStart, source.indexOf("\n}", engineStart))
        assertTrue(engineBody.contains("localizedEngineText(mapped, fallback)"))
        val notesStart = source.indexOf("fun localizedOtherNotes")
        assertTrue("localizedOtherNotes missing", notesStart >= 0)
        val notesBody = source.substring(notesStart)
        assertTrue(notesBody.contains("localizedOtherEngineText(resolve(it), null)"))
        assertFalse(notesBody.contains("localizedOtherText(resolve(it), null)"))
        val otherStart = source.indexOf("fun localizedOtherText")
        assertTrue("localizedOtherText missing", otherStart >= 0)
        val otherBody = source.substring(otherStart, source.indexOf("\n}", otherStart))
        assertTrue(otherBody.contains("localizedText(mapped, fallback)"))
    }

    @Test
    fun algebraFormulaCardsUseResources() {
        val average = File(sourceRoot(), "ui/tools/algebra/AverageToolScreen.kt").readText()
        for (key in listOf(
            "tools_algebra_average_formula_mean",
            "tools_algebra_average_formula_weighted",
            "tools_algebra_average_formula_median",
            "tools_algebra_average_formula_mode",
            "tools_algebra_average_formula_geometric",
        )) {
            assertTrue("AverageToolScreen missing R.string." + key, average.contains("R.string." + key))
        }
        for (literal in listOf(
            "middle value of the sorted list",
            "with the highest frequency",
            "weighted mean = ",
            "geometric mean = (",
        )) {
            assertFalse("AverageToolScreen still hardcodes: " + literal, average.contains(literal))
        }
        val prime = File(sourceRoot(), "ui/tools/algebra/PrimeToolScreen.kt").readText()
        assertTrue(prime.contains("R.string.tools_algebra_prime_formula)"))
        assertFalse("PrimeToolScreen still hardcodes its formula", prime.contains("exactly two divisors"))
        val random = File(sourceRoot(), "ui/tools/algebra/RandomToolScreen.kt").readText()
        assertTrue(random.contains("R.string.tools_algebra_random_formula)"))
        assertFalse("RandomToolScreen still hardcodes its formula", random.contains("both endpoints inclusive"))
    }

    @Test
    fun newFormulaKeysPresentInAllLocales() {
        assertKeysInAllLocales(
            "strings_tools_algebra.xml",
            listOf(
                "tools_algebra_average_formula_mean",
                "tools_algebra_average_formula_weighted",
                "tools_algebra_average_formula_median",
                "tools_algebra_average_formula_mode",
                "tools_algebra_average_formula_geometric",
                "tools_algebra_prime_formula",
                "tools_algebra_random_formula",
            ),
        )
    }

    @Test
    fun mileageNoteKeysPresentInAllLocales() {
        assertKeysInAllLocales(
            "strings_explain_other.xml",
            listOf(
                "explain_other_mileage_note_definitions",
                "explain_other_mileage_note_distinct",
                "explain_other_mileage_note_gallons",
                "explain_other_mileage_note_price_unit",
            ),
        )
    }

    private fun assertKeysInAllLocales(fileName: String, keys: List<String>) {
        val locales = listOf(null, "de", "fr", "it", "ja", "ru", "zh")
        val placeholder = Regex("%\\d+\\$[a-zA-Z]")
        for (key in keys) {
            var enPlaceholders: Set<String>? = null
            for (locale in locales) {
                val dir = if (locale == null) "values" else "values-" + locale
                val file = File(resRoot(), dir + "/" + fileName)
                assertTrue("missing " + dir + "/" + fileName, file.isFile)
                val re = Regex("<string name=\"" + key + "\"([^>]*)>(.*?)</string>")
                val match = re.find(file.readText())
                assertNotNull(dir + " is missing " + key, match)
                assertTrue(dir + " has an empty " + key, match!!.groupValues[2].isNotBlank())
                assertFalse(
                    dir + " key must stay translatable: " + key,
                    match.groupValues[1].contains("translatable=\"false\""),
                )
                val found = placeholder.findAll(match.groupValues[2]).map { it.value }.toSet()
                if (enPlaceholders == null) {
                    enPlaceholders = found
                } else {
                    assertEquals(dir + " placeholders differ for " + key, enPlaceholders, found)
                }
            }
        }
    }
}
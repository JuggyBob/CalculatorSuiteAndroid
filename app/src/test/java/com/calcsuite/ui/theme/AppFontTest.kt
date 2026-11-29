package com.calcsuite.ui.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.ResourceFont
import androidx.compose.ui.unit.sp
import com.calcsuite.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for the font registry and the type styles it drives.
 *
 * The picker agent will add bundled entries to [AppFonts.BUNDLED]; these tests
 * deliberately check only the stable system ids and the lookup contract.
 */
class AppFontTest {

    @Test fun everySystemFontHasItsIdAndFamily() {
        assertEquals(4, AppFonts.SYSTEM.size)
        for ((index, id) in listOf(
            "system_sans",
            "system_serif",
            "system_monospace",
            "system_cursive",
        ).withIndex()) {
            val font = AppFonts.find(id)
            assertEquals(id, font.id)
            assertEquals(id, AppFonts.SYSTEM[index].id)
            assertTrue("${font.displayName} should have a label", font.displayName.isNotBlank())
            assertFalse("a system font is not bundled", font.bundled)
        }
        assertEquals(FontFamily.SansSerif, AppFonts.find("system_sans").family)
        assertEquals(FontFamily.Serif, AppFonts.find("system_serif").family)
        assertEquals(FontFamily.Monospace, AppFonts.find("system_monospace").family)
        assertEquals(FontFamily.Cursive, AppFonts.find("system_cursive").family)
    }

    @Test fun theDefaultFontIsTheSystemSans() {
        assertEquals("system_sans", AppFonts.DEFAULT.id)
        assertEquals(FontFamily.SansSerif, AppFonts.DEFAULT.family)
        assertEquals("system_sans", Settings().fontId)
        assertEquals(AppFonts.DEFAULT.id, Settings().fontId)
    }

    @Test fun anUnknownIdFallsBackToTheDefault() {
        for (id in listOf(null, "", "not-a-font", "SYSTEM_SANS", "bundled_font")) {
            assertEquals("the id $id should fall back", AppFonts.DEFAULT, AppFonts.find(id))
        }
    }

    @Test fun everySelectableFontIsInTheRegistry() {
        assertEquals(AppFonts.SYSTEM + AppFonts.BUNDLED, AppFonts.ALL)
        for (font in AppFonts.ALL) {
            assertEquals(font, AppFonts.find(font.id))
        }
    }

    @Test fun everyBundledFontHasItsStableIdAndDisplayName() {
        val expected = listOf(
            "inter" to "Inter",
            "manrope" to "Manrope",
            "poppins" to "Poppins",
            "nunito" to "Nunito",
            "lora" to "Lora",
            "playfair_display" to "Playfair Display",
            "oswald" to "Oswald",
            "jetbrains_mono" to "JetBrains Mono",
            "ibm_plex_sans" to "IBM Plex Sans",
            "agravepro" to "Agrave Pro",
            "akt" to "Akt",
            "alegreya" to "Alegreya",
            "alyamama" to "Alyamama",
            "ancizarsans" to "Ancizar Sans",
            "ancizarserif" to "Ancizar Serif",
            "arima" to "Arima",
            "arimo" to "Arimo",
            "briemhand" to "Briem Hand",
            "brygada1918" to "Brygada 1918",
            "cascadiamono" to "Cascadia Mono",
            "comfortaa" to "Comfortaa",
            "comme" to "Comme",
            "crimsonpro" to "Crimson Pro",
            "eczar" to "Eczar",
            "firacode" to "Fira Code",
            "gelasio" to "Gelasio",
            "geom" to "Geom",
            "handjet" to "Handjet",
            "intertight" to "Inter Tight",
            "jura" to "Jura",
            "lilex" to "Lilex",
            "moderustic" to "Moderustic",
            "monda" to "Monda",
            "mulish" to "Mulish",
            "nevermind" to "Nevermind",
            "nunitosans" to "Nunito Sans",
            "opensans" to "Open Sans",
            "piazzolla" to "Piazzolla",
            "pliant" to "Pliant",
            "pontanosans" to "Pontano Sans",
            "rokkitt" to "Rokkitt",
            "schibstedgrotesk" to "Schibsted Grotesk",
            "snpro" to "SN Pro",
            "sofiasans" to "Sofia Sans",
            "sofiasanscondensed" to "Sofia Sans Condensed",
            "sofiasansextracondensed" to "Sofia Sans Extra Condensed",
            "sofiasanssemicondensed" to "Sofia Sans Semi Condensed",
            "sourcecodepro" to "Source Code Pro",
            "syne" to "Syne",
            "tektur" to "Tektur",
            "tiny5" to "Tiny5",
            "tiny5duo" to "Tiny5 Duo",
            "victormono" to "Victor Mono",
            "vollkorn" to "Vollkorn",
            "xmind" to "Xmind",
            "ysabeau" to "Ysabeau",
            "ysabeauinfant" to "Ysabeau Infant",
            "ysabeauoffice" to "Ysabeau Office",
            "ysabeausc" to "Ysabeau SC",
        )
        assertEquals(59, AppFonts.BUNDLED.size)
        expected.forEachIndexed { index, (id, name) ->
            val font = AppFonts.BUNDLED[index]
            assertEquals(id, font.id)
            assertEquals(name, font.displayName)
            assertTrue("the bundled font $id should be marked as bundled", font.bundled)
            assertEquals(font, AppFonts.find(id))
            assertTrue(
                "a bundled font must not reuse a generic system family",
                font.family != FontFamily.SansSerif &&
                    font.family != FontFamily.Serif &&
                    font.family != FontFamily.Monospace &&
                    font.family != FontFamily.Cursive,
            )
        }
    }

    @Test fun theRegistryHasSixtyThreeFontsWithUniqueIds() {
        assertEquals(59, AppFonts.BUNDLED.size)
        assertEquals(4 + 59, AppFonts.ALL.size)
        assertEquals("system fonts must stay first", AppFonts.SYSTEM, AppFonts.ALL.take(4))
        assertEquals("bundled fonts follow the system ones", AppFonts.BUNDLED, AppFonts.ALL.drop(4))
        val ids = AppFonts.ALL.map { it.id }
        assertEquals("font ids must be unique", ids.size, ids.toSet().size)
        assertEquals("system_sans", AppFonts.ALL.first().id)
        assertEquals("system_sans", AppFonts.DEFAULT.id)
    }

    @Test fun calcTypographyAppliesTheFamilyToAllFifteenStyles() {
        val family = FontFamily.Serif
        val typography = calcTypography(family)
        val styles = listOf(
            "displayLarge" to typography.displayLarge,
            "displayMedium" to typography.displayMedium,
            "displaySmall" to typography.displaySmall,
            "headlineLarge" to typography.headlineLarge,
            "headlineMedium" to typography.headlineMedium,
            "headlineSmall" to typography.headlineSmall,
            "titleLarge" to typography.titleLarge,
            "titleMedium" to typography.titleMedium,
            "titleSmall" to typography.titleSmall,
            "bodyLarge" to typography.bodyLarge,
            "bodyMedium" to typography.bodyMedium,
            "bodySmall" to typography.bodySmall,
            "labelLarge" to typography.labelLarge,
            "labelMedium" to typography.labelMedium,
            "labelSmall" to typography.labelSmall,
        )
        assertEquals(15, styles.size)
        styles.forEach { (name, style) ->
            assertEquals("$name must use the chosen family", family, style.fontFamily)
        }
    }

    @Test fun calcTypographyKeepsTheExistingWeightsAndLetterSpacing() {
        val typography = calcTypography(FontFamily.Cursive)
        for ((name, changed) in listOf(
            "displayLarge" to typography.displayLarge,
            "displayMedium" to typography.displayMedium,
            "displaySmall" to typography.displaySmall,
            "headlineLarge" to typography.headlineLarge,
            "headlineMedium" to typography.headlineMedium,
            "headlineSmall" to typography.headlineSmall,
            "titleLarge" to typography.titleLarge,
            "titleMedium" to typography.titleMedium,
            "titleSmall" to typography.titleSmall,
            "bodyLarge" to typography.bodyLarge,
            "bodyMedium" to typography.bodyMedium,
            "bodySmall" to typography.bodySmall,
            "labelLarge" to typography.labelLarge,
            "labelMedium" to typography.labelMedium,
            "labelSmall" to typography.labelSmall,
        )) {
            val original = when (name) {
                "displayLarge" -> CalcTypography.displayLarge
                "displayMedium" -> CalcTypography.displayMedium
                "displaySmall" -> CalcTypography.displaySmall
                "headlineLarge" -> CalcTypography.headlineLarge
                "headlineMedium" -> CalcTypography.headlineMedium
                "headlineSmall" -> CalcTypography.headlineSmall
                "titleLarge" -> CalcTypography.titleLarge
                "titleMedium" -> CalcTypography.titleMedium
                "titleSmall" -> CalcTypography.titleSmall
                "bodyLarge" -> CalcTypography.bodyLarge
                "bodyMedium" -> CalcTypography.bodyMedium
                "bodySmall" -> CalcTypography.bodySmall
                "labelLarge" -> CalcTypography.labelLarge
                "labelMedium" -> CalcTypography.labelMedium
                else -> CalcTypography.labelSmall
            }
            assertEquals("$name weight", original.fontWeight, changed.fontWeight)
            assertEquals("$name letter spacing", original.letterSpacing, changed.letterSpacing)
            assertEquals("$name size", original.fontSize, changed.fontSize)
        }
        // Representative values, so a change to CalcTypography itself is caught.
        assertEquals(FontWeight.SemiBold, typography.displayLarge.fontWeight)
        assertEquals((-0.5).sp, typography.displayLarge.letterSpacing)
        assertEquals(FontWeight.Medium, typography.titleMedium.fontWeight)
        assertEquals(0.1.sp, typography.titleMedium.letterSpacing)
        assertEquals(0.5.sp, typography.labelSmall.letterSpacing)
    }

    @Test fun numberTextStyleKeepsTabularFiguresWithTheChosenFamily() {
        assertEquals(FontFamily.Monospace, NumberTextStyle.fontFamily)
        val style = numberTextStyle(FontFamily.Serif)
        assertEquals(FontFamily.Serif, style.fontFamily)
        assertEquals(FontWeight.Medium, style.fontWeight)
        assertEquals("tnum", style.fontFeatureSettings)
    }

    @Test fun aVariableFamilyBuildsFourWeightsFromOneFile() {
        val font = AppFonts.find("intertight")
        assertTrue(font.bundled)
        val faces = (font.family as FontListFontFamily).fonts
        assertEquals(4, faces.size)
        assertEquals(listOf(400, 500, 600, 700), faces.map { it.weight.weight })
        assertEquals("one variable TTF serves every weight", 1, faces.map { (it as ResourceFont).resId }.toSet().size)
        faces.forEach { face ->
            val resource = face as ResourceFont
            assertEquals(FontStyle.Normal, resource.style)
            val wght = resource.variationSettings.settings.first { it.axisName == "wght" }
            assertEquals(
                "wght must follow the face weight, not synthesize bold",
                resource.weight.weight,
                wght.toVariationValue(null).toInt(),
            )
        }
    }

    @Test fun everyBundledFamilyHasFourWeightFaces() {
        AppFonts.BUNDLED.forEach { font ->
            val faces = (font.family as FontListFontFamily).fonts
            assertEquals("${font.id} should expose four weights", 4, faces.size)
            assertEquals(
                "${font.id} should cover 400/500/600/700",
                listOf(400, 500, 600, 700),
                faces.map { it.weight.weight },
            )
        }
    }
}

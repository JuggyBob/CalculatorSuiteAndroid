package com.calcsuite.ui.i18n

import com.calcsuite.engine.advanced.Explanation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM checks for the converter section builder. The builder assembles
 * already-resolved strings on the screen side, so it must stay Android-free,
 * keep the English prose byte-identical and avoid attaching `Explanation.l10n`
 * keys that the shared `ExplanationRes` registry does not carry.
 */
class ConvertExplanationsTest {

    @Test
    fun buildMapsEveryConverterSectionToTheCanonicalModel() {
        val symbols = listOf(
            "°C" to "Celsius, 0 °C = 273.15 K",
            "K" to "Kelvin, thermodynamic temperature",
        )
        val notes = listOf(
            "0 °C = 32 °F = 273.15 K, and −40 °C = −40 °F.",
            "Absolute zero is 0 K = −273.15 °C = −459.67 °F; values below it are rejected.",
        )
        val explanation = ConvertExplanations.build(
            formula = "°F = °C × 9/5 + 32    K = °C + 273.15",
            symbols = symbols,
            method = "Each scale is affine: value in kelvin = value × factor + offset",
            notes = notes,
            limitations = "Numerical only",
        )

        assertEquals("°F = °C × 9/5 + 32    K = °C + 273.15", explanation.formula)
        assertEquals(symbols, explanation.symbols)
        assertEquals(
            "Each scale is affine: value in kelvin = value × factor + offset",
            explanation.method,
        )
        assertEquals(notes, explanation.conditions)
        assertEquals("Numerical only", explanation.limitations)
        assertNull("no unregistered localisation keys on converters", explanation.l10n)
    }

    @Test
    fun buildDefaultsProduceAnEmptyExplanationWithNoAccidentalSections() {
        val explanation = ConvertExplanations.build()

        assertNull(explanation.formula)
        assertNull(explanation.method)
        assertNull(explanation.limitations)
        assertTrue(explanation.symbols.isEmpty())
        assertTrue(explanation.conditions.isEmpty())
        assertTrue(explanation.isEmpty)
        assertNull(explanation.l10n)
    }

    @Test
    fun notesKeepTheirSourceOrderAndExactProse() {
        // Family notes and engine notes are English fallbacks resolved at the
        // Compose seam; the builder must not normalise, trim or reorder them.
        val notes = listOf(
            "1 inch = 25.4 mm exactly; 1 nautical mile = 1852 m exactly.",
            "Astronomical units, light years and parsecs use IAU 2012 exact definitions.",
            "  leading space must survive  ",
        )
        val explanation = ConvertExplanations.build(notes = notes)

        assertEquals(notes, explanation.conditions)
        assertEquals(notes[0], explanation.conditions[0])
        assertEquals(notes[2], explanation.conditions[2])
        assertEquals(
            Explanation(conditions = notes).conditions,
            explanation.conditions,
        )
        assertNull(explanation.l10n)
    }
}

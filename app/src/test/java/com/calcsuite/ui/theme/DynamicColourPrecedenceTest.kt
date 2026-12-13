package com.calcsuite.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for the dynamic-colour / accent precedence (finding 22-3):
 * when wallpaper colours apply they are used untouched, and only
 * otherwise does the chosen accent shape the scheme.
 */
class DynamicColourPrecedenceTest {

    @Test fun dynamicAppliesOnlyWhenOnSupportedAndNotAmoled() {
        // 31 is API 31 (Android 12), the first level with dynamic colour.
        assertEquals(31, DYNAMIC_COLOUR_MIN_SDK)
        assertTrue(dynamicColourApplies(true, false, 31))
        assertTrue(dynamicColourApplies(true, false, 36))
        assertFalse("pre-Android-12 has no dynamic colour", dynamicColourApplies(true, false, 30))
        assertFalse("AMOLED keeps true black over wallpaper", dynamicColourApplies(true, true, 31))
        assertFalse("the toggle must be on", dynamicColourApplies(false, false, 31))
    }

    @Test fun dynamicSchemeIsReturnedUntouched() {
        val base = baseScheme(dark = true)
        val scheme = resolveColourScheme(base, Color(0xFF3D7FD6), dark = true, useDynamicColour = true)
        assertSame("dynamic on must return the wallpaper scheme itself", base, scheme)
    }

    @Test fun accentAppliesWhenDynamicIsOff() {
        val base = baseScheme(dark = true)
        val accent = Color(0xFF3D7FD6)
        val scheme = resolveColourScheme(base, accent, dark = true, useDynamicColour = false)
        val expected = accentScheme(base, accent, dark = true)
        assertEquals(expected.primary, scheme.primary)
        assertEquals(expected.surface, scheme.surface)
        assertEquals(expected.background, scheme.background)
        assertTrue("primary must follow the accent when dynamic is off", scheme.primary != base.primary)
    }

    @Test fun dynamicWinsOverEveryPresetInBothModes() {
        for (preset in AccentPreset.entries) {
            for (dark in listOf(true, false)) {
                val base = baseScheme(dark = dark)
                val scheme = resolveColourScheme(base, preset.colour, dark = dark, useDynamicColour = true)
                assertEquals(preset.label + " must not override wallpaper primary", base.primary, scheme.primary)
                assertEquals(preset.label + " must not rotate wallpaper surfaces", base.surface, scheme.surface)
                assertEquals(preset.label + " must not rotate wallpaper background", base.background, scheme.background)
            }
        }
    }

    @Test fun accentStillAppliesToEveryPresetWhenDynamicIsOff() {
        for (preset in AccentPreset.entries) {
            for (dark in listOf(true, false)) {
                val base = baseScheme(dark = dark)
                val scheme = resolveColourScheme(base, preset.colour, dark = dark, useDynamicColour = false)
                val expected = accentScheme(base, preset.colour, dark)
                assertEquals(expected.primary, scheme.primary)
                assertEquals(expected.surface, scheme.surface)
                assertEquals(expected.background, scheme.background)
            }
        }
    }
}

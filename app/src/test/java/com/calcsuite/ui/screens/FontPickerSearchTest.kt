package com.calcsuite.ui.screens

import com.calcsuite.ui.theme.AppFonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM checks for the pure [fontMatches] predicate extracted from the font
 * picker. The registry is plain Kotlin; no Compose or Android runtime is
 * needed. Search currently targets display names (localized and canonical),
 * not stable ids — see the audit gap report.
 */
class FontPickerSearchTest {

    @Test
    fun registryHasExactly63FontsWithUniqueStableIds() {
        assertEquals(4, AppFonts.SYSTEM.size)
        assertEquals(59, AppFonts.BUNDLED.size)
        assertEquals(63, AppFonts.ALL.size)
        assertEquals(AppFonts.SYSTEM + AppFonts.BUNDLED, AppFonts.ALL)
        assertEquals(
            "stable ids must be unique",
            AppFonts.ALL.map { it.id }.toSet().size,
            AppFonts.ALL.size,
        )
        assertEquals(AppFonts.SYSTEM.first(), AppFonts.DEFAULT)
    }

    @Test
    fun blankQueryShowsEveryFont() {
        for (query in listOf("", " ", "   ")) {
            val matched = AppFonts.ALL.filter { fontMatches(query, it.displayName, it.displayName) }
            assertEquals("blank query should show all 63 fonts", AppFonts.ALL, matched)
        }
    }

    @Test
    fun everyFontIsReachableByItsOwnCanonicalDisplayName() {
        for (font in AppFonts.ALL) {
            val query = font.displayName
            val matched = AppFonts.ALL.filter { fontMatches(query, it.displayName, it.displayName) }
            assertTrue(
                "font ${font.id} (${font.displayName}) is unreachable by its display name",
                font in matched,
            )
        }
    }

    @Test
    fun searchIsCaseInsensitiveAndBothLocalizedAndCanonicalNamesAreAccepted() {
        assertTrue(fontMatches("inter", "Inter", "Inter"))
        assertTrue(fontMatches("INTER", "Inter", "Inter"))
        assertTrue(fontMatches("sans", "Sans serif", "System serif"))
        assertTrue(fontMatches("system serif", "Sans serif", "System serif"))
        assertFalse(fontMatches("a query with no such font", "Inter", "Inter"))
        assertTrue(AppFonts.ALL.none { fontMatches("a query with no such font", it.displayName, it.displayName) })
    }
}

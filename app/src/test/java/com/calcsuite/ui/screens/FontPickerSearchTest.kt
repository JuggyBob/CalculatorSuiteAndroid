package com.calcsuite.ui.screens

import com.calcsuite.ui.theme.AppFonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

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

    // Slice 22 coverage mitigation: the preview sample must show the locale's
    // own script for zh/ja/ru so a font lacking those glyphs visibly falls
    // back, instead of hiding behind the Latin-only specimen.
    @Test
    fun previewSampleShowsTheLocaleScriptForZhJaRu() {
        assertTrue(fontPreviewSample(Locale.CHINESE).contains("中文"))
        assertTrue(fontPreviewSample(Locale.JAPANESE).contains("日本語"))
        assertTrue(fontPreviewSample(Locale.forLanguageTag("ru")).contains("Русский"))
        assertEquals("Aa 123 × ÷ π", fontPreviewSample(Locale.ENGLISH))
        assertEquals("Aa 123 × ÷ π", fontPreviewSample(Locale.GERMAN))
    }

    // 22-6 (Batch J): the search query is keyed by the selected font and
    // cleared on select and on dismiss, so reopening the picker cannot
    // resurrect the old filtered list.
    @Test
    fun queryIsKeyedBySelectionAndClearedOnExit22_6() {
        val inModule = File("src/main/java/com/calcsuite")
        val root = if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
        val source = File(root, "ui/screens/FontPickerSheet.kt").readText()
        assertTrue(source.contains("rememberSaveable(selectedId)"))
        assertTrue(source.contains("onDismissRequest = {"))
        assertTrue(source.contains("onSelect(font.id)"))
    }

    @Test
    fun coverageNoteIsShownOnlyForZhJaRu() {
        assertTrue(fontCoverageNoteNeeded(Locale.CHINESE))
        assertTrue(fontCoverageNoteNeeded(Locale.JAPANESE))
        assertTrue(fontCoverageNoteNeeded(Locale.forLanguageTag("ru")))
        assertFalse(fontCoverageNoteNeeded(Locale.ENGLISH))
        assertFalse(fontCoverageNoteNeeded(Locale.GERMAN))
        assertFalse(fontCoverageNoteNeeded(Locale.FRENCH))
    }
}

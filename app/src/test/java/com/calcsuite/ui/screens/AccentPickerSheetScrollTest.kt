package com.calcsuite.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Source-seam guard for the accent picker sheet (finding 22-2): the
 * sheet content must scroll and pad for the keyboard and navigation
 * bar, so the confirm row is never off-screen.
 */
class AccentPickerSheetScrollTest {

    @Test fun sheetColumnScrollsAndPadsForImeAndNavigationBar() {
        val source = File(sourceRoot(), "ui/screens/AccentPickerSheet.kt").readText()
        assertTrue("sheet content must be vertically scrollable", source.contains(".verticalScroll(rememberScrollState())"))
        assertTrue("sheet must make room for the keyboard", source.contains(".imePadding()"))
        assertTrue("sheet must make room for the navigation bar", source.contains(".navigationBarsPadding()"))
        val scroll = source.indexOf(".verticalScroll(rememberScrollState())")
        val confirm = source.indexOf("accent_use_this_colour")
        assertTrue("scrollable column missing", scroll >= 0)
        assertTrue("confirm button missing", confirm >= 0)
        assertTrue(
            "the scrollable column must wrap the confirm button",
            scroll < confirm,
        )
    }

    // 22-6 (Batch J): picker state is keyed by the initial colour and
    // reset on the way out, so a reopened sheet cannot restore the
    // previous session's pick.
    @Test fun pickerStateIsKeyedByInitialAndResetOnExit22_6() {
        val source = File(sourceRoot(), "ui/screens/AccentPickerSheet.kt").readText()
        assertTrue("state must be keyed by the initial colour", source.contains("rememberSaveable(initial)"))
        assertTrue("dismiss must reset the picker", source.contains("resetToInitial()"))
    }

    // 22-7 (Batch J): the preview paints the tone-applied colour from the
    // same accentScheme mapping the theme applies, not the raw pick.
    @Test fun previewUsesToneAppliedColour22_7() {
        val source = File(sourceRoot(), "ui/screens/AccentPickerSheet.kt").readText()
        assertTrue("preview must use accentScheme", source.contains("accentScheme("))
        assertTrue("preview box must paint the applied colour", source.contains(".background(appliedColour"))
        assertFalse(
            "preview box must not paint the raw chosen colour",
            source.contains(".background(chosen, MaterialTheme.shapes.small)"),
        )
    }

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }
}

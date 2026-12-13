package com.calcsuite.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Batch L seam tests (slices 24/30): 24-4 (compound-argument conjunction
 * is localised), 24-6 (ratio history labels re-resolve from the stable
 * mode token) and 24-7/30-F3 (Bodies joins Shapes in localized search
 * keywords). Pure JVM file reads plus the pure mode mapper.
 */
class BatchLHistoryAndTokenSeamTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    private fun source(relative: String): String = File(sourceRoot(), relative).readText()

    @Test fun compoundArgumentsJoinWithTheLocalizedConjunction() {
        val text = source("ui/i18n/EngineErrorText.kt")
        assertTrue(text.contains("localizedToken(\"and\")"))
        assertFalse(text.contains("append(\" and \")"))
    }

    @Test fun ratioModesMapToDistinctSavedLabels() {
        val modes = listOf("Simplify", "Scale", "Split", "UnknownPart", "Combine", "Compare")
        val labels = modes.map { ratioSavedLabelRes(it) }
        assertTrue(labels.all { it != null })
        assertEquals(labels.size, labels.distinct().size)
        assertNotEquals(0, labels[0])
        assertNull(ratioSavedLabelRes(""))
        assertNull(ratioSavedLabelRes("bogus"))
        assertNotNull(ratioSavedLabelRes("UnknownPart"))
    }

    @Test fun historyInputReResolvesRatioLabelsFromValues() {
        val text = source("ui/i18n/ToolText.kt")
        assertTrue(text.contains("entry.values[\"mode\"]"))
        assertTrue(text.contains("algebra.ratio"))
    }

    @Test fun bodiesKeywordsFeedLocalizedSearch() {
        val text = source("ui/i18n/ToolText.kt")
        assertTrue(text.contains("geometry.bodies"))
        assertTrue(text.contains("tools_misc_body_cube"))
        assertTrue(text.contains("tools_misc_body_sphere"))
        assertTrue(text.contains("tools_misc_body_triangular_pyramid"))
    }

    @Test fun deadBmiValidationMapperIsGone() {
        val text = source("ui/i18n/DeviceExplanationProse.kt")
        assertFalse(text.contains("fun validation("))
    }
}

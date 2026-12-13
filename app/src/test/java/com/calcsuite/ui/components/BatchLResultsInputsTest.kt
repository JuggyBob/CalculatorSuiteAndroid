package com.calcsuite.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Batch L seams: 22-13 result columns, 22-15 segment target, 21-F17 value weight. */
class BatchLResultsInputsTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    @Test
    fun resultsColumnsGrow22_13() {
        val results = File(sourceRoot(), "ui/components/Results.kt").readText()
        assertTrue(results.contains("widthIn(min = 20.dp)"))
        assertTrue(results.contains("widthIn(min = 70.dp)"))
    }

    @Test
    fun resultCardValueYieldsToUnit21_F17() {
        val results = File(sourceRoot(), "ui/components/Results.kt").readText()
        assertTrue(results.contains("Modifier.weight(1f, fill = false)"))
    }

    @Test
    fun segmentHeightIs48dp22_15() {
        val inputs = File(sourceRoot(), "ui/components/Inputs.kt").readText()
        assertFalse(inputs.contains("heightIn(min = 38.dp)"))
        assertTrue(inputs.contains("heightIn(min = 48.dp)"))
    }
}

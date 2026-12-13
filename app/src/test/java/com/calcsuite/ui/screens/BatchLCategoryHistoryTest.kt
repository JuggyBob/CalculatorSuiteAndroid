package com.calcsuite.ui.screens

import com.calcsuite.data.ToolCategory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Batch L: 27-F20 category fallback, 27-F21 history truncation. */
class BatchLCategoryHistoryTest {

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }

    @Test
    fun categoryForId27_F20() {
        assertEquals(ToolCategory.ALGEBRA, categoryForId(ToolCategory.ALGEBRA.id))
        assertNull(categoryForId("bogus-category"))
        assertNull(categoryForId(""))
    }

    @Test
    fun unknownCategoryRendersUnavailable27_F20() {
        val text = File(sourceRoot(), "ui/screens/CategoryScreen.kt").readText()
        assertTrue(text.contains("MissingToolRoute(toolId = categoryId"))
        assertFalse(text.contains("?: ToolCategory.ALGEBRA"))
    }

    @Test
    fun historyResultIsSelectable27_F21() {
        val text = File(sourceRoot(), "ui/screens/HistoryScreen.kt").readText()
        assertTrue(text.contains("SelectionContainer"))
    }
}

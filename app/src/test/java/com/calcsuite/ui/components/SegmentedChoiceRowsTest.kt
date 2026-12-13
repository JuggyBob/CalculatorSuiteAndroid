package com.calcsuite.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Tests for the segmented-choice row layout (finding 22-1): more than
 * three options overflow onto further rows instead of squeezing every
 * label into one row on a narrow phone.
 */
class SegmentedChoiceRowsTest {

    @Test fun threeOrFewerOptionsStayInOneRow() {
        for (count in 0..3) {
            val options = (1..count).toList()
            assertEquals(
                "count " + count + " must stay in a single row",
                listOf(options),
                segmentedChoiceRows(options),
            )
        }
    }

    @Test fun fourOptionsSplitTwoAndTwo() {
        assertEquals(
            listOf(listOf(1, 2), listOf(3, 4)),
            segmentedChoiceRows(listOf(1, 2, 3, 4)),
        )
    }

    @Test fun fiveOptionsSplitThreeAndTwo() {
        assertEquals(
            listOf(listOf(1, 2, 3), listOf(4, 5)),
            segmentedChoiceRows(listOf(1, 2, 3, 4, 5)),
        )
    }

    @Test fun sixOptionsSplitThreeAndThree() {
        assertEquals(
            listOf(listOf(1, 2, 3), listOf(4, 5, 6)),
            segmentedChoiceRows(listOf(1, 2, 3, 4, 5, 6)),
        )
    }

    @Test fun sevenOptionsSplitThreeTwoTwo() {
        assertEquals(
            listOf(listOf(1, 2, 3), listOf(4, 5), listOf(6, 7)),
            segmentedChoiceRows((1..7).toList()),
        )
    }

    @Test fun noRowExceedsThreeAndOrderIsPreserved() {
        for (count in 0..20) {
            val options = (1..count).toList()
            val rows = segmentedChoiceRows(options)
            assertEquals(options, rows.flatten())
            for (row in rows) {
                assertTrue("row " + row + " of " + count + " exceeds three", row.size <= 3)
            }
        }
    }

    @Test fun segmentedLabelsWrapWithEllipsisInsteadOfHardClipping() {
        val source = File(sourceRoot(), "ui/components/Inputs.kt").readText()
        val start = source.indexOf("fun <T> SegmentedChoice(")
        val end = source.indexOf("/** A labelled option for dropdown-style selectors. */")
        assertTrue("SegmentedChoice not found", start >= 0)
        assertTrue("SegmentedChoice end not found", end > start)
        val body = source.substring(start, end)
        assertTrue("options must be laid out by segmentedChoiceRows", body.contains("segmentedChoiceRows(options)"))
        assertTrue("labels may wrap to a second line", body.contains("maxLines = 2"))
        assertTrue("overflow beyond two lines is ellipsised", body.contains("TextOverflow.Ellipsis"))
        assertFalse("labels must not hard-clip on one line", body.contains("maxLines = 1"))
    }

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }
}

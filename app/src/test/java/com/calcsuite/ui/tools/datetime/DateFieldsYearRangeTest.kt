package com.calcsuite.ui.tools.datetime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Findings 21-F4 (Year field wrapped to a second row) and 21-F8 (year
 * out of range still computed a result under a "1-9999" field error).
 */
class DateFieldsYearRangeTest {

    @Test
    fun yearRangeMatchesTheDisplayedFieldRange() {
        assertEquals(1, DATE_YEAR_MIN)
        assertEquals(9999, DATE_YEAR_MAX)
        assertTrue(isDateYearInRange(1))
        assertTrue(isDateYearInRange(2026))
        assertTrue(isDateYearInRange(9999))
        assertFalse(isDateYearInRange(0))
        assertFalse(isDateYearInRange(-1))
        assertFalse(isDateYearInRange(10000))
    }

    @Test
    fun dateTripleUsesWeightsInsteadOfFixedFractions() {
        val source = File(sourceRoot(), "ui/tools/datetime/DateFields.kt").readText()
        val start = source.indexOf("fun DateTripleField(")
        val end = source.indexOf("/** Hour / minute pair")
        assertTrue("DateTripleField not found", start >= 0)
        assertTrue("DateTripleField end not found", end > start)
        val body = source.substring(start, end)
        assertTrue("day/month must share the row by weight", body.contains("Modifier.weight(1f)"))
        assertTrue("year must be slightly wider by weight", body.contains("Modifier.weight(1.2f)"))
        assertFalse("fixed fractions wrapped the year to line 2", body.contains("fillMaxWidth(0.3f)"))
        assertFalse("fixed fractions wrapped the year to line 2", body.contains("fillMaxWidth(0.37f)"))
    }

    @Test
    fun parseDateFieldsGatesOnTheYearRange() {
        val source = File(sourceRoot(), "ui/tools/datetime/DateFields.kt").readText()
        val start = source.indexOf("fun parseDateFields(")
        val end = source.indexOf("/** Reads an hour/minute pair")
        assertTrue("parseDateFields not found", start >= 0)
        assertTrue("parseDateFields end not found", end > start)
        val body = source.substring(start, end)
        assertTrue(
            "out-of-range years must return an error instead of a result",
            body.contains("isDateYearInRange(y)"),
        )
    }

    private fun sourceRoot(): File {
        val inModule = File("src/main/java/com/calcsuite")
        return if (inModule.isDirectory) inModule else File("../app/src/main/java/com/calcsuite")
    }
}

package com.calcsuite.ui.tools.datetime

import com.calcsuite.core.CalcResult
import com.calcsuite.engine.datetime.AgeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.IllegalFormatConversionException
import java.util.Locale

/**
 * Regression for the crash at AgeToolScreen.kt:103: the days-count plural
 * declares `%1$d`, so a `String` argument throws during composition. The
 * formatter used here mirrors Android's `Resources.getQuantityString` closely
 * enough to lock the argument type down on the JVM.
 */
class DaysCountFormattingTest {

    private fun plural(argument: Any): String =
        String.format(Locale.US, "%1\$d days", argument)

    @Test
    fun daysCountArgumentIsAnIntegerThatSatisfiesThePluralSpecifier() {
        val argument: Int = DaysCountFormatting.argument(9132L)
        assertEquals(9132, argument)
        assertEquals("9132 days", plural(argument))
    }

    @Test
    fun aFormattedStringWouldStillCrashTheIntegerPlural() {
        assertThrows(IllegalFormatConversionException::class.java) {
            plural("9,132")
        }
    }

    @Test
    fun leapDayPairRendersTwentyFiveYearsAndFormatsDaysWithoutCrashing() {
        val result = AgeEngine.compute(LocalDate.of(2000, 2, 29), LocalDate.of(2025, 3, 1))
        assertTrue("Expected success, was $result", result is CalcResult.Ok)
        val age = (result as CalcResult.Ok).value
        assertEquals(25, age.years)
        assertEquals(0, age.months)
        assertEquals(0, age.days)

        // tools_misc_calendar_interval_value, which renders the result card.
        assertEquals(
            "25 y · 0 m · 0 d",
            String.format(
                Locale.US,
                "%1\$s%2\$d y · %3\$d m · %4\$d d",
                "",
                age.years,
                age.months,
                age.days,
            ),
        )
        // The same completed pair reaches the total-days plural on save.
        assertEquals("${age.totalDays} days", plural(DaysCountFormatting.argument(age.totalDays)))
    }
}

package com.calcsuite.engine.datetime

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * The arithmetic business-day count must agree with the old day-by-day walk,
 * including across weekends, month boundaries and leap years, without walking
 * the whole range (which is millions of days for the widest supported dates).
 */
class BusinessDaysArithmeticTest {

    private fun naive(start: LocalDate, end: LocalDate): Long {
        if (!end.isAfter(start)) return 0L
        var day = start
        var count = 0L
        while (day.isBefore(end)) {
            val dow = day.dayOfWeek.value
            if (dow != 6 && dow != 7) count++
            day = day.plusDays(1)
        }
        return count
    }

    @Test
    fun agreesWithTheDayByDayWalk() {
        val from = LocalDate.of(2023, 12, 28)
        for (offset in 0L..60L) {
            val start = from.plusDays(offset)
            for (length in 0L..40L) {
                val end = start.plusDays(length)
                assertEquals(
                    "$start .. $end",
                    naive(start, end),
                    IntervalEngine.businessDaysBetween(start, end),
                )
            }
        }
    }

    @Test
    fun handlesLeapDayAndReversedRanges() {
        val start = LocalDate.of(2024, 2, 26)
        val end = LocalDate.of(2024, 3, 4)
        assertEquals(naive(start, end), IntervalEngine.businessDaysBetween(start, end))
        assertEquals(0L, IntervalEngine.businessDaysBetween(end, start))
        assertEquals(0L, IntervalEngine.businessDaysBetween(start, start))
    }

    @Test
    fun fullSupportedRangeDoesNotLoopEveryDay() {
        // 0001-01-01 to 9999-12-31 is about 3.65 million days; the arithmetic
        // form returns immediately with the textbook 5-days-per-week count.
        val count = IntervalEngine.businessDaysBetween(
            LocalDate.of(1, 1, 1),
            LocalDate.of(9999, 12, 31),
        )
        assertEquals(2_608_614L, count)
    }
}

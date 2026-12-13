package com.calcsuite.engine.datetime

import com.calcsuite.core.CalcResult
import com.calcsuite.core.ErrorKind
import com.calcsuite.core.errLocalized
import com.calcsuite.core.ok
import java.time.DateTimeException
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Calendar-aware addition and subtraction of date and time units.
 *
 * Two modes are produced for date-times:
 *
 * 1. **Calendar mode** (the main result) adds years/months/weeks/days to the
 *    local wall clock and clamps month arithmetic to the last valid day
 *    (31 January + 1 month → 29 February in a leap year, 28 February
 *    otherwise). Because it keeps the wall clock, one calendar day across a
 *    daylight-saving transition can be 23 or 25 hours of real time. A wall
 *    time in a spring-forward gap is resolved forward; an overlap uses the
 *    earlier offset and is identified in the notes.
 * 2. **Fixed-duration mode** adds exact seconds to the timeline (a week is
 *    7 × 24 h, a day is 24 h). It is only defined when the shift contains no
 *    years or months, which have no fixed length. With a [ZoneId] the engine
 *    reports the fixed result and the real elapsed time of the calendar
 *    result, which differ exactly when a DST transition lies in between.
 */
object DateMathEngine {

    data class Shift(
        val years: Long = 0,
        val months: Long = 0,
        val weeks: Long = 0,
        val days: Long = 0,
        val hours: Long = 0,
        val minutes: Long = 0,
        val seconds: Long = 0,
    ) {
        val hasCalendarFields: Boolean get() = years != 0L || months != 0L
        val hasTimeFields: Boolean get() = hours != 0L || minutes != 0L || seconds != 0L
        val isZero: Boolean
            get() = years == 0L && months == 0L && weeks == 0L && days == 0L &&
                hours == 0L && minutes == 0L && seconds == 0L

        /**
         * Fixed-length part as a duration (weeks = 7 days, days = 24 h).
         *
         * Exact arithmetic: throws [ArithmeticException] when the total
         * seconds overflow a [Long], instead of silently wrapping to a
         * wrong duration for huge standalone fields. Through [apply] this
         * is unreachable — the calendar result is computed first (bounded
         * by the [java.time.LocalDate] range, reported as out of range) —
         * but direct callers get a loud failure.
         */
        fun fixedDuration(): Duration {
            var secs = seconds
            secs = Math.addExact(secs, Math.multiplyExact(minutes, 60L))
            secs = Math.addExact(secs, Math.multiplyExact(hours, 3_600L))
            secs = Math.addExact(secs, Math.multiplyExact(days, 86_400L))
            secs = Math.addExact(secs, Math.multiplyExact(Math.multiplyExact(weeks, 7L), 86_400L))
            return Duration.ofSeconds(secs)
        }
    }

    data class Result(
        /** Calendar-mode result (wall-clock arithmetic, clamped where needed). */
        val result: LocalDateTime,
        val isDateTime: Boolean,
        /** True when year/month arithmetic was clamped to the end of a month. */
        val clamped: Boolean,
        /** Human-readable explanation of the clamp, when one happened. */
        val clampNote: String?,
        /** Exact duration of the fixed-length part, null when years/months are present. */
        val fixedDuration: Duration?,
        /** Wall-clock result of applying [fixedDuration] on the timeline, when a zone was given. */
        val fixedResult: LocalDateTime?,
        /** Real elapsed time of [result] in the supplied zone. */
        val elapsed: Duration?,
        val notes: List<String>,
    )

    /** Date-only mode: hour/minute/second units require a start time. */
    fun apply(start: LocalDate, shift: Shift, subtract: Boolean = false): CalcResult<Result> {
        if (shift.hasTimeFields) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "Hour, minute and second units need a start time",
                EngineErrorKeysDatetime.DATEMATH_TIME_UNITS_NEED_START,
            )
        }
        return apply(start.atStartOfDay(), shift, subtract, zone = null, dateOnly = true)
    }

    /**
     * Date-time mode. Pass [zone] to enable the DST-aware fixed-duration
     * comparison (behind-the-scenes instant arithmetic).
     */
    fun apply(
        start: LocalDateTime,
        shift: Shift,
        subtract: Boolean = false,
        zone: ZoneId? = null,
    ): CalcResult<Result> = apply(start, shift, subtract, zone, dateOnly = false)

    private fun apply(
        start: LocalDateTime,
        shift: Shift,
        subtract: Boolean,
        zone: ZoneId?,
        dateOnly: Boolean,
    ): CalcResult<Result> {
        val sign = if (subtract) -1L else 1L

        val (calendar, clamped) = try {
            val startDay = start.dayOfMonth
            val signedYears = Math.multiplyExact(sign, shift.years)
            val signedMonths = Math.multiplyExact(sign, shift.months)
            val totalMonths = Math.addExact(Math.multiplyExact(signedYears, 12L), signedMonths)
            // Combine years and months before clamping so a leap day is not
            // lost by an intermediate year shift.
            var d = start.plusMonths(totalMonths)
            val clampedNow = d.dayOfMonth != startDay
            d = d.plusWeeks(Math.multiplyExact(sign, shift.weeks))
            d = d.plusDays(Math.multiplyExact(sign, shift.days))
            d = d.plusHours(Math.multiplyExact(sign, shift.hours))
            d = d.plusMinutes(Math.multiplyExact(sign, shift.minutes))
            d = d.plusSeconds(Math.multiplyExact(sign, shift.seconds))
            d to clampedNow
        } catch (_: DateTimeException) {
            return errLocalized(
                ErrorKind.InvalidInput,
                "The requested shift is out of range",
                EngineErrorKeysDatetime.DATEMATH_SHIFT_OUT_OF_RANGE,
            )
        } catch (_: ArithmeticException) {
            // java.time and the combined-month calculation use exact math;
            // extreme Long shifts overflow rather than wrapping silently.
            return errLocalized(
                ErrorKind.InvalidInput,
                "The requested shift is out of range",
                EngineErrorKeysDatetime.DATEMATH_SHIFT_OUT_OF_RANGE,
            )
        }

        val clampNote = if (clamped) {
            "Year/month arithmetic would land on a day that does not exist in the target month, " +
                "so the result is clamped to the last day of that month."
        } else {
            null
        }

        val fixedDuration = if (!shift.hasCalendarFields) {
            val d = shift.fixedDuration()
            if (subtract) d.negated() else d
        } else {
            null
        }

        val zonedStart = zone?.let { start.atZone(it) }
        val wallClockCalendar = calendar
        val zonedCalendar = zone?.let { wallClockCalendar.atZone(it) }
        val gap = zone != null && zone.rules.getValidOffsets(wallClockCalendar).isEmpty()
        val startGap = zone != null && zone.rules.getValidOffsets(start).isEmpty()
        // java.time's explicit policy: shift a gap forward and use the earlier
        // offset in an overlap. Return the resolved local time as the main
        // result — except for a zero shift, which returns the start exactly
        // as given (the notes promise "the result equals the start"), even
        // when that wall time sits in a gap; the start-gap note below
        // explains the resolution the elapsed-time comparison used.
        val resolvedCalendar = if (shift.isZero) {
            start
        } else if (zonedCalendar != null && zonedCalendar.toLocalDateTime() != wallClockCalendar) {
            zonedCalendar.toLocalDateTime()
        } else {
            wallClockCalendar
        }
        val overlap = zone != null && zone.rules.getValidOffsets(wallClockCalendar).size > 1
        val startOverlap = zone != null && zone.rules.getValidOffsets(start).size > 1
        val elapsed = if (zonedStart != null && zonedCalendar != null && !dateOnly) {
            Duration.between(zonedStart.toInstant(), zonedCalendar.toInstant())
        } else {
            null
        }
        val fixedZoned = if (zonedStart != null && fixedDuration != null) {
            zonedStart.toInstant().plus(fixedDuration).atZone(zonedStart.zone)
        } else {
            null
        }
        val fixedResult = fixedZoned?.toLocalDateTime()
        val instantsDiffer = zonedCalendar != null && fixedZoned != null &&
            zonedCalendar.toInstant() != fixedZoned.toInstant()

        val notes = buildList {
            add(
                "Calendar mode keeps the local wall clock: adding days moves to the same time of " +
                    "day, so a calendar day across a daylight-saving change can be 23 or 25 hours.",
            )
            if (fixedDuration != null) {
                add(
                    "Fixed-duration mode adds exact seconds on the timeline (a week is 7 × 24 h, a " +
                        "day is 24 h); the two modes give the same result unless a daylight-saving " +
                        "transition falls inside the interval.",
                )
            } else {
                add(
                    "Fixed-duration mode is not defined for year/month shifts because calendar months " +
                        "have no fixed length; only calendar mode applies.",
                )
            }
            if (zone != null && elapsed != null && fixedResult != null && fixedDuration != null) {
                if (instantsDiffer || gap || overlap) {
                    add(
                        "In $zone the calendar result is ${formatDuration(elapsed)} of real time, while the " +
                            "fixed-duration result is ${formatDuration(fixedDuration)} after the start " +
                            "(DST transition inside the interval).",
                    )
                } else {
                    add("In $zone the calendar result and the fixed-duration result coincide (no DST transition in the interval).")
                }
            }
            if (startGap && zone != null) {
                add(
                    "The start local time $start does not exist in $zone during the spring-forward " +
                        "gap; it was resolved forward when computing the elapsed and fixed-duration comparison.",
                )
            }
            if (gap && zone != null && !shift.isZero) {
                add(
                    "The local wall time $wallClockCalendar does not exist in $zone during the spring-forward " +
                        "gap; it was resolved forward to $resolvedCalendar.",
                )
            }
            if (overlap && zone != null) {
                add(
                    "The local wall time $wallClockCalendar occurs twice in $zone during the fall-back overlap; " +
                        "the earlier offset is used.",
                )
            } else if (startOverlap && zone != null) {
                add("The start local time occurs twice in $zone during a fall-back overlap; the earlier offset is used.")
            }
            if (shift.isZero) {
                add("The shift is zero, so the result equals the start.")
            }
        }

        return ok(
            Result(
                result = resolvedCalendar,
                isDateTime = !dateOnly,
                clamped = clamped,
                clampNote = clampNote,
                fixedDuration = fixedDuration,
                fixedResult = fixedResult,
                elapsed = elapsed,
                notes = notes,
            ),
        )
    }

    private fun formatDuration(d: Duration): String {
        val negative = d.isNegative
        val absolute = if (negative) d.abs() else d
        val totalMinutes = absolute.toMinutes()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        val seconds = absolute.minusMinutes(totalMinutes).seconds
        return buildString {
            if (negative) append("-")
            if (hours != 0L) append(hours).append(" h ")
            if (minutes != 0L) append(minutes).append(" min ")
            append(seconds).append(" s")
        }.trim()
    }
}
